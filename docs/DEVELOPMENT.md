# Developer guide

[Back to the app and download](../README.md)

## Project files

| Location | Contents |
| --- | --- |
| [downloads/](../downloads/) | Signed APK and checksum |
| [Android source](../app/src/main/java/dev/still/instafocus/) | Activity, navigation, profile lookup and URL rules |
| [focus.js](../app/src/main/assets/focus.js) | Feed filters and single-clip playback controls |
| [Resources](../app/src/main/res/) | Themes, navigation icons and launcher icon |
| [tests/](../tests/) | Java routing tests and synthetic page tests |
| [Build workflow](../.github/workflows/android.yml) | Manual GitHub Actions debug build |

## Build from source

Open the project in Android Studio with JDK 17, Android SDK 35 and a local Gradle 8.10.2 installation. From the repository root, run the following command.

```sh
gradle :app:assembleDebug
```

Find the debug APK under `app/build/outputs/apk/debug/`. Alternatively, select **Actions → Build the Android test APK → Run workflow** and download the artifact from the completed run.

The included APK was packaged with Android SDK tools. Its private signing key is excluded. A debug build signed with a different key cannot update it in place. Uninstalling clears the local session.

## Verification

The signed APK passed Android signature verification (v2 and v3). The offline suite passed 83 Java checks and 88 page checks across phone and tablet widths. Live Instagram login, playback and physical-device behavior still need testing.

To verify the packaged file on Linux, run `(cd downloads && sha256sum -c SHA256SUMS)`. To run the tests locally, use a JDK and Node.js with npm.

```sh
mkdir -p build/test-classes
javac -d build/test-classes app/src/main/java/dev/still/instafocus/Routes.java tests/RouteChecks.java
java -cp build/test-classes dev.still.instafocus.RouteChecks
npm install --no-save --no-package-lock linkedom
node tests/filters.mjs
```
