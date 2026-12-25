package com.example.coinflip

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Bundle
import android.os.CountDownTimer
import android.view.Gravity
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** A small 3D pixel-art gold coin. The coin spins end over end, like a real coin toss. */
class PixelCoinView(context: Context) : View(context) {

    private val grid = 32
    private val density = resources.displayMetrics.density
    private val px = (3 * density).roundToInt().coerceAtLeast(2).toFloat()
    val rise = 100 * density

    private var angle = 0f
    private var lift = 0f

    private val paint = Paint().apply {
        isAntiAlias = false
        style = Paint.Style.FILL
    }

    // Colors (ARGB)
    private val outline = 0xFF7A4B00.toInt()
    private val rim = 0xFFE0A100.toInt()
    private val face = 0xFFFFC61A.toInt()
    private val shine = 0xFFFFF0A0.toInt()
    private val symbol = 0xFFB07300.toInt()
    private val edge = 0xFFC48A00.toInt()

    private val glyphH = arrayOf(
        "X....X",
        "X....X",
        "X....X",
        "XXXXXX",
        "X....X",
        "X....X",
        "X....X"
    )
    private val glyphT = arrayOf(
        "XXXXXX",
        "..XX..",
        "..XX..",
        "..XX..",
        "..XX..",
        "..XX..",
        "..XX.."
    )

    private val center = (grid - 1) / 2f // 15.5 (must be declared before the art is built)

    private val frontArt = buildFace(glyphH)
    private val backArt = buildFace(glyphT)
    private val edgeArt = buildEdge()

    private fun dist(r: Int, c: Int): Float {
        val dx = c - center
        val dy = r - center
        return sqrt(dx * dx + dy * dy)
    }

    private fun buildFace(glyph: Array<String>): Array<IntArray> {
        val art = Array(grid) { IntArray(grid) }
        for (r in 0 until grid) {
            for (c in 0 until grid) {
                val d = dist(r, c)
                val dx = c - center
                val dy = r - center
                art[r][c] = when {
                    d > 15.8f -> 0
                    d > 13.6f -> outline
                    d > 10.0f && dx < 0 && dy < 0 && (dx + dy) < -13f -> shine
                    d > 11.6f -> rim
                    else -> face
                }
            }
        }
        // Each glyph cell is drawn as a 2x2 block, centered on the coin.
        for (gr in glyph.indices) {
            for (gc in glyph[gr].indices) {
                if (glyph[gr][gc] == 'X') {
                    for (dr in 0..1) {
                        for (dc in 0..1) {
                            art[9 + gr * 2 + dr][10 + gc * 2 + dc] = symbol
                        }
                    }
                }
            }
        }
        return art
    }

    private fun buildEdge(): Array<IntArray> {
        val art = Array(grid) { IntArray(grid) }
        for (r in 0 until grid) {
            for (c in 0 until grid) {
                if (dist(r, c) <= 15.8f) art[r][c] = edge
            }
        }
        return art
    }

    fun set(newAngle: Float, newLift: Float) {
        angle = newAngle
        lift = newLift
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(
            (grid * px + 4 * px).toInt(),
            (grid * px + rise + 4 * px).toInt()
        )
    }

    override fun onDraw(canvas: Canvas) {
        val rad = Math.toRadians(angle.toDouble())
        val c = cos(rad).toFloat()
        val s = sin(rad).toFloat()
        // Never thinner than the coin's edge, so it stays visible when it is edge-on.
        val scaleY = max(abs(c), 2f / grid)
        val cx = width / 2f
        val cy = height - grid * px / 2f - 2 * px - lift

        // Three layers give the coin thickness: front face, middle edge, back face.
        val zs = floatArrayOf(-2f, 0f, 2f)
        val order = (0..2).sortedByDescending { zs[it] * c } // farthest first
        for (i in order) {
            val art = when (i) {
                0 -> frontArt
                2 -> backArt
                else -> edgeArt
            }
            drawArt(canvas, art, cx, cy + zs[i] * s * px, scaleY)
        }
    }

    private fun drawArt(canvas: Canvas, art: Array<IntArray>, cx: Float, cy: Float, sy: Float) {
        canvas.save()
        canvas.translate(cx, cy)
        canvas.scale(1f, sy)
        val half = grid * px / 2f
        for (r in 0 until grid) {
            for (c in 0 until grid) {
                val color = art[r][c]
                if (color == 0) continue
                paint.color = color
                canvas.drawRect(
                    c * px - half,
                    r * px - half,
                    (c + 1) * px - half + 1f,
                    (r + 1) * px - half + 1f,
                    paint
                )
            }
        }
        canvas.restore()
    }
}

class MainActivity : Activity() {

    private val sampleRate = 44100
    private val cooldownMs = 2 * 60 * 1000L // wait time after flipping tails
    private var timer: CountDownTimer? = null

    override fun onDestroy() {
        timer?.cancel()
        super.onDestroy()
    }

    // ---- Sounds, generated in code (no sound files needed) ----

    /** A quick metallic "flick" as the coin leaves your thumb. */
    private val flickSound: ShortArray by lazy {
        val n = (sampleRate * 0.14).toInt()
        val rnd = Random(1)
        var prev = 0.0
        ShortArray(n) { i ->
            val t = i / sampleRate.toDouble()
            val noise = rnd.nextDouble(-1.0, 1.0)
            val bright = noise - prev
            prev = noise
            val ring = sin(2 * PI * (2200 + 6000 * t) * t)
            val v = bright * exp(-t * 70) * 0.5 + ring * exp(-t * 28) * 0.5
            (v * 9000).toInt().toShort()
        }
    }

    /** A subtle, soft ding for heads. */
    private val dingSound: ShortArray by lazy {
        val n = (sampleRate * 0.6).toInt()
        ShortArray(n) { i ->
            val t = i / sampleRate.toDouble()
            val tone = sin(2 * PI * 1568 * t) + 0.3 * sin(2 * PI * 3136 * t)
            val v = tone * exp(-t * 7) * (1 - exp(-t * 600))
            (v * 3800).toInt().toShort()
        }
    }

    /** Two short, low, subtle buzzes for tails. */
    private val buzzSound: ShortArray by lazy {
        val burst = 0.15
        val gap = 0.07
        val n = ((burst * 2 + gap) * sampleRate).toInt()
        ShortArray(n) { i ->
            val t = i / sampleRate.toDouble()
            val tt = when {
                t < burst -> t
                t < burst + gap -> -1.0
                else -> t - burst - gap
            }
            if (tt < 0 || tt > burst) {
                0
            } else {
                val env = min(1.0, tt / 0.01) * min(1.0, (burst - tt) / 0.02)
                var wave = 0.0
                for (k in intArrayOf(1, 3, 5, 7)) {
                    wave += sin(2 * PI * 140 * k * tt) / k
                }
                (wave * env * 3600).toInt().toShort()
            }
        }
    }

    private fun play(samples: ShortArray) {
        Thread {
            try {
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(samples.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(samples, 0, samples.size)
                track.play()
                Thread.sleep(samples.size * 1000L / sampleRate + 150)
                track.release()
            } catch (e: Exception) {
                // Sound is optional; ignore any audio problems.
            }
        }.start()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val density = resources.displayMetrics.density
        val prefs = getSharedPreferences("coinflip", MODE_PRIVATE)
        var streak = prefs.getInt("streak", 0)

        val count = TextView(this).apply {
            textSize = 96f
            gravity = Gravity.CENTER
            text = streak.toString()
        }
        val label = TextView(this).apply {
            text = "heads in a row"
            textSize = 18f
            gravity = Gravity.CENTER
        }
        val coin = PixelCoinView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (16 * density).toInt()
                bottomMargin = (16 * density).toInt()
            }
        }
        val flip = Button(this).apply {
            text = "Flip"
            textSize = 24f
        }

        // Locks the Flip button and counts down until the wait after a tails is over.
        // The end time is saved, so closing and reopening the app does not skip the wait.
        fun startCooldown() {
            val remaining = prefs.getLong("lockUntil", 0L) - System.currentTimeMillis()
            timer?.cancel()
            if (remaining <= 0) {
                flip.text = "Flip"
                flip.isEnabled = true
                return
            }
            flip.isEnabled = false
            timer = object : CountDownTimer(remaining, 500) {
                override fun onTick(msLeft: Long) {
                    val secs = (msLeft + 999) / 1000
                    flip.text = "Wait %d:%02d".format(secs / 60, secs % 60)
                }

                override fun onFinish() {
                    flip.text = "Flip"
                    flip.isEnabled = true
                }
            }.start()
        }

        flip.setOnClickListener {
            flip.isEnabled = false
            play(flickSound)
            val heads = Random.nextBoolean()
            // Three full spins, plus a half turn if it lands on tails.
            // A positive angle turns the front face upward.
            val total = 360f * 3 + if (heads) 0f else 180f

            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 660
                interpolator = LinearInterpolator()
                addUpdateListener { a ->
                    val t = a.animatedValue as Float
                    val eased = 1f - (1f - t) * (1f - t)
                    // The coin goes straight up and comes straight back down.
                    coin.set(total * eased, coin.rise * 4f * t * (1f - t))
                }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        coin.set(total, 0f)
                        if (heads) {
                            streak++
                            play(dingSound)
                        } else {
                            streak = 0
                            play(buzzSound)
                        }
                        count.text = streak.toString()
                        val edit = prefs.edit().putInt("streak", streak)
                        if (heads) {
                            edit.apply()
                            flip.isEnabled = true
                        } else {
                            edit.putLong("lockUntil", System.currentTimeMillis() + cooldownMs).apply()
                            startCooldown()
                        }
                    }
                })
                start()
            }
        }

        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(48, 48, 48, 48)
            addView(count)
            addView(label)
            addView(coin)
            addView(flip)
        })

        startCooldown() // in case a wait from a previous tails is still running
    }
}
