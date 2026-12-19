package dev.javierih.pizzahack.data

import org.json.JSONObject

/**
 * The chains we track. [merchantNames] match Chollometro's `merchantName`; [keywords] are normalized (lowercase, no
 * accents) words used to spot the chain in free text (Telegram); slugs are each site's page for the chain.
 */
enum class Chain(
    val label: String,
    val short: String,
    val couponSlug: String?,       // chollometro.com/cupones/<slug>
    val searchQuery: String,
    val merchantNames: List<String>,
    val keywords: List<String>,
    val picodiSlug: String?,       // picodi.com/es/<slug>
    val discoupSlug: String?,      // discoup.com/es/ofertas-codigo-descuento-<slug>.html
    val website: String,
    val color: Long,
) {
    TELEPIZZA("Telepizza", "TPZ", "telepizza.es", "telepizza", listOf("telepizza"),
        listOf("telepizza"), "telepizza", "telepizza",
        "https://www.telepizza.es/", 0xFFFF2E4D),
    DOMINOS("Domino's", "DMN", "dominospizza.es", "domino's", listOf("domino's pizza", "domino's", "dominos"),
        listOf("domino"), "domino-s-pizza", null,
        "https://www.dominospizza.es/es/", 0xFF00B3FF),
    PAPA_JOHNS("Papa John's", "PPJ", "papajohns.es", "papa john's", listOf("papa john's", "papa johns"),
        listOf("papa john"), "papajohns", "papa-johns",
        "https://www.papajohns.es/", 0xFF39FF14),
    CARLOS("Pizzerías Carlos", "CRL", null, "pizzerias carlos", listOf("pizzerías carlos", "pizzerias carlos", "pizzería carlos"),
        listOf("pizzeria carlos", "pizzerias carlos"), null, null,
        "https://www.pizzeriascarlos.es/", 0xFFFFD500),
    PIZZA_HUT("Pizza Hut", "PHT", null, "pizza hut", listOf("pizza hut"),
        listOf("pizza hut", "pizzahut"), "pizzahut", null,
        "https://www.pizzahut.es/", 0xFFB026FF);

    fun matchesMerchant(name: String?): Boolean =
        name != null && merchantNames.any { it.equals(name.trim(), ignoreCase = true) }
}

/** Where the deal came from. [site] groups sources for the on/off toggles; lower [priority] wins on duplicates. */
enum class Source(val tag: String, val site: Site, val priority: Int) {
    COUPON_PAGE("CUPON", Site.CHOLLOMETRO, 0),      // Chollometro's curated coupon page for the chain
    COMMUNITY("CHOLLO", Site.CHOLLOMETRO, 1),       // A community thread
    ROUNDUP("RECOPILATORIO", Site.CHOLLOMETRO, 2),  // A code pulled out of a "megarecopilatorio" thread body
    PICODI("PICODI", Site.PICODI, 3),
    DISCOUP("DISCOUP", Site.DISCOUP, 4),
    TELEGRAM("TELEGRAM", Site.TELEGRAM, 5),
}

enum class Site(val label: String) {
    CHOLLOMETRO("CHOLLOMETRO"), PICODI("PICODI"), DISCOUP("DISCOUP"), TELEGRAM("TELEGRAM"),
}

/** Does the deal apply to medium pizzas? */
enum class SizeFit(val tag: String, val rank: Int) {
    MEDIUM("MEDIANA", 0),      // explicitly mentions medianas
    GENERIC("GENERAL", 1),     // whole-order / all-pizza discount, size not restricted
    OTHER("OTRO", 2),          // family-only, drinks, starters, etc.
}

/** How the order is fulfilled. */
enum class Channel(val tag: String?) {
    DELIVERY("DOMICILIO"),   // explicitly delivery (may also allow pickup)
    PICKUP("RECOGER/LOCAL"), // pickup or eat-in only
    ANY(null),               // not stated (e.g. a generic order code)
}

/** Can it be used in the user's [Location]? */
enum class Zone(val tag: String) {
    NATIONAL("NACIONAL"),
    LOCAL("TU ZONA"),
    UNKNOWN("VERIFICAR ZONA"),
    ELSEWHERE("OTRA ZONA"),
}

data class Deal(
    val id: String,
    val chain: Chain,
    val source: Source,
    val title: String,
    val code: String?,
    val priceLabel: String?,       // e.g. "5€ Promo", "3x1"
    val price: Double?,            // numeric price when known (for sorting)
    val details: String?,          // conditions / description
    val url: String,
    val expiresAt: Long?,          // epoch millis
    val temperature: Int?,         // community "heat"
    val verified: Boolean,
    val size: SizeFit,
    val zone: Zone,
    val channel: Channel,
    val firstSeen: Long = System.currentTimeMillis(),
    val postedAt: Long? = null,    // when a message/post was published (Telegram), shown instead of an expiry
) {
    val hasPrice: Boolean get() = price != null && price > 0
    val isExpired: Boolean get() = expiresAt != null && expiresAt < System.currentTimeMillis()

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("chain", chain.name); put("source", source.name); put("title", title)
        put("code", code); put("priceLabel", priceLabel); put("price", price); put("details", details)
        put("url", url); put("expiresAt", expiresAt); put("temperature", temperature)
        put("verified", verified); put("size", size.name); put("zone", zone.name)
        put("channel", channel.name); put("firstSeen", firstSeen); put("postedAt", postedAt)
    }

    companion object {
        fun fromJson(o: JSONObject) = Deal(
            id = o.getString("id"),
            chain = Chain.valueOf(o.getString("chain")),
            source = Source.valueOf(o.getString("source")),
            title = o.getString("title"),
            code = o.optStringOrNull("code"),
            priceLabel = o.optStringOrNull("priceLabel"),
            price = if (o.isNull("price") || !o.has("price")) null else o.getDouble("price"),
            details = o.optStringOrNull("details"),
            url = o.getString("url"),
            expiresAt = if (o.isNull("expiresAt") || !o.has("expiresAt")) null else o.getLong("expiresAt"),
            temperature = if (o.isNull("temperature") || !o.has("temperature")) null else o.getInt("temperature"),
            verified = o.optBoolean("verified"),
            size = SizeFit.valueOf(o.getString("size")),
            zone = runCatching { Zone.valueOf(o.getString("zone")) }
                .getOrElse { if (o.optString("zone") == "MADRID") Zone.LOCAL else Zone.UNKNOWN },
            channel = runCatching { Channel.valueOf(o.getString("channel")) }
                .getOrElse { if (o.optBoolean("pickupOnly")) Channel.PICKUP else Channel.ANY },
            firstSeen = o.optLong("firstSeen", System.currentTimeMillis()),
            postedAt = if (o.isNull("postedAt") || !o.has("postedAt")) null else o.getLong("postedAt"),
        )
    }
}

/** Where the user orders from (editable in the app). Deals mentioning it are tagged [Zone.LOCAL]. */
data class Location(val city: String, val postalCode: String, val region: String = "") {
    val label: String get() = city.trim().uppercase() + if (postalCode.isBlank()) "" else " [${postalCode.trim()}]"

    /** Normalized words that mark a deal as local: city, postal code and region (province / comunidad). */
    fun terms(): List<String> =
        listOf(city, postalCode, region).map { Classifier.normalize(it).trim() }.filter { it.length >= 3 }.distinct()

    companion object {
        val DEFAULT = Location("Madrid", "28001", "Madrid")
    }
}

internal fun JSONObject.optStringOrNull(key: String): String? =
    if (!has(key) || isNull(key)) null else getString(key).takeIf { it.isNotBlank() && it != "null" }
