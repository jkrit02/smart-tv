pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositories { google(); mavenCentral() } }
rootProject.name = "smart-tv"

// The TV app (the Shell).
include(":tv")
// What the home screen is made of (its Launch Tiles, Continue Watching, Themes and Artwork), apart from Android, so that it's
// tested on a computer. It runs on Android, so it uses nothing of the JDK's that Android 11 lacks: no java.awt or java.net.http.
include(":document")
