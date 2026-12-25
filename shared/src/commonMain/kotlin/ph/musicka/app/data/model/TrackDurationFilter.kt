package ph.musicka.app.data.model

/**
 * Centralized Music-Only duration guard for MusickaPH.
 *
 * Any video or track strictly longer than [MAX_TRACK_DURATION_SECONDS] (15 minutes)
 * is filtered out of discovery feeds, search results, mixes, playlists, and queues.
 */
object TrackDurationFilter {
    const val MAX_TRACK_DURATION_SECONDS: Int = 900
    const val LONG_VIDEO_REJECTED_MESSAGE: String = "Long videos aren't supported on MusickaPH."

    private val ISO_8601_DURATION = Regex("""^PT(?:(\d+)H)?(?:(\d+)M)?(?:(\d+(?:\.\d+)?)S)?$""", RegexOption.IGNORE_CASE)
    private val LONG_MIX_TITLE_HINTS = listOf(
        "full album",
        "live set",
        "1 hour",
        "2 hour",
        "3 hour",
        "hour mix",
        "hours mix",
        "nonstop mix",
        "non-stop mix",
        "dj mix",
        "mega mix",
        "megamix",
    )

    /**
     * Parses duration strings such as:
     * - MM:SS ("3:45", "20:15", "30:00")
     * - HH:MM:SS ("1:00:00", "01:25:10")
     * - Raw seconds or milliseconds ("225", "225000")
     * - ISO-8601 ("PT20M15S", "PT1H02M")
     * Safely returns null for missing, blank, LIVE, or malformed inputs without throwing.
     */
    fun parseDurationSeconds(raw: String?): Int? {
        val cleaned = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (cleaned.equals("LIVE", ignoreCase = true) || cleaned.equals("LIVE NOW", ignoreCase = true)) {
            return null
        }

        // ISO-8601 duration (e.g. PT20M15S, PT1H05M)
        val isoMatch = ISO_8601_DURATION.matchEntire(cleaned)
        if (isoMatch != null) {
            val hours = isoMatch.groupValues[1].toIntOrNull() ?: 0
            val minutes = isoMatch.groupValues[2].toIntOrNull() ?: 0
            val seconds = isoMatch.groupValues[3].toDoubleOrNull()?.toInt() ?: 0
            val total = hours * 3600 + minutes * 60 + seconds
            return if (total > 0) total else null
        }

        // Extract first colon-separated or purely numeric token from strings like "20:15 • 1M views"
        val token = cleaned.split(' ', '\u00A0', '•', '|')
            .firstOrNull { it.contains(':') || (it.isNotEmpty() && it.all(Char::isDigit)) }
            ?: return null

        val parts = token.split(':')
        return try {
            when (parts.size) {
                1 -> {
                    val rawNum = parts[0].toLongOrNull() ?: return null
                    if (rawNum < 0L) return null
                    // Heuristic: values >= 86_400 (24h in seconds) are likely milliseconds.
                    val secs = if (rawNum >= 86_400L) rawNum / 1_000L else rawNum
                    secs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                }
                2 -> {
                    val minutes = parts[0].toIntOrNull() ?: return null
                    val seconds = parts[1].toIntOrNull() ?: return null
                    if (minutes < 0 || seconds < 0 || seconds >= 60) return null
                    minutes * 60 + seconds
                }
                3 -> {
                    val hours = parts[0].toIntOrNull() ?: return null
                    val minutes = parts[1].toIntOrNull() ?: return null
                    val seconds = parts[2].toIntOrNull() ?: return null
                    if (hours < 0 || minutes < 0 || minutes >= 60 || seconds < 0 || seconds >= 60) return null
                    hours * 3600 + minutes * 60 + seconds
                }
                else -> null
            }
        } catch (_: Throwable) {
            null
        }
    }

    /** Returns true only when [raw] parses to a valid duration strictly exceeding [MAX_TRACK_DURATION_SECONDS]. */
    fun exceedsLimit(raw: String?): Boolean {
        val seconds = parseDurationSeconds(raw) ?: return false
        return seconds > MAX_TRACK_DURATION_SECONDS
    }

    /** Returns true when a title/label looks like a long mix, full album, or multi-hour set. */
    fun hasLongMixTitleHint(title: String?): Boolean {
        val lower = title?.trim()?.lowercase() ?: return false
        if (lower.isEmpty()) return false
        if (LONG_MIX_TITLE_HINTS.any { it in lower }) return true
        // Catch standalone "hour" / "hours" / "mix" markers paired with numbers (e.g., "30 min mix", "1hr mix")
        return Regex("""\b\d+\s*(?:h|hr|hrs|hour|hours)\b""").containsMatchIn(lower) ||
            Regex("""\b(?:1[6-9]|[2-9]\d|\d{3,})\s*(?:m|min|mins|minute|minutes)\b""").containsMatchIn(lower)
    }

    /** Returns true when this [Song] violates MusickaPH Music-Only duration rules. */
    fun isTooLong(song: Song): Boolean {
        val raw = song.durationText?.trim()
        val parsed = parseDurationSeconds(raw)
        if (parsed != null) {
            return parsed > MAX_TRACK_DURATION_SECONDS
        }
        // Missing/null/0 duration on video or mix-like items is rejected to prevent long-mix leaks.
        val isLive = raw != null && (raw.equals("LIVE", ignoreCase = true) || raw.equals("LIVE NOW", ignoreCase = true))
        if (isLive) return true
        if (song.isVideo && raw.isNullOrEmpty()) return true
        if (hasLongMixTitleHint(song.title)) return true
        return false
    }

    /** Returns true when this [Song] is allowed in MusickaPH Music-Only mode. */
    fun isAllowed(song: Song): Boolean = !isTooLong(song)
}

/** Filters out any [Song] whose parsed duration exceeds [TrackDurationFilter.MAX_TRACK_DURATION_SECONDS]. */
fun List<Song>.filterWithinMaxDuration(): List<Song> = filter(TrackDurationFilter::isAllowed)
