package com.vinijnq.diari.settings

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

/** What OpenRouter says about a key. */
sealed interface KeyCheck {
    /** [left] is what the key itself may still spend. Null when he set no limit on it. */
    data class Works(val left: Double?) : KeyCheck

    /** Right key, but nobody ever bought credit on that account: only free models answer. */
    data object FreeOnly : KeyCheck

    /** Right key, but its spending limit is used up. */
    data object Spent : KeyCheck

    data object Wrong : KeyCheck

    /** A key that manages other keys and cannot talk to a model. */
    data object Management : KeyCheck

    /** Right key, but the phone could not keep it. */
    data object NotKept : KeyCheck

    /** No answer, so nothing is known about the key. */
    data object NoAnswer : KeyCheck
}

/**
 * The two questions the settings ask OpenRouter. Nothing he writes goes through here.
 *
 * [get] answers with the status and the body, and only exists to be replaced in tests.
 */
class OpenRouter(private val get: (path: String, key: String?) -> Pair<Int, String> = ::overTheNetwork) {

    @Throws(IOException::class)
    suspend fun models(): String = withContext(Dispatchers.IO) {
        val (status, body) = get("models?sort=most-popular", null)
        if (status != 200) throw IOException("OpenRouter answered $status")
        body
    }

    suspend fun check(key: String): KeyCheck = withContext(Dispatchers.IO) {
        try {
            val (status, body) = get("key", key)
            when (status) {
                200 -> read(JSONObject(body).getJSONObject("data"))
                401 -> KeyCheck.Wrong
                else -> KeyCheck.NoAnswer
            }
        } catch (_: IOException) {
            KeyCheck.NoAnswer
        } catch (_: JSONException) {
            KeyCheck.NoAnswer
        }
    }

    private fun read(key: JSONObject): KeyCheck {
        val left = listOfNotNull(
            key.number("limit_remaining"),
            key.optJSONObject("effective_budget")?.number("remaining_usd"),
        ).minOrNull()
        return when {
            key.optBoolean("is_management_key") -> KeyCheck.Management
            left != null && left <= 0 -> KeyCheck.Spent
            key.optBoolean("is_free_tier") -> KeyCheck.FreeOnly
            else -> KeyCheck.Works(left)
        }
    }

    private fun JSONObject.number(name: String): Double? = if (isNull(name)) null else optDouble(name).takeIf { it.isFinite() }
}

private fun overTheNetwork(path: String, key: String?): Pair<Int, String> {
    val connection = URL("https://openrouter.ai/api/v1/$path").openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 10_000
        connection.readTimeout = 20_000
        // The key never follows a redirect to somewhere else.
        connection.instanceFollowRedirects = false
        // Left alone, Android would send the phone's model.
        connection.setRequestProperty("User-Agent", "diari")
        if (key != null) connection.setRequestProperty("Authorization", "Bearer $key")
        val status = connection.responseCode
        val body = (if (status < 400) connection.inputStream else connection.errorStream)
            ?.use { it.readBytes().decodeToString() }.orEmpty()
        return status to body
    } finally {
        connection.disconnect()
    }
}
