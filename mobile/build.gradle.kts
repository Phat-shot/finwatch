plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// The phone app: same Play listing (same applicationId and signing key) as
// the watch app in :app, but a separate artifact on the phone tracks.
android {
    namespace = "one.srz.finwatch.mobile"
    compileSdk = 36

    defaultConfig {
        applicationId = "one.srz.finwatch"
        minSdk = 28
        targetSdk = 36

        // versionCodes must be unique across all form factors of a listing.
        // The watch app uses the plain CI run number, the phone app the same
        // number shifted by this offset. Never lower it: Play has no way back
        // to a smaller versionCode.
        val mobileVersionCodeOffset = 1_000_000
        val build = (project.findProperty("appVersionCode") as String?)?.toIntOrNull() ?: 1
        val versionNameOffset = (project.findProperty("versionNameOffset") as String?)?.toIntOrNull() ?: 0
        versionCode = mobileVersionCodeOffset + build
        versionName = "1.${maxOf(0, build - versionNameOffset)}"
    }

    // Same scheme as :app (see the comments there): committed debug key by
    // default, the real release key when the RELEASE_* environment is set.
    signingConfigs {
        getByName("debug") {
            storeFile = rootProject.file("keystore/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        create("release") {
            val keystorePath = System.getenv("RELEASE_KEYSTORE_FILE")
                ?: project.findProperty("releaseKeystoreFile") as String?
            if (keystorePath != null) {
                storeFile = file(keystorePath)
                storePassword = System.getenv("RELEASE_KEYSTORE_PASSWORD")
                    ?: project.findProperty("releaseKeystorePassword") as String?
                keyAlias = System.getenv("RELEASE_KEY_ALIAS")
                    ?: project.findProperty("releaseKeyAlias") as String?
                keyPassword = System.getenv("RELEASE_KEY_PASSWORD")
                    ?: project.findProperty("releaseKeyPassword") as String?
            }
        }
    }

    flavorDimensions += "channel"
    productFlavors {
        create("prod") { dimension = "channel" }
        create("beta") {
            dimension = "channel"
            applicationIdSuffix = ".beta"
            versionNameSuffix = "-beta"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                rootProject.file("app/proguard-rules.pro"),
            )
            val releaseSigning = signingConfigs.getByName("release")
            signingConfig = if (releaseSigning.storeFile != null) {
                releaseSigning
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":core"))

    // Versions deliberately match :app, see the notes there.
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")

    val composeBom = platform("androidx.compose:compose-bom:2026.06.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    implementation("io.coil-kt:coil-compose:2.7.0")

    implementation("androidx.media3:media3-exoplayer:1.10.1")
    // Jellyfin serves transcoded video as HLS, the only form that can seek.
    implementation("androidx.media3:media3-exoplayer-hls:1.10.1")
    implementation("androidx.media3:media3-session:1.10.1")
    implementation("androidx.media3:media3-ui:1.10.1")
    // Bridges coroutines to the ListenableFutures Media3's callbacks return.
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-guava:1.10.2")

    testImplementation("junit:junit:4.13.2")
}
