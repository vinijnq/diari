package com.vinijnq.diari.ai

import com.vinijnq.diari.diary.Diary
import com.vinijnq.diari.diary.DiaryTest
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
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
class PinsTest {
    @get:Rule val temp = TemporaryFolder()

    private val zone = ZoneId.of("America/Sao_Paulo")
    private val second = LocalDate.of(2027, 2, 2)
    private val fourth = LocalDate.of(2027, 2, 4)
    private val asked = mutableListOf<Ask>()

    private val plan = """{"termina":[],"comeca":[{"frase":2,"trecho":"Quinta vou sair com a Ana","quando":"2027-02-04","passa":true}]}"""
    private val outcome = """{"termina":[{"pin":1,"frase":1,"trecho":"Saí com a Ana","passa":true}],"comeca":[]}"""
    private val nothing = """{"termina":[],"comeca":[]}"""
    private val before = "Dormi mal.\nQuinta vou sair com a Ana. Ela que chamou."
    private val after = "Saí com a Ana e foi ótimo.\nChoveu."

    /** One evening: writes [text] on [date], finishes the day and waits for the AI, which finds [pins]. */
    private fun evening(
        date: LocalDate, text: String, pins: String?, danger: Boolean = false, then: suspend Questions.(Diary) -> Unit = {},
    ) = runBlocking {
        val clock = DiaryTest.TestClock(LocalDateTime.parse("${date}T22:00").atZone(zone).toInstant())
        val diary = Diary(File(temp.root, "dias"), clock, { zone })
        val mind = Mind { ask ->
            asked += ask
            when (ask.name) {
                "leitura_do_dia" -> JSONObject("""{"risco":$danger,"perguntas":[]}""")
                "pins" -> JSONObject(pins ?: throw Trouble(Trouble.Kind.Offline))
                else -> JSONObject("""{"dias":[]}""")
            }
        }
        lateinit var questions: Questions
        coroutineScope {
            questions = Questions(temp.root, diary, mind, this)
            if (diary.open.text != text) diary.write(date, text, emptyList())
            diary.finish(true)
            questions.read()
            settle()
            questions.then(diary)
        }
        questions.flush()
        diary.flush()
    }

    /** Waits until nothing is being thought. */
    private suspend fun settle() = withTimeout(5_000) {
        val thinking = checkNotNull(currentCoroutineContext()[Job]?.parent)
        while (thinking.children.count() > 1) delay(2)
    }

    private fun looks() = asked.filter { it.name == "pins" }

    /** The app opened again, to see what was really saved. */
    private fun saved(date: LocalDate) = PinFiles(File(temp.root, "pins")).read(date)

    @Test
    fun `a plan becomes a pin and the day that tells how it went ends it`() {
        evening(second, before, plan) {
            val offer = pins.startingOn(second).single()
            assertEquals("Quinta vou sair com a Ana", offer.quote)
            assertEquals(fourth, offer.due)
            assertEquals("only offered", emptyList<Pin>(), pins.open)
            pins.choose(offer, Choice.Yes)
            assertEquals(listOf(offer.id), pins.open.map { it.id })
        }
        evening(fourth, after, outcome) {
            val (pin, ending) = pins.endingOn(fourth).single()
            assertEquals("Quinta vou sair com a Ana", pin.quote)
            assertEquals("still open until he says so", listOf(pin), pins.open)
            pins.choose(fourth, ending, Choice.Yes)
            assertEquals(emptyList<Pin>(), pins.open)
            assertEquals(fourth to "Saí com a Ana", pins.endOf(pin)?.let { it.first to it.second.quote })
        }
        val sent = looks().last().user
        assertTrue(sent, "pin 1, de 2027-02-02, terça, pra 2027-02-04, quinta: Quinta vou sair com a Ana" in sent)
        assertTrue(sent, "Ela que chamou." in sent)
        assertFalse("only the paragraph goes", "Dormi mal" in sent)
        assertEquals(Choice.Yes, saved(fourth)!!.endings.single().choice)
    }

    @Test
    fun `what is not on the page or not in the list is dropped`() {
        evening(second, before, """{"termina":[{"pin":1,"trecho":"Dormi mal"}],"comeca":[
            {"trecho":"vou casar com a Ana","quando":null},
            {"frase":2,"trecho":"Ana","quando":"2026-01-01"},
            {"frase":1,"trecho":"Dormi mal","quando":null,"passa":false}]}""") {
            val pin = pins.startingOn(second).single()
            assertEquals("a name alone becomes its sentence", "Quinta vou sair com a Ana.", pin.quote)
            assertNull("a day that is over is not when it happens", pin.due)
            assertEquals(emptyList<Any>(), pins.endingOn(second))
        }
    }

    @Test
    fun `not yet keeps it open and no is not offered again`() {
        evening(second, before, plan) { pins.choose(pins.startingOn(second).single(), Choice.Yes) }
        evening(fourth, after, outcome) {
            pins.choose(fourth, pins.endingOn(fourth).single().second, Choice.No)
            assertEquals(emptyList<Any>(), pins.endingOn(fourth))
            assertEquals(1, pins.open.size)
            pins.choose(pins.open.single(), Choice.No)
            assertEquals(emptyList<Pin>(), pins.open)
        }
        evening(fourth.plusDays(1), "Nada demais.", nothing)
        val sent = looks().last().user
        assertFalse(sent, "<pins>" in sent)
        assertTrue(sent, "<recusados>\n- Quinta vou sair com a Ana\n" in sent)
    }

    @Test
    fun `writing more in the same day keeps his answers`() {
        evening(second, before, plan) { pins.choose(pins.startingOn(second).single(), Choice.Yes) }
        evening(second, "$before\nDepois ainda fui na casa da minha vó e jantei lá.", plan) {
            assertEquals(Choice.Yes, pins.startingOn(second).single().choice)
        }
        assertEquals(2, looks().size)
        evening(second, "$before\nDepois ainda fui na casa da minha vó e jantei lá.", plan) { resume() }
        assertEquals("the same day is not read again", 2, looks().size)
    }

    @Test
    fun `deleting the day that ended it opens it again and deleting the other takes it away`() {
        evening(second, before, plan) { pins.choose(pins.startingOn(second).single(), Choice.Yes) }
        evening(fourth, after, outcome) { pins.choose(fourth, pins.endingOn(fourth).single().second, Choice.Yes) }
        evening(fourth.plusDays(1), "Nada demais.", nothing) {
            assertEquals(emptyList<Pin>(), pins.open)
            forget(fourth)
            assertEquals(1, pins.open.size)
            forget(second)
            assertEquals(emptyList<Pin>(), pins.open)
        }
        assertNull(saved(second))
        assertNull(saved(fourth))
    }

    @Test
    fun `he can end one without writing about it and change his mind`() {
        evening(second, before, plan) {
            val pin = pins.startingOn(second).single()
            pins.choose(pin, Choice.Yes)
            pins.end(pins.open.single())
            assertEquals(emptyList<Pin>(), pins.open)
            assertEquals("", pins.endOf(pin)!!.second.quote)
            pins.reopen(pin)
            assertEquals(1, pins.open.size)
        }
    }

    @Test
    fun `without the network the questions stand and it is tried again`() {
        evening(second, before, null) {
            assertNull(trouble)
            assertEquals(emptyList<Pin>(), pins.startingOn(second))
        }
        evening(second, before, plan) {
            // The day was already read, so this is only what was missing.
            assertEquals(emptyList<Pin>(), pins.startingOn(second))
            resume()
            settle()
            assertEquals(1, pins.startingOn(second).size)
        }
        assertEquals(1, asked.count { it.name == "leitura_do_dia" })
    }

    @Test
    fun `a day with danger in it is not looked through for pins`() {
        evening(second, before, plan, danger = true) { resume() }
        assertEquals(emptyList<Ask>(), looks())
    }

    @Test
    fun `the days ahead are written out`() {
        evening(second, before, nothing)
        assertTrue(looks().single().user.endsWith("2027-02-15, segunda; 2027-02-16, terça."))
        assertTrue("2027-02-04, quinta" in looks().single().user)
    }
}
