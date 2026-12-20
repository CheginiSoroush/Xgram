package com.xgram.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import org.telegram.messenger.AndroidUtilities.dp
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.CubicBezierInterpolator
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.ScaleStateListAnimator
import java.util.Locale

// xgram: port of exteraGram's ActionRow (GPLv3): a horizontal row of icon actions under the glass
// message menu; enabled items come first, up to 4, evenly spread over the row.
@SuppressLint("ViewConstructor")
class ActionRow(context: Context, resourcesProvider: Theme.ResourcesProvider?, items: List<ActionRow.ActionItem>) : FrameLayout(context) {

    private val HORIZONTAL_PADDING_DP = 10
    private val ITEM_SIZE_DP = 40
    private val GAP_DP = 8

    private val buttonsView: FrameLayout
    private val currentItems = ArrayList<ActionItem>()

    class ActionItem(
        @JvmField @DrawableRes var icon: Int,
        @JvmField var enabled: Boolean,
        @JvmField var action: View.OnClickListener,
        @JvmField var longAction: View.OnLongClickListener?
    ) {
        constructor(icon: Int, enabled: Boolean, action: View.OnClickListener) : this(icon, enabled, action, null)

        /** optional spoken name; null falls back to a prettified drawable entry name */
        @JvmField var label: String? = null

        override fun equals(o: Any?): Boolean {
            if (this === o) return true
            if (o == null || javaClass != o.javaClass) return false
            val that = o as ActionItem
            return icon == that.icon
        }

        override fun hashCode(): Int = icon
    }

    init {
        buttonsView = object : FrameLayout(context) {
            override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
                for (i in 0 until childCount) {
                    val dist = ((right - left) - dp((HORIZONTAL_PADDING_DP * 2 + ITEM_SIZE_DP * childCount).toFloat())) /
                        (if (childCount - 1 > 0) childCount - 1 else 1)
                    val l = dp((HORIZONTAL_PADDING_DP + ITEM_SIZE_DP * i).toFloat()) + dist * i
                    val t = dp(GAP_DP.toFloat())
                    val child = getChildAt(i)
                    child.layout(l, t, l + child.measuredWidth, t + child.measuredHeight)
                }
            }
        }
        addView(buttonsView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT))

        updateItems(items, resourcesProvider)
    }

    fun updateItems(items: List<ActionItem>, resourcesProvider: Theme.ResourcesProvider?) {
        buttonsView.removeAllViews()
        currentItems.clear()

        val disabledItems = ArrayList<ActionItem>()
        var addedCount = 0

        for (item in items) {
            if (item.enabled && addedCount < 4) {
                addImageButton(getContext(), resourcesProvider, buttonsView, item, addedCount)
                currentItems.add(item)
                addedCount++
            } else {
                disabledItems.add(item)
            }
        }

        for (item in disabledItems) {
            if (addedCount < 4) {
                addImageButton(getContext(), resourcesProvider, buttonsView, item, addedCount)
                currentItems.add(item)
                addedCount++
            } else {
                break
            }
        }
    }

    private fun addImageButton(context: Context, resourcesProvider: Theme.ResourcesProvider?, buttonsView: FrameLayout, item: ActionItem, index: Int) {
        val button = object : ImageView(context) {
            override fun setEnabled(enabled: Boolean) {
                super.setEnabled(enabled)
                alpha = if (enabled) 1f else 0.5f
            }
        }
        ScaleStateListAnimator.apply(button, 0.15f, 1.5f)
        button.scaleType = ImageView.ScaleType.CENTER
        button.isEnabled = item.enabled
        button.setImageDrawable(ContextCompat.getDrawable(context, item.icon)!!.mutate())
        button.colorFilter = PorterDuffColorFilter(
            Theme.getColor(Theme.key_actionBarDefaultSubmenuItemIcon, resourcesProvider),
            PorterDuff.Mode.MULTIPLY
        )
        button.background = Theme.createSelectorDrawable(
            Theme.getColor(Theme.key_dialogButtonSelector, resourcesProvider),
            1,
            dp(ITEM_SIZE_DP / 2f)
        )
        button.setOnClickListener(item.action)
        if (item.longAction != null) {
            button.setOnLongClickListener(item.longAction)
        }
        button.tag = item
        // xgram: icon-only rows must still be speakable; unknown drawables drop out of the a11y tree
        val spoken = item.label ?: a11yLabel(context, item.icon)
        if (spoken.isNotEmpty()) {
            button.contentDescription = spoken
        } else {
            button.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }

        button.alpha = 0f
        button.translationX = dp(12f).toFloat()

        buttonsView.addView(button, LayoutHelper.createFrame(ITEM_SIZE_DP, ITEM_SIZE_DP, Gravity.LEFT or Gravity.TOP))

        button.post {
            button.animate()
                .alpha(if (item.enabled) 1f else 0.5f)
                .translationX(0f)
                .setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT)
                .setStartDelay(100L + index * 35L)
                .setDuration(400L)
                .start()
        }
    }

    /** "msg_user_remove" → "User remove": compile-safe fallback names for screen readers */
    private fun a11yLabel(context: Context, @DrawableRes icon: Int): String {
        val raw = try {
            context.resources.getResourceEntryName(icon)
        } catch (_: Exception) {
            return ""
        }
        return raw.removePrefix("msg_")
            .replace('_', ' ')
            .replaceFirstChar { if (it.isLowerCase()) it.uppercase(Locale.getDefault()) else it.toString() }
    }

    fun isItemPresent(@DrawableRes iconResId: Int): Boolean {
        for (i in 0 until buttonsView.childCount) {
            val child = buttonsView.getChildAt(i)
            if (child is ImageView) {
                val tag = child.tag
                if (tag is ActionItem && tag.icon == iconResId) {
                    return true
                }
            }
        }
        return false
    }

    fun isItemPresent(item: ActionItem): Boolean {
        return currentItems.contains(item)
    }
}
