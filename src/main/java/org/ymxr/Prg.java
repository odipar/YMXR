package org.ymxr;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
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
 *  8       2      the descriptor's version, 1
 *  10      2      the subtunes, patched here from the '##' tag
 *  12      2      flags, patched here
 *  14      2      the rate, rows a second, patched here from the clock tag
 *  16      4      the rows to play, patched here; 0 plays on until a key stops it
 *  20      4      the core's offset from the SNDH file's first byte, patched here
 *  24      2      the prescaler, TCDCR's nibble, patched here
 *  26      2      the timer's count, 1 to 255 or 0 for 256, patched here
 *  28      2      the timer's rate, the ticks a row is counted against
 *  30      4      the ring's bytes where flag bit 3 is set, patched here
 * </pre>
 */
final class Prg {

    static final byte[] STUB_MAGIC = {'Y', 'M', 'X', 'T'};
    static final int STUB_MAGIC_AT = 4;
    static final int STUB_VERSION = 2;
    static final int MIXED_STUB_VERSION = 3;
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
    static final int STUB_DESCRIPTOR = 34;

    /** Flag bit 1: play from the VBL. Set where the clock tag names the
     *  VBL, where the `FLAG` letters claim Timer C, since the stub then
     *  has no timer to play from, or where the VBL is asked for; a file
     *  that names the VBL itself is at 50 Hz, or there is no program.
     *  Clear, the stub plays from Timer C, or reads the display where
     *  {@link #FLAG_PAL} is set. */
    static final int FLAG_VBL = 2;

    /** Flag bit 2: play from the VBL on a colour display at 50 Hz and from
     *  Timer C on another, read as the stub starts a subtune. Set where
     *  {@code -pal} is passed and {@link #FLAG_VBL} is clear; the set
     *  plays at 50 Hz. */
    static final int FLAG_PAL = 4;

    /** Flag bit 3: the program's key loop fills a ring of frame commands
     *  through the advance of a buffered core (BINARIES.md 2.12, 4.11),
     *  of the bytes at {@link #STUB_RING_AT}. Set where {@code -fill} is
     *  passed. */
    static final int FLAG_FILL = 8;

    /** The flag of the ring: {@code -fill}, {@code -fillN} for a ring of
     *  N bytes, or {@code -fillNf} for a ring of N frames, each of the
     *  core's {@code FRAME_MAX} bytes, and the two of a wrap. */
    static final String[] FILL = {"-fill"};

    /** The suffix of {@code -fillNf}, a ring of N frames. */
    static final String FRAMES = "f";

    /** The ring's bytes where {@code -fill} names none. */
    static final int FILL_BYTES = 8192;

    /** The most bytes a ring has: its indices are words. */
    static final int MOST_RING = 65536;

    /** The timer the stub arms for a rate (BINARIES.md 4.10): the
     *  prescaler, TCDCR's nibble; the count, 1 to 256; and the ticks a
     *  second the two make, which a row is counted against. */
    record Timer(int prescaler, int count, int ticks) {
    }

    /** The MFP's clock, and the divisor each of the seven nibbles
     *  selects (SPEC.md 1.9.2). */
    static final int MFP_CLOCK = 2457600;
    private static final int[] DIVISOR = {0, 4, 10, 16, 50, 64, 100, 200};

    /** The ticks a second the timer is armed at, at most: twice the
     *  operating system's clock. */
    static final int MOST_TICKS = 400;

    /** The operating system's clock, which the stub arms where the MFP
     *  counts no multiple of the rate: 2,457,600 / 64 / 192. */
    static final Timer OS_CLOCK = new Timer(5, 192, 200);

    /**
     * The timer for a rate: the lowest multiple of the rate the MFP
     * counts exactly, so a row lands every few ticks and the count
     * returns to zero, and the operating system's clock where it counts
     * none. A
     * tune at 50 Hz is 150 ticks a second and a row every third, one at
     * 60 Hz is 240 and a row every fourth.
     */
    static Timer timer(int rate) {
        for (int k = 1; rate > 0 && k * rate <= MOST_TICKS; k++) {
            int ticks = k * rate;
            if (MFP_CLOCK % ticks != 0) {
                continue;
            }
            int of = MFP_CLOCK / ticks;
            for (int nibble = 1; nibble <= 7; nibble++) {
                int count = of / DIVISOR[nibble];
                if (count * DIVISOR[nibble] == of && count >= 1 && count <= 256) {
                    return new Timer(nibble, count, ticks);
                }
            }
        }
        return OS_CLOCK;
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
     *  and its rate, the FLAG letters after its '~', and where HDNS
     *  is. */
    record Tags(int subtunes, String clock, int rate, String flag, int end) {
    }

    private Prg() {
    }

    /**
     * The program around an SNDH file, from the stub carried, the clock
     * the file names.
     *
     * @param rows the rows to play, 0 to play on until a key stops it
     * @throws IllegalArgumentException where the file is not an SNDH file
     *     around this player's core, or the file names the VBL at a rate
     *     other than 50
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
     * on a colour display at 50 Hz, Timer C on another, where the file
     * leaves the stub Timer C (BINARIES.md 4.3).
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
        Sndh.checkVbl(asked, tags.subtunes(), tags.rate(), mixed);
        if (pal && (mixed || tags.rate() != 50)) {
            throw new IllegalArgumentException("-pal requires every subtune to play at 50 Hz");
        }
        if (mixed && (!tags.clock().equals(Sndh.TIMER_C_CLOCK)
                || tags.flag().indexOf('c') >= 0)) {
            throw new IllegalArgumentException("mixed-rate subtunes need Timer C for playback");
        }
        if (mixed && tags.rate() != Tune.getWord(sndh, entries + Sndh.CLOCK_RATE_AT)) {
            throw new IllegalArgumentException("the SNDH callback rate differs from the clock tag");
        }
        // The file leaves the stub the VBL where its clock tag names the
        // VBL and where its set claims Timer C; a clock asked for is
        // over either (BINARIES.md 4.3).
        boolean claimed = tags.flag().indexOf('c') >= 0;
        boolean named = tags.clock().equals(Sndh.VBL_CLOCK) || claimed;
        if (claimed && asked == Sndh.Asked.TIMER_C) {
            throw new IllegalArgumentException("the set claims Timer C and the clock asked"
                    + " for is Timer C: the player's handler has that timer");
        }
        boolean vbl = asked == Sndh.Asked.VBL
                || (asked == Sndh.Asked.CHOSEN && named);
        if (named && asked == Sndh.Asked.CHOSEN && tags.rate() != 50) {
            String override = tags.subtunes() > 1 ? "" : " or the VBL asked for";
            throw new IllegalArgumentException("the file plays from the VBL at " + tags.rate()
                    + " Hz: the stub's VBL is a 50 Hz clock, so this set needs a separate host"
                    + override);
        }
        int core = core(sndh, tags.end() + 4);
        byte[] prg = new byte[HEADER + stub.length + sndh.length + 4];
        Tune.putWord(prg, 0, PRG_MAGIC);
        Tune.putLong(prg, 2, stub.length + sndh.length);
        System.arraycopy(stub, 0, prg, HEADER, stub.length);
        Tune.putWord(prg, HEADER + STUB_SUBTUNES_AT, tags.subtunes());
        Tune.putWord(prg, HEADER + STUB_FLAGS_AT, vbl ? FLAG_VBL : pal ? FLAG_PAL : 0);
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
                ring = FILL_BYTES;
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
     * of {@code ring} bytes, or where {@code ring} is -N of N frames, N
     * times the core's {@code FRAME_MAX} and 2 bytes.
     *
     * @throws IllegalArgumentException where the core under the file is
     *     not buffered, or the ring is under a frame and a wrap or over
     *     {@link #MOST_RING} bytes
     */
    static byte[] filled(byte[] prg, byte[] sndh, int ring) {
        int core = prg.length - 4 - sndh.length + Tune.getLong(prg, HEADER + STUB_CORE_AT);
        int flags = Tune.getWord(prg, core + Sndh.CORE_FLAGS_AT);
        if ((flags & Sndh.CORE_BUFFERED) == 0) {
            throw new IllegalArgumentException("-fill needs an SNDH file on a buffered core,"
                    + " and the core's flags read " + flags + ": -buffered writes one");
        }
        int most = Tune.getWord(prg, core + Sndh.frameAt(flags));
        int least = most + 2;
        long bytes = ring < 0 ? (long) -ring * most + 2 : ring;
        if (ring < 0 && bytes > MOST_RING) {
            throw new IllegalArgumentException("-fill" + -ring + FRAMES + ": " + -ring
                    + " frames of " + most + " bytes and a wrap are " + bytes
                    + " bytes, and a ring is " + MOST_RING + " at most: "
                    + (MOST_RING - 2) / most + " frames");
        }
        if (bytes < least || bytes > MOST_RING) {
            throw new IllegalArgumentException("-fill" + bytes + ": the ring is " + least
                    + " to " + MOST_RING + " bytes, a frame and a wrap at least");
        }
        byte[] out = prg.clone();
        Tune.putWord(out, HEADER + STUB_FLAGS_AT,
                Tune.getWord(out, HEADER + STUB_FLAGS_AT) | FLAG_FILL);
        Tune.putLong(out, HEADER + STUB_RING_AT, (int) bytes);
        Tune.putLong(out, PRG_BSS_AT, (int) bytes + 2);
        return out;
    }

    /** What the program was made of: the file under it, the stub's bytes,
     *  and what the stub was patched with. */
    static void made(Report report, byte[] sndh, byte[] prg, long rows, Sndh.Asked asked) {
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
                : from(tags, flags, asked));
        if ((flags & FLAG_FILL) != 0) {
            report.row("the key loop", "fills a ring of "
                    + Report.count(Tune.getLong(prg, HEADER + STUB_RING_AT), "byte", "bytes")
                    + " through the advance of the buffered core");
        }
        report.row("the screen", "cleared before the banner");
        report.say("the program: " + Report.count(prg.length, "byte", "bytes"));
    }

    /** The clock the program plays from, and what named it: the caller,
     *  the file's clock tag, or its claims; or the two the display
     *  selects between. */
    private static String from(Tags tags, int flags, Sndh.Asked asked) {
        if ((flags & FLAG_VBL) == 0) {
            Timer timer = timer(tags.rate());
            String at = "Timer C, " + Report.count(timer.ticks(), "tick", "ticks")
                    + " a second and a row every " + timer.ticks() / tags.rate();
            if ((flags & FLAG_PAL) != 0) {
                return "the VBL on a 50 Hz colour display, otherwise " + at;
            }
            return asked == Sndh.Asked.TIMER_C ? at + ", asked for" : at;
        }
        if (asked == Sndh.Asked.VBL) {
            return "the VBL, asked for";
        }
        return tags.clock().equals(Sndh.VBL_CLOCK) ? "the VBL, the file's clock tag"
                : "the VBL, the set claims Timer C";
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
                if (name.equals("FLAG")) {
                    String text = ascii(sndh, at + 4, to - at - 4);
                    flag = text.substring(text.indexOf('~') + 1);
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
        return new Tags(subtunes, clock, rate, flag, at);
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

    private static IllegalArgumentException noEnd() {
        return new IllegalArgumentException("not an SNDH file: no HDNS ends its tags");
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
                FILL);
        long rows = Ymxs.rows(tool, flags, 0);
        int ring = fill(tool, flags);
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
        if (one != null && !Sndh.tunes(one)) {
            for (String flag : flags) {
                if ((!flag.startsWith("-r") || Sndh.restores(flag))
                        && !Arrays.asList(Ymxs.CLOCKS).contains(flag)
                        && !flag.startsWith(FILL[0])) {
                    throw tool.usage(flag + " is a flag of a tune file or a multi file,"
                            + " and the input is an SNDH file");
                }
            }
            sndh = one;
        } else {
            Sndh.Tunes read = files.isEmpty() ? Sndh.tunes(tool, Objects.requireNonNull(one))
                    : Sndh.tunes(tool, files);
            sndh = Sndh.linked(tool, call, read, report);
        }
        byte[] prg;
        try {
            prg = of(sndh, rows, asked, pal);
            if (ring != 0) {
                prg = filled(prg, sndh, ring);
            }
        } catch (IllegalArgumentException wrong) {
            throw tool.wrong(Tool.WRONG, String.valueOf(wrong.getMessage()));
        }
        made(report, sndh, prg, rows, asked);
        tool.report(Report.count(prg.length, "byte", "bytes") + ", "
                + (rows == 0 ? "until a key stops it" : Report.count(rows, "row", "rows")));
        Out.write(tool, prg);
    }

}
