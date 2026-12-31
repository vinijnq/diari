package com.vinijnq.diari.settings

import android.content.SharedPreferences
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.vinijnq.diari.ai.AiSettings
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException

/**
 * What he chose, kept for as long as the process lives. Used from the main thread.
 *
 * The key only exists sealed on disk. Open, it is in memory and in the requests to OpenRouter, nowhere else.
 */
@Stable
class Settings(
    private val saved: SharedPreferences,
    private val cache: File,
    private val vault: Vault = PhoneVault(),
    private val openRouter: OpenRouter = OpenRouter(),
) : AiSettings {

    override var apiKey: String? by mutableStateOf(saved.getString(KEY, null)?.let(vault::open))
        private set

    override var model: String? by mutableStateOf(saved.getString(MODEL, null))
        private set

    /** How the chosen model is called, to show it without the list. */
    var modelName: String? by mutableStateOf(saved.getString(MODEL_NAME, null))
        private set

    /** The last answer about the saved key. Null while there is none yet. */
    var check: KeyCheck? by mutableStateOf(null)
        private set

    /** Null until there is a list, from the last time or from now. */
    var models: List<Model>? by mutableStateOf(null)
        private set

    /** The key as it may be shown. */
    val keyHint: String? get() = apiKey?.let { "•••• " + it.takeLast(4) }

    /**
     * Asks OpenRouter first and only keeps a key that can be used. Without an answer it is kept all the same,
     * and asked about again the next time the settings open.
     */
    suspend fun saveKey(typed: String): KeyCheck {
        val key = typed.filterNot(Char::isWhitespace)
        // Anything outside plain letters cannot even be sent, let alone be a key.
        if (key.isEmpty() || key.any { it !in '!'..'~' }) return KeyCheck.Wrong
        val answer = openRouter.check(key)
        if (answer == KeyCheck.Wrong || answer == KeyCheck.Management) return answer
        val sealed = withContext(Dispatchers.IO) { vault.seal(key) } ?: return KeyCheck.NotKept
        saved.edit { putString(KEY, sealed) }
        apiKey = key
        check = answer
        return answer
    }

    fun removeKey() {
        saved.edit { remove(KEY) }
        apiKey = null
        check = null
    }

    suspend fun checkAgain() {
        val key = apiKey ?: return
        val answer = openRouter.check(key)
        // He may have changed it in the meantime.
        if (key == apiKey) check = answer
    }

    fun choose(chosen: Model) {
        model = chosen.id
        modelName = chosen.name
        saved.edit { putString(MODEL, chosen.id).putString(MODEL_NAME, chosen.name) }
    }

    /** Shows the last list at once and then the one of today. False when only the last one could be had. */
    suspend fun loadModels(): Boolean {
        if (models == null) models = parsed { cache.readText() }
        val fresh = parsed { openRouter.models().also(::keep) }
        if (fresh != null) models = fresh
        return fresh != null
    }

    /** Only to have something to show next time, so it may fail in silence. */
    private fun keep(answer: String) {
        try {
            cache.writeText(answer)
        } catch (_: IOException) {
        }
    }

    private suspend fun parsed(read: suspend () -> String): List<Model>? = withContext(Dispatchers.IO) {
        try {
            Model.parse(read()).ifEmpty { null }
        } catch (_: IOException) {
            null
        } catch (_: JSONException) {
            null
        }
    }

    private companion object {
        const val KEY = "chave"
        const val MODEL = "modelo"
        const val MODEL_NAME = "modelo-nome"
    }
}
