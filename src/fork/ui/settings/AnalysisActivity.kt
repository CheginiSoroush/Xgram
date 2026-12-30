package com.xgram.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.graphics.Canvas
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.util.TypedValue
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.xgram.SearchRegistry
import com.xgram.XgConfig
import com.xgram.helpers.CacheStatsHelper
import com.xgram.helpers.DiagnosticSnapshot
import com.xgram.helpers.FeedbackReporter
import com.xgram.helpers.LogRedactor
import com.xgram.helpers.XgUtils
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.messenger.Utilities
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import org.telegram.ui.LaunchActivity
import org.telegram.ui.ProxyListActivity
import java.io.File

/**
 * xgram: the in-app Analysis screen — the app's own self-check, the same "zero to hundred"
 * snapshot the always-on diagnostics ship to the dev, rendered live on the device. The user
 * no longer has to guess what the report pipeline sees: everything is right here.
 *
 * One pass of DiagnosticSnapshot.buildUiSections + AppSections feeds it all:
 * - verdict: the config-customization stat plus the auto-analysis findings ([!] problems first,
 *   [i] notes, [ok] on a clean device);
 * - history & trends: every check is recorded on-device (last 10 kept) and compared with the
 *   previous one — metric deltas (RAM/storage/battery/FDs/network/exits movement), new and
 *   resolved problems — the same trend block the diagnostic report carries;
 * - app & device identity, memory & threads, storage, battery & thermal, network & connection;
 * - app sections: live state of every fork domain (proxy, plugins, ai, archive, cloud,
 *   download, security, accounts, update, push, plus every flag-driven domain);
 * - recent process exits, database health, debug artifacts (crash log / heap dump / file log /
 *   notification debug presence), the config snapshot, and crash & log tail when log files exist.
 *
 * Actions: refresh the snapshot, copy/share the report (redacted through LogRedactor exactly
 * like the text that leaves the device), and an explicit "send now" that posts the full
 * snapshot to the dev's GitHub issues outside the 6-hour auto window (FeedbackReporter).
 * Every finding the user can act on also gets a one-tap quick action row right under the
 * verdict/trend (clear app cache, delete crash & debug files, app battery settings, proxy
 * settings) — the analysis does not stop at telling what is wrong.
 *
 * Privacy: metadata about our own process only — never message content; the on-screen body is
 * what the report carries, and every section builder is total (runCatching), so this screen
 * can never crash the app while building. The snapshot runs on Utilities.globalQueue and
 * lands on the UI thread — the list shows a collecting row until the first pass is done.
 */
class AnalysisActivity : SettingsPageActivity() {

    override fun getTitle(): CharSequence = LocaleController.getString(R.string.XgAnalysis)

    private class State(
        val findingsText: String,
        val trendText: String,
        val planText: String,
        val sections: LinkedHashMap<String, String>,
        val lastReportMs: Long,
        val crashTail: String?,
        val logTail: String?,
        val actions: List<String>,
    )

    private var state: State? = null
    private var building = false

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        val ctx = context ?: return
        val st = state
        items.add(UItem.asShadow(null))
        if (st == null) {
            items.add(UItem.asCustom(textRow(ctx, LocaleController.getString(R.string.XgAnalysisBuilding))))
            return
        }
        items.add(UItem.asCustom(verdictRow(ctx, st)))
        // xgram: the trend card sits right under the verdict — after the "what is wrong now"
        // answer comes the "is it getting better or worse" one
        if (st.trendText.isNotBlank()) {
            items.add(UItem.asHeader(LocaleController.getString(R.string.XgAnalysisTrendTitle)))
            items.add(UItem.asCustom(textRow(ctx, st.trendText)))
        }
        // xgram: the action-plan card — one plain "what to do next" line per flagged finding,
        // the same block the full report carries under "action plan"
        if (st.planText.isNotBlank()) {
            items.add(UItem.asHeader(LocaleController.getString(R.string.XgAnalysisPlanTitle)))
            items.add(UItem.asCustom(textRow(ctx, st.planText)))
        }
        // xgram: the reaction block — every finding the user can act on gets a one-tap action
        // row right under the verdict/trend, instead of the analysis only telling what is wrong
        if (st.actions.isNotEmpty()) {
            items.add(UItem.asHeader(LocaleController.getString(R.string.XgAnalysisActionsTitle)))
            if (st.actions.contains("cache")) {
                items.add(UItem.asButton(ACTION_CLEAR_CACHE, R.drawable.msg_clear, LocaleController.getString(R.string.XgAnalysisActionClearCache)))
            }
            if (st.actions.contains("logs")) {
                items.add(UItem.asButton(ACTION_CLEAR_LOGS, R.drawable.msg_delete, LocaleController.getString(R.string.XgAnalysisActionClearLogs)))
            }
            if (st.actions.contains("battery")) {
                items.add(UItem.asButton(ACTION_BATTERY, R.drawable.xgram_battery_charging, LocaleController.getString(R.string.XgAnalysisActionBattery)))
            }
            if (st.actions.contains("proxy")) {
                items.add(UItem.asButton(ACTION_PROXY, R.drawable.proxy_on_solar, LocaleController.getString(R.string.XgAnalysisActionProxy)))
            }
            items.add(UItem.asShadow(null))
        }

        st.sections["device"]?.let {
            items.add(UItem.asHeader(LocaleController.getString(R.string.XgAnalysisSectionDevice)))
            items.add(UItem.asCustom(textRow(ctx, it)))
        }
        st.sections["memory"]?.let {
            items.add(UItem.asHeader(LocaleController.getString(R.string.XgAnalysisSectionMemory)))
            items.add(UItem.asCustom(textRow(ctx, it)))
        }
        st.sections["storage"]?.let {
            items.add(UItem.asHeader(LocaleController.getString(R.string.XgAnalysisSectionStorage)))
            items.add(UItem.asCustom(textRow(ctx, it)))
        }
        st.sections["battery"]?.let {
            items.add(UItem.asHeader(LocaleController.getString(R.string.XgAnalysisSectionBattery)))
            items.add(UItem.asCustom(textRow(ctx, it)))
        }
        st.sections["network"]?.let {
            items.add(UItem.asHeader(LocaleController.getString(R.string.XgAnalysisSectionNetwork)))
            items.add(UItem.asCustom(textRow(ctx, it)))
        }
        st.sections["apps"]?.let {
            items.add(UItem.asHeader(LocaleController.getString(R.string.XgAnalysisSectionApps)))
            items.add(UItem.asCustom(textRow(ctx, it)))
        }
        st.sections["exits"]?.let {
            items.add(UItem.asHeader(LocaleController.getString(R.string.XgAnalysisSectionExits)))
            items.add(UItem.asCustom(textRow(ctx, it)))
        }
        st.sections["db"]?.let {
            items.add(UItem.asHeader(LocaleController.getString(R.string.XgAnalysisSectionDatabase)))
            items.add(UItem.asCustom(textRow(ctx, it)))
        }
        st.sections["artifacts"]?.let {
            items.add(UItem.asHeader(LocaleController.getString(R.string.XgAnalysisSectionArtifacts)))
            items.add(UItem.asCustom(textRow(ctx, it)))
        }
        val logs = listOfNotNull(st.crashTail, st.logTail).joinToString("\n\n")
        if (logs.isNotBlank()) {
            items.add(UItem.asHeader(LocaleController.getString(R.string.XgAnalysisSectionLogs)))
            items.add(UItem.asCustom(textRow(ctx, logs)))
        }
        st.sections["config"]?.let {
            items.add(UItem.asHeader(LocaleController.getString(R.string.XgAnalysisSectionConfig)))
            items.add(UItem.asCustom(textRow(ctx, it)))
        }
        items.add(UItem.asShadow(null))
        items.add(UItem.asButton(BUTTON_REFRESH, R.drawable.msg_retry, LocaleController.getString(R.string.XgAnalysisRefresh)))
        items.add(UItem.asButton(BUTTON_COPY, R.drawable.msg_copy, LocaleController.getString(R.string.XgAnalysisCopy)))
        items.add(UItem.asButton(BUTTON_SHARE, R.drawable.msg_share, LocaleController.getString(R.string.XgAnalysisShare)))
        if (FeedbackReporter.configured()) {
            items.add(UItem.asButton(BUTTON_SEND, R.drawable.msg_send, LocaleController.getString(R.string.XgAnalysisSendNow)))
        }
        items.add(UItem.asCustom(noteRow(ctx, LocaleController.getString(R.string.XgAnalysisPrivacy))))
        items.add(UItem.asShadow(null))
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        when (item.id) {
            BUTTON_REFRESH -> rebuild()

            BUTTON_COPY -> withReportText { text ->
                AndroidUtilities.addToClipboard(text)
                if (parentActivity == null) return@withReportText
                BulletinFactory.of(this).createCopyBulletin(
                    LocaleController.getString(R.string.XgAnalysisCopied)
                ).show()
            }

            BUTTON_SHARE -> withReportText { text -> shareText(text) }

            BUTTON_SEND -> FeedbackReporter.sendNow { ok ->
                if (parentActivity == null) return@sendNow
                BulletinFactory.of(this).createSimpleBulletin(
                    R.raw.chats_infotip,
                    LocaleController.getString(if (ok) R.string.XgAnalysisSent else R.string.XgAnalysisSendFailed),
                ).show()
            }

            ACTION_CLEAR_CACHE -> clearAppCache()

            ACTION_CLEAR_LOGS -> CacheStatsHelper.clear(currentAccount, CacheStatsHelper.Kind.LOGS) {
                if (parentActivity == null) return@clear
                BulletinFactory.of(this).createSimpleBulletin(
                    R.raw.chats_infotip,
                    LocaleController.getString(R.string.XgAnalysisLogsCleared),
                ).show()
                rebuild()
            }

            ACTION_BATTERY -> runCatching {
                val cn = context ?: return@runCatching
                parentActivity?.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", cn.packageName, null))
                )
            }

            ACTION_PROXY -> runCatching { presentFragment(ProxyListActivity()) }
        }
    }

    override fun onFragmentCreate(): Boolean {
        val ok = super.onFragmentCreate()
        rebuild()
        return ok
    }

    private fun rebuild() {
        if (building) return
        building = true
        if (state != null) listView?.adapter?.update(true)
        Utilities.globalQueue.postRunnable {
            val st = try { buildState() } catch (_: Throwable) { null }
            AndroidUtilities.runOnUIThread {
                building = false
                if (st != null) state = st
                listView?.adapter?.update(true)
            }
        }
    }

    private fun buildState(): State {
        val findings = mutableListOf<String>()
        val actions = mutableListOf<String>()
        val sections = DiagnosticSnapshot.buildUiSections(findings, actions)
        return State(
            sections.remove("analysis").orEmpty(),
            sections.remove("trend").orEmpty(),
            sections.remove("plan").orEmpty(),
            sections,
            XgConfig.FEEDBACK_DIAG_LAST_TS.value,
            DiagnosticSnapshot.readCrashHead(LOG_TAIL_CHARS),
            DiagnosticSnapshot.readFilesLogTail(LOG_TAIL_CHARS),
            actions.toList(),
        )
    }

    // xgram: copy/share work on the exact redacted overview the dev receives — built on
    // demand in the background, then applied on the UI thread
    private fun withReportText(then: (String) -> Unit) {
        Utilities.globalQueue.postRunnable {
            val text = try {
                LogRedactor.redact(DiagnosticSnapshot.buildOverview())
            } catch (t: Throwable) {
                "<snapshot failed: ${t.javaClass.simpleName}>"
            }
            AndroidUtilities.runOnUIThread { then(text) }
        }
    }

    private fun shareText(text: String) {
        val activity = parentActivity as? LaunchActivity ?: return
        val intent = Intent(Intent.ACTION_SEND)
        intent.type = "text/plain"
        intent.putExtra(Intent.EXTRA_TEXT, text)
        activity.startActivity(Intent.createChooser(intent, LocaleController.getString(R.string.ShareFile)))
    }

    // ---- rows ----------------------------------------------------------------------------

    private fun cardContainer(ctx: Context): LinearLayout = object : LinearLayout(ctx) {
        override fun dispatchDraw(canvas: Canvas) {
            super.dispatchDraw(canvas)
            canvas.drawLine(
                dp(21f).toFloat(),
                height - 1f,
                width.toFloat(),
                height.toFloat(),
                Theme.dividerPaint,
            )
        }
    }.apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(21f), dp(10f), dp(21f), dp(10f))
        setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite))
    }

    private fun bodyView(ctx: Context, value: CharSequence, mono: Boolean, colorKey: Int): TextView =
        TextView(ctx).apply {
            setTextColor(Theme.getColor(colorKey))
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, if (mono) 12.5f else 13f)
            if (mono) typeface = Typeface.MONOSPACE
            text = value
            setTextIsSelectable(true)
        }

    private fun textRow(ctx: Context, text: String): View = cardContainer(ctx).apply {
        addView(
            bodyView(ctx, text, mono = true, colorKey = Theme.key_windowBackgroundWhiteBlackText),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                setMargins(0, dp(2f), 0, dp(2f))
            },
        )
    }

    private fun noteRow(ctx: Context, text: String): View = cardContainer(ctx).apply {
        addView(
            bodyView(ctx, text, mono = false, colorKey = Theme.key_windowBackgroundWhiteGrayText2),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                setMargins(0, dp(2f), 0, dp(2f))
            },
        )
    }

    private fun verdictRow(ctx: Context, st: State): View = cardContainer(ctx).apply {
        val title = TextView(ctx).apply {
            setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText))
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16f)
            typeface = Typeface.DEFAULT_BOLD
            text = LocaleController.getString(R.string.XgAnalysisVerdict)
        }
        val caption = TextView(ctx).apply {
            setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2))
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13f)
            text = LocaleController.formatString(R.string.XgAnalysisLastReport, lastReportLabel(st.lastReportMs))
        }
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        lp.setMargins(0, dp(4f), 0, dp(4f))
        addView(title)
        addView(
            bodyView(ctx, verdictSpan(st.findingsText), mono = true, colorKey = Theme.key_windowBackgroundWhiteBlackText),
            lp,
        )
        addView(caption)
    }

    // xgram: findings carry their severity in the prefix — color each line accordingly so the
    // verdict reads at a glance: red problems, gray notes, an explicit green all-clear
    private fun verdictSpan(text: String): CharSequence {
        val red = Theme.getColor(Theme.key_text_RedRegular)
        val green = Theme.getColor(Theme.key_windowBackgroundWhiteGreenText)
        val gray = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2)
        val sb = SpannableStringBuilder()
        val lines = text.split('\n').filter { it.isNotBlank() }
        lines.forEachIndexed { index, line ->
            if (index > 0) sb.append('\n')
            val start = sb.length
            sb.append(line)
            val color = when {
                line.startsWith("[!]") -> red
                line.startsWith("[ok]") -> green
                line.startsWith("[i]") -> gray
                else -> -1
            }
            if (color != -1) {
                sb.setSpan(ForegroundColorSpan(color), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        return sb
    }

    private fun lastReportLabel(ms: Long): String = when {
        ms <= 0L -> LocaleController.getString(R.string.XgAnalysisNever)
        else -> {
            val mins = ((System.currentTimeMillis() - ms) / 60000L).coerceAtLeast(0L)
            when {
                mins < 1L -> LocaleController.getString(R.string.XgAnalysisJustNow)
                mins < 60L -> LocaleController.formatPluralString("Minutes", mins.toInt())
                else -> LocaleController.formatPluralString("Hours", (mins / 60L).toInt())
            }
        }
    }

    // xgram: the one-tap remedy for the oversized-cache finding — deletes the app's own
    // cacheDir contents (platform-defined disposable data) on the background queue and reports
    // how much space came back; message data, settings and databases are never touched
    private fun clearAppCache() {
        val ctx = context ?: return
        Utilities.globalQueue.postRunnable {
            var freed = 0L
            runCatching {
                val stack = ArrayDeque<File>()
                stack.add(ctx.cacheDir)
                while (stack.isNotEmpty()) {
                    val f = stack.removeFirst()
                    if (f.isFile) {
                        val len = f.length()
                        if (f.delete()) freed += len
                    } else if (f.isDirectory) {
                        f.listFiles()?.let { stack.addAll(it) }
                    }
                }
            }
            AndroidUtilities.runOnUIThread {
                if (parentActivity != null) {
                    BulletinFactory.of(this).createSimpleBulletin(
                        R.raw.chats_infotip,
                        LocaleController.formatString(R.string.XgAnalysisCacheCleared, AndroidUtilities.formatFileSize(freed)),
                    ).show()
                }
                rebuild()
            }
        }
    }

    private fun dp(v: Float) = AndroidUtilities.dp(v)

    companion object {
        private const val LOG_TAIL_CHARS = 4_000

        private val BUTTON_REFRESH = XgUtils.generateId()
        private val BUTTON_COPY = XgUtils.generateId()
        private val BUTTON_SHARE = XgUtils.generateId()
        private val BUTTON_SEND = XgUtils.generateId()
        private val ACTION_CLEAR_CACHE = XgUtils.generateId()
        private val ACTION_CLEAR_LOGS = XgUtils.generateId()
        private val ACTION_BATTERY = XgUtils.generateId()
        private val ACTION_PROXY = XgUtils.generateId()

        @JvmField
        val PAGE = SearchRegistry.Page(
            slug = "analysis",
            titleRes = R.string.XgAnalysis,
            iconRes = R.drawable.xgram_activity,
            factory = ::AnalysisActivity,
            autoCollect = false,
            entries = listOf(
                SearchRegistry.Entry("analysis-refresh", R.string.XgAnalysisRefresh, BUTTON_REFRESH),
                SearchRegistry.Entry("analysis-send", R.string.XgAnalysisSendNow, BUTTON_SEND, visible = { FeedbackReporter.configured() }),
            ),
        )
    }
}
