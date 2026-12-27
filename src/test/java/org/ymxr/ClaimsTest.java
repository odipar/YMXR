package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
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
 * Tests the claim list (SPEC.md 3.6) and the flags that fill it (tools.md
 * 4.8), with the same cases as in the Go tree: the list of a structure, a
 * tune file of version 16 that is read back, the claims and restores in the
 * record, and the entries that each flag adds.
 */
final class ClaimsTest {

    /** The tune of claims.json in the conformance kit of YMXS, with six rows
     *  that repeat to row 2. Timer C, effect 3, is claimed in rows 1 and 5
     *  and restored in row 3. Timer D, effect 1, is claimed and restored in
     *  row 2, the repeat row. */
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

    /** The list of that tune (SPEC.md 3.6.3). A claim in row N is an entry at
     *  the end of call N - 1. A claim in the repeat row is also an entry at
     *  the end of the call for the last row. A restore in row N is an entry
     *  at the end of call N. */
    private static final Claims LIST = new Claims(0, List.of(
            new Entry(0, 3, false), new Entry(1, 1, false), new Entry(2, 1, true),
            new Entry(3, 3, true), new Entry(4, 3, false), new Entry(5, 1, false)));

    /** That tune as a structure, which is {@code claims} in the conformance
     *  kit. */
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
        // rows 0 to 5, and then rows 2 and 3 of the loop: the claims of a
        // frame are the entries at the end of the call before it, and its
        // restores those at the end of its call
        assertEquals(List.of(" ", "[3] ", "[1] [1]", " [3]", " ", "[3] ", "[1] [1]", " [3]"),
                keys);
    }

    /** The list after {@code name} in a line of the record, or an empty text
     *  if the line does not have it. */
    private static String key(String line, String name) {
        int at = line.indexOf(name);
        return at < 0 ? "" : line.substring(at + name.length(), line.indexOf(']', at) + 1);
    }

    /** A table of thirty columns and {@code rows} rows that repeats to
     *  {@code repeat}. {@code runs} has the source column of each effect:
     *  0x81 for a start and 0x80 for a stop. A row that is not in it has 0
     *  and leaves the effect as it is. */
    private static Table runs(int rows, int repeat, Map<Integer, Map<Integer, Integer>> runs) {
        byte[][] columns = new byte[Columns.C][rows];
        runs.forEach((i, of) -> of.forEach((f, source) ->
                columns[Columns.EFFECT + 4 * i + 1][f] = (byte) (int) source));
        return Table.of(rows, repeat, 1, columns);
    }

    /** An effect in a tune that plays once: it starts in row 2, stops in row
     *  5 and starts again in row 9. */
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
        // after the stop in row 5, rows 6 to 8 come before the start in row
        // 9, which is a gap of three calls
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
        // effects 0 and 1 both start in row 2: the claim of effect 0 is in
        // call 1, and that of effect 1 one call earlier
        Table table = runs(10, 10, Map.of(0, Map.of(2, 0x81), 1, Map.of(2, 0x81)));
        assertEquals(new Claims(0, List.of(new Entry(0, 1, false), new Entry(1, 0, false))),
                Claims.fill(Claims.NONE, table, 3, new Fill(true, -1)));
        // both start in row 1: the claim of effect 1 would be before row 0,
        // so it is in init
        table = runs(10, 10, Map.of(0, Map.of(1, 0x81), 1, Map.of(1, 0x81)));
        assertEquals(new Claims(2, List.of(new Entry(0, 0, false))),
                Claims.fill(Claims.NONE, table, 3, new Fill(true, -1)));
    }

    @Test
    void aChangeMovesPastTheWritersChanges() {
        // the claim of effect 1 is explicit, at the end of call 1, so the
        // lazy claim of effect 0 is in call 0
        Table table = runs(10, 10, Map.of(0, Map.of(2, 0x81), 1, Map.of(2, 0x81)));
        Claims list = new Claims(0, List.of(new Entry(1, 1, false)));
        assertEquals(new Claims(0, List.of(new Entry(0, 0, false), new Entry(1, 1, false))),
                Claims.fill(list, table, 3, new Fill(true, -1)));
    }

    @Test
    void aGapEndsAtTheWrap() {
        // A tune of 10 rows that repeats to row 4. The effect starts in row 6
        // and stops in row 8, so it runs in the loop. The tune then has the
        // timer when it repeats, and the lazy claim comes before the loop.
        Table table = runs(10, 4, Map.of(0, Map.of(6, 0x81, 8, 0x80)));
        Claims got = Claims.fill(Claims.NONE, table, 1, new Fill(true, -1));
        assertEquals(new Claims(0, List.of(new Entry(3, 0, false))), got);
        assertEquals(1, got.wrap(4), "every entry is before row 4");
    }

    /** Each pass needs the claims in the call for the repeat row, so they stay
     *  there, also where the call has another entry (tools.md 4.8). */
    @Test
    void aClaimAtTheRepeatRowStaysInTheLoop() {
        // Both effects start in row 1 and stop in row 2, and the tune repeats
        // to row 0. Each pass claims both timers in call 0, the only call
        // between the repeat and row 1.
        Table table = runs(5, 0, Map.of(0, Map.of(1, 0x81, 2, 0x80),
                1, Map.of(1, 0x81, 2, 0x80)));
        assertEquals(new Claims(0, List.of(new Entry(0, 0, false), new Entry(0, 1, false),
                new Entry(2, 0, true), new Entry(3, 1, true))),
                Claims.fill(Claims.NONE, table, 3, new Fill(true, 1)));
        // The repeat row is row 4. Call 3 is idle and has no entry, but it is
        // before the loop.
        Map<Integer, Integer> later = Map.of(0, 0x81, 1, 0x80, 5, 0x81, 6, 0x80);
        assertEquals(new Claims(3, List.of(new Entry(1, 0, true), new Entry(2, 1, true),
                new Entry(4, 0, false), new Entry(4, 1, false),
                new Entry(6, 0, true), new Entry(7, 1, true))),
                Claims.fill(Claims.NONE, runs(9, 4, Map.of(0, later, 1, later)), 3,
                        new Fill(true, 1)));
        // The tune claims or restores the timer of effect 1 in every row.
        Claims list = new Claims(0, List.of(new Entry(0, 1, false), new Entry(1, 1, true),
                new Entry(2, 1, false), new Entry(3, 1, true)));
        assertEquals(new Claims(0, List.of(new Entry(0, 0, false), new Entry(0, 1, false),
                new Entry(1, 1, true), new Entry(2, 0, true), new Entry(2, 1, false),
                new Entry(3, 1, true))),
                Claims.fill(list, runs(4, 0, Map.of(0, Map.of(1, 0x81, 2, 0x80))), 3,
                        new Fill(true, 1)));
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

    /** The row of an entry is an unsigned long, so the reader must compare the
     *  order of two rows of 2^31 and more. */
    @Test
    void theRowsOfAListAreUnsigned() {
        byte[] list = {0, 2, 0, 0, (byte) 0x80, 0, 0, 5, 0, 0, (byte) 0x80, 0, 0, 1, 0, 1};
        assertEquals("entry 2 of the claim list comes before entry 1: the entries are in row"
                + " order, and within a row the restores before the claims, effects 0 to 3",
                assertThrows(IllegalArgumentException.class, () -> TuneFile.claims(list, 0))
                        .getMessage());
        list[7] = 1;
        assertThrows(IllegalArgumentException.class, () -> TuneFile.claims(list, 0),
                "a claim and then a restore in the same row");
        list[13] = 5;
        assertEquals(2, TuneFile.claims(list, 0).entries().size());
    }

    /** Two tunes that restore Timer A while an effect runs on it, claim it
     *  again and start the source at the same rate, without a reset. The
     *  start is in row 4 of the first one. In the second one it is in the
     *  repeat row, after a restore and a claim in the loop. */
    static final List<String> RESTORED = List.of(
            restored("null", "[1,-3,1,-3]", "[1,-1,2,-1,1,-1,2,-1]"),
            restored("2", "[1,-1,1,-5]", "[1,-4,2,-1,1]"));

    private static String restored(String repeat, String source, String claims) {
        return """
                {"format":"ymxs","version":15,"tunes":[{"title":"t","composer":"",
                "writer":"","rate":50,"rows":8,"repeat":R,
                "sources":[{"name":"square","repeat":0,"values":[15,0]}],"transformations":[],
                "registers":{"r0":[200,-7],"r1":[0,-7],"r7":[62,-7]},
                "timerA":{"source":S,"target":[8,-7],"prescaler":[64,-7],"count":[96,-7],
                "claimRestore":C}}]}
                """.replace("R,", repeat + ",").replace("S,", source + ",")
                .replace("C}", claims + "}");
    }

    /** A restore stops the timer, so a start after it writes the control and
     *  the count, also at the rate from before (SPEC.md 6, rule 3(b)). */
    @Test
    void aStartAfterARestoreWritesItsRate() {
        for (int n = 0; n < 2; n++) {
            byte[][] column = Schema.of(Padding.toUnit(Text.read(RESTORED.get(n)).tunes().get(0),
                    1, new Report())).columns().column;
            int row = n == 0 ? 4 : 2;
            assertEquals(0x85, column[Columns.EFFECT + 2][row] & 0xFF, "the control of tune " + n);
            assertEquals(96, column[Columns.EFFECT + 3][row], "the count of tune " + n);
        }
    }
}
