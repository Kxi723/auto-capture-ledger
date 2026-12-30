plugins {
    alias(libs.plugins.android.application)
    // AGP 9 compiles Kotlin by itself; only the Compose compiler plugin is added.
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
    alias(libs.plugins.roborazzi)
}

android {
    namespace = "com.itskxi.money"
    compileSdk = 37
    buildToolsVersion = "36.0.0"

    defaultConfig {
        // Permanent app identity. Change it only before real data is stored.
        applicationId = "com.itskxi.money"
        minSdk = 31
        targetSdk = 37
        versionCode = 19
        versionName = "1.10.0"
        // The text recognition library is large; the owner's phone needs only this kind.
        ndk { abiFilters += "arm64-v8a" }
    }

    buildTypes {
        debug {
            // Test builds install next to the real app and never touch its data.
            applicationIdSuffix = ".dev"
            // The owner uses this build every day, and a debuggable one draws far more slowly. Turn it on only to debug.
            isDebuggable = false
            versionNameSuffix = "-dev"
            resValue("string", "app_name", "Kept Dev")
        }
        release {
            isMinifyEnabled = false
            // Chosen by the owner on 2026-12-26. The package name stays, or the phone would take it for another app.
            resValue("string", "app_name", "Kept")
            // Built unsigned; tools/build-release.ps1 signs it, so Gradle never sees the key or password.
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        // Needed for the per-build-type app_name above; AGP 9 turns it off by default.
        resValues = true
    }

    testOptions {
        unitTests {
            // Robolectric and Roborazzi need the merged resources.
            isIncludeAndroidResources = true
            all { test ->
                // Robolectric loads its native graphics library; allow it without JVM warnings.
                test.jvmArgs("--enable-native-access=ALL-UNNAMED")
                // Test classes share nothing, so run them in a few processes at once.
                test.maxParallelForks = (Runtime.getRuntime().availableProcessors() / 4).coerceIn(1, 4)
            }
        }
    }
}

room {
    // Schema history is committed so future migrations can be verified.
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    // Bundled model: the time on a receipt is read on the phone, without a network.
    implementation(libs.mlkit.text.recognition)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.play.services.auth)
    implementation(libs.androidx.work.runtime.ktx)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
    testImplementation(libs.androidx.work.testing)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core.ktx)
    testImplementation(libs.androidx.test.ext.junit.ktx)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
}
