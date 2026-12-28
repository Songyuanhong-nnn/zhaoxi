# 朝夕 Zhaoxi

<div align="center">

<img src="docs/assets/img/cover-16x9.jpg" alt="朝夕 Zhaoxi" width="100%" />

**Turn one sentence into a schedule, focus like you are in a tiny town, and make each day your own work.**  
A local-first planner, habit and focus app: native Android + cross-platform web PWA + Windows desktop.

[![Release](https://img.shields.io/github/v/release/Songyuanhong-nnn/zhaoxi?color=0E7C74&label=release)](https://github.com/Songyuanhong-nnn/zhaoxi/releases/latest)
[![Platform](https://img.shields.io/badge/platform-Android%208.0%2B%20%C2%B7%20Web%20%C2%B7%20Windows-2BC0AE)](https://songyuanhong-nnn.github.io/zhaoxi/)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.2-7F52FF)](https://kotlinlang.org)

**Languages:**
[简体中文](README.md) · **English** · [日本語](README.ja.md) · [한국어](README.ko.md) · [Deutsch](docs/readme/de.md) · [Français](docs/readme/fr.md) · [Español](docs/readme/es.md) · [Русский](docs/readme/ru.md)

[Download APK](https://github.com/Songyuanhong-nnn/zhaoxi/releases/latest) · [Open web app](https://songyuanhong-nnn.github.io/zhaoxi/webapp/) · [Website](https://songyuanhong-nnn.github.io/zhaoxi/) · [Changelog](CHANGELOG.md)

</div>

---

## What is this

Zhaoxi is a **local-first** planner and focus app. Drop in one sentence and four deterministic gates turn it into homework / exam / meeting / task with dates and times. Today, Calendar, Focus and Me work together, and your data stays on your device — no sign-up, works offline.

- **One-sentence capture**: time, target, type and reminder gates; handles colloquial speech, relative dates, time ranges and deadlines
- **Today & Calendar**: today agenda, week strip, adaptive month calendar, smart planning, separate ledger tab
- **Habits & widget**: habit calendar + 4×4 home-screen widget you can check in without opening the app
- **Focus · Pixel Town**: work at the workshop to earn coins; 8 generative residents with schedules, memory and chat
- **Timetable & exams**: built-in offline OCR extracts timetable grids and exam tickets from photos
- **Tools in one place**: English spelling, daily English news, matrix tool, float translator and diary
- **Remote & file transfer**: trackpad remote plus photo / video / document transfer over the same Wi-Fi, hotspot or Bluetooth
- **Optional AI & MCP**: bring your own OpenAI-compatible model, or let your phone assistant read and write schedules over MCP

## Main features

| Module | What it does |
|---|---|
| Smart capture | Four gates (time / target / type / reminder) for spoken input, relative dates, ranges, deadlines |
| Today & Calendar | Agenda sorted by urgency, swipeable week strip, month view, smart planning, ledger |
| Habits & widget | Habit tags and check-in calendar; 4×4 widget with per-column tabs and confirmation |
| Focus · Town | Workshop timer earns coins; 8 residents with memory, schedules, chat and affinity; shared focus rooms |
| Timetable & exams | Offline OCR for timetable grids and exam tickets; classes and exams appear in Calendar and Today |
| Tools | Phone remote & file transfer, spelling, daily news, matrix simplifier, float translator, diary |
| File transfer | Separate file channel (TCP 47812 / Bluetooth), up to 2 GB, SHA-256 checked, both directions |
| Update & backup | In-app GitHub Release check and install; JSON export / import backup |

## What's new in v2.14.0

- **Shared pixel town across Android, Web & PC**: host or join a LAN world (Android, browser or Windows PC can all host), or join a cloud room code. Every user controls an own NPC on a 1280×820 map with 12 detailed farms, 58 interactive hotspots, birthday NPCs and exact festival dates. Open "进入共享世界" on the web to play.
- **Real GitHub Star verification**: public lookup of a user's starred repos (query only), plus personal verification via a temporary GitHub token (never persisted) and server-side deduplication per GitHub ID and account before granting +20 coins.
- **Focus & polish**: 12 mixable white-noise timbres with timer; animated 2048 tile slides/merges/pop-ins, Schulte variants and leaderboards; flatter Today header, moved-up courses/weather/tasks, English & dinner side by side; assistant features embedded into task details, map picker, ledger and capture; pure zero-sample onboarding for new users and past tasks filed as history; animated dialogs and screen transitions.
- **Beginner Amap (Gaode) API key guide**: 5-step illustrated walkthrough for a Web Service key with live connection test and error-code hints.

## What's new in v2.14.0

- **Simpler Today & Calendar**: weather + daily goal merged into one hero card (with plain-language cushion explanation); Today agenda shows only two cards (nearest process & nearest task, birthdays first, completed hidden, only nearest auto-expanded); Health/English/Dinner merged into one collapsible block; interest-based news & knowledge feed; Calendar has tight Calendar | Ledger tabs with History and phone-calendar sync tucked into top-right controls.
- **Noun titles & AI quotas (key stays server-side)**: local NLP noun-style title cleanup; cloud Agnes AI deep parsing free **2×/day per user** (local parsing always free & unlimited) and low-confidence (<85%) photo OCR AI verification free **4×/month per user** (text-only, desensitized, auto-refund on failure). Extra credits via **invite codes** or **credit packages** (server-side dedup & idempotent fulfillment).
- **Conflict prompts, advance alarms & AI assistant bridge**: overlap/duplicate confirmation (keep / replace / delete), advance reminders (10m / 30m / 1h / 1d), share-to-parse, long-press "process text", clipboard import and AI memory export prompt.
- **External MatrixReducer & dual focus modes**: matrix tool removed from APK and installed from MatrixReducer GitHub Releases (SHA-256 verified); switch between minimal Classic Focus (forced mode / whitelist folded in settings) and Town mode (one-tap timer above map); white-noise uncheck stops immediately without crashes; photo memories from task details into Memory Hall; avatar photo & rename; fixed task-visibility scroll and settings transition jitter. JUnit **267** tests pass.

## Download & usage

### Download

| Platform | How | Notes |
|---|---|---|
| Android | [`zhaoxi-v2.14.0.apk`](https://github.com/Songyuanhong-nnn/zhaoxi/releases/latest) | Android 8.0+, arm64-v8a, ~19.0 MB, offline OCR included |
| Windows | `zhaoxi-pc-v2.14.0.exe` (Releases) | Double-click; opens the same web app in an Edge / Chrome app window |
| iPhone / iPad | Open the [web app](https://songyuanhong-nnn.github.io/zhaoxi/webapp/) → Share → Add to Home Screen | PWA, works offline; build the iOS source package with Xcode for a native shell |
| Any OS | Open the [web app](https://songyuanhong-nnn.github.io/zhaoxi/webapp/) in a browser | Cross-platform PWA; shares the same Wi-Fi focus room with Android |

### Three steps to start

1. Install and open; finish the first-run permission check (notifications / exact alarms / background — can be done later)
2. Tap the orange + button, drop in one sentence, review the parsed items and add them to your schedule
3. Open Me → Tools for the habit calendar, widget, spelling, phone remote and file transfer

## Screenshots

| Today | Tools | Focus |
|---|---|---|
| <img src="docs/assets/img/shot-today.jpg" width="240" /> | <img src="docs/assets/img/shot-me.jpg" width="240" /> | <img src="docs/assets/img/shot-focus.jpg" width="240" /> |

## More

- **Data & privacy**: Everything is stored on-device by default. AI and MCP are optional. Export a JSON backup to move devices.
- **Platform limits**: Enforced focus in the web app is limited by the browser sandbox (tab switches are logged). iOS is PWA or self-signed source. HarmonyOS NEXT cannot install Android APK.
- **Build**: `gradle :app:testDebugUnitTest` runs 267 unit tests; `gradle :app:assembleRelease` builds the APK. Web app lives in `webapp/` (Node 18+, `node webapp/server.mjs` starts a LAN room).
- **Stack**: JDK 21 · Gradle 8.13 · AGP 8.12 · Kotlin 2.2 · Jetpack Compose; minSdk 26, targetSdk 35.
- **Changelog**: See [CHANGELOG.md](CHANGELOG.md) for every release. Current version: v2.14.0.

---

Author: Banana · [GitHub](https://github.com/Songyuanhong-nnn)
