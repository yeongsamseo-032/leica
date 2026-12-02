package com.leicastyle.camera.processor

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.camera.core.ImageProxy
import com.leicastyle.camera.model.LeicaPreset
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.pow

object LeicaImageProcessor {

    /**
     * Fast ColorMatrix used for real-time RenderEffect viewfinder preview on Android 12+.
     */
    fun buildColorMatrix(preset: LeicaPreset, intensity: Float): ColorMatrix {
        val t = intensity.coerceIn(0f, 1f)
        val contrast = 1f + (preset.contrast - 1f) * t
        val saturation = 1f + (preset.saturation - 1f) * t
        val warmth = preset.warmth * t
        val lift = preset.shadowLift * t

        val satMatrix = ColorMatrix().apply { setSaturation(saturation) }

        val translate = (-0.5f * contrast + 0.5f) * 255f + lift
        val contrastMatrix = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, translate,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )

        val redScale = 1f + warmth * 0.5f
        val blueScale = 1f - warmth * 0.5f
        val warmthMatrix = ColorMatrix(
            floatArrayOf(
                redScale, 0f, 0f, 0f, 0f,
                0f, 1f, 0f, 0f, 0f,
                0f, 0f, blueScale, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        )

        val result = ColorMatrix()
        result.postConcat(satMatrix)
        result.postConcat(contrastMatrix)
        result.postConcat(warmthMatrix)
        return result
    }

    fun imageProxyToBitmap(image: ImageProxy): Bitmap {
        val buffer = image.planes[0].buffer
        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)
        val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        val rotation = image.imageInfo.rotationDegrees
        if (rotation == 0) return raw

        val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
        val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
        if (rotated !== raw) raw.recycle()
        return rotated
    }

    /**
     * Builds a 256-entry non-linear S-curve + highlight roll-off lookup table.
     */
    private fun buildToneCurveLut(preset: LeicaPreset, t: Float): IntArray {
        val lut = IntArray(256)
        val sStrength = preset.sCurveStrength * t
        val rolloff = preset.highlightRolloff * t
        val liftNorm = (preset.shadowLift * t) / 255f

        for (i in 0..255) {
            var x = (i / 255f + liftNorm).coerceIn(0f, 1f)

            // 1. Smooth S-curve (Hermite blend toward 3x^2 - 2x^3)
            if (sStrength > 0.001f) {
                val sCurve = x * x * (3f - 2f * x)
                x = x * (1f - sStrength) + sCurve * sStrength
            }

            // 2. Highlight roll-off above 0.72 so bright skies/lights keep detail
            if (rolloff > 0.001f && x > 0.72f) {
                val over = (x - 0.72f) / 0.28f
                val compressed = 0.72f + 0.28f * over.pow(1f + rolloff * 1.6f)
                // Gently pull peak white down slightly for filmic highlight ceiling
                val ceiling = 1f - rolloff * 0.08f
                x = (compressed * (1f - rolloff * 0.25f) + (x * ceiling) * (rolloff * 0.25f))
            }

            lut[i] = (x.coerceIn(0f, 1f) * 255f + 0.5f).toInt().coerceIn(0, 255)
        }
        return lut
    }

    /**
     * Full Leica-style pipeline:
     * 1. Digital sharpening softening (if softBlurRadius > 0)
     * 2. Non-linear S-curve & highlight roll-off LUT
     * 3. Leica selective color rendering (tame neon green/cyan, deepen blues, warm highlights)
     * 4. Subtle luminance-weighted organic film grain
     * 5. Radial optical vignette
     */
    fun applyLeicaLook(
        source: Bitmap,
        preset: LeicaPreset,
        intensity: Float
    ): Bitmap {
        val t = intensity.coerceIn(0f, 1f)
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawBitmap(source, 0f, 0f, null)

        if (preset.id == "original" || t <= 0.01f) {
            return out
        }

        // 1. Subtle film softening to tame Samsung's harsh digital sharpening
        val softAmount = (preset.softBlurRadius * t).coerceIn(0f, 0.75f)
        if (softAmount > 0.03f) {
            val downW = (source.width / 2).coerceAtLeast(1)
            val downH = (source.height / 2).coerceAtLeast(1)
            val softened = Bitmap.createScaledBitmap(source, downW, downH, true)
            val softPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                alpha = (softAmount * 95f).toInt().coerceIn(0, 120)
            }
            canvas.drawBitmap(
                softened,
                null,
                android.graphics.Rect(0, 0, source.width, source.height),
                softPaint
            )
            softened.recycle()
        }

        // 2-4. Row-by-row pixel processing (low heap footprint, avoids OOM)
        val width = out.width
        val height = out.height
        val row = IntArray(width)
        val lut = buildToneCurveLut(preset, t)

        val sat = 1f + (preset.saturation - 1f) * t
        val warmth = preset.warmth * t
        val greenMute = preset.greenMute * t
        val blueDepth = preset.blueDepth * t
        val grainAmp = (preset.grainStrength * t * 255f)
        val isMono = sat <= 0.02f

        var seed = (width * 73856093) xor (height * 19349663) xor 0x5F3759DF

        for (y in 0 until height) {
            out.getPixels(row, 0, width, 0, y, width, 1)
            for (x in 0 until width) {
                val px = row[x]
                val a = px ushr 24
                var r = (px ushr 16) and 0xFF
                var g = (px ushr 8) and 0xFF
                var b = px and 0xFF

                if (isMono) {
                    // Red-weighted Leica Monochrom luminance
                    val luma = (0.35f * r + 0.53f * g + 0.12f * b).toInt().coerceIn(0, 255)
                    val curved = lut[luma]
                    r = curved
                    g = curved
                    b = curved
                } else {
                    // Apply S-curve + highlight roll-off per channel
                    var rf = lut[r].toFloat()
                    var gf = lut[g].toFloat()
                    var bf = lut[b].toFloat()

                    // Selective color tuning: tame neon greens into deeper olive/forest
                    if (greenMute > 0.001f && gf > rf && gf > bf) {
                        val greenExcess = gf - maxOf(rf, bf)
                        gf -= greenExcess * greenMute
                        rf += greenExcess * greenMute * 0.18f
                    }

                    // Deepen bright cyan-blues toward Leica slate/cobalt
                    if (blueDepth > 0.001f && bf > rf && bf > 90f) {
                        val blueExcess = bf - rf
                        bf -= blueExcess * blueDepth * 0.25f
                        gf -= blueExcess * blueDepth * 0.18f
                    }

                    // Saturation adjustment around perceptual luma
                    val luma = 0.299f * rf + 0.587f * gf + 0.114f * bf
                    rf = luma + (rf - luma) * sat
                    gf = luma + (gf - luma) * sat
                    bf = luma + (bf - luma) * sat

                    // Warmth balance (subtle golden highlights, neutral-cool shadows)
                    if (warmth != 0f) {
                        val highlightWeight = (luma / 255f).coerceIn(0.2f, 1f)
                        rf *= 1f + warmth * 0.45f * highlightWeight
                        bf *= 1f - warmth * 0.45f * highlightWeight
                    }

                    r = rf.toInt().coerceIn(0, 255)
                    g = gf.toInt().coerceIn(0, 255)
                    b = bf.toInt().coerceIn(0, 255)
                }

                // Subtle organic film grain (stronger in midtones)
                if (grainAmp > 0.2f) {
                    seed = seed xor (seed shl 13)
                    seed = seed xor (seed ushr 17)
                    seed = seed xor (seed shl 5)
                    val noiseNorm = ((seed and 0xFF) / 127.5f) - 1f
                    val lumaNorm = (r + g + b) / 765f
                    val midWeight = 1f - kotlin.math.abs(lumaNorm - 0.5f) * 1.4f
                    val delta = (noiseNorm * grainAmp * midWeight.coerceIn(0.25f, 1f)).toInt()
                    r = (r + delta).coerceIn(0, 255)
                    g = (g + delta).coerceIn(0, 255)
                    b = (b + delta).coerceIn(0, 255)
                }

                row[x] = (a shl 24) or (r shl 16) or (g shl 8) or b
            }
            out.setPixels(row, 0, width, 0, y, width, 1)
        }

        // 5. Radial optical vignette
        val vignetteAlpha = (preset.vignetteStrength * t).coerceIn(0f, 0.7f)
        if (vignetteAlpha > 0.01f) {
            val cx = width / 2f
            val cy = height / 2f
            val radius = maxOf(width, height) * 0.72f
            val vignettePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    cx,
                    cy,
                    radius,
                    intArrayOf(
                        Color.TRANSPARENT,
                        Color.TRANSPARENT,
                        Color.argb((vignetteAlpha * 255).toInt(), 0, 0, 0)
                    ),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), vignettePaint)
        }

        return out
    }

    fun saveBitmapToGallery(
        context: Context,
        bitmap: Bitmap,
        presetId: String
    ): Uri? {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val filename = "LEICA_${presetId.uppercase(Locale.US)}_$timestamp.jpg"

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/LeicaStyleCam")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }

        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null

        resolver.openOutputStream(uri)?.use { stream ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 95, stream)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }

        return uri
    }
}
