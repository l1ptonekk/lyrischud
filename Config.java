package pl.lyricshud.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Ustawienia zapisywane w config/lyricshud.json. Kolory w formacie ARGB. */
public final class Config {
    public enum Style { WYSPA, PROSTOKAT, SZKLO, SAM_TEKST }
    public enum Highlight { RAMKA, KARAOKE, CALA_LINIA }

    public boolean enabled = true;
    /** Środek HUD-a jako ułamek szerokości ekranu. */
    public float posX = 0.5f;
    /** Górna krawędź jako ułamek wysokości ekranu. */
    public float posY = 0.03f;
    public float scale = 1.0f;
    public int width = 200;
    public int radius = 10;
    public Style style = Style.WYSPA;
    public Highlight highlight = Highlight.RAMKA;
    public boolean customFont = true;
    public boolean textShadow = false;
    public boolean showCover = true;
    public boolean showBars = true;
    public boolean showFps = true;
    public boolean showPing = true;
    public boolean showTitle = true;
    public boolean hideWhenPaused = false;
    public int lyricsOffsetMs = 0;

    public int background = 0xF0160F2A;
    public int textSung = 0xFFFFFFFF;
    public int textUpcoming = 0xFF8D8798;
    public int highlightColor = 0x80A08A50;
    public int bars = 0xFFFFE6B0;
    public int sideText = 0xFFFFFFFF;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static Config load(Path file) {
        try {
            if (Files.exists(file)) {
                Config c = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), Config.class);
                if (c != null) {
                    c.sanitize();
                    return c;
                }
            }
        } catch (IOException | RuntimeException e) {
            System.err.println("[lyricshud] Nie można wczytać konfiguracji: " + e.getMessage());
        }
        return new Config();
    }

    public void save(Path file) {
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, GSON.toJson(this), StandardCharsets.UTF_8);
        } catch (IOException e) {
            System.err.println("[lyricshud] Nie można zapisać konfiguracji: " + e.getMessage());
        }
    }

    public void sanitize() {
        if (style == null) style = Style.WYSPA;
        if (highlight == null) highlight = Highlight.RAMKA;
        posX = Math.max(0f, Math.min(1f, posX));
        posY = Math.max(0f, Math.min(1f, posY));
        scale = Math.max(0.5f, Math.min(2.5f, scale));
        width = Math.max(100, Math.min(400, width));
        radius = Math.max(0, Math.min(10, radius));
        lyricsOffsetMs = Math.max(-5000, Math.min(5000, lyricsOffsetMs));
    }

    /** Przywraca wygląd i pozycję. */
    public void resetLook() {
        Config d = new Config();
        posX = d.posX; posY = d.posY; scale = d.scale; width = d.width; radius = d.radius;
        style = d.style; highlight = d.highlight; customFont = d.customFont; textShadow = d.textShadow;
        background = d.background; textSung = d.textSung; textUpcoming = d.textUpcoming;
        highlightColor = d.highlightColor; bars = d.bars; sideText = d.sideText;
    }
}
