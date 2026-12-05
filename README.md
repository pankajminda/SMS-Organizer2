# OpenSMS Organizer

**A privacy-first, 100% on-device intelligent SMS organizer for Android.**

[![License: Apache 2.0](https://img.shields.io/badge/License-Apache_2.0-1A73E8.svg)](LICENSE)
[![Platform: Android 8.0+](https://img.shields.io/badge/Android-8.0%2B_(API_26%2B)-34A853.svg)](#getting-started)
[![Target SDK: Android 15](https://img.shields.io/badge/Target_SDK-Android_15_(API_35)-1F1F1F.svg)](#tech-stack)
[![Privacy: 100% On-Device](https://img.shields.io/badge/Privacy-100%25_On--Device-0B8043.svg)](#privacy-promise)

OpenSMS Organizer replaces cluttered default messaging inboxes with a calm, structured Android SMS client built in Kotlin and Jetpack Compose. It automatically sorts messages into **Personal**, **Transactions**, **Promotions**, and **Spam**, extracts **OTPs** for one-tap copying, builds an automatic **Finance Passbook**, tracks **bill & e-Mandate reminders**, and collects genuine deals in an **Offers Vault** — all offline on your phone.

---

## Privacy Promise

Your text messages contain your bank balances, one-time passwords, travel itineraries, and personal conversations. OpenSMS Organizer is designed from the ground up so **your SMS data never leaves your device**:

- **Zero cloud servers** — No message text, sender ID, OTP, or financial entry is ever uploaded or synced to an external backend.
- **Zero telemetry or ad SDKs** — No analytics trackers, advertising libraries, or behavioral profiling.
- **100% on-device intelligence** — Every rule, financial parser, phishing check, and Naive Bayes machine-learning update runs locally on your Android CPU.
- **User-owned backups** — Export and restore standard Android SMS Backup & Restore XML files whenever you choose.

---

## Features

### Smart Inbox & On-Device Classification
- **Automatic 4-Bucket Sorting**: Cleanly separates **Personal**, **Transactions**, **Promotions**, and **Spam** with a Material 3 inbox layout and dark/light theme support.
- **Hybrid Rule + On-Device ML Engine**: Combines deterministic financial/DLT parsing with an adaptive on-device Naive Bayes classifier that learns immediately whenever you recategorize a sender or thread.
- **Carrier & DLT Awareness**: Understands Indian TRAI DLT headers (`-S`, `-T`, `-P`, `-G`), bank SIM-binding verification traffic, and saved contact matching to avoid false positives.
- **Custom Routing Rules**: Define your own keyword or sender rules to auto-route specific threads into any category.

### Instant OTP & Security Protection
- **One-Tap OTP Extraction**: Detects verification codes in incoming messages and surfaces a quick-copy action in both the notification shade and inbox.
- **Lock-Screen Privacy**: Optional redaction hides sensitive OTP and banking previews on your lock screen.
- **Auto-Delete Expired OTPs**: Automatically cleans up verification codes after 24 hours (or a custom retention window) to keep your inbox tidy.
- **Link & Phishing Safety Analyzer**: Flags suspicious shortlinks, lookalike banking domains, and high-risk spam senders before you tap.

### Finance Passbook
- **Automatic Expense & Balance Ledger**: Parses UPI transfers, credit card charges, debit card spends, account credits, and available balances across major banks and card issuers (including HDFC, ICICI, SBI, Axis, Kotak, Tata Card, SBI Card, OneCard, AU Bank, Amex, and more).
- **Merchant Grouping & Monthly Summaries**: Inspect total debits, credits, net cashflow, and per-account running balances without manually entering a single expense.

### Smart Reminders Hub
- **Never Miss a Payment or Trip**: Automatically detects credit card due dates, e-Mandate / SiHub debit approvals, utility bills, flight check-ins, train PNRs, and courier deliveries.
- **Proactive Alerts**: Schedules local WorkManager notifications ahead of due dates with quick **Mark Done** and **Snooze** actions.

### Offers Vault
- **Real Deals Only**: Extracts genuine coupon codes, percentage/flat discounts, and expiry windows from promotional messages while keeping credit card payment reminders and bank statements strictly out of your offers list.

### Modern Native Android Messaging
- **Full Default SMS App Support**: Send and receive SMS natively with Dual-SIM selection, scheduled send, swipe actions, thread pinning, archiving, and sender blocking.
- **Battery-Saving Mode**: Automatically throttles non-urgent promotional/background alerts when battery drops below 20% while keeping Personal messages and OTPs instant.
- **Automated Cleanup**: Configurable retention schedules for expired OTPs, old promotions, and spam.
- **Portable XML Backup & Restore**: Import and export standard SMS Backup & Restore XML archives plus scheduled rotating local backups.

---

## Architecture Overview

```text
┌─────────────────────────────────────────────────────────────────────────┐
│                    Android Telephony & System Events                    │
│       Incoming SMS Broadcast · ContentProvider · Dual-SIM · Battery     │
└───────────────────────────────────┬─────────────────────────────────────┘
                                    │
                                    ▼
┌─────────────────────────────────────────────────────────────────────────┐
│                     On-Device Intelligence Layer                        │
│  ┌──────────────────────────┐    ┌───────────────────────────────────┐  │
│  │   SmsIntelligenceEngine  │◄──►│   On-Device Naive Bayes ML Model  │  │
│  │  • DLT & Bank Parsers    │    │  • Learns from user corrections   │  │
│  │  • OTP & Link Analyzer   │    │  • Zero cloud inference           │  │
│  │  • Finance & Reminders   │    │                                   │  │
│  └──────────────────────────┘    └───────────────────────────────────┘  │
└───────────────────────────────────┬─────────────────────────────────────┘
                                    │
                                    ▼
┌─────────────────────────────────────────────────────────────────────────┐
│                      Local Persistence & Background                     │
│   Room SQLite Database · Jetpack DataStore · WorkManager Workers        │
└───────────────────────────────────┬─────────────────────────────────────┘
                                    │
                                    ▼
┌─────────────────────────────────────────────────────────────────────────┐
│                   Jetpack Compose Material 3 UI                         │
│   Inbox · Finance Passbook · Reminders · Offers · Rules & Settings      │
└─────────────────────────────────────────────────────────────────────────┘
```

### Tech Stack

| Layer | Technology |
| :--- | :--- |
| Language | Kotlin |
| UI Framework | Jetpack Compose + Material 3 |
| Local Database | AndroidX Room (SQLite) |
| Preferences | Jetpack DataStore |
| Background Jobs | AndroidX WorkManager (reminders, auto-cleanup, scheduled send, backups) |
| Concurrency | Kotlin Coroutines & StateFlow |
| Testing | JUnit 4 fast JVM unit test suite |
| Android Compatibility | `minSdk 26` (Android 8.0) · `targetSdk 35` (Android 15) |

---

## Getting Started

### Prerequisites
- **Android Studio** (Ladybug or newer recommended)
- **JDK 17** (Temurin / OpenJDK)
- **Android SDK 35** (installed via Android Studio SDK Manager)
- **Gradle 8.9** (or use Android Studio's bundled Gradle runner)

### Open in Android Studio
1. Clone this repository:
   ```bash
   git clone https://github.com/pankajminda/opensms-organizer-android.git
   cd opensms-organizer-android
   ```
2. Open the `android/` directory in Android Studio.
3. Let Gradle sync complete, then press **Run** to install on an Android 8.0+ device or emulator.

### Build & Test from the Command Line

Run all commands from inside the `android/` directory:

```bash
# Run the fast JVM unit test suite (categorization, finance, reminders, OTP, spam)
gradle testDebugUnitTest

# Build an installable Debug APK
gradle assembleDebug

# Build a Release APK (requires signing env vars if producing a signed release)
gradle assembleRelease
```

Built APKs are generated under:
- Debug: `android/app/build/outputs/apk/debug/app-debug.apk`
- Release: `android/app/build/outputs/apk/release/app-release.apk`

### Automated GitHub Actions APK Builds

This repository includes a GitHub Actions workflow (`.github/workflows/build-android-apk.yml`) that runs on pushes to `main`/`master` and manual triggers:
1. Executes `gradle testDebugUnitTest` to verify the classification, finance, and reminder engines.
2. Builds a **signed Release APK** automatically if the following GitHub Repository Secrets are configured (`ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`), or falls back to a **Debug APK** otherwise.
3. Uploads the APK artifact and publishes a direct-download GitHub Release.

---

## Android Permissions Explained

OpenSMS Organizer requests only the standard permissions required to function as your native Android SMS app:

| Permission | Purpose |
| :--- | :--- |
| `READ_SMS` / `RECEIVE_SMS` / `SEND_SMS` | Read existing conversations, organize incoming SMS in real time, and send replies when set as your Default SMS app. |
| `READ_CONTACTS` | Display saved contact names and ensure messages from known contacts stay in your Personal inbox. |
| `READ_PHONE_STATE` | Identify active SIM cards for Dual-SIM messaging and SIM selection in the composer. |
| `POST_NOTIFICATIONS` | Show incoming message alerts with one-tap OTP copy and proactive bill/travel reminders. |

None of the data accessed through these permissions is transmitted off your device.

---

## Contributing

Contributions, bug reports, bank/carrier parser improvements, and new unit tests are welcome!

1. Fork the repository and create a feature branch (`git checkout -b fix/bank-parser-improvement`).
2. Add or update JVM unit tests in `android/app/src/test/` covering your change (especially for SMS parsing or categorization rules).
3. Run `gradle testDebugUnitTest` inside `android/` and ensure all tests pass.
4. Open a Pull Request describing the change and sample anonymized SMS formats if applicable.

---

## License & Attribution

**OpenSMS Organizer** is open-source software licensed under the **Apache License, Version 2.0**.

You are free to use, modify, redistribute, and build both personal and commercial projects from this codebase, provided you comply with the [Apache License 2.0](LICENSE) and retain the attribution notice in the [`NOTICE`](NOTICE) file.

### How to Credit

Per Section 4(d) of the Apache License 2.0, derivative works and redistributions must keep a readable copy of the `NOTICE` attribution in their source repository, documentation, or in-app About / Credits screen:

```text
OpenSMS Organizer
Copyright 2026 Pankaj Minda
Licensed under the Apache License, Version 2.0
```

---

Created by **Pankaj Minda**.
