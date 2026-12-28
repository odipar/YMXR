package org.ymxr;

import java.util.Arrays;
import org.dtx.Table;

/**
 * A model of the frame in SPEC.md section 4: the values of the fourteen
 * registers after each row, and what each effect runs. It is a reader as in
 * R2.4, and does not write to a chip.
 *
 * <p>A register is -1 if a row has not set it yet. It is also -1 while an
 * effect writes it, from the row after the start. The ticks are not part of
 * the model, so the source, the target and the rate of an effect are those of
 * the rows, and its place in the source is not known.
 *
 * <p>The model also has what the last row wrote, which a record needs (SPEC.md
 * 7). {@code written} has the value of each register that the row set, and -1
 * for the others. For each effect it has whether the row set it, and which
 * control bits it had.
 */
final class Replay {

    /**
     * The state of an effect after a frame.
     *
     * <ul>
     * <li>{@code source} is 0 if the effect is stopped.
     * <li>{@code set} is true if the row sets a column of the effect.
     * <li>{@code timer}, {@code place} and {@code deferred} are bits 6, 5 and
     *     3 of the control column.
     * <li>{@code mapping} is the mapping of the last start or remap. It
     *     begins at 0, which leaves the values as they are.
     * <li>{@code cut} is the cut of the last start or recut. It begins at 0,
     *     which is the whole source.
     * <li>{@code note} and {@code detune} are those of the last row that sets
     *     them: an entry of the scale, and the number of a detune in the list
     *     of the source. Both begin at 0. {@code coarse} is the coarse bit of
     *     the row (SPEC.md 1.14).
     * </ul>
     *
     * <p>Until a deferred start has happened, the source still runs with the
     * mapping and the cut from before it. The model does not have this, since
     * it does not have ticks (SPEC.md 1.10.3, 1.11.3, 7.3).
     */
    record Effect(int target, int source, int select, int count, boolean started,
                  boolean set, boolean timer, boolean place, boolean deferred,
                  int mapping, int cut, int note, int detune, boolean coarse) {
        static final Effect NONE = new Effect(0, 0, 0, 0, false, false, false, false,
                false, 0, 0, 0, 0, false);
    }

    final int[] registers = new int[14];
    final int[] written = new int[14];
    /** The voices that the last row syncs, voice A in bit 0 to voice C in bit
     *  2. This is bit 5 of each coarse column in versions 13 to 15, and from
     *  version 16 on with bit 15 of the word at 10 (SPEC.md 1.12, 3.3.5). */
    int syncs;
    /** The voices with a sync length of 2 in version 14, for which the last
     *  row sets bit 4 of the coarse column, voice A in bit 0 to voice C in
     *  bit 2 (SPEC.md 1.12.2). */
    int evens;
    /** The sync length of voices A, B and C in the last row, 1 to 16. In
     *  version 15, and from version 16 on with bit 14 of the word at 10, it is
     *  the sync length column plus 1. In version 14 it is 2 if bit 4 is set.
     *  Otherwise it is 1 (SPEC.md 1.12.2). */
    final int[] lengths = {1, 1, 1};
    final Effect[] effect = new Effect[4];
    boolean envelopeWritten;
    private final Table table;
    private final byte[][] columns;
    /** The effects byte, with the marks of the file in the bits above it.
     *  They determine which columns come after column 29 (SPEC.md 3.3.5). */
    private final int effects;
    private int row;

    Replay(Table table, int effects) {
        this.table = table;
        this.columns = Columns.of(table);
        this.effects = effects;
        Arrays.fill(registers, -1);
        Arrays.fill(effect, Effect.NONE);
    }

    /** The row that the next step reads. */
    int row() {
        return row;
    }

    /** Plays a frame: it reads the next row as SPEC.md section 4 defines. */
    void step() {
        byte[] r = new byte[columns.length];
        for (int c = 0; c < r.length; c++) {
            r[c] = columns[c][row];
        }
        syncs = 0;
        evens = 0;
        for (int v = 0; Columns.syncs(effects) && v < 3; v++) {
            syncs |= (r[1 + 2 * v] & Columns.SYNC) != 0 ? 1 << v : 0;
            evens |= Columns.evens(effects) && (r[1 + 2 * v] & Columns.EVEN) != 0 ? 1 << v : 0;
            // bits 3 to 0 of the sync length column are the length less 1;
            // bits 7 to 4 are not assigned, and are ignored (SPEC.md 1.12.2)
            lengths[v] = Columns.lengths(effects) ? (r[Columns.length(effects, v)] & 15) + 1
                    : (evens & 1 << v) != 0 ? 2 : 1;
        }
        row++;
        if (row == table.rows()) {
            row = table.repeat();
        }
        for (int i = 0; i < 4; i++) {
            int t = Columns.EFFECT + 4 * i;
            Effect was = effect[i];
            // While an effect writes a volume register, the rows do not set
            // its column (SPEC.md 6 rule 1), and its value is not in the
            // model. The row that stops the effect sets the register again.
            if (was.source() != 0 && was.target() < 13) {
                registers[was.target()] = -1;
            }
            int target = (r[t] & 0x80) != 0 ? r[t] & 0x7F : was.target();
            int source = was.source();
            boolean started = false;
            if ((r[t + 1] & 0x80) != 0) {
                source = r[t + 1] & 0x7F;
                started = source != 0;
            }
            int select = was.select();
            int count = was.count();
            boolean timer = false;
            boolean place = false;
            boolean deferred = false;
            // A 0 in the count column normally means that the row does not
            // set it. With bit 4 of the control column it is the value 0,
            // with which the MFP counts 256 (SPEC.md 1.1, 1.9).
            boolean value = (r[t + 2] & 0x80) != 0
                    && (r[t + 2] & Columns.COUNT_VALUE) != 0;
            if ((r[t + 3] & 0xFF) != 0 || value) {
                count = r[t + 3] & 0xFF;
            }
            if ((r[t + 2] & 0x80) != 0) {
                select = r[t + 2] & 7;
                timer = (r[t + 2] & 0x40) != 0;
                place = (r[t + 2] & 0x20) != 0;
                deferred = (r[t + 2] & Columns.DEFERRED) != 0;
            }
            // A start or a remap can set the mapping, and a start or a recut
            // the cut. A stop ignores both columns, and ymxr-check reports a
            // stop that sets them (SPEC.md 1.10, 1.11, 6.4).
            int m = Columns.mapping(effects, i);
            int x = Columns.cut(effects, i);
            boolean mapped = m >= 0 && (r[m] & 0x80) != 0;
            boolean cut = x >= 0 && (r[x] & 0x80) != 0;
            boolean stop = (r[t + 1] & 0xFF) == 0x80;
            int mapping = mapped && !stop ? r[m] & 0x7F : was.mapping();
            int kept = cut && !stop ? r[x] & 0x7F : was.cut();
            // A row sets the note and the detune together. An effect also
            // keeps them while it does not run a pitch source (SPEC.md 1.14,
            // 4.3.3).
            int p = Columns.pitch(effects);
            boolean noted = p >= 0 && (r[p + 4 + i] & Pitch.SET) != 0;
            int note = noted ? (r[p + 4 + i] & Pitch.HIGH) << 8 | r[p + 8 + i] & 0xFF
                    : was.note();
            int detune = noted ? r[p + i] & 0xFF : was.detune();
            boolean coarse = noted && (r[p + 4 + i] & Pitch.COARSE) != 0;
            boolean set = ((r[t] | r[t + 1] | r[t + 2]) & 0x80) != 0 || r[t + 3] != 0 || mapped
                    || cut || noted;
            effect[i] = new Effect(target, source, select, count, started, set, timer, place,
                    deferred, mapping, kept, note, detune, coarse);
        }
        envelopeWritten = false;
        Arrays.fill(written, -1);
        for (int c = 0; c < 13; c++) {
            if (Columns.BESIDE_COLUMN[c] >= 0) {
                boolean zero = (r[Columns.BESIDE_COLUMN[c]] & Columns.BESIDE_BIT[c]) != 0;
                if (r[c] != 0 || zero) {
                    registers[c] = r[c] & 0xFF;
                    written[c] = registers[c];
                }
            } else if ((r[c] & 0x80) != 0) {
                registers[c] = r[c] & Columns.MASK[c];
                written[c] = registers[c];
            }
        }
        if ((r[13] & 0x80) != 0) {
            registers[13] = r[13] & 0x0F;
            written[13] = registers[13];
            envelopeWritten = true;
        }
    }
}
