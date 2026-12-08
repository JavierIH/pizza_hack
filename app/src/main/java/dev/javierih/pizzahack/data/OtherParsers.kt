package dev.javierih.pizzahack.data

import dev.javierih.pizzahack.data.ChollometroParser.htmlToText
import dev.javierih.pizzahack.data.ChollometroParser.unescapeHtml
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val MADRID = ZoneId.of("Europe/Madrid")

private fun between(s: String, start: String, end: String, from: Int = 0): String? {
    val a = s.indexOf(start, from)
    if (a < 0) return null
    val b = s.indexOf(end, a + start.length)
    if (b < 0) return null
    return s.substring(a + start.length, b)
}

/** Builds a Deal with the shared classification rules. */
internal fun classified(
    id: String, chain: Chain, source: Source, title: String, code: String?, priceLabel: String?,
    details: String?, url: String, expiresAt: Long?, verified: Boolean, isNational: Boolean?,
    temperature: Int? = null,
    postedAt: Long? = null,
): Deal {
    val text = "$title ${details.orEmpty()}"
    return Deal(
        id = id, chain = chain, source = source, title = title, code = code,
        priceLabel = priceLabel,
        price = priceLabel?.let { Classifier.firstPrice(it) } ?: Classifier.firstPrice(title),
        details = details, url = url, expiresAt = expiresAt, temperature = temperature,
        verified = verified, size = Classifier.size(text), zone = Classifier.zone(text, isNational),
        pickupOnly = Classifier.pickupOnly(text), postedAt = postedAt,
    )
}

/**
 * picodi.com/es/<slug>: server-rendered `<li class="of of--row type-promo|type-code" data-offer-id=.. data-c=expiry>`
 * items with `h3.of__title`, `p.of__description` and `span.discount__value`.
 */
object PicodiParser {
    private val FILLER = listOf("echa un vistazo", "grandes ofertas", "mejores descuentos", "cashback")
    private val EXPIRY = DateTimeFormatter.ofPattern("yyyy/MM/dd'T'HH:mm:ss")

    fun parse(html: String, chain: Chain, now: Long = System.currentTimeMillis()): List<Deal> {
        val slug = chain.picodiSlug ?: return emptyList()
        val marker = "<li class=\"of "
        val starts = generateSequence(html.indexOf(marker)) { i -> html.indexOf(marker, i + 1).takeIf { it >= 0 } }
            .takeWhile { it >= 0 }.toList()
        return starts.mapIndexedNotNull { n, start ->
            val end = starts.getOrNull(n + 1) ?: minOf(html.length, start + 6000)
            val item = html.substring(start, end)
            val head = item.substring(0, item.indexOf('>').coerceAtLeast(0))
            if ("type-cashback" in head) return@mapIndexedNotNull null
            val offerId = Regex("data-offer-id=\"(\\d+)\"").find(head)?.groupValues?.get(1) ?: return@mapIndexedNotNull null
            val title = between(item, "class=\"of__title\">", "</h3>")?.let { unescapeHtml(it).trim() } ?: return@mapIndexedNotNull null
            if (FILLER.any { it in Classifier.normalize(title) }) return@mapIndexedNotNull null
            val desc = between(item, "class=\"of__description\">", "</p>")?.let { unescapeHtml(it).trim() }
            val value = Regex("class=\"discount__value[^\"]*\">([^<]+)<").find(item)?.groupValues?.get(1)?.trim()
            val expires = Regex("data-c=\"?([0-9/T:]+)").find(head)?.groupValues?.get(1)
                ?.let { runCatching { LocalDateTime.parse(it, EXPIRY) }.getOrNull() }
                ?.takeIf { it.year < 2090 }?.atZone(MADRID)?.toInstant()?.toEpochMilli()
            if (expires != null && expires < now) return@mapIndexedNotNull null
            val isCode = "type-code" in head
            val code = Regex("data-code=\"([A-Za-z0-9_-]{3,20})\"").find(head)?.groupValues?.get(1)
            classified(
                id = "pcd:$offerId", chain = chain, source = Source.PICODI,
                title = title, code = code,
                priceLabel = value ?: if (isCode && code == null) "CÓDIGO EN WEB" else null,
                details = desc, url = "https://www.picodi.com/es/$slug#cid=$offerId",
                expiresAt = expires, verified = "Verificado" in item, isNational = true,
            )
        }
    }
}

/** discoup.com/es/ofertas-codigo-descuento-<slug>.html: schema.org ItemList of Offers in JSON-LD. Codes are revealed by JS only. */
object DiscoupParser {
    fun parse(html: String, chain: Chain, now: Long = System.currentTimeMillis()): List<Deal> {
        val out = mutableListOf<Deal>()
        val open = "<script type=\"application/ld+json\""
        var i = 0
        while (true) {
            val a = html.indexOf(open, i)
            if (a < 0) break
            val b = html.indexOf('>', a) + 1
            val c = html.indexOf("</script>", b)
            if (b <= 0 || c < 0) break
            i = c
            val json = runCatching { JSONObject(html.substring(b, c)) }.getOrNull() ?: continue
            val nodes = json.optJSONArray("@graph") ?: JSONArray().put(json)
            for (n in 0 until nodes.length()) {
                val node = nodes.optJSONObject(n) ?: continue
                if (node.optString("@type") != "ItemList") continue
                val items = node.optJSONArray("itemListElement") ?: continue
                for (k in 0 until items.length()) {
                    val it = items.optJSONObject(k)?.optJSONObject("item") ?: continue
                    if (it.optString("@type") != "Offer") continue
                    val title = it.optStringOrNull("name") ?: continue
                    val expires = it.optStringOrNull("validThrough")?.let { v -> runCatching { Instant.parse(v).toEpochMilli() }.getOrNull() }
                    if (expires != null && expires < now) continue
                    val id = it.optString("@id").substringAfterLast('#').ifBlank { title.hashCode().toString() }
                    val isCode = Classifier.normalize(title).let { t -> t.startsWith("codigo") || " codigo" in t || t.startsWith("cupon") }
                    out += classified(
                        id = "dcp:$id", chain = chain, source = Source.DISCOUP, title = title, code = null,
                        priceLabel = if (isCode) "CÓDIGO EN WEB" else null,
                        details = it.optStringOrNull("description"),
                        url = it.optStringOrNull("url") ?: "https://www.discoup.com/es/ofertas-codigo-descuento-${chain.discoupSlug}.html",
                        expiresAt = expires, verified = false, isNational = true,
                    )
                }
            }
        }
        return out
    }
}

/**
 * Public Telegram channel previews: t.me/s/<channel>?q=<query>. Each message has `data-post`, a `<time datetime>` and a
 * `tgme_widget_message_text` div. Codes are pulled from phrases like "introduce el código PIZZAS499".
 */
object TelegramParser {
    /** Older messages are ignored: codes that old are rarely still valid. */
    const val MAX_AGE_DAYS = 180L
    private val CODE = Regex(
        "(?i:c[oó]digo|cup[oó]n|code)(?i:\\s+(?:promocional|descuento|de descuento))?\\s*[:=]?\\s*[\"'«“]?([A-Z0-9]{4,16})\\b"
    )
    private val NOT_CODES = setOf("PARA", "CON", "DESCUENTO", "GRATIS", "APP", "WEB", "PROMO", "ACTIVO", "TODOS")

    fun extractCode(text: String): String? =
        CODE.findAll(text).map { it.groupValues[1] }
            .firstOrNull { c -> c !in NOT_CODES && c.any { it.isLetter() } && (c.any { it.isDigit() } || c.length >= 5) }

    fun parse(html: String, channel: String, chain: Chain, now: Long = System.currentTimeMillis()): List<Deal> {
        val out = mutableListOf<Deal>()
        val parts = html.split("class=\"tgme_widget_message_wrap").drop(1)
        for (p in parts) {
            val post = Regex("data-post=\"([^\"]+)\"").find(p)?.groupValues?.get(1) ?: continue
            val date = Regex("<time datetime=\"([^\"]+)\"").find(p)?.groupValues?.get(1)
                ?.let { runCatching { java.time.OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull() } ?: continue
            if (now - date > MAX_AGE_DAYS * 86_400_000L) continue
            val rawText = Regex("<div class=\"tgme_widget_message_text[^\"]*\"[^>]*>(.*?)</div>", RegexOption.DOT_MATCHES_ALL)
                .find(p)?.groupValues?.get(1) ?: continue
            val text = htmlToText(rawText).trim()
            val norm = Classifier.normalize(text)
            if ("top 10" in norm || "agotado" in norm || "caducado" in norm) continue
            if (chain.keywords.none { it in norm }) continue
            val title = text.substringAfter("🔹", text).substringBefore("❗").trim().lines().first().trim()
            if (title.isBlank()) continue
            val details = text.substringAfter("✨", "").substringBefore("🔰").trim().ifBlank { null }
            val link = Regex("https://chollo\\.to/[A-Za-z0-9]+").find(text)?.value ?: "https://t.me/$post"
            out += classified(
                id = "tg:$post", postedAt = date, chain = chain, source = Source.TELEGRAM, title = title,
                code = extractCode(text), priceLabel = null, details = details?.let { "$it\n(@$channel)" } ?: "@$channel",
                url = link, expiresAt = null, verified = false, isNational = null,
            )
        }
        return out
    }
}
