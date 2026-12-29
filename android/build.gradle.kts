plugins {
    id("com.android.application") version "8.7.3" apply false
    id("org.jetbrains.kotlin.android") version "2.0.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.0.21" apply false
}

// Keep Gradle intermediate build outputs on a pure-ASCII D-drive path when D:/AndroidToolchain exists
// to avoid Windows non-ASCII ClassLoader issues while staying portable for standard Gradle builds.
val customToolchain = file("D:/AndroidToolchain")
if (customToolchain.exists()) {
    val asciiBuildRoot = file("D:/AndroidToolchain/build-out/danbooru-grabber")
    layout.buildDirectory.set(asciiBuildRoot.resolve("root"))
    subprojects {
        layout.buildDirectory.set(asciiBuildRoot.resolve(name))
    }
}
