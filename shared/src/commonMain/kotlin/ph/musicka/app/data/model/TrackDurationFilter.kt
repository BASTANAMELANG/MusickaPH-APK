package ph.musicka.app.data.model

/**
 * Centralized Music-Only duration guard for MusickaPH.
 *
 * Any video or track strictly longer than [MAX_TRACK_DURATION_SECONDS] (15 minutes)
 * is filtered out of discovery feeds, search results, playlists, and queues.
 */
object TrackDurationFilter {
    const val MAX_TRACK_DURATION_SECONDS: Int = 900
    const val LONG_VIDEO_REJECTED_MESSAGE: String = "Long videos aren't supported on MusickaPH."

    /**
     * Parses duration strings such as "3:45", "1:02:10", or "225" into total seconds.
     * Safely returns null for missing, blank, or malformed inputs without throwing.
     */
    fun parseDurationSeconds(raw: String?): Int? {
        val cleaned = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        // Gracefully treat live badges as unknown duration (no crash).
        if (cleaned.equals("LIVE", ignoreCase = true) || cleaned.equals("LIVE NOW", ignoreCase = true)) {
            return null
        }
        // Some sources append whitespace or bullet separators; take the first token that looks numeric/colon-separated.
        val token = cleaned.split(' ', '\u00A0', '•', '|')
            .firstOrNull { it.contains(':') || it.all(Char::isDigit) }
            ?: return null

        val parts = token.split(':')
        return try {
            when (parts.size) {
                1 -> parts[0].toIntOrNull()?.takeIf { it >= 0 }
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

    /** Returns true only when [raw] parses to a valid duration exceeding [MAX_TRACK_DURATION_SECONDS]. */
    fun exceedsLimit(raw: String?): Boolean {
        val seconds = parseDurationSeconds(raw) ?: return false
        return seconds > MAX_TRACK_DURATION_SECONDS
    }

    /** Returns true when this [Song] has a valid duration strictly over [MAX_TRACK_DURATION_SECONDS]. */
    fun isTooLong(song: Song): Boolean = exceedsLimit(song.durationText)

    /** Returns true when this [Song] is allowed in MusickaPH Music-Only mode. */
    fun isAllowed(song: Song): Boolean = !isTooLong(song)
}

/** Filters out any [Song] whose parsed duration exceeds [TrackDurationFilter.MAX_TRACK_DURATION_SECONDS]. */
fun List<Song>.filterWithinMaxDuration(): List<Song> = filter(TrackDurationFilter::isAllowed)
