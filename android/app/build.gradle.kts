plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val keystore: String? = System.getenv("POCKETLAUNCHER_KEYSTORE")

/** Un seul numéro de version pour Windows et Android : celui de src-tauri/Cargo.toml. */
val release = Regex("(?m)^version = \"(\\d+)\\.(\\d+)\\.(\\d+)\"")
    .find(rootDir.resolveSibling("src-tauri/Cargo.toml").readText())!!.groupValues.drop(1).map { it.toInt() }

android {
    namespace = "app.pocket.launcher"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig {
        applicationId = "app.pocket.launcher"
        minSdk = 26
        targetSdk = 36
        versionCode = release[0] * 1_000_000 + release[1] * 1_000 + release[2]
        versionName = release.joinToString(".")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    signingConfigs {
        if (keystore != null) create("release") {
            storeFile = file(keystore)
            storePassword = System.getenv("POCKETLAUNCHER_KEYSTORE_PASSWORD")
            keyAlias = "pocketlauncher"
            keyPassword = storePassword
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            // Sans clé fournie, l'APK reste installable, mais non remplaçable par une version signée.
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }
    buildFeatures { compose = true; buildConfig = true }
    androidResources { localeFilters += "fr" }
    packaging { resources.excludes += listOf("META-INF/**", "kotlin/**", "DebugProbesKt.bin") }
    testOptions { unitTests.isIncludeAndroidResources = true }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
}
