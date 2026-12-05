# Privacy Policy — OpenSMS Organizer

**Effective Date:** December 3, 2026  
**Developer:** Pankaj Minda  
**Contact:** pankaj.minda@gmail.com  
**Source Code:** [https://github.com/pankajminda/opensms-organizer-android](https://github.com/pankajminda/opensms-organizer-android)  
**License:** Apache License 2.0 (Open Source)

---

## Our Core Privacy Promise

**OpenSMS Organizer** is a 100% offline, on-device Android SMS organizer and Default SMS Handler.

- **Zero Data Collection:** We do not collect, store, rent, sell, or transmit your SMS messages, contacts, phone numbers, OTPs, financial records, reminders, or usage analytics.
- **100% On-Device Processing:** Every feature—including SMS parsing, category classification, on-device machine learning, OTP extraction, Finance passbook tracking, Smart Reminders, Offers detection, and link safety checks—runs **exclusively on your Android device**.
- **No Servers, No Tracking, No Ads:** OpenSMS Organizer does not connect to any developer-operated backend server and contains zero third-party advertising SDKs, analytics trackers, or crash-reporting telemetry.

---

## How Your Data Is Processed Locally

All message intelligence is performed strictly within your device's private app sandbox using local storage (Android Room database and DataStore preferences):

1. **SMS Parsing & Categorization:** Incoming and existing SMS messages are categorized locally into Personal, Transactions, Promotions, and Spam using deterministic rules and user-defined keywords.
2. **On-Device Machine Learning:** OpenSMS Organizer trains a lightweight local Naive Bayes classifier solely from your own interactions (such as moving a thread to another category, starring, or blocking a sender). The model weights never leave your device.
3. **OTP Detection:** One-time verification codes are detected locally to display quick Copy OTP actions in notifications and your inbox. Codes are copied to the Android clipboard only when you tap **Copy**.
4. **Finance Tracking:** Transaction amounts, merchant names, card/account masks, and available balances are parsed locally from bank and wallet SMS alerts to populate the Finance tab. OpenSMS Organizer never connects to bank accounts or payment networks.
5. **Smart Reminders & Offers:** Upcoming bills, flight/train itineraries, delivery updates, and promotional coupon codes are extracted locally from your SMS inbox.

---

## Android Permissions and Why They Are Used

OpenSMS Organizer requests only the permissions needed to function as your Default SMS App and local organizer:

| Permission | Purpose (100% On-Device) |
|---|---|
| **SMS & MMS (`READ_SMS`, `RECEIVE_SMS`, `SEND_SMS`, `RECEIVE_MMS`, `RECEIVE_WAP_PUSH`)** | Required for Default SMS Handler functionality: reading your inbox, sending/receiving SMS, organizing categories, extracting OTPs/bills/transactions, and running user-configured auto-cleanup rules. |
| **Contacts (`READ_CONTACTS`)** | Displays saved contact names and profile photos alongside phone numbers in your Messages list, conversation view, and recipient picker. |
| **Phone State (`READ_PHONE_STATE`)** | Detects active SIM slots on dual-SIM devices so you can choose SIM 1 or SIM 2 when composing or replying to SMS. |
| **Notifications (`POST_NOTIFICATIONS`)** | Displays incoming SMS alerts, OTP copy/delete notifications, and local bill/travel reminders. |
| **Scheduled Alarms & Background Work (`SCHEDULE_EXACT_ALARM`, `RECEIVE_BOOT_COMPLETED`)** | Delivers SMS messages you explicitly schedule for later and runs local auto-cleanup / reminder checks after device reboot. |

None of the data accessed through these permissions is transmitted off your device.

---

## User-Initiated Backups and Exports

OpenSMS Organizer lets you export an XML backup of your SMS messages or share a backup file to your personal storage (such as your own Google Drive) using Android's native system file picker or share sheet.

- Backups happen **only** when initiated or configured by you.
- Backup files go directly to the destination you select—OpenSMS Organizer has no access to your backup files or cloud accounts.

---

## Data Retention and Deletion

Because all parsed metadata, custom rules, reminders, and local ML weights are stored exclusively on your device:

- You can delete individual SMS messages, threads, or old OTP/promotional clutter at any time from within the app.
- Clearing the app's storage in Android Settings or uninstalling **OpenSMS Organizer** immediately and permanently removes all local app metadata and ML data.

---

## Third-Party Services

OpenSMS Organizer does not integrate third-party analytics, advertising networks, tracking pixels, or external cloud APIs. If you tap an external website link inside an SMS message, the link opens in your device's web browser and is governed by that website's own privacy policy.

---

## Children's Privacy

OpenSMS Organizer does not knowingly collect personal information from anyone, including children under the age of 13, because no user data is collected or transmitted by the app.

---

## Open-Source Transparency

OpenSMS Organizer is released under the **Apache License 2.0**. Anyone can inspect the source code to verify that all SMS parsing, machine learning, finance tracking, and reminders operate strictly on-device.

---

## Changes to This Policy

If we ever update this Privacy Policy, we will post the revised version in this repository with an updated effective date.

---

## Contact

If you have any questions about this Privacy Policy or OpenSMS Organizer, please contact:

**Pankaj Minda**  
Email: [pankaj.minda@gmail.com](mailto:pankaj.minda@gmail.com)
