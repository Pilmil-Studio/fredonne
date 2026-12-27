package fr.fredonne.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun LyricsInputBar(
    state: EditorState,
    onCommitLyric: (String?) -> Unit,
    onToggleBreath: () -> Unit,
    onPrevNote: () -> Unit,
    onNextNote: () -> Unit,
    onSwitchToNotes: () -> Unit,
    onFieldFocusChange: (Boolean) -> Unit,
    compact: Boolean,
    singleRow: Boolean,
) {
    val palette = LocalFredonnePalette.current
    val note = state.noteBeforeCursor
    var draft by remember(state.cursorMeasure, state.cursorEventIndex, note?.lyric) {
        mutableStateOf(note?.lyric.orEmpty())
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = palette.card,
        border = BorderStroke(1.dp, palette.borderStrong),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = if (compact) 4.dp else 10.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 8.dp),
        ) {
            val noteLabel = if (note != null) {
                trf("{0} · mes. {1}", "{0} · bar {1}", pitchDisplayName(note.pitch), state.cursorMeasure + 1)
            } else {
                tr("Aucune note sélectionnée", "No note selected")
            }
            val actions: @Composable () -> Unit = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (note != null) {
                        FilterChip(
                            selected = note.breathMark,
                            onClick = {
                                onCommitLyric(draft)
                                onToggleBreath()
                            },
                            label = { Text(tr("Resp. (')", "Breath (')"), fontSize = 12.sp) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                    TextButton(
                        onClick = {
                            if (note != null) onCommitLyric(draft)
                            onSwitchToNotes()
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                    ) {
                        Text(tr("Clavier", "Keyboard"), fontSize = 12.sp, color = palette.sage)
                    }
                }
            }
            if (!singleRow) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(noteLabel, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = palette.sage)
                    actions()
                }
            }

            if (note != null) {
                DisposableEffect(Unit) { onDispose { onFieldFocusChange(false) } }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    IconButton(
                        onClick = {
                            onCommitLyric(draft)
                            onPrevNote()
                        },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = tr("Note précédente", "Previous note"))
                    }
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { incoming ->
                            when {
                                incoming.endsWith(" ") -> {
                                    val committed = incoming.dropLast(1).trim()
                                    draft = committed
                                    onCommitLyric(committed)
                                    onNextNote()
                                }
                                incoming.endsWith("-") && incoming.length > draft.length -> {
                                    val committed = incoming.trim()
                                    draft = committed
                                    onCommitLyric(committed)
                                    onNextNote()
                                }
                                else -> draft = incoming
                            }
                        },
                        label = { Text(if (singleRow) noteLabel else tr("Syllabe (espace ou - pour avancer)", "Syllable (space or - to advance)")) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        keyboardActions = KeyboardActions(
                            onNext = {
                                onCommitLyric(draft)
                                onNextNote()
                            },
                            onDone = {
                                onCommitLyric(draft)
                                onNextNote()
                            },
                        ),
                        modifier = Modifier.weight(1f).onFocusChanged { onFieldFocusChange(it.isFocused) },
                    )
                    IconButton(
                        onClick = {
                            onCommitLyric(draft)
                            onNextNote()
                        },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = tr("Note suivante", "Next note"))
                    }
                    if (singleRow) actions()
                }
            } else {
                Text(
                    tr("Ajoutez d'abord des notes en mode Notes, ou touchez une note sur la portée.", "First add notes in Notes mode, or tap a note on the staff."),
                    fontSize = 13.sp,
                    color = palette.muted,
                )
            }
        }
    }
}
