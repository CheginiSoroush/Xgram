package com.xgram.helpers.cloud

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import org.telegram.messenger.AccountInstance
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.Utilities
import org.telegram.tlgen.*
import org.telegram.tgnet.TLRPC
import org.telegram.tgnet.tl.TL_bots
import com.xgram.helpers.WebAppHelper

object CloudStorageHelper {
    private val gson = Gson()
    private val mapType = object : TypeToken<HashMap<String, String>>() {}.type

    fun setItem(account: Int, key: String, value: String, callback: Utilities.Callback2<String, String>?) {
        invoke(account, "saveStorageValue", gson.toJson(mapOf("key" to key, "value" to value)), callback)
    }

    fun getItem(account: Int, key: String, callback: Utilities.Callback2<String, String>) {
        getItems(account, arrayOf(key)) { res, error ->
            callback.run(res?.get(key), error)
        }
    }

    fun getItems(account: Int, keys: Array<String>, callback: Utilities.Callback2<HashMap<String, String>, String>) {
        invoke(account, "getStorageValues", gson.toJson(mapOf("keys" to keys))) { res, error ->
            if (error != null) return@invoke callback.run(null, error)
            try {
                callback.run(gson.fromJson(res, mapType), null)
            } catch (e: Exception) {
                callback.run(null, e.message)
            }
        }
    }

    fun removeItems(account: Int, keys: Array<String>, callback: Utilities.Callback2<String, String>?) {
        invoke(account, "deleteStorageValues", gson.toJson(mapOf("keys" to keys)), callback)
    }

    fun getKeys(account: Int, callback: Utilities.Callback2<Array<String>, String>) {
        invoke(account, "getStorageKeys", "{}") { res, error ->
            if (error != null) return@invoke callback.run(null, error)
            try {
                callback.run(gson.fromJson(res, Array<String>::class.java), null)
            } catch (e: Exception) {
                callback.run(null, e.message)
            }
        }
    }

    private fun invoke(
        account: Int,
        method: String,
        data: String,
        callback: Utilities.Callback2<String, String>?,
    ) = invoke(account, method, data, callback, true)

    private fun invoke(
        account: Int,
        method: String,
        data: String,
        callback: Utilities.Callback2<String, String>?,
        allowResolve: Boolean,
    ) {
        val acc = AccountInstance.getInstance(account)
        val bot = acc.messagesController.getUser(WebAppHelper.HELPER_BOT_ID)
        if (bot != null && bot.access_hash != 0L) {
            sendCustomMethod(acc, bot, method, data, callback)
            return
        }
        if (!allowResolve) {
            callback?.run(null, "USER_NOT_FOUND")
            return
        }
        // xgram: resolve the helper bot on the account the storage belongs to and pass the
        // resolved user straight through, so a stale cached entry or a recreated bot id can
        // never turn into a blind USER_NOT_FOUND again; real RPC errors are surfaced instead
        val req = TLMethod_contacts_resolveUsername()
        req.username = WebAppHelper.HELPER_BOT_USERNAME
        acc.connectionsManager.sendRequest(req) { res, error ->
            AndroidUtilities.runOnUIThread {
                if (callback == null) return@runOnUIThread
                val resolved = when (res) {
                    is TLGen_contacts_ResolvedPeer -> {
                        acc.messagesController.putUsers(res.users, false)
                        acc.messagesController.putChats(res.chats, false)
                        res.users.firstOrNull {
                            it.id == WebAppHelper.HELPER_BOT_ID || it.username == WebAppHelper.HELPER_BOT_USERNAME
                        } ?: res.users.firstOrNull()
                    }
                    else -> null
                }
                if (resolved == null) {
                    callback.run(null, error?.text ?: "USER_NOT_FOUND")
                    return@runOnUIThread
                }
                sendCustomMethod(acc, resolved, method, data, callback)
            }
        }
    }

    private fun sendCustomMethod(
        acc: AccountInstance,
        bot: TLGen_User,
        method: String,
        data: String,
        callback: Utilities.Callback2<String, String>?,
    ) {
        val input = acc.messagesController.getInputUser(bot)
        if (input == null) {
            callback?.run(null, "USER_NOT_FOUND")
            return
        }
        val req = TLMethod_bots_invokeWebViewCustomMethod()
        req.bot = input
        req.custom_method = method
        req.params = TLGen_DataJSON()
        req.params.data = data
        acc.connectionsManager.sendRequest(req) { res, error ->
            AndroidUtilities.runOnUIThread {
                if (callback == null) return@runOnUIThread
                when {
                    error != null -> callback.run(null, error.text)
                    res is TLGen_DataJSON -> callback.run(res.data, null)
                    else -> callback.run(null, null)
                }
            }
        }
    }
}
