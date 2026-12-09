package dev.javierih.pizzahack.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** Fixtures are real Chollometro pages captured on 2026-12-08. */
class ChollometroParserTest {

    private fun res(name: String) = javaClass.classLoader!!.getResource(name)!!.readText()
    private val dec8 = LocalDate.of(2026, 12, 8)
    private val dec8Millis = dec8.atStartOfDay(ZoneId.of("Europe/Madrid")).toInstant().toEpochMilli()

    @Test fun couponPage_extractsRealCodes() {
        val deals = ChollometroParser.parseCouponPage(res("coupons_dominos.html"), Chain.DOMINOS, dec8Millis)
        deals.forEach { println("${it.code} | ${it.priceLabel} | ${it.size} | ${it.title}") }
        val thd15 = deals.single { it.code == "THD15" }
        assertEquals(SizeFit.MEDIUM, thd15.size)
        assertEquals(Channel.PICKUP, thd15.channel)
        assertNotNull(deals.singleOrNull { it.code == "FRGRT" })
        assertTrue(deals.none { it.isExpiredAt(dec8Millis) })
    }

    @Test fun couponPage_papaJohns() {
        val deals = ChollometroParser.parseCouponPage(res("coupons_papajohns.html"), Chain.PAPA_JOHNS, dec8Millis)
        val code = deals.single { it.code == "PRIMERPEDIDOAPP" }
        assertTrue(code.verified)
        assertTrue(deals.size >= 6)
    }

    @Test fun search_keepsOnlyChainThreads() {
        val threads = ChollometroParser.parseSearch(res("search_dominos.html"), Chain.DOMINOS, dec8Millis)
        threads.forEach { println("${it.isRoundup} ${it.deal.zone} ${it.deal.code} | ${it.deal.title}") }
        assertTrue(threads.isNotEmpty())
        assertTrue(threads.all { it.deal.chain == Chain.DOMINOS })
        assertTrue(threads.any { it.isRoundup && it.deal.id == "thr:2038611" })
    }

    @Test fun roundup_extractsCurrentCodesOnly() {
        val parent = ChollometroParser.parseSearch(res("search_dominos.html"), Chain.DOMINOS, dec8Millis)
            .first { it.deal.id == "thr:2038611" }.deal
        val codes = ChollometroParser.parseRoundup(res("thread_mega.html"), parent, dec8)
        codes.forEach { println("${it.code} | ${it.size} | ${it.title}") }
        val byCode = codes.associateBy { it.code }
        assertTrue("THD750" in byCode)          // listed under Diciembre 2026
        assertTrue("THD550" in byCode)          // listed under Enero 2027
        assertFalse("THD599" in byCode)         // only listed under Noviembre 2026 -> expired
        assertEquals(SizeFit.MEDIUM, byCode["THD777"]!!.size)
        assertEquals(Channel.DELIVERY, byCode["THD777"]!!.channel)   // "(Domicilio)"
        assertEquals(Channel.PICKUP, byCode["THD550"]!!.channel)     // "(Recoger)"
        assertEquals(Channel.DELIVERY, byCode["LUDO119"]!!.channel)  // under "Otras opciones a domicilio:"
        assertEquals(SizeFit.MEDIUM, byCode["ISIC7"]!!.size)      // under "MEDIANAS" heading
        assertEquals(SizeFit.OTHER, byCode["PT199"]!!.size)       // patatas
        assertEquals(SizeFit.OTHER, byCode["CHOLLO3"]!!.size)     // under "TAMAÑO FAMILIAR"
    }

    @Test fun classifier() {
        assertEquals(SizeFit.MEDIUM, Classifier.size("3 medianas a 7 € c/u"))
        assertEquals(SizeFit.OTHER, Classifier.size("Familiar Clazzica por 12,99 €"))
        assertEquals(SizeFit.OTHER, Classifier.size("¡Disfruta de tu pedido con cervezas 2x1!"))
        assertEquals(SizeFit.GENERIC, Classifier.size("50% de descuento en toda la carta"))
        assertEquals(Zone.LOCAL, Classifier.zone("Pizza gratis en Madrid", false, Location.DEFAULT.terms()))
        val bcn = Location("Barcelona", "08001", "Cataluña").terms()
        assertEquals(Zone.LOCAL, Classifier.zone("2x1 en Telepizza Barcelona", false, bcn))
        assertEquals(Zone.ELSEWHERE, Classifier.zone("Pizza gratis en Madrid", false, bcn))
        assertEquals(Zone.ELSEWHERE, Classifier.zone("Pizza GRATIS en Telepizza (Acera del Darro, Granada)", false))
        assertEquals(5.95, Classifier.firstPrice("Pizzas medianas a 5,95€")!!, 0.001)
        assertEquals(Channel.PICKUP, Classifier.channel("Oferta disponible en restaurante, ven con tu jersey"))
        assertEquals(Channel.PICKUP, Classifier.channel("PROMOCIÓN BUFFET DE DOMINO'S - Miercoles"))
        assertEquals(Channel.DELIVERY, Classifier.channel("Cupones activos (A domicilio y Recoger)"))
        assertEquals(Channel.ANY, Classifier.channel("2x1 en todas las pizzas"))
    }

    private fun Deal.isExpiredAt(now: Long) = expiresAt != null && expiresAt < now
}
