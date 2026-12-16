package com.smartmessages.app

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Bundle

/**
 * The Toolkit asks the Messages app whether it may run: it may when the Messages app is not locked
 * (free trial running, or an access code has been entered). Only the Toolkit (same signing key) can call this.
 */
class ToolkitGateProvider : ContentProvider() {
    override fun onCreate() = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val ctx = context ?: return null
        AccessGate.init(ctx)
        val out = Bundle()
        when (method) {
            ToolkitContract.METHOD_STATUS -> {
                AccessGate.recheck()
                out.putBoolean(ToolkitContract.KEY_ALLOWED, !AccessGate.state.value.locked)
            }
            ToolkitContract.METHOD_DEPLETED -> {
                AccessGate.lockDepleted(ctx)
                out.putBoolean(ToolkitContract.KEY_ALLOWED, !AccessGate.state.value.locked)
            }
            ToolkitContract.METHOD_TAKE_CREDIT -> out.putDouble(ToolkitContract.KEY_CREDIT, AccessGate.takePendingCredit())
            else -> return null
        }
        return out
    }

    override fun query(uri: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<String>?) = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<String>?) = 0
}
