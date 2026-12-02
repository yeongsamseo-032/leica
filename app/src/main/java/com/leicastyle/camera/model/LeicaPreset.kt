package com.leicastyle.camera.model

data class LeicaPreset(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val contrast: Float,          // 1.0 = neutral (used for live preview & S-curve scale)
    val saturation: Float,        // 1.0 = neutral, 0.0 = monochrome
    val warmth: Float,            // -0.2 (cool) .. +0.2 (warm)
    val shadowLift: Float,        // -20f .. +20f brightness offset
    val vignetteStrength: Float,  // 0.0 .. 0.5
    val softBlurRadius: Float,    // 0f = crisp, 0.1..1.0 = digital sharpening softening
    val sCurveStrength: Float,    // 0.0 .. 0.6 non-linear midtone contrast
    val highlightRolloff: Float,  // 0.0 .. 0.5 soft highlight compression
    val greenMute: Float,         // 0.0 .. 0.35 tame neon greens into deeper olive/forest
    val blueDepth: Float,         // 0.0 .. 0.30 deepen bright cyan-blue skies
    val grainStrength: Float      // 0.0 .. 0.05 subtle organic film grain
)

object LeicaPresets {
    val CLASSIC = LeicaPreset(
        id = "classic",
        displayName = "Classic",
        subtitle = "묵직한 암부 · 라이카 어센틱",
        contrast = 1.15f,
        saturation = 0.90f,
        warmth = 0.05f,
        shadowLift = -6f,
        vignetteStrength = 0.28f,
        softBlurRadius = 0.22f,
        sCurveStrength = 0.36f,
        highlightRolloff = 0.32f,
        greenMute = 0.22f,
        blueDepth = 0.16f,
        grainStrength = 0.018f
    )

    val VIVID = LeicaPreset(
        id = "vivid",
        displayName = "Vivid",
        subtitle = "선명한 대비 · 라이카 바이브런트",
        contrast = 1.20f,
        saturation = 1.12f,
        warmth = 0.03f,
        shadowLift = -3f,
        vignetteStrength = 0.22f,
        softBlurRadius = 0.14f,
        sCurveStrength = 0.40f,
        highlightRolloff = 0.28f,
        greenMute = 0.12f,
        blueDepth = 0.18f,
        grainStrength = 0.012f
    )

    val MONOCHROME = LeicaPreset(
        id = "mono",
        displayName = "Mono",
        subtitle = "고대비 아날로그 흑백",
        contrast = 1.28f,
        saturation = 0.0f,
        warmth = 0.0f,
        shadowLift = -8f,
        vignetteStrength = 0.35f,
        softBlurRadius = 0.15f,
        sCurveStrength = 0.48f,
        highlightRolloff = 0.34f,
        greenMute = 0.0f,
        blueDepth = 0.0f,
        grainStrength = 0.028f
    )

    val FILM_SOFT = LeicaPreset(
        id = "film_soft",
        displayName = "Film Soft",
        subtitle = "부드러운 질감 · 따뜻한 필름",
        contrast = 1.06f,
        saturation = 0.88f,
        warmth = 0.09f,
        shadowLift = 5f,
        vignetteStrength = 0.18f,
        softBlurRadius = 0.55f,
        sCurveStrength = 0.22f,
        highlightRolloff = 0.42f,
        greenMute = 0.26f,
        blueDepth = 0.12f,
        grainStrength = 0.030f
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
        softBlurRadius = 0f,
        sCurveStrength = 0f,
        highlightRolloff = 0f,
        greenMute = 0f,
        blueDepth = 0f,
        grainStrength = 0f
    )

    val ALL = listOf(CLASSIC, VIVID, MONOCHROME, FILM_SOFT, ORIGINAL)
}
