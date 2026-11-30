package com.leicastyle.camera.ui

import android.content.Context
import android.graphics.RenderEffect
import android.os.Build
import android.widget.Toast
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.leicastyle.camera.model.LeicaPreset
import com.leicastyle.camera.model.LeicaPresets
import com.leicastyle.camera.processor.LeicaImageProcessor
import com.leicastyle.camera.ui.theme.LeicaCard
import com.leicastyle.camera.ui.theme.LeicaRed
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.abs

@Composable
fun CameraScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val prefs = remember { context.getSharedPreferences("leica_prefs", Context.MODE_PRIVATE) }

    var selectedPreset by remember {
        val savedId = prefs.getString("preset_id", LeicaPresets.CLASSIC.id)
        mutableStateOf(LeicaPresets.ALL.firstOrNull { it.id == savedId } ?: LeicaPresets.CLASSIC)
    }
    var intensity by remember {
        mutableFloatStateOf(prefs.getFloat("intensity", 0.85f))
    }
    var showGrid by remember { mutableStateOf(true) }
    var showTuning by remember { mutableStateOf(false) }
    var useFrontCamera by remember { mutableStateOf(false) }
    var exposureIndex by remember { mutableIntStateOf(0) }
    var zoomRatio by remember { mutableFloatStateOf(1.0f) }
    var minZoomRatio by remember { mutableFloatStateOf(1.0f) }
    var maxZoomRatio by remember { mutableFloatStateOf(10.0f) }
    var isSaving by remember { mutableStateOf(false) }

    var camera by remember { mutableStateOf<Camera?>(null) }
    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .build()
    }
    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val captureExecutor = remember { Executors.newSingleThreadExecutor() }

    DisposableEffect(Unit) {
        onDispose { captureExecutor.shutdown() }
    }

    // Apply real-time preview filter on Android 12+ (API 31+)
    LaunchedEffect(selectedPreset, intensity) {
        prefs.edit()
            .putString("preset_id", selectedPreset.id)
            .putFloat("intensity", intensity)
            .apply()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val matrix = LeicaImageProcessor.buildColorMatrix(selectedPreset, intensity)
            previewView.setRenderEffect(
                RenderEffect.createColorFilterEffect(
                    android.graphics.ColorMatrixColorFilter(matrix)
                )
            )
        }
    }

    // Bind CameraX and observe supported zoom range (ultra-wide to telephoto)
    LaunchedEffect(useFrontCamera) {
        val cameraProvider = ProcessCameraProvider.getInstance(context).get()
        val preview = Preview.Builder().build().also {
            it.surfaceProvider = previewView.surfaceProvider
        }
        val selector = if (useFrontCamera) {
            CameraSelector.DEFAULT_FRONT_CAMERA
        } else {
            CameraSelector.DEFAULT_BACK_CAMERA
        }
        cameraProvider.unbindAll()
        val boundCamera = cameraProvider.bindToLifecycle(
            lifecycleOwner,
            selector,
            preview,
            imageCapture
        )
        camera = boundCamera
        exposureIndex = 0
        zoomRatio = 1.0f

        boundCamera.cameraInfo.zoomState.observe(lifecycleOwner) { state ->
            minZoomRatio = state.minZoomRatio
            maxZoomRatio = state.maxZoomRatio
        }
    }

    LaunchedEffect(exposureIndex, camera) {
        camera?.cameraControl?.setExposureCompensationIndex(exposureIndex)
    }

    LaunchedEffect(zoomRatio, camera) {
        val clamped = zoomRatio.coerceIn(minZoomRatio, maxZoomRatio)
        camera?.cameraControl?.setZoomRatio(clamped)
    }

    val zoomPresets = remember(minZoomRatio, maxZoomRatio, useFrontCamera) {
        if (useFrontCamera) {
            buildList {
                if (minZoomRatio < 0.9f) add(minZoomRatio)
                add(1.0f)
                if (maxZoomRatio >= 2.0f) add(2.0f)
            }
        } else {
            buildList {
                if (minZoomRatio < 0.9f) add(minZoomRatio) // 초광각 (0.5x~0.6x)
                add(1.0f)                                   // 광각 (1x)
                if (maxZoomRatio >= 2.0f) add(2.0f)
                if (maxZoomRatio >= 3.0f) add(3.0f)
                if (maxZoomRatio >= 5.0f) add(5.0f)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(LeicaRed)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "LEICA LOOK · ${selectedPreset.displayName.uppercase()}",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.sp
                )
            }
            Row {
                IconButton(onClick = { showGrid = !showGrid }) {
                    Icon(
                        imageVector = Icons.Rounded.GridOn,
                        contentDescription = "그리드",
                        tint = if (showGrid) LeicaRed else Color.White.copy(alpha = 0.7f)
                    )
                }
                IconButton(onClick = { showTuning = !showTuning }) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = "세부 조절",
                        tint = if (showTuning) LeicaRed else Color.White.copy(alpha = 0.7f)
                    )
                }
            }
        }

        // Viewfinder with pinch-to-zoom & lens zoom selector
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .pointerInput(minZoomRatio, maxZoomRatio) {
                    detectTransformGestures { _, _, zoomChange, _ ->
                        if (zoomChange != 1f) {
                            zoomRatio = (zoomRatio * zoomChange).coerceIn(minZoomRatio, maxZoomRatio)
                        }
                    }
                }
        ) {
            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize()
            )

            if (showGrid) {
                RuleOfThirdsGrid(modifier = Modifier.fillMaxSize())
            }

            // Zoom Pill Bar (초광각 / 광각 / 망원 배율 선택)
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = if (showTuning) 148.dp else 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color.Black.copy(alpha = 0.65f))
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    zoomPresets.forEach { presetZoom ->
                        val isSelected = abs(zoomRatio - presetZoom) < 0.15f
                        val label = formatZoomLabel(presetZoom)
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (isSelected) LeicaRed else Color.Transparent)
                                .clickable { zoomRatio = presetZoom }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }

            if (showTuning) {
                TuningOverlay(
                    intensity = intensity,
                    onIntensityChange = { intensity = it },
                    exposureIndex = exposureIndex,
                    exposureRange = camera?.cameraInfo?.exposureState?.exposureCompensationRange,
                    onExposureChange = { exposureIndex = it },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(12.dp)
                )
            }
        }

        // One-Click Leica Presets Bar
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(LeicaPresets.ALL) { preset ->
                PresetChip(
                    preset = preset,
                    selected = preset.id == selectedPreset.id,
                    onClick = { selectedPreset = preset }
                )
            }
        }

        // Bottom Shutter Controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 28.dp, vertical = 18.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.width(64.dp)) {
                Text(
                    text = formatZoomLabel(zoomRatio),
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "강도 ${(intensity * 100).toInt()}%",
                    color = Color.Gray,
                    fontSize = 11.sp
                )
            }

            // Leica Red-dot style shutter button
            Box(
                modifier = Modifier
                    .size(74.dp)
                    .clip(CircleShape)
                    .border(3.dp, Color.White, CircleShape)
                    .padding(6.dp)
                    .clip(CircleShape)
                    .background(if (isSaving) Color.Gray else LeicaRed)
                    .clickable(enabled = !isSaving) {
                        isSaving = true
                        captureWithLeicaPreset(
                            context = context,
                            imageCapture = imageCapture,
                            preset = selectedPreset,
                            intensity = intensity,
                            executor = captureExecutor,
                            onComplete = { saved ->
                                isSaving = false
                                val msg = if (saved) {
                                    "${selectedPreset.displayName} 스타일로 갤러리에 저장되었습니다."
                                } else {
                                    "사진 저장에 실패했습니다."
                                }
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            }
                        )
                    }
            )

            Box(
                modifier = Modifier.width(64.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                IconButton(onClick = { useFrontCamera = !useFrontCamera }) {
                    Icon(
                        imageVector = Icons.Rounded.Cameraswitch,
                        contentDescription = "카메라 전환",
                        tint = Color.White
                    )
                }
            }
        }
    }
}

private fun formatZoomLabel(zoom: Float): String {
    return if (zoom >= 1.0f && abs(zoom - zoom.toInt()) < 0.05f) {
        "${zoom.toInt()}x"
    } else {
        String.format(Locale.US, "%.1fx", zoom)
    }
}

@Composable
private fun PresetChip(
    preset: LeicaPreset,
    selected: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) LeicaRed else LeicaCard)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = preset.displayName,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = preset.subtitle,
            color = Color.White.copy(alpha = 0.78f),
            fontSize = 10.sp
        )
    }
}

@Composable
private fun TuningOverlay(
    intensity: Float,
    onIntensityChange: (Float) -> Unit,
    exposureIndex: Int,
    exposureRange: android.util.Range<Int>?,
    onExposureChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color.Black.copy(alpha = 0.72f))
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Text(
            text = "필터 강도 ${(intensity * 100).toInt()}%",
            color = Color.White,
            fontSize = 12.sp
        )
        Slider(
            value = intensity,
            onValueChange = onIntensityChange,
            valueRange = 0f..1f,
            colors = SliderDefaults.colors(thumbColor = LeicaRed, activeTrackColor = LeicaRed)
        )
        if (exposureRange != null && exposureRange.upper > exposureRange.lower) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "노출 보정 (EV) $exposureIndex",
                color = Color.White,
                fontSize = 12.sp
            )
            Slider(
                value = exposureIndex.toFloat(),
                onValueChange = { onExposureChange(it.toInt()) },
                valueRange = exposureRange.lower.toFloat()..exposureRange.upper.toFloat(),
                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White)
            )
        }
    }
}

@Composable
private fun RuleOfThirdsGrid(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val lineColor = Color.White.copy(alpha = 0.28f)
        val stroke = 1.dp.toPx()
        drawLine(lineColor, Offset(size.width / 3f, 0f), Offset(size.width / 3f, size.height), stroke)
        drawLine(lineColor, Offset(size.width * 2f / 3f, 0f), Offset(size.width * 2f / 3f, size.height), stroke)
        drawLine(lineColor, Offset(0f, size.height / 3f), Offset(size.width, size.height / 3f), stroke)
        drawLine(lineColor, Offset(0f, size.height * 2f / 3f), Offset(size.width, size.height * 2f / 3f), stroke)
    }
}

private fun captureWithLeicaPreset(
    context: Context,
    imageCapture: ImageCapture,
    preset: LeicaPreset,
    intensity: Float,
    executor: java.util.concurrent.ExecutorService,
    onComplete: (Boolean) -> Unit
) {
    val mainExecutor = ContextCompat.getMainExecutor(context)
    imageCapture.takePicture(
        executor,
        object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                try {
                    val raw = LeicaImageProcessor.imageProxyToBitmap(image)
                    val styled = LeicaImageProcessor.applyLeicaLook(raw, preset, intensity)
                    val uri = LeicaImageProcessor.saveBitmapToGallery(context, styled, preset.id)
                    if (raw !== styled) raw.recycle()
                    styled.recycle()
                    mainExecutor.execute { onComplete(uri != null) }
                } catch (_: Exception) {
                    mainExecutor.execute { onComplete(false) }
                } finally {
                    image.close()
                }
            }

            override fun onError(exception: ImageCaptureException) {
                mainExecutor.execute { onComplete(false) }
            }
        }
    )
}
