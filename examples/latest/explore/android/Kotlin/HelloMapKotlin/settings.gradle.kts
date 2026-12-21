pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()

        // Valid values: LOCAL_BUNDLE (default), BUNDLE_FROM_ARTIFACTORY
        // Pass -PHERESDKBuildType=BUNDLE_FROM_ARTIFACTORY to build with the AAR fetched from Artifactory.
        val hereSDKBuildConfig = providers.gradleProperty("HERESDKBuildType").orNull ?: "LOCAL_BUNDLE"

        if (hereSDKBuildConfig == "BUNDLE_FROM_ARTIFACTORY") {
            maven {
                name = "HERE_SDK_Artifactory_Repository"
                url = uri(providers.gradleProperty("HERESDKArtifactoryURL").orNull
                    ?: "https://repo.platform.here.com/artifactory/here-sdk-android")
                credentials {
                    // Use the username and token created on https://platform.here.com/access/access-tokens.
                    username = providers.gradleProperty("HERESDKArtifactoryUsername").orNull ?: "YOUR_USER_NAME"
                    password = providers.gradleProperty("HERESDKArtifactoryPassword").orNull ?: "YOUR_ACCESS_TOKEN"
                }
                content {
                    includeGroup("com.here.here-sdk.java.bundles")
                }
            }
        }
    }
}

rootProject.name = "HelloMapKotlin"
include(":app")
 