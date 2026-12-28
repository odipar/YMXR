package org.ymxr;

import java.util.ArrayList;
import java.util.List;
import org.dtx.Dtx;
import org.dtx.Packer;
import org.dtx.Table;

/**
 * The cycles of the player for each row of a tune, above those of a row that
 * leaves every column unset. The advance to the next row is not in them. They
 * are those of the player without {@code -buffered}.
 *
 * <p>The rig counted them for each kind of row (tools.md 17). Some kinds have
 * one average: a sync, a deferred start, a cut, and a start in a tune with a
 * sync, of a counted source, of a source with several columns and of copy
 * from frame.
 */
final class RowCycles {

    /** The kinds of a start with exact cycles, by the source: one row, a loop
     *  of two rows, and any other. For the other kinds, {@link #kind} returns
     *  the cycles. */
    private static final int ONE = 1;
    private static final int SQUARE = 2;
    private static final int LONG = 3;

    private final byte[][] column;
    private final int effects;
    private final int[] kinds;

    private RowCycles(byte[][] column, int effects, List<Sources.Source> sources) {
        this.column = column;
        this.effects = effects;
        kinds = sources.stream().mapToInt(source -> kind(source, effects)).toArray();
    }

    /** The cycles for each row of these columns, with the sources of the
     *  tune. */
    static int[] of(byte[][] column, int effects, List<Sources.Source> sources) {
        return new RowCycles(column, effects, sources).rows();
    }

    /** The cycles of the player beside the advance to each row (tools.md
     *  4.9), or an empty array if these packers do not write DTX7. The play
     *  call of a row ends with the advance to the next one. The advance to
     *  the repeat row is in two calls: that of the row before it, and that of
     *  the last row. */
    static int[] busy(List<Packer> packers, byte[][] column, int repeat, int effects,
                      List<Sources.Source> sources) {
        if (Tune.variant(packers).dtx() != Dtx.DTX7) {
            return new int[0];
        }
        int[] cycles = of(column, effects, sources);
        int[] busy = new int[cycles.length];
        System.arraycopy(cycles, 0, busy, 1, busy.length - 1);
        if (repeat < busy.length) {
            busy[repeat] = Math.max(busy[repeat], cycles[busy.length - 1]);
        }
        return busy;
    }

    /** The same for the table of a tune file. */
    static int[] busy(List<Packer> packers, TuneFile one) {
        List<Sources.Source> sources = new ArrayList<>();
        for (int n = 0; n < one.sources().size(); n++) {
            Table source = one.sources().get(n);
            sources.add(new Sources.Source(0, 0, columns(source), source.repeat(),
                    one.counted().get(n)));
        }
        Table table = one.table();
        return busy(packers, columns(table), table.repeat(), one.effects(), sources);
    }

    /** Every column of a table. */
    private static byte[][] columns(Table table) {
        byte[][] columns = new byte[table.columns()][];
        for (int c = 0; c < columns.length; c++) {
            columns[c] = table.column(c);
        }
        return columns;
    }

    private int[] rows() {
        int[] cycles = new int[column[0].length];
        int[] running = new int[4];
        for (int row = 0; row < cycles.length; row++) {
            cycles[row] = registers(row);
            if (Columns.syncs(effects) && ((column[1][row] | column[3][row] | column[5][row])
                    & Columns.SYNC) != 0) {
                cycles[row] += 700;
            }
            for (int i = 0; i < running.length; i++) {
                cycles[row] += effect(row, i, running);
            }
        }
        return cycles;
    }

    /** The cycles for columns 0 to 13 of a row. */
    private int registers(int row) {
        int cycles = 0;
        for (int c : new int[] {1, 3, 5, 6, 7, 8, 9, 10, 13}) {
            cycles += 26 * set(c, row);
        }
        for (int c = 0; c < 6; c += 2) {
            int coarse = column[c + 1][row];
            cycles += column[c][row] != 0 ? 30 : (coarse & 0x40) != 0 ? 66 : coarse != 0 ? 40 : 0;
        }
        int shape = column[13][row];
        if ((column[11][row] | column[12][row] | shape) == 0) {
            return cycles;
        }
        cycles += column[11][row] != 0 ? 44 : (shape & 0x40) != 0 ? 88 : 62;
        return cycles + (column[12][row] != 0 ? 10 : (shape & 0x20) != 0 ? 26 : 0);
    }

    private static int kind(Sources.Source source, int effects) {
        if (Columns.syncs(effects)) {
            return 3000;
        }
        if (source.width() > 1) {
            return 1250;
        }
        if (source.counted()) {
            return 850;
        }
        return source.rows() == 1 ? ONE
                : source.rows() == 2 && source.repeat() == 0 ? SQUARE : LONG;
    }

    /** The cycles for the columns of effect {@code i} in a row. {@code
     *  running} has for each effect the kind of the source that runs, which
     *  is 0 while there is none, and for copy from frame. */
    private int effect(int row, int i, int[] running) {
        int target = Columns.EFFECT + 4 * i;
        int source = target + 1;
        int control = target + 2;
        boolean counts = column[target + 3][row] != 0;
        int mapped = set(Columns.mapping(effects, i), row);
        int cut = set(Columns.cut(effects, i), row);
        if (set(target, row) + set(source, row) + set(control, row) + mapped + cut == 0) {
            return counts ? 52 : 0;
        }
        int flags = column[control][row];
        int cycles = 98 + 38 * set(target, row) + 18 * mapped;
        if (set(control, row) == 1) {
            // timers C and D have one control register
            boolean shared = i == 1 || i == 3;
            cycles += i == 1 ? 116 : i == 3 ? 72 : 0;
            cycles += (flags & Columns.TIMER_RESET) != 0 ? counts ? 160 : 188
                    : counts ? shared ? 138 : 172 : 134;
        }
        if (set(source, row) == 0) {
            return cycles + 240 * mapped + 1000 * cut;
        }
        int number = column[source][row] & 0x7F;
        if (number == 0 || number > kinds.length) {
            running[i] = 0;
            return cycles + (number == 0 ? 56 : 2000);
        }
        int kind = kinds[number - 1];
        boolean again = kind == running[i] && (flags & Columns.PLACE_RESET) == 0;
        boolean tables = Columns.maps(effects) || Columns.cuts(effects);
        running[i] = kind;
        cycles += switch (kind) {
            case ONE -> tables ? 356 : 226;
            case SQUARE -> again ? tables ? 306 : 192 : tables ? 498 : 306;
            case LONG -> tables ? 448 + 190 * mapped : 318;
            default -> kind + 1000 * mapped;
        };
        return cycles + 1000 * cut + ((flags & Columns.DEFERRED) != 0 ? 1000 : 0);
    }

    /** 1 if column {@code c} is set in this row, and otherwise 0. The number
     *  of a group that the table does not have is below 0. */
    private int set(int c, int row) {
        return c < 0 ? 0 : column[c][row] >> 7 & 1;
    }
}
