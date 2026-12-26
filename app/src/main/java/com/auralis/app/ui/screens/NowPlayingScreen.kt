package com.auralis.app.ui.screens

import com.auralis.app.ui.components.AuralisText
import com.auralis.app.ui.components.featureTourTarget
import com.auralis.app.ui.components.featureTourTarget

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.auralis.app.data.AudioChapter
import com.auralis.app.data.Episode
import com.auralis.app.data.db.EpisodeBookmarkEntity
import com.auralis.app.data.db.EpisodeTranscriptWithLines
import com.auralis.app.playback.SleepTimerState
import com.auralis.app.playback.SleepTimerDurationInput
import com.auralis.app.playback.ChapterSleepBoundary
import com.auralis.app.ui.components.AuralisWaveform
import com.auralis.app.ui.format.PersianDateFormatter
import com.auralis.app.ui.format.localizedEpisodeCount
import com.auralis.app.ui.format.localizedChapterListCount
import com.auralis.app.ui.format.localizedQueueTitleCount
import com.auralis.app.ui.format.localizedQueuedEpisodeCount
import com.auralis.app.ui.format.localizedAutoDeleteCandidateCount
import com.auralis.app.ui.theme.AuralisColors
import com.auralis.app.ui.theme.AuralisCorners
import com.auralis.app.ui.theme.AuralisSpacing
import com.auralis.app.ui.theme.AuralisTypeScale

private val SPEED_PRESETS = listOf(0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)

@Composable
fun NowPlayingScreen(
    episode: Episode?,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    playbackSpeed: Float,
    onSpeedChange: (Float) -> Unit,
    seekBackSeconds: Int = 15,
    seekForwardSeconds: Int = 15,
    skipSilenceEnabled: Boolean,
    onSkipSilenceChange: (Boolean) -> Unit,
    sleepTimerState: SleepTimerState = SleepTimerState.OFF,
    sleepTimerNowEpochMs: Long = System.currentTimeMillis(),
    onSleepTimerDuration: (Long) -> Unit = {},
    onSleepTimerEndOfEpisode: () -> Unit = {},
    onSleepTimerEndOfChapter: () -> Unit = {},
    onSleepTimerCancel: () -> Unit = {},
    onSleepTimerExtend: () -> Unit = {},
    onPlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onClose: () -> Unit,
    onSetPlayed: (Boolean) -> Unit = {},
    bookmarks: List<EpisodeBookmarkEntity> = emptyList(),
    availableBookmarkEpisodeIds: Set<String> = emptySet(),
    onJumpBookmark: (EpisodeBookmarkEntity) -> Unit = {},
    onAddBookmark: (String?) -> Unit = {},
    onRenameBookmark: (String, String?) -> Unit = { _, _ -> },
    onDeleteBookmark: (String) -> Unit = {},
    upcomingEpisodes: List<Episode> = emptyList(),
    onQueueRemove: (Int) -> Unit = {},
    onQueueMove: (Int, Int) -> Unit = { _, _ -> },
    onQueuePlay: (Int) -> Unit = {},
    artworkData: ByteArray? = null,
    chapters: List<AudioChapter> = emptyList(),
    transcript: EpisodeTranscriptWithLines? = null,
    onSaveTranscript: (String, String, String, Boolean) -> Unit = { _, _, _, _ -> },
    modifier: Modifier = Modifier,
) {
    var showQueueDialog by remember { mutableStateOf(false) }
    var showChapters by remember { mutableStateOf(false) }
    var showSleepTimerDialog by remember { mutableStateOf(false) }
    var customSleepMinutes by remember { mutableStateOf("") }
    var customSleepTimerError by remember { mutableStateOf(false) }
    var showBookmarksDialog by remember { mutableStateOf(false) }
    var showAddBookmarkDialog by remember { mutableStateOf(false) }
    var editingBookmark by remember { mutableStateOf<EpisodeBookmarkEntity?>(null) }
    var bookmarkTitle by remember { mutableStateOf("") }
    var showTranscriptDialog by remember { mutableStateOf(false) }
    var showTranscriptEditor by remember { mutableStateOf(false) }
    var transcriptDraft by remember { mutableStateOf("") }
    var transcriptSource by remember { mutableStateOf("") }
    var transcriptLanguage by remember { mutableStateOf("fa") }
    var transcriptVerified by remember { mutableStateOf(false) }
    val canAddBookmark = durationMs > 0L && positionMs >= 0L && positionMs < durationMs
    val title = episode?.title?.takeIf { it.isNotBlank() } ?: "بدون عنوان"
    val progress = if (durationMs > 0) positionMs.toFloat() / durationMs else 0f
    val currentChapterIndex = chapters.indexOfLast { it.startMs <= positionMs }
    val chapterTimerDurationMs = durationMs.takeIf { it > 0L } ?: episode?.durationMs ?: 0L
    val canSleepAtChapterEnd = ChapterSleepBoundary.next(chapters, positionMs, chapterTimerDurationMs) != null

    if (showQueueDialog) {
        FullScreenPlaybackQueue(
            currentEpisode = episode,
            currentArtworkData = artworkData,
            upcomingEpisodes = upcomingEpisodes,
            onClose = { showQueueDialog = false },
            onPlay = { index ->
                showQueueDialog = false
                onQueuePlay(index)
            },
            onRemove = onQueueRemove,
            onMove = onQueueMove,
        )
        return
    }

    if (showSleepTimerDialog) {
        AlertDialog(
            onDismissRequest = { showSleepTimerDialog = false },
            title = { AuralisText("تایمر خواب", color = AuralisColors.TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    AuralisText(
                        "مدت‌دار حتی هنگام مکث ادامه دارد؛ پس از توقف تایمر، پخش خودکار از سر گرفته نمی‌شود.",
                        color = AuralisColors.TextSecondary,
                    )
                    listOf(15L, 30L, 45L, 60L).forEach { minutes ->
                        TextButton(
                            onClick = {
                                showSleepTimerDialog = false
                                onSleepTimerDuration(minutes * 60_000L)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            AuralisText(PersianDateFormatter.run { "$minutes دقیقه".toPersianDigits() })
                        }
                    }
                    OutlinedTextField(
                        value = customSleepMinutes,
                        onValueChange = {
                            customSleepMinutes = it
                            customSleepTimerError = false
                        },
                        modifier = Modifier.fillMaxWidth().testTag("customSleepTimerInput"),
                        label = { Text("مدت دلخواه (دقیقه)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        isError = customSleepTimerError,
                        supportingText = if (customSleepTimerError) {
                            { Text("عدد صحیح بین ۱ تا ۱۴۴۰ دقیقه وارد کنید.") }
                        } else {
                            null
                        },
                    )
                    TextButton(
                        onClick = {
                            val durationMs = SleepTimerDurationInput.toDurationMs(customSleepMinutes)
                            if (durationMs == null) {
                                customSleepTimerError = true
                            } else {
                                showSleepTimerDialog = false
                                customSleepTimerError = false
                                onSleepTimerDuration(durationMs)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        AuralisText("شروع تایمر دلخواه")
                    }
                    TextButton(
                        onClick = {
                            showSleepTimerDialog = false
                            onSleepTimerEndOfEpisode()
                        },
                        enabled = episode != null,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        AuralisText("در پایان این قسمت")
                    }
                    TextButton(
                        onClick = {
                            showSleepTimerDialog = false
                            onSleepTimerEndOfChapter()
                        },
                        enabled = canSleepAtChapterEnd,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        AuralisText("در پایان فصل جاری")
                    }
                    if (!canSleepAtChapterEnd) {
                        AuralisText(
                            "برای این قسمت فصل‌بندی معتبر یا مرز فصل بعدی در دسترس نیست.",
                            color = AuralisColors.TextTertiary,
                            fontSize = AuralisTypeScale.Caption,
                        )
                    }
                    if (sleepTimerState.mode == SleepTimerState.Mode.DURATION) {
                        TextButton(
                            onClick = {
                                showSleepTimerDialog = false
                                onSleepTimerExtend()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            AuralisText("تمدید ۵ دقیقه")
                        }
                    }
                    if (sleepTimerState.mode != SleepTimerState.Mode.OFF) {
                        TextButton(
                            onClick = {
                                showSleepTimerDialog = false
                                onSleepTimerCancel()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            AuralisText("لغو تایمر", color = AuralisColors.Error)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSleepTimerDialog = false }) {
                    AuralisText("بستن", color = AuralisColors.TextSecondary)
                }
            },
        )
    }

    if (showTranscriptDialog) {
        AlertDialog(
            onDismissRequest = { showTranscriptDialog = false },
            title = { AuralisText("متن پیاده‌سازی‌شده", color = AuralisColors.TextPrimary) },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(AuralisSpacing.X2),
                ) {
                    val document = transcript?.transcript
                    if (document == null) {
                        AuralisText("برای این قسمت هنوز متنی ثبت نشده است.", color = AuralisColors.TextSecondary)
                    } else {
                        AuralisText(
                            "${document.source} • ${document.language} • نسخه ${document.formatVersion}",
                            color = AuralisColors.TextTertiary,
                            fontSize = AuralisTypeScale.Caption,
                        )
                        AuralisText(
                            if (document.isVerified) "تأییدشده توسط مالک/ناشر" else "تأییدنشده",
                            color = if (document.isVerified) AuralisColors.AccentCyan else AuralisColors.TextTertiary,
                            fontSize = AuralisTypeScale.Caption,
                        )
                        transcript?.lines.orEmpty().forEach { line ->
                            val active = line.startMs != null &&
                                positionMs >= line.startMs &&
                                (line.endMs == null || positionMs < line.endMs)
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(if (line.startMs != null) Modifier.clickable { onSeek(line.startMs) } else Modifier),
                                color = if (active) AuralisColors.SurfaceElevated else AuralisColors.BackgroundDeep,
                                shape = RoundedCornerShape(AuralisCorners.Small),
                            ) {
                                Column(modifier = Modifier.padding(AuralisSpacing.X2)) {
                                    if (line.startMs != null) {
                                        AuralisText(formatTime(line.startMs), color = AuralisColors.AccentCyan, fontSize = AuralisTypeScale.Caption)
                                    }
                                    AuralisText(
                                        line.text,
                                        color = if (active) AuralisColors.TextPrimary else AuralisColors.TextSecondary,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    transcriptDraft = transcript?.lines.orEmpty().joinToString("\n") { line ->
                        line.startMs?.let { "[${formatTimeLrc(it)}]${line.text}" } ?: line.text
                    }
                    transcriptSource = transcript?.transcript?.source.orEmpty()
                    transcriptLanguage = transcript?.transcript?.language ?: "fa"
                    transcriptVerified = transcript?.transcript?.isVerified ?: false
                    showTranscriptDialog = false
                    showTranscriptEditor = true
                }) { AuralisText(if (transcript == null) "افزودن متن" else "ویرایش متن") }
            },
            dismissButton = {
                TextButton(onClick = { showTranscriptDialog = false }) { AuralisText("بستن") }
            },
        )
    }

    if (showTranscriptEditor) {
        AlertDialog(
            onDismissRequest = { showTranscriptEditor = false },
            title = { AuralisText("ثبت متن", color = AuralisColors.TextPrimary) },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(AuralisSpacing.X2),
                ) {
                    OutlinedTextField(value = transcriptSource, onValueChange = { transcriptSource = it }, label = { Text("منبع (مالک یا ناشر)") }, singleLine = true)
                    OutlinedTextField(value = transcriptLanguage, onValueChange = { transcriptLanguage = it }, label = { Text("زبان (مثلاً fa یا en)") }, singleLine = true)
                    OutlinedTextField(
                        value = transcriptDraft,
                        onValueChange = { transcriptDraft = it },
                        label = { Text("متن یا خطوط زمان‌دار [mm:ss.xx]") },
                        minLines = 5,
                        maxLines = 10,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            AuralisText("تأیید مالک/ناشر", color = AuralisColors.TextPrimary)
                            AuralisText("فقط در صورت تأیید واقعی فعال شود.", color = AuralisColors.TextTertiary, fontSize = AuralisTypeScale.Caption)
                        }
                        Switch(checked = transcriptVerified, onCheckedChange = { transcriptVerified = it })
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onSaveTranscript(transcriptDraft, transcriptSource, transcriptLanguage, transcriptVerified)
                        showTranscriptEditor = false
                    },
                    enabled = episode != null && transcriptDraft.isNotBlank() && transcriptSource.isNotBlank() && transcriptLanguage.isNotBlank(),
                ) { AuralisText("ذخیره", color = AuralisColors.AccentCyan) }
            },
            dismissButton = {
                TextButton(onClick = { showTranscriptEditor = false }) { AuralisText("انصراف") }
            },
        )
    }

    if (showBookmarksDialog) {
        AlertDialog(
            onDismissRequest = { showBookmarksDialog = false },
            title = { AuralisText("نشانک‌های ذخیره‌شده", color = AuralisColors.TextPrimary) },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(AuralisSpacing.X2),
                ) {
                    if (bookmarks.isEmpty()) {
                        AuralisText("هنوز نشانکی ذخیره نشده است.", color = AuralisColors.TextSecondary)
                    }
                    bookmarks.forEach { bookmark ->
                        Surface(
                            color = AuralisColors.SurfaceElevated,
                            shape = RoundedCornerShape(AuralisCorners.Small),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(AuralisSpacing.X2),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(AuralisSpacing.Base),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    AuralisText(
                                        bookmark.title ?: "نشانک بدون عنوان",
                                        color = AuralisColors.TextPrimary,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 2,
                                    )
                                    AuralisText(
                                        bookmark.episodeTitleSnapshot,
                                        color = AuralisColors.TextSecondary,
                                        fontSize = AuralisTypeScale.Caption,
                                        maxLines = 1,
                                    )
                                    AuralisText(
                                        "${bookmark.podcastNameSnapshot} • ${formatTime(bookmark.positionMs)}",
                                        color = AuralisColors.TextTertiary,
                                        fontSize = AuralisTypeScale.Caption,
                                        maxLines = 1,
                                    )
                                }
                                TextButton(
                                    onClick = {
                                        showBookmarksDialog = false
                                        onJumpBookmark(bookmark)
                                    },
                                    enabled = bookmark.episodeId in availableBookmarkEpisodeIds,
                                ) {
                                    AuralisText(
                                        if (bookmark.episodeId in availableBookmarkEpisodeIds) "رفتن" else "در دسترس نیست",
                                        color = if (bookmark.episodeId in availableBookmarkEpisodeIds) AuralisColors.AccentCyan else AuralisColors.TextTertiary,
                                    )
                                }
                                TextButton(onClick = {
                                    bookmarkTitle = bookmark.title.orEmpty()
                                    editingBookmark = bookmark
                                    showBookmarksDialog = false
                                }) { AuralisText("ویرایش") }
                                TextButton(onClick = { onDeleteBookmark(bookmark.id) }) {
                                    AuralisText("حذف", color = AuralisColors.Error)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        bookmarkTitle = ""
                        showBookmarksDialog = false
                        showAddBookmarkDialog = true
                    },
                    enabled = canAddBookmark && episode != null,
                ) { AuralisText("ثبت لحظه فعلی", color = AuralisColors.AccentCyan) }
            },
            dismissButton = {
                TextButton(onClick = { showBookmarksDialog = false }) {
                    AuralisText("بستن", color = AuralisColors.TextSecondary)
                }
            },
        )
    }

    if (showAddBookmarkDialog) {
        AlertDialog(
            onDismissRequest = { showAddBookmarkDialog = false },
            title = { AuralisText("ذخیره نشانک", color = AuralisColors.TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(AuralisSpacing.X2)) {
                    AuralisText("زمان ${formatTime(positionMs)}", color = AuralisColors.TextSecondary)
                    OutlinedTextField(
                        value = bookmarkTitle,
                        onValueChange = { bookmarkTitle = it },
                        label = { Text("عنوان اختیاری") },
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onAddBookmark(bookmarkTitle)
                    showAddBookmarkDialog = false
                    showBookmarksDialog = true
                }, enabled = canAddBookmark && episode != null) {
                    AuralisText("ذخیره", color = AuralisColors.AccentCyan)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddBookmarkDialog = false }) { AuralisText("انصراف") }
            },
        )
    }

    editingBookmark?.let { bookmark ->
        AlertDialog(
            onDismissRequest = { editingBookmark = null },
            title = { AuralisText("ویرایش نشانک", color = AuralisColors.TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(AuralisSpacing.X2)) {
                    AuralisText(formatTime(bookmark.positionMs), color = AuralisColors.TextSecondary)
                    OutlinedTextField(
                        value = bookmarkTitle,
                        onValueChange = { bookmarkTitle = it },
                        label = { Text("عنوان اختیاری") },
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onRenameBookmark(bookmark.id, bookmarkTitle)
                    editingBookmark = null
                    showBookmarksDialog = true
                }) { AuralisText("ذخیره", color = AuralisColors.AccentCyan) }
            },
            dismissButton = {
                TextButton(onClick = { editingBookmark = null }) { AuralisText("انصراف") }
            },
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(AuralisColors.BackgroundDeep)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = AuralisSpacing.X6),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = AuralisSpacing.X2, bottom = AuralisSpacing.X3),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                onClick = onClose,
                modifier = Modifier
                    .height(48.dp)
                    .semantics { contentDescription = "بستن صفحه پخش" },
            ) {
                AuralisText(
                    text = "بستن",
                    color = AuralisColors.TextSecondary,
                    fontSize = AuralisTypeScale.BodyMedium,
                    fontWeight = FontWeight.Medium,
                )
            }
            AuralisText(
                text = if (isPlaying) "در حال پخش" else "متوقف",
                color = AuralisColors.TextSecondary,
                fontSize = AuralisTypeScale.Caption,
                modifier = Modifier.semantics {
                    contentDescription = if (isPlaying) "وضعیت: در حال پخش" else "وضعیت: متوقف"
                },
            )
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Surface(
                    color = AuralisColors.SurfaceElevated,
                    shape = RoundedCornerShape(AuralisCorners.Small),
                    modifier = Modifier
                        .height(40.dp)
                        .semantics {
                            contentDescription = "سرعت فعلی ${formatSpeedLabel(playbackSpeed)}"
                        },
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 12.dp),
                    ) {
                        AuralisText(
                            text = formatSpeedLabel(playbackSpeed),
                            color = AuralisColors.PrimaryBlue,
                            fontSize = AuralisTypeScale.Caption,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(AuralisSpacing.X2))
        episode?.let { current ->
            TextButton(
                onClick = { onSetPlayed(!current.isPlayed) },
                modifier = Modifier.semantics {
                    contentDescription = if (current.isPlayed) "علامت‌گذاری ${current.title} به‌عنوان شنیده‌نشده" else "علامت‌گذاری ${current.title} به‌عنوان شنیده‌شده"
                },
            ) {
                AuralisText(
                    text = if (current.isPlayed) "وضعیت: شنیده‌شده ✓" else "وضعیت: شنیده‌نشده",
                    color = if (current.isPlayed) AuralisColors.AccentCyan else AuralisColors.TextSecondary,
                )
            }
            TextButton(onClick = { onSetPlayed(!current.isPlayed) }) {
                AuralisText(
                    text = if (current.isPlayed) "علامت‌گذاری به‌عنوان شنیده‌نشده" else "علامت‌گذاری به‌عنوان شنیده‌شده",
                    color = AuralisColors.PrimaryBlue,
                )
            }
        }

        TextButton(
            onClick = { showBookmarksDialog = true },
            enabled = episode != null,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = "نمایش نشانک‌های ذخیره‌شده" },
        ) {
            AuralisText(
                "نشانک‌ها (${PersianDateFormatter.run { bookmarks.size.toString().toPersianDigits() }})",
                color = AuralisColors.AccentCyan,
            )
        }

        TextButton(
            onClick = { showTranscriptDialog = true },
            enabled = episode != null,
            modifier = Modifier.fillMaxWidth(),
        ) {
            AuralisText("متن پیاده‌سازی‌شده", color = AuralisColors.AccentCyan)
        }

        val artworkUri = episode?.artworkUri
        val artworkModel = artworkData ?: artworkUri
        Box(
            modifier = Modifier
                .size(220.dp)
                .clip(RoundedCornerShape(AuralisCorners.Large))
                .background(
                    Brush.linearGradient(
                        colors = listOf(AuralisColors.PrimaryBlue, AuralisColors.PrimaryViolet),
                    ),
                )
                .semantics {
                    contentDescription = "جلد اپیزود"
                    stateDescription = title
                },
            contentAlignment = Alignment.Center,
        ) {
            if (artworkModel != null) {
                AsyncImage(
                    model = artworkModel,
                    contentDescription = "تصویر جلد $title",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                AuralisText(
                    text = title.firstOrNull()?.uppercaseChar()?.toString() ?: "A",
                    color = AuralisColors.TextPrimary,
                    fontSize = AuralisTypeScale.HeroMax * 2,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        Spacer(modifier = Modifier.height(AuralisSpacing.X4))

        AuralisText(
            text = title,
            color = AuralisColors.TextPrimary,
            fontSize = AuralisTypeScale.BodyLarge,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            lineHeight = AuralisTypeScale.BodyLarge * 1.35f,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AuralisSpacing.X2),
        )

        if (!episode?.podcastName.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(AuralisSpacing.X2))
            AuralisText(
                text = episode?.podcastName.orEmpty(),
                color = AuralisColors.TextSecondary,
                fontSize = AuralisTypeScale.Caption,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (chapters.isNotEmpty()) {
            val currentChapter = chapters.getOrNull(currentChapterIndex)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = AuralisColors.SurfaceElevated,
                shape = RoundedCornerShape(AuralisCorners.Card),
            ) {
                Column(modifier = Modifier.padding(AuralisSpacing.X3)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            AuralisText(
                                "فصل فعلی",
                                color = AuralisColors.TextTertiary,
                                fontSize = AuralisTypeScale.Caption,
                            )
                            AuralisText(
                                currentChapter?.title ?: "هنوز به فصل اول نرسیده‌اید",
                                color = AuralisColors.TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        TextButton(onClick = { showChapters = !showChapters }) {
                            AuralisText(
                                if (showChapters) "بستن فهرست" else localizedChapterListCount(chapters.size),
                                color = AuralisColors.AccentCyan,
                            )
                        }
                    }
                    if (showChapters) {
                        Spacer(modifier = Modifier.height(AuralisSpacing.X2))
                        chapters.forEachIndexed { index, chapter ->
                            val selected = index == currentChapterIndex
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(
                                        onClickLabel = "رفتن به ${chapter.title}",
                                        onClick = { onSeek(chapter.startMs) },
                                    )
                                    .padding(vertical = 2.dp),
                                color = if (selected) AuralisColors.BackgroundDeep else AuralisColors.SurfaceElevated,
                                shape = RoundedCornerShape(AuralisCorners.Small),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = AuralisSpacing.X2, vertical = AuralisSpacing.X2),
                                    horizontalArrangement = Arrangement.spacedBy(AuralisSpacing.X2),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    AuralisText(
                                        "${index + 1}",
                                        color = AuralisColors.AccentCyan,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        AuralisText(
                                            chapter.title,
                                            color = AuralisColors.TextPrimary,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        AuralisText(
                                            formatTime(chapter.startMs),
                                            color = AuralisColors.TextTertiary,
                                            fontSize = AuralisTypeScale.Caption,
                                        )
                                    }
                                    if (selected) {
                                        AuralisText("در حال پخش", color = AuralisColors.AccentCyan, fontSize = AuralisTypeScale.Caption)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(AuralisSpacing.X3))
            Row(
                modifier = Modifier.fillMaxWidth().featureTourTarget("player_speed"),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                TextButton(
                    onClick = {
                        val target = when {
                            currentChapterIndex < 0 -> 0
                            positionMs - chapters[currentChapterIndex].startMs <= 3_000L ->
                                (currentChapterIndex - 1).coerceAtLeast(0)
                            else -> currentChapterIndex
                        }
                        onSeek(chapters[target].startMs)
                    },
                    enabled = currentChapterIndex >= 0,
                ) {
                    AuralisText("فصل قبلی", color = AuralisColors.TextSecondary)
                }
                TextButton(
                    onClick = { chapters.getOrNull(currentChapterIndex + 1)?.let { onSeek(it.startMs) } },
                    enabled = currentChapterIndex + 1 < chapters.size,
                ) {
                    AuralisText("فصل بعدی", color = AuralisColors.TextSecondary)
                }
            }
        }

        Spacer(modifier = Modifier.height(AuralisSpacing.X4))

        AuralisWaveform(
            progress = progress.coerceIn(0f, 1f),
            isPlaying = isPlaying,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
        )

        Spacer(modifier = Modifier.height(AuralisSpacing.X3))

        Slider(
            value = if (durationMs > 0) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f,
            onValueChange = { fraction ->
                if (durationMs > 0) onSeek((fraction * durationMs).toLong())
            },
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    contentDescription = "موقعیت پخش"
                    stateDescription = if (durationMs > 0) {
                        "${formatTime(positionMs)} از ${formatTime(durationMs)}"
                    } else {
                        "مدت نامشخص"
                    }
                },
            colors = SliderDefaults.colors(
                thumbColor = AuralisColors.PrimaryBlue,
                activeTrackColor = AuralisColors.PrimaryBlue,
                inactiveTrackColor = AuralisColors.SurfaceElevated,
            ),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                AuralisText(
                    formatTime(positionMs),
                    color = AuralisColors.TextTertiary,
                    fontSize = AuralisTypeScale.Caption,
                )
            }
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                AuralisText(
                    formatTime(durationMs),
                    color = AuralisColors.TextTertiary,
                    fontSize = AuralisTypeScale.Caption,
                )
            }
        }

        Spacer(modifier = Modifier.height(AuralisSpacing.X4))

        Row(
            horizontalArrangement = Arrangement.spacedBy(AuralisSpacing.X6),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                onClick = { onSeek((positionMs - seekBackSeconds * 1_000L).coerceAtLeast(0L)) },
                modifier = Modifier
                    .height(48.dp)
                    .featureTourTarget("player_skip")
                    .semantics { contentDescription = "${seekBackSeconds} ثانیه به عقب" },
            ) {
                AuralisText("-${seekBackSeconds}", color = AuralisColors.TextSecondary, fontSize = AuralisTypeScale.BodyMedium)
            }

            FilledIconButton(
                onClick = onPlayPause,
                modifier = Modifier
                    .size(AuralisSpacing.NowPlayingControlMax)
                    .featureTourTarget("player_play")
                    .semantics {
                        role = Role.Button
                        contentDescription = if (isPlaying) "مکث پخش" else "شروع پخش"
                    },
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = AuralisColors.PrimaryBlue,
                    contentColor = AuralisColors.BackgroundDeep,
                ),
                shape = CircleShape,
            ) {
                AuralisText(
                    text = if (isPlaying) "❚❚" else "▶",
                    fontSize = AuralisTypeScale.TitleMediumMax,
                )
            }

            TextButton(
                onClick = {
                    val target = positionMs + seekForwardSeconds * 1_000L
                    onSeek(if (durationMs > 0L) target.coerceAtMost(durationMs) else target.coerceAtLeast(0L))
                },
                modifier = Modifier
                    .height(48.dp)
                    .semantics { contentDescription = "${seekForwardSeconds} ثانیه به جلو" },
            ) {
                AuralisText("+${seekForwardSeconds}", color = AuralisColors.TextSecondary, fontSize = AuralisTypeScale.BodyMedium)
            }
        }

        Spacer(modifier = Modifier.height(AuralisSpacing.X4))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = AuralisColors.SurfaceElevated,
            shape = RoundedCornerShape(AuralisCorners.Card),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AuralisSpacing.X3, vertical = AuralisSpacing.X2),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    AuralisText(
                        text = "عبور از سکوت",
                        color = AuralisColors.TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                    )
                    AuralisText(
                        text = "Skip Silence",
                        color = AuralisColors.TextTertiary,
                        fontSize = AuralisTypeScale.Caption,
                    )
                }
                Switch(
                    checked = skipSilenceEnabled,
                    onCheckedChange = onSkipSilenceChange,
                    modifier = Modifier.featureTourTarget("player_silence").semantics {
                        contentDescription = "عبور از سکوت"
                        stateDescription = if (skipSilenceEnabled) "روشن" else "خاموش"
                    },
                )
            }
        }

        Spacer(modifier = Modifier.height(AuralisSpacing.X3))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = AuralisColors.SurfaceElevated,
            shape = RoundedCornerShape(AuralisCorners.Card),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = AuralisSpacing.X3, vertical = 4.dp),
            ) {
                TextButton(
                    onClick = {
                        customSleepTimerError = false
                        showSleepTimerDialog = true
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .featureTourTarget("player_sleep")
                        .semantics { contentDescription = "تنظیم تایمر خواب" },
                ) {
                    val status = when (sleepTimerState.mode) {
                        SleepTimerState.Mode.OFF -> "تایمر خواب"
                        SleepTimerState.Mode.DURATION ->
                            "توقف پس از ${formatTime(sleepTimerState.remainingMs(sleepTimerNowEpochMs) ?: 0L)}"
                        SleepTimerState.Mode.END_OF_EPISODE -> "توقف در پایان این قسمت"
                        SleepTimerState.Mode.END_OF_CHAPTER -> "توقف در پایان فصل جاری"
                    }
                    AuralisText(status, color = AuralisColors.AccentCyan)
                }
                if (sleepTimerState.mode == SleepTimerState.Mode.END_OF_EPISODE) {
                    AuralisText(
                        "با تغییر دستی قسمت، تایمر لغو می‌شود؛ با رفتن خودکار صف، پخش متوقف می‌شود.",
                        color = AuralisColors.TextTertiary,
                        fontSize = AuralisTypeScale.Caption,
                        modifier = Modifier.padding(horizontal = AuralisSpacing.X2, vertical = 4.dp),
                    )
                } else if (sleepTimerState.mode == SleepTimerState.Mode.END_OF_CHAPTER) {
                    AuralisText(
                        "با جلو رفتن از مرز فصل، پخش متوقف می‌شود؛ با تغییر دستی قسمت، تایمر لغو خواهد شد.",
                        color = AuralisColors.TextTertiary,
                        fontSize = AuralisTypeScale.Caption,
                        modifier = Modifier.padding(horizontal = AuralisSpacing.X2, vertical = 4.dp),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(AuralisSpacing.X3))

        AuralisText(
            text = "سرعت پخش",
            color = AuralisColors.TextSecondary,
            fontSize = AuralisTypeScale.Caption,
            modifier = Modifier.padding(bottom = AuralisSpacing.X2),
        )
        AuralisText(
            text = if (episode?.podcastId.isNullOrBlank()) "سرعت عمومی برای فایل‌های بدون پادکست" else "این سرعت برای همین پادکست ذخیره می‌شود",
            color = AuralisColors.TextTertiary,
            fontSize = AuralisTypeScale.Overline,
            modifier = Modifier.padding(bottom = AuralisSpacing.X2),
        )
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                SPEED_PRESETS.forEach { speed ->
                    val selected = kotlin.math.abs(playbackSpeed - speed) < 0.01f
                    FilterChip(
                        selected = selected,
                        onClick = { onSpeedChange(speed) },
                        modifier = Modifier.semantics {
                            contentDescription = "سرعت پخش ${formatSpeedLabel(speed)}"
                            stateDescription = if (selected) "انتخاب‌شده" else "انتخاب‌نشده"
                        },
                        label = {
                            AuralisText(
                                text = formatSpeedLabel(speed),
                                fontSize = AuralisTypeScale.Caption,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AuralisColors.PrimaryBlue,
                            selectedLabelColor = AuralisColors.BackgroundDeep,
                            containerColor = AuralisColors.SurfaceElevated,
                            labelColor = AuralisColors.TextSecondary,
                        ),
                        shape = RoundedCornerShape(AuralisCorners.Button),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(AuralisSpacing.X2))
        TextButton(
            onClick = { showQueueDialog = true },
            modifier = Modifier
                .fillMaxWidth()
                .featureTourTarget("player_queue")
                .semantics { contentDescription = PersianDateFormatter.run { "نمایش صف پخش، ${upcomingEpisodes.size} قسمت بعدی".toPersianDigits() } },
        ) {
            AuralisText(localizedQueueTitleCount(upcomingEpisodes.size), color = AuralisColors.AccentCyan)
        }
    }


}

@Composable
private fun FullScreenPlaybackQueue(
    currentEpisode: Episode?,
    currentArtworkData: ByteArray?,
    upcomingEpisodes: List<Episode>,
    onClose: () -> Unit,
    onPlay: (Int) -> Unit,
    onRemove: (Int) -> Unit,
    onMove: (Int, Int) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AuralisColors.BackgroundDeep)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = AuralisSpacing.X4),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = AuralisSpacing.X3),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onClose) {
                AuralisText("بازگشت", color = AuralisColors.TextSecondary)
            }
            AuralisText(
                text = "صف پخش",
                color = AuralisColors.TextPrimary,
                fontSize = AuralisTypeScale.TitleMediumMax,
                fontWeight = FontWeight.Bold,
            )
            AuralisText(
                text = localizedQueuedEpisodeCount(upcomingEpisodes.size),
                color = AuralisColors.AccentCyan,
                fontSize = AuralisTypeScale.Caption,
            )
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = AuralisColors.SurfaceElevated,
            shape = RoundedCornerShape(AuralisCorners.Large),
        ) {
            Row(
                modifier = Modifier.padding(AuralisSpacing.X3),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AuralisSpacing.X3),
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(AuralisCorners.Artwork))
                        .background(
                            Brush.linearGradient(
                                listOf(AuralisColors.PrimaryBlue, AuralisColors.PrimaryViolet),
                            ),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    val currentArtwork = currentArtworkData ?: currentEpisode?.artworkUri
                    if (currentArtwork != null) {
                        AsyncImage(
                            model = currentArtwork,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        AuralisText(
                            currentEpisode?.title?.firstOrNull()?.toString() ?: "♪",
                            color = AuralisColors.TextPrimary,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    AuralisText(
                        "اکنون در حال پخش",
                        color = AuralisColors.AccentCyan,
                        fontSize = AuralisTypeScale.Caption,
                    )
                    AuralisText(
                        currentEpisode?.title ?: "قسمتی در حال پخش نیست",
                        color = AuralisColors.TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    AuralisText(
                        currentEpisode?.podcastName.orEmpty(),
                        color = AuralisColors.TextTertiary,
                        fontSize = AuralisTypeScale.Caption,
                    )
                }
            }
        }

        AuralisText(
            text = "قسمت‌های بعدی",
            color = AuralisColors.TextSecondary,
            fontSize = AuralisTypeScale.BodyMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(vertical = AuralisSpacing.X3),
        )

        if (upcomingEpisodes.isEmpty()) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                AuralisText(
                    "صف پخش خالی است",
                    color = AuralisColors.TextTertiary,
                    fontSize = AuralisTypeScale.BodyMedium,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(AuralisSpacing.X2),
            ) {
                itemsIndexed(upcomingEpisodes, key = { _, item -> item.id }) { index, queued ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(
                                onClickLabel = "پخش ${queued.title}",
                                onClick = { onPlay(index) },
                            ),
                        color = AuralisColors.SurfaceElevated,
                        shape = RoundedCornerShape(AuralisCorners.Card),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            AuralisColors.BorderSubtle,
                        ),
                    ) {
                        Row(
                            modifier = Modifier.padding(AuralisSpacing.X3),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AuralisSpacing.X3),
                        ) {
                            AuralisText(
                                text = PersianDateFormatter.run { "${index + 1}".toPersianDigits() },
                                color = AuralisColors.AccentCyan,
                                fontWeight = FontWeight.Bold,
                            )
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(RoundedCornerShape(AuralisCorners.Small))
                                    .background(AuralisColors.BackgroundDeep),
                                contentAlignment = Alignment.Center,
                            ) {
                                // Episodes from the active podcast can reuse its embedded
                                // session artwork when the catalog has no separate cover URI.
                                val queueArtwork = queued.artworkUri ?: currentArtworkData?.takeIf {
                                    !currentEpisode?.podcastName.isNullOrBlank() &&
                                        currentEpisode?.podcastName == queued.podcastName
                                }
                                if (queueArtwork != null) {
                                    AsyncImage(
                                        model = queueArtwork,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    AuralisText(
                                        queued.title.firstOrNull()?.toString() ?: "♪",
                                        color = AuralisColors.TextSecondary,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                AuralisText(
                                    queued.title,
                                    color = AuralisColors.TextPrimary,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                AuralisText(
                                    queued.podcastName,
                                    color = AuralisColors.TextTertiary,
                                    fontSize = AuralisTypeScale.Caption,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(AuralisSpacing.Base)) {
                                    TextButton(
                                        onClick = { onMove(index, index - 1) },
                                        enabled = index > 0,
                                    ) { AuralisText("بالا") }
                                    TextButton(
                                        onClick = { onMove(index, index + 1) },
                                        enabled = index < upcomingEpisodes.lastIndex,
                                    ) { AuralisText("پایین") }
                                    TextButton(
                                        onClick = { onRemove(index) },
                                    ) { AuralisText("حذف", color = AuralisColors.Error) }
                                }
                            }
                            AuralisText(
                                text = "▶",
                                color = AuralisColors.AccentCyan,
                                fontSize = AuralisTypeScale.TitleMediumMax,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatSpeedLabel(speed: Float): String {
    return when {
        kotlin.math.abs(speed - speed.toInt().toFloat()) < 0.01f -> "${speed.toInt()}x"
        else -> String.format("%.2gx", speed)
    }
}

private fun formatTimeLrc(ms: Long): String {
    val safeMs = ms.coerceAtLeast(0L)
    val totalSeconds = safeMs / 1_000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    val hundredths = (safeMs % 1_000L) / 10L
    return "%02d:%02d.%02d".format(minutes, seconds, hundredths)
}

private fun formatTime(ms: Long): String {
    if (ms <= 0L) return PersianDateFormatter.run { "0:00".toPersianDigits() }
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val m = totalSec / 60
    val s = totalSec % 60
    return PersianDateFormatter.run { "%d:%02d".format(m, s).toPersianDigits() }
}
