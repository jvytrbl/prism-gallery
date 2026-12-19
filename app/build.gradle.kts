import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    // Screenshot tests of the editor in all four design styles (test-only, never part of the APK).
    id("app.cash.paparazzi")
    // Takes the startup / baseline profile recorded by :baselineprofile on an emulator (see
    // .github/workflows/baseline-profile.yml). Build-time only: adds nothing to the APK's code.
    id("androidx.baselineprofile")
}

// Release signing. The key lives outside the repository; the git-ignored keystore.properties in the project root
// says where. Without that file (e.g. on F-Droid's build server, which signs with its own key) the release
// build is left unsigned.
val keystoreProperties = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

android {
    namespace = "com.example.amoledgallery"
    compileSdk = 34

    defaultConfig {
        // Store identity of Prism Gallery (the Kotlin namespace stays as it is; it is not visible to users).
        applicationId = "com.prismgallery.app"
        minSdk = 29
        targetSdk = 34
        versionCode = 4
        versionName = "1.1"
        // The fork's release workflow numbers its builds: -PciVersionCode=... -PciVersionName=...
        (project.findProperty("ciVersionCode") as String?)?.toIntOrNull()?.let { versionCode = it }
        (project.findProperty("ciVersionName") as String?)?.takeIf { it.isNotBlank() }?.let { versionName = it }
        // True while this version is still in testing; set to false for the published release. The
        // About page shows it (and whether this is a debug build) next to the version.
        buildConfigField("boolean", "PRERELEASE", "false")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        keystoreProperties.getProperty("storeFile")?.let { path ->
            create("release") {
                storeFile = file(path)
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        // Shader export and math tests load classes that reference android.* (never called).
        unitTests.isReturnDefaultValues = true
        // Each test class in its own JVM: layoutlib only draws Coil-loaded images for the first screen in a JVM,
        // so the Paparazzi photo-grid screenshots each live in their own class.
        unitTests.all { it.forkEvery = 1 }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

// Used only by the fork's CI security scan: `-PosvLock --write-locks` writes app/gradle.lockfile listing every
// library that ships inside the APK (the release runtime classpath) for OSV-Scanner. Normal builds lock nothing.
// The recorded profiles live in src/release/generated/baselineProfiles and are committed, so normal and F-Droid
// builds never need an emulator. The startup part also lays out the DEX so startup code sits together.
baselineProfile {
    automaticGenerationDuringBuild = false
    saveInSrc = true
    dexLayoutOptimization = true
}

// The profile plugin adds two release-like build types for recording and measuring; the screenshot and unit
// tests already run on debug and release, so skip them there.
androidComponents {
    beforeVariants(selector().withBuildType("benchmarkRelease")) { it.enableUnitTest = false }
    beforeVariants(selector().withBuildType("nonMinifiedRelease")) { it.enableUnitTest = false }
}

if (project.hasProperty("osvLock")) {
    configurations.matching { it.name == "releaseRuntimeClasspath" }.configureEach {
        resolutionStrategy.activateDependencyLocking()
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.activity:activity-compose:1.9.2")

    // Compose UI & Material 3
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    // Coil 3 for Compose, Video Frame Decoder, and GIF decoder
    implementation("io.coil-kt.coil3:coil-compose:3.0.4")
    implementation("io.coil-kt.coil3:coil-video:3.0.4")
    implementation("io.coil-kt.coil3:coil-gif:3.0.4")

    // Real backdrop blur for the glass bars, sheets and dialogs (iOS Liquid Glass, One UI and
    // HyperOS frosted surfaces). 1.1.x is the last line built against Compose 1.7 / Kotlin 2.0.
    implementation("dev.chrisbanes.haze:haze-android:1.1.1")

    // Media3 ExoPlayer for native video playback
    implementation("androidx.media3:media3-exoplayer:1.4.1")
    implementation("androidx.media3:media3-ui:1.4.1")
    // Media3 Transformer for exporting cropped / rotated / mirrored videos in the editor
    implementation("androidx.media3:media3-transformer:1.4.1")
    implementation("androidx.media3:media3-effect:1.4.1")

    // ExifInterface for reading image camera metadata
    implementation("androidx.exifinterface:exifinterface:1.3.7")

    // Installs the bundled baseline profile (the app's own code from src/main/baseline-prof.txt, plus the
    // library code recorded on an emulator in src/release/generated) so ART AOT-compiles the scroll/startup paths.
    // Without it a sideloaded APK installs with compiler filter "verify" and runs fully interpreted - which was measured to be the dominant cause of scroll jank.
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")

    // Security: Media3 1.4.1 brings Guava 33.0.0, affected by GHSA-xxph-c9ww-hj94 (uncontrolled allocation when
    // deserializing). Raise it to the fixed release; no new library, only a newer version of one already used.
    constraints {
        implementation("com.google.guava:guava:33.7.2-android") {
            because("GHSA-xxph-c9ww-hj94 is fixed in 33.7.2-android")
        }
    }

    // The module that records the profile on an emulator (build-time link only).
    baselineProfile(project(":baselineprofile"))

    testImplementation("junit:junit:4.13.2")

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
