package com.xgram.ui.glass

import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.RecordingCanvas
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

// xgram: Kotlin port of exteraGram's GlassProgressiveBlur (GPLv3): multi-level RenderNode progressive
// blur for chat headers. Level 0 is the sharp source; each level i >= 1 blurs with sigmas[i - 1] after
// a downsampling pass, masked by a gradient so the levels crossfade along the axis.
@RequiresApi(Build.VERSION_CODES.S)
class GlassProgressiveBlur(sigmasPx: FloatArray) {

    private val sourceNode = RenderNode("progressive-source")
    private val sigmas: FloatArray = sigmasPx
    private val levels: Array<RenderNode?>
    private val downsamples: IntArray
    private val nodeStarts: IntArray
    private val visibleStarts: IntArray
    private val visibleEnds: IntArray
    private val matrix = Matrix()

    private var width = -1
    private var height = -1
    private var vertical = false
    private var edgeAtEnd = false

    init {
        val count = sigmas.size + 1
        levels = arrayOfNulls(count)
        downsamples = IntArray(count)
        nodeStarts = IntArray(count)
        visibleStarts = IntArray(count)
        visibleEnds = IntArray(count)
        for (i in 1 until count) {
            levels[i] = RenderNode("progressive-$i")
            downsamples[i] = max(1, min(MAX_LEVEL_DOWNSAMPLE, (sigmas[i - 1] / 3f).toInt()))
        }
    }

    // xgram: coordinator-facing param is named edgeAtStart; it is a passthrough of extera's
    // edgeAtEnd flag (which end of the axis anchors the fade), the math is unchanged.
    fun setLayout(width: Int, height: Int, vertical: Boolean, edgeAtStart: Boolean) {
        if (this.width == width && this.height == height && this.vertical == vertical && this.edgeAtEnd == edgeAtStart) {
            return
        }
        this.width = width
        this.height = height
        this.vertical = vertical
        this.edgeAtEnd = edgeAtStart
        val axis = if (vertical) height else width
        val cross = if (vertical) width else height
        val last = levels.size - 1
        for (i in 0..last) {
            val a = axisPosition(axis, max(0, i - 1) / last.toFloat())
            val b = axisPosition(axis, min(last, i + 1) / last.toFloat())
            val overlap = if (i < last) 2 * downsamples[i + 1] + 2 else 0
            visibleStarts[i] = max(0, floor(min(a, b)).toInt() - 1 - (if (edgeAtEnd) overlap else 0))
            visibleEnds[i] = min(axis, ceil(max(a, b)).toInt() + 1 + (if (edgeAtEnd) 0 else overlap))
            if (i == 0) {
                continue
            }

            val ds = downsamples[i]
            val margin = ceil(sigmas[i - 1] * 3f).toInt()
            val start = (visibleStarts[i] - margin).coerceAtLeast(0) / ds * ds
            val end = min(axis, visibleEnds[i] + margin)
            nodeStarts[i] = start
            val along = ceil((end - start) / ds.toFloat()).toInt()
            val across = ceil(cross / ds.toFloat()).toInt()

            val level = levels[i] ?: continue
            level.setPosition(0, 0, if (vertical) across else along, if (vertical) along else across)
            level.pivotX = 0f
            level.pivotY = 0f
            level.scaleX = ds.toFloat()
            level.scaleY = ds.toFloat()
            level.translationX = (if (vertical) 0 else start).toFloat()
            level.translationY = (if (vertical) start else 0).toFloat()

            val from = axisPosition(axis, (i - 1) / last.toFloat())
            val to = axisPosition(axis, i / last.toFloat())
            val mask = if (vertical)
                LinearGradient(0f, from, 0f, to, Color.TRANSPARENT, Color.WHITE, Shader.TileMode.CLAMP)
            else
                LinearGradient(from, 0f, to, 0f, Color.TRANSPARENT, Color.WHITE, Shader.TileMode.CLAMP)
            matrix.setTranslate(if (vertical) 0f else -start.toFloat(), if (vertical) -start.toFloat() else 0f)
            matrix.postScale(1f / ds, 1f / ds)
            // xgram: Shader.setLocalMatrix has no matching getter, so Kotlin's synthetic
            // property assignment does not resolve — call the setter directly
            mask.setLocalMatrix(matrix)

            val sigma = sigmas[i - 1] / ds
            val radius = max(0f, (sigma - .5f) / .57735f)
            // xgram: same as above — RenderNode has no public renderEffect getter
            level.setRenderEffect(RenderEffect.createBlendModeEffect(
                RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.MIRROR),
                RenderEffect.createShaderEffect(mask),
                BlendMode.DST_IN))
        }
    }

    private fun axisPosition(axis: Int, fraction: Float): Float {
        return if (edgeAtEnd) axis * (1f - fraction) else axis * fraction
    }

    fun beginRecording(backgroundColor: Int): RecordingCanvas {
        sourceNode.setPosition(0, 0, width, height)
        val canvas = sourceNode.beginRecording()
        canvas.drawColor(backgroundColor or 0xFF000000.toInt())
        return canvas
    }

    fun endRecording() {
        sourceNode.endRecording()
        for (i in 1 until levels.size) {
            val level = levels[i] ?: continue
            val canvas = level.beginRecording()
            val scale = 1f / downsamples[i]
            canvas.scale(scale, scale)
            canvas.translate(if (vertical) 0f else -nodeStarts[i].toFloat(), if (vertical) -nodeStarts[i].toFloat() else 0f)
            canvas.drawRenderNode(sourceNode)
            level.endRecording()
        }
    }

    fun draw(canvas: Canvas) {
        for (i in levels.indices) {
            canvas.save()
            if (vertical) {
                canvas.clipRect(0, visibleStarts[i], width, visibleEnds[i])
            } else {
                canvas.clipRect(visibleStarts[i], 0, visibleEnds[i], height)
            }
            canvas.drawRenderNode(if (i == 0) sourceNode else levels[i]!!)
            canvas.restore()
        }
    }

    fun discard() {
        sourceNode.discardDisplayList()
        for (i in 1 until levels.size) {
            levels[i]?.discardDisplayList()
        }
        width = -1
        height = -1
    }

    companion object {
        @JvmField
        val HEADER_SIGMAS_DP: FloatArray = floatArrayOf(1.5f, 3.5f, 6.5f, 10f)

        private const val MAX_LEVEL_DOWNSAMPLE = 4
    }
}
