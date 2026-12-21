package com.auralis.app.data

data class ParsedTranscriptLine(
    val startMs: Long?,
    val text: String,
)

object TranscriptParser {
    private val timestampPattern = Regex("^\\[(\\d{1,3}):(\\d{2})(?:[.,](\\d{1,3}))?]\\s*(.*)$")

    /** Accepts LRC-style [mm:ss.xx] lines or plain text. */
    fun parse(raw: String): List<ParsedTranscriptLine> {
        val sourceLines = raw.lineSequence().map(String::trim).filter(String::isNotEmpty).toList()
        require(sourceLines.isNotEmpty()) { "Transcript text is empty" }
        val matches = sourceLines.map { timestampPattern.matchEntire(it) }
        if (matches.none { it != null }) return sourceLines.map { ParsedTranscriptLine(null, it) }
        require(matches.all { it != null }) { "Timed transcript lines must all include timestamps" }

        val parsed = matches.map { match ->
            val groups = requireNotNull(match).groupValues
            val minutes = groups[1].toLong()
            val seconds = groups[2].toLong()
            require(seconds < 60L) { "Timestamp seconds must be below 60" }
            val fraction = groups[3]
            val millis = when (fraction.length) {
                0 -> 0L
                1 -> fraction.toLong() * 100L
                2 -> fraction.toLong() * 10L
                else -> fraction.take(3).toLong()
            }
            val text = groups[4].trim()
            require(text.isNotEmpty()) { "Timestamped transcript line is empty" }
            ParsedTranscriptLine((minutes * 60L + seconds) * 1_000L + millis, text)
        }
        require(parsed.zipWithNext().all { (a, b) -> requireNotNull(a.startMs) < requireNotNull(b.startMs) }) {
            "Transcript timestamps must be strictly increasing"
        }
        return parsed
    }
}
