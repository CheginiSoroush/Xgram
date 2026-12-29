package com.xgram

import android.content.Intent
import com.xgram.helpers.security.ParanoiaHelper
import com.xgram.helpers.security.PasscodeHelper
import com.xgram.ui.settings.AdditionalSettingsActivity
import com.xgram.ui.settings.AnalysisActivity
import com.xgram.ui.settings.AiEditorSettingsActivity
import com.xgram.ui.settings.AiSettingsActivity
import com.xgram.ui.settings.AiSummarySettingsActivity
import com.xgram.ui.settings.AiVoiceSettingsActivity
import com.xgram.ui.settings.AntiDeletionSettingsActivity
import com.xgram.ui.settings.BackupSettingsActivity
import com.xgram.ui.settings.CacheManagementSettingsActivity
import com.xgram.ui.settings.CameraSoundSettingsActivity
import com.xgram.ui.settings.Schemas
import com.xgram.ui.settings.ChatHeaderSettingsActivity
import com.xgram.helpers.feed.FeedHelper
import com.xgram.ui.settings.FeedExcludedChannelsSettingsActivity
import com.xgram.ui.settings.GhostModeSettingsActivity
import com.xgram.ui.settings.XgSettingsActivity
import com.xgram.ui.settings.IosProfileSettingsActivity
import com.xgram.ui.settings.IosStyleSettingsActivity
import com.xgram.ui.settings.Material3SettingsActivity
import com.xgram.ui.settings.MessageDesignSettingsActivity
import com.xgram.ui.settings.DrawerMenuOrderActivity
import com.xgram.ui.settings.PillStackSettingsActivity
import com.xgram.ui.settings.ParanoiaActivity
import com.xgram.ui.settings.RegexFilterSettingsActivity
import com.xgram.ui.settings.SettingsPageActivity
import com.xgram.ui.settings.TranslatorSettingsActivity
import com.xgram.ui.settings.WeatherLocationActivity
import com.xgram.ui.settings.fonts.FontStackActivity
import com.xgram.ui.settings.fonts.FontsSettingsActivity
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.LaunchActivity
import org.telegram.ui.ProfileActivity
import java.lang.ref.WeakReference

object SearchRegistry {
    // xgram: aliases are retired slugs that still resolve to this target, so old tg://xgramSettings links keep working
    data class Entry(
        val slug: String,
        val titleRes: Int = 0,
        val itemId: Int = -1,
        val aliases: List<String> = emptyList(),
        val visible: (() -> Boolean)? = null,
    )

    data class Page(
        val slug: String,
        val titleRes: Int,
        val iconRes: Int,
        val factory: () -> SettingsPageActivity,
        val entries: List<Entry> = emptyList(),
        val aliases: List<String> = emptyList(),
        val autoCollect: Boolean = true,
    )

    private val pages: List<Page> by lazy {
        listOf(
            AdditionalSettingsActivity.PAGE,
            // xgram: in-app Analysis screen — the self-check the diagnostics pipeline sends,
            // rendered live; slug "analysis" is reserved here (the about page links to it)
            AnalysisActivity.PAGE,
            com.xgram.ui.spoof.DeviceSpoofSettingsActivity.PAGE,
            CacheManagementSettingsActivity.PAGE,
            XgSettingsActivity.PAGE,
            Schemas.APPEARANCE.page,
            ChatHeaderSettingsActivity.PAGE,
            IosStyleSettingsActivity.PAGE,
            IosProfileSettingsActivity.PAGE,
            Material3SettingsActivity.PAGE,
            MessageDesignSettingsActivity.PAGE,
            DrawerMenuOrderActivity.PAGE,
            FontsSettingsActivity.PAGE,
            FontStackActivity.PAGE,
            Schemas.DIALOGS.page,
            Schemas.BOTTOM_TABS.page,
            Schemas.CHATS.page,
            Schemas.MEDIA.page,
            Schemas.PRIVACY.page,
            Schemas.RESTRICTED.page,
            Schemas.NETWORK.page,
            Schemas.PROXY.page,
            Schemas.PROFILE.page,
            Schemas.HOME.page,
            Schemas.SYSTEM.page,
            CameraSoundSettingsActivity.PAGE,
            AiSettingsActivity.PAGE,
            AiVoiceSettingsActivity.PAGE,
            AiEditorSettingsActivity.PAGE,
            AiSummarySettingsActivity.PAGE,
            Schemas.ANNOYANCES.page,
            GhostModeSettingsActivity.PAGE,
            PillStackSettingsActivity.PAGE,
            WeatherLocationActivity.PAGE,
            AntiDeletionSettingsActivity.PAGE,
            RegexFilterSettingsActivity.PAGE,
            TranslatorSettingsActivity.PAGE,
            ParanoiaActivity.PAGE,
            BackupSettingsActivity.PAGE,
            FeedExcludedChannelsSettingsActivity.PAGE,
        )
    }

    private data class Target(val page: Page, val entry: Entry?)

    private val targetBySlug: Map<String, Target> by lazy {
        buildMap {
            for (page in pages) {
                fun add(slug: String, target: Target) {
                    require(slug.isNotBlank()) { "SearchRegistry: empty slug for '${page.slug}'" }
                    require(put(slug, target) == null) { "SearchRegistry: duplicate slug '$slug'" }
                }
                add(page.slug, Target(page, null))
                for (alias in page.aliases) add(alias, Target(page, null))
                for (entry in page.entries) {
                    add(entry.slug, Target(page, entry))
                    for (alias in entry.aliases) add(alias, Target(page, entry))
                }
            }
        }
    }

    fun verifySlugs() {
        targetBySlug
    }

    private val slugByItemId: Map<Int, String> by lazy {
        buildMap {
            for (page in pages) for (entry in page.entries) {
                if (entry.itemId != -1) putIfAbsent(entry.itemId, entry.slug)
            }
        }
    }

    // xgram: collected (auto-discovered) targets, populated lazily during settings search.
    // ConcurrentHashMap: search-array building may run off-main (the maps are read back from the
    // copy-link flow), and a plain HashMap race is cheap insurance away. putIfAbsent gives a
    // deterministic first-page-wins mapping for cross-page id collisions.
    private val collectedTargets: MutableMap<String, Target> = java.util.concurrent.ConcurrentHashMap()
    private val collectedItemIdToSlug: MutableMap<Int, String> = java.util.concurrent.ConcurrentHashMap()

    fun deepLinkForItemId(itemId: Int): String? =
        (slugByItemId[itemId] ?: collectedItemIdToSlug[itemId])?.let { linkFor(it) }

    private fun linkFor(slug: String): String =
        if (XgConfig.SETTINGS_WEB_LINKS.value) "https://t.me/xgramSettings/$slug" else "tg://xgramSettings/$slug"

    private val builtResults = ArrayList<WeakReference<ProfileActivity.SearchAdapter.SearchResult>>()

    // xgram: open settings screens keep their search results, so rewrite the links when the toggle changes
    fun refreshLinks() {
        for (ref in builtResults) {
            val result = ref.get() ?: continue
            result.link = linkFor(result.link.substringAfter("xgramSettings/"))
        }
    }

    @JvmStatic
    fun extendSearchArray(
        stock: Array<ProfileActivity.SearchAdapter.SearchResult>,
        f: BaseFragment,
    ): Array<ProfileActivity.SearchAdapter.SearchResult> {
        if (ParanoiaHelper.shouldHideSettings()) return stock
        val extra = ArrayList<ProfileActivity.SearchAdapter.SearchResult>()
        for (page in pages) {
            if (page === FeedExcludedChannelsSettingsActivity.PAGE && !FeedHelper.isEnabled()) continue
            val pageTitle = LocaleController.getString(page.titleRes)
            val parent = "${LocaleController.getString(R.string.XgSettings)} → $pageTitle"
            extra.add(
                ProfileActivity.SearchAdapter.SearchResult(
                    guidFor(page.slug),
                    pageTitle,
                    LocaleController.getString(R.string.XgSettings),
                    page.iconRes,
                ) { f.presentFragment(page.factory()) }.withLink(linkFor(page.slug))
            )
            for (entry in page.entries) {
                if (entry.visible?.invoke() == false) continue
                extra.add(
                    ProfileActivity.SearchAdapter.SearchResult(
                        guidFor(entry.slug),
                        LocaleController.getString(entry.titleRes),
                        parent,
                        page.iconRes,
                    ) {
                        f.presentFragment(page.factory().withHighlight(entry.itemId))
                    }.withLink(linkFor(entry.slug))
                )
            }
            if (page.autoCollect) {
                val collected = try {
                    page.factory().collectSearchEntries()
                } catch (t: Throwable) {
                    emptyList<UItem>()
                }
                val seenIds = page.entries.mapTo(HashSet()) { it.itemId }
                for (item in collected) {
                    val id = item.id
                    if (id <= 0 || id in seenIds) continue
                    val text = item.text?.toString()?.trim().orEmpty()
                    if (text.isEmpty()) continue
                    val slug = "${page.slug}--$id"
                    if (targetBySlug.containsKey(slug)) continue
                    seenIds.add(id)
                    val synthetic = Entry(slug, itemId = id)
                    collectedTargets.putIfAbsent(slug, Target(page, synthetic))
                    collectedItemIdToSlug.putIfAbsent(id, slug)
                    extra.add(
                        ProfileActivity.SearchAdapter.SearchResult(
                            guidFor(slug),
                            text,
                            parent,
                            page.iconRes,
                        ) {
                            f.presentFragment(page.factory().withHighlight(id))
                        }.withLink(linkFor(slug))
                    )
                }
            }
        }
        builtResults.removeAll { it.get() == null }
        extra.mapTo(builtResults) { WeakReference(it) }
        return stock + extra.toTypedArray()
    }

    @JvmStatic
    fun tryHandleDeepLink(activity: LaunchActivity, intent: Intent?): Boolean {
        if (ParanoiaHelper.shouldHideSettings()) return false
        val uri = intent?.data ?: return false
        val web = uri.scheme == "https" || uri.scheme == "http"
        if (!web && uri.scheme != "tg") return false
        // xgram: match host and legacy {xg,xgram} segments case-insensitively while preserving trailing slug
        val segs = when {
            web -> {
                if (uri.host != "t.me" && uri.host != "telegram.me") return false
                val path = uri.pathSegments
                if (!path.firstOrNull().equals("xgramSettings", ignoreCase = true)) return false
                // xgram: a bare number is a post of the @xgramSettings channel, leave it to telegram
                path.drop(1).takeIf { it.lastOrNull()?.all(Char::isDigit) == false } ?: return false
            }

            uri.host.equals("xgramSettings", ignoreCase = true) || uri.host.equals("settings", ignoreCase = true) -> uri.pathSegments
            uri.host == null -> uri.schemeSpecificPart?.removePrefix("//")?.let { ssp ->
                when {
                    ssp.startsWith("xgramSettings/", ignoreCase = true) -> ssp.substring("xgramSettings/".length).split('/')
                    ssp.startsWith("settings/", ignoreCase = true) -> ssp.substring("settings/".length).split('/')
                    else -> null
                }
            } ?: return false

            else -> return false
        }
        when (segs.size) {
            1 -> {}
            2 -> if (!segs[0].equals("xg", ignoreCase = true) && !segs[0].equals("xgram", ignoreCase = true)) return false
            else -> return false
        }
        val target = targetBySlug[segs.last()] ?: collectedTargets[segs.last()]
        // xgram: the passcode link is refused while the app is locked, stock keeps it and replays it after unlock
        if (target == null && segs.last() == PasscodeHelper.getSettingsKey()) return false
        if (target == null || target.entry?.visible?.invoke() == false) {
            BulletinFactory.global().createSimpleBulletin(R.raw.info, LocaleController.getString(R.string.XgSettingNotFound)).show()
            return true
        }
        val fragment = target.page.factory()
        target.entry?.let { fragment.withHighlight(it.itemId) }
        activity.actionBarLayout.presentFragment(fragment)
        return true
    }

    // xgram: set high bit to avoid collision with stock guid range (<1000)
    private fun guidFor(slug: String): Int = 0x10000000 or (slug.hashCode() and 0x00FFFFFF)
}
