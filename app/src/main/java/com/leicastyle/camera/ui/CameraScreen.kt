package com.leicastyle.camera.ui

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.RenderEffect
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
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
import androidx.compose.material.icons.rounded.FlashAuto
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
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
import androidx.compose.runtime.mutableLongStateOf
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs

private enum class CaptureMode { PHOTO, VIDEO }
private enum class FlashOption(val label: String, val imageFlashMode: Int) {
    AUTO("AUTO", ImageCapture.FLASH_MODE_AUTO),
    ON("ON", ImageCapture.FLASH_MODE_ON),
    OFF("OFF", ImageCapture.FLASH_MODE_OFF);

    fun next(): FlashOption = when (this) {
        AUTO -> ON
        ON -> OFF
        OFF -> AUTO
    }
}

private suspend fun awaitCameraProvider(context: Context): ProcessCameraProvider =
    suspendCancellableCoroutine { cont ->
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener(
            {
                try {
                    cont.resume(future.get())
                } catch (e: Exception) {
                    cont.resumeWithException(e)
                }
            },
            ContextCompat.getMainExecutor(context)
        )
    }

@Composable
fun CameraScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val prefs = remember { context.getSharedPreferences("leica_prefs", Context.MODE_PRIVATE) }

    // Restore all recent settings
    var selectedPreset by remember {
        val savedId = prefs.getString("preset_id", LeicaPresets.CLASSIC.id)
        mutableStateOf(LeicaPresets.ALL.firstOrNull { it.id == savedId } ?: LeicaPresets.CLASSIC)
    }
    var intensity by remember {
        mutableFloatStateOf(prefs.getFloat("intensity", 0.85f))
    }
    var showGrid by remember {
        mutableStateOf(prefs.getBoolean("show_grid", true))
    }
    var useFrontCamera by remember {
        mutableStateOf(prefs.getBoolean("use_front_camera", false))
    }
    var exposureIndex by remember {
        mutableIntStateOf(prefs.getInt("exposure_index", 0))
    }
    var zoomRatio by remember {
        mutableFloatStateOf(prefs.getFloat("zoom_ratio", 1.0f))
    }
    var captureMode by remember {
        val savedMode = prefs.getString("capture_mode", CaptureMode.PHOTO.name)
        mutableStateOf(runCatching { CaptureMode.valueOf(savedMode ?: "PHOTO") }.getOrDefault(CaptureMode.PHOTO))
    }
    var flashOption by remember {
        val savedFlash = prefs.getString("flash_mode", FlashOption.AUTO.name)
        mutableStateOf(runCatching { FlashOption.valueOf(savedFlash ?: "AUTO") }.getOrDefault(FlashOption.AUTO))
    }

    var showTuning by remember { mutableStateOf(false) }
    var showManualZoom by remember { mutableStateOf(false) }
    var minZoomRatio by remember { mutableFloatStateOf(1.0f) }
    var maxZoomRatio by remember { mutableFloatStateOf(50.0f) }
    var isSaving by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }

    // Video recording state
    var activeRecording by remember { mutableStateOf<Recording?>(null) }
    var isRecording by remember { mutableStateOf(false) }
    var recordingSeconds by remember { mutableLongStateOf(0L) }

    var camera by remember { mutableStateOf<Camera?>(null) }
    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .build()
    }
    val videoCapture = remember {
        runCatching {
            val qualitySelector = QualitySelector.from(
                Quality.FHD,
                FallbackStrategy.lowerQualityOrHigherThan(Quality.FHD)
            )
            val recorder = Recorder.Builder()
                .setQualitySelector(qualitySelector)
                .build()
            VideoCapture.withOutput(recorder)
        }.getOrNull()
    }
    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val captureExecutor = remember { Executors.newSingleThreadExecutor() }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { activeRecording?.stop() }
            captureExecutor.shutdown()
        }
    }

    // Recording timer
    LaunchedEffect(isRecording) {
        if (isRecording) {
            recordingSeconds = 0L
            while (isRecording) {
                delay(1000L)
                recordingSeconds += 1L
            }
        } else {
            recordingSeconds = 0L
        }
    }

    // Save all recent settings automatically
    LaunchedEffect(
        selectedPreset,
        intensity,
        showGrid,
        useFrontCamera,
        exposureIndex,
        zoomRatio,
        captureMode,
        flashOption
    ) {
        prefs.edit()
            .putString("preset_id", selectedPreset.id)
            .putFloat("intensity", intensity)
            .putBoolean("show_grid", showGrid)
            .putBoolean("use_front_camera", useFrontCamera)
            .putInt("exposure_index", exposureIndex)
            .putFloat("zoom_ratio", zoomRatio)
            .putString("capture_mode", captureMode.name)
            .putString("flash_mode", flashOption.name)
            .apply()
    }

    // Apply real-time preview filter on Android 12+ (API 31+)
    LaunchedEffect(selectedPreset, intensity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                val matrix = LeicaImageProcessor.buildColorMatrix(selectedPreset, intensity)
                previewView.setRenderEffect(
                    RenderEffect.createColorFilterEffect(
                        android.graphics.ColorMatrixColorFilter(matrix)
                    )
                )
            }
        }
    }

    // Bind CameraX safely without blocking main thread
    LaunchedEffect(useFrontCamera, captureMode) {
        runCatching { activeRecording?.stop() }
        activeRecording = null
        isRecording = false
        cameraError = null

        try {
            val cameraProvider = awaitCameraProvider(context)
            val preview = Preview.Builder().build().also {
                it.surfaceProvider = previewView.surfaceProvider
            }
            val selector = if (useFrontCamera) {
                CameraSelector.DEFAULT_FRONT_CAMERA
            } else {
                CameraSelector.DEFAULT_BACK_CAMERA
            }

            cameraProvider.unbindAll()
            val boundCamera = if (captureMode == CaptureMode.PHOTO || videoCapture == null) {
                cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview, imageCapture)
            } else {
                cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview, videoCapture)
            }
            camera = boundCamera

            boundCamera.cameraInfo.zoomState.observe(lifecycleOwner) { state ->
                val newMin = state.minZoomRatio
                val newMax = minOf(50.0f, state.maxZoomRatio).coerceAtLeast(newMin)
                if (abs(minZoomRatio - newMin) > 0.001f) {
                    minZoomRatio = newMin
                }
                if (abs(maxZoomRatio - newMax) > 0.001f) {
                    maxZoomRatio = newMax
                }
            }

            val range = boundCamera.cameraInfo.exposureState.exposureCompensationRange
            if (range.lower <= range.upper) {
                val clampedEv = exposureIndex.coerceIn(range.lower, range.upper)
                runCatching { boundCamera.cameraControl.setExposureCompensationIndex(clampedEv) }
            }
        } catch (e: Exception) {
            cameraError = e.localizedMessage ?: "카메라를 초기화할 수 없습니다."
        }
    }

    // Sync Flash / Torch
    LaunchedEffect(flashOption, captureMode, camera) {
        imageCapture.flashMode = flashOption.imageFlashMode
        val torchOn = captureMode == CaptureMode.VIDEO && flashOption == FlashOption.ON
        runCatching { camera?.cameraControl?.enableTorch(torchOn) }
    }

    LaunchedEffect(exposureIndex, camera) {
        val cam = camera ?: return@LaunchedEffect
        val range = cam.cameraInfo.exposureState.exposureCompensationRange
        if (range.lower <= range.upper) {
            runCatching {
                cam.cameraControl.setExposureCompensationIndex(exposureIndex.coerceIn(range.lower, range.upper))
            }
        }
    }

    LaunchedEffect(zoomRatio, camera) {
        val cam = camera ?: return@LaunchedEffect
        val state = cam.cameraInfo.zoomState.value
        val low = state?.minZoomRatio ?: minZoomRatio
        val high = minOf(50.0f, state?.maxZoomRatio ?: maxZoomRatio).coerceAtLeast(low)
        val clamped = zoomRatio.coerceIn(low, high)
        val current = state?.zoomRatio ?: 1.0f
        if (abs(current - clamped) > 0.005f) {
            runCatching { cam.cameraControl.setZoomRatio(clamped) }
        }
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
                if (minZoomRatio < 0.9f) add(minZoomRatio)
                add(1.0f)
                if (maxZoomRatio >= 2.0f) add(2.0f)
                if (maxZoomRatio >= 3.0f) add(3.0f)
                if (maxZoomRatio >= 5.0f) add(5.0f)
                if (maxZoomRatio >= 10.0f) add(10.0f)
                if (maxZoomRatio >= 50.0f) add(50.0f)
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
                .padding(horizontal = 14.dp, vertical = 10.dp),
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
                    text = if (isRecording) {
                        "REC · ${formatTimer(recordingSeconds)}"
                    } else {
                        "LEICA · ${selectedPreset.displayName.uppercase()}"
                    },
                    color = if (isRecording) LeicaRed else Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.sp
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(enabled = !isRecording) { flashOption = flashOption.next() }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = when (flashOption) {
                            FlashOption.AUTO -> Icons.Rounded.FlashAuto
                            FlashOption.ON -> Icons.Rounded.FlashOn
                            FlashOption.OFF -> Icons.Rounded.FlashOff
                        },
                        contentDescription = "플래시",
                        tint = if (flashOption == FlashOption.ON) LeicaRed else Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = flashOption.label,
                        color = if (flashOption == FlashOption.ON) LeicaRed else Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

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

        // Viewfinder
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .pointerInput(minZoomRatio, maxZoomRatio) {
                    detectTransformGestures { _, _, zoomChange, _ ->
                        if (zoomChange != 1f) {
                            val high = maxOf(minZoomRatio, maxZoomRatio)
                            zoomRatio = (zoomRatio * zoomChange).coerceIn(minZoomRatio, high)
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

            if (cameraError != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black.copy(alpha = 0.85f))
                        .padding(16.dp)
                ) {
                    Text(
                        text = "카메라 오류: $cameraError",
                        color = Color.White,
                        fontSize = 13.sp
                    )
                }
            }

            // Zoom Pill Bar + Manual Zoom Slider
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = if (showTuning) 148.dp else 12.dp, start = 12.dp, end = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (showManualZoom) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.Black.copy(alpha = 0.72f))
                            .padding(horizontal = 14.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "수동 줌 ${formatZoomLabel(zoomRatio)}",
                            color = Color.White,
                            fontSize = 12.sp,
                            modifier = Modifier.width(74.dp)
                        )
                        Slider(
                            value = zoomRatio.coerceIn(minZoomRatio, maxOf(minZoomRatio, maxZoomRatio)),
                            onValueChange = { zoomRatio = it },
                            valueRange = minZoomRatio..maxOf(minZoomRatio + 0.1f, maxZoomRatio),
                            colors = SliderDefaults.colors(
                                thumbColor = LeicaRed,
                                activeTrackColor = LeicaRed
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color.Black.copy(alpha = 0.65f))
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    zoomPresets.forEach { presetZoom ->
                        val isSelected = abs(zoomRatio - presetZoom) < 0.15f
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (isSelected) LeicaRed else Color.Transparent)
                                .clickable { zoomRatio = presetZoom }
                                .padding(horizontal = 9.dp, vertical = 5.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = formatZoomLabel(presetZoom),
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (showManualZoom) Color.White.copy(alpha = 0.25f) else Color.Transparent)
                            .clickable { showManualZoom = !showManualZoom }
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "수동",
                            color = if (showManualZoom) LeicaRed else Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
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

        // Photo / Video Mode Switcher
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.Center
        ) {
            listOf(CaptureMode.PHOTO to "사진", CaptureMode.VIDEO to "동영상").forEach { (mode, label) ->
                val selected = captureMode == mode
                Text(
                    text = label,
                    color = if (selected) LeicaRed else Color.Gray,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = !isRecording) { captureMode = mode }
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }
        }

        // One-Click Leica Presets Bar
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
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

        // Bottom Shutter Controls (70% size: 52.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 28.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.width(68.dp)) {
                Text(
                    text = formatZoomLabel(zoomRatio),
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "강도 ${(intensity * 100).toInt()}%",
                    color = Color.Gray,
                    fontSize = 11.sp
                )
            }

            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .border(2.5.dp, Color.White, CircleShape)
                    .padding(4.dp)
                    .clip(if (isRecording) RoundedCornerShape(8.dp) else CircleShape)
                    .background(if (isSaving) Color.Gray else LeicaRed)
                    .clickable(enabled = !isSaving) {
                        if (captureMode == CaptureMode.PHOTO) {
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
                        } else {
                            if (isRecording) {
                                runCatching { activeRecording?.stop() }
                                activeRecording = null
                                isRecording = false
                            } else {
                                val vc = videoCapture
                                if (vc == null) {
                                    Toast.makeText(context, "이 기기에서 동영상 녹화를 초기화할 수 없습니다.", Toast.LENGTH_SHORT).show()
                                } else {
                                    activeRecording = startVideoRecording(
                                        context = context,
                                        videoCapture = vc,
                                    onStarted = { isRecording = true },
                                    onFinalized = { saved ->
                                        isRecording = false
                                        activeRecording = null
                                        val msg = if (saved) {
                                            "동영상이 갤러리에 저장되었습니다."
                                        } else {
                                            "동영상 저장에 실패했습니다."
                                        }
                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    }
                                )
                                }
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                if (captureMode == CaptureMode.VIDEO && isRecording) {
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.White)
                    )
                }
            }

            Box(
                modifier = Modifier.width(68.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                IconButton(
                    onClick = { useFrontCamera = !useFrontCamera },
                    enabled = !isRecording
                ) {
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

private fun formatTimer(seconds: Long): String {
    val mins = seconds / 60
    val secs = seconds % 60
    return String.format(Locale.US, "%02d:%02d", mins, secs)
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
            .padding(horizontal = 14.dp, vertical = 7.dp),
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

private fun startVideoRecording(
    context: Context,
    videoCapture: VideoCapture<Recorder>,
    onStarted: () -> Unit,
    onFinalized: (Boolean) -> Unit
): Recording? {
    return try {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val filename = "LEICA_VIDEO_$timestamp.mp4"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/LeicaStyleCam")
            }
        }
        val outputOptions = MediaStoreOutputOptions.Builder(
            context.contentResolver,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        ).setContentValues(values).build()

        val hasAudio = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        val pending = videoCapture.output.prepareRecording(context, outputOptions).apply {
            if (hasAudio) withAudioEnabled()
        }

        pending.start(ContextCompat.getMainExecutor(context)) { event ->
            when (event) {
                is VideoRecordEvent.Start -> onStarted()
                is VideoRecordEvent.Finalize -> onFinalized(!event.hasError())
            }
        }
    } catch (_: Exception) {
        onFinalized(false)
        null
    }
}
