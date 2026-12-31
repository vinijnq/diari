package com.vinijnq.diari.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThoughtsTest {
    private fun cut(text: String) = sentencesOf(text).map { text.substring(it.range) }

    private fun thought(text: String, words: String) = text.substring(thoughtAround(text, findQuote(text, words)!!))

    @Test
    fun `sentences end where he ended them, the way people type`() {
        assertEquals(
            listOf("Plantei o manjericão... KKKKK", "Aí choveu!!! 😂😂", "Foi isso.", "fui dormir cedo. rs"),
            cut("Plantei o manjericão... KKKKK Aí choveu!!! 😂😂 Foi isso. fui dormir cedo. rs\n"),
        )
        assertEquals(
            listOf("sem ponto nenhum aqui", "Outra linha, também sem"),
            cut("  sem ponto nenhum aqui \n\nOutra linha, também sem"),
        )
    }

    @Test
    fun `what only looks like an end is not one`() {
        for (one in listOf(
            "A Dra. Lúcia olhou o vaso, a terra, etc. e disse que tava bom.",
            "Sei lá... acho que o vaso é pequeno.",
            "Paguei 19.90 no site loja.com e chegou às 10.30.",
            "Ela falou \"rega menos. Bem menos.\" e riu.",
            "O J. Prado veio (atrasado. De novo.) e foi embora.",
            "1. Comprar terra.",
        )) assertEquals(listOf(one), cut(one))
    }

    @Test
    fun `a short sentence is marked whole and a long one from comma to comma`() {
        val short = "Reguei tudo de manhã, bem cedo, antes do sol. Depois saí."
        assertEquals("Reguei tudo de manhã, bem cedo, antes do sol.", thought(short, "bem cedo"))
        val long = "Comecei pela varanda porque era mais fácil de alcançar a torneira, aí fui pro quintal com o balde na mão e " +
            "molhei o pé de limão que meu avô plantou quando eu nasci, que tava seco fazia uns dias, e só depois sentei."
        assertEquals(
            "aí fui pro quintal com o balde na mão e molhei o pé de limão que meu avô plantou quando eu nasci",
            thought(long, "o pé de limão"),
        )
        // Too little by itself.
        assertEquals("que tava seco fazia uns dias, e só depois sentei.", thought(long, "seco fazia uns dias"))
    }

    @Test
    fun `an answer never goes inside a sentence`() {
        val texts = listOf(
            "Reguei tudo de manhã. Depois saí... KKKK Voltei tarde\nEla disse:\nvolta logo\n\nFim.",
            "um texto inteiro sem ponto, só vírgula, e mais nada",
            "",
        )
        for (text in texts) {
            val ends = sentencesOf(text).map { it.end } + 0
            for (at in 0..text.length) assertTrue("$at", seamFrom(text, at) in ends)
        }
        val text = texts[0]
        assertEquals("The line that ends in a colon goes on", text.indexOf("logo") + 4, seamFrom(text, text.indexOf("disse")))
        assertEquals(text.indexOf(" Depois"), seamFrom(text, 3))
    }

    @Test
    fun `the page only goes to a new line where it was not going to`() {
        val text = "Reguei tudo.  Depois saí.\nVoltei."
        assertEquals(text.indexOf(" Depois"), breakAfter(text, 12))
        assertNull(breakAfter(text, text.indexOf('\n')))
        assertNull(breakAfter(text, text.length))
    }

    @Test
    fun `knows when he wrote that he does not know`() {
        for (words in listOf("fiquei quieto, não sei pq", "NÃO SEI", "sei lá mano", "nem sei", "não faço a mínima ideia", "chorei sem motivo"))
            assertTrue(words, saysNotKnowing(words))
        for (words in listOf("já sei o que é", "ele não seimou", "fiz o que dava")) assertFalse(words, saysNotKnowing(words))
    }
}
