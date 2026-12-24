# BookZ (Android)

Offline book reader for Android — Kotlin / Compose.

- Display: **BookZ**
- Package: `app.books`
- Formats: epub, txt, html, fb2 (+ fb2.zip), pdf, audiobooks
- Highlights and bookmarks stay on the device; ZIP export is optional

Reader engine: internal HTML spine + WebView.

```bash
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:connectedDebugAndroidTest
```

Release signing uses a local `keystore.properties` that is not stored in git.
