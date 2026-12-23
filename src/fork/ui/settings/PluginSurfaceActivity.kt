package com.xgram.ui.settings

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.text.TextUtils
import android.util.LruCache
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.PagerSnapHelper
import androidx.recyclerview.widget.RecyclerView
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
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/** a load-more fires at most once per second, no matter how the fling settles (doc §3.5) */
private const val LOAD_MORE_INTERVAL_MS = 1_000L
/** a load-more fires once the viewport reaches ~80% of the content */
private const val LOAD_MORE_TRIGGER = 0.8f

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

    companion object {
        /** decoded plugin-file bitmaps, keyed by "path#w x h"; shared by every open surface */
        private val imageCache = object : LruCache<String, android.graphics.Bitmap>(32 * 1024 * 1024) {
            override fun sizeOf(key: String, value: android.graphics.Bitmap): Int = value.byteCount
        }

        /** decodes run off the ui thread; two workers feed a scrolling list without bursts */
        private val decodePool = Executors.newFixedThreadPool(2) { r ->
            Thread(r, "xg-surface-img").apply { isDaemon = true; priority = Thread.NORM_PRIORITY - 1 }
        }

        /** cache keys with a decode in flight, so re-renders never spawn duplicate work */
        private val inFlightDecodes: MutableSet<String> = ConcurrentHashMap.newKeySet()
    }

    private class SelectOption(val text: String, val subtitle: String?)

    /** the parsed render payload: a tree plus the chrome */
    private class Model(
        val title: String,
        val root: Node,
        val overlays: List<Node>,
        val bottomText: String?,
        val bottomSlot: Int,
    )

    private class Node(val type: String, val key: String, val json: JSONObject, private val depth: Int = 0) {
        val children: List<Node> = json.optJSONArray("children")?.let { arr ->
            // plugin-controlled payloads: a runaway nesting depth used to be a StackOverflowError on
            // the plugin queue (an Error, so the caller's catch never fired and the process died)
            if (depth >= MAX_TREE_DEPTH) throw IllegalArgumentException("surface tree too deep")
            (0 until arr.length()).map { parse(arr.getJSONObject(it), depth + 1) }
        } ?: emptyList()

        fun slot(name: String): Int = json.optInt(name, 0)

        companion object {
            private const val MAX_TREE_DEPTH = 64
            fun parse(o: JSONObject): Node = parse(o, 0)
            private fun parse(o: JSONObject, depth: Int): Node = Node(o.getString("type"), o.getString("key"), o, depth)
        }
    }

    private var model: Model? = null
    private var contentContainer: LinearLayout? = null
    private var overlayContainer: FrameLayout? = null
    private var bottomButton: ButtonWithCounterView? = null
    private var stickyContainer: FrameLayout? = null
    /** carries a full-screen pager root while the scroller stays hidden */
    private var pagerHost: FrameLayout? = null
    private var lastLoadMoreAt = 0L

    /** image views waiting on a decode, keyed by cache key (ui thread only) */
    private val imageWaits = HashMap<String, MutableList<ImageView>>()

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
        imageWaits.clear()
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
        scroll.addView(contentContainer, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP))
        root.addView(scroll, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.TOP))

        // a full-screen pager root replaces the scroller; overlays keep drawing above this host
        val pagerHost = FrameLayout(context)
        pagerHost.visibility = View.GONE
        root.addView(pagerHost, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.TOP))
        this.pagerHost = pagerHost

        overlayContainer = FrameLayout(context)
        root.addView(overlayContainer, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.TOP))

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
        } catch (t: Throwable) {
            // Throwable: depth-bounded now, but a hostile payload must never reach past the parse layer
            session.log.e("surface", "bad render payload", t)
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
        return findViewByAnchor(container, key)
            ?: overlayContainer?.let { findViewByAnchor(it, key) }
            ?: pagerHost?.let { findViewByAnchor(it, key) }
            ?: bottomButton?.takeIf { it.tag == key }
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
        // xgram: a malformed plugin tree must never crash the host; keep whatever rendered last
        try {
            val container = contentContainer ?: return
            val model = model ?: return
            container.removeAllViews()
            overlayContainer?.removeAllViews()
            val scroll = container.parent as? ScrollView
            val host = pagerHost
            if (model.root.type == "pager" && host != null && scroll != null) {
                // a full-screen pager replaces the scroller entirely
                scroll.visibility = View.GONE
                host.visibility = View.VISIBLE
                host.removeAllViews()
                host.addView(
                    buildNode(model.root, host),
                    LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.TOP),
                )
            } else {
                host?.visibility = View.GONE
                host?.removeAllViews()
                scroll?.visibility = View.VISIBLE
                val scrollEnabled = model.root.json.optBoolean("scroll", true)
                scroll?.isFillViewport = scrollEnabled
                container.addView(buildNode(model.root, container))
            }
            for (overlay in model.overlays) {
                overlayContainer?.addView(buildNode(overlay, overlayContainer ?: container))
            }
            updateListPadding()
            attachRootLoadMore(model)
        } catch (e: Throwable) {
            android.util.Log.e("PluginSurface", "surface render failed", e)
        }
    }

    /** the root column's onLoadMore rides the activity scroller: ~80% of the content, once a second */
    private fun attachRootLoadMore(model: Model) {
        val scroll = contentContainer?.parent as? ScrollView ?: return
        val slot = model.root.slot("onLoadMore")
        if (slot == 0) {
            scroll.setOnScrollChangeListener(null)
            return
        }
        val container = contentContainer ?: return
        scroll.setOnScrollChangeListener { v, _, _, _, _ ->
            val contentHeight = container.height
            if (contentHeight <= v.height) return@setOnScrollChangeListener
            if ((v.scrollY + v.height).toFloat() / contentHeight < LOAD_MORE_TRIGGER) return@setOnScrollChangeListener
            val now = SystemClock.elapsedRealtime()
            if (now - lastLoadMoreAt < LOAD_MORE_INTERVAL_MS) return@setOnScrollChangeListener
            lastLoadMoreAt = now
            dispatch(slot, "")
        }
    }

    /** a bounded scrollable column reports its own load-more; the root one rides the activity scroller */
    private fun bindLoadMore(scroller: ScrollView, node: Node, content: View) {
        val slot = node.slot("onLoadMore")
        if (slot == 0) return
        scroller.setOnScrollChangeListener { v, _, _, _, _ ->
            val contentHeight = content.height
            if (contentHeight <= v.height) return@setOnScrollChangeListener
            if ((v.scrollY + v.height).toFloat() / contentHeight < LOAD_MORE_TRIGGER) return@setOnScrollChangeListener
            val now = SystemClock.elapsedRealtime()
            if (now - lastLoadMoreAt < LOAD_MORE_INTERVAL_MS) return@setOnScrollChangeListener
            lastLoadMoreAt = now
            dispatch(slot, "")
        }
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
            "pager" -> buildPager(node, context)
            "grid" -> buildGrid(node, context)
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
            } else if (child.type == "pager") {
                // a pager fills the column's remaining space
                params.weight = 1f
                params.height = 0
            }
            column.addView(childView, params)
        }
        val scroll = node.json.optBoolean("scroll", false)
        if (scroll) {
            // a scrollable column nests inside a scroller so it stays composable
            val scroller = ScrollView(context).apply { isVerticalScrollBarEnabled = false }
            scroller.addView(column, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP))
            bindLoadMore(scroller, node, column)
            val params = linearParams(node, LayoutHelper.MATCH_PARENT, 0)
            val grow = node.json.optDouble("grow", 0.0)
            if (grow > 0) {
                // weight spreads the scroller over the remaining space and keeps its scrolling bounded
                params.weight = grow.toFloat()
            } else {
                // unweighted: wrap the content so the scroller expands and the page scroll carries it
                // (a bare height 0 with no weight would collapse to an invisible surface)
                params.height = LayoutHelper.WRAP_CONTENT
            }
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

    /**
     * Horizontal snap pager: one RecyclerView page per child, each page built with the regular
     * [buildNode]. `onPageChange` dispatches the settled page index (fires when the scroll goes
     * idle, never during the drag). A pager fills its parent: weight 1 inside a column, match
     * parent as a full-screen root.
     */
    private fun buildPager(node: Node, context: Context): View {
        val pages = node.children
        val initial = node.json.optInt("initialPage", 0).coerceIn(0, (pages.size - 1).coerceAtLeast(0))
        val changeSlot = node.slot("onPageChange")
        class PageHolder(val frame: FrameLayout) : RecyclerView.ViewHolder(frame)
        val adapter = object : RecyclerView.Adapter<PageHolder>() {
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PageHolder {
                val frame = FrameLayout(parent.context)
                frame.layoutParams = RecyclerView.LayoutParams(
                    RecyclerView.LayoutParams.MATCH_PARENT,
                    RecyclerView.LayoutParams.MATCH_PARENT,
                )
                return PageHolder(frame)
            }

            override fun getItemCount(): Int = pages.size

            override fun onBindViewHolder(holder: PageHolder, position: Int) {
                holder.frame.removeAllViews()
                val page = pages.getOrNull(position) ?: return
                val view = buildNode(page, holder.frame)
                holder.frame.addView(
                    view,
                    FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT),
                )
                holder.frame.contentDescription = String.format(Locale.US, "page %d of %d", position + 1, pages.size)
            }
        }
        val recycler = RecyclerView(context)
        recycler.layoutManager = LinearLayoutManager(context, LinearLayoutManager.HORIZONTAL, false)
        recycler.adapter = adapter
        recycler.overScrollMode = View.OVER_SCROLL_NEVER
        val snap = PagerSnapHelper()
        snap.attachToRecyclerView(recycler)
        var settled = initial
        if (changeSlot != 0) {
            recycler.addOnScrollListener(object : RecyclerView.OnScrollListener() {
                override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                    if (newState != RecyclerView.SCROLL_STATE_IDLE) return
                    val snapped = snap.findSnapView(recycler.layoutManager) ?: return
                    val position = recycler.getChildAdapterPosition(snapped)
                    if (position < 0 || position == settled) return
                    settled = position
                    dispatch(changeSlot, position.toString())
                }
            })
        }
        if (initial > 0) recycler.scrollToPosition(initial)
        recycler.layoutParams = LinearLayout.LayoutParams(LayoutHelper.MATCH_PARENT, 0).apply {
            weight = node.json.optDouble("grow", 0.0).takeIf { it > 0 }?.toFloat() ?: 1f
        }
        return recycler
    }

    /**
     * Flat grid of [node] children; `dragEnabled` (or per-child `draggable`) turns on a
     * long-press ItemTouchHelper drag with a visual lift, and `onReorder` dispatches
     * `{from,to}` once after the drop - the plugin mutates its model and invalidates.
     */
    private fun buildGrid(node: Node, context: Context): View {
        val columns = node.json.optInt("columns", 2).coerceIn(1, 6)
        val spacing = dp(node.json.optDouble("spacing", 0.0))
        val dragEnabled = node.json.optBoolean("dragEnabled", false)
        val reorderSlot = node.slot("onReorder")
        val items = ArrayList(node.children)
        val anyDraggable = dragEnabled || items.any { it.json.optBoolean("draggable", false) }
        class GridHolder(val frame: FrameLayout) : RecyclerView.ViewHolder(frame)
        var touch: ItemTouchHelper? = null
        val adapter = object : RecyclerView.Adapter<GridHolder>() {
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): GridHolder {
                val frame = FrameLayout(parent.context)
                frame.layoutParams = RecyclerView.LayoutParams(
                    RecyclerView.LayoutParams.MATCH_PARENT,
                    RecyclerView.LayoutParams.WRAP_CONTENT,
                )
                return GridHolder(frame)
            }

            override fun getItemCount(): Int = items.size

            override fun onBindViewHolder(holder: GridHolder, position: Int) {
                holder.frame.removeAllViews()
                val child = items.getOrNull(position) ?: return
                val view = buildNode(child, holder.frame)
                holder.frame.addView(
                    view,
                    FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT),
                )
                holder.frame.contentDescription = String.format(Locale.US, "item %d of %d", position + 1, items.size)
                if (!dragEnabled && reorderSlot != 0 && child.json.optBoolean("draggable", false)) {
                    holder.frame.setOnLongClickListener {
                        touch?.startDrag(holder)
                        true
                    }
                } else {
                    holder.frame.setOnLongClickListener(null)
                    holder.frame.isLongClickable = false
                }
            }
        }
        val recycler = RecyclerView(context)
        recycler.layoutManager = GridLayoutManager(context, columns)
        recycler.adapter = adapter
        if (spacing > 0) {
            val half = spacing / 2
            recycler.setPadding(half, half, half, half)
            recycler.clipToPadding = false
            recycler.addItemDecoration(object : RecyclerView.ItemDecoration() {
                override fun getItemOffsets(outRect: Rect, view: View, parent: RecyclerView, state: RecyclerView.State) {
                    outRect.set(half, half, half, half)
                }
            })
        }
        if (reorderSlot != 0 && anyDraggable) {
            var dragFrom = -1
            var dragTo = -1
            val callback = object : ItemTouchHelper.Callback() {
                override fun getMovementFlags(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder): Int =
                    makeMovementFlags(
                        ItemTouchHelper.UP or ItemTouchHelper.DOWN or ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT,
                        0,
                    )

                override fun isLongPressDragEnabled(): Boolean = dragEnabled

                // swipes are disabled (movement flags carry no swipe flags); the callback only drags
                override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) = Unit

                override fun onMove(
                    recyclerView: RecyclerView,
                    viewHolder: RecyclerView.ViewHolder,
                    target: RecyclerView.ViewHolder,
                ): Boolean {
                    // adapterPosition (not bindingAdapterPosition): the bundled recyclerview predates 1.2
                    val from = viewHolder.adapterPosition
                    val to = target.adapterPosition
                    if (from == RecyclerView.NO_POSITION || to == RecyclerView.NO_POSITION || from == to) return false
                    if (dragFrom < 0) dragFrom = from
                    dragTo = to
                    // remove+insert (not swap): the chain of incremental moves must accumulate to
                    // exactly the splice(from,to) the plugin applies to its model
                    items.add(to, items.removeAt(from))
                    adapter.notifyItemMoved(from, to)
                    return true
                }

                override fun onSelectedChanged(viewHolder: RecyclerView.ViewHolder?, actionState: Int) {
                    if (actionState == ItemTouchHelper.ACTION_STATE_DRAG && viewHolder != null) {
                        viewHolder.itemView.animate().scaleX(1.06f).scaleY(1.06f).alpha(0.85f).setDuration(120).start()
                    }
                    super.onSelectedChanged(viewHolder, actionState)
                }

                override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
                    super.clearView(recyclerView, viewHolder)
                    viewHolder.itemView.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(120).start()
                    if (dragFrom >= 0 && dragTo >= 0 && dragFrom != dragTo) {
                        dispatch(reorderSlot, "{\"from\":$dragFrom,\"to\":$dragTo}")
                    }
                    dragFrom = -1
                    dragTo = -1
                }
            }
            val helper = ItemTouchHelper(callback)
            helper.attachToRecyclerView(recycler)
            touch = helper
        }
        recycler.layoutParams = linearParams(node, LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT)
        return recycler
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
            if (file != null) {
                // xgram: plugin dims are untrusted, decodes are slow - cap the target, decode off
                // the ui thread behind an LruCache, and rebind every view that waits once it lands
                val reqW = widthPx.coerceAtMost(2048)
                val reqH = heightPx.coerceAtMost(2048)
                val cacheKey = "${file.absolutePath}#${reqW}x$reqH"
                val cached = imageCache.get(cacheKey)
                if (cached != null) {
                    view.setImageBitmap(cached)
                } else {
                    view.visibility = View.GONE
                    imageWaits.getOrPut(cacheKey) { mutableListOf() }.add(view)
                    if (inFlightDecodes.add(cacheKey)) {
                        decodePool.execute {
                            val bitmap = try {
                                decodeSampled(file, reqW, reqH)
                            } catch (_: Throwable) {
                                null
                            }
                            if (bitmap != null) imageCache.put(cacheKey, bitmap)
                            AndroidUtilities.runOnUIThread { onImageDecoded(cacheKey) }
                        }
                    }
                }
            } else {
                view.visibility = View.GONE
            }
        }
        val corner = json.optDouble("corner", 0.0)
        if (corner > 0) {
            view.clipToOutline = true
            view.outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(view: View, outline: android.graphics.Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, dp(corner).toFloat())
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
        // a surface has no UniversalAdapter list, so selects always open the dialog
        val dialog = RadioDialogBuilder(context, resourceProvider)
            .setTitle(json.formatted("text")?.toString() ?: "")
            .setItems(options.map { RadioDialogBuilder.Item(it.text, it.subtitle) }, selected) { _, index ->
                if (index != selected) dispatch(slot, index.toString())
            }
            .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
            .create()
        showDialog(dialog)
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
            this.text = text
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
        val text = model.bottomText
        if (text == null) {
            // a later render can stop asking for the button: detach it and give the padding back,
            // otherwise the stale label stayed on screen with a click slot that no longer exists
            stickyContainer?.let { container -> (rootView as? FrameLayout)?.removeView(container) }
            stickyContainer = null
            bottomButton = null
            updateListPadding()
            return
        }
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

    /** ui thread: a decode landed - rebind every live view that asked for this key */
    private fun onImageDecoded(cacheKey: String) {
        inFlightDecodes.remove(cacheKey)
        val waiting = imageWaits.remove(cacheKey) ?: return
        val bitmap = imageCache.get(cacheKey) ?: return
        for (view in waiting) {
            if (view.isAttachedToWindow) {
                view.setImageBitmap(bitmap)
                view.visibility = View.VISIBLE
            }
        }
    }

    private fun pluginFile(source: String): File? {
        if (source.isEmpty() || source.contains("..")) return null
        val root = PluginFs.dirFor(session.plugin.id)
        if (root.isEmpty()) return null
        // xgram: an absolute `source` swaps the parent out entirely; canonicalize and require it inside the root
        val rootPath = try {
            File(root).canonicalPath
        } catch (_: Exception) {
            return null
        }
        val file = try {
            File(root, source).canonicalFile
        } catch (_: Exception) {
            return null
        }
        return if (file.path.startsWith(rootPath + File.separator) && file.exists() && file.isFile) file else null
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
