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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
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

    if (!enabled || backdrop == null || backdrop.renderer == GlassRenderer.Opaque) {
        return background(colors.glassSurface, outline).border(0.7.dp, colors.glassOutline, outline)
    }

    val style = remember(colors, outline, backdrop.renderer) {
        GlassStyle.regular.then {
            shape(outline)
            backgroundColor(colors.background)
            // On paths that cannot sample/blur, never make private text shine through.
            fallbackColor(colors.glassSurface)
            tint(colors.glassSurface.copy(alpha = glassTintAlpha(colors.dark)))
            optics(
                GlassOptics.regular.copy(
                    blurRadius = OpticalSizeValue.Fixed(10.dp),
                    depth = OpticalSizeValue.Fixed(0.82f),
                    refractionStrength = 0.85f,
                    refractionDisplacement = 26.dp,
                    refractionProfile = RefractionProfile.Edge(14.dp),
                    refractionHeightFraction = 0.26f,
                    // No separate secondary edge pass; one refractive sample is enough for a control.
                    refractionDetailIntensity = 0f,
                ),
            )
            specularIntensity(if (colors.dark) 0.64f else 0.56f)
            ambientResponse(if (colors.dark) 0.25f else 0.2f)
            rimHighlight(if (colors.dark) 0.54f else 0.83f, 1.dp, 0.16f)
            edgeOutline(
                if (colors.dark) Color.White.copy(alpha = 0.17f) else Color.Black.copy(alpha = 0.19f),
                0.55.dp,
                topAndBottomStrength = 0.65f,
            )
            // A short swell of the optical material, not the hit target or text.
            if (backdrop.renderer == GlassRenderer.Refractive) {
                pressed {
                    animate(
                        toSpec = spring(dampingRatio = 0.82f, stiffness = 480f),
                        fromSpec = spring(dampingRatio = 0.88f, stiffness = 340f),
                    ) {
                        scale(1.045f)
                        lightingIntensity(0.95f)
                        refractionMultiplier(1.18f)
                    }
                }
            }
        }
    }

    return hazeGlass(
        // The default Haze retention keeps a previous source alive. This is an intimate diary:
        // clear that frame as soon as the owning source disappears.
        input = HazeInput.Sources(state = backdrop.state, retention = HazeSourceRetention.ClearWhenUnavailable),
        style = style,
        performanceMode = if (backdrop.renderer == GlassRenderer.Frosted) HazePerformanceMode.Performance
            else HazePerformanceMode.Balanced,
        interactionSource = interactionSource,
    )
}

/** Keep even strong changes in the captured background from overwhelming the primary ink. */
internal fun glassTintAlpha(dark: Boolean): Float = if (dark) 0.74f else 0.64f
