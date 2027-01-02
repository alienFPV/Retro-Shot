@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package pl.retroshot.app.ui

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject

/** Hold a finger on the picture to look at it through a magnifying glass. */
fun Modifier.loupe(): Modifier = composed {
    var at by remember { mutableStateOf<Offset?>(null) }
    Modifier.pointerInput(Unit) {
        detectDragGesturesAfterLongPress(onDragStart = { at = it }, onDragEnd = { at = null }, onDragCancel = { at = null }) { change, _ ->
            at = change.position
        }
    }.drawWithContent {
        drawContent()
        val finger = at ?: return@drawWithContent
        val radius = 70.dp.toPx()
        val lens = finger - Offset(0f, radius * 1.3f)
        clipPath(Path().apply { addOval(Rect(lens, radius)) }) {
            drawRect(Color.Black)
            // the spot under the finger, shown enlarged above it
            drawContext.transform.translate(lens.x - finger.x, lens.y - finger.y)
            scale(2.5f, finger) { this@drawWithContent.drawContent() }
        }
        drawCircle(Color(0xFFD9B968), radius, lens, style = Stroke(5.dp.toPx()))
    }
}

private fun albums(context: Context) = context.getSharedPreferences("albums", 0)

/** Asks for an album name, or takes one of the existing ones, and puts the photo in it. */
@Composable
fun AddToAlbum(uri: Uri, onDone: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var name by remember { mutableStateOf("") }
    fun add(album: String) {
        val store = albums(context)
        store.edit().putStringSet(album, store.getStringSet(album, emptySet()).orEmpty() + uri.toString()).apply()
        onDone()
    }
    AlertDialog(onDismissRequest = onDone, title = { Text("Dodaj do albumu") },
        text = {
            Column {
                for (album in albums(context).all.keys.sorted()) TextButton({ add(album) }) { Text(album) }
                OutlinedTextField(name, { name = it }, label = { Text("Nowy album") }, singleLine = true)
            }
        },
        confirmButton = { TextButton({ if (name.isNotBlank()) add(name.trim()) }) { Text("Dodaj") } },
        dismissButton = { TextButton(onDone) { Text("Anuluj") } })
}

private val STORES = listOf("albums", "backs", "locked", "pins", "captions", "settings")

/** Drawings, captions, pins, albums and settings as one file. The photos themselves stay in the phone's gallery. */
private fun export(context: Context): String = JSONObject().also { all ->
    for (store in STORES) all.put(store, JSONObject().also { json ->
        for ((key, value) in context.getSharedPreferences(store, 0).all) json.put(key, when (value) {
            is Set<*> -> org.json.JSONArray(value.toList())
            is Float -> JSONObject().put("float", value.toDouble())
            else -> value
        })
    })
}.toString()

private fun restore(context: Context, text: String) {
    val all = JSONObject(text)
    for (store in STORES) {
        val json = all.optJSONObject(store) ?: continue
        val edit = context.getSharedPreferences(store, 0).edit()
        for (key in json.keys()) when (val value = json.get(key)) {
            is String -> edit.putString(key, value)
            is Boolean -> edit.putBoolean(key, value)
            is Int -> edit.putInt(key, value)
            is Long -> edit.putLong(key, value)
            is org.json.JSONArray -> edit.putStringSet(key, List(value.length()) { value.getString(it) }.toSet())
            is JSONObject -> edit.putFloat(key, value.getDouble("float").toFloat())
        }
        edit.apply()
    }
}

/** The list of albums, and an open album as a book with turning pages. */
@Composable
fun AlbumScreen(onClose: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var open by remember { mutableStateOf<String?>(null) }
    var changed by remember { mutableIntStateOf(0) }
    fun said(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { file ->
        if (file != null) said(if (runCatching { context.contentResolver.openOutputStream(file, "wt")!!.use { it.write(export(context).toByteArray()) } }.isSuccess)
            "Kopia zapisana" else "Nie udało się zapisać kopii")
    }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { file ->
        if (file != null) said(if (runCatching { restore(context, context.contentResolver.openInputStream(file)!!.use { it.readBytes().decodeToString() }) }.isSuccess)
            "Kopia przywrócona" else "To nie jest kopia z RetroShot")
        changed++
    }
    BackHandler { if (open != null) open = null else onClose() }
    Column(Modifier.fillMaxSize().background(Color(0xFF2A1B10)).systemBarsPadding().padding(14.dp)) {
        TextButton({ if (open != null) open = null else onClose() }) { Text("‹ Wróć", color = Color(0xFFF4EFE4)) }
        val album = open
        if (album == null) {
            val names = remember(changed) { albums(context).all.keys.sorted() }
            if (names.isEmpty()) Text("Nie masz jeszcze albumu. Otwórz zdjęcie i wybierz „Do albumu”.", color = Color(0xFFC9AE84))
            for (name in names) Text("📔  $name", color = Color(0xFFF4EFE4), fontSize = 22.sp,
                modifier = Modifier.fillMaxWidth().clickable { open = name }.padding(12.dp))
            Spacer(Modifier.weight(1f))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Button({ save.launch("retroshot-kopia.json") }) { Text("Zapisz kopię") }
                Button({ load.launch(arrayOf("*/*")) }) { Text("Przywróć kopię") }
            }
        } else {
            val photos = remember(album) { albums(context).getStringSet(album, emptySet()).orEmpty().sorted().map(Uri::parse)
                .filter { runCatching { context.contentResolver.openFileDescriptor(it, "r")!!.close() }.isSuccess } }
            val pages = photos.chunked(2)
            val state = rememberPagerState { pages.size }
            Text("$album  ·  ${minOf(state.currentPage + 1, pages.size)}/${pages.size}", color = Color(0xFFC9AE84))
            HorizontalPager(state, Modifier.fillMaxSize().padding(top = 10.dp)) { page ->
                Column(Modifier.fillMaxSize().graphicsLayer {
                    val turn = (state.currentPage - page) + state.currentPageOffsetFraction
                    rotationY = -turn.coerceIn(-1f, 1f) * 70f
                    transformOrigin = TransformOrigin(if (turn > 0) 0f else 1f, .5f)
                    cameraDistance = 16f * density
                }.background(Color(0xFFE8DCC0)).padding(22.dp), verticalArrangement = Arrangement.SpaceEvenly,
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    for (uri in pages[page]) Photo(uri, 1024, 0, ContentScale.Fit, Modifier.fillMaxWidth().weight(1f).padding(8.dp))
                }
            }
        }
    }
}
