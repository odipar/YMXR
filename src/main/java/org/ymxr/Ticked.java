package org.ymxr;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import org.dtx.Table;
import org.jspecify.annotations.Nullable;

/**
 * Finds the frames in which a buffered core is wrong about a timer, so that a
 * tool can warn about them (#473, decision 17).
 *
 * <p>A buffered core prepares a frame before it is played. If the code of the
 * frame depends on whether a timer runs, it cannot read the timer, because
 * that only shows the state now. It reads a model instead, which calculates
 * when a source that plays once will stop its timer (buffered.md). The model
 * follows a source from its start, and again from every row that changes the
 * timer.
 *
 * <p>This program plays a subtune twice without a 68000, frame by frame:
 *
 * <ul>
 * <li>The plain player has the timers as SPEC.md 4 and 5.1 define them, tick
 *     by tick, with the MFP model of the rig. The calls of play are L MFP
 *     cycles apart. A tick at the same time as a call comes after it.
 * <li>The buffered player has the record of each effect, as advance of the
 *     core calculates it. The routines of the core have their names in the
 *     comments below.
 * </ul>
 *
 * <p>A read counts in the same way as in the -ticked check of the rig. For
 * each effect whose timer the tune has claimed, it is the first access of a
 * frame's code to the prescaler select, if that access is a read. It is wrong
 * if one of the two players has a running timer and the other does not.
 *
 * <p>One read is not counted. When a row changes the cut of a source that was
 * just started, the core can postpone the decision until play, which looks at
 * the real timer (buffer.S, ymxr_bxhead). The next access of the frame is
 * then its first.
 *
 * <p>The run has at least 3,000 frames, and at least the first pass and one
 * pass of the loop. A tool that writes a file with a buffered core prints a
 * warning for each subtune with wrong reads. The file is the same as without
 * the warning (tools.md 7.2, 12.5, 13.1).
 */
final class Ticked {

    /** The least number of frames of a run, as in the rig. */
    static final int FRAMES = 3000;

    /** How many frames a warning lists. After these it only has the number of
     *  the others. */
    static final int LISTED = 5;

    /** The time between two VBLs of a PAL display, in units of 1/65,536 MFP
     *  cycle: 49,100 and 15,729/65,536 cycles (BINARIES.md 4.11). */
    static final long VBL_LENGTH = 49100L * 65536 + 15729;

    /** The default length of a frame at this rate, L0, in units of 1/65,536
     *  MFP cycle: 2,457,600 cycles divided by the rate, rounded down. */
    static long length(int rate) {
        return (long) Columns.MFP * 65536 / rate;
    }

    /** The letter of the timer of each effect. */
    static final String[] TIMER = {"A", "D", "B", "C"};

    /** The features of the core that matter here: the lookup ({@code
     *  mapped}), the deferred start ({@code defers}), and for each effect, as
     *  bit i of a mask, whether the core has its code for mappings, cuts and
     *  deferred starts, and the test of the timer in a row that sets a count
     *  and a prescaler ({@code rate}, the blocks ratesync0 to ratesync3 of
     *  doc/LINKER.md). */
    record Core(boolean mapped, boolean defers, int map, int cut, int defer, int rate) {

        /** A complete core, with the code of every effect. */
        static Core carried(boolean mapped, boolean defers) {
            return new Core(mapped, defers, 0xF, 0xF, 0xF, 0xF);
        }

        /** The core that is linked for these tunes, with only the code that
         *  they need ({@link Link#blocks}). */
        static Core linked(boolean mapped, boolean defers, List<TuneFile> tunes) {
            int map = 0;
            int cut = 0;
            int defer = 0;
            for (TuneFile tune : tunes) {
                for (int i = 0; i < 4; i++) {
                    if ((tune.effects() & 1 << i) == 0) {
                        continue;
                    }
                    if (Link.cuts(tune, i)) {
                        cut |= 1 << i;
                        map |= 1 << i;
                    }
                    if (Columns.maps(tune.effects()) && sets(tune.table(), tune.mapping(i), 0)) {
                        map |= 1 << i;
                    }
                    if ((tune.effects() & Columns.DEFERS) != 0
                            && sets(tune.table(), Columns.EFFECT + 4 * i + 2, Columns.DEFERRED)) {
                        defer |= 1 << i;
                    }
                }
            }
            int rate = 0;
            Set<String> blocks = Link.blocks(tunes, 0, true);
            for (int i = 0; i < 4; i++) {
                if (blocks.contains("ratesync" + i)) {
                    rate |= 1 << i;
                }
            }
            return new Core(mapped, defers, map, cut, defer, rate);
        }
    }

    /** Whether a row sets column {@code c} and has all of these bits in it. */
    private static boolean sets(Table table, int c, int bits) {
        if (c < 0 || c >= table.columns()) {
            return false;
        }
        for (byte b : table.column(c)) {
            if ((b & 0x80) != 0 && (b & bits) == bits) {
                return true;
            }
        }
        return false;
    }

    /** A wrong read: the frame, from 0, and the effect. */
    record Read(int frame, int effect) {
    }

    /** The result of a run: the number of reads, and the wrong ones. */
    record Run(int reads, List<Read> otherwise) {
    }

    private Ticked() {
    }

    /** The number of frames to run for a tune: at least {@link #FRAMES}, and
     *  at least the first pass and one pass of the loop. */
    static int frames(TuneFile tune) {
        Table table = tune.table();
        long pass = 2L * table.rows() - table.repeat();
        return (int) Math.min(Integer.MAX_VALUE, Math.max(FRAMES, pass));
    }

    /**
     * Runs the first frames of a tune on this core. {@code length} is the
     * length of a frame in units of 1/65,536 MFP cycle. The result is null if
     * a row starts a source or selects a cut that the file does not have, or
     * has a reserved target (SPEC.md 2.1).
     */
    static @Nullable Run run(TuneFile tune, long length, Core core, int frames) {
        Song song = Song.of(tune);
        if (song == null) {
            return null;
        }
        Plain plain = new Plain(song, length);
        Following model = new Following(song, length, core, plain);
        List<Read> out = new ArrayList<>();
        int reads = 0;
        for (int f = 0; f < frames; f++) {
            int row = -1;
            if (!(f >= song.rows && song.rows == song.repeat)) {
                row = f < song.rows ? f
                        : song.repeat + (f - song.rows) % (song.rows - song.repeat);
            }
            model.frame(f, row, plain.switches);
            for (int e = 0; e < 4; e++) {
                int first = model.first[e];
                if (!plain.claimed(e) || first < 0) {
                    continue;
                }
                reads++;
                if (((first & 7) != 0) != (plain.timers.mode[e] != 0)) {
                    out.add(new Read(f, e));
                }
            }
            plain.frame();
        }
        return new Run(reads, out);
    }

    /** A write of a pitch source in a frame. {@code time} is the number of
     *  MFP cycles from the call of play to the tick with the write, and 0 for
     *  a write of the call. */
    record PitchWrite(int frame, double time, int effect, int register, int value) {
    }

    /** The writes of the pitch sources in the first frames of a tune, in their
     *  order. {@code length} is the length of a frame in units of 1/65,536
     *  MFP cycle. The result is null for a tune that the model cannot play
     *  ({@link #run}). */
    static @Nullable List<PitchWrite> pitchWrites(TuneFile tune, long length, int frames) {
        Song song = Song.of(tune);
        if (song == null) {
            return null;
        }
        List<PitchWrite> out = new ArrayList<>();
        int[] frame = {0};
        Plain player = new Plain(song, length) {
            @Override
            void wrote(int i, PitchByte one) {
                out.add(new PitchWrite(frame[0], timers.now, i, one.register(), one.value()));
            }
        };
        for (; frame[0] < frames; frame[0]++) {
            player.frame();
        }
        return out;
    }

    /** The text of the warning for these reads, or null without any. It has
     *  each timer with wrong reads and their frames. */
    static @Nullable String warning(List<Read> reads) {
        if (reads.isEmpty()) {
            return null;
        }
        List<String> timers = new ArrayList<>();
        for (int e = 0; e < 4; e++) {
            List<Integer> frames = new ArrayList<>();
            for (Read read : reads) {
                if (read.effect() == e && (frames.isEmpty()
                        || frames.get(frames.size() - 1) != read.frame())) {
                    frames.add(read.frame());
                }
            }
            if (frames.isEmpty()) {
                continue;
            }
            timers.add("Timer " + TIMER[e] + " in " + listed(frames));
        }
        return "the buffered core's model of the ticks answers reads of a select otherwise"
                + " than the timer: " + String.join("; ", timers);
    }

    /** {@code frame F} or {@code frames F1, F2 and F3}. It has the first
     *  {@link #LISTED}, and then {@code and N more}. */
    static String listed(List<Integer> frames) {
        if (frames.size() == 1) {
            return "frame " + frames.get(0);
        }
        StringBuilder out = new StringBuilder("frames ");
        int shown = Math.min(frames.size(), LISTED);
        for (int i = 0; i < shown; i++) {
            if (i > 0) {
                out.append(i == shown - 1 && shown == frames.size() ? " and " : ", ");
            }
            out.append(frames.get(i));
        }
        if (shown < frames.size()) {
            out.append(" and ").append(frames.size() - shown).append(" more");
        }
        return out.toString();
    }

    /**
     * The warnings for these subtunes, whose claims are already filled in, on
     * a buffered core. {@code lengths.get(i)} has the lengths that a frame of
     * subtune i can have. There is a line for each subtune with a wrong read
     * at any of these. If there are several subtunes, the line begins with
     * {@code tune N: }.
     */
    static List<String> warnings(List<TuneFile> tunes, List<long[]> lengths, Core core) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < tunes.size(); i++) {
            TuneFile tune = tunes.get(i);
            List<Read> all = new ArrayList<>();
            for (long length : lengths.get(i)) {
                Run run = run(tune, length, core, frames(tune));
                if (run != null) {
                    all.addAll(run.otherwise());
                }
            }
            all.sort((a, b) -> a.frame() != b.frame() ? Integer.compare(a.frame(), b.frame())
                    : Integer.compare(a.effect(), b.effect()));
            String said = warning(all);
            if (said != null) {
                out.add((tunes.size() > 1 ? "tune " + (i + 1) + ": " : "") + said);
            }
        }
        return out;
    }

    /**
     * The warnings for an SNDH file, or for a program with that file in it if
     * {@code prg} is not null: those of the load ({@link Load}), and with a
     * buffered core those of the ticks. There are none if a subtune cannot be
     * read.
     *
     * <p>The length of a frame depends on the clock (BINARIES.md 4.11). In an
     * SNDH file it is L0 for the rate. A program sets it: to that of the VBL
     * or of the frame timer, or both are tried if the display selects the
     * clock. With different rates it is that of the frame timer of each
     * subtune (4.15).
     */
    static List<String> warnings(byte[] sndh, byte @Nullable [] prg) {
        int at = Sndh.coreAt(sndh, Sndh.even(Tune.getWord(sndh, 2) + 2));
        int flags = Tune.getWord(sndh, at + Sndh.CORE_FLAGS_AT);
        List<TuneFile> tunes = new ArrayList<>();
        List<long[]> lengths = new ArrayList<>();
        Core core = null;
        int loops = 0;
        try {
            int table = at + Tune.getLong(sndh, at + Sndh.CORE_TABLE_AT);
            for (int i = 0; i < Tune.getWord(sndh, table); i++) {
                TuneFile tune = Bound.read(sndh,
                        (long) at + Tune.getLong(sndh, table + 2 + 4 * i));
                tunes.add(tune);
                lengths.add(lengths(tune.frameRate(), prg));
            }
            // with deferred starts the ring has rows, and play reads the timers
            if ((flags & Sndh.CORE_BUFFERED) != 0 && (flags & Sndh.CORE_DEFER) == 0) {
                core = core(sndh, at, flags, tunes);
            }
            loops = loops(sndh, at, flags, tunes);
        } catch (IllegalArgumentException | IllegalStateException
                | IndexOutOfBoundsException unread) {
            return List.of();
        }
        List<String> out = new ArrayList<>(Load.warnings(tunes, lengths, flags, loops, core));
        if (core != null) {
            out.addAll(warnings(tunes, lengths, core));
        }
        return out;
    }

    /** The features of the core at {@code at} in the file. The flags mark the
     *  kind of the core. If its bytes after the descriptor are those of the
     *  complete core of that kind, it is that one, and otherwise it was linked
     *  for these tunes. */
    static Core core(byte[] sndh, int at, int flags, List<TuneFile> tunes) {
        boolean mapped = (flags & Sndh.CORE_MAP) != 0;
        boolean defers = (flags & Sndh.CORE_DEFER) != 0;
        return has(sndh, at, Binaries.carried(binary(flags).name()))
                ? Core.carried(mapped, defers) : Core.linked(mapped, defers, tunes);
    }

    /** The effects with a handler for each row of a short loop in the core at
     *  {@code at} in the file ({@link Loops#effects}). It is 0 if the core is
     *  not the one that the linker makes with these handlers for the tunes. */
    static int loops(byte[] sndh, int at, int flags, List<TuneFile> tunes) {
        Binaries.Binary binary = binary(flags);
        Pieces table = Pieces.carried(binary);
        int loops = Link.loops(table) ? Loops.effects(tunes) : 0;
        return loops != 0 && has(sndh, at, Link.link(Binaries.carried(binary.name()), table,
                Link.blocks(tunes, loops, false))) ? loops : 0;
    }

    /** The complete core with these flags. */
    private static Binaries.Binary binary(int flags) {
        return Binaries.binary((flags & Sndh.CORE_MONITOR) != 0,
                (flags & Sndh.CORE_LEAN) != 0, (flags & Sndh.CORE_PCREL) != 0,
                (flags & Sndh.CORE_DEFER) != 0, (flags & Sndh.CORE_MAP) != 0,
                (flags & Sndh.CORE_CALLBACKS) != 0, (flags & Sndh.CORE_BUFFERED) != 0);
    }

    /** Whether the core at {@code at} in the file is this one. The descriptor
     *  is not compared, because the SNDH writer fills in some of its
     *  fields. */
    private static boolean has(byte[] sndh, int at, byte[] core) {
        int from = Sndh.CORE_PAGES_AT + 4;
        int begins = Front.core(sndh, at);
        return begins + core.length <= sndh.length
                && Arrays.equals(sndh, begins + from, begins + core.length, core, from,
                        core.length);
    }

    /** The lengths that a frame of a subtune at this rate can have, in a
     *  program, or in an SNDH file if {@code prg} is null. */
    private static long[] lengths(int rate, byte @Nullable [] prg) {
        if (prg == null
                || Tune.getWord(prg, Prg.HEADER + Prg.STUB_VERSION_AT) != Prg.STUB_VERSION) {
            return new long[] {length(rate)};
        }
        int flags = Tune.getWord(prg, Prg.HEADER + Prg.STUB_FLAGS_AT);
        long timer = Prg.length(Prg.timer(rate), rate) * 65536L;
        if ((flags & Prg.FLAG_VBL) != 0) {
            return new long[] {VBL_LENGTH};
        }
        if ((flags & Prg.FLAG_PAL) != 0) {
            return new long[] {VBL_LENGTH, timer};
        }
        return new long[] {timer};
    }

    /** Prints the warnings on standard error, each after the name of the tool
     *  and {@code warning: }, as YMXS does (tools.md 7.2). */
    static void print(String tool, List<String> warnings) {
        for (String one : warnings) {
            System.err.println(tool + ": warning: " + one);
        }
    }

    // ------------------------------------------------------------ the tune

    /** The column of the marker for each target (SPEC.md 2.1), as the model
     *  of the rig reads it. */
    private static final int[] MARKER = {0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                                         1, 1, 1, 1, 1, 1, 1, 2, 0, 0, 0, 1, 1, 1};

    /** The column of the marker for target {@code t}. It is 0 for a pitch
     *  target, and for a number that is not a target. */
    private static int marker(int t) {
        return t < MARKER.length ? MARKER[t] : 0;
    }

    private static final int EFFECT = Columns.EFFECT;

    /** A source: the number of rows, the repeat row, and the columns, which
     *  are null for copy from frame. */
    record Source(int rows, int repeat, byte @Nullable [][] columns, boolean counted) {
    }

    /** A tune in the form that is used here. Sources and cuts have numbers
     *  from 1, and {@code copy} is the number of copy from frame, or -1. */
    static final class Song {
        final byte[][] columns;
        final int rows;
        final int repeat;
        final int effects;
        final boolean syncs;
        final int mappingAt;
        final int cutAt;
        final Source[] sources;
        final long[][] cuts;
        final int copy;
        final Claims claims;
        /** What the model needs of a tune with pitch sources: the first pitch
         *  column, or -1 without these columns, the pitch block, and the
         *  periods of its two scales. {@code pitchCuts} is true in version 18,
         *  where a pitch source plays under the cut of its effect (SPEC.md
         *  1.11.1). */
        final int pitchAt;
        final boolean pitchCuts;
        final Pitch pitch;
        final int[][] periods = new int[2][];

        private Song(TuneFile tune) {
            Table table = tune.table();
            columns = new byte[table.columns()][];
            for (int c = 0; c < columns.length; c++) {
                columns[c] = table.column(c);
            }
            rows = table.rows();
            repeat = table.repeat();
            effects = tune.effects() & 0xFF;
            syncs = Columns.syncs(tune.effects());
            mappingAt = tune.mapping(0);
            cutAt = tune.cut(0);
            int tables = tune.sources().size();
            copy = tune.copies() ? tables + 1 : -1;
            sources = new Source[tables + 1 + (copy > 0 ? 1 : 0)];
            for (int s = 1; s <= tables; s++) {
                Table one = tune.sources().get(s - 1);
                byte[][] those = new byte[one.columns()][];
                for (int c = 0; c < those.length; c++) {
                    those[c] = one.column(c);
                }
                sources[s] = new Source(one.rows(), one.repeat(), those,
                        tune.counted().get(s - 1));
            }
            if (copy > 0) {
                sources[copy] = new Source(1, 0, null, false);
            }
            cuts = new long[tune.cuts().size()][];
            for (int k = 0; k < cuts.length; k++) {
                cuts[k] = new long[] {tune.cuts().get(k).first(), tune.cuts().get(k).last()};
            }
            claims = tune.claims();
            pitchAt = Columns.pitch(tune.effects());
            pitchCuts = Columns.pitchCuts(tune.effects());
            pitch = tune.pitch();
            for (int i = 0; i < periods.length && pitchAt >= 0; i++) {
                periods[i] = pitch.scales().get(i).periods();
            }
        }

        /** The tune, or null if a row starts a source or selects a cut that
         *  the file does not have, or has a reserved target. */
        static @Nullable Song of(TuneFile tune) {
            Song song = new Song(tune);
            for (int r = 0; r < song.rows; r++) {
                for (int e = 0; e < 4; e++) {
                    int t = song.at(r, EFFECT + 4 * e);
                    if ((t & 0x80) != 0 && song.reserved(t & 0x7F)) {
                        return null;
                    }
                    int s = song.at(r, EFFECT + 4 * e + 1);
                    if ((s & 0x80) != 0 && (s & 0x7F) >= song.sources.length) {
                        return null;
                    }
                    int x = song.cutAt >= 0 ? song.at(r, song.cutAt + e) : 0;
                    if ((x & 0x80) != 0 && (x & 0x7F) > song.cuts.length) {
                        return null;
                    }
                }
            }
            return song;
        }

        /** Whether a target is one that this version leaves to a later one. A
         *  pitch target is reserved in a file without the pitch columns. */
        private boolean reserved(int target) {
            return target >= MARKER.length && (pitchAt < 0 || !Pitch.is(target));
        }

        /** The value of column {@code c} in row {@code r}. */
        int at(int r, int c) {
            return columns[c][r] & 0xFF;
        }

        int rowsOf(int s) {
            Source source = sources[s];
            return source == null ? 1 : source.rows();
        }

        boolean playsOnce(int s) {
            Source source = sources[s];
            return source != null && source.repeat() == source.rows();
        }

        /** The first and the last row of cut {@code c}, for a source of
         *  {@code r} rows. */
        long[] cutRows(int c, int r) {
            return c == 0 ? new long[] {0, r - 1} : cuts[c - 1];
        }

        /** The effects whose timers the tune has after init (SPEC.md 3.6). */
        int owned() {
            int explicit = 0;
            for (Claims.Entry entry : claims.entries()) {
                explicit |= 1 << entry.effect();
            }
            return claims.init() | (effects & 0x0F & ~explicit);
        }
    }

    // ------------------------------------------------------------ the plain player

    private static final int[] PRESCALER = Columns.PRESCALER;

    /** {@code x} divided by {@code y}, rounded down, exactly as Python's
     *  operator {@code //} does it for floats. The model of the rig uses that
     *  operator. */
    static double floorDiv(double x, double y) {
        double mod = x % y;
        double div = (x - mod) / y;
        if (mod != 0 && (y < 0) != (mod < 0)) {
            div -= 1.0;
        }
        if (div != 0) {
            double floor = Math.floor(div);
            if (div - floor > 0.5) {
                floor += 1.0;
            }
            return floor;
        }
        return Math.copySign(0.0, x / y);
    }

    /** The rig's model of the four timers of the MFP, one for each effect:
     *  the control value, the count, a count that was written while the timer
     *  runs, or -1, and the cycles from the current call of play to the next
     *  tick. */
    private static final class Timers {
        final int[] mode = new int[4];
        final int[] count = {256, 256, 256, 256};
        final int[] pending = {-1, -1, -1, -1};
        final double[] phase = new double[4];
        final int[] left = {-1, -1, -1, -1};
        double now;

        void control(int i, int value) {
            int was = mode[i];
            if (was != 0 && value == 0) {
                left[i] = counter(i);
            }
            if (value != 0 && was != 0 && value != was) {
                phase[i] = now + (phase[i] - now) * PRESCALER[value & 7] / PRESCALER[was & 7];
            }
            mode[i] = value;
            if (value != 0 && was == 0) {
                int from = left[i] >= 0 ? left[i] : count[i];
                phase[i] = now + (double) (PRESCALER[value & 7] * from);
                left[i] = -1;
            }
        }

        void data(int i, int value) {
            if (mode[i] == 0) {
                count[i] = value != 0 ? value : 256;
                pending[i] = -1;
                left[i] = -1;
            } else {
                pending[i] = value != 0 ? value : 256;
            }
        }

        int counter(int i) {
            if (mode[i] != 0) {
                int prescaler = PRESCALER[mode[i] & 7];
                double up = -floorDiv(-(phase[i] - now), prescaler);
                return (int) Math.max(1, (long) up);
            }
            return left[i] >= 0 ? left[i] : count[i];
        }

        double period(int i) {
            return (double) (PRESCALER[mode[i] & 7] * count[i]);
        }
    }

    /** A deferred start in the plain player that has not happened yet. */
    private record Pending(int source, int using, boolean reset, boolean timer, int select,
                           int count, int cut, PitchNote plays) {
    }

    /** An entry of the scale and the number of a detune. */
    record PitchNote(int note, int detune) {
    }

    /** An effect of the plain player (SPEC.md 4). */
    static final class Effect {
        int target;
        int using;
        int source;
        boolean connected;
        long place;
        int cut;
        int crun;
        @Nullable Pending pending;
        int count;
        /** The kept note and detune (SPEC.md 1.14), and those of the source that
         *  runs. These are others while a start waits for its switch. */
        PitchNote kept = new PitchNote(0, 0);
        PitchNote plays = kept;
        /** Whether the next tick of a pitch source writes the complete period
         *  ({@link Plain#pitchTick}). */
        boolean whole;
    }

    /** A write of a pitch source: the register and the value. */
    record PitchByte(int register, int value) {
    }

    /** A row of a pitch source: its level, the period of this level with the
     *  note and the detune of the source, and for the buzzer the shape. */
    private record PitchRow(int level, int period, int shape) {
    }

    /** A switch: the tick in which a deferred start happens. It has the
     *  effect, the time of the tick in cycles after the call of play, and the
     *  row for the next tick. */
    private record Switch(int effect, double now, long place) {
    }

    /** The plain player of a tune. It plays one frame at a time: the call of
     *  play, and then the ticks before the next call. */
    static class Plain {
        final Song song;
        final double clocks;
        final Timers timers = new Timers();
        final Effect[] fx = new Effect[4];
        int owned;
        int row;
        boolean ended;
        List<Switch> switches = new ArrayList<>();

        Plain(Song song, long length) {
            this.song = song;
            this.clocks = length / 65536.0;
            for (int i = 0; i < 4; i++) {
                fx[i] = new Effect();
            }
            owned = song.owned();
        }

        boolean claimed(int i) {
            return (owned & 1 << i) != 0;
        }

        boolean live(int i) {
            return (song.effects & 1 << i) != 0 && claimed(i) && timers.mode[i] != 0;
        }

        boolean counting(int i) {
            return claimed(i) && (timers.mode[i] & 7) != 0;
        }

        void stop(int i) {
            timers.control(i, 0);
        }

        long[] rowsOf(int crun, int r) {
            return song.cutRows(crun, r);
        }

        /** Whether row {@code r} has a start for effect {@code i} that waits for
         *  its switch, because it is deferred and the timer runs with a source
         *  (SPEC.md 4.8). */
        private boolean defers(int i, int r) {
            int k = song.at(r, EFFECT + 4 * i + 2);
            return song.at(r, EFFECT + 4 * i + 1) > 0x80 && (k & 0x80) != 0 && (k & 0x08) != 0
                    && fx[i].connected && counting(i);
        }

        void step(int i, int r) {
            Effect fx = this.fx[i];
            int t = EFFECT + 4 * i;
            int tc = song.at(r, t);
            int s = song.at(r, t + 1);
            int k = song.at(r, t + 2);
            int n = song.at(r, t + 3);
            int x = song.cutAt >= 0 ? song.at(r, song.cutAt + i) : 0;
            boolean counted = counting(i);
            if ((k & 0x80) != 0 && (k & 0x40) != 0 && (k & 0x08) == 0) {
                stop(i);
            }
            if ((tc & 0x80) != 0) {
                fx.target = tc & 0x7F;
            }
            if ((x & 0x80) != 0 && ((s & 0x80) == 0 || (s & 0x7F) != 0)) {
                fx.cut = x & 0x7F;
            }
            if ((s & 0x80) != 0) {
                int source = s & 0x7F;
                if (source == 0) {
                    fx.pending = null;
                    stop(i);
                } else if (defers(i, r)) {
                    int count = n != 0 || (k & 0x10) != 0 ? n : fx.count;
                    fx.count = count;
                    fx.pending = new Pending(source, fx.target, (k & 0x20) != 0,
                            (k & 0x40) != 0, k & 7, count, fx.cut, fx.kept);
                    return;
                } else {
                    fx.pending = null;
                    int rr = song.rowsOf(source);
                    // In version 17 a pitch source plays every row (SPEC.md
                    // 1.11.1).
                    fx.crun = Pitch.is(fx.target) && !song.pitchCuts ? 0 : fx.cut;
                    long[] fl = rowsOf(fx.crun, rr);
                    if ((k & 0x80) != 0 && (k & 0x20) != 0) {
                        fx.place = fl[0];
                    } else {
                        fx.place = fx.place % rr;
                        if (!(fl[0] <= fx.place && fx.place <= fl[1])) {
                            fx.place = fl[0];
                        }
                    }
                    fx.source = source;
                    fx.using = fx.target;
                    fx.connected = true;
                    fx.plays = fx.kept;
                    fx.whole = false;
                    pitchFrame(i);
                }
            } else if ((x & 0x80) != 0 && counted && fx.connected && fx.source != 0
                    && !Pitch.is(fx.using)) {
                // that of a pitch source comes with the note (pitchCut)
                fx.crun = fx.cut;
                long[] fl = rowsOf(fx.crun, song.rowsOf(fx.source));
                if (!(fl[0] <= fx.place && fx.place <= fl[1])) {
                    fx.place = fl[0];
                }
            }
            if ((k & 0x80) != 0) {
                if ((k & 0x40) != 0) {
                    int c = n != 0 || (k & 0x10) != 0 ? n : fx.count;
                    timers.data(i, c);
                    fx.count = c;
                } else if (n != 0 || (k & 0x10) != 0) {
                    timers.data(i, n);
                    fx.count = n;
                } else if (timers.mode[i] == 0) {
                    // a stopped timer gets the kept count again
                    timers.data(i, fx.count);
                }
                timers.control(i, k & 7);
                if ((k & 0x20) != 0 && ((s & 0x80) == 0 || s == 0x80) && fx.connected
                        && fx.source != 0) {
                    fx.place = rowsOf(fx.crun, song.rowsOf(fx.source))[0];
                    if (counting(i)) {
                        fx.whole = false;
                        pitchFrame(i);
                    }
                }
            } else if (n != 0) {
                timers.data(i, n);
                fx.count = n;
            }
        }

        /** Called just before a tick of effect {@code i}, for {@link Load}. */
        void due(int i) {
        }

        /** Called when the steps of row {@code r} are done, before the ticks
         *  of the frame, for {@link Load}. */
        void played(int r) {
        }

        /** Called when a tick of effect {@code i} has made its deferred
         *  start, for {@link Load}. */
        void switched(int i) {
        }

        /** Called for each write of a pitch source on effect {@code i}, for
         *  {@link #pitchWrites}. */
        void wrote(int i, PitchByte one) {
        }

        /** Keeps the note and the detune that row {@code r} sets for effect
         *  {@code i}. If a pitch source runs on the effect and the row leaves
         *  it as it is, the note sounds from here on. This comes before every
         *  other step of the frame (SPEC.md 4.3.3). If the row defers a start,
         *  the source before it goes on at its note up to the switch. */
        void pitchChange(int i, int r) {
            if (song.pitchAt < 0) {
                return;
            }
            int high = song.at(r, song.pitchAt + 4 + i);
            if ((high & Pitch.SET) == 0) {
                return;
            }
            Effect fx = this.fx[i];
            fx.kept = new PitchNote((high & Pitch.HIGH) << 8 | song.at(r, song.pitchAt + 8 + i),
                    song.at(r, song.pitchAt + i));
            if (!defers(i, r)) {
                fx.plays = fx.kept;
            }
            boolean leaves = (song.at(r, EFFECT + 4 * i + 1) & 0x80) == 0;
            if ((high & Pitch.COARSE) != 0 && leaves && counting(i)) {
                pitchCut(i, r);
                if (!fx.whole) {
                    pitchFrame(i);
                }
            }
        }

        /** Changes the cut of the pitch source on effect {@code i} to that of
         *  row {@code r}, which also sets the note with a coarse bit of 1. If
         *  the source then plays other rows, its next tick writes the complete
         *  period, and the frame does not write it (SPEC.md 4.3.2, 5.1.4). */
        private void pitchCut(int i, int r) {
            Effect fx = this.fx[i];
            if (!song.pitchCuts || !fx.connected || !Pitch.is(fx.using)) {
                return;
            }
            int x = song.cutAt >= 0 ? song.at(r, song.cutAt + i) : 0;
            if ((x & 0x80) != 0) {
                fx.cut = x & 0x7F;
            }
            int rows = song.rowsOf(fx.source);
            long[] was = rowsOf(fx.crun, rows);
            long[] now = rowsOf(fx.cut, rows);
            fx.crun = fx.cut;
            if (Arrays.equals(was, now)) {
                return;
            }
            fx.whole = true;
            if (fx.place < now[0] || fx.place > now[1]) {
                fx.place = now[0];
            }
        }

        /** Makes the writes of the frame for the pitch source on effect
         *  {@code i}: the period of the row before its place, which is the
         *  last row of the cut if the place is the first one. The fine half is
         *  255 while the coarse half changes, so the period between two writes
         *  is at least the smaller of the old and the new one. For another
         *  source there are no writes. */
        void pitchFrame(int i) {
            Effect fx = this.fx[i];
            if (!fx.connected || !Pitch.is(fx.using)) {
                return;
            }
            PitchRow before = pitchRow(i, rowBefore(fx));
            if (before == null) {
                return;
            }
            int fine = pitchRegister(fx.using);
            wrote(i, new PitchByte(fine, 255));
            wrote(i, new PitchByte(fine + 1, before.period() >> 8));
            wrote(i, new PitchByte(fine, before.period() & 0xFF));
        }

        /** The writes of the next tick of effect {@code i} if a pitch source
         *  runs on it. In a row with the level of the row before, the
         *  registers have the period already. If every row of a tone source
         *  has that level, the player still writes it in row 0. The coarse
         *  half is left out if it stays the same. The order of the two halves
         *  is that of a tone period, so the period between them is at least
         *  the smaller of the old and the new one (SPEC.md 5.1.4).
         *
         *  <p>The first tick after a switch to a pitch source, or after a
         *  change to a cut with other rows, writes the complete period. For a
         *  tone the fine half is 255 while the coarse half changes, as in the
         *  writes of a frame. */
        List<PitchByte> pitchTick(int i) {
            Effect fx = this.fx[i];
            if (!fx.connected || !Pitch.is(fx.using)) {
                return List.of();
            }
            PitchRow row = pitchRow(i, fx.place);
            PitchRow before = pitchRow(i, rowBefore(fx));
            if (row == null || before == null) {
                return List.of();
            }
            int fine = pitchRegister(fx.using);
            PitchByte low = new PitchByte(fine, row.period() & 0xFF);
            PitchByte high = new PitchByte(fine + 1, row.period() >> 8);
            boolean coarse = row.period() >> 8 != before.period() >> 8;
            List<PitchByte> out = new ArrayList<>();
            if (fx.whole) {
                if (fx.using != Pitch.BUZZER) {
                    out.add(new PitchByte(fine, 255));
                }
                out.addAll(List.of(high, low));
            } else if (row.level() == before.level()) {
                if (fx.place == 0 && fx.using != Pitch.BUZZER && oneLevel(fx)) {
                    out.addAll(List.of(high, low));
                }
            } else if (!coarse) {
                out.add(low);
            } else if (row.level() > before.level() && fx.using != Pitch.BUZZER) {
                out.addAll(List.of(low, high));
            } else {
                out.addAll(List.of(high, low));
            }
            if (fx.using == Pitch.BUZZER) {
                out.add(new PitchByte(13, row.shape()));
            }
            return out;
        }

        /** The row before the place of an effect, which is the last row of the
         *  running cut if the place is the first one. */
        private long rowBefore(Effect fx) {
            long[] rows = rowsOf(fx.crun, song.rowsOf(fx.source));
            return fx.place == rows[0] ? rows[1] : fx.place - 1;
        }

        /** Whether an effect plays all rows of a tone source, and every row has
         *  the same level. The ticks of a cut with one level do not write. */
        private boolean oneLevel(Effect fx) {
            Source source = song.sources[fx.source];
            byte[] rows = source == null || source.columns() == null ? new byte[0]
                    : source.columns()[0];
            if (!Arrays.equals(rowsOf(fx.crun, rows.length), rowsOf(0, rows.length))) {
                return false;
            }
            for (byte row : rows) {
                if (((row ^ rows[0]) & 0x7F) != 0) {
                    return false;
                }
            }
            return true;
        }

        /** A row of the pitch source on effect {@code i}, or null where the
         *  file does not have a period for it: without the row, a pair for the
         *  source, a detune with that number, or an entry of the scale. */
        private @Nullable PitchRow pitchRow(int i, long at) {
            Effect fx = this.fx[i];
            Source source = song.sources[fx.source];
            Pitch.Pair pair = song.pitch.pair(i, fx.source);
            if (source == null || source.columns() == null || pair == null
                    || pair.target() != fx.using || at < 0 || at >= source.rows()) {
                return null;
            }
            int row = source.columns()[0][(int) at] & 0x7F;
            int level = fx.using == Pitch.BUZZER ? row >> 4 : row;
            List<Integer> detune = song.pitch.detune(pair, fx.plays.detune());
            int[] periods = song.periods[(fx.using - Pitch.TARGET) / 3];
            if (detune == null || level >= detune.size() || periods == null) {
                return null;
            }
            int entry = fx.plays.note() + detune.get(level);
            if (entry < 0 || entry >= periods.length) {
                return null;
            }
            return new PitchRow(level, periods[entry], row & 0x0F);
        }

        /** The register with the fine half of the period of a pitch target.
         *  The coarse half is in the next one (SPEC.md 2.1). */
        private static int pitchRegister(int target) {
            return target == Pitch.BUZZER ? 11 : 2 * (target - Pitch.TARGET);
        }

        /** Whether the next tick of effect {@code i} ends a pass. The effect
         *  has a source. */
        boolean last(int i) {
            Effect fx = this.fx[i];
            Source source = song.sources[fx.source];
            long end = rowsOf(fx.crun, source == null ? 1 : source.rows())[1];
            if (fx.place == end || fx.crun != 0 || source == null || source.counted()
                    || source.columns() == null) {
                return fx.place == end;
            }
            byte[][] columns = source.columns();
            int marker = Math.min(marker(fx.using), columns.length - 1);
            // a source without a marker is damaged, and ends at its last row
            // here
            return (columns[marker][(int) fx.place] & 0x80) != 0;
        }

        void tick(int i) {
            Effect fx = this.fx[i];
            if (!fx.connected) {
                stop(i);
                return;
            }
            Source source = song.sources[fx.source];
            int r = source == null ? 1 : source.rows();
            for (PitchByte one : pitchTick(i)) {
                wrote(i, one);
            }
            fx.whole = false;
            long[] fl = rowsOf(fx.crun, r);
            if (!last(i)) {
                fx.place++;
                return;
            }
            Pending p = fx.pending;
            if (p != null) {
                double now = timers.now;
                if (p.timer()) {
                    stop(i);
                }
                timers.data(i, p.count());
                timers.control(i, p.select());
                int r2 = song.rowsOf(p.source());
                long[] fl2 = rowsOf(p.cut(), r2);
                long place = p.reset() ? fl2[0] : (fl[1] + 1) % r2;
                fx.source = p.source();
                fx.using = p.using();
                fx.place = fl2[0] <= place && place <= fl2[1] ? place : fl2[0];
                fx.crun = p.cut();
                fx.plays = p.plays();
                fx.whole = song.pitchCuts && Pitch.is(p.using());
                fx.pending = null;
                switches.add(new Switch(i, now, fx.place));
                switched(i);
                return;
            }
            int rr = source == null ? 0 : source.repeat();
            if (rr < r) {
                fx.place = fl[0] <= rr && rr <= fl[1] ? rr : fl[0];
                return;
            }
            stop(i);
        }

        void claims(int r) {
            for (Claims.Entry entry : song.claims.entries()) {
                if (entry.row() != r) {
                    continue;
                }
                int i = entry.effect();
                stop(i);
                if (entry.restore()) {
                    fx[i].pending = null;
                    owned &= ~(1 << i);
                } else {
                    owned |= 1 << i;
                }
            }
        }

        void frame() {
            switches = new ArrayList<>();
            if (!ended) {
                int r = row;
                timers.now = 0.0;
                for (int i = 0; i < 4; i++) {
                    if ((song.effects & 1 << i) != 0) {
                        pitchChange(i, r);
                    }
                }
                for (int i = 0; i < 4; i++) {
                    if ((song.effects & 1 << i) != 0) {
                        step(i, r);
                    }
                }
                claims(r);
                played(r);
                row++;
                if (row == song.rows) {
                    if (song.repeat == song.rows) {
                        ended = true;
                    }
                    row = song.repeat;
                }
            }
            while (true) {
                int soonest = -1;
                for (int i = 0; i < 4; i++) {
                    if (live(i) && timers.phase[i] < clocks
                            && (soonest < 0 || timers.phase[i] < timers.phase[soonest])) {
                        soonest = i;
                    }
                }
                if (soonest < 0) {
                    break;
                }
                int i = soonest;
                if (timers.pending[i] >= 0) {
                    timers.count[i] = timers.pending[i];
                    timers.pending[i] = -1;
                }
                timers.now = timers.phase[i];
                timers.phase[i] += timers.period(i);
                due(i);
                tick(i);
                timers.now = 0.0;
            }
            for (int i = 0; i < 4; i++) {
                if (timers.mode[i] != 0 && claimed(i)) {
                    timers.phase[i] -= clocks;
                }
            }
        }
    }

    // ------------------------------------------------------------ the buffered core

    /** A value of {@code mark} in a record, which marks what the model
     *  follows. With 0 it does not follow the effect, 1 is a source that plays
     *  once, from its start, and 3 is one from a row that changed its timer.
     *  This one means that the record has a list of cut changes, for which the
     *  time of the end is not calculated yet. */
    private static final int RECUTS = 2;
    /** The number of frames to an end that is 2^32 cycles or more away. */
    private static final long FAR = 0x7FFF0000L;
    /** A source that plays once, from the switch of a deferred start. */
    private static final int SWITCHED = 4;
    /** A timer that a row has stopped. */
    private static final int MARK_STOP = 6;
    /** A timer that a row of this frame changes without a new start of its
     *  period and its place, called a timer change below. The model follows
     *  it again from the pass at the next frame. */
    private static final int MARK_ROW = 7;
    /** A source that repeats, from a start that resets its period and its
     *  place. */
    private static final int MARK_LOOP = 8;
    /** A source that repeats, from a row that changed its timer. */
    private static final int MARK_LROW = 9;
    /** A source that repeats, from the switch of a deferred start. */
    private static final int MARK_LSWITCH = 10;
    /** A bit that is added when the timer has reached its end. */
    private static final int MARK_DONE = 0x10;
    /** Flags for what a row changes of a timer: it starts a source, writes
     *  the count, or stops the timer. Bits 7 to 5 are those of the control
     *  column, and bit 0 is set if the timer runs. */
    private static final int ROW_START = 8;
    private static final int ROW_COUNT = 0x10;
    private static final int ROW_STOP = 2;
    /** The length of the list if the record has a start that no frame has
     *  read yet. */
    private static final int XN_START = -1;
    /** A bit in the length of the list, for a list that begins at a start. */
    private static final int XN_LIST = 0x40;
    /** The highest number of entries in a list. */
    private static final int XN_MOST = 7;
    /** An entry for a row that writes the prescaler select, where others have
     *  the number of a cut. */
    private static final int XC_SELECT = 0xFF;
    /** The handler for a square. The numbers of the others are in
     *  {@link Record#shape}. */
    private static final int SQUARE = 0xFF;
    /** The handlers of a pitch source. */
    private static final int PITCHED = 11;
    /** The first access of a frame's code to a select: there was none, or it
     *  was a write. For a read it is the value, which is 0 or higher. */
    private static final int NONE = -1;
    private static final int WRITE = -2;

    /** The values of a deferred start until its switch. */
    private record Armed(int source, int control, int cut, int map) {
    }

    /** The values that the buffered core keeps for an effect (buffer.S,
     *  equates.S). The names of the fields are those of equates.S. */
    private static final class Record {
        int sel;
        int count;
        int target;
        int mark;
        int xn;
        int first;
        int from;
        int xd;
        long fstart;
        long fhalt;
        long fstop = -1;
        long fph;
        int fphf;
        int rowf;
        int xr = 0xFF;
        List<int[]> entries = new ArrayList<>();
        int cut;
        int crun;
        int map;
        int run;
        int shape;
        int period;
        long key = -1;
        int pending;
        @Nullable Armed armed;
        boolean aok;
        long as;
        double ao;
        long ar;
        int acount;
        /** The count of the deferred start, if a row has changed the rate of
         *  the running timer after it. */
        int acn;
        /** Tells what {@code sel} and {@code count} belong to while a start
         *  is deferred. 0 is the running timer, and 1 is the deferred start.
         *  It becomes -1 when a row changes the rate of the running timer in
         *  that time. The count of the deferred start is then in {@code acn}.
         *  After the switch it stays -1 until a row writes the count. In that
         *  time {@code count} is the one that the row wrote, and {@code key}
         *  has the rate of the timer (equates.S, FX_ARATE). */
        int arate;
        /** The row of the first tick after a timer change. */
        long place;
    }

    /** The buffered player: its model of the timers, and for each effect the
     *  first access of a frame's code to the select (buffer.S, effect.S,
     *  deferred.S). */
    static final class Following {
        final Song song;
        final long length;
        /** The plain player, at the call of play for the frame that is
         *  prepared. */
        final Plain plain;
        final boolean mapped;
        final boolean defers;
        final Record[] rec = new Record[4];
        final boolean[] mapE = new boolean[4];
        final boolean[] cutE = new boolean[4];
        /** Which effects have deferred starts (FX_DEFERS). On these the model
         *  also follows a source that repeats through every row that changes
         *  its timer. */
        final boolean[] deferE = new boolean[4];
        /** Whether the core has {@link Core#rate} for each effect. */
        final boolean[] rateE = new boolean[4];
        final boolean early;
        long next = 65535;
        int leftHi;
        int claims;
        final int[] first = {NONE, NONE, NONE, NONE};
        boolean dirty = true;
        int xnew;
        int xon;
        int xpend;
        final boolean[] some = new boolean[4];
        int d3;

        Following(Song song, long length, Core core, Plain plain) {
            this.song = song;
            this.length = length;
            this.plain = plain;
            this.mapped = core.mapped();
            this.defers = core.defers();
            for (int e = 0; e < 4; e++) {
                // before its first start a timer is stopped at row 0, and its
                // count is not known, for which fph is 0 (ymxr_minit)
                rec[e] = new Record();
                rec[e].mark = MARK_STOP;
                mapE[e] = mapped && (song.effects & Columns.MAPS) != 0
                        && (core.map() & 1 << e) != 0;
                cutE[e] = mapped && song.cutAt >= 0 && (song.effects & Columns.CUTS) != 0
                        && (core.cut() & 1 << e) != 0;
                deferE[e] = defers && (song.effects & Columns.DEFERS) != 0
                        && (core.defer() & 1 << e) != 0;
                rateE[e] = (core.rate() & 1 << e) != 0;
            }
            early = early(song);
            claims = song.owned();
        }

        /** Whether a source that plays once has a marker before its last row,
         *  in the column of the marker (WS_EARLY; buffer.S, ymxr_minit).
         *  That is the last column whose last row has bit 7 set. */
        static boolean early(Song song) {
            for (int s = 1; s < song.sources.length; s++) {
                Source source = song.sources[s];
                if (source == null || source.counted() || source.columns() == null
                        || source.repeat() != source.rows()) {
                    continue;
                }
                byte[][] columns = source.columns();
                byte[] marked = columns[columns.length - 1];
                if (columns.length > 1 && (marked[source.rows() - 1] & 0x80) == 0) {
                    marked = columns[columns.length - 2];
                }
                for (int r = 0; r < source.rows() - 1; r++) {
                    if ((marked[r] & 0x80) != 0) {
                        return true;
                    }
                }
            }
            return false;
        }

        void access(int e, boolean write) {
            if (first[e] == NONE) {
                first[e] = write ? WRITE : rec[e].sel;
            }
        }

        int read(int e) {
            access(e, false);
            return rec[e].sel;
        }

        void write(int e, int value) {
            access(e, true);
            rec[e].sel = value;
        }

        int periodOf(Record r) {
            return PRESCALER[r.sel & 7] * (r.count != 0 ? r.count : 256);
        }

        long q(long d) {
            return d * 65536 / length;
        }

        /** How many calls of play there are within {@code d} cycles and the
         *  fraction {@code fr}/65,536 (ymxr_mqf). It is {@code q} of
         *  {@code d}, plus 1 if the fraction reaches one more, up to 65,535.
         */
        long qf(long d, int fr) {
            long q = q(d);
            if (fr != 0 && q + 1 <= 65535 && (q + 1) * length <= d * 65536 + fr) {
                q++;
            }
            return q;
        }

        long stopRows(Record r) {
            Source source = song.sources[r.first];
            int rows = source == null ? 1 : source.rows();
            if (mapped && r.shape >= 4 && r.shape != SQUARE && r.crun != 0) {
                long[] fl = song.cuts[r.crun - 1];
                r.fstop = -1;
                return fl[1] - fl[0] + 1;
            }
            if (early) {
                int stop = rowsTo(r, rows - 1);
                r.fstop = stop;
                r.from = r.first;
                return stop + 1;
            }
            return rows;
        }

        /** The first row with a marker in the column that the handler tests,
         *  or {@code last} if there is none before it (buffer.S, ymxr_mrows).
         */
        int rowsTo(Record r, int last) {
            if (r.shape > 3 || r.shape < 0) {
                return last;
            }
            Source source = song.sources[r.first];
            if (source == null || source.columns() == null) {
                return last;
            }
            byte[][] columns = source.columns();
            byte[] column = r.shape > 0 && columns.length > 1
                    ? columns[Math.min(marker(r.target), columns.length - 1)] : columns[0];
            for (int row = 0; row < last; row++) {
                if ((column[row] & 0x80) != 0) {
                    return row;
                }
            }
            return last;
        }

        /** The row at which the source stops its timer when it continues from
         *  {@code place}, for a tune with early markers (buffer.S,
         *  ymxr_mstop). It is the first row with a marker, or {@code last}.
         *  For a counted source and a square it is always {@code last}. */
        long stopFrom(Record r, long place, long last) {
            if (r.shape > 3 || r.shape < 0) {
                return last;
            }
            Source source = song.sources[r.first];
            if (source == null || source.columns() == null) {
                return last;
            }
            byte[][] columns = source.columns();
            byte[] column = r.shape > 0 && columns.length > 1
                    ? columns[Math.min(marker(r.target), columns.length - 1)] : columns[0];
            for (long row = place; row < last; row++) {
                if ((column[(int) row] & 0x80) != 0) {
                    return row;
                }
            }
            return last;
        }

        /** After how many frames the source ends that is started in frame
         *  {@code n}, or -1 if the model does not have to follow it
         *  (ymxr_mone). If it ends within that frame, the select is 0 from
         *  there on, and the mark is that of a source that is done. */
        long one(Record r, long n) {
            long key = (long) r.sel << 16 | r.count;
            if (key != r.key) {
                if ((r.sel & 7) == 0) {
                    r.mark = 0;
                    return -1;
                }
                r.key = key;
                r.period = periodOf(r);
            }
            long rows = stopRows(r);
            r.from = r.first;
            long d = rows * r.period;
            if (d >= 1L << 32) {
                return FAR;
            }
            long q = q(d);
            if (q == 0) {
                r.sel = 0;
                r.mark = MARK_DONE | 1;
                return -1;
            }
            return q;
        }

        /** The first part of advance for frame {@code n} (ymxr_mfol). It sets
         *  the select to 0 for each source that has ended, calculates when
         *  the next one ends, and follows the timers again that a row of the
         *  frame before has changed (ymxr_mnew). */
        void pass(long n, boolean switched) {
            int hi = leftHi;
            leftHi = 0;
            boolean due = n >= next || switched;
            if (!due && hi == 0) {
                return;
            }
            if (!mapped && !due && hi == 2) {
                for (int e = 0; e < 4; e++) {
                    Record r = rec[e];
                    if (r.mark < 0) {
                        r.fstart = n;
                        long q = one(r, n);
                        if (q >= 0) {
                            r.fhalt = n + q;
                            r.mark = 1;
                            if (n + q < next) {
                                next = n + q;
                            }
                        }
                        break;
                    }
                }
                return;
            }
            long least = -1;
            for (int e = 0; e < 4; e++) {
                Record r = rec[e];
                if (r.mark == MARK_ROW) {
                    fresh(r, n);
                }
                if (r.mark == 0) {
                    continue;
                }
                if (mapped && r.mark == RECUTS) {
                    continue;
                }
                if (!mapped && r.mark < 0) {
                    r.fstart = n;
                    long q = one(r, n);
                    if (q >= 0) {
                        r.fhalt = n + q;
                        r.mark = 1;
                        if (least < 0 || q < least) {
                            least = q;
                        }
                    }
                    continue;
                }
                if ((r.mark & 0xFF) >= MARK_STOP) {
                    continue;
                }
                if (r.first != r.from) {
                    r.mark = 0;
                    continue;
                }
                long d = r.fhalt - n;
                if (d <= 0) {
                    r.sel = 0;
                    r.mark |= MARK_DONE;
                    continue;
                }
                if (least < 0 || d < least) {
                    least = d;
                }
            }
            if (least < 0 || least > 65535) {
                least = 65535;
            }
            next = n + least;
        }

        /** Calculates when a source ends whose cut has changed, from the list
         *  in the record of effect {@code e} (ymxr_bres). It goes through the
         *  list, and calculates for each change at which row the source was.
         */
        void resolve(int e, long n) {
            Record r = rec[e];
            if (r.xn == XN_START) {
                if (r.first != r.xd) {
                    r.mark = 0;
                    return;
                }
                long s1 = r.fstart + 1;
                if (s1 > n) {
                    return;
                }
                r.fstart = s1;
                r.mark = 0;
                long q = one(r, s1);
                if (q < 0) {
                    return;
                }
                r.fhalt = s1 + q;
                r.mark = 1;
                event(r, n);
                return;
            }
            if (r.first != r.from) {
                r.mark = 0;
                return;
            }
            boolean listed = r.xn >= XN_LIST;
            if (listed) {
                long key = (long) r.sel << 16 | r.count;
                if (key != r.key) {
                    r.key = key;
                    r.period = periodOf(r);
                }
                r.fph = 0;
                r.fphf = 0;
            }
            long t = r.period;
            long o = r.fph == 0 ? 0 : r.fph > 0 ? r.fph * 65536 : r.fph * 65536 + r.fphf;
            List<int[]> entries = new ArrayList<>(r.entries);
            long p;
            long j;
            boolean known;
            if (r.xr != 0xFF) {
                r.crun = r.xr;
                if (r.xn >= XN_LIST) {
                    known = true;
                    if (r.xr == 0) {
                        j = song.rowsOf(r.first);
                        p = 0;
                    } else {
                        long[] fl = song.cuts[r.xr - 1];
                        p = fl[0];
                        j = fl[1] - fl[0] + 1;
                    }
                } else {
                    known = false;
                    j = 0;
                    p = r.xr != 0 ? song.cuts[r.xr - 1][0] : 0;
                }
            } else {
                known = false;
                j = 0;
                p = ~r.fstop;
            }
            for (int at = 0; at < entries.size(); at++) {
                int[] entry = entries.get(at);
                long d = entry[0];
                int c = entry[1];
                long y = d * length - o;
                long k = y <= 0 || t <= 0 ? 0 : (y + t * 65536 - 1) / (t * 65536) - 1;
                if (known && k >= j) {
                    if (c == XC_SELECT) {
                        j = 0;
                        int index = 0;
                        while (entries.get(index)[0] != d || entries.get(index)[1] != c) {
                            index++;
                        }
                        for (int[] rest : entries.subList(index + 1, entries.size())) {
                            if (rest[1] != XC_SELECT) {
                                r.crun = rest[1];
                            }
                        }
                        break;
                    }
                    continue;
                }
                if (c == XC_SELECT) {
                    continue;
                }
                r.crun = c;
                int rows = song.rowsOf(r.first);
                long[] fl = song.cutRows(c, rows);
                long place = p + k;
                if (!(fl[0] <= place && place <= fl[1])) {
                    place = fl[0];
                }
                j = fl[1] - place + k + 1;
                known = true;
                p = place - k;
            }
            r.entries = new ArrayList<>();
            r.xn = 0;
            if (known && j == 0) {
                r.mark = 0;
                r.fstop = -1;
                return;
            }
            if (known) {
                r.fstop = -j;
            }
            long d = (known ? j : 0) * t;
            long q;
            if (d >= 1L << 32) {
                q = FAR;
            } else {
                d += r.fph;
                q = d >= 1L << 32 ? FAR : d < 0 ? 0 : qf(d, r.fphf);
            }
            r.fhalt = r.fstart + q;
            r.mark = 3;
            if (r.fhalt <= n) {
                // The source has ended, so the select is set to 0. This is a
                // write of the frame's code, except for a list that begins at
                // a start, since those reads are not counted (ymxr_bstl).
                if (listed) {
                    r.sel = 0;
                } else {
                    write(e, 0);
                }
                r.mark |= MARK_DONE;
                return;
            }
            event(r, n);
        }

        void event(Record r, long n) {
            if (r.fhalt <= n) {
                r.sel = 0;
                r.mark |= MARK_DONE;
                return;
            }
            if (r.fhalt < next) {
                next = r.fhalt;
            }
        }

        long day(Record r, long n) {
            return n - r.fstart + 1;
        }

        /** A timer change by a row of frame {@code n} on effect {@code e}
         *  (emits.S, ETAKEK and ECOUNT; buffer.S, ymxr_mtake). At the first
         *  change in the frame it calculates where the timer is.
         *  {@code flags} has what the row changes, and is added to the
         *  record. */
        void timerRow(int e, int flags, long n) {
            Record r = rec[e];
            if (r.mark == 0) {
                return;
            }
            if (r.mark != MARK_ROW) {
                at(e, flags, n);
                if (r.mark != MARK_ROW) {
                    return;
                }
            }
            r.rowf |= flags;
        }

        /** Whether a row writes the count that the running timer already has.
         *  This does not change a tick, so the model continues as before
         *  (emits.S, ECOUNT). */
        boolean again(int e, int count) {
            Record r = rec[e];
            return r.count == count && r.sel != 0 && r.arate == 0;
        }

        /** A row that sets the control column to {@code k} (ETAKEK). */
        void controlRow(int e, int k, long n) {
            if ((k & 0x80) != 0) {
                timerRow(e, k & 0xE0, n);
            }
        }

        /** A start of source {@code s} that does not reset both the period
         *  and the place, so with a control value {@code k} below $E0
         *  (ETAKES, ymxr_mtakes). The source then continues with the timer of
         *  the one before. The model follows this for a source that plays
         *  once, for a square or a source of one row after one that plays
         *  once, and for any source on an effect with deferred starts.
         *  Otherwise, after a source that repeats, it stops following. */
        void gapStart(int e, int s, int k, long n) {
            Source source = song.sources[s];
            Record r = rec[e];
            if (k >= 0xE0 || r.mark == 0) {
                return;
            }
            if (!deferE[e] && (source == null || source.columns() == null
                    || source.repeat() != source.rows()
                            && (loops(r) || !small(source) || Pitch.is(r.target)))) {
                if (loops(r)) {
                    r.mark = 0;
                }
                return;
            }
            timerRow(e, ROW_START | ((k & 0x80) != 0 ? k & 0xE0 : 0), n);
        }

        /** Whether the model follows a source that repeats. */
        static boolean loops(Record r) {
            return r.mark == MARK_LOOP || r.mark == MARK_LROW || r.mark == MARK_LSWITCH;
        }

        /** Whether the source is a square or has one row: one column with at
         *  most two rows, which repeats from row 0 and is not counted. */
        static boolean small(Source source) {
            return source.columns() != null && source.columns().length == 1
                    && !source.counted() && source.repeat() == 0 && source.rows() <= 2;
        }

        /** The first row that the source plays, and the one at which it stops
         *  its timer (ymxr_mlast). These are the rows of the cut with a
         *  counted handler, shapes 4 to 10, and otherwise 0 and the last row.
         */
        long[] last(Record r) {
            if (mapped && r.crun != 0 && r.shape >= 4 && r.shape != SQUARE) {
                return song.cuts[r.crun - 1].clone();
            }
            return new long[] {0, song.rowsOf(r.first) - 1};
        }

        /** For a source that repeats, the last row of a pass and the row to
         *  which it returns (ymxr_mend). For a square these are 1 and 0, and
         *  for a source of one row 0 and 0. With a cut they are its last row,
         *  and the repeat row if that is in the cut, or else the first row of
         *  the cut (cut.S, ymxr_xpass). */
        long[] end(Record r) {
            if (r.shape == SQUARE) {
                return new long[] {1, 0};
            }
            if (r.shape == 1) {
                return new long[] {0, 0};
            }
            long rr = song.sources[r.first].repeat();
            if (mapped && r.crun != 0) {
                long[] fl = song.cuts[r.crun - 1];
                return new long[] {fl[1], fl[0] <= rr && rr <= fl[1] ? rr : fl[0]};
            }
            return new long[] {song.rowsOf(r.first) - 1, rr};
        }

        /** Calculates where the timer of effect {@code e} is at the call of
         *  play of frame {@code n}, when a row of that frame changes it
         *  (ymxr_mat). For a running timer, {@code fph} and {@code fphf} get
         *  the cycles to its next tick, and {@code fhalt} the row for that
         *  tick. For a stopped timer, {@code fph} gets the count, and
         *  {@code fhalt} the row. The mark becomes {@link #MARK_ROW}, until
         *  the pass of the next frame.
         *
         *  <p>If the place of the timer is uncertain, the mark becomes 0. It
         *  then does not follow the effect until its next start. That is so
         *  when the source is not the one that it followed. It is also so for
         *  a source that repeats, on an effect without deferred starts, if the
         *  row does not start another one. */
        void at(int e, int flags, long n) {
            Record r = rec[e];
            int m = r.mark & 0xFF;
            if (m == 0) {
                return;
            }
            if (mapped && m == RECUTS) {
                resolve(e, n);
                m = r.mark & 0xFF;
                if (m == 0) {
                    return;
                }
            }
            if (r.first != r.from) {
                r.mark = 0;
                return;
            }
            if (m == MARK_STOP) {
                if (flags != ROW_STOP) {
                    atRow(r, 0);
                }
                return;
            }
            if ((m & MARK_DONE) != 0) {
                m &= ~MARK_DONE;
                if (flags == ROW_STOP) {
                    return;
                }
            }
            long p;
            long j;
            long o;
            long[] loop = {};
            boolean looped = loops(r);
            boolean after = m == SWITCHED || m == MARK_LSWITCH;
            if (looped && !after && (flags & ROW_START) == 0 && !deferE[e]) {
                r.mark = 0;
                return;
            }
            if (r.arate == 0 && (looped || after && (r.mark & MARK_DONE) == 0)) {
                long key = (long) r.sel << 16 | r.count;
                if ((r.sel & 7) == 0) {
                    r.mark = 0;
                    return;
                }
                if (key != r.key) {
                    r.key = key;
                    r.period = periodOf(r);
                }
            }
            if (looped) {
                loop = end(r);
            }
            if (after) {
                if ((r.mark & MARK_DONE) != 0 && r.arate == 0) {
                    r.key = r.count;
                }
                r.fstart = r.as + 1;
                p = r.ar;
                j = (looped ? loop[0] : early ? stopFrom(r, p, last(r)[1]) : last(r)[1]) - p + 1;
                o = Math.round(r.ao * 65536);
            } else if (m == MARK_LOOP) {
                p = r.shape >= 4 && r.shape != SQUARE ? last(r)[0] : 0;
                j = loop[0] - p + 1;
                o = 0;
            } else if (m == 1) {
                long[] fl;
                if (r.shape >= 4 && r.shape != SQUARE) {
                    fl = last(r);
                } else {
                    fl = new long[] {0, song.rowsOf(r.first) - 1};
                    if (early && r.fstop >= 0) {
                        fl[1] = r.fstop;
                    }
                }
                p = fl[0];
                j = fl[1] - p + 1;
                o = 0;
            } else if (m == 3 || m == MARK_LROW) {
                j = -r.fstop;
                p = firstRow(r);
                o = r.fph * 65536 + r.fphf;
            } else {
                r.mark = 0;
                return;
            }
            if ((r.mark & MARK_DONE) == 0) {
                long ra = n - r.fstart + 1;
                if (ra < 0 || !looped && ra > 65535) {
                    r.mark = 0;
                    return;
                }
                long t = (long) r.period * 65536;
                long y = ra * length - o;
                long k = y <= 0 || t == 0 ? 0 : (y - 1) / t;
                if (y <= 0 || k < j || looped) {
                    long phi = (k + 1) * t - y;
                    r.fph = phi >> 16;
                    r.fphf = (int) (phi & 0xFFFF);
                    r.fhalt = y <= 0 || k < j ? p + k
                            : loop[1] + (p + k - loop[1]) % (loop[0] + 1 - loop[1]);
                    atRow(r, 1);
                    return;
                }
            }
            r.fhalt = p + j - 1;
            int count = (int) (r.key & 0xFF);
            r.fph = count == 0 ? 256 : count;
            atRow(r, 0);
        }

        /** The row of the first tick from which the model follows
         *  (ymxr_mrow1). For a counted handler this follows from the number
         *  of rows to the end. For others it is the stored row, since a
         *  marker can end the source before its last row. */
        long firstRow(Record r) {
            return r.shape >= 4 && r.shape != SQUARE ? last(r)[1] + r.fstop + 1 : r.place;
        }

        /** For a restore in frame {@code n} of effect {@code e}. If the same
         *  row starts the effect and resets the timer and the place, the
         *  source is still at its first row. The model then stops it as one
         *  that repeats (play.S, ymxr_clentry). */
        void unticked(int e, long n) {
            Record r = rec[e];
            if (r.mark < 0 || r.mark == RECUTS && r.xn == XN_START && r.fstart == n) {
                r.mark = MARK_LOOP;
                r.fstart = n + 1;
                r.from = r.first;
            }
        }

        /** Marks the record as changed by a row. {@code counting} is 1 if the
         *  timer runs. */
        void atRow(Record r, int counting) {
            r.rowf = counting;
            r.mark = MARK_ROW;
            leftHi += 4;
            if (defers) {
                r.aok = false;
            }
        }

        /** Follows a timer again after a row of frame {@code n} - 1 has
         *  changed it, in the pass of frame {@code n} (ymxr_mnew). The
         *  changes are applied in the order of SPEC.md 4.3: the stop, the
         *  reset or the select, the count, and then the row.
         *
         *  <p>A source that plays once gets mark 3, with the frame of its
         *  end. A source that repeats gets the mark for that, and does not
         *  have an end. A timer that is stopped now gets the mark for that,
         *  with its count and its row. The model stops following if the timer
         *  starts to run without a source, or with a count that no row has
         *  written yet. */
        void fresh(Record r, long n) {
            if (r.arate == 0) {
                following(r, n);
            } else if ((r.rowf & (0x40 | ROW_COUNT)) != 0) {
                following(r, n);
                r.arate = 0;
            } else {
                // here the count in the record is not that of the running
                // timer (ymxr_mnewr)
                int kept = r.count;
                r.count = (int) (r.key & 0xFF);
                following(r, n);
                r.count = kept;
            }
        }

        private void following(Record r, long n) {
            int f = r.rowf;
            r.mark = 0;
            if (r.first != r.from && (f & ROW_START) == 0) {
                return;
            }
            int was = (int) (r.key >> 16) & 7;
            int old = PRESCALER[was];
            long w = r.fph;
            int fr = r.fphf;
            long place = r.fhalt;
            boolean counting = (f & 1) != 0 && old != 0;
            int count = r.count != 0 ? r.count : 256;
            int sel = r.sel & 7;
            if ((f & ROW_STOP) != 0 && counting) {
                w = stopped(w, fr, old);
                fr = 0;
                counting = false;
            }
            if ((f & 0x80) != 0) {
                if ((f & 0x40) != 0) {
                    if (sel != 0) {
                        w = (long) PRESCALER[sel] * count;
                        fr = 0;
                        counting = true;
                    } else {
                        w = count;
                        counting = false;
                    }
                } else if (counting) {
                    if (sel == 0) {
                        w = stopped(w, fr, old);
                        fr = 0;
                        counting = false;
                    } else if (sel != was) {
                        long phi = ((w << 16) + fr) * PRESCALER[sel] / old;
                        w = phi >> 16;
                        fr = (int) (phi & 0xFFFF);
                    }
                } else {
                    if ((f & ROW_COUNT) != 0) {
                        w = count;
                    }
                    if (sel != 0) {
                        if (w == 0) {
                            return;
                        }
                        w = PRESCALER[sel] * (w & 0xFFFF);
                        fr = 0;
                        counting = true;
                    }
                }
            } else if ((f & ROW_COUNT) != 0 && !counting) {
                w = count;
            }
            if ((f & ROW_START) != 0) {
                long rows = song.rowsOf(r.first);
                if (place < 0 || place >= rows) {
                    if (rows > 0xFFFF) {
                        return;
                    }
                    place = Long.remainderUnsigned(place & 0xFFFFFFFFL, rows);
                }
            }
            if (r.first == 0) {
                if (!counting) {
                    r.mark = MARK_STOP;
                    r.fph = w;
                    r.fhalt = place;
                }
                return;
            }
            long[] fl = last(r);
            if ((f & 0x20) != 0 || place < fl[0] || place > fl[1]) {
                place = fl[0];
            }
            r.from = r.first;
            if (!counting) {
                r.mark = MARK_STOP;
                r.fph = w;
                r.fhalt = place;
                return;
            }
            boolean once = song.playsOnce(r.first);
            long j = (early && once ? stopFrom(r, place, fl[1]) : fl[1]) - place + 1;
            r.place = place;
            int t = PRESCALER[sel] * count;
            r.period = t;
            r.fph = w - t;
            r.fphf = fr;
            r.fstart = n;
            r.key = (long) r.sel << 16 | r.count;
            r.fstop = -j;
            if (!once) {
                r.mark = MARK_LROW;
                return;
            }
            long d = (j - 1) * t;
            long q;
            if (d >= 1L << 32) {
                q = FAR;
            } else {
                d += w;
                q = d >= 1L << 32 ? FAR : qf(d, fr);
            }
            r.fhalt = n + q;
            r.mark = 3;
        }

        /** The count that remains in a timer when it is stopped, if its next
         *  tick was {@code w} cycles and the fraction {@code fr} later: that
         *  time divided by the prescaler, rounded up, and at least 1. */
        static long stopped(long w, int fr, int prescaler) {
            long c = ((fr != 0 ? w + 1 : w) + prescaler - 1) / prescaler & 0xFFFF;
            return c == 0 ? 1 : c;
        }

        /** The read of the select by a row that changes the cut, when the
         *  record has a list or a start that is not read yet (ymxr_bxsel). It
         *  returns the select, or, if the change is added to the list, the
         *  value of {@link #joins}. */
        int recutRead(int e, int k, long n) {
            Record r = rec[e];
            boolean reset = (k & 0xC0) == 0xC0;
            if (r.first == r.from && r.xn != XN_START) {
                if (reset) {
                    return resolved(e, k, n);
                }
                if ((r.xn & (XN_LIST - 1)) >= XN_MOST || !room(r) || r.entries.isEmpty()) {
                    return resolved(e, k, n);
                }
                long d = day(r, n);
                if (d > 65535 || d - r.entries.get(r.entries.size() - 1)[0] > 15) {
                    return resolved(e, k, n);
                }
                r.entries.add(new int[] {(int) d, r.cut});
                r.xn++;
                return joins(r);
            }
            if (r.first == r.from && r.xn == XN_START) {
                if (reset || r.xd != r.first) {
                    return resolved(e, k, n);
                }
            } else {
                if (r.xn != XN_START || r.xd != r.first || reset) {
                    return resolved(e, k, n);
                }
                r.from = r.first;
                r.fstop = -1;
            }
            // The select of a start that no frame has read yet (ymxr_bxhead).
            // If it is not 0, this read is not counted: either the change
            // goes in the list, and play tests the real timer, or the list is
            // resolved first. If it is 0, it is a normal read.
            int v = (r.sel & 7) != 0 ? r.sel : read(e);
            if ((v & 7) == 0 || !room(r)) {
                return resolved(e, k, n);
            }
            long s1 = r.fstart + 1;
            long d = n - s1 + 1;
            if (d > 65535) {
                return resolved(e, k, n);
            }
            r.fstart = s1;
            r.xr = r.crun;
            r.entries = new ArrayList<>();
            r.entries.add(new int[] {(int) d, r.cut});
            r.xn = XN_LIST + 1;
            return joins(r);
        }

        int resolved(int e, int k, long n) {
            resolve(e, n);
            int v = read(e);
            if ((k & 0xC0) == 0xC0) {
                d3 = v;
            }
            return v;
        }

        /** Whether the change of the cut can go in a list (BXROOM). */
        boolean room(Record r) {
            if (r.cut == 0 && r.crun == 0) {
                return false;
            }
            return r.shape >= 4 && r.shape != SQUARE;
        }

        /** Returns -1 if the source is already on the counted handler for one
         *  column, so that the handler does not change, and otherwise 7,
         *  which is the same as a running timer (JCLASS). */
        int joins(Record r) {
            return r.run == 0 && (r.shape == 4 || r.shape == 7) ? -1 : 7;
        }

        /** Adds a write of the select to the list of cut changes, or resolves
         *  the list if it cannot be added (ymxr_bxrun). */
        void selectListed(int e, int sel, long n) {
            Record r = rec[e];
            if (r.first != r.from || sel == 0 || (r.xn & (XN_LIST - 1)) >= XN_MOST
                    || r.entries.isEmpty()) {
                resolve(e, n);
                return;
            }
            long d = day(r, n);
            if (d > 65535 || d - r.entries.get(r.entries.size() - 1)[0] > 15) {
                resolve(e, n);
                return;
            }
            r.entries.add(new int[] {(int) d, XC_SELECT});
            r.xn++;
        }

        void stop(int e, long n) {
            Record r = rec[e];
            if (r.xn == XN_START) {
                r.mark = 0;
            } else {
                resolve(e, n);
            }
        }

        /** Begins a list when the cut of a source changes that the model
         *  follows (ymxr_bfol). For a source that repeats this is a timer
         *  change on an effect with deferred starts. On others the model
         *  stops following. */
        void follow(int e, long n) {
            Record r = rec[e];
            if (loops(r)) {
                if (deferE[e]) {
                    timerRow(e, 0, n);
                    if (r.mark == MARK_ROW) {
                        return;
                    }
                }
                r.mark = 0;
                r.fstop = -1;
                r.aok = false;
                return;
            }
            if ((r.mark != 1 && r.mark != 3 && r.mark != SWITCHED) || r.first != r.from) {
                return;
            }
            if (r.mark == SWITCHED) {
                // begin from the switch: the frame after as, the time ao, and
                // the complement of the row ar
                long o = Math.round(r.ao * 65536);
                r.fstart = r.as + 1;
                r.fph = o >> 16;
                r.fphf = (int) (o & 0xFFFF);
                r.fstop = ~r.ar;
                r.xr = 0xFF;
            }
            long d = day(r, n);
            if (d > 65535) {
                r.mark = 0;
                r.fstop = -1;
                r.aok = false;
                return;
            }
            if (r.mark == 1) {
                r.xr = r.shape >= 4 && r.shape != SQUARE ? r.crun : 0;
                r.fph = 0;
                r.fphf = 0;
            } else if (r.mark == 3) {
                r.fstop = ~firstRow(r);
                r.xr = 0xFF;
            }
            r.mark = RECUTS;
            r.entries = new ArrayList<>();
            r.entries.add(new int[] {(int) d, r.cut});
            r.xn = 1;
        }

        /** Changes the cut of a source on a running timer (ymxr_brecut). */
        void recutRunning(int e, long n) {
            Record r = rec[e];
            if (r.mark == RECUTS && r.xn != XN_START) {
                return;
            }
            if (r.first == 0 || (r.cut == 0 && r.crun == 0)) {
                return;
            }
            if (r.shape == 1) {
                r.crun = r.cut;
                return;
            }
            if (r.shape == SQUARE) {
                long[] fl = r.cut != 0 ? song.cuts[r.cut - 1] : new long[] {0, 1};
                if (r.cut == 0 || (fl[0] == 0 && fl[1] == 1)) {
                    r.crun = r.cut;
                    return;
                }
            }
            if (r.mark != 0) {
                follow(e, n);
            }
            if (r.shape == 0 || r.shape == SQUARE) {
                r.shape = 7;
            } else if (r.shape == 2 || r.shape == 3) {
                r.shape += 6;
            }
            r.crun = r.cut;
        }

        /** The number of the handler with which source {@code s} starts
         *  (lookup_kinds.S). With a cut it is always a counted one, also for
         *  a square and a source of one row (cut.S, ymxr_kone). */
        int shape(Record r, int s) {
            Source source = song.sources[s];
            if (source == null || source.columns() == null) {
                return 0;
            }
            int columns = source.columns().length;
            boolean counted = source.counted();
            if (Pitch.is(r.target)) {
                return PITCHED;
            }
            if (r.target >= Columns.SYNC_TARGET && song.syncs) {
                return 10;
            }
            if (r.crun == 0 && columns == 1 && !counted && source.repeat() == 0
                    && source.rows() <= 2) {
                return source.rows() == 2 ? SQUARE : 1;
            }
            if (r.crun != 0) {
                return (counted ? 4 : 7) + columns - 1;
            }
            if (counted) {
                return 4 + columns - 1;
            }
            if (mapped && song.cutAt >= 0 && !early && columns == 1
                    && source.repeat() == source.rows() && r.run == 0) {
                return 7;
            }
            return columns > 1 ? columns : 0;
        }

        /** Starts source {@code s} (emits.S, EMARK and EHEAD; buffer.S,
         *  ymxr_bcopystart). The model also follows copy from frame, on an
         *  effect with deferred starts or through a transformation. */
        void start(int e, int s, int k, long n) {
            Record r = rec[e];
            r.first = s;
            r.shape = shape(r, s);
            Source source = song.sources[s];
            if (k >= 0xE0 && !song.playsOnce(s)
                    && (deferE[e] || r.run != 0 || source != null && source.columns() != null)) {
                r.mark = MARK_LOOP;
                r.fstart = n + 1;
                r.from = s;
            }
            if (song.playsOnce(s)) {
                if (k >= 0xE0) {
                    if (mapped) {
                        r.mark = RECUTS;
                        r.xn = XN_START;
                        r.fstart = n;
                        r.xd = s;
                    } else {
                        r.mark = k - 256;
                        leftHi += 2;
                    }
                } else if (r.mark != MARK_ROW) {
                    r.mark = 0;
                }
            }
        }

        /** Does the work of the frame for effect {@code e} in this row
         *  (effect.S, EFFECT). */
        void effect(int e, int row, long n) {
            Record r = rec[e];
            int c = EFFECT + 4 * e;
            int tc = song.at(row, c);
            int s = song.at(row, c + 1);
            int k = song.at(row, c + 2);
            int count = song.at(row, c + 3);
            int x = song.cutAt >= 0 ? song.at(row, song.cutAt + e) : 0;
            int m = song.mappingAt >= 0 ? song.at(row, song.mappingAt + e) : 0;
            if (((tc | s | k | m | x) & 0x80) == 0) {
                if (count != 0) {
                    if (!again(e, count)) {
                        ecount(e, n);
                        countRow(e, n);
                    }
                    count(r, count);
                }
                return;
            }
            some[e] = true;
            d3 = 0;
            if (defers && mapped && (r.pending == 0 || r.pending == 0xFE)) {
                // The row reads the record here. This is noted if a switch
                // has happened, if no start is deferred, or if the model
                // cannot predict the switch (BCSOME).
                xpend &= ~(1 << e);
            }
            boolean defer = deferE[e];
            if ((k & 0xC0) == 0xC0) {
                if (mapE[e] || cutE[e]) {
                    if (r.mark != RECUTS) {
                        d3 = read(e);
                    }
                }
                if (!(defer && (k & 0x08) != 0)) {
                    r.aok = false;
                }
            }
            if ((tc & 0x80) != 0) {
                r.target = tc & 0x7F;
            }
            if ((s & 0x80) != 0) {
                int source = s & 0x7F;
                if (defer && cutE[e] && source != 0 && (x & 0x80) != 0) {
                    r.cut = x & 0x7F;
                }
                if (source == 0) {
                    if (defer && r.pending != 0) {
                        pend(e, true, n);
                    }
                    timerRow(e, ROW_STOP, n);
                    if (mapped && r.mark == RECUTS) {
                        stop(e, n);
                    }
                    write(e, 0);
                    ecount(e, n);
                    controlRow(e, k, n);
                } else {
                    if (defer) {
                        if (r.pending != 0) {
                            pend(e, (k & 0x88) != 0x88, n);
                        }
                        if ((k & 0x88) == 0x88) {
                            if ((m & 0x80) != 0 && mapE[e]) {
                                r.map = m & 0x7F;
                            }
                            if (arm(e, source, k, count, n)) {
                                return;
                            }
                            k &= ~0x08;
                        }
                    }
                    gapStart(e, source, k, n);
                    if (defers) {
                        anchor(e, k, n);
                    } else if (mapped && k < 0xE0 && r.mark == RECUTS) {
                        resolve(e, n);
                    }
                    // the start of a pitch source reads the cut itself
                    boolean cuts = cutE[e] || song.pitchCuts && Pitch.is(r.target);
                    if (cuts && (x & 0x80) != 0) {
                        r.cut = x & 0x7F;
                    }
                    if (cuts) {
                        r.crun = r.cut;
                    }
                    if ((m & 0x80) != 0 && mapE[e]) {
                        r.map = m & 0x7F;
                    }
                    if (mapE[e]) {
                        r.run = r.map;
                    }
                    if (Pitch.is(r.target)) {
                        r.crun = song.pitchCuts ? r.crun : 0;
                        r.run = 0;
                    }
                    start(e, source, k, n);
                }
            } else {
                // A pitch source does not use the mapping, and its cut comes with
                // the note (pitchCut), so the row only keeps them here.
                boolean pitched = r.shape == PITCHED;
                if (cutE[e] && (x & 0x80) != 0) {
                    if (pitched) {
                        r.cut = x & 0x7F;
                    } else {
                        recut(e, x, k, n);
                    }
                }
                if (pitched && (m & 0x80) != 0) {
                    r.map = m & 0x7F;
                } else if (mapE[e] && (m & 0x80) != 0) {
                    r.map = m & 0x7F;
                    if (r.mark == RECUTS) {
                        resolve(e, n);
                        if ((k & 0xC0) == 0xC0) {
                            d3 = r.sel;
                        }
                    }
                    read(e);
                }
                if (defer && r.pending != 0 && (k & 0x80) != 0) {
                    pendRow(r);
                    if ((k & 7) == 0) {
                        r.pending = 0xFE;
                    }
                }
                ecount(e, n);
                controlRow(e, k, n);
            }
            if ((k & 0x80) != 0) {
                if ((k & 0x40) != 0) {
                    count(r, count != 0 || (k & 0x10) != 0 ? count : r.count);
                } else {
                    if (defers) {
                        r.aok = false;
                    }
                    // Without a count, the frame reads the select, and
                    // writes the kept count again on a stopped timer. With
                    // one, it can test whether the timer runs (effect.S,
                    // .both).
                    boolean counts = count != 0 || (k & 0x10) != 0;
                    if (counts && rateE[e]) {
                        read(e);
                    }
                    if (counts || (read(e) & 7) == 0) {
                        if (r.mark == MARK_ROW) {
                            r.rowf |= ROW_COUNT;
                        }
                        count(r, counts ? count : r.count);
                    }
                }
                select(e, k & 7, k, n);
            } else if (count != 0) {
                if (!again(e, count)) {
                    countRow(e, n);
                }
                count(r, count);
            }
        }

        /** A row that writes a new count without a control value (emits.S,
         *  ECOUNT). */
        void countRow(int e, long n) {
            Record r = rec[e];
            if (r.pending != 0) {
                pendRow(r);
                return;
            }
            timerRow(e, ROW_COUNT, n);
            r.aok = false;
        }

        /** Stores the count of a row. While a start is deferred, it is that
         *  of the running timer. */
        void count(Record r, int count) {
            r.count = count;
            if (r.pending != 0) {
                r.acount = count;
            }
        }

        /** Called before a row changes the rate of the running timer while a
         *  start is deferred. It saves the count of that start (ymxr_mprow).
         */
        void pendRow(Record r) {
            if (r.arate >= 0) {
                r.acn = r.count;
                r.arate = -1;
            }
        }

        /** Notes whether the start in this frame can be the anchor from which
         *  a later switch is predicted (ymxr_banchor). */
        void anchor(int e, int k, long n) {
            Record r = rec[e];
            if (k >= 0xE0) {
                r.aok = true;
                return;
            }
            r.aok = false;
            if (mapped && r.mark == RECUTS) {
                resolve(e, n);
            }
        }

        /** A row that uses an effect with a deferred start (ymxr_pend). If
         *  {@code drop} is set, that start is dropped, and the model follows
         *  the running timer from the call of play of frame {@code n}. */
        void pend(int e, boolean drop, long n) {
            if (drop) {
                rec[e].arate = 0;
                // 0x80 is a start in this row, which also restores the timer
                if (rec[e].pending == 0xFF || rec[e].pending == 0x80 && rec[e].aok) {
                    dropped(e, n);
                }
                rec[e].pending = 0;
                rec[e].armed = null;
                if (mapped) {
                    xpend &= ~(1 << e);
                }
            }
        }

        /** Sets the record for the running timer when frame {@code n} drops
         *  the deferred start (ymxr_mdrop). It is as after a switch, with the
         *  call of play of this frame as the anchor and the next tick as the
         *  first. The rate is in {@code key}, since {@code count} is still
         *  that of the dropped start. */
        void dropped(int e, long n) {
            Record r = rec[e];
            Timers timers = plain.timers;
            int count = timers.pending[e] >= 0 ? timers.pending[e] : timers.count[e];
            int select = timers.mode[e] & 7;
            r.period = PRESCALER[select] * count;
            r.key = (long) select << 16 | count & 0xFF;
            r.arate = -1;
            r.as = n;
            r.ao = timers.phase[e] - r.period;
            r.ar = plain.fx[e].place;
            r.mark = song.playsOnce(r.first) ? SWITCHED : MARK_LSWITCH;
        }

        /** A deferred start (ymxr_arm). It returns false if the timer is
         *  stopped, because the start then happens in the frame. */
        boolean arm(int e, int s, int k, int count, long n) {
            Record r = rec[e];
            if (r.pending == 0) {
                if (r.first == 0) {
                    return false;
                }
                if (mapped && r.mark == RECUTS) {
                    resolve(e, n);
                }
                int v = read(e);
                if ((v & 7) == 0) {
                    return false;
                }
                if ((r.mark == 3 || r.mark == MARK_LROW) && r.first == r.from) {
                    // the anchor follows from what the model follows
                    // (ymxr_manch)
                    r.aok = true;
                }
                r.acount = r.arate == 0 ? r.count : (int) (r.key & 0xFF);
            }
            r.arate = 1;
            r.count = count != 0 || (k & 0x10) != 0 ? count : r.count;
            write(e, k & 7);
            if (mapped) {
                xpend |= 1 << e;
            }
            r.armed = new Armed(s, k, r.cut, r.map);
            if (r.pending == 0) {
                r.pending = 0x80;
                r.as = n;
                leftHi += 4;
                r.mark = 0;
            }
            return true;
        }

        void ecount(int e, long n) {
            Record r = rec[e];
            if (mapped && r.mark == RECUTS && r.xn == XN_START) {
                resolve(e, n);
            }
        }

        void recut(int e, int x, int k, long n) {
            Record r = rec[e];
            r.cut = x & 0x7F;
            int v;
            if (r.mark == RECUTS) {
                v = recutRead(e, k, n);
                if (v < 0) {
                    return;
                }
            } else {
                v = read(e);
            }
            if ((k & 0xC0) == 0xC0) {
                v = d3;
            }
            if ((v & 7) == 0) {
                return;
            }
            recutRunning(e, n);
        }

        void select(int e, int value, int k, long n) {
            Record r = rec[e];
            if (song.syncs && r.shape == 10) {
                if (mapped && r.mark == RECUTS) {
                    resolve(e, n);
                }
                if ((k & 0x40) != 0 || (claims & 1 << e) == 0 || read(e) == 0) {
                    write(e, value);
                    return;
                }
            }
            if (mapped && r.mark == RECUTS && r.xn != XN_START) {
                selectListed(e, value, n);
            }
            write(e, value);
        }

        /** A row with a sync, which reads the select of each effect to find
         *  the voices that are in use (sync.S, SBUSY). */
        void syncs(int row, long n) {
            if (!song.syncs) {
                return;
            }
            if ((song.at(row, 1) & 0x20) == 0 && (song.at(row, 3) & 0x20) == 0
                    && (song.at(row, 5) & 0x20) == 0) {
                return;
            }
            for (int e = 0; e < 4; e++) {
                if ((song.effects & 1 << e) != 0) {
                    if (mapped && rec[e].mark == RECUTS) {
                        resolve(e, n);
                    }
                    read(e);
                }
            }
        }

        /** Reads the selects of all effects for copy from frame, after a row
         *  has changed one (play.S, ymxr_cread). */
        void copyRead(long n) {
            if (song.copy < 0 || !dirty) {
                return;
            }
            dirty = false;
            for (int e = 3; e >= 0; e--) {
                if ((song.effects & 1 << e) != 0) {
                    if (mapped && rec[e].mark == RECUTS) {
                        resolve(e, n);
                    }
                    read(e);
                }
            }
            xnew = 0x8F;
        }

        /** Tests one effect in each frame, for whether it still runs copy
         *  from frame (buffer.S, ymxr_bcxon). */
        void copyTest(long n) {
            if (song.copy < 0 || xnew == 0) {
                return;
            }
            if ((xnew & 0x80) != 0) {
                xnew &= 0x7F;
                return;
            }
            if (defers && mapped && xpend != 0) {
                // while a start is deferred, no effect is tested, and all
                // four are tested again later
                xnew = 0x0F;
                return;
            }
            int e = 31 - Integer.numberOfLeadingZeros(xnew & 0x0F);
            xnew &= ~(1 << e);
            if ((xon & 1 << e) != 0 || (song.effects & 1 << e) == 0) {
                return;
            }
            if (mapped && rec[e].mark == RECUTS) {
                resolve(e, n);
            }
            read(e);
        }

        void claimRows(int row, long n) {
            for (Claims.Entry entry : song.claims.entries()) {
                if (entry.row() != row) {
                    continue;
                }
                int i = entry.effect();
                // the next frame reads the records again (play.S,
                // ymxr_clmasks)
                dirty = true;
                if (entry.restore()) {
                    // stops the effect, as a row with a stop does
                    claims &= ~(1 << i);
                    if (defers && rec[i].pending != 0) {
                        pend(i, true, n);
                    } else {
                        unticked(i, n);
                    }
                    timerRow(i, ROW_STOP, n);
                    if (mapped && rec[i].mark == RECUTS) {
                        stop(i, n);
                    }
                    write(i, 0);
                } else {
                    claims |= 1 << i;
                    if (mapped && rec[i].mark == RECUTS) {
                        stop(i, n);
                    }
                    write(i, 0);
                }
            }
        }

        /** The switch of effect {@code e} in a tick of frame {@code n} - 1
         *  (buffer.S, ymxr_mperf). The tick was {@code now} cycles after the
         *  call of play, and the next one is for row {@code place} of the new
         *  source. The record gets the values of the deferred start, and the
         *  model follows its source. */
        void switchTo(int e, long n, double now, long place) {
            Record r = rec[e];
            Armed a = r.armed;
            if (r.pending != 0xFF || a == null) {
                return;
            }
            r.first = a.source();
            r.crun = cutE[e] ? a.cut() : 0;
            if (mapE[e]) {
                r.run = a.map();
            }
            if (Pitch.is(r.target)) {
                r.run = 0;
            }
            r.shape = shape(r, r.first);
            r.pending = 0;
            r.armed = null;
            r.mark = 0;
            dirty = true;
            int kept = r.count;
            boolean rate = r.arate < 0;
            r.arate = 0;
            if (rate) {
                // a row changed the rate while the start was deferred, so the
                // count and the select of the start come from where they were
                // saved (ymxr_mperfr)
                r.count = r.acn;
                r.sel = a.control() & 7;
            }
            if ((r.sel & 7) == 0) {
                r.aok = false;
                return;
            }
            int prescaler = PRESCALER[r.sel & 7];
            int count = r.count != 0 ? r.count : 256;
            double pd = (n - 1 - r.as) * length / 65536.0 + now;
            double ao = (a.control() & 0x40) != 0 ? pd
                    : pd + ((r.acount != 0 ? r.acount : 256) - count) * prescaler;
            r.aok = true;
            int t = prescaler * count;
            if (mapped && t != r.period) {
                r.period = t;
                r.key = -1;
            }
            if (rate) {
                r.period = t;
                r.key = (long) r.sel << 16 | r.count;
                r.count = kept;
                r.arate = -1;
            }
            r.ao = ao;
            r.ar = place;
            if (!song.playsOnce(r.first)) {
                r.from = r.first;
                r.mark = MARK_LSWITCH;
                return;
            }
            long end = last(r)[1];
            if (early) {
                end = stopFrom(r, place, end);
            }
            if (place > end) {
                return;
            }
            double d = (end - place + 1) * (double) t + ao;
            r.fhalt = r.as + 1 + (long) floorDiv(d * 65536, length);
            r.from = r.first;
            r.mark = SWITCHED;
            if (r.fhalt < next) {
                next = r.fhalt;
            }
        }

        /** For the notes of a row. A note with the coarse bit under a running
         *  pitch source reads the select, because the period is not written if
         *  the timer is stopped (pitch.S, {@code PITCHROW}). Such a row can
         *  also set the cut. */
        private void notes(int row, long n) {
            if (song.pitchAt < 0) {
                return;
            }
            int period = Pitch.SET | Pitch.COARSE;
            for (int e = 0; e < 4; e++) {
                if ((song.effects & 1 << e) != 0 && rec[e].shape == PITCHED
                        && (song.at(row, EFFECT + 4 * e + 1) & 0x80) == 0
                        && (song.at(row, song.pitchAt + 4 + e) & period) == period
                        && (read(e) & 7) != 0) {
                    pitchCut(e, row, n);
                }
            }
        }

        /** Changes the cut of a running pitch source to that of a row
         *  (pitch_cut.S, {@code PCUTROW}). For the model it is a change of the
         *  cut of a source that repeats ({@link #follow}). */
        private void pitchCut(int e, int row, long n) {
            Record r = rec[e];
            if (!song.pitchCuts || song.cutAt < 0) {
                return;
            }
            int x = song.at(row, song.cutAt + e);
            if ((x & 0x80) != 0) {
                r.cut = x & 0x7F;
            }
            if (r.cut == r.crun) {
                return;
            }
            if (r.mark != 0) {
                follow(e, n);
            }
            r.crun = r.cut;
        }

        /** Prepares frame {@code n}: first the switches in the ticks of the
         *  frame before, then the pass, and then the work for the row.
         *  {@code row} is -1 after the end of a tune that plays once. The
         *  first access to each select goes in {@link #first}. */
        void frame(long n, int row, List<Switch> switches) {
            for (Record r : rec) {
                if (r.pending == 0x80) {
                    r.pending = r.aok ? 0xFF : 0xFE;
                }
            }
            boolean switched = false;
            for (Switch one : switches) {
                if (rec[one.effect()].pending == 0xFF) {
                    switchTo(one.effect(), n, one.now(), one.place());
                    switched = true;
                }
            }
            pass(n, switched);
            Arrays.fill(first, NONE);
            Arrays.fill(some, false);
            if (row < 0) {
                return;
            }
            notes(row, n);
            for (int e = 0; e < 4; e++) {
                if ((song.effects & 1 << e) != 0) {
                    effect(e, row, n);
                }
            }
            for (boolean one : some) {
                dirty |= one;
            }
            copyRead(n);
            syncs(row, n);
            copyTest(n);
            claimRows(row, n);
        }
    }
}
