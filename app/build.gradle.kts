plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
    namespace = "de.jogy.tv"
    compileSdk = 35
    defaultConfig {
        applicationId = "de.jogy.tv"
        minSdk = 23
        targetSdk = 35
        versionCode = 11
        versionName = "0.2.0"
        ndk { abiFilters += listOf("armeabi-v7a", "arm64-v8a") }
    }
    splits { abi { isEnable = true; reset(); include("armeabi-v7a", "arm64-v8a"); isUniversalApk = false } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    buildTypes { release { isMinifyEnabled = false } }
}
dependencies { implementation("org.videolan.android:libvlc-all:3.6.2"); implementation("com.google.zxing:core:3.5.3"); implementation("com.google.code.gson:gson:2.10"); testImplementation("junit:junit:4.13.2") }
