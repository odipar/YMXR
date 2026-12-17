package org.ymxr;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.dtx.Table;
import org.jspecify.annotations.Nullable;

/**
 * The warning of #473, decision 17: the reads of a select where the
 * buffered core's model of the ticks answers otherwise than the timer.
 *
 * <p>The buffered core prepares a frame ahead of its play call, and where
 * the frame's code reads an effect's select it reads the model of the
 * ticks, which follows the timer of each source that plays once from its
 * start, and from each row after it that changes the timer, to its halt
 * (buffered.md). This class plays a subtune twice without a 68000, frame
 * by frame at L, the time from one play call to the next. The plain
 * player's side is the timers as SPEC.md 4 and 5.1 define them, tick by
 * tick, in the rig's model of the MFP: each timer counts in MFP cycles,
 * the play calls are L apart, and a tick at the instant of a play call
 * comes after it. The buffered core's side is the record of each effect
 * as the core's advance computes it: the following of a source that plays
 * once, the rows that change its timer without a start (pass 3b), the
 * lists of the recuts and their resolves (decisions 18 and 19), the
 * switch of a deferred start, at the tick of the plain player that
 * performs it, and the test of copy from frame, which starts again in a
 * frame where a start is pending in the player without the ring. A read
 * counts as the rig's {@code -ticked} check counts it: the first access
 * of a frame's code to the select of an effect the tune has claimed,
 * before the frame's play call, where that access is a read; the model
 * answers it otherwise where the select it reads and the timer's control
 * register differ in whether the timer counts. A recut's read of a select
 * other than 0 of a start the model has not read is left out, and the
 * frame's next access is then its first: the recut joins the list, whose
 * testing entry reads the timer at play, or the list resolves first
 * (buffer.S, ymxr_bxhead).
 *
 * <p>The model runs {@link #FRAMES} frames, or the first pass and one
 * pass of the loop where those are more. A tool that writes a file of a
 * buffered core names each subtune with such reads in a warning, and
 * writes the file as it does without one (tools.md 7.2, 12.5, 13.1).
 */
final class Ticked {

    /** The frames the model runs at least: those of the rig's run. */
    static final int FRAMES = 3000;

    /** The frames a warning lists before the count of the rest. */
    static final int LISTED = 5;

    /** The length of a frame of a PAL VBL, 49,100 and 15,729 / 65,536 MFP
     *  cycles, in 1 / 65,536 of an MFP cycle (BINARIES.md 4.11). */
    static final long VBL_LENGTH = 49100L * 65536 + 15729;

    /** L0 of a rate, 2,457,600 MFP cycles over the rate, in 1 / 65,536 of
     *  an MFP cycle, rounded down. */
    static long length(int rate) {
        return (long) Columns.MFP * 65536 / rate;
    }

    /** The timer each effect runs, A, D, B and C. */
    private static final String[] TIMER = {"A", "D", "B", "C"};

    /** The core under the tunes: with the lookup ({@code mapped}) and
     *  the deferred start ({@code defers}), and three masks, bit i set
     *  where effect i has the paths of a mapping, of a cut and of a
     *  deferred start (doc/LINKER.md). */
    record Core(boolean mapped, boolean defers, int map, int cut, int defer) {

        /** A core as carried, every path of each effect in. */
        static Core carried(boolean mapped, boolean defers) {
            return new Core(mapped, defers, 0xF, 0xF, 0xF);
        }

        /** The core linked for {@code tunes}, its masks those of the
         *  blocks the link keeps (Link#blocks). */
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
            return new Core(mapped, defers, map, cut, defer);
        }
    }

    /** Whether a row sets column {@code c}, bit 7, with {@code bits} set
     *  too. */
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

    /** A read the model answers otherwise: the frame, from 0, and the
     *  effect. */
    record Read(int frame, int effect) {
    }

    /** A run of the model: the reads of a select it counts, and those it
     *  answers otherwise than the timer. */
    record Run(int reads, List<Read> otherwise) {
    }

    private Ticked() {
    }

    /** The frames the model runs of a tune: {@link #FRAMES}, or the first
     *  pass and one pass of the loop where those are more. */
    static int frames(TuneFile tune) {
        Table table = tune.table();
        long pass = 2L * table.rows() - table.repeat();
        return (int) Math.min(Integer.MAX_VALUE, Math.max(FRAMES, pass));
    }

    /**
     * The model's run over the first {@code frames} frames of {@code tune}
     * at a frame of {@code length}, in 1 / 65,536 of an MFP cycle, on
     * {@code core}; null where a row starts a source or selects a cut the
     * file does not have, which the model does not read.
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

    /** The warning's text for {@code reads}, or null where there are
     *  none: each timer with such reads, its frames, the first
     *  {@link #LISTED} and a count of the rest. */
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

    /** {@code frame F}, or {@code frames F1, F2 and F3}, the first
     *  {@link #LISTED} and then {@code and N more}. */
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
     * The warnings of a file of a buffered core around {@code tunes}, the
     * subtunes with their claims filled in, each frame of subtune i of
     * one of the lengths {@code lengths.get(i)} lists: a line a subtune
     * with reads the model answers otherwise at any of them,
     * {@code tune N: } before it where there are several subtunes.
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
     * The warnings of {@code sndh}, an SNDH file; with {@code prg} the
     * program around it, whose stub writes the frame's length: those of the
     * load ({@link Load}), and on a buffered core those of the ticks. The
     * subtunes, their claims and the core's paths are read from the file.
     * Empty where a subtune does not read. A subtune of an SNDH file plays
     * at L0 of its rate; in a program the stub writes L: the VBL's from the
     * VBL, the field at 34 from Timer C on a stub of one rate, L0 on a stub
     * of several rates, and both of the first two where {@code -pal} leaves
     * the clock to the display (BINARIES.md 4.11).
     */
    static List<String> warnings(byte[] sndh, byte @Nullable [] prg) {
        int at = Sndh.coreAt(sndh, Sndh.even(Tune.getWord(sndh, 2) + 2));
        int flags = Tune.getWord(sndh, at + Sndh.CORE_FLAGS_AT);
        List<TuneFile> tunes = new ArrayList<>();
        List<long[]> lengths = new ArrayList<>();
        Core core = null;
        try {
            int table = at + Tune.getLong(sndh, at + Sndh.CORE_TABLE_AT);
            for (int i = 0; i < Tune.getWord(sndh, table); i++) {
                TuneFile tune = Bound.read(sndh,
                        (long) at + Tune.getLong(sndh, table + 2 + 4 * i));
                tunes.add(tune);
                lengths.add(lengths(tune.frameRate(), prg));
            }
            if ((flags & Sndh.CORE_BUFFERED) != 0) {
                core = core(sndh, at, flags, tunes);
            }
        } catch (IllegalArgumentException | IllegalStateException
                | IndexOutOfBoundsException unread) {
            return List.of();
        }
        List<String> out = new ArrayList<>(Load.warnings(tunes, lengths, flags));
        if (core != null) {
            out.addAll(warnings(tunes, lengths, core));
        }
        return out;
    }

    /** The core at {@code at} of {@code sndh}: as carried where its bytes
     *  past the descriptor are those of the carried core of its flags word,
     *  and otherwise linked for {@code tunes}. The SNDH writer fills in the
     *  descriptor's offsets. */
    static Core core(byte[] sndh, int at, int flags, List<TuneFile> tunes) {
        boolean mapped = (flags & Sndh.CORE_MAP) != 0;
        boolean defers = (flags & Sndh.CORE_DEFER) != 0;
        byte[] carried = Binaries.core((flags & Sndh.CORE_MONITOR) != 0,
                (flags & Sndh.CORE_LEAN) != 0, (flags & Sndh.CORE_PCREL) != 0, defers, mapped,
                (flags & Sndh.CORE_CALLBACKS) != 0, true);
        int from = Sndh.CORE_PAGES_AT + 4;
        return at + carried.length <= sndh.length
                && Arrays.equals(sndh, at + from, at + carried.length,
                        carried, from, carried.length)
                ? Core.carried(mapped, defers) : Core.linked(mapped, defers, tunes);
    }

    /** The lengths a frame of a subtune at {@code rate} may have, in
     *  {@code prg} or, where it is null, in an SNDH file. The stub's field
     *  is 0 where its key loop leaves the rows to the play calls, and a
     *  frame from Timer C is then L0 on average. */
    private static long[] lengths(int rate, byte @Nullable [] prg) {
        if (prg == null
                || Tune.getWord(prg, Prg.HEADER + Prg.STUB_VERSION_AT) != Prg.STUB_VERSION) {
            return new long[] {length(rate)};
        }
        int flags = Tune.getWord(prg, Prg.HEADER + Prg.STUB_FLAGS_AT);
        long field = Tune.getLong(prg, Prg.HEADER + Prg.STUB_LENGTH_AT) & 0xFFFFFFFFL;
        long timerC = field != 0 ? field * 65536 : length(rate);
        if ((flags & Prg.FLAG_VBL) != 0) {
            return new long[] {VBL_LENGTH};
        }
        if ((flags & Prg.FLAG_PAL) != 0) {
            return new long[] {VBL_LENGTH, timerC};
        }
        return new long[] {timerC};
    }

    /** Each warning on standard error, after the tool's name and
     *  {@code warning: }, as YMXS's warnings are (tools.md 7.2). */
    static void print(String tool, List<String> warnings) {
        for (String one : warnings) {
            System.err.println(tool + ": warning: " + one);
        }
    }

    // ------------------------------------------------------------ the tune

    /** The column of the marker of each target (SPEC.md 2.1), as the
     *  rig's model reads it. */
    private static final int[] MARKER = {0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                                         1, 1, 1, 1, 1, 1, 1, 2, 0, 0, 0, 1, 1, 1};

    /** The column of the marker of target t, 0 past the table. */
    private static int marker(int t) {
        return t < MARKER.length ? MARKER[t] : 0;
    }

    private static final int EFFECT = Columns.EFFECT;

    /** A source: its rows, its repeat row and its columns, null for copy
     *  from frame. */
    record Source(int rows, int repeat, byte @Nullable [][] columns, boolean counted) {
    }

    /** The tune as the model reads it: the table's columns, its rows and
     *  repeat row, the effects byte, the columns of the mappings and the
     *  cuts, the sources from 1, the cuts from 1, copy from frame's source
     *  or -1, and the claim list. */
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
        }

        /** The tune, or null where a row starts a source or selects a cut
         *  the file does not have. */
        static @Nullable Song of(TuneFile tune) {
            Song song = new Song(tune);
            for (int r = 0; r < song.rows; r++) {
                for (int e = 0; e < 4; e++) {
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

        /** The value of column c of row r. */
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

        /** The first and the last row of cut c of a source of R rows. */
        long[] cutRows(int c, int r) {
            return c == 0 ? new long[] {0, r - 1} : cuts[c - 1];
        }

        /** The effects whose timers the tune has at init (SPEC.md 3.6). */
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

    /** The floor of {@code x} over {@code y}, as Python's operator {@code
     *  //} computes it for two floats, which the rig's model uses. */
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

    /** The rig's model of the MFP's four timers, one an effect: each
     *  timer's control value, its count, the count written while it
     *  counts or -1, and the cycles to its next tick from the current
     *  play call. */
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

    /** A deferred start a row leaves pending on the plain player. */
    private record Pending(int source, int using, boolean reset, boolean timer, int select,
                           int count, int cut) {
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
    }

    /** The switch of a deferred start, which a tick performs: the
     *  effect, the tick's cycles past its play call, and the row the next
     *  tick reads. */
    private record Switch(int effect, double now, long place) {
    }

    /** The plain player of a tune, a frame at a time: its play call, then
     *  the ticks before the next. */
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
                } else if ((k & 0x80) != 0 && (k & 0x08) != 0 && fx.connected && counting(i)) {
                    int count = n != 0 || (k & 0x10) != 0 ? n : fx.count;
                    fx.count = count;
                    fx.pending = new Pending(source, fx.target, (k & 0x20) != 0,
                            (k & 0x40) != 0, k & 7, count, fx.cut);
                    return;
                } else {
                    fx.pending = null;
                    int rr = song.rowsOf(source);
                    fx.crun = fx.cut;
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
                }
            } else if ((x & 0x80) != 0 && counted && fx.connected && fx.source != 0) {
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
                }
                timers.control(i, k & 7);
                if ((k & 0x20) != 0 && ((s & 0x80) == 0 || s == 0x80) && fx.connected
                        && fx.source != 0) {
                    fx.place = rowsOf(fx.crun, song.rowsOf(fx.source))[0];
                }
            } else if (n != 0) {
                timers.data(i, n);
                fx.count = n;
            }
        }

        /** A tick of effect i is due, before it runs (Load). */
        void due(int i) {
        }

        void tick(int i) {
            Effect fx = this.fx[i];
            if (!fx.connected) {
                stop(i);
                return;
            }
            int s = fx.source;
            Source source = song.sources[s];
            int r = source == null ? 1 : source.rows();
            long[] fl = rowsOf(fx.crun, r);
            boolean copying = song.copy > 0 && s == song.copy;
            boolean last;
            if (fx.crun != 0 || source == null || source.counted() || copying
                    || source.columns() == null) {
                last = fx.place == fl[1];
            } else {
                byte[][] columns = source.columns();
                int marker = Math.min(marker(fx.using), columns.length - 1);
                last = (columns[marker][(int) fx.place] & 0x80) != 0;
            }
            if (!last) {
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
                fx.pending = null;
                switches.add(new Switch(i, now, fx.place));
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
                        step(i, r);
                    }
                }
                claims(r);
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

    /** The mark of a record whose start or recuts a list records. */
    private static final int RECUTS = 2;
    /** The frames to a halt 2^32 cycles or more past its start. */
    private static final long FAR = 0x7FFF0000L;
    /** The mark of a source a switch follows. */
    private static final int SWITCHED = 4;
    /** The mark of a timer a row of pass 3b leaves stopped. */
    private static final int MARK_STOP = 6;
    /** The mark of a row of pass 3b until the pass of the next frame. */
    private static final int MARK_ROW = 7;
    /** The mark of a start of a source that loops whose row resets the
     *  timer and the place. */
    private static final int MARK_LOOP = 8;
    /** The mark of the following of a source that loops, from a row of
     *  pass 3b. */
    private static final int MARK_LROW = 9;
    /** The mark of a source that loops after a deferred start's switch,
     *  which the anchor follows. */
    private static final int MARK_LSWITCH = 10;
    /** The bit of the mark of a following whose timer has halted. */
    private static final int MARK_DONE = 0x10;
    /** The flags of a row of pass 3b: a start of the gap, a count, a
     *  stop; bits 7 to 5 are those of the control column, and bit 0 a
     *  timer that counts at the row. */
    private static final int ROW_START = 8;
    private static final int ROW_COUNT = 0x10;
    private static final int ROW_STOP = 2;
    /** The list's count of a start the model has not read. */
    private static final int XN_START = -1;
    /** The bit of the list's count of a start's list. */
    private static final int XN_LIST = 0x40;
    /** The most entries a list records. */
    private static final int XN_MOST = 7;
    /** An entry of a select the row writes. */
    private static final int XC_SELECT = 0xFF;
    /** The square handler, a shape. */
    private static final int SQUARE = 0xFF;
    /** The first access of a frame's code to a select: none, or a write;
     *  a read is the select it reads, 0 or above. */
    private static final int NONE = -1;
    private static final int WRITE = -2;

    /** The armed start of a deferred start. */
    private record Armed(int source, int control, int cut, int map) {
    }

    /** An effect's record on the buffered core (buffer.S, equates.S). */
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
        /** The count of the pending start, once a row has written the
         *  running timer's rate. */
        int acn;
        /** Whose rate {@code sel} and {@code count} are: 0 the running
         *  timer's, 1 the pending start's, and -1 from a row that writes
         *  the rate while the start is pending, where {@code acn} is the
         *  start's count. At the switch it stays -1, with {@code count}
         *  the count the row kept and {@code key} the running rate, until
         *  a later row writes the count (equates.S, FX_ARATE). */
        int arate;
        /** The row the first tick of a following from a row reads. */
        long place;
    }

    /** The buffered core's model of the ticks and its frame code's
     *  accesses to each select (buffer.S, effect.S, deferred.S). */
    private static final class Following {
        final Song song;
        final long length;
        /** The player without the ring, at the play call of the frame
         *  being prepared. */
        final Plain plain;
        final boolean mapped;
        final boolean defers;
        final Record[] rec = new Record[4];
        final boolean[] mapE = new boolean[4];
        final boolean[] cutE = new boolean[4];
        /** Each effect that defers a start (FX_DEFERS): the model
         *  follows each row of it on a source that loops. */
        final boolean[] deferE = new boolean[4];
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
                // before its first start a timer is stopped at place 0,
                // its count unknown, FPH 0 (ymxr_minit)
                rec[e] = new Record();
                rec[e].mark = MARK_STOP;
                mapE[e] = mapped && (song.effects & Columns.MAPS) != 0
                        && (core.map() & 1 << e) != 0;
                cutE[e] = mapped && song.cutAt >= 0 && (song.effects & Columns.CUTS) != 0
                        && (core.cut() & 1 << e) != 0;
                deferE[e] = defers && (song.effects & Columns.DEFERS) != 0
                        && (core.defer() & 1 << e) != 0;
            }
            early = early(song);
            claims = song.owned();
        }

        /** WS_EARLY: a source that plays once has a marker before its last
         *  row in its last column (buffer.S, ymxr_minit). */
        static boolean early(Song song) {
            for (int s = 1; s < song.sources.length; s++) {
                Source source = song.sources[s];
                if (source == null || source.counted() || source.columns() == null
                        || source.repeat() != source.rows()) {
                    continue;
                }
                byte[][] columns = source.columns();
                byte[] last = columns[columns.length - 1];
                for (int r = 0; r < source.rows() - 1; r++) {
                    if ((last[r] & 0x80) != 0) {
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

        /** q of d cycles and the fraction {@code fr} / 65,536 after a row
         *  of pass 3b (ymxr_mqf): q of d, plus 1 where that frame's play
         *  call comes at most d cycles and the fraction on, and q + 1 is
         *  below 65,536. */
        long qf(long d, int fr) {
            long q = q(d);
            if (fr != 0 && q + 1 <= 65535 && (q + 1) * length <= d * 65536 + fr) {
                q++;
            }
            return q;
        }

        int stopRows(Record r) {
            Source source = song.sources[r.first];
            int rows = source == null ? 1 : source.rows();
            if (mapped && r.shape >= 4 && r.shape != SQUARE && r.crun != 0) {
                long[] fl = song.cuts[r.crun - 1];
                r.fstop = -1;
                return (int) (fl[1] - fl[0] + 1);
            }
            if (early) {
                int stop = rowsTo(r, rows - 1);
                r.fstop = stop;
                r.from = r.first;
                return stop + 1;
            }
            return rows;
        }

        /** The first row with a marker before {@code last} in the column
         *  of the running handler (buffer.S, ymxr_mrows). */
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

        /** The row that stops the timer of r from {@code place}, where
         *  WS_EARLY is set (buffer.S, ymxr_mstop): the first row from the
         *  place to the row before {@code last} whose marker is set in the
         *  column of the running handler, and otherwise {@code last}, also
         *  the row of a counted source and a square (rowsTo). */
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

        /** The following of the start of r from frame n (ymxr_mone): q,
         *  or -1 where the following ends; a halt in frame n leaves the
         *  select 0 and the mark 1 with {@link #MARK_DONE}. */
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
            int rows = stopRows(r);
            r.from = r.first;
            long d = (long) rows * r.period;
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

        /** The pass at the head of frame n's advance (ymxr_mfol), which
         *  follows the timer of a row of pass 3b in frame n - 1 from that
         *  row (ymxr_mnew). */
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

        /** The resolve of the record of effect e at frame n (ymxr_bres). */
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
                // the halt in frame n or before it clears the select: a
                // write of the frame's code, but in the resolve of the
                // recuts of a start the model has not read, which the
                // reads leave out (ymxr_bstl)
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

        /** A row of pass 3b on effect e at frame n, which changes a timer
         *  the model follows without a start (emits.S, ETAKE; buffer.S,
         *  ymxr_mtake): the timer at the row and {@code flags}, the
         *  row's, in the record. */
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

        /** Whether a count alone is the one the counting timer of effect e
         *  reloads already: the row changes no tick, and the record keeps
         *  its following (emits.S, ECOUNT). */
        boolean again(int e, int count) {
            Record r = rec[e];
            return r.count == count && r.sel != 0 && r.arate == 0;
        }

        /** A row of pass 3b that sets the control column k: its bits 7 to
         *  5 the flags (ETAKEK). */
        void controlRow(int e, int k, long n) {
            if ((k & 0x80) != 0) {
                timerRow(e, k & 0xE0, n);
            }
        }

        /** A start of source s with the control byte k below 0xE0, the gap
         *  (ETAKES, ymxr_mtakes): a row of pass 3b where s plays once,
         *  where s is a square or a source of one row after a source that
         *  plays once, and on an effect that defers a start where s is
         *  any source. Another start after a source that loops makes the
         *  mark 0. */
        void gapStart(int e, int s, int k, long n) {
            Source source = song.sources[s];
            Record r = rec[e];
            if (k >= 0xE0 || r.mark == 0) {
                return;
            }
            if (!deferE[e] && (source == null || source.columns() == null
                    || source.repeat() != source.rows()
                            && (loops(r) || !small(source)))) {
                if (loops(r)) {
                    r.mark = 0;
                }
                return;
            }
            timerRow(e, ROW_START | ((k & 0x80) != 0 ? k & 0xE0 : 0), n);
        }

        /** Whether the model counts the place of a source that loops. */
        static boolean loops(Record r) {
            return r.mark == MARK_LOOP || r.mark == MARK_LROW || r.mark == MARK_LSWITCH;
        }

        /** A square or a source of one row: one column, at most two rows,
         *  repeating to row 0 and not counted. */
        static boolean small(Source source) {
            return source.columns() != null && source.columns().length == 1
                    && !source.counted() && source.repeat() == 0 && source.rows() <= 2;
        }

        /** Row F of the running cut and the row that stops the timer
         *  (ymxr_mlast): the cut's F and L under a cut 1 to 127 on shapes
         *  4 to 10, and 0 and R - 1 otherwise. */
        long[] last(Record r) {
            if (mapped && r.crun != 0 && r.shape >= 4 && r.shape != SQUARE) {
                return song.cuts[r.crun - 1].clone();
            }
            return new long[] {0, song.rowsOf(r.first) - 1};
        }

        /** The row whose tick ends a pass of the running source, and its
         *  loop row, of a source that loops (ymxr_mend): rows 1 and 0 of
         *  a square, row 0 of a source of one row, under a running cut 1
         *  to 127 its L and the cut's loop row (cut.S, ymxr_xpass), and
         *  R - 1 and RR otherwise. */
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

        /** The timer of effect e at the play call of frame n, at a row of
         *  pass 3b (ymxr_mat): where it counts, the cycles to its next
         *  tick in FPH and FPHF, in 1 / 65,536 of a cycle, and the row
         *  that tick reads in FHALT; where it is stopped, the count in
         *  FPH and the place in FHALT. The mark is then MARK_ROW until
         *  the pass of frame n + 1; another source's start leaves the
         *  mark 0. MARK_LOOP counts as mark 1 and MARK_LROW as mark 3,
         *  the place folded into the loop past the first pass, at a start
         *  and on an effect that defers one at every row; another row leaves
         *  the mark 0. After a switch the timer counts from the anchor. */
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
                if (ra < 0 || ra > 65535) {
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

        /** The row the first tick of the following of r reads, from a row
         *  or a resolve (ymxr_mrow1): on the counted shapes the row the cut
         *  or the source ends at less J, plus 1, and otherwise the row's,
         *  since a marker before the last row can stop the timer. */
        long firstRow(Record r) {
            return r.shape >= 4 && r.shape != SQUARE ? last(r)[1] + r.fstop + 1 : r.place;
        }

        /** The record at a row of pass 3b, {@code counting} 1 where the
         *  timer counts. */
        void atRow(Record r, int counting) {
            r.rowf = counting;
            r.mark = MARK_ROW;
            leftHi += 4;
            if (defers) {
                r.aok = false;
            }
        }

        /** The following of the timer of r from a row of pass 3b in frame
         *  n - 1, at the pass of frame n (ymxr_mnew), in the order of
         *  SPEC.md 4.3: the stop, the reset or the select, the count, then
         *  the place. A counting timer has mark 3 from the row's frame,
         *  O = phi - T, J the rows from the place to the row that stops
         *  the timer, and the halt; on a source that loops it has
         *  MARK_LROW, J the rows from the place to the end of the pass,
         *  and no halt; a stopped timer has MARK_STOP, the
         *  count in FPH and the place in FHALT. Before the first start,
         *  source 0, the timer stays stopped at its place; a row that
         *  starts it there, or a select that starts a stopped timer at a
         *  count no row has written, FPH 0, ends the following. */
        void fresh(Record r, long n) {
            if (r.arate == 0) {
                following(r, n);
            } else if ((r.rowf & (0x40 | ROW_COUNT)) != 0) {
                following(r, n);
                r.arate = 0;
            } else {
                // the record's count is another than the running timer's
                // (ymxr_mnewr)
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

        /** The count a stop leaves on a counting timer whose next tick is
         *  w and the fraction fr past the play call: phi over the
         *  prescaler, rounded up, at least 1. */
        static long stopped(long w, int fr, int prescaler) {
            long c = ((fr != 0 ? w + 1 : w) + prescaler - 1) / prescaler & 0xFFFF;
            return c == 0 ? 1 : c;
        }

        /** A recut's read of the select where the record lists recuts
         *  (ymxr_bxsel): the select, or -1 or 7 where the recut joins the
         *  list. */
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
            // the select of a start the model has not read (ymxr_bxhead):
            // other than 0, the recut joins the list, whose testing entry
            // reads the timer at play, or the list resolves first, so the
            // read is left out of the reads, and 0 is a read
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

        /** BXROOM: whether a list records the recut of r. */
        boolean room(Record r) {
            if (r.cut == 0 && r.crun == 0) {
                return false;
            }
            return r.shape >= 4 && r.shape != SQUARE;
        }

        /** JCLASS: -1 where the recut leaves the counted handler of one
         *  column, 7 otherwise. */
        int joins(Record r) {
            return r.run == 0 && (r.shape == 4 || r.shape == 7) ? -1 : 7;
        }

        /** A select the row writes where the record lists recuts
         *  (ymxr_bxrun). */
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

        /** A recut of a source the model follows, listed (ymxr_bfol); a
         *  recut of a source that loops is a row of pass 3b on an effect
         *  that defers a start, and makes the mark 0 on another. */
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
                // from the anchor: frame AS + 1, AO, and AR complemented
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

        /** A recut of a running timer (ymxr_brecut). */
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

        /** The handler a start of source s selects (lookup_kinds.S): under
         *  a cut 1 to 127 a counted one, for a square and a source of one
         *  row as well (cut.S, ymxr_kone). */
        int shape(Record r, int s) {
            Source source = song.sources[s];
            if (source == null || source.columns() == null) {
                return 0;
            }
            int columns = source.columns().length;
            boolean counted = source.counted();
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

        /** A start of source s (emits.S, EMARK and EHEAD; buffer.S,
         *  ymxr_mlstart). The model follows copy from frame on an effect
         *  that defers a start. */
        void start(int e, int s, int k, long n) {
            Record r = rec[e];
            r.first = s;
            r.shape = shape(r, s);
            Source source = song.sources[s];
            if (k >= 0xE0 && !song.playsOnce(s)
                    && (deferE[e] || source != null && source.columns() != null)) {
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

        /** The frame code of effect e in the row (effect.S, EFFECT). */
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
                // the row's read of the record, where the switch has come,
                // no start is armed or the model does not predict the
                // switch (BCSOME)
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
                    } else if (mapped && (k & 0x80) == 0 && r.mark == RECUTS) {
                        resolve(e, n);
                    }
                    if ((x & 0x80) != 0 && cutE[e]) {
                        r.cut = x & 0x7F;
                    }
                    if (cutE[e]) {
                        r.crun = r.cut;
                    }
                    if ((m & 0x80) != 0 && mapE[e]) {
                        r.map = m & 0x7F;
                    }
                    if (mapE[e]) {
                        r.run = r.map;
                    }
                    start(e, source, k, n);
                }
            } else {
                if (cutE[e] && (x & 0x80) != 0) {
                    recut(e, x, k, n);
                }
                if (mapE[e] && (m & 0x80) != 0) {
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
                    if (count != 0 || (k & 0x10) != 0) {
                        if (r.mark == MARK_ROW) {
                            r.rowf |= ROW_COUNT;
                        }
                        count(r, count);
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

        /** A count the row writes without a control byte, other than the
         *  one the counting timer reloads (emits.S, ECOUNT). */
        void countRow(int e, long n) {
            Record r = rec[e];
            if (r.pending != 0) {
                pendRow(r);
                return;
            }
            timerRow(e, ROW_COUNT, n);
            r.aok = false;
        }

        /** The count the row writes: the running timer's where a start is
         *  pending. */
        void count(Record r, int count) {
            r.count = count;
            if (r.pending != 0) {
                r.acount = count;
            }
        }

        /** A row that writes the running timer's rate while a start is
         *  pending, before its writes: the record keeps the count of the
         *  start (ymxr_mprow). */
        void pendRow(Record r) {
            if (r.arate >= 0) {
                r.acn = r.count;
                r.arate = -1;
            }
        }

        /** The anchor of a start at the frame (ymxr_banchor). */
        void anchor(int e, int k, long n) {
            Record r = rec[e];
            if (k >= 0xE0) {
                r.aok = true;
                return;
            }
            r.aok = false;
            if (mapped && (k & 0x80) == 0 && r.mark == RECUTS) {
                resolve(e, n);
            }
        }

        /** A row that acts on an effect with a start pending (ymxr_pend):
         *  the start dropped where {@code drop} is set, and the running
         *  timer followed from frame n's play call. */
        void pend(int e, boolean drop, long n) {
            if (drop) {
                rec[e].arate = 0;
                if (rec[e].pending == 0xFF) {
                    dropped(e, n);
                }
                rec[e].pending = 0;
                rec[e].armed = null;
                if (mapped) {
                    xpend &= ~(1 << e);
                }
            }
        }

        /** The running timer of effect e where frame n drops the start
         *  pending on it (ymxr_mdrop): the record as after a switch, the
         *  anchor at frame n's play call, tick 1 the timer's next tick, and
         *  the key the running rate, since the record's count is the
         *  start's. */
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

        /** A deferred start (ymxr_arm): whether it is armed; false where the
         *  timer is stopped and the start is at the frame. */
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
                    // the anchor out of the following (ymxr_manch)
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

        /** A sync's busy voices, where the row syncs one (sync.S,
         *  SBUSY). */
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

        /** Copy from frame's read of the records (play.S, ymxr_cread). */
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

        /** The test of one effect a frame for its handler of copy from
         *  frame (buffer.S, ymxr_bcxon). */
        void copyTest(long n) {
            if (song.copy < 0 || xnew == 0) {
                return;
            }
            if ((xnew & 0x80) != 0) {
                xnew &= 0x7F;
                return;
            }
            if (defers && mapped && xpend != 0) {
                // a start pending in the player without the ring: the
                // four tested again, and no effect aimed in the frame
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
                if (entry.restore()) {
                    claims &= ~(1 << i);
                } else {
                    claims |= 1 << i;
                    if (mapped && rec[i].mark == RECUTS) {
                        stop(i, n);
                    }
                    write(i, 0);
                }
            }
        }

        /** The switch of the start armed on effect e, which a tick made in
         *  frame n - 1, {@code now} cycles past its play call, the armed
         *  source's next tick at row {@code place}: the record the armed
         *  start's, and its source followed where it plays once (buffer.S,
         *  ymxr_mperf). */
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
            r.shape = shape(r, r.first);
            r.pending = 0;
            r.armed = null;
            r.mark = 0;
            dirty = true;
            int kept = r.count;
            boolean rate = r.arate < 0;
            r.arate = 0;
            if (rate) {
                // a row wrote the rate while the start was pending, whose
                // count and select are the start's (ymxr_mperfr)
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

        /** Frame n: the switches the ticks of frame n - 1 made, the pass,
         *  then the frame code of {@code row}, -1 past the end of a tune
         *  that plays once; the first access of the frame's code to each
         *  select in {@link #first}. */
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
