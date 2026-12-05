plugins {
    // Compose 1.13 (BOM 2026.12.00) refuses to build under AGP below 9.1.0, so the
    // 8.x line cannot carry current Compose. Kotlin 2.2.21 is the version AGP 9.5.3
    // itself was built against.
    id("com.android.application") version "9.5.3" apply false
    id("org.jetbrains.kotlin.android") version "2.2.21" apply false
    // From Kotlin 2.0 the Compose compiler ships with Kotlin itself, so its version
    // must equal the Kotlin version above. This replaces composeOptions entirely.
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.21" apply false
}
