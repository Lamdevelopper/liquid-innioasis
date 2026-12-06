package app.liquidy1.audio;

/**
 * Una pista cargada, lista para sonar: la usa Player sin saber qué motor hay
 * debajo. {@link MediaDeck} es el reproductor de Android (el anterior) y
 * {@link DspDeck} el motor Liquid. Mismas reglas que MediaPlayer: open() prepara
 * en segundo plano y avisa con onPrepared; con setNext() la siguiente pista
 * empieza sin hueco y la actual avisa con onCompletion. Todo se llama desde el
 * hilo principal y los avisos llegan también al hilo principal.
 *
 * A loaded track, ready to play: Player uses it without knowing which engine is
 * underneath. {@link MediaDeck} is the Android player (the previous one) and
 * {@link DspDeck} the Liquid engine. Same rules as MediaPlayer: open() prepares
 * in the background and reports with onPrepared; with setNext() the next track
 * starts without a gap and the current one reports with onCompletion. Everything
 * is called from the main thread and callbacks also arrive on the main thread.
 */
public interface Deck {
    interface Callback {
        void onPrepared(Deck d);
        void onCompletion(Deck d);
        void onError(Deck d);
    }

    void open(String path, Callback cb);
    void start();
    void pause();
    boolean isPlaying();
    void seekTo(int ms);
    int position();
    int duration();
    /** Volumen de los fundidos (0–1); no es el volumen del sistema. · Fade volume (0–1); not the system volume. */
    void setVolume(float v);
    /** La siguiente pista, ya preparada (null: ninguna). · The next track, already prepared (null: none). */
    void setNext(Deck next);
    void release();
}
