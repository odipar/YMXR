package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IntSummaryStatistics;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

/** Checks doc/sizes.md: the size of the linked core for the dumps of ym/test
 *  and for the corpus, the pieces of the timer code of each effect and of the
 *  block for the effects, and the core with the patch in 68k/test/sizes. That
 *  patch adds a second copy of steps 3 to 5 of SPEC.md 4.4. The test applies
 *  it to a copy of 68k and makes the table of the pieces as in the build. The
 *  mode -onlysizes of the rig checks the cycles in the document. */
class SizesTest {

    private static final Path DOC = Path.of("doc/sizes.md");
    private static final Path PATCH = Path.of("68k/test/sizes/two-copies.patch");
    private static final Path DUMPS = Path.of("ym/test");
    private static final Path RMAC = Rmac.path();
    private static final String EFFECTS = "effects";

    /** The pieces of the timer code of an effect, with the names for effect
     *  0. */
    private static final List<String> TIMER =
            List.of("effectN_6", "effectN_7", "effectN_8", "effectN_9");
    /** The pieces that restore the counts of Timers D and C, which are those
     *  of effects 1 and 3. */
    private static final List<String> COUNTS = List.of("effect1_7", "effect3_7", "effect1_10");

    /** The plain core with the patch: its bytes and its table of pieces. */
    private record Cut(byte[] core, Pieces table) {
    }

    private static @Nullable Cut patched;

    /** The plain core with its table, assembled from a copy of 68k with the
     *  patch. It is made once in a run. */
    private static synchronized Cut patched() throws IOException, InterruptedException {
        Cut done = patched;
        if (done != null) {
            return done;
        }
        // The path must be short, because rmac fails if the path of an
        // include is longer than about 130 characters. The copy is removed
        // after the core and its table have been read, and kept if the patch
        // or the assembler fails.
        Path work = Files.createTempDirectory(Path.of("/tmp"), "ymxr");
        Path sources = work.resolve("68k");
        try (Stream<Path> all = Files.walk(Path.of("68k"))) {
            for (Path from : all.filter(p -> !p.startsWith(Path.of("68k", "test"))).toList()) {
                Path to = work.resolve(from.toString());
                if (Files.isDirectory(from)) {
                    Files.createDirectories(to);
                } else {
                    Files.copy(from, to);
                }
            }
        }
        Process run = new ProcessBuilder("patch", "-s", "-p1", "-d", work.toString(), "-i",
                PATCH.toAbsolutePath().toString()).redirectErrorStream(true).start();
        String said = new String(run.getInputStream().readAllBytes());
        assertEquals(0, run.waitFor(), PATCH + " does not apply: " + said);
        Cut made = new Cut(Binaries.assemble(RMAC, sources, Binaries.CORE),
                Pieces.cut(RMAC, sources, Binaries.CORE));
        try (Stream<Path> tree = Files.walk(work)) {
            for (Path one : tree.sorted(Comparator.reverseOrder()).toList()) {
                Files.delete(one);
            }
        }
        patched = made;
        return made;
    }

    private static String grouped(long value) {
        return String.format(Locale.ROOT, "%,d", value);
    }

    /** The size of the core that is linked for the tune. */
    private static int linked(byte[] core, Pieces table, TuneFile tune) {
        return Link.link(core, table, Link.blocks(List.of(tune))).length;
    }

    private static int today(TuneFile tune) {
        return linked(Binaries.core(), Pieces.carried(Binaries.CORE), tune);
    }

    private static TuneFile converted(Path dump) throws IOException {
        return TuneFile.read(YmToYmxr.convert(Files.readAllBytes(dump), List.of("-silent"),
                new Report(false)).written().file());
    }

    private static List<Path> dumps() throws IOException {
        try (Stream<Path> all = Files.list(DUMPS)) {
            return all.filter(p -> p.toString().endsWith(".ym")).sorted().toList();
        }
    }

    /** The blocks of the plain core that a link keeps for the tune, in the
     *  order of Link.blocks and in the form of the table in LINKER.md. */
    private static String kept(TuneFile tune) {
        Set<String> has = new LinkedHashSet<>();
        for (Pieces.Piece piece : Pieces.carried(Binaries.CORE).pieces()) {
            has.add(piece.block());
        }
        List<String> kept = new ArrayList<>(Link.blocks(List.of(tune)));
        kept.retainAll(has);
        return kept.isEmpty() ? "none" : String.join(", ", kept);
    }

    /** The table of the eleven dumps: the blocks, the size of the linked
     *  core, and its size with the second copy of steps 3 to 5. */
    @Test
    void theDocumentReadsTheDumps() throws Exception {
        String doc = Files.readString(DOC);
        Cut copy = patched();
        List<Path> dumps = dumps();
        assertEquals(11, dumps.size());
        List<String> missing = new ArrayList<>();
        for (Path dump : dumps) {
            TuneFile tune = converted(dump);
            String name = dump.getFileName().toString();
            String row = "| " + name.substring(0, name.length() - 3) + " | " + kept(tune) + " | "
                    + grouped(today(tune)) + " | "
                    + grouped(linked(copy.core(), copy.table(), tune)) + " |";
            if (!doc.contains("\n" + row + "\n")) {
                missing.add(row);
            }
        }
        assertTrue(missing.isEmpty(), "sizes.md has no rows\n" + String.join("\n", missing));
    }

    /** The pieces of the timer code of an effect and of the block for the
     *  effects, each in a row with its size, which is the same for each
     *  effect, except for those in COUNTS. Also the smallest size of each core, and the sizes for the
     *  places that would become a few cycles slower. */
    @Test
    void theDocumentReadsThePieces() throws Exception {
        String doc = Files.readString(DOC);
        Pieces plain = Pieces.carried(Binaries.CORE);
        Map<String, Integer> pieces = new TreeMap<>();
        Map<String, Integer> blocks = new TreeMap<>();
        for (Pieces.Piece piece : plain.pieces()) {
            pieces.put(piece.name(), piece.size());
            blocks.merge(piece.block(), piece.size(), Integer::sum);
        }
        List<String> listed = new ArrayList<>();
        for (String name : pieces.keySet()) {
            if (name.startsWith(EFFECTS + "_") || COUNTS.contains(name)
                    || TIMER.contains(name.replace("effect0", "effectN"))) {
                listed.add(name);
            }
        }
        listed.sort(Comparator.comparingInt(name -> Integer.parseInt(name.replaceAll(".*_", ""))));
        int each = 0;
        for (String name : listed) {
            if (name.startsWith("effect0_")) {
                for (int e = 1; e < 4; e++) {
                    String same = name.replace("effect0", "effect" + e);
                    if (!COUNTS.contains(same)) {
                        assertEquals(size(pieces, name), size(pieces, same),
                                name + " is another size in effect " + e);
                    }
                }
                each += size(pieces, name);
            }
            String row = " | `" + name.replace("effect0", "effectN") + "` | "
                    + grouped(size(pieces, name)) + " |\n";
            assertTrue(doc.contains(row), "sizes.md has no row ending" + row);
        }
        assertEquals(each, Figures.value(doc, "Plain core block", "Timer A or B", 0));
        each -= size(pieces, "effect0_7");
        assertEquals(each + size(pieces, "effect3_7"),
                Figures.value(doc, "Plain core block", "Timer C", 0));
        assertEquals(each + size(pieces, "effect1_7") + size(pieces, "effect1_10"),
                Figures.value(doc, "Plain core block", "Timer D", 0));
        assertEquals(size(blocks, EFFECTS), Figures.value(doc, "Plain core block", "Shared effects", 0));
        Cut copy = patched();
        int floor = floor(Binaries.core(), plain);
        int withCopy = floor(copy.core(), copy.table());
        assertEquals(floor, Figures.value(doc, "Floor", "Plain", 0));
        assertEquals(withCopy, Figures.value(doc, "Floor", "Plain with two copies", 0));
        // every player has the second copy, because no block can remove it
        assertEquals(copy.core().length - Binaries.core().length, withCopy - floor);
        assertEquals(withCopy - floor, Figures.value(doc, "Change", "One copy", 5));
        String[] names = {"Deferred", "Lookup", "Lookup and deferred"};
        boolean[][] switches = {{true, false}, {false, true}, {true, true}};
        for (int i = 0; i < names.length; i++) {
            Binaries.Binary binary = Binaries.binary(false, false, true, switches[i][0], switches[i][1]);
            assertEquals(floor(Binaries.carried(binary.name()), Pieces.carried(binary)),
                    Figures.value(doc, "Floor", names[i], 0));
        }
        int least = Integer.MAX_VALUE;
        int most = 0;
        for (int e = 0; e < 4; e++) {
            least = Math.min(least, size(blocks, "effect" + e));
            most = Math.max(most, size(blocks, "effect" + e));
        }
        assertEquals(grouped(least) + " to " + grouped(most),
                Figures.row(doc, "Plain core block", "Frame, handler and timer per effect").getFirst());
        IntSummaryStatistics rates = IntStream.range(0, 4).map(e -> size(blocks, "rate" + e))
                .summaryStatistics();
        assertEquals(rates.getMin() + " to " + rates.getMax(),
                Figures.row(doc, "Plain core block", "`rate0` to `rate3`, each").getFirst());
        for (int e = 0; e < 4; e++) {
            assertEquals(size(blocks, "general" + e),
                    Figures.value(doc, "Plain core block", "`general0` to `general3`, each", 0));
        }
        assertEquals(size(blocks, "several"), Figures.value(doc, "Plain core block", "`several`", 0));
    }

    private static int size(Map<String, Integer> sizes, String name) {
        Integer size = sizes.get(name);
        assertTrue(size != null, "no piece or block " + name);
        return size == null ? 0 : size;
    }

    /** The smallest size: that of the core that is linked for a tune without
     *  effects. */
    private static int floor(byte[] core, Pieces table) {
        return Link.link(core, table, Set.of("align")).length;
    }

    /** The block for lookups: its size in the two cores that have it, and in
     *  the core for cut.ymxr of the kit, which has cuts but no mappings,
     *  linked with and without the block. */
    @Test
    void aSongThatCutsAloneLeavesTheLookupOut() throws IOException {
        int[] bytes = new int[2];
        for (int i = 0; i < 2; i++) {
            for (Pieces.Piece piece : Pieces.carried(Binaries.binary(false, false, true,
                    i == 1, true)).pieces()) {
                if (piece.block().equals("lookup")) {
                    bytes[i] += piece.size();
                }
            }
        }
        Binaries.Binary binary = Binaries.binary(false, false, true, false, true);
        byte[] core = Binaries.carried(binary.name());
        Pieces table = Pieces.carried(binary);
        TuneFile cut = TuneFile.read(Files.readAllBytes(
                Path.of("doc/conformance/tunes/cut.ymxr")));
        Set<String> blocks = Link.blocks(List.of(cut));
        assertTrue(!blocks.contains("lookup"), "cut.ymxr keeps the lookup: " + blocks);
        Set<String> with = new LinkedHashSet<>(blocks);
        with.add("lookup");
        int without = Link.link(core, table, blocks).length;
        int kept = Link.link(core, table, with).length;
        assertEquals(bytes[0], kept - without);
        String doc = Files.readString(DOC);
        assertEquals(List.of(grouped(bytes[0]), grouped(bytes[1])),
                Figures.row(doc, "Linked bytes", "`lookup` block"));
        assertEquals(List.of(grouped(without), grouped(kept)), Figures.row(doc, "Tune", "`cut.ymxr`"));
    }

    /** The table for the corpus. The size in each row must be that of the
     *  core that is linked with the blocks of the row. The numbers of dumps
     *  are only checked if YM_CORPUS is set. */
    @Test
    void theDocumentReadsTheCorpus() throws Exception {
        String doc = Files.readString(DOC);
        String section = doc.substring(doc.indexOf("\n## The corpus\n"),
                doc.indexOf("\n## The floor\n"));
        Matcher row = Pattern.compile("^\\| ([a-z0-9, ]+) \\| ([\\d,]+) \\| ([\\d,]+) \\|$",
                Pattern.MULTILINE).matcher(section);
        Map<String, Integer> counts = new TreeMap<>();
        long dumps = 0;
        long bytes = 0;
        while (row.find()) {
            Set<String> blocks = new LinkedHashSet<>(Set.of("align"));
            if (!row.group(1).equals("none")) {
                blocks.addAll(List.of(row.group(1).split(", ")));
            }
            assertTrue(Link.BLOCKS.containsAll(blocks), "a block of " + row.group(1));
            assertEquals(Link.link(Binaries.core(), Pieces.carried(Binaries.CORE), blocks).length,
                    number(row.group(3)), "the bytes of " + row.group(1));
            int count = number(row.group(2));
            counts.put(row.group(1), count);
            dumps += count;
            bytes += (long) count * number(row.group(3));
        }
        assertTrue(counts.size() > 1, "sizes.md has no table of the corpus");
        int floor = floor(Binaries.core(), Pieces.carried(Binaries.CORE));
        var summary = Figures.row(doc, "Corpus", "Plain core");
        assertEquals(grouped(dumps), summary.get(0));
        assertEquals(grouped(bytes), summary.get(1));
        assertEquals(Math.round(100.0 * floor * dumps / bytes) + "%", summary.get(2));
        String said = "Of " + grouped(dumps) + " dumps, " + grouped(counts.getOrDefault("none", 0))
                + " needed only the floor of the plain core, " + grouped(floor) + " bytes.";
        assertTrue(doc.replaceAll("\\s+", " ").contains(said), said);
        long was = number(summary.get(3));
        assertEquals(Math.round(100.0 * (was - bytes) / was) + "%", summary.get(4));
        String folder = System.getenv("YM_CORPUS");
        if (folder != null && Files.isDirectory(Path.of(folder))) {
            assertEquals(counts, corpus(Path.of(folder)), "the dumps of each set of blocks");
        }
    }

    private static int number(String grouped) {
        return Integer.parseInt(grouped.replace(",", ""));
    }

    /** The number of dumps of the corpus in this directory, by the blocks of
     *  the plain core that they need. */
    private static Map<String, Integer> corpus(Path folder) throws IOException {
        List<Path> dumps;
        try (Stream<Path> all = Files.list(folder)) {
            // only files, because the corpus also has directories with a name
            // like that of a dump
            dumps = all.filter(p -> Files.isRegularFile(p)
                    && p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".ym"))
                    .sorted().toList();
        }
        List<String> kept = dumps.parallelStream().map(dump -> {
            try {
                TuneFile tune = converted(dump);
                assertEquals(0, tune.effects() & (Columns.DEFERS | Columns.MAPS | Columns.CUTS),
                        dump + " links from a core other than the plain one");
                return kept(tune);
            } catch (IOException wrong) {
                throw new IllegalStateException(wrong);
            }
        }).toList();
        Map<String, Integer> counts = new TreeMap<>();
        for (String one : kept) {
            counts.merge(one, 1, Integer::sum);
        }
        return counts;
    }
}
