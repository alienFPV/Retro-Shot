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
import androidx.compose.ui.graphics.drawscope.Stroke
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
    val turn = remember { Animatable(90f) }
    LaunchedEffect(Unit) { turn.animateTo(0f, tween(350)) }
    fun close() {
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
            Canvas(Modifier.fillMaxWidth().aspectRatio(0.8f).clipToBounds().pointerInput(uri) {
                awaitEachGesture {
                    fun at(p: Offset) = Offset(p.x / size.width, p.y / size.height)
                    val down = awaitFirstDown()
                    strokes.add(listOf(at(down.position)))
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        strokes[strokes.lastIndex] = strokes.last() + at(change.position)
                        change.consume()
                    }
                }
            }) {
                val ink = Color(0xFF1F2A5A)
                for (line in strokes) {
                    val points = line.map { Offset(it.x * size.width, it.y * size.height) }
                    if (points.size == 1) drawCircle(ink, 2.dp.toPx(), points[0])
                    else if (points.size > 1) {
                        val path = Path().apply {
                            moveTo(points[0].x, points[0].y)
                            for (p in points) lineTo(p.x, p.y)
                        }
                        drawPath(path, ink, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                }
            }
            Text(date, color = Color(0xFF6B6354), fontSize = 13.sp)
        }
        Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RetroKey("Clear", false, true) { strokes.clear() }
            RetroKey("Done", false, true) { close() }
        }
    }
}
