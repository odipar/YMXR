package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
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
 * buffered.md and its figures against performance.md, A buffered core,
 * and the ring's layout in BINARIES.md 2.12 and buffered.md against the
 * player's equates.
 *
 * <p>The rig prints performance.md's lines of a buffered core and reads
 * them back (tools.md 17.1, {@code -split}); buffered.md draws them and
 * cites some in prose. The title of each bar of a figure is its value,
 * and each figure the prose cites is read back here, so a table that
 * changes fails this test until buffered.md and its figures change with
 * it.
 */
final class BufferedDocTest {

    private static final Path PERFORMANCE = Path.of("doc/performance.md");
    private static final Path BUFFERED = Path.of("doc/buffered.md");
    private static final Path BINARIES = Path.of("doc/BINARIES.md");
    private static final Path FIGURES = Path.of("doc/buffered");
    private static final Path EQUATES = Path.of("68k/player/equates.S");

    /** The columns after the core: frames, then the three calls on average and at most. */
    private static final int WITHOUT_AVG = 1, WITHOUT_MAX = 2, PLAY_AVG = 3, PLAY_MAX = 4,
            ADVANCE_AVG = 5, ADVANCE_MAX = 6;

    /** The rows of each table of performance.md, A buffered core: tune to figures. */
    private static List<Map<String, int[]>> tables() throws IOException {
        List<Map<String, int[]>> tables = tablesOf("## A buffered core");
        assertEquals(2, tables.size(), "performance.md, A buffered core, has two tables");
        return tables;
    }

    /** The rows of each table of a buffered core in a section of
     *  performance.md, a table whose second column is the core: tune to
     *  figures. */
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

    /** performance.md's table of the tunes past the bound of -split and
     *  within its tolerance: tune to the cycles past it on average and at
     *  most, 0 where the cell reads within. */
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

    /** The figures buffered.md cites from performance.md, A buffered
     *  core, and what it reads of every row. */
    @Test
    void theProseReadsThePerformanceTables() throws IOException {
        List<Map<String, int[]>> tables = tables();
        String prose = Files.readString(BUFFERED).replaceAll("\\s+", " ");
        int[] synergy = Objects.requireNonNull(tables.get(0).get("Synergy Credits"));
        int[] sync = Objects.requireNonNull(tables.get(1).get("sync"));
        int[] copies = Objects.requireNonNull(tables.get(1).get("sync-copies"));
        for (String cited : List.of(
                cycles(synergy[PLAY_MAX]) + " cycles against " + cycles(synergy[WITHOUT_MAX])
                        + " on Synergy Credits",
                cycles(synergy[PLAY_AVG]) + " and " + cycles(synergy[ADVANCE_AVG])
                        + " cycles against " + cycles(synergy[WITHOUT_AVG]) + " on Synergy Credits",
                cycles(sync[PLAY_AVG]) + " cycles against " + cycles(sync[WITHOUT_AVG])
                        + " on average on `sync`",
                "The advance is over the call without the ring on six of them, and level with it on"
                        + " `sync-copies`: " + cycles(copies[ADVANCE_AVG]) + " cycles against "
                        + cycles(copies[WITHOUT_AVG]) + " on average")) {
            assertTrue(prose.contains(cited), "buffered.md reads " + cited);
        }
        assertTrue(level(copies), "sync-copies: the advance within 0.1% of the call without the ring");
        assertTrue(prose.contains("under a third of the call without the ring"));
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

    /** The least and the most of the advance less the call without the
     *  ring over the rows. */
    private static int[] over(Map<String, int[]> table, int advance, int without) {
        int least = Integer.MAX_VALUE;
        int most = Integer.MIN_VALUE;
        for (int[] n : table.values()) {
            least = Math.min(least, n[advance] - n[without]);
            most = Math.max(most, n[advance] - n[without]);
        }
        return new int[] {least, most};
    }

    /** The advance on average within 0.1% of the call without the ring. */
    private static boolean level(int[] n) {
        return 1000 * Math.abs(n[ADVANCE_AVG] - n[WITHOUT_AVG]) <= n[WITHOUT_AVG];
    }

    /** The ranges performance.md, A buffered core, cites are its tables':
     *  the advance over the call without the ring on each of the eleven,
     *  and of the kit's seven on six on average, level with it on
     *  `sync-copies`, and on each at most. */
    @Test
    void thePerformanceProseReadsItsTables() throws IOException {
        List<Map<String, int[]>> tables = tables();
        String text = Files.readString(PERFORMANCE).replaceAll("\\s+", " ");
        Map<String, int[]> eleven = tables.get(0);
        int[] avg = over(eleven, ADVANCE_AVG, WITHOUT_AVG);
        int[] most = over(eleven, ADVANCE_MAX, WITHOUT_MAX);
        String cited = "The advance is over the call without the ring by " + cycles(avg[0])
                + " to " + cycles(avg[1]) + " cycles on average and by " + cycles(most[0])
                + " to " + cycles(most[1]) + " at most";
        assertTrue(text.contains(cited), "performance.md reads " + cited);
        assertTrue(avg[0] > 0 && most[0] > 0,
                "the advance is over the call without the ring on each of the eleven");
        Map<String, int[]> six = new LinkedHashMap<>(tables.get(1));
        int[] copies = Objects.requireNonNull(six.remove("sync-copies"));
        avg = over(six, ADVANCE_AVG, WITHOUT_AVG);
        most = over(tables.get(1), ADVANCE_MAX, WITHOUT_MAX);
        cited = "On six of them the advance is over the call without the ring by " + cycles(avg[0])
                + " to " + cycles(avg[1]) + " cycles on average, and on `sync-copies` level with it, "
                + cycles(copies[ADVANCE_AVG]) + " cycles against " + cycles(copies[WITHOUT_AVG])
                + ". At most the advance is over it by " + cycles(most[0]) + " to " + cycles(most[1])
                + " cycles on each of the seven";
        assertTrue(text.contains(cited), "performance.md reads " + cited);
        assertTrue(avg[0] > 0 && most[0] > 0,
                "the advance is over the call without the ring on the six on average, and on the seven at most");
        assertTrue(level(copies), "sync-copies: the advance within 0.1% of the call without the ring");
    }

    /** performance.md, A period multiple: the eleven at a Q of 4 against
     *  the first table of A buffered core, and the figures buffered.md
     *  cites from them. */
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
        String text = Files.readString(PERFORMANCE).replaceAll("\\s+", " ");
        String[] words = {"none", "one", "two", "three", "four", "five", "six", "seven", "eight",
            "nine", "ten", "eleven"};
        int[] turrican = Objects.requireNonNull(four.get("Turrican - world 4-3"));
        String most = "higher at most on " + words[higher] + ": on Turrican - world 4-3, "
                + cycles(Objects.requireNonNull(one.get("Turrican - world 4-3"))[ADVANCE_MAX])
                + " cycles at a Q of 1 are " + cycles(turrican[ADVANCE_MAX]) + " at a Q of 4";
        assertTrue(text.contains(most), "performance.md reads " + most);
        int[] synergy1 = Objects.requireNonNull(one.get("Synergy Credits"));
        int[] synergy4 = Objects.requireNonNull(four.get("Synergy Credits"));
        String cited = "At a Q of 4 on Synergy Credits the advance is " + cycles(synergy4[ADVANCE_AVG])
                + " cycles on average against " + cycles(synergy1[ADVANCE_AVG]) + ", and "
                + cycles(synergy4[ADVANCE_MAX]) + " at most against " + cycles(synergy1[ADVANCE_MAX]);
        assertTrue(Files.readString(BUFFERED).replaceAll("\\s+", " ").contains(cited),
                "buffered.md reads " + cited);
    }

    private static final Path RIG = Path.of("68k/test/emu/test_ymxr.py");
    private static final Path TOOLS = Path.of("doc/tools.md");

    /** The bound of -split as performance.md, buffered.md and tools.md
     *  read it: F, the rig's tolerance of SPLIT_TOLERANCE cycles or
     *  SPLIT_SHARE percent of the bound, the larger, or SPLIT_TUNES's on
     *  average of a tune, and the cycles past the bound of each kit tune
     *  within the tolerance, against the tables. */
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
        String text = Files.readString(PERFORMANCE).replaceAll("\\s+", " ");
        Matcher said = Pattern.compile("F the least a frame without code and without a register"
                + " write costs over the call without the ring: ([\\d,]+) cycles on these tunes")
                .matcher(text);
        assertTrue(said.find(), "performance.md reads F");
        int f = Integer.parseInt(said.group(1).replace(",", ""));
        assertTrue(text.contains("F " + cycles(f) + " cycles on these tunes as well"),
                "performance.md reads the kit's F as the eleven's");
        assertTrue(text.contains("a tune within " + tolerance + " cycles or " + percent
                + "% of the bound past it, the larger, counts as within it"),
                "performance.md reads the tolerance");
        Map<String, int[]> past = pastTheBound();
        List<Map<String, int[]>> tables = tables();
        assertTrue(tables.get(1).keySet().containsAll(past.keySet()),
                "performance.md's tunes past the bound are the kit's");
        // The tables round each average, so the bound on average is read
        // within 2 cycles; at most the table's two figures may come from
        // two frames, so their sum is the most the frame of both is.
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
        assertTrue(text.contains("`cuts` has a tolerance of " + ofCuts + " cycles on average"),
                "performance.md reads the tolerance of cuts");
        assertEquals(Set.of("deferred", "cuts"), past.keySet(), "the tunes within the tolerance");
        int[] deferred = Objects.requireNonNull(past.get("deferred"));
        int[] cuts = Objects.requireNonNull(past.get("cuts"));
        String buffered = Files.readString(BUFFERED).replaceAll("\\s+", " ");
        String cited = "on `mapped`, `cut`, `copy-from-frame`, `sync` and `sync-copies`. The two"
                + " others are within the tolerance past it, " + tolerance + " cycles or " + percent
                + "% of the bound, the larger, and on `cuts` " + ofCuts + " cycles on average:"
                + " `deferred` is " + cycles(deferred[0]) + " cycles past the bound on average and "
                + (deferred[1] == 0 ? "within it" : cycles(deferred[1])) + " at most, and `cuts` "
                + cycles(cuts[0]) + " on average";
        assertTrue(buffered.contains(cited), "buffered.md reads " + cited);
        assertTrue(Files.readString(TOOLS).contains("within " + tolerance + " cycles or " + percent
                + "% of the bound past it, the larger, or on `cuts` within " + ofCuts
                + " cycles on average, the run lists the tune within the tolerance"),
                "tools.md 17.1 reads the tolerance");
    }

    /** The figures buffered.md cites from the tools: G of a subtune
     *  (Sndh), the frame of a PAL VBL and the frame a timer counts at
     *  88 Hz (Prg). */
    @Test
    void theToolsFiguresAreTheTools() throws IOException {
        String text = Files.readString(BUFFERED).replaceAll("\\s+", " ");
        Matcher g = Pattern.compile("0 for a subtune that runs no effect, (\\d+) MFP cycles"
                + " for one that syncs a voice, and (\\d+) for any other").matcher(text);
        assertTrue(g.find(), "buffered.md cites G of a subtune");
        assertEquals(Sndh.G_SYNCS, Integer.parseInt(g.group(1)));
        assertEquals(Sndh.G_EFFECTS, Integer.parseInt(g.group(2)));
        assertTrue(text.contains("L is the time from one play call to the next: "
                + Prg.VBL_FRAME + " from a PAL VBL"), "buffered.md cites the VBL's frame");
        Matcher timer = Pattern.compile("([\\d,]+) MFP cycles at (\\d+) Hz, ([\\d.]+)% short")
                .matcher(text);
        assertTrue(timer.find(), "buffered.md cites a frame of the frame timer");
        int rate = Integer.parseInt(timer.group(2));
        int length = Prg.length(Prg.timer(rate), rate);
        assertEquals(cycles(length), timer.group(1));
        assertEquals(String.format(Locale.ROOT, "%.2f",
                        100.0 * (Prg.MFP_CLOCK - length * (double) rate) / Prg.MFP_CLOCK),
                timer.group(3));
    }

    /** The rows of the table whose header line is marker, as cells, the header left out. */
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

    /** The equates of equates.S whose name begins with prefix, each a
     *  number or a sum of a number and equates above it, those the raster
     *  monitor adds at 0. */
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

    /** A slot as BINARIES.md 2.12 and buffered.md lay it out is the slot
     *  of the player's equates, and the ring's header is the same in the
     *  two documents. */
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

    /** The limit of G in BINARIES.md 2.12 is the player's: the runs of
     *  ymxr_pnact less the one its loop ends after, without another test;
     *  and the G of the tools against it, at the shortest periods of the
     *  MFP. */
    @Test
    void theLimitOfGIsThePlayers() throws IOException {
        String text = Files.readString(BINARIES).replaceAll("\\s+", " ");
        String player = Files.readString(Path.of("68k/player/buffer.S"));
        String act = player.substring(player.indexOf("\nymxr_pnact:"));
        Matcher runs = Pattern.compile("moveq\\s+#(\\d+),d3\\s+\\.again:").matcher(act);
        assertTrue(runs.find(), "ymxr_pnact has no count of its runs");
        int most = Integer.parseInt(runs.group(1));
        Matcher limit = Pattern.compile("from the call to the event, (\\d+) at most\\. With a"
                + " (\\d+)nd, .* So G is below (\\d+) times the shortest T of the tune\\. The G a"
                + " tool writes \\(4\\.11\\) is below that limit: (\\d+) at each period of the MFP,"
                + " and (\\d+) at a T of (\\d+) or more\\. A T of (\\d+) is (\\d+) cycles of the"
                + " 68000, fewer than the (\\d+) of an interrupt's entry").matcher(text);
        assertTrue(limit.find(), "BINARIES.md 2.12 has no limit of G");
        int[] read = new int[limit.groupCount()];
        for (int i = 0; i < read.length; i++) {
            read[i] = Integer.parseInt(limit.group(i + 1));
        }
        Map<String, Integer> equates = PlayerTest.equates();
        int period = Sndh.G_SYNCS / most + 1;
        long cycles = (long) (period - 1) * Objects.requireNonNull(equates.get("CPU_CLOCK"))
                / Objects.requireNonNull(equates.get("MFP_CLOCK"));
        Matcher entry = Pattern.compile("(?m)^ENTRY = (\\d+)").matcher(Files.readString(RIG));
        assertTrue(entry.find(), "the rig has no ENTRY");
        assertEquals(List.of(most, most + 1, most, Sndh.G_EFFECTS, Sndh.G_SYNCS, period, period - 1,
                (int) cycles, Integer.parseInt(entry.group(1))),
                Arrays.stream(read).boxed().toList(), "BINARIES.md 2.12's limit of G");
        assertTrue(Sndh.G_EFFECTS < most * 4, "the MFP's shortest period is 4 of its cycles");
        assertTrue(cycles < read[8], "a period below the limit is shorter than an interrupt");
        assertTrue(text.contains("0 to 32,767, and below " + most + " times the shortest period"),
                "the header's G");
    }
}
