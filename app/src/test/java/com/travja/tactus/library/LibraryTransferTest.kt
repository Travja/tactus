package com.travja.tactus.library

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.travja.tactus.practice.PracticeSettings
import com.travja.tactus.rhythm.Rhythm
import com.travja.tactus.sound.SoundSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LibraryTransferTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val file = LibraryFile.of(
        Library(listOf(Preset("a", "Jig", 112, Rhythm.of(6, 8), SoundSettings(), PracticeSettings())), listOf(Setlist("s", "Gig", listOf("a")))),
        "Gig",
    )

    @Test fun `share attaches a readable file through the file provider`() {
        LibraryTransfer.share(app, file)
        val chooser = shadowOf(app).nextStartedActivity
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        @Suppress("DEPRECATION")
        val send = chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
        assertEquals(Intent.ACTION_SEND, send.action)
        assertEquals("application/json", send.type)
        val uri = LibraryTransfer.uriFrom(send)!!
        assertEquals("content", uri.scheme)
        assertTrue(uri.toString().endsWith("Gig.tactus.json"))
        val written = File(app.cacheDir, "shared/Gig.tactus.json").readText()
        assertEquals(file, LibraryFile.decode(written).getOrThrow())
    }

    @Test fun `reads a file that was opened from elsewhere`() {
        val f = File(app.filesDir, "in.tactus.json").apply { writeText(LibraryFile.encode(file)) }
        val text = LibraryTransfer.read(app, Uri.fromFile(f))
        assertEquals(file, LibraryFile.decode(text).getOrThrow())
        val view = Intent(Intent.ACTION_VIEW, Uri.fromFile(f))
        assertEquals(Uri.fromFile(f), LibraryTransfer.uriFrom(view))
    }
}
