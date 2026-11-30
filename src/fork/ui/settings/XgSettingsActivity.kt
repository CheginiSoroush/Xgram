package com.xgram.ui.settings

import android.content.Context
import android.view.View
import android.widget.EditText
import com.xgram.SearchRegistry
import com.xgram.helpers.XgUtils
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.ActionBarMenuItem
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import org.telegram.ui.ProfileActivity
import java.util.Locale

class XgSettingsActivity : SettingsPageActivity() {
    override fun getTitle(): CharSequence = LocaleController.getString(R.string.XgSettings)

    private var searchAdapter: ProfileActivity.SearchAdapter? = null
    private var isSearchOpen = false

    override fun createView(context: Context): View {
        return super.createView(context).also {
            listView.overScrollMode = View.OVER_SCROLL_NEVER
            listView.isVerticalScrollBarEnabled = false

            val sAdapter = object : ProfileActivity.SearchAdapter(this, context) {
                override fun notifyDataSetChanged() {
                    if (isSearchOpen) {
                        listView.adapter.update(true)
                    }
                }
            }
            searchAdapter = sAdapter
            val menu = simpleActionBar.createMenu()
            val searchItem = menu.addItem(0, R.drawable.outline_header_search)
                .setIsSearchField(true)
            searchItem.setSearchFieldHint(LocaleController.getString(R.string.Search))
            searchItem.setActionBarMenuItemSearchListener(object : ActionBarMenuItem.ActionBarMenuItemSearchListener() {
                override fun onSearchExpand() {
                    isSearchOpen = true
                    sAdapter.search("")
                    listView.adapter.update(false)
                }

                override fun onSearchCollapse() {
                    isSearchOpen = false
                    sAdapter.search(null)
                    listView.adapter.update(false)
                }

                override fun onTextChanged(searchField: EditText) {
                    // xgram: lowercase query to match SearchAdapter lowercased entry titles
                    sAdapter.search(searchField.text.toString().lowercase(Locale.getDefault()))
                }
            })
        }
    }

    private fun createHeaderView(): View {
        val context = context ?: return View(org.telegram.messenger.ApplicationLoader.applicationContext)
        return XgSettingsHeader(context)
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        if (isSearchOpen) {
            searchAdapter?.fillItems(items)
            return
        }

        items.add(UItem.asCustomShadow(createHeaderView()))
        items.add(UItem.asShadow(null))

        val whatsNewTitle = LocaleController.getString(R.string.XgWhatsNew)
        items.add(mkSubPageButton(BUTTON_WHATS_NEW, R.drawable.xgram_sparkles, SettingsBadge.title(whatsNewTitle, isNew = NewFeatureBadges.active)))
        items.add(UItem.asShadow(null))

        items.add(mkSubPageButton(CAT_APPEARANCE, R.drawable.xgram_appearance, LocaleController.getString(R.string.XgCategoryAppearance)))
        items.add(mkSubPageButton(CAT_HOME, R.drawable.xgram_home, LocaleController.getString(R.string.XgHomeAndChatList)))
        items.add(mkSubPageButton(CAT_CHATS, R.drawable.xgram_message_menu, LocaleController.getString(R.string.XgChatsAndMessages)))
        items.add(mkSubPageButton(CAT_MEDIA, R.drawable.xgram_phone, LocaleController.getString(R.string.XgMediaAndCalls)))
        items.add(mkSubPageButton(CAT_PROFILE_ACCOUNTS, R.drawable.xgram_profile_accounts, LocaleController.getString(R.string.XgProfileAndAccounts)))
        items.add(mkSubPageButton(CAT_PRIVACY, R.drawable.xgram_privacy, LocaleController.getString(R.string.XgPrivacyAndFreedom)))
        items.add(mkSubPageButton(CAT_RESTRICTED, R.drawable.xgram_ghost, LocaleController.getString(R.string.XgRestrictedFeatures)))
        items.add(mkSubPageButton(CAT_ANNOYANCES, R.drawable.xgram_hide_clutter, LocaleController.getString(R.string.XgAnnoyances)))
        items.add(mkSubPageButton(CAT_NETWORK, R.drawable.xgram_network_notifications, LocaleController.getString(R.string.XgNetworkAndNotifications)))
        items.add(mkSubPageButton(CAT_PROXY, R.drawable.xgram_proxy, SettingsBadge.title(LocaleController.getString(R.string.XgProxyPage), experimental = true)))
        items.add(mkSubPageButton(BUTTON_AI, R.drawable.xgram_ai_translation, LocaleController.getString(R.string.XgAiAndTranslator)))
        items.add(UItem.asShadow(null))

        items.add(mkSubPageButton(CAT_SYSTEM, R.drawable.xgram_app_controls, LocaleController.getString(R.string.XgRootSystem)))
        // #if PLUGINS
        items.add(mkSubPageButton(BUTTON_PLUGINS, R.drawable.xgram_plugins, SettingsBadge.title(LocaleController.getString(R.string.XgPlugins), experimental = true)))
        // #endif
        items.add(mkSubPageButton(CAT_ABOUT, R.drawable.xgram_about, LocaleController.getString(R.string.XgAbout)))
        items.add(UItem.asShadow(null))
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        if (item.instanceOf(org.telegram.ui.Cells.SettingsSearchCell.Factory::class.java)) {
            val result = item.`object` as? ProfileActivity.SearchAdapter.SearchResult
            if (result != null) {
                result.open(parentLayout)
                searchAdapter?.addRecent(result)
            }
            return
        }
        val ctx = context ?: return
        when (item.id) {
            CAT_APPEARANCE -> presentFragment(SchemaPageActivity(Schemas.APPEARANCE))
            CAT_HOME -> presentFragment(SchemaPageActivity(Schemas.HOME))
            CAT_CHATS -> presentFragment(SchemaPageActivity(Schemas.CHATS))
            CAT_MEDIA -> presentFragment(SchemaPageActivity(Schemas.MEDIA))
            BUTTON_AI -> presentFragment(AiSettingsActivity())
            CAT_PROFILE_ACCOUNTS -> presentFragment(SchemaPageActivity(Schemas.PROFILE))
            CAT_PRIVACY -> presentFragment(SchemaPageActivity(Schemas.PRIVACY))
            CAT_RESTRICTED -> presentFragment(SchemaPageActivity(Schemas.RESTRICTED))
            CAT_NETWORK -> presentFragment(SchemaPageActivity(Schemas.NETWORK))
            CAT_PROXY -> presentFragment(SchemaPageActivity(Schemas.PROXY))
            CAT_ANNOYANCES -> presentFragment(SchemaPageActivity(Schemas.ANNOYANCES))
            CAT_SYSTEM -> presentFragment(SchemaPageActivity(Schemas.SYSTEM))
            BUTTON_WHATS_NEW -> presentFragment(WhatsNewActivity())
            CAT_ABOUT -> presentFragment(AdditionalSettingsActivity())
            // #if PLUGINS
            BUTTON_PLUGINS -> presentFragment(PluginsActivity())
            // #endif
        }
    }

    companion object {
        private val CAT_APPEARANCE = XgUtils.generateId()
        private val CAT_CHATS = XgUtils.generateId()
        private val CAT_MEDIA = XgUtils.generateId()
        private val BUTTON_AI = XgUtils.generateId()
        private val CAT_PROFILE_ACCOUNTS = XgUtils.generateId()
        private val CAT_PRIVACY = XgUtils.generateId()
        private val CAT_ANNOYANCES = XgUtils.generateId()
        private val CAT_RESTRICTED = XgUtils.generateId()
        private val CAT_NETWORK = XgUtils.generateId()
        private val CAT_PROXY = XgUtils.generateId()
        private val CAT_HOME = XgUtils.generateId()
        private val CAT_SYSTEM = XgUtils.generateId()
        private val BUTTON_PLUGINS = XgUtils.generateId()
        private val CAT_ABOUT = XgUtils.generateId()
        private val BUTTON_WHATS_NEW = XgUtils.generateId()

        @JvmField
        val PAGE = SearchRegistry.Page(
            slug = "root",
            titleRes = R.string.XgSettings,
            iconRes = R.drawable.icon_settings_xg,
            factory = ::XgSettingsActivity,
            entries = listOf(
                SearchRegistry.Entry("ai-settings-open", R.string.XgAiAndTranslator, BUTTON_AI),
                SearchRegistry.Entry("plugins-open", R.string.XgPlugins, BUTTON_PLUGINS),
                SearchRegistry.Entry("whats-new", R.string.XgWhatsNew, BUTTON_WHATS_NEW),
            ),
        )
    }
}
