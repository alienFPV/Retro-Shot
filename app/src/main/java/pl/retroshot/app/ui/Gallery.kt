package pl.retroshot.app.ui

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.graphics.ImageDecoder
import android.net.Uri
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pl.retroshot.app.camera.captions
import pl.retroshot.app.camera.recaption
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class Shot(val id: Long, val name: String, val uri: Uri)

/** Only finished photos; the untouched originals stay in the Photos app. */
private fun photos(context: Context): List<Shot> = buildList {
    val table = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    context.contentResolver.query(table, arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME),
        MediaStore.MediaColumns.DISPLAY_NAME + " LIKE ?", arrayOf("RSX%"), MediaStore.MediaColumns.DATE_ADDED + " DESC"
    )?.use {
        while (it.moveToNext()) add(Shot(it.getLong(0), it.getString(1).substringBeforeLast('.'),
            ContentUris.withAppendedId(table, it.getLong(0))))
    }
}

@Composable
private fun handwritten() = FontFamily(Font("fonts/caveat.ttf", LocalContext.current.assets))

private fun label(context: Context, shot: Shot): String = captions(context).getString(shot.name, null)
    ?: shot.name.substringAfterLast('_').toLongOrNull()
        ?.let { SimpleDateFormat("yyyy.MM.dd HH:mm", Locale.US).format(Date(it)) } ?: ""

@Composable
fun Photo(uri: Uri, size: Int, version: Int, scale: ContentScale, modifier: Modifier) {
    val context = LocalContext.current
    val image by produceState<ImageBitmap?>(null, uri, version) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                    val long = maxOf(info.size.width, info.size.height)
                    if (long > size) decoder.setTargetSize(info.size.width * size / long, info.size.height * size / long)
                }.asImageBitmap()
            }.getOrNull()
        }
    }
    Box(modifier) { image?.let { Image(it, "Zdjęcie", Modifier.fillMaxSize(), contentScale = scale) } }
}

/** A sagging rope with up to three prints pegged to it. */
@Composable
private fun Line(shots: List<Shot>, onOpen: (Shot) -> Unit) {
    val context = LocalContext.current
    Box(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Canvas(Modifier.fillMaxWidth().height(50.dp)) {
            val y = 14.dp.toPx()
            val rope = Path().apply {
                moveTo(0f, y)
                quadraticBezierTo(size.width / 2, y + 22.dp.toPx(), size.width, y)
            }
            drawPath(rope, Color(0xFF7A6242), style = Stroke(5.dp.toPx()))
            drawPath(rope, Color(0xFFC9AE84), style = Stroke(2.dp.toPx()))
            for (x in listOf(0f, size.width)) drawCircle(Color(0xFF8A704A), 7.dp.toPx(), Offset(x, y))
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            for (index in 0..2) {
                val shot = shots.getOrNull(index)
                if (shot == null) Spacer(Modifier.weight(1f)) else {
                    val drop = if (index == 1) 16.dp else 10.dp
                    Box(Modifier.weight(1f).rotate((shot.id % 7 - 3).toFloat()), contentAlignment = Alignment.TopCenter) {
                        Column(Modifier.padding(top = drop + 14.dp).shadow(6.dp).background(Color(0xFFFBFAF6))
                            .clickable { onOpen(shot) }.padding(7.dp)) {
                            Photo(shot.uri, 500, 0, ContentScale.Fit, Modifier.fillMaxWidth().aspectRatio(0.75f))
                            Text(label(context, shot), color = Color(0xFF55524C), fontFamily = handwritten(), fontSize = 15.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().padding(top = 3.dp))
                        }
                        Box(Modifier.padding(top = drop - 8.dp).size(9.dp, 36.dp).background(Color(0xFFD2A56B)),
                            contentAlignment = Alignment.Center) {
                            Box(Modifier.size(11.dp, 3.dp).background(Color(0xFF9A9A9A)))
                        }
                        if (isPinned(context, shot.uri)) Text("📌", fontSize = 18.sp, modifier = Modifier.align(Alignment.TopEnd))
                    }
                }
            }
        }
    }
}

@Composable
fun Gallery(onDeleted: (Uri) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf(photos(context)) }
    var open by remember { mutableStateOf<Shot?>(null) }
    var sure by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf<String?>(null) }
    var version by remember { mutableIntStateOf(0) }
    var shelf by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var flipped by remember { mutableStateOf(false) }
    var pins by remember { mutableIntStateOf(0) }
    val hung = remember(list, pins) { list.sortedByDescending { isPinned(context, it.uri) } }
    BackHandler { if (open != null) open = null else onClose() }
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF3B2616), Color(0xFF120B06))))
        .pointerInput(Unit) {}.systemBarsPadding()) {
        val shown = open
        Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            Chip("‹ Wróć", false) { if (shown != null) open = null else onClose() }
            if (shown == null) Text("${list.size} odbitek", color = Color(0xFFC9AE84))
            if (shown == null) Chip("📔 Albumy", false) { shelf = true }
            else {
                Chip("✎ Podpisz", false) { draft = captions(context).getString(shown.name, "") }
                Chip("Udostępnij", false) {
                    val send = Intent(Intent.ACTION_SEND).setType("image/jpeg").putExtra(Intent.EXTRA_STREAM, shown.uri)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    send.clipData = android.content.ClipData.newRawUri("", shown.uri)
                    context.startActivity(Intent.createChooser(send, "Udostępnij zdjęcie"))
                }
                Chip(if (sure) "Na pewno" else "Usuń", sure) {
                    if (!sure) sure = true else {
                        if (runCatching { context.contentResolver.delete(shown.uri, null, null) }.getOrDefault(0) > 0) {
                            onDeleted(shown.uri)
                            list = list - shown
                            open = null
                        } else Toast.makeText(context, "Nie udało się usunąć", Toast.LENGTH_SHORT).show()
                        sure = false
                    }
                }
            }
        }
        if (shown != null) {
            Photo(shown.uri, 2048, version, ContentScale.Fit, Modifier.fillMaxWidth().weight(1f).clickable { flipped = true }.loupe())
            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                val pinned = pins >= 0 && isPinned(context, shown.uri)
                Chip(if (pinned) "📌 Odepnij" else "📌 Przypnij", pinned) { togglePin(context, shown.uri); pins++ }
                Chip("↻ Na odwrocie", false) { flipped = true }
                Chip("📔 Do albumu", false) { adding = true }
            }
        } else LazyColumn(Modifier.fillMaxSize()) {
            items(hung.chunked(3)) { row -> Line(row) { open = it; sure = false } }
        }
        val text = draft
        if (text != null && shown != null) AlertDialog(
            onDismissRequest = { draft = null },
            title = { Text("Podpis") },
            text = { OutlinedTextField(text, { draft = it.take(28) }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    draft = null
                    captions(context).edit().apply {
                        if (text.isBlank()) remove(shown.name) else putString(shown.name, text)
                    }.apply()
                    scope.launch {
                        val done = withContext(Dispatchers.IO) { runCatching { recaption(context, shown.uri, shown.name, text) } }
                        version++
                        if (done.isFailure) Toast.makeText(context, "Nie udało się zmienić zdjęcia", Toast.LENGTH_SHORT).show()
                    }
                }) { Text("Zapisz") }
            },
            dismissButton = { TextButton(onClick = { draft = null }) { Text("Anuluj") } }
        )
    }
    val face = open
    if (adding && face != null) AddToAlbum(face.uri) { adding = false }
    if (shelf) AlbumScreen { shelf = false }
    if (flipped && face != null) PrintBack(face.uri) { flipped = false }
}
