rootProject.name = "TicTacToe"

// Google's mirror of Maven Central, tried before Central itself. Maven Central
// sometimes answers CI runners (notably GitHub's Windows images) with 403, and
// Gradle treats a 403 as fatal instead of falling through to the next repo.
pluginManagement {
    repositories {
        google()
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
    }
}

include(":composeApp")
