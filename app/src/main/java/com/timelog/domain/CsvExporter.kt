package com.timelog.domain

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object CsvExporter {
    private val iso = DateTimeFormatter.ISO_OFFSET_DATE_TIME

    val header = listOf("type", "title", "description", "start", "end", "duration_minutes", "tags")

    fun toCsv(items: List<LogItem>, zone: ZoneId = ZoneId.systemDefault()): String = buildString {
        appendLine(header.joinToString(","))
        items.sortedBy { it.start }.forEach { item ->
            val row = listOf(
                if (item.isMoment) "session" else "moment",
                item.title,
                item.description.orEmpty(),
                item.start.format(zone),
                item.end?.format(zone).orEmpty(),
                if (item.isMoment && item.end != null) item.duration()!!.toMinutes().toString() else "",
                item.tags.joinToString(";") { it.name },
            )
            appendLine(row.joinToString(",") { escape(it) })
        }
    }

    private fun Instant.format(zone: ZoneId) = atZone(zone).format(iso)

    internal fun escape(value: String): String =
        if (value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
            "\"" + value.replace("\"", "\"\"") + "\""
        } else {
            value
        }
}
