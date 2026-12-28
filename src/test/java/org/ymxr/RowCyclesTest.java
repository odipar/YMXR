package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.dtx.Dtx;
import org.dtx.Packer;
import org.junit.jupiter.api.Test;

/** The cycles of the player for each row of a tune ({@link RowCycles}). */
class RowCyclesTest {

    private static final List<Packer> DTX7 =
            Tune.packers(new Tune.Variant(Dtx.DTX7, 0), false, 0);

    /** Compares the differences between the rows of a tune in
     *  68k/test/row-cycles.txt with the calculated ones. A row can be off by
     *  100 cycles and a twentieth of its cycles. */
    @Test
    void theCyclesOfARowAreThoseThatTheRigCounted() throws IOException {
        String last = "";
        int base = 0;
        int[] busy = {};
        for (String line : Files.readAllLines(Path.of("68k/test/row-cycles.txt"))) {
            if (line.startsWith("#")) {
                continue;
            }
            String[] parts = line.split(" +");
            int row = Integer.parseInt(parts[1]);
            int counted = Integer.parseInt(parts[2]);
            if (!parts[0].equals(last)) {
                last = parts[0];
                busy = RowCycles.busy(DTX7, TuneFile.read(Files.readAllBytes(
                        Path.of("doc/conformance/tunes", last + ".ymxr"))));
                base = counted - busy[row + 1];
            }
            int cycles = busy[row + 1];
            int above = counted - base;
            assertTrue(Math.abs(above - cycles) <= 100 + cycles / 20, () -> line + " is "
                    + above + " cycles more than the first row of the tune, and not " + cycles);
        }
        assertEquals("voices", last, "the last tune of the list");
    }

    /** The advance to a row is in the call of the row before it, and the one
     *  to the repeat row also in the call of the last row. A variant other
     *  than DTX7 does not have the cycles. */
    @Test
    void theAdvanceToTheRepeatRowIsInTwoCalls() {
        byte[][] column = new byte[Columns.C][4];
        column[0][1] = 1;
        column[11][3] = 1;
        int[][] want = {{44, 0, 30, 0}, {0, 44, 30, 0}, {0, 0, 44, 0}, {0, 0, 30, 44},
            {0, 0, 30, 0}};
        for (int repeat = 0; repeat < want.length; repeat++) {
            assertArrayEquals(want[repeat], RowCycles.busy(DTX7, column, repeat, 0, List.of(),
                    Pitch.NONE), "a repeat to row " + repeat);
        }
        assertEquals(0, RowCycles.busy(Tune.packers(Tune.DTX3, false, 0), column, 0, 0,
                List.of(), Pitch.NONE).length, "DTX3");
    }
}
