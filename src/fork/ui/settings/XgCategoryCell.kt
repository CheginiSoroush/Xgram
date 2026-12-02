package com.xgram.ui.settings

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.RecyclerListView
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import org.telegram.ui.Components.UniversalRecyclerView

// xgram: ios-style settings row, a tinted rounded plate with a white glyph, a title and a chevron
class XgCategoryCell(context: Context) : LinearLayout(context) {

    private val chip = FrameLayout(context)
    private val chipDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = AndroidUtilities.dp(9f).toFloat()
    }
    private val icon = ImageView(context)
    private val title = TextView(context)
    private val value = TextView(context)
    private val chevron = ImageView(context)
    private var showDivider = false

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        layoutParams = RecyclerView.LayoutParams(RecyclerView.LayoutParams.MATCH_PARENT, RecyclerView.LayoutParams.WRAP_CONTENT)
        setPaddingRelative(AndroidUtilities.dp(16f), AndroidUtilities.dp(8f), AndroidUtilities.dp(14f), AndroidUtilities.dp(8f))
        setBackground(Theme.getSelectorDrawable(false))
        setWillNotDraw(false)

        chip.background = chipDrawable
        icon.scaleType = ImageView.ScaleType.CENTER_INSIDE
        chip.addView(icon, LayoutHelper.createFrame(24, 24, Gravity.CENTER))
        addView(chip, LayoutHelper.createLinear(30, 30))

        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16f)
        title.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText))
        title.isSingleLine = true
        title.ellipsize = TextUtils.TruncateAt.END
        addView(title, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f))

        value.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f)
        value.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText))
        value.isSingleLine = true
        value.ellipsize = TextUtils.TruncateAt.END
        value.visibility = GONE
        addView(value, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 8f, 0f, 8f, 0f))

        chevron.setImageResource(R.drawable.msg_arrowright)
        chevron.scaleX = if (LocaleController.isRTL) -1f else 1f // plain bitmap, never auto-mirrored
        chevron.colorFilter = PorterDuffColorFilter(Theme.getColor(Theme.key_windowBackgroundWhiteGrayIcon), PorterDuff.Mode.MULTIPLY)
        chevron.visibility = VISIBLE
        addView(chevron, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 8f, 0f, 0f, 0f))
    }

    fun bind(iconRes: Int, plate: Int, titleText: CharSequence, valueText: CharSequence?, divider: Boolean) {
        icon.setImageResource(iconRes)
        icon.setColorFilter(Color.WHITE)
        chipDrawable.setColor(plate)
        title.text = titleText
        if (valueText.isNullOrEmpty()) {
            value.visibility = GONE
        } else {
            value.text = valueText
            value.visibility = VISIBLE
        }
        val rtl = LocaleController.isRTL
        chevron.scaleX = if (rtl) -1f else 1f
        // xgram: physical margins, flipped by hand so the chip-text gap survives rtl
        val chipLp = chip.layoutParams as LinearLayout.LayoutParams
        chipLp.leftMargin = if (rtl) AndroidUtilities.dp(14f) else 0
        chipLp.rightMargin = if (rtl) 0 else AndroidUtilities.dp(14f)
        chip.layoutParams = chipLp
        showDivider = divider
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (showDivider) drawRowDivider(canvas, 60f)
    }

    class Factory : UItem.UItemFactory<XgCategoryCell>() {
        override fun createView(
            context: Context,
            listView: RecyclerListView?,
            currentAccount: Int,
            classGuid: Int,
            resourcesProvider: Theme.ResourcesProvider?,
        ): XgCategoryCell = XgCategoryCell(context)

        override fun bindView(view: View, item: UItem, divider: Boolean, adapter: UniversalAdapter?, listView: UniversalRecyclerView?) {
            view.id = item.id
            (view as XgCategoryCell).bind(item.iconResId, item.`object` as? Int ?: 0, item.text ?: "", item.textValue, divider)
        }

        companion object {
            private var ready = false

            @JvmStatic
            fun of(id: Int, iconRes: Int, plate: Int, title: CharSequence, value: CharSequence? = null): UItem {
                if (!ready) {
                    UItem.UItemFactory.setup(Factory())
                    ready = true
                }
                return UItem.ofFactory(Factory::class.java).also {
                    it.id = id
                    it.iconResId = iconRes
                    it.`object` = plate
                    it.text = title
                    it.textValue = value
                }
            }
        }
    }
}
