package dev.javierih.pizzahack.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import dev.javierih.pizzahack.data.Chain
import dev.javierih.pizzahack.data.ChollometroParser
import dev.javierih.pizzahack.data.Deal
import dev.javierih.pizzahack.data.visible
import dev.javierih.pizzahack.data.PicodiParser
import dev.javierih.pizzahack.data.DiscoupParser
import dev.javierih.pizzahack.data.dedupeDeals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Real deals parsed from pages captured 2026-12-08, shared by the screenshot and README tests. */
private object SampleData

private fun res(name: String) = SampleData::class.java.classLoader!!.getResource(name)!!.readText()

internal val allDeals: List<Deal> by lazy {
    val dominos = ChollometroParser.parseCouponPage(res("coupons_dominos.html"), Chain.DOMINOS)
    val papa = ChollometroParser.parseCouponPage(res("coupons_papajohns.html"), Chain.PAPA_JOHNS)
    val threads = ChollometroParser.parseSearch(res("search_dominos.html"), Chain.DOMINOS)
    val mega = threads.first { it.deal.id == "thr:2038611" }
    val roundup = ChollometroParser.parseRoundup(res("thread_mega.html"), mega.deal)
    val picodi = PicodiParser.parse(res("picodi_pizzahut.html"), Chain.PIZZA_HUT) +
        PicodiParser.parse(res("picodi_papajohns.html"), Chain.PAPA_JOHNS)
    val discoup = DiscoupParser.parse(res("discoup_telepizza.html"), Chain.TELEPIZZA)
    dedupeDeals(dominos + papa + threads.map { it.deal } + roundup + picodi + discoup)
}

internal val noop = object : Actions {
    override fun scan() {}
    override fun selectChain(c: Chain?) {}
    override fun toggleMedium() {}
    override fun toggleZones() {}
    override fun toggleCodes() {}
    override fun toggleDelivery() {}
    override fun copy(code: String) {}
    override fun open(url: String) {}
    override fun findStore(c: Chain) {}
    override fun toggleUsed(id: String) {}
    override fun toggleSite(site: dev.javierih.pizzahack.data.Site) {}
    override fun setLocation(loc: dev.javierih.pizzahack.data.Location) {}
}

internal fun state(chain: Chain? = null, onlyCodes: Boolean = false) = UiState(
    deals = allDeals.distinctBy { it.code ?: it.id }.visible(true, true, onlyCodes, chain, onlyDelivery = true),
    totalCount = allDeals.size,
    chain = chain,
    onlyCodes = onlyCodes,
    lastScan = System.currentTimeMillis() - 3 * 60_000,
    log = listOf("DMN cupones: 11", "DMN chollos: 19", "DMN recopilatorio #2038611: 22 códigos", "PPJ cupones: 10"),
)

/** Renders the real UI with data parsed from real Chollometro pages (captured 2026-12-08). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xxhdpi", application = android.app.Application::class)
class ScreenshotTest {

    @get:Rule val compose = createComposeRule()

    @Test fun home() {
        compose.setContent { PizzaTheme { MainScreen(state(), noop, animate = false) } }
        compose.onRoot().captureRoboImage("screenshots/01_home.png")
    }

    @Test fun dominosCodesOnly() {
        compose.setContent { PizzaTheme { MainScreen(state(Chain.DOMINOS, onlyCodes = true), noop, animate = false) } }
        compose.onRoot().captureRoboImage("screenshots/02_dominos_codes.png")
    }

    @Test fun pizzaHut() {
        compose.setContent { PizzaTheme { MainScreen(state(Chain.PIZZA_HUT), noop, animate = false) } }
        compose.onRoot().captureRoboImage("screenshots/04_pizza_hut.png")
    }

    @Test fun expandedCard() {
        val deal = allDeals.first { it.code == "THD15" }
        compose.setContent {
            PizzaTheme {
                Box(Modifier.fillMaxWidth().background(Neon.Void).neonGrid().crt().padding(12.dp)) {
                    DealCard(deal, used = false, actions = noop)
                }
            }
        }
        compose.onNodeWithText("Llévate 3 pizzas", substring = true).performClick()
        compose.onRoot().captureRoboImage("screenshots/03_card_expanded.png")
    }

    @Test fun locationEditor() {
        compose.setContent { PizzaTheme { MainScreen(state(), noop, animate = false) } }
        compose.onNodeWithText("[EDITAR]", substring = true).performClick()
        compose.onRoot().captureRoboImage("screenshots/05_location.png")
    }
}
