# SMM TEN

Native Android app for [smmten.com](https://smmten.com) — same-to-same copy of the
website mobile view (top bar + hamburger drawer, no bottom bar).

- Package: `com.smmten.app`
- App Manager (push, popups, updates, device footprint): https://app.smmten.com
- Build: GitHub Actions (`.github/workflows/build-apk.yml`) builds the APK and
  publishes it as a direct asset on GitHub Releases.
- Firebase: drop `google-services.json` into `app/`; the google-services
  plugin applies automatically when the file exists.
