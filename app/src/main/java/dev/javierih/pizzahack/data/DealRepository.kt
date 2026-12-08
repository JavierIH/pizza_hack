package dev.javierih.pizzahack.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class ScanResult(
    val deals: List<Deal>,
    val newDeals: List<Deal>,
    val log: List<String>,
    val at: Long,
)

class DealRepository(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences("pizzahack", Context.MODE_PRIVATE)

    // ------------------------------------------------------------------ cached state

    fun cachedDeals(): List<Deal> = runCatching {
        val arr = JSONArray(prefs.getString(KEY_DEALS, "[]"))
        (0 until arr.length()).map { Deal.fromJson(arr.getJSONObject(it)) }.filterNot { it.isExpired }
    }.getOrDefault(emptyList())

    fun lastScan(): Long = prefs.getLong(KEY_LAST, 0L)
    fun lastLog(): List<String> = prefs.getString(KEY_LOG, "")!!.split('\n').filter { it.isNotBlank() }

    fun usedIds(): Set<String> = prefs.getStringSet(KEY_USED, emptySet())!!
    fun toggleUsed(id: String) {
        val s = usedIds().toMutableSet()
        if (!s.add(id)) s.remove(id)
        prefs.edit().putStringSet(KEY_USED, s).apply()
    }

    var onlyMedium: Boolean
        get() = prefs.getBoolean("onlyMedium", true)
        set(v) = prefs.edit().putBoolean("onlyMedium", v).apply()
    var hideOtherZones: Boolean
        get() = prefs.getBoolean("hideOtherZones", true)
        set(v) = prefs.edit().putBoolean("hideOtherZones", v).apply()
    var onlyCodes: Boolean
        get() = prefs.getBoolean("onlyCodes", false)
        set(v) = prefs.edit().putBoolean("onlyCodes", v).apply()

    // ------------------------------------------------------------------ scanning

    suspend fun scan(): ScanResult = withContext(Dispatchers.IO) {
        val log = mutableListOf<String>()
        val perChain = coroutineScope {
            Chain.entries.map { chain -> async { scanChain(chain, log) } }.awaitAll()
        }
        val merged = dedupe(perChain.flatten())

        val previous = cachedDeals().associateBy { it.id }
        val seen = prefs.getStringSet(KEY_SEEN, null)
        val firstRun = seen == null
        val withFirstSeen = merged.map { d -> previous[d.id]?.let { d.copy(firstSeen = it.firstSeen) } ?: d }
        val fresh = if (firstRun) emptyList() else withFirstSeen.filter { it.id !in seen!! }

        val now = System.currentTimeMillis()
        // If every source failed, keep the old cache instead of wiping it.
        val toStore = if (merged.isEmpty() && previous.isNotEmpty()) previous.values.toList() else withFirstSeen
        prefs.edit()
            .putString(KEY_DEALS, JSONArray(toStore.map { it.toJson() }).toString())
            .putStringSet(KEY_SEEN, (seen.orEmpty() + merged.map { it.id }).toSet())
            .putLong(KEY_LAST, now)
            .putString(KEY_LOG, log.joinToString("\n"))
            .apply()
        ScanResult(toStore, fresh, log, now)
    }

    private suspend fun scanChain(chain: Chain, log: MutableList<String>): List<Deal> = coroutineScope {
        val out = mutableListOf<Deal>()
        chain.couponSlug?.let { slug ->
            runCatching { ChollometroParser.parseCouponPage(fetch("${ChollometroParser.BASE}/cupones/$slug"), chain) }
                .onSuccess { out += it; synchronized(log) { log += "${chain.short} cupones: ${it.size}" } }
                .onFailure { synchronized(log) { log += "${chain.short} cupones: ERROR ${it.message}" } }
        }
        val threads = runCatching {
            val q = URLEncoder.encode(chain.searchQuery, "UTF-8")
            ChollometroParser.parseSearch(fetch("${ChollometroParser.BASE}/search?q=$q"), chain)
        }.onFailure { synchronized(log) { log += "${chain.short} chollos: ERROR ${it.message}" } }
            .getOrDefault(emptyList())
        out += threads.map { it.deal }
        synchronized(log) { log += "${chain.short} chollos: ${threads.size}" }

        // Roundup ("megarecopilatorio") threads: open them and pull every listed code.
        val roundups = threads.filter { it.isRoundup }
            .sortedByDescending { it.deal.temperature ?: 0 }
            .take(3)
        roundups.map { t ->
            async {
                runCatching { ChollometroParser.parseRoundup(fetch(t.slugUrl), t.deal) }
                    .onSuccess { synchronized(log) { log += "${chain.short} recopilatorio #${t.deal.id.removePrefix("thr:")}: ${it.size} códigos" } }
                    .getOrDefault(emptyList())
            }
        }.awaitAll().forEach { out += it }
        out
    }

    /** Same code for the same chain from several sources -> keep the most trustworthy one. */
    private fun dedupe(all: List<Deal>): List<Deal> {
        val priority = mapOf(Source.COUPON_PAGE to 0, Source.COMMUNITY to 1, Source.ROUNDUP to 2)
        val byKey = LinkedHashMap<String, Deal>()
        for (d in all.sortedBy { priority[it.source] }) {
            val key = d.code?.let { "${d.chain}:${it.uppercase()}" } ?: d.id
            if (key !in byKey) byKey[key] = d
        }
        return byKey.values.toList()
    }

    private fun fetch(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 25_000
        conn.setRequestProperty("User-Agent", UA)
        conn.setRequestProperty("Accept-Language", "es-ES,es;q=0.9")
        conn.setRequestProperty("Accept", "text/html,application/xhtml+xml")
        try {
            val code = conn.responseCode
            if (code !in 200..299) error("HTTP $code")
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        private const val KEY_DEALS = "deals"
        private const val KEY_SEEN = "seen"
        private const val KEY_USED = "used"
        private const val KEY_LAST = "lastScan"
        private const val KEY_LOG = "log"
        private const val UA =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0 Mobile Safari/537.36"
    }
}

/** Filtering + ordering used by both the UI and notifications. */
fun List<Deal>.visible(onlyMedium: Boolean, hideOtherZones: Boolean, onlyCodes: Boolean, chain: Chain?): List<Deal> =
    asSequence()
        .filterNot { it.isExpired }
        .filter { chain == null || it.chain == chain }
        .filter { !onlyMedium || it.size != SizeFit.OTHER }
        .filter { !hideOtherZones || it.zone != Zone.ELSEWHERE }
        .filter { !onlyCodes || it.code != null }
        .sortedWith(
            compareBy<Deal> { it.size.rank }
                .thenBy { if (it.code != null) 0 else 1 }
                .thenBy { it.zone.ordinal }
                .thenBy { it.price ?: Double.MAX_VALUE }
        )
        .toList()
