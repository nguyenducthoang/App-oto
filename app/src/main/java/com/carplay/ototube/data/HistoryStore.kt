package com.carplay.ototube.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class HistoryStore(context: Context) {
    private val prefs = context.getSharedPreferences("ototube_history", Context.MODE_PRIVATE)

    fun save(item: VideoItem) {
        val list = getAll().filterNot { it.url == item.url }.toMutableList()
        list.add(0, item)
        val trimmed = list.take(MAX_ITEMS)

        val arr = JSONArray()
        trimmed.forEach { v ->
            val obj = JSONObject()
                .put("id", v.id)
                .put("title", v.title)
                .put("channel", v.channel)
                .put("url", v.url)
                .put("thumbnailUrl", v.thumbnailUrl)
                .put("durationSeconds", v.durationSeconds)
                .put("isLive", v.isLive)
            arr.put(obj)
        }
        prefs.edit().putString(KEY_ITEMS, arr.toString()).apply()
    }

    fun getAll(): List<VideoItem> {
        val raw = prefs.getString(KEY_ITEMS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                VideoItem(
                    id = obj.optString("id"),
                    title = obj.optString("title"),
                    channel = obj.optString("channel"),
                    url = obj.optString("url"),
                    thumbnailUrl = obj.optString("thumbnailUrl"),
                    durationSeconds = obj.optLong("durationSeconds", 0L),
                    isLive = obj.optBoolean("isLive", false)
                )
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val KEY_ITEMS = "items"
        private const val MAX_ITEMS = 40
    }
}
