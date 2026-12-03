package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.dtx.Table;
import org.junit.jupiter.api.Test;
import org.ymxr.Claims.Entry;
import org.ymxr.Claims.Fill;
import org.ymxs.Text;

/**
 * The claim list (SPEC.md 3.6) and the fill (tools.md 4.8), as the Go
 * tree's claims tests read them: the list of a structure, a tune file of
 * version 16 read back, the record's claims and restores, and the entries
 * each fill writes.
 */
final class ClaimsTest {

    /** The tune of YMXS's conformance kit, claims.json: six rows repeating
     *  to row 2. Timer C, effect 3, is claimed at rows 1 and 5 and restored
     *  at row 3; timer D, effect 1, is claimed and restored at row 2, the
     *  repeat row. */
    private static final String TUNE = """
            {
              "format": "ymxs",
              "version": 14,
              "tunes": [
                {
                  "title": "Claims and restores",
                  "composer": "",
                  "writer": "by hand",
                  "rate": 50,
                  "rows": 6,
                  "repeat": 2,
                  "sources": [
                    {"name": "square 13", "repeat": 0, "values": [13,0]}
                  ],
                  "transformations": [],
                  "registers": {
                    "r8": [-4,5,-1]
                  },
                  "timerA": {
                    "source": [1,-5],
                    "target": [9,-5],
                    "prescaler": [200,-5],
                    "count": [100,-1,90,-3],
                    "timerReset": [1,-5],
                    "placeReset": [1,-5]
                  },
                  "timerC": {
                    "source": [-1,1,-3,1],
                    "target": [-1,8,-4],
                    "prescaler": [-1,64,-4],
                    "count": [-1,100,101,-3],
                    "timerReset": [-1,1,-4],
                    "placeReset": [-1,1,-4],
                    "stop": [-3,1,-2],
                    "claim": [-1,1,-3,1],
                    "restore": [-3,1,-2]
                  },
                  "timerD": {
                    "source": [-2,1,-3],
                    "target": [-2,10,-3],
                    "prescaler": [-2,50,-3],
                    "count": [-2,120,-3],
                    "timerReset": [-2,1,-3],
                    "placeReset": [-2,1,-3],
                    "claim": [-2,1,-3],
                    "restore": [-2,1,-3]
                  }
                }
              ]
            }
            """;

    /** The list of the claims tune: a claim at row N an entry at the end of
     *  call N - 1, the claim at the repeat row an entry at the end of the
     *  last row's call as well, and a restore at row N an entry at the end
     *  of call N (SPEC.md 3.6.3). */
    private static final Claims LIST = new Claims(0, List.of(
            new Entry(0, 3, false), new Entry(1, 1, false), new Entry(2, 1, true),
            new Entry(3, 3, true), new Entry(4, 3, false), new Entry(5, 1, false)));

    /** The claims tune as a structure, the conformance kit's {@code
     *  claims}. */
    static org.ymxs.YMXS.Tune tune() {
        return Text.read(TUNE).tunes().get(0);
    }

    private static Schema.Made made() {
        return Schema.of(tune());
    }

    private static byte[] file(Schema.Made made) {
        return Tune.write(made.columns(), made.sources(), made.rate(), 1, Tune.CHOOSE,
                new Report()).file();
    }

    @Test
    void theClaimsOfAStructureAreTheClaimList() {
        Columns columns = made().columns();
        assertEquals(LIST, columns.claims);
        assertTrue((columns.effects & Columns.CLAIMS) != 0,
                "the effects used mark the claim list");
    }

    @Test
    void aTuneWithAClaimListWritesVersion16AndReadsBack() {
        byte[] written = file(made());
        assertEquals(Tune.CLAIM, Tune.getWord(written, 4));
        int at = Tune.getLong(written, Tune.CLAIMS_AT);
        byte[] list = LIST.bytes();
        assertArrayEquals(list, Arrays.copyOfRange(written, at, at + list.length));
        TuneFile read = TuneFile.read(written);
        assertEquals(Tune.CLAIM, read.version());
        assertEquals(LIST, read.claims());
    }

    @Test
    void theRecordOfAVersion16TuneHasTheClaimsAndTheRestores() {
        String record = new String(Trace.record(file(made()), 8), StandardCharsets.US_ASCII);
        List<String> keys = new ArrayList<>();
        List<String> lines = List.of(record.split("\n"));
        for (String line : lines.subList(1, lines.size())) {
            keys.add(key(line, "\"claims\":") + " " + key(line, "\"restores\":"));
        }
        // rows 0 to 5, then rows 2 and 3 of the loop: a frame's claims are
        // the entries at the end of the call before it, and its restores
        // those at the end of its call
        assertEquals(List.of(" ", "[3] ", "[1] [1]", " [3]", " ", "[3] ", "[1] [1]", " [3]"),
                keys);
    }

    /** The list after {@code name} in a line of the record, or empty where
     *  the line has no such key. */
    private static String key(String line, String name) {
        int at = line.indexOf(name);
        return at < 0 ? "" : line.substring(at + name.length(), line.indexOf(']', at) + 1);
    }

    /** A table of thirty columns, {@code rows} long and repeating to
     *  {@code repeat}, whose source column of effect i is {@code runs}'s
     *  entry i: 0x81 a start, 0x80 a Stop and 0 a row that leaves the
     *  effect as it is. */
    private static Table runs(int rows, int repeat, Map<Integer, Map<Integer, Integer>> runs) {
        byte[][] columns = new byte[Columns.C][rows];
        runs.forEach((i, of) -> of.forEach((f, source) ->
                columns[Columns.EFFECT + 4 * i + 1][f] = (byte) (int) source));
        return Table.of(rows, repeat, 1, columns);
    }

    /** One effect of a tune that plays once: started at row 2, stopped at
     *  row 5, started again at row 9. */
    private static Table once() {
        return runs(10, 10, Map.of(0, Map.of(2, 0x81, 5, 0x80, 9, 0x81)));
    }

    @Test
    void eachImplicitTimerIsClaimedAtInitWithoutAFill() {
        assertTrue(Claims.fill(Claims.NONE, once(), 1, Fill.NONE).empty());
    }

    @Test
    void lazyClaimsAtTheCallBeforeTheFirstRun() {
        assertEquals(new Claims(0, List.of(new Entry(1, 0, false))),
                Claims.fill(Claims.NONE, once(), 1, new Fill(true, -1)));
    }

    @Test
    void restoreReturnsATimerOverAGapOfGFramesOrMore() {
        // the Stop at row 5, then rows 6 to 8 before the run at row 9: a
        // gap of three calls
        assertEquals(new Claims(1, List.of(new Entry(5, 0, true), new Entry(8, 0, false))),
                Claims.fill(Claims.NONE, once(), 1, new Fill(false, 2)));
        assertEquals(new Claims(1, List.of()),
                Claims.fill(Claims.NONE, once(), 1, new Fill(false, 4)));
    }

    @Test
    void gZeroRestoresAsGOne() {
        assertEquals(Claims.fill(Claims.NONE, once(), 1, new Fill(false, 1)),
                Claims.fill(Claims.NONE, once(), 1, new Fill(false, 0)));
    }

    @Test
    void aTuneThatPlaysOnceRestoresAfterItsLastStop() {
        Table table = runs(10, 10, Map.of(0, Map.of(2, 0x81, 5, 0x80)));
        assertEquals(new Claims(0, List.of(new Entry(1, 0, false), new Entry(5, 0, true))),
                Claims.fill(Claims.NONE, table, 1, new Fill(true, Fill.GAP)));
    }

    @Test
    void aChangeMovesUntilItIsTheOnlyChangeOfItsCall() {
        // effects 0 and 1 start at row 2: effect 0's claim is at call 1,
        // and effect 1's moves one call earlier
        Table table = runs(10, 10, Map.of(0, Map.of(2, 0x81), 1, Map.of(2, 0x81)));
        assertEquals(new Claims(0, List.of(new Entry(0, 1, false), new Entry(1, 0, false))),
                Claims.fill(Claims.NONE, table, 3, new Fill(true, -1)));
        // both start at row 1: effect 1's claim moves before row 0, to init
        table = runs(10, 10, Map.of(0, Map.of(1, 0x81), 1, Map.of(1, 0x81)));
        assertEquals(new Claims(2, List.of(new Entry(0, 0, false))),
                Claims.fill(Claims.NONE, table, 3, new Fill(true, -1)));
    }

    @Test
    void aChangeMovesPastTheWritersChanges() {
        // effect 1 is explicit, claimed at the end of call 1; effect 0's
        // lazy claim moves to call 0
        Table table = runs(10, 10, Map.of(0, Map.of(2, 0x81), 1, Map.of(2, 0x81)));
        Claims list = new Claims(0, List.of(new Entry(1, 1, false)));
        assertEquals(new Claims(0, List.of(new Entry(0, 0, false), new Entry(1, 1, false))),
                Claims.fill(list, table, 3, new Fill(true, -1)));
    }

    @Test
    void aGapEndsAtTheWrap() {
        // a tune of 10 rows repeating to row 4: the effect starts at row 6
        // and stops at row 8, so the loop runs it; the tune has the timer at
        // the wrap, and the lazy claim comes before the loop
        Table table = runs(10, 4, Map.of(0, Map.of(6, 0x81, 8, 0x80)));
        Claims got = Claims.fill(Claims.NONE, table, 1, new Fill(true, -1));
        assertEquals(new Claims(0, List.of(new Entry(3, 0, false))), got);
        assertEquals(1, got.wrap(4), "every entry is before row 4");
    }

    @Test
    void aListReadsBackFromItsBytes() {
        Claims list = new Claims(5, List.of(new Entry(3, 2, true), new Entry(3, 1, false),
                new Entry(70000, 3, false)));
        assertArrayEquals(new byte[] {0, 3, 5, 0, 0, 0, 0, 3, 2, 1, 0, 0, 0, 3, 1, 0, 0, 1,
                0x11, 0x70, 3, 0}, list.bytes());
        assertEquals(0xF, list.effects());
        assertEquals(2, list.claimed(3));
        assertEquals(4, list.restored(3));
    }
}
