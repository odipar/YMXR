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
 * Tests S, the size of a slot for a subtune on a buffered core (#473,
 * decision 29; BINARIES.md 2.12). The figures of the tools must be those in
 * the core, and S of each tune in the conformance kit must be that of the
 * rig.
 */
class SlotTest {

    private static final Path RMAC = Rmac.path();

    /** An entry of the symbol table: the name, the value in 16 hex digits,
     *  and a type. */
    private static final Pattern SYMBOL = Pattern.compile(
            "\\b([A-Za-z_]\\w*) ([0-9A-F]{16})\\s+[a-z]");

    /** The tunes of the conformance kit, of which the one with a later
     *  version is left out. */
    private static final Path KIT = Path.of("doc/conformance/tunes");

    /** S of each tune of the kit according to the rig, with a line for each
     *  tune and core: the tune, the core, and S with G = 0, 102 and 506. The
     *  rig calculated them from the symbols of the core (test_ymxr.py,
     *  slot_bytes). On the core that the tune needs, init wrote the figure
     *  for G = 0 in the runs of the rig. */
    private static final Path RIG = Path.of("ym/slots/kit.txt");

    /** The values of G for the three columns of {@link #RIG}. */
    private static final int[] GS = {0, 102, 506};

    /** The flags of a buffered core for each name in {@link #RIG}. */
    private static final Map<String, Integer> CORES = Map.of(
            "plain", Sndh.CORE_BUFFERED | Sndh.CORE_PCREL,
            "defer", Sndh.CORE_BUFFERED | Sndh.CORE_PCREL | Sndh.CORE_DEFER,
            "map", Sndh.CORE_BUFFERED | Sndh.CORE_PCREL | Sndh.CORE_MAP,
            "abs-map", Sndh.CORE_BUFFERED | Sndh.CORE_MAP,
            "defer-map", Sndh.CORE_BUFFERED | Sndh.CORE_PCREL | Sndh.CORE_DEFER
                    | Sndh.CORE_MAP,
            "abs-defer-map", Sndh.CORE_BUFFERED | Sndh.CORE_DEFER | Sndh.CORE_MAP);

    /** S of each tune of the kit on six buffered cores with three values of G
     *  must be that of the rig. It follows from the byte with the effects and
     *  byte 10 in the bound tune. */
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
     * The figures for S of each buffered core must be those in the core: the
     * constants {@code SB_FRAME}, {@code SB_END}, {@code SB_SYNC},
     * {@code SB_CLAIMS}, {@code FX_COPY} and {@code FX_NEAR}, and the 16
     * words at {@code ymxr_sbe}. A core with deferred starts has one size,
     * {@code SLOT_ROWS}. The test reads them from a listing of each of the
     * thirty-two cores. The sources are those in 68k, or in the directory in
     * the environment variable {@code YMXR_SLOTS_68K}. The test is skipped if
     * a core without deferred starts does not have {@code ymxr_sbe}, as in a
     * release before decision 29.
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
            int flags = Tune.getWord(code, Sndh.CORE_FLAGS_AT);
            if ((flags & Sndh.CORE_DEFER) != 0) {
                assertEquals(Sndh.SLOT_ROWS, equate(symbols, "SLOT_ROWS", binary), binary.name());
                cores++;
                continue;
            }
            Assumptions.assumeTrue(symbols.containsKey("ymxr_sbe"), root
                    + ": the core has no ymxr_sbe, a core before #473, decision 29");
            int sbe = equate(symbols, "ymxr_sbe", binary);
            int[] words = new int[16];
            for (int i = 0; i < words.length; i++) {
                words[i] = Tune.getWord(code, sbe + 2 * i);
            }
            assertArrayEquals(Sndh.longest(flags), words, binary.name() + ": ymxr_sbe");
            assertEquals(Sndh.SLOT_FRAME, equate(symbols, "SB_FRAME", binary), binary.name());
            assertEquals(Sndh.SLOT_END, equate(symbols, "SB_END", binary), binary.name());
            assertEquals(Sndh.SLOT_SYNC, equate(symbols, "SB_SYNC", binary), binary.name());
            assertEquals(Sndh.SLOT_CLAIMS, equate(symbols, "SB_CLAIMS", binary), binary.name());
            assertEquals((flags & Sndh.CORE_MAP) != 0 ? Sndh.SLOT_COPY : 0,
                    equate(symbols, "FX_COPY", binary), binary.name());
            assertEquals(Sndh.SLOT_NEAR, equate(symbols, "FX_NEAR", binary), binary.name());
            cores++;
        }
        assertEquals(32, cores, "the buffered cores");
    }

    /** The columns of the table in BINARIES.md 2.12 with the longest path of
     *  an effect, by the flags of their cores. */
    private static final List<Integer> COLUMNS = List.of(
            Sndh.CORE_BUFFERED | Sndh.CORE_PCREL,
            Sndh.CORE_BUFFERED | Sndh.CORE_PCREL | Sndh.CORE_MAP,
            Sndh.CORE_BUFFERED | Sndh.CORE_MAP);

    /** S in BINARIES.md 2.12 must be calculated as in the tools: the terms of
     *  its steps, and the table with the longest path of an effect, with a
     *  row for each i and a column for each core. */
    @Test
    void binariesMdDefinesTheSlotOfTheTools() throws IOException {
        String text = Files.readString(Path.of("doc/BINARIES.md"), StandardCharsets.UTF_8);
        assertEquals(Sndh.SLOT_FRAME, Figures.value(text, "Slot component", "Frame", 0));
        assertEquals(Sndh.SLOT_SYNC, Figures.value(text, "Slot component", "Sync", 0));
        assertEquals(Sndh.SLOT_CLAIMS, Figures.value(text, "Slot component", "Claims", 0));
        assertEquals(Sndh.SLOT_COPY, Figures.value(text, "Slot component", "Copy from frame", 0));
        assertEquals(Sndh.SLOT_NEAR, Figures.value(text, "Slot component", "Near event", 0));
        assertEquals(Sndh.SLOT_END, Figures.value(text, "Slot component", "End", 0));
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

    /** {@code FRAME_MAX} of each buffered core must be the largest possible
     *  S: with four effects at row 15, a sync of a voice, a claim list, copy
     *  from frame, and G other than 0 (BINARIES.md 2.12). */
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

    /** The constant {@code name} in the symbols of a core. */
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

    /** The core from the sources in {@code root}, assembled as in the build,
     *  with its symbols in {@code symbols}. */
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
