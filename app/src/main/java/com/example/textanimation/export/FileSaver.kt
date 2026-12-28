package com.example.textanimation.export

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

interface FileSaver {
    /** Copies [file] to the document the user picked. False if it could not be written. */
    suspend fun save(file: File, destination: String): Boolean
}

class DocumentSaver(private val context: Context) : FileSaver {
    override suspend fun save(file: File, destination: String): Boolean = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.openOutputStream(Uri.parse(destination))?.use { out ->
                file.inputStream().use { it.copyTo(out) }
            } != null
        } catch (e: Exception) {
            // Document providers throw many types; all mean the same to the user.
            false
        }
    }
}
