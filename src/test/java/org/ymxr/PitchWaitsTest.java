package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.ymxr.PitchesTest.EMPTY;
import static org.ymxr.PitchesTest.STOP;
import static org.ymxr.PitchesTest.TONE_A;
import static org.ymxr.PitchesTest.TONE_B;
import static org.ymxr.PitchesTest.TWELVE;
import static org.ymxr.PitchesTest.WAVE;
import static org.ymxr.PitchesTest.cut;
import static org.ymxr.PitchesTest.levels;
import static org.ymxr.PitchesTest.noted;
import static org.ymxr.PitchesTest.sets;
import static org.ymxr.PitchesTest.unset;
import static org.ymxr.PitchesTest.waved;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.ymxs.Tunes;
import org.ymxs.YMXS.Change;
import org.ymxs.YMXS.Cut;
import org.ymxs.YMXS.Operation;
import org.ymxs.YMXS.Prescaler;
import org.ymxs.YMXS.Register;
import org.ymxs.YMXS.Row;
import org.ymxs.YMXS.Source;
import org.ymxs.YMXS.Start;
import org.ymxs.YMXS.Stop;
import org.ymxs.YMXS.Target;
import org.ymxs.YMXS.Timer;
import org.ymxs.YMXS.Tune;
import org.ymxs.YMXS.Voice;

/**
 * Tests a deferred start on a pitch target, or after a source on one (SPEC.md
 * 4.8), with the same cases as in the Go tree. The source before it has 4 rows,
 * at divisor 200 and count 122. That is a little less than half a frame a row,
 * so a start waits for up to 2.5 frames.
 */
final class PitchWaitsTest {

    private static final Target R8 = Tunes.setting(Register.R8);

    /** The start of the source before, and a deferred one after it. */
    private static final Start FIRST = slow(1, TONE_A, 1000, 1);
    private static final Start SECOND = deferred(slow(1, TONE_A, 1100, 2));
    private static final Start VOLUME = slow(2, R8, 1000, 1);

    /** A start on this target at that rate, with this note and detune and both
     *  resets. */
    static Start slow(int source, Target target, int note, int detune) {
        return new Start(source, Optional.of(target), false,
                new Change(Optional.of(Prescaler.BY_200), OptionalInt.of(122), Map.of(),
                        Optional.empty(), OptionalInt.of(note), OptionalInt.of(detune), true,
                        true));
    }

    /** The start as a deferred one. */
    static Start deferred(Start start) {
        return new Start(start.source(), start.target(), true, start.change());
    }

    /** The start without the reset of the place. */
    private static Start keeping(Start start) {
        Change change = start.change();
        return new Start(start.source(), start.target(), start.deferred(),
                new Change(change.prescaler(), change.count(), change.mapping(), change.cut(),
                        change.note(), change.detune(), change.levelPart(), change.shapePart(),
                        change.timerReset(), false));
    }

    /** The start with this cut. */
    private static Start under(Start start, int first, int last) {
        return cut(start, new Cut(first, last));
    }

    /** A row with this operation of Timer A. */
    static Row on(Operation operation) {
        return PitchesTest.alone(Timer.A, operation);
    }

    /** The error of the converter for a tune, or an empty text. */
    static String errorOf(Tune tune) {
        try {
            Schema.of(tune);
            return "";
        } catch (IllegalArgumentException e) {
            return String.valueOf(e.getMessage());
        }
    }

    /** The tune with these sources after its first two. */
    private static Tune with(Tune tune, Source... sources) {
        List<Source> all = new ArrayList<>(tune.sources());
        all.addAll(List.of(sources));
        return new Tune(tune.title(), tune.composer(), tune.writer(), tune.rate(), all,
                tune.transformations(), tune.table(), tune.author(), tune.comments(),
                tune.toneScale(), tune.buzzerScale(), tune.detunes());
    }

    /** A deferred start on a pitch target sets the note columns as another
     *  start does. Bit 15 is for the source that it starts, and bits 15 and 14
     *  are for the one before it. The file is version 18. */
    @Test
    void aDeferredStartOnAPitchTargetIsInTheFile() {
        Tune tune = waved(0, on(FIRST), on(deferred(slow(1, TONE_B, 1100, 2))), EMPTY, EMPTY);
        Schema.Made made = Schema.of(tune);
        byte[][] column = made.columns().column;
        PitchesTest.column(new int[] {0x81, 0x82, 0, 0}, column[Columns.EFFECT + 1],
                "the source column");
        PitchesTest.column(new int[] {0xE7, 0xEF, 0, 0}, column[Columns.EFFECT + 2],
                "the control column");
        sets(made, 0, 0, 0, 1000, true);
        sets(made, 0, 1, 0, 1100, true);
        unset(made, 0, 2);
        TuneFile read = TuneFile.read(PitchesTest.file(made));
        assertEquals(18, read.version());
        assertEquals(made.columns().pitch, read.pitch());
        assertEquals(0, made.columns().effects & Columns.CUTS);
        // The start of row 0 comes after this one in the loop, at once.
        pairs("two pitch sources", tune, new Pitch.Pair(0, 1, 31, 3, 0, true, true, false),
                new Pitch.Pair(0, 2, 32, 3, 1, true, false, false));
        pairs("a volume before it", waved(0, on(VOLUME), on(deferred(FIRST))),
                new Pitch.Pair(0, 2, 31, 3, 0, true, false, false));
        pairs("a volume after it", waved(0, on(FIRST), on(deferred(VOLUME))),
                new Pitch.Pair(0, 1, 31, 3, 0, true, true, false));
        pairs("an idle timer before it", waved(0, on(deferred(FIRST)), STOP),
                new Pitch.Pair(0, 1, 31, 3, 0, true, false, false));
        pairs("the same source again", waved(0, on(FIRST),
                on(deferred(slow(1, TONE_A, 1100, 1)))),
                new Pitch.Pair(0, 1, 31, 3, 0, true, true, true));
        // The source of row 0 can still run at row 2.
        pairs("the first source again while the second one waits", waved(0, on(FIRST),
                on(deferred(slow(1, TONE_B, 1100, 2))), on(deferred(FIRST))),
                new Pitch.Pair(0, 1, 31, 3, 0, true, true, true),
                new Pitch.Pair(0, 2, 32, 3, 1, true, true, false));
    }

    static void pairs(String name, Tune tune, Pitch.Pair... want) {
        assertEquals(List.of(want), Schema.of(tune).columns().pitch.pairs(), name);
    }

    /** The end of the error for a change while a start waits. */
    static final String REST = " can still wait, and a row changes the note, the detune, a part"
            + " or the cut of a source on a pitch target before such a start or after its"
            + " switch";

    /** No row can change the note, the detune or the cut from the row of a
     *  deferred start on, as long as it can wait. A change to the values that
     *  all sources have already is left out. The rate, the resets, a stop and
     *  another start are as for other sources. */
    @Test
    void aChangeWhileADeferredStartWaits() {
        Row first = on(FIRST);
        Row second = on(SECOND);
        Row volume = on(VOLUME);
        Row note = on(noted(900));
        Row recut = on(Tunes.recut(new Cut(0, 1)));
        String changes = "row 2: Timer A changes the note while the start of row 1";
        waits(changes, first, second, note, EMPTY);
        waits("row 3: Timer A changes the note while the start of row 1", first, second, EMPTY,
                note);
        waits("", first, second, EMPTY, EMPTY, note);
        waits("row 2: Timer A changes the detune while the start of row 1", first, second,
                on(PitchesTest.detuned(3)), EMPTY);
        waits("row 2: Timer A changes the cut while the start of row 1", first, second, recut,
                EMPTY);
        waits("", first, second, EMPTY, EMPTY, recut);
        // the note of one of the two sources alone
        waits(changes, first, second, on(noted(1000)), EMPTY);
        waits(changes, first, second, on(noted(1100)), EMPTY);
        // one of the two sources is on a volume
        waits(changes, volume, second, note, EMPTY);
        waits(changes, first, on(deferred(VOLUME)), note, EMPTY);
        waits("row 2: Timer A changes the cut while the start of row 1", volume, second, recut,
                EMPTY);
        // A reset of the timer adds a tick, and one of the place starts the
        // rows again. The kept rate is that of the start that waits, so a
        // change sets all of it.
        Row reset = on(Tunes.retune(Prescaler.BY_200, 122, true, false));
        Row place = on(Tunes.retune(Prescaler.BY_200, 122, false, true));
        waits("", first, second, reset, EMPTY, note);
        waits("row 4: Timer A changes the note while the start of row 1", first, second, reset,
                reset, note);
        waits("row 5: Timer A changes the note while the start of row 1", first, second, EMPTY,
                place, EMPTY, note);
        waits("", first, second, EMPTY, place, EMPTY, EMPTY, note);
        // the ticks that are left are faster
        waits("", first, second, on(Tunes.retune(Prescaler.BY_200, 60, false, false)), note);
        // the end of the wait
        waits("", first, second, STOP, note);
        waits("", first, second, first, note);
        // a second deferred start, which can come after the switch to the first
        Row third = on(deferred(slow(1, TONE_A, 1200, 1)));
        waits("row 4: Timer A changes the note while the start of row 2", first, second, third,
                EMPTY, note);
        waits("", first, second, third, EMPTY, EMPTY, note);
        // in the loop alone
        assertEquals("row 1: Timer A changes the note while the start of row 3" + REST,
                errorOf(waved(1, first, note, EMPTY, second)));
        // The two sources have the same note, detune and cut.
        Schema.Made made = Schema.of(waved(0, first, on(deferred(FIRST)), on(noted(1000)),
                on(Tunes.recut(Tunes.whole(WAVE)))));
        unset(made, 0, 2);
        unset(made, 0, 3);
        assertEquals(0, made.columns().effects & Columns.CUTS);
    }

    /** The converter must report the error with this start for a tune with
     *  these rows, or no error for an empty text. */
    private static void waits(String line, Row... rows) {
        assertEquals(line.isEmpty() ? "" : line + REST, errorOf(waved(0, rows)));
    }

    /** The mapping of a change is for the source that is not on a pitch target.
     *  A start on such a target does not use it. */
    @Test
    void aMappingWhileADeferredStartWaits() {
        Row parts = on(Tunes.remap(Map.of(Register.R1, 1, Register.R8, 1)));
        for (Tune tune : List.of(waved(3, on(VOLUME), on(SECOND), parts),
                waved(3, on(FIRST), on(deferred(VOLUME)), parts))) {
            PitchesTest.column(new int[] {0, 0, 0x81},
                    Schema.of(tune).columns().column[Columns.MAPPING], "the mapping column");
        }
        assertEquals(0, Schema.of(waved(3, on(FIRST), on(SECOND), parts)).columns().effects
                & Columns.MAPS);
        // In the first pass the volume can still run in row 2, and not in the
        // loop.
        assertEquals("row 2: Timer A changes the mapping of an effect that is on a pitch target"
                + " in one pass alone, and a row of the file does so in both or in neither",
                errorOf(waved(2, on(VOLUME), on(SECOND), parts, EMPTY, EMPTY)));
    }

    /** A deferred start without placeReset begins at the row after the last one
     *  of the source before it, on each target. A source of one row has two in
     *  the file. If the start then begins at another row, it resets the place,
     *  and is an error if it does not begin at the first row of its cut in the
     *  tune. */
    @Test
    void thePlaceOfADeferredStart() {
        Start single = slow(3, TONE_A, 1000, 1);
        String place = "row 1: Timer A starts on ";
        place("two pitch sources", 0, FIRST, other(4, TONE_A));
        place("a volume before it", 0, VOLUME, other(1, TONE_A));
        place("a volume after it", 0, FIRST, other(2, R8));
        assertEquals(place + "pitchToneA without placeReset after a source on setR8, and a start"
                + " between a pitch target and another one needs placeReset",
                errorOf(placed(slow(5, R8, 1000, 1), other(1, TONE_A))));
        String one = " without placeReset after the source one of one row, and a source of one"
                + " row has two in the file";
        assertEquals(place + "pitchToneA" + one, errorOf(placed(single, other(4, TONE_A))));
        assertEquals(place + "setR8" + one, errorOf(placed(single, other(2, R8))));
        place("one row before the first row of a cut", 0, single, under(other(1, TONE_A), 3, 3));
        place("one row before one row", 0, single, other(3, TONE_A));
        place("one row before rows 1 to 3", Columns.PLACE_RESET, single,
                under(other(1, TONE_A), 1, 3));
        place("one row before rows 1 and 2 of a volume", Columns.PLACE_RESET, single,
                under(other(6, R8), 1, 2));
    }

    /** A deferred start without placeReset. */
    private static Start other(int source, Target target) {
        return deferred(keeping(slow(source, target, 1000, 1)));
    }

    /** A tune with these two starts, and four more sources. */
    private static Tune placed(Start first, Start second) {
        return with(waved(0, on(first), on(second), EMPTY, STOP), levels("one", 1),
                levels("two", 0, 2), Tunes.once("hit", List.of(0, 1)), levels("three", 3, 2, 1));
    }

    /** The second start must have this reset of the place in the file. */
    private static void place(String name, int reset, Start first, Start second) {
        assertEquals(reset, PitchesTest.cell(Schema.of(placed(first, second)), 2, 1)
                & Columns.PLACE_RESET, name);
    }

    /** A stop, a restore and another start each end the wait of a deferred
     *  start. If one of them comes while that start can still wait, it is not
     *  known which source ran last. A start without placeReset after it must
     *  then have the right place after each of them. */
    @Test
    void aStartAfterAStopThatEndsAWait() {
        places(Set.of(), next -> List.of(STOP, on(next)));
    }

    @Test
    void aStartAfterARestoreThatEndsAWait() {
        places(Set.of(Timer.A), next -> List.of(new Row(Map.of(), Map.of(), Set.of(), Map.of(),
                Set.of(), Set.of(Timer.A)), claims(next, Set.of(Timer.A))));
    }

    @Test
    void aStartThatEndsAWait() {
        places(Set.of(), next -> List.of(on(next)));
    }

    /** A row with this start and these claims. */
    private static Row claims(Start start, Set<Timer> claims) {
        return new Row(Map.of(), Map.of(Timer.A, start), Set.of(), Map.of(), claims, Set.of());
    }

    /** Checks a start without placeReset after a deferred one. {@code ends} has
     *  the rows that end the wait, and the last of them has this start. The
     *  first row has these claims. */
    private static void places(Set<Timer> claims, Function<Start, List<Row>> ends) {
        Start single = slow(3, TONE_A, 1000, 1);
        String between = ", and a start between a pitch target and another one needs placeReset";
        places(claims, ends, "a volume after a pitch source", FIRST, VOLUME, 0,
                "setR8 without placeReset after a source on pitchToneA" + between,
                keeping(VOLUME));
        places(claims, ends, "a pitch source after a volume", VOLUME, FIRST, 0,
                "pitchToneA without placeReset after a source on setR8" + between,
                keeping(FIRST));
        places(claims, ends, "a pitch source after one of one row", single, FIRST, 0,
                "pitchToneA without placeReset after the source one of one row, and a source of"
                + " one row has two in the file", keeping(FIRST));
        places(claims, ends, "pitch sources alone", FIRST, FIRST, 0, "", keeping(FIRST));
        places(claims, ends, "a start with placeReset", FIRST, VOLUME, 0, "", VOLUME);
        places(claims, ends, "the second start", FIRST, VOLUME, 0, "", VOLUME, keeping(VOLUME));
        places(claims, ends, "after the switch", FIRST, VOLUME, 2, "", keeping(VOLUME));
    }

    /** The same for one tune. {@code idle} is the number of rows without an
     *  operation after the deferred start, and {@code next} has the start in
     *  the last row that ends the wait, and one more for each row after it. */
    private static void places(Set<Timer> claims, Function<Start, List<Row>> ends, String name,
                               Start first, Start second, int idle, String line, Start... next) {
        List<Row> rows = new ArrayList<>(List.of(claims(first, claims), on(deferred(second))));
        for (int row = 0; row < idle; row++) {
            rows.add(EMPTY);
        }
        rows.addAll(ends.apply(next[0]));
        String said = line.isEmpty() ? "" : "row " + (rows.size() - 1) + ": Timer A starts on "
                + line;
        for (int n = 1; n < next.length; n++) {
            rows.add(on(next[n]));
        }
        assertEquals(said, errorOf(with(waved(rows.size(), rows.toArray(new Row[0])),
                levels("one", 1))), name);
    }

    /** A row that sets a register of the source before a deferred start leaves
     *  it out in the row of the start alone. As long as the start can wait, the
     *  file has the register, with a warning. A register of the source that the
     *  start begins is left out from the next row on. */
    @Test
    void aRegisterWhileADeferredStartWaits() {
        Map<Register, Integer> sets = Map.of(Register.R0, 5, Register.R2, 7);
        Row row = PitchesTest.registers(sets);
        Start second = deferred(slow(1, TONE_B, 1100, 1));
        Schema.Made made = Schema.of(waved(5, PitchesTest.row(Map.of(Timer.A, FIRST), sets),
                PitchesTest.row(Map.of(Timer.A, second), sets), row, row, row));
        PitchesTest.register(made, 0, 0, 0, 5, 5, 5);
        PitchesTest.register(made, 2, 7, 7, 0, 0, 0);
        assertEquals(List.of("row 1: the row sets R0 while Timer A plays on pitchToneA, and the"
                + " file leaves the register out",
                "row 2: the row sets R0 while the start of row 1 can still wait, and Timer A"
                + " plays on pitchToneA until its switch, as in 1 more",
                "row 2: the row sets R2 while Timer A plays on pitchToneB, and the file leaves"
                + " the register out, as in 2 more"), made.warnings());
        // A sync of the voice is left out in the row of the start, and stays
        // after it.
        made = Schema.of(waved(5, PitchesTest.row(Map.of(Timer.A, FIRST), sets),
                new Row(sets, Map.of(Timer.A, second), Set.of(Voice.A), Map.of(), Set.of(),
                        Set.of()),
                new Row(sets, Map.of(), Set.of(Voice.A), Map.of(), Set.of(), Set.of()), row,
                row));
        PitchesTest.register(made, 1, 0, 0, Columns.SYNC, 0, 0);
        // After a source that plays once, the start can write the period in its
        // row, and the register is left out.
        made = Schema.of(with(waved(5, on(slow(3, R8, 1000, 1)),
                PitchesTest.row(Map.of(Timer.A, deferred(slow(1, TONE_A, 1100, 1))), sets),
                EMPTY), Tunes.once("hit", List.of(0, 1, 2))));
        PitchesTest.register(made, 0, 0, 0, 0);
        assertEquals(List.of("row 1: the row sets R0 while Timer A plays on pitchToneA, and the"
                + " file leaves the register out"), made.warnings());
    }

    /** Copy from frame reads the value that a row last set. If its start is
     *  deferred, a source on a pitch target can run on the register up to the
     *  switch, and the row cannot set it again. */
    @Test
    void aDeferredCopyAfterAPitchSource() {
        Row copies = on(deferred(slow(Tunes.FRAME, Tunes.setting(Register.R0), 1000, 1)));
        Map<Register, Integer> sets = Map.of(Register.R0, 5);
        assertEquals("row 1: copy from frame starts deferred and reads R0, whose value the file"
                + " leaves out because a source on a pitch target runs on it until the switch",
                errorOf(waved(4, PitchesTest.row(Map.of(Timer.A, FIRST), sets), copies, EMPTY,
                        EMPTY)));
        // The value is that of a row before the source.
        PitchesTest.register(Schema.of(waved(5, PitchesTest.registers(sets), on(FIRST), copies,
                EMPTY, EMPTY)), 0, 5, 0, 0, 0, 0);
    }

    /** A sync while a start waits reads the frame value if the switch has
     *  come. */
    @Test
    void aSyncWhileADeferredStartWaits() {
        Map<Register, Integer> sets = Map.of(Register.R0, 5, Register.R1, 1);
        Row second = on(deferred(slow(1, TONE_B, 1000, 1)));
        Row sync = PitchesTest.syncs(Voice.A);
        assertEquals("", errorOf(waved(4, PitchesTest.registers(sets), on(FIRST), second,
                sync)));
        assertEquals("row 3: copy from frame or a sync reads R0, whose value the file leaves out"
                + " because a source on a pitch target ran on it: set R0 in this row",
                errorOf(waved(4, EMPTY, PitchesTest.row(Map.of(Timer.A, FIRST), sets), second,
                        sync)));
    }
}
