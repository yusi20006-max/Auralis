package com.auralis.app.ui.screens

import com.auralis.app.ui.components.AuralisText
import com.auralis.app.ui.components.featureTourTarget

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.auralis.app.data.Episode
import com.auralis.app.data.db.PlaylistEntity
import com.auralis.app.data.db.PlaylistItemEntity
import com.auralis.app.ui.components.AuralisEmptyState
import com.auralis.app.ui.format.PersianDateFormatter
import com.auralis.app.ui.format.LocalizedDateFormatter
import com.auralis.app.ui.theme.AuralisColors
import com.auralis.app.ui.theme.AuralisCorners
import com.auralis.app.ui.theme.AuralisSpacing
import com.auralis.app.ui.theme.AuralisTypeScale

private enum class LibraryFilter {
    All,
    Downloaded,
    LocalFiles,
    Favorites,
}

@Composable
fun LibraryScreen(
    episodes: List<Episode>,
    onEpisodeClick: (Episode) -> Unit,
    onQueueEpisode: (Episode) -> Unit = {},
    onPlayNextEpisode: (Episode) -> Unit = {},
    onEpisodeDelete: (Episode) -> Unit,
    onSetPlayed: (Episode, Boolean) -> Unit = { _, _ -> },
    onImportClick: () -> Unit,
    onImportFolderClick: () -> Unit = {},
    modifier: Modifier = Modifier,
    continueListeningEpisodes: List<Episode> = emptyList(),
    favoriteEpisodes: List<Episode> = emptyList(),
    allEpisodes: List<Episode> = episodes,
    playlists: List<PlaylistEntity> = emptyList(),
    selectedPlaylistId: String? = null,
    selectedPlaylistItems: List<PlaylistItemEntity> = emptyList(),
    onSelectPlaylist: (String?) -> Unit = {},
    onCreatePlaylist: (String) -> Unit = {},
    onDeletePlaylist: (String) -> Unit = {},
    onRenamePlaylist: (String, String) -> Unit = { _, _ -> },
    onAddEpisodeToPlaylist: (String, Episode) -> Unit = { _, _ -> },
    onRemovePlaylistItem: (String, String) -> Unit = { _, _ -> },
    onMovePlaylistItem: (String, String, Int) -> Unit = { _, _, _ -> },
    onPlayPlaylist: (List<PlaylistItemEntity>) -> Unit = {},
    onToggleFavorite: (Episode, Boolean) -> Unit = { _, _ -> },
) {
    var pendingDelete by remember { mutableStateOf<Episode?>(null) }
    var filter by remember { mutableStateOf(LibraryFilter.All) }
    var pendingPlaylistEpisode by remember { mutableStateOf<Episode?>(null) }

    val downloaded = remember(episodes) {
        episodes.filter { it.remoteId != null && it.localUri != null }
    }
    val localOnly = remember(episodes) {
        episodes.filter { it.remoteId == null && it.localUri != null }
    }
    val restWhenAll = remember(episodes, downloaded) {
        val dlIds = downloaded.map { it.id }.toSet()
        episodes.filter { it.id !in dlIds }
    }

    val favorites = remember(episodes, favoriteEpisodes) {
        (favoriteEpisodes + episodes.filter { it.isFavorite }).distinctBy { it.id }.filter { it.isFavorite }
    }
    val isEmpty = when (filter) {
        LibraryFilter.All -> episodes.isEmpty()
        LibraryFilter.Downloaded -> downloaded.isEmpty()
        LibraryFilter.LocalFiles -> localOnly.isEmpty()
        LibraryFilter.Favorites -> favorites.isEmpty()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(AuralisColors.BackgroundDeep)
            .padding(horizontal = AuralisSpacing.X4),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = AuralisSpacing.X4),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AuralisText(
                text = "کتابخانه",
                color = AuralisColors.TextPrimary,
                fontSize = AuralisTypeScale.TitleLargeMax,
                fontWeight = FontWeight.SemiBold,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(AuralisSpacing.X2)) {
                FilledTonalButton(
                    onClick = onImportClick,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = AuralisColors.SurfaceElevated,
                        contentColor = AuralisColors.TextPrimary,
                    ),
                    shape = RoundedCornerShape(AuralisCorners.Button),
                    modifier = Modifier.featureTourTarget("library_import").semantics { contentDescription = "افزودن فایل صوتی از حافظه" },
                ) {
                    AuralisText("افزودن فایل", fontSize = AuralisTypeScale.Caption)
                }
                FilledTonalButton(
                    onClick = onImportFolderClick,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = AuralisColors.SurfaceElevated,
                        contentColor = AuralisColors.TextPrimary,
                    ),
                    shape = RoundedCornerShape(AuralisCorners.Button),
                    modifier = Modifier.semantics { contentDescription = "افزودن پوشه صوتی از حافظه" },
                ) {
                    AuralisText("افزودن پوشه", fontSize = AuralisTypeScale.Caption)
                }
            }
        }

        PlaylistPanel(
            playlists = playlists,
            selectedPlaylistId = selectedPlaylistId,
            selectedItems = selectedPlaylistItems,
            episodes = allEpisodes,
            onSelectPlaylist = onSelectPlaylist,
            onCreatePlaylist = onCreatePlaylist,
            onDeletePlaylist = onDeletePlaylist,
            onRenamePlaylist = onRenamePlaylist,
            onPlayPlaylist = onPlayPlaylist,
            onRemoveItem = onRemovePlaylistItem,
            onMoveItem = onMovePlaylistItem,
        )

        if (continueListeningEpisodes.isNotEmpty()) {
            AuralisText(text = "ادامه شنیدن", color = AuralisColors.TextPrimary, fontSize = AuralisTypeScale.BodyLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = AuralisSpacing.X2))
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = AuralisSpacing.X3), horizontalArrangement = Arrangement.spacedBy(AuralisSpacing.X3)) {
                continueListeningEpisodes.forEach { episode ->
                    val progress = if (episode.durationMs > 0L) (episode.lastPositionMs.toFloat() / episode.durationMs.toFloat()).coerceIn(0f, 1f) else 0f
                    val progressPercent = (progress * 100).toInt().toString()
                    Surface(modifier = Modifier.width(220.dp).featureTourTarget("library_continue").clickable { onEpisodeClick(episode) }.semantics {
                        contentDescription = "ادامه شنیدن " + episode.title
                        stateDescription = if (episode.durationMs > 0L) (progressPercent + " درصد") else "موقعیت ذخیره‌شده"
                    }, color = AuralisColors.Surface, shape = RoundedCornerShape(AuralisCorners.Card)) {
                        Column(modifier = Modifier.padding(AuralisSpacing.X3)) {
                            AuralisText(text = episode.title, color = AuralisColors.TextPrimary, fontSize = AuralisTypeScale.BodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Spacer(modifier = Modifier.height(4.dp))
                            AuralisText(text = episode.podcastName, color = AuralisColors.TextSecondary, fontSize = AuralisTypeScale.Caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(modifier = Modifier.height(AuralisSpacing.X2))
                            Box(modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(4.dp)).background(AuralisColors.SurfaceElevated)) {
                                if (episode.durationMs > 0L) Box(modifier = Modifier.fillMaxWidth(progress).height(4.dp).background(AuralisColors.PrimaryBlue))
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            AuralisText(text = if (episode.durationMs > 0L) PersianDateFormatter.run { "$progressPercent٪ تکمیل‌شده".toPersianDigits() } else "ادامه از موقعیت ذخیره‌شده", color = AuralisColors.TextTertiary, fontSize = AuralisTypeScale.Overline)
                        }
                    }
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .featureTourTarget("library_filters")
                .semantics { contentDescription = "فیلتر کتابخانه" },
            horizontalArrangement = Arrangement.spacedBy(AuralisSpacing.X2),
        ) {
            LibraryFilterChip(
                label = PersianDateFormatter.run { "همه (${episodes.size})".toPersianDigits() },
                selected = filter == LibraryFilter.All,
                onClick = { filter = LibraryFilter.All },
            )
            LibraryFilterChip(
                label = PersianDateFormatter.run { "دانلود شده (${downloaded.size})".toPersianDigits() },
                selected = filter == LibraryFilter.Downloaded,
                onClick = { filter = LibraryFilter.Downloaded },
            )
            LibraryFilterChip(
                label = PersianDateFormatter.run { "علاقه‌مندی‌ها (" + favorites.size + ")" .toPersianDigits() },
                selected = filter == LibraryFilter.Favorites,
                onClick = { filter = LibraryFilter.Favorites },
            )
            LibraryFilterChip(
                label = PersianDateFormatter.run { "محلی (${localOnly.size})".toPersianDigits() },
                selected = filter == LibraryFilter.LocalFiles,
                onClick = { filter = LibraryFilter.LocalFiles },
            )
        }

        Spacer(modifier = Modifier.height(AuralisSpacing.X3))

        if (isEmpty) {
            val (title, subtitle, action) = when (filter) {
                LibraryFilter.Downloaded -> Triple(
                    "هنوز دانلود خصوصی ندارید",
                    "از بخش کشف یک اپیزود را با «دانلود خصوصی» ذخیره کنید. فایل در مدیریت فایل گوشی دیده نمی‌شود.",
                    null,
                )
                LibraryFilter.LocalFiles -> Triple(
                    "فایل محلی نیست",
                    "از حافظه گوشی فایل یا پوشه صوتی اضافه کنید.",
                    "افزودن فایل صوتی",
                )
                LibraryFilter.Favorites -> Triple(
                    "هنوز قسمتی را نشان نکرده‌اید",
                    "با انتخاب ستاره کنار هر قسمت، آن را به علاقه‌مندی‌ها اضافه کنید.",
                    null,
                )
                LibraryFilter.All -> Triple(
                    "هنوز چیزی ذخیره نکرده‌اید",
                    "فایل محلی اضافه کنید یا از کشف دانلود خصوصی بگیرید.",
                    "افزودن فایل صوتی",
                )
            }
            AuralisEmptyState(
                title = title,
                subtitle = subtitle,
                actionLabel = action,
                onAction = if (action != null) onImportClick else null,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(AuralisSpacing.X3),
                contentPadding = PaddingValues(bottom = 100.dp),
            ) {
                when (filter) {
                    LibraryFilter.Downloaded -> {
                        items(downloaded, key = { it.id }) { episode ->
                            EpisodeListItem(
                                episode = episode,
                                badge = "آفلاین",
                                onClick = { onEpisodeClick(episode) },
                                onQueueClick = { onQueueEpisode(episode) },
                                onPlayNextClick = { onPlayNextEpisode(episode) },
                                onSetPlayed = { onSetPlayed(episode, !episode.isPlayed) },
                                onToggleFavorite = { onToggleFavorite(episode, !episode.isFavorite) },
                                onAddToPlaylist = { pendingPlaylistEpisode = episode },
                                onLongClick = { pendingDelete = episode },
                            )
                        }
                    }
                    LibraryFilter.LocalFiles -> {
                        items(localOnly, key = { it.id }) { episode ->
                            EpisodeListItem(
                                episode = episode,
                                badge = null,
                                onClick = { onEpisodeClick(episode) },
                                onQueueClick = { onQueueEpisode(episode) },
                                onPlayNextClick = { onPlayNextEpisode(episode) },
                                onSetPlayed = { onSetPlayed(episode, !episode.isPlayed) },
                                onToggleFavorite = { onToggleFavorite(episode, !episode.isFavorite) },
                                onAddToPlaylist = { pendingPlaylistEpisode = episode },
                                onLongClick = { pendingDelete = episode },
                            )
                        }
                    }
                    LibraryFilter.Favorites -> {
                        items(favorites, key = { it.id }) { episode ->
                            EpisodeListItem(
                                episode = episode,
                                badge = "علاقه‌مندی",
                                onClick = { onEpisodeClick(episode) },
                                onQueueClick = { onQueueEpisode(episode) },
                                onPlayNextClick = { onPlayNextEpisode(episode) },
                                onSetPlayed = { onSetPlayed(episode, !episode.isPlayed) },
                                onToggleFavorite = { onToggleFavorite(episode, !episode.isFavorite) },
                                onAddToPlaylist = { pendingPlaylistEpisode = episode },
                                onLongClick = { pendingDelete = episode },
                            )
                        }
                    }
                    LibraryFilter.All -> {
                        if (downloaded.isNotEmpty()) {
                            item {
                                AuralisText(
                                    text = "دانلود شده‌ها",
                                    color = AuralisColors.TextSecondary,
                                    fontSize = AuralisTypeScale.Caption,
                                    modifier = Modifier.padding(vertical = AuralisSpacing.X2),
                                )
                            }
                            items(downloaded, key = { "dl-${it.id}" }) { episode ->
                                EpisodeListItem(
                                    episode = episode,
                                    badge = "آفلاین",
                                    onClick = { onEpisodeClick(episode) },
                                onQueueClick = { onQueueEpisode(episode) },
                                onPlayNextClick = { onPlayNextEpisode(episode) },
                                onSetPlayed = { onSetPlayed(episode, !episode.isPlayed) },
                                    onToggleFavorite = { onToggleFavorite(episode, !episode.isFavorite) },
                                    onAddToPlaylist = { pendingPlaylistEpisode = episode },
                                    onLongClick = { pendingDelete = episode },
                                )
                            }
                        }
                        if (restWhenAll.isNotEmpty()) {
                            item {
                                AuralisText(
                                    text = "سایر",
                                    color = AuralisColors.TextSecondary,
                                    fontSize = AuralisTypeScale.Caption,
                                    modifier = Modifier.padding(vertical = AuralisSpacing.X2),
                                )
                            }
                            items(restWhenAll, key = { "rest-${it.id}" }) { episode ->
                                EpisodeListItem(
                                    episode = episode,
                                    badge = null,
                                    onClick = { onEpisodeClick(episode) },
                                onQueueClick = { onQueueEpisode(episode) },
                                onPlayNextClick = { onPlayNextEpisode(episode) },
                                onSetPlayed = { onSetPlayed(episode, !episode.isPlayed) },
                                    onToggleFavorite = { onToggleFavorite(episode, !episode.isFavorite) },
                                    onAddToPlaylist = { pendingPlaylistEpisode = episode },
                                    onLongClick = { pendingDelete = episode },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val playlistEpisode = pendingPlaylistEpisode
    if (playlistEpisode != null) {
        AlertDialog(
            onDismissRequest = { pendingPlaylistEpisode = null },
            title = { AuralisText("افزودن به فهرست پخش") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(AuralisSpacing.X1)) {
                    if (playlists.isEmpty()) {
                        AuralisText("ابتدا از بخش فهرست‌های پخش، یک فهرست بسازید.")
                    } else {
                        playlists.forEach { playlist ->
                            TextButton(onClick = {
                                onAddEpisodeToPlaylist(playlist.id, playlistEpisode)
                                pendingPlaylistEpisode = null
                            }) { AuralisText(playlist.name) }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { pendingPlaylistEpisode = null }) { AuralisText("بستن") }
            },
        )
    }

    val target = pendingDelete
    if (target != null) {
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { AuralisText("حذف از کتابخانه؟") },
            text = {
                AuralisText("عضویت «${target.title}» حذف می‌شود. فایل دانلود خصوصی در صورت وجود پاک نمی‌شود.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onEpisodeDelete(target)
                        pendingDelete = null
                    },
                ) { AuralisText("حذف") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { AuralisText("انصراف") }
            },
        )
    }
}

@Composable
private fun LibraryFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { AuralisText(label) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = AuralisColors.PrimaryBlue,
            selectedLabelColor = AuralisColors.TextPrimary,
            containerColor = AuralisColors.Surface,
            labelColor = AuralisColors.TextSecondary,
        ),
        shape = RoundedCornerShape(AuralisCorners.Button),
        modifier = Modifier.semantics {
            stateDescription = if (selected) "انتخاب‌شده" else "انتخاب‌نشده"
        },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EpisodeListItem(
    episode: Episode,
    badge: String?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onQueueClick: () -> Unit,
    onPlayNextClick: () -> Unit,
    onSetPlayed: () -> Unit,
    onToggleFavorite: () -> Unit = {},
    onAddToPlaylist: () -> Unit = {},
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .semantics {
                contentDescription = buildString {
                    append(episode.title)
                    if (badge != null) {
                        append(". ")
                        append(badge)
                    }
                    append(". نگه داشتن برای حذف")
                }
                if (badge != null) {
                    stateDescription = badge
                }
            },
        color = AuralisColors.Surface,
        shape = RoundedCornerShape(AuralisCorners.Card),
    ) {
        Row(
            modifier = Modifier.padding(AuralisSpacing.X4),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AuralisSpacing.X3),
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(AuralisCorners.Artwork))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(AuralisColors.PrimaryBlue, AuralisColors.PrimaryViolet),
                        ),
                    )
                    .semantics { contentDescription = "جلد ${episode.title}" },
                contentAlignment = Alignment.Center,
            ) {
                AuralisText(
                    text = episode.title.trim().take(1).ifBlank { "A" },
                    color = AuralisColors.TextPrimary,
                    fontWeight = FontWeight.Bold,
                )
                val art = episode.artworkUri
                if (art != null) {
                    AsyncImage(
                        model = art,
                        contentDescription = "تصویر جلد ${episode.title}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                AuralisText(
                    text = episode.title,
                    color = AuralisColors.TextPrimary,
                    fontSize = AuralisTypeScale.BodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AuralisText(
                        text = episode.podcastName,
                        color = AuralisColors.TextSecondary,
                        fontSize = AuralisTypeScale.Caption,
                    )
                    if (episode.isAiGenerated) {
                        AuralisText(
                            text = "AI",
                            color = AuralisColors.AccentCyan,
                            fontSize = AuralisTypeScale.Caption,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    if (badge != null) {
                        AuralisText(
                            text = badge,
                            color = AuralisColors.PrimaryBlue,
                            fontSize = AuralisTypeScale.Caption,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
                episode.lastPlayedAt?.let { lastPlayedAt ->
                    LocalizedDateFormatter.formatDate(lastPlayedAt, LocalConfiguration.current.locales[0])?.let { playedDate ->
                        AuralisText(
                            text = "آخرین پخش: $playedDate",
                            color = AuralisColors.TextTertiary,
                            fontSize = AuralisTypeScale.Overline,
                        )
                    }
                }
                AuralisText(
                    text = "نگه داشتن برای حذف",
                    color = AuralisColors.TextTertiary,
                    fontSize = AuralisTypeScale.Overline,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                TextButton(
                    onClick = onQueueClick,
                    modifier = Modifier.semantics { contentDescription = "افزودن ${episode.title} به انتهای صف پخش" },
                ) { AuralisText("صف +", color = AuralisColors.AccentCyan, fontSize = AuralisTypeScale.Caption) }
                TextButton(
                    onClick = onPlayNextClick,
                    modifier = Modifier.semantics { contentDescription = "پخش بعدی ${episode.title}" },
                ) { AuralisText("بعدی", color = AuralisColors.PrimaryBlue, fontSize = AuralisTypeScale.Caption) }
                TextButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier.semantics {
                        contentDescription = if (episode.isFavorite) "حذف از علاقه‌مندی‌ها: ${episode.title}" else "افزودن به علاقه‌مندی‌ها: ${episode.title}"
                    },
                ) { AuralisText(if (episode.isFavorite) "★" else "☆", color = AuralisColors.AccentCyan, fontSize = AuralisTypeScale.Caption) }
                TextButton(
                    onClick = onAddToPlaylist,
                    modifier = Modifier.semantics { contentDescription = "افزودن به فهرست پخش: ${episode.title}" },
                ) { AuralisText("فهرست +", color = AuralisColors.AccentCyan, fontSize = AuralisTypeScale.Caption) }
                TextButton(
                    onClick = onSetPlayed,
                    modifier = Modifier.semantics {
                        contentDescription = if (episode.isPlayed) "علامت‌گذاری ${episode.title} به‌عنوان شنیده‌نشده" else "علامت‌گذاری ${episode.title} به‌عنوان شنیده‌شده"
                    },
                ) {
                    AuralisText(if (episode.isPlayed) "شنیده‌شده" else "شنیده‌نشده", color = AuralisColors.AccentCyan, fontSize = AuralisTypeScale.Caption)
                }
            }
        }
    }
}
