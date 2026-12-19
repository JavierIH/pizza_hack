package dev.javierih.pizzahack.data

import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Pure parsing of Chollometro HTML (no networking, so it is unit-testable).
 *
 * Three page kinds:
 *  - /cupones/<shop>   : Next.js page; vouchers live in the `self.__next_f.push([1,"..."])` payload
 *                        as `"voucher":{...}` objects, including the real `code`.
 *  - /search?q=...     : community threads as `data-vue3='{"props":{"thread":{...}}}'` attributes.
 *  - /ofertas/<thread> : thread body in `"preparedHtmlDescription":"..."`; roundup threads list
 *                        codes as lines like `* THD15 – 3 medianas a 5 € c/u (Recoger)`.
 */
object ChollometroParser {

    const val BASE = "https://www.chollometro.com"

    // ---------------------------------------------------------------- coupon pages

    fun parseCouponPage(html: String, chain: Chain, now: Long = System.currentTimeMillis()): List<Deal> {
        val flight = buildString {
            var i = 0
            val marker = "self.__next_f.push([1,\""
            while (true) {
                val start = html.indexOf(marker, i)
                if (start < 0) break
                val (text, end) = decodeJsonString(html, start + marker.length - 1) ?: break
                append(text)
                i = end
            }
        }
        val seen = LinkedHashMap<String, JSONObject>()
        var i = 0
        val key = "\"voucher\":{"
        while (true) {
            val at = flight.indexOf(key, i)
            if (at < 0) break
            val objStart = at + key.length - 1
            val objEnd = matchBrace(flight, objStart)
            i = if (objEnd > 0) objEnd else at + key.length
            if (objEnd < 0) continue
            val o = runCatching { JSONObject(flight.substring(objStart, objEnd)) }.getOrNull() ?: continue
            val id = o.optStringOrNull("idPool") ?: continue
            if (o.optStringOrNull("title") == null) continue
            seen[id] = o
        }
        val pageUrl = "$BASE/cupones/${chain.couponSlug}"
        return seen.values.mapNotNull { o ->
            val end = o.optStringOrNull("endTime")?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }
            if (end != null && end < now) return@mapNotNull null
            if (!o.optBoolean("published", true)) return@mapNotNull null
            val title = o.getString("title").cleanRsc()
            val caption = listOfNotNull(o.optStringOrNull("caption1"), o.optStringOrNull("caption2"))
                .joinToString(" ").cleanRsc().takeIf { it.isNotBlank() }
            val terms = (o.optStringOrNull("termsAndConditions") ?: o.optStringOrNull("description"))?.cleanRsc()
            val code = o.optStringOrNull("code")?.cleanRsc()?.trim()
            val verified = o.optJSONObject("voucherVerificationLiveHistory")?.optStringOrNull("status") == "verified"
            val text = "$title ${terms.orEmpty()}"
            Deal(
                id = "cup:${o.getString("idPool")}",
                chain = chain,
                source = Source.COUPON_PAGE,
                title = title,
                code = code,
                priceLabel = caption,
                price = caption?.let { Classifier.firstPrice(it) } ?: Classifier.firstPrice(title),
                details = terms,
                url = pageUrl,
                expiresAt = end,
                temperature = null,
                verified = verified,
                size = Classifier.size(text),
                zone = Zone.NATIONAL, // chain-wide coupon ("tiendas adheridas")
                channel = Classifier.channel(text),
            )
        }
    }

    // ---------------------------------------------------------------- search results

    data class ThreadInfo(val deal: Deal, val isRoundup: Boolean, val slugUrl: String)

    fun parseSearch(html: String, chain: Chain, now: Long = System.currentTimeMillis()): List<ThreadInfo> {
        val out = mutableListOf<ThreadInfo>()
        val marker = "data-vue3='"
        var i = 0
        while (true) {
            val start = html.indexOf(marker, i)
            if (start < 0) break
            val end = html.indexOf('\'', start + marker.length)
            if (end < 0) break
            i = end + 1
            val raw = html.substring(start + marker.length, end)
            if (!raw.contains("&quot;thread&quot;") && !raw.contains("\"thread\"")) continue
            val t = runCatching { JSONObject(unescapeHtml(raw)).getJSONObject("props").getJSONObject("thread") }
                .getOrNull() ?: continue
            val merchant = t.optJSONObject("merchant")?.optStringOrNull("merchantName")
            if (!chain.matchesMerchant(merchant)) continue
            if (t.optBoolean("isExpired") || t.optBoolean("isGone")) continue
            if (t.optStringOrNull("deletedAt") != null) continue
            val threadId = t.optStringOrNull("threadId") ?: continue
            val title = t.optString("title")
            val desc = t.optStringOrNull("listCardDescription")
            val endTs = t.optJSONObject("endDate")?.let { if (it.isNull("timestamp")) null else it.optLong("timestamp") }
                ?.takeIf { it > 0 }?.times(1000)
            if (endTs != null && endTs < now) continue
            val isNational = t.optJSONObject("selectedLocations")?.optBoolean("isNational")
            val text = "$title ${desc.orEmpty()}"
            val url = "$BASE/ofertas/${t.optString("titleSlug")}-$threadId"
            // The API often leaves "price" empty even when the title states it ("3 medianas 7 € c/u").
            val price = (if (t.isNull("price") || !t.has("price")) null else t.optDouble("price").takeIf { !it.isNaN() && it > 0 })
                ?: Classifier.firstPrice(title)
            val code = if (t.optBoolean("isVoucherCodeHidden")) null else t.optStringOrNull("voucherCode")?.trim()
            val deal = Deal(
                id = "thr:$threadId",
                chain = chain,
                source = Source.COMMUNITY,
                title = title,
                code = code,
                priceLabel = price?.let { formatEuro(it) },
                price = price,
                details = desc,
                url = url,
                expiresAt = endTs,
                temperature = t.optDouble("temperature").takeIf { !it.isNaN() }?.toInt(),
                verified = false,
                size = Classifier.size(text),
                zone = Classifier.zone(text, isNational),
                channel = Classifier.channel(text),
            )
            out += ThreadInfo(deal, isRoundup(title), url)
        }
        return out
    }

    fun isRoundup(title: String): Boolean {
        val t = Classifier.normalize(title)
        return listOf("recopilatorio", "cupones activos", "codigos", "todos los cupones", "cupones y ofertas", "descuentos en")
            .any { it in t }
    }

    // ---------------------------------------------------------------- roundup thread bodies

    private val MONTHS = listOf(
        "enero", "febrero", "marzo", "abril", "mayo", "junio", "julio",
        "agosto", "septiembre", "octubre", "noviembre", "diciembre",
    )
    private val monthAlt = MONTHS.joinToString("|")
    private val HEADING = Regex("^(?:($monthAlt)\\s*[-–/y]+\\s*)?($monthAlt)\\s+(20\\d\\d)\\s*:?$")
    private val CODE_LINE = Regex("^[*•·\\-\\s]*([A-Z0-9]{4,16})\\s*[–—:\\-]+\\s*(.+)$")

    /** Pulls every code listed in a roundup thread; drops codes listed under past months. */
    fun parseRoundup(html: String, parent: Deal, today: LocalDate = LocalDate.now()): List<Deal> {
        val key = "\"preparedHtmlDescription\":\""
        val at = html.indexOf(key)
        if (at < 0) return emptyList()
        val (body, _) = decodeJsonString(html, at + key.length - 1) ?: return emptyList()
        val lines = htmlToText(body).lines().map { it.trim() }.filter { it.isNotEmpty() }

        var periodEnd: LocalDate? = null
        var section: SizeFit? = null
        var sectionChannel: Channel = Channel.ANY // "Otras opciones a domicilio:" etc. // size implied by the current section heading ("MEDIANAS", "TAMAÑO FAMILIAR"...)
        val byCode = LinkedHashMap<String, Deal>()
        for (line in lines) {
            val norm = Classifier.normalize(line)
            HEADING.find(norm)?.let { m ->
                val month = MONTHS.indexOf(m.groupValues[2]) + 1
                val year = m.groupValues[3].toInt()
                periodEnd = LocalDate.of(year, month, 1).plusMonths(1).minusDays(1)
                section = null
                sectionChannel = Channel.ANY
                return@let
            }
            if (HEADING.matches(norm)) continue
            val m = CODE_LINE.find(line)
            if (m == null) {
                if (isSectionHeading(line)) {
                    section = when {
                        "median" in norm -> SizeFit.MEDIUM
                        "familiar" in norm || "individual" in norm -> SizeFit.OTHER
                        else -> null
                    }
                    sectionChannel = Classifier.channel(line)
                }
                continue
            }
            val code = m.groupValues[1]
            if (code.none { it.isLetter() } || code.length < 4) continue
            val what = m.groupValues[2].trim()
            val end = periodEnd
            if (end != null && end.isBefore(today)) continue
            val expires = end?.atTime(23, 59)?.atZone(ZoneId.of("Europe/Madrid"))?.toInstant()?.toEpochMilli()
                ?: parent.expiresAt
            val text = what
            val deal = Deal(
                id = "rnd:${parent.id.removePrefix("thr:")}:$code",
                chain = parent.chain,
                source = Source.ROUNDUP,
                title = what,
                code = code,
                priceLabel = Classifier.firstPrice(what)?.let { formatEuro(it) },
                price = Classifier.firstPrice(what),
                details = "Del recopilatorio: ${parent.title}",
                url = parent.url,
                expiresAt = expires,
                temperature = parent.temperature,
                verified = false,
                size = sizeInSection(text, section),
                zone = if (parent.zone == Zone.ELSEWHERE) Zone.ELSEWHERE else
                    Classifier.zone(text, null).takeIf { it != Zone.UNKNOWN } ?: parent.zone,
                channel = Classifier.channel(text).takeIf { it != Channel.ANY } ?: sectionChannel,
            )
            val prev = byCode[code]
            if (prev == null || (prev.expiresAt ?: 0) < (expires ?: 0)) byCode[code] = deal
        }
        return byCode.values.toList()
    }

    private fun isSectionHeading(line: String): Boolean {
        if (line.length > 60 || line.startsWith("(") || line.contains("http") || line.contains(".com")) return false
        val letters = line.filter { it.isLetter() }
        if (letters.isEmpty()) return false
        val upper = letters.count { it.isUpperCase() }.toDouble() / letters.length
        val startsWithCapsWord = Regex("^[A-ZÁÉÍÓÚÑ]{4,}\\b").containsMatchIn(line)
        return line.trimEnd().endsWith(":") || upper > 0.6 || startsWithCapsWord
    }

    private fun sizeInSection(text: String, section: SizeFit?): SizeFit {
        val own = Classifier.size(text)
        return when {
            own == SizeFit.MEDIUM -> own
            section == SizeFit.MEDIUM && own != SizeFit.OTHER -> SizeFit.MEDIUM
            // "2x5,50€ cada una" under MEDIANAS: unit-priced pizzas, not drinks/sides
            section == SizeFit.MEDIUM && Regex("\\d\\s*x\\s*\\d").containsMatchIn(text) -> SizeFit.MEDIUM
            section == SizeFit.OTHER -> SizeFit.OTHER
            else -> own
        }
    }

    // ---------------------------------------------------------------- helpers

    /**
     * Decodes a JSON/JS double-quoted string literal starting at [quoteAt] (the opening quote).
     * Returns the decoded text and the index just past the closing quote.
     */
    fun decodeJsonString(s: String, quoteAt: Int): Pair<String, Int>? {
        if (quoteAt >= s.length || s[quoteAt] != '"') return null
        val sb = StringBuilder()
        var i = quoteAt + 1
        while (i < s.length) {
            val c = s[i]
            when (c) {
                '"' -> return sb.toString() to i + 1
                '\\' -> {
                    if (i + 1 >= s.length) return null
                    when (val e = s[i + 1]) {
                        'n' -> sb.append('\n'); 't' -> sb.append('\t'); 'r' -> sb.append('\r')
                        'b' -> sb.append('\b'); 'f' -> sb.append('\u000C')
                        'u' -> {
                            if (i + 6 > s.length) return null
                            sb.append(s.substring(i + 2, i + 6).toInt(16).toChar()); i += 4
                        }
                        else -> sb.append(e)
                    }
                    i += 2
                }
                else -> { sb.append(c); i++ }
            }
        }
        return null
    }

    /** Index just past the `}` matching the `{` at [open], honouring JSON strings. -1 if unbalanced. */
    fun matchBrace(s: String, open: Int): Int {
        var depth = 0
        var inStr = false
        var i = open
        while (i < s.length) {
            val c = s[i]
            if (inStr) {
                if (c == '\\') i++ else if (c == '"') inStr = false
            } else when (c) {
                '"' -> inStr = true
                '{' -> depth++
                '}' -> { depth--; if (depth == 0) return i + 1 }
            }
            i++
        }
        return -1
    }

    fun unescapeHtml(s: String): String {
        if ('&' !in s) return s
        val sb = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '&') {
                val semi = s.indexOf(';', i)
                if (semi in (i + 2)..(i + 10)) {
                    val ent = s.substring(i + 1, semi)
                    val rep: String? = when {
                        ent == "quot" -> "\""; ent == "amp" -> "&"; ent == "lt" -> "<"; ent == "gt" -> ">"
                        ent == "apos" -> "'"; ent == "nbsp" -> " "; ent == "euro" -> "€"
                        ent.startsWith("#x") || ent.startsWith("#X") -> ent.substring(2).toIntOrNull(16)?.let { String(Character.toChars(it)) }
                        ent.startsWith("#") -> ent.substring(1).toIntOrNull()?.let { String(Character.toChars(it)) }
                        else -> null
                    }
                    if (rep != null) { sb.append(rep); i = semi + 1; continue }
                }
            }
            sb.append(c); i++
        }
        return sb.toString()
    }

    fun htmlToText(html: String): String =
        unescapeHtml(
            html.replace(Regex("(?i)<br\\s*/?>"), "\n")
                .replace(Regex("(?i)</(p|div|li|h\\d)>"), "\n")
                .replace(Regex("<[^>]*>"), "")
        )

    /** React Server Components encode long strings as "$xx" references; treat them as absent. */
    private fun String.cleanRsc(): String = if (startsWith("$") && length < 8) "" else this

    fun formatEuro(v: Double): String =
        if (v % 1.0 == 0.0) "${v.toInt()}€" else String.format(java.util.Locale.US, "%.2f€", v).replace('.', ',')
}
