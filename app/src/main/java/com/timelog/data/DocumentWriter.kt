package com.timelog.data

import android.content.ContentResolver
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** Writes exported text to a user-picked document (Storage Access Framework). */
interface DocumentWriter {
    suspend fun writeText(uri: Uri, text: String)
}

class ContentResolverDocumentWriter @Inject constructor(
    private val contentResolver: ContentResolver,
) : DocumentWriter {
    override suspend fun writeText(uri: Uri, text: String) = withContext(Dispatchers.IO) {
        val stream = contentResolver.openOutputStream(uri, "wt") ?: error("Could not open file")
        stream.use { it.write(text.toByteArray()) }
    }
}
