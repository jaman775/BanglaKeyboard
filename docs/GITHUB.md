# Open, push and release

## Add the Gradle wrapper (required once, not included)
Copy from your original Android Studio project into this folder:
`gradlew`, `gradlew.bat`, `gradle/wrapper/gradle-wrapper.jar`.
Keep this folder's `gradle-wrapper.properties` (Gradle 8.11.1).
If Gradle 8.11.1 is installed, `gradle wrapper --gradle-version 8.11.1` creates them instead.

## Android Studio
Open the `NewsFlow` folder, use JDK 17 for Gradle, install SDK platform 36, then Sync.
The Studio version must support Android Gradle Plugin 8.9.1.

## GitHub
```
git init -b main
git add .
git update-index --chmod=+x gradlew
git commit -m "NewsFlow"
git remote add origin <your repository URL>
git push -u origin main
```
The CI workflow runs on every push; download the APK from the run's Artifacts.
Instrumented tests are not run in CI; run `./gradlew connectedDebugAndroidTest` with an emulator.

## Release
Add under Settings > Secrets and variables > Actions:
`KEYSTORE_BASE64` (`base64 -w0 newsflow.jks`; on macOS `base64 -i newsflow.jks`), `STORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.
Set `versionName` and `versionCode`, commit, then `git tag v1.0.0 && git push origin v1.0.0`.
Nothing is published to Google Play.

## Local APK and AAB
`./gradlew assembleDebug` or `./gradlew assembleRelease bundleRelease` (signing: see RELEASE.md).
