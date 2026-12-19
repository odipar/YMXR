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
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.ToLongFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.ymxr.doc.Documents;
import org.junit.jupiter.api.Test;

/**
 * The documents against themselves: every reference that can be followed,
 * every figure that can be recomputed.
 *
 * <p>{@code HouseStyleTest} checks the prose against {@code AGENTS.md} and
 * {@code GlossaryTest} the terms against the glossary. This checks the
 * numbers and the pointers, which drift as a document is
 * edited: a requirement renumbered, a section renamed, a column added, a
 * ratio left over from the figures before it.
 */
final class ConsistencyTest {

    private static final Path SPEC = Path.of("doc/SPEC.md");
    private static final Path REQ = Path.of("doc/requirements.md");
    private static final Path GLO = Path.of("doc/glossary.md");
    private static final Path TERM = Path.of("doc/terminology.md");
    private static final Path EXP = Path.of("doc/experiments.md");
    private static final Path PERF = Path.of("doc/performance.md");
    private static final Path PLAN = Path.of("doc/plan.md");
    private static final Path WRITING = Path.of("doc/writing.md");

    /** Every document of the repository, which every check here reads.
     *  dist/ is the output of release/publish.sh, which git ignores: the
     *  copy of wasm/README.md there links what the zip lacks. Under
     *  .claude/worktrees/, which git ignores too, are checkouts of other
     *  branches. */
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

    /** A claim in prose, where any space may be the line wrap. */
    private static Pattern wrapped(String claim) {
        return Pattern.compile(claim.replace(" ", "\\s+"));
    }

    /** The rows of the column table: first index, last index, its text. */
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
        // The report names a column on every row, in the player's
        // vocabulary for that column (AGENTS.md, one vocabulary), so
        // SPEC.md's table is the reference for it.
        List<Object[]> rows = columnTable(read(SPEC));
        List<String> astray = new ArrayList<>();
        for (Object[] r : rows) {
            int first = (Integer) r[0];
            int last = (Integer) r[1];
            String reaches = (String) r[2];
            for (int c = first; c <= last; c++) {
                String name = Tune.name(c);
                // A row is the column's name, and anything further
                // follows a comma: "R0, voice A tone period, fine",
                // "effect 0 timer control, Timer A's control register".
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
    void theColumnTableAddsUpToWhatTheProseClaims() throws IOException {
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
            // columns 0 to 13 reach R0 to R13, one a register
            if (first <= 13 && !((String) r[2]).startsWith("R" + first + ",")) {
                astray.add("column " + first + " reads " + r[2]);
            }
            next = last + 1;
            columns += last - first + 1;
        }
        assertTrue(gaps.isEmpty(), () -> "the column indices break: " + gaps);
        assertTrue(astray.isEmpty(), () -> "a register column is not its"
                + " register: " + astray);

        Matcher m = wrapped("(\\d+) columns of the (\\d+) R3\\.4 allows, each"
                + " one byte, so a row is (\\d+) bytes").matcher(spec);
        assertTrue(m.find(), "SPEC.md has no column and byte count");
        int saidColumns = Integer.parseInt(m.group(1));
        int saidBytes = Integer.parseInt(m.group(3));
        Matcher ceiling = Pattern.compile("\\*\\*R3\\.4\\*\\* At most (\\d+) columns")
                .matcher(read(REQ));
        assertTrue(ceiling.find(), "requirements.md's R3.4 has no ceiling");
        assertEquals(Integer.parseInt(ceiling.group(1)), Integer.parseInt(m.group(2)),
                "SPEC.md cites R3.4's ceiling");
        int c = columns;
        assertTrue(saidColumns == c && saidBytes == c,
                () -> "the table has " + c + " columns of one byte; the prose"
                        + " reads " + saidColumns + " and " + saidBytes);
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
        // A citation a document qualifies with DTX is DTX's requirements and
        // not this repository's: tools.md cites DTX's R5.6 and R5.11 for
        // what a unit requires of a column's bytes. Those are read out first.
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

    /** Every row of the glossary's table, its term and where it points. */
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
     * The two envelope cycles of SPEC.md 2.1.3 against the formula of
     * terminology.md 1.4 at the periods the clause names, and the high
     * period against the marker's bit.
     */
    @Test
    void theEnvelopeCyclesAreTheFormulaAtThosePeriods() throws IOException {
        Matcher formula = wrapped("envelope frequency = ([\\d,]+) / \\("
                + "(\\d+) x envelope period\\)").matcher(read(TERM));
        assertTrue(formula.find(), "terminology.md has no envelope formula");
        long clock = number(formula.group(1));
        long steps = number(formula.group(2));
        Matcher said = wrapped("period ([\\d,]+) is one cycle in (\\d+\\.\\d+)"
                + " seconds and period ([\\d,]+) one in (\\d+\\.\\d+)"
                + " seconds").matcher(read(SPEC));
        assertTrue(said.find(), "SPEC.md 2.1.3 has no envelope cycles");
        for (int pair = 1; pair <= 3; pair += 2) {
            long period = number(said.group(pair));
            double seconds = Math.round(steps * period * 100.0 / clock) / 100.0;
            double reads = Double.parseDouble(said.group(pair + 1));
            assertTrue(seconds == reads, () -> "period " + string(period)
                    + " is one cycle in " + seconds + " seconds, and the"
                    + " sentence reads " + reads);
        }
        assertEquals(0x7F * 256L + 0xFF, number(said.group(1)),
                "the period 2.1.3 names for 4.19 seconds is another");
        assertEquals(0xFFFF, number(said.group(3)),
                "the period a source of this target reaches is not the one 2.1.3 names");
        assertEquals(-1, Columns.MARKER[20],
                "a source on target 20 is counted, so no column of it marks (2.1.3)");
    }

    /**
     * The payload of a DTX1 table against the row it has in SPEC.md 3.1.2.
     * That row read "C times align(R)" for a release, which is a byte too
     * long for an odd R: the last column of a table has no padding after
     * it, as the writer shows at every R and C below.
     */
    @Test
    void theDtx1PayloadIsTheRowOfTheTable() throws IOException {
        assertTrue(read(SPEC).contains(
                "| 16 | (C - 1) times align(R) + R |"),
                "SPEC.md 3.1.2 has another length for the payload");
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

        // A table's per-frame column is read against the frame count nearest
        // above it: the corpus tables count all 543 tunes, the gain table the
        // 41 with a .ymx beside them.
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
            // "against raw" divides the raw rows by the row; every other
            // ratio column divides the row by the table's first row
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
     * performance.md's play-call table by tune: the call on average, the
     * call at most, the advance on average, and the advance in the
     * costliest frame. The rig writes these figures and fails where the
     * table is not what it counts, so the table is the measurement and
     * the checks below recompute the summary tables from it.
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

    /** The least and the greatest of one figure over that table. */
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
     * The program's clock in performance.md against itself: the handler's
     * cycles a tick at 50 Hz and at 60 Hz, the routine around the play call,
     * and the 44 cycles of the interrupt's entry, and the section's sums,
     * percentages and rounded savings read against those.
     * {@code test_ymxr.py -clock} reads the three figures against Hatari;
     * this reads what the section builds on them.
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
        String[] limits = stub.get(2).split(" to ");
        assertEquals(2, limits.length);
        double mid = (number(limits[0]) + number(limits[1])) / 2.0 + enter;
        var old = Figures.row(text, "Old clock", "Approximate cost");
        assertEquals(Math.round(50 * mid / 100.0) * 100, number(old.get(0)));
        assertEquals(Math.round(40 * mid / 100.0) * 100, number(old.get(1)));
    }

    private static void checkRange(String label, long[] range) throws IOException {
        var row = Figures.row(read(PLAN), "Across tunes", label);
        assertEquals(string(range[0]), row.get(0), label);
        assertEquals(string(range[1]), row.get(1), label);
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

    @Test
    void theTickSavingsReadTheTablesCalls() throws IOException {
        String perf = read(PERF);
        var calls = playCalls(perf);
        var first = Figures.row(perf, "Square ticks", "Synergy Credits");
        long perTick = Math.round(number(first.get(1)) / Double.parseDouble(first.get(0)));
        for (String tune : List.of("Synergy Credits", "DBA 2", "DBA 5")) {
            var tick = Figures.row(perf, "Square ticks", tune);
            long saved = number(tick.get(1));
            assertTrue(saved > 0 && saved < Objects.requireNonNull(calls.get(tune))[0], tune);
            assertEquals(Math.round(perTick * Double.parseDouble(tick.get(0))), saved, tune);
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

    /** Column counts in writing.md. */
    private static final Map<String, Integer> COUNT = Map.of("thirty", 30, "thirty-four", 34);

    private static int count(String word) {
        return Objects.requireNonNull(COUNT.get(word), () -> "no count spelled " + word);
    }

    /** The table against YMX by tune and player: the call on average, at
     *  the 99th call in a hundred and at most. */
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

    /** Compare both players on the same samples and check the YMX split. */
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
            assertEquals((peak > 0 ? "+" : "") + peak + "%", change.get(1));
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
            if (i == 0) {
                assertEquals(turns - live, Figures.value(perf, "Measure", "Idle turns", 0));
                assertEquals(units, peak);
            } else {
                assertEquals(Columns.C, turns);
                assertEquals(Figures.value(perf, "Decoder", "Turrican - world 4-3", 2), peak);
            }
        }
    }

    /**
     * The raster monitor's section against what it names: a scanline
     * against ym/cost.py's, the entry and the rte against the section on
     * the program's clock and the rig's ENTRY, the cycles of a tick's
     * colour against the player's COST_MARK and the colours against
     * ym/cost.py's, and the tunes of the rig's check against its list. The
     * rig's -onlybars reads the
     * cycles the call computes the bar in.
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
        assertEquals(only("^COST_MARK\\s+equ\\s+(\\d+)", player), monitor.get(3));
        List<String> colours = new ArrayList<>();
        for (int effect = 0; effect < 4; effect++) {
            colours.add("0x" + only("^PERF_FX" + effect + "\\s+equ\\s+\\$(\\w+)", player));
        }
        assertEquals(String.join(", ", colours), only("^TICKS = \\((.*)\\)", cost),
                "the colours of the ticks in ym/cost.py");
        String list = rig.substring(rig.indexOf("BAR_TUNES = ("), rig.indexOf("BAR_FRAMES = "));
        Matcher name = Pattern.compile("\"[^\"]+\"(?:\\s+\"[^\"]+\")*").matcher(list);
        int counted = 0;
        while (name.find()) {
            counted++;
        }
        assertEquals(counted, Figures.value(section, "Bar calculation", "`-onlybars`", 2));
    }

    /** The colours of the four ticks over black, white and the monitor's
     *  two colours: apart from one another, from the background and from the
     *  two, so each band on the screen is one thing. */
    @Test
    void theColoursOfTheTicksAreApart() throws IOException {
        String player = PlayerTest.source();
        int work = Integer.parseInt(only("^PERF_FRAME\\s+equ\\s+\\$(\\w+)", player), 16);
        int bar = Integer.parseInt(only("^PERF_BAR\\s+equ\\s+\\$(\\w+)", player), 16);
        for (int under : new int[] {0x000, 0x777, work, bar}) {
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

    /** The one group of the one line of a source a pattern finds. */
    private static String only(String pattern, String source) {
        Matcher m = Pattern.compile(pattern, Pattern.MULTILINE).matcher(source);
        assertTrue(m.find(), "no line " + pattern);
        String found = m.group(1);
        assertFalse(m.find(), "two lines " + pattern);
        return found;
    }

    /**
     * The section on a counted tick of two columns against its table and
     * the marker's arithmetic: the rig reads each build's two columns
     * against its count, a run a build, and this reads the differences the
     * section draws against both builds at once. The section's table had
     * the absolute build's figures under the plain build's name.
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

    /** A count spelled out, zero to twenty-nine. */
    private static final List<String> SPELLED = List.of("zero", "one", "two", "three", "four",
            "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve", "thirteen",
            "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen", "twenty",
            "twenty-one", "twenty-two", "twenty-three", "twenty-four", "twenty-five",
            "twenty-six", "twenty-seven", "twenty-eight", "twenty-nine");

    static int spelled(String word) {
        int at = SPELLED.indexOf(word);
        assertTrue(at >= 0, () -> "no count spelled " + word);
        return at;
    }

    /**
     * writing.md, the guide for a writer, against the reader, the packer
     * and the conformance kit: the versions a reader reads and the one a
     * writer writes for each shape of tune, the ring the packer clamps to,
     * and the kit's files, their versions and their lines in MANIFEST.txt.
     * The guide read version 3 while the format reached 6: it read a
     * version other than $0003 as rejected, a source as one column, and
     * eleven tune files where the kit had fifteen.
     */
    @Test
    void theWritersGuideReadsTheFormatAndTheKit() throws IOException {
        String guide = read(WRITING);
        Matcher reads = wrapped("a version other than (\\d+), (\\d+), (\\d+) and (\\d+), versions"
                + " (\\d+) to (\\d+) among them, whose table is DTX2").matcher(guide);
        assertTrue(reads.find(), "writing.md names no version a reader reads");
        assertEquals(Tune.OLDEST, Integer.parseInt(reads.group(1)), "the oldest version read");
        assertEquals(Tune.DEFERRED, Integer.parseInt(reads.group(2)),
                "the first version with a deferred start");
        assertEquals(Tune.UNMAPPED, Integer.parseInt(reads.group(3)),
                "the version of a tune that maps no value");
        assertEquals(Tune.VERSION, Integer.parseInt(reads.group(4)), "the highest version read");
        assertEquals(Tune.VERSION_DTX2, Integer.parseInt(reads.group(5)),
                "the first version of a DTX2 table");
        assertEquals(Tune.VERSION_DTX2_LAST, Integer.parseInt(reads.group(6)),
                "the last version of a DTX2 table");
        Matcher writes = wrapped("A writer writes version (\\d+), or (\\d+) where a row maps a"
                + " value \\(SPEC\\.md 3\\.3\\.5\\)").matcher(guide);
        assertTrue(writes.find(), "writing.md names no version a writer writes");
        assertEquals(Tune.UNMAPPED, Integer.parseInt(writes.group(1)), "the version written");
        assertEquals(Tune.VERSION, Integer.parseInt(writes.group(2)),
                "the version written where a row maps a value");

        Matcher ring = wrapped("the bytes a live column unpacks through: a multiple of the"
                + " period, at least two periods, and at most ([\\d,]+) divided by the live"
                + " columns less one; at unit (\\d+) a multiple of (\\w+), at least (\\d+),"
                + " and in version (\\d+) a multiple of ([\\w-]+), at least (\\d+)")
                .matcher(guide);
        assertTrue(ring.find(), "writing.md has no ring");
        assertEquals(Tune.REACH, number(ring.group(1)), "the reach a ring is bounded by");
        int unit = Integer.parseInt(ring.group(2));
        assertEquals(YmToYmxr.UNIT, unit, "the unit of the ring's figures, the default");
        assertEquals(Tune.period(Columns.C, unit), count(ring.group(3)),
                "the ring's multiple, the period");
        assertEquals(Tune.ringOf(0, Columns.C, Columns.C, unit), Integer.parseInt(ring.group(4)),
                "the least ring");
        assertEquals(Tune.VERSION, Integer.parseInt(ring.group(5)), "the version of 34 columns");
        assertEquals(Tune.period(Columns.MAPPED, unit), count(ring.group(6)),
                "the period of version 10");
        assertEquals(Tune.ringOf(0, Columns.MAPPED, Columns.MAPPED, unit),
                Integer.parseInt(ring.group(7)), "the least ring of version 10");

        Path kit = Path.of("doc/conformance/tunes");
        List<Path> files;
        try (Stream<Path> at = Files.list(kit)) {
            files = at.filter(one -> one.toString().endsWith(".ymxr")).sorted().toList();
        }
        Matcher tunes = wrapped("`doc/conformance/tunes/` has ([\\w-]+) tune files: ([\\w-]+) a"
                + " reader reads, (\\w+) of version (\\d+), (\\w+) of version (\\d+),"
                + " `([\\w-]+)\\.ymxr`, (\\w+) of version (\\d+), `([\\w-]+)\\.ymxr` and"
                + " `([\\w-]+)\\.ymxr`, (\\w+) of version (\\d+), `([\\w-]+)\\.ymxr`,"
                + " (\\w+) of version (\\d+), `([\\w-]+)\\.ymxr`, `([\\w-]+)\\.ymxr` and"
                + " `([\\w-]+)\\.ymxr`, (\\w+) of version (\\d+), `([\\w-]+)\\.ymxr`,"
                + " `([\\w-]+)\\.ymxr`, `([\\w-]+)\\.ymxr`, `([\\w-]+)\\.ymxr` and"
                + " `([\\w-]+)\\.ymxr`, and (\\w+) of version (\\d+), `([\\w-]+)\\.ymxr`; and"
                + " `wrong-version\\.ymxr`, version `\\$([0-9A-F]{4})`").matcher(guide);
        assertTrue(tunes.find(), "writing.md has no count of the kit's tune files");
        assertEquals(files.size(), spelled(tunes.group(1)), "the kit's tune files");
        TreeMap<Integer, List<String>> versions = new TreeMap<>();
        int read = 0;
        for (Path one : files) {
            byte[] file = Files.readAllBytes(one);
            int version = (file[4] & 0xFF) << 8 | file[5] & 0xFF;
            String name = one.getFileName().toString();
            if (name.equals("wrong-version.ymxr")) {
                assertEquals(Integer.parseInt(tunes.group(30), 16), version,
                        "wrong-version.ymxr's version");
                assertTrue(!Tune.reads(version), "wrong-version.ymxr is one a reader"
                        + " reads");
            } else {
                versions.computeIfAbsent(version, v -> new ArrayList<>()).add(name);
                read++;
            }
        }
        assertEquals(read, spelled(tunes.group(2)), "the kit's tune files a reader reads");
        assertEquals(List.of(Integer.parseInt(tunes.group(4)), Integer.parseInt(tunes.group(6)),
                Integer.parseInt(tunes.group(9)), Integer.parseInt(tunes.group(13)),
                Integer.parseInt(tunes.group(16)), Integer.parseInt(tunes.group(21)),
                Integer.parseInt(tunes.group(28))),
                List.copyOf(versions.keySet()), "the versions of the kit's tune files");
        assertEquals(versions.getOrDefault(Integer.parseInt(tunes.group(4)), List.of()).size(),
                spelled(tunes.group(3)), "the kit's tune files of version " + tunes.group(4));
        assertEquals(List.of(tunes.group(7) + ".ymxr"),
                versions.get(Integer.parseInt(tunes.group(6))),
                "the kit's tune files of version " + tunes.group(6));
        assertEquals(1, spelled(tunes.group(5)), "the count of version " + tunes.group(6));
        assertEquals(List.of(tunes.group(10) + ".ymxr", tunes.group(11) + ".ymxr"),
                versions.get(Integer.parseInt(tunes.group(9))),
                "the kit's tune files of version " + tunes.group(9));
        assertEquals(2, spelled(tunes.group(8)), "the count of version " + tunes.group(9));
        assertEquals(List.of(tunes.group(14) + ".ymxr"),
                versions.get(Integer.parseInt(tunes.group(13))),
                "the kit's tune files of version " + tunes.group(13));
        assertEquals(1, spelled(tunes.group(12)), "the count of version " + tunes.group(13));
        assertEquals(List.of(tunes.group(17) + ".ymxr", tunes.group(18) + ".ymxr",
                tunes.group(19) + ".ymxr"), versions.get(Integer.parseInt(tunes.group(16))),
                "the kit's tune files of version " + tunes.group(16));
        assertEquals(3, spelled(tunes.group(15)), "the count of version " + tunes.group(16));
        assertEquals(List.of(tunes.group(22) + ".ymxr", tunes.group(23) + ".ymxr",
                tunes.group(24) + ".ymxr", tunes.group(25) + ".ymxr", tunes.group(26) + ".ymxr"),
                versions.get(Integer.parseInt(tunes.group(21))),
                "the kit's tune files of version " + tunes.group(21));
        assertEquals(5, spelled(tunes.group(20)), "the count of version " + tunes.group(21));
        assertEquals(List.of(tunes.group(29) + ".ymxr"),
                versions.get(Integer.parseInt(tunes.group(28))),
                "the kit's tune files of version " + tunes.group(28));
        assertEquals(1, spelled(tunes.group(27)), "the count of version " + tunes.group(28));
        String manifest = read(Path.of("doc/conformance/MANIFEST.txt"));
        for (Path one : files) {
            assertTrue(manifest.contains(" tunes/" + one.getFileName() + "\n"),
                    () -> "MANIFEST.txt names no " + one.getFileName());
        }
    }

    /**
     * Checks writing.md's column counts, mapping positions, key limits
     * and volume-table example against the implementation.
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

    /** Check the budget, tick paths and change in refill window. */
    @Test
    void thePlanReadsTheBudgetAndTheTables() throws IOException {
        String plan = read(PLAN);
        String perf = read(PERF);
        Matcher budget = wrapped("A play call costs at most ([\\d,]+) cycles").matcher(read(REQ));
        assertTrue(budget.find(), "requirements.md has no budget in R4.5");
        long most = number(budget.group(1));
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
        String ticks = perf.substring(perf.indexOf("## A tick\n"), perf.indexOf("| tick | as it is | lean |"));
        String[] paths = {"a square's two rows, no place stepped", "a row written, the place stepped",
                "the marker, the place to row `RR`"};
        String[] labels = {"Square", "Row (digidrum)", "Loop marker"};
        long[] cycles = new long[3];
        for (int i = 0; i < paths.length; i++) {
            cycles[i] = Figures.value(ticks, "tick", paths[i], 0);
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
     * Every glossary row names the document that explains its term, and
     * and no check opened that document. requirements.md R0.7 allows no second
     * word for a thing that has one, so the document explaining a term
     * names it: SPEC.md 3.1 wrote "the index's entry" where the glossary
     * lists "index entry".
     *
     * <p>A term of a letter or two is found in any prose, so those rows
     * pass on anything; the check reaches the rest.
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
     * SPEC.md 4.8's table of the row a source begins at, recomputed from
     * the rule: a deferred start with bit 5 at 0 at R modulo R', a start at
     * its frame at the place P modulo R', which is P where R' is R or
     * more, and either with bit 5 at 1 at row 0.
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

    /** Each group of a match, as a number. */
    private static List<Integer> groupsOf(Matcher found) {
        List<Integer> out = new ArrayList<>();
        for (int g = 1; g <= found.groupCount(); g++) {
            out.add(Integer.parseInt(found.group(g)));
        }
        return out;
    }

    /**
     * Checks SPEC.md's target/mapping columns, key ranges, effects byte
     * and version 9 header example against constants and fixture bytes.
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
        Matcher fifth = wrapped("In version (\\d+) column (\\d+) \\+ i is a fifth, the effect's"
                + " mapping column").matcher(spec);
        assertTrue(fifth.find(), "SPEC.md 1.8.1 has no mapping column");
        assertEquals(List.of(Tune.VERSION, Columns.MAPPING), groupsOf(fifth), "1.8.1");
        Matcher row = wrapped("Read the current row, columns 0 to (\\d+), and (\\d+) to (\\d+) in"
                + " version (\\d+)\\.").matcher(spec);
        assertTrue(row.find(), "SPEC.md 4.2 has no columns of a row");
        assertEquals(List.of(Columns.C - 1, Columns.MAPPING, Columns.MAPPED - 1, Tune.VERSION),
                groupsOf(row), "4.2 step 2, the columns a frame reads");
        Matcher effect = wrapped("its mapping column M, column (\\d+) \\+ i in version (\\d+) and"
                + " unset in every row of versions (\\d+) to (\\d+),").matcher(spec);
        assertTrue(effect.find(), "SPEC.md 4.3 has no mapping column");
        assertEquals(List.of(Columns.MAPPING, Tune.VERSION, Tune.OLDEST, Tune.UNMAPPED),
                groupsOf(effect), "4.3, the mapping column of each version");
        Matcher keys = wrapped("the key in bits 6 to 0 of the marker's column of a marked source,"
                + " 0 to (\\d+); k \\+ (\\d+) for key k on `setR7` \\(rule 2\\(f\\)\\); the key, 0"
                + " to (\\d+), in every other column\\. A key of (\\d+) or more").matcher(spec);
        assertTrue(keys.find(), "SPEC.md rule 2(h) has no keys");
        assertEquals(List.of(Sources.MARK - 1, Columns.PORTS, Columns.MOST_ENTRIES - 1,
                Sources.MARK), groupsOf(keys), "rule 2(h), the keys of each column");
        Matcher effects = wrapped("the byte at 8 as a decimal integer, 0 to (\\d+), and (\\d+) to"
                + " (\\d+) in version (\\d+), where bits 7 and 6 are 0").matcher(spec);
        assertTrue(effects.find(), "SPEC.md 7.2 has no range of the effects used");
        assertEquals(List.of(Columns.MAPS - 1, Columns.MAPS, 2 * Columns.MAPS - 1, Tune.VERSION),
                groupsOf(effects), "7.2, the effects used");
        Matcher example = wrapped("begins `([0-9A-F ]+)`: the (\\d+) bytes of the name at (\\d+),"
                + " and the DTX3 table at (\\d+)\\.").matcher(spec);
        assertTrue(example.find(), "SPEC.md 3.3.5 has no example of a tune file");
        java.util.HexFormat hex = java.util.HexFormat.of();
        byte[] said = hex.parseHex(example.group(1).replaceAll("\\s+", ""));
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
                List.of(Integer.parseInt(example.group(2)), Integer.parseInt(example.group(3)),
                        Integer.parseInt(example.group(4))), "3.3.5, the name and the table");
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

    /** The register numbers a phrase names, in the order it names them. */
    private static Set<Integer> registers(String said) {
        Set<Integer> out = new TreeSet<>();
        Matcher one = Pattern.compile("R(\\d+)").matcher(said);
        while (one.find()) {
            out.add(Integer.parseInt(one.group(1)));
        }
        return out;
    }

    /** The registers a "four for ..., five for ..." phrase puts at that
     *  width, one entry a width, read from the {@code at}th such phrase. */
    private static Map<Integer, Set<Integer>> widths(String said, int at) {
        Matcher phrase = Pattern.compile(
                "four\\s+for\\s+([^.]*?),\\s+five\\s+for\\s+([^.]*?)"
                        + "(?:,\\s+and\\s+six|\\.)")
                .matcher(said);
        for (int i = 0; i <= at; i++) {
            assertTrue(phrase.find(), "SPEC.md names no " + (at + 1)
                    + " widths phrase; the check is asleep");
        }
        Map<Integer, Set<Integer>> out = new LinkedHashMap<>();
        out.put(4, registers(phrase.group(1)));
        out.put(5, registers(phrase.group(2)));
        return out;
    }

    /** A Python list of fourteen bytes under that name. */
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

    /** The bits each register reads of the byte written to it: SPEC.md 4
     *  and section 7 name the same widths, and the rig masks by them
     *  (AGENTS.md, Measure). */
    @Test
    void theRegisterWidthsReadTheSameInTheSpecificationAndTheMaskTable()
            throws IOException {
        String spec = read(SPEC);
        Map<Integer, Set<Integer>> writes = widths(spec, 0);
        Map<Integer, Set<Integer>> reports = widths(spec, 1);
        assertEquals(writes, reports,
                "SPEC.md 4 and section 7 read the same register at two widths");
        assertEquals(Set.of(1, 3, 5, 13), writes.get(4), "the registers of four bits");
        assertEquals(Set.of(6, 8, 9, 10), writes.get(5), "the registers of five bits");

        List<Integer> fits = table(RIG, "FITS");
        assertEquals(14, fits.size(), "a mask a sound register");
        for (int r = 0; r < fits.size(); r++) {
            int bits = Integer.bitCount(fits.get(r));
            Set<Integer> named = writes.getOrDefault(bits, Set.of());
            assertEquals(named.contains(r), bits == 4 || bits == 5,
                    "R" + r + " masks to " + bits + " bits, which SPEC.md 4"
                            + " reads as " + (named.contains(r) ? "that" : "another")
                            + " width");
        }
        assertEquals(0x0E, 0xAE & fits.get(13),
                "SPEC.md 4: a row whose R13 column is $AE runs shape $E");
    }

    /**
     * The crossover table of a set: every row's share against the two
     * figures beside it, and the three sentences below it against the
     * table's first and last rows.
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

    /** The clause numbers a document defines: its numbered headings and
     *  the bold number that opens a clause. */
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
     * Every clause a document cites in another document is one that
     * document defines. tools.md cited ymxs.md 1, 3, 3.4, 3.6 and 5 of a
     * numbering ymxs.md never had, written the day the tools became a
     * specification, and no check opened ymxs.md against them.
     *
     * <p>A citation qualified with YMXS or DTX names that repository's
     * document, and the qualifier is anywhere from the parenthesis it
     * opens; a document this repository does not have is that repository's
     * too. RELEASES.md records what was true at each release, so a clause
     * renumbered after one leaves its entry as it was.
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

    /** The version of one Maven dependency of the pom. */
    private static String artifact(String pom, String named) {
        Matcher said = Pattern.compile("<artifactId>" + named
                + "</artifactId>\\s*<version>([^<]+)</version>").matcher(pom);
        assertTrue(said.find(), "pom.xml requires no " + named);
        return said.group(1);
    }

    /** The version of one module of go.mod. */
    private static String module(String mod, String named) {
        Matcher said = Pattern.compile("github\\.com/odipar/" + named
                + "/go (v[^\\s]+)").matcher(mod);
        assertTrue(said.find(), "go.mod requires no " + named);
        return said.group(1);
    }

    /**
     * The releases of DTX and YMXS the documents name against the ones the
     * two trees require. tools.md 19.2 and 19.3 and requirements.md R1 read
     * DTX 0.10.1 and YMXS 0.3.2 while the pom required 0.11.5 and 0.3.4,
     * five releases of one and two of the other later: the versions move
     * with every release of either repository and the prose moved with
     * none of them.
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
        Matcher maven = wrapped("DTX `" + dtx + "` and YMXS `" + ymxs
                + "` in the local Maven repository").matcher(tools);
        assertTrue(maven.find(), "tools.md 19.2 names another pair of"
                + " releases than the pom requires, " + dtx + " and " + ymxs);
        Matcher modules = wrapped("`github.com/odipar/dtx/go v" + dtx
                + "` and `github.com/odipar/ymxs/go v" + ymxs + "`")
                .matcher(tools);
        assertTrue(modules.find(), "tools.md 19.3 names another pair of"
                + " modules than go.mod requires, " + dtx + " and " + ymxs);
        Matcher required = wrapped(dtx + " is the release the Java tree and"
                + " the Go tree read").matcher(read(REQ));
        assertTrue(required.find(), "requirements.md R1 names another"
                + " release of DTX than the build requires, " + dtx);
    }

    /** The clauses one document defines: `**N.N**` and `## N.N`, a section
     *  number marking itself and the clauses under it. */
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
     * Every citation of a specification lands on a clause of it.
     *
     * <p>A citation in these documents is the clause in brackets, `(3.1.2)`,
     * and a reader follows it. ST4's 3.4 pointed at a value no clause set
     * and YMXS's 3.1.1 at a 2.6 no document has, both found by a reader
     * with the documents alone; this reads every one of them at once. The
     * documents outside the list cite SPEC.md by the same brackets, which
     * the Conventions allow and this leaves alone.
     */
    /**
     * Every line a table of BINARIES.md or tools.md reports reads the
     * same in the two trees: a message reworded in one tree and the
     * document, or in the document alone, fails here. The letters a
     * table writes for a figure, V or N or B or i, and the figures a tool
     * builds a line from are outside the comparison, and this reads the
     * words around them.
     *
     * <p>The check that a figure reads the same is
     * {@code BinariesTest.theVersionsTheDocumentsReportAreTheOnesWritten}:
     * 0.4.11 took the stub's descriptor to version 2 in BINARIES.md 4.2
     * and left 4.5 reading 1, which a reader of the kit found.
     */
    @Test
    void everyLineATableReportsReadsTheSameInBothTrees() throws IOException {
        String java = tree(Path.of("src/main/java/org/ymxr"), ".java");
        String go = tree(Path.of("go"), ".go");
        List<String> read = new ArrayList<>();
        for (Path at : List.of(Path.of("doc/BINARIES.md"), Path.of("doc/tools.md"))) {
            for (String said : reported(read(at))) {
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
                // the longest run of words between the figures: a name
                // the tool writes into a line, a tag's or a tool's,
                // is between two such runs and moves with the file
                String part = parts.stream().max(Comparator.comparingInt(String::length))
                        .orElseThrow();
                if (!java.contains(part)) {
                    // a line of the shared tool or of a script, which
                    // is outside these two trees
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

    /** The lines the tables of a document report: the last cell of a row,
     *  each code span in it of three words or more that opens in lower
     *  case. */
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

    /** Every source of a tree, read as one text. */
    private static String tree(Path at, String ending) throws IOException {
        StringBuilder out = new StringBuilder();
        try (Stream<Path> found = Files.walk(at)) {
            for (Path one : found.filter(p -> p.toString().endsWith(ending)).toList()) {
                out.append(Files.readString(one)).append('\n');
            }
        }
        // a line a tool builds from two strings reads as one here
        return out.toString().replaceAll("\"\\s*\\+\\s*\"", "")
                .replaceAll("\"\\s*\\+\\n?\\s*\"", "");
    }

    @Test
    void everyCitationLandsOnAClause() throws IOException {
        List<String> wrong = new ArrayList<>();
        for (Path at : List.of(SPEC, REQ, Path.of("doc/BINARIES.md"), TERM)) {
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

    /** A list of figures in prose, `60, 120 and 240`, as numbers. */
    private static List<Long> figures(String list) {
        return Stream.of(list.split(",\\s+|\\s+and\\s+")).map(ConsistencyTest::number).toList();
    }

    /** The rings of a table of that many columns at the default unit, as
     *  numbers. */
    private static List<Long> rings(int columns) {
        return java.util.Arrays.stream(Tune.ringsOf(columns, YmToYmxr.UNIT)).asLongStream()
                .boxed().toList();
    }

    @Test
    void theRingsAndTheReachInProseAreTheWriters() throws IOException {
        String figure = "\\d{1,3}(?:,\\d{3})*";
        String list = "(" + figure + "(?:, " + figure + ")* and " + figure + ")";
        Matcher tools = wrapped("each ring the player reaches of " + list + " bytes, or of "
                + list + " for a table of (\\d+) columns").matcher(read(TOOLS));
        assertTrue(tools.find(), "tools.md 4.2 lists no rings");
        assertEquals(rings(Columns.C), figures(tools.group(1)), "tools.md 4.2, thirty columns");
        assertEquals(rings(Columns.MAPPED), figures(tools.group(2)),
                "tools.md 4.2, thirty-four columns");
        assertEquals(Columns.MAPPED, Integer.parseInt(tools.group(3)));
        Matcher spec = wrapped("through each of " + list + " bytes the player reaches, and of "
                + list + " for a table of (\\d+) columns").matcher(read(SPEC));
        assertTrue(spec.find(), "SPEC.md 3.3.3 lists no rings");
        assertEquals(rings(Columns.C), figures(spec.group(1)), "SPEC.md 3.3.3, thirty columns");
        assertEquals(rings(Columns.MAPPED), figures(spec.group(2)),
                "SPEC.md 3.3.3, thirty-four columns");
        assertEquals(Columns.MAPPED, Integer.parseInt(spec.group(3)));
        // the period of an odd column count at unit 2, version 15's
        Matcher period = wrapped("at unit (\\d+), P is C for (\\d+), (\\d+) or (\\d+)"
                + " columns, and (\\d+), (\\d+) or (\\d+) for the (\\d+), (\\d+) or (\\d+)"
                + " columns of version 15").matcher(read(TOOLS));
        assertTrue(period.find(), "tools.md 4.4 names no period");
        int unit = Integer.parseInt(period.group(1));
        assertEquals(YmToYmxr.UNIT, unit, "tools.md 4.4, the unit of the periods");
        for (int i = 2; i <= 4; i++) {
            int columns = Integer.parseInt(period.group(i));
            assertEquals(columns, Tune.period(columns, unit), "tools.md 4.4, " + columns);
        }
        for (int i = 5; i <= 7; i++) {
            int columns = Integer.parseInt(period.group(i + 3));
            assertEquals(Tune.period(columns, unit), Integer.parseInt(period.group(i)),
                    "tools.md 4.4, " + columns + " columns");
        }
        Matcher odd = wrapped("one of version 15, P (\\d+), (\\d+) or (\\d+) for its"
                + " (\\d+), (\\d+) or (\\d+) columns").matcher(read(SPEC));
        assertTrue(odd.find(), "SPEC.md 3.3.3 names no period of version 15");
        for (int i = 1; i <= 3; i++) {
            int columns = Integer.parseInt(odd.group(i + 3));
            assertEquals(Tune.period(columns, YmToYmxr.UNIT), Integer.parseInt(odd.group(i)),
                    "SPEC.md 3.3.3, " + columns + " columns");
        }
        Matcher reach = wrapped("(" + figure + ") at (\\d+) live columns, the most a tune of"
                + " version 9 has, (" + figure + ") at (\\d+) in version 10").matcher(read(TOOLS));
        assertTrue(reach.find(), "tools.md 4.2 names no reach");
        assertEquals(Tune.reach(Columns.C), number(reach.group(1)), "the reach at thirty");
        assertEquals(Columns.C, Integer.parseInt(reach.group(2)));
        assertEquals(Tune.reach(Columns.MAPPED), number(reach.group(3)),
                "the reach at thirty-four");
        assertEquals(Columns.MAPPED, Integer.parseInt(reach.group(4)));
    }

    /** The rule of tools.md's -hatari row for the stamps Hatari writes late
     *  on line 310 is the rig's: the line, the cycle the late stamps begin
     *  at, the cycle they end at and how late they are. */
    @Test
    void theLateStampsOfLine310AreTheRigs() throws IOException {
        String rig = read(RIG);
        int[] late = new int[4];
        String[] named = {"LATE_LINE", "LATE_FROM", "LATE_TO", "LATE_BY"};
        for (int i = 0; i < 4; i++) {
            Matcher one = Pattern.compile("^" + named[i] + " = (\\d+)$", Pattern.MULTILINE)
                    .matcher(rig);
            assertTrue(one.find(), "the rig has no " + named[i]);
            late[i] = Integer.parseInt(one.group(1));
        }
        String tools = read(TOOLS);
        Matcher gap = wrapped("a gap from a write stamped at cycles (\\d+) to (\\d+) of line"
                + " (\\d+) to one stamped at cycle (\\d+) or later").matcher(tools);
        assertTrue(gap.find(), "tools.md's -hatari row has no gap across line 310");
        assertEquals(late[1], Integer.parseInt(gap.group(1)), "the first cycle");
        assertEquals(late[2] + late[3] - 1, Integer.parseInt(gap.group(2)), "the last cycle");
        assertEquals(late[0], Integer.parseInt(gap.group(3)), "the line");
        assertEquals(late[2], Integer.parseInt(gap.group(4)), "the end-of-line interrupt");
        Matcher why = wrapped("restarts the video counter through an interrupt at cycle (\\d+)"
                + " of that line, and where the interrupt comes during an MFP access, each stamp"
                + " up to the end-of-line interrupt at cycle (\\d+) is late by the cycles the"
                + " access had run, (\\d+) for an end of interrupt").matcher(tools);
        assertTrue(why.find(), "tools.md's -hatari row has no reason for line 310");
        assertEquals(late[1], Integer.parseInt(why.group(1)), "the restart");
        assertEquals(late[2], Integer.parseInt(why.group(2)), "the end-of-line interrupt");
        assertEquals(late[3], Integer.parseInt(why.group(3)), "the cycles late");
    }
}
