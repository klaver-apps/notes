# AndroidTests

## Add Test
- Add any `AndroidJunit4Test` class to [androidTest](../../android/src/androidTest/kotlin)
- Use AndroidStudio's `Record Espresso Test` action to create a new test via UI

# Run via Firebase

## Manually
- Run `./gradlew clean assembleDebug` and `./gradlew assembleDebugAndroidTest`
- Go To Firebase Test Lab -> Start Instrumented Test
- Upload APK from [android/build/outputs/apk/debug](../../android/build/outputs/apk/debug) and Test-APK from [android/build/outputs/apk/androidTest/debug](../../android/build/outputs/apk/androidTest/debug)

## Via Gradle
- See firebaseTestLab in build.gradle.kts
- Run `./gradlew allDevicesDebugAndroidTest`