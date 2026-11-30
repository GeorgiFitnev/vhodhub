pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositories { google(); mavenCentral() } }
rootProject.name = "VhodHub"
include(":shared")
// include(":composeApp")   // generate with the KMP wizard, then add `implementation(project(":shared"))` and drop in composeApp/.../App.kt
