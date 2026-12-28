package org.ymxr;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import org.jspecify.annotations.Nullable;
import org.ymxs.Chip;
import org.ymxs.Tunes;
import org.ymxs.YMXS.Change;
import org.ymxs.YMXS.Cut;
import org.ymxs.YMXS.Operation;
import org.ymxs.YMXS.PitchBuzzer;
import org.ymxs.YMXS.Register;
import org.ymxs.YMXS.Row;
import org.ymxs.YMXS.Source;
import org.ymxs.YMXS.Start;
import org.ymxs.YMXS.Stop;
import org.ymxs.YMXS.Table;
import org.ymxs.YMXS.Target;
import org.ymxs.YMXS.Timer;
import org.ymxs.YMXS.Voice;

/**
 * The part of a tune on the pitch targets, 31 to 34 (SPEC.md 1.14, 2.1, 3.7).
 * It makes another tune, whose sources on these targets are those of the
 * file: one column, with new numbers for the levels. {@link Schema} then
 * writes these sources and their starts as it writes all others. The pitch
 * columns and the pitch block come from here.
 *
 * <p>A row of the file has one value for the first pass and for the loop.
 * {@code pass} is 0 for the first one and 1 for the loop. Before the repeat
 * row both are the same.
 */
final class Pitches {

    /** Marks the absence of a start or an effect. */
    private static final int NONE = -1;

    /** The cut of an effect before its first start. */
    private static final Cut FIRST = new Cut(0, 0);

    /** A start of the tune. */
    private static final class TimerStart {

        final int row;
        final Timer timer;
        final Start start;

        /** Null if the target is not a pitch target. */
        final @Nullable Pair pair;

        /** The start before this one on the same timer, and the one whose
         *  effect still runs, for each pass. Both are indexes in the list of
         *  the starts, or NONE. */
        final int[] before = {NONE, NONE};
        final int[] under = {NONE, NONE};

        /** Whether a deferred start waits for its switch in both passes,
         *  because the source before it is known to run. */
        boolean waits;

        /** The values of this source when the next start comes, or null
         *  without a next start. */
        @Nullable Running ends;

        /** Whether the start in the file resets the place, although that of
         *  the tune does not ({@link #places}). */
        boolean resets;

        TimerStart(int row, Timer timer, Start start, @Nullable Pair pair) {
            this.row = row;
            this.timer = timer;
            this.start = start;
            this.pair = pair;
        }

        Running ends() {
            return Objects.requireNonNull(ends);
        }
    }

    /** The note, the detune and the cut with which a source runs. A source
     *  that is not on a pitch target has only the cut. */
    private record Running(@Nullable Pair pair, int note, int detune, Cut cut) {

        /** Which value of the source a change sets to another one, its note,
         *  its detune or its cut, or an empty text. */
        String changes(Change change) {
            if (pair != null && change.note().orElse(note) != note) {
                return "note";
            }
            if (pair != null && change.detune().orElse(detune) != detune) {
                return "detune";
            }
            return change.cut().orElse(cut).equals(cut) ? "" : "cut";
        }
    }

    /** A source of the tune that a timer starts on a pitch target (SPEC.md
     *  3.7). */
    private static final class Pair {

        final int effect;
        final int source;
        final Target target;
        final boolean buzzer;

        /** The first of the two registers of the period: R0, R2, R4 or
         *  R11. */
        final int register;

        /** The levels in the rows of the source, from the lowest number
         *  on. */
        final List<Integer> levels;

        /** The numbers of the detunes that the rows select for the source, in
         *  the order of their first use. */
        final List<Integer> detunes = new ArrayList<>();

        /** Whether the effect plays the source under a cut of the cut index,
         *  or whether a deferred start comes to the source or from it.
         *  {@code waits} is whether such a start waits while the source runs,
         *  and {@code again} whether that is one of this pair (SPEC.md
         *  3.7). */
        boolean cuts;
        boolean waits;
        boolean again;

        /** The source of the file, after {@link #share}. */
        @Nullable FileSource file;

        Pair(int effect, int source, Target target, List<Integer> levels) {
            this.effect = effect;
            this.source = source;
            this.target = target;
            this.buzzer = target instanceof PitchBuzzer;
            this.register = Chip.number(Tunes.registers(target).get(0));
            this.levels = levels;
        }

        FileSource file() {
            if (file == null) {
                throw new IllegalStateException("source " + source + " is not in the file");
            }
            return file;
        }
    }

    /** A source of the file for one pair, or for several on different
     *  effects. */
    private static final class FileSource {

        /** Its number in the tune, and that in the new tune. */
        final int source;
        int number;

        final List<Pair> pairs = new ArrayList<>();
        List<Integer> detunes = List.of();

        /** The levels of the tune for each level of the file: more than one
         *  if they have the same entry in every detune. */
        List<List<Integer>> ranks = List.of();

        /** The detunes with their numbers in the file, each as the entries
         *  for the levels of the file. A number that is still free has an
         *  empty list. */
        final List<List<Integer>> list = new ArrayList<>();

        FileSource(int source) {
            this.source = source;
        }

        /** The level in the file for a level of the tune. */
        int level(int level) {
            int value = 0;
            while (!ranks.get(value).contains(level)) {
                value++;
            }
            return value;
        }
    }

    /** A row that sets the note and the detune of an effect. {@code ons} has
     *  the pair that runs in each pass, and {@code cuts} its cut. */
    private static final class NoteRow {

        final int row;
        final int effect;
        final int note;
        final int detune;
        final List<Pair> ons;
        final List<Cut> cuts;
        boolean coarse;

        /** The number of the detune in the lists of both pairs. */
        int number;

        NoteRow(int row, int effect, int note, int detune, List<Pair> ons, List<Cut> cuts,
                boolean coarse) {
            this.row = row;
            this.effect = effect;
            this.note = note;
            this.detune = detune;
            this.ons = ons;
            this.cuts = cuts;
            this.coarse = coarse;
        }
    }

    /** A register that rows set while a source on a pitch target of this
     *  timer writes it. {@code rows} has the rows of the original tune. The
     *  file leaves the register out if {@code start} is NONE. Otherwise the
     *  source runs only up to the switch to this deferred start, and the file
     *  has the register. */
    private record Conflict(Timer timer, Target target, Register register, int start,
                            List<Integer> rows) {
    }

    private final org.ymxs.YMXS.Tune tune;
    private final List<Row> rows;
    private final int repeat;
    private final Schema.Passes passes;

    /** The row of the original tune for each row, for the errors. */
    private final int[] frames;

    /** The rows of the tune that this makes. */
    private final List<Row> out;

    /** The starts of the tune by row, and in a row by timer, A to D. */
    private final List<TimerStart> starts = new ArrayList<>();

    /** The index of each start by its row and its effect. */
    private final int[][] at;

    /** For each pass, row and effect, the last start up to the row, and the
     *  start whose effect runs when the row writes its registers. Both are
     *  indexes in {@code starts}, or NONE. {@code cuts} has the cut of that
     *  effect. A deferred start is here as if it was performed at its row, and
     *  {@code waits} has the starts that can still run until then, for each
     *  effect with a pair. */
    private final int[][][] lasts;
    private final int[][][] runs;
    private final Cut[][][] cuts;
    private final Waits[] waits = {Waits.NONE, Waits.NONE, Waits.NONE, Waits.NONE};

    /** The pairs in the order in which they first start, and the sources of
     *  the file for them. */
    private final List<Pair> pairs = new ArrayList<>();
    private final List<FileSource> sources = new ArrayList<>();

    /** The rows that set a note, and the registers for the warnings. */
    private final List<NoteRow> notes = new ArrayList<>();
    private final List<Conflict> conflicts = new ArrayList<>();

    /** The periods of the scale for the tones and of that for the buzzer, and
     *  the highest entry of each that the tune uses, or NONE. */
    private final int[][] periods = {{}, {}};
    private final int[] highest = {NONE, NONE};

    private Pitches(org.ymxs.YMXS.Tune tune, int repeat, Schema.Passes passes, int[] frames) {
        this.tune = tune;
        this.rows = Tunes.rows(tune);
        this.repeat = repeat;
        this.passes = passes;
        this.frames = frames;
        this.out = new ArrayList<>(rows);
        this.at = new int[rows.size()][4];
        this.lasts = new int[2][rows.size()][];
        this.runs = new int[2][rows.size()][];
        this.cuts = new Cut[2][rows.size()][];
    }

    /** The part of this tune on the pitch targets, or null if no start is on
     *  one. */
    static @Nullable Pitches of(org.ymxs.YMXS.Tune tune, int repeat, Schema.Passes passes,
                                int[] frames) {
        Pitches made = new Pitches(tune, repeat, passes, frames);
        made.findStarts();
        if (made.pairs.isEmpty()) {
            return null;
        }
        made.walk();
        made.places();
        made.overlaps();
        made.findNotes();
        made.registers();
        made.values();
        made.share();
        made.lists();
        return made;
    }

    /** Whether an effect plays a source on a pitch target under a cut, or has
     *  a deferred start to or from one, which needs version 18 of the file
     *  (SPEC.md 3.3.5). */
    boolean parted() {
        return pairs.stream().anyMatch(one -> one.cuts);
    }

    /** Finds the starts and the pairs. An error is about a source or a start
     *  that the player does not have for a pitch target. */
    private void findStarts() {
        for (int f = 0; f < rows.size(); f++) {
            for (Map.Entry<Timer, Operation> one : Tunes.operations(rows.get(f)).entrySet()) {
                if (!(one.getValue() instanceof Start start)) {
                    continue;
                }
                int i = Schema.effect(one.getKey());
                List<Target> ons = passes.targets(f, one.getKey());
                Pair pair = null;
                if (ons.stream().anyMatch(Tunes::isPitch)) {
                    limits(f, one.getKey(), start, ons);
                    pair = pair(i, start.source(), ons.get(0));
                }
                at[f][i] = starts.size();
                starts.add(new TimerStart(f, one.getKey(), start, pair));
            }
        }
    }

    /** Reports an error if a start on a pitch target is not one that the
     *  player has. {@code ons} has its target in each pass. */
    private void limits(int f, Timer timer, Start start, List<Target> ons) {
        String name = Tunes.name(ons.get(0));
        if (ons.size() > 1) {
            throw new IllegalArgumentException("row " + frames[f] + ": Timer " + timer
                    + " starts on the target the timer keeps, " + name + " in the first pass"
                    + " and " + Tunes.name(ons.get(1)) + " in the loop, and a start on a pitch"
                    + " target has one target");
        }
        Source source = tune.sources().get(start.source() - 1);
        if (source.table().repeat().isEmpty()) {
            throw new IllegalArgumentException("the source " + source.name() + " runs on "
                    + name + " and plays once, and a source there repeats from row 0");
        }
        int from = source.table().repeat().getAsInt();
        if (from != 0) {
            throw new IllegalArgumentException("the source " + source.name() + " runs on "
                    + name + " and repeats from row " + from + ", and a source there repeats"
                    + " from row 0");
        }
        if (Tunes.size(source) > Pitch.ROWS) {
            throw new IllegalArgumentException("the source " + source.name() + " runs on "
                    + name + " and has " + Tunes.size(source) + " rows, and a source there is "
                    + Pitch.ROWS + " rows at most");
        }
    }

    /** The pair of this effect, source and target. */
    private Pair pair(int effect, int source, Target target) {
        for (Pair one : pairs) {
            if (one.effect == effect && one.source == source && one.target.equals(target)) {
                return one;
            }
        }
        Set<Integer> levels = new TreeSet<>();
        for (List<Integer> row : tune.sources().get(source - 1).table().rows()) {
            levels.add(row.get(0));
        }
        Pair made = new Pair(effect, source, target, List.copyOf(levels));
        pairs.add(made);
        return made;
    }

    /** Finds the effects that run at each row, with their cuts, the start
     *  before each start, and the starts that wait for their switch. */
    private void walk() {
        int[] now = {NONE, NONE, NONE, NONE};
        int[] last = now.clone();
        Cut[] cut = {FIRST, FIRST, FIRST, FIRST};
        for (int pass = 0; pass < 2; pass++) {
            if (pass == 1) {
                lasts[1] = lasts[0].clone();
                runs[1] = runs[0].clone();
                cuts[1] = cuts[0].clone();
            }
            for (int f = pass == 0 ? 0 : repeat; f < rows.size(); f++) {
                for (Map.Entry<Timer, Operation> one
                        : Tunes.operations(rows.get(f)).entrySet()) {
                    int i = Schema.effect(one.getKey());
                    if (one.getValue() instanceof Stop) {
                        now[i] = NONE;
                    } else if (one.getValue() instanceof Change change) {
                        cut[i] = change.cut().orElse(cut[i]);
                    } else if (one.getValue() instanceof Start start) {
                        int n = at[f][i];
                        for (int both = pass; both < 2; both++) {
                            starts.get(n).before[both] = last[i];
                            starts.get(n).under[both] = now[i];
                        }
                        if (now[i] != NONE) {
                            TimerStart under = starts.get(now[i]);
                            under.ends = running(under.pair, before(pass, f, one.getKey()),
                                    cut[i]);
                        }
                        now[i] = n;
                        last[i] = n;
                        cut[i] = Tunes.cut(tune, start);
                    }
                }
                lasts[pass][f] = last.clone();
                runs[pass][f] = now.clone();
                cuts[pass][f] = cut.clone();
                for (Timer timer : rows.get(f).restores()) {
                    now[Schema.effect(timer)] = NONE;
                }
            }
        }
        for (TimerStart start : starts) {
            if (start.start.deferred()) {
                defers(start);
            }
        }
        for (int i = 0; i < 4; i++) {
            if (pitched(i)) {
                int effect = i;
                waits[i] = Waits.of(rows.size(), repeat, tune.rate(),
                        (pass, f) -> timerRow(pass, f, effect));
            }
        }
        for (TimerStart start : starts) {
            Pair pair = start.pair;
            if (start.start.deferred() && pair != null) {
                pair.again |= again(start, pair);
            }
        }
    }

    /** Whether the source of this pair can still run at the row of this start,
     *  which is one of the same pair. */
    private boolean again(TimerStart start, Pair pair) {
        for (int pass = 0; pass < 2; pass++) {
            List<Integer> before =
                    new ArrayList<>(earlier(pass, start.row, pair.effect, false));
            if (start.under[pass] != NONE) {
                before.add(start.under[pass]);
            }
            if (before.stream().anyMatch(one -> starts.get(one).pair == pair)) {
                return true;
            }
        }
        return false;
    }

    /** Finds whether this deferred start is known to wait, and sets the first
     *  two flags of the pairs before it and after it. */
    private void defers(TimerStart start) {
        start.waits = true;
        if (start.pair != null) {
            start.pair.cuts = true;
        }
        for (int under : start.under) {
            if (under == NONE) {
                start.waits = false;
                continue;
            }
            TimerStart before = starts.get(under);
            start.waits &= Tunes.repeats(tune, before.start.source());
            if (before.pair != null) {
                before.pair.cuts = true;
                before.pair.waits = true;
            }
        }
    }

    /** Whether effect {@code i} has a start on a pitch target. */
    private boolean pitched(int i) {
        return pairs.stream().anyMatch(one -> one.effect == i);
    }

    /** The values of a source with this pair, or null, from those that its
     *  timer keeps. */
    private static Running running(@Nullable Pair pair, Tunes.Kept kept, Cut cut) {
        return pair == null ? new Running(null, 0, 0, cut) : new Running(pair,
                kept.note().orElseThrow(), kept.detune().orElseThrow(), cut);
    }

    /** What row {@code f} does to the timer of effect {@code i}. A source of
     *  one row on a pitch target has two in the file. */
    private Waits.TimerRow timerRow(int pass, int f, int i) {
        Timer timer = Schema.timer(i);
        Waits.TimerRow row = new Waits.TimerRow();
        row.restores = rows.get(f).restores().contains(timer);
        Operation operation = rows.get(f).operations().get(timer);
        if (operation instanceof Stop) {
            row.stops = true;
        } else if (operation instanceof Start start) {
            Tunes.Kept kept = after(pass, f, timer);
            row.starts = true;
            row.deferred = start.deferred();
            row.repeats = Tunes.repeats(tune, start.source());
            row.select = Schema.select(kept.prescaler().orElseThrow());
            row.count = kept.count().orElseThrow();
            row.rows = Tunes.size(Tunes.cut(tune, start));
            if (starts.get(at[f][i]).pair != null && Tunes.size(tune, start.source()) == 1) {
                row.rows = 2;
            }
            row.timer = start.change().timerReset();
            row.place = start.change().placeReset();
        } else if (operation instanceof Change change) {
            row.select = change.prescaler().map(Schema::select).orElse(-1);
            row.count = change.count().orElse(-1);
            row.rows = change.cut().map(cut -> Math.max(2, Tunes.size(cut))).orElse(-1);
            row.timer = change.timerReset();
            row.place = change.placeReset();
        }
        return row;
    }

    /** The starts on effect {@code i} that can still run at row {@code f},
     *  because a later one waits for its switch. If {@code operates} is false,
     *  that is before the operation of the row. */
    private List<Integer> earlier(int pass, int f, int i, boolean operates) {
        return startsOf(operates ? waits[i].after() : waits[i].before(), pass, f, i);
    }

    /** The starts of effect {@code i} in a list of the waits for row
     *  {@code f}. An effect without a pair has no lists. */
    private List<Integer> startsOf(List<List<List<Integer>>> lists, int pass, int f, int i) {
        return lists.isEmpty() ? List.of()
                : lists.get(pass).get(f).stream().map(row -> at[row][i]).toList();
    }

    /** The start that can wait for its switch at row {@code f}, if this start
     *  or one that can still run is on a pitch target, or NONE. */
    private int waiting(int pass, int f, int i) {
        List<Integer> can = new ArrayList<>(earlier(pass, f, i, true));
        int last = runs[pass][f][i];
        if (!can.isEmpty()) {
            can.add(last);
        }
        return can.stream().anyMatch(n -> starts.get(n).pair != null) ? last : NONE;
    }

    /** The values of each source that can run on effect {@code i} before the
     *  change in row {@code f}. */
    private List<Running> running(int pass, int f, int i) {
        List<Running> all = new ArrayList<>();
        for (int n : earlier(pass, f, i, true)) {
            all.add(starts.get(n).ends());
        }
        int last = runs[pass][f][i];
        if (last != NONE) {
            all.add(running(starts.get(last).pair, before(pass, f, Schema.timer(i)),
                    cutBefore(pass, f, i)));
        }
        return all;
    }

    /** The pair that runs on effect {@code i} when row {@code f} writes its
     *  registers, or null. */
    private @Nullable Pair plays(int pass, int f, int i) {
        int n = runs[pass][f][i];
        return n == NONE ? null : starts.get(n).pair;
    }

    /** The pair that runs there in one of the passes, that of the first pass
     *  if both have one. */
    private Pair either(int f, int i) {
        Pair on = plays(0, f, i);
        if (on == null) {
            on = plays(1, f, i);
        }
        if (on == null) {
            throw new IllegalStateException("row " + f + " has no pitch source on effect " + i);
        }
        return on;
    }

    /** The values that {@code timer} keeps after row {@code f} in this
     *  pass. */
    private Tunes.Kept after(int pass, int f, Timer timer) {
        return Schema.Passes.of((pass == 0 ? passes.first() : passes.loop()).get(f), timer);
    }

    /** The values that {@code timer} keeps before row {@code f} in this
     *  pass. */
    private Tunes.Kept before(int pass, int f, Timer timer) {
        if (pass == 1 && f == repeat) {
            return Schema.Passes.of(passes.first().getLast(), timer);
        }
        return f == 0 ? Tunes.Kept.NONE : after(pass, f - 1, timer);
    }

    /** The cut under which effect {@code i} runs before row {@code f} in this
     *  pass. */
    private Cut cutBefore(int pass, int f, int i) {
        if (pass == 1 && f == repeat) {
            return cuts[0][rows.size() - 1][i];
        }
        return f == 0 ? FIRST : cuts[pass][f - 1][i];
    }

    /**
     * Reports an error for a start without a place reset for which the player
     * does not have the place of the tune. The player has the place of a
     * source on a pitch target in the vector of the timer, and that of
     * another source in the tick handler. A deferred start that waits for its
     * switch begins at the row after the last one of the source before it,
     * which the player has for every two sources.
     *
     * <p>If a stop, a restore or another start comes while a deferred start can
     * wait, it is not known which source ran last, so the place must be right
     * after each of them.
     *
     * <p>A source of one row has two in the file, and its place in the tune is
     * always 0. A start after it therefore resets the place in the file. That
     * is an error if the start can also come after another source, or if a
     * deferred start after it begins at another row than the first one of its
     * cut.
     */
    private void places() {
        for (int n = 0; n < starts.size(); n++) {
            TimerStart now = starts.get(n);
            if (now.start.change().placeReset()) {
                continue;
            }
            int size = Tunes.size(tune, now.start.source());
            Cut cut = Tunes.cut(tune, now.start);
            // goes is whether the start has the right place without a reset, and
            // resets whether it has it with one. single is the number of a
            // source of one row, or 0, and open whether the start comes after
            // it or after another source in the same pass, or waits for its
            // switch.
            boolean goes = true;
            boolean resets = true;
            int single = 0;
            boolean open = false;
            for (int pass = 0; pass < 2; pass++) {
                Earliest earliest = earliest(pass, n);
                open |= earliest.immediate().size() > 1;
                for (int before : earliest.immediate()) {
                    Pair last = starts.get(before).pair;
                    if ((last == null) != (now.pair == null)) {
                        throw new IllegalArgumentException("row " + frames[now.row] + ": Timer "
                                + now.timer + " starts on " + Tunes.name(target(pass, n))
                                + " without placeReset after a source on "
                                + Tunes.name(target(pass, before))
                                + ", and a start between a pitch target and another one needs"
                                + " placeReset");
                    }
                    if (last != null && Tunes.size(tune, last.source) == 1) {
                        goes &= size == 1;
                        single = last.source;
                    } else {
                        resets = false;
                    }
                }
                for (int before : earliest.later()) {
                    TimerStart last = starts.get(before);
                    int begins = last.ends().cut().last() + 1;
                    if (last.pair != null && Tunes.size(tune, last.pair.source) == 1) {
                        goes &= place(begins, size, cut) == place(begins + 1, size, cut);
                        single = last.pair.source;
                        open = true;
                    } else if (last.pair == null && before != now.under[pass]) {
                        // a change can have set another cut after the next start
                        resets = false;
                    }
                    resets &= place(begins, size, cut) == cut.first();
                }
            }
            if (goes) {
                continue;
            }
            String name = tune.sources().get(single - 1).name();
            if (!resets && open) {
                throw new IllegalArgumentException("row " + frames[now.row] + ": Timer "
                        + now.timer + " starts on " + Tunes.name(target(0, n))
                        + " without placeReset after the source " + name + " of one row, and a"
                        + " source of one row has two in the file");
            }
            if (!resets) {
                throw new IllegalArgumentException("row " + frames[now.row] + ": Timer "
                        + now.timer + " starts on " + Tunes.name(target(0, n))
                        + " without placeReset, in one pass after the source " + name
                        + " of one row and in the other after a longer one, and a source of one"
                        + " row has two in the file");
            }
            now.resets = true;
        }
    }

    /** The starts whose source can be the last one that ran before a start:
     *  those after which it is performed at its row, and those after which it
     *  waits for its switch. */
    private record Earliest(List<Integer> immediate, List<Integer> later) {
    }

    private Earliest earliest(int pass, int n) {
        TimerStart now = starts.get(n);
        int i = Schema.effect(now.timer);
        List<Integer> earlier = new ArrayList<>(
                startsOf(waits[i].places(), pass, now.row, i));
        List<Integer> later = List.of();
        int under = now.under[pass];
        if (now.start.deferred() && under != NONE) {
            later = earlier;
            later.add(under);
            if (Tunes.repeats(tune, starts.get(under).start.source())) {
                return new Earliest(List.of(), later);
            }
            earlier = new ArrayList<>();
        }
        if (now.before[pass] != NONE) {
            earlier.add(now.before[pass]);
        }
        return new Earliest(earlier, later);
    }

    /** The row at which a source of this many rows begins under a cut, if a
     *  source before it ends before this row (YMXS, SPEC.md 3.5.3). */
    private static int place(int row, int size, Cut cut) {
        int at = row % size;
        return at < cut.first() || at > cut.last() ? cut.first() : at;
    }

    /** The target of a start in this pass. */
    private Target target(int pass, int n) {
        return after(pass, starts.get(n).row, starts.get(n).timer).target().orElseThrow();
    }

    /** Finds the rows that set a note and a detune: each start on a pitch
     *  target, and each change that sets another note, detune or cut for one
     *  that runs. The player has a tick handler for each row that a source
     *  plays, and for another cut it makes them again, as for another note
     *  (SPEC.md 1.11.1). */
    private void findNotes() {
        for (int f = 0; f < rows.size(); f++) {
            for (Map.Entry<Timer, Operation> one : Tunes.operations(rows.get(f)).entrySet()) {
                Timer timer = one.getKey();
                int i = Schema.effect(timer);
                boolean recuts = one.getValue() instanceof Change change
                        && adapt(f, i, timer, change);
                boolean part = one.getValue() instanceof Start start
                        && !Schema.whole(tune, start);
                Pair once = plays(0, f, i);
                Pair again = plays(1, f, i);
                if (once != null) {
                    once.cuts |= recuts || part;
                }
                if (again != null) {
                    again.cuts |= recuts || part;
                }
                if (once == null && again == null) {
                    continue;
                }
                boolean coarse = true;
                if (one.getValue() instanceof Change change) {
                    if (!recuts && !(once != null && moves(0, f, timer))
                            && !(again != null && moves(1, f, timer))) {
                        continue;
                    }
                    coarse = change.placeReset() || recuts;
                }
                if (once == null || again == null) {
                    throw new IllegalArgumentException("row " + frames[f] + ": Timer " + timer
                            + " changes the note or the detune of a source on "
                            + Tunes.name(either(f, i).target) + " that runs in one pass"
                            + " alone, and a row of the file does so in both or in neither");
                }
                note(f, i, timer, List.of(once, again), coarse);
            }
        }
    }

    /** Whether row {@code f} changes the note or the detune of the timer in
     *  this pass. */
    private boolean moves(int pass, int f, Timer timer) {
        Tunes.Kept was = before(pass, f, timer);
        Tunes.Kept is = after(pass, f, timer);
        return !was.note().equals(is.note()) || !was.detune().equals(is.detune());
    }

    /**
     * Leaves out the mapping of a change on an effect that has a source on a
     * pitch target, because such a source does not use it. It also leaves out
     * the cut, except where the source then plays other rows than before, and
     * returns whether that is so. On an idle timer a change only sets the
     * values for the next start (YMXS, SPEC.md 4.3), which writes these
     * columns.
     *
     * <p>A row has one mapping column and one cut column for both passes. If
     * one pass needs a column for an effect on another target, and the last
     * source in the other pass is on a pitch target, that is an error. It is
     * also one if a source on a pitch target gets another cut and runs in one
     * pass alone, because the row also sets the note.
     */
    private boolean adapt(int f, int i, Timer timer, Change change) {
        if (!pitched(i)) {
            return false;
        }
        for (int pass = 0; pass < 2; pass++) {
            int start = waiting(pass, f, i);
            if (start != NONE) {
                meanwhile(f, i, timer, change, start);
                return false;
            }
        }
        boolean pitch = false;
        boolean others = false;
        String needs = "";
        int plays = 0;
        boolean recuts = false;
        for (int pass = 0; pass < 2; pass++) {
            boolean running = runs[pass][f][i] != NONE;
            if (onPitch(lasts[pass][f][i])) {
                pitch = true;
                if (running) {
                    plays++;
                    Cut was = cutBefore(pass, f, i);
                    recuts |= !change.cut().orElse(was).equals(was);
                }
            } else if (running) {
                others = true;
                Tunes.Kept was = before(pass, f, timer);
                if (change.cut().isPresent()) {
                    needs = "cut";
                } else if (change.mapping().entrySet().stream().anyMatch(part ->
                        was.part(part.getKey()) != part.getValue())) {
                    needs = "mapping";
                }
            }
        }
        if (others && !pitch) {
            return false;
        }
        if (recuts && plays < 2) {
            needs = "cut";
        }
        if (!needs.isEmpty()) {
            throw inOnePass(f, timer, needs);
        }
        operate(f, timer, new Change(change.prescaler(), change.count(), Map.of(),
                recuts ? change.cut() : Optional.empty(), change.note(), change.detune(),
                change.timerReset(), change.placeReset()));
        return recuts;
    }

    /**
     * Does the same for a change in a row where {@code start} can wait for its
     * switch. The player makes the tick handlers of the new source in its row,
     * and those of the source before it can still be in use, so there is no
     * space for others. Such a change therefore leaves the note, the detune and
     * the cut of each source that can run as they are, and is an error
     * otherwise.
     *
     * <p>The mapping of the change is for a source on another target. The row
     * also sets it if a source on a pitch target runs already, which does not
     * use it.
     */
    private void meanwhile(int f, int i, Timer timer, Change change, int start) {
        boolean maps = false;
        boolean alone = false;
        for (int pass = 0; pass < 2; pass++) {
            boolean others = false;
            for (Running one : running(pass, f, i)) {
                String what = one.changes(change);
                if (!what.isEmpty()) {
                    throw new IllegalArgumentException("row " + frames[f] + ": Timer " + timer
                            + " changes the " + what + " while the start of row "
                            + frames[starts.get(start).row] + " can still wait, and a row changes"
                            + " the note, the detune or the cut of a source on a pitch target"
                            + " before such a start or after its switch");
                }
                others |= one.pair() == null;
            }
            maps |= others && !change.mapping().isEmpty();
            alone |= onPitch(lasts[pass][f][i]) && !others;
        }
        if (maps && alone) {
            throw inOnePass(f, timer, "mapping");
        }
        operate(f, timer, new Change(change.prescaler(), change.count(),
                maps ? change.mapping() : Map.of(), Optional.empty(), change.note(),
                change.detune(), change.timerReset(), change.placeReset()));
    }

    /** The error for a change that needs a column of the file in one pass,
     *  while a source on a pitch target runs in the other one. */
    private IllegalArgumentException inOnePass(int f, Timer timer, String what) {
        return new IllegalArgumentException("row " + frames[f] + ": Timer " + timer
                + " changes the " + what + " of an effect that is on a pitch target in one pass"
                + " alone, and a row of the file does so in both or in neither");
    }

    /** Replaces the operation of a timer in row {@code f} of the new tune. */
    private void operate(int f, Timer timer, Operation operation) {
        Row row = out.get(f);
        Map<Timer, Operation> operations = new EnumMap<>(Timer.class);
        operations.putAll(row.operations());
        operations.put(timer, operation);
        out.set(f, new Row(row.registers(), operations, row.syncs(), row.syncSteps(),
                row.claims(), row.restores()));
    }

    /**
     * Adds a row that sets the note and the detune that the timer keeps after
     * it. {@code always} is true if the row starts a source, resets the place
     * or sets another cut. The coarse bit is then 1, and otherwise if the high
     * byte of a period changes in one of the passes (SPEC.md 1.14).
     */
    private void note(int f, int i, Timer timer, List<Pair> ons, boolean always) {
        Tunes.Kept once = after(0, f, timer);
        Tunes.Kept again = after(1, f, timer);
        int note = both(f, timer, "note", once.note().orElseThrow(), again.note().orElseThrow());
        int detune = both(f, timer, "detune", once.detune().orElseThrow(),
                again.detune().orElseThrow());
        boolean coarse = always;
        for (int pass = 0; pass < 2; pass++) {
            Pair on = ons.get(pass);
            if (!on.detunes.contains(detune)) {
                on.detunes.add(detune);
            }
            int scale = on.buzzer ? 1 : 0;
            if (periods[scale].length == 0) {
                periods[scale] = Tunes.periods(Tunes.scale(tune, on.target).orElseThrow(),
                        Tunes.LAST_NOTE + 1);
            }
            for (int level : on.levels) {
                int entry = note + entry(detune, level);
                highest[scale] = Math.max(highest[scale], entry);
                if (!coarse) {
                    Tunes.Kept was = before(pass, f, timer);
                    int before = was.note().orElseThrow()
                            + entry(was.detune().orElseThrow(), level);
                    coarse = periods[scale][entry] >> 8 != periods[scale][before] >> 8;
                }
            }
        }
        notes.add(new NoteRow(f, i, note, detune, ons,
                List.of(cuts[0][f][i], cuts[1][f][i]), coarse));
    }

    /** The value that a timer keeps in both passes. */
    private int both(int f, Timer timer, String name, int first, int loop) {
        if (first != loop) {
            throw new IllegalArgumentException("row " + frames[f] + ": Timer " + timer
                    + " plays at the " + name + " the timer keeps, " + first + " in the first"
                    + " pass and " + loop + " in the loop, and a row has one for both: set the"
                    + " note and the detune in this row");
        }
        return first;
    }

    /** The distance of a level from the note in a detune. */
    private int entry(int detune, int level) {
        return tune.detunes().get(detune - 1).entries().get(level);
    }

    /**
     * Leaves out each register that a row sets while a source on a pitch
     * target writes it. The frame writes the registers after the effects, and
     * a tick writes the high byte of a period only if it changes, so the
     * register could keep the value of the row. There is a warning for it,
     * except in the row that starts the source, where the start writes the
     * period. A row that restores the timer sets the value for after the
     * source, and keeps it.
     *
     * <p>It also leaves out the sync of a voice whose period such a source
     * writes (YMXS, SPEC.md 3.9.3). A register or a sync that is left out in
     * one pass alone is an error.
     *
     * <p>A deferred start counts as performed from the row after it on. The
     * source before it can still run then, and a register of that one stays,
     * with a warning.
     */
    private void registers() {
        for (int f = 0; f < rows.size(); f++) {
            Row row = rows.get(f);
            for (Register register : Tunes.registers(row).keySet()) {
                int n = Chip.number(register);
                int once = writer(0, f, n, true);
                int again = writer(1, f, n, true);
                if (once == NONE && again == NONE) {
                    meets(f, register);
                    continue;
                }
                inBoth(f, once, again, "sets " + register);
                set(f, register, null);
                if (!begins(0, f, once) || !begins(1, f, again)) {
                    warn(f, once, register, NONE);
                }
            }
            for (Voice voice : Voice.values()) {
                int once = writer(0, f, 2 * voice.ordinal(), false);
                int again = writer(1, f, 2 * voice.ordinal(), false);
                if (!row.syncs().contains(voice) || once == NONE && again == NONE) {
                    continue;
                }
                inBoth(f, once, again, "syncs voice " + voice);
                Row now = out.get(f);
                Set<Voice> syncs = EnumSet.copyOf(now.syncs());
                syncs.remove(voice);
                out.set(f, new Row(now.registers(), now.operations(), syncs, now.syncSteps(),
                        now.claims(), now.restores()));
            }
        }
    }

    /** Reports an error if the source of a start on a pitch target writes a
     *  register in one pass alone. {@code what} is the action of the row on
     *  this register. */
    private void inBoth(int f, int once, int again, String what) {
        if (once == NONE || again == NONE) {
            int n = Math.max(once, again);
            throw new IllegalArgumentException("row " + frames[f] + ": the row " + what
                    + " while Timer " + starts.get(n).timer + " plays on "
                    + Tunes.name(pairOf(n).target) + " in one pass alone, and a row of the"
                    + " file does so in both or in neither");
        }
    }

    /** Whether this start is on a pitch target. {@code n} can be NONE. */
    private boolean onPitch(int n) {
        return n != NONE && starts.get(n).pair != null;
    }

    /** The pair of a start on a pitch target. */
    private Pair pairOf(int n) {
        return Objects.requireNonNull(starts.get(n).pair);
    }

    /** Whether start {@code n} writes the period in row {@code f}, and does
     *  not wait for its switch then. */
    private boolean begins(int pass, int f, int n) {
        return starts.get(n).row == f
                && earlier(pass, f, Schema.effect(starts.get(n).timer), true).isEmpty();
    }

    /**
     * The start whose source on a pitch target writes its periods to register
     * {@code n} when row {@code f} writes its registers, or NONE. That is the
     * one on the first timer. If {@code stays} is true, a timer that the row
     * restores does not count.
     *
     * <p>In the row of a deferred start that waits for its switch, it is the
     * source before the start. If the start waits in one pass alone, the row
     * leaves out the registers of both sources: the new one writes its period
     * after the switch.
     */
    private int writer(int pass, int f, int n, boolean stays) {
        for (Timer timer : Timer.values()) {
            int last = runs[pass][f][Schema.effect(timer)];
            if (last == NONE || stays && rows.get(f).restores().contains(timer)) {
                continue;
            }
            TimerStart now = starts.get(last);
            if (now.row == f && now.start.deferred() && writes(now.under[pass], n)) {
                return now.under[pass];
            }
            if (writes(last, n) && !(now.row == f && now.waits)) {
                return last;
            }
        }
        return NONE;
    }

    /** Whether the source of a start is on a pitch target and writes its
     *  periods to register {@code n}. {@code start} can be NONE. */
    private boolean writes(int start, int n) {
        return onPitch(start)
                && (pairOf(start).register == n || pairOf(start).register + 1 == n);
    }

    /** Adds a row for the warning about a register that the file has, although
     *  a source on a pitch target can still write it, because the start after
     *  this source waits for its switch. */
    private void meets(int f, Register register) {
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < 4; i++) {
                for (int n : earlier(pass, f, i, true)) {
                    if (writes(n, Chip.number(register))
                            && !rows.get(f).restores().contains(Schema.timer(i))) {
                        warn(f, n, register, runs[pass][f][i]);
                    }
                }
            }
        }
    }

    /**
     * Reports an error if another effect writes a register of the period of a
     * source on a pitch target while both run. A tick of that source leaves
     * out a byte that is the same as in the row before (SPEC.md 5.1.4), so the
     * value of the other effect would remain.
     *
     * <p>The error is only about effects that are known to run. A source that
     * plays once can end before the source on the pitch target starts, and a
     * deferred start can come after that source. For both YMXS has a warning
     * (YMXS rule 2).
     */
    private void overlaps() {
        for (int pass = 0; pass < 2; pass++) {
            for (int f = pass * repeat; f < rows.size(); f++) {
                Set<Timer> restores = rows.get(f).restores();
                for (Timer timer : Timer.values()) {
                    int n = known(pass, f, timer);
                    if (!onPitch(n) || restores.contains(timer)) {
                        continue;
                    }
                    for (Timer second : Timer.values()) {
                        int other = known(pass, f, second);
                        if (second == timer || other == NONE || restores.contains(second)) {
                            continue;
                        }
                        Target target = target(pass, other);
                        for (Register register : Tunes.registers(target)) {
                            if (writes(n, Chip.number(register))) {
                                throw new IllegalArgumentException("row " + frames[f] + ": Timer "
                                        + timer + " plays on " + Tunes.name(pairOf(n).target)
                                        + " while Timer " + second + " runs on "
                                        + Tunes.name(target) + ", and both write " + register
                                        + ", which this version leaves to a later one"
                                        + " (SPEC.md section 8)");
                            }
                        }
                    }
                }
            }
        }
    }

    /** The start whose source a timer has after row {@code f}, or NONE if that
     *  is not known. In the row of a deferred start it is the source before it.
     *  A source on a pitch target runs after such a start once the switch is
     *  certain. For another source this is left open. */
    private int known(int pass, int f, Timer timer) {
        int n = runs[pass][f][Schema.effect(timer)];
        if (n != NONE && starts.get(n).row == f && !switched(pass, f, n, true)) {
            n = starts.get(n).under[pass];
            if (n == NONE || !switched(pass, f, n, false)) {
                return NONE;
            }
        } else if (n == NONE || !switched(pass, f, n, true)) {
            return NONE;
        }
        TimerStart now = starts.get(n);
        return now.row == f || Tunes.repeats(tune, now.start.source()) ? n : NONE;
    }

    /** Whether the source of a start is known to run at row {@code f}, before
     *  or after the operation of the row, if a deferred start of it could
     *  wait. */
    private boolean switched(int pass, int f, int n, boolean operates) {
        TimerStart now = starts.get(n);
        return !now.start.deferred() || now.pair != null
                && earlier(pass, f, Schema.effect(now.timer), operates).isEmpty();
    }

    /** Sets a register in row {@code f} of the new tune, or leaves it out if
     *  {@code value} is null. */
    private void set(int f, Register register, @Nullable Integer value) {
        Row row = out.get(f);
        Map<Register, Integer> registers = new EnumMap<>(Register.class);
        registers.putAll(row.registers());
        if (value == null) {
            registers.remove(register);
        } else {
            registers.put(register, value);
        }
        out.set(f, new Row(registers, row.operations(), row.syncs(), row.syncSteps(),
                row.claims(), row.restores()));
    }

    /** Adds a row for the warning about this register under the source of
     *  start {@code n}. {@code before} is the deferred start that ends this
     *  source, or NONE. */
    private void warn(int f, int n, Register register, int before) {
        Timer timer = starts.get(n).timer;
        Target target = pairOf(n).target;
        Conflict found = null;
        for (Conflict one : conflicts) {
            if (one.timer() == timer && one.target().equals(target)
                    && one.register() == register
                    && (one.start() == NONE) == (before == NONE)) {
                found = one;
            }
        }
        if (found == null) {
            found = new Conflict(timer, target, register, before, new ArrayList<>());
            conflicts.add(found);
        }
        if (!found.rows().contains(frames[f])) {
            found.rows().add(frames[f]);
        }
    }

    /** One warning for each timer, target and register that rows set under a
     *  source, and one for each that rows set while such a source can still
     *  run. */
    List<String> warnings() {
        List<String> said = new ArrayList<>();
        for (Conflict one : conflicts) {
            int rows = one.rows().size() - 1;
            String more = rows > 0 ? ", as in " + rows + " more" : "";
            String sets = "row " + one.rows().get(0) + ": the row sets " + one.register();
            String plays = "Timer " + one.timer() + " plays on " + Tunes.name(one.target());
            said.add(one.start() == NONE
                    ? sets + " while " + plays + ", and the file leaves the register out" + more
                    : sets + " while the start of row " + frames[starts.get(one.start()).row]
                            + " can still wait, and " + plays + " until its switch" + more);
        }
        return said;
    }

    /** The value that the rows last set in each register, and whether the
     *  file has left it out. */
    private static final class Values {

        final int[] value = new int[14];
        final boolean[] stale = new boolean[14];

        /** Reads a row of the tune and the same row of the new tune. */
        void row(Row row, Row made) {
            for (Map.Entry<Register, Integer> one : row.registers().entrySet()) {
                int n = Chip.number(one.getKey());
                value[n] = one.getValue();
                stale[n] = !made.registers().containsKey(one.getKey());
            }
        }

        /** Sets these values to those of {@code other}. */
        void set(Values other) {
            System.arraycopy(other.value, 0, value, 0, value.length);
            System.arraycopy(other.stale, 0, stale, 0, stale.length);
        }
    }

    /**
     * Sets a register again in a row that reads its frame value, if the file
     * has left out the last row that set it. A frame sync reads it, and so
     * does copy from frame (YMXS, SPEC.md 3.8.1, 3.9.3). In such a row the
     * frame does not write the register itself. It is an error if the value
     * differs between the two passes, or if one of them does not read it in
     * this row.
     */
    private void values() {
        Values first = new Values();
        Values loop = new Values();
        Values end = new Values();
        for (int f = 0; f < rows.size(); f++) {
            end.row(rows.get(f), out.get(f));
        }
        for (int f = 0; f < rows.size(); f++) {
            if (f == repeat) {
                loop.set(end);
            }
            first.row(rows.get(f), out.get(f));
            loop.row(rows.get(f), out.get(f));
            for (Register register : Register.values()) {
                int n = Chip.number(register);
                if (!first.stale[n] && !loop.stale[n]) {
                    continue;
                }
                Reads once = reads(0, f, register);
                Reads again = reads(1, f, register);
                if (!(once != Reads.NO && first.stale[n])
                        && !(again != Reads.NO && loop.stale[n])) {
                    continue;
                }
                if (once != Reads.ALONE || again != Reads.ALONE
                        || first.value[n] != loop.value[n]) {
                    if (deferredCopy(f, register)) {
                        throw new IllegalArgumentException("row " + frames[f] + ": copy from"
                                + " frame starts deferred and reads " + register + ", whose"
                                + " value the file leaves out because a source on a pitch"
                                + " target runs on it until the switch");
                    }
                    throw new IllegalArgumentException("row " + frames[f] + ": copy from frame"
                            + " or a sync reads " + register + ", whose value the file leaves"
                            + " out because a source on a pitch target ran on it: set "
                            + register + " in this row");
                }
                set(f, register, first.value[n]);
                first.stale[n] = false;
                loop.stale[n] = false;
            }
        }
    }

    /** Whether row {@code f} starts copy from frame on this register deferred,
     *  while a source on a pitch target runs on it. */
    private boolean deferredCopy(int f, Register register) {
        return starts.stream().anyMatch(now -> now.row == f && now.start.deferred()
                && now.start.source() == Tunes.FRAME
                && Arrays.stream(now.under).anyMatch(under ->
                        writes(under, Chip.number(register))));
    }

    /** Whether a row reads the frame value of a register, and whether it can
     *  set the register for that alone. */
    private enum Reads { NO, ALONE, SHARED }

    /**
     * Whether row {@code f}, or a tick after it, reads the frame value of the
     * register. It is ALONE if the row can set the register for that alone:
     * no other effect runs on it, no source on a pitch target can still run on
     * it until a switch, and copy from frame does not start later.
     */
    private Reads reads(int pass, int f, Register register) {
        int number = Chip.number(register);
        boolean copies = false;
        boolean alone = true;
        boolean switched = true;
        for (Timer timer : Timer.values()) {
            int i = Schema.effect(timer);
            switched &= earlier(pass, f, i, true).stream().noneMatch(n -> writes(n, number));
            int n = runs[pass][f][i];
            if (n == NONE || !Tunes.registers(after(pass, f, timer).target().orElseThrow())
                    .contains(register)) {
                continue;
            }
            TimerStart now = starts.get(n);
            if (now.pair != null && now.row == f && now.waits) {
                continue; // it writes its periods from the switch on
            }
            if (now.start.source() != Tunes.FRAME) {
                alone = false;
                continue;
            }
            copies = true;
            switched &= !(now.row == f && now.start.deferred());
        }
        boolean syncs = number < 6 && out.get(f).syncs().contains(Voice.values()[number / 2])
                && alone && !copies;
        return !copies && !syncs ? Reads.NO : alone && switched ? Reads.ALONE : Reads.SHARED;
    }

    /**
     * Makes the sources of the file. Pairs of one source on different effects
     * share one if the order of the levels is the same in the detunes of all
     * of them. A timer that starts a source on two targets has two pairs, and
     * so the file has the source twice.
     */
    private void share() {
        for (Pair one : pairs) {
            Clash clash = clash(one, one.detunes);
            List<List<Integer>> ranks = ranks(one, one.detunes);
            String source = tune.sources().get(one.source - 1).name();
            if (clash != null) {
                throw new IllegalArgumentException("the source " + source + " runs on "
                        + Tunes.name(one.target) + " with detune " + clash.rises() + ", "
                        + tune.detunes().get(clash.rises() - 1).name() + ", where level "
                        + clash.low() + " is below level " + clash.high() + ", and with detune "
                        + clash.falls() + ", " + tune.detunes().get(clash.falls() - 1).name()
                        + ", where it is above it, and the player has one order for the levels"
                        + " of a source");
            }
            if (one.buzzer && ranks.size() > Pitch.LEVELS / 2) {
                throw new IllegalArgumentException("the source " + source + " runs on "
                        + Tunes.name(one.target) + " with " + ranks.size() + " levels, and a"
                        + " source there has " + Pitch.LEVELS / 2 + " levels at most");
            }
            FileSource file = null;
            for (FileSource other : sources) {
                if (file == null && other.source == one.source && joins(other, one)) {
                    file = other;
                }
            }
            if (file == null) {
                file = new FileSource(one.source);
                sources.add(file);
            }
            one.file = file;
            file.pairs.add(one);
            file.detunes = Schema.union(file.detunes, one.detunes);
            file.ranks = ranks(one, file.detunes);
        }
    }

    /** Whether the pair can use this source of the file. */
    private boolean joins(FileSource file, Pair one) {
        List<Integer> detunes = Schema.union(file.detunes, one.detunes);
        return file.pairs.stream().noneMatch(other -> other.effect == one.effect)
                && clash(one, detunes) == null && detunes.size() <= Pitch.DETUNES
                && !(one.buzzer && ranks(one, detunes).size() > Pitch.LEVELS / 2);
    }

    /** Two levels in another order in two detunes: {@code low} is below
     *  {@code high} in the detune {@code rises}, and above it in the detune
     *  {@code falls}. */
    private record Clash(int low, int high, int rises, int falls) {
    }

    /**
     * The first two levels of a pair that are in another order in two of these
     * detunes, or null. The player writes the two halves of a tone in an order
     * that depends on which of two levels has the higher pitch, so this order
     * must be the same in every detune (SPEC.md 3.7). For the buzzer there is
     * no such order.
     */
    private @Nullable Clash clash(Pair one, List<Integer> detunes) {
        if (one.buzzer) {
            return null;
        }
        for (int low : one.levels) {
            for (int high : one.levels) {
                if (high <= low) {
                    continue;
                }
                int rises = 0;
                int falls = 0;
                for (int detune : detunes) {
                    int rise = entry(detune, high) - entry(detune, low);
                    rises = rise > 0 && rises == 0 ? detune : rises;
                    falls = rise < 0 && falls == 0 ? detune : falls;
                }
                if (rises != 0 && falls != 0) {
                    return new Clash(low, high, rises, falls);
                }
            }
        }
        return null;
    }

    /**
     * The levels of a pair in the order of their entries in these detunes, or
     * for the buzzer in that of their numbers. Levels with the same entry in
     * each of the detunes are one rank.
     */
    private List<List<Integer>> ranks(Pair one, List<Integer> detunes) {
        List<Integer> levels = new ArrayList<>(one.levels);
        if (!one.buzzer) {
            Map<Integer, Long> sums = new HashMap<>();
            for (int level : levels) {
                sums.put(level, detunes.stream().mapToLong(detune -> entry(detune, level))
                        .sum());
            }
            levels.sort(Comparator.comparing(sums::get));
        }
        List<List<Integer>> ranks = new ArrayList<>();
        for (int level : levels) {
            List<Integer> same = null;
            for (List<Integer> rank : ranks) {
                if (same == null && detunes.stream().allMatch(detune ->
                        entry(detune, rank.get(0)) == entry(detune, level))) {
                    same = rank;
                }
            }
            if (same == null) {
                same = new ArrayList<>();
                ranks.add(same);
            }
            same.add(level);
        }
        return ranks;
    }

    /** A detune as the entries for the levels of the file. The player needs
     *  two levels, so a source with one has its entry twice. */
    private List<Integer> entries(FileSource file, int detune) {
        List<Integer> made = new ArrayList<>();
        for (List<Integer> rank : file.ranks) {
            made.add(entry(detune, rank.get(0)));
        }
        if (made.size() == 1) {
            made.add(made.get(0));
        }
        return made;
    }

    /**
     * Numbers the detunes. A row has one number for both passes. If another
     * source runs in the loop, the detune is therefore at the same place in
     * the lists of both.
     *
     * <p>A new note is in the registers after the frame, or after the first
     * tick whose row has another level than the row before it (YMXS, SPEC.md
     * 3.10.6). The rows that a source plays can have one level alone, and two
     * levels of the tune can be one in the file, whose tick then leaves the
     * period out. Each row that sets a note of such a source therefore has the
     * coarse bit, so that the frame writes the period.
     */
    private void lists() {
        for (NoteRow one : notes) {
            List<FileSource> in = new ArrayList<>();
            List<List<Integer>> entries = new ArrayList<>();
            for (int pass = 0; pass < 2; pass++) {
                Pair on = one.ons.get(pass);
                FileSource file = on.file();
                if (!in.contains(file)) {
                    in.add(file);
                    entries.add(entries(file, one.detune));
                    one.coarse |= file.ranks.size() < on.levels.size();
                }
                one.coarse |= single(on, one.cuts.get(pass));
            }
            one.number = place(in, entries, false);
            if (one.number == NONE) {
                one.number = place(in, entries, true);
            }
            if (one.number >= Pitch.DETUNES) {
                Pair on = one.ons.get(0);
                if (one.ons.get(1).file().list.size() > on.file().list.size()) {
                    on = one.ons.get(1);
                }
                throw new IllegalArgumentException("the source "
                        + tune.sources().get(on.source - 1).name() + " runs on "
                        + Tunes.name(on.target) + " with more than " + Pitch.DETUNES
                        + " detunes, and the number of a detune is one byte");
            }
            for (int i = 0; i < in.size(); i++) {
                List<List<Integer>> list = in.get(i).list;
                while (list.size() <= one.number) {
                    list.add(List.of());
                }
                list.set(one.number, entries.get(i));
            }
        }
        // A number that is still free is not selected, and has the first
        // detune.
        for (FileSource one : sources) {
            List<Integer> used = one.list.stream().filter(entries -> !entries.isEmpty())
                    .findFirst().orElseThrow();
            one.list.replaceAll(entries -> entries.isEmpty() ? used : entries);
        }
    }

    /** Whether the rows of a cut have one level in the file. */
    private boolean single(Pair on, Cut cut) {
        return tune.sources().get(on.source - 1).table().rows()
                .subList(cut.first(), cut.last() + 1).stream()
                .map(row -> on.file().level(row.get(0))).distinct().count() == 1;
    }

    /** The first number at which each of the lists has the entries for it, or
     *  NONE. If {@code free} is true, the number can also be free in a
     *  list. */
    private static int place(List<FileSource> in, List<List<Integer>> entries, boolean free) {
        for (int number = 0; ; number++) {
            boolean fits = true;
            boolean ended = true;
            for (int i = 0; i < in.size(); i++) {
                List<List<Integer>> list = in.get(i).list;
                if (number < list.size()) {
                    ended = false;
                    fits &= list.get(number).equals(entries.get(i))
                            || free && list.get(number).isEmpty();
                } else {
                    fits &= free;
                }
            }
            if (fits) {
                return number;
            }
            if (ended) {
                return NONE;
            }
        }
    }

    /** The new tune. The sources of the file for pitch targets come after
     *  those of the tune, and have the same rows. Only a source of one row has
     *  it twice there. */
    org.ymxs.YMXS.Tune tuned() {
        List<Source> list = new ArrayList<>(tune.sources());
        for (FileSource one : sources) {
            list.add(source(one));
            one.number = list.size();
        }
        for (TimerStart now : starts) {
            if (now.pair == null && !now.resets) {
                continue;
            }
            Change change = now.start.change();
            boolean whole = now.pair != null && Schema.whole(tune, now.start);
            operate(now.row, now.timer, new Start(
                    now.pair == null ? now.start.source() : now.pair.file().number,
                    now.start.target(), now.start.deferred(), new Change(change.prescaler(),
                    change.count(), change.mapping(), whole ? Optional.empty() : change.cut(),
                    change.note(), change.detune(), change.timerReset(),
                    change.placeReset() || now.resets)));
        }
        return new org.ymxs.YMXS.Tune(tune.title(), tune.composer(), tune.writer(), tune.rate(),
                list, tune.transformations(), new Table<>(out, tune.table().repeat()),
                tune.author(), tune.comments(), tune.toneScale(), tune.buzzerScale(),
                tune.detunes());
    }

    /** A source as the file has it. A row for the buzzer has the level in
     *  bits 6 to 4 and the shape below it. The player needs two rows, so a
     *  source of one row has it twice (SPEC.md 3.7). */
    private Source source(FileSource one) {
        Source source = tune.sources().get(one.source - 1);
        List<Integer> values = new ArrayList<>();
        for (List<Integer> row : source.table().rows()) {
            int value = one.level(row.get(0));
            values.add(one.pairs.get(0).buzzer ? value << 4 | row.get(1) : value);
        }
        if (values.size() == 1) {
            values.add(values.get(0));
        }
        return Tunes.repeating(source.name(), values, 0);
    }

    /** Writes the pitch columns into a table with all groups (SPEC.md
     *  1.14). */
    void write(byte[][] column) {
        for (NoteRow one : notes) {
            int first = Columns.PITCH + one.effect;
            column[first][one.row] = (byte) one.number;
            column[first + 4][one.row] = (byte) (Pitch.SET | (one.coarse ? Pitch.COARSE : 0)
                    | one.note >> 8);
            column[first + 8][one.row] = (byte) one.note;
        }
    }

    /** The pitch block. {@code started} has the numbers of the sources of the
     *  new tune in the order of the file. */
    Pitch block(List<Integer> started) {
        List<Pitch.Scale> scales = new ArrayList<>();
        for (Optional<org.ymxs.YMXS.Scale> scale
                : List.of(tune.toneScale(), tune.buzzerScale())) {
            int most = highest[scales.size()];
            scales.add(most == NONE ? new Pitch.Scale(0, 0, 0) : new Pitch.Scale(
                    scale.orElseThrow().period(), most + 1, scale.orElseThrow().octave()));
        }
        List<Pitch.Pair> made = new ArrayList<>();
        Map<List<Integer>, Integer> lists = new LinkedHashMap<>();
        Map<List<Integer>, Integer> detunes = new LinkedHashMap<>();
        for (int n = 0; n < started.size(); n++) {
            for (FileSource one : sources) {
                if (one.number != started.get(n)) {
                    continue;
                }
                List<Integer> list = new ArrayList<>();
                for (List<Integer> entries : one.list) {
                    list.add(detunes.computeIfAbsent(entries, ignored -> detunes.size()));
                }
                int at = lists.computeIfAbsent(list, ignored -> lists.size());
                for (Pair pair : one.pairs) {
                    made.add(new Pitch.Pair(pair.effect, n + 1, Tunes.number(pair.target),
                            Math.max(2, one.ranks.size()), at, pair.cuts, pair.waits,
                            pair.again));
                }
            }
        }
        return new Pitch(scales, made, List.copyOf(lists.keySet()),
                List.copyOf(detunes.keySet())).fits();
    }

    /**
     * Reads the columns as a player does, in the first pass and in the loop.
     * After each row, each effect must play the same rows as in the tune: a
     * row is the entry of the scale for its level, and for the buzzer also its
     * shape. A deferred start counts as performed at its row, and while it can
     * wait no other row sets the note or the cut.
     *
     * @throws IllegalStateException if they differ, which is a fault of this
     *     class and not of the tune
     */
    void verify(Columns columns, List<Sources.Source> made) {
        byte[][] column = columns.column;
        int first = Columns.pitch(columns.effects);
        int[] target = new int[4];
        int[] source = new int[4];
        int[] note = new int[4];
        int[] detune = new int[4];
        int[] kept = new int[4];
        int[] cut = new int[4];
        for (int pass = 0; pass < 2; pass++) {
            for (int f = pass == 0 ? 0 : repeat; f < rows.size(); f++) {
                for (int i = 0; i < 4; i++) {
                    int on = column[Columns.EFFECT + 4 * i][f] & 0xFF;
                    int start = column[Columns.EFFECT + 4 * i + 1][f] & 0xFF;
                    int high = column[first + 4 + i][f] & 0xFF;
                    target[i] = on >= 0x80 ? on & 0x7F : target[i];
                    source[i] = start >= 0x80 ? start & 0x7F : source[i];
                    boolean recuts = false;
                    int c = Columns.cut(columns.effects, i);
                    if (c >= 0 && (column[c][f] & 0x80) != 0) {
                        kept[i] = column[c][f] & 0x7F;
                        recuts = source[i] != 0;
                    }
                    cut[i] = start >= 0x80 || recuts ? kept[i] : cut[i];
                    if ((high & Pitch.SET) != 0) {
                        note[i] = (high & Pitch.HIGH) << 8 | column[first + 8 + i][f] & 0xFF;
                        detune[i] = column[first + i][f] & 0xFF;
                        recuts = true;
                    }
                    if (recuts && start < 0x80 && waiting(pass, f, i) != NONE) {
                        throw new IllegalStateException("row " + frames[f] + ": the columns of"
                                + " Timer " + Schema.timer(i) + " change a source while a"
                                + " deferred start can wait");
                    }
                    List<List<Integer>> player = List.of();
                    if (source[i] != 0 && Pitch.is(target[i])) {
                        player = playerRows(columns, i, source[i], target[i], note[i],
                                detune[i], cut[i], made);
                    }
                    if (!player.equals(tuneRows(pass, f, i, player))) {
                        throw new IllegalStateException("row " + frames[f] + ": the columns of"
                                + " Timer " + Schema.timer(i) + " play other periods than the"
                                + " tune on a pitch target");
                    }
                    if (rows.get(f).restores().contains(Schema.timer(i))) {
                        source[i] = 0;
                    }
                }
            }
        }
    }

    /** The rows that an effect plays with these values. First come the numbers
     *  of the first and the last row, and then the entry and the shape of each
     *  row between them. The list is empty if the file does not have them. */
    private static List<List<Integer>> playerRows(Columns columns, int effect, int source,
                                                  int target, int note, int detune, int cut,
                                                  List<Sources.Source> made) {
        Pitch.Pair pair = columns.pitch.pair(effect, source);
        List<Integer> entries = pair == null || pair.target() != target ? null
                : columns.pitch.detune(pair, detune);
        byte[] values = made.get(source - 1).columns()[0];
        if (entries == null || cut > columns.cuts.size()) {
            return List.of();
        }
        Cut played = cut == 0 ? new Cut(0, values.length - 1) : columns.cuts.get(cut - 1);
        if (played.last() >= values.length) {
            return List.of();
        }
        List<List<Integer>> all = new ArrayList<>();
        all.add(List.of(played.first(), played.last()));
        for (int r = played.first(); r <= played.last(); r++) {
            int level = values[r] & 0x7F;
            int shape = 0;
            if (target == Pitch.BUZZER) {
                shape = level & 0x0F;
                level >>= 4;
            }
            if (level >= entries.size()) {
                return List.of();
            }
            all.add(List.of(note + entries.get(level), shape));
        }
        return all;
    }

    /** The same for the tune after row {@code f}. The list is empty if the
     *  effect is not on a pitch target. {@code player} has the rows of the
     *  player. The file has a source of one row twice, so each cut of it plays
     *  the same. */
    private List<List<Integer>> tuneRows(int pass, int f, int i, List<List<Integer>> player) {
        Pair on = plays(pass, f, i);
        if (on == null) {
            return List.of();
        }
        Tunes.Kept kept = after(pass, f, Schema.timer(i));
        Cut cut = cuts[pass][f][i];
        List<List<Integer>> values = tune.sources().get(on.source - 1).table().rows();
        List<List<Integer>> all = new ArrayList<>();
        all.add(List.of(cut.first(), cut.last()));
        for (List<Integer> row : values.subList(cut.first(), cut.last() + 1)) {
            all.add(List.of(kept.note().orElseThrow()
                    + entry(kept.detune().orElseThrow(), row.get(0)),
                    on.buzzer ? row.get(1) : 0));
        }
        if (values.size() == 1 && !player.isEmpty()) {
            all.set(0, player.get(0));
            while (all.size() < player.size()) {
                all.add(all.get(1));
            }
        }
        return all;
    }
}
