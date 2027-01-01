package com.xgram.helpers.login

import android.content.Context
import android.text.InputType
import android.widget.EditText
import android.widget.FrameLayout
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.BuildVars
import org.telegram.messenger.FileLog
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.tgnet.ConnectionsManager
import org.telegram.tgnet.InputSerializedData
import org.telegram.tgnet.OutputSerializedData
import org.telegram.tgnet.TLMethod
import org.telegram.tgnet.TLObject
import org.telegram.tlgen.*
import org.telegram.tgnet.TLRPC
import org.telegram.tlgen.TLGen_auth_Authorization
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.LoginActivity

object BotSignInHelper {

    // xgram: fork strings (Xg*) live in the resource table, but upstream strings like OK/Cancel
    // may be stripped from it — the fork build only ships the subset upstream's own shrink pass
    // kept, because upstream code never reads strings directly (it goes through
    // LocaleController's language-pack map). Reading an upstream string through
    // context.getString(R.string.…) throws Resources$NotFoundException on EVERY device
    // (crash log 20261226: the bot-token dialog died on R.string.OK before it could open).
    // So every text here goes through LocaleController, like the rest of the app.
    @JvmStatic
    fun rowLabel(context: Context): String = LocaleController.getString(R.string.XgBotTokenSignIn)

    @JvmStatic
    fun signIn(fragment: LoginActivity?) {
        val login = fragment ?: return
        val context = login.parentActivity ?: return
        try {
            val input = EditText(context)
            input.hint = LocaleController.getString(R.string.XgBotTokenDialogHint)
            input.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            input.textSize = 18f
            input.isSingleLine = true
            val wrap = FrameLayout(context)
            val params = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT)
            params.leftMargin = AndroidUtilities.dp(24f)
            params.rightMargin = AndroidUtilities.dp(24f)
            wrap.addView(input, params)
            AlertDialog.Builder(context)
                .setTitle(LocaleController.getString(R.string.XgBotTokenSignIn))
                .setView(wrap)
                .setPositiveButton(LocaleController.getString(R.string.OK)) { _, _ ->
                    val token = input.text.toString().trim()
                    if (token.isNotEmpty()) send(login, token)
                }
                .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
                .show()
        } catch (t: Throwable) {
            // xgram: a resource/theme hiccup must cost the dialog, not the click handler
            FileLog.e("xg login: bot token dialog failed to open", t)
        }
    }

    private fun send(login: LoginActivity, token: String) {
        // xgram: send on THIS login screen's slot, never on selectedAccount. While the
        // add-account screen targets a fresh slot, selectedAccount still points at the
        // already-activated account — auth.importBotAuthorization over that authorized
        // session re-binds its auth key to the bot, which locks the signed-in account
        // and leaves the new slot session-less (admin device 2026-12-29). This now
        // matches the QR and LoginHelper.botTokenLogin paths, which both work.
        val account = login.currentAccount
        ConnectionsManager.getInstance(account).cleanup(false)
        ConnectionsManager.getInstance(account).sendRequest(
            BotAuthRequest(BuildVars.APP_ID, BuildVars.APP_HASH, token),
            { res, err ->
                AndroidUtilities.runOnUIThread {
                    if (res is TLGen_auth_Authorization_authorization) {
                        login.onAuthSuccess(res)
                    } else {
                        val context = login.parentActivity ?: return@runOnUIThread
                        // xgram: map the raw server token rejection to the BotFather guidance —
                        // a real token typo is the only reachable failure left on this path
                        val raw = err?.text.orEmpty()
                        val message = when {
                            raw.isEmpty() || raw.contains("ACCESS_TOKEN_INVALID") -> LocaleController.getString(R.string.XgBotTokenInvalid)
                            else -> raw
                        }
                        try {
                            AlertDialog.Builder(context)
                                .setTitle(LocaleController.getString(R.string.XgBotTokenSignIn))
                                .setMessage(message)
                                .setPositiveButton(LocaleController.getString(R.string.OK), null)
                                .show()
                        } catch (t: Throwable) {
                            FileLog.e("xg login: bot token error dialog failed", t)
                        }
                    }
                }
            },
            ConnectionsManager.RequestFlagFailOnServerErrors or
                ConnectionsManager.RequestFlagWithoutLogin or
                ConnectionsManager.RequestFlagTryDifferentDc or
                ConnectionsManager.RequestFlagEnableUnauthorized,
        )
    }
}

/** auth.importBotAuthorization#67a3ff2c flags:# api_id:int api_hash:string bot_auth_token:string = auth_Authorization */
class BotAuthRequest(private val apiId: Int, private val apiHash: String, private val botAuthToken: String) : TLMethod<TLObject>() {
    override fun serializeToStream(stream: OutputSerializedData) {
        stream.writeInt32(CONSTRUCTOR)
        stream.writeInt32(0)
        stream.writeInt32(apiId)
        stream.writeString(apiHash)
        stream.writeString(botAuthToken)
    }

    override fun deserializeResponseT(stream: InputSerializedData, constructor: Int, exception: Boolean): TLObject? =
        TLGen_auth_Authorization.TLdeserialize(stream, constructor, exception)

    override fun getName(): String = "auth.importBotAuthorization"

    companion object {
        // xgram: 0x67a3ff2c per the official TL schema (all layers) — matches LoginHelper.botTokenLogin;
        // the old 0x67a3dcc2 is not a constructor of any method, so the server always rejected the request
        const val CONSTRUCTOR = 0x67a3ff2c
    }
}
