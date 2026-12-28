pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositories {
        google(); mavenCentral()
        maven { url = uri("https://jitpack.io"); content { includeGroup("com.github.k2-fsa") } }
    }
}
rootProject.name = "echonews"
include(":app")
