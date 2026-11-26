package pl.lyricshud.core;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.net.http.HttpResponse;

/** Pobiera napisy z darmowej bazy lrclib.net (Spotify nie udostępnia napisów w API). */
public final class LyricsClient {
    private final String base;

    public LyricsClient() {
        this("https://lrclib.net");
    }

    public LyricsClient(String base) {
        this.base = base;
    }

    /** Zwraca puste napisy, gdy ich nie ma. Wyjątek oznacza błąd sieci (warto spróbować ponownie). */
    public Lyrics fetch(Playback p) throws IOException, InterruptedException {
        String query = "track_name=" + Http.enc(p.title()) + "&artist_name=" + Http.enc(p.firstArtist());
        long seconds = Math.round(p.durationMs() / 1000.0);

        // dokładne zapytanie wymaga albumu i długości, a Windows nie zawsze je podaje
        if (!p.album().isBlank() && seconds > 0) {
            HttpResponse<String> exact = Http.send(Http.request(base + "/api/get?" + query
                    + "&album_name=" + Http.enc(p.album()) + "&duration=" + seconds).GET().build());
            if (exact.statusCode() == 200) {
                String synced = synced(JsonParser.parseString(exact.body()).getAsJsonObject());
                if (synced != null) return Lyrics.parse(synced);
            } else if (exact.statusCode() != 404) {
                throw new IOException("lrclib HTTP " + exact.statusCode());
            }
        }

        HttpResponse<String> search = Http.send(Http.request(base + "/api/search?" + query).GET().build());
        if (search.statusCode() != 200) throw new IOException("lrclib HTTP " + search.statusCode());

        String best = null;
        double bestDiff = 4.0; // inna długość = inna wersja i rozjechane napisy
        for (JsonElement el : JsonParser.parseString(search.body()).getAsJsonArray()) {
            JsonObject o = el.getAsJsonObject();
            String synced = synced(o);
            if (synced == null) continue;
            if (p.durationMs() <= 0) return Lyrics.parse(synced); // brak długości: pierwszy wynik
            if (!o.has("duration") || o.get("duration").isJsonNull()) continue;
            double diff = Math.abs(o.get("duration").getAsDouble() - p.durationMs() / 1000.0);
            if (diff < bestDiff) {
                bestDiff = diff;
                best = synced;
            }
        }
        return Lyrics.parse(best);
    }

    private static String synced(JsonObject o) {
        JsonElement e = o.get("syncedLyrics");
        return e == null || e.isJsonNull() || e.getAsString().isBlank() ? null : e.getAsString();
    }
}
