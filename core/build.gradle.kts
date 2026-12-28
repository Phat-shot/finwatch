plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
}

// Code shared by the watch app (:app) and the phone app (:mobile): the
// Jellyfin session, sign-in, encrypted token storage and error
// classification. No UI and no string resources.
android {
    namespace = "one.srz.jellywear.core"
    compileSdk = 36

    defaultConfig {
        minSdk = 28
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.17.0")

    // Jellyfin server API client. 1.8.12 is the latest stable; 1.9.x is
    // still in beta and raises the minimum supported server to Jellyfin 12,
    // which would cut off users on older servers.
    api("org.jellyfin.sdk:jellyfin-core:1.8.12")
    // jellyfin-core's HTTP client logs via kotlin-logging's SLF4J backend,
    // which needs a binding on the classpath or it crashes with
    // NoClassDefFoundError on Android (no SLF4J implementation by default).
    // slf4j-simple writes to stdout/stderr, which logcat captures.
    implementation("org.slf4j:slf4j-simple:2.0.18")

    testImplementation("junit:junit:4.13.2")
}
