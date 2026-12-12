# Smart Messages

An Android messages app that sorts your SMS by sender (M-Pesa, banks, telco, business, personal),
identifies senders Truecaller-style, and builds a money summary from your real M-Pesa confirmations.
Messages are processed on the phone and never uploaded. The only thing sent to the server is a device ID and the access code being checked.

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
- The word SIMULATION appears on the opening screen only. References look like `SM-XXXXXX`, not M-Pesa codes.
- The app never writes texts into the SMS inbox. A successful payment shows a top notification that stays until read or dismissed.
- All payment logic is behind `PaymentGateway` (`Payments.kt`). Going live = add a `DarajaGateway`
  (STK Push / B2C via Safaricom Daraja) and change one line in `PayViewModel`.

## Caller-ID style alerts
- Real SMS: `SmsReceiver` identifies the sender and shows a heads-up notification at the top with the phone's sound.
- Demo: the **Alerts** button in the top bar drops a popup from the top with sound (sample messages and an
  incoming-call style card). Demo alerts never touch the inbox.
- Splash: a SIMULATION screen shows every time the app opens (`Splash.kt`).
- Real call identification (like Truecaller) needs Android's call-screening role. That is a separate next step.

## Access codes (Supabase)
The app is locked on first install and again when the balance runs out, until the user enters a code you give them.
1. Create a free project at supabase.com, open **SQL Editor**, paste `supabase/schema.sql` and run it.
2. In **Project Settings > API** copy the project URL and the anon / publishable key.
3. GitHub repo > Settings > Secrets and variables > Actions: add `SUPABASE_URL` and `SUPABASE_ANON_KEY`. For a local build put them in `~/.gradle/gradle.properties`.
4. When someone installs (or runs out), a pending code appears in **Table Editor > access_codes** (status `pending`). Give it to them. A top-up code adds `credit` (default Ksh 50,000) to the balance.
5. Never put the `service_role` key in the app. The anon key is safe because the tables are locked and the app can only call `request_code` and `redeem_code`.
If the two values are empty, access codes are switched off and the app opens normally.
