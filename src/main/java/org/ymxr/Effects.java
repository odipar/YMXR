package org.ymxr;

/**
 * The two effect slots in a frame of a dump, as effects of the schema: the
 * kind, the target of the ticks, the value for the source, and the select and
 * the count of the timer (SPEC.md 1.8, 1.9).
 *
 * <p>In YM6, bits 7 and 6 of the code are the kind. YM5 does not have these:
 * its first slot is always a SID voice, and its second a digidrum. The select
 * is that of the MFP, 1 to 7, as in the control column. A slot is empty if
 * its select or its count is 0, as in the reference player.
 */
final class Effects {

    /** A SID voice: a square wave on a volume register. */
    static final int SID = 1;

    /** A digidrum: a recording that is played through a volume register. */
    static final int DRUM = 2;

    /** A sinus SID, for which the reference player has an empty handler. The
     *  converter leaves it out. */
    static final int SINUS = 3;

    /** A sync buzzer: the timer starts the envelope again and again. */
    static final int BUZZER = 4;

    /** One slot of a frame. An empty slot has kind 0. */
    record Slot(int kind, int voice, int target, int data, int select, int count) {

        static final Slot EMPTY = new Slot(0, 0, 0, 0, 0, 0);

        boolean on() {
            return kind != 0;
        }
    }

    /** The registers of each slot: those with its code, its select and its
     *  count. */
    private static final int[][] WHERE = {{1, 6, 14}, {3, 8, 15}};

    private Effects() {
    }

    /** The two slots of a frame. */
    static Slot[] of(YmDump.Song song, int frame) {
        boolean ym6 = song.format().equals("YM6!");
        byte[][] r = song.registers();
        Slot[] out = new Slot[2];
        for (int slot = 0; slot < 2; slot++) {
            int code = r[WHERE[slot][0]][frame] & 0xF0;
            int voice = ((code >> 4) & 3) - 1;
            int select = (r[WHERE[slot][1]][frame] & 0xFF) >> 5;
            int count = r[WHERE[slot][2]][frame] & 0xFF;
            if (voice < 0 || select == 0 || count == 0) {
                out[slot] = Slot.EMPTY;
                continue;
            }
            int kind = ym6 ? (code >> 6) + 1 : slot == 0 ? SID : DRUM;
            int target = kind == BUZZER ? 13 : 8 + voice;
            out[slot] = new Slot(kind, voice, target, r[8 + voice][frame] & 0x1F,
                    select, count);
        }
        return out;
    }
}
