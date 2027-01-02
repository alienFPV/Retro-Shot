package pl.retroshot.app.ui

import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun store(context: Context, name: String) = context.getSharedPreferences(name, Context.MODE_PRIVATE)
private val PAPER = Color(0xFFEDE6D3)
// the last one is the eraser: it paints with the colour of the paper
private val PENS = listOf(Color(0xFF3A2A1E), Color(0xFF1F3A7A), Color(0xFFA32A22), Color(0xFF2F5D3A), PAPER)
private class Line(val pen: Int, val points: List<Offset>)

private fun id(uri: Uri) = uri.lastPathSegment ?: uri.toString()

fun isPinned(context: Context, uri: Uri) = store(context, "pins").getBoolean(id(uri), false)

fun togglePin(context: Context, uri: Uri) {
    val pins = store(context, "pins")
    pins.edit().putBoolean(id(uri), !pins.getBoolean(id(uri), false)).apply()
}

private fun added(context: Context, uri: Uri): String = runCatching {
    context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DATE_ADDED), null, null, null)?.use {
        if (it.moveToFirst()) SimpleDateFormat("dd.MM.yyyy  HH:mm", Locale.US).format(Date(it.getLong(0) * 1000)) else ""
    }
}.getOrNull() ?: ""

/** Strokes are kept as fractions of the card, so they fit every screen. */
private fun load(context: Context, uri: Uri): List<Line> =
    (store(context, "backs").getString(id(uri), "") ?: "").split(';').filter { it.isNotBlank() }.map { line ->
        Line(line.substringBefore('|', "0").toIntOrNull()?.coerceIn(0, 4) ?: 0, line.substringAfter('|').split(' ').mapNotNull { point ->
            val (x, y) = point.split(',').takeIf { it.size == 2 } ?: return@mapNotNull null
            Offset(x.toFloatOrNull() ?: return@mapNotNull null, y.toFloatOrNull() ?: return@mapNotNull null)
        })
    }.filter { it.points.isNotEmpty() }

/** The back of a print: write or draw on it with a finger. */
@Composable
fun PrintBack(uri: Uri, onClose: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val strokes = remember(uri) { mutableStateListOf<Line>().apply { addAll(load(context, uri)) } }
    val date = remember(uri) { added(context, uri) }
    var locked by remember(uri) { mutableStateOf(store(context, "locked").getBoolean(id(uri), false)) }
    var pen by remember { mutableIntStateOf(0) }
    val turn = remember { Animatable(90f) }
    LaunchedEffect(Unit) { turn.animateTo(0f, tween(350)) }
    fun close(lock: Boolean = false) {
        if (lock && strokes.isNotEmpty()) store(context, "locked").edit().putBoolean(id(uri), true).apply()
        val text = strokes.joinToString(";") { line -> "${line.pen}|" + line.points.joinToString(" ") { "${it.x},${it.y}" } }
        store(context, "backs").edit().putString(id(uri), text).apply()
        onClose()
    }
    BackHandler { close() }
    Column(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.9f)).pointerInput(Unit) { detectTapGestures { } }
        .systemBarsPadding().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center) {
        Column(Modifier.graphicsLayer { rotationY = turn.value }.shadow(12.dp).background(PAPER).padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(Modifier.fillMaxWidth().aspectRatio(0.8f).clipToBounds().pointerInput(uri, locked, pen) {
                if (!locked) awaitEachGesture {
                    // kept away from the edge, so the whole line stays on the card
                    fun at(p: Offset) = Offset((p.x / size.width).coerceIn(0.025f, 0.975f), (p.y / size.height).coerceIn(0.02f, 0.98f))
                    val down = awaitFirstDown()
                    down.consume()
                    strokes.add(Line(pen, listOf(at(down.position))))
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        strokes[strokes.lastIndex] = Line(pen, strokes.last().points + at(change.position))
                        change.consume()
                    }
                }
            }) {
                // old fountain pen: uneven width, ink bleeding into the paper, a few blots
                for (line in strokes) {
                    val ink = PENS[line.pen]
                    if (line.pen == 4) {
                        val spots = line.points.map { Offset(it.x * size.width, it.y * size.height) }
                        drawCircle(ink, size.width * 0.045f, spots[0])
                        for (i in 1 until spots.size) drawLine(ink, spots[i - 1], spots[i], size.width * 0.09f, StrokeCap.Round)
                        continue
                    }
                    val pen = size.width * 0.022f
                    val random = kotlin.random.Random(line.points.first().hashCode())
                    val points = line.points.map { Offset(it.x * size.width, it.y * size.height) }
                    drawCircle(ink.copy(alpha = 0.8f), pen * 0.65f, points[0])
                    for (i in 1 until points.size) {
                        val width = pen * (0.65f + random.nextFloat() * 0.6f)
                        val shake = Offset(random.nextFloat() - 0.5f, random.nextFloat() - 0.5f) * (pen * 0.5f)
                        drawLine(ink.copy(alpha = 0.18f), points[i - 1], points[i], width * 1.7f, StrokeCap.Round)
                        drawLine(ink.copy(alpha = 0.7f + random.nextFloat() * 0.3f), points[i - 1], points[i], width, StrokeCap.Round)
                        drawLine(ink.copy(alpha = 0.5f), points[i - 1] + shake, points[i] + shake, pen * 0.25f)
                    }
                }
            }
            Text(date, color = Color(0xFF6B6354), fontSize = 13.sp)
        }
        if (!locked) Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            for (i in 0..3) Box(Modifier.size(if (pen == i) 40.dp else 30.dp).background(PENS[i], CircleShape)
                .border(2.dp, PAPER, CircleShape).clickable { pen = i })
            RetroKey("Gumka", pen == 4, true) { pen = 4 }
        }
        Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (locked) RetroKey("Zamknij", false, true) { close() }
            else {
                RetroKey("Wyczyść", false, true) { strokes.clear() }
                RetroKey("Gotowe", false, true) { close(lock = true) }
            }
        }
    }
}
