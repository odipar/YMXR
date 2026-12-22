package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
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

/** The linker (doc/LINKER.md): the tables the build cuts, the link, and
 *  the figures the document reads. */
final class LinkTest {

    private static final Path KIT = Path.of("doc/conformance/tunes");

    /** The cores the build cuts a table from: every SNDH core. */
    private static List<Binaries.Binary> cut() {
        List<Binaries.Binary> cut = new ArrayList<>();
        for (Binaries.Binary binary : Binaries.all()) {
            if (Pieces.cuts(binary)) {
                cut.add(binary);
            }
        }
        return cut;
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
        // the thirty-two buffered cores, after the sixty-four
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

    /** A table reads back as the text it was written as, its pieces in the
     *  core's order and apart, each of a block the linker names and of one
     *  byte or more, a gap aside, and every field inside the code past the
     *  descriptor, the offset of the first handler aside. */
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
            // a lean core leaves the level drop out, and without callbacks
            // the loop over the one-row handlers that writes it; a core without the lookup has
            // no lookup instances, and the gap before the second bank is in
            // a core with the deferred start and the lookup
            Set<String> all = new LinkedHashSet<>(Link.BLOCKS);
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
            // the remap's piece and the cut's of each effect's frame code,
            // the cut's routines, the lookup's and the register steps of a
            // tune that syncs and copies from frame are in a core with the
            // lookup, and the deferred start's piece in one with it
            if (!map) {
                all.remove("cut");
                all.remove("lookup");
                all.remove("copysync");
                all.remove("claimcopysync");
            }
            for (int i = 0; i < 4; i++) {
                if (!map) {
                    all.remove("map" + i);
                    all.remove("cut" + i);
                }
                if (!defer) {
                    all.remove("defer" + i);
                }
            }
            assertEquals(all, blocks, binary.name());
            // the descriptor's offset of the first handler, in a core with
            // the lookup or the ring, is the one field before the code
            boolean buffered = binary.name().contains("-buf");
            for (Pieces.Field field : table.fields()) {
                assertTrue((field.at() >= Sndh.CORE_DESCRIPTOR
                        || field.at() == Sndh.CORE_HANDLERS_AT && (map || buffered))
                        && field.at() + field.width() <= core.length, binary.name() + ": "
                        + field);
                assertEquals(2, field.width(), binary.name() + ": " + field);
            }
        }
    }

    /** The tables under go/binaries/data are the ones the classes carry,
     *  and every table there is one of them. */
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

    /** A link that keeps every block is the core byte for byte, and one
     *  that keeps none is the core less every piece. */
    @Test
    void aLinkOfEveryBlockIsTheCore() {
        for (Binaries.Binary binary : cut()) {
            byte[] core = Binaries.carried(binary.name());
            Pieces table = Pieces.carried(binary);
            assertArrayEquals(core, Link.link(core, table, Set.copyOf(Link.BLOCKS)),
                    binary.name());
            int pieces = 0;
            for (Pieces.Piece piece : table.pieces()) {
                pieces += piece.size();
            }
            assertEquals(core.length - pieces, Link.link(core, table, Set.of()).length,
                    binary.name());
        }
    }

    /** The field at 26 of a core with the lookup in is the first byte of
     *  its handlers, the head of the handler of a target of a sync of
     *  effect 0, and the four handlers of a target of a sync are the bytes
     *  between it and the general handler of effect 0; in a link that
     *  leaves the four out, the field is the general handler's offset
     *  (BINARIES.md 2.1, 2.2). The page area is smaller by those bytes. The
     *  note of 0.22.0 in RELEASES.md reads them: the fewest are those of a
     *  core without the raster monitor, and the most those of a core with the
     *  monitor of that release, larger than the monitor's after 0.40.0. */
    @Test
    void theFieldAt26IsTheFirstByteOfTheHandlersALinkKeeps() throws IOException {
        Set<String> heads = Set.of("synced0", "synced1", "synced2", "synced3");
        int[] four = {Integer.MAX_VALUE, 0};
        int[] one = {Integer.MAX_VALUE, 0};
        int carried = 0;
        for (Binaries.Binary binary : cut()) {
            // the sixteen with the lookup in, without callbacks and without
            // the ring, whose figures RELEASES.md records
            if (!binary.name().contains("-map") || binary.name().endsWith("-cb.bin")
                    || binary.name().contains("-buf")) {
                continue;
            }
            byte[] core = Binaries.carried(binary.name());
            Pieces table = Pieces.carried(binary);
            int first = -1;
            int general = -1;
            int lost = 0;
            for (Pieces.Piece piece : table.pieces()) {
                if (piece.name().equals("synced0_1")) {
                    first = piece.from();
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
            assertEquals(first, Tune.getWord(Link.link(core, table, blocks),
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

    /** The blocks of a tune: each effect it runs, init's and stop's work
     *  for the effects where it runs one, and the instance of each kind on
     *  the effect whose rows start a source of the kind, its shape as init
     *  resolves it. */
    @Test
    void theBlocksOfTheKitsTunes() throws IOException {
        assertEquals(List.of("align"), List.copyOf(blocks("chambers.ymxr")));
        assertEquals(List.of("square", "square0", "effect0", "effect1", "effects", "align"),
                List.copyOf(blocks("preempt.ymxr")));
        assertEquals(List.of("one", "one0", "effect0", "effects", "align"),
                List.copyOf(blocks("retune.ymxr")));
        assertEquals(List.of("effect1", "effects", "align"),
                List.copyOf(blocks("turrican.ymxr")));
        assertEquals(List.of("square", "square1", "counted", "counted0", "counted1", "counted2",
                "counted3", "several", "effect0", "effect1", "effect2", "effect3", "effects",
                "align"),
                List.copyOf(blocks("counted.ymxr")));
        assertEquals(List.of("envelope", "envelope0", "several", "effect0", "effects", "align"),
                List.copyOf(blocks("envelope-counted.ymxr")));
        assertEquals(List.of("two", "two1", "two3", "three", "three0", "three2", "several",
                "effect0", "effect1", "effect2", "effect3", "effects", "align"),
                List.copyOf(blocks("voices.ymxr")));
    }

    /** The remap of each effect whose mapping column a tune sets, and the
     *  deferred start of each effect whose rows defer a start. */
    @Test
    void theRemapsAndTheDeferredStartsOfTheKitsTunes() throws IOException {
        Set<String> mapped = blocks("mapped.ymxr");
        assertTrue(mapped.containsAll(List.of("map0", "map1", "map2", "map3", "defer2")),
                "mapped.ymxr: " + mapped);
        assertTrue(!mapped.contains("defer0") && !mapped.contains("defer1")
                && !mapped.contains("defer3"), "mapped.ymxr: " + mapped);
        assertEquals(List.of("effect0", "effect3", "effects", "defer0", "defer3", "align"),
                List.copyOf(blocks("deferred.ymxr")));
    }

    /** The lookup instances of a tune: the kind of each source an effect
     *  starts through a transformation, on the effect. */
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

    /** A link keeps the counted kind of the sources a start or a recut
     *  under a cut runs alone (Link.counted): effect 0 starts a source
     *  through a transformation under its whole table, then another under
     *  a cut through the identity, so the link keeps the lookup's general
     *  kind, lk0, and the identity's counted kind, counted0, and leaves out
     *  the lookup's counted kind, lc0, which a cut through the
     *  transformation runs (doc/LINKER.md). */
    @Test
    void aLinkKeepsTheCountedKindOfTheSourcesACutRunsAlone() {
        Set<String> blocks = Link.blocks(List.of(TuneFile.read(cutAlone())));
        assertTrue(blocks.containsAll(List.of("lk0", "counted0", "cut0")), blocks.toString());
        assertTrue(!blocks.contains("lc0") && !blocks.contains("lc"), blocks.toString());
    }

    /** The tune file of that test: effect 0 starts a source through a
     *  transformation under its whole table, then another under a cut
     *  through the identity. ParityTest links it in both trees. */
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

    /** A link keeps {@code several} beside an effect's cut block where a
     *  recut to cut 0 leaves a source on the counted handler, whose
     *  place's reset under cut 0 runs ymxr_widereset, and leaves it out
     *  otherwise (Link.counted): effect 0 starts a marked source of one
     *  column under a cut and recuts it to its whole table, which the
     *  converter writes as a cut 1 to 127; the same file with that cut
     *  column at cut 0 keeps {@code several}. */
    @Test
    void aLinkKeepsSeveralWhereARecutToCutZeroLeavesTheCountedHandler() {
        assertTrue(!Link.blocks(List.of(TuneFile.read(recut(false)))).contains("several"));
        assertTrue(Link.blocks(List.of(TuneFile.read(recut(true)))).contains("several"));
    }

    /** The tune file of that test, its recut at cut 0 where {@code zero}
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
            // effect 0's cut column, the first of the last four (SPEC.md 3.3.5)
            made.columns().column[made.columns().count() - 4][2] = (byte) 0x80;
        }
        return Tune.write(made.columns(), made.sources(), made.rate(), YmToYmxr.UNIT,
                Tune.CHOOSE, Tune.packers(), report, tune.title()).file();
    }

    /** A recut leaves the handler of the one-row kind running, a source of
     *  one column repeating its one row, and moves a source of one row and
     *  several columns to the counted kind of its columns (Link.counted;
     *  68k/player/cut.S, ymxr_recut): effect 0 starts a source of one row
     *  under its whole table and recuts it to that row, which the converter
     *  writes as a cut 1 to 127. The link keeps no counted kind for the
     *  one-row kind, the counted kind of two columns for a row of two and of
     *  three for a row of three. */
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

    /** The tune file of that test: effect 0 starts a source of one row of
     *  that many columns, on R8, setToneA or setVoiceA, and recuts it to its
     *  row. ParityTest links the three in both trees. */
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

    /** A linked SNDH file puts the linked core under the tunes: the file's
     *  core is the link of the carried one, its patched longs aside, and
     *  its subtune table follows it. */
    @Test
    void ymxrSndhLinksTheCoreForTheSet() throws IOException {
        byte[] file = Files.readAllBytes(KIT.resolve("voices.ymxr"));
        Sndh.Options options = new Sndh.Options("voices", null, null, false, false,
                Sndh.Ticks.CHOSEN, Sndh.Asked.CHOSEN, true);
        byte[] sndh = Sndh.of(List.of(file), options);
        int at = Tune.getWord(sndh, 2) + 2;
        byte[] linked = Link.link(Binaries.core(), Pieces.carried(Binaries.CORE),
                Link.blocks(List.of(TuneFile.read(file))));
        assertTrue(linked.length < Binaries.core().length);
        assertArrayEquals(Arrays.copyOf(linked, 28), Arrays.copyOfRange(sndh, at, at + 28));
        assertArrayEquals(Arrays.copyOfRange(linked, 36, linked.length),
                Arrays.copyOfRange(sndh, at + 36, at + linked.length));
        assertEquals(linked.length, Tune.getLong(sndh, at + Sndh.CORE_TABLE_AT));
    }

    /** A set that maps a value links the core with the lookup in: the
     *  file's core is that core linked, and shorter, its three patched
     *  longs aside. */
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
        byte[] linked = Link.link(core, Pieces.carried(binary), Link.blocks(List.of(tune)));
        assertTrue(linked.length < core.length);
        assertEquals(Sndh.CORE_MAP | Sndh.CORE_PCREL | (defers ? Sndh.CORE_DEFER : 0),
                Tune.getWord(sndh, at + 22));
        assertArrayEquals(Arrays.copyOf(linked, 28), Arrays.copyOfRange(sndh, at, at + 28));
        assertArrayEquals(Arrays.copyOfRange(linked, 40, linked.length),
                Arrays.copyOfRange(sndh, at + 40, at + linked.length));
    }

    /** A set that defers a start links the core with the deferred start in:
     *  the file's core is that core linked, and shorter. */
    @Test
    void aSetThatDefersAStartLinksTheCoreWithTheDeferredStart() throws IOException {
        byte[] file = Files.readAllBytes(KIT.resolve("deferred.ymxr"));
        Sndh.Options options = new Sndh.Options("deferred", null, null, false, false,
                Sndh.Ticks.CHOSEN, Sndh.Asked.CHOSEN, true);
        byte[] sndh = Sndh.of(List.of(file), options);
        int at = Tune.getWord(sndh, 2) + 2;
        Binaries.Binary binary = Binaries.binary(false, false, true, true, false);
        byte[] core = Binaries.carried(binary.name());
        byte[] linked = Link.link(core, Pieces.carried(binary),
                Link.blocks(List.of(TuneFile.read(file))));
        assertTrue(linked.length < core.length);
        assertEquals(Sndh.CORE_DEFER | Sndh.CORE_PCREL, Tune.getWord(sndh, at + 22));
        assertArrayEquals(Arrays.copyOfRange(linked, 36, linked.length),
                Arrays.copyOfRange(sndh, at + 36, at + linked.length));
    }

    /** A value that leaves its field is an error of the link. */
    @Test
    void aValuePastItsFieldIsAnError() {
        byte[] core = new byte[8];
        Tune.putWord(core, 4, 0x7FFF);
        Pieces table = new Pieces(List.of(new Pieces.Piece("square_1", 0, 2)), List.of(),
                List.of(), List.of(), List.of(),
                List.of(new Pieces.Field(4, 2, java.util.Map.of("square_1", -1))));
        IllegalArgumentException wrong = assertThrows(IllegalArgumentException.class,
                () -> Link.link(core, table, Set.of()));
        String said = String.valueOf(wrong.getMessage());
        assertTrue(said.contains("the word field at 4"), said);
    }

    /** LINKER.md's tables of the kinds: each handler's bytes in the plain
     *  core and its start's in each effect's frame code, and each lookup
     *  instance's and its loop of init's in the core with the lookup in. */
    @Test
    void theDocumentReadsTheSizesOfTheKinds() throws IOException {
        String doc = Files.readString(Path.of("doc/LINKER.md"));
        java.util.Map<String, Integer> plain = sizes(Pieces.carried(Binaries.CORE));
        for (String kind : Link.KINDS) {
            // a square's and a source of one row's start is a piece of the
            // handler's block in each effect's frame code
            Integer start = plain.get(kind + "0_3");
            assertEquals(List.of("" + plain.get(kind + "0_1"), start == null ? "in `several`" : "" + start),
                    Figures.row(doc, "kind", "`" + kind + "`").subList(0, 2));
        }
        java.util.Map<String, Integer> mapped =
                sizes(Pieces.carried(Binaries.binary(false, false, true, false, true)));
        for (String kind : Link.LOOKUPS) {
            assertEquals(List.of("" + mapped.get(kind + "0_2"), "" + mapped.get(kind + "_1")),
                    Figures.row(doc, "lookup kind", "`" + kind + "`").subList(0, 2));
        }
    }

    /** A figure as the documents write it, a comma between each three
     *  digits in the root locale: under en_NL the default writes 10.144. */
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

    /** LINKER.md's table of the kit: each tune's core, the blocks of the
     *  core it keeps, and the bytes of that core linked for it. */
    @Test
    void theDocumentReadsTheKitsLinkedCores() throws IOException {
        String doc = Files.readString(Path.of("doc/LINKER.md"));
        byte[] core = Binaries.core();
        int least = Link.link(core, Pieces.carried(Binaries.CORE), Set.of()).length;
        assertEquals(List.of(grouped(least), Math.round(100.0 * least / core.length) + "%",
                grouped(core.length - least)), Figures.row(doc, "Plain core", "General sources without effects"));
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
            // a tune that maps a value, cuts a source or copies from frame
            // links from a core with the lookup in
            boolean maps = (tune.effects() & (Columns.MAPS | Columns.CUTS | Columns.COPIES))
                    != 0;
            assertTrue(Link.links(defers, maps), name);
            Binaries.Binary binary = Binaries.binary(false, false, true, defers, maps);
            byte[] carried = Binaries.carried(binary.name());
            Pieces pieces = Pieces.carried(binary);
            Set<String> has = new LinkedHashSet<>();
            for (Pieces.Piece piece : pieces.pieces()) {
                has.add(piece.block());
            }
            List<String> kept = new ArrayList<>(Link.blocks(List.of(tune)));
            kept.retainAll(has);
            byte[] linked = Link.link(carried, pieces, Link.blocks(List.of(tune)));
            String which = maps ? (defers ? "the lookup and the deferred start" : "the lookup")
                    : defers ? "the deferred start" : "plain";
            assertEquals(carried.length, Figures.value(doc, "Core", which, 0));
            assertEquals(List.of(which, kept.isEmpty() ? "none" : String.join(", ", kept),
                    grouped(linked.length)), Figures.row(doc, "tune", "`" + name + "`"));
            if ((tune.effects() & Columns.MAPS) != 0) {
                assertEquals(lookups(carried, pieces, Link.blocks(List.of(tune)), linked.length),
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
            java.util.Map<String, Integer> blocks = new java.util.TreeMap<>();
            sizes(Pieces.carried(cores.get(c))).forEach((piece, size) ->
                    blocks.merge(piece.replaceAll("_\\d+$", ""), size, Integer::sum));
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
