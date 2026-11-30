package com.xgram.ui.settings

import android.view.View
import com.xgram.XgConfig
import com.xgram.SearchRegistry
import com.xgram.helpers.XgUtils
import com.xgram.helpers.translate.TranslateHelper
import com.xgram.helpers.translate.engine.XgramTranslate
import org.telegram.messenger.LocaleController
import org.telegram.messenger.MessagesController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import org.telegram.ui.Cells.NotificationsCheckCell
import org.telegram.ui.Cells.TextCheckCell
import org.telegram.ui.Components.TranslateAlert2
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import org.telegram.ui.RestrictedLanguagesSelectActivity

class TranslatorSettingsActivity : SettingsPageActivity() {
    override fun getTitle(): CharSequence = LocaleController.getString(R.string.XgTranslator)

    private val translateController get() = MessagesController.getInstance(currentAccount).translateController

    override fun onResume() {
        super.onResume()
        listView?.adapter?.update(true)
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        items.add(UItem.asHeader(LocaleController.getString(R.string.XgTranslation)))
        items.add(
            UItem.asCheck(
                TOGGLE_SHOW_TRANSLATE_BUTTON,
                LocaleController.getString(R.string.ShowTranslateButton),
            ).setChecked(translateController.isContextTranslateEnabled)
        )
        items.add(
            UItem.asCheck(
                TOGGLE_SHOW_TRANSLATE_CHAT_BUTTON,
                LocaleController.getString(R.string.ShowTranslateChatButton),
            ).setChecked(translateController.isChatTranslateEnabled)
        )
        items.add(mkTwoLineCheckItem(TOGGLE_AUTO_TRANSLATE_ALL, R.string.XgAutoTranslateAll, R.string.XgAutoTranslateAllInfo, XgConfig.AUTO_TRANSLATE_ALL.value))
        items.add(mkTwoLineCheckItem(TOGGLE_TRANSLATE_OUTGOING, R.string.XgTranslateOutgoing, R.string.XgTranslateOutgoingInfo, XgConfig.TRANSLATE_OUTGOING.value))
        items.add(mkTwoLineCheckItem(TOGGLE_INSTANT_TRANSLATE_BANNER, R.string.XgInstantTranslateBanner, R.string.XgInstantTranslateBannerInfo, XgConfig.INSTANT_TRANSLATE_BANNER.value))
        items.add(UItem.asShadow(null))

        items.add(UItem.asHeader(LocaleController.getString(R.string.XgTranslateSectionSending)))
        items.add(mkTwoLineCheckItem(TOGGLE_INPUT_TRANSLATE, R.string.XgInputTranslate, R.string.XgInputTranslateInfo, XgConfig.INPUT_TRANSLATE.value))
        items.add(mkTwoLineCheckItem(TOGGLE_TRANSLATE_IN_SEND_PREVIEW, R.string.XgTranslateInSendPreview, R.string.XgTranslateInSendPreviewInfo, XgConfig.TRANSLATE_IN_SEND_PREVIEW.value))
        items.add(mkTwoLineCheckItem(TOGGLE_TRANSLATE_ON_SEND, R.string.XgTranslateOnSend, R.string.XgTranslateOnSendInfo, XgConfig.TRANSLATE_ON_SEND.value))
        items.add(UItem.asShadow(null))

        items.add(UItem.asHeader(LocaleController.getString(R.string.XgLanguages)))
        items.add(
            UItem.asButton(
                BUTTON_TARGET_LANG,
                R.drawable.xgram_translation_target,
                LocaleController.getString(R.string.XgTranslationTarget),
                targetLangLabel(),
            )
        )
        items.add(
            UItem.asButton(
                BUTTON_OUTGOING_LANG,
                R.drawable.xgram_translation_outgoing,
                LocaleController.getString(R.string.XgTranslationTargetOutgoing),
                outgoingLangLabel(),
            )
        )
        items.add(
            UItem.asButton(
                BUTTON_DO_NOT_TRANSLATE,
                R.drawable.xgram_translation_exclude,
                LocaleController.getString(R.string.DoNotTranslate),
                doNotTranslateLabel(),
            )
        )
        items.add(mkTwoLineCheckItem(TOGGLE_AUTO_DETECT_LANG, R.string.XgTranslateAutoDetectLang, R.string.XgTranslateAutoDetectLangInfo, XgConfig.TRANSLATE_AUTO_DETECT_LANG.value))
        items.add(mkTwoLineCheckItem(TOGGLE_FORCE_TRANSLATE, R.string.XgForceTranslate, R.string.XgForceTranslateInfo, XgConfig.FORCE_TRANSLATE.value))
        items.add(mkTwoLineCheckItem(TOGGLE_IGNORE_TRANSLATIONS_DISABLED, R.string.XgIgnoreTranslationsDisabled, R.string.XgIgnoreTranslationsDisabledInfo, XgConfig.IGNORE_TRANSLATIONS_DISABLED.value))
        items.add(UItem.asShadow(null))

        items.add(UItem.asHeader(LocaleController.getString(R.string.XgTranslateSectionDisplay)))
        items.add(check(TOGGLE_IN_PLACE_TRANSLATION, R.string.XgInPlaceTranslation, XgConfig.IN_PLACE_TRANSLATION))
        if (XgConfig.IN_PLACE_TRANSLATION.value) {
            items.add(check(TOGGLE_TRANSLATE_WEB_PREVIEWS, R.string.XgTranslateWebPreviews, XgConfig.TRANSLATE_WEB_PREVIEWS))
            items.add(check(TOGGLE_KEEP_ORIGINAL, R.string.XgKeepOriginalAfterTranslation, XgConfig.KEEP_ORIGINAL_AFTER_TRANSLATION))
        }
        items.add(UItem.asShadow(null))

        items.add(UItem.asHeader(LocaleController.getString(R.string.XgTranslateSectionEngine)))
        items.add(
            UItem.asButton(
                BUTTON_PROVIDER,
                R.drawable.xgram_translation_provider,
                LocaleController.getString(R.string.XgTranslateProvider),
                XgramTranslate.currentProviderName()
            )
        )
        items.add(mkTwoLineCheckItem(TOGGLE_TRANSLATE_AUTO_FALLBACK, R.string.XgTranslateAutoFallback, R.string.XgTranslateAutoFallbackInfo, XgConfig.TRANSLATE_AUTO_FALLBACK.value))
        items.add(mkTwoLineCheckItem(TOGGLE_TRANSLATE_NEW_GOOGLE, R.string.XgTranslateNewGoogle, R.string.XgTranslateNewGoogleInfo, XgConfig.TRANSLATE_NEW_GOOGLE.value))
        items.add(UItem.asShadow(LocaleController.getString(R.string.XgTranslateProviderInfo)))
    }

    private fun check(id: Int, textRes: Int, item: XgConfig.BoolItem): UItem =
        UItem.asCheck(id, LocaleController.getString(textRes)).setChecked(item.value)

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        // xgram: rebuild list on click because UItem.itemEquals ignores checked state
        BOOL_TOGGLES[item.id]?.let { config ->
            val new = config.toggle()
            (view as? TextCheckCell)?.isChecked = new
            (view as? NotificationsCheckCell)?.isChecked = new
            if (item.id == TOGGLE_KEEP_ORIGINAL) {
                // xgram: updateInterfaces forces drawn message bubbles to reload merged translated bodies
                NotificationCenter.getInstance(currentAccount)
                    .postNotificationName(NotificationCenter.updateInterfaces, 0)
            }
            listView?.adapter?.update(true)
            return
        }
        when (item.id) {
            BUTTON_PROVIDER -> presentFragment(TranslateProviderSettingsActivity())

            TOGGLE_SHOW_TRANSLATE_BUTTON -> {
                val new = !translateController.isContextTranslateEnabled
                translateController.isContextTranslateEnabled = new
                (view as? TextCheckCell)?.isChecked = new
                NotificationCenter.getInstance(currentAccount)
                    .postNotificationName(NotificationCenter.updateSearchSettings)
            }

            TOGGLE_SHOW_TRANSLATE_CHAT_BUTTON -> {
                val new = !translateController.isChatTranslateEnabled
                translateController.isChatTranslateEnabled = new
                (view as? TextCheckCell)?.isChecked = new
                NotificationCenter.getInstance(currentAccount)
                    .postNotificationName(NotificationCenter.updateSearchSettings)
            }

            BUTTON_DO_NOT_TRANSLATE -> presentFragment(RestrictedLanguagesSelectActivity())

            BUTTON_TARGET_LANG -> presentFragment(TranslationTargetActivity())

            BUTTON_OUTGOING_LANG -> presentFragment(TranslationTargetActivity(outgoing = true))
        }
    }

    private fun targetLangLabel(): String {
        val code = TranslateHelper.resolveTargetLanguage()
        if (code.isEmpty()) return LocaleController.getString(R.string.XgTranslationTargetFollowApp)
        return TranslateAlert2.languageName(code)?.let { TranslateAlert2.capitalFirst(it) } ?: code.uppercase()
    }

    private fun outgoingLangLabel(): String {
        val code = XgConfig.INPUT_TRANSLATE_LANGUAGE.value
        if (code.isEmpty()) return LocaleController.getString(R.string.XgTranslationTargetSameAsIncoming)
        return TranslateAlert2.languageName(code)?.let { TranslateAlert2.capitalFirst(it) } ?: code.uppercase()
    }

    private fun doNotTranslateLabel(): String {
        val langs = RestrictedLanguagesSelectActivity.getRestrictedLanguages()
        if (langs.isEmpty()) return LocaleController.getString(R.string.None)
        if (langs.size > 2) return LocaleController.formatPluralString("Languages", langs.size)
        return langs.joinToString(", ") {
            TranslateAlert2.languageName(it)?.let { name -> TranslateAlert2.capitalFirst(name) } ?: it.uppercase()
        }
    }

    companion object {
        private val BUTTON_PROVIDER = XgUtils.generateId()
        private val TOGGLE_AUTO_TRANSLATE_ALL = XgUtils.generateId()
        private val TOGGLE_FORCE_TRANSLATE = XgUtils.generateId()
        private val TOGGLE_TRANSLATE_OUTGOING = XgUtils.generateId()
        private val TOGGLE_INPUT_TRANSLATE = XgUtils.generateId()
        private val TOGGLE_TRANSLATE_ON_SEND = XgUtils.generateId()
        private val TOGGLE_TRANSLATE_IN_SEND_PREVIEW = XgUtils.generateId()
        private val TOGGLE_IN_PLACE_TRANSLATION = XgUtils.generateId()
        private val TOGGLE_TRANSLATE_WEB_PREVIEWS = XgUtils.generateId()
        private val TOGGLE_KEEP_ORIGINAL = XgUtils.generateId()
        private val TOGGLE_AUTO_DETECT_LANG = XgUtils.generateId()
        private val TOGGLE_INSTANT_TRANSLATE_BANNER = XgUtils.generateId()
        private val TOGGLE_IGNORE_TRANSLATIONS_DISABLED = XgUtils.generateId()
        private val TOGGLE_TRANSLATE_AUTO_FALLBACK = XgUtils.generateId()
        private val TOGGLE_TRANSLATE_NEW_GOOGLE = XgUtils.generateId()
        private val TOGGLE_SHOW_TRANSLATE_BUTTON = XgUtils.generateId()
        private val TOGGLE_SHOW_TRANSLATE_CHAT_BUTTON = XgUtils.generateId()
        private val BUTTON_DO_NOT_TRANSLATE = XgUtils.generateId()
        private val BUTTON_TARGET_LANG = XgUtils.generateId()
        private val BUTTON_OUTGOING_LANG = XgUtils.generateId()

        private val BOOL_TOGGLES: Map<Int, XgConfig.BoolItem> = mapOf(
            TOGGLE_AUTO_TRANSLATE_ALL to XgConfig.AUTO_TRANSLATE_ALL,
            TOGGLE_FORCE_TRANSLATE to XgConfig.FORCE_TRANSLATE,
            TOGGLE_TRANSLATE_OUTGOING to XgConfig.TRANSLATE_OUTGOING,
            TOGGLE_INPUT_TRANSLATE to XgConfig.INPUT_TRANSLATE,
            TOGGLE_TRANSLATE_ON_SEND to XgConfig.TRANSLATE_ON_SEND,
            TOGGLE_TRANSLATE_IN_SEND_PREVIEW to XgConfig.TRANSLATE_IN_SEND_PREVIEW,
            TOGGLE_IN_PLACE_TRANSLATION to XgConfig.IN_PLACE_TRANSLATION,
            TOGGLE_TRANSLATE_WEB_PREVIEWS to XgConfig.TRANSLATE_WEB_PREVIEWS,
            TOGGLE_KEEP_ORIGINAL to XgConfig.KEEP_ORIGINAL_AFTER_TRANSLATION,
            TOGGLE_AUTO_DETECT_LANG to XgConfig.TRANSLATE_AUTO_DETECT_LANG,
            TOGGLE_INSTANT_TRANSLATE_BANNER to XgConfig.INSTANT_TRANSLATE_BANNER,
            TOGGLE_IGNORE_TRANSLATIONS_DISABLED to XgConfig.IGNORE_TRANSLATIONS_DISABLED,
            TOGGLE_TRANSLATE_AUTO_FALLBACK to XgConfig.TRANSLATE_AUTO_FALLBACK,
            TOGGLE_TRANSLATE_NEW_GOOGLE to XgConfig.TRANSLATE_NEW_GOOGLE,
        )

        @JvmField val PAGE = SearchRegistry.Page(
            slug = "translator",
            titleRes = R.string.XgTranslator,
            iconRes = R.drawable.xgram_translator,
            factory = ::TranslatorSettingsActivity,
            entries = listOf(
                SearchRegistry.Entry("translate-provider", R.string.XgTranslateProvider, BUTTON_PROVIDER),
                SearchRegistry.Entry("auto-translate-all", R.string.XgAutoTranslateAll, TOGGLE_AUTO_TRANSLATE_ALL),
                SearchRegistry.Entry("force-translate", R.string.XgForceTranslate, TOGGLE_FORCE_TRANSLATE),
                SearchRegistry.Entry("translate-outgoing", R.string.XgTranslateOutgoing, TOGGLE_TRANSLATE_OUTGOING),
                SearchRegistry.Entry("input-translate", R.string.XgInputTranslate, TOGGLE_INPUT_TRANSLATE),
                SearchRegistry.Entry("translate-on-send", R.string.XgTranslateOnSend, TOGGLE_TRANSLATE_ON_SEND),
                SearchRegistry.Entry("translate-in-send-preview", R.string.XgTranslateInSendPreview, TOGGLE_TRANSLATE_IN_SEND_PREVIEW),
                SearchRegistry.Entry("show-translate-button", R.string.ShowTranslateButton, TOGGLE_SHOW_TRANSLATE_BUTTON),
                SearchRegistry.Entry("show-translate-chat-button", R.string.ShowTranslateChatButton, TOGGLE_SHOW_TRANSLATE_CHAT_BUTTON),
                SearchRegistry.Entry("translation-target", R.string.XgTranslationTarget, BUTTON_TARGET_LANG),
                SearchRegistry.Entry("translation-target-outgoing", R.string.XgTranslationTargetOutgoing, BUTTON_OUTGOING_LANG),
                SearchRegistry.Entry("do-not-translate", R.string.DoNotTranslate, BUTTON_DO_NOT_TRANSLATE),
                SearchRegistry.Entry("in-place-translation", R.string.XgInPlaceTranslation, TOGGLE_IN_PLACE_TRANSLATION),
                SearchRegistry.Entry("translate-web-previews", R.string.XgTranslateWebPreviews, TOGGLE_TRANSLATE_WEB_PREVIEWS),
                SearchRegistry.Entry("keep-original-after-translation", R.string.XgKeepOriginalAfterTranslation, TOGGLE_KEEP_ORIGINAL),
                SearchRegistry.Entry("translate-auto-detect-lang", R.string.XgTranslateAutoDetectLang, TOGGLE_AUTO_DETECT_LANG),
                SearchRegistry.Entry("instant-translate-banner", R.string.XgInstantTranslateBanner, TOGGLE_INSTANT_TRANSLATE_BANNER),
                SearchRegistry.Entry("ignore-translations-disabled", R.string.XgIgnoreTranslationsDisabled, TOGGLE_IGNORE_TRANSLATIONS_DISABLED),
                SearchRegistry.Entry("translate-auto-fallback", R.string.XgTranslateAutoFallback, TOGGLE_TRANSLATE_AUTO_FALLBACK),
                SearchRegistry.Entry("translate-new-google", R.string.XgTranslateNewGoogle, TOGGLE_TRANSLATE_NEW_GOOGLE),
            ),
        )
    }
}
