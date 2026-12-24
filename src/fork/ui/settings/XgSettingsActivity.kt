package com.xgram.ui.settings

import android.content.Context
import android.view.View
import android.widget.EditText
import com.xgram.SearchRegistry
import com.xgram.helpers.XgUtils
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.BuildConfig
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

        items.add(
            XgCategoryCell.Factory.of(
                BUTTON_WHATS_NEW, R.drawable.xgram_sparkles, PLATE_WHATS_NEW,
                SettingsBadge.title(LocaleController.getString(R.string.XgWhatsNew), isNew = NewFeatureBadges.active),
            )
        )
        items.add(UItem.asShadow(null))

        items.add(XgCategoryCell.Factory.of(CAT_APPEARANCE, R.drawable.xgram_appearance, PLATE_APPEARANCE, LocaleController.getString(R.string.XgCategoryAppearance)))
        items.add(XgCategoryCell.Factory.of(CAT_HOME, R.drawable.xgram_home, PLATE_HOME, LocaleController.getString(R.string.XgHomeAndChatList)))
        items.add(XgCategoryCell.Factory.of(CAT_CHATS, R.drawable.xgram_message_menu, PLATE_CHATS, LocaleController.getString(R.string.XgChatsAndMessages)))
        items.add(XgCategoryCell.Factory.of(CAT_MEDIA, R.drawable.xgram_phone, PLATE_MEDIA, LocaleController.getString(R.string.XgMediaAndCalls)))
        items.add(XgCategoryCell.Factory.of(CAT_PROFILE_ACCOUNTS, R.drawable.xgram_profile_accounts, PLATE_PROFILE, LocaleController.getString(R.string.XgProfileAndAccounts)))
        items.add(XgCategoryCell.Factory.of(CAT_PRIVACY, R.drawable.xgram_privacy, PLATE_PRIVACY, LocaleController.getString(R.string.XgPrivacyAndFreedom)))
        items.add(XgCategoryCell.Factory.of(CAT_RESTRICTED, R.drawable.xgram_ghost, PLATE_RESTRICTED, LocaleController.getString(R.string.XgRestrictedFeatures)))
        items.add(XgCategoryCell.Factory.of(CAT_ANNOYANCES, R.drawable.xgram_hide_clutter, PLATE_ANNOYANCES, LocaleController.getString(R.string.XgAnnoyances)))
        items.add(XgCategoryCell.Factory.of(CAT_NETWORK, R.drawable.xgram_network_notifications, PLATE_NETWORK, LocaleController.getString(R.string.XgNetworkAndNotifications)))
        items.add(
            XgCategoryCell.Factory.of(
                CAT_PROXY, R.drawable.xgram_proxy, PLATE_PROXY,
                SettingsBadge.title(LocaleController.getString(R.string.XgProxyPage), experimental = true),
            )
        )
        items.add(XgCategoryCell.Factory.of(BUTTON_AI, R.drawable.xgram_ai_translation, PLATE_AI, LocaleController.getString(R.string.XgAiAndTranslator)))
        items.add(UItem.asShadow(null))

        items.add(XgCategoryCell.Factory.of(CAT_SYSTEM, R.drawable.xgram_app_controls, PLATE_SYSTEM, LocaleController.getString(R.string.XgRootSystem)))
        // #if PLUGINS
        items.add(
            XgCategoryCell.Factory.of(
                BUTTON_PLUGINS, R.drawable.xgram_plugins, PLATE_PLUGINS,
                SettingsBadge.title(LocaleController.getString(R.string.XgPlugins), experimental = true),
            )
        )
        // #endif
        items.add(XgCategoryCell.Factory.of(CAT_ABOUT, R.drawable.xgram_about, PLATE_ABOUT, LocaleController.getString(R.string.XgAbout)))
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

        // xgram: ios settings palette, one plate hue per category
        private val PLATE_WHATS_NEW = 0xFFFFCC00.toInt()
        private val PLATE_APPEARANCE = 0xFF007AFF.toInt()
        private val PLATE_HOME = 0xFF34C759.toInt()
        private val PLATE_CHATS = 0xFF30B0C7.toInt()
        private val PLATE_MEDIA = 0xFFAF52DE.toInt()
        private val PLATE_PROFILE = 0xFF5856D6.toInt()
        private val PLATE_PRIVACY = 0xFF00C7BE.toInt()
        private val PLATE_RESTRICTED = 0xFF8E8E93.toInt()
        private val PLATE_ANNOYANCES = 0xFFFF9500.toInt()
        private val PLATE_NETWORK = 0xFFFF3B30.toInt()
        private val PLATE_PROXY = 0xFFFF2D55.toInt()
        private val PLATE_AI = 0xFF32ADE6.toInt()
        private val PLATE_SYSTEM = 0xFFA2845E.toInt()
        private val PLATE_PLUGINS = 0xFFBF5AF2.toInt()
        private val PLATE_ABOUT = 0xFF636366.toInt()

        @JvmField
        val PAGE = SearchRegistry.Page(
            slug = "root",
            titleRes = R.string.XgSettings,
            iconRes = R.drawable.icon_settings_xg,
            factory = ::XgSettingsActivity,
            entries = listOf(
                SearchRegistry.Entry("ai-settings-open", R.string.XgAiAndTranslator, BUTTON_AI),
                // xgram: the row itself is `#if PLUGINS`-stripped in the pluginless tree — the search
                // entry must hide there too, or settings search offers a dead “Plugins” item
                SearchRegistry.Entry("plugins-open", R.string.XgPlugins, BUTTON_PLUGINS, visible = { !BuildConfig.XG_PLUGINLESS }),
                SearchRegistry.Entry("whats-new", R.string.XgWhatsNew, BUTTON_WHATS_NEW),
            ),
        )
    }
}
