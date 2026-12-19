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

    init {
        Classifier.home = location.terms()
    }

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
    fun enabledSites(): Set<Site> =
        Site.entries.filter { it.name !in prefs.getStringSet(KEY_DISABLED, emptySet())!! }.toSet()
    fun toggleSite(site: Site) {
        val s = prefs.getStringSet(KEY_DISABLED, emptySet())!!.toMutableSet()
        if (!s.add(site.name)) s.remove(site.name)
        prefs.edit().putStringSet(KEY_DISABLED, s).apply()
    }

    var location: Location
        get() = Location(
            city = prefs.getString("locCity", null) ?: Location.DEFAULT.city,
            postalCode = prefs.getString("locPostalCode", null) ?: Location.DEFAULT.postalCode,
            region = prefs.getString("locRegion", null) ?: Location.DEFAULT.region,
        )
        set(v) {
            prefs.edit()
                .putString("locCity", v.city.trim())
                .putString("locPostalCode", v.postalCode.trim())
                .putString("locRegion", v.region.trim())
                .apply()
            Classifier.home = v.terms()
        }

    var onlyPriced: Boolean
        get() = prefs.getBoolean("onlyPriced", true)
        set(v) = prefs.edit().putBoolean("onlyPriced", v).apply()
    var onlyDelivery: Boolean
        get() = prefs.getBoolean("onlyDelivery", true)
        set(v) = prefs.edit().putBoolean("onlyDelivery", v).apply()
    var onlyCodes: Boolean
        get() = prefs.getBoolean("onlyCodes", false)
        set(v) = prefs.edit().putBoolean("onlyCodes", v).apply()

    // ------------------------------------------------------------------ scanning

    suspend fun scan(): ScanResult = withContext(Dispatchers.IO) {
        val log = mutableListOf<String>()
        val sites = enabledSites()
        val perChain = coroutineScope {
            Chain.entries.map { chain -> async { scanChain(chain, sites, log) } }.awaitAll()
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

    private suspend fun scanChain(chain: Chain, sites: Set<Site>, log: MutableList<String>): List<Deal> = coroutineScope {
        fun note(msg: String) = synchronized(log) { log += msg }
        fun source(label: String, block: suspend () -> List<Deal>) = async {
            runCatching { block() }
                .onSuccess { note("${chain.short} $label: ${it.size}") }
                .onFailure { note("${chain.short} $label: ERROR ${it.message}") }
                .getOrDefault(emptyList())
        }
        val jobs = mutableListOf<kotlinx.coroutines.Deferred<List<Deal>>>()
        val base = ChollometroParser.BASE

        if (Site.CHOLLOMETRO in sites) {
            chain.couponSlug?.let { slug ->
                jobs += source("chollometro/cupones") { ChollometroParser.parseCouponPage(fetch("$base/cupones/$slug"), chain) }
            }
            jobs += source("chollometro/chollos+recopilatorios") {
                val q = URLEncoder.encode(chain.searchQuery, "UTF-8")
                val threads = ChollometroParser.parseSearch(fetch("$base/search?q=$q"), chain)
                // Roundup ("megarecopilatorio") threads: open them and pull every listed code.
                val roundups = threads.filter { it.isRoundup }.sortedByDescending { it.deal.temperature ?: 0 }.take(3)
                    .map { t -> async { runCatching { ChollometroParser.parseRoundup(fetch(t.slugUrl), t.deal) }.getOrDefault(emptyList()) } }
                    .awaitAll().flatten()
                threads.map { it.deal } + roundups
            }
        }
        if (Site.PICODI in sites) chain.picodiSlug?.let { slug ->
            jobs += source("picodi") { PicodiParser.parse(fetch("https://www.picodi.com/es/$slug"), chain) }
        }
        if (Site.DISCOUP in sites) chain.discoupSlug?.let { slug ->
            jobs += source("discoup") { DiscoupParser.parse(fetch("https://www.discoup.com/es/ofertas-codigo-descuento-$slug.html"), chain) }
        }
        if (Site.TELEGRAM in sites) TELEGRAM_CHANNELS.forEach { ch ->
            jobs += source("telegram @$ch") {
                val q = URLEncoder.encode(chain.keywords.first(), "UTF-8")
                TelegramParser.parse(fetch("https://t.me/s/$ch?q=$q"), ch, chain)
            }
        }
        jobs.awaitAll().flatten()
    }

    /** Collapses duplicates across sources, keeping the most trustworthy one (lowest [Source.priority]). */
    private fun dedupe(all: List<Deal>): List<Deal> = dedupeDeals(all)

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
        private const val KEY_DISABLED = "disabledSites"

        /** Public Telegram channels searched for each chain (t.me/s/<channel>?q=...). */
        val TELEGRAM_CHANNELS = listOf("chollometro", "chollos", "descuentos")
        private const val UA =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0 Mobile Safari/537.36"
    }
}

/** Filtering + ordering used by both the UI and notifications. */
fun List<Deal>.visible(
    onlyMedium: Boolean, hideOtherZones: Boolean, onlyCodes: Boolean, chain: Chain?, onlyDelivery: Boolean = false,
    onlyPriced: Boolean = false,
): List<Deal> =
    asSequence()
        .filterNot { it.isExpired }
        .filter { chain == null || it.chain == chain }
        .filter { !onlyMedium || it.size != SizeFit.OTHER }
        .filter { !hideOtherZones || it.zone != Zone.ELSEWHERE }
        .filter { !onlyCodes || it.code != null }
        .filter { !onlyDelivery || it.channel != Channel.PICKUP }
        .filter { !onlyPriced || it.hasPrice } // "2x1" / "50%" without a stated price are useless
        .sortedWith(
            compareBy<Deal> { it.size.rank }
                .thenBy { if (it.code != null) 0 else 1 }
                .thenBy { it.zone.ordinal }
                .thenBy { if (it.channel == Channel.DELIVERY) 0 else 1 }
                .thenBy { it.price ?: Double.MAX_VALUE }
        )
        .toList()

/**
 * Same code for the same chain -> one entry. Deals without a code are merged when their titles are near-identical
 * (same promo republished by Picodi / Discoup / Telegram).
 */
fun dedupeDeals(all: List<Deal>): List<Deal> {
    val kept = mutableListOf<Deal>()
    val codes = HashSet<String>()
    for (d in all.sortedBy { it.source.priority }) {
        if (d.code != null) {
            if (codes.add("${d.chain}:${d.code.uppercase()}")) kept += d
            continue
        }
        val words = titleWords(d.title)
        val dup = kept.any { k ->
            k.chain == d.chain && k.code == null && run {
                val kw = titleWords(k.title)
                val inter = (words intersect kw).size.toDouble()
                val jaccard = if (words.isEmpty() || kw.isEmpty()) 0.0 else inter / (words union kw).size
                jaccard >= 0.6 || (jaccard >= 0.35 && d.price != null && d.price == k.price)
            }
        }
        if (!dup) kept += d
    }
    return kept
}

private val STOP = setOf("de", "la", "el", "en", "y", "a", "con", "por", "tu", "tus", "las", "los", "del", "para", "solo",
    "cada", "una", "un", "desde", "pizza", "pizzas", "oferta", "promocion", "descuento", "codigo", "cupon")

private fun titleWords(t: String): Set<String> =
    Classifier.normalize(t).split(Regex("[^a-z0-9,]+")).filter { it.length > 1 && it !in STOP }.toSet()
