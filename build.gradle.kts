// JVM-testable engine. Android-bound code (engine/audio, components) is excluded here;
// it is compiled by the Android app module (Phase 2b, needs Android SDK).
plugins { kotlin("jvm") version "2.0.21" }

repositories { mavenCentral() }

dependencies {
    implementation("org.jsoup:jsoup:1.18.1")
    testImplementation(kotlin("test"))
}

sourceSets {
    main { kotlin.setSrcDirs(listOf("src")); kotlin.exclude("test/**", "engine/audio/**", "components/**") }
    test { kotlin.setSrcDirs(listOf("src/test/kotlin")); resources.setSrcDirs(listOf("src/test/resources")) }
}

tasks.test { useJUnitPlatform() }
