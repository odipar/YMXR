package org.ymxr;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Finds the frames whose ticks do not leave enough time for play, so that a
 * tool can warn about them (#356).
 *
 * <p>If a timer comes again before its tick has ended, the next tick waits,
 * and then runs before the program continues. If the ticks need all cycles of
 * the CPU, a call of play therefore never ends. If a handler lowers the
 * interrupt level, each tick then even starts inside the one before it, until
 * the supervisor stack overflows.
 *
 * <p>The model is the plain player of {@link Ticked.Plain}. For each tick of
 * a frame it adds the cycles of the handler, as measured on the ST
 * (performance.md, The cycles of a tick on the ST). A frame has too little
 * time left if that is less than {@link #CALL} cycles.
 */
final class Load extends Ticked.Plain {

    /** The number of CPU cycles in a second on an 8 MHz ST. */
    static final long CPU = 8_021_247;

    /** The highest number of cycles that a call of play may need
     *  (requirements.md R4.5). */
    static final int CALL = 6_656;

    /** The cycles of a tick on the ST. They include the interrupt entry, the
     *  {@code rte} and the waits for the bus. The first of each pair is for
     *  the normal core, and the second for the lean core. These are for a
     *  source of one row and for a square. A core with deferred starts, the
     *  lookup or a ring has the second figure for a square, because one
     *  handler writes both of its rows there. */
    static final int[] ONE = {140, 104};
    static final int[] SQUARE = {156, 120};
    static final int[] SQUARE_SWITCHED = {164, 128};

    /** A pair for a row of one, two and three columns: for a source with a
     *  marker on its last row, for a counted source or a source with a cut,
     *  and for copy from frame. */
    static final int[][] MARKED = {{184, 148}, {248, 212}, {312, 276}};
    static final int[][] COUNTED = {{204, 168}, {268, 232}, {332, 296}};
    static final int[][] COPIED = {{192, 172}, {256, 236}, {320, 300}};

    /** For a target with sync and a sync length of 1, and for copy from frame
     *  on such a target. */
    static final int[] SYNC = {440, 404};
    static final int[] SYNC_COPIED = {300, 280};

    /** The cycles that a tick of the highest effect of a tune saves on the
     *  normal core. It does not lower the interrupt level, because no other
     *  timer of the tune can interrupt it. A tick of copy from frame ends a
     *  pass, which never lowers the level. */
    static final int HIGHEST = 16;

    /** The effects in the order of the priority of their timers in the
     *  MFP. */
    private static final int[] PRIORITY = {0, 2, 3, 1};

    /** The cycles that are added for each step of the sync length after the
     *  first, for a transformation, for the raster monitor, and for each
     *  column that is read through an absolute address. */
    static final int STEP = 64;
    static final int MAPPED = 24;
    static final int MONITOR = 40;
    static final int ABSOLUTE = 12;

    private final TuneFile tune;
    private final String[] kinds;
    private final int lean;
    private final int[] square;
    private final int highest;
    private final int monitor;
    private final int absolute;
    private final int[] steps = {1, 1, 1};
    private final int[] mapping = new int[4];
    private long cycles;

    private Load(TuneFile tune, Ticked.Song song, long length, int flags) {
        super(song, length);
        this.tune = tune;
        kinds = new String[tune.sources().size() + 1];
        for (int s = 1; s < kinds.length; s++) {
            kinds[s] = Link.kind(tune.sources().get(s - 1), tune.counted().get(s - 1));
        }
        lean = (flags & Sndh.CORE_LEAN) != 0 ? 1 : 0;
        square = (flags & (Sndh.CORE_DEFER | Sndh.CORE_MAP | Sndh.CORE_BUFFERED)) != 0
                ? SQUARE_SWITCHED : SQUARE;
        highest = lean != 0 ? -1 : Arrays.stream(PRIORITY)
                .filter(i -> (tune.effects() >> i & 1) != 0).findFirst().orElse(-1);
        monitor = (flags & Sndh.CORE_MONITOR) != 0 ? MONITOR : 0;
        absolute = (flags & Sndh.CORE_PCREL) != 0 ? 0 : ABSOLUTE;
    }

    /** The cycles of the ticks in the next frame. */
    private long next() {
        cycles = 0;
        if (!ended) {
            for (int v = 0; v < 3; v++) {
                steps[v] = Columns.lengths(tune.effects())
                        ? (song.at(row, Columns.length(tune.effects(), v)) & 15) + 1
                        : Columns.evens(tune.effects())
                                && (song.at(row, 1 + 2 * v) & Columns.EVEN) != 0 ? 2 : 1;
            }
            for (int i = 0; i < 4 && song.mappingAt >= 0; i++) {
                int m = song.at(row, song.mappingAt + i);
                mapping[i] = (m & 0x80) != 0 ? m & 0x7F : mapping[i];
            }
        }
        frame();
        return cycles;
    }

    @Override
    void due(int i) {
        Ticked.Effect effect = fx[i];
        if (effect.connected) {
            cycles += monitor + tick(effect, mapping[i] != 0)
                    - (i == highest && effect.source != song.copy ? HIGHEST : 0);
        }
    }

    /** The cycles of a tick of {@code effect}, without those for the raster
     *  monitor. It is not the highest one. */
    private int tick(Ticked.Effect effect, boolean mapped) {
        boolean copied = effect.source == song.copy;
        if (effect.using >= Columns.SYNC_TARGET) {
            return (copied ? SYNC_COPIED[lean] : SYNC[lean] + 2 * absolute)
                    + STEP * (steps[effect.using - Columns.SYNC_TARGET] - 1);
        }
        String kind = copied ? "" : kinds[effect.source];
        if (!mapped && kind.equals("one")) {
            return ONE[lean];
        }
        if (!mapped && kind.equals("square") && effect.crun == 0) {
            return square[lean];
        }
        int columns = copied ? Link.copyColumns(effect.using)
                : tune.sources().get(effect.source - 1).columns();
        int[][] row = copied ? COPIED
                : effect.crun != 0 || tune.counted().get(effect.source - 1) ? COUNTED : MARKED;
        return row[columns - 1][lean] + absolute * columns + (mapped ? MAPPED : 0);
    }

    /** The rate at which a program plays a tune from the VBL on a PAL
     *  display. Its frame has the length {@link Ticked#VBL_LENGTH}. */
    static final int VBL_RATE = 50;

    /**
     * The bar column of a tune (SPEC.md 1.13), which shows how much time the
     * ticks need. Every group of {@link Columns#BAR_ROWS} rows has one value.
     * It comes from the frame of the group whose ticks need the most cycles,
     * on a core that reads rows through the program counter.
     *
     * <p>The value is 0 if there are no ticks. Otherwise it is 1 plus the
     * cycles divided by 1,024, and at most 255. A host draws a value V as 2V
     * lines of 512 cycles.
     *
     * <p>The model plays at least 3,000 frames, and at least the first pass
     * and one pass of the loop. A frame of a tune at 50 Hz has the length of
     * a PAL VBL. All values are 0 if a row starts a source or selects a cut
     * that the file does not have.
     */
    static byte[] bar(TuneFile tune) {
        int rows = tune.table().rows();
        long[] most = new long[rows];
        Ticked.Song song = Ticked.Song.of(tune);
        if (song != null) {
            long length = tune.frameRate() == VBL_RATE ? Ticked.VBL_LENGTH
                    : Ticked.length(tune.frameRate());
            Load load = new Load(tune, song, length, Sndh.CORE_PCREL);
            for (int f = 0; f < Ticked.frames(tune); f++) {
                int row = load.row;
                boolean ended = load.ended;
                long ticks = load.next();
                if (!ended && row >= 0 && row < rows) {
                    most[row] = Math.max(most[row], ticks);
                }
            }
        }
        byte[] bar = new byte[rows];
        for (int first = 0; first < rows; first += Columns.BAR_ROWS) {
            int end = Math.min(rows, first + Columns.BAR_ROWS);
            long peak = 0;
            for (int r = first; r < end; r++) {
                peak = Math.max(peak, most[r]);
            }
            int value = peak == 0 ? 0 : (int) Math.min(255, 1 + (peak >> Columns.BAR_SHIFT));
            Arrays.fill(bar, first, end, (byte) value);
        }
        return bar;
    }

    /** The number of CPU cycles of an 8 MHz ST in a frame of this length,
     *  which is in units of 1/65,536 MFP cycle. */
    static long cycles(long length) {
        return length * CPU / (65536L * Columns.MFP);
    }

    /** The warning for a subtune on a core with these flags and with frames
     *  of this length. It is null if every frame leaves {@link #CALL} cycles
     *  or more. It is also null if a row starts a source or selects a cut
     *  that the file does not have. */
    static @Nullable String warning(TuneFile tune, long length, int flags) {
        Ticked.Song song = Ticked.Song.of(tune);
        if (song == null) {
            return null;
        }
        Load load = new Load(tune, song, length, flags);
        long frame = cycles(length);
        long most = 0;
        List<Integer> over = new ArrayList<>();
        for (int f = 0; f < Ticked.frames(tune); f++) {
            long ticks = load.next();
            most = Math.max(most, ticks);
            if (ticks + CALL > frame) {
                over.add(f);
            }
        }
        return over.isEmpty() ? null : "the ticks use up to " + (100 * most + frame / 2) / frame
                + "% of the cycles of an 8 MHz ST and leave the play call less than " + CALL
                + " cycles in " + Ticked.listed(over);
    }

    /** The warnings for the subtunes of a file on a core with these flags, a
     *  line for each subtune that needs one. A subtune is tested with the
     *  shortest of its lengths, which are in {@code lengths.get(i)}. If there
     *  are several subtunes, the line begins with {@code tune N: }. */
    static List<String> warnings(List<TuneFile> tunes, List<long[]> lengths, int flags) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < tunes.size(); i++) {
            long shortest = Long.MAX_VALUE;
            for (long length : lengths.get(i)) {
                shortest = Math.min(shortest, length);
            }
            String said = warning(tunes.get(i), shortest, flags);
            if (said != null) {
                out.add((tunes.size() > 1 ? "tune " + (i + 1) + ": " : "") + said);
            }
        }
        return out;
    }
}
