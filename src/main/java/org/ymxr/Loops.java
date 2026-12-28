package org.ymxr;

import java.util.List;
import org.dtx.Table;

/**
 * Chooses the effects for which a linked player has a handler for each row of
 * a short loop (doc/LINKER.md, Short loops).
 *
 * <p>A short loop is a source of 3 to 16 rows, with one column and a marker,
 * that repeats from row 0, in a tune without cuts. With a handler for each
 * row, its tick has the cycles of a tick of a square. A start and a remap
 * then write the value of every row. In such a player a square is started in
 * the same way.
 *
 * <p>The model is the plain player of {@link Ticked.Plain}, as for
 * {@link Load}. It counts the cycles that the ticks save, less the cycles
 * that the starts and the remaps add.
 */
final class Loops extends Ticked.Plain {

    /** The highest number of rows of a short loop. */
    static final int MOST = 16;

    // Cycles close to those of performance.md, Short loops. In each array, the
    // first number is without a transformation and the second is with one.

    /** The cycles that a tick saves, and those that the tick of the last row
     *  saves. For the highest effect the last row saves {@link Load#HIGHEST}
     *  cycles more. */
    static final int[] TICK = {24, 48};
    static final int[] LAST = {10, 34};

    /** The cycles that a start or a remap adds for each row. */
    static final int[] ROW = {42, 64};

    /** What a start adds to the cycles of the rows. The first is for a start
     *  over a short loop or a square with as many rows, without a reset of the
     *  place. The second is for any other start. */
    static final int[] OVER = {-110, -224};
    static final int[] START = {190, 240};

    /** What any other start adds as well: if it does not reset the place, if
     *  the place is then another row than 0, and if the last short loop or
     *  square of the effect had another number of rows. */
    static final int KEPT = 60;
    static final int INSIDE = 200;
    static final int CLOSED = 200;

    /** What a remap adds to the cycles of the rows: one to the identity, one
     *  from the identity, and one between two transformations. The first two
     *  move the general handler to another one, which costs more. */
    static final int TO_IDENTITY = -690;
    static final int FROM_IDENTITY = -1030;
    static final int REMAP = 410;

    /** The cycles that a square adds: a start over a square without a reset of
     *  the place, and a remap. */
    static final int[] SQUARE_OVER = {240, -150};
    static final int SQUARE_REMAP = 100;

    /** The cycles that the short loops of a player must save in a frame, and
     *  those of each effect. An effect with them has about 100 to 450 bytes
     *  more, and the player about 500 bytes for all effects. */
    static final int LEAST = 100;
    static final int EACH = 25;

    private final boolean[] looped;
    private final boolean[] square;
    private final int[] running = new int[4];
    private final int[] mapping = new int[4];
    private final int[] closed = new int[4];
    private final int highest;
    private final long[] saved = new long[4];
    private long squares;

    private Loops(TuneFile tune, Ticked.Song song) {
        super(song, tune.frameRate() == Load.VBL_RATE ? Ticked.VBL_LENGTH
                : Ticked.length(tune.frameRate()));
        highest = Load.highest(song.effects);
        looped = new boolean[song.sources.length];
        square = new boolean[song.sources.length];
        for (int s = 1; s <= tune.sources().size(); s++) {
            looped[s] = in(tune, s);
            square[s] = !tune.pitch().has(s)
                    && Link.kind(tune.sources().get(s - 1), tune.counted().get(s - 1))
                            .equals("square");
        }
    }

    /** Whether source {@code s} is a short loop. A pitch source is not one,
     *  because it has other handlers. */
    static boolean in(TuneFile tune, int s) {
        if (s < 1 || s > tune.sources().size() || tune.counted().get(s - 1)
                || Columns.cuts(tune.effects()) || tune.pitch().has(s)) {
            return false;
        }
        Table source = tune.sources().get(s - 1);
        return source.columns() == 1 && source.repeat() == 0 && source.rows() > 2
                && source.rows() <= MOST;
    }

    /** Plays the next frame. Its starts and remaps are those of the row that
     *  the player reads. */
    private void next() {
        for (int i = 0; i < 4 && !ended; i++) {
            if ((song.effects & 1 << i) == 0) {
                continue;
            }
            int s = song.at(row, Columns.EFFECT + 4 * i + 1);
            int k = song.at(row, Columns.EFFECT + 4 * i + 2);
            int m = song.mappingAt >= 0 ? song.at(row, song.mappingAt + i) : 0;
            if (s == 0x80) {
                // a stop, which ignores its mapping column
                running[i] = 0;
                continue;
            }
            int before = mapping[i];
            if ((m & 0x80) != 0) {
                mapping[i] = m & 0x7F;
            }
            if ((s & 0x80) != 0) {
                running[i] = s & 0x7F;
            }
            long cost = 0;
            if (!looped[running[i]] && !square[running[i]]) {
                continue;
            } else if ((s & 0x80) != 0) {
                cost = start(i, running[i], (k & 0xA0) == 0xA0);
            } else if (mapping[i] != before) {
                cost = remap(i, running[i], before);
            }
            if (looped[running[i]]) {
                saved[i] -= cost;
            } else {
                squares += cost;
            }
        }
        frame();
    }

    /** The cycles that a start of source {@code s} on effect {@code i} adds.
     *  The source before it is still in {@code fx[i]}. */
    private long start(int i, int s, boolean reset) {
        int mapped = mapping[i] != 0 ? 1 : 0;
        int rows = song.rowsOf(s);
        int last = fx[i].connected ? fx[i].source : 0;
        boolean same = closed[i] == rows;
        closed[i] = rows;
        if (same && !reset && (looped[last] || square[last])) {
            return square[s] ? SQUARE_OVER[mapped] : ROW[mapped] * rows + OVER[mapped];
        }
        return ROW[mapped] * rows + START[mapped] + (same ? 0 : CLOSED)
                + (reset ? 0 : fx[i].place % rows == 0 ? KEPT : KEPT + INSIDE);
    }

    /** The cycles that a remap of source {@code s} on effect {@code i} adds.
     *  {@code before} is the mapping before it. */
    private long remap(int i, int s, int before) {
        if (square[s]) {
            return SQUARE_REMAP;
        }
        return mapping[i] == 0 ? ROW[0] * song.rowsOf(s) + TO_IDENTITY
                : ROW[1] * song.rowsOf(s) + (before == 0 ? FROM_IDENTITY : REMAP);
    }

    @Override
    void due(int i) {
        if (fx[i].connected && looped[fx[i].source]) {
            int mapped = mapping[i] != 0 ? 1 : 0;
            saved[i] += fx[i].place < song.rowsOf(fx[i].source) - 1 ? TICK[mapped]
                    : LAST[mapped] + (i == highest ? Load.HIGHEST : 0);
        }
    }

    /**
     * The effects with a handler for each row of a short loop in a player that
     * is linked for these tunes, with bit i for effect i. These are the
     * effects whose short loops save {@link #EACH} cycles or more in a frame.
     * That is the mean of all frames that the model plays: at least 3,000 of
     * each tune, and at least the first pass and one pass of the loop.
     *
     * <p>In such a player, the squares of every effect have the longer start.
     * The result is 0 if the player then saves less than {@link #LEAST}
     * cycles in a frame.
     */
    static int effects(List<TuneFile> tunes) {
        long frames = 0;
        long total = 0;
        long[] saved = new long[4];
        for (TuneFile tune : any(tunes) ? tunes : List.<TuneFile>of()) {
            // null if a row starts a source or selects a cut that the file
            // does not have, or has a reserved target
            Ticked.Song song = Ticked.Song.of(tune);
            if (song == null) {
                continue;
            }
            Loops one = new Loops(tune, song);
            int count = Ticked.frames(tune);
            for (int f = 0; f < count; f++) {
                one.next();
            }
            frames += count;
            total -= one.squares;
            for (int i = 0; i < 4; i++) {
                saved[i] += one.saved[i];
            }
        }
        int effects = 0;
        for (int i = 0; i < 4; i++) {
            if (frames > 0 && saved[i] >= EACH * frames) {
                effects |= 1 << i;
                total += saved[i];
            }
        }
        return total >= LEAST * frames ? effects : 0;
    }

    /** Whether any of these tunes has a short loop. */
    private static boolean any(List<TuneFile> tunes) {
        for (TuneFile tune : tunes) {
            for (int s = 1; s <= tune.sources().size(); s++) {
                if (in(tune, s)) {
                    return true;
                }
            }
        }
        return false;
    }
}
