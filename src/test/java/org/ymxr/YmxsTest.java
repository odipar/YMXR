package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.ymxs.Chip;
import org.ymxs.Text;
import org.ymxs.YMXS.Cut;
import org.ymxr.Version12.Effect;
import org.ymxr.Version12.Mapping;
import org.ymxr.Version12.OneConnection;
import org.ymxr.Version12.Recut;
import org.ymxs.YMXS.Register;
import org.ymxr.Version12.Remap;
import org.ymxr.Version12.Retune;
import org.ymxr.Version12.Row;
import org.ymxr.Version12.Single;
import org.ymxr.Version12.Start;
import org.ymxs.YMXS.Timer;
import org.ymxr.Version12.Timing;
import org.ymxr.Version12.Transformation;
import org.ymxr.Version12.Tune;

/**
 * Tests the conversion through a YMXS structure (doc/ymxs.md). Every tune
 * under {@code ym/test} becomes a YMXS tune, is written as JSON, read back,
 * and converted to columns.
 *
 * <p>No part of a tune may get lost on the way. The file from the structure,
 * and the one from its JSON, must be the same as that of the converter, byte
 * for byte. {@code ConformanceTest} compares the files of seven of these dumps
 * with the conformance kit, so the conversion of these cannot change without a
 * failure in one of the two.
 */
final class YmxsTest {

    private static List<Path> dumps() throws IOException {
        try (Stream<Path> at = Files.list(Path.of("ym/test"))) {
            return at.filter(one -> one.toString().endsWith(".ym")).sorted().toList();
        }
    }

    /** The tune file that the converter writes for a dump. */
    private static byte[] converted(Path dump) throws IOException {
        return YmToYmxr.convert(Files.readAllBytes(dump), List.of("-dtx3"), new Report())
                .written().file();
    }

    /** The tune file for the same dump through the structure and its JSON. */
    private static byte[] throughTheForm(Path dump) throws IOException {
        org.ymxs.YMXS.Tune tune = org.ymxs.ym.Read.of(
                org.ymxs.ym.Dump.read(Files.readAllBytes(dump)), "ym-to-ymxs");
        org.ymxs.YMXS.Tune back = Text.read(Text.write(org.ymxs.Tunes.multi(tune))).tunes()
                .get(0);
        Schema.Made made = Schema.of(Padding.toUnit(back, YmToYmxr.UNIT, new Report()).tune());
        // the tune file has the name of the tune, as in ymxs-to-ymxr
        return org.ymxr.Tune.write(made.columns(), made.sources(), made.rate(),
                YmToYmxr.UNIT, org.ymxr.Tune.CHOOSE, new Report(), back.metadata().title()).file();
    }

    @Test
    void everyTuneConvertsThroughTheStructureToTheSameFile() throws IOException {
        List<Path> dumps = dumps();
        assertTrue(dumps.size() >= 10, () -> "only " + dumps.size() + " dumps read");
        for (Path dump : dumps) {
            assertArrayEquals(converted(dump), throughTheForm(dump),
                    dump + " converts to another file through the structure");
        }
    }

    @Test
    void theFormReadsBackAsTheStructureItWas() throws IOException {
        Path dump = dumps().stream().filter(at -> at.toString().contains("Turrican - world"))
                .findFirst().orElseThrow();
        org.ymxs.YMXS.Tune tune = org.ymxs.ym.Read.of(
                org.ymxs.ym.Dump.read(Files.readAllBytes(dump)), "ym-to-ymxs");
        org.ymxs.YMXS.Tune back = Text.read(Text.write(org.ymxs.Tunes.multi(tune))).tunes()
                .get(0);
        assertEquals(org.ymxs.Tunes.rows(tune).size(), org.ymxs.Tunes.rows(back).size(), "the rows");
        assertEquals(tune.sources(), back.sources(), "the sources");
        assertEquals(tune.table().repeat(), back.table().repeat(), "the row it repeats to");
        for (int r = 0; r < org.ymxs.Tunes.rows(tune).size(); r++) {
            assertEquals(org.ymxs.Tunes.registers(org.ymxs.Tunes.rows(tune).get(r)),
                    org.ymxs.Tunes.registers(org.ymxs.Tunes.rows(back).get(r)), "row " + r + "'s registers");
            assertEquals(org.ymxs.Tunes.operations(org.ymxs.Tunes.rows(tune).get(r)).toString(),
                    org.ymxs.Tunes.operations(org.ymxs.Tunes.rows(back).get(r)).toString(),
                    "row " + r + "'s effects");
        }
    }

    /** A structure that a test makes itself, for what a dump cannot have. */
    private static Tune built(List<Row> rows, int repeat) {
        return new Tune("built", "", "YmxsTest", 50, Version12.repeating(rows, repeat));
    }

    private static Row row(Map<Register, Integer> registers, Timer timer, Effect effect) {
        Map<Timer, Effect> effects = new EnumMap<>(Timer.class);
        effects.put(timer, effect);
        return new Row(registers, effects, Set.of(), Map.of());
    }

    /** A start of {@code source} on {@code register} with the identity. */
    private static Start start(Register register, Single source, Timing timing,
                               boolean deferred) {
        return start(register, source, timing, deferred, Version12.NO_PARTS);
    }

    private static Start start(Register register, Single source, Timing timing,
                               boolean deferred, Mapping mapping) {
        return Version12.start(new OneConnection(Version12.setting(register), source), timing, deferred,
                mapping);
    }

    @Test
    void aColumnIsWrittenWhereItDiffersFromWhatThePlayerKeeps() {
        Version12.Single square = Version12.repeating("square 12", List.of(12, 0), 0);
        List<Row> rows = new ArrayList<>();
        rows.add(row(Map.of(), Timer.A, start(Register.R8, square, new Timing(
                Chip.prescaler(4), 100, true, true), false)));
        // the rate is the same, so neither of its columns is set
        rows.add(row(Map.of(), Timer.A, new Retune(new Timing(Chip.prescaler(4), 100, false, false))));
        // only the count changes
        rows.add(row(Map.of(), Timer.A, new Retune(new Timing(Chip.prescaler(4), 90, false, false))));
        // only the select changes
        rows.add(row(Map.of(), Timer.A, new Retune(new Timing(Chip.prescaler(10), 90, false, false))));
        byte[][] column = Schema.of(Version12.read(built(rows, 0))).columns().column;
        int control = Columns.EFFECT + 2;
        int count = Columns.EFFECT + 3;
        assertEquals(0x80 | Columns.TIMER_RESET | Columns.PLACE_RESET | 1,
                column[control][0] & 0xFF, "the start writes the control column");
        assertEquals(100, column[count][0] & 0xFF, "and the count");
        assertEquals(0, column[control][1] & 0xFF, "an unmoved rate leaves the control column at 0");
        assertEquals(0, column[count][1] & 0xFF, "and no count");
        assertEquals(0, column[control][2] & 0xFF, "a count that moved leaves the control column at 0");
        assertEquals(90, column[count][2] & 0xFF, "and the count");
        assertEquals(0x80 | 2, column[control][3] & 0xFF, "a select that moved writes it");
        assertEquals(0, column[count][3] & 0xFF, "and leaves the count unwritten");
    }

    /** A square, then a deferred start of a falling source on its timer, and
     *  a retune before the switch (SPEC.md 4.8). */
    static Tune deferred() {
        Version12.Single loud = Version12.repeating("square 12", List.of(12, 0), 0);
        Version12.Single fall = Version12.once("fall", List.of(15, 10, 5, 0));
        Timing stopped = new Timing(Chip.prescaler(200), 100, true, true);
        Timing same = new Timing(Chip.prescaler(200), 100, false, true);
        List<Row> rows = new ArrayList<>();
        rows.add(row(Map.of(), Timer.A, start(Register.R8, loud, stopped, false)));
        rows.add(row(Map.of(), Timer.A, start(Register.R8, fall, same, true)));
        rows.add(row(Map.of(), Timer.A, new Version12.Retune(same)));
        rows.add(new Row(Map.of(), Map.of(), Set.of(), Map.of()));
        return built(rows, 0);
    }

    /**
     * Starts without placeReset on another target, with another number of
     * rows, and after the tune repeats, and one on a timer that has not run
     * yet. The tune repeats to row 1. The start in that row follows the start
     * of row 0 in the first pass, and the last start on its timer in later
     * passes.
     */
    static Tune outsideRule3a() {
        Version12.Single loud = Version12.repeating("square 12", List.of(12, 0), 0);
        Version12.Single soft = Version12.repeating("square 6", List.of(6, 0), 0);
        Version12.Single four = Version12.repeating("four rows", List.of(9, 10, 11, 12), 0);
        Timing stopped = new Timing(Chip.prescaler(4), 100, true, true);
        Timing kept = new Timing(Chip.prescaler(4), 100, false, false);
        List<Row> rows = new ArrayList<>();
        Map<Timer, Effect> first = new EnumMap<>(Timer.class);
        first.put(Timer.A, start(Register.R8, loud, stopped, false));
        first.put(Timer.D, start(Register.R10, soft,
                new Timing(Chip.prescaler(4), 100, true, false), false));
        rows.add(new Row(Map.of(), first, Set.of(), Map.of()));
        rows.add(row(Map.of(), Timer.A, start(Register.R8, soft, kept, false)));
        rows.add(row(Map.of(), Timer.A, start(Register.R8, four, kept, false)));
        rows.add(row(Map.of(), Timer.A, start(Register.R9, four, kept, false)));
        rows.add(row(Map.of(), Timer.D, start(Register.R10, loud, kept, false)));
        rows.add(new Row(Map.of(), Map.of(), Set.of(), Map.of()));
        return built(rows, 1);
    }

    /**
     * A volume table for sixteen keys, with entry k = floor(k * most / 15).
     */
    private static Transformation volume(int most) {
        List<Integer> entries = new ArrayList<>();
        for (int k = 0; k < 16; k++) {
            entries.add(k * most / 15);
        }
        return new Transformation("V" + most, entries);
    }

    /**
     * A fade: a square that starts through V15, is remapped through V10, V5
     * and V0, and then stops (YMXS, SPEC.md 3.6).
     */
    static Tune fade() {
        Single loud = Version12.repeating("square 12", List.of(12, 0), 0);
        List<Row> rows = new ArrayList<>();
        rows.add(row(Map.of(), Timer.A, start(Register.R8, loud,
                new Timing(Chip.prescaler(4), 100, true, true), false,
                Version12.mapping(volume(15)))));
        for (int most : new int[] {10, 5, 0}) {
            rows.add(row(Map.of(), Timer.A, new Remap(Version12.mapping(volume(most)))));
        }
        rows.add(new Row(Map.of(), Map.of(Timer.A, Version12.STOP), Set.of(), Map.of()));
        return built(rows, 0);
    }

    /** A start through V15 at row 3. The tune has five rows, of which the
     *  last is a stop, and repeats to row 1. For unit 2, a row is added
     *  before row 1. */
    static Tune mappedAfterPadding() {
        Single loud = Version12.repeating("square 12", List.of(12, 0), 0);
        Timing stopped = new Timing(Chip.prescaler(4), 100, true, true);
        List<Row> rows = new ArrayList<>();
        rows.add(row(Map.of(), Timer.A, start(Register.R8, loud, stopped, false)));
        rows.add(new Row(Map.of(), Map.of(), Set.of(), Map.of()));
        rows.add(new Row(Map.of(), Map.of(), Set.of(), Map.of()));
        rows.add(row(Map.of(), Timer.A, start(Register.R8, loud, stopped, false,
                Version12.mapping(volume(15)))));
        rows.add(new Row(Map.of(), Map.of(Timer.A, Version12.STOP), Set.of(), Map.of()));
        return built(rows, 1);
    }

    /** A square, and then a remap of its effect to the identity. */
    static Tune remapped() {
        Single loud = Version12.repeating("square 12", List.of(12, 0), 0);
        List<Row> rows = new ArrayList<>();
        rows.add(row(Map.of(), Timer.A, start(Register.R8, loud,
                new Timing(Chip.prescaler(4), 100, true, true), false)));
        rows.add(row(Map.of(), Timer.A, new Remap(Version12.NO_PARTS)));
        rows.add(new Row(Map.of(), Map.of(), Set.of(), Map.of()));
        return built(rows, 0);
    }

    /** A sweep of the envelope period on Timer A, with two values in a row,
     *  and a voice on Timer B, with three. */
    static Tune several() {
        Version12.Pair sweep = new Version12.Pair("period",
                Version12.repeating(List.of(new Version12.Two(0, 200),
                        new Version12.Two(255, 255)), 0));
        Version12.Triple voice = new Version12.Triple("a voice",
                Version12.repeating(List.of(new Version12.Three(64, 2, 15),
                        new Version12.Three(128, 1, 12)), 0));
        Timing stopped = new Timing(Chip.prescaler(4), 100, true, true);
        Map<Timer, Effect> both = new EnumMap<>(Timer.class);
        both.put(Timer.A, Version12.start(new Version12.TwoConnection(
                new org.ymxs.YMXS.SetEnvelope(), sweep), stopped, false, Version12.NO_PARTS));
        both.put(Timer.B, Version12.start(new Version12.ThreeConnection(
                new org.ymxs.YMXS.SetVoice(org.ymxs.YMXS.Voice.A, false), voice), stopped, false,
                Version12.NO_PARTS));
        return built(List.of(new Row(Map.of(), both, Set.of(), Map.of()), new Row(Map.of(), Map.of(), Set.of(), Map.of())), 0);
    }

    /** The message that the writer reports for {@code tune}. */
    private static String reported(Tune tune) {
        return String.valueOf(assertThrows(IllegalArgumentException.class,
                () -> Schema.of(Version12.read(tune))).getMessage());
    }

    /** The tune file of {@code tune}, with the padding and the name that
     *  {@code ymxs-to-ymxr} uses. */
    private static byte[] file(Tune tune) {
        Schema.Made made = Schema.of(Padding.toUnit(Version12.read(tune), YmToYmxr.UNIT, new Report()));
        return org.ymxr.Tune.write(made.columns(), made.sources(), made.rate(),
                YmToYmxr.UNIT, BuiltTunes.RING, new Report(), tune.title()).file();
    }

    /** The mapping column of effect {@code i}. */
    private static byte[] mapping(Schema.Made made, int i) {
        return made.columns().column[Columns.MAPPING + i];
    }

    /**
     * A table with a name and {@code size} entries, with entry k = floor(k /
     * by). It is never the identity.
     */
    private static Transformation divided(String name, int size, int by) {
        List<Integer> entries = new ArrayList<>();
        for (int k = 0; k < size; k++) {
            entries.add(k / by);
        }
        return new Transformation(name, entries);
    }

    /** A row with an operation on each of two timers. */
    private static Row row(Timer one, Effect first, Timer two, Effect second) {
        Map<Timer, Effect> effects = new EnumMap<>(Timer.class);
        effects.put(one, first);
        effects.put(two, second);
        return new Row(Map.of(), effects, Set.of(), Map.of());
    }

    private static final Timing STOPPED = new Timing(Chip.prescaler(4), 100, true, true);

    /**
     * A remap to the identity and a remap of a timer outside the tune do not
     * write a mapping. The file must be the same as without these operations,
     * in version 9 (SPEC.md 3.3.5; rule 2(g)).
     */
    @Test
    void aTuneThroughTheIdentityWithRemapsWritesTheFileOfVersionNine() {
        Single loud = Version12.repeating("square 12", List.of(12, 0), 0);
        Start start = start(Register.R8, loud, STOPPED, false);
        Tune with = built(List.of(row(Map.of(), Timer.A, start),
                row(Timer.A, new Remap(Version12.NO_PARTS), Timer.D,
                        new Remap(Version12.mapping(Version12.IDENTITY))),
                row(Map.of(), Timer.A, new Remap(Version12.mapping(Version12.IDENTITY))),
                row(Map.of(), Timer.A, start(Register.R8, loud, STOPPED, true)),
                row(Map.of(), Timer.A, new Remap(Version12.NO_PARTS))), 1);
        Tune without = built(List.of(row(Map.of(), Timer.A, start), Version12.EMPTY, Version12.EMPTY,
                row(Map.of(), Timer.A, start(Register.R8, loud, STOPPED, true)),
                Version12.EMPTY), 1);
        byte[] file = file(with);
        assertEquals(org.ymxr.Tune.UNMAPPED, org.ymxr.Tune.getWord(file, 4));
        assertEquals(Columns.C, Schema.of(Version12.read(with)).columns().count(), "thirty columns");
        assertArrayEquals(file(without), file, "the file of the tune without the remaps");
    }

    /**
     * A triangle of 32 rows on setR8. It starts on Timer A at row 0 with
     * {@code cut}, {@code second} is row 1, and Timer A stops at row 2, which
     * is the repeat row (YMXS, SPEC.md 3.7.4).
     */
    private static Tune triangle(Cut cut, Row second) {
        return built(List.of(row(Map.of(), Timer.A, under(cut, Version12.NO_PARTS)), second,
                row(Map.of(), Timer.A, Version12.STOP)), 2);
    }

    /** The triangle, which starts with the cut of rows 0 to 15. */
    static Tune cut() {
        return triangle(new Cut(0, 15), Version12.EMPTY);
    }

    /** The triangle, which starts with all its rows, and a recut to rows 16
     *  to 31 on {@code timer} at row 1. */
    static Tune recut(Timer timer) {
        return triangle(new Cut(0, 31), row(Map.of(), timer, new Recut(new Cut(16, 31))));
    }

    /** The source of {@link #triangle}, for effect 0. */
    private static Single triangle() {
        return Version12.repeating("triangle", IntStream.range(0, 32)
                .map(n -> n < 16 ? n : 31 - n).boxed().toList(), 0);
    }

    /** A start of the triangle on setR8 with {@code cut} and {@code mapping}. */
    private static Start under(Cut cut, Mapping mapping) {
        return new Start(new OneConnection(Version12.setting(Register.R8), triangle()), STOPPED,
                false, mapping, cut);
    }

    /**
     * A start with a cut needs version 11. Without mappings the tune has
     * thirty-four columns, with the cut columns at 30 to 33. The cut index
     * has the cuts in the order of their first use. A recut on a timer of the
     * tune only writes its cut column. One on a timer outside the tune does
     * not write a column, as for a remap (SPEC.md 1.11, 3.3.5, 3.5; rules
     * 2(a), 2(i)).
     */
    @Test
    void aTuneThatCutsASourceWritesVersionEleven() {
        Columns cut = Schema.of(Version12.read(cut())).columns();
        assertEquals(Columns.MAPPED, cut.count(), "the cut columns at 30 to 33");
        assertEquals(Columns.CUTS | 1, cut.effects, "effect 0 and bit 6");
        assertEquals(List.of(new Cut(0, 15)), cut.cuts);
        assertEquals((byte) 0x81, cut.column[Columns.MAPPING][0], "row 0 selects cut 1");
        assertEquals(org.ymxr.Tune.CUT, org.ymxr.Tune.getWord(file(cut()), 4));
        Columns recut = Schema.of(Version12.read(recut(Timer.A))).columns();
        assertEquals(List.of(new Cut(16, 31)), recut.cuts);
        assertEquals(0, recut.column[Columns.MAPPING][0], "the whole table, as the kept cut");
        assertEquals((byte) 0x81, recut.column[Columns.MAPPING][1], "the recut, cut 1");
        assertEquals(0, recut.column[Columns.EFFECT + 1][1], "the recut's source column");
        assertArrayEquals(file(triangle(new Cut(0, 31), Version12.EMPTY)), file(recut(Timer.D)),
                "the file of the tune without the recut");
        // a recut outside the tune, with a cut that a start in the tune also
        // uses
        assertArrayEquals(file(cut()), file(triangle(new Cut(0, 15), row(Map.of(), Timer.D,
                new Recut(new Cut(0, 15))))), "the file of the tune without the recut on D");
    }

    /** A tune with mappings and cuts has thirty-eight columns: the mapping
     *  columns at 30 to 33, and then the cut columns (SPEC.md 3.3.5). */
    @Test
    void aTuneThatMapsAndCutsHasThirtyEightColumns() {
        Tune tune = built(List.of(row(Map.of(), Timer.A,
                under(new Cut(0, 15), Version12.mapping(volume(10)))), Version12.EMPTY), 0);
        Columns columns = Schema.of(Version12.read(tune)).columns();
        assertEquals(Columns.ALL, columns.count());
        assertEquals(Columns.MAPS | Columns.CUTS | 1, columns.effects);
        assertEquals((byte) 0x81, columns.column[Columns.MAPPING][0], "transformation 1");
        assertEquals((byte) 0x81, columns.column[Columns.CUT][0], "cut 1");
        assertEquals(Columns.CUT, Columns.cut(columns.effects, 0));
        assertEquals("effect 0 cut", org.ymxr.Tune.name(Columns.CUT));
        assertEquals("effect 0 cut", org.ymxr.Tune.name(Columns.MAPPING, Columns.CUTS));
    }

    /** The rows of rule 2(i): a start, a recut to the same cut, a recut to
     *  another, a start with the kept cut, a start with all rows, a stop, a
     *  recut of the stopped timer, and a recut in the repeat row. */
    static Tune keptCuts() {
        Cut low = new Cut(0, 15);
        Cut high = new Cut(16, 31);
        return built(List.of(
                row(Map.of(), Timer.A, under(low, Version12.NO_PARTS)),
                row(Map.of(), Timer.A, new Recut(low)),
                row(Map.of(), Timer.A, new Recut(high)),
                row(Map.of(), Timer.A, under(high, Version12.NO_PARTS)),
                row(Map.of(), Timer.A, under(new Cut(0, 31), Version12.NO_PARTS)),
                row(Map.of(), Timer.A, Version12.STOP),
                row(Map.of(), Timer.A, new Recut(new Cut(0, 31))),
                row(Map.of(), Timer.A, new Recut(high))), 7);
    }

    /**
     * Rule 2(i): a start writes the cut column if its value differs from the
     * kept cut, with 0 for all rows. A recut writes it if its cut differs
     * from the current one, also if the timer is stopped. A stop does not
     * write the column, and the current cut becomes the kept cut.
     */
    @Test
    void theCutColumnIsWrittenWhereItDiffersFromWhatThePlayerKeeps() {
        Cut low = new Cut(0, 15);
        Cut high = new Cut(16, 31);
        Columns columns = Schema.of(Version12.read(keptCuts())).columns();
        byte[] cut = columns.column[Columns.MAPPING];
        assertEquals(List.of(low, high, new Cut(0, 31)), columns.cuts, "first-use order");
        assertEquals(List.of(0x81, 0x00, 0x82, 0x00, 0x80, 0x00, 0x83, 0x82),
                IntStream.range(0, 8).mapToObj(r -> cut[r] & 0xFF).toList(),
                "the kept cut 1, the running cut 1, cut 2, the kept cut 2, the whole table,"
                        + " a stop, a recut of the idle timer, and the repeat row's open cut");
    }

    /** The writer must report an error if there are more cuts than the
     *  numbers in a cut column (SPEC.md 6.5). */
    static Tune manyCuts() {
        List<Row> rows = new ArrayList<>();
        rows.add(row(Map.of(), Timer.A, under(new Cut(0, 31), Version12.NO_PARTS)));
        for (int first = 0; first <= 31; first++) {
            for (int last = first; last <= 31 && rows.size() <= 128; last++) {
                rows.add(row(Map.of(), Timer.A, new Recut(new Cut(first, last))));
            }
        }
        return built(rows, 0);
    }

    @Test
    void moreThan127CutsIsAnError() {
        assertEquals("the tune cuts through 128 cuts, and a cut column numbers 127",
                assertThrows(IllegalArgumentException.class, () -> Schema.of(Version12.read(manyCuts())))
                        .getMessage());
    }

    /** A source of 65,537 rows on R8, which repeats the values 0 to 15 and
     *  has a marker. It starts with a cut of 65,536 rows, which is more than
     *  the counted handler can count (SPEC.md section 8). */
    static Tune longCut() {
        List<Integer> values = IntStream.range(0, Columns.MOST_COUNTED_ROWS + 2)
                .map(r -> r % 16).boxed().toList();
        Single tall = Version12.repeating("tall", values, 0);
        Start start = new Start(new OneConnection(Version12.setting(Register.R8), tall), STOPPED,
                false, Version12.NO_PARTS, new Cut(0, Columns.MOST_COUNTED_ROWS));
        return built(List.of(row(Map.of(), Timer.A, start), Version12.EMPTY), 0);
    }

    /** A source of 65,536 rows on R0. This register uses all bits of its
     *  byte, so a player must count the rows, and there are more than the
     *  counted handler can count (SPEC.md section 8). */
    static Tune longCounted() {
        List<Integer> values = IntStream.range(0, Columns.MOST_COUNTED_ROWS + 1)
                .map(r -> r & 0xFF).boxed().toList();
        Single tall = Version12.repeating("tall", values, 0);
        return built(List.of(row(Map.of(), Timer.A, start(Register.R0, tall, STOPPED, false)),
                Version12.EMPTY), 0);
    }

    @Test
    void aCutOrACountedSourceOfMoreThan65535RowsIsAnError() {
        assertEquals("the tune cuts rows 0 to 65535, 65536 rows, and a cut is 65535 rows at"
                        + " most",
                assertThrows(IllegalArgumentException.class, () -> Schema.of(Version12.read(longCut())))
                        .getMessage());
        assertEquals("the source tall fills its byte and has 65536 rows, and such a source is"
                        + " 65535 rows at most",
                assertThrows(IllegalArgumentException.class, () -> Schema.of(Version12.read(longCounted())))
                        .getMessage());
    }

    /** A source of {@code rows} rows on Timer A in three tunes: on setToneA,
     *  with two columns and a marker; on setEnvelope, with two columns that a
     *  player counts (SPEC.md 2.1.3); and on setVoiceA, with three columns
     *  and a marker. */
    static List<Tune> wide(int rows) {
        Timing stopped = new Timing(Chip.prescaler(4), 100, true, true);
        Version12.Pair pair = new Version12.Pair("tall", Version12.repeating(
                IntStream.range(0, rows).mapToObj(r -> new Version12.Two(r & 0xFF, r % 16))
                        .toList(), 0));
        Version12.Triple triple = new Version12.Triple("tall", Version12.repeating(
                IntStream.range(0, rows)
                        .mapToObj(r -> new Version12.Three(r & 0xFF, r % 16, r % 16))
                        .toList(), 0));
        List<Effect> starts = List.of(
                Version12.start(new Version12.TwoConnection(
                        new org.ymxs.YMXS.SetTone(org.ymxs.YMXS.Voice.A, false), pair), stopped, false,
                        Version12.NO_PARTS),
                Version12.start(new Version12.TwoConnection(
                        new org.ymxs.YMXS.SetEnvelope(), pair), stopped, false, Version12.NO_PARTS),
                Version12.start(new Version12.ThreeConnection(
                        new org.ymxs.YMXS.SetVoice(org.ymxs.YMXS.Voice.A, false), triple), stopped,
                        false, Version12.NO_PARTS));
        return starts.stream()
                .map(start -> built(List.of(row(Map.of(), Timer.A, start), Version12.EMPTY), 0))
                .toList();
    }

    @Test
    void aSourceOfSeveralColumnsOfMoreThan65534RowsIsAnError() {
        List<Integer> columns = List.of(2, 2, 3);
        List<Tune> tall = wide(Columns.MOST_WIDE_ROWS + 1);
        for (int k = 0; k < tall.size(); k++) {
            assertEquals("the source tall has " + columns.get(k) + " columns and 65535 rows,"
                    + " and such a source is 65534 rows at most", reported(tall.get(k)));
        }
        for (Tune tune : wide(Columns.MOST_WIDE_ROWS)) {
            assertDoesNotThrow(() -> Schema.of(Version12.read(tune)));
        }
    }

    /**
     * A mapping that only a remap outside the tune uses does not need version
     * 10 (SPEC.md 6, rule 2(a)).
     */
    @Test
    void aTransformationOnARemapOutsideTheTuneWritesVersionNine() {
        Single loud = Version12.repeating("square 12", List.of(12, 0), 0);
        Tune tune = built(List.of(row(Timer.A, start(Register.R8, loud, STOPPED, false),
                Timer.D, new Remap(Version12.mapping(volume(5)))), Version12.EMPTY), 0);
        Schema.Made made = Schema.of(Version12.read(tune));
        assertEquals(Columns.C, made.columns().count());
        assertEquals(List.of(), made.columns().transformations);
        assertEquals(1, made.columns().effects, "effect 0 alone, and bit 5 clear");
        assertEquals(org.ymxr.Tune.UNMAPPED, org.ymxr.Tune.getWord(file(tune), 4));
    }

    /**
     * The fade as version 10: four mapping columns, bit 5 of the effects, the
     * offset of the transformation index at 16, the source index at 20, and
     * the tables in the order of their first use in the YMXS tune (SPEC.md
     * 1.10, 3.3, 3.4).
     */
    @Test
    void theFadeWritesVersionTen() {
        Schema.Made made = Schema.of(Version12.read(fade()));
        assertEquals(Columns.MAPPED, made.columns().count());
        assertArrayEquals(new byte[] {(byte) 0x81, (byte) 0x82, (byte) 0x83, (byte) 0x84, 0},
                mapping(made, 0), "the start through V15, then a remap a row");
        for (int i = 1; i < 4; i++) {
            assertArrayEquals(new byte[5], mapping(made, i),
                    "effect " + i + " runs through the identity");
        }
        // a remap sets the mapping column, and leaves the source column unset
        for (int r = 1; r < 4; r++) {
            assertEquals(0, made.columns().column[Columns.EFFECT + 1][r], "row " + r);
        }
        byte[] file = file(fade());
        assertEquals(org.ymxr.Tune.VERSION, org.ymxr.Tune.getWord(file, 4));
        assertEquals(Columns.MAPS | 1, file[org.ymxr.Tune.EFFECTS_AT] & 0xFF);
        int index = org.ymxr.Tune.getLong(file, org.ymxr.Tune.TRANSFORMATIONS_AT);
        assertEquals(org.ymxr.Tune.align(org.ymxr.Tune.indexAt(org.ymxr.Tune.VERSION) + 4
                + "built".length() + 1), index, "the index after the source index at 20 and"
                + " the name");
        assertEquals(org.ymxr.Tune.indexAt(org.ymxr.Tune.VERSION) + 4,
                org.ymxr.Tune.getWord(file, org.ymxr.Tune.NAME_AT), "one source at 20");
        TuneFile read = TuneFile.read(file);
        assertEquals(Columns.MAPPED, read.table().columns());
        assertEquals(4, read.transformations().size());
        int n = 0;
        for (int most : new int[] {15, 10, 5, 0}) {
            byte[] entries = new byte[16];
            for (int k = 0; k < 16; k++) {
                entries[k] = (byte) (k * most / 15);
            }
            assertArrayEquals(entries, read.transformations().get(n++), "V" + most);
        }
    }

    /**
     * In the record, each remap of the fade has the number of the last part
     * of its mapping, as in YMXS (SPEC.md 7.4).
     */
    @Test
    void theRecordOfARemapRowIsTheNumberOfItsLastPart() {
        Tune fade = fade();
        List<Transformation> list = Version12.transformations(fade);
        String[] lines = new String(Trace.record(file(fade), -1),
                java.nio.charset.StandardCharsets.US_ASCII).split("\n");
        java.util.regex.Pattern kept = java.util.regex.Pattern.compile(
                "\"0\":\\{[^}]*\"mapping\":(\\d+)\\}");
        int read = 0;
        for (int r = 0; r < Version12.rows(fade).size(); r++) {
            if (!(Version12.rows(fade).get(r).effects().get(Timer.A) instanceof Remap remap)) {
                continue;
            }
            java.util.regex.Matcher m = kept.matcher(lines[r + 1]);
            assertTrue(m.find(), lines[r + 1]);
            List<Version12.Part> parts = remap.mapping().parts();
            assertEquals(Version12.number(list, parts.get(parts.size() - 1)),
                    Integer.parseInt(m.group(1)), "row " + r);
            read++;
        }
        assertEquals(3, read, "the three remaps of the fade");
    }

    /**
     * A start with the kept mapping leaves the column unset, and one with
     * another mapping writes it (SPEC.md 6, rule 2(g)).
     */
    @Test
    void aStartThatKeepsTheMappingLeavesTheColumnUnset() {
        Single loud = Version12.repeating("square 12", List.of(12, 0), 0);
        Single soft = Version12.repeating("square 6", List.of(6, 0), 0);
        Mapping v10 = Version12.mapping(volume(10));
        Timing kept = new Timing(Chip.prescaler(4), 100, false, false);
        Tune tune = built(List.of(
                row(Map.of(), Timer.A, start(Register.R8, loud, STOPPED, false, v10)),
                row(Map.of(), Timer.A, start(Register.R8, soft, kept, false, v10)),
                new Row(Map.of(), Map.of(Timer.A, Version12.STOP), Set.of(), Map.of()),
                row(Map.of(), Timer.A, start(Register.R8, loud, STOPPED, false, v10)),
                row(Map.of(), Timer.A, start(Register.R8, soft, kept, false)),
                Version12.EMPTY), 5);
        assertArrayEquals(new byte[] {(byte) 0x81, 0, 0, 0, (byte) 0x80, 0},
                mapping(Schema.of(Version12.read(tune)), 0));
    }

    /**
     * A remap writes its mapping and leaves the source column unset, except
     * if the mapping is already the current one. On a stopped timer of the
     * tune, the next start uses the mapping that was written (SPEC.md 6, rule
     * 2(g)).
     */
    @Test
    void aRemapSetsTheMappingColumnWithTheSourceColumnUnset() {
        Single loud = Version12.repeating("square 12", List.of(12, 0), 0);
        Transformation v10 = volume(10);
        Tune tune = built(List.of(
                row(Map.of(), Timer.A, new Remap(Version12.mapping(v10))),
                row(Map.of(), Timer.A, start(Register.R8, loud, STOPPED, false,
                        Version12.mapping(v10))),
                row(Map.of(), Timer.A, new Remap(Version12.mapping(v10))),
                row(Map.of(), Timer.A, new Remap(Version12.mapping(volume(5)))),
                row(Map.of(), Timer.A, new Remap(Version12.NO_PARTS)),
                Version12.EMPTY), 5);
        Schema.Made made = Schema.of(Version12.read(tune));
        assertArrayEquals(new byte[] {(byte) 0x81, 0, 0, (byte) 0x82, (byte) 0x80, 0},
                mapping(made, 0), "the idle timer's remap, kept by the start; a remap"
                + " through the running mapping left out");
        int source = Columns.EFFECT + 1;
        assertEquals(0, made.columns().column[source][0], "the remap on the idle timer");
        assertEquals((byte) 0x81, made.columns().column[source][1], "the start");
        assertEquals(0, made.columns().column[source][3], "a remap");
    }

    /**
     * After a deferred start with another mapping, the current mapping
     * depends on whether the start has happened. A remap must therefore be
     * written even if it is the same as the kept mapping. The switch does not
     * change the kept mapping, so a later start can use that of the remap
     * (SPEC.md 1.10.3).
     */
    @Test
    void aRemapEqualToTheKeptMappingAfterADeferredStartIsWritten() {
        Single loop = Version12.repeating("loop", List.of(15, 12, 9, 6), 0);
        Single fall = Version12.once("fall", List.of(15, 10, 5, 0));
        Transformation one = volume(10);
        Transformation two = volume(5);
        Timing defer = new Timing(Chip.prescaler(4), 100, false, true);
        Timing kept = new Timing(Chip.prescaler(4), 100, false, false);
        Tune tune = built(List.of(
                row(Map.of(), Timer.A, start(Register.R8, loop, STOPPED, false,
                        Version12.mapping(one))),
                row(Map.of(), Timer.A, start(Register.R8, fall, defer, true, Version12.mapping(two))),
                row(Map.of(), Timer.A, new Remap(Version12.mapping(two))),
                row(Map.of(), Timer.A, start(Register.R8, loop, defer, true, Version12.mapping(one))),
                row(Map.of(), Timer.A, new Remap(Version12.mapping(two))),
                row(Map.of(), Timer.A, start(Register.R8, loop, kept, false,
                        Version12.mapping(two))),
                row(Map.of(), Timer.A, new Remap(Version12.mapping(two))),
                Version12.EMPTY), 7);
        assertArrayEquals(new byte[] {(byte) 0x81, (byte) 0x82, (byte) 0x82, (byte) 0x81,
                (byte) 0x82, 0, 0, 0}, mapping(Schema.of(Version12.read(tune)), 0));
    }

    /**
     * The mappings are still set when the tune repeats. The first start or
     * remap of an effect after the repeat row must therefore write its
     * mapping, if the effect uses tables (SPEC.md 6, rule 2(g)).
     */
    @Test
    void theRepeatRowWritesTheMappingColumn() {
        Single loud = Version12.repeating("square 12", List.of(12, 0), 0);
        Mapping v10 = Version12.mapping(volume(10));
        Tune tune = built(List.of(
                row(Map.of(), Timer.A, start(Register.R8, loud, STOPPED, false, v10)),
                row(Map.of(), Timer.A, start(Register.R8, loud, STOPPED, false, v10)),
                row(Map.of(), Timer.A, new Remap(Version12.mapping(volume(5)))),
                Version12.EMPTY), 1);
        assertArrayEquals(new byte[] {(byte) 0x81, (byte) 0x81, (byte) 0x82, 0},
                mapping(Schema.of(Version12.read(tune)), 0));
    }

    /**
     * A tune of version 10 that repeats. Effect 0 changes its volume table,
     * and effect 1 uses the identity before and after the repeat row.
     */
    static Tune identityBeside() {
        Single loud = Version12.repeating("square 12", List.of(12, 0), 0);
        Single soft = Version12.repeating("square 6", List.of(6, 0), 0);
        Timing kept = new Timing(Chip.prescaler(4), 100, false, false);
        return built(List.of(
                row(Timer.A, start(Register.R8, loud, STOPPED, false, Version12.mapping(volume(10))),
                        Timer.D, start(Register.R9, soft, STOPPED, false)),
                row(Timer.A, new Remap(Version12.mapping(volume(5))), Timer.D,
                        new Remap(Version12.NO_PARTS)),
                row(Timer.A, start(Register.R8, loud, STOPPED, false, Version12.mapping(volume(10))),
                        Timer.D, start(Register.R9, loud, kept, false)),
                row(Map.of(), Timer.D, new Remap(Version12.mapping(Version12.IDENTITY))),
                row(Map.of(), Timer.D, start(Register.R9, soft, kept, true)),
                row(Map.of(), Timer.D, new Remap(Version12.NO_PARTS)),
                row(Map.of(), Timer.D, start(Register.R9, soft, STOPPED, false,
                        Version12.mapping(Version12.IDENTITY)))), 2);
    }

    /**
     * An effect that only uses the identity does not write a mapping, also if
     * another effect of the tune uses tables. Its mapping column is a
     * constant 0 (SPEC.md 6, rule 2(g)).
     */
    @Test
    void anEffectThroughTheIdentityKeepsAConstantColumn() {
        Tune tune = identityBeside();
        Schema.Made made = Schema.of(Version12.read(tune));
        assertEquals(Columns.MAPPED, made.columns().count(), "effect 0 maps, version 10");
        assertArrayEquals(new byte[7], mapping(made, 1), "effect 1's column is 0");
        assertEquals((byte) 0x81, mapping(made, 0)[2], "effect 0's start at the repeat row");
        byte[] file = file(tune);
        org.dtx.Table table = TuneFile.read(file).table();
        byte[] column = table.column(Columns.MAPPING + 1);
        assertArrayEquals(new byte[column.length], column, "read back as 0 in every row");
    }

    /** A square that starts, and then a remap in each row, through each of
     *  {@code count} transformations. */
    static Tune remappedThrough(int count) {
        Single loud = Version12.repeating("square 12", List.of(12, 0), 0);
        List<Row> rows = new ArrayList<>();
        rows.add(row(Map.of(), Timer.A, start(Register.R8, loud, STOPPED, false)));
        for (int n = 0; n < count; n++) {
            rows.add(row(Map.of(), Timer.A, new Remap(Version12.mapping(divided("t" + n, 16, 1)))));
        }
        return built(rows, 0);
    }

    /** More than 127 transformations, which is the highest number in a
     *  mapping column (SPEC.md 6.5). */
    @Test
    void moreTransformationsThanTheMappingColumnNumbersIsAnError() {
        assertEquals("the tune maps through 128 transformations, and a mapping column"
                + " numbers 127", reported(remappedThrough(128)));
        assertEquals(127, Schema.of(Version12.read(remappedThrough(127))).columns().transformations.size());
    }

    /**
     * A square that starts, then a remap of Timer D, which is not in the
     * tune, through each of {@code count} transformations, and at the end, if
     * {@code last} is set, a remap of the square through one more.
     */
    static Tune outsideThrough(int count, boolean last) {
        Single loud = Version12.repeating("square 12", List.of(12, 0), 0);
        List<Row> rows = new ArrayList<>();
        rows.add(row(Map.of(), Timer.A, start(Register.R8, loud, STOPPED, false)));
        for (int n = 0; n < count; n++) {
            rows.add(row(Map.of(), Timer.D, new Remap(Version12.mapping(divided("t" + n, 16, 1)))));
        }
        if (last) {
            rows.add(row(Map.of(), Timer.A, new Remap(Version12.mapping(divided("last", 16, 1)))));
        }
        return built(rows, 0);
    }

    /**
     * A remap outside the tune is left out, and does not need version 10. In
     * version 12, a remap of a timer that no row starts has no effect (YMXS,
     * json.md 6.8), so its transformations are not used. Only the
     * transformations that are used get a number (SPEC.md 3.3.5, 6.5; rule
     * 2(a)).
     */
    @Test
    void transformationsOutsideTheTuneAreLeftOut() {
        Schema.Made made = Schema.of(Version12.read(outsideThrough(128, false)));
        assertEquals(Columns.C, made.columns().count());
        assertEquals(List.of(), made.columns().transformations);
        assertEquals(org.ymxr.Tune.UNMAPPED,
                org.ymxr.Tune.getWord(file(outsideThrough(128, false)), 4));
        List<Row> without = new ArrayList<>(Version12.rows(outsideThrough(0, false)));
        for (int n = 0; n < 128; n++) {
            without.add(Version12.EMPTY);
        }
        assertArrayEquals(file(built(without, 0)), file(outsideThrough(128, false)),
                "the file of the tune without the remaps");
        Schema.Made last = Schema.of(Version12.read(outsideThrough(127, true)));
        assertEquals(1, last.columns().transformations.size(), "the transformation of Timer A");
        assertEquals((byte) 0x81, mapping(last, 0)[128],
                "the remap on Timer A selects transformation 1");
    }

    /** The chord on `setVoiceB` in transformations.json of the YMXS kit. */
    private static Version12.ThreeConnection chord() {
        Version12.Triple chord = new Version12.Triple("chord", Version12.repeating(
                List.of(new Version12.Three(28, 1, 15),
                        new Version12.Three(214, 0, 12)), 0));
        return new Version12.ThreeConnection(
                new org.ymxs.YMXS.SetVoice(org.ymxs.YMXS.Voice.B, false), chord);
    }

    /**
     * The tune with transformations of YMXS: the volume of a square on Timer
     * A, the volume of a chord on Timer B, and then a remap of all values of
     * the chord, which is not supported. The repeat row stops both timers.
     */
    static Tune chordRemapped() {
        Single loud = Version12.repeating("square 15", List.of(15, 0), 0);
        Mapping all = Version12.mapping(divided("half", 256, 2), divided("half", 16, 2),
                divided("ramp", 16, 1));
        return built(List.of(
                row(Map.of(), Timer.A, start(Register.R8, loud, STOPPED, false,
                        Version12.mapping(volume(15)))),
                row(Map.of(), Timer.B, Version12.start(chord(), STOPPED, false,
                        Version12.mapping(Version12.IDENTITY, Version12.IDENTITY, volume(10)))),
                row(Map.of(), Timer.B, new Remap(all)),
                row(Timer.A, Version12.STOP, Timer.B, Version12.STOP)), 3);
    }

    /**
     * A mapping of a value before the last one of its target is an error, in
     * a start and in a remap. The message must have the row of the original
     * structure. The tune of YMXS has such a remap, with three parts for
     * setVoiceB (SPEC.md 1.10.1, 6.5).
     */
    @Test
    void aMappingOfAValueOtherThanTheLastIsAnError() {
        assertEquals("row 2: the mapping maps value 0 of setVoiceB, and a mapping column maps"
                + " its value 2 alone", reported(chordRemapped()));
        Tune started = built(List.of(row(Map.of(), Timer.B, Version12.start(chord(), STOPPED, false,
                Version12.mapping(Version12.IDENTITY, divided("half", 16, 2), volume(10))))), 0);
        assertEquals("row 0: the mapping maps value 1 of setVoiceB, and a mapping column maps"
                + " its value 2 alone", reported(started));
        // only the volume has a mapping
        Tune fine = built(List.of(row(Map.of(), Timer.B, Version12.start(chord(), STOPPED, false,
                Version12.mapping(Version12.IDENTITY, Version12.IDENTITY, volume(10))))), 0);
        assertArrayEquals(new byte[] {(byte) 0x81}, mapping(Schema.of(Version12.read(fine)), 2));
    }

    /** The row in a message is that of the structure, before the padding
     *  (SPEC.md 6.5). */
    @Test
    void theRowOfAnErrorIsTheRowOfTheStructure() {
        Padding.Padded padded = Padding.toUnit(Version12.read(wrongAfterPadding()), 2, new Report());
        assertTrue(org.ymxs.Tunes.rows(padded.tune()).size() > 5, "the tune is padded to the unit");
        assertEquals("row 3: the mapping maps value 0 of setNoiseA, and a mapping column maps"
                + " its value 1 alone", String.valueOf(assertThrows(
                IllegalArgumentException.class, () -> Schema.of(padded)).getMessage()));
    }

    /** {@link #mappedAfterPadding} with a start on `setNoiseA` at row 3, with
     *  a transformation for the noise period, its first value. */
    static Tune wrongAfterPadding() {
        Version12.Pair hiss = new Version12.Pair("hiss", Version12.repeating(
                List.of(new Version12.Two(31, 12), new Version12.Two(1, 0)), 0));
        Single loud = Version12.repeating("square 12", List.of(12, 0), 0);
        List<Row> rows = new ArrayList<>();
        rows.add(row(Map.of(), Timer.A, start(Register.R8, loud, STOPPED, false)));
        rows.add(Version12.EMPTY);
        rows.add(Version12.EMPTY);
        rows.add(row(Map.of(), Timer.A, Version12.start(new Version12.TwoConnection(
                new org.ymxs.YMXS.SetNoise(org.ymxs.YMXS.Voice.A), hiss), STOPPED, false,
                Version12.mapping(divided("half", 32, 2), Version12.IDENTITY))));
        rows.add(new Row(Map.of(), Map.of(Timer.A, Version12.STOP), Set.of(), Map.of()));
        return built(rows, 1);
    }

    /**
     * A sample on setR10 with keys of a whole byte, and a table of 256
     * entries with entry k = floor(k / 16). This replaces the table in the
     * tune of YMXS.
     */
    static Tune sampled() {
        Single sample = Version12.repeating("sample", List.of(128, 200, 255, 200, 128, 56, 0, 56),
                0);
        return built(List.of(row(Map.of(), Timer.C, start(Register.R10, sample,
                new Timing(Chip.prescaler(4), 192, true, true), false,
                Version12.mapping(divided("8 bits to 4", 256, 16))))), 0);
    }

    /** A source on `setR7` with a transformation and a key of 64. */
    static Tune wideMixer() {
        Single wide = Version12.repeating("wide", List.of(63, 64), 0);
        return built(List.of(row(Map.of(), Timer.A, start(Register.R7, wide, STOPPED, false,
                Version12.mapping(divided("wide", 128, 2))))), 0);
    }

    /**
     * A source of one column on setR10 with high keys must be a counted
     * source, with bit 31 set in the index. If it also runs with the
     * identity, its values must fit the register. A source on setToneA has
     * several columns and keeps its marker, so its keys must be below 128
     * (SPEC.md 3.1.6, 6.5).
     */
    @Test
    void aKeyOf128OrMoreOnSetR10ThroughATransformationIsCounted() {
        Single sample = Version12.repeating("sample", List.of(128, 200, 255, 200, 128, 56, 0, 56),
                0);
        Timing timing = new Timing(Chip.prescaler(4), 192, true, true);
        Mapping four = Version12.mapping(divided("8 bits to 4", 256, 16));
        TuneFile read = TuneFile.read(file(sampled()));
        assertEquals(org.ymxr.Tune.VERSION, read.version());
        assertTrue(read.counted().get(0), "bit 31 of the index entry");
        assertArrayEquals(new byte[] {(byte) 128, (byte) 200, (byte) 255, (byte) 200,
                (byte) 128, 56, 0, 56}, read.sources().get(0).column(0), "the keys, no marker");
        // with keys below 128 the source keeps its marker
        Single low = Version12.repeating("low", List.of(100, 50), 0);
        TuneFile marked = TuneFile.read(file(built(List.of(row(Map.of(), Timer.C,
                start(Register.R10, low, timing, false, four))), 0)));
        assertEquals(List.of(false), marked.counted());
        assertEquals((byte) (0x80 | 50), marked.sources().get(0).column(0)[1], "the marker");
        // a start of this source with the identity is an error in the
        // structure, which the check of YMXS reports before the writer reads
        // it
        Tune both = built(List.of(row(Map.of(), Timer.C, start(Register.R10, sample, timing,
                false, four)), row(Map.of(), Timer.A, start(Register.R10, sample, timing,
                false))), 0);
        assertFalse(org.ymxs.Check.of(Version12.read(both)).isEmpty(), "the value 128 through the identity");
        Version12.Pair tone = new Version12.Pair("tone", Version12.repeating(
                List.of(new Version12.Two(0, 200), new Version12.Two(0, 1)), 0));
        Tune toned = built(List.of(row(Map.of(), Timer.A, Version12.start(
                new Version12.TwoConnection(new org.ymxs.YMXS.SetTone(
                        org.ymxs.YMXS.Voice.A, false), tone), timing, false,
                Version12.mapping(Version12.IDENTITY, divided("high", 256, 16))))), 0);
        assertEquals("the source tone has the value 200 in row 0 of column 1, and bit 7 of"
                + " the marker's column is the marker", reported(toned));
    }

    /**
     * A key k on setR7 is stored as k + 192, so that both bits of the ports
     * are set. A key above 63 is an error (SPEC.md 6, rule 2(f)).
     */
    /**
     * A source that is used on setR7 with Timer A and on setR0 with Timer B,
     * in either order. The start on setR7 can have a mapping.
     */
    static Tune mixerAndTone(boolean mixerFirst, boolean mapped) {
        Single gate = Version12.repeating("gate", List.of(56, 57), 0);
        Start mixer = start(Register.R7, gate, STOPPED, false,
                mapped ? Version12.mapping(divided("gated", 64, 1)) : Version12.NO_PARTS);
        Start tone = start(Register.R0, gate, STOPPED, false);
        return built(List.of(row(Map.of(), Timer.A, mixerFirst ? mixer : tone),
                row(Map.of(), Timer.B, mixerFirst ? tone : mixer)), 0);
    }

    /**
     * A source cannot be used on both setR7 and setR0, because the bits of
     * the ports would be part of the value on R0. This is an error with and
     * without a mapping (SPEC.md 6, rule 2(f)).
     */
    @Test
    void aSourceOnTheMixerAndOnAnotherTargetIsAnError() {
        String line = "the source gate runs on setR7 and on setR0, and every row of a source"
                + " on setR7 has bits 7 and 6 set (SPEC.md rule 2(f))";
        for (boolean mixerFirst : new boolean[] {true, false}) {
            for (boolean mapped : new boolean[] {true, false}) {
                Tune tune = mixerAndTone(mixerFirst, mapped);
                assertEquals(List.of(), org.ymxs.Check.of(Version12.read(tune)), "a structure YMXS passes");
                assertEquals(line, reported(tune), "setR7 first " + mixerFirst
                        + ", through a transformation " + mapped);
            }
        }
    }

    /** A source of one column on these registers, with Timer A and Timer B. */
    private static Tune shared(Register first, Register second) {
        Single ramp = Version12.repeating("ramp", List.of(0, 5, 10, 15), 0);
        return built(List.of(row(Map.of(), Timer.A, start(first, ramp, STOPPED, false)),
                row(Map.of(), Timer.B, start(second, ramp, STOPPED, false))), 0);
    }

    /**
     * The marker of a source of one column is in column 0 for each target. If
     * one of its targets needs all eight bits, the source is counted for all
     * of them (SPEC.md 3.1.6, rule 2(d)). setR7 cannot be one of two targets
     * (rule 2(f)).
     */
    @Test
    void aSourceOfOneColumnForTwoRegistersIsCounted() {
        for (Register[] pair : new Register[][] {{Register.R0, Register.R8},
                {Register.R8, Register.R0}, {Register.R11, Register.R6},
                {Register.R2, Register.R13}}) {
            assertTrue(TuneFile.read(file(shared(pair[0], pair[1]))).counted().get(0),
                    "a source on " + pair[0] + " and " + pair[1]);
        }
        assertFalse(TuneFile.read(file(shared(Register.R8, Register.R6))).counted().get(0),
                "a source on R8 and R6 is marked");
        String line = "the source ramp runs on setR7 and on setR8, and every row of a source"
                + " on setR7 has bits 7 and 6 set (SPEC.md rule 2(f))";
        assertEquals(line, reported(shared(Register.R7, Register.R8)));
        assertEquals(line, reported(shared(Register.R8, Register.R7)));
    }

    @Test
    void aSourceOnTheMixerThroughATransformationKeepsThePortDirections() {
        Single gate = Version12.repeating("gate", List.of(56, 57), 0);
        Mapping gated = Version12.mapping(divided("gated", 64, 1));
        TuneFile read = TuneFile.read(file(built(List.of(row(Map.of(), Timer.A,
                start(Register.R7, gate, STOPPED, false, gated))), 0)));
        assertEquals(org.ymxr.Tune.VERSION, read.version());
        assertTrue(read.counted().get(0), "a source on setR7 is counted");
        assertArrayEquals(new byte[] {(byte) (56 + 192), (byte) (57 + 192)},
                read.sources().get(0).column(0), "key k is k + 192");
        assertEquals("the source wide has the key 64 in row 1 on setR7, and a key on setR7 is"
                + " 0 to 63", reported(wideMixer()));
    }

    /**
     * A mapping with only identity parts and an empty mapping must result in
     * the same columns for a start (YMXS, SPEC.md 3.6.3).
     */
    @Test
    void aStartThroughTheIdentityInEveryPartWritesTheSameColumns() {
        Single loud = Version12.repeating("square 12", List.of(12, 0), 0);
        Timing timing = new Timing(Chip.prescaler(4), 100, true, true);
        Tune none = built(List.of(row(Map.of(), Timer.A,
                start(Register.R8, loud, timing, false))), 0);
        Tune every = built(List.of(row(Map.of(), Timer.A,
                start(Register.R8, loud, timing, false, Version12.mapping(Version12.IDENTITY)))), 0);
        assertArrayEquals(Schema.of(Version12.read(none)).columns().column, Schema.of(Version12.read(every)).columns().column);
    }

    /**
     * Bit 5 of a start is placeReset of the structure (SPEC.md 1.8.4, rule
     * 3). Without it, the source continues at the place of the one before,
     * modulo its number of rows, also on another target or with another
     * number of rows. The writer must set the bit exactly where the structure
     * does. Before the first frame each place is row 0 (YMXS, SPEC.md 3.4.2),
     * so the check of YMXS does not report these starts.
     */
    @Test
    void aStartWritesBit5AsItsPlaceReset() {
        Tune tune = outsideRule3a();
        byte[][] column = Schema.of(Version12.read(tune)).columns().column;
        int a = Columns.EFFECT + 2;
        int d = Columns.EFFECT + 4 + 2;
        assertEquals(Columns.PLACE_RESET, column[a][0] & Columns.PLACE_RESET,
                "row 0 sets placeReset on Timer A");
        assertEquals(0, column[d][0] & Columns.PLACE_RESET,
                "row 0 clears it on Timer D, which has run none");
        for (int[] at : new int[][] {{a, 1}, {a, 2}, {a, 3}, {d, 4}}) {
            assertEquals(0, column[at[0]][at[1]] & Columns.PLACE_RESET,
                    "row " + at[1] + " leaves the place at its number modulo R");
        }
        assertEquals(List.of(), org.ymxs.Check.writing(Version12.read(tune)).stream()
                .filter(line -> line.contains("place")).toList());
    }

    /**
     * A deferred start sets bit 3 of the control column (SPEC.md 4.8), and
     * bit 4 of the effects. The next row that sets a rate of this effect must
     * write both columns, because the timer has the rate from before the
     * start until the tick in which the start happens.
     */
    @Test
    void aDeferredStartSetsBit3AndTheEffectsUsedBit4() {
        Schema.Made made = Schema.of(Version12.read(deferred()));
        byte[][] column = made.columns().column;
        int control = Columns.EFFECT + 2;
        int count = Columns.EFFECT + 3;
        assertEquals(0, column[control][0] & Columns.DEFERRED, "row 0 starts at once");
        assertEquals(0x80 | Columns.DEFERRED, column[control][1] & (0x80 | Columns.DEFERRED),
                "row 1 sets the control column with bit 3");
        assertEquals(0x80, column[control][2] & 0x80, "row 2 sets the select of a timer"
                + " whose rate the switch writes");
        assertEquals(100, column[count][2] & 0xFF, "and the count");
        assertEquals(Columns.DEFERS | 1, made.columns().effects,
                "effect 0 runs, and a row defers a start");
    }

    @Test
    void aStartOnATimerAtTheRateItCountsSetsNoRateColumn() {
        Version12.Single loud = Version12.repeating("square 12", List.of(12, 0), 0);
        Version12.Single soft = Version12.repeating("square 6", List.of(6, 0), 0);
        List<Row> rows = new ArrayList<>();
        rows.add(row(Map.of(), Timer.A, start(Register.R8, loud, new Timing(
                Chip.prescaler(4), 100, true, true), false)));
        // another source on the running timer, with the same rate
        rows.add(row(Map.of(), Timer.A, start(Register.R8, soft, new Timing(
                Chip.prescaler(4), 100, false, false), false)));
        // the same, with another count
        rows.add(row(Map.of(), Timer.A, start(Register.R8, loud, new Timing(
                Chip.prescaler(4), 90, false, false), false)));
        // the timer stops, and then starts again with its last rate
        rows.add(new Row(Map.of(), Map.of(Timer.A, Version12.STOP), Set.of(), Map.of()));
        rows.add(row(Map.of(), Timer.A, start(Register.R8, loud, new Timing(
                Chip.prescaler(4), 90, false, false), false)));
        byte[][] column = Schema.of(Version12.read(built(rows, 0))).columns().column;
        int source = Columns.EFFECT + 1;
        int control = Columns.EFFECT + 2;
        int count = Columns.EFFECT + 3;
        assertEquals(0, column[control][1] & 0xFF, "row 1 sets no control column");
        assertEquals(0, column[count][1] & 0xFF, "and no count");
        assertEquals(0x82, column[source][1] & 0xFF, "the source alone");
        assertEquals(0x80 | 1, column[control][2] & 0xFF, "a count that moved writes both");
        assertEquals(90, column[count][2] & 0xFF, "and the count");
        assertEquals(0x80, column[source][3] & 0xFF, "the stop");
        assertEquals(0x80 | 1, column[control][4] & 0xFF,
                "a stopped timer starts on the select the row writes (SPEC.md 1.8)");
        assertEquals(90, column[count][4] & 0xFF, "and its count");
    }

    private static final Single LOUD = Version12.repeating("square 12", List.of(12, 0), 0);
    private static final Single SOFT = Version12.repeating("square 6", List.of(6, 0), 0);

    /** A rate with this divisor and count, without resets. */
    private static Timing rate(int by, int count) {
        return new Timing(Chip.prescaler(by), count, false, false);
    }

    /** Three rows that repeat to row 1: a start with divisor 4 and count 100,
     *  a retune to the same rate, and a retune to {@code by} and
     *  {@code count}, which is the rate after the last row. */
    private static Tune retunedAtTheRepeatRow(int by, int count) {
        return built(List.of(
                row(Map.of(), Timer.A, start(Register.R8, LOUD, STOPPED, false)),
                row(Map.of(), Timer.A, new Retune(rate(4, 100))),
                row(Map.of(), Timer.A, new Retune(rate(by, count)))), 1);
    }

    /** The tune with the defect. The repeat row has a retune to a count of
     *  100, which the timer already has in the first pass. The last row
     *  changes the count to 90, so the timer has 90 when the second pass
     *  reaches the repeat row. */
    static Tune repeatCount() {
        return retunedAtTheRepeatRow(4, 90);
    }

    /** The same with the select: the last row changes the divisor to 10, with
     *  a count of 100. */
    static Tune repeatSelect() {
        return retunedAtTheRepeatRow(10, 100);
    }

    /** The repeat row has a start with the rate that the timer has in the
     *  first pass, without resets. The last row is a stop, so the timer is
     *  stopped when the second pass reaches the repeat row. */
    static Tune repeatCounting() {
        return built(List.of(
                row(Map.of(), Timer.A, start(Register.R8, LOUD, STOPPED, false)),
                row(Map.of(), Timer.A, start(Register.R8, SOFT, rate(4, 100), false)),
                new Row(Map.of(), Map.of(Timer.A, Version12.STOP), Set.of(), Map.of())), 1);
    }

    /** The same start in the repeat row, and in the last row a deferred start
     *  with a count of 90. It waits for a source of eight rows, also while
     *  the tune repeats, and the rate is not known until the tick in which it
     *  happens. */
    static Tune repeatPending() {
        Single eight = Version12.repeating("eight", List.of(9, 8, 7, 6, 5, 4, 3, 2), 0);
        return built(List.of(
                row(Map.of(), Timer.A, start(Register.R8, LOUD, STOPPED, false)),
                row(Map.of(), Timer.A, start(Register.R8, eight, rate(4, 100), false)),
                row(Map.of(), Timer.A, start(Register.R8, SOFT, rate(4, 90), true))), 1);
    }

    /** A retune to a count of 100 in the repeat row, one to 90, and in the
     *  last row a deferred start with 100. The record has 100 when the tune
     *  repeats, but the timer runs with 90 until the tick in which the start
     *  happens. */
    static Tune repeatDeferred() {
        return built(List.of(
                row(Map.of(), Timer.A, start(Register.R8, LOUD, STOPPED, false)),
                row(Map.of(), Timer.A, new Retune(rate(4, 100))),
                row(Map.of(), Timer.A, new Retune(rate(4, 90))),
                row(Map.of(), Timer.A, start(Register.R8, SOFT, rate(4, 100), true))), 1);
    }

    /** A retune and a start in the repeat row with the rate of the first
     *  pass, without resets. The last row leaves both timers at that rate,
     *  each with a source that repeats. The second pass therefore reaches the
     *  repeat row in the same state as the first. */
    static Tune repeatAgrees() {
        return built(List.of(
                row(Timer.A, start(Register.R8, LOUD, STOPPED, false),
                        Timer.D, start(Register.R9, SOFT,
                                new Timing(Chip.prescaler(4), 60, true, true), false)),
                row(Timer.A, new Retune(rate(4, 100)),
                        Timer.D, start(Register.R9, LOUD, rate(4, 60), false)),
                row(Timer.A, new Retune(rate(10, 90)),
                        Timer.D, start(Register.R9, SOFT, rate(4, 100), false)),
                row(Timer.A, new Retune(rate(4, 100)),
                        Timer.D, start(Register.R9, LOUD, rate(4, 60), false))), 1);
    }

    /**
     * Compares the record of {@code tune}, over the first pass and one pass
     * of the loop (SPEC.md 7.4), with the rates in its rows, and its table
     * with rules 4(b) and 4(d):
     *
     * <ul>
     * <li>In the frame of each start and retune, the kept select and count of
     *     the effect are those of the operation (YMXS, SPEC.md 7.4).
     * <li>A start may only leave the control column unset if the start before
     *     it has a source that repeats, does not have bit 3 set, and is not
     *     followed by a stop.
     * <li>The first start or retune after a deferred start sets both columns
     *     of the rate.
     * </ul>
     *
     * <p>It returns the number of starts and retunes in the repeat row when
     * it is read for the second time.
     */
    private static int assertTheRatesOfTheStructure(Tune tune) {
        Padding.Padded padded = Padding.toUnit(Version12.read(tune), YmToYmxr.UNIT, new Report());
        byte[] file = file(tune);
        String[] lines = new String(Trace.record(file, -1),
                java.nio.charset.StandardCharsets.US_ASCII).split("\n");
        org.dtx.Table table = TuneFile.read(file).table();
        List<Version12.Source> sources = Version12.sources(tune);
        java.util.regex.Pattern entry = java.util.regex.Pattern.compile(
                "\"(\\d)\":\\{\"target\":\\d+,\"source\":\\d+,\"select\":(\\d+),\"count\":(\\d+)");
        int rows = padded.frames().length;
        int repeat = padded.tune().table().repeat().orElseThrow();
        int[] select = new int[4];
        int[] count = new int[4];
        boolean[] counting = new boolean[4];
        boolean[] deferred = new boolean[4];
        int again = 0;
        for (int k = 0; k + 1 < lines.length; k++) {
            int t = k < rows ? k : repeat + (k - rows) % (rows - repeat);
            java.util.regex.Matcher m = entry.matcher(lines[k + 1]);
            while (m.find()) {
                int i = Integer.parseInt(m.group(1));
                select[i] = Integer.parseInt(m.group(2));
                count[i] = Integer.parseInt(m.group(3));
            }
            for (int i = 0; i < 4; i++) {
                int source = table.column(Columns.EFFECT + 4 * i + 1)[t] & 0xFF;
                int control = table.column(Columns.EFFECT + 4 * i + 2)[t] & 0xFF;
                if (source == 0x80) {
                    counting[i] = false;
                } else if (source > 0x80) {
                    boolean repeats = Version12.rows(sources.get(source - 0x81)).repeat()
                            .isPresent();
                    if ((control & 0x80) == 0) {
                        assertTrue(counting[i], "frame " + k + ": effect " + i + " starts with"
                                + " the control column unset on a stopped timer");
                    }
                    counting[i] = (control & 0x80) == 0 ? counting[i] && repeats
                            : (control & Columns.DEFERRED) == 0 && repeats;
                }
            }
            int s = padded.frames()[t];
            if (s < 0) {
                continue;
            }
            for (Map.Entry<Timer, Effect> one : Version12.effects(Version12.rows(tune).get(s))
                    .entrySet()) {
                Timing timing = one.getValue() instanceof Start start ? start.timing()
                        : one.getValue() instanceof Retune retune ? retune.timing() : null;
                if (timing == null) {
                    continue;
                }
                int i = 0;
                while (Schema.timer(i) != one.getKey()) {
                    i++;
                }
                String at = "frame " + k + ", row " + s + " of the structure, effect " + i;
                if (deferred[i]) {
                    int control = table.column(Columns.EFFECT + 4 * i + 2)[t] & 0xFF;
                    int written = table.column(Columns.EFFECT + 4 * i + 3)[t] & 0xFF;
                    assertTrue((control & 0x80) != 0
                            && (written != 0 || (control & Columns.COUNT_VALUE) != 0),
                            at + ": the first start or retune after a deferred start sets"
                            + " both rate columns");
                }
                deferred[i] = one.getValue() instanceof Start start && start.deferred();
                assertEquals(Chip.divides(timing.prescaler()), Columns.PRESCALER[select[i]],
                        at + ": the kept select");
                assertEquals(timing.count(), count[i], at + ": the kept count");
                if (k >= rows && t == repeat) {
                    again++;
                }
            }
        }
        return again;
    }

    /** The repeat row in the columns of {@code Schema.of}, before the padding
     *  of SPEC.md 6.3. */
    private static int repeatRow(Tune tune) {
        return tune.table().repeat().orElseThrow();
    }

    /**
     * The retune in the repeat row has the count of the first pass, but the
     * last row leaves another one. The repeat row must therefore write the
     * count column, and the second pass must record the count of the
     * structure (rule 4(e)). The select is the same, so the control column
     * stays unset.
     */
    @Test
    void theRepeatRowWritesACountTheLastRowLeavesOtherwise() {
        Tune tune = repeatCount();
        byte[][] column = Schema.of(Version12.read(tune)).columns().column;
        int r = repeatRow(tune);
        assertEquals(100, column[Columns.EFFECT + 3][r] & 0xFF, "the count column");
        assertEquals(0, column[Columns.EFFECT + 2][r], "the control column");
        assertEquals(1, assertTheRatesOfTheStructure(tune),
                "the retune at the repeat row, read a second time");
    }

    /** The last row leaves another select than before the repeat row, and the
     *  same count. The repeat row must write only the control column (rule
     *  4(e)). */
    @Test
    void theRepeatRowWritesASelectTheLastRowLeavesOtherwise() {
        Tune tune = repeatSelect();
        byte[][] column = Schema.of(Version12.read(tune)).columns().column;
        int r = repeatRow(tune);
        assertEquals(0x80 | 1, column[Columns.EFFECT + 2][r] & 0xFF, "the control column");
        assertEquals(0, column[Columns.EFFECT + 3][r], "the count column");
        assertEquals(1, assertTheRatesOfTheStructure(tune));
    }

    /** The timer runs before the repeat row, and is stopped after the last
     *  row. The start in the repeat row must write both columns of the rate,
     *  so that its select starts the timer in the second pass (SPEC.md 4.3
     *  step 5, rule 4(e)). */
    @Test
    void theRepeatRowStartsATimerTheLastRowStops() {
        Tune tune = repeatCounting();
        byte[][] column = Schema.of(Version12.read(tune)).columns().column;
        int r = repeatRow(tune);
        assertEquals(0x80 | 1, column[Columns.EFFECT + 2][r] & 0xFF, "the control column");
        assertEquals(100, column[Columns.EFFECT + 3][r] & 0xFF, "the count column");
        assertEquals(0x82, column[Columns.EFFECT + 1][r] & 0xFF, "the source");
        assertEquals(1, assertTheRatesOfTheStructure(tune));
    }

    /** After a deferred start in the last row, the rate is not known when the
     *  tune repeats. The start in the repeat row must therefore write both
     *  columns of the rate (rule 4(d), 4(e)). */
    @Test
    void aStartPendingAcrossTheWrapOpensTheRate() {
        Tune tune = repeatPending();
        byte[][] column = Schema.of(Version12.read(tune)).columns().column;
        int r = repeatRow(tune);
        assertEquals(0x80 | 1, column[Columns.EFFECT + 2][r] & 0xFF, "the control column");
        assertEquals(100, column[Columns.EFFECT + 3][r] & 0xFF, "the count column");
        assertEquals(1, assertTheRatesOfTheStructure(tune));
    }

    /**
     * After a deferred start in the last row, the rate is not known when the
     * tune repeats. The retune in the repeat row must therefore set both
     * columns of the rate (rule 4(d), 4(e)). The record cannot show this,
     * because it has 100 in the repeat row in either case. Commit 9f66c42
     * left both columns unset, and the timer then ran with 90 in the second
     * pass, until the tick in which the start happened.
     */
    @Test
    void theFirstRetuneAfterADeferredStartAcrossTheWrapSetsBothColumns() {
        Tune tune = repeatDeferred();
        byte[][] column = Schema.of(Version12.read(tune)).columns().column;
        int r = repeatRow(tune);
        assertEquals(0x80 | 1, column[Columns.EFFECT + 2][r] & 0xFF, "the control column");
        assertEquals(100, column[Columns.EFFECT + 3][r] & 0xFF, "the count column");
        assertEquals(1, assertTheRatesOfTheStructure(tune));
    }

    /**
     * If the last row leaves the select, the count and the state of each
     * timer as they are before the repeat row, the repeat row does not write
     * the columns of the rate. The file must be the same as that of commit
     * 9f66c42, byte for byte.
     */
    @Test
    void aRateThatAgreesAcrossTheWrapIsLeftUnset() throws Exception {
        Tune tune = repeatAgrees();
        byte[][] column = Schema.of(Version12.read(tune)).columns().column;
        int r = repeatRow(tune);
        for (int c : new int[] {Columns.EFFECT + 2, Columns.EFFECT + 3, Columns.EFFECT + 6,
                Columns.EFFECT + 7}) {
            assertEquals(0, column[c][r], "column " + c + " of the repeat row");
        }
        assertEquals(2, assertTheRatesOfTheStructure(tune));
        byte[] sha = java.security.MessageDigest.getInstance("SHA-256").digest(file(tune));
        assertEquals("4fa48464fa3a207452cd3b37b8845004ab5f68c645527357c2ea64fe46f1238b",
                java.util.HexFormat.of().formatHex(sha));
    }

    @Test
    void aRegisterOfZeroSetsTheBitBesideIt() {
        List<Row> rows = List.of(new Row(Map.of(Register.R0, 0, Register.R11, 0), Map.of(), Set.of(), Map.of()),
                new Row(Map.of(Register.R0, 64), Map.of(), Set.of(), Map.of()));
        byte[][] column = Schema.of(Version12.read(built(rows, 0))).columns().column;
        assertEquals(0, column[0][0] & 0xFF, "a fine byte of 0 is the column's 0");
        assertEquals(0x40, column[1][0] & 0xFF, "and bit 6 of the column beside it (1.2)");
        assertEquals(0x40, column[13][0] & 0xFF, "the envelope period's the same (1.7)");
        assertEquals(64, column[0][1] & 0xFF, "a value is the value");
    }

    @Test
    void aStructureThisFormatCannotEncodeIsAnError() {
        Version12.Single square = Version12.repeating("square 12", List.of(12, 0), 0);
        List<Row> big = List.of(row(Map.of(), Timer.A, start(Register.R8,
                square, new Timing( Chip.prescaler(4), Chip.MOST_COUNT + 1, true, true), false)));
        String said = String.valueOf(assertThrows(IllegalArgumentException.class,
                () -> Schema.of(Version12.read(built(big, 0)))).getMessage());
        assertTrue(said.contains("count of 256"), "a count of 256 is past the timer's data"
                + " register, which the count column is: " + said);
        // A register that uses all bits of its byte does not have room for a
        // marker. The rows of its source are whole bytes, and a player counts
        // them (3.1). Bit 31 of its index entry marks this, in a file of
        // version 7 (3.3.5).
        Version12.Single whole = Version12.repeating("whole", List.of(200), 0);
        List<Row> counted = List.of(row(Map.of(), Timer.A, start(Register.R0,
                whole, new Timing(Chip.prescaler(4), 100, true, true), false)));
        Schema.Made made = Schema.of(Version12.read(built(counted, 0)));
        byte[] file = org.ymxr.Tune.write(made.columns(), made.sources(), made.rate(),
                YmToYmxr.UNIT, BuiltTunes.RING, new Report()).file();
        assertEquals(org.ymxr.Tune.UNMAPPED, org.ymxr.Tune.getWord(file, 4),
                "a tune with a counted source is version " + org.ymxr.Tune.UNMAPPED);
        TuneFile read = TuneFile.read(file);
        assertEquals(200, read.sources().get(0).column(0)[0] & 0xFF,
                "the row is the value, with no marker in bit 7");
        assertTrue(read.counted().get(0),
                "bit 31 of the index entry marks the source counted");
    }

    @Test
    void aSourceOnTheEnvelopePeriodIsCountedAndReachesTheWholeRange() {
        // Both registers of `setEnvelope` use all bits of their byte, so a
        // source on it is counted. Its two columns are whole bytes, its
        // period can be 0 to 65,535, and the file has version 7 (SPEC.md
        // 2.1.3, 3.3.5).
        Version12.Pair sweep = new Version12.Pair("period",
                Version12.repeating(List.of(new Version12.Two(0, 200),
                        new Version12.Two(255, 255)), 0));
        List<Row> rows = List.of(row(Map.of(), Timer.A, Version12.start(
                new Version12.TwoConnection(new org.ymxs.YMXS.SetEnvelope(), sweep),
                new Timing(Chip.prescaler(4), 100, true, true), false, Version12.NO_PARTS)));
        Schema.Made made = Schema.of(Version12.read(built(rows, 0)));
        byte[] file = org.ymxr.Tune.write(made.columns(), made.sources(), made.rate(),
                YmToYmxr.UNIT, BuiltTunes.RING, new Report()).file();
        assertEquals(org.ymxr.Tune.UNMAPPED, org.ymxr.Tune.getWord(file, 4),
                "a tune with a counted source of several columns is version "
                        + org.ymxr.Tune.UNMAPPED);
        TuneFile read = TuneFile.read(file);
        assertTrue(read.counted().get(0), "bit 31 of the index entry marks it counted");
        assertEquals(200, read.sources().get(0).column(1)[0] & 0xFF,
                "row 0 of the high byte's column is the value");
        assertEquals(255, read.sources().get(0).column(1)[1] & 0xFF,
                "and its last row is 255, where a marker would leave 127");
    }

    @Test
    void aCountedSourceOnTheMixerCarriesTheTwoPortDirections() {
        // A tick of a counted source writes the whole byte, so the source
        // must have the directions of the two ports in R7. The structure has
        // the six bits of the mixer, and the writer sets bits 7 and 6
        // (SPEC.md rule 2(f), 1.4.2).
        Version12.Single gate = Version12.repeating("gate", List.of(56, 57), 0);
        List<Row> rows = List.of(row(Map.of(), Timer.A, start(Register.R7, gate,
                new Timing(Chip.prescaler(4), 100, true, true), false)));
        Schema.Made made = Schema.of(Version12.read(built(rows, 0)));
        byte[] file = org.ymxr.Tune.write(made.columns(), made.sources(), made.rate(),
                YmToYmxr.UNIT, BuiltTunes.RING, new Report()).file();
        TuneFile read = TuneFile.read(file);
        assertTrue(read.counted().get(0), "a source on setR7 is counted");
        assertEquals(0xF8, read.sources().get(0).column(0)[0] & 0xFF,
                "row 0 is the mixer's 56 with both port directions");
        assertEquals(0xF9, read.sources().get(0).column(0)[1] & 0xFF,
                "and row 1 the mixer's 57 with them");
    }

    @Test
    void everyTimerRunsTheEffectTheSpecificationAssignsIt() {
        assertEquals(Timer.A, Schema.timer(0));
        assertEquals(Timer.D, Schema.timer(1));
        assertEquals(Timer.B, Schema.timer(2));
        assertEquals(Timer.C, Schema.timer(3));
    }

    /** A tune of four rows as YMXS text, in which Timer A starts source 1 and
     *  later source 2, in the rows where {@code targets} has a target.
     *  {@code second} has the values of source 2, and {@code parts} the other
     *  columns of the timer. */
    private static String moving(int repeat, List<Integer> targets, String second,
                                 String parts) {
        List<Integer> sources = new ArrayList<>();
        int started = 0;
        for (int on : targets) {
            sources.add(on < 0 ? -1 : ++started);
        }
        String timer = "\"source\":" + sources + ",\"target\":" + targets;
        for (Map.Entry<String, Integer> one : Map.of("prescaler", 50, "count", 200,
                "timerReset", 1, "placeReset", 1).entrySet()) {
            timer += ",\"" + one.getKey() + "\":"
                    + targets.stream().map(on -> on < 0 ? -1 : one.getValue()).toList();
        }
        return "{\"format\":\"ymxs\",\"version\":15,\"tunes\":[{\"title\":\"t\",\"composer\":\"\","
                + "\"writer\":\"\",\"rate\":50,\"rows\":4,\"repeat\":" + repeat + ",\"sources\":["
                + "{\"name\":\"a\",\"repeat\":0,\"values\":[15,13,11,9]},"
                + "{\"name\":\"b\",\"repeat\":0,\"values\":" + second + "}],\"transformations\":["
                + "{\"name\":\"half\",\"entries\":[0,0,1,1,2,2,3,3,4,4,5,5,6,6,7,7]}],"
                + "\"registers\":{\"r7\":[56,-3]},\"timerA\":{" + timer + "," + parts + "}}]}";
    }

    private static Schema.Made madeOf(String structure) {
        return Schema.of(Padding.toUnit(Text.read(structure).tunes().get(0), 1, new Report()));
    }

    private static void assertRemapFails(String targets, String structure) {
        assertEquals("row 1: Timer A changes the parts of an effect on " + targets + " to other"
                + " parts for their last values, and a mapping column is one number a row",
                assertThrows(IllegalArgumentException.class, () -> madeOf(structure), structure)
                        .getMessage());
    }

    /** At the repeat row the timer comes from the last row, on the target of
     *  its last start. A change of the mapping in the loop has one number for
     *  both passes (SPEC.md 6, rule 2(g)). */
    @Test
    void aRemapInTheLoopIsForTheTargetsOfBothPasses() {
        String second = "[14,12,10,8]";
        List<Integer> up = List.of(8, -1, 9, -1);
        assertRemapFails("setR8 or setR9",
                moving(1, up, second, "\"mapping\":{\"r8\":[0,1,-1,-1]}"));
        assertRemapFails("setR8 or setR9",
                moving(1, up, second, "\"mapping\":{\"r9\":[-1,1,0,-1]}"));
        assertRemapFails("setR8 or syncToneA", moving(1, List.of(8, -1, 25, -1),
                "[[200,0],[201,0],[202,0],[203,0]]", "\"mapping\":{\"r8\":[0,1,-1,-1]}"));
        // Both targets have the identity after row 1.
        assertArrayEquals(new byte[] {(byte) 0x81, (byte) 0x80, 0, 0}, mapping(madeOf(
                moving(1, up, second, "\"mapping\":{\"r8\":[1,0,-1,-1]}")), 0));
        // The first pass runs on R9, and R8 has its part already in the loop.
        assertArrayEquals(new byte[] {0, 0, (byte) 0x81, 0}, mapping(madeOf(
                moving(1, List.of(9, -1, 8, -1), second,
                        "\"mapping\":{\"r8\":[-1,1,-1,-1]}")), 0));
        // The timer is idle in row 0 of the first pass. A number there is also
        // for the start in row 1, which needs the identity in that pass.
        assertArrayEquals(new byte[] {0, 0, (byte) 0x81, 0}, mapping(madeOf(
                moving(0, List.of(-1, 9, 8, -1), second,
                        "\"mapping\":{\"r8\":[1,-1,-1,-1],\"r9\":[-1,-1,1,-1]}")), 0));
    }

    /** While a deferred start can be pending, also over the wrap, a change
     *  needs the same part for each target that the effect can run on. */
    @Test
    void aRemapWhileADeferredStartCanBePendingNeedsAPartForEachTarget() {
        List<Integer> up = List.of(8, -1, 9, -1);
        String deferred = "\"deferred\":[-1,-1,1,-1],\"mapping\":{\"r8\":[1,0,-1,-1]";
        assertRemapFails("setR8 or setR9", moving(1, up, "[14,12,10,8]", deferred + "}"));
        assertArrayEquals(new byte[] {(byte) 0x81, (byte) 0x80, 0, 0}, mapping(madeOf(
                moving(1, up, "[14,12,10,8]", deferred + ",\"r9\":[-1,0,-1,-1]}")), 0));
    }

    /** A title is without the characters below a space (tools.md 4.6): a zero
     *  byte ends a name in a multi file, and the names after it would move. */
    @Test
    void aTitleIsWithoutTheCharactersBelowASpace() {
        Map<String, String> titles = Map.of("First\\u0000part", "Firstpart",
                "\\u0001 Second", "Second", "\\u0000", "(untitled)");
        titles.forEach((title, expected) -> assertEquals(expected, Ymxs.title(Text.read("""
                {"format":"ymxs","version":15,"tunes":[{"title":"%s","composer":"","writer":"",
                "rate":50,"rows":1,"repeat":0,"sources":[],"transformations":[],"registers":{}}]}
                """.formatted(title)).tunes().get(0)), title));
    }
}
