import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_11
    }
}
dependencies {
    implementation(project(":shared"))

    implementation(libs.androidx.activity.compose)

    implementation(libs.compose.uiToolingPreview)
    debugImplementation(libs.compose.uiTooling)

    constraints {
        implementation(libs.guava) { because("GHSA-xxph-c9ww-hj94 in guava 33.3.1 (via CameraX → media3)") }
    }
}

/**
 * versionCode = number of commits on this branch, so every new commit installs over the last one
 * (Android refuses a lower code, and an older app over newer data would otherwise crash).
 * 1 when git isn't available (e.g. a source zip). Don't rewrite published history: the count must only grow.
 */
val commitCount: Int = runCatching {
    providers.exec {
        commandLine("git", "rev-list", "--count", "HEAD")
        isIgnoreExitValue = true
    }.standardOutput.asText.get().trim().toInt()
}.getOrDefault(1).coerceAtLeast(1)

android {
    namespace = "app.mypantry.fridge"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "app.mypantry.fridge"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = commitCount
        versionName = "1.0 ($commitCount)"
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    buildTypes {
        release {
            // R8: shrink, optimise and obfuscate code, then drop unused resources. Libraries ship their
            // own keep rules (ML Kit, CameraX, SQLDelight, kotlinx-serialization, Coil, OkHttp); ours
            // are in proguard-rules.pro.
            isMinifyEnabled = true
            isShrinkResources = true
            // All three phones are arm64; debug keeps every ABI so emulators still work.
            ndk { abiFilters += "arm64-v8a" }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
    lint {
        // Release is arm64-only on purpose (all target phones are arm64; ~60 MB smaller). Not a ChromeOS app.
        disable += "ChromeOsAbiSupport"
    }
}