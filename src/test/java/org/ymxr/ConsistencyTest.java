package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.ToLongFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.ymxr.doc.Documents;
import org.junit.jupiter.api.Test;

/**
 * Checks the documents against each other: every reference that can be
 * followed, and every figure that can be calculated again.
 *
 * <p>{@code HouseStyleTest} compares the text with {@code AGENTS.md}, and
 * {@code GlossaryTest} compares the terms with the glossary. This test checks
 * the numbers and the references, which can become wrong when a document is
 * edited: a requirement gets another number, a section gets another name, a
 * column is added, or a ratio stays while its figures change.
 */
final class ConsistencyTest {

    private static final Path SPEC = Path.of("doc/SPEC.md");
    private static final Path REQ = Path.of("doc/requirements.md");
    private static final Path GLO = Path.of("doc/glossary.md");
    private static final Path TERM = Path.of("doc/terminology.md");
    private static final Path EXP = Path.of("doc/experiments.md");
    private static final Path PERF = Path.of("doc/performance.md");
    private static final Path PLAN = Path.of("doc/history/plan.md");
    private static final Path WRITING = Path.of("doc/writing.md");
    private static final Path OPPORTUNITIES = Path.of("doc/history/opportunities.md");
    private static final Path RELEASES = Path.of("doc/RELEASES.md");

    /** Every document of the repository, for all tests here. dist/ is the
     *  output of release/publish.sh, which git ignores, and its copy of
     *  wasm/README.md has links to files that are not in the zip. The
     *  checkouts of other branches in .claude/worktrees/ are ignored by git
     *  too. */
    private static final List<Path> DOCUMENTS = documents();

    private static List<Path> documents() {
        try (java.util.stream.Stream<Path> tree = Files.walk(Path.of("."))) {
            return tree.filter(Files::isRegularFile)
                    .filter(at -> at.toString().endsWith(".md"))
                    .filter(at -> !at.toString().contains("/target/"))
                    .filter(at -> !at.toString().startsWith("./dist/"))
                    .filter(at -> !at.toString().startsWith("./.claude/worktrees/"))
                    .filter(at -> !at.toString().contains("/.git"))
                    .sorted()
                    .toList();
        } catch (IOException unreadable) {
            throw new IllegalStateException(unreadable);
        }
    }

    private static String read(Path p) throws IOException {
        return Files.readString(p);
    }

    /** A pattern for a sentence in a document, in which each space can be the
     *  end of a line. */
    private static Pattern wrapped(String claim) {
        return Pattern.compile(claim.replace(" ", "\\s+"));
    }

    /** The rows of the column table: the first and the last index, and the
     *  text. */
    private static List<Object[]> columnTable(String spec) {
        int at = spec.indexOf("| column | what it reaches |");
        assertTrue(at >= 0, "SPEC.md has no column table");
        String block = spec.substring(at, spec.indexOf("\n\n", at));
        Matcher m = Pattern.compile("^\\| (\\d+)(?: to (\\d+))? \\| ([^|]+) \\|$",
                Pattern.MULTILINE).matcher(block);
        List<Object[]> rows = new ArrayList<>();
        while (m.find()) {
            int first = Integer.parseInt(m.group(1));
            int last = m.group(2) == null ? first : Integer.parseInt(m.group(2));
            rows.add(new Object[] {first, last, m.group(3).trim()});
        }
        return rows;
    }

    @Test
    void everyColumnIsNamedAsTheSpecificationNamesIt() throws IOException {
        // The report names a column in every row, so the names must be those
        // of the table in SPEC.md (AGENTS.md, one vocabulary).
        List<Object[]> rows = columnTable(read(SPEC));
        List<String> astray = new ArrayList<>();
        for (Object[] r : rows) {
            int first = (Integer) r[0];
            int last = (Integer) r[1];
            String reaches = (String) r[2];
            for (int c = first; c <= last; c++) {
                String name = Tune.name(c);
                // A row has the name of the column, and can have more after a
                // comma: "R0, voice A tone period, fine", "effect 0 timer
                // control, Timer A's control register".
                boolean named = reaches.equals(name) || reaches.startsWith(name + ",");
                if (first == last && !named) {
                    astray.add("column " + c + " is named " + name
                            + " and the table reads " + reaches);
                } else if (first != last && (c - Columns.EFFECT) / 4
                        != (first - Columns.EFFECT) / 4) {
                    astray.add("column " + c + " falls outside the effect of its row");
                }
            }
        }
        assertEquals(List.of(), astray, "a column's name is not the specification's");
        assertEquals("R0", Tune.name(0));
        assertEquals("effect 3 timer count", Tune.name(Columns.C - 1));
    }

    @Test
    void theColumnTableFitsTheSchema() throws IOException {
        String spec = read(SPEC);
        List<Object[]> rows = columnTable(spec);
        int columns = 0;
        int next = 0;
        List<String> gaps = new ArrayList<>();
        List<String> astray = new ArrayList<>();
        for (Object[] r : rows) {
            int first = (Integer) r[0];
            int last = (Integer) r[1];
            if (first != next) {
                gaps.add("column " + next + " is where " + first + " is");
            }
            // columns 0 to 13 write R0 to R13, one register each
            if (first <= 13 && !((String) r[2]).startsWith("R" + first + ",")) {
                astray.add("column " + first + " reads " + r[2]);
            }
            next = last + 1;
            columns += last - first + 1;
        }
        assertTrue(gaps.isEmpty(), () -> "the column indices break: " + gaps);
        assertTrue(astray.isEmpty(), () -> "a register column is not its"
                + " register: " + astray);

        var limit = Figures.row(read(REQ), "Schema limit", "R3.4");
        long max = number(limit.getFirst());
        assertEquals(Tune.REACH, number(limit.get(2)));
        assertEquals(2 * max * (max - 1), number(limit.get(1)));
        assertTrue(2 * max * (max - 1) <= Tune.REACH && 2 * max * (max + 1) > Tune.REACH);
        assertEquals(Columns.WHOLE, columns);
        assertEquals(Columns.ALL + 3, Figures.value(spec, "Layout", "Full version " + Tune.LENGTH, 0));
        String full = "Full versions " + Tune.PITCH + " and " + Tune.PITCH_CUT;
        assertEquals(columns, Figures.value(spec, "Layout", full, 0));
        assertEquals(columns + 1, Figures.value(spec, "Layout", full + " with bar", 0));
        assertTrue(columns < max);
    }

    @Test
    void everyRequirementCitedIsDefined() throws IOException {
        Set<String> defined = new TreeSet<>();
        Matcher d = Pattern.compile("^- \\*\\*(R\\d+\\.\\d+)\\*\\*",
                Pattern.MULTILINE).matcher(read(REQ));
        while (d.find()) {
            defined.add(d.group(1));
        }
        List<String> dangling = new ArrayList<>();
        // A reference with DTX before it is to a requirement of DTX and not
        // of this repository. For example, tools.md refers to R5.6 and R5.11
        // of DTX for the unit. These are removed first.
        Pattern theirs = Pattern.compile("DTX'?s?\\s+R\\d+\\.\\d+(\\s+and\\s+R\\d+\\.\\d+)*");
        for (Path p : DOCUMENTS) {
            Matcher c = Pattern.compile("\\bR\\d+\\.\\d+\\b")
                    .matcher(theirs.matcher(read(p)).replaceAll(""));
            while (c.find()) {
                if (!defined.contains(c.group())) {
                    dangling.add(p + " cites " + c.group());
                }
            }
        }
        assertTrue(dangling.isEmpty(), () -> String.join("\n", dangling)
                + "\nrequirements.md defines " + defined);
    }

    @Test
    void everySectionCitedExists() throws IOException {
        String spec = read(SPEC);
        Set<String> headings = new TreeSet<>();
        Matcher h = Pattern.compile("^#{2,3} (\\d+(?:\\.\\d+)?)\\.? ",
                Pattern.MULTILINE).matcher(spec);
        while (h.find()) {
            headings.add(h.group(1));
        }
        List<String> missing = new ArrayList<>();
        Matcher r = Pattern.compile("[Ss]ection (\\d+(?:\\.\\d+)?)|\\((\\d\\.\\d+)"
                + "(?:, (\\d\\.\\d+))?(?:, (\\d\\.\\d+))?\\)").matcher(spec);
        while (r.find()) {
            for (int g = 1; g <= r.groupCount(); g++) {
                String ref = r.group(g);
                if (ref != null && !headings.contains(ref)) {
                    missing.add("SPEC.md points at " + ref);
                }
            }
        }
        assertTrue(missing.isEmpty(), () -> String.join("\n", missing)
                + "\nits headings are " + headings);
    }

    /** Every row of the glossary: the term and the document that it refers
     *  to. */
    @Test
    void theGlossaryIsInOrder() throws IOException {
        List<String[]> rows = Documents.glossaryRows(read(GLO));
        assertTrue(rows.size() > 40, () -> "the glossary read as " + rows.size()
                + " rows");
        List<String> wrong = Documents.outOfOrder(rows);
        assertTrue(wrong.isEmpty(), () -> String.join("\n", wrong));
    }

    @Test
    void everyGlossaryRowPointsSomewhereReal() throws IOException {
        Set<String> sections = new TreeSet<>();
        Matcher h = Pattern.compile("^## (.+)$", Pattern.MULTILINE)
                .matcher(read(TERM));
        while (h.find()) {
            sections.add(h.group(1).trim().toLowerCase());
        }
        List<String> bad = new ArrayList<>();
        for (String[] row : Documents.glossaryRows(read(GLO))) {
            String where = row[2];
            if (where.startsWith("terminology.md,")) {
                String named = where.substring("terminology.md,".length())
                        .trim().toLowerCase();
                if (!sections.contains(named)) {
                    bad.add(row[0] + " points at terminology.md's \"" + named
                            + '"');
                }
            } else {
                String file = where.split("[ ,;]")[0];
                if (file.endsWith(".md")
                        && !Files.exists(Path.of("doc", file))
                        && !Files.exists(Path.of(file))) {
                    bad.add(row[0] + " points at " + file);
                }
            }
        }
        assertTrue(bad.isEmpty(), () -> String.join("\n", bad)
                + "\nterminology.md has " + sections);
    }

    @Test
    void everyLinkResolves() throws IOException {
        List<String> broken = Documents.links(DOCUMENTS);
        assertTrue(broken.isEmpty(), () -> String.join("\n", broken));
    }

    @Test
    void theToneShareIsTheSumOfTheThreeParts() throws IOException {
        var shares = Figures.row(read(EXP), "Share", "Packed bytes");
        double sum = shares.subList(0, 3).stream()
                .mapToDouble(s -> Double.parseDouble(s.replace("%", ""))).sum();
        assertEquals(Math.round(sum * 10) / 10.0 + "%", shares.get(3));
    }

    @Test
    void theEnvelopeSavingIsTheDifferenceItReports() throws IOException {
        String text = read(EXP);
        var cells = Figures.row(text, "Three columns", "Envelope");
        long saved = number(cells.get(1)) - number(cells.get(0));
        assertEquals(saved, number(cells.get(2)));
        long whole = Figures.value(text, "", "DTX2 files at `k` = 1", 0);
        assertEquals(Math.round(saved * 1000.0 / whole) / 10.0 + "%", cells.get(3));
    }

    /**
     * The sums and the savings in opportunities.md must follow from its
     * figures. A frame is the play call and the ticks, which are rounded one
     * by one, so the sum can differ by 1. The summary has the lowest and the
     * highest saving with lean ticks, and those of the changes in the player,
     * with DTX3 and with DTX7. The estimate of all proposals is the play call
     * with DTX7 less the cycles that the groups save in the prototype.
     */
    @Test
    void theSavingsOfTheOpportunitiesFollowFromTheirFigures() throws IOException {
        String text = read(OPPORTUNITIES);
        var frames = Figures.rows(text, "Cost of a frame");
        var parts = Figures.rows(text, "Play call and ticks");
        assertEquals(frames.keySet(), parts.keySet());
        List<Long> lean = new ArrayList<>();
        for (var row : frames.entrySet()) {
            String tune = row.getKey();
            var frame = row.getValue();
            var part = Figures.row(text, "Play call and ticks", tune);
            long today = number(frame.get(1));
            long changed = number(frame.get(2));
            assertEquals(today, number(part.get(0)) + number(part.get(2)), 1.0, tune);
            assertEquals(changed, number(part.get(1)) + number(part.get(3)), 1.0, tune);
            assertEquals(saved(today, changed) + "%", frame.get(3), tune);
            if (!frame.get(4).equals("not run")) {
                lean.add(saved(today, number(frame.get(4))));
                assertEquals(lean.getLast() + "%", frame.get(5), tune);
            }
        }
        lean.sort(null);
        assertTrue(wrapped("become " + lean.getFirst() + "% to " + lean.getLast()
                + "% cheaper").matcher(text).find(),
                "the summary has another range for lean ticks");
        List<Long> built = new ArrayList<>();
        for (var row : Figures.rows(text, "In the player, a frame").entrySet()) {
            var part = row.getValue();
            built.add(saved(number(part.get(0)) + number(part.get(2)),
                    number(part.get(1)) + number(part.get(3))));
            assertEquals(built.getLast() + "%", part.get(4), row.getKey());
        }
        built.sort(null);
        assertTrue(wrapped("save " + built.getFirst() + "% to " + built.getLast()
                + "% of a frame").matcher(text).find(),
                "the summary has another range for the player");
        for (var memory : Figures.rows(text, "Tunes, in bytes").entrySet()) {
            var bytes = memory.getValue();
            assertEquals(number(bytes.get(2)), number(bytes.get(0))
                    + number(bytes.get(1)), memory.getKey());
        }
        var readers = Figures.rows(text, "Reader, cycles a row");
        var mean = Figures.row(text, "Reader, cycles a row", "Mean").stream()
                .mapToLong(ConsistencyTest::number).toArray();
        for (int column = 0; column < mean.length; column++) {
            long sum = -mean[column];
            for (var reader : readers.values()) {
                sum += number(reader.get(column));
            }
            assertEquals(mean[column], (double) sum / (readers.size() - 1), 0.5,
                    "the mean in column " + column);
        }
        long fromDefault = mean[0] - mean[2];
        long fromSix = mean[1] - mean[2];
        for (String said : List.of(
                "saves " + fromDefault + " cycles a frame against DTX3, and "
                        + fromSix + " against DTX6",
                fromDefault + " fewer than with DTX3, " + fromSix + " fewer than with DTX6",
                "save " + (mean[2] - mean[3]) + " cycles a row in the reader")) {
            assertTrue(wrapped(said).matcher(text).find(), said);
        }
        List<Long> sevenCalls = new ArrayList<>();
        List<Long> sevenFrames = new ArrayList<>();
        for (var row : Figures.rows(text, "With DTX7, a frame").entrySet()) {
            var seven = row.getValue();
            var inPlayer = Figures.row(text, "In the player, a frame", row.getKey());
            assertEquals(List.of(inPlayer.get(0), inPlayer.get(3)),
                    List.of(seven.get(0), seven.get(2)), row.getKey());
            sevenCalls.add(saved(number(seven.get(0)), number(seven.get(1))));
            sevenFrames.add(saved(number(inPlayer.get(0)) + number(inPlayer.get(2)),
                    number(seven.get(1)) + number(seven.get(2))));
            assertEquals(List.of(sevenCalls.getLast() + "%", sevenFrames.getLast() + "%"),
                    seven.subList(3, 5), row.getKey());
        }
        sevenCalls.sort(null);
        sevenFrames.sort(null);
        assertTrue(wrapped("is " + sevenCalls.getFirst() + "% to " + sevenCalls.getLast()
                + "% cheaper than before, and a frame with its ticks " + sevenFrames.getFirst()
                + "% to " + sevenFrames.getLast() + "%").matcher(text).find(),
                "the summary has another range for DTX7");
        List<Long> calls = new ArrayList<>();
        List<Long> whole = new ArrayList<>();
        for (var row : Figures.rows(text, "All proposals, a frame").entrySet()) {
            var all = row.getValue();
            var inPlayer = Figures.row(text, "In the player, a frame", row.getKey());
            var reader = Figures.row(text, "Reader, cycles a row", row.getKey());
            assertEquals(List.of(inPlayer.get(0), inPlayer.get(2)), List.of(all.get(0), all.get(2)),
                    row.getKey());
            var seven = Figures.row(text, "With DTX7, a frame", row.getKey());
            assertEquals(number(seven.get(1)) - number(reader.get(2)) + number(reader.get(3)),
                    number(all.get(1)), row.getKey());
            calls.add(saved(number(all.get(0)), number(all.get(1))));
            whole.add(saved(number(all.get(0)) + number(all.get(2)),
                    number(all.get(1)) + number(all.get(3))));
            assertEquals(List.of(calls.getLast() + "%", whole.getLast() + "%"),
                    all.subList(4, 6), row.getKey());
        }
        calls.sort(null);
        whole.sort(null);
        assertTrue(wrapped("becomes " + calls.getFirst() + "% to " + calls.getLast()
                + "% cheaper, and a frame with its ticks " + whole.getFirst() + "% to "
                + whole.getLast() + "%").matcher(text).find(),
                "the summary has another range for all proposals");
    }

    /** The savings of short loops in opportunities.md must follow from the
     *  cycles in its table, and its summary and the release notes must have
     *  the figures of the two songs. The bytes that a file gains or loses are
     *  those of the core and of the pages in the workspace. */
    @Test
    void theSavingsOfShortLoopsFollowFromTheirFigures() throws IOException {
        String text = read(OPPORTUNITIES);
        Map<String, Long> fewer = new LinkedHashMap<>();
        Map<String, Long> percent = new LinkedHashMap<>();
        for (var row : Figures.rows(text, "Short loops, a frame").entrySet()) {
            var part = row.getValue();
            long before = number(part.get(0)) + number(part.get(2));
            long now = number(part.get(1)) + number(part.get(3));
            assertEquals(saved(before, now) + "%", part.get(4), row.getKey());
            // the longest run of a song comes last
            String song = row.getKey().substring(0, row.getKey().indexOf(','));
            fewer.put(song, before - now);
            percent.put(song, saved(before, now));
        }
        Map<String, Long> core = new LinkedHashMap<>();
        Map<String, Long> file = new LinkedHashMap<>();
        for (var row : Figures.rows(text, "SNDH file, in bytes").entrySet()) {
            var bytes = row.getValue();
            core.put(row.getKey(), number(bytes.get(1)) - number(bytes.get(0)));
            file.put(row.getKey(), number(bytes.get(3)) - number(bytes.get(2)));
        }
        assertEquals(core.get("Imperium"), file.get("Imperium"));
        long smaller = -of(file, "Eeyore");
        String flat = text.replaceAll("\\s+", " ");
        for (String said : List.of(
                "saves [another " + of(percent, "Eeyore") + "%](#in-the-player) in Eeyore",
                "another " + string(of(fewer, "Imperium")) + " in Imperium and "
                        + string(of(fewer, "Eeyore")) + " in Eeyore",
                "another " + string(of(core, "Imperium")) + " in Imperium, but "
                        + string(smaller) + " less in Eeyore",
                "leaves " + string(of(core, "Eeyore") + smaller)
                        + " bytes out of the workspace")) {
            assertTrue(flat.contains(said), said);
        }
        long whole = number(Figures.row(text, "SNDH file, in bytes", "Eeyore").get(2));
        String said = "a frame costs " + string(of(fewer, "Eeyore"))
                + " cycles less and the file is " + Math.round(smaller * 100.0 / whole)
                + "% smaller, and in another a frame costs " + string(of(fewer, "Imperium"))
                + " less";
        assertTrue(read(RELEASES).replaceAll("\\s+", " ").contains(said), said);
    }

    private static long of(Map<String, Long> figures, String song) {
        return Objects.requireNonNull(figures.get(song), song);
    }

    /** The part of a cost that a change saves, in whole percents. */
    private static long saved(long today, long changed) {
        return Math.round((today - changed) * 100.0 / today);
    }

    /** The change from one figure to another in percent, with one decimal, and
     *  without a sign if it rounds to 0. */
    private static String change(long from, long to) {
        String percent = String.format(java.util.Locale.ROOT, "%.1f", (to - from) * 100.0 / from);
        if (percent.equals("0.0") || percent.equals("-0.0")) {
            return "0.0%";
        }
        return (percent.startsWith("-") ? "" : "+") + percent + "%";
    }

    /**
     * The sums in dtx7/measurements.md for one tune with its player must
     * follow from the tables of the ten tunes there: with one ring in a page,
     * with {@code -pairs}, and with {@code -pairs -m96}. A tune that keeps a
     * ring of more than 128 bytes has the same figures in the first two, and
     * one with a ring of 96 bytes in the last two. The guide and the release
     * notes must have the changes with {@code -pairs}.
     */
    @Test
    void theSumsOfOneTuneWithItsPlayerFollowFromItsTables() throws IOException {
        String text = read(Path.of("doc/dtx7/measurements.md"));
        var memory = Figures.rows(text, "Tune, memory in bytes");
        assertEquals(10, memory.size());
        assertEquals(memory.keySet(), Figures.rows(text, "Tune, play call in cycles").keySet());
        assertEquals(memory.keySet(), Figures.rows(text, "Tune, with 96 bytes").keySet());
        // the file, the state block, the mean, the p99, the peak, and the peak
        // without square-sync
        long[][] all = new long[3][6];
        int two = 0;
        for (var row : memory.entrySet()) {
            String tune = row.getKey();
            var bytes = row.getValue();
            var call = Figures.row(text, "Tune, play call in cycles", tune);
            var last = Figures.row(text, "Tune, with 96 bytes", tune);
            var said = List.of(
                    List.of(bytes.get(7), bytes.get(5), call.get(0), call.get(3), call.get(5)),
                    List.of(bytes.get(8), bytes.get(6), call.get(1), call.get(4), call.get(6)),
                    List.of(last.get(2), last.get(1), last.get(4), last.get(6), last.get(7)));
            long[][] one = new long[3][];
            for (int i = 0; i < 3; i++) {
                one[i] = said.get(i).stream().mapToLong(ConsistencyTest::number).toArray();
                for (int at = 0; at < 4; at++) {
                    all[i][at] += one[i][at];
                }
                all[i][4] = Math.max(all[i][4], one[i][4]);
                all[i][5] = tune.equals("square-sync") ? all[i][5] : Math.max(all[i][5], one[i][4]);
            }
            assertEquals(List.of(change(one[0][0] + one[0][1], one[1][0] + one[1][1]),
                    change(one[0][2], one[1][2]),
                    change(one[0][0] + one[0][1], one[2][0] + one[2][1]),
                    change(one[0][2], one[2][2])),
                    List.of(bytes.get(9), call.get(2), last.get(3), last.get(5)), tune);
            long ring = number(bytes.get(2));
            if (ring > 128) {
                assertEquals(said.get(0), said.get(1), tune);
            } else {
                two++;
            }
            if (ring == 96) {
                assertEquals(said.get(1), said.get(2), tune);
            }
        }
        assertEquals(6, two);
        assertTrue(text.contains("**Which tunes have two with `-pairs`?** Six of the ten."));
        String[] labels = {"One", "Two, up to 128 bytes", "Two, all of 96 bytes"};
        for (int i = 0; i < 3; i++) {
            var said = Figures.row(text, "Rings in a page", labels[i]);
            assertEquals(List.of(string(all[i][0]), string(all[i][1]),
                    string(all[i][0] + all[i][1])), said.subList(0, 3), labels[i]);
            assertEquals(List.of(string(Math.round(all[i][2] / 10.0)),
                    string(Math.round(all[i][3] / 10.0)), string(all[i][4]), string(all[i][5])),
                    said.subList(4, 8), labels[i]);
        }
        String[] less = new String[3];
        String[] longer = new String[3];
        for (int i = 1; i < 3; i++) {
            less[i] = change(all[0][0] + all[0][1], all[i][0] + all[i][1]).substring(1);
            longer[i] = change(all[0][2], all[i][2]).substring(1);
        }
        assertTrue(wrapped("With `-pairs -m96` the sum was " + less[2] + " smaller than with one"
                + " ring in a page, and the mean play call " + longer[2] + " longer")
                .matcher(text).find(), less[2] + " and " + longer[2]);
        // the reader itself, on the same file
        Matcher cost = wrapped("On the same file a play call was ([\\d.]+) to ([\\d.]+) cycles"
                + " longer").matcher(text);
        Matcher block = wrapped("state block of such a file was (\\d+% to \\d+%) smaller")
                .matcher(text);
        assertTrue(cost.find() && block.find(), "the figures of the reader");
        for (String claim : List.of(block.group(1) + " smaller",
                Math.round(Double.parseDouble(cost.group(1))) + " to "
                        + Math.round(Double.parseDouble(cost.group(2))) + " cycles longer")) {
            assertTrue(wrapped(claim).matcher(read(TOOLS)).find(), "tools.md 4.9: " + claim);
        }
        for (Path at : List.of(Path.of("doc/dtx7.md"), RELEASES)) {
            String said = read(at);
            for (String claim : List.of(less[1] + " smaller together",
                    "mean play call is " + longer[1] + " longer")) {
                assertTrue(wrapped(claim).matcher(said).find(), at + ": " + claim);
            }
        }
    }

    /**
     * The table on nested calls in dtx7/measurements.md: each sum, its change
     * from the default, and the default itself, which is the row for
     * {@code -pairs} of the section before it. The guide must have the change
     * with one call.
     */
    @Test
    void theSumsWithALimitOnNestedCallsFollowFromTheirTable() throws IOException {
        String text = read(Path.of("doc/dtx7/measurements.md"));
        var limits = Figures.rows(text, "Calls open at once");
        assertEquals(4, limits.size());
        var standard = Figures.row(text, "Calls open at once", "At most 6, the default");
        var pairs = Figures.row(text, "Rings in a page", "Two, up to 128 bytes");
        assertEquals(pairs.subList(0, 3), standard.subList(0, 3));
        for (var row : limits.entrySet()) {
            var said = row.getValue();
            long sum = number(said.get(0)) + number(said.get(1));
            assertEquals(string(sum), said.get(2), row.getKey());
            assertEquals(said.equals(standard) ? "" : change(number(standard.get(2)), sum),
                    said.get(3), row.getKey());
        }
        assertTrue(wrapped("mean play call was " + pairs.get(4) + " cycles in all four")
                .matcher(text).find(), "the mean play call");
        assertTrue(wrapped("with `-d1` " + Figures.row(text, "Calls open at once", "At most 1")
                .get(3).substring(1) + " more").matcher(read(Path.of("doc/dtx7.md"))).find(),
                "dtx7.md: the change with one call");
    }

    /**
     * The two envelope cycles in SPEC.md 2.1.3 must follow from the formula
     * in terminology.md 1.4, with the periods in that clause. The high period
     * must not fit in a source with a marker.
     */
    @Test
    void theEnvelopeCyclesAreTheFormulaAtThosePeriods() throws IOException {
        Matcher formula = wrapped("envelope frequency = ([\\d,]+) / \\("
                + "(\\d+) x envelope period\\)").matcher(read(TERM));
        assertTrue(formula.find(), "terminology.md has no envelope formula");
        long clock = number(formula.group(1));
        long steps = number(formula.group(2));
        for (int period : List.of(0x7FFF, 0xFFFF)) {
            double seconds = Math.round(steps * period * 100.0 / clock) / 100.0;
            var cycle = Figures.row(read(SPEC), "Envelope period", string(period));
            assertEquals(seconds, Double.parseDouble(cycle.getFirst()));
        }
        assertEquals(-1, Columns.MARKER[20],
                "a source on target 20 is counted, so no column of it marks (2.1.3)");
    }

    /**
     * The size of a DTX1 table must be the one in SPEC.md 3.1.2. For a while
     * that row had "C times align(R)", which is a byte too much if R is odd,
     * because the last column does not have padding after it. The writer
     * shows this below for several R and C.
     */
    @Test
    void theDtx1PayloadIsTheRowOfTheTable() throws IOException {
        String spec = read(SPEC);
        String layout = spec.substring(spec.indexOf("**3.1.2**"), spec.indexOf("**3.1.3**"));
        assertEquals("(C - 1) × stride + R", Figures.row(layout, "offset", "16").getFirst());
        for (int columns = 1; columns <= 3; columns++) {
            for (int rows = 1; rows <= 7; rows++) {
                byte[][] values = new byte[columns][rows];
                for (int c = 0; c < columns; c++) {
                    for (int r = 0; r < rows; r++) {
                        values[c][r] = (byte) (c * 16 + r + 1);
                    }
                }
                byte[] table = org.dtx.Dtx1.write(
                        org.dtx.Table.of(rows, 0, 1, values));
                int align = rows + (rows & 1);
                int said = 16 + (columns - 1) * align + rows;
                final int c = columns;
                final int r = rows;
                assertEquals(said, table.length, () -> "a table of " + r
                        + " rows and " + c + " columns is " + said
                        + " bytes under 3.1.2");
            }
        }
    }

    private static long number(String said) {
        return Long.parseLong(said.replace(",", ""));
    }

    private static String string(long value) {
        return String.format(java.util.Locale.ROOT, "%,d", value);
    }

    @Test
    void everyFigureInExperimentsRecomputes() throws IOException {
        long pairedFrames = Figures.value(read(EXP), "Sample", "Paired files", 1);
        Pattern rowOf = Pattern.compile(
                "^\\| ([^|]+) \\| ([\\d,]+) \\| (\\d+\\.\\d\\d) \\|([^|]*)\\|$");
        Pattern heading = Pattern.compile("^\\| \\| bytes \\| a frame \\| (.+) \\|$");
        Pattern againstRaw = Pattern.compile("(\\d+\\.\\d)x");
        Pattern againstFirst = Pattern.compile("(\\d+\\.\\d\\d)x");

        // The column with figures for a frame uses the last number of frames
        // before it in the text: the tables of the corpus count all 543
        // tunes, and the table with the gain counts the 41 tunes with a .ymx
        // file.
        long over = 0;
        long raw = 0;
        long first = 0;
        String against = "";
        int checked = 0;
        int ratios = 0;
        List<String> wrong = new ArrayList<>();
        List<String> lines = Files.readAllLines(EXP);
        for (int at = 0; at < lines.size(); at++) {
            String line = lines.get(at);
            if (line.startsWith("| raw rows,")) {
                Matcher frames = Pattern.compile("([\\d,]+) frames").matcher(line);
                assertTrue(frames.find(), line);
                over = number(frames.group(1));
            } else if (line.startsWith("| | bytes | a frame | of YMX |")) {
                over = pairedFrames;
                raw = 0;
            }
            Matcher head = heading.matcher(line);
            if (head.find()) {
                against = head.group(1).trim();
                first = 0;
                continue;
            }
            Matcher row = rowOf.matcher(line);
            if (!row.find() || over == 0) {
                continue;
            }
            long bytes = Long.parseLong(row.group(2).replace(",", ""));
            double said = Double.parseDouble(row.group(3));
            String label = row.group(1).trim();
            if (label.startsWith("raw rows")) {
                raw = bytes;
            }
            if (first == 0) {
                first = bytes;
            }
            checked++;
            double got = Math.round(bytes * 100.0 / over) / 100.0;
            if (Math.abs(got - said) > 0.005) {
                wrong.add(EXP + ":" + (at + 1) + " " + label + ": " + bytes
                        + " over " + over + " frames is " + got
                        + " a frame, not " + said);
            }
            // "against raw" divides the size of the raw rows by the row, and
            // every other column with a ratio divides the row by the first
            // row of the table
            if (against.equals("against raw")) {
                Matcher a = againstRaw.matcher(row.group(4));
                if (a.find() && raw > 0) {
                    ratios++;
                    double saidRatio = Double.parseDouble(a.group(1));
                    double gotRatio = Math.round(raw * 10.0 / bytes) / 10.0;
                    if (Math.abs(gotRatio - saidRatio) > 0.05) {
                        wrong.add(EXP + ":" + (at + 1) + " " + label + ": "
                                + raw + " over " + bytes + " is " + gotRatio
                                + "x, not " + saidRatio + 'x');
                    }
                }
            } else {
                Matcher a = againstFirst.matcher(row.group(4));
                if (a.find() && first > 0) {
                    ratios++;
                    double saidRatio = Double.parseDouble(a.group(1));
                    double gotRatio = Math.round(bytes * 100.0 / first) / 100.0;
                    if (Math.abs(gotRatio - saidRatio) > 0.005) {
                        wrong.add(EXP + ":" + (at + 1) + " " + label + ": "
                                + bytes + " over " + first + " is " + gotRatio
                                + "x, not " + saidRatio + 'x');
                    }
                }
            }
        }
        int seen = checked;
        int found = ratios;
        assertTrue(seen >= 5, () -> "only " + seen
                + " figures parsed; the check is asleep");
        assertTrue(found >= 4, () -> "only " + found
                + " ratios parsed; the check is half asleep");
        assertTrue(wrong.isEmpty(), () -> String.join("\n", wrong));
    }

    /**
     * The table with the play calls in performance.md, by tune: the average
     * and the highest number of cycles of a call, the average of the advance,
     * and the advance in the slowest frame. The rig measures these figures,
     * and fails if the table has others. The tests below calculate the
     * summary tables from this one.
     */
    private static Map<String, long[]> playCalls(String perf) {
        Map<String, long[]> calls = new LinkedHashMap<>();
        Pattern row = Pattern.compile("^\\| ([^|]+?) \\| \\d+"
                + " \\| (\\d+) \\| (\\d+) \\| (\\d+) \\| (\\d+) \\|$");
        boolean inside = false;
        for (String line : perf.split("\n")) {
            if (line.startsWith("| tune | frames | on average |")) {
                inside = true;
            } else if (inside && !line.startsWith("|---")) {
                Matcher of = row.matcher(line);
                if (!of.matches()) {
                    break;
                }
                calls.put(of.group(1), new long[] {
                    Long.parseLong(of.group(2)), Long.parseLong(of.group(3)),
                    Long.parseLong(of.group(4)), Long.parseLong(of.group(5))});
            }
        }
        return calls;
    }

    /** The lowest and the highest value of one figure in that table. */
    private static long[] range(Map<String, long[]> calls,
            ToLongFunction<long[]> of) {
        long least = Long.MAX_VALUE;
        long most = Long.MIN_VALUE;
        for (long[] call : calls.values()) {
            least = Math.min(least, of.applyAsLong(call));
            most = Math.max(most, of.applyAsLong(call));
        }
        return new long[] {least, most};
    }

    /**
     * The section about the clock of a program in performance.md. It has
     * three measured figures: the cycles of the handler per tick at 50 Hz and
     * at 60 Hz, and those of the routine around the play call. Together with
     * the 44 cycles for the entry of the interrupt, the sums, the percentages
     * and the rounded savings in the section must follow from them.
     * {@code test_ymxr.py -clock} compares the three figures with Hatari.
     */
    @Test
    void theClockCostsAreTheSumsTheSectionReports() throws IOException {
        String text = read(PERF);
        var stub = Figures.row(text, "Clock", "Timer stub");
        long cpu = number(stub.get(0));
        assertEquals(8_021_247, cpu);
        long enter = Figures.value(text, "ST cycles", "Raster monitor", 1);
        for (int rate : List.of(50, 60)) {
            var cells = Figures.row(text, "Rate", rate + " Hz");
            long ticks = rate == 50 ? 150 : 240;
            assertEquals(ticks, rate * number(cells.get(0)));
            assertEquals(ticks, number(cells.get(1)));
            long tick = number(cells.get(2)) + enter;
            assertEquals(tick, number(cells.get(3)));
            long total = ticks * tick + rate * number(stub.get(1));
            assertEquals(total, number(cells.get(4)));
            assertEquals(String.format(java.util.Locale.ROOT, "%.2f%%", total * 100.0 / cpu),
                    cells.get(5));
        }
        long alone = number(stub.get(2)) + enter;
        var old = Figures.row(text, "Old clock", "Approximate cost");
        assertEquals(Math.round(50 * alone / 100.0) * 100, number(old.get(0)));
        assertEquals(Math.round(40 * alone / 100.0) * 100, number(old.get(1)));
    }

    private static void checkRange(String label, long[] range) throws IOException {
        var row = Figures.row(read(PLAN), "Across tunes", label);
        assertEquals(string(range[0]), row.get(0), label);
        assertEquals(string(range[1]), row.get(1), label);
    }

    @Test
    void tablesHaveHeadersAndConsistentWidths() throws IOException {
        for (Path document : DOCUMENTS) {
            Figures.checkTables(read(document), document.toString());
        }
        assertThrows(AssertionError.class,
                () -> Figures.checkTables("---|---|\n| A | B |\n| C | D |", "example"));
    }

    @Test
    void figuresRequireOneCompleteRowAndIgnoreProse() {
        String table = "| Tune | Cycles | Bytes |\n|---|---:|---:|\n| A | 1,024 | 48 |\n";
        assertEquals(1024, Figures.value("A used 99 cycles.\n\n" + table, "Tune", "A", 0));
        assertEquals(48, Figures.value(table, "Tune", "A", 1));
        assertThrows(AssertionError.class, () -> Figures.row(table, "Tune", "B"));
        assertThrows(AssertionError.class, () -> Figures.row(table + "\n" + table, "Tune", "A"));
        assertThrows(AssertionError.class, () -> Figures.row(table.replace(" 48 |", ""), "Tune", "A"));
        assertThrows(AssertionError.class, () -> Figures.row(table.replace("---", "abc"), "Tune", "A"));
    }

    @Test
    void thePlanReadsTheCallRangesMeasured() throws IOException {
        var calls = playCalls(read(PERF));
        assertEquals(11, calls.size());
        checkRange("Mean call", range(calls, c -> c[0]));
        checkRange("Peak call", range(calls, c -> c[1]));
    }

    @Test
    void theFrameProcedureIsTheCallLessTheAdvance() throws IOException {
        var calls = playCalls(read(PERF));
        checkRange("Mean frame procedure", range(calls, c -> c[0] - c[2]));
        String perf = read(PERF);
        var packed = Figures.row(perf, "Measure", "Mean call");
        var peaks = Figures.row(perf, "Measure", "Peak call");
        var turrican = Objects.requireNonNull(calls.get("Turrican - world 4-3"));
        assertEquals(turrican[0], number(packed.get(1)));
        assertEquals(turrican[1], number(peaks.get(1)));
    }

    /** The part of performance.md with the first table of ticks. */
    private static String ticks(String perf) {
        return perf.substring(perf.indexOf("## A tick\n"), perf.indexOf("**Nesting.**"));
    }

    /** A square saves the mean of a row and a marker in the general handler,
     *  without its cycles, for the ticks of the highest effect (column 0) and
     *  of the others (column 1). */
    @Test
    void theSquareSavingsReadTheTableOfTicks() throws IOException {
        String perf = read(PERF);
        String ticks = ticks(perf);
        double[] each = new double[2];
        for (int c = 0; c < 2; c++) {
            each[c] = (Figures.value(ticks, "tick", "a row written, the place stepped", c)
                    + Figures.value(ticks, "tick", "the marker, the place to row `RR`", c)) / 2.0
                    - Figures.value(ticks, "tick", "a square's two rows, no place stepped", c);
        }
        for (String tune : List.of("Synergy Credits", "DBA 2", "DBA 5")) {
            var tick = Figures.row(perf, "Square ticks", tune);
            assertEquals(Math.round(each[0] * Double.parseDouble(tick.get(0))
                    + each[1] * Double.parseDouble(tick.get(1))), number(tick.get(2)), tune);
        }
    }

    @Test
    void thePlanReadsTheAdvanceShareMeasured() throws IOException {
        var calls = playCalls(read(PERF));
        for (int i = 0; i < 2; i++) {
            int column = i;
            long[] share = range(calls, c -> Math.round(100.0 * c[column + 2] / c[column]));
            var row = Figures.row(read(PLAN), "Across tunes", i == 0 ? "Mean call" : "Peak call");
            assertEquals(share[0] + "% to " + share[1] + "%", row.get(2));
        }
    }

    @Test
    void theRefillPartsAddUpToTheAdvanceMeasured() throws IOException {
        String perf = read(PERF);
        long outside = Figures.value(perf, "Refill work", "Refill outside decoder", 0);
        long wrap = Figures.value(perf, "Refill work", "Ring end surcharge", 0);
        var decoder = Figures.row(perf, "Decoder", "Turrican - world 4-3");
        long inside = number(decoder.get(0));
        long extra = inside - Figures.value(perf, "Copy source", "After ring start", 0);
        assertEquals(extra, number(decoder.get(1)));
        assertEquals(extra / number(decoder.get(2)), number(decoder.get(3)));
        long advance = Objects.requireNonNull(playCalls(perf).get("Turrican - world 4-3"))[3];
        assertEquals(advance, outside + wrap + inside);
        assertEquals(advance, Figures.value(perf, "Measure", "Advance in the costliest frame", 1));
    }

    /** The table that compares YMXR with YMX, by tune and player: the average
     *  number of cycles of a call, the 99th percentile, and the maximum. */
    private static Map<String, long[]> againstYmx(String section) {
        Map<String, long[]> rows = new LinkedHashMap<>();
        Matcher m = Pattern.compile("^\\| ([^|]+?) \\| (YMX 0\\.10\\.1|YMXR) \\| (\\d+)"
                + " \\| (\\d+) \\| (\\d+) \\|$", Pattern.MULTILINE).matcher(section);
        while (m.find()) {
            rows.put(m.group(1) + ", " + m.group(2), new long[] {Long.parseLong(m.group(3)),
                Long.parseLong(m.group(4)), Long.parseLong(m.group(5))});
        }
        return rows;
    }

    /** Both players must be compared with the same samples, and the parts of
     *  the YMX figure must add up. */
    @Test
    void theComparisonWithYmxReadsItsTables() throws IOException {
        String perf = read(PERF);
        String section = perf.substring(perf.indexOf("## Against YMX"), perf.indexOf("## A tick"));
        Map<String, long[]> t = againstYmx(section);
        assertEquals(4, t.size(), () -> "the table against YMX read as " + t.keySet());
        long[] sr = Objects.requireNonNull(t.get("Synergy Credits, YMXR"));
        long[] ty = Objects.requireNonNull(t.get("Turrican - world 4-3, YMX 0.10.1"));
        for (String name : List.of("Turrican - world 4-3", "Synergy Credits")) {
            long[] old = Objects.requireNonNull(t.get(name + ", YMX 0.10.1"));
            long[] now = Objects.requireNonNull(t.get(name + ", YMXR"));
            var change = Figures.row(perf, "YMXR against YMX", name);
            assertEquals("1/" + Math.round((double) old[0] / (old[0] - now[0])), change.get(0));
            long peak = Math.round(100.0 * (now[2] - old[2]) / old[2]);
            assertEquals(change.get(1).endsWith(" cycles") ? (now[2] - old[2]) + " cycles"
                    : (peak > 0 ? "+" : "") + peak + "%", change.get(1));
        }
        var run = Figures.row(perf, "Run", "Hatari");
        String script = read(Path.of("ym/cost.sh"));
        Matcher sample = Pattern.compile("VBLS=(\\d+)[^\\d\\n]+(\\d[\\d,]*)\\b").matcher(script);
        assertTrue(sample.find(), "ym/cost.sh sample length and call count");
        assertEquals(number(sample.group(1)), number(run.get(0)));
        assertEquals(number(sample.group(2)), number(run.get(2)));
        var idle = Figures.row(perf, "YMX on Turrican", "Idle");
        var busy = Figures.row(perf, "YMX on Turrican", "Refill");
        long count = number(idle.get(0)) + number(busy.get(0));
        assertEquals(number(run.get(1)), count);
        assertEquals(ty[0], Math.round((number(idle.get(0)) * number(idle.get(1))
                + number(busy.get(0)) * number(busy.get(1))) / (double) count));
        var calls = playCalls(perf);
        long[] tur = Objects.requireNonNull(calls.get("Turrican - world 4-3"));
        var frame = Figures.row(perf, "Measure", "Mean excluding decode");
        assertEquals(tur[0] - tur[2], number(frame.get(1)));
        assertTrue(number(frame.get(0)) < number(idle.get(1)));
        assertTrue(number(run.get(2)) < Figures.value(perf, "Synergy Credits", "YMXR", 0));
        assertTrue(sr[2] < Objects.requireNonNull(calls.get("Synergy Credits"))[1]);
        assertEquals(Columns.C, Figures.value(perf, "Synergy Credits", "YMXR", 1));
        for (int i = 0; i < 2; i++) {
            long turns = Figures.value(perf, "Measure", "Turns per period", i);
            long live = Figures.value(perf, "Measure", "Live turns", i);
            long units = Figures.value(perf, "Measure", "Two-byte units per refill", i);
            long peak = Figures.value(perf, "Measure", "Operations in the heaviest refill", i);
            assertEquals(turns, Figures.value(perf, "Measure", "Bytes per group", i));
            assertEquals(turns, 2 * units);
            assertTrue(live > 0 && live <= turns);
            assertEquals(turns - live, Figures.value(perf, "Measure", "Idle turns", i));
            if (i == 0) {
                assertEquals(units, peak);
            } else {
                assertEquals(Columns.C, turns);
                assertEquals(Figures.value(perf, "Decoder", "Turrican - world 4-3", 2), peak);
            }
        }
    }

    /**
     * The section about the raster monitor must have the same figures as the
     * code: the length of a line as in ym/cost.py, the entry and the rte as
     * in the section about the clock and as ENTRY in the rig, the cycles for
     * the colour of a tick as in the load model, and the colours as in
     * ym/cost.py.
     */
    @Test
    void theRasterMonitorReadsTheFiguresItNames() throws IOException {
        String perf = read(PERF);
        String section = perf.substring(perf.indexOf("## The raster monitor"),
                perf.indexOf("## The program's clock"));
        String cost = read(Path.of("ym/cost.py"));
        String rig = read(Path.of("68k/test/emu/test_ymxr.py"));
        String player = PlayerTest.source();
        var monitor = Figures.row(section, "ST cycles", "Raster monitor");
        assertEquals(only("^LINE = (\\d+)", cost), monitor.get(0));
        assertEquals(number(only("^ENTRY = (\\d+)", rig)),
                number(monitor.get(1)) + number(monitor.get(2)));
        assertEquals(Load.MONITOR, number(monitor.get(3)));
        List<String> colours = new ArrayList<>();
        for (int effect = 0; effect < 4; effect++) {
            colours.add("0x" + only("^PERF_FX" + effect + "\\s+equ\\s+\\$(\\w+)", player));
        }
        assertEquals(String.join(", ", colours), only("^TICKS = \\((.*)\\)", cost),
                "the colours of the ticks in ym/cost.py");
    }

    /** The colours of the four ticks on the screen, combined with black and
     *  the two bands of the program (68k/YMXR_prg.S). They must be different
     *  from each other, from the background and from the bands, so that each
     *  colour on the screen has one meaning. */
    @Test
    void theColoursOfTheTicksAreApart() throws IOException {
        String player = PlayerTest.source();
        String stub = read(Path.of("68k/YMXR_prg.S"));
        int work = Integer.parseInt(only("^BAND_PLAY\\s+equ\\s+\\$(\\w+)", stub), 16);
        int bar = Integer.parseInt(only("^BAND_BAR\\s+equ\\s+\\$(\\w+)", stub), 16);
        for (int under : new int[] {0x000, work, bar}) {
            Set<Integer> seen = new HashSet<>(List.of(under, work, bar));
            for (int effect = 0; effect < 4; effect++) {
                int colour = under ^ Integer.parseInt(
                        only("^PERF_FX" + effect + "\\s+equ\\s+\\$(\\w+)", player), 16);
                assertTrue(seen.add(colour), String.format(
                        "effect %d over %03X is %03X, which is another colour's", effect, under,
                        colour));
            }
        }
    }

    /** The colours that the program sets (68k/YMXR_prg.S), and the colour of
     *  its bar, must be those in BINARIES.md 4.6 and 4.12, and ym/cost.py
     *  must use the colour of the bar. */
    @Test
    void theColoursOfTheProgramAreTheDocuments() throws IOException {
        String stub = read(Path.of("68k/YMXR_prg.S"));
        String binaries = read(Path.of("doc/BINARIES.md"));
        String[] inks = {"INK_LABEL", "INK_PLAYS", "INK", "INK"};
        int[] colours = {1, 2, 3, 15};
        for (int i = 0; i < inks.length; i++) {
            assertEquals(only("^" + inks[i] + "\\s+equ\\s+\\$(\\w+)", stub),
                    only("^\\| " + colours[i] + " \\| \\$(\\w+) \\| (?:Labels|Playing|Text)",
                            binaries), "colour " + colours[i]);
        }
        String bar = only("^BAND_BAR\\s+equ\\s+\\$(\\w+)", stub);
        assertEquals(bar, only("and \\$(\\w+) \\(dark$", binaries));
        assertEquals("0x" + bar, only("^BAR = (0x\\w+)", read(Path.of("ym/cost.py"))));
    }

    /** The group of a pattern that must match exactly one line of a source. */
    private static String only(String pattern, String source) {
        Matcher m = Pattern.compile(pattern, Pattern.MULTILINE).matcher(source);
        assertTrue(m.find(), "no line " + pattern);
        String found = m.group(1);
        assertFalse(m.find(), "two lines " + pattern);
        return found;
    }

    /**
     * The section about a counted tick of two columns must agree with its
     * table and with the cycles for a marker. The rig compares the two
     * columns of one build with its count in each run. This test calculates
     * the differences between the builds, for which the rig would need both
     * at once. The table once had the figures of the build with absolute
     * addresses under the name of the plain one.
     */
    @Test
    void theCountedTickReadsItsTable() throws IOException {
        String perf = read(PERF);
        String section = perf.substring(perf.indexOf("## A counted tick of two columns"),
                perf.indexOf("## A tick through an absolute address"));
        Matcher row = Pattern.compile("^\\| (a row written, the places stepped|the end, the places"
                + " to row `RR`|the end, the timer stopped) \\| (\\d+) \\| (\\d+) \\| (\\d+)"
                + " \\| (\\d+) \\|$", Pattern.MULTILINE).matcher(section);
        Map<String, long[]> rows = new LinkedHashMap<>();
        while (row.find()) {
            rows.put(row.group(1), new long[] {Long.parseLong(row.group(2)),
                Long.parseLong(row.group(3)), Long.parseLong(row.group(4)),
                Long.parseLong(row.group(5))});
        }
        assertEquals(3, rows.size(), () -> "the counted ticks' table read as " + rows.keySet());
        var more = Figures.row(section, "Extra cycles", "Counted handler");
        long[] written = Objects.requireNonNull(rows.get("a row written, the places stepped"));
        long[] loops = Objects.requireNonNull(rows.get("the end, the places to row `RR`"));
        for (int build = 0; build < 4; build += 2) {
            assertEquals(number(more.get(0)), written[build + 1] - written[build]);
            assertEquals(number(more.get(1)), loops[build + 1] - loops[build]);
        }
        var marker = Figures.row(section, "Envelope period", "First source");
        assertEquals(1L << 15, number(marker.get(0)));
        assertEquals(number(marker.get(2)) - number(marker.get(0)), number(marker.get(3)));
    }

    @Test
    void theWritersGuideReadsTheFormatAndTheKit() throws IOException {
        String guide = read(WRITING);
        String has = "The tune has";
        assertEquals(Tune.UNMAPPED, Figures.value(guide, has,
                "Any other feature, such as a deferred start", 0));
        assertEquals(Tune.VERSION, Figures.value(guide, has, "A mapping", 0));
        assertEquals(Tune.CUT, Figures.value(guide, has, "A partial source", 0));
        assertEquals(Tune.COPY, Figures.value(guide, has, "Copy from frame", 0));
        assertEquals(Tune.SYNC, Figures.value(guide, has, "A sync", 0));
        assertEquals(Tune.LENGTH, Figures.value(guide, has, "A sync length above 1", 0));
        assertEquals(Tune.CLAIM, Figures.value(guide, has, "Explicit timer ownership, or the bar", 0));
        assertEquals(Tune.PITCH, Figures.value(guide, has, "A source on a pitch target", 0));
        assertEquals(Tune.PITCH_CUT, Figures.value(guide, has,
                "A partial source on a pitch target, or a deferred start from or to one", 0));
        var versions = Figures.rows(read(SPEC), "Tune table");
        assertEquals(List.of(Tune.VERSION_DTX2 + " to " + Tune.VERSION_DTX2_LAST, "Reject"),
                versions.get("DTX2"));
        assertEquals(List.of(Tune.OLDEST + " to " + Tune.PITCH_CUT, "Read"),
                versions.get("Current"));
        assertTrue(guide.contains("(conformance/TASK.md)"));

        Path kit = Path.of("doc/conformance/tunes");
        List<Path> files;
        try (Stream<Path> at = Files.list(kit)) {
            files = at.filter(one -> one.toString().endsWith(".ymxr")).sorted().toList();
        }
        String manifest = read(Path.of("doc/conformance/MANIFEST.txt"));
        for (Path one : files) {
            assertTrue(manifest.contains(" tunes/" + one.getFileName() + "\n"),
                    () -> "MANIFEST.txt names no " + one.getFileName());
        }
    }

    /**
     * The numbers of the columns, the positions of the mappings, the limits
     * of the keys and the example of a volume table in writing.md must agree
     * with the code.
     */
    @Test
    void theWritersGuideReadsTheMappingColumns() throws IOException {
        String guide = read(WRITING);
        int effects = Columns.MAPPED - Columns.MAPPING;
        int width = (Columns.C - Columns.EFFECT) / effects;
        String mapped = Integer.toString(Tune.VERSION);
        String both = Tune.UNMAPPED + ", " + mapped;
        assertEquals(List.of(both, "0 to " + (Columns.EFFECT - 1), "-"),
                Figures.row(guide, "Field", "R0 to R13"));
        assertEquals(List.of(both, Columns.EFFECT + " to " + (Columns.C - 1),
                "`" + Columns.EFFECT + " + " + width + " * i`"), Figures.row(guide, "Field", "Effect"));
        assertEquals(List.of(mapped, Columns.MAPPING + " to " + (Columns.MAPPED - 1),
                "`" + Columns.MAPPING + " + i`"), Figures.row(guide, "Field", "Mapping"));
        int next = Columns.EFFECT + width;
        assertEquals(List.of(Columns.EFFECT + " to " + (next - 1), next + " to " + (Columns.C - 1)),
                Figures.row(guide, "Effect 0 alone", "Effect"));
        assertEquals(List.of(Integer.toString(Columns.MAPPING),
                (Columns.MAPPING + 1) + " to " + (Columns.MAPPED - 1)),
                Figures.row(guide, "Effect 0 alone", "Mapping (version " + mapped + ")"));
        assertEquals("0 to " + (Sources.MARK - 1),
                Figures.row(guide, "source column", "marker column of a marked source").getFirst());
        assertEquals("0 to " + (Columns.MOST_ENTRIES - 1),
                Figures.row(guide, "source column", "any other column").getFirst());
        var mixer = Figures.row(guide, "source column", "`setR7`");
        assertEquals("0 to " + Columns.MOST_MIXER_KEY, mixer.getFirst());
        assertTrue(mixer.get(1).contains("k + " + Columns.PORTS));
        assertEquals(List.of("1 to " + Columns.MOST_TRANSFORMATIONS, mapped,
                Integer.toString(Sources.MARK)),
                Figures.row(guide, "Mapping", "One column, transformations only"));
        var volume = Figures.row(guide, "Sample volume", "Register code");
        var tables = Version12.transformations(YmxsTest.fade());
        int lastKey = tables.getFirst().entries().size() - 1;
        assertEquals(List.of("0 to " + lastKey, "0 to " + lastKey,
                "`floor(k * n / " + lastKey + ")`"), volume);
        for (Version12.Transformation table : tables) {
            int level = Integer.parseInt(table.name().substring(1));
            assertTrue(level >= 0 && level <= lastKey, table.name());
            assertEquals(lastKey + 1, table.entries().size(), "5.7, volume table length");
            for (int key = 0; key <= lastKey; key++) {
                assertEquals(key * level / lastKey, table.entries().get(key),
                        "5.7, " + table.name() + " key " + key);
            }
        }
    }

    /** Checks the budget, the paths of a tick, and the change in the refill
     *  window. */
    @Test
    void thePlanReadsTheBudgetAndTheTables() throws IOException {
        String plan = read(PLAN);
        String perf = read(PERF);
        var budget = Figures.row(read(REQ), "Call limit", "R4.5");
        long most = number(budget.getFirst());
        assertEquals(number(budget.get(1)) * number(budget.get(2)), most);
        var calls = playCalls(perf);
        var worst = calls.entrySet().stream()
                .max(Comparator.comparingLong(e -> e.getValue()[1])).orElseThrow();
        long peak = worst.getValue()[1];
        assertEquals(List.of(string(calls.size()), string(most), string(peak), string(most - peak)),
                Figures.row(perf, "Closest to R4.5", worst.getKey()));
        assertTrue(calls.values().stream().allMatch(c -> c[3] > 0));
        var slopes = Figures.row(perf, "Across tunes", "Slope (cycles per operation)");
        assertEquals(Math.round(number(slopes.get(0)) / 10.0) * 10 + " to "
                + Math.round(number(slopes.get(1)) / 10.0) * 10,
                Figures.row(perf, "Refill work", "Short operation (approx.)").getFirst());

        long entry = number(only("^ENTRY = (\\d+)", read(RIG)));
        String ticks = ticks(perf);
        String[] paths = {"a square's two rows, no place stepped", "a row written, the place stepped",
                "the marker, the place to row `RR`"};
        String[] labels = {"Square", "Row (digidrum)", "Loop marker"};
        long[] cycles = new long[3];
        for (int i = 0; i < paths.length; i++) {
            cycles[i] = Figures.value(ticks, "tick", paths[i], 1);
            assertEquals(List.of(string(cycles[i]), string(cycles[i] + entry)),
                    Figures.row(plan, "Handler", labels[i]));
        }
        assertEquals(cycles[1], Figures.row(plan, "Tick", "Digidrum").stream()
                .mapToLong(ConsistencyTest::number).sum());
        assertEquals(cycles[0] + " against " + cycles[1] + " and " + cycles[2],
                Figures.row(plan, "step", "a separate tick for a square").get(1));

        int period = Columns.C + 1;
        while (BuiltTunes.RING % period != 0) {
            period++;
        }
        for (int columns : List.of(Columns.C, Columns.C + 1)) {
            var mask = Figures.row(plan, "Columns", string(columns));
            assertEquals(BuiltTunes.RING, number(mask.get(0)));
            assertEquals(columns == Columns.C ? Columns.C : period, number(mask.get(1)));
        }
        for (int unit : List.of(1, 2)) {
            var refill = Figures.row(plan, "Peak refill (#171)", "Unit " + unit);
            assertEquals(Columns.C / unit, number(refill.get(0)));
            assertEquals(Math.round(number(refill.get(1)) * 100.0 / most) + "%", refill.get(2));
            assertEquals((period - Columns.C) / unit, number(refill.get(3)));
        }
        for (String label : List.of("Before changes", "After changes")) {
            var row = Figures.row(plan, "Synergy Credits", label);
            assertEquals(number(row.get(0)) + number(row.get(1)), number(row.get(2)));
        }
        assertEquals(Objects.requireNonNull(calls.get("Synergy Credits"))[0],
                Figures.value(plan, "Synergy Credits", "After changes", 0));
    }

    /**
     * Every row of the glossary names the document that explains the term, so
     * that document must have the term. A thing has only one name
     * (requirements.md R0.7), but SPEC.md 3.1 once had "the index's entry"
     * for the "index entry" of the glossary.
     *
     * <p>Terms of one or two letters occur in any text, so for those rows
     * this does not test much.
     */
    @Test
    void everyGlossaryTermIsNamedWhereItIsExplained() throws IOException {
        List<String> quiet = new ArrayList<>();
        int opened = 0;
        for (String[] row : Documents.glossaryRows(read(GLO))) {
            String file = row[2].split("[ ,;]")[0];
            if (!file.endsWith(".md")) {
                continue;
            }
            Path at = Files.exists(Path.of("doc", file))
                    ? Path.of("doc", file) : Path.of(file);
            if (!Files.exists(at)) {
                continue;
            }
            opened++;
            String said = read(at).toLowerCase();
            String term = row[0].replace("`", "").trim().toLowerCase();
            String one = term.endsWith("s")
                    ? term.substring(0, term.length() - 1) : term;
            if (!said.contains(term) && !said.contains(one)) {
                quiet.add(row[0] + " is explained in " + file
                        + ", which never names it");
            }
        }
        final int all = opened;
        assertTrue(all > 20, () -> "only " + all + " rows opened; the check is asleep");
        assertTrue(quiet.isEmpty(), () -> String.join("\n", quiet)
                + "\nR0.7 allows no second word for a thing that has one.");
    }

    /**
     * The table in SPEC.md 4.8 with the row in which a source begins must
     * follow from the rule. A deferred start without bit 5 begins at R modulo
     * R'. A start in its frame begins at place P modulo R', which is P itself
     * if R' is R or more. With bit 5, both begin at row 0.
     */
    @Test
    void theTableOfTheRowASourceBeginsAtFollowsTheRule() throws IOException {
        String spec = read(SPEC);
        String section = spec.substring(spec.indexOf("### 4.8 A deferred start"));
        Matcher row = Pattern.compile("^\\| (\\d+) \\| (\\d+) \\| ([^|]+) \\| (\\d+) \\| (\\d+) \\|$",
                Pattern.MULTILINE).matcher(section.substring(0, section.indexOf("\n---")));
        int rows = 0;
        while (row.find()) {
            int was = Integer.parseInt(row.group(1));
            int now = Integer.parseInt(row.group(2));
            String atFrame = now >= was ? "P" : "P modulo " + now;
            assertEquals(atFrame, row.group(3).trim(), "a start at its frame, " + was + " to "
                    + now);
            assertEquals(was % now, Integer.parseInt(row.group(4)), "a deferred start, "
                    + was + " to " + now);
            assertEquals(0, Integer.parseInt(row.group(5)), "bit 5 at 1, " + was + " to "
                    + now);
            rows++;
        }
        assertTrue(rows >= 4, "SPEC.md 4.8's table read as " + rows + " rows");
    }

    /**
     * The target and mapping columns, the ranges of the keys, the byte with
     * the effects and the example of a header of version 9 in SPEC.md must
     * agree with the constants and with the bytes of a file.
     */
    @Test
    void theMappingFiguresOfTheSpecificationAreTheTrees() throws IOException {
        String spec = read(SPEC);
        int at = spec.indexOf("| target | procedure | columns | the marker's column |"
                + " the column of the last value |");
        assertTrue(at >= 0, "SPEC.md 2.1 has no column of the last value");
        Matcher target = Pattern.compile("^\\| [^|]+ \\| [^|]+ \\| (\\d) \\| [^|]+ \\| (\\d)[^|]* \\|$",
                Pattern.MULTILINE).matcher(spec.substring(at, spec.indexOf("\n\n", at)));
        int rows = 0;
        while (target.find()) {
            assertEquals(Integer.parseInt(target.group(1)) - 1, Integer.parseInt(target.group(2)),
                    "SPEC.md 2.1: the last value is the last column of a source, " + target.group());
            rows++;
        }
        assertEquals(7, rows, "SPEC.md 2.1's targets read as " + rows + " rows");
        var groups = Figures.rows(spec, "Group");
        int first = Columns.EFFECT;
        assertEquals(List.of("0 to " + (first - 1), "-", "" + Tune.OLDEST), groups.get("Registers"));
        assertEquals(List.of(first + " to " + (Columns.C - 1),
                first + " + 4i to " + (first + 3) + " + 4i", "" + Tune.OLDEST), groups.get("Effects"));
        String mapped = Columns.MAPPING + " to " + (Columns.MAPPED - 1);
        assertEquals(List.of(mapped, Columns.MAPPING + " + i", "" + Tune.VERSION), groups.get("Mapping"));
        assertEquals(List.of(mapped, Columns.C + " + i", "" + Tune.CUT), groups.get("Cut without mapping"));
        assertEquals(List.of(Columns.CUT + " to " + (Columns.ALL - 1), Columns.CUT + " + i",
                "" + Tune.CUT), groups.get("Cut with mapping"));
        assertEquals(Tune.PITCH, Figures.value(spec, "Group", "Pitch", 2));
        // 3.3.5: the pitch columns and those of the lengths, by the groups
        // before them
        for (int before : List.of(Columns.C, Columns.MAPPED, Columns.ALL)) {
            int lengths = before + Pitch.COLUMNS;
            String has = before == Columns.C ? "Neither" : before == Columns.ALL ? "Both"
                    : "One of the two";
            assertEquals(List.of(before + " to " + (lengths - 1), "" + lengths,
                    lengths + " to " + (lengths + 2), "" + (lengths + 3)),
                    Figures.row(spec, "Mappings and cuts from version " + Tune.PITCH + " on", has));
        }

        var keys = Figures.rows(spec, "Key column");
        assertEquals("0 to " + (Sources.MARK - 1), Figures.row(spec, "Key column", "Marked, with marker").getFirst());
        assertEquals(List.of("0 to " + Columns.MOST_MIXER_KEY, "k + " + Columns.PORTS), keys.get("`setR7`"));
        assertEquals(List.of("0 to " + (Columns.MOST_ENTRIES - 1), "k"), keys.get("Other"));
        String entries = spec.substring(spec.indexOf("### 7.2 "));
        assertEquals("0 to " + (Columns.MAPS - 1),
                Figures.row(entries, "Version", Tune.OLDEST + " to " + Tune.UNMAPPED).getFirst());
        assertEquals(Columns.MAPS + " to " + (2 * Columns.MAPS - 1),
                Figures.row(entries, "Version", "" + Tune.VERSION).getFirst().split(" [(]")[0]);
        var example = Figures.row(spec, "Name", "`Circus Attractions #2`");
        java.util.HexFormat hex = java.util.HexFormat.of();
        byte[] said = hex.parseHex(example.getFirst().replaceAll("[`\\s]", ""));
        byte[] circus = Files.readAllBytes(Path.of("doc/conformance/tunes/circus.ymxr"));
        assertEquals(hex.formatHex(java.util.Arrays.copyOf(circus, said.length)),
                hex.formatHex(said), "3.3.5, the first bytes of the kit's circus");
        assertEquals(Tune.UNMAPPED, Tune.getWord(said, 4), "3.3.5, the version a writer writes");
        int name = Tune.getWord(circus, Tune.NAME_AT);
        int end = name;
        while (circus[end] != 0) {
            end++;
        }
        assertEquals(List.of(end + 1 - name, name, Tune.getLong(circus, Tune.TABLE_AT)),
                List.of(Integer.parseInt(example.get(1)), Integer.parseInt(example.get(2)),
                        Integer.parseInt(example.get(3))), "3.3.5, the name and the table");
    }

    @Test
    void everyDocumentKeepsOneWrapWidth() throws IOException {
        assertTrue(DOCUMENTS.size() > 12, () -> "only " + DOCUMENTS.size()
                + " documents read; the check is asleep");
        List<String> wide = Documents.wide(DOCUMENTS, 78);
        assertTrue(wide.isEmpty(), () -> String.join("\n", wide)
                + "\nAGENTS.md requires one width.");
    }

    private static final Path RIG = Path.of("68k/test/emu/test_ymxr.py");

    /** The list of fourteen bytes with this name in a Python file. */
    private static List<Integer> table(Path at, String named) throws IOException {
        Matcher said = Pattern.compile(named + "\\s*=\\s*\\[([^\\]]*)\\]")
                .matcher(read(at));
        assertTrue(said.find(), at + " records no " + named);
        List<Integer> out = new ArrayList<>();
        for (String one : said.group(1).split(",")) {
            out.add(Integer.decode(one.trim()));
        }
        return out;
    }

    @Test
    void theRegisterWidthsReadTheSameInTheSpecificationAndTheMaskTable()
            throws IOException {
        List<Integer> fits = table(RIG, "FITS");
        assertEquals(14, fits.size());
        Map<String, List<String>> expected = new LinkedHashMap<>();
        for (int r = 0; r < fits.size(); r++) {
            int mask = r == 7 ? fits.get(r) & (0xFF ^ Columns.PORTS) : fits.get(r);
            String bits = Integer.toString(Integer.bitCount(mask));
            expected.computeIfAbsent(bits, ignored -> new ArrayList<>()).add("R" + r);
        }
        expected.replaceAll((width, regs) -> List.of(String.join(", ", regs)));
        assertEquals(expected, Figures.rows(read(SPEC), "Value bits"));
        assertEquals(0x0E, 0xAE & fits.get(13),
                "SPEC.md 4: a row whose R13 column is $AE runs shape $E");
    }

    /**
     * The crossover table in experiments.md, with the size of a set for two
     * rings: the share in every row must follow from the two figures beside
     * it, and the three sentences below the table from its first and last
     * rows.
     */
    @Test
    void theSetCrossoverRecomputes() throws IOException {
        String experiments = read(EXP);
        int at = experiments.indexOf("| tunes | ring 960, no copies |");
        assertTrue(at >= 0, "experiments.md has no crossover table");
        String block = experiments.substring(at, experiments.indexOf("\n\n", at));
        Matcher row = Pattern.compile(
                "^\\| (\\d+) \\| ([\\d,]+) \\| ([\\d,]+) \\| (-?\\d+\\.\\d)% \\|$",
                Pattern.MULTILINE).matcher(block);
        List<long[]> table = new ArrayList<>();
        while (row.find()) {
            long tunes = Long.parseLong(row.group(1));
            long wide = number(row.group(2));
            long small = number(row.group(3));
            double said = Double.parseDouble(row.group(4));
            double got = Math.round(1000.0 * (wide - small) / wide) / 10.0;
            assertTrue(Math.abs(got - said) < 0.05, () -> "at " + tunes
                    + " tunes " + wide + " against " + small + " is " + got
                    + "%, and the row reads " + said + "%");
            table.add(new long[] {tunes, wide, small});
        }
        assertTrue(table.size() >= 5, "the crossover table has " + table.size() + " rows");

        long[] first = table.get(0);
        long[] last = table.get(table.size() - 1);
        long span = last[0] - first[0];

        var space = Figures.row(experiments, "Cost", "Workspace bytes");
        long saved = number(space.get(0)) - number(space.get(1));
        assertEquals(string(saved) + " saved", space.get(2));
        long wideEach = Math.round((double) (last[1] - first[1]) / span);
        long smallEach = Math.round((double) (last[2] - first[2]) / span);
        assertEquals(List.of(string(wideEach), string(smallEach),
                string(smallEach - wideEach) + " more"),
                Figures.row(experiments, "Cost", "Bytes per extra tune"));
        assertEquals(6, Math.round((double) saved / (smallEach - wideEach)),
                "the crossover the two figures make");
        for (long[] one : table) {
            if (one[0] <= 4) {
                assertTrue(one[2] < one[1], "at " + one[0] + " tunes the small ring is larger");
            }
            if (one[0] >= 6) {
                assertTrue(one[2] > one[1], "at " + one[0] + " tunes the small ring is smaller");
            }
        }
    }

    private static final Path TOOLS = Path.of("doc/tools.md");
    private static final Path POM = Path.of("pom.xml");
    private static final Path GO_MOD = Path.of("go/go.mod");

    /** The numbers of the clauses in a document: those of its headings, and
     *  the bold numbers at the start of a clause. */
    private static Set<String> clauses(Path at) throws IOException {
        Set<String> out = new TreeSet<>();
        String said = read(at);
        Matcher heading = Pattern.compile("^#{1,4} (\\d+(?:\\.\\d+)*)\\.?\\s",
                Pattern.MULTILINE).matcher(said);
        while (heading.find()) {
            out.add(heading.group(1));
        }
        Matcher bold = Pattern.compile("^\\*\\*(\\d+(?:\\.\\d+)*)\\b",
                Pattern.MULTILINE).matcher(said);
        while (bold.find()) {
            out.add(bold.group(1));
        }
        return out;
    }

    /**
     * Every reference to a clause of another document must be to a clause
     * that exists. tools.md once referred to clauses 1, 3, 3.4, 3.6 and 5 of
     * ymxs.md, which has never had numbers.
     *
     * <p>A reference with YMXS or DTX before it, anywhere after the opening
     * parenthesis, is to a document of that repository, and so is a reference
     * to a document that is not here. RELEASES.md describes each release as
     * it was, so its references can be to old numbers.
     */
    @Test
    void everyClauseCitedInAnotherDocumentIsDefined() throws IOException {
        Map<Path, Set<String>> defined = new LinkedHashMap<>();
        List<String> dangling = new ArrayList<>();
        int read = 0;
        for (Path p : DOCUMENTS) {
            if (p.getFileName().toString().equals("RELEASES.md")) {
                continue;
            }
            String said = read(p);
            Matcher cited = Pattern.compile("([A-Za-z_]+)\\.md\\)? (\\d+(?:\\.\\d+)*)")
                    .matcher(said);
            while (cited.find()) {
                int open = said.lastIndexOf('(',
                        Math.max(0, cited.start() - 1));
                int from = open >= 0 && cited.start() - open <= 120
                        ? open : Math.max(0, cited.start() - 20);
                String before = said.substring(from, cited.start());
                if (before.contains("YMXS") || before.contains("DTX")) {
                    continue;
                }
                Path at = Path.of("doc", cited.group(1) + ".md");
                if (!Files.exists(at)) {
                    at = Path.of(cited.group(1) + ".md");
                }
                if (!Files.exists(at)) {
                    continue;
                }
                if (!defined.containsKey(at)) {
                    defined.put(at, clauses(at));
                }
                read++;
                if (!defined.get(at).contains(cited.group(2))) {
                    dangling.add(p + " cites " + cited.group());
                }
            }
        }
        final int opened = read;
        assertTrue(opened > 100, () -> "only " + opened
                + " citations read; the check is asleep");
        assertTrue(dangling.isEmpty(), () -> String.join("\n", dangling));
    }

    /** The version of a Maven dependency in pom.xml. */
    private static String artifact(String pom, String named) {
        Matcher said = Pattern.compile("<artifactId>" + named
                + "</artifactId>\\s*<version>([^<]+)</version>").matcher(pom);
        assertTrue(said.find(), "pom.xml requires no " + named);
        return said.group(1);
    }

    /** The version of a module in go.mod. */
    private static String module(String mod, String named) {
        Matcher said = Pattern.compile("github\\.com/odipar/" + named
                + "/go (v[^\\s]+)").matcher(mod);
        assertTrue(said.find(), "go.mod requires no " + named);
        return said.group(1);
    }

    /**
     * The versions of DTX and YMXS in the documents must be those that the
     * two trees use. They change with every release of these repositories,
     * and tools.md 19.2 and 19.3 and requirements.md R1 were once several
     * releases behind.
     */
    @Test
    void everyReleaseTheDocumentsNameIsTheOneTheBuildRequires()
            throws IOException {
        String pom = read(POM);
        String dtx = artifact(pom, "dtx");
        String ymxs = artifact(pom, "ymxs");
        String mod = read(GO_MOD);
        assertEquals("v" + dtx, module(mod, "dtx"),
                "go.mod and pom.xml require two releases of DTX");
        assertEquals("v" + ymxs, module(mod, "ymxs"),
                "go.mod and pom.xml require two releases of YMXS");
        String tools = read(TOOLS);
        String spec = read(SPEC);
        for (String name : List.of("SPEC", "abi")) {
            assertTrue(spec.contains("https://github.com/odipar/DTX/blob/v" + dtx + "/doc/" + name + ".md"));
        }
        assertEquals(List.of(dtx, "`github.com/odipar/dtx/go v" + dtx + "`"),
                Figures.row(tools, "Dependency", "DTX"));
        assertEquals(List.of("Included in DTX", "`github.com/odipar/maat/go " + module(mod, "maat")
                + "`"), Figures.row(tools, "Dependency", "MAAT"));
        assertEquals(List.of(ymxs, "`github.com/odipar/ymxs/go v" + ymxs + "`"),
                Figures.row(tools, "Dependency", "YMXS"));
    }

    /** The clauses of a document, `**N.N**` and `## N.N`. The number of a
     *  section counts for the section and for the clauses in it. */
    private static Set<String> clausesOf(String said) {
        Set<String> out = new HashSet<>();
        Matcher m = Pattern.compile("(?m)^(?:\\*\\*|#+ )R?(\\d+(?:\\.\\d+)*)").matcher(said);
        while (m.find()) {
            String clause = m.group(1);
            out.add(clause);
            for (int dot = clause.indexOf('.'); dot > 0; dot = clause.indexOf('.', dot + 1)) {
                out.add(clause.substring(0, dot));
            }
        }
        return out;
    }

    /**
     * The messages in BINARIES.md, tools.md and SPEC.md 6.5 must be the same
     * in both trees. For each part of a message that is in the Java code, the
     * Go code must have the same text. Letters for values and numbers are
     * left out.
     *
     * <p>{@code BinariesTest.theVersionsTheDocumentsReportAreTheOnesWritten}
     * checks the numbers. In 0.4.11, the descriptor of the stub became
     * version 2 in BINARIES.md 4.2, but 4.5 still had 1.
     */
    @Test
    void everyLineATableReportsReadsTheSameInBothTrees() throws IOException {
        String java = tree(Path.of("src/main/java/org/ymxr"), ".java");
        String go = tree(Path.of("go"), ".go");
        List<String> read = new ArrayList<>();
        for (Path at : List.of(Path.of("doc/BINARIES.md"), Path.of("doc/tools.md"), SPEC)) {
            List<String> messages = reported(at.equals(SPEC) ? errorsOfAWriter() : read(at));
            assertFalse(messages.isEmpty(), "Missing diagnostic table in " + at);
            for (String said : messages) {
                List<String> parts = new ArrayList<>();
                for (String part : said.split("\\b[A-Zi]\\b|[0-9][0-9,]*")) {
                    String one = part.strip();
                    if (one.length() >= 12) {
                        parts.add(one);
                    }
                }
                if (parts.isEmpty()) {
                    continue;
                }
                // The longest part of the message between the figures. A name
                // that the tool fills in, such as that of a tag or a tool, is
                // between two parts as well.
                String part = parts.stream().max(Comparator.comparingInt(String::length))
                        .orElseThrow();
                if (!java.contains(part)) {
                    // a message of the shared tool or of a script, which is
                    // not in these two trees
                    continue;
                }
                read.add(said);
                assertTrue(go.contains(part),
                        at + " reports \"" + said + "\" and the Go tree lacks \""
                        + part + "\"");
            }
        }
        assertTrue(read.size() >= 30, "the tables report " + read.size() + " lines of the tools");
    }

    /** SPEC.md 6.5, the errors of a writer. */
    private static String errorsOfAWriter() throws IOException {
        String document = read(SPEC);
        int start = document.indexOf("\n### 6.5 ");
        int end = document.indexOf("\n## 7.", start);
        assertTrue(start >= 0 && end > start, "Missing SPEC.md 6.5");
        return document.substring(start, end);
    }

    /**
     * Each error that {@link Schema}, {@link Pitches} and {@link Claims}
     * report for a tune must be in the tables of SPEC.md 6.5. The test reads
     * the texts in the code. Where the code puts a value between two of them,
     * the table can have any text. Two errors are left out, because they are
     * not about a tune: a prescaler without a select, and a timer without an
     * effect.
     */
    @Test
    void everyErrorOfAWriterIsInTheTable() throws IOException {
        List<String> table = reported(errorsOfAWriter());
        List<String> missing = new ArrayList<>();
        int read = 0;
        for (String name : List.of("Schema", "Pitches", "Claims")) {
            Matcher thrown = Pattern.compile("throw new IllegalArgumentException\\((.*?)\\);",
                    Pattern.DOTALL).matcher(read(Path.of("src/main/java/org/ymxr", name + ".java")));
            while (thrown.find()) {
                // two strings in a row become one, and a choice between two
                // strings becomes two messages
                String code = thrown.group(1).replaceAll("\"\\s*\\+\\s*\"", "");
                Matcher choice = Pattern.compile(
                        "\\([^\"(]*\\?\\s*(\"[^\"]*\")\\s*:\\s*(\"[^\"]*\")\\)").matcher(code);
                List<String> made = choice.find()
                        ? List.of(choice.replaceFirst("$1"), choice.replaceFirst("$2"))
                        : List.of(code);
                for (String one : made) {
                    String said = one.replaceAll("\"\\s*\\+\\s*\"", "");
                    if (said.startsWith("\"no select divides by ")
                            || said.startsWith("\"no effect runs on Timer ")) {
                        continue;
                    }
                    List<String> texts = Pattern.compile("\"([^\"]*)\"").matcher(said).results()
                            .map(text -> Pattern.quote(text.group(1))).toList();
                    String message = String.join(".+", texts) + (said.endsWith("\"") ? "" : ".+");
                    read++;
                    if (table.stream().noneMatch(row -> row.matches(message))) {
                        missing.add(name + ": " + said.replaceAll("\\s+", " "));
                    }
                }
            }
        }
        assertTrue(missing.isEmpty(), "SPEC.md 6.5 lacks " + String.join("\n", missing));
        assertTrue(read >= 25, "the code has " + read + " errors of a writer");
    }

    /** The messages in the tables of a document: in the last cell of a row,
     *  each text between backquotes with three or more words that starts with
     *  a small letter. */
    private static List<String> reported(String document) {
        List<String> out = new ArrayList<>();
        Matcher row = Pattern.compile("^\\|(.*)\\|\\s*$", Pattern.MULTILINE)
                .matcher(document);
        while (row.find()) {
            String[] cells = row.group(1).split("\\|");
            if (cells.length < 2) {
                continue;
            }
            Matcher said = Pattern.compile("`([^`]+)`").matcher(cells[cells.length - 1]);
            while (said.find()) {
                String one = said.group(1);
                if (one.split("\\s+").length >= 3 && Character.isLowerCase(one.charAt(0))) {
                    out.add(one);
                }
            }
        }
        return out;
    }

    /** All sources of a tree as one text. */
    private static String tree(Path at, String ending) throws IOException {
        StringBuilder out = new StringBuilder();
        try (Stream<Path> found = Files.walk(at)) {
            for (Path one : found.filter(p -> p.toString().endsWith(ending)).toList()) {
                out.append(Files.readString(one)).append('\n');
            }
        }
        // a message that the code makes from two strings becomes one text
        // here
        return out.toString().replaceAll("\"\\s*\\+\\s*\"", "")
                .replaceAll("\"\\s*\\+\\n?\\s*\"", "");
    }

    /**
     * Every reference to a clause of a specification must be to a clause that
     * exists.
     *
     * <p>A reference is the number in parentheses, `(3.1.2)`. A reader found
     * one in ST4 and one in YMXS to a clause that did not exist, and this
     * test checks all of them. The other documents are not checked here.
     */
    @Test
    void everyCitationLandsOnAClause() throws IOException {
        List<String> wrong = new ArrayList<>();
        for (Path at : List.of(SPEC, REQ, Path.of("doc/BINARIES.md"), TERM, TOOLS)) {
            String said = read(at);
            Set<String> clauses = clausesOf(said);
            Matcher m = Pattern.compile("\\((\\d+(?:\\.\\d+){1,3})\\)").matcher(said);
            while (m.find()) {
                if (!clauses.contains(m.group(1))) {
                    wrong.add(at + " cites (" + m.group(1) + "), which is no clause of it");
                }
            }
        }
        assertTrue(wrong.isEmpty(), String.join("\n", wrong));
    }

    /** The ring sizes that the writer tries for the default unit. */
    private static List<Long> rings(int columns) {
        return java.util.Arrays.stream(Tune.ringsOf(columns, YmToYmxr.UNIT)).asLongStream()
                .boxed().toList();
    }

    @Test
    void theRingsAndTheReachMatchTheWriter() throws IOException {
        String tools = read(TOOLS);
        String spec = read(SPEC);
        int unit = YmToYmxr.UNIT;
        assertTrue(spec.contains("| P at k = " + unit + " |"));
        for (int c : List.of(Columns.C, Columns.MAPPED, Columns.ALL, Columns.C + Pitch.COLUMNS,
                Columns.MAPPED + Pitch.COLUMNS, Columns.ALL + Pitch.COLUMNS)) {
            assertEquals(String.join(", ", rings(c).stream().map(ConsistencyTest::string).toList()),
                    Figures.row(tools, "Columns", "" + c).getFirst());
            assertEquals(Tune.ringOf(0, c, c, unit), rings(c).getFirst().intValue());
            for (int width : List.of(c, c + 1, c + 3, c + 4)) {
                assertEquals(Tune.period(width, unit), Figures.value(spec, "Columns C", "" + width, 0));
            }
        }
        for (int c : List.of(2, Columns.C, Columns.MAPPED, Columns.ALL, Columns.ALL + 3, Columns.ALL + 4,
                Columns.WHOLE, Columns.WHOLE + 1)) {
            assertEquals(Tune.reach(c), Figures.value(tools, "Live columns", c == 2 ? "2 or fewer" : "" + c, 0));
        }
    }

    /** The table for -hatari in tools.md must have the same rule as the rig
     *  for the times that Hatari reports too late: the lines, the first and
     *  the last cycle of these times, and how late they are. */
    @Test
    void theLateTimesOfHatariAreTheRigs() throws IOException {
        String rig = read(RIG);
        int[] late = new int[3];
        String[] named = {"LATE_FROM", "LATE_TO", "LATE_BY"};
        for (int i = 0; i < 3; i++) {
            Matcher one = Pattern.compile("^" + named[i] + " = (\\d+)$", Pattern.MULTILINE)
                    .matcher(rig);
            assertTrue(one.find(), "the rig has no " + named[i]);
            late[i] = Integer.parseInt(one.group(1));
        }
        Matcher lines = Pattern.compile("^LATE_LINES = \\(([\\d, ]+)\\)$", Pattern.MULTILINE)
                .matcher(rig);
        assertTrue(lines.find(), "the rig has no LATE_LINES");
        for (String line : lines.group(1).split(", ")) {
            assertEquals(List.of(late[0] + " to " + (late[1] + late[2] - 1),
                    "" + late[1], "" + late[0], "" + late[1], "" + late[2]),
                    Figures.row(read(TOOLS), "Trace line", line));
        }
    }
}
