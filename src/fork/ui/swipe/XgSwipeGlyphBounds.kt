package com.xgram.ui.swipe

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable

// xgram: rasterizes a drawable into a small sample and measures the visible glyph bounds so
// mixed-size icons can be trimmed to a common optical size inside swipe bubbles
object XgSwipeGlyphBounds {

    private const val SAMPLE_SIZE = 96
    private const val ALPHA_THRESHOLD = 24

    private var sample: Bitmap? = null
    private var sampleCanvas: Canvas? = null
    private var pixels: IntArray? = null

    @JvmStatic
    @Synchronized
    fun measure(drawable: Drawable?): RectF? {
        if (drawable == null) return null
        var bitmap = sample
        var canvas = sampleCanvas
        var px = pixels
        if (bitmap == null || bitmap.isRecycled) {
            bitmap = Bitmap.createBitmap(SAMPLE_SIZE, SAMPLE_SIZE, Bitmap.Config.ARGB_8888)
            canvas = Canvas(bitmap)
            px = IntArray(SAMPLE_SIZE * SAMPLE_SIZE)
            sample = bitmap
            sampleCanvas = canvas
            pixels = px
        }
        val intrinsicWidth = drawable.intrinsicWidth
        val intrinsicHeight = drawable.intrinsicHeight
        val aspect = if (intrinsicWidth > 0 && intrinsicHeight > 0) intrinsicHeight / intrinsicWidth.toFloat() else 1f
        val width = if (aspect <= 1f) SAMPLE_SIZE else Math.max(1, Math.round(SAMPLE_SIZE / aspect))
        val height = if (aspect <= 1f) Math.max(1, Math.round(SAMPLE_SIZE * aspect)) else SAMPLE_SIZE
        bitmap.eraseColor(Color.TRANSPARENT)
        val oldBounds: Rect = drawable.copyBounds()
        drawable.setBounds(0, 0, width, height)
        canvas!!.draw(drawable)
        drawable.bounds = oldBounds
        bitmap.getPixels(px, 0, width, 0, 0, width, height)
        var left = width
        var top = height
        var right = -1
        var bottom = -1
        for (y in 0 until height) {
            val row = y * width
            for (x in 0 until width) {
                if (px[row + x] ushr 24 > ALPHA_THRESHOLD) {
                    if (x < left) left = x
                    if (x > right) right = x
                    if (y < top) top = y
                    if (y > bottom) bottom = y
                }
            }
        }
        if (right < left || bottom < top) return null
        return RectF(left / width.toFloat(), top / height.toFloat(), (right + 1) / width.toFloat(), (bottom + 1) / height.toFloat())
    }

    @JvmStatic
    fun maxUpscale(drawable: Drawable?, drawnWidth: Float): Float {
        if (drawable is BitmapDrawable && drawable.bitmap != null && drawnWidth > 0) {
            return Math.max(1f, drawable.bitmap.width / drawnWidth)
        }
        return Float.MAX_VALUE
    }
}
