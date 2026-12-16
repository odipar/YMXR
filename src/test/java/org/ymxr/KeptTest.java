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
 * Tunes of version 13 whose starts and changes leave values to the timer
 * (YMXS, SPEC.md 1.7). Each converts to a tune file whose player keeps, at
 * every start of the first pass and of the loop, the target, the select,
 * the count and the mapping YMXS keeps there, or is an error of the writer
 * where the columns have no room for them (doc/ymxs.md).
 */
final class KeptTest {

    private static final Prescaler BY_4 = Chip.prescaler(4);
    private static final Prescaler BY_10 = Chip.prescaler(10);

    /** A change of no field and no reset, the change of a start that
     *  leaves every value to the timer and runs under the whole table. */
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
        return new Tune("kept", "", "KeptTest", 50, sources, transformations,
                repeat < rows.size() ? Tunes.repeating(rows, repeat) : Tunes.once(rows));
    }

    private static Tune tune(List<Row> rows, int repeat) {
        return tune(List.of(TWELVE, TEN), List.of(HALF, THIRD), rows, repeat);
    }

    private static Row row(Timer timer, Operation operation) {
        return new Row(Map.of(), Map.of(timer, operation), Set.of(), Map.of(), Set.of(), Set.of());
    }

    /** A start of source {@code source} on setR8 at the rate, both resets
     *  set. */
    private static Start struck(int source, Prescaler prescaler, int count) {
        return Tunes.starting(source, Tunes.setting(Register.R8), prescaler, count, true, true,
                false, Map.of(), Tunes.whole(TWELVE));
    }

    /** A start of source {@code source} that leaves every value to the
     *  timer, both resets clear. */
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

    /** The column of effect 0, Timer A, at offset {@code at} from its
     *  target column: 0 target, 1 source, 2 control, 3 count. */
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
     * loop, and verifies that at each start the player's kept target,
     * select, count and mapping are the values YMXS keeps after its row in
     * that pass (SPEC.md 1.8.3; YMXS, SPEC.md 1.7), and that a start without
     * a cut runs under the whole table.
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

    /** A start that leaves its target, its prescaler and its count runs on
     *  the target and at the rate the timer keeps: on a timer counting at
     *  that rate the row sets the source column alone, and on a stopped
     *  timer it sets the control and the count columns to the kept rate. */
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
     *  row sets the control, the count, the mapping and the cut columns with
     *  the source column unset, and a later start that leaves them runs at
     *  the rate and through the mapping, under the whole table. */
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

    /** A part of a register of the target other than its last, which a
     *  start keeps from a change before it, is an error, since a mapping
     *  column maps the last value alone (SPEC.md 1.10.1); a part of a
     *  register outside the target leaves the effect's mapping as it is. */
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

    /** The control and the count column of Timer A in each row. */
    private static List<List<Integer>> rates(List<Row> rows) {
        byte[][] column = columns(tune(rows, rows.size()));
        List<List<Integer>> out = new ArrayList<>();
        for (int row = 0; row < rows.size(); row++) {
            out.add(List.of(column(column, 2, row) & 0xFF, column(column, 3, row) & 0xFF));
        }
        return out;
    }

    /** A deferred start of source {@code source} on setR8 at the rate, both
     *  resets set. */
    private static Start later(int source, Prescaler prescaler, int count) {
        return Tunes.starting(source, Tunes.setting(Register.R8), prescaler, count, true, true,
                true, Map.of(), Tunes.whole(TWELVE));
    }

    private static Change rate(Prescaler prescaler, int count) {
        return new Change(Optional.of(prescaler), OptionalInt.of(count), Map.of(),
                Optional.empty(), false, false);
    }

    /** A change while a start can be pending sets the running timer, and
     *  the tick of the switch then sets the rate of the start (SPEC.md 4.8),
     *  so a change to the same rate after it is written again, the field
     *  that equals the start's left out. A start at its frame ends that. */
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

    /** A change that leaves its prescaler and sets the timer's reset after
     *  a change of another prescaler than the pending start's is an error:
     *  the select depends on the tick of the switch. After a deferred start
     *  on a stopped timer, which starts at its frame, it is the start's. */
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

    /** A change on an idle timer sets the values YMXS keeps and leaves the
     *  timer idle, so the row leaves the rate columns unset, since a select
     *  written there starts the timer (SPEC.md 4.3 step 5); the start after
     *  it writes the rate it keeps. The change's mapping column sets the
     *  kept mapping for that start (1.10.2). */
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

    /** A start without a cut runs under the whole table of its source, so
     *  it writes cut 0 where the kept cut is another (SPEC.md 1.11.2). */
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

    /** A source no row starts and a transformation no part selects are left
     *  out: the tune file is the file of the tune without them. */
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
     *  1.6), and every row's sync length column has the length the voice
     *  keeps there. */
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

    /** A sync length a voice keeps at a row that differs between the first
     *  pass and the loop is an error where the voice syncs, since a row has
     *  one sync length column a voice, and is written as the first pass has
     *  it where the voice does not sync. */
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

    /** Targets 28 to 30, a voice through a sync, have no routine in the
     *  player: a start on one, set or kept, is an error of the writer. */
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

    /** A start that leaves its count, where the count the timer keeps is
     *  the first start's in the first pass and a bend's in the loop: the row
     *  leaves the count column unset, and the player keeps the count YMXS
     *  keeps in each pass. */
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

    /** A start that leaves its transformation, where the part the timer
     *  keeps is the first start's in the first pass and a change's in the
     *  loop: the row leaves the mapping column unset. */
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

    /** A start that leaves a value that differs between the first pass and
     *  the loop is an error where the row sets the column, or where the
     *  player keeps another value: the control column of a start on a
     *  stopped timer has one select, so a prescaler of 4 in the first pass
     *  and of 10 in the loop is an error; and a change of the count on an
     *  idle timer leaves the count column unset, so the player keeps the
     *  count of the start before it. */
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

    /** A start that sets every field converts as a start of version 12:
     *  the file is the file of the tune of version 12 that reads as this
     *  tune. */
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
