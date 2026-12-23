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

    /** The cycles that a tick saves, without and with a transformation
     *  (performance.md, Short loops). */
    static final int TICK = 24;
    static final int MAPPED = 48;

    /** The cycles that a start or a remap adds, and those for each row. They
     *  are about those of the start of one source over another, which adds the
     *  most (performance.md, Short loops). */
    static final int START = 300;
    static final int ROW = 64;

    /** The cycles that the short loops of a player must save in a frame, and
     *  those of each effect. An effect with them has about 100 to 450 bytes
     *  more, and the player about 500 bytes for all effects. */
    static final int LEAST = 100;
    static final int EACH = 25;

    private final boolean[] looped;
    private final boolean[] square;
    private final int[] running = new int[4];
    private final int[] mapping = new int[4];
    private final long[] saved = new long[4];
    private long squares;

    private Loops(TuneFile tune, Ticked.Song song) {
        super(song, tune.frameRate() == Load.VBL_RATE ? Ticked.VBL_LENGTH
                : Ticked.length(tune.frameRate()));
        looped = new boolean[song.sources.length];
        square = new boolean[song.sources.length];
        for (int s = 1; s <= tune.sources().size(); s++) {
            looped[s] = in(tune, s);
            square[s] = Link.kind(tune.sources().get(s - 1), tune.counted().get(s - 1))
                    .equals("square");
        }
    }

    /** Whether source {@code s} is a short loop. */
    static boolean in(TuneFile tune, int s) {
        if (s < 1 || s > tune.sources().size() || tune.counted().get(s - 1)
                || Columns.cuts(tune.effects())) {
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
            int m = song.mappingAt >= 0 ? song.at(row, song.mappingAt + i) : 0;
            if (s == 0x80) {
                // a stop, which ignores its mapping column
                running[i] = 0;
                continue;
            }
            if ((m & 0x80) != 0) {
                mapping[i] = m & 0x7F;
            }
            if ((s & 0x80) != 0) {
                running[i] = s & 0x7F;
            }
            if (((s | m) & 0x80) != 0) {
                long cost = START + ROW * song.rowsOf(running[i]);
                if (looped[running[i]]) {
                    saved[i] -= cost;
                } else if (square[running[i]]) {
                    squares += cost;
                }
            }
        }
        frame();
    }

    @Override
    void due(int i) {
        if (fx[i].connected && looped[fx[i].source]) {
            saved[i] += mapping[i] != 0 ? MAPPED : TICK;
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
            // does not have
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
