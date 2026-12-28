package org.ymxr;

import java.util.ArrayList;
import java.util.List;
import org.dtx.Table;
import org.jspecify.annotations.Nullable;
import org.ymxs.YMXS.Row;

/**
 * The claim list of a tune file, from version 16 on (SPEC.md 3.6): the timers
 * that init claims, and then the claims and restores during the tune. Each of
 * these happens at the end of the call for its row, after the last register
 * write. An effect in the list is explicit. The timers of the other effects
 * are implicit: init claims them and stop restores them (SPEC.md 4.1, 4.7).
 *
 * <pre>
 *   offset  bytes  what it is
 *   0       2      N, the number of entries
 *   2       1      the claims at init, bit i for effect i, bits 7 to 4 are 0
 *   3       1      0
 *   4       6N     the entries: the row, a long; the effect, 0 to 3; and 0 for
 *                 a claim or 1 for a restore
 * </pre>
 *
 * @param init the claims at init, bit i for effect i
 * @param entries the entries in the order of their rows, within a row the
 *     restores before the claims, and each of these in the order of the
 *     effects
 */
record Claims(int init, List<Claims.Entry> entries) {

    /** The list of a tune with only implicit timers. */
    static final Claims NONE = new Claims(0, List.of());

    /** The size of the list without its entries, and the size of an entry. */
    static final int HEAD = 4;
    static final int ENTRY = 6;

    /** The highest number of entries, which is a word. */
    static final int MOST = 65535;

    /**
     * A claim or a restore of the timer of an effect, at the end of the call
     * for this row.
     */
    record Entry(int row, int effect, boolean restore) {
    }

    Claims {
        entries = List.copyOf(entries);
    }

    /** Whether all timers of the tune are implicit. */
    boolean empty() {
        return init == 0 && entries.isEmpty();
    }

    /** The explicit effects, bit i for effect i. */
    int effects() {
        int out = init;
        for (Entry entry : entries) {
            out |= 1 << entry.effect();
        }
        return out;
    }

    /** The list as in the file (SPEC.md 3.6). */
    byte[] bytes() {
        byte[] out = new byte[HEAD + ENTRY * entries.size()];
        Tune.putWord(out, 0, entries.size());
        out[2] = (byte) init;
        int at = HEAD;
        for (Entry entry : entries) {
            Tune.putLong(out, at, entry.row());
            out[at + 4] = (byte) entry.effect();
            out[at + 5] = (byte) (entry.restore() ? 1 : 0);
            at += ENTRY;
        }
        return out;
    }

    /**
     * The list for the rows of a tune structure (doc/claims.md 4.1).
     * {@code repeat} is the repeat row, or the number of rows for a tune that
     * plays once.
     *
     * <p>In the structure a claim belongs to the row that first needs the
     * timer, but the player claims it at the end of the call before that. A
     * claim at row 0 is therefore made at init, and one at row N at the end
     * of call N - 1. A claim at the repeat row is also made at the end of the
     * last call, before the tune repeats. A restore at row N is made at the
     * end of call N.
     */
    static Claims of(List<Row> rows, int repeat) {
        int size = rows.size();
        int init = 0;
        List<Entry> entries = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            if (!rows.isEmpty() && rows.get(0).claims().contains(Schema.timer(i))) {
                init |= 1 << i;
            }
        }
        for (int f = 0; f < size; f++) {
            for (int i = 0; i < 4; i++) {
                if (rows.get(f).restores().contains(Schema.timer(i))) {
                    entries.add(new Entry(f, i, true));
                }
            }
            Row next = f + 1 < size ? rows.get(f + 1) : repeat < size ? rows.get(repeat) : null;
            for (int i = 0; next != null && i < 4; i++) {
                if (next.claims().contains(Schema.timer(i))) {
                    entries.add(new Entry(f, i, false));
                }
            }
        }
        if (entries.size() > MOST) {
            throw new IllegalArgumentException("the tune claims and restores a timer "
                    + entries.size() + " times, and a claim list has " + MOST + " entries");
        }
        return new Claims(init, entries);
    }

    /**
     * Which entries a tool adds for the implicit timers of a tune
     * (doc/claims.md 4.3). With {@code lazy}, a timer is claimed just before
     * the first row that uses it. With a {@code gap} of 0 or more, it is
     * restored after a Stop if the effect is then idle for at least that many
     * frames. With a gap of -1, only stop restores it.
     */
    record Fill(boolean lazy, int gap) {

        /** Do not add entries: init claims each implicit timer and stop
         *  restores it. */
        static final Fill NONE = new Fill(false, -1);

        /** The number of idle frames for {@code -restore} without a number. */
        static final int GAP = 50;

        /** Whether the tool adds entries. */
        boolean any() {
            return lazy || gap >= 0;
        }
    }

    /**
     * The list with entries added for the implicit timers, as {@code fill}
     * selects them (doc/claims.md 4.3). {@code effects} has the effects used
     * with the bits above the byte. The explicit effects keep their entries.
     * The tune must have a timer after a call if the timer can run then, or
     * if the next row uses the effect (SPEC.md 4.1.1). Between these calls
     * there are stretches in which the timer is idle, and there the host can
     * have it: before the first use with {@code Lazy}, and after a Stop if
     * the stretch is long enough. The stretch after the last Stop of a tune
     * that plays once is always long enough.
     *
     * <p>When a tune repeats, the owner after the last row must be the owner
     * after the row before the repeat row. If an idle stretch reaches both
     * places, the host has the timer only if it could have it in both.
     * Otherwise the tune keeps it.
     */
    static Claims fill(Claims list, Table table, int effects, Fill fill) {
        if (!fill.any()) {
            return list;
        }
        int rows = table.rows();
        int repeat = table.repeat();
        boolean loops = repeat < rows;
        boolean[] taken = new boolean[rows];
        for (Entry entry : list.entries()) {
            taken[entry.row()] = true;
        }
        List<Change> changes = new ArrayList<>();
        int init = list.init();
        int implicit = effects & 0xF & ~list.effects();
        for (int i = 0; i < 4; i++) {
            if ((implicit & 1 << i) == 0) {
                continue;
            }
            boolean[] tune = owner(table, effects, i, fill);
            if (tune == null) {
                continue;
            }
            if (tune[0]) {
                init |= 1 << i;
            }
            // index k is for after the call for row k - 1, and index 0 for
            // after init
            for (int k = 1; k <= rows; k++) {
                if (tune[k] && !tune[k - 1]) {
                    int first = k - 1;
                    while (first > 0 && !tune[first - 1] && !(loops && first == repeat + 1)) {
                        first--;
                    }
                    if (loops && k - 1 == repeat) {
                        // Each pass claims the timer in the call for the
                        // repeat row. An earlier call is not in the loop.
                        first = k;
                    }
                    changes.add(new Change(i, false, k - 1, first - 1, k - 1));
                } else if (!tune[k] && tune[k - 1]) {
                    int last = k;
                    while (last < rows && !tune[last + 1] && !(loops && last == repeat)) {
                        last++;
                    }
                    changes.add(new Change(i, true, k - 1, k - 1, last - 1));
                }
            }
        }
        // The order is that of the rows, and then of the effects. A call can
        // only have one change here. If its place is in use, a claim moves to
        // an earlier call and a restore to a later one.
        changes.sort((a, b) -> a.at() != b.at() ? Integer.compare(a.at(), b.at())
                : Integer.compare(a.effect(), b.effect()));
        List<Entry> entries = new ArrayList<>(list.entries());
        int[] restored = {-2, -2, -2, -2};
        for (Change change : changes) {
            int at = change.at();
            if (change.restore()) {
                for (int p = change.at(); p <= change.last(); p++) {
                    if (!taken[p]) {
                        at = p;
                        break;
                    }
                }
                restored[change.effect()] = at;
            } else {
                int first = Math.max(change.first(), restored[change.effect()] + 1);
                for (int p = change.at(); p >= first; p--) {
                    if (p < 0 || !taken[p]) {
                        at = p;
                        break;
                    }
                }
            }
            if (at < 0) {
                init |= 1 << change.effect();
                continue;
            }
            taken[at] = true;
            entries.add(new Entry(at, change.effect(), change.restore()));
        }
        entries.sort((a, b) -> a.row() != b.row() ? Integer.compare(a.row(), b.row())
                : a.restore() != b.restore() ? (a.restore() ? -1 : 1)
                : Integer.compare(a.effect(), b.effect()));
        if (entries.size() > MOST) {
            throw new IllegalArgumentException("the tune claims and restores a timer "
                    + entries.size() + " times, and a claim list has " + MOST + " entries");
        }
        return new Claims(init, entries);
    }

    /** A claim or a restore that is to be added. The best place is the end of
     *  call {@code at}, but any call from {@code first} to {@code last} is
     *  possible, where -1 is init. */
    private record Change(int effect, boolean restore, int at, int first, int last) {
    }

    /**
     * Whether the tune (true) or the host (false) has the timer of effect
     * {@code i}: at index 0 after init, and at index k after the call for row
     * k - 1. Null if the effect is not used.
     */
    private static boolean @Nullable [] owner(Table table, int effects, int i, Fill fill) {
        int rows = table.rows();
        int repeat = table.repeat();
        boolean loops = repeat < rows;
        boolean[] runs = new boolean[rows];
        boolean[] stops = new boolean[rows];
        int t = Columns.EFFECT + 4 * i;
        int m = Columns.mapping(effects, i);
        int x = Columns.cut(effects, i);
        boolean any = false;
        byte[][] columns = Columns.of(table);
        for (int f = 0; f < rows; f++) {
            int source = columns[t + 1][f] & 0xFF;
            int control = columns[t + 2][f] & 0xFF;
            int map = m >= 0 ? columns[m][f] & 0xFF : 0;
            int cut = x >= 0 ? columns[x][f] & 0xFF : 0;
            runs[f] = ((source | control | map | cut) & 0x80) != 0
                    || columns[t + 3][f] != 0;
            stops[f] = source == 0x80;
            any |= runs[f];
        }
        if (!any) {
            return null;
        }
        // The timer can run after call f if the last row that used the effect
        // was not a Stop. In a loop, that can be a row of the pass before.
        boolean[] running = new boolean[rows];
        boolean on = false;
        for (int pass = 0; pass < (loops ? 3 : 1); pass++) {
            for (int f = pass == 0 ? 0 : repeat; f < rows; f++) {
                if (runs[f]) {
                    on = !stops[f];
                }
                running[f] |= on;
            }
        }
        boolean[] need = new boolean[rows + 1];
        need[0] = runs[0];
        boolean inLoop = false;
        for (int f = 0; f < rows; f++) {
            need[f + 1] = running[f] || (f + 1 < rows ? runs[f + 1] : loops && runs[repeat]);
            inLoop |= loops && f >= repeat && need[f + 1];
        }
        boolean host = false;
        if (loops && !need[repeat] && !need[rows]) {
            // Here the timer is idle both at the repeat row and at the end.
            // The host can have it there only if it can have it in both
            // stretches: the one before the repeat row, and the one from the
            // end back to the repeat row.
            int a = repeat;
            while (a > 0 && !need[a - 1]) {
                a--;
            }
            int end = rows;
            while (end > repeat + 1 && !need[end - 1]) {
                end--;
            }
            int start = repeat;
            if (!need[repeat + 1]) {
                start++;
                while (start < rows && !need[start + 1]) {
                    start++;
                }
            }
            int across = (rows - end + 1) + (start - repeat);
            if (!inLoop) {
                host = a > 0 && fill.gap() >= 0;
            } else {
                boolean before = a == 0 ? fill.lazy()
                        : back(fill, repeat - a + 1 + start - repeat);
                host = before && back(fill, across);
            }
        }
        if (loops && !host) {
            need[repeat] = true;
            need[rows] = true;
        }
        boolean[] tune = new boolean[rows + 1];
        for (int s = 0; s <= rows; s++) {
            if (need[s]) {
                tune[s] = true;
                continue;
            }
            int e = s;
            while (e < rows && !need[e + 1] && !(loops && e == repeat)) {
                e++;
            }
            boolean wrap = host && (e == repeat || e == rows || s == repeat + 1);
            boolean given = wrap ? host
                    : s == 0 ? fill.lazy()
                    : !loops && e == rows ? fill.gap() >= 0
                    : back(fill, e - s + 1);
            for (int k = s; k <= e; k++) {
                tune[k] = !given;
            }
            s = e;
        }
        return tune;
    }

    /** Whether an idle stretch of this many frames after a Stop is long
     *  enough for a restore. */
    private static boolean back(Fill fill, int frames) {
        return fill.gap() >= 0 && frames >= Math.max(fill.gap(), 1);
    }

    /** The entry with which the list continues when the tune repeats: the
     *  first with a row of at least {@code repeat}, or the number of entries
     *  without one. */
    int wrap(int repeat) {
        int k = 0;
        while (k < entries.size() && entries.get(k).row() < repeat) {
            k++;
        }
        return k;
    }

    /** The claims at the end of the call for row {@code before}, bit i for
     *  effect i. */
    int claimed(int before) {
        int out = 0;
        for (Entry entry : entries) {
            if (entry.row() == before && !entry.restore()) {
                out |= 1 << entry.effect();
            }
        }
        return out;
    }

    /** The restores at the end of the call for row {@code f}, bit i for
     *  effect i. */
    int restored(int f) {
        int out = 0;
        for (Entry entry : entries) {
            if (entry.row() == f && entry.restore()) {
                out |= 1 << entry.effect();
            }
        }
        return out;
    }
}
