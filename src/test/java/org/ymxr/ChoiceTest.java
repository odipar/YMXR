package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IntSummaryStatistics;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.ymxs.Text;
import org.ymxs.YMXS.Multi;
import org.ymxs.YMXS.Tune;
import org.ymxs.tool.Tool;
import org.ymxs.ym.Dump;
import org.ymxs.ym.Read;

/** Checks doc/choice.md, which has the sizes behind the questions of
 *  README.md, and the column Measured of the table there. The sizes are those
 *  of the tools for the eleven dumps of ym/test and for hydrophobic.ymxs. That
 *  tune is in the checkout of YMXS, and a test that needs it is skipped
 *  without the checkout. */
class ChoiceTest {

    private static final Path DOC = Path.of("doc/choice.md");
    private static final Path README = Path.of("README.md");
    private static final Path PERFORMANCE = Path.of("doc/performance.md");
    private static final Path KIT = Path.of("doc/conformance/tunes");
    private static final List<String> FLAGS = List.of("none", "`-k2`", "`-m64`", "`-dtx5 -k1`");

    /** The sizes for some flags: the SNDH file of each tune, that of all
     *  tunes, the host player with its workspace, the player alone, and each
     *  host tune. */
    private record Sizes(int[] files, int set, int host, int player, int[] tunes) {

        /** The cells of the table. */
        List<String> cells() {
            int all = IntStream.of(tunes).sum();
            return Stream.of(IntStream.of(files).sum(), set,
                    host + IntStream.of(tunes).max().orElseThrow(), host + all, player + all)
                    .map(ChoiceTest::grouped).toList();
        }
    }

    private static String grouped(int value) {
        return String.format(Locale.ROOT, "%,d", value);
    }

    /** The text without line breaks. */
    private static String text(Path file) throws IOException {
        return Files.readString(file).replaceAll("\\s+", " ");
    }

    private static void has(Path file, String said) throws IOException {
        assertTrue(text(file).contains(said), file + ": " + said);
    }

    /** A tune of YMXS, from the checkout in YMXS_REPO, or ../YMXS by
     *  default. */
    private static Path ymxs(String name) {
        String named = System.getenv("YMXS_REPO");
        Path tune = Path.of(named == null || named.isEmpty() ? "../YMXS" : named)
                .resolve("doc/tunes").resolve(name);
        Assumptions.assumeTrue(Files.isRegularFile(tune),
                "no " + tune + ": YMXS_REPO names a checkout of YMXS");
        return tune;
    }

    /** The twelve tunes, with Hydrophobic Sealant as the last one. */
    private static List<Tune> tunes() throws Exception {
        List<Tune> tunes = new ArrayList<>();
        try (Stream<Path> all = Files.list(Path.of("ym/test"))) {
            for (Path dump : all.filter(p -> p.toString().endsWith(".ym")).sorted().toList()) {
                // the second argument is the writer, which is a tag of the file
                tunes.add(Read.of(Dump.read(Files.readAllBytes(dump)), "ym-to-ymxs"));
            }
        }
        assertEquals(11, tunes.size(), "the dumps of ym/test");
        tunes.addAll(Text.read(Files.readString(ymxs("hydrophobic.ymxs"))).tunes());
        return tunes;
    }

    private static Tool tool(List<String> flags) {
        return Tool.of("ymxs-to-sndh", new ArrayList<>(flags), Ymxs.PACKING);
    }

    private static byte[] sndh(List<Tune> tunes, List<String> flags, boolean program) {
        return YmxsToSndh.sndh(tool(flags), new Multi(tunes), flags, new Report(false), program);
    }

    private static byte[] packed(Tune tune, List<String> flags) {
        Tool tool = tool(flags);
        return Ymxs.tuneFiles("ymxs-to-ymxr", tool, new Multi(List.of(tune)),
                Ymxs.Packing.of(tool, flags), new Report(false)).get(0);
    }

    /** The options of a host player or an SNDH file without flags. */
    private static Sndh.Options options(boolean buffered) {
        return new Sndh.Options("", null, null, false, false, Sndh.Ticks.CHOSEN,
                Sndh.Asked.CHOSEN, true, null, Claims.Fill.NONE, false, buffered);
    }

    private static int[] host(List<byte[]> files, @Nullable Bank bank) {
        return files.stream().mapToInt(file -> Host.tune(file, Claims.Fill.NONE, bank).length)
                .toArray();
    }

    private static Sizes sizes(List<Tune> tunes, List<String> flags) {
        List<byte[]> files = tunes.parallelStream().map(tune -> packed(tune, flags)).toList();
        Host.Player player = Host.player(files, options(false));
        return new Sizes(tunes.parallelStream()
                .mapToInt(tune -> sndh(List.of(tune), flags, false).length).toArray(),
                sndh(tunes, flags, false).length, player.file().length + player.workspace(),
                player.file().length, host(files, null));
    }

    /** The size of the program that ymxs-to-prg writes for these tunes. */
    private static int program(List<Tune> tunes) {
        List<String> flags = List.of();
        byte[] sndh = sndh(tunes, flags, true);
        byte[] program = Prg.filled(Prg.of(null, sndh, 0, Ymxs.asked(tool(flags), flags), false,
                false), sndh, Prg.fill(tool(flags), flags));
        return Details.under(program, sndh, tunes.stream().map(tune -> new Details.Credits(
                tune.metadata().author(), tune.metadata().composer(),
                tune.metadata().writer())).toList(),
                tunes.stream().map(tune -> tune.metadata().comments()).toList()).length;
    }

    private static <T> T at(Map<String, T> values, String name) {
        return Objects.requireNonNull(values.get(name), name);
    }

    /** By how many per cent a value is above another one. */
    private static long more(double value, double than) {
        return Math.round(100 * (value - than) / than);
    }

    /** The mean play call of the eleven dumps with these flags. */
    private static double call(String flags) throws IOException {
        return Figures.value(Files.readString(PERFORMANCE), "flags of `ymxs-to-ymxr`", flags, 2);
    }

    @Test
    void theSizesAreThoseOfTheTools() throws Exception {
        List<Tune> tunes = tunes();
        String doc = Files.readString(DOC);
        Map<String, Sizes> sizes = new TreeMap<>();
        for (String said : FLAGS) {
            Sizes one = sizes(tunes, said.equals("none") ? List.of()
                    : Arrays.asList(said.replace("`", "").split(" ")));
            sizes.put(said, one);
            assertEquals(one.cells(), Figures.row(doc, "Flags", said), said);
        }
        assertEquals(FLAGS, List.copyOf(Figures.rows(doc, "Flags").keySet()));

        // the sentences on one tune with its player
        int[] none = at(sizes, "none").files();
        int[] short64 = at(sizes, "`-m64`").files();
        int last = tunes.size() - 1;
        int[] change = IntStream.range(0, last).map(i -> short64[i] - none[i]).sorted().toArray();
        has(DOC, "*Hydrophobic Sealant* is then " + grouped(short64[last])
                + " bytes in place of " + grouped(none[last]) + ".");
        assertEquals(7, IntStream.of(change).filter(bytes -> bytes == 0).count());
        has(DOC, "Seven of the dumps keep their size, because their rings have 64 bytes already."
                + " Two are " + -change[0] + " and " + -change[1] + " bytes smaller, and two are "
                + change[9] + " and " + change[10] + " bytes larger.");
        int[] dtx5Files = at(sizes, "`-dtx5 -k1`").files();
        assertEquals(9, IntStream.rangeClosed(0, last).filter(i -> dtx5Files[i] < none[i])
                .count());
        has(DOC, "An SNDH file of one tune is smaller for nine of the twelve tunes. *Hydrophobic"
                + " Sealant* is then " + grouped(dtx5Files[last]) + " bytes.");
        has(DOC, "The mean play call of the dumps is " + more(call("`-dtx5 -k1`"), call("`-pairs`"))
                + "% longer than without flags, and with `-m64` "
                + more(call("`-m64`"), call("`-pairs`")) + "% longer");

        // the same figures in other documents
        int files = IntStream.of(none).sum();
        int dtx5Sum = IntStream.of(dtx5Files).sum();
        has(Path.of("doc/dtx7.md"), "twelve SNDH files of one tune each are " + grouped(files)
                + " bytes, and " + grouped(dtx5Sum) + " with `-dtx5 -k1`");
        has(Path.of("doc/tools.md"), "twelve SNDH files are then "
                + more(IntStream.of(short64).sum(), dtx5Sum) + "% larger than with `-dtx5 -k1`"
                + " ([sizes](choice.md#the-flags)), and the mean play call is "
                + -more(call("`-m64`"), call("`-dtx5 -k1`")) + "% shorter");

        // the table of the README
        String readme = Files.readString(README);
        List<String> dtx5 = at(sizes, "`-dtx5 -k1`").cells();
        List<String> dtx7 = at(sizes, "none").cells();
        Map<String, String> measured = Map.of(
                "A, one tune", "*Hydrophobic Sealant*: "
                        + grouped(program(tunes.subList(last, last + 1))) + " bytes",
                "A, a set", "Twelve tunes: " + grouped(program(tunes)) + " bytes",
                "B", "Twelve tunes: " + dtx7.get(1) + " bytes",
                "C", "The twelve tunes in memory: " + dtx7.get(1) + " bytes",
                "D", "One of the twelve tunes in memory: " + dtx7.get(2) + " bytes",
                "F", "The longest call is 8% to 32% shorter. One file of the twelve tunes is "
                        + more(at(sizes, "`-k2`").set(), at(sizes, "none").set()) + "% larger",
                "I", "*Hydrophobic Sealant* as an SNDH file: " + grouped(short64[last])
                        + " bytes, and " + grouped(none[last]) + " without the flag",
                "J", "One of the twelve tunes in memory: " + dtx5.get(2)
                        + " bytes. The mean call is " + more(call("`-dtx5 -k1`"), call("none"))
                        + "% longer");
        measured.forEach((end, said) ->
                assertEquals(said, Figures.row(readme, "End", end).get(1), "README.md, " + end));
        has(PERFORMANCE, "In DTX7 the longest call of each of the eleven tunes is then 8% to 32%"
                + " shorter.");
    }

    /** What -buffered adds to an SNDH file, for each tune of the kit. */
    @Test
    void aRingAddsTheseBytes() throws IOException {
        Map<String, IntSummaryStatistics> added = new TreeMap<>();
        List<Path> kit;
        try (Stream<Path> all = Files.list(KIT)) {
            kit = all.filter(p -> p.toString().endsWith(".ymxr")
                    && !p.endsWith("wrong-version.ymxr")).sorted().toList();
        }
        for (Path one : kit) {
            byte[] file = Files.readAllBytes(one);
            TuneFile tune = TuneFile.read(file);
            boolean defers = Sndh.defers(tune);
            String features = Sndh.maps(tune) ? defers ? "both"
                    : (tune.effects() & Columns.PITCHES) != 0 ? "pitch sources"
                    : "mappings, cuts or copies from frame"
                    : defers ? "deferred starts"
                    : (tune.effects() & 15) == 0 ? "no effects" : "effects without these";
            added.computeIfAbsent(features, any -> new IntSummaryStatistics())
                    .accept(Sndh.of(List.of(file), options(true)).length
                            - Sndh.of(List.of(file), options(false)).length);
        }
        String doc = Files.readString(DOC);
        assertEquals(6, added.size());
        // buffered.md and performance.md have these figures in thousands
        IntSummaryStatistics few = at(added, "effects without these");
        String small = Math.round(few.getMin() / 1000.0) + " to "
                + Math.round(few.getMax() / 1000.0) + " KB ";
        String none = "A tune without effects needs "
                + Math.round(at(added, "no effects").getMax() / 1000.0) + " KB more";
        String large = Math.round(Math.min(at(added, "mappings, cuts or copies from frame").getMin(),
                at(added, "pitch sources").getMin()) / 1000.0) + " to "
                + Math.round(Math.max(at(added, "mappings, cuts or copies from frame").getMax(),
                at(added, "pitch sources").getMax()) / 1000.0) + " KB with mappings, cuts,"
                + " copies from frame or pitch sources. A tune with deferred starts needs ";
        long least = Math.round(at(added, "deferred starts").getMin() / 1000.0);
        assertEquals(least, Math.round(at(added, "both").getMax() / 1000.0));
        large += least + " KB more";
        has(Path.of("doc/buffered.md"), none);
        has(PERFORMANCE, none);
        has(Path.of("doc/buffered.md"), small + "larger, or " + large);
        has(PERFORMANCE, small + "more memory, or " + large);
        added.forEach((features, bytes) -> assertEquals(List.of(grouped(bytes.getMin())
                + (bytes.getMax() > bytes.getMin() ? " to " + grouped(bytes.getMax()) : "")),
                Figures.row(doc, "Features of the tune", features), features));
    }

    /** The three tunes of the bank: digidrum.json with a sample of 6,000
     *  bytes, and with three titles. */
    @Test
    void theBankHasTheSampleOnce() throws Exception {
        List<Tune> tunes = new ArrayList<>();
        ObjectMapper json = new ObjectMapper();
        for (String title : List.of("Level a", "Level b", "Level c")) {
            JsonNode multi = json.readTree(Files.readAllBytes(ymxs("digidrum.json")));
            ObjectNode tune = (ObjectNode) multi.get("tunes").get(0);
            tune.put("title", title);
            ArrayNode values = (ArrayNode) tune.get("sources").get(1).get("values");
            int length = values.size();
            for (int i = length; i < 6000; i++) {
                values.add(values.get(i % length));
            }
            tunes.addAll(Text.read(multi.toString()).tunes());
        }
        List<byte[]> files = tunes.stream().map(tune -> packed(tune, List.of())).toList();
        byte[] bank = Bank.of(files, Bank.LEAST).file();
        String doc = Files.readString(DOC);
        String file = grouped(sndh(tunes, List.of(), false).length);
        assertEquals(List.of(file, "-", file), Figures.row(doc, "Output", "One SNDH file"));
        int[] one = new int[2];
        List<String> disk = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            Bank used = i == 0 ? null : Bank.read(bank);
            Host.Player player = Host.player(files, options(false), used);
            int[] host = host(files, used);
            int shared = i == 0 ? 0 : bank.length;
            int memory = player.file().length + player.workspace() + shared;
            one[i] = memory + IntStream.of(host).max().orElseThrow();
            disk.add(grouped(player.file().length + IntStream.of(host).sum() + shared));
            assertEquals(List.of(grouped(memory + IntStream.of(host).sum()), grouped(one[i]),
                    disk.get(i)), Figures.row(doc, "Output",
                    i == 0 ? "Host player and host tunes" : "The same with a bank"));
        }
        has(DOC, "The memory for one tune then grows by " + (one[1] - one[0]) + " bytes.");
        assertEquals("Three tunes with the same sample of 6,000 bytes: " + disk.get(1)
                + " bytes on disk, and " + disk.get(0) + " as in D",
                Figures.row(Files.readString(README), "End", "E").get(1));
    }
}
