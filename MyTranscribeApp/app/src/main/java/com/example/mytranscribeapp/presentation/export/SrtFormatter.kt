package com.example.mytranscribeapp.presentation.export

import com.example.mytranscribeapp.domain.entity.Segment

const val SRT_MIME_TYPE = "application/x-subrip"

fun List<Segment>.toSrt(textSelector: (Segment) -> String = { it.text }): String = buildString {
    this@toSrt.forEachIndexed { index, segment ->
        append(index + 1).append('\n')
        append(formatSrtTime(segment.startMs))
        append(" --> ")
        append(formatSrtTime(segment.endMs))
        append('\n')
        append(textSelector(segment).trim())
        append('\n').append('\n')
    }
}

private fun formatSrtTime(ms: Long): String {
    val totalMs = ms.coerceAtLeast(0)
    val hours = totalMs / 3_600_000
    val minutes = (totalMs / 60_000) % 60
    val seconds = (totalMs / 1_000) % 60
    val millis = totalMs % 1_000
    return "%02d:%02d:%02d,%03d".format(hours, minutes, seconds, millis)
}

fun sanitizeFileName(name: String): String =
    name.replace(Regex("""[<>:"/\\|?*\u0000-\u001F]"""), "_")
        .trim()
        .ifEmpty { "subtitles" }
