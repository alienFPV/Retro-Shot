package pl.shotfinder.app.ui

import android.view.HapticFeedbackConstants
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.random.Random

private val Ink = Color(0xFF23211E)
private val Cream = Color(0xFFE9E1CD)
private val Red = Color(0xFFB3261E)
private val steel = listOf(Color(0xFFF1EEE6), Color(0xFFB9B6AE), Color(0xFFE2DFD7), Color(0xFF8E8B84), Color(0xFFCFCCC4))

/** Leather grain drawn once into a small tile and then only repeated. */
private val leatherBrush by lazy {
    val tile = android.graphics.Bitmap.createBitmap(256, 256, android.graphics.Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(tile)
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    val random = Random(7)
    canvas.drawColor(0xFF1C1A18.toInt())
    for (i in 0 until 1400) {
        paint.color = (if (i % 2 == 0) 0xFF070606 else 0xFF383430).toInt()
        canvas.drawCircle(random.nextFloat() * 256f, random.nextFloat() * 256f, if (i % 2 == 0) 2.5f else 1.5f, paint)
    }
    ShaderBrush(ImageShader(tile.asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
}

fun Modifier.leather() = drawBehind { drawRect(leatherBrush) }

/** Brushed chrome plate. */
private fun Modifier.chrome() = drawWithCache {
    val random = Random(3)
    val lines = List((size.height / 3f).toInt()) { it * 3f to random.nextFloat() * 0.18f }
    onDrawBehind {
        drawRect(Brush.verticalGradient(steel))
        for ((y, a) in lines) drawLine(Color.White.copy(alpha = a), Offset(0f, y), Offset(size.width, y), 1f)
        drawLine(Color.Black.copy(alpha = 0.6f), Offset(0f, size.height - 1f), Offset(size.width, size.height - 1f), 3f)
    }
}

private fun DrawScope.metalDisc(radius: Float) {
    drawCircle(Color.Black.copy(alpha = 0.45f), radius, center + Offset(0f, radius * 0.09f))
    drawCircle(Brush.sweepGradient(steel + steel.reversed(), center), radius * 0.97f)
    // knurled edge
    for (i in 0 until 60) rotate(i * 6f) {
        drawLine(Ink.copy(alpha = 0.55f), center + Offset(0f, -radius * 0.96f), center + Offset(0f, -radius * 0.8f), radius * 0.035f)
    }
    drawCircle(Brush.linearGradient(listOf(Color(0xFFF6F3EB), Color(0xFF9A978F))), radius * 0.74f)
}

private fun Modifier.tap(enabled: Boolean = true, action: () -> Unit): Modifier = composed {
    val view = LocalView.current
    Modifier.clickable(enabled = enabled) {
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        action()
    }
}

@Composable
private fun Engraved(text: String, size: Int = 10, color: Color = Ink) =
    Text(text, color = color, fontSize = size.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)

/** A dial that clicks round to the chosen position. */
@Composable
private fun Dial(name: String, value: String, position: Int, enabled: Boolean = true, onClick: () -> Unit) {
    val angle by animateFloatAsState(position * 60f, label = "dial")
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.alpha(if (enabled) 1f else 0.4f)) {
        Box(Modifier.size(50.dp).clip(CircleShape).tap(enabled, onClick), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                rotate(angle) {
                    metalDisc(size.minDimension / 2)
                    drawCircle(Red, size.minDimension * 0.04f, Offset(center.x, size.height * 0.17f))
                }
            }
            Engraved(value, 11)
        }
        Engraved(name, 9)
    }
}

@Composable
fun RetroTop(shots: Int, menu: Boolean, onMenu: () -> Unit) {
    val drum = remember { Animatable(0f) }
    LaunchedEffect(shots) { drum.snapTo(-18f); drum.animateTo(0f, tween(450)) }
    Row(Modifier.fillMaxWidth().chrome().drawBehind {
        // strap lugs on both sides
        for (x in listOf(0f, size.width)) {
            drawCircle(Ink, 11.dp.toPx(), Offset(x, center.y))
            drawCircle(Color(0xFFCFCCC4), 6.dp.toPx(), Offset(x, center.y))
        }
    }.padding(horizontal = 18.dp, vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically) {
        Engraved("RetroShot", 18)
        Box(Modifier.border(1.dp, Ink, RoundedCornerShape(3.dp)).padding(horizontal = 7.dp)) { Engraved("7.3", 9, Red) }
        Box(Modifier.clip(RoundedCornerShape(5.dp)).background(Cream).border(2.dp, Ink, RoundedCornerShape(5.dp))
            .padding(horizontal = 10.dp)) {
            Box(Modifier.offset(y = drum.value.dp)) { Engraved("%02d".format(shots % 37), 16) }
        }
        RetroKey("Menu", menu, true, onMenu)
    }
}

/** Metal scale with a red needle; tap or drag to set. */
@Composable
fun RetroScale(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    val change by rememberUpdatedState(onChange)
    fun at(x: Float, width: Int) =
        change(range.start + (x / width).coerceIn(0f, 1f) * (range.endInclusive - range.start))
    Column(Modifier.fillMaxWidth()) {
        Engraved(label, 10, Cream)
        Canvas(Modifier.fillMaxWidth().height(34.dp)
            .pointerInput(range) { detectTapGestures { at(it.x, size.width) } }
            .pointerInput(range) { detectHorizontalDragGestures { event, _ -> at(event.position.x, size.width) } }) {
            drawRect(Brush.verticalGradient(steel))
            for (i in 0..40) {
                val x = size.width * i / 40f
                drawLine(Ink, Offset(x, 0f), Offset(x, size.height * if (i % 10 == 0) 0.6f else 0.3f), 2f)
            }
            val x = size.width * ((value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
            drawLine(Red, Offset(x, 0f), Offset(x, size.height), 4.dp.toPx())
        }
    }
}

/** Zoom positions engraved on a lens ring, and the loaded film cassette. */
@Composable
fun RetroLensRow(zooms: List<Pair<String, Boolean>>, onZoom: (Int) -> Unit, film: String, color: Color, onFilm: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.clip(RoundedCornerShape(22.dp)).chrome().padding(4.dp)) {
            zooms.forEachIndexed { i, (text, on) ->
                Box(Modifier.size(44.dp).clip(CircleShape).background(if (on) Ink else Color.Transparent)
                    .tap { onZoom(i) }, contentAlignment = Alignment.Center) { Engraved(text, 12, if (on) Cream else Ink) }
            }
        }
        Row(Modifier.tap(true, onFilm), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp, 30.dp).background(Brush.horizontalGradient(steel)))
            Column(Modifier.width(110.dp).clip(RoundedCornerShape(6.dp)).background(color).padding(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Engraved(film.uppercase(), 12, Ink)
                Engraved("ISO 400 · 36", 8, Ink)
            }
        }
    }
}

/** Settings drawer: dials, scales and the function keys. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RetroDrawer(
    flash: Int, flashEnabled: Boolean, timer: Int, grid: Int, auto: Boolean,
    onFlash: () -> Unit, onTimer: () -> Unit, onGrid: () -> Unit, onAuto: () -> Unit,
    onClose: () -> Unit, modifier: Modifier, scales: @Composable () -> Unit, keys: @Composable () -> Unit,
) {
    val slide = remember { Animatable(1f) }
    LaunchedEffect(Unit) { slide.animateTo(0f, tween(160)) }
    Column(modifier.graphicsLayer { translationY = size.height * slide.value }.fillMaxWidth().clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)).leather()
        .pointerInput(Unit) { detectTapGestures { } }.navigationBarsPadding().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).chrome().padding(8.dp),
            horizontalArrangement = Arrangement.SpaceBetween) {
            Dial("FLASH", when (flash) { 0 -> "A"; 1 -> "ON"; else -> "OFF" }, flash, flashEnabled, onFlash)
            Dial("TIMER", "$timer", when (timer) { 0 -> 0; 3 -> 1; else -> 2 }, true, onTimer)
            Dial("GRID", listOf("—", "1/3", "φ")[grid], grid, true, onGrid)
            Dial("EXP", if (auto) "A" else "M", if (auto) 0 else 1, true, onAuto)
        }
        scales()
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { keys() }
        RetroKey("Close", false, true, onClose)
    }
}

/** The new print slides up and slowly develops. */
@Composable
fun DevelopingPrint(image: ImageBitmap, modifier: Modifier, onDone: () -> Unit) {
    val time = remember(image) { Animatable(0f) }
    LaunchedEffect(image) { time.animateTo(1f, tween(3200)); onDone() }
    Box(modifier.offset(y = (300 * (1f - (time.value * 4f).coerceAtMost(1f))).dp).rotate(3f).shadow(12.dp)
        .background(Cream).tap(true, onDone).padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 38.dp)) {
        Box(Modifier.size(200.dp, 240.dp).background(Ink)) {
            Image(image, "New print", Modifier.fillMaxSize().alpha(time.value),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        }
    }
}

/** Film winding ratchet, generated in code. */
fun playWind() {
    runCatching {
        val rate = 22050
        val random = Random(1)
        val data = ShortArray(rate / 2) { i -> if (i % 1100 < 90) random.nextInt(-9000, 9000).toShort() else 0 }
        val track = android.media.AudioTrack(android.media.AudioManager.STREAM_MUSIC, rate,
            android.media.AudioFormat.CHANNEL_OUT_MONO, android.media.AudioFormat.ENCODING_PCM_16BIT,
            data.size * 2, android.media.AudioTrack.MODE_STATIC)
        track.write(data, 0, data.size)
        track.play()
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ track.release() }, 900)
    }
}

/** Black viewfinder surround with four screws. */
fun Modifier.viewfinder() = this
    .shadow(10.dp, RoundedCornerShape(14.dp))
    .background(Brush.verticalGradient(listOf(Color(0xFF4A4743), Color(0xFF0B0A09))), RoundedCornerShape(14.dp))
    .drawBehind {
        val inset = 5.dp.toPx()
        for (x in listOf(inset, size.width - inset)) for (y in listOf(inset, size.height - inset)) {
            drawCircle(Color(0xFFB9B6AE), 3.dp.toPx(), Offset(x, y))
            drawLine(Ink, Offset(x - 5f, y - 5f), Offset(x + 5f, y + 5f), 2f)
        }
    }
    .padding(7.dp)
    .drawWithContent {
        drawContent()
        drawRect(Brush.linearGradient(0f to Color.White.copy(alpha = 0.13f), 0.35f to Color.Transparent))
        val m = 22.dp.toPx(); val l = 18.dp.toPx(); val c = Cream.copy(alpha = 0.7f)
        for ((x, dx) in listOf(m to l, size.width - m to -l)) for ((y, dy) in listOf(m to l, size.height - m to -l)) {
            drawLine(c, Offset(x, y), Offset(x + dx, y), 3f)
            drawLine(c, Offset(x, y), Offset(x, y + dy), 3f)
        }
    }

/** Small raised key for the secondary functions. */
@Composable
fun RetroKey(label: String, on: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    val drop by animateDpAsState(if (on) 3.dp else 0.dp, label = "key")
    Box(Modifier.padding(top = drop, bottom = 3.dp - drop).shadow(3.dp - drop, RoundedCornerShape(8.dp))
        .clip(RoundedCornerShape(8.dp))
        .background(Brush.verticalGradient(if (on) listOf(Color(0xFFCFC6AE), Cream) else listOf(Cream, Color(0xFFC4BBA3))))
        .alpha(if (enabled) 1f else 0.4f).tap(enabled, onClick).padding(horizontal = 12.dp, vertical = 8.dp)) {
        Engraved(label.uppercase(), 11, if (on) Red else Ink)
    }
}

@Composable
fun RetroShutterRow(
    thumbnail: ImageBitmap?, busy: Boolean, onGallery: () -> Unit, onShoot: () -> Unit, onSwitch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val travel by animateFloatAsState(if (pressed || busy) 0.86f else 1f, label = "shutter")
    val view = LocalView.current
    val wind = remember { Animatable(0f) }
    LaunchedEffect(busy) { if (!busy) { wind.animateTo(55f, tween(220)); wind.animateTo(0f, tween(350)) } }
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        // last photo as a print tucked into a holder
        Box(Modifier.size(58.dp).rotate(-4f).shadow(4.dp).background(Cream).padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 11.dp)
            .background(Ink).tap(true, onGallery)) {
            thumbnail?.let { Image(it, "Last photo", Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop) }
        }
        Box(Modifier.size(86.dp).clickable(touch, indication = null, enabled = !busy, onClickLabel = "Take photo") {
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            onShoot()
        }) {
            Canvas(Modifier.fillMaxSize()) {
                metalDisc(size.minDimension / 2)
                drawCircle(Color(0xFF55524C), size.minDimension * 0.29f)
                drawCircle(Brush.radialGradient(listOf(Color(0xFFE4574C), Red, Color(0xFF6E120D)), center - Offset(12f, 12f),
                    size.minDimension * 0.34f), size.minDimension * 0.26f * travel)
            }
        }
        Canvas(Modifier.size(34.dp, 70.dp)) {
            rotate(wind.value, Offset(center.x, size.height * 0.8f)) {
                drawLine(Color(0xFFB9B6AE), Offset(center.x, size.height * 0.8f), Offset(center.x, size.height * 0.15f), 9.dp.toPx(), StrokeCap.Round)
                drawCircle(Ink, 7.dp.toPx(), Offset(center.x, size.height * 0.15f))
            }
        }
        Box(Modifier.size(58.dp).clip(CircleShape).tap(true, onSwitch), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) { metalDisc(size.minDimension / 2) }
            Text("⟲", color = Ink, fontSize = 22.sp)
        }
    }
}
