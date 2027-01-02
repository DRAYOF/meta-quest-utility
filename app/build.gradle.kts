plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "app.questbattery"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig {
        applicationId = "app.questbattery"
        minSdk = 32
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }
    buildTypes {
        // Signed with this computer's own debug key: fine for installing by hand, not for a store.
        release { signingConfig = signingConfigs.getByName("debug") }
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    // Meta's library also carries native code for 3D apps. Only its plain Java part is used here.
    packaging { jniLibs { excludes += listOf("**/libMetaSpatial*.so", "**/libOVRMetricsTool.so", "**/libthird-party_*.so") } }
}

dependencies {
    // Without the rest of Meta's 3D toolkit, which it lists but this part does not need.
    implementation(libs.meta.ovrmetrics) { isTransitive = false }
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.core)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    testImplementation(libs.junit)
}
