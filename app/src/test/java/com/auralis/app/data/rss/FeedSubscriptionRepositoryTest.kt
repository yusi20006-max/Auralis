package com.auralis.app.data.rss

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.auralis.app.data.db.AuralisDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FeedSubscriptionRepositoryTest {
    private lateinit var database: AuralisDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AuralisDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun addFeedPersistsSubscriptionAndPlayableEpisodes() = runBlocking {
        val repository = repositoryWith { _, _, _ -> FeedHttpResponse(200, playableFeedXml(), null, null) }

        val feed = repository.addFeed("https://1.1.1.1/anchor-feed.xml")
        val episodes = repository.observeEpisodes(feed.id).first()

        assertEquals("Anchor Podcast", feed.title)
        assertEquals(1, episodes.size)
        assertEquals("First episode", episodes.single().title)
        assertEquals("https://8.8.8.8/episode.mp3", episodes.single().audioUrl)
        assertEquals(null, feed.lastError)
    }

    @Test
    fun refreshFailureIsPersistedForTheUiAndCanBeRetried() = runBlocking {
        var fail = false
        val repository = repositoryWith { _, _, _ ->
            if (fail) throw FeedException.HttpStatus(503)
            FeedHttpResponse(200, playableFeedXml(), "\"etag-1\"", null)
        }
        val feed = repository.addFeed("https://1.1.1.1/anchor-feed.xml")
        fail = true

        val failure = runCatching { repository.refresh(feed.id) }.exceptionOrNull()
        val stored = database.feedSubscriptionDao().getById(feed.id)

        assertTrue(failure is FeedException.HttpStatus)
        assertEquals("سرور فید پاسخ HTTP 503 برگرداند.", stored?.lastError)
        assertEquals(1, repository.observeEpisodes(feed.id).first().size)
    }

    @Test
    fun doesNotSaveSubscriptionWhenAllMediaUrlsAreRejected() = runBlocking {
        val xml = playableFeedXml().replace("https://8.8.8.8/episode.mp3", "https://192.168.1.20/episode.mp3")
        val repository = repositoryWith { _, _, _ -> FeedHttpResponse(200, xml, null, null) }

        val failure = runCatching {
            repository.addFeed("https://1.1.1.1/anchor-feed.xml")
        }.exceptionOrNull()

        assertTrue(failure is FeedException.NoPlayableEpisodes)
        assertTrue(database.feedSubscriptionDao().getAllForBackup().isEmpty())
    }

    private fun repositoryWith(response: (String, String?, String?) -> FeedHttpResponse) =
        FeedSubscriptionRepository(
            database.feedSubscriptionDao(),
            database.episodeDao(),
            FeedHttpClient(response),
        )

    private fun playableFeedXml() = """
        <rss version="2.0"><channel>
          <title>Anchor Podcast</title>
          <item>
            <guid>anchor-episode-1</guid>
            <title>First episode</title>
            <enclosure url="https://8.8.8.8/episode.mp3" type="audio/mpeg"/>
          </item>
        </channel></rss>
    """.trimIndent()
}
