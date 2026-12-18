package com.auralis.app.ui.screens

import com.auralis.app.ui.components.AuralisText

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.auralis.app.ui.theme.AuralisColors
import com.auralis.app.ui.theme.AuralisCorners
import com.auralis.app.ui.theme.AuralisSpacing
import com.auralis.app.ui.theme.AuralisTypeScale

@Composable
fun OpenSourceLicensesScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uriHandler = LocalUriHandler.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(AuralisColors.BackgroundDeep)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = AuralisSpacing.X4),
        verticalArrangement = Arrangement.spacedBy(AuralisSpacing.X3),
    ) {
        TextButton(onClick = onBack, modifier = Modifier.padding(top = AuralisSpacing.X3)) {
            AuralisText("بازگشت", color = AuralisColors.TextSecondary)
        }
        AuralisText(
            text = "مجوزهای متن‌باز",
            color = AuralisColors.TextPrimary,
            fontSize = AuralisTypeScale.TitleLargeMax,
            fontWeight = FontWeight.SemiBold,
        )
        AuralisText(
            text = "این بخش اطلاعات مجوزهای وابستگی‌های نرم‌افزاری و منابع ثالث استفاده‌شده در Auralis را نشان می‌دهد. فهرست بر اساس ممیزی Release Runtime انجام‌شده در ۱۲ دسامبر ۲۰۲۶ است.",
            color = AuralisColors.TextSecondary,
            fontSize = AuralisTypeScale.BodyMedium,
        )

        LicenseCard(
            title = "وابستگی‌های زمان اجرای برنامه",
            license = "Apache License 2.0",
            details = "گزارش CI تعداد ۱۳۴ مختصات یکتای ماژول/نسخه را ثبت کرده است. فرادادهٔ مجوز هر ۱۳۴ مورد، Apache-2.0 یا برچسب معادل آن را نشان می‌دهد. این گزارش ممیزی حقوقی مستقل نیست. شش نسخه از فایل LICENSE مربوط به AndroidX نیز در APK بررسی‌شده وجود داشت.",
            source = "https://www.apache.org/licenses/LICENSE-2.0",
            onOpenSource = { uriHandler.openUri(it) },
        )
        LicenseCard(
            title = "دادهٔ Public Suffix List در بستهٔ OkHttp",
            license = "Mozilla Public License 2.0 (MPL-2.0)",
            details = "اعلان بسته‌بندی‌شدهٔ OkHttp می‌گوید فایل publicsuffixes.gz از Public Suffix List ساخته شده و دادهٔ آن تحت MPL-2.0 است. این اعلان به دادهٔ فهرست دامنه مربوط است و به‌تنهایی مجوز کل ماژول OkHttp را تغییر نمی‌دهد.",
            source = "https://www.mozilla.org/en-US/MPL/2.0/",
            onOpenSource = { uriHandler.openUri(it) },
        )
        LicenseCard(
            title = "فونت Vazirmatn",
            license = "SIL Open Font License 1.1 (OFL-1.1)",
            details = "فونت Vazirmatn نسخهٔ ثابت 33.003 با چهار وزن Regular، Medium، SemiBold و Bold داخل APK قرار دارد. متن کامل مجوز OFL-1.1 و فهرست نویسندگان نیز همراه برنامه بسته‌بندی شده است. نویسندگان: Vazirmatn Project Authors.",
            source = "https://github.com/rastikerdar/vazirmatn",
            onOpenSource = { uriHandler.openUri(it) },
        )

        AuralisText(
            text = "متن کامل مجوز OFL-1.1 و اطلاعات نویسندگان Vazirmatn به‌صورت آفلاین داخل APK موجود است. پیوندهای رسمی برای اطلاعات تکمیلی آنلاین هستند. این صفحه جایگزین بررسی حقوقی نسخهٔ نهایی انتشار نیست.",
            color = AuralisColors.TextTertiary,
            fontSize = AuralisTypeScale.Caption,
        )
        Spacer(modifier = Modifier.height(AuralisSpacing.X8))
    }
}

@Composable
private fun LicenseCard(
    title: String,
    license: String,
    details: String,
    source: String,
    onOpenSource: (String) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = AuralisColors.Surface,
        shape = RoundedCornerShape(AuralisCorners.Card),
    ) {
        Column(
            modifier = Modifier.padding(AuralisSpacing.X4),
            verticalArrangement = Arrangement.spacedBy(AuralisSpacing.X2),
        ) {
            AuralisText(title, color = AuralisColors.TextPrimary, fontWeight = FontWeight.SemiBold)
            AuralisText(license, color = AuralisColors.PrimaryBlue, fontSize = AuralisTypeScale.BodyMedium)
            AuralisText(details, color = AuralisColors.TextSecondary, fontSize = AuralisTypeScale.Caption)
            TextButton(onClick = { onOpenSource(source) }) {
                AuralisText("مشاهدهٔ منبع و متن مجوز")
            }
        }
    }
}
