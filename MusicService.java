package pl.lyricshud.core;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Base64;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;

/**
 * Odczytuje z Windows (przez skrypt media.ps1), co gra w Spotify, i pobiera napisy.
 * Nie wymaga Premium ani logowania. Gra tylko czyta pola volatile.
 */
public final class MusicService {
    public record Cover(String id, int width, int height, int[] argb) {}
    private record TrackLyrics(String trackId, Lyrics lyrics) {}

    private final Path script;
    private final LyricsClient lyricsClient;
    private final ScheduledExecutorService worker = Executors.newScheduledThreadPool(2, daemon("worker"));

    private volatile Process process;
    private volatile Playback playback;
    private volatile TrackLyrics lyrics;
    private volatile Cover cover;
    private volatile String error = "";
    private volatile String wantedTrack = "";
    private volatile long lastMessage;
    private long trackSeenNanos;
    private int coverCounter;

    public MusicService(Path script, LyricsClient lyricsClient) {
        this.script = script;
        this.lyricsClient = lyricsClient;
    }

    /** Uruchamia (lub restartuje) odczyt. */
    public synchronized void start() {
        stopProcess();
        error = "";
        if (!System.getProperty("os.name", "").startsWith("Windows")) {
            error = "Ta wersja działa tylko na Windows";
            return;
        }
        try {
            Files.createDirectories(script.getParent());
            try (InputStream in = MusicService.class.getResourceAsStream("/media.ps1")) {
                if (in == null) throw new IOException("Brak media.ps1 w modzie");
                Files.copy(in, script, StandardCopyOption.REPLACE_EXISTING);
            }
            Process started = new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive",
                    "-ExecutionPolicy", "Bypass", "-File", script.toAbsolutePath().toString(),
                    "-ParentPid", Long.toString(ProcessHandle.current().pid()))
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start();
            started.getOutputStream().close();
            process = started;
            Thread reader = daemon("reader").newThread(() -> read(started));
            reader.start();
        } catch (IOException e) {
            error = "Nie można uruchomić odczytu: " + e.getMessage();
        }
    }

    private void read(Process source) {
        try (BufferedReader in = new BufferedReader(
                new InputStreamReader(source.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = in.readLine()) != null && source == process) {
                handle(line, System.nanoTime());
            }
        } catch (IOException e) {
            if (source == process) error = "Błąd odczytu: " + e.getMessage();
        }
        if (source == process) {
            playback = null;
            if (error.isEmpty()) error = "Odczyt zatrzymany, kliknij Uruchom ponownie";
        }
    }

    /** Jedna linia JSON ze skryptu. */
    synchronized void handle(String line, long nowNanos) {
        try {
            JsonObject json = JsonParser.parseString(line).getAsJsonObject();
            lastMessage = System.currentTimeMillis();
            if (json.has("error")) {
                error = "Windows: " + json.get("error").getAsString();
                return;
            }
            error = "";
            if (json.has("none") || json.get("title").getAsString().isBlank()) {
                playback = null;
                return;
            }
            String title = json.get("title").getAsString();
            String artist = json.get("artist").getAsString();
            long duration = Math.max(0, json.get("duration").getAsLong());
            long position = Math.max(0, json.get("position").getAsLong());
            String id = title + '|' + artist + '|' + duration / 1000;

            boolean changed = !id.equals(wantedTrack);
            if (changed) trackSeenNanos = nowNanos;
            // gdy Windows nie podaje osi czasu, liczymy od chwili zmiany utworu
            if (duration == 0) position = (nowNanos - trackSeenNanos) / 1_000_000L;

            Playback p = new Playback(id, title, artist, artist, json.get("album").getAsString(),
                    duration, position, json.get("playing").getAsBoolean(), nowNanos);
            playback = p;

            if (changed) {
                wantedTrack = id;
                worker.execute(() -> loadLyrics(p, 0));
            }
            if (json.has("cover")) {
                loadCover(json.get("cover").getAsString());
            }
        } catch (RuntimeException e) {
            System.err.println("[lyricshud] Nieczytelna odpowiedź: " + e.getMessage());
        }
    }

    private synchronized void stopProcess() {
        Process old = process;
        process = null;
        if (old != null) old.destroy();
        playback = null;
    }

    public void stop() {
        stopProcess();
        worker.shutdownNow();
    }

    public Playback playback() {
        return playback;
    }

    /** null = jeszcze się pobierają. */
    public Lyrics lyricsFor(String trackId) {
        TrackLyrics t = lyrics;
        return t != null && t.trackId().equals(trackId) ? t.lyrics() : null;
    }

    public Cover cover() {
        return cover;
    }

    public String status() {
        if (!error.isEmpty()) return error;
        if (lastMessage == 0) return "Uruchamiam odczyt...";
        Playback p = playback;
        return p == null ? "Włącz piosenkę w aplikacji Spotify" : "Gra: " + p.title();
    }

    private void loadLyrics(Playback p, int attempt) {
        if (!p.trackId().equals(wantedTrack)) return;
        try {
            Lyrics result = lyricsClient.fetch(p);
            if (p.trackId().equals(wantedTrack)) lyrics = new TrackLyrics(p.trackId(), result);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            System.err.println("[lyricshud] Napisy: " + e.getMessage());
            if (attempt < 2 && !worker.isShutdown()) {
                worker.schedule(() -> loadLyrics(p, attempt + 1), 5, TimeUnit.SECONDS);
            } else if (p.trackId().equals(wantedTrack)) {
                lyrics = new TrackLyrics(p.trackId(), Lyrics.parse(null));
            }
        }
    }

    private void loadCover(String base64) {
        try {
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(Base64.getDecoder().decode(base64)));
            if (img == null || img.getWidth() > 1024 || img.getHeight() > 1024) return;
            int w = img.getWidth(), h = img.getHeight();
            cover = new Cover("cover" + (++coverCounter), w, h,
                    circle(img.getRGB(0, 0, w, h, null, 0, w), w, h));
        } catch (IOException | IllegalArgumentException e) {
            System.err.println("[lyricshud] Okładka: " + e.getMessage());
        }
    }

    /** Przycina okładkę do koła z wygładzoną krawędzią. */
    static int[] circle(int[] argb, int w, int h) {
        double r = Math.min(w, h) / 2.0;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                double d = Math.hypot(x + 0.5 - w / 2.0, y + 0.5 - h / 2.0);
                double alpha = Math.max(0, Math.min(1, r - d));
                argb[y * w + x] = (argb[y * w + x] & 0x00FFFFFF) | ((int) (alpha * 255) << 24);
            }
        }
        return argb;
    }

    private static ThreadFactory daemon(String name) {
        return r -> {
            Thread t = new Thread(r, "lyricshud-" + name);
            t.setDaemon(true);
            return t;
        };
    }
}
