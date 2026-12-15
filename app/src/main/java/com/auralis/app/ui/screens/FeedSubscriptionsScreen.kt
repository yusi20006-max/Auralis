package com.auralis.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.auralis.app.data.Episode
import com.auralis.app.data.db.FeedSubscriptionEntity
import com.auralis.app.data.rss.FeedSubscriptionRepository
import kotlinx.coroutines.launch

@Composable
fun FeedSubscriptionsScreen(
    repository: FeedSubscriptionRepository,
    onBack: () -> Unit,
    onPlayEpisode: (Episode) -> Unit,
    onDownloadEpisode: (Episode) -> Unit,
) {
    val feeds by repository.observeSubscriptions().collectAsState(initial = emptyList())
    var url by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("اشتراک‌های پادکست")
            TextButton(onClick = onBack) { Text("بازگشت") }
        }
        OutlinedTextField(
            value = url,
            onValueChange = { url = it; message = null },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("نشانی RSS یا Atom") },
            placeholder = { Text("https://example.com/feed.xml") },
            singleLine = true,
        )
        Button(
            onClick = {
                busy = true
                message = null
                scope.launch {
                    try {
                        repository.addFeed(url)
                        url = ""
                        message = "اشتراک با موفقیت اضافه شد."
                    } catch (failure: Exception) {
                        message = failure.message ?: "افزودن اشتراک ناموفق بود."
                    } finally {
                        busy = false
                    }
                }
            },
            enabled = !busy && url.isNotBlank(),
        ) { Text(if (busy) "در حال بررسی…" else "افزودن اشتراک") }
        message?.let { Text(it) }
        if (feeds.isEmpty()) Text("هنوز اشتراکی اضافه نشده است.")
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(feeds, key = { it.id }) { feed ->
                FeedCard(feed, repository, onPlayEpisode, onDownloadEpisode)
            }
        }
    }
}

@Composable
private fun FeedCard(
    feed: FeedSubscriptionEntity,
    repository: FeedSubscriptionRepository,
    onPlayEpisode: (Episode) -> Unit,
    onDownloadEpisode: (Episode) -> Unit,
) {
    val episodes by repository.observeEpisodes(feed.id).collectAsState(initial = emptyList())
    var status by remember(feed.id) { mutableStateOf<String?>(feed.lastError) }
    val scope = rememberCoroutineScope()
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(feed.title)
            Text(feed.url)
            if (feed.description.isNotBlank()) Text(feed.description)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = {
                    scope.launch {
                        status = "در حال به‌روزرسانی…"
                        status = runCatching { repository.refresh(feed.id); "به‌روز شد." }
                            .getOrElse { it.message ?: "به‌روزرسانی ناموفق بود." }
                    }
                }) { Text("به‌روزرسانی") }
                TextButton(onClick = {
                    scope.launch { repository.removeSubscription(feed.id) }
                }) { Text("حذف اشتراک") }
            }
            status?.let { Text(it) }
            episodes.take(5).forEach { episode ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = { onPlayEpisode(episode) }) { Text(episode.title) }
                    TextButton(onClick = { onDownloadEpisode(episode) }) { Text("دانلود") }
                }
            }
            if (episodes.isEmpty()) Text("قسمتی برای نمایش وجود ندارد.")
        }
    }
}
