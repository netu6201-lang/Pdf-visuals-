package com.example.pdf_processing

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import com.example.local_database.ArchiveRepository
import com.example.local_database.BookEntity
import com.example.local_database.PageTextCacheEntity
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicBoolean

data class ExtractedPageContent(
    val pageNumber: Int,
    val fullText: String,
    val paragraphs: List<String>
)

class PdfProcessingEngine(
    private val context: Context,
    private val repository: ArchiveRepository
) {
    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val stringListAdapter = moshi.adapter<List<String>>(
        Types.newParameterizedType(List::class.java, String::class.java)
    )

    companion object {
        private val pdfBoxInitialized = AtomicBoolean(false)

        fun segmentParagraphs(text: String): List<String> {
            if (text.isBlank()) return emptyList()
            val normalized = text.replace("\r\n", "\n").replace("\r", "\n")
            val byBlankLines = normalized
                .split(Regex("\n\\s*\n+"))
                .map { it.replace(Regex("\\s+"), " ").trim() }
                .filter { it.length >= 16 }

            if (byBlankLines.size >= 2) return byBlankLines

            val flat = normalized.replace(Regex("\\s+"), " ").trim()
            val sentences = flat.split(Regex("(?<=[.!?])\\s+"))
            val grouped = mutableListOf<String>()
            val current = StringBuilder()
            for (sentence in sentences) {
                if (current.length + sentence.length > 360 && current.isNotEmpty()) {
                    grouped += current.toString().trim()
                    current.clear()
                }
                current.append(sentence).append(' ')
            }
            if (current.isNotBlank()) grouped += current.toString().trim()
            return grouped.ifEmpty { listOf(flat) }
        }
    }

    private fun ensurePdfBoxInitialized() {
        if (pdfBoxInitialized.compareAndSet(false, true)) {
            runCatching { PDFBoxResourceLoader.init(context.applicationContext) }
        }
    }

    /**
     * Imports a user-selected PDF URI via Storage Access Framework without copying the full PDF.
     * Preserves original file references, extracts metadata via PDFBox, and renders a cover thumbnail.
     */
    suspend fun importPdfFromUri(uri: Uri): Result<BookEntity> = withContext(Dispatchers.IO) {
        runCatching {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }

            val existing = repository.getBookByUri(uri.toString())
            if (existing != null) {
                val updated = existing.copy(lastOpenedAt = System.currentTimeMillis())
                repository.updateBook(updated)
                return@runCatching updated
            }

            ensurePdfBoxInitialized()

            var title = resolveDisplayName(uri)
                .removeSuffix(".pdf")
                .removeSuffix(".PDF")
                .replace('_', ' ')
                .trim()
                .ifBlank { "Untitled Volume" }
            var author = "Unknown Author"
            var totalPages = 0

            // Extract metadata via PDFBox
            context.contentResolver.openInputStream(uri)?.use { stream ->
                PDDocument.load(stream).use { doc ->
                    totalPages = doc.numberOfPages
                    val info = doc.documentInformation
                    val metaTitle = info?.title?.trim()
                    if (!metaTitle.isNullOrBlank()) {
                        title = metaTitle
                    }
                    val metaAuthor = info?.author?.trim()
                    if (!metaAuthor.isNullOrBlank()) {
                        author = metaAuthor
                    }
                }
            }

            // Fallback page count & cover thumbnail via native PdfRenderer
            var thumbnailPath: String? = null
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    if (totalPages <= 0) {
                        totalPages = renderer.pageCount
                    }
                    if (renderer.pageCount > 0) {
                        thumbnailPath = renderCoverThumbnail(renderer)
                    }
                }
            }

            if (totalPages <= 0) {
                error("Could not read pages from the selected PDF file.")
            }

            val entity = BookEntity(
                title = title,
                author = author,
                fileUri = uri.toString(),
                thumbnailPath = thumbnailPath,
                totalPages = totalPages,
                lastReadPage = 1,
                readingProgress = 1f / totalPages.toFloat()
            )
            val id = repository.insertBook(entity)
            entity.copy(id = id)
        }
    }

    /**
     * Extracts full text and segmented paragraphs for a 1-indexed PDF page, using Room cache first.
     */
    suspend fun extractPageText(book: BookEntity, pageNumber: Int): ExtractedPageContent =
        withContext(Dispatchers.IO) {
            val cached = repository.getCachedPageText(book.id, pageNumber)
            if (cached != null) {
                val paragraphs = runCatching {
                    stringListAdapter.fromJson(cached.paragraphsJson).orEmpty()
                }.getOrDefault(segmentParagraphs(cached.extractedText))
                return@withContext ExtractedPageContent(
                    pageNumber = pageNumber,
                    fullText = cached.extractedText,
                    paragraphs = paragraphs
                )
            }

            ensurePdfBoxInitialized()
            val uri = Uri.parse(book.fileUri)
            val rawText = runCatching {
                context.contentResolver.openInputStream(uri)?.use { inputStream ->
                    PDDocument.load(inputStream).use { document ->
                        val clamped = pageNumber.coerceIn(1, document.numberOfPages.coerceAtLeast(1))
                        val stripper = PDFTextStripper().apply {
                            startPage = clamped
                            endPage = clamped
                            sortByPosition = true
                        }
                        stripper.getText(document).trim()
                    }
                }.orEmpty()
            }.getOrDefault("")

            val paragraphs = segmentParagraphs(rawText)
            val paragraphsJson = stringListAdapter.toJson(paragraphs)
            repository.cachePageText(
                PageTextCacheEntity(
                    bookId = book.id,
                    pageNumber = pageNumber,
                    extractedText = rawText,
                    paragraphsJson = paragraphsJson
                )
            )
            ExtractedPageContent(
                pageNumber = pageNumber,
                fullText = rawText,
                paragraphs = paragraphs
            )
        }

    /**
     * Extracts text for an explicitly user-approved page range (1-indexed inclusive).
     */
    suspend fun extractPageRange(
        book: BookEntity,
        startPage: Int,
        endPage: Int,
        onPageProgress: (current: Int, total: Int) -> Unit = { _, _ -> }
    ): List<ExtractedPageContent> = withContext(Dispatchers.IO) {
        val clampedStart = startPage.coerceIn(1, book.totalPages.coerceAtLeast(1))
        val clampedEnd = endPage.coerceIn(clampedStart, book.totalPages.coerceAtLeast(clampedStart))
        val total = clampedEnd - clampedStart + 1
        val results = mutableListOf<ExtractedPageContent>()

        // Load already cached pages first
        val cachedMap = repository.getCachedPageRange(book.id, clampedStart, clampedEnd)
            .associateBy { it.pageNumber }

        val missingPages = (clampedStart..clampedEnd).filter { it !in cachedMap }
        val newlyExtracted = mutableMapOf<Int, ExtractedPageContent>()

        if (missingPages.isNotEmpty()) {
            ensurePdfBoxInitialized()
            val uri = Uri.parse(book.fileUri)
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    PDDocument.load(stream).use { doc ->
                        val stripper = PDFTextStripper().apply { sortByPosition = true }
                        missingPages.forEachIndexed { idx, page ->
                            stripper.startPage = page
                            stripper.endPage = page
                            val text = runCatching { stripper.getText(doc).trim() }.getOrDefault("")
                            val paragraphs = segmentParagraphs(text)
                            repository.cachePageText(
                                PageTextCacheEntity(
                                    bookId = book.id,
                                    pageNumber = page,
                                    extractedText = text,
                                    paragraphsJson = stringListAdapter.toJson(paragraphs)
                                )
                            )
                            newlyExtracted[page] = ExtractedPageContent(page, text, paragraphs)
                            onPageProgress(idx + 1, total)
                        }
                    }
                }
            }
        }

        for (page in clampedStart..clampedEnd) {
            val cached = cachedMap[page]
            if (cached != null) {
                val paragraphs = runCatching {
                    stringListAdapter.fromJson(cached.paragraphsJson).orEmpty()
                }.getOrDefault(segmentParagraphs(cached.extractedText))
                results += ExtractedPageContent(page, cached.extractedText, paragraphs)
            } else {
                results += newlyExtracted[page] ?: ExtractedPageContent(page, "", emptyList())
            }
            onPageProgress(results.size, total)
        }

        results
    }

    private fun renderCoverThumbnail(renderer: PdfRenderer): String? {
        return runCatching {
            renderer.openPage(0).use { page ->
                val targetWidth = 360
                val ratio = page.height.toFloat() / page.width.coerceAtLeast(1).toFloat()
                val targetHeight = (targetWidth * ratio).toInt().coerceIn(240, 560)
                val bitmap = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
                Canvas(bitmap).drawColor(Color.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                val thumbDir = File(context.filesDir, "thumbnails").apply { mkdirs() }
                val outFile = File(thumbDir, "cover_${System.currentTimeMillis()}.png")
                FileOutputStream(outFile).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 90, out)
                }
                bitmap.recycle()
                outFile.absolutePath
            }
        }.getOrNull()
    }

    private fun resolveDisplayName(uri: Uri): String {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else null
                }
        }.getOrNull() ?: uri.lastPathSegment ?: "Untitled Volume"
    }
}
