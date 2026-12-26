package org.ymxr;

import java.util.Arrays;
import org.dtx.Table;
import org.jspecify.annotations.Nullable;

/**
 * Makes the sources for the slots of a dump, from the dump alone. A SID voice
 * has two rows, its level and 0. A sync buzzer has one row, its shape. A
 * digidrum has the levels of the recording, and a last row in the middle of
 * the scale (YMXS, doc/ym.md 5.1). The converter gets its sources from YMXS,
 * so the check compares two independent readings of a dump.
 */
final class Sounds {

    /** The level of the last row of a digidrum: the middle of the scale, so
     *  that there is no click when a frame sets the register again. */
    private static final int PARK = 13;

    /** The level of each byte of an 8-bit sample. */
    private static final byte[] LEVELS = levels();

    private final byte[][] drums;

    /** Reads the digidrums of the song as levels of 4 bits. If the file has
     *  values of 4 bits, the level is the byte as it is. An 8-bit sample is
     *  linear sound, and its level is the one with the nearest amplitude
     *  (YMXS, ym.md 2.2). */
    Sounds(YmDump.Song song) {
        boolean fourBit = (song.attributes() & YmDump.Song.A_DRUM4BITS) != 0;
        byte[][] source = song.drums();
        drums = new byte[source.length][];
        for (int i = 0; i < source.length; i++) {
            drums[i] = new byte[source[i].length];
            for (int j = 0; j < source[i].length; j++) {
                drums[i][j] = fourBit ? (byte) (source[i][j] & 15)
                        : LEVELS[source[i][j] & 0xFF];
            }
        }
    }

    private static byte[] levels() {
        byte[] out = new byte[256];
        for (int sample = 0; sample < out.length; sample++) {
            for (byte level = 1; level < 16; level++) {
                if (Math.abs(amplitude(level) - sample)
                        < Math.abs(amplitude(out[sample]) - sample)) {
                    out[sample] = level;
                }
            }
        }
        return out;
    }

    /** The amplitude of a level: 0 for level 0, 255 for level 15, and a
     *  factor of the square root of 2 between two levels above 0. */
    private static double amplitude(int level) {
        return level == 0 ? 0 : 255 * Math.pow(2, (level - 15) / 2.0);
    }

    /** The source for a slot, or null if the slot is empty, for a sinus SID,
     *  and for a digidrum that the dump does not have. */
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

    /** Whether a source of a tune file has the same rows and the same repeat
     *  row as {@code sound}. */
    static boolean same(Table source, Sources.Source sound) {
        return source.columns() == 1 && source.repeat() == sound.repeat()
                && Arrays.equals(source.column(0), sound.columns()[0]);
    }

    /** The kind of a source in a tune file, which follows from its form: a
     *  digidrum plays once, a sync buzzer repeats one row, and a SID voice
     *  two. */
    static int kind(Table source) {
        if (source.repeat() == source.rows()) {
            return Effects.DRUM;
        }
        return source.rows() == 1 ? Effects.BUZZER : Effects.SID;
    }

    /** The value of a source in a tune file: the level of a SID voice, the
     *  shape of a sync buzzer, or the number of the first digidrum in the
     *  dump with the same rows, or -1 if there is none. */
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
