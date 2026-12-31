package com.vinijnq.diari.days

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import com.vinijnq.diari.MainActivity
import com.vinijnq.diari.ui.DiariTheme
import java.io.File
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w392dp-h850dp-xxhdpi")
class CalendarBrowserTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val today = LocalDate.of(2026, 12, 31)
    private val earlier = LocalDate.of(2026, 11, 18)
    private val yesterday = today.minusDays(1)
    private val selected = mutableListOf<LocalDate>()

    private fun open(fontScale: Float = 1f) {
        rule.runOnUiThread {
            rule.activity.setContent {
                val current = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(current.density, fontScale)) {
                    DiariTheme {
                        Box(Modifier.fillMaxSize().background(DiariTheme.colors.background)) {
                            CalendarBrowser(listOf(earlier, yesterday, today), today, today) { selected.add(it) }
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
    }

    private fun shot(name: String) {
        val folder = System.getenv("DIARI_SHOTS") ?: return
        rule.waitForIdle()
        val picture = rule.runOnUiThread<Bitmap> {
            val decor = rule.activity.window.decorView
            Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888).also { decor.draw(Canvas(it)) }
        }
        File(folder, "$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun `calendar opens only available dates and navigates months`() {
        open()
        shot("calendario")
        rule.onNodeWithContentDescription("30 de dezembro de 2026, Quarta").performClick()
        assertEquals(listOf(yesterday), selected)
        rule.onNodeWithContentDescription("29 de dezembro de 2026, Terça").assertDoesNotExist()
        rule.onNodeWithContentDescription("Mês anterior").performClick()
        rule.onNodeWithText("Novembro 2026").assertIsDisplayed()
        rule.onNodeWithContentDescription("18 de novembro de 2026, Quarta").performClick()
        assertEquals(listOf(yesterday, earlier), selected)
        rule.onNodeWithContentDescription("Próximo mês").performClick()
        rule.onNodeWithText("Dezembro 2026").assertIsDisplayed()
    }

    @Test
    fun `large type uses a readable list without making unavailable dates clickable`() {
        open(fontScale = 2f)
        shot("calendario-fonte-grande")
        rule.onNodeWithContentDescription("30 de dezembro de 2026, Quarta").assertIsDisplayed()
        rule.onNodeWithContentDescription("30 de dezembro de 2026, Quarta").performClick()
        assertEquals(listOf(yesterday), selected)
        rule.onNodeWithContentDescription("29 de dezembro de 2026, Terça").assertDoesNotExist()
    }
}
