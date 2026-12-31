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

    @Test fun `paper tint supports readable control ink on contrasting backdrops`() {
        for (dark in listOf(false, true)) {
            val colors = diariColors(dark)
            val tint = colors.glassSurface.copy(alpha = glassTintAlpha(dark))
            val adverse = if (dark) Color.White else Color.Black
            // Conservative tint-only comparison, independent of Haze's blur and tone curves.
            assertTrue(contrast(colors.glassContent, tint.compositeOver(adverse)) >= 4.5)
            assertTrue(contrast(colors.glassContent, colors.glassSurface) >= 4.5)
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
