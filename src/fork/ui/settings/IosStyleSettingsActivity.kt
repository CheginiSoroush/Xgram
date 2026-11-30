package com.xgram.ui.settings

import android.view.View
import androidx.core.content.edit
import com.xgram.XgConfig
import com.xgram.XgHooks
import com.xgram.SearchRegistry
import com.xgram.helpers.XgUtils
import com.xgram.helpers.chat.ActionButtonStyle
import com.xgram.helpers.theme.GlassGlareHelper
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.ui.Cells.NotificationsCheckCell
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter

class IosStyleSettingsActivity : SettingsPageActivity() {
    private val glassSliders = mutableMapOf<XgConfig.IntItem, SliderCell>()
    private var glassPreview: GlassPreviewCell? = null

    private var inputBarPreviewCell: InputBarPreviewCell? = null

    private val iosGroup = ExpandableBoolGroup(
        LocaleController.getString(R.string.XgIosStyle),
        listOf(
            ExpandableBoolGroup.Option(R.string.XgIosChatHeader, XgConfig.IOS_CHAT_HEADER, TOGGLE_IOS_CHAT_HEADER),
            ExpandableBoolGroup.Option(R.string.XgIosChatList, XgConfig.IOS_CHAT_LIST, TOGGLE_IOS_CHAT_LIST),
            ExpandableBoolGroup.Option(R.string.XgIosMessageMenu, XgConfig.IOS_MESSAGE_MENU, TOGGLE_IOS_MESSAGE_MENU),
            ExpandableBoolGroup.Option(R.string.XgIosButtonPlacement, XgConfig.IOS_INPUT_BUTTON_PLACEMENT, TOGGLE_IOS_BUTTON_PLACEMENT),
            ExpandableBoolGroup.Option(R.string.XgIosInputAppearance, XgConfig.IOS_INPUT_APPEARANCE, TOGGLE_IOS_INPUT_APPEARANCE),
        ),
    )

    override val expandableGroups get() = listOf(iosGroup)

    override fun getTitle(): CharSequence = LocaleController.getString(R.string.XgIosSettings)

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        val context = context ?: return
        iosGroup.addTo(items) { onIosOptionsChanged(it) }
        if (XgConfig.IOS_MESSAGE_MENU.value) {
            items.add(
                UItem.asButton(
                    BUTTON_MESSAGE_MENU_TRIGGER,
                    LocaleController.getString(R.string.XgMessageMenuTrigger),
                    LocaleController.getString(MESSAGE_MENU_TRIGGERS.getOrElse(XgConfig.IOS_MESSAGE_MENU_TRIGGER.value) { MESSAGE_MENU_TRIGGERS[0] }),
                )
            )
            items.add(
                mkTwoLineCheckItem(
                    TOGGLE_MESSAGE_MENU_SWIPE,
                    R.string.XgMessageMenuSwipe,
                    R.string.XgMessageMenuSwipeInfo,
                    XgConfig.IOS_MESSAGE_MENU_SWIPE.value,
                )
            )
        }
        items.add(UItem.asButton(BUTTON_IOS_PROFILE, R.drawable.menu_profile_colors, LocaleController.getString(R.string.XgIosProfile)))
        items.add(UItem.asShadow(null))

        items.add(UItem.asHeader(LocaleController.getString(R.string.XgMessageInput)))
        if (inputBarPreviewCell == null) inputBarPreviewCell = InputBarPreviewCell(context, getResourceProvider())
        items.add(UItem.asCustom(inputBarPreviewCell))
        items.add(
            UItem.asButton(
                BUTTON_ACTION_BUTTON_STYLE,
                LocaleController.getString(R.string.XgActionButtonStyle),
                when (XgConfig.ACTION_BUTTON_STYLE.value) {
                    ActionButtonStyle.NEUTRAL -> LocaleController.getString(R.string.XgActionButtonStyleNeutral)
                    ActionButtonStyle.WHITE -> LocaleController.getString(R.string.XgActionButtonStyleWhite)
                    else -> LocaleController.getString(R.string.XgActionButtonStyleAccent)
                }
            )
        )
        if (XgConfig.IOS_INPUT_APPEARANCE.value) {
            items.add(
                mkTwoLineCheckItem(
                    TOGGLE_COMPACT_INPUT_SIZE,
                    R.string.XgCompactInputSize,
                    R.string.XgCompactInputSizeInfo,
                    XgConfig.COMPACT_INPUT_SIZE.value,
                )
            )
            if (XgConfig.IOS_INPUT_BUTTON_PLACEMENT.value) {
                items.add(
                    mkTwoLineCheckItem(
                        TOGGLE_COMMANDS_NEAR_STICKERS,
                        R.string.XgCommandsNearStickers,
                        R.string.XgCommandsNearStickersInfo,
                        XgConfig.IOS_INPUT_COMMANDS_NEAR_STICKERS.value,
                    )
                )
            }
        }
        items.add(UItem.asShadow(LocaleController.getString(R.string.XgActionButtonStyleInfo)))


        items.add(UItem.asHeader(LocaleController.getString(R.string.XgLiquidGlass)))
        if (glassPreview?.context !== context) {
            glassPreview = GlassPreviewCell(context, getResourceProvider())
            glassSliders.clear()
        }
        items.add(UItem.asCustom(glassPreview))
        items.add(
            UItem.asButton(
                BUTTON_GLASS_GLARE,
                LocaleController.getString(R.string.XgGlassGlare),
                LocaleController.getString(GLASS_GLARE_MODES[GlassGlareHelper.mode]),
            )
        )
        addGlassSlider(items, SLIDER_GLASS_ANGLE, R.string.XgLiquidGlassAngle, XgConfig.LIQUID_GLASS_ANGLE, 0..360, "°")
        addGlassSlider(items, SLIDER_GLASS_INTENSITY, R.string.XgLiquidGlassIntensity, XgConfig.LIQUID_GLASS_INTENSITY, 0..150)
        addGlassSlider(items, SLIDER_GLASS_TINT, R.string.XgLiquidGlassTint, XgConfig.LIQUID_GLASS_TINT, 0..100)
        addGlassSlider(items, SLIDER_GLASS_BLUR, R.string.XgLiquidGlassBlur, XgConfig.LIQUID_GLASS_BLUR, 10..200)
        items.add(UItem.asButton(BUTTON_RESET_GLASS, LocaleController.getString(R.string.XgLiquidGlassReset)))
        items.add(UItem.asShadow(null))
    }

    private fun addGlassSlider(
        items: ArrayList<UItem>,
        id: Int,
        title: Int,
        setting: XgConfig.IntItem,
        range: IntRange,
        unit: String = "%",
    ) {
        val context = context ?: return
        val slider = glassSliders.getOrPut(setting) {
            var changed = false
            SliderCell(
                context, min = range.first.toFloat(), max = range.last.toFloat(),
                defaultValue = setting.default.toFloat(),
                initialValue = setting.value.coerceIn(range).toFloat(),
                step = 1f,
                title = LocaleController.getString(title),
                format = { "${it.toInt()}$unit" },
                onChanged = {
                    setting.value = it.toInt()
                    changed = true
                    glassPreview?.refreshGlass()
                },
                onReleased = {
                    if (changed) {
                        changed = false
                        refreshLiquidGlassEffects()
                        if (setting === XgConfig.LIQUID_GLASS_BLUR) showRestartBulletin()
                    }
                },
            )
        }
        slider.updateColors()
        items.add(UItem.asCustom(id, slider))
    }

    private fun onIosOptionsChanged(changed: List<ExpandableBoolGroup.Option>) {
        if (changed.any { it.id == TOGGLE_IOS_CHAT_HEADER } && XgConfig.IOS_CHAT_HEADER.value) {
            XgConfig.CENTER_TITLE_CHATS.value = true
        }
        if (changed.any { it.id == TOGGLE_IOS_INPUT_APPEARANCE }) {
            if (XgConfig.IOS_INPUT_APPEARANCE.value) XgConfig.NON_ISLAND_CHAT_ELEMENTS.value = false
            XgHooks.syncChatInputRowHeight()
        }
        if (changed.any { it.id == TOGGLE_IOS_BUTTON_PLACEMENT || it.id == TOGGLE_IOS_INPUT_APPEARANCE }) {
            inputBarPreviewCell?.updateInputBarState()
        }
        listView.adapter.update(true)
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        if (item.id == iosGroup.sectionId) {
            iosGroup.handleClick(item, view) { listView.adapter.update(true) }
            return
        }
        if (iosGroup.options.any { it.id == item.id }) {
            iosGroup.handleClick(item, view) { opt -> opt?.let { onIosOptionsChanged(listOf(it)) } }
            return
        }
        when (item.id) {
            BUTTON_IOS_PROFILE -> presentFragment(IosProfileSettingsActivity())

            TOGGLE_COMPACT_INPUT_SIZE -> {
                val new = XgConfig.COMPACT_INPUT_SIZE.toggle()
                (view as? NotificationsCheckCell)?.isChecked = new
                XgHooks.syncChatInputRowHeight()
                inputBarPreviewCell?.updateInputBarState()
            }

            TOGGLE_COMMANDS_NEAR_STICKERS -> {
                val new = XgConfig.IOS_INPUT_COMMANDS_NEAR_STICKERS.toggle()
                (view as? NotificationsCheckCell)?.isChecked = new
                inputBarPreviewCell?.updateInputBarState()
            }

            BUTTON_MESSAGE_MENU_TRIGGER -> {
                val ctx = context ?: return
                showDialog(
                    RadioDialogBuilder(ctx, getResourceProvider())
                        .setTitle(LocaleController.getString(R.string.XgMessageMenuTrigger))
                        .setItems(
                            MESSAGE_MENU_TRIGGERS.map { RadioDialogBuilder.Item(LocaleController.getString(it)) },
                            XgConfig.IOS_MESSAGE_MENU_TRIGGER.value,
                        ) { _, which ->
                            if (XgConfig.IOS_MESSAGE_MENU_TRIGGER.value == which) return@setItems
                            XgConfig.IOS_MESSAGE_MENU_TRIGGER.value = which
                            listView.adapter.update(true)
                        }.create()
                )
            }

            TOGGLE_MESSAGE_MENU_SWIPE -> {
                val new = XgConfig.IOS_MESSAGE_MENU_SWIPE.toggle()
                (view as? NotificationsCheckCell)?.isChecked = new
            }

            BUTTON_GLASS_GLARE -> {
                val ctx = context ?: return
                showDialog(
                    RadioDialogBuilder(ctx, getResourceProvider())
                        .setTitle(LocaleController.getString(R.string.XgGlassGlare))
                        .setItems(
                            GLASS_GLARE_MODES.map { RadioDialogBuilder.Item(LocaleController.getString(it)) },
                            GlassGlareHelper.mode,
                        ) { _, which ->
                            if (GlassGlareHelper.mode == which) return@setItems
                            GlassGlareHelper.setMode(which)
                            inputBarPreviewCell?.invalidate()
                            glassPreview?.refreshGlass()
                            listView.adapter.update(true)
                        }.create()
                )
            }

            BUTTON_RESET_GLASS -> resetGlassSettings()

            BUTTON_ACTION_BUTTON_STYLE -> {
                val ctx = context ?: return
                val styleItems = listOf(
                    RadioDialogBuilder.Item(LocaleController.getString(R.string.XgActionButtonStyleAccent)),
                    RadioDialogBuilder.Item(LocaleController.getString(R.string.XgActionButtonStyleNeutral)),
                    RadioDialogBuilder.Item(LocaleController.getString(R.string.XgActionButtonStyleWhite)),
                )
                showDialog(
                    RadioDialogBuilder(ctx, getResourceProvider())
                        .setTitle(LocaleController.getString(R.string.XgActionButtonStyle))
                        .setItems(styleItems, XgConfig.ACTION_BUTTON_STYLE.value) { _, which ->
                            if (XgConfig.ACTION_BUTTON_STYLE.value == which) return@setItems
                            XgConfig.ACTION_BUTTON_STYLE.value = which
                            inputBarPreviewCell?.updateInputBarState()
                            listView.adapter.update(true)
                        }.create()
                )
            }
        }
    }

    private fun refreshLiquidGlassEffects() {
        GlassGlareHelper.invalidateLiquidGlass()
        inputBarPreviewCell?.invalidate()
        glassPreview?.refreshGlass()
    }

    private fun resetGlassSettings() {
        val blurChanged = XgConfig.LIQUID_GLASS_BLUR.value != XgConfig.LIQUID_GLASS_BLUR.default
        XgConfig.prefs.edit {
            for (setting in glassSliders.keys) setting.unsafeSet(setting.default, this)
            XgConfig.IOS_BOTTOM_BAR_TRANSPARENCY.unsafeSet(XgConfig.IOS_BOTTOM_BAR_TRANSPARENCY.default, this)
            XgConfig.DISABLE_GLASS_GLARE.unsafeSet(XgConfig.DISABLE_GLASS_GLARE.default, this)
            XgConfig.GLASS_GLARE_SOLID.unsafeSet(XgConfig.GLASS_GLARE_SOLID.default, this)
        }
        for ((setting, slider) in glassSliders) {
            slider.updateValue(setting.default.toFloat())
        }
        refreshLiquidGlassEffects()
        if (blurChanged) showRestartBulletin()
    }

    companion object {
        private val BUTTON_IOS_PROFILE = XgUtils.generateId()
        private val BUTTON_GLASS_GLARE = XgUtils.generateId()
        private val BUTTON_RESET_GLASS = XgUtils.generateId()
        private val SLIDER_GLASS_ANGLE = XgUtils.generateId()
        private val SLIDER_GLASS_INTENSITY = XgUtils.generateId()
        private val SLIDER_GLASS_TINT = XgUtils.generateId()
        private val SLIDER_GLASS_BLUR = XgUtils.generateId()
        private val GLASS_GLARE_MODES = intArrayOf(R.string.Disable, R.string.Default, R.string.XgGlassGlareSolid)
        private val TOGGLE_IOS_CHAT_HEADER = XgUtils.generateId()
        private val TOGGLE_IOS_CHAT_LIST = XgUtils.generateId()
        private val TOGGLE_IOS_MESSAGE_MENU = XgUtils.generateId()
        private val TOGGLE_IOS_BUTTON_PLACEMENT = XgUtils.generateId()
        private val TOGGLE_IOS_INPUT_APPEARANCE = XgUtils.generateId()
        private val TOGGLE_COMPACT_INPUT_SIZE = XgUtils.generateId()
        private val TOGGLE_COMMANDS_NEAR_STICKERS = XgUtils.generateId()
        private val BUTTON_ACTION_BUTTON_STYLE = XgUtils.generateId()
        private val BUTTON_MESSAGE_MENU_TRIGGER = XgUtils.generateId()
        private val TOGGLE_MESSAGE_MENU_SWIPE = XgUtils.generateId()
        private val MESSAGE_MENU_TRIGGERS = intArrayOf(
            R.string.XgMessageMenuTriggerTap,
            R.string.XgMessageMenuTriggerLongPress,
            R.string.XgMessageMenuTriggerBoth,
        )

        @JvmField
        val PAGE = SearchRegistry.Page(
            slug = "ios-style",
            titleRes = R.string.XgIosSettings,
            iconRes = R.drawable.msg_newphone,
            factory = ::IosStyleSettingsActivity,
            entries = listOf(
                SearchRegistry.Entry("ios-profile-open", R.string.XgIosProfile, BUTTON_IOS_PROFILE),
                SearchRegistry.Entry("liquid-glass-angle", R.string.XgLiquidGlassAngle, SLIDER_GLASS_ANGLE),
                SearchRegistry.Entry("liquid-glass-intensity", R.string.XgLiquidGlassIntensity, SLIDER_GLASS_INTENSITY),
                SearchRegistry.Entry("liquid-glass-tint", R.string.XgLiquidGlassTint, SLIDER_GLASS_TINT),
                SearchRegistry.Entry("liquid-glass-blur", R.string.XgLiquidGlassBlur, SLIDER_GLASS_BLUR),
                SearchRegistry.Entry("disable-glass-glare", R.string.XgGlassGlare, BUTTON_GLASS_GLARE),
                SearchRegistry.Entry("liquid-glass-reset", R.string.XgLiquidGlassReset, BUTTON_RESET_GLASS),
                // xgram: slugs kept verbatim from AppearanceSettingsActivity so old deeplinks keep resolving
                SearchRegistry.Entry("ios-chat-list", R.string.XgIosChatList, TOGGLE_IOS_CHAT_LIST),
                SearchRegistry.Entry("ios-message-menu", R.string.XgIosMessageMenu, TOGGLE_IOS_MESSAGE_MENU),
                SearchRegistry.Entry("ios-message-menu-trigger", R.string.XgMessageMenuTrigger, BUTTON_MESSAGE_MENU_TRIGGER),
                SearchRegistry.Entry("ios-message-menu-swipe", R.string.XgMessageMenuSwipe, TOGGLE_MESSAGE_MENU_SWIPE),
                SearchRegistry.Entry("ios-button-placement", R.string.XgIosButtonPlacement, TOGGLE_IOS_BUTTON_PLACEMENT),
                SearchRegistry.Entry("ios-input-appearance", R.string.XgIosInputAppearance, TOGGLE_IOS_INPUT_APPEARANCE),
                SearchRegistry.Entry("compact-input-size", R.string.XgCompactInputSize, TOGGLE_COMPACT_INPUT_SIZE),
                SearchRegistry.Entry("commands-near-stickers", R.string.XgCommandsNearStickers, TOGGLE_COMMANDS_NEAR_STICKERS),
                SearchRegistry.Entry("action-button-style", R.string.XgActionButtonStyle, BUTTON_ACTION_BUTTON_STYLE),
            ),
        )
    }
}
