<div align="center">

<img src="docs/logo.png" alt="StreakTok logo" width="128">

# StreakTok

**An Android app that sends one message a day to chosen TikTok chats so streaks do not break.**

[![Build](https://img.shields.io/github/actions/workflow/status/GilangPambudi/streaktok/build.yml?branch=main&style=flat-square&label=Build)](https://github.com/GilangPambudi/streaktok/actions/workflows/build.yml)
![Android 8+](https://img.shields.io/badge/Android-8%2B%20(API%2026)-1B7F5C?style=flat-square)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=flat-square)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue?style=flat-square)](LICENSE)

[Download APK](https://github.com/GilangPambudi/streaktok/releases/latest) · [Features](#features) · [How it works](#how-it-works) · [Build](#build)

</div>

---

A personal tool: private, sideloaded and used on one phone.

Based on [Jon2G/TiktokStreakSaver](https://github.com/Jon2G/TiktokStreakSaver) (MIT). Its sending engine was translated from C# (.NET MAUI) to Kotlin, and `tiktok_automation.js` is kept close to upstream, with small changes marked `// StreakTok:`. The UI is new: Jetpack Compose with Material 3 Expressive.

## Features

- **Home**: today's progress, a health status for the last run, the next scheduled run, **Send now** and **Retry failed**.
- **Chats**: add the TikTok chats that should get a daily message, and import or export the list.
- **History**, plus a log of every run that can be exported.
- **Schedule**: an interval (every 23 hours by default) or any number of set times a day; each chat can follow it or use its own send times.
- **Settings**: change the schedule and log in or out of TikTok.
- **Update app** in Settings: checks the latest GitHub Release when tapped, shows its notes, downloads the APK with progress, verifies its SHA-256 and opens Android's install screen. Nothing is checked in the background.
- Floating pill navigation: every tab gets an equal slot and one full-slot indicator slides between them. A classic Material bar is available in Settings.
- Onboarding that walks through the TikTok login, notification permission and battery settings.
- English and Indonesian.

## Install

1. Open [Releases](https://github.com/GilangPambudi/streaktok/releases/latest) and download `StreakTok-*.apk`. Every build on `main` is published there.
2. Install it on the phone and allow installs from that source.
3. Follow the onboarding: log in to TikTok, allow notifications, set the battery to unrestricted.
4. Add chats in the **Chats** tab.

Every build is signed with the same key, so a new APK installs over the old one and keeps the login and the chat list. Later updates can be installed from **Settings → Update app**.

## How it works

Runs are triggered by exact alarms, from the app-wide schedule or a chat's own send times. When a run is due, a foreground service checks the network, opens `tiktok.com/messages` in a hidden WebView with the saved login, and injects `app/src/main/assets/tiktok_automation.js` once per chat that is due. Chats already messaged today are skipped. If a chat gets no answer within 4 minutes, the inbox is reloaded before the next chat so two scripts never run at once. Failures retry hourly, up to 3 times a day (stopping a run by hand does not count); after that a high-priority notification asks for a manual send.

To see what the engine sees, **Log → Open TikTok** opens TikTok in a visible WebView with the same session and desktop layout. Every page opened there is written to the log, and **Record page** writes a snapshot of the page's structure (data-e2e markers, profile links, the message box) for fixing the automation script when TikTok changes its inbox.

## Build

CI builds every push to `main` and `dev` (`.github/workflows/build.yml`). Builds on `main` are published as GitHub Releases (`build-N`), so the newest APK is always under Releases → Latest; `dev` builds only keep the APK as a workflow artifact. A named version is released by dispatching the workflow with a `version` input (for example `v1.1.0`, optional `notes`); the version becomes the app's versionName and the action creates the tag. Every release carries `StreakTok-*.apk` and `StreakTok-*.apk.sha256`, which the in-app updater checks. Locally: `./gradlew assembleRelease` (JDK 17+, Android SDK 36).

## License

MIT, see [LICENSE](LICENSE). TikTok is a trademark of its owner; StreakTok is not affiliated with TikTok.
