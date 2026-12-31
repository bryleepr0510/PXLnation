pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositories {
    google(); mavenCentral()
    // Only the wireless pairing library may come from JitPack.
    exclusiveContent {
        forRepository { maven("https://jitpack.io") }
        filter { includeGroupByRegex("com\\.github\\.MuntashirAkon.*") }
    }
} }
rootProject.name = "Pixelation"
include(":app")
