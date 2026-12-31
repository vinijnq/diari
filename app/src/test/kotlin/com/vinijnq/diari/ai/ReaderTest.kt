package com.vinijnq.diari.ai

import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    private val today = DayText(
        LocalDate.of(2027, 1, 10),
        "Fui na “feira” cedo.\nEla  ficou quieta o caminho todo. Achei estranho, não sei pq. Enfim.\nDe noite choveu.",
    )
    private val old = DayText(LocalDate.of(2027, 1, 3), "Amanhã eu falo com ela.")

    private fun draft(
        sentence: Int, quote: String, question: String, after: Int = sentence, support: Int? = null, old: String = "null", passes: Boolean = true,
    ) = """{"frase":$sentence,"trecho":"$quote","falta":"algo","apoio":$support,"depois_da":$after,
        "pergunta":"$question","resposta":"x","antigo":$old,"passa":$passes}"""

    private val mind = { drafts: Array<out String> ->
        FakeMind("leitura_do_dia" to """{"leitura":"","risco":false,"perguntas":[${drafts.joinToString()}]}""")
    }

    private fun read(vararg drafts: String, past: List<DayText> = listOf(old)) = runBlocking { Reader(mind(drafts)).read(today, past).marks }

    private fun List<Mark>.places() = Reading(this).placesIn(today.text).map { today.text.substring(0, it.seam).takeLast(8) }

    @Test
    fun `one call with the sentences numbered`() = runBlocking {
        val mind = mind(arrayOf(draft(2, "ficou quieta", "O que tu falou no caminho?")))
        Reader(mind).read(today, emptyList())
        val sent = mind.asked.single().user
        assertTrue(sent, "[1] Fui na “feira” cedo.\n\n[2] Ela  ficou quieta o caminho todo.\n[3] Achei" in sent)
        assertTrue(sent, "não sabe: [3]." in sent)
    }

    @Test
    fun `a mark is a whole thought even when the words are cut or wrong`() {
        val marks = read(
            draft(5, "palavras que não existem", "Primeira pergunta?"),
            draft(4, "ela ficou QUIETA", "Segunda pergunta?"),
            draft(99, "inventado", "De lugar nenhum?"),
            draft(1, "na \\\"feira\\\"", "Terceira pergunta?"),
        )
        assertEquals(listOf("Fui na “feira” cedo.", "Ela  ficou quieta o caminho todo.", "De noite choveu."), marks.map { it.quote })
        assertEquals(listOf("Terceira pergunta?", "Segunda pergunta?", "Primeira pergunta?"), marks.map { it.turns.single().question })
        marks.forEach { assertEquals(it.quote, today.text.substring(it.start, it.start + it.quote.length)) }
    }

    @Test
    fun `an answer goes after a sentence of the same paragraph and never before the mark`() {
        assertEquals(listOf(" Enfim."), read(draft(2, "quieta", "E depois?", after = 4)).places().map { it.takeLast(7) })
        assertEquals(listOf("ho todo."), read(draft(2, "quieta", "E depois?", after = 1)).places())
        assertEquals(listOf("ho todo."), read(draft(2, "quieta", "E depois?", after = 5)).places())
        // Two in one place, and only the first stays.
        assertEquals(1, read(draft(2, "quieta", "E depois?", after = 4), draft(4, "Enfim", "Enfim o quê?")).size)
    }

    @Test
    fun `there is no most, only one for each moment`() {
        val days = today.copy(text = List(12) { "Coisa número $it aconteceu aqui." }.joinToString("\n"))
        val marks = runBlocking { Reader(mind(Array(12) { draft(it + 1, "aconteceu", "E a $it, como foi?") })).read(days, emptyList()).marks }
        assertEquals(12, marks.size)
    }

    @Test
    fun `asking back what he does not know, what comes later or what fits anyone is dropped`() {
        assertEquals(emptyList<Mark>(), read(draft(3, "Achei estranho", "Por que tu achou estranho?")))
        assertEquals(1, read(draft(3, "Achei estranho", "O que te fez olhar pra ela no caminho?", support = 2)).size)
        assertEquals(emptyList<Mark>(), read(draft(2, "quieta", "E quando choveu, ela falou?", support = 5)))
        assertEquals(emptyList<Mark>(), read(draft(2, "quieta", "Como tu se sentiu com isso?")))
        assertEquals(emptyList<Mark>(), read(draft(2, "quieta", "O que ela fez na frase 2?")))
        assertEquals(emptyList<Mark>(), read(draft(2, "quieta", "Boa, mas nem tanto?", passes = false)))
    }

    @Test
    fun `an older day only counts with its own words`() {
        val marks = read(
            draft(4, "Enfim", "Verdadeira?", old = """{"data":"2027-01-03","trecho":"eu falo com ela"}"""),
            draft(1, "cedo", "Inventada?", old = """{"data":"2027-01-03","trecho":"eu briguei com ela"}"""),
            draft(2, "caminho todo", "De outro dia?", old = """{"data":"2026-12-25","trecho":"eu falo com ela"}"""),
        )
        assertEquals(listOf(Turn("Verdadeira?", from = old.date)), marks.flatMap { it.turns })
    }

    @Test
    fun `a day that is only there for its note cannot be asked about`() = runBlocking {
        val mind = FakeMind("leitura_do_dia" to """{"risco":false,"perguntas":[
            ${draft(4, "Enfim", "E falar com ela?", old = """{"data":"2027-01-03","trecho":"eu falo com ela"}""")}],
            "caderno":[{"data":"2027-01-03","vai_fazer":["falar com ela"]},{"data":"2026-01-01","cenas":["inventada"]}]}""")
        val read = Reader(mind).read(today, emptyList(), toNote = listOf(old))
        assertEquals(emptyList<Mark>(), read.marks)
        assertEquals(mapOf(old.date to Note(plans = listOf("falar com ela"))), read.notes)
        assertTrue("Amanhã eu falo com ela." in mind.asked.single().user.substringAfter("<so_anotar>").substringBefore("</so_anotar>"))
    }

    @Test
    fun `a day with danger in it gets no question`() = runBlocking {
        val read = Reader(FakeMind("leitura_do_dia" to """{"risco":true,"perguntas":[${draft(1, "cedo", "Por que cedo?")}]}"""))
            .read(today, emptyList())
        assertTrue(read.care)
        assertTrue(read.marks.isEmpty())
    }

    @Test
    fun `going deeper sees the page up to there, with the answers in it, and only what comes right after`() = runBlocking {
        val first = Mark("a", "Fui na “feira” cedo.", 0, listOf(Turn("Com quem?", "Fui sozinho.")))
        val on = Mark("b", "Ela  ficou quieta o caminho todo.", 21, listOf(Turn("E tu?", "Liguei o rádio.")))
        val mind = FakeMind("mais_fundo" to """{"risco":false,"pergunta":"O que tava tocando?","antigo":null}""")
        val next = Reader(mind).deeper(today, Reading(listOf(first, on)), on, emptyList())
        assertEquals("O que tava tocando?", next.turn?.question)
        val sent = mind.asked.single().user
        assertTrue(sent, "cedo.\nFui sozinho.\nEla  ficou quieta o caminho todo.\nLiguei o rádio.\n</ate_aqui>" in sent)
        assertTrue(sent, "Achei estranho, não sei pq. Enfim.\n</logo_depois>" in sent)
        assertFalse(sent, "choveu" in sent)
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
        assertEquals(9, place.seam)
        assertTrue(place.range.isEmpty())
        assertNull(findQuote("Aquela ali.", "ela ali"))
    }

    @Test
    fun `what was saved before answers had a place comes out of the middle of the sentence`() {
        val text = "Fui podar a roseira com a tesoura velha da minha tia. Cortei errado... KKKK\nDepois varri."
        val before = """{"diari":1,"lidoDe":"x","lidoCom":[],"cuidado":false,"marcas":[
            {"id":"a","trecho":"com a tesoura","inicio":18,"terminou":false,"perguntas":[
                {"pergunta":"Por que a velha?","resposta":"A nova sumiu.","dia":null},{"pergunta":"E?","resposta":"Achei depois.","dia":null}]},
            {"id":"b","trecho":"Cortei","inicio":54,"terminou":true,"perguntas":[{"pergunta":"Onde?","resposta":"No galho bom.","dia":null}]},
            {"id":"c","trecho":"sumiu daqui","inicio":70,"terminou":false,"perguntas":[{"pergunta":"Hã?","resposta":"Ainda minha.","dia":null}]}]}"""
        val places = ReadingFiles.decode(before).placesIn(text)
        assertEquals(
            listOf("Fui podar a roseira com a tesoura velha da minha tia.", "Cortei errado... KKKK", ""),
            places.map { if (it.range.isEmpty()) "" else text.substring(it.range) },
        )
        assertEquals(
            "Fui podar a roseira com a tesoura velha da minha tia.\nA nova sumiu.\nAchei depois. " +
                "Cortei errado... KKKK\nNo galho bom.\nAinda minha.",
            places.sortedBy { it.mark.id }.wovenUpTo("c", text),
        )
        // And it is saved and read again with nothing lost.
        val settled = Reading(places.map { it.settledIn(text) })
        val again = ReadingFiles.decode(ReadingFiles.encode(settled))
        assertEquals(settled, again)
        assertEquals(places.map { it.seam }, again.placesIn(text).map { it.seam })
        assertEquals(
            listOf("A nova sumiu.", "Achei depois.", "No galho bom.", "Ainda minha."),
            again.marks.sortedBy { it.id }.flatMap { it.turns }.map { it.answer },
        )
    }

    @Test
    fun `a mark and its answer follow the text while he changes it`() {
        val text = "Fui podar a roseira com a tesoura velha. Cortei errado. Varri tudo."
        val mark = Reading(listOf(Mark("a", "Cortei errado.", 41, listOf(Turn("Onde?")), seam = Seam.of(text, text.length))))
        val now = "Acordei tarde. " + text.replace("errado", "muito errado") + "\nFim."
        val place = Reading(listOf(mark.marks.single().copy(quote = "Fui podar a roseira com a tesoura velha.", start = 0))).placesIn(now.replace("podar", "cortar")).single()
        assertTrue(now.replace("podar", "cortar").substring(place.range).startsWith("Fui cortar"))
        assertEquals("Varri tudo.", now.replace("podar", "cortar").substring(0, place.seam).takeLast(11))
    }

    @Test
    fun `fixing a word is the same day and one more moment is not`() {
        val before = today.text.letters()
        assertTrue(today.text.replace("cedo", "de manhã").isAboutTheSameAs(before))
        assertTrue(!(today.text + " De noite a gente conversou no carro.").isAboutTheSameAs(before))
    }
}
