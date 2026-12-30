package com.vinijnq.diari.ai

/** What the AI needs to run. Null until he fills it in on the settings screen. */
interface AiSettings {
    val apiKey: String?
    val model: String?
}
