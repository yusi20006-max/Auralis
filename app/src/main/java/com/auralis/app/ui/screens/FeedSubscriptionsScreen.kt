package com.auralis.app.ui.screens

import com.auralis.app.ui.components.AuralisText
import com.auralis.app.ui.components.featureTourTarget

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.auralis.app.data.Episode
import com.auralis.app.data.db.FeedSubscriptionEntity
import com.auralis.app.data.rss.FeedSubscriptionRepository
import com.auralis.app.data.download.AutoDownloadPreferences
import com.auralis.app.data.download.AutoDownloadScheduler
import com.auralis.app.data.download.DownloadQueueScheduler
import com.auralis.app.data.rss.OpmlCodec
import com.auralis.app.data.rss.OpmlFeed
import com.auralis.app.data.rss.OpmlImportEntry
import com.auralis.app.data.rss.OpmlImportStatus
import com.auralis.app.ui.format.PersianDateFormatter
import com.auralis.app.ui.format.LocalizedDateFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

@Composable
fun FeedSubscriptionsScreen(
    repository: FeedSubscriptionRepository,
    onBack: () -> Unit,
    onPlayEpisode: (Episode) -> Unit,
    onDownloadEpisode: (Episode) -> Unit,
) {
    val context = LocalContext.current
    val feeds by repository.observeSubscriptions().collectAsState(initial = emptyList())
    var url by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var addFeedMessage by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var selectedFeedIds by remember { mutableStateOf(emptySet<String>()) }
    val autoPreferences = remember(context) { AutoDownloadPreferences(context) }
    var autoDownloadsEnabled by remember { mutableStateOf(autoPreferences.enabled) }
    var autoWifiOnly by remember { mutableStateOf(autoPreferences.wifiOnly) }
    var autoChargingOnly by remember { mutableStateOf(autoPreferences.chargingOnly) }
    var autoFeedIds by remember { mutableStateOf(autoPreferences.selectedFeedIds) }
    var maxAutoEpisodes by remember { mutableStateOf(autoPreferences.maxEpisodesPerRun.toFloat()) }
    var maxAutoQueue by remember { mutableStateOf(autoPreferences.maxQueuedEpisodes.toFloat()) }
    var maxAutoStorageGb by remember { mutableStateOf(autoPreferences.maxStorageBytes.toFloat() / (1024f * 1024f * 1024f)) }
    var importPreview by remember { mutableStateOf<List<OpmlImportEntry>?>(null) }
    var selectedImportUrls by remember { mutableStateOf(emptySet<String>()) }
    var unsupportedOutlineCount by remember { mutableStateOf(0) }
    var pendingExportContent by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                busy = true
                message = null
                try {
                    val previewData = withContext(Dispatchers.IO) {
                        val xml = readBoundedOpml(context, uri)
                        val document = OpmlCodec.parse(xml)
                        val plan = OpmlCodec.planImport(document, feeds.map { it.url })
                        document.unsupportedOutlineCount to plan
                    }
                    unsupportedOutlineCount = previewData.first
                    importPreview = previewData.second
                    selectedImportUrls = emptySet()
                    message = "پیش‌نمایش آماده است؛ هیچ اشتراکی هنوز اضافه نشده."
                } catch (failure: Exception) {
                    importPreview = null
                    message = failure.message ?: "خواندن فایل OPML ناموفق بود."
                } finally {
                    busy = false
                }
            }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/xml"),
    ) { uri ->
        val content = pendingExportContent
        pendingExportContent = null
        if (uri != null && content != null) {
            scope.launch {
                busy = true
                try {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { output ->
                            output.write(content.toByteArray(Charsets.UTF_8))
                        } ?: error("امکان نوشتن فایل وجود ندارد.")
                    }
                    message = "فایل OPML با موفقیت ذخیره شد."
                } catch (failure: Exception) {
                    message = failure.message ?: "ذخیره فایل OPML ناموفق بود."
                } finally {
                    busy = false
                }
            }
        }
    }

    val selectedFeeds = feeds.filter { it.id in selectedFeedIds }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                AuralisText("اشتراک‌های پادکست")
                TextButton(onClick = onBack) { AuralisText("بازگشت") }
            }
        }
        item {
            Card(Modifier.fillMaxWidth().featureTourTarget("subscriptions_auto")) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AuralisText("دانلود خودکار اپیزودهای جدید")
                    AuralisText("به‌صورت پیش‌فرض خاموش است. فقط Feedهای انتخاب‌شده، با Wi-Fi و هنگام اتصال شارژر بررسی می‌شوند.")
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        AuralisText(if (autoDownloadsEnabled) "فعال" else "خاموش")
                        Checkbox(checked = autoDownloadsEnabled, onCheckedChange = { enabled ->
                            autoDownloadsEnabled = enabled
                            autoPreferences.setEnabled(enabled)
                            AutoDownloadScheduler.update(context)
                            if (enabled) DownloadQueueScheduler.enqueueAutomatic(context)
                        })
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        AuralisText("فقط Wi-Fi")
                        Checkbox(checked = autoWifiOnly, onCheckedChange = {
                            autoWifiOnly = it
                            autoPreferences.setWifiOnly(it)
                            if (autoDownloadsEnabled) AutoDownloadScheduler.update(context)
                        })
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        AuralisText("فقط هنگام اتصال شارژر")
                        Checkbox(checked = autoChargingOnly, onCheckedChange = {
                            autoChargingOnly = it
                            autoPreferences.setChargingOnly(it)
                            if (autoDownloadsEnabled) AutoDownloadScheduler.update(context)
                        })
                    }
                    AuralisText(PersianDateFormatter.run { "حداکثر اپیزود در هر بررسی: ${maxAutoEpisodes.toInt()}".toPersianDigits() })
                    Slider(value = maxAutoEpisodes, onValueChange = { maxAutoEpisodes = it },
                        onValueChangeFinished = { autoPreferences.setMaxEpisodesPerRun(maxAutoEpisodes.toInt()) },
                        valueRange = 1f..20f, steps = 18)
                    AuralisText(PersianDateFormatter.run { "حداکثر صف خودکار: ${maxAutoQueue.toInt()} اپیزود".toPersianDigits() })
                    Slider(value = maxAutoQueue, onValueChange = { maxAutoQueue = it },
                        onValueChangeFinished = { autoPreferences.setMaxQueuedEpisodes(maxAutoQueue.toInt()) },
                        valueRange = 1f..50f, steps = 48)
                    AuralisText("سقف فضای تخمینی: ${maxAutoStorageGb} گیگابایت")
                    Slider(value = maxAutoStorageGb, onValueChange = { maxAutoStorageGb = it },
                        onValueChangeFinished = { autoPreferences.setMaxStorageBytes((maxAutoStorageGb * 1024f * 1024f * 1024f).toLong()) },
                        valueRange = 0.125f..10f)
                }
            }
        }
        item {
            OutlinedTextField(
                value = url,
                onValueChange = { url = it; message = null },
                modifier = Modifier.fillMaxWidth().featureTourTarget("subscriptions_add"),
                label = { AuralisText("نشانی RSS یا Atom") },
                placeholder = { AuralisText("https://example.com/feed.xml") },
                singleLine = true,
            )
            Button(
                onClick = {
                    val submittedUrl = url.trim()
                    if (submittedUrl.isNotEmpty() && !busy) {
                        busy = true
                        addFeedMessage = "در حال بررسی و دریافت فید…"
                        scope.launch {
                            try {
                                repository.addFeed(submittedUrl)
                                url = ""
                                addFeedMessage = "اشتراک با موفقیت اضافه شد."
                            } catch (failure: Exception) {
                                addFeedMessage = failure.message ?: "افزودن اشتراک ناموفق بود."
                            } finally {
                                busy = false
                            }
                        }
                    }
                },
                enabled = !busy && url.isNotBlank(),
                modifier = Modifier.padding(top = 8.dp),
            ) { AuralisText(if (busy) "در حال بررسی…" else "افزودن اشتراک") }
            addFeedMessage?.let { status ->
                AuralisText(status, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
            }
        }
        item {
            Card(Modifier.fillMaxWidth().featureTourTarget("subscriptions_opml")) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AuralisText("انتقال اشتراک‌ها با OPML")
                    AuralisText("فایل را وارد کنید تا پیش از افزودن، فهرست و وضعیت Feedها را بررسی کنید.")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { importLauncher.launch(arrayOf("*/*")) },
                            enabled = !busy,
                        ) { AuralisText("وارد کردن OPML") }
                        Button(
                            onClick = {
                                if (selectedFeeds.isNotEmpty()) {
                                    try {
                                        pendingExportContent = OpmlCodec.export(
                                            selectedFeeds.map { OpmlFeed(it.title, it.url) },
                                        )
                                        exportLauncher.launch("auralis-subscriptions.opml")
                                    } catch (failure: Exception) {
                                        message = failure.message ?: "ساخت فایل OPML ناموفق بود."
                                    }
                                }
                            },
                            enabled = !busy && selectedFeeds.isNotEmpty(),
                        ) { AuralisText(PersianDateFormatter.run { "خروجی OPML (${selectedFeeds.size})".toPersianDigits() }) }
                    }
                    if (feeds.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                selectedFeedIds = if (selectedFeedIds.size == feeds.size) {
                                    emptySet()
                                } else {
                                    feeds.map { it.id }.toSet()
                                }
                            },
                        ) {
                            AuralisText(if (selectedFeedIds.size == feeds.size) "لغو انتخاب همه" else "انتخاب همه برای خروجی")
                        }
                    }
                }
            }
        }
        message?.let { status ->
            item { AuralisText(status, modifier = Modifier.fillMaxWidth()) }
        }
        if (importPreview != null) {
            item {
                val preview = importPreview.orEmpty()
                val validCount = preview.count { it.status == OpmlImportStatus.VALID }
                val duplicateCount = preview.count { it.status == OpmlImportStatus.DUPLICATE }
                val invalidCount = preview.count { it.status == OpmlImportStatus.INVALID }
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        AuralisText("پیش‌نمایش فایل OPML")
                        AuralisText(PersianDateFormatter.run { "قابل افزودن: $validCount | تکراری: $duplicateCount | نامعتبر: $invalidCount".toPersianDigits() })
                        AuralisText(PersianDateFormatter.run { "قالب پشتیبانی‌نشده: $unsupportedOutlineCount".toPersianDigits() })
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = {
                                selectedImportUrls = if (selectedImportUrls.size == validCount) {
                                    emptySet()
                                } else {
                                    preview.filter { it.status == OpmlImportStatus.VALID }
                                        .mapNotNull { it.normalizedUrl }.toSet()
                                }
                            }) { AuralisText("انتخاب Feedهای معتبر") }
                            TextButton(onClick = {
                                importPreview = null
                                selectedImportUrls = emptySet()
                            }) { AuralisText("بستن پیش‌نمایش") }
                        }
                        Button(
                            onClick = {
                                val selected = preview.filter {
                                    it.status == OpmlImportStatus.VALID && it.normalizedUrl in selectedImportUrls
                                }
                                if (selected.isNotEmpty()) {
                                    busy = true
                                    scope.launch {
                                        var added = 0
                                        var failed = 0
                                        val completedUrls = mutableSetOf<String>()
                                        selected.forEach { entry ->
                                            try {
                                                repository.addFeed(entry.normalizedUrl ?: entry.url)
                                                entry.normalizedUrl?.let(completedUrls::add)
                                                added += 1
                                            } catch (_: Exception) {
                                                failed += 1
                                            }
                                        }
                                        importPreview = importPreview.orEmpty().map { entry ->
                                            if (entry.normalizedUrl in completedUrls && entry.status == OpmlImportStatus.VALID) {
                                                entry.copy(status = OpmlImportStatus.DUPLICATE, reason = "به اشتراک‌ها اضافه شد.")
                                            } else entry
                                        }
                                        selectedImportUrls = emptySet()
                                        message = PersianDateFormatter.run { "افزوده شد: $added | ناموفق: $failed".toPersianDigits() }
                                        busy = false
                                    }
                                }
                            },
                            enabled = !busy && selectedImportUrls.isNotEmpty(),
                        ) { AuralisText(if (busy) "در حال افزودن…" else "افزودن Feedهای انتخاب‌شده") }
                    }
                }
            }
            itemsIndexed(importPreview.orEmpty(), key = { index, entry -> "opml-$index-${entry.url}" }) { _, entry ->
                OpmlPreviewRow(
                    entry = entry,
                    checked = entry.normalizedUrl != null && entry.normalizedUrl in selectedImportUrls,
                    onCheckedChange = { checked ->
                        val key = entry.normalizedUrl
                        if (key != null) {
                            selectedImportUrls = if (checked) selectedImportUrls + key else selectedImportUrls - key
                        }
                    },
                )
            }
        }
        if (feeds.isEmpty()) {
            item { AuralisText("هنوز اشتراکی اضافه نشده است.") }
        } else {
            items(feeds, key = { it.id }) { feed ->
                FeedCard(
                    feed = feed,
                    repository = repository,
                    selected = feed.id in selectedFeedIds,
                    onSelectedChange = { checked ->
                        selectedFeedIds = if (checked) selectedFeedIds + feed.id else selectedFeedIds - feed.id
                    },
                    autoSelected = feed.id in autoFeedIds,
                    onAutoSelectionChange = { checked ->
                        autoFeedIds = if (checked) autoFeedIds + feed.id else autoFeedIds - feed.id
                        autoPreferences.setFeedSelected(feed.id, checked)
                        if (!checked) AutoDownloadScheduler.removePendingForFeed(context, feed.id)
                        if (autoDownloadsEnabled) {
                            AutoDownloadScheduler.update(context)
                            if (checked) DownloadQueueScheduler.enqueue(context)
                        }
                    },
                    onPlayEpisode = onPlayEpisode,
                    onDownloadEpisode = onDownloadEpisode,
                    onRemove = {
                        selectedFeedIds = selectedFeedIds - feed.id
                        autoFeedIds = autoFeedIds - feed.id
                        autoPreferences.setFeedSelected(feed.id, false)
                        AutoDownloadScheduler.removePendingForFeed(context, feed.id)
                    },
                )
            }
        }
    }
}

@Composable
private fun OpmlPreviewRow(
    entry: OpmlImportEntry,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Checkbox(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = entry.status == OpmlImportStatus.VALID,
            )
            Column(Modifier.weight(1f)) {
                AuralisText(entry.title)
                AuralisText(entry.url)
                AuralisText(
                    when (entry.status) {
                        OpmlImportStatus.VALID -> "قابل افزودن"
                        OpmlImportStatus.DUPLICATE -> entry.reason ?: "تکراری"
                        OpmlImportStatus.INVALID -> entry.reason ?: "نامعتبر"
                    },
                )
            }
        }
    }
}

@Composable
private fun FeedCard(
    feed: FeedSubscriptionEntity,
    repository: FeedSubscriptionRepository,
    selected: Boolean,
    onSelectedChange: (Boolean) -> Unit,
    autoSelected: Boolean,
    onAutoSelectionChange: (Boolean) -> Unit,
    onPlayEpisode: (Episode) -> Unit,
    onDownloadEpisode: (Episode) -> Unit,
    onRemove: () -> Unit,
) {
    val episodes by repository.observeEpisodes(feed.id).collectAsState(initial = emptyList())
    var status by remember(feed.id) { mutableStateOf<String?>(feed.lastError) }
    var refreshing by remember(feed.id) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(feed.lastError) {
        if (!feed.lastError.isNullOrBlank()) status = feed.lastError
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    AuralisText(feed.title)
                    AuralisText(feed.url)
                }
                Checkbox(checked = selected, onCheckedChange = onSelectedChange)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                AuralisText("دانلود خودکار اپیزودهای جدید")
                Checkbox(checked = autoSelected, onCheckedChange = onAutoSelectionChange)
            }
            LocalizedDateFormatter.formatDate(feed.lastFetchedAt, LocalConfiguration.current.locales[0])?.let { fetchedDate ->
                AuralisText("آخرین بررسی: $fetchedDate")
            }
            if (feed.description.isNotBlank()) AuralisText(feed.description)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = {
                    if (!refreshing) scope.launch {
                        refreshing = true
                        status = "در حال به‌روزرسانی…"
                        status = runCatching { repository.refresh(feed.id); "به‌روز شد." }
                            .getOrElse { it.message ?: "به‌روزرسانی ناموفق بود." }
                        refreshing = false
                    }
                }, enabled = !refreshing) {
                    AuralisText(if (refreshing) "در حال بررسی…" else if (!feed.lastError.isNullOrBlank()) "تلاش مجدد" else "به‌روزرسانی")
                }
                TextButton(onClick = {
                    scope.launch {
                        repository.removeSubscription(feed.id)
                        onRemove()
                    }
                }) { AuralisText("حذف اشتراک") }
            }
            status?.let { AuralisText(it) }
            episodes.take(5).forEach { episode ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = { onPlayEpisode(episode) }) { AuralisText(episode.title) }
                    TextButton(onClick = { onDownloadEpisode(episode) }) { AuralisText("دانلود") }
                }
            }
            if (episodes.isEmpty()) AuralisText("قسمتی برای نمایش وجود ندارد.")
        }
    }
}

private fun readBoundedOpml(context: Context, uri: Uri): String {
    val output = ByteArrayOutputStream()
    context.contentResolver.openInputStream(uri)?.use { input ->
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            if (total > OpmlCodec.MAX_OPML_BYTES) throw com.auralis.app.data.rss.OpmlException.TooLarge()
            output.write(buffer, 0, count)
        }
    } ?: error("امکان خواندن فایل انتخاب‌شده وجود ندارد.")
    return output.toByteArray().toString(Charsets.UTF_8)
}
