import java.util.Base64

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.naplanner.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.naplanner.app"
        minSdk = 29
        targetSdk = 34
        versionCode = 6
        versionName = "3.1.0"
        vectorDrawables { useSupportLibrary = true }
    }

    // Stable dev-distribution signing key. The keystore travels base64-encoded
    // in the repository (app/signing/naplanner-dev.jks.b64) and is materialized
    // here, so every build — local or CI — is signed with the SAME key. This is
    // what lets each new APK install directly over the previous one instead of
    // failing with "App not installed". It is a dev-distribution key only; a
    // Play Store release must use a separate, privately stored key.
    val devKeystore = file("$projectDir/signing/naplanner-dev.jks")
    if (!devKeystore.exists()) {
        val encoded = file("$projectDir/signing/naplanner-dev.jks.b64")
        if (encoded.exists()) {
            devKeystore.parentFile.mkdirs()
            devKeystore.writeBytes(Base64.getMimeDecoder().decode(encoded.readText().trim()))
        }
    }

    signingConfigs {
        if (devKeystore.exists()) {
            create("napdev") {
                storeFile = devKeystore
                storePassword = "napdev2026"
                keyAlias = "naplanner"
                keyPassword = "napdev2026"
            }
        }
    }

    buildTypes {
        debug {
            if (devKeystore.exists()) signingConfig = signingConfigs.getByName("napdev")
        }
        release {
            isMinifyEnabled = false
            if (devKeystore.exists()) signingConfig = signingConfigs.getByName("napdev")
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
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.kotlinx.coroutines.android)

    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)

    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
