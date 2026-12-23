package com.carplay.ototube.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.speech.RecognizerIntent
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import com.carplay.ototube.data.HistoryStore
import com.carplay.ototube.data.TubeRepository
import com.carplay.ototube.data.VideoItem
import com.carplay.ototube.databinding.ActivityMainBinding
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private lateinit var adapter: VideoAdapter
    private lateinit var historyStore: HistoryStore
    private lateinit var navButtons: List<Button>

    private val requestMicPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) launchVoiceSearch()
            else Toast.makeText(this, "Cần quyền micro để tìm bằng giọng nói.", Toast.LENGTH_SHORT).show()
        }

    private val voiceSearchLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK) {
                val query = result.data
                    ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                    ?.firstOrNull()
                    ?.trim()
                if (!query.isNullOrEmpty()) {
                    binding.etSearch.setText(query)
                    performSearch(query)
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        historyStore = HistoryStore(this)
        adapter = VideoAdapter { item -> openPlayer(item) }
        navButtons = listOf(
            binding.navHome,
            binding.navMusic,
            binding.navNews,
            binding.navPodcast,
            binding.navHistory
        )

        binding.rvVideos.layoutManager = GridLayoutManager(this, 3)
        binding.rvVideos.adapter = adapter

        binding.etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                binding.btnClear.visibility = if (s.isNullOrEmpty()) View.GONE else View.VISIBLE
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        binding.btnClear.setOnClickListener {
            binding.etSearch.setText("")
        }

        binding.btnSearch.setOnClickListener {
            val q = binding.etSearch.text?.toString()?.trim().orEmpty()
            if (q.isNotEmpty()) performSearch(q)
        }

        binding.etSearch.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                val q = binding.etSearch.text?.toString()?.trim().orEmpty()
                if (q.isNotEmpty()) performSearch(q)
                true
            } else false
        }

        binding.btnVoice.setOnClickListener {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED
            ) {
                launchVoiceSearch()
            } else {
                requestMicPermission.launch(Manifest.permission.RECORD_AUDIO)
            }
        }

        binding.navHome.setOnClickListener {
            selectNav(binding.navHome)
            performSearch("nhạc việt nam mới nhất thịnh hành")
        }
        binding.navMusic.setOnClickListener {
            selectNav(binding.navMusic)
            performSearch("nhạc lái xe remix chill việt nam")
        }
        binding.navNews.setOnClickListener {
            selectNav(binding.navNews)
            performSearch("tin tức thời sự việt nam mới nhất")
        }
        binding.navPodcast.setOnClickListener {
            selectNav(binding.navPodcast)
            performSearch("podcast radio thư giãn lái xe")
        }
        binding.navHistory.setOnClickListener {
            selectNav(binding.navHistory)
            showHistory()
        }

        // Default landing content
        val history = historyStore.getAll()
        if (history.isNotEmpty()) {
            selectNav(binding.navHistory)
            showHistory()
        } else {
            selectNav(binding.navHome)
            performSearch("nhạc lái xe hay nhất việt nam")
        }
    }

    private fun selectNav(active: Button) {
        navButtons.forEach { btn ->
            val isActive = btn == active
            btn.backgroundTintList = ColorStateList.valueOf(
                Color.parseColor(if (isActive) "#2E2E2E" else "#161616")
            )
            btn.setTextColor(Color.parseColor(if (isActive) "#FFFFFF" else "#AAAAAA"))
        }
    }

    private fun showHistory() {
        val history = historyStore.getAll()
        if (history.isEmpty()) {
            binding.tvStatus.text = "Chưa có lịch sử xem trên màn hình xe này."
            binding.tvStatus.visibility = View.VISIBLE
            adapter.submitList(emptyList())
        } else {
            binding.tvStatus.visibility = View.GONE
            adapter.submitList(history)
        }
    }

    private fun launchVoiceSearch() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "vi-VN")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Nói tên bài hát hoặc video bạn muốn nghe...")
        }
        runCatching { voiceSearchLauncher.launch(intent) }
            .onFailure {
                Toast.makeText(this, "Màn hình xe chưa hỗ trợ nhận dạng giọng nói.", Toast.LENGTH_SHORT).show()
            }
    }

    private fun performSearch(query: String) {
        binding.progressBar.visibility = View.VISIBLE
        binding.tvStatus.visibility = View.GONE

        lifecycleScope.launch {
            runCatching { TubeRepository.search(query) }
                .onSuccess { list ->
                    binding.progressBar.visibility = View.GONE
                    adapter.submitList(list)
                    if (list.isEmpty()) {
                        binding.tvStatus.text = "Không tìm thấy video phù hợp."
                        binding.tvStatus.visibility = View.VISIBLE
                    }
                }
                .onFailure { err ->
                    binding.progressBar.visibility = View.GONE
                    binding.tvStatus.text = "Lỗi mạng hoặc kết nối YouTube: ${err.message ?: "Vui lòng thử lại"}"
                    binding.tvStatus.visibility = View.VISIBLE
                }
        }
    }

    private fun openPlayer(item: VideoItem) {
        historyStore.save(item)
        val intent = Intent(this, PlayerActivity::class.java).apply {
            putExtra(PlayerActivity.EXTRA_URL, item.url)
            putExtra(PlayerActivity.EXTRA_TITLE, item.title)
            putExtra(PlayerActivity.EXTRA_CHANNEL, item.channel)
        }
        startActivity(intent)
    }
}
