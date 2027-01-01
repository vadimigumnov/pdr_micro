package com.vadimigumnov.pdrmicro

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import androidx.annotation.ColorInt
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.toColorInt
import kotlin.math.ceil
import kotlin.math.hypot

enum class PatternShape {
    STRIPES,
    CHECKERBOARD
}

enum class PdrMode(
    val shape: PatternShape,
    @param:ColorInt val lightColor: Int,
    @param:ColorInt val darkColor: Int = Color.BLACK
) {
    BW_STRIPES(PatternShape.STRIPES, Color.WHITE),
    BY_STRIPES(PatternShape.STRIPES, "#FFFFD54F".toColorInt()),
    BW_CHECKERBOARD(PatternShape.CHECKERBOARD, Color.WHITE),
    BY_CHECKERBOARD(PatternShape.CHECKERBOARD, "#FFFFD54F".toColorInt());

    fun next(): PdrMode {
        val values = entries
        return values[(ordinal + 1) % values.size]
    }
}

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val params = window.attributes
        params.screenBrightness = 1.0f
        window.attributes = params

        setContentView(PdrView(this))
        hideSystemUI()
    }

    private fun hideSystemUI() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.insetsController?.let { controller ->
                controller.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
                controller.systemBarsBehavior =
                    WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = (
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                            or View.SYSTEM_UI_FLAG_FULLSCREEN
                            or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    )
        }
    }
}

class PdrView(context: Context) : View(context) {
    private var currentMode = PdrMode.BW_STRIPES
    private var scaleMultiplier = 1.0f

    private var lastTapUpTimeMs = 0L
    private var downX = 0f
    private var downY = 0f
    private var tapMovedTooFar = false
    private var multiTouchActive = false

    private val doubleTapWindowMs = 250L
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val fgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val density = resources.displayMetrics.density

    private val scaleGestureDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                scaleMultiplier = (scaleMultiplier * detector.scaleFactor).coerceIn(0.4f, 3.0f)
                invalidate()
                return true
            }
        }
    )

    private fun dpToPx(dp: Float): Float = dp * density

    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleGestureDetector.onTouchEvent(event)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                multiTouchActive = false
                tapMovedTooFar = false
                downX = event.x
                downY = event.y
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (!multiTouchActive && !tapMovedTooFar) {
                    val dist = hypot(event.x - downX, event.y - downY)
                    if (dist > touchSlop) {
                        tapMovedTooFar = true
                    }
                }
                return true
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                multiTouchActive = true
                tapMovedTooFar = true
                lastTapUpTimeMs = 0L
                return true
            }

            MotionEvent.ACTION_UP -> {
                val isCleanTap = !multiTouchActive && !tapMovedTooFar && !scaleGestureDetector.isInProgress
                if (isCleanTap) {
                    val now = SystemClock.uptimeMillis()
                    val isSecondTapInWindow = lastTapUpTimeMs > 0L && (now - lastTapUpTimeMs) <= doubleTapWindowMs
                    if (isSecondTapInWindow) {
                        lastTapUpTimeMs = 0L
                        performClick()
                        currentMode = currentMode.next()
                        invalidate()
                    } else {
                        lastTapUpTimeMs = now
                    }
                } else {
                    lastTapUpTimeMs = 0L
                }

                if (event.pointerCount <= 1) {
                    multiTouchActive = false
                }
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                multiTouchActive = false
                tapMovedTooFar = true
                lastTapUpTimeMs = 0L
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val w = width.toFloat()
        val h = height.toFloat()

        bgPaint.color = currentMode.lightColor
        fgPaint.color = currentMode.darkColor

        canvas.drawRect(0f, 0f, w, h, bgPaint)

        when (currentMode.shape) {
            PatternShape.STRIPES -> {
                val stepPx = (dpToPx(24f) * scaleMultiplier).coerceAtLeast(10f)
                val stripeWidth = stepPx * 0.5f
                var x = 0f
                while (x < w) {
                    canvas.drawRect(x, 0f, (x + stripeWidth).coerceAtMost(w), h, fgPaint)
                    x += stepPx
                }
            }

            PatternShape.CHECKERBOARD -> {
                val cellSize = (dpToPx(28f) * scaleMultiplier).coerceAtLeast(14f)
                val cols = ceil(w / cellSize).toInt()
                val rows = ceil(h / cellSize).toInt()

                for (row in 0 until rows) {
                    for (col in 0 until cols) {
                        if ((row + col) % 2 == 0) {
                            val left = col * cellSize
                            val top = row * cellSize
                            canvas.drawRect(
                                left,
                                top,
                                (left + cellSize).coerceAtMost(w),
                                (top + cellSize).coerceAtMost(h),
                                fgPaint
                            )
                        }
                    }
                }
            }
        }
    }
}