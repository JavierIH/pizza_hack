package dev.javierih.pizzahack.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdaterTest {

    // Trimmed from the real /releases/latest response for v0.1.
    private val v01 = """
        {"tag_name":"v0.1","name":"v0.1","draft":false,"prerelease":false,
         "body":"First public release of PIZZA//HACK.",
         "assets":[{"name":"pizza-hack-v0.1.apk",
           "browser_download_url":"https://github.com/JavierIH/pizza_hack/releases/download/v0.1/pizza-hack-v0.1.apk"}]}
    """.trimIndent()

    @Test fun parsesRealRelease() {
        val r = Updater.parseRelease(v01)!!
        assertEquals("0.1", r.version)
        assertEquals("https://github.com/JavierIH/pizza_hack/releases/download/v0.1/pizza-hack-v0.1.apk", r.apkUrl)
        assertEquals("First public release of PIZZA//HACK.", r.notes)
    }

    @Test fun picksTheApkAmongOtherAssets() {
        val json = """{"tag_name":"v0.3","assets":[
            {"name":"checksums.txt","browser_download_url":"https://x/checksums.txt"},
            {"name":"app.APK","browser_download_url":"https://x/app.APK"}]}"""
        assertEquals("https://x/app.APK", Updater.parseRelease(json)!!.apkUrl)
    }

    @Test fun ignoresReleasesWithoutApkOrNotFinal() {
        assertNull(Updater.parseRelease("""{"tag_name":"v0.3","assets":[]}"""))
        assertNull(Updater.parseRelease("""{"tag_name":"v0.3","draft":true,"assets":[{"name":"a.apk","browser_download_url":"u"}]}"""))
        assertNull(Updater.parseRelease("""{"tag_name":"v0.3","prerelease":true,"assets":[{"name":"a.apk","browser_download_url":"u"}]}"""))
        assertNull(Updater.parseRelease("""{"message":"Not Found"}"""))
        assertNull(Updater.parseRelease("not json"))
    }

    @Test fun comparesVersionsNumerically() {
        assertTrue(Updater.isNewer("0.3", "0.2"))
        assertTrue(Updater.isNewer("0.10", "0.9"))
        assertTrue(Updater.isNewer("v1.0", "0.9.9"))
        assertTrue(Updater.isNewer("0.2.1", "0.2"))
        assertFalse(Updater.isNewer("0.2", "0.2"))
        assertFalse(Updater.isNewer("0.2", "0.2.0"))
        assertFalse(Updater.isNewer("0.1", "0.2"))
        assertFalse(Updater.isNewer("0.2-beta", "0.2"))
    }
}
