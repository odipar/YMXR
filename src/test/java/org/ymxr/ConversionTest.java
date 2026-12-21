package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.OptionalInt;
import java.util.stream.Stream;
import org.dtx.Dtx;
import org.dtx.Table;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.ymxs.ym.Dump;
import org.ymxs.ym.Read;

/**
 * Every tune under ym/test, converted, read back and replayed against the
 * dump it came from: the register a row leaves is the dump's, an effect
 * runs where the dump flags one, and a digidrum runs for the frames its
 * rows run.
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

    /** A YM3 dump built here: the four bytes of the format, then
     *  fourteen vectors of one register each. */
    private static byte[] ym3(String format, int frames, int loop) {
        byte[] data = new byte[4 + 14 * frames + (format.equals("YM3b") ? 4 : 0)];
        System.arraycopy(format.getBytes(java.nio.charset.StandardCharsets.US_ASCII), 0,
                data, 0, 4);
        for (int r = 0; r < 14; r++) {
            for (int frame = 0; frame < frames; frame++) {
                // a value that reads back as itself: four bits fit the
                // volume registers and the byte fits the rest
                data[4 + r * frames + frame] = (byte) ((r + frame) & 0x0F);
            }
        }
        if (format.equals("YM3b")) {
            Tune.putLong(data, data.length - 4, loop);
        }
        return data;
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

    /** A loop frame past the last row repeats the tune to row 0, and the
     *  tool notes it (YMXS, doc/tools.md 9.2). */
    @Test
    void aLoopFramePastTheLastRowRepeatsToRow0() {
        Report report = new Report();
        byte[] file = YmToYmxr.convert(ym3("YM3b", 8, 8), List.of(), report).written().file();
        assertEquals(0, TuneFile.read(file).table().repeat());
        assertEquals(List.of("the dump's loop frame 8 is past its last frame: the tune repeats"
                + " to row 0"), report.notes());
        assertEquals(List.of(), Check.of(ym3("YM3b", 8, 8)), "and the check reads the dump");
    }

    /** The repeat options of ym-to-ymxs: one a call, and a row of the
     *  dump. */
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
     * What the check reads of a converted dump, on a tune file changed
     * after the conversion: a source with another level is one the dump
     * does not flag, so the check is of the dump and not of the
     * converter's sources.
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
        // Thirty-one frames of a dump that repeats, cut to a tune that plays
        // once: a column of 31 bytes does not divide by a unit of 2 (DTX's
        // R5.6). SPEC.md 6 rule 6: a row that sets no column goes in at the
        // end, the table packs at unit 2, and the tool notes it.
        Dump.Song song = cut(31, 0);
        Report report = new Report();
        Schema.Made made = Schema.of(Padding.toUnit(
                tune(song, OptionalInt.empty()), 2, report).tune());
        Tune.Written written = Tune.write(made.columns(), made.sources(), song.playerHz(),
                2, BuiltTunes.RING, report);
        TuneFile tune = TuneFile.read(written.file());
        assertEquals(32, tune.table().rows(), "the frames and one row that sets no column");
        assertEquals(32, tune.table().repeat(), "a tune that plays once repeats at its row count");
        // the payload's byte 2 is k, the unit (DTX, SPEC.md 2.3)
        assertEquals(2, tune.packed()[Dtx.HEADER + 2] & 0xFF, "the table's unit");
        assertEquals(List.of("padded: 1 unset row at row 31, so the table packs at unit 2"),
                report.notes().stream().filter(n -> n.startsWith("padded")).toList(),
                "the tool says what it added: " + report.notes());
    }

    @Test
    void anOddRepeatRowIsPaddedBeforeIt() throws IOException {
        // A tune of 180 rows repeating to row 177: the repeat row does not
        // divide by 2, so a row goes in at 177 and the loop starts at 178.
        // The count, 181, then does not divide either, and the loop is three
        // rows, fewer than Padding.SHORT, so it is written twice: 184 rows.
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
        // the frame each row answers to: -1 for the added row, and the loop's
        // frames 177 to 179 twice over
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
        // 165 rows repeating to row 100: the loop is 65 rows, SHORT or more,
        // so a row that sets no column goes in at the end rather than the
        // loop being written again, and the frame it adds is one in 65.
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
        // 163 rows repeating to row 100: the loop is 63 rows, one under
        // SHORT, so it is written twice and the tune plays as it did.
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
        // 101 rows repeating to row 100 at unit 4: the loop of one row is
        // written until the count divides by 4, which is four times.
        Dump.Song song = cut(101, 100);
        Report report = new Report();
        Padding.Padded padded = Padding.toUnit(
                tune(song, OptionalInt.of(100)), 4, report);
        assertEquals(104, padded.tune().table().rows().size(), "100 rows and the loop's row four times");
        assertEquals(List.of("padded: the loop's 1 row written 4 times, so the table packs at unit 4"),
                report.notes().stream().filter(n -> n.startsWith("padded")).toList(),
                "one note: " + report.notes());
    }

    /** The first {@code frames} frames of Turrican - world 4-3 as a dump
     *  whose loop frame is {@code loop}. */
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
        // SPEC.md 3.1: a source is one, two or three columns of one byte,
        // the row shapes 2.1's procedures read, and a reader rejects another
        // shape as it rejects a tune of another version. The player reads a
        // source's rows a byte at a time from byte 16 of its table, so a
        // width of 2 read as this version reads it plays something else.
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
        // SPEC.md 3.3.4: a reader reads each offset against the file's
        // length before it reads bytes through it, and reads the table's
        // variant and shape, so a file written wrong is one line rather
        // than the exception a copy out of range throws at the caller.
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
        // the last source's offset, since the table ends where source 1
        // begins and a source 1 moved would be the table's line instead
        int count = file[Tune.COUNT_AT] & 0xFF;
        assertTrue(count > 1, "the tune has sources to move: " + count);
        byte[] source = file.clone();
        Tune.putLong(source, index + 4 * (count - 1), file.length + 4);
        // source N - 1 ends where source N begins, so the line is its
        // alone: the reader reports the first condition in the order of
        // SPEC.md 3.3.4's table
        int before = Tune.getLong(file, index + 4 * (count - 2));
        assertEquals("source " + (count - 1) + " is at " + before + " to "
                        + (file.length + 4) + ", and the file has " + file.length
                        + " bytes",
                assertThrows(IllegalArgumentException.class,
                        () -> TuneFile.read(source)).getMessage(),
                "a source past the file's end is read against its length");
        byte[] variant = file.clone();
        variant[tableAt + 3] = 1;
        assertEquals("the table is DTX1, and a tune's table is DTX3 to DTX6 (SPEC.md"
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
    }

    @Test
    void theCopiesFlagIsTakenAndStatedInTheTable() throws IOException {
        // -copies packs a live column with copies from its literal stream
        // where they pack it smaller, which packs a small ring far smaller
        // (DTX, SPEC.md 2.4). The payload's flags byte records it, and the
        // binder reads that byte to pick the reader that reads such a table,
        // so a table packed one way and read the other, which this separates.
        byte[] dump = Files.readAllBytes(Path.of("ym/test/DBA 5.ym"));
        byte[] plain = YmToYmxr.convert(dump, List.of(), new Report()).written().file();
        byte[] copies = YmToYmxr.convert(dump, List.of("-copies"), new Report())
                .written().file();
        assertEquals(0, TuneFile.read(plain).packed()[Dtx.HEADER + 3] & 1,
                "the default packs no copies");
        assertEquals(1, TuneFile.read(copies).packed()[Dtx.HEADER + 3] & 1,
                "-copies records them in the table");
        assertTrue(copies.length < plain.length, () -> "DBA 5 packs to " + copies.length
                + " bytes with copies and " + plain.length + " without");
    }

    @Test
    void theVariantFlagsPackTheTableAsDtx3ToDtx6() throws IOException {
        // -dtx3 is the default and packs the table as DTX3; -dtx4 packs it
        // as DTX4, -dtx5 as DTX5 and -dtx6 as DTX6, every live column a
        // MAAT stream, and each ignores -copies; -capT sets the cap T in
        // the payload under -dtx4 and -dtx5 (tools.md 4.9). A DTX6 table
        // packs through a ring of 256 bytes with a cap of 0, and ignores
        // -m and -cap. Each table unpacks to the same rows (SPEC.md 3.3.3).
        byte[] dump = Files.readAllBytes(Path.of("ym/test/DBA 5.ym"));
        byte[] plain = YmToYmxr.convert(dump, List.of(), new Report()).written().file();
        byte[] dtx3 = YmToYmxr.convert(dump, List.of("-dtx4", "-dtx3"), new Report())
                .written().file();
        byte[] dtx4 = YmToYmxr.convert(dump, List.of("-dtx4"), new Report()).written().file();
        byte[] copies = YmToYmxr.convert(dump, List.of("-dtx4", "-copies"), new Report())
                .written().file();
        byte[] capped = YmToYmxr.convert(dump, List.of("-dtx4", "-cap40"), new Report())
                .written().file();
        byte[] ignored = YmToYmxr.convert(dump, List.of("-cap40"), new Report())
                .written().file();
        assertArrayEquals(plain, dtx3, "-dtx3 is the default, the last flag named applies");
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
        for (int c = 0; c < three.table().columns(); c++) {
            assertArrayEquals(three.table().column(c), four.table().column(c),
                    "column " + c + " under DTX4");
            assertArrayEquals(three.table().column(c), five.table().column(c),
                    "column " + c + " under DTX5");
            assertArrayEquals(three.table().column(c), six.table().column(c),
                    "column " + c + " under DTX6");
        }
    }

    @Test
    void thePeriodFlagSetsThePayloadsMultipleAndItsPeriod() throws IOException {
        // -periodQ records Q in the payload under each variant, and the
        // table packs at the least period of Q C rows or more, which the
        // image's format block records, through a ring of two periods or
        // more; -period1 is the default, and every table unpacks to the
        // same rows (tools.md 4.10).
        byte[] dump = Files.readAllBytes(Path.of("ym/test/DBA 5.ym"));
        for (List<String> variant : List.of(List.<String>of(), List.of("-dtx4"),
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
                // a period under DTX6 divides 256 as well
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
                    // the period is an image's, so a set of two multiples
                    // has two images (BINARIES.md 1.4)
                    Bound.Set two = Bound.of(List.of(plain, file));
                    assertEquals(2, two.images().size(), at + ": " + two.shapes());
                    assertTrue(two.shapes().get(1).contains(", period multiple " + multiple),
                            at + ": " + two.shapes());
                }
            }
        }
    }

    @Test
    void aVariantFlagOtherThanTheFourIsAWrongCall() {
        for (String flag : List.of("-dtx2", "-dtx3x", "-dtx440", "-dtx7", "-dtx6x", "-cap",
                "-capx", "-cap65536", "-cap-1")) {
            assertThrows(IllegalArgumentException.class,
                    () -> Ymxs.Packing.variant(List.of("-dtx4", flag)), flag);
        }
        assertEquals(Tune.DTX3, Ymxs.Packing.variant(List.of()));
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
    }

    @Test
    void aSecondsOfSearchIsTakenAndAnythingElseIsNot() throws IOException {
        // -copiesS searches S seconds beyond the opening passes. The flag is
        // the packer's, so the tool reads the number and rejects what is not
        // one rather than packing at a default nobody asked for.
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
        // SPEC.md 6 rule 5: a row that sets the source column sets bit 6 of
        // the control column where the timer is stopped, and bit 5 unless
        // the source it starts is a square replacing a square on the same
        // target. Effect 1 of Synergy Credits starts on row 12, where
        // no source runs on its timer, and starts another source at another
        // count on row 36, where the timer has run since. The count row 36
        // writes loads when the running count reaches zero (1.9), so the
        // pitch moves and the phase remains; the row moves no place with it,
        // so its two ticks fall a whole period apart.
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
        // Effect 0's source column goes to 0 on row 1944 and row 1950 starts
        // a square on the target it last ran one on. The timer stopped, so
        // the row programs it; the rows between them moved no place, so the
        // row leaves bit 5 clear and the tick reads the row the square left
        // off at (1.9).
        assertEquals(0x80, table.column(t2 + 1)[1944] & 0xFF, "row 1944 stops effect 0");
        assertEquals(0x80 | Columns.TIMER_RESET | 2, table.column(t2 + 2)[1950] & 0xFF,
                "row 1950 programs the timer and moves no place");
        // Every start on this tune's two effects is a square, and one that
        // follows a square on the same target moves no place, whether or not
        // the effect ran between them.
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
     * A count of 0 is the 256 the MFP counts down, so the frames a source
     * that plays once runs for are reckoned from 256 (SPEC.md 1.9.1, 6.4;
     * YMXS, SPEC.md 6.4, which reads counted(C)). The reckoning read the
     * column as it is, so a drum started at a count of 0 ended a frame
     * after it began.
     */
    @Test
    void theReckoningReadsACountOf0AsTheCountTheTimerCounts() {
        assertEquals(Columns.duration(1000, 5, 256, 50), Columns.duration(1000, 5, 0, 50),
                "a count of 0 runs the frames a count of 256 runs");
        assertTrue(Columns.duration(1000, 5, 0, 50) > Columns.duration(1000, 5, 1, 50),
                "a count of 0 runs longer than a count of 1");
    }
}
