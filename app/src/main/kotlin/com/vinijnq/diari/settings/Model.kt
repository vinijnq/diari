package com.vinijnq.diari.settings

import java.math.BigDecimal
import java.math.MathContext
import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

/** A model as OpenRouter lists it. Prices are dollars per million tokens, null when they vary. */
data class Model(
    val id: String,
    val name: String,
    val maker: String,
    val context: Int?,
    val reads: Double?,
    val writes: Double?,
    /** Artificial Analysis' intelligence index, for the models that have one. */
    val intelligence: Double?,
    /** When OpenRouter plans to take it down. */
    val leaves: LocalDate?,
) {
    val isFree: Boolean get() = reads == 0.0 && writes == 0.0

    fun matches(words: List<String>): Boolean {
        val all = "$name $maker $id".lowercase()
        return words.all { it in all }
    }

    companion object {
        private const val CHAT = "/api/v1/chat/completions"

        /** The models that can hold a written conversation, in the order OpenRouter gave them. */
        fun parse(answer: String, today: LocalDate = LocalDate.now()): List<Model> {
            val data = JSONObject(answer).getJSONArray("data")
            return (0 until data.length()).mapNotNull { one(data.getJSONObject(it), today) }
        }

        private fun one(json: JSONObject, today: LocalDate): Model? {
            val id = json.text("id") ?: return null
            val endpoints = json.optJSONArray("endpoints")
            if (endpoints != null && CHAT !in endpoints.texts()) return null
            val gives = json.optJSONObject("architecture")?.optJSONArray("output_modalities")
            if (gives != null && "text" !in gives.texts()) return null
            val leaves = json.text("expiration_date")?.take(10)?.let(::dateOf)
            if (leaves != null && leaves < today) return null

            val fullName = json.text("name") ?: id
            val pricing = json.optJSONObject("pricing")
            return Model(
                id = id,
                // "Maker: Model" is how most of them come.
                name = fullName.substringAfter(": "),
                maker = if (": " in fullName) fullName.substringBefore(": ") else id.substringBefore('/').removePrefix("~"),
                context = json.optInt("context_length").takeIf { it > 0 },
                reads = pricing?.perMillion("prompt"),
                writes = pricing?.perMillion("completion"),
                intelligence = json.optJSONObject("benchmarks")?.optJSONObject("artificial_analysis")
                    ?.optDouble("intelligence_index")?.takeIf { it.isFinite() && it > 0 },
                leaves = leaves,
            )
        }

        private fun dateOf(text: String): LocalDate? = try {
            LocalDate.parse(text)
        } catch (_: DateTimeParseException) {
            null
        }

        /** Below zero is how a price that depends on where the request goes is told. */
        private fun JSONObject.perMillion(name: String): Double? =
            text(name)?.toBigDecimalOrNull()?.takeIf { it.signum() >= 0 }
                ?.multiply(BigDecimal(1_000_000))?.toDouble()

        private fun JSONArray.texts(): List<String> = (0 until length()).map { optString(it) }
    }
}

/** The platform's own optString answers "null", the word, for a null. */
internal fun JSONObject.text(name: String): String? = if (isNull(name)) null else optString(name).ifEmpty { null }

private val BRAZIL = Locale.forLanguageTag("pt-BR")

/** Small prices keep the digits that tell them apart: 0,075 and not 0,08. */
fun dollars(amount: Double): String {
    val short = when {
        amount == 0.0 -> "0"
        amount >= 1 -> String.format(BRAZIL, "%.2f", amount).removeSuffix(",00")
        else -> BigDecimal(amount).round(MathContext(2)).stripTrailingZeros().toPlainString().replace('.', ',')
            .let { if (it.substringAfter(',').length == 1) it + "0" else it }
    }
    return "US$ $short"
}

/** 200000 is "200 mil tokens" and 1048576 is "1 milhão de tokens": the exact number helps nobody choose. */
fun tokens(count: Int): String = when {
    count >= 1_000_000 -> {
        val millions = String.format(BRAZIL, "%.1f", Math.floor(count / 100_000.0) / 10).removeSuffix(",0")
        if (count < 2_000_000) "$millions milhão de tokens" else "$millions milhões de tokens"
    }
    count >= 1_000 -> "${count / 1000} mil tokens"
    else -> "$count tokens"
}

val Model.priceLine: String
    get() = when {
        isFree -> "Grátis"
        reads == null || writes == null -> "Preço varia"
        else -> "${dollars(reads)} lendo, ${dollars(writes)} escrevendo"
    }
