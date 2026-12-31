package com.vinijnq.diari.ui.glass

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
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
        val lightInk = Color(0xFF18181A)
        val darkInk = Color(0xFFE6E5E1)
        val lightTint = Color(0xFFF6F5F2).copy(alpha = glassTintAlpha(false))
        val darkTint = Color(0xFF232325).copy(alpha = glassTintAlpha(true))
        // Conservative compositing test, independent of Haze's additional blur and tone curves.
        assertTrue(contrast(lightInk, lightTint.compositeOver(Color.Black)) >= 4.5)
        assertTrue(contrast(darkInk, darkTint.compositeOver(Color.White)) >= 4.5)
    }

    private fun contrast(a: Color, b: Color): Double {
        val light = maxOf(a.luminance(), b.luminance())
        val dark = minOf(a.luminance(), b.luminance())
        return (light + 0.05) / (dark + 0.05)
    }
}
