package com.vinijnq.diari.ai

import com.vinijnq.diari.diary.Diary
import com.vinijnq.diari.diary.DiaryTest
import com.vinijnq.diari.diary.Page
import com.vinijnq.diari.diary.PageFiles
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PeopleTest {
    @get:Rule val temp = TemporaryFolder()

    private val first = LocalDate.of(2027, 1, 3)
    private val second = first.plusDays(1)
    private val third = first.plusDays(2)

    private fun note(vararg people: Someone) = Note(people = people.toList())
    private val notes = mapOf(
        first to note(Someone("Ana", "a Ana", "colega do curso"), Someone("vó", "minha vó")),
        second to note(Someone("Ana", "Ana"), Someone("namorada", "minha namorada")),
        third to note(Someone("Ana", "Ana", "minha namorada agora"), Someone("vô", "meu vô")),
    )

    private fun fixes() = Fixes(File(temp.root, "pessoas.json"))
    private fun Fixes.people() = peopleIn(notes, all)
    private fun Fixes.one(name: String) = people().single { it.name == name }

    @Test
    fun `one name is one person, and grandmother and grandfather are two`() {
        assertEquals(nameKey("Ana"), nameKey("a  ANA"))
        assertEquals(nameKey("vó"), nameKey("Minha vó"))
        assertNotEquals(nameKey("minha vó"), nameKey("meu vô"))
        val people = fixes().people()
        assertEquals("the one in most days first", "Ana", people.first().name)
        assertEquals(4, people.size)
        assertEquals("the last time he said who it is", "minha namorada agora", people.first().who)
        assertTrue("fui na casa da Jô.".hasName("Jô"))
        assertFalse("Anamaria veio".hasName("Ana"))
    }

    @Test
    fun `what he fixes stays, joins two names and can be undone`() {
        assertTrue(fixes().run { fix(one("namorada"), "Ana", "") })
        val joined = fixes().one("Ana")
        assertEquals(setOf("ana", "namorada"), joined.keys)
        assertEquals(listOf("minha namorada"), joined.alsoCalled)
        assertEquals("he did not touch who she is", "minha namorada agora", joined.who)

        fixes().run { fix(one("Ana"), "Aninha", "minha namorada") }
        fixes().one("Aninha").let {
            assertEquals("minha namorada", it.who)
            assertEquals(3, it.called.size)
        }
        fixes().run { separate(one("Aninha")) }
        assertEquals(4, fixes().people().size)

        fixes().run { hide(one("vó"), true) }
        assertTrue(fixes().one("vó").hidden)
        fixes().run { hide(one("vó"), false) }
        fixes().run { fix(one("Ana"), "Ana", "  ") }
        assertEquals("he took it away", null, fixes().one("Ana").who)
    }

    @Test
    fun `only who is on the page gets in`() = runBlocking {
        val today = DayText(second, "Saí com a Ana, colega do curso. Minha vó ligou.", listOf(Turn("Quem mais?", "O Beto foi junto.")))
        val mind = FakeMind("caderno" to """{"dias":[{"data":"$second","pessoas":[
            {"nome":"Aninha","como":"a Ana","quem":"colega do curso","houve":"saíram"},
            {"nome":"Vó Maria","como":"Minha vó","quem":"mãe da mãe","houve":"ligou"},
            {"nome":"Beto","como":"O Beto","quem":null,"houve":"foi junto"},
            {"nome":"Carla","como":"a Carla","quem":null,"houve":"inventada"}]}]}""")
        val known = Person("Aninha", "amiga", setOf("aninha"), mapOf(first to setOf("Aninha")))
        val people = Reader(mind).note(listOf(today), listOf(known)).getValue(second).people
        assertEquals(listOf("Aninha", "Minha vó", "Beto"), people.map { it.name })
        assertEquals(listOf("colega do curso", null, null), people.map { it.who })
        assertTrue("- Aninha: amiga\n" in mind.asked.single().user)
    }

    @Test
    fun `the AI has at hand who is who and everything about one person comes in order`() = runBlocking {
        val zone = ZoneId.of("America/Sao_Paulo")
        val clock = DiaryTest.TestClock(LocalDateTime.parse("${third}T22:00").atZone(zone).toInstant())
        val pages = PageFiles(File(temp.root, "dias"))
        pages.write(Page(first, "Conheci a Ana, colega do curso.\nChoveu."))
        pages.write(Page(second, "Fui no cinema. Ela pagou.\nDormi cedo."))
        val notebook = Notebook(File(temp.root, "caderno"))
        notebook.write(first, "x", note(Someone("Ana", "a Ana", "colega do curso")))
        notebook.write(second, "x", note(Someone("Ana", "a Ana")))
        ReadingFiles(File(temp.root, "perguntas")).write(
            second, Reading(listOf(Mark("m", "Fui no cinema.", 0, listOf(Turn("Com quem?", "Com a Ana, de novo.")), seam = Seam("Fui no cinema.", 14)))),
        )
        val mind = FakeMind("leitura_do_dia" to """{"risco":false,"perguntas":[],"caderno":[
            {"data":"$third","pessoas":[{"nome":"Ana","como":"namorada","quem":"namorada","houve":"virou"}]}]}""")
        val diary = Diary(File(temp.root, "dias"), clock, { zone })
        diary.write(third, "Agora tenho namorada.\nAnamaria ligou.", emptyList())
        diary.finish(true)
        coroutineScope {
            val questions = Questions(temp.root, diary, mind, this)
            questions.read()
            while (questions.busy != null) delay(2)
            assertTrue("<pessoas>\n- Ana: colega do curso\n</pessoas>" in mind.asked.single().user)
            val ana = questions.people().single()
            assertEquals("namorada", ana.who)
            assertEquals(
                listOf(
                    Moment(first, "Conheci a Ana, colega do curso."),
                    Moment(second, "Com a Ana, de novo."),
                    Moment(third, "Agora tenho namorada."),
                ),
                questions.momentsWith(ana),
            )
            questions.fixes.fix(ana, "Ana Clara", "")
            questions.forget(first)
            questions.flush()
            assertEquals("still in other days", 1, questions.fixes.all.size)
            questions.forget(second)
            questions.forget(third)
            questions.flush()
            assertEquals("nothing of her stays", emptyMap<String, Fix>(), Fixes(File(temp.root, "pessoas.json")).all)
        }
    }
}
