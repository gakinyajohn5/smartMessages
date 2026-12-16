# Testing the Smart Toolkit with the Smart Messages app

Two apps work together on one phone:

* **Smart Messages** (`com.smartmessages.app`): shows the confirmation messages and decides whether the Toolkit may run.
* **Smart Toolkit** (`com.smartmessages.toolkit`): where payments are made. It holds the wallet, the PIN and the saved names.

The Toolkit APK is inside the Messages APK. You only install Messages by hand; Messages offers to install the Toolkit.

## Install order (important)

Install **Messages first, then the Toolkit**. Android only gives the Toolkit its "may talk to Messages" permission when
Messages is already on the phone. If the order was wrong, or Messages was uninstalled and installed again,
**uninstall the Toolkit and install it again** (the final payment message then says
"Reinstall the Smart Toolkit app to receive confirmation messages.").

Messages offers the Toolkit itself, so the right order happens by default.

## 1. Fresh install

1. Install `SmartMessages.apk` on a phone that has neither app.
2. Open Messages. Go through the splash, the agreement and the tour.
   **Expected:** a dialog "Install Smart Toolkit to make payments." with **Install** and **Later**.
3. Tap **Later**. **Expected:** dialog closes. Close and reopen the app: **it comes back.**
4. Tap **Install**. If Android asks, allow "Install unknown apps" for Messages, go back and tap **Install** again.
   **If you deny that permission:** nothing is installed, no crash, the dialog stays available.
5. Android's install screen opens. Tap **Install**, then **Open**.
   **Expected:** the Toolkit opens straight to a dark list (no title, a teal "SIM Toolkit" line, six items).
   Back in Messages the prompt is gone (it checks again when you return).

## 2. Payments (do each once)

Each uses a fresh PIN the first time. **Expected final dialog** (one OK button) and, a moment later, the same text in
Messages (heads-up notification, and the message in the SMART TOOLKIT (test) thread). The two texts are identical. There is no
"Transaction cost" sentence.

| Menu | Steps | Confirmation wording |
|---|---|---|
| Send Money | `0712345678` > name `John Mwangi` > `500` > OK | "...Ksh500.00 sent to JOHN MWANGI 07******78 on ..." |
| Lipa na M-PESA > Pay Bill | `888880` > name `Kplc` > account `abc123` > `300` > OK | "...sent to KPLC for account ABC123 on ..." |
| Lipa na M-PESA > Buy Goods | `123456` > name `Mama Mboga` > `75.50` > OK | "...paid to MAMA MBOGA on ..." |
| Lipa na M-PESA > Pochi la Biashara | `0112345678` > name `Zawadi` > `250` > OK | "...sent to ZAWADI 01******78 on ..." |

* First payment: **Create a 4-digit PIN** then **Confirm your PIN**. You are *not* asked for the PIN again in that payment.
* Next payments ask **Enter PIN:**.
* Each message starts with `SIMULATION — NOT A REAL PAYMENT` and has a reference like `TEST-048213`.
* The Toolkit says "Processing…" for about 1.2 seconds.

## 3. Saved names

1. Pay `0712345678` again. **Expected:** no name question (saved automatically when you first typed it).
2. Pay Bill `888880` again. **Expected:** no name question; the account box is already filled with `ABC123`.
3. Buy Goods `123456` again. **Expected:** no name question.
4. Cancel a payment at the amount step for a brand-new number. **Expected:** the name you typed is still saved.

## 4. Hidden contacts screen

1. On the main list, tap the teal **SIM Toolkit** line **three times quickly**. **Expected:** "Saved contacts" with all names
   (phones show the number, paybills show "Paybill ... account ...", tills show "Till ...").
2. One tap or two taps: **nothing happens** and there is no ripple, sound or vibration. With TalkBack on, the line is read as
   plain text, not as a button.
3. Tap a row: **Edit name / Delete** (paybills also **Edit account**). Edit and delete both work and save immediately.
4. Back returns to the main list. The gesture does nothing on the Lipa na M-PESA list.

## 5. PIN lock

1. Start a payment, enter a wrong PIN. **Expected:** "Wrong PIN. 2 attempts left.", then "1 attempt left."
2. A third wrong PIN. **Expected:** "Your PIN is locked. Try again in 30 minutes." and the payment ends.
3. Start another payment. **Expected:** "Your PIN is locked. Try again in 29 minutes." (the number counts down).
4. Close and reopen the Toolkit: still locked. A correct PIN (after 30 minutes) resets the counter.

## 6. Messages decides whether the Toolkit opens

1. Make the Messages app locked (free trial or access code finished, or the balance used up).
2. Open the Toolkit, or tap anything in it. **Expected:** the message "Smart Messages is locked. Open it to continue." and the Toolkit closes.
3. Enter a valid access code in Messages. Open the Toolkit. **Expected:** it opens. Any credit from the code is added to the Toolkit balance.
4. Use up the Toolkit balance. **Expected:** after the last payment Messages locks and the Toolkit closes at the next tap.
5. Uninstall Messages, keep the Toolkit, open it. **Expected:** "Open Smart Messages to continue." and it closes.

## 7. Reset

Three dots > **Reset** > OK. **Expected:** "Done." Balance back to Ksh 50,000.00, history, saved names and PIN cleared
(a PIN is created again at the next payment).

## 8. Back and dialogs

* On a typing dialog, Back or tapping outside acts like **Cancel**.
* On the Lipa na M-PESA list, Back returns to the main list. On the main list, Back closes the app.
* The four unavailable items (Withdraw Cash, Buy Airtime, Loans and Savings, My Account) show "This service is not available."

## 9. Messages not installed / wrong order

1. Uninstall Messages, keep the Toolkit and open it: it closes (see 6.5).
2. Install the Toolkit **before** Messages, then install Messages and open the Toolkit. The payment completes, and the final
   dialog ends with "Reinstall the Smart Toolkit app to receive confirmation messages." Reinstall the Toolkit and repeat:
   the confirmation now reaches Messages.

## 10. Security checks

* A different app (not signed with the same key) cannot send a fake payment to Messages or ask the access question: Android refuses it.
* The Toolkit has no internet permission (CI checks this on every build).
* The PIN is never stored, logged or sent: only a salted hash is kept.

## 11. Updates

Every build bundles a Toolkit with the same version number as that Messages build. After updating Messages,
the prompt says **Update Smart Toolkit.** when the installed Toolkit is older. The Messages app only ever downloads the asset named
`SmartMessages.apk` from a release, never the Toolkit.

## Things to know

* The Messages APK is now roughly the size of both apps together.
* Android or Play Protect may show an extra warning when an app installs another APK. This way of distributing is for direct
  download only; Google Play will not accept it.
* The Pay tab in Messages has its own separate balance and still works the way it did (triple tap on the title).
