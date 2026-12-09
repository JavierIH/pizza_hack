package dev.javierih.pizzahack.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import dev.javierih.pizzahack.data.Chain
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Raw frames for the README GIFs, with the animations running on a manual clock.
 * Run with: README_MEDIA=1 ./gradlew :app:recordRoborazziDebug --tests '*ReadmeMediaTest*'
 * then: python3 docs/make_gifs.py
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h2000dp-xxhdpi", application = android.app.Application::class)
class ReadmeMediaTest {

    @get:Rule val compose = createComposeRule()

    @Before fun onlyOnDemand() = assumeTrue(System.getenv("README_MEDIA") != null)

    private fun frame(name: String) = compose.onRoot().captureRoboImage("build/readme-frames/$name.png")

    /** One full glitch cycle (2600 ms) of the header, 80 ms per frame. */
    @Config(qualifiers = "w400dp-h300dp-xxhdpi")
    @Test fun hero() {
        compose.mainClock.autoAdvance = false
        compose.setContent { PizzaTheme { MainScreen(state(), noop, animate = true) } }
        for (i in 0 until 33) {
            compose.mainClock.advanceTimeBy(80)
            frame("hero_%02d".format(i))
        }
    }

    /* Tall renders of each demo scene, cursor on and off; the script pans a phone viewport over them. */
    @Test fun home() = scene("home") { MainScreen(state(), noop, animate = true) }

    @Test fun dominos() = scene("dominos") { MainScreen(state(Chain.DOMINOS, onlyCodes = true), noop, animate = true) }

    @Test fun editor() = scene("editor", click = "[EDITAR]") { MainScreen(state(), noop, animate = true) }

    private fun scene(name: String, click: String? = null, content: @androidx.compose.runtime.Composable () -> Unit) {
        compose.mainClock.autoAdvance = false
        compose.setContent { PizzaTheme { content() } }
        click?.let { compose.onNodeWithText(it, substring = true).performClick() }
        compose.mainClock.advanceTimeBy(100)   // cursor visible
        frame("${name}_on")
        compose.mainClock.advanceTimeBy(300)   // cursor hidden
        frame("${name}_off")
    }
}
