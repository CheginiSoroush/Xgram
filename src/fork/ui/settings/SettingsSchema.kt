package com.xgram.ui.settings

import android.content.Context
import android.util.TypedValue
import android.view.View
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.xgram.XgConfig
import com.xgram.SearchRegistry
import com.xgram.helpers.XgUtils
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Cells.NotificationsCheckCell
import org.telegram.ui.Cells.TextCheckCell
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter

sealed class Row {
    val id: Int = XgUtils.generateId()
    var visible: (() -> Boolean)? = null

    class Toggle(
        val item: XgConfig.BoolItem,
        val titleRes: Int,
        val infoRes: Int,
        val experimental: Boolean,
        val onChange: ((SchemaPageActivity, Boolean) -> Unit)?,
    ) : Row()

    class Choice(
        val item: XgConfig.Item<Int>,
        val titleRes: Int,
        val optionRes: List<Int>,
        val values: IntArray?,
        val onChange: ((SchemaPageActivity) -> Unit)?,
    ) : Row()

    class Link(
        val slug: String,
        val titleRes: Int,
        val icon: Int,
        val value: (() -> CharSequence?)?,
        val badge: (() -> CharSequence?)?,
        val create: () -> SettingsPageActivity,
    ) : Row()

    class Group(
        val slug: String,
        val titleRes: Int,
        val create: (Int) -> ExpandableBoolGroup,
        val infoRes: Int = 0,
        val onChange: ((SchemaPageActivity, List<XgConfig.BoolItem>) -> Unit)? = null,
    ) : Row() {
        val infoId: Int = XgUtils.generateId()
    }

    class Custom(
        val slug: String?,
        val titleRes: Int,
        val build: (SchemaPageActivity, Int) -> UItem,
        val click: (SchemaPageActivity, View) -> Unit,
        val clickAt: ((SchemaPageActivity, View, Float) -> Unit)? = null,
    ) : Row()

    class Reorder(
        val slug: String,
        val titleRes: Int,
        val build: (SchemaPageActivity) -> List<UItem>,
        val save: (SchemaPageActivity, List<UItem>) -> Unit,
    ) : Row()

    class Slider(
        val item: XgConfig.Item<Int>,
        val titleRes: Int,
        val min: Float,
        val max: Float,
        val step: Float,
        val format: (Float) -> String,
        val onReleased: ((SchemaPageActivity) -> Unit)?,
        val onChanged: ((SchemaPageActivity) -> Unit)? = null,
    ) : Row()
}

class Section(
    val headerRes: Int,
    val footerRes: Int,
    val rows: List<Row>,
    val visible: (() -> Boolean)? = null,
    val notice: Boolean = false,
) {
    val id: Int = XgUtils.generateId()
}

class Schema(val slug: String, val titleRes: Int, val iconRes: Int, val sections: List<Section>) {
    val rows: List<Row> get() = sections.flatMap { it.rows }

    private fun entry(slug: String, titleRes: Int, id: Int, visible: (() -> Boolean)? = null) =
        SearchRegistry.Entry(slug, titleRes, id, Schemas.LEGACY_ENTRY_SLUGS[slug].orEmpty(), visible)

    val page: SearchRegistry.Page by lazy {
        SearchRegistry.Page(
            slug = slug,
            titleRes = titleRes,
            iconRes = iconRes,
            factory = { SchemaPageActivity(this) },
            aliases = Schemas.LEGACY_PAGE_SLUGS[slug].orEmpty(),
            autoCollect = false,
            entries = rows.mapNotNull { r ->
                when (r) {
                    is Row.Toggle -> entry(r.item.key.replace('_', '-'), r.titleRes, r.id)
                    is Row.Choice -> entry(r.item.key.replace('_', '-'), r.titleRes, r.id)
                    is Row.Group -> entry(r.slug, r.titleRes, r.id)
                    is Row.Custom -> r.slug?.let { entry(it, r.titleRes, r.id) }
                    is Row.Reorder -> entry(r.slug, r.titleRes, r.id)
                    is Row.Slider -> entry(r.item.key.replace('_', '-'), r.titleRes, r.id)
                    is Row.Link -> entry(r.slug, r.titleRes, r.id, r.visible)
                }
            },
        )
    }
}

class SectionBuilder {
    val rows = ArrayList<Row>()

    fun toggle(
        item: XgConfig.BoolItem,
        titleRes: Int,
        infoRes: Int = 0,
        experimental: Boolean = false,
        visible: (() -> Boolean)? = null,
        onChange: ((SchemaPageActivity, Boolean) -> Unit)? = null,
    ) {
        rows.add(Row.Toggle(item, titleRes, infoRes, experimental, onChange).also { it.visible = visible })
    }

    fun choice(
        item: XgConfig.Item<Int>,
        titleRes: Int,
        options: List<Int>,
        values: IntArray? = null,
        visible: (() -> Boolean)? = null,
        onChange: ((SchemaPageActivity) -> Unit)? = null,
    ) {
        rows.add(Row.Choice(item, titleRes, options, values, onChange).also { it.visible = visible })
    }

    fun link(
        titleRes: Int,
        icon: Int = 0,
        value: (() -> CharSequence?)? = null,
        badge: (() -> CharSequence?)? = null,
        visible: (() -> Boolean)? = null,
        slug: String,
        create: () -> SettingsPageActivity,
    ) {
        rows.add(Row.Link(slug, titleRes, icon, value, badge, create).also { it.visible = visible })
    }

    fun group(
        slug: String,
        titleRes: Int,
        infoRes: Int = 0,
        onChange: ((SchemaPageActivity, List<XgConfig.BoolItem>) -> Unit)? = null,
        create: (Int) -> ExpandableBoolGroup,
    ) {
        rows.add(Row.Group(slug, titleRes, create, infoRes, onChange))
    }

    fun custom(
        slug: String?,
        titleRes: Int,
        visible: (() -> Boolean)? = null,
        build: (SchemaPageActivity, Int) -> UItem,
        click: (SchemaPageActivity, View) -> Unit = { _, _ -> },
        clickAt: ((SchemaPageActivity, View, Float) -> Unit)? = null,
    ) {
        rows.add(Row.Custom(slug, titleRes, build, click, clickAt).also { it.visible = visible })
    }

    fun slider(
        item: XgConfig.Item<Int>,
        titleRes: Int,
        min: Float,
        max: Float,
        step: Float = 1f,
        format: (Float) -> String = { it.toInt().toString() },
        visible: (() -> Boolean)? = null,
        onReleased: ((SchemaPageActivity) -> Unit)? = null,
        onChanged: ((SchemaPageActivity) -> Unit)? = null,
    ) {
        rows.add(Row.Slider(item, titleRes, min, max, step, format, onReleased, onChanged).also { it.visible = visible })
    }

    fun reorder(
        slug: String,
        titleRes: Int,
        build: (SchemaPageActivity) -> List<UItem>,
        save: (SchemaPageActivity, List<UItem>) -> Unit,
    ) {
        rows.add(Row.Reorder(slug, titleRes, build, save))
    }
}

class SchemaBuilder {
    val sections = ArrayList<Section>()

    fun section(
        headerRes: Int = 0,
        footerRes: Int = 0,
        visible: (() -> Boolean)? = null,
        build: SectionBuilder.() -> Unit,
    ) {
        sections.add(Section(headerRes, footerRes, SectionBuilder().apply(build).rows, visible))
    }

    fun notice(textRes: Int) {
        sections.add(Section(0, textRes, emptyList(), notice = true))
    }
}

fun schema(slug: String, titleRes: Int, iconRes: Int, build: SchemaBuilder.() -> Unit): Schema =
    Schema(slug, titleRes, iconRes, SchemaBuilder().apply(build).sections)

class SchemaPageActivity(val schema: Schema = Schemas.CHATS) : SettingsPageActivity() {
    private val reorderSections = mutableListOf<Row.Reorder>()
    private val groups = HashMap<Int, ExpandableBoolGroup>().also { map ->
        schema.rows.filterIsInstance<Row.Group>().forEach { row ->
            val group = row.create(row.id)
            // xgram: persist expansion across activity recreation — keyed by stable schema+group
            // slugs (ids are per-instance random); UI state, deliberately not an exportable config item
            group.expanded = XgConfig.prefs.getBoolean(expandStateKey(row), false)
            map[row.id] = group
        }
    }

    private fun expandStateKey(row: Row.Group): String = "xg.expand." + schema.slug + "." + row.slug

    fun notifyAllAccounts(id: Int) = postNotificationForAllAccounts(id)

    override val expandableGroups: List<ExpandableBoolGroup> get() = groups.values.toList()

    override fun getTitle(): CharSequence = LocaleController.getString(schema.titleRes)

    override fun createView(context: Context): View = super.createView(context).also {
        if (schema.rows.any { it is Row.Reorder }) {
            listView.allowReorder(true)
            listView.setReorderLongPressEnabled(true)
            listView.listenReorder { index, items -> reorderSections.getOrNull(index)?.save?.invoke(this, items) }
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    fun refresh() {
        listView?.adapter?.update(true)
    }

    fun showRestart() = showRestartBulletin()

    fun rebuildSoft() = softRebuild()

    private fun groupInfo(row: Row.Group): UItem? {
        val context = context ?: return null
        val view = remember(row.infoId) {
            TextView(context).apply {
                text = LocaleController.getString(row.infoRes)
                setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f)
                setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText))
                setPadding(AndroidUtilities.dp(22f), AndroidUtilities.dp(6f), AndroidUtilities.dp(22f), AndroidUtilities.dp(12f))
                layoutParams = RecyclerView.LayoutParams(RecyclerView.LayoutParams.MATCH_PARENT, RecyclerView.LayoutParams.WRAP_CONTENT)
            }
        }
        return UItem.asCustom(row.infoId, view)
    }

    fun twoLineCheck(id: Int, titleRes: Int, infoRes: Int, checked: Boolean, experimental: Boolean): UItem =
        mkTwoLineCheckItem(id, titleRes, infoRes, checked, experimental)

    @Suppress("UNCHECKED_CAST")
    fun <T : Any> peek(key: Int): T? = remembered[key] as T?

    fun splitCheck(id: Int, titleRes: Int, infoRes: Int, checked: Boolean): UItem = mkSplitCheckItem(id, titleRes, infoRes, checked)

    private val sliders = HashMap<Int, SliderCell>()
    private val remembered = HashMap<Int, Any>()

    @Suppress("UNCHECKED_CAST")
    fun <T : Any> remember(key: Int, create: () -> T): T = remembered.getOrPut(key, create) as T

    // adapter is null when called detached from collectSearchEntries(); rows that need it contribute nothing
    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter?) {
        reorderSections.clear()
        for (section in schema.sections) {
            if (section.visible?.invoke() == false) continue
            val rows = section.rows.filter { it.visible?.invoke() != false }
            if (rows.isEmpty() && !section.notice) continue
            if (section.headerRes != 0) {
                items.add(UItem.asHeader(section.id, LocaleController.getString(section.headerRes)))
            }
            for (row in rows) addRow(items, adapter, row)
            val footer = if (section.footerRes != 0) LocaleController.getString(section.footerRes) else null
            items.add(UItem.asShadow(footer))
        }
    }

    private fun addRow(items: ArrayList<UItem>, adapter: UniversalAdapter?, row: Row) {
        when (row) {
            is Row.Toggle -> items.add(
                if (row.infoRes != 0 || row.experimental) {
                    mkTwoLineCheckItem(row.id, row.titleRes, row.infoRes, row.item.value, row.experimental, slug = row.item.key.replace('_', '-'))
                } else {
                    UItem.asCheck(row.id, SettingsBadge.title(LocaleController.getString(row.titleRes), slug = row.item.key.replace('_', '-'))).setChecked(row.item.value)
                }
            )

            is Row.Choice -> items.add(
                UItem.asButton(
                    row.id,
                    LocaleController.getString(row.titleRes),
                    LocaleController.getString(row.optionRes[choiceIndex(row)]),
                )
            )

            is Row.Link -> items.add(
                when {
                    row.icon != 0 -> {
                        val title = SettingsBadge.title(LocaleController.getString(row.titleRes), slug = row.slug)
                        val value = row.value?.invoke()
                        if (value != null) mkTwoLineEntry(row.id, row.icon, title, value) else mkSubPageButton(row.id, row.icon, title)
                    }
                    else -> {
                        val title = SettingsBadge.title(LocaleController.getString(row.titleRes), slug = row.slug, detail = row.badge?.invoke())
                        mkSubPageButton(
                            row.id,
                            title,
                            row.value?.invoke(),
                        )
                    }
                }
            )

            is Row.Group -> groups[row.id]?.addTo(items, if (row.infoRes != 0) groupInfo(row) else null) { changed ->
                row.onChange?.invoke(this, changed.map { it.config })
                refresh()
            }
            is Row.Custom -> items.add(row.build(this, row.id))
            is Row.Reorder -> {
                items.add(UItem.asHeader(row.id, LocaleController.getString(row.titleRes)))
                val entries = row.build(this)
                if (entries.isNotEmpty()) {
                    reorderSections.add(row)
                    if (adapter != null) adapter.reorderSectionStart()
                    items.addAll(entries)
                    if (adapter != null) adapter.reorderSectionEnd()
                }
            }
            is Row.Slider -> {
                val context = context ?: return
                val cell = sliders.getOrPut(row.id) {
                    SliderCell(
                        context,
                        min = row.min,
                        max = row.max,
                        defaultValue = row.item.default.toFloat(),
                        initialValue = row.item.value.toFloat(),
                        step = row.step,
                        title = SettingsBadge.title(LocaleController.getString(row.titleRes), slug = row.item.key.replace('_', '-')),
                        format = row.format,
                        onChanged = {
                            row.item.value = it.toInt()
                            row.onChanged?.invoke(this)
                        },
                        onReleased = row.onReleased?.let { f -> { _: Float -> f(this) } },
                    )
                }
                // xgram: the cell caches its initial value; resync from config on every fill so
                // external changes (reset, import, another row/page touching the same key) show
                // up — skipped mid-drag so a live gesture is not fought over
                if (!cell.isDragging && cell.value != row.item.value.toFloat()) {
                    cell.updateValue(row.item.value.toFloat())
                }
                cell.updateColors()
                items.add(UItem.asCustom(row.id, cell))
            }
        }
    }

    private fun choiceIndex(row: Row.Choice): Int {
        val raw = row.values?.indexOf(row.item.value) ?: row.item.value
        return raw.coerceIn(0, row.optionRes.size - 1)
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        for (row in schema.rows) {
            if (row !is Row.Group) continue
            val group = groups[row.id] ?: continue
            if (group.handleClick(item, view) { opt ->
                    if (opt != null) row.onChange?.invoke(this, listOf(opt.config))
                    refresh()
                }) {
                // xgram: header toggle (sectionId == row.id) flips expanded — persist it
                if (item.id == row.id) {
                    XgConfig.prefs.edit().putBoolean(expandStateKey(row), group.expanded).apply()
                }
                return
            }
        }
        val row = schema.rows.firstOrNull { it.id == item.id } ?: return
        when (row) {
            is Row.Toggle -> {
                val new = row.item.toggle()
                (view as? NotificationsCheckCell)?.isChecked = new
                (view as? TextCheckCell)?.isChecked = new
                row.onChange?.invoke(this, new)
            }

            is Row.Choice -> RadioItemOptions.show(
                this, view,
                row.optionRes.map { LocaleController.getString(it) },
                choiceIndex(row),
            ) { which ->
                row.item.value = row.values?.get(which) ?: which
                row.onChange?.invoke(this)
            }

            is Row.Link -> presentFragment(row.create())
            is Row.Custom -> if (row.clickAt != null) row.clickAt.invoke(this, view, x) else row.click(this, view)
            is Row.Slider -> Unit
            is Row.Group -> Unit
            is Row.Reorder -> Unit
        }
    }
}
