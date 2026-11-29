// Root = JVM-testable engine (engine/news, engine/text). Android-bound code lives in :app
// (engine/audio, components/*) and compiles against this module.
plugins {
    kotlin("jvm") version "2.2.20"
    kotlin("android") version "2.2.20" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.20" apply false
    id("com.android.application") version "8.13.2" apply false
}

dependencies {
    implementation("org.jsoup:jsoup:1.18.1")
    compileOnly("org.json:json:20240303") // provided by the Android platform at runtime
    testImplementation("org.json:json:20240303")
    testImplementation(kotlin("test"))
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }

sourceSets {
    main { kotlin.setSrcDirs(listOf("src")); kotlin.exclude("test/**", "engine/audio/**", "components/**") }
    test { kotlin.setSrcDirs(listOf("src/test/kotlin")); resources.setSrcDirs(listOf("src/test/resources")) }
}

tasks.test { useJUnitPlatform() }
