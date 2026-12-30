import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Version comes from the git tag on HEAD (v1.2.0 -> 1.2.0), so the APK name,
// the installed version and the updater's tag comparison never drift. Builds
// without a tag are development builds. Release: tag, then build.
// Note: the configuration cache does not track new tags - release builds
// pass --no-configuration-cache (release.sh does this).
val gitTag: String = providers.exec {
    commandLine("git", "describe", "--tags", "--exact-match", "HEAD")
    isIgnoreExitValue = true
}.standardOutput.asText.map { it.trim() }.get()

// Also used for the APK file names: HKPlayer-<version>-<abi>.apk
val appVersionName: String = gitTag
    .removePrefix("v")
    .takeIf { it.isNotEmpty() && it.first().isDigit() }
    ?: "1.0-dev"
val versionParts = appVersionName.split('.').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
val appVersionCode: Int =
    versionParts.getOrElse(0) { 0 } * 1_000_000 +
        versionParts.getOrElse(1) { 0 } * 1_000 +
        versionParts.getOrElse(2) { 0 }

// Release signing comes from keystore.properties.
val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) {
        keystorePropsFile.inputStream().use { load(it) }
    }
}

android {
    namespace = "com.hackneyed.hkplayer"
    compileSdk {
        version = release(37) {
            // Compose 1.13+ (BOM 2026.12) requires API 37.1.
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.hackneyed.hkplayer"
        minSdk = 32
        targetSdk = 37
        versionCode = appVersionCode
        versionName = appVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (keystorePropsFile.exists()) {
            create("release") {
                storeFile = file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        // Non-debuggable install of the debug sources (debug-signed).        // Debuggable builds run interpreted on ART, which makes long lists
        // stutter; use this variant to feel real-world performance:
        //   ./gradlew installBenchmark
        create("benchmark") {
            initWith(getByName("debug"))
            isDebuggable = false
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("debug")
        }
        release {
            if (keystorePropsFile.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
            optimization {
                enable = true
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    // One APK per ABI instead of one fat APK with every native library.
    splits {
        abi {
            isEnable = true
            reset()
            include("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
            isUniversalApk = false
        }
    }
}

androidComponents {
    onVariants { variant ->
        variant.outputs.forEach { output ->
            val abi = output.filters
                .firstOrNull {
                    it.filterType ==
                        com.android.build.api.variant.FilterConfiguration.FilterType.ABI
                }
                ?.identifier
            output.outputFileName.set(
                "HKPlayer-$appVersionName${abi?.let { "-$it" } ?: ""}.apk"
            )
        }
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.ui)
    implementation(libs.androidx.media3.hls)
    implementation(libs.androidx.media3.rtsp)
    implementation(libs.jellyfin.media3.ffmpeg.decoder)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.coil.compose)
    implementation(libs.coil.video)
    // A libmpv AAR built locally by tools/libmpv/build-libmpv.sh takes
    // precedence: it carries the FFmpeg audio filters the published one lacks.
    val localLibmpv = file("libs/libmpv-local.aar")
    if (localLibmpv.exists()) {
        implementation(files(localLibmpv))
    } else {
        implementation(libs.libmpv)
    }
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
