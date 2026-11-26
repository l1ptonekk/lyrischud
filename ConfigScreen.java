package pl.lyricshud;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import pl.lyricshud.core.Config;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/** Menu pod prawym Shiftem. Podgląd HUD-a można przeciągać myszą. */
public final class ConfigScreen extends Screen {
    private static final String[] TABS = {"Wygląd", "Pozycja", "Kolory", "Elementy", "Spotify"};
    private static final String[] COLOR_NAMES =
            {"Tło", "Tekst", "Przyszły tekst", "Podświetlenie", "Paski", "Napisy obok"};
    private static final int PANEL_W = 310;
    private static final int PANEL_H = 164;

    private static int tab = 0;
    private static int colorTarget = 0;

    private final Config c = LyricsHudMod.config;
    private int panelX, panelY;
    private boolean dragging;
    private double grabX, grabY;

    public ConfigScreen() {
        super(Text.literal("Lyrics HUD"));
    }

    @Override
    protected void init() {
        panelX = (width - PANEL_W) / 2;
        panelY = Math.max(52, (height - PANEL_H) / 2);

        for (int i = 0; i < TABS.length; i++) {
            int index = i;
            ButtonWidget b = button(panelX + 5 + i * 60, panelY + 5, 60, TABS[i], () -> {
                tab = index;
                clearAndInit();
            });
            b.active = i != tab;
        }

        switch (tab) {
            case 0 -> initLook();
            case 1 -> initPosition();
            case 2 -> initColors();
            case 3 -> initElements();
            default -> initSpotify();
        }

        button(panelX + 5, panelY + PANEL_H - 25, 148, "Resetuj wygląd", () -> {
            c.resetLook();
            clearAndInit();
        });
        button(panelX + 157, panelY + PANEL_H - 25, 148, "Gotowe", this::close);
    }

    private void initLook() {
        cycle(col(0), row(0), "Styl", () -> pretty(c.style.name()),
                () -> c.style = Config.Style.values()[(c.style.ordinal() + 1) % Config.Style.values().length]);
        cycle(col(1), row(0), "Słowo", () -> pretty(c.highlight.name()),
                () -> c.highlight = Config.Highlight.values()[(c.highlight.ordinal() + 1) % Config.Highlight.values().length]);
        slider(col(0), row(1), 148, 0.5, 2.5, c.scale,
                v -> "Wielkość: " + Math.round(v * 100) + "%", v -> c.scale = (float) v);
        slider(col(1), row(1), 148, 100, 400, c.width,
                v -> "Szerokość: " + Math.round(v), v -> c.width = (int) Math.round(v));
        slider(col(0), row(2), 148, 0, 10, c.radius,
                v -> "Zaokrąglenie: " + Math.round(v), v -> c.radius = (int) Math.round(v));
        toggle(col(1), row(2), "Ładna czcionka", () -> c.customFont, v -> c.customFont = v);
        toggle(col(0), row(3), "Cień tekstu", () -> c.textShadow, v -> c.textShadow = v);
        slider(col(1), row(3), 148, -5000, 5000, c.lyricsOffsetMs,
                v -> "Synchro: " + Math.round(v / 100) * 100 + " ms",
                v -> c.lyricsOffsetMs = (int) Math.round(v / 100) * 100);
    }

    private void initPosition() {
        slider(col(0), row(0), 300, 0, 1, c.posX,
                v -> "Poziomo: " + Math.round(v * 100) + "%", v -> c.posX = (float) v);
        slider(col(0), row(1), 300, 0, 1, c.posY,
                v -> "Pionowo: " + Math.round(v * 100) + "%", v -> c.posY = (float) v);
        button(col(0), row(2), 148, "Góra środek", () -> place(0.5f, 0.03f));
        button(col(1), row(2), 148, "Dół środek", () -> place(0.5f, 0.75f));
        button(col(0), row(3), 148, "Lewy górny", () -> place(0f, 0.03f));
        button(col(1), row(3), 148, "Prawy górny", () -> place(1f, 0.03f));
    }

    private void initColors() {
        cycle(col(0), row(0), "Element", () -> COLOR_NAMES[colorTarget],
                () -> colorTarget = (colorTarget + 1) % COLOR_NAMES.length);

        TextFieldWidget hex = new TextFieldWidget(textRenderer, col(1), row(0), 148, 20, Text.literal("HEX"));
        hex.setMaxLength(9);
        hex.setText(String.format("#%08X", color()));
        hex.setChangedListener(s -> {
            String v = s.startsWith("#") ? s.substring(1) : s;
            if (v.matches("[0-9a-fA-F]{8}")) setColor((int) Long.parseLong(v, 16));
        });
        addDrawableChild(hex);

        channel(col(0), row(1), "Czerwony", 16);
        channel(col(1), row(1), "Zielony", 8);
        channel(col(0), row(2), "Niebieski", 0);
        channel(col(1), row(2), "Krycie", 24);

        button(col(0), row(3), 72, "Zachód", () -> theme(0xF0160F2A, 0xFFFFFFFF, 0xFF8D8798, 0x80A08A50, 0xFFFFE6B0));
        button(col(0) + 76, row(3), 72, "Spotify", () -> theme(0xF0121212, 0xFFFFFFFF, 0xFF7A7A7A, 0x801DB954, 0xFF1DB954));
        button(col(1), row(3), 72, "Neon", () -> theme(0xE0080818, 0xFF00F0FF, 0xFF4A6A80, 0x80FF00C8, 0xFFFF00C8));
        button(col(1) + 76, row(3), 72, "Jasny", () -> theme(0xF0F5F5F5, 0xFF111111, 0xFF999999, 0x60FFC400, 0xFF333333));
    }

    private void initElements() {
        toggle(col(0), row(0), "Mod włączony", () -> c.enabled, v -> c.enabled = v);
        toggle(col(1), row(0), "Okładka", () -> c.showCover, v -> c.showCover = v);
        toggle(col(0), row(1), "Paski dźwięku", () -> c.showBars, v -> c.showBars = v);
        toggle(col(1), row(1), "Tytuł pod spodem", () -> c.showTitle, v -> c.showTitle = v);
        toggle(col(0), row(2), "Licznik FPS", () -> c.showFps, v -> c.showFps = v);
        toggle(col(1), row(2), "Ping", () -> c.showPing, v -> c.showPing = v);
        toggle(col(0), row(3), "Ukryj przy pauzie", () -> c.hideWhenPaused, v -> c.hideWhenPaused = v);
    }

    private void initSpotify() {
        button(col(0), row(2), 300, "Uruchom odczyt ponownie", LyricsHudMod.music::start);
    }

    @Override
    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
        // bez rozmycia, żeby podgląd był wyraźny
        ctx.fill(0, 0, width, height, 0x50000000);
        ctx.fill(panelX, panelY, panelX + PANEL_W, panelY + PANEL_H, 0xD0101018);
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        if (tab == 4) {
            ctx.drawCenteredTextWithShadow(textRenderer, "Bez logowania i bez Premium.",
                    width / 2, row(0) + 2, 0xFFFFFF);
            ctx.drawCenteredTextWithShadow(textRenderer, "Włącz aplikację Spotify na tym komputerze.",
                    width / 2, row(0) + 14, 0xB0B0B0);
            String status = textRenderer.trimToWidth(LyricsHudMod.music.status(), 300);
            ctx.drawCenteredTextWithShadow(textRenderer, status, width / 2, row(3) + 6, 0xFFFFFF);
        }
        if (tab == 2) {
            ctx.fill(panelX + PANEL_W + 4, row(0), panelX + PANEL_W + 24, row(0) + 20, color());
        }
        HudRenderer.render(ctx, true);
        ctx.drawCenteredTextWithShadow(textRenderer, "Przeciągnij napisy myszą, aby je przenieść",
                width / 2, height - 12, 0xB0B0B0);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        HudRenderer.Bounds b = HudRenderer.bounds(width, height);
        if (button == 0 && b.contains(mouseX, mouseY)) {
            dragging = true;
            grabX = mouseX - (b.x() + b.w() / 2);
            grabY = mouseY - b.y();
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        if (dragging) {
            c.posX = (float) Math.max(0, Math.min(1, (mouseX - grabX) / width));
            c.posY = (float) Math.max(0, Math.min(1, (mouseY - grabY) / height));
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (dragging) {
            dragging = false;
            clearAndInit(); // odświeża suwaki pozycji
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // Shift w polu tekstowym służy do pisania, nie zamyka menu
        if (!(getFocused() instanceof TextFieldWidget) && LyricsHudMod.menuKey.matchesKey(keyCode, scanCode)) {
            close();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void removed() {
        c.sanitize();
        LyricsHudMod.saveConfig();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    // --- pomocnicze ---

    private int col(int i) {
        return panelX + 5 + i * 152;
    }

    private int row(int i) {
        return panelY + 31 + i * 26;
    }

    private ButtonWidget button(int x, int y, int w, String label, Runnable action) {
        return addDrawableChild(ButtonWidget.builder(Text.literal(label), b -> action.run())
                .dimensions(x, y, w, 20).build());
    }

    private void cycle(int x, int y, String label, java.util.function.Supplier<String> value, Runnable next) {
        button(x, y, 148, label + ": " + value.get(), () -> {
            next.run();
            clearAndInit();
        });
    }

    private void toggle(int x, int y, String label, BooleanSupplier get, Consumer<Boolean> set) {
        button(x, y, 148, label + ": " + (get.getAsBoolean() ? "TAK" : "NIE"), () -> {
            set.accept(!get.getAsBoolean());
            clearAndInit();
        });
    }

    private void slider(int x, int y, int w, double min, double max, double current,
                        DoubleFunction<String> label, DoubleConsumer set) {
        addDrawableChild(new Slider(x, y, w, min, max, current, label, set));
    }

    private void channel(int x, int y, String name, int shift) {
        IntSupplier get = () -> (color() >>> shift) & 0xFF;
        IntConsumer set = v -> setColor((color() & ~(0xFF << shift)) | (v << shift));
        slider(x, y, 148, 0, 255, get.getAsInt(),
                v -> name + ": " + Math.round(v), v -> set.accept((int) Math.round(v)));
    }

    private void place(float x, float y) {
        c.posX = x;
        c.posY = y;
        clearAndInit();
    }

    private void theme(int background, int sung, int upcoming, int highlight, int bars) {
        c.background = background;
        c.textSung = sung;
        c.textUpcoming = upcoming;
        c.highlightColor = highlight;
        c.bars = bars;
        clearAndInit();
    }

    private int color() {
        return switch (colorTarget) {
            case 0 -> c.background;
            case 1 -> c.textSung;
            case 2 -> c.textUpcoming;
            case 3 -> c.highlightColor;
            case 4 -> c.bars;
            default -> c.sideText;
        };
    }

    private void setColor(int value) {
        switch (colorTarget) {
            case 0 -> c.background = value;
            case 1 -> c.textSung = value;
            case 2 -> c.textUpcoming = value;
            case 3 -> c.highlightColor = value;
            case 4 -> c.bars = value;
            default -> c.sideText = value;
        }
    }

    private static String pretty(String name) {
        return switch (name) {
            case "WYSPA" -> "Wyspa";
            case "PROSTOKAT" -> "Prostokąt";
            case "SZKLO" -> "Szkło";
            case "SAM_TEKST" -> "Sam tekst";
            case "RAMKA" -> "Ramka";
            case "KARAOKE" -> "Karaoke";
            default -> "Cała linia";
        };
    }

    private static final class Slider extends SliderWidget {
        private final double min, max;
        private final DoubleFunction<String> label;
        private final DoubleConsumer set;

        Slider(int x, int y, int w, double min, double max, double current,
               DoubleFunction<String> label, DoubleConsumer set) {
            super(x, y, w, 20, Text.empty(), Math.max(0, Math.min(1, (current - min) / (max - min))));
            this.min = min;
            this.max = max;
            this.label = label;
            this.set = set;
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            setMessage(Text.literal(label.apply(min + value * (max - min))));
        }

        @Override
        protected void applyValue() {
            set.accept(min + value * (max - min));
        }
    }
}
