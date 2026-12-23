package com.xgram.helpers.plugins.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import com.xgram.core.plugins.PluginWire
import com.xgram.helpers.plugins.PluginSession
import android.view.Gravity
import org.json.JSONObject
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.ActionBar
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.LayoutHelper

/**
 * A plugin-driven browser page (`xg.web.open` / `xg.web.openTab`; rust: `web.rs`).
 *
 * Security posture (doc §7): https addresses only (enforced engine-side), no file or content
 * access, no `addJavascriptInterface`, no multi-window. The bridge is a URL channel: the host
 * injects a small script that posts `xgbridge://post?d=<token-tagged json>`; interception in
 * `shouldOverrideUrlLoading` cancels the navigation and forwards the payload to the engine's
 * message slot. Plugin → page messages are `xgWebMessage` DOM events delivered through
 * `evaluateJavascript`; the page (or the granted `web.script`) listens for them.
 */
class PluginWebViewActivity(
    val session: PluginSession,
    val handleId: Long,
    private val url: String,
    private val title: String,
    private val options: JSONObject,
    private val isTab: Boolean,
) : BaseFragment() {

    /** per-page random token the page cannot guess: bridge posts without it are dropped */
    private val bridgeToken: String? = if (options.optBoolean("bridge")) newToken() else null
    private val script: String? = options.optString("script").takeIf { it.isNotEmpty() }
    private var webView: WebView? = null
    /** host of the page this fragment was opened with; the bridge only injects on this origin */
    private var initialHost: String? = null

    override fun onFragmentCreate(): Boolean {
        return super.onFragmentCreate()
    }

    override fun createView(context: Context): View {
        // theme/locale rebuild re-runs createView without a destroy: drop the stale webview first,
        // otherwise the overwritten instance kept its renderer and native memory alive until gc
        webView?.let { old ->
            old.stopLoading()
            old.destroy()
        }
        webView = null
        actionBar.setBackButtonImage(R.drawable.ic_ab_back)
        actionBar.setAllowOverlayTitle(true)
        actionBar.setTitle(title.ifEmpty { session.manifest.name })
        actionBar.setActionBarMenuOnItemClick(object : ActionBar.ActionBarMenuOnItemClick() {
            override fun onItemClick(id: Int) {
                if (id == -1) finishFragment()
            }
        })

        val root = FrameLayout(context)
        root.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite))

        val web = WebView(context)
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            databaseEnabled = false
            mediaPlaybackRequiresUserGesture = true
            @Suppress("DEPRECATION")
            setSupportMultipleWindows(false)
        }
        web.isVerticalScrollBarEnabled = true
        web.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite))
        web.webViewClient = BridgeClient()
        web.webChromeClient = WebChromeClient()
        // xgram: bridge is origin-scoped
        initialHost = Uri.parse(url).host
        web.loadUrl(url)
        root.addView(web, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.TOP))
        fragmentView = root
        webView = web
        return root
    }

    override fun onFragmentDestroy() {
        PluginWeb.onViewClosed(session, handleId, isTab)
        webView?.stopLoading()
        webView?.destroy()
        webView = null
        super.onFragmentDestroy()
    }

    /** plugin → page: fire the `xgWebMessage` DOM event with the serialized value as `detail` */
    fun postMessage(json: String): String? {
        val web = webView ?: return PluginWire.encodePluginError("not-found", "webPostMessage: that web view is not open")
        web.post {
            web.evaluateJavascript("window.dispatchEvent(new CustomEvent('xgWebMessage', {detail: $json}));", null)
        }
        return null
    }

    private fun injectBridge(web: WebView) {
        val token = bridgeToken ?: return
        val payload = BRIDGE_SRC.replace("__TOKEN__", token)
        web.evaluateJavascript(payload, null)
    }

    private fun handleBridgeUri(uri: Uri) {
        val token = bridgeToken ?: return
        if (uri.host != "post") return
        val raw = uri.getQueryParameter("d") ?: return
        val envelope = try {
            JSONObject(raw)
        } catch (_: Exception) {
            return
        }
        if (envelope.optString("t") != token) return
        val data = envelope.opt("d") ?: return
        PluginWeb.onBridgeMessage(session, handleId, data.toString())
    }

    private inner class BridgeClient : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            return handleUrl(view, request.url)
        }

        @Deprecated("Deprecated in Java")
        override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean {
            return handleUrl(view, Uri.parse(url))
        }

        override fun onPageFinished(view: WebView, finishedUrl: String) {
            // only the origin the fragment was opened with gets the bridge; third-party pages get nothing
            val host = Uri.parse(finishedUrl).host
            val initial = initialHost
            if (host != null && initial != null && host.equals(initial, ignoreCase = true)) {
                injectBridge(view)
                script?.let { view.evaluateJavascript(it, null) }
            }
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest?, error: WebResourceError?) {
            session.log.e("web", "load error: " + (error?.description?.toString() ?: "unknown"))
        }

        private fun handleUrl(view: WebView, uri: Uri): Boolean = when (uri.scheme) {
            "xgbridge" -> {
                handleBridgeUri(uri)
                true
            }
            "http", "https" -> false
            else -> {
                // tel:, mailto:, tg:, market: … go to the system, never into this webview
                try {
                    val context = view.context
                    context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                } catch (_: Exception) {
                }
                true
            }
        }
    }

    companion object {
        /** injected once per page load: `xgWeb.postMessage(value)` is the only page → plugin channel */
        private const val BRIDGE_SRC =
            "(function(){" +
                "if (window.__xgWebBridge) return;" +
                "window.__xgWebBridge = true;" +
                "var T = '__TOKEN__';" +
                "window.xgWeb = {" +
                "  postMessage: function(d) {" +
                "    var s; try { s = JSON.stringify({t: T, d: d === undefined ? null : d}); } catch (e) { return; }" +
                "    try { window.location = 'xgbridge://post?d=' + encodeURIComponent(s); } catch (e) {}" +
                "  }" +
                "};" +
                "})();"

        private fun newToken(): String {
            val bytes = ByteArray(16)
            java.security.SecureRandom().nextBytes(bytes)
            val sb = StringBuilder(32)
            for (b in bytes) sb.append("%02x".format(b))
            return sb.toString()
        }
    }
}
