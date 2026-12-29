package com.xgram.helpers

import com.xgram.XgConfig
import com.xgram.helpers.archive.ArchiveQuota
import com.xgram.helpers.archive.ArchiveScope
import com.xgram.helpers.ai.AiProviderStore
import com.xgram.helpers.cloud.CloudSettingsHelper
import com.xgram.helpers.download.BatchDownloadQueue
import com.xgram.helpers.push.UnifiedPushHelper
// #if PLUGINS
import com.xgram.helpers.plugins.PluginCrashLog
import com.xgram.helpers.plugins.PluginManager
// #endif
import com.xgram.helpers.security.PasscodeHelper
import com.xgram.helpers.update.UpdateHelper
import org.telegram.messenger.BuildVars
import org.telegram.messenger.SharedConfig
import org.telegram.messenger.UserConfig
import org.telegram.utils.proxy.ProxySettings

/**
 * xgram: the "app sections" probe for the diagnostic report — every functional domain of the
 * fork reports its live runtime state in one line, and every domain is listed in the output
 * even when it sits at its defaults. The manifest at the bottom of the report is the coverage
 * proof: if a domain can be named from src/fork helpers, it appears here by construction.
 * Stateful domains also emit their own findings ([!]/[i]) so the analysis block interprets
 * app-side state too: proxy/bypass consistency, cloud-sync preconditions, batch-download
 * health, push delivery (UnifiedPush) and an update APK in flight.
 *
 * Privacy bar, same as DiagnosticSnapshot/LogRedactor:
 * - proxy addresses and ports are connection metadata, never username/password/secret;
 * - AI providers are counted and named, never their keys or endpoint URLs;
 * - plugin entries carry id/version/enabled/failed flags, never plugin source text;
 * - string config values are never printed here (the dedicated config dump handles lengths);
 * - every provider is wrapped in runCatching by the caller — a section probe must never crash
 *   the report, so a failing domain degrades to "state unavailable" instead of vanishing.
 *
 * Coverage map (src/fork/helpers subpackage -> domain):
 *   account(s) accounts | ai | archive | badges | calls | chat | cloud | dialogs | download
 *   feed | font | icons | inline | login | maps | media | menu | pillstack | player | plugins
 *   profile | proxy | push | restrictions | search | security | spoof | text | theme
 *   translate | update | vibration | wallet  — plus the top-level helpers, bucketed below.
 */
object AppSections {

    private const val MANIFEST_NOTE =
        "manifest: every fork domain is listed above — stateful ones report live values, " +
            "flag-driven ones report customized toggles or 'default'"

    /** domain -> key prefixes used to bucket the XgConfig registry into sections */
    private val FLAG_DOMAINS: List<Pair<String, List<String>>> = listOf(
        "accounts" to listOf("account"),
        "ai" to listOf("ai_", "vosk"),
        "archive" to listOf("archive"),
        "badges" to listOf("badge"),
        "calls" to listOf("call"),
        "chat" to listOf("chat", "message", "msg"),
        "cloud" to listOf("cloud"),
        "dialogs" to listOf("dialog", "drawer", "folder"),
        "download" to listOf("download", "batch"),
        "feed" to listOf("feed"),
        "font" to listOf("font"),
        "icons" to listOf("icon"),
        "inline" to listOf("inline"),
        "login" to listOf("login", "signin", "bot_autostart", "test_server"),
        "maps" to listOf("map"),
        "media" to listOf("media", "sticker", "photo"),
        "menu" to listOf("menu"),
        "pillstack" to listOf("pill"),
        "player" to listOf("player"),
        "plugins" to listOf("plugin"),
        "profile" to listOf("profile"),
        "proxy" to listOf("proxy", "anticensor", "v2ray", "free_proxies"),
        "push" to listOf("push", "notif"),
        "restrictions" to listOf("restrict", "block"),
        "search" to listOf("search"),
        "security" to listOf("passcode", "biometric", "panic", "secret"),
        "spoof" to listOf("spoof", "device"),
        "text" to listOf("text", "emoji"),
        "theme" to listOf("theme", "monet"),
        "translate" to listOf("translate"),
        "update" to listOf("update"),
        "vibration" to listOf("vibr", "haptic"),
        "wallet" to listOf("wallet"),
        "feedback" to listOf("feedback"),
    )

    fun build(findings: MutableList<String>? = null): String = buildString {
        append("### app sections — وضعیت بخش‌های برنامه\n```text\n")
        append(liveProxyLine(findings)).append('\n')
        append(livePluginsLine(findings)).append('\n')
        append(liveAiLine()).append('\n')
        append(liveArchiveLine()).append('\n')
        append(liveCloudLine(findings)).append('\n')
        append(liveDownloadLine(findings)).append('\n')
        append(liveSecurityLine()).append('\n')
        append(liveAccountsLine()).append('\n')
        append(liveUpdateLine(findings)).append('\n')
        append(livePushLine(findings)).append('\n')
        append(flagDomainLines())
        append(MANIFEST_NOTE).append('\n')
        append("```\n")
    }

    // ---- stateful domains ---------------------------------------------------------------

    private fun liveProxyLine(findings: MutableList<String>? = null): String = try {
        val parts = mutableListOf<String>()
        val enabled = SharedConfig.isProxyEnabled()
        val saved = SharedConfig.proxyList.size
        parts.add(if (enabled) "enabled" else "off")
        parts.add("saved=$saved")
        // xgram: a proxy that cannot route is the #1 "no messages" cause — flag impossible states
        if (enabled && saved == 0) {
            findings?.add("[!] پروکسی روشن است ولی هیچ پروکسی‌ای ذخیره نشده — اتصال‌ها راهی برای عبور ندارند")
        }
        runCatching {
            val p = SharedConfig.currentProxy
            if (p != null) {
                val s = p.settings
                // xgram: address:port + type only — never username/password/secret
                val typeName = when {
                    s.type == ProxySettings.Type.MTPROTO -> "mtproto"
                    s.type == ProxySettings.Type.SOCKS5 -> "socks5"
                    else -> s.type.toString()
                }
                parts.add("current=" + s.address.orEmpty() + ":" + s.port + "(" + typeName + ")")
            }
        }
        val tunnel = runCatching { com.xgram.helpers.proxy.CensorshipHelper.isTunnelActive() }.getOrDefault(false)
        runCatching {
            parts.add("tunnel=${if (tunnel) "on:${com.xgram.helpers.proxy.CensorshipHelper.tunnelPort()}" else "off"}")
        }
        val v2ray = runCatching { com.xgram.helpers.proxy.V2RayHelper.isActive() }.getOrDefault(false)
        runCatching {
            parts.add("v2ray=${if (v2ray) "on:${com.xgram.helpers.proxy.V2RayHelper.port()}" else "off"}")
        }
        if (tunnel && v2ray) {
            findings?.add("[i] تونل و V2Ray هر دو روشن‌اند — ممکن است این دو مسیر با هم تداخل کنند")
        }
        runCatching {
            parts.add("free=" + bool(XgConfig.FREE_PROXIES.value))
        }
        runCatching {
            parts.add("subs=" + bool(XgConfig.PROXY_SUBSCRIPTIONS.value))
        }
        val feeds = runCatching {
            XgConfig.PROXY_SUB_FEEDS.value.split('\n', ',', ';').count { it.isNotBlank() }
        }.getOrDefault(0)
        parts.add("feeds=$feeds")
        if (XgConfig.PROXY_SUBSCRIPTIONS.value && feeds == 0) {
            findings?.add("[i] اشتراک پروکسی روشن است ولی آدرسی برایش تنظیم نشده — هیچ‌چیز به‌روز نمی‌شود")
        }
        runCatching {
            parts.add("rot=" + bool(XgConfig.PROXY_AGGRESSIVE_ROTATION.value))
        }
        if (XgConfig.PROXY_AGGRESSIVE_ROTATION.value && saved < 2) {
            findings?.add("[i] چرخش خودکار پروکسی روشن است ولی فقط $saved پروکسی ذخیره شده — چیزی برای چرخیدن ندارد")
        }
        "proxy   : " + parts.joinToString(" ")
    } catch (t: Throwable) {
        "proxy   : state unavailable (${t.javaClass.simpleName})"
    }

    private fun livePluginsLine(findings: MutableList<String>? = null): String {
        // #if PLUGINS
        return try {
            val parts = mutableListOf<String>()
            val list = PluginManager.plugins()
            parts.add("installed=${list.size}")
            val enabled = list.count { it.enabled }
            val running = list.count { it.running }
            val failed = list.count { it.failure != null }
            if (list.isNotEmpty()) parts.add("enabled=$enabled running=$running failed=$failed")
            // xgram: findings ride along for the analysis block — plugin ids themselves stay on
            // the plugins line above, never in the finding text
            if (failed > 0) findings?.add("[!] $failed پلاگین در بارگذاری ناکام مانده — جزئیات در سطر پلاگین‌ها بالاتر")
            val detail = list.take(12).joinToString(" ") { p ->
                runCatching {
                    val id = p.manifest.id ?: p.id
                    val ver = p.manifest.version ?: "?"
                    buildString {
                        append(id).append('@').append(ver)
                        append(if (p.enabled) "" else ":off")
                        if (p.running) append(":run")
                        p.failure?.let { append(":FAIL(").append(it.at.name).append(')') }
                    }
                }.getOrDefault("<plugin-state-unreadable>")
            }
            if (detail.isNotEmpty()) parts.add(detail)
            if (PluginManager.safeMode) {
                parts.add("SAFE_MODE=${PluginManager.safeModeReason?.name ?: "on"}")
                findings?.add("[!] برنامه در حالت ایمنی پلاگین‌ها است (${PluginManager.safeModeReason?.name ?: "unknown"}) — همهٔ پلاگین‌ها موقتاً متوقف‌اند")
            }
            runCatching {
                val crashText = PluginCrashLog.text()
                parts.add("crashlog=" + (if (crashText.isNotBlank()) "yes" else "no"))
                if (crashText.isNotBlank()) findings?.add("[i] لاگ خرابی پلاگین‌ها مطلب دارد — آخرش همراه گزارش ارسال می‌شود")
            }
            "plugins : " + parts.joinToString(" ")
        } catch (t: Throwable) {
            "plugins : state unavailable (${t.javaClass.simpleName})"
        }
        // #else
        return "plugins : disabled in this build"
        // #endif
    }

    private fun liveAiLine(): String = try {
        val parts = mutableListOf<String>()
        runCatching {
            val providers = AiProviderStore.all()
            parts.add("providers=${providers.size}")
            // xgram: user-facing labels only — never url/key/accountId
            val names = providers.map { it.name }.filter { it.isNotBlank() }.distinct()
            if (names.isNotEmpty()) parts.add("[" + names.joinToString(", ") + "]")
        }
        runCatching {
            parts.add("chat=${providerLabel(XgConfig.AI_CHAT_ACTIVE_PROVIDER.value)}")
        }
        runCatching {
            parts.add("transcribe=${providerLabel(XgConfig.AI_TRANSCRIBE_PROVIDER.value)}")
        }
        "ai      : " + parts.joinToString(" ")
    } catch (t: Throwable) {
        "ai      : state unavailable (${t.javaClass.simpleName})"
    }

    private fun providerLabel(kind: Int): String = when (kind) {
        XgConfig.TRANSCRIBE_PROVIDER_GROQ -> "groq"
        XgConfig.TRANSCRIBE_PROVIDER_GEMINI -> "gemini"
        XgConfig.TRANSCRIBE_PROVIDER_OPENAI -> "openai"
        XgConfig.TRANSCRIBE_PROVIDER_CF -> "cloudflare"
        XgConfig.TRANSCRIBE_PROVIDER_CUSTOM -> "custom"
        XgConfig.AI_PROVIDER_OPENROUTER -> "openrouter"
        else -> "kind=$kind"
    }

    private fun liveArchiveLine(): String = try {
        val parts = mutableListOf<String>()
        runCatching {
            val (mode, count) = ArchiveScope.summary(ArchiveScope.Kind.DELETED)
            parts.add("deleted=" + scopeLabel(mode, count))
        }
        runCatching {
            val (mode, count) = ArchiveScope.summary(ArchiveScope.Kind.EDITED)
            parts.add("edited=" + scopeLabel(mode, count))
        }
        runCatching {
            parts.add("quota=${ArchiveQuota.limitBytes() / (1024L * 1024L * 1024L)}GB")
        }
        "archive : " + parts.joinToString(" ")
    } catch (t: Throwable) {
        "archive : state unavailable (${t.javaClass.simpleName})"
    }

    private fun scopeLabel(mode: Int, count: Int): String = when (mode) {
        ArchiveScope.MODE_ONLY -> "only:$count"
        else -> "all(excl $count)"
    }

    private fun liveCloudLine(findings: MutableList<String>? = null): String = try {
        val parts = mutableListOf<String>()
        val auto = XgConfig.CLOUD_SYNC_AUTO.value
        val accountSet = XgConfig.CLOUD_SYNC_ACCOUNT_ID.value != 0L
        parts.add("auto=" + bool(auto))
        parts.add("account=" + (if (accountSet) "configured" else "default"))
        val restoring = CloudSettingsHelper.restoring
        parts.add("restoring=" + bool(restoring))
        if (auto && !accountSet) {
            findings?.add("[!] هم‌گامی ابری خودکار روشن است ولی حسابی برایش تنظیم نشده — هم‌گامی نمی‌تواند اجرا شود")
        }
        if (restoring) {
            findings?.add("[i] بازگردانی ابری در جریان است — تا تمام شود بعضی تنظیمات ناقص به نظر می‌رسند")
        }
        "cloud   : " + parts.joinToString(" ")
    } catch (t: Throwable) {
        "cloud   : state unavailable (${t.javaClass.simpleName})"
    }

    private fun liveDownloadLine(findings: MutableList<String>? = null): String = try {
        val counts = BatchDownloadQueue.diagnosticCounts()
        if (counts.failed > 0) {
            findings?.add("[i] در صف دانلود دسته‌ای ${counts.failed} مورد ناکام مانده — جزئیات در سطر دانلود بالاتر")
        }
        if (counts.paused) {
            findings?.add("[i] صف دانلود دسته‌ای مکث کرده است — تا ادامه بدهید، منتظر می‌ماند")
        }
        if (counts.pending > 0 || counts.downloading > 0) {
            findings?.add("[i] دانلود دسته‌ای در جریان است: ${counts.pending} در نوبت، ${counts.downloading} در حال دانلود")
        }
        "download: " + BatchDownloadQueue.diagnosticState()
    } catch (t: Throwable) {
        "download: state unavailable (${t.javaClass.simpleName})"
    }

    private fun liveSecurityLine(): String = try {
        val parts = mutableListOf<String>()
        val active = (0 until UserConfig.MAX_ACCOUNT_COUNT).filter { UserConfig.getInstance(it).isClientActivated }
        val withPass = active.filter { PasscodeHelper.hasPasscodeForAccount(it) }
        parts.add(
            if (withPass.isEmpty()) "passcode=none"
            else "passcode=acc" + withPass.joinToString(",")
        )
        parts.add("panic=" + bool(PasscodeHelper.hasPasscodeForAccount(PasscodeHelper.PANIC_ACCOUNT)))
        if (active.isNotEmpty()) {
            val denied = active.filterNot { PasscodeHelper.isAccountAllowPanic(it) }
            if (denied.isNotEmpty()) parts.add("panic-denied=acc" + denied.joinToString(","))
        }
        "security: " + parts.joinToString(" ")
    } catch (t: Throwable) {
        "security: state unavailable (${t.javaClass.simpleName})"
    }

    private fun liveAccountsLine(): String = try {
        val active = (0 until UserConfig.MAX_ACCOUNT_COUNT).count { UserConfig.getInstance(it).isClientActivated }
        "accounts: active=$active"
    } catch (t: Throwable) {
        "accounts: state unavailable (${t.javaClass.simpleName})"
    }

    private fun liveUpdateLine(findings: MutableList<String>? = null): String = try {
        val parts = mutableListOf<String>()
        if (BuildVars.isBetaApp()) parts.add("beta=yes") else parts.add("beta=no")
        runCatching {
            UpdateHelper.commitSha?.let { parts.add("commit=" + it.take(8)) }
        }
        runCatching {
            if (UpdateHelper.isDownloading()) {
                val pct = UpdateHelper.getDownloadProgress()?.let { (it * 100).toInt() }
                parts.add("downloading=" + (pct?.toString() ?: "yes"))
                findings?.add("[i] همین حالا نسخهٔ جدید برنامه در حال دانلود است")
            }
        }
        "update  : " + parts.joinToString(" ")
    } catch (t: Throwable) {
        "update  : state unavailable (${t.javaClass.simpleName})"
    }

    // xgram: push delivery is the fork's most environment-sensitive path — report the transport
    // setup and flag impossible states (enabled without a distributor app or selection)
    private fun livePushLine(findings: MutableList<String>? = null): String = try {
        val parts = mutableListOf<String>()
        runCatching {
            parts.add("fg_service=" + bool(XgConfig.FOREGROUND_PUSH_SERVICE.value))
        }
        runCatching {
            val up = UnifiedPushHelper.isEnabled()
            parts.add("unified_push=" + bool(up))
            if (up) {
                // xgram: distributor package names are device metadata — never gateway urls/tokens
                val distributors = UnifiedPushHelper.distributors()
                parts.add("distributors=" + distributors.size)
                val current = UnifiedPushHelper.currentDistributor()
                parts.add("current=" + (current?.takeIf { it.isNotBlank() } ?: "<none>"))
                if (distributors.isEmpty()) {
                    findings?.add("[!] دریافت زندهٔ پیام (UnifiedPush) روشن است ولی برنامهٔ توزیع‌کننده‌ای نصب نیست — پیام‌های زنده نمی‌رسند")
                } else if (current.isNullOrBlank()) {
                    findings?.add("[!] دریافت زندهٔ پیام (UnifiedPush) روشن است ولی توزیع‌کننده‌ای انتخاب نشده — باید در تنظیمات push یکی انتخاب شود")
                }
            }
        }
        "push    : " + parts.joinToString(" ")
    } catch (t: Throwable) {
        "push    : state unavailable (${t.javaClass.simpleName})"
    }

    // ---- flag-driven domains ------------------------------------------------------------

    /**
     * One line per flag-driven domain, in [FLAG_DOMAINS] order, then a catch-all bucket so no
     * registered XgConfig item can escape the manifest. A domain with zero customized toggles
     * still prints "default" — the section list must stay complete even on a virgin install.
     */
    private fun flagDomainLines(): String {
        val buckets = LinkedHashMap<String, MutableList<XgConfig.Item<*>>>()
        FLAG_DOMAINS.forEach { (domain, _) -> buckets[domain] = mutableListOf() }
        val other = mutableListOf<XgConfig.Item<*>>()
        runCatching {
            for (item in XgConfig.items) {
                val key = item.key
                val domain = FLAG_DOMAINS.firstOrNull { (_, prefixes) ->
                    prefixes.any { prefix -> key.startsWith(prefix) || key.contains(prefix) }
                }?.first
                if (domain == null) other.add(item) else buckets.getValue(domain).add(item)
            }
        }
        return buildString {
            for ((domain, items) in buckets) {
                append(domain.padEnd(10)).append(": ").append(domainState(items)).append('\n')
            }
            if (other.isNotEmpty()) {
                append("other".padEnd(10)).append(": ").append(domainState(other)).append('\n')
            }
        }
    }

    private fun domainState(items: List<XgConfig.Item<*>>): String = try {
        val customized = items.filter { item ->
            runCatching { item.value != item.default }.getOrDefault(false)
        }
        if (customized.isEmpty()) {
            "default"
        } else {
            customized.joinToString(" ") { item ->
                runCatching {
                    when (val v = item.value) {
                        // xgram: raw strings/sets never print here — the config dump owns lengths
                        is String -> item.key + "=<" + v.length + "ch>"
                        is Set<*> -> item.key + "=<" + v.size + " entries>"
                        else -> item.key + "=" + v
                    }
                }.getOrDefault(item.key + "=<unreadable>")
            }
        }
    } catch (t: Throwable) {
        "state unavailable (${t.javaClass.simpleName})"
    }

    private fun bool(value: Boolean): String = if (value) "on" else "off"
}
