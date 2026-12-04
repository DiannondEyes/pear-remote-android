package pear.remote

import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun extractAccessToken_parsesPrimaryAccessTokenField() {
        assertEquals("jwt-123", extractAccessToken("""{"accessToken":"jwt-123","token":"other"}"""))
    }

    @Test
    fun extractAccessToken_parsesFallbackTokenField() {
        assertEquals("jwt-456", extractAccessToken("""{"token":"jwt-456"}"""))
        assertEquals("jwt-456", extractAccessToken("""{"accessToken":null,"token":"jwt-456"}"""))
    }

    @Test
    fun extractAccessToken_returnsNullOnInvalidOrEmptyJson() {
        listOf("", "{}", "not_a_json", "[1]").forEach { assertNull(extractAccessToken(it)) }
    }

    @Test
    fun extractSongObject_parsesPearDesktopSchema() {
        val json = """{
            "title":"Test Track", "artist":"Test Artist", "imageSrc":"https://example.com/cover",
            "songDuration":200, "elapsedSeconds":42, "isPaused":false, "volume":75.0
        }"""
        val expected = RemoteSongData(
            title = "Test Track", artist = "Test Artist", coverUrl = "https://example.com/cover",
            isPlaying = true, volume = 75f, currentProgressSec = 42L, totalDurationSec = 200L
        )
        assertEquals(expected, extractSongObject(JsonParser.parseString(json).asJsonObject))
        assertEquals(expected, parseSongJson(json))
        assertNull(parseSongJson("""{"songDuration":"invalid"}"""))
        assertNull(parseSongJson("not_a_json"))
    }

    @Test
    fun extractSongObject_invertsIsPausedCorrectly() {
        val paused = JsonParser.parseString("""{"isPaused":true}""").asJsonObject
        assertEquals(false, extractSongObject(paused).isPlaying)
        val direct = JsonParser.parseString("""{"isPaused":true,"isPlaying":true}""").asJsonObject
        assertEquals(true, extractSongObject(direct).isPlaying)
    }

    @Test
    fun extractSongObject_clampsVolumeToValidBounds() {
        val low = JsonParser.parseString("""{"volume":-25.0}""").asJsonObject
        val high = JsonParser.parseString("""{"volume":180.0}""").asJsonObject
        assertEquals(0f, extractSongObject(low).volume)
        assertEquals(100f, extractSongObject(high).volume)
    }

    @Test
    fun parseWebSocketMessage_handlesPlayerInfoEvent() {
        val json = """{
            "type":"PLAYER_INFO", "position":42, "volume":60, "isPlaying":true,
            "song":{"title":"Test Track", "artist":"Test Artist", "songDuration":200}
        }"""
        assertEquals(
            RemoteSongData(
                title = "Test Track", artist = "Test Artist", isPlaying = true,
                volume = 60f, currentProgressSec = 42L, totalDurationSec = 200L
            ),
            parseWebSocketMessage(json)
        )
        assertEquals(
            RemoteSongData(title = "Next", isPlaying = false, currentProgressSec = 0L),
            parseWebSocketMessage("""{"type":"VIDEO_CHANGED","song":{"title":"Next","isPaused":true}}""")
        )
        assertEquals(
            RemoteSongData(isPlaying = true, currentProgressSec = 5L, volume = 100f),
            parseWebSocketMessage("""{"type":"PLAYER_INFO","position":5,"volume":150,"isPlaying":true}""")
        )
        assertEquals(
            RemoteSongData(title = "Fallback", currentProgressSec = 12L),
            parseWebSocketMessage("""{"type":"OTHER","title":"Fallback","progress":12}""")
        )
        assertNull(parseWebSocketMessage("not_a_json"))
        assertNull(parseWebSocketMessage("""{"type":"PLAYER_INFO","song":null}"""))
        assertNull(parseWebSocketMessage("""{"type":"PLAYER_INFO","song":"invalid"}"""))
    }

    @Test
    fun parseWebSocketMessage_handlesPlayerStateChangedAndPositionChanged() {
        assertEquals(
            RemoteSongData(isPlaying = false, currentProgressSec = 21L),
            parseWebSocketMessage("""{"type":"PLAYER_STATE_CHANGED","isPlaying":false,"position":21}""")
        )
        assertEquals(
            RemoteSongData(currentProgressSec = 42L),
            parseWebSocketMessage("""{"type":"POSITION_CHANGED","position":42}""")
        )
        assertNull(parseWebSocketMessage("""{"type":"POSITION_CHANGED"}"""))
    }

    @Test
    fun parseWebSocketMessage_handlesVolumeChangedAndClamps() {
        assertEquals(
            RemoteSongData(volume = 100f),
            parseWebSocketMessage("""{"type":"VOLUME_CHANGED","volume":120}""")
        )
        assertEquals(
            RemoteSongData(volume = 0f),
            parseWebSocketMessage("""{"type":"VOLUME_CHANGED","volume":-1}""")
        )
        assertNull(parseWebSocketMessage("""{"type":"VOLUME_CHANGED"}"""))
    }

    @Test
    fun formatTimeMmSs_formatsSecondsAndHandlesNegativeValues() {
        assertEquals("00:00", formatTimeMmSs(0L))
        assertEquals("01:05", formatTimeMmSs(65L))
        assertEquals("59:59", formatTimeMmSs(3599L))
        assertEquals("00:00", formatTimeMmSs(-15L))
    }

    @Test
    fun sanitizePortInput_filtersNonDigitsAndLimitsLength() {
        assertEquals("26538", sanitizePortInput("26538"))
        assertEquals("26538", sanitizePortInput("26a53b899"))
        assertEquals("", sanitizePortInput("abc"))
    }

    @Test
    fun defaultPlayerUiState_hasExpectedInitialValues() {
        val state = PlayerUiState()
        assertEquals("26538", state.portInput)
        assertFalse(state.isConnected)
        assertEquals(50f, state.volume, 0f)
    }
}
