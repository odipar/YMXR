package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/**
 * S, the bytes of a slot of a subtune on a buffered core (#473, decision
 * 29; BINARIES.md 2.12): the figures of the tools against the core's
 * words, and S of each tune of the kit against the rig's figure.
 */
class SlotTest {

    private static final Path RMAC = Path.of("rmac");

    /** A symbol table entry: the name, its value in 16 hex digits, a type. */
    private static final Pattern SYMBOL = Pattern.compile(
            "\\b([A-Za-z_]\\w*) ([0-9A-F]{16})\\s+[a-z]");

    /** The kit: the tunes of the conformance kit, the one of a later
     *  version aside. */
    private static final Path KIT = Path.of("doc/conformance/tunes");

    /** The rig's S of each tune of the kit, a line a tune and core: the
     *  tune, the core, and S at G 0, 102 and 506, as the rig of #473
     *  computes it from the core's symbols (test_ymxr.py, slot_bytes). On
     *  the core each tune needs, the figure at G 0 is the one init wrote
     *  in the rig's runs. */
    private static final Path RIG = Path.of("ym/slots/kit.txt");

    /** The G of the three columns of {@link #RIG}. */
    private static final int[] GS = {0, 102, 506};

    /** The flags word of a buffered core of each name in {@link #RIG}. */
    private static final Map<String, Integer> CORES = Map.of(
            "plain", Sndh.CORE_BUFFERED | Sndh.CORE_PCREL,
            "defer", Sndh.CORE_BUFFERED | Sndh.CORE_PCREL | Sndh.CORE_DEFER,
            "map", Sndh.CORE_BUFFERED | Sndh.CORE_PCREL | Sndh.CORE_MAP,
            "abs-map", Sndh.CORE_BUFFERED | Sndh.CORE_MAP,
            "defer-map", Sndh.CORE_BUFFERED | Sndh.CORE_PCREL | Sndh.CORE_DEFER
                    | Sndh.CORE_MAP,
            "abs-defer-map", Sndh.CORE_BUFFERED | Sndh.CORE_DEFER | Sndh.CORE_MAP);

    /** S of each tune of the kit on six buffered cores at three G is the
     *  rig's figure, from the effects byte and byte 10 of its bound
     *  tune. */
    @Test
    void theSlotOfEachTuneOfTheKitIsTheRigs() throws IOException {
        Map<String, byte[]> bound = new HashMap<>();
        for (Path tune : kit()) {
            bound.put(tune.getFileName().toString(), Bound.of(Files.readAllBytes(tune)));
        }
        TreeSet<String> read = new TreeSet<>();
        for (String line : Files.readAllLines(RIG, StandardCharsets.UTF_8)) {
            String[] fields = line.split(" ");
            byte[] tune = Objects.requireNonNull(bound.get(fields[0]),
                    "a tune of the rig outside the kit: " + fields[0]);
            int flags = Objects.requireNonNull(CORES.get(fields[1]), fields[1]);
            for (int i = 0; i < GS.length; i++) {
                assertEquals(Integer.parseInt(fields[2 + i]),
                        Sndh.slot(flags, tune[8] & 0xFF, tune[Bound.SYNC_AT] & 0xFF, GS[i]),
                        fields[0] + " on the " + fields[1] + " core at G " + GS[i]);
            }
            read.add(fields[0] + " " + fields[1]);
        }
        assertEquals(bound.size() * CORES.size(), read.size(),
                "a line a tune of the kit and core");
    }

    /**
     * The figures of S of each buffered core are the core's: its equates
     * {@code SB_FRAME}, {@code SB_END}, {@code LOAD_BS}, {@code SB_SYNC},
     * {@code SB_CLAIMS}, {@code FX_COPY} and {@code FX_NEAR}, and the 16 words at
     * {@code ymxr_sbe}, read from a listing of each of the thirty-two
     * buffered cores. The sources are those under 68k, or under the folder
     * the environment variable {@code YMXR_SLOTS_68K} names; a source
     * without {@code ymxr_sbe}, a core of a release before decision 29,
     * skips the test.
     */
    @Test
    void theFiguresOfEachBufferedCoreAreTheCores() throws IOException {
        String named = System.getenv("YMXR_SLOTS_68K");
        Path root = Path.of(named == null ? "68k" : named);
        int cores = 0;
        for (Binaries.Binary binary : Binaries.all()) {
            if (!binary.defines().contains("-dYMXR_BUFFERED=1")) {
                continue;
            }
            Map<String, Long> symbols = new HashMap<>();
            byte[] code = assembled(root, binary, symbols);
            Assumptions.assumeTrue(symbols.containsKey("ymxr_sbe"), root
                    + ": the core has no ymxr_sbe, a core before #473, decision 29");
            int flags = Tune.getWord(code, Sndh.CORE_FLAGS_AT);
            int sbe = equate(symbols, "ymxr_sbe", binary);
            int[] words = new int[16];
            for (int i = 0; i < words.length; i++) {
                words[i] = Tune.getWord(code, sbe + 2 * i);
            }
            assertArrayEquals(Sndh.longest(flags), words, binary.name() + ": ymxr_sbe");
            int monitor = equate(symbols, "LOAD_BS", binary);
            assertEquals((flags & Sndh.CORE_MONITOR) != 0 ? Sndh.SLOT_MONITOR : 0, monitor,
                    binary.name());
            assertEquals(Sndh.SLOT_FRAME + monitor, equate(symbols, "SB_FRAME", binary),
                    binary.name());
            assertEquals(Sndh.SLOT_END + monitor, equate(symbols, "SB_END", binary),
                    binary.name());
            assertEquals(Sndh.SLOT_SYNC, equate(symbols, "SB_SYNC", binary), binary.name());
            assertEquals(Sndh.SLOT_CLAIMS, equate(symbols, "SB_CLAIMS", binary), binary.name());
            assertEquals((flags & Sndh.CORE_MAP) != 0 ? Sndh.SLOT_COPY : 0,
                    equate(symbols, "FX_COPY", binary), binary.name());
            assertEquals(Sndh.SLOT_NEAR, equate(symbols, "FX_NEAR", binary), binary.name());
            cores++;
        }
        assertEquals(32, cores, "the buffered cores");
    }

    /** The columns of the table of BINARIES.md 2.12, the longest path of
     *  an effect, by the flags word of their cores. */
    private static final List<Integer> COLUMNS = List.of(
            Sndh.CORE_BUFFERED | Sndh.CORE_PCREL,
            Sndh.CORE_BUFFERED | Sndh.CORE_PCREL | Sndh.CORE_DEFER,
            Sndh.CORE_BUFFERED | Sndh.CORE_PCREL | Sndh.CORE_MAP,
            Sndh.CORE_BUFFERED | Sndh.CORE_MAP,
            Sndh.CORE_BUFFERED | Sndh.CORE_PCREL | Sndh.CORE_DEFER | Sndh.CORE_MAP,
            Sndh.CORE_BUFFERED | Sndh.CORE_DEFER | Sndh.CORE_MAP);

    /** BINARIES.md 2.12 defines S as the tools compute it: the terms of
     *  its steps, and the table of the longest path of an effect, row i
     *  and a column a core. */
    @Test
    void binariesMdDefinesTheSlotOfTheTools() throws IOException {
        String text = Files.readString(Path.of("doc/BINARIES.md"), StandardCharsets.UTF_8);
        assertEquals(Sndh.SLOT_FRAME, Figures.value(text, "Slot component", "Frame", 0));
        assertEquals(Sndh.SLOT_SYNC, Figures.value(text, "Slot component", "Sync", 0));
        assertEquals(Sndh.SLOT_CLAIMS, Figures.value(text, "Slot component", "Claims", 0));
        assertEquals(Sndh.SLOT_COPY, Figures.value(text, "Slot component", "Copy from frame", 0));
        assertEquals(Sndh.SLOT_NEAR, Figures.value(text, "Slot component", "Near event", 0));
        assertEquals(Sndh.SLOT_END, Figures.value(text, "Slot component", "End", 0));
        assertEquals(Sndh.SLOT_MONITOR, Figures.value(text, "Slot component", "Raster monitor", 0));
        assertEquals(38, Figures.value(text, "Monitor field", "Frame ticks", 0));
        assertEquals(Sndh.SLOT_MONITOR, Figures.value(text, "Monitor field", "Frame ticks", 1));
        assertEquals(38 + Sndh.SLOT_MONITOR, Figures.value(text, "Monitor field", "Code", 0));
        int at = text.indexOf("\n| i | without the lookup |");
        assertTrue(at >= 0, "BINARIES.md 2.12 has the table of the longest path");
        String[] lines = text.substring(at + 1).split("\n");
        for (int i = 0; i < 16; i++) {
            String[] cells = lines[2 + i].substring(1, lines[2 + i].length() - 1).split("\\|");
            assertEquals(i, Integer.parseInt(cells[0].trim()), "row " + i);
            for (int c = 0; c < COLUMNS.size(); c++) {
                assertEquals(Sndh.longest(COLUMNS.get(c))[i], Integer.parseInt(cells[1 + c].trim()),
                        "BINARIES.md 2.12, row " + i + ", column " + (c + 1));
            }
        }
    }

    /** {@code FRAME_MAX} of each buffered core of the tree is the
     *  largest S: four effects at row 15, a sync of a voice, a claim list,
     *  copy from frame and G other than 0 (BINARIES.md 2.12). */
    @Test
    void frameMaxIsTheLargestSlot() {
        int cores = 0;
        for (Binaries.Binary binary : Binaries.all()) {
            if (!binary.defines().contains("-dYMXR_BUFFERED=1")) {
                continue;
            }
            byte[] core = Binaries.carried(binary.name());
            int flags = Tune.getWord(core, Sndh.CORE_FLAGS_AT);
            assertEquals(Tune.getWord(core, Sndh.frameAt(flags)),
                    Sndh.slot(flags, 0xFF, 0xA0, 1), binary.name());
            cores++;
        }
        assertEquals(32, cores, "the buffered cores");
    }

    /** The equate {@code name} of a core's symbols. */
    private static int equate(Map<String, Long> symbols, String name, Binaries.Binary binary) {
        return Objects.requireNonNull(symbols.get(name), binary.name() + ": no " + name)
                .intValue();
    }

    /** The tune files of the kit. */
    private static List<Path> kit() throws IOException {
        try (Stream<Path> all = Files.list(KIT)) {
            return all.filter(p -> p.getFileName().toString().endsWith(".ymxr")
                    && !p.getFileName().toString().equals("wrong-version.ymxr"))
                    .sorted().toList();
        }
    }

    /** The core assembled from the sources under {@code root} as the
     *  build assembles it, its symbols into {@code symbols}. */
    private static byte[] assembled(Path root, Binaries.Binary binary,
                                    Map<String, Long> symbols) throws IOException {
        Path work = Files.createTempDirectory("ymxrslot");
        try {
            Path list = work.resolve("core.lst");
            Path bin = work.resolve("core.bin");
            List<String> command = new ArrayList<>(List.of(RMAC.toString(), "-m68000", "-fr",
                    "-i" + root));
            command.addAll(binary.defines());
            command.add("-l" + list);
            command.add("-o");
            command.add(bin.toString());
            command.add(root.resolve(binary.source()).toString());
            Process run = new ProcessBuilder(command).redirectErrorStream(true).start();
            String said = new String(run.getInputStream().readAllBytes(),
                    StandardCharsets.UTF_8);
            assertEquals(0, run.waitFor(), binary.name() + ": " + said);
            Matcher symbol = SYMBOL.matcher(Files.readString(list, StandardCharsets.ISO_8859_1));
            while (symbol.find()) {
                symbols.put(symbol.group(1), Long.parseUnsignedLong(symbol.group(2), 16));
            }
            return Files.readAllBytes(bin);
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(stopped);
        } finally {
            try (Stream<Path> tree = Files.walk(work)) {
                for (Path path : tree.sorted(Comparator.reverseOrder()).toList()) {
                    Files.deleteIfExists(path);
                }
            }
        }
    }
}
