The UnitTestingKotlin example app shows how the HERE SDK can be mocked in unit tests.

![Map view backing the example app that is covered by mocked unit tests](images/unit_testing.png)

Build instructions:
-------------------

1) Copy the Kotlin AAR file of the HERE SDK for Android to your app's `app/libs` folder.

2) Copy the matching Kotlin mock JAR file of the HERE SDK for Android to `app/libs`. Its filename must contain `mock`.

Use matching SDK and mock library versions. You might need to adapt the example for other versions.

3) Open Android Studio and sync the project.

4) Open file `TestBasicTypes.kt` and run unit tests from it.

To build the debug app from the `UnitTestingKotlin` directory, run `./gradlew :app:assembleDebug`. Set the access key ID and secret in `MainActivity.kt` before running the app.
