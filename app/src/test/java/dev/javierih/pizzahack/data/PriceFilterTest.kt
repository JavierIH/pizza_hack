package dev.javierih.pizzahack.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PriceFilterTest {

    private fun p(s: String) = Classifier.firstPrice(s)

    @Test fun exactPrices() {
        assertEquals(7.0, p("3 pizzas medianas 7 € c/u de 2 ingredientes")!!, 0.001)
        assertEquals(5.5, p("2x5,50€ cada una para recoger.")!!, 0.001)
        assertEquals(19.98, p("Pide el Dúo Bestial desde 19,98€ y llévate 2 pizzas medianas")!!, 0.001)
        assertEquals(9.95, p("2x1 en medianas por 9,95 EUR")!!, 0.001)
        assertEquals(7.99, p("Oferta - 7,99€ la mediana")!!, 0.001)
    }

    @Test fun promosWithoutPriceHaveNone() {
        assertNull(p("3x1 a domicilio."))
        assertNull(p("Aprovecha el 2x1 en tus pizzas favoritas con este descuento Telepizza"))
        assertNull(p("Oferta Pizza Hut: 50% de descuento en todas tus pizzas"))
    }

    @Test fun discountsAndApproximationsAreNotPrices() {
        assertNull(p("3x1 (sale en torno a 35€ en Clazzicas)."))
        assertNull(p("5€ de descuento en pedidos a domicilio"))
        assertNull(p("Código -3€ en tu pedido"))
        assertNull(p("Ahorra 4€ en tu pedido"))
        assertNull(p("Cupón descuento de 6€ en medianas"))
        assertEquals(8.0, p("Ahorra 4€: 2 medianas por 8€")!!, 0.001)
    }

    @Test fun onlyPricedHidesDealsWithoutPrice() {
        fun deal(id: String, price: Double?) = Deal(
            id = id, chain = Chain.DOMINOS, source = Source.COMMUNITY, title = id, code = null, priceLabel = null,
            price = price, details = null, url = "", expiresAt = null, temperature = null, verified = false,
            size = SizeFit.MEDIUM, zone = Zone.LOCAL, channel = Channel.DELIVERY,
        )
        val all = listOf(deal("3x1", null), deal("7€", 7.0), deal("zero", 0.0))
        assertEquals(listOf("7€"), all.visible(true, true, false, null, onlyPriced = true).map { it.id })
        assertEquals(3, all.visible(true, true, false, null, onlyPriced = false).size)
    }
}
