# GitHub Actions guide

| Workflow | File | Runs on | Produces |
|---|---|---|---|
| Android CI | `.github/workflows/android-ci.yml` | push or pull request to `main`, manual | debug APK, test and lint reports |
| Android Release | `.github/workflows/android-release.yml` | tags `v*`, manual | signed APK and AAB; GitHub Release for tags |

## 0. Required first: the Gradle build files
The source package these workflows were written against had no build files. Your project folder must contain:

- `gradlew`, `gradlew.bat`
- `gradle/wrapper/gradle-wrapper.jar` and `gradle-wrapper.properties`
- `settings.gradle.kts`, `build.gradle.kts`, `app/build.gradle.kts`, `gradle.properties`
- `gradle/libs.versions.toml`, if your template uses one
- `app/proguard-rules.pro`, if your release build refers to it

They normally come from the Android Studio project. If you don't have them, create an "Empty Activity" project
(package `com.newsflow.app`, Kotlin DSL) elsewhere, copy these files in, and add the dependencies listed in
[RELEASE.md](RELEASE.md).

Then add this as the **last line** of `app/build.gradle.kts`:

```kotlin
apply(from = "signing.gradle")
```

If you already added the signing block from RELEASE.md, you can keep it (same variable names) or remove it.

Check locally (no signing secrets needed):

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
```

## 1. Create a GitHub repository
On github.com choose **New repository**, name it `newsflow`, and do not add a README, `.gitignore` or license.
Private is a sensible default. In a public repository anyone can download published releases.

## 2. Push the project
Run in the project root:

```bash
git init
git add .
git update-index --chmod=+x gradlew
git status                      # no keystore, password file or local.properties should be listed
git commit -m "Add NewsFlow with GitHub Actions CI/CD"
git branch -M main
git remote add origin https://github.com/YOUR_USERNAME/newsflow.git
git push -u origin main
```

Already a repository with a remote? Use `git add .`, `git commit`, `git push`.
`.gitignore` does not remove files that are already tracked; use `git rm --cached <file>`.
If a key or password was ever pushed, treat it as exposed.

Pushing workflow files over HTTPS with a personal access token needs the `workflow` scope (classic token)
or the Workflows write permission (fine-grained token).

## 3. Generate a signing keystore
Skip this if you already made one (RELEASE.md). Keep it outside the project:

```bash
mkdir -p ~/keys
keytool -genkeypair -v -keystore ~/keys/newsflow.jks -alias newsflow \
  -keyalg RSA -keysize 4096 -validity 10000
```

Back up the file and passwords. Without them you cannot update installed copies.
With the default keystore type, the key password is the same as the store password.

## 4. Add GitHub Secrets
Repository **Settings > Secrets and variables > Actions > New repository secret**:

| Secret | Value |
|---|---|
| `ANDROID_KEYSTORE_BASE64` | the keystore file, base64 encoded |
| `KEYSTORE_PASSWORD` | store password |
| `KEY_ALIAS` | `newsflow` |
| `KEY_PASSWORD` | key password |

Copy the encoded keystore to the clipboard:

```bash
base64 < ~/keys/newsflow.jks | tr -d '\n' | pbcopy          # macOS
base64 -w 0 ~/keys/newsflow.jks | xclip -selection clipboard  # Linux
```

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("$HOME\keys\newsflow.jks")) | Set-Clipboard
```

Base64 is not encryption. Don't save the encoded text inside the project.

## 5. Trigger CI
Push to `main`, open a pull request into `main`, or use **Actions > Android CI > Run workflow**.
The run's summary page shows step results and test counts.

To test signing without publishing, use **Actions > Android Release > Run workflow**.

## 6. Create a release
1. In `app/build.gradle.kts`, increase `versionCode` (required for every update). `versionName` comes from the tag.
2. Commit, push, and wait for CI to pass.
3. Tag and push:

```bash
git tag -a v1.0.0 -m "NewsFlow 1.0.0"
git push origin v1.0.0
```

The workflow builds, verifies and attaches the APK and AAB to a GitHub Release with generated notes.
Nothing is uploaded to Google Play.

## 7. Download the APK and AAB
- **Releases:** repository page > **Releases** > the version > **Assets**.
- **CI or manual runs:** **Actions** > the run > **Artifacts** (downloads as a ZIP; you must be signed in).
  Artifacts expire: 14 days for CI, 30 for release.

The APK installs on a phone. The AAB is for Play Console upload. A debug-signed install must be uninstalled
before installing the release APK. `mapping-*.txt` in the release artifact decodes crash traces; keep it.

## 8. Troubleshooting
Open the failed run, then the first red step.

| Message or symptom | Fix |
|---|---|
| `Missing gradlew` (or another file) | Step 0. Check the file is committed: `git ls-files` |
| `signing.gradle is not applied` | Add the `apply` line at the end of `app/build.gradle.kts` |
| `Secret ... is missing` | Step 4. Secrets are not passed to workflows from forks |
| `Cannot open the keystore` | Re-encode the file; check password and alias |
| `requires Java NN` or unsupported class version | Add repository **variable** `JAVA_VERSION` with that number |
| Wrapper validation failed | Regenerate with `./gradlew wrapper`, after checking where the jar came from |
| Unresolved reference / KSP errors | Compare dependencies and plugins with RELEASE.md; KSP must match Kotlin |
| Lint failed | Download `newsflow-ci-reports` and open the HTML lint report |
| `versionName does not match tag` | The `apply` line must come after the `android { }` block |
| Release step returns 403 | Check organization policy and tag rules allow the workflow to write contents |
| Workflow did not start for a tag | The workflow file must be in the tagged commit; tag must start with `v` |

To redo a failed tag after a fix:

```bash
git tag -d v1.0.0
git push origin :refs/tags/v1.0.0
git tag -a v1.0.0 -m "NewsFlow 1.0.0"
git push origin v1.0.0
```

Do this only for a version nobody has downloaded; otherwise tag `v1.0.1`.

## Before distributing
Read [RELEASE_GUIDE.md](../RELEASE_GUIDE.md): feed and publisher permissions, the privacy policy,
placeholder publisher details and the target API level are still open items.
