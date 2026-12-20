package org.ymxr;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The warning of #356: the frames whose ticks leave the play call less
 * than {@link #CALL} of an 8 MHz ST's cycles.
 *
 * <p>A tick of a timer that comes again before the tick ends waits for it,
 * and runs before the program under it. Where the ticks need every cycle of
 * the CPU the play call never ends, and where a handler drops the interrupt
 * level each tick enters inside the one before it, until the supervisor
 * stack overflows. This class plays a subtune on the plain player's model
 * ({@link Ticked.Plain}) and adds, for each tick of a frame, the cycles of
 * the handler it runs, as measured on the ST (performance.md, The cycles
 * of a tick on the ST).
 */
final class Load extends Ticked.Plain {

    /** The cycles of an 8 MHz ST's CPU a second. */
    static final long CPU = 8_021_247;

    /** The most cycles of a play call (requirements.md R4.5). */
    static final int CALL = 6_656;

    /** The cycles of a tick on the ST, with its interrupt's entry, its
     *  {@code rte} and its waits on the bus, as the core is and on the lean
     *  core: of a source of one row and of a square. */
    static final int[] ONE = {140, 104};
    static final int[] SQUARE = {164, 128};

    /** Of a row of one, two and three columns, the last row marked; of a
     *  row of a counted source or under a cut; and of copy from frame. */
    static final int[][] MARKED = {{184, 148}, {248, 212}, {312, 276}};
    static final int[][] COUNTED = {{204, 168}, {268, 232}, {332, 296}};
    static final int[][] COPIED = {{192, 172}, {256, 236}, {320, 300}};

    /** Of a target of a sync at a sync length of 1, and of copy from frame
     *  on one. */
    static final int[] SYNC = {440, 404};
    static final int[] SYNC_COPIED = {300, 280};

    /** The cycles added by each step of the sync length past the first, by
     *  a transformation, by the raster monitor, and by a column read
     *  through an absolute address. */
    static final int STEP = 64;
    static final int MAPPED = 24;
    static final int MONITOR = 40;
    static final int ABSOLUTE = 12;

    private final TuneFile tune;
    private final String[] kinds;
    private final int lean;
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
        monitor = (flags & Sndh.CORE_MONITOR) != 0 ? MONITOR : 0;
        absolute = (flags & Sndh.CORE_PCREL) != 0 ? 0 : ABSOLUTE;
    }

    /** The cycles of the ticks of the next frame. */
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
            cycles += monitor + tick(effect, mapping[i] != 0);
        }
    }

    /** The cycles of a tick of {@code effect}, the raster monitor's left
     *  out. */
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
            return SQUARE[lean];
        }
        int columns = copied ? Link.copyColumns(effect.using)
                : tune.sources().get(effect.source - 1).columns();
        int[][] row = copied ? COPIED
                : effect.crun != 0 || tune.counted().get(effect.source - 1) ? COUNTED : MARKED;
        return row[columns - 1][lean] + absolute * columns + (mapped ? MAPPED : 0);
    }

    /** The rate whose frame is the PAL VBL's, which a program plays a
     *  tune at that rate from (Ticked#VBL_LENGTH). */
    static final int VBL_RATE = 50;

    /**
     * The bar column of {@code tune} (SPEC.md 1.13): for each group of
     * {@link Columns#BAR_ROWS} rows from a row that divides by it, the most
     * cycles of the ticks of a frame of those rows on the core with the row
     * read through the program counter, as a value V that a host draws as
     * 2V lines of 512 cycles: 0 where those frames run no tick, and
     * otherwise 1 and the cycles over 1,024, at most 255. The model plays
     * the frames of {@link Ticked#frames}, a frame of a 50 Hz tune the PAL
     * VBL's, and leaves every value 0 where a row starts a source or selects
     * a cut the file does not have.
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

    /** The cycles of an 8 MHz ST in a frame of {@code length}, in 1 /
     *  65,536 of an MFP cycle. */
    static long cycles(long length) {
        return length * CPU / (65536L * Columns.MFP);
    }

    /** The warning of a subtune on a core of those flags, each frame of
     *  {@code length}, or null where every frame leaves the play call
     *  {@link #CALL} and where a row starts a source or selects a cut the
     *  file does not have. */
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

    /** The warnings of {@code tunes}, the subtunes of a file on a core of
     *  those flags, subtune i at the shortest of the lengths {@code
     *  lengths.get(i)} lists: a line a subtune, {@code tune N: } before it
     *  where there are several subtunes. */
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
