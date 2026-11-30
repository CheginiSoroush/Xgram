package com.xgram.ui.settings

import android.view.View
import com.xgram.XgConfig
import com.xgram.SearchRegistry
import com.xgram.helpers.XgUtils
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter

class IosProfileSettingsActivity : SettingsPageActivity() {

    override fun getTitle(): CharSequence = LocaleController.getString(R.string.XgIosProfile)

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        items.add(UItem.asHeader(LocaleController.getString(R.string.XgIosProfileBackdrop)))
        items.add(
            mkTwoLineCheckItem(
                TOGGLE_AVATAR_BACKDROP,
                R.string.XgIosProfileAvatarBackdrop,
                R.string.XgIosProfileAvatarBackdropInfo,
                XgConfig.IOS_PROFILE_AVATAR_BACKDROP.value,
            )
        )
        if (XgConfig.IOS_PROFILE_AVATAR_BACKDROP.value) {
            items.add(
                UItem.asButton(
                    BUTTON_PALETTE,
                    LocaleController.getString(R.string.XgIosProfilePalette),
                    LocaleController.getString(PALETTES[XgConfig.IOS_PROFILE_PALETTE.value.coerceIn(PALETTES.indices)]),
                )
            )
        }
        items.add(
            mkTwoLineCheckItem(
                TOGGLE_TINTED_CARDS,
                R.string.XgIosProfileTintedCards,
                R.string.XgIosProfileTintedCardsInfo,
                XgConfig.IOS_PROFILE_TINTED_CARDS.value,
            )
        )
        items.add(UItem.asShadow(LocaleController.getString(R.string.XgIosProfileBackdropFooter)))

        items.add(UItem.asHeader(LocaleController.getString(R.string.XgIosProfileActions)))
        items.add(
            mkTwoLineCheckItem(
                TOGGLE_ROUND_ACTIONS,
                R.string.XgIosProfileRoundActions,
                R.string.XgIosProfileRoundActionsInfo,
                XgConfig.IOS_PROFILE_ROUND_ACTIONS.value,
            )
        )
        if (XgConfig.IOS_PROFILE_ROUND_ACTIONS.value) {
            items.add(
                mkTwoLineCheckItem(
                    TOGGLE_LOWERCASE_LABELS,
                    R.string.XgIosProfileLowercaseLabels,
                    R.string.XgIosProfileLowercaseLabelsInfo,
                    XgConfig.IOS_PROFILE_LOWERCASE_LABELS.value,
                )
            )
        }
        items.add(UItem.asShadow(LocaleController.getString(R.string.XgIosProfileActionsFooter)))

        items.add(UItem.asHeader(LocaleController.getString(R.string.XgIosProfileMusic)))
        items.add(
            mkTwoLineCheckItem(
                TOGGLE_MUSIC_REACT,
                R.string.XgIosProfileMusicReact,
                R.string.XgIosProfileMusicReactInfo,
                XgConfig.IOS_PROFILE_MUSIC_REACT.value,
            )
        )
        if (XgConfig.IOS_PROFILE_MUSIC_REACT.value) {
            items.add(
                mkTwoLineCheckItem(
                    TOGGLE_AVATAR_PULSE,
                    R.string.XgIosProfileAvatarPulse,
                    R.string.XgIosProfileAvatarPulseInfo,
                    XgConfig.IOS_PROFILE_AVATAR_PULSE.value,
                )
            )
        }
        items.add(UItem.asShadow(LocaleController.getString(R.string.XgIosProfileMusicFooter)))

        items.add(UItem.asHeader(LocaleController.getString(R.string.XgIosProfileGifts)))
        items.add(
            mkTwoLineCheckItem(
                TOGGLE_GIFT_BUBBLES,
                R.string.XgIosProfileGiftBubbles,
                R.string.XgIosProfileGiftBubblesInfo,
                XgConfig.IOS_PROFILE_GIFT_BUBBLES.value,
            )
        )
        items.add(UItem.asShadow(LocaleController.getString(R.string.XgIosProfileGiftsFooter)))
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        when (item.id) {
            TOGGLE_AVATAR_BACKDROP -> {
                setCellChecked(view, XgConfig.IOS_PROFILE_AVATAR_BACKDROP.toggle())
                listView.adapter.update(true)
            }

            TOGGLE_ROUND_ACTIONS -> {
                val on = XgConfig.IOS_PROFILE_ROUND_ACTIONS.toggle()
                if (on) XgConfig.MATERIAL_PROFILE_ACTIONS.value = false
                setCellChecked(view, on)
                listView.adapter.update(true)
            }

            TOGGLE_LOWERCASE_LABELS -> setCellChecked(view, XgConfig.IOS_PROFILE_LOWERCASE_LABELS.toggle())

            TOGGLE_TINTED_CARDS -> setCellChecked(view, XgConfig.IOS_PROFILE_TINTED_CARDS.toggle())

            TOGGLE_MUSIC_REACT -> {
                setCellChecked(view, XgConfig.IOS_PROFILE_MUSIC_REACT.toggle())
                listView.adapter.update(true)
            }

            TOGGLE_AVATAR_PULSE -> setCellChecked(view, XgConfig.IOS_PROFILE_AVATAR_PULSE.toggle())

            TOGGLE_GIFT_BUBBLES -> setCellChecked(view, XgConfig.IOS_PROFILE_GIFT_BUBBLES.toggle())

            BUTTON_PALETTE -> {
                val ctx = context ?: return
                showDialog(
                    RadioDialogBuilder(ctx, getResourceProvider())
                        .setTitle(LocaleController.getString(R.string.XgIosProfilePalette))
                        .setItems(
                            PALETTES.map { RadioDialogBuilder.Item(LocaleController.getString(it)) },
                            XgConfig.IOS_PROFILE_PALETTE.value,
                        ) { _, which ->
                            if (XgConfig.IOS_PROFILE_PALETTE.value == which) return@setItems
                            XgConfig.IOS_PROFILE_PALETTE.value = which
                            listView.adapter.update(true)
                        }.create()
                )
            }
        }
    }

    companion object {
        private val TOGGLE_AVATAR_BACKDROP = XgUtils.generateId()
        private val BUTTON_PALETTE = XgUtils.generateId()
        private val TOGGLE_ROUND_ACTIONS = XgUtils.generateId()
        private val TOGGLE_LOWERCASE_LABELS = XgUtils.generateId()
        private val TOGGLE_TINTED_CARDS = XgUtils.generateId()
        private val TOGGLE_MUSIC_REACT = XgUtils.generateId()
        private val TOGGLE_AVATAR_PULSE = XgUtils.generateId()
        private val TOGGLE_GIFT_BUBBLES = XgUtils.generateId()

        private val PALETTES = intArrayOf(
            R.string.XgIosProfilePaletteAuto,
            R.string.XgIosProfilePaletteVivid,
            R.string.XgIosProfilePaletteDark,
            R.string.XgIosProfilePaletteMuted,
        )

        @JvmField
        val PAGE = SearchRegistry.Page(
            slug = "ios-profile",
            titleRes = R.string.XgIosProfile,
            iconRes = R.drawable.menu_profile_colors,
            factory = ::IosProfileSettingsActivity,
            entries = listOf(
                SearchRegistry.Entry("ios-profile-avatar-backdrop", R.string.XgIosProfileAvatarBackdrop, TOGGLE_AVATAR_BACKDROP),
                SearchRegistry.Entry("ios-profile-palette", R.string.XgIosProfilePalette, BUTTON_PALETTE),
                SearchRegistry.Entry("ios-profile-tinted-cards", R.string.XgIosProfileTintedCards, TOGGLE_TINTED_CARDS),
                SearchRegistry.Entry("ios-profile-round-actions", R.string.XgIosProfileRoundActions, TOGGLE_ROUND_ACTIONS),
                SearchRegistry.Entry("ios-profile-lowercase-labels", R.string.XgIosProfileLowercaseLabels, TOGGLE_LOWERCASE_LABELS),
                SearchRegistry.Entry("ios-profile-music-react", R.string.XgIosProfileMusicReact, TOGGLE_MUSIC_REACT),
                SearchRegistry.Entry("ios-profile-avatar-pulse", R.string.XgIosProfileAvatarPulse, TOGGLE_AVATAR_PULSE),
                SearchRegistry.Entry("ios-profile-gift-bubbles", R.string.XgIosProfileGiftBubbles, TOGGLE_GIFT_BUBBLES),
            ),
        )
    }
}
