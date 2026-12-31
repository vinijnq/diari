package com.vinijnq.diari.ui.glass

import android.app.ActivityManager
import android.app.UiModeManager
import android.content.Context
import android.os.Build
import android.view.accessibility.AccessibilityManager
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.vinijnq.diari.ui.DiariColors
import com.vinijnq.diari.ui.DiariTheme
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazePerformanceMode
import dev.chrisbanes.haze.HazeSourceRetention
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.glass.ContinuousRoundedCornerShape
import dev.chrisbanes.haze.glass.GlassOptics
import dev.chrisbanes.haze.glass.GlassStyle
import dev.chrisbanes.haze.glass.OpticalSizeValue
import dev.chrisbanes.haze.glass.RefractionProfile
import dev.chrisbanes.haze.glass.hazeGlass
import dev.chrisbanes.haze.hazeSource

internal enum class GlassRenderer { Opaque, Frosted, Refractive }

/** Android 12 has GPU blur; the AGSL refraction renderer requires Android 13 or newer. */
internal fun glassRenderer(
    sdk: Int,
    enabled: Boolean,
    lowRam: Boolean = false,
    highContrast: Boolean = false,
): GlassRenderer = when {
    !enabled || lowRam || highContrast || sdk < 31 -> GlassRenderer.Opaque
    sdk < 33 -> GlassRenderer.Frosted
    else -> GlassRenderer.Refractive
}

/**
 * An in-memory source scope, never a screenshot or persistent object. Create it inside the
 * unlocked scene that owns the content (not the activity, app, or a persistent ViewModel).
 */
@Stable
class DiariGlassBackdrop internal constructor(
    internal val state: HazeState,
    internal val renderer: GlassRenderer,
)

/**
 * Create this for one unlocked screen/transition scene only. Change the composition key when
 * switching a private source. Losing the scene releases its graphics nodes. Disabling effects
 * creates a new, inert source scope instead of retaining an old layer.
 */
@Composable
fun rememberDiariGlassBackdrop(enabled: Boolean = true): DiariGlassBackdrop {
    val context = LocalContext.current
    val lowRam = remember(context) {
        context.getSystemService(ActivityManager::class.java)?.isLowRamDevice == true
    }
    val contrast = if (Build.VERSION.SDK_INT >= 34) rememberContrast(context) else false
    val textContrast = if (Build.VERSION.SDK_INT >= 36) rememberTextContrast(context) else false
    // Do not cache View.isHardwareAccelerated here: a view may not yet be attached.
    // Haze checks the actual Canvas and shader support at draw time, with a software fallback.
    val renderer = glassRenderer(Build.VERSION.SDK_INT, enabled, lowRam, contrast || textContrast)
    return remember(renderer) { DiariGlassBackdrop(HazeState(), renderer) }
}

@RequiresApi(34)
@Composable
private fun rememberContrast(context: Context): Boolean {
    val manager = remember(context) { context.getSystemService(UiModeManager::class.java) }
    // Medium/high system contrast is a request for a more legible, solid surface.
    var high by remember(manager) { mutableStateOf((manager?.contrast ?: 0f) >= 0.5f) }
    DisposableEffect(context, manager) {
        val listener = UiModeManager.ContrastChangeListener { high = it >= 0.5f }
        manager?.addContrastChangeListener(context.mainExecutor, listener)
        high = (manager?.contrast ?: 0f) >= 0.5f
        onDispose { manager?.removeContrastChangeListener(listener) }
    }
    return high
}

@RequiresApi(36)
@Composable
private fun rememberTextContrast(context: Context): Boolean {
    val manager = remember(context) { context.getSystemService(AccessibilityManager::class.java) }
    var high by remember(manager) { mutableStateOf(manager?.isHighContrastTextEnabled == true) }
    DisposableEffect(context, manager) {
        val listener = AccessibilityManager.HighContrastTextStateChangeListener { high = it }
        manager?.addHighContrastTextStateChangeListener(context.mainExecutor, listener)
        high = manager?.isHighContrastTextEnabled == true
        onDispose { manager?.removeHighContrastTextStateChangeListener(listener) }
    }
    return high
}

/**
 * Mark the content that scrolls beneath glass. The glass-bearing controls must be siblings of
 * this source, never its descendants: capturing ourselves is both slow and incorrect.
 */
@Stable
fun Modifier.diariGlassSource(backdrop: DiariGlassBackdrop): Modifier =
    if (backdrop.renderer == GlassRenderer.Opaque) this else hazeSource(backdrop.state)

/**
 * Actual source-backed Liquid Glass, not alpha plus blur: Haze samples a GPU-recorded backdrop
 * and bends its coordinates at the continuous rounded edge. Labels remain separate and sharp.
 *
 * Use null when the content must not be sampled (lock, secrets, a separate dialog, or an
 * unavailable source), and enabled=false for reduced effects. That paints a solid surface.
 * Share the same InteractionSource as clickable when a control should elastically react to touch.
 */
@Composable
fun Modifier.diariGlass(
    backdrop: DiariGlassBackdrop?,
    shape: RoundedCornerShape = CircleShape,
    enabled: Boolean = true,
    interactionSource: InteractionSource? = null,
): Modifier {
    val colors = DiariTheme.colors
    val outline = remember(shape) {
        ContinuousRoundedCornerShape(
            topStart = shape.topStart,
            topEnd = shape.topEnd,
            bottomEnd = shape.bottomEnd,
            bottomStart = shape.bottomStart,
        )
    }

    // Elevation is a restrained contact shadow, not a background fill; on the full path the
    // source is still sampled by Haze, with no opaque layer sitting on top of the lens.
    val raised = shadow(
        elevation = 5.dp,
        shape = outline,
        clip = false,
        ambientColor = Color.Black.copy(alpha = if (colors.dark) 0.28f else 0.14f),
        spotColor = Color.Black.copy(alpha = if (colors.dark) 0.36f else 0.23f),
    )
    if (!enabled || backdrop == null || backdrop.renderer == GlassRenderer.Opaque) {
        // A private, disabled or incapable scene is really opaque, but still has the same tactile
        // continuous silhouette as the optical controls. No background image is used or retained.
        val brushes = remember(colors) { solidGlassBrushes(colors) }
        return raised.background(brushes.body, outline)
            .border(0.9.dp, brushes.edge, outline)
    }

    val renderer = backdrop.renderer
    val refractive = renderer == GlassRenderer.Refractive
    val style = remember(colors, outline, renderer) {
        GlassStyle.regular.then {
            shape(outline)
            backgroundColor(colors.background)
            // A genuine unsupported/software render must not reveal raw text behind the controls.
            // Haze does not apply this opaque scrim when it can process live captured blur.
            fallbackColor(colors.glassSurface)
            tint(colors.glassSurface.copy(alpha = glassTintAlpha(colors.dark, renderer)))
            if (refractive) {
                // Thin, clear lens: stronger coordinate displacement and a second, sharp
                // refraction-detail pass at the meniscus instead of burying it in a heavy blur.
                optics(
                    GlassOptics.clear.copy(
                        depth = OpticalSizeValue.Fixed(0.56f),
                        blurRadius = OpticalSizeValue.Fixed(2.8.dp),
                        refractionStrength = 0.94f,
                        refractionDisplacement = 50.dp,
                        refractionProfile = RefractionProfile.Edge(20.dp),
                        refractionHeightFraction = 0.30f,
                        refractionFoldStrength = 0.22f,
                        refractionDetailIntensity = glassSharpDetailIntensity(),
                    ),
                )
                // Apply a bounded tone response before a very thin ink-colored tint. Haze's
                // graded shader keeps foreground ink legible with much more visible source detail.
                whitePoint(glassWhitePoint(colors.dark))
                contrast(glassToneContrast(colors.dark))
                chromaMultiplier(1f)
                chromaticAberrationStrength(0.06f)
                ambientResponse(glassAmbientResponse())
            } else {
                // Android 12 has real hardware blur but no RuntimeShader. This path is
                // intentionally frosted rather than trying to simulate distortion on the CPU.
                optics(
                    GlassOptics.regular.copy(
                        blurRadius = OpticalSizeValue.Fixed(12.dp),
                        depth = OpticalSizeValue.Fixed(0.92f),
                        refractionDetailIntensity = 0f,
                    ),
                )
            }
            lightPosition(Alignment.TopStart)
            specularIntensity(if (colors.dark) 0.91f else 0.84f)
            specularExponent(16f)
            fresnelExponent(2f)
            edgeSoftness(0.65.dp)
            edgeShadow(Color.Black.copy(alpha = if (colors.dark) 0.33f else 0.22f))
            // A crisp directional reflection, darker outer edge and soft falloff make the
            // curved surface visible even over completely blank, uniform paper.
            rimHighlight(if (colors.dark) 0.82f else 0.98f, 1.35.dp, 0.24f)
            edgeOutline(
                if (colors.dark) Color(0xFFEAD5B4).copy(alpha = 0.20f)
                else Color(0xFF674F37).copy(alpha = 0.25f),
                0.65.dp,
                topAndBottomStrength = 0.52f,
            )
            if (refractive) {
                pressed {
                    animate(
                        toSpec = spring(dampingRatio = 0.79f, stiffness = 440f),
                        fromSpec = spring(dampingRatio = 0.86f, stiffness = 290f),
                    ) {
                        scale(1.045f)
                        lightingIntensity(0.98f)
                        refractionMultiplier(1.16f)
                    }
                }
            }
        }
    }

    return raised.hazeGlass(
        // The default Haze retention keeps a previous source alive. This is an intimate diary:
        // clear that frame as soon as the owning source disappears.
        input = HazeInput.Sources(state = backdrop.state, retention = HazeSourceRetention.ClearWhenUnavailable),
        style = style,
        // One compact floating dock can afford sharper sampling; Haze still enforces the
        // retained-layer budget and falls back on unsupported, software or overloaded canvases.
        performanceMode = if (refractive) HazePerformanceMode.Fixed(0.75f) else HazePerformanceMode.Performance,
        interactionSource = interactionSource,
    )
}

private data class SolidGlassBrushes(val body: Brush, val edge: Brush)

private fun solidGlassBrushes(colors: DiariColors): SolidGlassBrushes {
    val base = colors.glassSurface
    val upper = lerp(base, Color.White, if (colors.dark) 0.11f else 0.44f)
    val lower = lerp(base, Color.Black, if (colors.dark) 0.12f else 0.046f)
    return SolidGlassBrushes(
        body = Brush.verticalGradient(0f to upper, 0.26f to base, 0.76f to base, 1f to lower),
        edge = Brush.linearGradient(
            0f to Color.White.copy(alpha = if (colors.dark) 0.30f else 0.87f),
            0.48f to colors.glassOutline,
            1f to colors.glassOutline.copy(alpha = if (colors.dark) 0.85f else 0.95f),
        ),
    )
}

/** The full shader uses tone grading first; fallback blur needs a stronger tint by itself. */
internal fun glassTintAlpha(dark: Boolean, renderer: GlassRenderer = GlassRenderer.Refractive): Float =
    when (renderer) {
        GlassRenderer.Refractive -> if (dark) 0.24f else 0.22f
        GlassRenderer.Frosted, GlassRenderer.Opaque -> if (dark) 0.72f else 0.62f
    }

internal fun glassWhitePoint(dark: Boolean): Float = if (dark) -0.75f else 0.54f
internal fun glassToneContrast(dark: Boolean): Float = if (dark) -0.04f else -0.08f
internal fun glassAmbientResponse(): Float = 0.24f

internal fun glassSharpDetailIntensity(): Float = 0.58f
