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
import org.jspecify.annotations.Nullable;
import org.ymxs.tool.Tool;

/**
 * A TOS program around an SNDH file (doc/BINARIES.md 4): the PRG header,
 * the stub with its descriptor patched, the SNDH file as {@link Sndh}
 * writes it, and the relocation table, one zero long.
 *
 * <p>The stub's descriptor, from the stub's first byte:
 *
 * <pre>
 *  offset  bytes  what it is
 *  0       4      bra.w to the program
 *  4       4      YMXT
 *  8       2      the descriptor's version, 6, or 5 for a mixed-rate file
 *  10      2      the subtunes, patched here from the '##' tag
 *  12      2      flags, patched here
 *  14      2      the rate, rows a second, patched here from the clock tag
 *  16      4      the rows to play, patched here; 0 plays on until a key stops it
 *  20      4      the core's offset from the SNDH file's first byte, patched here
 *  24      2      the frame timer's prescaler, 1 to 7, patched here
 *  26      2      the timer's count, 1 to 255 or 0 for 256, patched here
 *  28      2      the timer's rate, the ticks a row is counted against
 *  30      4      the ring's bytes where flag bit 3 is set, patched here
 *  34      4      the frame's length from the frame timer in MFP cycles
 *                 where flag bit 3 is set, patched here
 * </pre>
 *
 * <p>Where flag bit 3 is set, the program's data begins with a word a
 * subtune, its G (BINARIES.md 4.11), and where flag bit 6 is set, it ends
 * with the details of each subtune ({@link Details}).
 */
final class Prg {

    static final byte[] STUB_MAGIC = {'Y', 'M', 'X', 'T'};
    static final int STUB_MAGIC_AT = 4;
    static final int STUB_VERSION = 6;
    static final int MIXED_STUB_VERSION = 5;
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
    static final int STUB_DESCRIPTOR = 38;

    /** Flag bit 1: play from the VBL alone. On another display than colour
     *  at 50 Hz the program prints the display it needs and ends. Set where
     *  the VBL is asked for, where the clock tag names the VBL and Timer C
     *  is free, and where the set claims Timers C and D; the set plays at
     *  50 Hz. */
    static final int FLAG_VBL = 2;

    /** Flag bit 2: play from the VBL on a colour display at 50 Hz and from
     *  the frame timer on another, read as the stub starts a subtune. Set
     *  where {@code -pal} is passed or the set claims Timer C, and
     *  {@link #FLAG_VBL} is clear; the set plays at 50 Hz. */
    static final int FLAG_PAL = 4;

    /** Flag bit 4: the frame timer is Timer D, and Timer C where it is
     *  clear. Set where the set claims Timer C. Timer D ranks below every
     *  timer of the MFP, so a row comes after a tick of an effect; from
     *  Timer A or B it can come inside one of Timer C, whose in-service bit
     *  play clears (BINARIES.md 4.3). */
    static final int FLAG_TIMER_D = 16;

    /** Flag bit 3: the program's key loop fills a ring through the
     *  advance of a buffered core (BINARIES.md 2.12, 4.11), of the bytes
     *  at {@link #STUB_RING_AT}. Set on a file of a buffered core. */
    static final int FLAG_FILL = 8;

    /** Flag bit 5: the program paints the background red for the play
     *  call and yellow after it for the lines of the row's bar column
     *  (SPEC.md 1.13), counted by the HBL, and 0 lines for a subtune
     *  without the column. Set under {@code -perf}, with
     *  {@link #FLAG_VBL}; every subtune plays at 50 Hz. */
    static final int FLAG_BANDS = 32;

    /** Flag bit 6: the program's data ends with the details of each
     *  subtune, which the program prints (BINARIES.md 4.13). */
    static final int FLAG_DETAILS = 64;

    /** Under {@link #FLAG_BANDS} on a buffered core, the BSS has after
     *  the ring a byte for each 2 to this power of its bytes: the bar
     *  value of the frame of the slot at that offset. A slot is 42 bytes or
     *  more, so each slot has a separate byte. */
    static final int BAR_SHIFT = 5;

    /** The flag of the two bands, {@link #FLAG_BANDS}. */
    static final String[] BANDS = {"-perf"};

    /** The flag of the ring: {@code -fill} for {@link #FILL_FRAMES}
     *  frames ahead, {@code -fillN} for a ring of N bytes, or
     *  {@code -fillNf} for N frames ahead, N + 1 slots of the largest S of
     *  the subtunes (Sndh#largestSlot). */
    static final String[] FILL = {"-fill"};

    /** The suffix of {@code -fillNf}, a ring of N frames ahead. */
    static final String FRAMES = "f";

    /** The frames ahead where {@code -fill} names none, and on a file of a
     *  buffered core without {@code -fill}: the ring of the rig's checks
     *  (#473, decision 5). */
    static final int FILL_FRAMES = 4;

    /** The most bytes of a ring the core divides into slots: its
     *  indices are words. */
    static final int MOST_RING = 32766;

    /** Where the PRG header records the data's bytes. */
    static final int PRG_DATA_AT = 6;

    /** A PAL VBL in MFP cycles, as the report lists it. */
    static final String VBL_FRAME = "49,100.24 MFP cycles";

    /** The timer the stub arms for a rate (BINARIES.md 4.10): the
     *  prescaler, 1 to 7; the count, 1 to 256; and the ticks a second, a
     *  multiple of the rate, which a row is counted against. */
    record Timer(int prescaler, int count, int ticks) {
    }

    /** The MFP's clock, and the divisor each of the seven nibbles
     *  selects (SPEC.md 1.9.2). */
    static final int MFP_CLOCK = 2457600;
    private static final int[] DIVISOR = {0, 4, 10, 16, 50, 64, 100, 200};

    /** The ticks a second the timer is armed at, at most: twice the
     *  operating system's clock. */
    static final int MOST_TICKS = 400;

    /** The operating system's clock, 2,457,600 / 64 / 192: the callbacks of
     *  a set of mixed rates where the MFP counts no common multiple. */
    static final Timer OS_CLOCK = new Timer(5, 192, 200);

    /**
     * The timer for a rate: of the multiples of the rate up to
     * {@link #MOST_TICKS}, or of the rate alone where it is above that, the
     * prescaler and the count whose ticks a row are nearest 2,457,600 over
     * the rate. A row lands every few ticks, the same number each time.
     * Among equals the lowest multiple is first, then the lowest prescaler,
     * then the lower count. A tune at 50 Hz is 150 ticks a second and a row
     * every third, one at 60 Hz is 240 and a row every fourth; at 88 Hz,
     * which the MFP counts no multiple of, a row is two ticks of 64 times
     * 218 cycles, 88.07 rows a second.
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

    /** Whether the MFP counts the ticks of a timer exactly. */
    static boolean exact(Timer timer) {
        return (long) DIVISOR[timer.prescaler()] * timer.count() * timer.ticks() == MFP_CLOCK;
    }

    /** Whether the {@code FLAG} letters leave the program a timer for its
     *  rows: Timer C or Timer D. */
    static boolean free(String flag) {
        return flag.indexOf('c') < 0 || flag.indexOf('d') < 0;
    }

    /** The MFP cycles of a frame of a timer at a rate: the prescaler's
     *  divisor, the count and the ticks a row. */
    static int length(Timer timer, int rate) {
        return DIVISOR[timer.prescaler()] * timer.count() * (timer.ticks() / rate);
    }

    /** The PRG header's bytes, and its magic. */
    static final int HEADER = 28;
    static final int PRG_MAGIC = 0x601A;

    /** Where the PRG header records the BSS's bytes, which the program
     *  stub's ring is, two bytes more so that it begins on an even
     *  address. */
    static final int PRG_BSS_AT = 10;

    /** Where the tag block begins in an SNDH file, past the entry triple:
     *  its SNDH, then the tags. */
    private static final int TAGS_AT = 12;

    /** What the tag block passes the stub: the '##' count, the clock tag
     *  and its rate, the FLAG letters after its '~', and where HDNS is; and
     *  the texts of COMM and CONV, for the details. */
    record Tags(int subtunes, String clock, int rate, String flag, int end, String composer,
                String converter) {

        /** The credits of every subtune: the composer and the writer named,
         *  in the letters the ST's font has, and those of the tags where
         *  the call names none. A converter no caller has named is left
         *  out. */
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
     * The program around an SNDH file, from the stub carried, the clock
     * the file names.
     *
     * @param rows the rows to play, 0 to play on until a key stops it
     * @throws IllegalArgumentException where the file is not an SNDH file
     *     around this player's core, or the set claims Timers C and D at a
     *     rate other than 50 Hz
     */
    static byte[] of(byte[] sndh, long rows) {
        return of(sndh, rows, Sndh.Asked.CHOSEN);
    }

    /**
     * The same, a clock asked for or the file's clock read.
     *
     * @param asked the clock the program plays from over the file's
     *     clock tag and its claims, at the file's rate
     */
    static byte[] of(byte[] sndh, long rows, Sndh.Asked asked) {
        return of(null, sndh, rows, asked);
    }

    /** The same, from the stub named. */
    static byte[] of(byte[] stub, byte[] sndh, long rows) {
        return of(stub, sndh, rows, Sndh.Asked.CHOSEN);
    }

    /** The same, from the stub named, a clock asked for or read. */
    static byte[] of(byte @Nullable [] stub, byte[] sndh,
                     long rows, Sndh.Asked asked) {
        return of(stub, sndh, rows, asked, false);
    }

    /**
     * The same, with {@code pal} the clock left to the display: the VBL
     * on a colour display at 50 Hz, and on another a timer the set leaves
     * free (BINARIES.md 4.3).
     *
     * @throws IllegalArgumentException where {@code pal} is set and a
     *     subtune plays at a rate other than 50 Hz
     */
    static byte[] of(byte[] sndh, long rows, Sndh.Asked asked, boolean pal) {
        return of(null, sndh, rows, asked, pal);
    }

    /** The same, from the stub named. */
    static byte[] of(byte @Nullable [] stub, byte[] sndh,
                     long rows, Sndh.Asked asked, boolean pal) {
        return of(stub, sndh, rows, asked, pal, false);
    }

    /**
     * The same, with {@code bands} the red band of each play call and the
     * yellow bar of the cycles of its ticks painted (FLAG_BANDS).
     *
     * @throws IllegalArgumentException where {@code bands} is set and a
     *     subtune plays at a rate other than 50 Hz, or a clock other than
     *     the VBL is asked for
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
            stub = Binaries.carried(mixed ? Binaries.MIXED_STUB.name() : Binaries.STUB.name());
            checkStub(stub);
        }
        if (mixed != (Tune.getWord(stub, STUB_VERSION_AT) == MIXED_STUB_VERSION)) {
            throw new IllegalArgumentException("the program stub and SNDH file use different clocks");
        }
        boolean fifty = !mixed && tags.rate() == 50;
        if ((pal || asked == Sndh.Asked.VBL) && !fifty) {
            throw new IllegalArgumentException((pal ? "-pal" : "-vbl")
                    + " requires every subtune to play at 50 Hz");
        }
        if (mixed && (!tags.clock().equals(Sndh.TIMER_C_CLOCK)
                || tags.flag().indexOf('c') >= 0)) {
            throw new IllegalArgumentException("mixed-rate subtunes need Timer C for playback");
        }
        if (mixed && tags.rate() != Tune.getWord(sndh, entries + Sndh.CLOCK_RATE_AT)) {
            throw new IllegalArgumentException("the SNDH callback rate differs from the clock tag");
        }
        if (tags.flag().indexOf('c') >= 0 && asked == Sndh.Asked.TIMER_C) {
            throw new IllegalArgumentException("the set claims Timer C and the clock asked"
                    + " for is Timer C: the player's handler has that timer");
        }
        if (!free(tags.flag()) && !fifty) {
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
        int flags = bands ? FLAG_VBL | FLAG_BANDS : flags(tags, asked, pal);
        byte[] prg = new byte[HEADER + stub.length + sndh.length + 4];
        Tune.putWord(prg, 0, PRG_MAGIC);
        Tune.putLong(prg, 2, stub.length + sndh.length);
        System.arraycopy(stub, 0, prg, HEADER, stub.length);
        Tune.putWord(prg, HEADER + STUB_SUBTUNES_AT, tags.subtunes());
        Tune.putWord(prg, HEADER + STUB_FLAGS_AT, flags);
        Tune.putWord(prg, HEADER + STUB_RATE_AT, tags.rate());
        Tune.putLong(prg, HEADER + STUB_ROWS_AT, (int) rows);
        Tune.putLong(prg, HEADER + STUB_CORE_AT, core);
        Timer timer = timer(tags.rate());
        Tune.putWord(prg, HEADER + STUB_PRESCALER_AT, timer.prescaler());
        Tune.putWord(prg, HEADER + STUB_COUNT_AT, timer.count() & 0xFF);
        Tune.putWord(prg, HEADER + STUB_TICKS_AT, timer.ticks());
        System.arraycopy(sndh, 0, prg, HEADER + stub.length, sndh.length);
        return prg;
    }

    /**
     * The clock's bits of the flags word (BINARIES.md 4.3): the VBL alone,
     * the VBL or the free timer as the display is, or the free timer. A set
     * at another rate than 50 Hz plays from the timer on every display.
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

    /** The ring a {@code -fill} flag sets: its bytes, or for
     *  {@code -fillNf} N frames as -N, and 0 where the call has no such
     *  flag; a call with a number that is not one is wrong (exit 2). */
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
                ring = Integer.parseInt(n);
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
     * The program around {@code sndh} with its key loop filling a ring
     * through the advance of the file's buffered core (BINARIES.md 4.11):
     * of {@code ring} bytes, or where {@code ring} is -N, N frames ahead,
     * N + 1 slots of the largest S of the subtunes (#473, decision 29;
     * Sndh#largestSlot), and where {@code ring} is 0, {@link #FILL_FRAMES}
     * frames ahead at that slot. The program's
     * data is a word a subtune, its G (#473, decision 12), and on a stub
     * of one rate the frame's length at 34 is the MFP cycles of the frame
     * timer's. On a core without the ring and {@code ring} 0, the program
     * as it is.
     *
     * @throws IllegalArgumentException where {@code ring} is not 0 and the
     *     core under the file is not buffered, or the ring is under two
     *     slots or over {@link #MOST_RING} bytes
     */
    static byte[] filled(byte[] prg, byte[] sndh, int ring) {
        int file = prg.length - 4 - sndh.length;
        int core = file + Tune.getLong(prg, HEADER + STUB_CORE_AT);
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
        long bytes = ring < 0 ? (long) (1 - ring) * slot : ring;
        if (ring < 0 && bytes > MOST_RING) {
            throw new IllegalArgumentException("-fill" + -ring + FRAMES + ": " + -ring
                    + " frames ahead are " + (1 - ring) + " slots of " + slot + " bytes, "
                    + bytes + " bytes, and a ring is " + MOST_RING + " at most: "
                    + (MOST_RING / slot - 1) + " frames");
        }
        if (bytes < 2L * slot || bytes > MOST_RING) {
            throw new IllegalArgumentException("-fill" + bytes + ": the ring is " + 2 * slot
                    + " to " + MOST_RING + " bytes, two slots at least");
        }
        if ((sndh.length & 1) != 0) {
            throw new IllegalArgumentException("the SNDH file is " + sndh.length
                    + " bytes, odd: the program's data, G a subtune, would begin on an odd"
                    + " address");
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
        Tune.putLong(out, PRG_DATA_AT, 2 * subtunes);
        int bars = (Tune.getWord(out, HEADER + STUB_FLAGS_AT) & FLAG_BANDS) != 0
                ? (int) (bytes >> BAR_SHIFT) + 1 : 0;
        Tune.putLong(out, PRG_BSS_AT, (int) bytes + 2 + bars);
        if (Tune.getWord(out, HEADER + STUB_VERSION_AT) == STUB_VERSION) {
            int rate = Tune.getWord(out, HEADER + STUB_RATE_AT);
            Tune.putLong(out, HEADER + STUB_LENGTH_AT, length(timer(rate), rate));
        }
        return out;
    }

    /** What the program was made of: the file under it, the stub's bytes,
     *  and what the stub was patched with. */
    static void made(Report report, byte[] sndh, byte[] prg, long rows, Sndh.Asked asked,
                     List<String> notes) {
        if (!report.says()) {
            return;
        }
        Tags tags = tags(sndh);
        int flags = Tune.getWord(prg, HEADER + STUB_FLAGS_AT);
        boolean mixed = Sndh.mixed(sndh, Sndh.even(tags.end() + 4));
        report.say("the SNDH file: " + Report.count(sndh.length, "byte", "bytes") + ", "
                + Report.count(tags.subtunes(), "subtune", "subtunes")
                + (mixed ? ", Timer C callbacks at " : " at ") + tags.rate()
                + " Hz, FLAG " + tags.flag());
        int stub = Tune.getLong(prg, 2) - sndh.length;
        report.say("the stub: " + Report.count(stub, "byte", "bytes")
                + ", patched");
        report.row("the subtunes", String.valueOf(tags.subtunes()));
        report.row("the rows to play", rows == 0 ? "0, until a key stops it"
                : String.valueOf(rows));
        report.row("it plays from", mixed ? "Timer C at the subtunes\047 rates"
                : from(prg, tags, flags, asked));
        if ((flags & FLAG_FILL) != 0) {
            int data = HEADER + Tune.getLong(prg, 2);
            int core = data - sndh.length + Tune.getLong(prg, HEADER + STUB_CORE_AT);
            int slot = Sndh.largestSlot(prg, core, tags.subtunes());
            int ring = Tune.getLong(prg, HEADER + STUB_RING_AT);
            report.row("the key loop", "fills a ring of "
                    + Report.count(ring, "byte", "bytes") + ", "
                    + Report.count(ring / slot, "slot", "slots") + " of " + slot + ", "
                    + Report.count(ring / slot - 1, "frame", "frames")
                    + " ahead, through the advance of the buffered core");
            if (!mixed) {
                report.row("the frame", (flags & FLAG_VBL) != 0 ? VBL_FRAME
                        : (flags & FLAG_PAL) != 0 ? VBL_FRAME + " from the VBL, "
                        + Tune.getLong(prg, HEADER + STUB_LENGTH_AT) + " from Timer " + letter(flags)
                        : Tune.getLong(prg, HEADER + STUB_LENGTH_AT) + " MFP cycles");
            }
            List<String> gs = new ArrayList<>();
            for (int i = 0; i < tags.subtunes(); i++) {
                gs.add(String.valueOf(Tune.getWord(prg, data + 2 * i)));
            }
            report.row("G of the subtunes", String.join(", ", gs) + " MFP cycles");
        }
        report.row("the screen", "cleared before the banner");
        report.row("the details", Details.made(prg, notes));
        report.say("the program: " + Report.count(prg.length, "byte", "bytes"));
    }

    /** The letter of the frame timer of a flags word. */
    private static char letter(int flags) {
        return (flags & FLAG_TIMER_D) != 0 ? 'D' : 'C';
    }

    /** The clock the program plays from, and what named it: -perf, the
     *  caller, the file's clock tag, or its claims; or the two the display
     *  selects between. */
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
     * The stub's descriptor checked against what this patches.
     *
     * @throws IllegalArgumentException where the stub is not one, is of
     *     another descriptor version, or is odd-sized, since the SNDH
     *     file after it would then load on an odd address
     */
    static void checkStub(byte[] stub) {
        if (stub.length < STUB_DESCRIPTOR || !Arrays.equals(STUB_MAGIC,
                Arrays.copyOfRange(stub, STUB_MAGIC_AT, STUB_MAGIC_AT + 4))) {
            throw new IllegalArgumentException("not a program stub: no YMXT at " + STUB_MAGIC_AT);
        }
        int version = Tune.getWord(stub, STUB_VERSION_AT);
        if (version != STUB_VERSION && version != MIXED_STUB_VERSION) {
            throw new IllegalArgumentException("the stub's descriptor is version " + version
                    + ", and this writes " + STUB_VERSION + " or " + MIXED_STUB_VERSION);
        }
        if ((stub.length & 1) != 0) {
            throw new IllegalArgumentException("the stub is " + stub.length + " bytes, odd:"
                    + " the SNDH file after it would load on an odd address");
        }
    }

    /**
     * The tag block walked from its first tag to HDNS, as {@link Sndh}
     * writes it. A zero byte where a tag name would begin is a pad, one
     * byte. '##' is four bytes, its two digits the subtunes; the clock
     * tag, 'TC' or '!V', and each text tag, TITL, COMM, CONV and FLAG, run
     * to their zero byte and one past; FRMS is 4 + 4 bytes a subtune,
     * TIME 4 + 2 bytes a subtune, and '!#SN' 4 + 2 bytes a subtune, then a
     * name a subtune, each to its zero byte and one past. The subtunes, the
     * rate and the FLAG letters come from those tags alone, so a title or a
     * composer that reads like a tag patches no field.
     *
     * @throws IllegalArgumentException where the file has no SNDH at 12,
     *     no HDNS ends its tags, a tag is not one {@link Sndh} writes,
     *     FRMS, TIME or '!#SN' is before '##', or '##' or the clock tag
     *     is missing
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
                if (!digit(sndh[at + 2]) || !digit(sndh[at + 3])) {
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
                    rate = rate * 10 + sndh[i] - '0';
                }
                if (rate == 0) {
                    throw new IllegalArgumentException("the SNDH file's tags have no TC or !V"
                            + " rate");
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

    /** A tag's four-byte name at {@code at}. */
    private static String name(byte[] sndh, int at) {
        if (at + 4 > sndh.length) {
            throw noEnd();
        }
        return ascii(sndh, at, 4);
    }

    /** Where the next zero byte from {@code from} is. */
    private static int zero(byte[] sndh, int from) {
        for (int at = from; at < sndh.length; at++) {
            if (sndh[at] == 0) {
                return at;
            }
        }
        throw noEnd();
    }

    /** The subtunes a tag sized by '##' runs over: '##' is before it. */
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
     * Where the core begins: its YMXS, past the tags, less the magic's
     * offset. The first entry must reach the core or the mixed-rate
     * clock immediately before it. The core's descriptor fits in the file.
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

    /** Where a text first is in {@code [from, end)}, or -1. */
    static int find(byte[] bytes, String text, int from, int end) {
        byte[] wanted = text.getBytes(StandardCharsets.ISO_8859_1);
        for (int at = from; at + wanted.length <= end; at++) {
            if (Arrays.equals(wanted, 0, wanted.length, bytes, at, at + wanted.length)) {
                return at;
            }
        }
        return -1;
    }

    /**
     * {@code ymxr-prg}: an SNDH file, or tune files and multi files, the
     * program around the SNDH file on standard output, playing
     * {@code -rROWS} rows, or playing on without. The stub clears the
     * screen before its banner.
     *
     * <p>The input is the files named, else standard input. A file that
     * begins {@code YMXR} or {@code YMXM}, and every file where several are
     * named, is a tune file or a multi file, linked as {@code ymxr-sndh}
     * links it at the flags of that tool; one file of another kind is the
     * SNDH file, and a flag of {@code ymxr-sndh} beside it is a wrong call.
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
        } else if (files.size() == 1) {
            try {
                one = Files.readAllBytes(Path.of(files.get(0)));
            } catch (IOException failed) {
                throw tool.wrong(Tool.FAILED, "cannot read " + files.get(0) + ": "
                        + failed.getMessage());
            }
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
                    files.isEmpty() ? Sndh.tunes(tool, Objects.requireNonNull(one))
                            : Sndh.tunes(tool, files), report);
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
