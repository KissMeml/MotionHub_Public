package com.haifeng.motionhub.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.view.Gravity
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.TextView
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.sin

/**
 * 自定义 Toast 的卡片视图：深色毛玻璃底 + 斜向流动的炫彩描边/底色。
 *
 * 炫彩是一条沿对角线不断向前流动的多彩线性渐变（首尾同色，无缝循环），
 * 另外叠一条周期性掠过的白色流星高光，取代原来的中心旋转色轮。
 * 纯 View 实现（不依赖 Compose / 生命周期），可在微信进程的子窗口或悬浮窗里安全绘制。
 */
class ToastView(context: Context) : FrameLayout(context) {

    private val label = TextView(context).apply {
        setTextColor(Color.WHITE)
        textSize = 14f
        maxLines = 4
        gravity = Gravity.CENTER
        setPadding(dp(18f).toInt(), dp(11f).toInt(), dp(18f).toInt(), dp(11f).toInt())
    }

    private val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xE61B1B20.toInt() }
    // 卡片内部也填充彩虹，但用更暗、更浓的颜色，和高亮的描边/光晕明显区分
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val meteorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.4f)
    }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    private val rect = RectF()
    private val matrix = Matrix()
    private var phase = 0f

    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 2400
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            phase = it.animatedValue as Float
            updateShaders()
            invalidate()
        }
    }

    init {
        // ViewGroup 默认跳过 onDraw，必须关掉才会绘制卡片背景与光晕
        setWillNotDraw(false)
        addView(label, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
    }

    fun setMessage(text: String) {
        label.text = text
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!animator.isStarted) animator.start()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateShaders()
    }

    private fun updateShaders() {
        if (width == 0 || height == 0) return
        val w = width.toFloat()
        val h = height.toFloat()
        val len = hypot(w, h)
        val axisX = w / len
        val axisY = h / len
        val hueBase = phase * 360f
        // 一个动画周期平移一整段色带；首尾色相相同，REPEAT 接缝不可见
        matrix.setTranslate(axisX * len * phase, axisY * len * phase)

        val strokeColors = IntArray(STOPS) { i ->
            Color.HSVToColor(floatArrayOf((hueBase + i * 360f / (STOPS - 1)) % 360f, 0.75f, 1f))
        }
        val flow = LinearGradient(0f, 0f, w, h, strokeColors, null, Shader.TileMode.REPEAT)
        flow.setLocalMatrix(matrix)
        strokePaint.shader = flow
        glowPaint.shader = flow

        val fillColors = IntArray(STOPS) { i ->
            Color.HSVToColor(floatArrayOf((hueBase + i * 360f / (STOPS - 1)) % 360f, 0.85f, 0.42f))
        }
        val fill = LinearGradient(0f, 0f, w, h, fillColors, null, Shader.TileMode.REPEAT)
        fill.setLocalMatrix(matrix)
        fillPaint.shader = fill

        // 流星高光：窄亮带沿对角线从左上掠向右下，每个动画周期一趟
        val travel = phase * 2f - 1f
        val half = len * 0.55f
        val cx = w / 2f + axisX * travel * (len + half)
        val cy = h / 2f + axisY * travel * (len + half)
        meteorPaint.shader = LinearGradient(
            cx - axisX * half, cy - axisY * half,
            cx + axisX * half, cy + axisY * half,
            intArrayOf(Color.TRANSPARENT, 0x1AFFFFFF, 0x70FFFFFF, 0x1AFFFFFF, Color.TRANSPARENT),
            floatArrayOf(0f, 0.36f, 0.5f, 0.64f, 1f),
            Shader.TileMode.CLAMP,
        )
    }

    override fun onDraw(canvas: Canvas) {
        if (width == 0 || height == 0) return
        val breathe = (sin(phase * 2.0 * PI).toFloat() + 1f) / 2f
        val radius = height / 2f
        val inset = dp(1.5f)

        // 外层呼吸光晕：由外向内叠三层，透明度随呼吸变化
        val maxSpread = dp(7f)
        for (i in 3 downTo 1) {
            val spread = maxSpread * i / 3f
            val ir = inset + spread / 2f
            rect.set(ir, ir, width - ir, height - ir)
            glowPaint.strokeWidth = spread
            glowPaint.alpha = (8 + 26 * breathe).toInt()
            canvas.drawRoundRect(rect, radius, radius, glowPaint)
        }

        // 卡片底色
        rect.set(inset, inset, width - inset, height - inset)
        canvas.drawRoundRect(rect, radius, radius, cardPaint)

        // 内部流淌的炫彩底：比描边更暗，呼吸时透明度轻微变化
        fillPaint.alpha = (150 + 40 * breathe).toInt()
        canvas.drawRoundRect(rect, radius, radius, fillPaint)

        // 流星高光扫过卡片
        meteorPaint.alpha = (150 + 70 * breathe).toInt()
        canvas.drawRoundRect(rect, radius, radius, meteorPaint)

        // 彩虹描边
        strokePaint.alpha = (150 + 90 * breathe).toInt()
        canvas.drawRoundRect(rect, radius, radius, strokePaint)

        super.onDraw(canvas)
    }

    private fun dp(value: Float): Float = value * resources.displayMetrics.density

    private companion object {
        const val STOPS = 9
    }
}
