package com.auralis.app.ui.screens

import com.auralis.app.ui.components.AuralisText
import com.auralis.app.ui.components.FeatureTourReplayAction
import com.auralis.app.ui.components.featureTourTarget

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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

@Composable
fun ProfileScreen(
    episodeCount: Int,
    versionName: String,
    versionCode: Int,
    onOpenSettings: () -> Unit,
    onOpenDownloads: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(AuralisColors.BackgroundDeep)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = AuralisSpacing.X4),
    ) {
        AuralisText(
            text = "پروفایل",
            color = AuralisColors.TextPrimary,
            fontSize = AuralisTypeScale.TitleLargeMax,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(vertical = AuralisSpacing.X4),
        )

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(88.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            listOf(AuralisColors.PrimaryBlue, AuralisColors.PrimaryViolet)
                        )
                    ),
                contentAlignment = Alignment.Center,
            ) {
                AuralisText(
                    text = "A",
                    color = AuralisColors.TextPrimary,
                    fontSize = AuralisTypeScale.HeroMax,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(modifier = Modifier.height(AuralisSpacing.X3))
            AuralisText(
                text = "شنونده Auralis",
                color = AuralisColors.TextPrimary,
                fontSize = AuralisTypeScale.TitleMediumMax,
                fontWeight = FontWeight.SemiBold,
            )
            AuralisText(
                text = "حالت آفلاین · بدون حساب کاربری",
                color = AuralisColors.TextSecondary,
                fontSize = AuralisTypeScale.Caption,
            )
        }

        Spacer(modifier = Modifier.height(AuralisSpacing.X6))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AuralisSpacing.X3),
        ) {
            StatCard(modifier = Modifier.weight(1f), value = PersianDateFormatter.run { "$episodeCount".toPersianDigits() }, label = "اپیزود")
            StatCard(modifier = Modifier.weight(1f), value = "—", label = "ساعت گوش‌دادن")
            StatCard(modifier = Modifier.weight(1f), value = "AI", label = "محتوا")
        }

        Spacer(modifier = Modifier.height(AuralisSpacing.X6))

        AuralisText(
            text = "کتابخانه من",
            color = AuralisColors.TextPrimary,
            fontSize = AuralisTypeScale.BodyLarge,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(modifier = Modifier.height(AuralisSpacing.X3))

        ProfileRow(title = "علاقه‌مندی‌ها", subtitle = "به زودی")
        ProfileRow(title = "دانلودها", subtitle = "مدیریت صف و فایل‌های آفلاین", onClick = onOpenDownloads, modifier = Modifier.featureTourTarget("profile_downloads"))
        ProfileRow(title = "تاریخچه گوش دادن", subtitle = localizedEpisodeCount(episodeCount))

        Spacer(modifier = Modifier.height(AuralisSpacing.X6))

        AuralisText(
            text = "تنظیمات",
            color = AuralisColors.TextPrimary,
            fontSize = AuralisTypeScale.BodyLarge,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(modifier = Modifier.height(AuralisSpacing.X3))

        ProfileRow(
            title = "تنظیمات پخش و ظاهر",
            subtitle = "سرعت، اعلان، تم",
            onClick = onOpenSettings,
            modifier = Modifier.featureTourTarget("profile_settings"),
        )

        Spacer(modifier = Modifier.height(AuralisSpacing.X6))

        AuralisText(
            text = "درباره",
            color = AuralisColors.TextPrimary,
            fontSize = AuralisTypeScale.BodyLarge,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(modifier = Modifier.height(AuralisSpacing.X3))

        Surface(
            modifier = Modifier.fillMaxWidth().featureTourTarget("profile_about"),
            color = AuralisColors.Surface,
            shape = RoundedCornerShape(AuralisCorners.Card),
        ) {
            Column(modifier = Modifier.padding(AuralisSpacing.X4)) {
                AuralisText(
                    text = "Auralis",
                    color = AuralisColors.TextPrimary,
                    fontSize = AuralisTypeScale.BodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                AuralisText(
                    text = "نسخه $versionName  ·  build $versionCode",
                    color = AuralisColors.PrimaryBlue,
                    fontSize = AuralisTypeScale.BodyMedium,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(modifier = Modifier.height(AuralisSpacing.X2))
                AuralisText(
                    text = "پخش‌کننده آفلاین پادکست‌های هوش مصنوعی",
                    color = AuralisColors.TextSecondary,
                    fontSize = AuralisTypeScale.Caption,
                )
                FeatureTourReplayAction()
                AuralisText(
                    text = "هویت منبع‌آگاه · دانلود خصوصی · پخش offline-first",
                    color = AuralisColors.TextTertiary,
                    fontSize = AuralisTypeScale.Caption,
                )
            }
        }

        Spacer(modifier = Modifier.height(AuralisSpacing.X8))
    }
}

@Composable
private fun StatCard(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = AuralisColors.Surface,
        shape = RoundedCornerShape(AuralisCorners.Card),
    ) {
        Column(
            modifier = Modifier.padding(AuralisSpacing.X4),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AuralisText(
                text = value,
                color = AuralisColors.TextPrimary,
                fontSize = AuralisTypeScale.TitleMediumMax,
                fontWeight = FontWeight.Bold,
            )
            AuralisText(
                text = label,
                color = AuralisColors.TextSecondary,
                fontSize = AuralisTypeScale.Caption,
            )
        }
    }
}

@Composable
private fun ProfileRow(
    title: String,
    subtitle: String,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = AuralisSpacing.X2),
        color = AuralisColors.Surface,
        shape = RoundedCornerShape(AuralisCorners.Card),
    ) {
        if (onClick != null) {
            TextButton(
                onClick = onClick,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(AuralisSpacing.X4),
                colors = ButtonDefaults.textButtonColors(contentColor = AuralisColors.TextPrimary),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        AuralisText(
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
                    AuralisText("›", color = AuralisColors.TextTertiary, fontSize = AuralisTypeScale.TitleMediumMax)
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(AuralisSpacing.X4),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    AuralisText(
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
            }
        }
    }
}
