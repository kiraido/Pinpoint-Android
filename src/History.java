package cn.local.pinpoint;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import cn.local.pinpoint.Coordinates.Crs;

/** Ordered by submission, even if the device clock moves backwards. */
final class History {
    static final int LIMIT = 50;
    static final String RECORDS = "history_v1", ENABLED = "history_enabled";

    static final class Entry {
        final long time;
        final String x, y, wgsX, wgsY;
        final Crs source;
        private final String key;

        Entry(long time, Crs source, String lon, String lat) {
            if (time <= 0 || source == null) throw new IllegalArgumentException();
            this.time = time;
            this.source = source;
            String[] pair = Point.pair(lon, lat).split(",");
            x = pair[0];
            y = pair[1];
            String[] wgs = Coordinates.forService(x, y, source);
            wgsX = wgs[0];
            wgsY = wgs[1];
            key = source.name() + "," + normalized(x) + "," + normalized(y);
        }

        private static String normalized(String value) {
            return new BigDecimal(value).stripTrailingZeros().toPlainString();
        }

        String pair() { return x + "," + y; }
        String wgs() { return wgsX + "," + wgsY; }
    }

    private final ArrayList<Entry> entries = new ArrayList<>();

    // Exactly four fields per line. Only validated decimal strings and enum names
    // are written, so commas and newlines cannot appear inside a field.
    History(String saved) {
        if (saved == null || saved.isEmpty()) return;
        Set<String> seen = new HashSet<>();
        for (String line : saved.split("\n")) {
            if (entries.size() == LIMIT) break;
            String[] fields = line.split(",", -1);
            if (fields.length != 4) continue;
            try {
                Entry entry = new Entry(Long.parseLong(fields[0]), Crs.valueOf(fields[1]), fields[2], fields[3]);
                if (seen.add(entry.key)) entries.add(entry);
            } catch (IllegalArgumentException invalid) {
                // Ignore one damaged record without discarding the rest.
            }
        }
    }

    int size() { return entries.size(); }
    Entry get(int index) { return entries.get(index); }

    static String record(String saved, boolean enabled, long time, String source,
                         String lon, String lat, String published) {
        if (!enabled) return saved;
        Entry entry = new Entry(time, Crs.valueOf(source), lon, lat);
        if (!entry.wgs().equals(published)) return saved;
        History history = new History(saved);
        history.add(entry);
        return history.encode();
    }

    void add(Entry entry) {
        entries.removeIf(previous -> previous.key.equals(entry.key));
        entries.add(0, entry);
        if (entries.size() > LIMIT) entries.remove(LIMIT);
    }

    boolean remove(Entry selected) {
        return entries.removeIf(e -> e.key.equals(selected.key) && e.time == selected.time);
    }

    String encode() {
        StringBuilder result = new StringBuilder();
        for (Entry e : entries) {
            result.append(e.time).append(',').append(e.source.name()).append(',')
                    .append(e.pair()).append('\n');
        }
        return result.toString();
    }
}
