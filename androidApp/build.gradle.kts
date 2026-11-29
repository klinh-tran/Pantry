import java.util.Properties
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

/**
 * Release signing. The key file, alias and passwords come from local.properties (untracked) or
 * environment variables, never from a tracked file:
 *   pantry.release.storeFile / PANTRY_RELEASE_STORE_FILE   (path to the .jks, OUTSIDE the project folder)
 *   pantry.release.storePassword / PANTRY_RELEASE_STORE_PASSWORD
 *   pantry.release.keyAlias / PANTRY_RELEASE_KEY_ALIAS
 *   pantry.release.keyPassword / PANTRY_RELEASE_KEY_PASSWORD
 * Debug builds, tests and lint don't need them; packaging a release fails with a clear message if
 * any is missing, the file doesn't exist, or it sits inside the project (where git could pick it up).
 */
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.isFile) f.inputStream().use { load(it) }
}
fun releaseSetting(prop: String, env: String): String? =
    (localProps.getProperty(prop) ?: providers.environmentVariable(env).orNull)?.trim()?.takeIf { it.isNotEmpty() }

val releaseStoreFile = releaseSetting("pantry.release.storeFile", "PANTRY_RELEASE_STORE_FILE")
val releaseStorePassword = releaseSetting("pantry.release.storePassword", "PANTRY_RELEASE_STORE_PASSWORD")
val releaseKeyAlias = releaseSetting("pantry.release.keyAlias", "PANTRY_RELEASE_KEY_ALIAS")
val releaseKeyPassword = releaseSetting("pantry.release.keyPassword", "PANTRY_RELEASE_KEY_PASSWORD")

/** Why the release can't be signed, or null when everything is in place. */
val releaseSigningProblem: String? = run {
    val missing = listOfNotNull(
        "pantry.release.storeFile (or PANTRY_RELEASE_STORE_FILE)".takeIf { releaseStoreFile == null },
        "pantry.release.storePassword (or PANTRY_RELEASE_STORE_PASSWORD)".takeIf { releaseStorePassword == null },
        "pantry.release.keyAlias (or PANTRY_RELEASE_KEY_ALIAS)".takeIf { releaseKeyAlias == null },
        "pantry.release.keyPassword (or PANTRY_RELEASE_KEY_PASSWORD)".takeIf { releaseKeyPassword == null },
    )
    val store = releaseStoreFile?.let { File(it).absoluteFile.normalize() }
    val project = rootProject.projectDir.absoluteFile.normalize()
    when {
        missing.isNotEmpty() -> "Release signing is not set up. Missing: " + missing.joinToString(", ") +
            ". Add them to local.properties (untracked) or set the environment variables."
        !store!!.isFile -> "Release key file not found: pantry.release.storeFile points to a file that doesn't exist."
        store.toPath().startsWith(project.toPath()) ->
            "The release key file is inside the project folder. Move it outside the project (for example to your user folder) so it can never be committed."
        else -> null
    }
}

android {
    namespace = "app.mypantry.fridge"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "app.mypantry.fridge"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = commitCount
        versionName = "2.1.10"
    }
    signingConfigs {
        create("release") {
            if (releaseSigningProblem == null) {
                storeFile = File(releaseStoreFile!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    buildTypes {
        debug {
            // Installs next to the release app (own data, photos and settings), named "Pantry (debug)".
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            // Signed with your own key (see releaseSigningProblem). -PunsignedRelease builds it
            // unsigned, only to check what R8 did; that APK can't be installed.
            // Without the key set up, packageRelease stops with the reason (see the end of this file).
            if (releaseSigningProblem == null) signingConfig = signingConfigs.getByName("release")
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
// Packaging a release without the key set up stops here with the reason (debug, tests and lint never get here).
val unsignedRelease = providers.gradleProperty("unsignedRelease").isPresent
tasks.matching { it.name == "packageRelease" || it.name == "packageReleaseBundle" || it.name == "signReleaseBundle" }.configureEach {
    val problem = if (unsignedRelease) null else releaseSigningProblem
    doFirst { if (problem != null) throw GradleException(problem) }
}
