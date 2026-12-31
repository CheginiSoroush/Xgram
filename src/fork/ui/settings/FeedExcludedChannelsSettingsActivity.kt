package com.xgram.ui.settings

import android.content.Context
import android.view.View
import com.xgram.helpers.feed.FeedCategories
import com.xgram.helpers.chat.WidePostLayout
import com.xgram.ui.showInputDialog
import com.xgram.helpers.feed.FeedConfig
import com.xgram.helpers.feed.FeedController
import com.xgram.XgConfig
import com.xgram.SearchRegistry
import com.xgram.helpers.XgUtils
import com.xgram.helpers.feed.FeedChannelSet
import com.xgram.helpers.feed.FeedHelper
import org.telegram.messenger.LocaleController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import org.telegram.tlgen.*
import org.telegram.tgnet.TLRPC
import org.telegram.ui.ActionBar.ActionBar
import org.telegram.ui.ActionBar.ActionBarMenuItem
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Cells.TextCheckCell
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import java.util.Locale

// xgram: channel list layout ported from exteraless (https://github.com/exteraless/exteraless)
class FeedExcludedChannelsSettingsActivity : SettingsPageActivity(), NotificationCenter.NotificationCenterDelegate {

    private val channels = ArrayList<TLGen_Chat>()
    private var otherItem: ActionBarMenuItem? = null
    private var query: String? = null
    private var searching = false

    override fun getTitle(): CharSequence = LocaleController.getString(R.string.XgFeed)

    override fun createView(context: Context): View {
        val view = super.createView(context)
        simpleActionBar.setActionBarMenuOnItemClick(object : ActionBar.ActionBarMenuOnItemClick() {
            override fun onItemClick(id: Int) {
                when (id) {
                    -1 -> finishFragment()
                    MENU_SELECT_ALL -> setAllExcluded(false)
                    MENU_DESELECT_ALL -> setAllExcluded(true)
                }
            }
        })
        addSearch(MENU_SEARCH, Locale.ROOT, trim = true, onExpand = { expanded ->
            searching = expanded
            if (expanded) {
                otherItem?.visibility = View.GONE
            } else {
                query = null
                otherItem?.visibility = View.VISIBLE
                listView?.adapter?.update(true)
            }
        }) {
            query = it
            listView?.adapter?.update(true)
        }
        otherItem = simpleActionBar.createMenu().addItem(MENU_OTHER, R.drawable.ic_ab_other).also {
            it.addSubItem(MENU_SELECT_ALL, R.drawable.msg_select, LocaleController.getString(R.string.SelectAll))
            it.addSubItem(MENU_DESELECT_ALL, R.drawable.msg_cancel, LocaleController.getString(R.string.DeselectAll))
        }
        listView.allowReorder(true)
        listView.listenReorder { _, items ->
            val ids = items.mapNotNull { (it.`object` as? FeedCategories.Category)?.id }
            if (ids.isNotEmpty()) FeedConfig.getInstance(currentAccount).categories.reorder(ids)
        }
        reloadChannels()
        return view
    }

    override fun onResume() {
        super.onResume()
        listView?.adapter?.update(true)
    }

    override fun onFragmentCreate(): Boolean {
        NotificationCenter.getInstance(currentAccount).addObserver(this, NotificationCenter.feedNeedReload)
        return super.onFragmentCreate()
    }

    override fun onFragmentDestroy() {
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.feedNeedReload)
        super.onFragmentDestroy()
    }

    override fun didReceivedNotification(id: Int, account: Int, vararg args: Any?) {
        if (id == NotificationCenter.feedNeedReload) reloadChannels()

    }

    override fun onBackPressed(invoked: Boolean): Boolean {
        if (!searching) return super.onBackPressed(invoked)
        if (invoked) simpleActionBar.closeSearchField()
        return false
    }

    private fun reloadChannels() {
        FeedController.getInstance(currentAccount).loadChannels { loaded, _ ->
            channels.clear()
            channels.addAll(loaded)
            channels.sortBy { it.title?.lowercase(Locale.ROOT) ?: "" }
            listView?.adapter?.update(true)
        }
    }

    private fun setAllExcluded(excluded: Boolean) {
        val config = FeedConfig.getInstance(currentAccount)
        if (excluded) config.excludeAll(channels.map { -it.id }) else XgConfig.FEED_EXCLUDED_CHANNELS.value = emptySet()
        FeedChannelSet.invalidate()
        listView?.adapter?.update(true)
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        val config = FeedConfig.getInstance(currentAccount)
        val q = query
        val noQuery = q.isNullOrEmpty()
        if (noQuery) {
            items.add(
                UItem.asRippleCheck(TOGGLE_FEED_ENABLED, LocaleController.getString(R.string.Enable))
                    .setChecked(FeedHelper.isEnabled())
            )
            items.add(UItem.asShadow(null))
            if (!FeedHelper.isEnabled()) {
                return
            }
            items.add(mkTwoLineCheckItem(TOGGLE_WIDE_POSTS, R.string.XgFeedWidePosts, R.string.XgFeedWidePostsInfo, XgConfig.FEED_WIDE_POSTS.value))
            items.add(UItem.asCheck(TOGGLE_UNREAD_COUNTER, LocaleController.getString(R.string.XgFeedUnreadCounter)).setChecked(XgConfig.FEED_UNREAD_COUNTER.value))
            items.add(UItem.asCheck(TOGGLE_INCLUDE_ARCHIVED, LocaleController.getString(R.string.XgFeedIncludeArchived)).setChecked(XgConfig.FEED_INCLUDE_ARCHIVED.value))
            items.add(mkTwoLineCheckItem(TOGGLE_NEWEST_ON_TOP, R.string.XgFeedNewestOnTop, R.string.XgFeedNewestOnTopInfo, XgConfig.FEED_NEWEST_ON_TOP.value))
            items.add(mkTwoLineCheckItem(TOGGLE_MARK_READ_ON_SCROLL, R.string.XgFeedMarkReadOnScroll, R.string.XgFeedMarkReadOnScrollInfo, XgConfig.FEED_MARK_READ_ON_SCROLL.value))
            items.add(UItem.asShadow(null))
            items.add(UItem.asHeader(LocaleController.getString(R.string.XgFeedCategories)))
            adapter.reorderSectionStart()
            for ((index, category) in config.categories.categories.withIndex()) {
                val item = UItem.asButton(CATEGORY_BASE + index, R.drawable.msg_folders, category.title,
                    if (category.hidden) LocaleController.getString(R.string.XgFeedCategoryHidden) else "")
                item.`object` = category
                items.add(item)
            }
            adapter.reorderSectionEnd()
            items.add(UItem.asButton(CREATE_CATEGORY, R.drawable.msg_add, LocaleController.getString(R.string.XgFeedCategoryCreate)))
            items.add(UItem.asShadow(LocaleController.getString(R.string.XgFeedCategoriesInfo)))
        } else if (!FeedHelper.isEnabled()) {
            return
        }

        val shown = ArrayList<UItem>()
        val hidden = ArrayList<UItem>()
        for ((index, chat) in channels.withIndex()) {
            if (!noQuery && chat.title?.lowercase(Locale.ROOT)?.contains(q!!) != true) continue
            val excluded = config.isExcluded(-chat.id)
            val item = UItem.asUserCheckbox(CHANNEL_BASE + index, chat).setChecked(!excluded)
            (if (excluded) hidden else shown).add(item)
        }

        if (shown.isNotEmpty()) {
            items.add(UItem.asHeader(LocaleController.getString(R.string.XgFeedShownChannels)))
            items.addAll(shown)
        }
        if (hidden.isNotEmpty()) {
            if (shown.isNotEmpty()) items.add(UItem.asShadow(null))
            items.add(UItem.asHeader(LocaleController.getString(R.string.XgFeedHiddenChannels)))
            items.addAll(hidden)
        }
        if (noQuery && shown.isEmpty() && hidden.isEmpty()) {
            items.add(UItem.asShadow(LocaleController.getString(R.string.XgFeedNoChannels)))
        }
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        val category = item.`object` as? FeedCategories.Category
        if (category != null) {
            presentFragment(FeedCategoryEditActivity(category.id))
            return
        }
        val chat = item.`object` as? TLGen_Chat
        when {
            item.id == CREATE_CATEGORY -> showInputDialog(this, LocaleController.getString(R.string.XgFeedCategoryName)) { title ->
                if (title.isBlank()) return@showInputDialog false
                val created = FeedConfig.getInstance(currentAccount).categories.create(title)
                presentFragment(FeedCategoryEditActivity(created.id))
                true
            }
            item.id == TOGGLE_WIDE_POSTS -> {
                XgConfig.FEED_WIDE_POSTS.value = !XgConfig.FEED_WIDE_POSTS.value
                WidePostLayout.invalidate()
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface)
            }
            item.id == TOGGLE_UNREAD_COUNTER -> {
                XgConfig.FEED_UNREAD_COUNTER.value = !XgConfig.FEED_UNREAD_COUNTER.value
                NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.updateInterfaces, 0)
            }
            item.id == TOGGLE_FEED_ENABLED -> {
                val new = !FeedHelper.isEnabled()
                FeedHelper.setEnabled(new)
                (view as? TextCheckCell)?.apply {
                    setChecked(new)
                    setBackgroundColorAnimated(
                        new,
                        Theme.getColor(if (new) Theme.key_windowBackgroundChecked else Theme.key_windowBackgroundUnchecked),
                    )
                }
                listView?.adapter?.update(true)
                showRestartBulletin()
            }
            item.id == TOGGLE_INCLUDE_ARCHIVED -> {
                XgConfig.FEED_INCLUDE_ARCHIVED.value = !XgConfig.FEED_INCLUDE_ARCHIVED.value
                FeedChannelSet.invalidate()
                reloadChannels()
            }
            item.id == TOGGLE_NEWEST_ON_TOP -> {
                XgConfig.FEED_NEWEST_ON_TOP.value = !XgConfig.FEED_NEWEST_ON_TOP.value
                softRebuild()
                listView?.adapter?.update(true)
            }
            item.id == TOGGLE_MARK_READ_ON_SCROLL -> {
                XgConfig.FEED_MARK_READ_ON_SCROLL.value = !XgConfig.FEED_MARK_READ_ON_SCROLL.value
                listView?.adapter?.update(true)
            }
            chat != null -> {
                val checked = !item.checked
                FeedConfig.getInstance(currentAccount).setExcluded(-chat.id, !checked)
                item.setChecked(checked)
                (listView?.findViewByItemId(item.id) as? org.telegram.ui.Cells.CheckBoxCell)?.setChecked(checked, true)
                listView?.adapter?.update(true)
            }
        }
    }

    companion object {
        private const val CATEGORY_BASE = 200_000
        private val CREATE_CATEGORY = XgUtils.generateId()
        private val TOGGLE_WIDE_POSTS = XgUtils.generateId()
        private val TOGGLE_UNREAD_COUNTER = XgUtils.generateId()
        private const val CHANNEL_BASE = 100_000
        private const val MENU_SEARCH = 0
        private const val MENU_SELECT_ALL = 1
        private const val MENU_DESELECT_ALL = 2
        private const val MENU_OTHER = 3

        private val TOGGLE_FEED_ENABLED = XgUtils.generateId()
        private val TOGGLE_INCLUDE_ARCHIVED = XgUtils.generateId()
        private val TOGGLE_NEWEST_ON_TOP = XgUtils.generateId()
        private val TOGGLE_MARK_READ_ON_SCROLL = XgUtils.generateId()

        @JvmField
        val PAGE = SearchRegistry.Page(
            slug = "feed-channels",
            titleRes = R.string.XgFeed,
            iconRes = R.drawable.msg_channel,
            factory = ::FeedExcludedChannelsSettingsActivity,
            entries = listOf(
                SearchRegistry.Entry("feed-wide-posts", R.string.XgFeedWidePosts, TOGGLE_WIDE_POSTS),
                SearchRegistry.Entry("feed-unread-counter", R.string.XgFeedUnreadCounter, TOGGLE_UNREAD_COUNTER),
                SearchRegistry.Entry("feed-categories", R.string.XgFeedCategories, CREATE_CATEGORY),
                SearchRegistry.Entry("feed-toggle", R.string.XgFeed, TOGGLE_FEED_ENABLED),
                SearchRegistry.Entry("feed-include-archived", R.string.XgFeedIncludeArchived, TOGGLE_INCLUDE_ARCHIVED),
                SearchRegistry.Entry("feed-newest-on-top", R.string.XgFeedNewestOnTop, TOGGLE_NEWEST_ON_TOP),
                SearchRegistry.Entry("feed-mark-read-on-scroll", R.string.XgFeedMarkReadOnScroll, TOGGLE_MARK_READ_ON_SCROLL),
            ),
        )
    }
}
