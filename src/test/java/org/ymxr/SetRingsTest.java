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
import java.util.List;
import java.util.SortedMap;
import java.util.TreeMap;
import org.dtx.Dtx3;
import org.junit.jupiter.api.Test;

/**
 * Tests the choice of the rings for a set (tools.md 4.7): the rule itself
 * with invented sizes, and the tune files that the tools pack with it.
 */
final class SetRingsTest {

    private static SortedMap<Integer, int[]> option(int... ringBytesState) {
        SortedMap<Integer, int[]> one = new TreeMap<>();
        for (int i = 0; i < ringBytesState.length; i += 3) {
            one.put(ringBytesState[i], new int[] {ringBytesState[i + 1], ringBytesState[i + 2]});
        }
        return one;
    }

    /** A tune can use a larger ring if its state block is still not larger
     *  than the largest one in the set. The first tune alone is 1,500 bytes
     *  with a ring of 60, and 1,700 with 120. The set of both is 7,800 bytes
     *  with that tune at 120, and 8,000 if each tune has its best ring. */
    @Test
    void aTuneTakesAWiderRingWhereTheSetsStateBlockHasRoomForIt() {
        List<SortedMap<Integer, int[]>> options = List.of(
                option(60, 1000, 500, 120, 800, 900),
                option(60, 5000, 2000, 120, 4000, 3000));
        assertArrayEquals(new int[] {120, 60}, SetRings.choose(options),
                "the B of 2,000 and the B of 3,000 both come to 7,800, and the smaller is"
                        + " kept");
    }

    @Test
    void ofTwoRingsOfTheSameBytesTheSmallerIsTaken() {
        List<SortedMap<Integer, int[]>> options = List.of(
                option(60, 700, 400, 120, 700, 600, 240, 900, 1000),
                option(60, 3000, 1500));
        assertArrayEquals(new int[] {60, 60}, SetRings.choose(options),
                "the first tune's 60 and 120 are both 700 bytes under the B of 1,500");
    }

    /** A set of one tune has the same ring as the tune alone: the one with
     *  the smallest sum of the table and the state block, and the smaller one
     *  if two are equal. */
    @Test
    void aSetOfOneComesToTheRingOfTheTuneAlone() {
        SortedMap<Integer, int[]> one = option(60, 4000, 1000, 120, 3500, 1500,
                240, 2600, 2400, 480, 2300, 4800);
        int least = Integer.MAX_VALUE;
        int ring = 0;
        for (var at : one.entrySet()) {
            if (at.getValue()[0] + at.getValue()[1] < least) {
                least = at.getValue()[0] + at.getValue()[1];
                ring = at.getKey();
            }
        }
        assertEquals(ring, SetRings.choose(List.of(one))[0]);
    }

    @Test
    void aTuneWithNoRingIsAnError() {
        assertEquals("tune 2 has no ring to choose", assertThrows(
                IllegalArgumentException.class,
                () -> SetRings.choose(List.of(option(60, 1, 1), option()))).getMessage());
    }

    /** If a tune cannot be packed with a ring, the note and the error have
     *  the message of DTX. With a cap of 1 this is so for each ring of this
     *  dump, because the end of its loop needs a token too (tools.md 4.9). */
    @Test
    void aCapThatATuneCannotKeepIsTheErrorOfDtx() throws IOException {
        byte[] dump = Files.readAllBytes(Path.of("ym/test/Circus Attractions  2.ym"));
        String expected = "no parse of units \\d+ to \\d+ keeps a cap of 1 tokens in 30 units";
        for (int ring : new int[] {Tune.CHOOSE, 60}) {
            Report report = new Report();
            String said = String.valueOf(assertThrows(IllegalArgumentException.class,
                    () -> YmToYmxr.convert(dump,
                            List.of("-dtx5", "-k1", "-cap1", "-m" + ring), report))
                    .getMessage());
            assertTrue(said.matches(expected), said);
            assertEquals(ring == Tune.CHOOSE ? 6 : 0, report.notes().stream()
                    .filter(note -> note.matches("no table through a ring of \\d+: " + expected))
                    .count(), report.notes().toString());
        }
    }

    private static Tune.Written converted(String dump) throws IOException {
        return YmToYmxr.convert(Files.readAllBytes(Path.of("ym/test", dump)), List.of("-dtx3"),
                new Report()).written();
    }

    private static final List<String> SET = List.of("DBA 2.ym", "DBA 5.ym",
            "Synergy Credits.ym");

    /** The size of a set: its tables and the largest state block. */
    private static long footprint(List<Tune.Written> set) {
        long tables = 0;
        int state = 0;
        for (Tune.Written tune : set) {
            tables += tune.table().length;
            state = Math.max(state, Tune.state(tune.table(), tune.pairs()));
        }
        return tables + state;
    }

    /** The tunes of a set after they are packed again. Each must have the
     *  same rows. The tables and the state block must not be larger than with
     *  the best ring for each tune alone, and for these three they are
     *  smaller. */
    @Test
    void aSetsRingsPackItsTablesInNoMoreBytes() throws IOException {
        List<Tune.Written> alone = new ArrayList<>();
        for (String dump : SET) {
            alone.add(converted(dump));
        }
        List<Tune.Written> set = SetRings.forSet(alone, Tune.packers(), new Report());
        for (int i = 0; i < alone.size(); i++) {
            assertEquals(TuneFile.read(alone.get(i).file()).table(),
                    TuneFile.read(set.get(i).file()).table(),
                    SET.get(i) + ": the table reads back as it did");
            assertEquals(TuneFile.read(alone.get(i).file()).sources(),
                    TuneFile.read(set.get(i).file()).sources(),
                    SET.get(i) + ": and its sources");
            assertEquals(Tune.name(alone.get(i).file()), Tune.name(set.get(i).file()),
                    SET.get(i) + ": and its name");
        }
        assertTrue(footprint(set) < footprint(alone), () -> "the set comes to "
                + footprint(set) + " bytes, and its tunes at their rings alone to "
                + footprint(alone));
    }

    /** ymxr-multi starts from tune files, and the tools of tools.md 7 from
     *  tunes that they are writing. Both must result in the same files for a
     *  set. */
    @Test
    void theTwoRoutesToASetWriteTheSameFiles() throws IOException {
        List<Tune.Written> alone = new ArrayList<>();
        List<byte[]> files = new ArrayList<>();
        for (String dump : SET) {
            alone.add(converted(dump));
            files.add(alone.get(alone.size() - 1).file());
        }
        List<Tune.Written> written = SetRings.forSet(alone, Tune.packers(), new Report());
        List<Tune.Written> read = SetRings.ofFiles(files, Tune.packers(), Tune.CHOOSE,
                new Report());
        for (int i = 0; i < SET.size(); i++) {
            assertArrayEquals(written.get(i).file(), read.get(i).file(), SET.get(i));
        }
    }

    @Test
    void aSetOfOneTuneIsTheTuneFileAsItWas() throws IOException {
        byte[] file = converted("Turrican - world 4-3.ym").file();
        assertArrayEquals(file, SetRings.ofFiles(List.of(file), Tune.packers(), Tune.CHOOSE,
                new Report()).get(0).file());
    }

    @Test
    void aRingNamedPacksEveryTableThroughIt() throws IOException {
        List<byte[]> files = new ArrayList<>();
        for (String dump : SET) {
            files.add(converted(dump).file());
        }
        List<Tune.Written> set = SetRings.ofFiles(files, Tune.packers(), 480, new Report());
        for (int i = 0; i < SET.size(); i++) {
            assertEquals(480, Dtx3.payload(set.get(i).table()).ring(), SET.get(i));
            assertEquals(TuneFile.read(files.get(i)).table(),
                    TuneFile.read(set.get(i).file()).table(), SET.get(i) + " reads back");
        }
    }

    /** A table is replaced by one of another length: the sources after it
     *  must move, and every other part of the file must stay the same. */
    @Test
    void aTableInPlaceOfAnotherMovesTheSourcesAfterIt() throws IOException {
        Tune.Written tune = converted("DBA 2.ym");
        assertArrayEquals(tune.file(), Tune.withTable(tune.file(), tune.table()),
                "the same table leaves the file as it is");
        List<Tune.Packed> plain = new ArrayList<>(tune.plain().values());
        byte[] wider = plain.get(plain.size() - 1).table();
        assertTrue(wider.length != tune.table().length, "the two tables differ in length");
        byte[] moved = Tune.withTable(tune.file(), wider);
        TuneFile before = TuneFile.read(tune.file());
        TuneFile after = TuneFile.read(moved);
        assertEquals(before.sources(), after.sources(), "the sources read back as they were");
        assertEquals(before.counted(), after.counted(), "and which of them are counted");
        assertEquals(before.table(), after.table(), "the table reads back as the same rows");
        assertEquals(Tune.name(tune.file()), Tune.name(moved), "the name is as it was");
        assertEquals(Tune.getLong(tune.file(), Tune.TABLE_AT), Tune.getLong(moved, Tune.TABLE_AT),
                "the table is where it was");
    }
    /**
     * A set of version 9 and version 10 that is packed again: each tune must
     * have the period for its number of columns, and in version 10 the
     * transformations must still come before the new DTX3 table.
     */
    @Test
    void aMappedTuneOfASetPacksThroughAMultipleOfItsColumns() {
        List<byte[]> files = List.of(BuiltTunes.mapped().file(), BuiltTunes.deferred().file());
        for (int ring : new int[] {Tune.CHOOSE, 480}) {
            List<Tune.Written> set = SetRings.ofFiles(files, Tune.packers(), ring,
                    new Report());
            int[] columns = {Columns.MAPPED, Columns.C};
            for (int i = 0; i < 2; i++) {
                assertEquals(0, Dtx3.payload(set.get(i).table()).ring() % columns[i],
                        "tune " + (i + 1) + " through a ring of " + ring);
                TuneFile before = TuneFile.read(files.get(i));
                TuneFile after = TuneFile.read(set.get(i).file());
                assertEquals(before.version(), after.version());
                assertEquals(before.table(), after.table(), "the rows of tune " + (i + 1));
                assertEquals(before.sources(), after.sources());
                assertEquals(before.transformations().size(),
                        after.transformations().size());
            }
            byte[] mapped = files.get(0);
            int index = Tune.getLong(mapped, Tune.TRANSFORMATIONS_AT);
            int tableAt = Tune.getLong(mapped, Tune.TABLE_AT);
            byte[] moved = set.get(0).file();
            assertArrayEquals(Arrays.copyOfRange(mapped, 0, Tune.indexAt(Tune.VERSION)),
                    Arrays.copyOfRange(moved, 0, Tune.indexAt(Tune.VERSION)), "the header");
            assertArrayEquals(Arrays.copyOfRange(mapped, index, tableAt),
                    Arrays.copyOfRange(moved, index, tableAt),
                    "the transformations, where they were");
        }
    }
}
