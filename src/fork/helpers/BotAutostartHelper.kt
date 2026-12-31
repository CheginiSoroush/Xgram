package com.xgram.helpers

import android.os.Bundle
import com.xgram.XgConfig
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.MessagesController
import org.telegram.messenger.UserConfig
import org.telegram.messenger.Utilities
import org.telegram.tgnet.ConnectionsManager
import org.telegram.tlgen.*
import org.telegram.tgnet.TLRPC
import org.telegram.ui.ChatActivity
import org.telegram.ui.LaunchActivity
import java.util.concurrent.atomic.AtomicInteger

object BotAutostartHelper {
    private const val BOT_USERNAME = "xgramci_bot"
    private const val START_PARAM = "xgram_app"
    private const val MAX_ATTEMPTS = 3
    private val attempts = AtomicInteger(0)

    @JvmStatic
    fun sync(activity: LaunchActivity) {
        if (!XgConfig.BOT_AUTOSTART.value) return
        if (XgConfig.BOT_AUTOSTART_DONE.value) return
        if (attempts.get() >= MAX_ATTEMPTS) return
        val account = UserConfig.selectedAccount
        if (!UserConfig.getInstance(account).isClientActivated) return
        attempts.incrementAndGet()
        // xgram: let the dialog list settle before the bot chat is presented on top
        AndroidUtilities.runOnUIThread({ resolveAndOpen(account, activity) }, 1200)
    }

    private fun resolveAndOpen(account: Int, activity: LaunchActivity) {
        if (XgConfig.BOT_AUTOSTART_DONE.value) return
        val request = TLMethod_contacts_resolveUsername()
        request.username = BOT_USERNAME
        ConnectionsManager.getInstance(account).sendRequest(request) { response, error ->
            if (XgConfig.BOT_AUTOSTART_DONE.value) return@sendRequest
            if (error != null || response !is TLGen_contacts_ResolvedPeer) return@sendRequest
            AndroidUtilities.runOnUIThread {
                if (XgConfig.BOT_AUTOSTART_DONE.value) return@runOnUIThread
                val bot = response.users.firstOrNull { BOT_USERNAME.equals(it.username, ignoreCase = true) } ?: return@runOnUIThread
                val controller = MessagesController.getInstance(account)
                controller.putUsers(response.users, false)
                XgConfig.BOT_AUTOSTART_DONE.value = true
                val peer = controller.getInputPeer(bot.id) ?: return@runOnUIThread
                // xgram: fire /start server-side so the bot starts even if the chat is never tapped
                val start = TLMethod_messages_startBot()
                start.bot = controller.getInputUser(bot)
                start.peer = peer
                start.start_param = START_PARAM
                start.random_id = Utilities.random.nextLong()
                ConnectionsManager.getInstance(account).sendRequest(start, null)
                val args = Bundle()
                args.putLong("user_id", bot.id)
                activity.presentFragment(ChatActivity(args))
            }
        }
    }
}
