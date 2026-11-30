package com.leicastyle.camera.model

data class LeicaPreset(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val contrast: Float,      // 1.0 = neutral
    val saturation: Float,    // 1.0 = neutral, 0.0 = monochrome
    val warmth: Float,        // -0.2 (cool) .. +0.2 (warm)
    val shadowLift: Float,    // -20f .. +20f brightness offset
    val vignetteStrength: Float, // 0.0 .. 0.5
    val softBlurRadius: Float // 0f = crisp, >0f = mild film softening
)

object LeicaPresets {
    val CLASSIC = LeicaPreset(
        id = "classic",
        displayName = "Classic",
        subtitle = "묵직한 암부 · 절제된 색감",
        contrast = 1.18f,
        saturation = 0.92f,
        warmth = 0.06f,
        shadowLift = -8f,
        vignetteStrength = 0.28f,
        softBlurRadius = 0f
    )

    val VIVID = LeicaPreset(
        id = "vivid",
        displayName = "Vivid",
        subtitle = "선명한 대비 · 깊은 발색",
        contrast = 1.24f,
        saturation = 1.16f,
        warmth = 0.03f,
        shadowLift = -4f,
        vignetteStrength = 0.22f,
        softBlurRadius = 0f
    )

    val MONOCHROME = LeicaPreset(
        id = "mono",
        displayName = "Mono",
        subtitle = "고대비 아날로그 흑백",
        contrast = 1.32f,
        saturation = 0.0f,
        warmth = 0.0f,
        shadowLift = -10f,
        vignetteStrength = 0.35f,
        softBlurRadius = 0f
    )

    val FILM_SOFT = LeicaPreset(
        id = "film_soft",
        displayName = "Film Soft",
        subtitle = "부드러운 질감 · 따뜻한 톤",
        contrast = 1.06f,
        saturation = 0.88f,
        warmth = 0.10f,
        shadowLift = 4f,
        vignetteStrength = 0.18f,
        softBlurRadius = 0.6f
    )

    val ORIGINAL = LeicaPreset(
        id = "original",
        displayName = "Original",
        subtitle = "필터 없음",
        contrast = 1.0f,
        saturation = 1.0f,
        warmth = 0.0f,
        shadowLift = 0f,
        vignetteStrength = 0.0f,
        softBlurRadius = 0f
    )

    val ALL = listOf(CLASSIC, VIVID, MONOCHROME, FILM_SOFT, ORIGINAL)
}
