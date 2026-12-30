package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.ToLongFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * Compares the figures for DTX7 and DTX3 in performance.md with each other.
 * The summary of the formats, the charts, the sentences with a figure and the
 * ranges in plan.md must follow from the tables of the play calls, which the
 * rig checks with {@code -cycles} (tools.md 17.1).
 */
final class FormatCostsTest {

    private static final Path PERFORMANCE = Path.of("doc/performance.md");
    private static final Path PLAN = Path.of("doc/history/plan.md");
    private static final Path REQUIREMENTS = Path.of("doc/requirements.md");
    private static final Path CHARTS = Path.of("doc/performance");
    private static final String TURRICAN = "Turrican - world 4-3";

    /** The columns of a table of play calls after the number of frames: the
     *  call on average and at most, and the advance in both. */
    private static final int MEAN = 1, MOST = 2, ADVANCE = 3, ADVANCE_AT_MOST = 4;

    /** The tunes whose longest call is longer in DTX7 than in DTX3. */
    private static final List<String> LONGER = List.of("Retrigger retune, built", "Circus Attractions 2");

    /** The columns of the table of the longest calls over all passes. */
    private static final int DTX7 = 1, DTX7_K2 = 3, DTX3 = 5;

    private static long number(String said) {
        return Long.parseLong(said.strip().replace(",", ""));
    }

    private static String string(long value) {
        return String.format(Locale.ROOT, "%,d", value);
    }

    /** The rows of the table with these first two headings, by tune. */
    private static Map<String, long[]> table(String first, String second) throws IOException {
        String text = Files.readString(PERFORMANCE);
        int at = text.indexOf("\n| " + first + " | " + second + " |");
        assertTrue(at >= 0, "performance.md has a table with the heading " + first);
        String[] lines = text.substring(at + 1).split("\n");
        Map<String, long[]> rows = new LinkedHashMap<>();
        for (int i = 2; lines[i].startsWith("|"); i++) {
            String[] cells = lines[i].substring(1, lines[i].length() - 1).split("\\|");
            long[] figures = new long[cells.length - 1];
            for (int c = 1; c < cells.length; c++) {
                figures[c - 1] = number(cells[c]);
            }
            rows.put(cells[0].strip(), figures);
        }
        assertEquals(11, rows.size(), "the tunes of the table with the heading " + first);
        return rows;
    }

    private static Map<String, long[]> dtx7(int unit) throws IOException {
        return table("tune, DTX7 at unit " + unit, "frames");
    }

    private static Map<String, long[]> dtx3() throws IOException {
        return table("tune", "frames");
    }

    private static Map<String, long[]> longest() throws IOException {
        return table("tune, longest call", "DTX7, two passes");
    }

    private static long mean(Map<String, long[]> calls, int column) {
        return Math.round(calls.values().stream().mapToLong(c -> c[column]).average().orElseThrow());
    }

    private static long least(Map<String, long[]> calls, int column) {
        return calls.values().stream().mapToLong(c -> c[column]).min().orElseThrow();
    }

    private static long most(Map<String, long[]> calls, int column) {
        return calls.values().stream().mapToLong(c -> c[column]).max().orElseThrow();
    }

    /** By how many per cent a value is below another one. */
    private static long shorter(long value, long than) {
        return Math.round(100.0 * (than - value) / than);
    }

    /** The smallest and the largest of these percentages over the tunes. */
    private static String range(Map<String, long[]> calls, ToLongFunction<String> of) {
        var all = calls.keySet().stream().mapToLong(of).summaryStatistics();
        return all.getMin() + "% to " + all.getMax() + "%";
    }

    private static long of(Map<String, long[]> calls, String tune, int column) {
        return Objects.requireNonNull(calls.get(tune), tune)[column];
    }

    /** Checks that performance.md has this text. */
    private static void sentence(String text) throws IOException {
        assertTrue(Files.readString(PERFORMANCE).replaceAll("\\s+", " ").contains(text),
                "performance.md: " + text);
    }

    @Test
    void theSummaryOfTheFormatsReadsTheirTables() throws IOException {
        String text = Files.readString(PERFORMANCE);
        long budget = Figures.value(Files.readString(REQUIREMENTS), "Call limit", "R4.5", 0);
        Map<String, long[]> longest = longest();
        List<String> flags = List.of("none", "`-k2`", "`-dtx3`");
        List<Map<String, long[]>> formats = List.of(dtx7(1), dtx7(2), dtx3());
        int[] columns = {DTX7, DTX7_K2, DTX3};
        String header = "flags of `ymxs-to-ymxr`";
        for (int i = 0; i < columns.length; i++) {
            Map<String, long[]> calls = formats.get(i);
            int all = columns[i];
            assertEquals(calls.keySet(), longest.keySet());
            for (Map.Entry<String, long[]> row : longest.entrySet()) {
                assertEquals(of(calls, row.getKey(), MOST), row.getValue()[all - 1], row.getKey());
                assertTrue(row.getValue()[all] >= row.getValue()[all - 1], row.getKey());
            }
            assertEquals(List.of(string(mean(calls, MEAN)), string(mean(calls, ADVANCE)),
                    string(most(longest, all))),
                    Figures.row(text, header, flags.get(i)).subList(2, 5), flags.get(i));
        }
        for (Map.Entry<String, List<String>> row : Figures.rows(text, header).entrySet()) {
            assertEquals(budget - number(row.getValue().get(4)), number(row.getValue().get(5)),
                    row.getKey());
        }
        for (Map.Entry<String, Integer> row : Map.of("Synergy Credits, all passes", DTX3,
                "Synergy Credits in DTX7, all passes", DTX7).entrySet()) {
            long peak = most(longest, row.getValue());
            assertEquals(List.of("11", string(budget), string(peak), string(budget - peak)),
                    Figures.row(text, "Closest to R4.5", row.getKey()));
        }
    }

    @Test
    void theSentencesReadTheTables() throws IOException {
        Map<String, long[]> longest = longest();
        Map<String, long[]> one = dtx7(1);
        Map<String, long[]> two = dtx7(2);
        Map<String, long[]> three = dtx3();
        long budget = Figures.value(Files.readString(REQUIREMENTS), "Call limit", "R4.5", 0);
        sentence("The longest call falls from " + string(most(longest, DTX3)) + " cycles in DTX3 to "
                + string(most(longest, DTX7)) + " in DTX7, "
                + Math.round(100.0 * most(longest, DTX7) / budget) + "% of the budget.");
        assertEquals(LONGER, longest.entrySet().stream()
                .filter(row -> row.getValue()[DTX7] >= row.getValue()[DTX3]).map(Map.Entry::getKey).toList());
        List<Long> longer = LONGER.stream().map(tune -> -shorter(of(longest, tune, DTX7),
                of(longest, tune, DTX3))).toList();
        sentence("In DTX7 it is shorter than in DTX3 on nine of the eleven tunes. It is " + longer.get(0)
                + "% longer on " + LONGER.get(0) + ", and " + longer.get(1) + "% longer on "
                + LONGER.get(1) + ".");
        sentence("no call of the eleven tunes in DTX7 is longer than " + string(most(one, MOST)) + " cycles.");
        sentence("In DTX7 the longest call of each of the eleven tunes is then "
                + range(longest, t -> shorter(of(longest, t, DTX7_K2), of(longest, t, DTX7))) + " shorter.");
        sentence("With `-k2` the mean call of the eleven tunes is " + shorter(mean(two, MEAN), mean(one, MEAN))
                + "% shorter in DTX7.");
        sentence("`-k2` makes their mean call " + shorter(mean(two, MEAN), mean(one, MEAN)) + "% shorter.");
        sentence("in DTX7 the mean call of each tune is "
                + range(one, t -> shorter(of(one, t, MEAN), of(three, t, MEAN)))
                + " shorter than in DTX3, because the advance needs " + mean(one, ADVANCE)
                + " cycles on average in place of " + mean(three, ADVANCE) + ".");
        sentence("the mean call in DTX7 is " + shorter(of(one, "Synergy Credits", MEAN),
                of(three, "Synergy Credits", MEAN)) + "% shorter than in DTX3 on Synergy Credits, and "
                + shorter(of(one, TURRICAN, MEAN), of(three, TURRICAN, MEAN)) + "% on " + TURRICAN + ".");
        String text = Files.readString(PERFORMANCE);
        int[] columns = {ADVANCE, ADVANCE_AT_MOST, MEAN, MOST};
        List<String> labels = List.of("Mean advance", "Advance in the costliest frame", "Mean call",
                "Peak call");
        for (int i = 0; i < columns.length; i++) {
            assertEquals(List.of(string(of(one, TURRICAN, columns[i])), string(of(two, TURRICAN, columns[i]))),
                    Figures.row(text, "measure in DTX7", labels.get(i)), labels.get(i));
        }
    }

    /** Each bar has a title with its tune, its format and its cycles. */
    @Test
    void eachBarIsAFigureOfTheTables() throws IOException {
        Map<String, long[]> longest = longest();
        Matcher bar = Pattern.compile("<title>(.+), DTX([37]): longest call ([\\d,]+) cycles</title>")
                .matcher(Files.readString(CHARTS.resolve("play.svg")));
        int bars = 0;
        for (; bar.find(); bars++) {
            assertEquals(of(longest, bar.group(1), bar.group(2).equals("7") ? DTX7 : DTX3),
                    number(bar.group(3)), bar.group());
        }
        assertEquals(22, bars, "play.svg has two bars for each tune");

        String chart = Files.readString(CHARTS.resolve("mean.svg"));
        Map<String, long[]> seven = dtx7(1);
        Map<String, long[]> three = dtx3();
        Matcher part = Pattern.compile("<title>(.+), DTX([37]): the (advance|rest of the call)"
                + " ([\\d,]+) cycles</title>").matcher(chart);
        int parts = 0;
        for (; part.find(); parts++) {
            Map<String, long[]> calls = part.group(2).equals("7") ? seven : three;
            long advance = of(calls, part.group(1), ADVANCE);
            assertEquals(part.group(3).equals("advance") ? advance
                    : of(calls, part.group(1), MEAN) - advance, number(part.group(4)), part.group());
        }
        assertEquals(44, parts, "mean.svg has two parts in each of its 22 bars");
        String finding = "DTX7 needs " + shorter(mean(seven, ADVANCE), mean(three, ADVANCE))
                + "% fewer cycles for the advance, and the rest of the call is equal";
        sentence("![" + finding + ".](performance/mean.svg)");
        assertTrue(chart.contains(finding), "mean.svg: " + finding);
        for (String tune : seven.keySet()) {
            // the means are whole numbers, without their fraction
            assertTrue(Math.abs(of(seven, tune, MEAN) - of(seven, tune, ADVANCE)
                    - of(three, tune, MEAN) + of(three, tune, ADVANCE)) <= 1, tune + ": the rest of the call");
        }
    }

    @Test
    void thePlanReadsTheRangesOfDtx7() throws IOException {
        String plan = Files.readString(PLAN);
        Map<String, long[]> calls = dtx7(1);
        assertEquals(List.of(string(least(calls, MEAN)), string(most(calls, MEAN)), range(calls,
                t -> Math.round(100.0 * of(calls, t, ADVANCE) / of(calls, t, MEAN)))),
                Figures.row(plan, "Across tunes in DTX7", "Mean call"));
        assertEquals(List.of(string(least(calls, MOST)), string(most(calls, MOST)), range(calls,
                t -> Math.round(100.0 * of(calls, t, ADVANCE_AT_MOST) / of(calls, t, MOST)))),
                Figures.row(plan, "Across tunes in DTX7", "Peak call"));
        var frame = calls.values().stream().mapToLong(c -> c[MEAN] - c[ADVANCE]).summaryStatistics();
        assertEquals(List.of(string(frame.getMin()), string(frame.getMax()), "Excluded"),
                Figures.row(plan, "Across tunes in DTX7", "Mean frame procedure"));
    }
}
