package dev.ziankyle.lowfreq.core.data.lyrics

import dev.ziankyle.lowfreq.core.model.LyricLine

object LrcParser {

    private val timestampRegex = Regex("""\[(\d{1,3}):(\d{2})(?:\.(\d{1,3}))?]""")

    fun parse(rawLrc: String): List<LyricLine> {
        if (rawLrc.isBlank()) return emptyList()
        val result = mutableListOf<LyricLine>()

        for (rawLine in rawLrc.lines()) {
            val matches = timestampRegex.findAll(rawLine).toList()
            if (matches.isEmpty()) continue
            val text = rawLine.replace(timestampRegex, "").trim()
            if (text.isBlank()) continue

            for (match in matches) {
                val min = match.groupValues[1].toLongOrNull() ?: continue
                val sec = match.groupValues[2].toLongOrNull() ?: continue
                val fracRaw = match.groupValues[3]
                val millis = when (fracRaw.length) {
                    0 -> 0L
                    1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                    else -> fracRaw.take(3).toLongOrNull() ?: 0L
                }
                val totalMs = (min * 60_000L) + (sec * 1_000L) + millis
                result += LyricLine(timeMs = totalMs, text = text)
            }
        }

        return result.sortedBy { it.timeMs }
    }

    fun activeIndexAt(lines: List<LyricLine>, positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        var active = -1
        for (i in lines.indices) {
            if (lines[i].timeMs <= positionMs) {
                active = i
            } else {
                break
            }
        }
        return active
    }
}
