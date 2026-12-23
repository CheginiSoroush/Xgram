package com.xgram.helpers.login

import android.app.Activity
import android.content.Context
import android.text.InputType
import android.widget.EditText
import android.widget.FrameLayout
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.BuildVars
import org.telegram.messenger.R
import org.telegram.messenger.UserConfig
import org.telegram.tgnet.ConnectionsManager
import org.telegram.tgnet.InputSerializedData
import org.telegram.tgnet.OutputSerializedData
import org.telegram.tgnet.TLObject
import org.telegram.tgnet.TLRPC
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.LoginActivity

object BotSignInHelper {

    @JvmStatic
    fun rowLabel(context: Context): String = context.getString(R.string.XgBotTokenSignIn)

    @JvmStatic
    fun signIn(fragment: LoginActivity?) {
        val login = fragment ?: return
        val context = login.parentActivity ?: return
        val input = EditText(context)
        input.hint = context.getString(R.string.XgBotTokenDialogHint)
        input.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        input.textSize = 18f
        input.isSingleLine = true
        val wrap = FrameLayout(context)
        val params = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT)
        params.leftMargin = AndroidUtilities.dp(24f)
        params.rightMargin = AndroidUtilities.dp(24f)
        wrap.addView(input, params)
        AlertDialog.Builder(context)
            .setTitle(context.getString(R.string.XgBotTokenSignIn))
            .setView(wrap)
            .setPositiveButton(context.getString(R.string.OK)) { _, _ ->
                val token = input.text.toString().trim()
                if (token.isNotEmpty()) send(login, token)
            }
            .setNegativeButton(context.getString(R.string.Cancel), null)
            .show()
    }

    private fun send(login: LoginActivity, token: String) {
        ConnectionsManager.getInstance(UserConfig.selectedAccount).sendRequest(
            BotAuthRequest(BuildVars.APP_ID, BuildVars.APP_HASH, token),
            { res, err ->
                AndroidUtilities.runOnUIThread {
                    if (res is TLRPC.TL_auth_authorization) {
                        login.onAuthSuccess(res)
                    } else {
                        val context = login.parentActivity ?: return@runOnUIThread
                        val message = err?.text?.takeIf { it.isNotEmpty() } ?: context.getString(R.string.XgBotTokenInvalid)
                        AlertDialog.Builder(context)
                            .setTitle(context.getString(R.string.XgBotTokenSignIn))
                            .setMessage(message)
                            .setPositiveButton(context.getString(R.string.OK), null)
                            .show()
                    }
                }
            },
            ConnectionsManager.RequestFlagFailOnServerErrors or ConnectionsManager.RequestFlagWithoutLogin,
        )
    }
}

/** auth.importBotAuthorization#67a3ff2c flags:# api_id:int api_hash:string bot_auth_token:string = auth_Authorization */
class BotAuthRequest(private val apiId: Int, private val apiHash: String, private val botAuthToken: String) : TLObject() {
    override fun serializeToStream(stream: OutputSerializedData) {
        stream.writeInt32(CONSTRUCTOR)
        stream.writeInt32(0)
        stream.writeInt32(apiId)
        stream.writeString(apiHash)
        stream.writeString(botAuthToken)
    }

    override fun deserializeResponse(stream: InputSerializedData, constructor: Int, exception: Boolean): TLObject? =
        TLRPC.auth_Authorization.TLdeserialize(stream, constructor, exception)

    override fun toString(): String = "auth.importBotAuthorization"

    companion object {
        // xgram: 0x67a3ff2c per the official TL schema (all layers) — matches LoginHelper.botTokenLogin;
        // the old 0x67a3dcc2 is not a constructor of any method, so the server always rejected the request
        const val CONSTRUCTOR = 0x67a3ff2c
    }
}
