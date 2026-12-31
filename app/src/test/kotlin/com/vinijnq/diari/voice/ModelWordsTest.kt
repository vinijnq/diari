package com.vinijnq.diari.voice

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ModelWordsTest {
    @Test
    fun keepsRepetitionsGrammarDiacriticsAndModelPunctuation() {
        val text = StringBuilder()
        text.addModelWords("""[{"text":"Nós"},{"text":"foi"},{"text":"lá"},{"text":",","join":true}]""")
        text.addModelWords("[]")
        text.addModelWords("""[{"text":"tipo"},{"text":"tipo…"}]""")
        assertEquals("Nós foi lá, tipo tipo…", text.toString())
    }
}
