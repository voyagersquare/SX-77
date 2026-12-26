package com.voyagersquare.sx77.gl

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import com.voyagersquare.sx77.film.PolaroidFrameTone
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure geometric specification for authentic Polaroid SX-70 integral prints (88 x 107 mm,
 * inner image 79 x 79 mm square). Pure Kotlin for direct JVM unit testing.
 */
object PolaroidFrameSpec {
    const val PHYSICAL_WIDTH_MM = 88.0f
    const val PHYSICAL_HEIGHT_MM = 107.0f
    const val IMAGE_SIZE_MM = 79.0f
    const val SIDE_MARGIN_MM = 4.5f
    const val TOP_MARGIN_MM = 4.5f
    const val BOTTOM_CHIN_MM = 23.5f

    const val FRAME_ASPECT_RATIO: Float = PHYSICAL_WIDTH_MM / PHYSICAL_HEIGHT_MM

    data class FrameLayoutPx(
        val totalWidth: Int,
        val totalHeight: Int,
        val imageLeft: Int,
        val imageTop: Int,
        val imageSize: Int
    )

    /**
     * Computes exact integer pixel geometry for an authentic 88 x 107 mm Polaroid SX-70 frame
     * wrapping a square [imageSizePx] x [imageSizePx] instant photograph.
     */
    fun computeLayout(imageSizePx: Int): FrameLayoutPx {
        val safeImage = imageSizePx.coerceAtLeast(64)
        val sideMargin = (safeImage * (SIDE_MARGIN_MM / IMAGE_SIZE_MM)).roundToInt().coerceAtLeast(4)
        val topMargin = (safeImage * (TOP_MARGIN_MM / IMAGE_SIZE_MM)).roundToInt().coerceAtLeast(4)
        val bottomChin = (safeImage * (BOTTOM_CHIN_MM / IMAGE_SIZE_MM)).roundToInt().coerceAtLeast(16)
        return FrameLayoutPx(
            totalWidth = safeImage + sideMargin * 2,
            totalHeight = topMargin + safeImage + bottomChin,
            imageLeft = sideMargin,
            imageTop = topMargin,
            imageSize = safeImage
        )
    }
}

/**
 * Renders the iconic 88 x 107 mm Polaroid SX-70 vintage cardstock frame around a developed 1:1
 * square Polaroid photograph, featuring:
 * - Randomized per-shot non-pure-white cardstock tones (light silver-grey, darker dove-grey,
 *   or warm brownish-grey-white — never clinical #FFFFFF)
 * - Subtle diagonal Polaroid embossed paper grain & gentle aged edge shading
 * - Realistic recessed inner bevel where the glossy square emulsion meets the cardstock window
 */
object PolaroidFrameRenderer {

    /**
     * Wraps the developed [squarePhoto] into a brand-new framed Polaroid SX-70 print Bitmap.
     * Caller owns the returned Bitmap and may recycle [squarePhoto] afterward.
     */
    fun composeFramedPrint(squarePhoto: Bitmap, tone: PolaroidFrameTone): Bitmap {
        val imgSize = minOf(squarePhoto.width, squarePhoto.height).coerceAtLeast(64)
        val layout = PolaroidFrameSpec.computeLayout(imgSize)

        val framed = Bitmap.createBitmap(layout.totalWidth, layout.totalHeight, Bitmap.Config.ARGB_8888)

        // 1. Fill cardstock pixels with non-pure-white base tone + subtle Polaroid diagonal embossing & organic aging
        renderCardstockPixels(framed, layout, tone)

        val canvas = Canvas(framed)

        // 2. Draw the square developed instant photo into the exact 79x79mm window
        val srcRect = if (squarePhoto.width == squarePhoto.height) {
            Rect(0, 0, squarePhoto.width, squarePhoto.height)
        } else {
            val dx = (squarePhoto.width - imgSize) / 2
            val dy = (squarePhoto.height - imgSize) / 2
            Rect(dx, dy, dx + imgSize, dy + imgSize)
        }
        val dstRect = Rect(
            layout.imageLeft,
            layout.imageTop,
            layout.imageLeft + layout.imageSize,
            layout.imageTop + layout.imageSize
        )
        canvas.drawBitmap(squarePhoto, srcRect, dstRect, Paint(Paint.FILTER_BITMAP_FLAG))

        // 3. Subtle recessed inner bevel shadow where cardstock window frames the glossy Polaroid print
        drawRecessedWindowBevel(canvas, dstRect, layout.totalWidth)

        // 4. Faint organic outer print edge shadow so scanned Polaroid cardstock feels tangible
        drawOuterCardEdge(canvas, layout.totalWidth, layout.totalHeight, tone)

        return framed
    }

    private fun renderCardstockPixels(
        bitmap: Bitmap,
        layout: PolaroidFrameSpec.FrameLayoutPx,
        tone: PolaroidFrameTone
    ) {
        val w = layout.totalWidth
        val h = layout.totalHeight
        val rowBuf = IntArray(w)

        val baseR = tone.baseR * 255f
        val baseG = tone.baseG * 255f
        val baseB = tone.baseB * 255f
        val texAmp = tone.textureStrength * 255f
        val ageAmp = tone.edgeAgingStrength * 255f
        val seed = tone.textureSeed

        val innerLeft = layout.imageLeft + 2
        val innerRight = layout.imageLeft + layout.imageSize - 2
        val innerTop = layout.imageTop + 2
        val innerBottom = layout.imageTop + layout.imageSize - 2

        val invW = 1f / w.coerceAtLeast(1)
        val invH = 1f / h.coerceAtLeast(1)

        // Subtle Polaroid satin-plastic micro-grain (crisp laminate, never blurred by the camera lens)
        val sheenPeriod = (w / 240f).coerceAtLeast(2.2f)

        for (y in 0 until h) {
            val ny = y * invH
            val edgeY = minOf(ny, 1f - ny)
            val insideImageY = y in innerTop until innerBottom

            for (x in 0 until w) {
                if (insideImageY && x in innerLeft until innerRight) {
                    rowBuf[x] = Color.BLACK
                    continue
                }
                val nx = x * invW
                val edgeX = minOf(nx, 1f - nx)

                // Ultra-fine matte-satin plastic micro-speckle
                var hVal = (x * 374761393) xor (y * 668265263) xor (seed * 1442695041)
                hVal = (hVal xor (hVal ushr 13)) * 1274126177
                val fineNoise = (((hVal ushr 24) and 0xFF) / 255f) - 0.5f

                // Very delicate Polaroid laminate micro-embossing (noticeably smoother than fabric)
                val diag1 = abs((((x + y) / sheenPeriod) % 2f) - 1f) - 0.5f
                val diag2 = abs((((x - y + h) / sheenPeriod) % 2f) - 1f) - 0.5f
                val satinMicro = (diag1 + diag2) * 0.14f

                // Gentle plastic sheen gradient + faint vintage edge darkening
                val broadShift = ((nx - 0.5f) * 0.40f + (ny - 0.45f) * 0.50f) * ageAmp
                val edgeDarken = (1f - (minOf(edgeX, edgeY) / 0.06f).coerceIn(0f, 1f)) * ageAmp * 0.75f

                val delta = (fineNoise * 0.85f + satinMicro) * texAmp - broadShift - edgeDarken
                val r = (baseR + delta).roundToInt().coerceIn(145, 244)
                val g = (baseG + delta * 0.98f).roundToInt().coerceIn(144, 244)
                val b = (baseB + delta * 0.94f).roundToInt().coerceIn(138, 244)

                rowBuf[x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
            bitmap.setPixels(rowBuf, 0, w, 0, y, w, 1)
        }
    }

    private fun drawRecessedWindowBevel(canvas: Canvas, dst: Rect, totalWidth: Int) {
        val bevelPx = (totalWidth * 0.0045f).coerceAtLeast(2f)

        // Subtle dark drop shadow cast along the top & left inner window lips
        val topShadow = Paint().apply {
            shader = LinearGradient(
                dst.left.toFloat(), dst.top.toFloat(),
                dst.left.toFloat(), dst.top + bevelPx * 1.4f,
                Color.argb(72, 18, 20, 18), Color.TRANSPARENT, Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(
            dst.left.toFloat(), dst.top.toFloat(),
            dst.right.toFloat(), dst.top + bevelPx * 1.4f,
            topShadow
        )

        val leftShadow = Paint().apply {
            shader = LinearGradient(
                dst.left.toFloat(), dst.top.toFloat(),
                dst.left + bevelPx * 1.2f, dst.top.toFloat(),
                Color.argb(56, 18, 20, 18), Color.TRANSPARENT, Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(
            dst.left.toFloat(), dst.top.toFloat(),
            dst.left + bevelPx * 1.2f, dst.bottom.toFloat(),
            leftShadow
        )

        // Crisp hairline inner window seam
        val seamPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (totalWidth * 0.0014f).coerceAtLeast(1.2f)
            color = Color.argb(62, 35, 36, 34)
        }
        canvas.drawRect(dst, seamPaint)

        // Very faint bottom recessed highlight lip
        val bottomHighlight = Paint().apply {
            color = Color.argb(42, 255, 253, 248)
            strokeWidth = (totalWidth * 0.0014f).coerceAtLeast(1.2f)
        }
        canvas.drawLine(
            dst.left.toFloat(), dst.bottom + bottomHighlight.strokeWidth,
            dst.right.toFloat(), dst.bottom + bottomHighlight.strokeWidth,
            bottomHighlight
        )
    }

    private fun drawOuterCardEdge(canvas: Canvas, width: Int, height: Int, tone: PolaroidFrameTone) {
        val stroke = (width * 0.0022f).coerceAtLeast(1.5f)
        val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            val alpha = (28 + (tone.edgeAgingStrength * 700f).roundToInt()).coerceIn(24, 64)
            color = Color.argb(alpha, 70, 68, 64)
        }
        canvas.drawRect(
            stroke * 0.5f,
            stroke * 0.5f,
            width - stroke * 0.5f,
            height - stroke * 0.5f,
            edgePaint
        )
    }
}
