package dev.javierih.pizzahack.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** Fixtures captured 2026-12-08 from Picodi, Discoup and t.me/s/chollometro. */
class OtherParsersTest {
    private fun res(name: String) = javaClass.classLoader!!.getResource(name)!!.readText()
    private val dec8 = LocalDate.of(2026, 12, 8).atStartOfDay(ZoneId.of("Europe/Madrid")).toInstant().toEpochMilli()

    @Test fun picodi_pizzaHut() {
        val deals = PicodiParser.parse(res("picodi_pizzahut.html"), Chain.PIZZA_HUT, dec8)
        deals.forEach { println("PCD ${it.priceLabel} | ${it.size} | ${it.title}") }
        assertTrue(deals.isNotEmpty())
        assertTrue(deals.none { "cashback" in it.title.lowercase() || "echa un vistazo" in it.title.lowercase() })
        val duo = deals.first { "7,45" in it.title }
        assertEquals(SizeFit.MEDIUM, duo.size)
        assertEquals("7,45 €", duo.priceLabel)
        assertTrue(duo.url.startsWith("https://www.picodi.com/es/pizzahut#cid="))
    }

    @Test fun picodi_papaJohns() {
        val deals = PicodiParser.parse(res("picodi_papajohns.html"), Chain.PAPA_JOHNS, dec8)
        val superDuo = deals.first { "Super Dúo" in it.title }
        assertEquals(10.99, superDuo.price!!, 0.001)
        assertEquals(SizeFit.MEDIUM, superDuo.size) // "2 PIZZAS medianas" is in the description
        assertNull(superDuo.expiresAt)              // "Caduca: En curso" (data-c=2099)
        assertTrue(superDuo.verified)
    }

    @Test fun discoup_telepizza() {
        val deals = DiscoupParser.parse(res("discoup_telepizza.html"), Chain.TELEPIZZA, dec8)
        deals.forEach { println("DCP ${it.priceLabel} | ${it.expiresAt} | ${it.title}") }
        assertTrue(deals.size >= 5)
        assertTrue(deals.all { it.expiresAt != null && it.expiresAt!! > dec8 })
        assertTrue(deals.any { it.priceLabel == "CÓDIGO EN WEB" })
    }

    @Test fun telegram_extractsCodeAndSkipsDigests() {
        val now = LocalDate.of(2026, 10, 25).atStartOfDay(ZoneId.of("Europe/Madrid")).toInstant().toEpochMilli()
        val deals = TelegramParser.parse(res("telegram_chollometro_domino.html"), "chollometro", Chain.DOMINOS, now)
        deals.forEach { println("TG ${it.code} | ${it.title} | ${it.url}") }
        assertTrue(deals.none { "TOP 10" in it.title })
        val p = deals.first { it.code == "PIZZAS499" }
        assertEquals(SizeFit.MEDIUM, p.size)
        assertTrue(p.url.startsWith("https://chollo.to/"))
        assertNotNull(p.postedAt)
        assertNull(p.expiresAt)
    }

    @Test fun telegram_keepsUpToSixMonths() {
        val in4Months = LocalDate.of(2027, 2, 20).atStartOfDay(ZoneId.of("Europe/Madrid")).toInstant().toEpochMilli()
        val in8Months = LocalDate.of(2027, 6, 20).atStartOfDay(ZoneId.of("Europe/Madrid")).toInstant().toEpochMilli()
        val html = res("telegram_chollometro_domino.html")
        assertTrue(TelegramParser.parse(html, "chollometro", Chain.DOMINOS, in4Months).any { it.code == "PIZZAS499" })
        assertTrue(TelegramParser.parse(html, "chollometro", Chain.DOMINOS, in8Months).isEmpty())
    }

    @Test fun telegram_codeExtraction() {
        assertEquals("PIZZAS499", TelegramParser.extractCode("introduce el código PIZZAS499 en la app"))
        assertEquals("THD15", TelegramParser.extractCode("Cupón: THD15"))
        assertNull(TelegramParser.extractCode("Códigos para pedir online, promos por meses"))
        assertNull(TelegramParser.extractCode("código DESCUENTO para todos"))
    }

    @Test fun dedupe_acrossSources() {
        fun d(id: String, src: Source, title: String, code: String? = null, price: Double? = null) =
            Deal(id, Chain.PAPA_JOHNS, src, title, code, null, price, null, "u", null, null, false, SizeFit.MEDIUM, Zone.NATIONAL, Channel.ANY)
        val out = dedupeDeals(listOf(
            d("a", Source.PICODI, "Super Dúo Papa John's: 2 pizzas por 10,99 € cada", price = 10.99),
            d("b", Source.COUPON_PAGE, "Super Dúo: 2 pizzas medianas por 10,99€ cada una", price = 10.99),
            d("c", Source.TELEGRAM, "2 medianas a 5€", code = "THD15"),
            d("d", Source.COUPON_PAGE, "Llévate 3 medianas", code = "THD15"),
            d("e", Source.DISCOUP, "Ahorra un 20% en el combo Papa Web"),
        ))
        assertEquals(listOf("b", "d", "e"), out.map { it.id }.sorted())
    }
}
