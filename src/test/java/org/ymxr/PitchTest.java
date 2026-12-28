package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import org.dtx.Table;
import org.junit.jupiter.api.Test;
import org.ymxr.Pitch.Pair;
import org.ymxr.Pitch.Scale;

/**
 * Tests the pitch block (SPEC.md 3.7), and what the tools make of a tune file
 * with one, with the same cases as in the Go tree. The tunes are those of
 * {@link BuiltTunes#pitched}, {@link BuiltTunes#pitchedCut} and
 * {@link BuiltTunes#pitchedParts}.
 */
final class PitchTest {

    /** The parts of a block that a case can change. */
    private static final class Parts {
        final List<Scale> scales = new ArrayList<>(List.of(new Scale(1000 << 16, 400, 1024),
                new Scale(40 << 16, 90, 128)));
        final List<Pair> pairs = new ArrayList<>(List.of(new Pair(0, 2, Pitch.TARGET, 3, 0),
                new Pair(2, 2, Pitch.TARGET + 1, 3, 0), new Pair(1, 5, Pitch.BUZZER, 2, 1)));

        Pitch pitch() {
            return new Pitch(scales, pairs, List.of(List.of(0, 1), List.of(2)),
                    List.of(List.of(-16383, 10, 16383), List.of(0, 0, 0), List.of(21, 6)));
        }
    }

    /** A block with two sources. The first has a pair on two effects, and the
     *  second is for the buzzer. The first detune has the longest distance
     *  that a word of bytes can have, in both directions. */
    private static Pitch chords() {
        return new Parts().pitch();
    }

    @Test
    void aPitchBlockReadsBack() {
        byte[] block = chords().bytes();
        for (boolean cuts : new boolean[] {false, true}) {
            assertEquals(chords(), Pitch.read(block, 0, block.length, 5, cuts));
        }
    }

    /** In version 18 a pair has three flags above the number of its detunes. In
     *  version 17 these bits are part of that number (SPEC.md 3.7). */
    @Test
    void aPairHasThreeFlagsInVersion18() {
        Parts parts = new Parts();
        parts.pairs.set(0, new Pair(0, 2, Pitch.TARGET, 3, 0, true, false, false));
        parts.pairs.set(1, new Pair(2, 2, Pitch.TARGET + 1, 3, 0, true, true, false));
        parts.pairs.set(2, new Pair(1, 5, Pitch.BUZZER, 2, 1, true, true, true));
        byte[] block = parts.pitch().bytes();
        byte[] plain = chords().bytes();
        int[] words = {0x8002, 0xC002, 0xE001};
        for (int i = 0; i < words.length; i++) {
            int at = Pitch.HEAD + Pitch.PAIR * i + 6;
            assertEquals(words[i], Tune.getWord(block, at), "the word of pair " + (i + 1));
            Tune.putWord(plain, at, words[i]);
        }
        assertArrayEquals(plain, block, "the flags are only in these words");
        assertEquals(parts.pitch(), Pitch.read(block, 0, block.length, 5, true));
        String rest = " detunes at 48 of the pitch block, and it is 1 to 256 inside the block";
        assertEquals("the list of pair 1 is 32770" + rest,
                assertThrows(IllegalArgumentException.class,
                        () -> Pitch.read(block, 0, block.length, 5, false)).getMessage());
        for (int bit = 0x1000; bit > 0x100; bit /= 2) {
            Tune.putWord(block, Pitch.HEAD + 6, 0x8002 | bit);
            assertEquals("the list of pair 1 is " + (2 + bit) + rest,
                    assertThrows(IllegalArgumentException.class,
                            () -> Pitch.read(block, 0, block.length, 5, true)).getMessage());
        }
    }

    /** The bytes of a pair in the workspace: the padding before its two chains,
     *  the chains with the bytes before their rows, and its record. */
    private static int pair(int row, int head, int rows, int record) {
        return row - 2 + 2 * (head + row * rows) + record;
    }

    /** The workspace of version 18 has more bytes before the rows of a chain,
     *  and in the record of each pair. A pair with the third flag has three
     *  chains. The third pair is for the buzzer, with 4 rows. The last term is
     *  the longest chain, once for each 65,536 bytes. */
    @Test
    void theWorkspaceOfVersion18() {
        Table tone = Table.of(8, 0, 1, new byte[][] {{0, 1, 2, 1, 0, 1, 2, (byte) 0x81}});
        Table buzzer = Table.of(4, 0, 1, new byte[][] {{0x08, 0x1A, 0x0C, (byte) 0x9E}});
        List<Table> sources = Arrays.asList(null, tone, null, null, buzzer);
        int shared = Tune.align(2 * (400 + 90))
                + Pitch.SOURCE_BYTES + Pitch.parts(new int[] {0, 1, 2, 1, 0, 1, 2, 1}, 3, false)
                + Pitch.SOURCE_BYTES + Pitch.parts(new int[] {0, 1, 0, 1}, 2, true);
        record Room(boolean cuts, boolean[][] flags, int want) {
        }
        boolean[] none = {false, false, false};
        boolean[] cut = {true, false, false};
        boolean[] waits = {true, true, false};
        boolean[] again = {true, true, true};
        for (Room one : List.of(
                new Room(false, new boolean[][] {none, none, none},
                        2 * pair(32, 0, 8, 44) + pair(64, 0, 4, 44) + 256),
                new Room(true, new boolean[][] {none, none, none},
                        2 * pair(32, 32, 8, 68) + pair(64, 64, 4, 68) + 320),
                new Room(true, new boolean[][] {cut, none, none}, pair(32, 128, 8, 68)
                        + pair(32, 32, 8, 68) + pair(64, 64, 4, 68) + 384),
                new Room(true, new boolean[][] {cut, waits, waits}, pair(32, 128, 8, 68)
                        + pair(32, 192, 8, 68) + pair(64, 192, 4, 68) + 448),
                new Room(true, new boolean[][] {cut, waits, again}, pair(32, 128, 8, 68)
                        + pair(32, 192, 8, 68) + pair(64, 192, 4, 68) + 448 + 448))) {
            Parts parts = new Parts();
            for (int i = 0; i < one.flags.length; i++) {
                Pair pair = parts.pairs.get(i);
                parts.pairs.set(i, new Pair(pair.effect(), pair.source(), pair.target(),
                        pair.levels(), pair.list(), one.flags[i][0], one.flags[i][1],
                        one.flags[i][2]));
            }
            assertEquals(Tune.align(shared + one.want), parts.pitch().room(sources, one.cuts),
                    "version 18 is " + one.cuts + ", with the flags "
                            + Arrays.deepToString(one.flags));
        }
    }

    /** A case for the errors of a block: a change of a block that is right, as
     *  a structure or in its bytes, and the message. */
    private record Case(Consumer<Parts> change, Consumer<byte[]> bytes, String message) {

        static Case of(Consumer<Parts> change, String message) {
            return new Case(change, block -> { }, message);
        }

        static Case bytes(Consumer<byte[]> change, String message) {
            return new Case(parts -> { }, change, message);
        }
    }

    /** The errors of a block (SPEC.md 3.3.4). */
    @Test
    void theErrorsOfAPitchBlock() {
        String together = ": the pairs of a source are next to each other, with one number of"
                + " levels and one scale";
        List<Case> cases = List.of(
                Case.of(p -> p.scales.set(1, new Scale(40 << 16, 16385, 128)), "scale 2 of the"
                        + " pitch block has 16385 entries, 128 in an octave: a scale has at most"
                        + " 16384, and an octave 128 times a power of two"),
                Case.of(p -> p.scales.set(0, new Scale(1000 << 16, 400, 384)), "scale 1 of the"
                        + " pitch block has 400 entries, 384 in an octave: a scale has at most"
                        + " 16384, and an octave 128 times a power of two"),
                Case.of(p -> p.scales.set(0, new Scale(268402688, 400, 1024)), "scale 1 of the"
                        + " pitch block has a period of 268402688 for entry 0: it has 1 to"
                        + " 268402687, which is 65536 times the period"),
                Case.of(p -> p.scales.set(1, new Scale(1 << 31, 90, 128)), "scale 2 of the pitch"
                        + " block has a period of 2147483648 for entry 0: it has 1 to 2147483647,"
                        + " which is 65536 times the period"),
                Case.of(p -> p.scales.set(1, new Scale(0, 90, 128)), "scale 2 of the pitch block"
                        + " has a period of 0 for entry 0: it has 1 to 2147483647, which is 65536"
                        + " times the period"),
                Case.bytes(b -> b[17] = 100, "the pitch block at 0 is outside the file"),
                Case.bytes(b -> b[17] = 0, "the pitch block has 0 pairs, and it has 1 at least"),
                Case.of(p -> p.pairs.set(0, new Pair(4, 2, Pitch.TARGET, 3, 0)), "pair 1 of the"
                        + " pitch block is effect 4 and source 2, and it is an effect of 0 to 3"
                        + " and a source of 1 to 5"),
                Case.of(p -> p.pairs.set(2, new Pair(1, 6, Pitch.BUZZER, 2, 1)), "pair 3 of the"
                        + " pitch block is effect 1 and source 6, and it is an effect of 0 to 3"
                        + " and a source of 1 to 5"),
                Case.bytes(b -> b[Pitch.HEAD + 2] = 4, "pair 1 of the pitch block is target 35"
                        + " with 3 levels, and it is 31 to 33 with 2 to 16, or 34 with 2 to 8"),
                Case.bytes(b -> b[Pitch.HEAD + 19] = 9, "pair 3 of the pitch block is target 34"
                        + " with 9 levels, and it is 31 to 33 with 2 to 16, or 34 with 2 to 8"),
                Case.of(p -> p.scales.set(1, new Scale(40 << 16, 0, 128)), "pair 3 of the pitch"
                        + " block is target 34, whose scale has 0 entries"),
                Case.of(p -> p.pairs.set(1, new Pair(0, 2, Pitch.TARGET + 1, 3, 0)), "pairs 1 and"
                        + " 2 of the pitch block are both effect 0 and source 2"),
                Case.of(p -> Collections.swap(p.pairs, 1, 2), "pairs 1 and 3 of the pitch block"
                        + " are both source 2" + together),
                Case.of(p -> p.pairs.set(1, new Pair(2, 2, Pitch.TARGET + 1, 2, 0)), "pairs 1 and"
                        + " 2 of the pitch block are both source 2" + together),
                Case.of(p -> p.pairs.set(1, new Pair(2, 2, Pitch.BUZZER, 3, 0)), "pairs 1 and 2"
                        + " of the pitch block are both source 2" + together),
                Case.bytes(b -> b[Pitch.HEAD + 7] = 0, "the list of pair 1 is 0 detunes at 48 of"
                        + " the pitch block, and it is 1 to 256 inside the block"),
                Case.bytes(b -> b[Pitch.HEAD + 4] = 1, "the list of pair 1 is 2 detunes at 304 of"
                        + " the pitch block, and it is 1 to 256 inside the block"),
                Case.bytes(b -> Tune.putWord(b, 50, 0x8000), "detune 1 of pair 1 is 32768 bytes"
                        + " after the start of its list, and a list reaches 32767 bytes"),
                Case.bytes(b -> b[50] = 1, "detune 1 of pair 1 is outside the pitch block"),
                Case.bytes(b -> b[55]++, "detune 0 of pair 1 has an odd distance"));
        for (Case one : cases) {
            Parts parts = new Parts();
            one.change().accept(parts);
            byte[] block = parts.pitch().bytes();
            one.bytes().accept(block);
            for (boolean cuts : new boolean[] {false, true}) {
                assertEquals(one.message(), assertThrows(IllegalArgumentException.class,
                        () -> Pitch.read(block, 0, block.length, 5, cuts)).getMessage());
            }
        }
    }

    /** The detunes of a file can have bytes in common, and a bound tune has
     *  them apart. The reader calculates the size of that block, which has the
     *  same limits (SPEC.md 3.7). Here each source has 256 detunes of 16
     *  levels, and each detune begins 2 bytes after the one before it. */
    @Test
    void theLimitsOfABlockWhoseDetunesOverlap() {
        byte[] three = overlapping(3);
        assertEquals(768, Pitch.read(three, 0, three.length, 3, false).detunes().size());
        byte[] four = overlapping(4);
        assertEquals("the pitch block of the tune has a detune 32768 bytes after the start of its"
                + " list, and a list reaches 32767 bytes",
                assertThrows(IllegalArgumentException.class,
                        () -> Pitch.read(four, 0, four.length, 4, false)).getMessage());
        byte[] eight = overlapping(8);
        assertEquals("the pitch block of the tune is 69720 bytes, and a pitch block is 65535"
                + " bytes at most", assertThrows(IllegalArgumentException.class,
                        () -> Pitch.read(eight, 0, eight.length, 8, false)).getMessage());
    }

    /** A block of this kind with a number of sources. */
    private static byte[] overlapping(int sources) {
        int lists = Pitch.HEAD + Pitch.PAIR * sources;
        int detunes = lists + 512 * sources;
        byte[] block = Arrays.copyOf(Arrays.copyOf(chords().bytes(), 16),
                detunes + 512 * sources + 30);
        Tune.putWord(block, 16, sources);
        for (int i = 0; i < sources; i++) {
            int pair = Pitch.HEAD + Pitch.PAIR * i;
            block[pair + 1] = (byte) (i + 1);
            block[pair + 3] = 16;
            Tune.putWord(block, pair + 4, lists + 512 * i);
            Tune.putWord(block, pair + 6, 256);
            for (int k = 0; k < 256; k++) {
                Tune.putWord(block, lists + 512 * i + 2 * k, detunes - lists + 2 * k);
            }
        }
        return block;
    }

    /** The table of BINARIES.md 1.6 has the bytes of these sources. */
    @Test
    void theBytesOfAPitchSource() throws IOException {
        int[] line = new int[16];
        Arrays.setAll(line, i -> 15 - i);
        String text = Files.readString(Path.of("doc", "BINARIES.md"));
        bytes(text, "Four steps", new int[] {3, 3, 2, 2, 1, 1, 0, 0}, false);
        bytes(text, "A falling line", line, false);
        bytes(text, "A sine", sine(32), false);
        bytes(text, "A sine", sine(64), false);
        bytes(text, "Target 34", new int[] {1, 3, 0, 2}, true);
    }

    private static void bytes(String text, String name, int[] levels, boolean buzzer) {
        int row = buzzer ? Pitch.SHAPE_ROW_BYTES : Pitch.ROW_BYTES;
        String want = String.format(Locale.ROOT, "| %s | %d | %d | %,d | %,d |%n", name,
                levels.length, Arrays.stream(levels).distinct().count(),
                Pitch.SOURCE_BYTES + Pitch.parts(levels,
                        (int) Arrays.stream(levels).distinct().count(), buzzer),
                2 * row * levels.length + Pitch.RECORD_BYTES + row - 2);
        assertTrue(text.contains(want), "BINARIES.md 1.6 has another row than " + want);
    }

    /** BINARIES.md 1.6 has the bytes of a pair for each set of flags, with a
     *  source of 32 rows. */
    @Test
    void theBytesOfAPairByItsFlags() throws IOException {
        String text = Files.readString(Path.of("doc", "BINARIES.md"));
        List<String> bits = List.of("None", "15", "15 and 14", "15, 14 and 13");
        int row = Pitch.ROW_BYTES;
        for (int n = 0; n < bits.size(); n++) {
            Pair pair = new Pair(0, 1, Pitch.TARGET, 4, 0, n > 0, n > 1, n > 2);
            int chains = pair.again() ? 3 : 2;
            String want = String.format(Locale.ROOT, "| %s | %d | %s | %,d |%n", bits.get(n),
                    chains, n == 0 ? "w" : "" + pair.head(row),
                    chains * (pair.head(row) + 32 * row) + row + Pitch.CUT_RECORD_BYTES - 2);
            assertTrue(text.contains(want), "BINARIES.md 1.6 has another row than " + want);
        }
        String before = String.format(Locale.ROOT, "which are %,d in version 12",
                2 * 32 * row + row + Pitch.RECORD_BYTES - 2);
        assertTrue(text.contains(before), "BINARIES.md 1.6 does not have " + before);
    }

    /** The parts of a source in BINARIES.md 1.6 have together the bytes that
     *  the player needs for it, for sources with random levels. */
    @Test
    void thePartsOfAPitchSource() throws IOException {
        String text = Files.readString(Path.of("doc", "BINARIES.md"));
        assertEquals("2wR + w + " + (Pitch.RECORD_BYTES - 2),
                Figures.row(text, "Part", "Each pair in version 12").getFirst());
        assertEquals("n(h + wR) + w + " + (Pitch.CUT_RECORD_BYTES - 2),
                Figures.row(text, "Part", "Each pair in version 13").getFirst());
        int fixed = part(text, "Fixed", 1).getFirst();
        int levels = part(text, "Levels of the rows", 1).getFirst();
        List<Integer> row = part(text, "Each row", 3);
        int writes = part(text, "Each row that writes its period", 1).getFirst();
        int other = part(text, "Each row with another level than the row before", 1).getFirst();
        List<Integer> level = part(text, "Each of the N levels (SPEC.md 3.7.3)", 2);
        List<Integer> two = part(text, "Each two levels in two rows that follow each other", 5);
        List<Integer> group = part(text, "Each 16 of these, and those left over", 4);
        Random random = new Random(16);
        for (int n = 0; n < 2000; n++) {
            int buzzer = random.nextInt(2);
            int count = 2 + random.nextInt(buzzer == 1 ? 7 : 15);
            int most = 1 + random.nextInt(count);
            int[] source = random.ints(2 + random.nextInt(63), 0, most).toArray();
            int size = fixed + (source.length + levels + 1) / 2 * 2
                    + source.length * row.get(buzzer);
            boolean one = Arrays.stream(source).distinct().count() == 1;
            int[] rows = new int[count];
            Set<List<Integer>> pairs = new HashSet<>();
            for (int i = 0; i < source.length; i++) {
                int now = source[i];
                int before = source[(i + source.length - 1) % source.length];
                if (now != before || buzzer == 1 || one && i == 0) {
                    rows[now]++;
                    size += writes;
                }
                if (now != before) {
                    size += other;
                    pairs.add(List.of(Math.min(now, before), Math.max(now, before)));
                }
            }
            for (int written : rows) {
                size += level.get(written == 1 ? 1 : 0);
            }
            for (List<Integer> pair : pairs) {
                size += two.get(0) + buzzer * two.get(1)
                        + (pair.get(1) - pair.get(0) >= two.get(4) ? two.get(3) : 0);
            }
            for (int left = pairs.size(); left > 0; left -= group.get(3)) {
                size += group.get(0)
                        + (left != group.get(2) && left < group.get(3) ? group.get(1) : 0);
            }
            assertEquals(Pitch.SOURCE_BYTES + Pitch.parts(source, count, buzzer == 1), size,
                    () -> count + " levels in " + Arrays.toString(source));
        }
    }

    /** The numbers of a part in BINARIES.md 1.6. */
    private static List<Integer> part(String text, String label, int count) {
        List<Integer> out = Pattern.compile("[0-9]+").matcher(
                        Figures.row(text, "Part of a source", label).getFirst())
                .results().map(one -> Integer.parseInt(one.group())).toList();
        assertEquals(count, out.size(), label);
        return out;
    }

    /** The example of SPEC.md 3.7.4 has the words of this detune, which are the
     *  last bytes of the block. */
    @Test
    void theWordsOfADetuneAreInTheSpecification() throws IOException {
        List<Integer> detune = List.of(-12, -4, 4, 12);
        byte[] block = new Pitch(BuiltTunes.pitchBlock().scales(),
                List.of(new Pair(0, 1, Pitch.TARGET, 4, 0)), List.of(List.of(0)),
                List.of(detune)).bytes();
        StringBuilder entries = new StringBuilder("| Entries from the note |");
        StringBuilder words = new StringBuilder("| Word |");
        for (int k = 0; k < 4; k++) {
            entries.append(' ').append(detune.get(3 - k)).append(" |");
            words.append(' ').append((short) Tune.getWord(block, block.length - 8 + 2 * k))
                    .append(" |");
        }
        String want = entries + "\n" + words + "\n";
        assertTrue(Files.readString(Path.of("doc", "SPEC.md")).contains(want),
                "SPEC.md 3.7.4 has another example than " + want);
    }

    /** A level without a row has 8 bytes. In a tone source with one level, row
     *  0 writes the period, which has the 8 bytes of a row and the 10 of a
     *  level. A source for the buzzer writes it in each row. */
    @Test
    void theBytesOfALevelWithoutARow() {
        assertEquals(126, Pitch.parts(new int[] {0, 2, 2, 0}, 3, false));
        assertEquals(134, Pitch.parts(new int[] {0, 2, 2, 0}, 4, false));
        assertEquals(52, Pitch.parts(new int[] {1, 1}, 2, false));
        assertEquals(60, Pitch.parts(new int[] {1, 1}, 3, false));
        assertEquals(74, Pitch.parts(new int[] {1, 1}, 2, true));
    }

    /** A sine around 8, in which each level is replaced by the number of lower
     *  ones. */
    private static int[] sine(int rows) {
        int[] out = new int[rows];
        Arrays.setAll(out, i -> (int) Math.rint(8 + 7 * Math.sin(2 * Math.PI * i / rows)));
        int[] ranked = new int[rows];
        Arrays.setAll(ranked, i -> (int) Arrays.stream(out).filter(one -> one < out[i]).distinct()
                .count());
        return ranked;
    }

    @Test
    void aTuneWithAPitchSourceWritesVersion17() {
        Columns columns = BuiltTunes.pitched();
        byte[] file = BuiltTunes.pitchFile(columns);
        assertEquals(Tune.PITCH, Tune.getWord(file, 4));
        assertEquals(0x07, file[Tune.EFFECTS_AT]);
        // the source index is at 32, then come the name with its zero and the
        // claim list without an entry, each at a multiple of 4
        int name = Tune.getWord(file, Tune.NAME_AT);
        assertEquals(32 + 4 * 3, name);
        int claims = Tune.getLong(file, Tune.CLAIMS_AT);
        assertEquals(name + 8, claims);
        int pitch = Tune.getLong(file, Tune.PITCH_AT);
        assertEquals(claims + 4, pitch);
        byte[] block = BuiltTunes.pitchBlock().bytes();
        assertArrayEquals(block, Arrays.copyOfRange(file, pitch, pitch + block.length));
        assertEquals(Tune.align(pitch + block.length), Tune.getLong(file, Tune.TABLE_AT));
        TuneFile read = TuneFile.read(file);
        assertEquals(Tune.PITCH, read.version());
        assertEquals(0x07 | Columns.CLAIMS | Columns.PITCHES, read.effects());
        assertEquals(columns.pitch, read.pitch());
        assertEquals("pitch", Tune.name(file));
        for (int c = 0; c < columns.count(); c++) {
            assertArrayEquals(columns.column[c], read.table().column(c), "column " + c);
        }
        // a file that ends in its header, and a block that begins outside the
        // file
        assertEquals("not a YMXR file", reads(Arrays.copyOf(file, 31)));
        Tune.putLong(file, Tune.PITCH_AT, file.length);
        assertEquals("the pitch block at " + file.length + " is outside the file", reads(file));
    }

    /** A cut or a deferred start on a pitch source needs version 18. The header
     *  has the fields of version 17, and the pitch block has the flags of the
     *  pairs. */
    @Test
    void aTuneWithACutOnAPitchSourceWritesVersion18() {
        Columns columns = BuiltTunes.pitchedParts();
        byte[] file = BuiltTunes.pitchFile(columns);
        int effects = 0x0F | Columns.DEFERS | Columns.MAPS | Columns.CUTS;
        assertEquals(18, Tune.getWord(file, 4));
        assertEquals(effects, file[Tune.EFFECTS_AT] & 0xFF);
        int pitch = Tune.getLong(file, Tune.PITCH_AT);
        byte[] block = columns.pitch.bytes();
        assertArrayEquals(block, Arrays.copyOfRange(file, pitch, pitch + block.length));
        int[] words = {0xC002, 2, 0x8001, 0x8002};
        for (int i = 0; i < words.length; i++) {
            assertEquals(words[i], Tune.getWord(block, Pitch.HEAD + Pitch.PAIR * i + 6),
                    "the word of pair " + (i + 1));
        }
        TuneFile read = TuneFile.read(file);
        assertEquals(18, read.version());
        assertEquals(effects | Columns.CLAIMS | Columns.PITCHES | Columns.PITCH_CUTS,
                read.effects());
        assertEquals(effects | Columns.PITCHES | Columns.PITCH_CUTS, Tune.marked(file));
        assertEquals(columns.pitch, read.pitch());
        assertEquals(columns.cuts.toString(), read.cuts().toString());
        for (int c = 0; c < columns.count(); c++) {
            assertArrayEquals(columns.column[c], read.table().column(c), "column " + c);
        }
        assertEquals("not a YMXR file", reads(Arrays.copyOf(file, 31)));
        // the same file as version 17 has a number of detunes above 256
        Tune.putWord(file, 4, 17);
        assertEquals("the list of pair 1 is 49154 detunes at 56 of the pitch block, and it is 1"
                + " to 256 inside the block", reads(file));
    }

    /** The message of the reader for a file with an error. */
    private static String reads(byte[] file) {
        return String.valueOf(assertThrows(IllegalArgumentException.class,
                () -> TuneFile.read(file)).getMessage());
    }

    /** A table with every group has them in the order of SPEC.md 3.3.5, and its
     *  file marks them, so the report has the name of each column. */
    @Test
    void aTuneWithEveryGroupHasThePitchColumnsAfterTheCuts() {
        Columns pitched = BuiltTunes.pitched();
        byte[][] column = new byte[Columns.WHOLE + 1][pitched.column[0].length];
        System.arraycopy(pitched.column, 0, column, 0, Columns.C);
        System.arraycopy(pitched.column, Columns.C, column, Columns.PITCH, Pitch.COLUMNS);
        byte[] file = BuiltTunes.pitchFile(new Columns(column, pitched.repeat,
                pitched.effects | Columns.MAPS | Columns.CUTS | Columns.LENGTHS | Columns.BAR,
                BuiltTunes.fade().subList(0, 1), List.of(new org.ymxs.YMXS.Cut(0, 1)), Claims.NONE,
                pitched.pitch));
        TuneFile read = TuneFile.read(file);
        assertEquals(54, read.table().columns());
        assertEquals(38, Columns.pitch(read.effects()));
        assertEquals(50, Columns.length(read.effects(), 0));
        assertEquals(pitched.pitch, read.pitch());
        assertEquals(1, read.transformations().size());
        assertEquals(1, read.cuts().size());
        int marked = Tune.marked(file);
        Map.of(37, "effect 3 cut", 38, "effect 0 detune", 41, "effect 3 detune",
                42, "effect 0 note, high", 49, "effect 3 note, low", 50, "voice A sync length",
                53, "the bar").forEach((c, name) -> assertEquals(name, Tune.name(c, marked)));
        // without the other groups the pitch columns come after the first
        // thirty
        int alone = Tune.marked(BuiltTunes.pitchFile(pitched));
        Map.of(29, "effect 3 timer count", 30, "effect 0 detune", 36, "effect 2 note, high",
                41, "effect 3 note, low")
                .forEach((c, name) -> assertEquals(name, Tune.name(c, alone)));
    }

    /** The cycles of the pitch sources in each row: 400 for a start, 710 for a
     *  new period with the coarse half and 262 for a new fine half, each with
     *  more for the rows and the levels of the source, and 522 for a reset of
     *  the place. The start in row 3 has 528 more, because it goes on at the
     *  place of a source with another number of rows.
     *
     *  <p>With cuts and a deferred start on effects 0 and 1, a new period has
     *  960 more, a new fine half 290 and the deferred start in row 3 1,800. The
     *  start of effect 1 in row 0 leaves the cut column unset, and has 800
     *  more. */
    @Test
    void theCyclesOfARowOfAPitchSource() {
        for (boolean parts : new boolean[] {false, true}) {
            Columns columns = parts ? BuiltTunes.pitchedParts() : BuiltTunes.pitched();
            List<Sources.Source> sources = BuiltTunes.pitchSources(columns).all();
            int[] got = RowCycles.of(columns.column, columns.effects, sources, columns.pitch);
            for (int c = Columns.pitch(columns.effects); c < columns.count(); c++) {
                columns.column[c] = new byte[got.length];
            }
            int[] without = RowCycles.of(columns.column, columns.effects, sources, columns.pitch);
            Arrays.setAll(got, row -> got[row] - without[row]);
            assertArrayEquals(parts
                    ? new int[] {2776, 704, 4254, 2840, 1976, 522, 0, 1946, 676, 2416, 1946, 3840}
                    : new int[] {1976, 414, 2334, 1040, 1976, 522, 0, 986, 676, 1456, 986, 1920},
                    got);
        }
    }

    private static TuneFile tune(Columns columns) {
        return TuneFile.read(BuiltTunes.pitchFile(columns));
    }

    private static List<Ticked.PitchWrite> writes(TuneFile tune, int frames) {
        return Objects.requireNonNull(Ticked.pitchWrites(tune, Ticked.length(50), frames));
    }

    /** The first line has the scales and the pairs of a pitch block. An effect
     *  has its kept note and detune, and the coarse bit of the row. A row that
     *  only sets a note also has its effect in the record (SPEC.md 7.2,
     *  7.3). */
    @Test
    void theRecordHasTheScalesThePairsAndTheNotes() {
        String[] lines = new String(Trace.record(BuiltTunes.pitchFile(BuiltTunes.pitched()), 8),
                StandardCharsets.US_ASCII).split("\n");
        String pitches = "\"rows\":[8,26,44,158],\"repeat\":0}],"
                + "\"scales\":[{\"period\":65536000,\"entries\":425,\"octave\":256},"
                + "{\"period\":39321600,\"entries\":181,\"octave\":128}],"
                + "\"pairs\":[{\"effect\":0,\"source\":1,\"target\":31,"
                + "\"detunes\":[[-12,-4,4,12],[-24,-8,8,24]]},"
                + "{\"effect\":2,\"source\":1,\"target\":33,"
                + "\"detunes\":[[-12,-4,4,12],[-24,-8,8,24]]},"
                + "{\"effect\":0,\"source\":2,\"target\":31,\"detunes\":[[-6,6]]},"
                + "{\"effect\":1,\"source\":3,\"target\":34,"
                + "\"detunes\":[[-40,0,40],[-20,0,20]]}]}";
        assertTrue(lines[0].endsWith(pitches), lines[0]);
        Map.of(1, "\"0\":{\"target\":31,\"source\":1,\"select\":5,\"count\":100,\"timer\":false,"
                        + "\"place\":false,\"deferred\":false,\"mapping\":0,\"cut\":0,"
                        + "\"note\":40,\"detune\":0,\"coarse\":false",
                // source 2, at the place of source 1
                3, "\"0\":{\"target\":31,\"source\":2,\"select\":5,\"count\":100,\"timer\":false,"
                        + "\"place\":false,\"deferred\":false,\"mapping\":0,\"cut\":0,"
                        + "\"note\":240,\"detune\":0,\"coarse\":true",
                // a reset of the place, with the note and the detune of row 4
                5, "\"1\":{\"target\":34,\"source\":3,\"select\":7,\"count\":60,\"timer\":false,"
                        + "\"place\":true,\"deferred\":false,\"mapping\":0,\"cut\":0,"
                        + "\"note\":100,\"detune\":1,\"coarse\":false",
                // a stop
                6, "\"2\":{\"target\":33,\"source\":0,\"select\":6,\"count\":90,\"timer\":false,"
                        + "\"place\":false,\"deferred\":false,\"mapping\":0,\"cut\":0,"
                        + "\"note\":300,\"detune\":0,\"coarse\":false")
                .forEach((row, want) -> assertEquals("{\"result\":0,\"w\":{},\"e\":{" + want
                        + "}}}", lines[row + 1], "row " + row));
    }

    /** The writes of a call for one effect: 255 to the fine half, and then the
     *  two halves of the period. */
    private record Calls(int frame, int effect, int fine, int period) {
    }

    /** Every write that the calls of the first pass make. The timer of effect
     *  0 has a period of 6,400 cycles, that of effect 1 one of 12,000 and that
     *  of effect 2 one of 9,000, and a frame has 49,152. The place of a source
     *  in a frame follows from these. */
    @Test
    void theWritesOfACallForAPitchSource() {
        TuneFile tune = tune(BuiltTunes.pitched());
        int[] tones = tune.pitch().scales().get(0).periods();
        int[] buzzer = tune.pitch().scales().get(1).periods();
        List<Ticked.PitchWrite> want = new ArrayList<>();
        for (Calls one : List.of(
                new Calls(0, 0, 0, tones[44 - 12]),   // the last row of source 1, level 0
                new Calls(0, 1, 11, buzzer[100]),     // the last row of source 3, level 1
                new Calls(0, 2, 4, tones[340 - 24]),  // the last row of source 1
                new Calls(2, 0, 0, tones[100 - 4]),   // after 15 ticks: row 6, level 1
                new Calls(2, 1, 11, buzzer[140]),     // after 8 ticks: row 3
                new Calls(3, 0, 0, tones[240 + 6]),   // after 23 ticks: row 2 of source 2
                new Calls(4, 0, 0, tones[160 - 24]),  // the starts of the repeat row
                new Calls(4, 1, 11, buzzer[100]),
                new Calls(4, 2, 4, tones[300 - 12]),
                new Calls(5, 1, 11, buzzer[100]),     // the last row, at the note of row 4
                new Calls(7, 0, 0, tones[250 - 4]),   // after 23 ticks: row 6
                new Calls(8, 2, 4, tones[400 - 8]),   // 10 ticks before the stop: row 1
                new Calls(9, 1, 11, buzzer[140]),     // the change, after 16 ticks: row 3
                new Calls(9, 1, 11, buzzer[140]),     // and the reset
                new Calls(10, 0, 0, tones[256 + 4]),  // after 46 ticks: row 5, level 2
                new Calls(11, 0, 0, tones[300 + 12]), // after 53 ticks: row 4, level 3
                new Calls(11, 1, 11, buzzer[60]))) {  // after 8 ticks: row 3
            for (int[] write : new int[][] {{one.fine, 255}, {one.fine + 1, one.period >> 8},
                {one.fine, one.period & 0xFF}}) {
                want.add(new Ticked.PitchWrite(one.frame, 0, one.effect, write[0], write[1]));
            }
        }
        assertEquals(want, writes(tune, 12).stream().filter(one -> one.time() == 0).toList());
    }

    /** The ticks with a write in frame 10 of effect 0, and in frame 11 of
     *  effect 1 (SPEC.md 5.1.4). Effect 0 plays rows 6 to 4 of source 1. In
     *  rows 0 and 4 the level is that of the row before. In row 7 it is lower,
     *  so the coarse half comes first, and in row 1 it is higher, so it comes
     *  last. Effect 1 plays rows 0 to 3 of source 3. */
    @Test
    void theWritesOfTheTicksOfAPitchSource() {
        List<String> want = List.of("0: R0 255 R1 1 R0 239, 5888: R0 249, 12288: R1 2 R0 5,"
                        + " 25088: R0 249 R1 1, 31488: R0 239, 37888: R0 228",
                "0: R11 255 R12 1 R11 178, 3936: R12 2 R11 26 R13 8,"
                        + " 15936: R12 1 R11 178 R13 10, 27936: R11 93 R13 12,"
                        + " 39936: R11 178 R13 14");
        for (int effect = 0; effect < want.size(); effect++) {
            assertEquals(want.get(effect), writesOf(BuiltTunes.pitched(), effect, 10 + effect),
                    "effect " + effect);
        }
    }

    /** The writes of an effect in a frame. Those of one tick or of the call are
     *  after their time. */
    private static String writesOf(Columns columns, int effect, int frame) {
        StringBuilder out = new StringBuilder();
        double last = -1;
        for (Ticked.PitchWrite one : writes(tune(columns), frame + 1)) {
            if (one.effect() != effect || one.frame() != frame) {
                continue;
            }
            if (one.time() != last) {
                out.append(last >= 0 ? ", " : "").append(Math.round(one.time())).append(':');
            }
            last = one.time();
            out.append(" R").append(one.register()).append(' ').append(one.value());
        }
        return out.toString();
    }

    /** The writes of a source of version 18 (SPEC.md 1.11, 4.3.2, 4.8). Effect
     *  0 plays rows 2 to 5 of source 1 in frame 0, with levels 2, 3, 3 and 2.
     *  In frame 2 these become rows 4 to 7. The first tick after a change to
     *  other rows and the first one after a switch write the complete period.
     *  In frame 3 the source goes on at its note up to the switch, which is in
     *  the tick of row 7. */
    @Test
    void theWritesOfACutOfAPitchSource() {
        int control = Columns.EFFECT + 2;
        parts("a start", c -> { }, 0, 0,
                "0: R0 255 R1 3 R0 110, 12800: R0 91, 25600: R0 110, 38400: R0 91");
        parts("other rows", c -> { }, 0, 2, "4096: R0 255 R1 2 R0 243, 10496: R1 3 R0 3,"
                + " 16896: R0 20, 23296: R0 226 R1 2, 29696: R0 243, 36096: R1 3 R0 3,"
                + " 42496: R0 20, 48896: R0 226 R1 2");
        parts("the same rows", c -> c[Columns.CUT][2] = (byte) 0x82, 0, 2,
                "0: R0 255 R1 2 R0 226, 4096: R0 243, 16896: R0 226, 29696: R0 243,"
                + " 42496: R0 226");
        parts("other rows and a reset of the place", c ->
                c[control][2] = (byte) (0x80 | Columns.PLACE_RESET | 5), 0, 2,
                "0: R0 255 R1 3 R0 20, 4096: R0 226 R1 2, 10496: R0 243, 16896: R1 3 R0 3,"
                + " 23296: R0 20, 29696: R0 226 R1 2, 36096: R0 243, 42496: R1 3 R0 3,"
                + " 48896: R0 20");
        parts("rows of one level", c -> c[Columns.CUT][2] = (byte) 0x84, 0, 2,
                "4096: R0 255 R1 2 R0 226");
        parts("a switch", c -> { }, 0, 3, "6144: R0 243, 12544: R1 3 R0 3, 18944: R0 20,"
                + " 25344: R0 255 R1 2 R0 19, 38144: R0 2");
        // the timer has a period of more than a frame from row 2 on
        parts("other rows, and a start before the next tick", c -> {
            c[control][2] = (byte) (0x80 | Columns.TIMER_RESET | 0x10 | 7);
            c[control + 1][2] = 0;
            c[control][3] = (byte) (0x80 | Columns.PLACE_RESET | 7);
            c[control + 1][3] = 0;
        }, 0, 3, "0: R0 255 R1 2 R0 2, 2048: R0 19");
        parts("other rows of the buzzer and a reset of the place", c -> { }, 1, 9,
                "0: R11 255 R12 0 R11 226, 6240: R12 1 R11 25 R13 10,"
                + " 18240: R12 0 R11 226 R13 12, 30240: R12 1 R11 25 R13 10,"
                + " 42240: R12 0 R11 226 R13 12");
    }

    private static void parts(String name, Consumer<byte[][]> change, int effect, int frame,
                              String want) {
        Columns columns = BuiltTunes.pitchedParts();
        change.accept(columns.column);
        List<org.ymxs.YMXS.Cut> cuts = new ArrayList<>(columns.cuts);
        cuts.add(new org.ymxs.YMXS.Cut(3, 4));
        assertEquals(want, writesOf(new Columns(columns.column, columns.repeat, columns.effects,
                columns.transformations, cuts, columns.claims, columns.pitch), effect, frame),
                name);
    }

    /** A tune can have a deferred start on a pitch source and no cut columns.
     *  Effect 0 then writes as in the tune with cut columns in which it plays
     *  every row. */
    @Test
    void aDeferredStartOfAPitchSourceWithoutCutColumns() {
        Columns with = BuiltTunes.pitchedParts();
        Arrays.fill(with.column[Columns.CUT], (byte) 0);
        Columns one = BuiltTunes.pitched();
        one.column[Columns.EFFECT + 2][3] = (byte) (0x80 | Columns.DEFERRED | 5);
        one.column[Columns.EFFECT + 3][3] = 100;
        Columns without = new Columns(one.column, one.repeat,
                one.effects | Columns.DEFERS | Columns.PITCH_CUTS, one.transformations,
                one.cuts, one.claims, with.pitch);
        for (int frame = 0; frame < one.column[0].length; frame++) {
            String want = writesOf(with, 0, frame);
            assertTrue(!want.isEmpty(), "frame " + frame);
            assertEquals(want, writesOf(without, 0, frame), "frame " + frame);
        }
    }

    /** After a tick with a write, the registers have the period of its row,
     *  and no write leaves a tone period below both the old one and the new
     *  one. The run has the loop many times, where the sources begin at other
     *  places. */
    @Test
    void thePeriodOfAPitchSourceIsRightAfterEachTick() {
        TuneFile tune = tune(BuiltTunes.pitched());
        List<Ticked.PitchWrite> writes = writes(tune, 400);
        List<Set<Integer>> known = new ArrayList<>();
        for (Scale scale : tune.pitch().scales()) {
            Set<Integer> periods = new HashSet<>();
            Arrays.stream(scale.periods()).forEach(periods::add);
            known.add(periods);
        }
        int[] chip = new int[16];
        int ticks = 0;
        int n;
        for (int i = 0; i < writes.size(); i = n) {
            Ticked.PitchWrite first = writes.get(i);
            int fine = first.register() >= 11 ? 11 : first.register() & ~1;
            int before = chip[fine + 1] << 8 | chip[fine];
            int least = 1 << 16;
            for (n = i; n < writes.size(); n++) {
                Ticked.PitchWrite one = writes.get(n);
                if (one.effect() != first.effect() || one.frame() != first.frame()
                        || one.time() != first.time() || first.time() == 0 && n >= i + 3) {
                    break;
                }
                chip[one.register()] = one.value();
                least = Math.min(least, chip[fine + 1] << 8 | chip[fine]);
            }
            int period = chip[fine + 1] << 8 | chip[fine];
            String where = "frame " + first.frame() + ": effect " + first.effect();
            assertTrue(known.get(fine == 11 ? 1 : 0).contains(period), where + " leaves " + period);
            assertTrue(fine == 11 || least >= Math.min(before, period),
                    where + " goes from " + before + " to " + period + " through " + least);
            ticks += first.time() > 0 ? 1 : 0;
        }
        assertTrue(ticks >= 4000, "only " + ticks + " ticks have a write");
    }

    /** In version 17 a pitch source uses neither the mapping nor the cut of its
     *  effect. They are kept for the next source on another target (SPEC.md
     *  1.10.1, 1.11.1). */
    @Test
    void aPitchSourceUsesNoCut() {
        for (int row = 0; row < 2; row++) {
            Columns columns = BuiltTunes.pitchedCut();
            columns.column[Columns.CUT][row] = (byte) 0x81;   // rows 1 and 2, for effect 0
            columns.column[Columns.MAPPING][row] = (byte) 0x81;
            assertEquals(writes(tune(BuiltTunes.pitchedCut()), 30), writes(tune(columns), 30),
                    "a mapping and a cut in row " + row);
        }
    }

    /** In a tone source with one level, only row 0 has writes, of the two
     *  halves. The first tick is after 676 cycles, 4 for each count of the
     *  timer. If the source plays a part of its rows, no tick has writes. */
    @Test
    void aTickOfAToneSourceWithOneLevel() {
        List<Ticked.PitchWrite> want = new ArrayList<>(List.of(
                new Ticked.PitchWrite(0, 0, 0, 0, 255), new Ticked.PitchWrite(0, 0, 0, 1, 500 >> 8),
                new Ticked.PitchWrite(0, 0, 0, 0, 500 & 0xFF)));
        assertEquals(want, writes(ticksOn(0, 31, 169,
                Optional.of(new org.ymxs.YMXS.Cut(0, 1)), 1, 1, 1), 1));
        for (int n = 0; n < 3; n++) {
            double at = 676 * (3 * n + 1);
            want.add(new Ticked.PitchWrite(0, at, 0, 1, 500 >> 8));
            want.add(new Ticked.PitchWrite(0, at, 0, 0, 500 & 0xFF));
        }
        assertEquals(want, writes(ticks(31, 169, 1, 1, 1), 1).subList(0, 9));
    }

    /** A row that sets the note of an effect without a running pitch source
     *  only keeps it, and so does a row that stops the source. A pitch target
     *  without its pair in the block, a detune that is not in the list, and an
     *  entry outside the scale leave the registers as they are. */
    @Test
    void aPitchSourceWithoutAPeriodLeavesTheRegisters() {
        Map<String, Consumer<byte[][]>> stopped = Map.of(
                "a note in row 7, after the stop in row 6", c -> {
                    c[Columns.C + 4 + 2][7] = (byte) (0x80 | 0x40 | 1);
                    c[Columns.C + 8 + 2][7] = 60;
                },
                "a note in row 6, with the stop", c -> {
                    c[Columns.C + 4 + 2][6] = (byte) (0x80 | 0x40 | 1);
                    c[Columns.C + 8 + 2][6] = 60;
                },
                "a reset of the place in row 7", c ->
                        c[Columns.EFFECT + 4 * 2 + 2][7] = (byte) (0x80 | Columns.PLACE_RESET));
        stopped.forEach((name, change) -> {
            Columns columns = BuiltTunes.pitched();
            change.accept(columns.column);
            for (Ticked.PitchWrite one : writes(tune(columns), 8)) {
                assertFalse(one.effect() == 2 && one.frame() >= 6, name + ": " + one);
            }
        });
        Map<String, Consumer<byte[][]>> changes = Map.of(
                "source 3 on pitchToneA", c -> c[Columns.EFFECT + 1][0] = (byte) 0x83,
                "detune 2 of a list of two", c -> c[Columns.C][0] = 2,
                "an entry above the scale", c -> c[Columns.C + 4][0] = (byte) 0xFF,
                "an entry below 0", c -> c[Columns.C + 8][0] = 3);
        changes.forEach((name, change) -> {
            Columns columns = BuiltTunes.pitched();
            change.accept(columns.column);
            for (Ticked.PitchWrite one : writes(tune(columns), 1)) {
                assertFalse(one.effect() == 0 && (!name.equals("an entry below 0")
                        || one.time() == 0), name + ": frame 0 has " + one);
            }
        });
    }

    /** A tick for the test of the load: its target, the two rows of its source
     *  and the number of registers that it writes. */
    private record Tick(int target, int writes, int first, int second) {
    }

    /** A tick of a pitch source needs {@link Load#PITCH} cycles, and {@link
     *  Load#PITCH_WRITE} for each register that it writes. The timer starts
     *  again in each fourth frame, so a frame of a PAL VBL has 944 of these
     *  ticks, and one of {@link Ticked#length} 945. The bar is 1 plus the
     *  cycles divided by 1,024. */
    @Test
    void theLoadOfAPitchSource() {
        for (Tick one : List.of(new Tick(31, 2, 0, 1),       // the two halves
                new Tick(31, 1, 1, 2),                       // the fine half
                new Tick(31, 1, 1, 1),                       // one level, both in row 0
                new Tick(34, 1, 0x18, 0x18),                 // the shape
                new Tick(34, 2, 0x18, 0x28),                 // the fine half and the shape
                new Tick(34, 3, 0x08, 0x18))) {              // the three registers
            int want = 1 + 944 * (Load.PITCH[0] + one.writes * Load.PITCH_WRITE) / 1024;
            assertEquals(want, Load.bar(ticks(one.target, 13, one.first, one.second))[0] & 0xFF,
                    one.toString());
        }
        String frames = "frames 0, 1, 2, 3, 4 and 2995 more";
        for (int[] one : new int[][] {
            {13, Sndh.CORE_PCREL, 99},                       // 945 ticks of 168 cycles
            {11, Sndh.CORE_PCREL | Sndh.CORE_LEAN, 103},     // 1,117 ticks of 148
            {13, Sndh.CORE_PCREL | Sndh.CORE_MONITOR, 139},  // 945 ticks of 236
            {13, Sndh.CORE_PCREL | Sndh.CORE_LEAN | Sndh.CORE_MONITOR, 127}}) {  // of 216
            assertEquals("the ticks use up to " + one[2] + "% of the cycles of an 8 MHz ST and"
                            + " leave the play call less than 6656 cycles in " + frames,
                    Load.warning(ticks(31, one[0], 0, 1), Ticked.length(50), one[1], 0, null));
        }
        // On Timer B, below Timer A, 945 ticks of 252 cycles.
        assertEquals("the ticks use up to 148% of the cycles of an 8 MHz ST and"
                        + " leave the play call less than 6656 cycles in " + frames,
                Load.warning(ticksOn(2, 31, 13, Optional.empty(), 0, 1), Ticked.length(50),
                        Sndh.CORE_PCREL | Sndh.CORE_MONITOR, 0, null));
    }

    /** A tune of four rows with a pitch source of these rows on Timer A, with a
     *  prescaler of 4. Its three levels have the periods 1,000, 500 and
     *  495. */
    private static TuneFile ticks(int target, int count, int... levels) {
        return ticksOn(0, target, count, Optional.empty(), levels);
    }

    /** The same on another effect, and with a cut of the source. Timer A is a
     *  timer of the tune on every effect. On another one it does not run. */
    private static TuneFile ticksOn(int effect, int target, int count,
                                    Optional<org.ymxs.YMXS.Cut> cut, int... levels) {
        int pitches = cut.isPresent() ? Columns.PITCH : Columns.C;
        int effects = 1 | 1 << effect | Columns.PITCHES | (cut.isPresent()
                ? Columns.MAPS | Columns.CUTS | Columns.PITCH_CUTS : 0);
        byte[][] c = new byte[pitches + Pitch.COLUMNS][4];
        if (cut.isPresent()) {
            c[Columns.CUT + effect][0] = (byte) 0x81;
        }
        int at = Columns.EFFECT + 4 * effect;
        c[at][0] = (byte) (0x80 | target);
        c[at + 1][0] = (byte) 0x81;
        c[at + 2][0] = (byte) (0x80 | Columns.TIMER_RESET | Columns.PLACE_RESET | 1);
        c[at + 3][0] = (byte) count;
        c[pitches + 4 + effect][0] = (byte) (Pitch.SET | Pitch.COARSE);
        Scale scale = new Scale(1000 << 16, 300, 256);
        Pitch pitch = new Pitch(List.of(scale, scale),
                List.of(new Pair(effect, 1, target, 3, 0, cut.isPresent(), false, false)),
                List.of(List.of(0)), List.of(List.of(0, 256, 260)));
        byte[] rows = new byte[levels.length];
        for (int r = 0; r < rows.length; r++) {
            rows[r] = (byte) (levels[r] | (r == rows.length - 1 ? 0x80 : 0));
        }
        Sources.Source source = Sources.Source.of(Effects.SID, 0, rows, 0);
        return TuneFile.read(Tune.write(new Columns(c, 0, effects,
                cut.isPresent() ? BuiltTunes.fade() : List.of(),
                cut.stream().toList(), Claims.NONE, pitch), new Sources(List.of(source)), 50, 1,
                256, Tune.packers(), new Report(), "load").file());
    }

    /** Compares a bound tune with the tune file that it is for: the effects,
     *  the table, the sources, the cuts and the pitch block. */
    private static void same(TuneFile bound, TuneFile tune) {
        assertEquals(Bound.layout(tune), bound.version());
        // a tune file with a pitch block has a claim list, which is empty here
        assertEquals(tune.effects() & ~Columns.CLAIMS, bound.effects());
        assertEquals(tune.frameRate(), bound.frameRate());
        assertEquals(tune.pitch(), bound.pitch());
        assertEquals(tune.cuts(), bound.cuts());
        for (int c = 0; c < tune.table().columns(); c++) {
            assertArrayEquals(tune.table().column(c), bound.table().column(c), "column " + c);
        }
        assertEquals(tune.sources().size(), bound.sources().size());
        for (int i = 0; i < tune.sources().size(); i++) {
            assertArrayEquals(tune.sources().get(i).column(0), bound.sources().get(i).column(0),
                    "source " + (i + 1));
        }
    }

    /** A bound tune of version 12 has its source index at 36. One of version 13
     *  has it at 40, after a long that is 0. Then come the cut index if it has
     *  cuts, and the pitch block. Its state block also has the workspace of the
     *  pitch sources (BINARIES.md 1.2, 1.6). */
    @Test
    void aBoundTuneWithAPitchBlockReadsBack() {
        record Tuned(Columns columns, int version, int index) {
        }
        for (Tuned one : List.of(new Tuned(BuiltTunes.pitched(), 12, 36),
                new Tuned(BuiltTunes.pitchedCut(), 12, 36),
                new Tuned(BuiltTunes.pitchedParts(), 13, 40))) {
            TuneFile tune = tune(one.columns);
            byte[] bound = Bound.of(BuiltTunes.pitchFile(one.columns));
            assertEquals(one.version, Tune.getWord(bound, 4));
            assertEquals(one.version, Bound.layout(tune));
            assertEquals(one.index, Bound.indexAt(one.version));
            if (one.version == 13) {
                assertEquals(0, Tune.getLong(bound, 36));
            }
            same(Bound.read(bound, 0), tune);
            int at = one.index + 4 * tune.sources().size();
            if (tune.cuts().isEmpty()) {
                assertEquals(0, Tune.getLong(bound, Bound.CUTS_AT));
                assertEquals(0, Tune.getLong(bound, Bound.TRANSFORMATIONS_AT));
            } else {
                assertEquals(at, Tune.getLong(bound, Bound.CUTS_AT));
                at = Tune.align(at + 2 + 8 * tune.cuts().size());
            }
            assertEquals(at, Tune.getLong(bound, Bound.PITCH_AT));
            int size = tune.pitch().bytes().length;
            assertEquals(size, Tune.getWord(bound, at + Bound.PITCH_SIZE_AT));
            assertEquals(Tune.align(at + size), Tune.getLong(bound, one.index) & ~Tune.COUNTED);
            int image = Tune.getLong(bound, Bound.IMAGE_AT);
            int table = Tune.align(Tune.getLong(bound,
                    image + Bound.FORMAT_AT + Bound.FORMAT_STATE_AT));
            assertEquals(table, Tune.getLong(bound, at + Bound.PITCH_STATE_AT));
            assertEquals(table + tune.pitch().room(tune.sources(), one.version == 13),
                    Tune.getLong(bound, Bound.STATE_AT));
        }
    }

    /** The record of a layout has the pitch block after the cut index, with its
     *  number of pairs and its size. The near part of a host tune is at 28
     *  (BINARIES.md 6.3, 6.7). */
    @Test
    void theLayoutHasThePitchBlock() {
        record Parted(Columns columns, int cuts, int count, int pitch, int sources) {
        }
        for (Parted one : List.of(new Parted(BuiltTunes.pitchedCut(), 52, 1, 64, 164),
                new Parted(BuiltTunes.pitchedParts(), 56, 3, 84, 184))) {
            byte[] file = BuiltTunes.pitchFile(one.columns);
            Map.of(0, Bound.of(file), 28, Host.tune(file, Claims.Fill.NONE)).forEach((at, made) -> {
                String record = Layout.of(made);
                int cuts = at + one.cuts;
                int pitch = at + one.pitch;
                for (String want : List.of(
                        ",\"cuts\":" + cuts + ",\"pitch\":" + pitch + "}\n",
                        "{\"part\":\"cuts\",\"at\":" + cuts + ",\"count\":" + one.count
                                + ",\"bytes\":" + (2 + 8 * one.count) + "}\n"
                                + "{\"part\":\"pitch\",\"at\":" + pitch
                                + ",\"count\":4,\"bytes\":98}\n"
                                + "{\"part\":\"source\",\"number\":1,\"at\":"
                                + (at + one.sources) + "}\n")) {
                    assertTrue(record.contains(want), record);
                }
            });
        }
    }

    /** Version 12 is above the versions of a tune without a pitch block, and
     *  version 13 above version 12. A set binds at the highest one of its
     *  tunes, and a multi file has that version too (BINARIES.md 1.2, tools.md
     *  11.1). */
    @Test
    void aSetWithAPitchBlockBindsAt12() {
        byte[] nine = BuiltTunes.fourTimers().file();
        byte[] ten = BuiltTunes.mapped().file();
        byte[] pitch = BuiltTunes.pitchFile(BuiltTunes.pitched());
        byte[] both = BuiltTunes.pitchFile(BuiltTunes.pitchedCut());
        byte[] parts = BuiltTunes.pitchFile(BuiltTunes.pitchedParts());
        assertEquals(12, Sndh.binds(List.of(pitch)));
        assertEquals(12, Sndh.binds(List.of(both)));
        assertEquals(12, Sndh.binds(List.of(ten, pitch, nine)));
        assertEquals(10, Sndh.binds(List.of(ten, nine)));
        assertEquals(13, Sndh.binds(List.of(parts)));
        assertEquals(13, Sndh.binds(List.of(pitch, parts, ten)));
        byte[] multi = Multi.of(List.of(ten, pitch), List.of("ten", "pitch"));
        assertEquals(12, Tune.getWord(multi, 4));
        assertArrayEquals(pitch, Multi.read(multi).tunes().get(1));
    }

    /** The core with the lookup and deferred starts, for bound tunes to version
     *  13. */
    private static byte[] core() {
        byte[] core = Binaries.core(false, false, true, true, true);
        Tune.putWord(core, 18, Bound.PITCH_CUT);
        return core;
    }

    /** A tune with more columns has a larger state block, whose size is also in
     *  the image that both subtunes share. The pitch block of the other tune
     *  has the size for that tune, after which its pitch sources are
     *  (BINARIES.md 1.1). */
    @Test
    void aPitchTuneKeepsTheSizeOfItsStateInASet() {
        byte[] first = BuiltTunes.pitchFile(BuiltTunes.pitched());
        byte[] file = Sndh.of(core(),
                List.of(first, BuiltTunes.pitchFile(BuiltTunes.pitchedCut())),
                new Sndh.Options("set", null, null, false, false));
        int at = Sndh.coreAt(file, Sndh.even(Tune.getWord(file, 2) + 2));
        int tune = at + Tune.getLong(file, at + Tune.getLong(file, at + Sndh.CORE_TABLE_AT) + 2);
        int[] alone = sizes(Bound.of(first));
        int[] both = sizes(Arrays.copyOfRange(file, tune, file.length));
        assertEquals(alone[0], both[0]);
        assertEquals(alone[1], both[1]);
        assertTrue(both[2] > alone[2], both[2] + " bytes in the image");
    }

    /** The size of the state block for the table in the pitch block of a bound
     *  tune, that of the whole state block, and that in the image. */
    private static int[] sizes(byte[] bound) {
        return new int[] {
                Tune.getLong(bound, Tune.getLong(bound, Bound.PITCH_AT) + Bound.PITCH_STATE_AT),
                Tune.getLong(bound, Bound.STATE_AT),
                Tune.getLong(bound, Tune.getLong(bound, Bound.IMAGE_AT) + Bound.FORMAT_AT
                        + Bound.FORMAT_STATE_AT)};
    }

    /** Four subtunes with pitch sources in an SNDH file. They have the same
     *  sources, which are once in the file. The state block is that of the
     *  subtune that needs the most. */
    @Test
    void anSndhFileHasThePitchBlockOfEachSubtune() {
        Columns last = BuiltTunes.pitched();
        last.column[Columns.C + 8][1]++;
        List<Columns> columns = List.of(BuiltTunes.pitched(), BuiltTunes.pitchedCut(),
                BuiltTunes.pitchedParts(), last);
        List<byte[]> tunes = columns.stream().map(BuiltTunes::pitchFile).toList();
        Sndh.Options options = new Sndh.Options("set", null, null, false, false);
        byte[] core = core();
        byte[] file = Sndh.of(core, tunes, options);
        int at = Sndh.coreAt(file, Sndh.even(Tune.getWord(file, 2) + 2));
        int table = at + Tune.getLong(file, at + Sndh.CORE_TABLE_AT);
        Set<Integer> sources = new HashSet<>();
        for (int i = 0; i < tunes.size(); i++) {
            int bound = at + Tune.getLong(file, table + 2 + 4 * i);
            TuneFile read = Bound.read(file, bound);
            same(read, tune(columns.get(i)));
            int index = bound + (i == 2 ? 40 : 36);
            for (int s = 0; s < read.sources().size(); s++) {
                sources.add(bound + Tune.getLong(file, index + 4 * s) & ~Tune.COUNTED);
            }
        }
        assertEquals(4, sources.size(), "fourteen sources, of which four are different");
        assertEquals(List.of(), Ticked.warnings(file, null));
        assertEquals(4, Layout.of(file).split("\"part\":\"pitch\",", -1).length - 1);
        for (int binds : new int[] {12, 13}) {
            Tune.putWord(core, 18, binds - 1);
            List<byte[]> set = binds == 12 ? tunes.subList(0, 2) : tunes;
            assertEquals("the core reads bound tunes to version " + (binds - 1) + ", and this"
                    + " binds at " + binds, assertThrows(IllegalArgumentException.class,
                            () -> Sndh.of(core, set, options)).getMessage());
        }
    }

    /** The memory of a host tune is the state block of its near part, with the
     *  workspace of the pitch sources. With a bank, the sources leave the near
     *  part and the pitch block stays (BINARIES.md 7). */
    @Test
    void theMemoryOfAHostTuneHasThePitchSources() {
        byte[] file = BuiltTunes.pitchFile(BuiltTunes.pitched());
        TuneFile tune = TuneFile.read(file);
        byte[] host = Host.tune(file, Claims.Fill.NONE);
        int memory = Tune.getLong(host, Host.TUNE_MEMORY_AT);
        assertEquals(Tune.align(Tune.getLong(host, Host.TUNE_HEAD + Bound.STATE_AT)), memory);
        assertTrue(memory >= tune.pitch().room(tune.sources(), false), "the memory is " + memory);
        byte[] banked = Host.tune(file, Claims.Fill.NONE,
                Bank.read(Bank.of(List.of(file, file), 1).file()));
        int pitch = Tune.getLong(host, Host.TUNE_HEAD + Bound.PITCH_AT);
        int end = pitch + Tune.getWord(host, Host.TUNE_HEAD + pitch + Bound.PITCH_SIZE_AT);
        assertArrayEquals(
                Arrays.copyOfRange(host, Host.TUNE_HEAD + pitch, Host.TUNE_HEAD + end),
                Arrays.copyOfRange(banked, Host.TUNE_BANK_HEAD + pitch, Host.TUNE_BANK_HEAD + end));
        assertTrue(Tune.getLong(banked, Host.TUNE_NEAR_AT) < Tune.getLong(host, Host.TUNE_NEAR_AT),
                "the near part is shorter with a bank");
    }

    /** A pitch source has its handlers in the workspace. The player does not
     *  need the handler of a square, a lookup handler or a page for it
     *  (SPEC.md 1.10.1, 3.4.4). */
    @Test
    void thePlayerHasNoOtherHandlerForAPitchSource() {
        TuneFile two = ticks(31, 13, 0, 1);
        assertFalse(Loops.in(two, 1), "a pitch source of two rows is a short loop");
        assertEquals(0, Loops.effects(List.of(two)));
        for (int loops = 0; loops < 2; loops++) {
            Set<String> blocks = Link.blocks(List.of(two), loops, false);
            for (String block : List.of("square", "square0", "loop", "loop0", "several")) {
                assertFalse(blocks.contains(block), "the loops " + loops + ": " + block);
            }
        }
        TuneFile tune = tune(BuiltTunes.pitchedCut());
        for (Pair pair : tune.pitch().pairs()) {
            assertNull(Link.lookup(tune, pair.source(), pair.target()), pair.toString());
            assertEquals(-1, Pages.form(tune, pair.source(), pair.target()), pair.toString());
        }
    }
}
