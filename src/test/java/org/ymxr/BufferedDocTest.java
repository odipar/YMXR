package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * buffered.md and its figures against performance.md, A buffered core.
 *
 * <p>The rig writes the figures into performance.md's tables (tools.md
 * 17.1, {@code -split}); buffered.md draws them and cites some in prose.
 * The title of each bar of a figure is its value, and each figure the
 * prose cites is read back here, so a table that changes fails this test
 * until buffered.md and its figures change with it.
 */
final class BufferedDocTest {

    private static final Path PERFORMANCE = Path.of("doc/performance.md");
    private static final Path BUFFERED = Path.of("doc/buffered.md");
    private static final Path FIGURES = Path.of("doc/buffered");

    /** The columns after the core: frames, then the three calls on average and at most. */
    private static final int WITHOUT_AVG = 1, WITHOUT_MAX = 2, PLAY_AVG = 3, PLAY_MAX = 4,
            ADVANCE_AVG = 5;

    /** The rows of each table of performance.md, A buffered core: tune to figures. */
    private static List<Map<String, int[]>> tables() throws IOException {
        String text = Files.readString(PERFORMANCE);
        int at = text.indexOf("## A buffered core");
        assertTrue(at >= 0, "performance.md has a section A buffered core");
        String section = text.substring(at, text.indexOf("\n## ", at + 5));
        List<Map<String, int[]>> tables = new ArrayList<>();
        Map<String, int[]> table = null;
        for (String line : section.split("\n")) {
            if (line.startsWith("| tune")) {
                table = new LinkedHashMap<>();
                tables.add(table);
            } else if (line.startsWith("| ") && table != null) {
                String[] cells = line.substring(1, line.length() - 1).split("\\|");
                int[] figures = new int[cells.length - 2];
                for (int i = 2; i < cells.length; i++) {
                    figures[i - 2] = Integer.parseInt(cells[i].trim().replace(",", ""));
                }
                table.put(cells[0].trim(), figures);
            }
        }
        assertEquals(2, tables.size(), "performance.md, A buffered core, has two tables");
        return tables;
    }

    private static String cycles(int n) {
        return String.format(Locale.ROOT, "%,d", n);
    }

    @Test
    void eachBarIsAFigureOfPerformanceMd() throws IOException {
        List<Map<String, int[]>> tables = tables();
        Map<String, Map<String, int[]>> byFigure = Map.of(
                "1-play-call-at-most.svg", tables.get(0),
                "2-frame-on-average.svg", tables.get(0),
                "3-left-to-play.svg", tables.get(1));
        Pattern bar = Pattern.compile("<title>(.+?): (without the ring|the buffered play call|the advance),"
                + " (on average|at most) ([\\d,]+) cycles</title>");
        for (Map.Entry<String, Map<String, int[]>> figure : byFigure.entrySet()) {
            String svg = Files.readString(FIGURES.resolve(figure.getKey()));
            Matcher m = bar.matcher(svg);
            int bars = 0;
            while (m.find()) {
                String tune = m.group(1).replace("&#x27;", "'").replace("&amp;", "&");
                int[] row = Objects.requireNonNull(figure.getValue().get(tune),
                        figure.getKey() + " draws " + tune + ", which performance.md's table does not list");
                boolean most = m.group(3).equals("at most");
                int column = switch (m.group(2)) {
                    case "without the ring" -> most ? WITHOUT_MAX : WITHOUT_AVG;
                    case "the buffered play call" -> most ? PLAY_MAX : PLAY_AVG;
                    default -> most ? ADVANCE_AVG + 1 : ADVANCE_AVG;
                };
                assertEquals(cycles(row[column]), m.group(4), figure.getKey() + ", " + tune
                        + ", " + m.group(2) + " " + m.group(3));
                bars++;
            }
            int perTune = figure.getKey().startsWith("2-") ? 3 : 2;
            assertEquals(figure.getValue().size() * perTune, bars,
                    figure.getKey() + " draws a bar for each call of each tune");
        }
    }

    @Test
    void theProseReadsThePerformanceTables() throws IOException {
        List<Map<String, int[]>> tables = tables();
        String prose = Files.readString(BUFFERED).replaceAll("\\s+", " ");
        int[] synergy = Objects.requireNonNull(tables.get(0).get("Synergy Credits"));
        int[] sync = Objects.requireNonNull(tables.get(1).get("sync"));
        int[] mapped = Objects.requireNonNull(tables.get(1).get("mapped"));

        String most = cycles(synergy[PLAY_MAX]) + " cycles against " + cycles(synergy[WITHOUT_MAX])
                + " on Synergy Credits";
        assertTrue(prose.contains(most), "buffered.md reads " + most);
        String average = cycles(synergy[PLAY_AVG]) + " and " + cycles(synergy[ADVANCE_AVG])
                + " cycles against " + cycles(synergy[WITHOUT_AVG]) + " on Synergy Credits";
        assertTrue(prose.contains(average), "buffered.md reads " + average);
        String left = cycles(sync[PLAY_AVG]) + " cycles against " + cycles(sync[WITHOUT_AVG])
                + " on average on `sync`";
        assertTrue(prose.contains(left), "buffered.md reads " + left);

        assertTrue(prose.contains("under two fifths of the call without the ring"));
        for (Map.Entry<String, int[]> row : tables.get(0).entrySet()) {
            int[] n = row.getValue();
            assertTrue(5 * n[PLAY_MAX] < 2 * n[WITHOUT_MAX], row.getKey()
                    + ": the buffered play call at most is under two fifths of the call without the ring");
            assertTrue(n[PLAY_AVG] + n[ADVANCE_AVG] > n[WITHOUT_AVG], row.getKey()
                    + ": the buffered play call and the advance together cost more than the call without the ring");
        }
        assertTrue(prose.contains("On `mapped` the advance runs part of the frames, and the play call"
                + " on average is under the call without the ring"));
        assertTrue(mapped[PLAY_AVG] < mapped[WITHOUT_AVG], "mapped: the buffered play call on average"
                + " is under the call without the ring");
        assertEquals(sync[0], sync[ADVANCE_AVG + 2], "sync leaves every frame to play");
    }

    /** The rows of the table whose header line is marker, as cells, the header left out. */
    private static List<String[]> table(String text, String marker) {
        int at = text.indexOf("\n" + marker + "\n") + 1;
        assertTrue(at > 0, "the document has a table headed " + marker);
        List<String[]> rows = new ArrayList<>();
        for (String line : text.substring(at).split("\n")) {
            if (!line.startsWith("|")) {
                break;
            }
            if (line.startsWith("|---")) {
                continue;
            }
            String[] cells = line.substring(1, line.length() - 1).split("\\|", -1);
            for (int i = 0; i < cells.length; i++) {
                cells[i] = cells[i].trim();
            }
            rows.add(cells);
        }
        return rows.subList(1, rows.size());
    }

    private static final Pattern OPERAND = Pattern.compile("a (long|word|byte)");

    /** The bytes of the operands listed, a long 4, a word 2 and a byte 1. */
    private static int bytes(String operands) {
        Matcher m = OPERAND.matcher(operands);
        int n = 0;
        while (m.find()) {
            n += switch (m.group(1)) {
                case "long" -> 4;
                case "word" -> 2;
                default -> 1;
            };
        }
        return n;
    }

    /** Groups of operands that repeat, as "three groups, one a voice: ". */
    private static final Pattern GROUPS = Pattern.compile("(two|three|four) [^:]*: (.*)");

    /** The bytes of operands listed in parts apart by "; then ", a part
     *  of repeated groups the bytes of one group times their count. */
    private static int repeated(String operands) {
        int n = 0;
        for (String part : operands.split("; then ")) {
            Matcher m = GROUPS.matcher(part);
            n += m.matches()
                    ? (List.of("two", "three", "four").indexOf(m.group(1)) + 2) * bytes(m.group(2))
                    : bytes(part);
        }
        return n;
    }

    @Test
    void eachCommandIsTheSizeOfItsOperands() throws IOException {
        String buffered = Files.readString(BUFFERED);
        String binaries = Files.readString(Path.of("doc/BINARIES.md"));
        Map<Integer, Integer> defined = new LinkedHashMap<>();
        for (String[] row : table(binaries, "| code | operands | executed at play |")) {
            String operands = row[1];
            int code = Integer.parseInt(row[0]);
            int size;
            if (code == 56 || operands.contains("; then n ") || operands.startsWith("as ")) {
                // n words, or n entries
                size = -1;
            } else if (code == 68) {
                // place and loop cell are a word each through the program counter
                size = 2 + bytes(operands.replace("each a word with `YMXR_PCREL`, a long without", ""))
                        + 4;
            } else {
                size = 2 + repeated(operands);
            }
            defined.put(code, size);
        }
        Map<Integer, Integer> described = new LinkedHashMap<>();
        Pattern at = Pattern.compile("(\\d+) [^;]+?, (?:a (long|word|byte)|(\\d+) bytes)");
        Pattern entries = Pattern.compile("4 \\+ (\\d+)n");
        Map<Integer, Integer> entry = new LinkedHashMap<>();
        for (String[] row : table(buffered, "| code | bytes | operands, at their offsets | at play |")) {
            int code = Integer.parseInt(row[0]);
            if (code == 56) {
                assertEquals("4 + 2n", row[1], "the register block is 4 bytes and a word a write");
                described.put(code, -1);
                continue;
            }
            Matcher n = entries.matcher(row[1]);
            if (n.matches()) {
                // n less 1, then n entries of the bytes their operands make,
                // or of another command's entries and the operands after
                // "as"
                String count = "2 n less 1, a word; 4 n ";
                Matcher as = Pattern.compile("as (\\d+), (.*)").matcher(row[2]);
                int bytes;
                if (as.matches()) {
                    bytes = Objects.requireNonNull(entry.get(Integer.parseInt(as.group(1))),
                            "command " + code + ": an entry of the command it is as") + bytes(as.group(2));
                } else {
                    assertTrue(row[2].startsWith(count), "command " + code + ": n less 1, then n entries");
                    bytes = bytes(row[2].substring(count.length()));
                }
                assertEquals(Integer.parseInt(n.group(1)), bytes,
                        "command " + code + ": an entry is the bytes its operands make");
                entry.put(code, bytes);
                described.put(code, -1);
                continue;
            }
            int size = Integer.parseInt(row[1]);
            if (row[2].startsWith("as 30 bytes")) {
                assertEquals(68, code, "the second row of a code is the absolute core's start");
                assertEquals(30 + 4 + 4 - 2 - 2, size, "a place and a loop cell of a long each");
                continue;
            }
            int offset = 2;
            Matcher m = at.matcher(row[2]);
            while (m.find()) {
                assertEquals(offset, Integer.parseInt(m.group(1)),
                        "command " + code + ": an operand at the offset past the one before it");
                offset += m.group(2) != null ? bytes("a " + m.group(2)) : Integer.parseInt(m.group(3));
            }
            assertEquals(offset, size, "command " + code + ": its operands end at its size");
            described.put(code, size);
        }
        assertEquals(defined.keySet(), described.keySet(),
                "buffered.md describes the commands BINARIES.md 2.12 defines");
        assertEquals(defined, described, "each command of buffered.md is the size its operands"
                + " in BINARIES.md 2.12 make it");
    }

    @Test
    void theExampleFramesAreTheirCommands() throws IOException {
        String buffered = Files.readString(BUFFERED);
        Map<Integer, Integer> sizes = new LinkedHashMap<>();
        for (String[] row : table(buffered, "| code | bytes | operands, at their offsets | at play |")) {
            if (!row[1].contains("n")) {
                sizes.putIfAbsent(Integer.parseInt(row[0]), Integer.parseInt(row[1]));
            }
        }
        int[][] frames = {{0, 88}, {88, 28}};
        String[] markers = {"| offset | bytes | command | what it does at play |", "| offset | bytes | command |"};
        Matcher ring = Pattern.compile("with the ring at \\$([0-9A-F]+)").matcher(buffered.replaceAll("\\s+", " "));
        assertTrue(ring.find(), "buffered.md has the ring's address in the rig");
        long base = Long.parseLong(ring.group(1), 16);
        for (int f = 0; f < frames.length; f++) {
            List<String[]> rows = table(buffered, markers[f]);
            String[] first = rows.get(0);
            assertEquals(frames[f][0], Integer.parseInt(first[0]), "frame " + f + ": its long first");
            long block = Long.parseLong(first[1].replace("`", "").replace(" ", ""), 16);
            assertTrue(first[2].startsWith("the long"), "frame " + f + ": its long first");
            int offset = frames[f][0] + 4;
            int regs = -1;
            for (String[] row : rows.subList(1, rows.size())) {
                assertEquals(offset, Integer.parseInt(row[0]), "frame " + f + ": a command after the one before it");
                String hex = row[1].replace("`", "").replace(" ", "");
                int length = hex.length() / 2;
                int code = Integer.parseInt(hex.substring(0, 4), 16);
                assertTrue(row[2].startsWith(code + ""), "frame " + f + " at " + offset
                        + ": the command's code is its first word, " + code);
                if (code == 56) {
                    int n = -(short) Integer.parseInt(hex.substring(4, 8), 16) / 6;
                    assertEquals(4 + 2 * n, length, "frame " + f + " at " + offset + ": a register block of " + n);
                    regs = offset;
                } else {
                    assertEquals(sizes.get(code), length, "frame " + f + " at " + offset + ": command " + code);
                }
                offset += length;
            }
            assertEquals(frames[f][0] + frames[f][1], offset, "frame " + f + " is " + frames[f][1] + " bytes");
            assertEquals(base + regs, block, "frame " + f + ": its long is the address of its command 56");
        }
        String prose = buffered.replaceAll("\\s+", " ");
        assertTrue(prose.contains("`YMXR_sndh-buf.bin` is 88 bytes"));
        assertTrue(prose.contains("five registers, 28 bytes"));
    }
}
