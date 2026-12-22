# Private Launcher

A small Android launcher project with a calculator and a PIN-protected list of apps. Apps selected in the private area are removed only from this launcher's home list. They remain visible in Android Settings and in other launchers; ordinary apps cannot hide other packages system-wide.

## Build

Open this directory in Android Studio with Android SDK Platform 35 installed, then build the `app` debug variant. Alternatively, with Gradle 8.7 and the Android SDK installed, run:

```sh
gradle assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. To update an existing installation manually, build and sign every update with the same signing key. Keep release signing keys private; a debug APK is for testing, not distribution.

Every push to `main` builds an APK and publishes it as a GitHub Release. Release version codes increase with each workflow run. Download the latest APK from the repository's **Releases** page.

For stable signatures across releases, add the repository Actions secrets `ANDROID_SIGNING_KEY` (base64-encoded PKCS#12 keystore) and `ANDROID_SIGNING_PASSWORD`. The keystore must use the alias `private-launcher`; keep it backed up securely because all updates need the same key. If those secrets are absent, the workflow publishes a debug-signed APK instead; debug signing keys can change between runs, so that fallback is for fresh installs and testing, not reliable in-place updates.

After installing, choose **Private Launcher** as the Home app. On first launch, set a PIN of at least six digits. Open Calculator, enter the PIN, and tap `=` to access the private app list.
