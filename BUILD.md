# Building Visual Archive

## 1. Prerequisites

- **JDK 21** (Eclipse Temurin 21 recommended — required by AGP 9.1.1 & Gradle 9.3.1)
- **Android SDK** (Compile SDK 36.1, Min SDK 24)
- **Gradle 9.3.1** (`./gradlew` or system Gradle)

---

## 2. Local Commands

Run all unit & Robolectric tests:
```bash
./gradlew :app:testDebugUnitTest
```

Build a personal Debug APK:
```bash
./gradlew :app:assembleDebug
```
Output: `app/build/outputs/apk/debug/app-debug.apk`

Run Android Lint:
```bash
./gradlew :app:lintDebug
```

---

## 3. Automated Builds via GitHub Actions

Push this project to your GitHub repository (e.g. **`visual-archive`**) using Google AI Studio's GitHub integration menu.

The workflow in `.github/workflows/android-build.yml` runs automatically on every push to `main` and via manual **Actions → Android Build & Test → Run workflow**:

1. Sets up JDK 21 and Android SDK (including API 36.1 and license acceptance).
2. Runs `./gradlew :app:testDebugUnitTest`.
3. Runs `./gradlew :app:lintDebug`.
4. Builds `app-debug.apk` and publishes **`visual-archive-debug-apk`** as a downloadable workflow artifact.
5. Preserves test and lint reports in **`build-diagnostics-logs`** even on failure.

### Signed Release APK & AAB (Optional)

Never commit `.jks` / `.keystore` files or passwords into Git. To enable signed release builds in GitHub Actions, configure these repository secrets under **Settings → Secrets and variables → Actions**:

- `KEYSTORE_BASE64`: Base64-encoded upload keystore (`base64 -w 0 my-upload-key.jks`)
- `STORE_PASSWORD`: Keystore store password
- `KEY_PASSWORD`: Key password for alias `upload`

Then trigger **Run workflow** with `build_release: true`.
