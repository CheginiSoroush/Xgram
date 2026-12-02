package com.xgram.ui.settings

object NewFeatureBadges {
    // xgram: settings added in the current release cycle, keep in sync with the draft changelog (see changelog skill)
    private val SLUGS = setOf(
        "proxy-subscriptions",
    )

    val active: Boolean get() = SLUGS.isNotEmpty()

    fun isNew(slug: String): Boolean = slug in SLUGS
}
