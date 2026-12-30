package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.ymxs.Check;
import org.ymxs.Chip;
import org.ymxs.Tunes;
import org.ymxs.YMXS.Change;
import org.ymxs.YMXS.Cut;
import org.ymxs.YMXS.Metadata;
import org.ymxs.YMXS.Operation;
import org.ymxs.YMXS.Prescaler;
import org.ymxs.YMXS.Register;
import org.ymxs.YMXS.Row;
import org.ymxs.YMXS.SetVoice;
import org.ymxs.YMXS.Source;
import org.ymxs.YMXS.Start;
import org.ymxs.YMXS.Table;
import org.ymxs.YMXS.Target;
import org.ymxs.YMXS.Timer;
import org.ymxs.YMXS.Transformation;
import org.ymxs.YMXS.Tune;
import org.ymxs.YMXS.Voice;

/**
 * Tests tunes of version 13 in which a start or a change leaves out some
 * values, so that those of the timer stay in use (YMXS, SPEC.md 1.7). At
 * every start, in the first pass and in the loop, the player of the converted
 * tune file must have the same target, select, count and mapping as YMXS. If
 * the columns cannot express this, the writer must report an error
 * (doc/ymxs.md).
 */
final class KeptTest {

    private static final Prescaler BY_4 = Chip.prescaler(4);
    private static final Prescaler BY_10 = Chip.prescaler(10);

    /** A change without any field or reset. A start with it leaves out every
     *  value, and uses all rows of its source. */
    private static final Change LEAVES = new Change(Optional.empty(), OptionalInt.empty(),
            Map.of(), Optional.empty(), false, false);

    private static final Source TWELVE = Tunes.repeating("square 12", List.of(12, 0), 0);
    private static final Source TEN = Tunes.repeating("square 10", List.of(10, 0), 0);
    private static final Transformation HALF = new Transformation("half",
            List.of(0, 0, 1, 1, 2, 2, 3, 3, 4, 4, 5, 5, 6, 6, 7, 7));
    private static final Transformation THIRD = new Transformation("third",
            List.of(0, 0, 0, 1, 1, 1, 2, 2, 2, 3, 3, 3, 4, 4, 4, 5));

    private static Tune tune(List<Source> sources, List<Transformation> transformations,
                             List<Row> rows, int repeat) {
        return new Tune(new Metadata("kept", "", "KeptTest"), 50, sources, transformations,
                repeat < rows.size() ? Tunes.repeating(rows, repeat) : Tunes.once(rows));
    }

    private static Tune tune(List<Row> rows, int repeat) {
        return tune(List.of(TWELVE, TEN), List.of(HALF, THIRD), rows, repeat);
    }

    private static Row row(Timer timer, Operation operation) {
        return new Row(Map.of(), Map.of(timer, operation), Set.of(), Map.of(), Set.of(), Set.of());
    }

    /** A start of this source on setR8 with this rate and both resets. */
    private static Start struck(int source, Prescaler prescaler, int count) {
        return Tunes.starting(source, Tunes.setting(Register.R8), prescaler, count, true, true,
                false, Map.of(), Tunes.whole(TWELVE));
    }

    /** A start of this source that leaves out every value, without resets. */
    private static Start leaving(int source) {
        return new Start(source, Optional.empty(), false, LEAVES);
    }

    private static Change bend(int count) {
        return new Change(Optional.empty(), OptionalInt.of(count), Map.of(), Optional.empty(),
                false, false);
    }

    private static byte[][] columns(Tune tune) {
        return Schema.of(tune).columns().column;
    }

    /** A column of effect 0, on Timer A: with {@code at} 0 the target, 1 the
     *  source, 2 the control and 3 the count. */
    private static byte column(byte[][] column, int at, int row) {
        return column[Columns.EFFECT + at][row];
    }

    private static int select(Prescaler prescaler) {
        for (int i = 1; i < Columns.PRESCALER.length; i++) {
            if (Columns.PRESCALER[i] == Chip.divides(prescaler)) {
                return i;
            }
        }
        throw new IllegalArgumentException("no select divides by " + Chip.divides(prescaler));
    }

    /**
     * Plays the tune file of {@code tune} through its first pass and its
     * loop. At each start, the kept target, select, count and mapping of the
     * player must be the values that YMXS has after that row in the same pass
     * (SPEC.md 1.8.3; YMXS, SPEC.md 1.7). A start without a cut must use all
     * rows.
     */
    private static void playsAsKept(Tune tune) {
        assertEquals(List.of(), Check.of(Tunes.multi(tune)), "a structure YMXS plays");
        Schema.Made made = Schema.of(tune);
        byte[] file = org.ymxr.Tune.write(made.columns(), made.sources(), made.rate(), 1,
                org.ymxr.Tune.CHOOSE, new Report()).file();
        TuneFile read = TuneFile.read(file);
        Replay model = new Replay(read.table(), read.effects());
        List<Row> rows = Tunes.rows(tune);
        int size = rows.size();
        int repeat = tune.table().repeat().orElse(size);
        TreeSet<Integer> used = new TreeSet<>();
        for (Row row : rows) {
            for (Operation one : row.operations().values()) {
                for (int part : Tunes.mapping(one).values()) {
                    if (part != Tunes.IDENTITY) {
                        used.add(part);
                    }
                }
            }
        }
        Map<Timer, Tunes.Kept> kept = new EnumMap<>(Timer.class);
        for (Timer timer : Timer.values()) {
            kept.put(timer, Tunes.Kept.NONE);
        }
        for (int pass = 0; pass < (repeat < size ? 2 : 1); pass++) {
            for (int f = pass == 0 ? 0 : repeat; f < size; f++) {
                assertEquals(f, model.row(), "the row the player reads");
                model.step();
                for (Map.Entry<Timer, Operation> one : rows.get(f).operations().entrySet()) {
                    kept.put(one.getKey(), Objects.requireNonNull(kept.get(one.getKey()))
                            .after(one.getValue()));
                }
                for (Map.Entry<Timer, Operation> one : rows.get(f).operations().entrySet()) {
                    if (!(one.getValue() instanceof Start start)) {
                        continue;
                    }
                    String at = "row " + f + (pass == 0 ? ", first pass" : ", loop")
                            + ", Timer " + one.getKey() + ": ";
                    Replay.Effect effect = model.effect[effect(one.getKey())];
                    Tunes.Kept timer = Objects.requireNonNull(kept.get(one.getKey()));
                    Target on = timer.target().orElseThrow();
                    assertEquals(Tunes.number(on), effect.target(), at + "the target");
                    assertEquals(select(timer.prescaler().orElseThrow()), effect.select(),
                            at + "the select");
                    assertEquals(timer.count().getAsInt(), effect.count(), at + "the count");
                    int part = timer.part(Tunes.registers(on).get(Tunes.columns(on) - 1));
                    assertEquals(part == Tunes.IDENTITY ? 0 : used.headSet(part).size() + 1,
                            effect.mapping(), at + "the mapping");
                    if (start.change().cut().isEmpty()) {
                        assertEquals(0, effect.cut(), at + "the whole table");
                    }
                }
            }
        }
    }

    private static int effect(Timer timer) {
        for (int i = 0; i < 4; i++) {
            if (Schema.timer(i) == timer) {
                return i;
            }
        }
        throw new IllegalArgumentException("no effect runs on Timer " + timer);
    }

    /** A start without target, prescaler and count uses those of the timer.
     *  If the timer runs at that rate, the row only sets the source column.
     *  If it is stopped, the row also sets the control and count columns,
     *  with the kept rate. */
    @Test
    void aStartThatLeavesItsTargetAndItsRateRunsOnTheValuesTheTimerKeeps() {
        Start toNine = Tunes.starting(1, Tunes.setting(Register.R9), BY_4, 100, false, false,
                false, Map.of(), Tunes.whole(TWELVE));
        List<Row> rows = List.of(
                row(Timer.A, struck(1, BY_4, 100)),
                row(Timer.A, leaving(2)),
                row(Timer.A, toNine),
                row(Timer.A, leaving(2)),
                row(Timer.A, Tunes.STOP),
                row(Timer.A, leaving(1)));
        Tune tune = tune(rows, rows.size());
        playsAsKept(tune);
        byte[][] column = columns(tune);
        assertEquals(0, column(column, 0, 1), "row 1 leaves the target column");
        assertEquals((byte) 0x82, column(column, 1, 1), "row 1 starts source 2");
        assertEquals(0, column(column, 2, 1), "row 1 leaves the control column");
        assertEquals(0, column(column, 3, 1), "row 1 leaves the count column");
        assertEquals((byte) (0x80 | 9), column(column, 0, 2), "row 2 sets setR9");
        assertEquals(0, column(column, 0, 3), "row 3 leaves the target column");
        assertEquals((byte) (0x80 | select(BY_4)), column(column, 2, 5),
                "row 5 starts the stopped timer at the kept select");
        assertEquals(100, column(column, 3, 5), "row 5 writes the kept count");
    }

    /** A change of the prescaler, the count, the mapping and the cut in one
     *  row sets their four columns, and leaves the source column unset. A
     *  later start without these fields uses the kept rate and mapping, but
     *  all rows of its source. */
    @Test
    void aChangeOfTheRateTheMappingAndTheCutInOneRowSetsTheirColumns() {
        Change change = new Change(Optional.of(BY_10), OptionalInt.of(90),
                Map.of(Register.R8, 1), Optional.of(new Cut(0, 0)), false, false);
        List<Row> rows = List.of(
                row(Timer.A, struck(1, BY_4, 100)),
                row(Timer.A, change),
                row(Timer.A, leaving(2)));
        Tune tune = tune(rows, 0);
        playsAsKept(tune);
        Columns columns = Schema.of(tune).columns();
        byte[][] column = columns.column;
        int cut = Columns.cut(columns.effects, 0);
        assertEquals(0, column(column, 1, 1), "the change leaves the source column");
        assertEquals((byte) (0x80 | select(BY_10)), column(column, 2, 1), "the select");
        assertEquals(90, column(column, 3, 1), "the count");
        assertEquals((byte) 0x81, column[Columns.MAPPING][1], "transformation 1");
        assertEquals((byte) 0x81, column[cut][1], "cut 1");
        assertArrayEquals(new byte[] {0, (byte) 0x82, 0, 0},
                new byte[] {column(column, 0, 2), column(column, 1, 2), column(column, 2, 2),
                    column(column, 3, 2)}, "the start sets the source column alone");
        assertEquals(0, column[Columns.MAPPING][2], "the start keeps the mapping");
        assertEquals((byte) 0x80, column[cut][2], "the start runs under the whole table");
    }

    /** A mapping for a register of the target before the last one must be an
     *  error if a start keeps it from an earlier change, because a mapping
     *  column only maps the last value (SPEC.md 1.10.1). A mapping for a
     *  register that the target does not have must not change the mapping of
     *  the effect. */
    @Test
    void aPartOfAnotherRegisterThanTheLastIsAnError() {
        Change other = new Change(Optional.empty(), OptionalInt.empty(),
                Map.of(Register.R9, 1), Optional.empty(), false, false);
        List<Row> outside = List.of(
                row(Timer.A, struck(1, BY_4, 100)),
                row(Timer.A, other));
        assertEquals(Columns.C, Schema.of(tune(outside, 0)).columns().count(),
                "a part of R9 leaves the mapping of an effect on setR8, and no row sets a"
                        + " mapping column");
        Source low = Tunes.repeating("low", List.of(3, 5), 0);
        Source tone = new Source("tone", Tunes.repeating(List.of(List.of(3, 3)), 0));
        List<Row> rows = List.of(
                row(Timer.A, Tunes.starting(1, Tunes.setting(Register.R0), BY_4, 100, true,
                        true, false, Map.of(), Tunes.whole(low))),
                row(Timer.A, new Change(Optional.empty(), OptionalInt.empty(),
                        Map.of(Register.R0, 1), Optional.empty(), false, false)),
                row(Timer.A, new Start(2, Optional.of(new org.ymxs.YMXS.SetTone(Voice.A,
                        false)), false, LEAVES)));
        assertEquals("row 2: the mapping maps value 0 of setToneA, and a mapping column maps"
                + " its value 1 alone", assertThrows(IllegalArgumentException.class,
                        () -> Schema.of(tune(List.of(low, tone), List.of(HALF), rows, 0)))
                .getMessage());
    }

    /** The control and count columns of Timer A in each row. */
    private static List<List<Integer>> rates(List<Row> rows) {
        byte[][] column = columns(tune(rows, rows.size()));
        List<List<Integer>> out = new ArrayList<>();
        for (int row = 0; row < rows.size(); row++) {
            out.add(List.of(column(column, 2, row) & 0xFF, column(column, 3, row) & 0xFF));
        }
        return out;
    }

    /** A deferred start of this source on setR8 with this rate and both
     *  resets. */
    private static Start later(int source, Prescaler prescaler, int count) {
        return Tunes.starting(source, Tunes.setting(Register.R8), prescaler, count, true, true,
                true, Map.of(), Tunes.whole(TWELVE));
    }

    private static Change rate(Prescaler prescaler, int count) {
        return new Change(Optional.of(prescaler), OptionalInt.of(count), Map.of(),
                Optional.empty(), false, false);
    }

    /** A change while a deferred start may still be waiting sets the running
     *  timer, and the tick of the switch then sets the rate of the start
     *  (SPEC.md 4.8). A second change to the same rate must therefore be
     *  written again, except for a field that is equal to that of the start.
     *  After a normal start this is not needed any more. */
    @Test
    void aChangeToTheRateOfAChangeBeforeTheSwitchIsWritten() {
        int by4 = select(BY_4);
        int by10 = select(BY_10);
        assertEquals(List.of(List.of(0xE0 | by4, 100), List.of(0xE8 | by4, 200),
                List.of(0x80 | by4, 60), List.of(0, 60), List.of(0, 60),
                List.of(0xE0 | by4, 60), List.of(0, 0)), rates(List.of(
                        row(Timer.A, struck(1, BY_4, 100)),
                        row(Timer.A, later(2, BY_4, 200)),
                        row(Timer.A, rate(BY_4, 60)),
                        row(Timer.A, rate(BY_4, 60)),
                        row(Timer.A, bend(60)),
                        row(Timer.A, struck(1, BY_4, 60)),
                        row(Timer.A, rate(BY_4, 60)))), "the count");
        assertEquals(List.of(List.of(0xE0 | by4, 100), List.of(0xE8 | by10, 100),
                List.of(0x80 | by4, 100), List.of(0x80 | by4, 0), List.of(0x80 | by10, 0),
                List.of(0, 0)), rates(List.of(
                        row(Timer.A, struck(1, BY_4, 100)),
                        row(Timer.A, later(2, BY_10, 100)),
                        row(Timer.A, rate(BY_4, 100)),
                        row(Timer.A, rate(BY_4, 100)),
                        row(Timer.A, rate(BY_10, 100)),
                        row(Timer.A, rate(BY_10, 100)))), "the prescaler");
    }

    /** A change without prescaler but with a reset of the timer must be an
     *  error if an earlier change had another prescaler than the waiting
     *  start, because the select then depends on the time of the switch. A
     *  deferred start on a stopped timer starts in its frame, so after it the
     *  select is that of the start. */
    @Test
    void aResetAtAPrescalerTheSwitchCanSetIsAnError() {
        Change reset = new Change(Optional.empty(), OptionalInt.of(50), Map.of(),
                Optional.empty(), true, false);
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> rates(List.of(
                        row(Timer.A, struck(1, BY_4, 100)),
                        row(Timer.A, later(2, BY_10, 100)),
                        row(Timer.A, rate(BY_4, 100)),
                        row(Timer.A, reset))));
        assertEquals("row 3: Timer A changes the effect at the prescaler it counts at, which"
                + " the rows leave open, and the control column of a row has one select",
                error.getMessage());
        int by4 = select(BY_4);
        assertEquals(List.of(List.of(0xE8 | select(BY_10), 100), List.of(0x80 | by4, 100),
                List.of(0xC0 | by4, 50)), rates(List.of(
                        row(Timer.A, later(2, BY_10, 100)),
                        row(Timer.A, rate(BY_4, 100)),
                        row(Timer.A, reset))), "a first start");
    }

    /** A change on a stopped timer sets the values that YMXS keeps, but does
     *  not start the timer. The row must therefore leave the columns of the
     *  rate unset, because writing a select would start it (SPEC.md 4.3 step
     *  5). The next start writes the kept rate. The change does write its
     *  mapping column, which sets the kept mapping for that start (1.10.2).
     */
    @Test
    void aChangeOnAnIdleTimerKeepsItsValuesForTheStartAfterIt() {
        Change change = new Change(Optional.of(BY_10), OptionalInt.of(50),
                Map.of(Register.R8, 1), Optional.empty(), true, false);
        List<Row> rows = List.of(
                row(Timer.A, new Change(Optional.of(BY_4), OptionalInt.of(70), Map.of(),
                        Optional.empty(), false, false)),
                row(Timer.A, new Start(1, Optional.of(Tunes.setting(Register.R8)), false,
                        LEAVES)),
                row(Timer.A, Tunes.STOP),
                row(Timer.A, change),
                row(Timer.A, leaving(2)));
        Tune tune = tune(rows, rows.size());
        playsAsKept(tune);
        byte[][] column = columns(tune);
        for (int r : new int[] {0, 3}) {
            assertEquals(0, column(column, 2, r), "row " + r + " leaves the control column");
            assertEquals(0, column(column, 3, r), "row " + r + " leaves the count column");
        }
        assertEquals((byte) (0x80 | select(BY_4)), column(column, 2, 1), "row 1's select");
        assertEquals(70, column(column, 3, 1), "row 1's count");
        assertEquals((byte) 0x81, column[Columns.MAPPING][3], "the change's mapping");
        assertEquals((byte) (0x80 | select(BY_10)), column(column, 2, 4), "row 4's select");
        assertEquals(50, column(column, 3, 4), "row 4's count");
        assertEquals(0, column[Columns.MAPPING][4], "row 4 keeps the mapping");
    }

    /** A start of a source that plays once, in row 0, and changes in later
     *  rows, by row. */
    private static Tune ended(int values, int prescaler, int count, int size, int repeat,
                              Map<Integer, Operation> later) {
        Source fall = Tunes.once("fall", List.of(9, 6, 3, 1).subList(0, values));
        List<Row> rows = new ArrayList<>();
        rows.add(row(Timer.A, Tunes.starting(1, Tunes.setting(Register.R8),
                Chip.prescaler(prescaler), count, true, true, false, Map.of(),
                Tunes.whole(fall))));
        for (int f = 1; f < size; f++) {
            Operation one = later.get(f);
            rows.add(one == null ? new Row(Map.of(), Map.of(), Set.of(), Map.of(), Set.of(),
                    Set.of()) : row(Timer.A, one));
        }
        return tune(List.of(fall), List.of(), rows, repeat);
    }

    private static Change rated(int prescaler, int count, boolean timer, boolean place) {
        return new Change(Optional.of(Chip.prescaler(prescaler)), OptionalInt.of(count),
                Map.of(), Optional.empty(), timer, place);
    }

    /** A timer is idle after the last row of a source that plays once (YMXS,
     *  SPEC.md 5.2), so a change after it leaves the rate columns unset. The
     *  end depends on each change of the rate before it, and comes later after
     *  a deferred start. */
    @Test
    void aChangeAfterTheEndOfASourceLeavesTheRateColumnsUnset() {
        for (Change change : List.of(rated(100, 50, false, false), rated(100, 50, false, true),
                new Change(Optional.empty(), OptionalInt.empty(), Map.of(), Optional.empty(),
                        true, false), bend(50))) {
            for (int repeat : new int[] {0, 4, 8}) {
                Schema.Made made = Schema.of(ended(3, 50, 100, 8, repeat, repeat == 4
                        ? Map.of(4, struck(1, Chip.prescaler(50), 100), 6, change)
                        : Map.of(5, change)));
                int f = repeat == 4 ? 6 : 5;
                assertEquals(0, column(made.columns().column, 2, f), change + ": the control");
                assertEquals(0, column(made.columns().column, 3, f), change + ": the count");
                assertEquals(List.of(), made.warnings());
            }
        }
        Tune faster = ended(3, 200, 250, 8, 0, Map.of(1, rated(4, 100, false, false),
                3, rated(100, 50, false, false)));
        assertEquals(0, column(columns(faster), 2, 3), "the end after the change in row 1");
        Tune deferred = ended(3, 50, 100, 8, 0, Map.of(1, later(1, Chip.prescaler(200), 250),
                2, bend(100), 6, rated(100, 50, false, false)));
        assertEquals(100, column(columns(deferred), 3, 2), "the deferred source runs in row 2");
        assertEquals(0, column(columns(deferred), 2, 6), "and has ended before row 6");
    }

    /** Between the least and the most time of a source the converter writes
     *  the change, with a warning. If the source has ended in one pass and
     *  not in the other, the change is an error. */
    @Test
    void aChangeAroundTheEndOfASourceHasAWarningOrIsAnError() {
        Schema.Made made = Schema.of(ended(3, 64, 250, 8, 0,
                Map.of(1, rated(100, 50, false, false))));
        assertEquals((byte) (0x80 | select(Chip.prescaler(100))),
                column(made.columns().column, 2, 1), "the control");
        assertEquals(List.of("row 1: Timer A changes the rate of a source that can have ended"
                + " before this row, and a select written to an idle timer starts it"),
                made.warnings());
        assertEquals("row 2: Timer A changes the rate of an effect that runs in one pass and"
                + " is idle in the other, and a select written to an idle timer starts it",
                assertThrows(IllegalArgumentException.class, () -> Schema.of(ended(4, 200, 250,
                        8, 1, Map.of(2, rated(100, 50, false, false))))).getMessage());
    }

    /** A start without a cut uses all rows of its source, so it writes cut 0
     *  if the kept cut is another one (SPEC.md 1.11.2). */
    @Test
    void aStartWithoutACutAfterACutRunsUnderTheWholeTable() {
        Source wave = Tunes.repeating("wave", List.of(0, 2, 4, 6, 8, 10, 12, 14), 0);
        Start cut = Tunes.starting(1, Tunes.setting(Register.R8), BY_4, 100, true, true, false,
                Map.of(), new Cut(2, 5));
        List<Row> rows = List.of(
                row(Timer.A, cut),
                row(Timer.A, leaving(1)),
                row(Timer.A, cut));
        Tune tune = tune(List.of(wave), List.of(), rows, 0);
        playsAsKept(tune);
        Columns columns = Schema.of(tune).columns();
        int at = Columns.MAPPING;
        assertEquals((byte) 0x81, columns.column[at][0], "row 0 runs under cut 1");
        assertEquals((byte) 0x80, columns.column[at][1], "row 1 runs under the whole table");
        assertEquals((byte) 0x81, columns.column[at][2], "row 2 runs under cut 1");
        assertEquals(List.of(new Cut(2, 5)), columns.cuts, "the cut index");
    }

    /** A source without a start and a transformation that is not used must be
     *  left out: the tune file is the same as without them. */
    @Test
    void anUnstartedSourceAndAnUnusedTransformationAreLeftOut() {
        Start through = Tunes.starting(2, Tunes.setting(Register.R8), BY_4, 100, true, true,
                false, Map.of(Register.R8, 2), Tunes.whole(TEN));
        Tune listed = tune(List.of(TWELVE, TEN), List.of(HALF, THIRD),
                List.of(row(Timer.A, through)), 1);
        Start alone = Tunes.starting(1, Tunes.setting(Register.R8), BY_4, 100, true, true,
                false, Map.of(Register.R8, 1), Tunes.whole(TEN));
        Tune used = tune(List.of(TEN), List.of(THIRD), List.of(row(Timer.A, alone)), 1);
        Schema.Made made = Schema.of(listed);
        assertEquals(1, made.sources().count(), "one source in the index");
        assertEquals(1, made.columns().transformations.size(), "one transformation");
        assertEquals((byte) 0x81, made.columns().column[Columns.MAPPING][0],
                "THIRD is transformation 1");
        assertArrayEquals(ConformanceTest.schema(used).file(),
                ConformanceTest.schema(listed).file(), "the file of the tune without them");
    }

    /** A voice keeps its sync length until a row sets another (YMXS, SPEC.md
     *  1.6), and the sync length column of every row must have the current
     *  one. */
    @Test
    void aVoiceKeepsItsSyncLengthOverTheRows() {
        List<Row> rows = List.of(
                new Row(Map.of(Register.R0, 30), Map.of(), Set.of(), Map.of(Voice.A, 3),
                        Set.of(), Set.of()),
                new Row(Map.of(), Map.of(), Set.of(Voice.A), Map.of(), Set.of(), Set.of()),
                new Row(Map.of(), Map.of(), Set.of(), Map.of(Voice.B, 2), Set.of(), Set.of()),
                new Row(Map.of(), Map.of(), Set.of(Voice.A), Map.of(Voice.A, 1),
                        Set.of(), Set.of()));
        Columns columns = Schema.of(tune(rows, rows.size())).columns();
        assertArrayEquals(new byte[] {2, 2, 2, 0},
                columns.column[Columns.length(columns.effects, 0)], "voice A");
        assertArrayEquals(new byte[] {0, 0, 1, 1},
                columns.column[Columns.length(columns.effects, 1)], "voice B");
    }

    /** The sync length of a voice in a row can be different in the first pass
     *  and in the loop, while the row has only one column for it. This must
     *  be an error if the row syncs the voice. Otherwise the writer uses the
     *  length of the first pass. */
    @Test
    void aSyncLengthThatDiffersInTheLoopIsAnErrorWhereTheVoiceSyncs() {
        List<Row> rows = List.of(
                new Row(Map.of(), Map.of(), Set.of(), Map.of(Voice.A, 3, Voice.B, 3),
                        Set.of(), Set.of()),
                new Row(Map.of(), Map.of(), Set.of(Voice.A), Map.of(), Set.of(), Set.of()),
                new Row(Map.of(), Map.of(), Set.of(), Map.of(Voice.A, 2, Voice.B, 2),
                        Set.of(), Set.of()));
        assertEquals("row 1: voice A has a sync length of 3 in the first pass and of 2 in"
                + " the loop, and a row has one sync length column a voice",
                assertThrows(IllegalArgumentException.class,
                        () -> Schema.of(tune(rows, 1))).getMessage());
        List<Row> quiet = List.of(rows.get(0), new Row(Map.of(), Map.of(), Set.of(), Map.of(),
                Set.of(), Set.of()),
                rows.get(2));
        Columns columns = Schema.of(tune(quiet, 1)).columns();
        assertArrayEquals(new byte[] {2, 2, 1}, columns.column[Columns.length(columns.effects, 1)],
                "voice B, which no row syncs");
    }

    /** Row 0 has the length 1 in the first pass and 5 in the loop, and it does
     *  not sync the voice. Row 1 sets the length again before its sync, so the
     *  difference is not an error. */
    @Test
    void aSyncLengthThatDiffersInARowWithoutASyncIsThatOfTheFirstPass() {
        Row quiet = new Row(Map.of(), Map.of(), Set.of(), Map.of(), Set.of(), Set.of());
        Row synced = new Row(Map.of(), Map.of(), Set.of(Voice.A), Map.of(Voice.A, 5), Set.of(),
                Set.of());
        Columns columns = Schema.of(tune(List.of(quiet, synced, quiet, quiet), 0)).columns();
        assertArrayEquals(new byte[] {0, 4, 4, 4},
                columns.column[Columns.length(columns.effects, 0)], "voice A");
        Row first = new Row(Map.of(), Map.of(), Set.of(Voice.A), Map.of(), Set.of(), Set.of());
        assertEquals("row 0: voice A has a sync length of 1 in the first pass and of 5 in"
                + " the loop, and a row has one sync length column a voice",
                assertThrows(IllegalArgumentException.class, () -> Schema.of(
                        tune(List.of(first, synced, quiet, quiet), 0))).getMessage());
    }

    /** The player does not have a routine for targets 28 to 30, a voice with
     *  a sync. A start on one of them must be an error, both if the start
     *  sets it and if it is the kept one. */
    @Test
    void aTargetOfTwentyEightToThirtyIsAnError() {
        Source chord = new Source("chord", Tunes.repeating(List.of(List.of(51, 3, 12)), 0));
        Start voice = Tunes.starting(1, new SetVoice(Voice.B, true), BY_4, 100, true, true,
                false, Map.of(), Tunes.whole(chord));
        assertEquals("row 0: Timer A starts on syncVoiceB, and the player has no routine for"
                + " targets 28 to 30", assertThrows(IllegalArgumentException.class,
                        () -> Schema.of(tune(List.of(chord), List.of(),
                                List.of(row(Timer.A, voice)), 1))).getMessage());
        List<Row> kept = List.of(
                row(Timer.A, voice),
                row(Timer.A, Tunes.STOP),
                row(Timer.A, leaving(1)));
        assertEquals("row 0: Timer A starts on syncVoiceB, and the player has no routine for"
                + " targets 28 to 30", assertThrows(IllegalArgumentException.class,
                        () -> Schema.of(tune(List.of(chord), List.of(), kept, 3))).getMessage());
    }

    /** A start without a count, where the kept count is that of the first
     *  start in the first pass, and that of a later change in the loop. The
     *  row leaves the count column unset, and the player must have the count
     *  of YMXS in each pass. */
    @Test
    void aCountThatDiffersInTheLoopIsTheOneThePlayerKeeps() {
        List<Row> rows = List.of(
                row(Timer.A, struck(1, BY_4, 100)),
                row(Timer.A, bend(80)),
                row(Timer.A, leaving(2)),
                row(Timer.A, bend(50)));
        Tune tune = tune(rows, 2);
        playsAsKept(tune);
        byte[][] column = columns(tune);
        assertEquals(0, column(column, 2, 2), "row 2 leaves the control column");
        assertEquals(0, column(column, 3, 2), "row 2 leaves the count column");
    }

    /** A start without a mapping, where the kept mapping is that of the first
     *  start in the first pass, and that of a change in the loop. The row
     *  must leave the mapping column unset. */
    @Test
    void aMappingThatDiffersInTheLoopIsTheOneThePlayerKeeps() {
        Start through = Tunes.starting(1, Tunes.setting(Register.R8), BY_4, 100, true, true,
                false, Map.of(Register.R8, 1), Tunes.whole(TWELVE));
        List<Row> rows = List.of(
                row(Timer.A, through),
                row(Timer.A, leaving(2)),
                row(Timer.A, new Change(Optional.empty(), OptionalInt.empty(),
                        Map.of(Register.R8, 2), Optional.empty(), false, false)));
        Tune tune = tune(rows, 1);
        playsAsKept(tune);
        assertEquals(0, columns(tune)[Columns.MAPPING][1], "row 1 leaves the mapping column");
    }

    /** A start that leaves out a value which is different in the first pass
     *  and in the loop. This must be an error if the row has to set the
     *  column, or if the player would have another value. In the first case,
     *  a start on a stopped timer needs a select in its control column, but
     *  the kept prescaler is 4 in the first pass and 10 in the loop. In the
     *  second, a change of the count on a stopped timer does not write the
     *  count column, so the player still has the count of the start before
     *  it. */
    @Test
    void aValueThatDiffersInTheLoopIsAnErrorWhereThePlayerKeepsAnother() {
        List<Row> select = List.of(
                row(Timer.A, struck(1, BY_4, 100)),
                row(Timer.A, Tunes.STOP),
                row(Timer.A, leaving(1)),
                row(Timer.A, struck(1, BY_10, 100)));
        assertEquals("row 2: Timer A starts at the prescaler the timer keeps, divisor 4 in the"
                + " first pass and 10 in the loop, and the control column of a row has one"
                + " select",
                assertThrows(IllegalArgumentException.class,
                        () -> Schema.of(tune(select, 1))).getMessage());
        List<Row> count = List.of(
                row(Timer.A, struck(1, BY_4, 100)),
                row(Timer.A, Tunes.STOP),
                row(Timer.A, leaving(1)),
                row(Timer.A, Tunes.STOP),
                row(Timer.A, bend(50)));
        assertEquals("row 2: Timer A starts with the count the timer keeps, 100 in the first"
                + " pass and 50 in the loop, and the player keeps another where the row"
                + " leaves its column unset", assertThrows(IllegalArgumentException.class,
                        () -> Schema.of(tune(count, 1))).getMessage());
    }

    /** A tune in which every start sets all fields must result in the same
     *  file as the corresponding tune of version 12. */
    @Test
    void aStartThatSetsEveryFieldIsTheStartOfVersion12() {
        List<Row> rows = new ArrayList<>();
        rows.add(row(Timer.A, struck(1, BY_4, 100)));
        rows.add(row(Timer.A, Tunes.STOP));
        Version12.Single twelve = Version12.repeating("square 12", List.of(12, 0), 0);
        List<Version12.Row> twelves = List.of(
                new Version12.Row(Map.of(), Map.of(Timer.A, Version12.starting(
                        Version12.setting(Register.R8), twelve, BY_4, 100, true, true, false,
                        Version12.NO_PARTS, Version12.whole(twelve))), Set.of(), Map.of()),
                new Version12.Row(Map.of(), Map.of(Timer.A, Version12.STOP), Set.of(),
                        Map.of()));
        Table<Version12.Row> table = Version12.repeating(twelves, 0);
        Version12.Tune old = new Version12.Tune("kept", "", "KeptTest", 50, table);
        assertArrayEquals(ConformanceTest.schema(Version12.read(old)).file(),
                ConformanceTest.schema(tune(List.of(TWELVE), List.of(), rows, 0)).file());
    }
}
