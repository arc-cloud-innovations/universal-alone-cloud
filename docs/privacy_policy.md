# Privacy Policy for ALONE

**Last updated:** September 28, 2026  
**Effective date:** September 28, 2026  
**Application Name:** ALONE  
**Package Name:** `com.alone`  
**Developer/Company:** ARC CLOUD / Universal Cloud Company  
**Contact Email:** privacy@arccloud.dev (or support@arccloud.dev)

---

## 1. Introduction

**ALONE** ("we", "our", or "us") is dedicated to protecting your privacy. This Privacy Policy describes how the **ALONE** mobile application collects, uses, processes, stores, and protects your information when you download, install, and use our personal AI assistant service.

By using the ALONE application, you agree to the collection and use of information in accordance with this Privacy Policy. If you do not agree with this policy, please do not use our application.

---

## 2. Information We Collect and Process

### A. Information You Provide Directly
* **Account Information:** When you sign in using Google Sign-In or Supabase Auth, we collect your email address, display name, and profile picture URL to authenticate you and sync your preferences. You may also use the application in **Guest Mode**, in which case no personal identity details are required.
* **Assistant Prompts & Messages:** When you interact with ALONE via text or voice, your queries are processed to provide intelligent responses, execute device commands, and maintain conversation context.

### B. Sensitive Permissions and Device Data
ALONE is a system-level personal digital assistant. To execute user-directed commands, ALONE requests specific Android runtime permissions:

1. **Microphone (`RECORD_AUDIO`, `FOREGROUND_SERVICE_MICROPHONE`):**
   * **Purpose:** Enables hotword / wake-word detection ("Hey ALONE") and speech-to-text voice input.
   * **Handling:** Audio before the wake-word is processed ephemerally in local device RAM buffer using on-device acoustic models (Picovoice Porcupine). **Raw audio is never recorded, saved to storage, or transmitted to external servers without your explicit trigger.**
2. **Accessibility Service (`BIND_ACCESSIBILITY_SERVICE`):**
   * **Purpose:** Allows ALONE to interact with on-screen elements, navigate between apps, scroll, and perform accessibility tasks at your direct command.
   * **Declaration:** The Accessibility Service is strictly optional, requires explicit user activation in Android Settings, and is **never** used to extract passwords, financial details, or monitor private user activity without consent.
3. **Notification Access (`BIND_NOTIFICATION_LISTENER_SERVICE`):**
   * **Purpose:** Enables ALONE to read incoming message notifications aloud or alert you to critical messages when requested.
   * **Handling:** Notification content is parsed temporarily in memory to filter actionable alerts and is not persistently harvested or sold.
4. **Installed Applications (`QUERY_ALL_PACKAGES`):**
   * **Purpose:** Required solely for ALONE's core capability as a device assistant to search, list, and launch installed applications on your voice or text command (e.g., "Open WhatsApp").
   * **Declaration:** Application inventory is queried locally and never uploaded to third-party advertisers.
5. **Contacts & Calendar (`READ_CONTACTS`, `READ_CALENDAR`, `WRITE_CALENDAR`):**
   * **Purpose:** Used only when you ask ALONE to look up contact info or schedule/manage calendar events.
6. **Device State & Connectivity (`BLUETOOTH_CONNECT`, `ACCESS_WIFI_STATE`, `CHANGE_WIFI_STATE`):**
   * **Purpose:** Allows the assistant to check or toggle Wi-Fi, Bluetooth, or device settings upon your request.
7. **Camera (`CAMERA`):**
   * **Purpose:** Optional image capture for visual question answering or multimodal assistant analysis.
8. **Storage (`READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE` on API ≤ 32):**
   * **Purpose:** Accessing the ALONE folder for assistant documents and exporting memories.

---

## 3. How We Use Your Information

We use the collected information solely to:
* Provide, operate, and maintain the ALONE assistant features.
* Parse user queries and execute requested tasks (app launches, reminders, searches, device actions).
* Synchronize user preferences and conversation history across sessions if authenticated.
* Send push notifications and service status alerts (via Firebase Cloud Messaging).
* Improve app stability, fix crashes, and ensure system security.

**We do NOT sell, rent, monetize, or trade your personal data or conversation content to third-party data brokers or advertisers.**

---

## 4. Third-Party Service Providers

To provide AI processing, authentication, and notification delivery, ALONE integrates with trusted third-party services:

* **Google Play Services & Firebase:**
  * Used for Google Sign-In, Firebase Cloud Messaging (FCM) push notifications, and app distribution.
  * [Google Privacy Policy](https://policies.google.com/privacy)
* **Supabase:**
  * Used for secure cloud authentication and cloud-synced conversation persistence.
  * [Supabase Privacy Policy](https://supabase.com/privacy)
* **AI Model Inference Providers:**
  * User queries directed to the AI Brain are processed via encrypted HTTPS REST APIs to generate responses. These providers do not use your private queries to train public models.

---

## 5. Data Security

We implement enterprise-grade security standards to protect your data:
* All communication with cloud APIs and services occurs exclusively over encrypted **HTTPS / TLS 1.3** channels.
* Local credentials, auth tokens, and preferences are stored securely using Android's encrypted DataStore / EncryptedSharedPreferences.
* We adhere to the principle of least privilege, processing sensitive device data locally wherever possible.

---

## 6. Data Retention and Deletion

* **Ephemeral Data:** Audio frames and live screen observations are processed in memory and discarded immediately after inference.
* **Account & Chat Data:** If you sign in, your chat history is retained until you choose to delete individual chats or your entire account.
* **Data Deletion Request:** You have the right to request deletion of your account and associated data at any time. You can do so directly within the app settings or by emailing **privacy@arccloud.dev** with your account details. Requests are completed within 30 days.

---

## 7. Children's Privacy

ALONE does not knowingly collect or solicit personal data from children under the age of 13 (or under 16 in the European Economic Area). If we learn that we have inadvertently collected personal data from a child under the relevant age without parental consent, we will promptly delete that information.

---

## 8. GDPR & CCPA / CPRA Compliance

If you are a resident of the European Economic Area (EEA), UK, or California, you are entitled to specific rights regarding your personal information:
* **Right to Access:** Request a copy of the personal information we hold about you.
* **Right to Rectification:** Request correction of inaccurate or incomplete information.
* **Right to Erasure ("Right to be Forgotten"):** Request deletion of your personal data.
* **Right to Restrict or Object to Processing:** Object to how your data is handled.
* **Right to Non-Discrimination:** We do not discriminate against users who exercise their privacy rights.

To exercise any of these rights, contact us at **privacy@arccloud.dev**.

---

## 9. Changes to This Privacy Policy

We may update this Privacy Policy from time to time. Any changes will be posted on this page with an updated "Last updated" date. We encourage you to review this Privacy Policy periodically.

---

## 10. Contact Us

If you have questions, concerns, or requests regarding this Privacy Policy, please reach out to:

* **Company:** ARC CLOUD
* **Email:** privacy@arccloud.dev
* **Address:** Universal Cloud Company, ARC CLOUD Platform Support
