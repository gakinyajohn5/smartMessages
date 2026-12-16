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
- Every simulated confirmation starts with `SIMULATION — NOT A REAL PAYMENT`, uses a `TEST-` + 6 digit reference and comes from `SMART TOOLKIT (test)`.
- The app never writes texts into the SMS inbox. A successful payment shows a top notification that stays until read or dismissed.
- All payment logic is behind `PaymentGateway` (`Payments.kt`). Going live = add a `DarajaGateway`
  (STK Push / B2C via Safaricom Daraja) and change one line in `PayViewModel`.

## Caller-ID style alerts
- Real SMS: `SmsReceiver` identifies the sender and shows a heads-up notification at the top with the phone's sound.
- Demo: the **Alerts** button in the top bar drops a popup from the top with sound (sample messages and an
  incoming-call style card). Demo alerts never touch the inbox.
- Splash: a SIMULATION screen shows every time the app opens (`Splash.kt`).
- Real call identification (like Truecaller) needs Android's call-screening role. That is a separate next step.

## Free trial and access codes (Supabase)
The app gives a 3-day free trial on first open (needs internet once). After that, and again when the balance runs out, it locks until the user enters a code you give them.
1. Create a free project at supabase.com, open **SQL Editor**, paste `supabase/schema.sql` and run it. (Safe to run again after updates.)
2. In **Settings > API Keys** copy the project URL and the *publishable* key.
3. Put them in `gradle.properties` (project root) as `SUPABASE_URL` and `SUPABASE_ANON_KEY`. Never the secret key.
4. When a trial ends (or the balance runs out) a pending code appears in **Table Editor > access_codes** (status `pending`). Give it to the user. A top-up code adds `credit` (default Ksh 50,000) to the balance.
5. Extend one phone's trial: `update devices set trial_ends_at = now() + interval '7 days' where device_id like '%LAST6';`
If the two values are empty, the trial and codes are switched off and the app opens normally.
