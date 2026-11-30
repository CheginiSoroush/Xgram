package com.xgram.ui.settings

import android.view.View
import com.xgram.helpers.XgUtils
import com.xgram.helpers.ai.AiRolesHelper
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter

class AiRolesSettingsActivity : SettingsPageActivity() {

    override fun getTitle(): CharSequence = LocaleController.getString(R.string.XgAiRoles)

    override fun onResume() {
        super.onResume()
        listView?.adapter?.update(true)
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        items.add(
            UItem.asTopView(
                LocaleController.getString(R.string.XgAiRoles),
                LocaleController.getString(R.string.XgAiRolesSubtitle),
                "RestrictedEmoji",
                "📝",
            )
        )
        items.add(UItem.asButton(BUTTON_ADD, R.drawable.xgram_add_ai_role, LocaleController.getString(R.string.XgAiRoleAdd)))
        items.add(UItem.asShadow(null))

        val activeId = AiRolesHelper.activeRole()?.id
        for ((index, role) in AiRolesHelper.roles().withIndex()) {
            val tags = if (role.id == activeId) listOf(LocaleController.getString(R.string.XgAiRoleTagActive)) else emptyList()
            items.add(
                UItem.asButton(
                    ROLE_BASE + index,
                    R.drawable.xgram_sparkles,
                    role.text.ifBlank { LocaleController.getString(R.string.XgAiRoleNew) },
                    tags.joinToString(" • "),
                )
            )
        }
        items.add(UItem.asShadow(null))
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        if (item.id == BUTTON_ADD) {
            presentFragment(AiRoleEditActivity(null))
        } else if (item.id >= ROLE_BASE) {
            AiRolesHelper.roles().getOrNull(item.id - ROLE_BASE)?.let { presentFragment(AiRoleEditActivity(it.id)) }
        }
    }

    companion object {
        private val BUTTON_ADD = XgUtils.generateId()
        private const val ROLE_BASE = 27000
    }
}
