package com.medad.reader.engine.common

import android.content.Context
import android.net.Uri
import com.medad.reader.data.model.DocumentFormat
import com.medad.reader.engine.pdf.PdfDocumentEngine
import com.medad.reader.engine.text.DocLegacyDocumentEngine
import com.medad.reader.engine.text.DocxDocumentEngine
import com.medad.reader.engine.text.EpubDocumentEngine
import com.medad.reader.engine.text.HtmlDocumentEngine
import com.medad.reader.engine.text.RtfDocumentEngine
import com.medad.reader.engine.text.TxtDocumentEngine

object DocumentEngineFactory {
    fun create(
        context: Context,
        documentId: String,
        uri: Uri,
        format: DocumentFormat
    ): DocumentEngine? = when (format) {
        DocumentFormat.PDF -> PdfDocumentEngine(context, uri)
        DocumentFormat.TXT -> TxtDocumentEngine(context, uri)
        DocumentFormat.DOCX -> DocxDocumentEngine(context, uri, documentId)
        DocumentFormat.DOC -> DocLegacyDocumentEngine(context, uri)
        DocumentFormat.RTF -> RtfDocumentEngine(context, uri)
        DocumentFormat.EPUB -> EpubDocumentEngine(context, uri, documentId)
        DocumentFormat.HTML -> HtmlDocumentEngine(context, uri)
        DocumentFormat.UNKNOWN -> null
    }
}
