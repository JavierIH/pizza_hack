package dev.javierih.pizzahack.data

import java.text.Normalizer

/** Heuristics that turn free text into size / zone / price info. */
object Classifier {

    fun normalize(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

    private val OTHER_SIZES = listOf("familiar", "individual", "extragrande", " xl", "xxl", "maxi")
    private val NON_PIZZA = listOf(
        "cerveza", "bebida", "refresco", "entrante", "patatas", "nuggets", "magnum", "helado",
        "postre", "pan de ajo", "alitas", "menu minecraft",
    )
    private val GENERIC = listOf(
        "%", "toda la carta", "todas las pizzas", "todas tus pizzas", "todos los tamanos",
        "todas las masas", "2x1", "3x1", "pizza gratis", "pizzas a domicilio", "tu pedido",
    )

    fun size(text: String): SizeFit {
        val t = normalize(text)
        if ("median" in t) return SizeFit.MEDIUM
        val mentionsOtherSize = OTHER_SIZES.any { it in t }
        if (NON_PIZZA.any { it in t } && "pizza" !in t) return SizeFit.OTHER
        if (GENERIC.any { it in t } && !mentionsOtherSize) return SizeFit.GENERIC
        if (NON_PIZZA.any { it in t } || mentionsOtherSize) return SizeFit.OTHER
        return if ("pizza" in t) SizeFit.GENERIC else SizeFit.OTHER
    }

    /** Terms of the user's [Location]; set by [DealRepository] before scanning. */
    @Volatile var home: List<String> = Location.DEFAULT.terms()

    private val ELSEWHERE = listOf(
        "madrid", "barcelona", "valencia", "sevilla", "malaga", "granada", "bilbao", "zaragoza", "murcia",
        "alicante", "cordoba", "valladolid", "vigo", "gijon", "oviedo", "coruna", "pamplona",
        "san sebastian", "donostia", "santander", "cadiz", "almeria", "huelva", "jaen", "badajoz",
        "caceres", "salamanca", "burgos", "leon", "tarragona", "girona", "lleida", "castellon",
        "palma", "mallorca", "ibiza", "canarias", "tenerife", "las palmas", "logrono", "vitoria",
        "albacete", "toledo", "ciudad real", "cuenca", "guadalajara", "segovia", "avila", "soria",
        "zamora", "palencia", "lugo", "ourense", "pontevedra", "huesca", "teruel", "melilla", "ceuta",
        "acera del darro", "san fermin", "niza",
    )

    fun zone(text: String, isNational: Boolean?, home: List<String> = this.home): Zone {
        if (isNational == true) return Zone.NATIONAL
        val t = normalize(text)
        if (home.any { it in t }) return Zone.LOCAL
        if (ELSEWHERE.any { Regex("\\b${Regex.escape(it)}\\b").containsMatchIn(t) }) return Zone.ELSEWHERE
        return Zone.UNKNOWN
    }

    private val DELIVERY = listOf("domicilio", "a casa", "envio", "just eat", "glovo", "uber eats", "delivery")
    private val NOT_DELIVERY = listOf(
        "recoger", "recogida", "en local", "en el local", "en tienda", "restaurante", "consumir en",
        "buffet", "bufet", "come y bebe", "comer y beber", "take away",
    )

    fun channel(text: String): Channel {
        val t = normalize(text)
        return when {
            DELIVERY.any { it in t } -> Channel.DELIVERY
            NOT_DELIVERY.any { it in t } -> Channel.PICKUP
            else -> Channel.ANY
        }
    }

    /** First price-like number in the text ("5,95€", "22,47 €", "6.99€"). */
    fun firstPrice(text: String): Double? =
        Regex("(\\d{1,3}(?:[.,]\\d{1,2})?)\\s*(?:€|eur)").find(text.lowercase())
            ?.groupValues?.get(1)?.replace(',', '.')?.toDoubleOrNull()
}
