package com.vinijnq.diari.ai

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OpenRouterMindTest {
    private val sent = mutableListOf<JSONObject>()
    private val ask = Ask("x", "sistema", "texto", JSONObject().put("type", "object"), Effort.High)

    private fun stream(vararg pieces: String, end: String = "stop") =
        ": OPENROUTER PROCESSING\n\n" + pieces.joinToString("") {
            "data: " + JSONObject().put("choices", org.json.JSONArray().put(JSONObject().put("delta", JSONObject().put("content", it)))) + "\n\n"
        } + """data: {"choices":[{"delta":{},"finish_reason":"$end"}]}""" + "\n\ndata: [DONE]\n\n"

    private fun mind(key: String? = "chave", vararg replies: Pair<Int, String>): OpenRouterMind {
        val left = replies.toMutableList()
        val settings = object : AiSettings {
            override val apiKey = key
            override val model = "um/modelo"
        }
        return OpenRouterMind(settings) { url ->
            val (status, body) = left.removeAt(0)
            object : HttpURLConnection(url) {
                private val out = ByteArrayOutputStream()
                override fun getOutputStream() = out
                override fun getResponseCode(): Int {
                    sent += JSONObject(out.toString())
                    if (status == 0) throw IOException("no network")
                    return status
                }
                override fun getInputStream() = ByteArrayInputStream(body.toByteArray())
                override fun connect() = Unit
                override fun disconnect() = Unit
                override fun usingProxy() = false
            }
        }
    }

    private fun trouble(vararg replies: Pair<Int, String>, key: String? = "chave"): Trouble.Kind {
        var kind: Trouble.Kind? = null
        runTest {
            try {
                mind(key, *replies).think(ask)
            } catch (e: Trouble) {
                kind = e.kind
            }
        }
        return checkNotNull(kind)
    }

    private fun JSONObject.privacy() = getJSONObject("provider").let { it.getString("data_collection") to it.optBoolean("zdr") }

    @Test
    fun `puts the pieces together and asks for providers that keep nothing`() = runTest {
        val answer = mind("chave", 200 to stream("```json\n{\"a\":", " \"ação\"}\n```")).think(ask)
        assertEquals("ação", answer.getString("a"))
        assertEquals("deny" to true, sent.single().privacy())
    }

    @Test
    fun `asks for less until someone fits but never for a provider that collects`() = runTest {
        val refusals = List(6) { 404 to "" }.toTypedArray()
        assertEquals(Trouble.Kind.NoPrivateHome, trouble(*refusals))
        assertEquals(6, sent.size)
        assertTrue(sent.all { it.privacy().first == "deny" })
        assertEquals(listOf(true, true, true, false, false, false), sent.map { it.privacy().second })
        assertFalse(sent.last().has("response_format"))
    }

    @Test
    fun `remembers what worked for this model`() = runTest {
        val mind = mind("chave", 404 to "", 200 to stream("{}"), 200 to stream("{}"))
        mind.think(ask)
        mind.think(ask)
        assertEquals(sent[1].toString(), sent[2].toString())
    }

    @Test
    fun `says what went wrong`() {
        assertEquals(Trouble.Kind.NotSetUp, trouble(key = null))
        assertEquals(Trouble.Kind.BadKey, trouble(401 to ""))
        assertEquals(Trouble.Kind.NoCredit, trouble(402 to ""))
        assertEquals(Trouble.Kind.Refused, trouble(403 to ""))
        assertEquals(Trouble.Kind.Offline, trouble(0 to ""))
        assertEquals(Trouble.Kind.Busy, trouble(429 to "", 429 to ""))
        assertEquals(Trouble.Kind.Busy, trouble(502 to "", 200 to "data: {\"error\":{\"code\":502}}\n\n"))
        assertEquals(Trouble.Kind.Confused, trouble(200 to stream("Claro! Aqui vai"), 200 to stream("", end = "length")))
    }
}
