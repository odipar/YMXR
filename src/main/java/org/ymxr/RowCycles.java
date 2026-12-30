package org.ymxr;

import java.util.ArrayList;
import java.util.BitSet;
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
 * from frame. Those of a pitch source are in {@link PitchCosts} and
 * {@link #PITCH_RESET}, and there are more for an effect whose pitch source
 * has a cut or a deferred start ({@link #CUT_START}).
 */
final class RowCycles {

    /** The kinds of a start with exact cycles, by the source: one row, a loop
     *  of two rows, and any other. For the other kinds, {@link #kind} returns
     *  the cycles. */
    private static final int ONE = 1;
    private static final int SQUARE = 2;
    private static final int LONG = 3;

    /** The cycles of a pitch source in a row, above those of the other columns
     *  of its effect: for a start, for a change of the note or the detune with
     *  the coarse bit, and for one without it. {@code rows} is the number of
     *  rows of the source. */
    private record PitchCosts(int rows, int start, int whole, int fine) {

        /** These cycles for a source. They depend on the number of its
         *  values, and on the number of rows whose value is not that of the
         *  row before. The first two are averages: the player needs more
         *  cycles if the handlers write other coarse halves than before
         *  (performance.md, A pitch source). */
        static PitchCosts of(Sources.Source source) {
            BitSet used = new BitSet();
            int rows = 0;
            int before = source.columns()[0][source.rows() - 1] & 0x7F;
            for (byte one : source.columns()[0]) {
                int value = one & 0x7F;
                rows += value != before ? 1 : 0;
                used.set(value);
                before = value;
            }
            int values = used.cardinality();
            return new PitchCosts(source.rows(), 400 + 26 * rows + 30 * values,
                    710 + 26 * rows + 30 * values, 262 + 12 * rows + 20 * values);
        }
    }

    /** The cycles for a reset of the place without a start. PITCH_PLACE has
     *  those for a start at the place of a pitch source that runs: with as many
     *  rows, and with another number of rows. */
    private static final int PITCH_RESET = 522;
    private static final int[] PITCH_PLACE = {170, 528};

    /** The cycles above these for an effect with a pair whose flag for a cut
     *  or a deferred start is set (SPEC.md 3.7): for a start, for a change
     *  with the coarse bit, and for one without it. CUT_WAITS is that for a
     *  deferred start of a pitch source, and CUT_OTHER that for one of another
     *  source while a pitch source runs. They are averages over sources of 8
     *  to 64 rows. */
    private static final int CUT_START = 800;
    private static final int CUT_WHOLE = 960;
    private static final int CUT_FINE = 290;
    private static final int CUT_WAITS = 1800;
    private static final int CUT_OTHER = 1300;

    /** The cycles for an effect on R13: for a start without a timer reset and
     *  with one, and for a stop, which waits until after the four effects. The
     *  other two are for a row that also sets R13, with a start or a stop. */
    private static final int SHAPE_START = 130;
    private static final int SHAPE_RESET = 350;
    private static final int SHAPE_BEGINS = 500;
    private static final int SHAPE_STOP = 500;
    private static final int SHAPE_ENDS = 700;

    private final byte[][] column;
    private final int effects;
    private final int[] kinds;
    private final List<PitchCosts> pitches;
    private final boolean[] cuts = new boolean[4];

    private RowCycles(byte[][] column, int effects, List<Sources.Source> sources,
                      Pitch pitch) {
        this.column = column;
        this.effects = effects;
        kinds = sources.stream().mapToInt(source -> kind(source, effects)).toArray();
        pitches = sources.stream().map(PitchCosts::of).toList();
        for (Pitch.Pair pair : pitch.pairs()) {
            cuts[pair.effect()] |= pair.cuts();
        }
    }

    /** The cycles for each row of these columns, with the sources of the
     *  tune. */
    static int[] of(byte[][] column, int effects, List<Sources.Source> sources,
                    Pitch pitch) {
        return new RowCycles(column, effects, sources, pitch).rows();
    }

    /** The cycles of the player beside the advance to each row (tools.md
     *  4.9), or an empty array if these packers do not write DTX7. The play
     *  call of a row ends with the advance to the next one. The advance to
     *  the repeat row is in two calls: that of the row before it, and that of
     *  the last row. */
    static int[] busy(List<Packer> packers, byte[][] column, int repeat, int effects,
                      List<Sources.Source> sources, Pitch pitch) {
        if (Tune.variant(packers).dtx() != Dtx.DTX7) {
            return new int[0];
        }
        int[] cycles = of(column, effects, sources, pitch);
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
        return busy(packers, columns(table), table.repeat(), one.effects(), sources,
                one.pitch());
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
        int[] pitched = new int[4];
        for (int row = 0; row < cycles.length; row++) {
            cycles[row] = registers(row);
            if (Columns.syncs(effects) && ((column[1][row] | column[3][row] | column[5][row])
                    & Columns.SYNC) != 0) {
                cycles[row] += 700;
            }
            for (int i = 0; i < running.length; i++) {
                cycles[row] += effect(row, i, running) + pitch(row, i, pitched);
            }
        }
        for (int i = 0; i < running.length; i++) {
            shapes(i, cycles);
        }
        return cycles;
    }

    /** Adds the cycles for effect {@code i} on R13 (SPEC.md 4.3 step 8), if a
     *  row needs the block {@code buzzer} for it ({@link Link#ramps}). */
    private void shapes(int i, int[] cycles) {
        int[] more = new int[cycles.length];
        int kept = 0;
        boolean on = false;
        boolean needs = false;
        for (int row = 0; row < cycles.length; row++) {
            int source = column[Columns.EFFECT + 4 * i + 1][row] & 0xFF;
            int control = column[Columns.EFFECT + 4 * i + 2][row] & 0xFF;
            boolean shape = set(13, row) == 1;
            if (set(Columns.EFFECT + 4 * i, row) == 1) {
                kept = column[Columns.EFFECT + 4 * i][row] & 0x7F;
            }
            boolean before = on;
            on = source > 0x80 ? Columns.shapes(kept) : on;
            if (source == 0x80 && control < 0x80 && on) {
                more[row] = SHAPE_STOP + (shape ? SHAPE_ENDS : 0);
                needs = true;
            } else if (source > 0x80 && (before || on)) {
                boolean resets = (control & Columns.TIMER_RESET) != 0;
                more[row] = !resets ? SHAPE_START : SHAPE_RESET + (shape ? SHAPE_BEGINS : 0);
            }
            needs |= (before || on) && shape && (source | control) >= 0x80;
        }
        for (int row = 0; needs && row < cycles.length; row++) {
            cycles[row] += more[row];
        }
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
        boolean tables = Columns.maps(effects) || Columns.cuts(effects)
                || Columns.pitches(effects);
        running[i] = kind;
        cycles += switch (kind) {
            case ONE -> tables ? 356 : 226;
            case SQUARE -> again ? tables ? 306 : 192 : tables ? 498 : 306;
            case LONG -> tables ? 448 + 190 * mapped : 318;
            default -> kind + 1000 * mapped;
        };
        return cycles + 1000 * cut + ((flags & Columns.DEFERRED) != 0 ? 1000 : 0);
    }

    /** The cycles for the pitch source of effect {@code i} in a row. {@code
     *  running} has for each effect the number of the pitch source that runs,
     *  or 0 without one. A row that starts a pitch source sets the note. A
     *  start in a row that sets the cut column has the cycles of CUT_START
     *  already ({@link #effect}). */
    private int pitch(int row, int i, int[] running) {
        int at = Columns.pitch(effects);
        if (at < 0) {
            return 0;
        }
        int note = column[at + 4 + i][row];
        int source = column[Columns.EFFECT + 4 * i + 1][row];
        int control = column[Columns.EFFECT + 4 * i + 2][row];
        int number = source & 0x7F;
        boolean waits = cuts[i] && (control & Columns.DEFERRED) != 0;
        if ((source & 0x80) != 0 && number > 0) {
            int was = running[i];
            running[i] = (note & Pitch.SET) != 0 && number <= pitches.size() ? number : 0;
            if (running[i] == 0) {
                return waits && was > 0 ? CUT_OTHER : 0;
            }
            PitchCosts next = pitches.get(number - 1);
            return next.start + (was == 0 || (control & Columns.PLACE_RESET) != 0 ? 0
                    : PITCH_PLACE[next.rows == pitches.get(was - 1).rows ? 0 : 1])
                    + (cuts[i] && set(Columns.cut(effects, i), row) == 0 ? CUT_START : 0)
                    + (waits ? CUT_WAITS : 0);
        }
        int now = running[i];
        int cycles = 0;
        if (now > 0 && (note & Pitch.SET) != 0) {
            boolean coarse = (note & Pitch.COARSE) != 0;
            PitchCosts one = pitches.get(now - 1);
            cycles = (coarse ? one.whole : one.fine)
                    + (!cuts[i] ? 0 : coarse ? CUT_WHOLE : CUT_FINE);
        }
        if ((source & 0x80) != 0) {
            running[i] = 0;
            return cycles;
        }
        boolean resets = (control & 0x80) != 0 && (control & Columns.PLACE_RESET) != 0;
        return cycles + (now > 0 && resets ? PITCH_RESET : 0);
    }

    /** 1 if column {@code c} is set in this row, and otherwise 0. The number
     *  of a group that the table does not have is below 0. */
    private int set(int c, int row) {
        return c < 0 ? 0 : column[c][row] >> 7 & 1;
    }
}
