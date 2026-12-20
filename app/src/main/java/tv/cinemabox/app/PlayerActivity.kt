package tv.cinemabox.app

import android.app.Activity
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.PlayerView
import androidx.media3.ui.TrackSelectionDialogBuilder
import org.json.JSONArray

@UnstableApi
class PlayerActivity : Activity() {
    private var player: ExoPlayer? = null
    private var playerView: PlayerView? = null
    private lateinit var library: LibraryStore
    private var filmId: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE

        val title = intent.getStringExtra("title").orEmpty().ifBlank { "CinemaBox TV" }
        val url = intent.getStringExtra("url").orEmpty()
        filmId = intent.getStringExtra("film_id").orEmpty()
        library = LibraryStore(this)

        if (!url.startsWith("https://") || filmId.isBlank()) {
            Toast.makeText(this, "Ссылка на видео не прошла проверку.", Toast.LENGTH_LONG).show()
            finish()
            return
        }

        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        val view = PlayerView(this).apply {
            useController = true
            controllerAutoShow = true
            setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS)
            setKeepContentOnPlayerReset(true)
        }
        playerView = view
        root.addView(view, FrameLayout.LayoutParams(-1, -1))

        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(22, 12, 22, 12)
            setBackgroundColor(0x99070D17.toInt())
        }
        val heading = TextView(this).apply {
            text = title
            setTextColor(Color.WHITE)
            textSize = 16f
            maxLines = 1
        }
        toolbar.addView(heading, LinearLayout.LayoutParams(0, -2, 1f))

        val audioButton = controlButton("ЗВУК")
        audioButton.setOnClickListener { showTrackDialog(C.TRACK_TYPE_AUDIO, "Аудиодорожка") }
        toolbar.addView(audioButton, LinearLayout.LayoutParams(130, 48))

        val subtitleButton = controlButton("СУБТИТРЫ")
        subtitleButton.setOnClickListener { showTrackDialog(C.TRACK_TYPE_TEXT, "Субтитры") }
        val subtitleParams = LinearLayout.LayoutParams(150, 48).apply { leftMargin = 10 }
        toolbar.addView(subtitleButton, subtitleParams)

        root.addView(toolbar, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))
        setContentView(root)

        val selector = DefaultTrackSelector(this)
        val exoPlayer = ExoPlayer.Builder(this).setTrackSelector(selector).build()
        player = exoPlayer
        view.player = exoPlayer

        val subtitleJson = try {
            JSONArray(intent.getStringExtra("subtitles_json").orEmpty())
        } catch (_: Exception) {
            JSONArray()
        }
        val subtitleConfigurations = ArrayList<MediaItem.SubtitleConfiguration>()
        for (index in 0 until subtitleJson.length()) {
            val item = subtitleJson.optJSONObject(index) ?: continue
            val subtitleUrl = item.optString("url")
            val mime = item.optString("mimeType")
            if (!subtitleUrl.startsWith("https://") || mime !in setOf("text/vtt", "application/x-subrip")) continue
            val configuration = MediaItem.SubtitleConfiguration.Builder(Uri.parse(subtitleUrl))
                .setMimeType(mime)
                .setLanguage(item.optString("language").takeIf { it != "und" })
                .setLabel(item.optString("label"))
                .build()
            subtitleConfigurations.add(configuration)
        }

        val mediaItem = MediaItem.Builder()
            .setUri(url)
            .setSubtitleConfigurations(subtitleConfigurations)
            .build()

        exoPlayer.setMediaItem(mediaItem)
        exoPlayer.prepare()
        val savedPosition = intent.getLongExtra("resume_ms", library.progress(filmId))
        if (savedPosition > 5_000L) exoPlayer.seekTo(savedPosition)
        exoPlayer.playWhenReady = true

        exoPlayer.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) {
                    library.saveProgress(filmId, 0L)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                Toast.makeText(
                    this@PlayerActivity,
                    "Не удалось воспроизвести видео: " + error.errorCodeName,
                    Toast.LENGTH_LONG
                ).show()
            }
        })
    }

    private fun showTrackDialog(trackType: Int, title: String) {
        val current = player ?: return
        try {
            TrackSelectionDialogBuilder(this, title, current, trackType).build().show()
        } catch (_: Exception) {
            Toast.makeText(this, "Для этого видео нет доступных дорожек.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun controlButton(label: String): Button {
        return Button(this).apply {
            text = label
            setTextColor(Color.WHITE)
            textSize = 12f
            isAllCaps = false
            isFocusable = true
            setBackgroundColor(Color.rgb(30, 47, 67))
            setOnFocusChangeListener { view, focused ->
                view.setBackgroundColor(
                    if (focused) Color.rgb(66, 104, 143) else Color.rgb(30, 47, 67)
                )
            }
        }
    }

    private fun savePosition() {
        val current = player ?: return
        if (filmId.isBlank()) return
        val position = current.currentPosition
        if (current.playbackState == Player.STATE_ENDED || position < 5_000L) {
            library.saveProgress(filmId, 0L)
        } else {
            library.saveProgress(filmId, position)
        }
    }

    override fun onPause() {
        savePosition()
        player?.pause()
        super.onPause()
    }

    override fun onStop() {
        savePosition()
        super.onStop()
    }

    override fun onDestroy() {
        playerView?.player = null
        player?.release()
        player = null
        super.onDestroy()
    }
}
