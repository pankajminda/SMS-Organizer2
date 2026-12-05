# OpenSMS Organizer — Native Android Default SMS App (Kotlin + Jetpack Compose)

A privacy-first, 100% on-device native Android SMS client designed to replace Microsoft SMS Organizer and run as your device's **Default SMS Handler (`RoleManager.ROLE_SMS`)**.

## Default SMS App Compliance Included
Android strictly requires 4 manifest components to list an app in **Settings → Default apps → SMS app**:
1. `SmsDeliverReceiver` (`android.provider.Telephony.SMS_DELIVER`, protected by `BROADCAST_SMS`) — writes incoming multipart SMS directly into `Telephony.Sms.Inbox.CONTENT_URI`.
2. `MmsDeliverReceiver` (`android.provider.Telephony.WAP_PUSH_DELIVER`, protected by `BROADCAST_WAP_PUSH`).
3. `MainActivity` handling `ACTION_SEND` & `ACTION_SENDTO` for `sms:`, `smsto:`, `mms:`, and `mmsto:`.
4. `HeadlessSmsSendService` (`RESPOND_VIA_MESSAGE`, protected by `SEND_RESPOND_VIA_MESSAGE`) for call-decline quick SMS replies.

## Key Features
- **On-Device Categorization (`SmsIntelligenceEngine`)**: Automatically sorts SMS into Personal, Transactions, Promotions, and Spam with zero cloud API calls.
- **One-Tap OTP Notification Actions (`SmsNotificationManager`)**: Separate Android notification channels with direct **Copy OTP** and **Delete OTP** buttons in the notification shade.
- **Finance Passbook**: Extracts bank/UPI/card debits, credits, merchants, and available balances locally.
- **Smart Reminders & Offers Vault**: Auto-detects bills due, flights/train PNRs, package deliveries, and coupon codes.
- **Dual-SIM & Scheduled Send**: Supports per-SIM sending via `SubscriptionManager` + `SmsManager.createForSubscriptionId` and scheduled background delivery via `WorkManager`.
- **Auto-Cleanup Worker**: Daily `WorkManager` job to purge expired OTPs, old promotions, and spam directly from `Telephony.Sms` while protecting starred messages.
- **SMS Backup & Restore**: Local Android SMS Backup & Restore XML export/import via Storage Access Framework.

## Build & Install on an Android Phone
1. Open the `/android` folder in **Android Studio (Ladybug or newer)** with JDK 17.
2. Let Gradle sync (`compileSdk = 35`, `minSdk = 26`).
3. Connect your Android phone with USB Debugging enabled (or run an emulator) and click **Run ▶** to install the APK (`./gradlew assembleDebug`).
4. Launch **OpenSMS Organizer** and tap **Enable** on the Default SMS prompt to grant `RoleManager.ROLE_SMS`.
