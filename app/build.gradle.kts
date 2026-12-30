plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

fun isFlagEnabled(name: String): Boolean {
    val raw = providers.gradleProperty(name).orNull ?: return false
    return raw.isBlank() || raw.equals("true", ignoreCase = true) || raw == "1"
}

val arm64Only = isFlagEnabled("arm64Only")
val devInstall = isFlagEnabled("devInstall")

android {
    namespace = "com.phoesai.waifuagent"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.phoesai.waifuagent"
        minSdk = 28
        targetSdk = 35
        versionCode = 1
        versionName = "0.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    buildTypes {
        getByName("debug") {
            if (devInstall) {
                applicationIdSuffix = ".dev"
                versionNameSuffix = "-dev"
            }
            if (arm64Only) {
                ndk {
                    abiFilters.clear()
                    abiFilters.add("arm64-v8a")
                }
            }
        }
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

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    // Shared pure-Kotlin core module
    implementation(project(":core"))

    // Core AndroidX
    implementation(libs.core.ktx)
    implementation(libs.lifecycle.runtime.ktx)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.activity.compose)

    // Jetpack Compose (versions managed by the Compose BOM)
    implementation(platform(libs.compose.bom))
    implementation(libs.ui)
    implementation(libs.ui.graphics)
    implementation(libs.ui.tooling.preview)
    implementation(libs.material3)
    implementation(libs.material.icons.extended)

    // Room SQLite (offline-first memory base)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    // Compose tooling (debug only)
    debugImplementation(libs.ui.tooling)

    // Unit testing
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.8.1")
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}
