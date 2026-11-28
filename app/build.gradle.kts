import java.util.Properties

// Store (Bazaar) signing: a private key kept OUTSIDE the repo (../pro-key/release.properties, or the file named by
// the SHAKHEGAV_SIGNING environment variable). Without it (e.g. on GitHub) release builds use the debug key.
val releaseProps = Properties().apply {
    val f = System.getenv("SHAKHEGAV_SIGNING")?.let { file(it) } ?: rootProject.file("../pro-key/release.properties")
    if (f.exists()) { f.inputStream().use { load(it) }; setProperty("dir", f.parentFile.absolutePath) }
}

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.rez.notif"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.rez.notif"
        // Glass blur needs Android 12+; the target phone (S25 Ultra) runs Android 15+.
        minSdk = 31
        targetSdk = 35
        // CI passes its run number so each build has a higher version.
        // +1000: builds made on the PC for testing used numbers up to 56; GitHub builds must always be higher so they install over them.
        versionCode = 1000 + (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionName = "3.1." + (System.getenv("GITHUB_RUN_NUMBER") ?: "0")
        // Only the S25 Ultra's CPU type: keeps the encrypted-database library small.
        ndk { abiFilters += "arm64-v8a" }
    }

    // One fixed debug key in the repo, so every new build installs over the old one
    // (no uninstall, no lost data). Personal app only; this key is not secret.
    signingConfigs {
        if (releaseProps.getProperty("storeFile") != null) create("store") {
            storeFile = file(releaseProps.getProperty("dir") + "/" + releaseProps.getProperty("storeFile"))
            storePassword = releaseProps.getProperty("storePassword")
            keyAlias = releaseProps.getProperty("keyAlias")
            keyPassword = releaseProps.getProperty("keyPassword")
        }
        getByName("debug") {
            storeFile = file("notif-debug.jks")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // The store key when it is on this computer, else the debug key.
            signingConfig = signingConfigs.findByName("store") ?: signingConfigs.getByName("debug")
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
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.sqlcipher)
    implementation(libs.androidx.sqlite)
    implementation(libs.tesseract)
    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation(libs.junit)
}
