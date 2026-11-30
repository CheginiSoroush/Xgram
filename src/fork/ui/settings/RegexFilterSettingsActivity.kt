package com.xgram.ui.settings

import android.view.View
import com.xgram.XgConfig
import com.xgram.SearchRegistry
import com.xgram.helpers.XgUtils
import com.xgram.helpers.chat.RegexFilterHelper
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import org.telegram.ui.Cells.NotificationsCheckCell
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import org.telegram.messenger.Utilities

class RegexFilterSettingsActivity : SettingsPageActivity(), NotificationCenter.NotificationCenterDelegate {

    override fun getTitle(): CharSequence = LocaleController.getString(R.string.XgRegexFilter)

    override fun onFragmentCreate(): Boolean {
        NotificationCenter.getInstance(currentAccount).addObserver(this, NotificationCenter.updateInterfaces)
        return super.onFragmentCreate()
    }

    override fun onFragmentDestroy() {
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.updateInterfaces)
        super.onFragmentDestroy()
    }

    override fun didReceivedNotification(id: Int, account: Int, vararg args: Any?) {
        if (id == NotificationCenter.updateInterfaces) listView?.adapter?.update(true)
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        items.add(
            mkTwoLineCheckItem(
                TOGGLE_REGEX_FILTER_ENABLED,
                R.string.XgRegexFilterEnabled,
                R.string.XgRegexFilterEnabledInfo,
                XgConfig.REGEX_FILTER_ENABLED.value,
            )
        )
        items.add(UItem.asShadow(null))

        val filters = RegexFilterHelper.getGlobalFilters()
        val indexed = filters.withIndex().toList()
        val blocking = indexed.filter { it.value.action != RegexFilterHelper.ACTION_CLEAN }
        val cleaning = indexed.filter { it.value.action == RegexFilterHelper.ACTION_CLEAN }

        if (blocking.isNotEmpty()) {
            items.add(UItem.asHeader(LocaleController.getString(R.string.XgRegexGroupBlockOptions)))
            items.add(
                UItem.asButton(
                    BUTTON_REGEX_FILTER_MODE,
                    LocaleController.getString(R.string.XgRegexFilterMode),
                    modeLabel(XgConfig.REGEX_FILTER_MODE.value)
                )
            )
            items.add(
                mkTwoLineCheckItem(
                    TOGGLE_REGEX_FILTER_HIDE_REPLIES,
                    R.string.XgRegexFilterHideReplies,
                    R.string.XgRegexFilterHideRepliesInfo,
                    XgConfig.REGEX_FILTER_HIDE_REPLIES.value,
                )
            )
            items.add(
                mkTwoLineCheckItem(
                    TOGGLE_REGEX_FILTER_BUTTONS,
                    R.string.XgRegexFilterButtons,
                    R.string.XgRegexFilterButtonsInfo,
                    XgConfig.REGEX_FILTER_BUTTONS.value,
                )
            )
            items.add(UItem.asShadow(null))
            items.add(UItem.asHeader(LocaleController.getString(R.string.XgRegexGroupBlock)))
            blocking.forEach { items.add(filterRow(it.index, it.value)) }
            items.add(UItem.asShadow(null))
        }
        if (cleaning.isNotEmpty()) {
            items.add(UItem.asHeader(LocaleController.getString(R.string.XgRegexGroupClean)))
            cleaning.forEach { items.add(filterRow(it.index, it.value)) }
            items.add(UItem.asShadow(null))
        }

        if (filters.isEmpty()) items.add(UItem.asHeader(LocaleController.getString(R.string.XgRegexFiltersList)))
        items.add(
            UItem.asButton(
                BUTTON_ADD_FILTER,
                R.drawable.xgram_add_filter,
                LocaleController.getString(R.string.XgRegexFilterAdd),
            )
        )
        items.add(UItem.asShadow(null))

        items.add(UItem.asButton(BUTTON_EXPORT_FILTERS, R.drawable.xgram_export_filters, LocaleController.getString(R.string.XgRegexFilterExport)))
        items.add(UItem.asButton(BUTTON_IMPORT_FILTERS, R.drawable.xgram_import_filters, LocaleController.getString(R.string.XgRegexFilterImport)))
        items.add(UItem.asShadow(LocaleController.getString(R.string.XgRegexFilterHint)))
    }

    private fun filterRow(index: Int, filter: RegexFilterHelper.FilterEntry): UItem {
        val pattern = filter.pattern.lineSequence().firstOrNull().orEmpty().ifBlank { LocaleController.getString(R.string.XgRegexPatternEmpty) }
        val title = filter.name.ifBlank { pattern }
        val subtitle = ArrayList<String>()
        if (filter.name.isNotBlank()) subtitle.add(pattern)
        if (filter.reversed) subtitle.add(LocaleController.getString(R.string.XgRegexReversed))
        val text: CharSequence = title
        val sub = subtitle.joinToString(" • ").ifEmpty { null }
        return UItem.asButtonCheck(FILTER_BASE + index, text, sub).also {
            it.checked = filter.enabled
            it.bind = Utilities.Callback { view ->
                if (view !is NotificationsCheckCell) return@Callback
                view.setTextAndValueAndCheck(text, sub, it.checked, 0, sub != null, view.needDivider)
                view.setDrawLine(true)
            }
        }
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        when {
            item.id == TOGGLE_REGEX_FILTER_ENABLED -> {
                val new = XgConfig.REGEX_FILTER_ENABLED.toggle()
                (view as? NotificationsCheckCell)?.isChecked = new
                refreshDialogs()
            }

            item.id == TOGGLE_REGEX_FILTER_HIDE_REPLIES -> {
                val new = XgConfig.REGEX_FILTER_HIDE_REPLIES.toggle()
                (view as? NotificationsCheckCell)?.isChecked = new
                refreshDialogs()
            }

            item.id == TOGGLE_REGEX_FILTER_BUTTONS -> {
                val new = XgConfig.REGEX_FILTER_BUTTONS.toggle()
                (view as? NotificationsCheckCell)?.isChecked = new
                refreshDialogs()
            }

            item.id == BUTTON_REGEX_FILTER_MODE -> RadioItemOptions.show(
                this, view,
                listOf(
                    LocaleController.getString(R.string.XgRegexFilterModeHide),
                    LocaleController.getString(R.string.XgRegexFilterModeSpoiler),
                ),
                XgConfig.REGEX_FILTER_MODE.value,
            ) { which ->
                XgConfig.REGEX_FILTER_MODE.value = which
                softRebuild()
                refreshDialogs()
            }

            item.id == BUTTON_ADD_FILTER -> presentFragment(RegexFilterEditActivity(null, null))

            item.id == BUTTON_EXPORT_FILTERS -> exportFilters()

            item.id == BUTTON_IMPORT_FILTERS -> importFilters()

            item.id in FILTER_BASE until FILTER_BASE + RegexFilterHelper.getGlobalFilters().size -> {
                val filters = RegexFilterHelper.getGlobalFilters()
                val filter = filters.getOrNull(item.id - FILTER_BASE)
                if (filter != null) {
                    val onSwitch = if (LocaleController.isRTL) x < AndroidUtilities.dp(76f) else x > view.measuredWidth - AndroidUtilities.dp(76f)
                    if (onSwitch) {
                        RegexFilterHelper.setEnabled(filter.id, !filter.enabled)
                        (view as? NotificationsCheckCell)?.isChecked = !filter.enabled
                    } else {
                        presentFragment(RegexFilterEditActivity(filter.id, null))
                    }
                }
            }
        }
    }

    private fun modeLabel(mode: Int): String = when (mode) {
        XgConfig.RegexFilterModeItem.SPOILER -> LocaleController.getString(R.string.XgRegexFilterModeSpoiler)
        else -> LocaleController.getString(R.string.XgRegexFilterModeHide)
    }

    private fun exportFilters() {
        val json = RegexFilterHelper.exportJson()
        val cm = org.telegram.messenger.ApplicationLoader.applicationContext
            .getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        cm.setPrimaryClip(android.content.ClipData.newPlainText("regex-filters", json))
        org.telegram.ui.Components.BulletinFactory.of(this)
            .createSimpleBulletin(R.raw.info, LocaleController.getString(R.string.XgRegexFilterExportDone))
            .show()
    }

    private fun importFilters() {
        com.xgram.ui.showInputDialog(
            this,
            LocaleController.getString(R.string.XgRegexFilterImport),
            hint = LocaleController.getString(R.string.XgRegexFilterImportHint),
        ) { text ->
            val count = RegexFilterHelper.importJson(text)
            if (count > 0) {
                listView?.adapter?.update(true)
                org.telegram.ui.Components.BulletinFactory.of(this)
                    .createSimpleBulletin(R.raw.info, LocaleController.formatString(R.string.XgRegexFilterImportDone, count))
                    .show()
                true
            } else {
                false
            }
        }
    }

    private fun refreshDialogs() {
        RegexFilterHelper.notifyChanged()
    }

    companion object {
        private val TOGGLE_REGEX_FILTER_ENABLED = XgUtils.generateId()
        private val BUTTON_REGEX_FILTER_MODE = XgUtils.generateId()
        private val TOGGLE_REGEX_FILTER_HIDE_REPLIES = XgUtils.generateId()
        private val TOGGLE_REGEX_FILTER_BUTTONS = XgUtils.generateId()
        private val BUTTON_ADD_FILTER = XgUtils.generateId()
        private val BUTTON_EXPORT_FILTERS = XgUtils.generateId()
        private val BUTTON_IMPORT_FILTERS = XgUtils.generateId()
        private const val FILTER_BASE = 22000

        @JvmField
        val PAGE = SearchRegistry.Page(
            slug = "regex-filter",
            titleRes = R.string.XgRegexFilter,
            iconRes = R.drawable.xgram_regex_filter,
            factory = ::RegexFilterSettingsActivity,
            entries = listOf(
                SearchRegistry.Entry("regex-filter-enabled", R.string.XgRegexFilterEnabled, TOGGLE_REGEX_FILTER_ENABLED),
                SearchRegistry.Entry("regex-filter-mode", R.string.XgRegexFilterMode, BUTTON_REGEX_FILTER_MODE),
                SearchRegistry.Entry("regex-filter-hide-replies", R.string.XgRegexFilterHideReplies, TOGGLE_REGEX_FILTER_HIDE_REPLIES),
                SearchRegistry.Entry("regex-filter-buttons", R.string.XgRegexFilterButtons, TOGGLE_REGEX_FILTER_BUTTONS),
                SearchRegistry.Entry("regex-filter-add", R.string.XgRegexFilterAdd, BUTTON_ADD_FILTER),
                SearchRegistry.Entry("regex-filter-export", R.string.XgRegexFilterExport, BUTTON_EXPORT_FILTERS),
                SearchRegistry.Entry("regex-filter-import", R.string.XgRegexFilterImport, BUTTON_IMPORT_FILTERS),
            ),
        )
    }
}
