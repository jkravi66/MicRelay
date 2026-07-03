plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.micrelay.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.micrelay.app"
        minSdk = 26
        targetSdk = 34
        // --- VERSIONING ---
        // versionCode: a plain integer that must strictly increase on every
        // release you intend to install over an existing copy. Android uses
        // ONLY this number to decide "is this an update?" - if it's not
        // higher than what's installed, `adb install -r` / Play Store both
        // reject it with INSTALL_FAILED_VERSION_DOWNGRADE.
        versionCode = 4
        // versionName: the human-readable label shown in Settings > Apps.
        // Bump this to match versionCode however you like (semantic
        // versioning is a reasonable default: major.minor.patch).
        versionName = "1.2.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }

    kotlinOptions {
        jvmTarget = "1.8"
    }

    buildFeatures {
        compose = true
    }

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.14"
    }

    // Rename every output APK to include the version, e.g.
    // MicRelay-v1.1.0(2)-debug.apk, so old builds on your laptop or phone
    // are never ambiguous about which code they contain.
    applicationVariants.all {
        val variant = this
        variant.outputs
            .map { it as com.android.build.gradle.internal.api.BaseVariantOutputImpl }
            .forEach { output ->
                output.outputFileName =
                    "MicRelay-v${variant.versionName}(${variant.versionCode})-${variant.buildType.name}.apk"
            }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.2")
    implementation("androidx.activity:activity-compose:1.9.0")

    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    testImplementation("junit:junit:4.13.2")
}
