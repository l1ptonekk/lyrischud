package pl.lyricshud.core;

/** Migawka tego, co gra w Spotify. */
public record Playback(String trackId, String title, String artist, String firstArtist, String album,
                       long durationMs, long progressMs, boolean playing, long fetchedAtNanos) {

    public long positionAt(long nowNanos) {
        long pos = progressMs + (playing ? (nowNanos - fetchedAtNanos) / 1_000_000L : 0);
        return Math.max(0, durationMs > 0 ? Math.min(durationMs, pos) : pos);
    }
}
