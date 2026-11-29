plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Version from the newest git tag (vMAJOR.MINOR.PATCH), so a release always installs over an older one.
val release = (System.getenv("PARAWATCH_VERSION")?.takeIf { it.isNotBlank() }
    ?: providers.exec {
        commandLine("git", "describe", "--tags", "--abbrev=0", "--match", "v*")
        isIgnoreExitValue = true
    }.standardOutput.asText.get().trim().ifEmpty { "v0.1.0" }).removePrefix("v")
val parts = release.split(".").map { it.toIntOrNull() ?: 0 } + listOf(0, 0)

// The fixed signing key (see wear/setup_signing.ps1): from GitHub's secrets, or from this PC. Without it, the debug key.
val signingDir = File(System.getProperty("user.home"), "AndroidTools/parawatch-signing")
val keyFile = System.getenv("PARAWATCH_KEYSTORE")?.takeIf { it.isNotBlank() }?.let(::File)
    ?: File(signingDir, "parawatch.p12")
val keyPass = System.getenv("PARAWATCH_KEY_PASSWORD")?.takeIf { it.isNotBlank() }
    ?: File(signingDir, "password.txt").takeIf { it.exists() }?.readText()?.trim()

android {
    namespace = "com.paravario.parawatch"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "com.paravario.parawatch"
        minSdk = 33
        targetSdk = 36          // Wear OS 6, as on the Galaxy Watch5 Pro
        versionCode = maxOf(1, parts[0] * 10000 + parts[1] * 100 + parts[2])
        versionName = release
    }
    signingConfigs {
        if (keyFile.exists() && keyPass != null) create("parawatch") {
            storeFile = keyFile
            storePassword = keyPass
            keyAlias = System.getenv("PARAWATCH_KEY_ALIAS") ?: "parawatch"
            keyPassword = keyPass
        }
    }
    buildTypes {
        release { signingConfig = signingConfigs.findByName("parawatch") ?: signingConfigs.getByName("debug") }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
}

dependencies {
    implementation(project(":core"))
    implementation(platform("androidx.compose:compose-bom:2026.11.01"))
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.wear.compose:compose-material:1.7.2")
    implementation("androidx.wear.compose:compose-foundation:1.7.2")
    implementation("androidx.wear:wear-ongoing:1.1.0")
    implementation("androidx.core:core-ktx:1.19.1")
}
