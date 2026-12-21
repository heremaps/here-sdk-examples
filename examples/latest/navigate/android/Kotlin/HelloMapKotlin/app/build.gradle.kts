plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "com.here.hellomapkotlin"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.here.hellomapkotlin"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        signingConfig = signingConfigs.getByName("debug")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
}

dependencies {
    // For this example app, we use the latest release via "4.+" to always resolve the newest version from artifactory.
    // Alternatively, hardcode the version, e.g. val hereSDKVersion = "4.27.1.0", this is recommended for
    // production apps to keep your dependencies stable.
    val hereSDKVersion = providers.gradleProperty("HERESDKVersion").orNull ?: "4.+"

    // Optional artifact suffix to support different build flavors.
    // Should be empty, by default.
    val hereSDKSuffix = providers.gradleProperty("hereSDKSuffix").orNull?.let { "-$it" } ?: ""

    val hereSDKBuildConfig = rootProject.extra["HERESDKBuildConfig"] as String

    // HERE SDK Units helpers (PermissionsRequestor etc.) are always loaded from libs.
    implementation(fileTree(mapOf(
        "dir" to "libs",
        "include" to listOf("*.aar", "*.jar"),
        "exclude" to listOf("*mock*.jar", "heresdk*.aar")
    )))

    // The HERESDKBuildConfig is set in the root build.gradle.kts file.
    if (hereSDKBuildConfig == "BUNDLE_FROM_ARTIFACTORY") {
        implementation("com.here.here-sdk.java.bundles:here-sdk-navigate${hereSDKSuffix}:${hereSDKVersion}")
    } else {
        // Default: LOCAL_BUNDLE - place the HERE SDK AAR manually in app/libs.
        implementation(fileTree(mapOf(
            "dir" to "libs",
            "include" to listOf("heresdk*.aar")
        )))
        // When using local .aar files (LOCAL_BUNDLE), there's no accompanying POM file to declare transitive dependencies
        // such as Kotlin standard library.
        implementation("org.jetbrains.kotlin:kotlin-stdlib:1.9.20")
    }

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.androidx.activity)
    implementation(libs.androidx.constraintlayout)
}