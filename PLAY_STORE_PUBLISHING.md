# Steps for Publishing OpenSMS Organizer to Google Play Store

This guide walks through every step required to publish **OpenSMS Organizer** as a native Android app on the Google Play Store, including the mandatory **Default SMS Handler** policy review.

---

## 1. Finalize Your Package ID (`applicationId`) Before First Upload

Google Play **permanently locks** an app's package ID after your very first upload.

- Current value in `android/app/build.gradle.kts`: `applicationId = "com.opensmsorganizer.app"`
- If you prefer a permanent branded package ID (for example, `com.pankajminda.opensms`), update `applicationId` in `android/app/build.gradle.kts` **before** creating the app entry in Play Console.
- Remember to increment `versionCode` (currently `20`) and `versionName` (currently `"1.9.0"`) for every subsequent Play Store release.

---

## 2. Set Up a Google Play Developer Account

1. Register at [Google Play Console](https://play.google.com/console) ($25 USD one-time registration fee) and complete developer identity verification.
2. **Personal vs. Organization accounts**:
   - **Personal accounts**: Google Play requires running a **Closed Test with at least 12 opted-in testers for 14 consecutive days** before you can apply for Production access.
   - **Organization accounts** (with a verified D-U-N-S number): Can publish directly to Production without the 12-tester / 14-day closed testing requirement.

---

## 3. Create an Upload Keystore & Build a Signed `.aab`

Google Play requires an **Android App Bundle (`.aab`)**, not an `.apk`.

### A. Generate an Upload Keystore (One-Time)
Store this keystore file and its passwords in a secure password manager or encrypted backup — never commit it to Git.

```bash
keytool -genkeypair -v \
  -keystore opensms-upload.jks \
  -keyalg RSA -keysize 2048 \
  -validity 10000 \
  -alias opensms
```

### B. Build the Signed Release App Bundle
**Option 1 — Android Studio:**
1. Open the `android/` folder in Android Studio.
2. Go to **Build → Generate Signed App Bundle / APK → Android App Bundle**.
3. Select `opensms-upload.jks`, enter your alias and passwords, and select the `release` build variant.

**Option 2 — Command Line (inside `android/`):**
```bash
export ANDROID_KEYSTORE_PATH="/path/to/opensms-upload.jks"
export ANDROID_KEYSTORE_PASSWORD="your-keystore-password"
export ANDROID_KEY_ALIAS="opensms"
export ANDROID_KEY_PASSWORD="your-key-password"

gradle testDebugUnitTest
gradle bundleRelease
```

The signed bundle (with R8 minification and resource shrinking enabled) will be generated at:
`android/app/build/outputs/bundle/release/app-release.aab`

> **Tip:** Enroll in **Play App Signing** when Play Console prompts you during your first release. Google safely manages the final distribution signing key while your local keystore serves as your upload key.

---

## 4. Prepare Store Listing Assets & Privacy Policy

### Required Graphic & Text Assets
- **App Name**: `OpenSMS Organizer`
- **Short Description** (up to 80 characters) & **Full Description** (up to 4,000 characters)
- **App Icon**: `512 × 512 px`, 32-bit PNG
- **Feature Graphic**: `1024 × 500 px`, PNG or JPEG
- **Screenshots**: Minimum 2–4 clean phone screenshots (Inbox, Finance Passbook, Smart Reminders, Offers / Rules & Settings)

### Privacy Policy URL *(Mandatory)*
Because the app requests SMS and Contacts permissions, Google Play requires a publicly accessible Privacy Policy URL (for example: `https://github.com/pankajminda/opensms-organizer-android/blob/main/PRIVACY.md`, or hosted via GitHub Pages). Your policy clearly states:
- All SMS classification, OTP extraction, finance passbook parsing, reminders, and on-device ML run **100% locally on the user's device**.
- Zero SMS messages, contacts, financial entries, or analytics are uploaded to any server or shared with third parties.
- Backups are exported only when initiated by the user.

### Data Safety Form
In Play Console (**App content → Data safety**):
- Declare that the app does **not** collect or share any user data off-device.

---

## 5. Complete the Restricted SMS Permissions Declaration

Because `android/app/src/main/AndroidManifest.xml` declares `READ_SMS`, `RECEIVE_SMS`, `SEND_SMS`, `RECEIVE_MMS`, and `RECEIVE_WAP_PUSH`, Google Play requires a **Permissions Declaration Form** review:

1. In Play Console, navigate to **App content → Sensitive permissions and APIs → SMS and Call Log permissions**.
2. Select **Default SMS handler** as the core functionality.
   - OpenSMS Organizer already implements all required `ROLE_SMS` components in `AndroidManifest.xml` (`SMS_DELIVER`, `WAP_PUSH_DELIVER`, `RESPOND_VIA_MESSAGE`, and `sms`/`smsto`/`mms`/`mmsto` SEND/SENDTO intent filters).
3. **Record an unlisted YouTube demo video** (30–60 seconds) showing:
   - Launching OpenSMS Organizer and setting it as the phone's **Default SMS app**.
   - Sending and receiving a real SMS message.
   - Automatic categorization (Personal / Transactions / Promotions / Spam) and OTP / Reminders features working locally.
4. Paste the unlisted YouTube link into the Permissions Declaration Form.

> **Important Note on `SCHEDULE_EXACT_ALARM`:** `AndroidManifest.xml` currently includes `android.permission.SCHEDULE_EXACT_ALARM`. Google Play strictly reviews exact-alarm declarations — either explain clearly that it powers user-scheduled SMS sending and timely bill/travel reminders, or remove the permission if WorkManager scheduling is sufficient for your release.

---

## 6. Complete App Content Checklists

Inside Play Console under **Policy and programmes → App content**, complete:
- **App Access**: All functionality is available without special login credentials.
- **Ads**: No, the app does not contain ads.
- **Content Rating**: Complete the IARC questionnaire (typically rated **Everyone / PEGI 3**).
- **Target Audience**: Select appropriate age groups (e.g., 13+ or 18+ to avoid Family Policy requirements).
- **Financial Features**: Clarify that the app only parses local SMS alerts on-device and does not process payments, provide loans, or connect to bank accounts.

---

## 7. Upload, Test & Submit for Production

1. **Internal Testing (Recommended First)**: Upload `app-release.aab` to the **Internal testing** track to verify installation, Default SMS prompt, notifications, and backups on your own devices right away.
2. **Closed Testing (Required for Personal Accounts)**:
   - Create a **Closed testing** release with the same signed `.aab`.
   - Invite at least **12 testers** by email and have them opt in and keep the app installed for **14 consecutive days**.
3. **Production Release**:
   - Once closed testing is complete (or immediately on an Organization account), promote the release to **Production**, add release notes, and click **Send changes for review**.
   - Initial review for Default SMS apps typically takes **2–7 days**.

---

## Pre-Submission Quick Checklist

- [ ] Final `applicationId` confirmed before first upload
- [ ] `versionCode` and `versionName` updated in `android/app/build.gradle.kts`
- [ ] `gradle testDebugUnitTest` passes with zero failures
- [ ] Signed `app-release.aab` built with permanent upload keystore (keystore backed up safely)
- [ ] Public Privacy Policy URL live and linked in Play Console
- [ ] Store listing icon (`512×512`), feature graphic (`1024×500`), and screenshots uploaded
- [ ] Data Safety form completed ("No data collected or shared")
- [ ] Default SMS Handler Permissions Declaration + unlisted YouTube demo video submitted
- [ ] `SCHEDULE_EXACT_ALARM` justified or removed
- [ ] Closed testing completed (12 testers × 14 days for Personal accounts) and submitted to Production
