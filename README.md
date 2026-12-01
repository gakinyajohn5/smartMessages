# Smart Messages

An Android messages app that sorts your SMS by sender (M-Pesa, banks, telco, business, personal),
identifies senders Truecaller-style, and builds a money summary from your real M-Pesa confirmations.
Everything is processed on the phone. Nothing is uploaded.

## Build
- Android Studio: File > Open this folder, then Run.
- Or push to GitHub: the workflow in `.github/workflows/build-apk.yml` runs the tests and builds a debug APK.

## Where to extend
- `SenderDirectory.kt`: add more sender IDs and names.
- `MpesaParser.kt` + `MpesaParserTest.kt`: add more message formats (Fuliza, M-Shwari, deposits).
- Later: sending money should go through a licensed provider (e.g. Safaricom Daraja), not a wallet of your own.

## Before public release
- Google Play restricts `READ_SMS` (default-SMS-app or an approved exception). Plan this early.
- Kenya Data Protection Act: register with the ODPC and publish a privacy policy.

## Payments (simulation)
The **Pay** tab simulates Send money, Paybill and Buy goods with a demo balance (Ksh 50,000).
- Every screen is labelled SIMULATION; references look like `SIM-XXXXXX`, never like real M-Pesa codes.
- The app never writes fake texts into the SMS inbox.
- All payment logic is behind `PaymentGateway` (`Payments.kt`). Going live = add a `DarajaGateway`
  (STK Push / B2C via Safaricom Daraja) and change one line in `PayViewModel`.
