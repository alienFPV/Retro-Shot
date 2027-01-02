package pl.retroshot.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val PAGES = listOf(
    "Załaduj film" to "Stuknij w kasetę obok zoomu. Każdy film ma swój aparat i swój charakter.",
    "Zrób zdjęcie" to "Czerwony spust albo przyciski głośności. Odbitka wysunie się sama, potrząśnij, żeby szybciej się wywołała.",
    "Tył zdjęcia" to "Stuknij w zdjęcie w galerii. Z tyłu możesz pisać i rysować, a po „Gotowe” zostaje to na zawsze."
)

@Composable
fun Tutorial(onDone: () -> Unit) {
    var page by remember { mutableIntStateOf(0) }
    BackHandler { onDone() }
    Column(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.92f)).pointerInput(Unit) { detectTapGestures { } }.padding(36.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(PAGES[page].first, color = Color(0xFFE0A526), fontSize = 28.sp, textAlign = TextAlign.Center)
        Text(PAGES[page].second, color = Color(0xFFF4EFE4), fontSize = 17.sp, textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = 24.dp))
        RetroKey(if (page < PAGES.lastIndex) "Dalej" else "Zaczynamy", false, true) {
            if (page < PAGES.lastIndex) page++ else onDone()
        }
    }
}
