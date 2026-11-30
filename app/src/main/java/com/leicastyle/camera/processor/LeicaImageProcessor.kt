package com.leicastyle.camera.processor

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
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

object LeicaImageProcessor {

    fun buildColorMatrix(preset: LeicaPreset, intensity: Float): ColorMatrix {
        val t = intensity.coerceIn(0f, 1f)
        val contrast = 1f + (preset.contrast - 1f) * t
        val saturation = 1f + (preset.saturation - 1f) * t
        val warmth = preset.warmth * t
        val lift = preset.shadowLift * t

        // 1. Saturation matrix
        val satMatrix = ColorMatrix().apply { setSaturation(saturation) }

        // 2. Contrast + shadow lift matrix
        val translate = (-0.5f * contrast + 0.5f) * 255f + lift
        val contrastMatrix = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, translate,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )

        // 3. Warmth (R/B balance)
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

    fun applyLeicaLook(
        source: Bitmap,
        preset: LeicaPreset,
        intensity: Float
    ): Bitmap {
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(buildColorMatrix(preset, intensity))
        }
        canvas.drawBitmap(source, 0f, 0f, paint)

        val vignetteAlpha = (preset.vignetteStrength * intensity.coerceIn(0f, 1f)).coerceIn(0f, 0.7f)
        if (vignetteAlpha > 0.01f) {
            val cx = source.width / 2f
            val cy = source.height / 2f
            val radius = maxOf(source.width, source.height) * 0.72f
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
            canvas.drawRect(0f, 0f, source.width.toFloat(), source.height.toFloat(), vignettePaint)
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
