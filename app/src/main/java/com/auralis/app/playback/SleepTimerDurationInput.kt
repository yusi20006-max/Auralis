package com.auralis.app.playback

/**
 * Parses a user-entered sleep timer duration in minutes.
 *
 * Accepts ASCII, Persian and Arabic-Indic decimal digits. The result is
 * bounded before conversion to milliseconds so invalid or oversized values
 * cannot overflow the timer duration.
 */
object SleepTimerDurationInput {
    const val MIN_MINUTES = 1L
    const val MAX_MINUTES = 24L * 60L
    private const val MILLIS_PER_MINUTE = 60_000L

    fun parseMinutes(input: String): Long? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null

        val normalized = buildString(trimmed.length) {
            trimmed.forEach { character ->
                val digit = when (character) {
                    in '0'..'9' -> character - '0'
                    in '\u06F0'..'\u06F9' -> character - '\u06F0'
                    in '\u0660'..'\u0669' -> character - '\u0660'
                    else -> return null
                }
                append(digit)
            }
        }

        val minutes = normalized.toLongOrNull() ?: return null
        return minutes.takeIf { it in MIN_MINUTES..MAX_MINUTES }
    }

    fun toDurationMs(input: String): Long? =
        parseMinutes(input)?.times(MILLIS_PER_MINUTE)
}
