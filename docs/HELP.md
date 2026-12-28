# Help and privacy

[Back to installation](../README.md)

### Where are my messages and Stories?

Open the official **Instagram Lite** app. Its own Home screen, Story composer and inbox are the ones you use. Bullshit Free Insta is just the setup screen for the optional filter. It does not import your old web session. If you want to remove old local data, clear the companion’s storage in Android app settings before setup.

### Why do I still see the buttons?

Check that you opened Instagram **Lite** and turned on the service. The regular Instagram app is outside its scope. The filter looks for familiar navigation labels or IDs and position, including Home and neighboring controls. English and Hindi labels are supported on a best-effort basis. Missing or changed labels may leave one or both buttons visible. A screen rotation or a change of apps can briefly show or leave a cover while it rechecks the window. The cover uses the system light or dark theme, which can differ from Lite.

### Why am I missing Search?

Some Lite layouts put Explore behind a tab labeled Search. When there is no separate Explore button, the filter covers that shortcut. If you need it or see a misplaced cover, disable **Bullshit Free Insta · Hide tabs** in Android Accessibility settings. Search fields in DMs are left alone.

### What does Accessibility allow?

Android grants powerful screen access. Enable it only if you trust this build. Accessibility events are scoped to the official Lite package. The service checks the active window’s package before inspecting navigation bounds, view IDs and accessibility descriptions. It puts up to two small, opaque, touch-blocking covers over matching buttons. It removes them when it detects that Lite is no longer active.

The APK requests no internet, camera, microphone, contact or storage permission. The filter does not request typed text, take screenshots, save screen data, send analytics, simulate clicks or go Back. Instagram handles your account and media.

If Android restricts the service, leave it off. The official app will still work without it. See [Android’s explanation of restricted settings](https://support.google.com/android/answer/12623953).

This project is independent of Meta and Instagram.
