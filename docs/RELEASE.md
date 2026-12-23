# Build and install NewsFlow

## 1. Dependencies (all phases, in app/build.gradle.kts)
Keep your AGP, Kotlin and any newer library versions. These need compileSdk 35 or higher.
Add the KSP plugin (`com.google.devtools.ksp`, release matching your Kotlin version).

```kotlin
ksp { arg("room.schemaLocation", "$projectDir/schemas") }
dependencies {
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.room:room-runtime:2.7.2")
    implementation("androidx.room:room-ktx:2.7.2")
    ksp("androidx.room:room-compiler:2.7.2")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    androidTestImplementation("androidx.test:core-ktx:1.6.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.work:work-testing:2.10.0")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
```
Keep the template's Compose BOM (also for androidTest), core-ktx, activity-compose, material3 (1.3+), ui-tooling-preview and junit.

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
```kotlin
fun secret(name: String) =
    providers.gradleProperty(name).orElse(providers.environmentVariable(name)).orNull

android {
    defaultConfig {
        applicationId = "com.newsflow.app"
        minSdk = 26
        versionCode = 1          // increase for every release
        versionName = "1.0.0"
    }
    signingConfigs {
        create("release") {
            secret("NEWSFLOW_STORE_FILE")?.let { storeFile = file(it) }
            storePassword = secret("NEWSFLOW_STORE_PASSWORD")
            keyAlias = secret("NEWSFLOW_KEY_ALIAS")
            keyPassword = secret("NEWSFLOW_KEY_PASSWORD")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (secret("NEWSFLOW_STORE_FILE") != null) signingConfig = signingConfigs.getByName("release")
        }
    }
}
```
No custom R8 rules are expected: the libraries ship their own. Test the release build to confirm.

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
