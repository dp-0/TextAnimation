package com.example.textanimation.export

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.example.textanimation.settings.DEFAULT_EXPORT_FOLDER
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

interface FileSaver {
    /**
     * Writes [file] straight into [folder]: a tree URI the user chose, or null for [DEFAULT_EXPORT_FOLDER].
     * False if it could not be written.
     */
    suspend fun save(file: File, mimeType: String, folder: String?): Boolean
}

class FolderSaver(private val context: Context) : FileSaver {
    override suspend fun save(file: File, mimeType: String, folder: String?): Boolean = withContext(Dispatchers.IO) {
        try {
            if (folder == null) saveToDefault(file, mimeType) else saveToChosen(file, mimeType, folder)
        } catch (e: Exception) {
            // Storage providers throw many types; all mean the same to the user.
            false
        }
    }

    private fun saveToChosen(file: File, mimeType: String, folder: String): Boolean {
        val tree = Uri.parse(folder)
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val document = DocumentsContract.createDocument(context.contentResolver, parent, mimeType, file.name)
            ?: return false
        return copy(file, document)
    }

    private fun saveToDefault(file: File, mimeType: String): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, "$DEFAULT_EXPORT_FOLDER/")
            }
            val uri = context.contentResolver.insert(MediaStore.Files.getContentUri("external"), values)
                ?: return false
            val written = copy(file, uri)
            if (!written) context.contentResolver.delete(uri, null, null)
            return written
        }
        // Before Android 10 the folder is a plain path, so write the file there directly.
        val movies = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
        val dir = File(movies, DEFAULT_EXPORT_FOLDER.substringAfter('/'))
        if (!dir.isDirectory && !dir.mkdirs()) return false
        file.copyTo(File(dir, file.name), overwrite = true)
        return true
    }

    private fun copy(file: File, destination: Uri): Boolean =
        context.contentResolver.openOutputStream(destination)?.use { out ->
            file.inputStream().use { it.copyTo(out) }
        } != null
}
