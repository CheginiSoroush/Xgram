package com.xgram.ui.settings

import android.text.InputType
import android.view.View
import android.widget.LinearLayout
import com.xgram.XgConfig
import com.xgram.helpers.proxy.ProxySubscriptionsHelper
import com.xgram.helpers.proxy.ProxySubscriptionsHelper.Entry
import com.xgram.helpers.proxy.v2ray.V2RayLinks
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.EditTextBoldCursor
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ProxySubscriptionsScreen : SettingsPageActivity() {

    private var shown: List<Entry> = emptyList()
    private val describeCache = HashMap<String, String>()

    override fun getTitle(): CharSequence = LocaleController.getString(R.string.XgProxySubscriptions)

    override fun onFragmentCreate(): Boolean {
        if (!super.onFragmentCreate()) return false
        ProxySubscriptionsHelper.updateListener = { refresh() }
        return true
    }

    override fun onFragmentDestroy() {
        ProxySubscriptionsHelper.updateListener = null
        super.onFragmentDestroy()
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        val entries = ProxySubscriptionsHelper.entries()
        shown = entries
        items.add(
            mkTwoLineCheckItem(
                BUTTON_AUTO,
                R.string.XgProxySubscriptions,
                R.string.XgProxySubscriptionsInfo,
                XgConfig.PROXY_SUBSCRIPTIONS.value,
            )
        )
        items.add(UItem.asButton(BUTTON_FEEDS, LocaleController.getString(R.string.XgProxySubFeeds)))
        val status = statusLine()
        if (status == null) {
            items.add(UItem.asButton(BUTTON_REFRESH, LocaleController.getString(R.string.XgProxySubRefresh)))
        } else {
            items.add(UItem.asButton(BUTTON_REFRESH, LocaleController.getString(R.string.XgProxySubRefresh), status))
        }
        items.add(UItem.asButton(BUTTON_BEST, LocaleController.getString(R.string.XgConnectBest)))
        if (entries.isEmpty()) {
            items.add(UItem.asShadow(LocaleController.getString(R.string.XgProxySubEmpty)))
            return
        }
        val mt = entries.filter { it.mt }
        val v2 = entries.filter { !it.mt }
        if (mt.isNotEmpty()) {
            items.add(UItem.asHeader(LocaleController.getString(R.string.XgProxySubMtSection)))
            mt.forEachIndexed { index, entry ->
                items.add(UItem.asButton(ROW_MT + index, entry.name, pingLine(entry)))
            }
        }
        if (v2.isNotEmpty()) {
            items.add(UItem.asHeader(LocaleController.getString(R.string.XgProxySubV2Section)))
            v2.forEachIndexed { index, entry ->
                items.add(UItem.asButton(ROW_V2 + index, entry.name, pingLine(entry)))
            }
        }
        items.add(UItem.asShadow(LocaleController.getString(R.string.XgProxySubTapInfo)))
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        when {
            item.id == BUTTON_AUTO -> {
                val on = !XgConfig.PROXY_SUBSCRIPTIONS.value
                XgConfig.PROXY_SUBSCRIPTIONS.value = on
                ProxySubscriptionsHelper.setEnabled(on)
            }

            item.id == BUTTON_REFRESH -> {
                if (ProxySubscriptionsHelper.isBusy()) return
                BulletinFactory.of(this)
                    .createSimpleBulletin(R.raw.contact_check, LocaleController.getString(R.string.XgProxySubUpdating))
                    .show()
                ProxySubscriptionsHelper.refreshNow()
            }

            item.id == BUTTON_FEEDS -> showFeedsDialog()

            item.id == BUTTON_BEST -> {
                val fastest = ProxySubscriptionsHelper.entries().minByOrNull { it.ms } ?: return
                if (fastest.mt) connect(fastest) { ProxySubscriptionsHelper.connectMt(it) }
                else connect(fastest) { ProxySubscriptionsHelper.connectV2(it) }
            }

            item.id >= ROW_MT && item.id < ROW_V2 -> connect(shown.filter { it.mt }.getOrNull(item.id - ROW_MT)) {
                ProxySubscriptionsHelper.connectMt(it)
            }

            item.id >= ROW_V2 -> connect(shown.filter { !it.mt }.getOrNull(item.id - ROW_V2)) {
                ProxySubscriptionsHelper.connectV2(it)
            }
        }
    }

    private fun connect(entry: Entry?, action: (Entry) -> Boolean) {
        if (entry == null) return
        if (action(entry)) {
            BulletinFactory.of(this)
                .createSimpleBulletin(R.raw.contact_check, LocaleController.getString(R.string.XgProxySubConnected))
                .show()
            return
        }
        BulletinFactory.of(this)
            .createSimpleBulletin(R.raw.error, LocaleController.getString(R.string.XgProxySubConnectFail))
            .show()
    }

    private fun describeOf(entry: Entry): String? = describeCache.getOrPut(entry.link) {
        // getOrPut needs non-null values, so an unparseable link is cached as "" and mapped back to null
        V2RayLinks.parse(entry.link)?.let(V2RayLinks::describe).orEmpty()
    }.takeIf { it.isNotEmpty() }

    private fun pingLine(entry: Entry): String {
        val ms = LocaleController.formatString(R.string.XgProxySubPingFmt, entry.ms)
        val quality = when {
            entry.ms < 300 -> LocaleController.getString(R.string.XgQualityGreat)
            entry.ms < 1000 -> LocaleController.getString(R.string.XgQualityGood)
            else -> LocaleController.getString(R.string.XgQualityPoor)
        }
        if (entry.mt) return "$quality · $ms"
        val described = describeOf(entry)
        return if (described == null) quality + " · " + ms else described + " · " + quality + " · " + ms
    }

    private fun statusLine(): String? {
        if (ProxySubscriptionsHelper.isBusy()) return LocaleController.getString(R.string.XgProxySubUpdating)
        if (ProxySubscriptionsHelper.lastFailed()) return LocaleController.getString(R.string.XgProxySubLastFail)
        val last = ProxySubscriptionsHelper.lastUpdate()
        if (last <= 0L) return null
        val time = SimpleDateFormat("d MMM, HH:mm", Locale.getDefault()).format(Date(last))
        return LocaleController.formatString(R.string.XgProxySubLastUpdate, time)
    }

    private fun showFeedsDialog() {
        val ctx = context ?: return
        val input = EditTextBoldCursor(ctx).apply {
            background = Theme.createEditTextDrawable(ctx, true)
            setTextColor(Theme.getColor(Theme.key_dialogTextBlack))
            setHintTextColor(Theme.getColor(Theme.key_dialogTextHint))
            setCursorColor(Theme.getColor(Theme.key_dialogTextBlack))
            hint = LocaleController.getString(R.string.XgProxySubFeedsHint)
            setText(XgConfig.PROXY_SUB_FEEDS.value)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            isSingleLine = false
            minLines = 3
            textSize = 15f
        }
        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(AndroidUtilities.dp(24f), AndroidUtilities.dp(8f), AndroidUtilities.dp(24f), 0)
            addView(input, LinearLayout.LayoutParams(-1, -2))
        }
        showDialog(
            AlertDialog.Builder(ctx, resourceProvider)
                .setTitle(LocaleController.getString(R.string.XgProxySubFeeds))
                .setView(container)
                .setPositiveButton(LocaleController.getString(R.string.Save)) { _, _ ->
                    XgConfig.PROXY_SUB_FEEDS.value = input.text.toString()
                        .lines()
                        .map { it.trim() }
                        .filter { it.startsWith("http://", true) || it.startsWith("https://", true) }
                        .joinToString("\n")
                    refresh()
                }
                .setNegativeButton(LocaleController.getString(R.string.Cancel)) { _, _ -> }
                .create()
        )
    }

    private fun refresh() {
        listView?.adapter?.update(true)
    }

    companion object {
        private const val BUTTON_AUTO = 1
        private const val BUTTON_REFRESH = 2
        private const val BUTTON_FEEDS = 3
        private const val BUTTON_BEST = 4
        private const val ROW_MT = 1000
        private const val ROW_V2 = 2000
    }
}
