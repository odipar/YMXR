package org.ymxr;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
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
 * Encodes a YMXS tune as YMXR columns (doc/ymxs.md). Every converter makes a
 * YMXS tune first, and then uses this package. A row that writes a register
 * sets its column. The columns of an effect are left unset where the player
 * already keeps the value.
 *
 * <p>The version of the tune follows from what it uses. Without
 * transformations it is version 9. Version 10 adds a transformation of the
 * last value of a target, version 11 the cut columns and the cut index,
 * version 12 copy from frame, which is source S, after the tables (SPEC.md
 * 3.1.7), version 13 the syncs, version 15 sync lengths above 1, version 16
 * the claim list and the bar, version 17 the pitch columns and the pitch
 * block, and version 18 a cut on a pitch target (SPEC.md 3.3.5).
 *
 * <p>A mapping has three values for each effect: the one the player keeps for
 * the next start, the one the running source uses, and the one of a pending
 * start. They can differ, because a deferred start changes the running
 * mapping at a tick, between two frames (SPEC.md 6, rule 2(g)). The same is
 * true of a cut (rule 2(i)).
 *
 * <p>A start can leave a value to its timer: the target, the prescaler, the
 * count or a part of the mapping (YMXS, SPEC.md 1.7). In a tune that repeats,
 * that value can be another in the loop than in the first pass. If it is the
 * same in both, the select, the count and the mapping are encoded as if the
 * start sets them. If it is not, the column stays unset, and so does the
 * target column of every start that leaves the target. At the end the columns
 * are read back, over both passes, to check that the player then keeps the
 * same value as YMXS.
 */
final class Schema {

    /** The timer of each effect, 0 to 3 (SPEC.md 2.3). */
    private static final Timer[] TIMERS = {Timer.A, Timer.D, Timer.B, Timer.C};

    /**
     * An encoded tune: the columns, with the tables of the transformations if
     * there are any, the sources in the order in which they first start, and
     * the frame rate (SPEC.md 3.1, 3.4). The warnings are about changes on a
     * timer whose source can have ended, and about registers that the file
     * leaves out (doc/tools.md 7.2).
     */
    record Made(Columns columns, Sources sources, int rate, List<String> warnings) {
    }

    private Schema() {
    }

    /** Encodes a tune. A row number in an error is a row of this tune. */
    static Made of(org.ymxs.YMXS.Tune tune) {
        return of(new Padding.Padded(tune, IntStream.range(0, Tunes.rows(tune).size())
                .toArray()));
    }

    /**
     * Encodes a tune that was padded for the packer. The padding has, for
     * each row, its number in the original tune, or -1 for a row that was
     * added. Errors use the original numbers (SPEC.md 6.5).
     *
     * @throws IllegalArgumentException for a tune that cannot be encoded: it
     *     has too many sources or transformations, a count that is not a
     *     byte, a transformation of another value than the last of the
     *     target, a target this version does not play, a source whose targets
     *     need different markers, a source that is shared with setR7, a value
     *     or a key that is out of range, a start that leaves a value to its
     *     timer where the player would keep another one, or a use of a pitch
     *     target that the player does not have
     */
    static Made of(Padding.Padded padded) {
        org.ymxs.YMXS.Tune tune = padded.tune();
        List<Row> rows = Tunes.rows(tune);
        int size = rows.size();
        int repeat = tune.table().repeat().orElse(size);
        int[] frames = padded.frames();
        Passes passes = Passes.of(rows, repeat);
        targets(rows, passes, frames);
        // The transformations that a part selects, in the order of the tune's
        // list (SPEC.md 3.4.1).
        Set<Timer> timers = Tunes.timers(tune);
        List<Integer> used = used(rows, timers);
        List<Transformation> list = new ArrayList<>();
        for (int number : used) {
            list.add(tune.transformations().get(number - 1));
        }
        // A source on a pitch target becomes one of the file, with new
        // numbers for its levels (SPEC.md 3.7).
        Pitches pitches = Pitches.of(tune, repeat, passes, frames);
        if (pitches != null) {
            tune = pitches.tuned();
            rows = Tunes.rows(tune);
        }
        // Sources are numbered in the order in which they first start. Copy
        // from frame is source S, after the tables (SPEC.md 3.1.5, 3.1.7).
        List<Integer> started = pitches != null ? started(rows, pitches.begins())
                : started(rows);
        List<Source> sources = new ArrayList<>();
        for (int number : started) {
            sources.add(tune.sources().get(number - 1));
        }
        int count = sources.size() + (copies(rows) ? 1 : 0);
        if (count > Sources.MOST) {
            throw new IllegalArgumentException("the tune runs " + count
                    + " sources, and a source column numbers " + Sources.MOST);
        }
        // Cuts are numbered in the order in which they are first used, by row
        // and then by timer, A to D. A start with the whole table of its
        // source has cut 0 (SPEC.md 3.5.1).
        List<Cut> cuts = cuts(tune, rows, timers);
        syncCuts(tune, rows, repeat, passes, frames);
        if (cuts.size() > Columns.MOST_CUTS) {
            throw new IllegalArgumentException("the tune cuts through " + cuts.size()
                    + " cuts, and a cut column numbers " + Columns.MOST_CUTS);
        }
        // The counted handler counts the rows of a cut in a word (SPEC.md
        // section 8).
        for (Cut cut : cuts) {
            int length = cut.last() - cut.first() + 1;
            if (length > Columns.MOST_COUNTED_ROWS) {
                throw new IllegalArgumentException("the tune cuts rows " + cut.first() + " to "
                        + cut.last() + ", " + length + " rows, and a cut is "
                        + Columns.MOST_COUNTED_ROWS + " rows at most");
            }
        }
        Kept kept = new Kept(tune, rows, passes, used, timers, cuts);
        // A remap on a timer that the tune does not use is left out. The
        // limit on transformations is therefore only for a tune in which a
        // start or a remap uses one (SPEC.md 6, rule 2(a)).
        if (kept.transforms() && list.size() > Columns.MOST_TRANSFORMATIONS) {
            throw new IllegalArgumentException("the tune maps through " + list.size()
                    + " transformations, and a mapping column numbers "
                    + Columns.MOST_TRANSFORMATIONS);
        }
        boolean[] ticked = ticked(rows, passes);
        boolean[] synced = synced(rows, ticked);
        Set<Register> quiet = silent(tune, rows, passes, used);
        byte[][] column = new byte[Columns.WHOLE][size];
        int effects = 0;
        for (int f = 0; f < size; f++) {
            // At the repeat the player keeps its values from the last row.
            // From the repeat row on, a value that can differ from the first
            // pass must be written again: the targets, the mappings of
            // effects with a transformation, and a rate that is another one
            // at the end of the tune (SPEC.md 6, rules 2(g), 4(e)).
            if (f == repeat) {
                kept.wrap();
            }
            kept.rate.row();
            Row row = rows.get(f);
            byte[] out = new byte[Columns.WHOLE];
            registers(row, quiet, out);
            syncs(row, out);
            boolean[] read = ticked.clone();
            for (Voice voice : row.syncs()) {
                read[voice.ordinal()] = true;
            }
            lengths(passes, f, read, out, frames[f]);
            for (Map.Entry<Timer, Operation> one : Tunes.operations(row).entrySet()) {
                int i = effect(one.getKey());
                effects |= kept.encode(out, i, one.getKey(), one.getValue(), f, frames[f],
                        started, sources.size());
            }
            // A restore comes after the operation of its row (SPEC.md 4.1.1).
            for (Timer timer : row.restores()) {
                kept.stop(effect(timer));
            }
            for (int c = 0; c < Columns.WHOLE; c++) {
                column[c][f] = out[c];
            }
        }
        verify(column, repeat, kept.relies);
        if (pitches != null) {
            pitches.write(column, started);
        }
        // The claim list has the claims and restores of explicit timers.
        // Their effects count as used, also without a start (SPEC.md 3.3,
        // 3.6).
        Claims claims = Claims.of(rows, repeat);
        effects |= claims.effects();
        // A tune only has the optional columns that it uses: four mapping
        // columns if a row selects a transformation, then four cut columns if
        // a row selects a cut 1 to 127, then twelve pitch columns if a row
        // starts a source on a pitch target, then three sync length columns if
        // a sync length is above 1 (SPEC.md 1.12.2, 1.14, 3.3.5).
        boolean maps = selects(column, Columns.MAPPING);
        boolean cutting = selects(column, Columns.CUT);
        boolean lengths = lengthy(column);
        byte[][] table = new byte[Columns.C + (maps ? 4 : 0) + (cutting ? 4 : 0)
                + (pitches != null ? Pitch.COLUMNS : 0) + (lengths ? 3 : 0)][];
        int at = 0;
        for (int c = 0; c < Columns.WHOLE; c++) {
            if (c < Columns.C || maps && c >= Columns.MAPPING && c < Columns.CUT
                    || cutting && c >= Columns.CUT && c < Columns.PITCH
                    || pitches != null && c >= Columns.PITCH && c < Columns.LENGTH
                    || lengths && c >= Columns.LENGTH) {
                table[at++] = column[c];
            }
        }
        Columns columns = new Columns(table, repeat,
                effects | (maps ? Columns.MAPS : 0) | (cutting ? Columns.CUTS : 0)
                        | (any(synced) || lengths ? Columns.SYNCS : 0)
                        | (lengths ? Columns.LENGTHS : 0)
                        | (pitches != null && pitches.parted() ? Columns.PITCH_CUTS : 0),
                maps ? tables(list) : List.of(), cutting ? cuts : List.of(), claims,
                pitches != null ? pitches.block(started) : Pitch.NONE);
        List<Sources.Source> made = sources(sources, markers(rows, passes, started, sources));
        if (pitches != null) {
            kept.warnings.addAll(pitches.warnings());
            pitches.verify(columns, made);
        }
        return new Made(columns, new Sources(made), tune.rate(), List.copyOf(kept.warnings));
    }

    /**
     * The values that each timer keeps after each row, and the sync length of
     * each voice, for the first pass and for the loop (YMXS, SPEC.md 1.6,
     * 1.7). The loop begins at the repeat row, with the values from the end
     * of the first pass. Before that row its values are those of the first
     * pass. Two passes are enough: the loop ends with the same values as the
     * first pass, so every later pass is like the loop.
     */
    record Passes(List<Map<Timer, Tunes.Kept>> first,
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

        /** The values that {@code timer} keeps in {@code kept}, which has an
         *  entry for every timer. */
        static Tunes.Kept of(Map<Timer, Tunes.Kept> kept, Timer timer) {
            return Objects.requireNonNull(kept.get(timer));
        }

        /** The sync length of each voice after {@code row}. {@code before}
         *  has those after the row before it. */
        private static int[] steps(Row row, int[] before) {
            int[] out = new int[before.length];
            for (Voice voice : Voice.values()) {
                out[voice.ordinal()] = Tunes.steps(row, voice, before[voice.ordinal()]);
            }
            return out;
        }

        /** The values that {@code timer} keeps after row {@code f}: those of
         *  the first pass, and also those of the loop if they differ. */
        List<Tunes.Kept> after(int f, Timer timer) {
            return after(f, timer, kept -> kept);
        }

        /** One field of the values that {@code timer} keeps after row
         *  {@code f}: that of the first pass, and also that of the loop if it
         *  differs. */
        <T> List<T> after(int f, Timer timer, Function<Tunes.Kept, T> field) {
            T once = field.apply(of(first.get(f), timer));
            T again = field.apply(of(loop.get(f), timer));
            return once.equals(again) ? List.of(once) : List.of(once, again);
        }

        /** The targets of a start at row {@code f} on {@code timer}: that of
         *  the first pass, and also that of the loop if it differs. There is
         *  always one. A start on a timer without a target is an error of the
         *  structure, which the tools report before this (YMXS, SPEC.md
         *  1.11). */
        List<Target> targets(int f, Timer timer) {
            return after(f, timer, kept -> kept.target().orElseThrow());
        }
    }

    /** The numbers of the sources, from 1, in the order in which they first
     *  start: by row, and then by timer, A to D (SPEC.md 3.1.5). */
    static List<Integer> started(List<Row> rows) {
        return started(rows, new int[rows.size()][4]);
    }

    /** The same with the sources that a change starts in the file.
     *  {@code begins} has their numbers by row and effect, and 0 for every
     *  other operation ({@link Pitches}). */
    private static List<Integer> started(List<Row> rows, int[][] begins) {
        List<Integer> out = new ArrayList<>();
        for (int f = 0; f < rows.size(); f++) {
            for (Map.Entry<Timer, Operation> one : Tunes.operations(rows.get(f)).entrySet()) {
                int source = one.getValue() instanceof Start start ? start.source()
                        : begins[f][effect(one.getKey())];
                if (source != Tunes.FRAME && !out.contains(source)) {
                    out.add(source);
                }
            }
        }
        return out;
    }

    /** The numbers of the transformations, from 1, that a start or a change
     *  on a timer of the tune selects, in the order of the tune's list. */
    private static List<Integer> used(List<Row> rows, Set<Timer> timers) {
        Set<Integer> out = new TreeSet<>();
        for (Row row : rows) {
            for (Map.Entry<Timer, Operation> one : row.operations().entrySet()) {
                for (int part : Tunes.mapping(one.getValue()).values()) {
                    if (part != Tunes.IDENTITY && timers.contains(one.getKey())) {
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

    /** Whether {@code target} is a sync that this version plays, 25 to 27
     *  (SPEC.md 2.1). */
    private static boolean isSync(Target target) {
        return target instanceof SetTone tone && tone.sync();
    }

    /** The targets 28 to 30 set a voice and sync it (SPEC.md section 8). */
    private static final int FIRST_VOICE_SYNC = 28;
    private static final int LAST_VOICE_SYNC = 30;

    /** Reports an error for a start on targets 28 to 30, in either pass.
     *  These are the voice targets of a sync, for a later version of the
     *  player (SPEC.md section 8). */
    private static void targets(List<Row> rows, Passes passes, int[] frames) {
        for (int f = 0; f < rows.size(); f++) {
            for (Map.Entry<Timer, Operation> one : Tunes.operations(rows.get(f)).entrySet()) {
                if (!(one.getValue() instanceof Start)) {
                    continue;
                }
                for (Target on : passes.targets(f, one.getKey())) {
                    int number = Tunes.number(on);
                    if (number >= FIRST_VOICE_SYNC && number <= LAST_VOICE_SYNC) {
                        throw new IllegalArgumentException("row " + frames[f] + ": Timer "
                                + one.getKey() + " starts on " + Tunes.name(on)
                                + ", and the player has no routine for targets "
                                + FIRST_VOICE_SYNC + " to " + LAST_VOICE_SYNC);
                    }
                }
            }
        }
    }

    /** Reports an error for a sync target with a cut or a deferred start,
     *  which are for a later version (SPEC.md rule 2(k), section 8). These
     *  are a start with a cut that is not the whole table, a deferred start,
     *  and a change of the cut where the effect can run on a sync target. The
     *  rows of the loop are read twice, the second time with the effects that
     *  run at the end. */
    private static void syncCuts(org.ymxs.YMXS.Tune tune, List<Row> rows, int repeat,
                                 Passes passes, int[] frames) {
        Map<Timer, List<Target>> runs = new EnumMap<>(Timer.class);
        for (int n = 0; n < 2 * rows.size() - repeat; n++) {
            int f = n < rows.size() ? n : n - rows.size() + repeat;
            for (Map.Entry<Timer, Operation> one : Tunes.operations(rows.get(f)).entrySet()) {
                Operation operation = one.getValue();
                if (operation instanceof Stop) {
                    runs.remove(one.getKey());
                    continue;
                }
                List<Target> before = runs.getOrDefault(one.getKey(), List.of());
                List<Target> on = operation instanceof Start
                        ? passes.targets(f, one.getKey()) : before;
                for (Target target : on) {
                    if (!isSync(target)) {
                        continue;
                    }
                    if (operation instanceof Start start && !whole(tune, start)
                            || operation instanceof Change change && change.cut().isPresent()) {
                        throw new IllegalArgumentException("row " + frames[f] + ": "
                                + Tunes.name(target) + " runs under a cut, which this version"
                                + " leaves to a later one (SPEC.md section 8)");
                    }
                    if (operation instanceof Start start && start.deferred()) {
                        throw new IllegalArgumentException("row " + frames[f] + ": "
                                + Tunes.name(target) + " starts deferred, which this version"
                                + " leaves to a later one (SPEC.md section 8)");
                    }
                }
                if (operation instanceof Start start) {
                    // Until the switch of a deferred start the effect before
                    // it runs, and the rows do not show when that is.
                    runs.put(one.getKey(), start.deferred() ? union(before, on) : on);
                }
            }
            // A restore comes after the operations of its row, and ends the
            // effect.
            runs.keySet().removeAll(rows.get(f).restores());
        }
    }

    /** Whether a start uses the whole table of its source: it does not have a
     *  cut, or its cut is rows 0 to R - 1 (YMXS, SPEC.md 3.7.1). */
    static boolean whole(org.ymxs.YMXS.Tune tune, Start start) {
        return Tunes.cut(tune, start).equals(new Cut(0, Tunes.size(tune, start.source()) - 1));
    }

    /** Whether one of the values is true. */
    private static boolean any(boolean[] values) {
        for (boolean one : values) {
            if (one) {
                return true;
            }
        }
        return false;
    }

    /** For each voice, whether the tune syncs it: at a frame, or by a start
     *  on a sync target. Only for these voices is the sync length read
     *  (SPEC.md 1.12, 3.3.5). */
    private static boolean[] synced(List<Row> rows, boolean[] ticked) {
        boolean[] out = ticked.clone();
        for (Row row : rows) {
            for (Voice voice : row.syncs()) {
                out[voice.ordinal()] = true;
            }
        }
        return out;
    }

    /** The voices that a start on a sync target syncs. Its ticks can read the
     *  sync length of any row. */
    private static boolean[] ticked(List<Row> rows, Passes passes) {
        boolean[] out = new boolean[Voice.values().length];
        for (int f = 0; f < rows.size(); f++) {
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
     * Whether a row sets one of the four columns from {@code first} on to 1
     * to 127, which is a transformation or a cut (SPEC.md 3.3.5).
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
     * The cuts of the tune, in the order in which they are first used: by
     * row, and then by timer, A to D. They are those of the starts, except
     * for the whole table of a source, and those of the changes on a timer
     * that the tune uses. Two cuts with the same rows are one (SPEC.md
     * 3.5.1).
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

    /** The time of a source that repeats. */
    private static final long FOREVER = Long.MAX_VALUE;

    /** The rate of a timer in all passes: the shortest and the longest
     *  period, the largest divisor, in the units of {@link Life}, and the
     *  largest count. */
    private record Pace(long low, long high, long divisor, long count) {

        static final Pace NONE = new Pace(0, 0, 0, 0);

        /** The two rates together. */
        Pace or(Pace other) {
            return new Pace(low == 0 ? other.low : other.low == 0 ? low
                    : Math.min(low, other.low), Math.max(high, other.high),
                    Math.max(divisor, other.divisor), Math.max(count, other.count));
        }
    }

    /** The time that the source of an effect can still play. A frame is
     *  {@link Chip#CLOCK} units. */
    private static final class Life {

        /** Both are 0 after the source has ended, and FOREVER for one that
         *  repeats. */
        long least;
        long most;
        /** The rows of the running cut, or of the longer one while a start
         *  can be pending. */
        long rows;
        Pace at = Pace.NONE;
        /** The most time that the period that runs can still have. */
        long first;

        /** The next row begins. Returns whether the source ends before it. */
        boolean row() {
            first = Math.max(at.high, first - Chip.CLOCK);
            if (least != FOREVER) {
                least = Math.max(0, least - Chip.CLOCK);
            }
            if (most == FOREVER || most == 0) {
                return false;
            }
            most = Math.max(0, most - Chip.CLOCK);
            return most == 0;
        }

        /** The most time of the period that runs, after a row that sets the
         *  rate to {@code p} and does not reset the timer. A new prescaler
         *  applies to the rest of the period (YMXS, SPEC.md 3.3.5). */
        private long goes(Pace p) {
            long steps = at.divisor == 0 ? at.count
                    : Math.max(at.count, up(first, at.divisor));
            return Math.max(Math.max(first, p.high), steps * p.divisor);
        }

        /** The time after a start of {@code size} rows. Without a reset of
         *  the timer the period that runs goes on, and without one of the
         *  place the source can begin at any row. */
        void plays(boolean runs, boolean pends, boolean repeats, Change resets, long size,
                   Pace p) {
            long few = resets.placeReset() ? size : 1;
            if (pends) {
                least = (least == FOREVER ? 0 : least) + few * p.low;
                most = Math.min(most, first + rows * at.high) + size * p.high
                        + Chip.CLOCK / 16;
                rows = Math.max(rows, size);
                at = at.or(p);
            } else {
                boolean goes = runs && !resets.timerReset();
                first = goes ? goes(p) : p.high;
                least = (goes ? few - 1 : few) * p.low;
                most = first + (size - 1) * p.high + Chip.CLOCK / 16;
                rows = size;
                at = p;
            }
            if (repeats) {
                least = FOREVER;
                most = FOREVER;
            }
        }

        /** The time after a change on a timer that runs. {@code size} is the
         *  number of rows of a new cut, or 0. */
        void lasts(boolean pends, Change change, long size, Pace p) {
            long next = change.timerReset() ? p.high : goes(p);
            if (size > 0 && (!pends || size > rows)) {
                rows = size;
            }
            if (least != most && (pends || most == FOREVER)) {
                // The rows do not determine which source plays.
                least = 0;
            }
            if (pends) {
                next = Math.max(next, first);
                if (most != FOREVER) {
                    most += next + rows * p.high;
                }
                at = at.or(p);
            } else {
                if (most != FOREVER) {
                    long few = change.placeReset() ? rows : size > 0 ? 1
                            : 1 + up(Math.max(0, least - first), at.high);
                    long many = change.placeReset() || size > 0 ? rows
                            : Math.min(rows, up(most, at.low));
                    if (least > 0) {
                        least = (change.timerReset() ? few : few - 1) * p.low;
                    }
                    most = next + (many - 1) * p.high + Chip.CLOCK / 16;
                }
                at = p;
            }
            first = next;
        }

        /** The time in the first pass and the loop together. */
        void wrap(Life last) {
            least = Math.min(least, last.least);
            most = Math.max(most, last.most);
            rows = Math.max(rows, last.rows);
            at = at.or(last.at);
            first = Math.max(first, last.first);
        }

        private static long up(long value, long by) {
            return (value + by - 1) / by;
        }
    }

    /**
     * The tables of the transformations, in the order of their numbers. The
     * entry for key k is at k (SPEC.md 3.4.1).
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

    /** Marks a timer without a pending deferred start. */
    private static final int NONE = -2;

    /** Marks a value that the rows do not determine: the player can keep one
     *  of several. */
    private static final int OPEN = -1;

    /** The timer has not been started in any pass, or was stopped or
     *  restored since, or its source has ended (YMXS, SPEC.md 5.2, 6.2 c). */
    private static final int IDLE = 0;

    /** The timer was started in every pass and not stopped or restored
     *  since. A source that plays once can have ended if {@link Life#least}
     *  is 0. */
    private static final int RUNS = 1;

    /** The timer is idle in one pass and running in the other. */
    private static final int MIXED = 2;

    /**
     * The rate of each effect, as far as the rows determine it (SPEC.md 6,
     * rule 4(e)). The kept select and count are OPEN after a deferred start,
     * and where the loop can have another value.
     */
    private static final class Rate {

        final int[] select = new int[4];
        final int[] count = new int[4];
        /** Whether the timer certainly counts: it was started with a source
         *  that repeats, and not stopped or restored since. */
        final boolean[] counting = new boolean[4];
        /** IDLE, RUNS or MIXED. */
        final int[] idle = new int[4];
        /** The rate of the last deferred start, which is written at the tick
         *  that makes the switch (SPEC.md 4.8). The rows do not determine
         *  when that is, so the rate remains here until the next start. It is
         *  NONE after a start that is not deferred, and OPEN if the passes
         *  differ. */
        final int[] pendingSelect = new int[4];
        final int[] pendingCount = new int[4];
        /** How long the source of each effect can still play. */
        final Life[] life = {new Life(), new Life(), new Life(), new Life()};

        /** The next row begins. After the most time that it can play, a
         *  source has ended and its timer is idle (YMXS, SPEC.md 5.2). */
        void row() {
            for (int i = 0; i < 4; i++) {
                if (life[i].row()) {
                    counting[i] = false;
                    idle[i] = IDLE;
                }
            }
        }

        Rate() {
            Arrays.fill(pendingSelect, NONE);
            Arrays.fill(pendingCount, NONE);
        }

        /**
         * A start on effect {@code i}, with the select {@code now} and the
         * count {@code rate}, each OPEN if the passes differ. {@code pends}
         * is whether the start can be pending after its row, which a deferred
         * start on an idle timer cannot: it is done at once. Until the switch
         * of a deferred start, the timer counts at the old rate. The select
         * and the count are therefore OPEN after it, so the next row that
         * sets a rate writes both columns (SPEC.md 4.8).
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

        /** A change on effect {@code i}. On a timer that runs, it sets the
         *  select and the count. Each is OPEN if a pending start can still
         *  write another value at its switch. On an idle timer YMXS keeps the
         *  values and the timer stays idle, so the rate columns are left
         *  unset (YMXS, SPEC.md 4.3). */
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

        /** A stop or a restore on effect {@code i}: the timer is idle after
         *  it. */
        void stop(int i) {
            counting[i] = false;
            idle[i] = IDLE;
            life[i].least = 0;
            life[i].most = 0;
        }

        /** Makes the rates those at the repeat row, for the first pass and
         *  the loop together. {@code last} has the rates after the last row.
         *  A value that is the same in both stays. One that differs becomes
         *  OPEN, a timer that counts in only one of them does not certainly
         *  count, and one that is idle in only one of them is MIXED. The rate
         *  of a deferred start is treated in the same way. */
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
                life[i].wrap(last.life[i]);
            }
        }

        private static int either(int one, int other) {
            return one == NONE || one == other ? other : other == NONE ? one : OPEN;
        }
    }

    /** A column that a start leaves unset because its value differs between
     *  the first pass and the loop. The player then uses the value that it
     *  keeps, which {@link #verify} checks. */
    private enum Field { TARGET, SELECT, COUNT, MAPPING }

    /** A start at row {@code f} on effect {@code i} that leaves the column of
     *  {@code field} unset. {@code first} and {@code loop} are the values
     *  that YMXS keeps there in the two passes. An error has the name of the
     *  value and the row {@code at}. */
    private record Rely(int f, int i, Timer timer, Field field, int first, int loop,
                        String name, int at) {
    }

    /**
     * The values that the player keeps for each effect, as far as the rows
     * determine them. A column is only written if its value differs from the
     * kept one. A value that the rows do not determine is OPEN.
     */
    private static final class Kept {

        final int[] target = new int[4];
        /** The rates after the rows so far. */
        final Rate rate = new Rate();
        /** The rates after the last row of the first pass, for the repeat row
         *  (rule 4(e)). */
        final Rate last = new Rate();
        /**
         * The mapping that the next start uses, at first 0, the identity
         * (SPEC.md 1.10.3).
         */
        final int[] mapping = new int[4];
        /**
         * The mapping that the ticks use now, OPEN if a deferred start can
         * have changed it between two frames.
         */
        final int[] running = new int[4];
        /**
         * The mapping of a start that can be pending, NONE without one, and
         * OPEN after the repeat.
         */
        final int[] pending = new int[4];
        /**
         * Whether a start or a remap on this effect uses a transformation.
         */
        final boolean[] maps = new boolean[4];
        /** Whether the tune uses the timer of the effect: a row starts a
         *  source on it (YMXS, SPEC.md 1.10). */
        final boolean[] claimed = new boolean[4];
        /**
         * The targets that the effect can run on: that of the last start, and
         * that of the start before it while a deferred start can be pending.
         * Before the first start they are those of the first one. From the
         * repeat row they include {@code ends}. A change of the mapping
         * depends on them.
         */
        final List<List<Target>> runs = new ArrayList<>();
        /** The targets that the effect can run on after the last row, so in
         *  the loop at the repeat row. The list is empty after a stop. */
        final List<List<Target>> ends = new ArrayList<>();
        /** Whether the last start of the effect is a deferred one, which can
         *  be pending, after the rows so far and after the last row. */
        final boolean[] late = new boolean[4];
        final boolean[] endsLate = new boolean[4];
        final org.ymxs.YMXS.Tune tune;
        final Passes passes;
        /** The numbers of the transformations that are used, mapping n at n -
         *  1 (SPEC.md 3.4.1). */
        final List<Integer> used;
        /** The cut index, cut n at n - 1 (SPEC.md 3.5.1). */
        final List<Cut> cuts;
        /** The cut of the next start, that of the ticks now, and that of a
         *  pending start, as for the mappings (rule 2(i)). */
        final int[] cut = new int[4];
        final int[] cutRunning = new int[4];
        final int[] cutPending = new int[4];
        /** Whether the effect has a cut 1 to 127. At the repeat row its three
         *  cuts then become OPEN. */
        final boolean[] cutting = new boolean[4];
        /** The columns that starts leave unset, for {@link #verify}. */
        final List<Rely> relies = new ArrayList<>();
        /** The changes on a timer whose source can have ended. */
        final List<String> warnings = new ArrayList<>();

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
                ends.add(List.of());
            }
            for (Timer timer : timers) {
                claimed[effect(timer)] = true;
            }
            for (int f = 0; f < rows.size(); f++) {
                last.row();
                for (Map.Entry<Timer, Operation> one
                        : Tunes.operations(rows.get(f)).entrySet()) {
                    int i = effect(one.getKey());
                    times(last, i, f, one.getKey(), one.getValue());
                    Tunes.Kept first = Passes.of(passes.first().get(f), one.getKey());
                    switch (one.getValue()) {
                        case Start start -> {
                            // The timer is idle in the first pass, but it can
                            // run in the loop.
                            last.start(i, start.deferred(), start.deferred(),
                                    select(first.prescaler().orElseThrow()),
                                    first.count().orElseThrow(),
                                    Tunes.repeats(tune, start.source()));
                            for (Tunes.Kept after : passes.after(f, one.getKey())) {
                                Target on = after.target().orElseThrow();
                                maps[i] |= !Tunes.isPitch(on)
                                        && !Tunes.isIdentity(after.parts(on));
                            }
                            List<Target> ons = passes.targets(f, one.getKey());
                            if (runs.get(i).isEmpty()) {
                                runs.set(i, ons);
                            }
                            ends.set(i, start.deferred() ? union(ends.get(i), ons) : ons);
                            endsLate[i] = start.deferred();
                        }
                        case Change change -> {
                            last.change(i, change);
                            if (claimed[i]) {
                                maps[i] |= !Tunes.isIdentity(List.copyOf(
                                        change.mapping().values()));
                            }
                        }
                        case Stop ignored -> ended(i);
                    }
                    cutting[i] |= value(i, one.getValue()) > 0;
                }
                for (Timer timer : rows.get(f).restores()) {
                    ended(effect(timer));
                }
            }
        }

        /** A stop or a restore on effect {@code i} in the walk to the last
         *  row. */
        private void ended(int i) {
            last.stop(i);
            ends.set(i, List.of());
            endsLate[i] = false;
        }

        /** A stop or a restore on effect {@code i}. It cancels a pending
         *  start, but the next start still uses the kept mapping and cut
         *  (SPEC.md 6, rules 2(g), 2(i)). */
        void stop(int i) {
            rate.stop(i);
            late[i] = false;
            pending[i] = NONE;
            running[i] = mapping[i];
            cutPending[i] = NONE;
            cutRunning[i] = cut[i];
        }

        /**
         * Whether a start or a remap uses a transformation, so that the tune
         * needs version 10 (SPEC.md 3.3.5).
         */
        boolean transforms() {
            return any(maps);
        }

        /**
         * Opens, at the repeat row, the values that can differ in the loop,
         * so that the rows after it write them again. These are the targets,
         * the three mappings of an effect with a transformation, and a rate
         * that differs at the end of the tune. An effect with only the
         * identity keeps mapping 0 (SPEC.md 6, rules 2(g), 4(e)). The loop
         * comes from the last row, so an effect can also run on the targets
         * of that row. Those of the first pass are left out if the timer is
         * idle in it.
         */
        void wrap() {
            Arrays.fill(target, OPEN);
            for (int i = 0; i < 4; i++) {
                if (!ends.get(i).isEmpty()) {
                    runs.set(i, rate.idle[i] == IDLE ? ends.get(i)
                            : union(runs.get(i), ends.get(i)));
                }
                late[i] |= endsLate[i];
            }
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

        /** Follows how long the source of effect {@code i} can still play. */
        private void times(Rate rate, int i, int f, Timer timer, Operation operation) {
            Pace p = Pace.NONE;
            for (Tunes.Kept one : passes.after(f, timer)) {
                if (one.prescaler().isPresent() && one.count().isPresent()) {
                    long divisor = (long) Chip.divides(one.prescaler().get()) * tune.rate();
                    long count = Chip.ticks(one.count().getAsInt());
                    p = p.or(new Pace(divisor * count, divisor * count, divisor, count));
                }
            }
            boolean runs = rate.idle[i] != IDLE;
            if (operation instanceof Start start) {
                rate.life[i].plays(runs, start.deferred() && runs,
                        Tunes.repeats(tune, start.source()), start.change(),
                        Tunes.size(Tunes.cut(tune, start)), p);
            } else if (operation instanceof Change change && runs
                    && (change.prescaler().isPresent() || change.count().isPresent()
                    || change.cut().isPresent() || change.timerReset()
                    || change.placeReset())) {
                rate.life[i].lasts(rate.pendingSelect[i] != NONE, change,
                        change.cut().map(Tunes::size).orElse(0), p);
            }
        }

        /** The number of the cut that a start or a change on effect {@code i}
         *  selects. It is 0 for a start with the whole table, and -1 for
         *  another operation or a timer that the tune does not use (rule
         *  2(i)). */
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
         * Writes one operation into the four columns of effect {@code i} and
         * its mapping and cut columns. Returns the bits for the effects used.
         * {@code f} is the row in the padded tune, and {@code at} the row in
         * the original one, for errors. {@code started} has the source
         * numbers in the order of their first start, and {@code tables} is
         * their count.
         */
        int encode(byte[] out, int i, Timer timer, Operation operation, int f, int at,
                   List<Integer> started, int tables) {
            times(rate, i, f, timer, operation);
            return switch (operation) {
                case Stop ignored -> {
                    // A stop is source 0, with the rate and mapping columns
                    // unset (SPEC.md 6, rule 3(c)).
                    out[Columns.EFFECT + 4 * i + 1] = (byte) 0x80;
                    stop(i);
                    yield 0;
                }
                case Change change -> {
                    // A change on a timer without a start in the whole tune
                    // leaves every column unset (SPEC.md 6, rule 2(a)).
                    if (claimed[i]) {
                        remap(out, i, timer, change, f, at);
                        recut(out, i, change);
                        retune(out, i, timer, change, at);
                    }
                    yield 0;
                }
                case Start start -> start(out, i, timer, start, f, at, started, tables);
            };
        }

        /**
         * Writes the mapping column of a change, with the source column
         * unset. The mapping is the part for the last register of the target
         * that the effect runs on. It is compared with the running mapping
         * and not with the kept one, since a deferred start can have changed
         * the running one (SPEC.md 6, rule 2(g)). It is an error if the part
         * for another register is not the identity.
         *
         * <p>The effect can run on two targets that need different numbers.
         * The column is then unset if the timer is idle, since the next start
         * writes its mapping, or if the change leaves the part of each target
         * as it was. Otherwise it is an error. While a deferred start can be
         * pending, a part for one of the targets needs the same part for the
         * others.
         */
        private void remap(byte[] out, int i, Timer timer, Change change, int f, int at) {
            if (change.mapping().isEmpty()) {
                return;
            }
            Set<Integer> numbers = new TreeSet<>();
            List<Target> left = new ArrayList<>();
            // A pitch target does not use the mapping (SPEC.md 1.10.1).
            List<Target> ons = runs.get(i).stream().filter(on -> !Tunes.isPitch(on)).toList();
            for (Target on : ons) {
                if (isSync(on) && rate.idle[i] == IDLE) {
                    continue;       // after a stop, the next start writes its mapping
                }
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
                    left.add(on);
                } else {
                    numbers.add(number(part, on, at));
                }
            }
            if (numbers.isEmpty()) {
                return;
            }
            if (!late[i]) {
                // A target without a part in the change has the number of the
                // part that applies to it already.
                for (Target on : left) {
                    for (Tunes.Kept one : passes.after(f, timer)) {
                        if (one.target().equals(Optional.of(on))) {
                            numbers.add(mapped(one, on, at));
                        }
                    }
                }
                boolean differ = numbers.size() > 1;
                if (differ && rate.idle[i] == IDLE
                        || (differ || rate.idle[i] == MIXED) && steady(f, i, timer)) {
                    return;
                }
            }
            if (numbers.size() > 1 || late[i] && !left.isEmpty()) {
                throw new IllegalArgumentException("row " + at + ": Timer " + timer
                        + " changes the parts of an effect on " + names(ons)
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

        /** Whether the change at row {@code f} leaves the part for the last
         *  register of the running target as it was, in the first pass and in
         *  the loop. In the loop the row before the repeat row is the last
         *  row. */
        private boolean steady(int f, int i, Timer timer) {
            List<Map<Timer, Tunes.Kept>> first = passes.first();
            List<Map<Timer, Tunes.Kept>> loop = passes.loop();
            if (f > 0 && !same(i, timer, first.get(f - 1), first.get(f))) {
                return false;
            }
            if (f == tune.table().repeat().orElse(first.size())) {
                return same(i, timer, first.getLast(), loop.get(f));
            }
            return f == 0 || same(i, timer, loop.get(f - 1), loop.get(f));
        }

        /** Whether the part for the last register of the target after a row is
         *  the same as before it. */
        private boolean same(int i, Timer timer, Map<Timer, Tunes.Kept> before,
                             Map<Timer, Tunes.Kept> after) {
            Tunes.Kept now = Passes.of(after, timer);
            if (now.target().isEmpty() || !runs.get(i).contains(now.target().get())) {
                return true;
            }
            Target on = now.target().get();
            return Passes.of(before, timer).parts(on).getLast().equals(now.parts(on).getLast());
        }

        /** Writes the cut column of a change, if its cut differs from the
         *  running one (rule 2(i)). */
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
         * Writes the rate columns of a change. On an idle timer it leaves
         * both unset (rule 4), because a select would start the timer
         * (SPEC.md 4.3 step 5). The next start then writes both. On a timer
         * that runs, the count column is written if the count differs from
         * the kept one. The control column is written for a reset, for a new
         * select and for a count of 0. It always has a select: that of the
         * change, or otherwise the one at which the effect counts.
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
                // In the count column 0 means that the row does not set it.
                // The MFP however counts 256 for a count of 0, so bit 4 of
                // the control column marks that count (SPEC.md 1.9). The row
                // must then set the control column, also if the select is the
                // same.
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
                    if (rate.life[i].least == 0) {
                        warnings.add("row " + at + ": Timer " + timer + " changes the rate of a"
                                + " source that can have ended before this row, and a select"
                                + " written to an idle timer starts it");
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
         * Writes the columns of a start: cut, mapping, target, source and
         * rate, with the values that the timer keeps after the row (YMXS,
         * SPEC.md 1.7). The target column is written if the start sets a
         * target that differs from the kept one. If the start leaves the
         * target, the column stays unset, since the player then keeps the
         * same target as YMXS. The select, the count and the mapping are
         * written as if the start sets them, unless the first pass and the
         * loop differ. Then they stay unset.
         */
        private int start(byte[] out, int i, Timer timer, Start start, int f, int at,
                          List<Integer> started, int tables) {
            int t = Columns.EFFECT + 4 * i;
            List<Target> ons = passes.targets(f, timer);
            // The cut column is written if the cut differs from the kept one.
            // A deferred start captures the cut at this row (rule 2(i)).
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
            // With an unset mapping column the start uses the kept mapping. A
            // deferred start captures it at this row, and installs it at the
            // switch (SPEC.md 1.10.3).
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
            // Copy from frame is source S, after the tables (SPEC.md 3.1.7).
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
            // If the timer already counts at this rate, the start does not
            // need to set a rate column. The ticks go on at the same rate and
            // read the new source (SPEC.md 4). That is only certain if the
            // running source repeats: one that plays once stops the timer at
            // its marker, and the rows do not show when (SPEC.md section 5).
            // A deferred start always sets the control column, for its bit 3
            // (SPEC.md 1.9).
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
            late[i] = deferred;
            if (deferred) {
                // The ticks go on with the old mapping until the switch, and
                // the rows do not show when that is.
                running[i] = running[i] == m ? m : OPEN;
                pending[i] = m;
                runs.set(i, union(runs.get(i), ons));
            } else {
                running[i] = m;
                pending[i] = NONE;
                runs.set(i, ons);
            }
            return 1 << i | (deferred ? Columns.DEFERS : 0) | (copy ? Columns.COPIES : 0);
        }

        /**
         * The mapping number of {@code target}: 0 for the identity, or the
         * number of the transformation for its last value. That is the volume
         * for a voice and for noise, the shape for the buzzer, the coarse
         * nibble for a tone, and the high byte for the envelope. The parts
         * for its other registers must be the identity (SPEC.md 1.10.1). A
         * pitch target does not use the mapping, and always has the identity
         * (SPEC.md 3.7).
         *
         * @throws IllegalArgumentException if another part is a
         *     transformation, with row {@code at}
         */
        private int mapped(Tunes.Kept kept, Target target, int at) {
            if (Tunes.isPitch(target)) {
                return 0;
            }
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

        /** The mapping number of one part: 0 for the identity, or the number
         *  of its transformation among those that are used. A transformation
         *  on a sync target is for a later version (SPEC.md section 8). */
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

    /** The values of both lists, each once. */
    static <T> List<T> union(List<T> one, List<T> other) {
        List<T> out = new ArrayList<>(one);
        for (T value : other) {
            if (!out.contains(value)) {
                out.add(value);
            }
        }
        return out;
    }

    /** The names of the targets, joined with "or". */
    private static String names(List<Target> targets) {
        List<String> out = new ArrayList<>();
        for (Target one : targets) {
            out.add(Tunes.name(one));
        }
        return String.join(" or ", out);
    }

    /**
     * Reads the columns as a player does, in the first pass and in the loop.
     * For each column that a start leaves unset, it checks that the player
     * then keeps the same target, select, count or mapping as YMXS (SPEC.md
     * 4.3). A rate can only be relied on if a deferred start cannot have
     * written the timer after the last row that did (SPEC.md 4.8).
     *
     * @throws IllegalArgumentException for the first start with another value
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

    /** A value of a field as an error prints it. */
    private static String shown(Field field, int value) {
        return switch (field) {
            case TARGET -> Tunes.name(Tunes.target(value));
            case SELECT -> "divisor " + Columns.PRESCALER[value];
            case COUNT, MAPPING -> String.valueOf(value);
        };
    }

    /** The values that a player keeps for each effect while it reads the
     *  columns, row by row (SPEC.md 4.3). */
    private static final class Read {

        final int[] target = new int[4];
        final int[] select = new int[4];
        final int[] count = new int[4];
        final int[] mapping = new int[4];
        /** Whether a deferred start can be pending. */
        final boolean[] pending = new boolean[4];
        /** Whether a deferred start can have written another select or count
         *  to the timer, at a tick, since a row wrote it (SPEC.md 4.8). */
        final boolean[] selectStale = new boolean[4];
        final boolean[] countStale = new boolean[4];

        /** The value of {@code field} that a start on effect {@code i} uses
         *  if row {@code f} leaves its column unset, or OPEN if the timer can
         *  have another one. */
        int at(byte[][] column, int f, int i, Field field) {
            int control = column[Columns.EFFECT + 4 * i + 2][f] & 0xFF;
            // Bit 6 of the control column writes the kept count to the timer.
            // Without it the timer goes on with the count that it has.
            boolean writes = (control & 0x80) != 0 && (control & Columns.TIMER_RESET) != 0;
            return switch (field) {
                case TARGET -> target[i];
                case MAPPING -> mapping[i];
                case SELECT -> selectStale[i] ? OPEN : select[i];
                case COUNT -> writes || !countStale[i] ? count[i] : OPEN;
            };
        }

        /** Reads row {@code f}. */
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

    /** The cut column of effect {@code i} in a row of {@link Columns#WHOLE}
     *  columns, 53. That is the layout in which the rows are written, before
     *  the groups that the tune does not use are left out (SPEC.md 3.3.5). */
    private static int cutColumn(int i) {
        return Columns.CUT + i;
    }

    /** The bits of R7 that turn the noise of a voice off, and the bit of R8 to
     *  R10 that uses the envelope as the volume. */
    private static final int NOISE_OFF = 0x38;
    private static final int ENVELOPE_ON = 0x10;

    /** The registers of the three volumes, and those of the envelope. */
    private static final Set<Register> VOLUMES =
            Set.copyOf(EnumSet.range(Register.R8, Register.R10));
    private static final Set<Register> ENVELOPE =
            Set.copyOf(EnumSet.range(Register.R11, Register.R13));

    /**
     * The registers through which the tune is never heard: R6 if the noise of
     * every voice is off, and R11 to R13 if no voice uses the envelope. The
     * first frame of a dump sets them in every case. Their columns stay unset,
     * so that they are constant, and a player does not unpack them.
     *
     * <p>The chip keeps R7 to R10 from before the tune, so row 0 must set
     * them, or start an effect on them. An effect that writes R6 or R7 counts
     * as noise, and one that writes R11 to R13 as the envelope. A
     * transformation counts as the envelope if one of its entries has the bit
     * that a volume needs for it.
     */
    private static Set<Register> silent(org.ymxs.YMXS.Tune tune, List<Row> rows, Passes passes,
                                        List<Integer> used) {
        boolean noise = false;
        boolean envelope = false;
        for (int number : used) {
            for (int entry : tune.transformations().get(number - 1).entries()) {
                envelope |= (entry & ENVELOPE_ON) != 0;
            }
        }
        // what row 0 sets, or starts an effect on
        Set<Register> first = EnumSet.noneOf(Register.class);
        Set<Integer> volumes = new TreeSet<>();
        for (int f = 0; f < rows.size(); f++) {
            Row row = rows.get(f);
            for (Map.Entry<Register, Integer> one : Tunes.registers(row).entrySet()) {
                Register register = one.getKey();
                if (f == 0) {
                    first.add(register);
                }
                noise |= register == Register.R7 && (one.getValue() & NOISE_OFF) != NOISE_OFF;
                envelope |= VOLUMES.contains(register) && (one.getValue() & ENVELOPE_ON) != 0;
            }
            for (Map.Entry<Timer, Operation> one : Tunes.operations(row).entrySet()) {
                if (!(one.getValue() instanceof Start start)) {
                    continue;
                }
                for (Target target : passes.targets(f, one.getKey())) {
                    for (Register register : Tunes.registers(target)) {
                        if (f == 0) {
                            first.add(register);
                        }
                        noise |= register == Register.R6 || register == Register.R7;
                        envelope |= ENVELOPE.contains(register);
                        if (VOLUMES.contains(register) && start.source() != Tunes.FRAME) {
                            volumes.add(start.source());
                        }
                    }
                }
            }
        }
        // the volume is the last value of every target that has one
        for (int number : volumes) {
            for (List<Integer> values : tune.sources().get(number - 1).table().rows()) {
                envelope |= (values.get(values.size() - 1) & ENVELOPE_ON) != 0;
            }
        }
        Set<Register> out = EnumSet.noneOf(Register.class);
        if (!noise && first.contains(Register.R7)) {
            out.add(Register.R6);
        }
        if (!envelope && first.containsAll(VOLUMES)) {
            out.addAll(ENVELOPE);
        }
        return out;
    }

    /** Writes the registers that the row sets into their columns, with the
     *  bit that marks the column as set. For a register that needs all eight
     *  bits, that bit is in another column (SPEC.md 1.1). The registers in
     *  {@code quiet} stay unset. */
    private static void registers(Row row, Set<Register> quiet, byte[] out) {
        for (Map.Entry<Register, Integer> one : Tunes.registers(row).entrySet()) {
            if (quiet.contains(one.getKey())) {
                continue;
            }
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

    /** Writes bit 5 of the coarse column for each voice that the row syncs
     *  (SPEC.md 1.2.2, 1.12). The row does not need to set that register. */
    private static void syncs(Row row, byte[] out) {
        for (Voice voice : row.syncs()) {
            out[Chip.number(Chip.coarse(voice))] |= (byte) Columns.SYNC;
        }
    }

    /**
     * Writes the sync length of each voice, less 1, into the last three of 53
     * columns (SPEC.md 1.12.2). It is the length that the row sets, or
     * otherwise the one that the voice keeps (YMXS, SPEC.md 1.6). A row has
     * one length for both passes. If the first pass and the loop differ, that
     * is an error for a voice in {@code read}, whose length this row or a tick
     * reads. For another voice the length of the first pass is written.
     */
    private static void lengths(Passes passes, int f, boolean[] read, byte[] out, int at) {
        for (Voice voice : Voice.values()) {
            int length = passes.lengths()[f][voice.ordinal()];
            int loop = passes.loopLengths()[f][voice.ordinal()];
            if (length != loop && read[voice.ordinal()]) {
                throw new IllegalArgumentException("row " + at + ": voice " + voice
                        + " has a sync length of " + length + " in the first pass and of "
                        + loop + " in the loop, and a row has one sync length column a voice");
            }
            out[Columns.LENGTH + voice.ordinal()] = (byte) (length - 1);
        }
    }

    /** Whether a sync length is above 1, so that one of its columns is not 0
     *  (SPEC.md 1.12.2, 3.3.5). */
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

    /** The value for the count column, which is the data register of the
     *  timer (SPEC.md 1.9). All 256 values are valid, also 0. */
    private static int counted(int count, int at) {
        if (count < 0 || count > Chip.MOST_COUNT) {
            throw new IllegalArgumentException("row " + at + ": a count of " + count
                    + ", and the count column reaches 0 to " + Chip.MOST_COUNT);
        }
        return count;
    }

    /** Bit 4 of the control column for a count of 0, which the MFP counts as
     *  256 (SPEC.md 1.1, 1.9). */
    private static int marked(int count) {
        return count == 0 ? Columns.COUNT_VALUE : 0;
    }

    private static int resets(boolean timer, boolean place) {
        return (timer ? Columns.TIMER_RESET : 0) | (place ? Columns.PLACE_RESET : 0);
    }

    /** The value of the control register for a prescaler (SPEC.md 1.9). */
    static int select(Prescaler prescaler) {
        int by = Chip.divides(prescaler);
        for (int i = 1; i < Columns.PRESCALER.length; i++) {
            if (Columns.PRESCALER[i] == by) {
                return i;
            }
        }
        throw new IllegalArgumentException("no select divides by " + by);
    }

    /** The effect of a timer (SPEC.md 2.3). */
    static int effect(Timer timer) {
        for (int i = 0; i < TIMERS.length; i++) {
            if (TIMERS[i] == timer) {
                return i;
            }
        }
        throw new IllegalArgumentException("no effect runs on Timer " + timer);
    }

    /** The timer of effect {@code i} (SPEC.md 2.3). */
    static Timer timer(int i) {
        return TIMERS[i];
    }

    /** Marks a source that is never started, so that its marker column does
     *  not follow from a target. The marker is then in column 0, as in all
     *  earlier versions. */
    private static final int UNSTARTED = Integer.MIN_VALUE;

    /**
     * For each source, the column of its marker, or -1 for a target that
     * fills its byte, the number of its target, whether every start of it
     * uses a transformation, and whether one on setR7 does. The last two
     * select the counted form for high keys, and the bits for the ports of
     * the mixer (SPEC.md 3.1.6; rule 2(f)).
     */
    private record Marks(int[] column, int[] target, boolean[] keyed, boolean[] mixer) {
    }

    /** The marks of the sources, which follow from the targets of their
     *  starts in both passes (SPEC.md 2.1, 3.2.1). {@code sources} has the
     *  sources in the order of their first start, and {@code started} their
     *  numbers in the tune.
     *
     *  @throws IllegalArgumentException if two targets of a source of two or
     *      three columns need the marker in different columns (rule 2(d)), or
     *      if a source is used on setR7 and on another target (rule 2(f)) */
    private static Marks markers(List<Row> rows, Passes passes, List<Integer> started,
                                 List<Source> sources) {
        int count = sources.size();
        int[] marker = new int[count];
        int[] target = new int[count];
        // The target of the last start of each source, for the error of rule
        // 2(f).
        Target[] last = new Target[count];
        boolean[] identity = new boolean[count];
        boolean[] mixer = new boolean[count];
        Arrays.fill(marker, UNSTARTED);   // a source that is never
                                          // started has its marker in column
                                          // 0, as in all earlier versions
        Arrays.fill(target, UNSTARTED);
        for (int f = 0; f < rows.size(); f++) {
            for (Map.Entry<Timer, Operation> op : Tunes.operations(rows.get(f)).entrySet()) {
                // Copy from frame does not have a table. Its marker is in the
                // player (SPEC.md 3.1.7).
                if (!(op.getValue() instanceof Start start) || start.source() == Tunes.FRAME) {
                    continue;
                }
                int n = started.indexOf(start.source());
                String name = sources.get(n).name();
                boolean single = Tunes.columns(sources.get(n)) == 1;
                for (Tunes.Kept one : passes.after(f, op.getKey())) {
                    Target on = one.target().orElseThrow();
                    int number = Tunes.number(on);
                    boolean through = !Tunes.isPitch(on) && !Tunes.isIdentity(one.parts(on));
                    identity[n] |= !through;
                    mixer[n] |= through && number == Columns.MIXER_TARGET;
                    // -1 is a target whose register needs all eight bits. Its
                    // rows do not have room for a marker, so the player
                    // counts them (SPEC.md 3.1). A source on a pitch target
                    // has one column (SPEC.md 3.7).
                    int at = Tunes.isPitch(on) ? 0 : Columns.MARKER[number];
                    // The marker of a source of one column is in column 0 for
                    // every other target. If one target needs eight bits, the
                    // rows are counted for all of them (SPEC.md 3.1.6).
                    if (marker[n] != UNSTARTED && marker[n] != at && !single) {
                        throw new IllegalArgumentException("the source " + name
                                + " runs on targets that mark column " + marker[n]
                                + " and column " + at + ", and a source has one"
                                + " marker column (SPEC.md rule 2(d))");
                    }
                    // On setR7 every row of the source has the direction bits
                    // of the two ports. A tick on another target would write
                    // them to its register too (rule 2(f)).
                    if (target[n] != UNSTARTED && target[n] != number
                            && (target[n] == Columns.MIXER_TARGET
                            || number == Columns.MIXER_TARGET)) {
                        Target other = number == Columns.MIXER_TARGET ? last[n] : on;
                        throw new IllegalArgumentException("the source " + name
                                + " runs on setR7 and on " + Tunes.name(other)
                                + ", and every row of a source on setR7 has bits 7 and 6 set"
                                + " (SPEC.md rule 2(f))");
                    }
                    marker[n] = marker[n] == -1 ? -1 : at;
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
     * Encodes the sources as DTX1 tables, with a column of bytes for each
     * value of the target. In a marked source, bit 7 of the marker column is
     * only set in the last row. In a counted source every bit belongs to the
     * value. A target that needs all eight bits must have a counted source.
     * So must a source of one column that is only used through
     * transformations, if one of its keys is 128 or more (SPEC.md 3.1.6,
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
            // A player stores the stride of the columns, align(R), in a word
            // (SPEC.md 3.1.3, section 8).
            if (Tunes.columns(source) > 1 && values.size() > Columns.MOST_WIDE_ROWS) {
                throw new IllegalArgumentException("the source " + source.name()
                        + " has " + Tunes.columns(source) + " columns and " + values.size()
                        + " rows, and such a source is " + Columns.MOST_WIDE_ROWS
                        + " rows at most");
            }
            // The counted handler counts the rows in a word (SPEC.md section
            // 8).
            if (counted && values.size() > Columns.MOST_COUNTED_ROWS) {
                throw new IllegalArgumentException("the source " + source.name()
                        + " fills its byte and has " + values.size() + " rows, and such a"
                        + " source is " + Columns.MOST_COUNTED_ROWS + " rows at most");
            }
            // A tick of a counted source writes the whole byte. On setR7 the
            // direction bits of the two ports must therefore be in the source
            // (SPEC.md rule 2(f)).
            int ports = counted && marks.target()[n] == Columns.MIXER_TARGET
                    ? Columns.PORTS : 0;
            int at = counted || marker[n] == UNSTARTED ? 0 : marker[n];
            byte[][] columns = new byte[Tunes.columns(source)][values.size()];
            for (int r = 0; r < values.size(); r++) {
                for (int c = 0; c < columns.length; c++) {
                    int value = values.get(r).get(c);
                    // On setR7 key k is stored as k + 192, which has the
                    // direction bits of both ports (SPEC.md 6, rule 2(f)).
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

    /** Whether a source of one column has a value of 128 or more, for which
     *  bit 7 cannot be the marker (SPEC.md 3.2.1). */
    private static boolean pastMarker(List<List<Integer>> values) {
        for (List<Integer> row : values) {
            if (row.get(0) >= Sources.MARK) {
                return true;
            }
        }
        return false;
    }

    /** The kind of a source for a report, by its shape. The format itself
     *  does not have kinds: the use of a source determines what it is
     *  (SPEC.md 2.2). */
    private static int kind(Source source) {
        int rows = Tunes.size(source.table());
        boolean repeats = source.table().repeat().isPresent();
        if (!repeats) {
            return Effects.DRUM;
        }
        return rows == 1 ? Effects.BUZZER : Effects.SID;
    }
}
