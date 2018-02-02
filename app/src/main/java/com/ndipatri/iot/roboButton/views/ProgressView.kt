package com.ndipatri.iot.roboButton.views

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Paint.Style
import android.graphics.Path
import android.graphics.RectF
import android.preference.PreferenceManager
import android.util.AttributeSet
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import com.ndipatri.iot.roboButton.R
import com.ndipatri.iot.roboButton.enums.ButtonState

class ProgressView @JvmOverloads constructor(context: Context,
                                             attrs: AttributeSet? = null,
                                             defStyle: Int = 0) : View(context, attrs, defStyle) {

    private var buttonState: ButtonState? = null

    private var redPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = strokeWidth
        style = Style.STROKE
        color = resources.getColor(R.color.red)
    }

    private var greenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = strokeWidth
        style = Style.STROKE
        color = resources.getColor(R.color.green)
    }

    private var strokeWidth: Int = 0
    private var animationDurationMillis: Int = 0

    private var _width = 0

    private var _height = 0

    private var arcAnimator: ObjectAnimator? = null

    private var currentValue = 0

    init {
        setAttributes(attrs)

        setBackgroundResource(R.color.transparent)

        setLayerType(View.LAYER_TYPE_HARDWARE, null)

        visibility = View.GONE
    }

    private fun setAttributes(attrs: AttributeSet?) {
        val a = context.obtainStyledAttributes(attrs, R.styleable.ProgressView)

        strokeWidth = a.getDimensionPixelSize(R.styleable.ProgressView_strokeWidth, -1)
        animationDurationMillis = a.getInteger(R.styleable.ProgressView_animationDurationMillis, -1)

        a.recycle()

    }

    fun start(buttonState: ButtonState) {

        visibility = View.VISIBLE

        this.buttonState = buttonState

        arcAnimator?.cancel()

        arcAnimator = ObjectAnimator.ofInt(this, "currentValue", 0, 100)
                .apply {
                    repeatCount = ValueAnimator.INFINITE
                    repeatMode = ValueAnimator.RESTART
                    interpolator = AccelerateDecelerateInterpolator()
                    duration = animationDurationMillis.toLong()
                    startDelay = 0

                    start()
                }
    }

    fun stop() {
        arcAnimator?.cancel()
    }

    private fun getPaint(buttonState: ButtonState?): Paint? {

        var paint: Paint?

        // Currently we only paint if in pending state...

        when (buttonState) {
            ButtonState.on_pending -> paint = greenPaint
            ButtonState.off_pending -> paint = redPaint
            else -> paint = null
        }

        return paint
    }

    override fun onDraw(canvas: Canvas) {

        getPaint(buttonState)?.apply {
            canvas.save()
            canvas.drawPath(renderPath(getCurrentValue()), this)
            canvas.restore()

            super.onDraw(canvas)
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {

        _width = View.MeasureSpec.getSize(widthMeasureSpec)
        _height = View.MeasureSpec.getSize(heightMeasureSpec)

        setMeasuredDimension(_width, _height)
    }

    // This will draw an arc given the current fuel level
    private fun renderPath(percentage: Int): Path {
        val path = Path()

        val boundingRectangle = RectF((strokeWidth + paddingLeft).toFloat(),
                (strokeWidth + paddingTop).toFloat(),
                (_width - strokeWidth - paddingRight).toFloat(),
                (_height - strokeWidth - paddingBottom).toFloat())

        path.addArc(boundingRectangle, (-90 + 360 * percentage / 100).toFloat(), 45f)

        return path
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()

        arcAnimator?.cancel()
        arcAnimator = null
    }

    @Synchronized
    fun getCurrentValue(): Int {
        return currentValue
    }

    @Synchronized
    fun setCurrentValue(currentValue: Int) {
        this.currentValue = currentValue

        postInvalidate()
    }
}
