package dev.javierih.pizzahack.data

import org.json.JSONObject

/** The four chains we track. [merchantNames] match Chollometro's `merchantName` field. */
enum class Chain(
    val label: String,
    val short: String,
    val couponSlug: String?,       // chollometro.com/cupones/<slug>; null = no coupon page
    val searchQuery: String,
    val merchantNames: List<String>,
    val website: String,
    val color: Long,
) {
    TELEPIZZA("Telepizza", "TPZ", "telepizza.es", "telepizza", listOf("telepizza"),
        "https://www.telepizza.es/", 0xFFFF2E4D),
    DOMINOS("Domino's", "DMN", "dominospizza.es", "domino's", listOf("domino's pizza", "domino's", "dominos"),
        "https://www.dominospizza.es/es/", 0xFF00B3FF),
    PAPA_JOHNS("Papa John's", "PPJ", "papajohns.es", "papa john's", listOf("papa john's", "papa johns"),
        "https://www.papajohns.es/", 0xFF39FF14),
    CARLOS("Pizzerías Carlos", "CRL", null, "pizzerias carlos", listOf("pizzerías carlos", "pizzerias carlos", "pizzería carlos"),
        "https://www.pizzeriascarlos.es/", 0xFFFFD500),
    // No Chollometro coupon page exists for Pizza Hut; only community threads (merchant "Pizza Hut").
    PIZZA_HUT("Pizza Hut", "PHT", null, "pizza hut", listOf("pizza hut"),
        "https://www.pizzahut.es/", 0xFFB026FF);

    fun matchesMerchant(name: String?): Boolean =
        name != null && merchantNames.any { it.equals(name.trim(), ignoreCase = true) }
}

/** Where the deal came from. */
enum class Source(val tag: String) {
    COUPON_PAGE("CUPON"),      // Chollometro's curated coupon page for the chain
    COMMUNITY("CHOLLO"),       // A community thread
    ROUNDUP("RECOPILATORIO"),  // A code pulled out of a "megarecopilatorio" thread body
}

/** Does the deal apply to medium pizzas? */
enum class SizeFit(val tag: String, val rank: Int) {
    MEDIUM("MEDIANA", 0),      // explicitly mentions medianas
    GENERIC("GENERAL", 1),     // whole-order / all-pizza discount, size not restricted
    OTHER("OTRO", 2),          // family-only, drinks, starters, etc.
}

/** Can it be used in Madrid? */
enum class Zone(val tag: String) {
    NATIONAL("NACIONAL"),
    MADRID("MADRID"),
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
    val pickupOnly: Boolean,
    val firstSeen: Long = System.currentTimeMillis(),
) {
    val isExpired: Boolean get() = expiresAt != null && expiresAt < System.currentTimeMillis()

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("chain", chain.name); put("source", source.name); put("title", title)
        put("code", code); put("priceLabel", priceLabel); put("price", price); put("details", details)
        put("url", url); put("expiresAt", expiresAt); put("temperature", temperature)
        put("verified", verified); put("size", size.name); put("zone", zone.name)
        put("pickupOnly", pickupOnly); put("firstSeen", firstSeen)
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
            zone = Zone.valueOf(o.getString("zone")),
            pickupOnly = o.optBoolean("pickupOnly"),
            firstSeen = o.optLong("firstSeen", System.currentTimeMillis()),
        )
    }
}

internal fun JSONObject.optStringOrNull(key: String): String? =
    if (!has(key) || isNull(key)) null else getString(key).takeIf { it.isNotBlank() && it != "null" }
