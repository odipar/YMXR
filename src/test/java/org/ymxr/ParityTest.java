package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.dtx.Dtx;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;

/**
 * Compares the Java and the Go tools with each other, byte for byte. With the
 * same input, both must write the same file in every step: the tune file, the
 * bound tune, the SNDH file and the program.
 *
 * <p>The tests run the tools as a user does, with standard input and standard
 * output. They compare the output and the exit code, and also the report. A
 * report can have lines of progress, whose number depends on the time, so
 * these are removed first.
 *
 * <p>The tests are skipped if Go is not installed or if the Java tools are
 * not built. The test with the conformance kit of YMXS is skipped without a
 * checkout of YMXS.
 */
@Execution(ExecutionMode.CONCURRENT)
final class ParityTest {

    /** The directory for all files of these tests, which JUnit removes after
     *  the last one. */
    private static Path scratch;

    /** Where the Go tools are, which are built once for all tests. */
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

    /** The result of a run: the exit code, the output and the report. */
    private record Ran(int exit, byte[] out, String said) {
    }

    /** The locale of the runs, or null for that of the test. */
    private static final ThreadLocal<String> LOCALE = new ThreadLocal<>();

    /** Runs a tool of the tree in `where` with `in` as its input. */
    private static Ran ran(Path where, String tool, byte[] in, String... flags)
            throws IOException, InterruptedException {
        Path input = Files.createTempFile(scratch, "in", ".bin");
        Files.write(input, in);
        List<String> command = new ArrayList<>(List.of(where.resolve(tool).toString()));
        command.addAll(List.of(flags));
        Parallel.PROGRAMS.acquire();
        try {
            ProcessBuilder process = new ProcessBuilder(command).redirectInput(input.toFile());
            // the play scripts run this in place of the emulator. For the
            // TOS image any file is right, because this command ignores it
            process.environment().put("HATARI", "true");
            process.environment().put("TOS", "pom.xml");
            if (LOCALE.get() != null) {
                process.environment().put("LC_ALL", LOCALE.get());
            }
            Process ran = process.start();
            byte[] out = ran.getInputStream().readAllBytes();
            String said = new String(ran.getErrorStream().readAllBytes(),
                    StandardCharsets.UTF_8);
            return new Ran(ran.waitFor(), out, said);
        } finally {
            Parallel.PROGRAMS.release();
        }
    }

    /** A line of progress: one of the two labels, the count and the
     *  percentage. The pattern matches the whole line, so that it does not
     *  match a line of the report. */
    private static final Pattern PROGRESS = Pattern.compile(
            "^ {2}(packing the columns|read) \\d+ of \\d+ \\(\\d+%\\)$");

    /** The report without the lines of progress, whose number depends on the
     *  time. */
    private static String steady(String said) {
        return said.lines().filter(one -> !PROGRESS.matcher(one).matches())
                .reduce("", (a, b) -> a + b + "\n");
    }

    /** Makes the same call in both trees, which must have the same result,
     *  and returns the output. */
    private static byte[] both(String tool, byte[] in, String... flags) throws Exception {
        return same(tool, in, flags).out();
    }

    /** Makes the same call in both trees, which must have the same result,
     *  and returns the run of the Java tool. */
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
            assertArrayEquals(tune, both("ymxs-to-ymxr", structure, "-separate", "-silent"),
                    dump + ": the one call and the two stages write one file");
        }
    }

    /** DTX4: every dump, in one step with ym-to-ymxr and in two steps, which
     *  must be the same file. One dump with its report and a cap. Also the
     *  errors in the flags, with those for other tables (tools.md 3.2,
     *  4.9). */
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
        both("ym-to-ymxr", dump, "-dtx4", "-cap20");
        for (String wrong : List.of("-dtx8", "-dtx4x", "-capx", "-cap70000", "-copies", "-d2",
                "-pairs", "-extra5")) {
            assertEquals(2, same("ym-to-ymxr", dump, "-dtx4", wrong).exit(), wrong);
        }
    }

    /** DTX5: every dump, in one step with ym-to-ymxr and in two steps, which
     *  must be the same file. One dump with its report and a cap, and its
     *  SNDH file. Also the errors in the flags (tools.md 3.2, 4.9). */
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
        byte[] tune = both("ym-to-ymxr", dump, "-dtx5", "-cap20");
        assertEquals(org.dtx.Dtx.DTX5, TuneFile.read(tune).packed()[3], "the table is DTX5");
        both("ymxr-sndh", tune, "-silent");
        for (String wrong : List.of("-dtx8", "-dtx5x", "-copies", "-pairs", "-extra5")) {
            assertEquals(2, same("ym-to-ymxr", dump, "-dtx5", wrong).exit(), wrong);
        }
    }

    /** DTX6: every dump, in one step with ym-to-ymxr and in two steps, which
     *  must be the same file. One dump with its report, and its SNDH file.
     *  Then a tune of
     *  34 columns, whose period is 128 with a multiple of 2, and which cannot
     *  have a multiple of 4. Also the errors in the flags (tools.md 3.2, 4.9,
     *  4.10). */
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
        both("ymxr-sndh", tune, "-silent");
        byte[] mapped = json(ConformanceTest.mapped());
        assertEquals(34, TuneFile.read(both("ymxs-to-ymxr", mapped, "-dtx6", "-period2"))
                .table().columns(), "a tune of 34 columns");
        assertEquals(1, same("ymxs-to-ymxr", mapped, "-dtx6", "-period4").exit(),
                "a period of 136 rows or more does not divide 256");
        for (String wrong : List.of("-dtx8", "-dtx6x", "-m960", "-cap20", "-copies", "-pairs")) {
            assertEquals(2, same("ym-to-ymxr", dump, "-dtx6", wrong).exit(), wrong);
        }
    }

    /** DTX7: every dump with its report at unit 2, also in two steps, which
     *  must be the same file, and every dump but the two that need the most
     *  time at unit 1, the default. One dump at unit 1 in two steps, with a
     *  ring that is rounded, and through the tools that read or play it. Then
     *  a tune of 34 columns. Also the errors in the flags, of which one is a
     *  unit of 4 (tools.md 3.2, 4.9). */
    @Test
    void aDtx7TableIsTheSameInBothTrees() throws Exception {
        for (Path dump : dumps()) {
            byte[] bytes = Files.readAllBytes(dump);
            byte[] structure = both("ym-to-ymxs", bytes, "-silent");
            if (!dump.getFileName().toString().startsWith("DBA")) {
                both("ym-to-ymxr", bytes, "-dtx7");
            }
            byte[] tune = both("ym-to-ymxr", bytes, "-dtx7", "-k2");
            assertArrayEquals(tune, both("ymxs-to-ymxr", structure, "-dtx7", "-k2", "-silent"),
                    dump + ": the one call and the two stages write one DTX7 file");
        }
        byte[] dump = Files.readAllBytes(Path.of("ym/test/Turrican - world 4-3.ym"));
        byte[] structure = both("ym-to-ymxs", dump, "-silent");
        byte[] tune = both("ym-to-ymxr", dump, "-dtx7", "-silent");
        assertEquals(org.dtx.Dtx.DTX7, TuneFile.read(tune).packed()[3], "the table is DTX7");
        assertArrayEquals(tune, both("ymxs-to-ymxr", structure, "-dtx7"), "the two stages");
        assertEquals(96, Tune.payload(TuneFile.read(both("ym-to-ymxr", dump, "-dtx7", "-m100"))
                .packed()).ring(), "the multiple of 32 that is closest to 100");
        both("ymxr-check", dump, "-dtx7");
        both("ymxr-bind", tune);
        both("ymxr-trace", tune, "-r200");
        byte[] sndh = both("ymxr-sndh", tune);
        both("ymxr-layout", sndh);
        both("ymxr-prg", sndh);
        for (byte[] host : List.of(both("ymxr-bind", tune, "-host"),
                both("ymxr-sndh", tune, "-host"))) {
            assertTrue(new String(both("ymxr-layout", host), StandardCharsets.UTF_8)
                    .contains("\"variant\":7,"), "the variant of a file for a host");
        }
        byte[] mapped = json(ConformanceTest.mapped());
        assertEquals(34, TuneFile.read(both("ymxs-to-ymxr", mapped, "-dtx7")).table().columns(),
                "a tune of 34 columns");
        both("ymxs-to-sndh", mapped, "-dtx7");
        both("ymxs-to-prg", mapped, "-dtx7", "-perf");
        for (String wrong : List.of("-dtx8", "-dtx7x", "-k4", "-period2", "-cap20",
                "-copies")) {
            assertEquals(2, same("ym-to-ymxr", dump, "-dtx7", wrong).exit(), wrong);
            assertEquals(2, same("ymxs-to-ymxr", structure, "-dtx7", wrong).exit(), wrong);
        }
    }

    /** The image of DTX for one table, with one ring or two in a page. Its
     *  reader is the shorter one if the table is without the added match. */
    private static byte[] image(byte[] table, boolean pairs) {
        return org.dtx.Packager.packaged(List.of(table),
                new org.dtx.Packager.Reader(pairs, false)).image();
    }

    /** A DTX7 tune that has the player for itself, whose reader has two rings
     *  in a page up to a ring of 128 bytes (SPEC.md 3.3.3). The tools that
     *  pack a tune do this with -pairs, and those that write an SNDH file or
     *  a program of one tune by default, with the same table. For a set and
     *  for the other variants the flag is an error (tools.md 4.9). */
    @Test
    void aDtx7TuneWithItsPlayerIsTheSameInBothTrees() throws Exception {
        for (Path dump : dumps()) {
            byte[] bytes = Files.readAllBytes(dump);
            byte[] structure = both("ym-to-ymxs", bytes, "-silent");
            byte[] tune = both("ym-to-ymxr", bytes, "-dtx7", "-k2", "-pairs");
            assertArrayEquals(tune, both("ymxs-to-ymxr", structure, "-dtx7", "-k2", "-pairs"),
                    dump + ": the one call and the two stages write one file");
            byte[] table = TuneFile.read(tune).packed();
            byte[] sndh = both("ymxs-to-sndh", structure, "-dtx7", "-k2");
            assertTrue(contains(sndh, image(table, true)),
                    dump + ": the SNDH file has another image");
        }
        byte[] dump = Files.readAllBytes(Path.of("ym/test/Turrican - world 4-3.ym"));
        byte[] structure = both("ym-to-ymxs", dump, "-silent");
        for (int ring : new int[] {64, 96, 128, 160, 256}) {
            byte[] tune = both("ym-to-ymxr", dump, "-dtx7", "-m" + ring, "-pairs");
            byte[] plain = both("ym-to-ymxr", dump, "-dtx7", "-m" + ring, "-silent");
            assertEquals(ring, Tune.payload(TuneFile.read(tune).packed()).ring());
            if (ring > 128) {
                assertArrayEquals(plain, tune, ring + ": one ring in a page, and the same file");
            }
            both("ymxr-bind", tune);
            byte[] sndh = both("ymxr-sndh", tune);
            both("ymxr-layout", sndh);
            both("ymxr-prg", tune);
            both("ymxr-sndh", tune, "-host");
            both("ymxr-bind", tune, "-host");
        }
        both("ymxs-to-prg", structure, "-dtx7", "-perf");
        both("ymxr-check", dump, "-dtx7", "-pairs");
        assertEquals(2, same("ym-to-ymxr", dump, "-dtx3", "-pairs").exit(), "DTX3");
        assertEquals(2, same("ymxs-to-sndh", structure, "-dtx6", "-pairs").exit(), "DTX6");
        // one live column, for which one ring in a page needs fewer bytes
        byte[] one = ConversionTest.oneLive().getBytes(StandardCharsets.UTF_8);
        for (String ring : List.of("-m64", "-m128", "-k2")) {
            byte[] tune = both("ymxs-to-ymxr", one, "-dtx7", "-pairs", ring);
            assertTrue(contains(both("ymxs-to-sndh", one, "-dtx7", ring),
                    image(TuneFile.read(tune).packed(), false)), ring);
            both("ymxr-bind", tune);
        }
        byte[] set = concat(structure, structure);
        for (String tool : List.of("ymxs-to-ymxr", "ymxs-to-sndh")) {
            both(tool, set, "-dtx7");
            assertEquals(2, same(tool, set, "-dtx7", "-pairs").exit(), tool + ": a set");
        }
        for (String tool : List.of("ym-to-ymxr", "ymxr-check")) {
            assertEquals(2, same(tool, dump, "-dtx7", "-pairsx").exit(), tool);
        }
        assertEquals(2, same("ymxr-multi", new byte[0], "-dtx7", "-pairs", "one.ymxr").exit());
    }

    /** {@code -dD} in each tool that packs a table (tools.md 4.9): with more
     *  calls open at once than the default allows and with one, in DTX5 to
     *  DTX7, and in DTX3 and DTX4, which ignore the flag. Then the errors in
     *  the flag, and a wrong variant, which is not read as a depth. */
    @Test
    void theDepthIsTheSameInBothTrees() throws Exception {
        byte[] nested = ConversionTest.nested().getBytes(StandardCharsets.UTF_8);
        for (String flags : List.of("-dtx5 -m64", "-dtx6", "-dtx7 -m64", "-dtx7 -m64 -pairs",
                "-dtx7 -k2 -m64")) {
            byte[] deep = both("ymxs-to-ymxr", nested, (flags + " -d12").split(" "));
            byte[] flat = both("ymxs-to-ymxr", nested, (flags + " -d1").split(" "));
            assertTrue(depth(deep) > org.dtx.Dtx4.DEPTH && depth(deep) <= 12,
                    flags + " -d12: D is " + depth(deep));
            assertEquals(1, depth(flat), flags + " -d1");
            both("ymxr-bind", deep);
            both("ymxr-prg", both("ymxr-sndh", deep));
        }
        byte[] dump = Files.readAllBytes(Path.of("ym/test/Turrican - world 4-3.ym"));
        byte[] structure = both("ym-to-ymxs", dump, "-silent");
        for (String flags : List.of("-dtx3", "-dtx4", "-dtx5", "-dtx6", "-dtx7", "-dtx7 -pairs")) {
            String[] all = (flags + " -d1").split(" ");
            byte[] tune = both("ym-to-ymxr", dump, all);
            assertArrayEquals(tune, both("ymxs-to-ymxr", structure, all),
                    flags + ": the one call and the two stages write one file");
            both("ymxr-check", dump, all);
        }
        byte[] tune = both("ym-to-ymxr", dump, "-dtx7", "-pairs", "-d1", "-silent");
        byte[] sndh = both("ymxs-to-sndh", structure, "-dtx7", "-d1");
        assertTrue(contains(sndh, image(TuneFile.read(tune).packed(), true)),
                "the SNDH file has the image of the same table");
        both("ymxs-to-prg", structure, "-dtx7", "-d1");
        for (byte[] one : Multi.read(multiOf(List.of(tune, both("ym-to-ymxr", dump, "-silent")),
                "-dtx7", "-d1")).tunes()) {
            assertEquals(1, depth(one), "a tune of a set");
        }
        for (String tool : List.of("ym-to-ymxr", "ymxr-check", "ymxr-multi", "ymxs-to-ymxr",
                "ymxs-to-sndh", "ymxs-to-prg")) {
            for (String[] wrong : new String[][] {{"-d", "not a number: -d"},
                    {"-dx", "not a number: -dx"}, {"-d0", "the depth is 1 to 255, not 0"},
                    {"-d256", "the depth is 1 to 255, not 256"},
                    {"-dtx8", "not a flag of the tool: -dtx8"}}) {
                Ran ran = same(tool, tool.startsWith("ymxs") ? structure : dump, "-dtx7", wrong[0]);
                assertEquals(2, ran.exit(), tool + " " + wrong[0]);
                assertTrue(ran.said().contains(tool + ": " + wrong[1]), ran.said());
            }
        }
    }

    /** {@code -extraN} in each tool that packs a table (tools.md 4.9): 0 and
     *  the most, a shorter longest call at another unit and with two rings in
     *  a page, and DTX5, which ignores the flag. Then the errors in the
     *  flag. */
    @Test
    void theExtraBytesAreTheSameInBothTrees() throws Exception {
        byte[] dump = Files.readAllBytes(Path.of("ym/test/Digidrum preempt, built.ym"));
        byte[] structure = both("ym-to-ymxs", dump, "-silent");
        for (String flags : List.of("-extra0", "-extra1000", "-extra40 -k2 -pairs",
                "-dtx5 -extra40")) {
            String[] all = flags.split(" ");
            assertArrayEquals(both("ym-to-ymxr", dump, all),
                    both("ymxs-to-ymxr", structure, all),
                    flags + ": the one call and the two stages write one file");
        }
        both("ymxr-check", dump, "-extra40");
        both("ymxs-to-sndh", structure, "-extra40");
        both("ymxs-to-prg", structure, "-extra40");
        byte[] tune = both("ym-to-ymxr", dump, "-silent");
        multiOf(List.of(tune, both("ymxs-to-ymxr", json(ConformanceTest.mapped()))), "-extra40");
        for (String tool : List.of("ym-to-ymxr", "ymxr-check", "ymxr-multi", "ymxs-to-ymxr",
                "ymxs-to-sndh", "ymxs-to-prg")) {
            for (String[] wrong : new String[][] {{"-extra", "not a number: -extra"},
                    {"-extrax", "not a number: -extrax"},
                    {"-extra-1", "the extra is 0 to 1000 thousandths, not -1"},
                    {"-extra1001", "the extra is 0 to 1000 thousandths, not 1001"}}) {
                Ran ran = same(tool, tool.startsWith("ymxs") ? structure : dump, wrong[0]);
                assertEquals(2, ran.exit(), tool + " " + wrong[0]);
                assertTrue(ran.said().contains(tool + ": " + wrong[1]), ran.said());
            }
        }
    }

    /** The most calls that are open at once in the table of a tune file. */
    private static int depth(byte[] tune) {
        return Tune.payload(TuneFile.read(tune).packed()).depth();
    }

    /** Whether {@code file} has these bytes in it. */
    private static boolean contains(byte[] file, byte[] part) {
        for (int at = 0; at + part.length <= file.length; at++) {
            if (Arrays.equals(file, at, at + part.length, part, 0, part.length)) {
                return true;
            }
        }
        return false;
    }

    /** A timer above 125,000 ticks a second is an error of a tune (YMXS,
     *  SPEC.md 3.3.4). The direct conversion of a dump accepts it (tools.md
     *  5.1). Here Timer A counts 1 at the prescaler 4. */
    @Test
    void aDumpWithATimerAboveTheLimitConvertsDirectlyAlone() throws Exception {
        java.io.ByteArrayOutputStream dump = new java.io.ByteArrayOutputStream();
        dump.write("YM6!LeOnArD!".getBytes(StandardCharsets.US_ASCII));
        dump.write(java.nio.ByteBuffer.allocate(25).putInt(1).putInt(1).putShort((short) 0)
                .putInt(2_000_000).putShort((short) 50).putInt(0).putShort((short) 0).array());
        for (int value : new int[] {0, 16, 0, 0, 0, 0, 0x20, 0x38, 12, 0, 0, 0, 0, 255, 1, 0}) {
            dump.write(value);
        }
        assertEquals(0, same("ym-to-ymxr", dump.toByteArray(), "-silent").exit());
        byte[] structure = both("ym-to-ymxs", dump.toByteArray(), "-silent");
        Ran staged = same("ymxs-to-ymxr", structure, "-silent", "-separate");
        assertEquals(1, staged.exit(), staged.said());
        assertTrue(staged.said().contains("614400 ticks a second"), staged.said());
    }

    /** Tune files with a DTX7 table that a tune cannot have (SPEC.md 3.3.3).
     *  Both trees must report the same error. */
    @Test
    void aDtx7TableThatATuneCannotHaveIsTheSameErrorInBothTrees() throws Exception {
        for (Map.Entry<String, byte[]> one : ConversionTest.unplayable().entrySet()) {
            Ran java = same("ymxr-bind", one.getValue());
            assertEquals(1, java.exit(), java.said());
            assertTrue(java.said().contains(one.getKey()), java.said());
            assertEquals("standard input:\n  the tune file does not read: " + one.getKey()
                    + "\n", new String(both("ymxr-check", one.getValue()),
                    StandardCharsets.UTF_8));
        }
    }

    /** A dump with each multiple of the period in DTX3 to DTX6, with its
     *  report, in one step and in two steps. Also the errors in the flag
     *  (tools.md 3.2, 4.10). */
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
        byte[] tune = both("ym-to-ymxr", dump, "-dtx6", "-period2", "-silent");
        assertEquals(2, same("ymxr-sndh", tune, "-period2").exit(),
                "a tune file is packed already");
        for (String wrong : List.of("-period", "-periodx", "-period3", "-period8")) {
            assertEquals(2, same("ym-to-ymxr", dump, wrong).exit(), wrong);
            assertEquals(2, same("ymxs-to-ymxr", structure, wrong).exit(), wrong);
        }
    }

    /** Starts that rule 3(a) does not allow, for which the writer adds the
     *  reset of the place (SPEC.md 6). One of them only breaks the rule when
     *  the tune returns to its repeat row. The file and the report must be
     *  the same, with the warnings of the check. */
    @Test
    void aStartOutsideRule3aConvertsTheSameInBothTrees() throws Exception {
        byte[] structure = org.ymxs.Text.write(Version12.multi(YmxsTest.outsideRule3a()))
                .getBytes(StandardCharsets.UTF_8);
        assertTrue(both("ymxs-to-ymxr", structure).length > 0, "the structure converts");
    }

    /** A deferred start (SPEC.md 4.8): the tune file and its record, which
     *  has bit 3 of the control column as `deferred`. */
    @Test
    void aDeferredStartConvertsTheSameInBothTrees() throws Exception {
        byte[] structure = org.ymxs.Text.write(Version12.multi(YmxsTest.deferred()))
                .getBytes(StandardCharsets.UTF_8);
        byte[] tune = both("ymxs-to-ymxr", structure, "-silent");
        String record = new String(both("ymxr-trace", tune), StandardCharsets.UTF_8);
        assertTrue(record.contains("\"deferred\":true"), record);
        // the core with deferred starts, and the report with its name
        byte[] sndh = both("ymxr-sndh", tune, "-tDeferred");
        assertEquals(Sndh.CORE_PCREL | Sndh.CORE_DEFER, Tune.getWord(sndh,
                Sndh.even(Tune.getWord(sndh, 2) + 2) + Sndh.CORE_FLAGS_AT));
        both("ymxr-sndh", tune, "-raster", "-lean", "-abs");
        both("ymxr-prg", sndh, "-silent");
    }

    /** Sources with two and with three values in a row: the tune file, the
     *  SNDH file and the program. */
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

    /** A sample at two volumes. It is one source where that saves bytes, and
     *  with -share, and two sources with -separate. */
    @Test
    void theVolumesOfASampleShareOneSourceInBothTrees() throws Exception {
        byte[] small = structure(ShareTest.volumes());
        assertEquals(2, TuneFile.read(both("ymxs-to-ymxr", small)).sources().size());
        assertEquals(1, TuneFile.read(both("ymxs-to-ymxr", small, "-share")).sources().size());
        both("ymxs-to-sndh", small, "-share");
        org.ymxs.YMXS.Tune one = ShareTest.drums(9_000, ShareTest.ONE);
        byte[] large = structure(one);
        assertEquals(1, TuneFile.read(both("ymxs-to-ymxr", large)).sources().size());
        assertEquals(2, TuneFile.read(both("ymxs-to-ymxr", large, "-separate")).sources()
                .size());
        // 9,000 bytes are more than the lookups of a linked player, and less
        // than those of a buffered or a complete one
        byte[] linked = both("ymxs-to-sndh", large);
        assertArrayEquals(both("ymxs-to-sndh", large, "-share", "-silent"), linked);
        for (String player : List.of("-buffered", "-carried")) {
            assertArrayEquals(both("ymxs-to-sndh", large, player, "-separate", "-silent"),
                    both("ymxs-to-sndh", large, player), player);
        }
        both("ymxs-to-prg", large);
        assertArrayEquals(both("ymxs-to-prg", large, "-fill", "-separate", "-silent"),
                both("ymxs-to-prg", large, "-fill"), "-fill");
        both("ymxs-to-prg", large, "-fill", "-share");
        byte[] set = structure(one, ShareTest.volumes(), ShareTest.drums(9_000,
                ShareTest.THREE));
        both("ymxs-to-ymxr", set);
        both("ymxs-to-ymxr", set, "-m64");
        both("ymxs-to-sndh", set, "-separate");
    }

    /** These tunes as JSON. */
    private static byte[] structure(org.ymxs.YMXS.Tune... tunes) {
        return org.ymxs.Text.write(new org.ymxs.YMXS.Multi(List.of(tunes)))
                .getBytes(StandardCharsets.UTF_8);
    }

    /** The tune as JSON, which is the input of the tools that read a
     *  structure. */
    private static byte[] json(Version12.Tune tune) {
        return org.ymxs.Text.write(Version12.multi(tune)).getBytes(StandardCharsets.UTF_8);
    }

    /**
     * Mappings: fades, the return to the identity, padding, counted sources
     * with keys of a whole byte, and effects that only use the identity. It
     * compares the file, the record, the check and the report. A tune with
     * lookups must have version 10, and the others version 9.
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
            assertEquals("standard input: the source, mapping and cut numbers pass the check\n",
                    new String(both("ymxr-check", tune), StandardCharsets.UTF_8));
        }
        byte[] sampled = both("ymxs-to-ymxr", json(YmxsTest.sampled()), "-silent");
        assertTrue(TuneFile.read(sampled).counted().get(0), "the sample is counted");
        // An effect that only uses the identity has a mapping column with the
        // value 0 in all rows.
        byte[] beside = both("ymxs-to-ymxr", json(YmxsTest.identityBeside()), "-silent");
        byte[] column = TuneFile.read(beside).table().column(Columns.MAPPING + 1);
        assertArrayEquals(new byte[column.length], column, "effect 1's mapping column");
    }

    /**
     * The mapped tune of the conformance kit: both must write the file and
     * the record of the kit, byte for byte. The SNDH file must have a core
     * with deferred starts and lookups (BINARIES.md 2.1).
     */
    @Test
    void theKitsMappedTuneConvertsAndReadsTheSameInBothTrees() throws Exception {
        byte[] kit = Files.readAllBytes(ConformanceTest.TUNES.resolve("mapped.ymxr"));
        assertArrayEquals(kit, both("ymxs-to-ymxr", json(ConformanceTest.mapped()), "-dtx3", "-silent"),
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
     * The list of pages after the transformation block of a bound tune
     * (BINARIES.md 1.1, SPEC.md 3.4.4), for the mapped tune of the kit, the
     * fade, and a mapped tune with deferred starts. The tune of the kit has
     * eleven pages, of which six are for effect 0. Its SNDH file has the page
     * area after the core: the field at 36 has its offset, and the subtune
     * table comes after it (3.1).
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
        // the transformations have 11 bytes, for each of the 4 pairs of an
        // effect and a form, and a page has 256 bytes
        assertEquals(4 * 11 + 256 * pages + Sndh.PAGE_SPAN, area, "the kit's page area");
        assertEquals(Sndh.even(Sndh.even(length) + area),
                Tune.getLong(sndh, core + Sndh.CORE_TABLE_AT), "the subtune table past it");
    }

    /**
     * A timer whose rate at the repeat row differs from that after the last
     * row (SPEC.md rule 4(e)). The cases are: a count of 100 at the repeat
     * row and 90 in the last row, the same with the select, a timer that the
     * last row stops, a deferred start that is still waiting when the tune
     * repeats, a deferred start in the last row, and a tune in which the
     * rates are equal. The tune file and the record must be the same. In the
     * record of the first case, the frame that reads the repeat row for the
     * second time must have count 100.
     */
    @Test
    void aRateAtTheRepeatRowConvertsTheSameInBothTrees() throws Exception {
        byte[] tune = both("ymxs-to-ymxr", json(YmxsTest.repeatCount()), "-dtx3", "-silent");
        String[] record = new String(both("ymxr-trace", tune), StandardCharsets.US_ASCII)
                .split("\n");
        // Unit 2 adds an empty row before row 1, so that the repeat row is
        // row 2 of four. It is read again in frame 4, which is line 5 of the
        // record.
        assertEquals(7, record.length, String.join("\n", record));
        assertTrue(record[5].contains("\"select\":1,\"count\":100,"), record[5]);
        for (Version12.Tune one : List.of(YmxsTest.repeatSelect(),
                YmxsTest.repeatCounting(), YmxsTest.repeatPending(),
                YmxsTest.repeatDeferred(), YmxsTest.repeatAgrees())) {
            both("ymxr-trace", both("ymxs-to-ymxr", json(one)));
        }
    }

    /**
     * The fade through the tools for binding, layout, multi files, SNDH files
     * and programs, with their reports. A set of the fade and a dump needs
     * two images, for thirty and for thirty-four columns, and a core with
     * lookups (BINARIES.md 1.4, 2.1).
     */
    @Test
    void theFadeBindsTheSameInBothTrees() throws Exception {
        byte[] structure = json(YmxsTest.fade());
        byte[] tune = both("ymxs-to-ymxr", structure, "-dtx3", "-silent");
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
        byte[] dump = both("ym-to-ymxr", Files.readAllBytes(dumps().get(0)), "-dtx3", "-silent");
        byte[] multi = multiOf(List.of(tune, dump), "-dtx3");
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
            assertTrue(said.contains("; the lookup in: a subtune maps a value, cuts a source,"
                            + " copies from frame or uses a pitch target\n")
                    && said.contains("the images: 1 image of "), said);
            assertEquals(in == multi, said.contains("the front: 250 bytes, which writes the"
                    + " period of the subtune into its reader at init\n"), said);
            both("ymxr-prg", sndh);
            String layout = new String(both("ymxr-layout", sndh), StandardCharsets.US_ASCII);
            assertTrue(layout.contains("\"version\":10,") && layout.contains("\"binds\":"
                    + Bound.PITCH_CUT + ","), layout);
        }
        for (String tool : List.of("ymxs-to-sndh", "ymxs-to-prg")) {
            Ran ran = same(tool, structure);
            assertEquals(0, ran.exit(), ran.said());
        }
    }

    /**
     * How far the ticks can read, counted from field 26 of the descriptor
     * (BINARIES.md 2.1). The shorter source can be read through the program
     * counter. The longer one needs absolute addresses, and with -pcrel both
     * tools must report the same error.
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
                + " lookup in: a subtune maps a value, cuts a source, copies from frame or uses a"
                + " pitch target\n"),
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
     * A set that is too large for the ticks has a room that they can reach
     * (BINARIES.md 3.5). The largest subtunes stay where they are, and init
     * copies the others into the room, which has the size of the largest of
     * them. With absolute addresses the set does not need a room or a front.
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
     * A set with tables of three variants has a reader for each. The front
     * writes the period of the subtune into the reader that it uses
     * (BINARIES.md 3.5).
     */
    @Test
    void aSetOfThreeVariantsHasAReaderOfEachInBothTrees() throws Exception {
        List<String> files = new ArrayList<>();
        byte[] dump = Files.readAllBytes(Path.of("ym/test/Turrican - world 4-3.ym"));
        for (String variant : List.of("-dtx4", "-dtx6", "-dtx7")) {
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
            assertEquals(i < 2 ? 4 : i < 4 ? 6 : 7, sndh[reader + Bound.FORMAT_AT + 3],
                    "the variant");
        }
        assertEquals(3, readers.size());
        both("ymxr-layout", sndh);
    }

    /**
     * Two unusual offsets that both trees must treat in the same way: one
     * that points into the index of the transformations, which is allowed and
     * copied, and a negative offset of the block in a bound tune, which
     * layout reads as a signed number (SPEC.md 3.3.4; BINARIES.md 1.1, 1.2).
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

    /** The size of the image of the reader in a report of ymxr-bind. */
    private static int imageBytes(String said) {
        Matcher row = Pattern.compile("(?m)^  the reader's image +at \\d+, (\\d+) bytes$")
                .matcher(said);
        assertTrue(row.find(), said);
        return Integer.parseInt(row.group(1));
    }

    /** The report of ymxr-bind for two tunes with sources, four-timers and
     *  DBA 2: the image runs from its offset to the end of the bound tune,
     *  and the sources from source 1 to the image. Also the layout of the
     *  counted tune of the kit, in which bit 31 of the index entry of source
     *  1 is set. */
    @Test
    void theBindersReportAndTheCountedSourcesReadTheSameInBothTrees() throws Exception {
        byte[] fourTimers = Files.readAllBytes(Path.of("doc/conformance/tunes/four-timers.ymxr"));
        String said = steady(same("ymxr-bind", fourTimers).said());
        assertTrue(said.contains("  the reader's image     at 184, 2876 bytes\n")
                && said.contains("  the source tables      5 of 140 bytes\n"), said);
        byte[] dba = both("ym-to-ymxr", Files.readAllBytes(Path.of("ym/test/DBA 2.ym")),
                "-silent");
        // two tunes of version 15 and 16 without mappings and cuts: their bound
        // tunes have version 9
        byte[] claims = Files.readAllBytes(Path.of("doc/conformance/tunes/claims.ymxr"));
        byte[] starts = Files.readAllBytes(Path.of("doc/conformance/tunes/sync-starts.ymxr"));
        for (byte[] tune : List.of(fourTimers, dba, claims, starts)) {
            Ran bind = same("ymxr-bind", tune);
            byte[] bound = bind.out();
            int image = Tune.getLong(bound, Bound.IMAGE_AT);
            assertEquals(bound.length - image, imageBytes(bind.said()), bind.said());
            assertFalse(bind.said().contains("the transformations"), bind.said());
            int sources = TuneFile.read(tune).sources().size();
            assertTrue(sources > 0, "a tune with sources");
            assertTrue(steady(bind.said()).contains("  the source tables      " + sources
                    + " of " + Report.count(image - Tune.getLong(bound, Bound.INDEX_AT),
                            "byte", "bytes") + "\n"), bind.said());
        }
        // the same with a counted source 1, and without a source
        for (String parts : List.of("""
                "sources":[{"name":"","repeat":0,"values":[1,2]}],"timerA":{"source":[1,1],
                "target":[0,0],"prescaler":[200,200],"count":[100,100]},""", """
                "sources":[],""")) {
            byte[] tune = both("ymxs-to-ymxr", ("""
                    {"format":"ymxs","version":15,"tunes":[{"title":"","composer":"","writer":"",
                    "rate":50,"rows":2,"repeat":0,""" + parts + """
                    "transformations":[],"registers":{},"syncs":{"b":[1,1]}}]}
                    """).getBytes(StandardCharsets.UTF_8), "-silent");
            Ran bind = same("ymxr-bind", tune);
            assertEquals(bind.out().length - Tune.getLong(bind.out(), Bound.IMAGE_AT),
                    imageBytes(bind.said()), bind.said());
            assertFalse(bind.said().contains("the transformations"), bind.said());
        }
        byte[] counted = both("ymxr-bind",
                Files.readAllBytes(Path.of("doc/conformance/tunes/counted.ymxr")), "-silent");
        int first = Tune.getLong(counted, Bound.INDEX_AT);
        assertTrue(first < 0, "source 1 of counted.ymxr is counted");
        String record = new String(both("ymxr-layout", counted), StandardCharsets.US_ASCII);
        assertTrue(record.contains("{\"part\":\"source\",\"number\":1,\"at\":"
                + (first & ~Tune.COUNTED) + "}\n") && !record.contains("\"at\":-"), record);
    }

    /** The YMXS checkout with the conformance kit, in the version of pom.xml.
     *  It is the directory in YMXS_REPO, or ../YMXS by default. */
    private static Path ymxsRepo() {
        String named = System.getenv("YMXS_REPO");
        return Path.of(named == null || named.isEmpty() ? "../YMXS" : named);
    }

    /**
     * Every tune of the YMXS conformance kit: the file or the error, the exit
     * code, the record and the check. YMXR cannot convert two of them. The
     * tune with transformations uses a mapping before the last value of
     * setVoiceB (SPEC.md 6.5). The tune with syncs starts a target of a sync
     * through a transformation, which rule 2(k) does not allow yet (8.10).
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
     * For a mapping that is not supported, both must report the same line,
     * with the row of the original structure, and exit code 1 (SPEC.md 6.5).
     * In version 12 a remap of a timer that no row starts has no effect
     * (YMXS, json.md 6.8). A tune with 127 of these and one real remap on
     * Timer A therefore needs only one transformation, and must be converted.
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
     * Version 11, with cuts (SPEC.md 1.11, 3.1.3, 3.3.4, 3.5, 6.4, 6.5,
     * section 8; BINARIES.md 0, 1; doc/LINKER.md):
     *
     * <ul>
     * <li>the two tunes of the kit with cuts, converted and read back
     * <li>a recut of an effect that does not run, which is left out
     * <li>files of version 11 with errors, and the lines of the check about
     *     cut columns
     * <li>the bound tune, the layout and the multi file
     * <li>too many cuts for a cut column, and sources with too many rows: a
     *     cut or counted source for the counted handler, and one of two or
     *     three columns with more than 65,534 rows
     * <li>the SNDH file of each, whose core has the blocks that the rows need
     * </ul>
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
        // the blocks that the linker keeps for a cut, according to the rows
        both("ymxr-sndh", LinkTest.cutAlone(), "-silent");
        both("ymxr-sndh", LinkTest.recut(false), "-silent");
        both("ymxr-sndh", LinkTest.recut(true), "-silent");
        for (int columns = 1; columns <= 3; columns++) {
            both("ymxr-sndh", LinkTest.oneRow(columns), "-silent");
        }
        for (byte[] file : TickedTest.files("recut-remap.json")) {
            both("ymxr-sndh", file, "-silent");
        }
        // with the ring also a source that plays once, in one tune and in a
        // set of which another tune has the cut
        List<byte[]> once = TickedTest.files("once-and-cuts.json");
        both("ymxr-sndh", once.getFirst(), "-silent", "-buffered");
        both("ymxr-sndh", multiOf(once.subList(1, 3)), "-silent", "-buffered");
        for (java.util.Map.Entry<String, byte[]> one : CutTest.wrong().entrySet()) {
            Ran java = same("ymxr-trace", one.getValue());
            assertEquals(1, java.exit(), java.said());
            assertTrue(java.said().contains("no record: " + one.getKey() + "\n"),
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
     * Version 12: a tune with copy from frame, converted and read back, with
     * its record, its check, its bound tune and its SNDH file. Also files of
     * version 12 with errors, and the message about copy from frame through a
     * transformation (SPEC.md 3.1.7, 3.3.4, 3.3.5, rule 2(j), 2.1.5;
     * BINARIES.md 1.2).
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
            assertTrue(java.said().contains("no record: " + one.getKey() + "\n"),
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
     * Version 15: a tune with sync lengths, converted, read, checked, bound
     * and written as an SNDH file (SPEC.md 1.12.2, 3.3.5; BINARIES.md 1.2).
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
     * Version 13: a tune with a sync, converted and read back, with its
     * record, its check, its bound tune and its SNDH file. Also files of
     * version 13 with errors, and a tune that only syncs at a frame (SPEC.md
     * 1.12, 3.3.4, 3.3.5; BINARIES.md 1.2).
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
            assertTrue(java.said().contains("no record: " + one.getKey() + "\n"),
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
        for (String one : SyncTest.cutsAfterASync().values()) {
            same("ymxs-to-ymxr", one.getBytes(StandardCharsets.UTF_8), "-silent");
            same("ymxs-to-ymxr", one.getBytes(StandardCharsets.UTF_8), "-dtx3", "-silent");
        }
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

    /** The check of a tune file with starts that rule 3(a) does not allow,
     *  and of the file that this writer makes for them. */
    @Test
    void aTuneFileChecksTheSameInBothTrees() throws Exception {
        both("ymxr-check", PlacesTest.outsideRule3a());
        byte[] tune = both("ym-to-ymxr", Files.readAllBytes(Path.of("ym/test/DBA 2.ym")),
                "-silent");
        assertEquals("standard input: the source, mapping and cut numbers pass the check\n",
                new String(both("ymxr-check", tune), StandardCharsets.UTF_8));
    }

    /**
     * Version 10: files, records, the errors for damaged files, and the check
     * of the mappings. Then a multi file with its layout, and SNDH files and
     * programs with deferred starts and lookups, also with the raster
     * monitor, and with sources that are close to and far from the handlers
     * (BINARIES.md 2.1).
     */
    @Test
    void aMappedTuneFileReadsTheSameInBothTrees() throws Exception {
        byte[] mapped = BuiltTunes.mapped().file();
        String record = new String(both("ymxr-trace", mapped), StandardCharsets.US_ASCII);
        assertTrue(record.contains("\"transformations\":[[") && record.contains("\"mapping\":"),
                record);
        both("ymxr-trace", mapped, "-r200");
        assertEquals("standard input: the source, mapping and cut numbers pass the check\n",
                new String(both("ymxr-check", mapped), StandardCharsets.UTF_8));
        for (java.util.Map.Entry<String, byte[]> one : MappedTest.wrong().entrySet()) {
            Ran java = same("ymxr-trace", one.getValue());
            assertEquals(1, java.exit(), java.said());
            assertTrue(java.said().contains("no record: " + one.getKey() + "\n"),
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
        byte[] dump = both("ym-to-ymxr", Files.readAllBytes(dumps().get(0)), "-dtx3", "-silent");
        assertEquals(Tune.VERSION, Tune.getWord(multiOf(List.of(mapped)), 4), "a set of one");
        byte[] multi = multiOf(List.of(dump, mapped), "-dtx3");
        assertEquals(Tune.VERSION, Tune.getWord(multi, 4), "a set with a mapped tune");
        multiOf(List.of(dump, mapped), "-dtx3", "-m480");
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

    /**
     * Versions 17 and 18: tunes with pitch sources. Their records and checks,
     * their bound tunes and host tunes with the layouts, and a multi file with a
     * tune that does not have one. Then the lines of the check, the errors of a
     * pitch block, and files that end inside it (SPEC.md 3.3.4, 3.7, 6.4, 7;
     * BINARIES.md 1, 6).
     */
    @Test
    void aTuneWithPitchSourcesReadsTheSameInBothTrees() throws Exception {
        List<byte[]> tunes = List.of(BuiltTunes.pitchFile(BuiltTunes.pitched()),
                BuiltTunes.pitchFile(BuiltTunes.pitchedCut()));
        byte[] parts = BuiltTunes.pitchFile(BuiltTunes.pitchedParts());
        for (byte[] tune : List.of(tunes.getFirst(), tunes.getLast(), parts)) {
            String record = new String(both("ymxr-trace", tune), StandardCharsets.US_ASCII);
            assertTrue(record.contains("\"pairs\":[{") && record.contains("\"note\":"), record);
            assertEquals("standard input: the source, mapping, cut and pitch numbers pass the"
                    + " check\n", new String(both("ymxr-check", tune), StandardCharsets.UTF_8));
            for (String[] flags : new String[][] {{}, {"-lazy", "-restore2"}, {"-host"}}) {
                String layout = new String(both("ymxr-layout", both("ymxr-bind", tune, flags)),
                        StandardCharsets.US_ASCII);
                assertTrue(layout.contains("{\"part\":\"pitch\","), layout);
            }
        }
        byte[] multi = pitchSet(tunes);
        assertEquals(Bound.PITCH, Tune.getWord(multi, 4), "a set with a pitch source");
        both("ymxr-layout", multi);
        multi = pitchSet(List.of(tunes.getFirst(), parts));
        assertEquals(Bound.PITCH_CUT, Tune.getWord(multi, 4), "a set with a cut of one");
        both("ymxr-layout", multi);
        for (Map.Entry<List<String>, byte[]> one : PitchCheckTest.wrong().entrySet()) {
            assertEquals("standard input:\n  " + String.join("\n  ", one.getKey()) + "\n",
                    new String(both("ymxr-check", one.getValue()), StandardCharsets.UTF_8));
        }
        byte[] file = tunes.getFirst();
        int block = Tune.getLong(file, Tune.PITCH_AT);
        List<byte[]> wrong = new ArrayList<>(List.of(
                with(file, Tune.PITCH_AT, 0x7F), with(file, Tune.PITCH_AT + 3, 1),
                with(file, block, 0xFF), with(file, block + 4, 0xFF), with(file, block + 7, 1),
                with(file, block + 17, 100), with(file, block + Pitch.HEAD, 4),
                with(file, block + Pitch.HEAD + 1, 9), with(file, block + Pitch.HEAD + 2, 4),
                with(file, block + Pitch.HEAD + 3, 1), with(file, block + Pitch.HEAD + 4, 0xFF),
                with(file, block + Pitch.HEAD + 7, 0)));
        for (int bytes : new int[] {1, Pitch.HEAD - 1, Pitch.HEAD + 9, Pitch.HEAD + 33}) {
            wrong.add(Arrays.copyOf(file, block + bytes));
        }
        wrong.add(with(parts, 5, Tune.PITCH));
        wrong.add(with(parts, Tune.getLong(parts, Tune.PITCH_AT) + Pitch.HEAD + 6, 0x10));
        for (byte[] one : wrong) {
            Ran java = same("ymxr-trace", one);
            assertEquals(1, java.exit(), java.said());
            assertTrue(java.said().contains("no record: "), java.said());
        }
        byte[] bound = both("ymxr-bind", file, "-silent");
        int at = Tune.getLong(bound, Bound.PITCH_AT);
        for (byte[] one : List.of(with(bound, Bound.PITCH_AT, 0x7F),
                Arrays.copyOf(bound, at + Bound.PITCH_SIZE_AT),
                Arrays.copyOf(bound, at + Pitch.HEAD))) {
            same("ymxr-layout", one);
        }
    }

    /** The multi file of a dump and these tunes, with the same packing. */
    private static byte[] pitchSet(List<byte[]> tunes) throws Exception {
        List<byte[]> set = new ArrayList<>(List.of(both("ym-to-ymxr",
                Files.readAllBytes(dumps().get(0)), "-dtx7", "-silent")));
        set.addAll(tunes);
        return multiOf(set);
    }

    /** Structures with a cut, a deferred start, a level part or a shape part
     *  on a pitch target: the files of versions 17 and 18, the warnings, and
     *  four errors. */
    @Test
    void aRandomTuneWithPitchSourcesConvertsTheSameInBothTrees() throws Exception {
        for (int seed : new int[] {3, 8, 138, 161, 1541}) {
            byte[] structure = structure(PitchTunesTest.randomTune(seed));
            Ran made = same("ymxs-to-ymxr", structure);
            assertEquals(0, made.exit(), made.said());
            assertEquals(seed == 3 ? Tune.PITCH : Tune.PITCH_CUT,
                    TuneFile.read(made.out()).version(), "tune " + seed);
            assertEquals(seed > 138, made.said().contains(
                    " can still wait, and Timer B plays on"), made.said());
        }
        for (Map.Entry<Integer, String> one : Map.of(
                93, "row 22: copy from frame starts deferred and reads R2",
                107, "row 5: Timer A changes the note while the start of row 4 can still wait",
                530, "with detune 2, detune 2, through transformation 4, part 2, where it is"
                        + " above it",
                843, "row 1: Timer D changes the shape part while the start of row 20 can still"
                        + " wait").entrySet()) {
            Ran wrong = same("ymxs-to-ymxr", structure(PitchTunesTest.randomTune(one.getKey())));
            assertEquals(1, wrong.exit(), wrong.said());
            assertTrue(wrong.said().contains(one.getValue()), wrong.said());
        }
    }

    /** The SNDH files, the programs and the host players for tunes with pitch
     *  sources, one tune and a set, with each switch that selects another
     *  core. */
    @Test
    void thePlayersForPitchSourcesAreTheSameInBothTrees() throws Exception {
        List<byte[]> tunes = List.of(BuiltTunes.pitchFile(BuiltTunes.pitched()),
                BuiltTunes.pitchFile(BuiltTunes.pitchedCut()),
                BuiltTunes.pitchFile(BuiltTunes.pitchedParts()));
        List<byte[]> all = new ArrayList<>(tunes);
        all.add(pitchSet(tunes));
        for (byte[] in : all) {
            for (String[] flags : new String[][] {{}, {"-carried"}, {"-abs"}, {"-lean"},
                    {"-raster"}, {"-callbacks"}, {"-buffered"}, {"-host"},
                    {"-host", "-buffered"}}) {
                Ran made = same("ymxr-sndh", in, flags);
                assertEquals(0, made.exit(), String.join(" ", flags) + ": " + made.said());
                assertEquals(0, same("ymxr-layout", made.out()).exit());
                if (!List.of(flags).contains("-host")) {
                    assertEquals(0, same("ymxr-prg", made.out(), "-silent").exit());
                }
            }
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
     * The linked core (doc/LINKER.md) and the report of its blocks: for each
     * tune of the conformance kit, for a multi file with two tunes that need
     * different blocks, and for each switch with one tune. All three tools
     * link by default, and write the complete core with -carried.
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
            assertEquals(2, same(tool, input, "-silent", "-link").exit(), tool);
        }
        byte[] linked = both("ymxs-to-sndh", mapped, "-silent");
        byte[] direct = both("ymxr-sndh", Files.readAllBytes(kit.resolve("mapped.ymxr")),
                "-silent");
        int at = Sndh.even(Tune.getWord(linked, 2) + 2);
        int from = Sndh.even(Tune.getWord(direct, 2) + 2);
        // the core and the page area, without the longs at 28 to 40, which
        // are filled in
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
     * A player with a handler for each row of the short loops (doc/LINKER.md,
     * Short loops), for each tune of LoopsTest: the file, and the report,
     * which has the timers of these effects. A complete player and one with
     * the ring do not have them. A mapped tune is also linked with each
     * switch, and as a host player.
     */
    @Test
    void aPlayerWithShortLoopsIsTheSameInBothTrees() throws Exception {
        List<Callable<Void>> calls = new ArrayList<>();
        for (LoopsTest.Case one : LoopsTest.cases()) {
            calls.add(() -> {
                byte[] file = both("ymxs-to-ymxr", json(one.tune()), "-silent");
                loops(same("ymxr-sndh", file), one.effects());
                return null;
            });
        }
        LoopsTest.Case mapped = LoopsTest.cases().get(4);
        byte[] tune = both("ymxs-to-ymxr", json(mapped.tune()), "-silent");
        for (String flags : List.of("-lean", "-raster", "-callbacks", "-abs",
                "-raster -lean -abs", "-carried", "-buffered")) {
            calls.add(() -> {
                loops(same("ymxr-sndh", tune, flags.split(" ")),
                        flags.equals("-carried") || flags.equals("-buffered") ? 0
                                : mapped.effects());
                return null;
            });
        }
        calls.add(() -> {
            both("ymxr-sndh", tune, "-host");
            both("ymxr-bind", tune, "-host");
            return null;
        });
        run(calls);
    }

    /** Checks the timers in the report of the tool. */
    private static void loops(Ran ran, int effects) {
        assertEquals(0, ran.exit(), ran.said());
        List<String> timers = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            if ((effects & 1 << i) != 0) {
                timers.add("Timer " + "ADBC".charAt(i));
            }
        }
        Matcher row = Pattern.compile("a handler for each row of the short loops on"
                + " (Timer [A-D](?:, Timer [A-D])*)").matcher(ran.said());
        assertEquals(String.join(", ", timers), row.find() ? row.group(1) : "", ran.said());
    }

    /**
     * The host player and the host tunes (BINARIES.md 7), with their reports:
     * each tune of the kit, a player for the kit on each core that the
     * switches for the ticks select, and each error in the flag.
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
                byte[] host = both("ymxr-bind", Files.readAllBytes(Path.of(one)), "-host");
                assertTrue(Host.tune(host));
                both("ymxr-layout", host);
                return null;
            });
        }
        same("ymxr-bind", tune, "-host", "-lazy", "-restore2");
        for (String[] flags : new String[][] {{}, {"-abs"}, {"-pcrel"}, {"-carried"},
                {"-lean"}, {"-raster"}, {"-callbacks"}, {"-buffered"}, {"-buffered", "-abs"},
                {"-lazy", "-restore2"}}) {
            List<String> argv = new ArrayList<>(List.of("-host"));
            argv.addAll(List.of(flags));
            argv.addAll(ofDtx3(kit));
            calls.add(() -> {
                Ran player = same("ymxr-sndh", new byte[0], argv.toArray(new String[0]));
                assertEquals(0, player.exit());
                assertEquals(0, same("ymxr-layout", player.out()).exit());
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
     * Both trees must write the same resident bank (issue 543), the same host
     * player and host tunes for it, and the same reports and errors. The first
     * bank has the tables that two tunes of the kit share. The second has all
     * tables, because each tune is in the call twice.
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
            both("ymxr-layout", Files.readAllBytes(bank));
            String use = "-use" + bank;
            for (String one : kit) {
                calls.add(() -> {
                    byte[] file = Files.readAllBytes(Path.of(one));
                    both("ymxr-layout", both("ymxr-bind", file, "-host", use));
                    return null;
                });
            }
            for (String[] flags : new String[][] {{}, {"-abs"}, {"-carried", "-abs"},
                    {"-buffered"}, {"-callbacks", "-lazy"}}) {
                List<String> argv = new ArrayList<>(List.of("-host", use));
                argv.addAll(List.of(flags));
                argv.addAll(ofDtx3(kit));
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
                {"-dtx3", "-copies"}, {"-dtx3", "-k1", "-m1129", "-copies"}}) {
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
        // the clock of the file, the VBL that the call selects instead, and
        // the VBL that the monitor needs
        both("ymxr-prg", both("ymxr-sndh", tune, "-silent"), "-silent", "-vbl");
        both("ymxr-prg", both("ymxr-sndh", tune, "-silent", "-vbl"), "-silent");
        both("ymxr-prg", both("ymxr-sndh", tune, "-silent", "-raster"), "-silent");
        both("ymxr-prg", both("ymxr-sndh", tune, "-silent", "-raster"), "-silent", "-tc");
    }

    /** The flags of a program without bit 6, which is set in all of them
     *  (BINARIES.md 4.3). These are the bits for its clock and its ring. */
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
        assertEquals(List.of(50, 60), Objects.requireNonNull(Prg.clocks(program)).stream()
                .map(Prg.SubtuneClock::rate).toList());
        assertArrayEquals(both("ymxr-prg", both("ymxs-to-sndh", json, "-silent", "-lean"),
                "-silent", "-r20"), both("ymxs-to-prg", json, "-silent", "-r20"),
                "each tune uses one timer");
        both("ymxr-layout", sndh);
        both("ymxr-layout", program);
    }

    /** The same with an effect of the second tune on Timer C, which only a
     *  program can play (BINARIES.md 4.15). */
    @Test
    void aMixedRateProgramPlaysATuneOnTimerCFromTimerD() throws Exception {
        Version12.Tune fifty = YmxsTest.fade();
        Version12.Tune sixty = new Version12.Tune("Sixty", fifty.composer(),
                fifty.writer(), 60, fifty.table());
        String text = org.ymxs.Text.write(Version12.multi(fifty, sixty));
        int second = text.indexOf("Sixty");
        byte[] json = (text.substring(0, second)
                + text.substring(second).replace("timerA", "timerC"))
                .getBytes(StandardCharsets.UTF_8);
        byte[] packed = both("ymxs-to-ymxr", json, "-silent");
        for (byte[] program : List.of(both("ymxs-to-prg", json), both("ymxs-to-prg", json,
                "-fill"), both("ymxr-prg", packed), both("ymxr-prg", packed, "-fill"))) {
            assertEquals(List.of("C", "D"), Objects.requireNonNull(Prg.clocks(program)).stream()
                    .map(Prg.SubtuneClock::letter).toList());
            both("ymxr-layout", program);
        }
        for (Ran writer : List.of(same("ymxs-to-sndh", json, "-silent"),
                same("ymxr-sndh", packed, "-silent"))) {
            assertEquals(1, writer.exit(), writer.said());
            assertTrue(writer.said().endsWith(": a set with a non-50 Hz subtune needs Timer C"
                    + " for playback and a subtune claims it for an effect\n"), writer.said());
        }
    }

    /** The warning about the model of the ticks in a buffered core (tools.md
     *  7.2, 12.5, 13.1), for tunes from ym/ticked. Each tool that writes a
     *  buffered file must print the same line, with the frame lengths of an
     *  SNDH file and of a program.
     *
     *  <ul>
     *  <li>w1 has a remap after the end of a source whose start the model
     *      does not follow, and gets a warning. The ten tunes after it do
     *      not.
     *  <li>g7 has a square that continues with the timer of another square,
     *      and gets a warning. The tunes before it do not, and neither does
     *      g7 in a set with a deferred start, whose core reads the timers at
     *      play.
     *  <li>The tunes with a deferred start, with copy from frame beside it,
     *      and with a resolve after the end do not get a warning.
     *  <li>A file with a core without the ring does not get one either.
     *  </ul> */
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
        byte[] gaps = Files.readAllBytes(Path.of("ym/ticked/gaps.json"));
        List<String> gap = same("ymxs-to-sndh", gaps, "-buffered", "-silent").said().lines()
                .filter(one -> one.contains("model of the ticks")).toList();
        assertEquals(1, gap.size(), gap.toString());
        assertTrue(gap.get(0).endsWith("tune 7: the buffered core's model of the ticks"
                + " answers reads of a select otherwise than the timer: Timer A in frames"
                + " 11, 27, 43, 59, 75 and 182 more"), gap.get(0));
        byte[] rows = concat(gaps, Files.readAllBytes(Path.of("ym/ticked/deferred-rows.json")));
        assertFalse(same("ymxs-to-sndh", rows, "-buffered", "-silent").said()
                .contains("model of the ticks"), "g7 in a set with a deferred start");
        byte[] deferred = concat(concat(
                Files.readAllBytes(Path.of("ym/ticked/deferred-probes.json")),
                Files.readAllBytes(Path.of("ym/ticked/pending-rows.json"))),
                Files.readAllBytes(Path.of("ym/ticked/dropped-starts.json")));
        assertFalse(same("ymxs-to-sndh", deferred, "-buffered", "-silent").said()
                .contains("model of the ticks"), "the probes of a deferred start");
        byte[] copies = concat(concat(
                Files.readAllBytes(Path.of("ym/ticked/copies.json")),
                Files.readAllBytes(Path.of("ym/ticked/columns.json"))),
                Files.readAllBytes(Path.of("ym/ticked/resolves.json")));
        assertFalse(same("ymxs-to-sndh", copies, "-buffered", "-silent").said()
                .contains("model of the ticks"),
                "copy from frame, two columns and a resolve past the halt");
        // a damaged cut, from row 0 to row 4294967295
        byte[] wide = both("ymxs-to-ymxr", """
                {"format":"ymxs","version":15,"tunes":[{"title":"cut","composer":"",
                "writer":"by hand","rate":50,"rows":8,"repeat":null,"sources":[{"name":
                "fall","repeat":null,"values":[15,14,13,12,11,10,9,8,7,6,5,4,3,2,1,0]}],
                "transformations":[{"name":"turned","entries":[15,14,13,12,11,10,9,8,7,6,
                5,4,3,2,1,0]}],"registers":{"r7":[56,-7]},"timerA":{"source":[1,-7],
                "target":[8,-7],"prescaler":[200,-7],"count":[100,-7],"timerReset":[1,-7],
                "placeReset":[1,-7],"first":[0,-7],"last":[3,-7],"mapping":{"r8":[-3,1,-4]}}}]}
                """.getBytes(StandardCharsets.UTF_8), "-silent");
        int last = new String(wide, StandardCharsets.ISO_8859_1)
                .indexOf("\0\0\0\0\0\0\0\3") + 4;
        Arrays.fill(wide, last, last + 4, (byte) 0xFF);
        same("ymxr-sndh", wide, "-buffered", "-silent");
    }

    /** These flags, and then the ones of core. */
    private static String[] called(List<String> core, String... flags) {
        return java.util.stream.Stream.concat(java.util.Arrays.stream(flags), core.stream())
                .toArray(String[]::new);
    }

    /** The tags have a letter without its accent, and each tool that writes
     *  them must print the same warnings for the texts that differ (tools.md
     *  12.1). The first title has every character of two blocks of Unicode
     *  with accents, and the signs that word processors write. */
    @Test
    void aTitleWithAccentsIsTheSameTagInBothTrees() throws Exception {
        org.ymxs.YMXS.Tune tune = org.ymxs.Text.read(new String(both("ym-to-ymxs",
                Files.readAllBytes(Path.of("ym/test/Digidrum preempt, built.ym")), "-silent"),
                StandardCharsets.UTF_8)).tunes().get(0);
        StringBuilder all = new StringBuilder("\t");
        java.util.stream.IntStream.concat(java.util.stream.IntStream.range(0x80, 0x250),
                java.util.stream.IntStream.of(0x1E9E)).forEach(all::appendCodePoint);
        java.util.stream.IntStream.range(0x2010, 0x2030).forEach(all::appendCodePoint);
        List<org.ymxs.YMXS.Tune> tunes = new ArrayList<>();
        for (String title : List.of(all.toString(), "\u00dcber alles", "plain", "\u65e5")) {
            tunes.add(new org.ymxs.YMXS.Tune(new org.ymxs.YMXS.Metadata(title, "J\u00f6rg",
                    "", "", ""), tune.rate(), tune.sources(), tune.transformations(),
                    tune.table()));
        }
        byte[] json = org.ymxs.Text.write(new org.ymxs.YMXS.Multi(tunes))
                .getBytes(StandardCharsets.UTF_8);
        String said = same("ymxs-to-sndh", json, "-silent").said();
        for (String name : List.of("the composer in the tags is \"Jorg\"",
                "the name of subtune 2 in the tags is \"Uber alles\"",
                "the name of subtune 4 in the tags is \"(untitled)\"")) {
            assertTrue(said.contains("ymxs-to-sndh: warning: " + name
                    + ": a tag has only the characters $20 to $7E\n"), said);
        }
        assertEquals(4, said.lines().count(), said);
        assertTrue(new String(both("ymxs-to-sndh", json, "-silent"),
                StandardCharsets.ISO_8859_1).contains("COMMJorg\0"));
        both("ymxs-to-prg", json, "-silent");
        byte[] set = both("ymxs-to-ymxr", json, "-silent");
        both("ymxr-sndh", set, "-silent");
        both("ymxr-prg", set, "-silent");
    }

    /** The warning about the ticks for an SNDH file (tools.md 13.1). ymxr-prg
     *  must print the same lines as for the tune files, with each clock, and
     *  with the linked and the complete core. This is tested with w1 and the
     *  tunes after it. w2 only gets a warning in a program, because the
     *  length of a frame in the SNDH file is L0 of 108 Hz. */
    @Test
    void theWarningAroundAnSndhFileIsThatOfItsTunes() throws Exception {
        byte[] probes = concat(Files.readAllBytes(Path.of("ym/ticked/warned.json")),
                Files.readAllBytes(Path.of("ym/ticked/probes.json")));
        byte[] tunes = both("ymxs-to-ymxr", probes, "-silent");
        for (List<String> core : List.of(List.<String>of(), List.of("-carried"))) {
            byte[] sndh = both("ymxr-sndh", tunes, called(core, "-buffered", "-silent"));
            for (String clock : List.of("-vbl", "-tc", "-pal")) {
                List<String> around = ticks(same("ymxr-prg", sndh, clock, "-silent"));
                assertEquals(1, around.size(), core + " " + clock);
                assertEquals(ticks(same("ymxr-prg", tunes, called(core, "-buffered", clock,
                        "-silent"))), around, core + " " + clock);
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
     * The warning about the load (tools.md 12.6): each tool that writes an
     * SNDH file or a program must print the same line for the tunes of
     * ym/load. l20 only gets one with the raster monitor or with absolute
     * addresses.
     */
    @Test
    void theWarningOfTheLoadIsTheSameInBothTrees() throws Exception {
        byte[] json = Files.readAllBytes(Path.of("ym/load/loads.json"));
        byte[] tunes = both("ymxs-to-ymxr", json, "-silent");
        byte[] sndh = both("ymxs-to-sndh", json, "-silent");
        List<String> plain = loads(same("ymxs-to-sndh", json, "-silent", "-carried"));
        assertEquals(21, plain.size(), plain.toString());
        assertEquals("tune 19: the ticks use up to 115% of the cycles of an 8 MHz ST and leave"
                + " the play call less than 6656 cycles in frames 0, 1, 2, 3, 4 and 2995 more",
                plain.get(18));
        assertEquals(plain, loads(same("ymxr-sndh", tunes, "-silent", "-carried")));
        assertEquals(plain, loads(same("ymxs-to-sndh", json, "-silent", "-buffered")));
        // The linked player has a handler for each row of the short loops, so
        // the ticks of tunes 3 and 17 are cheaper.
        List<String> loops = new ArrayList<>(plain);
        assertTrue(loops.removeIf(one -> one.startsWith("tune 3:") || one.startsWith("tune 17:")));
        assertEquals(19, loops.size(), loops.toString());
        assertEquals(loops, loads(same("ymxs-to-sndh", json, "-silent")));
        assertEquals(loops, loads(same("ymxr-sndh", tunes, "-silent")));
        assertEquals(loops, loads(same("ymxs-to-prg", json, "-silent", "-tc")));
        assertEquals(loops, loads(same("ymxr-prg", tunes, "-silent", "-tc")));
        assertEquals(loops, loads(same("ymxr-prg", sndh, "-silent", "-tc")));
        loads(same("ymxr-prg", sndh, "-silent", "-vbl"));
        assertEquals(22, loads(same("ymxs-to-sndh", json, "-silent", "-raster")).size());
        assertEquals(20, loads(same("ymxr-prg", tunes, "-silent", "-abs")).size());
        assertTrue(loads(same("ymxs-to-sndh", json, "-silent", "-lean", "-carried")).size() < 21);
    }

    /**
     * The same warning for the tunes whose handler, mapping or sync length
     * changes while a source runs, and the bar column of them. At 1,206 Hz
     * a frame is too short for a play call, and the warning has its length.
     */
    @Test
    void theLoadOfTicksThatChangeIsTheSameInBothTrees() throws Exception {
        byte[] changes = Files.readAllBytes(Path.of("ym/load/changes.json"));
        assertEquals(2, loads(same("ymxs-to-sndh", changes, "-silent")).size());
        // one tune defers a start, so the set is on the core for that, whose
        // ticks cost the same as without the ring
        assertEquals(2, loads(same("ymxs-to-sndh", changes, "-silent", "-buffered")).size());
        both("ymxs-to-prg", changes, "-silent", "-perf");
        byte[] fast = Files.readString(Path.of("ym/load/loads.json"))
                .replace("\"rate\": 50,", "\"rate\": 1206,").getBytes(StandardCharsets.UTF_8);
        String said = same("ymxs-to-sndh", fast, "-silent").said();
        assertEquals(22, said.lines().filter(one -> one.endsWith(": a frame has 6651 cycles on"
                + " an 8 MHz ST, and a play call can need 6656")).count(), said);
    }

    /** The warnings about the load in a run, without the name of the tool. */
    private static List<String> loads(Ran ran) {
        assertEquals(0, ran.exit(), ran.said());
        return ran.said().lines().filter(one -> one.contains("the ticks use up to"))
                .map(one -> one.substring(one.indexOf("tune "))).toList();
    }

    /** The lines of a run with the warning about the ticks. */
    private static List<String> ticks(Ran ran) {
        assertEquals(0, ran.exit(), ran.said());
        return ran.said().lines().filter(one -> one.contains("model of the ticks")).toList();
    }

    /** A ring for a number of frames, {@code -fillNf} (tools.md 13.1):
     *
     *  <ul>
     *  <li>For four frames ahead, the stub has five slots of the largest S of
     *      the subtunes (#473, decision 29), and the BSS two bytes more. This
     *      is the same as {@code -fill}, and as a buffered program without
     *      {@code -fill}. The data has G for each subtune.
     *  <li>The highest number of frames that fits in a ring of 32,766 bytes
     *      is accepted. One more is an error with exit code 1, and a wrong
     *      number one with exit code 2.
     *  </ul> */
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
        assertEquals(Tune.getLong(program, Prg.HEADER + Prg.STUB_ZEROS_AT) + 5 * slot + 2,
                Tune.getLong(program, Prg.PRG_BSS_AT));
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

    /** {@code -lazy -restore2} (tools.md 4.8): ymxs-to-sndh must write a
     *  different file with these flags, and bit 5 in the flags of the core
     *  must be clear in both files. ymxs-to-prg must write the program that
     *  ymxr-prg makes from that file with -lean, because the tune uses one
     *  timer. */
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
        byte[] lean = both("ymxs-to-sndh", json, "-silent", "-lazy", "-restore2", "-lean");
        assertArrayEquals(both("ymxr-prg", lean, "-silent"),
                both("ymxs-to-prg", json, "-silent", "-lazy", "-restore2"));
    }

    /**
     * The clock of a program (BINARIES.md 4.3, 4.10): the program and its
     * report, or the error, for a set that uses Timer C, or Timers C and D,
     * at 50, 60 and 88 Hz, with each clock that the call can select.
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

    /** One set of the test above, with these letters written in its
     *  {@code FLAG} tag, and with each clock that the call can select. With
     *  -raster the clock must be the same as with the plain core. */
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
     * The details of a program (BINARIES.md 4.13): the credits of each tune,
     * those of the flags instead of them, and those of the tags of an SNDH
     * file. Also notes with letters that the font of the ST has and lacks,
     * and a note for each subtune or for some of them. With one note too
     * many, the exit code is 1.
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
                        "-wNo program", "-lean"), "-silent", "-noteOne"),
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
     * {@code -pal} (tools.md 13.1): the program and its report for a file
     * with the clock tag TC and for one with !V, a rate other than 50 Hz, and
     * {@code -pal} with each of the two other clock flags. The two tools for
     * SNDH files must report that {@code -pal} is not a flag of the tool.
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
        assertArrayEquals(both("ymxr-prg", both("ymxs-to-sndh", json, "-silent", "-lean"),
                "-silent", "-pal"), both("ymxs-to-prg", json, "-pal"));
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
     * The CONV tag (BINARIES.md 3.2): the name in {@code -wWRITER}, or else
     * the writer of the first tune, or {@code YMXR (ym-to-ymxr)} if both are
     * empty. {@code ymxr-sndh} must have the same text in its report
     * (tools.md 12.4).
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
     * Both trees must write the same name and the same record for characters
     * that Go and Java treat differently by default: white space at the ends,
     * the characters that JSON escapes, and one above U+FFFF.
     */
    @Test
    void theCharactersOfANameAreTheSameInBothTrees() throws Exception {
        String voices = "doc/conformance/tunes/voices.ymxr";
        for (String title : List.of("A & <B> \"c\\d", "\u00a0A\u2007", "\u3000A\u0085",
                "x\ud83d\ude00\u00e9\u2028y")) {
            byte[] multi = both("ymxr-multi", new byte[0], "-silent", "-n" + title, voices);
            both("ymxr-sndh", multi, "-silent");
            String record = new String(both("ymxr-layout", both("ymxr-sndh", new byte[0],
                    "-silent", "-t" + title, voices)), StandardCharsets.US_ASCII);
            assertTrue(record.contains("\"name\":\"TITL\""), record);
        }
        byte[] sndh = both("ymxr-sndh", new byte[0], "-silent", "-tABCD", voices);
        int at = new String(sndh, StandardCharsets.ISO_8859_1).indexOf("TITLABCD") + 4;
        sndh[at + 1] = '\t';
        sndh[at + 2] = 1;
        String record = new String(both("ymxr-layout", sndh), StandardCharsets.US_ASCII);
        assertTrue(record.contains("A\\u0009\\u0001D"), record);
    }

    /** Only 0 to 9 are digits in a flag. Both trees must report the same error
     *  for a digit of another script. */
    @Test
    void aDigitOfAnotherScriptIsTheSameErrorInBothTrees() throws Exception {
        String voices = "doc/conformance/tunes/voices.ymxr";
        byte[] tune = Files.readAllBytes(Path.of(voices));
        byte[] dump = Files.readAllBytes(Path.of("ym/test/Digidrum preempt, built.ym"));
        String three = "\u0663";
        for (String flag : List.of("-r", "-k", "-m", "-period", "-cap", "-d")) {
            assertEquals(2, same("ym-to-ymxr", dump, flag + three).exit(), flag);
        }
        assertEquals(2, same("ymxr-trace", tune, "-r" + three).exit());
        assertEquals(2, same("ymxr-prg", tune, "-buffered", "-fill" + three).exit());
        assertEquals(2, same("ymxr-sndh", new byte[0], "-bank" + three, voices, voices).exit());
        assertEquals(2, same("ymxr-sndh", tune, "-restore" + three).exit());
    }

    /** Both trees must report a structure that is not UTF-8, from standard
     *  input and in a file passed by name. */
    @Test
    void aStructureThatIsNotUtf8IsTheSameErrorInBothTrees() throws Exception {
        byte[] dump = Files.readAllBytes(Path.of("ym/test/Digidrum preempt, built.ym"));
        byte[] tune = both("ym-to-ymxs", dump, "-silent");
        int at = new String(tune, StandardCharsets.ISO_8859_1).indexOf("\"title\": \"") + 10;
        tune[at] = (byte) 0xE9;
        Path file = Files.createTempFile(scratch, "latin", ".ymxs");
        Files.write(file, tune);
        for (String tool : List.of("ymxs-to-ymxr", "ymxs-to-sndh", "ymxs-to-prg")) {
            Ran read = same(tool, tune);
            Ran named = same(tool, new byte[0], file.toString());
            assertEquals(1, read.exit(), read.said());
            assertEquals(1, named.exit(), named.said());
            assertTrue(read.said().contains("this is not UTF-8: line "), read.said());
            assertTrue(named.said().contains(file + ": this is not UTF-8: line "), named.said());
        }
    }

    /** Both trees must report the same error for a unit other than 1, 2 or 4,
     *  and in DTX7 for one other than 1 or 2. */
    @Test
    void aWrongUnitIsTheSameErrorInBothTrees() throws Exception {
        byte[] dump = Files.readAllBytes(Path.of("ym/test/Digidrum preempt, built.ym"));
        byte[] tune = both("ym-to-ymxs", dump, "-silent");
        for (String flag : List.of("-k0", "-k3")) {
            Ran wrong = same("ym-to-ymxr", dump, flag, "-dtx3");
            assertEquals(2, wrong.exit());
            assertTrue(wrong.said().contains("the unit is 1, 2 or 4, not "), wrong.said());
            assertEquals(2, same("ymxr-check", dump, flag, "-dtx3").exit());
            assertEquals(2, same("ymxs-to-ymxr", tune, flag, "-dtx3").exit());
        }
        for (String flag : List.of("-k0", "-k3", "-k4")) {
            Ran wrong = same("ym-to-ymxr", dump, flag, "-dtx7");
            assertEquals(2, wrong.exit());
            assertTrue(wrong.said().contains("the unit of DTX7 is 1 or 2, not "), wrong.said());
            assertEquals(2, same("ymxr-check", dump, flag, "-dtx7").exit());
            assertEquals(2, same("ymxs-to-ymxr", tune, flag, "-dtx7").exit());
        }
    }

    /**
     * The TIME tag of a tune that plays once. All dumps in ym/test repeat, so
     * the other tests only write 0. The set of the kit has a subtune that
     * repeats, and one of 4 frames at 50 Hz, which is rounded up to 1. A dump
     * that is read with -r also plays once.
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

    /** The multi file of these tune files, which must be the same from both
     *  trees. ymxr-multi reads files instead of standard input, so this does
     *  not use the method above. */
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
     * The complete reports of the tools.
     *
     * <p>The other tests use -silent, which leaves only the summary and the
     * warnings. The other lines have the figures: the size of the core and of
     * the parts of the file, the images and how many tunes share each, the
     * values in the stub, and the parts of a bound tune. These were once
     * different in the two trees while all files were the same, so this test
     * runs the tools without the flag. Lines of progress are left out.
     */
    /**
     * A count of 1 has a noun in the singular (tools.md 1.9). A YM3! dump of
     * one frame with unit 1 becomes a table of one row. It goes through the
     * converters and the tools that read its tune file, then as a set of one
     * tune, and through a check of one dump.
     */
    @Test
    void aCountOfOneIsSingularInBothTrees() throws Exception {
        byte[] dump = new byte[4 + 14];
        System.arraycopy("YM3!".getBytes(StandardCharsets.US_ASCII), 0, dump, 0, 4);
        dump[4 + 7] = 0x3F;             // R7: all voices off
        dump[4 + 13] = (byte) 0xFF;     // R13 is not written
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
        // The two rows for the flags of the stub depend on the core, so the
        // plain core and the one with the raster monitor have different
        // reports.
        both("ymxr-prg", both("ymxr-sndh", tune));
        both("ymxr-prg", both("ymxr-sndh", tune, "-raster", "-tOne", "-cTwo"), "-r2000");
    }

    /**
     * The report for a set.
     *
     * <p>Tunes can share an image if they have the same reader, for which the
     * unit must be the same. The test has two tune files with unit 1, which
     * share an image, and two with unit 2. Those two have rings of 900 and
     * 300 bytes. They had separate images before DTX3, in which the size of
     * the ring is a value of each table.
     */
    @Test
    void aSetOfSubtunesIsReportedTheSameInBothTrees() throws Exception {
        byte[] dump = Files.readAllBytes(dumps().get(0));
        byte[] one = both("ym-to-ymxr", dump, "-silent");
        byte[] two = both("ym-to-ymxr", dump, "-silent", "-k1");
        byte[] shared = multiOf(List.of(one, one));
        byte[] split = multiOf(List.of(one, two));
        // One image for the two that are the same, and two for the others.
        // Only the report has the rows for this.
        both("ymxr-prg", both("ymxr-sndh", shared, "-raster"));
        both("ymxr-prg", both("ymxr-sndh", split));
    }

    /**
     * The ring that is chosen for a set (tools.md 4.7): in ymxr-multi with
     * each of its flags for the packer, and in ymxs-to-ymxr and ymxs-to-sndh
     * with a structure of two tunes. In DTX7, ymxr-multi packs a tune of unit
     * 4 at unit 2, and the others at the unit of their file.
     */
    @Test
    void aSetsRingsAreChosenTheSameInBothTrees() throws Exception {
        List<byte[]> tunes = new ArrayList<>();
        List<org.ymxs.YMXS.Tune> structures = new ArrayList<>();
        for (String name : List.of("Big - Samantha Fox Strip Poker 6.ym",
                "Turrican 2 - world completed 1.ym")) {
            byte[] dump = Files.readAllBytes(Path.of("ym", "test", name));
            tunes.add(both("ym-to-ymxr", dump, "-dtx3", "-silent"));
            structures.add(org.ymxs.Text.read(new String(both("ym-to-ymxs", dump, "-silent"),
                    StandardCharsets.UTF_8)).tunes().get(0));
        }
        multiOf(tunes);
        multiOf(tunes, "-m480");
        multiOf(tunes, "-dtx3", "-copies");
        multiOf(tunes, "-dtx6");
        multiOf(tunes, "-dtx5", "-m512");
        multiOf(tunes, "-dtx7");
        multiOf(tunes, "-dtx7", "-m100");
        byte[] turrican = Files.readAllBytes(Path.of("ym/test/Turrican - world 4-3.ym"));
        List<Integer> units = new ArrayList<>();
        for (byte[] one : Multi.read(multiOf(List.of(tunes.get(0),
                both("ym-to-ymxr", turrican, "-dtx3", "-k4", "-silent"),
                both("ym-to-ymxr", turrican, "-dtx7", "-silent")), "-dtx7")).tunes()) {
            units.add(Tune.payload(TuneFile.read(one).packed()).unit());
        }
        assertEquals(List.of(2, 2, 1), units, "files of unit 2, 4 and 1 in DTX7");
        byte[] structure = org.ymxs.Text.write(new org.ymxs.YMXS.Multi(structures))
                .getBytes(StandardCharsets.UTF_8);
        both("ymxs-to-ymxr", structure);
        both("ymxs-to-ymxr", structure, "-dtx7");
        both("ymxs-to-sndh", structure, "-dtx3", "-copies");
    }

    /** All sixteen tools (tools.md 2), for a test that runs each of them. */
    private static final List<String> EVERY_TOOL = List.of("ym-to-ymxs",
            "ym-to-ymxr", "ymxs-to-ymxr", "ymxs-to-sndh", "ymxs-to-prg",
            "ymxr-bind", "ymxr-check", "ymxr-multi", "ymxr-sndh", "ymxr-prg",
            "ymxr-trace", "ymxr-layout", "ymxs-check", "ymxs-merge",
            "ymxs-json-to-csv", "ymxs-csv-to-json");

    /** The commands of YMXS (tools.md 22). */
    private static final List<String> SHARED = List.of("ym-to-ymxs", "ymxs-check",
            "ymxs-merge", "ymxs-json-to-csv", "ymxs-csv-to-json");

    /**
     * The test cases of YMXS for ym-to-ymxs: its program go/cases/check runs
     * each case with a command, and compares the exit code, the output and
     * the report.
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

    /** ym-to-ymxr must write the same file as ym-to-ymxs and ymxs-to-ymxr
     *  together, for each dump of ym/test and each flag for the repeat row.
     */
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

    /** The files of {@code kit} with a DTX3 table: a host player has one reader. */
    private static List<String> ofDtx3(List<String> kit) throws IOException {
        List<String> out = new ArrayList<>();
        for (String one : kit) {
            if (TuneFile.read(Files.readAllBytes(Path.of(one))).packed()[3] == Dtx.DTX3) {
                out.add(one);
            }
        }
        return out;
    }

    /** Makes the calls, four at the same time. */
    private static void run(List<Callable<Void>> calls) throws Exception {
        try (var threads = Executors.newFixedThreadPool(4)) {
            for (var ran : threads.invokeAll(calls)) {
                ran.get();
            }
        }
    }

    /**
     * The same for the test cases of YMXS: ym-to-ymxr must write the same
     * file as the two commands, or have the exit code and the message of
     * ym-to-ymxs with its name in it. Cases with other flags are left out.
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
        Ran file = ran(built(), "ymxs-to-ymxr", structure.out(), "-separate", "-silent");
        assertEquals(file.exit(), direct.exit(), at + ": " + direct.said() + file.said());
        assertArrayEquals(file.out(), direct.out(), at + " is one file by both routes");
        return null;
    }

    private static Map<String, List<String>> section2() throws IOException {
        return Figures.rows(Files.readString(Path.of("doc", "tools.md")), "Command");
    }

    /** The flags in the row of a tool: those that it lists, and those of each
     *  tool that it refers to, except for the ones after {@code except}. */
    private static TreeSet<String> flagsOf(Map<String, List<String>> table, String tool) {
        var row = java.util.Objects.requireNonNull(table.get("`" + tool + "`"), tool);
        TreeSet<String> flags = new TreeSet<>(List.of("-silent", "-help"));
        if (!SHARED.contains(tool)) {
            flags.add("-version");
        }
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
     * The help of each tool, with each of its three names and after an
     * unknown flag. It must be the text in go/help with the release in its
     * link, or that in YMXS for its five commands, with exit code 0, and have
     * a line for each flag in the row of the tool in tools.md 2. The tools of
     * YMXR must also print their release.
     */
    @Test
    void theHelpIsTheSameInBothTreesAndListsTheFlags() throws Exception {
        var table = section2();
        String release = Files.readString(Path.of("go", "help", "version.txt")).strip();
        Pattern line = Pattern.compile("^  (-\\S+)", Pattern.MULTILINE);
        for (String tool : EVERY_TOOL) {
            byte[] text = SHARED.contains(tool) ? org.ymxs.tool.Help.text(tool)
                    : Files.readString(Path.of("go", "help", tool + ".txt"))
                            .replace("/blob/vVERSION/", "/blob/v" + release + "/")
                            .getBytes(StandardCharsets.UTF_8);
            for (List<String> flags : List.of(List.of("-help"), List.of("-h"),
                    List.of("--help"), List.of("-zz", "-h"))) {
                Ran ran = same(tool, new byte[0], flags.toArray(new String[0]));
                assertEquals(0, ran.exit(), tool + " " + flags + ": " + ran.said());
                assertArrayEquals(text, ran.out(), tool + " " + flags + " writes its help");
            }
            if (!SHARED.contains(tool)) {
                for (List<String> flags : List.of(List.of("-version"), List.of("-zz", "--version"))) {
                    Ran ran = same(tool, new byte[0], flags.toArray(new String[0]));
                    assertEquals(0, ran.exit(), tool + " " + flags + ": " + ran.said());
                    assertEquals(tool + " " + release + "\n",
                            new String(ran.out(), StandardCharsets.UTF_8));
                }
                assertArrayEquals(text, same(tool, new byte[0], "-version", "-help").out());
            }
            TreeSet<String> listed = new TreeSet<>();
            Matcher flag = line.matcher(new String(text, StandardCharsets.UTF_8));
            while (flag.find()) {
                listed.add(flag.group(1));
            }
            assertEquals(flagsOf(table, tool), listed, tool + "'s help lists the flags of tools.md 2");
        }
    }

    /** A YMXS structure as input of the tools that read a tune file or an SNDH
     *  file (tools.md 3.9): the message must have the tool that reads it. */
    @Test
    void aStructureIsAnErrorWithTheToolThatReadsIt() throws Exception {
        byte[] json = concat(new byte[] {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF, '\n'},
                org.ymxs.Text.write(Version12.multi(YmxsTest.fade()))
                        .getBytes(StandardCharsets.UTF_8));
        String file = Files.write(Files.createTempDirectory(scratch, "ymxr-structure")
                .resolve("fade.ymxs"), json).toString();
        String tune = "ymxs-to-ymxr makes a tune file from it";
        for (String[] call : new String[][] {{"ymxr-prg", "ymxs-to-prg reads it"},
                {"ymxr-prg", "ymxs-to-prg reads it", "-lean"},
                {"ymxr-sndh", "ymxs-to-sndh reads it"}, {"ymxr-sndh", tune, "-host"},
                {"ymxr-sndh", tune, "-bank"}, {"ymxr-bind", tune}, {"ymxr-trace", tune}}) {
            Ran ran = same(call[0], json, Arrays.copyOfRange(call, 2, call.length));
            assertEquals(1, ran.exit(), call[0]);
            assertEquals(call[0] + ": this is a YMXS structure: " + call[1] + "\n", ran.said());
        }
        for (String[] call : new String[][] {{"ymxr-prg", "ymxs-to-prg reads it", file},
                {"ymxr-prg", "ymxs-to-prg reads it", file, file},
                {"ymxr-sndh", "ymxs-to-sndh reads it", file}, {"ymxr-multi", tune, file}}) {
            Ran ran = same(call[0], new byte[0], Arrays.copyOfRange(call, 2, call.length));
            assertEquals(1, ran.exit(), call[0]);
            assertEquals(call[0] + ": " + file + ": this is a YMXS structure: " + call[1] + "\n",
                    ran.said());
        }
        Ran other = same("ymxr-sndh", "{\"a\": 1}".getBytes(StandardCharsets.UTF_8));
        assertFalse(other.said().contains("YMXS"), other.said());
    }

    /** ymxr-check with a directory without a dump or a tune file ends with
     *  exit code 2, also if another path in the call has one (tools.md 8.6). */
    @Test
    void aDirectoryWithoutTunesIsAnErrorOfTheCheck() throws Exception {
        Path empty = Files.createTempDirectory(scratch, "ymxr-empty");
        Files.writeString(empty.resolve("read.me"), "text");
        String tune = "doc/conformance/tunes/plays-once.ymxr";
        for (String[] paths : new String[][] {{empty.toString()}, {tune, empty.toString()}}) {
            Ran ran = same("ymxr-check", new byte[0], paths);
            assertEquals(2, ran.exit(), ran.said());
            assertEquals("ymxr-check: no .ym or .ymxr file in " + empty + "\n", ran.said());
            assertEquals(0, ran.out().length);
        }
    }

    private static byte[] concat(byte[] first, byte[] second) {
        byte[] both = Arrays.copyOf(first, first.length + second.length);
        System.arraycopy(second, 0, both, first.length, second.length);
        return both;
    }

    /**
     * Two structures as one set, either as files or one after another on
     * standard input. Each of the three tools that read a structure must
     * write the same file as for the output of ymxs-merge. A file that is not
     * JSON must have exit code 1 and a message with the name of the file. The
     * rest of the message is from the parser, so it differs between Java and
     * Go.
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

    /** The flag -unheard (tools.md 7.2). Each of the three tools must write
     *  the file of the structure that ymxs-check -unheard writes. In the
     *  second row of this tune voice A has volume 0. */
    @Test
    void thePeriodsOfASilentVoiceAreLeftOutInBothTrees() throws Exception {
        byte[] structure = """
                {"format": "ymxs", "version": 15, "tunes": [{"title": "silent",
                 "composer": "", "writer": "", "rate": 50, "rows": 3, "repeat": 0,
                 "sources": [], "transformations": [],
                 "registers": {"r0": [1, 2, -1], "r7": [56, -1, -1], "r8": [0, -1, 12]}}]}
                """.getBytes(StandardCharsets.UTF_8);
        byte[] heard = both("ymxs-check", structure, "-unheard");
        for (String tool : List.of("ymxs-to-ymxr", "ymxs-to-sndh", "ymxs-to-prg")) {
            Ran all = same(tool, structure);
            Ran less = same(tool, structure, "-unheard");
            assertEquals(0, less.exit(), less.said());
            assertFalse(Arrays.equals(all.out(), less.out()), tool);
            assertArrayEquals(both(tool, heard), less.out(), tool);
            assertTrue(all.said().contains(": warning: row 1: "), all.said());
            assertTrue(less.said().startsWith(tool + ": 1 period value of silent voices left"
                    + " out\n"), less.said());
            assertFalse(less.said().contains("warning"), less.said());
        }
    }

    /**
     * A byte order mark at the start of a structure (YMXS, json.md 1.3,
     * csv.md 1.2). Each tool must write the same as without it, from standard
     * input and from a file, and ymxs-check writes the text that it read. A
     * CSV file that a spreadsheet has saved, with the mark, extra commas at
     * the end of each line and carriage returns, must be read as the original
     * file.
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
     * Tune files and a multi file as arguments of ymxr-sndh and ymxr-prg. For
     * tune files, ymxr-prg accepts the flags of ymxr-sndh, and must write the
     * program for the SNDH file that ymxr-sndh writes with them. For an SNDH
     * file, such a flag is an error.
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
     * The ticks of a program (tools.md 13.1). They are lean if a tune has a
     * source on a pitch target, or if a tune uses a timer and no tune uses two
     * or more. The program is then that of the SNDH file with -lean. With
     * -buffered they are nested. An SNDH file and a host player only have lean
     * ticks with -lean, for these tunes too.
     */
    @Test
    void aProgramHasLeanTicksForOneTimerOrAPitchSourceInBothTrees() throws Exception {
        String kit = "doc/conformance/tunes/";
        String lean = "ticks that neither drop the interrupt level nor write an end of"
                + " interrupt: ";
        String timer = "a tune uses one timer at most";
        String pitch = "a tune has a source on a pitch target";
        Map<String, String> sets = Map.of("plays-once", "", "turrican", timer, "cut", timer,
                "synergy", "", "plays-once envelope", timer, "envelope synergy", "",
                "pitch", pitch, "synergy pitch-cut", pitch);
        for (Map.Entry<String, String> set : sets.entrySet()) {
            boolean leans = !set.getValue().isEmpty();
            List<String> tunes = new ArrayList<>(Arrays.stream(set.getKey().split(" "))
                    .map(name -> kit + name + ".ymxr").toList());
            Ran program = same("ymxr-prg", new byte[0], tunes.toArray(String[]::new));
            assertEquals(leans, program.said().contains(lean + set.getValue()), program.said());
            assertEquals(leans, lean(program.out()), set.getKey());
            byte[] sndh = both("ymxr-sndh", new byte[0], tunes.toArray(String[]::new));
            assertFalse(lean(sndh), set.getKey());
            if (leans) {
                tunes.add("-lean");
                sndh = both("ymxr-sndh", new byte[0], tunes.toArray(String[]::new));
                assertTrue(lean(sndh), set.getKey());
            }
            assertArrayEquals(both("ymxr-prg", sndh, "-silent"), program.out(), set.getKey());
        }
        byte[] one = Files.readAllBytes(Path.of(kit, "turrican.ymxr"));
        assertFalse(lean(both("ymxr-sndh", one, "-host")), "a host player");
        assertTrue(lean(both("ymxr-sndh", one, "-host", "-lean")), "a host player with -lean");
        assertFalse(lean(both("ymxr-prg", one, "-buffered")), "a ring of slots");
        assertFalse(lean(both("ymxr-prg", one, "-fill4f")), "a ring of slots");
        byte[] json = org.ymxs.Text.write(Version12.multi(YmxsTest.fade()))
                .getBytes(StandardCharsets.UTF_8);
        assertFalse(lean(both("ymxs-to-sndh", json, "-silent")), "an SNDH file");
        assertTrue(lean(both("ymxs-to-prg", json, "-silent")), "a program");
        assertFalse(lean(both("ymxs-to-prg", json, "-silent", "-buffered")), "a ring of slots");
    }

    /** Whether the core in this file has lean ticks (BINARIES.md 2.3). In a
     *  file with a front, the core is the last one with a descriptor. */
    private static boolean lean(byte[] file) {
        int core = new String(file, StandardCharsets.ISO_8859_1).lastIndexOf("YMXS")
                - Sndh.CORE_MAGIC_AT;
        return (Tune.getWord(file, core + Sndh.CORE_FLAGS_AT) & Sndh.CORE_LEAN) != 0;
    }

    /**
     * The list of tools above must have all tools of tools.md 2. It once
     * lacked {@code ymxr-check}, so that two tests below did not run it.
     */
    @Test
    void everyToolTheDocumentListsIsRunHere() throws Exception {
        assertEquals(new TreeSet<>(EVERY_TOOL.stream().map(tool -> "`" + tool + "`").toList()),
                new TreeSet<>(section2().keySet()));
    }

    @Test
    void anEmptyInputIsOneFaultInBothTrees() throws Exception {
        // Empty input for each tool. The three tools that read JSON were left
        // out of this test, because the Java reader of YMXS reported an empty
        // text in a different way (odipar/YMXS#58). Both report the same
        // since YMXS 0.4.4.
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

    /** The tool must exit with code 2 and report that this is not a flag of
     *  the tool, in both trees. */
    private static void notAFlag(String tool, String flag) throws Exception {
        Ran ran = same(tool, new byte[0], flag);
        assertEquals(2, ran.exit(), ran.said());
        assertEquals(tool + ": not a flag of the tool: " + flag + "\n", ran.said());
    }

    /**
     * A switch with extra characters is an error, and so is a flag of another
     * tool (tools.md 3.2). {@code ymxs-to-prg} has all flags that a structure
     * can have. {@code -tcx} remains the title cx.
     */
    @Test
    void aSwitchWithExtraCharactersIsAnErrorInBothTrees() throws Exception {
        for (String flag : List.of("-leanx", "-lazy50", "-absx", "-pcrelx", "-bufferedx",
                "-linkx", "-vblx", "-palx", "-perfx", "-shared", "-separatex", "-pairsx",
                "-dtx7x")) {
            notAFlag("ymxs-to-prg", flag);
        }
        notAFlag("ymxs-to-sndh", "-rasterx");
        for (String flag : List.of("-perf", "-share", "-separate")) {
            notAFlag("ym-to-ymxr", flag);
        }
        assertEquals("cx", BinariesTest.tags(both("ymxs-to-sndh", json(YmxsTest.fade()), "-tcx"))
                .text().get("TITL"));
    }

    /**
     * The number of seconds in {@code -copiesS} (tools.md 4.3) is a decimal
     * number. Both trees must report the same error for the other texts that
     * Java or Go would read as a number, and for one out of range.
     */
    @Test
    void theSecondsOfTheSearchAreADecimalNumberInBothTrees() throws Exception {
        byte[] json = json(YmxsTest.fade());
        byte[] dump = Files.readAllBytes(Path.of("ym/test/Digidrum preempt, built.ym"));
        for (String wrong : List.of("1d", "0.1f", "1e999", " 1", "nan", "inf", "-inf", "0_1",
                "NaN", "Infinity", "0x1p-4", "\u0663", ".")) {
            String flag = "-copies" + wrong;
            Ran structure = same("ymxs-to-ymxr", json, flag);
            assertEquals(2, structure.exit(), structure.said());
            assertEquals("ymxs-to-ymxr: not a number: " + flag + "\n", structure.said());
        }
        for (String wrong : List.of("1d", "nan", "0x1p-4")) {
            Ran direct = same("ym-to-ymxr", dump, "-copies" + wrong);
            assertEquals(2, direct.exit(), direct.said());
            assertEquals("ym-to-ymxr: not a number: -copies" + wrong + "\n", direct.said());
        }
        for (String right : List.of("0.01", "1e-2", ".01", "+1.E-2", "0", "1")) {
            assertEquals(0, same("ym-to-ymxr", dump, "-dtx3", "-copies" + right).exit(), right);
        }
    }

    /**
     * {@code -t}, {@code -c} and {@code -w} without a text count as absent
     * (tools.md 12.1), also after one with a text, in the file and in the
     * report.
     */
    @Test
    void aFlagWithoutATextCountsAsAbsentInBothTrees() throws Exception {
        byte[] json = json(YmxsTest.fade());
        byte[] tune = both("ymxs-to-ymxr", json, "-silent");
        for (String tool : List.of("ymxs-to-sndh", "ymxs-to-prg", "ymxr-sndh", "ymxr-prg")) {
            byte[] in = tool.startsWith("ymxs") ? json : tune;
            Ran plain = same(tool, in);
            for (List<String> flags : List.of(List.of("-t"), List.of("-c"), List.of("-w"),
                    List.of("-tOne", "-cTwo", "-wThree", "-t", "-c", "-w"))) {
                Ran empty = same(tool, in, flags.toArray(new String[0]));
                assertArrayEquals(plain.out(), empty.out(), tool + " " + flags);
                assertEquals(steady(plain.said()), steady(empty.said()), tool + " " + flags);
            }
        }
    }

    /**
     * A tag has only the bytes $20 to $7E, so a text in another script is
     * blank in the file (BINARIES.md 3.2). A blank title or name is
     * {@code (untitled)} there, a blank composer does not have a tag, and a
     * blank converter is the default. A blank author is replaced by the
     * composer. The report must have the same texts.
     */
    @Test
    void aTextWithoutTheCharactersOfATagIsBlankInBothTrees() throws Exception {
        String greek = "\u0391\u03b2\u03b3";
        Version12.Tune fade = YmxsTest.fade();
        Version12.Tune other = new Version12.Tune(greek, greek, greek, fade.rate(), fade.table());
        BinariesTest.Tags tags = BinariesTest.tags(both("ymxs-to-sndh", json(other)));
        assertEquals("(untitled)", tags.text().get("TITL"));
        assertFalse(tags.text().containsKey("COMM"), "a composer without a character of a tag");
        assertEquals(Sndh.CONVERTER, tags.text().get("CONV"));
        byte[] two = org.ymxs.Text.write(Version12.multi(fade, other))
                .getBytes(StandardCharsets.UTF_8);
        assertEquals(List.of(fade.title(), "(untitled)"),
                BinariesTest.tags(both("ymxs-to-sndh", two, "-silent")).names());
        byte[] multi = both("ymxs-to-ymxr", two, "-silent");
        assertEquals(List.of(fade.title(), greek), Multi.read(multi).names(),
                "a tune file keeps the characters of its name");
        Ran set = same("ymxr-sndh", multi, "-t" + greek, "-c" + greek, "-w" + greek);
        tags = BinariesTest.tags(set.out());
        assertEquals("(untitled)", tags.text().get("TITL"));
        assertFalse(tags.text().containsKey("COMM"));
        assertEquals(Sndh.CONVERTER, tags.text().get("CONV"));
        assertEquals(List.of(fade.title(), "(untitled)"), tags.names());
        assertTrue(set.said().contains("the tags: TITL (untitled), CONV " + Sndh.CONVERTER + ", "),
                set.said());
        both("ymxs-to-prg", two);
        both("ymxr-prg", multi);

        // a tune with a composer, whose author does not have a character of a
        // tag
        String composed = new String(json(new Version12.Tune("One", "Co", "", fade.rate(),
                fade.table())), StandardCharsets.UTF_8).replaceFirst("\"composer\"",
                "\"author\": \"" + greek + "\", \"composer\"");
        assertEquals("Co", BinariesTest.tags(both("ymxs-to-sndh",
                composed.getBytes(StandardCharsets.UTF_8), "-silent")).text().get("COMM"));
    }

    /** More rows than 32 bits can count: the record of a tune that plays once
     *  must be complete in both trees. */
    @Test
    void aNumberOfRowsAbove32BitsIsTheSameInBothTrees() throws Exception {
        byte[] once = Files.readAllBytes(Path.of("doc/conformance/tunes/plays-once.ymxr"));
        assertArrayEquals(both("ymxr-trace", once, "-silent"),
                both("ymxr-trace", once, "-r4294967296"), "every row and the end");
    }

    /** The largest number of frames in {@code -fillNf}: both trees must report
     *  this number and the bytes of its slots. */
    @Test
    void theLargestFillIsTheSameErrorInBothTrees() throws Exception {
        Ran wrong = same("ymxr-prg", Files.readAllBytes(
                Path.of("doc/conformance/tunes/chambers.ymxr")), "-silent", "-fill2147483647f");
        assertEquals(1, wrong.exit(), wrong.said());
        assertTrue(wrong.said().startsWith("ymxr-prg: -fill2147483647f: 2147483647 frames ahead"
                + " are 2147483648 slots of "), wrong.said());
    }

    /** {@code ymxr-check} with an empty name must have an error, and not check
     *  the current directory. The Java tool has the verdict of a file that
     *  cannot be read, and the Go tool an error in the call (tools.md 19.5). */
    @Test
    void anEmptyNameIsNotTheCurrentDirectory() throws Exception {
        Ran java = ran(Path.of("bin"), "ymxr-check", new byte[0], "");
        assertEquals(1, java.exit(), java.said());
        assertTrue(new String(java.out(), StandardCharsets.UTF_8).contains("unreadable: "),
                java.said());
        assertEquals(2, ran(built(), "ymxr-check", new byte[0], "").exit());
    }

    /**
     * The white space around the text of {@code -t}, {@code -c} and
     * {@code -w} is left out, and a blank text counts as absent (tools.md
     * 12.1). With a space before it, the composer apache is not the flag
     * {@code -cap}.
     */
    @Test
    void theWhiteSpaceAroundATextIsLeftOutInBothTrees() throws Exception {
        byte[] json = json(YmxsTest.fade());
        byte[] tune = both("ymxs-to-ymxr", json, "-silent");
        for (String tool : List.of("ymxs-to-sndh", "ymxs-to-prg", "ymxr-sndh", "ymxr-prg")) {
            byte[] in = tool.startsWith("ymxs") ? json : tune;
            Ran wrong = same(tool, in, "-capache");
            assertEquals(2, wrong.exit(), wrong.said());
            assertTrue(wrong.said().contains("-capache"), wrong.said());
            assertArrayEquals(both(tool, in, "-tOne", "-cTwo words", "-wThree", "-silent"),
                    both(tool, in, "-t One", "-c Two words\t", "-w  Three ", "-silent"), tool);
            assertArrayEquals(both(tool, in, "-silent"),
                    both(tool, in, "-t ", "-c\t", "-w  ", "-silent"), tool);
        }
        Map<String, String> tags = BinariesTest.tags(both("ymxr-sndh", tune, "-c apache",
                "-t c", "-silent")).text();
        assertEquals("apache", tags.get("COMM"));
        assertEquals("c", tags.get("TITL"));
    }

    /** {@code ymxr-check} must report an unknown flag before it reads a file
     *  (tools.md 3.2), and so for a dump, a tune file, a file that is not
     *  there and standard input. */
    @Test
    void theCheckReportsAnUnknownFlagFirstInBothTrees() throws Exception {
        for (List<String> named : List.of(List.of("ym/test/Digidrum preempt, built.ym"),
                List.of("doc/conformance/tunes/circus.ymxr"), List.of("missing.ymxr"),
                List.<String>of())) {
            for (String flag : List.of("-lean", "-perf", "-pairsx", "-dtx8")) {
                List<String> flags = new ArrayList<>(named);
                flags.add(flag);
                Ran ran = same("ymxr-check", new byte[0], flags.toArray(new String[0]));
                assertEquals(2, ran.exit(), ran.said());
                assertEquals("ymxr-check: not a flag of the tool: " + flag + "\n", ran.said());
                assertEquals(0, ran.out().length);
            }
        }
    }

    /** In a directory, {@code ymxr-check} must select files only. A
     *  subdirectory can have a name with the extension of a dump or of a tune
     *  file (tools.md 8.1). */
    @Test
    void theCheckLeavesOutADirectoryNamedAsAFileInBothTrees() throws Exception {
        Path work = Files.createTempDirectory(scratch, "ymxr-parity");
        Path old = Files.createDirectory(work.resolve("old.ym"));
        Files.createDirectory(work.resolve("older.YMXR"));
        Files.createSymbolicLink(work.resolve("link.ym"), old);
        Files.copy(Path.of("doc/conformance/tunes/circus.ymxr"), work.resolve("circus.ymxr"));
        Ran ran = same("ymxr-check", new byte[0], work.toString());
        assertEquals("""
                circus.ymxr: the source, mapping and cut numbers pass the check
                0 dumps, 0 wrong, 1 tune file, 0 wrong
                """, new String(ran.out(), StandardCharsets.UTF_8));
        assertEquals(0, ran.exit(), ran.said());
        assertTrue(ran.said().startsWith("1 file to read\n"), ran.said());
    }

    /** A subtune with a blank name has its number in the report, and is
     *  {@code the tune} in a file with one subtune (tools.md 12.4). */
    @Test
    void aSubtuneWithoutANameHasItsNumberInBothTrees() throws Exception {
        byte[] multi = multiOf(List.of(BinariesTest.longMapped(15000),
                BinariesTest.longMapped(19000), BinariesTest.longMapped(5000)), "-n", "-n ",
                "-nThree");
        String said = same("ymxr-sndh", multi).said();
        List<String> copied = said.lines().filter(one -> one.startsWith("  the room ")).toList();
        assertEquals(1, copied.size(), said);
        assertTrue(copied.get(0).endsWith("init copies subtune 1, subtune 2, Three"), said);
        for (String name : List.of("subtune 1", "subtune 2", "Three")) {
            assertEquals(1, said.lines().filter(one -> one.startsWith("  " + name + " ")
                    && one.contains(" bound to ")).count(), name + " in " + said);
        }
        assertTrue(same("ymxr-sndh", BinariesTest.longMapped(5000)).said().lines().anyMatch(
                one -> one.startsWith("  the tune ") && one.contains(" bound to ")));
    }

    /** A tune file with an error does not have a record. The error must have
     *  the reason, also with {@code -silent} (tools.md 9.3). */
    @Test
    void aTuneFileWithoutARecordHasItsReasonInBothTrees() throws Exception {
        byte[] file = Files.readAllBytes(Path.of("doc/conformance/tunes/circus.ymxr"));
        Tune.putWord(file, 4, 5);
        String reason = "ymxr-trace: no record: version 5 has a DTX2 table, and this reads 7, 8,"
                + " 9, 10, 11, 12, 13, 14, 15, 16, 17 or 18: write the tune again with ym-to-ymxr"
                + " or ymxs-to-ymxr\n";
        Ran silent = same("ymxr-trace", file, "-silent");
        assertEquals(1, silent.exit(), silent.said());
        assertEquals(reason, silent.said());
        assertEquals("the tune file: " + file.length + " bytes\n" + reason,
                same("ymxr-trace", file).said());
    }

    /** The bytes after the frames of a dump are ignored (YMXS, ym.md 2.4), so
     *  {@code ymxr-check} must not print a message about them. */
    @Test
    void theBytesAfterTheFramesAreIgnoredInBothTrees() throws Exception {
        byte[] dump = Files.readAllBytes(Path.of("ym/test/Digidrum preempt, built.ym"));
        for (String end : List.of("End!", "xxxx")) {
            System.arraycopy(end.getBytes(StandardCharsets.US_ASCII), 0, dump, dump.length - 4,
                    4);
            Ran ran = same("ymxr-check", dump, "-silent");
            assertEquals(0, ran.exit(), end);
            assertEquals("", ran.said(), end);
            assertEquals("standard input: replays to its dump\n",
                    new String(ran.out(), StandardCharsets.UTF_8), end);
        }
    }

    /**
     * A file that cannot be read. The message must have its name once, and
     * then the reason, in the same words in both trees (tools.md 3.9). For
     * {@code ymxr-check} a file is a wrong dump and a directory ends the
     * tool. Only the Go tool ends for a file that is not there (19.5).
     */
    @Test
    void aFileThatCannotBeReadHasTheReasonInBothTrees() throws Exception {
        Path work = Files.createTempDirectory(scratch, "ymxr-parity");
        Path file = Files.writeString(work.resolve("file"), "text");
        Path closed = Files.writeString(work.resolve("closed"), "text");
        Path folder = Files.createDirectory(work.resolve("folder"));
        Files.setPosixFilePermissions(closed, Set.of());
        Files.setPosixFilePermissions(folder, Set.of());
        // root can read them all the same
        boolean denied = !Files.isReadable(closed) && !Files.isReadable(folder);
        String missing = work.resolve("missing").toString();
        Map<String, String> reasons = new TreeMap<>(Map.of(
                missing, "no such file or directory",
                work.toString(), "is a directory",
                file.resolve("below").toString(), "not a directory"));
        if (denied) {
            reasons.put(closed.toString(), "permission denied");
        }
        byte[] tune = Files.readAllBytes(Path.of("doc/conformance/tunes/circus.ymxr"));
        for (Map.Entry<String, String> one : reasons.entrySet()) {
            String message = ": cannot read " + one.getKey() + ": " + one.getValue() + "\n";
            for (String tool : List.of("ymxr-multi", "ymxr-sndh", "ymxr-prg", "ymxs-to-ymxr",
                    "ymxs-to-sndh", "ymxs-to-prg")) {
                Ran ran = same(tool, new byte[0], one.getKey());
                assertEquals(2, ran.exit(), ran.said());
                assertEquals(tool + message, ran.said());
            }
            for (String tool : List.of("ymxr-sndh", "ymxr-bind")) {
                Ran ran = same(tool, tune, "-host", "-use" + one.getKey());
                assertEquals(2, ran.exit(), ran.said());
                assertEquals(tool + message, ran.said());
            }
        }
        if (denied) {
            Ran dump = same("ymxr-check", new byte[0], "-silent", closed.toString());
            assertEquals(1, dump.exit(), dump.said());
            assertEquals("closed:\n  unreadable: permission denied\n1 dump, 1 wrong\n",
                    new String(dump.out(), StandardCharsets.UTF_8));
            Ran listed = same("ymxr-check", new byte[0], folder.toString());
            assertEquals(2, listed.exit(), listed.said());
            assertEquals("ymxr-check: cannot read " + folder + ": permission denied\n",
                    listed.said());
        }
        Files.setPosixFilePermissions(folder, PosixFilePermissions.fromString("rwx------"));
        assertEquals("missing:\n  unreadable: no such file or directory\n1 dump, 1 wrong\n",
                new String(ran(Path.of("bin"), "ymxr-check", new byte[0], missing).out(),
                        StandardCharsets.UTF_8));
        assertEquals("ymxr-check: cannot read " + missing + ": no such file or directory\n",
                ran(built(), "ymxr-check", new byte[0], missing).said());
    }

    /** The rows of a claim list are unsigned longs (SPEC.md 3.6), so two of
     *  2^31 and more in the wrong order are an error of the second one. */
    @Test
    void theOrderOfHighClaimRowsIsTheSameInBothTrees() throws Exception {
        byte[] file = Files.readAllBytes(Path.of("doc/conformance/tunes/claims.ymxr"));
        int first = Tune.getLong(file, Tune.CLAIMS_AT) + Claims.HEAD;
        Tune.putLong(file, first, 0x80000005);
        Tune.putLong(file, first + Claims.ENTRY, 0x80000001);
        for (String tool : List.of("ymxr-trace", "ymxr-bind")) {
            Ran wrong = same(tool, file, "-silent");
            assertEquals(1, wrong.exit(), wrong.said());
            assertTrue(wrong.said().contains("entry 2 of the claim list comes before entry 1: "),
                    wrong.said());
        }
    }

    /**
     * Names that are not valid UTF-8. The longest invalid part of a character
     * is one U+FFFD in both trees (BINARIES.md 6.1): in the multi file of two
     * tune files, and in the records of a multi file and of an SNDH file.
     */
    @Test
    void aNameThatIsNotUtf8IsTheSameInBothTrees() throws Exception {
        String first = "\u00FF\u00FEA\0";
        String second = "A\u00E2\u0082\0";
        List<byte[]> tunes = new ArrayList<>();
        for (String name : List.of(first, second)) {
            byte[] tune = Files.readAllBytes(Path.of("doc/conformance/tunes/circus.ymxr"));
            System.arraycopy(name.getBytes(StandardCharsets.ISO_8859_1), 0, tune,
                    Tune.getWord(tune, Tune.NAME_AT), 4);
            tunes.add(tune);
        }
        byte[] multi = multiOf(tunes);
        byte[] names = "\uFFFD\uFFFDA\0A\uFFFD\0".getBytes(StandardCharsets.UTF_8);
        assertArrayEquals(names, Arrays.copyOfRange(multi, 24, 24 + names.length));

        byte[] plain = multiOf(tunes, "-nxyA", "-nAxy");
        byte[] sndh = both("ymxr-sndh", plain, "-tAxyz", "-silent");
        String record = record(plain, "xyA\0Axy\0", first + second);
        assertTrue(record.contains("\"name\":\"\\ufffd\\ufffdA\"}"), record);
        assertTrue(record.contains("\"name\":\"A\\ufffd\"}"), record);
        record = record(sndh, "xyA\0Axy\0", first + second);
        assertTrue(record.contains("[\"\\ufffd\\ufffdA\",\"A\\ufffd\"]"), record);
        record = record(sndh, "Axyz", "A\u00E2\u0082z");
        assertTrue(record.contains("\"text\":\"A\\ufffdz\""), record);
    }

    /** The record of {@code ymxr-layout} for this file, with other bytes in
     *  place of a text. */
    private static String record(byte[] file, String text, String bytes) throws Exception {
        String all = new String(file, StandardCharsets.ISO_8859_1);
        assertTrue(all.contains(text), "the file has the text");
        return new String(both("ymxr-layout", all.replace(text, bytes)
                .getBytes(StandardCharsets.ISO_8859_1), "-silent"), StandardCharsets.US_ASCII);
    }

    /** The table and the rows of a tune that plays once (tools.md 9.2). */
    @Test
    void theReportOfATuneThatPlaysOnce() throws Exception {
        byte[] tune = Files.readAllBytes(Path.of("doc/conformance/tunes/plays-once.ymxr"));
        String said = same("ymxr-trace", tune).said();
        assertTrue(said.contains("4 rows of 30 columns, playing once\n"), said);
        assertTrue(said.contains("  the rows to record     one pass\n"), said);
        assertTrue(same("ymxr-bind", tune).said().contains(", playing once\n"));
    }

    /** With several tunes, an error and a note have the number of the tune
     *  (tools.md 3.9, 7.1 and 11.2). */
    @Test
    void aMessageHasTheNumberOfItsTune() throws Exception {
        Path bad = Files.createTempFile(scratch, "bad", ".ymxr");
        Files.writeString(bad, "x");
        assertEquals("ymxr-multi: subtune 2: not a YMXR file\n", same("ymxr-multi", new byte[0],
                "-silent", "doc/conformance/tunes/circus.ymxr", bad.toString()).said());
        String tune = "{\"title\":\"t\",\"composer\":\"\",\"writer\":\"\",\"rate\":%d,\"rows\":3,"
                + "\"repeat\":0,\"sources\":[],\"transformations\":[],\"registers\":"
                + "{\"r7\":[56,-1,-1]}}";
        for (String ring : List.of("-silent", "-m128")) {
            for (int second : new int[] {50, 70000}) {
                String said = same("ymxs-to-ymxr", ("{\"format\":\"ymxs\",\"version\":15,\"tunes\":["
                        + tune.formatted(50) + "," + tune.formatted(second) + "]}")
                        .getBytes(StandardCharsets.UTF_8), "-silent", "-k2", ring).said();
                assertTrue(said.contains(second == 50 ? "  tune 2: padded: the loop's 3 rows"
                        : "ymxs-to-ymxr: tune 2: a frame rate of 70000, "), said);
            }
        }
    }

    /** -raster and -restore are not -rROWS, and the last -rROWS and the last
     *  -copies count (tools.md 3.1 and 3.2). */
    @Test
    void flagsThatBeginAlikeAndRepeatedFlags() throws Exception {
        byte[] tune = Files.readAllBytes(Path.of("doc/conformance/tunes/circus.ymxr"));
        byte[] dump = Files.readAllBytes(Path.of("ym/test/DBA 2.ym"));
        for (String flag : List.of("-raster", "-restore", "-restore5")) {
            for (String tool : List.of("ymxr-trace", "ym-to-ymxr")) {
                Ran ran = same(tool, tool.equals("ymxr-trace") ? tune : dump, "-silent", flag);
                assertEquals(2, ran.exit());
                assertEquals(tool + ": not a flag of the tool: " + flag + "\n", ran.said());
            }
        }
        assertEquals(2, same("ymxr-trace", tune, "-silent", "-r5", "-rx").exit());
        assertEquals(10, new String(both("ymxr-trace", tune, "-silent", "-r5", "-r9"),
                StandardCharsets.US_ASCII).lines().count());
        assertTrue(same("ym-to-ymxr", dump, "-dtx3", "-copies0.5", "-copies").said()
                .contains("yes, the opening passes alone"));
    }

    /** The report is UTF-8 in the locale C, and its first column is 22
     *  characters (tools.md 1.4). */
    @Test
    void aTitleOutsideAsciiInTheLocaleC() throws Exception {
        LOCALE.set("C");
        try {
            String said = same("ymxs-to-ymxr", ("{\"format\":\"ymxs\",\"version\":15,\"tunes\":[{"
                    + "\"title\":\"Caf\u00e9 \ud83d\ude00\",\"composer\":\"\",\"writer\":\"\",\"rate\":50,"
                    + "\"rows\":2,\"repeat\":0,\"sources\":[],\"transformations\":[],\"registers\":"
                    + "{\"r7\":[56,-1]}}]}").getBytes(StandardCharsets.UTF_8)).said();
            assertTrue(said.contains("\n  Caf\u00e9 \ud83d\ude00" + " ".repeat(17) + "2 rows at 50 Hz"),
                    said);
        } finally {
            LOCALE.remove();
        }
    }

    /** A change on a timer that the tune never starts does not select a
     *  transformation (SPEC.md 3.4.1). */
    @Test
    void aChangeOutsideTheTuneSelectsNoTransformation() throws Exception {
        for (int n : new int[] {1, 127}) {
            byte[] file = both("ymxs-to-ymxr", outside(n), "-silent");
            assertEquals(n, TuneFile.read(file).transformations().size());
        }
    }

    /** A tune whose Timer A selects transformations 2 to n + 1, and whose
     *  Timer B, which no row starts, selects transformation 1. */
    private static byte[] outside(int n) {
        int rows = Math.max(n, 2);
        String unset = ",-1".repeat(rows - 1) + "]";
        StringBuilder lists = new StringBuilder();
        StringBuilder mapping = new StringBuilder();
        for (int i = 0; i <= n; i++) {
            lists.append(i == 0 ? "" : ",").append("{\"name\":\"t").append(i)
                    .append("\",\"entries\":[").append(i % 16)
                    .append(",1,2,3,4,5,6,7,8,9,10,11,12,13,14,15]}");
        }
        for (int i = 0; i < rows; i++) {
            mapping.append(i == 0 ? "" : ",").append(i < n ? i + 2 : -1);
        }
        return ("{\"format\":\"ymxs\",\"version\":15,\"tunes\":[{\"title\":\"t\",\"composer\":\"\","
                + "\"writer\":\"\",\"rate\":50,\"rows\":" + rows + ",\"repeat\":0,\"sources\":["
                + "{\"name\":\"a\",\"repeat\":0,\"values\":[15,13]}],\"transformations\":[" + lists
                + "],\"registers\":{\"r7\":[56" + unset + "},\"timerA\":{\"source\":[1" + unset
                + ",\"target\":[8" + unset + ",\"prescaler\":[50" + unset + ",\"count\":[200" + unset
                + ",\"timerReset\":[1" + unset + ",\"placeReset\":[1" + unset
                + ",\"mapping\":{\"r8\":[" + mapping + "]}},\"timerB\":{\"mapping\":{\"r9\":[1" + unset
                + "}}}]}").getBytes(StandardCharsets.UTF_8);
    }

    /** The play entry of a set with a front branches over the front, so the
     *  limit of the tag block is 250 bytes lower (BINARIES.md 3.3). */
    @Test
    void theFrontCountsInTheReachOfThePlayEntry() throws Exception {
        for (int title : new int[] {32300, 32400}) {
            Ran ran = same("ymxr-sndh", new byte[0], "-silent", "-t" + "x".repeat(title),
                    "doc/conformance/tunes/mapped.ymxr", "doc/conformance/tunes/sync.ymxr");
            if (title == 32300) {
                assertEquals(0, ran.exit(), ran.said());
                assertEquals(Sndh.even(Tune.getWord(ran.out(), 2) + 2) + 250 + 8,
                        8 + 2 + Tune.getWord(ran.out(), 10));
            } else {
                assertEquals(1, ran.exit());
                assertEquals("ymxr-sndh: the play entry branches 32768 bytes, over the tag block"
                        + " and the front, and a bra.w reaches 32767\n", ran.said());
            }
        }
    }

    /** A closed pipe is a failed write in both trees: one line, and exit code
     *  2. A call without output has its exit code (tools.md 3.5, 3.6). */
    @Test
    void aClosedPipeIsReported() throws Exception {
        String circus = ConformanceTest.TUNES.resolve("circus.ymxr").toString();
        byte[] tune = Files.readAllBytes(Path.of(circus));
        for (Path where : List.of(Path.of("bin"), built())) {
            for (String tool : List.of("ymxr-trace", "ymxr-bind", "ymxr-check")) {
                assertEquals("2 " + tool + ": cannot write standard output\n",
                        closedPipe(tune, where.resolve(tool).toString()));
            }
            assertEquals("2 ymxr-check: cannot write standard output\n",
                    closedPipe(new byte[0], where.resolve("ymxr-check").toString(), circus));
            assertEquals("1 ymxr-bind: not a YMXR file\n",
                    closedPipe(new byte[8], where.resolve("ymxr-bind").toString()));
        }
    }

    /** Runs a tool with a closed pipe as its output, and returns its exit
     *  code and standard error. The shell reads a line first, so the tool
     *  starts after the pipe is closed. */
    static String closedPipe(byte[] in, String... command) throws Exception {
        List<String> whole = new ArrayList<>(List.of("sh", "-c", "read -r line; exec \"$@\"", "sh"));
        whole.addAll(List.of(command));
        whole.add("-silent");
        Parallel.PROGRAMS.acquire();
        try {
            Process ran = new ProcessBuilder(whole).start();
            ran.getInputStream().close();
            try (var to = ran.getOutputStream()) {
                to.write('\n');
                to.write(in);
            }
            String said = new String(ran.getErrorStream().readAllBytes(), StandardCharsets.UTF_8);
            return ran.waitFor() + " " + said;
        } finally {
            Parallel.PROGRAMS.release();
        }
    }

    /** The layout record of every file in the binaries kit, for the seven
     *  kinds of BINARIES.md 6. */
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
     * Files of the kit that are cut off: one byte after the start of each
     * part of the record, and in the stub of the program, before SNDH. Both
     * must write the same record, or the message of tools.md 9.7 if the
     * record reads after the end.
     */
    @Test
    void aFileCutShortReadsTheSameInBothTrees() throws Exception {
        Path kit = Path.of("doc", "conformance-binaries");
        Pattern at = Pattern.compile("\"at\":(\\d+)");
        for (String name : List.of("two.snd", "two.prg", "rates.prg", "player.bin",
                "banked.ymt", "bank.ymi")) {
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
     * A file with a damaged long: an offset or a size near the largest value,
     * or an SNDH file without a subtune. Both must write the same record, or
     * the message of tools.md 9.7, which for a multi file is that of
     * BINARIES.md 0.4. Each row has the file, the offset of the long, and its
     * value.
     */
    @Test
    void aDamagedOffsetReadsTheSameInBothTrees() throws Exception {
        Path files = Path.of("doc", "conformance-binaries", "files");
        byte[] one = Files.readAllBytes(files.resolve("one.snd"));
        int core = Sndh.coreAt(one, Sndh.even(new String(one, StandardCharsets.ISO_8859_1)
                .indexOf("HDNS") + 4));
        record Case(String name, int at, int value) {
        }
        for (Case c : List.of(
                // the subtune table of a host player, and its workspace
                new Case("player.bin", Tune.getWord(Files.readAllBytes(
                        files.resolve("player.bin")), Host.CORE_AT) + 28, 0x7FFFFFFC),
                new Case("player.bin", Host.WORK_AT, 0x80000001),
                // where a tune of a set is, and its size
                new Case("named.ymxr", 8, 0x80000001),
                new Case("named.ymxr", 12, 0x80000001),
                // the workspace of an SNDH file, and a subtune table that is
                // two zero bytes
                new Case("one.snd", core + 32, 0x80000001),
                new Case("one.snd", core + 28, zeros(one) - core),
                // the core of a program
                new Case("two.prg", 28 + 20, 0xFF000000))) {
            byte[] in = Files.readAllBytes(files.resolve(c.name()));
            Tune.putLong(in, c.at(), c.value());
            Ran java = ran(Path.of("bin"), "ymxr-layout", in);
            Ran go = ran(built(), "ymxr-layout", in);
            String where = c.toString();
            boolean multi = c.name().equals("named.ymxr");
            assertTrue(java.exit() == 0 && !multi || java.said().contains(multi
                    ? "tune 1 is at " : "the record runs past the file's " + in.length + " bytes"),
                    where + ": " + java.said());
            assertEquals(java.exit(), go.exit(), where + " exits the same: " + go.said());
            assertArrayEquals(java.out(), go.out(), where + " writes the same bytes");
            assertEquals(java.said(), go.said(), where + " reports the same");
        }
    }

    /** Multi files with an error (BINARIES.md 0.4): without a tune, and with
     *  one outside the file. ymxr-layout has the message of ymxr-sndh and does
     *  not write a record. A file that ends after its entries has empty
     *  names. */
    @Test
    void aDamagedMultiFileReadsTheSameInBothTrees() throws Exception {
        byte[] none = {'Y', 'M', 'X', 'M', 0, 9, 0, 0};
        byte[] outside = {'Y', 'M', 'X', 'M', 0, 9, 0, 1, -1, -1, -1, -1, 0, 0, 0, 4, 'a', 0, 0, 0};
        for (byte[] file : List.of(none, outside)) {
            Ran sndh = same("ymxr-sndh", file, "-silent");
            Ran layout = same("ymxr-layout", file, "-silent");
            assertEquals(1, sndh.exit(), sndh.said());
            assertEquals(1, layout.exit(), layout.said());
            assertEquals(sndh.said().replace("ymxr-sndh:", "ymxr-layout:"), layout.said());
            assertEquals(0, layout.out().length);
        }
        byte[] ends = Arrays.copyOf(new byte[] {'Y', 'M', 'X', 'M', 0, 9, 0, 99}, 8 + 8 * 99);
        Ran sndh = same("ymxr-sndh", ends, "-silent");
        assertEquals(1, sndh.exit(), sndh.said());
        assertTrue(sndh.said().contains("subtune 1: not a YMXR file"), sndh.said());
        String record = new String(both("ymxr-layout", ends, "-silent"), StandardCharsets.US_ASCII);
        assertEquals(99, record.split("\"name\":\"\"", -1).length - 1, record);
    }

    /** Where the last two zero bytes at an even offset of a file are. */
    private static int zeros(byte[] file) {
        int at = file.length - 2 & ~1;
        while (Tune.getWord(file, at) != 0) {
            at -= 2;
        }
        return at;
    }

    /**
     * An SNDH file with a damaged byte in a tag: in its name, in the count,
     * in the rate, and in its text, which is Latin-1. Both must report the
     * same message of BINARIES.md 4.5, or write the same file. The third case
     * has a composer with a letter that is not ASCII.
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

    /** The longs of a file do not have a sign: the highest number of rows for
     *  a program, and an offset after the end of a multi file. */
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

    /** Two YM3 dumps, which do not have a header: both trees must read the
     *  same fourteen vectors. In YM3b the loop frame comes after them, least
     *  significant byte first. */
    @Test
    void aYm3DumpConvertsTheSameInBothTrees() throws Exception {
        for (String format : List.of("YM3!", "YM3b")) {
            int loop = format.equals("YM3b") ? 5 : 0;
            byte[] data = new byte[4 + 14 * 40 + (loop > 0 ? 4 : 0)];
            System.arraycopy(format.getBytes(StandardCharsets.US_ASCII), 0, data, 0, 4);
            for (int r = 0; r < 14; r++) {
                for (int frame = 0; frame < 40; frame++) {
                    data[4 + r * 40 + frame] = (byte) ((r * 7 + frame * 3) & 0x0F);
                }
            }
            if (loop > 0) {
                data[data.length - 4] = (byte) loop;
            }
            byte[] tune = both("ym-to-ymxr", data, "-silent");
            assertEquals(loop, TuneFile.read(tune).table().repeat(), format + ": the repeat row");
            both("ym-to-ymxs", data, "-silent");
            assertEquals(0, same("ymxr-check", data, "-silent").exit(), format);
        }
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
     * A frame rate that does not fit in the word at 6. A rate in YMXS can be
     * up to 2,147,483,647 (YMXS, SPEC.md 1.3), and the word can have 1 to
     * 65,535. Both must report an error instead of writing the low sixteen
     * bits. {@code WriterTest} tests the limits. A dump cannot have such a
     * rate, because it is a word there too.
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
     * Tune files with an error in the table, for each of which SPEC.md 3.3.4
     * has a message: a table that is not in the file, an offset with bit 31
     * set, and a table of another variant. The last file has a table of
     * 33,554,432 rows, which would need a gigabyte. The reader must report
     * this from the header, without unpacking (SPEC.md 3.3.3).
     * {@link #aMappedTuneFileReadsTheSameInBothTrees} has a file that is cut
     * off in its source index.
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
        // the first source as a DTX0 table (SPEC.md 3.1.2)
        byte[] source = Files.readAllBytes(Path.of("doc", "conformance", "tunes",
                "voices.ymxr"));
        int first = Tune.getLong(source, Tune.indexAt(Tune.getWord(source, 4)));
        source[(first & ~Tune.COUNTED) + 3] = 0;
        for (byte[] wrong : List.of(far, high, variant, rows, source)) {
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
     * A tune file with damage in its table or in a source, which the reader of
     * DTX reports (SPEC.md 3.3): a column that repeats at another row, an
     * offset that is not a multiple of k, a stream that is cut off, or a
     * source with more rows than the file. Both trees write that one line, and
     * ymxr-check has the results of the other files as well.
     */
    @Test
    void aDamagedTuneFileIsOneLineInBothTrees() throws Exception {
        Path kit = Path.of("doc", "conformance", "tunes");
        byte[] claims = Files.readAllBytes(kit.resolve("claims.ymxr"));
        byte[] circus = Files.readAllBytes(kit.resolve("circus.ymxr"));
        byte[] cut = Arrays.copyOf(circus, 313);
        Map<String, byte[]> damaged = Map.of(
                "column 8 does not repeat at row 2", with(claims, 381, 0xFE),
                "column 16 has an offset of 3 bytes, not a multiple of k of 2",
                with(claims, 417, 0xFD),
                "column 16 has an offset of 5 bytes, not a multiple of k of 2",
                with(claims, 417, 0xFB),
                "column 10: truncated word offsets", cut,
                "a payload of 12 bytes is short of 2147483660",
                with(Files.readAllBytes(kit.resolve("envelope.ymxr")), 392, 0x40));
        for (Map.Entry<String, byte[]> one : damaged.entrySet()) {
            Ran bind = same("ymxr-bind", one.getValue(), "-silent");
            assertEquals(1, bind.exit(), bind.said());
            assertEquals("ymxr-bind: " + one.getKey() + "\n", bind.said());
            Ran check = same("ymxr-check", one.getValue(), "-silent");
            assertEquals(1, check.exit(), check.said());
            assertEquals("standard input:\n  the tune file does not read: " + one.getKey() + "\n",
                    new String(check.out(), StandardCharsets.UTF_8));
        }
        String good = kit.resolve("circus.ymxr").toString();
        Ran several = same("ymxr-check", new byte[0], "-silent", good,
                Files.write(scratch.resolve("cut.ymxr"), cut).toString(), good);
        assertEquals(1, several.exit(), several.said());
        assertTrue(new String(several.out(), StandardCharsets.UTF_8)
                .endsWith("0 dumps, 0 wrong, 3 tune files, 1 wrong\n"));

        // ymxr-prg unpacks the table in an SNDH file for its warnings alone:
        // it writes the program of a damaged file too
        byte[] file = both("ymxr-sndh", circus, "-silent");
        int core = Sndh.coreAt(file, Sndh.even(Tune.getWord(file, 2) + 2));
        int tune = core + Tune.getLong(file, core + Tune.getLong(file,
                core + Sndh.CORE_TABLE_AT) + 2);
        int table = tune + Tune.getLong(file, tune + Bound.IMAGE_AT)
                + Tune.getLong(file, tune + Bound.TABLE_AT);
        assertEquals(0, same("ymxr-prg", with(file, table + 201, 0xFF), "-silent").exit());
    }

    /** The file with another byte at this place. */
    private static byte[] with(byte[] file, int at, int value) {
        byte[] out = file.clone();
        assertNotEquals((byte) value, out[at], "the byte is another one");
        out[at] = (byte) value;
        return out;
    }

    /**
     * An SNDH file with an offset after its end, as in a damaged file: the
     * offset of the subtune table, of a bound tune, or of its image. The
     * offsets do not have a sign, except that of an image. The other files
     * are cut off, in the tune, in the image, and before the last byte. Both
     * must report the message of BINARIES.md 4.5 and not write a program. In
     * a set with different rates this comes before the rate of a subtune is
     * read. The record has the message of tools.md 9.7.
     */
    @Test
    void anSndhFileWithAnOffsetPastItsEndIsOneLineInBothTrees() throws Exception {
        byte[] file = Files.readAllBytes(Path.of("doc", "conformance-binaries", "files",
                "two.snd"));
        int core = Sndh.even(Tune.getWord(file, 2) + 2);
        int table = core + Tune.getLong(file, core + Sndh.CORE_TABLE_AT);
        int tune = core + Tune.getLong(file, table + 2);
        List<byte[]> cases = new ArrayList<>();
        for (int at : List.of(core + Sndh.CORE_TABLE_AT, table + 2, tune + Bound.IMAGE_AT)) {
            for (int value : List.of(0x00FFFFFE, at == tune + Bound.IMAGE_AT ? 0x80000000
                    : 0xFFFFFFF0)) {
                byte[] wrong = file.clone();
                Tune.putLong(wrong, at, value);
                cases.add(wrong);
            }
        }
        for (int end : List.of(tune + 40, tune + Tune.getLong(file, tune + Bound.IMAGE_AT) + 40,
                file.length - 1)) {
            cases.add(Arrays.copyOf(file, end));
        }
        byte[] sixty = Files.readAllBytes(Path.of("doc", "conformance", "tunes",
                "chambers.ymxr"));
        String fifty = Files.write(scratch.resolve("fifty.ymxr"), sixty).toString();
        Tune.putWord(sixty, Tune.FRAME_RATE_AT, 60);
        byte[] rates = both("ymxr-sndh", new byte[0], "-silent", fifty,
                Files.write(scratch.resolve("sixty.ymxr"), sixty).toString());
        core = Sndh.coreAt(rates, Tune.getWord(rates, 2) + 2);
        Tune.putLong(rates, core + Tune.getLong(rates, core + Sndh.CORE_TABLE_AT) + 2,
                0xFFFFFFF4);
        cases.add(rates);
        for (byte[] wrong : cases) {
            Ran java = same("ymxr-prg", wrong, "-silent");
            assertEquals(1, java.exit(), "an offset past the end is an error: " + java.said());
            assertEquals(0, java.out().length, "an error leaves standard output empty");
            assertEquals("ymxr-prg: the SNDH file's offsets run past its " + wrong.length
                    + " bytes\n", java.said());
            java = same("ymxr-layout", wrong, "-silent");
            assertEquals(1, java.exit(), java.said());
            assertEquals("ymxr-layout: the record runs past the file's " + wrong.length
                    + " bytes\n", java.said());
        }
        // The SNDH file in a program ends before the four bytes of the
        // relocation table.
        byte[] program = Files.readAllBytes(Path.of("doc", "conformance-binaries", "files",
                "two.prg"));
        for (int left : List.of(4, 5, 10)) {
            byte[] cut = Arrays.copyOf(program, program.length - left);
            Ran java = same("ymxr-layout", cut, "-silent");
            assertEquals(left == 4 ? "" : "ymxr-layout: the record runs past the file's "
                    + cut.length + " bytes\n", java.said(), left + " bytes less");
        }
    }

    /**
     * An SNDH file with a number that is not valid: a count of 00, a bound
     * tune at 0 Hz, and a rate above 65,535 in the clock tag, one of them
     * above 2^31. Both must report the message of BINARIES.md 4.5, with and
     * without a report. The record has the message for the tags.
     */
    @Test
    void aNumberOutsideItsLimitsInAnSndhFileIsOneLineInBothTrees() throws Exception {
        byte[] tune = Files.readAllBytes(Path.of("doc", "conformance", "tunes", "chambers.ymxr"));
        byte[] count = both("ymxr-sndh", tune, "-silent", "-buffered");
        int at = new String(count, StandardCharsets.ISO_8859_1).indexOf("##01");
        count[at + 3] = '0';
        byte[] rate = both("ymxr-sndh", tune, "-silent");
        int core = Sndh.coreAt(rate, Tune.getWord(rate, 2) + 2);
        int first = core + Tune.getLong(rate, core + Tune.getLong(rate, core
                + Sndh.CORE_TABLE_AT) + 2);
        Tune.putWord(rate, first + Tune.FRAME_RATE_AT, 0);
        byte[] fast = tune.clone();
        Tune.putWord(fast, Tune.FRAME_RATE_AT, Tune.MOST_RATE);
        fast = both("ymxr-sndh", fast, "-silent");
        assertEquals(0, same("ymxr-prg", fast).exit(), "65,535 Hz is a rate");
        at = new String(fast, StandardCharsets.ISO_8859_1).indexOf("TC65535\0FLAG");
        byte[] clock = fast.clone();
        clock[at + 6] = '6';
        byte[] signed = fast.clone();
        Arrays.fill(signed, at + 7, at + 12, (byte) '9');
        Map<byte[], String> cases = new java.util.LinkedHashMap<>();
        cases.put(count, "the SNDH file's tags have no '##' subtune count");
        cases.put(rate, "subtune 1 plays at 0 Hz: an SNDH file records a rate of 1 Hz or more");
        cases.put(clock, "the SNDH file's clock tag has a rate above 65535 Hz");
        cases.put(signed, "the SNDH file's clock tag has a rate above 65535 Hz");
        for (Map.Entry<byte[], String> one : cases.entrySet()) {
            for (String[] flags : new String[][] {{}, {"-silent"}}) {
                Ran java = same("ymxr-prg", one.getKey(), flags);
                assertEquals(1, java.exit(), java.said());
                assertEquals(0, java.out().length, "an error leaves standard output empty");
                assertEquals("ymxr-prg: " + one.getValue() + "\n", java.said());
            }
            Ran java = same("ymxr-layout", one.getKey(), "-silent");
            assertEquals(one.getKey() == rate ? "" : "ymxr-layout: " + one.getValue() + "\n",
                    java.said());
        }
    }

    /** An SNDH file with a table that has more rows than a tune can have
     *  (SPEC.md 3.3.3). The table is not unpacked for the warnings, and both
     *  must write the same program. */
    @Test
    void anSndhFileWithTooManyRowsIsAProgramInBothTrees() throws Exception {
        byte[] file = both("ymxr-sndh", Files.readAllBytes(Path.of("doc", "conformance", "tunes",
                "circus.ymxr")), "-silent");
        int core = Sndh.coreAt(file, Tune.getWord(file, 2) + 2);
        int tune = core + Tune.getLong(file, core + Tune.getLong(file, core
                + Sndh.CORE_TABLE_AT) + 2);
        Tune.putLong(file, tune + Tune.getLong(file, tune + Bound.IMAGE_AT)
                + Tune.getLong(file, tune + Bound.TABLE_AT) + 4, Tune.MOST_ROWS + 64);
        Ran java = same("ymxr-prg", file, "-silent");
        assertEquals("", java.said());
        assertEquals(0, java.exit());
    }

    /**
     * A tune file whose name is at offset 32,767, or that has such an offset.
     * Bits 7 to 4 of byte 10 belong to this offset in a tune file, but are
     * flags in a bound tune (BINARIES.md 1.1). The bound tune must therefore
     * be the same as without the offset, except for its low 12 bits.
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
     * A tune file whose sources do not have bit 7 in the last row, as in a
     * damaged file (SPEC.md 3.2.1). The model for the warnings of tools.md
     * 12.6 ends such a source at its last row, so both must write the
     * program.
     */
    @Test
    void aSourceWithoutAMarkerIsAProgramInBothTrees() throws Exception {
        byte[] file = ran(Path.of("bin"), "ym-to-ymxr", Files.readAllBytes(Path.of("ym", "test",
                "Turrican - world 4-3.ym")), "-silent").out();
        int index = Tune.indexAt(Tune.getWord(file, 4));
        int sources = TuneFile.read(file).sources().size();
        assertTrue(sources > 0, "the dump starts a source");
        for (int i = 0; i < sources; i++) {
            // a source of a dump has one column after a header of 16 bytes
            int at = Tune.getLong(file, index + 4 * i) & ~Tune.COUNTED;
            file[at + 16 + Tune.getLong(file, at + 4) - 1] &= 0x7F;
        }
        Ran java = same("ymxr-prg", file, "-silent");
        assertEquals(0, java.exit(), java.said());
    }

    /**
     * Compares {@code bin/ymxr-set} with the four calls that it replaces
     * (tools.md 16.6). The script converts each dump, and makes a multi file,
     * an SNDH file and a program with the Go tools, which it builds. The four
     * calls of README.md with the Java tools must write the same program. The
     * last case is without {@code -k1} in the call of the script, because that
     * is the default for DTX7.
     */
    @Test
    void theSetScriptWritesWhatItsFourCallsWrite() throws Exception {
        List<Path> two = twoDumps();
        // the flags for ym-to-ymxr, for ymxr-multi and for ymxr-sndh
        for (String[] flags : new String[][] {{"", "", ""}, {"", "", "-carried"},
                {"-dtx3 -k1 -period2", "-dtx5 -cap40 -d1", ""},
                {"-k1", "-dtx7 -d1 -extra100", ""}}) {
            List<byte[]> tunes = new ArrayList<>();
            for (Path dump : two) {
                tunes.add(both("ym-to-ymxr", Files.readAllBytes(dump), silent(flags[0])));
            }
            byte[] sndh = both("ymxr-sndh", multiOf(tunes, silent(flags[1])), silent(flags[2]));
            // the last format flag of the script's call is that of ymxr-multi
            List<String> args = new ArrayList<>(List.of(silent(
                    (flags[1].startsWith("-dtx7") ? "" : flags[0] + " ") + flags[1] + " "
                    + flags[2])));
            two.forEach(dump -> args.add(dump.toString()));
            Ran script = ran(Path.of("bin"), "ymxr-set", new byte[0], args.toArray(String[]::new));
            assertEquals(0, script.exit(), "the script runs: " + script.said());
            assertArrayEquals(both("ymxr-prg", sndh, "-silent"), script.out(),
                    args + ": the script writes the program the four calls write");
        }
        assertEquals(2, ran(Path.of("bin"), "ymxr-set", new byte[0], "-pairs",
                two.get(0).toString()).exit(), "a set has one ring in a page");
        assertEquals(2, ran(Path.of("bin"), "ymxr-set", new byte[0], "-period2",
                two.get(0).toString()).exit(), "DTX7 does not have a period multiple");
    }

    /** The two play scripts (tools.md 16.1, 16.2), with {@code true} in place
     *  of the emulator. Each leaves its program in a directory, and that must
     *  be the program of the tools with the same flags. A single dump in DTX7
     *  is packed with {@code -pairs}, and a set at unit 1. */
    @Test
    void thePlayScriptsMakeTheProgramOfTheTools() throws Exception {
        List<Path> two = twoDumps();
        List<String> stems = new ArrayList<>();
        two.forEach(dump -> stems.add(dump.getFileName().toString().replaceFirst("\\.ym$", "")));
        byte[] dump = Files.readAllBytes(two.get(0));
        byte[] structure = both("ym-to-ymxs", dump, "-silent");
        Path file = Files.write(scratch.resolve("played.ymxs"), structure);
        for (String flags : List.of("", "-dtx5 -k1 -cap40 -period2 -d1", "-dtx7 -d1 -extra100",
                "-dtx7 -k2 -m96", "-dtx6")) {
            byte[] tune = both("ym-to-ymxr", dump, silent(flags
                    + (flags.isEmpty() || flags.startsWith("-dtx7") ? " -pairs" : "")));
            byte[] sndh = both("ymxr-sndh", tune, "-t" + stems.get(0), "-silent");
            assertArrayEquals(both("ymxr-prg", sndh, "-silent"),
                    played("play.sh", flags, two.get(0)), "play.sh " + flags);
            assertArrayEquals(both("ymxs-to-prg", structure, silent(flags)),
                    played("play-ymxs.sh", flags, file), "play-ymxs.sh " + flags);
        }
        Path capitals = Files.write(scratch.resolve("CAPITALS.JSON"), structure);
        assertArrayEquals(both("ymxs-to-prg", structure, "-silent"),
                played("play-ymxs.sh", "", capitals), "a structure in capital letters");
        assertEquals(2, ran(Path.of("ym"), "play-ymxs.sh", new byte[0], capitals.toString(),
                file.toString()).exit(), "two structures");
        assertArrayEquals(structure, Files.readAllBytes(capitals), "the structure is not written");
        List<byte[]> tunes = new ArrayList<>();
        for (Path one : two) {
            tunes.add(both("ym-to-ymxr", Files.readAllBytes(one), "-k1", "-silent"));
        }
        byte[] set = both("ymxr-sndh", multiOf(tunes, "-n" + stems.get(0), "-n" + stems.get(1),
                "-dtx7", "-d1", "-extra0", "-silent"), "-t" + stems.get(0), "-silent");
        assertArrayEquals(both("ymxr-prg", set, "-silent"),
                played("play.sh", "-dtx7 -d1 -extra0", two.get(0), two.get(1)), "a set");
        for (String wrong : List.of("-pairs", "-period2")) {
            assertEquals(2, ran(Path.of("ym"), "play.sh", new byte[0], wrong,
                    two.get(0).toString(), two.get(1).toString()).exit(), wrong + " for a set");
        }
        aSetWithoutAnSndhFileHasAProgram();
    }

    /** A set with a rate other than 50 Hz and an effect on Timer C does not
     *  have an SNDH file (BINARIES.md 3.3). ym/play.sh makes its program from
     *  the tune files. */
    private void aSetWithoutAnSndhFileHasAProgram() throws Exception {
        List<Path> files = new ArrayList<>();
        List<byte[]> tunes = new ArrayList<>();
        for (String[] of : new String[][] {{"fifty", "50", "timerA"}, {"sixty", "60", "timerC"}}) {
            byte[] tune = both("ymxs-to-ymxr", """
                    {"format": "ymxs", "version": 15, "tunes": [{"title": "%s",
                      "composer": "", "writer": "", "rate": %s, "rows": 2, "repeat": 0,
                      "sources": [{"name": "s", "repeat": 0, "values": [12, 0]}],
                      "transformations": [], "registers": {},
                      "%s": {"source": [1, -1], "target": [8, -1],
                        "prescaler": [200, -1], "count": [100, -1]}}]}
                    """.formatted((Object[]) of).getBytes(StandardCharsets.UTF_8), "-silent");
            tunes.add(tune);
            files.add(Files.write(scratch.resolve(of[0] + ".ymxr"), tune));
        }
        byte[] multi = multiOf(tunes, "-nfifty", "-nsixty", "-silent");
        assertEquals(1, ran(Path.of("bin"), "ymxr-sndh", multi, "-silent").exit());
        assertArrayEquals(both("ymxr-prg", multi, "-tfifty", "-silent"),
                played("play.sh", "", files.toArray(Path[]::new)), "a set without an SNDH file");
    }

    /** {@code -silent} leaves out the report, and not its notes (tools.md
     *  3.3). */
    @Test
    void theNotesOfASetAreAlsoPrintedWithSilent() throws Exception {
        String tune = "doc/conformance/tunes/synergy.ymxr";
        for (Path tools : List.of(Path.of("bin"), built())) {
            Ran ran = ran(tools, "ymxr-multi", new byte[0], "-silent", "-dtx3", "-m100",
                    tune);
            assertEquals(0, ran.exit(), ran.said());
            assertEquals("  the ring is 90 bytes: a multiple of the period within the player's reach",
                    ran.said().stripTrailing(), tools.toString());
        }
    }

    /** Two dumps for the scripts. Each flag for the packer in these tests
     *  changes the file of the first one. */
    private static List<Path> twoDumps() {
        return List.of(Path.of("ym/test/Turrican - world 4-3.ym"),
                Path.of("ym/test/Turrican 2 - world completed 1.ym"));
    }

    /** The program that a play script leaves. */
    private static byte[] played(String script, String flags, Path... files) throws Exception {
        List<String> args = new ArrayList<>(List.of(silent(flags)));
        List.of(files).forEach(file -> args.add(file.toString()));
        Ran ran = ran(Path.of("ym"), script, new byte[0], args.toArray(String[]::new));
        assertEquals(0, ran.exit(), script + ": " + ran.said());
        Matcher under = Pattern.compile("TUNE\\.PRG (?:is|are) under (.*)").matcher(ran.said());
        assertTrue(under.find(), ran.said());
        Path work = Path.of(under.group(1));
        byte[] program = Files.readAllBytes(work.resolve("TUNE.PRG"));
        try (Stream<Path> all = Files.walk(work)) {
            for (Path one : all.sorted(Comparator.reverseOrder()).toList()) {
                Files.delete(one);
            }
        }
        return program;
    }

    /** These flags, which are separated by spaces, and {@code -silent}. */
    private static String[] silent(String flags) {
        return (flags + " -silent").strip().split(" +");
    }
}
