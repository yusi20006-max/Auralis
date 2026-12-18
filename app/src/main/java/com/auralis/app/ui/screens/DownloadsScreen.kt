package com.auralis.app.ui.screens

import com.auralis.app.ui.components.AuralisText
import com.auralis.app.ui.components.featureTourTarget
import com.auralis.app.ui.components.featureTourTarget

import android.provider.Settings
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.auralis.app.data.Episode
import com.auralis.app.data.db.DownloadTaskEntity
import com.auralis.app.data.db.DownloadTaskStatus
import com.auralis.app.data.download.DownloadIdentity
import com.auralis.app.data.download.DownloadStorageSnapshot
import com.auralis.app.ui.format.PersianDateFormatter
import com.auralis.app.ui.format.LocalizedDateFormatter
import com.auralis.app.ui.theme.AuralisColors
import com.auralis.app.ui.theme.AuralisCorners
import com.auralis.app.ui.theme.AuralisSpacing
import com.auralis.app.ui.theme.AuralisTypeScale
import java.util.Locale
import kotlin.math.roundToInt

private enum class DownloadFilter(val label: String) {
    ALL("همه"),
    ACTIVE("در حال دانلود"),
    QUEUED("در صف"),
    PAUSED("متوقف"),
    FAILED("خطادار"),
    COMPLETED("تکمیل‌شده"),
}

private enum class DownloadSort(val label: String) {
    RECENT("جدیدترین"),
    OLDEST("قدیمی‌ترین"),
    LARGEST("حجیم‌ترین"),
}

@Composable
fun DownloadsScreen(
    tasks: List<DownloadTaskEntity>,
    episodes: List<Episode>,
    speeds: Map<DownloadIdentity, Long>,
    isLoading: Boolean,
    isOffline: Boolean,
    storageSnapshot: DownloadStorageSnapshot = DownloadStorageSnapshot(),
    onBack: () -> Unit,
    onPause: (DownloadIdentity) -> Unit,
    onResume: (DownloadIdentity) -> Unit,
    onRetry: (DownloadIdentity) -> Unit,
    onDelete: (DownloadIdentity) -> Unit,
    onPriorityChange: (DownloadIdentity, Int) -> Unit,
    onPlay: (Episode) -> Unit,
    onQueueEpisode: (Episode) -> Unit = {},
    onPlayNextEpisode: (Episode) -> Unit = {},
    onAddToLibrary: (DownloadIdentity) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedFilter by remember { mutableStateOf(DownloadFilter.ALL) }
    var selectedSort by remember { mutableStateOf(DownloadSort.RECENT) }
    var pendingDelete by remember { mutableStateOf<DownloadTaskEntity?>(null) }
    val visibleTasks = remember(tasks, selectedFilter, selectedSort, storageSnapshot) {
        val filtered = tasks.filter { task ->
            when (selectedFilter) {
                DownloadFilter.ALL -> true
                DownloadFilter.ACTIVE -> task.status == DownloadTaskStatus.DOWNLOADING
                DownloadFilter.QUEUED -> task.status == DownloadTaskStatus.QUEUED
                DownloadFilter.PAUSED -> task.status == DownloadTaskStatus.PAUSED ||
                    task.status == DownloadTaskStatus.INTERRUPTED
                DownloadFilter.FAILED -> task.status == DownloadTaskStatus.FAILED
                DownloadFilter.COMPLETED -> task.status == DownloadTaskStatus.COMPLETED
            }
        }
        when (selectedSort) {
            DownloadSort.RECENT -> filtered.sortedByDescending { it.createdAtEpochMs }
            DownloadSort.OLDEST -> filtered.sortedBy { it.createdAtEpochMs }
            DownloadSort.LARGEST -> filtered.sortedWith(
                compareByDescending<DownloadTaskEntity> {
                    storageSnapshot.entries[it.identity()]?.totalBytes ?: 0L
                }.thenByDescending { it.createdAtEpochMs },
            )
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(AuralisColors.BackgroundDeep)
            .padding(horizontal = AuralisSpacing.X4),
        verticalArrangement = Arrangement.spacedBy(AuralisSpacing.X2),
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = AuralisSpacing.X4),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onBack) { AuralisText("بازگشت", color = AuralisColors.TextSecondary) }
                Spacer(modifier = Modifier.weight(1f))
                AuralisText(
                    text = "دانلودها",
                    color = AuralisColors.TextPrimary,
                    fontSize = AuralisTypeScale.TitleMediumMax,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(modifier = Modifier.weight(1f))
                Spacer(modifier = Modifier.width(64.dp))
            }
        }

        if (isOffline) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = AuralisColors.SurfaceElevated),
                    shape = RoundedCornerShape(AuralisCorners.Card),
                ) {
                    AuralisText(
                        text = "اتصال اینترنت در دسترس نیست؛ صف دانلودها حفظ می‌شود و پس از اتصال ادامه خواهد یافت.",
                        color = AuralisColors.TextSecondary,
                        fontSize = AuralisTypeScale.Caption,
                        modifier = Modifier.padding(AuralisSpacing.X3),
                    )
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth().featureTourTarget("downloads_storage"),
                colors = CardDefaults.cardColors(containerColor = AuralisColors.SurfaceElevated),
                shape = RoundedCornerShape(AuralisCorners.Card),
            ) {
                Column(
                    modifier = Modifier.padding(AuralisSpacing.X3),
                    verticalArrangement = Arrangement.spacedBy(AuralisSpacing.Base),
                ) {
                    AuralisText("فضای مصرف‌شده توسط دانلودها", color = AuralisColors.TextSecondary, fontSize = AuralisTypeScale.Caption)
                    AuralisText(formatBytes(storageSnapshot.totalBytes), color = AuralisColors.TextPrimary, fontSize = AuralisTypeScale.TitleMediumMax, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(AuralisSpacing.X3)) {
                        AuralisText("کامل: ${formatBytes(storageSnapshot.completedBytes)}", color = AuralisColors.TextSecondary, fontSize = AuralisTypeScale.Caption)
                        AuralisText("ناقص: ${formatBytes(storageSnapshot.partialBytes)}", color = AuralisColors.TextSecondary, fontSize = AuralisTypeScale.Caption)
                    }
                    if (storageSnapshot.missingCompletedCount > 0) {
                        AuralisText(
                            PersianDateFormatter.run { "${storageSnapshot.missingCompletedCount} رکورد تکمیل‌شده فایل متناظر ندارد.".toPersianDigits() },
                            color = AuralisColors.TextSecondary,
                            fontSize = AuralisTypeScale.Caption,
                        )
                    }
                    if (storageSnapshot.untrackedFileCount > 0) {
                        AuralisText(
                            PersianDateFormatter.run { "${storageSnapshot.untrackedFileCount} فایل ناشناخته (${formatBytes(storageSnapshot.untrackedBytes)}) شناسایی شد؛ برای جلوگیری از حذف اشتباه حفظ شده است.".toPersianDigits() },
                            color = AuralisColors.TextSecondary,
                            fontSize = AuralisTypeScale.Caption,
                        )
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .featureTourTarget("downloads_filter"),
                horizontalArrangement = Arrangement.spacedBy(AuralisSpacing.X2),
            ) {
                DownloadFilter.values().forEach { filter ->
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { selectedFilter = filter },
                        label = { AuralisText(filter.label) },
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .featureTourTarget("downloads_sort"),
                horizontalArrangement = Arrangement.spacedBy(AuralisSpacing.X2),
            ) {
                DownloadSort.values().forEach { sort ->
                    FilterChip(
                        selected = selectedSort == sort,
                        onClick = { selectedSort = sort },
                        label = { AuralisText(sort.label) },
                    )
                }
            }
        }

        when {
            isLoading -> item {
                AuralisText(
                    text = "در حال بارگذاری دانلودها…",
                    color = AuralisColors.TextSecondary,
                    fontSize = AuralisTypeScale.BodyMedium,
                    modifier = Modifier.padding(vertical = AuralisSpacing.X6),
                )
            }
            visibleTasks.isEmpty() -> item {
                AuralisText(
                    text = if (tasks.isEmpty()) "هنوز دانلودی ندارید." else "در این بخش موردی وجود ندارد.",
                    color = AuralisColors.TextSecondary,
                    fontSize = AuralisTypeScale.BodyMedium,
                    modifier = Modifier.padding(vertical = AuralisSpacing.X6),
                )
            }
            else -> items(
                items = visibleTasks,
                key = { task -> task.sourceId + ":" + task.remoteId },
            ) { task ->
                val episode = episodes.firstOrNull {
                    it.sourceId == task.sourceId && it.remoteId == task.remoteId
                }
                DownloadTaskCard(
                    task = task,
                    speedBytesPerSecond = speeds[task.identity()] ?: 0L,
                    isInLibrary = episode?.isInLibrary == true,
                    canPlay = episode != null,
                    onPause = { onPause(task.identity()) },
                    onResume = { onResume(task.identity()) },
                    onRetry = { onRetry(task.identity()) },
                    onDelete = { pendingDelete = task },
                    onPriorityChange = { delta ->
                        onPriorityChange(task.identity(), (task.priority + delta).coerceIn(-100, 100))
                    },
                    onPlay = { episode?.let(onPlay) },
                    onQueue = { episode?.let(onQueueEpisode) },
                    onPlayNext = { episode?.let(onPlayNextEpisode) },
                    onAddToLibrary = { onAddToLibrary(task.identity()) },
                    modifier = Modifier.featureTourTarget("downloads_task"),
                )
            }
        }

        item { Spacer(modifier = Modifier.height(AuralisSpacing.X4)) }
    }

    pendingDelete?.let { task ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { AuralisText(if (task.status == DownloadTaskStatus.COMPLETED) "حذف فایل دانلودشده؟" else "حذف از صف دانلود؟") },
            text = {
                AuralisText("فایل ناقص یا کامل و اطلاعات صف حذف می‌شوند. عضویت این اپیزود در کتابخانه حفظ خواهد شد.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDelete(task.identity())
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
private fun DownloadTaskCard(
    task: DownloadTaskEntity,
    speedBytesPerSecond: Long,
    isInLibrary: Boolean,
    canPlay: Boolean,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onDelete: () -> Unit,
    onPriorityChange: (Int) -> Unit,
    onPlay: () -> Unit,
    onQueue: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToLibrary: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val total = (task.totalBytes ?: task.expectedSizeBytes)?.takeIf { it > 0L }
    val progress = when {
        task.status == DownloadTaskStatus.COMPLETED -> 1f
        total != null -> (task.bytesDownloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
        else -> 0f
    }
    val context = LocalContext.current
    val animationsEnabled = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) > 0f
        }.getOrDefault(true)
    }
    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = if (animationsEnabled) tween(durationMillis = 280) else snap(),
        label = "download-progress",
    )
    val isIndeterminate = task.status == DownloadTaskStatus.DOWNLOADING && total == null
    Card(
        modifier = modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    listOf(
                        AuralisColors.BorderSubtle.copy(alpha = 0.85f),
                        AuralisColors.AccentCyan.copy(alpha = 0.18f),
                    ),
                ),
                shape = RoundedCornerShape(AuralisCorners.Card),
            ),
        colors = CardDefaults.cardColors(containerColor = AuralisColors.Surface.copy(alpha = 0.92f)),
        shape = RoundedCornerShape(AuralisCorners.Card),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AuralisSpacing.X3),
            verticalArrangement = Arrangement.spacedBy(AuralisSpacing.X2),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AuralisSpacing.X3),
            ) {
                if (!task.artworkUri.isNullOrBlank()) {
                    AsyncImage(
                        model = task.artworkUri,
                        contentDescription = "تصویر ${task.podcastName}",
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(AuralisCorners.Card)),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(AuralisCorners.Card))
                            .background(AuralisColors.SurfaceElevated),
                        contentAlignment = Alignment.Center,
                    ) {
                        AuralisText(
                            text = task.podcastName.take(1),
                            color = AuralisColors.TextSecondary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(AuralisSpacing.Base),
                ) {
                    AuralisText(
                        text = task.title,
                        color = AuralisColors.TextPrimary,
                        fontSize = AuralisTypeScale.BodyLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    AuralisText(
                        text = task.podcastName,
                        color = AuralisColors.TextSecondary,
                        fontSize = AuralisTypeScale.Caption,
                    )
                }
            }
            AuralisText(
                text = statusLabel(task),
                color = if (task.status == DownloadTaskStatus.FAILED) AuralisColors.Error else AuralisColors.PrimaryBlue,
                fontSize = AuralisTypeScale.Caption,
                fontWeight = FontWeight.Medium,
            )
            LocalizedDateFormatter.formatDate(task.createdAtEpochMs, LocalConfiguration.current.locales[0])?.let { createdDate ->
                AuralisText(
                    text = "افزوده‌شده: $createdDate",
                    color = AuralisColors.TextTertiary,
                    fontSize = AuralisTypeScale.Caption,
                )
            }
            if (isIndeterminate) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = "پیشرفت نامعین دانلود" },
                    color = AuralisColors.PrimaryBlue,
                    trackColor = AuralisColors.SurfaceElevated,
                )
            } else {
                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = "پیشرفت دانلود" },
                    color = AuralisColors.PrimaryBlue,
                    trackColor = AuralisColors.SurfaceElevated,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AuralisText(
                    text = if (total == null) {
                        "${formatBytes(task.bytesDownloaded)} دریافت‌شده"
                    } else {
                        "${formatBytes(task.bytesDownloaded)} / ${formatBytes(total)}"
                    },
                    color = AuralisColors.TextSecondary,
                    fontSize = AuralisTypeScale.Caption,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(AuralisSpacing.X2)) {
                    if (total != null) {
                        AuralisText(
                            text = PersianDateFormatter.run { "${(progress * 100f).roundToInt()}%".toPersianDigits() },
                            color = AuralisColors.TextSecondary,
                            fontSize = AuralisTypeScale.Caption,
                            fontWeight = FontWeight.Medium,
                        )
                    } else if (isIndeterminate) {
                        AuralisText(
                            text = "حجم کل نامشخص",
                            color = AuralisColors.TextTertiary,
                            fontSize = AuralisTypeScale.Caption,
                        )
                    }
                    if (speedBytesPerSecond > 0L && task.status == DownloadTaskStatus.DOWNLOADING) {
                        AuralisText(
                            text = "${formatBytes(speedBytesPerSecond)}/s",
                            color = AuralisColors.TextTertiary,
                            fontSize = AuralisTypeScale.Caption,
                        )
                    }
                }
            }
            task.errorMessage?.takeIf { it.isNotBlank() }?.let { error ->
                AuralisText(
                    text = error,
                    color = AuralisColors.Error,
                    fontSize = AuralisTypeScale.Caption,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AuralisSpacing.Base),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                when (task.status) {
                    DownloadTaskStatus.QUEUED ->
                        DownloadIconAction("▶", "شروع دانلود", onResume)
                    DownloadTaskStatus.DOWNLOADING ->
                        DownloadIconAction("Ⅱ", "توقف موقت دانلود", onPause, AuralisColors.PrimaryBlue)
                    DownloadTaskStatus.PAUSED, DownloadTaskStatus.INTERRUPTED ->
                        DownloadIconAction("▶", "ادامه دانلود", onResume)
                    DownloadTaskStatus.FAILED ->
                        DownloadIconAction("↻", "تلاش دوباره برای دانلود", onRetry)
                    DownloadTaskStatus.COMPLETED -> {
                        if (canPlay) {
                            DownloadIconAction("▶", "پخش آفلاین", onPlay)
                            DownloadIconAction("≡", "افزودن به انتهای صف پخش", onQueue, AuralisColors.AccentCyan)
                            DownloadIconAction("⏭", "پخش بعدی", onPlayNext, AuralisColors.PrimaryBlue)
                        }
                        if (!isInLibrary) {
                            DownloadIconAction("＋", "افزودن به کتابخانه", onAddToLibrary, AuralisColors.AccentCyan)
                        } else {
                            AuralisText("در کتابخانه", color = AuralisColors.AccentCyan, fontSize = AuralisTypeScale.Caption)
                        }
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                if (task.status != DownloadTaskStatus.COMPLETED) {
                    DownloadIconAction("↑", "افزایش اولویت", { onPriorityChange(1) })
                    DownloadIconAction("↓", "کاهش اولویت", { onPriorityChange(-1) })
                }
                DownloadIconAction(
                    "⌫",
                    if (task.status == DownloadTaskStatus.COMPLETED) "حذف فایل دانلودشده" else "حذف از صف دانلود",
                    onDelete,
                    AuralisColors.Error,
                )
            }
        }
    }
}

@Composable
private fun DownloadIconAction(
    symbol: String,
    description: String,
    onClick: () -> Unit,
    tint: Color = AuralisColors.TextSecondary,
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.semantics { contentDescription = description },
    ) {
        AuralisText(
            text = symbol,
            color = tint,
            fontSize = AuralisTypeScale.TitleMediumMin,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

private fun statusLabel(task: DownloadTaskEntity): String = when (task.status) {
    DownloadTaskStatus.QUEUED -> "در صف"
    DownloadTaskStatus.DOWNLOADING ->
        if (task.bytesDownloaded <= 0L) "در حال اتصال" else "در حال دانلود"
    DownloadTaskStatus.PAUSED -> "متوقف‌شده"
    DownloadTaskStatus.INTERRUPTED -> "قطع‌شده"
    DownloadTaskStatus.FAILED -> "ناموفق"
    DownloadTaskStatus.COMPLETED -> "تکمیل‌شده"
    else -> task.status
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val units = listOf("KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var unit = units.first()
    for (candidate in units) {
        value /= 1024.0
        unit = candidate
        if (value < 1024.0 || candidate == "TB") break
    }
    return String.format(Locale.US, "%.1f %s", value, unit)
}
