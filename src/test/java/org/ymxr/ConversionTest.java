package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Random;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntFunction;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.dtx.Dtx;
import org.dtx.Dtx3;
import org.dtx.Dtx4;
import org.dtx.Dtx7;
import org.dtx.Table;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.ymxs.YMXS;
import org.ymxs.ym.Dump;
import org.ymxs.ym.Read;

/**
 * Converts every tune in ym/test, reads it back, and compares it with its
 * dump, frame by frame. Each row must leave the registers of the dump, an
 * effect must run if the dump has it, and a digidrum must run for the frames
 * of its rows.
 */
final class ConversionTest {

    static List<Path> tunes() throws IOException {
        try (Stream<Path> files = Files.list(Path.of("ym/test"))) {
            return files.filter(p -> p.toString().endsWith(".ym")).sorted().toList();
        }
    }

    @TestFactory
    Stream<DynamicTest> everyTuneReplaysToItsDump() throws IOException {
        return tunes().stream().map(p -> DynamicTest.dynamicTest(p.getFileName().toString(),
                () -> replays(p)));
    }

    private static void replays(Path path) throws IOException {
        List<String> wrong = Check.of(Files.readAllBytes(path));
        assertTrue(wrong.isEmpty(), () -> path + ":\n" + String.join("\n", wrong));
    }

    /** A YM3 dump that the test makes: the four bytes of the format, and then
     *  fourteen vectors of one register each. */
    private static byte[] ym3(String format, int frames, int loop) {
        byte[] data = new byte[4 + 14 * frames + (format.equals("YM3b") ? 4 : 0)];
        System.arraycopy(format.getBytes(java.nio.charset.StandardCharsets.US_ASCII), 0,
                data, 0, 4);
        for (int r = 0; r < 14; r++) {
            for (int frame = 0; frame < frames; frame++) {
                // a value that every register can store: four bits for the
                // volumes, and a byte for the others
                data[4 + r * frames + frame] = (byte) ((r + frame) & 0x0F);
            }
        }
        if (format.equals("YM3b")) {
            // least significant byte first (YMXS, ym.md 2.6)
            Tune.putLong(data, data.length - 4, Integer.reverseBytes(loop));
        }
        return data;
    }

    /** The period registers that are silent, one bit for each register. */
    @Test
    void aPeriodIsSilentByR7OrByTheVolume() {
        int[] loud = {0, 0, 0, 0, 0, 0, 0, 0, 12, 16, 1, 0, 0, 0};
        int[] quiet = {0, 0, 0, 0, 0, 0, 0, 0, 0, 16, 1, 0, 0, 0};
        assertEquals(0, Check.silent(loud, 0b000000, 0));
        assertEquals(1 << 6, Check.silent(loud, 0b111000, 0), "the noise of all three voices");
        assertEquals(0b001100, Check.silent(loud, 0b110010, 0), "the noise of voice A is on");
        assertEquals(0b000011, Check.silent(quiet, 0b001000, 0), "volume 0");
        assertEquals(0b1000011, Check.silent(quiet, 0b110000, 0), "volume 0 is the noise too");
        assertEquals(0, Check.silent(quiet, 0b110000, 1 << 8), "an effect on R8");
    }

    /** The check of a dump against the conversion of another one, which has
     *  older periods at rows 2 and 3. Voice A is silent there, and its noise
     *  is the only one (SPEC.md 6.4). */
    @Test
    void aSilentPeriodCanBeOlderThanThatOfTheDump() {
        int[] volumes = {12, 12, 0, 0, 12, 12};
        byte[] dump = tone(new int[] {10, 11, 12, 13, 14, 15}, new int[] {1, 2, 3, 4, 5, 6},
                volumes);
        assertEquals(List.of(), against(dump, tone(new int[] {10, 11, 11, 11, 14, 15},
                new int[] {1, 2, 2, 2, 5, 6}, volumes)));
        assertEquals(List.of("4: R0 is 11, not 14", "4: R6 is 2, not 5"), against(dump,
                tone(new int[] {10, 11, 11, 11, 11, 15}, new int[] {1, 2, 2, 2, 2, 6}, volumes)),
                "voice A is heard at row 4");
        assertEquals(List.of("3: R0 is 99, not 13", "3: R6 is 9, not 4", "3: R8 is 12, not 0"),
                against(dump, tone(new int[] {10, 11, 11, 99, 14, 15},
                        new int[] {1, 2, 2, 9, 5, 6}, new int[] {12, 12, 0, 12, 12, 12})),
                "row 3 sets all three");
    }

    /** What the check of a dump reports for the conversion of another one. */
    private static List<String> against(byte[] dump, byte[] converted) {
        return Check.of(dump, YmToYmxr.convert(converted, List.of("-r"), new Report()));
    }

    /** A YM6 dump of 40 frames, with a digidrum of 20 frames on voice A from
     *  frame {@code at}. */
    private static byte[] drum(int at) {
        ByteArrayOutputStream dump = new ByteArrayOutputStream();
        dump.writeBytes("YM6!LeOnArD!".getBytes(StandardCharsets.US_ASCII));
        dump.writeBytes(new byte[] {0, 0, 0, 40, 0, 0, 0, 5, 0, 1, 0, 0x1e, (byte) 0x84,
            (byte) 0x80, 0, 50, 0, 0, 0, 2, 0, 0, 0, 0, 1, 0x2c});
        for (int i = 0; i < 300; i++) {
            dump.write(i % 15);
        }
        dump.writeBytes(new byte[3]);
        Map<Integer, Integer> rest = Map.of(7, 0x39, 8, 9, 13, 255);
        Map<Integer, Integer> start = Map.of(1, 0x50, 6, 0x60, 7, 0x39, 13, 255, 14, 200);
        for (int r = 0; r < 16; r++) {
            for (int f = 0; f < 40; f++) {
                dump.write((f == at ? start : rest).getOrDefault(r, 0));
            }
        }
        dump.writeBytes("End!".getBytes(StandardCharsets.US_ASCII));
        return dump.toByteArray();
    }

    /** What the check of a dump reports for its conversion, if {@code change}
     *  edits the rows between the import and the encoding. The tune repeats
     *  to row 2. */
    private static List<String> changed(byte[] dump, Consumer<List<YMXS.Row>> change) {
        Dump.Song song = Dump.read(dump);
        YMXS.Tune tune = tune(song, OptionalInt.of(2));
        List<YMXS.Row> rows = new ArrayList<>(tune.table().rows());
        change.accept(rows);
        YMXS.Tune edited = new YMXS.Tune(tune.title(), tune.composer(), tune.writer(),
                tune.rate(), tune.sources(), tune.transformations(),
                new YMXS.Table<>(rows, tune.table().repeat()));
        Report report = new Report();
        Padding.Padded padded = Padding.toUnit(edited, 1, report);
        Schema.Made made = Schema.of(padded);
        Tune.Written written = Tune.write(made.columns(), made.sources(), song.playerHz(), 1,
                Tune.CHOOSE, report);
        return Check.of(dump, new YmToYmxr.Converted(written, made.sources(), "",
                padded.frames()));
    }

    /** A row with these registers and operations. */
    private static YMXS.Row row(Map<YMXS.Register, Integer> registers,
                                Map<YMXS.Timer, YMXS.Operation> operations) {
        return new YMXS.Row(registers, operations, Set.of(), Map.of(), Set.of(), Set.of());
    }

    /** The check of a dump with a digidrum against a conversion in which the
     *  drum is played wrongly (SPEC.md 6.4). */
    @Test
    void aDrumPlaysFromItsFirstRowToItsEnd() {
        Map<YMXS.Timer, YMXS.Operation> stop = Map.of(YMXS.Timer.A, new YMXS.Stop());
        assertEquals(List.of(), changed(drum(4), rows -> { }), "as converted");
        String early = "5: effect 0 runs no source, and its drum has not ended";
        assertEquals(List.of(early, early), changed(drum(4), rows -> {
            rows.set(5, row(rows.get(24).registers(), stop));
            rows.set(24, row(rows.get(24).registers(), Map.of()));
        }), "stopped after one frame of 20");
        String start = "4: the drum is not started";
        assertEquals(List.of(start, start), changed(drum(4), rows -> {
            YMXS.Start one = (YMXS.Start) Objects.requireNonNull(
                    rows.get(4).operations().get(YMXS.Timer.A));
            YMXS.Change all = one.change();
            rows.set(4, row(rows.get(4).registers(), Map.of(YMXS.Timer.A,
                    new YMXS.Start(one.source(), one.target(), one.deferred(),
                            new YMXS.Change(all.prescaler(), all.count(), all.mapping(),
                                    all.cut(), all.timerReset(), false)))));
        }), "started without placeReset");
        String changes = "10: effect 0 changes a drum that has not ended";
        assertEquals(List.of(changes, changes), changed(drum(4), rows -> rows.set(10,
                row(rows.get(10).registers(), Map.of(YMXS.Timer.A, new YMXS.Change(
                        Optional.of(YMXS.Prescaler.BY_4), OptionalInt.of(7), Map.of(),
                        Optional.empty(), false, false))))), "at another rate from row 10");
        assertEquals(List.of(changes, changes), changed(drum(4), rows -> rows.set(10,
                row(rows.get(10).registers(), rows.get(4).operations()))),
                "started again at row 10");
        assertEquals(List.of(), changed(drum(30), rows -> { }), "cut at the repeat row");
        assertEquals(List.of("2: effect 0 runs source 1 where the dump flags no effect",
                "3: effect 0 runs source 1 where the dump flags no effect"),
                changed(drum(30), rows -> {
                    Map<YMXS.Register, Integer> kept = new HashMap<>(rows.get(2).registers());
                    int volume = kept.remove(YMXS.Register.R8);
                    rows.set(2, row(kept, Map.of()));
                    rows.set(4, row(Map.of(YMXS.Register.R8, volume), stop));
                }), "runs on past the repeat row");
    }

    /** A YM3 dump of six frames with these values of R0, R6 and R8. The tone
     *  and the noise of voice A are on. */
    private static byte[] tone(int[] tones, int[] noises, int[] volumes) {
        byte[] data = new byte[4 + 14 * 6];
        System.arraycopy("YM3!".getBytes(StandardCharsets.US_ASCII), 0, data, 0, 4);
        for (int f = 0; f < 6; f++) {
            data[4 + f] = (byte) tones[f];
            data[4 + 6 * 6 + f] = (byte) noises[f];
            data[4 + 7 * 6 + f] = 0b110110;
            data[4 + 8 * 6 + f] = (byte) volumes[f];
        }
        return data;
    }

    /** Slot 0 starts a drum on voice A at frame 0, and slot 1 one on voice C
     *  at frame 1. At frame 2 slot 1 has a square wave on voice A, where the
     *  drum of slot 0 still runs. The slot counts as off there, so the drum on
     *  voice C goes on (YMXS, doc/ym.md 7.3, 7.4). */
    @Test
    void aSquareWaveUnderADrumLeavesTheOtherDrumOfItsSlotOn() {
        byte[][] rows = new byte[6][16];
        for (byte[] row : rows) {
            row[7] = 0x38;
            row[13] = (byte) 255;
        }
        rows[0][1] = 0x50;
        rows[0][6] = 0x20;
        rows[0][14] = 50;
        rows[1][3] = 0x70;
        rows[1][8] = 0x20;
        rows[1][15] = 50;
        rows[2][3] = 0x10;
        rows[2][8] = 0x2C;
        rows[2][15] = (byte) 200;
        assertEquals(List.of(), Check.of(ym6(rows, 1_000)));
    }

    /** The kinds of an effect in a YM6 dump. */
    private static final int SQUARE = 0;
    private static final int DRUM = 1;
    private static final int SINUS = 2;
    private static final int BUZZER = 3;

    /** Sets an effect on voice A in one of the two slots of a frame. */
    private static void slot(byte[] row, int slot, int kind) {
        row[1 + 2 * slot] |= (byte) (kind << 6 | 0x10);
        row[6 + 2 * slot] |= 0x20;
        row[14 + slot] = (byte) (200 - 100 * slot);
    }

    /** A dump of six frames with volume 12 on voice A, edited by {@code set}. */
    private static byte[] slots(Consumer<byte[][]> set) {
        byte[][] rows = new byte[6][16];
        for (byte[] row : rows) {
            row[7] = 0x38;
            row[8] = 12;
            row[13] = (byte) 255;
        }
        set.accept(rows);
        return ym6(rows, 1_000);
    }

    /** Two effects of a dump on one register (YMXS, ym.md 7.3): the second of
     *  one frame plays, a drum that starts ends that of the other slot on its
     *  voice, and a drum has priority over a square wave, also beside a
     *  sinus. */
    @Test
    void oneOfTwoEffectsOnARegisterPlays() {
        IntFunction<byte[]> both = kind -> slots(rows -> {
            rows[1][8] = 0;
            slot(rows[1], 0, kind);
            slot(rows[1], 1, kind);
        });
        byte[] later = slots(rows -> {
            rows[0][8] = 0;
            rows[1][8] = 0;
            slot(rows[0], 0, DRUM);
            slot(rows[1], 1, DRUM);
        });
        byte[] beside = slots(rows -> {
            rows[0][8] = 0;
            slot(rows[0], 1, DRUM);
            slot(rows[1], 0, SQUARE);
            slot(rows[1], 1, SINUS);
        });
        for (int kind : new int[] {SQUARE, DRUM, BUZZER}) {
            assertEquals(List.of(), changed(both.apply(kind), rows -> { }), "kind " + kind);
        }
        assertEquals(List.of(), changed(later, rows -> { }), "on the voice of the other one");
        assertEquals(List.of(), changed(beside, rows -> { }), "beside a sinus");
        assertEquals(List.of("1: effect 0 runs source 1, and effect 1 has the same target"),
                changed(both.apply(SQUARE), rows -> {
                    set(rows, 1, rows.get(1).operations().get(YMXS.Timer.D));
                    set(rows, 2, new YMXS.Stop());
                }), "the first slot plays too");
        assertEquals(List.of("1: effect 0 and effect 1 run on R8"), changed(later, rows -> {
            set(rows, 1, null);
            set(rows, 2, new YMXS.Stop());
        }), "the first drum goes on");
    }

    /** Sets the operation of Timer A in row {@code r}, or removes it where
     *  {@code one} is null. */
    private static void set(List<YMXS.Row> rows, int r, YMXS.@Nullable Operation one) {
        Map<YMXS.Timer, YMXS.Operation> all = new HashMap<>(rows.get(r).operations());
        if (one == null) {
            all.remove(YMXS.Timer.A);
        } else {
            all.put(YMXS.Timer.A, one);
        }
        rows.set(r, row(rows.get(r).registers(), all));
    }

    /** A YM6 dump at 50 Hz of these rows of 16 registers, with one drum of
     *  {@code samples} bytes. */
    private static byte[] ym6(byte[][] rows, int samples) {
        ByteBuffer out = ByteBuffer.allocate(34 + 4 + samples + 3 + 16 * rows.length);
        out.put("YM6!LeOnArD!".getBytes(StandardCharsets.US_ASCII));
        out.putInt(rows.length).putInt(1).putShort((short) 1).putInt(2_000_000);
        out.putShort((short) 50).putInt(0).putShort((short) 0).putInt(samples);
        for (int i = 0; i < samples; i++) {
            out.put((byte) (i % 200));
        }
        out.put(new byte[3]);
        for (int register = 0; register < 16; register++) {
            for (byte[] row : rows) {
                out.put(row[register]);
            }
        }
        return out.array();
    }

    @Test
    void aYm3DumpIsFourteenVectorsAndNoHeader() {
        YmDump.Song song = YmDump.read(ym3("YM3!", 8, 0));
        assertEquals("YM3!", song.format());
        assertEquals(8, song.frames());
        assertEquals(50, song.playerHz(), "a YM3 dump leaves the rate unsaid");
        assertEquals(2000000L, song.masterClock());
        assertEquals(0, song.loopFrame());
        assertEquals(0, song.drums().length, "and runs no digidrum");
        for (int r = 0; r < 14; r++) {
            for (int frame = 0; frame < 8; frame++) {
                assertEquals((r + frame) & 0x0F, song.registers()[r][frame] & 0xFF,
                        "R" + r + " of frame " + frame);
            }
        }
        for (int r = 14; r < 16; r++) {
            for (int frame = 0; frame < 8; frame++) {
                assertEquals(0, song.registers()[r][frame], "R" + r + " is outside YM3");
            }
        }
    }

    @Test
    void aYm3bDumpNamesTheFrameItRepeatsTo() {
        YmDump.Song song = YmDump.read(ym3("YM3b", 8, 3));
        assertEquals("YM3b", song.format());
        assertEquals(8, song.frames(), "the long after the vectors is no frame");
        assertEquals(3, song.loopFrame());
    }

    @Test
    void aYm3DumpOfAPartialFrameIsReported() {
        byte[] data = java.util.Arrays.copyOf(ym3("YM3!", 8, 0), 4 + 14 * 8 - 3);
        YmDump.FormatException wrong = assertThrows(YmDump.FormatException.class,
                () -> YmDump.read(data));
        assertEquals("YM3! has 109 bytes of frames, and a frame is 14 bytes",
                wrong.getMessage());
    }

    /** If the loop frame is after the last row, the tune repeats to row 0,
     *  and the tool prints a note (YMXS, doc/tools.md 9.2). */
    @Test
    void aLoopFramePastTheLastRowRepeatsToRow0() {
        Report report = new Report();
        byte[] file = YmToYmxr.convert(ym3("YM3b", 8, 8), List.of(), report).written().file();
        assertEquals(0, TuneFile.read(file).table().repeat());
        assertEquals(List.of("the dump's loop frame 8 is past its last frame: the tune repeats"
                + " to row 0"), report.notes());
        assertEquals(List.of(), Check.of(ym3("YM3b", 8, 8)), "and the check reads the dump");
    }

    /** The options of ym-to-ymxs for the repeat row: only one in a call, and
     *  the row must be in the dump. */
    @Test
    void aRepeatOptionIsOneRowOfTheDump() {
        byte[] dump = ym3("YM3!", 8, 0);
        assertEquals("-r2 and -r are two repeat options, and one is the most",
                assertThrows(YmToYmxr.WrongCall.class, () -> YmToYmxr.convert(dump,
                        List.of("-r2", "-r"), new Report())).getMessage());
        assertEquals("row 8 is outside the dump, whose rows are 0 to 7",
                assertThrows(YmToYmxr.WrongCall.class, () -> YmToYmxr.convert(dump,
                        List.of("-r8"), new Report())).getMessage());
        for (String flag : List.of("-r-1", "-rx", "-r4294967296")) {
            assertEquals(flag + " is not a row number",
                    assertThrows(YmToYmxr.WrongCall.class, () -> YmToYmxr.convert(dump,
                            List.of(flag), new Report())).getMessage());
        }
    }

    /**
     * The check must compare a tune file with the dump, and not with the
     * sources that the converter made. The test therefore changes a source to
     * another level after the conversion, which the dump does not have.
     */
    @Test
    void theSoundsOfTheCheckAreTheDumps() throws IOException {
        byte[] dump = Files.readAllBytes(Path.of("ym/test/Synergy Credits.ym"));
        Table first = TuneFile.read(YmToYmxr.convert(dump, List.of(), new Report()).written()
                .file()).sources().get(0);
        Sounds sounds = new Sounds(YmDump.read(dump));
        int level = first.column(0)[0];
        assertEquals(Effects.SID, Sounds.kind(first));
        assertEquals(level, sounds.value(first));
        Sources.Source flagged = java.util.Objects.requireNonNull(sounds.of(
                new Effects.Slot(Effects.SID, 0, 8, level, 1, 100)));
        assertTrue(Sounds.same(first, flagged), "the level of the slot");
        Sources.Source another = java.util.Objects.requireNonNull(sounds.of(
                new Effects.Slot(Effects.SID, 0, 8, level ^ 1, 1, 100)));
        assertTrue(!Sounds.same(first, another), "another level is another source");
        assertEquals(null, sounds.of(new Effects.Slot(Effects.SINUS, 0, 8, level, 1, 100)));
        assertEquals(null, sounds.of(new Effects.Slot(Effects.DRUM, 0, 8, 31, 1, 100)),
                "a digidrum outside the dump");
    }

    @Test
    void anOddRowCountIsPaddedToTheUnit() throws IOException {
        // Thirty-one frames of a dump that repeats, as a tune that plays
        // once. A column of 31 bytes cannot be divided by a unit of 2 (R5.6
        // of DTX), so a row that does not set a column is added at the end
        // (SPEC.md 6, rule 6). The table then has unit 2, and the tool prints
        // a note.
        Dump.Song song = cut(31, 0);
        Report report = new Report();
        Schema.Made made = Schema.of(Padding.toUnit(
                tune(song, OptionalInt.empty()), 2, report).tune());
        Tune.Written written = Tune.write(made.columns(), made.sources(), song.playerHz(),
                2, BuiltTunes.RING, report);
        TuneFile tune = TuneFile.read(written.file());
        assertEquals(32, tune.table().rows(), "the frames and one row that sets no column");
        assertEquals(32, tune.table().repeat(), "a tune that plays once repeats at its row count");
        // byte 2 of the payload is k, the unit (DTX, SPEC.md 2.3)
        assertEquals(2, tune.packed()[Dtx.HEADER + 2] & 0xFF, "the table's unit");
        assertEquals(List.of("padded: 1 unset row at row 31, so the table packs at unit 2"),
                report.notes().stream().filter(n -> n.startsWith("padded")).toList(),
                "the tool says what it added: " + report.notes());
    }

    @Test
    void anOddRepeatRowIsPaddedBeforeIt() throws IOException {
        // A tune of 180 rows that repeats to row 177. That is not a multiple
        // of 2, so a row is added at 177 and the loop starts at 178. There
        // are then 181 rows, which is not a multiple of 2 either. The loop
        // has three rows, fewer than Padding.SHORT, so it is written twice,
        // for a total of 184 rows.
        Dump.Song song = cut(180, 177);
        Report report = new Report();
        Padding.Padded padded = Padding.toUnit(
                tune(song, OptionalInt.of(177)), 2, report);
        List<org.ymxs.YMXS.Row> rows = padded.tune().table().rows();
        assertEquals(184, rows.size(), "180 rows, one before the repeat, and the loop of 3 again");
        assertEquals(178, padded.tune().table().repeat().getAsInt(), "the repeat row moved past the added row");
        assertTrue(rows.get(177).registers().isEmpty() && rows.get(177).operations().isEmpty(),
                "the added row sets no column");
        assertEquals(rows.subList(178, 181), rows.subList(181, 184), "the loop's rows, written again");
        assertEquals(List.of("padded: 1 unset row at row 177, before the repeat row, so the table packs at unit 2",
                             "padded: the loop's 3 rows written twice, so the table packs at unit 2"),
                report.notes().stream().filter(n -> n.startsWith("padded")).toList(),
                "one note an addition: " + report.notes());
        // the frame of each row: -1 for the added one, and the frames 177 to
        // 179 of the loop twice
        int[] frames = padded.frames();
        assertEquals(184, frames.length, "a frame a row");
        assertEquals(176, frames[176]);
        assertEquals(-1, frames[177], "a row that sets no column answers to no frame");
        assertEquals(177, frames[178]);
        assertEquals(179, frames[180]);
        assertEquals(177, frames[181], "the loop written again answers to its frames again");
        assertEquals(179, frames[183]);
    }

    @Test
    void aLongOddLoopIsPaddedAtTheEnd() throws IOException {
        // A tune of 165 rows that repeats to row 100. The loop has 65 rows,
        // which is not fewer than SHORT. A row that does not set a column is
        // therefore added at the end, instead of a second copy of the loop.
        // This adds one frame to every 65.
        Dump.Song song = cut(165, 100);
        Report report = new Report();
        Padding.Padded padded = Padding.toUnit(
                tune(song, OptionalInt.of(100)), 2, report);
        assertEquals(166, padded.tune().table().rows().size(), "165 rows and one at the end");
        assertEquals(100, padded.tune().table().repeat().getAsInt(), "the repeat row divides as it is");
        assertEquals(List.of("padded: 1 unset row at row 165, so the table packs at unit 2"),
                report.notes().stream().filter(n -> n.startsWith("padded")).toList(),
                "one note: " + report.notes());
        assertEquals(-1, padded.frames()[165], "the added row answers to no frame");
    }

    @Test
    void aShortOddLoopIsWrittenAgain() throws IOException {
        // A tune of 163 rows that repeats to row 100. The loop has 63 rows,
        // one fewer than SHORT, so it is written twice, and the tune sounds
        // the same.
        Dump.Song song = cut(163, 100);
        Report report = new Report();
        Padding.Padded padded = Padding.toUnit(
                tune(song, OptionalInt.of(100)), 2, report);
        List<org.ymxs.YMXS.Row> rows = padded.tune().table().rows();
        assertEquals(226, rows.size(), "100 rows before the loop and the loop of 63 twice");
        assertEquals(rows.subList(100, 163), rows.subList(163, 226), "the loop's rows, written again");
        assertEquals(List.of("padded: the loop's 63 rows written twice, so the table packs at unit 2"),
                report.notes().stream().filter(n -> n.startsWith("padded")).toList(),
                "one note: " + report.notes());
        assertEquals(100, padded.frames()[163], "the loop written again answers to its frames again");
        assertEquals(162, padded.frames()[225]);
    }

    @Test
    void aLoopIsWrittenUntilTheCountDivides() throws IOException {
        // A tune of 101 rows that repeats to row 100, with unit 4. The loop
        // of one row is repeated until the number of rows is a multiple of 4,
        // which is four times.
        Dump.Song song = cut(101, 100);
        Report report = new Report();
        Padding.Padded padded = Padding.toUnit(
                tune(song, OptionalInt.of(100)), 4, report);
        assertEquals(104, padded.tune().table().rows().size(), "100 rows and the loop's row four times");
        assertEquals(List.of("padded: the loop's 1 row written 4 times, so the table packs at unit 4"),
                report.notes().stream().filter(n -> n.startsWith("padded")).toList(),
                "one note: " + report.notes());
    }

    /** The first {@code frames} frames of Turrican - world 4-3, as a dump
     *  with loop frame {@code loop}. */
    private static Dump.Song cut(int frames, int loop) throws IOException {
        Dump.Song whole = Dump.read(Files.readAllBytes(Path.of("ym/test/Turrican - world 4-3.ym")));
        byte[][] registers = new byte[whole.registers().length][];
        for (int r = 0; r < registers.length; r++) {
            registers[r] = Arrays.copyOf(whole.registers()[r], frames);
        }
        return new Dump.Song(whole.format(), frames, whole.playerHz(), loop,
                whole.attributes(), whole.drums(), whole.name(), whole.author(), registers);
    }

    /** The song as a tune that repeats to {@code repeat}. */
    private static org.ymxs.YMXS.Tune tune(Dump.Song song, OptionalInt repeat) {
        return Read.of(song, "ym-to-ymxs", repeat).tune();
    }

    @Test
    void aSourceOfAnotherShapeIsRejected() throws IOException {
        // A source has one, two or three columns of one byte (SPEC.md 3.1),
        // which are the shapes of the rows in 2.1. A reader must reject any
        // other shape, as it does for another version. The player reads the
        // rows byte by byte from byte 16 of the table, so it would play a
        // source with a width of 2 wrongly.
        byte[] file = YmToYmxr.convert(
                Files.readAllBytes(Path.of("ym/test/Synergy Credits.ym")),
                List.of(), new Report()).written().file();
        assertEquals(1, TuneFile.read(file).sources().get(0).width(),
                "the converter writes a source of one byte");
        int at = Tune.getLong(file, Tune.indexAt(Tune.getWord(file, 4)));
        // the DTX header has W at byte 14 and C at bytes 8 and 9
        byte[] wide = file.clone();
        wide[at + 14] = 2;
        assertThrows(IllegalArgumentException.class, () -> TuneFile.read(wide),
                "a source of two-byte values is not read");
        byte[] many = file.clone();
        many[at + 9] = 4;
        assertThrows(IllegalArgumentException.class, () -> TuneFile.read(many),
                "a source of four columns is not read");
    }

    @Test
    void aFieldThatStandsOutsideTheFileIsALine() throws IOException {
        // A reader must compare each offset with the length of the file
        // before it uses it, and also check the variant and the shape of the
        // table (SPEC.md 3.3.4). A damaged file then results in a message
        // instead of an exception.
        byte[] file = YmToYmxr.convert(
                Files.readAllBytes(Path.of("ym/test/Synergy Credits.ym")),
                List.of(), new Report()).written().file();
        int tableAt = Tune.getLong(file, Tune.TABLE_AT);
        int index = Tune.indexAt(Tune.getWord(file, 4));
        byte[] far = file.clone();
        Tune.putLong(far, Tune.TABLE_AT, file.length + 8);
        assertEquals("the table is at " + (file.length + 8) + " to "
                        + Tune.getLong(file, index) + ", and the file has "
                        + file.length + " bytes",
                assertThrows(IllegalArgumentException.class,
                        () -> TuneFile.read(far)).getMessage(),
                "a table past the file's end is read against its length");
        // the offset of the last source, because the table ends where source
        // 1 begins: an error in the offset of source 1 would be reported for
        // the table
        int count = file[Tune.COUNT_AT] & 0xFF;
        assertTrue(count > 1, "the tune has sources to move: " + count);
        byte[] source = file.clone();
        Tune.putLong(source, index + 4 * (count - 1), file.length + 4);
        // Source N - 1 ends where source N begins, so the message about it is
        // the first one. The reader reports the first error in the order of
        // the table in SPEC.md 3.3.4.
        int before = Tune.getLong(file, index + 4 * (count - 2));
        assertEquals("source " + (count - 1) + " is at " + before + " to "
                        + (file.length + 4) + ", and the file has " + file.length
                        + " bytes",
                assertThrows(IllegalArgumentException.class,
                        () -> TuneFile.read(source)).getMessage(),
                "a source past the file's end is read against its length");
        byte[] variant = file.clone();
        variant[tableAt + 3] = 1;
        assertEquals("the table is DTX1, and a tune's table is DTX3 to DTX7 (SPEC.md"
                        + " 3.3.3)",
                assertThrows(IllegalArgumentException.class,
                        () -> TuneFile.read(variant)).getMessage(),
                "a table of another variant is read as none");
        // the DTX header has C at bytes 8 and 9
        byte[] narrow = file.clone();
        narrow[tableAt + 9] = 29;
        assertEquals("the table is 29 columns of 1 bytes, and a tune's table is 30 of"
                        + " one (SPEC.md 3.3.3)",
                assertThrows(IllegalArgumentException.class,
                        () -> TuneFile.read(narrow)).getMessage(),
                "a table of another column count is read as none");
        // a source is a table in DTX1, and byte 3 of the table is its variant
        // (SPEC.md 3.1.2)
        byte[] voices = Files.readAllBytes(Path.of("doc/conformance/tunes/voices.ymxr"));
        int first = Tune.getLong(voices, Tune.indexAt(Tune.getWord(voices, 4))) & ~Tune.COUNTED;
        voices[first + 3] = 0;
        assertEquals("variant 0 is not DTX1",
                assertThrows(IllegalArgumentException.class,
                        () -> TuneFile.read(voices)).getMessage(),
                "a source of another variant is an error");
    }

    @Test
    void aRingOutsideTheReachOfThePlayerIsAnError() throws IOException {
        // The player reaches the ring of each live column with a displacement
        // of 16 bits. For DTX3 to DTX6 the ring is therefore at most
        // 32,767 / (L - 1) bytes for L live columns (SPEC.md 3.3.3), and DTX
        // permits 32,768. The table of this tune has 22 live columns.
        byte[] file = Files.readAllBytes(Path.of("doc/conformance/tunes/synergy.ymxr"));
        Table table = TuneFile.read(file).table();
        for (int ring : new int[] {1560, 1562}) {
            for (byte[] packed : List.of(Dtx3.write(table, Tune.packers(), 2, ring),
                    Dtx4.write(table, 2, ring, 0),
                    Dtx4.write5(table, 2, ring, 0, Dtx4.DEPTH))) {
                String at = "DTX" + packed[3] + " with a ring of " + ring;
                byte[] tune = Tune.withTable(file, packed);
                if (ring == 1560) {
                    assertEquals(ring, Tune.payload(TuneFile.read(tune).packed()).ring(), at);
                } else {
                    assertEquals("the table has a ring of 1562 bytes for each of 22 live"
                                    + " columns, and in a tune's table it is 1560 at most"
                                    + " (SPEC.md 3.3.3)",
                            assertThrows(IllegalArgumentException.class,
                                    () -> TuneFile.read(tune), at).getMessage(), at);
                }
            }
        }
    }

    @Test
    void theCopiesFlagIsTakenAndStatedInTheTable() throws IOException {
        // With -copies, a column that changes can also have copies from its
        // literal stream, if that makes it smaller. This helps most with a
        // small ring (DTX, SPEC.md 2.4). The flags of the payload record it,
        // and the binder uses them to select the reader for such a table.
        // This test checks that the two always agree.
        byte[] dump = Files.readAllBytes(Path.of("ym/test/DBA 5.ym"));
        byte[] plain = YmToYmxr.convert(dump, List.of("-dtx3"), new Report()).written().file();
        byte[] copies = YmToYmxr.convert(dump, List.of("-dtx3", "-copies"), new Report())
                .written().file();
        assertEquals(0, TuneFile.read(plain).packed()[Dtx.HEADER + 3] & 1,
                "the default packs no copies");
        assertEquals(1, TuneFile.read(copies).packed()[Dtx.HEADER + 3] & 1,
                "-copies records them in the table");
        assertTrue(copies.length < plain.length, () -> "DBA 5 packs to " + copies.length
                + " bytes with copies and " + plain.length + " without");
    }

    @Test
    void theVariantFlagsPackTheTableAsDtx3ToDtx7() throws IOException {
        // The variant of the table (tools.md 4.9). The default is -dtx7. With
        // -dtx4 to -dtx7 the tool packs every column that changes as a MAAT
        // stream, and ignores -copies. -capT sets the cap T in the payload of
        // DTX4 and DTX5. DTX6 always has a ring of 256 bytes and a cap of 0,
        // and ignores -m and -cap. DTX7 has a ring that DTX chooses. Each
        // table must have the same rows after unpacking (SPEC.md 3.3.3).
        byte[] dump = Files.readAllBytes(Path.of("ym/test/DBA 5.ym"));
        byte[] plain = YmToYmxr.convert(dump, List.of("-dtx3"), new Report()).written().file();
        byte[] dtx3 = YmToYmxr.convert(dump, List.of("-dtx4", "-dtx3"), new Report())
                .written().file();
        byte[] dtx4 = YmToYmxr.convert(dump, List.of("-dtx4"), new Report()).written().file();
        byte[] copies = YmToYmxr.convert(dump, List.of("-dtx4", "-copies"), new Report())
                .written().file();
        byte[] capped = YmToYmxr.convert(dump, List.of("-dtx4", "-cap40"), new Report())
                .written().file();
        byte[] ignored = YmToYmxr.convert(dump, List.of("-dtx3", "-cap40"), new Report())
                .written().file();
        assertArrayEquals(plain, dtx3, "the last flag named applies");
        assertArrayEquals(plain, ignored, "-cap is ignored under -dtx3");
        TuneFile three = TuneFile.read(plain);
        TuneFile four = TuneFile.read(dtx4);
        assertEquals(Dtx.DTX3, three.packed()[3]);
        assertEquals(Dtx.DTX4, four.packed()[3]);
        assertEquals(0, Tune.payload(four.packed()).cap(), "-dtx4 alone sets no cap");
        assertEquals(40, Tune.payload(TuneFile.read(capped).packed()).cap(),
                "-dtx4 -cap40 sets a cap of 40");
        assertArrayEquals(dtx4, copies, "-copies is ignored under -dtx4");
        byte[] dtx5 = YmToYmxr.convert(dump, List.of("-dtx5"), new Report()).written().file();
        TuneFile five = TuneFile.read(dtx5);
        assertEquals(Dtx.DTX5, five.packed()[3]);
        Tune.Payload payload = Tune.payload(five.packed());
        assertEquals(0, payload.cap(), "-dtx5 alone sets no cap");
        assertTrue(payload.depth() >= 1 && payload.depth() <= org.dtx.Dtx4.DEPTH,
                () -> "D is " + payload.depth() + ", not 1 to " + org.dtx.Dtx4.DEPTH);
        assertEquals(40, Tune.payload(TuneFile.read(YmToYmxr.convert(dump,
                List.of("-dtx5", "-cap40"), new Report()).written().file()).packed()).cap(),
                "-dtx5 -cap40 sets a cap of 40");
        assertArrayEquals(dtx5, YmToYmxr.convert(dump, List.of("-dtx5", "-copies"),
                new Report()).written().file(), "-copies is ignored under -dtx5");
        byte[] dtx6 = YmToYmxr.convert(dump, List.of("-dtx6"), new Report()).written().file();
        TuneFile six = TuneFile.read(dtx6);
        assertEquals(Dtx.DTX6, six.packed()[3]);
        Tune.Payload jumps = Tune.payload(six.packed());
        assertEquals(org.dtx.Dtx4.RING6, jumps.ring(), "the ring of DTX6");
        assertEquals(0, jumps.cap(), "DTX6 has no cap");
        assertTrue(jumps.depth() >= 1 && jumps.depth() <= org.dtx.Dtx4.DEPTH,
                () -> "D is " + jumps.depth() + ", not 1 to " + org.dtx.Dtx4.DEPTH);
        for (String flag : List.of("-copies", "-cap40", "-m64", "-m960")) {
            assertArrayEquals(dtx6, YmToYmxr.convert(dump, List.of("-dtx6", flag),
                    new Report()).written().file(), flag + " is ignored under -dtx6");
        }
        // the other tables are padded to unit 2, so this one is packed at it
        TuneFile seven = TuneFile.read(YmToYmxr.convert(dump, List.of("-dtx7", "-k2"),
                new Report()).written().file());
        assertEquals(Dtx.DTX7, seven.packed()[3]);
        Tune.Payload slots = Tune.payload(seven.packed());
        assertEquals(0, slots.cap(), "DTX7 has no cap");
        assertTrue(slots.depth() >= 0 && slots.depth() <= org.dtx.Dtx4.DEPTH,
                () -> "D is " + slots.depth() + ", not 0 to " + org.dtx.Dtx4.DEPTH);
        assertTrue(slots.ring() % Tune.REFILL == 0 && slots.ring() >= 2 * Tune.REFILL
                && slots.ring() <= Dtx7.STRIDE,
                () -> "the ring is " + slots.ring() + ", not a multiple of 32 from 64 to 256");
        for (int c = 0; c < three.table().columns(); c++) {
            assertArrayEquals(three.table().column(c), four.table().column(c),
                    "column " + c + " under DTX4");
            assertArrayEquals(three.table().column(c), five.table().column(c),
                    "column " + c + " under DTX5");
            assertArrayEquals(three.table().column(c), six.table().column(c),
                    "column " + c + " under DTX6");
            assertArrayEquals(three.table().column(c), seven.table().column(c),
                    "column " + c + " under DTX7");
        }
    }

    @Test
    void dtx7HasTwoUnitsAndSevenRings() throws IOException {
        // DTX7 packs at unit 1, the default, and at 2, and through the
        // multiple of 32 bytes from 64 to 256 that is closest to -mN
        // (tools.md 4.9). When a set packs a file of unit 4 again in DTX7, it
        // uses unit 2.
        Tune.Variant dtx7 = new Tune.Variant(Dtx.DTX7, 0);
        assertEquals(1, dtx7.unit());
        assertEquals(YmToYmxr.UNIT, Tune.DTX3.unit());
        byte[] dump = Files.readAllBytes(Path.of("ym/test/Digidrum preempt, built.ym"));
        for (int[] ring : new int[][] {{1, 64}, {79, 64}, {80, 96}, {200, 192}, {256, 256},
                {4096, 256}, {Integer.MAX_VALUE, 256}}) {
            for (int unit = 1; unit <= 2; unit++) {
                String at = "-k" + unit + " -m" + ring[0];
                Report report = new Report();
                Tune.Payload payload = Tune.payload(YmToYmxr.convert(dump, List.of("-dtx7",
                        "-k" + unit, "-m" + ring[0]), report).written().table());
                assertEquals(unit, payload.unit(), at);
                assertEquals(ring[1], payload.ring(), at);
                assertEquals(ring[0] != ring[1], report.notes().contains("the ring is "
                        + ring[1] + " bytes: DTX7 has the multiples of 32 from 64 to 256"),
                        at + ": " + report.notes());
            }
        }
        byte[] four = YmToYmxr.convert(dump, List.of("-dtx3", "-k4"), new Report()).written().file();
        assertEquals(4, Tune.payload(TuneFile.read(four).packed()).unit());
        Report report = new Report();
        Tune.Written two = SetRings.ofFiles(List.of(four), Tune.packers(dtx7, false, 0),
                Tune.CHOOSE, report).get(0);
        assertEquals(2, Tune.payload(two.table()).unit(), "a set packs a table of unit 4 at 2");
        assertEquals(List.of("packed at unit 2: the unit of DTX7 is 1 or 2"), report.notes());
    }

    @Test
    void aUnitThatTheVariantDoesNotHaveIsAnError() throws IOException {
        // The unit is an error before rows are added for it. DTX7 does not
        // have a unit of 4 (tools.md 4.9).
        byte[] dump = Files.readAllBytes(Path.of("ym/test/Digidrum preempt, built.ym"));
        for (String unit : List.of("0", "3", "8")) {
            assertEquals("the unit is 1, 2 or 4, not " + unit,
                    assertThrows(IllegalArgumentException.class, () -> YmToYmxr.convert(dump,
                            List.of("-k" + unit, "-dtx3"), new Report())).getMessage());
        }
        for (String unit : List.of("0", "3", "4")) {
            assertEquals("the unit of DTX7 is 1 or 2, not " + unit,
                    assertThrows(IllegalArgumentException.class, () -> YmToYmxr.convert(dump,
                            List.of("-k" + unit, "-dtx7"), new Report())).getMessage());
        }
    }

    @Test
    void theReportListsTheFlagsThatDtx7Ignores() throws IOException {
        // DTX7 packs at unit 1 by default, and the report has a line for each
        // flag that it ignores (tools.md 4.9).
        byte[] dump = Files.readAllBytes(Path.of("ym/test/Digidrum preempt, built.ym"));
        ByteArrayOutputStream plain = new ByteArrayOutputStream();
        byte[] file = YmToYmxr.convert(dump, List.of("-dtx7"), report(plain)).written().file();
        assertEquals(1, Tune.payload(TuneFile.read(file).packed()).unit());
        String said = plain.toString(StandardCharsets.UTF_8);
        assertTrue(said.contains("-k, the unit           1, the default"), said);
        assertTrue(said.contains(" live columns, as DTX7"), said);
        assertFalse(said.contains("-period"), said);
        ByteArrayOutputStream ignored = new ByteArrayOutputStream();
        assertArrayEquals(file, YmToYmxr.convert(dump, List.of("-dtx7", "-copies", "-cap9",
                "-period2"), report(ignored)).written().file(), "the same file without them");
        String all = ignored.toString(StandardCharsets.UTF_8);
        for (String line : List.of(
                "-period                ignored: a DTX7 table does not have a period multiple",
                "-cap                   ignored: the cap is DTX4's and DTX5's, and the table is"
                        + " DTX7",
                "-copies                ignored: DTX7 packs a live column with MAAT")) {
            assertTrue(all.contains(line), () -> "no line \"" + line + "\" in:\n" + all);
        }
    }

    @Test
    void theDepthLimitsTheNestedCalls() throws IOException {
        // -dD is for DTX5 to DTX7. The table is the one that DTX packs with
        // that depth, and its rows are the same. The report has the limit, or
        // the reason why the flag is ignored (tools.md 4.9).
        byte[] dump = Files.readAllBytes(Path.of("ym/test/Turrican - world 4-3.ym"));
        for (String flags : List.of("-dtx5", "-dtx6", "-dtx7", "-dtx7 -pairs")) {
            Tune.Written plain = limited(dump, flags, ", at most 6 calls open at once");
            Table table = TuneFile.read(plain.file()).table();
            int[] busy = busy(plain.file());
            assertTrue(Tune.payload(plain.table()).depth() >= 2,
                    flags + ": the table has nested calls");
            for (int depth : new int[] {1, 6, 12}) {
                Tune.Written tune = limited(dump, flags + " -d" + depth, ", at most "
                        + depth + (depth == 1 ? " call" : " calls") + " open at once");
                Tune.Payload payload = Tune.payload(tune.table());
                assertTrue(payload.depth() <= depth, () -> "D is " + payload.depth());
                if (depth < 12) {
                    assertEquals(depth == 6, Arrays.equals(plain.table(), tune.table()),
                            flags + " -d" + depth + ": the table without the flag");
                }
                assertArrayEquals(switch (payload.variant()) {
                    case Dtx.DTX5 -> org.dtx.Dtx4.write5(table, payload.unit(), payload.ring(), 0,
                            depth, payload.multiple());
                    case Dtx.DTX6 -> org.dtx.Dtx4.write6(table, payload.unit(), depth,
                            payload.multiple());
                    default -> Dtx7.write(table, Dtx7.Options.DEFAULT
                            .at(1, Tune.CHOOSE, Tune.REFILL).withDepth(depth)
                            .withPairs(flags.contains("-pairs")).withExtra(Tune.EXTRA, busy));
                }, tune.table(), flags + " -d" + depth + ": the table of DTX");
                Table rows = TuneFile.read(tune.file()).table();
                for (int c = 0; c < table.columns(); c++) {
                    assertArrayEquals(table.column(c), rows.column(c),
                            flags + " -d" + depth + ": column " + c);
                }
            }
        }
        for (String variant : List.of("3", "4")) {
            assertArrayEquals(limited(dump, "-dtx" + variant, "").file(),
                    limited(dump, "-dtx" + variant + " -d1", "  -d                     ignored:"
                            + " nested calls are those of DTX5 to DTX7, and the table is DTX"
                            + variant).file());
        }
    }

    /** The cycles of the player beside each advance, for a DTX7 table of this
     *  tune. */
    private static int[] busy(byte[] file) {
        return RowCycles.busy(Tune.packers(new Tune.Variant(Dtx.DTX7, 0), false, 0),
                TuneFile.read(file));
    }

    @Test
    void aColumnWithLongRefillsHasAnotherSlotThanTheLongRows() throws IOException {
        // Slot 0 has its refills in the calls for rows 0, 32 and so on. In
        // this tune effects start in some of these rows, and column 0 has the
        // longest refills. The packer therefore selects another slot for it,
        // also with -extra0. The file then has the bytes of the table in the
        // order of the columns (tools.md 4.9).
        byte[] dump = Files.readAllBytes(Path.of("ym/test/Digidrum preempt, built.ym"));
        Tune.Written tune = YmToYmxr.convert(dump, List.of("-extra0"), new Report()).written();
        byte[] plain = Dtx7.write(TuneFile.read(tune.file()).table(),
                Dtx7.Options.DEFAULT.at(1, Tune.CHOOSE, Tune.REFILL));
        Dtx7.Payload table = Dtx7.payload(tune.table());
        assertEquals(0, Dtx7.payload(plain).map()[0], "the slot in the order of the columns");
        assertNotEquals(0, table.map()[0], "the slot in this tune");
        assertEquals(plain.length, tune.table().length);
        // the size of each column in the report is that of its stream
        Tune.Payload payload = Tune.payload(tune.table());
        int streams = IntStream.range(0, payload.bytes().length).filter(payload::live)
                .map(c -> payload.bytes()[c]).sum();
        assertEquals(table.rows().bytes().length
                - Arrays.stream(table.rows().starts()).min().getAsInt(), streams);
    }

    @Test
    void theExtraBytesAreForDtx7() throws IOException {
        // -extraN is for DTX7 (tools.md 4.9). A table has at most N
        // thousandths more bytes than with -extra0. The report has a line if
        // the flag is passed.
        byte[] dump = Files.readAllBytes(Path.of("ym/test/Digidrum preempt, built.ym"));
        String ignored = "ignored: a shorter longest play call is DTX7's, and the table is DTX";
        for (String[] one : new String[][] {{"-dtx7", ""},
                {"-extra1", "at most 1 thousandth more bytes, for a shorter longest play call"},
                {"-dtx7 -extra25",
                    "at most 25 thousandths more bytes, for a shorter longest play call"},
                {"-dtx6 -extra25", ignored + "6"}, {"-dtx3 -extra0", ignored + "3"}}) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            YmToYmxr.convert(dump, List.of(one[0].split(" ")), report(out));
            String said = out.toString(StandardCharsets.UTF_8);
            assertEquals(!one[1].isEmpty(), said.contains("  -extra  "), said);
            assertTrue(said.lines().anyMatch(line -> line.endsWith(one[1])), said);
        }
        dump = Files.readAllBytes(Path.of("ym/test/Synergy Credits.ym"));
        byte[] least = YmToYmxr.convert(dump, List.of("-extra0"), new Report()).written().table();
        byte[] plain = YmToYmxr.convert(dump, List.of(), new Report()).written().table();
        assertTrue(plain.length > least.length
                && plain.length <= least.length + least.length / 100,
                () -> "a table of " + plain.length + " bytes, and " + least.length
                        + " with -extra0");
        assertArrayEquals(plain, YmToYmxr.convert(dump, List.of("-extra10"), new Report())
                .written().table(), "-extra10 is the default");
    }

    /** The tune of a dump with these flags. The report must have a line that
     *  ends with {@code line}. */
    private static Tune.Written limited(byte[] dump, String flags, String line)
            throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Tune.Written tune = YmToYmxr.convert(dump, List.of(flags.split(" ")), report(out))
                .written();
        String said = out.toString(StandardCharsets.UTF_8);
        assertTrue(said.lines().anyMatch(one -> one.endsWith(line)), flags + ": " + said);
        return tune;
    }

    @Test
    void theReportHasTwoRingsAPage() throws IOException {
        // -pairs is for DTX7. The report has the line of the flag, and the
        // heading of the table ends with the rings if there are two in a page
        // (tools.md 4.5, 4.9).
        byte[] dump = Files.readAllBytes(Path.of("ym/test/Digidrum preempt, built.ym"));
        String yes = "yes: two rings in a page of 256 bytes, if they are 128 bytes or less";
        String ignored = "ignored: two rings in a page are DTX7's, and the table is DTX";
        for (String[] one : new String[][] {{"-dtx7 -m128", "", ""},
                {"-dtx7 -m128 -pairs", yes, "two"}, {"-dtx7 -m160 -pairs", yes, ""},
                {"-dtx6 -pairs", ignored + "6", ""}, {"-dtx3 -pairs", ignored + "3", ""}}) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            YmToYmxr.convert(dump, List.of(one[0].split(" ")), report(out));
            String said = out.toString(StandardCharsets.UTF_8);
            assertEquals(!one[1].isEmpty(), said.contains("  -pairs  "), said);
            assertTrue(said.contains(one[1]), said);
            assertEquals(!one[2].isEmpty(), said.lines().anyMatch(line ->
                    line.startsWith("the table: ") && line.endsWith(", two rings a page")), said);
        }
    }

    @Test
    void pairsPacksForAReaderOfOneTune() throws IOException {
        // With pairs, the table is the one that DTX packs with that option
        // and with the bytes of the shorter reader, and the state block is that of the image for it. Up to a ring of
        // 128 bytes that image has two rings in a page, and the state block
        // is smaller (tools.md 4.2). The rows of the table are the same.
        byte[] dump = Files.readAllBytes(Path.of("ym/test/Digidrum preempt, built.ym"));
        for (int ring : new int[] {Tune.CHOOSE, 64, 96, 128, 160, 256}) {
            List<String> flags = new ArrayList<>(List.of("-dtx7"));
            if (ring != Tune.CHOOSE) {
                flags.add("-m" + ring);
            }
            Tune.Written plain = YmToYmxr.convert(dump, flags, new Report()).written();
            flags.add("-pairs");
            Tune.Written paired = YmToYmxr.convert(dump, flags, new Report()).written();
            assertFalse(plain.pairs());
            assertTrue(paired.pairs());
            Table table = TuneFile.read(plain.file()).table();
            Table other = TuneFile.read(paired.file()).table();
            for (int c = 0; c < table.columns(); c++) {
                assertArrayEquals(table.column(c), other.column(c), flags + ": column " + c);
            }
            assertArrayEquals(Dtx7.write(table, Dtx7.Options.DEFAULT.at(1, ring, Tune.REFILL)
                    .withPairs(true).withExtra(Tune.EXTRA, busy(plain.file()))
                    .withShorter(org.dtx.Packager.shorter(1, Tune.REFILL))), paired.table(),
                    flags + ": the table of DTX");
            int state = Tune.state(paired.table(), true);
            int shared = Tune.state(paired.table(), false);
            int at = Tune.payload(paired.table()).ring();
            assertEquals(Tune.getLong(org.dtx.Packager.pairedImage(paired.table()),
                    Bound.FORMAT_AT + Bound.FORMAT_STATE_AT), state, flags.toString());
            assertTrue(ring == Tune.CHOOSE || at == ring, flags + ": the ring is " + at);
            assertEquals(at <= 128, state < shared, flags + ": the state block has " + state
                    + " bytes, and " + shared + " with one ring in a page");
        }
    }

    @Test
    void pairsIsForACallWithOneTune() {
        // A file of one tune has the player for that tune alone. The tunes of
        // a set share a state block, and are packed without pairs (tools.md
        // 4.9).
        org.ymxs.tool.Tool tool = org.ymxs.tool.Tool.of("ymxs-to-ymxr", new ArrayList<>());
        for (String[] one : new String[][] {{"-dtx7", "false", "true"},
                {"-dtx7 -pairs", "true", "true"}, {"-dtx6 -pairs", "false", "false"}}) {
            Ymxs.Packing packing = Ymxs.Packing.of(tool, List.of(one[0].split(" ")));
            assertEquals(one[1], "" + packing.shared(1).variant().pairs(), one[0]);
            assertEquals(one[2], "" + packing.alone().shared(1).variant().pairs(), one[0]);
            assertFalse(packing.shared(2).variant().pairs(), one[0]);
            assertFalse(packing.alone().shared(2).variant().pairs(), one[0]);
        }
    }

    @Test
    void oneDtx7TuneHasTwoRingsInAPage() {
        // A DTX7 tune with a ring of 128 bytes or less has a reader with two
        // rings in a page if that reader is for this tune alone: in a bound
        // tune, and in an SNDH file of one tune. The stride in the format
        // block is then 128, and the state block is smaller. In a set, in a
        // host player and in a host tune there is one ring in a page, and the
        // stride is 256 (SPEC.md 3.3.3).
        int strideAt = Bound.FORMAT_AT + Bound.FORMAT_STRIDE_AT;
        byte[] built = BuiltTunes.deferred().file();
        for (int unit = 1; unit <= 2; unit++) {
            for (int ring : new int[] {64, 96, 128, 160, 256}) {
                String at = "unit " + unit + ", a ring of " + ring;
                byte[] table = Dtx7.write(TuneFile.read(built).table(),
                        Dtx7.Options.DEFAULT.at(unit, ring, Tune.REFILL));
                byte[] tune = Tune.withTable(built, table);
                boolean two = ring <= 128;
                String shape = "DTX7 at unit " + unit + ", values of 1";
                int shared = Tune.state(table, false);
                int alone = Tune.state(table, true);
                assertEquals(two, alone < shared, at);
                byte[] bound = Bound.of(tune);
                byte[] image = Arrays.copyOfRange(bound, Tune.getLong(bound, Bound.IMAGE_AT),
                        bound.length);
                assertEquals(two ? 128 : 256, Tune.getLong(image, strideAt), at);
                assertEquals(alone, Tune.getLong(bound, Bound.STATE_AT), at);
                Bound.Set one = Bound.of(List.of(tune));
                assertArrayEquals(image, one.images().get(0), at);
                assertEquals(List.of(shape + (two ? ", two rings a page" : "")), one.shapes());
                assertEquals(alone, Tune.getLong(one.tunes().get(0), Bound.STATE_AT), at);
                Bound.Set set = Bound.of(List.of(tune, tune));
                assertEquals(256, Tune.getLong(set.images().get(0), strideAt), at);
                assertEquals(List.of(shape), set.shapes());
                assertEquals(shared, Tune.getLong(set.tunes().get(1), Bound.STATE_AT), at);
                byte[] host = Host.tune(tune, Claims.Fill.NONE);
                assertEquals(Tune.align(shared), Tune.getLong(host, Host.TUNE_MEMORY_AT), at);
                Host.Player player = Host.player(List.of(tune), new Sndh.Options("", null, null,
                        false, false, Sndh.Ticks.CHOSEN, Sndh.Asked.CHOSEN, true, null,
                        Claims.Fill.NONE, false, false));
                assertEquals(256, Tune.getLong(player.file(),
                        Tune.getLong(player.file(), Host.READER_AT) + strideAt), at);
                assertEquals(Tune.getLong(player.file(), Host.PLAYER_MEMORY_AT)
                        + Tune.align(shared), player.workspace(), at);
            }
        }
    }

    /** A structure whose rows only set R0, so one column is live. */
    static String oneLive() {
        return "{\"format\": \"ymxs\", \"version\": 5, \"tunes\": [{\"title\": \"R0\","
                + " \"composer\": \"\", \"writer\": \"\", \"rate\": 50, \"rows\": 320,"
                + " \"repeat\": 0, \"sources\": [], \"registers\": {\"r0\": "
                + IntStream.range(0, 320).map(row -> 1 + row * row % 15).boxed().toList()
                + "}}]}";
    }

    /** A structure with two registers that change, for a table with many
     *  calls open at once. It has 21 phrases of random values. Each has the
     *  one before it inside, between 24 other values and 24 more, so the last
     *  can be a call in a call for each phrase before it. */
    static String nested() {
        Random random = new Random(1);
        return "{\"format\": \"ymxs\", \"version\": 5, \"tunes\": [{\"title\": \"nested\","
                + " \"composer\": \"\", \"writer\": \"\", \"rate\": 50, \"rows\": " + NESTED_ROWS
                + ", \"repeat\": 0, \"sources\": [], \"registers\": {\"r0\": "
                + phrases(random) + ", \"r2\": " + phrases(random) + "}}]}";
    }

    /** The rows of {@link #nested}. */
    static final int NESTED_ROWS = 11088;

    private static List<Integer> phrases(Random random) {
        List<Integer> phrase = new ArrayList<>(random.ints(48, 0, 256).boxed().toList());
        List<Integer> rows = new ArrayList<>(phrase);
        while (rows.size() < NESTED_ROWS) {
            phrase.addAll(0, random.ints(24, 0, 256).boxed().toList());
            phrase.addAll(random.ints(24, 0, 256).boxed().toList());
            rows.addAll(phrase);
        }
        return rows;
    }

    /** The sample is the output of the command in its README. Where a change
     *  of the writer has other bytes for it, write the file again. */
    @Test
    void theSampleWithSquareSyncIsTheOutputOfTheTool() throws IOException {
        Path sample = Path.of("ym/square-sync");
        List<String> flags = new ArrayList<>(List.of("-dtx3"));
        assertTrue(Files.readString(sample.resolve("README.md"))
                .contains("`bin/ymxs-to-ymxr -dtx3 < square-sync.json`"), "the command");
        org.ymxs.tool.Tool tool = org.ymxs.tool.Tool.of("ymxs-to-ymxr", flags, Ymxs.PACKING);
        assertArrayEquals(Files.readAllBytes(sample.resolve("square-sync.ymxr")),
                Ymxs.tuneFiles("test", tool, org.ymxs.Text.read(Files.readString(
                        sample.resolve("square-sync.json"))), Ymxs.Packing.of(tool, flags),
                        report(new ByteArrayOutputStream())).get(0));
    }

    @Test
    void oneLiveColumnHasOneRingInAPage() {
        // With one live column, the state block for two rings in a page is
        // larger than that for one (DTX, abi.md 3). A tune with such a table
        // therefore has the reader with one ring in a page, for every ring
        // and also with pairs.
        for (String ring : List.of("", "-m64", "-m128")) {
            List<String> flags = new ArrayList<>(List.of("-dtx7", "-pairs", ring));
            flags.remove("");
            ByteArrayOutputStream said = new ByteArrayOutputStream();
            org.ymxs.tool.Tool tool = org.ymxs.tool.Tool.of("ymxs-to-ymxr", flags,
                    Ymxs.PACKING);
            byte[] file = Ymxs.tuneFiles("ymxs-to-ymxr", tool, org.ymxs.Text.read(oneLive()),
                    Ymxs.Packing.of(tool, flags), report(said)).get(0);
            byte[] table = TuneFile.read(file).packed();
            assertEquals(1, Tune.payload(table).live(), ring);
            int state = Tune.state(table, false);
            assertEquals(state, Tune.state(table, true), ring);
            assertTrue(Tune.getLong(org.dtx.Packager.pairedImage(table),
                    Bound.FORMAT_AT + Bound.FORMAT_STATE_AT) >= state, ring);
            Bound.Set one = Bound.of(List.of(file));
            assertEquals(256, Tune.getLong(one.images().get(0),
                    Bound.FORMAT_AT + Bound.FORMAT_STRIDE_AT), ring);
            assertEquals(state, Tune.getLong(one.tunes().get(0), Bound.STATE_AT), ring);
            assertEquals(List.of("DTX7 at unit 1, values of 1"), one.shapes(), ring);
            assertFalse(said.toString(StandardCharsets.UTF_8).contains(Tune.TWO_RINGS), ring);
        }
    }

    /** A report that prints to {@code out}. */
    private static Report report(ByteArrayOutputStream out) {
        return new Report(true, new PrintStream(out, true, StandardCharsets.UTF_8));
    }

    @Test
    void aDtx7TableOfATuneHasOneRefillAndASlotForEachColumn() throws IOException {
        // A DTX7 table of a tune has refills of 32 bytes and a slot for each
        // live column, and the size of a column in the report is that of its
        // stream (SPEC.md 3.3.3).
        byte[] table = YmToYmxr.convert(Files.readAllBytes(Path.of("ym/test/Digidrum"
                + " preempt, built.ym")), List.of("-dtx7"), new Report()).written().table();
        Tune.Payload payload = Tune.payload(table);
        Dtx7.Payload dtx7 = Dtx7.payload(table);
        assertEquals(Tune.REFILL, dtx7.rows().refill());
        assertEquals(dtx7.slots().length, payload.live(), "a slot for each live column");
        assertEquals(dtx7.rows().bytes().length
                - Arrays.stream(dtx7.rows().starts()).min().getAsInt(),
                Arrays.stream(payload.bytes()).filter(bytes -> bytes >= 0).sum(),
                "the streams of the columns are all bytes from the first one on");
        for (Map.Entry<String, byte[]> one : unplayable().entrySet()) {
            assertEquals(one.getKey(), assertThrows(IllegalArgumentException.class,
                    () -> TuneFile.read(one.getValue())).getMessage());
        }
    }

    /** Tune files with a DTX7 table that a tune cannot have, by the message of
     *  the reader: one with refills of 16 bytes, and one with R0 and R1 in a
     *  group (SPEC.md 3.3.3). ParityTest reads them in both trees. */
    static Map<String, byte[]> unplayable() throws IOException {
        byte[] file = YmToYmxr.convert(Files.readAllBytes(Path.of("ym/test/Digidrum"
                + " preempt, built.ym")), List.of("-dtx7"), new Report()).written().file();
        Table table = TuneFile.read(file).table();
        Dtx7.Options options = Dtx7.Options.DEFAULT;
        Map<String, byte[]> out = new LinkedHashMap<>();
        out.put("the table has refills of 16 bytes, and a tune's DTX7 table has refills of 32"
                + " (SPEC.md 3.3.3)", Tune.withTable(file, Dtx7.write(table,
                options.at(1, Tune.CHOOSE, 16))));
        out.put("the table has columns in groups, and in a tune's DTX7 table each live column"
                + " has a slot (SPEC.md 3.3.3)", Tune.withTable(file, Dtx7.write(table,
                options.at(1, Tune.CHOOSE, Tune.REFILL)
                        .withGroups(List.of(new int[] {0, 1})))));
        return out;
    }

    @Test
    void aSetOf30And34ColumnsInDtx7SharesOneImage() {
        // The period of a DTX7 table is the rows of a refill, so tables of 30
        // and 34 columns share an image (SPEC.md 3.3.3).
        for (int unit = 1; unit <= 2; unit++) {
            List<byte[]> files = new ArrayList<>();
            for (byte[] file : List.of(BuiltTunes.deferred().file(),
                    BuiltTunes.mapped().file())) {
                files.add(Tune.withTable(file, Dtx7.write(TuneFile.read(file).table(),
                        Dtx7.Options.DEFAULT.at(unit, Tune.CHOOSE, Tune.REFILL))));
            }
            Bound.Set set = Bound.of(files);
            assertEquals(List.of("DTX7 at unit " + unit + ", values of 1"), set.shapes());
            assertArrayEquals(new int[] {0, 0}, set.image());
            Bound.Set one = Front.oneReader(set, files);
            assertEquals(1, one.images().size());
            assertArrayEquals(new int[] {32, 32}, one.periods());
        }
    }

    @Test
    void thePeriodFlagSetsThePayloadsMultipleAndItsPeriod() throws IOException {
        // -periodQ writes Q into the payload in DTX3 to DTX6 (tools.md 4.10).
        // The period of the table is then the smallest one of at least Q C
        // rows, which the format block of the image records, and the ring has
        // at least two periods. The default is -period1, and every table must
        // have the same rows after unpacking.
        byte[] dump = Files.readAllBytes(Path.of("ym/test/DBA 5.ym"));
        for (List<String> variant : List.of(List.of("-dtx3"), List.of("-dtx4"),
                List.of("-dtx5"), List.of("-dtx6"))) {
            byte[] plain = YmToYmxr.convert(dump, variant, new Report()).written().file();
            TuneFile first = TuneFile.read(plain);
            int columns = first.table().columns();
            for (int multiple : Tune.MULTIPLES) {
                List<String> flags = new ArrayList<>(variant);
                flags.add("-period" + multiple);
                byte[] file = YmToYmxr.convert(dump, flags, new Report()).written().file();
                if (multiple == 1) {
                    assertArrayEquals(plain, file, variant + ": -period1 is the default");
                }
                TuneFile read = TuneFile.read(file);
                Tune.Payload payload = Tune.payload(read.packed());
                // in DTX6, a period must also be a divisor of 256
                int period = Tune.period(columns, YmToYmxr.UNIT, multiple);
                if (payload.variant() == Dtx.DTX6) {
                    period = Integer.highestOneBit(period - 1) << 1;
                }
                String at = variant + " -period" + multiple;
                assertEquals(multiple, payload.multiple(), at + ": the payload's multiple");
                assertEquals(period, Tune.getWord(org.dtx.Packager.image(read.packed()),
                        Bound.FORMAT_AT + 14), at + ": the format block's period");
                assertEquals(0, payload.ring() % period, at + ": the ring " + payload.ring());
                assertTrue(payload.ring() >= 2 * period, at + ": the ring " + payload.ring());
                for (int c = 0; c < columns; c++) {
                    assertArrayEquals(first.table().column(c), read.table().column(c),
                            at + ": column " + c);
                }
                List<Tune.Written> set = SetRings.ofFiles(List.of(file), Tune.packers(
                        Ymxs.Packing.variant(variant), false, 0), Tune.CHOOSE, new Report());
                assertEquals(multiple, Tune.payload(set.get(0).table()).multiple(),
                        at + ": a set packs again at the payload's multiple");
                if (multiple > 1) {
                    // the image has the period, so a set with two multiples
                    // needs two images (BINARIES.md 1.4)
                    Bound.Set two = Bound.of(List.of(plain, file));
                    assertEquals(2, two.images().size(), at + ": " + two.shapes());
                    assertTrue(two.shapes().get(1).contains(", period multiple " + multiple),
                            at + ": " + two.shapes());
                }
            }
        }
    }

    @Test
    void aVariantFlagOtherThanTheFiveIsAWrongCall() {
        for (String flag : List.of("-dtx2", "-dtx3x", "-dtx440", "-dtx8", "-dtx7x", "-cap",
                "-capx", "-cap65536", "-cap-1", "-pairsx", "-d", "-dx", "-d0", "-d256",
                "-d-1", "-extra", "-extrax", "-extra-1", "-extra1001")) {
            assertThrows(IllegalArgumentException.class,
                    () -> Ymxs.Packing.variant(List.of("-dtx4", flag)), flag);
        }
        assertEquals(new Tune.Variant(Dtx.DTX7, 0), Ymxs.Packing.variant(List.of()));
        assertEquals(Tune.DTX3, Ymxs.Packing.variant(List.of("-dtx4", "-cap9", "-dtx3")));
        assertEquals(new Tune.Variant(Dtx.DTX4, 0), Ymxs.Packing.variant(List.of("-dtx4")));
        assertEquals(new Tune.Variant(Dtx.DTX4, 65535),
                Ymxs.Packing.variant(List.of("-cap65535", "-dtx4")));
        assertEquals(new Tune.Variant(Dtx.DTX5, 0), Ymxs.Packing.variant(List.of("-dtx5")));
        assertEquals(new Tune.Variant(Dtx.DTX5, 9),
                Ymxs.Packing.variant(List.of("-dtx5", "-cap9")));
        assertEquals(new Tune.Variant(Dtx.DTX4, 0),
                Ymxs.Packing.variant(List.of("-dtx5", "-dtx4")));
        assertEquals(new Tune.Variant(Dtx.DTX6, 0), Ymxs.Packing.variant(List.of("-dtx6")));
        assertEquals(new Tune.Variant(Dtx.DTX6, 0),
                Ymxs.Packing.variant(List.of("-dtx5", "-cap9", "-dtx6")));
        assertEquals(new Tune.Variant(Dtx.DTX5, 9),
                Ymxs.Packing.variant(List.of("-dtx6", "-cap9", "-dtx5")));
        assertEquals(new Tune.Variant(Dtx.DTX7, 0), Ymxs.Packing.variant(List.of("-dtx7")));
        assertEquals(new Tune.Variant(Dtx.DTX7, 0),
                Ymxs.Packing.variant(List.of("-dtx7", "-cap9")));
        assertEquals(new Tune.Variant(Dtx.DTX7, 0).withPairs(true),
                Ymxs.Packing.variant(List.of("-pairs", "-dtx7")));
        assertEquals(new Tune.Variant(Dtx.DTX6, 0),
                Ymxs.Packing.variant(List.of("-dtx7", "-pairs", "-dtx6")));
        assertEquals(Tune.DTX3, Ymxs.Packing.variant(List.of("-pairs", "-dtx3")));
        assertEquals(new Tune.Variant(Dtx.DTX5, 9, 3, false, 0),
                Ymxs.Packing.variant(List.of("-dtx5", "-cap9", "-d3")));
        assertEquals(new Tune.Variant(Dtx.DTX6, 0, 255, false, 0),
                Ymxs.Packing.variant(List.of("-d255", "-dtx6")));
        assertEquals(new Tune.Variant(Dtx.DTX7, 0, 1, false, Tune.EXTRA),
                Ymxs.Packing.variant(List.of("-d4", "-dtx7", "-d1")));
        assertEquals(new Tune.Variant(Dtx.DTX7, 0, Dtx4.DEPTH, false, 1000),
                Ymxs.Packing.variant(List.of("-extra1000", "-dtx7")));
        assertEquals(new Tune.Variant(Dtx.DTX7, 0, Dtx4.DEPTH, false, 0),
                Ymxs.Packing.variant(List.of("-extra5", "-extra0")));
        assertEquals(Tune.DTX3, Ymxs.Packing.variant(List.of("-dtx3", "-extra5")));
        assertEquals(new Tune.Variant(Dtx.DTX4, 0),
                Ymxs.Packing.variant(List.of("-dtx4", "-d3")));
        assertEquals(Tune.DTX3, Ymxs.Packing.variant(List.of("-dtx3", "-d3")));
    }

    @Test
    void aSecondsOfSearchIsTakenAndAnythingElseIsNot() throws IOException {
        // -copiesS continues the search for S seconds after the first passes.
        // The flag is for the packer. The tool must read the number itself
        // and report an error if it is wrong, instead of using a default.
        byte[] dump = Files.readAllBytes(Path.of("ym/test/Big - Samantha Fox Strip Poker 6.ym"));
        byte[] searched = YmToYmxr.convert(dump, List.of("-copies0"), new Report())
                .written().file();
        assertArrayEquals(YmToYmxr.convert(dump, List.of("-copies"), new Report()).written()
                .file(), searched, "-copies0 is -copies, the opening passes alone");
        assertThrows(NumberFormatException.class,
                () -> YmToYmxr.convert(dump, List.of("-copiesnow"), new Report()),
                "a search of what is not a number is rejected");
    }

    @Test
    void aSquareChangedUnderARunningTimerMovesNoPlace() throws IOException {
        // A row that starts a source sets bit 6 of the control column if the
        // timer is stopped, and bit 5 except if a square replaces a square on
        // the same target (SPEC.md 6, rule 5). In Synergy Credits, effect 1
        // starts in row 12 while its timer is stopped. In row 36 it starts
        // another source with another count, while the timer runs. The new
        // count is loaded when the current one reaches zero (1.9), so the
        // pitch changes but not the phase. That row does not change the place
        // either, so there is a whole period between its two ticks.
        byte[] dump = Files.readAllBytes(Path.of("ym/test/Synergy Credits.ym"));
        Table table = TuneFile.read(YmToYmxr.convert(dump, List.of(), new Report())
                .written().file()).table();
        int t = Columns.EFFECT + 4;
        int t2 = Columns.EFFECT;
        assertEquals(0x80 | 10, table.column(t)[12] & 0xFF, "row 12 sets effect 1 to R10");
        assertEquals(0x80 | 3, table.column(t + 1)[12] & 0xFF, "row 12 starts source 3");
        assertEquals(0x80 | Columns.TIMER_RESET | Columns.PLACE_RESET | 5,
                table.column(t + 2)[12] & 0xFF, "row 12 starts the stopped timer");
        assertEquals(0xE7, table.column(t + 3)[12] & 0xFF, "row 12's count");
        assertEquals(0x80 | 1, table.column(t + 1)[36] & 0xFF, "row 36 starts source 1");
        assertEquals(0x80 | 5, table.column(t + 2)[36] & 0xFF,
                "row 36 starts the source without stopping the timer or moving the place");
        assertEquals(0xEB, table.column(t + 3)[36] & 0xFF, "row 36's count");
        // In row 1944 the source column of effect 0 is 0, and row 1950 starts
        // a square on the target of the last one. The timer was stopped, so
        // the row sets it up. The rows between them do not change the place,
        // so the row leaves bit 5 clear, and the tick reads the row where the
        // last square stopped (1.9).
        assertEquals(0x80, table.column(t2 + 1)[1944] & 0xFF, "row 1944 stops effect 0");
        assertEquals(0x80 | Columns.TIMER_RESET | 2, table.column(t2 + 2)[1950] & 0xFF,
                "row 1950 programs the timer and moves no place");
        // In this tune, every start on the two effects is a square. If the
        // one before it was a square on the same target, it does not change
        // the place, also if the effect stopped between them.
        for (int i = 0; i < 2; i++) {
            byte[] target = table.column(Columns.EFFECT + 4 * i);
            byte[] source = table.column(Columns.EFFECT + 4 * i + 1);
            byte[] control = table.column(Columns.EFFECT + 4 * i + 2);
            int target0 = -1;
            int last = -2;
            int unmoved = 0;
            for (int f = 0; f < table.rows(); f++) {
                if ((target[f] & 0x80) != 0) {
                    target0 = target[f] & 0x7F;
                }
                if ((source[f] & 0xFF) > 0x80) {
                    int want = target0 == last ? 0 : Columns.PLACE_RESET;
                    assertEquals(want, control[f] & Columns.PLACE_RESET,
                            "row " + f + " starts effect " + i + " on the wrong place bit");
                    unmoved += want == 0 ? 1 : 0;
                    last = target0;
                }
            }
            assertTrue(unmoved > 100, "effect " + i + " moves no place on "
                    + unmoved + " starts");
        }
    }

    @Test
    void aSidVoiceIsTwoRowsAndABuzzerOne() throws IOException {
        YmDump.Song song = YmDump.read(Files.readAllBytes(Path.of("ym/test/Retrigger retune, built.ym")));
        Sounds sounds = new Sounds(song);
        List<Table> sources = TuneFile.read(YmToYmxr.convert(Files.readAllBytes(
                Path.of("ym/test/Retrigger retune, built.ym")), List.of(), new Report()).written()
                .file()).sources();
        int buzzers = 0;
        for (int f = 0; f < song.frames(); f++) {
            for (Effects.Slot slot : Effects.of(song, f)) {
                if (slot.kind() == Effects.BUZZER) {
                    buzzers++;
                    Sources.Source sound = java.util.Objects.requireNonNull(sounds.of(slot));
                    assertEquals(13, slot.target());
                    assertEquals(1, sound.rows());
                    assertEquals(0, sound.repeat());
                    assertEquals(Sources.MARK | (slot.data() & 15),
                            sound.columns()[0][0] & 0xFF);
                    assertTrue(sources.stream().anyMatch(one -> Sounds.same(one, sound)),
                            "the file has the source of frame " + f);
                }
            }
        }
        assertTrue(buzzers > 0, "the tune has a sync buzzer");
        Sources.Source sid = java.util.Objects.requireNonNull(sounds.of(
                new Effects.Slot(Effects.SID, 0, 8, 9, 1, 100)));
        assertEquals(2, sid.rows());
        assertEquals(9, sid.columns()[0][0], "the loud half, which the first tick writes");
        assertEquals(Sources.MARK, sid.columns()[0][1] & 0xFF);
        assertEquals(0, sid.repeat());
    }

    /**
     * A count of 0 means 256 for the MFP, so the number of frames of a source
     * that plays once must be calculated with 256 (SPEC.md 1.9.1, 6.4; YMXS,
     * SPEC.md 6.4, counted(C)). The calculation once used 0, so that a drum
     * with this count ended one frame after its start.
     */
    @Test
    void theReckoningReadsACountOf0AsTheCountTheTimerCounts() {
        assertEquals(Columns.duration(1000, 5, 256, 50), Columns.duration(1000, 5, 0, 50),
                "a count of 0 runs the frames a count of 256 runs");
        assertTrue(Columns.duration(1000, 5, 0, 50) > Columns.duration(1000, 5, 1, 50),
                "a count of 0 runs longer than a count of 1");
    }
}
