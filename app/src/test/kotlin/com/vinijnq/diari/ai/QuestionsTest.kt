package com.vinijnq.diari.ai

import com.vinijnq.diari.diary.Diary
import com.vinijnq.diari.diary.DiaryTest
import com.vinijnq.diari.diary.Page
import com.vinijnq.diari.diary.PageFiles
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class QuestionsTest {
    @get:Rule val temp = TemporaryFolder()

    private val zone = ZoneId.of("America/Sao_Paulo")
    private val clock = DiaryTest.TestClock(LocalDateTime.parse("2027-01-10T22:00").atZone(zone).toInstant())
    private val day = LocalDate.of(2027, 1, 10)
    private val before = LocalDate.of(2027, 1, 3)
    private val text = "Fui na feira cedo. Ela ficou quieta."

    private val good = FakeMind(
        "leitura_do_dia" to """{"risco":false,"perguntas":[{"frase":2,"trecho":"ficou quieta","depois_da":2,"pergunta":"No dia 3 tu disse que ia falar. E aí?",
            "antigo":{"data":"2027-01-03","trecho":"eu falo com ela"}}],
            "caderno":[{"data":"2027-01-03","vai_fazer":["falar com ela"]},{"data":"2027-01-10","cenas":["feira"]}]}""",
        "mais_fundo" to """{"risco":false,"pergunta":"E o que tu quase disse?","antigo":null}""",
    )

    private fun file(name: String) = File(temp.root, name)

    private fun diary(): Diary {
        PageFiles(file("dias")).write(Page(before, "Amanhã eu falo com ela."))
        return Diary(file("dias"), clock, { zone }).apply { write(day, text, emptyList()) }
    }

    /** Runs [what] on one thread, as the app does on its main one, until the AI has nothing left to do. */
    private fun with(mind: Mind, diary: Diary = diary(), what: suspend Questions.(Diary) -> Unit) = runBlocking {
        lateinit var questions: Questions
        kotlinx.coroutines.coroutineScope {
            questions = Questions(temp.root, diary, mind, this)
            questions.what(diary)
        }
        questions.flush()
        diary.flush()
    }

    private suspend fun Questions.wait() {
        while (busy != null) kotlinx.coroutines.delay(2)
    }

    @Test
    fun `finishing reads the day, answers are kept and the text is never touched`() {
        with(good) { diary ->
            read()
            assertNull("only a finished day is sent", busy)
            diary.finish(true)
            read()
            wait()
            val mark = of(day).marks.single()
            answer(day, mark.id, 0, "Não falei.")
            goDeeper(mark.id)
            wait()
            answer(day, mark.id, 1, "Quase pedi desculpa.")
        }
        val again = ReadingFiles(file("perguntas")).read(day)!!.marks.single()
        assertEquals(listOf("Não falei.", "Quase pedi desculpa."), again.turns.map { it.answer })
        assertEquals(text, PageFiles(file("dias")).read(day)!!.text)
        assertEquals(listOf("falar com ela"), Notebook(file("caderno")).read(before)!!.plans)
        assertEquals(listOf("feira"), Notebook(file("caderno")).read(day)!!.scenes)
        assertEquals("the day and the notebook in one request", listOf("leitura_do_dia", "mais_fundo"), good.asked.map { it.name })
        assertTrue("Não falei." in good.asked.last { it.name == "mais_fundo" }.user)
    }

    @Test
    fun `a day that got answers after its note is noted again with the next one`() {
        val diary = diary()
        with(good, diary) {
            diary.finish(true)
            read()
            wait()
            answer(day, of(day).marks.single().id, 0, "Não falei.")
        }
        clock.now = clock.now.plusSeconds(86_400)
        diary.refresh()
        diary.write(day.plusDays(1), "Nada demais hoje.", emptyList())
        with(good, diary) {
            diary.finish(true)
            read()
            wait()
        }
        assertEquals(2, good.asked.size)
        val sent = good.asked.last().user
        assertTrue(sent, sent.endsWith("Dias pra anotar no caderno: 2027-01-10, 2027-01-11."))
        assertFalse("it is already there to be read", "<so_anotar>" in sent)
    }

    @Test
    fun `without an answer from the model nothing is lost and it can be tried again`() {
        val diary = diary()
        with({ throw Trouble(Trouble.Kind.Offline) }, diary) {
            diary.finish(true)
            read()
            wait()
            assertEquals(Trouble.Kind.Offline, trouble?.second)
        }
        assertEquals(text, PageFiles(file("dias")).read(day)!!.text)
        with(good, diary) {
            resume()
            wait()
            assertNull(trouble)
            assertEquals(1, of(day).marks.size)
        }
    }

    @Test
    fun `writing more keeps what was answered and asks again about the rest`() {
        with(good) { diary ->
            diary.finish(true)
            read()
            wait()
            answer(day, of(day).marks.single().id, 0, "Não falei.")
            stop()
            diary.finish(false)
            diary.write(day, "Antes de tudo, acordei tarde e perdi o ônibus. $text", emptyList())
            diary.finish(true)
            settle(day, diary.open.text)
            assertEquals(diary.open.text.indexOf("Ela ficou quieta"), of(day).marks.single().start)
            read()
            wait()
            assertEquals(listOf("Não falei."), of(day).marks.flatMap { it.turns }.map { it.answer })
        }
    }

    @Test
    fun `a deleted day leaves nothing behind, not even from an answer that was on its way`() {
        with(good) { diary ->
            diary.finish(true)
            read()
            wait()
            answer(day, of(day).marks.single().id, 0, "Não falei.")
        }
        val held = CompletableDeferred<JSONObject>()
        with({ held.await() }) { diary ->
            goDeeper(of(day).marks.single().id)
            forget(before)
            held.complete(JSONObject("""{"pergunta":"Tarde demais?"}"""))
            kotlinx.coroutines.yield()
            assertEquals(listOf(Turn("", "Não falei.")), of(day).marks.single().turns)
            forget(day)
            assertTrue(of(day).marks.isEmpty())
        }
        assertEquals(emptyList<String>(), file("perguntas").list().orEmpty().toList())
        assertFalse(file("caderno").list().orEmpty().any { it.startsWith("$before") || it.startsWith("$day") })
    }
}
