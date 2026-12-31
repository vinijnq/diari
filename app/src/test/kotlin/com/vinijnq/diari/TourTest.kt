package com.vinijnq.diari

import android.Manifest
import android.graphics.Insets
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import androidx.activity.compose.setContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.vinijnq.diari.diary.DiaryClock
import com.vinijnq.diari.diary.Page
import com.vinijnq.diari.diary.PageFiles
import com.vinijnq.diari.lock.LockChoice
import com.vinijnq.diari.page.WritingView
import com.vinijnq.diari.ui.DiariTheme
import java.io.File
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Walks through a diary with some weeks in it, on a phone with a status bar, gestures and a keyboard, and keeps pictures. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w392dp-h850dp-xxhdpi")
class TourTest {
    @get:Rule(order = 0) val before = object : ExternalResource() {
        override fun before() {
            val files = PageFiles(File(RuntimeEnvironment.getApplication().filesDir, "dias"))
            val today = DiaryClock.dayOf(Instant.now(), ZoneId.systemDefault())
            for (i in 1..40) if (i % 3 != 0) {
                files.write(Page(today.minusDays(i.toLong()), DAYS[i % DAYS.size], editedAt = Instant.now().minusSeconds(80_000L * i)))
            }
        }
    }
    @get:Rule(order = 1) val rule = createAndroidComposeRule<MainActivity>()

    @Test fun `in the light`() = tour(dark = false, "claro")
    @Test fun `in the dark`() = tour(dark = true, "escuro")
    @Test @Config(sdk = [32]) fun `on Android 12, with blur and no shader`() = tour(dark = false, "android12")

    private fun tour(dark: Boolean, name: String) {
        val app = rule.activity.application as DiariApplication
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        rule.runOnUiThread {
            app.diary.write(app.diary.openDate, TODAY, emptyList())
            rule.activity.setContent {
                DiariTheme(dark) {
                    DiariApp(app.diary, app.questions, app.settings, app::deleteDay, { LockChoice(app.lock) { _, _ -> } })
                }
            }
        }
        insets(keyboard = 0)
        insets(keyboard = 310)
        rule.shot("tour-$name-1-escrevendo")
        // The line he is writing on stays whole above the glass, and the glass above the keyboard.
        val density = rule.activity.resources.displayMetrics.density
        val bar = rule.onNodeWithContentDescription("Ver os dias").fetchSemanticsNode().boundsInRoot
        val page = checkNotNull(writing(rule.activity.window.decorView))
        val end = IntArray(2).also(page::getLocationInWindow)[1] + checkNotNull(page.layout).height
        assertTrue("text ends at $end, glass starts at ${bar.top}", end <= bar.top)
        assertTrue(bar.bottom <= (850 - 310) * density)

        insets(keyboard = 0)
        rule.onNodeWithContentDescription("Ditar no celular").performClick()
        rule.onNodeWithText("Baixar modelo").assertIsDisplayed()
        rule.shot("tour-$name-2-ditado")
        back()
        rule.onNodeWithContentDescription("Ver os dias").performClick()
        rule.waitForIdle()
        rule.onRoot().performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(0f, -28f)) }
            up()
        }
        rule.shot("tour-$name-3-dias")
        rule.onNodeWithContentDescription("Ver o calendário").performClick()
        rule.waitForIdle()
        rule.shot("tour-$name-4-calendario")
        rule.onAllNodesWithText(DAYS[1]).onFirst().performTouchInput { longClick() }
        rule.onNodeWithText("Apagar").assertIsDisplayed()
        rule.shot("tour-$name-5-apagar")
        back()
        rule.onNodeWithText("Apagar").assertDoesNotExist()
        rule.onNodeWithContentDescription("Ajustes").performClick()
        rule.onNodeWithText("Bloqueio do diário").assertIsDisplayed()
        rule.shot("tour-$name-6-ajustes")
    }

    private fun back() {
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
    }

    private fun insets(keyboard: Int) {
        rule.waitForIdle()
        rule.runOnUiThread {
            val density = rule.activity.resources.displayMetrics.density
            fun bottom(dp: Int) = Insets.of(0, 0, 0, (dp * density).toInt())
            rule.activity.window.decorView.dispatchApplyWindowInsets(
                WindowInsets.Builder()
                    .setInsets(WindowInsets.Type.statusBars(), Insets.of(0, (40 * density).toInt(), 0, 0))
                    .setInsets(WindowInsets.Type.navigationBars(), bottom(24))
                    .setInsets(WindowInsets.Type.systemGestures(), bottom(24))
                    .setInsets(WindowInsets.Type.ime(), bottom(keyboard))
                    .build(),
            )
        }
        rule.waitForIdle()
    }

    private fun writing(of: View): WritingView? = when (of) {
        is WritingView -> of.takeIf { it.writable }
        is ViewGroup -> (0 until of.childCount).firstNotNullOfOrNull { writing(of.getChildAt(it)) }
        else -> null
    }

    private companion object {
        const val TODAY = "Hoje eu comecei sem saber direito o que escrever, então vou só escrever.\n" +
            "Depois a gente saiu pra andar e viu a lagoa inteira parada, que nem vidro.\n" +
            "Voltei pelo caminho mais longo, sem motivo nenhum. Acho que eu não queria chegar.\n" +
            "Minha vó ligou de noite. A gente riu de uma história que eu já conhecia.\n" +
            "Agora tá tarde e eu ainda tô aqui, com a janela aberta, ouvindo a rua."
        val DAYS = listOf(
            "Acordei cedo e fui andando até a lagoa. Tava frio, mas o sol saiu no meio do caminho e eu fiquei lá um tempão.",
            "Dia arrastado. Nada demais.",
            "Minha vó ligou de noite e a gente riu de uma história que eu já conhecia. Ela sempre muda o final.",
            "Consegui terminar o trabalho. Finalmente!",
            "Choveu o dia inteiro.",
        )
    }
}
