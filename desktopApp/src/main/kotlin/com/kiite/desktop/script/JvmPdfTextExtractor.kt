package com.kiite.desktop.script

import com.kiite.player.core.PdfTextExtractor
import java.io.File
import org.apache.pdfbox.Loader
import org.apache.pdfbox.text.PDFTextStripper

/**
 * PDFBox 3.x 纯 JVM 台本 PDF 文本抽取。
 * - 加密 / 损坏 / 扫描无文字 PDF 一律返回 null，由 `ScriptParser` 给出非阻塞降级提示，绝不影响音频播放；
 * - 限制最大页数防止超大 PDF 卡死 UI。
 */
class JvmPdfTextExtractor(
    private val maxPages: Int = 400,
) : PdfTextExtractor {

    override fun extract(file: File): String? {
        if (!file.isFile || file.length() <= 0L || file.length() > MAX_BYTES) return null
        return try {
            Loader.loadPDF(file).use { doc ->
                if (doc.isEncrypted) return null
                val stripper = PDFTextStripper()
                stripper.startPage = 1
                stripper.endPage = minOf(doc.numberOfPages, maxPages)
                if (stripper.endPage < 1) return null
                val text = stripper.getText(doc)?.trim().orEmpty()
                text.takeIf { it.isNotBlank() }
            }
        } catch (_: Throwable) {
            null
        }
    }

    companion object {
        private const val MAX_BYTES = 64L * 1024L * 1024L
    }
}
