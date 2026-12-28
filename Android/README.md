# Android build

The Android app is generated in GitHub Actions from the static PWA in `../WebApp` (Capacitor 7). It is **not** deployed anywhere else; the APK is the product.

## What happens on every commit to `main`

1. The **Build Android APK** workflow builds a permanently signed release APK (`versionCode` = workflow run number).
2. The APK is attached to a GitHub Release tagged `build-<run number>` (the newest 10 releases are kept) and also uploaded as the `fancy-steel-invoice-android-release` workflow artifact.

You can also run it by hand from the **Actions** tab (**Run workflow** on `main`).

Required repository secrets: `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`. Always sign with the same keystore, otherwise Android refuses to update an installed app.

## First install

Download `fancy-steel-invoice.apk` from the latest **Release** and install it (Android may ask you to allow installs from your browser / file manager).

## In-app updates

When the app opens (and each time it returns to the foreground) it checks the latest GitHub Release. If that build number is higher than the installed one, a **⬇ Update available – tap to update** button appears at the top of the app. Tapping it downloads the APK, shows progress, and opens Android's installer.

- The first time, Android sends you to the **Install unknown apps** setting for this app. Turn it on, go back, and tap Update again.
- The update check reads the public GitHub API without a token, so it only works while the repository (and its releases) are **public**.
- Update files are only accepted from `github.com` / `*.githubusercontent.com` over HTTPS, and must be an APK for this same app id.
- The in-app update needs the new build to be installed once by hand; builds made before this feature existed cannot update themselves.

## Notes

- The app bundles the current `WebApp/` files inside a Capacitor WebView; it does not depend on any website.
- Browser localStorage is isolated per app. Bills and customer data from Chrome/the web PWA do **not** appear in the Android app. Updating the app in place keeps its data.
- Files: `AppUpdatePlugin.java` (download + install), `SaveInvoicePlugin.java` (save PNG to Downloads), `native-share-entry.js` (JS bridge), `patch_manifest.py` (adds the install permission in CI).
