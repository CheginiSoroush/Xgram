package com.xgram.helpers.account.export

import android.content.Context
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.BottomSheet
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Cells.CheckBoxCell
import org.telegram.ui.Components.LayoutHelper

// xgram: category picker for the account takeout export; media categories (userpics/stories/music)
// additionally download files, the rest is written as JSON by AccountTakeoutHelper
internal class AccountTakeoutSheet(
    context: Context,
    subtitle: String,
    initialTypes: Int,
    private val onExport: (Int) -> Unit,
) : BottomSheet(context, false) {

    private var types = initialTypes

    private val sheetColor = getThemedColor(Theme.key_dialogBackground)
    private val textColor = getThemedColor(Theme.key_dialogTextBlack)
    private val grayColor = getThemedColor(Theme.key_dialogTextGray2)
    private val accent = getThemedColor(Theme.key_featuredStickers_addButton)
    private val onAccent = getThemedColor(Theme.key_featuredStickers_buttonText)
    private val surface = ColorUtils.blendARGB(sheetColor, textColor, 0.07f)
    private val tonal = ColorUtils.blendARGB(sheetColor, accent, 0.16f)

    private val rows = ArrayList<CheckRow>()

    init {
        setApplyBottomPadding(false)
        setApplyTopPadding(false)
        fixNavigationBar(sheetColor)

        val root = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16f), dp(16f), dp(16f), dp(8f))
        }
        content.addView(buildHeader(context, subtitle), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT))

        content.addView(sectionTitle(context, R.string.XgAccountExport), sectionParams())
        val categoriesCard = card(context)
        val list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

        fun category(label: Int, bit: Int) {
            val row = CheckRow(context, LocaleController.getString(label), has(bit)) { value ->
                types = if (value) types or bit else types and bit.inv()
            }
            rows.add(row)
            list.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 50))
        }
        category(R.string.XgAccountExportPersonalInfo, AccountTakeoutHelper.TYPE_PERSONAL_INFO)
        category(R.string.XgAccountExportDialogs, AccountTakeoutHelper.TYPE_DIALOGS)
        category(R.string.XgAccountExportContacts, AccountTakeoutHelper.TYPE_CONTACTS)
        category(R.string.XgAccountExportSessions, AccountTakeoutHelper.TYPE_SESSIONS)
        category(R.string.XgAccountExportUserpics, AccountTakeoutHelper.TYPE_USERPICS)
        category(R.string.XgAccountExportStories, AccountTakeoutHelper.TYPE_STORIES)
        category(R.string.XgAccountExportMusic, AccountTakeoutHelper.TYPE_MUSIC)
        categoriesCard.addView(list, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT))
        content.addView(categoriesCard, cardParams())
        content.addView(
            infoText(context).apply { text = LocaleController.getString(R.string.XgAccountExportMediaNote) },
            infoParams(),
        )

        val scroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(content)
        }
        root.addView(scroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 0, 1f))
        root.addView(buildActions(context), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT))
        setCustomView(root)
    }

    private fun has(bit: Int) = (types and bit) != 0

    private fun buildHeader(context: Context, subtitle: String): View {
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16f), dp(16f), dp(16f), dp(16f))
            background = rounded(tonal, 28f)
        }
        val top = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        top.addView(ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER
            setImageResource(R.drawable.msg_download)
            colorFilter = PorterDuffColorFilter(onAccent, PorterDuff.Mode.MULTIPLY)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(accent)
            }
        }, LayoutHelper.createLinear(52, 52))

        val titles = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        titles.addView(TextView(context).apply {
            setTextColor(textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20f)
            typeface = AndroidUtilities.bold()
            text = LocaleController.getString(R.string.XgAccountExport)
        })
        titles.addView(TextView(context).apply {
            setTextColor(grayColor)
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f)
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            text = subtitle
        }, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0f, 2f, 0f, 0f))
        top.addView(titles, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 14, 0, 8, 0))

        top.addView(ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER
            setImageResource(R.drawable.msg_close)
            colorFilter = PorterDuffColorFilter(textColor, PorterDuff.Mode.MULTIPLY)
            background = ripple(ColorUtils.blendARGB(tonal, textColor, 0.1f), 18f, ColorUtils.setAlphaComponent(textColor, 40))
            setOnClickListener { dismiss() }
        }, LayoutHelper.createLinear(36, 36))
        header.addView(top)
        return header
    }

    private fun buildActions(context: Context): View {
        val bar = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16f), dp(12f), dp(16f), dp(12f))
            setBackgroundColor(sheetColor)
        }
        bar.addView(View(context).apply {
            setBackgroundColor(Theme.getColor(Theme.key_divider))
        }, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1, 0f, -12f, 0f, 12f))

        bar.addView(TextView(context).apply {
            text = LocaleController.getString(R.string.XgChatExportGo)
            isAllCaps = false
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16f)
            typeface = AndroidUtilities.bold()
            setTextColor(onAccent)
            background = ripple(accent, 26f, ColorUtils.setAlphaComponent(onAccent, 60))
            setOnClickListener {
                if (types == 0) return@setOnClickListener
                dismiss()
                onExport(types)
            }
        }, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 52))
        return bar
    }

    private fun sectionTitle(context: Context, title: Int): View =
        TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f)
            typeface = AndroidUtilities.bold()
            setTextColor(accent)
            text = LocaleController.getString(title)
        }

    private fun sectionParams() = LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 36, 0f, 14f, 0f, 2f)

    private fun cardParams() = LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT)

    private fun infoParams() = LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 8f, 6f, 8f, 0f)

    private fun infoText(context: Context) = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13f)
        setTextColor(grayColor)
    }

    private fun card(context: Context) = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(surface, 22f)
        clipToOutline = true
        outlineProvider = ViewOutlineProvider.BACKGROUND
    }

    private fun rounded(color: Int, radiusDp: Float) = GradientDrawable().apply {
        cornerRadius = dp(radiusDp).toFloat()
        setColor(color)
    }

    private fun ripple(color: Int, radiusDp: Float, rippleColor: Int) =
        Theme.createSimpleSelectorRoundRectDrawable(dp(radiusDp), color, rippleColor)

    private fun dp(value: Float) = AndroidUtilities.dp(value)

    private inner class CheckRow(
        context: Context,
        label: String,
        initial: Boolean,
        private val onChange: (Boolean) -> Unit,
    ) : CheckBoxCell(context, CheckBoxCell.TYPE_CHECK_BOX_ROUND, 21, true, resourcesProvider) {
        var checked = initial
            private set

        init {
            checkBoxRound.setColor(Theme.key_switch2TrackChecked, Theme.key_radioBackground, Theme.key_checkboxCheck)
            setPad(1)
            setText(label, "", initial, false, false)
            foreground = Theme.createSelectorDrawable(Theme.getColor(Theme.key_listSelector), 2)
            setOnClickListener {
                checked = !checked
                setChecked(checked, true)
                onChange(checked)
            }
        }
    }
}
