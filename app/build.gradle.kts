plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.vinijnq.diari"
    ndkVersion = "28.2.13676358"
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "com.vinijnq.diari"
        minSdk = 31
        targetSdk = 37
        ndk {
            // Ship and compile the native engine only for modern ARM64 Android devices.
            abiFilters.add("arm64-v8a")
        }
        externalNativeBuild {
            cmake {
                val cache = file(".tinyasr-cache")
                arguments.add("-DDIARI_TINYASR_CACHE=${cache.invariantSeparatorsPath}")
            }
        }
    }

    buildTypes {
        release {
            optimization {
                enable = true
            }
        }
        // A release has another signature, so the two must be different apps to live on one phone.
        debug {
            applicationIdSuffix = ".debug"
        }
    }

    // Unit tests run against the code that ships, which CI has already compiled.
    testBuildType = "release"

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            // Pictures of the screen are drawn by the hardware pipeline, which is the only one that runs the glass shader.
            all { it.systemProperty("robolectric.pixelCopyRenderMode", "hardware") }
        }
    }
}

// CI numbers each release. Read only when the build runs, so that a new number keeps the configuration cache.
val number = providers.environmentVariable("VERSION_CODE").orElse("1").map { it.toInt() }
androidComponents {
    onVariants { variant ->
        variant.outputs.forEach {
            it.versionCode = number
            it.versionName = number.map { n -> "0.1.$n" }
        }
    }
}

// No Material: check new dependencies with `./gradlew :app:dependencies`.
// ui-tooling is left out because it brings material3 with it.
dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.animation)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.activity.compose)
    // Only source capture and refractive glass; no Material integration modules.
    implementation(libs.haze.core)
    implementation(libs.haze.glass)

    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
}
