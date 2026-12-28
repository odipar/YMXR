package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.ymxr.Pitch.Pair;
import org.ymxr.Pitch.Scale;

/**
 * Tests the pitch block (SPEC.md 3.7) and a tune file with one, with the same
 * cases as in the Go tree.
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
        assertEquals(chords(), Pitch.read(block, 0, block.length, 5));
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
                Case.bytes(b -> b[Pitch.HEAD + 7] = 0, "the list of pair 1 is 0 detunes at 44 of"
                        + " the pitch block, and it is 1 to 256 inside the block"),
                Case.bytes(b -> b[Pitch.HEAD + 4] = 1, "the list of pair 1 is 2 detunes at 300 of"
                        + " the pitch block, and it is 1 to 256 inside the block"),
                Case.bytes(b -> b[46] = 1, "detune 1 of pair 1 is outside the pitch block"),
                Case.bytes(b -> b[51]++, "detune 0 of pair 1 has an odd distance"));
        for (Case one : cases) {
            Parts parts = new Parts();
            one.change().accept(parts);
            byte[] block = parts.pitch().bytes();
            one.bytes().accept(block);
            assertEquals(one.message(), assertThrows(IllegalArgumentException.class,
                    () -> Pitch.read(block, 0, block.length, 5)).getMessage());
        }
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
                Pitch.SOURCE_BYTES + Pitch.parts(levels, buzzer),
                2 * row * levels.length + Pitch.RECORD_BYTES + row - 2);
        assertTrue(text.contains(want), "BINARIES.md 1.6 has another row than " + want);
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
}
