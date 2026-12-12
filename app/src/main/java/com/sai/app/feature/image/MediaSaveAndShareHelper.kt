package com.sai.app.feature.image

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.sai.app.R
import java.io.File

object MediaSaveAndShareHelper {

    fun saveImageToGallery(context: Context, imageFile: File, displayTitle: String = "S_AI_Image"): Result<String> {
        return runCatching {
            require(imageFile.isFile) { context.getString(R.string.chat_image_save_failed) }
            val safeName = displayTitle
                .replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
                .take(36)
                .ifBlank { "S_AI_Image" }
            val fileName = "${safeName}_${System.currentTimeMillis()}.jpg"
            val resolver = context.contentResolver

            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/S AI")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }

            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: error(context.getString(R.string.chat_image_save_failed))

            resolver.openOutputStream(uri)?.use { out ->
                imageFile.inputStream().use { input -> input.copyTo(out) }
            } ?: error(context.getString(R.string.chat_image_save_failed))

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            fileName
        }
    }

    fun shareImage(context: Context, imageFile: File, caption: String? = null): Result<Unit> {
        return runCatching {
            require(imageFile.isFile) { context.getString(R.string.chat_file_share_failed) }
            val shareCacheDir = File(context.cacheDir, "shared_media").apply { mkdirs() }
            val shareCopy = File(shareCacheDir, "share_${imageFile.name}")
            imageFile.copyTo(shareCopy, overwrite = true)

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                shareCopy
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/jpeg"
                putExtra(Intent.EXTRA_STREAM, uri)
                if (!caption.isNullOrBlank()) {
                    putExtra(Intent.EXTRA_TEXT, caption)
                }
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, context.getString(R.string.action_share)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        }
    }
}
