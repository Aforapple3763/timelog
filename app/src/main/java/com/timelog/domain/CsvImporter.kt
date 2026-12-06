package com.timelog.domain

import com.timelog.data.db.LogType
import java.time.Instant
import java.time.OffsetDateTime

data class ImportedLog(
    val type: LogType,
    val title: String,
    val description: String?,
    val start: Instant,
    val end: Instant?,
    val tagNames: List<String>,
)

data class CsvImportResult(
    val entries: List<ImportedLog>,
    val skippedRows: Int,
)

/**
 * RFC-4180 CSV parser matching [CsvExporter.toCsv].
 * Restores formula-neutralized text, validates timestamps and bounds, and skips malformed rows safely.
 */
object CsvImporter {
    private val formulaPrefixes = charArrayOf('=', '+', '-', '@', '\t', '\r')
    private const val MAX_ROWS = 50_000

    fun parse(csvText: String): CsvImportResult {
        val clean = csvText.removePrefix("\uFEFF")
        val rows = parseRows(clean)
        if (rows.isEmpty()) return CsvImportResult(emptyList(), 0)

        val headerIndex = rows.first().mapIndexed { idx, col -> col.trim().lowercase() to idx }.toMap()
        val typeCol = headerIndex["type"] ?: throw IllegalArgumentException("Missing 'type' column in CSV")
        val titleCol = headerIndex["title"] ?: throw IllegalArgumentException("Missing 'title' column in CSV")
        val startCol = headerIndex["start"] ?: throw IllegalArgumentException("Missing 'start' column in CSV")
        val descCol = headerIndex["description"]
        val endCol = headerIndex["end"]
        val tagsCol = headerIndex["tags"]

        val entries = mutableListOf<ImportedLog>()
        var skipped = 0

        for (i in 1 until rows.size) {
            if (entries.size >= MAX_ROWS) break
            val row = rows[i]
            if (row.all { it.isBlank() }) continue

            val parsed = parseRow(row, typeCol, titleCol, descCol, startCol, endCol, tagsCol)
            if (parsed != null) entries += parsed else skipped++
        }
        return CsvImportResult(entries = entries, skippedRows = skipped)
    }

    private fun parseRow(
        row: List<String>,
        typeCol: Int,
        titleCol: Int,
        descCol: Int?,
        startCol: Int,
        endCol: Int?,
        tagsCol: Int?,
    ): ImportedLog? {
        fun cell(idx: Int?): String = if (idx != null && idx in row.indices) row[idx] else ""

        val type = when (cell(typeCol).trim().lowercase()) {
            "session", "moment_span", "span" -> LogType.MOMENT
            "moment", "thing", "point" -> LogType.THING
            else -> return null
        }

        val title = unneutralizeFormula(cell(titleCol))
            .trim()
            .take(LogDraft.MAX_TITLE_LENGTH)
        if (title.isEmpty()) return null

        val description = unneutralizeFormula(cell(descCol))
            .trim()
            .take(LogDraft.MAX_DESCRIPTION_LENGTH)
            .ifEmpty { null }

        val start = parseInstant(cell(startCol)) ?: return null
        val endRaw = cell(endCol).trim()
        val end = if (type == LogType.MOMENT && endRaw.isNotEmpty()) {
            val parsedEnd = parseInstant(endRaw) ?: return null
            if (parsedEnd.isBefore(start)) return null
            parsedEnd
        } else {
            null
        }

        val tagsRaw = unneutralizeFormula(cell(tagsCol))
        val tagNames = tagsRaw
            .split(';')
            .map { it.trim().take(48) }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }

        return ImportedLog(
            type = type,
            title = title,
            description = description,
            start = start,
            end = end,
            tagNames = tagNames,
        )
    }

    private fun parseInstant(raw: String): Instant? {
        val text = raw.trim()
        if (text.isEmpty()) return null
        return runCatching { OffsetDateTime.parse(text).toInstant() }
            .recoverCatching { Instant.parse(text) }
            .getOrNull()
    }

    private fun unneutralizeFormula(value: String): String =
        if (value.length >= 2 && value[0] == '\'' && value[1] in formulaPrefixes) value.substring(1) else value

    /** RFC-4180 streaming state machine supporting quoted commas, doubled quotes, and embedded newlines. */
    private fun parseRows(text: String): List<List<String>> {
        val result = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        val n = text.length

        while (i < n) {
            val c = text[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < n && text[i + 1] == '"') {
                        field.append('"')
                        i += 2
                    } else {
                        inQuotes = false
                        i++
                    }
                } else {
                    field.append(c)
                    i++
                }
            } else {
                when (c) {
                    '"' -> {
                        if (field.isEmpty()) {
                            inQuotes = true
                        } else {
                            field.append(c)
                        }
                        i++
                    }
                    ',' -> {
                        row.add(field.toString())
                        field.setLength(0)
                        i++
                    }
                    '\r' -> {
                        row.add(field.toString())
                        field.setLength(0)
                        result.add(row)
                        row = mutableListOf()
                        i += if (i + 1 < n && text[i + 1] == '\n') 2 else 1
                    }
                    '\n' -> {
                        row.add(field.toString())
                        field.setLength(0)
                        result.add(row)
                        row = mutableListOf()
                        i++
                    }
                    else -> {
                        field.append(c)
                        i++
                    }
                }
            }
        }
        if (field.isNotEmpty() || row.isNotEmpty()) {
            row.add(field.toString())
            result.add(row)
        }
        return result
    }
}
