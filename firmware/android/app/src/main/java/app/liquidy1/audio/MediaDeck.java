package app.liquidy1.audio;

import android.media.AudioManager;
import android.media.MediaPlayer;

import app.liquidy1.media.Sound;

/** El motor anterior: MediaPlayer de Android, con el ecualizador de preajustes del sistema. · The previous engine: Android's MediaPlayer, with the system preset equalizer. */
public final class MediaDeck implements Deck {
    private final MediaPlayer mp = new MediaPlayer();
    private boolean prepared;

    @Override public void open(String path, final Callback cb) {
        mp.setAudioStreamType(AudioManager.STREAM_MUSIC);
        Sound.attach(mp);
        mp.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
            @Override public void onPrepared(MediaPlayer p) { prepared = true; cb.onPrepared(MediaDeck.this); }
        });
        mp.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
            @Override public void onCompletion(MediaPlayer p) { cb.onCompletion(MediaDeck.this); }
        });
        mp.setOnErrorListener(new MediaPlayer.OnErrorListener() {
            @Override public boolean onError(MediaPlayer p, int w, int e) { cb.onError(MediaDeck.this); return true; }
        });
        try {
            mp.setDataSource(path);
            mp.prepareAsync();
        } catch (Exception e) {
            cb.onError(this);
        }
    }

    @Override public void start() { mp.start(); }

    @Override public void pause() { try { if (mp.isPlaying()) mp.pause(); } catch (IllegalStateException ignored) {} }

    @Override public boolean isPlaying() { try { return mp.isPlaying(); } catch (IllegalStateException e) { return false; } }

    @Override public void seekTo(int ms) { try { mp.seekTo(ms); } catch (IllegalStateException ignored) {} }

    @Override public int position() {
        if (!prepared) return 0;
        try { return mp.getCurrentPosition(); } catch (IllegalStateException e) { return 0; }
    }

    @Override public int duration() {
        if (!prepared) return 0;
        try { return mp.getDuration(); } catch (IllegalStateException e) { return 0; }
    }

    @Override public void setVolume(float v) { try { mp.setVolume(v, v); } catch (IllegalStateException ignored) {} }

    @Override public void setNext(Deck next) {
        try { mp.setNextMediaPlayer(next instanceof MediaDeck ? ((MediaDeck) next).mp : null); } catch (RuntimeException ignored) {}
    }

    @Override public void release() {
        Sound.detach(mp);
        try { mp.release(); } catch (RuntimeException ignored) {}
    }
}
