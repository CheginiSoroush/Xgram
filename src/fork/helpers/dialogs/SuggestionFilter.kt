package com.xgram.helpers.dialogs

import com.xgram.XgConfig
import org.telegram.tlgen.*
import org.telegram.tgnet.TLRPC

object SuggestionFilter {
    private val hiddenByFlag: Map<String, XgConfig.BoolItem> = mapOf(
        "BIRTHDAY_SETUP" to XgConfig.HIDE_SUGGESTION_BIRTHDAY_SETUP,
        "BIRTHDAY_CONTACTS_TODAY" to XgConfig.HIDE_SUGGESTION_BIRTHDAY_CONTACTS,
        "VALIDATE_PASSWORD" to XgConfig.HIDE_SUGGESTION_PASSWORD,
        "SETUP_PASSWORD" to XgConfig.HIDE_SUGGESTION_PASSWORD,
        "VALIDATE_PHONE_NUMBER" to XgConfig.HIDE_SUGGESTION_PHONE,
        "PREMIUM_ANNUAL" to XgConfig.HIDE_SUGGESTION_PREMIUM,
        "PREMIUM_UPGRADE" to XgConfig.HIDE_SUGGESTION_PREMIUM,
        "PREMIUM_RESTORE" to XgConfig.HIDE_SUGGESTION_PREMIUM,
        "PREMIUM_CHRISTMAS" to XgConfig.HIDE_SUGGESTION_PREMIUM,
        "PREMIUM_GRACE" to XgConfig.HIDE_SUGGESTION_PREMIUM,
    )

    @JvmStatic
    fun filterPromoData(res: TLGen_help_PromoData_promoData) {
        res.pending_suggestions.removeAll { hiddenByFlag[it]?.value == true }
        if (XgConfig.HIDE_SUGGESTION_CUSTOM.value) {
            res.custom_pending_suggestion = null
        }
        // xgram: clearing peer prevents MessagesController from resolving promoDialogId into a pinned promo dialog
        if (res.proxy && XgConfig.HIDE_PROXY_SPONSOR_CHAT.value) {
            res.proxy = false
            res.peer = null
        }
        if (!res.proxy && XgConfig.HIDE_PSA_PROMO_CHAT.value) {
            res.peer = null
            res.psa_type = null
            res.psa_message = null
        }
    }
}
