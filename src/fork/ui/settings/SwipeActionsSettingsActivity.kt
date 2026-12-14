package com.xgram.ui.settings

import android.content.Context
import android.view.View
import com.xgram.XgConfig
import com.xgram.SearchRegistry
import com.xgram.helpers.XgUtils
import com.xgram.ui.swipe.XgSwipeAction
import com.xgram.ui.swipe.XgSwipePreviewCell
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter

class SwipeActionsSettingsActivity : SettingsPageActivity() {

    override fun getTitle(): CharSequence = LocaleController.getString(R.string.XgSwipeActions)

    private var previewCell: XgSwipePreviewCell? = null
    private var enabledSectionId = -1

    override fun createView(context: Context): View {
        previewCell = XgSwipePreviewCell(context)
        return super.createView(context).also {
            listView.allowReorder(true)
            listView.listenReorder { sectionId, sectionItems ->
                if (sectionId != enabledSectionId) return@listenReorder
                val actions = sectionItems.mapNotNull { ID_BY_ROW[it.id] }
                if (actions.isEmpty()) return@listenReorder
                XgSwipeAction.setEnabled(actions)
                previewCell?.updateActions()
            }
        }
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        if (previewCell != null) {
            items.add(UItem.asCustom(ROW_PREVIEW, previewCell!!))
        }
        items.add(UItem.asShadow(LocaleController.getString(R.string.XgSwipeActionsInfo)))

        items.add(
            UItem.asCheck(TOGGLE_MASTER, LocaleController.getString(R.string.XgSwipeActionsMaster))
                .setChecked(XgConfig.SWIPE_ACTIONS_ENABLED.value)
        )
        items.add(UItem.asHeader(LocaleController.getString(R.string.XgSwipeActionsBehavior)))
        items.add(
            UItem.asCheck(TOGGLE_LOOP, LocaleController.getString(R.string.XgSwipeActionsLoop))
                .setChecked(XgConfig.SWIPE_ACTIONS_LOOP.value)
        )
        items.add(
            UItem.asCheck(TOGGLE_REVERSED, LocaleController.getString(R.string.XgSwipeActionsReversed))
                .setChecked(XgConfig.SWIPE_ACTIONS_REVERSED.value)
        )
        items.add(UItem.asShadow(LocaleController.getString(R.string.XgSwipeActionsBehaviorInfo)))

        items.add(UItem.asHeader(LocaleController.getString(R.string.XgSwipeActionsEnabled)))
        val reorderId = adapter?.reorderSectionStart() ?: -1
        for (action in XgSwipeAction.enabled()) {
            val id = ROW_IDS[action] ?: continue
            items.add(UItem.asButton(id, action.iconRes, LocaleController.getString(action.titleRes)))
        }
        adapter?.reorderSectionEnd()
        enabledSectionId = reorderId
        items.add(UItem.asShadow(LocaleController.getString(R.string.XgSwipeActionsOrderInfo)))

        val disabled = XgSwipeAction.disabled()
        if (disabled.isNotEmpty()) {
            items.add(UItem.asHeader(LocaleController.getString(R.string.XgSwipeActionsDisabled)))
            for (action in disabled) {
                val id = ROW_IDS[action] ?: continue
                items.add(UItem.asButton(id, action.iconRes, LocaleController.getString(action.titleRes)))
            }
            items.add(UItem.asShadow(null))
        }
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        when (item.id) {
            TOGGLE_MASTER -> {
                val new = XgConfig.SWIPE_ACTIONS_ENABLED.toggle()
                setCellChecked(view, new)
            }
            TOGGLE_LOOP -> {
                val new = XgConfig.SWIPE_ACTIONS_LOOP.toggle()
                setCellChecked(view, new)
                previewCell?.updateActions()
            }
            TOGGLE_REVERSED -> {
                val new = XgConfig.SWIPE_ACTIONS_REVERSED.toggle()
                setCellChecked(view, new)
            }
            else -> {
                ID_BY_ROW[item.id]?.let { action ->
                    action.setEnabled(!action.isEnabled)
                    previewCell?.updateActions()
                    listView?.adapter?.update(true)
                }
            }
        }
    }

    companion object {
        private val ROW_PREVIEW = XgUtils.generateId()
        private val TOGGLE_MASTER = XgUtils.generateId()
        private val TOGGLE_LOOP = XgUtils.generateId()
        private val TOGGLE_REVERSED = XgUtils.generateId()

        private val ROW_IDS: Map<XgSwipeAction, Int> =
            XgSwipeAction.entries.associateWith { XgUtils.generateId() }
        private val ID_BY_ROW: Map<Int, XgSwipeAction> =
            ROW_IDS.entries.associate { (action, id) -> id to action }

        @JvmField
        val PAGE = SearchRegistry.Page(
            slug = "swipe-actions",
            titleRes = R.string.XgSwipeActions,
            iconRes = R.drawable.xgram_arrow_left_right,
            factory = ::SwipeActionsSettingsActivity,
            entries = listOf(
                SearchRegistry.Entry("swipe-actions-master", R.string.XgSwipeActionsMaster, TOGGLE_MASTER),
                SearchRegistry.Entry("swipe-actions-loop", R.string.XgSwipeActionsLoop, TOGGLE_LOOP),
                SearchRegistry.Entry("swipe-actions-reversed", R.string.XgSwipeActionsReversed, TOGGLE_REVERSED),
                SearchRegistry.Entry("swipe-actions-enabled", R.string.XgSwipeActionsEnabled, TOGGLE_MASTER),
            ),
        )
    }
}
