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
    private static final Path README = Path.of("README.md");
    private static final Path FIGURES = Path.of("doc/buffered");
    private static final Path EQUATES = Path.of("68k/player/equates.S");

    /** The columns after the name of the core: the number of frames, and then
     *  the average and the maximum of the three calls. */
    private static final int WITHOUT_AVG = 1, WITHOUT_MAX = 2, PLAY_AVG = 3, PLAY_MAX = 4,
            ADVANCE_AVG = 5, ADVANCE_MAX = 6;

    /** The tunes with deferred starts in the tables of the kit. */
    private static final Set<String> DEFERRING =
            Set.of("deferred", "mapped", "cuts", "sync", "sync-copies");

    /** The formats with tables in the section A buffered core. */
    private static final List<String> FORMATS = List.of("DTX3", "DTX7");

    /** The rows of each table for DTX3 in the section A buffered core of
     *  performance.md, by tune. */
    private static List<Map<String, int[]>> tables() throws IOException {
        List<Map<String, int[]>> tables = tablesOf("## A buffered core", "tune");
        assertEquals(2, tables.size(), "performance.md, A buffered core, has two tables for DTX3");
        return tables;
    }

    /** The two tables of that section for this format: the eleven dumps, and
     *  the tunes of the kit. */
    private static List<Map<String, int[]>> tables(String format) throws IOException {
        if (format.equals("DTX3")) {
            return tables();
        }
        List<Map<String, int[]>> tables = new ArrayList<>(
                tablesOf("## A buffered core", "tune, in " + format));
        tables.addAll(tablesOf("## A buffered core", "kit tune, in " + format));
        assertEquals(2, tables.size(), "performance.md, A buffered core, has two tables for " + format);
        return tables;
    }

    /** The rows of each table about a buffered core in a section of
     *  performance.md, by tune. In such a table the first column has this
     *  heading, and the second column is the core. */
    private static List<Map<String, int[]>> tablesOf(String heading, String first) throws IOException {
        String text = Files.readString(PERFORMANCE);
        int at = text.indexOf(heading);
        assertTrue(at >= 0, "performance.md has a section " + heading);
        int end = text.indexOf("\n## ", at + 5);
        String section = text.substring(at, end < 0 ? text.length() : end);
        List<Map<String, int[]>> tables = new ArrayList<>();
        Map<String, int[]> table = null;
        for (String line : section.split("\n")) {
            if (line.startsWith("| " + first + " | core |")) {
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
        for (String format : FORMATS) {
            bufferingReducesInterruptTimeButAddsWork(format);
        }
    }

    private static void bufferingReducesInterruptTimeButAddsWork(String format) throws IOException {
        var tables = tables(format);
        String perf = Files.readString(PERFORMANCE);
        var synergy = Objects.requireNonNull(tables.get(0).get("Synergy Credits"));
        String header = "Synergy Credits in " + format + ", first 3,000 frames without ticks";
        assertEquals(List.of(cycles(synergy[WITHOUT_MAX]), cycles(synergy[PLAY_MAX])),
                Figures.row(perf, header, "Peak play call (cycles)"));
        assertEquals(List.of(cycles(synergy[WITHOUT_AVG]), cycles(synergy[PLAY_AVG])),
                Figures.row(perf, header, "Mean play call (cycles)"));
        assertEquals(synergy[ADVANCE_AVG], Figures.value(perf, header, "Mean advance outside play (cycles)", 1));
        var fell = tables.get(0).values().stream().mapToLong(n -> Math.round(100.0
                * (n[WITHOUT_MAX] - n[PLAY_MAX]) / n[WITHOUT_MAX])).summaryStatistics();
        String range = fell.getMin() + "% to " + fell.getMax() + "%";
        assertTrue(Files.readString(BUFFERED).replaceAll("\\s+", " ").contains(format.equals("DTX7")
                ? "By " + range + " on the eleven tunes of `ym/test` in DTX7 at unit 1"
                : "and by " + range + " in DTX3 at unit 2."), format + ": the peak of play fell by " + range);
        if (format.equals("DTX7")) {
            assertEquals("The longest call is " + range + " shorter. An SNDH file is 7 to 8 KB larger",
                    Figures.row(Files.readString(README), "End", "G").get(1));
        } else {
            // the title of figure 1, which is for DTX3
            tables.get(0).forEach((tune, n) -> assertTrue(3 * n[PLAY_MAX] < n[WITHOUT_MAX], tune
                    + ": the buffered play call at most is under a third of the call without the ring"));
        }
        for (Map.Entry<String, int[]> row : tables.get(0).entrySet()) {
            int[] n = row.getValue();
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

    /** The ranges in the section A buffered core of performance.md must be
     *  those of its tables. The advance is higher than the call without the
     *  ring for each of the eleven dumps, on average and at most. With
     *  deferred starts it is lower, since play does the frame of the row. */
    @Test
    void advanceRangesMatchBothSamples() throws IOException {
        for (String format : FORMATS) {
            advanceRangesMatchBothSamples(tables(format), format.equals("DTX3") ? "" : " in " + format);
        }
    }

    private static void advanceRangesMatchBothSamples(List<Map<String, int[]>> tables, String in)
            throws IOException {
        String text = Files.readString(PERFORMANCE);
        String header = "Advance minus unbuffered play";
        for (int i = 0; i < 2; i++) {
            String sample = List.of("Eleven dumps", "Kit").get(i) + in;
            int[] avg = over(tables.get(i), ADVANCE_AVG, WITHOUT_AVG);
            int[] most = over(tables.get(i), ADVANCE_MAX, WITHOUT_MAX);
            assertEquals(List.of(cycles(avg[0]) + " to " + cycles(avg[1]),
                    cycles(most[0]) + " to " + cycles(most[1])), Figures.row(text, header, sample));
            assertTrue(i == 1 || most[0] > 0 && avg[0] > 0,
                    sample + ": the advance is over the call without the ring on each tune");
        }
    }

    /** The buffered play call must be the same in both formats, and the range
     *  of the advance on average must be that in buffered.md. */
    @Test
    void theBufferedPlayCallIsTheSameInBothFormats() throws IOException {
        List<Map<String, int[]>> three = tables("DTX3");
        List<Map<String, int[]>> seven = tables("DTX7");
        for (int i = 0; i < 2; i++) {
            assertEquals(three.get(i).keySet(), seven.get(i).keySet(), "the tunes of both formats");
            for (Map.Entry<String, int[]> row : seven.get(i).entrySet()) {
                int[] of3 = Objects.requireNonNull(three.get(i).get(row.getKey()));
                assertEquals(of3[PLAY_AVG], row.getValue()[PLAY_AVG], row.getKey() + ": on average");
                assertEquals(of3[PLAY_MAX], row.getValue()[PLAY_MAX], row.getKey() + ": at most");
            }
        }
        List<String> ranges = new ArrayList<>();
        for (Map<String, int[]> dumps : List.of(seven.get(0), three.get(0))) {
            var advance = dumps.values().stream().mapToInt(n -> n[ADVANCE_AVG]).summaryStatistics();
            ranges.add(cycles(advance.getMin()) + " to " + cycles(advance.getMax()));
        }
        String said = "The advance needs " + ranges.get(0) + " cycles on average in DTX7, and "
                + ranges.get(1) + " in DTX3.";
        assertTrue(Files.readString(BUFFERED).replaceAll("\\s+", " ").contains(said), said);
    }

    /** Compares Q = 4 with the same dumps at Q = 1. */
    @Test
    void aPeriodMultipleReadsItsTable() throws IOException {
        Map<String, int[]> one = tables().get(0);
        List<Map<String, int[]>> period = tablesOf("## A period multiple", "tune");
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

    /** A constant of the rig. */
    private static int ofTheRig(String name) throws IOException {
        Matcher constant = Pattern.compile("(?m)^" + name + " = (\\d+)$")
                .matcher(Files.readString(RIG));
        assertTrue(constant.find(), "the rig has " + name);
        return Integer.parseInt(constant.group(1));
    }

    /** The average overhead of the buffered player in a row: the play call
     *  and the advance together, minus the call without the ring. */
    private static int overhead(int[] row) {
        return row[PLAY_AVG] + row[ADVANCE_AVG] - row[WITHOUT_AVG];
    }

    /** The limits for the split must be those of the rig, and the average
     *  overhead in each row must be within them. A tune with deferred
     *  starts has a separate F and separate limits, and one with a pitch
     *  source has separate limits. The rig compares the maximum, because the
     *  two maximum values in a row can come from different frames. */
    @Test
    void theLimitsOfSplitAreTheRigs() throws IOException {
        String text = Files.readString(PERFORMANCE);
        int mean = ofTheRig("SPLIT_MEAN");
        int deferring = ofTheRig("SPLIT_DEFER_MEAN");
        var limits = Figures.row(text, "Split limit", "`-split`");
        int f = Integer.parseInt(limits.getFirst());
        assertEquals(List.of(cycles(mean), cycles(ofTheRig("SPLIT_MOST"))),
                limits.subList(1, limits.size()));
        var rows = Figures.row(text, "Split limit", "`-split`, a deferred start");
        int fixed = Integer.parseInt(rows.getFirst().replace(",", ""));
        assertEquals(List.of(cycles(deferring), cycles(ofTheRig("SPLIT_DEFER_MOST"))),
                rows.subList(1, rows.size()));
        assertEquals(List.of(cycles(f), cycles(ofTheRig("SPLIT_PITCH_MEAN")),
                        cycles(ofTheRig("SPLIT_PITCH_MOST"))),
                Figures.row(text, "Split limit", "`-split`, a pitch source"));
        for (String format : FORMATS) {
            for (Map<String, int[]> table : tables(format)) {
                for (Map.Entry<String, int[]> row : table.entrySet()) {
                    int limit = DEFERRING.contains(row.getKey()) ? fixed + deferring : f + mean;
                    // the averages in the table are rounded
                    assertTrue(overhead(row.getValue()) <= limit + 2,
                            row.getKey() + " in " + format + ": the overhead is within the limit");
                }
            }
        }
        assertTrue(Files.readString(TOOLS).contains("(performance.md#a-buffered-core)"));
    }

    /** The limits are cycles because the overhead is the same at a longer
     *  period, where the call without the ring is cheaper. */
    @Test
    void theOverheadIsTheSameAtALongerPeriod() throws IOException {
        Map<String, int[]> one = tables().get(0);
        for (Map.Entry<String, int[]> row : tablesOf("## A period multiple", "tune").get(0).entrySet()) {
            int[] q1 = Objects.requireNonNull(one.get(row.getKey()));
            int[] q4 = row.getValue();
            assertTrue(q4[WITHOUT_AVG] < q1[WITHOUT_AVG], row.getKey() + ": the call without the ring");
            assertTrue(Math.abs(overhead(q4) - overhead(q1)) <= 10, row.getKey() + ": the overhead is "
                    + overhead(q1) + " cycles at Q = 1 and " + overhead(q4) + " at Q = 4");
        }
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

    /** The offsets of the fields in a slot of a row, after those that each
     *  slot has: the row, the events, the data of the syncs and the copy of
     *  the register block. */
    private static List<Integer> ofARow(int at) throws IOException {
        Map<String, Integer> player = PlayerTest.equates();
        int events = at + Objects.requireNonNull(player.get("ROW_MAX"));
        int syncs = events + 4 * Objects.requireNonNull(player.get("EV_SIZE"));
        return List.of(at, events, syncs, syncs + Objects.requireNonNull(player.get("SR_WORDS")));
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
            List<Integer> fields = new ArrayList<>(offsets);
            if (doc[0].equals("BINARIES.md")) {
                fields.addAll(ofARow(offsets.getLast()));
            }
            assertEquals(fields, read, doc[0] + "'s slot");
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
        Matcher runs = Pattern.compile("moveq\\s+#(\\d+),d3").matcher(act);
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
