package com.sai.app.feature.files

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.ZipInputStream

/**
 * Validates and prepares documents/archives (DOCX, PDF, TXT, XLSX, CSV, PPTX, ZIP) via Android SAF.
 * Performs safe local inspection (text snippet or ZIP entry listing with Zip-Slip protection)
 * without requesting broad storage permissions.
 */
class DocumentInputPreparer(private val context: Context) {

    data class PreparedDocument(
        val attachmentId: String,
        val file: File,
        val fileName: String,
        val type: SupportedDocumentType,
        val mimeType: String,
        val sizeBytes: Long,
        val sha256: String,
        val archiveEntries: List<String> = emptyList(),
        val previewSummary: String? = null
    )

    fun prepare(
        uri: Uri,
        onProgress: (Float) -> Unit = {}
    ): PreparedDocument {
        onProgress(0.10f)
        val resolvedName = queryDisplayName(uri) ?: "document_${System.currentTimeMillis()}"
        val detectedMime = context.contentResolver.getType(uri)
        val docType = SupportedDocumentType.resolve(resolvedName, detectedMime)
            ?: throw IllegalArgumentException(
                "نوع الملف غير مدعوم. الصيغ المدعومة: DOCX وPDF وTXT وXLSX وCSV وPPTX وZIP"
            )

        val safeFileName = sanitizeFileName(resolvedName, docType.extension)
        val mimeType = detectedMime?.takeIf { it.isNotBlank() } ?: docType.primaryMimeType

        onProgress(0.30f)
        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0L
            while (true) {
                val read = input.read(buf)
                if (read < 0) break
                total += read
                require(total <= MAX_FILE_BYTES) {
                    "حجم الملف يتجاوز الحد المسموح (25 MB)"
                }
                out.write(buf, 0, read)
            }
            out.toByteArray()
        } ?: throw IllegalArgumentException("تعذرت قراءة الملف المحدد")

        require(bytes.isNotEmpty()) { "الملف المحدد فارغ" }

        onProgress(0.60f)
        val filesDir = File(context.filesDir, "sai_files").apply { mkdirs() }
        val attachmentId = "doc_${UUID.randomUUID()}"
        val destFile = File(filesDir, "${attachmentId}_$safeFileName")
        destFile.writeBytes(bytes)

        val sha256 = MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it) }

        onProgress(0.85f)
        val archiveEntries = if (docType.isArchive) inspectZipEntries(destFile) else emptyList()
        val preview = buildLocalPreviewSummary(docType, bytes, archiveEntries)

        onProgress(1.0f)
        return PreparedDocument(
            attachmentId = attachmentId,
            file = destFile,
            fileName = safeFileName,
            type = docType,
            mimeType = mimeType,
            sizeBytes = bytes.size.toLong(),
            sha256 = sha256,
            archiveEntries = archiveEntries,
            previewSummary = preview
        )
    }

    private fun queryDisplayName(uri: Uri): String? {
        if (uri.scheme == "file") {
            return uri.lastPathSegment
        }
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else null
                }
        }.getOrNull() ?: uri.lastPathSegment
    }

    private fun sanitizeFileName(raw: String, fallbackExt: String): String {
        val base = raw.substringAfterLast('/').substringAfterLast('\\')
            .replace(Regex("[\\r\\n\\t\\u0000]"), "_")
            .trim()
            .ifBlank { "document.$fallbackExt" }
        return if (base.contains('.')) base else "$base.$fallbackExt"
    }

    private fun inspectZipEntries(zipFile: File): List<String> {
        val entries = mutableListOf<String>()
        runCatching {
            ZipInputStream(zipFile.inputStream().buffered()).use { zis ->
                while (entries.size < MAX_ZIP_LIST_ENTRIES) {
                    val entry = zis.nextEntry ?: break
                    val name = entry.name
                    if (!entry.isDirectory && !name.contains("..") && !name.startsWith("/")) {
                        entries += name
                    }
                    zis.closeEntry()
                }
            }
        }
        return entries
    }

    private fun buildLocalPreviewSummary(
        type: SupportedDocumentType,
        bytes: ByteArray,
        archiveEntries: List<String>
    ): String? {
        return when (type) {
            SupportedDocumentType.TXT,
            SupportedDocumentType.CSV -> {
                val text = bytes.decodeToString(throwOnInvalidSequence = false)
                    .lineSequence()
                    .take(12)
                    .joinToString("\n")
                    .take(600)
                    .trim()
                text.ifBlank { null }
            }
            SupportedDocumentType.ZIP -> {
                if (archiveEntries.isEmpty()) "أرشيف ZIP"
                else "أرشيف ZIP يحتوي على ${archiveEntries.size} عنصر: ${archiveEntries.take(6).joinToString(", ")}"
            }
            else -> null
        }
    }

    companion object {
        const val MAX_FILE_BYTES = 25L * 1024L * 1024L
        private const val MAX_ZIP_LIST_ENTRIES = 100
    }
}
