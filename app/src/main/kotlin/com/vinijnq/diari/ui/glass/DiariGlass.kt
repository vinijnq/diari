package com.vinijnq.diari.ui.glass

import android.app.ActivityManager
import android.app.UiModeManager
import android.content.Context
import android.os.Build
import android.view.accessibility.AccessibilityManager
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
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
import dev.chrisbanes.haze.glass.GlassTransformPivot
import dev.chrisbanes.haze.glass.GlassTransformTarget
import dev.chrisbanes.haze.glass.OpticalSizeValue
import dev.chrisbanes.haze.glass.RefractionProfile
import dev.chrisbanes.haze.glass.hazeGlass
import dev.chrisbanes.haze.hazeSource

internal enum class GlassRenderer { Opaque, Frosted, Refractive }

/** Android 12 has GPU blur; the shader that bends light needs Android 13 or newer. */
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

/** What the glass of one scene looks through to. Lives in memory, and only while that scene is on the screen. */
@Stable
class DiariGlassBackdrop internal constructor(
    internal val state: HazeState,
    internal val renderer: GlassRenderer,
)

/** One for each unlocked scene. When the scene goes, what it had captured goes with it. */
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

/** Marks what passes behind the glass. The glass itself has to be a sibling drawn after this, never a child of it. */
@Stable
fun Modifier.diariGlassSource(backdrop: DiariGlassBackdrop): Modifier =
    if (backdrop.renderer == GlassRenderer.Opaque) this else hazeSource(backdrop.state)

/**
 * The two thicknesses there are. A control is thin and lets the page glow through it. A panel holds words of its own,
 * so what is behind it is only light.
 */
internal enum class Pane(val tint: Float, val frostedTint: Float, val blur: Dp, val bend: Dp, val edge: Dp, val lift: Dp) {
    Control(tint = 0.56f, frostedTint = 0.74f, blur = 9.dp, bend = 36.dp, edge = 16.dp, lift = 12.dp),
    Panel(tint = 0.74f, frostedTint = 0.88f, blur = 22.dp, bend = 48.dp, edge = 24.dp, lift = 24.dp),
}

/**
 * A pane of glass over [backdrop]. The page behind is blurred until it is light and not letters, and only the rim
 * bends it, so what stands on the glass is always easy to read.
 *
 * With a null [backdrop], or where the phone cannot or should not sample, it is the same pane in a solid color.
 */
@Composable
internal fun Modifier.diariGlass(
    backdrop: DiariGlassBackdrop?,
    shape: RoundedCornerShape = CircleShape,
    pane: Pane = Pane.Control,
    interactionSource: InteractionSource? = null,
): Modifier {
    val colors = DiariTheme.colors
    val outline = remember(shape) {
        ContinuousRoundedCornerShape(shape.topStart, shape.topEnd, shape.bottomEnd, shape.bottomStart)
    }
    val lifted = shadow(
        elevation = pane.lift,
        shape = outline,
        clip = false,
        ambientColor = Color.Black.copy(alpha = if (colors.dark) 0.5f else 0.22f),
        spotColor = Color.Black.copy(alpha = if (colors.dark) 0.6f else 0.26f),
    )
    if (backdrop == null || backdrop.renderer == GlassRenderer.Opaque) {
        val touches = interactionSource ?: remember { MutableInteractionSource() }
        val pressed by touches.collectIsPressedAsState()
        val scale by animateFloatAsState(if (pressed) PRESSED else 1f, spring(0.7f, 500f), label = "press")
        return graphicsLayer { scaleX = scale; scaleY = scale }
            .then(lifted)
            .background(colors.glass, outline)
            .border(0.7.dp, rim(colors), outline)
    }

    val refractive = backdrop.renderer == GlassRenderer.Refractive
    val style = remember(colors, outline, pane, refractive) { material(colors, outline, pane, refractive) }
    return lifted.hazeGlass(
        // A page of a diary is never kept once it is gone.
        input = HazeInput.Sources(state = backdrop.state, retention = HazeSourceRetention.ClearWhenUnavailable),
        style = style,
        performanceMode = if (refractive) HazePerformanceMode.Balanced else HazePerformanceMode.Performance,
        interactionSource = interactionSource,
        interactionTransformTarget = GlassTransformTarget.MaterialAndContent,
        interactionTransformPivot = GlassTransformPivot.Center,
    )
}

private const val PRESSED = 1.06f

private fun material(
    colors: DiariColors,
    outline: ContinuousRoundedCornerShape,
    pane: Pane,
    refractive: Boolean,
): GlassStyle = GlassStyle.regular.then {
    shape(outline)
    backgroundColor(colors.background)
    fallbackColor(colors.glass)
    tint(colors.glass.copy(alpha = if (refractive) pane.tint else pane.frostedTint))
    optics(
        GlassOptics.regular.copy(
            // Full depth: a sharp copy of the letters under the icons is what makes glass unreadable.
            depth = OpticalSizeValue.Fixed(1f),
            blurRadius = OpticalSizeValue.Fixed(pane.blur),
            refractionDisplacement = pane.bend,
            refractionProfile = RefractionProfile.Edge(pane.edge),
            refractionDetailIntensity = 0f,
        ),
    )
    // The page keeps its own tones. Only the tint makes the pane lighter than the paper.
    whitePoint(0f)
    contrast(0f)
    chromaMultiplier(1.2f)
    chromaticAberrationStrength(0.04f)
    ambientResponse(0.08f)
    specularIntensity(if (colors.dark) 0.35f else 0.5f)
    edgeShadow(Color.Black.copy(alpha = if (colors.dark) 0.2f else 0.05f))
    edgeOutline(Color.Black.copy(alpha = if (colors.dark) 0.5f else 0.16f), 0.7.dp, topAndBottomStrength = 0.5f)
    rimHighlight(if (colors.dark) 0.4f else 0.7f, 1.dp, 0.3f)
    pressed {
        animate(toSpec = spring(0.7f, 500f), fromSpec = spring(0.6f, 320f)) {
            scale(PRESSED)
            lightingIntensity(0.8f)
            refractionMultiplier(1.2f)
        }
    }
}

private fun rim(colors: DiariColors): Brush = Brush.verticalGradient(
    if (colors.dark) listOf(Color.White.copy(alpha = 0.26f), Color.White.copy(alpha = 0.08f))
    else listOf(Color.Black.copy(alpha = 0.07f), Color.Black.copy(alpha = 0.14f)),
)
