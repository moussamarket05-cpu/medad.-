package com.medad.reader.data.model

enum class DocumentFormat(
    val displayNameAr: String,
    val extensions: Set<String>,
    val mimeTypes: Set<String>
) {
    PDF(
        displayNameAr = "PDF",
        extensions = setOf("pdf"),
        mimeTypes = setOf("application/pdf")
    ),
    TXT(
        displayNameAr = "نصي (TXT)",
        extensions = setOf("txt"),
        mimeTypes = setOf("text/plain")
    ),
    DOC(
        displayNameAr = "وورد قديم (DOC)",
        extensions = setOf("doc"),
        mimeTypes = setOf("application/msword")
    ),
    DOCX(
        displayNameAr = "وورد (DOCX)",
        extensions = setOf("docx"),
        mimeTypes = setOf("application/vnd.openxmlformats-officedocument.wordprocessingml.document")
    ),
    RTF(
        displayNameAr = "نص منسق (RTF)",
        extensions = setOf("rtf"),
        mimeTypes = setOf("application/rtf", "text/rtf")
    ),
    EPUB(
        displayNameAr = "كتاب إلكتروني (EPUB)",
        extensions = setOf("epub"),
        mimeTypes = setOf("application/epub+zip")
    ),
    HTML(
        displayNameAr = "صفحة ويب (HTML)",
        extensions = setOf("html", "htm"),
        mimeTypes = setOf("text/html", "application/xhtml+xml")
    ),
    UNKNOWN(
        displayNameAr = "غير مدعوم",
        extensions = emptySet(),
        mimeTypes = emptySet()
    );

    val isSupported: Boolean
        get() = this != UNKNOWN

    companion object {
        fun detect(fileName: String?, mimeType: String?): DocumentFormat {
            val normalizedMime = mimeType?.lowercase()?.substringBefore(';')?.trim()
            if (!normalizedMime.isNullOrBlank()) {
                entries.firstOrNull { it != UNKNOWN && normalizedMime in it.mimeTypes }?.let {
                    return it
                }
            }
            val ext = fileName?.substringAfterLast('.', "")?.lowercase()?.trim()
            if (!ext.isNullOrBlank()) {
                entries.firstOrNull { it != UNKNOWN && ext in it.extensions }?.let {
                    return it
                }
            }
            return UNKNOWN
        }

        val supportedMimeTypes: Array<String> = entries
            .filter { it.isSupported }
            .flatMap { it.mimeTypes }
            .distinct()
            .toTypedArray()
    }
}
