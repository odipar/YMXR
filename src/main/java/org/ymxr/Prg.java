package org.ymxr;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.ymxs.tool.Tool;

/**
 * A TOS program made from an SNDH file of {@link Sndh} (doc/BINARIES.md 4).
 * It has the PRG header, the stub with its descriptor filled in, the SNDH
 * file without the zero bytes at its end, the data, and an empty relocation
 * table, which is one long of 0. The BSS has these zero bytes.
 *
 * <p>This is the descriptor of the stub, with offsets from the first byte of
 * the stub. The fields from 10 on are written here:
 *
 * <pre>
 *   offset  bytes  what it is
 *   0       4      bra.w to the program
 *   4       4      YMXT
 *   8       2      the version of the descriptor, 8
 *   10      2      the number of subtunes, from the '##' tag
 *   12      2      flags, below
 *   14      2      the rate in rows a second
 *   16      4      the number of rows to play, or 0 to play until a key is
 *                 pressed
 *   20      4      the offset of the core in the SNDH file
 *   24      2      the prescaler of the frame timer, 1 to 7
 *   26      2      the count of the frame timer, 1 to 255, or 0 for 256
 *   28      2      the ticks a second of the frame timer
 *   30      4      with flag bit 3: the size of the ring
 *   34      4      with flag bit 3: the length of a frame of the frame
 *                 timer, in MFP cycles
 *   38      4      the zero bytes of the SNDH file that the BSS has
 * </pre>
 *
 * <p>After the SNDH file come the data of the program, in this order: with
 * flag bit 7 the clock of each subtune (BINARIES.md 4.15), with flag bit 3 a
 * word for each subtune, its G (BINARIES.md 4.11), and with flag bit 6 the
 * details of each subtune ({@link Details}).
 */
final class Prg {

    static final byte[] STUB_MAGIC = {'Y', 'M', 'X', 'T'};
    static final int STUB_MAGIC_AT = 4;
    static final int STUB_VERSION = 8;
    static final int STUB_VERSION_AT = 8;
    static final int STUB_SUBTUNES_AT = 10;
    static final int STUB_FLAGS_AT = 12;
    static final int STUB_RATE_AT = 14;
    static final int STUB_ROWS_AT = 16;
    static final int STUB_CORE_AT = 20;
    static final int STUB_PRESCALER_AT = 24;
    static final int STUB_COUNT_AT = 26;
    static final int STUB_TICKS_AT = 28;
    static final int STUB_RING_AT = 30;
    static final int STUB_LENGTH_AT = 34;
    static final int STUB_ZEROS_AT = 38;
    static final int STUB_DESCRIPTOR = 42;

    /** Flag bit 1: play only from the VBL. The tunes have 50 Hz. On a display
     *  other than colour at 50 Hz, the program prints which display it needs,
     *  and ends. The bit is set if the caller selects the VBL, if the clock
     *  tag is that of the VBL and Timer C is free, and if the set uses both
     *  Timers C and D. */
    static final int FLAG_VBL = 2;

    /** Flag bit 2: play from the VBL on a colour display at 50 Hz, and from
     *  the frame timer on any other. The tunes have 50 Hz, and the program
     *  looks at the display when it starts a subtune. The bit is set with
     *  {@code -pal}, or if the set uses Timer C, but not together with bit 1.
     */
    static final int FLAG_PAL = 4;

    /** Flag bit 4: the frame timer is Timer D and not Timer C, because the
     *  set uses Timer C. Timer D has the lowest priority of all timers of the
     *  MFP, so a row never interrupts a tick of an effect. A row on Timer A
     *  or B could interrupt one of Timer C, and play clears the in-service
     *  bit of that timer (BINARIES.md 4.3). With {@link #FLAG_CLOCKS}, each
     *  subtune has its bit. */
    static final int FLAG_TIMER_D = 16;

    /** Flag bit 7: the subtunes have different rates, and the data of the
     *  program begin with the clock of each of them, {@link #CLOCK_BYTES} for
     *  one (BINARIES.md 4.15). */
    static final int FLAG_CLOCKS = 128;

    /** The size of the clock of a subtune in the data of a program: words for
     *  the rate, for bit 4 of the flags, for the prescaler, the count and the
     *  ticks, and a long for the length of a frame. */
    static final int CLOCK_BYTES = 14;

    /** The clock from which a program plays a subtune: its rate, whether the
     *  frame timer is Timer D, and the setting of that timer. */
    record SubtuneClock(int rate, boolean timerD, Timer timer) {

        /** The letter of the frame timer. */
        String letter() {
            return String.valueOf(Prg.letter(timerD ? FLAG_TIMER_D : 0));
        }
    }

    /**
     * The clock of each subtune of the core at {@code core}. That is the
     * clock of a program with this subtune alone and {@code -tc}: the timer
     * setting for its rate, on Timer C, or on Timer D if an effect of the
     * subtune uses Timer C.
     *
     * @throws IllegalArgumentException if the effects of a subtune use both,
     *     or if its rate is 0
     */
    private static List<SubtuneClock> clocks(byte[] sndh, int core, int subtunes) {
        int table = core + Tune.getLong(sndh, core + Sndh.CORE_TABLE_AT);
        List<SubtuneClock> clocks = new ArrayList<>();
        for (int i = 0; i < subtunes; i++) {
            int tune = core + Tune.getLong(sndh, table + 2 + 4 * i);
            int rate = Tune.getWord(sndh, tune + Tune.FRAME_RATE_AT);
            if (rate == 0) {
                throw Sndh.noRate(i);
            }
            String flag = Sndh.flag(Sndh.claims(sndh[tune + Tune.EFFECTS_AT] & 0x0F));
            if (!free(flag)) {
                throw new IllegalArgumentException("subtune " + (i + 1) + " claims Timers C and"
                        + " D, and a set with different rates plays each subtune from one of"
                        + " these");
            }
            clocks.add(new SubtuneClock(rate, flag.indexOf('c') >= 0, timer(rate)));
        }
        return clocks;
    }

    /** Writes a clock as the data of a program have it
     *  ({@link #CLOCK_BYTES}). */
    private static void putClock(byte[] out, int at, SubtuneClock clock) {
        Tune.putWord(out, at, clock.rate());
        Tune.putWord(out, at + 2, clock.timerD() ? FLAG_TIMER_D : 0);
        Tune.putWord(out, at + 4, clock.timer().prescaler());
        Tune.putWord(out, at + 6, clock.timer().count() & 0xFF);
        Tune.putWord(out, at + 8, clock.timer().ticks());
        Tune.putLong(out, at + 10, length(clock.timer(), clock.rate()));
    }

    /** The clock of each subtune from the data of a program, or null if the
     *  program does not have {@link #FLAG_CLOCKS}. */
    static @Nullable List<SubtuneClock> clocks(byte[] prg) {
        if ((Tune.getWord(prg, HEADER + STUB_FLAGS_AT) & FLAG_CLOCKS) == 0) {
            return null;
        }
        List<SubtuneClock> clocks = new ArrayList<>();
        for (int i = 0; i < Tune.getWord(prg, HEADER + STUB_SUBTUNES_AT); i++) {
            int at = HEADER + Tune.getLong(prg, 2) + CLOCK_BYTES * i;
            clocks.add(new SubtuneClock(Tune.getWord(prg, at),
                    (Tune.getWord(prg, at + 2) & FLAG_TIMER_D) != 0,
                    new Timer(Tune.getWord(prg, at + 4),
                            (Tune.getWord(prg, at + 6) + 255 & 255) + 1,
                            Tune.getWord(prg, at + 8))));
        }
        return clocks;
    }

    /** The offset in a program of the G of its first subtune, for a program
     *  with {@link #FLAG_FILL}: the first word of the data, or with
     *  {@link #FLAG_CLOCKS} the first one after the clocks. */
    static int gsAt(byte[] prg) {
        int at = HEADER + Tune.getLong(prg, 2);
        return (Tune.getWord(prg, HEADER + STUB_FLAGS_AT) & FLAG_CLOCKS) == 0 ? at
                : at + CLOCK_BYTES * Tune.getWord(prg, HEADER + STUB_SUBTUNES_AT);
    }

    /** Flag bit 3, for a buffered core: while the program waits for a key, it
     *  calls advance to fill the ring (BINARIES.md 2.12, 4.11).
     *  {@link #STUB_RING_AT} has the size of the ring. */
    static final int FLAG_FILL = 8;

    /** Flag bit 5, for {@code -perf}: the program shows the load of the
     *  processor in the background colour. It is red during play, and then
     *  yellow for as many lines as the bar column of the row has (SPEC.md
     *  1.13). The HBL counts these lines. A subtune without that column does
     *  not have a yellow part. The bit is only used together with that for
     *  the VBL, and all subtunes must have 50 Hz. */
    static final int FLAG_BANDS = 32;

    /** Flag bit 6: the data end with the details of each subtune, which the
     *  program shows (BINARIES.md 4.13). */
    static final int FLAG_DETAILS = 64;

    /** For {@link #FLAG_BANDS} with a buffered core. After the ring there is
     *  a table with the bar value of each slot. A slot at offset n has the
     *  byte n >> {@code BAR_SHIFT}. Since a slot has at least 42 bytes, two
     *  slots never have the same byte. */
    static final int BAR_SHIFT = 5;

    /** The flag for the colours of {@link #FLAG_BANDS}. */
    static final String[] BANDS = {"-perf"};

    /** The flag for the ring: {@code -fill} for {@link #FILL_FRAMES} frames
     *  ahead, {@code -fillN} for a ring of N bytes, or {@code -fillNf} for N
     *  frames ahead. For the last the ring has N + 1 slots of the largest
     *  size that a subtune needs ({@link Sndh#largestSlot}). */
    static final String[] FILL = {"-fill"};

    /** The suffix of {@code -fillNf}, for a number of frames. */
    static final String FRAMES = "f";

    /** The number of frames ahead for {@code -fill} without a number, and for
     *  a buffered core without {@code -fill}. The rig tests with the same
     *  ring (#473, decision 5). */
    static final int FILL_FRAMES = 4;

    /** The largest ring that the core can use, since its indexes are words. */
    static final int MOST_RING = 32766;

    /** The offset of the size of the data in the PRG header. */
    static final int PRG_DATA_AT = 6;

    /** The time between two VBLs of a PAL display, as a report shows it. */
    static final String VBL_FRAME = "49,100.24 MFP cycles";

    /** A setting of the frame timer for a rate (BINARIES.md 4.10): the
     *  prescaler, 1 to 7, the count, 1 to 256, and the ticks a second, which
     *  is a multiple of the rate. The program adds the rate at each of these
     *  ticks, and a row is due when the sum reaches this number. */
    record Timer(int prescaler, int count, int ticks) {
    }

    /** The clock of the MFP, and the division of that clock for each
     *  prescaler (SPEC.md 1.9.2). */
    static final int MFP_CLOCK = 2457600;
    private static final int[] DIVISOR = {0, 4, 10, 16, 50, 64, 100, 200};

    /** The highest number of ticks a second for the frame timer, twice that
     *  of the clock of the operating system. */
    static final int MOST_TICKS = 400;

    /** The clock of the operating system, 2,457,600 / 64 / 192. It is used
     *  for a set with mixed rates if the MFP cannot make a common multiple of
     *  these. */
    static final Timer OS_CLOCK = new Timer(5, 192, 200);

    /**
     * The setting for a rate that is nearest to it. It tries the multiples of
     * the rate up to {@link #MOST_TICKS}, or only the rate itself if that is
     * higher. Of two settings that are equally near it uses the lower
     * multiple, then the lower prescaler, and then the lower count.
     *
     * <p>At 50 Hz the result is 150 ticks a second with a row at every third
     * tick, and at 60 Hz it is 240 with a row at every fourth. The MFP cannot
     * make a multiple of 88 Hz. There a row is two ticks of 64 times 218
     * cycles, which is 88.07 rows a second.
     */
    static Timer timer(int rate) {
        Timer best = OS_CLOCK;
        long off = Long.MAX_VALUE;
        for (int k = 1; k == 1 || k * rate <= MOST_TICKS; k++) {
            for (int nibble = 1; nibble <= 7; nibble++) {
                long per = (long) k * DIVISOR[nibble] * rate;
                for (long count = MFP_CLOCK / per; count <= MFP_CLOCK / per + 1; count++) {
                    long apart = Math.abs(count * per - MFP_CLOCK);
                    if (count >= 1 && count <= 256 && apart < off) {
                        best = new Timer(nibble, (int) count, k * rate);
                        off = apart;
                    }
                }
            }
        }
        return best;
    }

    /** Whether the MFP can make this number of ticks exactly. */
    static boolean exact(Timer timer) {
        return (long) DIVISOR[timer.prescaler()] * timer.count() * timer.ticks() == MFP_CLOCK;
    }

    /** Whether the set leaves Timer C or Timer D free for the rows.
     *  {@code flag} has the letters of the FLAG tag. */
    static boolean free(String flag) {
        return flag.indexOf('c') < 0 || flag.indexOf('d') < 0;
    }

    /** The length of a frame in MFP cycles, for this timer and rate. */
    static int length(Timer timer, int rate) {
        return DIVISOR[timer.prescaler()] * timer.count() * (timer.ticks() / rate);
    }

    /** The size of the PRG header, and its first word. */
    static final int HEADER = 28;
    static final int PRG_MAGIC = 0x601A;

    /** The offset of the size of the BSS in the PRG header. The BSS has the
     *  zero bytes at the end of the SNDH file ({@link #STUB_ZEROS_AT}), and
     *  then the ring, with two bytes more so that it can begin at an even
     *  address. */
    static final int PRG_BSS_AT = 10;

    /** The number of zero bytes at the end of an SNDH file that a program
     *  leaves out. Most of them are the workspace of the core (BINARIES.md
     *  2.6). The stub clears them as longs, so their number is a multiple of
     *  4, and 0 for a file of an odd length. */
    static int zeros(byte[] sndh) {
        int end = sndh.length;
        while (end > 0 && sndh[end - 1] == 0) {
            end--;
        }
        return sndh.length % 2 == 0 ? sndh.length - end & ~3 : 0;
    }

    /** The offset of the SNDH file in a program with this file. */
    static int sndhAt(byte[] prg, byte[] sndh) {
        return HEADER + Tune.getLong(prg, 2) + Tune.getLong(prg, HEADER + STUB_ZEROS_AT)
                - sndh.length;
    }

    /** The offset of the tags in an SNDH file, after the three entries. */
    private static final int TAGS_AT = 12;

    /** What the tags of a file contain: the number of subtunes, the clock and
     *  its rate, the letters of FLAG after the '~', the offset of HDNS, and
     *  the texts of COMM and CONV, for the details. */
    record Tags(int subtunes, String clock, int rate, String flag, int end, String composer,
                String converter) {

        /** The credits for the details of every subtune: the composer and the
         *  writer that the caller selects, or else those of the tags. The
         *  default text of the CONV tag is not a writer, so it is left out.
         */
        List<Details.Credits> credits(@Nullable String composed, @Nullable String wrote) {
            return Collections.nCopies(subtunes, new Details.Credits("",
                    composed == null || composed.isEmpty() ? composer : composed,
                    wrote != null && !wrote.isEmpty() ? wrote
                    : converter.equals(Sndh.CONVERTER) ? "" : converter));
        }
    }

    private Prg() {
    }

    /**
     * The program for an SNDH file, with the included stub and the clock of
     * the file.
     *
     * @param rows the number of rows to play, or 0 to play until a key is
     *     pressed
     * @throws IllegalArgumentException if the file is not an SNDH file with a
     *     core of this player, or if the set uses Timers C and D at a rate
     *     other than 50 Hz
     * @throws ArrayIndexOutOfBoundsException if a part of the file is past
     *     its end
     */
    static byte[] of(byte[] sndh, long rows) {
        return of(sndh, rows, Sndh.Asked.CHOSEN);
    }

    /**
     * The same with a choice of the clock.
     *
     * @param asked the clock that the caller selects, which replaces the one
     *     that follows from the clock tag and the timers
     */
    static byte[] of(byte[] sndh, long rows, Sndh.Asked asked) {
        return of(null, sndh, rows, asked);
    }

    /** The same with this stub. */
    static byte[] of(byte[] stub, byte[] sndh, long rows) {
        return of(stub, sndh, rows, Sndh.Asked.CHOSEN);
    }

    /** The same with this stub and a choice of the clock. */
    static byte[] of(byte @Nullable [] stub, byte[] sndh,
                     long rows, Sndh.Asked asked) {
        return of(stub, sndh, rows, asked, false);
    }

    /**
     * The same. With {@code pal} the display selects the clock: the VBL on a
     * colour display at 50 Hz, and otherwise a timer that the set does not use
     * (BINARIES.md 4.3).
     *
     * @throws IllegalArgumentException if a subtune has a rate other than 50
     *     Hz with {@code pal}
     */
    static byte[] of(byte[] sndh, long rows, Sndh.Asked asked, boolean pal) {
        return of(null, sndh, rows, asked, pal);
    }

    /** The same with this stub. */
    static byte[] of(byte @Nullable [] stub, byte[] sndh,
                     long rows, Sndh.Asked asked, boolean pal) {
        return of(stub, sndh, rows, asked, pal, false);
    }

    /**
     * The same. With {@code bands} the program shows the load of the
     * processor in colours ({@link #FLAG_BANDS}).
     *
     * @throws IllegalArgumentException with {@code bands}, if a subtune has a
     *     rate other than 50 Hz, or if the caller selects a clock other than
     *     the VBL
     */
    static byte[] of(byte @Nullable [] stub, byte[] sndh,
                     long rows, Sndh.Asked asked, boolean pal, boolean bands) {
        if (stub != null) {
            checkStub(stub);
        }
        if (rows < 0 || rows > 0xFFFFFFFFL) {
            throw new IllegalArgumentException("rows " + rows + " does not fit a long");
        }
        Tags tags = tags(sndh);
        int entries = Sndh.even(tags.end() + 4);
        boolean mixed = Sndh.mixed(sndh, entries);
        if (stub == null) {
            stub = Binaries.carried(Binaries.STUB.name());
            checkStub(stub);
        }
        boolean fifty = !mixed && tags.rate() == 50;
        if ((pal || asked == Sndh.Asked.VBL) && !fifty) {
            throw new IllegalArgumentException((pal ? "-pal" : "-vbl")
                    + " requires every subtune to play at 50 Hz");
        }
        if (mixed && tags.rate() != Tune.getWord(sndh, entries + Sndh.CLOCK_RATE_AT)) {
            throw new IllegalArgumentException("the SNDH callback rate differs from the clock tag");
        }
        if (tags.flag().indexOf('c') >= 0 && asked == Sndh.Asked.TIMER_C) {
            throw new IllegalArgumentException("the set claims Timer C and the clock asked"
                    + " for is Timer C: the player's handler has that timer");
        }
        if (!free(tags.flag()) && !fifty && !mixed) {
            throw new IllegalArgumentException("the set claims Timers C and D at " + tags.rate()
                    + " Hz: the program's VBL is a 50 Hz clock, so this set needs a separate"
                    + " host");
        }
        int core = core(sndh, tags.end() + 4);
        if (bands && (!fifty || pal || asked == Sndh.Asked.TIMER_C)) {
            throw new IllegalArgumentException("-perf paints the play call from the VBL"
                    + (fifty ? ", and " + (pal ? "-pal" : "-tc") + " names another clock"
                    : ", and every subtune plays at 50 Hz there"));
        }
        Sndh.inside(sndh, core, sndh.length);
        int table = core + Tune.getLong(sndh, core + Sndh.CORE_TABLE_AT);
        for (int i = 0; i < Tune.getWord(sndh, table); i++) {
            int tune = core + Tune.getLong(sndh, table + 2 + 4 * i);
            if (Tune.getWord(sndh, tune + Tune.FRAME_RATE_AT) == 0) {
                throw Sndh.noRate(i);
            }
        }
        int flags = bands ? FLAG_VBL | FLAG_BANDS : flags(tags, asked, pal);
        int rate = tags.rate();
        List<SubtuneClock> clocks = List.of();
        if (mixed) {
            // The descriptor has the clock of the first subtune. The data
            // have that of every one, and the program copies one at each
            // start.
            clocks = clocks(sndh, core, tags.subtunes());
            if ((sndh.length & 1) != 0) {
                throw oddData(sndh.length, "a clock");
            }
            rate = clocks.get(0).rate();
            flags = FLAG_CLOCKS | (clocks.get(0).timerD() ? FLAG_TIMER_D : 0);
        }
        int zeros = zeros(sndh);
        int text = stub.length + sndh.length - zeros;
        byte[] prg = new byte[HEADER + text + CLOCK_BYTES * clocks.size() + 4];
        Tune.putWord(prg, 0, PRG_MAGIC);
        Tune.putLong(prg, 2, text);
        Tune.putLong(prg, PRG_DATA_AT, CLOCK_BYTES * clocks.size());
        Tune.putLong(prg, PRG_BSS_AT, zeros);
        System.arraycopy(stub, 0, prg, HEADER, stub.length);
        Tune.putWord(prg, HEADER + STUB_SUBTUNES_AT, tags.subtunes());
        Tune.putWord(prg, HEADER + STUB_FLAGS_AT, flags);
        Tune.putWord(prg, HEADER + STUB_RATE_AT, rate);
        Tune.putLong(prg, HEADER + STUB_ROWS_AT, (int) rows);
        Tune.putLong(prg, HEADER + STUB_CORE_AT, core);
        Timer timer = timer(rate);
        Tune.putWord(prg, HEADER + STUB_PRESCALER_AT, timer.prescaler());
        Tune.putWord(prg, HEADER + STUB_COUNT_AT, timer.count() & 0xFF);
        Tune.putWord(prg, HEADER + STUB_TICKS_AT, timer.ticks());
        Tune.putLong(prg, HEADER + STUB_ZEROS_AT, zeros);
        System.arraycopy(sndh, 0, prg, HEADER + stub.length, sndh.length - zeros);
        for (int i = 0; i < clocks.size(); i++) {
            putClock(prg, HEADER + text + CLOCK_BYTES * i, clocks.get(i));
        }
        return prg;
    }

    /** The error for an SNDH file with an odd size, if data with words come
     *  after it. {@code what} names these words, which the data have for each
     *  subtune. */
    private static IllegalArgumentException oddData(int bytes, String what) {
        return new IllegalArgumentException("the SNDH file is " + bytes + " bytes, odd: the"
                + " program's data, " + what + " a subtune, would begin on an odd address");
    }

    /**
     * The flags for the clock (BINARIES.md 4.3): only the VBL, the VBL or a
     * timer depending on the display, or only a timer. A set with a rate
     * other than 50 Hz always uses a timer.
     */
    private static int flags(Tags tags, Sndh.Asked asked, boolean pal) {
        int timer = tags.flag().indexOf('c') >= 0 ? FLAG_TIMER_D : 0;
        if (tags.rate() != 50 || asked == Sndh.Asked.TIMER_C) {
            return timer;
        }
        if (asked == Sndh.Asked.VBL || !free(tags.flag())) {
            return FLAG_VBL;
        }
        if (pal || timer != 0) {
            return FLAG_PAL | timer;
        }
        return tags.clock().equals(Sndh.VBL_CLOCK) ? FLAG_VBL : 0;
    }

    /** The size of the ring that a {@code -fill} flag selects: a number of
     *  bytes, or -N for {@code -fillNf}, or 0 without the flag or without a
     *  number. If the number is wrong, the exit code is 2. */
    static int fill(Tool tool, List<String> flags) {
        int ring = 0;
        for (String flag : flags) {
            if (!flag.startsWith(FILL[0])) {
                continue;
            }
            String n = flag.substring(FILL[0].length());
            if (n.isEmpty()) {
                ring = -FILL_FRAMES;
                continue;
            }
            boolean frames = n.endsWith(FRAMES);
            if (frames) {
                n = n.substring(0, n.length() - FRAMES.length());
            }
            try {
                ring = Numbers.whole(n);
            } catch (NumberFormatException wrong) {
                throw tool.usage(frames ? "-fill reads a number of frames: " + flag
                        : "-fill reads a number of bytes: " + flag);
            }
            if (ring < 1) {
                throw tool.usage(frames ? "-fill reads a number of frames, 1 or more: " + flag
                        : "-fill reads a number of bytes, 1 or more: " + flag);
            }
            if (frames) {
                ring = -ring;
            }
        }
        return ring;
    }

    /**
     * The program with a ring for its buffered core, which it fills while it
     * waits for a key (BINARIES.md 4.11). {@code ring} is the size in bytes,
     * or -N for N frames ahead, or 0 for {@link #FILL_FRAMES} frames ahead.
     * For N frames the ring has N + 1 slots of the largest size that a
     * subtune needs (#473, decision 29). The data of the program get the
     * value of G for each subtune (#473, decision 12), and the descriptor
     * gets the length of a frame of the frame timer. A program without a
     * buffered core is returned as it is if {@code ring} is 0, and is
     * otherwise an error, and so is a ring of less than two slots or one that
     * is too large.
     */
    static byte[] filled(byte[] prg, byte[] sndh, int ring) {
        int core = sndhAt(prg, sndh) + Tune.getLong(prg, HEADER + STUB_CORE_AT);
        int flags = Tune.getWord(prg, core + Sndh.CORE_FLAGS_AT);
        if ((flags & Sndh.CORE_BUFFERED) == 0) {
            if (ring == 0) {
                return prg;
            }
            throw new IllegalArgumentException("-fill needs an SNDH file on a buffered core,"
                    + " and the core's flags read " + flags + ": -buffered writes one");
        }
        if (ring == 0) {
            ring = -FILL_FRAMES;
        }
        int subtunes = Tune.getWord(prg, HEADER + STUB_SUBTUNES_AT);
        int slot = Sndh.largestSlot(prg, core, subtunes);
        long bytes = ring < 0 ? (1L - ring) * slot : ring;
        if (ring < 0 && bytes > MOST_RING) {
            throw new IllegalArgumentException("-fill" + -ring + FRAMES + ": " + -ring
                    + " frames ahead are " + (1L - ring) + " slots of " + slot + " bytes, "
                    + bytes + " bytes, and a ring is " + MOST_RING + " at most: "
                    + (MOST_RING / slot - 1) + " frames");
        }
        if (bytes < 2L * slot || bytes > MOST_RING) {
            throw new IllegalArgumentException("-fill" + bytes + ": the ring is " + 2 * slot
                    + " to " + MOST_RING + " bytes, two slots at least");
        }
        if ((sndh.length & 1) != 0) {
            throw oddData(sndh.length, "G");
        }
        byte[] out = new byte[prg.length + 2 * subtunes];
        System.arraycopy(prg, 0, out, 0, prg.length - 4);
        System.arraycopy(prg, prg.length - 4, out, out.length - 4, 4);
        for (int i = 0; i < subtunes; i++) {
            Tune.putWord(out, prg.length - 4 + 2 * i, Sndh.g(prg, core, i));
        }
        Tune.putWord(out, HEADER + STUB_FLAGS_AT,
                Tune.getWord(out, HEADER + STUB_FLAGS_AT) | FLAG_FILL);
        Tune.putLong(out, HEADER + STUB_RING_AT, (int) bytes);
        Tune.putLong(out, PRG_DATA_AT, Tune.getLong(prg, PRG_DATA_AT) + 2 * subtunes);
        int bars = (Tune.getWord(out, HEADER + STUB_FLAGS_AT) & FLAG_BANDS) != 0
                ? (int) (bytes >> BAR_SHIFT) + 1 : 0;
        Tune.putLong(out, PRG_BSS_AT,
                Tune.getLong(prg, HEADER + STUB_ZEROS_AT) + (int) bytes + 2 + bars);
        int rate = Tune.getWord(out, HEADER + STUB_RATE_AT);
        Tune.putLong(out, HEADER + STUB_LENGTH_AT, length(timer(rate), rate));
        return out;
    }

    /** Reports what the program was made of: the SNDH file, the size of the
     *  stub, and the fields of its descriptor. */
    static void made(Report report, byte[] sndh, byte[] prg, long rows, Sndh.Asked asked,
                     List<String> notes) {
        if (!report.says()) {
            return;
        }
        Tags tags = tags(sndh);
        int flags = Tune.getWord(prg, HEADER + STUB_FLAGS_AT);
        List<SubtuneClock> clocks = clocks(prg);
        report.say("the SNDH file: " + Report.count(sndh.length, "byte", "bytes") + ", "
                + Report.count(tags.subtunes(), "subtune", "subtunes")
                + (clocks != null ? ", callbacks at " : " at ") + tags.rate()
                + " Hz, FLAG " + tags.flag());
        int stub = sndhAt(prg, sndh) - HEADER;
        report.say("the stub: " + Report.count(stub, "byte", "bytes")
                + ", patched");
        report.row("the subtunes", String.valueOf(tags.subtunes()));
        report.row("the rows to play", rows == 0 ? "0, until a key stops it"
                : String.valueOf(rows));
        if (clocks != null) {
            report.row("it plays from", "the frame timer of each subtune");
            report.row("the timers", each(clocks, "", SubtuneClock::letter));
            report.row("the rates", each(clocks, " Hz", clock -> "" + clock.rate()));
            report.row("the ticks", each(clocks, " a second", clock -> "" + clock.timer().ticks()));
        } else {
            report.row("it plays from", from(prg, tags, flags, asked));
        }
        if ((flags & FLAG_FILL) != 0) {
            int core = sndhAt(prg, sndh) + Tune.getLong(prg, HEADER + STUB_CORE_AT);
            int slot = Sndh.largestSlot(prg, core, tags.subtunes());
            int ring = Tune.getLong(prg, HEADER + STUB_RING_AT);
            report.row("the key loop", "fills a ring of "
                    + Report.count(ring, "byte", "bytes") + ", "
                    + Report.count(ring / slot, "slot", "slots") + " of " + slot + ", "
                    + Report.count(ring / slot - 1, "frame", "frames")
                    + " ahead, through the advance of the buffered core");
            if (clocks != null) {
                report.row("the frames", each(clocks, " MFP cycles",
                        clock -> "" + length(clock.timer(), clock.rate())));
            } else {
                report.row("the frame", (flags & FLAG_VBL) != 0 ? VBL_FRAME
                        : (flags & FLAG_PAL) != 0 ? VBL_FRAME + " from the VBL, "
                        + Tune.getLong(prg, HEADER + STUB_LENGTH_AT) + " from Timer " + letter(flags)
                        : Tune.getLong(prg, HEADER + STUB_LENGTH_AT) + " MFP cycles");
            }
            List<String> gs = new ArrayList<>();
            for (int i = 0; i < tags.subtunes(); i++) {
                gs.add(String.valueOf(Tune.getWord(prg, gsAt(prg) + 2 * i)));
            }
            report.row("G of the subtunes", String.join(", ", gs) + " MFP cycles");
        }
        report.row("the screen", "cleared before the banner");
        report.row("the details", Details.made(prg, notes));
        report.say("the program: " + Report.count(prg.length, "byte", "bytes"));
    }

    /** A list with a value of the clock of each subtune, and the unit after
     *  the last one. */
    private static String each(List<SubtuneClock> clocks, String unit,
                               Function<SubtuneClock, String> value) {
        return clocks.stream().map(value).collect(Collectors.joining(", ")) + unit;
    }

    /** The letter of the frame timer for these flags. */
    private static char letter(int flags) {
        return (flags & FLAG_TIMER_D) != 0 ? 'D' : 'C';
    }

    /** The clock of the program, for the report, and why it is this one:
     *  -perf, the choice of the caller, the clock tag, or the timers of the
     *  set. If the display decides, it is both clocks. */
    private static String from(byte[] prg, Tags tags, int flags, Sndh.Asked asked) {
        if ((flags & FLAG_VBL) == 0) {
            int ticks = Tune.getWord(prg, HEADER + STUB_TICKS_AT);
            String at = "Timer " + letter(flags) + ", " + Report.count(ticks, "tick", "ticks")
                    + " a second and a row every " + ticks / tags.rate();
            if ((flags & FLAG_PAL) != 0) {
                return "the VBL on a 50 Hz colour display, otherwise " + at;
            }
            return asked == Sndh.Asked.TIMER_C ? at + ", asked for" : at;
        }
        return "the VBL on a 50 Hz colour display alone, "
                + ((flags & FLAG_BANDS) != 0 ? BANDS[0]
                : asked == Sndh.Asked.VBL ? "asked for"
                : free(tags.flag()) ? "the file's clock tag"
                : "the set claims Timers C and D");
    }

    /**
     * Checks the descriptor of a stub.
     *
     * @throws IllegalArgumentException if it is not a stub, if its descriptor
     *     has another version, or if its size is odd, since the SNDH file
     *     after it would then be at an odd address
     */
    static void checkStub(byte[] stub) {
        if (stub.length < STUB_DESCRIPTOR || !Arrays.equals(STUB_MAGIC,
                Arrays.copyOfRange(stub, STUB_MAGIC_AT, STUB_MAGIC_AT + 4))) {
            throw new IllegalArgumentException("not a program stub: no YMXT at " + STUB_MAGIC_AT);
        }
        int version = Tune.getWord(stub, STUB_VERSION_AT);
        if (version != STUB_VERSION) {
            throw new IllegalArgumentException("the stub's descriptor is version " + version
                    + ", and this writes " + STUB_VERSION);
        }
        if ((stub.length & 1) != 0) {
            throw new IllegalArgumentException("the stub is " + stub.length + " bytes, odd:"
                    + " the SNDH file after it would load on an odd address");
        }
    }

    /**
     * Reads the tags of an SNDH file as {@link Sndh} writes them, from the
     * first to HDNS. It goes from tag to tag, and does not search for their
     * names. A title that looks like a tag is therefore not mistaken for one.
     * The size of a tag follows from its name:
     *
     * <ul>
     * <li>'##' is four bytes, with the number of subtunes in two digits, 01
     *     to 99.
     * <li>A text, TITL, COMM, CONV, FLAG or the clock, 'TC' or '!V', ends
     *     with a zero byte.
     * <li>FRMS has a long for each subtune, and TIME a word.
     * <li>'!#SN' has a word for each subtune, and then the names, each with a
     *     zero byte at its end.
     * <li>A zero byte before a tag is padding.
     * </ul>
     */
    static Tags tags(byte[] sndh) {
        if (sndh.length < TAGS_AT + 4 || !ascii(sndh, TAGS_AT, 4).equals("SNDH")) {
            throw new IllegalArgumentException("not an SNDH file: no SNDH at " + TAGS_AT);
        }
        int subtunes = -1;
        String clock = "";
        int rate = -1;
        String flag = "";
        String composer = "";
        String converter = "";
        int at = TAGS_AT + 4;
        while (true) {
            if (at < sndh.length && sndh[at] == 0) {
                at++;
                continue;
            }
            String name = name(sndh, at);
            if (name.equals("HDNS")) {
                break;
            }
            if (name.startsWith("##")) {
                if (!digit(sndh[at + 2]) || !digit(sndh[at + 3])
                        || ascii(sndh, at + 2, 2).equals("00")) {
                    throw new IllegalArgumentException("the SNDH file's tags have no '##'"
                            + " subtune count");
                }
                subtunes = (sndh[at + 2] - '0') * 10 + sndh[at + 3] - '0';
                at += 4;
            } else if (name.startsWith(Sndh.TIMER_C_CLOCK) || name.startsWith(Sndh.VBL_CLOCK)) {
                clock = name.substring(0, 2);
                int to = zero(sndh, at + 2);
                rate = 0;
                for (int i = at + 2; i < to && digit(sndh[i]); i++) {
                    rate = Math.min(rate * 10 + sndh[i] - '0', Tune.MOST_RATE + 1);
                }
                if (rate == 0) {
                    throw new IllegalArgumentException("the SNDH file's tags have no TC or !V"
                            + " rate");
                }
                if (rate > Tune.MOST_RATE) {
                    throw new IllegalArgumentException("the SNDH file's clock tag has a rate"
                            + " above " + Tune.MOST_RATE + " Hz");
                }
                at = to + 1;
            } else if (name.equals("FRMS")) {
                at += 4 + 4 * sized(subtunes, name, at);
            } else if (name.equals("TIME")) {
                at += 4 + 2 * sized(subtunes, name, at);
            } else if (name.equals("!#SN")) {
                int names = sized(subtunes, name, at);
                at += 4 + 2 * names;
                for (int i = 0; i < names; i++) {
                    at = zero(sndh, at) + 1;
                }
            } else if (name.equals("TITL") || name.equals("COMM") || name.equals("CONV")
                    || name.equals("FLAG")) {
                int to = zero(sndh, at + 4);
                String text = ascii(sndh, at + 4, to - at - 4);
                if (name.equals("FLAG")) {
                    flag = text.substring(text.indexOf('~') + 1);
                } else if (name.equals("COMM")) {
                    composer = text;
                } else if (name.equals("CONV")) {
                    converter = text;
                }
                at = to + 1;
            } else {
                throw new IllegalArgumentException("the SNDH file's tag " + name + " at " + at
                        + " is not one this reads");
            }
        }
        if (subtunes < 0) {
            throw new IllegalArgumentException("the SNDH file's tags have no '##' subtune count");
        }
        if (rate < 0) {
            throw new IllegalArgumentException("the SNDH file's tags have no TC or !V rate");
        }
        return new Tags(subtunes, clock, rate, flag, at, composer, converter);
    }

    /** The name of the tag at {@code at}, four characters. */
    private static String name(byte[] sndh, int at) {
        if (at + 4 > sndh.length) {
            throw noEnd();
        }
        return ascii(sndh, at, 4);
    }

    /** The offset of the next zero byte. */
    private static int zero(byte[] sndh, int from) {
        for (int at = from; at < sndh.length; at++) {
            if (sndh[at] == 0) {
                return at;
            }
        }
        throw noEnd();
    }

    /** The number of subtunes for a tag whose size depends on it. It is an
     *  error if '##' did not come before that tag. */
    private static int sized(int subtunes, String name, int at) {
        if (subtunes < 0) {
            throw new IllegalArgumentException("the SNDH file's " + name + " tag at " + at
                    + " comes before the '##' count that sizes it");
        }
        return subtunes;
    }

    static final String NO_END = "not an SNDH file: no HDNS ends its tags";

    private static IllegalArgumentException noEnd() {
        return new IllegalArgumentException(NO_END);
    }

    /**
     * The offset of the core, which is found by its YMXS after the tags. The
     * first entry of the file must branch to the core, or to the clock for
     * mixed rates directly before it, and the descriptor of the core must be
     * inside the file.
     */
    static int core(byte[] sndh, int from) {
        int at = find(sndh, new String(Sndh.CORE_MAGIC, StandardCharsets.ISO_8859_1), from,
                sndh.length);
        if (at < 0) {
            throw new IllegalArgumentException("the SNDH file has no core: no YMXS past"
                    + " its tags");
        }
        int core = at - Sndh.CORE_MAGIC_AT;
        int reached = Tune.getWord(sndh, 0) == Sndh.BRA_W
                ? 2 + (short) Tune.getWord(sndh, 2) : -1;
        if (reached < from || Sndh.coreAt(sndh, reached) != core) {
            throw new IllegalArgumentException("the core begins at " + core + ", and the"
                    + " entry triple reaches " + reached);
        }
        if (core + Sndh.CORE_DESCRIPTOR > sndh.length) {
            throw new IllegalArgumentException("the core begins at " + core + " and the file ends "
                    + (sndh.length - core) + " bytes on, short of the core's descriptor, "
                    + Sndh.CORE_DESCRIPTOR + " bytes");
        }
        return core;
    }

    private static boolean digit(byte b) {
        return b >= '0' && b <= '9';
    }

    private static String ascii(byte[] bytes, int at, int length) {
        return new String(bytes, at, length, StandardCharsets.ISO_8859_1);
    }

    /** The first offset of a text in {@code [from, end)}, or -1. */
    static int find(byte[] bytes, String text, int from, int end) {
        byte[] wanted = text.getBytes(StandardCharsets.ISO_8859_1);
        for (int at = from; at + wanted.length <= end; at++) {
            if (Arrays.equals(wanted, 0, wanted.length, bytes, at, at + wanted.length)) {
                return at;
            }
        }
        return -1;
    }

    /** The end of the message for a YMXS structure ({@link Ymxs#noStructure}). */
    private static final String INSTEAD = "ymxs-to-prg reads it";

    /**
     * {@code ymxr-prg}: writes a program to standard output, for an SNDH
     * file, or for tune files and multi files. It plays {@code -rROWS} rows,
     * or until a key is pressed without that flag.
     *
     * <p>The input is the files in the call, or else standard input. A file
     * that begins with {@code YMXR} or {@code YMXM} is a tune file or a multi
     * file. It is first made into an SNDH file, as {@code ymxr-sndh} does it
     * and with the flags of that tool. Several files are always read in this
     * way. A single file of another kind is an SNDH file, for which the flags
     * of {@code ymxr-sndh} are an error.
     */
    public static void main(String[] args) {
        Help.of("ymxr-prg", args);
        List<String> flags = new ArrayList<>(Arrays.asList(args));
        Tool tool = Tool.of("ymxr-prg", flags, Sndh.read(Ymxs.ROWS, FILL));
        List<String> files = Ymxs.files(flags);
        Ymxs.only(tool, flags, Ymxs.ROWS, Ymxs.CLOCKS, Ymxs.TAGS, Sndh.LINKS, Sndh.FILLS,
                FILL, BANDS, Details.NOTES);
        long rows = Ymxs.rows(tool, flags, 0);
        int ring = fill(tool, flags);
        List<String> notes = Details.notes(flags);
        Sndh.Asked asked = Ymxs.asked(tool, flags);
        boolean pal = Ymxs.pal(tool, flags);
        Sndh.Call call = Sndh.call(tool, flags);
        Report report = new Report(tool.reports());
        byte @Nullable [] one = null;
        if (files.isEmpty()) {
            one = tool.bytes();
            Ymxs.noStructure(tool, "", one, INSTEAD);
        } else if (files.size() == 1) {
            try {
                one = Files.readAllBytes(Path.of(files.get(0)));
            } catch (IOException failed) {
                throw tool.wrong(Tool.FAILED, "cannot read " + files.get(0) + ": "
                        + Ymxs.reason(failed));
            }
            Ymxs.noStructure(tool, files.get(0), one, INSTEAD);
        }
        byte[] sndh;
        boolean written = one != null && !Sndh.tunes(one);
        if (written) {
            for (String flag : flags) {
                if (!Sndh.countsRows(flag)
                        && !Arrays.asList(Ymxs.CLOCKS).contains(flag)
                        && !flag.startsWith(FILL[0]) && !flag.equals(BANDS[0])
                        && !flag.startsWith(Details.NOTES[0])) {
                    throw tool.usage(flag + " is a flag of a tune file or a multi file,"
                            + " and the input is an SNDH file");
                }
            }
            sndh = Objects.requireNonNull(one);
        } else {
            sndh = Sndh.linked(tool, call,
                    files.isEmpty() ? Sndh.tunes(tool, Objects.requireNonNull(one),
                                    INSTEAD)
                            : Sndh.tunes(tool, files, INSTEAD), report, true);
        }
        byte[] prg;
        try {
            prg = filled(of(null, sndh, rows, asked, pal, flags.contains(BANDS[0])), sndh,
                    ring);
            prg = Details.under(prg, sndh, tags(sndh).credits(call.composer(),
                    call.writer()), notes);
            made(report, sndh, prg, rows, asked, notes);
            Ticked.print("ymxr-prg", Ticked.warnings(sndh, prg));
        } catch (IllegalArgumentException wrong) {
            throw tool.wrong(Tool.WRONG, String.valueOf(wrong.getMessage()));
        } catch (IndexOutOfBoundsException past) {
            if (!written) {
                throw past;
            }
            throw tool.wrong(Tool.WRONG, "the SNDH file's offsets run past its "
                    + sndh.length + " bytes");
        }
        tool.report(Report.count(prg.length, "byte", "bytes") + ", "
                + (rows == 0 ? "until a key stops it" : Report.count(rows, "row", "rows")));
        Out.write(tool, prg);
    }

}
