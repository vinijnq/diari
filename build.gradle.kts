plugins {
    alias(libs.plugins.android.application) apply false
    // Also sets the Kotlin version: AGP compiles Kotlin itself and aligns to this plugin.
    alias(libs.plugins.kotlin.compose) apply false
}
