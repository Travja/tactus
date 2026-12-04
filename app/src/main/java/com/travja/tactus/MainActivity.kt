package com.travja.tactus

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.travja.tactus.ui.MetronomeScreen
import com.travja.tactus.ui.theme.TactusTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TactusTheme {
                // Edge to edge so the screen flash covers the whole display; content pads itself.
                Surface(Modifier.fillMaxSize()) {
                    MetronomeScreen()
                }
            }
        }
    }
}
