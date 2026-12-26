package com.auralis.app.ui.screens

import com.auralis.app.ui.components.AuralisText
import com.auralis.app.ui.components.FeatureTourCatalog
import com.auralis.app.ui.components.FeatureTourIsHosted
import com.auralis.app.ui.components.FeatureTourHost
import com.auralis.app.ui.components.featureTourTarget

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.auralis.app.data.Episode
import com.auralis.app.data.rss.FeedSubscriptionRepository
import com.auralis.app.data.catalog.CatalogCategory
import com.auralis.app.data.catalog.CatalogEpisode
import com.auralis.app.data.catalog.CatalogLoadState
import com.auralis.app.data.catalog.CatalogPodcast
import com.auralis.app.data.catalog.CatalogRepository
import com.auralis.app.data.download.DownloadIdentity
import com.auralis.app.ui.components.AuralisErrorBanner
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
import kotlinx.coroutines.launch

@Composable
fun ExploreScreen(
    onImportClick: () -> Unit,
    onStreamEpisode: (CatalogPodcast, CatalogEpisode) -> Unit = { _, _ -> },
    onQueueEpisode: (CatalogPodcast, CatalogEpisode) -> Unit = { _, _ -> },
    onPlayNextEpisode: (CatalogPodcast, CatalogEpisode) -> Unit = { _, _ -> },
    onDownloadEpisode: (CatalogPodcast, CatalogEpisode) -> Unit = { _, _ -> },
    onCancelDownload: (CatalogPodcast, CatalogEpisode) -> Unit = { _, _ -> },
    downloadedIdentities: Set<DownloadIdentity> = emptySet(),
    downloadingIdentities: Set<DownloadIdentity> = emptySet(),
    downloadProgress: Map<DownloadIdentity, Float> = emptyMap(),
    downloadErrors: Map<DownloadIdentity, String> = emptyMap(),
    libraryIdentities: Set<DownloadIdentity> = emptySet(),
    favoriteIdentities: Set<DownloadIdentity> = emptySet(),
    isDownloaded: (DownloadIdentity) -> Boolean = { downloadedIdentities.contains(it) },
    onAddToLibrary: suspend (CatalogPodcast, CatalogEpisode) -> Unit = { _, _ -> },
    onRemoveFromLibrary: suspend (CatalogPodcast, CatalogEpisode) -> Unit = { _, _ -> },
    onSetCatalogFavorite: suspend (CatalogPodcast, CatalogEpisode, Boolean) -> Unit = { _, _, _ -> },
    catalogRepository: CatalogRepository = remember { CatalogRepository() },
    feedSubscriptionRepository: FeedSubscriptionRepository? = null,
    onPlayFeedEpisode: (Episode) -> Unit = {},
    onDownloadFeedEpisode: (Episode) -> Unit = {},
    modifier: Modifier = Modifier,
    initialPodcastId: String? = null,
    onInitialPodcastOpened: () -> Unit = {},
) {
    var selectedCategoryId by remember { mutableStateOf<String?>(null) }
    var selectedPodcast by remember { mutableStateOf<CatalogPodcast?>(null) }
    var showingFeedSubscriptions by remember { mutableStateOf(false) }
    var selectedRootSection by remember { mutableStateOf<String?>(null) }
    val categories by catalogRepository.observeCategories().collectAsState(initial = emptyList())
    val collectionsFlow = remember(selectedCategoryId, catalogRepository) {
        selectedCategoryId?.let(catalogRepository::observeCategoryCollections)
            ?: catalogRepository.observePodcasts()
    }
    val collections by collectionsFlow.collectAsState(initial = emptyList())
    val catalogLoadState by catalogRepository.loadState.collectAsState()
    val scope = rememberCoroutineScope()
    val retryCatalog: () -> Unit = {
        scope.launch { catalogRepository.refresh() }
        Unit
    }

    LaunchedEffect(catalogRepository) {
        catalogRepository.refresh()
    }
    LaunchedEffect(initialPodcastId, collections) {
        val requestedId = initialPodcastId ?: return@LaunchedEffect
        val match = collections.firstOrNull { it.id == requestedId }
        if (match != null) {
            selectedCategoryId = null
            selectedPodcast = match
            onInitialPodcastOpened()
        }
    }
    LaunchedEffect(categories, selectedCategoryId) {
        if (selectedCategoryId != null && categories.none { it.id == selectedCategoryId }) {
            selectedCategoryId = null
        }
    }

    BackHandler(enabled = selectedPodcast != null || selectedCategoryId != null || showingFeedSubscriptions || selectedRootSection != null) {
        if (showingFeedSubscriptions) {
            showingFeedSubscriptions = false
        } else if (selectedPodcast != null) {
            selectedPodcast = null
        } else if (selectedCategoryId != null) {
            selectedCategoryId = null
        } else {
            selectedRootSection = null
        }
    }

    val nestedToursEnabled = FeatureTourIsHosted()

    if (showingFeedSubscriptions && feedSubscriptionRepository != null) {
        FeatureTourHost(screenKey = FeatureTourCatalog.SUBSCRIPTIONS, steps = FeatureTourCatalog.steps(FeatureTourCatalog.SUBSCRIPTIONS), enabled = nestedToursEnabled) {
FeedSubscriptionsScreen(
            repository = feedSubscriptionRepository,
            onBack = { showingFeedSubscriptions = false },
            onPlayEpisode = onPlayFeedEpisode,
            onDownloadEpisode = onDownloadFeedEpisode,
        )
        }

        return
    }

    val podcast = selectedPodcast
    if (podcast != null) {
        FeatureTourHost(screenKey = FeatureTourCatalog.PODCAST_DETAIL, steps = FeatureTourCatalog.steps(FeatureTourCatalog.PODCAST_DETAIL), enabled = nestedToursEnabled) {
        CatalogPodcastDetailScreen(
            podcast = podcast,
            catalogRepository = catalogRepository,
            downloadedIdentities = downloadedIdentities,
            downloadingIdentities = downloadingIdentities,
            downloadProgress = downloadProgress,
            downloadErrors = downloadErrors,
            libraryIdentities = libraryIdentities,
            favoriteIdentities = favoriteIdentities,
            isDownloaded = isDownloaded,
            loadState = catalogLoadState,
            onRetryCatalog = retryCatalog,
            onAddToLibrary = { episode -> onAddToLibrary(podcast, episode) },
            onRemoveFromLibrary = { episode -> onRemoveFromLibrary(podcast, episode) },
            onSetFavorite = { episode, favorite -> onSetCatalogFavorite(podcast, episode, favorite) },
            onBack = { selectedPodcast = null },
            onPlayEpisode = { episode -> onStreamEpisode(podcast, episode) },
            onQueueEpisode = { episode -> onQueueEpisode(podcast, episode) },
            onPlayNextEpisode = { episode -> onPlayNextEpisode(podcast, episode) },
            onDownloadEpisode = { episode -> onDownloadEpisode(podcast, episode) },
            onCancelDownload = { episode -> onCancelDownload(podcast, episode) },
            modifier = modifier,
        )
        }
        return
    }

    val selectedCategory = categories.firstOrNull { it.id == selectedCategoryId }
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(AuralisColors.BackgroundDeep)
            .testTag("explore-list")
            .padding(horizontal = AuralisSpacing.X4),
        contentPadding = PaddingValues(bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(AuralisSpacing.X2),
    ) {
        item {
            AuralisText(
                text = "کاوش",
                color = AuralisColors.TextPrimary,
                fontSize = AuralisTypeScale.TitleLargeMax,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = AuralisSpacing.X4),
            )
            AuralisText(
                text = "موضوع را انتخاب کنید و مجموعه‌های صوتی را مرور کنید.",
                color = AuralisColors.TextSecondary,
                fontSize = AuralisTypeScale.Caption,
                modifier = Modifier.padding(bottom = AuralisSpacing.X2),
            )
            CatalogLoadStatus(loadState = catalogLoadState, onRetry = retryCatalog)
            if (selectedRootSection == null) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = AuralisSpacing.X2),
                    horizontalArrangement = Arrangement.spacedBy(AuralisSpacing.X2),
                ) {
                    if (feedSubscriptionRepository != null) {
                        Surface(
                            onClick = { showingFeedSubscriptions = true },
                            color = AuralisColors.Surface,
                            shape = RoundedCornerShape(AuralisCorners.Card),
                            modifier = Modifier.weight(1f).featureTourTarget("explore_subscriptions"),
                        ) {
                            AuralisText("RSS و Atom", color = AuralisColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = AuralisTypeScale.Caption, modifier = Modifier.padding(horizontal = AuralisSpacing.X2, vertical = AuralisSpacing.X3))
                        }
                    }
                    Surface(
                        onClick = { selectedRootSection = "categories" },
                        color = AuralisColors.Surface,
                        shape = RoundedCornerShape(AuralisCorners.Card),
                        modifier = Modifier.weight(1f),
                    ) {
                        AuralisText("دسته‌بندی‌های موضوعی", color = AuralisColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = AuralisTypeScale.Caption, modifier = Modifier.padding(horizontal = AuralisSpacing.X2, vertical = AuralisSpacing.X3))
                    }
                    Surface(
                        onClick = onImportClick,
                        color = AuralisColors.Surface,
                        shape = RoundedCornerShape(AuralisCorners.Card),
                        modifier = Modifier.weight(1f),
                    ) {
                        AuralisText("وارد کردن فایل صوتی", color = AuralisColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = AuralisTypeScale.Caption, modifier = Modifier.padding(horizontal = AuralisSpacing.X2, vertical = AuralisSpacing.X3))
                    }
                }
            } else {
                TextButton(onClick = { selectedRootSection = null; selectedCategoryId = null }) {
                    AuralisText("‹ بازگشت به کاوش", color = AuralisColors.TextSecondary)
                }
            }
        }

        if (selectedRootSection == "categories" && selectedCategory == null) {
            item {
                AuralisText(
                    text = "دسته‌بندی‌های موضوعی",
                    color = AuralisColors.TextPrimary,
                    fontSize = AuralisTypeScale.TitleMediumMin,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.featureTourTarget("explore_categories").padding(vertical = AuralisSpacing.X2),
                )
            }
            if (categories.isEmpty()) {
                item {
                    EmptyExploreMessage("فعلاً دسته‌بندی‌ای برای نمایش وجود ندارد.")
                }
            } else {
                items(categories, key = { it.id }) { category ->
                    CategoryCard(
                        category = category,
                        onClick = { selectedCategoryId = category.id },
                    )
                }
            }
        } else if (selectedRootSection == "categories" && selectedCategory != null) {
            item {
                TextButton(
                    onClick = { selectedCategoryId = null },
                    modifier = Modifier.semantics { contentDescription = "بازگشت به دسته‌بندی‌ها" },
                ) {
                    AuralisText("‹ دسته‌بندی‌ها", color = AuralisColors.TextSecondary)
                }
                AuralisText(
                    text = selectedCategory.title,
                    color = AuralisColors.TextPrimary,
                    fontSize = AuralisTypeScale.TitleLargeMin,
                    fontWeight = FontWeight.SemiBold,
                )
                if (selectedCategory.description.isNotBlank()) {
                    AuralisText(
                        text = selectedCategory.description,
                        color = AuralisColors.TextSecondary,
                        fontSize = AuralisTypeScale.BodyMedium,
                    )
                }
                AuralisText(
                    text = "مجموعه‌ها",
                    color = AuralisColors.TextPrimary,
                    fontSize = AuralisTypeScale.TitleMediumMin,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = AuralisSpacing.X3, bottom = AuralisSpacing.Base),
                )
            }
            if (collections.isEmpty()) {
                item { EmptyExploreMessage("در این دسته‌بندی مجموعه‌ای پیدا نشد.") }
            } else {
                items(collections, key = { it.id }) { collection ->
                    CollectionCard(
                        podcast = collection,
                        onClick = { selectedPodcast = collection },
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryCard(
    category: CatalogCategory,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        color = AuralisColors.Surface,
        shape = RoundedCornerShape(AuralisCorners.Card),
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = "دسته‌بندی ${category.title}" },
    ) {
        Row(
            modifier = Modifier.padding(AuralisSpacing.X4),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PodcastArtwork(
                coverUrl = category.artworkUrl,
                title = category.title,
                modifier = Modifier.size(64.dp),
            )
            Spacer(modifier = Modifier.width(AuralisSpacing.X3))
            Column(modifier = Modifier.weight(1f)) {
                AuralisText(
                    text = category.title,
                    color = AuralisColors.TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                )
                if (category.description.isNotBlank()) {
                    AuralisText(
                        text = category.description,
                        color = AuralisColors.TextSecondary,
                        fontSize = AuralisTypeScale.Caption,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun CollectionCard(
    podcast: CatalogPodcast,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        color = AuralisColors.Surface,
        shape = RoundedCornerShape(AuralisCorners.Card),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(AuralisSpacing.X4),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PodcastArtwork(
                coverUrl = podcast.coverUrl,
                title = podcast.title,
                modifier = Modifier.size(64.dp),
            )
            Spacer(modifier = Modifier.width(AuralisSpacing.X3))
            Column(modifier = Modifier.weight(1f)) {
                AuralisText(
                    text = podcast.title,
                    color = AuralisColors.TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (podcast.description.isNotBlank()) {
                    AuralisText(
                        text = podcast.description,
                        color = AuralisColors.TextSecondary,
                        fontSize = AuralisTypeScale.Caption,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                AuralisText(
                    text = localizedEpisodeCount(podcast.episodeCount),
                    color = AuralisColors.TextTertiary,
                    fontSize = AuralisTypeScale.Caption,
                )
            }
        }
    }
}

@Composable
private fun EmptyExploreMessage(message: String) {
    AuralisText(
        text = message,
        color = AuralisColors.TextSecondary,
        fontSize = AuralisTypeScale.BodyMedium,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = AuralisSpacing.X8),
    )
}

@Composable
internal fun CatalogLoadStatus(
    loadState: CatalogLoadState,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (loadState) {
        CatalogLoadState.Idle,
        is CatalogLoadState.Success -> Unit
        CatalogLoadState.Loading -> {
            Column(modifier = modifier.fillMaxWidth()) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = AuralisColors.PrimaryBlue,
                    trackColor = AuralisColors.SurfaceElevated,
                )
                AuralisText(
                    text = "در حال بررسی به‌روزرسانی کاتالوگ…",
                    color = AuralisColors.TextTertiary,
                    fontSize = AuralisTypeScale.Caption,
                    modifier = Modifier.padding(top = AuralisSpacing.X2),
                )
            }
        }
        is CatalogLoadState.Error -> {
            AuralisErrorBanner(
                message = "دریافت کاتالوگ آنلاین ناموفق بود؛ محتوای قبلی حفظ شده است.",
                actionLabel = "تلاش دوباره",
                onAction = onRetry,
                modifier = modifier,
            )
        }
        is CatalogLoadState.Skipped -> {
            AuralisText(
                text = "دریافت آنلاین غیرفعال است؛ محتوای موجود نمایش داده می‌شود.",
                color = AuralisColors.TextTertiary,
                fontSize = AuralisTypeScale.Caption,
                modifier = modifier.padding(vertical = AuralisSpacing.X2),
            )
        }
    }
}

@Composable
internal fun PodcastArtwork(
    coverUrl: String?,
    title: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(AuralisCorners.Artwork))
            .background(
                Brush.linearGradient(
                    listOf(AuralisColors.PrimaryBlue, AuralisColors.PrimaryViolet),
                ),
            )
            .semantics { contentDescription = "جلد پادکست $title" },
        contentAlignment = Alignment.Center,
    ) {
        AuralisText(
            text = title.trim().take(1).ifBlank { "A" },
            color = Color.White,
            fontWeight = FontWeight.Bold,
        )
        if (!coverUrl.isNullOrBlank()) {
            AsyncImage(
                model = coverUrl,
                contentDescription = "تصویر جلد $title",
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
