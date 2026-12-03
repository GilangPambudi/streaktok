// AGP 9 ships built-in Kotlin support; the Kotlin Gradle plugin is pinned here so the
// compiler is new enough to read the metadata of recent AndroidX libraries.
buildscript {
    dependencies {
        classpath(libs.kotlin.gradle.plugin)
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}
