package com.sai.app.feature.files

import android.content.ActivityNotFoundException
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.sai.app.R
import java.io.File

object FileSaveAndShareHelper {

    internal fun normalizeMimeType(rawMimeType: String): String {
        return rawMimeType
            .substringBefore(';')
            .trim()
            .ifBlank { "application/octet-stream" }
    }

    internal fun cleanFileName(fileName: String, fallback: String = "S_AI_File"): String {
        return fileName
            .replace(Regex("[/\\\\\\r\\n\\t\\u0000]"), "_")
            .trim()
            .ifBlank { fallback }
    }

    fun saveToDownloads(
        context: Context,
        sourceFile: File,
        fileName: String,
        mimeType: String
    ): Result<String> {
        return runCatching {
            require(sourceFile.isFile) { context.getString(R.string.chat_file_save_failed) }
            val safeName = cleanFileName(fileName)
            val safeMime = normalizeMimeType(mimeType)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                    put(MediaStore.Downloads.MIME_TYPE, safeMime)
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/S AI")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: error(context.getString(R.string.chat_file_save_failed))
                resolver.openOutputStream(uri)?.use { out ->
                    sourceFile.inputStream().use { input -> input.copyTo(out) }
                } ?: error(context.getString(R.string.chat_file_save_failed))
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                safeName
            } else {
                val downloadsDir = File(
                    context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
                    "S AI"
                ).apply { mkdirs() }
                val dest = File(downloadsDir, safeName)
                sourceFile.copyTo(dest, overwrite = true)
                dest.name
            }
        }
    }

    fun openFile(
        context: Context,
        sourceFile: File,
        fileName: String,
        mimeType: String
    ): Result<Unit> {
        return runCatching {
            require(sourceFile.isFile) { context.getString(R.string.chat_file_open_failed) }
            val shareDir = File(context.cacheDir, "shared_media").apply { mkdirs() }
            val cleanName = cleanFileName(fileName, sourceFile.name)
            val safeMime = normalizeMimeType(mimeType)
            val openCopy = File(shareDir, cleanName)
            sourceFile.copyTo(openCopy, overwrite = true)

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                openCopy
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, safeMime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(intent)
            } catch (_: ActivityNotFoundException) {
                throw IllegalStateException(context.getString(R.string.chat_file_open_failed))
            }
        }
    }

    fun shareFile(
        context: Context,
        sourceFile: File,
        fileName: String,
        mimeType: String
    ): Result<Unit> {
        return runCatching {
            require(sourceFile.isFile) { context.getString(R.string.chat_file_share_failed) }
            val shareDir = File(context.cacheDir, "shared_media").apply { mkdirs() }
            val cleanName = cleanFileName(fileName, sourceFile.name)
            val safeMime = normalizeMimeType(mimeType)
            val shareCopy = File(shareDir, cleanName)
            sourceFile.copyTo(shareCopy, overwrite = true)

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                shareCopy
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = safeMime
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, cleanName).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        }
    }
}
