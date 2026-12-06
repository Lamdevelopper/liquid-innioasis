package app.liquidy1.audio;

/**
 * Una pista cargada, lista para sonar: la usa Player sin saber qué motor hay
 * debajo. {@link MediaDeck} es el reproductor de Android (el anterior) y
 * {@link DspDeck} el motor Liquid. Mismas reglas que MediaPlayer: open() prepara
 * en segundo plano y avisa con onPrepared; con setNext() la siguiente pista
 * empieza sin hueco y la actual avisa con onCompletion. Todo se llama desde el
 * hilo principal y los avisos llegan también al hilo principal.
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
    /** Volumen de los fundidos (0–1); no es el volumen del sistema. */
    void setVolume(float v);
    /** La siguiente pista, ya preparada (null: ninguna). */
    void setNext(Deck next);
    void release();
}
