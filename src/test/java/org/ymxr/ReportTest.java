package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Tests what a tool reports: the report itself, the lines of progress of a
 * long run, and the figures of a conversion, which must be those of the file.
 * With {@code -silent} only the notes are printed. The report must never be
 * on standard output, which has the file.
 */
final class ReportTest {

    /** A report that writes into a buffer. */
    private record Caught(Report report, ByteArrayOutputStream buffer) {
        String said() {
            return buffer.toString(StandardCharsets.UTF_8);
        }
    }

    private static Caught caught(boolean says) {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        return new Caught(new Report(says, new PrintStream(buffer, true,
                StandardCharsets.UTF_8)), buffer);
    }

    @Test
    void aSilentReportPrintsNothingAndKeepsItsNotes() {
        Caught c = caught(false);
        c.report().say("a line");
        c.report().step("a step");
        c.report().row("a name", "its value");
        c.report().progress("read", 1, 2);
        c.report().note("a note");
        assertEquals("", c.said(), "a silent report prints no line");
        assertEquals(List.of("a note"), c.report().notes(), "and keeps the note for its caller");
        assertFalse(c.report().says());
    }

    @Test
    void aReportPrintsTheAccountAndSaysANoteWhereItHappened() {
        Caught c = caught(true);
        c.report().say("the tune file: 12 bytes");
        c.report().row("the table", "500 rows");
        c.report().note("packed at unit 1");
        assertEquals("""
                the tune file: 12 bytes
                  the table              500 rows
                  note: packed at unit 1
                """, c.said());
        assertEquals(List.of("packed at unit 1"), c.report().notes(),
                "a note said where it happened is a note still");
    }

    @Test
    void aRunThatEndsWithinASecondSaysNothingOfItsProgress() {
        Caught c = caught(true);
        for (int done = 1; done <= 400; done++) {
            c.report().progress("read", done, 400);
        }
        assertEquals("", c.said(), "400 steps in no time at all print no line");
    }

    @Test
    void aLongRunSaysHowFarThroughItIsOnceATenth() throws Exception {
        Caught c = caught(true);
        // A line of progress needs a tenth of the run and also a second since
        // the last line. The four steps below therefore print three lines and
        // not four, because the time starts with the report.
        for (int done = 1; done <= 4; done++) {
            Thread.sleep(1100);
            c.report().progress("read", done, 4);
        }
        assertEquals("""
                  read 1 of 4 (25%)
                  read 2 of 4 (50%)
                  read 3 of 4 (75%)
                  read 4 of 4 (100%)
                """, c.said());
    }

    @Test
    void theConversionSaysWhatItReadTookAndPacked() throws Exception {
        byte[] dump = Files.readAllBytes(Path.of("ym/test/Chambers of Shaolin 5 -"
                + " you blew it!.ym"));
        Caught c = caught(true);
        YmToYmxr.Converted converted = YmToYmxr.convert(dump, List.of("-dtx3"), c.report());
        String said = c.said();
        // all figures come from the conversion, so the test fails if they
        // change
        assertTrue(said.contains("YM6!: Chambers of Shaolin"), said);
        assertTrue(said.contains("500 at 50 Hz (0:10)"), said);
        assertTrue(said.contains("-k, the unit           " + YmToYmxr.UNIT + ", the default"),
                said);
        assertTrue(said.contains("-m, the ring           the one the writer chooses, the default"),
                said);
        assertTrue(said.contains("the table: " + Columns.C + " columns of 500 rows, "
                + Columns.C * 500 + " bytes"), said);
        assertTrue(said.contains("the file " + converted.written().file().length + " bytes"),
                said);
        for (int c1 = 0; c1 < Columns.C; c1++) {
            assertTrue(said.contains("  " + Tune.name(c1) + " "),
                    "no row for column " + c1 + " in " + said);
        }
    }

    @Test
    void theTableOfAMappedTuneIsReportedAtItsThirtyFourColumns() {
        // the report of the packing has the number of columns of the table,
        // so a table of version 10 also has a row for each mapping column
        Caught c = caught(true);
        Tune.Written written = BuiltTunes.mapped(c.report());
        String said = c.said();
        assertTrue(said.contains("the table: " + Columns.MAPPED + " columns of 48 rows, "
                + Columns.MAPPED * 48 + " bytes"), said);
        assertTrue(said.contains("packed " + Columns.MAPPED * 48 + " bytes into "
                + written.table().length + " "), said);
        for (int i = 0; i < 4; i++) {
            assertTrue(said.contains("  effect " + i + " mapping "), "no row for the mapping"
                    + " of effect " + i + " in " + said);
        }
        assertEquals("effect 0 mapping", Tune.name(Columns.MAPPING));
        assertEquals("effect 3 mapping", Tune.name(Columns.MAPPED - 1));
        assertEquals("effect 3 timer count", Tune.name(Columns.C - 1));
    }

    @Test
    void theConverterReadsTheSilentFlagAndWritesTheSameFileEitherWay() throws Exception {
        byte[] dump = Files.readAllBytes(Path.of("ym/test/Chambers of Shaolin 5 -"
                + " you blew it!.ym"));
        Caught silent = caught(false);
        Caught saying = caught(true);
        // Every tool has -silent, and a tool that runs the converter passes
        // it on. The report must not change the file.
        YmToYmxr.Converted with = YmToYmxr.convert(dump, List.of(YmToYmxr.SILENT),
                silent.report());
        YmToYmxr.Converted said = YmToYmxr.convert(dump, List.of(), saying.report());
        assertEquals(said.said(), with.said());
        assertArrayEquals(said.written().file(), with.written().file(),
                "a reporting conversion writes the file a silent one writes");
        assertEquals("", silent.said(), "the flag it names leaves the output empty");
        assertFalse(saying.said().isEmpty(), "and without it the account is reported");
        assertFalse(new Report().says(), "the report a library caller passes is silent");
    }

    @Test
    void theSourcesAndTheFlagsAskedForAreSaid() throws Exception {
        byte[] dump = Files.readAllBytes(Path.of("ym/test/Turrican 2 -"
                + " world completed 1.ym"));
        Caught c = caught(true);
        YmToYmxr.convert(dump, List.of("-dtx3", "-k1", "-m1920", "-r10"), c.report());
        String said = c.said();
        // the report has the flags as they were passed, and the number of
        // sources of each kind with their rows
        assertTrue(said.contains("the flags: -dtx3 -k1 -m1920 -r10"), said);
        assertTrue(said.contains("-k, the unit           1, asked for"), said);
        assertTrue(said.contains("-m, the ring           1920 bytes, asked for"), said);
        assertTrue(said.contains("-r, the repeat row     10, asked for"), said);
        assertTrue(said.contains("digidrums"), "the dump's digidrums are said: " + said);
        assertTrue(said.contains("the sources: "), said);
    }

    @Test
    void everyColumnsPackedBytesAreTheBytesInTheFile(@TempDir Path work) throws Exception {
        byte[] dump = Files.readAllBytes(Path.of("ym/test/Chambers of Shaolin 5 -"
                + " you blew it!.ym"));
        Caught c = caught(true);
        byte[] file = YmToYmxr.convert(dump, List.of("-dtx3"), c.report()).written().file();
        // The report has a row for each column, and the file has the offset
        // of the streams of each column that changes, and the value of each
        // constant one. The two are compared (DTX, SPEC.md 2.4).
        byte[] table = TuneFile.read(file).packed();
        org.dtx.Dtx3.Payload payload = org.dtx.Dtx3.payload(table);
        String said = c.said();
        for (int i = 0; i < Columns.C; i++) {
            String row = payload.live(i)
                    ? String.format(Locale.ROOT, "  %-22s %7d -> %6d bytes", Tune.name(i), 500,
                            payload.bytes(payload.map()[i], table.length - org.dtx.Dtx.HEADER))
                    : String.format(Locale.ROOT, "  %-22s %7d -> constant %d", Tune.name(i), 500,
                            payload.constants()[i]);
            assertTrue(said.contains(row), "no row " + row + " in " + said);
        }
        Files.write(work.resolve("t.ymxr"), file);
    }

    /** The report of ymxr-multi (tools.md 11.3): the packing of each tune,
     *  with the ring that was chosen for the set, then a header for the set
     *  with the size of the tables in the file and of the largest state
     *  block, and then the summary. */
    @Test
    void aSetReportsEachTunesRingAndTheSetsTablesAndStateBlock(@TempDir Path work)
            throws Exception {
        List<String> names = List.of("DBA 2.ym", "Synergy Credits.ym");
        String[] files = new String[names.size()];
        for (int i = 0; i < names.size(); i++) {
            Path at = work.resolve(i + ".ymxr");
            Files.write(at, YmToYmxr.convert(Files.readAllBytes(Path.of("ym/test", names.get(i))),
                    List.of("-dtx3"), new Report()).written().file());
            files[i] = at.toString();
        }
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        ByteArrayOutputStream e = new ByteArrayOutputStream();
        PrintStream wasOut = System.out;
        PrintStream wasErr = System.err;
        try {
            System.setOut(new PrintStream(o, true, StandardCharsets.UTF_8));
            System.setErr(new PrintStream(e, true, StandardCharsets.UTF_8));
            Multi.main(new String[] {"-dtx3", files[0], files[1]});
        } finally {
            System.setOut(wasOut);
            System.setErr(wasErr);
        }
        String said = e.toString(StandardCharsets.UTF_8);
        List<String> lines = said.lines().toList();
        assertEquals(2, lines.stream().filter(one -> one.startsWith("the table: ")
                && one.contains(Tune.CHOSE_FOR_SET + ", ")).count(),
                "a heading for each tune, its ring chosen for the set: " + said);
        // the tunes as they are in the file, with the ring that the writer
        // chose
        List<byte[]> read = new java.util.ArrayList<>();
        for (String file : files) {
            read.add(Files.readAllBytes(Path.of(file)));
        }
        List<Tune.Written> chosen = SetRings.ofFiles(read, Tune.packers(), Tune.CHOOSE,
                new Report());
        List<byte[]> written = Multi.read(o.toByteArray()).tunes();
        long tables = 0;
        int state = 0;
        for (int i = 0; i < chosen.size(); i++) {
            assertArrayEquals(chosen.get(i).file(), written.get(i), "tune " + (i + 1));
            tables += chosen.get(i).table().length;
            state = Math.max(state, Tune.state(chosen.get(i).table(), chosen.get(i).pairs()));
        }
        String heading = "the set: 2 tunes, the tables " + tables + " bytes, the state block "
                + state + " bytes";
        int set = lines.indexOf(heading);
        assertTrue(set > 0, "the set's heading reads the tables and state block of the file"
                + " written, " + heading + ": " + said);
        assertTrue(lines.get(set + 1).startsWith("ymxr-multi: "),
                "the summary lines follow the set's heading: " + said);
    }

    @Test
    void aToolSaysItsAccountOnStandardErrorAndWritesItsFileOnStandardOutput()
            throws Exception {
        // The report, the progress and the notes go to standard error, and
        // the file to standard output. A program that reads the output
        // through a pipe therefore gets the same bytes with and without the
        // report (doc/tools.md, What a tool reports).
        byte[] dump = Files.readAllBytes(Path.of("ym/test/Turrican 2 - world completed 1.ym"));
        byte[][] out = new byte[2][];
        String[] err = new String[2];
        for (int i = 0; i < 2; i++) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            ByteArrayOutputStream e = new ByteArrayOutputStream();
            PrintStream wasOut = System.out;
            PrintStream wasErr = System.err;
            InputStream wasIn = System.in;
            try {
                System.setOut(new PrintStream(o, true, StandardCharsets.UTF_8));
                System.setErr(new PrintStream(e, true, StandardCharsets.UTF_8));
                System.setIn(new ByteArrayInputStream(dump));
                YmToYmxr.main(i == 0 ? new String[] {"-k2"}
                        : new String[] {"-k2", YmToYmxr.SILENT});
            } finally {
                System.setOut(wasOut);
                System.setErr(wasErr);
                System.setIn(wasIn);
            }
            out[i] = o.toByteArray();
            err[i] = e.toString(StandardCharsets.UTF_8);
        }
        assertArrayEquals(out[1], out[0], "standard output reads the same with the report on");
        assertEquals("YMXR", new String(out[0], 0, 4, StandardCharsets.UTF_8),
                "and is the tune file alone");
        assertTrue(err[0].contains("ym-to-ymxr: 178 frames at 50 Hz"),
                "the summary names the tool, on standard error: " + err[0]);
        assertTrue(err[0].contains("the flags:") && err[0].contains("the table: "),
                "the account is on standard error: " + err[0]);
        // Turrican 2 has 178 frames and repeats to 177. For unit 2, a row is
        // added before the repeat row. The number of rows is then odd, so the
        // loop of one row is written twice (SPEC.md 6, rule 6). This results
        // in two notes.
        String before = "  padded: 1 unset row at row 177, before the repeat row, so the table"
                + " packs at unit 2" + System.lineSeparator();
        String after = "  padded: the loop's 1 row written twice, so the table packs at unit 2"
                + System.lineSeparator();
        assertEquals("", err[1].replace(before, "").replace(after, ""),
                "a silent run prints its notes alone: " + err[1]);
        assertTrue(err[0].contains("note: padded: 1 unset row at row 177"),
                "the note is there either way: " + err[0]);
        assertEquals(2, err[0].lines().filter(l -> l.contains("note: padded:")).count(),
                "and each is there once: " + err[0]);
    }
}
