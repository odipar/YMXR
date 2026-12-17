package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * The warning of the load (Load, tools.md 12.6): its figures against the
 * tables of performance.md, The cycles of a tick on the ST, and its
 * warnings on the tunes of ym/load, each of one kind of tick.
 */
final class LoadTest {

    private static final int PC = Sndh.CORE_PCREL;

    /** The ticks a frame of each tune of loads.json, at 50 Hz, and its
     *  figures: those of a tick on the core as it is and on the lean core,
     *  and the columns it reads a row of. */
    private record Case(int ticks, int[] cycles, int columns) {
    }

    private static Case of(int count, int[] cycles, int columns) {
        return new Case(Columns.MFP / 4 / 50 / count, cycles, columns);
    }

    private static int[] plus(int[] cycles, int more) {
        return new int[] {cycles[0] + more, cycles[1] + more};
    }

    /** l1 to l18; l19 and l20 are the two timers of issue 356. */
    private static final List<Case> CASES = List.of(
            of(8, Load.ONE, 0),
            of(8, Load.SQUARE, 0),
            of(12, Load.MARKED[0], 1),
            of(16, Load.MARKED[1], 2),
            of(16, Load.MARKED[2], 3),
            of(12, Load.COUNTED[0], 1),
            of(16, Load.COUNTED[1], 2),
            of(12, Load.COUNTED[0], 1),
            of(16, Load.COUNTED[1], 2),
            of(16, Load.COUNTED[2], 3),
            of(12, Load.COPIED[0], 1),
            of(16, Load.COPIED[1], 2),
            of(16, Load.COPIED[2], 3),
            of(24, Load.SYNC, 2),
            of(32, plus(Load.SYNC, 3 * Load.STEP), 2),
            of(16, Load.SYNC_COPIED, 0),
            of(12, plus(Load.MARKED[0], Load.MAPPED), 1),
            of(16, plus(Load.MARKED[1], Load.MAPPED), 2));

    /** The tunes of the warning, beside ym/ticked. */
    private static List<TuneFile> tunes() throws IOException {
        return TickedTest.tunes("../load/loads.json");
    }

    private static String warning(TuneFile tune, int flags) {
        return String.valueOf(Load.warning(tune, Ticked.length(tune.frameRate()), flags));
    }

    /** The warning of {@code cycles} of ticks in every frame. */
    private static String every(long cycles) {
        long frame = Load.cycles(Ticked.length(50));
        return cycles + Load.CALL <= frame ? "null"
                : "the ticks use up to " + Math.round(100.0 * cycles / frame) + "% of the"
                + " cycles of an 8 MHz ST and leave the play call less than 6656 cycles in"
                + " frames 0, 1, 2, 3, 4 and 2995 more";
    }

    @Test
    void eachKindOfTickCostsItsFigureOnEachCore() throws IOException {
        List<TuneFile> tunes = tunes();
        assertEquals(CASES.size() + 2, tunes.size(), "the tunes of loads.json");
        for (int i = 0; i < CASES.size(); i++) {
            Case one = CASES.get(i);
            for (int lean = 0; lean < 2; lean++) {
                int flags = lean * Sndh.CORE_LEAN;
                long tick = one.cycles()[lean];
                String name = "l" + (i + 1) + (lean == 1 ? ", lean" : "");
                assertEquals(every(one.ticks() * tick), warning(tunes.get(i), flags | PC), name);
                assertEquals(every(one.ticks() * (tick + Load.MONITOR)),
                        warning(tunes.get(i), flags | PC | Sndh.CORE_MONITOR),
                        name + ", the monitor");
                assertEquals(every(one.ticks() * (tick + one.columns() * Load.ABSOLUTE)),
                        warning(tunes.get(i), flags), name + ", absolute");
            }
        }
    }

    /** Issue 356: two timers of two columns at 19,200 ticks a second each
     *  are warned of, at 15,360 with the raster monitor alone. */
    @Test
    void theTunesOfIssue356AreWarnedOfWhereTheyOverflowTheStack() throws IOException {
        List<TuneFile> tunes = tunes();
        TuneFile fast = tunes.get(18);
        TuneFile slow = tunes.get(19);
        assertTrue(warning(fast, PC).startsWith("the ticks use up to 119% of"),
                warning(fast, PC));
        assertEquals("null", warning(slow, PC));
        assertTrue(warning(slow, PC | Sndh.CORE_MONITOR)
                .startsWith("the ticks use up to 132% of"), "15,360 with the raster monitor");
        List<long[]> lengths = List.of(new long[] {Ticked.length(50)},
                new long[] {Ticked.length(50), Ticked.VBL_LENGTH});
        assertEquals(List.of("tune 1: " + warning(fast, PC)),
                Load.warnings(List.of(fast, slow), lengths, PC));
    }

    /** The kit's tunes are played on an 8 MHz ST, and have no warning. */
    @Test
    void theKitHasNoWarning() throws IOException {
        try (var files = Files.list(Path.of("doc/conformance/tunes"))) {
            for (Path file : files.filter(one -> one.toString().endsWith(".ymxr")
                    && !one.endsWith("wrong-version.ymxr")).toList()) {
                assertEquals("null", warning(TuneFile.read(Files.readAllBytes(file)), PC),
                        file.toString());
            }
        }
    }

    @Test
    void theFiguresAreThoseOfPerformance() throws IOException {
        String perf = Files.readString(Path.of("doc/performance.md"));
        String section = perf.substring(perf.indexOf("## The cycles of a tick on the ST"),
                perf.indexOf("## A deferred start"));
        assertRow(section, "a source of one row", Load.ONE);
        assertRow(section, "a square", Load.SQUARE);
        String[] columns = {"one column", "two columns", "three columns"};
        for (int c = 0; c < 3; c++) {
            assertRow(section, columns[c], Load.MARKED[c]);
            assertRow(section, columns[c] + ", counted or under a cut", Load.COUNTED[c]);
            assertRow(section, "copy from frame, " + columns[c], Load.COPIED[c]);
        }
        assertRow(section, "a target of a sync", Load.SYNC);
        assertRow(section, "copy from frame on a target of a sync", Load.SYNC_COPIED);
        assertRow(section, "a step of the sync length past the first", Load.STEP);
        assertRow(section, "a transformation", Load.MAPPED);
        assertRow(section, "the raster monitor", Load.MONITOR);
        assertRow(section, "a column read through an absolute address", Load.ABSOLUTE);
        Matcher share = Pattern.compile("\\| (one|two) columns?, (one|two) timers? \\|"
                + " ([\\d,]+) \\| (\\d+)% \\| (grows each frame|level) \\|").matcher(section);
        int rows = 0;
        while (share.find()) {
            rows++;
            long ticks = Long.parseLong(share.group(3).replace(",", ""));
            int tick = Load.MARKED[share.group(1).equals("one") ? 0 : 1][0];
            assertEquals(Math.round(100.0 * ticks * tick / Load.CPU),
                    Long.parseLong(share.group(4)), share.group());
        }
        assertEquals(7, rows, "the rows of the stack against the load");
        assertTrue(section.contains("less than the 6,656 cycles of\nR4.5"),
                "the section's bound is Load.CALL");
        assertEquals(6_656, Load.CALL);
    }

    private static void assertRow(String section, String name, int... cycles) {
        StringBuilder row = new StringBuilder("\n\\| " + Pattern.quote(name) + " \\|");
        for (int i = 0; i < cycles.length; i++) {
            row.append(" (\\d+) \\|");
        }
        Matcher read = Pattern.compile(row + "\n").matcher(section);
        assertTrue(read.find(), "performance.md has a row " + name);
        int[] figures = new int[cycles.length];
        for (int i = 0; i < figures.length; i++) {
            figures[i] = Integer.parseInt(read.group(i + 1));
        }
        assertArrayEquals(cycles, figures, name);
    }
}
