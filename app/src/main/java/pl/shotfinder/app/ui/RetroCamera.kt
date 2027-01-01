package pl.shotfinder.app.ui

import android.view.HapticFeedbackConstants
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

/** Black leatherette: thousands of tiny light and dark grains. */
fun Modifier.leather() = drawWithCache {
    val random = Random(7)
    fun grains(n: Int) = List(n) { Offset(random.nextFloat() * size.width, random.nextFloat() * size.height) }
    val count = (size.width * size.height / 90f).toInt().coerceIn(0, 14000)
    val light = grains(count)
    val dark = grains(count)
    onDrawBehind {
        drawRect(Color(0xFF1C1A18))
        drawPoints(dark, PointMode.Points, Color(0xFF070606), 5f, StrokeCap.Round)
        drawPoints(light, PointMode.Points, Color(0xFF383430), 3f, StrokeCap.Round)
    }
}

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
fun RetroTop(
    flash: Int, flashEnabled: Boolean, timer: Int, grid: Int, auto: Boolean, shots: Int,
    onFlash: () -> Unit, onTimer: () -> Unit, onGrid: () -> Unit, onAuto: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().chrome().padding(horizontal = 12.dp, vertical = 6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Engraved("RetroShot", 18)
            Engraved("7.1", 9, Red)
            // frame counter window, like on a 36-exposure roll
            Box(Modifier.clip(RoundedCornerShape(5.dp)).background(Ink).padding(2.dp).clip(RoundedCornerShape(4.dp))
                .background(Cream).padding(horizontal = 10.dp)) { Engraved("%02d".format(shots % 37), 16) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Dial("FLASH", when (flash) { 0 -> "A"; 1 -> "ON"; else -> "OFF" }, flash, flashEnabled, onFlash)
            Dial("TIMER", if (timer == 0) "0" else "$timer", when (timer) { 0 -> 0; 3 -> 1; else -> 2 }, true, onTimer)
            Dial("GRID", listOf("—", "1/3", "φ")[grid], grid, true, onGrid)
            Dial("EXP", if (auto) "A" else "M", if (auto) 0 else 1, true, onAuto)
        }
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
    .padding(10.dp)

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
        Box(Modifier.size(58.dp).clip(CircleShape).tap(true, onSwitch), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) { metalDisc(size.minDimension / 2) }
            Text("⟲", color = Ink, fontSize = 22.sp)
        }
    }
}
