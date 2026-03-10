package com.auralis.app.soundcapsule

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.Space
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import coil3.load
import coil3.request.crossfade
import com.auralis.app.R
import com.auralis.app.api.FirebaseProvider
import com.auralis.app.databinding.ActivitySoundCapsuleBinding
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class SoundCapsuleActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySoundCapsuleBinding
    private var cachedStats: FirebaseProvider.UserStats? = null
    private val topSongsAdapter = CapsuleStatAdapter()
    private val topArtistsAdapter = CapsuleStatAdapter()
    private val playHistoryAdapter = PlayHistoryAdapter()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
        @Suppress("DEPRECATION")
        window.statusBarColor = Color.TRANSPARENT

        binding = ActivitySoundCapsuleBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.toolbar.setNavigationOnClickListener { onBackPressedDispatcher.onBackPressed() }

        binding.topSongsRecycler.layoutManager = LinearLayoutManager(this)
        binding.topArtistsRecycler.layoutManager = LinearLayoutManager(this)
        binding.topSongsRecycler.adapter = topSongsAdapter
        binding.topArtistsRecycler.adapter = topArtistsAdapter

        binding.monthLabel.text = SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(Date())

        // Time listened card opens detail view
        binding.listeningTimeCard.setOnClickListener { showTimeDetail() }
        binding.timeDetailBack.setOnClickListener { hideTimeDetail() }

        observeStats()
    }

    private fun observeStats() {
        FirebaseProvider.observeUserStats(this)
            .onStart { setLoading(true) }
            .onEach { stats ->
                cachedStats = stats
                applyStats(stats)
            }
            .catch { e -> showError("Failed to load stats: ${e.localizedMessage}") }
            .launchIn(lifecycleScope)
    }

    private fun applyStats(stats: FirebaseProvider.UserStats) {
        setLoading(false)

        val nf = NumberFormat.getIntegerInstance()
        val totalMins = stats.totalMinutes
        binding.totalMinutesText.text = nf.format(totalMins)
        binding.listeningTimeCard.visibility = View.VISIBLE

        // Stats row
        val uniqueDays = stats.uniqueListeningDays.coerceAtLeast(1)
        val dailyAvg = totalMins / uniqueDays
        binding.dailyAvgValue.text = dailyAvg.toString()

        // Streak
        binding.streakValue.text = stats.currentStreak.toString()
        binding.statsRow.visibility = View.VISIBLE

        // Top Artist Card
        if (stats.topArtists.isNotEmpty()) {
            val topArtist = stats.topArtists.first()
            binding.topArtistName.text = topArtist.name
            binding.topArtistPlays.text = getString(R.string.capsule_plays_fmt, topArtist.plays)
            binding.topArtistPlays.visibility = View.VISIBLE
            if (topArtist.imageUrl.isNotBlank()) {
                binding.topArtistImage.load(topArtist.imageUrl) { crossfade(true) }
            }
        }

        // Top Song Card
        if (stats.topSongs.isNotEmpty()) {
            val topSong = stats.topSongs.first()
            binding.topSongName.text = topSong.name
            val artistName = if (stats.topArtists.isNotEmpty()) stats.topArtists.first().name else ""
            binding.topSongArtist.text = getString(R.string.capsule_artist_plays_fmt, artistName, topSong.plays)
            binding.topSongArtist.visibility = View.VISIBLE
            if (topSong.imageUrl.isNotBlank()) {
                binding.topSongImage.load(topSong.imageUrl) { crossfade(true) }
            }
        }

        binding.topCardsRow.visibility =
            if (stats.topArtists.isNotEmpty() || stats.topSongs.isNotEmpty()) View.VISIBLE else View.GONE

        // Top Songs List
        val songItems = stats.topSongs.map {
            val maxPlays = stats.topSongs.maxOfOrNull { s -> s.plays } ?: 1
            CapsuleStatAdapter.StatItem(it.name, it.plays, it.plays.toFloat() / maxPlays, it.imageUrl)
        }
        topSongsAdapter.submitList(songItems)
        binding.songCountBadge.text = getString(R.string.capsule_n_tracks, stats.topSongs.size)
        binding.topSongsSection.visibility = if (stats.topSongs.isNotEmpty()) View.VISIBLE else View.GONE

        // Top Artists List
        val artistItems = stats.topArtists.map {
            val maxPlays = stats.topArtists.maxOfOrNull { a -> a.plays } ?: 1
            CapsuleStatAdapter.StatItem(it.name, it.plays, it.plays.toFloat() / maxPlays, it.imageUrl)
        }
        topArtistsAdapter.submitList(artistItems)
        binding.artistCountBadge.text = getString(R.string.capsule_n_artists, stats.topArtists.size)
        binding.topArtistsSection.visibility = if (stats.topArtists.isNotEmpty()) View.VISIBLE else View.GONE
    }

    // ── Time Detail View ────────────────────────────────────────────

    private fun showTimeDetail() {
        val stats = cachedStats ?: return
        binding.timeDetailSheet.visibility = View.VISIBLE

        val nf = NumberFormat.getIntegerInstance()
        binding.timeDetailMonth.text = SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(Date())

        // Headline with green highlighted number
        val totalStr = nf.format(stats.totalMinutes)
        val headline = getString(R.string.capsule_time_detail_headline, stats.totalMinutes)
        val spannable = SpannableString(headline)
        val start = headline.indexOf(totalStr)
        if (start >= 0) {
            spannable.setSpan(
                ForegroundColorSpan(Color.parseColor("#1DB954")),
                start, start + totalStr.length,
                SpannableString.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        binding.timeDetailHeadline.text = spannable

        val uniqueDays = stats.uniqueListeningDays.coerceAtLeast(1)
        val dailyAvg = stats.totalMinutes / uniqueDays
        binding.timeDetailDailyAvg.text = getString(R.string.capsule_daily_avg_detail, dailyAvg)

        buildFullMonthChart(stats, dailyAvg)

        // Populate play history list
        binding.playHistoryRecycler.layoutManager = LinearLayoutManager(this)
        binding.playHistoryRecycler.adapter = playHistoryAdapter
        playHistoryAdapter.submitList(stats.playHistory)
    }

    private fun hideTimeDetail() {
        binding.timeDetailSheet.visibility = View.GONE
    }

    private fun buildFullMonthChart(stats: FirebaseProvider.UserStats, dailyAvg: Int) {
        binding.fullMonthChart.removeAllViews()
        binding.fullMonthDayLabels.removeAllViews()
        binding.yAxisLabels.removeAllViews()

        val cal = Calendar.getInstance()
        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())

        // Collect daily values for current month
        val dailyValues = IntArray(daysInMonth)
        cal.set(Calendar.DAY_OF_MONTH, 1)
        for (i in 0 until daysInMonth) {
            cal.set(Calendar.DAY_OF_MONTH, i + 1)
            val key = dateFmt.format(cal.time)
            dailyValues[i] = stats.dailyMinutes[key] ?: 0
        }

        val maxVal = dailyValues.maxOrNull()?.coerceAtLeast(1) ?: 1
        val barColor = Color.parseColor("#1DB954")

        // Y-axis labels
        val yLabels = listOf(0, dailyAvg, maxVal / 2, maxVal)
            .distinct().sortedDescending()
        for (value in yLabels) {
            val tv = TextView(this).apply {
                text = value.toString()
                textSize = 10f
                setTextColor(Color.parseColor("#888888"))
                gravity = Gravity.END
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, 0, 1f
                )
            }
            binding.yAxisLabels.addView(tv)
        }

        // Position average line
        val avgRatio = if (maxVal > 0) dailyAvg.toFloat() / maxVal else 0f
        binding.avgLine.post {
            val chartH = binding.fullMonthChart.height
            val topY = chartH * (1f - avgRatio)
            binding.avgLine.translationY = topY - (binding.avgLine.height / 2f)
        }

        // Bars
        for (i in 0 until daysInMonth) {
            val minutes = dailyValues[i]
            val ratio = if (maxVal > 0) (minutes.toFloat() / maxVal).coerceIn(0.02f, 1.0f) else 0.02f

            val wrapper = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.BOTTOM
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                    marginStart = 1; marginEnd = 1
                }
            }

            val spacer = Space(this).apply {
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f - ratio)
            }
            val bar = View(this).apply {
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, ratio)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadii = floatArrayOf(4f, 4f, 4f, 4f, 0f, 0f, 0f, 0f)
                    setColor(if (minutes > 0) barColor else Color.parseColor("#1A1A1A"))
                }
            }
            wrapper.addView(spacer)
            wrapper.addView(bar)
            binding.fullMonthChart.addView(wrapper)
        }

        // Day labels (show every 7th day)
        for (i in 0 until daysInMonth) {
            val tv = TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                gravity = Gravity.CENTER
                textSize = 9f
                setTextColor(Color.parseColor("#888888"))
                text = if (i % 7 == 0) (i + 1).toString() else ""
            }
            binding.fullMonthDayLabels.addView(tv)
        }
    }

    private fun setLoading(loading: Boolean) {
        binding.capsuleProgress.visibility = if (loading) View.VISIBLE else View.GONE
        binding.capsuleError.visibility = View.GONE
    }

    private fun showError(msg: String) {
        binding.capsuleError.text = msg
        binding.capsuleError.visibility = View.VISIBLE
    }
}
