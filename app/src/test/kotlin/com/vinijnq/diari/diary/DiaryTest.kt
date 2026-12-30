package com.vinijnq.diari.diary

import java.io.File
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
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
class DiaryTest {
    @get:Rule val temp = TemporaryFolder()

    private val zone = ZoneId.of("America/Sao_Paulo")
    private val folder get() = File(temp.root, "dias")
    private val clock = TestClock(LocalDateTime.parse("2027-01-01T20:00").atZone(zone).toInstant())
    private val first = LocalDate.of(2027, 1, 1)

    private fun open() = Diary(folder, clock, { zone })

    /** What a new process would find, without the old one having said goodbye. */
    private fun waitForDisk(text: String) {
        val limit = System.nanoTime() + 5_000_000_000
        while (PageFiles(folder).read(first)?.text != text) {
            check(System.nanoTime() < limit) { "Not on disk: $text" }
            Thread.sleep(5)
        }
    }

    @Test
    fun `every key reaches the disk without anyone asking`() {
        val diary = open()
        val text = "Hoje eu comecei. É só isso, com acento e tudo 🙂"
        for (end in 1..text.length) diary.write(first, text.take(end), emptyList())
        waitForDisk(text)
        assertEquals(text, open().open.text)
    }

    @Test
    fun `all of a page comes back`() {
        val diary = open()
        diary.write(first, "Um.\n\nterminado=false\nDois.\n", listOf(5))
        diary.finish(true)
        diary.flush()
        val again = open().open
        assertEquals("Um.\n\nterminado=false\nDois.\n", again.text)
        assertEquals(listOf(5), again.pauses)
        assertTrue(again.finished)
        assertEquals(clock.instant(), again.editedAt)
    }

    @Test
    fun `a save cut in half leaves the last good version`() {
        val diary = open()
        diary.write(first, "Inteiro.", emptyList())
        diary.flush()
        File(folder, "$first.txt.novo").writeText("diari 1\ntermin")
        val again = open()
        assertEquals("Inteiro.", again.open.text)
        assertEquals(emptyList<LocalDate>(), again.pastDays)
    }

    @Test
    fun `a file with a broken header still shows its words`() {
        folder.mkdirs()
        File(folder, "$first.txt").writeText("diar\nO que eu escrevi.")
        assertTrue("O que eu escrevi." in open().open.text)
    }

    @Test
    fun `while it cannot save it says so, keeps the text and saves later`() {
        folder.parentFile!!.mkdirs()
        folder.writeText("not a folder")
        val diary = open()
        diary.write(first, "Sem espaço.", emptyList())
        diary.flush()
        assertTrue(diary.saveFailed)
        assertEquals("Sem espaço.", diary.open.text)

        // The day turns with the text still only in memory.
        clock.now = clock.now.plus(Duration.ofDays(1))
        diary.refresh()
        diary.write(first.plusDays(1), "Outro dia.", emptyList())
        assertEquals("Sem espaço.", diary.read(first)?.text)

        folder.delete()
        waitForDisk("Sem espaço.")
        diary.flush()
        assertEquals("Outro dia.", PageFiles(folder).read(first.plusDays(1))?.text)
        assertFalse(diary.saveFailed)
    }

    @Test
    fun `at the turn the day is locked and a blank one is not kept`() {
        val diary = open()
        diary.write(first, "Primeiro dia.", emptyList())
        clock.now = clock.now.plus(Duration.ofHours(5)) // 1 am
        diary.refresh()
        assertEquals(first, diary.open.date)
        diary.write(first, "Primeiro dia. Ainda é ele.", emptyList())

        clock.now = clock.now.plus(Duration.ofHours(4))
        diary.refresh()
        assertEquals(first.plusDays(1), diary.open.date)
        assertEquals(listOf(first), diary.pastDays)
        diary.write(first, "Mudado depois.", emptyList())
        diary.flush()
        assertEquals("Primeiro dia. Ainda é ele.", diary.read(first)?.text)

        clock.now = clock.now.plus(Duration.ofDays(1))
        diary.refresh()
        assertEquals(listOf(first), diary.pastDays)
        assertNull(diary.read(first.plusDays(1)))
    }

    @Test
    fun `an erased day leaves nothing behind`() {
        val diary = open()
        diary.write(first, "Primeiro dia.", emptyList())
        clock.now = clock.now.plus(Duration.ofDays(1))
        diary.refresh()
        diary.write(first.plusDays(1), "Segundo dia.", emptyList())
        File(folder, "$first.txt.novo").writeText("Primeiro")
        assertTrue(diary.delete(first))
        assertEquals(emptyList<LocalDate>(), diary.pastDays)
        assertNull(diary.read(first))
        diary.flush()
        assertEquals(listOf("${first.plusDays(1)}.txt"), folder.list()?.toList())
        assertEquals("Segundo dia.", open().open.text)
    }

    @Test
    fun `the open day can be erased right after a key and written on again`() {
        val diary = open()
        for (end in 1..20) diary.write(first, "Uma coisa qualquer que sai.".take(end), emptyList())
        assertTrue(diary.delete(first))
        assertEquals("", diary.open.text)
        diary.flush()
        // Erased before the first save, there is not even a folder.
        assertEquals(emptyList<String>(), folder.list().orEmpty().toList())
        diary.write(first, "De novo.", emptyList())
        diary.flush()
        assertEquals("De novo.", open().open.text)
    }

    class TestClock(var now: Instant) : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId?): Clock = this
        override fun instant(): Instant = now
    }
}
