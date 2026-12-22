package com.carplay.ototube.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType

data class PlayableStream(
    val title: String,
    val channel: String,
    val streamUrl: String,
    val isHls: Boolean,
    val qualityLabel: String,
    val relatedVideos: List<VideoItem>
)

object TubeRepository {
    suspend fun search(query: String): List<VideoItem> = withContext(Dispatchers.IO) {
        val service = ServiceList.YouTube
        val extractor = service.getSearchExtractor(query)
        extractor.fetchPage()
        extractor.initialPage.items
            .filterIsInstance<StreamInfoItem>()
            .map { item -> item.toVideoItem() }
    }

    suspend fun getPlayableStream(videoUrl: String, maxHeight: Int = 720): PlayableStream =
        withContext(Dispatchers.IO) {
            val info = StreamInfo.getInfo(ServiceList.YouTube, videoUrl)

            val hls = info.hlsUrl
            val chosen = if (info.streamType == StreamType.LIVE_STREAM && !hls.isNullOrBlank()) {
                Triple(hls, true, "LIVE")
            } else {
                // Prefer muxed (video + audio) streams for ultra-low RAM overhead on Android 10 head units
                val muxed = info.videoStreams
                    .filter { !it.url.isNullOrBlank() }
                    .sortedByDescending { parseHeight(it.resolution) }

                val match = muxed.firstOrNull { parseHeight(it.resolution) in 1..maxHeight }
                    ?: muxed.lastOrNull()

                if (match != null) {
                    Triple(match.url!!, false, match.resolution.ifBlank { "Auto" })
                } else if (!hls.isNullOrBlank()) {
                    Triple(hls, true, "HLS Auto")
                } else {
                    val audio = info.audioStreams.firstOrNull { !it.url.isNullOrBlank() }
                        ?: throw IllegalStateException("Không tìm thấy luồng phát phù hợp cho video này.")
                    Triple(audio.url!!, false, "Audio")
                }
            }

            val related = info.relatedItems
                .filterIsInstance<StreamInfoItem>()
                .take(15)
                .map { it.toVideoItem() }

            PlayableStream(
                title = info.name.orEmpty(),
                channel = info.uploaderName.orEmpty(),
                streamUrl = chosen.first,
                isHls = chosen.second,
                qualityLabel = chosen.third,
                relatedVideos = related
            )
        }

    private fun parseHeight(resolution: String?): Int {
        if (resolution.isNullOrBlank()) return 0
        return Regex("(\\d+)").find(resolution)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
    }

    private fun StreamInfoItem.toVideoItem(): VideoItem {
        val thumb = thumbnails.lastOrNull()?.url.orEmpty()
        return VideoItem(
            id = url.substringAfter("v=", url),
            title = name.orEmpty(),
            channel = uploaderName.orEmpty(),
            url = url,
            thumbnailUrl = thumb,
            durationSeconds = duration,
            isLive = streamType == StreamType.LIVE_STREAM
        )
    }
}
