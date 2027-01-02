package pl.retroshot.app.ui

import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
private fun load(context: Context, uri: Uri): List<List<Offset>> =
    (store(context, "backs").getString(id(uri), "") ?: "").split(';').filter { it.isNotBlank() }.map { line ->
        line.split(' ').mapNotNull { point ->
            val (x, y) = point.split(',').takeIf { it.size == 2 } ?: return@mapNotNull null
            Offset(x.toFloatOrNull() ?: return@mapNotNull null, y.toFloatOrNull() ?: return@mapNotNull null)
        }
    }

/** The back of a print: write or draw on it with a finger. */
@Composable
fun PrintBack(uri: Uri, onClose: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val strokes = remember(uri) { mutableStateListOf<List<Offset>>().apply { addAll(load(context, uri)) } }
    val date = remember(uri) { added(context, uri) }
    var locked by remember(uri) { mutableStateOf(store(context, "locked").getBoolean(id(uri), false)) }
    val turn = remember { Animatable(90f) }
    LaunchedEffect(Unit) { turn.animateTo(0f, tween(350)) }
    fun close(lock: Boolean = false) {
        if (lock && strokes.isNotEmpty()) store(context, "locked").edit().putBoolean(id(uri), true).apply()
        val text = strokes.joinToString(";") { line -> line.joinToString(" ") { "${it.x},${it.y}" } }
        store(context, "backs").edit().putString(id(uri), text).apply()
        onClose()
    }
    BackHandler { close() }
    Column(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.9f)).pointerInput(Unit) { detectTapGestures { } }
        .systemBarsPadding().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center) {
        Column(Modifier.graphicsLayer { rotationY = turn.value }.shadow(12.dp).background(Color(0xFFEDE6D3)).padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(Modifier.fillMaxWidth().aspectRatio(0.8f).clipToBounds().pointerInput(uri, locked) {
                if (!locked) awaitEachGesture {
                    // kept away from the edge, so the whole line stays on the card
                    fun at(p: Offset) = Offset((p.x / size.width).coerceIn(0.025f, 0.975f), (p.y / size.height).coerceIn(0.02f, 0.98f))
                    val down = awaitFirstDown()
                    down.consume()
                    strokes.add(listOf(at(down.position)))
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        strokes[strokes.lastIndex] = strokes.last() + at(change.position)
                        change.consume()
                    }
                }
            }) {
                // old fountain pen: uneven width, ink bleeding into the paper, a few blots
                val ink = Color(0xFF3A2A1E)
                val pen = size.width * 0.022f
                for (line in strokes) {
                    val random = kotlin.random.Random(line.first().hashCode())
                    val points = line.map { Offset(it.x * size.width, it.y * size.height) }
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
        Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (locked) RetroKey("Close", false, true) { close() }
            else {
                RetroKey("Clear", false, true) { strokes.clear() }
                RetroKey("Done", false, true) { close(lock = true) }
            }
        }
    }
}
