plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.here.traffickotlin"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.here.traffickotlin"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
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
    buildFeatures {
        compose = true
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
    if (hereSDKBuildConfig == "COMPONENTS_FROM_ARTIFACTORY") {
        implementation("com.here.here-sdk.java.components:here-sdk-map-advanced${hereSDKSuffix}:${hereSDKVersion}")
        implementation("com.here.here-sdk.java.components:here-sdk-routing-online${hereSDKSuffix}:${hereSDKVersion}")
        implementation("com.here.here-sdk.java.components:here-sdk-traffic${hereSDKSuffix}:${hereSDKVersion}")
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
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
}
