package com.example.myfinances

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.animation.LinearInterpolator
import android.view.animation.PathInterpolator
import java.time.YearMonth

class MonthsChartView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var chartData = listOf<Pair<String, Float>>()
    private var rawMonths = listOf<YearMonth>()

    private var isBarChart = true
    private var yAxisMax = 100f
    private var animationProgress = 0f
    private var lineElapsedMs = 0f

    private var onMonthClickListener: ((YearMonth) -> Unit)? = null
    private var animator: ValueAnimator? = null

    private val fastOutSlowIn = PathInterpolator(0.4f, 0.0f, 0.2f, 1.0f)

    private val primaryColor = Color.parseColor("#008F7A")

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = primaryColor
        strokeWidth = 12f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = primaryColor
        style = Paint.Style.FILL
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = primaryColor
        style = Paint.Style.FILL
    }
    private val dotInnerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.DKGRAY
        textSize = 32f
        textAlign = Paint.Align.CENTER
    }
    private val valueTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        textSize = 28f
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.LTGRAY
        strokeWidth = 3f
        pathEffect = DashPathEffect(floatArrayOf(15f, 15f), 0f)
    }

    private val xAxisSpace = 100f
    private val yAxisSpace = 130f
    private val topSpace = 80f
    private val barWidth = 90f

    fun setData(data: List<Pair<String, Float>>, raw: List<YearMonth>) {
        this.chartData = data
        this.rawMonths = raw
        val maxTotal = chartData.maxOfOrNull { it.second } ?: 0f
        yAxisMax = when {
            maxTotal >= 1000f -> ((maxTotal / 500).toInt() + 1) * 500f
            maxTotal > 0f -> ((maxTotal / 100).toInt() + 1) * 100f
            else -> 100f
        }
        startAnimation()
    }

    fun setChartType(isBar: Boolean) {
        if (this.isBarChart != isBar) {
            this.isBarChart = isBar
            startAnimation()
        }
    }

    fun setOnMonthClickListener(listener: (YearMonth) -> Unit) {
        this.onMonthClickListener = listener
    }

    private fun startAnimation() {
        animator?.cancel()
        animationProgress = 0f
        lineElapsedMs = 0f

        if (isBarChart) {
            animator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 1200L
                startDelay = 100L
                interpolator = fastOutSlowIn
                addUpdateListener {
                    animationProgress = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        } else {
            val lastIndex = chartData.lastIndex.coerceAtLeast(0)
            val totalDuration = maxOf(1200L, 100L + (lastIndex * 200L) + 400L)

            animator = ValueAnimator.ofFloat(0f, totalDuration.toFloat()).apply {
                duration = totalDuration
                interpolator = LinearInterpolator()
                addUpdateListener {
                    lineElapsedMs = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        animator?.cancel()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (chartData.isEmpty()) return

        val width = width.toFloat()
        val height = height.toFloat()
        val chartWidth = width - yAxisSpace

        val chartBottom = height - xAxisSpace
        val drawingHeight = chartBottom - topSpace

        val stepCount = 4
        val stepValue = yAxisMax / stepCount
        for (i in 0..stepCount) {
            val y = chartBottom - (drawingHeight * (i.toFloat() / stepCount))
            canvas.drawText(
                "${(stepValue * i).toInt()}",
                yAxisSpace - 20f,
                y + 10f,
                textPaint.apply { textAlign = Paint.Align.RIGHT }
            )
            canvas.drawLine(yAxisSpace, y, width, y, gridPaint)
        }

        val columnWidth = chartWidth / chartData.size

        if (isBarChart) {
            drawBarChart(canvas, columnWidth, chartBottom, drawingHeight, height)
        } else {
            drawLineChart(canvas, columnWidth, chartBottom, drawingHeight, chartWidth, height)
        }
    }

    private fun drawBarChart(
        canvas: Canvas,
        columnWidth: Float,
        chartBottom: Float,
        drawingHeight: Float,
        viewHeight: Float
    ) {
        textPaint.textAlign = Paint.Align.CENTER

        val density = resources.displayMetrics.density
        val cornerRadius = 6f * density

        chartData.forEachIndexed { index, pair ->
            val (label, total) = pair
            val xCenter = yAxisSpace + (index * columnWidth) + (columnWidth / 2)
            val heightPercent = if (yAxisMax > 0) total / yAxisMax else 0f

            val targetHeight = drawingHeight * heightPercent.coerceAtLeast(0.01f)
            val currentHeight = targetHeight * animationProgress

            val topY = chartBottom - currentHeight

            val rect = RectF(xCenter - (barWidth / 2), topY, xCenter + (barWidth / 2), chartBottom)
            canvas.drawRoundRect(rect, cornerRadius, cornerRadius, barPaint)

            if (currentHeight > cornerRadius) {
                canvas.drawRect(
                    xCenter - (barWidth / 2),
                    chartBottom - cornerRadius,
                    xCenter + (barWidth / 2),
                    chartBottom,
                    barPaint
                )
            }

            if (total > 0) {
                valueTextPaint.color = Color.BLACK
                valueTextPaint.alpha = 255
                canvas.drawText(total.toInt().toString(), xCenter, topY - 15f, valueTextPaint)
            }

            canvas.drawText(label, xCenter, viewHeight - 20f, textPaint)
        }
    }

    private fun drawLineChart(
        canvas: Canvas,
        columnWidth: Float,
        chartBottom: Float,
        drawingHeight: Float,
        chartWidth: Float,
        viewHeight: Float
    ) {
        textPaint.textAlign = Paint.Align.CENTER
        val path = Path()
        val points = mutableListOf<Pair<Float, Float>>()

        chartData.forEachIndexed { index, pair ->
            val xCenter = yAxisSpace + (index * columnWidth) + (columnWidth / 2)
            val heightPercent = if (yAxisMax > 0) pair.second / yAxisMax else 0f
            val yCenter = chartBottom - (drawingHeight * heightPercent)
            points.add(Pair(xCenter, yCenter))

            canvas.drawText(pair.first, xCenter, viewHeight - 20f, textPaint)
        }

        val rawLineProgress = (lineElapsedMs / 1200f).coerceIn(0f, 1f)
        val lineProgress = fastOutSlowIn.getInterpolation(rawLineProgress)

        val clipRight = yAxisSpace + (chartWidth * lineProgress)
        canvas.save()
        canvas.clipRect(0, 0, clipRight.toInt(), viewHeight.toInt())

        points.forEachIndexed { index, point ->
            if (index == 0) path.moveTo(point.first, point.second)
            else path.lineTo(point.first, point.second)
        }
        canvas.drawPath(path, linePaint)

        points.forEach { point ->
            canvas.drawCircle(point.first, point.second, 18f, dotPaint)
            canvas.drawCircle(point.first, point.second, 9f, dotInnerPaint)
        }
        canvas.restore()

        points.forEachIndexed { index, point ->
            val total = chartData[index].second
            if (total > 0) {
                val labelDelay = 100f + (index * 200f)
                val rawLabelProgress = ((lineElapsedMs - labelDelay) / 400f).coerceIn(0f, 1f)
                val labelAlpha = fastOutSlowIn.getInterpolation(rawLabelProgress)

                if (labelAlpha > 0f) {
                    valueTextPaint.color = Color.BLACK
                    valueTextPaint.alpha = (255 * labelAlpha).toInt()
                    canvas.drawText(
                        total.toInt().toString(),
                        point.first,
                        point.second - 35f,
                        valueTextPaint
                    )
                }
            }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_DOWN) {
            val chartWidth = width - yAxisSpace
            val columnWidth = chartWidth / chartData.size

            if (event.x > yAxisSpace) {
                val clickedIndex = ((event.x - yAxisSpace) / columnWidth).toInt()

                if (clickedIndex in chartData.indices) {
                    val xCenter = yAxisSpace + (clickedIndex * columnWidth) + (columnWidth / 2)

                    val chartBottom = height - xAxisSpace
                    val drawingHeight = chartBottom - topSpace
                    val heightPercent = if (yAxisMax > 0) chartData[clickedIndex].second / yAxisMax else 0f
                    val yCenter = chartBottom - (drawingHeight * heightPercent)

                    if (!isBarChart) {
                        val touchRadius = 80f
                        if (Math.abs(event.x - xCenter) < touchRadius && Math.abs(event.y - yCenter) < touchRadius) {
                            onMonthClickListener?.invoke(rawMonths[clickedIndex])
                            return true
                        }
                    } else {
                        onMonthClickListener?.invoke(rawMonths[clickedIndex])
                        return true
                    }
                }
            }
        }
        return super.onTouchEvent(event)
    }
}