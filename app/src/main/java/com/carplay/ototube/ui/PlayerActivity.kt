package com.carplay.ototube.ui

import android.content.ComponentName
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.SeekBar
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.recyclerview.widget.LinearLayoutManager
import com.carplay.ototube.data.TubeRepository
import com.carplay.ototube.data.VideoItem
import com.carplay.ototube.databinding.ActivityPlayerBinding
import com.carplay.ototube.playback.TubePlaybackService
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.launch

class PlayerActivity : AppCompatActivity() {
    private lateinit var binding: ActivityPlayerBinding
    private lateinit var relatedAdapter: VideoAdapter
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null

    private var currentUrl: String = ""
    private var currentQualityMax: Int = 720
    private var currentSpeed: Float = 1.0f
    private var relatedVideos: List<VideoItem> = emptyList()
    private val playedHistory = mutableListOf<String>()

    private var isSeeking = false
    private val handler = Handler(Looper.getMainLooper())

    private val hideControlsRunnable = Runnable {
        if (mediaController?.isPlaying == true && binding.relatedPanel.visibility != View.VISIBLE) {
            binding.controlsOverlay.visibility = View.GONE
        }
    }

    private val hideHintRunnable = Runnable {
        binding.tvGestureHint.visibility = View.GONE
    }

    private val progressUpdater = object : Runnable {
        override fun run() {
            val player = mediaController
            if (player != null && !isSeeking) {
                val dur = player.duration.coerceAtLeast(0L)
                val pos = player.currentPosition.coerceAtLeast(0L)
                binding.tvCurrentTime.text = formatTime(pos)
                binding.tvDuration.text = formatTime(dur)
                if (dur > 0) {
                    binding.seekBar.progress = ((pos * 1000L) / dur).toInt()
                }
            }
            handler.postDelayed(this, 500)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        binding = ActivityPlayerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        currentUrl = intent.getStringExtra(EXTRA_URL).orEmpty()
        binding.tvNowPlaying.text = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        binding.tvNowChannel.text = intent.getStringExtra(EXTRA_CHANNEL).orEmpty()

        // Related videos drawer
        relatedAdapter = VideoAdapter { item ->
            binding.relatedPanel.visibility = View.GONE
            if (currentUrl.isNotBlank()) playedHistory.add(currentUrl)
            loadAndPlay(item.url)
        }
        binding.rvRelated.layoutManager = LinearLayoutManager(this)
        binding.rvRelated.adapter = relatedAdapter

        // Top controls
        binding.btnBack.setOnClickListener { finish() }
        binding.btnToggleRelated.setOnClickListener {
            val show = binding.relatedPanel.visibility != View.VISIBLE
            binding.relatedPanel.visibility = if (show) View.VISIBLE else View.GONE
            if (show) handler.removeCallbacks(hideControlsRunnable) else scheduleHideControls()
        }
        binding.btnCloseRelated.setOnClickListener {
            binding.relatedPanel.visibility = View.GONE
            scheduleHideControls()
        }
        binding.btnQuality.setOnClickListener {
            currentQualityMax = when (currentQualityMax) {
                720 -> 480
                480 -> 360
                else -> 720
            }
            binding.btnQuality.text = "${currentQualityMax}p"
            loadAndPlay(currentUrl)
            scheduleHideControls()
        }
        binding.btnSpeed.setOnClickListener {
            currentSpeed = when (currentSpeed) {
                1.0f -> 1.25f
                1.25f -> 1.5f
                1.5f -> 2.0f
                else -> 1.0f
            }
            binding.btnSpeed.text = if (currentSpeed == 1.0f) "1x" else "${currentSpeed}x"
            mediaController?.setPlaybackSpeed(currentSpeed)
            scheduleHideControls()
        }

        // Center YouTube-style transport controls
        binding.btnPlayPause.setOnClickListener {
            val p = mediaController ?: return@setOnClickListener
            if (p.isPlaying) p.pause() else p.play()
            updatePlayPauseIcon()
            scheduleHideControls()
        }
        binding.btnRew10.setOnClickListener {
            seekBy(-10_000L)
            scheduleHideControls()
        }
        binding.btnFwd10.setOnClickListener {
            seekBy(10_000L)
            scheduleHideControls()
        }
        binding.btnPrev.setOnClickListener {
            val prevUrl = if (playedHistory.isNotEmpty()) playedHistory.removeAt(playedHistory.lastIndex) else null
            if (prevUrl != null) {
                loadAndPlay(prevUrl)
            } else {
                mediaController?.seekTo(0L)
                showHint("Về đầu video")
            }
            scheduleHideControls()
        }
        binding.btnNext.setOnClickListener {
            playNextRelated()
            scheduleHideControls()
        }

        // SeekBar scrubbing
        binding.seekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    val dur = mediaController?.duration?.coerceAtLeast(0L) ?: 0L
                    binding.tvCurrentTime.text = formatTime((dur * progress) / 1000L)
                }
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {
                isSeeking = true
                handler.removeCallbacks(hideControlsRunnable)
            }
            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                val p = mediaController
                val dur = p?.duration?.coerceAtLeast(0L) ?: 0L
                if (p != null && dur > 0 && seekBar != null) {
                    p.seekTo((dur * seekBar.progress) / 1000L)
                }
                isSeeking = false
                scheduleHideControls()
            }
        })

        setupTouchGestures()
        initMediaController()
        handler.post(progressUpdater)
    }

    private fun setupTouchGestures() {
        val detector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                val showing = binding.controlsOverlay.visibility == View.VISIBLE
                if (showing) {
                    binding.controlsOverlay.visibility = View.GONE
                    handler.removeCallbacks(hideControlsRunnable)
                } else {
                    showControls()
                }
                return true
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                val width = binding.playerView.width
                if (e.x < width / 2f) {
                    seekBy(-10_000L)
                } else {
                    seekBy(10_000L)
                }
                return true
            }
        })

        binding.playerView.setOnTouchListener { _, event ->
            detector.onTouchEvent(event)
            true
        }
        binding.controlsOverlay.setOnTouchListener { _, event ->
            detector.onTouchEvent(event)
            false
        }
    }

    private fun seekBy(deltaMs: Long) {
        val p = mediaController ?: return
        val dur = p.duration.coerceAtLeast(0L)
        val target = (p.currentPosition + deltaMs).coerceIn(0L, if (dur > 0) dur else Long.MAX_VALUE)
        p.seekTo(target)
        showHint(if (deltaMs < 0) "↺ -10 giây" else "+10 giây ↻")
    }

    private fun showHint(text: String) {
        binding.tvGestureHint.text = text
        binding.tvGestureHint.visibility = View.VISIBLE
        handler.removeCallbacks(hideHintRunnable)
        handler.postDelayed(hideHintRunnable, 900)
    }

    private fun showControls() {
        binding.controlsOverlay.visibility = View.VISIBLE
        updatePlayPauseIcon()
        scheduleHideControls()
    }

    private fun scheduleHideControls() {
        handler.removeCallbacks(hideControlsRunnable)
        handler.postDelayed(hideControlsRunnable, 3500)
    }

    private fun updatePlayPauseIcon() {
        val playing = mediaController?.isPlaying == true
        binding.btnPlayPause.setImageResource(
            if (playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        )
    }

    private fun initMediaController() {
        val token = SessionToken(this, ComponentName(this, TubePlaybackService::class.java))
        controllerFuture = MediaController.Builder(this, token).buildAsync()
        controllerFuture?.addListener({
            val controller = controllerFuture?.get() ?: return@addListener
            mediaController = controller
            binding.playerView.player = controller
            controller.addListener(object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    updatePlayPauseIcon()
                    if (isPlaying) scheduleHideControls()
                }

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
                    binding.tvNowChannel.text = stream.channel
                    binding.btnQuality.text = stream.qualityLabel
                    relatedVideos = stream.relatedVideos
                    relatedAdapter.submitList(relatedVideos)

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
                        setPlaybackSpeed(currentSpeed)
                        prepare()
                        playWhenReady = true
                    }
                    showControls()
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
            if (currentUrl.isNotBlank()) playedHistory.add(currentUrl)
            loadAndPlay(next.url)
        }
    }

    private fun formatTime(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        return if (h > 0) String.format("%d:%02d:%02d", h, m, s)
        else String.format("%d:%02d", m, s)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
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
