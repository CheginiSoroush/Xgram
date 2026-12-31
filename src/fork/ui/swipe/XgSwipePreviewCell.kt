package com.xgram.ui.swipe

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.MotionEvent
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import com.xgram.XgConfig
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController
import org.telegram.messenger.MessageObject
import org.telegram.messenger.R
import org.telegram.messenger.UserConfig
import org.telegram.tlgen.*
import org.telegram.tgnet.TLRPC
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Cells.ChatMessageCell
import org.telegram.ui.Components.BackgroundGradientDrawable
import org.telegram.ui.Components.CubicBezierInterpolator
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.Reactions.ReactionsLayoutInBubble
import org.telegram.utils.wallpaper.drawable.MotionBackgroundDrawable

// xgram: live preview cell for the swipe actions settings page (ported from exteraGram's
// SwipeActionsCell) — a fake message that slides left in a loop through the enabled actions
class XgSwipePreviewCell(context: Context) : FrameLayout(context) {

    private val messageCell: ChatMessageCell
    private val helper: XgSwipeActionsHelper
    private val actions = ArrayList<XgSwipeAction>()
    private val shadowDrawable: Drawable
    private val monetBackgroundDrawable: Drawable

    private var backgroundGradientDisposable: BackgroundGradientDrawable.Disposable? = null
    private var backgroundDrawable: Drawable? = null

    private var cycle: ValueAnimator? = null
    private var pending: List<XgSwipeAction>? = null
    private var slide = 0f
    private var selected = 0
    private var looped = false

    init {
        setWillNotDraw(false)

        monetBackgroundDrawable = ColorDrawable(Theme.getColor(Theme.key_windowBackgroundGray))
        shadowDrawable = Theme.getThemedDrawable(context, R.drawable.greydivider_bottom, Theme.key_windowBackgroundGrayShadow)
        helper = XgSwipeActionsHelper(this, null)

        val message = TLRPC.TL_message()
        message.message = LocaleController.getString(R.string.XgSwipePreviewMessage)
        message.date = (System.currentTimeMillis() / 1000).toInt() - 60 * 60
        message.dialog_id = 1
        message.flags = 259
        message.from_id = TLGen_Peer_peerUser()
        message.from_id.user_id = UserConfig.getInstance(UserConfig.selectedAccount).clientUserId
        message.id = 1
        message.out = false
        message.peer_id = TLGen_Peer_peerUser()
        message.peer_id.user_id = 0

        val replied = TLRPC.TL_message()
        replied.message = LocaleController.getString(R.string.XgSwipePreviewReply)
        replied.date = message.date
        replied.dialog_id = 1
        replied.flags = 259
        replied.from_id = TLGen_Peer_peerUser()
        replied.from_id.user_id = message.from_id.user_id
        replied.id = 2
        replied.media = TLRPC.TL_messageMediaEmpty()
        replied.out = true
        replied.peer_id = TLGen_Peer_peerUser()
        replied.peer_id.user_id = 1

        message.reply_to = TLRPC.TL_messageReplyHeader()
        message.reply_to.flags = message.reply_to.flags or 16
        message.reply_to.reply_to_msg_id = replied.id
        message.flags = message.flags or 8

        val messageObject = MessageObject(UserConfig.selectedAccount, message, true, false)
        messageObject.replyMessageObject = MessageObject(UserConfig.selectedAccount, replied, true, false)
        messageObject.customReplyName = LocaleController.getString(R.string.FromYou)
        messageObject.resetLayout()
        messageObject.eventId = 1

        messageCell = ChatMessageCell(context, UserConfig.selectedAccount)
        messageCell.isChat = false
        messageCell.setFullyDraw(true)
        messageCell.setMessageObject(messageObject, null, false, false, false)
        addView(messageCell, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, android.view.Gravity.CENTER_VERTICAL))

        updateActions()
    }

    fun updateActions() {
        val next = XgSwipeAction.enabled()
        if (next == actions && looped == XgConfig.SWIPE_ACTIONS_LOOP.value) {
            return
        }
        if (cycle == null || actions.isEmpty() || next.isEmpty()) {
            applyActions(next)
        } else {
            pending = next
        }
    }

    private fun applyActions(next: List<XgSwipeAction>) {
        actions.clear()
        actions.addAll(next)
        looped = XgConfig.SWIPE_ACTIONS_LOOP.value
        selected = 0
        helper.start(actions)
        helper.select(0)
        if (actions.contains(XgSwipeAction.REACTION)) {
            val emoticon = XgSwipeAction.quickReactionEmoticon(UserConfig.selectedAccount)
            if (emoticon != null) {
                val reaction = ReactionsLayoutInBubble.VisibleReaction.fromEmojicon(emoticon)
                helper.setReaction(UserConfig.selectedAccount, reaction.emojicon, reaction.documentId)
            }
        }
        restartCycle()
    }

    private fun restartCycle() {
        cycle?.cancel()
        cycle = null
        slide = 0f
        messageCell.setSlidingOffset(0f)
        if (actions.isEmpty() || !isAttachedToWindow) {
            invalidate()
            return
        }
        val steps = actions.size + (if (looped && actions.size > 1) 1 else 0)
        val animator = ValueAnimator.ofFloat(0f, 1f)
        animator.duration = BEAT * (steps + 2)
        animator.interpolator = LinearInterpolator()
        animator.repeatCount = ValueAnimator.INFINITE
        animator.addUpdateListener { animation ->
            val t = animation.animatedValue as Float
            val span = 1f / (steps + 2)
            slide = when {
                t < span -> CubicBezierInterpolator.EASE_OUT_QUINT.getInterpolation(t / span)
                t > 1f - span -> 1f - CubicBezierInterpolator.EASE_OUT_QUINT.getInterpolation((t - (1f - span)) / span)
                else -> 1f
            }
            if (t >= span && t <= 1f - span) {
                val target = Math.max(0, Math.min(steps - 1, ((t - span) / span).toInt())) % actions.size
                if (target != selected) {
                    selected = target
                    helper.select(target)
                }
            }
            messageCell.setSlidingOffset(-slide * AndroidUtilities.dp(SLIDE))
            invalidate()
        }
        animator.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationRepeat(animation: Animator) {
                val next = pending
                if (next != null) {
                    pending = null
                    AndroidUtilities.runOnUIThread { applyActions(next) }
                } else {
                    selected = 0
                    helper.start(actions)
                    helper.select(0)
                }
            }
        })
        animator.start()
        cycle = animator
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        if (actions.isEmpty()) {
            return
        }
        val translationX = -slide * AndroidUtilities.dp(SLIDE)
        helper.draw(canvas, translationX, false,
            messageCell.top + messageCell.measuredHeight / 2f,
            messageCell.backgroundDrawableRight + translationX)
    }

    override fun onDraw(canvas: Canvas) {
        val wallpaper: Drawable? = Theme.getCachedWallpaperNonBlocking()
        if (wallpaper !== backgroundDrawable && wallpaper != null) {
            backgroundGradientDisposable?.dispose()
            backgroundGradientDisposable = null
            backgroundDrawable = wallpaper
        }
        backgroundDrawable?.let { drawable ->
            drawable.alpha = if (drawable === monetBackgroundDrawable) 150 else 255
            drawWallpaper(canvas, drawable)
        }
        shadowDrawable.setBounds(0, 0, measuredWidth, measuredHeight)
        shadowDrawable.draw(canvas)
    }

    private fun drawWallpaper(canvas: Canvas, drawable: Drawable) {
        if (drawable is ColorDrawable || drawable is GradientDrawable || drawable is MotionBackgroundDrawable) {
            drawable.setBounds(0, 0, measuredWidth, measuredHeight)
            if (drawable is BackgroundGradientDrawable) {
                val gradient = drawable as BackgroundGradientDrawable
                backgroundGradientDisposable = gradient.drawExactBoundsSize(canvas, this)
            } else {
                drawable.draw(canvas)
            }
        } else if (drawable is BitmapDrawable && drawable.bitmap != null) {
            canvas.save()
            if (drawable.tileModeX == Shader.TileMode.REPEAT) {
                val scale = 2.0f / AndroidUtilities.density
                canvas.scale(scale, scale)
                drawable.setBounds(0, 0, Math.ceil(measuredWidth / scale.toDouble()).toInt(), Math.ceil(measuredHeight / scale.toDouble()).toInt())
            } else {
                val scale = Math.max(measuredWidth.toFloat() / drawable.intrinsicWidth, measuredHeight.toFloat() / drawable.intrinsicHeight)
                val width = Math.ceil(drawable.intrinsicWidth * scale.toDouble()).toInt()
                val height = Math.ceil(drawable.intrinsicHeight * scale.toDouble()).toInt()
                canvas.clipRect(0, 0, width, measuredHeight)
                drawable.setBounds((measuredWidth - width) / 2, (measuredHeight - height) / 2,
                    (measuredWidth - width) / 2 + width, (measuredHeight - height) / 2 + height)
            }
            drawable.draw(canvas)
            canvas.restore()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(
            MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(150f), MeasureSpec.EXACTLY)
        )
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (cycle == null) {
            restartCycle()
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        cycle?.cancel()
        cycle = null
        helper.detach()
        backgroundGradientDisposable?.dispose()
        backgroundGradientDisposable = null
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean = false

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean = false

    override fun dispatchSetPressed(pressed: Boolean) {}

    companion object {
        private const val SLIDE = 72f
        private const val BEAT = 1100L
    }
}
