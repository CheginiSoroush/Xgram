package com.xgram

import android.content.Context
import android.content.Intent
import android.os.Build
import com.xgram.helpers.CrashReporter
import com.xgram.helpers.LoginHelper
import com.xgram.helpers.ProxyVpnHelper
import com.xgram.helpers.ShortcutHelper
import com.xgram.helpers.SplashScreenHelper
import com.xgram.helpers.TabletModeHelper
import com.xgram.helpers.UrlCleanerHelper
import com.xgram.helpers.cloud.CloudSettingsHelper
import com.xgram.helpers.dialogs.DrawerHelper
import com.xgram.helpers.dialogs.LinkedChatsHelper
import com.xgram.helpers.font.FontHelper
import com.xgram.helpers.maps.MapsHelper
// #if PLUGINS
import com.xgram.helpers.plugins.PluginManager
import com.xgram.helpers.plugins.platform.PluginNotifications
import com.xgram.ui.settings.PluginReposActivity
// #endif
import com.xgram.helpers.security.PasscodeHelper
import com.xgram.helpers.theme.MonetHelper
import com.xgram.helpers.theme.NonIslandHelper
import com.xgram.helpers.update.ApkInstaller
import com.xgram.helpers.update.UpdateHelper
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.BuildConfig
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.MessageObject
import org.telegram.messenger.MessagesController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import org.telegram.messenger.UserConfig
import org.telegram.messenger.Utilities
import org.telegram.tgnet.TLObject
import org.telegram.tgnet.tl.TL_update
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.AnimatedEmojiDrawable
import org.telegram.ui.Components.AnimatedFloat
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.ChatActivityEnterView
import org.telegram.ui.Components.GestureDetector2
import org.telegram.ui.Components.GestureDetectorFixDoubleTap
import org.telegram.ui.LaunchActivity
import org.telegram.ui.LauncherIconController


object XgHooks {
    // xgram: preInit/init run from Application.attach before any UI — a throw here is a boot crash
    // loop with no recovery (the 20261220 anti-censorship pref incident). One broken helper must
    // cost only itself, so every boot step is isolated.
    private fun bootStep(tag: String, step: () -> Unit) {
        try {
            step()
        } catch (t: Throwable) {
            android.util.Log.e("XgHooks", "boot step '$tag' failed", t)
        }
    }

    @JvmStatic
    fun preInit(context: Context) {
        CrashReporter.install()
        bootStep("config load") { XgConfig.load(context) }
        // xgram: isTablet is read from AndroidUtilities' static block before the config exists, so re-apply it after loading
        bootStep("tablet mode") {
            TabletModeHelper.sync()
            AndroidUtilities.xg_resetTabletCache()
        }
        bootStep("native exit sweep") { CrashReporter.collectNativeExit(context) }
        bootStep("censorship") { com.xgram.helpers.proxy.CensorshipHelper.init() }
        bootStep("v2ray") { com.xgram.helpers.proxy.V2RayHelper.init() }
        bootStep("free proxies") { com.xgram.helpers.proxy.FreeProxiesHelper.init() }
        bootStep("proxy subscriptions") { com.xgram.helpers.proxy.ProxySubscriptionsHelper.init() }
    }

    /**
     * Runs once `ApplicationLoader` has armed its main-thread handler: until it does,
     * [AndroidUtilities.runOnUIThread] drops what it is given instead of posting it.
     */
    @JvmStatic
    fun init(context: Context) {
        bootStep("fonts") {
            FontHelper.init(context)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                FontHelper.installGlobal()
            }
        }
        bootStep("layout sync") {
            syncDoubleTapDelay()
            syncAnimationSpeed()
            syncChatInputRowHeight()
        }
        bootStep("archive scopes") { com.xgram.helpers.archive.ArchiveScope.init() }
        bootStep("memory trim") {
            (context.applicationContext as? android.app.Application)?.let { com.xgram.helpers.MemoryTrimHelper.init(it) }
        }
        bootStep("monet") {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MonetHelper.registerOverlayChangeReceiver(context)
                MonetHelper.registerThemeReloadReceiver(context)
            }
        }
        Utilities.globalQueue.postRunnable {
            bootStep("update sweep") {
                UpdateHelper.clearPendingIfInstalled()
                ApkInstaller.dismissInstalledNotification()
            }
        }
        Utilities.globalQueue.postRunnable {
            bootStep("cloud and proxy init") {
                CloudSettingsHelper.attachAutoSyncListener()
                ProxyVpnHelper.init(context)
                UrlCleanerHelper.preload()
            }
        }
        bootStep("batch downloads") { com.xgram.helpers.download.BatchDownloadQueue.resumeIfNeeded() }
        if (BuildConfig.XG_BUILD_TYPE == "debug") bootStep("slug check") { SearchRegistry.verifySlugs() }
        // #if PLUGINS
        bootStep("plugins") { PluginManager.init(context) }
        // #endif
    }

    @JvmStatic
    fun resolveClockFormat(): Boolean = when (XgConfig.CLOCK_FORMAT.value) {
        XgConfig.ClockFormatItem.TWELVE_HOUR -> false
        XgConfig.ClockFormatItem.TWENTY_FOUR_HOUR -> true
        else -> android.text.format.DateFormat.is24HourFormat(
            org.telegram.messenger.ApplicationLoader.applicationContext.createConfigurationContext(
                android.content.res.Resources.getSystem().configuration
            )
        )
    }

    @JvmStatic
    fun syncClockFormat() {
        org.telegram.messenger.LocaleController.is24HourFormat = resolveClockFormat()
        org.telegram.messenger.LocaleController.getInstance().recreateFormatters()
    }

    private val newMessagesObserver = NotificationCenter.NotificationCenterDelegate { id, acc, args ->
        if (id != NotificationCenter.didReceiveNewMessages) return@NotificationCenterDelegate
        @Suppress("UNCHECKED_CAST")
        val messages = args[1] as? ArrayList<MessageObject> ?: return@NotificationCenterDelegate
        for (msg in messages) onNewMessage(msg, acc)
    }

    // xgram: re-assert presence on reconnect because stock resets connection-level online state
    private val connectionStateObserver = NotificationCenter.NotificationCenterDelegate { id, acc, _ ->
        if (id != NotificationCenter.didUpdateConnectionState) return@NotificationCenterDelegate
        if (org.telegram.tgnet.ConnectionsManager.getInstance(acc).connectionState
            != org.telegram.tgnet.ConnectionsManager.ConnectionStateConnected
        ) return@NotificationCenterDelegate
        com.xgram.helpers.security.GhostHelper.syncPresence(acc)
    }

    @JvmStatic
    fun onAppBoot() {
        // #if PLUGINS
        PluginManager.onAppBoot()
        // #endif
    }

    @JvmStatic
    fun onMessagesControllerCreated(messagesController: MessagesController, account: Int) {
        MapsHelper.syncMapProvider(messagesController)
        com.xgram.helpers.dialogs.PinHelper.load(account)
        com.xgram.helpers.dialogs.HiddenDialogsHelper.load(account)
        com.xgram.helpers.dialogs.JoinedChannelRepair.run(account)
        com.xgram.helpers.dialogs.FolderMembershipHelper.load(account)
        com.xgram.helpers.dialogs.RecentChatsHelper.load(account)
        com.xgram.helpers.chat.BookmarksHelper.load(account)
        com.xgram.helpers.chat.AutoForwardHelper.load(account)
        com.xgram.helpers.security.PresenceHelper.load(account)
        com.xgram.helpers.security.GhostHelper.syncPresence(account)
        com.xgram.helpers.badges.BadgeRegistry.init(account)
        com.xgram.helpers.archive.ArchiveCache.schedulePrune(account)
        com.xgram.helpers.security.PresenceHelper.pruneIfNeeded(account)
        AndroidUtilities.runOnUIThread {
            val nc = NotificationCenter.getInstance(account)
            // xgram: drop stale observers before adding because MessagesController can recreate without clearing them
            nc.removeObserver(newMessagesObserver, NotificationCenter.didReceiveNewMessages)
            nc.addObserver(newMessagesObserver, NotificationCenter.didReceiveNewMessages)
            nc.removeObserver(connectionStateObserver, NotificationCenter.didUpdateConnectionState)
            nc.addObserver(connectionStateObserver, NotificationCenter.didUpdateConnectionState)
        }
    }

    fun onNewMessage(message: MessageObject, account: Int) {
        if (message.messageOwner != null) {
            UpdateHelper.onNewMessage(message.messageOwner)
            com.xgram.helpers.chat.AutoForwardHelper.onNewMessage(account, message)
        }
        com.xgram.helpers.dialogs.HiddenDialogsHelper.unhide(account, message.dialogId)
    }

    private fun systemAnimatorScale(): Float = try {
        android.provider.Settings.Global.getFloat(
            ApplicationLoader.applicationContext.contentResolver,
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        )
    } catch (_: Throwable) {
        1f
    }

    @JvmStatic
    fun safeAnimationSpeed(): Float {
        // xgram: raw-patch division sites (ActionBarLayout transition, predictive-back,
        // ProfileActivity smooth scroll) divide by this value; a corrupt imported 0/negative/non-finite
        // would make the duration Infinite and freeze fragment transitions forever. The animation
        // slider legitimately writes 9999f for "Instant" — only the broken domain falls back.
        val speed = XgConfig.ANIMATION_SPEED.value
        return if (speed.isFinite() && speed > 0f) speed else XgConfig.ANIMATION_SPEED.default
    }

    @JvmStatic
    fun syncAnimationSpeed() {
        try {
            // xgram: the slider legitimately writes 9999f for "instant", but an imported/corrupt
            // value of 0 or a non-finite float would set an infinite/zero duration scale and
            // break every AnimatedFloat — fall back to the default instead
            val safe = safeAnimationSpeed()
            Class.forName("android.animation.ValueAnimator")
                .getMethod("setDurationScale", Float::class.javaPrimitiveType)
                .invoke(null, systemAnimatorScale() / safe)
            AnimatedFloat.xg_multiplier = safe
        } catch (_: Throwable) {
        }
    }

    @JvmStatic
    fun onUpdate(update: TLObject?, account: Int) {
        if (update is TL_update.TL_updateUserStatus) {
            com.xgram.helpers.security.PresenceHelper.onStatusUpdate(update, account)
        }
        LoginHelper.onUpdate(update, account)
    }

    @JvmStatic
    fun handleIntent(activity: LaunchActivity, intent: Intent?, restore: Boolean): Boolean {
        return PasscodeHelper.tryHandleDeepLink(activity, intent)
            || SearchRegistry.tryHandleDeepLink(activity, intent)
            || tryHandleUpdateDeepLink(activity, intent)
            // #if PLUGINS
            || com.xgram.helpers.plugins.market.MarketLinks.tryHandleDeepLink(activity, intent)
            || PluginReposActivity.tryHandleDeepLink(activity, intent)
            || PluginNotifications.tryHandleClick(intent, restore)
            // #endif
            || tryHandleFunDeepLink(activity, intent)
            || ShortcutHelper.handleAction(activity, intent)
    }

    private fun tryHandleUpdateDeepLink(activity: LaunchActivity, intent: Intent?): Boolean {
        val uri = intent?.data ?: return false
        if (uri.scheme != "tg") return false
        val host = uri.host ?: uri.schemeSpecificPart?.removePrefix("//")?.substringBefore('/')
        if (host != "update") return false
        UpdateHelper.checkForCustomUpdate(true) {
            if (UpdateHelper.pendingBetaUpdate != null) UpdateHelper.revealPendingUpdate()
        }
        return true
    }

    private fun tryHandleFunDeepLink(activity: LaunchActivity, intent: Intent?): Boolean {
        val uri = intent?.data ?: return false
        if (uri.scheme != "tg") return false
        val host = uri.host ?: uri.schemeSpecificPart?.removePrefix("//")?.substringBefore('/')
        val (emojiId, text) = when (host) {
            "nya" -> 6323275213672810256L to "meow~"
            "woof" -> 5776133475794950313L to "woof :3"
            else -> return false
        }
        val account = UserConfig.selectedAccount
        if (!UserConfig.getInstance(account).isClientActivated) return true
        AnimatedEmojiDrawable.getDocumentFetcher(account).fetchDocument(emojiId) { document ->
            val fragment = activity.actionBarLayout?.lastFragment ?: return@fetchDocument
            BulletinFactory.of(fragment).createEmojiBulletin(document, text).show()
        }
        return true
    }

    @JvmStatic
    fun onAuthSuccess(account: Int) {
        PasscodeHelper.removeForAccount(account)
        com.xgram.helpers.security.PresenceHelper.load(account)
        com.xgram.helpers.accounts.BotAccountHelper.ensurePolling()
    }

    @JvmStatic
    fun onResume(launchActivity: LaunchActivity) {
        com.xgram.helpers.BotAutostartHelper.sync(launchActivity)
        SplashScreenHelper.sync(launchActivity)
        com.xgram.helpers.RefreshRateHelper.sync(launchActivity)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MonetHelper.refreshMonetThemeIfChanged()
        }
        val bg = Theme.getColor(Theme.key_windowBackgroundWhite)
        launchActivity.window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(bg))
        CrashReporter.maybeShowReportSheet(launchActivity)
        // xgram: always-on diagnostics — crash report + full snapshot go out without asking
        com.xgram.helpers.FeedbackReporter.autoReportAtStartup()
        com.xgram.helpers.accounts.BotAccountHelper.ensurePolling()
        com.xgram.helpers.LogsHelper.trimIfNeeded()
        ProxyVpnHelper.reconcile()
        DrawerHelper.refreshUpdateState()
        com.xgram.helpers.ChannelReminderHelper.maybeShow(launchActivity)
        com.xgram.helpers.security.GhostHelper.syncPresence(org.telegram.messenger.UserConfig.selectedAccount)
        // #if PLUGINS
        PluginManager.onAppInteractive()
        com.xgram.helpers.plugins.PluginCrashDialog.maybeShow(launchActivity)
        // #endif
    }

    @JvmStatic
    fun onFragmentResume(fragment: BaseFragment) {
        LinkedChatsHelper.onFragmentResume(fragment)
    }

    @JvmStatic
    fun onFragmentPause(fragment: BaseFragment) {
        LinkedChatsHelper.onFragmentPause(fragment)
    }

    @JvmStatic
    fun syncDoubleTapDelay() {
        val delay = XgConfig.DOUBLE_TAP_DELAY.value
        GestureDetectorFixDoubleTap.GestureDetectorCompatImplBase.DOUBLE_TAP_TIMEOUT = delay
        GestureDetector2.DOUBLE_TAP_TIMEOUT = delay
    }

    @JvmStatic
    fun syncChatInputRowHeight() {
        val height = NonIslandHelper.chatInputRowHeight()
        val delta = (height - 44) / 2
        ChatActivityEnterView.DEFAULT_HEIGHT = height
        ChatActivityEnterView.xg_FIELD_PADDING_TOP = 9 + delta
        ChatActivityEnterView.xg_FIELD_PADDING_BOTTOM = 10 + delta
        ChatActivityEnterView.xg_ICON_PADDING = 7.5f + delta
    }

    @JvmStatic
    fun getCurrentAppIconLicense(): CharSequence {
        val current = LauncherIconController.LauncherIcon.entries
            .firstOrNull { LauncherIconController.isEnabled(it) }
        val resId = when (current) {
            LauncherIconController.LauncherIcon.DEFAULT,
            LauncherIconController.LauncherIcon.OLD -> R.string.XgAppIconLicenseXgram
            else -> if (current?.concept == true) R.string.XgAppIconLicenseConcept else R.string.XgAppIconLicenseTelegram
        }
        return AndroidUtilities.replaceTags(getString(resId))
    }
}
