package com.travja.tactus

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import com.travja.tactus.library.ImportException
import com.travja.tactus.library.LibraryTransfer
import com.travja.tactus.ui.MetronomeScreen
import com.travja.tactus.ui.theme.TactusTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
        if (savedInstanceState == null) receive(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        receive(intent)
    }

    /** A library file opened from Files or shared from another app. */
    private fun receive(intent: Intent?) {
        val uri = LibraryTransfer.uriFrom(intent) ?: return
        val controller = (application as TactusApp).controller
        lifecycleScope.launch {
            runCatching { withContext(Dispatchers.IO) { LibraryTransfer.read(this@MainActivity, uri) } }
                .onSuccess(controller::receiveImport)
                .onFailure { controller.showMessage((it as? ImportException)?.message ?: "Couldn't read that file.") }
        }
    }
}
