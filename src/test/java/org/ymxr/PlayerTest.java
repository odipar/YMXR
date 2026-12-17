package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * The player's equates against the bound tune's constants: the bound
 * tune's offsets, its version and the column count appear in both, and
 * this fails where the two differ. The tune file's constants are checked
 * against SPEC.md 3.3, and the bound tune against the file it is bound
 * from.
 */
final class PlayerTest {

    private static final Path PLAYER = Path.of("68k/YMXR.S");

    /** A line that includes a file, and the file's path under 68k. */
    private static final Pattern INCLUDE = Pattern.compile("^\\s+\\.include\\s+\"([^\"]+)\"");

    private static final Path BINARIES = Path.of("doc/BINARIES.md");

    /**
     * The player's source as rmac reads it: each {@code .include} line
     * replaced by the lines of the file it includes, under {@code 68k}.
     */
    static String source() throws IOException {
        return expanded(PLAYER);
    }

    private static String expanded(Path file) throws IOException {
        StringBuilder out = new StringBuilder();
        for (String line : Files.readAllLines(file)) {
            Matcher include = INCLUDE.matcher(line);
            if (include.find()) {
                out.append(expanded(PLAYER.resolveSibling(include.group(1))));
            } else {
                out.append(line).append('\n');
            }
        }
        return out.toString();
    }

    /**
     * Player equates for the build without deferred-start or lookup
     * support.
     */
    static Map<String, Integer> equates() throws IOException {
        return equates(false, false);
    }

    /**
     * Read player equates for the selected deferred and lookup
     * switches, in a core that claims at init.
     */
    /**
     * Read player equates for the selected deferred and lookup switches.
     * Follow the active YMXR_PCREL branch, whose default is 1, and the
     * raster monitor's; scan both sides of unrelated conditions
     * (68k/YMXR.S). An equate is a number, or a sum of numbers and of
     * equates read above it.
     */
    static Map<String, Integer> equates(boolean defer, boolean map) throws IOException {
        return equates(defer, map, false);
    }

    /** The equates with the raster monitor in or out. */
    static Map<String, Integer> equates(boolean defer, boolean map, boolean monitor)
            throws IOException {
        Map<String, Integer> switches = Map.of("YMXR_PCREL", 1, "YMXR_DEFER", defer ? 1 : 0,
                "YMXR_MAP", map ? 1 : 0, "YMXR_PERF", monitor ? 1 : 0);
        Map<String, Integer> out = new HashMap<>();
        // a number alone: CELL_SIZE-2 opens with two hexadecimal digits
        // and is an expression
        Pattern equate = Pattern.compile("^(\\w+)\\s+equ\\s+(\\$[0-9A-Fa-f]+|\\d+)\\s*(;|$)");
        Pattern sum = Pattern.compile("^(\\w+)\\s+equ\\s+"
                + "((?:[A-Z_][A-Z0-9_]*|\\d+)(?:\\+(?:[A-Z_][A-Z0-9_]*|\\d+))*)\\s*(;|$)");
        Pattern on = Pattern.compile("^\\.if\\s+(\\w+)(?:=(\\d+))?\\s*(?:;.*)?$");
        // a block a switch decides: whether the assembly reads its first
        // branch, empty for a block on another condition
        Deque<Optional<Boolean>> blocks = new ArrayDeque<>();
        Deque<Boolean> second = new ArrayDeque<>();
        for (String line : source().split("\n")) {
            String said = line.trim();
            if (said.startsWith(".if")) {
                Matcher m = on.matcher(said);
                Integer value = m.matches() ? switches.get(m.group(1)) : null;
                blocks.push(value == null ? Optional.empty() : Optional.of(m.group(2) == null
                        ? value != 0 : value == Integer.parseInt(m.group(2))));
                second.push(false);
                continue;
            }
            if (said.startsWith(".else")) {
                second.pop();
                second.push(true);
                continue;
            }
            if (said.startsWith(".endif")) {
                blocks.pop();
                second.pop();
                continue;
            }
            boolean read = true;
            Iterator<Boolean> branch = second.iterator();
            for (Optional<Boolean> block : blocks) {
                boolean other = branch.next();
                read &= block.isEmpty() || block.get() != other;
            }
            Matcher m = equate.matcher(line);
            if (read && m.find()) {
                String value = m.group(2);
                out.put(m.group(1), value.startsWith("$")
                        ? (int) Long.parseLong(value.substring(1), 16)
                        : Integer.parseInt(value));
                continue;
            }
            Matcher s = sum.matcher(line);
            if (read && s.find()) {
                int total = 0;
                boolean known = true;
                for (String term : s.group(2).split("\\+")) {
                    Integer one = Character.isDigit(term.charAt(0)) ? Integer.valueOf(term)
                            : out.get(term);
                    known &= one != null;
                    total += one == null ? 0 : one;
                }
                if (known) {
                    out.put(s.group(1), total);
                }
            }
        }
        return out;
    }

    /**
     * The offset rows of one section of BINARIES.md, keyed by the row's
     * text: the first table under that heading, which opens
     * {@code | offset | bytes | what it is |}. Three sections define a
     * layout
     * and each names its fields the same way, so one reader serves all
     * three.
     */
    private static Map<String, Integer> layout(String said, String section) {
        int at = said.indexOf("## " + section);
        assertTrue(at >= 0, "BINARIES.md has no section " + section);
        int table = said.indexOf("| offset | bytes | what it is |", at);
        assertTrue(table >= 0, section + " has no layout");
        Map<String, Integer> out = new LinkedHashMap<>();
        Pattern cells = Pattern.compile("^\\| (\\d+) \\| [^|]+ \\| ([^|]+) \\|$");
        for (String line : said.substring(table).split("\n")) {
            if (!line.startsWith("|")) {
                break;
            }
            Matcher row = cells.matcher(line);
            if (row.matches()) {
                out.put(row.group(2).trim(), Integer.parseInt(row.group(1)));
            }
        }
        assertTrue(out.size() >= 8, () -> section + " read as " + out.size() + " rows");
        return out;
    }

    /** The bit numbers of the flags table under one section, by what sets
     *  them, where the table has {@code bits} rows. */
    private static Map<String, Integer> flags(String said, String section, int bits) {
        int at = said.indexOf("## " + section);
        assertTrue(at >= 0, "BINARIES.md has no section " + section);
        int table = said.indexOf("The flags word:", at);
        assertTrue(table >= 0, section + " has no flags word");
        Map<String, Integer> out = new LinkedHashMap<>();
        Pattern cells = Pattern.compile("^\\| (\\d+) \\| ([^|]+) \\| [^|]+ \\|$");
        for (String line : said.substring(table).split("\n")) {
            Matcher row = cells.matcher(line);
            if (row.matches()) {
                out.put(row.group(2).trim(), Integer.parseInt(row.group(1)));
            } else if (!out.isEmpty() && !line.startsWith("|")) {
                break;
            }
        }
        assertTrue(out.size() == bits,
                () -> section + "'s flags word read as " + out.size() + " bits");
        return out;
    }

    /** The one row of a table whose text opens with those words. */
    private static Map.Entry<String, Integer> row(Map<String, Integer> table, String opens) {
        for (Map.Entry<String, Integer> one : table.entrySet()) {
            if (one.getKey().startsWith(opens)) {
                return one;
            }
        }
        throw new AssertionError("no row opens \"" + opens + "\", of " + table.keySet());
    }

    /** The version a layout table of that section reads: the figure after
     *  "the descriptor's version," in its row. */
    private static int version(String binaries, String section) {
        int at = binaries.indexOf("## " + section);
        assertTrue(at >= 0, "BINARIES.md has no section " + section);
        Matcher said = Pattern.compile("the descriptor's version, (\\d+)").matcher(binaries);
        assertTrue(said.find(at), section + " has no version row");
        return Integer.parseInt(said.group(1));
    }

    /**
     * Compare bound-layout fields in BINARIES.md, player equates and
     * binder constants. Version 10 places the block pointer at 24, read
     * as TF_TRANS, and the source index after it.
     */
    @Test
    void theBoundTuneIsLaidOutAsBinariesDefines() throws IOException {
        Map<String, Integer> said = layout(Files.readString(BINARIES), "1. The bound tune");
        Map<String, Integer> e = equates();
        Map<String, Integer> mapped = equates(false, true);
        assertEquals(0, row(said, "`YMXB`").getValue(), "the magic comes first");
        assertEquals(e.get("TF_VERSION"), row(said, "the version").getValue());
        assertEquals(e.get("TF_RATE"), row(said, "the frame rate").getValue());
        assertEquals(e.get("TF_EFFECTS"), row(said, "effects used").getValue());
        assertEquals(e.get("TF_SOURCES"), row(said, "`S`, the source count").getValue());
        assertEquals(Bound.STATE_AT, row(said, "the state block's bytes").getValue());
        assertEquals(Bound.IMAGE_AT, row(said, "where the image begins").getValue());
        assertEquals(Bound.TABLE_AT, row(said, "where this tune's table is").getValue());
        assertEquals(Bound.INDEX_AT, row(said, "the source index").getValue());
        assertEquals(e.get("TF_INDEX"), row(said, "the source index").getValue());
        int block = row(said, "in version 10, where the transformation block begins").getValue();
        assertEquals(Bound.TRANSFORMATIONS_AT, block);
        assertEquals(mapped.get("TF_TRANS"), block, "the player's long of the block");
        assertEquals(Objects.requireNonNull(mapped.get("TF_TRANS")) + 4,
                row(said, "in version 10, the source index").getValue(),
                "the index follows the block's long");
        assertEquals(Bound.indexAt(Tune.VERSION),
                row(said, "in version 10, the source index").getValue());
        assertEquals(e.get("TF_INDEX"), mapped.get("TF_INDEX"),
                "the player reads the index 4 bytes past TF_INDEX in version 10");
        Matcher version = Pattern.compile("\\$([0-9A-Fa-f]+)")
                .matcher(row(said, "the version").getKey());
        assertTrue(version.find(), "the version row has no version");
        assertEquals(Tune.UNMAPPED, Integer.parseInt(version.group(1), 16),
                "BINARIES.md 1 has another version than the binder writes");
        assertTrue(version.find(), "the version row has no version of a tune that maps");
        assertEquals(Tune.VERSION, Integer.parseInt(version.group(1), 16),
                "BINARIES.md 1 has another version of a tune that maps a value");
    }

    /**
     * The SNDH core's descriptor and its flags word as BINARIES.md 2
     * defines them, against the packager that writes them.
     */
    @Test
    void theSndhCoreIsLaidOutAsBinariesDefines() throws IOException {
        String binaries = Files.readString(BINARIES);
        Map<String, Integer> said = layout(binaries, "2. The SNDH core");
        assertEquals(Sndh.CORE_MAGIC_AT, row(said, "`YMXS`").getValue());
        assertEquals(Sndh.CORE_VERSION_AT, row(said, "the descriptor's version").getValue());
        assertEquals(Sndh.CORE_READS_AT, row(said, "the highest bound tune version").getValue());
        assertEquals(Sndh.CORE_FIXED_AT, row(said, "`YMXR_FIXED`").getValue());
        assertEquals(Sndh.CORE_FLAGS_AT, row(said, "flags").getValue());
        assertEquals(Sndh.CORE_VERSION, version(binaries, "2. The SNDH core"),
                "2.2 reads the version the tool writes");
        assertEquals(Sndh.CORE_STATE_AT, row(said, "where the core's state byte").getValue());
        assertEquals(Sndh.CORE_TABLE_AT, row(said, "the subtune table").getValue());
        assertEquals(Sndh.CORE_WORK_AT, row(said, "the workspace").getValue());
        assertEquals(Sndh.CORE_HANDLERS_AT, row(said, "where the handlers begin").getValue());
        Map<String, Integer> bits = flags(binaries, "2. The SNDH core", 8);
        assertEquals(Sndh.CORE_MONITOR, 1 << row(bits, "the player's raster monitor").getValue());
        assertEquals(Sndh.CORE_LEAN, 1 << row(bits, "the lean tick").getValue());
        assertEquals(Sndh.CORE_PCREL,
                1 << row(bits, "the row read through the program counter").getValue());
        assertEquals(Sndh.CORE_DEFER, 1 << row(bits, "the deferred start").getValue());
        assertEquals(Sndh.CORE_MAP, 1 << row(bits, "the lookup").getValue());
        assertEquals(Sndh.CORE_LAZY,
                1 << row(bits, "0 in every core of this release").getValue());
        assertEquals(Sndh.CORE_CALLBACKS, 1 << row(bits, "callbacks").getValue());
        assertEquals(Sndh.CORE_BUFFERED,
                1 << row(bits, "the ring (`YMXR_BUFFERED=1`").getValue());
    }

    /**
     * Compare core-version and workspace figures in BINARIES.md with
     * equates for all combinations of deferred and lookup support, the
     * bytes of the claims block, and the minimum and maximum workspace
     * over the two switches.
     */
    @Test
    void theCoresFiguresAreThePlayers() throws IOException {
        String binaries = Files.readString(BINARIES);
        Map<String, Integer> said = layout(binaries, "2. The SNDH core");
        List<Integer> reads = figures(row(said, "the highest bound tune version").getKey());
        assertEquals(List.of(equates(false, false).get("YMXR_VERSION"),
                equates(false, true).get("YMXR_VERSION")), reads, "2.2's versions");
        assertEquals(List.of(Tune.UNMAPPED, Tune.CUT), reads);
        List<Integer> fixed = new java.util.ArrayList<>();
        for (boolean[] one : new boolean[][] {{false, false}, {true, false}, {false, true},
                {true, true}}) {
            fixed.add(Objects.requireNonNull(equates(one[0], one[1]).get("YMXR_FIXED")));
        }
        Map<String, Integer> monitor = equates(false, false, true);
        int more = Objects.requireNonNull(monitor.get("YMXR_FIXED")) - fixed.get(0);
        int slot = Objects.requireNonNull(monitor.get("LOAD_BS"));
        for (int one = 1; one < 4; one++) {
            assertEquals(more + fixed.get(one),
                    equates((one & 1) != 0, one > 1, true).get("YMXR_FIXED"),
                    "each workspace with the raster monitor in");
        }
        int buffered = more + 2 * slot;
        assertTrue(binaries.contains("With the raster monitor in, each is " + more
                + " bytes more, and " + buffered + " more in a buffered core"),
                "2.2's workspace with the raster monitor");
        assertTrue(binaries.replaceAll("\\s+", " ").contains("and " + more + " and " + buffered
                + " more with the raster monitor in (2.2)"), "5.2's workspace with it");
        assertEquals(2, binaries.split("; " + slot
                + " more with the raster monitor in \\|", -1).length - 1, "2.2's FRAME_MAX with it");
        List<Integer> read = new java.util.ArrayList<>(fixed);
        read.add(equates(false, false).get("CL_SIZE"));
        assertEquals(read, figures(row(said, "`YMXR_FIXED`").getKey()
                        .split("In a buffered core")[0]),
                "2.2's workspace without the two switches, with each and with both, and the"
                        + " bytes of the claims block");
        Matcher host = Pattern.compile("`YMXR_FIXED` bytes, ([\\d,]+) to ([\\d,]+) by the"
                + " player's switches").matcher(binaries.replaceAll("\\s+", " "));
        assertTrue(host.find(), "BINARIES.md 5.2 has no workspace");
        assertEquals(List.of(java.util.Collections.min(fixed), java.util.Collections.max(fixed)),
                List.of(Integer.parseInt(host.group(1).replace(",", "")),
                        Integer.parseInt(host.group(2).replace(",", ""))),
                "5.2's least and most workspace");
    }

    /** The figures of a text, in order, each read with its commas, and
     *  a section cited in parentheses left out. */
    private static List<Integer> figures(String text) {
        List<Integer> out = new java.util.ArrayList<>();
        Matcher figure = Pattern.compile("\\d[\\d,]*\\d|\\d")
                .matcher(text.replaceAll("\\([^)]*\\)", ""));
        while (figure.find()) {
            out.add(Integer.parseInt(figure.group().replace(",", "")));
        }
        return out;
    }

    /**
     * The program stub's descriptor and its flags word as BINARIES.md 4
     * defines them, against the tool that patches them.
     */
    @Test
    void theProgramStubIsLaidOutAsBinariesDefines() throws IOException {
        String binaries = Files.readString(BINARIES);
        Map<String, Integer> said = layout(binaries, "4. The program stub");
        assertEquals(Prg.STUB_MAGIC_AT, row(said, "`YMXT`").getValue());
        Map.Entry<String, Integer> version = row(said, "the descriptor's version");
        assertEquals(Prg.STUB_VERSION_AT, version.getValue());
        assertEquals(List.of(Prg.STUB_VERSION, Prg.MIXED_STUB_VERSION), figures(version.getKey()),
                "4.2 lists the two versions the tool writes");
        assertEquals(Prg.STUB_SUBTUNES_AT, row(said, "the subtunes").getValue());
        assertEquals(Prg.STUB_FLAGS_AT, row(said, "flags").getValue());
        assertEquals(Prg.STUB_RATE_AT, row(said, "the callback rate").getValue());
        assertEquals(Prg.STUB_ROWS_AT, row(said, "the rows to play").getValue());
        assertEquals(Prg.STUB_CORE_AT, row(said, "the core's offset").getValue());
        assertEquals(Prg.STUB_PRESCALER_AT, row(said, "the prescaler").getValue());
        assertEquals(Prg.STUB_COUNT_AT, row(said, "the timer's count").getValue());
        assertEquals(Prg.STUB_TICKS_AT, row(said, "the timer's rate").getValue());
        assertEquals(Prg.STUB_RING_AT, row(said, "the ring's bytes").getValue());
        assertEquals(Prg.STUB_LENGTH_AT, row(said, "the frame's length").getValue());
        Map<String, Integer> bits = flags(binaries, "4. The program stub", 5);
        assertEquals(Prg.FLAG_VBL, 1 << row(bits, "the VBL is asked for").getValue());
        assertEquals(Prg.FLAG_PAL, 1 << row(bits, "`-pal` is passed").getValue());
        assertEquals(Prg.FLAG_FILL, 1 << row(bits, "the file's core is buffered").getValue());
        assertEquals(Prg.FLAG_TIMER_D, 1 << row(bits, "the `FLAG` letters contain `c`")
                .getValue());
    }

    @Test
    void thePlayerReadsTheBoundTune() throws IOException {
        Map<String, Integer> e = equates();
        assertTrue(e.size() > 20, "the player's equates read as " + e.size());
        assertEquals(java.nio.ByteBuffer.wrap(Bound.MAGIC).getInt(), e.get("YMXR_MAGIC"),
                "the player's magic is the bound tune's");
        // Version 9 has its source index at 24. Version 10 adds the block
        // pointer at 24 and the source index after it, and version 11 the
        // cut index at 28 and the source index after it; the player reads
        // the column count off the table's header (BINARIES.md 1.2; SPEC.md
        // 3.3.5).
        for (boolean defer : new boolean[] {false, true}) {
            Map<String, Integer> plain = equates(defer, false);
            Map<String, Integer> mapped = equates(defer, true);
            assertEquals(Tune.UNMAPPED, plain.get("YMXR_VERSION"),
                    "the version the player reads (SPEC.md 3.3.5)");
            assertEquals(Bound.indexAt(Tune.UNMAPPED), plain.get("TF_INDEX"));
            assertTrue(!plain.containsKey("TF_TRANS"), "TF_TRANS without the lookup");
            assertEquals(Tune.CUT, mapped.get("YMXR_VERSION"),
                    "the version the player with the lookup reads");
            assertEquals(Bound.TRANSFORMATIONS_AT, mapped.get("TF_TRANS"));
            assertEquals(Bound.indexAt(Tune.VERSION),
                    Objects.requireNonNull(mapped.get("TF_TRANS")) + 4,
                    "the index of version 10 follows the block's long");
            assertEquals(Bound.CUTS_AT, mapped.get("TF_CUTS"));
            assertEquals(Bound.indexAt(Tune.CUT),
                    Objects.requireNonNull(mapped.get("TF_CUTS")) + 4,
                    "the index of version 11 follows the cut index's long");
            assertEquals(Bound.indexAt(Tune.UNMAPPED), mapped.get("TF_INDEX"),
                    "versions 7 to 9 on the player with the lookup");
        }
        assertEquals(Tune.FRAME_RATE_AT, e.get("TF_RATE"));
        assertEquals(Tune.EFFECTS_AT, e.get("TF_EFFECTS"));
        assertEquals(Tune.COUNT_AT, e.get("TF_SOURCES"));
        assertEquals(Bound.STATE_AT, e.get("TF_STATE"));
        assertEquals(Bound.IMAGE_AT, e.get("TF_IMAGE"));
        assertEquals(Bound.TABLE_AT, e.get("TF_TABLE"));
        assertEquals(Bound.INDEX_AT, e.get("TF_INDEX"));
        assertEquals(Bound.FORMAT_AT, e.get("IM_FORMAT"));
        assertEquals(Columns.EFFECT, 14);
        assertEquals(Tune.REACH, 32767, "a 16-bit displacement's reach");
    }

    /** The rows of performance.md's lean table, and the cycles the level
     *  drop adds to each: 16 on the three paths that write a row's value
     *  and none on the two that end a source. */
    private static final Map<String, Integer> TICKS = Map.of(
            "a row written, the place stepped", 16,
            "the marker, the place to row `RR`", 0,
            "the marker, the timer stopped", 0,
            "a square's two rows, no place stepped", 16,
            "a source of one row, no place stepped", 16);

    /** The cycles an end of interrupt written by hand adds to every
     *  path. */
    private static final int END = 16;

    @Test
    void aLeanTickLeavesOutTheLevelAndTheEndOfInterrupt() throws IOException {
        String said = Files.readString(Path.of("doc/performance.md"));
        TICKS.forEach((row, drop) -> {
            Matcher m = Pattern.compile("^\\| " + Pattern.quote(row)
                    + " \\| (\\d+) \\| (\\d+) \\|$", Pattern.MULTILINE).matcher(said);
            assertTrue(m.find(), "performance.md's lean table has no row for " + row);
            assertEquals(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)) + drop + END,
                    row + ": the lean path, the level and the end of interrupt");
        });
    }

    /** The equates of the cycles of a tick in both branches of
     *  {@code YMXR_AEOI}, the level dropped and the lean tick's. */
    private static int[] cost(String name) throws IOException {
        Matcher m = Pattern.compile("^" + name + "\\s+equ\\s+(\\d+)", Pattern.MULTILINE)
                .matcher(source());
        assertTrue(m.find(), name + " is not an equate of the player");
        int first = Integer.parseInt(m.group(1));
        return new int[] {first, m.find() ? Integer.parseInt(m.group(1)) : first};
    }

    /** The raster monitor's cycles of a tick (68k/player/ticks.S, COST)
     *  are the ones the tools' warning adds (Load), which performance.md
     *  has (LoadTest). */
    @Test
    void theMonitorHasTheCyclesOfTheLoad() throws IOException {
        assertArrayEquals(Load.ONE, cost("COST_ONE"), "a source of one row");
        assertArrayEquals(Load.SQUARE, cost("COST_SQ"), "a square");
        assertArrayEquals(Load.MARKED[0], cost("COST_ROW"), "one column");
        assertArrayEquals(Load.SYNC, cost("COST_SYNC"), "a target of a sync");
        assertArrayEquals(Load.SYNC_COPIED, cost("COST_SYNCC"), "and copy from frame on one");
        for (int lean = 0; lean < 2; lean++) {
            for (int c = 0; c < 3; c++) {
                assertEquals(Load.MARKED[c][lean], cost("COST_ROW")[lean]
                        + c * cost("COST_COL")[0], "columns");
                assertEquals(Load.COUNTED[c][lean], Load.MARKED[c][lean] + cost("COST_CNT")[0],
                        "counted, or under a cut");
            }
        }
        assertEquals(Load.MAPPED, cost("COST_KEY")[0], "a transformation");
        assertEquals(Load.STEP, cost("COST_STEP")[0], "a step of the sync length");
        assertEquals(Load.ABSOLUTE, cost("COST_ABS")[0], "an absolute address");
        assertEquals(Load.MONITOR, cost("COST_MARK")[0], "the monitor's mark");
    }

    @Test
    void theTuneFileIsLaidOutAsTheSpecificationDefines() {
        // SPEC.md 3.3: the versions, where the DTX3 table's offset is,
        // where the source index begins, and in version 10 the long of
        // the transformation index before it
        assertEquals(0x0009, Tune.UNMAPPED);
        assertEquals(0x000A, Tune.VERSION);
        assertEquals(12, Tune.TABLE_AT);
        assertEquals(16, Tune.INDEX_AT);
        assertEquals(16, Tune.indexAt(Tune.UNMAPPED));
        assertEquals(16, Tune.TRANSFORMATIONS_AT);
        assertEquals(20, Tune.indexAt(Tune.VERSION));
        // the bound tune keeps the header to offset 12 and puts the state
        // block's bytes, the image's place and this tune's table in it
        // before the index
        assertEquals(24, Bound.INDEX_AT);
    }

    @Test
    void theBoundTuneIsTheFileBoundWithTheReader() throws IOException {
        byte[] file = Files.readAllBytes(Path.of("doc/conformance/tunes/four-timers.ymxr"));
        TuneFile tune = TuneFile.read(file);
        byte[] bound = Bound.of(file);
        assertArrayEquals(Bound.MAGIC, Arrays.copyOf(bound, 4));
        assertEquals(Tune.getWord(file, 4), Tune.getWord(bound, 4),
                "a bound tune has its tune file's version");
        // the header in the file, from the frame rate to the count
        assertArrayEquals(Arrays.copyOfRange(file, Tune.FRAME_RATE_AT, Tune.TABLE_AT),
                Arrays.copyOfRange(bound, Tune.FRAME_RATE_AT, Tune.TABLE_AT));
        int count = tune.sources().size();
        int imageAt = Tune.getLong(bound, Bound.IMAGE_AT);
        // the state block's bytes are the image's format block's
        assertEquals(Tune.getLong(bound, imageAt + Bound.FORMAT_AT + Bound.FORMAT_STATE_AT),
                Tune.getLong(bound, Bound.STATE_AT));
        // the DTX1 tables are between the index and the image, each on a
        // long, as the file has them
        assertEquals(Tune.align(Bound.INDEX_AT + 4 * count),
                Tune.getLong(bound, Bound.INDEX_AT), "source 1 follows the index");
        for (int i = 0; i < count; i++) {
            int at = Tune.getLong(bound, Bound.INDEX_AT + 4 * i);
            assertEquals(0, at & 3, "source " + (i + 1) + " begins on a long");
            int end = i + 1 < count
                    ? Tune.getLong(bound, Bound.INDEX_AT + 4 * (i + 1)) : imageAt;
            int fileAt = Tune.getLong(file, Tune.INDEX_AT + 4 * i);
            int fileEnd = i + 1 < count ? Tune.getLong(file, Tune.INDEX_AT + 4 * (i + 1))
                    : file.length;
            assertArrayEquals(Arrays.copyOfRange(file, fileAt, fileEnd),
                    Arrays.copyOfRange(bound, at, end), "source " + (i + 1));
        }
        int lastAt = Tune.getLong(bound, Bound.INDEX_AT + 4 * (count - 1));
        int lastBytes = file.length - Tune.getLong(file, Tune.INDEX_AT + 4 * (count - 1));
        assertEquals(Tune.align(lastAt + lastBytes), imageAt,
                "the image follows the tables");
        assertTrue(count > 0, "four-timers runs sources");
    }

    @Test
    void theRingIsAMultipleOfThePeriodWithinReach() {
        // the ring asked for, a multiple of 30 already
        assertEquals(960, Tune.ringOf(960, Columns.C, Columns.C, 2));
        // the nearest multiple of 30
        assertEquals(90, Tune.ringOf(100, Columns.C, Columns.C, 2));
        // two periods at least
        assertEquals(60, Tune.ringOf(30, Columns.C, Columns.C, 2));
        // the widest ring the player reads at thirty live columns: slot 29
        // is 29 rings past slot 0, through a 16-bit displacement
        assertEquals(1110, Tune.ringOf(4000, Columns.C, Columns.C, 2));
        // and at thirteen, slot 12 twelve rings on
        assertEquals(2730, Tune.ringOf(4000, 13, Columns.C, 2));
        // at one live column, DTX3's bound
        assertEquals(32490, Tune.ringOf(40000, 1, Columns.C, 2));
        // a table of thirty-four columns: multiples of 34, two periods at
        // least, and at thirty-four live columns slot 33 is 33 rings past
        // slot 0
        assertEquals(952, Tune.ringOf(960, Columns.MAPPED, Columns.MAPPED, 2));
        assertEquals(68, Tune.ringOf(30, Columns.MAPPED, Columns.MAPPED, 2));
        assertEquals(986, Tune.ringOf(4000, Columns.MAPPED, Columns.MAPPED, 2));
        // at unit 2 an odd column count packs at the even period above it:
        // a multiple of 38 for 37 columns, and of 32 for thirty at unit 4
        assertEquals(114, Tune.ringOf(100, 2, 37, 2));
        assertEquals(96, Tune.ringOf(100, 2, Columns.C, 4));
        // the rings the writer chooses among
        assertArrayEquals(new int[] {60, 120, 240, 480, 960, 1920}, Tune.ringsOf(Columns.C, 2));
        assertArrayEquals(new int[] {68, 136, 272, 544, 1088, 2176},
                Tune.ringsOf(Columns.MAPPED, 2));
        assertArrayEquals(new int[] {68, 136, 272, 544, 1088, 2176}, Tune.ringsOf(33, 2));
        assertArrayEquals(new int[] {76, 152, 304, 608, 1216, 2432}, Tune.ringsOf(37, 2));
        assertArrayEquals(new int[] {84, 168, 336, 672, 1344, 2688}, Tune.ringsOf(41, 2));
        assertArrayEquals(new int[] {74, 148, 296, 592, 1184, 2368}, Tune.ringsOf(37, 1));
        assertArrayEquals(new int[] {64, 128, 256, 512, 1024, 2048}, Tune.ringsOf(Columns.C, 4));
    }
}
