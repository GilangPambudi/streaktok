# StreakTok

Android app that sends one message a day to chosen TikTok chats so streaks do not break.
Private, sideloaded, used on one phone.

Based on [Jon2G/TiktokStreakSaver](https://github.com/Jon2G/TiktokStreakSaver) (MIT):
its sending engine was translated from C# (.NET MAUI) to Kotlin, and `tiktok_automation.js`
is used unchanged. The UI is new: Jetpack Compose with Material 3 Expressive.

## Install

1. Open the latest run in **Actions** (or a tagged **Release**) and download `StreakTok-*.apk`.
2. Install it on the phone and allow installs from that source.
3. Follow the onboarding: log in to TikTok, allow notifications, set the battery to unrestricted.
4. Add chats in the **Chats** tab.

Every build is signed with the same key, so a new APK installs over the old one and keeps
the login and the chat list.

## How it works

An exact alarm (default every 23 hours) starts a foreground service. The service checks the
network, opens `tiktok.com/messages` in a hidden WebView with the saved login, and injects
`app/src/main/assets/tiktok_automation.js` once per chat. Chats already messaged today are skipped.
Failures retry hourly, up to 3 times a day; after that a high-priority notification asks for a
manual send.

## Build

CI builds every push to `main` (`.github/workflows/build.yml`). Tags `v*` also publish a GitHub
Release. Locally: `./gradlew assembleRelease` (JDK 17+, Android SDK 36).

## License

MIT, see [LICENSE](LICENSE). TikTok is a trademark of its owner; StreakTok is not affiliated with TikTok.
