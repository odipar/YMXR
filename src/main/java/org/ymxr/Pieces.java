package org.ymxr;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Everything that the linker needs of a core (doc/LINKER.md): the pieces that
 * it can leave out, and the fields, which are the values that change when it
 * does. The build finds these by assembling each core several times, and
 * writes them next to the core as {@code <core>.pieces}.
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
 * @param sources the words that depend on the room for sources in the
 *     workspace, in the order of the number that is subtracted
 * @param slots the words that depend on the size of the two slots in the
 *     workspace of a buffered core, in the same order
 */
record Pieces(List<Piece> pieces, List<Mask> masks, List<Zero> zeros, List<Twin> twins,
              List<Align> aligns, List<Field> fields, List<Room> sources, List<Room> slots) {

    /** The suffix of the file with this table, which is next to the core. */
    static final String SUFFIX = ".pieces";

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

    /**
     * A word that depends on the size of the workspace: its offset, and the
     * number that is subtracted from it for each source less, or for each
     * byte that a slot is smaller.
     */
    record Room(int at, int by) {
    }

    /** The sources for which the complete core has room: a source column has
     *  seven bits. */
    static final int MOST_SOURCES = 127;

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

    /** The table as text, with a line for each piece, mask, zero, twin, align,
     *  field, and word that depends on the size of the workspace. */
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
        rooms(out, "sources", sources);
        rooms(out, "slots", slots);
        return out.toString();
    }

    /** Adds a line for each number that is subtracted: the number, and the
     *  offsets of its words. */
    private static void rooms(StringBuilder out, String kind, List<Room> rooms) {
        for (int i = 0; i < rooms.size(); i++) {
            if (i == 0 || rooms.get(i - 1).by() != rooms.get(i).by()) {
                out.append(i == 0 ? "" : "\n").append(kind).append(' ').append(rooms.get(i).by());
            }
            out.append(' ').append(rooms.get(i).at());
        }
        out.append(rooms.isEmpty() ? "" : "\n");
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
        List<Room> sources = new ArrayList<>();
        List<Room> slots = new ArrayList<>();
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
            } else if ((word[0].equals("sources") || word[0].equals("slots"))
                    && word.length >= 3) {
                for (int i = 2; i < word.length; i++) {
                    (word[0].equals("sources") ? sources : slots).add(
                            new Room(Integer.parseInt(word[i]), Integer.parseInt(word[1])));
                }
            } else if (!line.isEmpty()) {
                throw new IllegalArgumentException("a line of a table reads " + line);
            }
        }
        return new Pieces(List.copyOf(pieces), List.copyOf(masks), List.copyOf(zeros),
                List.copyOf(twins), List.copyOf(aligns), List.copyOf(fields),
                List.copyOf(sources), List.copyOf(slots));
    }

    /**
     * Makes the table of a core. It assembles the core again with padding
     * after each piece, and sees from the bytes that change which fields
     * refer across that piece (doc/LINKER.md, The library). It does the same
     * with less room in the workspace. {@code tree} is the directory of the
     * sources.
     *
     * @throws IllegalStateException if rmac fails, or if the padding changes
     *     the core in a way that a field cannot explain
     */
    static Pieces cut(Path rmac, Path tree, Binaries.Binary binary) throws IOException {
        Assembly base = assemble(rmac, tree, binary, List.of(), true);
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
        // A piece of the second bank and the same piece of the first one are
        // padded together, so that they stay the same. The coefficient of the
        // first is then the sum for both, which is right because the linker
        // also leaves out both or neither.
        Map<String, List<Piece>> twins = new LinkedHashMap<>();
        Map<String, String> firsts = new HashMap<>();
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
            firsts.put(piece.name(), first.name());
        }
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
        List<String> names = new ArrayList<>();
        for (Piece piece : pieces) {
            names.add(firsts.getOrDefault(piece.name(), piece.name()));
        }
        List<Field> fields = new FieldSearch(binary.name(), core, names, (set, pad) ->
                padded(rmac, tree, binary, pieces.stream()
                        .filter(piece -> set.contains(
                                firsts.getOrDefault(piece.name(), piece.name())))
                        .toList(), pad, core.length)).fields(!aligns.isEmpty());
        reaches(binary.name(), core, fields);
        List<Twin> twinned = new ArrayList<>();
        for (Map.Entry<String, List<Piece>> twin : twins.entrySet()) {
            for (Piece copy : twin.getValue()) {
                if (!copy.name().equals(twin.getKey())) {
                    twinned.add(new Twin(copy.name(), twin.getKey()));
                }
            }
        }
        List<Room> sources = rooms(rmac, tree, binary, core, "YMXR_SOURCES", MOST_SOURCES,
                1, 0);
        int flags = Tune.getWord(core, Sndh.CORE_FLAGS_AT);
        List<Room> slots = List.of();
        if ((flags & Sndh.CORE_BUFFERED) != 0 && (flags & Sndh.CORE_DEFER) == 0) {
            int most = Tune.getWord(core, Sndh.frameAt(flags));
            slots = rooms(rmac, tree, binary, core, "YMXR_SLOT", most, 2, Sndh.SLOT_END);
        }
        return new Pieces(List.copyOf(pieces), List.copyOf(masks), List.copyOf(zeros),
                List.copyOf(twinned), List.copyOf(aligns), List.copyOf(fields), sources, slots);
    }

    /**
     * The words of a core that depend on the define {@code name}, with the
     * value {@code most} in the complete core. It assembles the core with the
     * value {@code step} lower, and with {@code least} to check that each
     * word changes in proportion.
     *
     * @throws IllegalStateException if the core with another value has another
     *     length, or a word that does not change in proportion
     */
    private static List<Room> rooms(Path rmac, Path sources, Binaries.Binary binary, byte[] core,
                                    String name, int most, int step, int least)
            throws IOException {
        byte[] lower = assemble(rmac, sources, binary,
                List.of("-d" + name + "=" + (most - step)), false).code();
        byte[] lowest = assemble(rmac, sources, binary,
                List.of("-d" + name + "=" + least), false).code();
        if (lower.length != core.length || lowest.length != core.length) {
            throw new IllegalStateException(binary.name() + ": " + name
                    + " changes the length of the core");
        }
        List<Room> rooms = new ArrayList<>();
        for (int at = 0; at + 1 < core.length; at += 2) {
            int by = value(core, at, 2) - value(lower, at, 2);
            if (by % step != 0 || (short) (value(core, at, 2) - by / step * (most - least))
                    != value(lowest, at, 2)) {
                throw new IllegalStateException(binary.name() + ": the word at " + at
                        + " does not change in proportion to " + name);
            }
            if (by != 0) {
                rooms.add(new Room(at, by / step));
            }
        }
        if ((core.length & 1) != 0 && core[core.length - 1] != lowest[core.length - 1]) {
            throw new IllegalStateException(binary.name() + ": the last byte depends on " + name);
        }
        rooms.sort(Comparator.comparingInt(Room::by));
        return List.copyOf(rooms);
    }

    /**
     * Checks the displacements of the instructions that are relative to the
     * program counter and not a branch, such as a {@code lea}. For a forward
     * displacement of 32,768 to 65,535 bytes rmac does not report an error.
     * The value in the core is then negative, though every piece between the
     * two ends comes after the instruction. In a table the word before a field
     * can be a field as well, so it is not the first word of an instruction.
     *
     * @param name the name of the core
     * @param fields every field of the core
     * @throws IllegalStateException if a displacement is so long
     */
    static void reaches(String name, byte[] core, List<Field> fields) {
        Set<Integer> words = new HashSet<>();
        for (Field field : fields) {
            words.add(field.at() + field.width() - 2);
        }
        for (Field field : fields) {
            if (field.width() == 2 && field.at() >= 2 && !words.contains(field.at() - 2)
                    && (Tune.getWord(core, field.at() - 2) & 0x3F) == 0x3A
                    && value(core, field.at(), 2) < 0
                    && field.moves().values().stream().allMatch(by -> by > 0)) {
                throw new IllegalStateException(name + ": the displacement at " + field.at()
                        + " is " + Tune.getWord(core, field.at())
                        + " bytes, and the most is 32767");
            }
        }
    }

    /** The core assembled with {@code pad} bytes after each of these pieces,
     *  and then without those bytes, so that every byte is at its offset in
     *  the core. */
    static byte[] padded(Path rmac, Path sources, Binaries.Binary binary, List<Piece> padding,
                         int pad, int length) throws IOException {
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

    /** The signed value of a field. */
    static int value(byte[] code, int at, int width) {
        return width == 1 ? code[at] : (short) Tune.getWord(code, at);
    }

    /** The result of the assembler: the bytes, and the labels of the text
     *  section with their offsets. */
    record Assembly(byte[] code, Map<String, Integer> labels) {
    }

    /**
     * Assembles a binary with rmac and these extra defines. With
     * {@code labels} it assembles a second time, into an object file, and
     * reads the labels from it.
     */
    static Assembly assemble(Path rmac, Path sources, Binaries.Binary binary, List<String> more,
                             boolean labels) throws IOException {
        byte[] code = run(rmac, sources, binary, more, "-fr");
        return new Assembly(code, labels ? labels(run(rmac, sources, binary, more, "-fb"))
                : Map.of());
    }

    /** The file that rmac writes in this format: {@code -fr} for only the
     *  bytes, and {@code -fb} for an object file. */
    private static byte[] run(Path rmac, Path sources, Binaries.Binary binary, List<String> more,
                              String format) throws IOException {
        Path work = Files.createTempDirectory("ymxr68k");
        Path out = work.resolve(binary.name());
        try {
            List<String> command = new ArrayList<>(
                    List.of(rmac.toString(), "-m68000", format, "-i" + sources));
            command.addAll(binary.defines());
            command.addAll(more);
            command.add("-o");
            command.add(out.toString());
            command.add(sources.resolve(binary.source()).toString());
            Process run = new ProcessBuilder(command).redirectErrorStream(true).start();
            byte[] said = run.getInputStream().readAllBytes();
            if (run.waitFor() != 0 || !Files.exists(out)) {
                throw new IllegalStateException(rmac + " gave "
                        + new String(said, StandardCharsets.UTF_8).trim());
            }
            return Files.readAllBytes(out);
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(stopped);
        } finally {
            Files.deleteIfExists(out);
            Files.delete(work);
        }
    }

    /**
     * The labels of the text section in an object file, with their offsets,
     * and the constants whose name begins with {@code ymxr_n_}. A listing has
     * the same labels, but for rmac it is forty times the work.
     *
     * <p>The format is a.out with big-endian numbers: a header of 32 bytes,
     * the sections with their relocations, the symbols and their names. The
     * header has the sizes of the text, the data, the symbols and the two
     * blocks of relocations, at 4, 8, 16, 24 and 28. A symbol is 12 bytes: the
     * offset of its name, its type at 4, and its value at 8.
     */
    private static Map<String, Integer> labels(byte[] file) {
        ByteBuffer object = ByteBuffer.wrap(file);
        int symbols = 32 + object.getInt(4) + object.getInt(8) + object.getInt(24)
                + object.getInt(28);
        int names = symbols + object.getInt(16);
        Map<String, Integer> labels = new TreeMap<>();
        for (int at = symbols; at < names; at += 12) {
            int from = names + object.getInt(at);
            int to = from;
            while (file[to] != 0) {
                to++;
            }
            String name = new String(file, from, to - from, StandardCharsets.ISO_8859_1);
            int type = file[at + 4] & ~EXTERNAL;
            if (type == TEXT || type == ABSOLUTE && name.startsWith("ymxr_n_")) {
                labels.putIfAbsent(name, object.getInt(at + 8));
            }
        }
        return labels;
    }

    /** The types of the symbols in an object file, and the bit for one that
     *  other files can use. */
    private static final int EXTERNAL = 1;
    private static final int ABSOLUTE = 2;
    private static final int TEXT = 4;
}
