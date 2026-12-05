plugins {
    // Compose 1.13 (BOM 2026.12.00) refuses to build under AGP below 9.1.0, so the
    // 8.x line cannot carry current Compose.
    // From AGP 9.0 Kotlin support is built into AGP and applying
    // org.jetbrains.kotlin.android is an error. The Compose compiler plugin is still
    // required separately, and its version must match the Kotlin AGP ships with
    // (2.2.10, the Kotlin in AGP 9.5.3's own KSP dependency).
    id("com.android.application") version "9.5.3" apply false
    id("io.github.takahirom.roborazzi") version "1.81.0" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.10" apply false
}
