package com.xgram.helpers.plugins.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.text.TextPaint
import android.widget.EditText
import com.xgram.helpers.plugins.EngineDispatch
import com.xgram.helpers.plugins.PluginSession
import com.xgram.helpers.plugins.SessionResource
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.MessageObject
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.ChatActivity

/**
 * The host side of `xg.ui.hooks` (rust `hooks.rs`): which live sessions hold which hook, and the
 * one declarative spec per hook kind the fork listeners honor. Registration arrives through
 * [UiListener.uiHooksSet] on the engine thread; the fork listeners read on the ui thread, so every
 * mutation is marshalled to the main thread and reads happen nowhere else.
 *
 * Spec ownership: the newest registration wins. A plugin that clears its slot hands the spec to
 * nobody — the listener goes back to stock until the next registration.
 */
object PluginHooks : SessionResource {

    // keep in sync with rust `api::ui::hooks::HOOK_*`
    const val HOOK_SELECTION = 0
    const val HOOK_SEARCH = 1
    const val HOOK_SHARE = 2
    const val HOOK_LOADER = 3
    const val HOOK_CURSOR = 4

    const val HOOK_FIRST = HOOK_SELECTION
    const val HOOK_LAST = HOOK_CURSOR

    /** caret events are gesture-level: 30/s across the platform, matching the doc quota */
    private const val CURSOR_MIN_INTERVAL_MS = 33L

    private val mainHandler = Handler(Looper.getMainLooper())

    /** session -> hook kinds that session holds; main thread only */
    private val handlers = HashMap<PluginSession, HashSet<Int>>()

    /** hook kind -> the newest declarative spec json; main thread only */
    private val activeSpecs = HashMap<Int, String>()

    /** answers the engine's `uiHooksSet`; safe to call on the engine thread */
    fun set(session: PluginSession, hook: Int, specJson: String): String? {
        if (hook < HOOK_FIRST || hook > HOOK_LAST) return null
        mainHandler.post {
            val kinds = handlers.getOrPut(session) { HashSet() }
            if (specJson.isEmpty()) {
                kinds.remove(hook)
                if (kinds.isEmpty()) handlers.remove(session)
            } else {
                kinds.add(hook)
                activeSpecs[hook] = specJson
            }
        }
        return null
    }

    /** the declarative spec a fork listener should honor right now, or null; main thread only */
    @JvmStatic
    fun activeSpec(hook: Int): String? = activeSpecs[hook]

    private fun specFlag(hook: Int, key: String): Boolean {
        val spec = activeSpec(hook) ?: return false
        return spec.contains("\"$key\":true")
    }

    private fun specString(hook: Int, key: String): String? {
        val spec = activeSpec(hook) ?: return null
        val match = Regex("\"$key\"\\s*:\\s*\"([^\"]*)\"").find(spec) ?: return null
        return match.groupValues.takeIf { it.isNotEmpty() }?.let { match.groupValues[1] }
    }

    /** whether any live session holds [hook]; main thread only. Gate for event capture */
    @JvmStatic
    fun hasListeners(hook: Int): Boolean {
        for ((session, kinds) in handlers) {
            if (kinds.contains(hook) && session.isCurrent()) return true
        }
        return false
    }

    private var lastCursorDispatch = 0L

    /**
     * fires a hook event into every session that holds it. The fork listeners call this on the ui
     * thread; [payload] is the json body the plugin handler receives verbatim. The cursor gate
     * matches the rust-side throttle, so a generous listener still cannot flood the engine.
     */
    @JvmStatic
    fun dispatch(hook: Int, payload: String) {
        if (hook == HOOK_CURSOR) {
            val now = android.os.SystemClock.uptimeMillis()
            if (now - lastCursorDispatch < CURSOR_MIN_INTERVAL_MS) return
            lastCursorDispatch = now
        }
        val targets = handlers.filterKeys { session -> session.isCurrent() }.filterValues { kinds -> kinds.contains(hook) }.keys.toList()
        if (targets.isEmpty()) return
        for (session in targets) {
            EngineDispatch.scheduler.postRunnable {
                if (!session.isCurrent()) return@postRunnable
                session.engine.uiHookEvent(hook, payload)
            }
        }
    }

    // ---- selection (ChatActivity multi-select) ----

    /** the chat's multi-select changed: `count == 0` closes the mode. Called on the ui thread */
    @JvmStatic
    fun onSelectionEvent(dialogId: Long, count: Int) {
        if (!hasListeners(HOOK_SELECTION)) return
        dispatch(HOOK_SELECTION, "{\"active\":" + (count > 0) + ",\"count\":" + count + ",\"dialogId\":" + dialogId + "}")
    }

    // ---- search (DialogsActivity global search results) ----

    /** a search result set landed: [query] may be empty; [done] false means more responses pending */
    @JvmStatic
    fun onSearchResults(query: String?, results: Int, done: Boolean) {
        if (!hasListeners(HOOK_SEARCH)) return
        val quoted = JSONObject_quote(query ?: "")
        dispatch(HOOK_SEARCH, "{\"query\":$quoted,\"scope\":\"global\",\"results\":$results,\"done\":$done}")
    }

    // xgram: the old slice-5/-2 trick dropped the value's closing quote and re-wrapped it, so every
    // payload was invalid json and the rust side silently dropped the whole event. quote() is the
    // platform quoter: a correct json string literal for any input, including lone surrogates.
    private fun JSONObject_quote(value: String): String = org.json.JSONObject.quote(value)

    // ---- share (ShareAlert) ----

    /** the stock share sheet is opening: tell the plugins what is being shared (the shape, not content) */
    @JvmStatic
    fun onShareAlert(fragment: BaseFragment?, messages: ArrayList<MessageObject>?, text: String?) {
        var kind = "text"
        var mime: String? = null
        val fileCount = messages?.size ?: 0
        if (messages != null && !messages.isEmpty()) {
            val first = messages[0]
            mime = first.getDocument()?.mime_type
            kind = when {
                first.isVideo() -> "video"
                first.isPhoto() -> "photo"
                first.isMusic() -> "music"
                first.isVoice() -> "voice"
                first.isDocument() -> "file"
                else -> "text"
            }
        }
        val hasText = !TextUtils.isEmpty(text)
        val dialogId = (fragment as? ChatActivity)?.getDialogId() ?: 0L
        val mimeJson = if (mime == null) "null" else "\"${mime.replace("\"", "")}\""
        dispatch(HOOK_SHARE, "{\"kind\":\"$kind\",\"mime\":$mimeJson,\"hasText\":$hasText,\"fileCount\":$fileCount,\"dialogId\":$dialogId}")
    }

    /** the plugin's share handler asked to replace the stock sheet; ui thread only */
    @JvmStatic
    fun suppressShareSheet(): Boolean = hasListeners(HOOK_SHARE) && specFlag(HOOK_SHARE, "suppressStock")

    // ---- loader (media cells) ----

    /** the loader spec's tint, or [def] when unset. `#rrggbb`/`#aarrggbb` */
    @JvmStatic
    fun loaderColor(def: Int): Int {
        val raw = specString(HOOK_LOADER, "color") ?: return def
        return parseColor(raw) ?: def
    }

    /** whether the spec asks for the plain percent label */
    @JvmStatic
    fun loaderPercentLabel(): Boolean {
        val spec = activeSpec(HOOK_LOADER) ?: return false
        return spec.contains("\"style\":\"percent\"") || spec.contains("\"style\":\"neon\"")
    }

    /** whether the spec asks for the neon tint (label + progress arc) */
    @JvmStatic
    fun loaderNeon(): Boolean {
        val spec = activeSpec(HOOK_LOADER) ?: return false
        return spec.contains("\"style\":\"neon\"")
    }

    /** a tinted TextPaint copy of the media info paint when the neon spec is active, else null
     *  (TextPaint, not Paint: the StaticLayout call site uses it in a ternary with chat_infoPaint) */
    @JvmStatic
    fun loadingProgressPaint(): TextPaint? {
        if (!loaderNeon()) return null
        return TextPaint(Theme.chat_infoPaint).apply { color = loaderColor(Theme.getColor(Theme.key_chat_mediaInfoText)) }
    }

    // ---- cursor (chat input caret) ----

    /** the input field's caret moved: throttle applies, coordinates are view-local px */
    @JvmStatic
    fun onCursorEvent(field: EditText, selStart: Int, selEnd: Int) {
        if (!hasListeners(HOOK_CURSOR)) return
        var x = -1f
        var y = -1f
        try {
            val layout = field.layout
            if (layout != null && selStart >= 0 && selStart <= layout.text.length) {
                val line = layout.getLineForOffset(selStart)
                x = layout.getPrimaryHorizontal(selStart) - field.scrollX
                y = (layout.getLineBottom(line) + field.extendedPaddingTop - field.scrollY).toFloat()
            }
        } catch (_: Exception) {
        }
        dispatch(HOOK_CURSOR, "{\"selStart\":$selStart,\"selEnd\":$selEnd,\"x\":$x,\"y\":$y}")
    }

    /** the active cursor glow, drawn by `EditTextEffects.onDraw` after its own effects */
    @JvmStatic
    fun drawCursorGlow(field: EditText, canvas: Canvas) {
        val spec = activeSpec(HOOK_CURSOR) ?: return
        if (!spec.contains("\"glow\":true")) return
        if (field.layout == null || field.text.isNullOrEmpty()) return
        val selStart = field.selectionStart
        if (selStart < 0 || selStart > field.text.length) return
        try {
            val layout = field.layout
            val line = layout.getLineForOffset(selStart)
            val x = layout.getPrimaryHorizontal(selStart) - field.scrollX
            val top = (layout.getLineTop(line) + field.extendedPaddingTop - field.scrollY).toFloat()
            val bottom = (layout.getLineBottom(line) + field.extendedPaddingTop - field.scrollY).toFloat()
            val color = parseColor(specString(HOOK_CURSOR, "color")) ?: 0x9E7BFF
            glowPaint.color = color
            glowPaint.alpha = 56
            val width = Math.max(2, AndroidUtilities.dp(2f)).toFloat()
            canvas.drawRect(x - width / 2, top, x + width / 2, bottom, glowPaint)
            glowPaint.alpha = 26
            canvas.drawRect(x - width * 2, top, x + width * 2, bottom, glowPaint)
        } catch (_: Exception) {
        }
    }

    private val glowPaint: Paint = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun parseColor(raw: String?): Int? = raw?.let {
        try {
            android.graphics.Color.parseColor(it)
        } catch (_: Exception) {
            null
        }
    }

    /** the engine is going away: retire everything this session owned */
    override fun detach(session: PluginSession) {
        mainHandler.post { handlers.remove(session) }
    }
}
