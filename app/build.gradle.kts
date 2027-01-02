plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt.android)
}

android {
    namespace = "com.phoneagent.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.phoneagent.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 38
        versionName = "6.5.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        val includeAllAbis = providers.gradleProperty("includeAllAbis").orNull?.toBoolean() == true
        if (!includeAllAbis) {
            ndk {
                abiFilters += listOf("arm64-v8a")
            }
        }
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }

    signingConfigs {
        val ksPath = providers.environmentVariable("PHONEAGENT_KEYSTORE_PATH").orNull
        val ksPassword = providers.environmentVariable("PHONEAGENT_KEYSTORE_PASSWORD").orNull
        val ksAlias = providers.environmentVariable("PHONEAGENT_KEY_ALIAS").orNull
        val ksKeyPassword = providers.environmentVariable("PHONEAGENT_KEY_PASSWORD").orNull
        if (!ksPath.isNullOrBlank() && !ksPassword.isNullOrBlank() &&
            !ksAlias.isNullOrBlank() && !ksKeyPassword.isNullOrBlank() && file(ksPath).exists()
        ) {
            create("release") {
                storeFile = file(ksPath)
                storePassword = ksPassword
                keyAlias = ksAlias
                keyPassword = ksKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.findByName("release")
                ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            isReturnDefaultValues = true
        }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    // Compose BOM
    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)

    // Coroutines & Serialization
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    // Networking (Cloud API: Gemini & OpenAI-compatible)
    implementation(libs.okhttp)

    // Local SLM (MediaPipe LLM Inference / LiteRT-LM)
    implementation(libs.mediapipe.tasks.genai)

    // Hilt DI
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)

    // Room DB
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // Legacy EncryptedSharedPreferences (one-time migration support)
    implementation(libs.androidx.security.crypto)

    // WorkManager (scheduled workflows & reminders)
    implementation(libs.androidx.work.runtime.ktx)

    // Unit & Robolectric UI Testing
    testImplementation(composeBom)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.mockk)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.test.core.ktx)
    testImplementation(libs.androidx.work.testing)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
