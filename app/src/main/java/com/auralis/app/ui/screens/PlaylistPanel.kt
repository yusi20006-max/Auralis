package com.auralis.app.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.auralis.app.data.Episode
import com.auralis.app.data.db.PlaylistEntity
import com.auralis.app.data.db.PlaylistItemEntity
import com.auralis.app.ui.components.AuralisText
import com.auralis.app.ui.theme.AuralisColors
import com.auralis.app.ui.theme.AuralisCorners
import com.auralis.app.ui.theme.AuralisSpacing
import com.auralis.app.ui.theme.AuralisTypeScale

@Composable
fun PlaylistPanel(
    playlists: List<PlaylistEntity>,
    selectedPlaylistId: String?,
    selectedItems: List<PlaylistItemEntity>,
    episodes: List<Episode>,
    onSelectPlaylist: (String?) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onRenamePlaylist: (String, String) -> Unit,
    onPlayPlaylist: (List<PlaylistItemEntity>) -> Unit,
    onRemoveItem: (String, String) -> Unit,
    onMoveItem: (String, String, Int) -> Unit,
) {
    val selected = playlists.firstOrNull { it.id == selectedPlaylistId }
    var showCreate by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var showDelete by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }
    var renameValue by remember(selected?.id) { mutableStateOf(selected?.name.orEmpty()) }

    Column(
        modifier = Modifier.fillMaxWidth().padding(bottom = AuralisSpacing.X3),
        verticalArrangement = Arrangement.spacedBy(AuralisSpacing.X2),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AuralisText(
                text = "فهرست‌های پخش",
                color = AuralisColors.TextPrimary,
                fontSize = AuralisTypeScale.BodyLarge,
            )
            TextButton(onClick = { showCreate = true }) { AuralisText("فهرست جدید +") }
        }
        if (playlists.isEmpty()) {
            AuralisText(
                text = "فهرست شخصی بسازید و قسمت‌ها را به ترتیب دلخواه بچینید.",
                color = AuralisColors.TextSecondary,
                fontSize = AuralisTypeScale.Caption,
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(AuralisSpacing.X2),
            ) {
                playlists.forEach { playlist ->
                    FilterChip(
                        selected = playlist.id == selectedPlaylistId,
                        onClick = { onSelectPlaylist(playlist.id) },
                        label = { AuralisText(playlist.name) },
                    )
                }
            }
        }
        if (selected != null) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = AuralisColors.Surface,
                shape = RoundedCornerShape(AuralisCorners.Card),
            ) {
                Column(modifier = Modifier.padding(AuralisSpacing.X3)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            AuralisText(selected.name, color = AuralisColors.TextPrimary)
                            AuralisText(
                                text = selectedItems.size.toString() + " قسمت",
                                color = AuralisColors.TextSecondary,
                                fontSize = AuralisTypeScale.Caption,
                            )
                        }
                        TextButton(
                            enabled = selectedItems.isNotEmpty(),
                            onClick = { onPlayPlaylist(selectedItems) },
                        ) { AuralisText("پخش فهرست") }
                        TextButton(onClick = { showRename = true }) { AuralisText("تغییر نام") }
                        TextButton(onClick = { showDelete = true }) { AuralisText("حذف") }
                    }
                    if (selectedItems.isEmpty()) {
                        AuralisText(
                            text = "این فهرست خالی است. از بخش کتابخانه قسمت اضافه کنید.",
                            color = AuralisColors.TextSecondary,
                            fontSize = AuralisTypeScale.Caption,
                        )
                    } else {
                        selectedItems.forEachIndexed { index, item ->
                            val liveEpisode = episodes.firstOrNull { it.id == item.episodeId }
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = AuralisSpacing.X2),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(AuralisSpacing.X2),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    AuralisText(
                                        item.titleSnapshot,
                                        color = AuralisColors.TextPrimary,
                                        fontSize = AuralisTypeScale.BodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    AuralisText(
                                        text = if (liveEpisode == null) "منبع قسمت در دسترس نیست" else item.podcastNameSnapshot,
                                        color = if (liveEpisode == null) AuralisColors.Error else AuralisColors.TextSecondary,
                                        fontSize = AuralisTypeScale.Overline,
                                    )
                                }
                                TextButton(
                                    enabled = index > 0,
                                    onClick = { onMoveItem(selected.id, item.episodeId, -1) },
                                ) { AuralisText("بالا") }
                                TextButton(
                                    enabled = index < selectedItems.lastIndex,
                                    onClick = { onMoveItem(selected.id, item.episodeId, 1) },
                                ) { AuralisText("پایین") }
                                TextButton(onClick = { onRemoveItem(selected.id, item.episodeId) }) {
                                    AuralisText("حذف")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreate) {
        AlertDialog(
            onDismissRequest = { showCreate = false; name = "" },
            title = { AuralisText("فهرست پخش جدید") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(80) },
                    singleLine = true,
                    label = { AuralisText("نام فهرست") },
                )
            },
            confirmButton = {
                TextButton(
                    enabled = name.isNotBlank(),
                    onClick = {
                        onCreatePlaylist(name.trim())
                        showCreate = false
                        name = ""
                    },
                ) { AuralisText("ایجاد") }
            },
            dismissButton = {
                TextButton(onClick = { showCreate = false; name = "" }) { AuralisText("انصراف") }
            },
        )
    }

    if (showRename && selected != null) {
        AlertDialog(
            onDismissRequest = { showRename = false },
            title = { AuralisText("تغییر نام فهرست") },
            text = {
                OutlinedTextField(
                    value = renameValue,
                    onValueChange = { renameValue = it.take(80) },
                    singleLine = true,
                    label = { AuralisText("نام فهرست") },
                )
            },
            confirmButton = {
                TextButton(enabled = renameValue.isNotBlank(), onClick = {
                    onRenamePlaylist(selected.id, renameValue.trim())
                    showRename = false
                }) { AuralisText("ذخیره") }
            },
            dismissButton = { TextButton(onClick = { showRename = false }) { AuralisText("انصراف") } },
        )
    }
    if (showDelete && selected != null) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { AuralisText("حذف فهرست پخش؟") },
            text = {
                AuralisText("فقط فهرست و ترتیب آیتم‌های آن حذف می‌شود. فایل‌های صوتی و قسمت‌ها باقی می‌مانند.")
            },
            confirmButton = {
                TextButton(onClick = {
                    onDeletePlaylist(selected.id)
                    onSelectPlaylist(null)
                    showDelete = false
                }) { AuralisText("حذف فهرست") }
            },
            dismissButton = {
                TextButton(onClick = { showDelete = false }) { AuralisText("انصراف") }
            },
        )
    }
}
