package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;

/**
 * Checks how the build finds the fields of a core (doc/LINKER.md, The
 * library). The tables of two cores are compared with a simpler method, which
 * assembles the core for each piece, with bytes after only that piece. The
 * other tests use small cores that this class makes.
 */
@Execution(ExecutionMode.CONCURRENT)
final class FieldSearchTest {

    private static final Path RMAC = Rmac.path();
    private static final Path SOURCES = Path.of("68k");

    /** The pieces of a made core, in its order. */
    private static final List<String> PIECES =
            IntStream.range(0, 40).mapToObj(i -> "made_" + i).toList();

    /** The default core, and the one with the deferred start and the lookup,
     *  which has twins and gaps. */
    @TestFactory
    Stream<DynamicTest> anAssemblyForEachPieceFindsTheSameFields() {
        return Stream.of(Binaries.CORE, Binaries.binary(false, false, true, true, true))
                .map(binary -> DynamicTest.dynamicTest(binary.name(), () -> {
                    Pieces table = Pieces.carried(binary);
                    assertTrue(table.fields().size() > 300, binary.name());
                    Parallel.PROGRAMS.acquire();
                    try {
                        assertEquals(table.fields(), oneByOne(binary, table));
                    } finally {
                        Parallel.PROGRAMS.release();
                    }
                }));
    }

    private static List<Pieces.Field> oneByOne(Binaries.Binary binary, Pieces table)
            throws IOException {
        byte[] core = Binaries.carried(binary.name());
        Map<String, String> firsts = new HashMap<>();
        table.twins().forEach(twin -> firsts.put(twin.copy(), twin.first()));
        Map<Integer, Map<String, Integer>> moves = new TreeMap<>();
        for (Pieces.Piece piece : table.pieces()) {
            if (firsts.containsKey(piece.name())) {
                continue;
            }
            List<Pieces.Piece> both = table.pieces().stream().filter(one ->
                    piece.name().equals(firsts.getOrDefault(one.name(), one.name()))).toList();
            byte[] code = Pieces.padded(RMAC, SOURCES, binary, both, 256, core.length);
            for (int at = 0; at < core.length; at++) {
                if (code[at] != core[at]) {
                    moves.computeIfAbsent(at, k -> new TreeMap<>())
                            .put(piece.name(), (int) (byte) (code[at] - core[at]));
                }
            }
        }
        List<Pieces.Field> fields = new ArrayList<>();
        moves.forEach((at, by) -> fields.add(new Pieces.Field(at, 2, by)));
        return fields;
    }

    /** A core of words, in which word i is the distance from place from[i] to
     *  place to[i]. Place p comes after p pieces. */
    private static byte[] made(int[] from, int[] to, Set<String> set, int pad) {
        byte[] core = new byte[2 * from.length];
        for (int i = 0; i < from.length; i++) {
            int distance = distance(from[i], to[i], set, pad);
            core[2 * i] = (byte) (distance >> 8);
            core[2 * i + 1] = (byte) distance;
        }
        return core;
    }

    /** The distance between two places, if a piece is 10 bytes. */
    private static int distance(int from, int to, Set<String> set, int pad) {
        int bytes = 0;
        for (int i = Math.min(from, to); i < Math.max(from, to); i++) {
            bytes += 10 + (set.contains(PIECES.get(i)) ? pad : 0);
        }
        return from < to ? bytes : -bytes;
    }

    /** The assembler here fails with more than three padded pieces, as rmac
     *  does when a displacement is out of range. */
    @Test
    void aSetWithTooManyBytesIsSplit() throws IOException {
        int[] from = {0, 40, 7, 39, 12};
        int[] to = {40, 0, 8, 38, 12};
        List<Pieces.Field> fields = new FieldSearch("made", made(from, to, Set.of(), 0), PIECES,
                (set, pad) -> {
                    if (pad == FieldSearch.PAD && set.size() > 3) {
                        throw new IllegalStateException("out of range");
                    }
                    return made(from, to, set, pad);
                }).fields(false);
        List<Pieces.Field> expected = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            Map<String, Integer> moves = new TreeMap<>();
            for (int p = Math.min(from[i], to[i]); p < Math.max(from[i], to[i]); p++) {
                moves.put(PIECES.get(p), from[i] < to[i] ? 1 : -1);
            }
            expected.add(new Pieces.Field(2 * i, 2, moves));
        }
        assertEquals(expected, fields);
    }

    /** With a pad of 256 a field of one byte does not change, so the check
     *  with the small pad must find it. */
    @Test
    void aFieldOfOneByteStopsTheBuild() {
        FieldSearch search = new FieldSearch("made", new byte[] {0, 30}, PIECES,
                (set, pad) -> new byte[] {0, (byte) distance(3, 6, set, pad)});
        stops(search, false, "made: the byte at 1 is 36 with a pad of 2");
    }

    /** A word that becomes larger by the bytes after two pieces that do not
     *  follow one another. */
    @Test
    void aWordThatIsNotADistanceStopsTheBuild() {
        FieldSearch search = new FieldSearch("made", new byte[2], PIECES, (set, pad) ->
                new byte[] {(byte) ((distance(3, 4, set, pad) + distance(8, 9, set, pad)) >> 8),
                    0});
        stops(search, true, "made: the word at 0 changes, and is not the distance");
    }

    /** rmac writes a lea of 32,832 bytes forward without an error, as a
     *  negative displacement. A backward one of that value is right, and so is
     *  a word that does not belong to such an instruction. That is also so if
     *  the word before it is a field, as in a table. */
    @Test
    void aDisplacementThatIsTooLongStopsTheBuild() {
        byte[] lea = {0x4B, (byte) 0xFA, (byte) 0x80, 0x40};
        Pieces.Field forward = new Pieces.Field(2, 2, Map.of("made_1", 1));
        IllegalStateException stopped = assertThrows(IllegalStateException.class,
                () -> Pieces.reaches("made", lea, List.of(forward)));
        assertEquals("made: the displacement at 2 is 32832 bytes, and the most is 32767",
                stopped.getMessage());
        Pieces.reaches("made", lea, List.of(new Pieces.Field(2, 2, Map.of("made_1", -1))));
        Pieces.reaches("made", lea,
                List.of(new Pieces.Field(0, 2, Map.of("made_1", -1)), forward));
        lea[2] = 0x7F;
        Pieces.reaches("made", lea, List.of(forward));
        byte[] table = {0x00, 0x04, (byte) 0x80, 0x40};
        Pieces.reaches("made", table, List.of(forward));
    }

    private static void stops(FieldSearch search, boolean gaps, String said) {
        IllegalStateException stopped = assertThrows(IllegalStateException.class,
                () -> search.fields(gaps));
        assertTrue(String.valueOf(stopped.getMessage()).startsWith(said), stopped::toString);
    }

    @Test
    void theDocumentReadsTheSets() throws IOException {
        String doc = Files.readString(Path.of("doc/LINKER.md")).replaceAll("\\s+", " ");
        assertTrue(doc.contains("It makes " + FieldSearch.SETS + " sets of pieces"));
        assertTrue(doc.contains("with " + FieldSearch.PAD + " bytes after each piece of the"
                + " set"));
        assertTrue(doc.contains("more than " + FieldSearch.MOST + " pieces"));
        assertTrue(doc.contains("with " + FieldSearch.SMALL_PAD + " bytes after every piece"));
        int most = Binaries.all().stream().filter(Pieces::cuts)
                .map(Pieces::carried).mapToInt(table -> table.pieces().size())
                .max().orElseThrow();
        assertTrue(doc.contains("a core has up to " + most + " pieces"), "a core has " + most);
    }
}
