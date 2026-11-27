# Velvet Bingwa Companion — Android Stage 1

Android Companion source project for Velvet Bingwa Hub Stage 3.

## What it does
- Accepts an M-Pesa confirmation shared from the agent's SMS app, or pasted manually.
- Conservatively extracts the receipt, whole-KSh amount and payer phone from supported received-payment confirmation formats, including the Safaricom Till wording `KSH13.00 received from`.
- Shows a preview before submission.
- Sends the event to `POST /api/companion/payment-events` using the per-shop `X-VBH-Device-Key`.
- Uses HTTPS only.
- Stores the device key encrypted with Android Keystore (AES-GCM).
- The backend performs Till/amount matching, duplicate-receipt protection and agent review.

## Deliberate limitations
- No `READ_SMS` or `RECEIVE_SMS`; no automatic inbox scanning.
- No Notification Listener, Accessibility Service or USSD automation.
- No M-Pesa PIN collection, STK Push or website checkout.
- No Safaricom bundle purchase or delivery.
- A shared SMS is an unverified claim until checked by the agent or an authorised payment source.

## Build
1. Open this folder in Android Studio (Hedgehog or newer).
2. Install JDK 17 and Android SDK Platform 35.
3. Allow Android Studio to sync Gradle.
4. Build the `app` debug APK from Build > Build Bundle(s) / APK(s) > Build APK(s).
5. Install on the agent's Android phone.

This archive contains source code, not a prebuilt APK. An APK build still needs to be performed in Android Studio with the Android SDK available.

## Connect to the Hub
1. Deploy the matching Velvet Bingwa Hub Stage 3 backend to a test environment with a real HTTPS domain.
2. Sign in to the agent dashboard and create a companion device key.
3. Copy the key once.
4. Open this app, enter the HTTPS Hub base URL, agent Till and device key, then save.
5. Share a received-payment confirmation into the app.
6. Check the extracted receipt, amount and payer phone. Submit only after checking.
7. Review the event in the Hub dashboard. The event remains an unverified payment claim and requires agent review.

## API contract
`POST /api/companion/payment-events`

Headers:
- `Content-Type: application/json`
- `X-VBH-Device-Key: <per-shop-secret>`

JSON fields:
- `mpesa_receipt`
- `amount_kes` (whole KSh number)
- `payer_phone`
- `till_number`
- No raw SMS field is sent; only the four fields above are submitted.

The backend rejects invalid input, prevents duplicate receipt events and never dispatches bundles from this endpoint.

## Privacy update

The companion sends only the extracted receipt reference, whole-KSh amount, payer phone and the agent-entered Till number. It does **not** upload the full SMS body. Review the extracted fields before submitting; shared SMS content remains an unverified claim until independently checked. The parser accepts only whole-KSh amounts (a decimal suffix must be `.00`) because the current backend contract stores whole KSh integers.


## Build APK with GitHub Actions (phone-friendly)
This project includes `.github/workflows/android-build.yml`. Upload the project contents to a GitHub repository; the `app/` folder and root Gradle files must be at the repository root. In the repository's **Actions** tab, run **Android Companion Build**. The workflow installs Java 17, Android SDK Platform 35 and Gradle 8.11.1, runs unit tests, builds the debug APK, and publishes `velvet-bingwa-companion-debug-apk` as a downloadable workflow artifact. This is a debug/testing APK, not a Play Store release.
