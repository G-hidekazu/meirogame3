package com.example.maze

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RectF
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

class MainActivity : AppCompatActivity(), SensorEventListener {
    private lateinit var sensorManager: SensorManager
    private var accelerometer: Sensor? = null
    private lateinit var gameView: MazeGameView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        gameView = MazeGameView(this)
        setContentView(FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(gameView)
        })

        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    }

    override fun onResume() {
        super.onResume()
        accelerometer?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
        gameView.resume()
    }

    override fun onPause() {
        super.onPause()
        sensorManager.unregisterListener(this)
        gameView.pause()
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_ACCELEROMETER) return
        val tiltX = -event.values[0]
        val tiltY = event.values[1]
        gameView.updateTilt(tiltX, tiltY)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // No-op
    }
}

private class MazeGameView(context: Context) : View(context) {
    private val wallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.DKGRAY
        style = Paint.Style.FILL
    }
    private val ballPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.CYAN
        style = Paint.Style.FILL
    }
    private val goalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.GREEN
        style = Paint.Style.FILL
    }
    private val startPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.MAGENTA
        style = Paint.Style.FILL
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 42f
    }

    private val walls = mutableListOf<RectF>()
    private val start = PointF()
    private val goal = PointF()

    private val ball = PointF()
    private val velocity = PointF()
    private var ballRadius = 24f

    private var tiltX = 0f
    private var tiltY = 0f
    private var lastFrameTime = 0L
    private var running = false
    private var goalReached = false

    fun updateTilt(x: Float, y: Float) {
        tiltX = x
        tiltY = y
    }

    fun resume() {
        if (!running) {
            running = true
            lastFrameTime = System.nanoTime()
            postInvalidateOnAnimation()
        }
    }

    fun pause() {
        running = false
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        ballRadius = min(w, h) * 0.035f
        resetMaze(w, h)
    }

    private fun resetMaze(w: Int, h: Int) {
        walls.clear()

        val thickness = min(w, h) * 0.05f
        val padding = thickness * 1.2f

        walls.add(RectF(0f, 0f, w.toFloat(), thickness))
        walls.add(RectF(0f, 0f, thickness, h.toFloat()))
        walls.add(RectF(0f, h - thickness, w.toFloat(), h.toFloat()))
        walls.add(RectF(w - thickness, 0f, w.toFloat(), h.toFloat()))

        val inner = thickness * 0.8f
        val cellW = (w - 2 * padding) / 4f
        val cellH = (h - 2 * padding) / 6f

        walls.add(RectF(padding, padding + cellH, padding + cellW * 3, padding + cellH + inner))
        walls.add(RectF(padding + cellW, padding + cellH * 3, padding + cellW * 4, padding + cellH * 3 + inner))
        walls.add(RectF(padding + cellW, padding + cellH * 5, padding + cellW * 3, padding + cellH * 5 + inner))
        walls.add(RectF(padding + cellW * 2, padding + cellH * 2, padding + cellW * 2 + inner, padding + cellH * 5))
        walls.add(RectF(padding + cellW * 3, padding + cellH * 1, padding + cellW * 3 + inner, padding + cellH * 4))

        start.set(padding + ballRadius * 1.2f, padding + ballRadius * 1.2f)
        goal.set(w - padding - ballRadius * 1.2f, h - padding - ballRadius * 1.2f)

        ball.set(start.x, start.y)
        velocity.set(0f, 0f)
        goalReached = false
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val now = System.nanoTime()
        val dt = if (lastFrameTime == 0L) 0f else (now - lastFrameTime) / 1_000_000_000f
        lastFrameTime = now

        if (running) {
            updatePhysics(dt.coerceAtMost(0.05f))
        }

        canvas.drawColor(Color.BLACK)
        for (wall in walls) {
            canvas.drawRect(wall, wallPaint)
        }
        canvas.drawCircle(start.x, start.y, ballRadius * 0.7f, startPaint)
        canvas.drawCircle(goal.x, goal.y, ballRadius, goalPaint)
        canvas.drawCircle(ball.x, ball.y, ballRadius, ballPaint)

        if (goalReached) {
            canvas.drawText("Goal!", width * 0.5f - 60f, height * 0.12f, textPaint)
        }

        if (running) {
            postInvalidateOnAnimation()
        }
    }

    private fun updatePhysics(dt: Float) {
        val accelScale = 250f
        val friction = 0.985f

        velocity.x += tiltX * accelScale * dt
        velocity.y += tiltY * accelScale * dt

        velocity.x *= friction
        velocity.y *= friction

        val maxSpeed = 900f
        velocity.x = velocity.x.coerceIn(-maxSpeed, maxSpeed)
        velocity.y = velocity.y.coerceIn(-maxSpeed, maxSpeed)

        ball.x += velocity.x * dt
        ball.y += velocity.y * dt

        resolveBounds()
        resolveWalls()
        checkGoal()
    }

    private fun resolveBounds() {
        val minX = ballRadius
        val maxX = width - ballRadius
        val minY = ballRadius
        val maxY = height - ballRadius

        if (ball.x < minX) {
            ball.x = minX
            velocity.x = abs(velocity.x) * 0.4f
        } else if (ball.x > maxX) {
            ball.x = maxX
            velocity.x = -abs(velocity.x) * 0.4f
        }

        if (ball.y < minY) {
            ball.y = minY
            velocity.y = abs(velocity.y) * 0.4f
        } else if (ball.y > maxY) {
            ball.y = maxY
            velocity.y = -abs(velocity.y) * 0.4f
        }
    }

    private fun resolveWalls() {
        for (wall in walls) {
            val closestX = ball.x.coerceIn(wall.left, wall.right)
            val closestY = ball.y.coerceIn(wall.top, wall.bottom)
            val dx = ball.x - closestX
            val dy = ball.y - closestY
            val distance = hypot(dx.toDouble(), dy.toDouble()).toFloat()

            if (distance < ballRadius) {
                val overlap = ballRadius - distance
                if (distance == 0f) {
                    ball.x += ballRadius
                    velocity.x *= -0.3f
                } else {
                    val nx = dx / distance
                    val ny = dy / distance
                    ball.x += nx * overlap
                    ball.y += ny * overlap
                    val dot = velocity.x * nx + velocity.y * ny
                    velocity.x -= dot * nx * 1.4f
                    velocity.y -= dot * ny * 1.4f
                }
            }
        }
    }

    private fun checkGoal() {
        val distance = hypot((ball.x - goal.x).toDouble(), (ball.y - goal.y).toDouble())
        if (!goalReached && distance < ballRadius * 0.9f) {
            goalReached = true
            Toast.makeText(context, "Goal!", Toast.LENGTH_SHORT).show()
        }
    }
}
