plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.onegamebooster"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.onegamebooster"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "1.1.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    // Bundled on-device ML Kit object detection model; no cloud inference required.
    implementation("com.google.mlkit:object-detection:17.0.2")
}
