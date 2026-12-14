package com.xgram.ui.settings

import android.os.Build
import android.view.View
import androidx.annotation.RequiresApi
import com.xgram.XgConfig
import com.xgram.SearchRegistry
import com.xgram.helpers.XgUtils
import com.xgram.helpers.dialogs.DialogsM3SectionsHelper
import com.xgram.helpers.theme.MonetHelper
import com.xgram.helpers.theme.MonetStyle
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.ui.Cells.NotificationsCheckCell
import org.telegram.ui.Cells.TextCheckCell
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter

class Material3SettingsActivity : SettingsPageActivity() {

    override fun getTitle(): CharSequence = LocaleController.getString(R.string.XgMaterial3)

    private val m3Group by lazy {
        ExpandableBoolGroup(
            LocaleController.getString(R.string.XgMaterial3),
            listOf(
                ExpandableBoolGroup.Option(R.string.XgMaterial3Switches, XgConfig.MATERIAL3_SWITCHES, TOGGLE_MATERIAL3_SWITCHES),
                ExpandableBoolGroup.Option(R.string.XgMaterial3Sliders, XgConfig.MATERIAL3_SLIDERS, TOGGLE_MATERIAL3_SLIDERS),
                ExpandableBoolGroup.Option(R.string.XgMaterial3Fabs, XgConfig.MATERIAL3_FABS, TOGGLE_MATERIAL3_FABS),
                ExpandableBoolGroup.Option(R.string.XgMaterial3Sections, XgConfig.M3_SECTIONS_STYLE, TOGGLE_M3_SECTIONS_STYLE),
                ExpandableBoolGroup.Option(R.string.XgMaterial3Avatars, XgConfig.MATERIAL3_AVATARS, TOGGLE_MATERIAL3_AVATARS),
                ExpandableBoolGroup.Option(R.string.XgMaterialProfileActions, XgConfig.MATERIAL_PROFILE_ACTIONS, TOGGLE_MATERIAL_PROFILE_ACTIONS),
                ExpandableBoolGroup.Option(R.string.XgMaterial3NavigationAnimation, XgConfig.M3_NAVIGATION_ANIMATION, TOGGLE_M3_NAVIGATION_ANIMATION),
                ExpandableBoolGroup.Option(R.string.XgMaterial3Player, XgConfig.MD3_PLAYER, TOGGLE_MD3_PLAYER),
            ),
            sectionId = SECTION_MATERIAL3,
        ).also { it.expanded = true }
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            items.add(
                UItem.asButton(
                    BUTTON_MONET_THEME,
                    LocaleController.getString(R.string.XgMonetTheme),
                    monetThemeModeLabel(MonetHelper.getThemeMode()),
                )
            )
            items.add(
                UItem.asButton(
                    BUTTON_MONET_STYLE,
                    LocaleController.getString(R.string.XgMonetStyle),
                    monetStyleLabel(XgConfig.MONET_STYLE.value),
                )
            )
            items.add(UItem.asShadow(null))
        }

        m3Group.addTo(items) { changed ->
            if (changed.any { it.id == TOGGLE_M3_SECTIONS_STYLE }) rebuildAll()
            invalidateVisibleRows()
            softRebuild()
            listView.adapter.update(true)
        }
        // xgram: online lyrics only apply to the MD3 player, so the toggle lives just under it
        if (XgConfig.MD3_PLAYER.value) {
            items.add(
                UItem.asCheck(
                    TOGGLE_MD3_ONLINE_LYRICS,
                    LocaleController.getString(R.string.XgOnlineLyrics),
                ).setChecked(XgConfig.MD3_PLAYER_ONLINE_LYRICS.value)
            )
            items.add(
                UItem.asButton(
                    BUTTON_MD3_CANVAS,
                    LocaleController.getString(R.string.XgMd3PlayerCanvas),
                    canvasModeLabel(),
                )
            )
            items.add(
                mkTwoLineCheckItem(
                    TOGGLE_MD3_RHYTHM,
                    R.string.XgMd3PlayerRhythm,
                    R.string.XgMd3PlayerRhythmInfo,
                    XgConfig.MD3_PLAYER_RHYTHM.value
                )
            )
        }
        if (XgConfig.M3_SECTIONS_STYLE.value) {
            items.add(
                UItem.asCheck(
                    TOGGLE_M3_HEADERS_IN_CARD,
                    LocaleController.getString(R.string.XgMaterial3HeadersInCard),
                ).setChecked(XgConfig.M3_HEADERS_IN_CARD.value)
            )
        }
        items.add(UItem.asShadow(null))
        items.add(UItem.asHeader(LocaleController.getString(R.string.XgDialogsSections)))
        items.add(
            UItem.asCheck(
                TOGGLE_DIALOGS_SECTIONS,
                LocaleController.getString(R.string.XgDialogsSectionsCards),
            ).setChecked(XgConfig.DIALOGS_M3_SECTIONS.value)
        )
        if (XgConfig.DIALOGS_M3_SECTIONS.value) {
            items.add(
                UItem.asButton(
                    BUTTON_DIALOGS_MARGIN,
                    LocaleController.getString(R.string.XgDialogsSectionsMargin),
                    LocaleController.getString(
                        when (XgConfig.DIALOGS_M3_MARGIN.value) {
                            0 -> R.string.XgDialogsSectionsMarginNone
                            2 -> R.string.XgDialogsSectionsMarginLarge
                            else -> R.string.XgDialogsSectionsMarginMedium
                        }
                    ),
                )
            )
            items.add(
                mkTwoLineCheckItem(
                    TOGGLE_DIALOGS_SEPARATE_PINNED,
                    R.string.XgDialogsSectionsSeparatePinned,
                    R.string.XgDialogsSectionsSeparatePinnedInfo,
                    XgConfig.DIALOGS_M3_SEPARATE_PINNED.value
                )
            )
        }
        items.add(
            UItem.asCheck(
                TOGGLE_FORUM_SECTIONS,
                LocaleController.getString(R.string.XgForumSectionsCards),
            ).setChecked(XgConfig.FORUM_M3_SECTIONS.value)
        )
        items.add(UItem.asShadow(null))
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        if (m3Group.handleClick(item, view) { changed ->
            when (changed?.id) {
                TOGGLE_MATERIAL3_SWITCHES -> invalidateVisibleRows()
                TOGGLE_M3_SECTIONS_STYLE -> rebuildAll()
                TOGGLE_MATERIAL_PROFILE_ACTIONS -> if (XgConfig.MATERIAL_PROFILE_ACTIONS.value) XgConfig.IOS_PROFILE_ROUND_ACTIONS.value = false
            }
            if (changed?.id in setOf(TOGGLE_MATERIAL3_SWITCHES, TOGGLE_MATERIAL3_FABS, TOGGLE_M3_SECTIONS_STYLE, TOGGLE_MATERIAL_PROFILE_ACTIONS, TOGGLE_MD3_PLAYER)) {
                softRebuild()
            }
            listView.adapter.update(true)
        }) return

        when (item.id) {
            TOGGLE_DIALOGS_SECTIONS -> {
                (view as? TextCheckCell)?.isChecked = XgConfig.DIALOGS_M3_SECTIONS.toggle()
                DialogsM3SectionsHelper.refresh()
                softRebuild()
                listView.adapter.update(true)
            }

            BUTTON_DIALOGS_MARGIN -> RadioItemOptions.show(
                this, view,
                listOf(
                    LocaleController.getString(R.string.XgDialogsSectionsMarginNone),
                    LocaleController.getString(R.string.XgDialogsSectionsMarginMedium),
                    LocaleController.getString(R.string.XgDialogsSectionsMarginLarge),
                ),
                XgConfig.DIALOGS_M3_MARGIN.value,
            ) { which ->
                XgConfig.DIALOGS_M3_MARGIN.value = which
                DialogsM3SectionsHelper.refresh()
                softRebuild()
                listView.adapter.update(true)
            }

            TOGGLE_DIALOGS_SEPARATE_PINNED -> {
                (view as? NotificationsCheckCell)?.isChecked = XgConfig.DIALOGS_M3_SEPARATE_PINNED.toggle()
                DialogsM3SectionsHelper.refresh()
            }

            TOGGLE_FORUM_SECTIONS -> (view as? TextCheckCell)?.isChecked = XgConfig.FORUM_M3_SECTIONS.toggle()

            TOGGLE_MD3_ONLINE_LYRICS -> (view as? TextCheckCell)?.isChecked = XgConfig.MD3_PLAYER_ONLINE_LYRICS.toggle()

            TOGGLE_MD3_RHYTHM -> (view as? NotificationsCheckCell)?.isChecked = XgConfig.MD3_PLAYER_RHYTHM.toggle()

            BUTTON_MD3_CANVAS -> RadioItemOptions.show(
                this, view,
                listOf(
                    LocaleController.getString(R.string.XgMd3PlayerCanvasOff),
                    LocaleController.getString(R.string.XgMd3PlayerCanvasSoft),
                    LocaleController.getString(R.string.XgMd3PlayerCanvasMesh),
                ),
                XgConfig.MD3_PLAYER_CANVAS.value,
            ) { which ->
                XgConfig.MD3_PLAYER_CANVAS.value = which
                listView.adapter.update(true)
            }

            TOGGLE_M3_HEADERS_IN_CARD -> {
                val new = XgConfig.M3_HEADERS_IN_CARD.toggle()
                (view as? TextCheckCell)?.isChecked = new
                invalidateVisibleRows()
                softRebuild()
                listView.adapter.update(true)
            }

            BUTTON_MONET_THEME -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val context = context ?: return
                showDialog(
                    RadioDialogBuilder(context, getResourceProvider())
                        .setTitle(LocaleController.getString(R.string.XgMonetTheme))
                        .setItems(
                            arrayOf(
                                LocaleController.getString(R.string.XgMonetThemeDisabled),
                                LocaleController.getString(R.string.XgMonetThemeLight),
                                LocaleController.getString(R.string.XgMonetThemeDark),
                                LocaleController.getString(R.string.XgMonetThemeAmoled),
                                LocaleController.getString(R.string.XgMonetThemeAuto),
                                LocaleController.getString(R.string.XgMonetThemeAutoAmoled),
                            ),
                            MonetHelper.getThemeMode().ordinal,
                        ) { _, which ->
                            MonetHelper.setThemeMode(MonetHelper.ThemeMode.entries[which])
                            listView.adapter.update(true)
                        }.create()
                )
            }

            BUTTON_MONET_STYLE -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                RadioItemOptions.show(
                    this, view,
                    listOf(
                        LocaleController.getString(R.string.XgMonetStyleClassic),
                        LocaleController.getString(R.string.XgMonetStyleMaterial3),
                    ),
                    XgConfig.MONET_STYLE.value,
                ) { which ->
                    XgConfig.MONET_STYLE.value = which
                    MonetHelper.onStyleChanged()
                    listView.adapter.update(true)
                }
            }
        }
    }

    companion object {
        private val BUTTON_MONET_THEME = XgUtils.generateId()
        private val BUTTON_MONET_STYLE = XgUtils.generateId()
        private val SECTION_MATERIAL3 = XgUtils.generateId()
        private val TOGGLE_MATERIAL3_SWITCHES = XgUtils.generateId()
        private val TOGGLE_MATERIAL3_SLIDERS = XgUtils.generateId()
        private val TOGGLE_MATERIAL3_FABS = XgUtils.generateId()
        private val TOGGLE_M3_SECTIONS_STYLE = XgUtils.generateId()
        private val TOGGLE_M3_HEADERS_IN_CARD = XgUtils.generateId()
        private val TOGGLE_FORUM_SECTIONS = XgUtils.generateId()
        private val TOGGLE_DIALOGS_SECTIONS = XgUtils.generateId()
        private val BUTTON_DIALOGS_MARGIN = XgUtils.generateId()
        private val TOGGLE_DIALOGS_SEPARATE_PINNED = XgUtils.generateId()
        private val TOGGLE_MATERIAL3_AVATARS = XgUtils.generateId()
        private val TOGGLE_MATERIAL_PROFILE_ACTIONS = XgUtils.generateId()
        private val TOGGLE_M3_NAVIGATION_ANIMATION = XgUtils.generateId()
        private val TOGGLE_MD3_PLAYER = XgUtils.generateId()
        private val TOGGLE_MD3_ONLINE_LYRICS = XgUtils.generateId()
        private val BUTTON_MD3_CANVAS = XgUtils.generateId()
        private val TOGGLE_MD3_RHYTHM = XgUtils.generateId()

        private fun canvasModeLabel(): String = LocaleController.getString(
            when (XgConfig.MD3_PLAYER_CANVAS.value) {
                1 -> R.string.XgMd3PlayerCanvasSoft
                2 -> R.string.XgMd3PlayerCanvasMesh
                else -> R.string.XgMd3PlayerCanvasOff
            }
        )

        @RequiresApi(Build.VERSION_CODES.S)
        private fun monetThemeModeLabel(mode: MonetHelper.ThemeMode): String = when (mode) {
            MonetHelper.ThemeMode.LIGHT -> LocaleController.getString(R.string.XgMonetThemeLight)
            MonetHelper.ThemeMode.DARK -> LocaleController.getString(R.string.XgMonetThemeDark)
            MonetHelper.ThemeMode.AMOLED -> LocaleController.getString(R.string.XgMonetThemeAmoled)
            MonetHelper.ThemeMode.AUTO -> LocaleController.getString(R.string.XgMonetThemeAuto)
            MonetHelper.ThemeMode.AUTO_AMOLED -> LocaleController.getString(R.string.XgMonetThemeAutoAmoled)
            else -> LocaleController.getString(R.string.XgMonetThemeDisabled)
        }

        private fun monetStyleLabel(style: Int): String = LocaleController.getString(
            if (style == MonetStyle.MATERIAL3) R.string.XgMonetStyleMaterial3 else R.string.XgMonetStyleClassic
        )

        @JvmField
        val PAGE = SearchRegistry.Page(
            slug = "material3",
            titleRes = R.string.XgMaterial3,
            iconRes = R.drawable.xgram_grid,
            factory = ::Material3SettingsActivity,
            entries = listOf(
                SearchRegistry.Entry("dialogs-m3-margin", R.string.XgDialogsSectionsMargin, BUTTON_DIALOGS_MARGIN,
                    visible = { XgConfig.DIALOGS_M3_SECTIONS.value },
                ),
                SearchRegistry.Entry("dialogs-m3-separate-pinned", R.string.XgDialogsSectionsSeparatePinned, TOGGLE_DIALOGS_SEPARATE_PINNED,
                    visible = { XgConfig.DIALOGS_M3_SECTIONS.value },
                ),
                SearchRegistry.Entry("md3-player", R.string.XgMaterial3Player, TOGGLE_MD3_PLAYER),
                SearchRegistry.Entry("md3-player-online-lyrics", R.string.XgOnlineLyrics, TOGGLE_MD3_ONLINE_LYRICS,
                    visible = { XgConfig.MD3_PLAYER.value },
                ),
                SearchRegistry.Entry("md3-player-canvas", R.string.XgMd3PlayerCanvas, BUTTON_MD3_CANVAS,
                    visible = { XgConfig.MD3_PLAYER.value },
                ),
                SearchRegistry.Entry("md3-player-rhythm", R.string.XgMd3PlayerRhythm, TOGGLE_MD3_RHYTHM,
                    visible = { XgConfig.MD3_PLAYER.value },
                ),
                // xgram: slugs kept verbatim from AppearanceSettingsActivity so old deeplinks keep resolving
                SearchRegistry.Entry("monet-theme", R.string.XgMonetTheme, BUTTON_MONET_THEME),
                SearchRegistry.Entry("monet-style", R.string.XgMonetStyle, BUTTON_MONET_STYLE),
                SearchRegistry.Entry("material3-switches", R.string.XgMaterial3Switches, TOGGLE_MATERIAL3_SWITCHES),
                SearchRegistry.Entry("material3-sliders", R.string.XgMaterial3Sliders, TOGGLE_MATERIAL3_SLIDERS),
                SearchRegistry.Entry("material3-fabs", R.string.XgMaterial3Fabs, TOGGLE_MATERIAL3_FABS),
                SearchRegistry.Entry("material3-sections", R.string.XgMaterial3Sections, TOGGLE_M3_SECTIONS_STYLE),
                SearchRegistry.Entry("material3-headers-in-card", R.string.XgMaterial3HeadersInCard, TOGGLE_M3_HEADERS_IN_CARD),
                SearchRegistry.Entry("forum-m3-sections", R.string.XgForumSectionsCards, TOGGLE_FORUM_SECTIONS),
                SearchRegistry.Entry("dialogs-m3-sections", R.string.XgDialogsSectionsCards, TOGGLE_DIALOGS_SECTIONS),
                SearchRegistry.Entry("material3-avatars", R.string.XgMaterial3Avatars, TOGGLE_MATERIAL3_AVATARS),
                SearchRegistry.Entry("material-profile-actions", R.string.XgMaterialProfileActions, TOGGLE_MATERIAL_PROFILE_ACTIONS),
                SearchRegistry.Entry("material3-navigation-animation", R.string.XgMaterial3NavigationAnimation, TOGGLE_M3_NAVIGATION_ANIMATION),
            ),
        )
    }
}
