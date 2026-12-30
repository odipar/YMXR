package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;

/**
 * Runs the emulation rig, and checks the calls that it makes to the tools.
 * The rig compares the player with a model of SPEC.md 4 and 5: the writes in
 * a frame, the settings of the MFP, the places of the handlers, and the
 * writes in a tick. Short runs reach starts, retunes and stops, and complete
 * runs also reach the end of a tune and its repeat.
 *
 * <p>The runs cover each combination of the addressing of the sources, lean
 * ticks, the monitor, deferred starts and lookups. The tunes of the
 * conformance kit add what a dump cannot have: targets of several registers,
 * counted sources, and deferred starts with mappings. Linked players play
 * these tunes and random ones. One complete run with -refill compares its
 * figures with performance.md, which also shows an error in the bounds of the
 * image.
 *
 * <p>The modes with Hatari need a TOS image, so they are not part of this.
 * The tests are skipped if a program is missing, except in bin/suite, which
 * needs them all.
 *
 * <p>The tests run at the same time, as many as {@link Parallel} allows. Many
 * runs of the rig convert and assemble the same input, and the rig keeps each
 * output in a folder that is new for each run of this class.
 */
@Execution(ExecutionMode.CONCURRENT)
final class RigCallsTest {

    private static final Path RIG = Path.of("68k", "test", "emu", "test_ymxr.py");

    /** The program that checks a host player with the tunes that a host
     *  loads. */
    private static final Path LOADED = Path.of("68k", "test", "emu", "loaded_tunes.py");

    /** The program that checks a host player with a resident bank. */
    private static final Path BANK = Path.of("68k", "test", "emu", "resident_bank.py");

    /** The program that checks an SNDH file with the front of a set. */
    private static final Path FRONT = Path.of("68k", "test", "emu", "set_front.py");

    /** The number of frames for each tune in the short runs. This is enough
     *  for a start, a retune and a stop in the two tunes below, and short
     *  enough to run in every build. */
    private static final String FRAMES = "-frames24";

    /** The two dumps that are made for effects: one with a drum on the voice
     *  of a square, and one with a note that starts again at the current
     *  rate. */
    private static final List<String> TUNES =
            List.of("ym/test/Digidrum preempt, built.ym",
                    "ym/test/Retrigger retune, built.ym");

    private static boolean runs(String... argv) {
        try {
            return new ProcessBuilder(argv).redirectErrorStream(true)
                    .start().waitFor() == 0;
        } catch (IOException | InterruptedException no) {
            return false;
        }
    }

    private static String rig() throws IOException {
        return Files.readString(RIG);
    }

    @Test
    void theRigNamesTheToolsThisRepositoryBuilds() throws IOException {
        String said = rig();
        for (String named : List.of("ym-to-ymxr", "ymxr-bind", "ymxr-multi", "ymxr-sndh",
                "ymxr-prg")) {
            assertTrue(said.contains(named), RIG + " does not run " + named);
        }
    }

    /** The flags in the rig for other programs: the assembler, the emulator,
     *  and dtx-write of DTX. The rig uses dtx-write to read a table, and to
     *  pack one again after it has changed a row, with a unit, a ring and
     *  copies. */
    private static final List<String> ANOTHER_PROGRAMS =
            List.of("-m68000", "-fr", "-i", "-o", "-l", "-d", "-s", "-c", "-D",
                    "-text", "-k", "-m", "-copies");

    /** The flags that are in a list above or below, and that the rig also
     *  passes to a tool. */
    private static final List<String> ALSO_A_TOOLS =
            List.of("-abs", "-lazy", "-lean", "-perf", "-restore", "-k", "-m", "-copies");

    /** The flags of the rig itself, from its usage text, in which a line
     *  starts with the name of the rig and the flag. These are not flags of a
     *  tool. */
    private static List<String> itsOwn(String said) {
        List<String> out = new ArrayList<>();
        Matcher flag = Pattern.compile("test_ymxr\\.py (-[a-z]+)").matcher(said);
        while (flag.find()) {
            out.add(flag.group(1));
        }
        return out;
    }

    /**
     * Every flag that the rig passes to a tool must be a flag of that tool.
     * Otherwise, a flag that is removed from a tool only shows when the rig
     * runs.
     *
     * <p>Some flags have a value in the rig, such as {@code "-r%d"} for
     * {@code -r} or {@code "-restore2"} for {@code -restore}, so only the part
     * before the value is compared. A flag of a tool that is also a flag of
     * the rig or of another program must be in a help text of go/help.
     */
    @Test
    void everyFlagTheRigPassesIsOneTheToolReads() throws IOException {
        StringBuilder tools = new StringBuilder();
        try (var at = Files.walk(Path.of("src/main/java/org/ymxr"))) {
            for (Path one : at.filter(Files::isRegularFile).toList()) {
                tools.append(Files.readString(one));
            }
        }
        String said = rig();
        List<String> mine = itsOwn(said);
        assertTrue(mine.contains("-frames") && mine.contains("-cycles"),
                () -> RIG + " prints no usage its flags are read from: " + mine);
        Matcher flag = Pattern.compile("\"(-[a-z]+)(?:%[ds]|\\d+)?\"").matcher(said);
        List<String> unread = new ArrayList<>();
        while (flag.find()) {
            String stem = flag.group(1);
            if (ANOTHER_PROGRAMS.contains(stem) || mine.contains(stem)
                    || unread.contains(stem)) {
                continue;
            }
            if (!tools.toString().contains('"' + stem)) {
                unread.add(stem);
            }
        }
        assertTrue(unread.isEmpty(), () -> RIG + " passes " + unread
                + ", which no tool reads");
        StringBuilder helps = new StringBuilder();
        try (var at = Files.list(Path.of("go/help"))) {
            for (Path one : at.filter(p -> p.toString().endsWith(".txt")).toList()) {
                helps.append(Files.readString(one));
            }
        }
        for (String one : ALSO_A_TOOLS) {
            assertTrue(Pattern.compile("(?m)^  " + one + "(?![a-z-])").matcher(helps).find(),
                    () -> RIG + " passes " + one + ", which is in no help text of go/help");
        }
    }

    /** The folder in which the rig keeps the output of the tools and the
     *  assembled cores (YMXR_CACHE), which JUnit removes after the last
     *  test. */
    private static Path kept;

    /** The first program that is missing, or null if all are present. */
    private static @Nullable String missing;

    /** One tool runs before the tests: after a clean build, the first call of
     *  {@code bin/run} builds the classes, and another call waits at most
     *  three minutes for that. */
    @BeforeAll
    static void theToolsAreBuilt(@TempDir Path folder) {
        kept = folder;
        missing = missing();
        if (missing == null) {
            runs("bin/ymxr-bind", "-h");
        }
    }

    /** Skips the test if a program that the rig needs is missing: python3
     *  with unicorn, rmac, dtx-write of DTX, and the tools of this
     *  repository. */
    private static void theRigRuns() {
        Assumptions.assumeTrue(missing == null, missing);
    }

    private static @Nullable String missing() {
        if (!runs("python3", "--version")) {
            return "no python3";
        }
        if (!runs("python3", "-c", "import unicorn")) {
            return "no unicorn for python3";
        }
        if (!runs(named("RMAC", "rmac"), "-v")) {
            return "no rmac";
        }
        if (!runs(named("DTX_WRITE", "dtx-write"), "-help")) {
            return "no dtx-write: DTX_WRITE names it";
        }
        if (!Files.exists(Path.of("target/classes/org/ymxr/Tune.class"))) {
            return "the tools are not built";
        }
        return null;
    }

    /** The check of a test, which gets the arguments of the run and its
     *  output. */
    private interface Checked {
        void check(List<String> argv, String said);
    }

    /** A test for each set of switches, with the switches as its name, or
     *  {@code plain} for the empty set. It runs the rig with the arguments of
     *  {@code argvOf}, and passes the output to {@code checked}. */
    private static Stream<DynamicTest> played(List<List<String>> sets, String plain,
            Function<List<String>, List<String>> argvOf, Checked checked) {
        return each(sets, plain, set -> {
            List<String> argv = argvOf.apply(set);
            checked.check(argv, rigWith(argv));
        });
    }

    /** The check of a test for a set of switches. */
    private interface Tested {
        void test(List<String> set) throws Exception;
    }

    /** A test for each set of switches, with the same names. */
    private static Stream<DynamicTest> each(List<List<String>> sets, String plain,
            Tested tested) {
        return sets.stream().map(set -> DynamicTest.dynamicTest(
                set.isEmpty() ? plain : String.join(" ", set), () -> {
                    theRigRuns();
                    tested.test(set);
                }));
    }

    /** Runs the rig with these arguments and returns its output. */
    private static String rigWith(List<String> argv) throws Exception {
        return rigWith(argv, "");
    }

    /** The same, with {@code flags} for the conversions of the rig (tools.md
     *  17). */
    private static String rigWith(List<String> argv, String flags) throws Exception {
        return rigWith(RIG, argv, flags);
    }

    private static String rigWith(Path script, List<String> argv, String flags)
            throws Exception {
        List<String> all = new ArrayList<>(List.of("python3", script.toString()));
        all.addAll(argv);
        ProcessBuilder rig = new ProcessBuilder(all).redirectErrorStream(true);
        rig.environment().putIfAbsent("YMXR_CACHE", kept.toString());
        if (!flags.isEmpty()) {
            rig.environment().put("YMXR_FLAGS", flags);
        }
        Parallel.PROGRAMS.acquire();
        try {
            Process ran = rig.start();
            String said = new String(ran.getInputStream().readAllBytes(),
                    StandardCharsets.UTF_8);
            return ran.waitFor() + "\n" + said;
        } finally {
            Parallel.PROGRAMS.release();
        }
    }

    /** The flags for the timers: each timer without an explicit claim is
     *  claimed in the first row that uses it, and restored at a stop that is
     *  followed by two or more frames (tools.md 4.8). */
    private static final List<String> FILL = List.of("-lazy", "-restore2");

    /** The thirty-two cores of a release, as switches of the rig, each with
     *  and without {@code -lazy -restore2} (tools.md 4.8). These are the
     *  plain core and every combination of {@code -abs}, {@code -lean},
     *  {@code -perf}, {@code -defer} and {@code -map}, so there are
     *  sixty-four runs. */
    private static final List<List<String>> CORES = cores();

    private static List<List<String>> cores() {
        List<List<String>> switches = List.of(List.of("-perf"), List.of("-lean"),
                List.of("-abs"), List.of("-defer"), List.of("-map"), FILL);
        List<List<String>> out = new ArrayList<>();
        for (int setting = 0; setting < 1 << switches.size(); setting++) {
            List<String> core = new ArrayList<>();
            for (int i = 0; i < switches.size(); i++) {
                if ((setting & 1 << i) != 0) {
                    core.addAll(switches.get(i));
                }
            }
            out.add(List.copyOf(core));
        }
        return List.copyOf(out);
    }

    /** The property that selects a part of the sixty-four runs. */
    static final String SHARD = "rig.shard";

    /**
     * The cores of a part. Without the property, these are all cores, and
     * with {@code none} there are none. {@code k/n} selects each core whose
     * index modulo n is k, so that the parts 0 to n - 1 have every core once.
     * In the workflow, each factory of the matrix has a job for each part,
     * and the jobs for the rig use none (.github/workflows/test.yml).
     */
    static List<List<String>> shard(List<List<String>> all, @Nullable String named) {
        if (named == null || named.isEmpty()) {
            return all;
        }
        if (named.equals("none")) {
            return List.of();
        }
        Matcher parts = Pattern.compile("(\\d+)/(\\d+)").matcher(named);
        if (!parts.matches()) {
            throw new IllegalArgumentException(SHARD + " reads none or k/n, and not " + named);
        }
        int k = Integer.parseInt(parts.group(1));
        int n = Integer.parseInt(parts.group(2));
        if (n < 1 || k >= n) {
            throw new IllegalArgumentException(SHARD + " reads k/n with k from 0 to n - 1,"
                    + " and not " + named);
        }
        List<List<String>> out = new ArrayList<>();
        for (int i = k; i < all.size(); i += n) {
            out.add(all.get(i));
        }
        return List.copyOf(out);
    }

    /** The switches for a linked player: the sixteen combinations of
     *  {@code -perf}, {@code -lean}, {@code -abs} and the flags for the
     *  timers. ymxr-sndh selects the deferred starts and the lookups from the
     *  effects of the tunes, and links the blocks for claims if there is a
     *  claim list. */
    private static final List<List<String>> LINKED = linked();

    private static List<List<String>> linked() {
        List<List<String>> out = new ArrayList<>();
        for (List<String> core : CORES) {
            if (!core.contains("-defer") && !core.contains("-map")) {
                out.add(core);
            }
        }
        return List.copyOf(out);
    }

    /** The tag of the tests that play several tunes in one player: from one
     *  file, or one after another in a host. They are about half the time of
     *  the tests without the matrix, so the workflow runs them in one job and
     *  the others in a second one. */
    static final String SUBTUNES = "subtunes";

    /** The lines of a job in the workflow, from its name to the next job. */
    static String job(String workflow, String name) {
        Matcher job = Pattern.compile("^  " + name + ":\\n(.*?)(?=^  [#a-z]|\\z)",
                Pattern.MULTILINE | Pattern.DOTALL).matcher(workflow);
        assertTrue(job.find(), () -> "the workflow lacks the job " + name);
        return job.group(1);
    }

    /**
     * The jobs of the workflow for the matrix: {@code cores} runs the two
     * dumps on the cores, in sixty-four runs, {@code linked} plays the kit on
     * linked players, and {@code generated} plays random tunes, each with the
     * sixteen sets of switches. The matrix of a job must have the parts 0 to
     * n - 1, each part must run the factory with {@code -Drig.shard=k/n} and
     * have at least one run, and together they must have every run once. The
     * job for the suite must run every test except this class, ParityTest and
     * WasmTest, and the jobs {@code parity} must run one of the last two each.
     * The jobs for the rig must run this class without the matrix: one the
     * tests with the tag {@link #SUBTUNES}, and one the others.
     */
    @Test
    void theShardsOfTheWorkflowAreEveryRunOnce() throws IOException {
        assertTrue(CORES.size() == 64 && LINKED.size() == 16,
                () -> CORES.size() + " cores and " + LINKED.size() + " sets, not 64 and 16");
        String workflow = Files.readString(Path.of(".github/workflows/test.yml"));
        String parity = job(workflow, "parity");
        assertTrue(job(workflow, "suite").contains(
                        "bin/suite '-Dtest=!RigCallsTest,!ParityTest,!WasmTest'\n")
                        && parity.contains(" class: [ParityTest, WasmTest]\n")
                        && parity.contains("bin/suite -Dtest=${{ matrix.class }}\n"),
                "the suite job runs another set of tests than all but RigCallsTest, ParityTest"
                        + " and WasmTest, or the parity jobs another than the last two");
        String rig = job(workflow, "rig");
        assertTrue(rig.contains(" tests: [groups, excludedGroups]\n")
                        && rig.contains("bin/suite -Dtest=RigCallsTest -Drig.shard=none"
                                + " -D${{ matrix.tests }}=" + SUBTUNES + "\n"),
                "the rig jobs run another set of tests than RigCallsTest with the shard none,"
                        + " with and without the tag " + SUBTUNES);
        record Matrix(String job, String factory, List<List<String>> runs) {}
        for (Matrix matrix : List.of(
                new Matrix("cores", "theRigPlaysTheBuiltTunesOnEveryCore", CORES),
                new Matrix("linked", "theRigPlaysOnLinkedPlayersOfEverySetOfSwitches", LINKED),
                new Matrix("generated",
                        "theRigPlaysGeneratedTunesOnLinkedPlayersOfEverySetOfSwitches", LINKED))) {
            String job = job(workflow, matrix.job());
            Matcher shards = Pattern.compile("^ +shard: \\[([\\d, ]+)\\]$", Pattern.MULTILINE)
                    .matcher(job);
            Matcher run = Pattern.compile("bin/suite '-Dtest=RigCallsTest#(\\w+)'\\s+"
                    + "-Drig\\.shard=\\$\\{\\{ matrix\\.shard \\}\\}/(\\d+)\\n").matcher(job);
            assertTrue(shards.find() && run.find() && run.group(1).equals(matrix.factory()),
                    () -> "the workflow's job " + matrix.job() + " runs another test than "
                            + matrix.factory() + " by the shards of a matrix");
            int n = Integer.parseInt(run.group(2));
            List<Integer> named = Stream.of(shards.group(1).split(",\\s*"))
                    .map(Integer::parseInt).toList();
            assertTrue(named.equals(IntStream.range(0, n).boxed().toList()),
                    () -> "the job " + matrix.job() + " runs the shards " + named + " of " + n);
            List<List<String>> joined = new ArrayList<>();
            for (int k = 0; k < n; k++) {
                List<List<String>> one = shard(matrix.runs(), k + "/" + n);
                int shard = k;
                assertTrue(!one.isEmpty(), () -> "the job " + matrix.job() + "'s shard " + shard
                        + " of " + n + " is empty");
                joined.addAll(one);
            }
            assertTrue(joined.size() == matrix.runs().size()
                            && joined.containsAll(matrix.runs()),
                    () -> "the job " + matrix.job() + "'s shards are " + joined + ", not "
                            + matrix.runs());
        }
        assertTrue(shard(CORES, "none").isEmpty() && shard(CORES, null).equals(CORES),
                "none is no core, and an absent shard every core");
    }

    /** Plays tunes on the player that ymxr-sndh links for each, with each set
     *  of switches: those of the conformance kit, the 20 tunes for deferred
     *  starts, the 33 for mappings, the 21 for cuts, the 8 for copy from
     *  frame and the 4 with a sync beside a timer that runs. The core of the
     *  tool must be the same as the one that the rig links from the assembled
     *  core, and every tick must agree with the model (doc/LINKER.md, The
     *  check). The workflow runs the sets in the jobs {@code linked}. */
    @TestFactory
    Stream<DynamicTest> theRigPlaysOnLinkedPlayersOfEverySetOfSwitches() {
        return played(shard(LINKED, System.getProperty(SHARD)), "the plain switches", core -> {
            List<String> argv = new ArrayList<>(List.of("-linked", "-kit", "-defer", "-map",
                    FRAMES));
            argv.addAll(core);
            return argv;
        }, (argv, said) -> assertTrue(said.startsWith("0\n")
                        && said.contains("32 tunes play as the specification reads")
                        && said.contains("deferred starts: 20 tunes")
                        && said.contains("tunes that map a value: 33 tunes")
                        && said.contains("cuts: 21 tunes")
                        && said.contains("copy from frame: 8 tunes")
                        && said.contains("syncs beside a timer that runs: 4 tunes")
                        && said.contains("linked, "),
                () -> RIG + " " + String.join(" ", argv) + " does not play on"
                        + " linked players:\n" + said));
    }

    /** The number of random tunes and the seed. Tune i of the run is tune
     *  SEED + i of the generator. */
    static final int GENERATED = 20;
    static final int SEED = 0;

    /** The flags of that run, as the documents have them. */
    static final String DRAWN = "-generated" + GENERATED + " -seed" + SEED;

    /** The operations of issue #341, with their names in the line of the rig
     *  about the coverage. The run must have each of them at least once, so
     *  that a change in the generator cannot lose one. */
    private static final List<String> COVERED = List.of(
            "starts at the frame on an idle timer", "starts at the frame on a running timer",
            "deferred starts on an idle timer", "deferred starts on a running timer",
            "starts that set the source column alone", "starts at the running rate",
            "retunes", "stops", "remaps between transformations", "remaps to the identity",
            "remaps from the identity", "rows that set the target column alone",
            "starts under a cut", "recuts", "recuts to cut 0", "tunes that repeat to a row",
            "tunes that play once", "sets of several subtunes", "starts of copy from frame",
            "starts of copy from frame through a transformation",
            "rows that set a register copy from frame runs on", "rows that sync a voice",
            "syncs in the second of two rows with a deferred start",
            "syncs after a row that set the target column alone");

    /** The operations of {@link #COVERED} that the line about the coverage
     *  has with a count of 0, and the shapes, effects and targets of which
     *  some are missing. */
    static List<String> uncovered(String said) {
        List<String> out = new ArrayList<>();
        Matcher line = Pattern.compile("^coverage: (.*)$", Pattern.MULTILINE).matcher(said);
        if (!line.find()) {
            return List.of("the coverage line");
        }
        String covered = line.group(1);
        for (String kind : COVERED) {
            Matcher count = Pattern.compile("(?:^|, )(\\d+) " + Pattern.quote(kind) + "[,;]")
                    .matcher(covered);
            if (!count.find() || Integer.parseInt(count.group(1)) == 0) {
                out.add(kind);
            }
        }
        for (String all : List.of("starts of (\\d+) shapes of (\\d+)",
                "on (\\d+) effects of (\\d+)", "of (\\d+) targets of (\\d+)")) {
            Matcher of = Pattern.compile(all).matcher(covered);
            if (!of.find() || !of.group(1).equals(of.group(2))) {
                out.add(all.replace("(\\d+)", "N"));
            }
        }
        return out;
    }

    /** Plays the random tunes of {@link #DRAWN} on the player that ymxr-sndh
     *  links for each, with each set of switches. The core of the tool must
     *  be the same as the one that the rig links from the assembled core.
     *  Every tick must agree with the model, and every frame with the record
     *  of the reader (doc/LINKER.md, The check). The run must have each
     *  operation of {@link #COVERED}, and each shape, effect and target. The
     *  workflow runs the sixteen sets in the job {@code generated}, and not in
     *  the jobs for the rig. */
    @TestFactory
    Stream<DynamicTest> theRigPlaysGeneratedTunesOnLinkedPlayersOfEverySetOfSwitches() {
        return played(shard(LINKED, System.getProperty(SHARD)), "the plain switches", core -> {
            List<String> argv = new ArrayList<>(List.of("-linked"));
            argv.addAll(List.of(DRAWN.split(" ")));
            argv.addAll(core);
            return argv;
        }, (argv, said) -> {
            String played = GENERATED + " generated tunes, tunes " + SEED + " to "
                    + (SEED + GENERATED - 1) + ", ";
            assertTrue(said.startsWith("0\n") && said.contains(played)
                            && said.contains("play as the specification reads on the"
                                    + " players linked for them"),
                    () -> RIG + " " + String.join(" ", argv) + " does not play the"
                            + " generated tunes on linked players:\n" + said);
            List<String> missing = uncovered(said);
            assertTrue(missing.isEmpty(), () -> RIG + " " + String.join(" ", argv)
                    + " draws none of " + missing + ":\n" + said);
        });
    }

    /** A counted source of one row stops while a frame starts it again
     *  without timerReset. The frame writes the select, and the next tick
     *  reads the last row and stops the timer again (SPEC.md 1.9.4, 5.1). */
    @Test
    void aCountedOneRowSourceCanStopBeforeTheSelect() throws Exception {
        theRigRuns();
        String said = rigWith(List.of("-linked", "-generated1", "-seed771"));
        assertTrue(said.startsWith("0\n")
                        && said.contains("ticks that end a counted one-row source before the select: 1")
                        && said.contains("1 generated tune, tune 771, 2 subtunes, plays"),
                () -> RIG + " -linked -generated1 -seed771:\n" + said);
    }

    /** Checks how the line about the coverage is read. A line with a count of
     *  1 for each operation of {@link #COVERED}, and with all shapes, effects
     *  and targets, is complete. One with a count of 0, or with a target
     *  missing, is not. */
    @Test
    void theCoverageLineReadsEachOperation() {
        String all = "coverage: 1 " + String.join(", 1 ", COVERED) + "; starts of 7 shapes of 7,"
                + " on 4 effects of 4, 20 pairs of a shape and an effect of 28, of 25 targets of 25";
        assertTrue(uncovered(all).isEmpty(), () -> "the line reads " + uncovered(all));
        String stops = all.replace("1 stops,", "0 stops,").replace("25 targets", "24 targets");
        assertTrue(uncovered(stops).equals(List.of("stops", "of N targets of N")),
                () -> "the line reads " + uncovered(stops));
    }

    /** The defaults in the usage text of the rig and in tools.md 17.1 must be
     *  the constants of the rig, and tools.md, LINKER.md and the workflow
     *  must have the flags of the run with random tunes. */
    @Test
    void theDocumentsReadTheGeneratedRun() throws IOException {
        String rig = rig();
        Matcher tunes = Pattern.compile("^GENERATED_TUNES = (\\d+)$", Pattern.MULTILINE)
                .matcher(rig);
        Matcher seed = Pattern.compile("^GENERATED_SEED = (\\d+)$", Pattern.MULTILINE)
                .matcher(rig);
        assertTrue(tunes.find() && seed.find(), RIG + " has no default count or seed");
        String tools = Files.readString(Path.of("doc/tools.md"));
        for (String option : List.of("-generated[N]", "-seedS")) {
            int start = rig.indexOf("test_ymxr.py " + option);
            String usage = rig.substring(start, rig.indexOf("test_ymxr.py ", start + 1));
            String value = option.startsWith("-seed") ? seed.group(1) : tunes.group(1);
            assertTrue(Pattern.compile("\\b" + value + "\\b").matcher(usage).find(), usage);
        }
        assertEquals(tunes.group(1), Figures.row(tools, "Rig option", "`-generated`").getFirst());
        assertEquals(seed.group(1), Figures.row(tools, "Rig option", "`-seed`").getFirst());
        Matcher frames = Pattern.compile("(?m)^SWITCHED_FRAMES = (\\d+)$").matcher(rig);
        assertTrue(frames.find());
        assertEquals(frames.group(1), Figures.row(tools, "Rig option", "`-onlyswitches`").getFirst());
        tools = tools.replaceAll("\\s+", " ");
        String linker = Files.readString(Path.of("doc/LINKER.md")).replaceAll("\\s+", " ");
        String workflow = Files.readString(Path.of(".github/workflows/test.yml"));
        String test = "#theRigPlaysGeneratedTunesOnLinkedPlayersOfEverySetOfSwitches";
        assertTrue(tools.contains("`-linked " + DRAWN + "`")
                        && linker.contains("`-linked " + DRAWN + "`"),
                () -> "tools.md or LINKER.md names another run than -linked " + DRAWN);
        assertTrue(job(workflow, "generated").contains("RigCallsTest" + test),
                "the workflow's generated job runs another test");

    }

    @TestFactory
    Stream<DynamicTest> theRigPlaysTheBuiltTunesOnEveryCore() {
        return played(shard(CORES, System.getProperty(SHARD)), "the plain core", core -> {
            List<String> argv = new ArrayList<>(core);
            argv.add(FRAMES);
            argv.addAll(TUNES);
            return argv;
        }, (argv, said) -> assertTrue(said.startsWith("0\n")
                        && said.contains("2 tunes play as the specification reads"),
                () -> RIG + " " + String.join(" ", argv)
                        + " does not play the built tunes:\n" + said));
    }

    /** The two dumps in DTX4 to DTX7 on the plain core. In DTX5 and DTX6 the
     *  column map comes after D (DTX SPEC.md 2.6, 2.7), and init must read it
     *  in both. In DTX7 the rings are 256 bytes apart, and 128 for one tune
     *  with a ring of 128 bytes or less (SPEC.md 3.3.3), so the dumps also
     *  play through rings of 64 bytes. */
    @Test
    void theRigPlaysTheBuiltTunesOfEachVariant() throws Exception {
        theRigRuns();
        List<String> argv = new ArrayList<>(List.of("-onlytunes", FRAMES));
        argv.addAll(TUNES);
        for (String variant : List.of("-dtx4", "-dtx5", "-dtx6", "-dtx7",
                "-dtx7 -k2 -m64")) {
            String said = rigWith(argv, variant);
            assertTrue(said.startsWith("0\n")
                            && said.contains("2 tunes play as the specification reads"),
                    () -> RIG + " does not play the built tunes under " + variant + ":\n"
                            + said);
        }
    }

    /** Two tunes with a start at the same rate after a restore and a claim
     *  (SPEC.md 6, rule 3(b)). */
    @Test
    void theRigPlaysTheStartsAfterARestore() throws Exception {
        theRigRuns();
        List<String> argv = new ArrayList<>(List.of("-onlytunes"));
        for (String text : ClaimsTest.RESTORED) {
            List<String> flags = new ArrayList<>(List.of("-dtx3", "-silent"));
            org.ymxs.tool.Tool tool = org.ymxs.tool.Tool.of("ymxs-to-ymxr", flags, Ymxs.PACKING);
            Path file = kept.resolve("restored" + argv.size() + ".ymxr");
            Files.write(file, Ymxs.tuneFiles("test", tool, org.ymxs.Text.read(text),
                    Ymxs.Packing.of(tool, flags), new Report()).get(0));
            argv.add(file.toString());
        }
        String said = rigWith(argv);
        assertTrue(said.startsWith("0\n")
                        && said.contains("2 tunes play as the specification reads"),
                () -> RIG + " " + String.join(" ", argv) + ":\n" + said);
    }

    /** All rows of a tune whose tables have more calls open at once than the
     *  default of the tools allows (tools.md 4.9), in DTX5 to DTX7. The reader
     *  has a stack for each live column, and its size follows the depth in
     *  the table. */
    @Test
    void theRigPlaysTablesWithDeepCalls() throws Exception {
        theRigRuns();
        List<String> argv = new ArrayList<>(List.of("-onlytunes",
                "-frames" + ConversionTest.NESTED_ROWS));
        for (String flags : List.of("-dtx5 -m64", "-dtx6", "-dtx7 -m64", "-dtx7 -m64 -pairs",
                "-dtx7 -k2 -m64")) {
            List<String> all = new ArrayList<>(List.of((flags + " -d12 -silent").split(" ")));
            org.ymxs.tool.Tool tool = org.ymxs.tool.Tool.of("ymxs-to-ymxr", all, Ymxs.PACKING);
            byte[] tune = Ymxs.tuneFiles("ymxs-to-ymxr", tool, org.ymxs.Text.read(ConversionTest.nested()),
                    Ymxs.Packing.of(tool, all), new Report()).get(0);
            assertTrue(Tune.payload(TuneFile.read(tune).packed()).depth() > org.dtx.Dtx4.DEPTH,
                    flags);
            Path file = kept.resolve(flags.replace(" ", "") + ".ymxr");
            Files.write(file, tune);
            argv.add(file.toString());
        }
        String said = rigWith(argv);
        assertTrue(said.startsWith("0\n")
                        && said.contains("5 tunes play as the specification reads"),
                () -> RIG + " " + String.join(" ", argv) + ":\n" + said);
    }

    /** Four of the thirty-two cores with callbacks (BINARIES.md 2.11): the
     *  plain one, the one with lookups, the one with lookups and deferred
     *  starts, and the same with absolute addresses, which has the largest
     *  padding. A run initialises each subtune of its SNDH cores with and
     *  without callbacks, and plays the two dumps. The fast tests check the
     *  table and the size of all these cores. */
    static final List<List<String>> TWINS = List.of(List.of("-cb"), List.of("-cb", "-map"),
            List.of("-cb", "-defer", "-map"), List.of("-cb", "-abs", "-defer", "-map"));

    @TestFactory
    Stream<DynamicTest> theRigPlaysTheBuiltTunesOnFourTwinsWithCallbacks() {
        return played(TWINS, "the plain core", core -> {
            List<String> argv = new ArrayList<>(core);
            argv.add(FRAMES);
            argv.addAll(TUNES);
            return argv;
        }, (argv, said) -> assertTrue(said.startsWith("0\n")
                        && said.contains("2 tunes play as the specification reads")
                        && said.contains("-cb.bin"),
                () -> RIG + " " + String.join(" ", argv)
                        + " does not play the built tunes on the twins:\n" + said));
    }

    /** Ten subtunes in one SNDH file on two of the cores with callbacks. Init
     *  for one after another must leave the same code as init for it alone,
     *  the ends of the handlers that it does not use included. The two dumps
     *  of the runs above use the same effects, so they do not check this. */
    @TestFactory
    Stream<DynamicTest> theCodeOfATwinFollowsTheSubtune() {
        return played(List.of(List.of("-cb"), List.of("-cb", "-perf")), "the plain core",
                core -> {
                    List<String> argv = new ArrayList<>(core);
                    argv.add("-onlysets");
                    return argv;
                }, (argv, said) -> assertTrue(said.startsWith("0\n")
                        && said.contains("10 subtunes in one SNDH file")
                        && said.contains("the code after any one then another is the code"
                                + " after the other alone"),
                        () -> RIG + " " + String.join(" ", argv)
                                + " leaves the code of another subtune:\n" + said));
    }

    /** All tunes of the conformance kit with 50 Hz in one SNDH file. The rig
     *  switches from each subtune to each other one, as the stub of a program
     *  does, at several frames, and also while a deferred start is waiting.
     *  After a switch, a subtune must play as it does alone. This runs on the
     *  plain core, and on the core with -perf, -lean and -abs. The rig only
     *  does this check if -only names it. */
    @Tag(SUBTUNES)
    @TestFactory
    Stream<DynamicTest> theRigSwitchesTheSubtunesOfTheKit() throws IOException {
        String plays = "the subtune after each plays its first 24 frames as it plays alone";
        return played(List.of(List.of(), List.of("-perf", "-lean", "-abs")), "the plain core",
                core -> {
                    List<String> argv = new ArrayList<>(core);
                    argv.add("-onlyswitches");
                    return argv;
                }, (argv, said) -> assertTrue(said.startsWith("0\n")
                        && said.contains("switches: the kit's 31 tunes at 50 Hz")
                        && said.contains("with a deferred start's hook in place: " + plays),
                        () -> RIG + " " + String.join(" ", argv)
                                + " does not switch the kit's subtunes:\n" + said));
    }

    /** The short loops, which have a handler for each row in a linked player
     *  (doc/LINKER.md, Short loops). A tune starts every source over every
     *  other one, without mappings and with them. It plays on a player with
     *  these handlers for every effect, and then on the players that
     *  ymxr-sndh links for two such tunes, with other switches. The rig only
     *  does this check if -only names it. */
    @TestFactory
    Stream<DynamicTest> theRigPlaysTheShortLoops() {
        return played(List.of(List.of("-onlyloops"),
                List.of("-onlyloops", "-linked", "-lean", "-abs", "-cb")), "the plain core",
                set -> set, (argv, said) -> assertTrue(said.startsWith("0\n")
                        && said.contains("short loops of 2 to 16 rows, over each other and over"
                                + " other sources: ")
                        && said.contains("; through transformations: ")
                        && said.contains(argv.contains("-linked")
                                ? "on YMXR_sndh-lean-abs-map-cb.bin linked"
                                : "between the rows of a start"),
                        () -> RIG + " " + String.join(" ", argv)
                                + " does not play the short loops:\n" + said));
    }

    /** The pitch sources (SPEC.md 5.1.4): nine tunes that are written for
     *  them and eighteen random ones, on the complete player, on one with the
     *  raster monitor and deferred starts, and on the players that ymxr-sndh
     *  links. A tick comes before every instruction of a call. Without -only
     *  the rig has a tick before one of 24 instructions, so the sixty-four
     *  runs of the cores are shorter. The number of addresses depends on the
     *  address of each chain in 64 bytes, and with -defer two of them begin
     *  at another one. */
    @TestFactory
    Stream<DynamicTest> theRigPlaysPitchSources() {
        return played(List.of(List.of("-onlypitches", "-map"),
                List.of("-onlypitches", "-map", "-perf", "-defer"),
                List.of("-onlypitches", "-map", "-linked", "-lean", "-abs", "-cb")), "",
                set -> set, (argv, said) -> assertTrue(said.startsWith("0\n")
                        && said.contains("pitch sources: 27 tunes, ")
                        && said.contains("four tunes at " + (argv.contains("-defer") ? 144 : 146)
                                + " more addresses")
                        && said.contains("init of two with long sources at 10")
                        && said.contains("12 branches for a deferred start in five cores")
                        && Pattern.compile("\\b[1-9][0-9]{4,} calls with a tick before one of"
                                + " their instructions, [1-9][0-9]{3} calls that come too early,"
                                + " and [1-9][0-9]{3} ticks where a start waits under a cut of one"
                                + " to three rows").matcher(said).find(),
                        () -> RIG + " " + String.join(" ", argv)
                                + " does not play the pitch sources:\n" + said));
    }

    /** The nine written tunes with pitch sources on the buffered player:
     *  without ticks, where play calls also interrupt an advance (BINARIES.md
     *  2.12), with ticks, with ticks at their cycles, and on the players that
     *  ymxr-sndh links. */
    @TestFactory
    Stream<DynamicTest> theRigPlaysPitchSourcesThroughTheRing() {
        List<String> names = List.of("three-voices-with-a-pitch-source",
                "pitch-sources-of-one-level", "pitch-sources-of-64-rows-and-of-16-levels",
                "a-pitch-source-at-the-place-of-one-before-it",
                "pitch-sources-after-stops-and-beside-other-sources",
                "one-pitch-source-on-two-timers-at-the-ends-of-the-scale",
                "cuts-of-pitch-sources", "deferred-starts-of-pitch-sources",
                "level-parts-and-shape-parts-of-pitch-sources");
        return played(List.of(List.of("-advance", "-frames300"), List.of("-ticked", "-frames200"),
                List.of("-timed", "-frames60"), List.of("-ticked", "-frames200", "-linked")), "",
                run -> {
                    List<String> argv = new ArrayList<>(run);
                    argv.addAll(List.of("-map", "-j1"));
                    argv.addAll(names);
                    return argv;
                }, (argv, said) -> {
                    theDtxRigIsThere();
                    assertTrue(said.startsWith("0\n") && said.contains(names.size()
                                    + " tunes, 0 left out")
                                    && (!argv.contains("-advance") || Pattern.compile("\\b[1-9]"
                                            + "[0-9]* advances with play calls inside")
                                            .matcher(said).find()),
                            () -> RIG + " " + String.join(" ", argv)
                                    + " does not play the pitch sources:\n" + said);
                });
    }

    /** Random tunes on the complete player with a handler for each row of
     *  the short loops of every effect. A linked player only has these
     *  handlers if they save enough cycles in its tunes. */
    @TestFactory
    Stream<DynamicTest> theRigPlaysGeneratedTunesWithShortLoops() {
        return played(List.of(List.of("-loops", "-generated40", "-seed9000"),
                List.of("-loops", "-generated40", "-seed9040", "-map", "-lean")), "the plain core",
                set -> set, (argv, said) -> assertTrue(said.startsWith("0\n")
                        && said.contains("40 generated tunes, tunes "
                                + argv.get(2).substring("-seed".length()) + " to ")
                        && said.contains("play as the specification reads"),
                        () -> RIG + " " + String.join(" ", argv)
                                + " does not play the generated tunes:\n" + said));
    }

    /** The tunes of the kit, loaded one after another for one host player
     *  (BINARIES.md 7), each at another address, on the cores that the
     *  switches for the ticks select. The writes to the chip in each frame
     *  and tick must be those of the SNDH file of the tune. After that, four
     *  tunes have a buffered player each. A player for the whole kit has
     *  nearly all blocks, but the player for one of these tunes does not
     *  (doc/LINKER.md). */
    @Tag(SUBTUNES)
    @TestFactory
    Stream<DynamicTest> oneHostPlayerPlaysEachTuneAHostLoads() {
        List<List<String>> sets = new ArrayList<>(List.of(List.of(),
                List.of("-abs", "-carried"), List.of("-buffered"),
                List.of("-buffered", "-abs"), List.of("-callbacks", "-lazy", "-lean"),
                List.of("-raster")));
        for (String tune : List.of("cuts", "mapped", "sync-copies", "sync-start-copies")) {
            sets.add(List.of("-buffered", "doc/conformance/tunes/" + tune + ".ymxr"));
        }
        return each(sets, "the default", set -> {
            String said = rigWith(LOADED, set, "");
            assertTrue(said.startsWith("0\n") && said.contains("each plays its first"
                    + " 24 frames as in its SNDH file on the full core"), said);
            assertEquals(set.contains("-abs"),
                    said.contains(" 0 of them copied near the ticks"), said);
            assertEquals(set.isEmpty(),
                    said.contains(", in the host tune")
                            && said.contains("once the workspace of"), said);
        });
    }

    /** Six tunes in DTX7 with 6 to 34 live columns, at units 1 and 2, loaded
     *  one after another for one host player. The reader places its data by
     *  the columns, the ring and the depth of a tune, and these differ. Each
     *  tune after the first plays in a workspace that another one has used,
     *  and a write past the bytes that it needs there is an error. A ring of
     *  256 bytes wraps within the 300 frames. Two sets have rings of 96 and of
     *  128 bytes, which are 256 bytes apart in the host player and 128 in the
     *  SNDH file of each tune, so the two strides are compared. */
    @Tag(SUBTUNES)
    @TestFactory
    Stream<DynamicTest> oneHostPlayerPlaysTunesOfEachShapeInDtx7() {
        return each(List.of(List.of("-dtx7", "-k1"), List.of("-dtx7", "-k2"),
                List.of("-dtx7", "-k1", "-m96"), List.of("-dtx7", "-k2", "-m128")), "", set -> {
            List<String> argv = new ArrayList<>(set);
            argv.add("-frames300");
            String said = rigWith(LOADED, argv, "");
            assertTrue(said.startsWith("0\n1 host player of ")
                    && said.contains("each plays its first 300 frames as in its SNDH file on"
                            + " the full core")
                    && said.contains("once the workspace of")
                    && said.contains("; DTX7 at unit " + set.get(1).substring(2)
                            + ", 6 to 34 live columns, rings 256 bytes apart in the player and"
                            + " 128 in " + (set.size() > 2 ? "6 of the SNDH files" : "")),
                    said);
        });
    }

    /** The tunes of the kit on one host player with a resident bank (issue
     *  543), which is once below the player in memory and once above it. The
     *  bank has the source tables that two or more tunes share, or with -all
     *  every table. The chip writes must be those of the SNDH file of each tune. */
    @TestFactory
    Stream<DynamicTest> eachTunePlaysFromAResidentBank() {
        List<List<String>> sets = List.of(List.of("-frames8"),
                List.of("-frames8", "-all"), List.of("-frames8", "-all", "-abs"),
                List.of("-frames8", "-all", "-buffered"),
                List.of("-frames8", "-all", "-callbacks", "-lazy", "-lean"));
        return each(sets, "the default", set -> {
            String said = rigWith(BANK, set, "");
            assertTrue(said.startsWith("0\n")
                    && said.contains("as in the SNDH file on the full core"), said);
            assertEquals(set.contains("-abs"), said.contains(" 0 in the room"),
                    said);
        });
    }

    /** The tunes of the kit with 50 Hz, and six tunes that the ticks cannot
     *  reach, each set in an SNDH file with a front (BINARIES.md 3.5), on the
     *  cores that the switches for the ticks select. Each subtune must play
     *  as it does alone. performance.md has the size of the room for the
     *  second set. */
    @Tag(SUBTUNES)
    @TestFactory
    Stream<DynamicTest> eachSubtuneBehindAFrontPlaysAsAlone() throws IOException {
        List<List<String>> sets = List.of(List.of(), List.of("-buffered"),
                List.of("-callbacks", "-raster"), List.of("-abs"));
        String doc = Files.readString(Path.of("doc", "performance.md"));
        return each(sets, "the default", set -> {
            String said = rigWith(FRONT, set, "");
            assertTrue(said.startsWith("0\n") && said.contains(": 30 tunes, 1 reader,"
                    + " no room") && said.contains("each subtune plays its first 24"
                    + " frames as alone on the full core"), said);
            Matcher room = Pattern.compile("6 tunes, 1 reader, (\\d+) copied into a"
                    + " room of (\\d+) bytes").matcher(said);
            assertEquals(!set.contains("-abs"), room.find(), said);
            if (room.find(0)) {
                String copied = List.of("None", "One", "Two", "Three", "Four", "Five")
                        .get(Integer.parseInt(room.group(1)));
                assertTrue(doc.replaceAll("\\s+", " ").contains(copied + " of them are"
                        + " copied into a room of " + String.format(Locale.ROOT, "%,d",
                        Integer.parseInt(room.group(2))) + " bytes"), said);
            }
        });
    }

    /** The cycles of the claim list, measured with the cycle counter of DTX,
     *  and compared with the figures in performance.md. The tunes are seven
     *  of the kit, bound with {@code -lazy -restore2}, on the plain player
     *  and on the one with lookups. The rig only does this check if -only
     *  names it. */
    @Test
    void theRigCountsTheCyclesOfTheClaimList() throws Exception {
        theRigRuns();
        String said = rigWith(List.of("-onlyclaims"));
        assertTrue(said.startsWith("0\n")
                        && said.contains("the claim list over 7 tunes of the kit bound with"
                                + " -lazy -restore2")
                        && said.contains("as performance.md reads them"),
                () -> RIG + " -onlyclaims does not count the cycles of the claim list:\n"
                        + said);
    }

    /** The clock of the serial port and the 200 Hz clock, which are Timers D
     *  and C. A tune with these timers changes their counts, and exit of the
     *  SNDH core must restore them, for each speed that TOS has for the port.
     *  The rig only does this check if -only names it. */
    @Tag(SUBTUNES)
    @TestFactory
    Stream<DynamicTest> theRigRestoresTheClockOfTheSerialPort() {
        return played(List.of(List.of("-onlyserial"),
                List.of("-onlyserial", "-perf", "-lean", "-abs")), "the plain core",
                set -> set, (argv, said) -> assertTrue(said.startsWith("0\n")
                        && said.contains(" and 5 linked cores, with 16 speeds of the port, Timers"
                                + " C and D have their counts again, also at ")
                        && said.contains("the reads of init are as long as in performance.md"),
                        () -> RIG + " " + String.join(" ", argv)
                                + " does not restore the clock of the serial port:\n" + said));
    }

    /** Programs with several subtunes, which run completely on an emulated
     *  68000 with the TOS calls that they make. The test checks the limit of
     *  the rows after a change of the subtune, the names in the list, the
     *  digits of a typed number, and that a key which is down at the start
     *  must be released first. It checks which programs have lean ticks, and
     *  that they leave the MFP as it was. The serial port must stay on in each
     *  subtune, or be masked in one with Timer D. It checks the column of the
     *  performance bar with a table of each variant, and compares the screens
     *  of the details with a model of their text. The rig only does this check
     *  if -only names it. */
    @Tag(SUBTUNES)
    @Test
    void theRigRunsTheProgramsOfSeveralSubtunes() throws Exception {
        theRigRuns();
        String said = rigWith(List.of("-onlyprogram"));
        assertTrue(said.startsWith("0\n")
                        && said.contains("the program: 25 row limits over a change of subtune,"
                                + " 16 names in the list")
                        && said.contains("a digit kept where a subtune ends;"
                                + " 20 keys down at the start and released")
                        && said.contains("the serial port on in 48 subtunes, and its interrupts"
                                + " masked in 90 with Timer D")
                        && said.contains("lean ticks for one timer, and the vector register"
                                + " after 14 ends of such a program")
                        && said.contains("the bar column of 10 programs on DTX3 to DTX7 tables")
                        && said.contains("574 screens of the details of sets of 1 to 99"
                                + " subtunes"),
                () -> RIG + " -onlyprogram does not run the programs:\n" + said);
    }

    /** The first frames of the tunes of the conformance kit: the player must
     *  do what the record of the reader has. The binder and the reader must
     *  reject the tune of another version. */
    @Test
    void theRigPlaysTheKitAgainstTheReader() throws Exception {
        theRigRuns();
        String said = rigWith(List.of("-kit", FRAMES));
        assertTrue(said.startsWith("0\n")
                        && said.contains("tunes play as the specification reads")
                        && said.contains("the binder and the reader reject it"),
                () -> RIG + " -kit does not play the kit:\n" + said);
    }

    /** The tunes of the kit on the buffered player, without ticks, on the
     *  builds with and without deferred starts and lookups. Each tune plays
     *  on a ring for four frames, and then on the two slots in the
     *  workspace, where each play call prepares its frame. The writes must
     *  be those of the player without the ring, and the record of each timer
     *  in the core must be that of the rig. The repeat row of {@code mapped}
     *  writes a count that its timer already has. The builds without the
     *  lookup leave out the thirteen tunes that need it, and every build leaves
     *  out the tune of another version. */
    @TestFactory
    Stream<DynamicTest> theRigPlaysTheKitWithoutTicks() throws IOException {
        List<String> kit;
        try (var at = Files.list(ConformanceTest.TUNES)) {
            kit = at.map(Path::toString).filter(one -> one.endsWith(".ymxr")).sorted().toList();
        }
        return played(List.of(List.of(), List.of("-defer"), List.of("-map"),
                List.of("-map", "-defer")), "the plain switches", core -> {
            List<String> argv = new ArrayList<>(List.of("-advance", "-frames120", "-j1"));
            argv.addAll(core);
            argv.addAll(kit);
            return argv;
        }, (argv, said) -> assertTrue(said.startsWith("0\n")
                        && said.contains(argv.contains("-map") ? "\n32 tunes, 1 left out: "
                                : "\n19 tunes, 14 left out: "),
                () -> RIG + " " + String.join(" ", argv)
                        + " does not play the kit without ticks:\n" + said));
    }

    /** The tunes with a switch just before or just after a play call, from the
     *  functions near_starts, near_switches and late_calls of the rig, on the
     *  complete core and on a linked one. The rows of that call write the
     *  timer of the switch. In the second run of each tune the odd calls come
     *  late, so the switches after them come before them. */
    @TestFactory
    Stream<DynamicTest> theRigPlaysASwitchBesideAPlayCall() {
        return played(List.of(List.of(), List.of("-linked")), "the complete core", linked -> {
            List<String> argv = new ArrayList<>(List.of("-ticked", "-map", "-defer"));
            argv.addAll(linked);
            argv.addAll(List.of("-frames120", "-j1",
                    "deferred-starts-that-change-the-prescaler-of-a-running-timer-near-a-frame",
                    "deferred-switches-just-past-a-call-whose-row-writes-the-timer",
                    "a-count-after-a-deferred-start-that-resets-the-timer-at-a-late-call",
                    "a-count-past-a-tick-that-comes-before-a-late-call",
                    "a-start-past-a-tick-that-comes-before-a-late-call"));
            return argv;
        }, (argv, said) -> {
            theDtxRigIsThere();
            assertTrue(said.startsWith("0\n") && said.contains("\n5 tunes, 0 left out"),
                    () -> RIG + " " + String.join(" ", argv)
                            + " does not play the switches:\n" + said);
        });
    }

    /** The tunes in which a row recuts a source that plays once, with a tick
     *  just after its play call (ym/ticked/near-recuts.json). That tick reads
     *  the new cut, so the play call must not perform it. The tunes run with
     *  the two values of G that the tools use for a tune with effects. */
    @TestFactory
    Stream<DynamicTest> theRigPlaysARecutBeforeANearTick() {
        return played(List.of(List.of("-near102"), List.of("-near506")), "", near -> {
            List<String> argv = new ArrayList<>(List.of("-ticked", "-map"));
            argv.addAll(near);
            argv.addAll(List.of("-frames120", "-j1",
                    "k1-a-cut-of-one-row-and-a-count-in-row-1",
                    "k2-a-cut-of-one-row-and-a-mapping",
                    "k3-a-cut-of-one-row-and-a-count",
                    "k4-a-cut-of-one-row-and-a-prescaler",
                    "k5-a-cut-of-one-row-and-a-reset-of-the-place",
                    "k6-a-cut-of-one-row-and-a-reset-of-the-timer"));
            return argv;
        }, (argv, said) -> {
            theDtxRigIsThere();
            assertTrue(said.startsWith("0\n")
                            && said.contains(": 6 tunes, 0 left out")
                            && said.contains(" 0 ticks the calls performed")
                            && Pattern.compile("[1-9][0-9]* halts within G after the call of"
                                    + " their row").matcher(said).find(),
                    () -> RIG + " " + String.join(" ", argv)
                            + " does not play the recuts:\n" + said);
        });
    }

    /** The tunes in which a row recuts a source and resets its timer, while
     *  the model does not follow the source (ym/ticked/reset-recuts.json).
     *  The recut must read the timer from before the reset, on the complete
     *  core and on a linked one. */
    @TestFactory
    Stream<DynamicTest> theRigPlaysARecutWithATimerReset() {
        return played(List.of(List.of(), List.of("-linked")), "the complete core", linked -> {
            List<String> argv = new ArrayList<>(List.of("-ticked", "-map", "-defer"));
            argv.addAll(linked);
            argv.addAll(List.of("-j1", "v1-a-cut-and-a-timer-reset-in-one-row",
                    "v2-a-cut-and-a-timer-reset-after-a-start-without-a-cut",
                    "v3-a-cut-and-a-timer-reset-through-a-mapping",
                    "v4-a-cut-a-mapping-and-a-timer-reset-in-one-row",
                    "v5-a-cut-and-a-timer-reset-with-two-columns",
                    "v6-a-cut-and-a-timer-reset-during-a-deferred-start",
                    "v7-a-cut-and-a-timer-reset-after-the-end-of-the-source"));
            return argv;
        }, (argv, said) -> {
            theDtxRigIsThere();
            assertTrue(said.startsWith("0\n") && said.contains("\n7 tunes, 0 left out"),
                    () -> RIG + " " + String.join(" ", argv)
                            + " does not play the recuts:\n" + said);
        });
    }

    /** The tunes in which a row drops a deferred start before it happens
     *  (ym/ticked/dropped-starts.json), with the ticks running. The buffered
     *  player must do every later deferred start as the player without the
     *  ring does, also one after the end of a source. */
    @Test
    void theRigPlaysOnAfterADroppedStart() throws Exception {
        theRigRuns();
        theDtxRigIsThere();
        List<String> argv = List.of("-ticked", "-map", "-defer", "-frames120", "-j1",
                "m1-a-start-of-a-source-that-plays-once-drops-a-pending-start",
                "m2-a-start-of-a-source-that-loops-and-a-stop-drop-one",
                "m3-a-start-after-the-stop-and-rows-that-wrote-the-rate-before-the-drop",
                "m4-a-drop-of-the-second-of-two-beside-a-source-that-plays-once"
                        + "-and-after-a-switch",
                "m5-a-cut-a-recut-while-a-start-is-pending-and-a-start-that-resets-both");
        String said = rigWith(argv);
        assertTrue(said.startsWith("0\n") && said.contains("\n5 tunes, 0 left out"),
                () -> RIG + " " + String.join(" ", argv)
                        + " does not play on after the drop:\n" + said);
    }

    /** The starts that leave a column unset, with the ticks running. The
     *  buffered player must read an unset control as 0, and write the kept
     *  count on a stopped timer, as the player without the ring does
     *  (SPEC.md 1.1.1, 4.3). The functions unset_controls and kept_counts of
     *  the rig make the tunes. */
    @Test
    void theRigPlaysTheStartsThatLeaveAColumnUnset() throws Exception {
        theRigRuns();
        theDtxRigIsThere();
        List<String> argv = List.of("-ticked", "-map", "-frames120", "-j1",
                "unset-control-20", "unset-control-7f",
                "a-kept-count-after-a-stop",
                "a-kept-count-after-the-end-of-a-source",
                "a-kept-count-after-the-end-of-a-mapped-source",
                "a-kept-count-after-the-end-of-a-cut",
                "a-kept-count-and-place-after-the-end-of-a-cut",
                "a-count-before-the-first-start",
                "a-count-before-a-start-that-the-loop-has-on-a-running-timer",
                "a-kept-count-at-a-claim-after-a-restore");
        String said = rigWith(argv);
        assertTrue(said.startsWith("0\n") && said.contains("\n10 tunes, 0 left out"),
                () -> RIG + " " + String.join(" ", argv)
                        + " does not play the starts:\n" + said);
    }

    /** The tunes with a row that writes the running timer while a deferred
     *  start is pending (ym/ticked/pending-rows.json), with the ticks
     *  running. The buffered player must do the start in the tick in which
     *  the player without the ring does it, also if the row sets the mapping
     *  too. */
    @Test
    void theRigPlaysTheRowsWhileAStartIsPending() throws Exception {
        theRigRuns();
        theDtxRigIsThere();
        List<String> argv = List.of("-ticked", "-map", "-defer", "-frames120", "-j1",
                "n1-counts-while-a-start-is-pending",
                "n2-a-prescaler-the-timer-s-reset-and-the-place-s-while-a-start-is-pending",
                "n3-rows-after-the-switch-of-such-a-start",
                "n4-a-running-source-that-plays-once-a-start-replaced-and-one-dropped",
                "n5-a-recut-between-counts-a-cut-s-last-row-and-a-gap-after-the-switch",
                "n6-a-mapping-beside-a-prescaler-and-resets-while-a-start-is-pending");
        String said = rigWith(argv);
        assertTrue(said.startsWith("0\n") && said.contains("\n6 tunes, 0 left out"),
                () -> RIG + " " + String.join(" ", argv)
                        + " does not play the rows of a pending start:\n" + said);
    }

    /** The tunes in ym/ticked/fractions.json, which change the prescaler
     *  before and after a deferred start. */
    @Test
    void theRigKeepsTheFractionOfADeferredStart() throws Exception {
        theRigRuns();
        theDtxRigIsThere();
        List<String> argv = List.of("-ticked", "-map", "-defer", "-frames120", "-j1",
                "fraction", "near");
        String said = rigWith(argv);
        assertTrue(said.startsWith("0\n") && said.contains("\n2 tunes, 0 left out"),
                () -> RIG + " " + String.join(" ", argv)
                        + " does not keep the fraction:\n" + said);
    }

    /** The tune of the rig with two deferred starts after a loop of 2^31 MFP
     *  cycles, with each tick at its CPU cycle. The model of the buffered
     *  player has to move the frame from which it follows the loop before
     *  that (buffer.S, ymxr_mmove), or the second start is lost. */
    @Test
    void theRigPlaysDeferredStartsAfterALongLoop() throws Exception {
        theRigRuns();
        theDtxRigIsThere();
        List<String> argv = List.of("-timed", "-defer", "-frames890", "-j1", "long-loop");
        String said = rigWith(argv);
        assertTrue(said.startsWith("0\n") && said.contains("1 tunes, 0 left out"),
                () -> RIG + " " + String.join(" ", argv)
                        + " does not make both starts:\n" + said);
    }

    /** The tunes that restore a timer and claim it again, with deferred starts
     *  (ym/ticked/restored-starts.json), with the ticks running. After the
     *  restore, the buffered player must go on from the same place as the
     *  player without the ring. */
    @Test
    void theRigPlaysOnAfterARestore() throws Exception {
        theRigRuns();
        theDtxRigIsThere();
        List<String> argv = List.of("-ticked", "-map", "-defer", "-frames120", "-j1",
                "r1-a-restore-after-a-deferred-start",
                "r2-a-deferred-start-in-a-row-after-a-restore",
                "r3-a-restore-while-no-start-is-pending",
                "r4-a-restore-while-a-source-that-plays-once-runs",
                "r5-a-restore-in-the-row-of-a-deferred-start",
                "r6-a-restore-in-the-row-of-a-start");
        String said = rigWith(argv);
        assertTrue(said.startsWith("0\n") && said.contains("\n6 tunes, 0 left out"),
                () -> RIG + " " + String.join(" ", argv)
                        + " does not play on after the restore:\n" + said);
    }

    /** The same tunes on the player without the ring, against the model of the
     *  rig. A start without a reset of the place goes on from the place that
     *  the restore left (SPEC.md 1.8.4, 4.1.1). */
    @TestFactory
    Stream<DynamicTest> aStartAfterARestoreGoesOnFromThePlace() throws Exception {
        List<String> tunes = new ArrayList<>();
        List<byte[]> files = TickedTest.files("restored-starts.json");
        for (int k = 0; k < files.size(); k++) {
            Path file = kept.resolve("restored-starts-r" + (k + 1) + ".ymxr");
            Files.write(file, files.get(k));
            tunes.add(file.toString());
        }
        return played(List.of(List.of(), List.of("-linked"), List.of("-defer", "-map", "-abs")),
                "the plain switches", core -> {
                    List<String> argv = new ArrayList<>(List.of("-onlytunes"));
                    argv.addAll(core);
                    argv.addAll(tunes);
                    return argv;
                }, (argv, said) -> assertTrue(said.startsWith("0\n")
                                && said.contains("\n6 tunes play as the specification reads"),
                        () -> RIG + " " + String.join(" ", argv)
                                + " does not play on after the restore:\n" + said));
    }

    /** The six tunes in which a row has a recut and a remap
     *  (ym/ticked/recut-remap.json), on the player that ymxr-sndh links for
     *  each. It must have the handlers of both mappings. */
    @Test
    void theRigPlaysARecutWithARemapOnLinkedPlayers() throws Exception {
        theRigRuns();
        List<String> argv = new ArrayList<>(List.of("-onlytunes", "-linked"));
        List<byte[]> files = TickedTest.files("recut-remap.json");
        for (int k = 0; k < files.size(); k++) {
            Path file = kept.resolve("recut-remap-r" + (k + 1) + ".ymxr");
            Files.write(file, files.get(k));
            argv.add(file.toString());
        }
        String said = rigWith(argv);
        assertTrue(said.startsWith("0\n")
                        && said.contains("\n6 tunes play as the specification reads"),
                () -> RIG + " " + String.join(" ", argv) + " does not play the tunes:\n" + said);
    }

    /** The tunes that set another prescaler on a running timer, two for each
     *  timer (ym/ticked/prescalers.json). Both players must read the data
     *  register before that write (SPEC.md 1.9.4). In the last four a
     *  deferred start makes it. */
    @TestFactory
    Stream<DynamicTest> theRigReadsTheCountBeforeANewPrescaler() throws Exception {
        List<byte[]> files = TickedTest.files("prescalers.json");
        List<String> names = new ArrayList<>();
        for (int k = 0; k < files.size(); k++) {
            Path file = kept.resolve("prescalers-t" + (k + 1) + ".ymxr");
            Files.write(file, files.get(k));
            names.add(file.toString());
        }
        return played(List.of(List.of(), List.of("-defer", "-frames600")),
                "in the frame", late -> {
                    List<String> argv = new ArrayList<>(List.of("-ticked", "-j1"));
                    argv.addAll(late);
                    argv.addAll(late.isEmpty() ? names.subList(0, 4) : names.subList(4, 8));
                    return argv;
                }, (argv, said) -> assertTrue(
                        said.startsWith("0\n") && said.contains("4 tunes, 0 left out"),
                        () -> RIG + " " + String.join(" ", argv)
                                + " does not play the tunes:\n" + said));
    }

    /** The tunes that set another prescaler and another count on a running
     *  timer in every row, one for each timer (ym/ticked/prescalers.json).
     *  Both players must write the two at one level 7, because a tick between
     *  them starts a period that is shorter than a tick, and then the play
     *  call does not end (SPEC.md 1.9.4). With {@code -timed} and
     *  {@code -masked} the rig runs each tick at its cycle. */
    @TestFactory
    Stream<DynamicTest> theRigPlaysANewPrescalerWithANewCount() throws Exception {
        List<byte[]> files = TickedTest.files("prescalers.json");
        List<String> names = new ArrayList<>();
        for (int k = 8; k < files.size(); k++) {
            Path file = kept.resolve("prescalers-both-t" + (k + 1) + ".ymxr");
            Files.write(file, files.get(k));
            names.add(file.toString());
        }
        return played(List.of(List.of("-timed", "-frames100"),
                List.of("-timed", "-frames100", "-linked"),
                List.of("-timed", "-frames100", "-map", "-defer"),
                List.of("-masked", "-frames40"),
                List.of("-masked", "-frames40", "-map", "-defer")), "", run -> {
                    List<String> argv = new ArrayList<>(run);
                    argv.add("-j1");
                    argv.addAll(names);
                    return argv;
                }, (argv, said) -> {
                    theDtxRigIsThere();
                    // -masked with -defer adds a tune whose play calls come late
                    int tunes = argv.contains("-masked") && argv.contains("-defer") ? 5 : 4;
                    assertTrue(said.startsWith("0\n")
                                    && said.contains("\n" + tunes + " tunes, 0 left out"),
                            () -> RIG + " " + String.join(" ", argv)
                                    + " does not play the tunes:\n" + said);
                });
    }

    /** How long interrupts wait at most in a frame, on both players, beside
     *  syncs of three voices and beside long operations of an effect
     *  (ym/ticked/masked.json). A tick of another timer can come between two
     *  voices and during such an operation (SPEC.md 4.2.1). */
    @Test
    void theRigMeasuresHowLongInterruptsWait() throws Exception {
        theRigRuns();
        theDtxRigIsThere();
        List<String> argv = new ArrayList<>(List.of("-masked", "-map", "-defer", "-frames40",
                "-j1"));
        List<byte[]> files = TickedTest.files("masked.json");
        for (int k = 0; k < files.size(); k++) {
            Path file = kept.resolve("masked-m" + (k + 1) + ".ymxr");
            Files.write(file, files.get(k));
            argv.add(file.toString());
        }
        String said = rigWith(argv);
        // four files, and the tune whose play calls come late
        assertTrue(said.startsWith("0\n") && said.contains("\n5 tunes, 0 left out"),
                () -> RIG + " " + String.join(" ", argv) + " measures more:\n" + said);
    }

    /** The tunes with a source that plays once and with cuts
     *  (ym/ticked/once-and-cuts.json), on the buffered player that ymxr-sndh
     *  links for each, with the ticks running. */
    @Test
    void theRigPlaysASourceThatPlaysOnceBesideCuts() throws Exception {
        theRigRuns();
        theDtxRigIsThere();
        List<String> argv = List.of("-ticked", "-map", "-linked", "-frames120", "-j1",
                "o1-a-drum-that-plays-once-and-a-mapped-cut",
                "o2-a-cut-on-timer-a",
                "o3-a-drum-on-timer-a-and-a-cut-on-timer-b");
        String said = rigWith(argv);
        assertTrue(said.startsWith("0\n") && said.contains("\n3 tunes, 0 left out"),
                () -> RIG + " " + String.join(" ", argv)
                        + " does not play the tunes:\n" + said);
    }

    /** The three tunes of the rig that recut a source to cut 0, the whole
     *  table, with the ticks running (cut_cases). The cut index does not have
     *  rows for cut 0. The buffered player must use rows 0 to R - 1 on each
     *  path of a recut, as the player without the ring does (SPEC.md
     *  1.11.1). */
    @Test
    void theRigPlaysRecutsToTheWholeTable() throws Exception {
        theRigRuns();
        theDtxRigIsThere();
        List<String> argv = List.of("-ticked", "-map", "-defer", "-frames120", "-j1",
                "recuts-to-cut-0-of-one-two-and-three-columns-with-more-cuts-than-rows",
                "recuts-to-cut-0-through-a-transformation-after-a-remap-to-the-identity"
                        + "-and-of-a-source-that-plays-once",
                "recuts-to-cut-0-while-a-start-is-pending");
        String said = rigWith(argv);
        assertTrue(said.startsWith("0\n") && said.contains("\n3 tunes, 0 left out"),
                () -> RIG + " " + String.join(" ", argv)
                        + " does not play the recuts:\n" + said);
    }

    /** The four tunes of the rig with a sync beside a timer that runs
     *  (sync_cases). The frame leaves out the sync of a voice only if the
     *  running handler writes its period, also if the last row with a target
     *  has set another one (SPEC.md 4.4.1, 5.2.1). */
    @TestFactory
    Stream<DynamicTest> theRigSyncsBesideATimerThatRuns() {
        return played(List.of(List.of(), List.of("-abs"), List.of("-defer", "-map")),
                "the plain switches", core -> {
                    List<String> argv = new ArrayList<>(List.of("-onlysyncing"));
                    argv.addAll(core);
                    return argv;
                }, (argv, said) -> assertTrue(said.startsWith("0\n")
                                && said.contains("syncs beside a timer that runs: 4 tunes"),
                        () -> RIG + " " + String.join(" ", argv)
                                + " does not play the syncs:\n" + said));
    }

    /** The same tunes on the buffered player, with the ticks running. The
     *  tune with copy from frame is only on the core with the lookup. */
    @TestFactory
    Stream<DynamicTest> theBufferedPlayerSyncsBesideATimerThatRuns() {
        List<String> names = List.of("syncs-while-the-second-of-two-deferred-starts-waits",
                "syncs-after-a-row-that-sets-the-target-alone", "syncs-beside-sources-of-one-row",
                "copy-from-frame-after-a-row-that-sets-the-target-alone");
        return played(List.of(List.of(), List.of("-map"), List.of("-defer", "-map")),
                "the plain switches", core -> {
                    List<String> argv = new ArrayList<>(List.of("-ticked", "-frames120", "-j1"));
                    argv.addAll(core);
                    argv.addAll(core.isEmpty() ? names.subList(0, 3) : names);
                    return argv;
                }, (argv, said) -> {
                    theDtxRigIsThere();
                    int tunes = argv.contains("-map") ? 4 : 3;
                    assertTrue(said.startsWith("0\n")
                                    && said.contains("\n" + tunes + " tunes, 0 left out"),
                            () -> RIG + " " + String.join(" ", argv)
                                    + " does not play the syncs:\n" + said);
                });
    }

    /** The tunes of the rig with a row that starts the envelope before the
     *  timer that cuts it (restart_cases, SPEC.md 4.3.4). */
    @TestFactory
    Stream<DynamicTest> theRigStartsTheEnvelopeBeforeItsTimer() {
        return played(List.of(List.of(), List.of("-perf", "-lean", "-abs"), List.of("-map"),
                List.of("-map", "-defer")),
                "the plain switches", core -> {
                    List<String> argv = new ArrayList<>(List.of("-onlyrestarting"));
                    argv.addAll(core);
                    return argv;
                }, (argv, said) -> assertTrue(said.startsWith("0\n")
                                && said.contains("the envelope before its timer: "
                                        + (argv.contains("-map") ? "8 tunes, 32" : "5 tunes, 26")
                                        + " starts"),
                        () -> RIG + " " + String.join(" ", argv)
                                + " does not start the envelope before its timer:\n" + said));
    }

    /** The same tunes on the buffered player, with the ticks running, and on
     *  the player that ymxr-sndh links for each. The tunes with copy from
     *  frame are only on the core with the lookup. */
    @TestFactory
    Stream<DynamicTest> theBufferedPlayerStartsTheEnvelopeBeforeItsTimer() {
        List<String> names = IntStream.rangeClosed(1, 8).mapToObj(n -> "restart-" + n).toList();
        return played(List.of(List.of(), List.of("-map"), List.of("-defer", "-map"),
                List.of("-linked", "-map")), "the plain switches", core -> {
                    List<String> argv = new ArrayList<>(List.of("-ticked", "-frames120", "-j1"));
                    argv.addAll(core);
                    argv.addAll(core.isEmpty() ? names.subList(0, 5) : names);
                    return argv;
                }, (argv, said) -> {
                    theDtxRigIsThere();
                    int tunes = argv.contains("-map") ? 8 : 5;
                    assertTrue(said.startsWith("0\n")
                                    && said.contains("\n" + tunes + " tunes, 0 left out"),
                            () -> RIG + " " + String.join(" ", argv)
                                    + " does not start the envelope before its timer:\n" + said);
                });
    }

    /** The two tunes of the kit with cuts, on the buffered player that
     *  ymxr-sndh links for each, with the ticks running. Every frame and
     *  every tick must write the same as on the player without the ring. A
     *  source with a cut uses the counted handler. The linker keeps that
     *  handler for these tunes, and leaves out the start of several columns,
     *  so that block must be in the list of the blocks that are left out
     *  (doc/LINKER.md, Cuts). */
    @TestFactory
    Stream<DynamicTest> theRigPlaysTheCutsOnLinkedBufferedPlayers() {
        return played(List.of(List.of(), List.of("-abs")), "the plain switches", core -> {
            List<String> argv = new ArrayList<>(List.of("-ticked", "-linked", "-map",
                    "-frames120", "-j1"));
            argv.addAll(core);
            argv.addAll(List.of("doc/conformance/tunes/cut.ymxr",
                    "doc/conformance/tunes/cuts.ymxr"));
            return argv;
        }, (argv, said) -> {
            theDtxRigIsThere();
            assertTrue(said.startsWith("0\n")
                            && said.contains("\n2 tunes, 0 left out")
                            && Pattern.compile("^cuts?\\.ymxr +\\S+-buf\\.bin linked, .*, several,"
                                    + ".* left out$", Pattern.MULTILINE).matcher(said)
                                    .results().count() == 2,
                    () -> RIG + " " + String.join(" ", argv)
                            + " does not play the cuts on linked buffered players:\n" + said);
        });
    }

    /** Six tunes of the kit on the buffered player that ymxr-sndh links for
     *  each. The test does an init, a stop, and a switch to another subtune
     *  and back, and with the flags for the timers also the restores of a
     *  claim list. The writes must be the same as those of the complete core
     *  with the same switches, and no block that was left out may be used. An
     *  init, a stop or a restore could use the installer of an effect without
     *  deferred starts, and would then read or write the code that follows it
     *  (doc/tools.md 17.1). In five of the six tunes one installer is left
     *  out and another is kept, and these stop while a deferred start is
     *  waiting. */
    @TestFactory
    Stream<DynamicTest> theRigStopsAndSwitchesOnLinkedBufferedPlayers() {
        return played(List.of(List.of(), List.of("-abs"), FILL,
                List.of("-abs", "-lazy", "-restore2")), "the plain switches", core -> {
            List<String> argv = new ArrayList<>(List.of("-blocks", "-map", "-j1"));
            argv.addAll(core);
            for (String tune : List.of("mapped", "sync-copies", "sync-start-copies", "cuts",
                    "deferred", "claims")) {
                argv.add("doc/conformance/tunes/" + tune + ".ymxr");
            }
            return argv;
        }, (argv, said) -> {
            theDtxRigIsThere();
            assertTrue(said.startsWith("0\n")
                            && said.contains("\n6 tunes, 0 left out, 5 with an installer kept"
                                    + " and one left out")
                            && Pattern.compile(" [1-9][0-9]* stops with a hook in place,"
                                    + " [1-9][0-9]* restores$", Pattern.MULTILINE)
                                    .matcher(said).find(),
                    () -> RIG + " " + String.join(" ", argv)
                            + " does not stop or switch as on the whole core:\n" + said);
        });
    }

    /** The tune for the run that counts cycles. It has 182 frames, so all of
     *  it plays in seconds, and a source on Timer D, so that the image has a
     *  table for a source as well. performance.md has a row for it. */
    private static final String COUNTED = "ym/test/Turrican 2 - world completed 1.ym";

    /** The DTX checkout, whose rig has the cycle counter, and whose classes
     *  have the packer. */
    private static Path dtxRepo() {
        String named = System.getenv("DTX_REPO");
        return Path.of(named == null || named.isEmpty() ? "../DTX" : named);
    }

    /** Skips the test if that checkout does not have the rig. */
    private static void theDtxRigIsThere() {
        Path rig = dtxRepo().resolve("68k/test/emu/test_dtx.py");
        Assumptions.assumeTrue(Files.isRegularFile(rig),
                "no DTX rig at " + rig + ": DTX_REPO names the checkout");
    }

    /**
     * The mode {@code -refill} of the rig for one complete tune. It counts
     * the play call, the advance of DTX and the parts of a refill, and
     * compares them with the row of the tune in performance.md. If the rig
     * reads the image of the binder in a wrong way, this fails within
     * seconds. The checks before the tunes run in
     * {@link #theRigPlaysTheKitAgainstTheReader}, on the same core.
     */
    @Test
    void theRigCountsAWholeTuneAgainstTheDocument() throws Exception {
        theRigRuns();
        theDtxRigIsThere();
        Path packager = dtxRepo().resolve("target/classes/org/dtx/Packager.class");
        Assumptions.assumeTrue(Files.isRegularFile(packager),
                "DTX's classes are not built at " + packager);
        String said = rigWith(List.of("-onlytunes", "-refill", COUNTED));
        assertTrue(said.startsWith("0\n")
                        && said.contains("1 tunes play as the specification reads")
                        && said.contains("cycles outside the decoder"),
                () -> RIG + " -refill does not count " + COUNTED + ":\n" + said);
    }

    /** Two short tunes with {@code -cycles}, played in one process, and with
     *  {@code -j2} in two processes. In one process the second tune starts
     *  after the result of the first has been read. Both runs must print the
     *  same lines (doc/tools.md 17). */
    @Test
    void theRigPrintsTheSameLinesFromOneProcessAndFromTwo() throws Exception {
        theRigRuns();
        theDtxRigIsThere();
        List<String> argv = List.of("-cycles", "-onlytunes", COUNTED,
                "ym/test/Chambers of Shaolin 5 - you blew it!.ym");
        String one = rigWith(argv);
        assertTrue(one.startsWith("0\n")
                        && one.contains("2 tunes play as the specification reads"),
                () -> RIG + " " + String.join(" ", argv) + " does not play two tunes:\n" + one);
        List<String> parts = new ArrayList<>(List.of("-j2"));
        parts.addAll(argv);
        assertEquals(one, rigWith(parts), "the lines of " + RIG + " with -j2");
    }

    /** {@code YMXR_FLAGS} reaches the conversion of a {@code .ymxs} file and
     *  the core column of {@code -split}: in DTX7 the calls have other cycles,
     *  and the row is not compared with that of DTX3 (doc/tools.md 17). */
    @Test
    void theFlagsReachAStructureAndTheRowOfSplit() throws Exception {
        theRigRuns();
        theDtxRigIsThere();
        Path square = kept.resolve("square-sync.ymxs");
        Files.copy(Path.of("ym/square-sync/square-sync.json"), square);
        List<String> argv = List.of("-onlytunes", "-frames200", "-cycles", square.toString());
        Pattern most = Pattern.compile("play +(\\d+) cycles on average, +(\\d+) at most");
        List<String> found = new ArrayList<>();
        for (String flags : List.of("", "-dtx7")) {
            String said = rigWith(argv, flags);
            Matcher cycles = most.matcher(said);
            assertTrue(said.startsWith("0\n") && cycles.find(),
                    () -> RIG + " with YMXR_FLAGS=" + flags + ":\n" + said);
            found.add(cycles.group());
        }
        assertNotEquals(found.get(0), found.get(1), "the cycles of DTX3 and DTX7");
        String said = rigWith(List.of("-split", COUNTED), "-dtx7");
        assertTrue(said.startsWith("0\n") && said.contains(" | -dtx7 | "),
                () -> RIG + " -split in DTX7:\n" + said);
    }

    /** A host that empties the register block of a frame, in a tune with
     *  deferred starts and syncs (doc/tools.md, Sound effects). */
    @Test
    void theRigEmptiesTheRegisterBlock() throws Exception {
        theRigRuns();
        theDtxRigIsThere();
        String said = rigWith(List.of("-sfx", "-map", "-frames20",
                "doc/conformance/tunes/deferred.ymxr"));
        assertTrue(said.startsWith("0\n") && said.contains(" blocks emptied"),
                () -> RIG + " -sfx -map:\n" + said);
    }

    /** The cycles of a linked player, which does not have the routines that
     *  its tune does not use (doc/LINKER.md). */
    @Test
    void theCyclesOfALinkedPlayerAreCounted() throws Exception {
        theRigRuns();
        theDtxRigIsThere();
        String said = rigWith(List.of("-onlytunes", "-linked", "-frames40", "-cycles",
                "doc/conformance/tunes/sync.ymxr"));
        assertTrue(said.startsWith("0\n") && said.contains(" cycles on average"),
                () -> RIG + " -linked -cycles:\n" + said);
    }

    /** A restore with a claim of the same timer in the next row: the player
     *  performs both in one call (SPEC.md 3.6.3). */
    @Test
    void aRestoreWithAClaimInTheNextRowPlays() throws Exception {
        theRigRuns();
        Path tune = kept.resolve("restore-claim.ymxs");
        Files.writeString(tune, """
                {"format":"ymxs","version":15,"tunes":[{
                 "title":"A restore, and a claim in the next row","composer":"",
                 "writer":"by hand","rate":50,"rows":4,"repeat":null,
                 "sources":[{"name":"square","repeat":0,"values":[15,0]}],
                 "transformations":[],"registers":{"r7":[62,-3]},
                 "timerA":{"source":[1,-1,1,-1],"target":[8,-3],"prescaler":[64,-3],
                  "count":[96,-3],"timerReset":[1,-1,1,-1],"claimRestore":[1,2,1,2]}}]}
                """);
        String said = rigWith(List.of("-onlytunes", tune.toString()));
        assertTrue(said.startsWith("0\n") && said.contains(" 14 ticks"),
                () -> RIG + " on a restore with a claim:\n" + said);
    }

    /** Two tunes in which a timer runs on the sync target of voice A, and a
     *  row without a timer reset starts a source on that of voice B: a source
     *  with rows, and copy from frame. A tick of the timer must have the
     *  voice and the period of the same source (SPEC.md 4.2.1). */
    @TestFactory
    Stream<DynamicTest> theRigMovesASyncToAnotherVoice() throws Exception {
        String tune = """
                {"format":"ymxs","version":15,"tunes":[{
                 "title":"A sync moves to another voice","composer":"",
                 "writer":"by hand","rate":50,"rows":8,"repeat":0,
                 "sources":[{"name":"low","repeat":0,"values":[[100,1],[110,1]]},
                  {"name":"high","repeat":0,"values":[[200,2],[210,2]]}],
                 "transformations":[],"registers":{"r0":[33,-7],"r1":[1,-7],
                  "r2":[44,-7],"r3":[2,-7],"r7":[60,-7],"r8":[12,-7],"r9":[12,-7]},
                 "timerA":{"source":[%s],"target":[25,-3,26,-3],
                  "prescaler":[64,-3,64,-3],"count":[77,-3,77,-3],
                  "timerReset":[1,-7],"placeReset":[1,-3,1,-3],"stop":[-7,1]}}]}
                """;
        List<String> names = new ArrayList<>();
        for (String source : List.of("1,-3,2,-3", "0,-3,0,-3")) {
            List<String> flags = new ArrayList<>(List.of("-dtx3", "-silent"));
            org.ymxs.tool.Tool tool = org.ymxs.tool.Tool.of("ymxs-to-ymxr", flags, Ymxs.PACKING);
            Path file = kept.resolve("moved-sync" + names.size() + ".ymxr");
            Files.write(file, Ymxs.tuneFiles("test", tool,
                    org.ymxs.Text.read(tune.formatted(source)),
                    Ymxs.Packing.of(tool, flags), new Report()).get(0));
            names.add(file.toString());
        }
        return played(List.of(List.of(), List.of("-linked"), List.of("-defer", "-map")),
                "the plain core", core -> {
                    List<String> argv = new ArrayList<>(List.of("-kit", "-onlytunes"));
                    argv.addAll(core);
                    argv.addAll(names);
                    return argv;
                }, (argv, said) -> assertTrue(said.startsWith("0\n")
                                && said.contains("2 tunes play as the specification reads"),
                        () -> RIG + " " + String.join(" ", argv)
                                + " does not play the tunes:\n" + said));
    }

    @Test
    void aFlagThatTheRigDoesNotHaveIsAnError() throws Exception {
        theRigRuns();
        String said = rigWith(List.of("-onlytunes", "-buffered",
                "doc/conformance/tunes/plays-once.ymxr"));
        assertTrue(said.startsWith("2\ntest_ymxr.py: no flag -buffered (doc/tools.md 17);"
                + " -ticked and -advance play the buffered core\n"), said);
    }

    /** ym/convert.py packs the dumps in this repository with dtx-write. */
    @Test
    void theColumnsAreMeasured() {
        theRigRuns();
        Assumptions.assumeTrue(runs("7z", "i"), "no 7z");
        for (String mode : List.of("corpus", "envelope", "frame")) {
            assertTrue(runs("env", "YM_CORPUS=ym/test", "python3", "ym/convert.py", mode),
                    "ym/convert.py " + mode);
        }
    }

    /** The path of a tool in an environment variable, or else its name. */
    private static String named(String variable, String plain) {
        String said = System.getenv(variable);
        return said == null || said.isEmpty() ? plain : said;
    }
}
