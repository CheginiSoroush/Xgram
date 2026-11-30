package com.xgram.helpers.ai

import com.xgram.XgConfig
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import java.util.UUID

object AiRolesHelper {

    @JvmStatic
    fun roles(): List<AiRole> {
        seedDefaults()
        return XgConfig.AI_ROLES.value
    }

    // xgram: one-time starter set; never re-added after the user deletes or edits roles
    private fun seedDefaults() {
        if (XgConfig.AI_ROLES_SEEDED.value) return
        XgConfig.AI_ROLES_SEEDED.value = true
        if (XgConfig.AI_ROLES.value.isNotEmpty()) return
        val defaults = listOf(
            AiRole(
                newRoleId(),
                LocaleController.getString(R.string.XgAiRolesAssistant),
                "You are a helpful, precise assistant. Follow the instruction exactly, reply in the same language as the user's text, and add no preamble or commentary.",
            ),
            AiRole(
                newRoleId(),
                LocaleController.getString(R.string.XgAiRoleDefaultEditor),
                "You are a meticulous copy editor. Keep the author's meaning, voice and formatting; fix mistakes and improve clarity and flow without adding new facts or changing the tone.",
            ),
            AiRole(
                newRoleId(),
                LocaleController.getString(R.string.XgAiRoleDefaultConcise),
                "You write short, direct text. Cut filler and repetition, keep every essential fact, use plain words and short sentences, and reply in the same language as the input.",
            ),
        )
        XgConfig.AI_ROLES.value = defaults
        XgConfig.AI_ACTIVE_ROLE.value = defaults.first().id
    }

    @JvmStatic
    fun activeRole(): AiRole? {
        val list = roles()
        if (list.isEmpty()) return null
        val activeId = XgConfig.AI_ACTIVE_ROLE.value
        return list.firstOrNull { it.id == activeId } ?: list.first()
    }

    @JvmStatic
    fun activeRoleText(): String = activeRole()?.text.orEmpty()

    @JvmStatic
    fun setActiveRole(id: String) {
        XgConfig.AI_ACTIVE_ROLE.value = id
    }

    @JvmStatic
    fun upsertRole(role: AiRole) {
        val list = roles().toMutableList()
        val index = list.indexOfFirst { it.id == role.id }
        if (index >= 0) list[index] = role else list.add(role)
        XgConfig.AI_ROLES.value = list
        if (XgConfig.AI_ACTIVE_ROLE.value.isBlank()) XgConfig.AI_ACTIVE_ROLE.value = role.id
    }

    @JvmStatic
    fun deleteRole(id: String) {
        XgConfig.AI_ROLES.value = roles().filterNot { it.id == id }
        if (XgConfig.AI_ACTIVE_ROLE.value == id) {
            XgConfig.AI_ACTIVE_ROLE.value = roles().firstOrNull()?.id.orEmpty()
        }
    }

    @JvmStatic
    fun newRoleId(): String = UUID.randomUUID().toString()
}
