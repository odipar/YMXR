package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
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
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;

/**
 * Compares the WebAssembly module with the programs (doc/tools.md 20.5). The
 * sixteen tools are built for WASI as ymxr.wasm, and run in Node with the
 * host that comes with the module ({@code wasm/ymxr-node.mjs}). For the same
 * call, the output, the report and the exit code must be those of the Go
 * programs. Five of the tools are the commands of YMXS, in the version of
 * go.mod.
 *
 * <p>The tests are skipped if go or node is missing, except in bin/suite,
 * which needs both.
 */
@Execution(ExecutionMode.CONCURRENT)
final class WasmTest {

    /** The directory for all files of these tests, which JUnit removes after
     *  the last one. */
    private static Path scratch;

    /** The Go programs and the module, which are built once for all tests. */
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

    /** The result of a run. */
    private record Ran(int exit, byte[] out, String said) {
    }

    /** The time limit of a call, in seconds. */
    private static final long LIMIT = 600;

    /** Runs a command with {@code in} as its input. After the time limit it
     *  is stopped, and the test fails with the command in its message. */
    private static Ran ran(List<String> command, byte[] in) throws IOException, InterruptedException {
        Path input = Files.createTempFile(scratch, "in", ".bin");
        Files.write(input, in);
        ProcessBuilder call = new ProcessBuilder(command).redirectInput(input.toFile());
        call.environment().put("YMXR_WASM", built().resolve("ymxr.wasm").toString());
        Parallel.PROGRAMS.acquire();
        try {
            return ran(call);
        } finally {
            Parallel.PROGRAMS.release();
        }
    }

    private static Ran ran(ProcessBuilder call) throws IOException, InterruptedException {
        Process ran = call.start();
        AtomicBoolean late = new AtomicBoolean();
        ran.onExit().orTimeout(LIMIT, TimeUnit.SECONDS).exceptionally(timeout -> {
            late.set(true);
            // with the handle, because Process.destroyForcibly closes the
            // streams that are read below
            ran.descendants().forEach(ProcessHandle::destroyForcibly);
            ran.toHandle().destroyForcibly();
            return ran;
        });
        byte[] out = ran.getInputStream().readAllBytes();
        String said = new String(ran.getErrorStream().readAllBytes());
        int exit = ran.waitFor();
        if (late.get()) {
            fail("still running after " + LIMIT + " seconds, with " + out.length
                    + " bytes written: " + String.join(" ", call.command()));
        }
        return new Ran(exit, out, said);
    }

    /** Runs the program of {@code tool}. */
    private static Ran executable(String tool, byte[] in, String... flags)
            throws IOException, InterruptedException {
        List<String> command = new ArrayList<>(List.of(built().resolve(tool).toString()));
        command.addAll(List.of(flags));
        return ran(command, in);
    }

    /** Runs {@code tool} from the module in Node. */
    private static Ran module(String tool, byte[] in, String... flags)
            throws IOException, InterruptedException {
        List<String> command = new ArrayList<>(List.of("node", "wasm/ymxr-node.mjs", tool));
        command.addAll(List.of(flags));
        return ran(command, in);
    }

    /** A line of progress, whose number depends on the time (ParityTest). */
    private static final Pattern PROGRESS = Pattern.compile(
            "^ {2}(packing the columns|read) \\d+ of \\d+ \\(\\d+%\\)$");

    private static String steady(String said) {
        return said.lines().filter(one -> !PROGRESS.matcher(one).matches())
                .reduce("", (a, b) -> a + b + "\n");
    }

    /** Makes the same call with the program and with the module, which must
     *  have the same output, report and exit code. */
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

    /** The calls with which a page writes a file from a structure, for the
     *  structure of every dump. */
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

    /** One dump through the other tools of YMXR, with the report. */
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

    /** A dump in DTX4 through the tools that write a tune, with the report
     *  and a cap, and through the tool that a page uses for a program, which
     *  packs it in one run (tools.md 4.9, 20.6). */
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

    /** A dump in DTX5 through the tools that write a tune, with the report
     *  and a cap, and through the tool that a page uses for a program, which
     *  packs it in one run (tools.md 4.9, 20.6). */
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

    /** A dump in DTX6 through the tools that write a tune, with the report
     *  and a cap that is ignored, and through the tool that a page uses for a
     *  program, which packs it in one run (tools.md 4.9, 20.6). */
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

    /** A dump in DTX7 through the tools that write a tune, with the report,
     *  and at unit 2 with the flags that are ignored. The three tools that a
     *  page uses for an export pack it in rounds of jobs (tools.md 4.9, 20.6).
     *  A tool that packs the table again after the workers adds a warning to
     *  its report, with -silent too, so the reports then differ. DTX7 needs
     *  more time to pack a table, so this is a shorter dump than for the
     *  other variants. The last table has more calls open at once than the
     *  default allows. */
    @Test
    void aDtx7TableIsTheSameAsTheExecutables() throws Exception {
        byte[] dump = Files.readAllBytes(Path.of("ym/test/Turrican - world 4-3.ym"));
        byte[] structure = both("ym-to-ymxs", dump, "-silent");
        byte[] tune = both("ym-to-ymxr", dump, "-dtx7");
        assertEquals(org.dtx.Dtx.DTX7, TuneFile.read(tune).packed()[3], "the table is DTX7");
        both("ym-to-ymxr", dump, "-dtx7", "-k2", "-cap40", "-copies", "-period2");
        both("ymxs-to-ymxr", structure, "-dtx7", "-silent");
        both("ymxs-to-sndh", structure, "-dtx7", "-k2", "-cap40", "-copies", "-period2");
        both("ymxs-to-prg", structure, "-dtx7", "-m96", "-silent");
        both("ymxr-sndh", tune, "-silent");
        byte[] nested = both("ymxs-to-ymxr", ConversionTest.nested()
                .getBytes(StandardCharsets.UTF_8), "-dtx7", "-m64", "-d12");
        assertTrue(Tune.payload(TuneFile.read(nested).packed()).depth() > org.dtx.Dtx4.DEPTH,
                "the depth of -d12");
    }

    /** A DTX7 tune that has the player for itself, so the ring is chosen for
     *  a reader with two rings in a page (tools.md 4.9): in an SNDH file and
     *  a program of one tune, and in a tune file with -pairs. For this dump
     *  that is another ring than for a reader with one. Workers pack it, and
     *  if they pack for the other reader, the tool packs the table again, and
     *  its warning makes the reports differ. A set has one ring in a page,
     *  and the table of the small dump is packed on one thread. */
    @Test
    void aDtx7TuneWithItsPlayerIsTheSameAsTheExecutables() throws Exception {
        byte[] large = both("ym-to-ymxs", Files.readAllBytes(
                Path.of("ym/test/Synergy Credits.ym")), "-silent");
        byte[] small = both("ym-to-ymxs", Files.readAllBytes(Path.of("ym/test/capture.ym")),
                "-silent");
        both("ymxs-to-sndh", large, "-dtx7", "-k2");
        both("ymxs-to-prg", large, "-dtx7", "-k2", "-silent");
        byte[] tune = both("ymxs-to-ymxr", large, "-dtx7", "-k2", "-pairs");
        assertTrue(Tune.payload(TuneFile.read(tune).packed()).ring() <= 128,
                "the ring is one of two in a page");
        assertFalse(Arrays.equals(tune, both("ymxs-to-ymxr", large, "-dtx7", "-k2")),
                "the ring is the same for both readers");
        both("ymxr-sndh", tune);
        byte[] set = Arrays.copyOf(large, large.length + small.length);
        System.arraycopy(small, 0, set, large.length, small.length);
        both("ymxs-to-sndh", set, "-dtx7", "-k2");
        both("ymxs-to-sndh", small, "-dtx7");
    }

    /**
     * A YMXS structure with mappings through the tools of the module. The
     * core must have lookups, and for the set with a deferred start both
     * features, also with the raster monitor.
     */
    @Test
    void aMappedTuneIsOnTheSameCoreAsTheExecutables() throws Exception {
        byte[] structure = org.ymxs.Text.write(Version12.multi(YmxsTest.fade()))
                .getBytes(StandardCharsets.UTF_8);
        byte[] tune = both("ymxs-to-ymxr", structure, "-dtx3", "-silent");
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
        // tables of 30 and 34 columns share one reader with a front
        // (BINARIES.md 3.5)
        int header = Sndh.even(Tune.getWord(carried, 2) + 2);
        int front = Front.core(carried, header) - header;
        assertTrue(front > 0, "the set has a front");
        assertEquals(front + Sndh.even(Binaries.core(true, false, true, true, true).length),
                Tune.getLong(carried, header + Sndh.CORE_TABLE_AT),
                "the subtune table follows the full core with the raster monitor, the deferred"
                        + " start and the lookup in");
    }

    /** A resident bank that the tools read with -useFILE (issue 543). */
    @Test
    void aBankNamedByAFlagReadsTheSame() throws Exception {
        String counted = "doc/conformance/tunes/counted.ymxr";
        Path bank = Files.createTempFile(scratch, "bank", ".ymi");
        Files.write(bank, both("ymxr-sndh", new byte[0], "-bank", counted, counted));
        both("ymxr-bind", Files.readAllBytes(Path.of(counted)), "-host", "-use" + bank);
        both("ymxr-sndh", new byte[0], "-host", "-abs", "-use" + bank, counted);
    }

    /** Two of the tools that read files by name. The host reads these files
     *  into the directory that the module opens as "/". */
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
        // The message for a file that does not exist comes from the system.
        // The WASI runtime writes it with a capital (doc/tools.md 20.5).
        String absent = at.resolve("absent.ym").toString();
        Ran native_ = executable("ymxr-check", new byte[0], absent);
        Ran wasm = module("ymxr-check", new byte[0], absent);
        assertEquals(native_.exit(), wasm.exit(), wasm.said());
        assertEquals(native_.said().toLowerCase(), wasm.said().toLowerCase());
    }

    /** Paths with "..", a directory without files, and one with a file that
     *  cannot be read and a link to a file that does not exist. */
    @Test
    void aPathOfTheModuleIsThatOfTheExecutable() throws Exception {
        Path dump = Path.of("ym/test/capture.ym");
        Path at = Files.createTempDirectory(scratch, "ymxr-paths");
        Path empty = Files.createDirectory(at.resolve("empty"));
        Files.createSymbolicLink(at.resolve("a.ym"), at.resolve("absent.ym"));
        Files.copy(dump, at.resolve("b.ym"));
        assertTrue(Files.copy(dump, at.resolve("c.ym")).toFile().setReadable(false));
        String above = "../" + Path.of("").toAbsolutePath().getFileName() + "/" + dump;
        both("ymxr-check", new byte[0], above);
        both("ymxr-check", new byte[0], empty + "/../b.ym", above);
        both("ymxr-check", new byte[0], empty.toString());
        // the reasons, which begin with a capital in WASI (tools.md 20.5)
        Ran native_ = executable("ymxr-check", new byte[0], at.toString());
        Ran wasm = module("ymxr-check", new byte[0], at.toString());
        assertEquals(1, native_.exit(), native_.said());
        assertEquals(1, wasm.exit(), wasm.said());
        assertEquals("a.ym:\n  unreadable: no such file or directory\nb.ym: replays to its dump\n"
                + "c.ym:\n  unreadable: permission denied\n3 dumps, 2 wrong\n",
                new String(native_.out(), StandardCharsets.UTF_8));
        assertEquals("a.ym:\n  unreadable: No such file or directory\nb.ym: replays to its dump\n"
                + "c.ym:\n  unreadable: Permission denied\n3 dumps, 2 wrong\n",
                new String(wasm.out(), StandardCharsets.UTF_8));
    }

    /** A call that does not read its input ends while the input is open
     *  (tools.md 3.2, 3.8). */
    @Test
    void aCallThatReadsNoInputDoesNotWaitForIt() throws Exception {
        for (List<String> call : List.of(List.of("ymxs-to-sndh", "-help"),
                List.of("ymxs-to-sndh", "-z"), List.of("ymxr-multi"), List.of("ymxs-to-wav"))) {
            List<String> command = new ArrayList<>(List.of("node", "wasm/ymxr-node.mjs"));
            command.addAll(call);
            ProcessBuilder program = new ProcessBuilder(command).redirectErrorStream(true)
                    .redirectOutput(Files.createTempFile(scratch, "said", ".txt").toFile());
            program.environment().put("YMXR_WASM", built().resolve("ymxr.wasm").toString());
            // the input is a pipe, which is open until the program has ended
            Process ran = program.start();
            try {
                assertTrue(ran.waitFor(60, TimeUnit.SECONDS), call + " waits for its input");
            } finally {
                ran.destroyForcibly();
            }
            assertEquals(call.contains("-help") ? 0 : 2, ran.exitValue(), call.toString());
        }
    }

    /** The module reports a closed pipe as the other tools do, and a call
     *  without output has its exit code (tools.md 3.5, 3.6). */
    @Test
    void aClosedPipeIsReported() throws Exception {
        String wasm = "YMXR_WASM=" + built().resolve("ymxr.wasm");
        byte[] tune = Files.readAllBytes(ConformanceTest.TUNES.resolve("circus.ymxr"));
        for (String tool : List.of("ymxr-trace", "ymxr-check")) {
            assertEquals("2 " + tool + ": cannot write standard output\n",
                    ParityTest.closedPipe(tune, "env", wasm, "node", "wasm/ymxr-node.mjs", tool));
        }
        assertEquals("1 ymxr-bind: not a YMXR file\n", ParityTest.closedPipe(new byte[8], "env",
                wasm, "node", "wasm/ymxr-node.mjs", "ymxr-bind"));
    }

    /** A directory as standard input is a failed read (tools.md 3.4). */
    @Test
    void aFailedReadIsReported() throws Exception {
        for (List<String> call : List.of(List.of(built().resolve("ymxr-trace").toString()),
                List.of("node", "wasm/ymxr-node.mjs", "ymxr-trace"))) {
            List<String> whole = new ArrayList<>(List.of("sh", "-c", "exec \"$@\" < .", "sh"));
            whole.addAll(call);
            Ran ran = ran(whole, new byte[0]);
            assertEquals(2, ran.exit(), ran.said());
            assertTrue(ran.said().startsWith("ymxr-trace: cannot read standard input: "),
                    ran.said());
        }
    }

    /** The scripts are ES modules also in a project of CommonJS modules. */
    @Test
    void theScriptsRunInAProjectWithAnotherType() throws Exception {
        Path project = Files.createTempDirectory(scratch, "project");
        Files.writeString(project.resolve("package.json"), "{ \"type\": \"commonjs\" }");
        Path at = Files.createDirectory(project.resolve("ymxr"));
        for (String file : List.of("package.json", "ymxr-node.mjs", "ymxr-wasi.js", "ymxr-worker.js")) {
            Files.copy(Path.of("wasm", file), at.resolve(file));
        }
        Ran ran = ran(List.of("node", at.resolve("ymxr-node.mjs").toString(), "ymxs-to-sndh",
                "-help"), new byte[0]);
        assertEquals(0, ran.exit(), ran.said());
    }

    /** The test cases of YMXS for ym-to-ymxs, with the module. */
    @Test
    void theSharedCasesPassInTheModule() throws Exception {
        Ran check = ran(List.of(built().resolve("check").toString(), "node",
                "wasm/ymxr-node.mjs", "ym-to-ymxs"), new byte[0]);
        String lines = new String(check.out(), StandardCharsets.UTF_8);
        assertEquals(0, check.exit(), lines + check.said());
        assertTrue(lines.matches("check: \\d+ cases pass\n"), lines);
    }

    /** ymxs-check, which a page can run from the module: the structure of
     *  every dump, a structure with a warning, and a text that is not a
     *  structure. */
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

    /** The other three tools of YMXS: they merge the structures of two dumps,
     *  write the result as CSV, and convert that back to the same JSON. */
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

    /** Runs wasm/ymxr.js as in a page, with a Node thread instead of the Web
     *  Worker (src/test/js/ymxr.test.mjs). It checks a run against one in the
     *  same thread, the order of the queue, the lines on standard error, an
     *  error in a call, stop() and a signal. */
    @Test
    void thePageScriptRunsTheQueueAndStopsARun() throws Exception {
        Ran tests = ran(List.of("node", "--test", "src/test/js/ymxr.test.mjs"), new byte[0]);
        assertEquals(0, tests.exit(), new String(tests.out(), StandardCharsets.UTF_8) + tests.said());
    }

    /** The -help of each tool, from the module and from the program. */
    @Test
    void theHelpIsTheExecutables() throws Exception {
        for (String tool : List.of("ym-to-ymxr", "ym-to-ymxs", "ymxr-bind", "ymxr-check",
                "ymxr-layout", "ymxr-multi", "ymxr-prg", "ymxr-sndh", "ymxr-trace",
                "ymxs-check", "ymxs-csv-to-json", "ymxs-json-to-csv", "ymxs-merge",
                "ymxs-to-prg", "ymxs-to-sndh", "ymxs-to-ymxr")) {
            assertTrue(both(tool, new byte[0], "-help").length > 0, tool + " writes its help");
        }
    }

    /** Errors in a call: for a flag that the tool does not have, the message
     *  must be that of the program. A wrong call and -help of an export end
     *  before the workers pack the table, so the report is only that message.
     *  The message about a wrong tune of a set has the number of the tune
     *  (tools.md 7.1). For a first argument that is not one of the sixteen
     *  tools, the message must list them. */
    @Test
    void aWrongCallIsTheExecutablesLine() throws Exception {
        both("ymxs-to-sndh", new byte[0], "-z");
        byte[] structure = executable("ym-to-ymxs", Files.readAllBytes(
                Path.of("ym/test/Turrican - world 4-3.ym")), "-silent").out();
        for (String tool : List.of("ymxs-to-ymxr", "ymxs-to-sndh", "ymxs-to-prg")) {
            for (String flag : List.of("-z", "-help")) {
                both(tool, structure, "-dtx7", flag);
                assertEquals(executable(tool, structure, "-dtx7", flag).said(),
                        module(tool, structure, "-dtx7", flag).said(), tool + " " + flag);
            }
        }
        String first = "{\"format\":\"ymxs\",\"version\":15,\"tunes\":[{\"title\":\"t\","
                + "\"composer\":\"\",\"writer\":\"\",\"rate\":50,\"rows\":2,\"repeat\":0,"
                + "\"sources\":[],\"transformations\":[],\"registers\":{\"r7\":[56,-1]}}]}";
        byte[] set = (first + new String(structure, StandardCharsets.UTF_8)
                .replace("\"rate\": 50,", "\"rate\": 70000,")).getBytes(StandardCharsets.UTF_8);
        for (String format : List.of("-dtx3", "-dtx7")) {
            both("ymxs-to-prg", set, format, "-silent");
            String said = module("ymxs-to-prg", set, format, "-silent").said();
            assertTrue(said.startsWith("ymxs-to-prg: tune 2: a frame rate of 70000, "), said);
        }
        Ran none = module("ymxs-to-wav", new byte[0]);
        assertEquals(2, none.exit(), none.said());
        assertEquals("ymxr: the first argument names a tool: ym-to-ymxr, ym-to-ymxs,"
                + " ymxr-bind, ymxr-check, ymxr-layout, ymxr-multi, ymxr-prg, ymxr-sndh,"
                + " ymxr-trace, ymxs-check, ymxs-csv-to-json, ymxs-json-to-csv, ymxs-merge,"
                + " ymxs-to-prg, ymxs-to-sndh, ymxs-to-ymxr\n",
                none.said());
    }
}
