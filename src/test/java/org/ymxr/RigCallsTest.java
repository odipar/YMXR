package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

/**
 * Checks rig tool calls and capped emulation runs against SPEC.md 4 and 5.
 * The model compares frame writes, MFP programming, handler places and
 * tick writes. Short runs cover starts, retunes and stops; complete runs
 * also reach tune wraps and endings.
 *
 * <p>Run each combination of source addressing, lean ticks, monitoring,
 * deferred starts and optional lookups. Conformance tunes add multi-column
 * targets, counted sources and mapped deferred starts absent from dumps.
 * Linked players play those tunes and the tunes the rig's generator draws.
 * A complete refill run on one source tune checks reader-image bounds
 * against performance.md.
 *
 * <p>Hatari modes require a TOS image and run separately. Missing local
 * tools skip these tests; bin/suite requires them.
 *
 * <p>A factory starts its rig runs together, at most {@link #parallel()}
 * at a time, and each of its tests waits for its run.
 */
final class RigCallsTest {

    private static final Path RIG = Path.of("68k", "test", "emu", "test_ymxr.py");

    /** The check of a host player and the tunes a host loads. */
    private static final Path LOADED = Path.of("68k", "test", "emu", "loaded_tunes.py");

    /** The check of a host player with a resident bank. */
    private static final Path BANK = Path.of("68k", "test", "emu", "resident_bank.py");

    /** The check of an SNDH file with the front of a set. */
    private static final Path FRONT = Path.of("68k", "test", "emu", "set_front.py");

    /** The frames a tune is played for here. Enough to reach a start, a
     *  retune and a stop on the two built tunes, and short enough that the
     *  emulator keeps up with a build. */
    private static final String FRAMES = "-frames24";

    /** The two tunes built for the shapes an effect runs: a drum
     *  preempting a square on its voice, and a note struck again at the
     *  rate already running. */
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

    /** The flags in the rig that belong to another program: the
     *  assembler's, the emulator's, and DTX's dtx-write, which the rig runs
     *  to read a table back and to pack one again with a row set by hand,
     *  at a unit, a ring and its copies. */
    private static final List<String> ANOTHER_PROGRAMS =
            List.of("-m68000", "-fr", "-i", "-o", "-l", "-d", "-s", "-c", "-D",
                    "-text", "-k", "-m", "-copies");

    /** The flags the rig reads itself, out of the usage it prints: a line
     *  of that block opens with the rig's name and the flag. A flag the rig
     *  documents for itself is no tool's. */
    private static List<String> itsOwn(String said) {
        List<String> out = new ArrayList<>();
        Matcher flag = Pattern.compile("test_ymxr\\.py (-[a-z]+)").matcher(said);
        while (flag.find()) {
            out.add(flag.group(1));
        }
        return out;
    }

    /**
     * Every flag the rig passes to a tool is one that tool reads.
     *
     * <p>A flag the rig builds with {@code "-r%d"} reaches the tool as
     * {@code -r}, so the stems are compared. A tool that drops a flag the
     * rig passes fails here, which is how a rig rots between runs.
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
        Matcher flag = Pattern.compile("\"(-[a-z]+)(?:%[ds])?\"").matcher(said);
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
    }

    /** What the rig runs: python3 with unicorn, rmac, DTX's dtx-write and
     *  the tools this repository builds. */
    private static void theRigRuns() {
        String missing = missing();
        Assumptions.assumeTrue(missing == null, missing);
    }

    /** The first of the rig's programs absent here, or null where each is
     *  present. */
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

    /** The property that sets how many rig runs a factory has going at
     *  once. */
    static final String PARALLEL = "rig.parallel";

    /** The rig runs a factory has going at once: {@link #PARALLEL}, or the
     *  processors the JVM counts. A run is python3 and the tools it starts,
     *  and it waits on those for most of its time. */
    static int parallel() {
        String named = System.getProperty(PARALLEL);
        int count = named == null || named.isEmpty()
                ? Runtime.getRuntime().availableProcessors() : Integer.parseInt(named);
        if (count < 1) {
            throw new IllegalArgumentException(PARALLEL + " reads a count of 1 or more, and not "
                    + named);
        }
        return count;
    }

    /**
     * The rig run with each argv, started together, {@link #parallel()} at a
     * time, each run's output in its future in the order of {@code argvs}.
     * One tool call goes first: after a clean build {@code bin/run} builds the
     * classes on the first call, under a lock another call waits three
     * minutes on at most. Where a program of the rig is absent, the futures
     * stay unstarted, and each test skips in {@link #theRigRuns()} before it
     * reads one.
     */
    private static List<CompletableFuture<String>> started(List<List<String>> argvs) {
        return started(RIG, argvs);
    }

    /** The same with {@code script} in place of the rig's. */
    private static List<CompletableFuture<String>> started(Path script,
            List<List<String>> argvs) {
        List<CompletableFuture<String>> out = new ArrayList<>();
        if (missing() != null) {
            for (int i = 0; i < argvs.size(); i++) {
                out.add(new CompletableFuture<>());
            }
            return out;
        }
        runs("bin/ymxr-bind", "-h");
        ExecutorService pool = Executors.newFixedThreadPool(parallel(), task -> {
            Thread thread = new Thread(task, "rig");
            thread.setDaemon(true);
            return thread;
        });
        for (List<String> argv : argvs) {
            out.add(CompletableFuture.supplyAsync(() -> {
                try {
                    return rigWith(script, argv, "");
                } catch (Exception failed) {
                    throw new IllegalStateException(script + " " + String.join(" ", argv)
                            + " did not run", failed);
                }
            }, pool));
        }
        pool.shutdown();
        return out;
    }

    /** What a test reads of its rig run: the arguments of the run, and
     *  what it printed. */
    private interface Checked {
        void check(List<String> argv, String said);
    }

    /** A test each set of switches, named by them or {@code plain} for the
     *  empty set: the rig run with {@code argvOf} the set, started with the
     *  other runs of the factory ({@link #started}), and {@code checked} on
     *  what it printed. */
    private static Stream<DynamicTest> played(List<List<String>> sets, String plain,
            Function<List<String>, List<String>> argvOf, Checked checked) {
        List<List<String>> argvs = sets.stream().map(argvOf).toList();
        List<CompletableFuture<String>> runs = started(argvs);
        return IntStream.range(0, sets.size()).mapToObj(i -> DynamicTest.dynamicTest(
                sets.get(i).isEmpty() ? plain : String.join(" ", sets.get(i)), () -> {
                    theRigRuns();
                    checked.check(argvs.get(i), runs.get(i).join());
                }));
    }

    /** The rig run with {@code argv} after its name, and what it printed. */
    private static String rigWith(List<String> argv) throws Exception {
        return rigWith(argv, "");
    }

    /** The same with {@code flags} added to the rig's conversions
     *  (tools.md 17). */
    private static String rigWith(List<String> argv, String flags) throws Exception {
        return rigWith(RIG, argv, flags);
    }

    private static String rigWith(Path script, List<String> argv, String flags)
            throws Exception {
        List<String> all = new ArrayList<>(List.of("python3", script.toString()));
        all.addAll(argv);
        ProcessBuilder rig = new ProcessBuilder(all).redirectErrorStream(true);
        if (!flags.isEmpty()) {
            rig.environment().put("YMXR_FLAGS", flags);
        }
        Process ran = rig.start();
        String said = new String(ran.getInputStream().readAllBytes(),
                StandardCharsets.UTF_8);
        return ran.waitFor() + "\n" + said;
    }

    /** The fill of the runs of the matrix: each implicit timer claimed at
     *  the first row that runs its effect, and restored at a Stop followed
     *  by two frames or more (tools.md 4.8). */
    private static final List<String> FILL = List.of("-lazy", "-restore2");

    /** The thirty-two cores a release ships, as the rig's switches select
     *  them, each with and without the fill {@code -lazy -restore2}
     *  (tools.md 4.8): the plain core, and {@code -abs}, {@code -lean},
     *  {@code -perf}, {@code -defer}, {@code -map} and the fill alone and
     *  together, sixty-four runs. */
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

    /** The property that selects a shard of the sixty-four runs. */
    static final String SHARD = "rig.shard";

    /**
     * The cores of a shard. Absent or empty, the shard is every core; {@code
     * none} is no core; {@code k/n} is each core whose index in {@code all}
     * leaves k after a division by n, so the shards 0 to n - 1 of n are every
     * core once. The workflow runs each factory of the matrix in jobs of a
     * shard each, and its rig job none (.github/workflows/test.yml).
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

    /** The switches a linked player is linked under, the sixteen sets of
     *  {@code -perf}, {@code -lean}, {@code -abs} and the fill: ymxr-sndh
     *  picks the deferred start and the lookup by the tunes' effects, and
     *  links the claims blocks where the fill writes a claim list. */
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

    /** A job of the workflow: its lines from its name to the next job. */
    static String job(String workflow, String name) {
        Matcher job = Pattern.compile("^  " + name + ":\\n(.*?)(?=^  [#a-z]|\\z)",
                Pattern.MULTILINE | Pattern.DOTALL).matcher(workflow);
        assertTrue(job.find(), () -> "the workflow lacks the job " + name);
        return job.group(1);
    }

    /**
     * The jobs of the workflow that run the matrix: the job {@code cores} runs
     * the built tunes in the sixty-four runs of the cores, {@code linked} the
     * kit on linked players and {@code generated} the generator's tunes, each
     * with the sixteen sets of switches. Each job's matrix of shards is 0
     * to n - 1, each shard runs the factory with {@code -Drig.shard=k/n} and
     * has at least one run, and the shards are every run once. The suite job
     * runs every test but this class, and the rig job this class with the
     * shard none.
     */
    @Test
    void theShardsOfTheWorkflowAreEveryRunOnce() throws IOException {
        assertTrue(CORES.size() == 64 && LINKED.size() == 16,
                () -> CORES.size() + " cores and " + LINKED.size() + " sets, not 64 and 16");
        String workflow = Files.readString(Path.of(".github/workflows/test.yml"));
        assertTrue(job(workflow, "suite").contains("bin/suite '-Dtest=!RigCallsTest'\n")
                        && job(workflow, "rig").contains(
                                "bin/suite -Dtest=RigCallsTest -Drig.shard=none\n"),
                "the suite job runs another set of tests than all but RigCallsTest, or the"
                        + " rig job another than RigCallsTest with the shard none");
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

    /** The conformance kit's tunes, the 20 of the check of deferred
     *  starts, the 33 of the check of tunes that map a value, the 17 of the
     *  check of cuts and the 5 of the check of copy from frame, each on the
     *  player ymxr-sndh links for it, under each set of switches: the tool's
     *  core against the rig's link of the assembled core, and every tick
     *  against the model (doc/LINKER.md, The check). The workflow runs the
     *  sets in the four jobs {@code linked}. */
    @TestFactory
    Stream<DynamicTest> theRigPlaysOnLinkedPlayersOfEverySetOfSwitches() {
        return played(shard(LINKED, System.getProperty(SHARD)), "the plain switches", core -> {
            List<String> argv = new ArrayList<>(List.of("-linked", "-kit", "-defer", "-map",
                    FRAMES));
            argv.addAll(core);
            return argv;
        }, (argv, said) -> assertTrue(said.startsWith("0\n")
                        && said.contains("28 tunes play as the specification reads")
                        && said.contains("deferred starts: 20 tunes")
                        && said.contains("tunes that map a value: 33 tunes")
                        && said.contains("cuts: 17 tunes")
                        && said.contains("copy from frame: 5 tunes")
                        && said.contains("linked, "),
                () -> RIG + " " + String.join(" ", argv) + " does not play on"
                        + " linked players:\n" + said));
    }

    /** The run of the rig's generator here: the count of tunes and the
     *  seed. Tune i of the run is tune SEED + i of the generator. */
    static final int GENERATED = 20;
    static final int SEED = 0;

    /** The flags of that run, as the documents name them. */
    static final String DRAWN = "-generated" + GENERATED + " -seed" + SEED;

    /** The operations of issue #341's list, by the names of the rig's
     *  coverage line: the run requires each of them at least once, so a
     *  change of the generator that leaves one out fails here. */
    private static final List<String> COVERED = List.of(
            "starts at the frame on an idle timer", "starts at the frame on a running timer",
            "deferred starts on an idle timer", "deferred starts on a running timer",
            "starts that set the source column alone", "starts at the running rate",
            "retunes", "stops", "remaps between transformations", "remaps to the identity",
            "remaps from the identity", "rows that set the target column alone",
            "starts under a cut", "recuts", "tunes that repeat to a row", "tunes that play once",
            "sets of several subtunes", "starts of copy from frame",
            "starts of copy from frame through a transformation",
            "rows that set a register copy from frame runs on");

    /** The operations of {@link #COVERED} the coverage line counts none of,
     *  and the shapes, effects and targets it finds short of all. */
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

    /** The generator's tunes of {@link #DRAWN}, each on the player
     *  ymxr-sndh links for it, under each set of switches: the tool's
     *  core against the rig's link of the assembled core, every tick against
     *  the model and every frame against the reader's record (doc/LINKER.md,
     *  The check), and each operation of {@link #COVERED}, each shape, each
     *  effect and each target in the run. The workflow runs the sixteen sets
     *  in the two jobs {@code generated}, and its rig job none. */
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

    /** A counted source of one row stops during a start with timerReset
     *  clear. The frame writes the select and the next tick reads the last
     *  row and stops again (SPEC.md 1.9.4, 5.1). */
    @Test
    void aCountedOneRowSourceCanStopBeforeTheSelect() throws Exception {
        theRigRuns();
        String said = rigWith(List.of("-linked", "-generated1", "-seed116"));
        assertTrue(said.startsWith("0\n")
                        && said.contains("ticks that end a counted one-row source before the select: 1")
                        && said.contains("1 generated tune, tune 116, 3 subtunes, plays"),
                () -> RIG + " -linked -generated1 -seed116:\n" + said);
    }

    /** The coverage line reads each operation of {@link #COVERED}: a line
     *  with each at 1 and every shape, effect and target is covered, and one
     *  with an operation at 0 or a target short is not. */
    @Test
    void theCoverageLineReadsEachOperation() {
        String all = "coverage: 1 " + String.join(", 1 ", COVERED) + "; starts of 7 shapes of 7,"
                + " on 4 effects of 4, 20 pairs of a shape and an effect of 28, of 25 targets of 25";
        assertTrue(uncovered(all).isEmpty(), () -> "the line reads " + uncovered(all));
        String stops = all.replace("1 stops,", "0 stops,").replace("25 targets", "24 targets");
        assertTrue(uncovered(stops).equals(List.of("stops", "of N targets of N")),
                () -> "the line reads " + uncovered(stops));
    }

    /** The defaults of the rig's usage and of tools.md 17.1 against the
     *  rig's constants, and the run's flags in tools.md, LINKER.md and
     *  the workflow's generated job. */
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

    /** The built tunes packed as DTX4, DTX5 and DTX6 on the plain core: the
     *  column map of a DTX5 and a DTX6 payload comes after D (DTX SPEC.md
     *  2.6, 2.7), and init reads each. */
    @Test
    void theRigPlaysTheBuiltTunesOfEachVariant() throws Exception {
        theRigRuns();
        List<String> argv = new ArrayList<>(List.of("-onlytunes", FRAMES));
        argv.addAll(TUNES);
        for (String variant : List.of("-dtx4", "-dtx5", "-dtx6")) {
            String said = rigWith(argv, variant);
            assertTrue(said.startsWith("0\n")
                            && said.contains("2 tunes play as the specification reads"),
                    () -> RIG + " does not play the built tunes under " + variant + ":\n"
                            + said);
        }
    }

    /** Four of the thirty-two twins with callbacks (BINARIES.md 2.11): the
     *  plain core's, the lookup's, the lookup and the deferred start's, and
     *  that with the row read through an absolute address, whose padding is
     *  the largest. A run inits each subtune of its SNDH cores with and
     *  without callbacks and plays the built tunes. The fast tests read the
     *  table and the size of every twin. */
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

    /** The conformance kit's tunes at 50 Hz in one SNDH file, each subtune
     *  switched to each as the program stub does, at frames of its play
     *  and where a deferred start's hook is in a handler: the subtune after
     *  each switch plays as it plays alone, on the plain core and on the
     *  core that -perf, -lean and -abs select together. The rig makes the
     *  check where -only names it. */
    @TestFactory
    Stream<DynamicTest> theRigSwitchesTheSubtunesOfTheKit() throws IOException {
        String plays = "the subtune after each plays its first 24 frames as it plays alone";
        return played(List.of(List.of(), List.of("-perf", "-lean", "-abs")), "the plain core",
                core -> {
                    List<String> argv = new ArrayList<>(core);
                    argv.add("-onlyswitches");
                    return argv;
                }, (argv, said) -> assertTrue(said.startsWith("0\n")
                        && said.contains("switches: the kit's 27 tunes at 50 Hz")
                        && said.contains("with a deferred start's hook in place: " + plays),
                        () -> RIG + " " + String.join(" ", argv)
                                + " does not switch the kit's subtunes:\n" + said));
    }

    /** The kit's tunes loaded one after another for one host player
     *  (BINARIES.md 7), each at another address, on the cores of the ticks'
     *  switches: the chip writes of each tune's frames and ticks are those
     *  of its SNDH file. Four tunes then have a buffered player each, since
     *  the link for the whole kit keeps nearly every block, and the link
     *  for one of these leaves blocks out (doc/LINKER.md). */
    @TestFactory
    Stream<DynamicTest> oneHostPlayerPlaysEachTuneAHostLoads() {
        List<List<String>> sets = new ArrayList<>(List.of(List.of(),
                List.of("-abs", "-carried"), List.of("-buffered"),
                List.of("-buffered", "-abs"), List.of("-callbacks", "-lazy", "-lean"),
                List.of("-raster")));
        for (String tune : List.of("cuts", "mapped", "sync-copies", "sync-start-copies")) {
            sets.add(List.of("-buffered", "doc/conformance/tunes/" + tune + ".ymxr"));
        }
        List<CompletableFuture<String>> runs = started(LOADED, sets);
        return IntStream.range(0, sets.size()).mapToObj(i -> DynamicTest.dynamicTest(
                sets.get(i).isEmpty() ? "the default" : String.join(" ", sets.get(i)), () -> {
                    theRigRuns();
                    String said = runs.get(i).join();
                    assertTrue(said.startsWith("0\n") && said.contains("each plays its first"
                            + " 24 frames as in its SNDH file on the full core"), said);
                    assertEquals(sets.get(i).contains("-abs"),
                            said.contains(" 0 of them copied near the ticks"), said);
                    assertEquals(sets.get(i).isEmpty(),
                            said.contains(", in the host tune")
                                    && said.contains("once the workspace of"), said);
                }));
    }

    /** The kit's tunes with a resident bank (issue 543) below and above
     *  one host player: the source tables two tunes use, and with -all
     *  every table. The chip writes are those of each SNDH file. */
    @TestFactory
    Stream<DynamicTest> eachTunePlaysFromAResidentBank() {
        List<List<String>> sets = List.of(List.of("-frames8"),
                List.of("-frames8", "-all"), List.of("-frames8", "-all", "-abs"),
                List.of("-frames8", "-all", "-buffered"),
                List.of("-frames8", "-all", "-callbacks", "-lazy", "-lean"));
        List<CompletableFuture<String>> runs = started(BANK, sets);
        return IntStream.range(0, sets.size()).mapToObj(i -> DynamicTest.dynamicTest(
                String.join(" ", sets.get(i)), () -> {
                    theRigRuns();
                    String said = runs.get(i).join();
                    assertTrue(said.startsWith("0\n")
                            && said.contains("as in the SNDH file on the full core"), said);
                    assertEquals(sets.get(i).contains("-abs"), said.contains(" 0 in the room"),
                            said);
                }));
    }

    /** The kit's tunes at 50 Hz and six tunes past the reach, each set in
     *  an SNDH file with a front (BINARIES.md 3.5), on the cores of the
     *  ticks' switches: each subtune plays as it plays alone. The room of
     *  the second set is the room performance.md reads. */
    @TestFactory
    Stream<DynamicTest> eachSubtuneBehindAFrontPlaysAsAlone() throws IOException {
        List<List<String>> sets = List.of(List.of(), List.of("-buffered"),
                List.of("-callbacks", "-raster"), List.of("-abs"));
        String doc = Files.readString(Path.of("doc", "performance.md"));
        List<CompletableFuture<String>> runs = started(FRONT, sets);
        return IntStream.range(0, sets.size()).mapToObj(i -> DynamicTest.dynamicTest(
                sets.get(i).isEmpty() ? "the default" : String.join(" ", sets.get(i)), () -> {
                    theRigRuns();
                    String said = runs.get(i).join();
                    assertTrue(said.startsWith("0\n") && said.contains(": 27 tunes, 1 reader,"
                            + " no room") && said.contains("each subtune plays its first 24"
                            + " frames as alone on the full core"), said);
                    Matcher room = Pattern.compile("6 tunes, 1 reader, (\\d+) copied into a"
                            + " room of (\\d+) bytes").matcher(said);
                    assertEquals(!sets.get(i).contains("-abs"), room.find(), said);
                    if (room.find(0)) {
                        String copied = List.of("None", "One", "Two", "Three", "Four", "Five")
                                .get(Integer.parseInt(room.group(1)));
                        assertTrue(doc.replaceAll("\\s+", " ").contains(copied + " of them are"
                                + " copied into a room of " + String.format("%,d",
                                Integer.parseInt(room.group(2))) + " bytes"), said);
                    }
                }));
    }

    /** The cycles of the claim list, counted with DTX's cycle counter over
     *  seven tunes of the kit bound with {@code -lazy -restore2}, on the
     *  plain player and on that player with the lookup in, against the
     *  figures performance.md reads. The rig makes the check where -only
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

    /** Exported programs of several subtunes, run whole on the emulated
     *  68000 with the calls of TOS they make: the row limit over a change of
     *  subtune, the names of the list, the digit of a number typed, and the
     *  release of a key down at the start; the bar column of a program of
     *  -perf on a table of each variant; and the screens of the details
     *  against a model of their text. The rig makes the check where -only
     *  names it. */
    @Test
    void theRigRunsTheProgramsOfSeveralSubtunes() throws Exception {
        theRigRuns();
        String said = rigWith(List.of("-onlyprogram"));
        assertTrue(said.startsWith("0\n")
                        && said.contains("the program: 25 row limits over a change of subtune,"
                                + " 16 names in the list")
                        && said.contains("a digit kept where a subtune ends;"
                                + " 20 keys down at the start and released")
                        && said.contains("the bar column of 8 programs on DTX3 to DTX6 tables")
                        && said.contains("574 screens of the details of sets of 1 to 99"
                                + " subtunes"),
                () -> RIG + " -onlyprogram does not run the programs:\n" + said);
    }

    /** The conformance kit's tunes, capped: the player's frames against
     *  the reader's entries, and the tune of another version rejected by
     *  the binder and the reader. */
    @Test
    void theRigPlaysTheKitAgainstTheReader() throws Exception {
        theRigRuns();
        String said = rigWith(List.of("-kit", FRAMES));
        assertTrue(said.startsWith("0\n")
                        && said.contains("tunes play as the specification reads")
                        && said.contains("the binder and the reader reject it"),
                () -> RIG + " -kit does not play the kit:\n" + said);
    }

    /** The rig's tune of switches that play performs before their tick, in
     *  a frame whose row writes the same timer, at the two values of G the
     *  tools write for a tune with effects: each later tick of the timer
     *  comes at the same time on both players, and each run goes on to its
     *  last frame. The rig's near_switches builds the tune, and buffered.md
     *  has the rule. */
    @TestFactory
    Stream<DynamicTest> theRigPerformsTheSwitchesOfAPlayCall() {
        return played(List.of(List.of("-near102"), List.of("-near506")), "", near -> {
            List<String> argv = new ArrayList<>(List.of("-ticked", "-map", "-defer"));
            argv.addAll(near);
            argv.addAll(List.of("-frames120", "-j1",
                    "deferred-switches-just-past-a-call-whose-row-writes-the-timer"));
            return argv;
        }, (argv, said) -> {
            theDtxRigIsThere();
            assertTrue(said.startsWith("0\n")
                            && said.contains(": 1 tunes, 0 left out")
                            && Pattern.compile("[1-9][0-9]* switches with the writes at play")
                                    .matcher(said).find()
                            && said.contains(" 0 runs ended there"),
                    () -> RIG + " " + String.join(" ", argv)
                            + " does not perform the switches:\n" + said);
        });
    }

    /** The rig's three tunes of a play call that comes at the tick of a
     *  switch, its late_calls: in the first the rows after the switch read
     *  the timer that tick started; in the second the call comes after a
     *  tick the model has after the row, and the run ends there
     *  (buffered.md); in the third the row starts that timer again. The
     *  first and the third run go on to their last frame. */
    @TestFactory
    Stream<DynamicTest> theRigFollowsTheTimersOfALateCall() {
        return played(List.of(
                List.of("a-count-after-a-deferred-start-that-resets-the-timer-at-a-late-call"),
                List.of("a-count-past-a-tick-that-comes-before-a-late-call"),
                List.of("a-start-past-a-tick-that-comes-before-a-late-call")), "", tune -> {
            List<String> argv = new ArrayList<>(List.of("-ticked", "-map", "-defer",
                    "-neara102", "-frames120", "-j1"));
            argv.addAll(tune);
            return argv;
        }, (argv, said) -> {
            theDtxRigIsThere();
            int ended = argv.getLast().contains("a-count-past") ? 1 : 0;
            assertTrue(said.startsWith("0\n")
                            && said.contains(": 1 tunes, 0 left out")
                            && Pattern.compile("[1-9][0-9]* of them latched").matcher(said).find()
                            && said.contains(" " + ended + " runs ended there"),
                    () -> RIG + " " + String.join(" ", argv)
                            + " does not follow the timers:\n" + said);
        });
    }

    /** The rig's tunes of a row that drops a pending deferred start
     *  (ym/ticked/dropped-starts.json), with the ticks fired: the buffered
     *  player performs every later deferred start as the player without the
     *  ring does, the one after the halt of a source among them. */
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

    /** The kit's two tunes with cuts on the buffered player ymxr-sndh links
     *  for each, with the ticks fired: every frame and every tick writes as
     *  on the player without the ring. A source under a cut runs the
     *  counted handler. The link of these tunes keeps the counted kind and
     *  leaves out the start of several columns, so the test requires that
     *  block in the list of blocks left out (doc/LINKER.md, Cuts). */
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

    /** Six tunes of the kit on the buffered player ymxr-sndh links for
     *  each, through init, a stop, a switch to another subtune and back,
     *  and with the fill the restores of a claim list, against the whole
     *  core of the same switches: the same writes, and no use of a block
     *  left out. An init, a stop or a restore that uses the installer of an
     *  effect without a deferred start reads or writes the code the link
     *  keeps after it, and fails here (doc/tools.md 17.1). Five of the six
     *  leave out an installer beside one kept, and two stop with a deferred
     *  start pending. */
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
                            && Pattern.compile(" [2-9] stops with a hook in place, [1-9][0-9]*"
                                    + " restores$", Pattern.MULTILINE).matcher(said).find(),
                    () -> RIG + " " + String.join(" ", argv)
                            + " does not stop or switch as on the whole core:\n" + said);
        });
    }

    /** The tune a counted run reads: 182 frames, so the whole tune plays in
     *  seconds, and a source on Timer D, so the bound image has the table of
     *  a source beside the tune's. performance.md has its row. */
    private static final String COUNTED = "ym/test/Turrican 2 - world completed 1.ym";

    /** The DTX checkout whose rig the counted modes run on: its cycle
     *  counter, and the packager its classes build. */
    private static Path dtxRepo() {
        String named = System.getenv("DTX_REPO");
        return Path.of(named == null || named.isEmpty() ? "../DTX" : named);
    }

    /** Skip the test where that checkout has no rig. */
    private static void theDtxRigIsThere() {
        Path rig = dtxRepo().resolve("68k/test/emu/test_dtx.py");
        Assumptions.assumeTrue(Files.isRegularFile(rig),
                "no DTX rig at " + rig + ": DTX_REPO names the checkout");
    }

    /**
     * The rig's {@code -refill} over one tune, whole: the play call, DTX's
     * advance and the parts of a refill counted, and the tune's row of
     * performance.md read against the count. A run that reads the image of
     * the binder wrong fails here in seconds.
     */
    @Test
    void theRigCountsAWholeTuneAgainstTheDocument() throws Exception {
        theRigRuns();
        theDtxRigIsThere();
        Path packager = dtxRepo().resolve("target/classes/org/dtx/Packager.class");
        Assumptions.assumeTrue(Files.isRegularFile(packager),
                "DTX's classes are not built at " + packager);
        String said = rigWith(List.of("-refill", COUNTED));
        assertTrue(said.startsWith("0\n")
                        && said.contains("1 tunes play as the specification reads")
                        && said.contains("cycles outside the decoder"),
                () -> RIG + " -refill does not count " + COUNTED + ":\n" + said);
    }

    /** A tool the environment names, or the plain name. */
    private static String named(String variable, String plain) {
        String said = System.getenv(variable);
        return said == null || said.isEmpty() ? plain : said;
    }
}
