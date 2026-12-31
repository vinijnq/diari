package com.vinijnq.diari.ui.glass

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vinijnq.diari.MainActivity
import com.vinijnq.diari.ui.DiariTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Synthetic software screenshots: these do not prove AGSL refraction or physical Android GPU behavior. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w392dp-h850dp-xxhdpi")
class DiariGlassFallbackVisualTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun `light controls remain usable and paint fallback on synthetic paper`() = exercise(false)
    @Test fun `dark controls remain usable and paint fallback on synthetic paper`() = exercise(true)

    private fun exercise(dark: Boolean) {
        var clicks = 0
        rule.runOnUiThread {
            rule.activity.setContent {
                DiariTheme(dark) {
                    val colors = DiariTheme.colors
                    val backdrop = rememberDiariGlassBackdrop()
                    Box(Modifier.fillMaxSize().background(colors.background)) {
                        // Synthetic coordinate pattern, not a real diary or private text. This is
                        // a separate sibling source: the "sem captura" pane never samples it.
                        Canvas(Modifier.fillMaxSize().diariGlassSource(backdrop)) {
                            val spacing = 22.dp.toPx()
                            var x = 0f
                            while (x < size.width) {
                                drawLine(colors.soft.copy(alpha = 0.32f), Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
                                x += spacing
                            }
                            var y = 0f
                            while (y < size.height) {
                                drawLine(colors.text.copy(alpha = 0.24f), Offset.Zero.copy(y = y), Offset(size.width, y), 1.dp.toPx())
                                y += spacing
                            }
                            drawRect(
                                colors.ai.copy(alpha = 0.55f),
                                topLeft = Offset(size.width * 0.42f, size.height * 0.34f),
                                size = Size(size.width * 0.19f, size.height * 0.32f),
                            )
                        }
                        Column(
                            Modifier.align(Alignment.Center),
                            verticalArrangement = Arrangement.spacedBy(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Pane("Com fonte", backdrop) { clicks++ }
                            Pane("Sem captura", null) { clicks++ }
                        }
                    }
                }
            }
        }
        rule.onNodeWithContentDescription("Com fonte").assertIsDisplayed().performClick()
        rule.onNodeWithContentDescription("Sem captura").assertIsDisplayed().performClick()
        rule.waitForIdle()
        rule.runOnUiThread { assertEquals(2, clicks) }

        // The staging workflow supplies a folder and uploads these PNGs together with app layout
        // screenshots. Drawing the decor onto a Bitmap is software; don't call this real refraction.
        val folder = System.getenv("DIARI_SHOTS") ?: return
        val picture = rule.runOnUiThread<Bitmap> {
            val decor = rule.activity.window.decorView
            Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888).also {
                decor.draw(AndroidCanvas(it))
            }
        }
        File(folder, "optics-v2-software-${if (dark) "dark" else "light"}.png").outputStream().use {
            picture.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}

@Composable
private fun Pane(label: String, backdrop: DiariGlassBackdrop?, onClick: () -> Unit) {
    val colors = DiariTheme.colors
    val interaction = remember { MutableInteractionSource() }
    Row(
        Modifier.width(232.dp).height(58.dp)
            .diariGlass(backdrop, interactionSource = interaction)
            .semantics { contentDescription = label }
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
    ) {
        DiariGlassIcon(DiariGlassGlyph.Microphone)
        BasicText(label, style = TextStyle(fontSize = 16.sp, color = colors.glassContent))
    }
}
