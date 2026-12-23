package org.ymxr;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Everything that the linker needs to know about a core (doc/LINKER.md): the
 * pieces that it can leave out, and the fields, which are the values that
 * change when it does. The build finds these by assembling each core several
 * times, and writes them next to the core as {@code <core>.pieces}.
 *
 * @param pieces the pieces, in the order of the core
 * @param masks the words in which the linker marks the blocks that it keeps
 * @param zeros the tables with the handlers of each effect, in which the
 *     linker writes 0 for a handler that it leaves out
 * @param twins the pieces of the second bank of handlers, each with the same
 *     piece of the first bank
 * @param aligns the pieces of padding whose size the linker calculates,
 *     before a lookup handler or before the second bank
 * @param fields the fields, in the order of the core
 */
record Pieces(List<Piece> pieces, List<Mask> masks, List<Zero> zeros, List<Twin> twins,
              List<Align> aligns, List<Field> fields) {

    /** The suffix of the file with this table, which is next to the core. */
    static final String SUFFIX = ".pieces";

    /** The sizes of the padding with which the build finds the fields. The
     *  small one changes every field, in its low byte. The wide one is a
     *  multiple of 256, so it only changes the high byte of a word, and does
     *  not change a byte field. */
    static final int PAD = 2;
    static final int WIDE_PAD = 256;

    /**
     * A piece: its name, {@code <block>_<n>}, the offset of its first byte in
     * the core, and that of the byte after its last.
     */
    record Piece(String name, int from, int to) {

        /** The block to which the piece belongs. */
        String block() {
            return name.substring(0, name.lastIndexOf('_'));
        }

        int size() {
            return to - from;
        }
    }

    /**
     * A mask: a word in the core, at the label {@code ymxr_k_<prefix>}. The
     * linker sets bit i if it keeps block {@code <prefix>i}. In the complete
     * core the bits of all blocks are set, except those of {@code four}: that
     * core does not use its handlers for the rows of a short loop
     * (68k/player/tables.S, ymxr_k_four).
     */
    record Mask(String prefix, int at) {
    }

    /**
     * A table of four words, at the label {@code ymxr_z_<prefix>}, with the
     * handler of a kind for each effect. A start compares the running handler
     * with it. If block {@code <prefix>i} is left out, the linker writes 0 in
     * word i.
     */
    record Zero(String prefix, int at) {
    }

    /**
     * A piece of the second bank of handlers, {@code copy}, and the same
     * piece in the first bank, {@code first}. They have the same size, and a
     * link keeps both or neither. The coefficients of {@code first} in a
     * field are for both together.
     */
    record Twin(String copy, String first) {
    }

    /**
     * A piece of padding, {@code gap}, whose size the linker calculates. In
     * the linked core, the byte at {@code base} after the gap must have the
     * same offset modulo 256 as the byte at {@code add} after {@code anchor}.
     *
     * <p>The gap before a lookup handler is for its read of a page. The
     * address of that byte must match the reference of its effect,
     * {@code add} after {@code ymxr_ref} (68k/player/lookup_ref.S). The
     * linker chooses the reference and writes it in the word at {@code word}.
     * If {@code word} is -1, {@code add} is a constant.
     */
    record Align(String gap, int base, int anchor, int add, int word) {
    }

    /**
     * A field: its offset, its width in bytes, and a coefficient c for each
     * piece that it refers across. Without such a piece, -c times the size of
     * the piece is added to the value.
     */
    record Field(int at, int width, Map<String, Integer> moves) {
    }

    /** Whether the build makes a table for this core, which it does for every
     *  core. */
    static boolean cuts(Binaries.Binary binary) {
        return binary.source().equals(Binaries.CORE.source());
    }

    /** The name of the file with the table of a core. */
    static String name(Binaries.Binary binary) {
        return binary.name().replace(".bin", SUFFIX);
    }

    /**
     * The table that is included for a core.
     *
     * @throws IllegalStateException if the classes do not have one for it
     */
    static Pieces carried(Binaries.Binary binary) {
        String name = name(binary);
        try (InputStream in = Pieces.class.getResourceAsStream(Binaries.CARRIED + name)) {
            if (in == null) {
                throw new IllegalStateException("no table carried at " + Binaries.CARRIED + name
                        + ": the build's binaries step writes it");
            }
            return read(new String(in.readAllBytes(), StandardCharsets.US_ASCII));
        } catch (IOException failed) {
            throw new UncheckedIOException(failed);
        }
    }

    /** The table as text, with a line for each piece, mask, zero, twin, align
     *  and field. */
    String text() {
        StringBuilder out = new StringBuilder();
        for (Piece piece : pieces) {
            out.append("piece ").append(piece.name()).append(' ').append(piece.from())
                    .append(' ').append(piece.to()).append('\n');
        }
        for (Mask mask : masks) {
            out.append("mask ").append(mask.at()).append(' ').append(mask.prefix())
                    .append('\n');
        }
        for (Zero zero : zeros) {
            out.append("zero ").append(zero.at()).append(' ').append(zero.prefix())
                    .append('\n');
        }
        for (Twin twin : twins) {
            out.append("twin ").append(twin.copy()).append(' ').append(twin.first())
                    .append('\n');
        }
        for (Align align : aligns) {
            out.append("align ").append(align.gap()).append(' ').append(align.base())
                    .append(' ').append(align.anchor()).append(' ').append(align.add());
            if (align.word() >= 0) {
                out.append(' ').append(align.word());
            }
            out.append('\n');
        }
        for (Field field : fields) {
            out.append("field ").append(field.at()).append(' ').append(field.width());
            // Successive pieces with the same coefficient are one word,
            // first..last+c.
            int first = -1;
            int last = -1;
            int c = 0;
            int written = 0;
            for (int i = 0; i <= pieces.size(); i++) {
                Integer move = i < pieces.size() ? field.moves().get(pieces.get(i).name()) : null;
                written += move == null ? 0 : 1;
                if (move != null && first >= 0 && i == last + 1 && move == c) {
                    last = i;
                    continue;
                }
                if (first >= 0) {
                    out.append(' ').append(pieces.get(first).name());
                    if (last > first) {
                        out.append("..").append(pieces.get(last).name());
                    }
                    out.append(c < 0 ? "" : "+").append(c);
                }
                first = move == null ? -1 : i;
                last = i;
                c = move == null ? 0 : move;
            }
            if (written != field.moves().size()) {
                throw new IllegalStateException("the field at " + field.at()
                        + " moves past a piece the table does not list");
            }
            out.append('\n');
        }
        return out.toString();
    }

    private static final Pattern MOVE = Pattern.compile(
            "([a-z][a-z0-9]*_[0-9]+)(?:\\.\\.([a-z][a-z0-9]*_[0-9]+))?([+-][0-9]+)");

    /**
     * Reads a table from text.
     *
     * @throws IllegalArgumentException for a line that is not one of these
     */
    static Pieces read(String text) {
        List<Piece> pieces = new ArrayList<>();
        List<Mask> masks = new ArrayList<>();
        List<Zero> zeros = new ArrayList<>();
        List<Twin> twins = new ArrayList<>();
        List<Align> aligns = new ArrayList<>();
        List<Field> fields = new ArrayList<>();
        Map<String, Integer> index = new HashMap<>();
        for (String line : text.split("\n")) {
            String[] word = line.split(" ");
            if (word[0].equals("piece") && word.length == 4) {
                pieces.add(new Piece(word[1], Integer.parseInt(word[2]),
                        Integer.parseInt(word[3])));
            } else if (word[0].equals("mask") && word.length == 3) {
                masks.add(new Mask(word[2], Integer.parseInt(word[1])));
            } else if (word[0].equals("zero") && word.length == 3) {
                zeros.add(new Zero(word[2], Integer.parseInt(word[1])));
            } else if (word[0].equals("twin") && word.length == 3) {
                twins.add(new Twin(word[1], word[2]));
            } else if (word[0].equals("align") && (word.length == 5 || word.length == 6)) {
                aligns.add(new Align(word[1], Integer.parseInt(word[2]),
                        Integer.parseInt(word[3]), Integer.parseInt(word[4]),
                        word.length == 6 ? Integer.parseInt(word[5]) : -1));
            } else if (word[0].equals("field") && word.length >= 4) {
                for (int k = index.size(); k < pieces.size(); k++) {
                    index.put(pieces.get(k).name(), k);
                }
                Map<String, Integer> moves = new TreeMap<>();
                for (int i = 3; i < word.length; i++) {
                    Matcher move = MOVE.matcher(word[i]);
                    int from = move.matches() ? index.getOrDefault(move.group(1), -1) : -1;
                    String end = move.matches() ? move.group(2) : null;
                    int to = end == null ? from : index.getOrDefault(end, -1);
                    if (from < 0 || to < from) {
                        throw new IllegalArgumentException("a field's move reads " + word[i]);
                    }
                    for (int k = from; k <= to; k++) {
                        moves.put(pieces.get(k).name(), Integer.parseInt(move.group(3)));
                    }
                }
                fields.add(new Field(Integer.parseInt(word[1]), Integer.parseInt(word[2]), moves));
            } else if (!line.isEmpty()) {
                throw new IllegalArgumentException("a line of a table reads " + line);
            }
        }
        return new Pieces(List.copyOf(pieces), List.copyOf(masks), List.copyOf(zeros),
                List.copyOf(twins), List.copyOf(aligns), List.copyOf(fields));
    }

    /** The result of the assembler: the bytes, and the labels of the text
     *  section with their offsets, from the listing of rmac. */
    record Assembly(byte[] code, Map<String, Integer> labels) {
    }

    /**
     * Makes the table of a core. It assembles the core again with padding
     * after each piece, and sees from the bytes that change which fields
     * refer across that piece (doc/LINKER.md, The library).
     *
     * @throws IllegalStateException if rmac fails, or if the padding changes
     *     the core in a way that a field cannot explain
     */
    static Pieces cut(Path rmac, Path sources, Binaries.Binary binary) throws IOException {
        Assembly base = assemble(rmac, sources, binary, List.of(), true);
        byte[] core = base.code();
        List<Piece> pieces = new ArrayList<>();
        for (Map.Entry<String, Integer> label : base.labels().entrySet()) {
            if (label.getKey().startsWith("ymxr_p_")) {
                String name = label.getKey().substring("ymxr_p_".length());
                Integer to = base.labels().get("ymxr_e_" + name);
                if (to == null) {
                    throw new IllegalStateException("piece " + name + " has no end");
                }
                pieces.add(new Piece(name, label.getValue(), to));
            }
        }
        // if two pieces begin at the same offset, a gap of 0 bytes comes
        // first
        pieces.sort(Comparator.comparingInt(Piece::from).thenComparingInt(Piece::to));
        List<Mask> masks = new ArrayList<>();
        for (Map.Entry<String, Integer> label : base.labels().entrySet()) {
            if (label.getKey().startsWith("ymxr_k_")) {
                masks.add(new Mask(label.getKey().substring("ymxr_k_".length()),
                        label.getValue()));
            }
        }
        masks.sort(Comparator.comparingInt(Mask::at));
        List<Zero> zeros = new ArrayList<>();
        for (Map.Entry<String, Integer> label : base.labels().entrySet()) {
            if (label.getKey().startsWith("ymxr_z_")) {
                zeros.add(new Zero(label.getKey().substring("ymxr_z_".length()),
                        label.getValue()));
            }
        }
        zeros.sort(Comparator.comparingInt(Zero::at));
        Map<Integer, Integer> widths = new TreeMap<>();
        Map<Integer, Map<String, Integer>> moves = new TreeMap<>();
        // A piece of the second bank and the same piece of the first one are
        // padded together, so that they stay the same. The coefficient of the
        // first is then the sum for both, which is right because the linker
        // also leaves out both or neither.
        Map<String, List<Piece>> twins = new LinkedHashMap<>();
        Set<String> copies = new java.util.HashSet<>();
        for (Piece piece : pieces) {
            twins.put(piece.name(), new ArrayList<>(List.of(piece)));
        }
        Map<String, Piece> named = new LinkedHashMap<>();
        for (Piece piece : pieces) {
            named.put(piece.name(), piece);
        }
        for (String label : base.labels().keySet()) {
            if (!label.startsWith("ymxr_t_")) {
                continue;
            }
            String[] two = label.substring("ymxr_t_".length()).split("__");
            Piece piece = named.get(two[0]);
            Piece first = two.length == 2 ? named.get(two[1]) : null;
            if (piece == null || first == null) {
                throw new IllegalStateException(binary.name() + ": the twin label " + label
                        + " names no two pieces");
            }
            if (first.size() != piece.size()) {
                throw new IllegalStateException(binary.name() + ": piece " + piece.name()
                        + " is " + piece.size() + " bytes, and " + first.name() + ", which it"
                        + " copies, " + first.size());
            }
            twins.computeIfAbsent(first.name(), k -> new ArrayList<>()).add(piece);
            copies.add(piece.name());
        }
        // The core with the lookup has padding that depends on offsets modulo
        // 256. The padding here is therefore 256 and 512 bytes, which does
        // not change that. Every field of this core is a word, of which only
        // the high byte changes.
        List<Align> aligns = new ArrayList<>();
        for (Piece piece : pieces) {
            Integer at = base.labels().get("ymxr_a_" + piece.name());
            Integer anchor = base.labels().get("ymxr_r_" + piece.name());
            Integer add = base.labels().get("ymxr_n_" + piece.name());
            Integer word = base.labels().get("ymxr_w_" + piece.name());
            if (at != null && anchor != null && add != null) {
                aligns.add(new Align(piece.name(), at - piece.to(), anchor, add,
                        word == null ? -1 : word));
            }
        }
        boolean aligned = !aligns.isEmpty();
        int smallPad = aligned ? WIDE_PAD : PAD;
        int widePad = aligned ? 2 * WIDE_PAD : WIDE_PAD;
        for (Piece piece : pieces) {
            if (copies.contains(piece.name())) {
                continue;
            }
            List<Piece> padding = twins.getOrDefault(piece.name(), List.of(piece));
            byte[] small = padded(rmac, sources, binary, padding, smallPad, core.length);
            byte[] wide = padded(rmac, sources, binary, padding, widePad, core.length);
            boolean[] taken = new boolean[core.length];
            for (int i = 0; i < core.length; i++) {
                if (small[i] == core[i] || taken[i]) {
                    continue;
                }
                // The field is a word if the wide padding changes this byte
                // or the one before it, and otherwise a byte. In the core
                // with the lookup it is always a word at an even offset,
                // whose high byte changes.
                int at;
                int width;
                if (aligned) {
                    if ((i & 1) != 0) {
                        throw new IllegalStateException(binary.name() + ": the byte at " + i
                                + " moves with a pad of " + smallPad + " past " + piece.name()
                                + ", and a field of an aligned core is a word");
                    }
                    at = i;
                    width = 2;
                } else if (i > 0 && wide[i - 1] != core[i - 1] && !taken[i - 1]) {
                    at = i - 1;
                    width = 2;
                } else if (wide[i] != core[i]) {
                    at = i;
                    width = 2;
                } else {
                    at = i;
                    width = 1;
                }
                // A change is calculated modulo the width of the field. In a
                // core above 32 KB the padding can bring a displacement
                // outside the range of a signed word. This does not matter,
                // because a link only makes the distances smaller.
                int was = value(core, at, width);
                int c = wrapped(value(small, at, width) - was, width);
                int far = wrapped(value(wide, at, width) - was, width);
                if (c % smallPad != 0 || far != c / smallPad * widePad) {
                    throw new IllegalStateException(binary.name() + ": the field at " + at
                            + " moves " + c + " with a pad of " + smallPad + " past "
                            + piece.name() + " and " + far + " with " + widePad);
                }
                Integer known = widths.putIfAbsent(at, width);
                if (known != null && known != width) {
                    throw new IllegalStateException(binary.name() + ": the field at " + at
                            + " is " + known + " bytes past one piece and " + width
                            + " past " + piece.name());
                }
                moves.computeIfAbsent(at, k -> new TreeMap<>()).put(piece.name(), c / smallPad);
                for (int j = at; j < at + width; j++) {
                    taken[j] = true;
                }
            }
            for (int i = 0; i < core.length; i++) {
                if (wide[i] != core[i] && !taken[i]) {
                    throw new IllegalStateException(binary.name() + ": the byte at " + i
                            + " moves with a pad of " + widePad + " past " + piece.name()
                            + " and with " + smallPad + " not");
                }
            }
        }
        List<Field> fields = new ArrayList<>();
        for (Map.Entry<Integer, Integer> width : widths.entrySet()) {
            fields.add(new Field(width.getKey(), width.getValue(),
                    new LinkedHashMap<>(moves.get(width.getKey()))));
        }
        List<Twin> twinned = new ArrayList<>();
        for (Map.Entry<String, List<Piece>> twin : twins.entrySet()) {
            for (Piece copy : twin.getValue()) {
                if (!copy.name().equals(twin.getKey())) {
                    twinned.add(new Twin(copy.name(), twin.getKey()));
                }
            }
        }
        return new Pieces(List.copyOf(pieces), List.copyOf(masks), List.copyOf(zeros),
                List.copyOf(twinned), List.copyOf(aligns), List.copyOf(fields));
    }

    /** The core assembled with {@code pad} bytes after each of these pieces,
     *  and then without those bytes, so that every byte is at its offset in
     *  the core. */
    private static byte[] padded(Path rmac, Path sources, Binaries.Binary binary,
                                 List<Piece> padding, int pad, int length) throws IOException {
        List<String> defines = new ArrayList<>(List.of("-dYMXR_PADSIZE=" + pad));
        for (Piece piece : padding) {
            defines.add("-dYMXR_PAD_" + piece.name() + "=1");
        }
        byte[] code = assemble(rmac, sources, binary, defines, false).code();
        String name = padding.get(0).name();
        if (code.length != length + pad * padding.size()) {
            throw new IllegalStateException(binary.name() + " is "
                    + (code.length - length) + " bytes longer with a pad of " + pad
                    + " past " + name + " and its copies: a branch past it has the size rmac"
                    + " picks by its distance");
        }
        List<Piece> order = new ArrayList<>(padding);
        order.sort(Comparator.comparingInt(Piece::to));
        byte[] out = new byte[length];
        int from = 0;
        int to = 0;
        for (Piece piece : order) {
            System.arraycopy(code, from, out, to, piece.to() - to);
            from += piece.to() - to + pad;
            to = piece.to();
        }
        System.arraycopy(code, from, out, to, length - to);
        return out;
    }

    /** The difference of two values of a field, as a signed number of its
     *  width. */
    private static int wrapped(int difference, int width) {
        return width == 1 ? (byte) difference : (short) difference;
    }

    /** The signed value of a field. */
    static int value(byte[] code, int at, int width) {
        return width == 1 ? code[at] : (short) Tune.getWord(code, at);
    }

    /**
     * Assembles a binary with rmac and these extra defines. With
     * {@code listed} it also reads the listing, for the labels of the text
     * section.
     */
    static Assembly assemble(Path rmac, Path sources, Binaries.Binary binary, List<String> more,
                             boolean listed) throws IOException {
        Path work = Files.createTempDirectory("ymxr68k");
        try {
            Path out = work.resolve(binary.name());
            Path list = work.resolve("listing");
            List<String> command = new ArrayList<>(
                    List.of(rmac.toString(), "-m68000", "-fr", "-i" + sources));
            command.addAll(binary.defines());
            command.addAll(more);
            if (listed) {
                command.add("-l" + list);
            }
            command.add("-o");
            command.add(out.toString());
            command.add(sources.resolve(binary.source()).toString());
            Process run = new ProcessBuilder(command).redirectErrorStream(true).start();
            byte[] said = run.getInputStream().readAllBytes();
            if (run.waitFor() != 0 || !Files.exists(out)) {
                throw new IllegalStateException(rmac + " gave "
                        + new String(said, StandardCharsets.UTF_8).trim());
            }
            Map<String, Integer> labels = new LinkedHashMap<>();
            if (listed) {
                // the symbol table at the end of the listing: a name, its
                // value in sixteen hexadecimal digits, and t for a label in
                // the text section
                for (String line : Files.readAllLines(list, StandardCharsets.ISO_8859_1)) {
                    String[] part = line.trim().split("\\s+");
                    for (int i = 0; i + 2 < part.length; i += 3) {
                        boolean text = part[i + 2].equals("t");
                        boolean added = part[i + 2].equals("a") && part[i].startsWith("ymxr_n_");
                        if ((text || added) && part[i + 1].length() == 16) {
                            try {
                                labels.putIfAbsent(part[i], (int) Long.parseLong(part[i + 1], 16));
                            } catch (NumberFormatException notOne) {
                                // a line of code, not of the symbol table
                            }
                        }
                    }
                }
            }
            return new Assembly(Files.readAllBytes(out), labels);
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
