package com.travja.tactus.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedIconToggleButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.core.content.ContextCompat
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import com.travja.tactus.TactusApp
import com.travja.tactus.playback.MetronomeController
import com.travja.tactus.playback.MetronomeState
import com.travja.tactus.audio.Accent
import com.travja.tactus.flash.FlashMode
import com.travja.tactus.flash.FlashSettings
import com.travja.tactus.flash.TorchSettings
import androidx.compose.material3.AlertDialog
import com.travja.tactus.rhythm.Notation
import com.travja.tactus.rhythm.Rhythm
import com.travja.tactus.rhythm.Subdivision
import com.travja.tactus.sound.LayerSound
import com.travja.tactus.sound.SoundLayer
import com.travja.tactus.audio.PracticePosition
import com.travja.tactus.practice.PracticeSettings
import androidx.compose.material3.Card
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.graphics.vector.ImageVector
import kotlin.math.roundToInt

@Composable
fun MetronomeScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val vm = remember { (context.applicationContext as TactusApp).controller }
    val state by vm.state.collectAsStateWithLifecycle()

    // Keep the screen awake while playing.
    val view = LocalView.current
    DisposableEffect(state.playing) {
        view.keepScreenOn = state.playing
        onDispose { view.keepScreenOn = false }
    }

    // Android 13+: ask once per launch to show the playback notification (with its Stop
    // button). Playback works either way.
    var askedNotifications by rememberSaveable { mutableStateOf(false) }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val togglePlaying = {
        if (!state.playing && !askedNotifications && Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            askedNotifications = true
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        vm.togglePlaying()
    }

    // Read the audio clock once per display frame. The active pulse changes a few times a
    // second (recomposes the grid); flash strength changes every frame (redraws only).
    var activePulse by remember { mutableIntStateOf(-1) }
    val flashStrength = remember { mutableFloatStateOf(0f) }
    val flashAccent = remember { mutableStateOf<Accent?>(null) }
    var practicePosition by remember { mutableStateOf<PracticePosition?>(null) }
    var celebrate by remember { mutableStateOf(false) }
    LaunchedEffect(state.playing) {
        if (!state.playing) {
            activePulse = -1
            flashStrength.floatValue = 0f
            practicePosition = null
            return@LaunchedEffect
        }
        var celebrated = false
        while (true) {
            withFrameNanos { t ->
                val v = vm.visualFrame(t)
                activePulse = v.activePulse
                flashStrength.floatValue = v.flashStrength
                flashAccent.value = v.flashAccent
                if (v.practice != practicePosition) practicePosition = v.practice
                if (v.practice?.goalReached == true && !celebrated) {
                    celebrated = true
                    celebrate = true
                }
            }
        }
    }

    MetronomeContent(
        state = state,
        activePulse = activePulse,
        practicePosition = practicePosition,
        celebrate = celebrate,
        onCelebrationDone = { celebrate = false },
        flashStrength = { flashStrength.floatValue },
        flashAccent = { flashAccent.value },
        actions = MetronomeActions(
            setBpm = vm::setBpm,
            setTimeSignature = vm::setTimeSignature,
            setGrouping = vm::setGrouping,
            setSubdivision = vm::setSubdivision,
            setTempoPerUnit = vm::setTempoPerUnit,
            cycleAccent = vm::cycleAccent,
            resetAccents = vm::resetAccents,
            togglePlaying = togglePlaying,
            tap = vm::tap,
            setLayerSound = vm::setLayerSound,
            previewSound = vm::previewSound,
            setFlash = vm::setFlash,
            acceptFlashWarning = vm::acceptFlashWarning,
            declineFlashWarning = vm::declineFlashWarning,
            setTorch = vm::setTorch,
            clearMessage = vm::clearMessage,
            setPractice = vm::setPractice,
            startPractice = vm::startPractice,
            endPractice = { celebrate = false; vm.endPractice() },
        ),
        modifier = modifier,
        torchAvailable = vm.torchAvailable,
        torchCanDim = vm.torchCanDim,
    )
}

/** Everything the screen can ask the metronome to do. */
data class MetronomeActions(
    val setBpm: (Int) -> Unit = {},
    val setTimeSignature: (Int, Int) -> Unit = { _, _ -> },
    val setGrouping: (List<Int>) -> Unit = {},
    val setSubdivision: (Subdivision) -> Unit = {},
    val setTempoPerUnit: (Boolean) -> Unit = {},
    val cycleAccent: (Int) -> Unit = {},
    val resetAccents: () -> Unit = {},
    val togglePlaying: () -> Unit = {},
    val tap: () -> Unit = {},
    val setLayerSound: (SoundLayer, LayerSound) -> Unit = { _, _ -> },
    val previewSound: (SoundLayer) -> Unit = {},
    val setFlash: (FlashSettings) -> Unit = {},
    val acceptFlashWarning: () -> Unit = {},
    val declineFlashWarning: () -> Unit = {},
    val setTorch: (TorchSettings) -> Unit = {},
    val clearMessage: () -> Unit = {},
    val setPractice: (PracticeSettings) -> Unit = {},
    val startPractice: () -> Unit = {},
    val endPractice: () -> Unit = {},
)

private sealed interface Sheet {
    data object TimeSignature : Sheet
    data class Sounds(val focus: SoundLayer?) : Sheet
    data object Flash : Sheet
    data object Practice : Sheet
}

/** The metronome screen without a ViewModel, so it can be previewed and screenshot-tested. */
@Composable
fun MetronomeContent(
    state: MetronomeState,
    activePulse: Int,
    actions: MetronomeActions,
    modifier: Modifier = Modifier,
    flashStrength: () -> Float = { 0f },
    flashAccent: () -> Accent? = { null },
    practicePosition: PracticePosition? = null,
    celebrate: Boolean = false,
    onCelebrationDone: () -> Unit = {},
    torchAvailable: Boolean = false,
    torchCanDim: Boolean = false,
) {
    val rhythm = state.rhythm
    var sheet by remember { mutableStateOf<Sheet?>(null) }

    Box(modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceEvenly,
        ) {
            TopBar(
                rhythm = rhythm,
                flashOn = state.anyFlashOn,
                practiceOn = state.practiceActive,
                onTimeSignature = { sheet = Sheet.TimeSignature },
                onPractice = { sheet = Sheet.Practice },
                onFlash = { sheet = Sheet.Flash },
                onSounds = { sheet = Sheet.Sounds(null) },
            )

            PulseGrid(
                rhythm = rhythm,
                activePulse = activePulse,
                onTapPulse = actions.cycleAccent,
                onLongPressPulse = { i ->
                    val accent = rhythm.effectiveAccents()[i]
                    sheet = Sheet.Sounds(SoundLayer.of(accent))
                },
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                SubdivisionChips(rhythm, Modifier.weight(1f), actions.setSubdivision)
                if (rhythm.accents != null) {
                    TextButton(onClick = actions.resetAccents) {
                        Icon(TactusIcons.Reset, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(" Reset")
                    }
                }
            }

            val shownBpm = if (state.practiceActive) {
                practicePosition?.bpm?.roundToInt() ?: state.practice.startBpm
            } else state.bpm
            TempoDisplay(shownBpm, rhythm, actions.setTempoPerUnit, allowToggle = !state.practiceActive)

            if (state.practiceActive) {
                PracticeCard(
                    settings = state.practice,
                    position = practicePosition,
                    playing = state.playing,
                    onEdit = { sheet = Sheet.Practice },
                    onEnd = actions.endPractice,
                )
            } else Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StepButton("−5") { actions.setBpm(state.bpm - 5) }
                    StepButton("−1") { actions.setBpm(state.bpm - 1) }
                    TapButton(actions.tap)
                    StepButton("+1") { actions.setBpm(state.bpm + 1) }
                    StepButton("+5") { actions.setBpm(state.bpm + 5) }
                }
                Slider(
                    value = state.bpm.toFloat(),
                    onValueChange = { actions.setBpm(it.roundToInt()) },
                    valueRange = MetronomeController.MIN_BPM.toFloat()..MetronomeController.MAX_BPM.toFloat(),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
            }

            FilledIconButton(onClick = actions.togglePlaying, modifier = Modifier.size(88.dp)) {
                Icon(
                    if (state.playing) TactusIcons.Stop else TactusIcons.Play,
                    contentDescription = if (state.playing) "Stop" else "Play",
                    modifier = Modifier.size(48.dp),
                )
            }
        }

        // Drawn over everything, edge to edge.
        FlashOverlay(
            style = state.flash.style,
            brightness = state.flash.brightness,
            strength = flashStrength,
            accent = flashAccent,
        )

        if (celebrate) {
            Celebration(
                goalBpm = state.practice.goalBpm,
                onKeepGoing = onCelebrationDone,
                onEnd = actions.endPractice,
            )
        }
    }

    when (val s = sheet) {
        Sheet.TimeSignature -> TimeSignatureSheet(
            rhythm = rhythm,
            onTimeSignature = actions.setTimeSignature,
            onGrouping = actions.setGrouping,
            onDismiss = { sheet = null },
        )
        is Sheet.Sounds -> SoundSheet(
            settings = state.sounds,
            onChange = actions.setLayerSound,
            onPreview = actions.previewSound,
            onDismiss = { sheet = null },
            focus = s.focus,
        )
        Sheet.Flash -> FlashSheet(
            settings = state.flash,
            onChange = actions.setFlash,
            torch = state.torch,
            torchAvailable = torchAvailable,
            torchCanDim = torchCanDim,
            onTorchChange = actions.setTorch,
            onDismiss = { sheet = null },
        )
        Sheet.Practice -> PracticeSheet(
            settings = state.practice,
            rhythm = rhythm,
            active = state.practiceActive,
            onChange = actions.setPractice,
            onStart = {
                sheet = null
                actions.startPractice()
            },
            onDismiss = { sheet = null },
        )
        null -> {}
    }

    if (state.warningPending) {
        FlashWarningDialog(onAccept = actions.acceptFlashWarning, onDecline = actions.declineFlashWarning)
    }

    state.message?.let { msg ->
        AlertDialog(
            onDismissRequest = actions.clearMessage,
            text = { Text(msg) },
            confirmButton = { TextButton(onClick = actions.clearMessage) { Text("OK") } },
        )
    }
}

@Composable
private fun TopBar(
    rhythm: Rhythm,
    flashOn: Boolean,
    practiceOn: Boolean,
    onTimeSignature: () -> Unit,
    onPractice: () -> Unit,
    onFlash: () -> Unit,
    onSounds: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedButton(onClick = onTimeSignature) {
            Text(rhythm.timeSignatureLabel, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            if (!rhythm.groups.all { it == 1 }) {
                Text("  ${rhythm.groupingLabel}", style = MaterialTheme.typography.bodyLarge)
            }
        }
        Box(Modifier.weight(1f))
        // Lit up when the feature is on; tap to open its settings either way.
        TopBarButton(TactusIcons.TrendingUp, "Practice", practiceOn, onPractice)
        TopBarButton(TactusIcons.Flash, "Screen flash", flashOn, onFlash)
        TopBarButton(TactusIcons.Volume, "Sounds", false, onSounds)
    }
}

@Composable
private fun TopBarButton(icon: ImageVector, description: String, on: Boolean, onClick: () -> Unit) {
    OutlinedIconToggleButton(
        checked = on,
        onCheckedChange = { onClick() },
        modifier = Modifier.size(48.dp),
        colors = IconButtonDefaults.outlinedIconToggleButtonColors(
            checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
            checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
    ) { Icon(icon, contentDescription = description) }
}

@Composable
private fun PracticeCard(
    settings: PracticeSettings,
    position: PracticePosition?,
    playing: Boolean,
    onEdit: () -> Unit,
    onEnd: () -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(TactusIcons.TrendingUp, contentDescription = null, modifier = Modifier.size(20.dp))
                Text(
                    "  Practice  ${settings.startBpm} → ${settings.goalBpm}",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onEdit) { Text("Edit") }
                IconButton(onClick = onEnd) { Icon(TactusIcons.Close, contentDescription = "End practice") }
            }
            val bpm = position?.bpm ?: settings.startBpm.toDouble()
            val span = settings.goalBpm - settings.startBpm
            val progress = if (span <= 0) 1f else ((bpm - settings.startBpm) / span).toFloat().coerceIn(0f, 1f)
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().padding(end = 12.dp, top = 4.dp, bottom = 10.dp),
            )
            val status = when {
                !playing || position == null -> "Press play to start at ${settings.startBpm}"
                position.countIn > 0 -> "Count-in  ${position.countIn} of ${settings.countInBeats}"
                else -> "Run ${position.run} of ${settings.runsPerTempo}  ·  " +
                    "Measure ${position.measure} of ${settings.phraseMeasures}"
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(status, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                if (position?.goalReached == true) {
                    Text("Goal reached ✓", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.padding(end = 12.dp))
                }
            }
        }
    }
}

@Composable
private fun TempoDisplay(bpm: Int, rhythm: Rhythm, onTempoPerUnit: (Boolean) -> Unit, allowToggle: Boolean = true) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                "${rhythm.tempoNoteLabel} = ",
                fontSize = 32.sp,
                modifier = Modifier.padding(bottom = 14.dp),
            )
            Text(bpm.toString(), fontSize = 88.sp, fontWeight = FontWeight.Bold)
        }
        Text("BPM", style = MaterialTheme.typography.titleMedium)
        if (rhythm.canToggleTempoUnit && allowToggle) {
            TempoUnitToggle(rhythm, onTempoPerUnit, Modifier.padding(top = 8.dp))
        }
    }
}

@Composable
private fun TempoUnitToggle(rhythm: Rhythm, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val beatNote = Notation.noteName(rhythm.unit, rhythm.groups[0])
    val unitNote = Notation.symbol(rhythm.unit)
    SingleChoiceSegmentedButtonRow(modifier) {
        SegmentedButton(
            selected = !rhythm.tempoPerUnit,
            onClick = { onChange(false) },
            shape = SegmentedButtonDefaults.itemShape(0, 2),
            icon = {},
        ) { Text("Count $beatNote") }
        SegmentedButton(
            selected = rhythm.tempoPerUnit,
            onClick = { onChange(true) },
            shape = SegmentedButtonDefaults.itemShape(1, 2),
            icon = {},
        ) { Text("Count $unitNote") }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubdivisionChips(
    rhythm: Rhythm,
    modifier: Modifier,
    onSelect: (Subdivision) -> Unit,
) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        rhythm.subdivisionOptions().forEach { s ->
            FilterChip(
                selected = rhythm.subdivision == s,
                onClick = { onSelect(s) },
                label = { Text(rhythm.subdivisionLabel(s)) },
            )
        }
    }
}

@Composable
private fun StepButton(label: String, onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick, contentPadding = PaddingValues(horizontal = 14.dp)) {
        Text(label, fontSize = 18.sp)
    }
}

/** Tap along to set the tempo. Fires on touch-down for accurate timing. */
@Composable
private fun TapButton(onTap: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.secondary,
        contentColor = MaterialTheme.colorScheme.onSecondary,
        modifier = Modifier
            .height(40.dp)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown()
                    onTap()
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            },
    ) {
        Box(Modifier.fillMaxHeight().padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
            Text("Tap", fontSize = 18.sp, fontWeight = FontWeight.Medium)
        }
    }
}
