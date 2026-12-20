plugins {
    alias(libs.plugins.android.application)
    // AGP 9 compiles Kotlin by itself; only the Compose compiler plugin is added.
    alias(libs.plugins.kotlin.compose)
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
        versionCode = 1
        versionName = "0.1.0"
    }

    buildTypes {
        debug {
            // Test builds install next to the real app and never touch its data.
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-dev"
            resValue("string", "app_name", "记账 Dev")
        }
        release {
            isMinifyEnabled = false
            resValue("string", "app_name", "记账")
            // Release signing is added later; the keystore never goes into git.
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
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
}
