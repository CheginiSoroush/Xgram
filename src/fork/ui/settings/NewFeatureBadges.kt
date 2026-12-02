package com.xgram.ui.settings

object NewFeatureBadges {
    // xgram: settings added in the current release cycle, keep in sync with the draft changelog (see changelog skill)
    private val SLUGS = setOf(
        "feed-channels",
        "hide-profile-stories-tab",
        "chat-list-avatar-percent",
        "voice-enhance",
        "bottom-tabs-open",
        "settings-web-links",
        "ios-profile-open",
        "ios-message-menu-trigger",
        "ios-message-menu-swipe",
        "auto-forward-rules",
        "v2ray-servers",
        "proxy-subscriptions",
    )

    val active: Boolean get() = SLUGS.isNotEmpty()

    fun isNew(slug: String): Boolean = slug in SLUGS
}
