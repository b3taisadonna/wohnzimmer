package tv.wohnzimmer.app;

import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo;
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector;
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.ui.PlayerView;

import java.util.ArrayList;
import java.util.List;

public class PlayerActivity extends AppCompatActivity {
    private static final MediaCodecSelector SOFTWARE_VIDEO = (mimeType, secure, tunneling) -> {
        List<MediaCodecInfo> infos = MediaCodecUtil.getDecoderInfos(mimeType, secure, tunneling);
        if (!mimeType.startsWith("video/")) return infos;
        List<MediaCodecInfo> software = new ArrayList<>();
        for (MediaCodecInfo info : infos) {
            if (info.softwareOnly) software.add(info);
        }
        return software.isEmpty() ? infos : software;
    };

    private ExoPlayer player;
    private PlayerView playerView;
    private boolean softwareVideo;
    private long pendingSeek = -1;
    private boolean seekApplied;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Session.queue.isEmpty()) {
            finish();
            return;
        }
        setContentView(R.layout.activity_player);
        playerView = findViewById(R.id.player);
        createPlayer();
        findViewById(R.id.fav).setOnClickListener(v -> toggleFavorite());
        playCurrent(true);
    }

    private void createPlayer() {
        DefaultHttpDataSource.Factory dataSource = new DefaultHttpDataSource.Factory()
                .setUserAgent(Net.UA)
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(15000)
                .setReadTimeoutMs(20000);
        DefaultRenderersFactory renderers = new DefaultRenderersFactory(this)
                .forceDisableMediaCodecAsynchronousQueueing()
                .setEnableDecoderFallback(true);
        if (softwareVideo) renderers.setMediaCodecSelector(SOFTWARE_VIDEO);
        player = new ExoPlayer.Builder(this, renderers)
                .setMediaSourceFactory(new DefaultMediaSourceFactory(this).setDataSourceFactory(dataSource))
                .build();
        playerView.setPlayer(player);
        playerView.setControllerShowTimeoutMs(4000);
        player.addListener(new Player.Listener() {
            @Override
            public void onPlaybackStateChanged(int state) {
                if (state == Player.STATE_READY && pendingSeek > 0 && !seekApplied) {
                    long duration = player.getDuration();
                    if (duration <= 0 || pendingSeek < duration - 2000) player.seekTo(pendingSeek);
                    seekApplied = true;
                }
                if (state == Player.STATE_ENDED) nextEpisode();
            }

            @Override
            public void onPlayerError(PlaybackException error) {
                if (!softwareVideo && isCodecFailure(error)) {
                    softwareVideo = true;
                    playerView.post(PlayerActivity.this::restartWithSoftwareDecoder);
                    return;
                }
                TextView box = findViewById(R.id.error);
                box.setVisibility(View.VISIBLE);
                String message = error.getMessage() == null ? "Der Stream kam nicht an." : error.getMessage();
                box.setText("Der Stream kam nicht an.\n" + message);
            }
        });
    }

    private static boolean isCodecFailure(PlaybackException error) {
        String message = error.getMessage();
        return message != null && message.contains("MediaCodec");
    }

    private void restartWithSoftwareDecoder() {
        if (isFinishing() || isDestroyed()) return;
        if (player != null) {
            playerView.setPlayer(null);
            player.release();
            player = null;
        }
        createPlayer();
        playCurrent(false);
    }

    private void playCurrent(boolean restore) {
        Entry entry = current();
        if (entry == null) {
            finish();
            return;
        }
        findViewById(R.id.error).setVisibility(View.GONE);
        ((TextView) findViewById(R.id.title)).setText(entry.name);
        ((TextView) findViewById(R.id.subtitle)).setText(subtitle(entry));
        updateFavLabel();
        Library.remember(this, entry);
        seekApplied = false;
        pendingSeek = restore && !"live".equals(entry.kind) ? Library.progress(this, entry.id) : -1;
        player.setMediaItem(MediaItem.fromUri(entry.url));
        player.prepare();
        player.play();
    }

    private void toggleFavorite() {
        Entry entry = current();
        if (entry == null) return;
        boolean on = Library.toggleFavorite(this, entry);
        updateFavLabel();
        ((TextView) findViewById(R.id.subtitle)).setText((on ? "Gemerkt · " : "") + subtitle(entry));
    }

    private void updateFavLabel() {
        Entry entry = current();
        TextView fav = findViewById(R.id.fav);
        boolean on = entry != null && Library.isFavorite(this, entry.id);
        fav.setText(on ? R.string.unfavorite : R.string.favorite);
    }

    private void zap(int dir) {
        Entry entry = current();
        if (entry == null || !"live".equals(entry.kind) || Session.queue.isEmpty()) return;
        int n = Session.queue.size();
        for (int step = 1; step <= n; step++) {
            int i = Session.index + dir * step;
            i %= n;
            if (i < 0) i += n;
            Entry next = Session.queue.get(i);
            if ("live".equals(next.kind) && next.url != null && !next.url.isEmpty()) {
                saveProgress();
                Session.index = i;
                playCurrent(false);
                return;
            }
        }
    }

    private void nextEpisode() {
        Entry entry = current();
        if (entry == null || !"episode".equals(entry.kind)) return;
        String title = entry.seriesTitle == null ? "" : entry.seriesTitle;
        for (int i = Session.index + 1; i < Session.queue.size(); i++) {
            Entry next = Session.queue.get(i);
            String nextTitle = next.seriesTitle == null ? "" : next.seriesTitle;
            if ("episode".equals(next.kind) && title.equals(nextTitle)) {
                Session.index = i;
                playCurrent(false);
                return;
            }
        }
    }

    private Entry current() {
        if (Session.index < 0 || Session.index >= Session.queue.size()) return null;
        return Session.queue.get(Session.index);
    }

    private void saveProgress() {
        Entry entry = current();
        if (entry == null || player == null || "live".equals(entry.kind)) return;
        long pos = player.getCurrentPosition();
        long dur = player.getDuration();
        if (pos < 5000 || (dur > 0 && pos > dur - 10000)) Library.saveProgress(this, entry.id, 0);
        else Library.saveProgress(this, entry.id, pos);
    }

    private static String subtitle(Entry entry) {
        if ("live".equals(entry.kind)) return entry.group == null ? "Live" : "Live · " + entry.group;
        if ("episode".equals(entry.kind)) {
            String series = entry.seriesTitle == null ? "" : entry.seriesTitle + " · ";
            if (entry.season > 0 || entry.episode > 0) {
                return series + String.format(java.util.Locale.ROOT, "S%02dE%02d", Math.max(entry.season, 1), Math.max(entry.episode, 1));
            }
            return series + "Folge";
        }
        return entry.group == null ? "Film" : entry.group;
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            int key = event.getKeyCode();
            Entry entry = current();
            boolean live = entry != null && "live".equals(entry.kind);
            if (live && (key == KeyEvent.KEYCODE_DPAD_UP || key == KeyEvent.KEYCODE_CHANNEL_UP)) {
                zap(-1);
                return true;
            }
            if (live && (key == KeyEvent.KEYCODE_DPAD_DOWN || key == KeyEvent.KEYCODE_CHANNEL_DOWN)) {
                zap(1);
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    protected void onPause() {
        saveProgress();
        if (player != null) player.pause();
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (player != null) player.play();
    }

    @Override
    protected void onDestroy() {
        if (player != null) {
            player.release();
            player = null;
        }
        super.onDestroy();
    }
}
