package com.sai.app.feature.files

enum class SupportedDocumentType(
    val extension: String,
    val displayBadge: String,
    val mimeTypes: Set<String>,
    val isArchive: Boolean = false
) {
    DOCX(
        extension = "docx",
        displayBadge = "DOCX",
        mimeTypes = setOf("application/vnd.openxmlformats-officedocument.wordprocessingml.document")
    ),
    PDF(
        extension = "pdf",
        displayBadge = "PDF",
        mimeTypes = setOf("application/pdf")
    ),
    TXT(
        extension = "txt",
        displayBadge = "TXT",
        mimeTypes = setOf("text/plain")
    ),
    XLSX(
        extension = "xlsx",
        displayBadge = "XLSX",
        mimeTypes = setOf("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ),
    CSV(
        extension = "csv",
        displayBadge = "CSV",
        mimeTypes = setOf("text/csv", "text/comma-separated-values", "application/csv")
    ),
    PPTX(
        extension = "pptx",
        displayBadge = "PPTX",
        mimeTypes = setOf("application/vnd.openxmlformats-officedocument.presentationml.presentation")
    ),
    ZIP(
        extension = "zip",
        displayBadge = "ZIP",
        mimeTypes = setOf("application/zip", "application/x-zip-compressed"),
        isArchive = true
    );

    val primaryMimeType: String get() = mimeTypes.first()

    companion object {
        val pickerMimeTypes: Array<String> = arrayOf(
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/pdf",
            "text/plain",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "text/csv",
            "text/comma-separated-values",
            "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            "application/zip",
            "application/x-zip-compressed"
        )

        fun resolve(fileName: String?, mimeType: String?): SupportedDocumentType? {
            val ext = fileName?.substringAfterLast('.', "")?.lowercase()?.trim().orEmpty()
            entries.firstOrNull { it.extension == ext }?.let { return it }
            val cleanMime = mimeType?.lowercase()?.substringBefore(';')?.trim().orEmpty()
            return entries.firstOrNull { cleanMime in it.mimeTypes }
        }
    }
}
