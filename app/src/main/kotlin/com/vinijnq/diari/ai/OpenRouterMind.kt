package com.vinijnq.diari.ai

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** One thing asked of a model. The answer always is a JSON object that follows [schema]. */
class Ask(val name: String, val system: String, val user: String, val schema: JSONObject, val effort: Effort)

enum class Effort(val word: String, val room: Int) { High("high", 20_000), Medium("medium", 10_000), Low("low", 6_000) }

/** Whatever answers an [Ask]. */
fun interface Mind {
    @Throws(Trouble::class)
    suspend fun think(ask: Ask): JSONObject
}

/** Why the AI could not answer. Never carries what was sent, what came back, or the key. */
class Trouble(val kind: Kind) : IOException(kind.name) {
    enum class Kind { NotSetUp, Offline, BadKey, NoCredit, Refused, Busy, NoPrivateHome, Confused }
}

/**
 * Talks to OpenRouter straight from the phone.
 *
 * Every request forbids providers that keep or train on what is sent. It first asks only for the ones that keep
 * nothing at all (`zdr`), and only when this model has none it accepts the ones that do not collect. There is no
 * third step: a model that is only offered by providers that collect is not used.
 */
class OpenRouterMind(
    private val settings: AiSettings,
    private val open: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection },
) : Mind {

    private enum class Privacy { KeepsNothing, DoesNotCollect }

    /** How much of the request a model has to understand. Older and smaller models know less. */
    private enum class Shape { Strict, Loose, Bare }

    private data class Way(val privacy: Privacy, val shape: Shape)

    /** The first way that worked for each model, so only the first request ever has to look for it. */
    private val known = ConcurrentHashMap<String, Way>()

    override suspend fun think(ask: Ask): JSONObject {
        val key = settings.apiKey?.trim()?.ifEmpty { null } ?: throw Trouble(Trouble.Kind.NotSetUp)
        val model = settings.model?.trim()?.ifEmpty { null } ?: throw Trouble(Trouble.Kind.NotSetUp)

        val first = send(ask, key, model, again = false)
        first.asObject()?.let { return it }
        // A second try, saying what was wrong with the first. More than that is this model not being able to.
        return send(ask, key, model, again = true).asObject() ?: throw Trouble(Trouble.Kind.Confused)
    }

    private suspend fun send(ask: Ask, key: String, model: String, again: Boolean): String {
        val ways = known[model]?.let(::listOf) ?: Privacy.entries.flatMap { p -> Shape.entries.map { Way(p, it) } }
        var waited = false
        var i = 0
        while (i < ways.size) {
            val way = ways[i]
            val reply = post(key, body(ask, model, way, again))
            when (reply.status) {
                200 -> {
                    known[model] = way
                    return reply.text
                }
                401 -> throw Trouble(Trouble.Kind.BadKey)
                402 -> throw Trouble(Trouble.Kind.NoCredit)
                403 -> throw Trouble(Trouble.Kind.Refused)
                // Nobody offers this model on these terms, or nobody who understands all of the request.
                400, 404, 422 -> i++
                else -> {
                    // 503 also says that nobody fits. Only one wait in all, so he is never left looking at the page.
                    if (!waited) {
                        waited = true
                        delay(reply.retryAfter.coerceIn(1, 15) * 1000L)
                    } else if (reply.status == 503) {
                        i++
                    } else {
                        throw Trouble(Trouble.Kind.Busy)
                    }
                }
            }
        }
        // What used to work does not any more: look again next time.
        val knew = known.remove(model) != null
        throw Trouble(if (knew) Trouble.Kind.Busy else Trouble.Kind.NoPrivateHome)
    }

    private fun body(ask: Ask, model: String, way: Way, again: Boolean): String {
        val shape = way.shape
        val messages = JSONArray()
            .put(JSONObject().put("role", "system").put("content", ask.system))
            .put(JSONObject().put("role", "user").put("content", if (again) ask.user + "\n\n" + Prompts.ONLY_JSON else ask.user))
        val provider = JSONObject().put("data_collection", "deny")
        if (way.privacy == Privacy.KeepsNothing) provider.put("zdr", true)
        if (shape == Shape.Strict) provider.put("require_parameters", true)

        val body = JSONObject()
            .put("model", model)
            .put("messages", messages)
            .put("provider", provider)
            .put("stream", true)
        if (shape != Shape.Bare) {
            body.put("max_tokens", ask.effort.room)
            // A model that spent it all thinking and said nothing gets to think less the second time.
            body.put("reasoning", JSONObject().put("effort", if (again) Effort.Low.word else ask.effort.word).put("exclude", true))
        }
        if (shape == Shape.Strict) {
            body.put(
                "response_format",
                JSONObject().put("type", "json_schema").put(
                    "json_schema",
                    JSONObject().put("name", ask.name).put("strict", true).put("schema", ask.schema),
                ),
            )
        }
        return body.toString()
    }

    private class Reply(val status: Int, val text: String = "", val retryAfter: Int = 3)

    private suspend fun post(key: String, body: String): Reply = coroutineScope {
        val connection = open(ADDRESS)
        // Reading blocks and cannot be interrupted. Hanging up is what stops it when he goes back to writing.
        val hangUp = launch(Dispatchers.IO, CoroutineStart.UNDISPATCHED) {
            try {
                awaitCancellation()
            } finally {
                connection.disconnect()
            }
        }
        try {
            withContext(Dispatchers.IO) {
                try {
                    connection.requestMethod = "POST"
                    connection.connectTimeout = 15_000
                    // The stream says it is alive every few seconds while the model thinks.
                    connection.readTimeout = 90_000
                    connection.doOutput = true
                    connection.useCaches = false
                    // Neither the key nor the page ever follows a redirect to somewhere else.
                    connection.instanceFollowRedirects = false
                    // Left alone, Android would send the phone's model.
                    connection.setRequestProperty("User-Agent", "diari")
                    connection.setRequestProperty("Authorization", "Bearer $key")
                    connection.setRequestProperty("Content-Type", "application/json")
                    connection.outputStream.use { it.write(body.toByteArray()) }
                    val status = connection.responseCode
                    if (status == 200) connection.readStream()
                    else Reply(status, retryAfter = connection.getHeaderFieldInt("Retry-After", 3))
                } catch (e: IOException) {
                    currentCoroutineContext().ensureActive()
                    throw if (e is Trouble) e else Trouble(Trouble.Kind.Offline)
                } catch (_: IllegalArgumentException) {
                    // A key with a line break or an accent in it cannot even be sent.
                    throw Trouble(Trouble.Kind.BadKey)
                }
            }
        } finally {
            hangUp.cancel()
        }
    }

    /** Puts the pieces together. An error can also come here, in the middle of a stream that began well. */
    private fun HttpURLConnection.readStream(): Reply {
        val text = StringBuilder()
        var ended = false
        inputStream.bufferedReader().useLines { lines ->
            for (line in lines) {
                val data = if (line.startsWith("data:")) line.substring(5).trim() else continue
                if (data == "[DONE]") {
                    ended = true
                    break
                }
                val piece = try {
                    JSONObject(data)
                } catch (_: JSONException) {
                    continue
                }
                piece.optJSONObject("error")?.let { return Reply(it.optInt("code", 502)) }
                val choice = piece.optJSONArray("choices")?.optJSONObject(0) ?: continue
                choice.optJSONObject("delta")?.text("content")?.let(text::append)
                when (choice.text("finish_reason")) {
                    null -> Unit
                    "error" -> return Reply(502)
                    "content_filter" -> return Reply(403)
                    else -> ended = true
                }
            }
        }
        if (!ended && text.isEmpty()) throw Trouble(Trouble.Kind.Offline)
        return Reply(200, text.toString())
    }

    private companion object {
        val ADDRESS = URL("https://openrouter.ai/api/v1/chat/completions")
    }
}

/** The JSON object inside what a model said, even with a fence or a few words around it. */
internal fun String.asObject(): JSONObject? {
    val from = indexOf('{')
    val to = lastIndexOf('}')
    if (from < 0 || to < from) return null
    return try {
        JSONObject(substring(from, to + 1))
    } catch (_: JSONException) {
        null
    }
}
