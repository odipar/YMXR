package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.ymxs.Tunes;
import org.ymxs.YMXS.Change;
import org.ymxs.YMXS.Cut;
import org.ymxs.YMXS.Detune;
import org.ymxs.YMXS.Metadata;
import org.ymxs.YMXS.Operation;
import org.ymxs.YMXS.PitchBuzzer;
import org.ymxs.YMXS.PitchTone;
import org.ymxs.YMXS.Prescaler;
import org.ymxs.YMXS.Register;
import org.ymxs.YMXS.Row;
import org.ymxs.YMXS.Scale;
import org.ymxs.YMXS.SetTone;
import org.ymxs.YMXS.Source;
import org.ymxs.YMXS.Start;
import org.ymxs.YMXS.Stop;
import org.ymxs.YMXS.Target;
import org.ymxs.YMXS.Timer;
import org.ymxs.YMXS.Transformation;
import org.ymxs.YMXS.Tune;
import org.ymxs.YMXS.Voice;

/**
 * Tests the pitch targets, 31 to 34 (SPEC.md 1.14, 3.7), with the same cases
 * as in the Go tree. Each test is about a rule or an error of the converter.
 * Those that play a tune and its file are in {@link PitchTunesTest}.
 */
final class PitchesTest {

    static final PitchTone TONE_A = new PitchTone(Voice.A);
    static final PitchTone TONE_B = new PitchTone(Voice.B);
    static final PitchBuzzer BUZZER = new PitchBuzzer();

    static final Transformation HALF = new Transformation("half",
            List.of(0, 0, 1, 1, 2, 2, 3, 3, 4, 4, 5, 5, 6, 6, 7, 7));
    static final Transformation THIRD = new Transformation("third",
            List.of(0, 0, 0, 1, 1, 1, 2, 2, 2, 3, 3, 3, 4, 4, 4, 5));

    /** A source with three levels, and detunes for them. The levels are in the
     *  order of their numbers in UP and WIDE, and in the other one in DOWN. */
    static final Source WAVE = levels("wave", 0, 1, 2, 1);
    static final Detune UP = new Detune("up", List.of(-10, 0, 12));
    static final Detune WIDE = new Detune("wide", List.of(-20, 0, 24));
    static final Detune DOWN = new Detune("down", List.of(9, 0, -7));

    static final Source TWELVE = Tunes.repeating("square 12", List.of(12, 0), 0);
    static final Row EMPTY = registers(Map.of());
    static final Row STOP = alone(Timer.A, new Stop());

    /** A source with these levels, which repeats from row 0. */
    static Source levels(String name, Integer... values) {
        return Tunes.repeating(name, List.of(values), 0);
    }

    /** A tune at 50 Hz with both scales, in which entry 0 has the periods
     *  4,000 and 1,200, and an octave 1,024 and 512 entries. */
    static Tune pitched(List<Source> sources, List<Detune> detunes, int repeat,
                                Row... rows) {
        return new Tune(new Metadata("kept", "", "PitchesTest"), 50, sources, List.of(HALF, THIRD),
                repeat < rows.length ? Tunes.repeating(List.of(rows), repeat)
                        : Tunes.once(List.of(rows)),
                Optional.of(new Scale(4000 << 16, 1024)),
                Optional.of(new Scale(1200 << 16, 512)), detunes);
    }

    /** The same with the sources WAVE and TWELVE, and the detunes UP, WIDE and
     *  DOWN. */
    static Tune waved(int repeat, Row... rows) {
        return pitched(List.of(WAVE, TWELVE), List.of(UP, WIDE, DOWN), repeat, rows);
    }

    /** A row with one operation. */
    static Row alone(Timer timer, Operation operation) {
        return row(Map.of(timer, operation), Map.of());
    }

    static Row row(Map<Timer, Operation> operations, Map<Register, Integer> registers) {
        return new Row(registers, operations, Set.of(), Map.of(), Set.of(), Set.of());
    }

    /** A row that sets these registers. */
    static Row registers(Map<Register, Integer> registers) {
        return row(Map.of(), registers);
    }

    /** A row that syncs these voices. */
    static Row syncs(Voice... voices) {
        return new Row(Map.of(), Map.of(), Set.of(voices), Map.of(), Set.of(), Set.of());
    }

    /** A start with this note and detune, at divisor 10 and count 100, with
     *  both resets. */
    static Start tuned(int source, Target target, int note, int detune) {
        return tuned(source, target, OptionalInt.of(note), OptionalInt.of(detune), true);
    }

    private static Start tuned(int source, @Nullable Target target, OptionalInt note,
                               OptionalInt detune, boolean placeReset) {
        return new Start(source, Optional.ofNullable(target), false,
                new Change(Optional.of(Prescaler.BY_10), OptionalInt.of(100), Map.of(),
                        Optional.empty(), note, detune, true, placeReset));
    }

    /** The start with this level part and this shape part. */
    static Start through(Start start, int levels, int shapes) {
        Change change = start.change();
        return new Start(start.source(), start.target(), start.deferred(),
                new Change(change.prescaler(), change.count(), change.mapping(), change.cut(),
                        change.note(), change.detune(), OptionalInt.of(levels),
                        OptionalInt.of(shapes), change.timerReset(), change.placeReset()));
    }

    /** A start of the square on setR8. */
    static Start square(boolean deferred, boolean placeReset) {
        return Tunes.starting(2, Tunes.setting(Register.R8), Prescaler.BY_4, 100, true,
                placeReset, deferred, Map.of(), Tunes.whole(TWELVE));
    }

    /** A change of the note. */
    static Change noted(int note) {
        return bend(OptionalInt.of(note), OptionalInt.empty(), false);
    }

    /** A change of the detune. */
    static Change detuned(int detune) {
        return bend(OptionalInt.empty(), OptionalInt.of(detune), false);
    }

    private static Change bend(OptionalInt note, OptionalInt detune, boolean placeReset) {
        return new Change(Optional.empty(), OptionalInt.empty(), Map.of(), Optional.empty(),
                note, detune, false, placeReset);
    }

    /** The value of a column of effect 0, on Timer A: with {@code at} 0 the
     *  target, 1 the source and 2 the control. */
    static int cell(Schema.Made made, int at, int row) {
        return made.columns().column[Columns.EFFECT + at][row] & 0xFF;
    }

    /** The three pitch columns of an effect in this row: the detune, and the
     *  high and the low byte of the note. */
    static List<Integer> cells(Schema.Made made, int effect, int row) {
        int at = Columns.pitch(made.columns().effects) + effect;
        return IntStream.of(at, at + 4, at + 8)
                .mapToObj(c -> made.columns().column[c][row] & 0xFF).toList();
    }

    /** The pitch columns of the row must be those for this detune, note and
     *  coarse bit. */
    static void sets(Schema.Made made, int effect, int row, int detune, int note,
                             boolean coarse) {
        int high = Pitch.SET | (coarse ? Pitch.COARSE : 0) | note >> 8;
        assertEquals(List.of(detune, high, note & 0xFF), cells(made, effect, row),
                "the pitch columns of effect " + effect + " in row " + row);
    }

    /** The row must leave the pitch columns of the effect unset. */
    static void unset(Schema.Made made, int effect, int row) {
        assertEquals(List.of(0, 0, 0), cells(made, effect, row),
                "the pitch columns of effect " + effect + " in row " + row);
    }

    static void column(int[] want, byte[] column, String what) {
        assertArrayEquals(want, IntStream.range(0, column.length)
                .map(row -> column[row] & 0xFF).toArray(), what);
    }

    /** The rows of source {@code number} of the file. */
    static void source(Schema.Made made, int number, int... want) {
        column(want, made.sources().get(number).columns()[0], "source " + number);
    }

    static void register(Schema.Made made, int register, int... want) {
        column(want, made.columns().column[register], "R" + register);
    }

    /** The message that the writer reports for the tune. */
    private static String line(Tune tune) {
        return String.valueOf(assertThrows(IllegalArgumentException.class,
                () -> Schema.of(tune)).getMessage());
    }

    /** The tune file with these columns. */
    static byte[] file(Schema.Made made) {
        return org.ymxr.Tune.write(made.columns(), made.sources(), made.rate(), 1,
                org.ymxr.Tune.CHOOSE, new Report()).file();
    }

    /** A start on a pitch target must write its target, a source of one column
     *  with the numbers of the levels, the note and the detune, and the block
     *  with the pair, its list and the scale up to the highest entry. The file
     *  is version 17. */
    @Test
    void aStartOnAPitchTargetWritesTheNoteTheDetuneAndTheBlock() {
        Schema.Made made = Schema.of(pitched(List.of(levels("wave", 3, 7, 3, 1)),
                List.of(new Detune("one", List.of(0, -10, 0, 0, 0, 0, 0, 12))), 0,
                alone(Timer.A, tuned(1, TONE_A, 1000, 1)), EMPTY));
        assertEquals(0x80 | 31, cell(made, 0, 0), "the target column");
        assertEquals(0x81, cell(made, 1, 0), "the source column");
        sets(made, 0, 0, 0, 1000, true);
        unset(made, 0, 1);
        source(made, 1, 1, 2, 1, 0x80);
        assertEquals(new Pitch(List.of(new Pitch.Scale(4000 << 16, 1013, 1024),
                new Pitch.Scale(0, 0, 0)), List.of(new Pitch.Pair(0, 1, 31, 3, 0)),
                List.of(List.of(0)), List.of(List.of(-10, 0, 12))), made.columns().pitch);
        TuneFile read = TuneFile.read(file(made));
        assertEquals(17, read.version());
        assertEquals(made.columns().pitch, read.pitch());
    }

    /** The levels of a tone source are numbered in the order of their entries,
     *  the lowest first. Two levels with one entry in each detune become one.
     *  A tick from one of them to the other leaves out the period in the file,
     *  so each row that sets a note has the coarse bit. */
    @Test
    void theLevelsOfAToneAreInTheOrderOfTheirEntries() {
        Schema.Made made = Schema.of(pitched(List.of(levels("wave", 0, 1, 2, 3, 4)),
                List.of(new Detune("one", List.of(9, 4, 4, -3, 9)),
                        new Detune("two", List.of(8, 5, 5, 5, 8))), 0,
                alone(Timer.A, tuned(1, TONE_A, 1000, 1)), alone(Timer.A, detuned(2)),
                alone(Timer.A, noted(1001))));
        source(made, 1, 2, 1, 1, 0, 0x82);
        assertEquals(List.of(List.of(-3, 4, 9), List.of(5, 5, 8)),
                made.columns().pitch.detunes());
        assertEquals(3, made.columns().pitch.pairs().get(0).levels());
        sets(made, 0, 1, 1, 1000, true);
        sets(made, 0, 2, 1, 1001, true);
    }

    /** The order of the levels is the same in each detune of a source for a
     *  tone. Two levels in another order in two detunes are an error, which
     *  names both. */
    @Test
    void twoOrdersOfTheLevelsOfAToneAreAnError() {
        Row start = alone(Timer.A, tuned(1, TONE_A, 1000, 1));
        assertEquals("the source wave runs on pitchToneA with detune 1, up, where level 0 is"
                + " below level 1, and with detune 3, down, where it is above it, and the player"
                + " has one order for the levels of a source",
                line(waved(0, start, alone(Timer.A, detuned(3)))));
        // The source of another timer is a different one, so its detune can
        // have the other order.
        Schema.Made made = Schema.of(waved(0, start,
                alone(Timer.D, tuned(1, TONE_B, 1000, 3))));
        assertEquals(2, made.sources().count());
        source(made, 1, 0, 1, 2, 0x81);
        source(made, 2, 2, 1, 0, 0x81);
    }

    /** The levels of a source for the buzzer are in the order of their
     *  numbers, and two detunes can have them in another order. A row has the
     *  level above the shape. */
    @Test
    void theLevelsOfTheBuzzerAreInTheOrderOfTheirNumbers() {
        Source source = new Source("saw", Tunes.repeating(
                List.of(List.of(5, 8), List.of(2, 12), List.of(9, 10)), 0));
        Schema.Made made = Schema.of(pitched(List.of(source),
                List.of(new Detune("up", List.of(0, 0, -4, 0, 0, 0, 0, 0, 0, 6)),
                        new Detune("down", List.of(0, 0, 7, 0, 0, 0, 0, 0, 0, -3))), 0,
                alone(Timer.B, tuned(1, BUZZER, 700, 1)), alone(Timer.B, detuned(2))));
        assertEquals(0x80 | 34, made.columns().column[Columns.EFFECT + 8][0] & 0xFF);
        source(made, 1, 0x18, 0x0C, 0x80 | 0x2A);
        assertEquals(List.of(List.of(-4, 0, 6), List.of(7, 0, -3)),
                made.columns().pitch.detunes());
        assertEquals(List.of(new Pitch.Scale(0, 0, 0), new Pitch.Scale(1200 << 16, 708, 512)),
                made.columns().pitch.scales());
    }

    /** A source of one row has it twice in the file, and one with a single
     *  level has a second level in its detunes, with the same entry. YMXS
     *  requires a new period of such a source at the frame, so each row that
     *  sets a note has the coarse bit (YMXS, SPEC.md 3.10.6). */
    @Test
    void aSourceOfOneRowHasTwoRowsAndTwoLevels() {
        Schema.Made made = Schema.of(pitched(List.of(levels("flat", 1)), List.of(UP), 0,
                alone(Timer.A, tuned(1, TONE_A, 1000, 1)), alone(Timer.A, noted(1001))));
        source(made, 1, 0, 0x80);
        assertEquals(List.of(List.of(0, 0)), made.columns().pitch.detunes());
        assertEquals(2, made.columns().pitch.pairs().get(0).levels());
        sets(made, 0, 1, 0, 1001, true);
    }

    /** A list has the detunes of a source in the order of their first use, each
     *  once. Sources with the same list share it, and lists share a detune. A
     *  source that only one detune uses has a list of one. */
    @Test
    void theListsHaveTheDetunesInTheOrderOfTheirFirstUse() {
        Detune same = new Detune("same", UP.entries());
        Schema.Made made = Schema.of(pitched(List.of(WAVE, levels("other", 0, 2, 1), WAVE),
                List.of(UP, WIDE, same), 0,
                alone(Timer.A, tuned(1, TONE_A, 1000, 2)),
                alone(Timer.A, detuned(1)),
                alone(Timer.A, detuned(3)),
                alone(Timer.A, detuned(2)),
                alone(Timer.A, tuned(2, TONE_A, 1000, 2)),
                alone(Timer.A, detuned(3)),
                alone(Timer.A, tuned(3, TONE_A, 1000, 1))));
        assertEquals(List.of(0, 1, 1, 0, 0, 1, 0), IntStream.range(0, 7)
                .mapToObj(row -> cells(made, 0, row).get(0)).toList());
        // The detune of row 2 has another number and the same entries.
        sets(made, 0, 2, 1, 1000, false);
        Pitch block = made.columns().pitch;
        assertEquals(List.of(List.of(0, 1), List.of(1)), block.lists());
        assertEquals(List.of(WIDE.entries(), UP.entries()), block.detunes());
        assertEquals(List.of(0, 0, 1), block.pairs().stream().map(Pitch.Pair::list).toList());
    }

    /** The player has one pair for an effect and a source, so the file has a
     *  source twice if one timer starts it on two targets. Two timers share a
     *  source. */
    @Test
    void aSourceOnTwoTargetsOfATimerIsInTheFileTwice() {
        Row start = alone(Timer.A, tuned(1, TONE_A, 1000, 1));
        Schema.Made made = Schema.of(waved(0, start,
                alone(Timer.A, tuned(1, TONE_B, 1000, 1))));
        assertEquals(2, made.sources().count());
        assertEquals(List.of(new Pitch.Pair(0, 1, 31, 3, 0), new Pitch.Pair(0, 2, 32, 3, 0)),
                made.columns().pitch.pairs());
        made = Schema.of(waved(0, start, alone(Timer.B, tuned(1, TONE_B, 1000, 2))));
        assertEquals(1, made.sources().count());
        assertEquals(List.of(new Pitch.Pair(0, 1, 31, 3, 0), new Pitch.Pair(2, 1, 32, 3, 0)),
                made.columns().pitch.pairs());
        sets(made, 2, 1, 1, 1000, true);
        // A source on a pitch target and on another one is in the file for
        // each.
        made = Schema.of(waved(0, start, alone(Timer.B, Tunes.starting(1,
                Tunes.setting(Register.R9), Prescaler.BY_4, 100, true, true, false, Map.of(),
                Tunes.whole(WAVE)))));
        assertEquals(2, made.sources().count());
    }

    /** A change sets both columns if one of the two values is another one than
     *  before. A change to the same values leaves them unset, and a start sets
     *  them in every case. */
    @Test
    void aChangeOfTheNoteOrTheDetuneSetsBoth() {
        Start again = new Start(1, Optional.empty(), false,
                bend(OptionalInt.empty(), OptionalInt.empty(), false));
        Schema.Made made = Schema.of(waved(8,
                alone(Timer.A, tuned(1, TONE_A, 30, 1)),
                alone(Timer.A, noted(31)),
                alone(Timer.A, detuned(2)),
                alone(Timer.A, noted(31)),
                alone(Timer.A, Tunes.bend(Prescaler.BY_10, 90)),
                alone(Timer.A, again),
                STOP,
                alone(Timer.A, noted(33))));
        sets(made, 0, 0, 0, 30, true);
        sets(made, 0, 1, 0, 31, false);
        sets(made, 0, 2, 1, 31, false);
        unset(made, 0, 3);
        unset(made, 0, 4);
        sets(made, 0, 5, 1, 31, true);
        unset(made, 0, 6);
        unset(made, 0, 7);
    }

    /** A change on an idle timer, or under an effect on another target, leaves
     *  the columns unset. A later start has these values. */
    @Test
    void aStartHasTheNoteOfAnEarlierChange() {
        Schema.Made made = Schema.of(waved(5,
                alone(Timer.A, bend(OptionalInt.of(1000), OptionalInt.of(2), false)),
                alone(Timer.A, square(false, true)),
                alone(Timer.A, noted(1100)),
                alone(Timer.A, tuned(1, TONE_A, OptionalInt.empty(), OptionalInt.empty(), true)),
                EMPTY));
        for (int row : new int[] {0, 1, 2, 4}) {
            unset(made, 0, row);
        }
        sets(made, 0, 3, 0, 1100, true);
        assertEquals(List.of(WIDE.entries()), made.columns().pitch.detunes());
    }

    /** The coarse bit is 1 if the high byte of a period changes for one level,
     *  and in a row that resets the place. */
    @Test
    void theCoarseBitIsSetIfTheHighByteOfAPeriodChanges() {
        int[] periods = Tunes.periods(new Scale(4000 << 16, 1024), 2000);
        int edge = 0;
        while (periods[edge] >= 15 << 8) {
            edge++;
        }
        Row start = alone(Timer.A, tuned(1, TONE_A, 30, 1));
        Schema.Made made = Schema.of(waved(5, start,
                alone(Timer.A, noted(edge - 12 - 1)), // the highest level is 12 above the note
                alone(Timer.A, noted(edge - 12)),
                alone(Timer.A, noted(32)),
                alone(Timer.A, bend(OptionalInt.of(33), OptionalInt.empty(), true))));
        sets(made, 0, 1, 0, edge - 13, false);
        sets(made, 0, 2, 0, edge - 12, true);
        sets(made, 0, 3, 0, 32, true);
        sets(made, 0, 4, 0, 33, true);
        // The note of row 1 is a small step in the first pass, and a large one
        // in the loop.
        made = Schema.of(waved(1, start, alone(Timer.A, noted(31)),
                alone(Timer.A, noted(1000))));
        sets(made, 0, 1, 0, 31, true);
        // In a loop without a change, a change to the same note is left out.
        made = Schema.of(waved(1, start, alone(Timer.A, noted(30))));
        unset(made, 0, 1);
    }

    /** In a row after the repeat row, another source can run in the loop. The
     *  detune then has the same number in the lists of both. */
    @Test
    void theNumberOfADetuneIsForBothPasses() {
        Detune flat = new Detune("flat", List.of(0, 0, 1));
        Schema.Made made = Schema.of(pitched(List.of(WAVE, levels("other", 0, 2, 1)),
                List.of(UP, WIDE, flat), 2,
                alone(Timer.A, tuned(1, TONE_A, 1100, 1)),
                alone(Timer.A, detuned(3)),
                alone(Timer.A, detuned(2)),
                alone(Timer.A, tuned(2, TONE_A, 1100, 3))));
        // The list of the first source has UP and flat before WIDE, and that of
        // the second one has flat at the first free number.
        sets(made, 0, 2, 2, 1100, false);
        sets(made, 0, 3, 0, 1100, true);
        Pitch block = made.columns().pitch;
        assertEquals(List.of(UP.entries(), flat.entries(), WIDE.entries()), block.detunes());
        assertEquals(List.of(List.of(0, 1, 2), List.of(1, 1, 2)), block.lists());
    }

    /** The player writes the registers of a row after its effects, and a tick
     *  writes the high byte of a period only if it changes. A register of the
     *  target that a row sets while the source runs is therefore left out,
     *  with a warning. The start writes the period itself, so its row has no
     *  warning. */
    @Test
    void aRegisterOfTheTargetIsLeftOut() {
        Map<Register, Integer> sets = Map.of(Register.R0, 5, Register.R1, 1, Register.R2, 7);
        Schema.Made made = Schema.of(waved(5,
                row(Map.of(Timer.A, tuned(1, TONE_A, 1000, 1)), sets),
                registers(sets),
                registers(Map.of(Register.R1, 2)),
                row(Map.of(Timer.A, new Stop()), sets),
                registers(sets)));
        register(made, 0, 0, 0, 0, 5, 5);
        register(made, 1, 0, 0, 0, 0x81, 0x81);
        register(made, 2, 7, 7, 0, 7, 7);
        assertEquals(List.of("row 1: the row sets R0 while Timer A plays on pitchToneA, and the"
                + " file leaves the register out",
                "row 1: the row sets R1 while Timer A plays on pitchToneA, and the file leaves"
                + " the register out, as in 1 more"), made.warnings());
        // R13 restarts the envelope, and stays for the buzzer.
        Source saw = new Source("saw", Tunes.repeating(List.of(List.of(0, 8), List.of(1, 8)), 0));
        made = Schema.of(pitched(List.of(saw), List.of(UP), 2,
                alone(Timer.C, tuned(1, BUZZER, 700, 1)),
                registers(Map.of(Register.R11, 5, Register.R12, 1, Register.R13, 8))));
        register(made, 11, 0, 0);
        register(made, 12, 0, 0);
        register(made, 13, 0, 0x88);
    }

    /** If the loop is written twice for the unit of the packer, a warning
     *  counts each row of the tune once, and an error has the row of the
     *  tune. */
    @Test
    void aWarningCountsTheRowsOfTheTune() {
        Row start = alone(Timer.A, tuned(1, TONE_A, 1000, 1));
        Row sets = registers(Map.of(Register.R0, 5));
        Padding.Padded padded = Padding.toUnit(waved(1, EMPTY, start, sets, sets), 2,
                new Report());
        assertArrayEquals(new int[] {0, -1, 1, 2, 3, 1, 2, 3}, padded.frames());
        assertEquals(List.of("row 2: the row sets R0 while Timer A plays on pitchToneA, and the"
                + " file leaves the register out, as in 1 more"), Schema.of(padded).warnings());
        Padding.Padded other = Padding.toUnit(waved(1, EMPTY, start, EMPTY,
                alone(Timer.A, square(false, false))), 2, new Report());
        assertEquals("row 3: Timer A starts on setR8 without placeReset after a source on"
                + " pitchToneA, and a start between a pitch target and another one needs"
                + " placeReset", assertThrows(IllegalArgumentException.class,
                () -> Schema.of(other)).getMessage());
    }

    /** A row that restores the timer sets the value of the register for after
     *  the source, and keeps it. */
    @Test
    void aRowThatRestoresTheTimerKeepsItsRegisters() {
        Map<Register, Integer> sets = Map.of(Register.R0, 5);
        Schema.Made made = Schema.of(waved(3,
                new Row(Map.of(), Map.of(Timer.A, tuned(1, TONE_A, 1000, 1)), Set.of(),
                        Map.of(), Set.of(Timer.A), Set.of()),
                registers(sets),
                new Row(sets, Map.of(), Set.of(), Map.of(), Set.of(), Set.of(Timer.A))));
        register(made, 0, 0, 0, 5);
        assertEquals(1, made.warnings().size());
    }

    /** A frame leaves the sync of a voice to an effect on its period (YMXS,
     *  SPEC.md 3.9.3), so the file leaves it out. */
    @Test
    void theSyncOfAVoiceWithAPitchSourceIsLeftOut() {
        Schema.Made made = Schema.of(waved(3, alone(Timer.A, tuned(1, TONE_A, 1000, 1)),
                syncs(Voice.A, Voice.B), STOP));
        register(made, 1, 0, 0, 0);
        register(made, 3, 0, Columns.SYNC, 0);
    }

    /** Copy from frame and a sync read the value that a row last set. If the
     *  file leaves that register out, the row that reads it sets it again. */
    @Test
    void aRowThatReadsAFrameValueSetsItAgain() {
        Row start = row(Map.of(Timer.A, tuned(1, TONE_A, 1000, 1)),
                Map.of(Register.R0, 5, Register.R1, 1));
        Start copies = new Start(Tunes.FRAME, Optional.of(new SetTone(Voice.A, false)), false,
                Tunes.retune(Prescaler.BY_10, 100, false, true));
        Schema.Made made = Schema.of(waved(4, start, STOP, alone(Timer.A, copies), EMPTY));
        register(made, 0, 0, 0, 5, 0);
        register(made, 1, 0, 0, 0x81, 0);
        made = Schema.of(waved(4, start, STOP, syncs(Voice.A), syncs(Voice.A)));
        register(made, 0, 0, 0, 5, 0);
        register(made, 1, 0, 0, 0x81 | Columns.SYNC, Columns.SYNC);
    }

    /** A pitch target does not use the mapping of its timer, and a change of
     *  the mapping while the source runs is for the next start on another
     *  target. */
    @Test
    void aPitchTargetDoesNotUseTheMapping() {
        Row start = alone(Timer.A, tuned(1, TONE_A, 1000, 1));
        Schema.Made made = Schema.of(waved(5,
                alone(Timer.A, Tunes.remap(Map.of(Register.R1, 1, Register.R8, 1))),
                start,
                alone(Timer.A, Tunes.remap(Map.of(Register.R1, 2, Register.R8, 2))),
                alone(Timer.A, square(false, true)),
                start));
        column(new int[] {0, 0, 0, 0x82, 0x80}, made.columns().column[Columns.MAPPING],
                "the mapping column");
    }

    /** A change can have the cut that is the whole source, which plays already.
     *  The cut column stays unset, also on the idle timer after the source. */
    @Test
    void theWholeSourceIsNoCut() {
        Start start = tuned(1, TONE_A, 1000, 1);
        Schema.Made made = Schema.of(waved(4,
                alone(Timer.A, cut(start, Tunes.whole(WAVE))),
                alone(Timer.A, Tunes.recut(Tunes.whole(WAVE))),
                STOP,
                alone(Timer.A, Tunes.recut(new Cut(0, 0)))));
        assertEquals(0, made.columns().effects & Columns.CUTS);
    }

    /** A start can have a part of its source, and a change another part. The
     *  row of such a change also sets the note, with the coarse bit. A change
     *  to the cut that runs is left out, and so is one on the idle timer after
     *  the source. A start with the whole source has cut 0 after another one.
     *  The file is version 18, and the pair has its flag. */
    @Test
    void aCutOfAPitchSource() {
        Start start = tuned(1, TONE_A, 1000, 1);
        Start part = cut(start, new Cut(1, 2));
        Schema.Made made = Schema.of(waved(8,
                alone(Timer.A, part),
                alone(Timer.A, Tunes.recut(new Cut(1, 2))),
                alone(Timer.A, Tunes.recut(new Cut(2, 3))),
                alone(Timer.A, noted(1001)),
                alone(Timer.A, Tunes.recut(new Cut(0, 3))),
                STOP,
                alone(Timer.A, Tunes.recut(new Cut(1, 2))),
                alone(Timer.A, start)));
        column(new int[] {0x81, 0, 0x82, 0, 0x83, 0, 0, 0x80}, cuts(made, 0), "the cut column");
        assertEquals(List.of(new Cut(1, 2), new Cut(2, 3), new Cut(0, 3)), made.columns().cuts);
        sets(made, 0, 0, 0, 1000, true);
        sets(made, 0, 2, 0, 1000, true);
        sets(made, 0, 3, 0, 1001, false);
        sets(made, 0, 4, 0, 1001, true);
        for (int row : new int[] {1, 5, 6}) {
            unset(made, 0, row);
        }
        assertEquals(List.of(new Pitch.Pair(0, 1, 31, 3, 0, true, false, false)),
                made.columns().pitch.pairs());
        TuneFile read = TuneFile.read(file(made));
        assertEquals(18, read.version());
        assertEquals(made.columns().pitch, read.pitch());
        // Timer B plays the same source without a cut, so its pair has no
        // flag.
        made = Schema.of(waved(0, alone(Timer.A, part),
                alone(Timer.B, tuned(1, TONE_B, 1000, 1))));
        assertEquals(List.of(new Pitch.Pair(0, 1, 31, 3, 0, true, false, false),
                new Pitch.Pair(2, 1, 32, 3, 0)), made.columns().pitch.pairs());
    }

    /** The cut column of an effect. */
    private static byte[] cuts(Schema.Made made, int effect) {
        return made.columns().column[Columns.cut(made.columns().effects, effect)];
    }

    /** If the rows of a cut have one level in the file, a new note is in the
     *  registers after the frame (YMXS, SPEC.md 3.10.6). Each row that sets a
     *  note under such a cut in one of the passes has the coarse bit. Levels 0
     *  and 2 have one entry in the detune flat, and are one level in the
     *  file. */
    @Test
    void aNoteUnderACutWithOneLevelHasTheCoarseBit() {
        Source steps = levels("steps", 0, 0, 1, 3);
        Source other = levels("steps", 0, 2, 1, 3);
        levelsOf(steps, 0, new Cut(0, 1), new Cut(0, 1), true);
        levelsOf(steps, 0, new Cut(1, 2), new Cut(1, 2), false);
        levelsOf(steps, 0, new Cut(2, 2), new Cut(2, 2), true);
        levelsOf(steps, 1, new Cut(1, 2), new Cut(1, 2), false);
        levelsOf(steps, 1, new Cut(1, 2), new Cut(0, 1), true);
        levelsOf(steps, 1, new Cut(2, 2), new Cut(2, 3), true);
        levelsOf(other, 0, new Cut(0, 1), new Cut(0, 1), true);
    }

    /** Row 1 changes the note after a start with the first cut in the first
     *  pass, and after one with the second cut in the loop. Its coarse bit
     *  must be this one. */
    private static void levelsOf(Source source, int repeat, Cut first, Cut second,
                                 boolean coarse) {
        Start start = tuned(1, TONE_A, 1000, 1);
        sets(Schema.of(pitched(List.of(source), List.of(new Detune("flat", List.of(0, 5, 0, 9))),
                repeat, alone(Timer.A, cut(start, first)), alone(Timer.A, noted(1001)),
                alone(Timer.A, cut(start, second)))), 0, 1, 0, 1001, coarse);
    }

    /** A cut of a source of one row is the whole source, which has two rows in
     *  the file. The tune is version 17. */
    @Test
    void aCutOfASourceOfOneRowIsTheWholeSource() {
        Cut first = new Cut(0, 0);
        Schema.Made made = Schema.of(pitched(List.of(levels("flat", 1)), List.of(UP), 0,
                alone(Timer.A, cut(tuned(1, TONE_A, 1000, 1), first)),
                alone(Timer.A, Tunes.recut(first))));
        assertEquals(0, made.columns().effects & (Columns.CUTS | Columns.PITCH_CUTS));
        assertFalse(made.columns().pitch.pairs().get(0).cuts());
        unset(made, 0, 1);
    }

    /** The same start with this cut. */
    static Start cut(Start start, Cut cut) {
        Change change = start.change();
        return new Start(start.source(), start.target(), start.deferred(),
                new Change(change.prescaler(), change.count(), change.mapping(),
                        Optional.of(cut), change.note(), change.detune(), change.levelPart(),
                        change.shapePart(), change.timerReset(), change.placeReset()));
    }

    /** The place in a source of one row is 0, and the file has two rows for it.
     *  A start after it without placeReset therefore has the bit in the
     *  file. */
    @Test
    void aStartAfterASourceOfOneRowResetsThePlace() {
        Row keeps = alone(Timer.A, tuned(1, TONE_A, OptionalInt.of(1000), OptionalInt.of(1),
                false));
        Row one = alone(Timer.A, tuned(2, TONE_A, OptionalInt.of(1000), OptionalInt.of(1),
                false));
        for (String name : List.of("one", "")) {
            // The first start of the timer is at place 0.
            Schema.Made made = Schema.of(pitched(List.of(WAVE, levels(name, 1)), List.of(UP), 4,
                    keeps, one, keeps, keeps));
            assertEquals(List.of(0, 0, Columns.PLACE_RESET, 0), IntStream.range(0, 4)
                    .mapToObj(row -> cell(made, 2, row) & Columns.PLACE_RESET).toList());
        }
        assertEquals("row 1: Timer A starts on pitchToneA without placeReset, in one pass after"
                + " the source one of one row and in the other after a longer one, and a source"
                + " of one row has two in the file", line(pitched(List.of(WAVE,
                        levels("one", 1)), List.of(UP), 1, keeps, keeps, one)));
    }

    /** A tune in which a sample uses the source of another one has the pitch
     *  columns and the block of the tune before that. The start of the sample
     *  sets the level part for the next start on its timer. */
    @Test
    void aTuneWithASharedSampleHasTheSamePitches() {
        Tune tune = pitched(List.of(WAVE, sample(0), sample(2)), List.of(UP, WIDE), 1,
                row(Map.of(Timer.A, tuned(1, TONE_A, 1000, 2), Timer.B, drum(2)), Map.of()),
                row(Map.of(Timer.A, bend(OptionalInt.of(1001), OptionalInt.of(2), false),
                        Timer.B, through(drum(3), 1, 0)), Map.of()),
                row(Map.of(Timer.A, tuned(1, TONE_A, 900, 1),
                        Timer.B, tuned(1, TONE_B, 1000, 1)), Map.of()));
        Share.Shared shared = Share.of(tune);
        assertEquals(1, shared.replaced());
        Schema.Made made = Schema.of(shared.tune());
        Schema.Made other = Schema.of(tune);
        assertEquals(other.columns().pitch, made.columns().pitch);
        for (int row = 0; row < 3; row++) {
            assertEquals(cells(other, 0, row), cells(made, 0, row), "row " + row);
        }
        assertEquals(List.of(0, 0, 1), IntStream.range(0, 3)
                .mapToObj(row -> cells(made, 0, row).get(0)).toList());
        assertEquals(List.of(WIDE.entries(), UP.entries(), List.of(-10, -10, 0)),
                made.columns().pitch.detunes());
    }

    /** A sample with every volume from 0 to 15, each lowered by {@code
     *  down}. */
    private static Source sample(int down) {
        return Tunes.once("lower by " + down, IntStream.range(0, Share.LEAST)
                .map(row -> Math.max(0, row * 7 % 16 - down)).boxed().toList());
    }

    /** A start of a source on setR9, without a transformation. */
    private static Start drum(int source) {
        return new Start(source, Optional.of(Tunes.setting(Register.R9)), false,
                new Change(Optional.of(Prescaler.BY_10), OptionalInt.of(100),
                        Map.of(Register.R9, Tunes.IDENTITY), Optional.empty(), true, true));
    }

    /** A tune with scales, detunes and notes, but without a start on a pitch
     *  target, has the file of the tune without them. */
    @Test
    void aTuneWithoutAStartOnAPitchTargetHasTheSameFile() {
        Start start = square(false, true);
        Change change = new Change(Optional.empty(), OptionalInt.of(90), Map.of(),
                Optional.empty(), false, false);
        Tune plain = new Tune(new Metadata("kept", "", "PitchesTest"), 50, List.of(WAVE, TWELVE),
                List.of(HALF, THIRD), Tunes.repeating(List.of(alone(Timer.A, start),
                alone(Timer.A, change)), 1));
        Change first = start.change();
        Tune with = waved(1,
                alone(Timer.A, new Start(start.source(), start.target(), false,
                        new Change(first.prescaler(), first.count(), first.mapping(),
                                first.cut(), OptionalInt.of(7), OptionalInt.of(1),
                                first.timerReset(), first.placeReset()))),
                alone(Timer.A, new Change(Optional.empty(), OptionalInt.of(90), Map.of(),
                        Optional.empty(), OptionalInt.of(8), OptionalInt.empty(), false,
                        false)));
        assertArrayEquals(converted(plain), converted(with));
    }

    /** The tune file as a converter writes it, with rows for the unit. */
    static byte[] converted(Tune tune) {
        Schema.Made made = Schema.of(Padding.toUnit(tune, YmToYmxr.UNIT, new Report()));
        return org.ymxr.Tune.write(made.columns(), made.sources(), made.rate(), YmToYmxr.UNIT,
                org.ymxr.Tune.CHOOSE, new Report(), tune.metadata().title()).file();
    }

    /** Each of these tunes is an error of the converter. */
    @Test
    void theErrorsOfAPitchTarget() {
        Start tone = tuned(1, TONE_A, 1000, 1);
        Row pitch = alone(Timer.A, tone);
        Row volume = alone(Timer.A, square(false, true));
        Row r0 = registers(Map.of(Register.R0, 5));
        Row note = alone(Timer.A, noted(900));
        error("the source hit runs on pitchToneA and plays once, and a source there repeats from"
                + " row 0", 0, alone(Timer.A, tuned(3, TONE_A, 1000, 1)));
        error("the source late runs on pitchToneB and repeats from row 1, and a source there"
                + " repeats from row 0", 0, alone(Timer.A, tuned(4, TONE_B, 1000, 1)));
        error("the source long runs on pitchToneA and has 65 rows, and a source there is 64 rows"
                + " at most", 0, alone(Timer.A, tuned(5, TONE_A, 1000, 1)));
        error("the source saw runs on pitchBuzzer with 9 levels, and a source there has 8 levels"
                + " at most", 0, alone(Timer.A, tuned(6, BUZZER, 1000, 4)));
        error("row 2: Timer A starts on setR8 without placeReset after a source on pitchToneA,"
                + " and a start between a pitch target and another one needs placeReset", 0,
                pitch, STOP, alone(Timer.A, square(false, false)));
        error("row 0: Timer A starts on pitchToneA without placeReset after a source on setR8,"
                + " and a start between a pitch target and another one needs placeReset", 0,
                alone(Timer.A, tuned(1, TONE_A, OptionalInt.of(1000), OptionalInt.of(1),
                        false)), volume);
        error("row 1: Timer A starts on the target the timer keeps, pitchToneA in the first pass"
                + " and setR8 in the loop, and a start on a pitch target has one target", 1,
                pitch, alone(Timer.A, tuned(1, null, OptionalInt.of(1000), OptionalInt.of(1),
                        true)), volume);
        String mixed = "and a row has one for both: set the note and the detune in this row";
        error("row 1: Timer A plays at the note the timer keeps, 1000 in the first pass and 900"
                + " in the loop, " + mixed, 1, pitch, alone(Timer.A, detuned(2)), note);
        error("row 1: Timer A plays at the detune the timer keeps, 1 in the first pass and 2 in"
                + " the loop, " + mixed, 1, pitch, note, alone(Timer.A, detuned(2)));
        error("row 1: Timer A plays at the note the timer keeps, 1000 in the first pass and 900"
                + " in the loop, " + mixed, 1, pitch, alone(Timer.A, tuned(1, TONE_A,
                        OptionalInt.empty(), OptionalInt.of(1), true)), note);
        String alone = " in one pass alone, and a row of the file does so in both or in neither";
        error("row 1: Timer A changes the note or the detune of a source on pitchToneA that runs"
                + alone, 1, pitch, note, STOP);
        error("row 1: the row sets R0 while Timer A plays on pitchToneA" + alone, 1, pitch, r0,
                STOP);
        error("row 1: the row syncs voice A while Timer A plays on pitchToneA" + alone, 1,
                volume, syncs(Voice.A), pitch);
        error("row 1: Timer A changes the mapping of an effect that is on a pitch target" + alone,
                1, pitch, alone(Timer.A, Tunes.remap(Map.of(Register.R8, 1))),
                alone(Timer.A, new Start(2, Optional.of(Tunes.setting(Register.R8)), false,
                        new Change(Optional.empty(), OptionalInt.empty(),
                                Map.of(Register.R8, 2), Optional.empty(), false, true))));
        error("row 1: Timer A changes the cut of an effect that is on a pitch target" + alone, 1,
                volume, alone(Timer.A, Tunes.recut(new Cut(0, 0))), pitch, STOP);
        error("row 1: Timer A changes the cut of an effect that is on a pitch target" + alone, 1,
                pitch, alone(Timer.A, Tunes.recut(new Cut(1, 2))), STOP);
        error("row 2: copy from frame or a sync reads R0, whose value the file leaves out because"
                + " a source on a pitch target ran on it: set R0 in this row", 2,
                row(Map.of(Timer.A, tone), Map.of(Register.R0, 5)), STOP,
                alone(Timer.A, new Start(Tunes.FRAME, Optional.of(Tunes.setting(Register.R0)),
                        false, Tunes.retune(Prescaler.BY_10, 100, false, true))),
                registers(Map.of(Register.R0, 9)));
    }

    /** It is an error if two timers write a register of the period of a pitch
     *  target, and both are known to run. A source that plays once can end
     *  earlier, and a deferred start can come later. The shape of the buzzer is
     *  in every tick, so another timer can write R13. */
    @Test
    void twoTimersOnThePeriodOfAPitchTarget() {
        Start pitch = tuned(1, TONE_A, 1000, 1);
        Start buzzer = tuned(4, BUZZER, 1000, 1);
        Start waits = new Start(1, pitch.target(), true, pitch.change());
        Stop stop = new Stop();
        overlap("row 0: Timer A plays on pitchToneA while Timer B runs on pitchToneA, and both"
                + " write R0", row(Map.of(Timer.A, pitch, Timer.B, pitch), Map.of()));
        overlap("row 1: Timer A plays on pitchToneA while Timer B runs on setR1, and both write R1",
                alone(Timer.A, pitch), alone(Timer.B, plays(2, Register.R1, false)));
        overlap("row 1: Timer D plays on pitchBuzzer while Timer B runs on setR12, and both write"
                + " R12", alone(Timer.B, plays(2, Register.R12, false)), alone(Timer.D, buzzer));
        String zero = "row 1: Timer A plays on pitchToneA while Timer B runs on setR0, and both"
                + " write R0";
        overlap(zero, alone(Timer.A, pitch), alone(Timer.B, plays(3, Register.R0, false)));
        overlap(zero, alone(Timer.B, plays(Tunes.FRAME, Register.R0, false)),
                alone(Timer.A, pitch));
        overlap(zero, alone(Timer.B, plays(2, Register.R0, false)),
                row(Map.of(Timer.A, pitch, Timer.B, plays(2, Register.R8, true)), Map.of()));
        // The source before a deferred start runs in the row of that start,
        // and a deferred start on a pitch target has come one row later.
        overlap(zero, alone(Timer.A, pitch), row(Map.of(Timer.A, plays(2, Register.R8, true),
                Timer.B, plays(2, Register.R0, false)), Map.of()), alone(Timer.B, stop));
        overlap("row 2: Timer A plays on pitchToneA while Timer B runs on setR0, and both write"
                + " R0", alone(Timer.A, plays(2, Register.R8, false)),
                row(Map.of(Timer.A, waits, Timer.B, plays(2, Register.R0, false)), Map.of()),
                EMPTY, alone(Timer.B, stop));
        // only in the loop
        overlap("row 1: Timer A plays on pitchToneA while Timer B runs on setR1, and both write R1",
                EMPTY, alone(Timer.A, pitch),
                row(Map.of(Timer.A, stop, Timer.B, plays(2, Register.R1, false)), Map.of()));

        Schema.of(hit(1, alone(Timer.B, plays(3, Register.R0, false)), alone(Timer.A, pitch)));
        Schema.of(hit(0, row(Map.of(Timer.B, plays(2, Register.R13, false), Timer.D, buzzer),
                Map.of())));
        Schema.of(hit(0, alone(Timer.B, plays(2, Register.R0, false)),
                row(Map.of(Timer.A, pitch, Timer.B, stop), Map.of()), STOP));
        Schema.of(hit(0, alone(Timer.B, plays(2, Register.R8, false)),
                alone(Timer.B, plays(2, Register.R0, true)), alone(Timer.A, pitch),
                row(Map.of(Timer.A, stop, Timer.B, stop), Map.of())));
        Schema.of(hit(0, alone(Timer.A, plays(2, Register.R8, false)),
                row(Map.of(Timer.A, waits, Timer.B, plays(2, Register.R0, false)), Map.of()),
                alone(Timer.B, stop)));
        Schema.of(hit(0, alone(Timer.A, pitch), alone(Timer.A, plays(2, Register.R8, true)),
                alone(Timer.B, plays(2, Register.R0, false)), alone(Timer.B, stop)));
        Schema.of(hit(3,
                new Row(Map.of(), Map.of(Timer.B, plays(2, Register.R0, false)), Set.of(),
                        Map.of(), Set.of(Timer.B), Set.of()),
                new Row(Map.of(), Map.of(Timer.A, pitch), Set.of(), Map.of(), Set.of(),
                        Set.of(Timer.B)), EMPTY));
    }

    /** A start of a source on a register, with both resets. */
    private static Start plays(int source, Register register, boolean deferred) {
        return new Start(source, Optional.of(Tunes.setting(register)), deferred,
                Tunes.retune(Prescaler.BY_10, 100, true, true));
    }

    /** A tune with the sources WAVE and TWELVE, one that plays once, and one
     *  for the buzzer. */
    private static Tune hit(int repeat, Row... rows) {
        return pitched(List.of(WAVE, TWELVE, Tunes.once("hit", List.of(0, 1)),
                new Source("saw", Tunes.repeating(List.of(List.of(0, 8), List.of(2, 10)), 0))),
                List.of(UP), repeat, rows);
    }

    private static void overlap(String line, Row... rows) {
        assertEquals(line + ", which this version leaves to a later one (SPEC.md section 8)",
                line(hit(0, rows)));
    }

    /** The converter must report this error for a tune with these rows. It has
     *  the sources and the detunes that the errors are about. */
    private static void error(String line, int repeat, Row... rows) {
        List<Source> sources = List.of(WAVE, TWELVE, Tunes.once("hit", List.of(0, 1)),
                Tunes.repeating("late", List.of(0, 1, 2), 1),
                Tunes.repeating("long", Collections.nCopies(65, 0), 0),
                new Source("saw", Tunes.repeating(IntStream.range(0, 9)
                        .mapToObj(level -> List.of(level, 8)).toList(), 0)));
        assertEquals(line, line(pitched(sources, List.of(UP, WIDE, DOWN,
                new Detune("steps", List.of(0, 1, 2, 3, 4, 5, 6, 7, 8))), repeat, rows)));
    }

    /** A tune in which each source plays with this number of detunes of 16
     *  levels, which are all different. */
    private static Tune many(int sources, int detunes) {
        List<Source> list = new ArrayList<>();
        List<Detune> steps = new ArrayList<>();
        List<Row> rows = new ArrayList<>();
        for (int source = 0; source < sources; source++) {
            list.add(Tunes.repeating("source " + (source + 1),
                    IntStream.range(0, 16).boxed().toList(), 0));
            for (int detune = 0; detune < detunes; detune++) {
                List<Integer> entries = new ArrayList<>(IntStream.range(0, 16).boxed().toList());
                entries.set(15, 15 + detune);
                entries.set(0, -source);
                steps.add(new Detune(String.valueOf(steps.size() + 1), entries));
                rows.add(alone(Timer.A, detune == 0
                        ? tuned(source + 1, TONE_A, 1000, steps.size()) : detuned(steps.size())));
            }
        }
        return pitched(list, steps, rows.size(), rows.toArray(new Row[0]));
    }

    /** A list has at most 256 detunes, a pitch block is at most 65,535 bytes,
     *  and a detune begins at most 32,767 bytes after its list. */
    @Test
    void theLimitsOfThePitchBlock() {
        Schema.Made made = Schema.of(many(3, 256));
        assertEquals(256, made.columns().pitch.lists().get(2).size());
        assertEquals(made.columns().pitch, TuneFile.read(file(made)).pitch());
        String full = "the source source 1 runs on pitchToneA with more than 256 detunes, and the"
                + " number of a detune is one byte";
        assertEquals(full, line(many(1, 257)));
        // Source 1 also runs in the repeat row, but only in the loop.
        Tune tune = many(1, 256);
        List<Source> sources = new ArrayList<>(tune.sources());
        sources.add(levels("other", 0, 15));
        List<Detune> detunes = new ArrayList<>(tune.detunes());
        detunes.add(new Detune("last", Collections.nCopies(16, 0)));
        List<Row> rows = new ArrayList<>(Tunes.rows(tune));
        rows.addAll(List.of(alone(Timer.A, tuned(2, TONE_A, 1000, 1)),
                alone(Timer.A, detuned(257)), alone(Timer.A, tuned(1, TONE_A, 1000, 1))));
        assertEquals(full, line(pitched(sources, detunes, 257, rows.toArray(new Row[0]))));
        assertEquals("the pitch block of the tune has a detune 32768 bytes after the start of its"
                + " list, and a list reaches 32767 bytes", line(many(4, 256)));
        assertEquals("the pitch block of the tune is 69720 bytes, and a pitch block is 65535"
                + " bytes at most", line(many(8, 256)));
    }

    /** The check of the pitch columns must find each cell of them, of a source
     *  and of the block that is not the one of the tune. The tune plays a tone
     *  on Timer A and the buzzer on Timer D. */
    @Test
    void theCheckOfThePitchColumnsFindsADamagedCell() {
        damaged(Optional.empty(), Optional.empty(), false, new int[0][]);
    }

    /** The same for a tune in which Timer A plays rows 1 to 2 and then rows 2
     *  to 3 of its source, and for each cell of the cut columns and of the cut
     *  index. */
    @Test
    void theCheckOfThePitchColumnsFindsAnotherCut() {
        int cut = Columns.cut(Columns.CUTS, 0);
        damaged(Optional.of(new Cut(1, 2)), Optional.of(new Cut(2, 3)), false, new int[][] {
            {cut, 0, 3}, {cut, 0, 0x81}, {cut, 1, 3}, {cut, 1, 0x82}, {cut + 1, 0, 0x81},
            {cut + 1, 1, 0x82}});
    }

    /** The same for a tune in which a change of the shape part of Timer D
     *  starts source 3 of the file, and for the source column of its row. */
    @Test
    void theCheckOfThePitchColumnsFindsOtherShapes() {
        damaged(Optional.empty(), Optional.empty(), true,
                new int[][] {{Columns.EFFECT + 5, 1, 1}, {Columns.EFFECT + 5, 1, 0x83}});
    }

    /** Changes one cell after the other in the columns of a tune, also these
     *  ones: the column, the row and the bits that change. The start of Timer A
     *  has the first cut, and the change after it the second one. If
     *  {@code shapes} is true, the second row also changes the shape part of
     *  Timer D. */
    private static void damaged(Optional<Cut> first, Optional<Cut> second, boolean shapes,
                                int[][] more) {
        Start tone = tuned(1, TONE_B, 1000, 1);
        Start buzzer = tuned(2, BUZZER, 700, 1);
        Change change = new Change(Optional.empty(), OptionalInt.empty(), Map.of(), second,
                OptionalInt.empty(), OptionalInt.of(2), false, false);
        Tune tune = pitched(List.of(WAVE, new Source("saw",
                Tunes.repeating(List.of(List.of(0, 8), List.of(1, 12)), 0))),
                List.of(UP, WIDE), 0,
                row(Map.of(Timer.A, first.map(cut -> cut(tone, cut)).orElse(tone),
                        Timer.D, shapes ? through(buzzer, 0, 0) : buzzer), Map.of()),
                row(shapes ? Map.of(Timer.A, change, Timer.D, PitchPartsTest.shaped(1))
                        : Map.of(Timer.A, change), Map.of()));
        Schema.Made made = Schema.of(tune);
        Pitches pitches = Objects.requireNonNull(Pitches.of(tune, 0,
                Schema.Passes.of(Tunes.rows(tune), 0), new int[] {0, 1}));
        Columns columns = made.columns();
        List<Sources.Source> sources = made.sources().all();
        pitches.verify(columns, sources);
        int at = Columns.pitch(columns.effects);
        for (int[] cell : Stream.concat(Stream.of(new int[][] {
            {Columns.EFFECT, 0, 1}, {Columns.EFFECT + 1, 0, 3}, // the target and the source
            {Columns.EFFECT + 1, 1, 0x80},
            {at, 0, 1}, {at, 1, 1}, {at, 1, 0x40}, // the number of the detune
            {at + 4, 0, 1}, {at + 4, 1, Pitch.SET}, {at + 8, 1, 4}, // the note
            {at + 5, 0, 1}, {at + 9, 0, 1}, // the note of the buzzer
        }), Stream.of(more)).toList()) {
            damaged(pitches, columns, sources, columns.column[cell[0]], cell[1], cell[2]);
        }
        for (Sources.Source source : sources.subList(1, sources.size())) {
            damaged(pitches, columns, sources, source.columns()[0], 1, 1); // a shape
        }
        damaged(pitches, columns, sources, sources.get(0).columns()[0], 2, 3); // a level
        pitches.verify(columns, sources);
        for (int i = 0; i < columns.cuts.size(); i++) {
            List<Cut> cuts = new ArrayList<>(columns.cuts);
            cuts.set(i, new Cut(cuts.get(i).first() - 1, cuts.get(i).last()));
            finds(pitches, new Columns(columns.column, columns.repeat, columns.effects,
                    columns.transformations, cuts, columns.claims, columns.pitch), sources,
                    "the first row of a cut");
        }
        Pitch block = columns.pitch;
        List<List<Integer>> detunes = new ArrayList<>(block.detunes());
        detunes.set(1, List.of(-20, 0, 25));
        finds(pitches, new Columns(columns.column, columns.repeat, columns.effects,
                columns.transformations, columns.cuts, columns.claims,
                new Pitch(block.scales(), block.pairs(), block.lists(), detunes)), sources,
                "a detune");
    }

    private static void damaged(Pitches pitches, Columns columns, List<Sources.Source> sources,
                                byte[] column, int row, int bits) {
        column[row] ^= (byte) bits;
        finds(pitches, columns, sources, "row " + row + " of " + Arrays.toString(column));
        column[row] ^= (byte) bits;
    }

    private static void finds(Pitches pitches, Columns columns, List<Sources.Source> sources,
                              String what) {
        String said = String.valueOf(assertThrows(IllegalStateException.class,
                () -> pitches.verify(columns, sources), what).getMessage());
        assertTrue(said.endsWith("play other periods than the tune on a pitch target"), said);
    }
}
