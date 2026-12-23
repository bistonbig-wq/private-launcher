# Private Launcher

A small Android launcher project with a calculator and a PIN-protected list of apps. Apps selected in the private area are removed only from this launcher's home list. They remain visible in Android Settings and in other launchers; ordinary apps cannot hide other packages system-wide.

## Build

Open this directory in Android Studio with Android SDK Platform 35 installed, then build the `app` debug variant. Alternatively, with Gradle 8.7 and the Android SDK installed, run:

```sh
gradle assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. To update an existing installation manually, build and sign every update with the same signing key. Keep release signing keys private; a debug APK is for testing, not distribution.

Every push to `main` builds a release APK, signs it with the same PKCS#12 release key, names it `private-launcher.apk`, and publishes it as a GitHub Release. The app version is `1.0.10`; release tags also include the workflow run number so repeated pushes do not overwrite a tag. Download the latest APK from the repository's **Releases** page.

The workflow requires the repository Actions secrets `ANDROID_SIGNING_KEY` (base64-encoded PKCS#12 keystore) and `ANDROID_SIGNING_PASSWORD`. The keystore must use the alias `private-launcher`; keep it backed up securely because all updates need the same key. Builds fail rather than publishing an APK with a different signing key if either secret is missing. From a trusted computer, add the secrets without putting their values in the repository:

```sh
base64 -w 0 private-launcher-release.p12 | gh secret set ANDROID_SIGNING_KEY --repo bistonbig-wq/private-launcher
cat private-launcher-signing-password.txt | gh secret set ANDROID_SIGNING_PASSWORD --repo bistonbig-wq/private-launcher
```

After installing, choose **Private Launcher** as the Home app. On first launch, set a PIN of at least six digits. Open Calculator, enter the PIN, and tap `=` to access the private app list.

Open **Settings** and tap **Check for updates** to check the latest GitHub Release. If a newer version is available, the app downloads `private-launcher.apk` and opens Android's package installer. Android may ask you to allow installs from this app.

The home screen shows a live clock, an app-icon grid, wallpaper color presets or a selected gallery image, plus controls for dimming, icon size, columns and labels. Settings can also protect selected apps with a separate app-lock password; passwords are salted and hashed on-device rather than stored in plain text. Opening a locked app shows an access-denied screen; **Request Access** opens a full password keyboard. Tapping **Send** opens the app only when the password is correct; incorrect entries get no response, and no request is sent to a server.
