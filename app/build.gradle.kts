import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.google.services)
}

android {
    namespace = "dev.sushnt.splurge"
    compileSdk = 35

    defaultConfig {
        applicationId = "dev.sushnt.splurge"
        minSdk = 26
        targetSdk = 35
        versionCode = 1 // release builds override this, see androidComponents below
        versionName = "1.0"
    }

    // Release signing: reads keystore.properties in the project folder (kept out of git).
    val keyProps = Properties().apply {
        val f = rootProject.file("keystore.properties")
        if (f.exists()) f.inputStream().use { load(it) }
    }
    signingConfigs {
        if (keyProps.getProperty("storeFile") != null) {
            create("release") {
                storeFile = rootProject.file(keyProps.getProperty("storeFile"))
                storePassword = keyProps.getProperty("storePassword")
                keyAlias = keyProps.getProperty("keyAlias")
                keyPassword = keyProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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

// Every release build gets a new, higher version automatically, so `adb install -r` and
// friends' updates always go through. Debug builds stay at 1 so they rebuild quickly.
// versionCode = minutes since 1 Jan 2026 (always goes up); versionName shows when it was built.
val buildMinute = ((System.currentTimeMillis() - 1_767_225_600_000L) / 60_000L).toInt()
val buildStamp: String = ZonedDateTime.now(ZoneId.of("Asia/Kolkata"))
    .format(DateTimeFormatter.ofPattern("d MMM HH:mm", Locale.ENGLISH))

androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        variant.outputs.forEach { output ->
            output.versionCode.set(buildMinute)
            output.versionName.set("1.0 · $buildStamp")
        }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.animation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // Sign-in: Firebase Auth, plus Credential Manager for the Google account picker
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    // Cloud backup
    implementation(libs.firebase.firestore)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services)
    implementation(libs.googleid)

    // App lock: the phone's own fingerprint / screen-lock prompt
    implementation(libs.androidx.biometric)
    // Suggestions: a daily background check
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.appcompat)

    // Home-screen widgets
    implementation(libs.androidx.glance.appwidget)

    testImplementation(libs.junit)
}
