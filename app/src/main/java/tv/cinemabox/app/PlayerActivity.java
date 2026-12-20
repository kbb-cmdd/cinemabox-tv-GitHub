package tv.cinemabox.app;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;

public class PlayerActivity extends Activity {
    private ExoPlayer player;
    private PlayerView playerView;
    private String filmId = "";
    private SharedPreferences prefs;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        String title = getIntent().getStringExtra("title");
        String url = getIntent().getStringExtra("url");
        filmId = getIntent().getStringExtra("film_id");
        prefs = getSharedPreferences("cinemabox_local", MODE_PRIVATE);

        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(Color.BLACK);
        playerView = new PlayerView(this);
        playerView.setUseController(true);
        playerView.setControllerAutoShow(true);
        playerView.setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS);
        frame.addView(playerView, new FrameLayout.LayoutParams(-1, -1));

        TextView heading = new TextView(this);
        heading.setText(title == null ? "CinemaBox TV" : title);
        heading.setTextColor(Color.WHITE);
        heading.setTextSize(17);
        heading.setPadding(24, 16, 24, 16);
        heading.setBackgroundColor(0x99000000);
        FrameLayout.LayoutParams hp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START);
        frame.addView(heading, hp);
        setContentView(frame);

        if (url == null || !(url.startsWith("https://") || url.startsWith("http://"))) {
            Toast.makeText(this, "Некорректная ссылка на видео", Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        player = new ExoPlayer.Builder(this).build();
        playerView.setPlayer(player);
        long resume = prefs.getLong("position_" + filmId, 0L);
        player.setMediaItem(MediaItem.fromUri(url));
        player.prepare();
        if (resume > 5000) player.seekTo(resume);
        player.play();

        player.addListener(new Player.Listener() {
            @Override public void onPlaybackStateChanged(int state) {
                if (state == Player.STATE_ENDED) prefs.edit().remove("position_" + filmId).apply();
            }
            @Override public void onPlayerError(PlaybackException error) {
                Toast.makeText(PlayerActivity.this,
                        "Не удалось воспроизвести видео: " + error.getErrorCodeName(),
                        Toast.LENGTH_LONG).show();
            }
        });
    }

    private void savePosition() {
        if (player != null && !filmId.isEmpty()) {
            long position = player.getCurrentPosition();
            if (player.getPlaybackState() == Player.STATE_ENDED || position < 5000) {
                prefs.edit().remove("position_" + filmId).apply();
            } else {
                prefs.edit().putLong("position_" + filmId, position).apply();
            }
        }
    }

    @Override protected void onPause() {
        savePosition();
        if (player != null) player.pause();
        super.onPause();
    }

    @Override protected void onDestroy() {
        if (playerView != null) playerView.setPlayer(null);
        if (player != null) player.release();
        super.onDestroy();
    }
}
