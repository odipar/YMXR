package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * buffered.md and its figures against performance.md, A buffered core.
 *
 * <p>The rig writes the figures into performance.md's tables (tools.md
 * 17.1, {@code -split}); buffered.md draws them and cites some in prose.
 * The title of each bar of a figure is its value, and each figure the
 * prose cites is read back here, so a table that changes fails this test
 * until buffered.md and its figures change with it.
 */
final class BufferedDocTest {

    private static final Path PERFORMANCE = Path.of("doc/performance.md");
    private static final Path BUFFERED = Path.of("doc/buffered.md");
    private static final Path FIGURES = Path.of("doc/buffered");

    /** The columns after the core: frames, then the three calls on average and at most. */
    private static final int WITHOUT_AVG = 1, WITHOUT_MAX = 2, PLAY_AVG = 3, PLAY_MAX = 4,
            ADVANCE_AVG = 5;

    /** The rows of each table of performance.md, A buffered core: tune to figures. */
    private static List<Map<String, int[]>> tables() throws IOException {
        String text = Files.readString(PERFORMANCE);
        int at = text.indexOf("## A buffered core");
        assertTrue(at >= 0, "performance.md has a section A buffered core");
        String section = text.substring(at, text.indexOf("\n## ", at + 5));
        List<Map<String, int[]>> tables = new ArrayList<>();
        Map<String, int[]> table = null;
        for (String line : section.split("\n")) {
            if (line.startsWith("| tune")) {
                table = new LinkedHashMap<>();
                tables.add(table);
            } else if (line.startsWith("| ") && table != null) {
                String[] cells = line.substring(1, line.length() - 1).split("\\|");
                int[] figures = new int[cells.length - 2];
                for (int i = 2; i < cells.length; i++) {
                    figures[i - 2] = Integer.parseInt(cells[i].trim().replace(",", ""));
                }
                table.put(cells[0].trim(), figures);
            }
        }
        assertEquals(2, tables.size(), "performance.md, A buffered core, has two tables");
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
                "3-left-to-play.svg", tables.get(1));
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
                    default -> most ? ADVANCE_AVG + 1 : ADVANCE_AVG;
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
    void theProseReadsThePerformanceTables() throws IOException {
        List<Map<String, int[]>> tables = tables();
        String prose = Files.readString(BUFFERED).replaceAll("\\s+", " ");
        int[] synergy = Objects.requireNonNull(tables.get(0).get("Synergy Credits"));
        int[] sync = Objects.requireNonNull(tables.get(1).get("sync"));
        int[] mapped = Objects.requireNonNull(tables.get(1).get("mapped"));

        String most = cycles(synergy[PLAY_MAX]) + " cycles against " + cycles(synergy[WITHOUT_MAX])
                + " on Synergy Credits";
        assertTrue(prose.contains(most), "buffered.md reads " + most);
        String average = cycles(synergy[PLAY_AVG]) + " and " + cycles(synergy[ADVANCE_AVG])
                + " cycles against " + cycles(synergy[WITHOUT_AVG]) + " on Synergy Credits";
        assertTrue(prose.contains(average), "buffered.md reads " + average);
        String left = cycles(sync[PLAY_AVG]) + " cycles against " + cycles(sync[WITHOUT_AVG])
                + " on average on `sync`";
        assertTrue(prose.contains(left), "buffered.md reads " + left);

        assertTrue(prose.contains("under two fifths of the call without the ring"));
        for (Map.Entry<String, int[]> row : tables.get(0).entrySet()) {
            int[] n = row.getValue();
            assertTrue(5 * n[PLAY_MAX] < 2 * n[WITHOUT_MAX], row.getKey()
                    + ": the buffered play call at most is under two fifths of the call without the ring");
            assertTrue(n[PLAY_AVG] + n[ADVANCE_AVG] > n[WITHOUT_AVG], row.getKey()
                    + ": the buffered play call and the advance together cost more than the call without the ring");
        }
        assertTrue(prose.contains("On `mapped` the advance runs part of the frames, and the play call"
                + " on average is under the call without the ring"));
        assertTrue(mapped[PLAY_AVG] < mapped[WITHOUT_AVG], "mapped: the buffered play call on average"
                + " is under the call without the ring");
        assertEquals(sync[0], sync[ADVANCE_AVG + 2], "sync leaves every frame to play");
    }
}
