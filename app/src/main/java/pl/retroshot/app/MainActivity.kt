package pl.retroshot.app

import android.os.Bundle
import android.view.KeyEvent
import pl.retroshot.app.ui.ShutterKey
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import pl.retroshot.app.ui.CameraApp
import pl.retroshot.app.ui.RetroShotTheme

class MainActivity : ComponentActivity() {
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val press = ShutterKey.press
        if (press != null && (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)) {
            if (event.repeatCount == 0) press()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { RetroShotTheme { CameraApp(this) } }
    }
}
