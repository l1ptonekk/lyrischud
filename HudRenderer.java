package pl.lyricshud;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import pl.lyricshud.core.Config;
import pl.lyricshud.core.Lyrics;
import pl.lyricshud.core.MusicService;
import pl.lyricshud.core.Playback;

public final class HudRenderer {
    private static final int HEIGHT = 20;
    private static final Identifier COVER_ID = Identifier.of("lyricshud", "cover");
    private static final Identifier FONT_ID = Identifier.of("lyricshud", "poppins");

    private static String coverId;
    private static int coverW, coverH;
    private static float scroll;
    private static String scrollKey = "";
    private static long lastFrame;

    /** Prostokąt zajmowany przez pigułkę na ekranie (do przeciągania myszą). */
    public record Bounds(float x, float y, float w, float h) {
        boolean contains(double px, double py) {
            return px >= x && px <= x + w && py >= y && py <= y + h;
        }
    }

    public static Bounds bounds(int screenW, int screenH) {
        Config c = LyricsHudMod.config;
        float w = c.width * c.scale;
        float h = HEIGHT * c.scale;
        float x = Math.max(0, Math.min(screenW - w, c.posX * screenW - w / 2));
        float y = Math.max(0, Math.min(screenH - h, c.posY * screenH));
        return new Bounds(x, y, w, h);
    }

    public static void render(DrawContext ctx, boolean preview) {
        MinecraftClient mc = MinecraftClient.getInstance();
        Config c = LyricsHudMod.config;
        Playback p = LyricsHudMod.music.playback();
        if (!preview && (p == null || (c.hideWhenPaused && !p.playing()))) return;

        String line;
        Lyrics.Word word = null;
        String lineKey;
        if (p == null) {
            line = "tak będą wyglądać napisy piosenki";
            word = new Lyrics.Word(19, 25);
            lineKey = "preview";
        } else {
            long pos = p.positionAt(System.nanoTime()) + c.lyricsOffsetMs;
            Lyrics lyrics = LyricsHudMod.music.lyricsFor(p.trackId());
            int index = lyrics == null ? -1 : lyrics.indexAt(pos);
            if (index >= 0 && !lyrics.lines.get(index).text().isEmpty()) {
                line = lyrics.lines.get(index).text();
                word = lyrics.wordAt(index, pos);
                lineKey = p.trackId() + ':' + index;
            } else {
                // wstęp, przerwa instrumentalna albo brak napisów: pokazujemy, co leci
                boolean waiting = lyrics != null && !lyrics.isEmpty();
                line = (waiting ? "♪ " : "") + p.title() + " • " + p.artist();
                lineKey = p.trackId() + ":title";
            }
        }

        Bounds b = bounds(ctx.getScaledWindowWidth(), ctx.getScaledWindowHeight());
        ctx.getMatrices().push();
        ctx.getMatrices().translate(b.x(), b.y(), 0f);
        ctx.getMatrices().scale(c.scale, c.scale, 1f);

        int w = c.width;
        int radius = c.style == Config.Style.PROSTOKAT ? Math.min(3, c.radius) : c.radius;
        int background = c.style == Config.Style.SZKLO ? withAlpha(c.background, (c.background >>> 24) / 2)
                : c.background;
        if (c.style != Config.Style.SAM_TEKST) {
            if (c.style == Config.Style.SZKLO) {
                roundedRect(ctx, -0.6f, -0.6f, w + 1.2f, HEIGHT + 1.2f, radius + 0.6f, 0x30FFFFFF, c.scale);
            }
            roundedRect(ctx, 0, 0, w, HEIGHT, radius, background, c.scale);
        }

        int left = 7;
        if (c.showCover) {
            drawCover(ctx, c);
            left = 21;
        }
        int right = w - 7;
        if (c.showBars) {
            drawBars(ctx, c, w - 17, p == null || p.playing());
            right = w - 21;
        }

        drawLine(ctx, mc, c, b, line, word, lineKey, left, right, background);

        TextRenderer tr = mc.textRenderer;
        int textY = (HEIGHT - tr.fontHeight) / 2 + 1;
        if (c.showFps) {
            Text fps = styled(mc.getCurrentFps() + " fps", c);
            // gdy brakuje miejsca z boku, licznik się nie rysuje
            int fw = tr.getWidth(fps);
            if (b.x() >= (fw + 6) * c.scale) ctx.drawText(tr, fps, -fw - 6, textY, c.sideText, true);
        }
        if (c.showPing) drawPing(ctx, mc, c, b, w + 6, textY);

        if (c.showTitle && p != null && !lineKey.endsWith(":title")) {
            String title = p.title() + " • " + p.artist();
            if (tr.getWidth(styled(title, c)) > w) {
                while (title.length() > 1 && tr.getWidth(styled(title + "...", c)) > w) {
                    title = title.substring(0, title.length() - 1);
                }
                title += "...";
            }
            Text text = styled(title, c);
            ctx.drawText(tr, text, (w - tr.getWidth(text)) / 2, HEIGHT + 3, c.sideText, true);
        }
        ctx.getMatrices().pop();
    }

    private static void drawLine(DrawContext ctx, MinecraftClient mc, Config c, Bounds b, String line,
                                 Lyrics.Word word, String key, int left, int right, int background) {
        TextRenderer tr = mc.textRenderer;
        int area = right - left;
        int total = tr.getWidth(styled(line, c));
        int wordStart = word == null ? 0 : tr.getWidth(styled(line.substring(0, word.start()), c));
        int wordEnd = word == null ? total : tr.getWidth(styled(line.substring(0, word.end()), c));

        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - lastFrame) / 1e9f);
        lastFrame = now;

        float target = 0;
        if (total > area) {
            if (word != null) {
                target = Math.max(0, Math.min(total - area, (wordStart + wordEnd) / 2f - area * 0.55f));
            } else {
                // tytuł bez napisów przewija się tam i z powrotem
                double phase = (System.currentTimeMillis() % 8000) / 8000.0;
                double wave = Math.max(0, Math.min(1, 1.5 - Math.abs(phase * 4 - 2)));
                target = (float) ((total - area) * wave);
            }
        }
        if (!key.equals(scrollKey)) {
            scrollKey = key;
            scroll = target;
        } else {
            scroll += (target - scroll) * Math.min(1f, dt * 9f);
        }

        float textX = total <= area ? left + (area - total) / 2f : left - scroll;
        int textY = (HEIGHT - tr.fontHeight) / 2 + 1;

        // scissor w 1.21.1 ignoruje macierze, więc liczymy współrzędne ekranowe
        ctx.enableScissor((int) Math.floor(b.x() + left * c.scale), (int) Math.floor(b.y()),
                (int) Math.ceil(b.x() + right * c.scale), (int) Math.ceil(b.y() + b.h()));
        ctx.getMatrices().push();
        ctx.getMatrices().translate(textX, 0f, 0f);

        if (word != null && c.highlight == Config.Highlight.RAMKA && word.end() > word.start()) {
            roundedRect(ctx, wordStart - 1.5f, 4, wordEnd - wordStart + 3, HEIGHT - 8, 2.5f,
                    c.highlightColor, c.scale);
        }

        if (word == null || c.highlight == Config.Highlight.CALA_LINIA) {
            ctx.drawText(tr, styled(line, c), 0, textY, c.textSung, c.textShadow);
        } else {
            int s = word.start(), e = word.end();
            ctx.drawText(tr, styled(line.substring(0, s), c), 0, textY, c.textSung, c.textShadow);
            int current = c.highlight == Config.Highlight.KARAOKE ? c.highlightColor | 0xFF000000 : c.textSung;
            ctx.drawText(tr, styled(line.substring(s, e), c), wordStart, textY, current, c.textShadow);
            ctx.drawText(tr, styled(line.substring(e), c), wordEnd, textY, c.textUpcoming, c.textShadow);
        }
        ctx.getMatrices().pop();
        ctx.disableScissor();

        // miękkie wygaszenie na krawędziach przewijanego tekstu
        if (total > area && c.style != Config.Style.SAM_TEKST) {
            int alpha = background >>> 24;
            ctx.getMatrices().push();
            ctx.getMatrices().translate(0f, 0f, 1f); // nad tekstem z cieniem
            for (int i = 0; i < 8; i++) {
                int color = withAlpha(background, alpha * (8 - i) / 9);
                if (scroll > 1) ctx.fill(left + i, 3, left + i + 1, HEIGHT - 3, color);
                if (scroll < total - area - 1) ctx.fill(right - i - 1, 3, right - i, HEIGHT - 3, color);
            }
            ctx.getMatrices().pop();
        }
    }

    private static void drawCover(DrawContext ctx, Config c) {
        MinecraftClient mc = MinecraftClient.getInstance();
        MusicService.Cover cover = LyricsHudMod.music.cover();
        if (cover != null && !cover.id().equals(coverId)) {
            NativeImage image = new NativeImage(cover.width(), cover.height(), false);
            for (int y = 0; y < cover.height(); y++) {
                for (int x = 0; x < cover.width(); x++) {
                    int p = cover.argb()[y * cover.width() + x];
                    // NativeImage oczekuje ABGR
                    int abgr = (p & 0xFF00FF00) | ((p >> 16) & 0xFF) | ((p & 0xFF) << 16);
                    image.setColor(x, y, abgr);
                }
            }
            NativeImageBackedTexture texture = new NativeImageBackedTexture(image);
            mc.getTextureManager().registerTexture(COVER_ID, texture); // zwalnia poprzednią
            texture.setFilter(true, false);
            coverId = cover.id();
            coverW = cover.width();
            coverH = cover.height();
        }
        if (cover != null && coverId != null) {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            ctx.drawTexture(COVER_ID, 3, 3, 14, 14, 0f, 0f, coverW, coverH, coverW, coverH);
            RenderSystem.disableBlend();
        } else {
            roundedRect(ctx, 3, 3, 14, 14, 7, 0xFF1DB954, c.scale);
        }
    }

    private static void drawBars(DrawContext ctx, Config c, int x, boolean playing) {
        double t = System.currentTimeMillis() / 1000.0;
        for (int i = 0; i < 4; i++) {
            float h = playing ? (float) (3 + 5 * Math.abs(Math.sin(t * (4.1 + i * 1.3) + i * 1.7))) : 2f;
            roundedRect(ctx, x + i * 3f, (HEIGHT - h) / 2f, 1.8f, h, 0.9f, c.bars, c.scale);
        }
    }

    private static void drawPing(DrawContext ctx, MinecraftClient mc, Config c, Bounds b, int x, int textY) {
        int ping = 0;
        if (mc.player != null && mc.getNetworkHandler() != null) {
            PlayerListEntry entry = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
            if (entry != null) ping = entry.getLatency();
        }
        Text text = styled(ping + " ms", c);
        int tw = mc.textRenderer.getWidth(text);
        if (b.x() + b.w() + (tw + 18) * c.scale > mc.getWindow().getScaledWidth()) return;
        ctx.drawText(mc.textRenderer, text, x, textY, c.sideText, true);
        int strength = ping < 80 ? 3 : ping < 180 ? 2 : 1;
        for (int i = 0; i < 3; i++) {
            int color = i < strength ? c.sideText : withAlpha(c.sideText, 70);
            int bx = x + tw + 4 + i * 3;
            ctx.fill(bx, 12 - i * 2, bx + 2, 14, color);
        }
    }

    /** Wygładzony prostokąt z zaokrąglonymi rogami, rysowany w fizycznych pikselach. */
    private static void roundedRect(DrawContext ctx, float x, float y, float w, float h, float r,
                                    int color, float scale) {
        float f = (float) (scale * MinecraftClient.getInstance().getWindow().getScaleFactor());
        int pw = Math.round(w * f), ph = Math.round(h * f);
        if (pw <= 0 || ph <= 0 || (color >>> 24) == 0) return;
        float pr = Math.max(0, Math.min(r * f, Math.min(pw, ph) / 2f));
        int corner = (int) Math.ceil(pr);

        ctx.getMatrices().push();
        ctx.getMatrices().translate(x, y, 0f);
        ctx.getMatrices().scale(1f / f, 1f / f, 1f);
        ctx.draw(() -> {
            if (ph > corner * 2) ctx.fill(0, corner, pw, ph - corner, color);
            for (int row = 0; row < corner; row++) {
                float dy = pr - row - 0.5f;
                float inset = pr - (float) Math.sqrt(Math.max(0, pr * pr - dy * dy));
                int full = (int) Math.ceil(inset);
                int edge = withAlpha(color, Math.round((color >>> 24) * (full - inset)));
                for (int yy : new int[]{row, ph - 1 - row}) {
                    ctx.fill(full, yy, pw - full, yy + 1, color);
                    if (full > 0) {
                        ctx.fill(full - 1, yy, full, yy + 1, edge);
                        ctx.fill(pw - full, yy, pw - full + 1, yy + 1, edge);
                    }
                }
            }
        });
        ctx.getMatrices().pop();
    }

    private static Text styled(String s, Config c) {
        return c.customFont ? Text.literal(s).setStyle(Style.EMPTY.withFont(FONT_ID)) : Text.literal(s);
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (Math.max(0, Math.min(255, alpha)) << 24);
    }
}
