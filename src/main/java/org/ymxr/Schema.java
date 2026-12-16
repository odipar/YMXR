package org.ymxr;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.IntStream;
import org.ymxs.Chip;
import org.ymxs.Tunes;
import org.ymxs.YMXS.Change;
import org.ymxs.YMXS.Cut;
import org.ymxs.YMXS.Operation;
import org.ymxs.YMXS.Prescaler;
import org.ymxs.YMXS.Register;
import org.ymxs.YMXS.Row;
import org.ymxs.YMXS.SetTone;
import org.ymxs.YMXS.Source;
import org.ymxs.YMXS.Start;
import org.ymxs.YMXS.Stop;
import org.ymxs.YMXS.Target;
import org.ymxs.YMXS.Timer;
import org.ymxs.YMXS.Transformation;
import org.ymxs.YMXS.Voice;

/**
 * Encodes YMXS tune data as YMXR columns (doc/ymxs.md). Every converter
 * uses this stage after constructing a YMXS tune. Register writes
 * follow the row; effect columns are omitted when the player can reuse
 * kept values.
 *
 * <p>Transformation lookups are optional. Identity-only tunes use
 * version 9. Version 10 permits a lookup on the target's last value
 * alone. Kept, running and pending mappings are tracked separately
 * because a deferred start can change the running mapping between
 * frames (SPEC.md 6, rule 2(g)). Version 11 adds the cut columns and the
 * cut index, whose kept, running and pending cuts follow the same rules
 * (rule 2(i)). Version 12 adds copy from frame, source S after the tables
 * (SPEC.md 3.1.7).
 *
 * <p>A start runs with the target, the prescaler, the count and the parts
 * its timer keeps after its row (YMXS, SPEC.md 1.7), and in a tune that
 * repeats, a value a start leaves may differ between the first pass and
 * the loop. The select, the count and the mapping of one value in every
 * pass are written as a start that sets them; a start leaves the column of
 * a field of two values unset, and the target column wherever it leaves
 * the target, and the columns are read back in both passes to verify that
 * the player keeps the value YMXS keeps there.
 */
final class Schema {

    /** The effect each timer runs, SPEC.md 2.3: A, D, B, C. */
    private static final Timer[] TIMERS = {Timer.A, Timer.D, Timer.B, Timer.C};

    /**
     * Encoded columns, sources in first-start order and frame rate.
     * Columns also includes the optional transformation tables (SPEC.md
     * 3.1, 3.4).
     */
    record Made(Columns columns, Sources sources, int rate) {
    }

    private Schema() {
    }

    /** {@code tune} as columns and sources, the line of an error numbering
     *  a row of the tune. */
    static Made of(org.ymxs.YMXS.Tune tune) {
        return of(new Padding.Padded(tune, IntStream.range(0, Tunes.rows(tune).size())
                .toArray()));
    }

    /**
     * Encodes a padded tune as columns and sources. Padding records the
     * original structure row for each output row, or -1 for an added
     * row; diagnostics use original row numbers (SPEC.md 6.5).
     *
     * <p>A row selecting a transformation produces version 10.
     * Identity-only rows produce version 9, without mapping columns or
     * tables.
     *
     * @throws IllegalArgumentException for an unencodable structure:
     * excess sources or transformations, count outside byte range,
     * lookup before the last target value, unsupported target,
     * incompatible shared-source markers or setR7 use, a source value or
     * lookup key outside the encoded range, or a value a start leaves to
     * its timer that differs between the first pass and the loop where
     * the player keeps another
     */
    static Made of(Padding.Padded padded) {
        org.ymxs.YMXS.Tune tune = padded.tune();
        List<Row> rows = Tunes.rows(tune);
        int size = rows.size();
        int repeat = tune.table().repeat().orElse(size);
        int[] frames = padded.frames();
        Passes passes = Passes.of(rows, repeat);
        targets(rows, passes, frames);
        // Sources are numbered in first-start order, and copy from frame is
        // source S, after the tables (SPEC.md 3.1.5, 3.1.7).
        List<Integer> started = started(rows);
        List<Source> sources = new ArrayList<>();
        for (int number : started) {
            sources.add(tune.sources().get(number - 1));
        }
        int count = sources.size() + (copies(rows) ? 1 : 0);
        if (count > Sources.MOST) {
            throw new IllegalArgumentException("the tune runs " + count
                    + " sources, and a source column numbers " + Sources.MOST);
        }
        // The transformations a part selects, in the order of the tune's
        // list. Version 10 includes them; version 9 omits them (SPEC.md
        // 3.4.1).
        List<Integer> used = used(rows);
        List<Transformation> list = new ArrayList<>();
        for (int number : used) {
            list.add(tune.transformations().get(number - 1));
        }
        Set<Timer> timers = Tunes.timers(tune);
        // Cuts are numbered in first-use order, row order then timer order
        // A to D; a start under the whole table of its source selects cut 0
        // (SPEC.md 3.5.1).
        List<Cut> cuts = cuts(tune, rows, timers);
        syncCuts(tune, rows, passes, frames);
        if (cuts.size() > Columns.MOST_CUTS) {
            throw new IllegalArgumentException("the tune cuts through " + cuts.size()
                    + " cuts, and a cut column numbers " + Columns.MOST_CUTS);
        }
        // The counted handler counts a cut's rows in a word (SPEC.md section 8).
        for (Cut cut : cuts) {
            int length = cut.last() - cut.first() + 1;
            if (length > Columns.MOST_COUNTED_ROWS) {
                throw new IllegalArgumentException("the tune cuts rows " + cut.first() + " to "
                        + cut.last() + ", " + length + " rows, and a cut is "
                        + Columns.MOST_COUNTED_ROWS + " rows at most");
            }
        }
        Kept kept = new Kept(tune, rows, passes, used, timers, cuts);
        // Ignore remaps on timers outside the tune. The
        // transformation-count limit applies only when an encoded start
        // or remap uses a lookup (SPEC.md 6, rule 2(a)).
        if (kept.transforms() && list.size() > Columns.MOST_TRANSFORMATIONS) {
            throw new IllegalArgumentException("the tune maps through " + list.size()
                    + " transformations, and a mapping column numbers "
                    + Columns.MOST_TRANSFORMATIONS);
        }
        boolean[] synced = synced(rows, passes);
        byte[][] column = new byte[Columns.WHOLE][size];
        int effects = 0;
        for (int f = 0; f < size; f++) {
            // The wrap preserves player state. Write targets again
            // after the repeat row, restore mappings for effects using
            // lookups, and restore rate values that differ from the end
            // of the tune (SPEC.md 6, rules 2(g), 4(e)).
            if (f == repeat) {
                kept.wrap();
            }
            Row row = rows.get(f);
            byte[] out = new byte[Columns.WHOLE];
            registers(row, out);
            syncs(row, out);
            lengths(passes, f, synced, out, frames[f]);
            for (Map.Entry<Timer, Operation> one : Tunes.operations(row).entrySet()) {
                int i = effect(one.getKey());
                effects |= kept.encode(out, i, one.getKey(), one.getValue(), f, frames[f],
                        started, sources.size());
            }
            for (int c = 0; c < Columns.WHOLE; c++) {
                column[c][f] = out[c];
            }
        }
        verify(column, repeat, kept.relies);
        // The claim list: the claims and the restores of the explicit
        // timers, and each effect it names among the effects used (SPEC.md
        // 3.3, 3.6).
        Claims claims = Claims.of(rows, repeat);
        effects |= claims.effects();
        // A table has a group of four columns where the tune uses it: the
        // mapping columns where a row selects a transformation, and the cut
        // columns where a row selects a cut 1 to 127, after the mapping
        // columns; and the three sync length columns after both where a row
        // has a sync length above 1 (SPEC.md 1.12.2, 3.3.5).
        boolean maps = selects(column, Columns.MAPPING);
        boolean cutting = selects(column, Columns.CUT);
        boolean lengths = lengthy(column);
        byte[][] table = new byte[Columns.C + (maps ? 4 : 0) + (cutting ? 4 : 0)
                + (lengths ? 3 : 0)][];
        int at = 0;
        for (int c = 0; c < Columns.WHOLE; c++) {
            if (c < Columns.C || maps && c >= Columns.MAPPING && c < Columns.CUT
                    || cutting && c >= Columns.CUT && c < Columns.LENGTH
                    || lengths && c >= Columns.LENGTH) {
                table[at++] = column[c];
            }
        }
        Columns columns = new Columns(table, repeat,
                effects | (maps ? Columns.MAPS : 0) | (cutting ? Columns.CUTS : 0)
                        | (any(synced) || lengths ? Columns.SYNCS : 0)
                        | (lengths ? Columns.LENGTHS : 0),
                maps ? tables(list) : List.of(), cutting ? cuts : List.of(), claims);
        return new Made(columns, new Sources(sources(sources,
                markers(rows, passes, started, sources))), tune.rate());
    }

    /**
     * The values each timer keeps after each row, and the sync length of
     * each voice after each row, in the first pass and in the loop (YMXS,
     * SPEC.md 1.6, 1.7). The loop's values at a row before the repeat row
     * are the first pass's; from the repeat row on, they begin at the
     * values after the last row of the first pass. A third pass begins at
     * the values after the last row of the loop, which are those after the
     * last row of the first pass, so it has the loop's values.
     */
    private record Passes(List<Map<Timer, Tunes.Kept>> first,
                          List<Map<Timer, Tunes.Kept>> loop,
                          int[][] lengths, int[][] loopLengths) {

        static Passes of(List<Row> rows, int repeat) {
            int size = rows.size();
            List<Map<Timer, Tunes.Kept>> first = Tunes.kept(rows);
            List<Map<Timer, Tunes.Kept>> loop = new ArrayList<>(first);
            int[][] lengths = new int[size][];
            int[] now = new int[Voice.values().length];
            Arrays.fill(now, Tunes.FIRST_STEPS);
            for (int f = 0; f < size; f++) {
                now = steps(rows.get(f), now);
                lengths[f] = now;
            }
            int[][] loopLengths = lengths.clone();
            if (repeat < size) {
                Map<Timer, Tunes.Kept> kept = new EnumMap<>(first.get(size - 1));
                now = lengths[size - 1];
                for (int f = repeat; f < size; f++) {
                    for (Map.Entry<Timer, Operation> one
                            : rows.get(f).operations().entrySet()) {
                        kept.put(one.getKey(), of(kept, one.getKey()).after(one.getValue()));
                    }
                    loop.set(f, new EnumMap<>(kept));
                    now = steps(rows.get(f), now);
                    loopLengths[f] = now;
                }
            }
            return new Passes(first, loop, lengths, loopLengths);
        }

        /** The values {@code timer} keeps in {@code kept}, which has every
         *  timer. */
        static Tunes.Kept of(Map<Timer, Tunes.Kept> kept, Timer timer) {
            return Objects.requireNonNull(kept.get(timer));
        }

        /** The sync length of each voice after {@code row}, {@code before}
         *  the lengths before it. */
        private static int[] steps(Row row, int[] before) {
            int[] out = new int[before.length];
            for (Voice voice : Voice.values()) {
                out[voice.ordinal()] = Tunes.steps(row, voice, before[voice.ordinal()]);
            }
            return out;
        }

        /** The values {@code timer} keeps after row {@code f}, the first
         *  pass's and then the loop's where the two differ. */
        List<Tunes.Kept> after(int f, Timer timer) {
            return after(f, timer, kept -> kept);
        }

        /** The values of {@code field} after row {@code f} on {@code timer},
         *  the first pass's and then the loop's where the two differ. */
        <T> List<T> after(int f, Timer timer, Function<Tunes.Kept, T> field) {
            T once = field.apply(of(first.get(f), timer));
            T again = field.apply(of(loop.get(f), timer));
            return once.equals(again) ? List.of(once) : List.of(once, again);
        }

        /** The targets a start at row {@code f} on {@code timer} runs on,
         *  the first pass's and then the loop's where the two differ. A
         *  start where the timer keeps no target is an error of the
         *  structure (YMXS, SPEC.md 1.11), which the tools report before
         *  this reads it. */
        List<Target> targets(int f, Timer timer) {
            return after(f, timer, kept -> kept.target().orElseThrow());
        }
    }

    /** The source numbers the rows start, 1 upward, in the order a row
     *  first starts each: row order, then timer order A to D (SPEC.md
     *  3.1.5). */
    private static List<Integer> started(List<Row> rows) {
        List<Integer> out = new ArrayList<>();
        for (Row row : rows) {
            for (Operation one : Tunes.operations(row).values()) {
                if (one instanceof Start start && start.source() != Tunes.FRAME
                        && !out.contains(start.source())) {
                    out.add(start.source());
                }
            }
        }
        return out;
    }

    /** The transformation numbers a part of a start or a change selects, 1
     *  upward, in the order of the tune's list. */
    private static List<Integer> used(List<Row> rows) {
        Set<Integer> out = new TreeSet<>();
        for (Row row : rows) {
            for (Operation one : row.operations().values()) {
                for (int part : Tunes.mapping(one).values()) {
                    if (part != Tunes.IDENTITY) {
                        out.add(part);
                    }
                }
            }
        }
        return List.copyOf(out);
    }

    /** Whether a row starts copy from frame (SPEC.md 3.1.7). */
    private static boolean copies(List<Row> rows) {
        for (Row row : rows) {
            for (Operation one : row.operations().values()) {
                if (one instanceof Start start && start.source() == Tunes.FRAME) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Whether a target is a target of a sync this version plays, 25 to
     *  27 (SPEC.md 2.1). */
    private static boolean isSync(Target target) {
        return target instanceof SetTone tone && tone.sync();
    }

    /** Targets 28 to 30, the voice targets of a sync, are left to a later
     *  version of the player (SPEC.md section 8): a start on one in either
     *  pass is an error of the writer. */
    private static void targets(List<Row> rows, Passes passes, int[] frames) {
        for (int f = 0; f < rows.size(); f++) {
            for (Map.Entry<Timer, Operation> one : Tunes.operations(rows.get(f)).entrySet()) {
                if (!(one.getValue() instanceof Start)) {
                    continue;
                }
                for (Target on : passes.targets(f, one.getKey())) {
                    if (Tunes.number(on) >= Columns.MARKER.length) {
                        throw new IllegalArgumentException("row " + frames[f] + ": Timer "
                                + one.getKey() + " starts on " + Tunes.name(on)
                                + ", and the player has no routine for targets "
                                + Columns.MARKER.length + " to " + Tunes.LAST_TARGET);
                    }
                }
            }
        }
    }

    /** A target of a sync under a cut or deferred is a later version's
     *  (SPEC.md rule 2(k), section 8): a start on one under a cut other than
     *  the whole table of its source, a change of the cut of a timer whose
     *  last start is on one, and a deferred start on one. */
    private static void syncCuts(org.ymxs.YMXS.Tune tune, List<Row> rows, Passes passes,
                                 int[] frames) {
        Map<Timer, List<Target>> runs = new EnumMap<>(Timer.class);
        for (int f = 0; f < rows.size(); f++) {
            int at = frames[f];
            for (Map.Entry<Timer, Operation> one : Tunes.operations(rows.get(f)).entrySet()) {
                Operation operation = one.getValue();
                List<Target> on = operation instanceof Start
                        ? passes.targets(f, one.getKey())
                        : runs.getOrDefault(one.getKey(), List.of());
                for (Target target : on) {
                    if (!isSync(target)) {
                        continue;
                    }
                    if (operation instanceof Start start && !whole(tune, start)
                            || operation instanceof Change change && change.cut().isPresent()) {
                        throw new IllegalArgumentException("row " + at + ": "
                                + Tunes.name(target) + " runs under a cut, which this version"
                                + " leaves to a later one (SPEC.md section 8)");
                    }
                    if (operation instanceof Start start && start.deferred()) {
                        throw new IllegalArgumentException("row " + at + ": "
                                + Tunes.name(target) + " starts deferred, which this version"
                                + " leaves to a later one (SPEC.md section 8)");
                    }
                }
                if (operation instanceof Start) {
                    runs.put(one.getKey(), on);
                }
            }
        }
    }

    /** Whether a start runs under the whole table of its source: it has no
     *  cut, or its cut is rows 0 to R - 1 (YMXS, SPEC.md 3.7.1). */
    private static boolean whole(org.ymxs.YMXS.Tune tune, Start start) {
        return Tunes.cut(tune, start).equals(new Cut(0, Tunes.size(tune, start.source()) - 1));
    }

    /** Whether any value of {@code values} is true. */
    private static boolean any(boolean[] values) {
        for (boolean one : values) {
            if (one) {
                return true;
            }
        }
        return false;
    }

    /** The voices a row syncs at its frame or a start on a target of a
     *  sync syncs, in voice order: the voices whose sync length a frame or
     *  a tick reads (SPEC.md 1.12, 3.3.5). */
    private static boolean[] synced(List<Row> rows, Passes passes) {
        boolean[] out = new boolean[Voice.values().length];
        for (int f = 0; f < rows.size(); f++) {
            for (Voice voice : rows.get(f).syncs()) {
                out[voice.ordinal()] = true;
            }
            for (Map.Entry<Timer, Operation> one : rows.get(f).operations().entrySet()) {
                if (!(one.getValue() instanceof Start)) {
                    continue;
                }
                for (Target on : passes.targets(f, one.getKey())) {
                    if (on instanceof SetTone tone && tone.sync()) {
                        out[tone.voice().ordinal()] = true;
                    }
                }
            }
        }
        return out;
    }

    /**
     * Whether any row sets one of the four columns from {@code first} to a
     * number 1 to 127, a transformation or a cut (SPEC.md 3.3.5).
     */
    private static boolean selects(byte[][] column, int first) {
        for (int c = first; c < first + 4; c++) {
            for (byte one : column[c]) {
                if ((one & 0x80) != 0 && (one & 0x7F) != 0) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * The cuts the rows select, in first-use order: row order, then timer
     * order A to D. A start under a cut other than the whole table of its
     * source selects one, and so does a change of the cut on a timer of the
     * tune; two cuts of the same rows are one (SPEC.md 3.5.1).
     */
    private static List<Cut> cuts(org.ymxs.YMXS.Tune tune, List<Row> rows, Set<Timer> timers) {
        List<Cut> out = new ArrayList<>();
        for (Row row : rows) {
            for (Map.Entry<Timer, Operation> one : Tunes.operations(row).entrySet()) {
                Cut cut = null;
                if (one.getValue() instanceof Start start && !whole(tune, start)) {
                    cut = Tunes.cut(tune, start);
                } else if (one.getValue() instanceof Change change
                        && timers.contains(one.getKey())) {
                    cut = change.cut().orElse(null);
                }
                if (cut != null && !out.contains(cut)) {
                    out.add(cut);
                }
            }
        }
        return out;
    }

    /**
     * Lookup tables in transformation-number order, with key k at entry
     * k (SPEC.md 3.4.1).
     */
    private static List<byte[]> tables(List<Transformation> list) {
        List<byte[]> out = new ArrayList<>();
        for (Transformation one : list) {
            byte[] entries = new byte[one.entries().size()];
            for (int k = 0; k < entries.length; k++) {
                entries[k] = (byte) (int) one.entries().get(k);
            }
            out.add(entries);
        }
        return out;
    }

    /** No deferred start is pending on the timer. */
    private static final int NONE = -2;

    /** A value the writer leaves open: the player may keep one of
     *  several. */
    private static final int OPEN = -1;

    /** A timer idle in every pass: before its first start, or after a
     *  stop (YMXS, SPEC.md 6.2 c). */
    private static final int IDLE = 0;

    /** A timer a start has started in every pass, and no stop has stopped
     *  since: it runs, or its source that plays once has run out. */
    private static final int RUNS = 1;

    /** A timer idle in one pass and started in the other. */
    private static final int MIXED = 2;

    /**
     * The rate the rows leave each effect (rule 4(e)): the kept select and
     * count, each OPEN where the rows leave it open, after a deferred start
     * or at the repeat row, the rate a deferred start can still set,
     * whether the timer is known to be counting, and whether it is idle.
     */
    private static final class Rate {

        final int[] select = new int[4];
        final int[] count = new int[4];
        /** Whether the timer is known to be counting: a start sets it
         *  where the source it runs repeats, and a stop clears it. */
        final boolean[] counting = new boolean[4];
        /** IDLE, RUNS or MIXED. */
        final int[] idle = new int[4];
        /** The select and the count of the last deferred start, which the
         *  tick of its switch sets (4.8), NONE after a start at its frame
         *  and OPEN where the passes differ. The rows leave that tick open,
         *  so both remain to the next start. */
        final int[] pendingSelect = new int[4];
        final int[] pendingCount = new int[4];

        Rate() {
            Arrays.fill(pendingSelect, NONE);
            Arrays.fill(pendingCount, NONE);
        }

        /**
         * A start on effect {@code i} at the select {@code now} and the
         * count {@code rate}, either OPEN where the passes differ. A start
         * sets the select and the count, and sets the flag where its source
         * repeats. Until the tick that performs a deferred start the timer
         * counts at the rate of the effect before it, apart from the rate
         * a row keeps, so a deferred start opens the select and the count
         * and clears the flag: the next row that sets a rate sets both
         * columns (4.8). {@code pends} is whether the start can be pending
         * after its row: a deferred start on an idle timer is performed at
         * its frame.
         */
        void start(int i, boolean deferred, boolean pends, int now, int rate,
                   boolean repeats) {
            select[i] = deferred ? OPEN : now;
            count[i] = deferred ? OPEN : rate;
            pendingSelect[i] = pends ? now : NONE;
            pendingCount[i] = pends ? rate : NONE;
            counting[i] = !deferred && repeats;
            idle[i] = RUNS;
        }

        /** A change on effect {@code i}: on a timer that runs, the select
         *  and the count it has, each OPEN where a deferred start can still
         *  set another: the timer counts at the change's until the switch
         *  and at the start's from it. A change on an idle timer sets the
         *  values YMXS keeps and leaves the timer idle, and the row leaves
         *  the rate columns unset (YMXS, SPEC.md 4.3). */
        void change(int i, Change change) {
            if (idle[i] == IDLE) {
                return;
            }
            if (change.prescaler().isPresent()) {
                select[i] = known(select(change.prescaler().get()), pendingSelect[i]);
            }
            if (change.count().isPresent()) {
                count[i] = known(change.count().getAsInt(), pendingCount[i]);
            }
        }

        private static int known(int value, int pending) {
            return pending == NONE || pending == value ? value : OPEN;
        }

        /** A stop on effect {@code i}: the timer is idle. */
        void stop(int i) {
            counting[i] = false;
            idle[i] = IDLE;
        }

        /** The repeat row: the select and the count, each open where its
         *  value before the repeat row differs from its value after the
         *  last row, {@code last}, the flag cleared where it differs from
         *  the flag there, and the timer MIXED where it is idle before the
         *  repeat row and started after the last row, or the other way. A
         *  value equal to it keeps its value: the second pass starts from
         *  that value, as the first does. The rate of a deferred start
         *  before the repeat row or after it remains, OPEN where the two
         *  differ. */
        void wrap(Rate last) {
            for (int i = 0; i < 4; i++) {
                if (select[i] != last.select[i]) {
                    select[i] = OPEN;
                }
                if (count[i] != last.count[i]) {
                    count[i] = OPEN;
                }
                pendingSelect[i] = either(pendingSelect[i], last.pendingSelect[i]);
                pendingCount[i] = either(pendingCount[i], last.pendingCount[i]);
                if (counting[i] != last.counting[i]) {
                    counting[i] = false;
                }
                if (idle[i] != last.idle[i]) {
                    idle[i] = MIXED;
                }
            }
        }

        private static int either(int one, int other) {
            return one == NONE || one == other ? other : other == NONE ? one : OPEN;
        }
    }

    /** A column a start leaves unset where its value differs between the
     *  first pass and the loop: the player then reads the value it keeps,
     *  which {@link #verify} reads back in both passes. */
    private enum Field { TARGET, SELECT, COUNT, MAPPING }

    /** A start at row {@code f} on effect {@code i} that leaves the column
     *  of {@code field} unset, the value YMXS keeps there in the first pass
     *  and in the loop, what the line of an error calls the value, and the
     *  row {@code at} of that line. */
    private record Rely(int f, int i, Timer timer, Field field, int first, int loop,
                        String name, int at) {
    }

    /**
     * Tracks kept target, select, count and mapping per effect, plus
     * information needed to omit redundant writes. OPEN marks a value
     * not determined by the rows. Running and pending mappings differ
     * from the kept mapping after deferred operations (SPEC.md 6, rule
     * 2(g)).
     */
    private static final class Kept {

        final int[] target = new int[4];
        /** The kept select, count, counting flag and idle state, as the
         *  rows read so far leave them. */
        final Rate rate = new Rate();
        /** The same after the last row of the first pass, which the repeat
         *  row reads (rule 4(e)). */
        final Rate last = new Rate();
        /**
         * Mapping reused by later starts, initially 0 for identity
         * (SPEC.md 1.10.3).
         */
        final int[] mapping = new int[4];
        /**
         * Mapping used by current ticks, or OPEN when a deferred start
         * may have installed a different mapping between frames.
         */
        final int[] running = new int[4];
        /**
         * Captured mapping of a possibly pending start, NONE when
         * absent, or OPEN after the wrap.
         */
        final int[] pending = new int[4];
        /**
         * Whether an encoded start or remap on this effect uses a
         * transformation.
         */
        final boolean[] maps = new boolean[4];
        /** Whether the effect's timer is a timer of the tune, which a row
         *  starts a source on (YMXS, SPEC.md 1.10). */
        final boolean[] claimed = new boolean[4];
        /**
         * The targets the effect may run on: those of the latest start, and
         * also those of the start before it while a deferred start may be
         * pending; before the first start, those of the first start. A
         * change of the mapping is read against them.
         */
        final List<List<Target>> runs = new ArrayList<>();
        final org.ymxs.YMXS.Tune tune;
        final Passes passes;
        /** The transformation numbers of the tune a part selects, mapping
         *  number n at n - 1 (SPEC.md 3.4.1). */
        final List<Integer> used;
        /** The cut index, cut n at n - 1 (SPEC.md 3.5.1). */
        final List<Cut> cuts;
        /** The cut reused by later starts, the cut current ticks read
         *  under, and a pending start's captured cut, as the mappings above
         *  (rule 2(i)). */
        final int[] cut = new int[4];
        final int[] cutRunning = new int[4];
        final int[] cutPending = new int[4];
        /** Whether a start or a change of the cut on this effect runs under
         *  a cut 1 to 127, which opens its three cuts at the repeat row. */
        final boolean[] cutting = new boolean[4];
        /** The columns starts leave unset that {@link #verify} reads back. */
        final List<Rely> relies = new ArrayList<>();

        Kept(org.ymxs.YMXS.Tune tune, List<Row> rows, Passes passes, List<Integer> used,
             Set<Timer> timers, List<Cut> cuts) {
            this.tune = tune;
            this.passes = passes;
            this.used = used;
            this.cuts = cuts;
            Arrays.fill(target, OPEN);
            Arrays.fill(pending, NONE);
            Arrays.fill(cutPending, NONE);
            for (int i = 0; i < 4; i++) {
                runs.add(List.of());
            }
            for (Timer timer : timers) {
                claimed[effect(timer)] = true;
            }
            for (int f = 0; f < rows.size(); f++) {
                for (Map.Entry<Timer, Operation> one
                        : Tunes.operations(rows.get(f)).entrySet()) {
                    int i = effect(one.getKey());
                    Tunes.Kept first = Passes.of(passes.first().get(f), one.getKey());
                    switch (one.getValue()) {
                        case Start start -> {
                            // Idle in the first pass, the timer can run
                            // in the loop.
                            last.start(i, start.deferred(), start.deferred(),
                                    select(first.prescaler().orElseThrow()),
                                    first.count().orElseThrow(),
                                    Tunes.repeats(tune, start.source()));
                            for (Tunes.Kept after : passes.after(f, one.getKey())) {
                                Target on = after.target().orElseThrow();
                                maps[i] |= !Tunes.isIdentity(after.parts(on));
                            }
                            if (runs.get(i).isEmpty()) {
                                runs.set(i, passes.targets(f, one.getKey()));
                            }
                        }
                        case Change change -> {
                            last.change(i, change);
                            if (claimed[i]) {
                                maps[i] |= !Tunes.isIdentity(List.copyOf(
                                        change.mapping().values()));
                            }
                        }
                        case Stop ignored -> last.stop(i);
                    }
                    cutting[i] |= value(i, one.getValue()) > 0;
                }
            }
        }

        /**
         * Whether an encoded start or remap uses a transformation. Its
         * first selection requires version 10 (SPEC.md 3.3.5).
         */
        boolean transforms() {
            return any(maps);
        }

        /**
         * Restores required writes at the repeat row. Open targets and
         * all three mapping values for effects using lookups;
         * identity-only effects retain mapping 0. Open rate values only
         * when the end state differs from the state before the repeat
         * row (SPEC.md 6, rules 2(g), 4(e)).
         */
        void wrap() {
            Arrays.fill(target, OPEN);
            rate.wrap(last);
            for (int i = 0; i < 4; i++) {
                if (maps[i]) {
                    mapping[i] = OPEN;
                    running[i] = OPEN;
                    pending[i] = OPEN;
                }
                if (cutting[i]) {
                    cut[i] = OPEN;
                    cutRunning[i] = OPEN;
                    cutPending[i] = OPEN;
                }
            }
        }

        /** The cut number a start or a change of the cut on effect i
         *  selects: 0 for a start under the whole table of its source, the
         *  number of its cut otherwise, and -1 for every other operation and
         *  a change on a timer outside the tune (rule 2(i)). */
        int value(int i, Operation operation) {
            if (operation instanceof Start start) {
                return whole(tune, start) ? 0 : cuts.indexOf(Tunes.cut(tune, start)) + 1;
            }
            if (operation instanceof Change change && change.cut().isPresent()
                    && claimed[i]) {
                int at = cuts.indexOf(change.cut().get());
                return at < 0 ? -1 : at + 1;
            }
            return -1;
        }

        /**
         * Encodes one operation into effect i's four columns and its
         * mapping and cut columns, returning the bits of the effects used it
         * sets. {@code f} is the row of the padded tune, {@code at} the
         * original structure row for diagnostics, {@code started} the source
         * numbers in first-start order and {@code tables} their count.
         */
        int encode(byte[] out, int i, Timer timer, Operation operation, int f, int at,
                   List<Integer> started, int tables) {
            return switch (operation) {
                case Stop ignored -> {
                    // A stop sets source 0 and leaves rate and mapping
                    // columns unset. It cancels a pending start but
                    // preserves the kept mapping for later starts (SPEC.md
                    // 6, rule 3(c)).
                    out[Columns.EFFECT + 4 * i + 1] = (byte) 0x80;
                    rate.stop(i);
                    pending[i] = NONE;
                    running[i] = mapping[i];
                    cutPending[i] = NONE;
                    cutRunning[i] = cut[i];
                    yield 0;
                }
                case Change change -> {
                    // A change on a timer outside the tune leaves every
                    // column unset (SPEC.md 6, rule 2(a)): the tune starts no
                    // source on that timer.
                    if (claimed[i]) {
                        remap(out, i, timer, change, at);
                        recut(out, i, change);
                        retune(out, i, timer, change, at);
                    }
                    yield 0;
                }
                case Start start -> start(out, i, timer, start, f, at, started, tables);
            };
        }

        /**
         * The mapping column of a change on a timer of the tune: the number
         * of the part of the last register of the target the effect runs on,
         * where the change sets that part, written with the source column
         * unset where it differs from the running mapping, even if it equals
         * the kept mapping, since a deferred start may have changed current
         * ticks (SPEC.md 6, rule 2(g)). A part of another register of that
         * target other than the identity is an error, and so is a change
         * that maps the effect through two numbers where it may run on two
         * targets.
         */
        private void remap(byte[] out, int i, Timer timer, Change change, int at) {
            if (change.mapping().isEmpty()) {
                return;
            }
            Set<Integer> numbers = new TreeSet<>();
            boolean leaves = false;
            for (Target on : runs.get(i)) {
                List<Register> registers = Tunes.registers(on);
                int last = registers.size() - 1;
                for (int v = 0; v < last; v++) {
                    Integer part = change.mapping().get(registers.get(v));
                    if (part != null && part != Tunes.IDENTITY) {
                        throw new IllegalArgumentException("row " + at + ": the mapping maps value "
                                + v + " of " + Tunes.name(on)
                                + ", and a mapping column maps its value " + last + " alone");
                    }
                }
                Integer part = change.mapping().get(registers.get(last));
                if (part == null) {
                    leaves = true;
                } else {
                    numbers.add(number(part, on, at));
                }
            }
            if (numbers.isEmpty()) {
                return;
            }
            if (numbers.size() > 1 || leaves) {
                throw new IllegalArgumentException("row " + at + ": Timer " + timer
                        + " changes the parts of an effect on " + names(runs.get(i))
                        + " to other parts for their last values, and a mapping column is"
                        + " one number a row");
            }
            int m = numbers.iterator().next();
            if (running[i] == m) {
                return;
            }
            out[Columns.MAPPING + i] = (byte) (0x80 | m);
            mapping[i] = m;
            running[i] = pending[i] == NONE || pending[i] == m ? m : OPEN;
        }

        /** The cut column of a change of the cut on a timer of the tune,
         *  where its cut differs from the running cut (rule 2(i)). */
        private void recut(byte[] out, int i, Change change) {
            int v = value(i, change);
            if (v < 0 || v == cutRunning[i]) {
                return;
            }
            out[cutColumn(i)] = (byte) (0x80 | v);
            cut[i] = v;
            cutRunning[i] = cutPending[i] == NONE || cutPending[i] == v ? v : OPEN;
        }

        /**
         * The rate columns of a change on a timer of the tune. On an idle
         * timer YMXS keeps the values and leaves the timer idle, and a
         * select written there starts it (SPEC.md 4.3 step 5), so the row
         * leaves both columns unset (rule 4); the next start on the timer
         * writes both. On a timer that runs, the row writes the
         * count column where the count differs from the kept count, and the
         * control column where the change sets a reset, a select other than
         * the kept select, or a count of 0: the change's select, and the
         * select the effect counts at where the change has none.
         */
        private void retune(byte[] out, int i, Timer timer, Change change, int at) {
            int t = Columns.EFFECT + 4 * i;
            int[] select = rate.select;
            int[] count = rate.count;
            if (rate.idle[i] != IDLE) {
                boolean sets = change.prescaler().isPresent();
                int now = sets ? select(change.prescaler().get()) : select[i];
                int resets = resets(change.timerReset(), change.placeReset());
                boolean counts = change.count().isPresent();
                int value = counts ? counted(change.count().getAsInt(), at) : count[i];
                // A count of 0 is the value the MFP counts 256 for, and the
                // count column reserves 0 for the row that does not set it,
                // so bit 4 of the control column marks it (SPEC.md 1.9). The
                // row then sets the control column whether the select moved
                // or not.
                int mark = counts && value != count[i] ? marked(value) : 0;
                if (sets && now != select[i] || resets != 0 || mark != 0) {
                    if (rate.idle[i] == MIXED) {
                        throw new IllegalArgumentException("row " + at + ": Timer " + timer
                                + " changes the rate of an effect that runs in one pass and"
                                + " is idle in the other, and a select written to an idle"
                                + " timer starts it");
                    }
                    if (now == OPEN) {
                        throw new IllegalArgumentException("row " + at + ": Timer " + timer
                                + " changes the effect at the prescaler it counts at, which"
                                + " the rows leave open, and the control column of a row has"
                                + " one select");
                    }
                    if (!counts && change.timerReset() && count[i] == OPEN) {
                        throw new IllegalArgumentException("row " + at + ": Timer " + timer
                                + " changes the effect with timerReset at the count it counts"
                                + " at, which the rows leave open, and bit 6 of the control"
                                + " column writes the kept count");
                    }
                    out[t + 2] = (byte) (0x80 | resets | mark | now);
                }
                if (counts && value != count[i]) {
                    out[t + 3] = (byte) value;
                }
            }
            rate.change(i, change);
        }

        /**
         * The columns of a start: its cut, its mapping, its target, its
         * source, and its rate. Each value is the one the timer keeps after
         * the row (YMXS, SPEC.md 1.7). A start that sets its target writes
         * the target column where it differs from the kept target; a start
         * that leaves it leaves the column unset, the kept target of the
         * player being the target YMXS keeps. The select, the count and the
         * mapping are written as a start that sets them where they are one
         * value in every pass, and left unset where the first pass and the
         * loop differ.
         */
        private int start(byte[] out, int i, Timer timer, Start start, int f, int at,
                          List<Integer> started, int tables) {
            int t = Columns.EFFECT + 4 * i;
            List<Target> ons = passes.targets(f, timer);
            // The start's cut column, where its cut differs from the
            // kept cut; a deferred start captures it (rule 2(i)).
            int v = value(i, start);
            if (v != cut[i]) {
                out[cutColumn(i)] = (byte) (0x80 | v);
                cut[i] = v;
            }
            if (start.deferred()) {
                cutRunning[i] = cutRunning[i] == v ? v : OPEN;
                cutPending[i] = v;
            } else {
                cutRunning[i] = v;
                cutPending[i] = NONE;
            }
            // An unset mapping column reuses the kept value. A
            // deferred start captures it now for installation at
            // the boundary (SPEC.md 1.10.3).
            List<Integer> ms = new ArrayList<>();
            for (Tunes.Kept one : passes.after(f, timer)) {
                int number = mapped(one, one.target().orElseThrow(), at);
                if (!ms.contains(number)) {
                    ms.add(number);
                }
            }
            int m = ms.size() == 1 ? ms.get(0) : OPEN;
            if (m == OPEN) {
                Target on = ons.get(0);
                Register register = Tunes.registers(on).get(Tunes.columns(on) - 1);
                relies.add(new Rely(f, i, timer, Field.MAPPING, ms.get(0), ms.get(1),
                        "the transformation the timer keeps for " + register, at));
                mapping[i] = OPEN;
            } else if (m != mapping[i]) {
                out[Columns.MAPPING + i] = (byte) (0x80 | m);
                mapping[i] = m;
            }
            if (start.target().isPresent()) {
                int reaches = Tunes.number(start.target().get());
                if (reaches != target[i]) {
                    out[t] = (byte) (0x80 | reaches);
                    target[i] = reaches;
                }
            } else {
                int once = Tunes.number(ons.get(0));
                int again = Tunes.number(ons.get(ons.size() - 1));
                relies.add(new Rely(f, i, timer, Field.TARGET, once, again,
                        "the target the timer keeps", at));
                target[i] = once == again ? once : OPEN;
            }
            boolean copy = start.source() == Tunes.FRAME;
            // Copy from frame is source S, after the tables (3.1.7).
            out[t + 1] = (byte) (0x80 | (copy ? tables + 1
                    : started.indexOf(start.source()) + 1));
            List<Prescaler> prescalers = passes.after(f, timer,
                    kept -> kept.prescaler().orElseThrow());
            List<Integer> counts = passes.after(f, timer, kept -> kept.count().orElseThrow());
            int now = prescalers.size() == 1 ? select(prescalers.get(0)) : OPEN;
            int value = counts.size() == 1 ? counted(counts.get(0), at) : OPEN;
            int resets = resets(start.change().timerReset(), start.change().placeReset());
            boolean deferred = start.deferred();
            int[] select = rate.select;
            int[] count = rate.count;
            // A start on a timer already counting, at the rate it
            // counts, sets no rate column: step 2 resolves the source
            // and the ticks read it from here on, at the rate the
            // control register already has (SPEC.md 4). The timer is
            // known to be counting only where the source it runs
            // repeats, since a source that plays once stops it at its
            // marker (section 5) and no row says when. A deferred start
            // sets the control column, whose bit 3 marks it (1.9).
            if (resets != 0 || now != OPEN && now != select[i]
                    || value != OPEN && value != count[i] || !rate.counting[i] || deferred) {
                if (now == OPEN) {
                    throw new IllegalArgumentException("row " + at + ": Timer " + timer
                            + " starts at the prescaler the timer keeps, divisor "
                            + Chip.divides(prescalers.get(0)) + " in the first pass and "
                            + Chip.divides(prescalers.get(1)) + " in the loop, and the control"
                            + " column of a row has one select");
                }
                out[t + 2] = (byte) (0x80 | resets | (deferred ? Columns.DEFERRED : 0)
                        | (value == OPEN ? 0 : marked(value)) | now);
                out[t + 3] = (byte) (value == OPEN ? 0 : value);
            } else if (now == OPEN) {
                relies.add(new Rely(f, i, timer, Field.SELECT, select(prescalers.get(0)),
                        select(prescalers.get(1)), "the prescaler the timer keeps", at));
            }
            if (value == OPEN) {
                relies.add(new Rely(f, i, timer, Field.COUNT, counts.get(0), counts.get(1),
                        "the count the timer keeps", at));
            }
            rate.start(i, deferred, deferred && rate.idle[i] != IDLE, now, value,
                    Tunes.repeats(tune, start.source()));
            if (deferred) {
                // A deferred start preserves current ticks until
                // the boundary; frame rows alone do not determine
                // when it is installed.
                running[i] = running[i] == m ? m : OPEN;
                pending[i] = m;
                List<Target> either = new ArrayList<>(runs.get(i));
                for (Target on : ons) {
                    if (!either.contains(on)) {
                        either.add(on);
                    }
                }
                runs.set(i, either);
            } else {
                running[i] = m;
                pending[i] = NONE;
                runs.set(i, ons);
            }
            return 1 << i | (deferred ? Columns.DEFERS : 0) | (copy ? Columns.COPIES : 0);
        }

        /**
         * The mapping number of the last register of {@code target}
         * through the parts {@code kept} has: 0 for the identity, otherwise
         * its number among the transformations a part selects. The parts of
         * the other registers of the target are the identity (SPEC.md
         * 1.10.1). The last value is volume for voice/noise targets, shape
         * for buzzer, the coarse nibble for tone, envelope high byte for
         * envelope, or the sole register value.
         *
         * @throws IllegalArgumentException if an earlier register's part is
         * a transformation, reporting structure row {@code at}
         */
        private int mapped(Tunes.Kept kept, Target target, int at) {
            List<Integer> parts = kept.parts(target);
            int last = parts.size() - 1;
            for (int v = 0; v < last; v++) {
                if (parts.get(v) != Tunes.IDENTITY) {
                    throw new IllegalArgumentException("row " + at + ": the mapping maps value "
                            + v + " of " + Tunes.name(target)
                            + ", and a mapping column maps its value " + last + " alone");
                }
            }
            return number(parts.get(last), target, at);
        }

        /** The mapping number of {@code part} on {@code target}: 0 for the
         *  identity, and the number of the transformation among those a part
         *  selects. A lookup on a target of a sync is a later version's
         *  (SPEC.md section 8). */
        private int number(int part, Target target, int at) {
            int number = part == Tunes.IDENTITY ? 0 : used.indexOf(part) + 1;
            if (number != 0 && isSync(target)) {
                throw new IllegalArgumentException("row " + at + ": the mapping maps "
                        + Tunes.name(target) + " through a transformation, which this version"
                        + " leaves to a later one (SPEC.md section 8)");
            }
            return number;
        }
    }

    /** The names of {@code targets}, joined with "or". */
    private static String names(List<Target> targets) {
        List<String> out = new ArrayList<>();
        for (Target one : targets) {
            out.add(Tunes.name(one));
        }
        return String.join(" or ", out);
    }

    /**
     * Reads the columns back in the first pass and in the loop, and
     * verifies each column a start leaves unset: the player's kept target,
     * select, count or mapping at that row is the value YMXS keeps there in
     * that pass (SPEC.md 4.3). A select or a count the timer counts at
     * rather than one a row writes is the kept one where no deferred start
     * may have written the timer since the last row that wrote it (4.8).
     *
     * @throws IllegalArgumentException with the line of the first start
     *     whose kept value differs
     */
    private static void verify(byte[][] column, int repeat, List<Rely> relies) {
        if (relies.isEmpty()) {
            return;
        }
        int size = column[0].length;
        List<List<Rely>> at = new ArrayList<>();
        for (int f = 0; f < size; f++) {
            at.add(new ArrayList<>());
        }
        for (Rely one : relies) {
            at.get(one.f()).add(one);
        }
        Read read = new Read();
        for (int pass = 0; pass < 2 && (pass == 0 || repeat < size); pass++) {
            for (int f = pass == 0 ? 0 : repeat; f < size; f++) {
                for (Rely one : at.get(f)) {
                    int wanted = pass == 0 ? one.first() : one.loop();
                    if (read.at(column, f, one.i(), one.field()) != wanted) {
                        throw new IllegalArgumentException("row " + one.at() + ": Timer "
                                + one.timer() + " starts with " + one.name() + ", "
                                + shown(one.field(), one.first()) + " in the first pass and "
                                + shown(one.field(), one.loop()) + " in the loop, and the"
                                + " player keeps another where the row leaves its column"
                                + " unset");
                    }
                }
                read.row(column, f);
            }
        }
    }

    /** A value of a field as a line names it. */
    private static String shown(Field field, int value) {
        return switch (field) {
            case TARGET -> Tunes.name(Tunes.target(value));
            case SELECT -> "divisor " + Columns.PRESCALER[value];
            case COUNT, MAPPING -> String.valueOf(value);
        };
    }

    /** The values a player keeps for each effect as it reads the columns
     *  in frame order (SPEC.md 4.3), and whether a deferred start may have
     *  written the timer's registers since a row wrote them (4.8). */
    private static final class Read {

        final int[] target = new int[4];
        final int[] select = new int[4];
        final int[] count = new int[4];
        final int[] mapping = new int[4];
        /** Whether a deferred start may be pending. */
        final boolean[] pending = new boolean[4];
        /** Whether the timer's control register, or its data register, may
         *  have a select or a count a pending start wrote at a tick. */
        final boolean[] selectStale = new boolean[4];
        final boolean[] countStale = new boolean[4];

        /** The value of {@code field} of effect {@code i} that a start at
         *  row {@code f} reads where it leaves its column unset, or OPEN
         *  where the timer may count at another. */
        int at(byte[][] column, int f, int i, Field field) {
            int control = column[Columns.EFFECT + 4 * i + 2][f] & 0xFF;
            // bit 6 of the control column writes the kept count to the
            // timer; a row that leaves it leaves the count the timer has
            boolean writes = (control & 0x80) != 0 && (control & Columns.TIMER_RESET) != 0;
            return switch (field) {
                case TARGET -> target[i];
                case MAPPING -> mapping[i];
                case SELECT -> selectStale[i] ? OPEN : select[i];
                case COUNT -> writes || !countStale[i] ? count[i] : OPEN;
            };
        }

        /** The player's values after row {@code f}. */
        void row(byte[][] column, int f) {
            for (int i = 0; i < 4; i++) {
                int t = Columns.EFFECT + 4 * i;
                int target = column[t][f] & 0xFF;
                int source = column[t + 1][f] & 0xFF;
                int control = column[t + 2][f] & 0xFF;
                int count = column[t + 3][f] & 0xFF;
                int mapping = column[Columns.MAPPING + i][f] & 0xFF;
                boolean set = (control & 0x80) != 0;
                boolean stops = source == 0x80;
                boolean starts = (source & 0x80) != 0 && !stops;
                boolean defers = starts && set && (control & Columns.DEFERRED) != 0;
                boolean counts = count != 0 || set && (control & Columns.COUNT_VALUE) != 0;
                if ((target & 0x80) != 0) {
                    this.target[i] = target & 0x7F;
                }
                if ((mapping & 0x80) != 0 && !stops) {
                    this.mapping[i] = mapping & 0x7F;
                }
                if (counts) {
                    this.count[i] = count;
                }
                if (set) {
                    select[i] = control & 0x07;
                }
                if (stops || starts && !defers) {
                    pending[i] = false;
                }
                if (defers) {
                    pending[i] = true;
                    selectStale[i] = true;
                    countStale[i] = true;
                } else if (!pending[i]) {
                    selectStale[i] &= !set;
                    countStale[i] &= !(counts || set && (control & Columns.TIMER_RESET) != 0);
                }
            }
        }
    }

    /** Effect i's cut column in the layout of 38 the rows are written in,
     *  before the groups a tune leaves unused are dropped (SPEC.md 3.3.5). */
    private static int cutColumn(int i) {
        return Columns.CUT + i;
    }

    /** The registers the row sets, each in its column: the set bit where
     *  the column has one, and the bit beside it where a column that fills
     *  its byte is 0 (SPEC.md 1.1). */
    private static void registers(Row row, byte[] out) {
        for (Map.Entry<Register, Integer> one : Tunes.registers(row).entrySet()) {
            int c = Chip.number(one.getKey());
            int value = one.getValue();
            if (c < Columns.BESIDE_COLUMN.length && Columns.BESIDE_COLUMN[c] >= 0) {
                out[c] = (byte) value;
                if (value == 0) {
                    out[Columns.BESIDE_COLUMN[c]] |= (byte) Columns.BESIDE_BIT[c];
                }
            } else {
                out[c] |= (byte) (0x80 | value);
            }
        }
    }

    /** Bit 5 of the coarse column of each voice the row syncs, which the
     *  row sets or leaves unset as the structure has it (SPEC.md 1.2.2,
     *  1.12). */
    private static void syncs(Row row, byte[] out) {
        for (Voice voice : row.syncs()) {
            out[Chip.number(Chip.coarse(voice))] |= (byte) Columns.SYNC;
        }
    }

    /**
     * The sync length less 1 of each voice after row {@code f}, in the
     * sync length columns of the layout of 41 (SPEC.md 1.12.2): the length
     * the row sets, and where it leaves the voice, the length the voice
     * keeps (YMXS, SPEC.md 1.6). A column has one length a row, so a
     * length that differs between the first pass and the loop is an error
     * where a frame or a tick syncs the voice, {@code synced}, and is
     * written as the first pass has it where neither does.
     */
    private static void lengths(Passes passes, int f, boolean[] synced, byte[] out, int at) {
        for (Voice voice : Voice.values()) {
            int length = passes.lengths()[f][voice.ordinal()];
            int loop = passes.loopLengths()[f][voice.ordinal()];
            if (length != loop && synced[voice.ordinal()]) {
                throw new IllegalArgumentException("row " + at + ": voice " + voice
                        + " has a sync length of " + length + " in the first pass and of "
                        + loop + " in the loop, and a row has one sync length column a voice");
            }
            out[Columns.LENGTH + voice.ordinal()] = (byte) (length - 1);
        }
    }

    /** Whether a row has a sync length above 1, a sync length column other
     *  than 0 (SPEC.md 1.12.2, 3.3.5). */
    private static boolean lengthy(byte[][] column) {
        for (int c = Columns.LENGTH; c < Columns.WHOLE; c++) {
            for (byte b : column[c]) {
                if (b != 0) {
                    return true;
                }
            }
        }
        return false;
    }

    /** The count column, which is the timer's data register (SPEC.md 1.9).
     *  Every value of that register is a count, 0 among them. */
    private static int counted(int count, int at) {
        if (count < 0 || count > Chip.MOST_COUNT) {
            throw new IllegalArgumentException("row " + at + ": a count of " + count
                    + ", and the count column reaches 0 to " + Chip.MOST_COUNT);
        }
        return count;
    }

    /** Bit 4 of the control column, which marks the count column's 0 as the
     *  value the MFP counts 256 for (SPEC.md 1.1, 1.9). */
    private static int marked(int count) {
        return count == 0 ? Columns.COUNT_VALUE : 0;
    }

    private static int resets(boolean timer, boolean place) {
        return (timer ? Columns.TIMER_RESET : 0) | (place ? Columns.PLACE_RESET : 0);
    }

    /** The prescaler select the control register reads (SPEC.md 1.9). */
    private static int select(Prescaler prescaler) {
        int by = Chip.divides(prescaler);
        for (int i = 1; i < Columns.PRESCALER.length; i++) {
            if (Columns.PRESCALER[i] == by) {
                return i;
            }
        }
        throw new IllegalArgumentException("no select divides by " + by);
    }

    /** The effect a timer runs (SPEC.md 2.3). */
    private static int effect(Timer timer) {
        for (int i = 0; i < TIMERS.length; i++) {
            if (TIMERS[i] == timer) {
                return i;
            }
        }
        throw new IllegalArgumentException("no effect runs on Timer " + timer);
    }

    /** The timer effect {@code i} runs (SPEC.md 2.3). */
    static Timer timer(int i) {
        return TIMERS[i];
    }

    /** A source no row starts: no target names a column for its marker,
     *  so the marker is in column 0, as every version before this one
     *  wrote every source. */
    private static final int UNSTARTED = Integer.MIN_VALUE;

    /**
     * Source encoding attributes: marker column (-1 for counted
     * full-byte targets), target number, whether every start uses a
     * lookup, and whether a setR7 start uses one. These select counted
     * encoding for high keys and preserve mixer port bits (SPEC.md
     * 3.1.6; rule 2(f)).
     */
    private record Marks(int[] column, int[] target, boolean[] keyed, boolean[] mixer) {
    }

    /** The column of each source's row the marker is in, off the targets
     *  the tune starts that source on in either pass (SPEC.md 2.1, 3.2.1).
     *  {@code sources} are the sources in first-start order, the numbers of
     *  the tune's list in {@code started}.
     *
     * @throws IllegalArgumentException where two targets of one source name
     *     different columns (rule 2(d)), or where a source runs on `setR7`
     *     and on another target (rule 2(f))
     */
    private static Marks markers(List<Row> rows, Passes passes, List<Integer> started,
                                 List<Source> sources) {
        int count = sources.size();
        int[] marker = new int[count];
        int[] target = new int[count];
        // The target of the last start of each source, for the line of
        // rule 2(f).
        Target[] last = new Target[count];
        boolean[] identity = new boolean[count];
        boolean[] mixer = new boolean[count];
        Arrays.fill(marker, UNSTARTED);   // no row starts it, so no target
                                          // names a column and the marker
                                          // is in column 0, as every
                                          // version before this one wrote it
        Arrays.fill(target, UNSTARTED);
        for (int f = 0; f < rows.size(); f++) {
            for (Map.Entry<Timer, Operation> op : Tunes.operations(rows.get(f)).entrySet()) {
                // copy from frame has no table, and its marker is the
                // player's (SPEC.md 3.1.7)
                if (!(op.getValue() instanceof Start start) || start.source() == Tunes.FRAME) {
                    continue;
                }
                int n = started.indexOf(start.source());
                String name = sources.get(n).name();
                for (Tunes.Kept one : passes.after(f, op.getKey())) {
                    Target on = one.target().orElseThrow();
                    int number = Tunes.number(on);
                    boolean through = !Tunes.isIdentity(one.parts(on));
                    identity[n] |= !through;
                    mixer[n] |= through && number == Columns.MIXER_TARGET;
                    // -1: the target's register fills its byte, so the rows
                    // carry no marker and a player counts them (SPEC.md 3.1).
                    int at = Columns.MARKER[number];
                    if (marker[n] != UNSTARTED && marker[n] != at) {
                        throw new IllegalArgumentException("the source " + name
                                + " runs on targets that mark column " + marker[n]
                                + " and column " + at + ", and a source has one"
                                + " marker column (SPEC.md rule 2(d))");
                    }
                    // Every row of a source on `setR7` has the two port
                    // directions, and a tick on another target writes the row
                    // whole to its register (rule 2(f)).
                    if (target[n] != UNSTARTED && target[n] != number
                            && (target[n] == Columns.MIXER_TARGET
                            || number == Columns.MIXER_TARGET)) {
                        Target other = number == Columns.MIXER_TARGET ? last[n] : on;
                        throw new IllegalArgumentException("the source " + name
                                + " runs on setR7 and on " + Tunes.name(other)
                                + ", and every row of a source on setR7 has bits 7 and 6 set"
                                + " (SPEC.md rule 2(f))");
                    }
                    marker[n] = at;
                    target[n] = number;
                    last[n] = on;
                }
            }
        }
        boolean[] keyed = new boolean[count];
        for (int n = 0; n < keyed.length; n++) {
            keyed[n] = marker[n] != UNSTARTED && !identity[n];
        }
        return new Marks(marker, target, keyed, mixer);
    }

    /**
     * Encodes DTX1 sources with one byte column per target value.
     * Marked sources set bit 7 of the marker column on the last row
     * alone; counted sources preserve all byte bits. Full-byte targets
     * require counting. A one-column source used only through lookups
     * also requires counting when a key reaches 128 (SPEC.md 3.1.6,
     * 3.2).
     */
    private static List<Sources.Source> sources(List<Source> sources, Marks marks) {
        int[] marker = marks.column();
        List<Sources.Source> out = new ArrayList<>();
        for (int n = 0; n < sources.size(); n++) {
            Source source = sources.get(n);
            List<List<Integer>> values = source.table().rows();
            boolean counted = marker[n] == -1
                    || marker[n] == 0 && Tunes.columns(source) == 1 && marks.keyed()[n]
                    && pastMarker(values);
            // A player keeps the stride of the columns, align(R), in a word
            // (SPEC.md 3.1.3, section 8).
            if (Tunes.columns(source) > 1 && values.size() > Columns.MOST_WIDE_ROWS) {
                throw new IllegalArgumentException("the source " + source.name()
                        + " has " + Tunes.columns(source) + " columns and " + values.size()
                        + " rows, and such a source is " + Columns.MOST_WIDE_ROWS
                        + " rows at most");
            }
            // The counted handler counts the rows in a word (SPEC.md section 8).
            if (counted && values.size() > Columns.MOST_COUNTED_ROWS) {
                throw new IllegalArgumentException("the source " + source.name()
                        + " fills its byte and has " + values.size() + " rows, and such a"
                        + " source is " + Columns.MOST_COUNTED_ROWS + " rows at most");
            }
            // A tick of a counted source on `setR7` writes the row whole,
            // so the two port directions are in the source rather than
            // in the player (SPEC.md rule 2(f)).
            int ports = counted && marks.target()[n] == Columns.MIXER_TARGET
                    ? Columns.PORTS : 0;
            int at = counted || marker[n] == UNSTARTED ? 0 : marker[n];
            byte[][] columns = new byte[Tunes.columns(source)][values.size()];
            for (int r = 0; r < values.size(); r++) {
                for (int c = 0; c < columns.length; c++) {
                    int value = values.get(r).get(c);
                    // Store setR7 key k as k + 192, preserving both
                    // port directions (SPEC.md 6, rule 2(f)).
                    if (marks.mixer()[n] && value > Columns.MOST_MIXER_KEY) {
                        throw new IllegalArgumentException("the source " + source.name()
                                + " has the key " + value + " in row " + r
                                + " on setR7, and a key on setR7 is 0 to "
                                + Columns.MOST_MIXER_KEY);
                    }
                    int most = !counted && c == at ? Sources.MARK - 1 : 0xFF;
                    if (value < 0 || value > most) {
                        throw new IllegalArgumentException("the source " + source.name()
                                + " has the value " + value + " in row " + r + " of column "
                                + c + ", and " + (!counted && c == at
                                ? "bit 7 of the marker's column is the marker"
                                : "a column is one byte"));
                    }
                    columns[c][r] = (byte) (value | ports);
                }
            }
            if (!counted) {
                columns[at][values.size() - 1] |= (byte) Sources.MARK;
            }
            out.add(new Sources.Source(kind(source), 0, columns,
                    source.table().repeat().orElse(values.size()), counted));
        }
        return out;
    }

    /** Whether a row of a source of one column is 128 or more, where bit
     *  7 of a marked source is the marker (3.2.1). */
    private static boolean pastMarker(List<List<Integer>> values) {
        for (List<Integer> row : values) {
            if (row.get(0) >= Sources.MARK) {
                return true;
            }
        }
        return false;
    }

    /** What a source of this shape sounds, for a report: the format names
     *  no kind, and a tune's use of the shape settles it (SPEC.md 2.2). */
    private static int kind(Source source) {
        int rows = Tunes.size(source.table());
        boolean repeats = source.table().repeat().isPresent();
        if (!repeats) {
            return Effects.DRUM;
        }
        return rows == 1 ? Effects.BUZZER : Effects.SID;
    }
}
