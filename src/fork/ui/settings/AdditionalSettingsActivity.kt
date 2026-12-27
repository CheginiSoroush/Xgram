package com.xgram.ui.settings

import android.content.Context
import android.graphics.Canvas
import android.graphics.PorterDuff
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.xgram.XgConfig
import com.xgram.SearchRegistry
import com.xgram.helpers.badges.BadgeRegistry
import com.xgram.helpers.CrashReporter
import com.xgram.helpers.FeedbackReporter
import com.xgram.helpers.XgUtils
import com.xgram.helpers.LogsHelper
import com.xgram.helpers.SystemInfo
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.AndroidUtilities.dp
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.FileLoader
import org.telegram.messenger.FileLog
import org.telegram.messenger.LocaleController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import org.telegram.messenger.SharedConfig
import org.telegram.messenger.UserConfig
import org.telegram.messenger.browser.Browser
import org.telegram.messenger.Utilities
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Cells.NotificationsCheckCell
import org.telegram.ui.Cells.TextCheckCell
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.ItemOptions
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import org.telegram.ui.IUpdateLayout
import org.telegram.ui.LaunchActivity
import org.telegram.ui.UpdateLayoutWrapper

class AdditionalSettingsActivity : SettingsPageActivity(), NotificationCenter.NotificationCenterDelegate {
    override fun getTitle(): CharSequence = LocaleController.getString(R.string.XgAbout)

    private var updateLayout: IUpdateLayout? = null
    private var updateWrapper: UpdateLayoutWrapper? = null

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        context?.let { items.add(UItem.asCustomShadow(XgSettingsHeader(it))) }
        items.add(UItem.asShadow(null))
        items.add(
            UItem.asButton(
                BUTTON_CHANNEL_LINK,
                R.drawable.xgram_telegram,
                LocaleController.getString(R.string.XgAboutChannel),
                "@Xgram"
            )
        )
        items.add(
            UItem.asButton(
                BUTTON_GITHUB,
                R.drawable.xgram_github,
                LocaleController.getString(R.string.XgAboutGitHub),
                "Xgram/android"
            )
        )
        items.add(mkTwoLineEntry(BUTTON_DONATE, R.drawable.xgram_support, LocaleController.getString(R.string.XgDonateRow), LocaleController.getString(R.string.XgDonateRowInfo), chevron = true))
        items.add(UItem.asShadow(null))
        items.add(
            mkTwoLineCheckItem(
                TOGGLE_HIDE_DEV_BADGES,
                R.string.XgHideDevBadges,
                R.string.XgHideDevBadgesInfo,
                XgConfig.HIDE_DEV_BADGES.value,
            )
        )
        items.add(UItem.asShadow(null))

        items.add(UItem.asHeader(LocaleController.getString(R.string.XgUpdates)))
        items.add(
            mkTwoLineCheckItem(
                TOGGLE_AUTO_UPDATE_CHECK,
                R.string.XgAutoUpdateCheck,
                R.string.XgAutoUpdateCheckInfo,
                XgConfig.UPDATES_ENABLED.value,
            )
        )
        items.add(
            mkTwoLineCheckItem(
                TOGGLE_BOT_AUTOSTART,
                R.string.XgBotAutostart,
                R.string.XgBotAutostartInfo,
                XgConfig.BOT_AUTOSTART.value,
            )
        )
        if (XgConfig.UPDATES_ENABLED.value) {
            items.add(
                mkTwoLineCheckItem(
                    TOGGLE_UPDATES_INCLUDE_BETA,
                    R.string.XgUpdatesIncludeBeta,
                    R.string.XgUpdatesIncludeBetaInfo,
                    XgConfig.UPDATES_INCLUDE_BETA.value,
                )
            )
        }
        items.add(UItem.asShadow(null))

        items.add(UItem.asHeader(LocaleController.getString(R.string.XgLogs)))
        items.add(
            UItem.asCheck(
                TOGGLE_LOGS_ENABLED,
                LocaleController.getString(R.string.XgLogsEnabled),
            ).setChecked(LogsHelper.isEnabled())
        )
        if (LogsHelper.isEnabled()) {
            items.add(
                mkTwoLineCheckItem(
                    TOGGLE_LOGS_REDACT,
                    R.string.XgLogsRedact,
                    R.string.XgLogsRedactInfo,
                    XgConfig.LOGS_REDACT.value,
                )
            )
            getOrCreateLogsRow()?.let { items.add(UItem.asCustom(it)) }
            getOrCreateHeapRow()?.let { items.add(UItem.asCustom(it)) }
        }
        items.add(UItem.asShadow(null))

        items.add(UItem.asButton(BUTTON_COPY_SYSINFO, R.drawable.xgram_about, LocaleController.getString(R.string.XgLogsCopySystemInfo)))
        if (FeedbackReporter.configured()) {
            // xgram: consent-first upload of logs/system info to the project's GitHub tracker
            items.add(UItem.asButton(BUTTON_SEND_FEEDBACK, R.drawable.xgram_share_logs, LocaleController.getString(R.string.XgFeedbackSend)))
            items.add(UItem.asButton(BUTTON_SEND_FULL_DIAGNOSTICS, R.drawable.xgram_share_logs, LocaleController.getString(R.string.XgFeedbackFullSend)))
        }
        items.add(UItem.asShadow(null))

        items.add(
            mkTwoLineCheckItem(
                TOGGLE_SETTINGS_WEB_LINKS,
                R.string.XgSettingsWebLinks,
                R.string.XgSettingsWebLinksInfo,
                XgConfig.SETTINGS_WEB_LINKS.value,
            )
        )
        items.add(UItem.asShadow(null))
    }

    override fun createView(context: Context): View {
        val root = super.createView(context) as FrameLayout

        val wrapper = UpdateLayoutWrapper(context)
        root.addView(
            wrapper,
            LayoutHelper.createFrame(
                LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT,
                Gravity.BOTTOM,
            ),
        )
        updateWrapper = wrapper

        val ul = ApplicationLoader.applicationLoaderInstance?.takeUpdateLayout(parentActivity, wrapper)
        updateLayout = ul
        ul?.updateAppUpdateViews(UserConfig.selectedAccount, false)
        updateListPadding()

        return root
    }

    override fun onInsets(left: Int, top: Int, right: Int, bottom: Int) {
        updateWrapper?.setPadding(0, 0, 0, bottom)
        super.onInsets(left, top, right, bottom)
    }

    override fun getListExtraBottomPadding(): Int = if (SharedConfig.isAppUpdateAvailable()) dp(44f) else 0

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        when (item.id) {
            TOGGLE_AUTO_UPDATE_CHECK -> {
                val new = XgConfig.UPDATES_ENABLED.toggle()
                (view as? NotificationsCheckCell)?.isChecked = new
                listView?.adapter?.update(true)
            }

            TOGGLE_UPDATES_INCLUDE_BETA -> {
                val new = XgConfig.UPDATES_INCLUDE_BETA.toggle()
                (view as? NotificationsCheckCell)?.isChecked = new
            }

            TOGGLE_BOT_AUTOSTART -> (view as? NotificationsCheckCell)?.isChecked = XgConfig.BOT_AUTOSTART.toggle()

            TOGGLE_HIDE_DEV_BADGES -> {
                (view as? NotificationsCheckCell)?.isChecked = XgConfig.HIDE_DEV_BADGES.toggle()
                // xgram: update badge on cached TLRPC user/chat objects so toggle takes effect without app restart
                BadgeRegistry.refreshCached()
            }

            TOGGLE_LOGS_REDACT -> (view as? NotificationsCheckCell)?.isChecked = XgConfig.LOGS_REDACT.toggle()

            TOGGLE_SETTINGS_WEB_LINKS -> {
                (view as? NotificationsCheckCell)?.isChecked = XgConfig.SETTINGS_WEB_LINKS.toggle()
                SearchRegistry.refreshLinks()
            }

            TOGGLE_LOGS_ENABLED -> {
                if (LogsHelper.isEnabled()) {
                    setLogsEnabled(false, view)
                } else {
                    AlertDialog.Builder(parentActivity ?: return)
                        .setTitle(LocaleController.getString(R.string.XgLogsPrivacyTitle))
                        .setMessage(LocaleController.getString(R.string.XgLogsPrivacyText))
                        .setPositiveButton(LocaleController.getString(R.string.XgLogsEnableAction)) { _, _ -> setLogsEnabled(true, view) }
                        .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
                        .show()
                }
            }

            BUTTON_COPY_SYSINFO -> {
                AndroidUtilities.addToClipboard(SystemInfo.build())
                BulletinFactory.of(this).createCopyBulletin(
                    LocaleController.getString(R.string.XgLogsSystemInfoCopied)
                ).show()
            }

            BUTTON_SEND_FEEDBACK -> {
                val activity = parentActivity ?: return
                FeedbackReporter.promptAndSend(activity, includeCrash = false)
            }

            BUTTON_SEND_FULL_DIAGNOSTICS -> {
                val activity = parentActivity ?: return
                FeedbackReporter.sendFullDiagnostics(activity)
            }

            BUTTON_DONATE -> presentFragment(DonateActivity())

            BUTTON_CHANNEL_LINK -> Browser.openUrl(context ?: return, com.xgram.helpers.ChannelReminderHelper.CHANNEL_URL)

            BUTTON_GITHUB -> Browser.openUrl(context ?: return, "https://github.com/CheginiSoroush/Xgram")

        }
    }

    override fun onFragmentCreate(): Boolean {
        val ok = super.onFragmentCreate()
        val global = NotificationCenter.getGlobalInstance()
        global.addObserver(this, NotificationCenter.appUpdateAvailable)
        global.addObserver(this, NotificationCenter.appUpdateLoading)
        for (account in 0 until UserConfig.MAX_ACCOUNT_COUNT) {
            val nc = NotificationCenter.getInstance(account)
            nc.addObserver(this, NotificationCenter.fileLoadProgressChanged)
            nc.addObserver(this, NotificationCenter.fileLoaded)
            nc.addObserver(this, NotificationCenter.fileLoadFailed)
        }
        return ok
    }

    override fun onFragmentDestroy() {
        val global = NotificationCenter.getGlobalInstance()
        global.removeObserver(this, NotificationCenter.appUpdateAvailable)
        global.removeObserver(this, NotificationCenter.appUpdateLoading)
        for (account in 0 until UserConfig.MAX_ACCOUNT_COUNT) {
            val nc = NotificationCenter.getInstance(account)
            nc.removeObserver(this, NotificationCenter.fileLoadProgressChanged)
            nc.removeObserver(this, NotificationCenter.fileLoaded)
            nc.removeObserver(this, NotificationCenter.fileLoadFailed)
        }
        super.onFragmentDestroy()
    }

    override fun didReceivedNotification(id: Int, account: Int, vararg args: Any?) {
        val ul = updateLayout ?: return
        val acct = UserConfig.selectedAccount
        when (id) {
            NotificationCenter.appUpdateAvailable -> {
                val animated = args.getOrNull(0) as? Boolean ?: true
                ul.updateAppUpdateViews(acct, animated)
                updateListPadding()
            }

            NotificationCenter.appUpdateLoading -> {
                ul.updateFileProgress(null)
                ul.updateAppUpdateViews(acct, true)
            }

            NotificationCenter.fileLoadProgressChanged -> {
                ul.updateFileProgress(args)
            }

            NotificationCenter.fileLoaded, NotificationCenter.fileLoadFailed -> {
                val name = args.getOrNull(0) as? String ?: return
                val doc = SharedConfig.pendingAppUpdate?.document ?: return
                if (name == FileLoader.getAttachFileName(doc)) {
                    ul.updateAppUpdateViews(acct, true)
                }
            }
        }
    }

    private var logsRow: View? = null
    private var logsSizeText: TextView? = null
    private var logsSize: Long = -1L

    private fun getOrCreateLogsRow(): View? {
        logsRow?.let { return it }
        val ctx = context ?: return null
        val row = object : LinearLayout(ctx) {
            override fun dispatchDraw(canvas: Canvas) {
                super.dispatchDraw(canvas)
                canvas.drawLine(
                    dp(20f).toFloat(),
                    height - 1f,
                    width.toFloat(),
                    height.toFloat(),
                    Theme.dividerPaint,
                )
            }
        }.apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(50f)
            setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite))
            setPadding(dp(21f), 0, dp(8f), 0)
        }
        val size = TextView(ctx).apply {
            setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText))
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16f)
            text = logsSizeLabel(logsSize)
        }
        logsSizeText = size
        row.addView(size, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(buildLogsIconButton(ctx, R.drawable.xgram_cache_clear, R.string.XgLogsClear) {
            FileLog.cleanupLogs()
            refreshLogsSize()
            BulletinFactory.of(this).createSimpleBulletin(
                R.raw.chats_infotip,
                LocaleController.getString(R.string.XgLogsCleared),
            ).show()
        })
        row.addView(buildLogsIconButton(ctx, R.drawable.xgram_share_logs, R.string.XgLogsShare) { anchor ->
            showShareMenu(anchor)
        })
        logsRow = row
        refreshLogsSize()
        return row
    }

    private fun buildLogsIconButton(
        ctx: Context, iconRes: Int, contentDescRes: Int, onClick: (anchor: View) -> Unit,
    ): ImageView = ImageView(ctx).apply {
        setImageResource(iconRes)
        setColorFilter(Theme.getColor(Theme.key_windowBackgroundWhiteGrayIcon), PorterDuff.Mode.MULTIPLY)
        background = Theme.createSelectorDrawable(
            Theme.getColor(Theme.key_listSelector), Theme.RIPPLE_MASK_CIRCLE_20DP,
        )
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        contentDescription = LocaleController.getString(contentDescRes)
        layoutParams = LinearLayout.LayoutParams(dp(44f), dp(44f))
        setOnClickListener { onClick(this) }
    }

    private fun showShareMenu(anchor: View) {
        val opts = ItemOptions.makeOptions(this, anchor)
        opts.add(R.drawable.msg_archive, LocaleController.getString(R.string.XgLogsShareZip)) {
            val activity = parentActivity as? LaunchActivity ?: return@add
            LogsHelper.shareZip(activity, ::onShareDone)
        }
        opts.add(R.drawable.msg_log, LocaleController.getString(R.string.XgLogsShareCurrent)) {
            val activity = parentActivity as? LaunchActivity ?: return@add
            LogsHelper.shareCurrent(activity, ::onShareDone)
        }
        opts.setGravity(Gravity.END).show()
    }

    private fun setLogsEnabled(enabled: Boolean, view: View) {
        LogsHelper.setEnabled(enabled)
        (view as? TextCheckCell)?.isChecked = enabled
        if (enabled) refreshLogsSize()
        listView?.adapter?.update(true)
    }

    private fun onShareDone(ok: Boolean) {
        if (!ok) BulletinFactory.of(this).createErrorBulletin(
            LocaleController.getString(R.string.XgLogsShareError)
        ).show()
    }

    private var heapRow: View? = null
    private var heapUsageText: TextView? = null

    private fun getOrCreateHeapRow(): View? {
        heapRow?.let { refreshHeapUsage(); return it }
        val ctx = context ?: return null
        val row = object : LinearLayout(ctx) {
            override fun dispatchDraw(canvas: Canvas) {
                super.dispatchDraw(canvas)
                canvas.drawLine(
                    dp(20f).toFloat(),
                    height - 1f,
                    width.toFloat(),
                    height.toFloat(),
                    Theme.dividerPaint,
                )
            }
        }.apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(50f)
            setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite))
            setPadding(dp(21f), 0, dp(8f), 0)
        }
        val usage = TextView(ctx).apply {
            setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText))
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16f)
        }
        heapUsageText = usage
        row.addView(usage, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(buildLogsIconButton(ctx, R.drawable.xgram_cache_temp, R.string.XgLogsRunGc) {
            val rt = Runtime.getRuntime()
            rt.gc()
            BulletinFactory.of(this).createErrorBulletin("Runtime GC finished").show()
            refreshHeapUsage()
        })
        row.addView(buildLogsIconButton(ctx, R.drawable.xgram_backup_export, R.string.XgLogsMakeHeapDump) {
            confirmAndMakeHeapDump()
        })
        heapRow = row
        refreshHeapUsage()
        return row
    }

    private fun confirmAndMakeHeapDump() {
        val activity = parentActivity as? LaunchActivity ?: return
        AlertDialog.Builder(activity)
            .setTitle(LocaleController.getString(R.string.XgLogsMakeHeapDump))
            .setMessage(AndroidUtilities.replaceTags(LocaleController.getString(R.string.XgLogsHeapDumpWarning)))
            .setPositiveButton(LocaleController.getString(R.string.Continue)) { _, _ -> makeHeapDump(activity) }
            .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
            .show()
    }

    private fun makeHeapDump(activity: LaunchActivity) {
        val progress = AlertDialog(activity, AlertDialog.ALERT_TYPE_MESSAGE).apply {
            setMessage(LocaleController.getString(R.string.XgLogsMakingHeapDump))
            setCanCancel(false)
        }
        progress.show()
        // xgram: delay heap dump so dialog can render a frame before thread freezes
        AndroidUtilities.runOnUIThread({
            var ok = true
            try {
                CrashReporter.dumpAndSaveHeap(activity)
            } catch (e: Throwable) {
                ok = false
                FileLog.e(e)
            } finally {
                progress.dismiss()
                refreshHeapUsage()
            }
            if (!ok) BulletinFactory.of(this).createErrorBulletin(
                LocaleController.getString(R.string.XgLogsShareError)
            ).show()
        }, 150)
    }

    private fun refreshHeapUsage() {
        val rt = Runtime.getRuntime()
        val used = rt.totalMemory() - rt.freeMemory()
        heapUsageText?.text = LocaleController.formatString(
            R.string.XgLogsHeapUsage,
            AndroidUtilities.formatFileSize(used),
            AndroidUtilities.formatFileSize(rt.maxMemory()),
        )
    }

    private fun logsSizeLabel(size: Long): String = LocaleController.formatString(
        R.string.XgLogsSize,
        if (size < 0) "…" else AndroidUtilities.formatFileSize(size),
    )

    private fun refreshLogsSize() {
        logsSize = -1L
        logsSizeText?.text = logsSizeLabel(-1L)
        Utilities.globalQueue.postRunnable {
            val size = LogsHelper.computeSize()
            AndroidUtilities.runOnUIThread {
                logsSize = size
                logsSizeText?.text = logsSizeLabel(size)
            }
        }
    }

    companion object {
        private val TOGGLE_AUTO_UPDATE_CHECK = XgUtils.generateId()
        private val TOGGLE_BOT_AUTOSTART = XgUtils.generateId()
        private val TOGGLE_UPDATES_INCLUDE_BETA = XgUtils.generateId()
        private val TOGGLE_HIDE_DEV_BADGES = XgUtils.generateId()
        private val TOGGLE_LOGS_ENABLED = XgUtils.generateId()
        private val TOGGLE_LOGS_REDACT = XgUtils.generateId()
        private val BUTTON_DONATE = XgUtils.generateId()
        private val BUTTON_CHANNEL_LINK = XgUtils.generateId()
        private val BUTTON_GITHUB = XgUtils.generateId()
        private val BUTTON_COPY_SYSINFO = XgUtils.generateId()
        private val BUTTON_SEND_FEEDBACK = XgUtils.generateId()
        private val BUTTON_SEND_FULL_DIAGNOSTICS = XgUtils.generateId()
        private val TOGGLE_SETTINGS_WEB_LINKS = XgUtils.generateId()

        @JvmField
        val PAGE = SearchRegistry.Page(
            slug = "about",
            aliases = listOf("additional"),
            titleRes = R.string.XgAbout,
            iconRes = R.drawable.xgram_about,
            factory = ::AdditionalSettingsActivity,
            entries = listOf(
                SearchRegistry.Entry("copy-system-info", R.string.XgLogsCopySystemInfo, BUTTON_COPY_SYSINFO),
                SearchRegistry.Entry("send-feedback", R.string.XgFeedbackSend, BUTTON_SEND_FEEDBACK),
                SearchRegistry.Entry("send-full-diagnostics", R.string.XgFeedbackFullSend, BUTTON_SEND_FULL_DIAGNOSTICS),
                SearchRegistry.Entry("channel", R.string.XgAboutChannel, BUTTON_CHANNEL_LINK),
                SearchRegistry.Entry("github", R.string.XgAboutGitHub, BUTTON_GITHUB),
                SearchRegistry.Entry("logs-enabled", R.string.XgLogsEnabled, TOGGLE_LOGS_ENABLED),
                SearchRegistry.Entry("logs-redact", R.string.XgLogsRedact, TOGGLE_LOGS_REDACT),
                SearchRegistry.Entry("additional-donate", R.string.XgDonateRow, BUTTON_DONATE),
                SearchRegistry.Entry("hide-dev-badges", R.string.XgHideDevBadges, TOGGLE_HIDE_DEV_BADGES),
                SearchRegistry.Entry("auto-update-check", R.string.XgAutoUpdateCheck, TOGGLE_AUTO_UPDATE_CHECK),
                SearchRegistry.Entry("bot-autostart", R.string.XgBotAutostart, TOGGLE_BOT_AUTOSTART),
                SearchRegistry.Entry("updates-include-beta", R.string.XgUpdatesIncludeBeta, TOGGLE_UPDATES_INCLUDE_BETA),
                SearchRegistry.Entry("settings-web-links", R.string.XgSettingsWebLinks, TOGGLE_SETTINGS_WEB_LINKS),
            ),
        )
    }
}
