// AGP 9's built-in Kotlin defaults to its bundled KGP; pin the current stable
// KGP (2.5.0) so Kotlin, the Compose compiler plugin and the build tools move together.
buildscript {
    dependencies {
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.5.0")
    }
}

plugins {
    id("com.android.application") version "9.5.3" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0" apply false
    id("app.cash.paparazzi") version "2.0.0-alpha05.1" apply false
}
