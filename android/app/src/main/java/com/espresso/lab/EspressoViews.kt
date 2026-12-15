package com.espresso.lab

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

internal object AppColors {
    val background = 0xFF100B08.toInt()
    val panel = 0xFF1C130E.toInt()
    val panelAlt = 0xFF2A1B13.toInt()
    val border = 0xFF4A3425.toInt()
    val amber = 0xFFE97817.toInt()
    val amberLight = 0xFFF4AE58.toInt()
    val cream = 0xFFF1DEC5.toInt()
    val text = 0xFFF6F0E8.toInt()
    val muted = 0xFFB4A293.toInt()
    val green = 0xFF85A77B.toInt()
    val red = 0xFFF87171.toInt()
    val blue = 0xFF7DD3FC.toInt()
}

internal class EspressoChartView(context: Context) : View(context) {
    var mode: Int = 0
    var state: EspressoState = EspressoState()

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AppColors.muted
        textSize = dp(10).toFloat()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return

        val left = dp(34).toFloat()
        val top = dp(28).toFloat()
        val right = width - dp(14).toFloat()
        val bottom = height - dp(40).toFloat()
        val plotWidth = right - left
        val plotHeight = bottom - top

        if (plotWidth > 0 && plotHeight > 0) {
            paint.style = Paint.Style.FILL
            paint.color = 0x14000000
            canvas.drawRoundRect(RectF(left, top, right, bottom), dp(12).toFloat(), dp(12).toFloat(), paint)
            if (mode == 0) drawControlChart(canvas, left, top, plotWidth, plotHeight)
            else drawFlowChart(canvas, left, top, plotWidth, plotHeight)
        }
        postInvalidateDelayed(90)
    }

    private fun drawLegend(canvas: Canvas, left: Float, y: Float, entries: List<Pair<Int, String>>) {
        var cursor = left
        entries.forEach { (color, text) ->
            paint.style = Paint.Style.FILL
            paint.color = color
            canvas.drawCircle(cursor + dp(3).toFloat(), y, dp(3).toFloat(), paint)
            labelPaint.textAlign = Paint.Align.LEFT
            labelPaint.color = AppColors.muted
            canvas.drawText(text, cursor + dp(10).toFloat(), y + dpf(3.5f), labelPaint)
            cursor += dp(12).toFloat() + labelPaint.measureText(text) + dp(18).toFloat()
        }
    }

    private fun drawControlChart(canvas: Canvas, left: Float, top: Float, plotWidth: Float, plotHeight: Float) {
        val right = left + plotWidth
        val bottom = top + plotHeight
        fun x(value: Double) = left + ((value - 12.0) / 18.0 * plotWidth).toFloat()
        fun y(value: Double) = bottom - ((value - 4.0) / 14.0 * plotHeight).toFloat()

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp(1).toFloat()
        paint.color = 0x1FFFFFFF
        for (value in 6..18 step 2) {
            val gy = y(value.toDouble())
            canvas.drawLine(left, gy, right, gy, paint)
        }
        for (value in 12..30 step 3) {
            val gx = x(value.toDouble())
            canvas.drawLine(gx, top, gx, bottom, paint)
        }

        val zone = RectF(x(18.0), y(12.0), x(22.0), y(8.0))
        paint.style = Paint.Style.FILL
        paint.color = 0x3A34D399
        canvas.drawRoundRect(zone, dp(8).toFloat(), dp(8).toFloat(), paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dpf(1.2f)
        paint.color = 0x9934D399.toInt()
        canvas.drawRoundRect(zone, dp(8).toFloat(), dp(8).toFloat(), paint)

        labelPaint.color = AppColors.muted
        labelPaint.textAlign = Paint.Align.CENTER
        for (value in intArrayOf(12, 18, 24, 30)) {
            canvas.drawText(value.toString(), x(value.toDouble()), bottom + dp(16).toFloat(), labelPaint)
        }
        labelPaint.textAlign = Paint.Align.RIGHT
        for (value in intArrayOf(8, 12, 16)) {
            canvas.drawText(value.toString(), left - dp(7).toFloat(), y(value.toDouble()) + dpf(3.5f), labelPaint)
        }

        drawLegend(
            canvas,
            left,
            top - dp(13).toFloat(),
            listOf(0x9934D399.toInt() to "SCA-Zielbereich", AppColors.amberLight to "Dein Shot")
        )

        val markerX = x(state.extractionYield)
        val markerY = y(state.tds)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp(1).toFloat()
        paint.color = 0x33F4AE58
        val pulse = (System.currentTimeMillis() % 1800L) / 1800f
        canvas.drawCircle(markerX, markerY, dp(8) + dp(10) * pulse, paint)

        paint.style = Paint.Style.FILL
        paint.shader = RadialGradient(
            markerX, markerY, dp(26).toFloat(),
            intArrayOf(0x66F4AE58, 0x00F4AE58),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(markerX, markerY, dp(26).toFloat(), paint)
        paint.shader = null

        paint.color = AppColors.amberLight
        canvas.drawCircle(markerX, markerY, dpf(6.5f), paint)
        paint.color = 0xFF2A1206.toInt()
        canvas.drawCircle(markerX, markerY, dpf(2.6f), paint)

        labelPaint.textAlign = Paint.Align.CENTER
        labelPaint.color = AppColors.cream
        labelPaint.isFakeBoldText = true
        val badgeText = "${fmt(state.extractionYield)}%  ·  ${fmt(state.tds)}%"
        val badgeWidth = labelPaint.measureText(badgeText) + dpf(18f)
        val badgeHeight = dpf(21f)
        val placeAbove = markerY - dpf(30f) > top
        val badgeCenterY = if (placeAbove) markerY - dpf(22f) else markerY + dpf(22f)
        val badgeLeft = (markerX - badgeWidth / 2f).coerceIn(left, right - badgeWidth)
        val badge = RectF(badgeLeft, badgeCenterY - badgeHeight / 2f, badgeLeft + badgeWidth, badgeCenterY + badgeHeight / 2f)

        paint.style = Paint.Style.FILL
        paint.color = 0xE61B1009.toInt()
        canvas.drawRoundRect(badge, dpf(11f), dpf(11f), paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dpf(1f)
        paint.color = 0x66F4AE58
        canvas.drawRoundRect(badge, dpf(11f), dpf(11f), paint)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dpf(1f)
        paint.color = 0x66F4AE58
        canvas.drawLine(
            markerX,
            if (placeAbove) badge.bottom else badge.top,
            markerX,
            if (placeAbove) markerY - dpf(9f) else markerY + dpf(9f),
            paint
        )

        paint.style = Paint.Style.FILL
        canvas.drawText(badgeText, badgeLeft + badgeWidth / 2f, badgeCenterY + dpf(3.5f), labelPaint)
        labelPaint.isFakeBoldText = false

        labelPaint.textAlign = Paint.Align.CENTER
        labelPaint.color = AppColors.muted
        canvas.drawText(
            if (mode == 0) "Extraktionsausbeute EY %  ·  TDS %"
            else "Durchfluss in g/s  ·  Extraktion relativ",
            (left + right) / 2f,
            bottom + dp(32).toFloat(),
            labelPaint
        )
    }

    private fun drawFlowChart(canvas: Canvas, left: Float, top: Float, plotWidth: Float, plotHeight: Float) {
        val right = left + plotWidth
        val bottom = top + plotHeight
        val maxTime = max(45, state.shotTime).toFloat()

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp(1).toFloat()
        paint.color = 0x1FFFFFFF
        for (step in 0..4) {
            val gy = top + plotHeight * step / 4f
            canvas.drawLine(left, gy, right, gy, paint)
        }

        val samples = 48
        val flowMax = max(3.0, state.flowRate * 1.3)
        val flowPath = Path()
        val flowArea = Path()
        val extractionPath = Path()
        val extractionArea = Path()
        for (index in 0..samples) {
            val fraction = index / samples.toFloat()
            val px = left + fraction * plotWidth
            val flow = (state.flowRate * (1.08 - fraction * 0.18)).coerceAtLeast(0.25)
            val flowY = bottom - (flow / flowMax * plotHeight).toFloat()
            val extraction = 1.0 - kotlin.math.exp(-fraction * (state.shotTime / 12.0))
            val extractionY = bottom - (extraction * plotHeight).toFloat()
            if (index == 0) {
                flowArea.moveTo(px, bottom)
                flowArea.lineTo(px, flowY)
                extractionArea.moveTo(px, bottom)
                extractionArea.lineTo(px, extractionY)
                flowPath.moveTo(px, flowY)
                extractionPath.moveTo(px, extractionY)
            } else {
                flowArea.lineTo(px, flowY)
                extractionArea.lineTo(px, extractionY)
                flowPath.lineTo(px, flowY)
                extractionPath.lineTo(px, extractionY)
            }
        }
        flowArea.lineTo(right, bottom)
        flowArea.close()
        extractionArea.lineTo(right, bottom)
        extractionArea.close()

        paint.style = Paint.Style.FILL
        paint.shader = LinearGradient(0f, top, 0f, bottom, intArrayOf(0x55E97817, 0x00E97817), null, Shader.TileMode.CLAMP)
        canvas.drawPath(flowArea, paint)
        paint.shader = LinearGradient(0f, top, 0f, bottom, intArrayOf(0x2E85A77B, 0x0085A77B), null, Shader.TileMode.CLAMP)
        canvas.drawPath(extractionArea, paint)
        paint.shader = null

        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = dp(7).toFloat()
        paint.color = 0x2EE97817
        canvas.drawPath(flowPath, paint)
        paint.strokeWidth = dpf(2.4f)
        paint.color = AppColors.amberLight
        canvas.drawPath(flowPath, paint)
        paint.strokeWidth = dp(2).toFloat()
        paint.color = AppColors.green
        canvas.drawPath(extractionPath, paint)

        paint.style = Paint.Style.FILL
        paint.color = AppColors.amberLight
        canvas.drawCircle(right, bottom - (state.flowRate / flowMax * plotHeight).toFloat(), dp(4).toFloat(), paint)
        paint.color = AppColors.green
        canvas.drawCircle(right, top + dp(4).toFloat(), dp(4).toFloat(), paint)

        labelPaint.color = AppColors.muted
        labelPaint.textAlign = Paint.Align.CENTER
        for (fraction in floatArrayOf(0f, 0.25f, 0.5f, 0.75f, 1f)) {
            val seconds = (maxTime * fraction).roundToInt()
            canvas.drawText("${seconds}s", left + fraction * plotWidth, bottom + dp(16).toFloat(), labelPaint)
        }
        labelPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText("g/s", left - dp(7).toFloat(), top + dp(4).toFloat(), labelPaint)

        drawLegend(
            canvas,
            left,
            top - dp(13).toFloat(),
            listOf(AppColors.amberLight to "Durchfluss", AppColors.green to "Extraktion")
        )
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun fmt(value: Double): String = "%.1f".format(value)

    private fun dpf(value: Float): Float = value * resources.displayMetrics.density
}

internal class ExtractionStepsView(context: Context) : View(context) {
    var progress: Float = 0f
        set(value) {
            field = value.coerceIn(0f, 1f)
            invalidate()
        }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AppColors.muted
        textSize = dp(10).toFloat()
        textAlign = Paint.Align.CENTER
    }
    private val labels = arrayOf("Befüllen", "Vorbrühen", "Extraktion", "Fertig")

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0) return
        val count = labels.size
        val step = width.toFloat() / count
        val cy = dp(15).toFloat()
        val radius = dp(9).toFloat()
        val reached = progress * (count - 1)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp(2).toFloat()
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = 0xFF3A2A1E.toInt()
        canvas.drawLine(step / 2f, cy, width - step / 2f, cy, paint)

        paint.color = AppColors.amber
        val progressX = (step / 2f + reached * step).coerceAtMost(width - step / 2f)
        if (progressX > step / 2f) canvas.drawLine(step / 2f, cy, progressX, cy, paint)

        for (index in 0 until count) {
            val cx = step / 2f + index * step
            val done = progress > 0f && index <= reached + 0.0001f
            if (done) {
                paint.style = Paint.Style.FILL
                paint.color = AppColors.amber
                canvas.drawCircle(cx, cy, radius, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = dp(2).toFloat()
                paint.color = 0xFF2A1206.toInt()
                val check = Path().apply {
                    moveTo(cx - dp(4).toFloat(), cy)
                    lineTo(cx - dp(1).toFloat(), cy + dp(3).toFloat())
                    lineTo(cx + dp(4).toFloat(), cy - dp(3).toFloat())
                }
                canvas.drawPath(check, paint)
            } else {
                paint.style = Paint.Style.FILL
                paint.color = 0xFF2A1B13.toInt()
                canvas.drawCircle(cx, cy, radius, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = dp(2).toFloat()
                paint.color = 0xFF5A3A24.toInt()
                canvas.drawCircle(cx, cy, radius, paint)
            }
            labelPaint.color = if (done) AppColors.amberLight else AppColors.muted
            canvas.drawText(labels[index], cx, height - dp(3).toFloat(), labelPaint)
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}


internal class MiniGaugeView(context: Context) : View(context) {
    var fraction: Float = 0f
        set(value) {
            field = value.coerceIn(0f, 1f)
            invalidate()
        }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0) return
        val thickness = dp(3).toFloat()
        val top = (height - thickness) / 2f
        val radius = thickness / 2f

        paint.style = Paint.Style.FILL
        paint.shader = null
        paint.color = 0xFF3A2A1E.toInt()
        canvas.drawRoundRect(RectF(0f, top, width.toFloat(), top + thickness), radius, radius, paint)

        val filled = width * fraction
        if (filled > 0f) {
            paint.shader = LinearGradient(
                0f, 0f, width.toFloat(), 0f,
                intArrayOf(0xFFF2A03C.toInt(), AppColors.amber),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(RectF(0f, top, filled, top + thickness), radius, radius, paint)
            paint.shader = null
            paint.color = AppColors.amberLight
            canvas.drawCircle(filled.coerceAtLeast(radius), height / 2f, dp(3).toFloat(), paint)
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}

internal class ShotAnimationView(context: Context) : View(context) {
    var progress: Float = 0f
        set(value) {
            field = value.coerceIn(0f, 1f)
            invalidate()
        }
    var active: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    private val frames: List<Bitmap> = ArrayList<Bitmap>().also { loaded ->
        val options = BitmapFactory.Options().apply { inScaled = false }
        for (id in FRAME_RES_IDS) {
            BitmapFactory.decodeResource(context.resources, id, options)?.let(loaded::add)
        }
    }

    private val frameAspect: Float =
        frames.firstOrNull()?.let { it.width.toFloat() / it.height } ?: FALLBACK_ASPECT

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { isFilterBitmap = true }
    private val framePath = Path()
    private val rect = RectF()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val measured = MeasureSpec.getSize(widthMeasureSpec).coerceAtLeast(1)
        setMeasuredDimension(measured, (measured / frameAspect).roundToInt().coerceAtLeast(1))
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return
        val density = resources.displayMetrics.density
        val cx = width / 2f
        val spoutY = height * SPOUT_Y
        val rimY = height * RIM_Y

        drawFrames(canvas, density)
        drawAmbientHeat(canvas, cx, height * 0.66f, density)
        if (active) {
            drawStream(canvas, cx, spoutY, rimY, density)
        }
        drawSteam(canvas, cx, rimY, density)

        if (active) postInvalidateDelayed(60)
    }

    private fun drawFrames(canvas: Canvas, density: Float) {
        if (frames.isEmpty()) return
        val radius = 16f * density

        framePath.reset()
        rect.set(0f, 0f, width.toFloat(), height.toFloat())
        framePath.addRoundRect(rect, radius, radius, Path.Direction.CW)

        canvas.save()
        canvas.clipPath(framePath)

        val position = progress * (frames.size - 1)
        val index = position.toInt().coerceIn(0, frames.size - 1)
        val blend = (position - index).coerceIn(0f, 1f)
        val next = index + 1

        rect.set(0f, 0f, width.toFloat(), height.toFloat())
        paint.alpha = 255
        canvas.drawBitmap(frames[index], null, rect, paint)
        if (blend > 0f && next < frames.size) {
            paint.alpha = (blend * 255f).toInt().coerceIn(0, 255)
            canvas.drawBitmap(frames[next], null, rect, paint)
        }
        paint.alpha = 255
        canvas.restore()

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = density
        paint.color = 0xFF4A3425.toInt()
        rect.set(density * 0.5f, density * 0.5f, width - density * 0.5f, height - density * 0.5f)
        canvas.drawRoundRect(rect, radius, radius, paint)
        paint.style = Paint.Style.FILL
    }

    private fun drawAmbientHeat(canvas: Canvas, cx: Float, cy: Float, density: Float) {
        val intensity = 0.25f + 0.75f * progress
        val radius = 230f * density
        val alpha = (0x38 * intensity).toInt().coerceIn(0, 255)
        paint.style = Paint.Style.FILL
        paint.shader = RadialGradient(
            cx,
            cy,
            radius,
            intArrayOf((alpha shl 24) or 0x00E97817, 0x00000000),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, radius, paint)
        paint.shader = null
    }

    private fun drawStream(canvas: Canvas, cx: Float, top: Float, bottom: Float, density: Float) {
        val topOffset = width * 0.040f
        val bottomOffset = width * 0.034f
        val topHalf = width * 0.0050f
        val bottomHalf = width * 0.0038f

        for (side in intArrayOf(-1, 1)) {
            val startX = cx + side * topOffset
            val endX = cx + side * bottomOffset

            paint.style = Paint.Style.STROKE
            paint.strokeCap = Paint.Cap.ROUND
            paint.strokeWidth = density * 7f
            paint.color = 0x1AF4AE58
            canvas.drawLine(startX, top, endX, bottom, paint)

            val stream = Path().apply {
                moveTo(startX - topHalf, top)
                lineTo(startX + topHalf, top)
                lineTo(endX + bottomHalf, bottom)
                lineTo(endX - bottomHalf, bottom)
                close()
            }
            paint.style = Paint.Style.FILL
            paint.shader = LinearGradient(
                0f, top, 0f, bottom,
                intArrayOf(0xFFEBAC55.toInt(), 0xFFCC7924.toInt(), 0xFFA05215.toInt()),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawPath(stream, paint)
            paint.shader = null

            paint.style = Paint.Style.STROKE
            paint.strokeWidth = density * 0.9f
            paint.color = 0xA6F7DCAE.toInt()
            canvas.drawLine(startX, top + density * 3f, endX, bottom - density * 2f, paint)
            paint.style = Paint.Style.FILL
        }

        val wobble = (System.currentTimeMillis() % 380L) / 380f
        paint.color = 0x66F4D9A6
        canvas.drawOval(
            RectF(cx - width * 0.05f, bottom - density * 2f, cx + width * 0.05f, bottom + density * 4f),
            paint
        )
        paint.color = 0x99F1DCB4.toInt()
        canvas.drawCircle(cx - width * 0.038f, bottom - density * (4f + wobble * 3f), density * 1.7f, paint)
        canvas.drawCircle(cx + width * 0.042f, bottom - density * (7f + (1f - wobble) * 3f), density * 1.4f, paint)
        paint.color = 0xCCFFE9C4.toInt()
        canvas.drawCircle(cx + width * 0.006f, bottom - density * (11f + wobble * 4f), density * 1.2f, paint)
    }

    private fun drawSteam(canvas: Canvas, cx: Float, rimY: Float, density: Float) {
        if (progress < 0.08f) return
        val intensity = ((progress - 0.08f) / 0.92f).coerceIn(0f, 1f)
        val phase = (System.currentTimeMillis() % 4200L) / 4200f
        val rise = height * 0.15f
        val segments = 22

        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND

        for (side in intArrayOf(-1, 1)) {
            val baseX = cx + side * width * 0.082f
            val startY = rimY - density * 3f
            val seed = if (side > 0) 0.35f else 0f

            for (pass in 0 until 3) {
                paint.strokeWidth = density * (4.5f - pass * 1.5f)
                for (step in 0 until segments) {
                    val from = step / segments.toFloat()
                    val to = (step + 1) / segments.toFloat()
                    val mid = (from + to) / 2f
                    val fade = (1f - mid) * (1f - mid)
                    val alpha = ((0x2A - pass * 0x0A) * intensity * fade).toInt().coerceIn(0, 255)
                    if (alpha <= 0) continue
                    paint.color = (alpha shl 24) or 0x00F6E4C8
                    canvas.drawLine(
                        wobbleX(baseX, side, from, phase, seed),
                        startY - from * rise,
                        wobbleX(baseX, side, to, phase, seed),
                        startY - to * rise,
                        paint
                    )
                }
            }
        }
        paint.style = Paint.Style.FILL
    }

    private fun wobbleX(baseX: Float, side: Int, fraction: Float, phase: Float, seed: Float): Float {
        val sway = sin((fraction * 1.7f + phase * 2f + seed) * 6.2832f)
        return baseX + side * width * 0.016f * sway * fraction
    }

    private companion object {
        const val SPOUT_Y = 0.352f
        const val RIM_Y = 0.478f
        const val FALLBACK_ASPECT = 1.778f
        val FRAME_RES_IDS = intArrayOf(
            R.drawable.shot_frame_0,
            R.drawable.shot_frame_1,
            R.drawable.shot_frame_2,
            R.drawable.shot_frame_3,
            R.drawable.shot_frame_4,
            R.drawable.shot_frame_5
        )
    }
}
