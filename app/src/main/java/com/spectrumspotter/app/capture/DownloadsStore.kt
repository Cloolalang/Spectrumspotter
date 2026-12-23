package com.spectrumspotter.app.capture

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File

data class SavedDownload(
    val name: String,
    val path: String,
    val uri: Uri,
)

object DownloadsStore {
    const val FOLDER_NAME = "SpectrumSpotter"
    const val USER_FACING_PATH = "Downloads/SpectrumSpotter"

    fun relativePath(): String = "${Environment.DIRECTORY_DOWNLOADS}/$FOLDER_NAME"

    fun save(context: Context, fileName: String, mimeType: String, bytes: ByteArray): SavedDownload {
        return if (Build.VERSION.SDK_INT >= 29) {
            saveWithMediaStore(context, fileName, mimeType, bytes)
        } else {
            saveLegacy(fileName, bytes)
        }
    }

    fun list(context: Context): List<SavedDownload> {
        return if (Build.VERSION.SDK_INT >= 29) {
            listWithMediaStore(context)
        } else {
            listLegacy()
        }
    }

    fun readText(context: Context, file: SavedDownload): String {
        context.contentResolver.openInputStream(file.uri)?.use { stream ->
            return stream.readBytes().toString(Charsets.UTF_8)
        } ?: error("Could not open ${file.path}")
    }

    private fun saveWithMediaStore(
        context: Context,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
    ): SavedDownload {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath())
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: error("Could not create $fileName in $USER_FACING_PATH")
        resolver.openOutputStream(uri)?.use { stream ->
            stream.write(bytes)
        } ?: error("Could not write $fileName")
        values.clear()
        values.put(MediaStore.MediaColumns.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        return SavedDownload(fileName, "$USER_FACING_PATH/$fileName", uri)
    }

    private fun saveLegacy(fileName: String, bytes: ByteArray): SavedDownload {
        val directory = legacyDirectory()
        if (!directory.exists() && !directory.mkdirs()) {
            error("Could not create ${directory.absolutePath}")
        }
        val file = File(directory, fileName)
        file.writeBytes(bytes)
        return SavedDownload(fileName, "$USER_FACING_PATH/$fileName", Uri.fromFile(file))
    }

    private fun listWithMediaStore(context: Context): List<SavedDownload> {
        val files = mutableListOf<SavedDownload>()
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
        )
        val selection = "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?"
        val args = arrayOf("${relativePath()}%")
        context.contentResolver.query(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            args,
            "${MediaStore.MediaColumns.DATE_MODIFIED} DESC",
        )?.use { cursor ->
            val idIndex = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val nameIndex = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
            while (cursor.moveToNext()) {
                val name = cursor.getString(nameIndex) ?: continue
                val uri = ContentUris.withAppendedId(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    cursor.getLong(idIndex),
                )
                files += SavedDownload(name, "$USER_FACING_PATH/$name", uri)
            }
        }
        return files
    }

    private fun listLegacy(): List<SavedDownload> {
        val directory = legacyDirectory()
        if (!directory.isDirectory) return emptyList()
        return directory.listFiles()
            ?.filter { it.isFile }
            ?.sortedByDescending { it.lastModified() }
            ?.map { file ->
                SavedDownload(file.name, "$USER_FACING_PATH/${file.name}", Uri.fromFile(file))
            }
            .orEmpty()
    }

    private fun legacyDirectory(): File {
        return File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            FOLDER_NAME,
        )
    }
}
