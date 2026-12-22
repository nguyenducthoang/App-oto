package com.carplay.ototube.ui

import android.content.ComponentName
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.carplay.ototube.data.TubeRepository
import com.carplay.ototube.data.VideoItem
import com.carplay.ototube.databinding.ActivityPlayerBinding
import com.carplay.ototube.playback.TubePlaybackService
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.launch

class PlayerActivity : AppCompatActivity() {
    private lateinit var binding: ActivityPlayerBinding
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null

    private var currentUrl: String = ""
    private var currentQualityMax: Int = 720
    private var relatedVideos: List<VideoItem> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        binding = ActivityPlayerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        currentUrl = intent.getStringExtra(EXTRA_URL).orEmpty()
        binding.tvNowPlaying.text = intent.getStringExtra(EXTRA_TITLE).orEmpty()

        binding.btnBack.setOnClickListener { finish() }
        binding.btnQuality.setOnClickListener {
            currentQualityMax = when (currentQualityMax) {
                720 -> 480
                480 -> 360
                else -> 720
            }
            binding.btnQuality.text = "${currentQualityMax}p"
            loadAndPlay(currentUrl)
        }

        binding.btnNext.setOnClickListener { playNextRelated() }

        initMediaController()
    }

    private fun initMediaController() {
        val token = SessionToken(this, ComponentName(this, TubePlaybackService::class.java))
        controllerFuture = MediaController.Builder(this, token).buildAsync()
        controllerFuture?.addListener({
            val controller = controllerFuture?.get() ?: return@addListener
            mediaController = controller
            binding.playerView.player = controller
            controller.addListener(object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) {
                    Toast.makeText(
                        this@PlayerActivity,
                        "Mạng yếu hoặc lỗi phát. Đang tự hạ xuống 480p...",
                        Toast.LENGTH_SHORT
                    ).show()
                    if (currentQualityMax > 480) {
                        currentQualityMax = 480
                        binding.btnQuality.text = "480p"
                        loadAndPlay(currentUrl)
                    }
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_ENDED) {
                        playNextRelated()
                    }
                }
            })

            if (currentUrl.isNotBlank()) {
                loadAndPlay(currentUrl)
            }
        }, MoreExecutors.directExecutor())
    }

    private fun loadAndPlay(videoUrl: String) {
        currentUrl = videoUrl
        binding.loadingOverlay.visibility = View.VISIBLE

        lifecycleScope.launch {
            runCatching { TubeRepository.getPlayableStream(videoUrl, currentQualityMax) }
                .onSuccess { stream ->
                    binding.loadingOverlay.visibility = View.GONE
                    binding.tvNowPlaying.text = stream.title
                    binding.btnQuality.text = stream.qualityLabel
                    relatedVideos = stream.relatedVideos

                    val metadata = MediaMetadata.Builder()
                        .setTitle(stream.title)
                        .setArtist(stream.channel)
                        .build()

                    val mediaItem = MediaItem.Builder()
                        .setUri(stream.streamUrl)
                        .setMediaMetadata(metadata)
                        .build()

                    mediaController?.apply {
                        setMediaItem(mediaItem)
                        prepare()
                        playWhenReady = true
                    }
                }
                .onFailure { err ->
                    binding.loadingOverlay.visibility = View.GONE
                    Toast.makeText(
                        this@PlayerActivity,
                        "Không tải được video: ${err.message}",
                        Toast.LENGTH_LONG
                    ).show()
                }
        }
    }

    private fun playNextRelated() {
        val next = relatedVideos.firstOrNull()
        if (next != null) {
            loadAndPlay(next.url)
        }
    }

    override fun onDestroy() {
        binding.playerView.player = null
        controllerFuture?.let { MediaController.releaseFuture(it) }
        super.onDestroy()
    }

    companion object {
        const val EXTRA_URL = "extra_url"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_CHANNEL = "extra_channel"
    }
}
