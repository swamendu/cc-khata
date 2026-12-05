plugins {
    // Compose 1.13 (BOM 2026.12.00) refuses to build under AGP below 9.1.0, so the
    // 8.x line cannot carry current Compose.
    // From AGP 9.0 Kotlin support is built into AGP, and applying
    // org.jetbrains.kotlin.android is an error, so the Kotlin and Compose compiler
    // plugins are both gone. The Kotlin version now follows AGP.
    id("com.android.application") version "9.5.3" apply false
}
