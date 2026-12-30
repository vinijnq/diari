package com.vinijnq.diari.settings

import java.io.IOException

/** Robolectric has no secure hardware to keep a key in. */
class FakeVault : Vault {
    override fun seal(secret: String): String = secret.reversed()
    override fun open(sealed: String): String = sealed.reversed()
}

/** Answers like OpenRouter would. The keys, models and prices are made up. */
class FakeNetwork {
    var online = true
    var key: Pair<Int, String> = 200 to keyAnswer()
    var asked = mutableListOf<Pair<String, String?>>()

    val openRouter = OpenRouter { path, key ->
        asked += path to key
        if (!online) throw IOException("offline")
        if (path == "key") this.key else 200 to MODELS
    }

    companion object {
        const val KEY = "sk-or-v1-inventada3f9a"

        fun keyAnswer(left: String = "null", free: Boolean = false, management: Boolean = false, budget: String = "null") =
            """{"data":{"label":"sk","limit":$left,"limit_remaining":$left,"is_free_tier":$free,"is_management_key":$management,"effective_budget":$budget}}"""

        private fun model(
            id: String, name: String, reads: String, writes: String, context: Int, mind: Double? = null,
            leaves: String? = null, gives: String = "text", endpoint: String = "/api/v1/chat/completions",
        ) = """{"id":"$id","name":"$name","context_length":$context,
            "pricing":{"prompt":"$reads","completion":"$writes"},
            "architecture":{"output_modalities":["$gives"]},"endpoints":["$endpoint"],
            "expiration_date":${leaves?.let { "\"$it\"" }}
            ${mind?.let { ""","benchmarks":{"artificial_analysis":{"intelligence_index":$it},"design_arena":[]}""" }.orEmpty()}}"""

        val MODELS = listOf(
            model("lagoa/garca-4", "Lagoa: Garça 4", "0.000003", "0.000015", 1_048_576, 61.3),
            model("lagoa/garca-4-mini", "Lagoa: Garça 4 Mini", "0.00000025", "0.0000015", 400_000, 44.8),
            model("serra/pedra", "Serra: Pedra 70B", "0.000000075", "0.0000003", 131_072, 38.0, leaves = "2099-01-12"),
            model("serra/pedra:free", "Serra: Pedra 70B (grátis)", "0", "0", 131_072, 38.0),
            model("casa/auto", "Escolha automática", "-1", "-1", 2_000_000),
            model("serra/velha", "Serra: Velha", "0", "0", 8_000, leaves = "2020-01-01"),
            model("serra/pincel", "Serra: Pincel", "0", "0", 8_000, gives = "image"),
            model("serra/busca", "Serra: Busca", "0", "0", 8_000, endpoint = "/api/v1/embeddings"),
        ).joinToString(",", """{"data":[""", "]}")
    }
}
