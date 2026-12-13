// xgram: inline math host view, ported from exteraGram's ReceiveContentEditText (GPLv3)
// stripped to the inline math lifecycle only — upstream EditTextEffects extends this instead of EditText
package com.xgram.helpers.inline

import android.content.Context
import android.graphics.Rect
import android.util.AttributeSet
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.widget.EditText

open class InlineEditText : EditText {

    private var inlineMath: InlineMathController? = null

    constructor(context: Context) : super(context)
    constructor(context: Context, attrs: AttributeSet?) : super(context, attrs)
    constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int) : super(context, attrs, defStyleAttr)
    constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int, defStyleRes: Int) :
        super(context, attrs, defStyleAttr, defStyleRes)

    fun setInlineMath(controller: InlineMathController?) {
        inlineMath = controller
        requestLayout()
    }

    protected fun getInlineMath(): InlineMathController? = inlineMath

    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection? {
        val ic = super.onCreateInputConnection(outAttrs) ?: return null
        return inlineMath?.wrap(ic) ?: ic
    }

    override fun getCompoundPaddingBottom(): Int {
        return super.getCompoundPaddingBottom() + (inlineMath?.getExtraBottom() ?: 0)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        if (inlineMath?.updateOnMeasure() == true) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        }
    }

    override fun onTextChanged(text: CharSequence, start: Int, lengthBefore: Int, lengthAfter: Int) {
        super.onTextChanged(text, start, lengthBefore, lengthAfter)
        inlineMath?.onTextChanged()
    }

    override fun onSelectionChanged(selStart: Int, selEnd: Int) {
        super.onSelectionChanged(selStart, selEnd)
        inlineMath?.invalidateState()
    }

    override fun onFocusChanged(focused: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
        super.onFocusChanged(focused, direction, previouslyFocusedRect)
        inlineMath?.onFocusChanged(focused)
    }

    override fun setText(text: CharSequence?, type: BufferType) {
        super.setText(text, type)
        inlineMath?.cancel()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        inlineMath?.cancel()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (inlineMath != null && event.action == MotionEvent.ACTION_DOWN) {
            inlineMath?.onTouchDown()
        }
        return super.onTouchEvent(event)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (inlineMath?.onKeyEvent(event) == true) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }
}
