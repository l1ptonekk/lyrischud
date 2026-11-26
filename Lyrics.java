package pl.lyricshud.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Napisy zsynchronizowane w formacie LRC (czas na początku każdej linii). */
public final class Lyrics {
    public record Line(long timeMs, String text) {}

    /** Zakres znaków [start, end) aktualnie śpiewanego słowa. */
    public record Word(int start, int end) {}

    private static final Pattern STAMP = Pattern.compile("\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?]");
    private static final Pattern OFFSET = Pattern.compile("\\[offset:\\s*([+-]?\\d{1,7})\\s*]");

    public final List<Line> lines;

    private Lyrics(List<Line> lines) {
        this.lines = lines;
    }

    public static Lyrics parse(String lrc) {
        List<Line> out = new ArrayList<>();
        if (lrc == null) return new Lyrics(out);
        long offset = 0;
        Matcher o = OFFSET.matcher(lrc);
        if (o.find()) offset = Long.parseLong(o.group(1));

        for (String raw : lrc.split("\\r?\\n")) {
            Matcher m = STAMP.matcher(raw);
            List<Long> times = new ArrayList<>();
            int end = 0;
            while (m.find() && m.start() == end) {
                long ms = Long.parseLong(m.group(1)) * 60_000 + Long.parseLong(m.group(2)) * 1000;
                String frac = m.group(3);
                if (frac != null) ms += Long.parseLong((frac + "00").substring(0, 3));
                times.add(Math.max(0, ms - offset));
                end = m.end();
            }
            String text = raw.substring(end).trim().replaceAll("<\\d+:\\d+(?:\\.\\d+)?>", "").replaceAll("\\s+", " ").trim();
            for (long t : times) out.add(new Line(t, text));
        }
        out.sort(Comparator.comparingLong(Line::timeMs));
        return new Lyrics(out);
    }

    public boolean isEmpty() {
        return lines.isEmpty();
    }

    /** Indeks linii dla danej pozycji utworu albo -1 przed pierwszą linią. */
    public int indexAt(long positionMs) {
        int lo = 0, hi = lines.size() - 1, found = -1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            if (lines.get(mid).timeMs() <= positionMs) {
                found = mid;
                lo = mid + 1;
            } else {
                hi = mid - 1;
            }
        }
        return found;
    }

    /**
     * LRC nie zawiera czasów słów, więc są one szacowane proporcjonalnie do długości słów.
     */
    public Word wordAt(int index, long positionMs) {
        String text = lines.get(index).text();
        if (text.isEmpty()) return new Word(0, 0);
        long start = lines.get(index).timeMs();
        long gap = index + 1 < lines.size() ? lines.get(index + 1).timeMs() - start : 5000;
        long sung = Math.max(1, Math.min(gap, 600 + text.length() * 110L));
        double progress = Math.max(0, Math.min(0.999, (positionMs - start) / (double) sung));
        int target = (int) (progress * text.length());

        int from = text.lastIndexOf(' ', target) + 1;
        if (target < text.length() && text.charAt(target) == ' ') {
            from = text.lastIndexOf(' ', target - 1) + 1;
        }
        int to = text.indexOf(' ', from);
        return new Word(from, to < 0 ? text.length() : to);
    }
}
