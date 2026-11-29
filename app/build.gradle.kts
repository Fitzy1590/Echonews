plugins {
    id("com.android.application")
    kotlin("android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.echonews"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.echonews"
        minSdk = 26
        targetSdk = 36
        versionCode = 2 // bump with every release; Android refuses an update with a lower or equal code
        versionName = "0.2.0-alpha" // must match the GitHub release tag without the "v"
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    // Updates only install over an existing app if signed with the SAME key. Supply it via env (never commit it).
    val ksPath = System.getenv("ECHONEWS_KEYSTORE")
    signingConfigs {
        if (ksPath != null) create("release") {
            storeFile = file(ksPath); storePassword = System.getenv("ECHONEWS_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("ECHONEWS_KEY_ALIAS") ?: "echonews"
            keyPassword = System.getenv("ECHONEWS_KEY_PASSWORD") ?: System.getenv("ECHONEWS_KEYSTORE_PASSWORD")
        }
    }
    buildTypes { release { isMinifyEnabled = false; signingConfigs.findByName("release")?.let { signingConfig = it } } }
    buildFeatures { compose = true }
    // Brief's repo-root paths: engine/audio + components compile here; engine/news + engine/text come from the root module.
    sourceSets["main"].kotlin.srcDirs("../src/engine/audio", "../src/components")
    testOptions { unitTests.isReturnDefaultValues = true }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    implementation(project(":"))
    implementation(platform("androidx.compose:compose-bom:2025.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.media3:media3-exoplayer:1.8.0")
    implementation("androidx.media3:media3-session:1.8.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("com.squareup.okhttp3:okhttp:5.1.0")
    testImplementation(kotlin("test"))
}

// ./gradlew :app:exportApk  -> dist/EchoNews-<versionName>.apk (refuses to export an unsigned APK)
tasks.register<Copy>("exportApk") {
    dependsOn("assembleRelease")
    doFirst { check(System.getenv("ECHONEWS_KEYSTORE") != null) { "Set ECHONEWS_KEYSTORE (+ ECHONEWS_KEYSTORE_PASSWORD) to export a signed APK" } }
    from(layout.buildDirectory.dir("outputs/apk/release")) { include("*.apk") }
    into(rootProject.layout.projectDirectory.dir("dist"))
    rename { "EchoNews-${android.defaultConfig.versionName}.apk" }
}
