package org.ymxr;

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
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Tests that every displacement of a word can reach its label. If a label is
 * more than 32,767 bytes away from a PC-relative operand, rmac cuts off the
 * value without an error. The test therefore assembles each core of more than
 * 32 KB with a listing. It calculates the distance for each operand
 * {@code label(pc)} and each word branch, with the addresses in the symbol
 * table of the listing.
 */
class ReachTest {

    private static final Path RMAC = Path.of("rmac");

    /** The longest distance of a displacement of a word, in both directions. */
    private static final int REACH = 32767;

    /** A line of the listing with code: its address, its bytes and its
     *  source. */
    private static final Pattern LINE = Pattern.compile(
            "^\\s*(?:\\d+\\s+)?([0-9A-F]{8})\\s+[0-9A-Fx]+\\s+[@-]?\\s*(.*)$");

    /** An entry of the symbol table: the name, the value in 16 hex digits,
     *  and a type. A name after a dot is a local label. Such a name can occur
     *  several times in the table, in any order, so its value is not known.
     */
    private static final Pattern SYMBOL = Pattern.compile(
            "(?<![.\\w])([A-Za-z_]\\w*) ([0-9A-F]{16})\\s+[a-z]");

    /** A PC-relative operand with a label, which can have an offset in
     *  digits. Local labels are left out, because they are between the same
     *  two labels as the operand. */
    private static final Pattern PCREL = Pattern.compile(
            "(?<![.\\w])([A-Za-z_]\\w*)(?:[+-]\\d+)?\\(pc");

    /** A word branch to a label. */
    private static final Pattern BRANCH = Pattern.compile(
            "^(?:[A-Za-z_.][\\w.]*:)?\\s*(?:b\\w+|db\\w+)\\.w\\s+(?:d\\d,)?([A-Za-z_]\\w*)\\s*$");

    @Test
    void everyDisplacementOfAWordReachesItsLabel() throws IOException {
        int measured = 0;
        List<String> past = new ArrayList<>();
        for (Binaries.Binary binary : Binaries.all()) {
            if (Binaries.carried(binary.name()).length <= REACH) {
                continue;
            }
            String listing = listing(binary);
            Map<String, Long> symbols = new HashMap<>();
            Matcher symbol = SYMBOL.matcher(listing);
            while (symbol.find()) {
                symbols.put(symbol.group(1), (long) (int) Long.parseUnsignedLong(symbol.group(2), 16));
            }
            for (String line : listing.split("\n")) {
                Matcher code = LINE.matcher(line);
                if (!code.matches()) {
                    continue;
                }
                long at = Long.parseLong(code.group(1), 16) + 2;
                String source = code.group(2);
                int comment = source.indexOf(';');
                if (comment >= 0) {
                    source = source.substring(0, comment);
                }
                List<String> labels = new ArrayList<>();
                Matcher pcrel = PCREL.matcher(source);
                while (pcrel.find()) {
                    labels.add(pcrel.group(1));
                }
                Matcher branch = BRANCH.matcher(source.strip());
                if (branch.matches()) {
                    labels.add(branch.group(1));
                }
                for (String label : labels) {
                    Long to = symbols.get(label);
                    if (to == null) {
                        continue;
                    }
                    measured++;
                    if (Math.abs(to - at) > REACH) {
                        past.add(binary.name() + ": " + source.strip() + ", " + (to - at));
                    }
                }
            }
        }
        assertTrue(measured > 0, "no core past 32 KB has a displacement");
        assertEquals(List.of(), past, "a displacement past " + REACH + " bytes");
    }

    /** The distance of a label from the base of the ring, a word in a
     *  buffered core. It is a displacement from {@code a4}, or the operand of
     *  a {@code jsr d16(a4)} in the code of a frame (68k/player/emits.S). */
    private static final Pattern FROM_BASE = Pattern.compile("([A-Za-z_]\\w*)-ymxr_bbase\\b");

    /** An entry in the list of the places in which init writes the addresses
     *  of the ring. It is the offset of an immediate value from the base of
     *  the core, as a signed word. */
    private static final Pattern SITE = Pattern.compile("([A-Za-z_]\\w*)\\+2-ymxr_base\\b");

    /**
     * In a buffered core of more than 32 KB, the base of the ring is 32,768
     * bytes after that of the core. Each distance from it must fit in a
     * signed word, and so must each distance from the base of the core to a
     * place in which init writes. rmac cuts off the operand of a
     * {@code jsr d16(a4)} without an error, so the test calculates the
     * distances from the macros in the listing and its symbol table.
     */
    @Test
    void everyOffsetFromTheRingsBaseIsAWord() throws IOException {
        int measured = 0;
        List<String> past = new ArrayList<>();
        for (Binaries.Binary binary : Binaries.all()) {
            if (!binary.name().endsWith("-buf.bin")
                    || Binaries.carried(binary.name()).length <= REACH) {
                continue;
            }
            String listing = listing(binary);
            Map<String, Long> symbols = new HashMap<>();
            Matcher symbol = SYMBOL.matcher(listing);
            while (symbol.find()) {
                symbols.put(symbol.group(1), (long) (int) Long.parseUnsignedLong(symbol.group(2), 16));
            }
            long base = Objects.requireNonNull(symbols.get("ymxr_base"),
                    binary.name() + ": no ymxr_base");
            long ring = base + REACH + 1;
            for (String line : listing.split("\n")) {
                Matcher code = LINE.matcher(line);
                if (!code.matches() || code.group(2).contains("\\")) {
                    continue;
                }
                String source = code.group(2);
                int comment = source.indexOf(';');
                if (comment >= 0) {
                    source = source.substring(0, comment);
                }
                Matcher from = FROM_BASE.matcher(source);
                while (from.find()) {
                    Long to = symbols.get(from.group(1));
                    if (to != null) {
                        measured++;
                        if (to - ring < -REACH - 1 || to - ring > REACH) {
                            past.add(binary.name() + ": " + source.strip() + ", " + (to - ring));
                        }
                    }
                }
                Matcher site = SITE.matcher(source);
                while (site.find()) {
                    Long to = symbols.get(site.group(1));
                    if (to != null) {
                        measured++;
                        if (to + 2 - base > REACH) {
                            past.add(binary.name() + ": " + source.strip() + ", " + (to + 2 - base));
                        }
                    }
                }
            }
        }
        assertTrue(measured > 0, "no buffered core past 32 KB has an offset from its base");
        assertEquals(List.of(), past, "an offset from the ring's base past a word");
    }

    /** The listing of a core, assembled as in the build. */
    private static String listing(Binaries.Binary binary) throws IOException {
        Path work = Files.createTempDirectory("ymxrreach");
        try {
            Path list = work.resolve("core.lst");
            List<String> command = new ArrayList<>(List.of(RMAC.toString(), "-m68000", "-fr",
                    "-i68k"));
            command.addAll(binary.defines());
            command.add("-l" + list);
            command.add("-o");
            command.add(work.resolve("core.bin").toString());
            command.add(Path.of("68k").resolve(binary.source()).toString());
            Process run = new ProcessBuilder(command).redirectErrorStream(true).start();
            String said = new String(run.getInputStream().readAllBytes(),
                    StandardCharsets.UTF_8);
            assertEquals(0, run.waitFor(), binary.name() + ": " + said);
            assertTrue(Files.exists(list), binary.name() + ": no listing");
            return Files.readString(list, StandardCharsets.ISO_8859_1);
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
