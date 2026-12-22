package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The WebAssembly module against the executables (doc/tools.md 20.5): the
 * sixteen tools built for WASI as ymxr.wasm, run under Node through the
 * host the module ships with ({@code wasm/ymxr-node.mjs}), write the bytes,
 * the report and the exit code the Go executables write for the same call.
 * The five of YMXS are its commands at the version go.mod requires.
 *
 * <p>Skipped where go or node is off the path; bin/suite requires both.
 */
final class WasmTest {

    /** The folder of every file the tests here write, which JUnit removes
     *  after the last of them. */
    private static Path scratch;

    /** The Go executables and the module, built once for every test here. */
    private static @Nullable Path built;

    @BeforeAll
    static void buildTheModule(@TempDir Path folder) throws IOException, InterruptedException {
        scratch = folder;
        Assumptions.assumeTrue(onThePath("go", "version"), "no go on the path");
        Assumptions.assumeTrue(onThePath("node", "--version"), "no node on the path");
        Path into = Files.createTempDirectory(scratch, "ymxr-wasm");
        build(into, List.of("go", "build", "-o", into + "/", "./cmd/..."), List.of());
        build(into, List.of("go", "build", "-o", into + "/",
                "github.com/odipar/ymxs/go/cases/check"), List.of());
        build(into, List.of("go", "build", "-o", into.resolve("ymxr.wasm").toString(), "./wasm"),
                List.of("GOOS=wasip1", "GOARCH=wasm"));
        built = into;
    }

    private static void build(Path into, List<String> command, List<String> env)
            throws IOException, InterruptedException {
        ProcessBuilder go = new ProcessBuilder(command).directory(Path.of("go").toFile())
                .redirectErrorStream(true);
        for (String one : env) {
            go.environment().put(one.substring(0, one.indexOf('=')),
                    one.substring(one.indexOf('=') + 1));
        }
        Process ran = go.start();
        String said = new String(ran.getInputStream().readAllBytes());
        assertEquals(0, ran.waitFor(), String.join(" ", command) + ": " + said);
    }

    private static boolean onThePath(String tool, String flag) {
        try {
            return new ProcessBuilder(tool, flag).redirectErrorStream(true)
                    .start().waitFor() == 0;
        } catch (IOException | InterruptedException no) {
            return false;
        }
    }

    private static Path built() {
        Path where = built;
        if (where == null) {
            throw new IllegalStateException("the module is not built");
        }
        return where;
    }

    /** What one run came to. */
    private record Ran(int exit, byte[] out, String said) {
    }

    /** The time limit of a call, in seconds. */
    private static final long LIMIT = 600;

    /** One call, standard input from {@code in}. A call past the limit
     *  ends, and the test fails with the command in the message. */
    private static Ran ran(List<String> command, byte[] in) throws IOException, InterruptedException {
        Path input = Files.createTempFile(scratch, "in", ".bin");
        Files.write(input, in);
        ProcessBuilder call = new ProcessBuilder(command).redirectInput(input.toFile());
        call.environment().put("YMXR_WASM", built().resolve("ymxr.wasm").toString());
        Process ran = call.start();
        AtomicBoolean late = new AtomicBoolean();
        ran.onExit().orTimeout(LIMIT, TimeUnit.SECONDS).exceptionally(timeout -> {
            late.set(true);
            // through the handle: Process.destroyForcibly closes the streams
            // read below
            ran.descendants().forEach(ProcessHandle::destroyForcibly);
            ran.toHandle().destroyForcibly();
            return ran;
        });
        byte[] out = ran.getInputStream().readAllBytes();
        String said = new String(ran.getErrorStream().readAllBytes());
        int exit = ran.waitFor();
        if (late.get()) {
            fail("still running after " + LIMIT + " seconds, with " + out.length
                    + " bytes written: " + String.join(" ", command));
        }
        return new Ran(exit, out, said);
    }

    /** {@code tool} as the executable runs it. */
    private static Ran executable(String tool, byte[] in, String... flags)
            throws IOException, InterruptedException {
        List<String> command = new ArrayList<>(List.of(built().resolve(tool).toString()));
        command.addAll(List.of(flags));
        return ran(command, in);
    }

    /** {@code tool} as the module runs it under Node. */
    private static Ran module(String tool, byte[] in, String... flags)
            throws IOException, InterruptedException {
        List<String> command = new ArrayList<>(List.of("node", "wasm/ymxr-node.mjs", tool));
        command.addAll(List.of(flags));
        return ran(command, in);
    }

    /** A progress line, which the clock spaces (ParityTest). */
    private static final Pattern PROGRESS = Pattern.compile(
            "^ {2}(packing the columns|read) \\d+ of \\d+ \\(\\d+%\\)$");

    private static String steady(String said) {
        return said.lines().filter(one -> !PROGRESS.matcher(one).matches())
                .reduce("", (a, b) -> a + b + "\n");
    }

    /** The same call through the executable and the module, which must
     *  come to the same bytes, report and exit. */
    private static byte[] both(String tool, byte[] in, String... flags) throws Exception {
        Ran native_ = executable(tool, in, flags);
        Ran wasm = module(tool, in, flags);
        assertEquals(native_.exit(), wasm.exit(), tool + " exits the same: " + native_.said()
                + " | " + wasm.said());
        assertArrayEquals(native_.out(), wasm.out(), tool + " writes the same bytes");
        assertEquals(steady(native_.said()), steady(wasm.said()), tool + " reports the same");
        return native_.out();
    }

    private static List<Path> dumps() throws IOException {
        try (Stream<Path> at = Files.list(Path.of("ym/test"))) {
            return at.filter(one -> one.toString().endsWith(".ym")).sorted().toList();
        }
    }

    /** The calls a page makes to write a file of a structure, every dump's
     *  structure through each. */
    @Test
    void everyDumpConvertsTheSameAsTheExecutables() throws Exception {
        for (Path dump : dumps()) {
            byte[] bytes = Files.readAllBytes(dump);
            byte[] structure = both("ym-to-ymxs", bytes, "-silent");
            assertTrue(structure.length > 0, dump + " converts");
            both("ym-to-ymxr", bytes, "-silent");
            both("ymxs-to-ymxr", structure, "-silent");
            both("ymxs-to-sndh", structure, "-silent");
            both("ymxs-to-prg", structure, "-silent");
        }
    }

    /** One dump through the rest of YMXR's twelve, with the report on. */
    @Test
    void theOtherToolsRunTheSameAsTheExecutables() throws Exception {
        byte[] dump = Files.readAllBytes(Path.of("ym/test/Turrican - world 4-3.ym"));
        byte[] structure = both("ym-to-ymxs", dump);
        both("ymxs-to-sndh", structure, "-vbl", "-tA title");
        both("ymxs-to-prg", structure, "-r100", "-perf");
        byte[] tune = both("ym-to-ymxr", dump, "-k1", "-m480");
        both("ymxr-bind", tune);
        both("ymxr-bind", tune, "-host");
        both("ymxr-sndh", tune, "-host");
        byte[] sndh = both("ymxr-sndh", tune);
        both("ymxr-prg", sndh);
        both("ymxr-layout", sndh);
        both("ymxr-trace", tune, "-r50");
        both("ymxr-check", dump);
    }

    /** A dump packed as DTX4 through the tools that write a tune, with
     *  the report on and a cap, and through the program a page writes,
     *  which packs a DTX4 table in one run (tools.md 4.9, 20.6). */
    @Test
    void aDtx4TableIsTheSameAsTheExecutables() throws Exception {
        byte[] dump = Files.readAllBytes(Path.of("ym/test/DBA 5.ym"));
        byte[] structure = both("ym-to-ymxs", dump, "-silent");
        byte[] tune = both("ym-to-ymxr", dump, "-dtx4");
        assertEquals(org.dtx.Dtx.DTX4, TuneFile.read(tune).packed()[3], "the table is DTX4");
        both("ym-to-ymxr", dump, "-dtx4", "-cap40", "-copies");
        both("ymxs-to-ymxr", structure, "-dtx4", "-silent");
        both("ymxs-to-prg", structure, "-dtx4", "-silent");
        both("ymxr-sndh", tune, "-silent");
    }

    /** A dump packed as DTX5 through the tools that write a tune, with
     *  the report on and a cap, and through the program a page writes,
     *  which packs a DTX5 table in one run (tools.md 4.9, 20.6). */
    @Test
    void aDtx5TableIsTheSameAsTheExecutables() throws Exception {
        byte[] dump = Files.readAllBytes(Path.of("ym/test/DBA 5.ym"));
        byte[] structure = both("ym-to-ymxs", dump, "-silent");
        byte[] tune = both("ym-to-ymxr", dump, "-dtx5");
        assertEquals(org.dtx.Dtx.DTX5, TuneFile.read(tune).packed()[3], "the table is DTX5");
        both("ym-to-ymxr", dump, "-dtx5", "-cap40", "-copies");
        both("ymxs-to-ymxr", structure, "-dtx5", "-silent");
        both("ymxs-to-prg", structure, "-dtx5", "-silent");
        both("ymxr-sndh", tune, "-silent");
    }

    /** A dump packed as DTX6 through the tools that write a tune, with
     *  the report on and a cap ignored, and through the program a page writes,
     *  which packs a DTX6 table in one run (tools.md 4.9, 20.6). */
    @Test
    void aDtx6TableIsTheSameAsTheExecutables() throws Exception {
        byte[] dump = Files.readAllBytes(Path.of("ym/test/DBA 5.ym"));
        byte[] structure = both("ym-to-ymxs", dump, "-silent");
        byte[] tune = both("ym-to-ymxr", dump, "-dtx6");
        assertEquals(org.dtx.Dtx.DTX6, TuneFile.read(tune).packed()[3], "the table is DTX6");
        both("ym-to-ymxr", dump, "-dtx6", "-cap40", "-copies");
        both("ymxs-to-ymxr", structure, "-dtx6", "-silent");
        both("ymxs-to-prg", structure, "-dtx6", "-silent");
        both("ymxr-sndh", tune, "-silent");
    }

    /**
     * Mapped YMXS through the WebAssembly tools. Embedded cores must
     * include lookup support and, for the mixed deferred set, both
     * features with the raster monitor.
     */
    @Test
    void aMappedTuneIsOnTheSameCoreAsTheExecutables() throws Exception {
        byte[] structure = org.ymxs.Text.write(Version12.multi(YmxsTest.fade()))
                .getBytes(StandardCharsets.UTF_8);
        byte[] tune = both("ymxs-to-ymxr", structure, "-silent");
        both("ymxs-to-sndh", structure);
        both("ymxs-to-prg", structure, "-r100", "-perf");
        byte[] sndh = both("ymxr-sndh", tune);
        assertEquals(Sndh.CORE_PCREL | Sndh.CORE_MAP, Tune.getWord(sndh,
                Sndh.even(Tune.getWord(sndh, 2) + 2) + Sndh.CORE_FLAGS_AT));
        both("ymxr-prg", sndh);
        both("ymxr-layout", sndh);
        byte[] apart = Multi.of(List.of(Files.readAllBytes(
                ConformanceTest.TUNES.resolve("deferred.ymxr")), tune), List.of("", ""));
        byte[] linked = both("ymxr-sndh", apart, "-raster");
        byte[] carried = both("ymxr-sndh", apart, "-raster", "-carried");
        assertTrue(linked.length < carried.length, "the writers link the core by default");
        // tables of 30 and 34 columns share one reader behind a front
        // (BINARIES.md 3.5)
        int header = Sndh.even(Tune.getWord(carried, 2) + 2);
        int front = Front.core(carried, header) - header;
        assertTrue(front > 0, "the set has a front");
        assertEquals(front + Sndh.even(Binaries.core(true, false, true, true, true).length),
                Tune.getLong(carried, header + Sndh.CORE_TABLE_AT),
                "the subtune table follows the full core with the raster monitor, the deferred"
                        + " start and the lookup in");
    }

    /** A resident bank, which -useFILE names (issue 543). */
    @Test
    void aBankNamedByAFlagReadsTheSame() throws Exception {
        String counted = "doc/conformance/tunes/counted.ymxr";
        Path bank = Files.createTempFile(scratch, "bank", ".ymi");
        Files.write(bank, both("ymxr-sndh", new byte[0], "-bank", counted, counted));
        both("ymxr-bind", Files.readAllBytes(Path.of(counted)), "-host", "-use" + bank);
        both("ymxr-sndh", new byte[0], "-host", "-abs", "-use" + bank, counted);
    }

    /** The two tools that read the files their arguments name: the host
     *  reads them into the directory the module opens as "/". */
    @Test
    void theFilesAToolReadsByNameReadTheSame() throws Exception {
        Path at = Files.createTempDirectory(scratch, "ymxr-named");
        Files.write(at.resolve("a.ymxr"), executable("ym-to-ymxr",
                Files.readAllBytes(Path.of("ym/test/DBA 2.ym")), "-silent").out());
        Files.write(at.resolve("b.ymxr"), executable("ym-to-ymxr",
                Files.readAllBytes(Path.of("ym/test/capture.ym")), "-silent").out());
        Files.copy(Path.of("ym/test/DBA 2.ym"), at.resolve("DBA 2.ym"));
        both("ymxr-multi", new byte[0], "-silent", at.resolve("a.ymxr").toString(),
                at.resolve("b.ymxr").toString());
        both("ymxr-check", new byte[0], at.toString());
        // a file that is absent is the system's message, which the WASI
        // runtime spells with a capital (doc/tools.md 20.5)
        String absent = at.resolve("absent.ym").toString();
        Ran native_ = executable("ymxr-check", new byte[0], absent);
        Ran wasm = module("ymxr-check", new byte[0], absent);
        assertEquals(native_.exit(), wasm.exit(), wasm.said());
        assertEquals(native_.said().toLowerCase(), wasm.said().toLowerCase());
    }

    /** The shared cases of ym-to-ymxs in YMXS, through the module. */
    @Test
    void theSharedCasesPassInTheModule() throws Exception {
        Ran check = ran(List.of(built().resolve("check").toString(), "node",
                "wasm/ymxr-node.mjs", "ym-to-ymxs"), new byte[0]);
        String lines = new String(check.out(), StandardCharsets.UTF_8);
        assertEquals(0, check.exit(), lines + check.said());
        assertTrue(lines.matches("check: \\d+ cases pass\n"), lines);
    }

    /** ymxs-check, which a page runs from the module: every dump's
     *  structure, a structure the check warns of, and text outside the form
     *  read as the executable reads them. */
    @Test
    void theCheckReadsTheSameAsTheExecutable() throws Exception {
        for (Path dump : dumps()) {
            both("ymxs-check", executable("ym-to-ymxs", Files.readAllBytes(dump), "-silent").out());
        }
        byte[] warned = org.ymxs.Text.write(Version12.multi(YmxsTest.outsideRule3a()))
                .getBytes(StandardCharsets.UTF_8);
        both("ymxs-check", warned);
        assertTrue(module("ymxs-check", warned).said().contains("warning"),
                "the structure outside rule 3(a) is warned of");
        byte[] text = "not json".getBytes(StandardCharsets.UTF_8);
        assertEquals(0, both("ymxs-check", text).length, "text outside the form passes on empty");
        assertEquals(1, module("ymxs-check", text).exit(), "and exits 1");
    }

    /** YMXS's other three tools: two dumps' structures merged into one, the
     *  merge as CSV, and the CSV back as JSON, and the JSON the merge was. */
    @Test
    void theOtherYmxsToolsWriteTheSameAsTheExecutables() throws Exception {
        List<Path> dumps = dumps();
        byte[] one = executable("ym-to-ymxs", Files.readAllBytes(dumps.get(0)), "-silent").out();
        byte[] two = executable("ym-to-ymxs", Files.readAllBytes(dumps.get(1)), "-silent").out();
        byte[] both = new byte[one.length + two.length];
        System.arraycopy(one, 0, both, 0, one.length);
        System.arraycopy(two, 0, both, one.length, two.length);
        byte[] merged = both("ymxs-merge", both);
        byte[] csv = both("ymxs-json-to-csv", merged);
        assertArrayEquals(merged, both("ymxs-csv-to-json", csv), "the CSV reads back as the merge");
    }

    /** wasm/ymxr.js as a page runs it, under Node with a thread for the Web
     *  Worker (src/test/js/ymxr.test.mjs): a run against the run in the same
     *  thread, the order of the queue, the lines of standard error, a wrong
     *  call, stop() and a signal. */
    @Test
    void thePageScriptRunsTheQueueAndStopsARun() throws Exception {
        Ran tests = ran(List.of("node", "--test", "src/test/js/ymxr.test.mjs"), new byte[0]);
        assertEquals(0, tests.exit(), new String(tests.out(), StandardCharsets.UTF_8) + tests.said());
    }

    /** Each tool's -help, from the module as from the executable. */
    @Test
    void theHelpIsTheExecutables() throws Exception {
        for (String tool : List.of("ym-to-ymxr", "ym-to-ymxs", "ymxr-bind", "ymxr-check",
                "ymxr-layout", "ymxr-multi", "ymxr-prg", "ymxr-sndh", "ymxr-trace",
                "ymxs-check", "ymxs-csv-to-json", "ymxs-json-to-csv", "ymxs-merge",
                "ymxs-to-prg", "ymxs-to-sndh", "ymxs-to-ymxr")) {
            assertTrue(both(tool, new byte[0], "-help").length > 0, tool + " writes its help");
        }
    }

    /** A wrong call: a flag outside the tool's is the executable's line,
     *  and a first argument outside the sixteen names them. */
    @Test
    void aWrongCallIsTheExecutablesLine() throws Exception {
        both("ymxs-to-sndh", new byte[0], "-z");
        Ran none = module("ymxs-to-wav", new byte[0]);
        assertEquals(2, none.exit(), none.said());
        assertEquals("ymxr: the first argument names a tool: ym-to-ymxr, ym-to-ymxs,"
                + " ymxr-bind, ymxr-check, ymxr-layout, ymxr-multi, ymxr-prg, ymxr-sndh,"
                + " ymxr-trace, ymxs-check, ymxs-csv-to-json, ymxs-json-to-csv, ymxs-merge,"
                + " ymxs-to-prg, ymxs-to-sndh, ymxs-to-ymxr\n",
                none.said());
    }
}
