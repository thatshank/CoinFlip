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

/** A small 3D pixel-art gold coin. The coin spins around its vertical axis. */
class PixelCoinView(context: Context) : View(context) {

    private val grid = 16
    private val density = resources.displayMetrics.density
    private val px = (6 * density).roundToInt().coerceAtLeast(2).toFloat()
    val rise = 110 * density

    private var angle = 0f
    private var lift = 0f
    private var xFrac = 1f // -1 = far left, +1 = far right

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

    private val frontArt = buildFace(glyphH)
    private val backArt = buildFace(glyphT)
    private val edgeArt = buildEdge()

    private fun dist(r: Int, c: Int): Float {
        val dx = c - 7.5f
        val dy = r - 7.5f
        return sqrt(dx * dx + dy * dy)
    }

    private fun buildFace(glyph: Array<String>): Array<IntArray> {
        val art = Array(grid) { IntArray(grid) }
        for (r in 0 until grid) {
            for (c in 0 until grid) {
                val d = dist(r, c)
                val dx = c - 7.5f
                val dy = r - 7.5f
                art[r][c] = when {
                    d > 7.9f -> 0
                    d > 6.7f -> outline
                    d > 5.0f && dx < 0 && dy < 0 && (dx + dy) < -6.5f -> shine
                    d > 5.6f -> rim
                    else -> face
                }
            }
        }
        for (gr in glyph.indices) {
            for (gc in glyph[gr].indices) {
                if (glyph[gr][gc] == 'X') art[4 + gr][5 + gc] = symbol
            }
        }
        return art
    }

    private fun buildEdge(): Array<IntArray> {
        val art = Array(grid) { IntArray(grid) }
        for (r in 0 until grid) {
            for (c in 0 until grid) {
                if (dist(r, c) <= 7.9f) art[r][c] = edge
            }
        }
        return art
    }

    fun set(newAngle: Float, newLift: Float, newX: Float) {
        angle = newAngle
        lift = newLift
        xFrac = newX
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val coinWidth = (grid * px + 6 * px).toInt()
        val w = if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.UNSPECIFIED) {
            coinWidth * 3
        } else {
            MeasureSpec.getSize(widthMeasureSpec)
        }
        setMeasuredDimension(w, (grid * px + rise + px).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        val rad = Math.toRadians(angle.toDouble())
        val c = cos(rad).toFloat()
        val s = sin(rad).toFloat()
        val scaleX = max(abs(c), 1f / grid)
        val travel = (width - (grid * px + 6 * px)) / 2f
        val cx = width / 2f + xFrac * travel
        val cy = height - grid * px / 2f - px / 2f - lift

        // Three layers give the coin thickness: front face, middle edge, back face.
        val zs = floatArrayOf(-1f, 0f, 1f)
        val order = (0..2).sortedByDescending { zs[it] * c } // farthest first
        for (i in order) {
            val art = when (i) {
                0 -> frontArt
                2 -> backArt
                else -> edgeArt
            }
            drawArt(canvas, art, cx + zs[i] * s * px, cy, scaleX)
        }
    }

    private fun drawArt(canvas: Canvas, art: Array<IntArray>, cx: Float, cy: Float, sx: Float) {
        canvas.save()
        canvas.translate(cx, cy)
        canvas.scale(sx, 1f)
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
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (16 * density).toInt()
                bottomMargin = (16 * density).toInt()
            }
            set(0f, 0f, 1f) // rests on the right
        }
        var side = 1f // +1 = coin is on the right, -1 = on the left
        val flip = Button(this).apply {
            text = "Flip"
            textSize = 24f
        }

        flip.setOnClickListener {
            flip.isEnabled = false
            play(flickSound)
            val heads = Random.nextBoolean()
            // The coin arcs to the opposite side: right to left, then left to right, and so on.
            val from = side
            val to = -side
            // Four full spins, plus a half turn if it lands on tails.
            // Positive angle turns the front face toward the left.
            val total = from * (360f * 4 + if (heads) 0f else 180f)

            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 1300
                interpolator = LinearInterpolator()
                addUpdateListener { a ->
                    val t = a.animatedValue as Float
                    val eased = 1f - (1f - t) * (1f - t)
                    coin.set(
                        total * eased,
                        coin.rise * 4f * t * (1f - t),
                        from + (to - from) * t
                    )
                }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        coin.set(total, 0f, to)
                        side = to
                        if (heads) {
                            streak++
                            play(dingSound)
                        } else {
                            streak = 0
                            play(buzzSound)
                        }
                        count.text = streak.toString()
                        prefs.edit().putInt("streak", streak).apply()
                        flip.isEnabled = true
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
    }
}
