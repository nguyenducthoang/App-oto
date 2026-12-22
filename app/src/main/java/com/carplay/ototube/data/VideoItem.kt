package com.carplay.ototube.data

data class VideoItem(
    val id: String,
    val title: String,
    val channel: String,
    val url: String,
    val thumbnailUrl: String,
    val durationSeconds: Long,
    val isLive: Boolean = false
) {
    fun formattedDuration(): String {
        if (isLive) return "TRỰC TIẾP"
        if (durationSeconds <= 0) return ""
        val h = durationSeconds / 3600
        val m = (durationSeconds % 3600) / 60
        val s = durationSeconds % 60
        return if (h > 0) String.format("%d:%02d:%02d", h, m, s)
        else String.format("%d:%02d", m, s)
    }
}
