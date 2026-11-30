package com.xgram.helpers.theme

import android.graphics.drawable.Drawable
import com.xgram.XgConfig
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable
import java.util.WeakHashMap

object GlassGlareHelper {
    private val drawables = WeakHashMap<Drawable, Int>()

    val mode: Int
        get() = when {
            XgConfig.DISABLE_GLASS_GLARE.value -> 0
            XgConfig.GLASS_GLARE_SOLID.value -> 2
            else -> 1
        }

    fun setMode(mode: Int) {
        if (mode !in 0..2 || mode == this.mode) return
        XgConfig.DISABLE_GLASS_GLARE.value = mode == 0
        XgConfig.GLASS_GLARE_SOLID.value = mode == 2
        for (drawable in drawables.keys.toList()) {
            if (drawable is BlurredBackgroundDrawable) drawable.updateColors()
            drawables[drawable] = mode
            drawable.invalidateSelf()
        }
    }

    @JvmStatic
    fun isSolid(): Boolean = XgConfig.GLASS_GLARE_SOLID.value

    @JvmStatic
    fun invalidateLiquidGlass() {
        for (drawable in drawables.keys.toList()) {
            if (drawable is BlurredBackgroundDrawable) drawable.updateColors()
            drawable.invalidateSelf()
        }
    }

    @JvmStatic
    fun register(drawable: Drawable) {
        drawables[drawable] = mode
    }
}
