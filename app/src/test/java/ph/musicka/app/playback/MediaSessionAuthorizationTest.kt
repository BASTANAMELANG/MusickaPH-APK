package ph.musicka.app.playback

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaSessionAuthorizationTest {

    @Test
    fun `own app and system media controllers are allowed`() {
        assertTrue(isControllerAllowed("ph.musicka.app", "ph.musicka.app", false, false, false))
        assertTrue(isControllerAllowed("com.android.systemui", "ph.musicka.app", false, false, false))
        assertTrue(isControllerAllowed("com.google.android.projection.gearhead", "ph.musicka.app", false, false, false))
    }

    @Test
    fun `automotive and trusted controllers keep working`() {
        assertTrue(isControllerAllowed("vendor.car", "ph.musicka.app", false, true, false))
        assertTrue(isControllerAllowed("vendor.companion", "ph.musicka.app", false, false, true))
        assertTrue(isControllerAllowed("vendor.trusted", "ph.musicka.app", true, false, false))
    }

    @Test
    fun `an app granted media control by the user is allowed`() {
        // Dynamic Island / game-booster apps with notification access, which
        // Media3 reports as untrusted under package visibility.
        assertTrue(isControllerAllowed("app.island", "ph.musicka.app", false, false, false, mediaControlGranted = true))
    }

    @Test
    fun `an unknown third-party app is rejected`() {
        assertFalse(isControllerAllowed("com.example.malware", "ph.musicka.app", false, false, false))
    }
}
