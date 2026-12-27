package ph.musicka.app.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ph.musicka.app.data.model.Song

class TrackLogRedactionTest {

    @Test
    fun `signed media URL parameters are redacted`() {
        val text = redactSensitive("https://rr1.googlevideo.com/a?itag=251&sig=SECRET&pot=TOKEN&expire=1")
        assertFalse(text.contains("SECRET"))
        assertFalse(text.contains("TOKEN"))
        assertTrue(text.contains("sig=[REDACTED]"))
    }

    @Test
    fun `authorization and addon proof headers are redacted`() {
        assertEquals(
            "Authorization: Bearer [REDACTED]",
            redactSensitive("Authorization: Bearer abc.def"),
        )
        assertEquals(
            "X-BitChord-Token: [REDACTED]",
            redactSensitive("X-BitChord-Token: durable-token"),
        )
    }

    @Test
    fun `ordinary diagnostics are untouched`() {
        assertEquals("resolve: 3 candidates", redactSensitive("resolve: 3 candidates"))
        // A parameter that merely ends in a sensitive word is not one.
        assertEquals("a?monkey=1&mode=2", redactSensitive("a?monkey=1&mode=2"))
    }

    @Test
    fun `second signature, api keys, basic auth and cookies are redacted`() {
        val url = redactSensitive("https://rr1.googlevideo.com/a?lsig=LSIGSECRET&api_key=K1&access_token=T1")
        listOf("LSIGSECRET", "K1", "T1").forEach { assertFalse("$it leaked: $url", url.contains(it)) }
        assertEquals("Authorization: Basic [REDACTED]", redactSensitive("Authorization: Basic dXNlcjpwYXNz"))
        assertEquals("Cookie: [REDACTED]", redactSensitive("Cookie: SAPISID=abc; SID=def"))
    }

    @Test
    fun `stack traces recorded with an error are redacted too`() {
        val error = IllegalStateException("HTTP 403 for https://rr1.googlevideo.com/a?sig=TRACESECRET")
        val line = TrackLog.withTrace("stream failed", error)
        assertTrue(line.contains("IllegalStateException"))
        assertTrue(line.contains("sig=[REDACTED]"))
        assertFalse(line.contains("TRACESECRET"))
    }

    @Test
    fun `botguard integrity and po tokens are redacted in text json and traces`() {
        val raw = "botguardResponse: BG_RAW_SECRET integrityToken=IT_RAW_SECRET " +
            """{"poToken":"PO_RAW_SECRET","integrity_token":"IT2_SECRET"}"""
        val redacted = redactSensitive(raw)
        listOf("BG_RAW_SECRET", "IT_RAW_SECRET", "PO_RAW_SECRET", "IT2_SECRET").forEach {
            assertFalse("$it leaked: $redacted", redacted.contains(it))
        }
        assertTrue(redacted.contains("[REDACTED]"))

        val err = RuntimeException("botguardResponse=ERR_BG_SECRET po_token: ERR_PO_SECRET")
        val trace = TrackLog.withTrace("minter failed", err)
        assertFalse(trace.contains("ERR_BG_SECRET"))
        assertFalse(trace.contains("ERR_PO_SECRET"))
        assertTrue(trace.contains("[REDACTED]"))
    }

    @Test
    fun `exported log header uses MusickaPH brand and prints authoritative source`() = runBlocking {
        val song = Song(
            videoId = "test-id",
            title = "Test Song",
            artist = "Test Artist",
            thumbnailUrl = null,
            fromAutoplay = false,
        )
        val stats = NerdStats.Snapshot(
            mimeType = "audio/opus",
            bitrateKbps = 145,
            sampleRateHz = 48_000,
            channels = 2,
            sourceName = "Local Storage",
            mediaId = "test-id",
        )
        val exported = TrackLog.forTrack(song, stats)
        assertTrue(exported.startsWith("MusickaPH log — Test Song — Test Artist"))
        assertFalse(exported.contains("BitChord log"))
        assertTrue(exported.contains("playing: audio/opus · 145 kbps · 48000 Hz · 2ch"))
        assertTrue(exported.contains("source=Local Storage"))
    }
}
