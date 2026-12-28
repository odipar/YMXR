package org.ymxr;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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

        /** Whether the start in the file resets the place, although that of
         *  the tune does not ({@link #places}). */
        boolean resets;

        TimerStart(int row, Timer timer, Start start, @Nullable Pair pair) {
            this.row = row;
            this.timer = timer;
            this.start = start;
            this.pair = pair;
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
    }

    /** A row that sets the note and the detune of an effect. {@code ons} has
     *  the pair that runs in each pass. */
    private static final class NoteRow {

        final int row;
        final int effect;
        final int note;
        final int detune;
        final List<Pair> ons;
        boolean coarse;

        /** The number of the detune in the lists of both pairs. */
        int number;

        NoteRow(int row, int effect, int note, int detune, List<Pair> ons, boolean coarse) {
            this.row = row;
            this.effect = effect;
            this.note = note;
            this.detune = detune;
            this.ons = ons;
            this.coarse = coarse;
        }
    }

    /** A register that rows set while a source on a pitch target of this
     *  timer writes it. {@code rows} has the rows of the original tune. */
    private record LeftOut(Timer timer, Target target, Register register, List<Integer> rows) {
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
     *  indexes in {@code starts}, or NONE. */
    private final int[][][] lasts;
    private final int[][][] runs;

    /** The pairs in the order in which they first start, and the sources of
     *  the file for them. */
    private final List<Pair> pairs = new ArrayList<>();
    private final List<FileSource> sources = new ArrayList<>();

    /** The rows that set a note, and the registers that the file leaves out,
     *  for the warnings. */
    private final List<NoteRow> notes = new ArrayList<>();
    private final List<LeftOut> leftOut = new ArrayList<>();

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
        if (!Schema.whole(tune, start)) {
            throw underCut(frames[f], name);
        }
        if (start.deferred()) {
            throw new IllegalArgumentException("row " + frames[f] + ": " + name
                    + " starts deferred, which this version leaves to a later one (SPEC.md"
                    + " section 8)");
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

    /** The error of an effect on this target with a part of its source. */
    private static IllegalArgumentException underCut(int at, String target) {
        return new IllegalArgumentException("row " + at + ": " + target + " runs under a cut,"
                + " which this version leaves to a later one (SPEC.md section 8)");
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

    /** Finds the effects that run at each row, and the start before each
     *  start. */
    private void walk() {
        int[] now = {NONE, NONE, NONE, NONE};
        int[] last = now.clone();
        for (int pass = 0; pass < 2; pass++) {
            if (pass == 1) {
                lasts[1] = lasts[0].clone();
                runs[1] = runs[0].clone();
            }
            for (int f = pass == 0 ? 0 : repeat; f < rows.size(); f++) {
                for (Map.Entry<Timer, Operation> one
                        : Tunes.operations(rows.get(f)).entrySet()) {
                    int i = Schema.effect(one.getKey());
                    if (one.getValue() instanceof Stop) {
                        now[i] = NONE;
                    } else if (one.getValue() instanceof Start) {
                        int n = at[f][i];
                        for (int both = pass; both < 2; both++) {
                            starts.get(n).before[both] = last[i];
                            starts.get(n).under[both] = now[i];
                        }
                        now[i] = n;
                        last[i] = n;
                    }
                }
                lasts[pass][f] = last.clone();
                runs[pass][f] = now.clone();
                for (Timer timer : rows.get(f).restores()) {
                    now[Schema.effect(timer)] = NONE;
                }
            }
        }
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

    /**
     * Reports an error for a start without a place reset for which the player
     * does not have the place of the tune. The player has the place of a
     * source on a pitch target in the vector of the timer, and that of
     * another source in the tick handler.
     *
     * <p>It also reports one for a deferred start while a source on a pitch
     * target runs: the ticks of that source do not make the switch.
     *
     * <p>A source of one row has two in the file, and its place in the tune is
     * always 0. A start after it therefore resets the place in the file. That
     * is an error if in the other pass another source runs before the start.
     */
    private void places() {
        for (TimerStart now : starts) {
            for (int under : now.under) {
                Pair on = under == NONE ? null : starts.get(under).pair;
                if (now.start.deferred() && on != null) {
                    throw new IllegalArgumentException("row " + frames[now.row] + ": Timer "
                            + now.timer + " defers a start while a source on "
                            + Tunes.name(on.target) + " runs, which this version leaves to a"
                            + " later one (SPEC.md section 8)");
                }
            }
            if (now.start.change().placeReset()) {
                continue;
            }
            int single = 0; // the number of a source of one row
            boolean moves = false;
            for (int pass = 0; pass < 2; pass++) {
                if (now.before[pass] == NONE) {
                    continue;
                }
                Pair last = starts.get(now.before[pass]).pair;
                if (last == null != (now.pair == null)) {
                    throw new IllegalArgumentException("row " + frames[now.row] + ": Timer "
                            + now.timer + " starts on "
                            + name(after(pass, now.row, now.timer).target())
                            + " without placeReset after a source on "
                            + name(before(pass, now.row, now.timer).target())
                            + ", and a start between a pitch target and another one needs"
                            + " placeReset");
                }
                if (last == null) {
                    continue;
                }
                if (Tunes.size(tune, last.source) == 1) {
                    single = last.source;
                } else {
                    moves = true;
                }
            }
            if (now.pair == null || single == 0
                    || Tunes.size(tune, now.start.source()) == 1) {
                continue;
            }
            if (moves) {
                throw new IllegalArgumentException("row " + frames[now.row] + ": Timer "
                        + now.timer + " starts on " + Tunes.name(now.pair.target)
                        + " without placeReset, in one pass after the source "
                        + tune.sources().get(single - 1).name() + " of one row and in the"
                        + " other after a longer one, and a source of one row has two in the"
                        + " file");
            }
            now.resets = true;
        }
    }

    private static String name(Optional<Target> target) {
        return Tunes.name(target.orElseThrow());
    }

    /** Finds the rows that set a note and a detune: each start on a pitch
     *  target, and each change that sets another note or detune for one that
     *  runs. */
    private void findNotes() {
        for (int f = 0; f < rows.size(); f++) {
            for (Map.Entry<Timer, Operation> one : Tunes.operations(rows.get(f)).entrySet()) {
                Timer timer = one.getKey();
                int i = Schema.effect(timer);
                if (one.getValue() instanceof Change change) {
                    adapt(f, i, timer, change);
                }
                Pair once = plays(0, f, i);
                Pair again = plays(1, f, i);
                if (once == null && again == null) {
                    continue;
                }
                boolean coarse = true;
                if (one.getValue() instanceof Change change) {
                    if (!(once != null && moves(0, f, timer))
                            && !(again != null && moves(1, f, timer))) {
                        continue;
                    }
                    coarse = change.placeReset();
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
     * Leaves out the mapping and the cut of a change on an effect that has a
     * source on a pitch target. Such a source does not use the mapping, and
     * plays from its first row to its last. On an idle timer a change only
     * sets the values for the next start (YMXS, SPEC.md 4.3), which writes
     * these columns.
     *
     * <p>A row has one mapping column and one cut column for both passes. If
     * one pass needs a column for an effect on another target, and the last
     * source in the other pass is on a pitch target, that is an error.
     */
    private void adapt(int f, int i, Timer timer, Change change) {
        if (pairs.stream().noneMatch(one -> one.effect == i)) {
            return;
        }
        boolean pitch = false;
        boolean others = false;
        String needs = "";
        for (int pass = 0; pass < 2; pass++) {
            int last = lasts[pass][f][i];
            Pair on = last == NONE ? null : starts.get(last).pair;
            if (on != null) {
                Cut whole = Tunes.whole(tune.sources().get(on.source - 1));
                if (runs[pass][f][i] != NONE && !change.cut().orElse(whole).equals(whole)) {
                    throw underCut(frames[f], Tunes.name(on.target));
                }
                pitch = true;
            } else if (runs[pass][f][i] != NONE) {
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
            return;
        }
        if (!needs.isEmpty()) {
            throw new IllegalArgumentException("row " + frames[f] + ": Timer " + timer
                    + " changes the " + needs + " of an effect that is on a pitch target in"
                    + " one pass alone, and a row of the file does so in both or in neither");
        }
        operate(f, timer, new Change(change.prescaler(), change.count(), Map.of(),
                Optional.empty(), change.note(), change.detune(), change.timerReset(),
                change.placeReset()));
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
     * it. The coarse bit is 1 if the row starts a source or resets the place,
     * and otherwise if the high byte of a period changes in one of the passes
     * (SPEC.md 1.14).
     */
    private void note(int f, int i, Timer timer, List<Pair> ons, boolean starts) {
        Tunes.Kept once = after(0, f, timer);
        Tunes.Kept again = after(1, f, timer);
        int note = both(f, timer, "note", once.note().orElseThrow(), again.note().orElseThrow());
        int detune = both(f, timer, "detune", once.detune().orElseThrow(),
                again.detune().orElseThrow());
        boolean coarse = starts;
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
        notes.add(new NoteRow(f, i, note, detune, ons, coarse));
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
     */
    private void registers() {
        for (int f = 0; f < rows.size(); f++) {
            Row row = rows.get(f);
            for (Register register : Tunes.registers(row).keySet()) {
                int n = Chip.number(register);
                if (writer(f, n, true, "sets " + register)) {
                    int once = writer(0, f, n, true);
                    int again = writer(1, f, n, true);
                    set(f, register, null);
                    if (starts.get(runs[0][f][once]).row != f
                            || starts.get(runs[1][f][again]).row != f) {
                        warn(f, once, register);
                    }
                }
            }
            for (Voice voice : Voice.values()) {
                if (row.syncs().contains(voice)
                        && writer(f, 2 * voice.ordinal(), false, "syncs voice " + voice)) {
                    Row now = out.get(f);
                    Set<Voice> syncs = EnumSet.copyOf(now.syncs());
                    syncs.remove(voice);
                    out.set(f, new Row(now.registers(), now.operations(), syncs,
                            now.syncSteps(), now.claims(), now.restores()));
                }
            }
        }
    }

    /** Whether an effect writes the periods of a source on a pitch target to
     *  register {@code n} when row {@code f} writes its registers. It is an
     *  error if one does so in one pass alone, and {@code what} is the action
     *  of the row in its text. */
    private boolean writer(int f, int n, boolean stays, String what) {
        int once = writer(0, f, n, stays);
        int again = writer(1, f, n, stays);
        if (once == NONE != (again == NONE)) {
            int i = Math.max(once, again);
            throw new IllegalArgumentException("row " + frames[f] + ": the row " + what
                    + " while Timer " + Schema.timer(i) + " plays on "
                    + Tunes.name(either(f, i).target) + " in one pass alone, and a row of the"
                    + " file does so in both or in neither");
        }
        return once != NONE;
    }

    /**
     * Reports an error if another effect writes a register of the period of a
     * source on a pitch target while both run. A tick of that source leaves
     * out a byte that is the same as in the row before (SPEC.md 5.1.4), so the
     * value of the other effect would remain.
     *
     * <p>The error is only about an effect that is known to run. A source that
     * plays once can end before the source on the pitch target starts, and a
     * deferred start can come after that source. For both YMXS has a warning
     * (YMXS rule 2).
     */
    private void overlaps() {
        for (int pass = 0; pass < 2; pass++) {
            for (int f = pass * repeat; f < rows.size(); f++) {
                Set<Timer> restores = rows.get(f).restores();
                for (Timer timer : Timer.values()) {
                    Pair on = plays(pass, f, Schema.effect(timer));
                    if (on == null || restores.contains(timer)) {
                        continue;
                    }
                    for (Timer second : Timer.values()) {
                        Target target = runsOn(pass, f, second);
                        if (second == timer || target == null || restores.contains(second)) {
                            continue;
                        }
                        for (Register register : Tunes.registers(target)) {
                            int n = Chip.number(register);
                            if (n == on.register || n == on.register + 1) {
                                throw new IllegalArgumentException("row " + frames[f] + ": Timer "
                                        + timer + " plays on " + Tunes.name(on.target)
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

    /** The target to which the ticks of a timer write after row {@code f}, or
     *  null if it is not known that the timer has a source then. */
    private @Nullable Target runsOn(int pass, int f, Timer timer) {
        int n = runs[pass][f][Schema.effect(timer)];
        Tunes.Kept kept = after(pass, f, timer);
        if (n != NONE && starts.get(n).start.deferred() && starts.get(n).row == f) {
            n = starts.get(n).under[pass];
            kept = before(pass, f, timer);
        }
        if (n == NONE || starts.get(n).start.deferred()) {
            return null;
        }
        TimerStart now = starts.get(n);
        if (now.row != f && now.start.source() != Tunes.FRAME
                && tune.sources().get(now.start.source() - 1).table().repeat().isEmpty()) {
            return null;
        }
        return kept.target().orElseThrow();
    }

    /** The first effect, by timer, that does so in this pass, or NONE. If
     *  {@code stays} is true, a timer that the row restores does not
     *  count. */
    private int writer(int pass, int f, int n, boolean stays) {
        for (Timer timer : Timer.values()) {
            int i = Schema.effect(timer);
            Pair on = plays(pass, f, i);
            if (on != null && (on.register == n || on.register + 1 == n)
                    && !(stays && rows.get(f).restores().contains(timer))) {
                return i;
            }
        }
        return NONE;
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

    /** Adds a row for the warning about this register. */
    private void warn(int f, int i, Register register) {
        Target target = either(f, i).target;
        LeftOut left = null;
        for (LeftOut one : leftOut) {
            if (one.timer() == Schema.timer(i) && one.target().equals(target)
                    && one.register() == register) {
                left = one;
            }
        }
        if (left == null) {
            left = new LeftOut(Schema.timer(i), target, register, new ArrayList<>());
            leftOut.add(left);
        }
        if (!left.rows().contains(frames[f])) {
            left.rows().add(frames[f]);
        }
    }

    /** One warning for each timer, target and register that rows set under a
     *  source. */
    List<String> warnings() {
        List<String> said = new ArrayList<>();
        for (LeftOut one : leftOut) {
            int more = one.rows().size() - 1;
            said.add("row " + one.rows().get(0) + ": the row sets " + one.register()
                    + " while Timer " + one.timer() + " plays on " + Tunes.name(one.target())
                    + ", and the file leaves the register out"
                    + (more > 0 ? ", as in " + more + " more" : ""));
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

    /** Whether a row reads the frame value of a register, and whether it can
     *  set the register for that alone. */
    private enum Reads { NO, ALONE, SHARED }

    /**
     * Whether row {@code f}, or a tick after it, reads the frame value of the
     * register. It is ALONE if the row can set the register for that alone:
     * no other effect runs on it, and copy from frame does not start later.
     */
    private Reads reads(int pass, int f, Register register) {
        boolean copies = false;
        boolean alone = true;
        for (Timer timer : Timer.values()) {
            int n = runs[pass][f][Schema.effect(timer)];
            if (n == NONE || !Tunes.registers(after(pass, f, timer).target().orElseThrow())
                    .contains(register)) {
                continue;
            }
            TimerStart now = starts.get(n);
            if (now.start.source() != Tunes.FRAME) {
                alone = false;
                continue;
            }
            copies = true;
            alone &= !(now.row == f && now.start.deferred());
        }
        int n = Chip.number(register);
        boolean syncs = n < 6 && out.get(f).syncs().contains(Voice.values()[n / 2]) && alone
                && !copies;
        return !copies && !syncs ? Reads.NO : alone ? Reads.ALONE : Reads.SHARED;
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
     * 3.10.6). A source can have one level alone, and two levels of the tune
     * can be one in the file, whose tick then leaves the period out. Each row
     * that sets a note of such a source therefore has the coarse bit, so that
     * the frame writes the period.
     */
    private void lists() {
        for (NoteRow one : notes) {
            List<FileSource> in = new ArrayList<>();
            List<List<Integer>> entries = new ArrayList<>();
            for (Pair on : one.ons) {
                FileSource file = on.file();
                if (!in.contains(file)) {
                    in.add(file);
                    entries.add(entries(file, one.detune));
                    one.coarse |= file.ranks.size() == 1
                            || file.ranks.size() < on.levels.size();
                }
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
     *  those of the tune. */
    org.ymxs.YMXS.Tune tuned() {
        List<Source> list = new ArrayList<>(tune.sources());
        for (FileSource one : sources) {
            list.add(source(one));
            one.number = list.size();
        }
        for (TimerStart now : starts) {
            if (now.pair == null) {
                continue;
            }
            Change change = now.start.change();
            operate(now.row, now.timer, new Start(now.pair.file().number, now.start.target(),
                    now.start.deferred(), new Change(change.prescaler(), change.count(),
                    change.mapping(), Optional.empty(), change.note(), change.detune(),
                    change.timerReset(), change.placeReset() || now.resets)));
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
            int value = 0;
            while (!one.ranks.get(value).contains(row.get(0))) {
                value++;
            }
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
                            Math.max(2, one.ranks.size()), at));
                }
            }
        }
        return new Pitch(scales, made, List.copyOf(lists.keySet()),
                List.copyOf(detunes.keySet())).fits();
    }

    /**
     * Reads the columns as a player does, in the first pass and in the loop.
     * After each row, each effect must have the same rows as in the tune: a
     * row is the entry of the scale for its level, and for the buzzer also its
     * shape.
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
        for (int pass = 0; pass < 2; pass++) {
            for (int f = pass == 0 ? 0 : repeat; f < rows.size(); f++) {
                for (int i = 0; i < 4; i++) {
                    int on = column[Columns.EFFECT + 4 * i][f] & 0xFF;
                    int start = column[Columns.EFFECT + 4 * i + 1][f] & 0xFF;
                    int high = column[first + 4 + i][f] & 0xFF;
                    target[i] = on >= 0x80 ? on & 0x7F : target[i];
                    source[i] = start >= 0x80 ? start & 0x7F : source[i];
                    if ((high & Pitch.SET) != 0) {
                        note[i] = (high & Pitch.HIGH) << 8 | column[first + 8 + i][f] & 0xFF;
                        detune[i] = column[first + i][f] & 0xFF;
                    }
                    List<List<Integer>> player = List.of();
                    if (source[i] != 0 && Pitch.is(target[i])) {
                        player = playerRows(columns.pitch, i, source[i], target[i], note[i],
                                detune[i], made);
                    }
                    if (!player.equals(tuneRows(pass, f, i))) {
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

    /** The entry and the shape for each row that an effect plays with these
     *  values. The list is empty if the block does not have them. */
    private static List<List<Integer>> playerRows(Pitch block, int effect, int source,
                                                  int target, int note, int detune,
                                                  List<Sources.Source> made) {
        Pitch.Pair pair = block.pair(effect, source);
        List<Integer> entries = pair == null || pair.target() != target ? null
                : block.detune(pair, detune);
        if (entries == null) {
            return List.of();
        }
        List<List<Integer>> played = new ArrayList<>();
        for (byte value : made.get(source - 1).columns()[0]) {
            int level = value & 0x7F;
            int shape = 0;
            if (target == Pitch.BUZZER) {
                shape = level & 0x0F;
                level >>= 4;
            }
            if (level >= entries.size()) {
                return List.of();
            }
            played.add(List.of(note + entries.get(level), shape));
        }
        return played;
    }

    /** The entry and the shape for each row that an effect plays in the tune
     *  after row {@code f}. The list is empty if it is not on a pitch
     *  target. */
    private List<List<Integer>> tuneRows(int pass, int f, int i) {
        Pair on = plays(pass, f, i);
        if (on == null) {
            return List.of();
        }
        Tunes.Kept kept = after(pass, f, Schema.timer(i));
        int note = kept.note().orElseThrow();
        List<List<Integer>> played = new ArrayList<>();
        for (List<Integer> row : tune.sources().get(on.source - 1).table().rows()) {
            played.add(List.of(note + entry(kept.detune().orElseThrow(), row.get(0)),
                    on.buzzer ? row.get(1) : 0));
        }
        return played.size() == 1 ? Collections.nCopies(2, played.get(0)) : played;
    }
}
