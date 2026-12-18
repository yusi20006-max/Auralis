package com.auralis.app.ui.format

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import com.auralis.app.R

@Composable
fun localizedEpisodeCount(count: Int): String =
    pluralStringResource(R.plurals.episode_count, count, count)

@Composable
fun localizedChapterCount(count: Int): String =
    pluralStringResource(R.plurals.chapter_count, count, count)

@Composable
fun localizedDownloadCount(count: Int): String =
    pluralStringResource(R.plurals.download_count, count, count)

@Composable
fun localizedAutoDeleteCandidateCount(count: Int): String =
    pluralStringResource(R.plurals.auto_delete_candidate_count, count, count)

@Composable
fun localizedChapterListCount(count: Int): String =
    pluralStringResource(R.plurals.chapter_list_count, count, count)

@Composable
fun localizedQueueTitleCount(count: Int): String =
    pluralStringResource(R.plurals.queue_title_count, count, count)

@Composable
fun localizedQueuedEpisodeCount(count: Int): String =
    pluralStringResource(R.plurals.queued_episode_count, count, count)
