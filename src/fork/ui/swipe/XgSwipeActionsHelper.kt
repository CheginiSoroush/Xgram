package com.xgram.ui.swipe

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import android.graphics.Region
import android.graphics.drawable.Drawable
import android.os.Looper
import android.util.SparseArray
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.math.MathUtils
import androidx.dynamicanimation.animation.FloatValueHolder
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import com.xgram.XgConfig
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.DocumentObject
import org.telegram.messenger.Emoji
import org.telegram.messenger.ImageLocation
import org.telegram.messenger.ImageReceiver
import org.telegram.messenger.MediaDataController
import org.telegram.tgnet.TLRPC
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.AnimatedEmojiDrawable
import org.telegram.ui.Components.AnimatedFloat
import org.telegram.ui.Components.CubicBezierInterpolator

// xgram: swipe actions engine (ported from exteraGram's SwipeActionsHelper) — draws the
// vertical icon-bubble path next to the sliding message and scrubs through the enabled
// actions while the finger drags horizontally
class XgSwipeActionsHelper(
    private val parent: View,
    private val resourcesProvider: Theme.ResourcesProvider?,
) {

    private val actions = ArrayList<XgSwipeAction>()
    private val icons = SparseArray<Drawable>()
    private val spareIcons = SparseArray<Drawable>()
    private val iconFits = SparseArray<Float>()

    private val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = AndroidUtilities.dpf2(2f)
    }
    private val outlineDarkenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = AndroidUtilities.dpf2(2f)
    }
    private val path = Path()
    private val rect = RectF()

    private var iconFilter: ColorFilter? = null
    private var iconFilterColor = 0

    private var framePaint: Paint? = null
    private var frameGradient = false
    private var frameDark = false

    private var reactionDrawable: Drawable? = null
    private var animatedReaction: AnimatedEmojiDrawable? = null
    private var animatedReactionId = 0L
    private var reactionImage: ImageReceiver? = null
    private var reactionEmojicon: String? = null

    private val liveAlpha = AnimatedFloat(this::invalidate, 0L, 280L, CubicBezierInterpolator.EASE_OUT)

    private val position = FloatValueHolder(0f)
    private val positionSpring = SpringAnimation(position)
        .setSpring(SpringForce(0f)
            .setStiffness(430f)
            .setDampingRatio(.55f))
        .addUpdateListener { _, _, _ -> invalidate() }

    private val visibility = FloatValueHolder(0f)
    private val visibilitySpring = SpringAnimation(visibility)
        .setMinValue(0f)
        .setMaxValue(SPRING)
        .setSpring(SpringForce(0f)
            .setStiffness(SpringForce.STIFFNESS_MEDIUM)
            .setDampingRatio(SpringForce.DAMPING_RATIO_NO_BOUNCY))
        .addUpdateListener { _, _, _ -> invalidate() }

    private val fill = FloatValueHolder(0f)
    private val fillSpring = SpringAnimation(fill)
        .setMinValue(0f)
        .setSpring(SpringForce(0f)
            .setStiffness(400f)
            .setDampingRatio(SpringForce.DAMPING_RATIO_MEDIUM_BOUNCY))
        .addUpdateListener { _, _, _ -> invalidate() }

    private val ring = FloatValueHolder(0f)
    private val ringSpring = SpringAnimation(ring)
        .setMinValue(0f)
        .setSpring(SpringForce(0f)
            .setStiffness(200f)
            .setDampingRatio(SpringForce.DAMPING_RATIO_NO_BOUNCY))
        .addUpdateListener { _, _, _ -> invalidate() }

    private var beyondMax = false
    private var looped = false
    private var reversed = false
    private var selected = 0
    private var slot = 0
    private var armed = false
    private var stepped = false
    private var scrubbing = false
    private var anchorY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var driftX = 0f
    private var driftY = 0f
    private var direction = 0

    private fun invalidate() {
        parent.invalidate()
    }

    fun setReaction(account: Int, emojicon: String?, documentId: Long) {
        if (documentId != 0L) {
            if (animatedReactionId != documentId) {
                detach()
                animatedReaction = AnimatedEmojiDrawable.make(account, AnimatedEmojiDrawable.CACHE_TYPE_MESSAGES, documentId)
                animatedReaction!!.addView(parent)
                animatedReactionId = documentId
            }
            reactionDrawable = animatedReaction
            return
        }
        val available = emojicon?.let { MediaDataController.getInstance(account).reactionsMap[it] }
        if (available != null && available.center_icon != null) {
            if (reactionImage == null || reactionEmojicon != emojicon) {
                detach()
                val image = ImageReceiver(parent)
                image.ignoreNotifications = true
                image.onAttachedToWindow()
                image.setImage(
                    ImageLocation.getForDocument(available.center_icon), "40_40_lastreactframe",
                    DocumentObject.getSvgThumb(available.static_icon, Theme.key_windowBackgroundGray, 1f), "webp", available, 1
                )
                reactionImage = image
                reactionEmojicon = emojicon
            }
            return
        }
        detach()
        reactionDrawable = emojicon?.let { Emoji.getEmojiDrawable(it) }
    }

    fun detach() {
        animatedReaction?.let {
            it.removeView(parent)
            animatedReaction = null
            animatedReactionId = 0
        }
        reactionImage?.let {
            it.onDetachedFromWindow()
            reactionImage = null
            reactionEmojicon = null
        }
        reactionDrawable = null
    }

    fun start(available: List<XgSwipeAction>) {
        actions.clear()
        actions.addAll(available)
        looped = XgConfig.SWIPE_ACTIONS_LOOP.value
        reversed = XgConfig.SWIPE_ACTIONS_REVERSED.value
        selected = 0
        slot = 0
        armed = false
        stepped = false
        scrubbing = false
        liveAlpha.set(0f, true)
        anchorY = 0f
        driftX = 0f
        driftY = 0f
        direction = 0
        positionSpring.cancel()
        positionSpring.spring.finalPosition = 0f
        position.value = 0f
        visibilitySpring.cancel()
        visibilitySpring.spring.finalPosition = 0f
        visibility.value = 0f
        fillSpring.cancel()
        fillSpring.spring.finalPosition = 0f
        fill.value = 0f
        ringSpring.cancel()
        ringSpring.spring.finalPosition = 0f
        ring.value = 0f
        beyondMax = false
    }

    fun size(): Int = actions.size

    val selectedAction: XgSwipeAction?
        get() = if (selected >= 0 && selected < actions.size) actions[selected] else null

    fun update(offsetX: Float, x: Float, y: Float) {
        if (actions.size < 2) {
            return
        }
        if (Math.abs(offsetX) < AndroidUtilities.dp(TRIGGER_DP.toFloat())) {
            armed = false
            scrubbing = false
            return
        }
        if (!armed) {
            armed = true
            lastX = x
            lastY = y
            driftX = 0f
            driftY = 0f
            return
        }
        val movedX = Math.abs(x - lastX)
        val movedY = y - lastY
        lastX = x
        lastY = y
        if (!scrubbing) {
            driftX = driftX * .7f + movedX * .3f
            driftY = driftY * .7f + Math.abs(movedY) * .3f
            if (driftY < AndroidUtilities.dp(.5f) || driftY <= driftX * 1.5f) {
                return
            }
            scrubbing = true
            anchorY = y
            return
        }
        val travel = (y - anchorY) * (if (direction < 0) -1f else 1f) * (if (reversed) -1f else 1f)
        val threshold = AndroidUtilities.dp(if (stepped) STEP else FIRST_STEP)
        if (travel >= threshold) {
            anchorY = y
            stepped = true
            if (looped || selected < actions.size - 1) {
                move(1)
            }
        } else if (travel <= -threshold) {
            anchorY = y
            stepped = true
            if (looped || selected > 0) {
                move(-1)
            }
        }
    }

    private fun chooseDirection(centerY: Float): Int {
        val needed = AndroidUtilities.dp(FIRST_STEP) + (actions.size - 2) * AndroidUtilities.dp(STEP)
        val below = parent.height - centerY
        return if (below >= needed || below >= centerY) 1 else -1
    }

    fun select(index: Int) {
        scrubbing = true
        if (index != selected && index >= 0 && index < actions.size) {
            var delta = index - selected
            if (looped) {
                delta = Math.floorMod(delta, actions.size)
                if (delta > actions.size / 2) {
                    delta -= actions.size
                }
            }
            selected = index
            slot += delta
            positionSpring.spring.finalPosition = (slot * SPRING)
            positionSpring.start()
            invalidate()
        }
    }

    fun remove(action: XgSwipeAction): Boolean {
        if (scrubbing || actions.size < 2) {
            return false
        }
        val index = actions.indexOf(action)
        if (index < 0 || index == selected && visibility.value != 0f) {
            return false
        }
        actions.removeAt(index)
        if (selected >= actions.size) {
            selected = actions.size - 1
            slot = selected
            positionSpring.cancel()
            positionSpring.spring.finalPosition = (selected * SPRING)
            position.value = (selected * SPRING)
        }
        invalidate()
        return true
    }

    private fun move(delta: Int) {
        slot += delta
        selected = Math.floorMod(slot, actions.size)
        try {
            parent.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING)
        } catch (_: Exception) {
        }
        positionSpring.spring.finalPosition = (slot * SPRING)
        positionSpring.start()
        invalidate()
    }

    fun draw(canvas: Canvas, translationX: Float, out: Boolean, centerY: Float, bubbleRight: Float) {
        if (actions.isEmpty() || Thread.currentThread() != Looper.getMainLooper().thread) {
            return
        }
        if (direction == 0) {
            direction = chooseDirection(centerY)
        }
        val backgroundPaint = Theme.getThemePaint(Theme.key_paint_chatActionBackground, resourcesProvider)
        val darkenPaint = Theme.chat_actionBackgroundGradientDarkenPaint
        if (outlinePaint.color != backgroundPaint.color) {
            outlinePaint.color = backgroundPaint.color
        }
        if (outlineDarkenPaint.color != darkenPaint.color) {
            outlineDarkenPaint.color = darkenPaint.color
        }
        if (outlinePaint.shader !== backgroundPaint.shader) {
            outlinePaint.shader = backgroundPaint.shader
        }
        if (outlineDarkenPaint.shader !== darkenPaint.shader) {
            outlineDarkenPaint.shader = darkenPaint.shader
        }

        framePaint = backgroundPaint
        frameGradient = resourcesProvider != null && resourcesProvider.hasGradientService()
        frameDark = ColorUtils.calculateLuminance(Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider)) <= .5f

        val wasDarkenColor = outlineDarkenPaint.color
        val fillProgress = fill.value / SPRING
        if (fillProgress > 1) {
            beyondMax = true
        }
        if (visibility.value == 0f) {
            fillSpring.cancel()
            fillSpring.spring.finalPosition = 0f
            fill.value = 0f
            ringSpring.cancel()
            ringSpring.spring.finalPosition = 0f
            ring.value = 0f
            beyondMax = false
        }

        val filled = fillSpring.spring.finalPosition == SPRING
        val progress = if (filled) 1f
        else MathUtils.clamp((-translationX - AndroidUtilities.dp(VISIBLE_DP)) / AndroidUtilities.dp(TRIGGER_DP - VISIBLE_DP), 0f, 1f)
        if (progress == 1f && !filled) {
            fillSpring.spring.finalPosition = SPRING
            fillSpring.start()
            ringSpring.spring.finalPosition = SPRING
            ringSpring.start()
        }

        val endVisibleValue = if (translationX <= -AndroidUtilities.dp(VISIBLE_DP)) SPRING else 0f
        if (endVisibleValue != visibilitySpring.spring.finalPosition) {
            visibilitySpring.spring.finalPosition = endVisibleValue
            if (!visibilitySpring.isRunning) {
                visibilitySpring.start()
            }
        }

        val iconProgress = visibility.value / SPRING
        val width = parent.measuredWidth.toFloat()
        val x = Math.max(width + translationX * (if (out) .5f else 1f),
            Math.min((bubbleRight + width) / 2f, width))
        val scale = if (beyondMax) fillProgress else iconProgress
        val clearScale = if (beyondMax) 0f else 1f - fillProgress
        val carriage = position.value / SPRING
        val step = AndroidUtilities.dp(STEP) * direction
        val live = liveAlpha.set(scrubbing)

        val count = actions.size
        var first = Math.ceil((carriage - 2f).toDouble()).toInt()
        var last = Math.floor((carriage + 2f).toDouble()).toInt()
        if (!looped || count < 2) {
            first = Math.max(first, 0)
            last = Math.min(last, count - 1)
        }
        for (s in first..last) {
            if (s != slot) {
                drawBubble(canvas, x, centerY + (s - carriage) * step, scale, clearScale, iconProgress, progress, Math.abs(s - carriage), live, s, false)
            }
        }
        drawBubble(canvas, x, centerY + (slot - carriage) * step, scale, clearScale, iconProgress, progress, Math.abs(slot - carriage), 1f, slot, true)

        outlineDarkenPaint.color = wasDarkenColor
        darkenPaint.color = wasDarkenColor
    }

    @Suppress("DEPRECATION")
    private fun drawBubble(canvas: Canvas, x: Float, y: Float, scale: Float, clearScale: Float, iconProgress: Float, progress: Float, distance: Float, live: Float, slot: Int, current: Boolean) {
        if (distance >= 2f) {
            return
        }
        val positionFactor = Math.max(0f, 1f - distance)
        val alphaFactor = Math.max(positionFactor, (2f - distance) * .45f)
        val shrink = (.7f + .3f * positionFactor) * (.85f + .15f * CubicBezierInterpolator.EASE_OUT_BACK.getInterpolation(live))
        val bubbleScale = scale * shrink
        val bubbleClearScale = clearScale * shrink
        val bubbleIconProgress = iconProgress * alphaFactor * live
        if (bubbleIconProgress <= 0f) {
            return
        }

        val backgroundPaint = framePaint!!
        val darkenPaint = Theme.chat_actionBackgroundGradientDarkenPaint
        val gradient = frameGradient
        val dark = frameDark
        val radius = AndroidUtilities.dp(BUBBLE).toFloat()

        if (current && progress > 0 && fill.value == 0f) {
            val inset = outlinePaint.strokeWidth / 2f
            setRect(x, y, radius * bubbleScale - inset)
            applyServiceShaderMatrix()
            var wasAlpha = outlinePaint.alpha
            outlinePaint.alpha = (wasAlpha * bubbleIconProgress).toInt()
            canvas.drawArc(rect, -90f, 360 * progress, false, outlinePaint)
            outlinePaint.alpha = wasAlpha
            if (gradient) {
                wasAlpha = outlineDarkenPaint.alpha
                if (dark) {
                    outlineDarkenPaint.color = Color.WHITE
                }
                outlineDarkenPaint.alpha = (wasAlpha * bubbleIconProgress).toInt()
                canvas.drawArc(rect, -90f, 360 * progress, false, outlineDarkenPaint)
            }
        }

        setRect(x, y, radius * bubbleScale)
        applyServiceShaderMatrix()
        path.rewind()
        path.addRoundRect(rect, radius * bubbleScale, radius * bubbleScale, Path.Direction.CW)

        var wasAlpha = backgroundPaint.alpha
        backgroundPaint.alpha = (bubbleIconProgress * .6f * progress * wasAlpha).toInt()
        canvas.drawPath(path, backgroundPaint)
        backgroundPaint.alpha = wasAlpha

        if (gradient) {
            wasAlpha = darkenPaint.alpha
            if (dark) {
                darkenPaint.color = Color.WHITE
            }
            darkenPaint.alpha = (bubbleIconProgress * .6f * progress * wasAlpha).toInt()
            canvas.drawPath(path, darkenPaint)
            darkenPaint.alpha = wasAlpha
        }

        if (bubbleClearScale != 0f) {
            setRect(x, y, radius * bubbleClearScale)
            path.rewind()
            path.addRoundRect(rect, radius, radius, Path.Direction.CW)
            canvas.save()
            canvas.clipPath(path, Region.Op.DIFFERENCE)
        }

        setRect(x, y, radius * bubbleScale)
        applyServiceShaderMatrix()
        path.rewind()
        path.addRoundRect(rect, radius * bubbleScale, radius * bubbleScale, Path.Direction.CW)

        wasAlpha = backgroundPaint.alpha
        backgroundPaint.alpha = (bubbleIconProgress * .4f * wasAlpha).toInt()
        canvas.drawPath(path, backgroundPaint)
        backgroundPaint.alpha = wasAlpha

        if (gradient) {
            wasAlpha = darkenPaint.alpha
            if (dark) {
                darkenPaint.color = Color.WHITE
            }
            darkenPaint.alpha = (bubbleIconProgress * .4f * wasAlpha).toInt()
            canvas.drawPath(path, darkenPaint)
            darkenPaint.alpha = wasAlpha
        }

        if (bubbleClearScale != 0f) {
            canvas.restore()
        }

        val ringProgress = ring.value / SPRING
        if (current && ringProgress != 0f && ringProgress != 1f) {
            val outScale = 1f + ringProgress
            val wasWidth = outlinePaint.strokeWidth
            val strokeWidth = (1f - ringProgress) * wasWidth
            if (strokeWidth != 0f) {
                setRect(x, y, radius * outScale - strokeWidth)
                applyServiceShaderMatrix()
                wasAlpha = outlinePaint.alpha
                outlinePaint.alpha = (wasAlpha * bubbleIconProgress).toInt()
                outlinePaint.strokeWidth = strokeWidth
                canvas.drawRoundRect(rect, radius * outScale, radius * outScale, outlinePaint)
                outlinePaint.strokeWidth = wasWidth
                outlinePaint.alpha = wasAlpha
                if (gradient) {
                    wasAlpha = outlineDarkenPaint.alpha
                    if (dark) {
                        outlineDarkenPaint.color = Color.WHITE
                    }
                    outlineDarkenPaint.alpha = (wasAlpha * bubbleIconProgress).toInt()
                    outlineDarkenPaint.strokeWidth = strokeWidth
                    canvas.drawRoundRect(rect, radius * outScale, radius * outScale, outlineDarkenPaint)
                }
            }
        }

        val action = actions[Math.floorMod(slot, actions.size)]
        if (action == XgSwipeAction.REACTION && reactionImage != null) {
            val half = AndroidUtilities.dp(REACTION_SIZE) / 2f * bubbleScale
            reactionImage!!.setImageCoords(x - half, y - half, half * 2f, half * 2f)
            reactionImage!!.alpha = bubbleIconProgress
            reactionImage!!.draw(canvas)
            return
        }
        if (action == XgSwipeAction.REACTION && reactionDrawable != null) {
            val half = AndroidUtilities.dp(REACTION_SIZE) / 2f * bubbleScale
            setRect(x, y, half)
            path.rewind()
            path.addRoundRect(rect, half * .35f, half * .35f, Path.Direction.CW)
            canvas.save()
            canvas.clipPath(path)
            reactionDrawable!!.alpha = (bubbleIconProgress * 0xFF).toInt()
            reactionDrawable!!.setBounds((x - half).toInt(), (y - half).toInt(), (x + half).toInt(), (y + half).toInt())
            reactionDrawable!!.draw(canvas)
            reactionDrawable!!.alpha = 0xFF
            canvas.restore()
            return
        }
        val classic = actions.size == 1 && action == XgSwipeAction.REPLY
        val icon = if (classic) Theme.getThemeDrawable(Theme.key_drawable_replyIcon, resourcesProvider) else getIcon(action, Math.floorDiv(slot, actions.size) and 1 != 0)
        if (icon == null) {
            return
        }
        val fit = iconFits[action.iconRes]
        val iconScale = if (classic) bubbleScale else bubbleScale * action.iconTrim * (fit ?: 1f)
        val halfWidth = icon.intrinsicWidth / 2f * iconScale
        val halfHeight = icon.intrinsicHeight / 2f * iconScale
        icon.colorFilter = getIconFilter()
        icon.alpha = (bubbleIconProgress * 0xFF).toInt()
        icon.setBounds((x - halfWidth).toInt(), (y - halfHeight).toInt(), (x + halfWidth).toInt(), (y + halfHeight).toInt())
        icon.draw(canvas)
    }

    private fun setRect(x: Float, y: Float, radius: Float) {
        rect.set(x - radius, y - radius, x + radius, y + radius)
    }

    private fun applyServiceShaderMatrix() {
        val width = parent.measuredWidth
        val top = parent.y + rect.top
        resourcesProvider?.applyServiceShaderMatrix(width, AndroidUtilities.displaySize.y, 0f, top)
            ?: Theme.applyServiceShaderMatrix(width, AndroidUtilities.displaySize.y, 0f, top)
    }

    private fun getIconFilter(): ColorFilter {
        val color = Theme.getColor(Theme.key_chat_serviceIcon, resourcesProvider)
        if (iconFilter == null || iconFilterColor != color) {
            iconFilterColor = color
            iconFilter = PorterDuffColorFilter(color, PorterDuff.Mode.MULTIPLY)
        }
        return iconFilter!!
    }

    private fun measureIconFit(source: Drawable): Float {
        val width = source.intrinsicWidth
        val height = source.intrinsicHeight
        if (width <= 0 || height <= 0) {
            return 1f
        }
        val glyph = XgSwipeGlyphBounds.measure(source) ?: return 1f
        return Math.min(AndroidUtilities.dpf2(ICON_WIDTH) / (glyph.width() * width), AndroidUtilities.dpf2(ICON_HEIGHT) / (glyph.height() * height))
    }

    private fun getIcon(action: XgSwipeAction, spare: Boolean): Drawable? {
        val cache = if (spare) spareIcons else icons
        var drawable = cache[action.iconRes]
        if (drawable == null) {
            drawable = ContextCompat.getDrawable(parent.context, action.iconRes) ?: return null
            if (iconFits[action.iconRes] == null) {
                iconFits.put(action.iconRes, measureIconFit(drawable))
            }
            drawable = drawable.mutate()
            cache.put(action.iconRes, drawable)
        }
        return drawable
    }

    companion object {
        const val TRIGGER_DP = 50
        private const val VISIBLE_DP = 20f
        private const val STEP = 36f
        private const val FIRST_STEP = 44f
        private const val BUBBLE = 16f
        private const val ICON_WIDTH = 15f
        private const val ICON_HEIGHT = 16.5f
        private const val REACTION_SIZE = 20f
        private const val SPRING = 2000f
    }
}
