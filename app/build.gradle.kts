plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "io.flixora.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "io.flixora.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 8
        versionName = "2.0.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.icons.extended)
    implementation(libs.activity.compose)
    implementation(libs.navigation.compose)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.exoplayer.dash)
    implementation(libs.androidx.webkit)
    implementation(libs.media3.ui)
    implementation(libs.coil.compose)
    debugImplementation(libs.compose.ui.tooling)
    testImplementation(libs.junit)
}

// Backend base URL is injected at build time; it is NOT a secret. The TMDB and
// Wyzie credentials live only in Cloudflare Worker secrets, never in the APK.
val backendUrl: String = (project.findProperty("FLIXORA_BACKEND_URL") as String?)
    ?: System.getenv("FLIXORA_BACKEND_URL")
    ?: ""
androidComponents {
    onVariants { variant ->
        variant.buildConfigFields?.put(
            "BACKEND_BASE_URL",
            com.android.build.api.variant.BuildConfigField(
                "String",
                "\"$backendUrl\"",
                "Cloudflare Worker base URL",
            ),
        )
    }
}
