package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.ymxr.PitchWaitsTest.REST;
import static org.ymxr.PitchWaitsTest.deferred;
import static org.ymxr.PitchWaitsTest.errorOf;
import static org.ymxr.PitchWaitsTest.on;
import static org.ymxr.PitchWaitsTest.pairs;
import static org.ymxr.PitchWaitsTest.slow;
import static org.ymxr.PitchesTest.BUZZER;
import static org.ymxr.PitchesTest.DOWN;
import static org.ymxr.PitchesTest.EMPTY;
import static org.ymxr.PitchesTest.HALF;
import static org.ymxr.PitchesTest.STOP;
import static org.ymxr.PitchesTest.THIRD;
import static org.ymxr.PitchesTest.TONE_A;
import static org.ymxr.PitchesTest.TWELVE;
import static org.ymxr.PitchesTest.UP;
import static org.ymxr.PitchesTest.WAVE;
import static org.ymxr.PitchesTest.WIDE;
import static org.ymxr.PitchesTest.alone;
import static org.ymxr.PitchesTest.column;
import static org.ymxr.PitchesTest.cut;
import static org.ymxr.PitchesTest.detuned;
import static org.ymxr.PitchesTest.levels;
import static org.ymxr.PitchesTest.noted;
import static org.ymxr.PitchesTest.sets;
import static org.ymxr.PitchesTest.source;
import static org.ymxr.PitchesTest.through;
import static org.ymxr.PitchesTest.tuned;
import static org.ymxr.PitchesTest.unset;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.ymxs.Tunes;
import org.ymxs.YMXS.Change;
import org.ymxs.YMXS.Cut;
import org.ymxs.YMXS.Detune;
import org.ymxs.YMXS.Operation;
import org.ymxs.YMXS.Prescaler;
import org.ymxs.YMXS.Register;
import org.ymxs.YMXS.Row;
import org.ymxs.YMXS.Source;
import org.ymxs.YMXS.Start;
import org.ymxs.YMXS.Stop;
import org.ymxs.YMXS.Timer;
import org.ymxs.YMXS.Transformation;
import org.ymxs.YMXS.Tune;

/**
 * Tests the level part and the shape part of a mapping (YMXS, SPEC.md 3.10.4),
 * with the same cases as in the Go tree. The file has neither of them: a level
 * part makes another detune, and a shape part another source.
 */
final class PitchPartsTest {

    /** SAW has the levels of WAVE for the buzzer, and three shapes. TEETH has
     *  two levels and two shapes. */
    private static final Source SAW = new Source("saw", Tunes.repeating(
            List.of(List.of(0, 8), List.of(1, 10), List.of(2, 12)), 0));
    private static final Source TEETH = new Source("teeth", Tunes.repeating(
            List.of(List.of(2, 8), List.of(0, 10)), 0));

    /** SAME leaves each value as it is. TURN has levels 0 and 2 in the other
     *  order, and leaves shape 10 as it is. */
    private static final Transformation SAME = new Transformation("same",
            IntStream.range(0, 16).boxed().toList());
    private static final Transformation TURN = new Transformation("turn",
            List.of(2, 1, 0, 3, 4, 5, 6, 7, 14, 9, 10, 11, 8, 13, 12, 15));

    private static final Start TONE = tuned(1, TONE_A, 1000, 1);
    private static final Start ENVELOPE = tuned(3, BUZZER, 700, 1);

    /** {@link PitchesTest#pitched} with the transformations SAME and TURN, 3
     *  and 4, after HALF and THIRD. */
    private static Tune parted(List<Source> sources, List<Detune> detunes, int repeat,
                               Row... rows) {
        Tune tune = PitchesTest.pitched(sources, detunes, repeat, rows);
        return new Tune(tune.title(), tune.composer(), tune.writer(), tune.rate(),
                tune.sources(), List.of(HALF, THIRD, SAME, TURN), tune.table(), tune.author(),
                tune.comments(), tune.toneScale(), tune.buzzerScale(), tune.detunes());
    }

    /** The same with the sources WAVE, TWELVE, SAW and TEETH. */
    private static Tune parted(int repeat, Row... rows) {
        return parted(List.of(WAVE, TWELVE, SAW, TEETH), List.of(UP, WIDE, DOWN), repeat, rows);
    }

    /** A change of the level part. */
    private static Change leveled(int part) {
        return change(OptionalInt.of(part), OptionalInt.empty());
    }

    /** A change of the shape part. */
    static Change shaped(int part) {
        return change(OptionalInt.empty(), OptionalInt.of(part));
    }

    private static Change change(OptionalInt levels, OptionalInt shapes) {
        return new Change(Optional.empty(), OptionalInt.empty(), Map.of(), Optional.empty(),
                OptionalInt.empty(), OptionalInt.empty(), levels, shapes, false, false);
    }

    /** A detune through a level part is a detune of the file, with the entry of
     *  the mapped level for each level. A change of the level part sets both
     *  columns, as a change of the detune does. If every level is mapped to the
     *  same one as before, the columns stay unset. */
    @Test
    void aLevelPartMakesADetuneOfTheFile() {
        Change first = new Change(Optional.empty(), OptionalInt.empty(), Map.of(),
                Optional.empty(), OptionalInt.empty(), OptionalInt.of(1), OptionalInt.of(0),
                OptionalInt.empty(), false, false);
        Schema.Made made = Schema.of(parted(0, on(tuned(1, TONE_A, 30, 1)), on(leveled(1)),
                on(detuned(2)), on(leveled(3)), on(leveled(0)), on(leveled(2)), on(first)));
        assertEquals(List.of(List.of(-10, 0, 12), List.of(-10, -10, 0), List.of(-20, -20, 0),
                List.of(-20, 0, 24), List.of(-20, -20, -20)), made.columns().pitch.detunes());
        assertEquals(List.of(List.of(0, 1, 2, 3, 4)), made.columns().pitch.lists());
        sets(made, 0, 0, 0, 30, true);
        sets(made, 0, 1, 1, 30, false);
        sets(made, 0, 2, 2, 30, false);
        sets(made, 0, 3, 3, 30, false);
        unset(made, 0, 4);
        sets(made, 0, 5, 4, 30, true);  // through THIRD the source has one level
        sets(made, 0, 6, 0, 30, false);
        assertEquals(1, made.sources().count());
        // The two transformations are for the pitch target alone.
        assertEquals(List.of(), made.columns().transformations);
    }

    /** A part that leaves each level and each shape of the source as it is
     *  makes the file of a tune without a part. So do the parts under an
     *  effect that does not use them. */
    @Test
    void anIdentityPartMakesTheSameFile() {
        Start volume = PitchesTest.square(false, true);
        assertArrayEquals(converted(on(TONE), on(noted(1001)), EMPTY),
                converted(on(through(TONE, 3, 1)), on(noted(1001)), on(leveled(0))));
        assertArrayEquals(converted(on(ENVELOPE), EMPTY, EMPTY),
                converted(on(through(ENVELOPE, 3, 3)), on(shaped(0)), on(leveled(0))));
        assertArrayEquals(converted(on(volume), EMPTY, EMPTY),
                converted(on(through(volume, 4, 4)), on(shaped(1)), on(leveled(1))));
    }

    /** The file of a tune with these rows and then a start with the identity
     *  for both parts. */
    private static byte[] converted(Row... rows) {
        List<Row> all = new ArrayList<>(List.of(rows));
        all.add(on(through(ENVELOPE, 0, 0)));
        return PitchesTest.converted(parted(all.size(), all.toArray(Row[]::new)));
    }

    /** A new note is in the registers after the frame if the rows of the cut
     *  have one level through the part, or if two levels that the part maps to
     *  different ones are one level in the file (YMXS, SPEC.md 3.10.6). Levels
     *  0 and 2 have one entry in the detune flat. */
    @Test
    void theCoarseBitWithALevelPart() {
        Detune flat = new Detune("flat", List.of(0, 5, 0, 9));
        Detune steep = new Detune("steep", List.of(0, 5, 7, 9));
        Source steps = levels("steps", 0, 1, 2, 3);
        coarse(steps, new Cut(0, 1), steep, 0, false);
        coarse(steps, new Cut(0, 1), steep, 1, true);
        coarse(steps, new Cut(1, 2), steep, 1, false);  // levels 0 and 1 are one in both
        coarse(steps, new Cut(0, 3), steep, 1, false);
        coarse(steps, new Cut(0, 2), steep, 2, true);
        coarse(steps, new Cut(0, 3), flat, 3, true);
        coarse(levels("steps", 0, 1, 3), new Cut(0, 2), flat, 1, false);
    }

    /** A new note of this source under this cut, detune and level part must
     *  have this coarse bit. */
    private static void coarse(Source source, Cut cut, Detune detune, int part, boolean want) {
        sets(Schema.of(parted(List.of(source), List.of(detune), 0,
                on(cut(through(TONE, part, 0), cut)), on(noted(1001)))), 0, 1, 0, 1001, want);
    }

    /** Each of these tunes is an error of the converter. */
    @Test
    void theErrorsOfALevelPartAndAShapePart() {
        Stop stop = Tunes.STOP;
        String both = ", and a row of the file does so in both or in neither";
        String kept = " in the loop, and a row has one for both: set the ";
        error("the source wave runs on pitchToneA with detune 1, up, where level 0 is below level"
                + " 1, and with detune 1, up, through transformation 4, turn, where it is above"
                + " it, and the player has one order for the levels of a source", 0,
                through(TONE, 0, 0), leveled(4));
        error("", 0, through(ENVELOPE, 0, 0), leveled(4));
        error("row 1: Timer A plays through the level part the timer keeps, 0 in the first pass"
                + " and 1" + kept + "level part in this row", 1,
                TONE, noted(900), leveled(1), noted(1000));
        error("", 1, TONE, noted(900), leveled(3), noted(1000));
        error("row 1: Timer A changes the level part of a source on pitchToneA that runs in one"
                + " pass alone" + both, 1, TONE, leveled(1), stop);
        error("row 1: Timer A plays through the shape part the timer keeps, 0 in the first pass"
                + " and 4" + kept + "shape part in this row", 1, ENVELOPE, ENVELOPE, shaped(4));
        error("", 1, ENVELOPE, ENVELOPE, shaped(3));
        String alone = "row 1: Timer A changes the shape part of an effect that is on a pitch"
                + " target in one pass alone" + both;
        error(alone, 1, ENVELOPE, shaped(4), stop);
        error(alone, 1, ENVELOPE, shaped(4), TONE);
        error("row 1: Timer A changes the shape part of the source saw in the first pass and of"
                + " teeth in the loop, and a row of the file starts one source", 1,
                ENVELOPE, shaped(4), through(tuned(4, BUZZER, 700, 1), 0, 0));
    }

    /** The converter must report this error for a tune with these operations of
     *  Timer A, or no error for an empty text. */
    private static void error(String line, int repeat, Operation... operations) {
        List<Row> rows = new ArrayList<>();
        for (Operation one : operations) {
            rows.add(on(one));
        }
        assertEquals(line, errorOf(parted(repeat, rows.toArray(Row[]::new))));
    }

    /** If another source runs in the loop than in the first pass, each has the
     *  detune through the level part of its pass at the number of the row. */
    @Test
    void theLevelPartsOfTheTwoPassesOfDifferentSources() {
        Schema.Made made = Schema.of(parted(List.of(WAVE, levels("other", 0, 1, 2)),
                List.of(UP), 1, on(TONE), on(noted(1001)),
                on(through(tuned(2, TONE_A, 1001, 1), 1, 0))));
        sets(made, 0, 1, 0, 1001, false);
        assertEquals(List.of(UP.entries(), List.of(-10, 0)), made.columns().pitch.detunes());
        source(made, 2, 0, 0, 0x81);
    }

    /** A change to other shapes is a start of a source with these shapes. The
     *  target, the cut and the rate stay unset, or are those of the change, and
     *  so are the two resets. The row has the note columns of a start. A change
     *  to the same shapes or on an idle timer is left out. */
    @Test
    void aChangeOfTheShapePartStartsAnotherSource() {
        Change back = new Change(Optional.empty(), OptionalInt.of(90), Map.of(),
                Optional.empty(), OptionalInt.empty(), OptionalInt.empty(), OptionalInt.empty(),
                OptionalInt.of(3), true, false);
        Change last = new Change(Optional.empty(), OptionalInt.empty(), Map.of(),
                Optional.empty(), OptionalInt.of(701), OptionalInt.empty(), OptionalInt.empty(),
                OptionalInt.of(4), false, true);
        Schema.Made made = Schema.of(parted(0, on(through(ENVELOPE, 0, 0)), on(shaped(4)),
                on(back), on(shaped(0)), on(last), STOP, on(shaped(0))));
        byte[][] column = made.columns().column;
        column(new int[] {0x80 | 34, 0, 0, 0, 0, 0, 0}, column[Columns.EFFECT],
                "the target column");
        column(new int[] {0x81, 0x82, 0x81, 0, 0x82, 0x80, 0}, column[Columns.EFFECT + 1],
                "the source column");
        int by = 0x80 | Schema.select(Prescaler.BY_10);
        column(new int[] {by | Columns.TIMER_RESET | Columns.PLACE_RESET, 0,
            by | Columns.TIMER_RESET, 0, by | Columns.PLACE_RESET, 0, 0},
                column[Columns.EFFECT + 2], "the control column");
        column(new int[] {100, 0, 90, 0, 0, 0, 0}, column[Columns.EFFECT + 3],
                "the count column");
        for (int row : List.of(0, 1, 2, 4)) {
            sets(made, 0, row, 0, row == 4 ? 701 : 700, true);
        }
        for (int row : List.of(3, 5, 6)) {
            unset(made, 0, row);
        }
        source(made, 1, 0x08, 0x1A, 0x80 | 0x2C);
        source(made, 2, 0x0E, 0x1A, 0x80 | 0x28);
        assertEquals(List.of(new Pitch.Pair(0, 1, 34, 3, 0), new Pitch.Pair(0, 2, 34, 3, 0)),
                made.columns().pitch.pairs());
        assertEquals(17, TuneFile.read(PitchesTest.file(made)).version());
    }

    /** A timer keeps the shape part under another target and while it is idle.
     *  A start on pitchBuzzer then has the source with these shapes. Two
     *  timers share a source if they have the same shapes. */
    @Test
    void aStartHasTheShapesOfTheKeptPart() {
        for (int part : List.of(3, 4)) {
            Schema.Made made = Schema.of(parted(5, on(ENVELOPE), STOP,
                    alone(Timer.B, shaped(part)), alone(Timer.B, ENVELOPE), EMPTY));
            assertEquals(part - 2, made.sources().count(), "the sources for part " + part);
        }
        Schema.Made made = Schema.of(parted(4, on(TONE), on(shaped(4)), on(ENVELOPE), EMPTY));
        source(made, 2, 0x0E, 0x1A, 0x80 | 0x28);
    }

    /** Under a cut, the source with the other shapes has the cut that runs, so
     *  the cut column stays unset. A new cut in the same row sets it. Both
     *  pairs have the flag of a cut. */
    @Test
    void aChangeOfTheShapePartUnderACut() {
        Change recut = new Change(Optional.empty(), OptionalInt.empty(), Map.of(),
                Optional.of(new Cut(0, 1)), OptionalInt.empty(), OptionalInt.empty(),
                OptionalInt.empty(), OptionalInt.of(0), false, false);
        Tune tune = parted(0, on(cut(through(ENVELOPE, 0, 0), new Cut(1, 2))), on(shaped(4)),
                on(recut));
        Columns columns = Schema.of(tune).columns();
        column(new int[] {0x81, 0, 0x82}, columns.column[Columns.cut(columns.effects, 0)],
                "the cut column");
        column(new int[] {0x81, 0x82, 0x81}, columns.column[Columns.EFFECT + 1],
                "the source column");
        pairs("the cuts of both", tune, new Pitch.Pair(0, 1, 34, 3, 0, true, false, false),
                new Pitch.Pair(0, 2, 34, 3, 0, true, false, false));
    }

    /** The source before a change of the shape part runs on as another one, so
     *  a register of the target that the row sets has a warning, as in every
     *  other row of the source. */
    @Test
    void aRegisterInARowThatChangesTheShapePart() {
        Schema.Made made = Schema.of(parted(2, on(ENVELOPE),
                PitchesTest.row(Map.of(Timer.A, shaped(4)), Map.of(Register.R11, 5))));
        PitchesTest.register(made, 11, 0, 0);
        assertEquals(List.of("row 1: the row sets R11 while Timer A plays on pitchBuzzer, and the"
                + " file leaves the register out"), made.warnings());
    }

    /** A deferred start has the parts that its timer keeps after its row, and
     *  the flags of the pairs are those of the sources with these shapes. As
     *  long as it can wait, no row can change a level or a shape of a source
     *  that can run. The start of row 0 has the parts of the first pass in the
     *  loop. */
    @Test
    void thePartsWhileADeferredStartWaits() {
        Row first = on(through(slow(3, BUZZER, 700, 1), 0, 0));
        Row second = on(deferred(slow(3, BUZZER, 710, 1)));
        Row turned = on(deferred(through(slow(3, BUZZER, 710, 1), 0, 4)));
        Row tone = on(deferred(slow(1, TONE_A, 1000, 1)));
        Tune tune = parted(0, first, turned, EMPTY, EMPTY);
        column(new int[] {0x81, 0x82, 0, 0}, Schema.of(tune).columns().column[Columns.EFFECT + 1],
                "the source column");
        pairs("other shapes", tune, new Pitch.Pair(0, 1, 34, 3, 0, true, true, false),
                new Pitch.Pair(0, 2, 34, 3, 0, true, false, false));
        // The same source before and after the start has one flag more.
        pairs("the same shapes", parted(0, first, second, on(shaped(3)), on(leveled(3))),
                new Pitch.Pair(0, 1, 34, 3, 0, true, true, true));
        String levels = "row 2: Timer A changes the level part while the start of row 1" + REST;
        String shapes = "row 2: Timer A changes the shape part while the start of row 1" + REST;
        assertEquals(levels, errorOf(parted(0, first, second, on(leveled(1)), EMPTY)));
        assertEquals(shapes, errorOf(parted(0, first, second, on(shaped(4)), EMPTY)));
        // the shapes of one of the two sources alone
        assertEquals(shapes, errorOf(parted(0, first, turned, on(shaped(4)), EMPTY)));
        assertEquals(shapes, errorOf(parted(0, first, turned, on(shaped(0)), EMPTY)));
        assertEquals("", errorOf(parted(0, first, second, EMPTY, EMPTY, on(shaped(4)))));
        assertEquals("", errorOf(parted(0, first, second, EMPTY, EMPTY, on(leveled(1)))));
        // the source before the start is on another target
        assertEquals("", errorOf(parted(0, on(slow(1, TONE_A, 1000, 1)), tone, on(shaped(4)))));
        assertEquals(shapes, errorOf(parted(0, on(through(slow(1, TONE_A, 700, 1), 0, 0)),
                second, on(shaped(4)), EMPTY)));
        // A deferred start after a change of the shape part waits for the
        // source with the new shapes.
        pairs("a change before the start", parted(0, first, on(shaped(4)), tone, EMPTY, EMPTY),
                new Pitch.Pair(0, 1, 34, 3, 0),
                new Pitch.Pair(0, 2, 34, 3, 0, true, true, false),
                new Pitch.Pair(0, 3, 31, 3, 0, true, false, false));
    }
}
