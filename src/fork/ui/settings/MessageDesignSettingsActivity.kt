package com.xgram.ui.settings

import android.content.Context
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.xgram.XgConfig
import com.xgram.SearchRegistry
import com.xgram.helpers.XgUtils
import com.xgram.helpers.chat.WidePostLayout
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.AndroidUtilities.dp
import org.telegram.messenger.LocaleController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Cells.NotificationsCheckCell
import org.telegram.ui.Cells.TextCheckCell
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter

class MessageDesignSettingsActivity : SettingsPageActivity() {

    private enum class Tab(val title: Int) {
        BUBBLES(R.string.XgBubbles),
        STICKERS(R.string.XgStickers),
        TEXT(R.string.XgMessageDesignTextAndTime),
    }

    override fun getTitle(): CharSequence = LocaleController.getString(R.string.XgMessageDesign)

    private var messagePreview: MessageDesignPreviewCell? = null
    private var stickerShapeCell: StickerShapeCell? = null
    private var widePostsPreview: WideChannelPostsPreviewCell? = null
    private var widePostsInsetSlider: SliderCell? = null
    private var stickerSizeSlider: SliderCell? = null
    private var reactionsInRowSlider: SliderCell? = null
    private var chatInputTextSizeSlider: SliderCell? = null
    private var messageTimeSizeSlider: SliderCell? = null
    private var selectedTab = Tab.TEXT
    private var tabs: FrameLayout? = null
    private var textDivider: View? = null

    override fun withHighlight(itemId: Int): SettingsPageActivity {
        selectedTab = when (itemId) {
            BUTTON_STICKER_TIME_MODE, SLIDER_STICKER_SIZE, STICKER_SHAPE -> Tab.STICKERS
            TOGGLE_BUBBLE_TAILS, TOGGLE_COMPACT_EDITED,
            BUTTON_EDITED_MESSAGE_DATE_MODE, TOGGLE_SHOW_FORWARD_TIME, BUTTON_FORWARD_HEADER_MODE,
            TOGGLE_SHOW_FORWARDS_COUNT, TOGGLE_SHOW_MEDIA_SIZE, TOGGLE_SMALL_GIFS -> Tab.BUBBLES
            else -> Tab.TEXT
        }
        return super.withHighlight(itemId)
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        val context = context ?: return

        if (messagePreview == null) messagePreview = MessageDesignPreviewCell(context, this)
        items.add(UItem.asCustom(messagePreview))
        items.add(UItem.asCustomShadow(createTabs(context)))

        when (selectedTab) {
            Tab.BUBBLES -> addBubbleControls(items)
            Tab.STICKERS -> addStickerControls(context, items)
            Tab.TEXT -> addTextControls(context, items)
        }
        addAdditionalControls(context, items)
    }

    private fun createTabs(context: Context): View {
        val existing = tabs
        if (existing != null) {
            updateTabs(existing.getChildAt(0) as LinearLayout)
            return existing
        }
        val row = LinearLayout(context).apply {
            setPadding(dp(3f), dp(3f), dp(3f), dp(3f))
            layoutDirection = if (LocaleController.isRTL) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
            for (tab in Tab.entries) {
                val button = TextView(context).apply {
                    text = LocaleController.getString(tab.title)
                    textSize = 14f
                    typeface = AndroidUtilities.bold()
                    gravity = Gravity.CENTER
                    minHeight = dp(44f)
                    maxLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                    setPadding(dp(4f), dp(4f), dp(4f), dp(4f))
                    isFocusable = true
                    setOnClickListener {
                        if (selectedTab != tab) {
                            selectedTab = tab
                            listView.adapter.update(false)
                        }
                    }
                }
                addView(button, LayoutHelper.createLinear(0, LayoutHelper.MATCH_PARENT, 1f))
            }
        }
        updateTabs(row)
        return FrameLayout(context).apply {
            addView(
                row,
                LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT.toFloat(), Gravity.TOP, 12f, 8f, 12f, 8f)
            )
        }.also { tabs = it }
    }

    private fun updateTabs(row: LinearLayout) {
        val provider = resourceProvider
        val surface = Theme.getColor(Theme.key_windowBackgroundWhite, provider)
        val ripple = Theme.getColor(Theme.key_listSelector, provider)
        val track = Theme.blendOver(surface, ripple)
        row.background = Theme.createRoundRectDrawable(dp(14f), track)
        Tab.entries.forEachIndexed { index, tab ->
            val button = row.getChildAt(index) as TextView
            val selected = tab == selectedTab
            button.isSelected = selected
            button.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, provider))
            val backgroundColor = if (selected) surface else track
            button.background = Theme.createSimpleSelectorRoundRectDrawable(
                dp(11f), backgroundColor, Theme.blendOver(backgroundColor, ripple)
            )
        }
    }

    private fun addStickerControls(context: Context, items: ArrayList<UItem>) {
        if (stickerSizeSlider == null) {
            stickerSizeSlider = SliderCell(
                context,
                min = 4f,
                max = 20f,
                defaultValue = XgConfig.STICKER_SIZE.default,
                initialValue = XgConfig.STICKER_SIZE.value,
                title = LocaleController.getString(R.string.XgStickerSize),
                format = { "%.1f".format(it) },
                onChanged = {
                    XgConfig.STICKER_SIZE.value = it
                    messagePreview?.invalidate()
                },
            )
        } else {
            stickerSizeSlider?.updateColors()
        }
        if (stickerShapeCell == null) stickerShapeCell = StickerShapeCell(context) {
            messagePreview?.invalidate()
            reloadChats()
        }
        items.add(UItem.asCustom(SLIDER_STICKER_SIZE, stickerSizeSlider))
        items.add(
            UItem.asButton(
                BUTTON_STICKER_TIME_MODE,
                LocaleController.getString(R.string.XgStickerTimeMode),
                when (XgConfig.STICKER_TIME_MODE.value) {
                    XgConfig.StickerTimeModeItem.HIDE_TIME -> LocaleController.getString(R.string.XgStickerTimeModeHideTime)
                    XgConfig.StickerTimeModeItem.HIDE_FULL -> LocaleController.getString(R.string.XgStickerTimeModeHideCompletely)
                    XgConfig.StickerTimeModeItem.HIDE_INCOMING -> LocaleController.getString(R.string.XgStickerTimeModeHideIncoming)
                    else -> LocaleController.getString(R.string.XgStickerTimeModeShow)
                }
            )
        )
        items.add(UItem.asHeader(LocaleController.getString(R.string.XgStickerShape)))
        items.add(UItem.asCustom(STICKER_SHAPE, stickerShapeCell))
        items.add(UItem.asShadow(null))
    }

    private fun addBubbleControls(items: ArrayList<UItem>) {
        items.add(
            UItem.asCheck(
                TOGGLE_BUBBLE_TAILS,
                LocaleController.getString(R.string.XgBubbleTails),
            ).setChecked(XgConfig.BUBBLE_TAILS.value)
        )
        items.add(
            UItem.asCheck(
                TOGGLE_COMPACT_EDITED,
                LocaleController.getString(R.string.XgCompactEdited),
            ).setChecked(XgConfig.COMPACT_EDITED.value)
        )
        items.add(
            UItem.asButton(
                BUTTON_EDITED_MESSAGE_DATE_MODE,
                LocaleController.getString(R.string.XgEditedMessageDateMode),
                editedMessageDateModeLabel(XgConfig.EDITED_MESSAGE_DATE_MODE.value),
            )
        )
        items.add(
            UItem.asCheck(
                TOGGLE_SHOW_FORWARD_TIME,
                LocaleController.getString(R.string.XgShowForwardTime),
            ).setChecked(XgConfig.SHOW_FORWARD_TIME.value)
        )
        items.add(
            UItem.asButton(
                BUTTON_FORWARD_HEADER_MODE,
                LocaleController.getString(R.string.XgForwardHeaderMode),
                forwardHeaderModeLabel(XgConfig.FORWARD_HEADER_MODE.value),
            )
        )
        items.add(
            UItem.asCheck(
                TOGGLE_SHOW_FORWARDS_COUNT,
                LocaleController.getString(R.string.XgShowForwardsCount),
            ).setChecked(XgConfig.SHOW_FORWARDS_COUNT.value)
        )
        items.add(
            UItem.asCheck(
                TOGGLE_SHOW_MEDIA_SIZE,
                LocaleController.getString(R.string.XgShowMediaSize),
            ).setChecked(XgConfig.SHOW_MEDIA_SIZE.value)
        )
        items.add(
            UItem.asCheck(
                TOGGLE_SMALL_GIFS,
                LocaleController.getString(R.string.XgSmallGifs),
            ).setChecked(XgConfig.SMALL_GIFS.value)
        )
        items.add(UItem.asShadow(null))
    }

    private fun addAdditionalControls(context: Context, items: ArrayList<UItem>) {
        if (widePostsPreview == null) widePostsPreview = WideChannelPostsPreviewCell(context, this)
        if (widePostsInsetSlider == null) {
            widePostsInsetSlider = SliderCell(
                context,
                min = 0f,
                max = 24f,
                step = 1f,
                defaultValue = XgConfig.WIDE_CHANNEL_POSTS_INSET.default,
                initialValue = XgConfig.WIDE_CHANNEL_POSTS_INSET.value,
                title = LocaleController.getString(R.string.XgWideChannelPostsInset),
                format = { "${it.toInt()}dp" },
                onChanged = {
                    XgConfig.WIDE_CHANNEL_POSTS_INSET.value = it
                    widePostsPreview?.refreshInset()
                },
                onReleased = { reloadChats() },
            )
        } else {
            widePostsInsetSlider?.updateColors()
        }
        items.add(UItem.asHeader(LocaleController.getString(R.string.XgWideChannelPosts)))
        items.add(UItem.asCustom(widePostsPreview))
        items.add(
            UItem.asCheck(
                TOGGLE_WIDE_CHANNEL_POSTS,
                LocaleController.getString(R.string.XgWideChannelPosts),
            ).setChecked(XgConfig.WIDE_CHANNEL_POSTS.value)
        )
        if (XgConfig.WIDE_CHANNEL_POSTS.value) items.add(UItem.asCustom(widePostsInsetSlider))
        items.add(UItem.asShadow(LocaleController.getString(R.string.XgWideChannelPostsFooter)))

        if (reactionsInRowSlider == null) reactionsInRowSlider = SliderCell(
            context,
            min = 6f,
            max = XgConfig.REACTIONS_IN_ROW.maxFit().toFloat(),
            defaultValue = XgConfig.REACTIONS_IN_ROW.default.toFloat(),
            initialValue = XgConfig.REACTIONS_IN_ROW.value.toFloat(),
            step = 1f,
            title = LocaleController.getString(R.string.XgReactionsInRow),
            format = { it.toInt().toString() },
            onChanged = {
                XgConfig.REACTIONS_IN_ROW.value = it.toInt()
            },
        )
        items.add(UItem.asHeader(LocaleController.getString(R.string.XgReactions)))
        items.add(UItem.asCustom(reactionsInRowSlider))
        items.add(
            mkTwoLineCheckItem(
                TOGGLE_REACTION_BAR_BELOW,
                R.string.XgReactionBarBelow,
                R.string.XgReactionBarBelowInfo,
                XgConfig.REACTION_BAR_BELOW.value,
                experimental = true
            )
        )
        items.add(
            mkTwoLineCheckItem(
                TOGGLE_CHAT_VIEWS_BOTTOM,
                R.string.XgChatViewsBottom,
                R.string.XgChatViewsBottomInfo,
                XgConfig.CHAT_VIEWS_BOTTOM.value,
                experimental = true
            )
        )
        items.add(UItem.asShadow(null))
    }

    private fun addTextControls(context: Context, items: ArrayList<UItem>) {
        if (chatInputTextSizeSlider == null) chatInputTextSizeSlider = SliderCell(
            context,
            min = 12f,
            max = 24f,
            defaultValue = XgConfig.CHAT_INPUT_TEXT_SIZE.default.toFloat(),
            initialValue = XgConfig.CHAT_INPUT_TEXT_SIZE.value.toFloat(),
            step = 1f,
            title = LocaleController.getString(R.string.XgChatInputTextSize),
            format = { it.toInt().toString() },
            onChanged = {
                XgConfig.CHAT_INPUT_TEXT_SIZE.value = it.toInt()
                messagePreview?.updateInputTextSize()
            },
        )
        chatInputTextSizeSlider?.updateColors()
        items.add(UItem.asCustom(SLIDER_CHAT_INPUT_TEXT_SIZE, chatInputTextSizeSlider))
        if (textDivider == null) textDivider = View(context)
        textDivider?.setBackgroundColor(Theme.getColor(Theme.key_divider, resourceProvider))
        items.add(UItem.asCustom(textDivider, 1))

        if (messageTimeSizeSlider == null) messageTimeSizeSlider = SliderCell(
            context,
            min = 10f,
            max = 18f,
            defaultValue = XgConfig.MESSAGE_TIME_SIZE.default.toFloat(),
            initialValue = XgConfig.MESSAGE_TIME_SIZE.value.toFloat(),
            step = 1f,
            title = LocaleController.getString(R.string.XgMessageTimeSize),
            format = { it.toInt().toString() },
            onChanged = {
                XgConfig.MESSAGE_TIME_SIZE.value = it.toInt()
                messagePreview?.updateTimeTextSize()
            },
            onReleased = { reloadChats() },
        )
        messageTimeSizeSlider?.updateColors()
        items.add(UItem.asCustom(SLIDER_MESSAGE_TIME_SIZE, messageTimeSizeSlider))
        items.add(UItem.asShadow(LocaleController.getString(R.string.XgMessageTimeSizeInfo)))
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        when (item.id) {
            BUTTON_STICKER_TIME_MODE -> RadioItemOptions.show(
                this, view,
                listOf(
                    LocaleController.getString(R.string.XgStickerTimeModeShow),
                    LocaleController.getString(R.string.XgStickerTimeModeHideTime),
                    LocaleController.getString(R.string.XgStickerTimeModeHideIncoming),
                    LocaleController.getString(R.string.XgStickerTimeModeHideCompletely),
                ),
                XgConfig.STICKER_TIME_MODE.value - 1,
            ) { which ->
                XgConfig.STICKER_TIME_MODE.value = which + 1
                messagePreview?.invalidate()
            }

            TOGGLE_REACTION_BAR_BELOW -> {
                val new = XgConfig.REACTION_BAR_BELOW.toggle()
                (view as? NotificationsCheckCell)?.isChecked = new
            }

            TOGGLE_CHAT_VIEWS_BOTTOM -> {
                val new = XgConfig.CHAT_VIEWS_BOTTOM.toggle()
                (view as? NotificationsCheckCell)?.isChecked = new
            }

            TOGGLE_SHOW_FORWARD_TIME -> {
                val new = XgConfig.SHOW_FORWARD_TIME.toggle()
                (view as? TextCheckCell)?.isChecked = new
                messagePreview?.invalidate()
            }

            BUTTON_FORWARD_HEADER_MODE -> RadioItemOptions.show(
                this, view,
                listOf(
                    LocaleController.getString(R.string.XgForwardHeaderModeRegular),
                    LocaleController.getString(R.string.XgForwardHeaderModeIcon),
                    LocaleController.getString(R.string.XgForwardHeaderModeCompact),
                ),
                XgConfig.FORWARD_HEADER_MODE.value,
            ) { which ->
                if (XgConfig.FORWARD_HEADER_MODE.value == which) return@show
                XgConfig.FORWARD_HEADER_MODE.value = which
                messagePreview?.invalidate()
                listView.adapter.update(false)
            }

            TOGGLE_SHOW_FORWARDS_COUNT -> {
                val new = XgConfig.SHOW_FORWARDS_COUNT.toggle()
                (view as? TextCheckCell)?.isChecked = new
                messagePreview?.invalidate()
            }

            TOGGLE_SHOW_MEDIA_SIZE -> {
                val new = XgConfig.SHOW_MEDIA_SIZE.toggle()
                (view as? TextCheckCell)?.isChecked = new
            }

            TOGGLE_COMPACT_EDITED -> {
                val new = XgConfig.COMPACT_EDITED.toggle()
                (view as? TextCheckCell)?.isChecked = new
                messagePreview?.invalidate()
            }

            BUTTON_EDITED_MESSAGE_DATE_MODE -> RadioItemOptions.show(
                this, view,
                listOf(
                    LocaleController.getString(R.string.XgEditedMessageDateModeTelegram),
                    LocaleController.getString(R.string.XgEditedMessageDateModeEdit),
                    LocaleController.getString(R.string.XgEditedMessageDateModeSend),
                ),
                XgConfig.EDITED_MESSAGE_DATE_MODE.value,
            ) { which ->
                if (XgConfig.EDITED_MESSAGE_DATE_MODE.value == which) return@show
                XgConfig.EDITED_MESSAGE_DATE_MODE.value = which
                messagePreview?.invalidate()
                listView.adapter.update(false)
            }

            TOGGLE_BUBBLE_TAILS -> {
                val new = XgConfig.BUBBLE_TAILS.toggle()
                (view as? TextCheckCell)?.isChecked = new
                messagePreview?.invalidate()
            }

            TOGGLE_SMALL_GIFS -> {
                val new = XgConfig.SMALL_GIFS.toggle()
                (view as? TextCheckCell)?.isChecked = new
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface)
            }

            TOGGLE_WIDE_CHANNEL_POSTS -> {
                val new = XgConfig.WIDE_CHANNEL_POSTS.toggle()
                (view as? TextCheckCell)?.isChecked = new
                widePostsPreview?.setWide(new)
                reloadChats()
                listView.adapter.update(true)
            }
        }
    }

    private fun reloadChats() {
        WidePostLayout.invalidate()
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface)
    }

    companion object {
        private val SLIDER_STICKER_SIZE = XgUtils.generateId()
        private val STICKER_SHAPE = XgUtils.generateId()
        private val SLIDER_CHAT_INPUT_TEXT_SIZE = XgUtils.generateId()
        private val SLIDER_MESSAGE_TIME_SIZE = XgUtils.generateId()
        private val BUTTON_STICKER_TIME_MODE = XgUtils.generateId()
        private val TOGGLE_REACTION_BAR_BELOW = XgUtils.generateId()
        private val TOGGLE_CHAT_VIEWS_BOTTOM = XgUtils.generateId()
        private val TOGGLE_SHOW_FORWARD_TIME = XgUtils.generateId()
        private val BUTTON_FORWARD_HEADER_MODE = XgUtils.generateId()
        private val TOGGLE_SHOW_FORWARDS_COUNT = XgUtils.generateId()
        private val TOGGLE_SHOW_MEDIA_SIZE = XgUtils.generateId()
        private val TOGGLE_COMPACT_EDITED = XgUtils.generateId()
        private val BUTTON_EDITED_MESSAGE_DATE_MODE = XgUtils.generateId()
        private val TOGGLE_BUBBLE_TAILS = XgUtils.generateId()
        private val TOGGLE_SMALL_GIFS = XgUtils.generateId()
        private val TOGGLE_WIDE_CHANNEL_POSTS = XgUtils.generateId()

        private fun editedMessageDateModeLabel(value: Int): String = when (value) {
            XgConfig.EditedMessageDateModeItem.EDIT_DATE -> LocaleController.getString(R.string.XgEditedMessageDateModeEdit)
            XgConfig.EditedMessageDateModeItem.SEND_DATE -> LocaleController.getString(R.string.XgEditedMessageDateModeSend)
            else -> LocaleController.getString(R.string.XgEditedMessageDateModeTelegram)
        }

        private fun forwardHeaderModeLabel(value: Int): String = when (value) {
            XgConfig.ForwardHeaderModeItem.COMPACT -> LocaleController.getString(R.string.XgForwardHeaderModeCompact)
            XgConfig.ForwardHeaderModeItem.ICON -> LocaleController.getString(R.string.XgForwardHeaderModeIcon)
            else -> LocaleController.getString(R.string.XgForwardHeaderModeRegular)
        }

        @JvmField
        val PAGE = SearchRegistry.Page(
            slug = "message-design",
            titleRes = R.string.XgMessageDesign,
            iconRes = R.drawable.msg_discussion,
            factory = ::MessageDesignSettingsActivity,
            entries = listOf(
                // xgram: slugs kept verbatim from MessagesSettingsActivity / CategoryChatsSettingsActivity so old deeplinks keep resolving
                SearchRegistry.Entry("sticker-time-mode", R.string.XgStickerTimeMode, BUTTON_STICKER_TIME_MODE),
                SearchRegistry.Entry("sticker-size", R.string.XgStickerSize, SLIDER_STICKER_SIZE),
                SearchRegistry.Entry("sticker-shape", R.string.XgStickerShape, STICKER_SHAPE),
                SearchRegistry.Entry("chat-input-text-size", R.string.XgChatInputTextSize, SLIDER_CHAT_INPUT_TEXT_SIZE),
                SearchRegistry.Entry("message-time-size", R.string.XgMessageTimeSize, SLIDER_MESSAGE_TIME_SIZE),
                SearchRegistry.Entry("reaction-bar-below", R.string.XgReactionBarBelow, TOGGLE_REACTION_BAR_BELOW),
                SearchRegistry.Entry("chat-views-bottom", R.string.XgChatViewsBottom, TOGGLE_CHAT_VIEWS_BOTTOM),
                SearchRegistry.Entry("show-forward-time", R.string.XgShowForwardTime, TOGGLE_SHOW_FORWARD_TIME),
                SearchRegistry.Entry("compact-forwarded", R.string.XgForwardHeaderMode, BUTTON_FORWARD_HEADER_MODE),
                SearchRegistry.Entry("show-forwards-count", R.string.XgShowForwardsCount, TOGGLE_SHOW_FORWARDS_COUNT),
                SearchRegistry.Entry("show-media-size", R.string.XgShowMediaSize, TOGGLE_SHOW_MEDIA_SIZE),
                SearchRegistry.Entry("compact-edited", R.string.XgCompactEdited, TOGGLE_COMPACT_EDITED),
                SearchRegistry.Entry("edited-message-date", R.string.XgEditedMessageDateMode, BUTTON_EDITED_MESSAGE_DATE_MODE),
                SearchRegistry.Entry("bubble-tails", R.string.XgBubbleTails, TOGGLE_BUBBLE_TAILS),
                SearchRegistry.Entry("small-gifs", R.string.XgSmallGifs, TOGGLE_SMALL_GIFS),
                SearchRegistry.Entry("wide-channel-posts", R.string.XgWideChannelPosts, TOGGLE_WIDE_CHANNEL_POSTS),
                SearchRegistry.Entry("wide-channel-posts-inset", R.string.XgWideChannelPostsInset, TOGGLE_WIDE_CHANNEL_POSTS),
            ),
        )
    }
}
