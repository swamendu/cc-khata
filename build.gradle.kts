plugins {
    // 8.13.2 is the last of the 8.x line and the newest AGP that still takes the
    // familiar build script. AGP 9 exists, but it is a second migration on top of
    // this one, so it waits until the app is green here.
    id("com.android.application") version "8.13.2" apply false
    id("org.jetbrains.kotlin.android") version "2.3.21" apply false
    // From Kotlin 2.0 the Compose compiler ships with Kotlin itself, so its version
    // must equal the Kotlin version above. This replaces composeOptions entirely.
    id("org.jetbrains.kotlin.plugin.compose") version "2.3.21" apply false
}
