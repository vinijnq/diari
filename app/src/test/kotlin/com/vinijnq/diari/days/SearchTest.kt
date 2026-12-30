package com.vinijnq.diari.days

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchTest {
    private val first = LocalDate.of(2027, 1, 1)
    private val long = "Uma frase que não tem nada a ver com o resto.\nDepois do almoço eu fui andando sem pressa nenhuma até a LAGOA, " +
        "e fiquei lá um tempo olhando a água."
    private val shelf = Shelf(listOf(first to long, first.plusDays(1) to "Voltei na lagoa. 🙂 Lagôa boa.", first.plusDays(2) to ""))

    @Test
    fun `newest first, and capitals and accents make no difference`() {
        val found = shelf.find(" lagoa ")
        assertEquals(listOf(first.plusDays(1), first), found.map { it.date })
        assertEquals(listOf(2, 1), found.map { it.passages.single().inPiece.size })
        assertEquals(1, shelf.find("ÁGUA").size)
        assertEquals(1, shelf.find("agua").size)
    }

    @Test
    fun `every passage points at the words, in the day and in the piece`() {
        val texts = mapOf(first to long, first.plusDays(1) to "Voltei na lagoa. 🙂 Lagôa boa.")
        for (day in shelf.find("lagoa")) for (passage in day.passages) {
            assertEquals("lagoa", Shelf.plain(texts.getValue(day.date).substring(passage.words)))
            assertEquals("lagoa", Shelf.plain(passage.piece.substring(passage.inPiece.first())))
        }
    }

    @Test
    fun `a piece starts at a word and stays in its paragraph`() {
        val piece = shelf.find("lagoa").last().passages.single().piece
        assertEquals("…sem pressa nenhuma até a LAGOA, e fiquei lá um tempo olhando a água.", piece)
        assertEquals("Uma frase que não tem nada a ver com o resto.", shelf.find("frase").single().passages.single().piece)
    }

    @Test
    fun `one day does not fill the list and one letter finds nothing`() {
        val day = Shelf(listOf(first to "casa\n".repeat(10))).find("casa").single()
        assertEquals(3, day.passages.size)
        assertEquals(7, day.more)
        assertTrue(shelf.find("a").isEmpty())
        assertTrue(shelf.find("inexistente").isEmpty())
    }
}
