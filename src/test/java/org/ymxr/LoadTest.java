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
 * Tests the warning about the load (Load, tools.md 12.6). Its figures must be
 * those in performance.md, The cycles of a tick on the ST. The warnings are
 * tested with the tunes of ym/load, each of which has one kind of tick.
 */
final class LoadTest {

    private static final int PC = Sndh.CORE_PCREL;

    /** A tune of loads.json: its ticks in a frame at 50 Hz, the cycles of a
     *  tick on the normal core and on the lean one, and the number of columns
     *  in a row. */
    private record Case(int ticks, int[] cycles, int columns) {
    }

    private static Case of(int count, int[] cycles, int columns) {
        return new Case(Columns.MFP / 4 / 50 / count, cycles, columns);
    }

    private static int[] plus(int[] cycles, int more) {
        return new int[] {cycles[0] + more, cycles[1] + more};
    }

    /** The cycles of the highest effect. A tune with one effect has no
     *  other. */
    private static int[] highest(int[] cycles) {
        return new int[] {cycles[0] - Load.HIGHEST, cycles[1]};
    }

    /** l1 to l18; l19 and l20 have the two timers of issue 356. */
    private static final List<Case> CASES = List.of(
            of(8, highest(Load.ONE), 0),
            of(8, highest(Load.SQUARE), 0),
            of(12, highest(Load.MARKED[0]), 1),
            of(16, highest(Load.MARKED[1]), 2),
            of(16, highest(Load.MARKED[2]), 3),
            of(12, highest(Load.COUNTED[0]), 1),
            of(16, highest(Load.COUNTED[1]), 2),
            of(12, highest(Load.COUNTED[0]), 1),
            of(16, highest(Load.COUNTED[1]), 2),
            of(16, highest(Load.COUNTED[2]), 3),
            of(12, Load.COPIED[0], 1),
            of(16, Load.COPIED[1], 2),
            of(16, Load.COPIED[2], 3),
            of(24, highest(Load.SYNC), 2),
            of(32, plus(highest(Load.SYNC), 3 * Load.STEP), 2),
            of(16, Load.SYNC_COPIED, 0),
            of(12, plus(highest(Load.MARKED[0]), Load.MAPPED), 1),
            of(16, plus(highest(Load.MARKED[1]), Load.MAPPED), 2));

    /** The tunes for the warning, which are beside ym/ticked. */
    private static List<TuneFile> tunes() throws IOException {
        return TickedTest.tunes("../load/loads.json");
    }

    private static String warning(TuneFile tune, int flags) {
        return String.valueOf(Load.warning(tune, Ticked.length(tune.frameRate()), flags, 0));
    }

    /** The warning for ticks of {@code cycles} cycles in every frame. */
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

    /** A core with deferred starts, the lookup or a ring has the same two
     *  handlers for a square as the plain core. */
    @Test
    void aSquareCostsTheSameOnEveryCore() throws IOException {
        TuneFile square = tunes().get(1);
        for (int lean : new int[] {0, Sndh.CORE_LEAN}) {
            String plain = warning(square, PC | lean);
            assertTrue(plain.startsWith("the ticks use up to "), plain);
            for (int flag : new int[] {Sndh.CORE_DEFER, Sndh.CORE_MAP, Sndh.CORE_BUFFERED}) {
                assertEquals(plain, warning(square, flag | PC | lean),
                        "flags " + (flag | lean));
            }
        }
    }

    /** A short loop costs a square in a player with a handler for each of its
     *  rows, also through a transformation: l3 and l17, which have 16 rows on
     *  effect 0. */
    @Test
    void aShortLoopCostsASquareInAPlayerWithItsHandlers() throws IOException {
        List<TuneFile> tunes = tunes();
        for (int i : new int[] {2, 16}) {
            TuneFile tune = tunes.get(i);
            for (int lean = 0; lean < 2; lean++) {
                long frame = Ticked.length(tune.frameRate());
                int flags = PC | lean * Sndh.CORE_LEAN;
                assertEquals(every(CASES.get(i).ticks() * highest(Load.SQUARE)[lean]),
                        String.valueOf(Load.warning(tune, frame, flags, 1)), "l" + (i + 1));
                assertEquals(warning(tune, flags),
                        String.valueOf(Load.warning(tune, frame, flags, 2)),
                        "l" + (i + 1) + " with the handlers of another effect");
            }
        }
    }

    /** The handlers of a square and of one row have the result of a
     *  transformation, so their ticks cost the same through one. */
    @Test
    void aSquareCostsTheSameThroughATransformation() {
        for (int rows = 1; rows < 3; rows++) {
            TuneFile plain = LoopsTest.fast(rows, false);
            TuneFile mapped = LoopsTest.fast(rows, true);
            assertTrue((mapped.effects() & Columns.MAPS) != 0, "a mapped tune");
            String said = warning(plain, PC);
            assertTrue(said.startsWith("the ticks use up to "), said);
            assertEquals(said, warning(mapped, PC | Sndh.CORE_MAP), rows + " rows");
        }
    }

    /** Issue 356: two timers with sources of two columns must get a warning
     *  at 19,200 ticks per second each, and at 15,360 only with the raster
     *  monitor. */
    @Test
    void theTunesOfIssue356AreWarnedOfWhereTheyOverflowTheStack() throws IOException {
        List<TuneFile> tunes = tunes();
        TuneFile fast = tunes.get(18);
        TuneFile slow = tunes.get(19);
        assertTrue(warning(fast, PC).startsWith("the ticks use up to 115% of"),
                warning(fast, PC));
        assertEquals("null", warning(slow, PC));
        assertTrue(warning(slow, PC | Sndh.CORE_MONITOR)
                .startsWith("the ticks use up to 107% of"), "15,360 with the raster monitor");
        List<long[]> lengths = List.of(new long[] {Ticked.length(50)},
                new long[] {Ticked.length(50), Ticked.VBL_LENGTH});
        assertEquals(List.of("tune 1: " + warning(fast, PC)),
                Load.warnings(List.of(fast, slow), lengths, PC, 0));
    }

    /** The targets above 27 are left to a later version (SPEC.md 8.2). A tune
     *  with one has no warning, and each value of its bar column is 0. Byte 388
     *  of claims.ymxr is the target of a start. */
    @Test
    void aTargetAbove27HasNoWarningAndNoBar() throws IOException {
        byte[] file = Files.readAllBytes(Path.of("doc/conformance/tunes/claims.ymxr"));
        assertEquals(0x89, file[388] & 0xFF, "setR9");
        for (int target : new int[] {0x9C, 0xFF}) {
            file[388] = (byte) target;
            TuneFile tune = TuneFile.read(file);
            assertEquals("null", warning(tune, PC), "target " + (target & 0x7F));
            for (byte value : Load.bar(tune)) {
                assertEquals(0, value, "target " + (target & 0x7F));
            }
        }
    }

    /** An 8 MHz ST can play the tunes of the kit, so they must not get a
     *  warning. */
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
        assertTick(section, "a source of one row", Load.HIGHEST, Load.ONE);
        assertTick(section, "a square", Load.HIGHEST, Load.SQUARE);
        String[] columns = {"one column", "two columns", "three columns"};
        for (int c = 0; c < 3; c++) {
            assertTick(section, columns[c], Load.HIGHEST, Load.MARKED[c]);
            assertTick(section, columns[c] + ", counted or under a cut", Load.HIGHEST,
                    Load.COUNTED[c]);
            assertTick(section, "copy from frame, " + columns[c], 0, Load.COPIED[c]);
        }
        assertTick(section, "a target of a sync", Load.HIGHEST, Load.SYNC);
        assertTick(section, "copy from frame on a target of a sync", 0, Load.SYNC_COPIED);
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
            // half of the ticks of two timers are those of the highest effect
            double saved = Load.HIGHEST / (share.group(2).equals("one") ? 1.0 : 2.0);
            assertEquals(Math.round(100.0 * ticks * (tick - saved) / Load.CPU),
                    Long.parseLong(share.group(4)), share.group());
        }
        assertEquals(6, rows, "the rows of the stack against the load");
        Matcher drum = Pattern.compile("costs (\\d+) cycles with entry and `rte`, and (\\d+)"
                + " \\[on the ST\\].*?On an ST, a digidrum at ([\\d,]+) ticks a second uses"
                + " (\\d+)% of the time, or ([\\d.]+)% for each 1,000 ticks")
                .matcher(perf.replace('\n', ' '));
        assertTrue(drum.find(), "performance.md has the share of a digidrum");
        int one = Load.MARKED[0][0] - Load.HIGHEST;
        assertEquals(one, Integer.parseInt(drum.group(2)));
        long rate = Long.parseLong(drum.group(3).replace(",", ""));
        assertEquals(Math.round(100.0 * rate * one / Load.CPU),
                Long.parseLong(drum.group(4)), "the share at " + rate);
        assertEquals(Math.round(1_000_000.0 * one / Load.CPU),
                Math.round(10 * Double.parseDouble(drum.group(5))), "the share of 1,000 ticks");
        assertEquals(Load.CALL, Figures.value(perf, "Closest to R4.5", "Synergy Credits", 1));
        assertEquals(6_656, Load.CALL);
    }

    /** A row for the highest effect, the other effects and the lean core. */
    private static void assertTick(String section, String name, int saved, int[] cycles) {
        assertRow(section, name, cycles[0] - saved, cycles[0], cycles[1]);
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
