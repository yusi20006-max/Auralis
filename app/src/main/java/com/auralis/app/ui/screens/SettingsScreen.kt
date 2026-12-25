package com.auralis.app.ui.screens

import com.auralis.app.ui.components.AuralisText
import com.auralis.app.ui.components.featureTourTarget
import com.auralis.app.ui.components.featureTourTarget

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.auralis.app.data.download.DownloadSettings
import com.auralis.app.data.Episode
import com.auralis.app.data.backup.BackupRestoreMode
import com.auralis.app.data.backup.BackupRestorePreview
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
import com.auralis.app.ui.theme.AuralisThemeMode

@Composable
fun SettingsScreen(
    playbackSpeed: Float,
    onSpeedChange: (Float) -> Unit,
    seekBackSeconds: Int = 15,
    seekForwardSeconds: Int = 15,
    onSeekIntervalsChange: (Int, Int) -> Unit = { _, _ -> },
    voiceBoostEnabled: Boolean = false,
    voiceBoostAvailable: Boolean = false,
    onVoiceBoostChange: (Boolean) -> Unit = {},
    onBack: () -> Unit,
    versionName: String,
    versionCode: Int,
    downloadSettings: DownloadSettings,
    onConcurrencyChange: (Int) -> Unit,
    onWifiOnlyChange: (Boolean) -> Unit,
    onAutoResumeChange: (Boolean) -> Unit,
    onMinimumFreeSpaceChange: (Long) -> Unit,
    onOpenLicenses: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    backupPreview: BackupRestorePreview?,
    onRestoreBackup: (BackupRestoreMode) -> Unit,
    onDismissBackupPreview: () -> Unit,
    backupBusy: Boolean,
    autoDeleteEnabled: Boolean = false,
    onAutoDeleteEnabledChange: (Boolean) -> Unit = {},
    autoDeleteRetentionDays: Int = 7,
    onAutoDeleteRetentionDaysChange: (Int) -> Unit = {},
    autoDeleteEpisodes: List<Episode> = emptyList(),
    autoDeleteCandidateCount: Int = 0,
    onAutoDeleteExcludeChange: (String, Boolean) -> Unit = { _, _ -> },
    themeMode: AuralisThemeMode = AuralisThemeMode.SYSTEM,
    onThemeModeChange: (AuralisThemeMode) -> Unit = {},
    dynamicColorEnabled: Boolean = false,
    onDynamicColorChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var notificationsEnabled by remember { mutableStateOf(true) }
    var confirmReplace by remember { mutableStateOf(false) }
    var minimumFreeSpaceMb by remember(downloadSettings.minimumFreeSpaceBytes) {
        mutableStateOf(downloadSettings.minimumFreeSpaceBytes.toFloat() / (1024f * 1024f))
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(AuralisColors.BackgroundDeep)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = AuralisSpacing.X4),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = AuralisSpacing.X4),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onBack) {
                AuralisText("بازگشت", color = AuralisColors.TextSecondary)
            }
            Spacer(modifier = Modifier.weight(1f))
            AuralisText(
                text = "تنظیمات",
                color = AuralisColors.TextPrimary,
                fontSize = AuralisTypeScale.TitleMediumMax,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(modifier = Modifier.weight(1f))
            Spacer(modifier = Modifier.width(64.dp))
        }

        AppLanguageSelector()

        SectionTitle("پخش")
        SettingsCard {
            Column(modifier = Modifier.padding(AuralisSpacing.X4)) {
                AuralisText(
                    text = "سرعت پخش",
                    color = AuralisColors.TextPrimary,
                    fontSize = AuralisTypeScale.BodyMedium,
                    fontWeight = FontWeight.Medium,
                )
                val speedLabel = String.format("%.1fx", playbackSpeed)
                AuralisText(
                    text = speedLabel,
                    color = AuralisColors.PrimaryBlue,
                    fontSize = AuralisTypeScale.Caption,
                )
                Slider(
                    modifier = Modifier.featureTourTarget("settings_speed"),
                    value = playbackSpeed,
                    onValueChange = onSpeedChange,
                    valueRange = 0.5f..2.0f,
                    steps = 5,
                    colors = SliderDefaults.colors(
                        thumbColor = AuralisColors.PrimaryBlue,
                        activeTrackColor = AuralisColors.PrimaryViolet,
                        inactiveTrackColor = AuralisColors.SurfaceElevated,
                    ),
                )
            }
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = AuralisSpacing.X4, vertical = AuralisSpacing.X2),
                verticalArrangement = Arrangement.spacedBy(AuralisSpacing.X2),
            ) {
                AuralisText("فاصله پرش به عقب", color = AuralisColors.TextPrimary, fontSize = AuralisTypeScale.BodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(AuralisSpacing.X2)) {
                    listOf(5, 10, 15, 30, 60).forEach { seconds ->
                        FilterChip(
                            selected = seekBackSeconds == seconds,
                            onClick = { onSeekIntervalsChange(seconds, seekForwardSeconds) },
                            label = { AuralisText(PersianDateFormatter.run { seconds.toPersianDigits() }) },
                        )
                    }
                }
                AuralisText("فاصله پرش به جلو", color = AuralisColors.TextPrimary, fontSize = AuralisTypeScale.BodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(AuralisSpacing.X2)) {
                    listOf(5, 10, 15, 30, 60).forEach { seconds ->
                        FilterChip(
                            selected = seekForwardSeconds == seconds,
                            onClick = { onSeekIntervalsChange(seekBackSeconds, seconds) },
                            label = { AuralisText(PersianDateFormatter.run { seconds.toPersianDigits() }) },
                        )
                    }
                }
            }
            if (voiceBoostAvailable) {
                SettingsToggleRow(
                    title = "تقویت وضوح گفتار (آزمایشی)",
                    subtitle = "فقط در نسخه آزمایشی فعال است؛ نتیجه به دستگاه و نوع صدا بستگی دارد.",
                    checked = voiceBoostEnabled,
                    onCheckedChange = onVoiceBoostChange,
                )
            }
        }

        SectionTitle("دانلودها")
        SettingsCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .featureTourTarget("settings_download")
                    .padding(AuralisSpacing.X4),
                verticalArrangement = Arrangement.spacedBy(AuralisSpacing.X3),
            ) {
                AuralisText(
                    text = "دانلود همزمان",
                    color = AuralisColors.TextPrimary,
                    fontSize = AuralisTypeScale.BodyMedium,
                    fontWeight = FontWeight.Medium,
                )
                AuralisText(
                    text = "حداکثر تعداد فایل‌هایی که هم‌زمان دریافت می‌شوند",
                    color = AuralisColors.TextSecondary,
                    fontSize = AuralisTypeScale.Caption,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(AuralisSpacing.X2)) {
                    (1..3).forEach { count ->
                        FilterChip(
                            selected = downloadSettings.maxConcurrentDownloads == count,
                            onClick = { onConcurrencyChange(count) },
                            label = { AuralisText(listOf("۱", "۲", "۳")[count - 1]) },
                        )
                    }
                }
                SettingsToggleRow(
                    title = "فقط Wi-Fi",
                    subtitle = "در حالت خاموش، داده همراه مجاز است و ممکن است هزینه داشته باشد",
                    checked = downloadSettings.wifiOnly,
                    onCheckedChange = onWifiOnlyChange,
                )
                SettingsToggleRow(
                    title = "ادامه خودکار",
                    subtitle = "پس از بازگشت شبکه، دانلودهای متوقف‌شده ادامه پیدا کنند",
                    checked = downloadSettings.autoResume,
                    onCheckedChange = onAutoResumeChange,
                )
                AuralisText(
                    text = PersianDateFormatter.run { "حداقل فضای آزاد: ${formatFreeSpace(minimumFreeSpaceMb)}".toPersianDigits() },
                    color = AuralisColors.TextPrimary,
                    fontSize = AuralisTypeScale.BodyMedium,
                    fontWeight = FontWeight.Medium,
                )
                Slider(
                    modifier = Modifier.semantics { contentDescription = "حداقل فضای آزاد" },
                    value = minimumFreeSpaceMb,
                    onValueChange = { minimumFreeSpaceMb = it },
                    onValueChangeFinished = {
                        onMinimumFreeSpaceChange((minimumFreeSpaceMb * 1024f * 1024f).toLong())
                    },
                    valueRange = 64f..4096f,
                    steps = 62,
                )
                AuralisText(
                    text = "مقدار بیشتر از این حد برای شروع دانلود لازم است.",
                    color = AuralisColors.TextTertiary,
                    fontSize = AuralisTypeScale.Caption,
                )
            }
        }

        SectionTitle("اعلان‌ها")
        SettingsCard {
            SettingsToggleRow(
                title = "اعلان‌های پخش",
                subtitle = "کنترل از نوتیفیکیشن و قفل صفحه",
                checked = notificationsEnabled,
                onCheckedChange = { notificationsEnabled = it },
            )
        }

        SectionTitle("ظاهر")
        SettingsCard {
            Column(
                modifier = Modifier.fillMaxWidth().featureTourTarget("settings_theme").padding(AuralisSpacing.X4),
                verticalArrangement = Arrangement.spacedBy(AuralisSpacing.X2),
            ) {
                AuralisText("حالت نمایش", color = AuralisColors.TextPrimary, fontSize = AuralisTypeScale.BodyMedium, fontWeight = FontWeight.SemiBold)
                listOf(
                    AuralisThemeMode.SYSTEM to "پیروی از سیستم",
                    AuralisThemeMode.LIGHT to "روشن",
                    AuralisThemeMode.DARK to "تیره",
                ).forEach { (mode, label) ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { onThemeModeChange(mode) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = themeMode == mode, onClick = { onThemeModeChange(mode) })
                        AuralisText(label, color = AuralisColors.TextPrimary, fontSize = AuralisTypeScale.BodyMedium)
                    }
                }
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                    SettingsToggleRow(
                        title = "رنگ‌های پویا",
                        subtitle = "استفاده از رنگ‌های سیستم در اجزای Material",
                        checked = dynamicColorEnabled,
                        onCheckedChange = onDynamicColorChange,
                    )
                }
            }
        }

        SectionTitle("حذف خودکار دانلودهای شنیده‌شده")
        SettingsCard {
            Column(
                modifier = Modifier.fillMaxWidth().featureTourTarget("settings_auto_delete").padding(AuralisSpacing.X4),
                verticalArrangement = Arrangement.spacedBy(AuralisSpacing.X2),
            ) {
                SettingsToggleRow(
                    title = "فعال‌سازی حذف خودکار",
                    subtitle = "به‌صورت پیش‌فرض خاموش است؛ فقط دانلودهای کامل و متعلق به Auralis بررسی می‌شوند.",
                    checked = autoDeleteEnabled,
                    onCheckedChange = onAutoDeleteEnabledChange,
                )
                AuralisText(
                    text = PersianDateFormatter.run { "مدت نگهداری پس از پایان پخش: $autoDeleteRetentionDays روز".toPersianDigits() },
                    color = AuralisColors.TextPrimary,
                    fontSize = AuralisTypeScale.BodyMedium,
                    fontWeight = FontWeight.Medium,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(AuralisSpacing.X2)) {
                    listOf(1, 3, 7, 14, 30).forEach { days ->
                        FilterChip(
                            selected = autoDeleteRetentionDays == days,
                            onClick = { onAutoDeleteRetentionDaysChange(days) },
                            label = { AuralisText(PersianDateFormatter.run { days.toPersianDigits() }) },
                        )
                    }
                }
                AuralisText(
                    text = localizedAutoDeleteCandidateCount(autoDeleteCandidateCount),
                    color = AuralisColors.PrimaryBlue,
                    fontSize = AuralisTypeScale.Caption,
                )
                if (autoDeleteEpisodes.isEmpty()) {
                    AuralisText(
                        text = "هنوز دانلود تکمیل‌شده‌ای با سابقه پایان پخش برای این فهرست وجود ندارد.",
                        color = AuralisColors.TextTertiary,
                        fontSize = AuralisTypeScale.Caption,
                    )
                } else {
                    autoDeleteEpisodes.forEach { episode ->
                        SettingsToggleRow(
                            title = episode.title,
                            subtitle = if (episode.autoDeleteExcluded) {
                                "برای نگهداری، از حذف خودکار مستثنا شده است"
                            } else {
                                "با روشن‌کردن، این اپیزود همیشه حفظ می‌شود"
                            },
                            checked = episode.autoDeleteExcluded,
                            onCheckedChange = { excluded ->
                                onAutoDeleteExcludeChange(episode.id, excluded)
                            },
                        )
                    }
                }
            }
        }

        SectionTitle("پشتیبان‌گیری و بازیابی")
        SettingsCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .featureTourTarget("settings_backup")
                    .padding(AuralisSpacing.X4),
                verticalArrangement = Arrangement.spacedBy(AuralisSpacing.X2),
            ) {
                AuralisText(
                    text = "از اطلاعات کتابخانه و تنظیمات خود یک فایل JSON تهیه کنید یا نسخه پشتیبان قبلی را بازیابی کنید.",
                    color = AuralisColors.TextSecondary,
                    fontSize = AuralisTypeScale.Caption,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(AuralisSpacing.X2)) {
                    OutlinedButton(onClick = onExportBackup, enabled = !backupBusy) {
                        AuralisText("تهیه نسخه پشتیبان")
                    }
                    Button(onClick = onImportBackup, enabled = !backupBusy) {
                        AuralisText("بازیابی نسخه پشتیبان")
                    }
                }
                AuralisText(
                    text = "فایل‌های صوتی و دانلودهای خصوصی در نسخه پشتیبان قرار نمی‌گیرند.",
                    color = AuralisColors.TextTertiary,
                    fontSize = AuralisTypeScale.Caption,
                )
            }
        }

        SectionTitle("درباره")
        SettingsCard {
            Column(modifier = Modifier.padding(AuralisSpacing.X4)) {
                AuralisText("Auralis", color = AuralisColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                AuralisText(
                    text = "نسخه $versionName  ·  build $versionCode",
                    color = AuralisColors.PrimaryBlue,
                    fontSize = AuralisTypeScale.BodyMedium,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(modifier = Modifier.height(8.dp))
                AuralisText(
                    text = "پخش‌کننده آفلاین پادکست‌های هوش مصنوعی",
                    color = AuralisColors.TextTertiary,
                    fontSize = AuralisTypeScale.Caption,
                )
                TextButton(onClick = onOpenLicenses) {
                    AuralisText("مجوزهای متن‌باز")
                }
            }
        }

        if (confirmReplace) {
            AlertDialog(
                onDismissRequest = { confirmReplace = false },
                title = { AuralisText("تأیید جایگزینی اطلاعات") },
                text = {
                    AuralisText(
                        "تمام اپیزودها و اشتراک‌های فعلی که در فایل پشتیبان نیستند حذف می‌شوند. فایل‌های صوتی و دانلودهای خصوصی بازیابی نمی‌شوند. ادامه می‌دهید؟",
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            confirmReplace = false
                            onRestoreBackup(BackupRestoreMode.REPLACE)
                        },
                        enabled = !backupBusy,
                    ) { AuralisText("تأیید جایگزینی") }
                },
                dismissButton = {
                    TextButton(onClick = { confirmReplace = false }, enabled = !backupBusy) {
                        AuralisText("بازگشت")
                    }
                },
            )
        }

        if (backupPreview != null && !confirmReplace) {
            AlertDialog(
                onDismissRequest = onDismissBackupPreview,
                title = { AuralisText("پیش‌نمایش بازیابی") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        AuralisText(PersianDateFormatter.run { "اپیزودهای فایل: ${backupPreview.incomingEpisodes}".toPersianDigits() })
                        AuralisText(PersianDateFormatter.run { "اشتراک‌ها: ${backupPreview.incomingSubscriptions}".toPersianDigits() })
                        AuralisText(PersianDateFormatter.run { "اپیزودهای متناظر با دستگاه: ${backupPreview.matchingEpisodes}".toPersianDigits() })
                        AuralisText(PersianDateFormatter.run { "اشتراک‌های متناظر: ${backupPreview.matchingSubscriptions}".toPersianDigits() })
                        AuralisText(PersianDateFormatter.run { "اپیزودهای جدید: ${backupPreview.newEpisodes}".toPersianDigits() })
                        AuralisText(PersianDateFormatter.run { "اشتراک‌های جدید: ${backupPreview.newSubscriptions}".toPersianDigits() })
                        Spacer(modifier = Modifier.height(4.dp))
                        AuralisText(
                            "Merge اطلاعات را ادغام می‌کند. Replace مجموعه فعلی را جایگزین می‌کند. پیوند فایل محلی فقط برای اپیزودهایی حفظ می‌شود که شناسه یا هویت منبع آن‌ها دقیقاً تطبیق داشته باشد. فایل‌های صوتی بازیابی نمی‌شوند.",
                            color = AuralisColors.TextSecondary,
                        )
                    }
                },
                confirmButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { onRestoreBackup(BackupRestoreMode.MERGE) }, enabled = !backupBusy) {
                            AuralisText("ادغام")
                        }
                        TextButton(onClick = { confirmReplace = true }, enabled = !backupBusy) {
                            AuralisText("جایگزینی")
                        }
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismissBackupPreview, enabled = !backupBusy) { AuralisText("انصراف") }
                },
            )
        }

        Spacer(modifier = Modifier.height(AuralisSpacing.X8))
    }
}

@Composable
private fun formatFreeSpace(megabytes: Float): String =
    PersianDateFormatter.run { (if (megabytes >= 1024f) String.format("%.1f GB", megabytes / 1024f)
    else "${megabytes.toInt()} MB").toPersianDigits() }

@Composable
private fun SectionTitle(text: String) {
    AuralisText(
        text = text,
        color = AuralisColors.TextSecondary,
        fontSize = AuralisTypeScale.Caption,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(top = AuralisSpacing.X4, bottom = AuralisSpacing.X2),
    )
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Surface(
        color = AuralisColors.Surface,
        shape = RoundedCornerShape(AuralisCorners.Card),
        modifier = Modifier.fillMaxWidth(),
    ) {
        content()
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(AuralisSpacing.X4),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            AuralisText(
                modifier = Modifier.clickable { onCheckedChange(!checked) },
                text = title,
                color = AuralisColors.TextPrimary,
                fontSize = AuralisTypeScale.BodyMedium,
                fontWeight = FontWeight.Medium,
            )
            AuralisText(
                text = subtitle,
                color = AuralisColors.TextSecondary,
                fontSize = AuralisTypeScale.Caption,
            )
        }
        Switch(
            modifier = Modifier.semantics { contentDescription = title },
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = true,
            colors = SwitchDefaults.colors(
                checkedThumbColor = AuralisColors.TextPrimary,
                checkedTrackColor = AuralisColors.PrimaryBlue,
                uncheckedThumbColor = AuralisColors.TextSecondary,
                uncheckedTrackColor = AuralisColors.SurfaceElevated,
            ),
        )
    }
}
