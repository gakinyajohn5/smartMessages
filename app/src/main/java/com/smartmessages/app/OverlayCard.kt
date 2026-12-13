package com.smartmessages.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.res.Configuration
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

    /** What a floating card displays. Used for both incoming texts and payment confirmations. */
    private class Spec(
        val tag: String,          // right side of the blue header, e.g. "SMS" or "PAY"
        val name: String,         // main line next to the round avatar
        val subtitle: String,     // small coloured line under the name
        val toneColor: Int,       // avatar + subtitle colour
        val big: String?,         // large text (OTP code or amount)
        val body: CharSequence,   // smaller text under the big line
        val actionLabel: String,  // text of the bottom button
        val onAction: () -> Unit = {},
        val sticky: Boolean = false,   // true = stays until the person taps X or the button
        val bodyLines: Int? = null,    // max lines for the body (null = default)
        val address: String? = null,   // tapping the card opens the app on this sender's messages
    )

    /**
     * Shows the SMS card. Returns false (and shows nothing) if the permission is missing or Android
     * refuses the window, so the caller can fall back to a normal notification.
     * [onGone] is called exactly once when the card has been removed.
     */
    fun show(context: Context, address: String, body: String, onGone: () -> Unit): Boolean {
        if (!canDraw(context)) return false
        val app = context.applicationContext
        val (name, category) = SenderDirectory.identify(address)
        val known = SenderDirectory.isVerified(address)
        val code = Otp.find(body)
        val bigCode = when {
            code == null -> null
            code.length == 8 -> code.chunked(4).joinToString(" ")
            else -> code
        }
        return showCard(
            app,
            Spec(
                tag = "SMS",
                address = address,
                name = name,
                subtitle = "${category.label} \u00B7 " + if (known) "Known sender" else "Unknown sender",
                toneColor = if (known) 0xFF1B9E4B.toInt() else 0xFFF59E0B.toInt(),
                big = bigCode,
                body = body.replace('\n', ' '),
                actionLabel = if (code != null) "COPY OTP" else "DISMISS",
                onAction = {
                    if (code != null) {
                        val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("OTP", code))
                    }
                },
            ),
            onGone,
        )
    }

    /** Shows the same floating card for a successful payment made on the Pay tab. */
    fun showPayment(context: Context, p: DemoPayment, onGone: () -> Unit = {}): Boolean {
        if (!canDraw(context)) return false
        return showCard(
            context.applicationContext,
            Spec(
                tag = "SMS",
                address = PaymentStore.SENDER,
                name = "M-PESA",
                subtitle = "${Category.MPESA.label} \u00B7 Known sender",
                toneColor = 0xFF1B9E4B.toInt(),
                big = null,
                body = PaymentMessage.styled(p),
                actionLabel = "DISMISS",
                sticky = true,       // stays until removed
                bodyLines = 10,
            ),
            onGone,
        )
    }

    /** Removes the payment card that is still on screen, so a new one never stacks on top of it. */
    private var removeStickyCard: (() -> Unit)? = null

    @Suppress("DEPRECATION")
    private fun showCard(app: Context, spec: Spec, onGone: () -> Unit): Boolean {
        val wm = app.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val density = app.resources.displayMetrics.density
        fun px(v: Int) = (v * density).toInt()

        val name = spec.name
        val toneColor = spec.toneColor
        val bigCode = spec.big
        val time = SimpleDateFormat("h:mm", Locale.getDefault()).format(Date())

        val handler = Handler(Looper.getMainLooper())
        var gone = false
        lateinit var container: FrameLayout

        fun dismiss() {
            if (gone) return
            gone = true
            if (spec.sticky) removeStickyCard = null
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
            text = "Messages"
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
            textSize = 14f
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(TextView(app).apply {
            text = "${spec.tag} \u2022 $time"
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

        // ---- body (white in light mode, dark grey in dark mode)
        val dark = (app.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val inner = LinearLayout(app).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(if (dark) 0xFF1C2229.toInt() else Color.WHITE, px(12).toFloat())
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
                setTextColor(if (dark) 0xFFECEFF3.toInt() else 0xFF222222.toInt())
                setTypeface(typeface, Typeface.BOLD)
                textSize = 15f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            addView(TextView(app).apply {
                text = spec.subtitle
                setTextColor(toneColor)
                textSize = 11f
            })
        })
        inner.addView(senderRow)

        if (bigCode != null) {
            inner.addView(TextView(app).apply {
                text = bigCode
                setTextColor(if (dark) Color.WHITE else Color.BLACK)
                setTypeface(typeface, Typeface.BOLD)
                textSize = 26f
                setPadding(px(12), px(2), px(12), 0)
            })
        }
        inner.addView(TextView(app).apply {
            text = spec.body
            setTextColor(
                if (dark) (if (bigCode != null) 0xFFB6BEC8.toInt() else 0xFFE6EAF0.toInt())
                else (if (bigCode != null) 0xFF555555.toInt() else 0xFF222222.toInt())
            )
            textSize = if (bigCode != null) 12f else 15f
            maxLines = spec.bodyLines ?: if (bigCode != null) 2 else 3
            ellipsize = TextUtils.TruncateAt.END
            setPadding(px(12), px(2), px(12), px(10))
        })
        inner.addView(TextView(app).apply {
            text = spec.actionLabel
            setTextColor(if (dark) 0xFF5AB0FF.toInt() else BLUE)
            setTypeface(typeface, Typeface.BOLD)
            textSize = 14f
            gravity = Gravity.CENTER
            setBackgroundColor(if (dark) 0xFF26323F.toInt() else ACTION_BAR)
            setPadding(px(12), px(12), px(12), px(12))
            setOnClickListener {
                spec.onAction()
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

        spec.address?.let { target ->
            card.setOnClickListener {
                runCatching { app.startActivity(MainActivity.openIntent(app, target)) }
                dismiss()
            }
        }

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

        if (spec.sticky) removeStickyCard?.invoke()
        try {
            wm.addView(container, lp)
        } catch (e: Exception) {
            return false
        }
        if (spec.sticky) removeStickyCard = { dismiss() }

        Sounds.notification(app)
        container.animate().translationY(0f).setDuration(250).start()
        if (!spec.sticky) handler.postDelayed({ dismiss() }, SHOW_MS)
        return true
    }
}
