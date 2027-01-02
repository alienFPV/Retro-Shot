package pl.retroshot.app.camera

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Typeface
import android.graphics.Paint
import android.graphics.Path
import android.graphics.ImageDecoder
import android.net.Uri
import android.provider.MediaStore
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import pl.retroshot.app.film.Frame
import pl.retroshot.app.film.Look
import pl.retroshot.app.film.Tune
import kotlin.random.Random
import pl.retroshot.app.film.Film
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Saves a framed copy of [source] next to the original, with the chosen look and date. Call off the main thread. */
fun saveStyled(context: Context, source: Uri, look: Look, strength: Float, stamp: Boolean, frame: Frame, second: Uri?, tune: Tune, seed: Int = Random.nextInt()): Uri {
    val resolver = context.contentResolver
    val limit = maxPixels(context, if (second != null) 3 else 2)
    // ImageDecoder applies the EXIF rotation. The long side is capped to save memory.
    fun decode(uri: Uri) = ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        decoder.isMutableRequired = true
        // Full resolution, unless the device cannot hold it.
        val pixels = info.size.width.toLong() * info.size.height
        if (pixels > limit) {
            val scale = kotlin.math.sqrt(limit.toDouble() / pixels)
            decoder.setTargetSize((info.size.width * scale).toInt(), (info.size.height * scale).toInt())
        }
    }
    val bitmap = decode(source)
    if (second != null) {
        // Double exposure: the earlier shot, centre-cropped, screened over this one.
        val other = decode(second)
        val scale = maxOf(bitmap.width.toFloat() / other.width, bitmap.height.toFloat() / other.height)
        val w = (bitmap.width / scale).toInt()
        val h = (bitmap.height / scale).toInt()
        val x = (other.width - w) / 2
        val y = (other.height - h) / 2
        Canvas(bitmap).drawBitmap(other, Rect(x, y, x + w, y + h), Rect(0, 0, bitmap.width, bitmap.height),
            Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN); alpha = 210 })
        other.recycle()
    }
    val styled = bitmap
    develop(styled, Film(look, strength, tune, seed))
    drawFrame(styled, frame)
    if (frame == Frame.POLAROID && tune.caption.isNotBlank()) drawCaption(context, styled, tune.caption, stamp)
    if (stamp) drawDate(styled)
    if (context.getSharedPreferences("settings", 0).getBoolean("worn", false)) wear(styled)
    val polaroid = frame == Frame.POLAROID
    val tag = if (polaroid) (if (stamp) "PD_" else "P_") + look.name else look.name
    return store(context, styled, tag, if (polaroid) tune.caption else "")
}

private fun store(context: Context, bitmap: Bitmap, tag: String, caption: String = ""): Uri {
    val name = "RSX_" + tag + "_" + System.currentTimeMillis()
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, name)
        put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
        put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/RetroShot")
    }
    val target = checkNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values))
    try {
        checkNotNull(resolver.openOutputStream(target)).use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 94, it)) }
    } catch (e: Exception) {
        resolver.delete(target, null, null)
        throw e
    } finally {
        bitmap.recycle()
    }
    if (caption.isNotBlank()) captions(context).edit().putString(name, caption).apply()
    return target
}

fun captions(context: Context) = context.getSharedPreferences("captions", 0)

/** Writes a new caption on a saved Polaroid by repainting the plain bottom band. */
fun recaption(context: Context, uri: Uri, name: String, caption: String) {
    val tag = name.removePrefix("RSX_")
    val time = name.substringAfterLast('_').toLongOrNull()
    if (time == null || !(tag.startsWith("P_") || tag.startsWith("PD_"))) return
    val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, _, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        decoder.isMutableRequired = true
    }
    val h = bitmap.height.toFloat()
    val band = minOf(bitmap.width, bitmap.height) * (Frame.POLAROID.bottom - .01f)
    Canvas(bitmap).drawRect(0f, h - band, bitmap.width.toFloat(), h, Paint().apply { color = Frame.POLAROID.color })
    val dated = tag.startsWith("PD_")
    if (caption.isNotBlank()) drawCaption(context, bitmap, caption, dated)
    if (dated) drawDate(bitmap, time)
    // Encoded in memory first, so a failure cannot leave half a file behind.
    val bytes = java.io.ByteArrayOutputStream()
    check(bitmap.compress(Bitmap.CompressFormat.JPEG, 95, bytes))
    bitmap.recycle()
    checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(bytes.toByteArray()) }
}

/** Photo booth strip: square crops one under another on white paper, with the date below. */
fun saveStrip(context: Context, shots: List<Uri>, look: Look, strength: Float, tune: Tune, seed: Int = Random.nextInt()): Uri {
    // Frames keep the camera's resolution; they get smaller only if the strip would not fit in memory.
    val native = shots.minOf { uri ->
        var short = 0
        ImageDecoder.decodeDrawable(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            short = minOf(info.size.width, info.size.height)
            decoder.setTargetSize(1, 1)
        }
        short
    }
    val tile = minOf(native, kotlin.math.sqrt(maxPixels(context, 2) / (shots.size * 1.15)).toInt())
    val edge = tile * 60 / 1000
    val gap = tile * 30 / 1000
    val strip = Bitmap.createBitmap(tile + 2 * edge, edge + shots.size * (tile + gap) + tile * 170 / 1000, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(strip)
    canvas.drawColor(0xFFF4EFE4.toInt())
    val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    shots.forEachIndexed { index, uri ->
        val photo = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.isMutableRequired = true
            val short = minOf(info.size.width, info.size.height)
            if (short > tile) decoder.setTargetSize(info.size.width * tile / short, info.size.height * tile / short)
        }
        val side = minOf(photo.width, photo.height)
        val x = (photo.width - side) / 2
        val y = (photo.height - side) / 2
        val top = edge + index * (tile + gap)
        val square = Bitmap.createBitmap(tile, tile, Bitmap.Config.ARGB_8888)
        Canvas(square).drawBitmap(photo, Rect(x, y, x + side, y + side), Rect(0, 0, tile, tile), paint)
        photo.recycle()
        develop(square, Film(look, strength, tune, seed + index))
        canvas.drawBitmap(square, edge.toFloat(), top.toFloat(), null)
        square.recycle()
    }
    drawDate(strip)
    return store(context, strip, "booth")
}

private fun drawFrame(bitmap: Bitmap, frame: Frame) {
    if (frame == Frame.NONE) return
    val w = bitmap.width.toFloat()
    val h = bitmap.height.toFloat()
    val short = minOf(w, h)
    val side = short * frame.side
    val path = Path().apply {
        fillType = Path.FillType.EVEN_ODD
        addRect(0f, 0f, w, h, Path.Direction.CW)
        addRoundRect(side, side, w - side, h - short * frame.bottom, short * frame.radius, short * frame.radius, Path.Direction.CW)
    }
    Canvas(bitmap).drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = frame.color })
}

/** Orange date in the corner, like on old compact cameras. */
private fun drawDate(bitmap: Bitmap, time: Long = System.currentTimeMillis()) {
    val short = minOf(bitmap.width, bitmap.height)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFF9A2E.toInt()
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textSize = short * 0.04f
        textAlign = Paint.Align.RIGHT
        setShadowLayer(short * 0.006f, 0f, 0f, 0xCCFF5A00.toInt())
    }
    val text = SimpleDateFormat("''yy MM dd", Locale.US).format(Date(time))
    Canvas(bitmap).drawText(text, bitmap.width - short * 0.09f, bitmap.height - short * 0.08f, paint)
}

/** How many pixels fit comfortably in memory when [copies] such bitmaps exist at once. */
private fun maxPixels(context: Context, copies: Int): Long {
    val memory = android.app.ActivityManager.MemoryInfo()
    context.getSystemService(android.app.ActivityManager::class.java).getMemoryInfo(memory)
    return ((memory.availMem - memory.threshold) / 2 / (4 * copies)).coerceAtLeast(3_000_000L)
}

private fun develop(bitmap: Bitmap, film: Film) {
    val w = bitmap.width
    film.render(w, bitmap.height,
        { y, row -> bitmap.getPixels(row, 0, w, 0, y, w, 1) },
        { y, row -> bitmap.setPixels(row, 0, w, 0, y, w, 1) })
}

/** Handwritten-style text in the bottom band of the Polaroid frame. */
private fun drawCaption(context: Context, bitmap: Bitmap, caption: String, dated: Boolean) {
    val short = minOf(bitmap.width, bitmap.height).toFloat()
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF2B2B33.toInt()
        typeface = hand(context)
        textSize = short * .065f
    }
    val room = bitmap.width - short * (if (dated) .42f else .16f)
    val length = paint.measureText(caption)
    if (length > room) paint.textSize *= room / length
    Canvas(bitmap).drawText(caption, short * .08f, bitmap.height - short * .065f, paint)
}


/** Caption handwriting: the app's own font or one of the system's. */
val HANDS = listOf("Caveat" to null, "Ozdobne" to "cursive", "Książkowe" to "serif", "Maszynowe" to "monospace")

private fun hand(context: Context): Typeface {
    val name = HANDS.getOrNull(context.getSharedPreferences("settings", 0).getInt("hand", 0))?.second
    return if (name == null) Typeface.createFromAsset(context.assets, "fonts/caveat.ttf") else Typeface.create(name, Typeface.NORMAL)
}

/** A print that has lived a little: creases, rubbed edges and one bent corner. */
private fun wear(bitmap: Bitmap) {
    val canvas = Canvas(bitmap)
    val w = bitmap.width.toFloat()
    val h = bitmap.height.toFloat()
    val short = minOf(w, h)
    val line = Paint(Paint.ANTI_ALIAS_FLAG)
    repeat(140) {
        line.color = 0x55FFFFFF
        line.strokeWidth = short * .0012f
        var x = Random.nextFloat() * w
        var y = Random.nextFloat() * h
        // most of the rubbing is along the edges
        if (it > 30) if (Random.nextBoolean()) x = if (Random.nextBoolean()) Random.nextFloat() * short * .02f else w - Random.nextFloat() * short * .02f
            else y = if (Random.nextBoolean()) Random.nextFloat() * short * .02f else h - Random.nextFloat() * short * .02f
        canvas.drawLine(x, y, x + (Random.nextFloat() - .5f) * short * .05f, y + (Random.nextFloat() - .5f) * short * .05f, line)
    }
    val bend = short * .11f
    val corner = Path().apply { moveTo(w - bend, 0f); lineTo(w, bend); lineTo(w - bend, bend); close() }
    canvas.drawPath(Path().apply { moveTo(w - bend, 0f); lineTo(w, 0f); lineTo(w, bend); close() }, Paint().apply { color = 0xFF15100C.toInt() })
    canvas.drawPath(corner, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFE4DAC4.toInt()
        setShadowLayer(short * .015f, -short * .006f, short * .006f, 0x88000000.toInt())
    })
}
