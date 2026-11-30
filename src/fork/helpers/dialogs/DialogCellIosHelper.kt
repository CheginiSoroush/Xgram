package com.xgram.helpers.dialogs

import com.xgram.XgConfig
import org.telegram.ui.Cells.DialogCell

object DialogCellIosHelper {

    @JvmStatic
    fun isEnabled(): Boolean = XgConfig.IOS_CHAT_LIST.value

    // xgram: returns true when the cell paddings changed and the layout must be rebuilt
    @JvmStatic
    fun apply(cell: DialogCell, baseStart: Int): Boolean {
        val padding = baseStart + 61
        if (cell.avatarStart == baseStart && cell.messagePaddingStart == padding) return false
        cell.avatarStart = baseStart
        cell.messagePaddingStart = padding
        return true
    }
}
