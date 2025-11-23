package com.example.android

import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import java.util.concurrent.TimeUnit

class MusicPlayerActivity : AppCompatActivity() {
    private lateinit var mediaPlayer: MediaPlayer
    private lateinit var seekBarProgress: SeekBar
    private lateinit var buttonPlayPause: Button
    private lateinit var seekBarVolume: SeekBar
    private lateinit var textCurrentTime: TextView
    private lateinit var textTotalTime: TextView
    private lateinit var trackListView: ListView
    private lateinit var audioManager: AudioManager
    private lateinit var buttonPrev: Button
    private lateinit var buttonNext: Button
    private val handler = Handler(Looper.getMainLooper())

    private val updateSeekBar = object : Runnable {
        override fun run() {
            if (mediaPlayer.isPlaying) {
                seekBarProgress.progress = mediaPlayer.currentPosition
                textCurrentTime.text = formatTime(mediaPlayer.currentPosition)
                handler.postDelayed(this, 1000)
            }
        }
    }

    private var currentTrackIndex = 0
    private val trackList = mutableListOf<TrackInfo>()

    data class TrackInfo(val displayName: String, val filename: String)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_music_player)

        audioManager = getSystemService(AUDIO_SERVICE) as AudioManager
        initViews()
        initMediaPlayer()
        loadMusicFromAssets()
    }

    private fun initViews() {
        seekBarProgress = findViewById(R.id.seekBar)
        buttonPlayPause = findViewById(R.id.playPauseButton)
        seekBarVolume = findViewById(R.id.volumeSeekBar)
        textCurrentTime = findViewById(R.id.currentTimeText)
        textTotalTime = findViewById(R.id.totalTimeText)
        trackListView = findViewById(R.id.trackListView)
        buttonPrev = findViewById(R.id.prevButton)
        buttonNext = findViewById(R.id.nextButton)
    }

    private fun initMediaPlayer() {
        mediaPlayer = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            setOnCompletionListener {
                buttonPlayPause.text = "Воспроизвести"
                seekBarProgress.progress = 0
                playNextTrack()
            }
        }

        buttonPrev.setOnClickListener {
            playPreviousTrack()
        }

        buttonNext.setOnClickListener {
            playNextTrack()
        }

        seekBarProgress.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser && mediaPlayer.isPlaying) {
                    mediaPlayer.seekTo(progress)
                }
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        seekBarVolume.max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        seekBarVolume.progress = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        seekBarVolume.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, progress, 0)
                }
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        buttonPlayPause.setOnClickListener {
            togglePlayPause()
        }
    }

    private fun bubbleSortTracks(tracks: MutableList<TrackInfo>) {
        val n = tracks.size
        var swapped: Boolean

        do {
            swapped = false
            for (i in 1 until n) {
                if (tracks[i - 1].displayName.compareTo(tracks[i].displayName, ignoreCase = true) > 0) {
                    val temp = tracks[i - 1]
                    tracks[i - 1] = tracks[i]
                    tracks[i] = temp
                    swapped = true
                }
            }
        } while (swapped)
    }

    private fun loadMusicFromAssets() {
        trackList.clear()

        try {
            val files = assets.list("")

            if (files != null) {
                val musicFiles = files.filter { filename ->
                    filename.endsWith(".mp3", ignoreCase = true) ||
                            filename.endsWith(".wav", ignoreCase = true) ||
                            filename.endsWith(".ogg", ignoreCase = true) ||
                            filename.endsWith(".m4a", ignoreCase = true)
                }

                musicFiles.forEach { filename ->
                    val displayName = createDisplayName(filename)
                    trackList.add(TrackInfo(displayName, filename))
                }

                bubbleSortTracks(trackList)

                if (trackList.isNotEmpty()) {
                    setupListView()
                    Toast.makeText(this, "Найдено треков: ${trackList.size}", Toast.LENGTH_SHORT).show()
                    playTrack(0)
                } else {
                    Toast.makeText(this, "Добавьте MP3 файлы в папку assets/", Toast.LENGTH_LONG).show()
                }
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Ошибка загрузки музыки: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun createDisplayName(filename: String): String {
        var name = filename
            .removeSuffix(".mp3")
            .removeSuffix(".wav")
            .removeSuffix(".ogg")
            .removeSuffix(".m4a")
            .replace("_", " ")
            .replace(Regex("[0-9]"), "")
            .trim()

        if (name.isNotEmpty()) {
            name = name.replaceFirstChar { it.uppercase() }
        }

        return name
    }

    private fun playTrack(position: Int) {
        if (position < 0 || position >= trackList.size) return

        currentTrackIndex = position
        val track = trackList[position]

        try {
            mediaPlayer.reset()

            val assetFileDescriptor = assets.openFd(track.filename)

            mediaPlayer.setDataSource(
                assetFileDescriptor.fileDescriptor,
                assetFileDescriptor.startOffset,
                assetFileDescriptor.length
            )

            mediaPlayer.prepare()
            mediaPlayer.start()

            seekBarProgress.max = mediaPlayer.duration
            textTotalTime.text = formatTime(mediaPlayer.duration)
            textCurrentTime.text = "00:00"
            buttonPlayPause.text = "Pause"
            handler.post(updateSeekBar)

            Toast.makeText(this, "Сейчас играет: ${track.displayName}", Toast.LENGTH_SHORT).show()
            updateTrackButtons()

            assetFileDescriptor.close()

        } catch (e: Exception) {
            Toast.makeText(this, "Ошибка воспроизведения: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun playNextTrack() {
        if (currentTrackIndex < trackList.size - 1) {
            playTrack(currentTrackIndex + 1)
        } else {
            Toast.makeText(this, "Это последний трек", Toast.LENGTH_SHORT).show()
        }
    }

    private fun playPreviousTrack() {
        if (currentTrackIndex > 0) {
            playTrack(currentTrackIndex - 1)
        } else {
            Toast.makeText(this, "Это первый трек", Toast.LENGTH_SHORT).show()
        }
    }

    private fun togglePlayPause() {
        if (mediaPlayer.isPlaying) {
            mediaPlayer.pause()
            buttonPlayPause.text = "Play"
            handler.removeCallbacks(updateSeekBar)
        } else {
            if (trackList.isNotEmpty()) {
                mediaPlayer.start()
                buttonPlayPause.text = "Pause"
                handler.post(updateSeekBar)
            } else {
                Toast.makeText(this, "Трек не выбран", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun updateTrackButtons() {
        buttonPrev.isEnabled = currentTrackIndex > 0
        buttonNext.isEnabled = currentTrackIndex < trackList.size - 1
    }

    private fun setupListView() {
        val trackNames = trackList.map { it.displayName }
        val adapter = ArrayAdapter(
            this,
            android.R.layout.simple_list_item_1,
            trackNames
        )
        trackListView.adapter = adapter
        trackListView.onItemClickListener = AdapterView.OnItemClickListener { _, _, position, _ ->
            playTrack(position)
            updateTrackButtons()
        }
    }

    private fun formatTime(millis: Int): String {
        val minutes = TimeUnit.MILLISECONDS.toMinutes(millis.toLong())
        val seconds = TimeUnit.MILLISECONDS.toSeconds(millis.toLong()) % 60
        return String.format("%02d:%02d", minutes, seconds)
    }

    override fun onPause() {
        super.onPause()
        if (mediaPlayer.isPlaying) {
            mediaPlayer.pause()
            buttonPlayPause.text = "Воспроизвести"
            handler.removeCallbacks(updateSeekBar)
        }
    }

    override fun onStop() {
        super.onStop()
        if (mediaPlayer.isPlaying) {
            mediaPlayer.pause()
            handler.removeCallbacks(updateSeekBar)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        mediaPlayer.release()
        handler.removeCallbacks(updateSeekBar)
    }
}