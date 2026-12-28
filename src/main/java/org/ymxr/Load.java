package org.ymxr;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.dtx.Table;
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
     *  source of one row and for a square. They are the same with a
     *  transformation, because the handler has the result. In a player with a
     *  handler for each row of a short loop, a short loop has the cycles of a
     *  square. */
    static final int[] ONE = {140, 104};
    static final int[] SQUARE = {156, 120};

    /** A pair for a row of one, two and three columns: for a source with a
     *  marker on its last row, for a counted source or a source with a cut,
     *  and for copy from frame. AIMED is copy from frame after the frame has
     *  aimed the vector at its faster handler ({@link #aim}). */
    static final int[][] MARKED = {{184, 148}, {248, 212}, {312, 276}};
    static final int[][] COUNTED = {{204, 168}, {268, 232}, {332, 296}};
    static final int[][] COPIED = {{192, 172}, {256, 236}, {320, 300}};
    static final int[][] AIMED = {{140, 104}, {168, 132}, {196, 160}};

    /** For a target with sync and a sync length of 1, and for copy from frame
     *  on such a target. */
    static final int[] SYNC = {440, 404};
    static final int[] SYNC_COPIED = {300, 280};

    /** For a pitch source in a row where the registers stay as they are, and
     *  what is added for each register that the row writes. Its handlers keep
     *  the interrupt level, so the figures are the same for the highest
     *  effect. */
    static final int[] PITCH = {112, 92};
    static final int PITCH_WRITE = 28;

    /** The cycles that a tick of the highest effect of a tune saves on the
     *  normal core. It does not lower the interrupt level, because no other
     *  timer of the tune can interrupt it. A tick of copy from frame on the
     *  counted handler ends a pass, which never lowers the level. */
    static final int HIGHEST = 16;

    /** The effects in the order of the priority of their timers in the
     *  MFP. */
    private static final int[] PRIORITY = {0, 2, 3, 1};

    /** The cycles that are added for each step of the sync length after the
     *  first, for a transformation, for the write of 15 before a tone period
     *  ({@link #raises}), for the raster monitor, and for each column that is
     *  read through an absolute address. */
    static final int STEP = 64;
    static final int MAPPED = 24;
    static final int RAISED = 28;
    static final int MONITOR = 40;
    static final int ABSOLUTE = 12;

    /** The cycles that the raster monitor adds to a tick of copy from frame
     *  on its faster handler, and to one of a pitch source, more than to
     *  another tick. On the normal core a tick of a pitch source then lowers
     *  the interrupt level too, except on the highest effect. */
    static final int AIMED_MONITOR = 12;
    static final int PITCH_MONITOR = 28;

    /** The cycles that are added on a buffered core with deferred starts, for
     *  an effect that does not count its passes and for one that does. They
     *  are for the end of a pass, a source of one row, row 1 of a square, and
     *  copy from frame on its faster handler. The first of two pairs is for
     *  the highest effect, and the second for the others. */
    static final int[][] PASS = {{24, 40}, {24, 48}};
    static final int[][] PASS_ONE = {{32, 48}, {24, 40}};
    static final int[][] PASS_SQUARE = {{0, 20}, {0, 20}};
    static final int[][] PASS_AIMED = {{12, 20}, {12, 20}};

    private final TuneFile tune;
    private final int loops;
    private final String[] kinds;
    /** For each source, whether its second column has more than one value,
     *  without the marker. */
    private final boolean[] varies;
    private final int lean;
    private final int highest;
    private final int monitor;
    private final int absolute;
    private final int[] steps = {1, 1, 1};
    /** The sync lengths before the row of this frame. */
    private int[] before = {1, 1, 1};
    /** For each effect, the kept mapping, that of a start that waits, and the
     *  running one (SPEC.md 1.10.3). */
    private final int[] kept = new int[4];
    private final int[] waiting = new int[4];
    private final int[] mapping = new int[4];
    /** Whether the handler of an effect compares its place with the last row,
     *  as that of a counted source does, and the cut that it had before the
     *  row. */
    private final boolean[] counted = new boolean[4];
    private final int[] cut = new int[4];
    /** Whether the timer of an effect was counting before the row. */
    private final boolean[] was = new boolean[4];
    /** Whether an effect has started since the last frame, and whether its
     *  next tick has the sync length before the row (SPEC.md 5.1). */
    private final boolean[] fresh = new boolean[4];
    private final boolean[] late = new boolean[4];
    /** The effects that the frame still has to test for the faster handler of
     *  copy from frame, and those that run it, a bit for each. */
    private int untested;
    private int aimed;
    /** Whether a buffered core starts a source of one column that plays once
     *  on the counted handler. */
    private final boolean once;
    /** For each effect 1 if it counts its passes and 0 if not, or null on a
     *  core without the count. */
    private final int @Nullable [] passes;
    private long cycles;

    private Load(TuneFile tune, Ticked.Song song, long length, int flags, int loops,
                 Ticked.@Nullable Core core) {
        super(song, length);
        this.tune = tune;
        this.loops = loops;
        kinds = new String[tune.sources().size() + 1];
        varies = new boolean[kinds.length];
        for (int s = 1; s < kinds.length; s++) {
            Table source = tune.sources().get(s - 1);
            kinds[s] = Link.kind(source, tune.counted().get(s - 1));
            varies[s] = varies(source, tune.counted().get(s - 1));
        }
        lean = (flags & Sndh.CORE_LEAN) != 0 ? 1 : 0;
        highest = lean != 0 ? -1 : highest(tune.effects());
        monitor = (flags & Sndh.CORE_MONITOR) != 0 ? MONITOR : 0;
        absolute = (flags & Sndh.CORE_PCREL) != 0 ? 0 : ABSOLUTE;
        once = core != null && core.mapped() && song.cutAt >= 0
                && !Ticked.Following.early(song);
        if (core == null || !core.defers()) {
            passes = null;
        } else {
            int counts = (tune.effects() & Columns.DEFERS) != 0 ? core.defer() : 0;
            passes = new int[] {counts & 1, counts >> 1 & 1, counts >> 2 & 1, counts >> 3 & 1};
        }
    }

    /** The highest effect of a tune with these effects, or -1 without any. */
    static int highest(int effects) {
        return Arrays.stream(PRIORITY).filter(i -> (effects >> i & 1) != 0).findFirst().orElse(-1);
    }

    /** The cycles of the ticks in the next frame. */
    private long next() {
        cycles = 0;
        for (int i = 0; i < 4; i++) {
            was[i] = counting(i);
            cut[i] = fx[i].crun;
        }
        if (!ended) {
            before = steps.clone();
            for (int v = 0; v < 3; v++) {
                steps[v] = Columns.lengths(tune.effects())
                        ? (song.at(row, Columns.length(tune.effects(), v)) & 15) + 1
                        : Columns.evens(tune.effects())
                                && (song.at(row, 1 + 2 * v) & Columns.EVEN) != 0 ? 2 : 1;
            }
        }
        frame();
        return cycles;
    }

    /** Follows the mapping, the handler and the first sync of each effect
     *  over a row (SPEC.md 1.10.2, 1.10.3 and 5.1; 68k/player/cut.S). */
    @Override
    void played(int r) {
        boolean set = false;
        for (int i = 0; i < 4; i++) {
            if ((song.effects & 1 << i) == 0) {
                continue;
            }
            Ticked.Effect effect = fx[i];
            int t = Columns.EFFECT + 4 * i;
            int s = song.at(r, t + 1);
            int k = song.at(r, t + 2);
            int m = song.mappingAt >= 0 ? song.at(r, song.mappingAt + i) : 0;
            int x = song.cutAt >= 0 ? song.at(r, song.cutAt + i) : 0;
            boolean unset = (s & 0x80) == 0;
            if ((m & 0x80) != 0 && s != 0x80) {
                kept[i] = m & 0x7F;
            }
            if (!unset && s != 0x80) {
                if (effect.pending != null) {
                    waiting[i] = kept[i];
                } else {
                    mapping[i] = kept[i];
                    started(i);
                }
            } else if (unset && was[i] && effect.connected) {
                if ((m & 0x80) != 0) {
                    mapping[i] = kept[i];
                }
                if ((x & 0x80) != 0) {
                    recut(i);
                }
            }
            boolean again = (k & 0x80) != 0 && (k & 7) != 0 && ((k & 0x40) != 0 || !was[i]);
            late[i] = !fresh[i] && !again && effect.pending == null;
            fresh[i] = false;
            if ((song.at(r, t) | s | k | m | x) >= 0x80 || song.at(r, t + 3) != 0) {
                set = true;
                aimed &= ~(1 << i);
            }
            set |= effect.pending != null;
        }
        if (song.copy > 0) {
            aim(set);
        }
    }

    @Override
    void switched(int i) {
        mapping[i] = waiting[i];
        started(i);
    }

    /** Selects the handler for a start of effect {@code i}. */
    private void started(int i) {
        Ticked.Effect effect = fx[i];
        fresh[i] = true;
        if (effect.source == song.copy) {
            counted[i] = true;
            return;
        }
        Table source = tune.sources().get(effect.source - 1);
        counted[i] = effect.crun != 0 || tune.counted().get(effect.source - 1)
                || once && mapping[i] == 0 && source.columns() == 1
                        && source.repeat() == source.rows();
    }

    /** Selects the handler of effect {@code i} after a recut. A square stays
     *  in its handler if the cut has both rows, and a source of one row for
     *  every cut, unless a start waits. */
    private void recut(int i) {
        Ticked.Effect effect = fx[i];
        if ((cut[i] | effect.crun) == 0 || effect.source == song.copy) {
            return;
        }
        String kind = kinds[effect.source];
        long[] rows = song.cutRows(effect.crun, song.rowsOf(effect.source));
        counted[i] = counted[i] || effect.pending != null
                || !kind.equals("one") && !(kind.equals("square") && rows[0] == 0 && rows[1] == 1);
    }

    /** Tests one effect for the faster handler of copy from frame, as
     *  ymxr_cxon does (68k/player/copy.S). A frame with {@code set} marks all
     *  effects for the test: a row sets a column of an effect, or a start
     *  waits. */
    private void aim(boolean set) {
        if (set) {
            untested = 0xF;
            return;
        }
        if (untested == 0) {
            return;
        }
        int i = 31 - Integer.numberOfLeadingZeros(untested);
        untested &= ~(1 << i);
        Ticked.Effect effect = fx[i];
        if (effect.source != song.copy || !live(i) || mapping[i] != 0
                || effect.using >= Columns.SYNC_TARGET) {
            return;
        }
        int registers = registers(effect.using);
        if (song.syncs && (registers & 0x3F) != 0) {
            return;
        }
        for (int j = 0; j < 4; j++) {
            if (j != i && (aimed >> j & 1) != 0 && (registers & registers(fx[j].using)) != 0) {
                return;
            }
        }
        aimed |= 1 << i;
    }

    /** The registers of a target below 25, a bit for each (SPEC.md 2.1). */
    private static int registers(int target) {
        if (target < 14) {
            return 1 << target;
        }
        if (target < 20) {
            int voice = (target - 14) % 3;
            return 3 << 2 * voice | (target < 17 ? 0 : 1 << 8 + voice);
        }
        return target == 20 ? 3 << 11 : target == 21 ? 7 << 11 : 1 << 6 | 1 << target - 14;
    }

    @Override
    void due(int i) {
        if (fx[i].connected) {
            cycles += monitor + cost(i);
            late[i] = false;
        }
    }

    /** The cycles of a tick of effect {@code i}, without those for the raster
     *  monitor. */
    private int cost(int i) {
        Ticked.Effect effect = fx[i];
        boolean copied = effect.source == song.copy;
        int saved = i == highest ? HIGHEST : 0;
        if (Pitch.is(effect.using)) {
            int more = monitor == 0 ? 0
                    : PITCH_MONITOR + (lean == 0 ? HIGHEST - saved : 0);
            return PITCH[lean] + PITCH_WRITE * pitchTick(i).size() + more;
        }
        if (effect.using >= Columns.SYNC_TARGET) {
            int voice = effect.using - Columns.SYNC_TARGET;
            return (copied ? SYNC_COPIED[lean] : SYNC[lean] + 2 * absolute - saved)
                    + STEP * ((late[i] ? before : steps)[voice] - 1);
        }
        int columns = copied ? Link.copyColumns(effect.using)
                : tune.sources().get(effect.source - 1).columns();
        if (copied) {
            return (aimed >> i & 1) != 0
                    ? AIMED[columns - 1][lean] + (monitor != 0 ? AIMED_MONITOR : 0) - saved
                            + pass(PASS_AIMED, i)
                    : COPIED[columns - 1][lean] + absolute * columns
                            + (mapping[i] != 0 ? MAPPED : 0) + pass(PASS, i);
        }
        String kind = kinds[effect.source];
        if (kind.equals("one") && !counted[i]) {
            return ONE[lean] - saved + pass(PASS_ONE, i);
        }
        if (kind.equals("square") && !counted[i]
                || (loops & 1 << i) != 0 && Loops.in(tune, effect.source)) {
            return SQUARE[lean] - saved + pass(PASS_SQUARE, i);
        }
        return (counted[i] ? COUNTED : MARKED)[columns - 1][lean] + absolute * columns
                + (mapping[i] != 0 ? MAPPED : 0) + (raises(effect) ? RAISED : 0) - saved
                + pass(PASS, i);
    }

    /** Whether each tick of an effect first writes 15 to the coarse register
     *  of its voice. That is so on a target of a tone or a voice, for a source
     *  whose coarse column has more than one value (SPEC.md 5.1). */
    private boolean raises(Ticked.Effect effect) {
        return effect.using >= 14 && effect.using < 20 && varies[effect.source];
    }

    /** Whether the second column of a source has more than one value, without
     *  the marker of a source that is not counted. */
    private static boolean varies(Table source, boolean counted) {
        if (source.columns() < 2) {
            return false;
        }
        byte[] column = source.column(1);
        int bits = counted ? 0xFF : 0x7F;
        for (byte one : column) {
            if (((one ^ column[0]) & bits) != 0) {
                return true;
            }
        }
        return false;
    }

    /** The cycles that a tick of effect {@code i} needs more if it ends a
     *  pass, on a buffered core with deferred starts. */
    private int pass(int[][] more, int i) {
        return passes == null || !last(i) ? 0 : more[i == highest ? 0 : 1][passes[i]];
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
     * that the file does not have, or has a reserved target.
     */
    static byte[] bar(TuneFile tune) {
        int rows = tune.table().rows();
        long[] most = new long[rows];
        Ticked.Song song = Ticked.Song.of(tune);
        if (song != null) {
            long length = tune.frameRate() == VBL_RATE ? Ticked.VBL_LENGTH
                    : Ticked.length(tune.frameRate());
            Load load = new Load(tune, song, length, Sndh.CORE_PCREL, 0, null);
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
     *  of this length. The effects in {@code loops} have a handler for each
     *  row of a short loop. {@code core} has the features of a buffered core,
     *  and is null for another one. The result is null if every frame leaves
     *  {@link #CALL} cycles or more. It is also null if a row starts a source
     *  or selects a cut that the file does not have, or has a reserved
     *  target. */
    static @Nullable String warning(TuneFile tune, long length, int flags, int loops,
                                    Ticked.@Nullable Core core) {
        Ticked.Song song = Ticked.Song.of(tune);
        if (song == null) {
            return null;
        }
        long frame = cycles(length);
        if (CALL > frame) {
            return "a frame has " + frame + " cycles on an 8 MHz ST, and a play call can need "
                    + CALL;
        }
        Load load = new Load(tune, song, length, flags, loops, core);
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

    /** The warnings for the subtunes of a file on a core with these flags and
     *  short loops, a line for each subtune that needs one. A subtune is
     *  tested with the shortest of its lengths, which are in
     *  {@code lengths.get(i)}. If there are several subtunes, the line begins
     *  with {@code tune N: }. */
    static List<String> warnings(List<TuneFile> tunes, List<long[]> lengths, int flags,
                                 int loops, Ticked.@Nullable Core core) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < tunes.size(); i++) {
            long shortest = Long.MAX_VALUE;
            for (long length : lengths.get(i)) {
                shortest = Math.min(shortest, length);
            }
            String said = warning(tunes.get(i), shortest, flags, loops, core);
            if (said != null) {
                out.add((tunes.size() > 1 ? "tune " + (i + 1) + ": " : "") + said);
            }
        }
        return out;
    }
}
