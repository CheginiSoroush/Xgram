package com.xgram.ui.settings


import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.xgram.XgConfig
import com.xgram.SearchRegistry
import com.xgram.helpers.cloud.CloudSettingsHelper
import com.xgram.helpers.cloud.EncryptedBackupHelper
import com.xgram.helpers.XgUtils
import com.xgram.helpers.SharePicker
import com.xgram.helpers.cloud.SettingsBackupHelper
import com.xgram.ui.showInputDialog
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.Emoji
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.messenger.UserConfig
import org.telegram.messenger.UserObject
import org.telegram.messenger.Utilities
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.AvatarDrawable
import org.telegram.ui.Components.BackupImageView
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.ItemOptions
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class BackupSettingsActivity : SettingsPageActivity() {
    private var syncAccount: Int = -1
    private var cloudTs: Long = 0L
    private var loading: Boolean = false
    private var hasBackup: Boolean = false

    private var cloudCard: CloudSyncCell? = null

    override fun getTitle(): CharSequence = LocaleController.getString(R.string.XgBackupSettings)

    override fun createView(context: Context): View {
        var stored = XgConfig.CLOUD_SYNC_ACCOUNT_ID.value
        if (stored == 0L) {
            stored = UserConfig.getInstance(UserConfig.selectedAccount).clientUserId
            XgConfig.CLOUD_SYNC_ACCOUNT_ID.value = stored
        }
        syncAccount = resolveAccount(stored)
        val view = super.createView(context)
        reloadFromCloud()
        return view
    }

    private fun resolveAccount(userId: Long): Int {
        if (userId == 0L) return -1
        return activeAccountIndices().firstOrNull {
            UserConfig.getInstance(it).clientUserId == userId
        } ?: -1
    }

    private fun activeAccountIndices(): List<Int> =
        (0 until UserConfig.MAX_ACCOUNT_COUNT).filter { UserConfig.getInstance(it).isClientActivated }

    private fun accountLabel(account: Int): String {
        val user = UserConfig.getInstance(account).currentUser ?: return ""
        return UserObject.getUserName(user)
    }

    private fun formatDate(ts: Long): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(ts))

    private fun accountAvatarRow(account: Int, selected: Boolean): View {
        val ctx = context
        val rp = resourceProvider
        val user = UserConfig.getInstance(account).currentUser
        val avatarDrawable = AvatarDrawable().apply { setInfo(user) }

        val avatarContainer = object : FrameLayout(ctx) {
            private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            override fun dispatchDraw(canvas: Canvas) {
                if (selected) {
                    ringPaint.style = Paint.Style.STROKE
                    ringPaint.strokeWidth = AndroidUtilities.dp(1.33f).toFloat()
                    ringPaint.color = Theme.getColor(Theme.key_featuredStickers_addButton, rp)
                    canvas.drawCircle(width / 2f, height / 2f, AndroidUtilities.dp(16f).toFloat(), ringPaint)
                }
                super.dispatchDraw(canvas)
            }
        }
        val avatarView = BackupImageView(ctx).apply {
            setRoundRadius(AndroidUtilities.dp(16f))
            imageReceiver.currentAccount = account
            setForUserOrChat(user, avatarDrawable)
            if (selected) {
                scaleX = 0.833f
                scaleY = 0.833f
            }
        }
        avatarContainer.addView(avatarView, LayoutHelper.createFrame(32, 32f, Gravity.CENTER, 1f, 1f, 1f, 1f))

        val nameView = TextView(ctx).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16f)
            setTextColor(Theme.getColor(Theme.key_dialogTextBlack, rp))
            text = Emoji.replaceEmoji(UserObject.getUserName(user), paint.fontMetricsInt, false)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }

        return LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            background = Theme.createRadSelectorDrawable(Theme.getColor(Theme.key_listSelector, rp), 0, 0)
            addView(avatarContainer, LayoutHelper.createLinear(34, 34, Gravity.CENTER_VERTICAL, 12, 0, 0, 0))
            addView(
                nameView,
                LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, Gravity.CENTER_VERTICAL, 13, 0, 14, 0)
            )
        }
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        getOrCreateCloudCard()?.let { items.add(UItem.asCustom(CARD_CLOUD, it)) }

        val opsEnabled = syncAccount >= 0 && hasBackup && !loading
        items.add(
            UItem.asButton(
                BUTTON_SYNC_NOW,
                R.drawable.msg_retry,
                LocaleController.getString(R.string.XgCloudSyncNow),
            ).setEnabled(syncAccount >= 0 && !loading)
        )
        items.add(
            UItem.asButton(
                BUTTON_RESTORE,
                R.drawable.xgram_backup_restore,
                LocaleController.getString(R.string.XgCloudRestore),
            ).setEnabled(opsEnabled)
        )
        items.add(
            UItem.asButton(
                BUTTON_DELETE,
                R.drawable.xgram_cloud_off,
                LocaleController.getString(R.string.XgCloudDelete),
            ).red().setEnabled(opsEnabled)
        )
        items.add(
            UItem.asShadow(
                AndroidUtilities.replaceLinks(
                    LocaleController.getString(R.string.XgCloudSyncDesc), resourceProvider
                )
            )
        )

        items.add(
            UItem.asButton(
                BUTTON_EXPORT,
                R.drawable.msg_shareout,
                LocaleController.getString(R.string.XgBackupExport)
            )
        )
        items.add(
            UItem.asButton(
                BUTTON_EXPORT_ENCRYPTED,
                R.drawable.msg_secret,
                LocaleController.getString(R.string.XgBackupEncryptedExport)
            )
        )
        items.add(
            UItem.asButton(
                BUTTON_IMPORT,
                R.drawable.msg_download,
                LocaleController.getString(R.string.XgBackupImport)
            )
        )
        items.add(
            UItem.asButton(
                BUTTON_RESET,
                R.drawable.msg_reset_solar,
                LocaleController.getString(R.string.XgBackupReset)
            ).red()
        )
        items.add(UItem.asShadow(null))
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        when (item.id) {
            BUTTON_EXPORT -> launchExport()
            BUTTON_EXPORT_ENCRYPTED -> launchEncryptedExport()
            BUTTON_IMPORT -> launchImport()
            BUTTON_RESET -> confirmReset()
            BUTTON_SYNC_NOW -> onSyncClick()
            BUTTON_RESTORE -> if (syncAccount >= 0 && !loading) onRestoreClick()
            BUTTON_DELETE -> if (syncAccount >= 0 && !loading) onDeleteClick()
        }
    }

    private fun toggleAutoSync() {
        XgConfig.CLOUD_SYNC_AUTO_USER_SET.value = true
        XgConfig.CLOUD_SYNC_AUTO.toggle()
        updateCloudCard(animated = true)
    }

    private fun refreshList() {
        updateCloudCard(animated = false)
        listView?.adapter?.update(true)
        listView?.post { updateOpsAlpha() }
    }

    private fun updateOpsAlpha() {
        val lv = listView ?: return
        val adapter = lv.adapter ?: return
        for (i in 0 until lv.childCount) {
            val child = lv.getChildAt(i)
            val pos = lv.getChildAdapterPosition(child)
            val item = adapter.getItem(pos) ?: continue
            if (item.id == BUTTON_SYNC_NOW || item.id == BUTTON_RESTORE || item.id == BUTTON_DELETE) {
                child.alpha = if (item.enabled) 1f else 0.5f
            }
        }
    }

    private fun getCloudStatus(): CharSequence = when {
        syncAccount < 0 -> LocaleController.getString(R.string.XgCloudSyncAccountInactive)
        loading -> LocaleController.getString(R.string.XgCloudSyncing)
        cloudTs <= 0L -> "${accountLabel(syncAccount)} · ${LocaleController.getString(R.string.XgCloudSyncNever)}"
        else -> "${accountLabel(syncAccount)} · ${
            LocaleController.formatString(R.string.XgCloudSyncedAt, formatDate(cloudTs))
        }"
    }

    private fun getOrCreateCloudCard(): CloudSyncCell? {
        // search auto-collection builds this page detached (null context): returning null keeps
        // SearchRegistry from swallowing a constructor NPE and dropping all collected entries
        val ctx = context ?: return null
        cloudCard?.let { return it }
        val card = CloudSyncCell(
            ctx,
            resourceProvider,
            onPickAccount = { anchor -> showAccountPicker(anchor) },
            onToggleAuto = { toggleAutoSync() },
        )
        cloudCard = card
        updateCloudCard(animated = false)
        return card
    }

    private fun updateCloudCard(animated: Boolean) {
        cloudCard?.setState(syncAccount, getCloudStatus(), XgConfig.CLOUD_SYNC_AUTO.value, animated)
    }

    private fun showAccountPicker(anchor: View) {
        val accounts = activeAccountIndices()
        if (accounts.isEmpty()) return
        val o = ItemOptions.makeOptions(this, anchor).setLongPressSelectionEnabled(false)
        o.setDimAlpha(0)
        for (acc in accounts) {
            val view = accountAvatarRow(acc, syncAccount == acc)
            view.setOnClickListener {
                o.dismiss()
                if (syncAccount == acc) return@setOnClickListener
                syncAccount = acc
                XgConfig.CLOUD_SYNC_ACCOUNT_ID.value = UserConfig.getInstance(acc).clientUserId
                reloadFromCloud()
            }
            o.addView(view, LayoutHelper.createLinear(230, 48))
        }
        o.show()
    }

    private fun reloadFromCloud() {
        cloudTs = 0L
        hasBackup = false
        loading = false
        refreshList()
        if (syncAccount < 0) return
        val acc = syncAccount
        CloudSettingsHelper.fetchCloudTimestamp(acc) { ts ->
            if (acc != syncAccount) return@fetchCloudTimestamp
            cloudTs = ts
            hasBackup = ts > 0
            refreshList()
        }
    }

    private fun onSyncClick() {
        if (syncAccount < 0 || loading) return
        loading = true
        refreshList()
        val acc = syncAccount
        CloudSettingsHelper.syncToCloud(acc) { ok, error ->
            if (acc != syncAccount) return@syncToCloud
            loading = false
            if (ok) {
                cloudTs = System.currentTimeMillis()
                hasBackup = true
                if (!XgConfig.CLOUD_SYNC_AUTO_USER_SET.value && !XgConfig.CLOUD_SYNC_AUTO.value) {
                    XgConfig.CLOUD_SYNC_AUTO.value = true
                }
            }
            refreshList()
            if (!ok) showError(R.string.XgCloudSyncFailed, error)
        }
    }

    private fun onRestoreClick() {
        loading = true
        refreshList()
        val acc = syncAccount
        CloudSettingsHelper.restoreFromCloud(acc) { parsed, error ->
            if (acc != syncAccount) return@restoreFromCloud
            loading = false
            refreshList()
            if (parsed == null) {
                showError(R.string.XgCloudRestoreFailed, error)
                return@restoreFromCloud
            }
            if (parsed.changed == 0) {
                bulletin().createSimpleBulletin(
                    R.raw.chats_infotip,
                    LocaleController.getString(R.string.XgBackupImportNoChanges),
                ).show()
                return@restoreFromCloud
            }
            SettingsBackupHelper.applyAndPromptRestart(this, parsed)
        }
    }

    private fun onDeleteClick() {
        loading = true
        refreshList()
        val acc = syncAccount
        CloudSettingsHelper.deleteCloudBackup(acc) { ok, error ->
            if (acc != syncAccount) return@deleteCloudBackup
            loading = false
            if (ok) {
                cloudTs = 0L
                hasBackup = false
            }
            refreshList()
            when {
                ok -> bulletin().createSimpleBulletin(
                    R.raw.done,
                    LocaleController.getString(R.string.XgCloudDeleteSuccess),
                ).show()

                error == null -> bulletin().createSimpleBulletin(
                    R.raw.chats_infotip,
                    LocaleController.getString(R.string.XgCloudNoBackup),
                ).show()

                else -> showError(R.string.XgCloudDeleteFailed, error)
            }
        }
    }

    private fun bulletin() = BulletinFactory.of(this)

    private fun showError(titleRes: Int, error: String?) {
        val title = LocaleController.getString(titleRes)
        val b = if (error.isNullOrEmpty()) bulletin().createSimpleBulletin(R.raw.error, title)
        else bulletin().createSimpleBulletin(R.raw.error, title, error)
        b.show()
    }

    private fun launchExport() {
        Utilities.globalQueue.postRunnable {
            val date = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
            val file = File(AndroidUtilities.getCacheDir(), "$date${SettingsBackupHelper.FILENAME_SUFFIX}")
            val err: String? = try {
                file.parentFile?.mkdirs()
                file.writeText(SettingsBackupHelper.export(), Charsets.UTF_8)
                null
            } catch (e: Exception) {
                e.message ?: e.javaClass.simpleName
            }
            AndroidUtilities.runOnUIThread {
                if (err != null) {
                    bulletin().createErrorBulletin(
                        LocaleController.formatString(R.string.XgBackupExportError, err)
                    ).show()
                    return@runOnUIThread
                }
                openSharePicker(file)
            }
        }
    }

    private fun openSharePicker(file: File) {
        SharePicker.showShareSheet(this, file, "application/json")
    }

    // xgram: password-encrypted export — same settings json, sealed with AES-GCM
    private fun launchEncryptedExport() {
        showInputDialog(
            fragment = this,
            title = LocaleController.getString(R.string.XgBackupEncryptedExport),
            hint = LocaleController.getString(R.string.XgBackupEncryptedPassword),
        ) { password ->
            if (password.isEmpty()) return@showInputDialog false
            Utilities.globalQueue.postRunnable {
                val date = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
                val file = File(AndroidUtilities.getCacheDir(), "$date$EncryptedBackupHelper.FILENAME_SUFFIX")
                val err: String? = try {
                    file.parentFile?.mkdirs()
                    file.writeBytes(EncryptedBackupHelper.encrypt(SettingsBackupHelper.export(), password))
                    null
                } catch (e: Exception) {
                    e.message ?: e.javaClass.simpleName
                }
                AndroidUtilities.runOnUIThread {
                    if (err != null) {
                        bulletin().createErrorBulletin(
                            LocaleController.formatString(R.string.XgBackupExportError, err)
                        ).show()
                        return@runOnUIThread
                    }
                    bulletin().createSimpleBulletin(
                        R.raw.done,
                        LocaleController.getString(R.string.XgBackupEncryptedDone),
                    ).show()
                    openSharePickerEncrypted(file)
                }
            }
            true
        }
    }

    private fun openSharePickerEncrypted(file: File) {
        SharePicker.showShareSheet(this, file, EncryptedBackupHelper.MIME)
    }

    private fun launchImport() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/json", "text/plain", "*/*"))
        }
        try {
            startActivityForResult(intent, REQ_IMPORT)
        } catch (e: Exception) {
            bulletin().createErrorBulletin(e.message ?: "").show()
        }
    }

    override fun onActivityResultFragment(requestCode: Int, resultCode: Int, data: Intent?) {
        if (resultCode != Activity.RESULT_OK) return
        val uri = data?.data ?: return
        val ctx = context ?: parentActivity ?: return
        if (requestCode == REQ_IMPORT) {
            Utilities.globalQueue.postRunnable {
                val bytes = try {
                    ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                } catch (_: Exception) {
                    null
                }
                if (bytes != null && EncryptedBackupHelper.isEncrypted(bytes)) {
                    AndroidUtilities.runOnUIThread {
                        promptEncryptedImport(bytes)
                    }
                    return@postRunnable
                }
                val text = bytes?.toString(Charsets.UTF_8)
                AndroidUtilities.runOnUIThread {
                    if (text == null) {
                        bulletin().createErrorBulletin(
                            LocaleController.getString(R.string.XgBackupImportBadFormat)
                        ).show()
                        return@runOnUIThread
                    }
                    SettingsBackupHelper.showImportConfirm(this, text)
                }
            }
        }
    }

    private fun promptEncryptedImport(bytes: ByteArray) {
        showInputDialog(
            fragment = this,
            title = LocaleController.getString(R.string.XgBackupEncryptedImport),
            hint = LocaleController.getString(R.string.XgBackupEncryptedPassword),
        ) { password ->
            if (password.isEmpty()) return@showInputDialog false
            Utilities.globalQueue.postRunnable {
                val json = EncryptedBackupHelper.decrypt(bytes, password)
                AndroidUtilities.runOnUIThread {
                    if (json == null) {
                        bulletin().createErrorBulletin(
                            LocaleController.getString(R.string.XgBackupEncryptedWrongPassword)
                        ).show()
                        return@runOnUIThread
                    }
                    SettingsBackupHelper.showImportConfirm(this, json)
                }
            }
            true
        }
    }

    private fun confirmReset() {
        val ctx = parentActivity ?: return
        val dialog = AlertDialog.Builder(ctx, resourceProvider)
            .setTitle(LocaleController.getString(R.string.XgBackupReset))
            .setMessage(LocaleController.getString(R.string.XgBackupResetConfirm))
            .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
            .setPositiveButton(LocaleController.getString(R.string.XgBackupReset)) { _, _ ->
                SettingsBackupHelper.resetAndPromptRestart(this)
            }
            .create()
        showDialog(dialog)
        (dialog.getButton(Dialog.BUTTON_POSITIVE) as? TextView)
            ?.setTextColor(getThemedColor(Theme.key_text_RedBold))
    }

    companion object {
        private val CARD_CLOUD = XgUtils.generateId()
        private val BUTTON_SYNC_NOW = XgUtils.generateId()
        private val BUTTON_RESTORE = XgUtils.generateId()
        private val BUTTON_DELETE = XgUtils.generateId()
        private val BUTTON_EXPORT = XgUtils.generateId()
        private val BUTTON_EXPORT_ENCRYPTED = XgUtils.generateId()
        private val BUTTON_IMPORT = XgUtils.generateId()
        private val BUTTON_RESET = XgUtils.generateId()

        private const val REQ_IMPORT = 31002

        @JvmField
        val PAGE = SearchRegistry.Page(
            slug = "backup",
            titleRes = R.string.XgBackupSettings,
            iconRes = R.drawable.xgram_cloud,
            factory = ::BackupSettingsActivity,
            entries = listOf(
                SearchRegistry.Entry("cloud-sync-now", R.string.XgCloudSyncNow, BUTTON_SYNC_NOW),
                SearchRegistry.Entry("cloud-restore", R.string.XgCloudRestore, BUTTON_RESTORE),
                SearchRegistry.Entry("cloud-delete", R.string.XgCloudDelete, BUTTON_DELETE),
                SearchRegistry.Entry("backup-export", R.string.XgBackupExport, BUTTON_EXPORT),
                SearchRegistry.Entry("backup-import", R.string.XgBackupImport, BUTTON_IMPORT),
                SearchRegistry.Entry("backup-reset", R.string.XgBackupReset, BUTTON_RESET),
                SearchRegistry.Entry("cloud-sync", R.string.XgCloudSync, CARD_CLOUD),
            ),
        )
    }
}
