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
 * The reach of a displacement of a word. rmac truncates a PC-relative
 * operand whose label is more than 32,767 bytes away while the assembly
 * succeeds, so each core past 32 KB is assembled with a listing here, and
 * each operand of the form {@code label(pc)} and each word branch to a
 * label is measured against the label's address in the listing's symbol
 * table.
 */
class ReachTest {

    private static final Path RMAC = Path.of("rmac");

    /** The most bytes a displacement of a word reaches either way. */
    private static final int REACH = 32767;

    /** A listing line of code: its address, its bytes, its source. */
    private static final Pattern LINE = Pattern.compile(
            "^\\s*(?:\\d+\\s+)?([0-9A-F]{8})\\s+[0-9A-Fx]+\\s+[@-]?\\s*(.*)$");

    /** A symbol table entry: the name, its value in 16 hex digits, a type.
     *  A name after a dot is a local label: the table has one entry for
     *  each place that uses the name, in any order, so the name alone has
     *  no single value. */
    private static final Pattern SYMBOL = Pattern.compile(
            "(?<![.\\w])([A-Za-z_]\\w*) ([0-9A-F]{16})\\s+[a-z]");

    /** A PC-relative operand of a label, an offset of digits beside it. A
     *  local label is left out: it is between the same two labels as the
     *  operand. */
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

    /** An offset of a label from the ring's base, a word of a buffered
     *  core: a displacement from {@code a4} or the operand of a
     *  {@code jsr d16(a4)} of a frame's code (68k/player/emits.S). */
    private static final Pattern FROM_BASE = Pattern.compile("([A-Za-z_]\\w*)-ymxr_bbase\\b");

    /** An entry of the sites init writes the ring's addresses into: the
     *  offset of an immediate from the core's base, a signed word. */
    private static final Pattern SITE = Pattern.compile("([A-Za-z_]\\w*)\\+2-ymxr_base\\b");

    /**
     * Each offset of a buffered core past 32 KB from the ring's base,
     * 32,768 bytes past the core's base, is a signed word, and so is each
     * offset of a site init writes from the core's base. rmac masks the
     * operand of a {@code jsr d16(a4)} to a word, so a label past the
     * reach assembles; the expansions in the listing are measured against
     * its symbol table.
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

    /** The listing of a core, assembled as the build assembles it. */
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
