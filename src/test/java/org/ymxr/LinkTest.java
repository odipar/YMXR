package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.dtx.Table;
import org.junit.jupiter.api.Test;
import org.ymxs.Chip;
import org.ymxs.YMXS.Cut;
import org.ymxr.Version12.OneConnection;
import org.ymxr.Version12.Recut;
import org.ymxs.YMXS.Register;
import org.ymxr.Version12.Row;
import org.ymxr.Version12.Single;
import org.ymxr.Version12.Start;
import org.ymxs.YMXS.Timer;
import org.ymxr.Version12.Timing;
import org.ymxr.Version12.Transformation;

/** Tests the linker (doc/LINKER.md): the tables of pieces from the build, the
 *  link, and the figures in the document. */
final class LinkTest {

    private static final Path KIT = Path.of("doc/conformance/tunes");
    private static final Path RMAC = Rmac.path();

    /** The cores with a table of pieces, which are all SNDH cores. */
    private static List<Binaries.Binary> cut() {
        List<Binaries.Binary> cut = new ArrayList<>();
        for (Binaries.Binary binary : Binaries.all()) {
            if (Pieces.cuts(binary)) {
                cut.add(binary);
            }
        }
        return cut;
    }

    /** The blocks with the code for the short loops. */
    private static Set<String> looped() {
        Set<String> out = new LinkedHashSet<>(Set.of("loop"));
        for (int i = 0; i < 4; i++) {
            out.add("loop" + i);
            for (String rows : Link.ROWS) {
                out.add(rows + i);
            }
        }
        return out;
    }

    @Test
    void theBuildCutsATableFromEachCore() {
        List<String> names = new ArrayList<>();
        for (Binaries.Binary binary : cut()) {
            names.add(binary.name());
        }
        List<String> all = new ArrayList<>();
        for (String callbacks : List.of("", "-cb")) {
            for (String map : List.of("", "-map")) {
                for (String defer : List.of("", "-defer")) {
                    for (String core : List.of("", "-perf", "-lean", "-perf-lean", "-abs",
                            "-perf-abs", "-lean-abs", "-perf-lean-abs")) {
                        all.add("YMXR_sndh" + core + defer + map + callbacks + ".bin");
                    }
                }
            }
        }
        // the thirty-two buffered cores, after the sixty-four others
        for (String callbacks : List.of("", "-cb")) {
            for (String map : List.of("", "-map")) {
                for (String defer : List.of("", "-defer")) {
                    for (String core : List.of("", "-perf", "-abs", "-perf-abs")) {
                        all.add("YMXR_sndh" + core + defer + map + callbacks + "-buf.bin");
                    }
                }
            }
        }
        assertEquals(all, names);
    }

    /** The text of a table must be the same after it is read and written. Its
     *  pieces must be in the order of the core without an overlap. Except for
     *  a gap, each must belong to a block that the linker knows and have at
     *  least one byte. Every field must be in the code after the descriptor,
     *  except for the offset of the first handler. */
    @Test
    void eachTableIsInTheCoresOrder() {
        for (Binaries.Binary binary : cut()) {
            byte[] core = Binaries.carried(binary.name());
            Pieces table = Pieces.carried(binary);
            assertEquals(table, Pieces.read(table.text()), binary.name());
            Set<String> gaps = new LinkedHashSet<>();
            for (Pieces.Align align : table.aligns()) {
                gaps.add(align.gap());
            }
            int after = Sndh.CORE_DESCRIPTOR;
            Set<String> blocks = new LinkedHashSet<>();
            for (Pieces.Piece piece : table.pieces()) {
                assertTrue(piece.from() >= after && piece.to() <= core.length
                        && (piece.to() > piece.from() || gaps.contains(piece.name())),
                        binary.name() + ": " + piece);
                assertTrue(Link.BLOCKS.contains(piece.block()), binary.name() + ": " + piece);
                blocks.add(piece.block());
                after = piece.to();
            }
            // A lean core does not have the piece that lowers the interrupt
            // level, nor, without callbacks, the loop that writes it into the
            // handlers of one row. A core without lookups does not have their
            // instances, and the gap before the second bank is only in a core
            // with deferred starts and lookups. The tests of a head are blocks
            // without code.
            Set<String> all = new LinkedHashSet<>(Link.BLOCKS);
            for (String test : Link.TESTS) {
                for (int i = 0; i < 4; i++) {
                    all.remove(test + i);
                }
            }
            if (binary.defines().contains("-dYMXR_NEST=0")
                    && !binary.defines().contains("-dYMXR_CALLBACKS=1")) {
                all.remove("one");
            }
            boolean map = binary.name().contains("-map");
            if (!map) {
                for (String kind : Link.LOOKUPS) {
                    all.remove(kind);
                    for (int i = 0; i < 4; i++) {
                        all.remove(kind + i);
                    }
                }
            }
            boolean defer = binary.name().contains("-defer");
            if (!map || !defer) {
                all.remove("align");
            }
            // A core with lookups has the piece for remaps and the one for
            // cuts in the frame code of each effect, the routines for cuts
            // and lookups, the code for pitch sources, and the register steps
            // for a tune with syncs and copy from frame. The piece for
            // deferred starts is in a core that has them. A core with both
            // also has the code for a register that a deferred start stops
            // copying. A core with deferred starts or with the ring does not
            // have the code for the short loops.
            boolean buffered = binary.name().contains("-buf");
            assertEquals(!defer && !buffered, Link.loops(table), binary.name());
            if (defer || buffered) {
                all.removeAll(looped());
            }
            // the model of the timers and the writers of a slot
            if (defer || !buffered) {
                all.removeAll(List.of("change", "wide", "recut"));
            }
            if (!map) {
                all.remove("recut");
                all.remove("cut");
                all.remove("lookup");
                all.remove("copysync");
                all.remove("buzzercopy");
                all.remove("claimcopysync");
                all.remove("pitch");
                all.remove("pitchcut");
            }
            if (!map || !defer) {
                all.remove("pitchwait");
                all.remove("copydefer");
                all.remove("copysyncdefer");
            }
            for (int i = 0; i < 4; i++) {
                if (!map) {
                    all.remove("map" + i);
                    all.remove("cut" + i);
                    all.remove("pitch" + i);
                    all.remove("pitchcut" + i);
                }
                if (!map || !defer) {
                    all.remove("pitchwait" + i);
                }
                if (!defer) {
                    all.remove("defer" + i);
                }
            }
            assertEquals(all, blocks, binary.name());
            // the offset of the first handler in the descriptor is the only
            // field before the code, in a core with lookups or with the ring
            for (Pieces.Field field : table.fields()) {
                assertTrue((field.at() >= Sndh.CORE_DESCRIPTOR
                        || field.at() == Sndh.CORE_HANDLERS_AT && (map || buffered))
                        && field.at() + field.width() <= core.length, binary.name() + ": "
                        + field);
                assertEquals(2, field.width(), binary.name() + ": " + field);
            }
        }
    }

    /** The tables in go/binaries/data must be the same as those in the
     *  classes, without any others. */
    @Test
    void theGoTreeCarriesTheTablesTheBuildCut() throws IOException {
        Path data = Path.of("go/binaries/data");
        Set<String> written = new LinkedHashSet<>();
        for (Binaries.Binary binary : cut()) {
            written.add(Pieces.name(binary));
            assertEquals(Pieces.carried(binary).text(),
                    Files.readString(data.resolve(Pieces.name(binary))),
                    Pieces.name(binary) + " under go/binaries/data is not the one the build"
                            + " cut");
        }
        Set<String> there = new LinkedHashSet<>();
        try (Stream<Path> files = Files.list(data)) {
            files.map(path -> path.getFileName().toString())
                    .filter(name -> name.endsWith(Pieces.SUFFIX)).sorted()
                    .forEach(there::add);
        }
        assertEquals(new java.util.TreeSet<>(written), there);
    }

    /** A link that keeps every block must be the core itself, byte for byte,
     *  and one that keeps none must be the core without all its pieces. In a
     *  core with the code for the short loops, a link of every block does not
     *  have the start and the remap of a square. */
    @Test
    void aLinkOfEveryBlockIsTheCore() {
        for (Binaries.Binary binary : cut()) {
            byte[] core = Binaries.carried(binary.name());
            Pieces table = Pieces.carried(binary);
            byte[] every = Link.link(core, table, Set.copyOf(Link.BLOCKS));
            int pieces = 0;
            int starts = 0;
            for (Pieces.Piece piece : table.pieces()) {
                pieces += piece.size();
                starts += Link.SQUARE_STARTS.contains(piece.name()) ? piece.size() : 0;
            }
            if (Link.loops(table)) {
                assertEquals(core.length - starts, every.length, binary.name());
            } else {
                assertArrayEquals(core, every, binary.name());
            }
            assertEquals(core.length - pieces, Link.link(core, table, Set.of()).length,
                    binary.name());
        }
    }

    /** A link with every block must be the core that is assembled with a
     *  handler for each row of the short loops of all four effects, and a link
     *  without their blocks the core that is assembled without them. This is
     *  tested on the plain core and on the one with lookups, and on both with
     *  the lean tick, absolute addresses and callbacks. */
    @Test
    void aLinkWithTheShortLoopsIsTheCoreAssembledWithThem() throws IOException {
        for (Binaries.Binary binary : cut()) {
            if (!Set.of("YMXR_sndh.bin", "YMXR_sndh-map.bin", "YMXR_sndh-lean-abs-cb.bin",
                    "YMXR_sndh-lean-abs-map-cb.bin").contains(binary.name())) {
                continue;
            }
            byte[] core = Binaries.carried(binary.name());
            Pieces table = Pieces.carried(binary);
            Set<String> without = new LinkedHashSet<>(Link.BLOCKS);
            without.removeAll(looped());
            for (int loops = 0; loops < 2; loops++) {
                List<String> defines = new ArrayList<>(binary.defines());
                defines.add("-dYMXR_LOOPS=" + loops);
                assertArrayEquals(Binaries.assemble(RMAC, Path.of("68k"),
                        new Binaries.Binary(binary.name(), binary.source(), defines)),
                        Link.link(core, table, loops == 0 ? without : Set.copyOf(Link.BLOCKS)),
                        binary.name() + ", YMXR_LOOPS=" + loops);
            }
        }
    }

    /** A link of every block for some tunes must be the core assembled with a
     *  workspace for those tunes: with room for the largest number of sources,
     *  and with two slots of the largest size. Without tunes the workspace
     *  keeps its room. This is tested on the cores with a ring of code, with a
     *  ring of rows and without a ring. */
    @Test
    void aLinkForTunesHasTheirWorkspace() throws IOException {
        Path kit = Path.of("doc/conformance/tunes");
        Matcher said = Pattern.compile("([0-9,]+) - 16 × S bytes smaller")
                .matcher(Files.readString(Path.of("doc/LINKER.md")));
        assertTrue(said.find(), "LINKER.md has the size of the room for sources");
        int room = Integer.parseInt(said.group(1).replace(",", ""));
        for (Binaries.Binary binary : cut()) {
            if (!Set.of("YMXR_sndh.bin", "YMXR_sndh-buf.bin", "YMXR_sndh-map-buf.bin",
                    "YMXR_sndh-abs-map-buf.bin", "YMXR_sndh-defer-map-buf.bin",
                    "YMXR_sndh-abs-defer-map.bin").contains(binary.name())) {
                continue;
            }
            byte[] core = Binaries.carried(binary.name());
            Pieces table = Pieces.carried(binary);
            Set<String> blocks = new LinkedHashSet<>(Link.BLOCKS);
            blocks.removeAll(looped());
            int flags = Tune.getWord(core, Sndh.CORE_FLAGS_AT);
            for (List<String> names : List.of(List.of("chambers"),
                    List.of("turrican", "claims"), List.of("sync-copies", "voices"))) {
                List<TuneFile> tunes = new ArrayList<>();
                for (String name : names) {
                    tunes.add(TuneFile.read(Files.readAllBytes(kit.resolve(name + ".ymxr"))));
                }
                List<String> defines = new ArrayList<>(binary.defines());
                if (Link.loops(table)) {
                    defines.add("-dYMXR_LOOPS=0");
                }
                byte[] whole = Binaries.assemble(RMAC, Path.of("68k"),
                        new Binaries.Binary(binary.name(), binary.source(), defines));
                int sources = tunes.stream().mapToInt(TuneFile::count).max().orElseThrow();
                defines.add("-dYMXR_SOURCES=" + sources);
                int less = room - 16 * sources;
                if (!table.slots().isEmpty()) {
                    int slot = tunes.stream().mapToInt(tune -> Sndh.slot(flags, tune)).max()
                            .orElseThrow();
                    defines.add("-dYMXR_SLOT=" + slot);
                    less += 2 * (Tune.getWord(core, Sndh.frameAt(flags)) - slot);
                }
                byte[] linked = Link.link(core, table, blocks, tunes);
                assertArrayEquals(Binaries.assemble(RMAC, Path.of("68k"),
                        new Binaries.Binary(binary.name(), binary.source(), defines)),
                        linked, binary.name() + ", " + names);
                assertEquals(Tune.getWord(core, Sndh.CORE_FIXED_AT) - less,
                        Tune.getWord(linked, Sndh.CORE_FIXED_AT), binary.name() + ", " + names);
                assertArrayEquals(whole, Link.link(core, table, blocks), binary.name());
            }
        }
    }

    /** In a core with lookups, the field at 26 is the offset of the first
     *  handler, which is the start of the handler for a target of a sync on
     *  effect 0. The four handlers for these targets come before the general
     *  handler of effect 0. A link without them has the offset of the general
     *  handler in the field (BINARIES.md 2.1, 2.2), and its page area is
     *  smaller by the size of the four. The note for 0.22.0 in RELEASES.md
     *  has the lowest and the highest of these sizes, without and with the
     *  raster monitor of that release. The code of the monitor became smaller
     *  after 0.40.0. */
    @Test
    void theFieldAt26IsTheFirstByteOfTheHandlersALinkKeeps() throws IOException {
        Set<String> heads = Set.of("synced0", "synced1", "synced2", "synced3");
        int[] four = {Integer.MAX_VALUE, 0};
        int[] one = {Integer.MAX_VALUE, 0};
        int carried = 0;
        for (Binaries.Binary binary : cut()) {
            // the sixteen cores with lookups, but without callbacks and
            // without the ring, whose figures are in RELEASES.md
            if (!binary.name().contains("-map") || binary.name().endsWith("-cb.bin")
                    || binary.name().contains("-buf")) {
                continue;
            }
            byte[] core = Binaries.carried(binary.name());
            Pieces table = Pieces.carried(binary);
            int first = -1;
            int general = -1;
            int lost = 0;
            int loops = 0;
            for (Pieces.Piece piece : table.pieces()) {
                if (piece.name().equals("synced0_1")) {
                    first = piece.from();
                }
                if (first < 0 && looped().contains(piece.block())) {
                    loops += piece.size();
                }
                if (piece.name().equals("effect0_2")) {
                    general = piece.from();
                }
                if (heads.contains(piece.block())) {
                    lost += piece.size();
                    one[0] = Math.min(one[0], piece.size());
                    one[1] = Math.max(one[1], piece.size());
                }
            }
            assertEquals(first, Tune.getWord(core, Sndh.CORE_HANDLERS_AT), binary.name());
            assertEquals(general - lost, first, binary.name()
                    + ": the bytes from the first head to the general handler");
            Set<String> blocks = new LinkedHashSet<>(Link.BLOCKS);
            blocks.removeAll(heads);
            blocks.removeAll(looped());
            assertEquals(first - loops, Tune.getWord(Link.link(core, table, blocks),
                    Sndh.CORE_HANDLERS_AT), binary.name() + " linked without the heads");
            four[0] = Math.min(four[0], lost);
            four[1] = Math.max(four[1], lost);
            if (binary.name().equals("YMXR_sndh-map.bin")) {
                carried = lost;
            }
        }
        String releases = Files.readString(Path.of("doc/RELEASES.md"));
        assertEquals(List.of(grouped(carried), grouped(carried)),
                Figures.row(releases, "Sync handlers", "`YMXR_sndh-map.bin`"));
        assertEquals(four[0], Figures.value(releases, "Sync handlers", "Four, across 16 cores", 0));
        assertTrue(four[1] <= Figures.value(releases, "Sync handlers", "Four, across 16 cores", 1));
        assertEquals(one[0], Figures.value(releases, "Sync handlers", "Each in a linked core", 0));
        assertTrue(one[1] <= Figures.value(releases, "Sync handlers", "Each in a linked core", 1));
    }

    /** The blocks for a tune: one for each effect that it uses, the code in
     *  init and stop for these effects, the handler of each kind for an
     *  effect with a source of that kind, where the kind is the shape that
     *  init finds, and the blocks without code for the tests that the head of
     *  an effect needs. */
    @Test
    void theBlocksOfTheKitsTunes() throws IOException {
        assertEquals(List.of("align"), List.copyOf(blocks("chambers.ymxr")));
        assertEquals(List.of("square", "square0", "general1", "effect0", "effect1", "effects",
                "count0", "align"),
                List.copyOf(blocks("preempt.ymxr")));
        assertEquals(List.of("one", "one0", "effect0", "effects", "rate0", "ratesync0", "buzzer",
                "buzzer0", "align"),
                List.copyOf(blocks("retune.ymxr")));
        assertEquals(List.of("general1", "effect1", "effects", "align"),
                List.copyOf(blocks("turrican.ymxr")));
        assertEquals(List.of("square", "square1", "counted", "counted0", "counted1", "counted2",
                "counted3", "several", "effect0", "effect1", "effect2", "effect3", "effects",
                "target0", "count0", "align"),
                List.copyOf(blocks("counted.ymxr")));
        assertEquals(List.of("envelope", "envelope0", "several", "effect0", "effects", "align"),
                List.copyOf(blocks("envelope-counted.ymxr")));
        assertEquals(List.of("two", "two1", "two3", "three", "three0", "three2", "several",
                "effect0", "effect1", "effect2", "effect3", "effects", "count0", "buzzer", "buzzer2",
                "align"),
                List.copyOf(blocks("voices.ymxr")));
    }

    /** The blocks for the ring of a buffered core. A tune without effects needs
     *  none of them. In turrican.ymxr every start resets the timer and the
     *  place. The sources of preempt.ymxr repeat, so its counts end the model
     *  of a source. In sync-starts.ymxr a source that plays once is changed. */
    @Test
    void theBlocksForTheRing() throws IOException {
        Map<String, Set<String>> kit = Map.of(
                "chambers.ymxr", Set.of(), "turrican.ymxr", Set.of(),
                "preempt.ymxr", Set.of(), "voices.ymxr", Set.of("wide"),
                "claims.ymxr", Set.of(), "sync-starts.ymxr", Set.of("change", "wide"),
                "cut.ymxr", Set.of("change", "recut"));
        for (Map.Entry<String, Set<String>> one : kit.entrySet()) {
            List<TuneFile> tunes = List.of(TuneFile.read(
                    Files.readAllBytes(KIT.resolve(one.getKey()))));
            Set<String> blocks = new HashSet<>(Link.blocks(tunes, 0, true));
            blocks.retainAll(Set.of("change", "wide", "recut"));
            assertEquals(one.getValue(), blocks, one.getKey());
            blocks = new HashSet<>(Link.blocks(tunes, 0, false));
            assertFalse(blocks.removeAll(Set.of("change", "wide", "recut")), one.getKey());
        }
    }

    /** The blocks for the short loops: those for the start on each effect that
     *  starts such a loop or a square, and those for the rows up to the last
     *  one of the longest loop. A short loop also has the handlers of a square,
     *  and an effect that is not in the mask plays it on the general handler.
     *  Effect 0 has a loop of 3 rows and effect 1 one of 8. */
    @Test
    void theBlocksOfATuneWithShortLoops() {
        TuneFile tune = TuneFile.read(ConformanceTest.schema(
                LoopsTest.cases().get(2).tune()).file());
        assertEquals(List.of("general0", "general1", "effect0", "effect1", "effects", "align"),
                List.copyOf(Link.blocks(List.of(tune))));
        assertEquals(List.of("square", "square0", "square1", "loop", "loop0", "loop1", "four0",
                "four1", "eight1", "general0", "general1", "effect0", "effect1", "effects",
                "align"),
                List.copyOf(Link.blocks(List.of(tune), 3, false)));
        assertEquals(List.of("square", "square1", "loop", "loop0", "loop1", "four1", "eight1",
                "general0", "general1", "effect0", "effect1", "effects", "align"),
                List.copyOf(Link.blocks(List.of(tune), 2, false)));
        // a square beside a loop of 4 rows on effect 3
        TuneFile beside = TuneFile.read(ConformanceTest.schema(
                LoopsTest.cases().get(7).tune()).file());
        assertEquals(List.of("square", "square2", "square3", "loop", "loop2", "loop3", "four3",
                "general2", "general3", "effect2", "effect3", "effects", "align"),
                List.copyOf(Link.blocks(List.of(beside), 8, false)));
    }

    /** The tests that the head of each effect needs besides that of the source
     *  column. The rows of effect 0 of four-timers.ymxr need all three: one
     *  sets the target alone, one the control without a count, and one the
     *  count. A row of effect 3 sets the count, and effects 1 and 2 only set
     *  a column in a row with a source. In mapped.ymxr each effect has a row
     *  with a mapping and without a source, and in cut.ymxr effect 0 has one
     *  with a cut. That one only counts in a player with the code for it. */
    @Test
    void theTestsOfTheHeadsOfTheKitsTunes() throws IOException {
        TuneFile timers = TuneFile.read(Files.readAllBytes(KIT.resolve("four-timers.ymxr")));
        assertEquals(Set.copyOf(Link.TESTS), Link.tests(timers, 0, false));
        assertEquals(Set.of(), Link.tests(timers, 1, false));
        assertEquals(Set.of(), Link.tests(timers, 2, false));
        assertEquals(Set.of("count"), Link.tests(timers, 3, false));
        TuneFile mapped = TuneFile.read(Files.readAllBytes(KIT.resolve("mapped.ymxr")));
        for (int i = 0; i < 4; i++) {
            assertEquals(i == 1 ? Set.of("control", "count") : Set.of("control"),
                    Link.tests(mapped, i, false), "effect " + i);
        }
        TuneFile cut = TuneFile.read(Files.readAllBytes(KIT.resolve("cut.ymxr")));
        assertEquals(Set.of("target"), Link.tests(cut, 0, true));
        assertEquals(Set.of(), Link.tests(cut, 0, false));
    }

    /** The block for remaps is there for each effect with a mapping column
     *  that the tune sets, and the one for deferred starts for each effect
     *  with such a start. */
    @Test
    void theRemapsAndTheDeferredStartsOfTheKitsTunes() throws IOException {
        Set<String> mapped = blocks("mapped.ymxr");
        assertTrue(mapped.containsAll(List.of("map0", "map1", "map2", "map3", "defer2")),
                "mapped.ymxr: " + mapped);
        assertTrue(!mapped.contains("defer0") && !mapped.contains("defer1")
                && !mapped.contains("defer3"), "mapped.ymxr: " + mapped);
        assertEquals(List.of("general0", "general3", "effect0", "effect3", "effects", "defer0",
                "defer3", "align"),
                List.copyOf(blocks("deferred.ymxr")));
    }

    /** The block that writes a count and another prescaler of a running
     *  timer (SPEC.md 1.9.4), for the effects of the kit that have such a
     *  row. In claims.ymxr and cuts.ymxr each effect has one prescaler, and in
     *  deferred.ymxr and mapped.ymxr these rows are deferred starts. */
    @Test
    void theRatesOfTheKitsTunes() throws IOException {
        java.util.Map<String, List<Integer>> rates = new java.util.TreeMap<>();
        try (Stream<Path> files = Files.list(KIT)) {
            for (Path file : files.filter(path -> path.toString().endsWith(".ymxr")
                    && !path.endsWith("wrong-version.ymxr")).toList()) {
                TuneFile tune = TuneFile.read(Files.readAllBytes(file));
                List<Integer> effects = new ArrayList<>();
                for (int i = 0; i < 4; i++) {
                    if ((tune.effects() & 1 << i) != 0 && Link.rates(tune, i)) {
                        effects.add(i);
                    }
                }
                if (!effects.isEmpty()) {
                    rates.put(file.getFileName().toString(), effects);
                }
            }
        }
        assertEquals(java.util.Map.of("retune.ymxr", List.of(0), "sync-starts.ymxr", List.of(0),
                "synergy.ymxr", List.of(0, 1)), rates);
        // t9 to t12 have such a row in every frame, on Timers A, B, C and D
        List<TuneFile> both = TickedTest.tunes("prescalers.json").subList(8, 12);
        List<Integer> effects = List.of(0, 2, 3, 1);
        for (int k = 0; k < both.size(); k++) {
            assertTrue(Link.blocks(List.of(both.get(k))).contains("rate" + effects.get(k)),
                    "t" + (k + 9));
        }
    }

    /** The code for pitch sources is linked for the effects that start one, so
     *  the player of a tune without the pitch columns does not have it. */
    @Test
    void onlyATuneWithPitchSourcesHasTheirBlocks() throws IOException {
        java.util.Map<String, List<String>> pitches = new java.util.TreeMap<>();
        try (Stream<Path> files = Files.list(KIT)) {
            for (Path file : files.filter(path -> path.toString().endsWith(".ymxr")
                    && !path.endsWith("wrong-version.ymxr")).toList()) {
                String name = file.getFileName().toString();
                List<String> found = blocks(name).stream()
                        .filter(block -> block.startsWith("pitch")).toList();
                if (!found.isEmpty()) {
                    pitches.put(name, found);
                }
            }
        }
        List<String> three = List.of("pitch", "pitch0", "pitch1", "pitch2");
        List<String> deferred = List.of("pitch", "pitch0", "pitch1", "pitch2", "pitchcut",
                "pitchcut0", "pitchcut1", "pitchwait", "pitchwait0");
        assertEquals(java.util.Map.of("pitch.ymxr", three, "pitch-cut.ymxr", three,
                "pitch-deferred.ymxr", deferred), pitches);
    }

    /** A tune of version 18 needs the code for a cut on each effect with a
     *  cut or a deferred start on a pitch source, and that for a wait on an
     *  effect with a deferred start from or to one. Effect 2 has a pitch
     *  source without them. */
    @Test
    void onlyATuneWithACutOnAPitchTargetHasTheBlocksForIt() {
        List<String> cuts = List.of("pitch", "pitch0", "pitch1", "pitch2", "pitchcut",
                "pitchcut0", "pitchcut1");
        for (boolean defers : new boolean[] {true, false}) {
            Columns columns = BuiltTunes.pitchedParts();
            List<String> want = new ArrayList<>(cuts);
            if (defers) {
                want.addAll(List.of("pitchwait", "pitchwait0"));
            } else {
                columns.column[Columns.EFFECT + 2][3] &= (byte) ~Columns.DEFERRED;
            }
            assertEquals(want, Link.blocks(List.of(TuneFile.read(BuiltTunes.pitchFile(columns))))
                    .stream().filter(block -> block.startsWith("pitch")).toList());
        }
    }

    /** An effect that only starts pitch sources reads its cut column in their
     *  code. It needs the block for that column with a deferred start (effect
     *  0), with a cut in another row than a note, and with a timer that the
     *  tune claims (effect 1). The shared code for a cut is for another
     *  source, for a claimed timer and for a cut before the first start. */
    @Test
    void aCutOfPitchSourcesAloneLeavesOutTheOtherCode() {
        int e1 = Columns.EFFECT + 4;
        int e2 = Columns.EFFECT + 8;
        int cut = Columns.CUT;
        java.util.Map<String, List<String>> want = new java.util.LinkedHashMap<>();
        want.put("a deferred start", List.of("map0", "cut0"));
        want.put("notes and starts", List.of());
        want.put("a cut in another row", List.of("map1", "cut1"));
        want.put("a cut before the first start", List.of("map1", "cut", "cut1"));
        want.put("a claim", List.of("map1", "cut", "cut1"));
        want.put("another source", List.of("counted", "counted2", "map2", "cut", "cut2"));
        for (String name : want.keySet()) {
            Columns columns = BuiltTunes.pitchedParts();
            byte[][] c = columns.column;
            for (int at : new int[] {0, 1, 2, 3}) { // without effect 3
                Arrays.fill(c[Columns.EFFECT + 12 + at], (byte) 0);
            }
            Arrays.fill(c[cut + 3], (byte) 0);
            Arrays.fill(c[Columns.MAPPING + 3], (byte) 0);
            if (!name.equals("a deferred start")) {
                c[Columns.EFFECT + 2][3] &= (byte) ~Columns.DEFERRED;
            }
            Claims claims = Claims.NONE;
            switch (name) {
                case "a cut in another row" -> c[cut + 1][5] = (byte) 0x81;
                case "a cut before the first start" -> {
                    c[e1 + 1][0] = 0;
                    c[cut + 1][1] = (byte) 0x81;
                }
                case "a claim" -> claims = new Claims(0, List.of(new Claims.Entry(0, 1, false),
                        new Claims.Entry(1, 1, true), new Claims.Entry(3, 1, false)));
                case "another source" -> {
                    c[e2][8] = (byte) 0x88;
                    c[cut + 2][8] = (byte) 0x81;
                }
                default -> { }
            }
            TuneFile tune = TuneFile.read(BuiltTunes.pitchFile(new Columns(c, columns.repeat,
                    columns.effects & ~(1 << 3) | (claims.empty() ? 0 : Columns.CLAIMS),
                    columns.transformations, columns.cuts, claims, columns.pitch)));
            assertEquals(want.get(name), Link.blocks(List.of(tune)).stream()
                    .filter(block -> block.matches("(map|cut|counted|several)[0-3]?")).toList(),
                    name);
            assertTrue(Link.blocks(List.of(tune), 0, true).contains("cut"),
                    () -> name + ": with the ring");
        }
    }

    /** The pitch block of a file can have a pair on an effect that the tune
     *  does not use. Init still reads the timer of that effect and writes its
     *  chains, so the linked player has the blocks of the effect. */
    @Test
    void aPairOnAnUnusedEffectHasTheBlocksOfTheEffect() throws IOException {
        byte[] file = Files.readAllBytes(KIT.resolve("pitch.ymxr"));
        for (int unused : new int[] {0b100, 0b111}) {
            file[8] &= (byte) ~unused;
            Set<String> blocks = Link.blocks(List.of(TuneFile.read(file)));
            assertTrue(blocks.containsAll(List.of("pitch", "pitch2", "effect2", "effects")),
                    () -> "without the effects " + unused + " the blocks are " + blocks);
        }
    }

    /** An effect has the block {@code buzzer} if its last start was on one of
     *  the three targets whose ticks write R13, and a row stops it, or sets
     *  R13 and starts a source or sets the control column (SPEC.md 4.3). */
    @Test
    void aRowThatChangesTheTimerOfAnEffectOnR13HasTheBlockForIt() throws IOException {
        TuneFile tune = TuneFile.read(Files.readAllBytes(KIT.resolve("four-timers.ymxr")));
        Set<String> with = Set.of("buzzer", "buzzer2");
        for (int target : new int[] {13, 21, 34}) {
            assertEquals(with, ramps(tune, target, 0x81, 0xC1, true), "target " + target);
        }
        assertEquals(with, ramps(tune, 13, 0x81, 0x81, true), "no reset");
        assertEquals(with, ramps(tune, 13, 0, 0x81, true), "a control column alone");
        assertEquals(with, ramps(tune, 13, 0x80, 0, false), "a stop without R13");
        assertEquals(Set.of(), ramps(tune, 13, 0x81, 0xC1, false), "a start without R13");
        assertEquals(Set.of(), ramps(tune, 13, 0, 0, true), "R13 alone");
        assertEquals(Set.of(), ramps(tune, 8, 0x81, 0xC1, true), "setR8");
    }

    /** Byte 11 of a bound tune has a bit for each effect with that block
     *  (BINARIES.md 1.1). */
    @Test
    void theBinderMarksTheEffectsWithTheBlockBuzzer() throws IOException {
        for (Map.Entry<String, Integer> one : Map.of("four-timers.ymxr", 1 << 2,
                "turrican.ymxr", 0).entrySet()) {
            byte[] bound = Bound.of(Files.readAllBytes(KIT.resolve(one.getKey())));
            assertEquals(one.getValue(), bound[Bound.RAMPS_AT] & 0xFF, one.getKey());
        }
    }

    /** The blocks {@code buzzer} of a tune with three rows. Row 0 starts
     *  effect 2 on the target, and row 1 has the source and the control
     *  column, and R13 if {@code shaped}. */
    private static Set<String> ramps(TuneFile tune, int target, int source, int control,
            boolean shaped) {
        byte[][] column = new byte[tune.table().columns()][3];
        int effect = Columns.EFFECT + 4 * 2;
        column[effect][0] = (byte) (0x80 | target);
        column[effect + 1][0] = (byte) 0x81;
        column[effect + 1][1] = (byte) source;
        column[effect + 2][1] = (byte) control;
        column[13][1] = (byte) (shaped ? 0x80 | 13 : 0);
        TuneFile changed = new TuneFile(tune.version(), tune.frameRate(), tune.effects(),
                tune.packed(), Table.of(3, 0, 1, column), tune.sources(), tune.counted(),
                tune.transformations(), tune.cuts(), tune.claims(), tune.pitch());
        return Link.blocks(List.of(changed)).stream()
                .filter(block -> block.startsWith("buzzer")).collect(Collectors.toSet());
    }

    /** All tunes of a set run the code of {@code rate0}. If one of them
     *  starts a source of effect 0 on a sync target or on one with R13, the
     *  code must test whether the timer runs, also if another one has the row
     *  that needs {@code rate0}. */
    @Test
    void theRatesOfASetWithASync() throws IOException {
        TuneFile synergy = TuneFile.read(Files.readAllBytes(KIT.resolve("synergy.ymxr")));
        TuneFile retune = TuneFile.read(Files.readAllBytes(KIT.resolve("retune.ymxr")));
        TuneFile even = TuneFile.read(Files.readAllBytes(KIT.resolve("sync-even.ymxr")));
        assertTrue(!Link.blocks(List.of(synergy)).contains("ratesync0"));
        assertTrue(Link.blocks(List.of(retune)).containsAll(List.of("buzzer0", "ratesync0")));
        assertTrue(!Link.blocks(List.of(even)).contains("rate0"));
        for (List<TuneFile> set : List.of(List.of(synergy, even), List.of(even, synergy),
                List.of(synergy, retune))) {
            assertTrue(Link.blocks(set).containsAll(List.of("rate0", "ratesync0")));
        }
    }

    /** The handlers with lookups for a tune: for each effect, the kinds of
     *  the sources that it starts with a mapping. */
    @Test
    void theLookupsOfTheMappedTune() throws IOException {
        Set<String> blocks = blocks("mapped.ymxr");
        for (String block : blocks) {
            if (Link.LOOKUPS.contains(block.replaceAll("[0-9]$", ""))) {
                assertTrue(blocks.contains(block.substring(0, 2)), block);
            }
        }
        assertTrue(blocks.stream().anyMatch(block -> block.matches("l[a-z][0-3]")),
                "mapped.ymxr runs no lookup instance: " + blocks);
    }

    /** The linker must keep the counted handler for a source that only runs
     *  with a cut (Link.counted). Effect 0 starts a source with a mapping and
     *  all its rows, and then another with a cut and the identity. The link
     *  must therefore keep the general handler with lookups, lk0, and the
     *  counted one for the identity, counted0. It must leave out the counted
     *  one with lookups, lc0, which only a cut with a mapping needs
     *  (doc/LINKER.md). */
    @Test
    void aLinkKeepsTheCountedKindOfTheSourcesACutRunsAlone() {
        Set<String> blocks = Link.blocks(List.of(TuneFile.read(cutAlone())));
        assertTrue(blocks.containsAll(List.of("lk0", "counted0", "cut0")), blocks.toString());
        assertTrue(!blocks.contains("lc0") && !blocks.contains("lc"), blocks.toString());
    }

    /** With the ring, the linker must keep the counted handler for a source of
     *  one column that plays once, on each effect that any tune of the set
     *  cuts (Link.counted). In o1 one effect has both. In the set of o2 and o3
     *  the cut on Timer A is in o2, and the source that plays once is in o3,
     *  which has its cut on Timer B. */
    @Test
    void theRingKeepsTheCountedKindOfASourceThatPlaysOnce() throws IOException {
        List<TuneFile> tunes = TickedTest.tunes("once-and-cuts.json");
        for (List<TuneFile> set : List.of(tunes.subList(0, 1), tunes.subList(1, 3),
                List.of(tunes.get(2), tunes.get(1)))) {
            Set<String> with = Link.blocks(set, 0, true);
            assertTrue(with.containsAll(List.of("counted", "counted0")), with.toString());
            Set<String> without = Link.blocks(set, 0, false);
            assertTrue(!without.contains("counted0"), without.toString());
        }
        Set<String> alone = Link.blocks(tunes.subList(2, 3), 0, true);
        assertTrue(!alone.contains("counted0"), alone.toString());
    }

    /** The tune file for that test: effect 0 starts a source with a mapping
     *  and all its rows, and then another with a cut and the identity.
     *  ParityTest links it in both trees. */
    static byte[] cutAlone() {
        Single wave = Version12.repeating("wave", List.of(15, 12, 9, 6, 3, 0), 0);
        Single fall = Version12.repeating("fall", List.of(15, 13, 11, 9, 7, 5, 3, 1), 0);
        List<Integer> half = new ArrayList<>();
        for (int k = 0; k < 16; k++) {
            half.add(k / 2);
        }
        Timing timing = new Timing(Chip.prescaler(4), 100, true, true);
        Start mapped = new Start(new OneConnection(Version12.setting(Register.R8), wave), timing,
                false, Version12.mapping(new Transformation("half", half)), Version12.whole(wave));
        Start cut = new Start(new OneConnection(Version12.setting(Register.R8), fall), timing,
                false, Version12.NO_PARTS, new Cut(2, 5));
        List<Row> rows = List.of(new Row(java.util.Map.of(), java.util.Map.of(Timer.A, mapped), Set.of(), java.util.Map.of()),
                Version12.EMPTY, new Row(java.util.Map.of(), java.util.Map.of(Timer.A, cut), Set.of(), java.util.Map.of()),
                Version12.EMPTY);
        Version12.Tune tune = new Version12.Tune("a cut alone", "", "LinkTest", 50,
                Version12.repeating(rows, 0));
        return ConformanceTest.schema(tune).file();
    }

    /** A row with a recut and a remap makes the recut first, so the link must
     *  keep the counted handlers of both mappings (Link.counted). The six
     *  tunes have such a row for a source of one, two and three columns, to a
     *  transformation and to the identity. */
    @Test
    void aLinkKeepsTheHandlersOfBothMappingsOfARecutWithARemap() throws IOException {
        List<List<String>> pairs = List.of(List.of("counted", "lc"), List.of("envelope", "lf"),
                List.of("countedthree", "lg"));
        List<TuneFile> tunes = TickedTest.tunes("recut-remap.json");
        assertEquals(6, tunes.size());
        for (int k = 0; k < tunes.size(); k++) {
            Set<String> blocks = Link.blocks(List.of(tunes.get(k)));
            for (String kind : pairs.get(k / 2)) {
                assertTrue(blocks.containsAll(List.of(kind, kind + 0)),
                        "r" + (k + 1) + " does not have " + kind + ": " + blocks);
            }
        }
    }

    /** The linker must keep {@code several} beside the cut block of an effect
     *  if a recut to cut 0 leaves a source on the counted handler, because a
     *  reset of the place then runs ymxr_widereset (Link.counted). Otherwise
     *  it must leave it out. Effect 0 starts a source of one column with a
     *  cut, and recuts it to all its rows, which the converter writes as a
     *  cut from 1 to 127. The same file with cut 0 in that column must keep
     *  {@code several}. With the ring, that routine is outside the block. */
    @Test
    void aLinkKeepsSeveralWhereARecutToCutZeroLeavesTheCountedHandler() {
        assertTrue(!Link.blocks(List.of(TuneFile.read(recut(false)))).contains("several"));
        assertTrue(Link.blocks(List.of(TuneFile.read(recut(true)))).contains("several"));
        assertTrue(!Link.blocks(List.of(TuneFile.read(recut(true))), 0, true).contains("several"));
    }

    /** The tune file for that test, with cut 0 for the recut if {@code zero}
     *  is true. ParityTest links both in both trees. */
    static byte[] recut(boolean zero) {
        Single fall = Version12.repeating("fall", List.of(15, 13, 11, 9, 7, 5, 3, 1), 0);
        Start start = new Start(new OneConnection(Version12.setting(Register.R8), fall),
                new Timing(Chip.prescaler(4), 100, true, true), false, Version12.NO_PARTS,
                new Cut(2, 5));
        List<Row> rows = List.of(new Row(java.util.Map.of(), java.util.Map.of(Timer.A, start), Set.of(), java.util.Map.of()),
                Version12.EMPTY, new Row(java.util.Map.of(), java.util.Map.of(Timer.A,
                        new Recut(new Cut(0, 7))), Set.of(), java.util.Map.of()), Version12.EMPTY);
        Version12.Tune tune = new Version12.Tune("a recut", "", "LinkTest", 50,
                Version12.repeating(rows, 0));
        Report report = new Report();
        Schema.Made made = Schema.of(Padding.toUnit(Version12.read(tune), YmToYmxr.UNIT, report));
        if (zero) {
            // the cut column of effect 0, the first of the last four (SPEC.md
            // 3.3.5)
            made.columns().column[made.columns().count() - 4][2] = (byte) 0x80;
        }
        return Tune.write(made.columns(), made.sources(), made.rate(), YmToYmxr.UNIT,
                Tune.CHOOSE, Tune.packers(), report, tune.title()).file();
    }

    /** A recut of a source with one row (Link.counted; 68k/player/cut.S,
     *  ymxr_recut). If it has one column and repeats, the handler for one row
     *  stays. With several columns, it changes to the counted handler for
     *  that number of columns. Effect 0 starts such a source with all its
     *  rows and recuts it to that row, which the converter writes as a cut
     *  from 1 to 127. The link must not have a counted handler for one
     *  column, but must have the one for two or three columns if the row has
     *  as many. */
    @Test
    void aRecutMovesARowOfSeveralColumnsToTheCountedKind() {
        Set<String> one = Link.blocks(List.of(TuneFile.read(oneRow(1))));
        assertTrue(one.contains("one0") && one.stream().noneMatch(
                block -> block.startsWith("counted") || block.startsWith("envelope")),
                one.toString());
        Set<String> two = Link.blocks(List.of(TuneFile.read(oneRow(2))));
        assertTrue(two.containsAll(List.of("envelope", "envelope0", "cut0")), two.toString());
        Set<String> three = Link.blocks(List.of(TuneFile.read(oneRow(3))));
        assertTrue(three.containsAll(List.of("countedthree", "countedthree0", "cut0")),
                three.toString());
    }

    /** The tune file for that test: effect 0 starts a source with one row of
     *  {@code columns} columns, on R8, setToneA or setVoiceA, and recuts it
     *  to that row. ParityTest links the three in both trees. */
    static byte[] oneRow(int columns) {
        Timing timing = new Timing(Chip.prescaler(4), 100, true, true);
        Version12.Connection connection = switch (columns) {
            case 1 -> new OneConnection(Version12.setting(Register.R8),
                    Version12.repeating("row", List.of(9), 0));
            case 2 -> new Version12.TwoConnection(
                    new org.ymxs.YMXS.SetTone(org.ymxs.YMXS.Voice.A, false),
                    new Version12.Pair("row",
                            Version12.repeating(List.of(new Version12.Two(51, 3)), 0)));
            default -> new Version12.ThreeConnection(
                    new org.ymxs.YMXS.SetVoice(org.ymxs.YMXS.Voice.A, false),
                    new Version12.Triple("row",
                            Version12.repeating(List.of(new Version12.Three(51, 3, 12)), 0)));
        };
        Start start = Version12.start(connection, timing, false, Version12.NO_PARTS);
        List<Row> rows = List.of(new Row(java.util.Map.of(), java.util.Map.of(Timer.A, start), Set.of(), java.util.Map.of()),
                Version12.EMPTY, new Row(java.util.Map.of(), java.util.Map.of(Timer.A,
                        new Recut(new Cut(0, 0))), Set.of(), java.util.Map.of()), Version12.EMPTY);
        Version12.Tune tune = new Version12.Tune("a row recut", "", "LinkTest", 50,
                Version12.repeating(rows, 0));
        return ConformanceTest.schema(tune).file();
    }

    private static Set<String> blocks(String name) throws IOException {
        return Link.blocks(List.of(TuneFile.read(Files.readAllBytes(KIT.resolve(name)))));
    }

    /** A linked SNDH file must have the linked core before its tunes. This
     *  core is the link of the complete one, except for the longs that are
     *  filled in, and the subtune table follows it. */
    @Test
    void ymxrSndhLinksTheCoreForTheSet() throws IOException {
        byte[] file = Files.readAllBytes(KIT.resolve("voices.ymxr"));
        Sndh.Options options = new Sndh.Options("voices", null, null, false, false,
                Sndh.Ticks.CHOSEN, Sndh.Asked.CHOSEN, true);
        byte[] sndh = Sndh.of(List.of(file), options);
        int at = Tune.getWord(sndh, 2) + 2;
        List<TuneFile> tunes = List.of(TuneFile.read(file));
        byte[] linked = Link.link(Binaries.core(), Pieces.carried(Binaries.CORE),
                Link.blocks(tunes, Loops.effects(tunes), false), tunes);
        assertTrue(linked.length < Binaries.core().length);
        assertArrayEquals(Arrays.copyOf(linked, 28), Arrays.copyOfRange(sndh, at, at + 28));
        assertArrayEquals(Arrays.copyOfRange(linked, 36, linked.length),
                Arrays.copyOfRange(sndh, at + 36, at + linked.length));
        assertEquals(linked.length, Tune.getLong(sndh, at + Sndh.CORE_TABLE_AT));
    }

    /** A set with mappings uses the core with lookups. The core in the file
     *  must be the link of that one, except for the three longs that are
     *  filled in, and be shorter. */
    @Test
    void aSetThatMapsAValueLinksTheCoreWithTheLookup() throws IOException {
        byte[] file = Files.readAllBytes(KIT.resolve("mapped.ymxr"));
        TuneFile tune = TuneFile.read(file);
        Sndh.Options options = new Sndh.Options("mapped", null, null, false, false,
                Sndh.Ticks.CHOSEN, Sndh.Asked.CHOSEN, true);
        byte[] sndh = Sndh.of(List.of(file), options);
        int at = Tune.getWord(sndh, 2) + 2;
        boolean defers = (tune.effects() & Columns.DEFERS) != 0;
        Binaries.Binary binary = Binaries.binary(false, false, true, defers, true);
        byte[] core = Binaries.carried(binary.name());
        byte[] linked = Link.link(core, Pieces.carried(binary), Link.blocks(List.of(tune)),
                List.of(tune));
        assertTrue(linked.length < core.length);
        assertEquals(Sndh.CORE_MAP | Sndh.CORE_PCREL | (defers ? Sndh.CORE_DEFER : 0),
                Tune.getWord(sndh, at + 22));
        assertArrayEquals(Arrays.copyOf(linked, 28), Arrays.copyOfRange(sndh, at, at + 28));
        assertArrayEquals(Arrays.copyOfRange(linked, 40, linked.length),
                Arrays.copyOfRange(sndh, at + 40, at + linked.length));
    }

    /** A set with deferred starts uses the core that has them. The core in
     *  the file must be the link of that one, and be shorter. */
    @Test
    void aSetThatDefersAStartLinksTheCoreWithTheDeferredStart() throws IOException {
        byte[] file = Files.readAllBytes(KIT.resolve("deferred.ymxr"));
        Sndh.Options options = new Sndh.Options("deferred", null, null, false, false,
                Sndh.Ticks.CHOSEN, Sndh.Asked.CHOSEN, true);
        byte[] sndh = Sndh.of(List.of(file), options);
        int at = Tune.getWord(sndh, 2) + 2;
        Binaries.Binary binary = Binaries.binary(false, false, true, true, false);
        byte[] core = Binaries.carried(binary.name());
        List<TuneFile> tunes = List.of(TuneFile.read(file));
        byte[] linked = Link.link(core, Pieces.carried(binary), Link.blocks(tunes), tunes);
        assertTrue(linked.length < core.length);
        assertEquals(Sndh.CORE_DEFER | Sndh.CORE_PCREL, Tune.getWord(sndh, at + 22));
        assertArrayEquals(Arrays.copyOfRange(linked, 36, linked.length),
                Arrays.copyOfRange(sndh, at + 36, at + linked.length));
    }

    /** A value that does not fit in its field must be an error of the linker. */
    @Test
    void aValuePastItsFieldIsAnError() {
        byte[] core = new byte[8];
        Tune.putWord(core, 4, 0x7FFF);
        Pieces table = new Pieces(List.of(new Pieces.Piece("square_1", 0, 2)), List.of(),
                List.of(), List.of(), List.of(),
                List.of(new Pieces.Field(4, 2, java.util.Map.of("square_1", -1))), List.of(),
                List.of());
        IllegalArgumentException wrong = assertThrows(IllegalArgumentException.class,
                () -> Link.link(core, table, Set.of()));
        String said = String.valueOf(wrong.getMessage());
        assertTrue(said.contains("the word field at 4"), said);
    }

    /** The tables in LINKER.md with the sizes of the handlers: of each kind
     *  in the plain core with its start in the frame code of each effect, and
     *  of each kind with lookups with its loop in init, in the core with
     *  lookups. */
    @Test
    void theDocumentReadsTheSizesOfTheKinds() throws IOException {
        String doc = Files.readString(Path.of("doc/LINKER.md"));
        java.util.Map<String, Integer> plain = sizes(Pieces.carried(Binaries.CORE));
        for (String kind : Link.KINDS) {
            // the start of a square and of a source of one row is a piece of
            // the block of the handler, in the frame code of each effect
            Integer start = plain.get(kind + "0_3");
            assertEquals(List.of("" + plain.get(kind + "0_1"), start == null ? "in `several`" : "" + start),
                    Figures.row(doc, "kind", "`" + kind + "`").subList(0, 2));
        }
        // the frame code of an effect is in five pieces: before and after the
        // start for the general handler, after the other starts, after the
        // block of the rates, and after that for the start on R13
        var frame = java.util.stream.IntStream.range(0, 4).map(i -> plain.entrySet().stream()
                .filter(e -> e.getKey().matches("effect" + i + "_(1|5|11|20|31)"))
                .mapToInt(java.util.Map.Entry::getValue).sum()).summaryStatistics();
        String range = "each effect needs " + frame.getMin() + " to " + frame.getMax()
                + " bytes of frame code in the plain core";
        assertTrue(doc.replace('\n', ' ').contains(range), range);
        java.util.Map<String, Integer> mapped =
                sizes(Pieces.carried(Binaries.binary(false, false, true, false, true)));
        for (String kind : Link.LOOKUPS) {
            assertEquals(List.of("" + mapped.get(kind + "0_2"), "" + mapped.get(kind + "_1")),
                    Figures.row(doc, "lookup kind", "`" + kind + "`").subList(0, 2));
        }
    }

    /** A number as the documents write it, with a comma after every three
     *  digits. It uses the root locale, because with en_NL the default would
     *  be 10.144. */
    private static String grouped(long value) {
        return String.format(java.util.Locale.ROOT, "%,d", value);
    }

    private static java.util.Map<String, Integer> sizes(Pieces table) {
        java.util.Map<String, Integer> out = new java.util.HashMap<>();
        for (Pieces.Piece piece : table.pieces()) {
            out.put(piece.name(), piece.size());
        }
        return out;
    }

    /** The table in LINKER.md with the tunes of the conformance kit: the core
     *  of each, the blocks that it keeps, and the size of the linked core. */
    @Test
    void theDocumentReadsTheKitsLinkedCores() throws IOException {
        String doc = Files.readString(Path.of("doc/LINKER.md"));
        byte[] core = Binaries.core();
        int least = Link.link(core, Pieces.carried(Binaries.CORE), Set.of()).length;
        assertEquals(List.of(grouped(least), Math.round(100.0 * least / core.length) + "%",
                grouped(core.length - least)), Figures.row(doc, "Plain core", "Tune without effects"));
        List<String> names = new ArrayList<>();
        try (Stream<Path> files = Files.list(KIT)) {
            files.map(path -> path.getFileName().toString())
                    .filter(name -> name.endsWith(".ymxr") && !name.equals("wrong-version.ymxr"))
                    .sorted().forEach(names::add);
        }
        assertEquals(names.size(), Figures.rows(doc, "tune").size());
        for (String name : names) {
            TuneFile tune = TuneFile.read(Files.readAllBytes(KIT.resolve(name)));
            boolean defers = (tune.effects() & Columns.DEFERS) != 0;
            // a tune with mappings, cuts, copy from frame or a pitch source
            // needs a core with lookups
            boolean maps = Sndh.maps(tune);
            assertTrue(Link.links(defers, maps), name);
            Binaries.Binary binary = Binaries.binary(false, false, true, defers, maps);
            byte[] carried = Binaries.carried(binary.name());
            Pieces pieces = Pieces.carried(binary);
            Set<String> has = new LinkedHashSet<>();
            for (Pieces.Piece piece : pieces.pieces()) {
                has.add(piece.block());
            }
            Set<String> blocks = Link.blocks(List.of(tune), Link.loops(pieces)
                    ? Loops.effects(List.of(tune)) : 0, false);
            List<String> kept = new ArrayList<>(blocks);
            kept.retainAll(has);
            byte[] linked = Link.link(carried, pieces, blocks);
            String which = maps ? (defers ? "the lookup and the deferred start" : "the lookup")
                    : defers ? "the deferred start" : "plain";
            assertEquals(carried.length, Figures.value(doc, "Core", which, 0));
            assertEquals(List.of(which, kept.isEmpty() ? "none" : String.join(", ", kept),
                    grouped(linked.length)), Figures.row(doc, "tune", "`" + name + "`"));
            if ((tune.effects() & Columns.MAPS) != 0) {
                assertEquals(lookups(carried, pieces, blocks, linked.length),
                        Figures.row(doc, "Mapping tune", "`" + name + "`"));
            }
        }
    }

    private static List<String> lookups(byte[] core, Pieces table, Set<String> blocks, int linked) {
        Set<String> instances = new LinkedHashSet<>();
        Set<String> kinds = new LinkedHashSet<>();
        int out = 0;
        int left = 0;
        for (Pieces.Piece piece : table.pieces()) {
            String block = piece.block();
            boolean kind = Link.LOOKUPS.contains(block);
            boolean instance = !kind && Link.LOOKUPS.contains(block.replaceAll("[0-3]$", ""));
            if (!blocks.contains(block)) {
                left += piece.size();
                if (kind || instance) {
                    out += piece.size();
                }
            }
            if (kind || instance) {
                (kind ? kinds : instances).add(block);
            }
        }
        int keptInstances = 0;
        int keptKinds = 0;
        for (String block : instances) {
            keptInstances += blocks.contains(block) ? 1 : 0;
        }
        for (String block : kinds) {
            keptKinds += blocks.contains(block) ? 1 : 0;
        }
        return List.of(grouped(keptInstances), grouped(keptKinds), grouped(instances.size() - keptInstances),
                grouped(kinds.size() - keptKinds), grouped(out), grouped(core.length - left - linked));
    }

    /** The first table in LINKER.md: the size of each group of blocks in the
     *  plain core and in the core with the lookup. Every block of the two
     *  cores must be in one row, and the rows must add up to the cores. */
    @Test
    void theDocumentReadsTheSizesOfTheBlocks() throws IOException {
        String doc = Files.readString(Path.of("doc/LINKER.md"));
        List<Binaries.Binary> cores = List.of(Binaries.CORE,
                Binaries.binary(false, false, true, false, true));
        var rows = new java.util.LinkedHashMap<>(Figures.rows(doc, "Part"));
        List<String> always = java.util.Objects.requireNonNull(rows.remove("Always kept"));
        List<String> whole = java.util.Objects.requireNonNull(rows.remove("Whole core"));
        for (int c = 0; c < cores.size(); c++) {
            java.util.Map<String, Integer> blocks = blocks(cores.get(c));
            int core = Binaries.carried(cores.get(c).name()).length;
            assertEquals(grouped(core), whole.get(1 + c));
            assertEquals(grouped(core - blocks.values().stream().mapToInt(i -> i).sum()),
                    always.get(1 + c));
            for (var row : rows.entrySet()) {
                int size = 0;
                for (String block : blocksOf(row.getValue().getFirst())) {
                    size += java.util.Objects.requireNonNullElse(blocks.remove(block), 0);
                }
                assertEquals(size == 0 ? "" : grouped(size), row.getValue().get(1 + c),
                        row.getKey());
            }
            assertEquals(Set.of(), blocks.keySet(), "blocks that are in no row");
        }
    }

    /** The table in performance.md with the bytes of the short loops, and
     *  the one in 68k-optimizations.md with those of the handlers. */
    @Test
    void theDocumentsReadTheSizesOfTheShortLoops() throws IOException {
        String doc = Files.readString(Path.of("doc/performance.md"));
        String table = "Bytes for short loops";
        List<Binaries.Binary> cores = List.of(Binaries.CORE,
                Binaries.binary(false, false, true, false, true));
        for (int c = 0; c < cores.size(); c++) {
            java.util.Map<String, Integer> blocks = blocks(cores.get(c));
            assertEquals(Figures.value(doc, table, "For all effects", c), of(blocks, "loop"));
            for (int i = 0; i < 4; i++) {
                assertEquals(Figures.value(doc, table,
                        "Start, for each effect that starts a square or a short loop", c),
                        of(blocks, "loop" + i));
                assertEquals(Figures.value(doc, table,
                        "Rows 2 and 3, for each effect with short loops", c),
                        of(blocks, "four" + i));
                for (String more : List.of("eight", "twelve", "sixteen")) {
                    assertEquals(Figures.value(doc, table,
                            "Rows 4 to 7, 8 to 11 and 12 to 15, each", c),
                            of(blocks, more + i));
                }
            }
        }
        String guide = Files.readString(Path.of("doc/history/68k-optimizations.md"));
        String handlers = "Handlers of one effect";
        java.util.Map<String, Integer> plain = blocks(Binaries.CORE);
        assertEquals(Figures.value(guide, handlers, "Rows 0 and 1, as for a square", 0),
                of(sizes(Pieces.carried(Binaries.CORE)), "square0_1"));
        assertEquals(Figures.value(guide, handlers, "Rows 2 and 3", 0), of(plain, "four0"));
        assertEquals(Figures.value(guide, handlers, "Four more rows", 0), of(plain, "eight0"));
    }

    private static long of(java.util.Map<String, Integer> sizes, String name) {
        return java.util.Objects.requireNonNull(sizes.get(name), name);
    }

    /** The bytes of each block of a core. */
    private static java.util.Map<String, Integer> blocks(Binaries.Binary core) {
        java.util.Map<String, Integer> blocks = new java.util.TreeMap<>();
        sizes(Pieces.carried(core)).forEach((piece, size) ->
                blocks.merge(piece.replaceAll("_\\d+$", ""), size, Integer::sum));
        return blocks;
    }

    /** The blocks in a cell of that table, in which {@code `a0` to `a3`} is
     *  short for four blocks. */
    private static Set<String> blocksOf(String cell) {
        Set<String> out = new java.util.TreeSet<>();
        if (cell.contains("lookup kinds")) {
            for (String kind : Link.LOOKUPS) {
                out.add(kind);
                for (int i = 0; i < 4; i++) {
                    out.add(kind + i);
                }
            }
            return out;
        }
        for (String one : cell.split(", ")) {
            String name = one.replace("`", "");
            if (name.contains(" to ")) {
                String four = name.substring(0, name.indexOf("0 to "));
                for (int i = 0; i < 4; i++) {
                    out.add(four + i);
                }
            } else {
                out.add(name);
            }
        }
        return out;
    }
}
