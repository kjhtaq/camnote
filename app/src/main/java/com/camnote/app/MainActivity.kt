package com.camnote.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        NoteStore.init(applicationContext)
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Color(0xFF1E6FD9))) {
                // "camera" | "gallery" | "detail:<id>"
                var screen by rememberSaveable { mutableStateOf("camera") }
                when {
                    screen == "camera" -> CaptureScreen(onOpenGallery = { screen = "gallery" })
                    screen == "gallery" -> {
                        BackHandler { screen = "camera" }
                        GalleryScreen(
                            onBack = { screen = "camera" },
                            onOpen = { screen = "detail:${it.id}" },
                        )
                    }
                    screen.startsWith("detail:") -> {
                        BackHandler { screen = "gallery" }
                        DetailScreen(
                            noteId = screen.removePrefix("detail:"),
                            onBack = { screen = "gallery" },
                        )
                    }
                }
            }
        }
    }
}
