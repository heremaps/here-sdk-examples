The Traffic example app shows how to toggle traffic flow and traffic incidents visualization on a map and how to use the TrafficEngine to query such data in realtime, for example, along a route. You can find how this is done in [TrafficExample.java](app/src/main/java/com/here/traffic/TrafficExample.java) and [RoutingExample.java](app/src/main/java/com/here/traffic/RoutingExample.java).

![Traffic view](images/traffic.png)

This example uses **HERE SDK Units** to support functionality such as permission handling or buttons that are not essential to the code snippets shown in this app, as the focus is on demonstrating how to use the APIs provided by the HERE SDK. The HERE SDK Units are included as AARs in the app's `libs` folder. For more details, see the "HERESDKUnits" app to customize or create your own unit libraries. Note that this app is intended exclusively for the HERE SDK (Navigate). You can find it in the `navigate` folder. However, it can be easily adapted for the HERE SDK (Explore) by removing any code that is not supported there. At present, most components are compatible and will compile without issues.

## Build instructions

This app supports building from a locally added HERE SDK AAR, or optionally with modularization via artifactory.

Add your HERE SDK credentials to the `MainActivity.java` file.

### Option 1: Build with a locally added (all-in-one) HERE SDK (`LOCAL_BUNDLE`, default)

1. Copy the latest AAR file (as found in the download package) of the HERE SDK for Android to your app's `app/libs` folder.

2. Open Android Studio and sync the project via **File** -> **Sync Project Files with Gradle Files**. Alternatively, execute:

   ```
   ./gradlew build
   ```

### Option 2: Build with HERE SDK components fetched from Artifactory (`COMPONENTS_FROM_ARTIFACTORY`)

Instead of the full bundle, you can let Gradle fetch only the HERE SDK components this app requires directly from HERE's Artifactory repository. This results in a smaller dependency footprint.

Gradle downloads only the HERE SDK components required by the app from [HERE Artifactory](https://repo.platform.here.com/artifactory/here-sdk-android). You do not need to copy the all-in-one AAR to `app/libs`.

1. Add your Artifactory credentials to the global `~/.gradle/gradle.properties` file or, for this project only, to `gradle.properties` in the project root (next to `settings.gradle`):

   ```
   HERESDKArtifactoryUsername=your_username
   HERESDKArtifactoryPassword=your_access_token
   ```

   Alternatively, you can set them directly in the `credentials` block of the root `build.gradle` file (note that these are different from the credentials you used above to authenticate the HERE SDK):

   ```groovy
   credentials {
       // Use the username and token created on https://platform.here.com/access/access-tokens.
       username = project.findProperty('HERESDKArtifactoryUsername') ?: "YOUR_USER_NAME"
       password = project.findProperty('HERESDKArtifactoryPassword') ?: "YOUR_ACCESS_TOKEN"
   }
   ```

2. To build once in modular mode, pass the build type as a flag:

   ```
   ./gradlew build -PHERESDKBuildType=COMPONENTS_FROM_ARTIFACTORY
   ```

   Or set it in the global `~/.gradle/gradle.properties` to apply it across projects, or in the project root's `gradle.properties` to apply it only to this project:

   ```
   HERESDKBuildType=COMPONENTS_FROM_ARTIFACTORY
   ```

3. Open Android Studio and sync the project via **File** -> **Sync Project Files with Gradle Files**. Alternatively, execute:

   ```
   ./gradlew build
   ```

Gradle will now resolve and download only the HERE SDK components needed by this app (`here-sdk-map-advanced`, `here-sdk-routing-online`, `here-sdk-traffic`) from `https://repo.platform.here.com/artifactory/here-sdk-android` automatically. No AAR file needs to be placed in `app/libs`.

#### Check or pin the HERE SDK version

The root [`build.gradle`](build.gradle) reads `HERESDKBuildType` (default: `LOCAL_BUNDLE`), while [`app/build.gradle`](app/build.gradle) reads `HERESDKVersion` (default: `4.+`).

With `4.+`, Gradle can pick up newer 4.x releases. To see the exact versions selected for the debug build, run this from the project directory:

```sh
./gradlew :app:dependencyInsight -PHERESDKBuildType=COMPONENTS_FROM_ARTIFACTORY --configuration debugCompileClasspath --dependency com.here.here-sdk.java.components
```

How to pin a specific version:

```sh
./gradlew build -PHERESDKBuildType=COMPONENTS_FROM_ARTIFACTORY -PHERESDKVersion=4.28.2.0
```

If compilation fails after version pinning, update the code or pin another version. Note that the app on GitHub is always compatible with the latest HERE SDK release.

To keep the pin for Android Studio syncs, add `HERESDKVersion=4.28.2.0` to the project's `gradle.properties`.
