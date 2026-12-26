package com.lockpicking.bench.ui.bench.scene

import com.google.android.filament.ColorGrading
import com.google.android.filament.Engine
import com.google.android.filament.ToneMapper
import com.google.android.filament.View
import com.lockpicking.bench.ui.bench.scene.FrameGovernor.Tier
import java.lang.ref.Reference

/** 4x: the bench is all thin bright edges, and a crawling highlight is what gives a render away. */
private const val MSAA_SAMPLES = 4

// Contact shade in the joints: tight, or it greys the flat faces too.
private const val AO_INTENSITY = 1.5f
private const val AO_RADIUS = 0.12f

private const val BLOOM_STRENGTH = 0.16f

/**
 * Nothing brighter than this feeds the bloom. Polished metal under a hard-edged light throws the
 * odd out-of-range pixel, and unclamped the bloom's mip chain turns that one into a flickering block.
 */
private const val BLOOM_HIGHLIGHT = 12f

private const val EXPOSURE_STOPS = 0.1f
private const val CONTRAST = 1.1f
private const val VIBRANCE = 1.25f

/**
 * The bench's grade: GT7's curve, which lets a highlight go white without washing the anodizing
 * out around it, with a little more contrast and colour. The caller destroys it.
 */
internal fun benchGrading(engine: Engine): ColorGrading {
  val curve = ToneMapper.GT7()
  val builder = ColorGrading.Builder()
    .quality(ColorGrading.QualityLevel.HIGH)
    .toneMapper(curve)
    .exposure(EXPOSURE_STOPS)
    .contrast(CONTRAST)
    .vibrance(VIBRANCE)
  try {
    return builder.build(engine)
  } finally {
    // Filament keeps only their native pointers, and their finalizers free those. The build takes
    // long enough for a collection to land in the middle of it and pull the curve from under it.
    Reference.reachabilityFence(curve)
    Reference.reachabilityFence(builder)
  }
}

/**
 * Sets up the view's post-processing for [tier]. SceneView writes its own defaults from an effect
 * of its own, so this has to run from an effect declared after it.
 */
internal fun View.applyBenchLook(tier: Tier) {
  val full = tier == Tier.Full
  multiSampleAntiAliasingOptions = multiSampleAntiAliasingOptions.apply {
    enabled = full
    sampleCount = if (full) MSAA_SAMPLES else 1
    // Tone maps each sample before averaging them, or an edge against a highlight stays jagged.
    customResolve = full
  }
  ambientOcclusionOptions = ambientOcclusionOptions.apply {
    enabled = true
    intensity = AO_INTENSITY
    radius = AO_RADIUS
    quality = if (full) View.QualityLevel.MEDIUM else View.QualityLevel.LOW
    upsampling = if (full) View.QualityLevel.MEDIUM else View.QualityLevel.LOW
  }
  bloomOptions = bloomOptions.apply {
    enabled = full
    strength = BLOOM_STRENGTH
    highlight = BLOOM_HIGHLIGHT
  }
}
