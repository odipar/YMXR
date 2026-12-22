package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The two trees against each other, byte for byte.
 *
 * <p>One input has one output. Java and Go read the same dumps, write the
 * same tune files, bind them the same way and put the same bytes behind
 * the core and the stub, so a caller who runs either has the same file at
 * every step.
 *
 * <p>The tools are run as a caller runs them: the input on standard input,
 * the output on standard output. Standard output and the exit are
 * compared. A report is prose, and the progress lines a long run prints
 * are spaced by the clock, so a report is compared with those lines
 * dropped.
 *
 * <p>Skipped where Go is not installed, or where the Java tools have not
 * been built; the case of the YMXS kit where the YMXS checkout is absent.
 */
final class ParityTest {

    /** The folder of every file the tests here write, which JUnit removes
     *  after the last of them. */
    private static Path scratch;

    /** Where the Go tools are built, once for every test here. */
    private static @Nullable Path built;

    @BeforeAll
    static void buildTheGoTree(@TempDir Path folder) throws IOException, InterruptedException {
        scratch = folder;
        Assumptions.assumeTrue(onThePath("go"), "no go on the path");
        Assumptions.assumeTrue(Files.exists(Path.of("target/classes/org/ymxr/Tune.class")),
                "the Java tools are not built");
        Path into = Files.createTempDirectory(scratch, "ymxr-go");
        Process ran = new ProcessBuilder("go", "build", "-o", into + "/", "./cmd/...")
                .directory(Path.of("go").toFile())
                .redirectErrorStream(true)
                .start();
        String said = new String(ran.getInputStream().readAllBytes());
        assertEquals(0, ran.waitFor(), "the Go tree builds: " + said);
        built = into;
    }

    private static boolean onThePath(String tool) {
        try {
            return new ProcessBuilder(tool, "version").redirectErrorStream(true)
                    .start().waitFor() == 0;
        } catch (IOException | InterruptedException no) {
            return false;
        }
    }

    /** What one run came to. */
    private record Ran(int exit, byte[] out, String said) {
    }

    /** {@code tool} run on {@code in}, out of the tree {@code where} names. */
    private static Ran ran(Path where, String tool, byte[] in, String... flags)
            throws IOException, InterruptedException {
        Path input = Files.createTempFile(scratch, "in", ".bin");
        Files.write(input, in);
        List<String> command = new ArrayList<>(List.of(where.resolve(tool).toString()));
        command.addAll(List.of(flags));
        Process ran = new ProcessBuilder(command).redirectInput(input.toFile()).start();
        byte[] out = ran.getInputStream().readAllBytes();
        String said = new String(ran.getErrorStream().readAllBytes());
        return new Ran(ran.waitFor(), out, said);
    }

    /** A progress line, which the clock spaces: the two labels a tool
     *  reports progress under, the count, and the percentage. Matched by
     *  the whole line, so a report's line is never read as one. */
    private static final Pattern PROGRESS = Pattern.compile(
            "^ {2}(packing the columns|read) \\d+ of \\d+ \\(\\d+%\\)$");

    /** A report with the lines the clock spaces dropped, which two trees
     *  reach at different rows. */
    private static String steady(String said) {
        return said.lines().filter(one -> !PROGRESS.matcher(one).matches())
                .reduce("", (a, b) -> a + b + "\n");
    }

    /** The same call in both trees, which must come to the same bytes. */
    private static byte[] both(String tool, byte[] in, String... flags) throws Exception {
        return same(tool, in, flags).out();
    }

    /** The same call in both trees, and the run of the Java tree. */
    private static Ran same(String tool, byte[] in, String... flags) throws Exception {
        Ran java = ran(Path.of("bin"), tool, in, flags);
        Ran go = ran(built(), tool, in, flags);
        assertEquals(java.exit(), go.exit(), tool + " exits the same: " + java.said()
                + " | " + go.said());
        assertArrayEquals(java.out(), go.out(), tool + " writes the same bytes");
        assertEquals(steady(java.said()), steady(go.said()), tool + " reports the same");
        return java;
    }

    private static Path built() {
        Path where = built;
        if (where == null) {
            throw new IllegalStateException("the Go tools are not built");
        }
        return where;
    }

    private static List<Path> dumps() throws IOException {
        try (Stream<Path> at = Files.list(Path.of("ym/test"))) {
            return at.filter(one -> one.toString().endsWith(".ym")).sorted().toList();
        }
    }

    @Test
    void everyDumpConvertsTheSameInBothTrees() throws Exception {
        for (Path dump : dumps()) {
            byte[] bytes = Files.readAllBytes(dump);
            byte[] structure = both("ym-to-ymxs", bytes, "-silent");
            assertTrue(structure.length > 0, dump + " converts");
            byte[] tune = both("ym-to-ymxr", bytes, "-silent");
            assertArrayEquals(tune, both("ymxs-to-ymxr", structure, "-silent"),
                    dump + ": the one call and the two stages write one file");
        }
    }

    /** Every dump packed as DTX4 in both trees, the one call and the two
     *  stages one file; one with its report, a cap, -copies ignored and
     *  -cap ignored under -dtx3; and the variant's wrong calls (tools.md
     *  3.2, 4.9). */
    @Test
    void aDtx4TableIsTheSameInBothTrees() throws Exception {
        for (Path dump : dumps()) {
            byte[] bytes = Files.readAllBytes(dump);
            byte[] structure = both("ym-to-ymxs", bytes, "-silent");
            byte[] tune = both("ym-to-ymxr", bytes, "-dtx4", "-silent");
            assertArrayEquals(tune, both("ymxs-to-ymxr", structure, "-dtx4", "-silent"),
                    dump + ": the one call and the two stages write one DTX4 file");
        }
        byte[] dump = Files.readAllBytes(Path.of("ym/test/Turrican - world 4-3.ym"));
        both("ym-to-ymxr", dump, "-dtx4", "-cap20", "-copies");
        both("ym-to-ymxr", dump, "-cap20");
        for (String wrong : List.of("-dtx7", "-dtx4x", "-capx", "-cap70000")) {
            assertEquals(2, same("ym-to-ymxr", dump, "-dtx4", wrong).exit(), wrong);
        }
    }

    /** Every dump packed as DTX5 in both trees, the one call and the two
     *  stages one file; one with its report, a cap and -copies ignored,
     *  and its SNDH file; and the variant's wrong calls (tools.md 3.2,
     *  4.9). */
    @Test
    void aDtx5TableIsTheSameInBothTrees() throws Exception {
        for (Path dump : dumps()) {
            byte[] bytes = Files.readAllBytes(dump);
            byte[] structure = both("ym-to-ymxs", bytes, "-silent");
            byte[] tune = both("ym-to-ymxr", bytes, "-dtx5", "-silent");
            assertArrayEquals(tune, both("ymxs-to-ymxr", structure, "-dtx5", "-silent"),
                    dump + ": the one call and the two stages write one DTX5 file");
        }
        byte[] dump = Files.readAllBytes(Path.of("ym/test/Turrican - world 4-3.ym"));
        byte[] tune = both("ym-to-ymxr", dump, "-dtx5", "-cap20", "-copies");
        assertEquals(org.dtx.Dtx.DTX5, TuneFile.read(tune).packed()[3], "the table is DTX5");
        both("ymxr-sndh", tune, "-silent");
        for (String wrong : List.of("-dtx7", "-dtx5x")) {
            assertEquals(2, same("ym-to-ymxr", dump, "-dtx5", wrong).exit(), wrong);
        }
    }

    /** Every dump packed as DTX6 in both trees, the one call and the two
     *  stages one file; one with its report, a ring, a cap and -copies
     *  ignored, and its SNDH file; a tune of 34 columns, which has a period
     *  of 128 at a multiple of 2 and none at 4; and the variant's wrong
     *  calls (tools.md 3.2, 4.9, 4.10). */
    @Test
    void aDtx6TableIsTheSameInBothTrees() throws Exception {
        for (Path dump : dumps()) {
            byte[] bytes = Files.readAllBytes(dump);
            byte[] structure = both("ym-to-ymxs", bytes, "-silent");
            byte[] tune = both("ym-to-ymxr", bytes, "-dtx6", "-silent");
            assertArrayEquals(tune, both("ymxs-to-ymxr", structure, "-dtx6", "-silent"),
                    dump + ": the one call and the two stages write one DTX6 file");
        }
        byte[] dump = Files.readAllBytes(Path.of("ym/test/Turrican - world 4-3.ym"));
        byte[] tune = both("ym-to-ymxr", dump, "-dtx6");
        assertEquals(org.dtx.Dtx.DTX6, TuneFile.read(tune).packed()[3], "the table is DTX6");
        assertArrayEquals(tune, both("ym-to-ymxr", dump, "-dtx6", "-m960", "-cap20", "-copies"),
                "-m, -cap and -copies are ignored under -dtx6");
        both("ymxr-sndh", tune, "-silent");
        byte[] mapped = json(ConformanceTest.mapped());
        assertEquals(34, TuneFile.read(both("ymxs-to-ymxr", mapped, "-dtx6", "-period2"))
                .table().columns(), "a tune of 34 columns");
        assertEquals(1, same("ymxs-to-ymxr", mapped, "-dtx6", "-period4").exit(),
                "a period of 136 rows or more does not divide 256");
        for (String wrong : List.of("-dtx7", "-dtx6x")) {
            assertEquals(2, same("ym-to-ymxr", dump, "-dtx6", wrong).exit(), wrong);
        }
    }

    /** A dump packed at each period multiple in both trees, with its
     *  report, under each variant; the one call and the two stages one
     *  file; and the multiple's wrong calls (tools.md 3.2, 4.10). */
    @Test
    void aPeriodMultipleIsTheSameInBothTrees() throws Exception {
        byte[] dump = Files.readAllBytes(Path.of("ym/test/Turrican - world 4-3.ym"));
        byte[] structure = both("ym-to-ymxs", dump, "-silent");
        for (String variant : List.of("-dtx3", "-dtx4", "-dtx5", "-dtx6")) {
            for (String multiple : List.of("-period2", "-period4")) {
                byte[] tune = both("ym-to-ymxr", dump, variant, multiple);
                assertArrayEquals(tune, both("ymxs-to-ymxr", structure, variant, multiple,
                        "-silent"), variant + " " + multiple
                        + ": the one call and the two stages write one file");
            }
        }
        byte[] tune = both("ym-to-ymxr", dump, "-period2", "-silent");
        assertEquals(2, same("ymxr-sndh", tune, "-period2").exit(),
                "a tune file is packed already");
        for (String wrong : List.of("-period", "-periodx", "-period3", "-period8")) {
            assertEquals(2, same("ym-to-ymxr", dump, wrong).exit(), wrong);
            assertEquals(2, same("ymxs-to-ymxr", structure, wrong).exit(), wrong);
        }
    }

    /** The starts outside rule 3(a) that the writer sets the place's reset
     *  on (SPEC.md 6), the one only the wrap makes a breach among them: one
     *  file and one report, the check's warnings in it. */
    @Test
    void aStartOutsideRule3aConvertsTheSameInBothTrees() throws Exception {
        byte[] structure = org.ymxs.Text.write(Version12.multi(YmxsTest.outsideRule3a()))
                .getBytes(StandardCharsets.UTF_8);
        assertTrue(both("ymxs-to-ymxr", structure).length > 0, "the structure converts");
    }

    /** A deferred start (SPEC.md 4.8): one tune file in both trees, and one
     *  record of it, bit 3 of the control column as `deferred`. */
    @Test
    void aDeferredStartConvertsTheSameInBothTrees() throws Exception {
        byte[] structure = org.ymxs.Text.write(Version12.multi(YmxsTest.deferred()))
                .getBytes(StandardCharsets.UTF_8);
        byte[] tune = both("ymxs-to-ymxr", structure, "-silent");
        String record = new String(both("ymxr-trace", tune), StandardCharsets.UTF_8);
        assertTrue(record.contains("\"deferred\":true"), record);
        // the core with the deferred start in, and the report that names it
        byte[] sndh = both("ymxr-sndh", tune, "-tDeferred");
        assertEquals(Sndh.CORE_PCREL | Sndh.CORE_DEFER, Tune.getWord(sndh,
                Sndh.even(Tune.getWord(sndh, 2) + 2) + Sndh.CORE_FLAGS_AT));
        both("ymxr-sndh", tune, "-raster", "-lean", "-abs");
        both("ymxr-prg", sndh, "-silent");
    }

    /** Sources of two and of three values a row: one tune file, SNDH file
     *  and program in both trees. */
    @Test
    void aSourceOfSeveralValuesARowConvertsTheSameInBothTrees() throws Exception {
        byte[] structure = org.ymxs.Text.write(Version12.multi(YmxsTest.several()))
                .getBytes(StandardCharsets.UTF_8);
        byte[] tune = both("ymxs-to-ymxr", structure, "-silent");
        assertTrue(tune.length > 0, "the structure converts");
        both("ymxr-trace", tune);
        both("ymxs-to-sndh", structure, "-silent");
        both("ymxs-to-prg", structure, "-silent");
    }

    /** {@code tune} as JSON, the input of the tools that read a structure. */
    private static byte[] json(Version12.Tune tune) {
        return org.ymxs.Text.write(Version12.multi(tune)).getBytes(StandardCharsets.UTF_8);
    }

    /**
     * Java/Go parity for mapping conversion: fades, identity
     * restoration, padding, counted byte keys and identity-only
     * effects. Compare file, record, check and report; lookup use
     * requires version 10, otherwise version 9.
     */
    @Test
    void aMappedTuneConvertsTheSameInBothTrees() throws Exception {
        java.util.Map<Version12.Tune, Integer> tunes = new java.util.LinkedHashMap<>();
        tunes.put(YmxsTest.fade(), Tune.VERSION);
        tunes.put(YmxsTest.remapped(), Tune.UNMAPPED);
        tunes.put(YmxsTest.mappedAfterPadding(), Tune.VERSION);
        tunes.put(YmxsTest.sampled(), Tune.VERSION);
        tunes.put(YmxsTest.identityBeside(), Tune.VERSION);
        tunes.put(YmxsTest.outsideThrough(128, false), Tune.UNMAPPED);
        for (java.util.Map.Entry<Version12.Tune, Integer> one : tunes.entrySet()) {
            byte[] tune = both("ymxs-to-ymxr", json(one.getKey()));
            assertEquals((int) one.getValue(), Tune.getWord(tune, 4), "the version");
            both("ymxr-trace", tune);
            assertEquals("standard input: every start follows rule 3\n",
                    new String(both("ymxr-check", tune), StandardCharsets.UTF_8));
        }
        byte[] sampled = both("ymxs-to-ymxr", json(YmxsTest.sampled()), "-silent");
        assertTrue(TuneFile.read(sampled).counted().get(0), "the sample is counted");
        // The identity-only effect has a constant 0 mapping column in
        // both encoders.
        byte[] beside = both("ymxs-to-ymxr", json(YmxsTest.identityBeside()), "-silent");
        byte[] column = TuneFile.read(beside).table().column(Columns.MAPPING + 1);
        assertArrayEquals(new byte[column.length], column, "effect 1's mapping column");
    }

    /**
     * Both encoders reproduce the mapped conformance file and reference
     * record byte for byte. SNDH conversion selects deferred-start and
     * lookup support (BINARIES.md 2.1).
     */
    @Test
    void theKitsMappedTuneConvertsAndReadsTheSameInBothTrees() throws Exception {
        byte[] kit = Files.readAllBytes(ConformanceTest.TUNES.resolve("mapped.ymxr"));
        assertArrayEquals(kit, both("ymxs-to-ymxr", json(ConformanceTest.mapped()), "-silent"),
                "the kit's mapped.ymxr");
        assertEquals(Tune.VERSION, Tune.getWord(kit, 4), "the version of mapped.ymxr");
        byte[] record = both("ymxr-trace", kit, "-silent");
        String line = ConformanceTest.sha256(record) + "  " + record.length + "  mapped.jsonl\n";
        assertTrue(Files.readString(ConformanceTest.KIT.resolve("MANIFEST.txt")).contains(line),
                "the record of mapped.ymxr is the reference");
        for (byte[] sndh : List.of(both("ymxr-sndh", kit),
                both("ymxs-to-sndh", json(ConformanceTest.mapped())))) {
            assertEquals(Sndh.CORE_PCREL | Sndh.CORE_DEFER | Sndh.CORE_MAP, Tune.getWord(sndh,
                    Sndh.even(Tune.getWord(sndh, 2) + 2) + Sndh.CORE_FLAGS_AT));
        }
    }

    /**
     * The list of the pages a tune maps through, after the bound tune's
     * transformation block (BINARIES.md 1.1, SPEC.md 3.4.4): the kit's
     * mapped tune, the fade and a mapped tune with deferred starts bound
     * the same in both trees, the kit's eleven pages six of them on effect
     * 0, and its SNDH file with the page area after the core, the field
     * at 36 its offset and the subtune table past it (3.1).
     */
    @Test
    void theListOfPagesAndTheAreaAreTheSameInBothTrees() throws Exception {
        byte[] kit = Files.readAllBytes(ConformanceTest.TUNES.resolve("mapped.ymxr"));
        byte[] bound = both("ymxr-bind", kit, "-silent");
        int block = Tune.getLong(bound, Bound.TRANSFORMATIONS_AT);
        int pages = Bound.pages(bound, block);
        assertEquals(11, pages, "the kit's pages");
        byte[] list = Pages.of(TuneFile.read(kit));
        int first = 0;
        for (int k = 0; k < pages; k++) {
            first += list[Pages.TAG.length + 1 + 3 * k] == 0 ? 1 : 0;
        }
        assertEquals(6, first, "the kit's pages on effect 0");
        for (byte[] tune : List.of(both("ymxs-to-ymxr", json(YmxsTest.fade()), "-silent"),
                BuiltTunes.mapped().file())) {
            both("ymxr-bind", tune, "-silent");
        }
        byte[] sndh = both("ymxr-sndh", kit, "-silent", "-carried");
        int core = Sndh.even(Tune.getWord(sndh, 2) + 2);
        byte[] carried = Binaries.core(false, false, true, true, true);
        int length = carried.length;
        int area = Sndh.area(carried, Bound.of(List.of(kit)));
        assertEquals(Sndh.even(length), Tune.getLong(sndh, core + Sndh.CORE_PAGES_AT),
                "the page area right after the core");
        // a table of 11 bytes, the transformations, for each of the 4
        // pairs of an effect and a form, and 256 bytes a page
        assertEquals(4 * 11 + 256 * pages + Sndh.PAGE_SPAN, area, "the kit's page area");
        assertEquals(Sndh.even(Sndh.even(length) + area),
                Tune.getLong(sndh, core + Sndh.CORE_TABLE_AT), "the subtune table past it");
    }

    /**
     * A rate at the repeat row that the last row leaves otherwise (SPEC.md
     * rule 4(e)): the retune at the repeat row at count 100 with the last
     * row at 90, then the same with the select, a timer the last row stops,
     * a start pending across the wrap, a deferred start on the last row,
     * and rates that agree across it. One tune file and one record in both
     * trees; in the record of the first, the frame that reads the repeat
     * row a second time records count 100.
     */
    @Test
    void aRateAtTheRepeatRowConvertsTheSameInBothTrees() throws Exception {
        byte[] tune = both("ymxs-to-ymxr", json(YmxsTest.repeatCount()), "-silent");
        String[] record = new String(both("ymxr-trace", tune), StandardCharsets.US_ASCII)
                .split("\n");
        // padded to unit 2: an unset row before row 1, so the repeat row
        // is row 2 of four, read again at frame 4, line 5 of the record
        assertEquals(7, record.length, String.join("\n", record));
        assertTrue(record[5].contains("\"select\":1,\"count\":100,"), record[5]);
        for (Version12.Tune one : List.of(YmxsTest.repeatSelect(),
                YmxsTest.repeatCounting(), YmxsTest.repeatPending(),
                YmxsTest.repeatDeferred(), YmxsTest.repeatAgrees())) {
            both("ymxr-trace", both("ymxs-to-ymxr", json(one)));
        }
    }

    /**
     * Compare Java/Go output for the fade through binding, layout,
     * multi, SNDH and PRG tools, including reports. A mixed fade/dump
     * set has separate thirty- and thirty-four-column images and
     * requires lookup support (BINARIES.md 1.4, 2.1).
     */
    @Test
    void theFadeBindsTheSameInBothTrees() throws Exception {
        byte[] structure = json(YmxsTest.fade());
        byte[] tune = both("ymxs-to-ymxr", structure, "-silent");
        Ran bind = same("ymxr-bind", tune);
        byte[] bound = bind.out();
        assertEquals(Tune.VERSION, Tune.getWord(bound, 4), "the bound tune's version");
        int block = Tune.getLong(bound, Bound.TRANSFORMATIONS_AT);
        assertTrue(steady(bind.said()).contains("  the transformations    at " + block + ", "
                + Tune.getWord(bound, block) + " of "
                + Report.count(bound.length - block, "byte", "bytes") + "\n"), bind.said());
        assertEquals(block, Tune.getLong(bound, Bound.IMAGE_AT) + imageBytes(bind.said()),
                "the image ends at the transformation block");
        String record = new String(both("ymxr-layout", bound), StandardCharsets.US_ASCII);
        assertTrue(record.contains(",\"transformations\":" + block + "}\n")
                && record.contains("{\"part\":\"transformations\",\"at\":" + block + ","),
                record);
        byte[] dump = both("ym-to-ymxr", Files.readAllBytes(dumps().get(0)), "-silent");
        byte[] multi = multiOf(List.of(tune, dump));
        assertEquals(Tune.VERSION, Tune.getWord(multi, 4), "a set with the fade");
        both("ymxr-layout", multi);
        for (byte[] in : List.of(tune, multi)) {
            Ran made = same("ymxr-sndh", in);
            assertEquals(0, made.exit(), made.said());
            byte[] sndh = made.out();
            // the tables of the set have two periods (BINARIES.md 3.5)
            assertEquals(Sndh.CORE_PCREL | Sndh.CORE_MAP | (in == multi ? Front.FLAG : 0),
                    Tune.getWord(sndh, Sndh.even(Tune.getWord(sndh, 2) + 2)
                            + Sndh.CORE_FLAGS_AT));
            String said = steady(made.said());
            assertTrue(said.contains("; the lookup in: a subtune maps a value, cuts a source or"
                            + " copies from frame\n")
                    && said.contains("the images: 1 image of "), said);
            assertEquals(in == multi, said.contains("the front: 250 bytes, which writes the"
                    + " period of the subtune into its reader at init\n"), said);
            both("ymxr-prg", sndh);
            String layout = new String(both("ymxr-layout", sndh), StandardCharsets.US_ASCII);
            assertTrue(layout.contains("\"version\":10,") && layout.contains("\"binds\":11,"),
                    layout);
        }
        for (String tool : List.of("ymxs-to-sndh", "ymxs-to-prg")) {
            Ran ran = same(tool, structure);
            assertEquals(0, ran.exit(), ran.said());
        }
    }

    /**
     * Both tools measure source reach from descriptor field 26. The
     * shorter mapped source fits program-counter reads; the longer
     * requires absolute reads, and explicit -pcrel reports the same
     * error (BINARIES.md 2.1).
     */
    @Test
    void aMappedFileIsMeasuredFromTheFirstHandlerInBothTrees() throws Exception {
        byte[] within = both("ymxr-sndh", BinariesTest.longMapped(20000), "-carried", "-silent");
        assertEquals(Sndh.CORE_PCREL | Sndh.CORE_MAP, Tune.getWord(within,
                Sndh.even(Tune.getWord(within, 2) + 2) + Sndh.CORE_FLAGS_AT));
        byte[] far = BinariesTest.longMapped(30000);
        Ran chosen = same("ymxr-sndh", far, "-carried");
        assertTrue(steady(chosen.said()).contains("ticks that read a row through an absolute"
                + " address: the tunes end past the 32767 bytes a displacement reaches; the"
                + " lookup in: a subtune maps a value, cuts a source or copies from frame\n"),
                chosen.said());
        assertEquals(Sndh.CORE_MAP, Tune.getWord(chosen.out(),
                Sndh.even(Tune.getWord(chosen.out(), 2) + 2) + Sndh.CORE_FLAGS_AT));
        Ran asked = same("ymxr-sndh", far, "-carried", "-pcrel", "-silent");
        assertEquals(1, asked.exit(), asked.said());
        assertTrue(asked.said().matches("ymxr-sndh: the tunes end \\d+ bytes past the core's"
                + " first handler, at \\d+, and a tick that reads a row through the program"
                + " counter reaches 32767\n"), asked.said());
    }

    @Test
    void sharedSourcesAreCountedOnceForReachInBothTrees() throws Exception {
        byte[] first = BinariesTest.longMapped(20000);
        byte[] second = first.clone();
        Tune.putWord(second, Tune.FRAME_RATE_AT, 60);
        int entry = Tune.indexAt(Tune.VERSION);
        Tune.putLong(second, entry, Tune.getLong(first, entry) ^ Tune.COUNTED);
        byte[] multi = multiOf(List.of(first, second, first));
        byte[] sndh = both("ymxr-sndh", multi, "-carried");
        int core = Sndh.coreAt(sndh, Sndh.even(Tune.getWord(sndh, 2) + 2));
        assertEquals(Sndh.CORE_PCREL | Sndh.CORE_MAP,
                Tune.getWord(sndh, core + Sndh.CORE_FLAGS_AT));
        assertArrayEquals(sndh, both("ymxr-sndh", multi, "-carried", "-pcrel", "-silent"));
        int table = core + Tune.getLong(sndh, core + Sndh.CORE_TABLE_AT);
        int a = core + Tune.getLong(sndh, table + 2);
        int b = core + Tune.getLong(sndh, table + 6);
        int c = core + Tune.getLong(sndh, table + 10);
        int index = Bound.indexAt(Tune.VERSION);
        int aEntry = Tune.getLong(sndh, a + index);
        int bEntry = Tune.getLong(sndh, b + index);
        assertEquals(Tune.COUNTED, (aEntry ^ bEntry) & Tune.COUNTED);
        int source = a + (aEntry & ~Tune.COUNTED);
        assertEquals(source, b + (bEntry & ~Tune.COUNTED));
        assertEquals(source, c + (Tune.getLong(sndh, c + index) & ~Tune.COUNTED));
        int transformations = a + Tune.getLong(sndh, a + Bound.TRANSFORMATIONS_AT);
        assertEquals(transformations, c + Tune.getLong(sndh, c + Bound.TRANSFORMATIONS_AT));
        assertTrue(transformations != b + Tune.getLong(sndh, b + Bound.TRANSFORMATIONS_AT),
                "the counted source uses a different page list");
        assertTrue(new String(both("ymxr-layout", sndh), StandardCharsets.US_ASCII)
                .contains("{\"part\":\"sourcepool\",\"at\":" + source + ","));
        both("ymxr-prg", sndh);

        byte[] large = BinariesTest.longMapped(48000);
        byte[] sharedLarge = multiOf(List.of(large, large));
        for (byte[] input : List.of(large, sharedLarge)) {
            byte[] chosen = both("ymxr-sndh", input, "-carried", "-silent");
            int start = Sndh.even(Tune.getWord(chosen, 2) + 2);
            assertEquals(Sndh.CORE_MAP, Tune.getWord(chosen, start + Sndh.CORE_FLAGS_AT));
            Ran strict = same("ymxr-sndh", input, "-carried", "-pcrel", "-silent");
            assertEquals(1, strict.exit());
            assertTrue(strict.said().contains("reaches 32767"), strict.said());
        }
    }

    /**
     * A set past the reach of the ticks has a room within it (BINARIES.md
     * 3.5). The subtunes of the most bytes stay in the reach, and init
     * copies the others into the room, which has the bytes of the largest
     * of them. With absolute reads the set has neither room nor front.
     */
    @Test
    void aSetPastTheReachHasARoomInBothTrees() throws Exception {
        int[] rows = {5000, 12000, 7000, 9000};
        List<byte[]> files = new ArrayList<>();
        for (int one : rows) {
            files.add(BinariesTest.longMapped(one));
        }
        byte[] multi = multiOf(files);
        byte[] sndh = both("ymxr-sndh", multi);
        assertArrayEquals(sndh, both("ymxr-sndh", multi, "-pcrel", "-silent"));
        int core = Sndh.coreAt(sndh, Sndh.even(Tune.getWord(sndh, 2) + 2));
        assertEquals(Sndh.CORE_PCREL | Sndh.CORE_MAP | Front.FLAG,
                Tune.getWord(sndh, core + Sndh.CORE_FLAGS_AT));
        int table = core + Tune.getLong(sndh, core + Sndh.CORE_TABLE_AT);
        int room = Front.room(sndh, core);
        Bound.Set set = Bound.of(files);
        int copied = 0;
        int stays = Integer.MAX_VALUE;
        for (int i = 0; i < rows.length; i++) {
            int tune = core + Tune.getLong(sndh, table + 2 + 4 * i);
            int bytes = Tune.align(set.tuneBytes(i));
            if (Front.copied(sndh, core, i)) {
                assertEquals(bytes / 4, Tune.getWord(sndh, tune - 2));
                copied = Math.max(copied, bytes);
            } else {
                stays = Math.min(stays, bytes);
                assertTrue(tune + bytes - Front.core(sndh, core) - Tune.getWord(sndh,
                        Front.core(sndh, core) + Sndh.CORE_HANDLERS_AT) <= Sndh.PCREL_REACH);
            }
        }
        assertEquals(copied, table - room, "the room has the bytes of the largest copied");
        assertTrue(copied > 0 && copied <= stays, "the larger subtunes stay in the reach");
        String record = new String(both("ymxr-layout", sndh), StandardCharsets.US_ASCII);
        assertTrue(record.contains("{\"part\":\"room\",\"at\":" + room + ",\"bytes\":" + copied
                + "}"), record);
        both("ymxr-prg", sndh);
        byte[] absolute = both("ymxr-sndh", multi, "-abs", "-silent");
        int alone = Sndh.coreAt(absolute, Sndh.even(Tune.getWord(absolute, 2) + 2));
        assertEquals(Sndh.CORE_MAP, Tune.getWord(absolute, alone + Sndh.CORE_FLAGS_AT));
    }

    /**
     * A set of tune files whose tables are two variants has a reader of
     * each, and the front writes the period of the subtune into the one it
     * uses (BINARIES.md 3.5).
     */
    @Test
    void aSetOfTwoVariantsHasAReaderOfEachInBothTrees() throws Exception {
        List<String> files = new ArrayList<>();
        byte[] dump = Files.readAllBytes(Path.of("ym/test/Turrican - world 4-3.ym"));
        for (String variant : List.of("-dtx4", "-dtx6")) {
            for (byte[] tune : List.of(both("ym-to-ymxr", dump, variant, "-silent"),
                    both("ymxs-to-ymxr", json(ConformanceTest.mapped()), variant, "-silent"))) {
                files.add(Files.write(scratch.resolve("variant" + files.size() + ".ymxr"), tune)
                        .toString());
            }
        }
        byte[] sndh = both("ymxr-sndh", new byte[0], files.toArray(new String[0]));
        int core = Sndh.coreAt(sndh, Sndh.even(Tune.getWord(sndh, 2) + 2));
        int table = core + Tune.getLong(sndh, core + Sndh.CORE_TABLE_AT);
        assertTrue(Front.core(sndh, core) > core, "the set has a front");
        java.util.Set<Integer> readers = new java.util.TreeSet<>();
        for (int i = 0; i < files.size(); i++) {
            int tune = core + Tune.getLong(sndh, table + 2 + 4 * i);
            int reader = tune + Tune.getLong(sndh, tune + Bound.IMAGE_AT);
            readers.add(reader);
            assertEquals(i < 2 ? 4 : 6, sndh[reader + Bound.FORMAT_AT + 3], "the variant");
        }
        assertEquals(2, readers.size());
        both("ymxr-layout", sndh);
    }

    /**
     * Offsets inside the transformation index are accepted and copied
     * through the index end. Layout also reads a negative bound block
     * offset as signed. Compare Java and Go files and records (SPEC.md
     * 3.3.4; BINARIES.md 1.1, 1.2).
     */
    @Test
    void aBlockWhoseTransformationsOverlapItsIndexBindsTheSameInBothTrees()
            throws Exception {
        byte[] tune = both("ymxs-to-ymxr", json(YmxsTest.fade()), "-silent");
        int at = Tune.getLong(tune, Tune.TRANSFORMATIONS_AT);
        int index = 2 + 4 * Tune.getWord(tune, at);
        for (int i = 2; i < index; i += 4) {
            Tune.putLong(tune, at + i, 0);
        }
        Ran bind = same("ymxr-bind", tune);
        assertEquals(0, bind.exit(), bind.said());
        byte[] bound = bind.out();
        int block = Tune.getLong(bound, Bound.TRANSFORMATIONS_AT);
        assertArrayEquals(Arrays.copyOfRange(tune, at, at + index),
                Arrays.copyOfRange(bound, block, block + index), "the index in the block");
        Tune.putLong(bound, Bound.TRANSFORMATIONS_AT, -8);
        String record = new String(both("ymxr-layout", bound), StandardCharsets.US_ASCII);
        assertTrue(record.contains(",\"transformations\":-8}\n")
                && !record.contains("{\"part\":\"transformations\""), record);
    }

    /** The bytes of {@code the reader's image} in a report of ymxr-bind. */
    private static int imageBytes(String said) {
        Matcher row = Pattern.compile("(?m)^  the reader's image +at \\d+, (\\d+) bytes$")
                .matcher(said);
        assertTrue(row.find(), said);
        return Integer.parseInt(row.group(1));
    }

    /** ymxr-bind's report on two tunes with sources, four-timers and DBA
     *  2, the image from its offset to the bound tune's end and the
     *  sources from source 1 to the image, and ymxr-layout of the bound
     *  tune of the kit's counted tune, whose source 1 has bit 31 set in
     *  its index entry: the same in both trees. */
    @Test
    void theBindersReportAndTheCountedSourcesReadTheSameInBothTrees() throws Exception {
        byte[] fourTimers = Files.readAllBytes(Path.of("doc/conformance/tunes/four-timers.ymxr"));
        String said = steady(same("ymxr-bind", fourTimers).said());
        assertTrue(said.contains("  the reader's image     at 184, 2876 bytes\n")
                && said.contains("  the source tables      5 of 140 bytes\n"), said);
        byte[] dba = both("ym-to-ymxr", Files.readAllBytes(Path.of("ym/test/DBA 2.ym")),
                "-silent");
        for (byte[] tune : List.of(fourTimers, dba)) {
            Ran bind = same("ymxr-bind", tune);
            byte[] bound = bind.out();
            int image = Tune.getLong(bound, Bound.IMAGE_AT);
            assertEquals(bound.length - image, imageBytes(bind.said()), bind.said());
            int sources = TuneFile.read(tune).sources().size();
            assertTrue(sources > 0, "a tune with sources");
            assertTrue(steady(bind.said()).contains("  the source tables      " + sources
                    + " of " + Report.count(image - Tune.getLong(bound, Bound.INDEX_AT),
                            "byte", "bytes") + "\n"), bind.said());
        }
        byte[] counted = both("ymxr-bind",
                Files.readAllBytes(Path.of("doc/conformance/tunes/counted.ymxr")), "-silent");
        int first = Tune.getLong(counted, Bound.INDEX_AT);
        assertTrue(first < 0, "source 1 of counted.ymxr is counted");
        String record = new String(both("ymxr-layout", counted), StandardCharsets.US_ASCII);
        assertTrue(record.contains("{\"part\":\"source\",\"number\":1,\"at\":"
                + (first & ~Tune.COUNTED) + "}\n") && !record.contains("\"at\":-"), record);
    }

    /** The YMXS checkout whose conformance kit the case below reads, at
     *  the release pom.xml requires: YMXS_REPO, ../YMXS by default. */
    private static Path ymxsRepo() {
        String named = System.getenv("YMXS_REPO");
        return Path.of(named == null || named.isEmpty() ? "../YMXS" : named);
    }

    /**
     * Compare every YMXS conformance tune through both encoders: file
     * or error, exit status, record and check. YMXR rejects the
     * transformation fixture's lookups before the last setVoiceB value
     * (SPEC.md 6.5), and the sync fixture's start of a target of a sync
     * through a transformation, which rule 2(k) leaves to a later version
     * (8.10).
     */
    @Test
    void everyTuneOfTheYmxsKitConvertsTheSameInBothTrees() throws Exception {
        Path kit = ymxsRepo().resolve("doc/conformance/tunes");
        Assumptions.assumeTrue(Files.isDirectory(kit),
                "no YMXS kit at " + kit + ": YMXS_REPO names the checkout");
        List<Path> tunes;
        try (Stream<Path> at = Files.list(kit)) {
            tunes = at.filter(one -> one.toString().endsWith(".json")).sorted().toList();
        }
        assertTrue(!tunes.isEmpty(), "the kit has tunes");
        int written = 0;
        for (Path one : tunes) {
            Ran java = same("ymxs-to-ymxr", Files.readAllBytes(one), "-silent");
            if (java.exit() == 0) {
                both("ymxr-trace", java.out());
                both("ymxr-check", java.out());
                written++;
            }
        }
        assertTrue(written > 0, "a tune of the kit converts");
        Ran mapped = same("ymxs-to-ymxr", Files.readAllBytes(kit.resolve("transformations.json")),
                "-silent");
        assertEquals(1, mapped.exit(), mapped.said());
        assertTrue(mapped.said().endsWith("ymxs-to-ymxr: row 2: the mapping maps value 0 of"
                + " setVoiceB, and a mapping column maps its value 2 alone\n"), mapped.said());
        Ran synced = same("ymxs-to-ymxr", Files.readAllBytes(kit.resolve("sync.json")),
                "-silent");
        assertEquals(1, synced.exit(), synced.said());
        assertTrue(synced.said().endsWith("ymxs-to-ymxr: row 4: the mapping maps syncToneC"
                + " through a transformation, which this version leaves to a later one (SPEC.md"
                + " section 8)\n"), synced.said());
    }

    /**
     * Unsupported mappings report the original structure row, the same
     * line and exit 1 in both encoders (SPEC.md 6.5). A remap of version 12
     * on a timer no row starts reads as a row that leaves that timer as it
     * is (YMXS, json.md 6.8), so the tune of 127 such remaps and one on
     * Timer A maps through one transformation and converts the same in both.
     */
    @Test
    void aMappingThisFormatCannotEncodeIsTheSameErrorInBothTrees() throws Exception {
        assertWrong(YmxsTest.remappedThrough(128), "the tune maps through 128"
                + " transformations, and a mapping column numbers 127");
        Ran outside = same("ymxs-to-ymxr", org.ymxs.Text.write(
                Version12.multi(YmxsTest.outsideThrough(127, true)))
                .getBytes(StandardCharsets.UTF_8), "-silent");
        assertEquals(0, outside.exit(), outside.said());
        assertWrong(YmxsTest.chordRemapped(), "row 2: the mapping maps value 0 of setVoiceB,"
                + " and a mapping column maps its value 2 alone");
        assertWrong(YmxsTest.wrongAfterPadding(), "row 3: the mapping maps value 0 of"
                + " setNoiseA, and a mapping column maps its value 1 alone");
        assertWrong(YmxsTest.wideMixer(), "the source wide has the key 64 in row 1 on setR7,"
                + " and a key on setR7 is 0 to 63");
        for (boolean[] one : new boolean[][] {{true, true}, {false, true}, {true, false}}) {
            assertWrong(YmxsTest.mixerAndTone(one[0], one[1]), "the source gate runs on setR7"
                    + " and on setR0, and every row of a source on setR7 has bits 7 and 6 set"
                    + " (SPEC.md rule 2(f))");
        }
    }

    /**
     * Version 11 in both trees: the kit's two tunes under a cut converted
     * from their structures and read back, a recut outside the tune left
     * out, the files of version 11 written wrong, the check's lines of the
     * cut columns, the bound tune, the layout and the multi file of version
     * 11, more cuts than a cut column numbers, a cut and a counted source of
     * more rows than the counted handler counts, a source of two or three
     * columns of more than 65,534 rows, and the SNDH file of each, whose
     * core the link keeps by the walk of its rows (SPEC.md 1.11, 3.1.3,
     * 3.3.4, 3.5, 6.4, 6.5, section 8; BINARIES.md 0, 1; doc/LINKER.md).
     */
    @Test
    void aTuneUnderACutReadsTheSameInBothTrees() throws Exception {
        for (Version12.Tune tune : List.of(ConformanceTest.cut(), ConformanceTest.cuts(),
                YmxsTest.recut(org.ymxs.YMXS.Timer.D), YmxsTest.keptCuts())) {
            byte[] file = both("ymxs-to-ymxr", org.ymxs.Text.write(Version12.multi(tune))
                    .getBytes(StandardCharsets.UTF_8), "-silent");
            both("ymxr-trace", file);
            both("ymxr-check", file);
            both("ymxr-layout", both("ymxr-bind", file));
            both("ymxr-sndh", file, "-silent");
        }
        // the blocks the link keeps under a cut, by the walk of the rows
        both("ymxr-sndh", LinkTest.cutAlone(), "-silent");
        both("ymxr-sndh", LinkTest.recut(false), "-silent");
        both("ymxr-sndh", LinkTest.recut(true), "-silent");
        for (int columns = 1; columns <= 3; columns++) {
            both("ymxr-sndh", LinkTest.oneRow(columns), "-silent");
        }
        for (java.util.Map.Entry<String, byte[]> one : CutTest.wrong().entrySet()) {
            Ran java = same("ymxr-trace", one.getValue());
            assertEquals(1, java.exit(), java.said());
            assertTrue(java.said().contains("does not read: " + one.getKey() + "\n"),
                    java.said());
        }
        for (java.util.Map.Entry<List<String>, byte[]> one : CutTest.unchecked().entrySet()) {
            assertEquals("standard input:\n  " + String.join("\n  ", one.getKey()) + "\n",
                    new String(both("ymxr-check", one.getValue()), StandardCharsets.UTF_8));
        }
        byte[] cut = Files.readAllBytes(Path.of("doc/conformance/tunes/cut.ymxr"));
        byte[] multi = multiOf(List.of(cut, MappedTest.file()));
        assertEquals(Tune.CUT, Tune.getWord(multi, 4), "a set with a tune that cuts a source");
        both("ymxr-layout", multi);
        assertWrong(YmxsTest.manyCuts(), "the tune cuts through 128 cuts, and a cut column"
                + " numbers 127");
        assertWrong(YmxsTest.longCut(), "the tune cuts rows 0 to 65535, 65536 rows, and a cut"
                + " is 65535 rows at most");
        assertWrong(YmxsTest.longCounted(), "the source tall fills its byte and has 65536 rows,"
                + " and such a source is 65535 rows at most");
        List<Integer> columns = List.of(2, 2, 3);
        List<Version12.Tune> wide = YmxsTest.wide(Columns.MOST_WIDE_ROWS + 1);
        for (int k = 0; k < wide.size(); k++) {
            assertWrong(wide.get(k), "the source tall has " + columns.get(k) + " columns and"
                    + " 65535 rows, and such a source is 65534 rows at most");
        }
    }


    /**
     * Version 12 in both trees: a tune that copies from frame converted from
     * its structure and read back, its record and its check, the files of
     * version 12 written wrong, its bound tune and its SNDH file, and the
     * writer's lines of copy from frame through a transformation (SPEC.md
     * 3.1.7, 3.3.4, 3.3.5, rule 2(j), 8.9; BINARIES.md 1.2).
     */
    @Test
    void aTuneThatCopiesFromFrameReadsTheSameInBothTrees() throws Exception {
        byte[] file = both("ymxs-to-ymxr", org.ymxs.Text.write(Version12.multi(
                CopyTest.tune())).getBytes(StandardCharsets.UTF_8), "-silent");
        assertEquals(Tune.COPY, Tune.getWord(file, 4));
        both("ymxr-trace", file);
        both("ymxr-check", file);
        for (java.util.Map.Entry<String, byte[]> one : CopyTest.wrong().entrySet()) {
            Ran java = same("ymxr-trace", one.getValue());
            assertEquals(1, java.exit(), java.said());
            assertTrue(java.said().contains("does not read: " + one.getKey() + "\n"),
                    java.said());
        }
        both("ymxr-bind", file, "-silent");
        both("ymxr-sndh", file, "-silent");
        both("ymxr-sndh", file, "-silent", "-carried");
        byte[] mapped = both("ymxs-to-ymxr", org.ymxs.Text.write(Version12.multi(
                CopyTest.mapped())).getBytes(StandardCharsets.UTF_8), "-silent");
        both("ymxr-trace", mapped);
        both("ymxr-bind", mapped, "-silent");
        both("ymxr-sndh", mapped, "-silent");
    }

    /**
     * Version 15 in both trees: a tune of sync lengths converted from its
     * structure to the same bytes, read, checked, bound and written to an
     * SNDH file the same (SPEC.md 1.12.2, 3.3.5; BINARIES.md 1.2).
     */
    @Test
    void aTuneOfSyncLengthsReadsTheSameInBothTrees() throws Exception {
        byte[] file = both("ymxs-to-ymxr", org.ymxs.Text.write(Version12.multi(
                SyncTest.lengths())).getBytes(StandardCharsets.UTF_8), "-silent");
        assertEquals(Tune.LENGTH, Tune.getWord(file, 4));
        both("ymxr-trace", file);
        both("ymxr-check", file);
        both("ymxr-bind", file, "-silent");
        both("ymxr-sndh", file, "-silent");
    }

    /**
     * Version 13 in both trees: a tune that syncs a voice converted from its
     * structure and read back, its record and its check, the files of
     * version 13 written wrong, its bound tune and its SNDH file, and a tune
     * that syncs at its frame alone (SPEC.md 1.12, 3.3.4, 3.3.5; BINARIES.md
     * 1.2).
     */
    @Test
    void aTuneThatSyncsReadsTheSameInBothTrees() throws Exception {
        byte[] file = both("ymxs-to-ymxr", org.ymxs.Text.write(Version12.multi(
                SyncTest.tune())).getBytes(StandardCharsets.UTF_8), "-silent");
        assertEquals(Tune.SYNC, Tune.getWord(file, 4));
        both("ymxr-trace", file);
        both("ymxr-check", file);
        for (java.util.Map.Entry<String, byte[]> one : SyncTest.wrong().entrySet()) {
            Ran java = same("ymxr-trace", one.getValue());
            assertEquals(1, java.exit(), java.said());
            assertTrue(java.said().contains("does not read: " + one.getKey() + "\n"),
                    java.said());
        }
        both("ymxr-bind", file, "-silent");
        both("ymxr-sndh", file, "-silent");
        byte[] targets = both("ymxs-to-ymxr", org.ymxs.Text.write(Version12.multi(
                SyncTest.targets())).getBytes(StandardCharsets.UTF_8), "-silent");
        both("ymxr-trace", targets);
        both("ymxr-sndh", targets, "-silent");
        assertWrong(SyncTest.throughATransformation(), "row 4: the mapping maps syncToneC"
                + " through a transformation, which this version leaves to a later one (SPEC.md"
                + " section 8)");
        assertWrong(SyncTest.underACut(), "row 3: syncToneB runs under a cut, which this"
                + " version leaves to a later one (SPEC.md section 8)");
        assertWrong(SyncTest.deferred(), "row 3: syncToneB starts deferred, which this"
                + " version leaves to a later one (SPEC.md section 8)");
        byte[] frames = both("ymxs-to-ymxr", org.ymxs.Text.write(Version12.multi(
                SyncTest.frames())).getBytes(StandardCharsets.UTF_8), "-silent");
        both("ymxr-trace", frames);
        both("ymxr-bind", frames, "-silent");
        both("ymxr-sndh", frames, "-silent");
    }

    private static void assertWrong(Version12.Tune tune, String line) throws Exception {
        byte[] structure = org.ymxs.Text.write(Version12.multi(tune))
                .getBytes(StandardCharsets.UTF_8);
        Ran java = same("ymxs-to-ymxr", structure, "-silent");
        assertEquals(1, java.exit(), java.said());
        assertTrue(java.said().endsWith("ymxs-to-ymxr: " + line + "\n"), java.said());
    }

    /** A tune file with starts outside rule 3(a): one verdict and one exit
     *  in both trees, and one for the file this writer writes. */
    @Test
    void aTuneFileChecksTheSameInBothTrees() throws Exception {
        both("ymxr-check", PlacesTest.outsideRule3a());
        byte[] tune = both("ym-to-ymxr", Files.readAllBytes(Path.of("ym/test/DBA 2.ym")),
                "-silent");
        assertEquals("standard input: every start follows rule 3\n",
                new String(both("ymxr-check", tune), StandardCharsets.UTF_8));
    }

    /**
     * Compare version 10 files, records, malformed-file errors and
     * mapping checks in Java and Go. Exercise multi repacking and
     * layout, then deferred/lookup SNDH and PRG output, including the
     * raster-monitor core and handler-relative source reach
     * (BINARIES.md 2.1).
     */
    @Test
    void aMappedTuneFileReadsTheSameInBothTrees() throws Exception {
        byte[] mapped = BuiltTunes.mapped().file();
        String record = new String(both("ymxr-trace", mapped), StandardCharsets.US_ASCII);
        assertTrue(record.contains("\"transformations\":[[") && record.contains("\"mapping\":"),
                record);
        both("ymxr-trace", mapped, "-r200");
        assertEquals("standard input: every start follows rule 3\n",
                new String(both("ymxr-check", mapped), StandardCharsets.UTF_8));
        for (java.util.Map.Entry<String, byte[]> one : MappedTest.wrong().entrySet()) {
            Ran java = same("ymxr-trace", one.getValue());
            assertEquals(1, java.exit(), java.said());
            assertTrue(java.said().contains("does not read: " + one.getKey() + "\n"),
                    java.said());
            assertEquals("standard input:\n  the tune file does not read: " + one.getKey()
                    + "\n", new String(both("ymxr-check", one.getValue()),
                    StandardCharsets.UTF_8));
        }
        for (java.util.Map.Entry<List<String>, byte[]> one
                : MappedTest.unchecked().entrySet()) {
            assertEquals("standard input:\n  " + String.join("\n  ", one.getKey()) + "\n",
                    new String(both("ymxr-check", one.getValue()), StandardCharsets.UTF_8));
            both("ymxr-trace", one.getValue());
        }
        byte[] dump = both("ym-to-ymxr", Files.readAllBytes(dumps().get(0)), "-silent");
        assertEquals(Tune.VERSION, Tune.getWord(multiOf(List.of(mapped)), 4), "a set of one");
        byte[] multi = multiOf(List.of(dump, mapped));
        assertEquals(Tune.VERSION, Tune.getWord(multi, 4), "a set with a mapped tune");
        multiOf(List.of(dump, mapped), "-m480");
        assertEquals(Tune.UNMAPPED, Tune.getWord(multiOf(List.of(dump, dump)), 4));
        assertEquals(1, same("ymxr-trace", multi).exit(), "a record is of one tune file");
        assertEquals(1, same("ymxr-check", multi).exit(),
                "a multi file is neither a dump nor a tune file");
        both("ymxr-layout", multi);
        both("ymxr-bind", mapped);
        for (byte[] in : List.of(mapped, multi)) {
            byte[] sndh = both("ymxr-sndh", in);
            int front = in == multi ? Front.FLAG : 0;
            assertEquals(front | Sndh.CORE_PCREL | Sndh.CORE_DEFER | Sndh.CORE_MAP,
                    Tune.getWord(sndh, Sndh.even(Tune.getWord(sndh, 2) + 2)
                            + Sndh.CORE_FLAGS_AT));
            both("ymxr-prg", sndh, "-silent");
            byte[] watched = both("ymxr-sndh", in, "-raster");
            assertEquals(front | Sndh.CORE_MONITOR | Sndh.CORE_PCREL | Sndh.CORE_DEFER
                            | Sndh.CORE_MAP,
                    Tune.getWord(watched,
                            Sndh.even(Tune.getWord(watched, 2) + 2) + Sndh.CORE_FLAGS_AT));
            both("ymxr-prg", watched, "-silent");
        }
    }

    @Test
    void everyDumpBindsAndCombinesTheSameInBothTrees() throws Exception {
        for (Path dump : dumps()) {
            byte[] tune = both("ym-to-ymxr", Files.readAllBytes(dump), "-silent");
            both("ymxr-bind", tune, "-silent");
            byte[] sndh = both("ymxr-sndh", tune, "-silent", "-tThe title");
            both("ymxr-prg", sndh, "-silent");
            both("ymxr-trace", tune, "-silent", "-r200");
            both("ymxr-check", Files.readAllBytes(dump), "-silent");
        }
    }

    /**
     * A core linked for the set (doc/LINKER.md) is the same in both trees,
     * and so is the report of its blocks: each tune of the conformance
     * kit, a multi file of two that need other blocks, and each switch on
     * one tune. The three tools link by default, and -carried writes
     * the full core.
     */
    @Test
    void aLinkedCoreIsTheSameInBothTrees() throws Exception {
        Path kit = Path.of("doc/conformance/tunes");
        List<Path> tunes;
        try (Stream<Path> at = Files.list(kit)) {
            tunes = at.filter(one -> one.toString().endsWith(".ymxr")
                    && !one.getFileName().toString().equals("wrong-version.ymxr")).sorted()
                    .toList();
        }
        for (Path tune : tunes) {
            same("ymxr-sndh", Files.readAllBytes(tune));
        }
        byte[] voices = Files.readAllBytes(kit.resolve("voices.ymxr"));
        for (String[] flags : new String[][] {{"-raster"}, {"-lean"}, {"-abs"},
                {"-raster", "-lean", "-abs"}}) {
            same("ymxr-sndh", voices, flags);
        }
        Ran set = ran(Path.of("bin"), "ymxr-multi", new byte[0], "-silent",
                kit.resolve("counted.ymxr").toString(), kit.resolve("voices.ymxr").toString());
        assertEquals(0, set.exit(), set.said());
        same("ymxr-sndh", set.out());
        byte[] mapped = json(ConformanceTest.mapped());
        for (String tool : List.of("ymxr-sndh", "ymxs-to-sndh", "ymxs-to-prg")) {
            byte[] input = tool.equals("ymxr-sndh") ? voices : mapped;
            byte[] linked = both(tool, input, "-silent");
            byte[] carried = both(tool, input, "-silent", "-carried");
            assertTrue(linked.length < carried.length, tool + " links by default");
            assertArrayEquals(linked, both(tool, input, "-silent", "-link"),
                    tool + " accepts the former flag");
        }
        byte[] linked = both("ymxs-to-sndh", mapped, "-silent");
        byte[] direct = both("ymxr-sndh", Files.readAllBytes(kit.resolve("mapped.ymxr")),
                "-silent");
        int at = Sndh.even(Tune.getWord(linked, 2) + 2);
        int from = Sndh.even(Tune.getWord(direct, 2) + 2);
        // the core and the page area, the patched longs at 28 to 40 aside
        int table = Tune.getLong(linked, at + Sndh.CORE_TABLE_AT);
        assertEquals(table, Tune.getLong(direct, from + Sndh.CORE_TABLE_AT),
                "the subtune table follows the same linked core");
        assertArrayEquals(Arrays.copyOfRange(direct, from, from + Sndh.CORE_TABLE_AT),
                Arrays.copyOfRange(linked, at, at + Sndh.CORE_TABLE_AT));
        assertArrayEquals(Arrays.copyOfRange(direct, from + 40, from + table),
                Arrays.copyOfRange(linked, at + 40, at + table),
                "ymxs-to-sndh writes the core ymxr-sndh writes");
    }

    /**
     * The host player and the host tunes (BINARIES.md 7) are the same in
     * both trees, with their reports: each tune of the kit, a player for
     * the kit on each core the switches of the ticks select, and each
     * error of the flag.
     */
    @Test
    void aHostPlayerAndItsTunesAreTheSameInBothTrees() throws Exception {
        List<String> kit;
        try (Stream<Path> at = Files.list(Path.of("doc/conformance/tunes"))) {
            kit = at.map(Path::toString).filter(one -> one.endsWith(".ymxr")
                    && !one.endsWith("wrong-version.ymxr")).sorted().toList();
        }
        byte[] tune = Files.readAllBytes(Path.of("doc/conformance/tunes/voices.ymxr"));
        List<Callable<Void>> calls = new ArrayList<>();
        for (String one : kit) {
            calls.add(() -> {
                assertTrue(Host.tune(both("ymxr-bind", Files.readAllBytes(Path.of(one)),
                        "-host")));
                return null;
            });
        }
        same("ymxr-bind", tune, "-host", "-lazy", "-restore2");
        for (String[] flags : new String[][] {{}, {"-abs"}, {"-pcrel"}, {"-carried"},
                {"-lean"}, {"-raster"}, {"-callbacks"}, {"-buffered"}, {"-buffered", "-abs"},
                {"-lazy", "-restore2"}}) {
            List<String> argv = new ArrayList<>(List.of("-host"));
            argv.addAll(List.of(flags));
            argv.addAll(kit);
            calls.add(() -> {
                assertEquals(0, same("ymxr-sndh", new byte[0],
                        argv.toArray(new String[0])).exit());
                return null;
            });
        }
        run(calls);
        for (String flag : List.of("-tTitle", "-cComposer", "-wWriter", "-vbl", "-tc")) {
            Ran wrong = same("ymxr-sndh", tune, "-host", flag);
            assertTrue(wrong.exit() != 0 && wrong.said().contains(
                    "a host player has no tag block: -host leaves out " + flag), wrong.said());
        }
        assertTrue(same("ymxr-sndh", tune, "-hostly").exit() != 0);
        assertTrue(same("ymxr-bind", tune, "-hostly").exit() != 0);
        assertTrue(same("ymxr-sndh", tune, "-host", "-buffered", "-lean").exit() != 0);
        assertTrue(same("ymxr-sndh", new byte[0], "-host").exit() != 0);
    }

    /**
     * The resident bank (issue 543), the host player and the host tunes
     * with it are the same in both trees, with their reports and errors:
     * the tables two tunes of the kit use, and every table, each tune named
     * twice.
     */
    @Test
    void aResidentBankIsTheSameInBothTrees() throws Exception {
        List<String> kit;
        try (Stream<Path> at = Files.list(Path.of("doc/conformance/tunes"))) {
            kit = at.map(Path::toString).filter(one -> one.endsWith(".ymxr")
                    && !one.endsWith("wrong-version.ymxr")).sorted().toList();
        }
        byte[] tune = Files.readAllBytes(Path.of("doc/conformance/tunes/voices.ymxr"));
        List<Callable<Void>> calls = new ArrayList<>();
        for (int times = 1; times <= 2; times++) {
            List<String> named = new ArrayList<>(List.of(times == 1 ? "-bank" : "-bank2"));
            for (int i = 0; i < times; i++) {
                named.addAll(kit);
            }
            Path bank = Files.createTempFile(scratch, "bank", ".ymi");
            Files.write(bank, both("ymxr-sndh", new byte[0], named.toArray(new String[0])));
            String use = "-use" + bank;
            for (String one : kit) {
                calls.add(() -> {
                    byte[] file = Files.readAllBytes(Path.of(one));
                    both("ymxr-bind", file, "-host", use);
                    return null;
                });
            }
            for (String[] flags : new String[][] {{}, {"-abs"}, {"-carried", "-abs"},
                    {"-buffered"}, {"-callbacks", "-lazy"}}) {
                List<String> argv = new ArrayList<>(List.of("-host", use));
                argv.addAll(List.of(flags));
                argv.addAll(kit);
                calls.add(() -> {
                    assertEquals(0, same("ymxr-sndh", new byte[0],
                            argv.toArray(new String[0])).exit());
                    return null;
                });
            }
        }
        run(calls);
        Path wrong = Files.createTempFile(scratch, "wrong", ".ymi");
        Files.write(wrong, tune);
        String voices = "doc/conformance/tunes/voices.ymxr";
        for (String[] flags : new String[][] {{"-bank"}, {"-bank3", voices, voices},
                {"-bank1", voices, voices}, {"-bankX", voices, voices},
                {"-bank", "-host", voices, voices}, {"-use", "-host"}, {"-use" + wrong},
                {"-host", "-use" + wrong}}) {
            assertTrue(same("ymxr-sndh", tune, flags).exit() != 0, String.join(" ", flags));
        }
        assertTrue(same("ymxr-bind", tune, "-use" + wrong).exit() != 0);
        assertTrue(same("ymxr-bind", tune, "-host", "-use" + wrong).exit() != 0);
    }

    @Test
    void theFlagsReadTheSameInBothTrees() throws Exception {
        byte[] dump = Files.readAllBytes(Path.of("ym/test/Turrican - world 4-3.ym"));
        for (String[] flags : new String[][] {{"-k1"}, {"-m480"}, {"-r"}, {"-r100"},
                {"-copies"}, {"-k1", "-m1129", "-copies"}}) {
            List<String> argv = new ArrayList<>(List.of("-silent"));
            argv.addAll(List.of(flags));
            both("ym-to-ymxr", dump, argv.toArray(new String[0]));
        }
        byte[] tune = both("ym-to-ymxr", dump, "-silent");
        both("ymxr-sndh", tune, "-silent", "-tOne", "-cTwo", "-raster");
        both("ymxr-sndh", tune, "-silent", "-lean");
        both("ymxr-sndh", tune, "-silent", "-pcrel");
        both("ymxr-sndh", tune, "-silent", "-lean", "-pcrel");
        both("ymxr-sndh", tune, "-silent", "-vbl");
        both("ymxr-sndh", tune, "-silent", "-raster", "-tc");
        both("ymxr-prg", both("ymxr-sndh", tune, "-silent", "-tOne"), "-silent", "-r2000");
        // the clock the file names, the VBL asked for over it, and the
        // VBL the monitor names
        both("ymxr-prg", both("ymxr-sndh", tune, "-silent"), "-silent", "-vbl");
        both("ymxr-prg", both("ymxr-sndh", tune, "-silent", "-vbl"), "-silent");
        both("ymxr-prg", both("ymxr-sndh", tune, "-silent", "-raster"), "-silent");
        both("ymxr-prg", both("ymxr-sndh", tune, "-silent", "-raster"), "-silent", "-tc");
    }

    /** The flags word of a program of the tools without bit 6, which every
     *  one has (BINARIES.md 4.3): the bits of its clock and its ring. */
    private static int clockFlags(byte[] program) {
        int flags = Tune.getWord(program, Prg.HEADER + Prg.STUB_FLAGS_AT);
        assertEquals(Prg.FLAG_DETAILS, flags & Prg.FLAG_DETAILS, "the details");
        return flags - Prg.FLAG_DETAILS;
    }

    @Test
    void theClockFlagsForMultipleSubtunesReadTheSameInBothTrees() throws Exception {
        byte[] fifty = Files.readAllBytes(Path.of("doc/conformance/tunes/plays-once.ymxr"));
        byte[] sixty = fifty.clone();
        Tune.putWord(sixty, Tune.FRAME_RATE_AT, 60);
        byte[] allFifty = multiOf(List.of(fifty, fifty), "-silent");
        byte[] vbl = both("ymxr-sndh", allFifty, "-vbl");
        byte[] timer = both("ymxr-sndh", allFifty, "-tc");
        assertEquals("!V", Prg.tags(vbl).clock());
        assertEquals("TC", Prg.tags(timer).clock());
        assertArrayEquals(timer, both("ymxr-sndh", allFifty));
        byte[] watched = both("ymxr-sndh", allFifty, "-raster");
        assertEquals("TC", Prg.tags(watched).clock());
        assertEquals(0, clockFlags(both("ymxr-prg", watched)));
        assertEquals("!V", Prg.tags(both("ymxr-sndh", allFifty, "-raster", "-vbl")).clock());
        assertEquals(Prg.FLAG_VBL, clockFlags(both("ymxr-prg", timer, "-vbl")));
        assertEquals(0, clockFlags(both("ymxr-prg", vbl, "-tc")));

        for (List<byte[]> tunes : List.of(List.of(fifty, sixty), List.of(sixty, sixty))) {
            byte[] multi = multiOf(tunes, "-silent");
            byte[] sndh = both("ymxr-sndh", multi, "-tc");
            assertEquals("TC", Prg.tags(sndh).clock());
            assertArrayEquals(sndh, both("ymxr-sndh", multi));
            for (String[] flags : List.of(new String[] {"-raster"},
                    new String[] {"-raster", "-tc"})) {
                assertEquals("TC", Prg.tags(both("ymxr-sndh", multi, flags)).clock());
            }
            Ran writer = same("ymxr-sndh", multi, "-vbl");
            Ran wrapper = same("ymxr-prg", sndh, "-vbl");
            for (Ran run : List.of(writer, wrapper)) {
                assertEquals(1, run.exit(), run.said());
                assertTrue(run.said().contains("-vbl requires every subtune"
                        + (run == writer ? " in a set" : "") + " to play at 50 Hz"), run.said());
            }
        }
    }

    @Test
    void aMixedRateStructurePlaysAtBothRatesInBothTrees() throws Exception {
        Version12.Tune fifty = YmxsTest.fade();
        Version12.Tune sixty = new Version12.Tune("Sixty", fifty.composer(),
                fifty.writer(), 60, fifty.table());
        byte[] json = org.ymxs.Text.write(Version12.multi(fifty, sixty))
                .getBytes(StandardCharsets.UTF_8);
        byte[] packed = both("ymxs-to-ymxr", json, "-silent");
        byte[] sndh = both("ymxr-sndh", packed, "-silent");
        assertEquals(300, Prg.tags(sndh).rate());
        byte[] direct = both("ymxs-to-sndh", json, "-silent");
        assertEquals(300, Prg.tags(direct).rate());
        byte[] program = both("ymxr-prg", sndh, "-r20");
        assertEquals(Prg.MIXED_STUB_VERSION, Tune.getWord(program, Prg.HEADER + Prg.STUB_VERSION_AT));
        assertArrayEquals(both("ymxr-prg", direct, "-silent", "-r20"),
                both("ymxs-to-prg", json, "-silent", "-r20"));
        both("ymxr-layout", sndh);
        both("ymxr-layout", program);
    }

    /** The warning of the buffered core's model of the ticks in both trees
     *  (tools.md 7.2, 12.5, 13.1): w1 of ym/ticked, a remap after the halt
     *  of a start the model does not follow, with reads it answers
     *  otherwise, and the ten probes after it without one, the same line
     *  from each tool that writes a buffered file, at the lengths of a
     *  frame of the SNDH file and of a program; the gap from a square to a
     *  square, g7, with a warning, and the gaps before it and the deferred
     *  starts after a row without one; the probes of a deferred start, of
     *  copy from frame beside one and of a resolve past the halt without
     *  one; and a file of the core without the ring without one. */
    @Test
    void theWarningOfTheTicksIsTheSameInBothTrees() throws Exception {
        byte[] probes = concat(Files.readAllBytes(Path.of("ym/ticked/warned.json")),
                Files.readAllBytes(Path.of("ym/ticked/probes.json")));
        byte[] tunes = both("ymxs-to-ymxr", probes, "-silent");
        List<Ran> runs = new ArrayList<>();
        runs.add(same("ymxs-to-sndh", probes, "-buffered"));
        runs.add(same("ymxs-to-prg", probes, "-buffered", "-silent"));
        runs.add(same("ymxs-to-prg", probes, "-buffered", "-pal", "-silent"));
        runs.add(same("ymxs-to-prg", probes, "-buffered", "-vbl", "-fill", "-silent"));
        runs.add(same("ymxr-sndh", tunes, "-buffered", "-silent"));
        runs.add(same("ymxr-prg", tunes, "-buffered", "-silent"));
        runs.add(same("ymxr-prg", tunes, "-buffered", "-tc", "-silent"));
        for (Ran ran : runs) {
            assertEquals(0, ran.exit(), ran.said());
            List<String> warned = ran.said().lines()
                    .filter(one -> one.contains(": warning: tune ")).toList();
            assertEquals(1, warned.size(), ran.said());
            assertTrue(warned.get(0).endsWith(": warning: tune 1: the buffered core's model"
                    + " of the ticks answers reads of a select otherwise than the timer:"
                    + " Timer A in frames 3, 15, 27, 39, 51 and 245 more"), warned.get(0));
        }
        assertFalse(same("ymxs-to-sndh", probes, "-silent").said().contains("warning"),
                "the core without the ring");
        byte[] rows = concat(Files.readAllBytes(Path.of("ym/ticked/gaps.json")),
                Files.readAllBytes(Path.of("ym/ticked/deferred-rows.json")));
        List<String> gap = same("ymxs-to-sndh", rows, "-buffered", "-silent").said().lines()
                .filter(one -> one.contains("model of the ticks")).toList();
        assertEquals(1, gap.size(), gap.toString());
        assertTrue(gap.get(0).endsWith("tune 7: the buffered core's model of the ticks"
                + " answers reads of a select otherwise than the timer: Timer A in frames"
                + " 11, 27, 43, 59, 75 and 182 more"), gap.get(0));
        byte[] deferred = concat(concat(
                Files.readAllBytes(Path.of("ym/ticked/deferred-probes.json")),
                Files.readAllBytes(Path.of("ym/ticked/pending-rows.json"))),
                Files.readAllBytes(Path.of("ym/ticked/dropped-starts.json")));
        assertFalse(same("ymxs-to-sndh", deferred, "-buffered", "-silent").said()
                .contains("warning"), "the probes of a deferred start");
        byte[] copies = concat(concat(
                Files.readAllBytes(Path.of("ym/ticked/copies.json")),
                Files.readAllBytes(Path.of("ym/ticked/columns.json"))),
                Files.readAllBytes(Path.of("ym/ticked/resolves.json")));
        assertFalse(same("ymxs-to-sndh", copies, "-buffered", "-silent").said()
                .contains("model of the ticks"),
                "copy from frame, two columns and a resolve past the halt");
    }

    /** The warning of the ticks around an SNDH file in both trees (tools.md
     *  13.1): the lines {@code ymxr-prg} writes around its tune files, at
     *  each clock, the core linked and carried, for w1 and the probes after
     *  it; and for w2 a warning in the program and none in the SNDH file,
     *  whose frame is L0 of 108 Hz. */
    @Test
    void theWarningAroundAnSndhFileIsThatOfItsTunes() throws Exception {
        byte[] probes = concat(Files.readAllBytes(Path.of("ym/ticked/warned.json")),
                Files.readAllBytes(Path.of("ym/ticked/probes.json")));
        byte[] tunes = both("ymxs-to-ymxr", probes, "-silent");
        for (String core : List.of("-link", "-carried")) {
            byte[] sndh = both("ymxr-sndh", tunes, "-buffered", core, "-silent");
            for (String clock : List.of("-vbl", "-tc", "-pal")) {
                List<String> around = ticks(same("ymxr-prg", sndh, clock, "-silent"));
                assertEquals(1, around.size(), core + " " + clock);
                assertEquals(ticks(same("ymxr-prg", tunes, "-buffered", core, clock,
                        "-silent")), around, core + " " + clock);
            }
        }
        byte[] lengths = Files.readAllBytes(Path.of("ym/ticked/lengths.json"));
        assertEquals(List.of(), ticks(same("ymxs-to-sndh", lengths, "-buffered", "-silent")),
                "w2 at L0");
        byte[] sndh = both("ymxs-to-sndh", lengths, "-buffered", "-silent");
        assertEquals(List.of("ymxr-prg: warning: the buffered core's model of the ticks"
                + " answers reads of a select otherwise than the timer: Timer A in frames 3,"
                + " 15, 27, 39, 51 and 245 more"), ticks(same("ymxr-prg", sndh, "-silent")),
                "w2 at 22,784 MFP cycles a frame");
        byte[] plain = both("ymxs-to-sndh", lengths, "-silent");
        assertEquals(List.of(), ticks(same("ymxr-prg", plain, "-silent")),
                "the core without the ring");
    }

    /**
     * The warning of the load (tools.md 12.6) is the same line in both
     * trees, from each tool that writes an SNDH file or a program, on the
     * tunes of ym/load: each but l20, which has one with the raster monitor
     * or with the rows read through an absolute address.
     */
    @Test
    void theWarningOfTheLoadIsTheSameInBothTrees() throws Exception {
        byte[] json = Files.readAllBytes(Path.of("ym/load/loads.json"));
        byte[] tunes = both("ymxs-to-ymxr", json, "-silent");
        byte[] sndh = both("ymxs-to-sndh", json, "-silent");
        List<String> plain = loads(same("ymxs-to-sndh", json, "-silent"));
        assertEquals(19, plain.size(), plain.toString());
        assertEquals("tune 19: the ticks use up to 119% of the cycles of an 8 MHz ST and leave"
                + " the play call less than 6656 cycles in frames 0, 1, 2, 3, 4 and 2995 more",
                plain.get(18));
        assertEquals(plain, loads(same("ymxr-sndh", tunes, "-silent")));
        assertEquals(plain, loads(same("ymxs-to-sndh", json, "-silent", "-buffered")));
        assertEquals(plain, loads(same("ymxs-to-prg", json, "-silent", "-tc")));
        assertEquals(plain, loads(same("ymxr-prg", tunes, "-silent", "-tc")));
        assertEquals(plain, loads(same("ymxr-prg", sndh, "-silent", "-tc")));
        loads(same("ymxr-prg", sndh, "-silent", "-vbl"));
        assertEquals(20, loads(same("ymxs-to-sndh", json, "-silent", "-raster")).size());
        assertEquals(20, loads(same("ymxr-prg", tunes, "-silent", "-abs")).size());
        assertTrue(loads(same("ymxs-to-sndh", json, "-silent", "-lean")).size() < 19);
    }

    /** The warnings of the load of a run, the tool's name left out. */
    private static List<String> loads(Ran ran) {
        assertEquals(0, ran.exit(), ran.said());
        return ran.said().lines().filter(one -> one.contains("the ticks use up to"))
                .map(one -> one.substring(one.indexOf("tune "))).toList();
    }

    /** The lines of a run with the warning of the ticks. */
    private static List<String> ticks(Ran ran) {
        assertEquals(0, ran.exit(), ran.said());
        return ran.said().lines().filter(one -> one.contains("model of the ticks")).toList();
    }

    /** A ring of frames, {@code -fillNf}, in both trees (tools.md 13.1):
     *  four frames ahead are five slots of the largest S of the subtunes
     *  (#473, decision 29) in the stub and two bytes more in the BSS, as
     *  {@code -fill} and a program on the buffered core without {@code
     *  -fill}; the data is G a subtune; the most frames a ring of 32,766
     *  bytes has fit and one more is exit 1, and a wrong number is exit
     *  2. */
    @Test
    void aRingOfFramesIsTheSameInBothTrees() throws Exception {
        byte[] json = org.ymxs.Text.write(Version12.multi(YmxsTest.fade()))
                .getBytes(StandardCharsets.UTF_8);
        byte[] sndh = both("ymxs-to-sndh", json, "-silent", "-buffered");
        int core = Sndh.coreAt(sndh, Sndh.even(Tune.getWord(sndh, 2) + 2));
        int table = core + Tune.getLong(sndh, core + Sndh.CORE_TABLE_AT);
        int slot = Sndh.largestSlot(sndh, core, Tune.getWord(sndh, table));
        assertTrue(slot < Tune.getWord(sndh, core
                + Sndh.frameAt(Tune.getWord(sndh, core + Sndh.CORE_FLAGS_AT))),
                "S of " + slot + " bytes, under FRAME_MAX");
        byte[] program = both("ymxr-prg", sndh, "-silent", "-fill4f");
        assertEquals(5 * slot, Tune.getLong(program, Prg.HEADER + Prg.STUB_RING_AT));
        assertEquals(5 * slot + 2, Tune.getLong(program, Prg.PRG_BSS_AT));
        int subtunes = Tune.getWord(program, Prg.HEADER + Prg.STUB_SUBTUNES_AT);
        int data = Prg.HEADER + Tune.getLong(program, 2);
        assertEquals(data + Tune.getLong(program, Prg.PRG_DATA_AT) + 4, program.length);
        assertTrue(Tune.getLong(program, Prg.PRG_DATA_AT) > 2 * subtunes,
                "the details follow the Gs");
        for (int i = 0; i < subtunes; i++) {
            assertEquals(Sndh.g(sndh, core, i), Tune.getWord(program, data + 2 * i),
                    "G of subtune " + (i + 1));
        }
        assertArrayEquals(program, both("ymxr-prg", sndh, "-silent", "-fill" + 5 * slot),
                "four frames ahead are the ring of their bytes");
        assertArrayEquals(program, both("ymxr-prg", sndh, "-silent", "-fill"));
        assertArrayEquals(program, both("ymxr-prg", sndh, "-silent"),
                "a program on a buffered core fills a ring without -fill");
        assertArrayEquals(program, both("ymxs-to-prg", json, "-silent", "-buffered", "-fill4f"));
        int fit = Prg.MOST_RING / slot - 1;
        both("ymxr-prg", sndh, "-silent", "-fill" + fit + "f");
        Ran over = same("ymxr-prg", sndh, "-silent", "-fill" + (fit + 1) + "f");
        assertEquals(1, over.exit());
        assertTrue(over.said().contains("-fill" + (fit + 1) + "f: " + (fit + 1)
                + " frames ahead are " + (fit + 2) + " slots of " + slot + " bytes, "
                + (fit + 2) * slot + " bytes, and a ring is " + Prg.MOST_RING + " at most: "
                + fit + " frames"), over.said());
        Ran under = same("ymxr-prg", sndh, "-silent", "-fill" + (2 * slot - 1));
        assertEquals(1, under.exit());
        assertTrue(under.said().contains("-fill" + (2 * slot - 1) + ": the ring is "
                + 2 * slot + " to " + Prg.MOST_RING + " bytes, two slots at least"),
                under.said());
        for (String wrong : List.of("-fill0f", "-fillxf", "-fillf")) {
            Ran ran = same("ymxr-prg", sndh, "-silent", wrong);
            assertEquals(2, ran.exit(), wrong);
            assertTrue(ran.said().contains("-fill reads a number of frames"), ran.said());
        }
    }

    /** The fill {@code -lazy -restore2} in both trees (tools.md 4.8):
     *  ymxs-to-sndh writes a file other than the plain one, with bit 5 of
     *  the core's flags word clear in each, and ymxs-to-prg writes the
     *  program ymxr-prg makes of that file. */
    @Test
    void theFillIsTheSameInBothTrees() throws Exception {
        byte[] json = org.ymxs.Text.write(Version12.multi(YmxsTest.fade()))
                .getBytes(StandardCharsets.UTF_8);
        byte[] plain = both("ymxs-to-sndh", json, "-silent");
        byte[] filled = both("ymxs-to-sndh", json, "-silent", "-lazy", "-restore2");
        assertFalse(Arrays.equals(plain, filled), "the fill claims Timer A at init");
        for (byte[] sndh : List.of(plain, filled)) {
            int core = Sndh.coreAt(sndh, Sndh.even(Tune.getWord(sndh, 2) + 2));
            assertEquals(0, Tune.getWord(sndh, core + Sndh.CORE_FLAGS_AT) & Sndh.CORE_LAZY);
        }
        assertArrayEquals(both("ymxr-prg", filled, "-silent"),
                both("ymxs-to-prg", json, "-silent", "-lazy", "-restore2"));
    }

    /**
     * The frame timer in both trees (BINARIES.md 4.3, 4.10): the program
     * and its report, or the error, of a set that claims Timer C, or that
     * and Timer D, at 50, 60 and 88 Hz, with each clock of the caller.
     */
    @Test
    void theFrameTimerIsTheSameInBothTrees() throws Exception {
        byte[] four = Files.readAllBytes(Path.of("doc/conformance/tunes/four-timers.ymxr"));
        for (int rate : new int[] {50, 60, 88}) {
            Tune.putWord(four, Tune.FRAME_RATE_AT, rate);
            for (boolean monitor : new boolean[] {false, true}) {
                byte[] sndh = monitor ? both("ymxr-sndh", four, "-silent", "-raster")
                        : both("ymxr-sndh", four, "-silent");
                for (String letters : List.of("abcdy", "cdy", "cy")) {
                    theFrameTimerOf(sndh, letters, rate);
                }
            }
        }
    }

    /** One set of the test above, its {@code FLAG} letters written over
     *  the file's, with each clock of the caller; the -raster core plays
     *  from the clock of the plain core. */
    private static void theFrameTimerOf(byte[] sndh, String letters, int rate)
            throws Exception {
        int at = Prg.find(sndh, "~", 0, sndh.length) + 1;
        for (int i = 0; i < 6; i++) {
            sndh[at + i] = (byte) (i < letters.length() ? letters.charAt(i) : 0);
        }
        int timer = letters.equals("cy") ? Prg.FLAG_TIMER_D : 0;
        for (String[] clock : new String[][] {{}, {"-pal"}, {"-vbl"}, {"-tc"}}) {
            Ran ran = same("ymxr-prg", sndh, clock);
            String asked = clock.length == 0 ? "" : clock[0];
            boolean made = rate == 50 ? !asked.equals("-tc")
                    : asked.isEmpty() && timer != 0;
            assertEquals(made ? 0 : 1, ran.exit(), ran.said());
            if (made) {
                boolean vbl = asked.equals("-vbl") || timer == 0;
                assertEquals(vbl ? Prg.FLAG_VBL : rate == 50 ? Prg.FLAG_PAL | timer : timer,
                        clockFlags(both("ymxr-prg", sndh, clock)));
            }
        }
    }

    /**
     * The details of a program (BINARIES.md 4.13) are the same bytes in both
     * trees: the credits of each tune, those the flags name over them, the
     * credits of an SNDH file's tags, notes of letters the ST's font has and
     * lacks, a note a subtune and fewer; and one note more is exit 1.
     */
    @Test
    void theDetailsAreTheSameInBothTrees() throws Exception {
        Version12.Tune fade = YmxsTest.fade();
        Version12.Tune other = new Version12.Tune("Other", " Zo\u00eb \u0141 ", "\u201cA\u201d tracker",
                50, fade.table());
        byte[] json = org.ymxs.Text.write(Version12.multi(fade, other))
                .getBytes(StandardCharsets.UTF_8);
        String[][] flags = {{}, {"-noteOne"}, {"-note", "-noteThe second\n\nand more \n"},
            {"-buffered", "-note\u00c9t\u00e9 \u2013 \u2603\tx", "-notetwo"},
            {"-cNobody", "-wNo program", "-noteOne"}, {"-c", "-w  ", "-note \n\n "}};
        for (String[] one : flags) {
            byte[] program = both("ymxs-to-prg", json, one);
            assertTrue((Tune.getWord(program, Prg.HEADER + Prg.STUB_FLAGS_AT)
                    & Prg.FLAG_DETAILS) != 0);
            assertEquals(0, program.length % 2);
        }
        byte[] sndh = both("ymxs-to-sndh", json, "-silent", "-cNobody");
        assertArrayEquals(both("ymxs-to-prg", json, "-silent", "-cNobody", "-wNo program",
                        "-noteOne"),
                both("ymxr-prg", both("ymxs-to-sndh", json, "-silent", "-cNobody",
                        "-wNo program"), "-silent", "-noteOne"),
                "a note is the same beside an SNDH file");
        for (Map.Entry<String, byte[]> tool : Map.of("ymxr-prg", sndh, "ymxs-to-prg", json)
                .entrySet()) {
            Ran over = same(tool.getKey(), tool.getValue(), "-silent", "-note1", "-note2",
                    "-note3");
            assertEquals(1, over.exit());
            assertEquals(tool.getKey() + ": 3 notes for 2 subtunes\n", over.said());
        }
        byte[] tune = Files.readAllBytes(Path.of("doc/conformance/tunes/plays-once.ymxr"));
        both("ymxr-prg", tune, "-cZo\u00eb \u0141", "-wMe", "-noteOne");
        both("ymxr-prg", tune, "-noteOne");
    }

    /**
     * {@code -pal} in both trees (tools.md 13.1): the program and its
     * report from a file whose clock tag is TC and from one whose tag is
     * !V, a rate other than 50 Hz, the two clocks it is passed with, and the
     * two SNDH writers, which report {@code -pal} as not a flag of the tool.
     */
    @Test
    void theClockLeftToTheDisplayIsTheSameInBothTrees() throws Exception {
        byte[] fifty = Files.readAllBytes(Path.of("doc/conformance/tunes/plays-once.ymxr"));
        byte[] sixty = fifty.clone();
        Tune.putWord(sixty, Tune.FRAME_RATE_AT, 60);
        byte[] sndh = both("ymxr-sndh", fifty, "-silent");
        assertEquals(Prg.FLAG_PAL, clockFlags(both("ymxr-prg", sndh, "-pal")));
        byte[] vbl = both("ymxr-sndh", fifty, "-silent", "-vbl");
        assertEquals(Prg.FLAG_VBL, clockFlags(both("ymxr-prg", vbl, "-silent")));
        assertEquals(Prg.FLAG_PAL, clockFlags(both("ymxr-prg", vbl, "-pal")));
        Version12.Tune fade = YmxsTest.fade();
        byte[] json = org.ymxs.Text.write(Version12.multi(fade))
                .getBytes(StandardCharsets.UTF_8);
        assertArrayEquals(both("ymxr-prg", both("ymxs-to-sndh", json, "-silent"), "-silent",
                "-pal"), both("ymxs-to-prg", json, "-pal"));
        Map<String, byte[]> inputs = Map.of("ymxr-prg", sndh, "ymxs-to-prg", json);
        for (Map.Entry<String, byte[]> tool : inputs.entrySet()) {
            for (String[] flags : List.of(new String[] {"-pal", "-vbl"},
                    new String[] {"-tc", "-pal"}, new String[] {"-pal", "-tc", "-vbl"})) {
                Ran two = same(tool.getKey(), tool.getValue(), flags);
                String clocks = flags.length == 3 ? "-vbl and -tc"
                        : flags[0].equals("-tc") ? "-tc and -pal" : "-vbl and -pal";
                assertEquals(2, two.exit(), two.said());
                assertEquals(tool.getKey() + ": " + clocks + " name two clocks\n", two.said());
            }
        }
        Version12.Tune fast = new Version12.Tune("Sixty", fade.composer(),
                fade.writer(), 60, fade.table());
        byte[] mixed = org.ymxs.Text.write(Version12.multi(fade, fast))
                .getBytes(StandardCharsets.UTF_8);
        byte[] alone = org.ymxs.Text.write(Version12.multi(fast))
                .getBytes(StandardCharsets.UTF_8);
        for (Ran rate : List.of(same("ymxr-prg", both("ymxr-sndh", sixty, "-silent"), "-pal"),
                same("ymxr-prg", both("ymxs-to-sndh", mixed, "-silent"), "-pal"),
                same("ymxs-to-prg", mixed, "-silent", "-pal"),
                same("ymxs-to-prg", alone, "-silent", "-pal"))) {
            assertEquals(1, rate.exit(), rate.said());
            assertTrue(rate.said().endsWith(": -pal requires every subtune to play at 50 Hz\n"),
                    rate.said());
        }
        for (Ran writer : List.of(same("ymxr-sndh", fifty, "-pal"),
                same("ymxs-to-sndh", json, "-pal"))) {
            assertEquals(2, writer.exit(), writer.said());
            assertTrue(writer.said().endsWith(": not a flag of the tool: -pal\n"), writer.said());
        }
    }

    /**
     * The CONV tag in both trees (BINARIES.md 3.2): the converter
     * {@code -wWRITER} names, or the writer of a structure's first tune,
     * and {@code YMXR (ym-to-ymxr)} where both are blank; and the text
     * {@code ymxr-sndh} reports among the tags (tools.md 12.4).
     */
    @Test
    void theConverterIsTheSameInBothTrees() throws Exception {
        Version12.Tune fade = YmxsTest.fade();
        assertEquals("YmxsTest", fade.writer());
        byte[] json = org.ymxs.Text.write(Version12.multi(fade))
                .getBytes(StandardCharsets.UTF_8);
        assertEquals("YmxsTest", conv(both("ymxs-to-sndh", json, "-silent")));
        assertEquals("RhYMe 0.8", conv(both("ymxs-to-sndh", json, "-silent", "-wRhYMe 0.8")));
        Version12.Tune blank = new Version12.Tune(fade.title(), fade.composer(), "",
                fade.rate(), fade.table());
        byte[] none = org.ymxs.Text.write(Version12.multi(blank))
                .getBytes(StandardCharsets.UTF_8);
        assertEquals(Sndh.CONVERTER, conv(both("ymxs-to-sndh", none, "-silent")));
        byte[] program = both("ymxs-to-prg", json, "-silent", "-wRhYMe 0.8");
        assertTrue(new String(program, StandardCharsets.ISO_8859_1).contains("CONVRhYMe 0.8\0"),
                "the program has the SNDH file's CONV tag");
        byte[] tune = both("ymxs-to-ymxr", json, "-silent");
        assertEquals(Sndh.CONVERTER, conv(both("ymxr-sndh", tune, "-silent")));
        assertEquals(Sndh.CONVERTER, conv(both("ymxr-sndh", tune, "-silent", "-w  ")));
        Ran named = same("ymxr-sndh", tune, "-wRhYMe 0.8");
        assertEquals("RhYMe 0.8", conv(named.out()));
        assertTrue(named.said().contains(", CONV RhYMe 0.8, "), named.said());
    }

    private static @Nullable String conv(byte[] sndh) {
        return BinariesTest.tags(sndh).text().get("CONV");
    }

    /**
     * The TIME tag of a tune that plays once, in both trees. Every dump
     * under ym/test repeats, so the cases above write 0 alone: the kit's
     * set has a subtune that repeats and one of 4 frames at 50 Hz, rounded
     * up to 1, and a dump read with -r plays once.
     */
    @Test
    void theTimeTagIsTheSameInBothTrees() throws Exception {
        byte[] set = Files.readAllBytes(Path.of("doc", "conformance-binaries", "files",
                "set.ymxr"));
        byte[] sndh = both("ymxr-sndh", set, "-silent");
        String record = new String(both("ymxr-layout", sndh), StandardCharsets.UTF_8);
        assertTrue(record.contains("\"name\":\"TIME\"") && record.contains("\"seconds\":[0,1]"),
                record);
        both("ymxr-prg", sndh, "-silent");
        byte[] dump = Files.readAllBytes(Path.of("ym/test/Turrican - world 4-3.ym"));
        byte[] once = both("ym-to-ymxr", dump, "-silent", "-r");
        both("ymxr-layout", both("ymxr-sndh", once, "-silent"));
        byte[] zero = once.clone();
        zero[Tune.FRAME_RATE_AT] = 0;
        zero[Tune.FRAME_RATE_AT + 1] = 0;
        Ran java = ran(Path.of("bin"), "ymxr-sndh", zero, "-silent");
        Ran go = ran(built(), "ymxr-sndh", zero, "-silent");
        assertEquals(1, java.exit(), "a rate of 0 is an error: " + java.said());
        assertEquals(java.exit(), go.exit(), "ymxr-sndh exits the same: " + go.said());
        assertEquals(java.said(), go.said(), "ymxr-sndh reports the same");
    }

    @Test
    void aSetOfSubtunesIsTheSameInBothTrees() throws Exception {
        List<Path> dumps = dumps();
        byte[] one = both("ym-to-ymxr", Files.readAllBytes(dumps.get(0)), "-silent");
        byte[] two = both("ym-to-ymxr", Files.readAllBytes(dumps.get(1)), "-silent");
        Path work = Files.createTempDirectory(scratch, "ymxr-parity");
        Path first = work.resolve("one.ymxr");
        Path second = work.resolve("two.ymxr");
        Files.write(first, one);
        Files.write(second, two);
        Ran java = ran(Path.of("bin"), "ymxr-multi", new byte[0], first.toString(),
                second.toString(), "-silent");
        Ran go = ran(built(), "ymxr-multi", new byte[0], first.toString(),
                second.toString(), "-silent");
        assertEquals(java.exit(), go.exit(), "ymxr-multi exits the same: " + go.said());
        assertArrayEquals(java.out(), go.out(), "ymxr-multi writes the same bytes");
        byte[] sndh = both("ymxr-sndh", java.out(), "-silent");
        both("ymxr-prg", sndh, "-silent");
    }

    /** The multi file of those tune files, written by both trees, which
     *  must be the same bytes. ymxr-multi reads file names rather than
     *  standard input, so it is run here rather than through both. */
    private static byte[] multiOf(List<byte[]> tunes, String... flags) throws Exception {
        Path work = Files.createTempDirectory(scratch, "ymxr-parity");
        List<String> argv = new ArrayList<>();
        for (int i = 0; i < tunes.size(); i++) {
            Path at = work.resolve("tune" + (i + 1) + ".ymxr");
            Files.write(at, tunes.get(i));
            argv.add(at.toString());
        }
        argv.addAll(List.of(flags));
        String[] named = argv.toArray(new String[0]);
        Ran java = ran(Path.of("bin"), "ymxr-multi", new byte[0], named);
        Ran go = ran(built(), "ymxr-multi", new byte[0], named);
        assertEquals(java.exit(), go.exit(), "ymxr-multi exits the same: " + go.said());
        assertArrayEquals(java.out(), go.out(), "ymxr-multi writes the same bytes");
        assertEquals(steady(java.said()), steady(go.said()), "ymxr-multi reports the same");
        return java.out();
    }

    /**
     * The report a tool prints where it is not silenced.
     *
     * <p>Every other test here runs the tools with -silent, which reduces
     * the report to what the tool wrote and its notes. The rest of the
     * report is where a reader of a run finds its figures: the core's
     * bytes and the file's parts, what an image fixes and how many tunes
     * share it, the stub's patches, and what a binding came to. Those
     * drifted between the trees while every file they name matched byte
     * for byte, so this runs the same tools without the flag.
     *
     * <p>The progress lines are spaced by the clock and come out at
     * different rows, and steady drops those from both.
     */
    /**
     * A count of 1 reads in the singular, the same in both trees (tools.md
     * 1.9): a YM3! dump of one frame, packed at a unit of 1 so that its table
     * is one row, through the converters and the tools that read its tune
     * file, a set of that tune alone, and a check of that one dump.
     */
    @Test
    void aCountOfOneIsSingularInBothTrees() throws Exception {
        byte[] dump = new byte[4 + 14];
        System.arraycopy("YM3!".getBytes(StandardCharsets.US_ASCII), 0, dump, 0, 4);
        dump[4 + 7] = 0x3F;             // R7: every voice off
        dump[4 + 13] = (byte) 0xFF;     // R13 left as it is
        byte[] tune = both("ym-to-ymxr", dump, "-k1");
        both("ym-to-ymxs", dump);
        both("ymxr-bind", tune);
        both("ymxr-trace", tune);
        both("ymxr-sndh", tune);
        byte[] set = multiOf(List.of(tune));
        assertTrue(set.length > 0, "a set of one tune");
        List<String> said = new ArrayList<>();
        for (String[] call : new String[][] {{"ym-to-ymxr", "-k1"}, {"ym-to-ymxs"},
                {"ymxr-bind"}, {"ymxr-sndh"}}) {
            byte[] in = call[0].startsWith("ym-to") ? dump : tune;
            said.add(ran(Path.of("bin"), call[0], in,
                    Arrays.copyOfRange(call, 1, call.length)).said());
        }
        Path work = Files.createTempDirectory(scratch, "ymxr-parity");
        Path one = work.resolve("one.ym");
        Files.write(one, dump);
        Ran java = ran(Path.of("bin"), "ymxr-check", new byte[0], one.toString());
        Ran go = ran(built(), "ymxr-check", new byte[0], one.toString());
        assertEquals(java.exit(), go.exit(), "ymxr-check exits the same: " + go.said());
        assertArrayEquals(java.out(), go.out(), "ymxr-check writes the same bytes");
        assertEquals(steady(java.said()), steady(go.said()), "ymxr-check reports the same");
        said.add(java.said() + new String(java.out(), StandardCharsets.UTF_8));
        String all = String.join("\n", said);
        for (String line : List.of("30 columns of 1 row, 30 bytes",
                "ym-to-ymxr: 1 frame at 50 Hz, 0 sources", "ym-to-ymxs: YM3! \"\" by \"\", 1 row at",
                "1 row of 30 columns", "1 image of", "1 tune", "ymxr-sndh:", "1 subtune",
                "1 file to read", "1 dump, 0 wrong")) {
            assertTrue(all.contains(line), () -> "the reports read \"" + line + "\": " + all);
        }
    }

    @Test
    void theVerboseReportIsTheSameInBothTrees() throws Exception {
        byte[] dump = Files.readAllBytes(Path.of("ym/test/Turrican - world 4-3.ym"));
        byte[] structure = both("ym-to-ymxs", dump);
        byte[] tune = both("ym-to-ymxr", dump);
        both("ymxs-to-ymxr", structure);
        both("ymxs-to-sndh", structure);
        both("ymxs-to-sndh", structure, "-vbl");
        both("ymxs-to-prg", structure);
        both("ymxs-to-prg", structure, "-vbl");
        both("ymxs-to-prg", structure, "-raster", "-tc");
        both("ymxs-to-prg", structure, "-perf");
        both("ymxr-bind", tune);
        both("ymxr-trace", tune, "-r200");
        both("ymxr-check", dump);
        // The stub's two flag rows follow the core, so the plain core and
        // the one with the raster monitor in report different rows.
        both("ymxr-prg", both("ymxr-sndh", tune));
        both("ymxr-prg", both("ymxr-sndh", tune, "-raster", "-tOne", "-cTwo"), "-r2000");
    }

    /**
     * A set of subtunes reported, where the report has the most to say.
     *
     * <p>The tunes of one multi file are grouped by what an image fixes
     * once, the unit among it, so a set that agrees on those shares one
     * image and one that does not is split. Both cases are here: two tune
     * files packed at one unit, and two packed at two. The two packed
     * through rings of 900 and 300 bytes split until DTX3, whose image
     * leaves the ring to each table.
     */
    @Test
    void aSetOfSubtunesIsReportedTheSameInBothTrees() throws Exception {
        byte[] dump = Files.readAllBytes(dumps().get(0));
        byte[] one = both("ym-to-ymxr", dump, "-silent");
        byte[] two = both("ym-to-ymxr", dump, "-silent", "-k1");
        byte[] shared = multiOf(List.of(one, one));
        byte[] split = multiOf(List.of(one, two));
        // One image for the two that agree, and two for the two that do
        // not: the rows that say so are in the report alone.
        both("ymxr-prg", both("ymxr-sndh", shared, "-raster"));
        both("ymxr-prg", both("ymxr-sndh", split));
    }

    /**
     * A set's rings chosen for it (tools.md 4.7): through ymxr-multi under
     * each of its packing flags, and through ymxs-to-ymxr and ymxs-to-sndh
     * on a structure of two tunes. One file and one report in both trees.
     */
    @Test
    void aSetsRingsAreChosenTheSameInBothTrees() throws Exception {
        List<byte[]> tunes = new ArrayList<>();
        List<org.ymxs.YMXS.Tune> structures = new ArrayList<>();
        for (String name : List.of("Big - Samantha Fox Strip Poker 6.ym",
                "Turrican 2 - world completed 1.ym")) {
            byte[] dump = Files.readAllBytes(Path.of("ym", "test", name));
            tunes.add(both("ym-to-ymxr", dump, "-silent"));
            structures.add(org.ymxs.Text.read(new String(both("ym-to-ymxs", dump, "-silent"),
                    StandardCharsets.UTF_8)).tunes().get(0));
        }
        multiOf(tunes);
        multiOf(tunes, "-m480");
        multiOf(tunes, "-copies");
        multiOf(tunes, "-dtx6");
        multiOf(tunes, "-dtx6", "-m512");
        byte[] structure = org.ymxs.Text.write(new org.ymxs.YMXS.Multi(structures))
                .getBytes(StandardCharsets.UTF_8);
        both("ymxs-to-ymxr", structure);
        both("ymxs-to-sndh", structure, "-copies");
    }

    /** Every tool of the sixteen (tools.md 2), for a check that runs them
     *  all. `ymxr-check` was left out of this list while the comment over it
     *  read eleven. */
    private static final List<String> EVERY_TOOL = List.of("ym-to-ymxs",
            "ym-to-ymxr", "ymxs-to-ymxr", "ymxs-to-sndh", "ymxs-to-prg",
            "ymxr-bind", "ymxr-check", "ymxr-multi", "ymxr-sndh", "ymxr-prg",
            "ymxr-trace", "ymxr-layout", "ymxs-check", "ymxs-merge",
            "ymxs-json-to-csv", "ymxs-csv-to-json");

    /** The commands of YMXS among them (tools.md 22). */
    private static final List<String> SHARED = List.of("ym-to-ymxs", "ymxs-check",
            "ymxs-merge", "ymxs-json-to-csv", "ymxs-csv-to-json");

    /**
     * The shared cases of ym-to-ymxs in YMXS, through both trees: its
     * go/cases/check runs each case through a command and compares the exit
     * code, the output and the report.
     */
    @Test
    void theSharedCasesPassInBothTrees() throws Exception {
        Process make = new ProcessBuilder("go", "build", "-o", scratch + "/",
                "github.com/odipar/ymxs/go/cases/check").directory(Path.of("go").toFile())
                .redirectErrorStream(true).start();
        String said = new String(make.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertEquals(0, make.waitFor(), said);
        for (Path tree : List.of(built(), Path.of("bin"))) {
            Path tool = tree.resolve("ym-to-ymxs").toAbsolutePath();
            Process check = new ProcessBuilder(scratch.resolve("check").toString(),
                    tool.toString()).redirectErrorStream(true).start();
            String lines = new String(check.getInputStream().readAllBytes(),
                    StandardCharsets.UTF_8);
            assertEquals(0, check.waitFor(), tool + ":\n" + lines);
            assertTrue(lines.matches("check: \\d+ cases pass\n"), lines);
        }
    }

    /** ym-to-ymxr writes the file ym-to-ymxs and ymxs-to-ymxr write in
     *  turn, for each dump of ym/test and each repeat option. */
    @Test
    void theDirectConverterWritesTheFileOfTheTwoCommands() throws Exception {
        List<Callable<Void>> calls = new ArrayList<>();
        for (Path dump : dumps()) {
            byte[] in = Files.readAllBytes(dump);
            for (List<String> flags : List.of(List.of("-silent"), List.of("-silent", "-r"),
                    List.of("-silent", "-r1"))) {
                calls.add(() -> asTheTwoCommands(dump.getFileName().toString(), in, flags));
            }
        }
        run(calls);
    }

    /** The calls, four at once. */
    private static void run(List<Callable<Void>> calls) throws Exception {
        try (var threads = Executors.newFixedThreadPool(4)) {
            for (var ran : threads.invokeAll(calls)) {
                ran.get();
            }
        }
    }

    /**
     * The same for the inputs and options of the shared cases: a file of
     * the two commands, or the exit code and the line of ym-to-ymxs under
     * the name of ym-to-ymxr. The cases of another flag are left out.
     */
    @Test
    void theDirectConverterReadsTheSharedCasesAsTheTwoCommands() throws Exception {
        Process list = new ProcessBuilder("go", "list", "-m", "-f", "{{.Dir}}",
                "github.com/odipar/ymxs/go").directory(Path.of("go").toFile()).start();
        Path cases = Path.of(new String(list.getInputStream().readAllBytes(),
                StandardCharsets.UTF_8).strip()).resolve("cases");
        List<Callable<Void>> calls = new ArrayList<>();
        for (var one : new ObjectMapper().readTree(cases.resolve("cases.json").toFile())) {
            List<String> flags = new ArrayList<>();
            one.path("args").forEach(flag -> flags.add(flag.asText()));
            if (flags.stream().allMatch(flag -> flag.startsWith("-r") || flag.equals("-silent"))) {
                byte[] in = Files.readAllBytes(cases.resolve("input")
                        .resolve(one.path("input").asText()));
                calls.add(() -> asTheTwoCommands(one.path("name").asText(), in, flags));
            }
        }
        assertTrue(calls.size() > 50, "the cases read: " + calls.size());
        run(calls);
    }

    private static @Nullable Void asTheTwoCommands(String name, byte[] dump, List<String> flags)
            throws Exception {
        String at = name + " " + flags;
        Ran direct = same("ym-to-ymxr", dump, flags.toArray(new String[0]));
        Ran structure = ran(built(), "ym-to-ymxs", dump, flags.toArray(new String[0]));
        if (structure.exit() != 0) {
            assertEquals(structure.exit(), direct.exit(), at + ": " + direct.said());
            assertEquals(structure.said().replace("ym-to-ymxs: ", "ym-to-ymxr: "), direct.said(),
                    at + " is one line in both");
            assertEquals(0, direct.out().length, at + " leaves standard output empty");
            return null;
        }
        Ran file = ran(built(), "ymxs-to-ymxr", structure.out(), "-silent");
        assertEquals(file.exit(), direct.exit(), at + ": " + direct.said() + file.said());
        assertArrayEquals(file.out(), direct.out(), at + " is one file by both routes");
        return null;
    }

    private static Map<String, List<String>> section2() throws IOException {
        return Figures.rows(Files.readString(Path.of("doc", "tools.md")), "Command");
    }

    /** The flags of a tool's row: each it names, and those of each tool it
     *  names but those after {@code except}. */
    private static TreeSet<String> flagsOf(Map<String, List<String>> table, String tool) {
        var row = java.util.Objects.requireNonNull(table.get("`" + tool + "`"), tool);
        TreeSet<String> flags = new TreeSet<>(List.of("-silent", "-help"));
        Matcher named = Pattern.compile("`([^`]+)`(?: except ((?:`[^`]+`(?:, | and )?)+))?").matcher(row.getLast());
        while (named.find()) {
            String one = named.group(1);
            TreeSet<String> read = one.startsWith("-") ? new TreeSet<>(List.of(one))
                    : flagsOf(table, one);
            if (named.group(2) != null) {
                for (String left : named.group(2).split(", | and ")) {
                    String flag = left.strip().replace("`", "");
                    assertTrue(read.remove(flag), one + " has " + flag);
                }
            }
            flags.addAll(read);
        }
        return flags;
    }

    /**
     * Each tool's help, under each of its three names and after an
     * unknown flag: the text in go/help, or in YMXS for its five commands,
     * the same in both trees, an exit of 0, and a line a flag of the tool's
     * row of tools.md 2.
     */
    @Test
    void theHelpIsTheSameInBothTreesAndListsTheFlags() throws Exception {
        var table = section2();
        Pattern line = Pattern.compile("^  (-\\S+)", Pattern.MULTILINE);
        for (String tool : EVERY_TOOL) {
            byte[] text = SHARED.contains(tool) ? org.ymxs.tool.Help.text(tool)
                    : Files.readAllBytes(Path.of("go", "help", tool + ".txt"));
            for (List<String> flags : List.of(List.of("-help"), List.of("-h"),
                    List.of("--help"), List.of("-zz", "-h"))) {
                Ran ran = same(tool, new byte[0], flags.toArray(new String[0]));
                assertEquals(0, ran.exit(), tool + " " + flags + ": " + ran.said());
                assertArrayEquals(text, ran.out(), tool + " " + flags + " writes its help");
            }
            TreeSet<String> listed = new TreeSet<>();
            Matcher flag = line.matcher(new String(text, StandardCharsets.UTF_8));
            while (flag.find()) {
                listed.add(flag.group(1));
            }
            assertEquals(flagsOf(table, tool), listed, tool + "'s help lists the flags of tools.md 2");
        }
    }

    private static byte[] concat(byte[] first, byte[] second) {
        byte[] both = Arrays.copyOf(first, first.length + second.length);
        System.arraycopy(second, 0, both, first.length, second.length);
        return both;
    }

    /**
     * Two structures as one set, in both trees: named as files, or one
     * after another on standard input, each of the three tools that read a
     * structure writes the file it writes of the structure ymxs-merge
     * writes of the two. A file that is not JSON is an exit of 1 in both
     * trees, and the line names the file; the parser's message after it
     * is Jackson's in Java and encoding/json's in Go.
     */
    @Test
    void severalStructuresAreOneSetInBothTrees() throws Exception {
        List<Path> dumps = dumps();
        byte[] one = both("ym-to-ymxs", Files.readAllBytes(dumps.get(0)), "-silent");
        byte[] two = both("ym-to-ymxs", Files.readAllBytes(dumps.get(2)), "-silent");
        String first = Files.write(scratch.resolve("one.ymxs"), one).toString();
        String second = Files.write(scratch.resolve("two.ymxs"), two).toString();
        String wrong = Files.writeString(scratch.resolve("wrong.ymxs"), "not json").toString();
        byte[] merged = both("ymxs-merge", concat(one, two), "-silent");
        for (String tool : List.of("ymxs-to-ymxr", "ymxs-to-sndh", "ymxs-to-prg")) {
            byte[] set = both(tool, merged, "-silent");
            assertArrayEquals(set, both(tool, concat(one, two), "-silent"),
                    tool + " reads the structures on standard input as one set");
            assertArrayEquals(set, both(tool, new byte[0], "-silent", first, second),
                    tool + " reads the files named as one set");
            for (Path tree : List.of(Path.of("bin"), built())) {
                Ran bad = ran(tree, tool, new byte[0], "-silent", first, wrong);
                assertEquals(1, bad.exit(), tool + " reads text outside JSON: " + bad.said());
                assertTrue(bad.out().length == 0 && bad.said().startsWith(
                        tool + ": " + wrong + ": this is not JSON: "),
                        tool + " names the file: " + bad.said());
            }
        }
    }

    /**
     * A structure with a byte order mark at its start (YMXS, json.md 1.3,
     * csv.md 1.2), in both trees: each tool that reads one writes what it
     * writes without the mark, from standard input and from a file named,
     * and ymxs-check writes the text it read. A CSV file as a spreadsheet
     * saves it, with the mark, commas at the end of each line and carriage
     * returns, reads as the file it opened.
     */
    @Test
    void aFileASpreadsheetOrAnEditorSavedReadsTheSameInBothTrees() throws Exception {
        byte[] mark = "\uFEFF".getBytes(StandardCharsets.UTF_8);
        byte[] structure = json(YmxsTest.several());
        byte[] marked = concat(mark, structure);
        String named = Files.write(scratch.resolve("marked.ymxs"), marked).toString();
        for (String tool : List.of("ymxs-to-ymxr", "ymxs-to-sndh", "ymxs-to-prg")) {
            byte[] written = both(tool, structure, "-silent");
            assertTrue(written.length > 0, tool + " reads the structure");
            assertArrayEquals(written, both(tool, marked, "-silent"), tool + " skips the mark");
            assertArrayEquals(written, both(tool, new byte[0], "-silent", named),
                    tool + " skips the mark of a file named");
        }
        assertArrayEquals(both("ymxs-merge", structure, "-silent"),
                both("ymxs-merge", marked, "-silent"), "ymxs-merge skips the mark");
        assertArrayEquals(marked, both("ymxs-check", marked, "-silent"),
                "ymxs-check writes the text it read");
        byte[] csv = both("ymxs-json-to-csv", structure, "-silent");
        assertArrayEquals(csv, both("ymxs-json-to-csv", marked, "-silent"),
                "ymxs-json-to-csv skips the mark");
        String saved = new String(csv, StandardCharsets.UTF_8).replace("\n", ",,\r\n");
        assertArrayEquals(both("ymxs-csv-to-json", csv, "-silent"),
                both("ymxs-csv-to-json", concat(mark, saved.getBytes(StandardCharsets.UTF_8)),
                        "-silent"), "ymxs-csv-to-json reads the file a spreadsheet saved");
    }

    /**
     * The tune files named, and a multi file, linked by ymxr-sndh and
     * ymxr-prg in both trees. ymxr-prg reads ymxr-sndh's flags beside a
     * tune file, and writes the program of the SNDH file ymxr-sndh writes
     * with them; beside an SNDH file such a flag is a wrong call.
     */
    @Test
    void theTuneFilesNamedLinkTheSameInBothTrees() throws Exception {
        List<Path> dumps = dumps();
        byte[] one = both("ym-to-ymxr", Files.readAllBytes(dumps.get(0)), "-silent");
        byte[] two = both("ym-to-ymxr", Files.readAllBytes(dumps.get(2)), "-silent");
        String first = Files.write(scratch.resolve("one.ymxr"), one).toString();
        String second = Files.write(scratch.resolve("two.ymxr"), two).toString();
        byte[] multi = both("ymxr-multi", new byte[0], "-silent", first, second);
        String set = Files.write(scratch.resolve("set.ymxr"), multi).toString();
        byte[] sndh = both("ymxr-sndh", new byte[0], "-silent", "-lazy", first, second);
        assertArrayEquals(both("ymxr-prg", sndh, "-silent", "-r100"),
                both("ymxr-prg", new byte[0], "-silent", "-lazy", "-r100", first, second),
                "ymxr-prg links the tune files as ymxr-sndh does");
        assertArrayEquals(both("ymxr-prg", both("ymxr-sndh", one, "-silent", "-raster"), "-silent"),
                both("ymxr-prg", one, "-silent", "-raster"),
                "ymxr-prg links a tune file on standard input as ymxr-sndh does");
        both("ymxr-sndh", new byte[0], "-silent", set, first);
        both("ymxr-prg", multi, "-silent", "-tA set");
        Ran wrong = same("ymxr-prg", sndh, "-silent", "-lazy");
        assertEquals(2, wrong.exit(), wrong.said());
        assertTrue(wrong.said().contains("-lazy is a flag of a tune file or a multi file"),
                wrong.said());
    }

    /**
     * The tools this runs against the tools tools.md 2 lists. The list
     * here named ten while the comment over it read eleven, and the tool
     * left out, {@code ymxr-check}, was left out of the two checks below.
     */
    @Test
    void everyToolTheDocumentListsIsRunHere() throws Exception {
        assertEquals(new TreeSet<>(EVERY_TOOL.stream().map(tool -> "`" + tool + "`").toList()),
                new TreeSet<>(section2().keySet()));
    }

    @Test
    void anEmptyInputIsOneFaultInBothTrees() throws Exception {
        // The three tools whose input is YMXS's JSON form were left out of
        // this check: an empty text parsed to an absent format in that
        // tree's Java reader and to a text that is not JSON in its Go one,
        // and odipar/YMXS#58 reports the second in both. YMXS reads the
        // second from its 0.4.4 on, so the three read one here now.
        for (String tool : EVERY_TOOL) {
            Ran java = ran(Path.of("bin"), tool, new byte[0], "-silent");
            Ran go = ran(built(), tool, new byte[0], "-silent");
            assertTrue(java.exit() != 0, tool + " reads an empty input: "
                    + java.said());
            assertEquals(java.exit(), go.exit(), tool + " exits the same: "
                    + go.said());
            assertEquals(java.said(), go.said(), tool + " reports the same");
        }
    }

    @Test
    void anUnknownFlagIsOneFaultInBothTrees() throws Exception {
        for (String tool : EVERY_TOOL) {
            Ran java = ran(Path.of("bin"), tool, new byte[0], "-zz");
            Ran go = ran(built(), tool, new byte[0], "-zz");
            assertTrue(java.exit() != 0, tool + " reads -zz: " + java.said());
            assertEquals(java.exit(), go.exit(), tool + " exits the same: "
                    + go.said());
            assertEquals(java.said(), go.said(), tool + " reports the same");
        }
    }

    /** The record of every file of the binaries kit, from both trees:
     *  the four kinds of BINARIES.md 6 read the same. */
    @Test
    void everyFileOfTheBinariesKitRecordsTheSameInBothTrees() throws Exception {
        Path files = Path.of("doc", "conformance-binaries", "files");
        try (Stream<Path> found = Files.list(files)) {
            for (Path file : found.sorted().toList()) {
                byte[] record = both("ymxr-layout", Files.readAllBytes(file));
                assertArrayEquals(Files.readAllBytes(Path.of("doc", "conformance-binaries",
                        "records", file.getFileName() + ".jsonl")), record,
                        file + "'s record is the kit's");
            }
        }
    }

    /**
     * A file of the kit cut short, in both trees: cut one byte into each
     * part its record lists, and of the program inside its stub, before
     * any SNDH. Each cut records the same in both, the whole record or
     * the line of tools.md 9.7 where the record reads past the end.
     */
    @Test
    void aFileCutShortReadsTheSameInBothTrees() throws Exception {
        Path kit = Path.of("doc", "conformance-binaries");
        Pattern at = Pattern.compile("\"at\":(\\d+)");
        for (String name : List.of("two.snd", "two.prg")) {
            byte[] file = Files.readAllBytes(kit.resolve("files").resolve(name));
            TreeSet<Integer> cuts = new TreeSet<>();
            for (String line : Files.readAllLines(kit.resolve("records")
                    .resolve(name + ".jsonl"))) {
                Matcher part = at.matcher(line);
                if (part.find()) {
                    cuts.add(Integer.parseInt(part.group(1)) + 1);
                }
            }
            if (name.endsWith(".prg")) {
                cuts.add(1000);
            }
            for (int cut : cuts) {
                byte[] in = Arrays.copyOf(file, cut);
                Ran java = ran(Path.of("bin"), "ymxr-layout", in);
                Ran go = ran(built(), "ymxr-layout", in);
                String where = name + " cut at " + cut;
                assertTrue(java.exit() == 0 || java.said().contains(
                        "the record runs past the file's " + cut + " bytes"),
                        where + ": " + java.said());
                assertEquals(java.exit(), go.exit(), where + " exits the same: " + go.said());
                assertArrayEquals(java.out(), go.out(), where + " writes the same bytes");
                assertEquals(java.said(), go.said(), where + " reports the same");
            }
        }
    }

    /**
     * An SNDH file with a damaged byte in a tag: its name, the count, the
     * rate, and its text, which is Latin-1. Both trees report the same line
     * of BINARIES.md 4.5 or write the same file. The third case has a
     * composer with a letter past ASCII.
     */
    @Test
    void aDamagedTagReadsTheSameInBothTrees() throws Exception {
        byte[] file = both("ymxr-sndh", ran(Path.of("bin"), "ym-to-ymxr",
                Files.readAllBytes(dumps().get(0)), "-silent").out(), "-silent", "-cAnna");
        String tags = new String(file, StandardCharsets.ISO_8859_1);
        int count = tags.indexOf("##");
        Map<Integer, String> lines = new java.util.LinkedHashMap<>();
        lines.put(tags.indexOf("TITL"), "tag \u00ffITL at 16 is not one this reads");
        lines.put(count + 2, "the SNDH file's tags have no '##' subtune count");
        lines.put(tags.indexOf("Anna"), "");
        lines.put(tags.indexOf("TC", count) + 2, "the SNDH file's tags have no TC or !V rate");
        for (Map.Entry<Integer, String> one : lines.entrySet()) {
            byte[] wrong = file.clone();
            wrong[one.getKey()] = (byte) 0xFF;
            for (String tool : List.of("ymxr-layout", "ymxr-prg")) {
                Ran java = same(tool, wrong, "-silent");
                assertEquals(one.getValue().isEmpty() ? 0 : 1, java.exit(), java.said());
                assertTrue(java.said().contains(one.getValue()), java.said());
            }
        }
    }

    /** The longs of a file are unsigned: the most rows a program plays, and
     *  an offset past the end of a multi file. */
    @Test
    void aLongPastTheSignBitReadsTheSameInBothTrees() throws Exception {
        byte[] sndh = Files.readAllBytes(Path.of("doc", "conformance-binaries", "files",
                "two.snd"));
        byte[] prg = both("ymxr-prg", sndh, "-silent", "-r4294967295");
        assertTrue(new String(both("ymxr-layout", prg, "-silent"), StandardCharsets.US_ASCII)
                .contains("\"rows\":4294967295,"), "the most rows of tools.md 13.1");
        byte[] tune = ran(Path.of("bin"), "ym-to-ymxr", Files.readAllBytes(dumps().get(0)),
                "-silent").out();
        String name = Files.write(scratch.resolve("long.ymxr"), tune).toString();
        byte[] multi = both("ymxr-multi", new byte[0], "-silent", name);
        multi[Multi.INDEX_AT] = (byte) 0xFF;
        Ran java = same("ymxr-prg", multi, "-silent");
        assertEquals(1, java.exit(), java.said());
        assertTrue(java.said().contains("tune 1 is at 42781"), java.said());
    }

    /** A YM3 dump, which has no header: the two trees read the same
     *  fourteen vectors out of it. */
    @Test
    void aYm3DumpConvertsTheSameInBothTrees() throws Exception {
        byte[] data = new byte[4 + 14 * 40];
        System.arraycopy("YM3!".getBytes(StandardCharsets.US_ASCII), 0, data, 0, 4);
        for (int r = 0; r < 14; r++) {
            for (int frame = 0; frame < 40; frame++) {
                data[4 + r * 40 + frame] = (byte) ((r * 7 + frame * 3) & 0x0F);
            }
        }
        byte[] tune = both("ym-to-ymxr", data, "-silent");
        assertTrue(tune.length > 0, "a YM3 dump converts");
        both("ym-to-ymxs", data, "-silent");
        both("ymxr-check", data, "-silent");
    }

    @Test
    void aWrongInputIsWrongInBothTrees() throws Exception {
        byte[] nonsense = "not a file of any of these".getBytes();
        for (String tool : List.of("ym-to-ymxs", "ym-to-ymxr", "ymxs-to-ymxr",
                "ymxs-to-sndh", "ymxs-to-prg", "ymxr-bind", "ymxr-sndh", "ymxr-prg",
                "ymxr-trace", "ymxr-layout")) {
            Ran java = ran(Path.of("bin"), tool, nonsense, "-silent");
            Ran go = ran(built(), tool, nonsense, "-silent");
            assertEquals(1, java.exit(), tool + " reads no such input: " + java.said());
            assertEquals(java.exit(), go.exit(), tool + " exits the same: " + go.said());
            assertArrayEquals(java.out(), go.out(), tool + " writes the same bytes");
        }
    }

    /**
     * A frame rate the word at 6 cannot carry, in both trees. A YMXS rate
     * reaches 2,147,483,647 (YMXS, SPEC.md 1.3) and the word reads 1 to
     * 65,535, so a writer reports the rate rather than writing its low
     * sixteen bits; {@code WriterTest} reads the bound, and this reads the
     * two trees against each other, which no dump reaches, a dump's rate
     * being a word.
     */
    @Test
    void aRateThePlayerCannotReadIsOneFaultInBothTrees() throws Exception {
        byte[] fast = ("{\"format\":\"ymxs\",\"version\":3,\"tunes\":[{\"title\":\"fast\","
                + "\"composer\":\"\",\"writer\":\"t\",\"rate\":70000,\"rows\":2,"
                + "\"repeat\":0,\"sources\":[],\"registers\":{\"r0\":[1,2]}}]}")
                .getBytes(java.nio.charset.StandardCharsets.UTF_8);
        Ran java = ran(Path.of("bin"), "ymxs-to-ymxr", fast, "-silent");
        assertEquals(1, java.exit(), "the writer reports the rate: " + java.said());
        assertTrue(java.said().contains("a frame rate of 70000"),
                "the line names the rate: " + java.said());
        Ran go = ran(built(), "ymxs-to-ymxr", fast, "-silent");
        assertEquals(java.exit(), go.exit(), "both trees exit 1: " + go.said());
        assertEquals(steady(java.said()), steady(go.said()), "both write one line");
        assertEquals(0, java.out().length, "a fault leaves standard output empty");
    }

    /**
     * A tune file whose table is outside it, one whose table offset has
     * bit 31 set, and one whose table is another variant, read in both
     * trees. SPEC.md 3.3.4 has a line for each; the Java tree took the
     * bytes through the offset before any check, so a file written wrong
     * ended in the exception the copy threw where the Go tree reported the
     * line, and it read the offset at 12 signed, so its line wrote the
     * offset negative. {@link #aMappedTuneFileReadsTheSameInBothTrees}
     * reads a file cut inside its source index. The last is a table of
     * 33,554,432 rows, a gigabyte unpacked, which the reader reports from
     * the header (SPEC.md 3.3.3).
     */
    @Test
    void aFileWrittenWrongIsOneLineInBothTrees() throws Exception {
        byte[] dump = Files.readAllBytes(dumps().get(0));
        byte[] file = ran(Path.of("bin"), "ym-to-ymxr", dump, "-silent").out();
        int tableAt = Tune.getLong(file, Tune.TABLE_AT);
        byte[] far = file.clone();
        Tune.putLong(far, Tune.TABLE_AT, file.length + 8);
        byte[] high = file.clone();
        Tune.putLong(high, Tune.TABLE_AT, 0x80000000 | tableAt);
        byte[] variant = file.clone();
        variant[tableAt + 3] = 1;
        byte[] rows = file.clone();
        Tune.putLong(rows, tableAt + 4, 1 << 25);
        for (byte[] wrong : List.of(far, high, variant, rows)) {
            Ran java = ran(Path.of("bin"), "ymxr-trace", wrong, "-silent");
            Ran go = ran(built(), "ymxr-trace", wrong, "-silent");
            assertEquals(1, java.exit(), "the reader reports it: " + java.said());
            assertEquals(java.exit(), go.exit(), "both trees exit the same: " + go.said());
            assertEquals(steady(java.said()), steady(go.said()), "both write one line");
            assertEquals(0, java.out().length, "a file written wrong has no record");
        }
        Ran java = same("ymxr-bind", rows, "-silent");
        assertEquals(1, java.exit(), java.said());
        assertTrue(java.said().contains("the table is 33554432 rows, and a tune's table is"
                + " 1048768 at most"), java.said());
    }

    /**
     * An SNDH file with an offset past its end, as a damaged copy has: the
     * subtune table's, a bound tune's, and that of its image. Both trees
     * report the line of BINARIES.md 4.5 and write no program.
     */
    @Test
    void anSndhFileWithAnOffsetPastItsEndIsOneLineInBothTrees() throws Exception {
        byte[] file = Files.readAllBytes(Path.of("doc", "conformance-binaries", "files",
                "two.snd"));
        int core = Sndh.even(Tune.getWord(file, 2) + 2);
        int table = core + Tune.getLong(file, core + Sndh.CORE_TABLE_AT);
        int tune = core + Tune.getLong(file, table + 2);
        for (int at : List.of(core + Sndh.CORE_TABLE_AT, table + 2, tune + Bound.IMAGE_AT)) {
            byte[] wrong = file.clone();
            Tune.putLong(wrong, at, 0x00FFFFFE);
            Ran java = same("ymxr-prg", wrong, "-silent");
            if (at == tune + Bound.IMAGE_AT) {
                assertEquals(0, java.exit(), "the details leave out the length: " + java.said());
                continue;
            }
            assertEquals(1, java.exit(), "an offset past the end is an error: " + java.said());
            assertEquals(0, java.out().length, "an error leaves standard output empty");
            assertTrue(java.said().contains("the SNDH file's offsets run past its "
                    + file.length + " bytes"), java.said());
        }
    }

    /**
     * A tune file whose name is 32,767 bytes from its start, or records an
     * offset there: bits 7 to 4 of byte 10 are bits of that offset in the
     * tune file and marks in the bound tune (BINARIES.md 1.1), so the bound
     * tune is that of the file without the offset, its low 12 bits aside.
     */
    @Test
    void theNamesOffsetLeavesTheMarksOfABoundTuneClear() throws Exception {
        byte[] file = ran(Path.of("bin"), "ym-to-ymxr", Files.readAllBytes(dumps().get(0)),
                "-silent").out();
        byte[] near = file.clone();
        Tune.putWord(near, Tune.NAME_AT, 0x0FFF);
        byte[] far = file.clone();
        Tune.putWord(far, Tune.NAME_AT, 0x7FFF);
        assertArrayEquals(both("ymxr-bind", near, "-silent"), both("ymxr-bind", far, "-silent"),
                "the offset sets no mark");
    }

    /**
     * A tune file whose sources have bit 7 clear in the last row, as a
     * damaged copy has (SPEC.md 3.2.1). The model behind the warnings of
     * tools.md 12.6 ends such a source at its last row, so both trees write
     * the program.
     */
    @Test
    void aSourceWithoutAMarkerIsAProgramInBothTrees() throws Exception {
        byte[] file = ran(Path.of("bin"), "ym-to-ymxr", Files.readAllBytes(Path.of("ym", "test",
                "Turrican - world 4-3.ym")), "-silent").out();
        int index = Tune.indexAt(Tune.getWord(file, 4));
        int sources = TuneFile.read(file).sources().size();
        assertTrue(sources > 0, "the dump starts a source");
        for (int i = 0; i < sources; i++) {
            // a source of a dump is one column behind a header of 16 bytes
            int at = Tune.getLong(file, index + 4 * i) & ~Tune.COUNTED;
            file[at + 16 + Tune.getLong(file, at + 4) - 1] &= 0x7F;
        }
        Ran java = same("ymxr-prg", file, "-silent");
        assertEquals(0, java.exit(), java.said());
    }

    /**
     * {@code bin/ymxr-set} against the calls it replaces. The script
     * converts each dump, puts the tune files in one multi file, makes an
     * SNDH file around them and writes the program of the stub in front
     * of that, running the Go tools it builds (tools.md 16.6). The same
     * four calls through the Java tools write the same program, so the
     * set the script writes is the set README.md's four calls write.
     */
    @Test
    void theSetScriptWritesWhatItsFourCallsWrite() throws Exception {
        List<Path> two = dumps().subList(0, 2);
        List<byte[]> tunes = new ArrayList<>();
        for (Path dump : two) {
            tunes.add(both("ym-to-ymxr", Files.readAllBytes(dump), "-silent"));
        }
        byte[] multi = multiOf(tunes, "-silent");
        for (List<String> flags : List.of(List.of("-silent"), List.of("-silent", "-carried"))) {
            List<String> args = new ArrayList<>(flags);
            two.forEach(dump -> args.add(dump.toString()));
            Ran script = ran(Path.of("bin"), "ymxr-set", new byte[0], args.toArray(String[]::new));
            assertEquals(0, script.exit(), "the script runs: " + script.said());
            byte[] sndh = both("ymxr-sndh", multi, flags.toArray(String[]::new));
            assertArrayEquals(both("ymxr-prg", sndh, "-silent"), script.out(),
                    "the script writes the program the four calls write");
        }
    }
}
