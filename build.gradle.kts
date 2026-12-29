// Root = plain JVM module that unit-tests the Android-free sources inside :app. :app compiles them itself.
plugins {
    kotlin("jvm") version "2.2.20"
    kotlin("android") version "2.2.20" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.20" apply false
    id("com.android.application") version "8.13.2" apply false
}

dependencies {
    implementation("org.jsoup:jsoup:1.18.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
    compileOnly("org.json:json:20250517") // Android ships org.json
    testImplementation("org.json:json:20250517")
    implementation("com.squareup.okhttp3:okhttp:5.1.0")
    testImplementation("com.squareup.okhttp3:mockwebserver3:5.1.0")
    testImplementation("com.squareup.okhttp3:okhttp-tls:5.1.0")
    testImplementation(kotlin("test"))
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }

sourceSets {
    main {
        kotlin.setSrcDirs(listOf("app/src/main/java"))
        val base = "com/fitzy/echonews/engine"
        kotlin.include("$base/news/**", "$base/text/**", "$base/queue/**", "$base/audio/dsp/**", "$base/diag/**", "$base/update/**", "$base/voice/**", "$base/summary/**", "$base/audio/JumpHistory.kt", "$base/audio/QueueStore.kt",
            "$base/audio/TtsProviders.kt", "$base/audio/TTSEngine.kt", "com/fitzy/echonews/components/reader/ArticleLoader.kt", "com/fitzy/echonews/Http.kt", "com/fitzy/echonews/ui/Palettes.kt")
    }
    test { kotlin.setSrcDirs(listOf("src/test/kotlin")); resources.setSrcDirs(listOf("src/test/resources")) }
}

tasks.test { useJUnitPlatform() }
