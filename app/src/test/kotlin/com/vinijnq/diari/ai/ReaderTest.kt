package com.vinijnq.diari.ai

import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Answers each step with what a test wrote for it, and remembers what was asked. */
class FakeMind(private vararg val answers: Pair<String, String>) : Mind {
    val asked = mutableListOf<Ask>()

    override suspend fun think(ask: Ask): JSONObject {
        asked += ask
        return JSONObject(answers.toMap()[ask.name] ?: throw Trouble(Trouble.Kind.Busy))
    }
}

@RunWith(RobolectricTestRunner::class)
class ReaderTest {
    private val today = DayText(LocalDate.of(2027, 1, 10), "Fui na “feira” cedo.\nEla  ficou quieta o caminho todo. Enfim.")
    private val old = DayText(LocalDate.of(2027, 1, 3), "Amanhã eu falo com ela.")

    private fun draft(quote: String, question: String, old: String = "null") =
        """{"trecho":"$quote","falta":"algo","pergunta":"$question","antigo":$old}"""

    private fun read(drafts: String, chosen: String, past: List<DayText> = listOf(old)) = runBlocking {
        Reader(
            FakeMind(
                "leitura_do_dia" to """{"leitura":"","risco":false,"candidatas":[$drafts]}""",
                "escolha" to """{"julgamento":[],"escolhidas":[$chosen]}""",
            ),
        ).read(today, past)
    }

    @Test
    fun `a mark is always words of the page and what is not there is dropped`() {
        val read = read(
            draft("palavras que não existem", "Primeira pergunta?") + "," + draft("ela ficou QUIETA.", "Segunda pergunta?") +
                "," + draft("na \\\"feira\\\"", "Terceira pergunta?"),
            """{"numero":1,"pergunta":"Segunda, mais curta?"},{"numero":2,"pergunta":""},{"numero":9,"pergunta":"Quem?"}""",
        )
        assertEquals(listOf("na “feira", "Ela  ficou quieta"), read.marks.map { it.quote })
        assertEquals(listOf("Terceira pergunta?", "Segunda, mais curta?"), read.marks.map { it.turns.single().question })
        read.marks.forEach { assertEquals(it.quote, today.text.substring(it.start, it.start + it.quote.length)) }
    }

    @Test
    fun `an older day only counts with its own words`() {
        val read = read(
            draft("Enfim", "Verdadeira?", """{"data":"2027-01-03","trecho":"eu falo com ela"}""") + "," +
                draft("cedo", "Inventada?", """{"data":"2027-01-03","trecho":"eu briguei com ela"}""") + "," +
                draft("caminho todo", "De outro dia?", """{"data":"2026-12-25","trecho":"eu falo com ela"}"""),
            """{"numero":1,"pergunta":"Verdadeira?"},{"numero":2,"pergunta":"Inventada?"}""",
        )
        assertEquals(listOf(Turn("Verdadeira?", from = old.date)), read.marks.flatMap { it.turns })
    }

    @Test
    fun `a day with danger in it gets no question`() = runBlocking {
        val read = Reader(FakeMind("leitura_do_dia" to """{"risco":true,"candidatas":[${draft("cedo", "Por que cedo?")}]}"""))
            .read(today, emptyList())
        assertTrue(read.care)
        assertTrue(read.marks.isEmpty())
    }

    @Test
    fun `the notebook opens only days that it has`() = runBlocking {
        val mind = FakeMind("dias_antigos" to """{"dias":[{"data":"2027-01-03"},{"data":"2020-01-01"},{"data":"ontem"}]}""")
        val notes = mapOf(old.date to Note(plans = listOf("falar com ela em 04/01")))
        assertEquals(listOf(old.date), Reader(mind).choose(today, notes))
        assertTrue("falar com ela" in mind.asked.single().user)
    }

    @Test
    fun `an answer never goes away, even without the words that were marked`() {
        val asked = Mark("a", "ficou quieta", 5, listOf(Turn("Quieta como?")))
        val answered = asked.copy(id = "b", turns = listOf(Turn("Quieta como?", "Olhando pra fora.")))
        val text = "Fui cedo.\nOutra coisa."
        val place = Reading(listOf(asked, answered)).placesIn(text).single()
        assertEquals("b", place.mark.id)
        assertEquals(9, place.range.first)
        assertTrue(place.range.isEmpty())
        assertNull(findQuote("Aquela ali.", "ela ali"))
    }

    @Test
    fun `fixing a word is the same day and one more moment is not`() {
        val before = today.text.letters()
        assertTrue(today.text.replace("cedo", "de manhã").isAboutTheSameAs(before))
        assertTrue(!(today.text + " De noite a gente conversou no carro.").isAboutTheSameAs(before))
    }
}
