package pl.retroshot.app.film

import java.util.stream.IntStream
import kotlin.math.*
import kotlin.random.Random

/** Positions are fractions of the picture, sizes fractions of its shorter side. */
class Leak(val x: Float, val y: Float, val radius: Float, val color: Int, val alpha: Float)
private class Speck(val x: Float, val y: Float, val radius: Float, val alpha: Float)
private class Scratch(val x: Float, val top: Float, val bottom: Float, val drift: Float, val width: Float, val alpha: Float)

private class Stock(val contrast: Float, val lift: Float, val white: Float, val shadow: IntArray, val high: IntArray,
    val grain: Float, val vignette: Float, val soft: Float = 0f, val halation: Float = 0f, val flash: Float = 0f)

private fun rgb(r: Int, g: Int, b: Int) = intArrayOf(r, g, b)

private fun stock(look: Look, tune: Tune) = when (look) {
    Look.NONE -> null
    Look.RETRO -> Stock(.45f, .09f, .95f, rgb(-6, 8, 8), rgb(14, 6, -14), .9f, .75f, 1f, 1f)
    Look.NOIR -> Stock(.6f, .02f, .98f, rgb(0, 0, 0), rgb(0, 0, 0), .8f, .45f)
    Look.GOLDEN -> Stock(.3f, .04f, .97f, rgb(6, 0, -8), rgb(14, 6, -12), .4f, .3f, halation = .6f)
    Look.ICE -> Stock(.25f, .03f, .97f, rgb(-8, 0, 12), rgb(-4, 2, 6), .35f, .25f)
    Look.VIVID -> Stock(.45f, 0f, .99f, rgb(0, 0, 4), rgb(4, 2, 0), .2f, .2f)
    Look.SEPIA -> Stock(.25f, .07f, .94f, rgb(6, 0, -6), rgb(8, 4, -6), .6f, .45f)
    Look.FADE -> Stock(.1f, .1f, .93f, rgb(0, 4, 12), rgb(8, 2, -4), .5f, .2f, .4f)
    Look.CINEMA -> Stock(.4f, .02f, .97f, rgb(-12, 6, 14), rgb(14, 2, -10), .35f, .35f, halation = .4f)
    Look.NEON -> Stock(.4f, .02f, .98f, rgb(10, -6, 22), rgb(6, -4, 10), .35f, .35f, halation = 1f)
    Look.DISPOSABLE -> Stock(.4f, .06f, .97f, rgb(-4, 8, 2), rgb(12, 6, -8), 1f, .9f, 1f, .5f, 1f)
    Look.CUSTOM -> Stock(0f, 0f, 1f, rgb(0, 0, 0), rgb(0, 0, 0), tune.grain, tune.vignette)
}

/** Everything about one shot. The preview and the saved photo are built from the same object. */
class Film(val look: Look, strength: Float, tune: Tune, val seed: Int) {
    private val s = stock(look, tune)
    val amount = if (s == null) 0f else strength.coerceIn(0f, 1f)
    val matrix = look.matrix(amount, tune)
    val contrast = s?.contrast ?: 0f
    val lift = s?.lift ?: 0f
    val white = s?.white ?: 1f
    val shadow = s?.shadow ?: rgb(0, 0, 0)
    val high = s?.high ?: rgb(0, 0, 0)
    val grain = (s?.grain ?: 0f) * amount
    val vignette = (s?.vignette ?: 0f) * amount
    val soft = (s?.soft ?: 0f) * amount
    val halation = (s?.halation ?: 0f) * amount
    val flash = (s?.flash ?: 0f) * amount
    val leaks: List<Leak>
    private val specks: List<Speck>
    private val scratches: List<Scratch>

    init {
        val random = Random(seed)
        fun leak(alpha: Float) = Leak(if (random.nextBoolean()) 0f else 1f, random.nextFloat(), .4f + random.nextFloat() * .5f,
            intArrayOf(0xFF5A1E, 0xFF2A2A, 0xFFB000).random(random), alpha)
        val list = mutableListOf<Leak>()
        if (look == Look.RETRO && amount > 0f) list += leak((.5f + random.nextFloat() * .4f) * amount)
        if (look == Look.DISPOSABLE && amount > 0f && random.nextInt(4) == 0) list += leak(.67f * amount)
        val extra = tune.leaks.coerceIn(0f, 1f)
        if (extra > 0f) repeat(random.nextInt(1, 4)) { list += leak(extra * .82f) }
        leaks = list
        val dust = (if (look == Look.RETRO || look == Look.DISPOSABLE) (25 * amount).toInt() else 0) + (extra * 60).toInt()
        specks = List(dust) { Speck(random.nextFloat(), random.nextFloat(), .0008f + random.nextFloat() * .0022f, .2f + random.nextFloat() * .45f) }
        scratches = if (extra <= 0f) emptyList() else List((extra * 8).toInt() + 1) {
            Scratch(random.nextFloat(), random.nextFloat() * .5f, .5f + random.nextFloat() * .5f,
                (random.nextFloat() - .5f) * .03f, .0004f + random.nextFloat() * .0008f, extra * .5f)
        }
    }

    val isPlain get() = amount == 0f && leaks.isEmpty() && specks.isEmpty() && scratches.isEmpty()

    /** Tone curve per channel; input goes to 511 so that overexposure rolls off instead of clipping. */
    private fun curve(channel: Int) = IntArray(512) { v ->
        var t = v / 255f
        if (t > .8f) t = .8f + .2f * (1f - exp(-(t - .8f) / .2f))
        t += (t * t * (3f - 2f * t) - t) * contrast
        val toned = 255f * (lift + t * (white - lift)) + shadow[channel] * (1 - t) * (1 - t) + high[channel] * t * t
        val plain = min(v, 255).toFloat()
        (plain + (toned - plain) * amount).roundToInt().coerceIn(0, 255)
    }

    private fun hash(x: Int, y: Int): Float {
        var h = x * 374761393 + y * 668265263 + seed * 1442695041
        h = (h xor (h ushr 13)) * 1274126177
        return (h ushr 24) / 255f - .5f
    }

    private fun noise(x: Float, y: Float): Float {
        val i = x.toInt()
        val j = y.toInt()
        val fx = x - i
        val fy = y - j
        val top = hash(i, j) + (hash(i + 1, j) - hash(i, j)) * fx
        val bottom = hash(i, j + 1) + (hash(i + 1, j + 1) - hash(i, j + 1)) * fx
        return top + (bottom - top) * fy
    }

    /** Renders in place, a band of rows at a time: only the band and its neighbours are kept on the heap. */
    fun render(width: Int, height: Int, read: (Int, IntArray) -> Unit, write: (Int, IntArray) -> Unit) {
        if (isPlain) return
        val short = min(width, height)
        val unit = max(1, short / 700)
        val reach = (unit * (1 + 2.5f * soft) + short * .002f * soft).toInt() + 1
        val band = 64
        val ring = Array(band + 2 * reach) { IntArray(width) }
        val out = Array(band) { IntArray(width) }
        val red = curve(0)
        val green = curve(1)
        val blue = curve(2)
        // Coarse map of bright areas for the reddish glow around lights, made before any row changes.
        val cell = max(1, short / 40)
        val gw = width / cell + 2
        val glow = FloatArray(gw * (height / cell + 2))
        if (halation > 0f) {
            val row = IntArray(width)
            for (j in 0 until glow.size / gw) {
                read(min(j * cell, height - 1), row)
                for (i in 0 until gw) {
                    val p = row[min(i * cell, width - 1)]
                    glow[j * gw + i] = max(0, ((p shr 16 and 255) + (p shr 8 and 255) + (p and 255)) / 3 - 180) / 75f
                }
            }
        }
        val size = max(1f, short / 1400f)
        val m = matrix
        var loaded = 0
        var start = 0
        while (start < height) {
            val count = min(band, height - start)
            while (loaded < min(height, start + count + reach)) { read(loaded, ring[loaded % ring.size]); loaded++ }
            IntStream.range(0, count).parallel().forEach { line ->
                val y = start + line
                fun src(x: Int, yy: Int) = ring[yy.coerceIn(0, height - 1) % ring.size][x.coerceIn(0, width - 1)]
                val v = y.toFloat() / height - .5f
                for (x in 0 until width) {
                    val u = x.toFloat() / width - .5f
                    val edge = u * u + v * v
                    val p = src(x, y)
                    var r = (p shr 16 and 255).toFloat()
                    var g = (p shr 8 and 255).toFloat()
                    var b = (p and 255).toFloat()
                    // A cheap lens: soft and with colour fringes towards the corners only.
                    val k = (unit * edge * 5 * soft).toInt()
                    if (k > 0) {
                        val a = src(x - k, y); val c = src(x + k, y); val d = src(x, y - k); val e = src(x, y + k)
                        val sx = (u * edge * short * .008f * soft).toInt()
                        val sy = (v * edge * short * .008f * soft).toInt()
                        fun mixed(shift: Int, center: Int) = ((a shr shift and 255) + (c shr shift and 255) +
                            (d shr shift and 255) + (e shr shift and 255) + (center shr shift and 255) * 2) / 6f
                        r = mixed(16, src(x + sx, y + sy))
                        g = mixed(8, p)
                        b = mixed(0, src(x - sx, y - sy))
                    }
                    if (halation > 0f) {
                        val fx = x.toFloat() / cell
                        val fy = y.toFloat() / cell
                        val j = fy.toInt() * gw + fx.toInt()
                        val tx = fx - fx.toInt()
                        val ty = fy - fy.toInt()
                        val h = (glow[j] * (1 - tx) + glow[j + 1] * tx) * (1 - ty) + (glow[j + gw] * (1 - tx) + glow[j + gw + 1] * tx) * ty
                        r += 55 * h * halation
                        g += 18 * h * halation
                    }
                    // hard flash: bright middle, a background that falls into the dark
                    val gain = 1f + flash * (.16f - .8f * max(0f, edge - .04f))
                    val cr = (m[0] * r + m[1] * g + m[2] * b + m[4]) * gain
                    val cg = (m[5] * r + m[6] * g + m[7] * b + m[9]) * gain
                    val cb = (m[10] * r + m[11] * g + m[12] * b + m[14]) * gain
                    val shade = max(.25f, 1f - vignette * edge * (.5f + edge) * 1.1f)
                    r = red[cr.toInt().coerceIn(0, 511)] * shade
                    g = green[cg.toInt().coerceIn(0, 511)] * shade
                    b = blue[cb.toInt().coerceIn(0, 511)] * shade
                    for (leak in leaks) {
                        val radius = leak.radius * short
                        var dx = (x - leak.x * width) / radius
                        val dy = (y - leak.y * height) / radius
                        dx *= 1.25f
                        var d = dx * dx + dy * dy
                        if (d >= 1.4f) continue
                        d *= 1f + .9f * noise(x / (radius * .22f), y / (radius * .35f))
                        if (d >= 1f) continue
                        val a = (1 - d) * (1 - d) * leak.alpha
                        r += (255 - r) * a * (leak.color shr 16 and 255) / 255f
                        g += (255 - g) * a * min(1f, (leak.color shr 8 and 255) / 255f + .2f * (1 - d))
                        b += (255 - b) * a * (leak.color and 255) / 255f
                    }
                    if (grain > 0f) {
                        val l = ((.3f * r + .59f * g + .11f * b) / 255f).coerceIn(0f, 1f)
                        val n = (noise(x / size, y / size) * 1.1f + hash(x + 7919, y) * .35f) * grain * 42f * (.35f + 2.6f * l * (1 - l))
                        r += n; g += n; b += n
                    }
                    out[line][x] = (0xFF shl 24) or (r.toInt().coerceIn(0, 255) shl 16) or (g.toInt().coerceIn(0, 255) shl 8) or b.toInt().coerceIn(0, 255)
                }
                marks(out[line], y, width, height, short)
            }
            for (line in 0 until count) write(start + line, out[line])
            start += count
        }
    }

    /** Soft dust and thin uneven scratches. */
    private fun marks(row: IntArray, y: Int, width: Int, height: Int, short: Int) {
        fun lighten(x: Int, a: Float) {
            if (x !in 0 until width) return
            val p = row[x]
            fun up(shift: Int) = (p shr shift and 255).let { (it + (245 - it) * a).toInt().coerceIn(0, 255) }
            row[x] = (0xFF shl 24) or (up(16) shl 16) or (up(8) shl 8) or up(0)
        }
        for (speck in specks) {
            val radius = max(1f, speck.radius * short)
            val dy = (y - speck.y * height) / radius
            if (abs(dy) >= 1f) continue
            val cx = (speck.x * width).toInt()
            for (x in cx - radius.toInt()..cx + radius.toInt()) {
                val dx = (x - cx) / radius
                val d = dx * dx + dy * dy
                if (d < 1f) lighten(x, speck.alpha * (1 - d))
            }
        }
        val t = y.toFloat() / height
        for (line in scratches) {
            if (t < line.top || t > line.bottom) continue
            val x = ((line.x + line.drift * (t - line.top)) * width).toInt()
            val a = line.alpha * (.6f + noise(x * .1f, y / (short * .02f)))
            for (i in 0 until max(1, (line.width * short).toInt())) lighten(x + i, a.coerceIn(0f, 1f))
        }
    }
}
