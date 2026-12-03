// Toolchain matches Mintline (AGP 9 built-in Kotlin, Kotlin 2.3, Compose BOM 2026.03) so the Kyant backdrop
// liquid-glass library (needs Compose 1.10+) works.
plugins {
    id("com.android.application") version "9.0.1" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.3.20" apply false
}
