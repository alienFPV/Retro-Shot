package pl.retroshot.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import java.util.concurrent.Executors
import android.net.Uri
import android.provider.Settings
import android.util.Size
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ZoomState
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.view.HapticFeedbackConstants
import androidx.compose.ui.platform.LocalView
import pl.retroshot.app.camera.cameraReport
import pl.retroshot.app.camera.wideLenses
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.material3.AlertDialog
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.abs
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.Observer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pl.retroshot.app.camera.savePhoto
import pl.retroshot.app.camera.saveStyled
import pl.retroshot.app.camera.saveStrip
import pl.retroshot.app.camera.applyPreview
import pl.retroshot.app.camera.HANDS
import pl.retroshot.app.film.Film
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import pl.retroshot.app.film.Look
import pl.retroshot.app.film.Tune
import pl.retroshot.app.film.Frame
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import pl.retroshot.app.film.FRAME_BORDER
import pl.retroshot.app.film.FRAME_COLOR
import pl.retroshot.app.film.FRAME_RADIUS
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.material3.Slider
import androidx.compose.ui.graphics.Brush
import java.util.Locale

private fun ComponentActivity.cameraGranted() =
    ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

@Composable
fun CameraApp(activity: ComponentActivity) {
    var granted by remember { mutableStateOf(activity.cameraGranted()) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    DisposableEffect(activity) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) granted = activity.cameraGranted()
        }
        activity.lifecycle.addObserver(observer)
        onDispose { activity.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(Unit) { if (!granted) ask.launch(Manifest.permission.CAMERA) }

    if (granted) CameraScreen(activity) else Column(
        Modifier.fillMaxSize().background(Color.Black).padding(32.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Aplikacja potrzebuje aparatu, żeby pokazać podgląd.", color = Color.White, textAlign = TextAlign.Center)
        Spacer(Modifier.height(20.dp))
        Button(onClick = { ask.launch(Manifest.permission.CAMERA) }) { Text("Zezwól na aparat") }
        TextButton(onClick = {
            activity.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", activity.packageName, null))
            )
        }) { Text("Otwórz ustawienia") }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun CameraScreen(activity: ComponentActivity) {
    fun newCamera(selector: CameraSelector) = LifecycleCameraController(activity).apply {
        setEnabledUseCases(CameraController.IMAGE_CAPTURE or CameraController.IMAGE_ANALYSIS)
        cameraSelector = selector
        imageCaptureMode = ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
    }
    var camera by remember { mutableStateOf(newCamera(CameraSelector.DEFAULT_BACK_CAMERA)) }
    var front by remember { mutableStateOf(false) }
    var flash by remember { mutableIntStateOf(ImageCapture.FLASH_MODE_OFF) }
    var ratio by remember { mutableFloatStateOf(1f) }
    // Routes to the wide lens; those that gave no image are dropped from the list.
    var wides by remember { mutableStateOf(wideLenses(activity)) }
    var smart by remember { mutableStateOf(true) }
    var manualEv by remember { mutableFloatStateOf(0f) }
    val prefs = remember { activity.getSharedPreferences("settings", 0) }
    var look by remember { mutableStateOf(Look.entries.find { it.name == activity.intent.getStringExtra("look") }
        ?: Look.entries.getOrElse(prefs.getInt("look", Look.RETRO.ordinal)) { Look.NONE }) }
    var frame by remember { mutableStateOf(Frame.entries.getOrElse(prefs.getInt("frame", 0)) { Frame.ROUNDED }) }
    var twice by remember { mutableStateOf(false) }
    var first by remember { mutableStateOf<Uri?>(null) }
    val body = bodyFor(look)
    val retro = body != null
    if (body != null) SideEffect { currentBody = body }
    var polaroid by remember { mutableStateOf(prefs.getBoolean("polaroid", true)) }
    remember { soundsOn = prefs.getBoolean("sounds", true) }
    remember { saving = prefs.getBoolean("saving", false) }
    var hand by remember { mutableIntStateOf(prefs.getInt("hand", 0).coerceIn(0, HANDS.lastIndex)) }
    var worn by remember { mutableStateOf(prefs.getBoolean("worn", false)) }
    var tutorial by remember { mutableStateOf(!prefs.getBoolean("tutorial", false)) }
    var shots by remember { mutableIntStateOf(prefs.getInt("shots", 0)) }
    var timer by remember { mutableIntStateOf(prefs.getInt("timer", 0)) }
    var countdown by remember { mutableIntStateOf(0) }
    var countJob by remember { mutableStateOf<Job?>(null) }
    var grid by remember { mutableIntStateOf(prefs.getInt("grid", 0)) }
    var stamp by remember { mutableStateOf(prefs.getBoolean("stamp", false)) }
    var strength by remember { mutableFloatStateOf(prefs.getFloat("strength", 1f)) }
    var preview by remember { mutableStateOf<PreviewView?>(null) }
    val frames = remember { intArrayOf(0) }
    var report by remember { mutableStateOf<String?>(null) }
    var onWide by remember { mutableStateOf(false) }
    var zoomJob by remember { mutableStateOf<Job?>(null) }
    var busy by remember { mutableStateOf(false) }
    var lastPhoto by remember { mutableStateOf<Uri?>(null) }
    val shutterFlash = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val shutterScale by animateFloatAsState(if (busy) 0.82f else 1f, label = "shutter")
    val view = LocalView.current
    DisposableEffect(camera) {
        val current = camera
        val observer = Observer<ZoomState> { ratio = it.zoomRatio }
        runCatching { current.bindToLifecycle(activity) }
        current.zoomState.observe(activity, observer)
        onDispose {
            current.zoomState.removeObserver(observer)
            current.unbind()
        }
    }
    LaunchedEffect(flash, camera) { camera.imageCaptureFlashMode = flash }

    LaunchedEffect(look, frame, strength, timer, grid, stamp) {
        prefs.edit().putInt("look", look.ordinal).putInt("frame", frame.ordinal).putFloat("strength", strength)
            .putInt("timer", timer).putInt("grid", grid).putBoolean("stamp", stamp).apply()
    }

    var gallery by remember { mutableStateOf(false) }
    var tuning by remember { mutableStateOf(false) }
    var tune by remember {
        fun f(key: String) = prefs.getFloat(key, 0f)
        mutableStateOf(Tune(prefs.getString("name", null) ?: "My look", f("warmth"), f("contrast"), f("grain"),
            f("vignette"), f("leaks"), prefs.getString("caption", null) ?: ""))
    }
    // the next shot's film: the viewfinder shows the same leaks that the photo will get
    var seed by remember { mutableIntStateOf(kotlin.random.Random.nextInt()) }
    val film = remember(look, strength, tune, seed) { Film(look, strength, tune, seed) }
    LaunchedEffect(tune) {
        prefs.edit().putString("name", tune.name).putFloat("warmth", tune.warmth).putFloat("contrast", tune.contrast)
            .putFloat("grain", tune.grain).putFloat("vignette", tune.vignette).putFloat("leaks", tune.leaks)
            .putString("caption", tune.caption).apply()
    }
    fun develop(source: Uri, second: Uri?) {
        busy = true
        val used = look
        val amount = strength
        val dated = stamp || bodyFor(used) != null
        val framed = frame
        val roll = seed
        seed = kotlin.random.Random.nextInt()
        scope.launch {
            val copy = withContext(Dispatchers.Default) {
                runCatching { saveStyled(activity.applicationContext, source, used, amount, dated, framed, second, tune, roll) }.getOrNull()
            }
            lastPhoto = copy ?: source
            busy = false
            if (copy == null) Toast.makeText(activity, "Nie udało się nałożyć efektów", Toast.LENGTH_LONG).show()
        }
    }

    var menu by remember { mutableStateOf(false) }
    var backOf by remember { mutableStateOf<Uri?>(null) }
    // a single-use camera shoots with flash; the earlier setting comes back with another look
    DisposableEffect(look == Look.DISPOSABLE) {
        val before = flash
        val single = look == Look.DISPOSABLE
        if (single) flash = ImageCapture.FLASH_MODE_ON
        onDispose { if (single) flash = before }
    }
    var pins by remember { mutableIntStateOf(0) }
    var print by remember { mutableStateOf(false) }
    val click = remember { android.media.MediaActionSound() }
    DisposableEffect(Unit) { onDispose { click.release() } }
    var showLooks by remember { mutableStateOf(false) }
    var booth by remember { mutableStateOf(false) }
    val beeper = remember { runCatching { android.media.ToneGenerator(android.media.AudioManager.STREAM_MUSIC, 70) }.getOrNull() }
    DisposableEffect(Unit) { onDispose { beeper?.release(); ShutterKey.press = null } }

    suspend fun shoot(): Uri? = suspendCancellableCoroutine { waiting ->
        camera.savePhoto(activity,
            done = { prefs.edit().putInt("shots", ++shots).apply(); waiting.resume(it) },
            failed = {
                Toast.makeText(activity, "Nie zapisało się: $it", Toast.LENGTH_LONG).show()
                waiting.resume(null)
            })
    }

    fun press() {
        if (countdown > 0) {
            countJob?.cancel()
            countdown = 0
            busy = false
            return
        }
        if (busy || gallery || tuning || backOf != null) return
        val total = if (booth) 4 else 1
        countJob = scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
            val shots = mutableListOf<Uri>()
            while (shots.size < total) {
                countdown = if (total > 1) maxOf(timer, 3) else timer
                busy = countdown == 0
                while (countdown > 0) {
                    beeper?.startTone(android.media.ToneGenerator.TONE_PROP_BEEP, 100)
                    delay(1000)
                    countdown--
                }
                busy = true
                scope.launch {
                    shutterFlash.snapTo(0.8f)
                    shutterFlash.animateTo(0f, tween(250))
                }
                if (soundsOn && bodyFor(look) != null) click.play(android.media.MediaActionSound.SHUTTER_CLICK)
                shots += shoot() ?: break
                if (bodyFor(look) != null) playWind()
            }
            val shot = shots.lastOrNull()
            val earlier = first
            if (shot == null || shots.size < total) {
                busy = false
            } else if (total > 1) {
                val used = look
                val amount = strength
                val roll = seed
                seed = kotlin.random.Random.nextInt()
                val strip = withContext(Dispatchers.Default) {
                    runCatching { saveStrip(activity.applicationContext, shots, used, amount, tune, roll) }.getOrNull()
                }
                lastPhoto = strip ?: shot
                busy = false
                if (strip == null) Toast.makeText(activity, "Pasek z fotobudki się nie udał", Toast.LENGTH_LONG).show()
            } else if (twice && earlier == null) {
                first = shot
                lastPhoto = shot
                busy = false
                Toast.makeText(activity, "Teraz drugie ujęcie na tę samą klatkę", Toast.LENGTH_SHORT).show()
            } else {
                first = null
                print = polaroid && bodyFor(look) != null
                develop(shot, earlier)
            }
        }
    }
    SideEffect { ShutterKey.press = ::press }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { picked ->
        if (picked != null) develop(picked, null)
    }

    fun setExposure(ev: Float) {
        val state = camera.cameraInfo?.exposureState ?: return
        val step = state.exposureCompensationStep.toFloat()
        if (!state.isExposureCompensationSupported || step <= 0f) return
        val index = Math.round(ev / step).coerceIn(state.exposureCompensationRange.lower, state.exposureCompensationRange.upper)
        if (index != state.exposureCompensationIndex) runCatching { camera.cameraControl?.setExposureCompensationIndex(index) }
    }

    // Zoom is relative to the main camera, even when another lens is active.
    fun base() = if (onWide) wides.firstOrNull()?.base ?: 1f else 1f
    fun zoomNow() = (camera.zoomState.value?.zoomRatio ?: 1f) * base()
    fun mainZoomsOut() = !onWide && (camera.zoomState.value?.minZoomRatio ?: 1f) < 0.95f

    /** Widest available zoom below 1x, or null when the phone does not offer it. */
    fun widest(): Float? = when {
        front -> null
        mainZoomsOut() -> maxOf(camera.zoomState.value?.minZoomRatio ?: 1f, 0.5f)
        else -> wides.firstOrNull()?.widest
    }

    fun needsWide(goal: Float) = !front && goal < 0.99f && !mainZoomsOut() && wides.isNotEmpty()

    /** Changing lens always creates a new controller: CameraX cannot drop an internal lens once selected. */
    fun open(selector: CameraSelector, wide: Boolean) {
        ratio = 1f
        onWide = wide
        camera = newCamera(selector)
    }

    fun setZoom(goal: Float) {
        zoomJob?.cancel()
        val useWide = needsWide(goal)
        if (useWide == onWide) {
            camera.setZoomRatio(goal / base())
            return
        }
        open(if (useWide) wides.first().selector() else CameraSelector.DEFAULT_BACK_CAMERA, useWide)
        zoomJob = scope.launch {
            var wanted = goal
            while (true) {
                // The camera takes a moment to start, so retry setting the zoom.
                repeat(8) {
                    delay(150)
                    val state = camera.zoomState.value
                    if (state != null) camera.setZoomRatio((wanted / base()).coerceIn(state.minZoomRatio, state.maxZoomRatio))
                }
                if (!onWide) return@launch
                val before = frames[0]
                delay(3500)
                if (frames[0] != before || !activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return@launch
                // No image from this lens: try the next route, and when none are left go back to 1x.
                wides = wides.drop(1)
                val next = wides.firstOrNull()
                if (next == null) {
                    wanted = 1f
                    open(CameraSelector.DEFAULT_BACK_CAMERA, false)
                    report = cameraReport(activity)
                } else {
                    wanted = next.widest
                    open(next.selector(), true)
                }
            }
        }
    }

    fun switchSide() {
        zoomJob?.cancel()
        front = !front
        open(if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA, false)
    }

    // Frames are only counted, to notice a lens that gives no image.
    val executor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) { onDispose { executor.shutdown() } }
    DisposableEffect(camera) {
        val current = camera
        current.setImageAnalysisAnalyzer(executor) { frames[0]++; it.close() }
        onDispose { current.clearImageAnalysisAnalyzer() }
    }
    // Auto leaves exposure to the phone; manual keeps the chosen value, also after changing the lens.
    LaunchedEffect(smart, camera) {
        delay(600)
        setExposure(if (smart) 0f else manualEv)
    }

    val thumbnail by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, lastPhoto) {
        value = lastPhoto?.let { uri ->
            withContext(Dispatchers.IO) {
                runCatching { activity.contentResolver.loadThumbnail(uri, Size(800, 800), null).asImageBitmap() }.getOrNull()
            }
        }
    }

    report?.let { text ->
        AlertDialog(
            onDismissRequest = { report = null },
            title = { Text("Szeroki kąt nie chce się włączyć") },
            text = { Text("Aplikacja widzi te aparaty:\n\n$text", fontSize = 13.sp) },
            confirmButton = {
                TextButton(onClick = {
                    (activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                        .setPrimaryClip(ClipData.newPlainText("RetroShot", text))
                    report = null
                }) { Text("Kopiuj") }
            },
            dismissButton = { TextButton(onClick = { report = null }) { Text("Zamknij") } }
        )
    }

    // section 0 is everything, for the simple screen without a camera body
    val keys: @Composable (Int) -> Unit = { section ->
        val key: @Composable (String, Boolean, Boolean, () -> Unit) -> Unit = { label, on, enabled, action ->
            if (retro) RetroKey(label, on, enabled, action) else Chip(label, on, enabled, action)
        }
        if (section == 0 || section == 1) {
        key("＋ Importuj", false, !busy) {
            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        key("Udostępnij", false, lastPhoto != null) {
            val send = Intent(Intent.ACTION_SEND).setType("image/jpeg").putExtra(Intent.EXTRA_STREAM, lastPhoto)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            send.clipData = android.content.ClipData.newRawUri("", lastPhoto)
            activity.startActivity(Intent.createChooser(send, "Udostępnij zdjęcie"))
        }
        key(if (!twice) "Podwójna" else if (first == null) "Podwójna 1/2" else "Podwójna 2/2", twice, true) {
            twice = !twice
            first = null
        }
        key("Fotobudka", booth, true) {
            booth = !booth
            twice = false
            first = null
        }
        }
        if (section == 0 || section == 2) {
        key("Dostrój", tune.leaks > 0f || tune.caption.isNotBlank(), true) { tuning = true }
        key("Ramka: ${listOf("zaokrąglona", "polaroid", "brak")[frame.ordinal]}", frame != Frame.NONE, true) { frame = Frame.entries[(frame.ordinal + 1) % Frame.entries.size] }
        if (retro) {
            key(if (polaroid) "Wywoływanie: tak" else "Wywoływanie: nie", polaroid, true) {
                polaroid = !polaroid
                prefs.edit().putBoolean("polaroid", polaroid).apply()
            }
        }
        key("Pismo: ${HANDS[hand].first}", false, true) {
            hand = (hand + 1) % HANDS.size
            prefs.edit().putInt("hand", hand).apply()
        }
        key(if (worn) "Zniszczone: tak" else "Zniszczone: nie", worn, true) {
            worn = !worn
            prefs.edit().putBoolean("worn", worn).apply()
        }
        }
        if (section == 0 || section == 3) {
        if (retro) {
            key(if (soundsOn) "Dźwięki: tak" else "Dźwięki: nie", soundsOn, true) {
                soundsOn = !soundsOn
                prefs.edit().putBoolean("sounds", soundsOn).apply()
            }
        }
        key(if (saving) "Oszczędzanie: tak" else "Oszczędzanie: nie", saving, true) {
            saving = !saving
            prefs.edit().putBoolean("saving", saving).apply()
        }
        key("Samouczek", false, true) { tutorial = true; menu = false }
        }
    }
    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().then(if (retro) Modifier.leather() else Modifier.background(Color.Black)).safeDrawingPadding(),
        verticalArrangement = if (retro) Arrangement.SpaceBetween else Arrangement.Top) {
        val toggleExposure: () -> Unit = {
            smart = !smart
            if (!smart) {
                val state = camera.cameraInfo?.exposureState
                manualEv = if (state == null) 0f
                    else state.exposureCompensationIndex * state.exposureCompensationStep.toFloat()
            }
        }
        if (retro) RetroTop(shots, menu) { menu = !menu }
        else Row(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Chip(if (smart) "☀ Auto" else "☀ Manual", !smart) { toggleExposure() }
            Chip(when (flash) {
                ImageCapture.FLASH_MODE_ON -> "⚡ On"
                ImageCapture.FLASH_MODE_AUTO -> "⚡ Auto"
                else -> "⚡ Off"
            }, flash != ImageCapture.FLASH_MODE_OFF, !front) { flash = (flash + 1) % 3 }
            Chip(if (timer == 0) "⏱ Wył." else "⏱ ${timer}s", timer != 0) { timer = when (timer) { 0 -> 3; 3 -> 10; else -> 0 } }
            Chip(listOf("Siatka", "Trójpodział", "Golden")[grid], grid != 0) { grid = (grid + 1) % 3 }
            Chip("Data", stamp || retro, !retro) { stamp = !stamp }
        }
        Box((if (retro) Modifier.weight(1f, fill = false).align(Alignment.CenterHorizontally)
            .padding(horizontal = 12.dp, vertical = 8.dp).viewfinder() else Modifier.fillMaxWidth()).aspectRatio(3f / 4f)) {
            AndroidView(
                factory = { context ->
                    PreviewView(context).also {
                        // TextureView, so the retro color filter can be applied to the preview.
                        it.implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        preview = it
                    }
                },
                update = {
                    if (it.controller !== camera) it.controller = camera
                    applyPreview(it, film)
                },
                modifier = Modifier.fillMaxSize()
            )
            Canvas(Modifier.fillMaxSize()) {
                for (leak in film.leaks) {
                    val tint = Color(0xFF000000 or leak.color.toLong())
                    val spot = Offset(leak.x * size.width, leak.y * size.height)
                    drawCircle(Brush.radialGradient(listOf(tint.copy(alpha = leak.alpha), Color.Transparent), spot, leak.radius * size.minDimension),
                        leak.radius * size.minDimension, spot, blendMode = androidx.compose.ui.graphics.BlendMode.Screen)
                }
                val dark = (film.vignette * .55f + film.flash * .25f).coerceIn(0f, .75f)
                if (dark > 0f) drawRect(Brush.radialGradient(0f to Color.Transparent, .6f to Color.Black.copy(alpha = dark * .25f),
                    1f to Color.Black.copy(alpha = dark), center = center, radius = size.maxDimension * .62f))
            }
            if (frame != Frame.NONE) Canvas(Modifier.fillMaxSize()) {
                val side = size.minDimension * frame.side
                val path = Path().apply {
                    fillType = PathFillType.EvenOdd
                    addRect(Rect(Offset.Zero, size))
                    addRoundRect(RoundRect(Rect(side, side, size.width - side, size.height - size.minDimension * frame.bottom),
                        CornerRadius(size.minDimension * frame.radius)))
                }
                drawPath(path, Color(frame.color))
            }
            if (grid != 0) GridOverlay(grid, Modifier.fillMaxSize())
            if (countdown > 0) Text("$countdown", color = Color.White, fontSize = 120.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.Center))
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = shutterFlash.value)))
            if (retro) RetroIris(busy, Modifier.fillMaxSize())
            val exposure = camera.cameraInfo?.exposureState?.takeIf { !smart && it.isExposureCompensationSupported }
            if (!retro && (exposure != null || look != Look.NONE)) Column(
                Modifier.align(Alignment.BottomCenter).padding(start = 20.dp, end = 20.dp, bottom = 62.dp)
                    .clip(RoundedCornerShape(18.dp)).background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 14.dp)
            ) {
                if (exposure != null) {
                    val step = exposure.exposureCompensationStep.toFloat()
                    val low = maxOf(exposure.exposureCompensationRange.lower * step, -3f)
                    val high = minOf(exposure.exposureCompensationRange.upper * step, 3f)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(String.format(Locale.US, "%+.1f EV", manualEv), color = Accent, fontSize = 12.sp, modifier = Modifier.width(62.dp))
                        Slider(value = manualEv.coerceIn(low, high), valueRange = low..high,
                            onValueChange = { manualEv = it; setExposure(it) }, modifier = Modifier.weight(1f).height(36.dp))
                    }
                }
                if (look != Look.NONE) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${Math.round(strength * 100)}%", color = Accent, fontSize = 12.sp, modifier = Modifier.width(62.dp))
                    Slider(value = strength, onValueChange = { strength = it }, modifier = Modifier.weight(1f).height(36.dp))
                }
            }
            if (!retro) Row(
                Modifier.align(Alignment.BottomCenter).padding(12.dp)
                    .clip(CircleShape).background(Color.Black.copy(alpha = 0.55f))
            ) {
                val zoom = ratio * base()
                val presets = if (front) listOf(1f, 2f) else listOf(widest() ?: 0.5f, 1f, 2f)
                val active = presets.lastOrNull { zoom >= it - 0.05f } ?: presets.first()
                for (preset in presets) {
                    val selected = preset == active
                    Text(
                        zoomLabel(if (selected) zoom else preset),
                        color = if (selected) Accent else Color.White, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable(enabled = true) {
                            if (preset < 1f && widest() == null) {
                                report = cameraReport(activity)
                            } else {
                                setZoom(preset)
                            }
                        }.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }
            }
        }
        fun zoomTo(preset: Float) {
            if (preset < 1f && widest() == null) report = cameraReport(activity) else { setZoom(preset) }
        }
        if (!retro) Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) { keys(0) }
        if (showLooks) LookStrip(look, tune) {
            look = it
            showLooks = false
        } else if (retro) {
            val presets = if (front) listOf(1f, 2f) else listOf(widest() ?: 0.5f, 1f, 2f)
            val zoom = ratio * base()
            val active = presets.lastOrNull { zoom >= it - 0.05f } ?: presets.first()
            RetroLensRow(presets.map { zoomLabel(if (it == active) zoom else it).removeSuffix("×") to (it == active) },
                { zoomTo(presets[it]) }, look.label, body?.accent ?: Color(0xFFE0A526)) { showLooks = true }
        } else Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.Center) {
            Chip("Film: ${if (look == Look.CUSTOM) tune.name else look.label}  ▾", false) { showLooks = true }
        }
        if (retro) RetroTransport(shots, busy)
        if (retro) RetroShutterRow(thumbnail, busy, onGallery = { gallery = true }, onShoot = ::press,
            onSwitch = ::switchSide, modifier = Modifier.height(116.dp))
        else Row(
            Modifier.fillMaxWidth().weight(1f),
            horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(56.dp).clip(CircleShape).border(1.dp, Color.DarkGray, CircleShape)
                    .clickable(onClickLabel = "Galeria") { gallery = true }
            ) {
                thumbnail?.let { Image(it, "Ostatnia odbitka", Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            }
            Box(
                Modifier.size(78.dp).scale(shutterScale).border(3.dp, Accent, CircleShape).padding(8.dp)
                    .clip(CircleShape).background(Color.White)
                    .clickable(enabled = !busy, onClickLabel = "Zrób zdjęcie") {
                        press()
                    }
            )
            Box(
                Modifier.size(56.dp).clip(CircleShape).border(1.dp, Color.DarkGray, CircleShape)
                    .clickable(onClickLabel = "Obróć aparat") { switchSide() },
                contentAlignment = Alignment.Center
            ) { Text("⟲", color = Color.White, fontSize = 26.sp) }
        }
    }
    if (retro && menu) RetroDrawer(flash, !front, timer, grid, smart,
        onFlash = { flash = (flash + 1) % 3 },
        onTimer = { timer = when (timer) { 0 -> 3; 3 -> 10; else -> 0 } },
        onGrid = { grid = (grid + 1) % 3 },
        onAuto = {
            smart = !smart
            if (!smart) camera.cameraInfo?.exposureState?.let {
                manualEv = it.exposureCompensationIndex * it.exposureCompensationStep.toFloat()
            }
        },
        onClose = { menu = false }, modifier = Modifier.align(Alignment.BottomCenter),
        scales = {
            RetroScale("MOC FILMU ${Math.round(strength * 100)}%", strength, 0f..1f) { strength = it }
            if (!smart) RetroScale(String.format(Locale.US, "NAŚWIETLENIE %+.1f", manualEv), manualEv, -2f..2f) {
                manualEv = it; setExposure(it)
            }
        }) { keys(it) }
    val fresh = thumbnail
    if (retro && print && !busy && fresh != null) DevelopingPrint(fresh, Modifier.align(Alignment.Center),
        pinned = pins >= 0 && lastPhoto?.let { isPinned(activity, it) } == true,
        onPin = { lastPhoto?.let { togglePin(activity, it); pins++ } },
        onBack = { lastPhoto?.let { backOf = it; print = false } }) { print = false }
    if (gallery) Gallery(onDeleted = { if (it == lastPhoto) lastPhoto = null }, onClose = { gallery = false })
    backOf?.let { PrintBack(it) { backOf = null } }
    if (tutorial) Tutorial { tutorial = false; prefs.edit().putBoolean("tutorial", true).apply() }
    if (tuning) TunePanel(tune,
        onLook = { tune = it; look = Look.CUSTOM },
        onChange = { tune = it },
        onClose = { tuning = false },
        modifier = Modifier.align(Alignment.BottomCenter))
    }
}

private fun zoomLabel(zoom: Float): String {
    val text = String.format(Locale.US, "%.1f", zoom)
    return text.removeSuffix(".0") + "×"
}
