package com.auralis.app.data

import org.json.JSONArray
import org.json.JSONObject

/** Small, defensive codec for the chapter list stored on a local episode row. */
internal object AudioChapterJson {
    fun encode(chapters: List<AudioChapter>): String? {
        if (chapters.isEmpty()) return null
        val array = JSONArray()
        chapters.forEach { chapter ->
            array.put(
                JSONObject()
                    .put("startMs", chapter.startMs)
                    .put("title", chapter.title),
            )
        }
        return array.toString()
    }

    fun decode(value: String?): List<AudioChapter> {
        if (value.isNullOrBlank() || value.length > 128_000) return emptyList()
        return runCatching {
            val array = JSONArray(value)
            if (array.length() > 255) return emptyList()
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val startMs = item.optLong("startMs", -1L)
                    val title = item.optString("title").trim()
                    if (startMs >= 0L && title.isNotEmpty()) {
                        add(AudioChapter(startMs, title))
                    }
                }
            }.sortedBy { it.startMs }
                .distinctBy { it.startMs }
        }.getOrDefault(emptyList())
    }
}
