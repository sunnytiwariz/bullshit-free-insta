# Developer guide

[Installation and download](../README.md) · [Privacy](HELP.md)

## Source

- [MainActivity](../app/src/main/java/dev/still/instafocus/MainActivity.java) shows setup status, links to Lite and opens Android settings on request.
- [TabGuard](../app/src/main/java/dev/still/instafocus/TabGuard.java) scopes navigation checks to Lite. It maintains at most two touch-blocking accessibility windows.
- [Tabs](../app/src/main/java/dev/still/instafocus/Tabs.java) matches control labels, IDs and bounds in screen pixels. It requires a Home anchor and other aligned navigation items, with no hardcoded tab positions.
- [Service configuration](../app/src/main/res/xml/guard.xml) restricts event delivery to com.instagram.lite.

## Build

Use JDK 17, Android SDK 35 and Gradle 8.10.2. Run the commands below from the project root.

```sh
gradle :app:assembleDebug
```

The debug APK is in app/build/outputs/apk/debug/. The [manual workflow](../.github/workflows/android.yml) also builds a debug artifact. A debug build uses a different signing key and cannot replace the signed download in place. No signing keys are committed.

## Verify and test

```sh
(cd downloads && sha256sum -c SHA256SUMS)
mkdir -p build/test-classes
javac -d build/test-classes app/src/main/java/dev/still/instafocus/Tabs.java tests/TabChecks.java
java -cp build/test-classes dev.still.instafocus.TabChecks
```

The signed download was built with Android SDK tools. The [offline checks](../tests/TabChecks.java) exercise label matching and synthetic phone, tablet, landscape and side-rail layouts. They cannot verify the accessibility tree of a particular Lite build.

## Device test checklist

- With the service disabled, confirm Lite works normally. Enable it from the setup screen.
- Check the main row in portrait and landscape. Only Reels and Explore should be covered.
- Open Stories, Add to Story, a DM, the share sheet and a profile. Check that those controls work and no duplicate navigation appears.
- Switch to another app, rotate and return. Confirm no cover remains elsewhere.
- Disable the service. Both buttons should be usable again.
