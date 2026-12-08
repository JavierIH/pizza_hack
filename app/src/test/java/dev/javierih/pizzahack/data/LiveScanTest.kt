package dev.javierih.pizzahack.data

import org.junit.Assume.assumeTrue
import org.junit.Test
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Hits the real site. Run with: LIVE=1 ./gradlew :app:testDebugUnitTest --tests '*LiveScanTest*' */
class LiveScanTest {
    private fun get(u: String): String = (URL(u).openConnection() as HttpURLConnection).run {
        setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/130 Mobile Safari/537.36")
        inputStream.bufferedReader().readText()
    }

    @Test fun scanAllChains() {
        assumeTrue(System.getenv("LIVE") != null)
        for (c in Chain.entries) {
            val b = ChollometroParser.BASE
            val src = mutableMapOf<String, List<Deal>>()
            src["chollometro/cupones"] = c.couponSlug?.let { ChollometroParser.parseCouponPage(get("$b/cupones/$it"), c) }.orEmpty()
            val threads = ChollometroParser.parseSearch(get("$b/search?q=" + URLEncoder.encode(c.searchQuery, "UTF-8")), c)
            src["chollometro/chollos"] = threads.map { it.deal }
            src["chollometro/recop"] = threads.filter { it.isRoundup }.take(3).flatMap { ChollometroParser.parseRoundup(get(it.slugUrl), it.deal) }
            src["picodi"] = c.picodiSlug?.let { PicodiParser.parse(get("https://www.picodi.com/es/$it"), c) }.orEmpty()
            src["discoup"] = c.discoupSlug?.let { DiscoupParser.parse(get("https://www.discoup.com/es/ofertas-codigo-descuento-$it.html"), c) }.orEmpty()
            for (ch in DealRepository.TELEGRAM_CHANNELS)
                src["tg/$ch"] = TelegramParser.parse(get("https://t.me/s/$ch?q=" + URLEncoder.encode(c.keywords.first(), "UTF-8")), ch, c)
            val all = dedupeDeals(src.values.flatten())
            val mid = all.visible(true, true, false, null)
            println("LIVE ${c.short}: " + src.entries.joinToString(" ") { "${it.key}=${it.value.size}" } +
                " -> únicos=${all.size} visibles=${mid.size} con código=${mid.count { it.code != null }}")
            mid.take(5).forEach { println("LIVE    [${it.source.tag}] ${it.code ?: "-"} | ${it.priceLabel ?: ""} | ${it.title.take(60)}") }
        }
    }
}
