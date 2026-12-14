package com.xgram.ui.glass

import android.graphics.Canvas
import android.graphics.RectF
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import org.telegram.messenger.AndroidUtilities.dp
import org.telegram.messenger.AndroidUtilities.dpf2
import org.telegram.messenger.LiteMode
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.ActionBarPopupWindow
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.ScrimOptions
import org.telegram.ui.Components.blur3.BlurredBackgroundDrawableViewFactory
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable
import org.telegram.ui.Components.blur3.drawable.color.BlurredBackgroundProvider
import org.telegram.ui.Components.blur3.drawable.color.BlurredBackgroundProviderBuilder
import org.telegram.ui.Components.blur3.drawable.color.impl.BlurredBackgroundProviderImpl
import org.telegram.ui.Components.blur3.utils.Blur3Utils
import org.telegram.utils.glass.source.GlassSourceBitmap
import kotlin.math.roundToInt

// xgram: port of exteraGram's GlassMenuHelper (GPLv3) against XgConfig and the upstream 13.4.6 APIs.
// xgram: extera's applyToReactions(ReactionsContainerLayout.setGlassBackground) is omitted —
// ReactionsContainerLayout has no setGlassBackground on our base (degraded).
object XgGlassMenuHelper {

    const val MENU_RADIUS_DP = 12
    const val MENU_PADDING_DP = 8

    fun captureBlur(source: GlassSourceBitmap, factory: BlurredBackgroundDrawableViewFactory, root: View) {
        ScrimOptions.makeGlobalBlurBitmaps { _, bitmapMenu ->
            source.setBitmap(bitmapMenu)
            Blur3Utils.checkBitmapSourceMatrixScale(source, root)
            factory.invalidateAllLinkedViews()
        }
    }

    fun isEnabled(resourcesProvider: Theme.ResourcesProvider?): Boolean =
        XgGlassUiHelper.glassEnabled(resourcesProvider)

    fun isEnabled(currentAccount: Int, resourcesProvider: Theme.ResourcesProvider?): Boolean =
        XgGlassUiHelper.glassEnabled(currentAccount, resourcesProvider)

    fun createPanelBackground(factory: BlurredBackgroundDrawableViewFactory, resourcesProvider: Theme.ResourcesProvider?, view: View): BlurredBackgroundDrawable {
        return factory.create(view, true)
            .setColorProvider(scrimMenuBackground(resourcesProvider))
            .setRadius(dp(MENU_RADIUS_DP.toFloat()).toFloat())
            .setPadding(dp(MENU_PADDING_DP.toFloat()))
            .setHasPadding(true)
    }

    fun createFill(factory: BlurredBackgroundDrawableViewFactory, resourcesProvider: Theme.ResourcesProvider?, view: View): BlurredBackgroundDrawable {
        return factory.create(view, true)
            .setColorProvider(scrimMenuBackgroundFill(resourcesProvider))
    }

    fun applyToPopup(factory: BlurredBackgroundDrawableViewFactory, resourcesProvider: Theme.ResourcesProvider?, popupLayout: ActionBarPopupWindow.ActionBarPopupWindowLayout) {
        popupLayout.setBackground(createPanelBackground(factory, resourcesProvider, popupLayout))
        // xgram: our 13.4.6 base has no ActionBarPopupWindowLayout.setGlassBackgroundFactory and no
        // PopupSwipeBackLayout.setForegroundDrawable — setBackground with the blurred drawable is the
        // whole glass background here; extera's swipe-back blurred fill is dropped (degraded).
        // View.setBackground routes into ActionBarPopupWindowLayout.setBackgroundDrawable.
    }

    fun applyToReusedMenu(factory: BlurredBackgroundDrawableViewFactory, source: GlassSourceBitmap, resourcesProvider: Theme.ResourcesProvider?, popupLayout: ActionBarPopupWindow.ActionBarPopupWindowLayout?, root: View, glass: Boolean) {
        applyToReusedMenu(factory, resourcesProvider, popupLayout, glass)
        if (popupLayout != null && glass) {
            captureBlur(source, factory, root)
        }
    }

    fun applyToReusedMenu(factory: BlurredBackgroundDrawableViewFactory, resourcesProvider: Theme.ResourcesProvider?, popupLayout: ActionBarPopupWindow.ActionBarPopupWindowLayout?, glass: Boolean) {
        if (popupLayout == null) {
            return
        }
        if (glass) {
            applyToPopup(factory, resourcesProvider, popupLayout)
            applyToGaps(popupLayout, XgGlassUiHelper.separatorColor(true, resourcesProvider))
        } else {
            // restore popup
            // xgram: no setGlassBackgroundFactory to clear on this base (not present upstream)
            popupLayout.setBackgroundDrawable(ContextCompat.getDrawable(popupLayout.context, R.drawable.popup_fixed_alert4)!!.mutate())
            popupLayout.setBackgroundColor(Theme.getColor(Theme.key_actionBarDefaultSubmenuBackground, resourcesProvider))
            applyToGaps(popupLayout, XgGlassUiHelper.separatorColor(false, resourcesProvider), true)
        }
    }

    fun applyToGaps(view: View, color: Int) {
        applyToGaps(view, color, false)
    }

    fun applyToGaps(view: View, color: Int, dividerVisible: Boolean) {
        if (view is ActionBarPopupWindow.GapView) {
            view.setColor(color)
            // xgram: upstream GapView has no setDividerVisible — divider visibility is fixed there (degraded)
        } else if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                applyToGaps(view.getChildAt(i), color, dividerVisible)
            }
        }
    }

    fun draw(drawable: BlurredBackgroundDrawable, canvas: Canvas, rect: RectF, radius: Float, alpha: Int) {
        draw(drawable, canvas, rect, radius, alpha, 0f, 0f)
    }

    fun draw(drawable: BlurredBackgroundDrawable, canvas: Canvas, rect: RectF, radius: Float, alpha: Int, offsetX: Float, offsetY: Float) {
        val shifted = offsetX != 0f || offsetY != 0f
        if (shifted) {
            canvas.save()
            canvas.translate(-offsetX, -offsetY)
        }
        drawable.setRadius(radius)
        drawable.setAlpha(alpha)
        drawable.setBounds(
            (rect.left + offsetX).roundToInt(), (rect.top + offsetY).roundToInt(),
            (rect.right + offsetX).roundToInt(), (rect.bottom + offsetY).roundToInt())
        drawable.draw(canvas)
        if (shifted) {
            canvas.restore()
        }
    }

    // xgram: XgGlassUiHelper.drawOutline is not called inside extera's GlassMenuHelper either —
    // it belongs to the menu draw path (chat view paints the outline around this background);
    // use XgGlassUiHelper.drawOutline there, driven by XgConfig.GLASS_OUTLINE_STYLE.

    private fun scrimMenuGlass(resourcesProvider: Theme.ResourcesProvider?): BlurredBackgroundProviderBuilder {
        return BlurredBackgroundProviderBuilder(resourcesProvider)
            .setBackgroundColor { _, isDark ->
                // xgram: extera resolved this color without its provider; passing it keeps themed windows correct
                val color = Theme.getColor(Theme.key_actionBarDefaultSubmenuBackground, resourcesProvider)
                if (!LiteMode.isEnabled(LiteMode.FLAG_CHAT_BLUR)) {
                    color
                } else {
                    Theme.multAlpha(color, if (isDark) 0.85f else 0.825f)
                }
            }
            .setStrokeColorTop(0, 0)
            .setStrokeColorBottom(0, 0)
            // xgram: upstream builder has no setStrokeColorFull — only top/bottom stroke colors exist
            .setStrokeWidth(0f, 0f)
    }

    fun scrimMenuBackground(resourcesProvider: Theme.ResourcesProvider?): BlurredBackgroundProvider {
        return scrimMenuGlass(resourcesProvider)
            .setShadowColor(0x26000000, 0)
            .setShadowLayer(dpf2(4f), 0f, 0f)
            // xgram: upstream builder has no setShadowAlwaysVisible
            .build()
    }

    fun scrimMenuBackgroundFill(resourcesProvider: Theme.ResourcesProvider?): BlurredBackgroundProvider {
        return scrimMenuGlass(resourcesProvider)
            .setShadowColor(0, 0)
            .build()
    }
}
