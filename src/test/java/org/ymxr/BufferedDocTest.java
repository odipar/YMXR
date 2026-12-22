package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * Compares the figures in buffered.md with those in performance.md, section A
 * buffered core, and the layout of the ring in BINARIES.md 2.12 and
 * buffered.md with the constants of the player.
 *
 * <p>The charts and the summary tables must follow from the rows for the
 * buffered core, which the rig checks with {@code -split} (tools.md 17.1).
 */
final class BufferedDocTest {

    private static final Path PERFORMANCE = Path.of("doc/performance.md");
    private static final Path BUFFERED = Path.of("doc/buffered.md");
    private static final Path BINARIES = Path.of("doc/BINARIES.md");
    private static final Path FIGURES = Path.of("doc/buffered");
    private static final Path EQUATES = Path.of("68k/player/equates.S");

    /** The columns after the name of the core: the number of frames, and then
     *  the average and the maximum of the three calls. */
    private static final int WITHOUT_AVG = 1, WITHOUT_MAX = 2, PLAY_AVG = 3, PLAY_MAX = 4,
            ADVANCE_AVG = 5, ADVANCE_MAX = 6;

    /** The rows of each table in the section A buffered core of
     *  performance.md, by tune. */
    private static List<Map<String, int[]>> tables() throws IOException {
        List<Map<String, int[]>> tables = tablesOf("## A buffered core");
        assertEquals(2, tables.size(), "performance.md, A buffered core, has two tables");
        return tables;
    }

    /** The rows of each table about a buffered core in a section of
     *  performance.md, by tune. In such a table the second column is the
     *  core. */
    private static List<Map<String, int[]>> tablesOf(String heading) throws IOException {
        String text = Files.readString(PERFORMANCE);
        int at = text.indexOf(heading);
        assertTrue(at >= 0, "performance.md has a section " + heading);
        int end = text.indexOf("\n## ", at + 5);
        String section = text.substring(at, end < 0 ? text.length() : end);
        List<Map<String, int[]>> tables = new ArrayList<>();
        Map<String, int[]> table = null;
        for (String line : section.split("\n")) {
            if (line.startsWith("| tune | core |")) {
                table = new LinkedHashMap<>();
                tables.add(table);
            } else if (!line.startsWith("|")) {
                table = null;
            } else if (line.startsWith("| ") && table != null) {
                String[] cells = line.substring(1, line.length() - 1).split("\\|");
                int[] figures = new int[cells.length - 2];
                for (int i = 2; i < cells.length; i++) {
                    figures[i - 2] = Integer.parseInt(cells[i].trim().replace(",", ""));
                }
                assertEquals(ADVANCE_MAX + 1, figures.length, "performance.md: " + line);
                table.put(cells[0].trim(), figures);
            }
        }
        return tables;
    }

    /** The table in performance.md with the tunes that are over the limit of
     *  -split but within its tolerance. For each tune it returns the cycles
     *  over the limit, on average and at most, with 0 if the cell is
     *  "within". */
    private static Map<String, int[]> pastTheBound() throws IOException {
        Map<String, int[]> past = new LinkedHashMap<>();
        Matcher rows = Pattern.compile("(?m)^\\| tune \\| on average \\| at most \\|\n\\|[-|]+\\|\n"
                + "((?:\\|.*\\|\n)+)").matcher(Files.readString(PERFORMANCE));
        assertTrue(rows.find(), "performance.md has a table of the tunes past the bound");
        for (String line : rows.group(1).split("\n")) {
            String[] cells = line.substring(1, line.length() - 1).split("\\|");
            int[] beyond = new int[2];
            for (int i = 0; i < 2; i++) {
                String cell = cells[i + 1].trim();
                beyond[i] = cell.equals("within") ? 0 : Integer.parseInt(cell.replace(",", ""));
            }
            past.put(cells[0].trim(), beyond);
        }
        return past;
    }

    private static String cycles(int n) {
        return String.format(Locale.ROOT, "%,d", n);
    }

    @Test
    void eachBarIsAFigureOfPerformanceMd() throws IOException {
        List<Map<String, int[]>> tables = tables();
        Map<String, Map<String, int[]>> byFigure = Map.of(
                "1-play-call-at-most.svg", tables.get(0),
                "2-frame-on-average.svg", tables.get(0),
                "3-kit-play-call.svg", tables.get(1));
        Pattern bar = Pattern.compile("<title>(.+?): (without the ring|the buffered play call|the advance),"
                + " (on average|at most) ([\\d,]+) cycles</title>");
        for (Map.Entry<String, Map<String, int[]>> figure : byFigure.entrySet()) {
            String svg = Files.readString(FIGURES.resolve(figure.getKey()));
            Matcher m = bar.matcher(svg);
            int bars = 0;
            while (m.find()) {
                String tune = m.group(1).replace("&#x27;", "'").replace("&amp;", "&");
                int[] row = Objects.requireNonNull(figure.getValue().get(tune),
                        figure.getKey() + " draws " + tune + ", which performance.md's table does not list");
                boolean most = m.group(3).equals("at most");
                int column = switch (m.group(2)) {
                    case "without the ring" -> most ? WITHOUT_MAX : WITHOUT_AVG;
                    case "the buffered play call" -> most ? PLAY_MAX : PLAY_AVG;
                    default -> most ? ADVANCE_MAX : ADVANCE_AVG;
                };
                assertEquals(cycles(row[column]), m.group(4), figure.getKey() + ", " + tune
                        + ", " + m.group(2) + " " + m.group(3));
                bars++;
            }
            int perTune = figure.getKey().startsWith("2-") ? 3 : 2;
            assertEquals(figure.getValue().size() * perTune, bars,
                    figure.getKey() + " draws a bar for each call of each tune");
        }
    }

    @Test
    void bufferingReducesInterruptTimeButAddsWork() throws IOException {
        var tables = tables();
        String perf = Files.readString(PERFORMANCE);
        var synergy = Objects.requireNonNull(tables.get(0).get("Synergy Credits"));
        String header = "Synergy Credits, first 3,000 frames without ticks";
        assertEquals(List.of(cycles(synergy[WITHOUT_MAX]), cycles(synergy[PLAY_MAX])),
                Figures.row(perf, header, "Peak play call (cycles)"));
        assertEquals(List.of(cycles(synergy[WITHOUT_AVG]), cycles(synergy[PLAY_AVG])),
                Figures.row(perf, header, "Mean play call (cycles)"));
        assertEquals(synergy[ADVANCE_AVG], Figures.value(perf, header, "Mean advance outside play (cycles)", 1));
        for (Map.Entry<String, int[]> row : tables.get(0).entrySet()) {
            int[] n = row.getValue();
            assertTrue(3 * n[PLAY_MAX] < n[WITHOUT_MAX], row.getKey()
                    + ": the buffered play call at most is under a third of the call without the ring");
            assertTrue(n[PLAY_AVG] + n[ADVANCE_AVG] > n[WITHOUT_AVG], row.getKey()
                    + ": the buffered play call and the advance together cost more than the call without the ring");
        }
        for (Map<String, int[]> table : tables) {
            for (Map.Entry<String, int[]> row : table.entrySet()) {
                int[] n = row.getValue();
                assertTrue(n[PLAY_AVG] < n[WITHOUT_AVG] && n[PLAY_MAX] < n[WITHOUT_MAX],
                        row.getKey() + ": the buffered play call is under the call without the ring");
            }
        }
    }

    /** The smallest and the largest difference between the advance and the
     *  call without the ring, over all rows. */
    private static int[] over(Map<String, int[]> table, int advance, int without) {
        int least = Integer.MAX_VALUE;
        int most = Integer.MIN_VALUE;
        for (int[] n : table.values()) {
            least = Math.min(least, n[advance] - n[without]);
            most = Math.max(most, n[advance] - n[without]);
        }
        return new int[] {least, most};
    }

    /** Whether the average of the advance is within 0.1% of the call without
     *  the ring. */
    private static boolean level(int[] n) {
        return 1000 * Math.abs(n[ADVANCE_AVG] - n[WITHOUT_AVG]) <= n[WITHOUT_AVG];
    }

    /** The ranges in the section A buffered core of performance.md must be
     *  those of its tables. On average, the advance is higher than the call
     *  without the ring for each of the eleven dumps and for six of the seven
     *  tunes of the kit, and equal to it for `sync-copies`. At most, it is
     *  higher for each of them. */
    @Test
    void advanceRangesMatchBothSamples() throws IOException {
        var tables = tables();
        String text = Files.readString(PERFORMANCE);
        String header = "Advance minus unbuffered play";
        Map<String, int[]> eleven = tables.get(0);
        int[] avg = over(eleven, ADVANCE_AVG, WITHOUT_AVG);
        int[] most = over(eleven, ADVANCE_MAX, WITHOUT_MAX);
        assertEquals(List.of(cycles(avg[0]) + " to " + cycles(avg[1]),
                cycles(most[0]) + " to " + cycles(most[1])), Figures.row(text, header, "Eleven dumps"));
        assertTrue(avg[0] > 0 && most[0] > 0,
                "the advance is over the call without the ring on each of the eleven");
        Map<String, int[]> six = new LinkedHashMap<>(tables.get(1));
        int[] copies = Objects.requireNonNull(six.remove("sync-copies"));
        avg = over(six, ADVANCE_AVG, WITHOUT_AVG);
        most = over(tables.get(1), ADVANCE_MAX, WITHOUT_MAX);
        assertEquals(List.of(cycles(avg[0]) + " to " + cycles(avg[1]),
                cycles(most[0]) + " to " + cycles(most[1])), Figures.row(text, header, "Kit"));
        assertTrue(avg[0] > 0 && most[0] > 0,
                "the advance is over the call without the ring on the six on average, and on the seven at most");
        assertTrue(level(copies), "sync-copies: the advance within 0.1% of the call without the ring");
    }

    /** Compares Q = 4 with the same dumps at Q = 1. */
    @Test
    void aPeriodMultipleReadsItsTable() throws IOException {
        Map<String, int[]> one = tables().get(0);
        List<Map<String, int[]>> period = tablesOf("## A period multiple");
        assertEquals(1, period.size(), "performance.md, A period multiple, has a table of a buffered core");
        Map<String, int[]> four = period.get(0);
        assertEquals(one.keySet(), four.keySet(), "the eleven at a Q of 4");
        int higher = 0;
        for (Map.Entry<String, int[]> row : four.entrySet()) {
            int[] q1 = Objects.requireNonNull(one.get(row.getKey()));
            int[] q4 = row.getValue();
            assertEquals(q1[PLAY_AVG], q4[PLAY_AVG], row.getKey() + ": the play call on average");
            assertEquals(q1[PLAY_MAX], q4[PLAY_MAX], row.getKey() + ": the play call at most");
            assertTrue(q4[ADVANCE_AVG] < q1[ADVANCE_AVG], row.getKey() + ": the advance on average");
            higher += q4[ADVANCE_MAX] > q1[ADVANCE_MAX] ? 1 : 0;
        }
        assertEquals(10, higher);
        for (String name : List.of("Synergy Credits", "Turrican - world 4-3")) {
            assertTrue(Objects.requireNonNull(four.get(name))[ADVANCE_MAX] > Objects.requireNonNull(one.get(name))[ADVANCE_MAX], name);
        }
    }

    private static final Path RIG = Path.of("68k/test/emu/test_ymxr.py");
    private static final Path TOOLS = Path.of("doc/tools.md");

    /** The limits for the split must be those of the rig, and the cycles over
     *  the limit must follow from the rows of the kit. */
    @Test
    void theBoundOfSplitIsTheRigs() throws IOException {
        Matcher constant = Pattern.compile("(?m)^SPLIT_TOLERANCE = (\\d+)$")
                .matcher(Files.readString(RIG));
        assertTrue(constant.find(), "the rig has SPLIT_TOLERANCE");
        int tolerance = Integer.parseInt(constant.group(1));
        Matcher share = Pattern.compile("(?m)^SPLIT_SHARE = (\\d+)$").matcher(Files.readString(RIG));
        assertTrue(share.find(), "the rig has SPLIT_SHARE");
        int percent = Integer.parseInt(share.group(1));
        Matcher tune = Pattern.compile("(?m)^SPLIT_TUNES = \\{\"(\\w+)\": (\\d+)\\}$")
                .matcher(Files.readString(RIG));
        assertTrue(tune.find(), "the rig has SPLIT_TUNES, of one tune");
        assertEquals("cuts", tune.group(1), "the tune of SPLIT_TUNES");
        int ofCuts = Integer.parseInt(tune.group(2));
        var limits = Figures.row(Files.readString(PERFORMANCE), "Split limit", "`-split`");
        int f = Integer.parseInt(limits.getFirst());
        assertEquals(List.of("25%", "40%", Integer.toString(tolerance), percent + "%",
                Integer.toString(ofCuts)), limits.subList(1, limits.size()));
        Map<String, int[]> past = pastTheBound();
        List<Map<String, int[]>> tables = tables();
        assertTrue(tables.get(1).keySet().containsAll(past.keySet()),
                "performance.md's tunes past the bound are the kit's");
        // The tables have rounded averages, so the limit for the average is
        // checked with a margin of 2 cycles. The two maximum values in a row
        // can come from different frames, so the sum for one frame can be
        // lower than their sum.
        for (Map<String, int[]> table : tables) {
            for (Map.Entry<String, int[]> row : table.entrySet()) {
                int[] n = row.getValue();
                int[] beyond = past.getOrDefault(row.getKey(), new int[2]);
                double boundAverage = f + 0.25 * n[WITHOUT_AVG];
                double average = n[PLAY_AVG] + n[ADVANCE_AVG] - n[WITHOUT_AVG] - boundAverage;
                double allowedAverage = row.getKey().equals("cuts") ? ofCuts
                        : Math.max(tolerance, boundAverage * percent / 100.0);
                if (beyond[0] == 0) {
                    assertTrue(average < 2, row.getKey() + ": within the bound on average");
                } else {
                    assertTrue(Math.abs(average - beyond[0]) < 2 && beyond[0] <= allowedAverage,
                            row.getKey() + ": within the tolerance on average");
                }
                double boundMost = f + 0.40 * n[WITHOUT_MAX];
                double most = n[PLAY_MAX] + n[ADVANCE_MAX] - n[WITHOUT_MAX] - boundMost;
                double allowedMost = Math.max(tolerance, boundMost * percent / 100.0);
                if (beyond[1] == 0) {
                    assertTrue(most <= allowedMost,
                            row.getKey() + ": within the bound at most, or its tolerance");
                } else {
                    assertTrue(beyond[1] < most + 1 && beyond[1] <= allowedMost,
                            row.getKey() + ": within the tolerance at most");
                }
            }
        }
        assertEquals(Set.of("deferred", "cuts"), past.keySet());
        assertEquals(0, Objects.requireNonNull(past.get("deferred"))[1]);
        assertTrue(Files.readString(TOOLS).contains("(performance.md#a-buffered-core)"));
    }

    /** The figures of the tools in buffered.md: G of a subtune (Sndh), the
     *  frame of a PAL VBL, and the frame of a timer at 88 Hz (Prg). */
    @Test
    void theToolsFiguresAreTheTools() throws IOException {
        String text = Files.readString(BUFFERED);
        assertEquals(List.of("0", cycles(Sndh.G_SYNCS), cycles(Sndh.G_EFFECTS)),
                Figures.row(text, "G (MFP cycles)", "Program"));
        assertEquals(Prg.VBL_FRAME, Figures.row(text, "Clock source", "PAL VBL").getFirst());
        int rate = 88;
        int length = Prg.length(Prg.timer(rate), rate);
        String shortfall = String.format(Locale.ROOT, "%.2f%%",
                100.0 * (Prg.MFP_CLOCK - length * (double) rate) / Prg.MFP_CLOCK);
        assertEquals(List.of(cycles(length) + " MFP cycles", shortfall),
                Figures.row(text, "Clock source", rate + " Hz timer"));
    }

    /** The cells of the rows in the table that has this line as its header. */
    private static List<String[]> table(String text, String marker) {
        int at = text.indexOf("\n" + marker + "\n") + 1;
        assertTrue(at > 0, "the document has a table headed " + marker);
        List<String[]> rows = new ArrayList<>();
        for (String line : text.substring(at).split("\n")) {
            if (!line.startsWith("|")) {
                break;
            }
            if (line.startsWith("|---")) {
                continue;
            }
            String[] cells = line.substring(1, line.length() - 1).split("\\|", -1);
            for (int i = 0; i < cells.length; i++) {
                cells[i] = cells[i].trim();
            }
            rows.add(cells);
        }
        return rows.subList(1, rows.size());
    }

    /** The constants of equates.S whose name begins with this prefix. The
     *  value of each is a number, or a sum of a number and constants before
     *  it. Those for the raster monitor are 0. */
    private static Map<String, Integer> equates(String prefix) throws IOException {
        Pattern equate = Pattern.compile("^(" + prefix + "\\w*)\\s+equ\\s+([\\w+]+)\\s*(;.*)?$");
        Map<String, Integer> out = new HashMap<>();
        Map<String, Integer> player = PlayerTest.equates();
        for (String line : Files.readString(EQUATES).split("\n")) {
            Matcher m = equate.matcher(line.trim());
            if (!m.matches()) {
                continue;
            }
            int sum = 0;
            for (String term : m.group(2).split("\\+")) {
                sum += term.matches("\\d+") ? Integer.parseInt(term)
                        : Objects.requireNonNull(out.getOrDefault(term, player.get(term)), line);
            }
            out.put(m.group(1), sum);
        }
        return out;
    }

    /** A slot must be the same in BINARIES.md 2.12, in buffered.md and in the
     *  constants of the player, and the header of the ring must be the same
     *  in both documents. */
    @Test
    void theSlotAndTheHeaderAreThePlayers() throws IOException {
        String binaries = Files.readString(BINARIES);
        String buffered = Files.readString(BUFFERED);
        Map<String, Integer> slot = equates("BS_");
        List<Integer> offsets = new ArrayList<>();
        for (String name : List.of("BS_BLOCK", "BS_MARK", "BS_COUNT", "BS_WORDS", "BS_NEXT",
                "BS_CODE")) {
            offsets.add(Objects.requireNonNull(slot.get(name), name));
        }
        for (String[] doc : new String[][] {{"BINARIES.md", binaries}, {"buffered.md", buffered}}) {
            List<Integer> read = new ArrayList<>();
            int next = 0;
            for (String[] row : table(doc[1], "| offset | bytes | field of the slot |")) {
                read.add(Integer.parseInt(row[0]));
                if (!row[1].isEmpty()) {
                    assertEquals(next, Integer.parseInt(row[0]), doc[0] + ": a field after the one before it");
                    next = Integer.parseInt(row[0]) + Integer.parseInt(row[1]);
                }
            }
            assertEquals(offsets, read, doc[0] + "'s slot");
        }
        List<String> header = new ArrayList<>();
        for (String[] row : table(binaries, "| offset | bytes | field of the header |")) {
            header.add(row[0] + " " + row[1]);
        }
        List<String> described = new ArrayList<>();
        for (String[] row : table(buffered, "| offset | bytes | field | written by |")) {
            described.add(row[0] + " " + row[1]);
        }
        assertEquals(header, described, "the ring's header in buffered.md and BINARIES.md 2.12");
    }

    /** The limit of G in BINARIES.md 2.12 must be that of the player: the
     *  number of passes of the loop in ymxr_pnact, without the last one,
     *  which does not test. The G of the tools must be within it, also with
     *  the shortest periods of the MFP. */
    @Test
    void theLimitOfGIsThePlayers() throws IOException {
        String text = Files.readString(BINARIES);
        String player = Files.readString(Path.of("68k/player/buffer.S"));
        String act = player.substring(player.indexOf("\nymxr_pnact:"));
        Matcher runs = Pattern.compile("moveq\\s+#(\\d+),d3\\s+\\.again:").matcher(act);
        assertTrue(runs.find(), "ymxr_pnact has no count of its runs");
        int most = Integer.parseInt(runs.group(1));
        Map<String, Integer> equates = PlayerTest.equates();
        int period = Sndh.G_SYNCS / most + 1;
        long cycles = (long) (period - 1) * Objects.requireNonNull(equates.get("CPU_CLOCK"))
                / Objects.requireNonNull(equates.get("MFP_CLOCK"));
        Matcher entry = Pattern.compile("(?m)^ENTRY = (\\d+)").matcher(Files.readString(RIG));
        assertTrue(entry.find(), "the rig has no ENTRY");
        assertEquals(most, Figures.value(text, "Event limit", "Maximum ticks", 0));
        assertEquals(most + 1, Figures.value(text, "Event limit", "First excess tick", 0));
        assertEquals("0 to 32,767", Figures.row(text, "Event limit", "G range (MFP cycles)").getFirst());
        assertEquals(most, Figures.value(text, "Event limit",
                "G upper bound, exclusive (multiples of shortest T)", 0));
        assertEquals(Sndh.G_EFFECTS, Figures.value(text, "Event limit", "G for effects (4.11), any T", 0));
        assertEquals(Sndh.G_SYNCS, Figures.value(text, "Event limit", "G for sync (4.11)", 0));
        assertEquals(period, Figures.value(text, "Event limit", "Minimum T for sync G", 0));
        assertEquals(period - 1, Figures.value(text, "Event limit", "T below that limit", 0));
        assertEquals(cycles, Figures.value(text, "Event limit", "68000 cycles at that T", 0));
        int cost = Integer.parseInt(entry.group(1));
        assertEquals(cost, Figures.value(text, "Event limit", "Interrupt entry and `rte` (68000 cycles)", 0));
        assertTrue(Sndh.G_EFFECTS < most * 4);
        assertTrue(cycles < cost);
    }
}
