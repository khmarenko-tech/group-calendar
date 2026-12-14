package ru.sostav

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import ru.sostav.ui.NewYearDecor
import ru.sostav.ui.Root
import ru.sostav.ui.theme.SostavTheme
import ru.sostav.widget.WidgetLink

class MainActivity : ComponentActivity() {
    private var link by mutableStateOf<WidgetLink?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        link = WidgetLink.from(intent)
        enableEdgeToEdge()
        setContent {
            SostavTheme {
                Box(Modifier.fillMaxSize()) {
                    Surface(modifier = Modifier.fillMaxSize()) {
                        Root(link = link, onLinkHandled = { link = null })
                    }
                    NewYearDecor()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        link = WidgetLink.from(intent)
    }
}
