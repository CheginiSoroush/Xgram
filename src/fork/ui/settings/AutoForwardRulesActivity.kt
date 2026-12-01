package com.xgram.ui.settings

import android.view.View
import com.xgram.helpers.DialogPicker
import com.xgram.helpers.chat.AutoForwardHelper
import com.xgram.helpers.XgDatabaseHelper
import org.telegram.messenger.LocaleController
import org.telegram.messenger.MessagesController
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter

class AutoForwardRulesActivity : SettingsPageActivity() {

    override fun getTitle(): CharSequence = LocaleController.getString(R.string.XgAutoForwardRules)

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        val rules = AutoForwardHelper.getRules(currentAccount)
        if (rules.isNotEmpty()) {
            items.add(UItem.asHeader(LocaleController.getString(R.string.XgAutoForwardRules)))
            rules.forEachIndexed { index, rule ->
                items.add(
                    UItem.asButton(
                        RULE_BASE + index,
                        ruleTitle(rule),
                        ruleSubtitle(rule),
                    )
                )
            }
            items.add(UItem.asShadow(LocaleController.getString(R.string.XgAutoForwardRulesInfo)))
        } else {
            items.add(UItem.asShadow(LocaleController.getString(R.string.XgAutoForwardRulesEmpty)))
        }
        items.add(UItem.asButton(BUTTON_ADD, LocaleController.getString(R.string.XgAutoForwardAdd)))
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        when {
            item.id == BUTTON_ADD -> {
                DialogPicker.pick(this) { source ->
                    DialogPicker.pick(this) { target ->
                        if (target != source) {
                            AutoForwardHelper.addRule(currentAccount, source, target) { ok ->
                                if (ok) refresh() else BulletinFactory.of(this).createSimpleBulletin(R.raw.error, LocaleController.getString(R.string.XgAutoForwardSaveError)).show()
                            }
                        }
                    }
                }
            }

            item.id >= RULE_BASE -> {
                val rule = AutoForwardHelper.getRules(currentAccount).getOrNull(item.id - RULE_BASE) ?: return
                showRowOptions(rule)
            }
        }
    }

    private fun ruleTitle(rule: XgDatabaseHelper.AutoForwardRule): String =
        LocaleController.formatString(R.string.XgAutoForwardRuleRow, dialogName(rule.sourceDialog), dialogName(rule.targetDialog))

    private fun ruleSubtitle(rule: XgDatabaseHelper.AutoForwardRule): String = when {
        !rule.enabled -> LocaleController.getString(R.string.XgAutoForwardOff)
        rule.mediaOnly -> LocaleController.getString(R.string.XgAutoForwardMediaOnly)
        else -> LocaleController.getString(R.string.XgAutoForwardEverything)
    }

    private fun dialogName(dialogId: Long): CharSequence {
        val controller = MessagesController.getInstance(currentAccount)
        if (dialogId > 0) {
            val user = controller.getUser(dialogId)
            if (user != null) return org.telegram.messenger.UserObject.getUserName(user)
        } else {
            val chat = controller.getChat(-dialogId)
            if (chat != null) return chat.title
        }
        return LocaleController.getString(R.string.XgAutoForwardUnknownChat)
    }

    private fun showRowOptions(rule: XgDatabaseHelper.AutoForwardRule) {
        val items = ArrayList<CharSequence>()
        items.add(LocaleController.getString(R.string.XgAutoForwardToggleMedia))
        items.add(LocaleController.getString(if (rule.enabled) R.string.XgAutoForwardDisable else R.string.XgAutoForwardEnable))
        items.add(LocaleController.getString(R.string.Delete))
        val builder = AlertDialog.Builder(context)
        builder.setItems(items.toTypedArray()) { _, which ->
            when (which) {
                0 -> AutoForwardHelper.updateRule(currentAccount, rule.id, !rule.mediaOnly, rule.enabled) { ok -> if (ok) refresh() }
                1 -> AutoForwardHelper.updateRule(currentAccount, rule.id, rule.mediaOnly, !rule.enabled) { ok -> if (ok) refresh() }
                2 -> AutoForwardHelper.removeRule(currentAccount, rule.id) { ok -> if (ok) refresh() }
            }
        }
        showDialog(builder.create())
    }

    private fun refresh() {
        listView?.adapter?.update(true)
    }

    companion object {
        private const val RULE_BASE = 10
        private const val BUTTON_ADD = 1
    }
}
