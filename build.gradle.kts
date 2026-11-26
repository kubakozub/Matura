plugins {
    id("com.android.application") version "8.7.3" apply false
    // Kotlin Multiplatform: jeden kod dla Androida i iOS (patrz docs/IOS.md).
    id("org.jetbrains.kotlin.multiplatform") version "2.1.0" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.1.0" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.1.0" apply false
    // Compose Multiplatform 1.7.3 = androidx Compose 1.7.x na Androidzie, czyli ta sama
    // linia co dotychczasowy BOM 2024.10.01 — Android nie zmienia silnika UI.
    id("org.jetbrains.compose") version "1.7.3" apply false
}
