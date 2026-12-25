package fr.fredonne.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal fun scoreSummary(state: EditorState): String {
    val key = formatKeyDisplay(state.displayedMelody.key)
    val meter = "${state.melody.time.beats}/${state.melody.time.unit}"
    val inst = state.instrument?.let { instrumentDisplayLabel(it) } ?: tr("Ut", "C")
    val bars = state.melody.measures.size
    return trf("{0} · {1} · {2} · {3} mes.", "{0} · {1} · {2} · {3} bars", key, meter, inst, bars)
}

/**
 * Bibliothèque virtualisée (`LazyColumn`) avec recherche, favoris, dossiers,
 * listes de concert ouvrables au pupitre, renommage/copie, historique, corbeille et vue maître-détail tablette.
 */
@Composable
internal fun ScoreLibraryScreen(
    currentState: EditorState,
    currentScoreId: String?,
    entries: List<SavedScoreEntry>,
    deletedEntries: List<SavedScoreEntry>?,
    meta: ScoreLibraryMeta,
    onUpdateMeta: (ScoreLibraryMeta) -> Unit,
    onSaveCurrent: (title: String, asNew: Boolean) -> Unit,
    onOpenEntry: (SavedScoreEntry) -> Unit,
    onOpenEntryInPupitre: (SavedScoreEntry) -> Unit,
    onOpenSetlistInPupitre: (ConcertSetlist) -> Unit,
    onNewScore: () -> Unit,
    onDuplicateEntry: (SavedScoreEntry) -> Unit,
    onDeleteEntry: (SavedScoreEntry) -> Unit,
    onRestoreDeleted: (SavedScoreEntry) -> Unit,
    onDeleteForever: (SavedScoreEntry) -> Unit,
    loadVersions: (String) -> List<ScoreVersion>?,
    onRestoreVersion: (ScoreVersion) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalFredonnePalette.current
    var search by remember { mutableStateOf("") }
    var activeFilter by remember { mutableIntStateOf(0) } // 0 = Toutes, 1 = Favoris, 2 = Setlists, 3 = Corbeille
    var selectedFolder by remember { mutableStateOf<String?>(null) }
    var selectedEntryId by remember { mutableStateOf(currentScoreId ?: entries.firstOrNull()?.id) }
    var historyTarget by remember { mutableStateOf<SavedScoreEntry?>(null) }
    var folderDialogTarget by remember { mutableStateOf<SavedScoreEntry?>(null) }
    var newSetlistDialog by remember { mutableStateOf(false) }
    var titleDraft by remember(currentScoreId, currentState.title) { mutableStateOf(currentState.title) }

    val folders = remember(meta) { meta.allFolders() }
    val trashedList = deletedEntries.orEmpty()
    val filteredEntries = remember(entries, search, activeFilter, selectedFolder, meta) {
        val q = search.trim().lowercase()
        entries.filter { entry ->
            val matchesFilter = when {
                activeFilter == 1 -> entry.id in meta.favorites
                selectedFolder != null -> meta.folders[entry.id] == selectedFolder
                else -> true
            }
            if (!matchesFilter) return@filter false
            if (q.isEmpty()) true
            else {
                entry.state.title.lowercase().contains(q) || scoreSummary(entry.state).lowercase().contains(q)
            }
        }
    }
    val selectedEntry = filteredEntries.firstOrNull { it.id == selectedEntryId } ?: filteredEntries.firstOrNull()

    Surface(modifier = Modifier.fillMaxSize(), color = palette.paper) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            val isExpanded = windowWidthClassFor(maxWidth) == WindowWidthClass.EXPANDED

            Column(modifier = Modifier.fillMaxSize()) {
                // En-tête bibliothèque
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = tr("Mes partitions", "My scores"),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.ink,
                        modifier = Modifier.weight(1f).semantics { heading() },
                    )
                    Button(
                        onClick = onNewScore,
                        modifier = Modifier.heightIn(min = 48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.sage, contentColor = palette.onSage),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(4.dp))
                        Text(tr("Nouvelle", "New"))
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.Close, contentDescription = tr("Fermer la bibliothèque", "Close library"), tint = palette.ink)
                    }
                }

                // Partition ouverte : renommer ou enregistrer une copie
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    OutlinedTextField(
                        value = titleDraft,
                        onValueChange = { titleDraft = it },
                        label = { Text(tr("Titre de la partition ouverte", "Current score title")) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(
                        onClick = { onSaveCurrent(titleDraft, false) },
                        modifier = Modifier.heightIn(min = 48.dp),
                        border = BorderStroke(1.dp, palette.sage),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text(tr("Renommer", "Save title"), fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = { onSaveCurrent(titleDraft, true) },
                        modifier = Modifier.heightIn(min = 48.dp),
                        border = BorderStroke(1.dp, palette.borderStrong),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                    ) {
                        Text(tr("Copie", "Copy"), fontSize = 12.sp)
                    }
                }

                // Recherche
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text(tr("Rechercher par titre, tonalité ou instrument", "Search title, key or instrument")) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                )

                // Filtres rapides
                val chipScroll = rememberScrollState()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalFadeEdge(chipScroll, palette.paper)
                        .horizontalScroll(chipScroll)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = activeFilter == 0 && selectedFolder == null,
                        onClick = { activeFilter = 0; selectedFolder = null },
                        label = { Text(trf("Toutes ({0})", "All ({0})", entries.size)) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                    FilterChip(
                        selected = activeFilter == 1,
                        onClick = { activeFilter = 1; selectedFolder = null },
                        leadingIcon = { Icon(Icons.Default.Star, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(trf("Favoris ({0})", "Favorites ({0})", meta.favorites.size)) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                    FilterChip(
                        selected = activeFilter == 2,
                        onClick = { activeFilter = 2; selectedFolder = null },
                        leadingIcon = { Icon(Icons.Default.QueueMusic, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(trf("Listes ({0})", "Setlists ({0})", meta.setlists.size)) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                    FilterChip(
                        selected = activeFilter == 3,
                        onClick = { activeFilter = 3; selectedFolder = null },
                        label = { Text(trf("Corbeille ({0})", "Trash ({0})", trashedList.size)) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                    folders.forEach { folder ->
                        FilterChip(
                            selected = selectedFolder == folder,
                            onClick = {
                                activeFilter = 0
                                selectedFolder = if (selectedFolder == folder) null else folder
                            },
                            leadingIcon = { Icon(Icons.Default.Folder, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text(folder) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }

                HorizontalDivider(color = palette.divider)

                when (activeFilter) {
                    2 -> SetlistsPane(
                        entries = entries,
                        meta = meta,
                        onUpdateMeta = onUpdateMeta,
                        onOpenSetlistInPupitre = onOpenSetlistInPupitre,
                        onNewSetlist = { newSetlistDialog = true },
                    )
                    3 -> TrashPane(
                        trashed = trashedList,
                        unreadable = deletedEntries == null,
                        onRestore = onRestoreDeleted,
                        onDeleteForever = onDeleteForever,
                    )
                    else -> {
                        if (isExpanded) {
                            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                ScoresListPane(
                                    modifier = Modifier.weight(0.52f).fillMaxHeight(),
                                    entries = filteredEntries,
                                    selectedId = selectedEntry?.id,
                                    meta = meta,
                                    onSelect = { selectedEntryId = it.id },
                                    onOpen = onOpenEntry,
                                    onOpenPupitre = onOpenEntryInPupitre,
                                    onToggleFavorite = { onUpdateMeta(meta.toggleFavorite(it.id)) },
                                    onOpenFolder = { folderDialogTarget = it },
                                    onOpenHistory = { historyTarget = it },
                                    onDuplicate = onDuplicateEntry,
                                    onDelete = onDeleteEntry,
                                )
                                Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(palette.divider))
                                Box(modifier = Modifier.weight(0.48f).fillMaxHeight().padding(16.dp)) {
                                    if (selectedEntry != null) {
                                        ScoreDetailPane(
                                            entry = selectedEntry,
                                            isFavorite = selectedEntry.id in meta.favorites,
                                            folder = meta.folders[selectedEntry.id],
                                            onOpen = { onOpenEntry(selectedEntry) },
                                            onOpenPupitre = { onOpenEntryInPupitre(selectedEntry) },
                                            onToggleFavorite = { onUpdateMeta(meta.toggleFavorite(selectedEntry.id)) },
                                            onSetFolder = { folderDialogTarget = selectedEntry },
                                            onHistory = { historyTarget = selectedEntry },
                                            onDuplicate = { onDuplicateEntry(selectedEntry) },
                                            onDelete = { onDeleteEntry(selectedEntry) },
                                        )
                                    } else {
                                        Text(tr("Sélectionnez une partition.", "Select a score."), color = palette.muted)
                                    }
                                }
                            }
                        } else {
                            ScoresListPane(
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                entries = filteredEntries,
                                selectedId = currentScoreId,
                                meta = meta,
                                onSelect = { onOpenEntry(it) },
                                onOpen = onOpenEntry,
                                onOpenPupitre = onOpenEntryInPupitre,
                                onToggleFavorite = { onUpdateMeta(meta.toggleFavorite(it.id)) },
                                onOpenFolder = { folderDialogTarget = it },
                                onOpenHistory = { historyTarget = it },
                                onDuplicate = onDuplicateEntry,
                                onDelete = onDeleteEntry,
                            )
                        }
                    }
                }
            }
        }
    }

    historyTarget?.let { target ->
        val versions = remember(target.id) { loadVersions(target.id) }
        val now = remember { epochMillis() }
        AlertDialog(
            onDismissRequest = { historyTarget = null },
            title = {
                Text(
                    trf(
                        "Historique : {0}",
                        "History: {0}",
                        target.state.title.ifBlank { tr("Sans titre", "Untitled") },
                    ),
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (versions == null) {
                        Text(tr("Historique illisible sur cet appareil.", "History unreadable on this device."), color = palette.warnAmber)
                    } else if (versions.isEmpty()) {
                        Text(tr("Aucune version antérieure enregistrée.", "No previous versions saved."), color = palette.muted)
                    } else {
                        versions.forEach { version ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(palette.surfaceVariant)
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(formatAge(now, version.archivedAtMs), fontSize = 13.sp, fontWeight = FontWeight.Medium, color = palette.ink)
                                    Text(scoreSummary(version.state), fontSize = 11.sp, color = palette.muted)
                                }
                                OutlinedButton(
                                    onClick = {
                                        onRestoreVersion(version)
                                        historyTarget = null
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) { Text(tr("Restaurer", "Restore"), fontSize = 12.sp) }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { historyTarget = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(tr("Fermer", "Close"))
                }
            },
        )
    }

    folderDialogTarget?.let { target ->
        var folderInput by remember(target.id) { mutableStateOf(meta.folders[target.id].orEmpty()) }
        AlertDialog(
            onDismissRequest = { folderDialogTarget = null },
            title = { Text(tr("Classer dans un dossier", "Assign folder")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = folderInput,
                        onValueChange = { folderInput = it },
                        label = { Text(tr("Nom du dossier (vide = aucun)", "Folder name (blank = none)")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (folders.isNotEmpty()) {
                        val fScroll = rememberScrollState()
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(fScroll),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            folders.forEach { existing ->
                                FilterChip(
                                    selected = folderInput == existing,
                                    onClick = { folderInput = existing },
                                    label = { Text(existing) },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateMeta(meta.setFolder(target.id, folderInput))
                        folderDialogTarget = null
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(tr("Valider", "Apply")) }
            },
            dismissButton = {
                TextButton(onClick = { folderDialogTarget = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(tr("Annuler", "Cancel"))
                }
            },
        )
    }

    if (newSetlistDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { newSetlistDialog = false },
            title = { Text(tr("Nouvelle liste de concert", "New concert setlist")) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(tr("Nom de la liste (ex. Concert d'été)", "Setlist name (e.g. Summer concert)")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    enabled = name.isNotBlank(),
                    onClick = {
                        val id = "setlist_${epochMillis()}"
                        val next = meta.copy(setlists = meta.setlists + ConcertSetlist(id, name.trim(), emptyList()))
                        onUpdateMeta(next)
                        newSetlistDialog = false
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(tr("Créer", "Create")) }
            },
            dismissButton = {
                TextButton(onClick = { newSetlistDialog = false }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(tr("Annuler", "Cancel"))
                }
            },
        )
    }
}

@Composable
private fun ScoresListPane(
    modifier: Modifier,
    entries: List<SavedScoreEntry>,
    selectedId: String?,
    meta: ScoreLibraryMeta,
    onSelect: (SavedScoreEntry) -> Unit,
    onOpen: (SavedScoreEntry) -> Unit,
    onOpenPupitre: (SavedScoreEntry) -> Unit,
    onToggleFavorite: (SavedScoreEntry) -> Unit,
    onOpenFolder: (SavedScoreEntry) -> Unit,
    onOpenHistory: (SavedScoreEntry) -> Unit,
    onDuplicate: (SavedScoreEntry) -> Unit,
    onDelete: (SavedScoreEntry) -> Unit,
) {
    val palette = LocalFredonnePalette.current
    if (entries.isEmpty()) {
        Box(modifier = modifier.padding(24.dp), contentAlignment = Alignment.Center) {
            Text(
                tr("Aucune partition trouvée. Créez-en une avec « Nouvelle ».", "No scores found. Create one with “New”."),
                color = palette.muted,
            )
        }
        return
    }
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(entries, key = { it.id }) { entry ->
            val isCurrent = entry.id == selectedId
            val isFav = entry.id in meta.favorites
            val folder = meta.folders[entry.id]
            val title = entry.state.title.ifBlank { tr("Sans titre", "Untitled") }
            val summary = scoreSummary(entry.state)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isCurrent) palette.sageContainer else palette.card)
                    .border(1.dp, if (isCurrent) palette.sage else palette.borderStrong, RoundedCornerShape(12.dp))
                    .clickable(role = Role.Button) { onSelect(entry) }
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(modifier = Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                        Text(
                            text = title,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = listOfNotNull(summary, folder).joinToString(" · "),
                            fontSize = 12.sp,
                            color = palette.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = { onToggleFavorite(entry) }, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = if (isFav) Icons.Default.Star else Icons.Default.StarBorder,
                            contentDescription = if (isFav) tr("Retirer des favoris", "Remove from favorites") else tr("Ajouter aux favoris", "Add to favorites"),
                            tint = if (isFav) palette.amberAccent else palette.muted,
                        )
                    }
                }
                val actionScroll = rememberScrollState()
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalFadeEdge(actionScroll, if (isCurrent) palette.sageContainer else palette.card).horizontalScroll(actionScroll),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    TextButton(onClick = { onOpen(entry) }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(tr("Ouvrir", "Open"), fontSize = 12.sp)
                    }
                    TextButton(onClick = { onOpenPupitre(entry) }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Icon(Icons.Default.MenuBook, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text(tr("Pupitre", "Stand"), fontSize = 12.sp)
                    }
                    IconButton(onClick = { onOpenFolder(entry) }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.Folder, contentDescription = tr("Dossier", "Folder"), modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = { onOpenHistory(entry) }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.History, contentDescription = tr("Historique", "History"), modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = { onDuplicate(entry) }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.ContentCopy, contentDescription = tr("Dupliquer", "Duplicate"), modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = { onDelete(entry) }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.Delete, contentDescription = tr("Mettre à la corbeille", "Move to trash"), tint = palette.warnRed, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun ScoreDetailPane(
    entry: SavedScoreEntry,
    isFavorite: Boolean,
    folder: String?,
    onOpen: () -> Unit,
    onOpenPupitre: () -> Unit,
    onToggleFavorite: () -> Unit,
    onSetFolder: () -> Unit,
    onHistory: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
) {
    val palette = LocalFredonnePalette.current
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = entry.state.title.ifBlank { tr("Sans titre", "Untitled") },
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = palette.ink,
        )
        Text(scoreSummary(entry.state), fontSize = 14.sp, color = palette.muted)
        if (!folder.isNullOrBlank()) {
            Text(trf("Dossier : {0}", "Folder: {0}", folder), fontSize = 13.sp, color = palette.sage)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onOpen,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = palette.sage, contentColor = palette.onSage),
            ) { Text(tr("Ouvrir dans l’éditeur", "Open in editor")) }
            OutlinedButton(
                onClick = onOpenPupitre,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                border = BorderStroke(1.dp, palette.sage),
            ) {
                Icon(Icons.Default.MenuBook, contentDescription = null)
                Spacer(Modifier.size(4.dp))
                Text(tr("Mode pupitre", "Stand mode"))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onToggleFavorite, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(if (isFavorite) tr("Retirer favori", "Unstar") else tr("Favori", "Star"))
            }
            OutlinedButton(onClick = onSetFolder, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(tr("Dossier", "Folder"))
            }
            OutlinedButton(onClick = onHistory, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(tr("Historique", "History"))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onDuplicate, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(tr("Dupliquer", "Duplicate"))
            }
            OutlinedButton(onClick = onDelete, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(tr("Corbeille", "Trash"), color = palette.warnRed)
            }
        }
    }
}

@Composable
private fun SetlistsPane(
    entries: List<SavedScoreEntry>,
    meta: ScoreLibraryMeta,
    onUpdateMeta: (ScoreLibraryMeta) -> Unit,
    onOpenSetlistInPupitre: (ConcertSetlist) -> Unit,
    onNewSetlist: () -> Unit,
) {
    val palette = LocalFredonnePalette.current
    var editing by remember { mutableStateOf<ConcertSetlist?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Button(
                onClick = onNewSetlist,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = palette.sage, contentColor = palette.onSage),
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.size(6.dp))
                Text(tr("Créer une liste de concert", "Create a concert setlist"))
            }
        }
        if (meta.setlists.isEmpty()) {
            item {
                Text(
                    tr("Aucune liste de concert. Regroupez plusieurs morceaux pour les enchaîner au pupitre.", "No setlists yet. Group scores to move seamlessly on stage."),
                    color = palette.muted,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }
        items(meta.setlists, key = { it.id }) { setlist ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.card)
                    .border(1.dp, palette.borderStrong, RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(setlist.name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = palette.ink)
                Text(
                    trf("{0} morceau(x)", "{0} piece(s)", setlist.scoreIds.size),
                    fontSize = 12.sp,
                    color = palette.muted,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = setlist.scoreIds.isNotEmpty(),
                        onClick = { onOpenSetlistInPupitre(setlist) },
                        modifier = Modifier.heightIn(min = 48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.sage, contentColor = palette.onSage),
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(4.dp))
                        Text(tr("Ouvrir au pupitre", "Open on stand"))
                    }
                    OutlinedButton(onClick = { editing = setlist }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(tr("Modifier", "Edit"))
                    }
                    IconButton(
                        onClick = { onUpdateMeta(meta.copy(setlists = meta.setlists.filterNot { it.id == setlist.id })) },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = tr("Supprimer la liste", "Delete setlist"), tint = palette.warnRed)
                    }
                }
            }
        }
    }

    editing?.let { list ->
        val current = meta.setlists.firstOrNull { it.id == list.id } ?: list
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(current.name) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(tr("Ordre de passage", "Order"), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    current.scoreIds.forEachIndexed { idx, sid ->
                        val title = entries.firstOrNull { it.id == sid }?.state?.title?.ifBlank { tr("Sans titre", "Untitled") }
                            ?: tr("Partition supprimée", "Deleted score")
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Text("${idx + 1}. $title", modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            IconButton(
                                enabled = idx > 0,
                                onClick = {
                                    val ids = current.scoreIds.toMutableList()
                                    val tmp = ids[idx - 1]; ids[idx - 1] = ids[idx]; ids[idx] = tmp
                                    onUpdateMeta(meta.copy(setlists = meta.setlists.map { if (it.id == current.id) current.copy(scoreIds = ids) else it }))
                                },
                                modifier = Modifier.size(48.dp),
                            ) { Icon(Icons.Default.ArrowUpward, contentDescription = tr("Monter", "Move up")) }
                            IconButton(
                                enabled = idx + 1 < current.scoreIds.size,
                                onClick = {
                                    val ids = current.scoreIds.toMutableList()
                                    val tmp = ids[idx + 1]; ids[idx + 1] = ids[idx]; ids[idx] = tmp
                                    onUpdateMeta(meta.copy(setlists = meta.setlists.map { if (it.id == current.id) current.copy(scoreIds = ids) else it }))
                                },
                                modifier = Modifier.size(48.dp),
                            ) { Icon(Icons.Default.ArrowDownward, contentDescription = tr("Descendre", "Move down")) }
                            IconButton(
                                onClick = {
                                    val ids = current.scoreIds.filterIndexed { i, _ -> i != idx }
                                    onUpdateMeta(meta.copy(setlists = meta.setlists.map { if (it.id == current.id) current.copy(scoreIds = ids) else it }))
                                },
                                modifier = Modifier.size(48.dp),
                            ) { Icon(Icons.Default.Close, contentDescription = tr("Retirer", "Remove")) }
                        }
                    }
                    HorizontalDivider(color = palette.divider)
                    Text(tr("Ajouter un morceau", "Add a score"), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    entries.filter { it.id !in current.scoreIds }.forEach { candidate ->
                        OutlinedButton(
                            onClick = {
                                val next = current.copy(scoreIds = current.scoreIds + candidate.id)
                                onUpdateMeta(meta.copy(setlists = meta.setlists.map { if (it.id == current.id) next else it }))
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) { Text("+ ${candidate.state.title.ifBlank { tr("Sans titre", "Untitled") }}") }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { editing = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(tr("Terminé", "Done"))
                }
            },
        )
    }
}

@Composable
private fun TrashPane(
    trashed: List<SavedScoreEntry>,
    unreadable: Boolean,
    onRestore: (SavedScoreEntry) -> Unit,
    onDeleteForever: (SavedScoreEntry) -> Unit,
) {
    val palette = LocalFredonnePalette.current
    if (unreadable) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(tr("Corbeille illisible sur cet appareil.", "Trash unreadable on this device."), color = palette.warnAmber)
        }
        return
    }
    if (trashed.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(tr("La corbeille est vide.", "Trash is empty."), color = palette.muted)
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(trashed, key = { it.id }) { entry ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.card)
                    .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(entry.state.title.ifBlank { tr("Sans titre", "Untitled") }, fontWeight = FontWeight.Medium, color = palette.ink)
                    Text(scoreSummary(entry.state), fontSize = 12.sp, color = palette.muted)
                }
                IconButton(onClick = { onRestore(entry) }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.RestoreFromTrash, contentDescription = tr("Restaurer", "Restore"), tint = palette.sage)
                }
                IconButton(onClick = { onDeleteForever(entry) }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Delete, contentDescription = tr("Supprimer définitivement", "Delete forever"), tint = palette.warnRed)
                }
            }
        }
    }
}
