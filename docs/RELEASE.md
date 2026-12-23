# Build and install NewsFlow

## 1. Dependencies
Already configured in `gradle/libs.versions.toml` and `app/build.gradle.kts`.

## 2. Create your signing key (once)
```
keytool -genkeypair -v -keystore ~/keys/newsflow.jks -alias newsflow -keyalg RSA -keysize 4096 -validity 10000
```
Back up the file and passwords. Losing them means you cannot update installed copies.
Put these in `~/.gradle/gradle.properties` (outside the project) or in environment variables:
```
NEWSFLOW_STORE_FILE=/absolute/path/newsflow.jks
NEWSFLOW_STORE_PASSWORD=...
NEWSFLOW_KEY_ALIAS=newsflow
NEWSFLOW_KEY_PASSWORD=...
```
Add `*.jks` and `*.keystore` to `.gitignore`.

## 3. Release configuration
Already configured in `app/build.gradle.kts`; it reads the values above.

## 4. Build, verify, install
```
./gradlew testDebugUnitTest connectedDebugAndroidTest lintDebug
./gradlew assembleDebug assembleRelease
<sdk>/build-tools/<version>/apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk
adb install -r app/build/outputs/apk/debug/app-debug.apk
```
Expected outputs (not yet generated):
- `app/build/outputs/apk/debug/app-debug.apk`
- `app/build/outputs/apk/release/app-release.apk` (`app-release-unsigned.apk` means signing is not set up)

Debug and release keys differ, so run `adb uninstall com.newsflow.app` (this erases app data) before
`adb install app/build/outputs/apk/release/app-release.apk`.
Without a computer: copy the APK to the phone, open it, and allow installs from that file app.

## 5. Device checklist (run on the release APK)
- [ ] Installs; icon and name correct; first launch without crash
- [ ] Feeds refresh and images load
- [ ] Search, filters, bookmark, follow survive a restart
- [ ] Notification permission, alert and tap
- [ ] Background sync appears in sync history (allow time; Android may delay it)
- [ ] English and Bengali; light, dark and system themes
- [ ] Airplane mode: launches, saved articles readable, sync resumes afterwards

## 6. Size and warnings
Measure the APK size after building; inspect with Android Studio's APK Analyzer.
Run `./gradlew lintRelease` and review unused resources (for example old template icons and `ui/theme`).
