package com.auralis.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.auralis.app.data.download.DownloadSettings
import com.auralis.app.ui.theme.AuralisColors
import com.auralis.app.ui.theme.AuralisCorners
import com.auralis.app.ui.theme.AuralisSpacing
import com.auralis.app.ui.theme.AuralisTypeScale

@Composable
fun SettingsScreen(
    playbackSpeed: Float,
    onSpeedChange: (Float) -> Unit,
    onBack: () -> Unit,
    versionName: String,
    versionCode: Int,
    downloadSettings: DownloadSettings,
    onConcurrencyChange: (Int) -> Unit,
    onWifiOnlyChange: (Boolean) -> Unit,
    onAutoResumeChange: (Boolean) -> Unit,
    onMinimumFreeSpaceChange: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var notificationsEnabled by remember { mutableStateOf(true) }
    var darkTheme by remember { mutableStateOf(true) }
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
                Text("بازگشت", color = AuralisColors.TextSecondary)
            }
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = "تنظیمات",
                color = AuralisColors.TextPrimary,
                fontSize = AuralisTypeScale.TitleMediumMax,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(modifier = Modifier.weight(1f))
            Spacer(modifier = Modifier.width(64.dp))
        }

        SectionTitle("پخش")
        SettingsCard {
            Column(modifier = Modifier.padding(AuralisSpacing.X4)) {
                Text(
                    text = "سرعت پخش",
                    color = AuralisColors.TextPrimary,
                    fontSize = AuralisTypeScale.BodyMedium,
                    fontWeight = FontWeight.Medium,
                )
                val speedLabel = String.format("%.1fx", playbackSpeed)
                Text(
                    text = speedLabel,
                    color = AuralisColors.PrimaryBlue,
                    fontSize = AuralisTypeScale.Caption,
                )
                Slider(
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
        }

        SectionTitle("دانلودها")
        SettingsCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(AuralisSpacing.X4),
                verticalArrangement = Arrangement.spacedBy(AuralisSpacing.X3),
            ) {
                Text(
                    text = "دانلود همزمان",
                    color = AuralisColors.TextPrimary,
                    fontSize = AuralisTypeScale.BodyMedium,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = "حداکثر تعداد فایل‌هایی که هم‌زمان دریافت می‌شوند",
                    color = AuralisColors.TextSecondary,
                    fontSize = AuralisTypeScale.Caption,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(AuralisSpacing.X2)) {
                    (1..3).forEach { count ->
                        FilterChip(
                            selected = downloadSettings.maxConcurrentDownloads == count,
                            onClick = { onConcurrencyChange(count) },
                            label = { Text(listOf("۱", "۲", "۳")[count - 1]) },
                        )
                    }
                }
                SettingsToggleRow(
                    title = "فقط Wi-Fi",
                    subtitle = "در حالت خاموش، استفاده از داده همراه مجاز است",
                    checked = downloadSettings.wifiOnly,
                    onCheckedChange = onWifiOnlyChange,
                )
                SettingsToggleRow(
                    title = "ادامه خودکار",
                    subtitle = "پس از بازگشت شبکه، دانلودهای متوقف‌شده ادامه پیدا کنند",
                    checked = downloadSettings.autoResume,
                    onCheckedChange = onAutoResumeChange,
                )
                Text(
                    text = "حداقل فضای آزاد: ${formatFreeSpace(minimumFreeSpaceMb)}",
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
                Text(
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
            SettingsToggleRow(
                title = "تم تیره",
                subtitle = "Auralis فقط تم تیره پشتیبانی می‌کند",
                checked = darkTheme,
                onCheckedChange = { /* locked to dark for MVP */ },
            )
        }

        SectionTitle("درباره")
        SettingsCard {
            Column(modifier = Modifier.padding(AuralisSpacing.X4)) {
                Text("Auralis", color = AuralisColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                Text(
                    text = "نسخه $versionName  ·  build $versionCode",
                    color = AuralisColors.PrimaryBlue,
                    fontSize = AuralisTypeScale.BodyMedium,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "پخش‌کننده آفلاین پادکست‌های هوش مصنوعی",
                    color = AuralisColors.TextTertiary,
                    fontSize = AuralisTypeScale.Caption,
                )
            }
        }

        Spacer(modifier = Modifier.height(AuralisSpacing.X8))
    }
}

@Composable
private fun formatFreeSpace(megabytes: Float): String =
    if (megabytes >= 1024f) String.format("%.1f GB", megabytes / 1024f)
    else "${megabytes.toInt()} MB"

@Composable
private fun SectionTitle(text: String) {
    Text(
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
            .padding(AuralisSpacing.X4)
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .semantics(mergeDescendants = true) { contentDescription = title },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                modifier = Modifier.clickable { onCheckedChange(!checked) },
                text = title,
                color = AuralisColors.TextPrimary,
                fontSize = AuralisTypeScale.BodyMedium,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = subtitle,
                color = AuralisColors.TextSecondary,
                fontSize = AuralisTypeScale.Caption,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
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
