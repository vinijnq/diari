package com.vinijnq.diari.ui.glass

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.vinijnq.diari.ui.diariColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DiariGlassTest {
    @Test fun `Android 12 and 12L use blur while 13 and newer get real refraction`() {
        assertEquals(GlassRenderer.Opaque, glassRenderer(30, enabled = true))
        assertEquals(GlassRenderer.Frosted, glassRenderer(31, enabled = true))
        assertEquals(GlassRenderer.Frosted, glassRenderer(32, enabled = true))
        assertEquals(GlassRenderer.Refractive, glassRenderer(33, enabled = true))
        assertEquals(GlassRenderer.Refractive, glassRenderer(37, enabled = true))
    }

    @Test fun `reduced effects low RAM and high contrast never request capture`() {
        for (sdk in listOf(31, 32, 33, 37)) {
            assertEquals(GlassRenderer.Opaque, glassRenderer(sdk, enabled = false))
            assertEquals(GlassRenderer.Opaque, glassRenderer(sdk, enabled = true, lowRam = true))
            assertEquals(GlassRenderer.Opaque, glassRenderer(sdk, enabled = true, highContrast = true))
        }
    }

    @Test fun `frosted tint supports readable ink even on contrasting source`() {
        for (dark in listOf(false, true)) {
            val colors = diariColors(dark)
            val tint = colors.glassSurface.copy(alpha = glassTintAlpha(dark, GlassRenderer.Frosted))
            val adverse = if (dark) Color.White else Color.Black
            assertTrue(contrast(colors.glassContent, tint.compositeOver(adverse)) >= 4.5)
            assertTrue(contrast(colors.glassContent, colors.glassSurface) >= 4.5)
        }
    }

    @Test fun `clear lens trades opacity for bounded optical tone at the extreme backdrop values`() {
        for (dark in listOf(false, true)) {
            val colors = diariColors(dark)
            // Independent approximation of Haze's pinned AGSL applyColorGrading: neutral white/
            // black endpoint, color grading, thin tint, then even the worst ambient lift in dark.
            // The sharp-detail envelope peaks near 0.166 before intensity (.58); include a
            // conservatively rounded raw-sample opacity. Actual color-managed pixels and the
            // narrow bright rim still need device validation.
            val endpoint = if (dark) 1f else 0f
            val target = if (dark) 0f else 1f
            val amount = kotlin.math.abs(glassWhitePoint(dark))
            val white = endpoint * (1f - amount) + target * amount
            val graded = ((white - 0.5f) * (1f + glassToneContrast(dark)) + 0.5f).coerceIn(0f, 1f)
            val tint = colors.glassSurface.copy(alpha = glassTintAlpha(dark))
            val mixed = tint.compositeOver(Color(graded, graded, graded))
            val maxAmbient = if (dark) 1f + glassAmbientResponse() else 1f
            val maxRawDetail = 0.18f * glassSharpDetailIntensity()
            val detailed = Color(endpoint, endpoint, endpoint, maxRawDetail).compositeOver(mixed)
            val lit = Color(
                (detailed.red * maxAmbient).coerceAtMost(1f),
                (detailed.green * maxAmbient).coerceAtMost(1f),
                (detailed.blue * maxAmbient).coerceAtMost(1f),
            )
            assertTrue(contrast(colors.glassContent, lit) >= 4.5)
            assertTrue(glassTintAlpha(dark) < 0.30f)
        }
    }

    @Test fun `warm paper ink and amber marks are accessible in both themes`() {
        for (dark in listOf(false, true)) {
            val colors = diariColors(dark)
            assertTrue(contrast(colors.text, colors.background) >= 4.5)
            assertTrue(contrast(colors.soft, colors.background) >= 4.5)
            assertTrue(contrast(colors.ai, colors.background) >= 4.5)
            assertTrue(contrast(colors.ai, colors.aiWash) >= 4.5)
        }
    }

    private fun contrast(a: Color, b: Color): Double {
        val light = maxOf(a.luminance(), b.luminance())
        val dark = minOf(a.luminance(), b.luminance())
        return (light + 0.05) / (dark + 0.05)
    }
}
