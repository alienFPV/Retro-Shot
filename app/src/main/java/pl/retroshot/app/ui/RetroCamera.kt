package pl.retroshot.app.ui

import android.view.HapticFeedbackConstants
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.Dp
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
import pl.retroshot.app.film.Look

private val Ink = Color(0xFF23211E)
private val Cream = Color(0xFFE9E1CD)
private val Red = Color(0xFFB3261E)
private val steel = listOf(Color(0xFFF1EEE6), Color(0xFFB9B6AE), Color(0xFFE2DFD7), Color(0xFF8E8B84), Color(0xFFCFCCC4))

/** Camera bodies for the best looks, modelled on classic camera types (no brands or logos). */
class Body(val name: String, val cover: Color, val metal: List<Color>, val accent: Color, val wood: Boolean = false, val corner: Int = 12,
    val button: Color = Color(0xFFB3261E), val bezel: Color = Color(0xFF4A4743))

fun bodyFor(look: Look): Body? = when (look) {
    Look.RETRO -> Body("70s SLR", Color(0xFF1C1A18), steel, Color(0xFFE0A526))
    Look.NOIR -> Body("RANGEFINDER", Color(0xFF0C0C0C),
        listOf(Color(0xFFFFFFFF), Color(0xFFBFC2C4), Color(0xFFE8EAEB), Color(0xFF85898C), Color(0xFFD5D8DA)), Color(0xFFD9D9D9), corner = 24,
        button = Color(0xFF34373A), bezel = Color(0xFF8B9093))
    Look.GOLDEN -> Body("COMPACT", Color(0xFF5A3119),
        listOf(Color(0xFFFFF0C2), Color(0xFFC9A24E), Color(0xFFF0D68C), Color(0xFF8F6D27), Color(0xFFD9B968)), Color(0xFFE8B84A), corner = 18,
        button = Color(0xFFD8741A), bezel = Color(0xFFA8853C))
    Look.SEPIA -> Body("BOX CAMERA", Color(0xFF6B4226),
        listOf(Color(0xFFEBD3A0), Color(0xFFA97F3C), Color(0xFFD4B06A), Color(0xFF6E4F20), Color(0xFFB8934F)), Color(0xFFC9975A), wood = true, corner = 4,
        button = Color(0xFFA97F3C), bezel = Color(0xFF8A5A34))
    Look.FADE -> Body("INSTANT", Color(0xFF3F4A48),
        listOf(Color(0xFFFFFCF3), Color(0xFFDDD6C5), Color(0xFFF6F1E4), Color(0xFFB4AC99), Color(0xFFE9E3D3)), Color(0xFF7FB7B0), corner = 30,
        button = Color(0xFFE0533D), bezel = Color(0xFFE9E3D3))
    Look.DISPOSABLE -> Body("ONE-USE · 27", Color(0xFF12656B),
        listOf(Color(0xFFF7F0DC), Color(0xFFE6DCBD), Color(0xFFF1E9CF), Color(0xFFC9BE9C), Color(0xFFE9DFC1)), Color(0xFFF2A33A), corner = 6,
        button = Color(0xFF3B3B3B), bezel = Color(0xFF2B2B2B))
    else -> null
}

/** The body on screen; read only while drawing. */
var currentBody by mutableStateOf(bodyFor(Look.RETRO)!!)

var soundsOn by mutableStateOf(true)

/** Battery saver: no animation that never stops. */
var saving by mutableStateOf(false)

/** Leather grain drawn once into a small tile and then only repeated. */
private val leatherBrush by lazy {
    val tile = android.graphics.Bitmap.createBitmap(256, 256, android.graphics.Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(tile)
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    val random = Random(7)
    for (i in 0 until 1400) {
        paint.color = if (i % 2 == 0) 0x99000000.toInt() else 0x30FFFFFF
        canvas.drawCircle(random.nextFloat() * 256f, random.nextFloat() * 256f, if (i % 2 == 0) 2.5f else 1.5f, paint)
    }
    ShaderBrush(ImageShader(tile.asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
}

fun Modifier.leather() = drawBehind {
    val body = currentBody
    drawRect(body.cover)
    if (body.wood) {
        // wood grain
        val random = Random(11)
        var x = 0f
        while (x < size.width) {
            drawLine(Color.Black.copy(alpha = 0.1f + random.nextFloat() * 0.25f), Offset(x, 0f),
                Offset(x + random.nextFloat() * 30f - 15f, size.height), 1f + random.nextFloat() * 5f)
            x += 6f + random.nextFloat() * 16f
        }
    } else if (body.name.startsWith("ONE-USE")) {
        // printed cardboard sleeve
        rotate(-28f) {
            drawRect(Color(0xFFF2A33A), Offset(-size.width, size.height * 0.72f), Size(size.width * 3, 26.dp.toPx()))
            drawRect(Color(0xFFF7F0DC), Offset(-size.width, size.height * 0.72f + 32.dp.toPx()), Size(size.width * 3, 8.dp.toPx()))
        }
    } else drawRect(leatherBrush)
}

/** Brushed chrome plate. */
private fun Modifier.chrome() = drawWithCache {
    val random = Random(3)
    val lines = List((size.height / 3f).toInt()) { it * 3f to random.nextFloat() * 0.18f }
    onDrawBehind {
        drawRect(Brush.verticalGradient(currentBody.metal))
        for ((y, a) in lines) drawLine(Color.White.copy(alpha = a), Offset(0f, y), Offset(size.width, y), 1f)
        drawLine(Color.Black.copy(alpha = 0.6f), Offset(0f, size.height - 1f), Offset(size.width, size.height - 1f), 3f)
    }
}

/** Side wall and drop shadow under a raised part. Drawn outside the bounds, so put it before any clip. */
private fun Modifier.raised(radius: Dp, depth: Dp = 4.dp, side: Color = Color(0xFF5E5A53)) = drawBehind {
    val r = CornerRadius(radius.toPx())
    val d = depth.toPx()
    drawRoundRect(Color.Black.copy(alpha = 0.22f), Offset(0f, d * 2f), size, r)
    drawRoundRect(Color.Black.copy(alpha = 0.35f), Offset(0f, d * 1.5f), size, r)
    drawRoundRect(side, Offset(0f, d), size, r)
}

/** Light along the top edge and shade along the bottom one. */
private fun Modifier.bevel(radius: Dp) = drawWithContent {
    drawContent()
    val w = 1.5.dp.toPx()
    drawRoundRect(
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.85f), Color.Transparent, Color.Black.copy(alpha = 0.45f))),
        Offset(w / 2, w / 2), Size(size.width - w, size.height - w), CornerRadius(radius.toPx()), style = Stroke(w),
    )
}

/** Shadow and side wall of a knob. Stays inside the canvas, so nothing gets cut off. */
/** Parts fly into place when the camera opens: from above (-1) or from below (1). */
private fun Modifier.entrance(from: Int, delay: Int = 0): Modifier = composed {
    val time = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(delay.toLong())
        time.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 250f))
    }
    Modifier.graphicsLayer {
        translationY = from * (1f - time.value) * 60.dp.toPx()
        alpha = time.value.coerceIn(0f, 1f)
    }
}

/** A short springy jump every time the value changes. */
private fun Modifier.pop(value: Any): Modifier = composed {
    val size = remember { Animatable(1f) }
    var last by remember { mutableStateOf(value) }
    LaunchedEffect(value) {
        if (value != last) {
            last = value
            size.snapTo(0.85f)
        }
        size.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 500f))
    }
    Modifier.graphicsLayer { scaleX = size.value; scaleY = size.value }
}

private fun DrawScope.metalBase(radius: Float) {
    drawCircle(Color.Black.copy(alpha = 0.4f), radius * 0.91f, center + Offset(0f, radius * 0.09f))
    drawCircle(Brush.horizontalGradient(listOf(Color(0xFF47443F), Color(0xFFA5A29A), Color(0xFF34322E))),
        radius * 0.9f, center + Offset(0f, radius * 0.06f))
}

private fun DrawScope.metalFace(radius: Float) {
    drawCircle(Brush.sweepGradient(currentBody.metal + currentBody.metal.reversed(), center), radius * 0.9f)
    // knurled edge
    for (i in 0 until 60) rotate(i * 6f) {
        drawLine(Ink.copy(alpha = 0.55f), center + Offset(0f, -radius * 0.89f), center + Offset(0f, -radius * 0.75f), radius * 0.035f)
    }
    drawCircle(Color.Black.copy(alpha = 0.3f), radius * 0.71f)
    drawCircle(Brush.linearGradient(listOf(Color.White, Color(0xFF8E8B84)),
        center - Offset(radius, radius) * 0.5f, center + Offset(radius, radius) * 0.5f), radius * 0.68f)
}

private fun DrawScope.metalDisc(radius: Float) {
    metalBase(radius)
    metalFace(radius)
}

private fun Modifier.tap(enabled: Boolean = true, action: () -> Unit): Modifier = composed {
    val view = LocalView.current
    Modifier.clickable(enabled = enabled) {
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        playClick()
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
                metalBase(size.minDimension / 2)
                rotate(angle) {
                    metalFace(size.minDimension / 2)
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
    Column(Modifier.entrance(-1)) {
    TopDeck()
    Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 8.dp)
        .raised(currentBody.corner.dp, 5.dp).clip(RoundedCornerShape(currentBody.corner.dp)).chrome().bevel(currentBody.corner.dp).drawBehind {
            // strap lugs on both sides
            for (x in listOf(16.dp.toPx(), size.width - 16.dp.toPx())) {
                val c = Offset(x, center.y)
                drawCircle(Color.Black.copy(alpha = 0.35f), 9.dp.toPx(), c + Offset(0f, 2.dp.toPx()))
                drawCircle(Brush.sweepGradient(steel + steel.reversed(), c), 9.dp.toPx(), c)
                drawCircle(Ink, 4.dp.toPx(), c)
            }
        }.padding(horizontal = 32.dp, vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically) {
        Column {
            Engraved("RetroShot", 18)
            Engraved(currentBody.name, 8)
        }
        Box(Modifier.border(1.dp, Ink, RoundedCornerShape(3.dp)).padding(horizontal = 7.dp)) { Engraved("9.3", 9, Red) }
        Box(Modifier.clip(RoundedCornerShape(5.dp)).background(Cream).border(2.dp, Ink, RoundedCornerShape(5.dp))
            .padding(horizontal = 10.dp)) {
            Box(Modifier.offset(y = drum.value.dp)) { Engraved("%02d".format(if (currentBody.name.startsWith("ONE-USE")) 27 - shots % 27 else shots % 37), 16) }
        }
        RetroKey("Menu", menu, true, onMenu)
    }
    }
}

/** What sticks out of the top of each camera type. */
@Composable
private fun TopDeck() {
    Canvas(Modifier.fillMaxWidth().padding(horizontal = 26.dp).height(38.dp)) {
        val body = currentBody
        val w = size.width
        val h = size.height
        val metal = Brush.verticalGradient(body.metal)
        fun block(x: Float, y: Float, width: Float, radius: Float = 8f, brush: Brush = metal) {
            drawRoundRect(brush, Offset(x, y), Size(width, h - y + radius), CornerRadius(radius))
            drawLine(Color.White.copy(alpha = 0.7f), Offset(x + radius, y + 2f), Offset(x + width - radius, y + 2f), 2f)
        }
        fun glass(x: Float, y: Float, width: Float, height: Float) {
            drawRoundRect(Ink, Offset(x - 4f, y - 4f), Size(width + 8f, height + 8f), CornerRadius(6f))
            drawRoundRect(Brush.linearGradient(listOf(Color(0xFF9CC3D6), Color(0xFF1B2A36), Color(0xFF39566B)),
                Offset(x, y), Offset(x + width, y + height)), Offset(x, y), Size(width, height), CornerRadius(4f))
        }
        fun knob(x: Float, width: Float) {
            block(x, h * 0.45f, width, 6f)
            var tooth = x + 6f
            while (tooth < x + width - 4f) {
                drawLine(Ink.copy(alpha = 0.6f), Offset(tooth, h * 0.52f), Offset(tooth, h * 0.95f), 3f)
                tooth += 9f
            }
        }
        when (body.name) {
            "70s SLR" -> {
                // pentaprism with a hot shoe, rewind and speed knobs
                val hump = Path().apply {
                    moveTo(w * 0.33f, h); lineTo(w * 0.42f, h * 0.18f); lineTo(w * 0.58f, h * 0.18f); lineTo(w * 0.67f, h); close()
                }
                drawPath(hump, metal)
                drawPath(hump, Ink, style = Stroke(2f))
                drawRect(Ink, Offset(w * 0.45f, h * 0.06f), Size(w * 0.1f, h * 0.14f))
                knob(w * 0.04f, w * 0.14f)
                knob(w * 0.8f, w * 0.16f)
            }
            "RANGEFINDER" -> {
                block(0f, h * 0.15f, w, 10f)
                glass(w * 0.07f, h * 0.38f, w * 0.1f, h * 0.42f)
                glass(w * 0.24f, h * 0.44f, w * 0.06f, h * 0.3f)
                glass(w * 0.4f, h * 0.34f, w * 0.22f, h * 0.5f)
                knob(w * 0.76f, w * 0.18f)
            }
            "COMPACT" -> {
                block(w * 0.04f, h * 0.08f, w * 0.34f, 12f)
                glass(w * 0.08f, h * 0.3f, w * 0.26f, h * 0.48f)
                for (i in 1..6) {
                    val x = w * (0.08f + 0.26f * i / 7f)
                    drawLine(Color.White.copy(alpha = 0.6f), Offset(x, h * 0.34f), Offset(x, h * 0.74f), 3f)
                }
                glass(w * 0.56f, h * 0.36f, w * 0.12f, h * 0.44f)
                knob(w * 0.8f, w * 0.14f)
            }
            "ONE-USE · 27" -> {
                // flash window, plastic finder, flash button and the thumb wheel
                val plastic = Brush.verticalGradient(listOf(Color(0xFF4A4A4A), Color(0xFF0E0E0E)))
                block(w * 0.02f, h * 0.05f, w * 0.3f, 5f, plastic)
                glass(w * 0.06f, h * 0.26f, w * 0.22f, h * 0.48f)
                block(w * 0.4f, h * 0.22f, w * 0.18f, 4f, plastic)
                glass(w * 0.43f, h * 0.44f, w * 0.12f, h * 0.38f)
                drawCircle(Color(0xFFF2A33A), h * 0.2f, Offset(w * 0.69f, h * 0.68f))
                drawCircle(Ink, h * 0.2f, Offset(w * 0.69f, h * 0.68f), style = Stroke(3f))
                knob(w * 0.79f, w * 0.2f)
            }
            "BOX CAMERA" -> {
                // leather carrying handle and two small finders
                val handle = Path().apply { moveTo(w * 0.28f, h); cubicTo(w * 0.33f, -h * 0.2f, w * 0.67f, -h * 0.2f, w * 0.72f, h) }
                drawPath(handle, Color(0xFF2E1A0E), style = Stroke(h * 0.3f, cap = StrokeCap.Round))
                drawPath(handle, Color(0xFFD4B06A), style = Stroke(2f))
                for (x in listOf(w * 0.28f, w * 0.72f)) drawCircle(metal, h * 0.24f, Offset(x, h * 0.82f))
                for (x in listOf(w * 0.05f, w * 0.83f)) {
                    block(x, h * 0.28f, w * 0.12f, 4f)
                    glass(x + w * 0.025f, h * 0.48f, w * 0.07f, h * 0.36f)
                }
            }
            else -> {
                // instant camera: flash, finder and a rounded hood
                block(w * 0.02f, h * 0.05f, w * 0.28f, 18f)
                glass(w * 0.07f, h * 0.28f, w * 0.18f, h * 0.44f)
                block(w * 0.34f, h * 0.55f, w * 0.32f, 14f)
                drawLine(Ink, Offset(w * 0.38f, h * 0.76f), Offset(w * 0.62f, h * 0.76f), 7f, StrokeCap.Round)
                block(w * 0.72f, h * 0.12f, w * 0.24f, 18f)
                glass(w * 0.78f, h * 0.34f, w * 0.12f, h * 0.42f)
            }
        }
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
    Row(Modifier.entrance(1, 80).fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.raised(26.dp).clip(RoundedCornerShape(26.dp)).chrome().bevel(26.dp).padding(4.dp)) {
            zooms.forEachIndexed { i, (text, on) ->
                val ink by animateColorAsState(if (on) Cream else Ink, tween(220), label = "ink")
                val dark by animateFloatAsState(if (on) 1f else 0f, tween(220), label = "dark")
                Box(Modifier.pop(on).size(44.dp).clip(CircleShape)
                    .background(Brush.radialGradient(listOf(Color(0xFF55514B).copy(alpha = dark), Color(0xFF0E0D0C).copy(alpha = dark))))
                    .tap { onZoom(i) }, contentAlignment = Alignment.Center) { Engraved(text, 12, ink) }
            }
        }
        Row(Modifier.pop(film).tap(true, onFilm), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp, 30.dp).raised(2.dp, 3.dp).background(Brush.verticalGradient(steel)))
            Column(Modifier.width(110.dp).raised(10.dp, 4.dp, Color(0xFF7A560F)).clip(RoundedCornerShape(10.dp)).background(color)
                .background(Brush.horizontalGradient(0f to Color.Black.copy(alpha = 0.35f), 0.25f to Color.White.copy(alpha = 0.3f),
                    0.65f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.4f)))
                .bevel(10.dp).padding(horizontal = 6.dp, vertical = 10.dp),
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
    onClose: () -> Unit, modifier: Modifier, scales: @Composable () -> Unit, keys: @Composable (Int) -> Unit,
) {
    val slide = remember { Animatable(1f) }
    LaunchedEffect(Unit) { slide.animateTo(0f, tween(160)) }
    Column(modifier.graphicsLayer { translationY = size.height * slide.value }.fillMaxWidth().clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)).leather()
        .pointerInput(Unit) { detectTapGestures { } }.navigationBarsPadding().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        var tab by rememberSaveable { mutableIntStateOf(0) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("Aparat", "Zdjęcie", "Wygląd", "Więcej").forEachIndexed { i, name -> RetroKey(name, tab == i, true) { tab = i } }
        }
        // the same height on every tab, so the menu does not jump
        Column(Modifier.fillMaxWidth().heightIn(min = 210.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (tab == 0) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).chrome().padding(8.dp),
            horizontalArrangement = Arrangement.SpaceBetween) {
            Dial("LAMPA", when (flash) { 0 -> "A"; 1 -> "ON"; else -> "NIE" }, flash, flashEnabled, onFlash)
            Dial("SAMOWYZWALACZ", "$timer", when (timer) { 0 -> 0; 3 -> 1; else -> 2 }, true, onTimer)
            Dial("SIATKA", listOf("—", "1/3", "φ")[grid], grid, true, onGrid)
            Dial("NAŚW.", if (auto) "A" else "M", if (auto) 0 else 1, true, onAuto)
        }
        scales()
            } else FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) { keys(tab) }
        }
        RetroKey("Zamknij", false, true, onClose)
    }
}

/** The new print slides out and develops; shaking the phone speeds it up. */
@Composable
fun DevelopingPrint(image: ImageBitmap, modifier: Modifier, pinned: Boolean, onPin: () -> Unit, onBack: () -> Unit, onDone: () -> Unit) {
    var time by remember(image) { mutableFloatStateOf(0f) }
    var out by remember(image) { mutableFloatStateOf(0f) }
    var shaken by remember { mutableStateOf(0L) }
    val context = LocalView.current.context
    DisposableEffect(Unit) {
        val manager = context.getSystemService(android.content.Context.SENSOR_SERVICE) as android.hardware.SensorManager
        val listener = object : android.hardware.SensorEventListener {
            override fun onSensorChanged(event: android.hardware.SensorEvent) {
                val (x, y, z) = event.values
                if (x * x + y * y + z * z > 220f) shaken = android.os.SystemClock.uptimeMillis()
            }
            override fun onAccuracyChanged(sensor: android.hardware.Sensor?, accuracy: Int) {}
        }
        manager.getDefaultSensor(android.hardware.Sensor.TYPE_ACCELEROMETER)?.let {
            manager.registerListener(listener, it, android.hardware.SensorManager.SENSOR_DELAY_GAME)
        }
        onDispose { manager.unregisterListener(listener) }
    }
    val done by rememberUpdatedState(onDone)
    LaunchedEffect(image) {
        var last = withFrameMillis { it }
        while (time < 1f) {
            val now = withFrameMillis { it }
            val step = (now - last).toFloat()
            last = now
            out = (out + step / 900f).coerceAtMost(1f)
            val fast = android.os.SystemClock.uptimeMillis() - shaken < 400
            time = (time + step / if (fast) 1500f else 7000f).coerceAtMost(1f)
        }
        kotlinx.coroutines.delay(5000)
        done()
    }
    Column(modifier.offset(y = (500 * (1f - out)).dp).rotate(3f).shadow(12.dp)
        .background(Cream).tap(true, onDone).padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(200.dp, 240.dp).background(Ink)) {
            Image(image, "Nowe zdjęcie", Modifier.fillMaxSize().alpha(time),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        }
        Box(Modifier.height(30.dp), contentAlignment = Alignment.Center) { Engraved(if (time < 1f) "POTRZĄŚNIJ" else "", 10) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            RetroKey(if (pinned) "Przypięte" else "Przypnij", pinned, true, onPin)
            RetroKey("Tył", false, true, onBack)
        }
    }
}

private fun playSamples(data: ShortArray, millis: Long) {
    if (!soundsOn) return
    runCatching {
        val track = android.media.AudioTrack(android.media.AudioManager.STREAM_MUSIC, 22050,
            android.media.AudioFormat.CHANNEL_OUT_MONO, android.media.AudioFormat.ENCODING_PCM_16BIT,
            data.size * 2, android.media.AudioTrack.MODE_STATIC)
        track.write(data, 0, data.size)
        track.play()
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ track.release() }, millis)
    }
}

/** Film winding ratchet, generated in code. */
fun playWind() {
    val random = Random(1)
    playSamples(ShortArray(11025) { i -> if (i % 1100 < 90) random.nextInt(-9000, 9000).toShort() else 0 }, 900)
}

/** Dry click of a dial or key. */
fun playClick() {
    val random = Random(5)
    playSamples(ShortArray(660) { i -> (random.nextInt(-7000, 7000) * (1f - i / 660f) * (1f - i / 660f)).toInt().toShort() }, 200)
}

/** Black viewfinder surround with four screws. */
fun Modifier.viewfinder() = this
    .raised(14.dp, 6.dp, Color(0xFF050404))
    .drawBehind {
        val bezel = currentBody.bezel
        drawRoundRect(Brush.verticalGradient(listOf(bezel, lerp(bezel, Color.Black, 0.75f))), cornerRadius = CornerRadius(14.dp.toPx()))
        val inset = 7.dp.toPx()
        for (x in listOf(inset, size.width - inset)) for (y in listOf(inset, size.height - inset)) {
            drawCircle(Brush.radialGradient(listOf(Color.White, Color(0xFF77746D)), Offset(x - 3f, y - 3f), 4.dp.toPx()), 3.5.dp.toPx(), Offset(x, y))
            drawLine(Ink, Offset(x - 5f, y - 5f), Offset(x + 5f, y + 5f), 2f)
        }
    }
    .bevel(14.dp)
    .padding(13.dp)
    .drawWithContent {
        drawContent()
        // the picture sits recessed inside the bezel
        val deep = 10.dp.toPx()
        drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.5f), Color.Transparent), 0f, deep), size = Size(size.width, deep))
        drawRect(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.35f), Color.Transparent), 0f, deep), size = Size(deep, size.height))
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
    val touch = remember { MutableInteractionSource() }
    val held by touch.collectIsPressedAsState()
    val drop by animateDpAsState(if (on || held) 3.dp else 0.dp, label = "key")
    val view = LocalView.current
    Box(Modifier.padding(top = drop, bottom = 6.dp - drop).raised(8.dp, 4.dp - drop, Color(0xFF8A8069))
        .clip(RoundedCornerShape(8.dp))
        .background(Brush.verticalGradient(if (on) listOf(Color(0xFFCFC6AE), Cream) else listOf(Cream, Color(0xFFC4BBA3))))
        .bevel(8.dp).alpha(if (enabled) 1f else 0.4f).clickable(touch, indication = null, enabled = enabled) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            playClick()
            onClick()
        }.padding(horizontal = 12.dp, vertical = 8.dp)) {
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
    var turns by remember { mutableStateOf(0) }
    val spin by animateFloatAsState(turns * -360f, tween(500), label = "switch")
    val wind = remember { Animatable(0f) }
    LaunchedEffect(busy) { if (!busy) { wind.animateTo(55f, tween(220)); wind.animateTo(0f, tween(350)) } }
    Row(modifier.entrance(1, 160).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        // last photo as a print tucked into a holder
        Box(Modifier.pop(thumbnail ?: Unit).size(58.dp).rotate(-4f).raised(1.dp, 4.dp, Color(0xFFA89F8A)).background(Cream).padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 11.dp)
            .background(Ink).tap(true, onGallery)) {
            thumbnail?.let { Image(it, "Ostatnia odbitka", Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop) }
        }
        Box(Modifier.size(92.dp).clickable(touch, indication = null, enabled = !busy, onClickLabel = "Zrób zdjęcie") {
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            onShoot()
        }) {
            Canvas(Modifier.fillMaxSize()) {
                val s = size.minDimension
                metalDisc(s / 2)
                drawCircle(Color(0xFF34312D), s * 0.28f)
                // red dome that sinks when pressed
                val down = (1f - travel) * s * 0.25f
                val top = center + Offset(0f, down - s * 0.035f)
                val cap = currentBody.button
                drawCircle(lerp(cap, Color.Black, 0.55f), s * 0.245f, center + Offset(0f, s * 0.015f))
                drawCircle(Brush.radialGradient(listOf(lerp(cap, Color.White, 0.4f), cap, lerp(cap, Color.Black, 0.45f)),
                    top - Offset(s * 0.08f, s * 0.08f), s * 0.34f), s * 0.24f, top)
                drawOval(Color.White.copy(alpha = 0.3f), top - Offset(s * 0.15f, s * 0.18f), Size(s * 0.17f, s * 0.09f))
            }
        }
        Canvas(Modifier.size(34.dp, 70.dp)) {
            rotate(wind.value, Offset(center.x, size.height * 0.8f)) {
                val foot = Offset(center.x, size.height * 0.8f)
                val head = Offset(center.x, size.height * 0.15f)
                val shade = Offset(3.dp.toPx(), 4.dp.toPx())
                drawLine(Color.Black.copy(alpha = 0.4f), foot + shade, head + shade, 10.dp.toPx(), StrokeCap.Round)
                drawLine(Brush.horizontalGradient(listOf(Color(0xFF6C6962), Color.White, Color(0xFF6C6962)),
                    center.x - 5.dp.toPx(), center.x + 5.dp.toPx()), foot, head, 10.dp.toPx(), StrokeCap.Round)
                drawCircle(Brush.radialGradient(listOf(Color(0xFF77726A), Color(0xFF0E0D0C)),
                    head - Offset(3.dp.toPx(), 3.dp.toPx()), 10.dp.toPx()), 8.dp.toPx(), head)
            }
        }
        Box(Modifier.size(58.dp).clip(CircleShape).tap(true) { turns++; onSwitch() }, contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) { metalDisc(size.minDimension / 2) }
            Text("⟲", color = Ink, fontSize = 22.sp, modifier = Modifier.rotate(spin))
        }
    }
}

/** Aperture blades close over the viewfinder and open again for every photo. */
@Composable
fun RetroIris(busy: Boolean, modifier: Modifier = Modifier) {
    val closed = remember { Animatable(0f) }
    var fired by remember { mutableStateOf(0) }
    LaunchedEffect(busy) { if (busy) fired++ }
    // keyed on the shot count, so a fast capture cannot cut the movement short
    LaunchedEffect(fired) {
        if (fired > 0) {
            closed.animateTo(1f, tween(120))
            closed.animateTo(0f, tween(280))
        }
    }
    Canvas(modifier) {
        val p = closed.value
        if (p <= 0.001f) return@Canvas
        val open = kotlin.math.hypot(size.width, size.height) / 2f / 0.866f * (1f - p)
        val corners = List(6) {
            val a = Math.toRadians(it * 60.0 + p * 70.0)
            center + Offset(kotlin.math.cos(a).toFloat(), kotlin.math.sin(a).toFloat()) * open
        }
        val blades = Path().apply {
            fillType = PathFillType.EvenOdd
            addRect(androidx.compose.ui.geometry.Rect(Offset.Zero, size))
            moveTo(corners[0].x, corners[0].y)
            for (c in corners.drop(1)) lineTo(c.x, c.y)
            close()
        }
        clipRect {
            drawPath(blades, Color(0xFF141311))
            for (i in 0 until 6) {
                val from = corners[i]
                val edge = corners[(i + 1) % 6] - from
                val far = if (open > 1f) corners[(i + 1) % 6] + edge * (size.maxDimension / open)
                    else center + Offset(size.maxDimension, 0f)
                drawLine(Color(0xFF6A665F), from, far, 2.dp.toPx())
            }
        }
    }
}

/** Working insides of the camera: gears, film transport, meter needle and ready lamp. */
@Composable
fun RetroTransport(shots: Int, busy: Boolean) {
    val wound by animateFloatAsState(shots.toFloat(), tween(700), label = "film")
    val kick by animateFloatAsState(if (busy) 1f else 0f, spring(dampingRatio = 0.25f, stiffness = 200f), label = "kick")
    var swayState: State<Float>? = null
    var tickState: State<Float>? = null
    if (!saving) {
    val idle = rememberInfiniteTransition(label = "idle2")
    val sway = idle.animateFloat(-1f, 1f, infiniteRepeatable(tween(1400), RepeatMode.Reverse), label = "sway")
    val tick = idle.animateFloat(0f, 360f, infiniteRepeatable(tween(9000, easing = LinearEasing)), label = "tick")
    swayState = sway
    tickState = tick
    }
    Canvas(Modifier.entrance(1, 120).fillMaxWidth().padding(horizontal = 14.dp).height(34.dp)) {
        val h = size.height
        val r = h * 0.46f
        val sway = swayState?.value ?: 0f
        val tick = tickState?.value ?: 0f

        fun gear(x: Float, angle: Float, radius: Float) {
            val c = Offset(x, h / 2)
            rotate(angle, c) {
                for (i in 0 until 10) rotate(i * 36f, c) {
                    drawLine(Color(0xFF9A968D), c, c + Offset(0f, -radius), radius * 0.24f)
                }
                drawCircle(Brush.sweepGradient(steel + steel.reversed(), c), radius * 0.76f, c)
                drawLine(Ink, c - Offset(radius * 0.5f, 0f), c + Offset(radius * 0.5f, 0f), radius * 0.16f)
            }
        }
        gear(r, wound * 240f + tick, r)
        gear(r * 2.75f, -(wound * 320f + tick * 1.4f), r * 0.72f)

        // film moving one frame for every photo
        val left = r * 4f
        val right = size.width - h * 2.6f
        val step = 14.dp.toPx()
        drawRect(Color(0xFF4A2C17), Offset(left, h * 0.08f), Size(right - left, h * 0.84f))
        clipRect(left, 0f, right, h) {
            var x = left - step + (wound * step * 5f) % step
            while (x < right) {
                for (y in listOf(h * 0.15f, h * 0.71f)) {
                    drawRoundRect(Color(0xFF0B0A09), Offset(x, y), Size(step * 0.5f, h * 0.14f), CornerRadius(3f))
                }
                x += step
            }
            var edge = left - step * 5f + (wound * step * 5f) % (step * 5f)
            while (edge < right) {
                drawRect(Color(0xFF8A5A34), Offset(edge + 3f, h * 0.35f), Size(step * 5f - 6f, h * 0.3f))
                edge += step * 5f
            }
        }

        // meter window with a swinging needle
        val meter = Offset(size.width - h * 2.4f, 0f)
        drawRoundRect(Cream, meter, Size(h * 1.6f, h), CornerRadius(6f))
        val foot = meter + Offset(h * 0.8f, h * 0.92f)
        rotate(sway * 7f + kick * 38f, foot) {
            drawLine(Red, foot, foot - Offset(0f, h * 0.78f), 2.dp.toPx(), StrokeCap.Round)
        }
        drawCircle(Ink, h * 0.1f, foot)

        // lamp: pulses green when ready, red while the photo is being saved
        val lamp = Offset(size.width - h * 0.3f, h / 2)
        val light = if (busy) Color(0xFFFF4A3D) else Color(0xFF5BD16A)
        drawCircle(light.copy(alpha = 0.25f + 0.1f * sway), h * 0.3f, lamp)
        drawCircle(light, h * 0.17f, lamp)
    }
}
