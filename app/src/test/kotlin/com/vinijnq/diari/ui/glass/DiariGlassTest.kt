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

    @Test fun `ink is readable on the pane whatever passes behind it`() {
        for (dark in listOf(false, true)) for (pane in Pane.entries) {
            val colors = diariColors(dark)
            // Blurred letters are never darker than about a third of ink over paper: lines are mostly paper.
            val behind = colors.text.copy(alpha = 0.34f).compositeOver(colors.background)
            for (tint in listOf(pane.tint, pane.frostedTint)) {
                val seen = colors.glass.copy(alpha = tint).compositeOver(behind)
                assertTrue("$pane dark=$dark", contrast(colors.text, seen) >= 7)
            }
            assertTrue(contrast(colors.text, colors.glass) >= 7)
        }
    }

    @Test fun `paper, ink and the green of the AI are readable in both themes`() {
        for (dark in listOf(false, true)) {
            val colors = diariColors(dark)
            for (paper in listOf(colors.background, colors.surface)) {
                assertTrue(contrast(colors.text, paper) >= 7)
                assertTrue(contrast(colors.soft, paper) >= 4.5)
                assertTrue(contrast(colors.danger, paper) >= 4.5)
            }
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
