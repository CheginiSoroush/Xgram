package com.xgram.ui.glass

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.xgram.XgConfig
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.blur3.drawable.color.impl.BlurredBackgroundProviderImpl
import kotlin.math.min

// xgram: port of exteraGram's GlassUiHelper (GPLv3) against XgConfig instead of ExteraConfig
object XgGlassUiHelper {

    const val SIDE_PADDING_DP = 12
    const val PILL_SIDE_MARGIN_DP = SIDE_PADDING_DP - 9.66f
    const val TITLE_START_GAP_DP = 24
    const val TITLE_START_NO_BACK_DP = 12
    const val TITLE_TEXT_SIZE_CENTERED = 18
    const val TITLE_TEXT_SIZE_START = 19

    @JvmField
    val HEADER_FADE_ALPHAS = floatArrayOf(1f, .89f, .67f, .43f, .19f, .05f, 0f)

    @JvmField
    val HEADER_FADE_POSITIONS = floatArrayOf(0f, .3f, .5f, .68f, .84f, .94f, 1f)

    const val SOLID_STROKE_COLOR = 0x26FFFFFF

    const val GAP_ALPHA_LIGHT = 0.06f
    const val GAP_ALPHA_DARK = 0.03f

    private val solidPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val solidRect = RectF()

    init {
        solidPaint.style = Paint.Style.STROKE
    }

    /** GLARE returns false (the caller keeps its own glare pass); SOLID draws the stroke and returns true; HIDDEN returns true. */
    fun drawOutline(c: Canvas, shape: Path?, r: RectF, radius: Float, alpha: Float): Boolean {
        val style = XgConfig.GLASS_OUTLINE_STYLE.value
        if (style == XgConfig.GLASS_OUTLINE_GLARE) return false
        if (style != XgConfig.GLASS_OUTLINE_SOLID || alpha <= 0.004f) return true
        solidPaint.color = Theme.multAlpha(SOLID_STROKE_COLOR, alpha.coerceAtMost(1f))
        if (shape == null) {
            solidPaint.strokeWidth = 1f
            solidRect.set(r)
            solidRect.inset(0.5f, 0.5f)
            val rr = (radius.coerceAtMost(min(r.width(), r.height()) / 2f) - 0.5f).coerceAtLeast(0f)
            c.drawRoundRect(solidRect, rr, rr, solidPaint)
        } else {
            solidPaint.strokeWidth = 2f
            val save = c.save()
            c.clipPath(shape)
            c.drawPath(shape, solidPaint)
            c.restoreToCount(save)
        }
        return true
    }

    fun glassEnabled(resourcesProvider: Theme.ResourcesProvider?): Boolean =
        XgConfig.GLASS_MESSAGE_MENU.value && BlurredBackgroundProviderImpl.checkBlurEnabled(resourcesProvider)

    fun glassEnabled(currentAccount: Int, resourcesProvider: Theme.ResourcesProvider?): Boolean =
        XgConfig.GLASS_MESSAGE_MENU.value && BlurredBackgroundProviderImpl.checkBlurEnabled(currentAccount, resourcesProvider)

    fun separatorColor(glass: Boolean, resourcesProvider: Theme.ResourcesProvider?): Int {
        if (!glass) {
            return Theme.getColor(Theme.key_actionBarDefaultSubmenuSeparator, resourcesProvider)
        }
        val dark = resourcesProvider?.isDark() ?: Theme.isCurrentThemeDark()
        return Theme.multAlpha(
            Theme.getColor(Theme.key_actionBarDefaultSubmenuItem, resourcesProvider),
            if (dark) GAP_ALPHA_DARK else GAP_ALPHA_LIGHT
        )
    }
}
