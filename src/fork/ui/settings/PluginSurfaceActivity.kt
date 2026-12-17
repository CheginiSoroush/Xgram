package com.xgram.ui.settings

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import com.xgram.helpers.plugins.EngineDispatch
import com.xgram.helpers.plugins.PluginSession
import com.xgram.helpers.plugins.io.PluginFs
import com.xgram.helpers.plugins.platform.PluginJvm
import com.xgram.helpers.plugins.ui.PluginIcons
import com.xgram.helpers.plugins.ui.PluginUi
import com.xgram.helpers.plugins.ui.formatted
import org.json.JSONObject
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.ActionBar
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.Switch
import org.telegram.ui.Stories.recorder.ButtonWithCounterView
import java.io.File

/**
 * Host for a plugin-defined surface (`xg.ui.surface`; rust: `surface.rs`). The surface is a nested
 * declarative tree: [requestRender] asks the engine (on the plugin queue) for the whole tree as
 * JSON, [buildNode] maps it onto plain themed views, and every interaction dispatches a callback
 * slot back into JS followed by an automatic re-render - the same controlled-components loop as
 * [PluginSettingsActivity], one nesting level deeper. Rows and nodes share one element vocabulary:
 * `check`/`button`/`select`/`slider`/`header`/`separator` render here exactly like they do on a
 * settings page.
 *
 * Node identity is the `key` the engine stamps on every element (`pages.rs`'s `alloc_row_key`,
 * which is also what a `UIAnchor` names); it rides on `View.tag` so menus can anchor to a node.
 */
class PluginSurfaceActivity(
    val session: PluginSession,
    val surfaceId: Long,
) : BaseFragment(), NotificationCenter.NotificationCenterDelegate {

    private class SelectOption(val text: String, val subtitle: String?)

    /** the parsed render payload: a tree plus the chrome */
    private class Model(
        val title: String,
        val root: Node,
        val overlays: List<Node>,
        val bottomText: String?,
        val bottomSlot: Int,
    )

    private class Node(val type: String, val key: String, val json: JSONObject) {
        val children: List<Node> = json.optJSONArray("children")?.let { arr ->
            (0 until arr.length()).map { parse(arr.getJSONObject(it)) }
        } ?: emptyList()

        fun slot(name: String): Int = json.optInt(name, 0)

        companion object {
            fun parse(o: JSONObject): Node = Node(o.getString("type"), o.getString("key"), o)
        }
    }

    private var model: Model? = null
    private var contentContainer: LinearLayout? = null
    private var overlayContainer: FrameLayout? = null
    private var bottomButton: ButtonWithCounterView? = null
    private var stickyContainer: FrameLayout? = null

    override fun onFragmentCreate(): Boolean {
        PluginUi.onSurfaceOpened(this)
        NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.emojiLoaded)
        requestRender()
        return super.onFragmentCreate()
    }

    override fun didReceivedNotification(id: Int, account: Int, vararg args: Any?) {
        if (id == NotificationCenter.emojiLoaded) rebuild()
    }

    override fun onFragmentDestroy() {
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.emojiLoaded)
        PluginUi.onSurfaceClosed(this)
        super.onFragmentDestroy()
    }

    override fun createView(context: Context): View {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back)
        actionBar.setAllowOverlayTitle(true)
        actionBar.setTitle(session.manifest.name)
        actionBar.setActionBarMenuOnItemClick(object : ActionBar.ActionBarMenuOnItemClick() {
            override fun onItemClick(id: Int) {
                if (id == -1) finishFragment()
            }
        })

        val root = FrameLayout(context)
        root.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite))

        val scroll = ScrollView(context)
        scroll.isVerticalScrollBarEnabled = false
        contentContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            clipToPadding = false
        }
        scroll.addView(contentContainer, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT))
        root.addView(scroll, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT))

        overlayContainer = FrameLayout(context)
        root.addView(overlayContainer, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT))

        fragmentView = root
        model?.let { maybeAttachBottomButton(it, root) }
        return fragmentView
    }

    override fun onInsets(left: Int, top: Int, right: Int, bottom: Int) {
        stickyContainer?.setPadding(AndroidUtilities.dp(16f), AndroidUtilities.dp(8f), AndroidUtilities.dp(16f), AndroidUtilities.dp(8f) + bottom)
    }

    fun requestRender() {
        EngineDispatch.scheduler.postRunnable { renderNow() }
    }

    /** plugin queue only */
    private fun renderNow() {
        if (!session.isCurrent()) return
        val json = session.engine.uiRender(surfaceId) ?: return
        val parsed = try {
            parseModel(json)
        } catch (e: Exception) {
            session.log.e("surface", "bad render payload", e)
            return
        }
        AndroidUtilities.runOnUIThread {
            if (fragmentView == null || isFinished) return@runOnUIThread
            model = parsed
            actionBar.setTitle(parsed.title)
            maybeAttachBottomButton(parsed, fragmentView)
            rebuild()
        }
    }

    private fun parseModel(json: String): Model {
        val root = JSONObject(json)
        val rootJson = root.getJSONObject("root")
        val overlays = root.optJSONArray("overlays")?.let { arr ->
            (0 until arr.length()).map { Node.parse(arr.getJSONObject(it)) }
        } ?: emptyList()
        val bottom = root.optJSONObject("bottomButton")
        return Model(
            root.getString("title"),
            Node.parse(rootJson),
            overlays,
            bottom?.optString("text")?.takeIf { it.isNotEmpty() },
            bottom?.optInt("onClick", 0) ?: 0,
        )
    }

    private fun dispatch(slot: Int, argJson: String) {
        if (slot == 0) return
        EngineDispatch.scheduler.postRunnable {
            if (!session.isCurrent()) return@postRunnable
            session.engine.uiEvent(surfaceId, slot, argJson)
            renderNow()
        }
    }

    /** UI thread. walks the live tree for the node a menu wants to anchor at */
    fun anchorViewFor(key: String): View? {
        val container = contentContainer ?: return null
        return findViewByAnchor(container, key) ?: overlayContainer?.let { findViewByAnchor(it, key) }
    }

    private fun findViewByAnchor(group: ViewGroup, key: String): View? {
        if (group.tag == key) return group
        for (i in 0 until group.childCount) {
            val child = group.getChildAt(i)
            if (child.tag == key) return child
            if (child is ViewGroup) findViewByAnchor(child, key)?.let { return it }
        }
        return null
    }

    /** UI thread only: tears down and redraws the whole tree from the current model */
    private fun rebuild() {
        val container = contentContainer ?: return
        val model = model ?: return
        container.removeAllViews()
        overlayContainer?.removeAllViews()
        val scroll = container.parent as? ScrollView
        val scrollEnabled = model.root.json.optBoolean("scroll", true)
        scroll?.isFillViewport = scrollEnabled
        container.addView(buildNode(model.root, container))
        for (overlay in model.overlays) {
            overlayContainer?.addView(buildNode(overlay, overlayContainer ?: container))
        }
        updateListPadding()
    }

    private fun updateListPadding() {
        val container = contentContainer ?: return
        val bottomInset = if (stickyContainer != null) AndroidUtilities.dp(76f) + mSystemInsets.bottom else AndroidUtilities.dp(12f) + mSystemInsets.bottom
        container.setPadding(0, 0, 0, bottomInset)
    }

    /** UI thread. the theme carries every node; no plugin color ever reaches a view */
    private fun buildNode(node: Node, parent: ViewGroup): View {
        val context = parent.context
        val view: View = when (node.type) {
            "column" -> buildColumn(node, context)
            "row" -> buildRow(node, context)
            "stack" -> buildStack(node, context)
            "text" -> buildText(node, context)
            "image" -> buildImage(node, context)
            "check" -> buildCheck(node, context)
            "button" -> buildButton(node, context)
            "select" -> buildSelect(node, context)
            "slider" -> buildSlider(node, context)
            "header" -> buildHeader(node, context)
            "separator" -> buildSeparator(node, context)
            "progress" -> buildProgress(node, context)
            "spacer" -> View(context).apply {
                layoutParams = linearParams(node, LayoutHelper.WRAP_CONTENT, dp(node.json.optDouble("height", 8.0)))
            }
            "divider" -> View(context).apply {
                setBackgroundColor(Theme.getColor(Theme.key_divider))
                layoutParams = linearParams(node, LayoutHelper.MATCH_PARENT, AndroidUtilities.dp(1f))
            }
            "native" -> buildNative(node) ?: return View(context).apply { visibility = View.GONE }
            else -> View(context).apply { visibility = View.GONE }
        }
        view.tag = node.key
        bindGestures(node, view)
        return view
    }

    private fun buildColumn(node: Node, context: Context): View {
        val column = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val spacing = node.json.optDouble("spacing", 0.0)
        for ((index, child) in node.children.withIndex()) {
            val childView = buildNode(child, column)
            val params = LinearLayout.LayoutParams(
                (childView.layoutParams as? LinearLayout.LayoutParams)?.width ?: LayoutHelper.MATCH_PARENT,
                (childView.layoutParams as? LinearLayout.LayoutParams)?.height ?: LayoutHelper.WRAP_CONTENT,
            )
            if (index > 0 && spacing > 0) params.topMargin = dp(spacing)
            val grow = child.json.optDouble("grow", 0.0)
            if (grow > 0) {
                params.weight = grow.toFloat()
                params.height = 0
            }
            column.addView(childView, params)
        }
        val scroll = node.json.optBoolean("scroll", false)
        if (scroll) {
            // a scrollable column nests inside a scroller so it stays composable
            val scroller = ScrollView(context).apply { isVerticalScrollBarEnabled = false }
            scroller.addView(column, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT))
            val params = linearParams(node, LayoutHelper.MATCH_PARENT, 0)
            val grow = node.json.optDouble("grow", 0.0)
            if (grow > 0) params.weight = grow.toFloat()
            scroller.layoutParams = params
            return scroller
        }
        column.layoutParams = linearParams(node, LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT)
        return column
    }

    private fun buildRow(node: Node, context: Context): View {
        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val gravity = when (node.json.optString("align", "center")) {
            "top" -> Gravity.TOP
            "bottom" -> Gravity.BOTTOM
            else -> Gravity.CENTER_VERTICAL
        }
        row.gravity = gravity
        row.setPadding(dp(16.0), dp(12.0), dp(16.0), dp(12.0))
        for (child in node.children) {
            val childView = buildNode(child, row)
            val params = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            val grow = child.json.optDouble("grow", 0.0)
            if (grow > 0) {
                params.weight = grow.toFloat()
                params.width = 0
            }
            params.gravity = gravity
            row.addView(childView, params)
        }
        row.layoutParams = linearParams(node, LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT)
        return row
    }

    private fun buildStack(node: Node, context: Context): View {
        val stack = FrameLayout(context)
        for (child in node.children) {
            val childView = buildNode(child, stack)
            val gravity = when (child.json.optString("align", "center")) {
                "top" -> Gravity.TOP or Gravity.CENTER_HORIZONTAL
                "bottom" -> Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                "start" -> Gravity.START or Gravity.CENTER_VERTICAL
                "end" -> Gravity.END or Gravity.CENTER_VERTICAL
                else -> Gravity.CENTER
            }
            stack.addView(childView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, gravity))
        }
        stack.layoutParams = linearParams(node, LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT)
        return stack
    }

    private fun buildText(node: Node, context: Context): TextView {
        val json = node.json
        val style = json.optString("style", "body")
        val view = TextView(context)
        when (style) {
            "title" -> {
                view.textSize = 17f
                view.setTypeface(AndroidUtilities.bold())
                view.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText))
            }
            "caption" -> {
                view.textSize = 13f
                view.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText))
            }
            "mono" -> {
                view.textSize = 14f
                view.typeface = Typeface.MONOSPACE
                view.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText))
            }
            else -> {
                view.textSize = 15f
                view.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText))
            }
        }
        val weight = json.optDouble("weight", 0.0)
        if (weight >= 600) view.setTypeface(view.typeface, Typeface.BOLD)
        when (json.optString("align", "start")) {
            "center" -> view.gravity = Gravity.CENTER
            "end" -> view.gravity = Gravity.END
        }
        if (json.optBoolean("ellipsize", false)) {
            view.maxLines = 1
            view.ellipsize = TextUtils.TruncateAt.END
        }
        view.text = json.formatted("text") ?: ""
        view.layoutParams = linearParams(node, LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT)
        return view
    }

    private fun buildImage(node: Node, context: Context): View {
        val json = node.json
        val heightDp = json.optDouble("height", 48.0)
        val aspect = json.optDouble("aspect", 1.0)
        val widthPx = dp(heightDp * aspect)
        val heightPx = dp(heightDp)
        val view = ImageView(context)
        view.scaleType = ImageView.ScaleType.CENTER_CROP
        val source = json.optString("source", "")
        if (source.startsWith("xg://")) {
            val drawable: Drawable? = PluginIcons.resolveImmediateDrawable(context, source, session.engine)
            if (drawable != null) view.setImageDrawable(drawable) else view.visibility = View.GONE
        } else {
            val file = pluginFile(source)
            val bitmap = file?.let { decodeSampled(it, widthPx, heightPx) }
            if (bitmap != null) view.setImageBitmap(bitmap) else view.visibility = View.GONE
        }
        val corner = json.optDouble("corner", 0.0)
        if (corner > 0) {
            view.clipToOutline = true
            view.outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(view: View, outline: android.graphics.Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, dp(corner))
                }
            }
        }
        view.layoutParams = linearParams(node, widthPx, heightPx)
        return view
    }

    private fun buildCheck(node: Node, context: Context): View {
        val json = node.json
        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        row.setPadding(dp(16.0), dp(12.0), dp(16.0), dp(12.0))
        val texts = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(TextView(context).apply {
            textSize = 15f
            setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText))
            text = json.formatted("text") ?: ""
        })
        val subtitleText = json.formatted("subtitle")
        if (!subtitleText.isNullOrEmpty()) {
            texts.addView(TextView(context).apply {
                textSize = 13f
                setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText))
                text = subtitleText
            })
        }
        val iconSpec = json.optString("icon", "").takeIf { it.isNotEmpty() }
        if (iconSpec != null) {
            val icon: Drawable? = PluginIcons.resolveImmediateDrawable(context, iconSpec, session.engine)
            if (icon != null) {
                val iconView = ImageView(context).apply {
                    setImageDrawable(icon)
                    colorFilter = android.graphics.PorterDuffColorFilter(Theme.getColor(Theme.key_windowBackgroundWhiteGrayIcon), android.graphics.PorterDuff.Mode.SRC_IN)
                }
                row.addView(iconView, LayoutHelper.createLinear(24, 24, Gravity.CENTER_VERTICAL, 0, 0, dp(12.0), 0))
            }
        }
        row.addView(texts, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f))
        val switch = Switch(context)
        switch.setChecked(json.optBoolean("checked", false), false)
        row.addView(switch, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, dp(8.0), 0, 0, 0))
        val changeSlot = node.slot("onChange")
        row.setOnClickListener {
            val next = !json.optBoolean("checked", false)
            switch.setChecked(next, true)
            dispatch(changeSlot, next.toString())
        }
        val secondary = node.slot("onSecondaryClick")
        if (secondary != 0) {
            row.setOnLongClickListener {
                dispatch(secondary, "")
                true
            }
        }
        row.layoutParams = linearParams(node, LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT)
        return row
    }

    private fun buildButton(node: Node, context: Context): View {
        val json = node.json
        val danger = json.optBoolean("danger", false)
        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        row.setPadding(dp(16.0), dp(12.0), dp(16.0), dp(12.0))
        val color = Theme.getColor(if (danger) Theme.key_text_RedRegular else Theme.key_windowBackgroundWhiteBlackText)
        row.addView(TextView(context).apply {
            textSize = 15f
            setTextColor(color)
            text = json.formatted("text") ?: ""
        }, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f))
        val value = json.formatted("value")
        if (!value.isNullOrEmpty()) {
            row.addView(TextView(context).apply {
                textSize = 14f
                setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText))
                text = value
            }, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, dp(8.0), 0, 0, 0))
        }
        row.setOnClickListener { dispatch(node.slot("onClick"), "") }
        row.setOnLongClickListener {
            val slot = node.slot("onSecondaryClick")
            if (slot == 0) return@setOnLongClickListener false
            dispatch(slot, "")
            true
        }
        row.layoutParams = linearParams(node, LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT)
        return row
    }

    private fun buildSelect(node: Node, context: Context): View {
        val json = node.json
        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        row.setPadding(dp(16.0), dp(12.0), dp(16.0), dp(12.0))
        row.addView(TextView(context).apply {
            textSize = 15f
            setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText))
            text = json.formatted("text") ?: ""
        }, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f))
        val options = json.getJSONArray("items").let { arr ->
            (0 until arr.length()).map { i ->
                arr.getJSONObject(i).let { SelectOption(it.getString("text"), it.optString("subtitle").takeIf { s -> s.isNotEmpty() }) }
            }
        }
        val selected = json.optInt("selected", 0).coerceIn(0, (options.size - 1).coerceAtLeast(0))
        row.addView(TextView(context).apply {
            textSize = 14f
            setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText))
            text = options.getOrNull(selected)?.text ?: ""
        }, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, dp(8.0), 0, 0, 0))
        row.setOnClickListener { view -> showSelect(node, view, options, selected) }
        row.layoutParams = linearParams(node, LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT)
        return row
    }

    private fun showSelect(node: Node, anchor: View, options: List<SelectOption>, selected: Int) {
        val slot = node.slot("onChange")
        if (slot == 0) return
        val json = node.json
        if (json.optBoolean("dialog", false)) {
            val dialog = RadioDialogBuilder(context, resourceProvider)
                .setTitle(json.formatted("text")?.toString() ?: "")
                .setItems(options.map { RadioDialogBuilder.Item(it.text, it.subtitle) }, selected) { _, index ->
                    if (index != selected) dispatch(slot, index.toString())
                }
                .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
                .create()
            showDialog(dialog)
        } else {
            RadioItemOptions.show(this, anchor, options.map { it.text }, selected) { index ->
                if (index != selected) dispatch(slot, index.toString())
            }
        }
    }

    private fun buildSlider(node: Node, context: Context): View {
        val json = node.json
        val min = json.optDouble("min", 0.0)
        val max = json.optDouble("max", 1.0)
        val step = json.optDouble("step", 0.01)
        val labels = json.optJSONArray("labels")?.let { arr -> (0 until arr.length()).map(arr::getString) }
        val value = json.optDouble("value", min)
        val cell = SliderCell(
            context,
            min = min.toFloat(),
            max = max.toFloat(),
            defaultValue = (json.optDouble("default", value)).toFloat(),
            initialValue = value.toFloat(),
            step = step.toFloat(),
            title = json.optString("text", "").takeIf { it.isNotEmpty() },
            format = { v -> labels?.getOrNull(Math.round((v - min.toFloat()) / step.toFloat())) ?: formatNumber(v) },
            onChanged = {},
            onReleased = { v ->
                nodeByAnchor(node.key)?.let { current -> dispatch(current.slot("onChange"), formatNumber(v)) }
            },
        )
        cell.layoutParams = linearParams(node, LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT)
        return cell
    }

    private fun buildHeader(node: Node, context: Context): TextView = TextView(context).apply {
        textSize = 13f
        setTypeface(AndroidUtilities.bold())
        setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText))
        setPadding(dp(16.0), dp(16.0), dp(16.0), dp(6.0))
        text = node.json.optString("text", "")
        layoutParams = linearParams(node, LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT)
    }

    private fun buildSeparator(node: Node, context: Context): View {
        val text = node.json.formatted("text")
        if (text.isNullOrEmpty()) {
            return View(context).apply {
                setBackgroundColor(Theme.getColor(Theme.key_divider))
                layoutParams = linearParams(node, LayoutHelper.MATCH_PARENT, AndroidUtilities.dp(1f))
            }
        }
        return TextView(context).apply {
            textSize = 13f
            setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText))
            setPadding(dp(16.0), dp(10.0), dp(16.0), dp(10.0))
            text = text
            layoutParams = linearParams(node, LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT)
        }
    }

    private fun buildProgress(node: Node, context: Context): View {
        val json = node.json
        val indeterminate = json.optBoolean("indeterminate", false)
        val bar = ProgressBar(context, null, if (indeterminate) android.R.attr.progressBarStyleSmall else android.R.attr.progressBarStyleHorizontal)
        if (!indeterminate) {
            bar.max = 1000
            bar.progress = (json.optDouble("value", 0.0).coerceIn(0.0, 1.0) * 1000).toInt()
            bar.progressTintList = android.content.res.ColorStateList.valueOf(Theme.getColor(Theme.key_progressCircle))
            bar.progressBackgroundTintList = android.content.res.ColorStateList.valueOf(Theme.getColor(Theme.key_divider))
        }
        bar.layoutParams = linearParams(node, LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT)
        return bar
    }

    private fun buildNative(node: Node): View? {
        val handle = node.json.optLong("handle", 0L)
        return PluginJvm.objectAt(session.engine, handle) as? View
    }

    private fun bindGestures(node: Node, view: View) {
        val click = node.slot("onClick")
        val long = node.slot("onLongPress")
        if (click == 0 && long == 0) return
        if (click != 0) view.setOnClickListener { dispatch(click, "") }
        if (long != 0) {
            view.setOnLongClickListener {
                dispatch(long, "")
                true
            }
        }
    }

    private fun maybeAttachBottomButton(model: Model, rootView: View?) {
        val text = model.bottomText ?: return
        val existing = bottomButton
        if (existing != null) {
            existing.setText(text, false)
            return
        }
        if (rootView == null) return
        val button = ButtonWithCounterView(rootView.context, true, resourceProvider).setRound().apply {
            setText(text, false)
            setOnClickListener {
                val slot = this@PluginSurfaceActivity.model?.bottomSlot ?: return@setOnClickListener
                dispatch(slot, "")
            }
        }
        bottomButton = button
        val container = FrameLayout(rootView.context).apply {
            setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite))
            setPadding(AndroidUtilities.dp(16f), AndroidUtilities.dp(8f), AndroidUtilities.dp(16f), AndroidUtilities.dp(8f) + mSystemInsets.bottom)
            addView(button, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 48f))
        }
        stickyContainer = container
        (rootView as FrameLayout).addView(
            container,
            LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM),
        )
        updateListPadding()
    }

    private fun nodeByAnchor(key: String): Node? = model?.let { findNode(it.root, key) ?: it.overlays.firstOrNull { overlay -> findNode(overlay, key) != null }?.let { overlay -> findNode(overlay, key) } }

    private fun findNode(node: Node, key: String): Node? {
        if (node.key == key) return node
        for (child in node.children) findNode(child, key)?.let { return it }
        return null
    }

    private fun pluginFile(source: String): File? {
        if (source.isEmpty() || source.contains("..")) return null
        val root = PluginFs.dirFor(session.plugin.id)
        if (root.isEmpty()) return null
        val file = File(root, source)
        return if (file.exists() && file.isFile) file else null
    }

    private fun decodeSampled(file: File, reqWidth: Int, reqHeight: Int): android.graphics.Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= reqWidth && bounds.outHeight / (sample * 2) >= reqHeight) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeFile(file.absolutePath, options)
    }

    private fun dp(v: Double): Int = AndroidUtilities.dp(v.toFloat())

    private fun linearParams(node: Node, width: Int, height: Int): LinearLayout.LayoutParams {
        val params = LinearLayout.LayoutParams(width, height)
        node.json.optDouble("grow", 0.0).takeIf { it > 0 }?.let {
            params.weight = it.toFloat()
        }
        return params
    }

    private fun formatNumber(v: Float): String {
        val asLong = v.toLong()
        return if (v == asLong.toFloat()) asLong.toString() else v.toString()
    }
}
