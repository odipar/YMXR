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
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * Compares the constants of the player with those of the binder. Both have
 * the offsets in a bound tune, its version and the number of columns. The
 * test also compares the constants of a tune file with SPEC.md 3.3, and a
 * bound tune with its file.
 */
final class PlayerTest {

    private static final Path PLAYER = Path.of("68k/YMXR.S");

    /** A line that includes a file, with the path of the file in 68k. */
    private static final Pattern INCLUDE = Pattern.compile("^\\s+\\.include\\s+\"([^\"]+)\"");

    private static final Path BINARIES = Path.of("doc/BINARIES.md");

    /**
     * The source of the player as rmac reads it, in which each line with
     * {@code .include} is replaced by the file in {@code 68k}.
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
     * The constants of the player without deferred starts and lookups.
     */
    static Map<String, Integer> equates() throws IOException {
        return equates(false, false);
    }

    /**
     * The constants of the player for these two switches, in a core that
     * claims the timers in init.
     */
    /**
     * The constants of the player for these two switches. For YMXR_PCREL,
     * which is 1 by default, and for the raster monitor, only the branch that
     * is in use is read. For other conditions both are (68k/YMXR.S). The
     * value of a constant is a number, or a sum of products of numbers and of
     * constants that come before it.
     */
    static Map<String, Integer> equates(boolean defer, boolean map) throws IOException {
        return equates(defer, map, false);
    }

    /** The same, with or without the raster monitor. */
    static Map<String, Integer> equates(boolean defer, boolean map, boolean monitor)
            throws IOException {
        Map<String, Integer> switches = Map.of("YMXR_PCREL", 1, "YMXR_DEFER", defer ? 1 : 0,
                "YMXR_MAP", map ? 1 : 0, "YMXR_PERF", monitor ? 1 : 0);
        Map<String, Integer> out = new HashMap<>();
        // only a number: CELL_SIZE-2 begins with two hexadecimal digits, but
        // is an expression
        Pattern equate = Pattern.compile("^(\\w+)\\s+equ\\s+(\\$[0-9A-Fa-f]+|\\d+)\\s*(;|$)");
        Pattern sum = Pattern.compile("^(\\w+)\\s+equ\\s+"
                + "((?:[A-Z_][A-Z0-9_]*|\\d+)(?:[+*](?:[A-Z_][A-Z0-9_]*|\\d+))*)\\s*(;|$)");
        Pattern on = Pattern.compile("^\\.if\\s+(\\w+)(?:=(\\d+))?\\s*(?:;.*)?$");
        // the conditions around the current line: whether the assembler reads
        // the first branch, or empty for a condition that is not one of these
        // switches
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
                    int product = 1;
                    for (String factor : term.split("\\*")) {
                        Integer one = Character.isDigit(factor.charAt(0))
                                ? Integer.valueOf(factor) : out.get(factor);
                        known &= one != null;
                        product *= one == null ? 0 : one;
                    }
                    total += product;
                }
                if (known) {
                    out.put(s.group(1), total);
                }
            }
        }
        return out;
    }

    private static int field(Map<String, List<String>> rows, String label) {
        return Integer.parseInt(Objects.requireNonNull(rows.get(label), label).getFirst());
    }

    private static List<Integer> values(Map<String, List<String>> rows, String label) {
        return figures(Objects.requireNonNull(rows.get(label), label).getLast());
    }

    /**
     * The fields of a bound tune in BINARIES.md, in the player and in the
     * binder must be the same. In version 10 the offset of the transformation
     * block is at 24, which is TF_TRANS in the player, and the source index
     * comes after it.
     */
    @Test
    void theBoundTuneIsLaidOutAsBinariesDefines() throws IOException {
        var said = Figures.rows(Files.readString(BINARIES), "Bound field");
        assertEquals("`YMXB`", Objects.requireNonNull(said.get("Magic")).getLast());
        Map<String, Integer> e = equates();
        Map<String, Integer> mapped = equates(false, true);
        assertEquals(0, field(said, "Magic"), "the magic comes first");
        assertEquals(e.get("TF_VERSION"), field(said, "Version"));
        assertEquals(e.get("TF_RATE"), field(said, "Rate"));
        assertEquals(e.get("TF_EFFECTS"), field(said, "Effects"));
        assertEquals(e.get("TF_SOURCES"), field(said, "Sources"));
        assertEquals(Bound.STATE_AT, field(said, "State"));
        assertEquals(Bound.IMAGE_AT, field(said, "Image"));
        assertEquals(Bound.TABLE_AT, field(said, "Table"));
        assertEquals(Bound.INDEX_AT, field(said, "Index 7 to 9"));
        assertEquals(e.get("TF_INDEX"), field(said, "Index 7 to 9"));
        int block = field(said, "Map 10");
        assertEquals(Bound.TRANSFORMATIONS_AT, block);
        assertEquals(block, field(said, "Map 11"));
        assertEquals(block, field(said, "Map 12 and 13"));
        assertEquals(Bound.indexAt(Tune.CUT), field(said, "Index 11"));
        assertEquals(Bound.indexAt(Tune.CUT) - 4, field(said, "Cuts 11"));
        assertEquals(field(said, "Cuts 11"), field(said, "Cuts 12 and 13"));
        assertEquals(mapped.get("TF_PITCH"), field(said, "Pitch 12 and 13"));
        assertEquals(Bound.PITCH_AT, field(said, "Pitch 12 and 13"));
        assertEquals(Bound.indexAt(Bound.PITCH), field(said, "Index 12"));
        assertEquals(Bound.indexAt(Bound.PITCH), field(said, "Reserved 13"));
        assertEquals(Bound.indexAt(Bound.PITCH_CUT), field(said, "Index 13"));
        assertEquals(mapped.get("TF_TRANS"), block, "the player's long of the block");
        assertEquals(Objects.requireNonNull(mapped.get("TF_TRANS")) + 4,
                field(said, "Index 10"),
                "the index follows the block's long");
        assertEquals(Bound.indexAt(Tune.VERSION),
                field(said, "Index 10"));
        assertEquals(e.get("TF_INDEX"), mapped.get("TF_INDEX"),
                "the player reads the index 4 bytes past TF_INDEX in version 10");
        assertEquals(List.of(Tune.OLDEST, Tune.DEFERRED, Tune.UNMAPPED, Tune.VERSION, Tune.CUT,
                        Bound.PITCH, Bound.PITCH_CUT),
                Pattern.compile("\\$([0-9A-Fa-f]+)").matcher(Objects.requireNonNull(said.get("Version")).getLast())
                        .results().map(m -> Integer.parseInt(m.group(1), 16)).toList());
    }

    /**
     * The descriptor and the flags of an SNDH core in BINARIES.md 2 must be
     * those that the tool writes.
     */
    @Test
    void theSndhCoreIsLaidOutAsBinariesDefines() throws IOException {
        String binaries = Files.readString(BINARIES);
        var said = Figures.rows(binaries, "Core field");
        assertEquals("`YMXS`", Objects.requireNonNull(said.get("Magic")).getLast());
        assertEquals(Sndh.CORE_MAGIC_AT, field(said, "Magic"));
        assertEquals(Sndh.CORE_VERSION_AT, field(said, "Version"));
        assertEquals(Sndh.CORE_READS_AT, field(said, "Maximum version"));
        assertEquals(Sndh.CORE_FIXED_AT, field(said, "`YMXR_FIXED`"));
        assertEquals(Sndh.CORE_FLAGS_AT, field(said, "Flags"));
        assertEquals(Sndh.frameAt(Sndh.CORE_BUFFERED), field(said, "Frame"));
        assertEquals(Sndh.frameAt(Sndh.CORE_BUFFERED | Sndh.CORE_MAP), field(said, "Frame with lookup"));
        assertEquals(Sndh.CORE_VERSION, values(said, "Version").getFirst(),
                "2.2 reads the version the tool writes");
        assertEquals(Sndh.CORE_STATE_AT, field(said, "State"));
        assertEquals(Sndh.CORE_TABLE_AT, field(said, "Subtunes"));
        assertEquals(Sndh.CORE_WORK_AT, field(said, "Workspace"));
        assertEquals(Sndh.CORE_HANDLERS_AT, field(said, "Handlers"));
        var bits = Figures.rows(binaries, "Core flag");
        assertEquals(9, bits.size());
        assertEquals(Sndh.CORE_MONITOR, 1 << field(bits, "Monitor"));
        assertEquals(Front.FLAG, 1 << field(bits, "Front"));
        assertEquals(Sndh.CORE_DEFER, Figures.value(binaries, "Suffix", "`-defer`", 0));
        assertEquals(Sndh.CORE_MAP, Figures.value(binaries, "Suffix", "`-map`", 0));
        assertEquals(Sndh.CORE_CALLBACKS, Figures.value(binaries, "Suffix", "`-cb`", 0));
        assertEquals(Sndh.CORE_BUFFERED, Figures.value(binaries, "Suffix", "`-buf`", 0));
        assertEquals(Sndh.CORE_LEAN, 1 << field(bits, "Lean"));
        assertEquals(Sndh.CORE_PCREL,
                1 << field(bits, "PC-relative"));
        assertEquals(Sndh.CORE_DEFER, 1 << field(bits, "Defer"));
        assertEquals(Sndh.CORE_MAP, 1 << field(bits, "Map"));
        assertEquals(Sndh.CORE_LAZY,
                1 << field(bits, "Lazy"));
        assertEquals(Sndh.CORE_CALLBACKS, 1 << field(bits, "Callbacks"));
        assertEquals(Sndh.CORE_BUFFERED,
                1 << field(bits, "Ring"));
    }

    /**
     * The versions of the cores and the sizes of the workspace in BINARIES.md
     * must follow from the constants, for each combination of deferred starts
     * and lookups. This includes the size of the block for claims, and the
     * smallest and largest workspace of these combinations.
     */
    @Test
    void theCoresFiguresAreThePlayers() throws IOException {
        String binaries = Files.readString(BINARIES);
        List<Integer> reads = values(Figures.rows(binaries, "Core field"), "Maximum version");
        assertEquals(List.of(equates(false, false).get("YMXR_VERSION"),
                equates(false, true).get("YMXR_VERSION")), reads, "2.2's versions");
        assertEquals(List.of(Tune.UNMAPPED, Bound.PITCH_CUT), reads);
        List<Integer> fixed = new java.util.ArrayList<>();
        for (boolean[] one : new boolean[][] {{false, false}, {true, false}, {false, true},
                {true, true}}) {
            fixed.add(Objects.requireNonNull(equates(one[0], one[1]).get("YMXR_FIXED")));
        }
        for (int one = 0; one < 4; one++) {
            assertEquals(fixed.get(one),
                    equates((one & 1) != 0, one > 1, true).get("YMXR_FIXED"),
                    "each workspace with the raster monitor in");
        }
        assertEquals(List.of("0", "0", "0"), Figures.row(binaries, "Switches", "Monitor increment"));
        int index = 0;
        for (String name : List.of("Base", "Defer", "Map", "Defer and map")) {
            assertEquals(fixed.get(index++).longValue(), Figures.value(binaries, "Switches", name, 0));
        }
        for (String name : List.of("Map", "Defer and map")) {
            assertEquals(Figures.value(binaries, "Switches", name, 0),
                    Figures.value(binaries, "Switches", name + ", absolute", 0));
        }
        assertEquals(Objects.requireNonNull(equates(false, false).get("CL_SIZE")).longValue(),
                Figures.value(binaries, "Workspace block", "Claims", 0));
        assertEquals(List.of("2 × `FRAME_MAX`", "Buffered"), Figures.row(binaries, "Workspace block", "Ring slots"));
    }

    /** The numbers in a text, in order, with their commas removed. A
     *  reference to a section in parentheses is left out. */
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
     * The descriptor and the flags of the stub in BINARIES.md 4 must be those
     * that the tool fills in.
     */
    @Test
    void theProgramStubIsLaidOutAsBinariesDefines() throws IOException {
        String binaries = Files.readString(BINARIES);
        var said = Figures.rows(binaries, "Stub field");
        assertEquals("`YMXT`", Objects.requireNonNull(said.get("Magic")).getLast());
        assertEquals(Prg.STUB_MAGIC_AT, field(said, "Magic"));
        assertEquals(Prg.STUB_VERSION_AT, field(said, "Version"));
        assertEquals(List.of(Prg.STUB_VERSION), values(said, "Version"));
        assertEquals(Prg.STUB_SUBTUNES_AT, field(said, "Subtunes"));
        assertEquals(Prg.STUB_FLAGS_AT, field(said, "Flags"));
        assertEquals(Prg.STUB_RATE_AT, field(said, "Rate"));
        assertEquals(Prg.STUB_ROWS_AT, field(said, "Rows"));
        assertEquals(Prg.STUB_CORE_AT, field(said, "Core"));
        assertEquals(Prg.STUB_PRESCALER_AT, field(said, "Prescaler"));
        assertEquals(Prg.STUB_COUNT_AT, field(said, "Count"));
        assertEquals(Prg.STUB_TICKS_AT, field(said, "Ticks"));
        assertEquals(Prg.STUB_RING_AT, field(said, "Ring"));
        assertEquals(Prg.STUB_LENGTH_AT, field(said, "Frame length"));
        assertEquals(Prg.STUB_ZEROS_AT, field(said, "Zeros"));
        var bits = Figures.rows(binaries, "Stub flag");
        assertEquals(8, bits.size());
        assertEquals(Prg.FLAG_VBL, 1 << field(bits, "VBL"));
        assertEquals(Prg.FLAG_PAL, 1 << field(bits, "PAL"));
        assertEquals(Prg.FLAG_FILL, 1 << field(bits, "Fill"));
        assertEquals(Prg.FLAG_TIMER_D, 1 << field(bits, "Timer D"));
        assertEquals(Prg.FLAG_BANDS, 1 << field(bits, "Bands"));
        assertEquals(Prg.FLAG_DETAILS, 1 << field(bits, "Details"));
        assertEquals(Prg.FLAG_CLOCKS, 1 << field(bits, "Clocks"));
        var clock = Figures.rows(binaries, "Clock field");
        int end = 0;
        for (String name : List.of("Rate", "Timer", "Prescaler", "Count", "Ticks",
                "Frame length")) {
            assertEquals(end, field(clock, name), name);
            end += Integer.parseInt(Objects.requireNonNull(clock.get(name)).get(1));
        }
        assertEquals(6, clock.size());
        assertEquals(Prg.CLOCK_BYTES, end);
    }

    @Test
    void thePlayerReadsTheBoundTune() throws IOException {
        Map<String, Integer> e = equates();
        assertTrue(e.size() > 20, "the player's equates read as " + e.size());
        assertEquals(java.nio.ByteBuffer.wrap(Bound.MAGIC).getInt(), e.get("YMXR_MAGIC"),
                "the player's magic is the bound tune's");
        // In version 9 the source index is at 24. In version 10 the offset of
        // the transformation block is at 24, in version 11 also that of the cut
        // index at 28, and in version 12 that of the pitch block at 32, with
        // the source index after them. In version 13 a long of 0 is before the
        // index. The player reads the number of columns in the header of the
        // table (BINARIES.md 1.2; SPEC.md 3.3.5).
        for (boolean defer : new boolean[] {false, true}) {
            Map<String, Integer> plain = equates(defer, false);
            Map<String, Integer> mapped = equates(defer, true);
            assertEquals(Tune.UNMAPPED, plain.get("YMXR_VERSION"),
                    "the version the player reads (SPEC.md 3.3.5)");
            assertEquals(Bound.indexAt(Tune.UNMAPPED), plain.get("TF_INDEX"));
            assertTrue(!plain.containsKey("TF_TRANS"), "TF_TRANS without the lookup");
            assertEquals(Bound.PITCH_CUT, mapped.get("YMXR_VERSION"),
                    "the version the player with the lookup reads");
            assertEquals(Bound.TRANSFORMATIONS_AT, mapped.get("TF_TRANS"));
            assertEquals(Bound.indexAt(Tune.VERSION),
                    Objects.requireNonNull(mapped.get("TF_TRANS")) + 4,
                    "the index of version 10 follows the block's long");
            assertEquals(Bound.CUTS_AT, mapped.get("TF_CUTS"));
            assertEquals(Bound.indexAt(Tune.CUT),
                    Objects.requireNonNull(mapped.get("TF_CUTS")) + 4,
                    "the index of version 11 follows the cut index's long");
            assertEquals(Bound.PITCH_AT, mapped.get("TF_PITCH"));
            assertEquals(Bound.indexAt(Bound.PITCH),
                    Objects.requireNonNull(mapped.get("TF_PITCH")) + 4,
                    "the index of version 12 follows the pitch block's long");
            assertEquals(Bound.indexAt(Bound.PITCH_CUT),
                    Objects.requireNonNull(mapped.get("TF_PITCH")) + 8,
                    "the index of version 13 follows a long of 0");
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

    /** The rows in the tables with ticks of performance.md, with the cycles
     *  for lowering the interrupt level: 16 on the paths that write the value
     *  of a row, and 0 on the two that end a source. */
    private static final Map<String, Integer> TICKS = Map.of(
            "a row written, the place stepped", 16,
            "the marker, the place to row `RR`", 0,
            "the marker, the timer stopped", 0,
            "a square's two rows, no place stepped", 16,
            "a source of one row, no place stepped", 16);

    /** The cycles for the end of the interrupt, if the handler does it
     *  itself, on every path. */
    private static final int END = 16;

    /** There is a table for PC-relative ticks, and one for absolute
     *  addresses. The columns are the highest effect, the other effects and
     *  the lean player. */
    @Test
    void theHighestEffectLeavesOutTheLevelAndALeanTickAlsoTheEndOfInterrupt()
            throws IOException {
        String said = Files.readString(Path.of("doc/performance.md"));
        for (String heading : List.of("## A tick\n", "## A tick through an absolute address\n")) {
            String section = said.substring(said.indexOf(heading));
            section = section.substring(0, section.indexOf("\n## ", 1));
            for (var tick : TICKS.entrySet()) {
                var row = Figures.row(section, "tick", tick.getKey());
                int highest = Integer.parseInt(row.get(0));
                assertEquals(Integer.parseInt(row.get(1)), highest + tick.getValue(),
                        heading + tick.getKey() + ": the level");
                assertEquals(highest, Integer.parseInt(row.get(2)) + END,
                        heading + tick.getKey() + ": the end of interrupt");
            }
        }
    }

    @Test
    void theTuneFileIsLaidOutAsTheSpecificationDefines() {
        // SPEC.md 3.3: the versions, the place of the offset of the DTX3
        // table, the start of the source index, and in version 10 the offset
        // of the transformation index before it
        assertEquals(0x0009, Tune.UNMAPPED);
        assertEquals(0x000A, Tune.VERSION);
        assertEquals(12, Tune.TABLE_AT);
        assertEquals(16, Tune.INDEX_AT);
        assertEquals(16, Tune.indexAt(Tune.UNMAPPED));
        assertEquals(16, Tune.TRANSFORMATIONS_AT);
        assertEquals(20, Tune.indexAt(Tune.VERSION));
        // the bound tune has the header up to offset 10, its flags, the size of
        // the state block, the offset of the image and the offset of the
        // table of this tune, before the index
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
        assertArrayEquals(Arrays.copyOfRange(file, Tune.FRAME_RATE_AT, Bound.SYNC_AT),
                Arrays.copyOfRange(bound, Tune.FRAME_RATE_AT, Bound.SYNC_AT));
        // of the flags, only that of effect 2, which starts the envelope
        assertEquals(1 << 2, Tune.getWord(bound, Bound.SYNC_AT));
        int count = tune.sources().size();
        int imageAt = Tune.getLong(bound, Bound.IMAGE_AT);
        // the size of the state block must be that in the format block of the
        // image
        assertEquals(Tune.getLong(bound, imageAt + Bound.FORMAT_AT + Bound.FORMAT_STATE_AT),
                Tune.getLong(bound, Bound.STATE_AT));
        // the DTX1 tables are between the index and the image, each at a
        // multiple of 4, as in the file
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
        // the ring that was requested, which is already a multiple of 30
        assertEquals(960, Tune.ringOf(960, Columns.C, Columns.C, 2));
        // the nearest multiple of 30
        assertEquals(90, Tune.ringOf(100, Columns.C, Columns.C, 2));
        // at least two periods
        assertEquals(60, Tune.ringOf(30, Columns.C, Columns.C, 2));
        // the largest ring that the player can read with thirty columns that
        // change: slot 29 is 29 rings after slot 0, which must fit in a
        // displacement of 16 bits
        assertEquals(1110, Tune.ringOf(4000, Columns.C, Columns.C, 2));
        // and with thirteen, where slot 12 is twelve rings after slot 0
        assertEquals(2730, Tune.ringOf(4000, 13, Columns.C, 2));
        // with one column that changes, the limit of DTX3
        assertEquals(32490, Tune.ringOf(40000, 1, Columns.C, 2));
        // the largest and the smallest number for -m
        assertEquals(16380, Tune.ringOf(Integer.MAX_VALUE, 3, Columns.C, 2));
        assertEquals(60, Tune.ringOf(Integer.MIN_VALUE, 3, Columns.C, 2));
        // a table of thirty-four columns: multiples of 34, at least two
        // periods, and if all thirty-four change, slot 33 is 33 rings after
        // slot 0
        assertEquals(952, Tune.ringOf(960, Columns.MAPPED, Columns.MAPPED, 2));
        assertEquals(68, Tune.ringOf(30, Columns.MAPPED, Columns.MAPPED, 2));
        assertEquals(986, Tune.ringOf(4000, Columns.MAPPED, Columns.MAPPED, 2));
        // With unit 2, an odd number of columns uses the next even period: a
        // multiple of 38 for 37 columns. With unit 4 it is a multiple of 32
        // for thirty.
        assertEquals(114, Tune.ringOf(100, 2, 37, 2));
        assertEquals(96, Tune.ringOf(100, 2, Columns.C, 4));
        // the rings that the writer tries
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
