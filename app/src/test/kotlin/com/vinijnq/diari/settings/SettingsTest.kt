package com.vinijnq.diari.settings

import android.content.Context
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class SettingsTest {
    private val network = FakeNetwork()
    private val app = RuntimeEnvironment.getApplication()
    private val saved = app.getSharedPreferences("teste", Context.MODE_PRIVATE)
    private val cache = File(app.cacheDir, "modelos.json")
    private fun open() = Settings(saved, cache, FakeVault(), network.openRouter)

    @Test
    fun `a right key is kept, sealed, and comes back`() = runBlocking {
        assertEquals(KeyCheck.Works(null), open().saveKey(" ${FakeNetwork.KEY}\n"))
        assertEquals("key" to FakeNetwork.KEY, network.asked.single())
        assertFalse(saved.all.values.any { FakeNetwork.KEY in it.toString() })
        val again = open()
        assertEquals(FakeNetwork.KEY, again.apiKey)
        assertEquals("•••• 3f9a", again.keyHint)
        again.removeKey()
        assertNull(again.apiKey)
        assertNull(open().apiKey)
    }

    @Test
    fun `a wrong key is not kept and the one before stays`() = runBlocking {
        val settings = open()
        settings.saveKey(FakeNetwork.KEY)
        network.key = 401 to """{"error":{"code":401,"message":"No"}}"""
        assertEquals(KeyCheck.Wrong, settings.saveKey("sk-or-v1-outra"))
        assertEquals(FakeNetwork.KEY, open().apiKey)
        assertEquals(KeyCheck.Wrong, settings.saveKey("não é chave"))
        network.key = 200 to FakeNetwork.keyAnswer(management = true)
        assertEquals(KeyCheck.Management, settings.saveKey("sk-or-v1-outra"))
        assertEquals(FakeNetwork.KEY, open().apiKey)
    }

    @Test
    fun `it says when there is no credit`() = runBlocking {
        val settings = open()
        network.key = 200 to FakeNetwork.keyAnswer(left = "0")
        assertEquals(KeyCheck.Spent, settings.saveKey(FakeNetwork.KEY))
        network.key = 200 to FakeNetwork.keyAnswer(left = "10", budget = """{"remaining_usd":-0.2}""")
        assertEquals(KeyCheck.Spent, settings.saveKey(FakeNetwork.KEY))
        network.key = 200 to FakeNetwork.keyAnswer(free = true)
        assertEquals(KeyCheck.FreeOnly, settings.saveKey(FakeNetwork.KEY))
        network.key = 200 to FakeNetwork.keyAnswer(left = "4.2")
        assertEquals(KeyCheck.Works(4.2), settings.saveKey(FakeNetwork.KEY))
    }

    @Test
    fun `without an answer the key is kept and asked about later`() = runBlocking {
        val settings = open()
        network.online = false
        assertEquals(KeyCheck.NoAnswer, settings.saveKey(FakeNetwork.KEY))
        assertEquals(FakeNetwork.KEY, open().apiKey)
        network.online = true
        settings.checkAgain()
        assertEquals(KeyCheck.Works(null), settings.check)
        network.key = 500 to "oops"
        settings.checkAgain()
        assertEquals(KeyCheck.NoAnswer, settings.check)
        assertEquals(FakeNetwork.KEY, settings.apiKey)
    }

    @Test
    fun `the list has what can chat, and the last one still shows offline`() = runBlocking {
        val settings = open()
        assertTrue(settings.loadModels())
        assertEquals(null, network.asked.single().second)
        assertEquals(
            listOf("lagoa/garca-4", "lagoa/garca-4-mini", "serra/pedra", "serra/pedra:free", "casa/auto"),
            settings.models?.map { it.id },
        )
        settings.choose(checkNotNull(settings.models).first())
        network.online = false
        val again = open()
        assertFalse(again.loadModels())
        assertEquals(5, again.models?.size)
        assertEquals("lagoa/garca-4", again.model)
        assertEquals("Garça 4", again.modelName)
        cache.writeText("{")
        assertFalse(open().run { loadModels() || models != null })
    }

    @Test
    fun `prices and sizes read like a person would say them`() {
        val lines = Model.parse(FakeNetwork.MODELS).associate { it.id to it.priceLine }
        assertEquals("US$ 3 lendo, US$ 15 escrevendo", lines["lagoa/garca-4"])
        assertEquals("US$ 0,25 lendo, US$ 1,50 escrevendo", lines["lagoa/garca-4-mini"])
        assertEquals("US$ 0,075 lendo, US$ 0,30 escrevendo", lines["serra/pedra"])
        assertEquals("Grátis", lines["serra/pedra:free"])
        assertEquals("Preço varia", lines["casa/auto"])
        assertEquals("1 milhão de tokens", tokens(1_048_576))
        assertEquals("2 milhões de tokens", tokens(2_000_000))
        assertEquals("131 mil tokens", tokens(131_072))
    }
}
