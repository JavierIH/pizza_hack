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
            val coupons = c.couponSlug?.let { ChollometroParser.parseCouponPage(get("${ChollometroParser.BASE}/cupones/$it"), c) }.orEmpty()
            val threads = ChollometroParser.parseSearch(get("${ChollometroParser.BASE}/search?q=" + URLEncoder.encode(c.searchQuery, "UTF-8")), c)
            val roundups = threads.filter { it.isRoundup }.take(3).flatMap { ChollometroParser.parseRoundup(get(it.slugUrl), it.deal) }
            val all = coupons + threads.map { it.deal } + roundups
            val mid = all.visible(true, true, false, null)
            println("LIVE ${c.short}: cupones=${coupons.size} chollos=${threads.size} recop=${roundups.size} -> visibles=${mid.size} con código=${mid.count { it.code != null }}")
            mid.filter { it.code != null }.take(4).forEach { println("LIVE    ${it.code} | ${it.zone} | ${it.title.take(60)}") }
        }
    }
}
