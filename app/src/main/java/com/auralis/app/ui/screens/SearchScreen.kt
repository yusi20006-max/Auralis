package com.auralis.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.auralis.app.data.Episode
import com.auralis.app.data.catalog.CatalogEpisode
import com.auralis.app.data.catalog.CatalogPodcast
import com.auralis.app.data.db.DownloadTaskEntity
import com.auralis.app.data.search.GlobalSearchIndex
import com.auralis.app.data.search.GlobalSearchResult
import com.auralis.app.ui.components.AuralisText
import com.auralis.app.ui.theme.AuralisColors
import com.auralis.app.ui.theme.AuralisCorners
import com.auralis.app.ui.theme.AuralisSpacing
import com.auralis.app.ui.theme.AuralisTypeScale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

@Composable
fun SearchScreen(
    catalogPodcasts: List<CatalogPodcast>,
    catalogEpisodes: List<CatalogEpisode>,
    downloadTasks: List<DownloadTaskEntity>,
    onSearchLocal: suspend (String) -> List<Episode>,
    onResultClick: (GlobalSearchResult) -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<GlobalSearchResult>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(query, catalogPodcasts, catalogEpisodes, downloadTasks) {
        val term = query
        if (GlobalSearchIndex.normalize(term).isBlank()) {
            results = emptyList()
            isLoading = false
            error = null
            return@LaunchedEffect
        }
        isLoading = true
        error = null
        delay(300)
        try {
            val localMatches = onSearchLocal(term)
            results = GlobalSearchIndex.search(term, catalogPodcasts, catalogEpisodes, localMatches, downloadTasks)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            error = "جست‌وجو انجام نشد. دوباره تلاش کنید."
            results = emptyList()
        } finally {
            isLoading = false
        }
    }

    Column(
        modifier = modifier.fillMaxSize().background(AuralisColors.BackgroundDeep)
            .padding(horizontal = AuralisSpacing.X4),
        verticalArrangement = Arrangement.spacedBy(AuralisSpacing.X3),
    ) {
        AuralisText(
            text = "جست‌وجوی سراسری",
            color = AuralisColors.TextPrimary,
            fontSize = AuralisTypeScale.TitleLargeMax,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = AuralisSpacing.X4),
        )
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().semantics {
                contentDescription = "جست‌وجو در کاتالوگ، کتابخانه و دانلودها"
            },
            singleLine = true,
            shape = RoundedCornerShape(AuralisCorners.Card),
            placeholder = { AuralisText("نام پادکست یا قسمت را بنویسید", color = AuralisColors.TextSecondary) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    TextButton(onClick = { query = "" }) {
                        AuralisText("پاک کردن", color = AuralisColors.TextSecondary, fontSize = AuralisTypeScale.Caption)
                    }
                }
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = AuralisColors.TextPrimary,
                unfocusedTextColor = AuralisColors.TextPrimary,
                focusedBorderColor = AuralisColors.AccentCyan,
                unfocusedBorderColor = AuralisColors.BorderSubtle,
                cursorColor = AuralisColors.AccentCyan,
            ),
        )

        when {
            GlobalSearchIndex.normalize(query).isBlank() -> AuralisText(
                text = "در کاتالوگ، کتابخانه و صف دانلودها جست‌وجو کنید.",
                color = AuralisColors.TextSecondary,
                fontSize = AuralisTypeScale.BodyMedium,
            )
            isLoading -> CircularProgressIndicator(color = AuralisColors.AccentCyan)
            error != null -> AuralisText(text = error!!, color = AuralisColors.Error, fontSize = AuralisTypeScale.BodyMedium)
            results.isEmpty() -> AuralisText(
                text = "نتیجه‌ای برای «" + query + "» پیدا نشد.",
                color = AuralisColors.TextSecondary,
                fontSize = AuralisTypeScale.BodyMedium,
            )
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(AuralisSpacing.X2),
            ) {
                item {
                    AuralisText(
                        text = results.size.toString() + " نتیجه",
                        color = AuralisColors.TextSecondary,
                        fontSize = AuralisTypeScale.Caption,
                    )
                }
                items(results, key = { it.id }) { result ->
                    Surface(
                        modifier = Modifier.fillMaxWidth().then(
                            if (result.isActionable) Modifier.clickable { onResultClick(result) } else Modifier
                        ),
                        color = AuralisColors.SurfaceElevated,
                        shape = RoundedCornerShape(AuralisCorners.Card),
                    ) {
                        Column(modifier = Modifier.padding(AuralisSpacing.X3)) {
                            AuralisText(
                                text = result.title,
                                color = AuralisColors.TextPrimary,
                                fontSize = AuralisTypeScale.BodyLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                            if (result.subtitle.isNotBlank()) {
                                AuralisText(
                                    text = result.subtitle,
                                    color = AuralisColors.TextSecondary,
                                    fontSize = AuralisTypeScale.Caption,
                                )
                            }
                            AuralisText(
                                text = result.sourceLabels.joinToString(" · "),
                                color = AuralisColors.AccentCyan,
                                fontSize = AuralisTypeScale.Caption,
                            )
                        }
                    }
                }
            }
        }
    }
}
