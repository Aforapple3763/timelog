package com.timelog.data

import android.content.ContentResolver
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** Reads and writes user-picked document URIs (Storage Access Framework) for CSV backup/restore. */
interface DocumentWriter {
    suspend fun writeText(uri: String, text: String)
    suspend fun readText(uri: String): String
}

class ContentResolverDocumentWriter @Inject constructor(
    private val contentResolver: ContentResolver,
) : DocumentWriter {
    override suspend fun writeText(uri: String, text: String) = withContext(Dispatchers.IO) {
        val stream = contentResolver.openOutputStream(Uri.parse(uri), "wt") ?: error("Could not open file")
        stream.use { it.write(text.toByteArray()) }
    }

    override suspend fun readText(uri: String): String = withContext(Dispatchers.IO) {
        val stream = contentResolver.openInputStream(Uri.parse(uri)) ?: error("Could not open file")
        stream.use { input ->
            val buf = ByteArray(8192)
            val out = java.io.ByteArrayOutputStream()
            var total = 0
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                total += read
                if (total > MAX_IMPORT_BYTES) error("CSV file is too large (max 10 MB)")
                out.write(buf, 0, read)
            }
            out.toString(Charsets.UTF_8.name())
        }
    }

    companion object {
        private const val MAX_IMPORT_BYTES = 10 * 1024 * 1024
    }
}
