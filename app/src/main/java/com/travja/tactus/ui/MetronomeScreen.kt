package com.travja.tactus.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconToggleButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.travja.tactus.TactusApp
import com.travja.tactus.audio.Accent
import com.travja.tactus.audio.PracticePosition
import com.travja.tactus.flash.FlashSettings
import com.travja.tactus.flash.TorchSettings
import com.travja.tactus.playback.MetronomeController
import com.travja.tactus.playback.MetronomeState
import com.travja.tactus.practice.PracticeSettings
import com.travja.tactus.practice.SilentSettings
import com.travja.tactus.haptics.VibrationSettings
import com.travja.tactus.rhythm.Notation
import com.travja.tactus.rhythm.Rhythm
import com.travja.tactus.rhythm.Subdivision
import com.travja.tactus.sound.LayerSound
import com.travja.tactus.sound.SoundLayer
import com.travja.tactus.ui.theme.Outfit
import com.travja.tactus.library.ImportException
import com.travja.tactus.library.LibraryFile
import com.travja.tactus.library.LibraryTransfer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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

    // Library files: share sheet, save to a file, open a file.
    val scope = rememberCoroutineScope()
    var pendingBackup by remember { mutableStateOf<LibraryFile?>(null) }
    val share = { setlistId: String? ->
        runCatching { LibraryTransfer.share(context, vm.exportFile(setlistId)) }
            .onFailure { vm.showMessage("Couldn't share: ${it.message}") }
        Unit
    }
    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(LibraryFile.MIME)) { uri ->
        val file = pendingBackup ?: return@rememberLauncherForActivityResult
        pendingBackup = null
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { LibraryTransfer.write(context, uri, file) } }
                .onSuccess { vm.showMessage("Backed up ${file.contents}.") }
                .onFailure { vm.showMessage("Couldn't save the backup.") }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { LibraryTransfer.read(context, uri) } }
                .onSuccess(vm::receiveImport)
                .onFailure { vm.showMessage((it as? ImportException)?.message ?: "Couldn't read that file.") }
        }
    }

    // Read the audio clock once per display frame. The active pulse and practice position
    // change a few times a second (recompose); the rest changes every frame (redraw only).
    var activePulse by remember { mutableIntStateOf(-1) }
    val flashStrength = remember { mutableFloatStateOf(0f) }
    val flashAccent = remember { mutableStateOf<Accent?>(null) }
    val measurePosition = remember { mutableFloatStateOf(-1f) }
    val beatGlow = remember { mutableFloatStateOf(0f) }
    var practicePosition by remember { mutableStateOf<PracticePosition?>(null) }
    var silentNow by remember { mutableStateOf(false) }
    var celebrate by remember { mutableStateOf(false) }
    LaunchedEffect(state.playing) {
        if (!state.playing) {
            activePulse = -1
            flashStrength.floatValue = 0f
            measurePosition.floatValue = -1f
            beatGlow.floatValue = 0f
            practicePosition = null
            silentNow = false
            return@LaunchedEffect
        }
        var celebrated = false
        while (true) {
            withFrameNanos { t ->
                val v = vm.visualFrame(t)
                activePulse = v.activePulse
                flashStrength.floatValue = v.flashStrength
                flashAccent.value = v.flashAccent
                measurePosition.floatValue = v.measurePosition
                beatGlow.floatValue = v.beatGlow
                if (v.practice != practicePosition) practicePosition = v.practice
                if (v.silent != silentNow) silentNow = v.silent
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
        silentNow = silentNow,
        celebrate = celebrate,
        onCelebrationDone = { celebrate = false },
        flashStrength = { flashStrength.floatValue },
        flashAccent = { flashAccent.value },
        measurePosition = { measurePosition.floatValue },
        beatGlow = { beatGlow.floatValue },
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
            setSilent = vm::setSilent,
            setVibration = vm::setVibration,
            library = LibraryActions(
                savePresetAs = vm::savePresetAs,
                updatePreset = vm::updatePreset,
                renamePreset = vm::renamePreset,
                deletePreset = vm::deletePreset,
                loadPreset = vm::loadPreset,
                createSetlist = vm::createSetlist,
                renameSetlist = vm::renameSetlist,
                deleteSetlist = vm::deleteSetlist,
                addToSetlist = vm::addToSetlist,
                removeFromSetlist = vm::removeFromSetlist,
                moveInSetlist = vm::moveInSetlist,
                startSetlist = vm::startSetlist,
                nextSong = vm::nextSong,
                previousSong = vm::previousSong,
                endSetlist = vm::endSetlist,
                shareLibrary = { share(null) },
                shareSetlist = { share(it) },
                backUp = {
                    pendingBackup = vm.exportFile()
                    backupLauncher.launch(LibraryFile.fileName(pendingBackup!!.name))
                },
                importFile = { importLauncher.launch(arrayOf("*/*")) },
                confirmImport = vm::confirmImport,
                cancelImport = vm::cancelImport,
            ),
        ),
        modifier = modifier,
        torchAvailable = vm.torchAvailable,
        torchCanDim = vm.torchCanDim,
        vibrationAvailable = vm.vibrationAvailable,
        vibrationCanVary = vm.vibrationCanVary,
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
    val setSilent: (SilentSettings) -> Unit = {},
    val setVibration: (VibrationSettings) -> Unit = {},
    val library: LibraryActions = LibraryActions(),
)

private sealed interface Sheet {
    data object TimeSignature : Sheet
    data class Sounds(val focus: SoundLayer?) : Sheet
    data object Flash : Sheet
    data object Practice : Sheet
    data object Library : Sheet
}

/** The metronome screen without a controller, so it can be previewed and screenshot-tested. */
@Composable
fun MetronomeContent(
    state: MetronomeState,
    activePulse: Int,
    actions: MetronomeActions,
    modifier: Modifier = Modifier,
    flashStrength: () -> Float = { 0f },
    flashAccent: () -> Accent? = { null },
    measurePosition: () -> Float = { -1f },
    beatGlow: () -> Float = { 0f },
    practicePosition: PracticePosition? = null,
    silentNow: Boolean = false,
    celebrate: Boolean = false,
    onCelebrationDone: () -> Unit = {},
    torchAvailable: Boolean = false,
    torchCanDim: Boolean = false,
    vibrationAvailable: Boolean = true,
    vibrationCanVary: Boolean = true,
) {
    val rhythm = state.rhythm
    var sheet by remember { mutableStateOf<Sheet?>(null) }

    Box(modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            TopBar(
                rhythm = rhythm,
                flashOn = state.anyCueOn,
                practiceOn = state.practiceActive || state.silent.enabled,
                onTimeSignature = { sheet = Sheet.TimeSignature },
                onPractice = { sheet = Sheet.Practice },
                onFlash = { sheet = Sheet.Flash },
                onSounds = { sheet = Sheet.Sounds(null) },
                onLibrary = { sheet = Sheet.Library },
            )
            LibraryStrip(
                state = state,
                actions = actions.library,
                onOpen = { sheet = Sheet.Library },
                modifier = Modifier.padding(top = 10.dp),
            )

            // The dial takes whatever height is left, staying square.
            Box(
                Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                val shownBpm = if (state.practiceActive) {
                    practicePosition?.bpm?.roundToInt() ?: state.practice.startBpm
                } else state.bpm
                TempoDial(
                    bpm = shownBpm,
                    rhythm = rhythm,
                    activePulse = activePulse,
                    measurePosition = measurePosition,
                    glow = beatGlow,
                    onBpmChange = if (state.practiceActive) null else actions.setBpm,
                    silent = silentNow,
                    modifier = Modifier.widthIn(max = 340.dp).aspectRatio(1f, matchHeightConstraintsFirst = true),
                )
            }
            if (rhythm.canToggleTempoUnit && !state.practiceActive) {
                TempoUnitToggle(rhythm, actions.setTempoPerUnit, Modifier.padding(bottom = 8.dp))
            }

            PulseGrid(
                rhythm = rhythm,
                activePulse = activePulse,
                onTapPulse = actions.cycleAccent,
                onLongPressPulse = { i -> sheet = Sheet.Sounds(SoundLayer.of(rhythm.effectiveAccents()[i])) },
            )
            Spacer(Modifier.height(10.dp))
            SubdivisionPills(rhythm, actions.setSubdivision, onReset = actions.resetAccents.takeIf { rhythm.accents != null })
            Spacer(Modifier.height(14.dp))

            if (state.practiceActive) {
                PracticeCard(
                    settings = state.practice,
                    position = practicePosition,
                    playing = state.playing,
                    onEdit = { sheet = Sheet.Practice },
                    onEnd = actions.endPractice,
                )
                Spacer(Modifier.height(14.dp))
            }

            if (state.silent.enabled) {
                SilentPill(
                    state.silent,
                    silentNow = silentNow,
                    onEdit = { sheet = Sheet.Practice },
                    onOff = { actions.setSilent(state.silent.copy(enabled = false)) },
                )
                Spacer(Modifier.height(12.dp))
            }

            Transport(
                playing = state.playing,
                practice = state.practiceActive,
                onToggle = actions.togglePlaying,
                onStep = { actions.setBpm(state.bpm + it) },
                onTap = actions.tap,
            )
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
            vibration = state.vibration,
            vibrationAvailable = vibrationAvailable,
            vibrationCanVary = vibrationCanVary,
            onVibrationChange = actions.setVibration,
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
            silent = state.silent,
            onSilentChange = actions.setSilent,
            onDismiss = { sheet = null },
        )
        Sheet.Library -> LibrarySheet(state = state, actions = actions.library, onDismiss = { sheet = null })
        null -> {}
    }

    state.pendingImport?.let { file ->
        ImportDialog(file, state.library, onConfirm = actions.library.confirmImport, onDismiss = actions.library.cancelImport)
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
    onLibrary: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TimeSignatureTile(rhythm, onTimeSignature)
        Box(Modifier.weight(1f))
        TopBarButton(TactusIcons.Library, "Presets and setlists", false, onLibrary)
        TopBarButton(TactusIcons.TrendingUp, "Practice", practiceOn, onPractice)
        TopBarButton(TactusIcons.Flash, "Flash and vibration", flashOn, onFlash)
        TopBarButton(TactusIcons.Volume, "Sounds", false, onSounds)
    }
}

/** Time signature stacked like on a score, with the beat grouping beside it. */
@Composable
private fun TimeSignatureTile(rhythm: Rhythm, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val style = androidx.compose.ui.text.TextStyle(
                    fontFamily = Outfit, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 22.sp,
                )
                Text("${rhythm.numerator}", style = style)
                Box(Modifier.width(22.dp).height(2.dp).background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)))
                Text("${rhythm.unit}", style = style)
            }
            if (!rhythm.groups.all { it == 1 }) {
                Text(
                    rhythm.groupingLabel,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 10.dp),
                )
            }
        }
    }
}

@Composable
private fun TopBarButton(icon: ImageVector, description: String, on: Boolean, onClick: () -> Unit) {
    OutlinedIconToggleButton(
        checked = on,
        onCheckedChange = { onClick() },
        modifier = Modifier.size(48.dp),
        colors = IconButtonDefaults.outlinedIconToggleButtonColors(
            checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    ) { Icon(icon, contentDescription = description) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubdivisionPills(rhythm: Rhythm, onSelect: (Subdivision) -> Unit, onReset: (() -> Unit)?) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        rhythm.subdivisionOptions().forEach { s ->
            val selected = rhythm.subdivision == s
            Surface(
                onClick = { onSelect(s) },
                shape = CircleShape,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
            ) {
                Text(
                    rhythm.subdivisionLabel(s),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
        if (onReset != null) {
            Surface(
                onClick = onReset,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
            ) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(TactusIcons.Reset, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(" Accents", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

/** −  [play]  +  with Tap beneath. Hold − or + to keep changing the tempo. */
@Composable
private fun Transport(
    playing: Boolean,
    practice: Boolean,
    onToggle: () -> Unit,
    onStep: (Int) -> Unit,
    onTap: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            RepeatIconButton(TactusIcons.Remove, "Slower", enabled = !practice) { onStep(-it) }
            val primary = MaterialTheme.colorScheme.primary
            FilledIconButton(
                onClick = onToggle,
                modifier = Modifier
                    .size(84.dp)
                    .shadow(if (playing) 24.dp else 12.dp, CircleShape, ambientColor = primary, spotColor = primary),
            ) {
                Icon(
                    if (playing) TactusIcons.Stop else TactusIcons.Play,
                    contentDescription = if (playing) "Stop" else "Play",
                    modifier = Modifier.size(44.dp),
                )
            }
            RepeatIconButton(TactusIcons.Add, "Faster", enabled = !practice) { onStep(it) }
        }
        Spacer(Modifier.height(12.dp))
        if (!practice) TapButton(onTap) else Spacer(Modifier.height(40.dp))
    }
}

/**
 * Icon button that steps once on tap, and repeats while held: by 1, then by 5 after a
 * second. [onStep] receives the step size.
 */
@Composable
private fun RepeatIconButton(icon: ImageVector, description: String, enabled: Boolean, onStep: (Int) -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val step by rememberUpdatedState(onStep)
    val repeated = remember { booleanArrayOf(false) }
    LaunchedEffect(pressed) {
        if (!pressed) return@LaunchedEffect
        repeated[0] = false
        delay(400)
        var n = 0
        while (true) {
            repeated[0] = true
            step(if (n++ < 10) 1 else 5)
            delay(if (n < 10) 90L else 160L)
        }
    }
    FilledTonalIconButton(
        onClick = { if (!repeated[0]) step(1) },
        enabled = enabled,
        interactionSource = interaction,
        modifier = Modifier.size(56.dp),
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) { Icon(icon, contentDescription = description) }
}

/** Tap along to set the tempo. Fires on touch-down for accurate timing. */
@Composable
private fun TapButton(onTap: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .width(160.dp)
            .height(40.dp)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown()
                    onTap()
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text("TAP TEMPO", style = MaterialTheme.typography.labelLarge, letterSpacing = 2.sp)
        }
    }
}

/** Shows the silent-measure trainer is on, lighting up while a silent measure plays. */
@Composable
private fun SilentPill(settings: SilentSettings, silentNow: Boolean, onEdit: () -> Unit, onOff: () -> Unit) {
    Surface(
        onClick = onEdit,
        shape = CircleShape,
        color = if (silentNow) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (silentNow) MaterialTheme.colorScheme.onTertiary else MaterialTheme.colorScheme.onSurface,
    ) {
        Row(Modifier.padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(TactusIcons.VolumeOff, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(
                "Play ${settings.playMeasures} · silent ${settings.silentMeasures}",
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(start = 8.dp),
            )
            IconButton(onClick = onOff, modifier = Modifier.size(36.dp)) {
                Icon(TactusIcons.Close, contentDescription = "Turn off silent measures", modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun PracticeCard(
    settings: PracticeSettings,
    position: PracticePosition?,
    playing: Boolean,
    onEdit: () -> Unit,
    onEnd: () -> Unit,
) {
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    TactusIcons.TrendingUp, contentDescription = null, modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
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
                modifier = Modifier.fillMaxWidth().padding(end = 12.dp, top = 4.dp, bottom = 10.dp).height(6.dp).clip(CircleShape),
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                drawStopIndicator = {},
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
                    Text(
                        "Goal reached ✓", style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.tertiary, modifier = Modifier.padding(end = 12.dp),
                    )
                }
            }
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
