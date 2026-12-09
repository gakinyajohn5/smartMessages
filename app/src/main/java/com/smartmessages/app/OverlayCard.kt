package com.smartmessages.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Truecaller-style floating card for an incoming SMS: blue header, white body, big OTP and a
 * COPY OTP button. It is drawn on top of other apps (needs "Display over other apps"), using
 * plain Android views so it works from a broadcast receiver without any Compose setup.
 */
object OverlayCard {

    private const val BLUE = 0xFF0087FF.toInt()
    private const val ACTION_BAR = 0xFFDCE9F8.toInt()
    private const val SHOW_MS = 8000L

    fun canDraw(context: Context): Boolean = Settings.canDrawOverlays(context)

    private fun rounded(color: Int, radius: Float) =
        GradientDrawable().apply { setColor(color); cornerRadius = radius }

    private fun oval(color: Int) =
        GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(color) }

    /**
     * Shows the card. Returns false (and shows nothing) if the permission is missing or Android
     * refuses the window, so the caller can fall back to a normal notification.
     * [onGone] is called exactly once when the card has been removed.
     */
    @Suppress("DEPRECATION")
    fun show(context: Context, address: String, body: String, onGone: () -> Unit): Boolean {
        if (!canDraw(context)) return false
        val app = context.applicationContext
        val wm = app.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val density = app.resources.displayMetrics.density
        fun px(v: Int) = (v * density).toInt()

        val (name, category) = SenderDirectory.identify(address)
        val known = SenderDirectory.isVerified(address)
        val toneColor = if (known) 0xFF1B9E4B.toInt() else 0xFFF59E0B.toInt()
        val code = Otp.find(body)
        val bigCode = when {
            code == null -> null
            code.length == 8 -> code.chunked(4).joinToString(" ")
            else -> code
        }
        val time = SimpleDateFormat("h:mm", Locale.getDefault()).format(Date())

        val handler = Handler(Looper.getMainLooper())
        var gone = false
        lateinit var container: FrameLayout

        fun dismiss() {
            if (gone) return
            gone = true
            handler.removeCallbacksAndMessages(null)
            runCatching { wm.removeView(container) }
            onGone()
        }

        // ---- header (blue)
        val header = LinearLayout(app).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(px(14), px(4), px(4), px(4))
        }
        header.addView(TextView(app).apply {
            text = "Smart Messages"
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
            textSize = 14f
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(TextView(app).apply {
            text = "SMS \u2022 $time"
            setTextColor(Color.WHITE)
            textSize = 12f
        })
        header.addView(TextView(app).apply {
            text = "\u2715"
            setTextColor(Color.WHITE)
            textSize = 18f
            setPadding(px(12), px(8), px(12), px(8))
            setOnClickListener { dismiss() }
        })

        // ---- white body
        val inner = LinearLayout(app).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(Color.WHITE, px(12).toFloat())
        }
        val senderRow = LinearLayout(app).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(px(12), px(12), px(12), px(6))
        }
        senderRow.addView(TextView(app).apply {
            text = name.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "#"
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            background = oval(toneColor)
        }, LinearLayout.LayoutParams(px(34), px(34)))
        senderRow.addView(LinearLayout(app).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(10), 0, 0, 0)
            addView(TextView(app).apply {
                text = name
                setTextColor(0xFF222222.toInt())
                setTypeface(typeface, Typeface.BOLD)
                textSize = 15f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            addView(TextView(app).apply {
                text = "${category.label} \u00B7 " + if (known) "Known sender" else "Unknown sender"
                setTextColor(toneColor)
                textSize = 11f
            })
        })
        inner.addView(senderRow)

        if (bigCode != null) {
            inner.addView(TextView(app).apply {
                text = bigCode
                setTextColor(Color.BLACK)
                setTypeface(typeface, Typeface.BOLD)
                textSize = 26f
                setPadding(px(12), px(2), px(12), 0)
            })
        }
        inner.addView(TextView(app).apply {
            text = body.replace('\n', ' ')
            setTextColor(if (bigCode != null) 0xFF555555.toInt() else 0xFF222222.toInt())
            textSize = if (bigCode != null) 12f else 15f
            maxLines = if (bigCode != null) 2 else 3
            ellipsize = TextUtils.TruncateAt.END
            setPadding(px(12), px(2), px(12), px(10))
        })
        inner.addView(TextView(app).apply {
            text = if (code != null) "COPY OTP" else "DISMISS"
            setTextColor(BLUE)
            setTypeface(typeface, Typeface.BOLD)
            textSize = 14f
            gravity = Gravity.CENTER
            setBackgroundColor(ACTION_BAR)
            setPadding(px(12), px(12), px(12), px(12))
            setOnClickListener {
                if (code != null) {
                    val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("OTP", code))
                }
                dismiss()
            }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // ---- blue card around both
        val card = LinearLayout(app).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(BLUE, px(16).toFloat())
            elevation = px(8).toFloat()
        }
        card.addView(header)
        card.addView(
            inner,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { setMargins(px(8), 0, px(8), px(8)) },
        )

        container = FrameLayout(app).apply {
            setPadding(px(10), px(10), px(10), px(10))
            addView(card)
            translationY = -px(220).toFloat()
        }

        val type = if (Build.VERSION.SDK_INT >= 26) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            WindowManager.LayoutParams.TYPE_PHONE
        }
        val lp = WindowManager.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.TOP }

        try {
            wm.addView(container, lp)
        } catch (e: Exception) {
            return false
        }

        Sounds.notification(app)
        container.animate().translationY(0f).setDuration(250).start()
        handler.postDelayed({ dismiss() }, SHOW_MS)
        return true
    }
}
```[cite: 1]

---

### 2. Edit: `app/src/main/AndroidManifest.xml`

Right below `POST_NOTIFICATIONS` (and above `<uses-feature .../>`), add this permission line:

```xml
    <!-- Lets the app draw the floating message card on top of other apps. -->
    <uses-permission android:name="android.permission.SYSTEM_ALERT_WINDOW" />
```[cite: 1]

---

### 3. Edit: `app/src/main/java/com/smartmessages/app/MainActivity.kt`

Add these imports at the top alongside your existing imports:

```kotlin
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
```[cite: 1]

Inside `private fun App(vm: InboxViewModel = viewModel())`, right after `val conversation = state.conversations.firstOrNull { it.address.trim() == selected }`, add this dialog block:

```kotlin
    var askOverlay by remember { mutableStateOf(!OverlayCard.canDraw(context)) }
    if (askOverlay) {
        AlertDialog(
            onDismissRequest = { askOverlay = false },
            title = { Text("Show message cards on top of other apps") },
            text = {
                Text(
                    "To show a floating card with the sender and your OTP when a text arrives, " +
                        "allow \"Display over other apps\" for Smart Messages on the next screen."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    askOverlay = false
                    context.startActivity(
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                    )
                }) { Text("Open settings") }
            },
            dismissButton = { TextButton(onClick = { askOverlay = false }) { Text("Not now") } },
        )
    }
```[cite: 1]

---

### 4. Edit: `app/src/main/java/com/smartmessages/app/Notifier.kt`

In `Notifier`, add `QUIET` under `PAYMENTS` and update `channel(...)` and `showIncoming(...)` so they match:

```kotlin
    private const val MESSAGES = "incoming_v1"
    private const val PAYMENTS = "payments_v1"
    private const val QUIET = "incoming_quiet_v1"
