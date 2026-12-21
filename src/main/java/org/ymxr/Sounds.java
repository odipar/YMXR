package org.ymxr;

import java.util.Arrays;
import org.dtx.Table;
import org.jspecify.annotations.Nullable;

/**
 * The sources the slots of a dump select, built from the dump alone for
 * {@code ymxr-check}: a SID voice is two rows, its level and 0, a sync
 * buzzer one row, its shape, and a digidrum the recording's levels and a
 * closing row at mid-scale (YMXS, SPEC.md 3.2). The converter's sources
 * are YMXS's, so the check compares two readings of one dump.
 */
final class Sounds {

    /** The level a digidrum's last row leaves its register at: mid-scale,
     *  so the frame write that sets the register back does not click. */
    private static final int PARK = 13;

    private final byte[][] drums;

    /** The song's digidrums as 4-bit levels: the high nibble of an 8-bit
     *  sample, or the byte as it is where the file has 4-bit values. */
    Sounds(YmDump.Song song) {
        boolean fourBit = (song.attributes() & YmDump.Song.A_DRUM4BITS) != 0;
        byte[][] source = song.drums();
        drums = new byte[source.length][];
        for (int i = 0; i < source.length; i++) {
            drums[i] = new byte[source[i].length];
            for (int j = 0; j < source[i].length; j++) {
                drums[i][j] = (byte) (fourBit ? source[i][j] & 15 : (source[i][j] & 0xFF) >> 4);
            }
        }
    }

    /** The source of a slot, or null where the slot is empty, a sinus SID
     *  or a digidrum outside the dump. */
    Sources.@Nullable Source of(Effects.Slot slot) {
        int data = slot.kind() == Effects.DRUM ? slot.data() & 31 : slot.data() & 15;
        return switch (slot.kind()) {
            case Effects.SID -> Sources.Source.of(slot.kind(), data,
                    new byte[] {(byte) data, (byte) Sources.MARK}, 0);
            case Effects.BUZZER -> Sources.Source.of(slot.kind(), data,
                    new byte[] {(byte) (Sources.MARK | data)}, 0);
            case Effects.DRUM -> data < drums.length ? drum(data) : null;
            default -> null;
        };
    }

    private Sources.Source drum(int data) {
        byte[] rows = Arrays.copyOf(drums[data], drums[data].length + 1);
        rows[rows.length - 1] = (byte) (Sources.MARK | PARK);
        return Sources.Source.of(Effects.DRUM, data, rows, rows.length);
    }

    /** Whether a source of a tune file has the rows and the repeat row of
     *  {@code sound}. */
    static boolean same(Table source, Sources.Source sound) {
        return source.columns() == 1 && source.repeat() == sound.repeat()
                && Arrays.equals(source.column(0), sound.columns()[0]);
    }

    /** The kind of a source of a tune file, by its shape: a digidrum plays
     *  once, a sync buzzer repeats one row and a SID voice two. */
    static int kind(Table source) {
        if (source.repeat() == source.rows()) {
            return Effects.DRUM;
        }
        return source.rows() == 1 ? Effects.BUZZER : Effects.SID;
    }

    /** The value of a source of a tune file: the level of a SID voice, the
     *  shape of a sync buzzer, or the first digidrum of the dump with its
     *  rows, -1 where the dump has none. */
    int value(Table source) {
        if (kind(source) != Effects.DRUM) {
            return source.column(0)[0] & ~Sources.MARK & 0xFF;
        }
        for (int i = 0; i < drums.length; i++) {
            if (same(source, drum(i))) {
                return i;
            }
        }
        return -1;
    }
}
