import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.google.services)
}

val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

fun resolveConfig(name: String, defaultValue: String): String {
    val fromGradleProp = project.findProperty(name)?.toString()?.trim()
    if (!fromGradleProp.isNullOrEmpty()) return fromGradleProp
    val fromLocalProps = localProps.getProperty(name)?.trim()
    if (!fromLocalProps.isNullOrEmpty()) return fromLocalProps
    return defaultValue
}

val spriteUrl = resolveConfig("SPRITE_URL", "http://10.0.2.2:8080")
val cloudModelName = resolveConfig("CLOUD_MODEL_NAME", "gemini-3.8-flash")
val hearthKey = resolveConfig("HEARTH_KEY", "")

android {
    namespace = "com.frankzhu.hearthhybrid"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.frankzhu.hearthhybrid"
        minSdk = 31
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "SPRITE_URL", "\"$spriteUrl\"")
        buildConfigField("String", "CLOUD_MODEL_NAME", "\"$cloudModelName\"")
        buildConfigField("String", "HEARTH_KEY", "\"$hearthKey\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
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

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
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
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.kotlinx.serialization.json)

    // Firebase AI Logic (hybrid cloud + Gemini Nano on-device)
    implementation(libs.firebase.ai)
    implementation(libs.firebase.ai.ondevice)
    implementation(libs.guava)
    implementation(libs.reactive.streams)

    // Firebase App Check: Debug provider in debug builds, Play Integrity in release builds.
    debugImplementation(libs.firebase.appcheck.debug)
    releaseImplementation(libs.firebase.appcheck.playintegrity)

    // Pure-Kotlin JVM unit tests (router + redaction shared JSON test vectors)
    testImplementation(libs.junit)
    testImplementation(libs.org.json)
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}
