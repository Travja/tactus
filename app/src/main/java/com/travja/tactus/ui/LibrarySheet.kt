package com.travja.tactus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.travja.tactus.library.Library
import com.travja.tactus.library.LibraryFile
import com.travja.tactus.library.Preset
import com.travja.tactus.library.previewImport
import com.travja.tactus.library.Setlist
import com.travja.tactus.playback.MetronomeState

/** Everything the library can ask the metronome to do. */
data class LibraryActions(
    val savePresetAs: (String) -> Unit = {},
    val updatePreset: (String) -> Unit = {},
    val renamePreset: (String, String) -> Unit = { _, _ -> },
    val deletePreset: (String) -> Unit = {},
    val loadPreset: (String) -> Unit = {},
    val createSetlist: (String) -> String = { "" },
    val renameSetlist: (String, String) -> Unit = { _, _ -> },
    val deleteSetlist: (String) -> Unit = {},
    val addToSetlist: (String, String) -> Unit = { _, _ -> },
    val removeFromSetlist: (String, Int) -> Unit = { _, _ -> },
    val moveInSetlist: (String, Int, Int) -> Unit = { _, _, _ -> },
    val startSetlist: (String, Int) -> Unit = { _, _ -> },
    val nextSong: () -> Unit = {},
    val previousSong: () -> Unit = {},
    val endSetlist: () -> Unit = {},
    val shareLibrary: () -> Unit = {},
    val shareSetlist: (String) -> Unit = {},
    val backUp: () -> Unit = {},
    val importFile: () -> Unit = {},
    val confirmImport: (replace: Boolean) -> Unit = {},
    val cancelImport: () -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibrarySheet(state: MetronomeState, actions: LibraryActions, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        LibraryContent(state, actions, onDone = onDismiss)
    }
}

private sealed interface LibraryDialog {
    data object SavePreset : LibraryDialog
    data class RenamePreset(val preset: Preset) : LibraryDialog
    data class DeletePreset(val preset: Preset) : LibraryDialog
    data object NewSetlist : LibraryDialog
    data class RenameSetlist(val setlist: Setlist) : LibraryDialog
    data class DeleteSetlist(val setlist: Setlist) : LibraryDialog
}

/**
 * Presets and setlists. [onDone] closes the sheet after something is loaded.
 * [initialTab] and [initialSetlistId] are for previews and screenshot tests.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryContent(
    state: MetronomeState,
    actions: LibraryActions,
    onDone: () -> Unit,
    initialTab: Int = if (state.setlistPosition != null) 1 else 0,
    initialSetlistId: String? = null,
) {
    var tab by remember { mutableStateOf(initialTab) }
    var openSetlistId by remember { mutableStateOf(initialSetlistId) }
    var dialog by remember { mutableStateOf<LibraryDialog?>(null) }
    val openSetlist = state.library.setlist(openSetlistId)

    Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
        if (openSetlist != null) {
            SetlistDetail(
                setlist = openSetlist,
                state = state,
                actions = actions,
                onBack = { openSetlistId = null },
                onRename = { dialog = LibraryDialog.RenameSetlist(openSetlist) },
                onShare = { actions.shareSetlist(openSetlist.id) },
                onDelete = { dialog = LibraryDialog.DeleteSetlist(openSetlist) },
                onDone = onDone,
            )
        } else {
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Library", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                val hasAnything = state.library.presets.isNotEmpty()
                OverflowMenu(
                    listOfNotNull(
                        ("Share library…" to actions.shareLibrary).takeIf { hasAnything },
                        ("Back up to a file…" to actions.backUp).takeIf { hasAnything },
                        "Import from a file…" to actions.importFile,
                    ),
                )
            }
            PrimaryTabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                Tab(tab == 0, onClick = { tab = 0 }, text = { Text("Presets") })
                Tab(tab == 1, onClick = { tab = 1 }, text = { Text("Setlists") })
            }
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (tab == 0) {
                    PresetsTab(
                        state = state,
                        onSave = { dialog = LibraryDialog.SavePreset },
                        onLoad = { actions.loadPreset(it.id); onDone() },
                        onUpdate = { actions.updatePreset(it.id) },
                        onRename = { dialog = LibraryDialog.RenamePreset(it) },
                        onDelete = { dialog = LibraryDialog.DeletePreset(it) },
                    )
                } else {
                    SetlistsTab(
                        state = state,
                        onNew = { dialog = LibraryDialog.NewSetlist },
                        onOpen = { openSetlistId = it.id },
                        onStart = { actions.startSetlist(it.id, 0); onDone() },
                    )
                }
            }
        }
    }

    when (val d = dialog) {
        LibraryDialog.SavePreset -> NameDialog(
            title = "Save preset",
            initial = state.loadedPreset?.let { "${it.name} (copy)" } ?: "",
            confirm = "Save",
            onConfirm = { actions.savePresetAs(it); dialog = null },
            onDismiss = { dialog = null },
        )
        is LibraryDialog.RenamePreset -> NameDialog(
            title = "Rename preset",
            initial = d.preset.name,
            confirm = "Rename",
            onConfirm = { actions.renamePreset(d.preset.id, it); dialog = null },
            onDismiss = { dialog = null },
        )
        is LibraryDialog.DeletePreset -> ConfirmDialog(
            text = "Delete “${d.preset.name}”? It will also be removed from any setlists.",
            onConfirm = { actions.deletePreset(d.preset.id); dialog = null },
            onDismiss = { dialog = null },
        )
        LibraryDialog.NewSetlist -> NameDialog(
            title = "New setlist",
            initial = "",
            confirm = "Create",
            onConfirm = { openSetlistId = actions.createSetlist(it); dialog = null },
            onDismiss = { dialog = null },
        )
        is LibraryDialog.RenameSetlist -> NameDialog(
            title = "Rename setlist",
            initial = d.setlist.name,
            confirm = "Rename",
            onConfirm = { actions.renameSetlist(d.setlist.id, it); dialog = null },
            onDismiss = { dialog = null },
        )
        is LibraryDialog.DeleteSetlist -> ConfirmDialog(
            text = "Delete the setlist “${d.setlist.name}”? Its presets are kept.",
            onConfirm = {
                actions.deleteSetlist(d.setlist.id)
                openSetlistId = null
                dialog = null
            },
            onDismiss = { dialog = null },
        )
        null -> {}
    }
}

@Composable
private fun PresetsTab(
    state: MetronomeState,
    onSave: () -> Unit,
    onLoad: (Preset) -> Unit,
    onUpdate: (Preset) -> Unit,
    onRename: (Preset) -> Unit,
    onDelete: (Preset) -> Unit,
) {
    val loaded = state.loadedPreset
    if (loaded != null && state.presetEdited) {
        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "“${loaded.name}” has unsaved changes",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { onUpdate(loaded) }) { Text("Update") }
            }
        }
    }
    FilledTonalButton(onClick = onSave, modifier = Modifier.fillMaxWidth().height(52.dp)) {
        Icon(TactusIcons.Add, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text("Save current settings as a preset")
    }
    if (state.library.presets.isEmpty()) {
        EmptyState(
            "No presets yet",
            "Set up a song's tempo, time signature and sounds, then save it here to load it in one tap. " +
                "Got a file from someone? Import it from the ⋮ menu.",
        )
    }
    state.library.presets.forEach { p ->
        LibraryRow(
            title = p.name,
            subtitle = p.summary,
            selected = p.id == state.loadedPresetId,
            badge = if (p.id == state.loadedPresetId) (if (state.presetEdited) "Edited" else "Loaded") else null,
            onClick = { onLoad(p) },
            menu = listOf(
                "Update with current settings" to { onUpdate(p) },
                "Rename" to { onRename(p) },
                "Delete" to { onDelete(p) },
            ),
        )
    }
}

@Composable
private fun SetlistsTab(
    state: MetronomeState,
    onNew: () -> Unit,
    onOpen: (Setlist) -> Unit,
    onStart: (Setlist) -> Unit,
) {
    FilledTonalButton(onClick = onNew, modifier = Modifier.fillMaxWidth().height(52.dp)) {
        Icon(TactusIcons.Add, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text("New setlist")
    }
    if (state.library.setlists.isEmpty()) {
        EmptyState("No setlists yet", "Put presets in order for a rehearsal or a gig, then step through them with ◀ ▶.")
    }
    state.library.setlists.forEach { s ->
        val active = state.setlistPosition?.setlistId == s.id
        LibraryRow(
            title = s.name,
            subtitle = plural(s.presetIds.size, "song"),
            selected = active,
            badge = if (active) "Playing" else null,
            onClick = { onOpen(s) },
            trailing = if (s.presetIds.isEmpty()) null else ({
                IconButton(onClick = { onStart(s) }) {
                    Icon(TactusIcons.Play, contentDescription = "Start ${s.name}", tint = MaterialTheme.colorScheme.primary)
                }
            }),
        )
    }
}

@Composable
private fun SetlistDetail(
    setlist: Setlist,
    state: MetronomeState,
    actions: LibraryActions,
    onBack: () -> Unit,
    onRename: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onDone: () -> Unit,
) {
    val position = state.setlistPosition?.takeIf { it.setlistId == setlist.id }
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(TactusIcons.Back, contentDescription = "Back") }
        Text(
            setlist.name, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f),
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        OverflowMenu(
            listOfNotNull(
                ("Share setlist…" to onShare).takeIf { setlist.presetIds.isNotEmpty() },
                "Rename" to onRename,
                "Delete setlist" to onDelete,
            ),
        )
    }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (setlist.presetIds.isEmpty()) {
            EmptyState("No songs yet", "Add presets below. Tap a song to jump to it.")
        }
        setlist.presetIds.forEachIndexed { i, id ->
            val p = state.library.preset(id) ?: return@forEachIndexed
            val current = position?.index == i
            Surface(
                onClick = { actions.startSetlist(setlist.id, i); onDone() },
                shape = RoundedCornerShape(16.dp),
                color = if (current) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = if (current) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
            ) {
                Row(Modifier.fillMaxWidth().padding(start = 12.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(30.dp).background(
                            if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                            CircleShape,
                        ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "${i + 1}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
                            color = if (current) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(p.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            p.summary, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    SmallIcon(TactusIcons.Up, "Move up", enabled = i > 0) { actions.moveInSetlist(setlist.id, i, i - 1) }
                    SmallIcon(TactusIcons.Down, "Move down", enabled = i < setlist.presetIds.lastIndex) {
                        actions.moveInSetlist(setlist.id, i, i + 1)
                    }
                    SmallIcon(TactusIcons.Close, "Remove") { actions.removeFromSetlist(setlist.id, i) }
                }
            }
        }

        var adding by remember { mutableStateOf(false) }
        Box {
            FilledTonalButton(
                onClick = { adding = true },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                enabled = state.library.presets.isNotEmpty(),
            ) {
                Icon(TactusIcons.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (state.library.presets.isEmpty()) "Save a preset first to add songs" else "Add song")
            }
            DropdownMenu(expanded = adding, onDismissRequest = { adding = false }) {
                state.library.presets.forEach { p ->
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(p.name)
                                Text(p.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        },
                        onClick = { actions.addToSetlist(setlist.id, p.id); adding = false },
                    )
                }
            }
        }
        if (setlist.presetIds.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (position != null) {
                    TextButton(onClick = actions.endSetlist, modifier = Modifier.weight(1f).height(52.dp)) { Text("End setlist") }
                }
                Button(
                    onClick = { actions.startSetlist(setlist.id, 0); onDone() },
                    modifier = Modifier.weight(1f).height(52.dp),
                ) {
                    Icon(TactusIcons.Play, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (position != null) "Restart" else "Start setlist")
                }
            }
        }
    }
}

@Composable
private fun LibraryRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    badge: String?,
    onClick: () -> Unit,
    menu: List<Pair<String, () -> Unit>> = emptyList(),
    trailing: (@Composable () -> Unit)? = null,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (badge != null) Badge(badge, Modifier.padding(start = 8.dp))
                }
                Text(
                    subtitle, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            trailing?.invoke()
            if (menu.isNotEmpty()) OverflowMenu(menu)
        }
    }
}

@Composable
fun Badge(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onTertiary,
        modifier = modifier.background(MaterialTheme.colorScheme.tertiary, CircleShape).padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

@Composable
private fun OverflowMenu(items: List<Pair<String, () -> Unit>>) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(TactusIcons.MoreVert, contentDescription = "More options") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            items.forEach { (label, action) ->
                DropdownMenuItem(text = { Text(label) }, onClick = { open = false; action() })
            }
        }
    }
}

@Composable
private fun SmallIcon(icon: ImageVector, description: String, enabled: Boolean = true, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(40.dp)) {
        Icon(icon, contentDescription = description, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun EmptyState(title: String, body: String) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 28.dp, horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(TactusIcons.Library, contentDescription = null, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(40.dp))
        Spacer(Modifier.height(8.dp))
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(
            body, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun NameDialog(title: String, initial: String, confirm: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                placeholder = { Text("Name") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(value.text) }, enabled = value.text.isNotBlank()) { Text(confirm) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ConfirmDialog(text: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text("Delete", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/**
 * The strip under the top bar: the current setlist song with ◀ ▶, or the loaded preset
 * with a Save button when it has been changed. Nothing when neither is in use.
 */
@Composable
fun LibraryStrip(state: MetronomeState, actions: LibraryActions, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val setlist = state.activeSetlist
    val position = state.setlistPosition
    val preset = state.loadedPreset
    if (setlist == null && preset == null) return

    Surface(
        onClick = onOpen,
        modifier = modifier.fillMaxWidth().height(56.dp),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (setlist != null && position != null) {
                IconButton(onClick = actions.previousSong, enabled = position.index > 0) {
                    Icon(TactusIcons.Previous, contentDescription = "Previous song")
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            preset?.name ?: "—", style = MaterialTheme.typography.titleMedium,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                        )
                        if (state.presetEdited) Badge("Edited", Modifier.padding(start = 6.dp))
                    }
                    Text(
                        "${setlist.name}  ·  ${position.index + 1} of ${setlist.presetIds.size}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = actions.nextSong, enabled = position.index < setlist.presetIds.lastIndex) {
                    Icon(TactusIcons.Next, contentDescription = "Next song")
                }
            } else if (preset != null) {
                Icon(
                    TactusIcons.Library, contentDescription = null, tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 16.dp, end = 12.dp).size(20.dp),
                )
                Column(Modifier.weight(1f)) {
                    Text(preset.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        if (state.presetEdited) "Changed since loaded" else "Preset",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (state.presetEdited) {
                    TextButton(onClick = { actions.updatePreset(preset.id) }) { Text("Save") }
                }
                Spacer(Modifier.width(4.dp))
            }
        }
    }
}

/** Ask how to bring in a library file: add it to what's here, or replace everything. */
@Composable
fun ImportDialog(file: LibraryFile, current: Library, onConfirm: (replace: Boolean) -> Unit, onDismiss: () -> Unit) {
    val preview = current.previewImport(file.library)
    val hasLibrary = current.presets.isNotEmpty() || current.setlists.isNotEmpty()
    fun part(new: Int, updated: Int, word: String) = listOfNotNull(
        plural(new, "new $word").takeIf { new > 0 },
        "$updated updated".takeIf { updated > 0 },
    ).joinToString(", ")
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(TactusIcons.Library, contentDescription = null) },
        title = { Text(if (file.name.isBlank()) "Import library?" else "Import “${file.name}”?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(file.contents.replaceFirstChar { it.uppercase() } + ".", style = MaterialTheme.typography.bodyLarge)
                if (hasLibrary) {
                    part(preview.newPresets, preview.updatedPresets, "preset").takeIf { it.isNotEmpty() }?.let {
                        Text("Presets: $it", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    part(preview.newSetlists, preview.updatedSetlists, "setlist").takeIf { it.isNotEmpty() }?.let {
                        Text("Setlists: $it", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        "Add keeps everything you have. Replace deletes your current presets and setlists first.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(false) }) { Text(if (hasLibrary) "Add" else "Import") } },
        dismissButton = {
            Row {
                if (hasLibrary) {
                    TextButton(onClick = { onConfirm(true) }) { Text("Replace", color = MaterialTheme.colorScheme.error) }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}
