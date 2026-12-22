package org.ymxr;

import java.util.ArrayList;
import java.util.List;
import org.dtx.Table;
import org.jspecify.annotations.Nullable;
import org.ymxs.YMXS.Row;

/**
 * The claim list of a tune file of version 16 (SPEC.md 3.6): the effects
 * whose timers init keeps and claims, and the entries, each a claim or a
 * restore of an effect's timer at the end of a row's call, after the
 * call's last write. An effect the list names is explicit; init claims
 * each other effect the tune runs and stop releases it (SPEC.md 4.1,
 * 4.7).
 *
 * <pre>
 *  offset  bytes  what it is
 *  0       2      N, the entries
 *  2       1      the claims at init: bit i where init keeps and claims
 *                 effect i's timer, bits 7 to 4 0
 *  3       1      0
 *  4       6N     the entries: the row, a long; the effect, 0 to 3; 0 for
 *                 a claim or 1 for a restore
 * </pre>
 *
 * @param init the claims at init, bit i for effect i
 * @param entries the entries in row order, and within a row the restores
 *        before the claims, effects 0 to 3
 */
record Claims(int init, List<Claims.Entry> entries) {

    /** The list of a tune whose timers are all implicit. */
    static final Claims NONE = new Claims(0, List.of());

    /** The bytes before the entries, and the bytes of an entry. */
    static final int HEAD = 4;
    static final int ENTRY = 6;

    /** The most entries the word N counts. */
    static final int MOST = 65535;

    /**
     * An entry: at the end of the call that reads {@code row}, a claim or,
     * where {@code restore}, a restore of the timer of {@code effect}.
     */
    record Entry(int row, int effect, boolean restore) {
    }

    Claims {
        entries = List.copyOf(entries);
    }

    /** Whether every timer of the tune is implicit. */
    boolean empty() {
        return init == 0 && entries.isEmpty();
    }

    /** The effects the list names, bit i for effect i: the explicit
     *  effects. */
    int effects() {
        int out = init;
        for (Entry entry : entries) {
            out |= 1 << entry.effect();
        }
        return out;
    }

    /** The list's bytes (SPEC.md 3.6). */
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
     * The list of a structure's rows, {@code repeat} the repeat row or the
     * row count for a tune that plays once (doc/claims.md 4.1): a claim at
     * row 0 is a claim at init; a claim at row N, N 1 or more, an entry at
     * the end of call N - 1; a claim at the repeat row also an entry at the
     * end of the last row's call; and a restore at row N an entry at the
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
     * The entries a tool fills in for the implicit timers of a tune
     * (doc/claims.md 4.3): with {@code lazy} a claim at the first row that
     * runs the effect, and with a {@code gap} of 0 or more a restore at
     * each Stop followed by that many frames or more before the effect
     * runs again. With a gap of -1, the player restores a filled timer at
     * stop alone.
     */
    record Fill(boolean lazy, int gap) {

        /** Each implicit timer claimed at init and released at stop. */
        static final Fill NONE = new Fill(false, -1);

        /** The gap of {@code -restore} with G absent, in frames. */
        static final int GAP = 50;

        /** Whether the tool fills in any timer. */
        boolean any() {
            return lazy || gap >= 0;
        }
    }

    /**
     * The list with the implicit timers of a tune filled in (doc/claims.md
     * 4.3), {@code effects} its effects byte with the bits above it and
     * {@code table} its table. The tune has the timer of effect i after a
     * call where the timer may run after it, in the first pass or a loop,
     * and where the next row runs the effect (SPEC.md 4.1.1). The host has
     * it in the other calls of a stretch the fill returns: the calls
     * before the first run with {@code lazy}; with a gap, the calls after
     * the Stop of the last run, and the calls between a Stop and the next
     * run where they are the gap or more. In a tune that repeats, the one
     * of the two that has the timer after the last row has it after row
     * RR - 1, the host where the fill returns both stretches and the
     * tune otherwise. The list's explicit effects keep their entries.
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
            // index k is the state after the call that reads row k - 1,
            // index 0 after init
            for (int k = 1; k <= rows; k++) {
                if (tune[k] && !tune[k - 1]) {
                    int first = k - 1;
                    while (first > 0 && !tune[first - 1] && !(loops && first == repeat + 1)) {
                        first--;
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
        // in row order, and within a row effects 0 to 3; a claim moves one
        // call earlier and a restore one later until it is the only change
        // of its call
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

    /** A change the fill places: at the end of call {@code at}, where it
     *  begins, and within calls {@code first} to {@code last}, -1 for
     *  init. */
    private record Change(int effect, boolean restore, int at, int first, int last) {
    }

    /**
     * Which of the two has the timer of effect {@code i} after init and
     * after each call, true for the tune, index k after the call that
     * reads row k - 1; null where no row runs the effect.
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
        // the timer may run after call f where the last row before it that
        // runs the effect is other than a Stop, in the first pass or a loop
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
            // the stretch before the repeat row, and the one through the
            // wrap: the host has the timer at the wrap where the fill returns
            // both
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

    /** Whether the fill returns a stretch of {@code frames} calls
     *  between a Stop and the next run. */
    private static boolean back(Fill fill, int frames) {
        return fill.gap() >= 0 && frames >= Math.max(fill.gap(), 1);
    }

    /** The first entry the wrap returns to: the first whose row is
     *  {@code repeat} or later, or the entry count where none is. */
    int wrap(int repeat) {
        int k = 0;
        while (k < entries.size() && entries.get(k).row() < repeat) {
            k++;
        }
        return k;
    }

    /** The claims of the frame that reads row {@code f}: those at init for
     *  row 0 of the first pass, and those at the end of the call before
     *  otherwise, the last row's call for the repeat row of a loop. Bit i
     *  for effect i. */
    int claimed(int before) {
        int out = 0;
        for (Entry entry : entries) {
            if (entry.row() == before && !entry.restore()) {
                out |= 1 << entry.effect();
            }
        }
        return out;
    }

    /** The restores at the end of the call that reads row {@code f}, bit i
     *  for effect i. */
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
