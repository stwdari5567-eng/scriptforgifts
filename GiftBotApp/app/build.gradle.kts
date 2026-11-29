plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.giftbot.frostborn"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.giftbot.frostborn"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }   // телефон + эмулятор
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation("org.opencv:opencv:4.9.0")
    implementation("androidx.core:core-ktx:1.12.0")
}
