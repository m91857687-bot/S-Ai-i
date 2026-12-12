package com.sai.app.feature.image

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.File

/** Validates and compresses a picked image before a vision/upload request with real progress callbacks. */
class ImageInputPreparer(private val context: Context) {
    data class PreparedImage(
        val file: File,
        val width: Int,
        val height: Int,
        val mimeType: String,
        val sizeBytes: Long = file.length()
    )

    fun prepare(
        uri: Uri,
        onProgress: (Float) -> Unit = {}
    ): PreparedImage {
        onProgress(0.08f)
        val mime = context.contentResolver.getType(uri)?.lowercase()
            ?: throw IllegalArgumentException(context.getString(com.sai.app.R.string.error_prepare_image))
        require(mime in setOf("image/jpeg", "image/png", "image/webp")) {
            context.getString(com.sai.app.R.string.error_prepare_image)
        }

        onProgress(0.18f)
        val sourceBytes = context.contentResolver.openInputStream(uri)?.use { input ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            var total = 0
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                total += n
                require(total <= MAX_INPUT_BYTES) { context.getString(com.sai.app.R.string.error_prepare_image) }
                out.write(buffer, 0, n)
            }
            out.toByteArray()
        } ?: throw IllegalArgumentException(context.getString(com.sai.app.R.string.error_prepare_image))

        onProgress(0.45f)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(sourceBytes, 0, sourceBytes.size, bounds)
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { context.getString(com.sai.app.R.string.error_prepare_image) }

        var sample = 1
        while (bounds.outWidth / sample > MAX_DIMENSION * 2 || bounds.outHeight / sample > MAX_DIMENSION * 2) {
            sample *= 2
        }

        val bitmap = BitmapFactory.decodeByteArray(
            sourceBytes,
            0,
            sourceBytes.size,
            BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
        ) ?: throw IllegalArgumentException(context.getString(com.sai.app.R.string.error_prepare_image))

        onProgress(0.68f)
        val scaled = if (bitmap.width > MAX_DIMENSION || bitmap.height > MAX_DIMENSION) {
            val ratio = minOf(
                MAX_DIMENSION.toFloat() / bitmap.width,
                MAX_DIMENSION.toFloat() / bitmap.height
            )
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * ratio).toInt().coerceAtLeast(1),
                (bitmap.height * ratio).toInt().coerceAtLeast(1),
                true
            ).also { if (it !== bitmap) bitmap.recycle() }
        } else {
            bitmap
        }

        try {
            onProgress(0.84f)
            var quality = 88
            var bytes: ByteArray
            do {
                val output = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, output)
                bytes = output.toByteArray()
                quality -= 8
            } while (bytes.size > MAX_OUTPUT_BYTES && quality >= 48)
            require(bytes.size <= MAX_OUTPUT_BYTES) { context.getString(com.sai.app.R.string.error_prepare_image) }

            val destination = File(context.cacheDir, "vision_${System.nanoTime()}.jpg")
            destination.writeBytes(bytes)
            onProgress(1.0f)
            return PreparedImage(
                file = destination,
                width = scaled.width,
                height = scaled.height,
                mimeType = "image/jpeg",
                sizeBytes = destination.length()
            )
        } finally {
            scaled.recycle()
        }
    }

    companion object {
        private const val MAX_INPUT_BYTES = 12 * 1024 * 1024
        private const val MAX_OUTPUT_BYTES = 2 * 1024 * 1024
        private const val MAX_DIMENSION = 512
    }
}
