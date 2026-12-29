package org.ymxr;

import java.util.List;

/**
 * The tunes that are made by a program: the two dumps under {@code ym/test}
 * with effects that no recorded file has, and the tunes for the conformance
 * kit. The two dumps came from the rig of YMX, and {@code BuiltTunesTest}
 * compares them with the ones made here.
 *
 * <p>A YM6 frame has two slots for effects. Each has three fields in register
 * bits that are not used otherwise:
 *
 * <pre>
 *   slot  code        prescaler   count
 *   1     R1 bits 7-4  R6 bits 7-5  R14
 *   2     R3 bits 7-4  R8 bits 7-5  R15
 * </pre>
 *
 * <p>Bits 7-6 of a code are the kind: 00 for a SID, 01 for a DigiDrum and 11
 * for a Sync-Buzzer. Bits 5-4 are the voice plus one, and 00 is an empty
 * slot. The volume register of the voice has the parameter: the highest
 * volume of a SID, the sample number of a drum, or the envelope shape of a
 * buzzer.
 */
final class BuiltTunes {

    /** The ring for a test. With a fixed ring a test packs only once, instead
     *  of once for each ring that the writer can choose. */
    static final int RING = 960;

    /** The number of frames of the preempt tune. */
    static final int PREEMPT_FRAMES = 400;
    /** The number of frames of the retrigger-retune tune. */
    static final int RETRIGGER_RETUNE_FRAMES = 600;

    private BuiltTunes() {
    }

    /**
     * A sync buzzer on voice C, which runs from frame 8 to the end. Its shape
     * and its rate change together in every fiftieth frame. That row restarts
     * a running source with a new rate and a new shape, without a stop.
     */
    static byte[] retriggerRetune() {
        int frames = RETRIGGER_RETUNE_FRAMES;
        byte[][] v = bed(frames);
        for (int f = 0; f < frames; f++) {
            v[8][f] = 12;
            v[9][f] = 12;
            if (f < 8) {
                v[10][f] = 11;
                continue;
            }
            int step = (f - 8) / 50;
            v[1][f] |= (byte) 0xF0;                 // sync-buzzer, voice C
            v[6][f] |= (byte) ((5 + step % 3) << 5);
            v[14][f] = (byte) (60 + step % 40);
            v[10][f] = (byte) (step % 2 == 0 ? 0x0A : 0x0C);
        }
        return GenYm.ym6File(frames, v);
    }

    /**
     * A drum on a voice on which a SID runs, which no recorded file has. Both
     * slots are for voice A, and the SID is still set in the frame of the
     * drum. The start of the drum therefore stops the SID, which starts again
     * after the drum.
     */
    static byte[] preempt() {
        int frames = PREEMPT_FRAMES;
        byte[][] v = bed(frames);
        byte[] drum = new byte[150];
        for (int i = 0; i < drum.length; i++) {
            drum[i] = (byte) (128 + 100 * Math.sin(i * 0.2));
        }
        for (int f = 0; f < frames; f++) {
            v[8][f] = 13;
            v[1][f] |= (byte) 0x10;                 // SID, voice A
            v[6][f] |= (byte) ((4 + (f / 20) % 4) << 5);
            v[14][f] = (byte) (60 + f % 40);
            if (f % 20 == 0 && f > 0) {             // DigiDrum, voice A
                v[3][f] |= (byte) 0x50;
                v[8][f] = (byte) (5 << 5);          // prescaler, sample 0
                v[15][f] = (byte) 80;
            }
        }
        return GenYm.ym6File(frames, v, drum);
    }

    /**
     * A tone period whose fine byte is 0, on each voice. In the columns of
     * R0, R2 and R4 a 0 means unset, so bit 6 of the coarse column marks such
     * a period (SPEC.md 1.1.2). Each voice falls and rises in 16 rows, past a
     * multiple of 256. On the way down that row leaves the coarse register
     * unset, and on the way up it sets it. The noise period falls to 0 and
     * rises in the same 16 rows. The three voices and the noise are heard in
     * every row, so a writer keeps each of these periods (YMXS, SPEC.md 6,
     * rule 5).
     */
    static Tune.Written fineZero() {
        int frames = 32;
        byte[][] c = new byte[Columns.C][frames];
        c[7][0] = (byte) (0x80 | 0x18);                  // three tones, noise on voice C
        int[] lowest = {0x0C0, 0x2C0, 0x5C0};
        for (int v = 0; v < 3; v++) {
            c[8 + v][0] = (byte) (0x80 | (12 - v));
            int before = -1;
            for (int f = 0; f < frames; f++) {
                int period = lowest[v] + 0x10 * Math.abs(8 - (f + 3 * v) % 16);
                boolean coarse = before >> 8 != period >> 8;
                c[2 * v][f] = (byte) period;
                c[2 * v + 1][f] = (byte) ((coarse ? 0x80 | period >> 8 : 0)
                        | ((period & 0xFF) == 0 ? 0x40 : 0));
                before = period;
            }
        }
        for (int f = 0; f < frames; f++) {
            c[6][f] = (byte) (0x80 | Math.abs(8 - f % 16));
        }
        return Tune.write(new Columns(c, 0, 0), new Sources(List.of()), 50, YmToYmxr.UNIT, RING,
                new Report());
    }

    /**
     * A tune made row by row, with what a dump cannot have: all four effects
     * at the same time, on Timers A, D, B and C, a frame rate of 60 Hz, and
     * rows that section 4 allows but the converter never writes. It has 120
     * rows and repeats to row 30. That row sets every register and every
     * effect, so that the state is known when the tune repeats.
     *
     * <ul>
     * <li>Effect 0, Timer A: a SID source of two rows on R8, from row 2.
     *     Later rows only change the count, only change the select, only set
     *     bit 5 with the same select, only set bit 5 with a new source, and
     *     only set bit 6. Then it stops, with a volume in the row, and starts
     *     again with the same source. While it runs, its target is set to R1,
     *     which the next start uses.
     * <li>Effect 1, Timer D: a drum of 40 rows on R10 with select 7, from row
     *     5. It ends at row 1, which has bit 7 set.
     * <li>Effect 2, Timer B: a buzzer of one row on R13, from row 3. A row
     *     sets R13 while it runs, and another restarts it with a new rate.
     * <li>Effect 3, Timer C: a source of five rows on R9 that repeats to its
     *     row 2, from row 30, while effect 1 runs with another select. Then a
     *     change of the count, a stop, and a stop without a running source.
     * </ul>
     *
     * <p>Rows 12 and 13 write a fine byte of tone A that is 0 and one that is
     * not, with bit 6 of the coarse column, and with and without the set bit
     * of that column. Rows 14 and 16 do the same for the envelope period,
     * with the bit in the column beside it and R13 unset. Columns that are
     * not set can have any value with bit 7 clear (1.1), and here they do.
     */
    static Tune.Written fourTimers() {
        int frames = 120;
        int repeat = 30;
        byte[][] c = new byte[Columns.C][frames];
        int[] bed = {0x40, 1, 0x30, 2, 0x20, 3, 5, 0x38, 12, 12, 11, 60, 1, 8};
        for (int f = 0; f < frames; f++) {
            boolean all = f == 0 || f == repeat;
            for (int r = 0; r < 14; r++) {
                if (all) {
                    int v = bed[r] + (f == repeat ? 1 : 0);
                    c[r][f] = (byte) (r == 13 || Columns.BESIDE_COLUMN[r] < 0 ? 0x80 | v : v);
                }
            }
            if (f > 0 && f % 5 == 1) {
                c[0][f] = (byte) (0x40 + f % 90);           // tone A fine, a value
            }
            if (f % 7 == 3) {
                c[2][f] = (byte) (0x30 + f % 40);
                c[3][f] = (byte) (0x80 | (2 + f / 40 % 2));
            }
            if (f % 11 == 4) {
                c[6][f] = (byte) (0x80 | f % 32);
            }
            // the values that a column can have while it is not set: bit 7 is
            // clear, and also bits 6 and 5 in the columns that have a bit for
            // a fine byte or for R13
            if (f % 9 == 8) {
                c[8][f] = 0x0F;
                c[Columns.EFFECT + 1][f] = 0x05;
                c[Columns.EFFECT + 2][f] = 0x07;
                c[13][f] = 0x0A;
            }
        }
        c[0][12] = 0;                                    // fine 0 without the coarse set bit
        c[1][12] = 0x40;
        c[0][13] = 0x55;                                 // fine not 0 with the coarse's bit 6
        c[1][13] = 0x40;
        c[0][17] = 0x56;                                 // the same with the coarse set
        c[1][17] = (byte) (0x80 | 0x40 | 2);
        c[11][14] = 0;                                   // envelope fine 0 by the bit beside it
        c[13][14] = 0x40;
        c[11][18] = 0x33;                                // envelope fine not 0 with the bit
        c[13][18] = 0x40;
        c[12][16] = 0;                                   // envelope coarse 0 the same way
        c[13][16] = 0x20;
        int start = 0x80 | Columns.TIMER_RESET | Columns.PLACE_RESET;
        int e0 = Columns.EFFECT;
        int e1 = Columns.EFFECT + 4;
        int e2 = Columns.EFFECT + 8;
        int e3 = Columns.EFFECT + 12;
        // effect 0, Timer A: the SID on R8
        c[e0][2] = (byte) (0x80 | 8);
        c[e0 + 1][2] = (byte) (0x80 | 1);
        c[e0 + 2][2] = (byte) (start | 5);
        c[e0 + 3][2] = 100;
        c[e0 + 3][10] = 90;                              // only the count
        c[e0 + 2][20] = (byte) (0x80 | 4);               // only the select, with the same count
        c[e0 + 2][34] = (byte) (0x80 | Columns.PLACE_RESET | 4);   // only bit 5
        c[e0 + 1][38] = (byte) (0x80 | 5);               // a new source, only bit 5
        c[e0 + 2][38] = (byte) (0x80 | Columns.PLACE_RESET | 4);
        c[e0 + 2][42] = (byte) (0x80 | Columns.TIMER_RESET | 4);   // only bit 6, with the same count
        c[e0 + 1][50] = (byte) 0x80;                     // a stop, the volume set
        c[8][50] = (byte) (0x80 | 12);
        c[e0 + 1][60] = (byte) (0x80 | 1);               // the same source again
        c[e0 + 2][60] = (byte) (start | 5);
        c[e0 + 3][60] = 100;
        c[e0][70] = (byte) (0x80 | 1);                   // the target, for the next start
        c[e0 + 1][80] = (byte) (0x80 | 1);               // started on R1, R8 set again
        c[e0 + 2][80] = (byte) (start | 5);
        c[e0 + 3][80] = 100;
        c[8][80] = (byte) (0x80 | 12);
        c[e0][repeat] = (byte) (0x80 | 8);               // the repeat row restarts it on R8
        c[e0 + 1][repeat] = (byte) (0x80 | 1);
        c[e0 + 2][repeat] = (byte) (start | 5);
        c[e0 + 3][repeat] = 100;
        // effect 1, Timer D: the drum on R10, which ends at row 1
        c[e1][5] = (byte) (0x80 | 10);
        c[e1 + 1][5] = (byte) (0x80 | 2);
        c[e1 + 2][5] = (byte) (start | 7);
        c[e1 + 3][5] = (byte) 200;
        c[e1 + 1][repeat] = (byte) (0x80 | 2);           // the repeat row starts it again
        c[e1 + 2][repeat] = (byte) (start | 6);
        c[e1 + 3][repeat] = (byte) 100;
        c[e1 + 1][95] = (byte) (0x80 | 2);               // again, ends at row 1
        c[e1 + 2][95] = (byte) (start | 7);
        c[e1 + 3][95] = (byte) 200;
        // effect 2, Timer B: the buzzer on R13
        c[e2][3] = (byte) (0x80 | 13);
        c[e2 + 1][3] = (byte) (0x80 | 3);
        c[e2 + 2][3] = (byte) (start | 6);
        c[e2 + 3][3] = 80;
        c[13][15] = (byte) (0x80 | 0x0C);                // R13 set beside the buzzer
        c[e2 + 1][25] = (byte) (0x80 | 3);               // restarted with a new rate
        c[e2 + 2][25] = (byte) (start | 7);
        c[e2 + 3][25] = 60;
        c[e2][repeat] = (byte) (0x80 | 13);              // the repeat row restarts it
        c[e2 + 1][repeat] = (byte) (0x80 | 3);
        c[e2 + 2][repeat] = (byte) (start | 6);
        c[e2 + 3][repeat] = 80;
        // effect 3, Timer C: the source that repeats, on R9, together with
        // Timer D
        c[e3][repeat] = (byte) (0x80 | 9);
        c[e3 + 1][repeat] = (byte) (0x80 | 4);
        c[e3 + 2][repeat] = (byte) (start | 3);
        c[e3 + 3][repeat] = (byte) 150;
        c[e3 + 3][50] = (byte) 120;                      // only the count
        c[e3 + 1][100] = (byte) 0x80;                    // a stop, R9 set
        c[9][100] = (byte) (0x80 | 12);
        c[e3 + 1][105] = (byte) 0x80;                    // a stop without a running source
        byte[] sid = {12, (byte) 0x80};
        byte[] drum = new byte[40];
        for (int i = 0; i < 39; i++) {
            drum[i] = (byte) (8 + (i % 3 == 0 ? 7 : -8) * ((39 - i) / 13));
        }
        drum[39] = (byte) (0x80 | 5);
        byte[] buzzer = {(byte) (0x80 | 0x0A)};
        byte[] looping = {3, 6, 9, 12, (byte) (0x80 | 15)};
        byte[] fifth = {10, 5, (byte) (0x80 | 1)};
        Sources sources = new Sources(List.of(
                Sources.Source.of(Effects.SID, 12, sid, 0),
                Sources.Source.of(Effects.DRUM, 0, drum, drum.length),
                Sources.Source.of(Effects.BUZZER, 0x0A, buzzer, 0),
                Sources.Source.of(Effects.SID, 15, looping, 2),
                Sources.Source.of(Effects.SID, 10, fifth, 1)));
        Columns columns = new Columns(c, repeat, 0b1111);
        return Tune.write(columns, sources, 60, YmToYmxr.UNIT, RING, new Report());
    }

    /**
     * A tune with each of the four kinds of targets that write several
     * registers (SPEC.md 2.1): a voice on Timer A, a noise on Timer D, a
     * buzzer on Timer B and a tone on Timer C. The marker is in a different
     * column for each kind: in the coarse byte of a voice and a tone, in the
     * noise period of a noise, and in the envelope shape of a buzzer. A
     * reader that only looks at column 0 therefore reports wrong rows for
     * three of the four.
     *
     * <p>There are sources that repeat to row 0, that repeat to a later row,
     * and that play once and stop their timer at the marker. One start has a
     * source with the same number of rows on the same target as the running
     * one, and leaves the place where it is (rule 3(a)).
     */
    static Tune.Written voices() {
        int frames = 96;
        int repeat = 32;
        byte[][] c = new byte[Columns.C][frames];
        // The registers without an effect: the mixer with all three voices
        // and with noise on voice C, the period of voice B, and the fine byte
        // of voice C. The effects write R0, R1 and R8 on Timer A, R6 and R10
        // on Timer D, R11 to R13 on Timer B, and R2 and R3 on Timer C. Every
        // row leaves those columns unset (rule 1).
        for (int f : new int[] {0, repeat}) {
            c[4][f] = (byte) 0x60;
            c[5][f] = (byte) (0x80 | 1);
            c[7][f] = (byte) (0x80 | 0x20);
            c[9][f] = (byte) (0x80 | 10);
        }
        int start = 0x80 | Columns.TIMER_RESET | Columns.PLACE_RESET;
        int e0 = Columns.EFFECT;
        int e1 = Columns.EFFECT + 4;
        int e2 = Columns.EFFECT + 8;
        int e3 = Columns.EFFECT + 12;
        // effect 0, Timer A: setVoiceA with three registers, and the marker
        // in the coarse byte; it starts again in the repeat row on the same
        // target
        c[e0][0] = (byte) (0x80 | 17);
        c[e0 + 1][0] = (byte) (0x80 | 1);
        c[e0 + 2][0] = (byte) (start | 5);
        c[e0 + 3][0] = 100;
        c[e0 + 1][repeat] = (byte) (0x80 | 1);
        c[e0 + 2][repeat] = (byte) (start | 5);
        c[e0 + 3][repeat] = 100;
        c[e0 + 3][40] = 80;                              // only the count
        // effect 1, Timer D: setNoiseC with two registers, and the marker in
        // the noise period, which the handler writes last
        c[e1][1] = (byte) (0x80 | 24);
        c[e1 + 1][1] = (byte) (0x80 | 2);
        c[e1 + 2][1] = (byte) (start | 6);
        c[e1 + 3][1] = (byte) 200;
        c[e1 + 1][repeat] = (byte) (0x80 | 2);
        c[e1 + 2][repeat] = (byte) (start | 6);
        c[e1 + 3][repeat] = (byte) 200;
        // effect 2, Timer B: setBuzzer with three registers, and the marker
        // in the envelope shape; the source plays once, so a tick stops the
        // timer at its last row, and rule 1 does not apply to R13 (1(c))
        c[e2][2] = (byte) (0x80 | 21);
        c[e2 + 1][2] = (byte) (0x80 | 3);
        c[e2 + 2][2] = (byte) (start | 7);
        c[e2 + 3][2] = (byte) 250;
        c[13][20] = (byte) (0x80 | 8);                   // R13 set while it runs
        c[e2 + 1][repeat] = (byte) (0x80 | 3);
        c[e2 + 2][repeat] = (byte) (start | 7);
        c[e2 + 3][repeat] = (byte) 250;
        c[e2 + 1][70] = (byte) 0x80;                     // a stop, R11 to R13 set
        c[11][70] = 0;
        c[12][70] = 0;
        c[13][70] = (byte) 0x80;
        // effect 3, Timer C: setToneB with two registers, and the marker in
        // the coarse byte; the second start has the same number of rows on
        // the same target and does not set bit 5, so the source continues at
        // its place (rule 3(a))
        c[e3][4] = (byte) (0x80 | 15);
        c[e3 + 1][4] = (byte) (0x80 | 4);
        c[e3 + 2][4] = (byte) (start | 4);
        c[e3 + 3][4] = (byte) 150;
        c[e3 + 1][48] = (byte) (0x80 | 5);               // the place kept
        c[e3 + 2][48] = (byte) (0x80 | 4);
        c[e3 + 1][repeat] = (byte) (0x80 | 4);
        c[e3 + 2][repeat] = (byte) (start | 4);
        c[e3 + 3][repeat] = (byte) 150;
        // A source of C columns. Column i has the values for register i of
        // its target, and the marker is in bit 7 of the column that the
        // target defines (SPEC.md 2.1, 3.2.1).
        byte[][] voice = {{0, (byte) 0x80, 0, (byte) 0x40, 0, (byte) 0xC0},
                          {1, 1, 2, 2, 3, (byte) (0x80 | 3)},
                          {15, 13, 11, 9, 7, 5}};
        byte[][] noise = {{4, 9, 14, 19, (byte) (0x80 | 24)},
                          {15, 12, 10, 8, 6}};
        byte[][] buzzer = {{0, 0x40, (byte) 0x80, (byte) 0xC0},
                           {1, 1, 2, 2},
                           {8, 10, 12, (byte) (0x80 | 14)}};
        byte[][] tone = {{(byte) 0x30, (byte) 0x60, (byte) 0x90, (byte) 0xC0},
                         {1, 1, 2, (byte) (0x80 | 2)}};
        byte[][] fifth = {{(byte) 0x20, (byte) 0x50, (byte) 0x80, (byte) 0xB0},
                          {2, 2, 3, (byte) (0x80 | 3)}};
        Sources sources = new Sources(List.of(
                new Sources.Source(Effects.SID, 0, voice, 0),
                new Sources.Source(Effects.SID, 0, noise, 2),
                new Sources.Source(Effects.BUZZER, 0, buzzer, 4),
                new Sources.Source(Effects.SID, 0, tone, 0),
                new Sources.Source(Effects.SID, 0, fifth, 0)));
        Columns columns = new Columns(c, repeat, 0b1111);
        return Tune.write(columns, sources, 50, YmToYmxr.UNIT, RING, new Report());
    }

    /**
     * `setEnvelope` (SPEC.md 2.1.4). The marker is in the column of the high
     * byte of the envelope period, which can therefore be 0 to 127. The
     * column of the low byte has whole bytes. This is the only target with a
     * marker on a register of eight bits. A reader that does not remove the
     * marker reports a period in the last row that is 32,768 too high.
     *
     * <p>There is a source of two columns that repeats to a row above 0, and
     * one that plays once and stops its timer at the marker. One start
     * changes the source on a running timer. Column 13 sets the envelope
     * shape while the period changes in the ticks. After the last tick, a row
     * sets the shape with a period of 0, and bits 6 and 5 of column 13 mark
     * the two zeros (SPEC.md 1.7). Voice A has the envelope as its volume, so
     * these writes are heard.
     */
    static Tune.Written envelope() {
        int frames = 64;
        byte[][] c = new byte[Columns.C][frames];
        // The registers without an effect: the mixer with only the tone of
        // voice A, its period, and its volume on the envelope. The effect
        // writes R11 and R12, so every row leaves those columns unset (rule
        // 1).
        c[7][0] = (byte) (0x80 | 0x3E);
        c[0][0] = 0x60;
        c[1][0] = (byte) (0x80 | 1);
        c[8][0] = (byte) (0x80 | 0x10);
        c[13][0] = (byte) (0x80 | 10);
        c[13][20] = (byte) (0x80 | 14);                  // the shape while it runs
        int start = 0x80 | Columns.TIMER_RESET | Columns.PLACE_RESET;
        int e0 = Columns.EFFECT;
        // effect 0, Timer A: setEnvelope, with a source for the period that
        // repeats to row 2; at row 40 another source starts on the running
        // timer, which plays once and stops the timer at its marker
        c[e0][0] = (byte) (0x80 | 20);
        c[e0 + 1][0] = (byte) (0x80 | 1);
        c[e0 + 2][0] = (byte) (start | 5);
        c[e0 + 3][0] = 100;
        c[e0 + 1][40] = (byte) (0x80 | 2);
        c[e0 + 2][40] = (byte) (start | 7);
        c[e0 + 3][40] = (byte) 200;
        // The four ticks of that source end in row 43. Row 52 can therefore
        // set R11 and R12, both to 0, together with the shape.
        c[11][52] = 0;
        c[12][52] = 0;
        c[13][52] = (byte) (0x80 | 0x40 | 0x20 | 12);
        // A source of two columns: the low byte of the period, and the high
        // byte with the marker in bit 7 (SPEC.md 2.1.3). In one row of the
        // second source the high byte is 127, the highest value beside the
        // marker.
        byte[][] sweep = {{0, (byte) 0x80, 0x40, (byte) 0xC0, 0x20, (byte) 0xA0},
                          {1, 1, 2, 2, 3, (byte) (0x80 | 3)}};
        byte[][] fall = {{(byte) 0xFF, (byte) 0xAA, 0x55, 0},
                         {0x7F, 0x50, 0x28, (byte) (0x80 | 0x14)}};
        Sources sources = new Sources(List.of(
                new Sources.Source(Effects.BUZZER, 0, sweep, 2),
                new Sources.Source(Effects.BUZZER, 0, fall, fall[0].length)));
        Columns columns = new Columns(c, 0, 0b0001);
        return Tune.write(columns, sources, 50, YmToYmxr.UNIT, RING, new Report());
    }

    /**
     * Deferred starts, bit 3 of the control column (SPEC.md 1.9, 4.8). On
     * Timer A there are:
     *
     * <ul>
     * <li>a loop of four rows
     * <li>a falling source that waits for the last row of the loop
     * <li>a source of three rows without bit 5, which continues at the place
     *     modulo its number of rows
     * <li>a deferred start that a stop drops before the switch
     * <li>a deferred start on the stopped timer, which starts in its frame
     * </ul>
     *
     * <p>Timer C shares its control register with Timer D. It has a loop, and
     * then a deferred start with both resets.
     */
    static Tune.Written deferred() {
        int frames = 48;
        byte[][] c = new byte[Columns.C][frames];
        // the mixer with only the tones of voices A and B, and their periods;
        // the two effects write R8 and R9, so every row leaves those columns
        // unset
        c[7][0] = (byte) (0x80 | 0x3C);
        c[0][0] = 0x60;
        c[1][0] = (byte) (0x80 | 1);
        c[2][0] = 0x40;
        c[3][0] = (byte) (0x80 | 1);
        int start = 0x80 | Columns.TIMER_RESET | Columns.PLACE_RESET;
        int defer = 0x80 | Columns.DEFERRED;
        int e0 = Columns.EFFECT;
        int e3 = Columns.EFFECT + 12;
        c[e0][0] = (byte) (0x80 | 8);                    // setR8 on Timer A
        c[e0 + 1][0] = (byte) (0x80 | 1);
        c[e0 + 2][0] = (byte) (start | 7);
        c[e0 + 3][0] = (byte) 200;
        c[e0 + 1][3] = (byte) (0x80 | 2);                // the fall, after the loop
        c[e0 + 2][3] = (byte) (defer | Columns.PLACE_RESET | 4);
        c[e0 + 3][3] = 100;
        c[e0 + 1][4] = (byte) (0x80 | 3);                // three rows, the place kept
        c[e0 + 2][4] = (byte) (defer | 7);
        c[e0 + 3][4] = (byte) 200;
        c[e0 + 1][20] = (byte) (0x80 | 1);               // dropped by the stop
        c[e0 + 2][20] = (byte) (defer | Columns.PLACE_RESET | 7);
        c[e0 + 3][20] = (byte) 200;
        c[e0 + 1][21] = (byte) 0x80;
        c[e0 + 1][30] = (byte) (0x80 | 2);               // on the stopped timer
        c[e0 + 2][30] = (byte) (defer | Columns.TIMER_RESET | Columns.PLACE_RESET | 4);
        c[e0 + 3][30] = 100;
        c[e3][0] = (byte) (0x80 | 9);                    // setR9 on Timer C
        c[e3 + 1][0] = (byte) (0x80 | 1);
        c[e3 + 2][0] = (byte) (start | 7);
        c[e3 + 3][0] = (byte) 180;
        c[e3 + 1][6] = (byte) (0x80 | 3);
        c[e3 + 2][6] = (byte) (defer | Columns.TIMER_RESET | Columns.PLACE_RESET | 7);
        c[e3 + 3][6] = (byte) 120;
        byte[][] loop = {{15, 12, 9, (byte) (0x80 | 6)}};
        byte[][] fall = new byte[1][16];
        for (int r = 0; r < 16; r++) {
            fall[0][r] = (byte) (15 - r);
        }
        fall[0][15] |= (byte) 0x80;
        byte[][] three = {{10, 5, (byte) (0x80 | 1)}};
        Sources sources = new Sources(List.of(
                new Sources.Source(Effects.SID, 0, loop, 0),
                new Sources.Source(Effects.DRUM, 0, fall, fall[0].length),
                new Sources.Source(Effects.SID, 0, three, 0)));
        Columns columns = new Columns(c, 0, Columns.DEFERS | 0b1001);
        return Tune.write(columns, sources, 50, YmToYmxr.UNIT, RING, new Report());
    }

    /**
     * Sixteen volume tables. Transformation n is V(16 - n), with entry k =
     * floor(k * (16 - n) / 15), so table 1 is V15 and table 16 is V0 (YMXS,
     * SPEC.md 3.6.5).
     */
    static List<byte[]> fade() {
        List<byte[]> fade = new java.util.ArrayList<>();
        for (int n = 1; n <= 16; n++) {
            byte[] entries = new byte[16];
            for (int k = 0; k < 16; k++) {
                entries[k] = (byte) (k * (16 - n) / 15);
            }
            fade.add(entries);
        }
        return fade;
    }

    /**
     * A tune of version 10 with mappings (SPEC.md 1.10, 3.4), in which every
     * key is below 16. Timer A fades through the volume tables, starts
     * another source with the last mapping, and returns to the identity.
     * Timer C has a remap before its first start, a deferred start followed
     * by a remap, a later start with the kept mapping, and a remap together
     * with a retune.
     */
    static Tune.Written mapped() {
        return mapped(new Report());
    }

    /** The same, with a report of the packing. */
    static Tune.Written mapped(Report report) {
        int frames = 48;
        byte[][] c = new byte[Columns.MAPPED][frames];
        // the mixer with only the tones of voices A and B, and their periods;
        // the two effects write R8 and R9, so every row leaves those columns
        // unset
        c[7][0] = (byte) (0x80 | 0x3C);
        c[0][0] = 0x60;
        c[1][0] = (byte) (0x80 | 1);
        c[2][0] = 0x40;
        c[3][0] = (byte) (0x80 | 1);
        int start = 0x80 | Columns.TIMER_RESET | Columns.PLACE_RESET;
        int defer = 0x80 | Columns.DEFERRED;
        int e0 = Columns.EFFECT;
        int e3 = Columns.EFFECT + 12;
        int m0 = Columns.MAPPING;
        int m3 = Columns.MAPPING + 3;
        c[e0][0] = (byte) (0x80 | 8);                    // setR8 on Timer A
        c[e0 + 1][0] = (byte) (0x80 | 1);
        c[e0 + 2][0] = (byte) (start | 7);
        c[e0 + 3][0] = (byte) 200;
        c[m0][0] = (byte) (0x80 | 1);                    // through V15
        for (int r = 1; r < 16; r++) {
            c[m0][r] = (byte) (0x80 | (r + 1));          // a remap in each row, to V0
        }
        c[e0 + 1][20] = (byte) (0x80 | 2);               // the mapping kept, V0
        c[e0 + 2][20] = (byte) (start | 4);
        c[e0 + 3][20] = 100;
        c[m0][36] = (byte) 0x80;                         // back to the identity
        c[m3][0] = (byte) (0x80 | 3);                    // a remap on the stopped timer
        c[e3][2] = (byte) (0x80 | 9);                    // setR9 on Timer C, through 3
        c[e3 + 1][2] = (byte) (0x80 | 1);
        c[e3 + 2][2] = (byte) (start | 7);
        c[e3 + 3][2] = (byte) 180;
        c[e3 + 1][6] = (byte) (0x80 | 3);                // deferred, through 1
        c[e3 + 2][6] = (byte) (defer | Columns.PLACE_RESET | 7);
        c[e3 + 3][6] = (byte) 120;
        c[m3][6] = (byte) (0x80 | 1);
        c[m3][7] = (byte) (0x80 | 2);                    // a remap before it starts
        c[e3 + 1][12] = (byte) (0x80 | 1);               // the mapping kept, 2
        c[e3 + 2][12] = (byte) (start | 7);
        c[e3 + 3][12] = (byte) 180;
        c[m3][24] = (byte) (0x80 | 4);                   // a remap and a retune
        c[e3 + 2][24] = (byte) (0x80 | 5);
        c[e3 + 3][24] = 90;
        byte[][] loop = {{15, 12, 9, (byte) (0x80 | 6)}};
        byte[][] fall = new byte[1][16];
        for (int r = 0; r < 16; r++) {
            fall[0][r] = (byte) (15 - r);
        }
        fall[0][15] |= (byte) 0x80;
        byte[][] three = {{10, 5, (byte) (0x80 | 1)}};
        Sources sources = new Sources(List.of(
                new Sources.Source(Effects.SID, 0, loop, 0),
                new Sources.Source(Effects.DRUM, 0, fall, fall[0].length),
                new Sources.Source(Effects.SID, 0, three, 0)));
        Columns columns = new Columns(c, 0, Columns.MAPS | Columns.DEFERS | 0b1001, fade());
        return Tune.write(columns, sources, 50, YmToYmxr.UNIT, RING, report);
    }

    /**
     * A tune with each of the six targets whose register uses all bits of its
     * byte (SPEC.md 2.1.2), and which therefore run a counted source: `setR0`
     * and `setR4` on Timer A, `setR7` on Timer D, `setR11` on Timer B, and
     * `setR12` and `setR2` on Timer C. Each of the six sources has rows with
     * bit 7 set, which would be the end of a source with a marker (3.2.1).
     * Bit 31 of their index entries is 1, and bits 30 to 0 are the offset
     * (3.1.1).
     *
     * <p>The same file also has a square on R8 with a marker, so a player
     * must use the index entry to know how a source ends, and not the
     * version. There is a counted source of one row, one that plays once and
     * stops its timer after its last row, and one that repeats to a row above
     * 0. A target is set while an effect runs, and used by the next start.
     * One row sets R12 and stops the effect that writes it (rule 1(a)).
     */
    static Tune.Written counted() {
        int frames = 64;
        int repeat = 48;
        byte[][] c = new byte[Columns.C][frames];
        // The registers that no effect writes at row 0: the mixer, on which
        // effect 1 runs from row 2, the three volumes, of which effect 1 uses
        // R8 from row 20, the three coarse bytes beside the fine bytes in the
        // counted sources, and the envelope shape.
        c[7][0] = (byte) (0x80 | 0x38);
        c[8][0] = (byte) (0x80 | 12);
        c[9][0] = (byte) (0x80 | 12);
        c[10][0] = (byte) (0x80 | 12);
        c[1][0] = (byte) (0x80 | 1);
        c[3][0] = (byte) (0x80 | 2);
        c[5][0] = (byte) (0x80 | 3);
        c[13][0] = (byte) (0x80 | 10);
        c[13][52] = (byte) (0x80 | 14);                  // R13 while R11 ticks (1(c))
        c[12][54] = (byte) (0x80 | 0x10);                // R12 once its effect left it
        int start = 0x80 | Columns.TIMER_RESET | Columns.PLACE_RESET;
        int e0 = Columns.EFFECT;
        int e1 = Columns.EFFECT + 4;
        int e2 = Columns.EFFECT + 8;
        int e3 = Columns.EFFECT + 12;
        // effect 0, Timer A: setR0, with a source for the fine byte of tone A
        // that repeats to its row 2; row 40 sets the target setR4, which the
        // start two rows later uses on the running timer
        c[e0][0] = (byte) (0x80 | 0);
        c[e0 + 1][0] = (byte) (0x80 | 1);
        c[e0 + 2][0] = (byte) (start | 5);
        c[e0 + 3][0] = 100;
        c[e0 + 3][24] = 80;                              // only the count
        c[e0][40] = (byte) (0x80 | 4);                   // the target, for the next start
        c[e0 + 1][42] = (byte) (0x80 | 4);
        c[e0 + 2][42] = (byte) (0x80 | Columns.PLACE_RESET | 5);
        // effect 1, Timer D: setR7, the mixer, with a source of three rows
        // that plays once, so the tick that reads row 2 stops the timer; at
        // row 20 the target setR8 with a square that has a marker; at row 56
        // a counted source of one row on setR7, which stops the timer again
        c[e1][2] = (byte) (0x80 | 7);
        c[e1 + 1][2] = (byte) (0x80 | 2);
        c[e1 + 2][2] = (byte) (start | 6);
        c[e1 + 3][2] = (byte) 200;
        c[e1][20] = (byte) (0x80 | 8);
        c[e1 + 1][20] = (byte) (0x80 | 5);
        c[e1 + 2][20] = (byte) (start | 6);
        c[e1 + 3][20] = (byte) 180;
        c[e1][56] = (byte) (0x80 | 7);
        c[e1 + 1][56] = (byte) (0x80 | 8);
        c[e1 + 2][56] = (byte) (start | 7);
        c[e1 + 3][56] = (byte) 220;
        // effect 2, Timer B: setR11, the low byte of the envelope period,
        // which repeats to its row 1, with the shape in R13
        c[e2][4] = (byte) (0x80 | 11);
        c[e2 + 1][4] = (byte) (0x80 | 3);
        c[e2 + 2][4] = (byte) (start | 7);
        c[e2 + 3][4] = (byte) 250;
        // effect 3, Timer C: setR12, the high byte of the envelope period,
        // until row 30 stops it and sets R12 (1(a)); then setR2, the fine
        // byte of tone B, from row 32
        c[e3][6] = (byte) (0x80 | 12);
        c[e3 + 1][6] = (byte) (0x80 | 6);
        c[e3 + 2][6] = (byte) (start | 4);
        c[e3 + 3][6] = (byte) 150;
        c[e3 + 1][30] = (byte) 0x80;                     // the stop, R12 set
        c[12][30] = (byte) (0x80 | 0x30);
        c[e3][32] = (byte) (0x80 | 2);
        c[e3 + 1][32] = (byte) (0x80 | 7);
        c[e3 + 2][32] = (byte) (start | 3);
        c[e3 + 3][32] = (byte) 120;
        // The repeat row starts every effect on its target. The first start
        // in or after that row must therefore set the target column (rule
        // 2(c)).
        c[e0][repeat] = (byte) (0x80 | 0);
        c[e0 + 1][repeat] = (byte) (0x80 | 1);
        c[e0 + 2][repeat] = (byte) (start | 5);
        c[e0 + 3][repeat] = 100;
        c[e1][repeat] = (byte) (0x80 | 8);
        c[e1 + 1][repeat] = (byte) (0x80 | 5);
        c[e1 + 2][repeat] = (byte) (start | 6);
        c[e1 + 3][repeat] = (byte) 180;
        c[e2][repeat] = (byte) (0x80 | 11);
        c[e2 + 1][repeat] = (byte) (0x80 | 3);
        c[e2 + 2][repeat] = (byte) (start | 7);
        c[e2 + 3][repeat] = (byte) 250;
        c[e3][repeat] = (byte) (0x80 | 2);
        c[e3 + 1][repeat] = (byte) (0x80 | 7);
        c[e3 + 2][repeat] = (byte) (start | 3);
        c[e3 + 3][repeat] = (byte) 120;
        // Every row of a counted source is a whole byte, and bit 7 is part of
        // the value (SPEC.md 3.1.6). The rows for the mixer have bits 7 and 6
        // set, which are the directions of the two ports (1.4.2).
        byte[] tone = {0x40, (byte) 0x80, (byte) 0xC0, (byte) 0xFF, 0x20, (byte) 0x90};
        byte[] mixer = {(byte) 0xF8, (byte) 0xC7, (byte) 0xFE};
        byte[] fine = {0, 0x33, (byte) 0x80, (byte) 0xCC, (byte) 0xFF, 0x11};
        byte[] toneC = {(byte) 0x81, 0x42, (byte) 0xA5, (byte) 0xFF};
        byte[] square = {12, (byte) 0x80};
        byte[] coarse = {0, 1, (byte) 0x80, (byte) 0xC0};
        byte[] toneB = {(byte) 0x88, 0x44};
        byte[] one = {(byte) 0xFC};
        Sources sources = new Sources(List.of(
                source(tone, 2),
                source(mixer, mixer.length),
                source(fine, 1),
                source(toneC, 0),
                Sources.Source.of(Effects.SID, 12, square, 0),
                source(coarse, 0),
                source(toneB, 0),
                source(one, one.length)));
        Columns columns = new Columns(c, repeat, 0b1111);
        return Tune.write(columns, sources, 50, YmToYmxr.UNIT, RING, new Report());
    }

    /** A counted source of one column: its rows and its repeat row, which is
     *  R if it plays once (SPEC.md 3.1.6). */
    private static Sources.Source source(byte[] rows, int repeat) {
        return new Sources.Source(Effects.SID, 0, new byte[][] {rows}, repeat, true);
    }

    /**
     * `setEnvelope` with a counted source (SPEC.md 2.1.3). Both registers use
     * all bits of their byte, so the rows are whole bytes, and a tick counts
     * them. The high byte can be up to 255, for an envelope period of 65,535
     * and a cycle of 8.39 seconds. A source with a marker cannot have this
     * value, because bit 7 is its marker.
     *
     * <p>There is a counted source of two columns that repeats to a row above
     * 0, and one that plays once and stops its timer after its last row. One
     * start changes the source on a running timer. Column 13 sets the
     * envelope shape while the period changes in the ticks.
     */
    static Tune.Written envelopeCounted() {
        int frames = 64;
        byte[][] c = new byte[Columns.C][frames];
        // The registers without an effect: the mixer with only the tone of
        // voice A, its period, and its volume on the envelope. The effect
        // writes R11 and R12, so every row leaves those columns unset (rule
        // 1).
        c[7][0] = (byte) (0x80 | 0x3E);
        c[0][0] = 0x60;
        c[1][0] = (byte) (0x80 | 1);
        c[8][0] = (byte) (0x80 | 0x10);
        c[13][0] = (byte) (0x80 | 10);
        c[13][20] = (byte) (0x80 | 14);                  // the shape while it runs
        int start = 0x80 | Columns.TIMER_RESET | Columns.PLACE_RESET;
        int e0 = Columns.EFFECT;
        // effect 0, Timer A: setEnvelope, with a source for the period that
        // repeats to row 2; at row 40 another source starts on the running
        // timer, which plays once and stops the timer after its last row
        c[e0][0] = (byte) (0x80 | 20);
        c[e0 + 1][0] = (byte) (0x80 | 1);
        c[e0 + 2][0] = (byte) (start | 5);
        c[e0 + 3][0] = 100;
        c[e0 + 1][40] = (byte) (0x80 | 2);
        c[e0 + 2][40] = (byte) (start | 7);
        c[e0 + 3][40] = (byte) 200;
        // A counted source of two columns: the low and the high byte of the
        // period, both whole bytes (SPEC.md 3.1.6). In both sources the high
        // byte is above 127 in some rows, which a source with a marker cannot
        // have.
        byte[][] sweep = {{0, (byte) 0x80, 0x40, (byte) 0xC0, 0x20, (byte) 0xA0},
                          {1, 60, (byte) 130, (byte) 200, (byte) 255, (byte) 180}};
        byte[][] fall = {{(byte) 0xFF, (byte) 0xAA, 0x55, (byte) 0xEB},
                         {(byte) 255, (byte) 200, (byte) 140, 20}};
        Sources sources = new Sources(List.of(
                new Sources.Source(Effects.BUZZER, 0, sweep, 2, true),
                new Sources.Source(Effects.BUZZER, 0, fall, fall[0].length, true)));
        Columns columns = new Columns(c, 0, 0b0001);
        return Tune.write(columns, sources, 50, YmToYmxr.UNIT, RING, new Report());
    }

    /**
     * A tune with pitch sources, as columns (SPEC.md 1.14, 3.7). It has twelve
     * rows and repeats to row 4, in which every effect starts again.
     *
     * <ul>
     * <li>Effect 0, Timer A: sources 1 and 2 on the tone of voice A. Row 1 has
     *     another note in which each high byte stays the same, and row 3
     *     starts source 2 without a reset, after the eight rows of source 1.
     * <li>Effect 1, Timer D: source 3 on the period and the shape of the
     *     envelope. Row 5 only resets its place, and row 9 also has another
     *     note and detune.
     * <li>Effect 2, Timer B: source 1 on the tone of voice C. Row 2 has another
     *     detune. Row 6 stops the timer, and row 8 starts the source again
     *     without a reset of the place.
     * </ul>
     *
     * <p>{@code go/internal/built} has the same tune.
     */
    static Columns pitched() {
        int frames = 12;
        int repeat = 4;
        byte[][] c = new byte[Columns.C + Pitch.COLUMNS][frames];
        // the registers without an effect: the mixer with three tones, the tone
        // period of voice B, and the volumes, of which voice B has the envelope
        c[7][0] = (byte) (0x80 | 0x38);
        c[2][0] = 0x40;
        c[3][0] = (byte) (0x80 | 2);
        c[8][0] = (byte) (0x80 | 12);
        c[9][0] = (byte) (0x80 | 16);
        c[10][0] = (byte) (0x80 | 11);
        int e0 = Columns.EFFECT;
        int e1 = Columns.EFFECT + 4;
        int e2 = Columns.EFFECT + 8;
        int start = 0x80 | Columns.TIMER_RESET | Columns.PLACE_RESET;
        for (int row : new int[] {0, repeat}) {
            c[e0][row] = (byte) (0x80 | 31);             // pitchToneA on Timer A
            c[e0 + 1][row] = (byte) (0x80 | 1);
            c[e0 + 2][row] = (byte) (start | 5);
            c[e0 + 3][row] = 100;
            c[e1][row] = (byte) (0x80 | 34);             // pitchBuzzer on Timer D
            c[e1 + 1][row] = (byte) (0x80 | 3);
            c[e1 + 2][row] = (byte) (start | 7);
            c[e1 + 3][row] = 60;
            c[e2][row] = (byte) (0x80 | 33);             // pitchToneC on Timer B
            c[e2 + 1][row] = (byte) (0x80 | 1);
            c[e2 + 2][row] = (byte) (start | 6);
            c[e2 + 3][row] = 90;
        }
        note(c, 0, 0, 0, 44, true);
        note(c, 0, 1, 0, 100, true);
        note(c, 0, 2, 1, 340, true);
        note(c, 1, 0, 0, 40, false);                     // each high byte is 3, as before
        note(c, 2, 0, 0, 100, true);
        note(c, 2, 1, 0, 140, true);
        note(c, 2, 2, 0, 340, false);                    // another detune, each high byte is 1
        c[e0 + 1][3] = (byte) (0x80 | 2);                // source 2 at the place of source 1
        note(c, 3, 0, 0, 240, true);
        note(c, repeat, 0, 1, 160, true);
        note(c, repeat, 1, 1, 100, true);
        note(c, repeat, 2, 0, 300, true);
        c[e1 + 2][5] = (byte) (0x80 | Columns.PLACE_RESET | 7);   // only a reset of the place
        c[e2 + 1][6] = (byte) 0x80;                      // a stop
        note(c, 7, 0, 0, 250, true);
        c[e2 + 1][8] = (byte) (0x80 | 1);                // the same source at the same place
        c[e2 + 2][8] = (byte) (0x80 | Columns.TIMER_RESET | 6);
        c[e2 + 3][8] = 90;
        note(c, 8, 2, 1, 400, true);
        c[e1 + 2][9] = (byte) (0x80 | Columns.PLACE_RESET | 7);
        note(c, 9, 1, 0, 140, true);
        note(c, 10, 0, 0, 256, true);
        note(c, 11, 0, 0, 300, true);
        note(c, 11, 1, 0, 60, true);
        return new Columns(c, repeat, 0b0111, List.of(), List.of(), Claims.NONE, pitchBlock());
    }

    /** Sets the pitch columns of effect {@code i} in a row of
     *  {@link #pitched}: the number of the detune, the note, and the coarse
     *  bit. */
    private static void note(byte[][] c, int row, int i, int detune, int note, boolean coarse) {
        c[Columns.C + i][row] = (byte) detune;
        c[Columns.C + 4 + i][row] = (byte) (Pitch.SET | (coarse ? Pitch.COARSE : 0) | note >> 8);
        c[Columns.C + 8 + i][row] = (byte) note;
    }

    /** The pitch block of {@link #pitched}. Source 1 has two pairs. */
    static Pitch pitchBlock() {
        return new Pitch(List.of(new Pitch.Scale(1000 << 16, 425, 256),
                new Pitch.Scale(600 << 16, 181, 128)),
                List.of(new Pitch.Pair(0, 1, 31, 4, 0), new Pitch.Pair(2, 1, 33, 4, 0),
                        new Pitch.Pair(0, 2, 31, 2, 1), new Pitch.Pair(1, 3, 34, 3, 2)),
                List.of(List.of(0, 1), List.of(2), List.of(3, 4)),
                List.of(List.of(-12, -4, 4, 12), List.of(-24, -8, 8, 24), List.of(-6, 6),
                        List.of(-40, 0, 40), List.of(-20, 0, 20)));
    }

    /** The sources of {@link #pitched}: two for a tone, and one for the buzzer,
     *  which has the level in bits 6 to 4 and the shape in bits 3 to 0. */
    static Sources pitchSources() {
        return new Sources(List.of(
                Sources.Source.of(Effects.SID, 0,
                        new byte[] {0, 1, 2, 3, 3, 2, 1, (byte) 0x80}, 0),
                Sources.Source.of(Effects.SID, 0, new byte[] {0, 0, 1, (byte) 0x81}, 0),
                Sources.Source.of(Effects.BUZZER, 0,
                        new byte[] {0x08, 0x1A, 0x2C, (byte) 0x9E}, 0)));
    }

    /** {@link #pitched} with mapping and cut columns, and with effect 3 on
     *  Timer C. It starts source 4 on {@code setR10} through a transformation
     *  whose entry k is 15 - k. Row 2 changes the cut to rows 1 and 2 of the
     *  source, and row 4 starts it with all rows again. */
    static Columns pitchedCut() {
        Columns columns = pitched();
        int frames = columns.column[0].length;
        byte[][] c = new byte[Columns.PITCH + Pitch.COLUMNS][frames];
        for (int i = 0; i < columns.column.length; i++) {
            c[i < Columns.C ? i : i + Columns.PITCH - Columns.C] = columns.column[i];
        }
        c[10][0] = 0;                                    // the effect sets the volume of voice C
        int e3 = Columns.EFFECT + 12;
        for (int row : new int[] {0, columns.repeat}) {
            c[e3][row] = (byte) (0x80 | 10);
            c[e3 + 1][row] = (byte) (0x80 | 4);
            c[e3 + 2][row] = (byte) (0x80 | Columns.TIMER_RESET | Columns.PLACE_RESET | 5);
            c[e3 + 3][row] = (byte) 200;
            c[Columns.MAPPING + 3][row] = (byte) (0x80 | 1);
            c[Columns.CUT + 3][row] = (byte) 0x80;
        }
        c[Columns.CUT + 3][2] = (byte) (0x80 | 1);
        byte[] down = new byte[16];
        for (int k = 0; k < down.length; k++) {
            down[k] = (byte) (15 - k);
        }
        return new Columns(c, columns.repeat, 0b1111 | Columns.MAPS | Columns.CUTS,
                List.of(down), List.of(new org.ymxs.YMXS.Cut(1, 2)), Claims.NONE, columns.pitch);
    }

    /**
     * {@link #pitchedCut} with cuts and a deferred start on the pitch sources,
     * which needs version 18 (SPEC.md 3.3.5).
     *
     * <ul>
     * <li>Effect 0 starts source 1 with rows 2 to 5, and row 2 changes these to
     *     rows 4 to 7. Row 3 has the start of source 2 without a cut, and it
     *     waits for the last of those rows.
     * <li>Effect 1 plays rows 1 and 2 of source 3 from row 9 on. Row 4 starts
     *     this source with all rows again.
     * <li>Effect 2 has source 1 without a cut, so that pair has no flag.
     * </ul>
     */
    static Columns pitchedParts() {
        Columns columns = pitchedCut();
        byte[][] c = columns.column;
        int cut = Columns.CUT;
        c[cut][0] = (byte) 0x82;
        c[cut][2] = (byte) 0x83;
        c[cut][3] = (byte) 0x80;
        c[cut][columns.repeat] = (byte) 0x82;
        c[Columns.EFFECT + 2][3] = (byte) (0x80 | Columns.DEFERRED | 5);
        c[Columns.EFFECT + 3][3] = 100;
        c[cut + 1][columns.repeat] = (byte) 0x80;
        c[cut + 1][9] = (byte) 0x81;
        List<org.ymxs.YMXS.Cut> cuts = new java.util.ArrayList<>(columns.cuts);
        cuts.add(new org.ymxs.YMXS.Cut(2, 5));
        cuts.add(new org.ymxs.YMXS.Cut(4, 7));
        Pitch block = columns.pitch;
        List<Pitch.Pair> pairs = List.of(new Pitch.Pair(0, 1, 31, 4, 0, true, true, false),
                new Pitch.Pair(2, 1, 33, 4, 0),
                new Pitch.Pair(0, 2, 31, 2, 1, true, false, false),
                new Pitch.Pair(1, 3, 34, 3, 2, true, false, false));
        return new Columns(c, columns.repeat,
                columns.effects | Columns.DEFERS | Columns.PITCH_CUTS, columns.transformations,
                cuts, Claims.NONE, new Pitch(block.scales(), pairs, block.lists(),
                        block.detunes()));
    }

    /** The tune file for these columns, with the sources of {@link #pitched}
     *  and source 4 of {@link #pitchedCut}, and without padding. */
    static byte[] pitchFile(Columns columns) {
        return Tune.write(columns, pitchSources(columns), 50, 1, 256, Tune.packers(),
                new Report(), "pitch").file();
    }

    /** The tune {@code pitch} of the conformance kit: {@link #pitched}. */
    static Tune.Written pitch() {
        return kit(pitched());
    }

    /** The tune {@code pitch-cut} of the kit: {@link #pitchedCut}. */
    static Tune.Written pitchCut() {
        return kit(pitchedCut());
    }

    /** The tune {@code pitch-deferred} of the kit: {@link #pitchedParts}. */
    static Tune.Written pitchDeferred() {
        return kit(pitchedParts());
    }

    private static Tune.Written kit(Columns columns) {
        return Tune.write(columns, pitchSources(columns), 50, YmToYmxr.UNIT, RING, new Report());
    }

    /** The sources of {@link #pitched}, and source 4 of {@link #pitchedCut} if
     *  the tune has cuts. */
    static Sources pitchSources(Columns columns) {
        List<Sources.Source> sources = new java.util.ArrayList<>(pitchSources().all());
        if (Columns.cuts(columns.effects)) {
            sources.add(Sources.Source.of(Effects.SID, 0, new byte[] {15, 10, 5, (byte) 0x80},
                    0));
        }
        return new Sources(sources);
    }

    /** Three tones without noise, for the effects of both tunes. */
    private static byte[][] bed(int frames) {
        byte[][] v = new byte[16][frames];
        for (int f = 0; f < frames; f++) {
            v[0][f] = (byte) (0x40 + f % 90);
            v[1][f] = 1;
            v[2][f] = (byte) (0x30 + f % 40);
            v[3][f] = 2;
            v[4][f] = (byte) (0x20 + f % 30);
            v[5][f] = 3;
            v[6][f] = (byte) (f % 32);
            v[7][f] = (byte) 0x38;
            v[9][f] = 12;
            v[10][f] = 11;
            v[11][f] = (byte) (f * 3);
            v[12][f] = (byte) (f / 64);
            v[13][f] = (byte) GenYm.NO_ENVELOPE_CHANGE;
        }
        return v;
    }
}
