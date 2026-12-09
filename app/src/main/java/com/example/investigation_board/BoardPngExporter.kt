package com.example.investigation_board

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.local_database.KnowledgeEdgeEntity
import com.example.local_database.KnowledgeNodeEntity
import com.example.local_database.VisualBoardEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Renders an Investigation Board to a high-resolution PNG bitmap and saves it via MediaStore.
 */
object BoardPngExporter {

    suspend fun exportBoardToPng(
        context: Context,
        board: VisualBoardEntity,
        nodes: List<KnowledgeNodeEntity>,
        edges: List<KnowledgeEdgeEntity>
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = renderBoardBitmap(board, nodes, edges)
            val safeName = board.title
                .replace(Regex("[^A-Za-z0-9._-]"), "_")
                .take(36)
                .ifBlank { "investigation_board" }
            val fileName = "${safeName}_${System.currentTimeMillis()}.png"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(
                        MediaStore.Images.Media.RELATIVE_PATH,
                        Environment.DIRECTORY_PICTURES + "/VisualArchive"
                    )
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: error("Could not create image file in MediaStore.")
                resolver.openOutputStream(uri)?.use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
                } ?: error("Failed to open output stream for PNG export.")
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                bitmap.recycle()
                "Pictures/VisualArchive/$fileName"
            } else {
                val dir = File(
                    context.getExternalFilesDir(Environment.DIRECTORY_PICTURES),
                    "VisualArchive"
                ).apply { mkdirs() }
                val outFile = File(dir, fileName)
                FileOutputStream(outFile).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
                }
                bitmap.recycle()
                outFile.absolutePath
            }
        }
    }

    fun renderBoardBitmap(
        board: VisualBoardEntity,
        nodes: List<KnowledgeNodeEntity>,
        edges: List<KnowledgeEdgeEntity>
    ): Bitmap {
        val cardW = 280f
        val cardH = 156f
        val margin = 120f

        val minX = (nodes.minOfOrNull { it.posX } ?: 0f) - margin
        val minY = (nodes.minOfOrNull { it.posY } ?: 0f) - margin - 70f
        val maxX = (nodes.maxOfOrNull { it.posX + cardW } ?: 1280f) + margin
        val maxY = (nodes.maxOfOrNull { it.posY + cardH } ?: 860f) + margin

        val width = (maxX - minX).toInt().coerceIn(1200, 3200)
        val height = (maxY - minY).toInt().coerceIn(840, 2600)

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Dark walnut corkboard background
        canvas.drawColor(Color.parseColor("#1B1715"))

        // Subtle archival dot/grid
        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2A2420")
            strokeWidth = 1.5f
        }
        var gx = 0f
        while (gx < width) {
            canvas.drawLine(gx, 0f, gx, height.toFloat(), gridPaint)
            gx += 64f
        }
        var gy = 0f
        while (gy < height) {
            canvas.drawLine(0f, gy, width.toFloat(), gy, gridPaint)
            gy += 64f
        }

        // Header dossier banner
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#EDEAE2")
            textSize = 34f
            isFakeBoldText = true
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#C9A25B")
            textSize = 18f
        }
        canvas.drawText("VISUAL ARCHIVE // ${board.title}", 48f, 56f, titlePaint)
        canvas.drawText(
            "Source: ${board.sourcePagesLabel.ifBlank { "Archive" }}  •  ${nodes.size} nodes  •  ${edges.size} connections",
            48f,
            84f,
            subtitlePaint
        )

        val nodeById = nodes.associateBy { it.id }

        // Draw crimson/brass relationship threads
        val solidEdgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#B83B3B")
            strokeWidth = 4f
            style = Paint.Style.STROKE
        }
        val inferredEdgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#C9A25B")
            strokeWidth = 3.5f
            style = Paint.Style.STROKE
            pathEffect = DashPathEffect(floatArrayOf(12f, 8f), 0f)
        }
        val edgeLabelBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#141213")
        }
        val edgeLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#EDEAE2")
            textSize = 16f
            textAlign = Paint.Align.CENTER
        }

        edges.forEach { edge ->
            val src = nodeById[edge.sourceNodeId] ?: return@forEach
            val dst = nodeById[edge.targetNodeId] ?: return@forEach
            val sx = src.posX - minX + cardW / 2f
            val sy = src.posY - minY + 18f
            val dx = dst.posX - minX + cardW / 2f
            val dy = dst.posY - minY + 18f
            canvas.drawLine(sx, sy, dx, dy, if (edge.isInferred) inferredEdgePaint else solidEdgePaint)

            val mx = (sx + dx) / 2f
            val my = (sy + dy) / 2f
            val label = edge.relationship.take(26)
            val tw = edgeLabelPaint.measureText(label) + 20f
            canvas.drawRoundRect(
                RectF(mx - tw / 2f, my - 15f, mx + tw / 2f, my + 12f),
                8f,
                8f,
                edgeLabelBg
            )
            canvas.drawText(label, mx, my + 4f, edgeLabelPaint)
        }

        // Draw evidence cards
        val cardFill = Paint(Paint.ANTI_ALIAS_FLAG)
        val cardBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
        }
        val pinPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val nodeTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#EDEAE2")
            textSize = 21f
            isFakeBoldText = true
        }
        val nodeBodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#B5AFA4")
            textSize = 15f
        }
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#C9A25B")
            textSize = 14f
        }

        nodes.forEach { node ->
            val x = node.posX - minX
            val y = node.posY - minY
            val rect = RectF(x, y, x + cardW, y + cardH)

            cardFill.color = if (node.isManualNote) {
                Color.parseColor("#2C2618")
            } else {
                Color.parseColor("#1D1C21")
            }
            cardBorder.color = when (node.type.lowercase()) {
                "person" -> Color.parseColor("#C9A25B")
                "historical_event", "event" -> Color.parseColor("#B83B3B")
                "location" -> Color.parseColor("#5A9AA8")
                "organization", "civilization" -> Color.parseColor("#8C72B8")
                else -> Color.parseColor("#5E9E76")
            }

            canvas.drawRoundRect(rect, 14f, 14f, cardFill)
            canvas.drawRoundRect(rect, 14f, 14f, cardBorder)

            // Pushpin
            pinPaint.color = if (node.isManualNote) Color.parseColor("#C9A25B") else Color.parseColor("#B83B3B")
            canvas.drawCircle(x + cardW / 2f, y + 14f, 8f, pinPaint)

            // Type & source page badge
            val pageTag = node.sourcePages.takeIf { it.isNotBlank() }?.let { "P. $it" } ?: "NOTE"
            canvas.drawText("${node.type.uppercase()}  •  $pageTag", x + 16f, y + 44f, badgePaint)

            // Title & truncated description lines
            canvas.drawText(node.title.take(24), x + 16f, y + 74f, nodeTitlePaint)
            val desc = node.description.replace("\n", " ")
            canvas.drawText(desc.take(36), x + 16f, y + 104f, nodeBodyPaint)
            if (desc.length > 36) {
                canvas.drawText(desc.drop(36).take(36), x + 16f, y + 126f, nodeBodyPaint)
            }
        }

        return bitmap
    }
}
