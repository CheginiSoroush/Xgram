// #if PLUGINS
package com.xgram.ui.settings

import android.content.Context
import android.view.View
import android.widget.EditText
import com.xgram.XgConfig
import com.xgram.helpers.XgUtils
import com.xgram.helpers.plugins.PluginManager
import com.xgram.helpers.plugins.market.MarketEntry
import com.xgram.helpers.plugins.market.installMarketEntry
import com.xgram.helpers.plugins.market.MarketSource
import com.xgram.helpers.plugins.market.MarketStore
import com.xgram.helpers.plugins.market.MarketTags
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.ActionBar
import org.telegram.ui.ActionBar.ActionBarMenuItem
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import java.util.Locale

class MarketActivity(private val openSlug: String? = null, private val officialOnly: Boolean = false) : SettingsPageActivity() {
    private enum class Lens { ALL, UPDATES, INSTALLED }

    private var lens = Lens.ALL
    private var tag: String? = null
    private var query = ""
    private var pendingSlug = openSlug
    private var fullyVisible = false

    private val rows = HashMap<String, MarketRow>()
    private val adapterIds = HashMap<String, Int>()
    private var pills: MarketPillsCell? = null
    private var banner: MarketBannerCell? = null
    private var featured: MarketFeaturedCell? = null

    override fun getTitle(): CharSequence = LocaleController.getString(if (officialOnly) R.string.XgMarketFeaturedTitle else R.string.XgMarket)

    private val onStoreChanged: () -> Unit = {
        openPendingSlug()
        listView?.adapter?.update(true)
    }

    private val onPluginsChanged: () -> Unit = {
        listView?.adapter?.update(true)
    }

    override fun createView(context: Context): View {
        pills = null
        banner = null
        featured = null
        rows.clear()
        return super.createView(context).also {
            val menu = simpleActionBar.createMenu()
            val search = menu.addItem(MENU_SEARCH, R.drawable.outline_header_search).setIsSearchField(true)
            search.setSearchFieldHint(LocaleController.getString(R.string.Search))
            search.setActionBarMenuItemSearchListener(object : ActionBarMenuItem.ActionBarMenuItemSearchListener() {
                override fun onTextChanged(searchField: EditText) {
                    query = searchField.text.toString().trim().lowercase(Locale.getDefault())
                    listView?.adapter?.update(false)
                }

                override fun onSearchCollapse() {
                    query = ""
                    listView?.adapter?.update(false)
                }
            })
            val more = menu.addItem(MENU_MORE, R.drawable.ic_ab_other)
            more.addSubItem(MENU_FILTERS, R.drawable.xgram_regex_filter, str(R.string.XgMarketFilters))
            more.addSubItem(MENU_SORT, R.drawable.xgram_options_menu, LocaleController.getString(R.string.XgPluginRepoSort))
            more.addSubItem(MENU_REFRESH, R.drawable.msg_retry, LocaleController.getString(R.string.XgMarketRefresh))
            if (!officialOnly) more.addSubItem(MENU_CHANNELS, R.drawable.msg_channel, LocaleController.getString(R.string.XgMarketOwnChannels))
            simpleActionBar.setActionBarMenuOnItemClick(object : ActionBar.ActionBarMenuOnItemClick() {
                override fun onItemClick(id: Int) {
                    when (id) {
                        -1 -> finishFragment()
                        MENU_FILTERS -> showFilters(more)
                        MENU_SORT -> showSortOptions(more)
                        MENU_REFRESH -> MarketStore.ensureLoaded(currentAccount, force = true)
                        MENU_CHANNELS -> presentFragment(PluginReposActivity())
                    }
                }
            })
        }
    }

    private fun showFilters(anchor: View) {
        val options = listOf(str(R.string.XgMarketAll), str(R.string.XgMarketUpdates), str(R.string.XgMarketInstalled))
        RadioItemOptions.show(this, anchor, options, lens.ordinal) { which ->
            select(Lens.entries[which], tag)
        }
    }

    private fun showSortOptions(anchor: View) {
        val options = listOf(
            LocaleController.getString(R.string.XgMarketSortDefault),
            LocaleController.getString(R.string.XgMarketSortInstalled),
            LocaleController.getString(R.string.XgPluginRepoSortName),
            LocaleController.getString(R.string.XgPluginRepoSortAuthor),
        )
        RadioItemOptions.show(this, anchor, options, XgConfig.MARKET_SORT.value) { which ->
            XgConfig.MARKET_SORT.value = which
            listView?.adapter?.update(true)
        }
    }

    override fun onResume() {
        super.onResume()
        PluginManager.ensureLoaded()
        MarketStore.addListener(onStoreChanged)
        PluginManager.addOnChangedListener(onPluginsChanged)
        MarketStore.ensureLoaded(currentAccount)
        openPendingSlug()
        onPluginsChanged()
    }

    override fun onBecomeFullyVisible() {
        super.onBecomeFullyVisible()
        fullyVisible = true
        openPendingSlug()
    }

    override fun onPause() {
        super.onPause()
        MarketStore.removeListener(onStoreChanged)
        PluginManager.removeOnChangedListener(onPluginsChanged)
    }

    override fun onBecomeFullyHidden() {
        fullyVisible = false
        super.onBecomeFullyHidden()
    }

    private fun openPendingSlug() {
        if (!fullyVisible || isPaused || pendingSlug == null) return
        if (MarketStore.state == MarketStore.State.LOADING || MarketStore.state == MarketStore.State.IDLE) return
        listView?.post {
            if (!fullyVisible || isPaused) return@post
            val slug = pendingSlug ?: return@post
            val entry = MarketStore.find(slug) ?: return@post
            if (presentFragment(MarketPluginActivity(entry))) pendingSlug = null
        }
    }

    private fun idOf(entry: MarketEntry): Int = adapterIds.getOrPut(entry.id) { XgUtils.generateId() }

    private fun matches(entry: MarketEntry): Boolean {
        if (query.isEmpty()) return true
        val lang = LocaleController.getInstance().currentLocaleInfo?.langCode
        return entry.name.lowercase(Locale.getDefault()).contains(query) ||
            entry.manifest.author.orEmpty().lowercase(Locale.getDefault()).contains(query) ||
            entry.id.contains(query) ||
            entry.manifest.description(lang).orEmpty().lowercase(Locale.getDefault()).contains(query)
    }

    private fun str(res: Int): String = LocaleController.getString(res)

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        val all = if (officialOnly) MarketStore.entries.filter { it.official } else MarketStore.entries
        val updates = all.filter { MarketStore.hasUpdate(it) }
        val installed = all.filter { MarketStore.installed(it) != null } + localEntries(all).filter { !officialOnly || it.official }

        val inLens = when (lens) {
            Lens.ALL -> all
            Lens.UPDATES -> updates
            Lens.INSTALLED -> installed
        }
        val inTag = when (val id = tag) {
            null -> inLens
            OFFICIAL_TAG -> inLens.filter { it.official }
            else -> inLens.filter { id in it.tags }
        }
        val visible = MarketStore.sorted(inTag.filter { matches(it) })

        val pillsCell = pills ?: MarketPillsCell(context).also { pills = it }
        pillsCell.bind(
            listOf(
                MarketChip("all", "${str(R.string.XgMarketAll)} · ${inLens.size}", R.drawable.xgram_grid, tag == null) { select(lens, null) },
                MarketChip(OFFICIAL_TAG, "${str(R.string.XgMarketGroupOfficial)} · ${inLens.count { it.official }}", R.drawable.xgram_telegram, tag == OFFICIAL_TAG) { select(lens, OFFICIAL_TAG) },
            ) + MarketTags.ALL.map { t ->
                val count = inLens.count { t.id in it.tags }
                marketTagChip(t, count, tag == t.id) { select(lens, t.id) }
            },
        )
        items.add(UItem.asCustom(PILLS, pillsCell).apply { intValue = LayoutHelper.WRAP_CONTENT })
        items.add(UItem.asShadow(null))

        when (MarketStore.state) {
            MarketStore.State.IDLE, MarketStore.State.LOADING -> if (all.isEmpty()) {
                items.add(UItem.asCenterShadow(str(R.string.XgMarketLoading)))
                return
            }
            MarketStore.State.FAILED -> if (all.isEmpty()) {
                items.add(UItem.asButton(BUTTON_RETRY, R.drawable.msg_retry, str(R.string.XgMarketRetry)))
                items.add(UItem.asShadow(str(R.string.XgMarketFailed)))
                return
            }
            MarketStore.State.READY -> Unit
        }

        val sort = XgConfig.MARKET_SORT.value
        val plain = !officialOnly && lens == Lens.ALL && tag == null && query.isEmpty()
        if (plain && sort == 0 && updates.isNotEmpty()) {
            val bannerCell = banner ?: MarketBannerCell(context).also { banner = it }
            bannerCell.bind(
                LocaleController.formatString(R.string.XgMarketUpdatesBanner, updates.size),
                updates.joinToString(", ") { it.name },
                str(R.string.XgMarketShow),
            ) { select(Lens.UPDATES, tag) }
            items.add(UItem.asCustom(BANNER, bannerCell))
            items.add(UItem.asShadow(null))
        }
        val shelf = if (plain) visible.filter { it.official } else emptyList()
        if (shelf.isNotEmpty()) {
            val shelfCell = featured ?: MarketFeaturedCell(context).also { featured = it }
            shelfCell.bind(
                str(R.string.XgMarketFeaturedTitle),
                LocaleController.formatString(R.string.XgMarketCount, shelf.size),
                shelf,
                MarketStore::actionOf,
                { open(it) },
                { act(it) },
                { presentFragment(MarketActivity(officialOnly = true)) },
            )
            items.add(UItem.asCustom(FEATURED, shelfCell))
            items.add(UItem.asShadow(null))
        }

        val selected = tag?.let { MarketTags.get(it) }
        val about = selected?.let { "${str(it.nameRes)} · ${str(it.aboutRes)}" }
            ?: str(R.string.XgMarketGroupOfficial).takeIf { tag == OFFICIAL_TAG || officialOnly }
        if (visible.isEmpty()) {
            val empty = when {
                query.isNotEmpty() -> R.string.XgMarketEmptySearch
                lens == Lens.UPDATES -> R.string.XgMarketNoUpdates
                lens == Lens.INSTALLED -> R.string.XgMarketNoInstalled
                else -> R.string.XgMarketEmpty
            }
            items.add(UItem.asShadow(str(empty)))
            return
        }
        val listed = if (plain) visible.filter { !it.official } else visible
        val allGroups = when (sort) {
            1 -> {
                val (inst, uninst) = listed.partition { MarketStore.installed(it) != null }
                listOf(
                    R.string.XgMarketInstalled to inst,
                    R.string.XgMarketAllPlugins to uninst,
                )
            }
            2, 3 -> listOf(R.string.XgMarketAllPlugins to listed)
            else -> if (plain) {
                listOf(R.string.XgMarketGroupCommunity to listed)
            } else {
                listOf(
                    R.string.XgMarketGroupOfficial to listed.filter { it.official },
                    R.string.XgMarketGroupCommunity to listed.filter { !it.official },
                )
            }
        }
        val groups = allGroups.filter { it.second.isNotEmpty() }
        groups.forEachIndexed { index, (title, list) ->
            if (index > 0) items.add(UItem.asShadow(null))
            val single = groups.size == 1 && !plain
            val headerText = if (single && title != R.string.XgMarketInstalled) about ?: str(R.string.XgMarketAllPlugins) else str(title)
            items.add(UItem.asHeader(headerText))
            for (entry in list) {
                val row = rows.getOrPut(entry.id) { MarketRow(context) }
                row.bind(entry, MarketStore.actionOf(entry), { open(entry) }, { act(entry) })
                items.add(UItem.asCustom(idOf(entry), row).apply { intValue = LayoutHelper.WRAP_CONTENT })
            }
        }
        items.add(UItem.asShadow(null))
    }

    private fun localEntries(known: List<MarketEntry>): List<MarketEntry> {
        val ids = known.map { it.id }.toSet()
        return PluginManager.plugins().mapNotNull { plugin ->
            val id = plugin.manifest.id ?: return@mapNotNull null
            if (id in ids) null else MarketEntry(
                id = id,
                manifest = plugin.manifest,
                tags = MarketTags.fromHeader(plugin.manifest.raw["xgram-tags"]),
                source = MarketSource.LOCAL,
            )
        }
    }

    private fun select(newLens: Lens, newTag: String?) {
        lens = newLens
        tag = newTag
        listView?.adapter?.update(true)
        listView?.scrollToPosition(0)
    }

    private fun open(entry: MarketEntry) {
        presentFragment(MarketPluginActivity(entry))
    }

    private fun act(entry: MarketEntry) {
        when (MarketStore.actionOf(entry)) {
            MarketAction.INSTALL, MarketAction.UPDATE -> installMarketEntry(this, entry)
            MarketAction.INSTALLED -> open(entry)
        }
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        if (item.id == BUTTON_RETRY) MarketStore.ensureLoaded(currentAccount, force = true)
    }

    private companion object {
        const val MENU_SEARCH = 1
        const val MENU_MORE = 2
        const val MENU_SORT = 3
        const val MENU_REFRESH = 4
        const val MENU_CHANNELS = 5
        const val MENU_FILTERS = 6
        const val OFFICIAL_TAG = "xgram"
        val PILLS = XgUtils.generateId()
        val BANNER = XgUtils.generateId()
        val FEATURED = XgUtils.generateId()
        val BUTTON_RETRY = XgUtils.generateId()
    }
}
// #endif
