package app.pontocerto.email

import android.content.Context
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper

object PdfText {
    @Volatile private var initialized = false

    fun extract(context: Context, bytes: ByteArray): String? = runCatching {
        if (!initialized) {
            PDFBoxResourceLoader.init(context.applicationContext)
            initialized = true
        }
        PDDocument.load(bytes).use { doc -> PDFTextStripper().getText(doc) }
    }.getOrNull()
}
