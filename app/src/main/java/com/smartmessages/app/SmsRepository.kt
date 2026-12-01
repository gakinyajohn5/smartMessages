package com.smartmessages.app

import android.content.Context
import android.provider.BaseColumns
import android.provider.Telephony

/** Reads the phone's own SMS database. Read-only; nothing is uploaded anywhere. */
object SmsRepository {

    fun readAll(context: Context): List<Sms> {
        val out = ArrayList<Sms>()
        runCatching {
            context.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                arrayOf(
                    BaseColumns._ID,
                    Telephony.Sms.ADDRESS,
                    Telephony.Sms.BODY,
                    Telephony.Sms.DATE,
                    Telephony.Sms.TYPE,
                ),
                null, null,
                "${Telephony.Sms.DATE} DESC",
            )?.use { c ->
                val iId = c.getColumnIndexOrThrow(BaseColumns._ID)
                val iAddr = c.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
                val iBody = c.getColumnIndexOrThrow(Telephony.Sms.BODY)
                val iDate = c.getColumnIndexOrThrow(Telephony.Sms.DATE)
                val iType = c.getColumnIndexOrThrow(Telephony.Sms.TYPE)
                while (c.moveToNext()) {
                    val type = c.getInt(iType)
                    if (type != Telephony.Sms.MESSAGE_TYPE_INBOX && type != Telephony.Sms.MESSAGE_TYPE_SENT) continue
                    out += Sms(
                        id = c.getLong(iId),
                        address = c.getString(iAddr).orEmpty(),
                        body = c.getString(iBody).orEmpty(),
                        timestamp = c.getLong(iDate),
                        sent = type == Telephony.Sms.MESSAGE_TYPE_SENT,
                    )
                }
            }
        }
        return out
    }
}
