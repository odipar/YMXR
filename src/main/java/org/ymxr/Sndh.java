package org.ymxr;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.dtx.Dtx;
import org.dtx.Table;
import org.jspecify.annotations.Nullable;
import org.ymxs.tool.Tool;

/**
 * An SNDH file made from tune files (doc/BINARIES.md 3). Any SNDH host can
 * play it, and {@link Prg} makes a program of it. The file has, in this
 * order: the three entries of an SNDH file, the tags, the player core, the
 * subtune table, the bound tunes ({@link Bound}), each at an even address,
 * and the workspace. The workspace is two bytes larger than needed, because
 * init rounds its address up to a multiple of four.
 *
 * <p>This is the descriptor of the core, with offsets from the first byte of
 * the core:
 *
 * <pre>
 *   offset  bytes  what it is
 *   0       12     three bra.w, to init, exit and play
 *   12      4      YMXS
 *   16      2      the version of the descriptor, 1
 *   18      2      the version of the bound tunes that the core reads
 *   20      2      YMXR_FIXED, the bytes of the workspace before the
 *                 state block
 *   22      2      flags: the features of the core, below
 *   24      2      the offset of the core's state byte
 *   26      2      the offset of the first handler, from which the reach
 *                 is measured
 *   28      4      the offset of the subtune table, written here
 *   32      4      the offset of the workspace, written here
 *   36      4      only with the lookup: the offset of the page area,
 *                 written here
 * </pre>
 */
final class Sndh {

    /** The highest number of subtunes, since the '##' tag has two digits. */
    static final int MAX_SUBTUNES = 99;

    /** The longest length in a TIME tag, which has a word for it. */
    static final int MAX_SECONDS = 65535;

    static final byte[] CORE_MAGIC = {'Y', 'M', 'X', 'S'};
    static final int CORE_MAGIC_AT = 12;
    static final int CORE_VERSION = 1;
    static final int CORE_VERSION_AT = 16;
    static final int CORE_READS_AT = 18;
    static final int CORE_FIXED_AT = 20;
    static final int CORE_FLAGS_AT = 22;
    static final int CORE_STATE_AT = 24;
    static final int CORE_HANDLERS_AT = 26;
    static final int CORE_TABLE_AT = 28;
    static final int CORE_WORK_AT = 32;
    static final int CORE_DESCRIPTOR = 36;

    /** The offset of the page area, in the descriptor of a core with the
     *  lookup (BINARIES.md 2.2, 3.1). It is 0 if the file does not have such
     *  an area. */
    static final int CORE_PAGES_AT = 36;

    /** The size of a page, and what the page area has more than its pages and
     *  tables: the pages of an effect begin at a fixed offset from a multiple
     *  of 256, for which up to 255 bytes are skipped (BINARIES.md 3.1). */
    static final int PAGE_BYTES = 256;
    static final int PAGE_SPAN = 255;

    /** How far a tick can read a page, with a displacement of a signed word
     *  (68k/player/lookup_ticks.S, LKEY). */
    static final int PAGE_REACH = 32767;

    /** Bit 0 of the flags: the core has the raster monitor
     *  (doc/performance.md). */
    static final int CORE_MONITOR = 1;

    /** Bit 1 of the flags: a tick does not lower the interrupt level and does
     *  not write an end of interrupt (YMXR_NEST=0 and YMXR_AEOI=1,
     *  doc/performance.md). */
    static final int CORE_LEAN = 2;

    /** Bit 2 of the flags: a tick reads its row relative to the program
     *  counter (YMXR_PCREL=1, doc/performance.md). This only reaches 32,767
     *  bytes, so all tunes of the file must be within that distance
     *  (BINARIES.md 5.5). */
    static final int CORE_PCREL = 4;

    /** Bit 3 of the flags: the core has the deferred start (YMXR_DEFER=1,
     *  doc/performance.md). A tune needs it if bit 4 of its effects used is
     *  set (SPEC.md 3.3). */
    static final int CORE_DEFER = 8;

    /**
     * Bit 4 of the flags: the core has the lookup (YMXR_MAP=1), for
     * transformations, cuts, copy from frame and pitch targets. It reads
     * bound tunes of versions 7 to 13 (SPEC.md 1.10, 1.11, 1.14, 3.3).
     */
    static final int CORE_MAP = 16;

    /** Bit 5 of the flags, which was only set in release 0.26.0, in a core
     *  that claims timers late (doc/history/lazy.md). In later releases it is
     *  0, and every core reads the claim list (doc/claims.md 4.4). */
    static final int CORE_LAZY = 32;

    /** Bit 6 of the flags: the core has callbacks (YMXR_CALLBACKS=1), with
     *  space for a jmp after the rte of each handler (BINARIES.md 2.11). */
    static final int CORE_CALLBACKS = 64;

    /** Bit 7 of the flags: the core prepares frames in a ring of slots
     *  (YMXR_BUFFERED=1). The host calls advance for this, and init returns
     *  its address (BINARIES.md 2.12). */
    static final int CORE_BUFFERED = 128;

    /** Where a buffered core records the size of its largest frame, a word.
     *  In a core with the lookup the offset of the page area is here, so
     *  there it is at 40. */
    static final int CORE_FRAME_AT = 36;

    /** That place for a core with these flags. */
    static int frameAt(int flags) {
        return (flags & CORE_MAP) != 0 ? CORE_FRAME_AT + 4 : CORE_FRAME_AT;
    }

    /** The value of G for a subtune with effects: the time in MFP cycles by
     *  which the start of play can move. It was measured over four frames
     *  with a host on the VBL or on Timer C (#473, decision 12). */
    static final int G_EFFECTS = 102;

    /** The value of G for a subtune with effects that also syncs a voice,
     *  measured in the same way. */
    static final int G_SYNCS = 506;

    /**
     * The value of G for a subtune, counted from 0, of the file whose core
     * begins at {@code core} (#473, decision 12). It is 0 without effects,
     * since the subtune then does not use a timer. The effects are bits 0 to
     * 3 of byte 8 of the bound tune, and the sync is bit 7 of byte 10.
     */
    static int g(byte[] bytes, int core, int subtune) {
        int table = core + Tune.getLong(bytes, core + CORE_TABLE_AT);
        int tune = core + Tune.getLong(bytes, table + 2 + 4 * subtune);
        if ((bytes[tune + 8] & 0x0F) == 0) {
            return 0;
        }
        return (bytes[tune + 10] & 0x80) != 0 ? G_SYNCS : G_EFFECTS;
    }

    /** The part of S, the size of a slot, for the start and the end of every
     *  slot (#473, decision 29): {@code SB_FRAME} of equates.S. */
    static final int SLOT_FRAME = 40;

    /** The smallest S, for the frame that ends a tune: {@code SB_END}. */
    static final int SLOT_END = 42;

    /** The part of S for the writes of a sync: {@code SB_SYNC}. */
    static final int SLOT_SYNC = 78;

    /** The part of S for a claim list with eight entries: {@code SB_CLAIMS}. */
    static final int SLOT_CLAIMS = 52;

    /** The part of S for the writes of copy from frame, on a core with the
     *  lookup: {@code FX_COPY}. */
    static final int SLOT_COPY = 244;

    /** The part of S for the tests of events near the start of a frame, if G
     *  is not 0: {@code FX_NEAR}. */
    static final int SLOT_NEAR = 48;

    /** The size of every slot in a buffered core with deferred starts: the
     *  header of 38 bytes, the row, with at most 54 columns, an event of 28
     *  bytes for each effect, and 68 bytes for the syncs and for the check of
     *  the register block (rows.S, sync.S). */
    static final int SLOT_ROWS = 38 + 54 + 4 * 28 + 68;

    /** The longest code of an effect in a slot, for the buffered cores whose
     *  slots have code, without the lookup. */
    private static final int[] LONGEST = {90, 90, 90, 90, 90, 90, 90, 90,
        100, 100, 100, 100, 100, 100, 100, 100};

    /** The same with the lookup, and ticks relative to the program counter. */
    private static final int[] LONGEST_MAP = {102, 102, 102, 102, 160, 160, 160, 160,
        112, 112, 112, 112, 170, 170, 170, 170};

    /** The same with the lookup, and ticks with an absolute address. */
    private static final int[] LONGEST_ABS_MAP = {108, 108, 108, 108, 178, 178, 178, 178,
        118, 118, 118, 118, 188, 188, 188, 188};

    /**
     * The longest code of an effect in a slot, for a buffered core with these
     * flags and without deferred starts. It is the table {@code ymxr_sbe} of
     * the core, with 16 words. The index has bits 0 to 2 for the deferred
     * start, the lookup and cuts, which are bits 4 to 6 of the effects used,
     * and bit 3 for a sync, which is bit 7 of byte 10. The raster monitor and
     * callbacks do not change the lengths.
     */
    static int[] longest(int flags) {
        if ((flags & CORE_MAP) == 0) {
            return LONGEST.clone();
        }
        return ((flags & CORE_PCREL) != 0 ? LONGEST_MAP : LONGEST_ABS_MAP).clone();
    }

    /**
     * S, the size of a slot of a subtune, for a buffered core with these
     * flags (#473, decision 29; BINARIES.md 2.12). {@code effects} is byte 8
     * of the bound tune, and {@code sync} is byte 10. On a core with deferred
     * starts it is {@link #SLOT_ROWS}. On another one it is the sum of the
     * parts above that the subtune needs, with the longest code for each of
     * its effects, and at least the size of the last frame. Init of the core
     * calculates the same (rows.S, buffer.S, ymxr_bslot).
     */
    static int slot(int flags, int effects, int sync, int g) {
        if ((flags & CORE_DEFER) != 0) {
            return SLOT_ROWS;
        }
        int i = (effects >> 4 & 7) + ((sync & 0x80) != 0 ? 8 : 0);
        int bytes = SLOT_FRAME + Integer.bitCount(effects & 0x0F) * longest(flags)[i];
        if ((sync & 0x80) != 0) {
            bytes += SLOT_SYNC;
        }
        if ((sync & 0x20) != 0) {
            bytes += SLOT_CLAIMS;
        }
        if ((flags & CORE_MAP) != 0 && (effects & 0x80) != 0) {
            bytes += SLOT_COPY;
        }
        if (g != 0) {
            bytes += SLOT_NEAR;
        }
        return Math.max(bytes, SLOT_END);
    }

    /** S of this tune in the two slots of the workspace, for which G is 0. */
    static int slot(int flags, TuneFile tune) {
        int sync = (Columns.syncs(tune.effects()) ? Bound.SYNC_MARK : 0)
                | (tune.claims().empty() ? 0 : Bound.CLAIM_MARK);
        return slot(flags, tune.effects() & 0xFF, sync, 0);
    }

    /** S of a subtune, counted from 0, of the file whose core begins at
     *  {@code core}, with the value of G that a program uses for it. */
    static int slot(byte[] bytes, int core, int subtune) {
        int table = core + Tune.getLong(bytes, core + CORE_TABLE_AT);
        int tune = core + Tune.getLong(bytes, table + 2 + 4 * subtune);
        return slot(Tune.getWord(bytes, core + CORE_FLAGS_AT), bytes[tune + 8] & 0xFF,
                bytes[tune + 10] & 0xFF, g(bytes, core, subtune));
    }

    /** The largest S of the subtunes of a file, from which a program
     *  calculates the size of its ring (BINARIES.md 4.11). */
    static int largestSlot(byte[] bytes, int core, int subtunes) {
        int largest = 0;
        for (int i = 0; i < subtunes; i++) {
            largest = Math.max(largest, slot(bytes, core, i));
        }
        return largest;
    }

    /** How far from the first handler a bound tune can end, if the ticks read
     *  relative to the program counter. */
    static final int PCREL_REACH = 32767;

    /** The first word of a bra.w. */
    static final int BRA_W = 0x6000;

    /** The number of bytes that the workspace has more than the player needs.
     *  The player uses it at a multiple of four, but an SNDH host only loads
     *  the file at an even address, so init can round the address up by two.
     */
    static final int WORK_ROUNDING = 2;

    /** The text of the CONV tag if the caller does not select one: the
     *  player, and the tool that writes its tune files. */
    static final String CONVERTER = "YMXR (ym-to-ymxr)";

    /** The timer of each effect, 0 to 3 for A to D. Effects 0 to 3 use Timers
     *  A, D, B and C. */
    private static final int[] TIMER_OF_EFFECT = {0, 3, 1, 2};

    /** The bit of Timer C in the byte of claimed timers, which has a bit for
     *  each of A to D. */
    static final int TIMER_C = 1 << 2;

    /** The two names of the clock tag, for Timer C and the VBL. */
    static final String TIMER_C_CLOCK = "TC";
    static final String VBL_CLOCK = "!V";

    /**
     * How the ticks of the core read a row (BINARIES.md 2.1). With
     * {@code CHOSEN}, a tool uses the program counter if all tunes are within
     * reach (BINARIES.md 5.5), and an absolute address if not. With
     * {@code PCREL}, tunes out of reach are an error. With {@code ABSOLUTE},
     * it is always an absolute address.
     */
    enum Ticks { CHOSEN, PCREL, ABSOLUTE }

    /** The clock that the caller selects for the tags: the one that follows
     *  from the tunes and the core, the VBL, or Timer C (tools.md 12.1). */
    enum Asked { CHOSEN, VBL, TIMER_C }

    /** The texts of the tags and the choice of the core. {@code composer} can
     *  be null, and so can {@code names}, which has a name for each subtune.
     *  If {@code converter} is null or blank, the CONV tag is
     *  {@link #CONVERTER}. {@code monitor}, {@code lean} and {@code ticks}
     *  select the core. With {@code link} it is linked with only the blocks
     *  that the set needs (doc/LINKER.md), with {@code callbacks} it has
     *  callbacks (BINARIES.md 2.11), and with {@code buffered} it has the
     *  ring of slots (BINARIES.md 2.12). {@code fill} selects the claims for
     *  the implicit timers (doc/claims.md 4.3). {@code program} selects an
     *  SNDH file for inside a program. That has a clock for each subtune
     *  (BINARIES.md 4.15), so subtunes with different rates can use Timer C
     *  for an effect. */
    record Options(String title, @Nullable String composer, @Nullable List<String> names,
            boolean monitor, boolean lean, Ticks ticks, Asked asked, boolean link,
            @Nullable String converter, Claims.Fill fill, boolean callbacks,
            boolean buffered, boolean program) {

        /** For an SNDH file that is not inside a program. */
        Options(String title, @Nullable String composer, @Nullable List<String> names,
                boolean monitor, boolean lean, Ticks ticks, Asked asked, boolean link,
                @Nullable String converter, Claims.Fill fill, boolean callbacks,
                boolean buffered) {
            this(title, composer, names, monitor, lean, ticks, asked, link, converter, fill,
                    callbacks, buffered, false);
        }

        /** Without the ring of slots. */
        Options(String title, @Nullable String composer, @Nullable List<String> names,
                boolean monitor, boolean lean, Ticks ticks, Asked asked, boolean link,
                @Nullable String converter, Claims.Fill fill, boolean callbacks) {
            this(title, composer, names, monitor, lean, ticks, asked, link, converter, fill,
                    callbacks, false);
        }

        /** The same without callbacks. */
        Options(String title, @Nullable String composer, @Nullable List<String> names,
                boolean monitor, boolean lean, Ticks ticks, Asked asked, boolean link,
                @Nullable String converter, Claims.Fill fill) {
            this(title, composer, names, monitor, lean, ticks, asked, link, converter, fill,
                    false);
        }

        /** The same without claims for the implicit timers, so init claims
         *  them. */
        Options(String title, @Nullable String composer, @Nullable List<String> names,
                boolean monitor, boolean lean, Ticks ticks, Asked asked, boolean link,
                @Nullable String converter) {
            this(title, composer, names, monitor, lean, ticks, asked, link, converter,
                    Claims.Fill.NONE);
        }

        /** The same with the default text of the CONV tag. */
        Options(String title, @Nullable String composer, @Nullable List<String> names,
                boolean monitor, boolean lean, Ticks ticks, Asked asked, boolean link) {
            this(title, composer, names, monitor, lean, ticks, asked, link, null);
        }

        /** The same with the complete core, not linked for the set. */
        Options(String title, @Nullable String composer, @Nullable List<String> names,
                boolean monitor, boolean lean, Ticks ticks, Asked asked) {
            this(title, composer, names, monitor, lean, ticks, asked, false);
        }

        /** The same with the ticks and the clock chosen by the tool. */
        Options(String title, @Nullable String composer, @Nullable List<String> names,
                boolean monitor, boolean lean) {
            this(title, composer, names, monitor, lean, Ticks.CHOSEN, Asked.CHOSEN);
        }

        /** The same with these ticks. */
        Options(String title, @Nullable String composer, @Nullable List<String> names,
                boolean monitor, boolean lean, Ticks ticks) {
            this(title, composer, names, monitor, lean, ticks, Asked.CHOSEN);
        }

        /** The text of the CONV tag before cleaning: that of the options, or
         *  {@link #CONVERTER} if it is null, or blank after cleaning. */
        String conv() {
            String named = converter();
            return named == null || TagText.clean(named).isBlank() ? CONVERTER : named;
        }

        /** The text of the COMM tag before cleaning, or null for a file
         *  without this tag: that of the options, if it is not blank after
         *  cleaning. */
        @Nullable String comm() {
            String made = composer();
            return made == null || TagText.clean(made).isBlank() ? null : made;
        }
    }

    private Sndh() {
    }

    /**
     * An SNDH file with these tune files as its subtunes, in this order. The
     * core has the deferred start or the lookup if a subtune needs it.
     */
    static byte[] of(List<byte[]> tuneFiles, Options options) {
        return build(null, tuneFiles, options);
    }

    /** The same with this core. */
    static byte[] of(byte[] core, List<byte[]> tuneFiles, Options options) {
        return build(core, tuneFiles, options);
    }

    private static byte[] build(byte @Nullable [] named, List<byte[]> tuneFiles,
                                Options options) {
        int n = tuneFiles.size();
        if (n == 0) {
            throw new IllegalArgumentException("no tune files: an SNDH file has one subtune"
                    + " at least");
        }
        if (n > MAX_SUBTUNES) {
            throw new IllegalArgumentException(n + " tune files: the '##' tag's two digits count"
                    + " at most " + MAX_SUBTUNES + " subtunes");
        }
        List<String> names = options.names();
        if (names != null && names.size() != n) {
            throw new IllegalArgumentException(names.size() + " names for " + n + " subtunes");
        }
        int[] frames = new int[n];
        int[] rates = new int[n];
        boolean mixed = false;
        int claimed = 0;
        boolean defers = false;
        boolean maps = false;
        List<TuneFile> read = new ArrayList<>();
        List<Claims> lists = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            TuneFile tune;
            try {
                tune = filled(TuneFile.read(tuneFiles.get(i)), options.fill());
            } catch (IllegalArgumentException wrong) {
                throw new IllegalArgumentException("subtune " + (i + 1) + ": "
                        + wrong.getMessage(), wrong);
            }
            lists.add(tune.claims());
            rates[i] = tune.frameRate();
            if (rates[i] == 0) {
                throw noRate(i);
            }
            mixed |= rates[i] != rates[0];
            read.add(tune);
            Table table = tune.table();
            frames[i] = table.repeat() < table.rows() ? 0 : table.rows();
            claimed |= claims(tune.effects());
            defers |= defers(tune);
            maps |= maps(tune);
        }
        if (options.buffered() && options.lean()) {
            throw new IllegalArgumentException(BUFFERED_LEAN);
        }
        checkVbl(options.asked(), n, rates[0], mixed);
        if (n > 1 && (mixed || rates[0] != 50) && !options.program()) {
            if ((claimed & TIMER_C) != 0) {
                throw new IllegalArgumentException("a set with a non-50 Hz subtune needs Timer C"
                        + " for playback and a subtune claims it for an effect");
            }
        }
        // The tunes are bound as a set, so tunes with the same kind of table
        // share one image, and the code of its reader is in the file once
        // (DTX abi.md 1, doc/BINARIES.md 1.4).
        int loops = named != null ? 0 : loops(options, defers, read);
        Bound.Set set = Bound.of(tuneFiles, lists, loops);
        int state = 0;
        for (byte[] b : set.tunes()) {
            state = Math.max(state, Tune.getLong(b, Bound.STATE_AT));
        }
        int rate = mixed ? mixedRate(rates) : rates[0];
        byte[] tags = tags(options, rate, n, frames, claimed, mixed ? rates : null);
        // The core is that of the caller, or the one that the options select.
        // The latter reads relative to the program counter, unless a tune is
        // out of reach (BINARIES.md 5.5).
        boolean pcrel = options.ticks() != Ticks.ABSOLUTE;
        byte[] core = named;
        if (core != null && options.ticks() == Ticks.CHOSEN) {
            // with a core of the caller, its flags mark the ticks that it has
            pcrel = (Tune.getWord(core, CORE_FLAGS_AT) & CORE_PCREL) != 0;
        }
        if (core == null) {
            core = chosen(options, pcrel, defers, maps, read, loops, true);
        }
        // A front writes the period of the subtune into the reader. Tunes
        // with different periods can then share one reader for each variant
        // and unit.
        Bound.Set one = Front.oneReader(set, tuneFiles);
        Front.Arrangement parts = place(core, set, one);
        if (pcrel && parts.after(core) > PCREL_REACH) {
            Front.Arrangement near = Front.roomed(core, one,
                    Binaries.carried(Binaries.FRONT.name()).length);
            if (near != null) {
                parts = near;
            } else if (named == null && options.ticks() == Ticks.CHOSEN) {
                pcrel = false;
                core = chosen(options, false, defers, maps, read, loops, true);
                parts = place(core, set, one);
            }
        }
        if (parts.front() > 0) {
            set = one;
        }
        checkCore(core, options.monitor(), options.lean(), pcrel, defers, maps,
                binds(tuneFiles));
        if (options.callbacks() && (Tune.getWord(core, CORE_FLAGS_AT) & CORE_CALLBACKS) == 0) {
            throw new IllegalArgumentException("the core's flags at " + CORE_FLAGS_AT + " read "
                    + Tune.getWord(core, CORE_FLAGS_AT) + ", and the callbacks asked for need"
                    + " bit 6 set");
        }
        if (options.buffered() && (Tune.getWord(core, CORE_FLAGS_AT) & CORE_BUFFERED) == 0) {
            throw new IllegalArgumentException("the core's flags at " + CORE_FLAGS_AT + " read "
                    + Tune.getWord(core, CORE_FLAGS_AT) + ", and the ring asked for needs"
                    + " bit 7 set");
        }
        if (pcrel) {
            // This core reads the rows of a source relative to the program
            // counter, so every source must end within reach of the handlers
            // (BINARIES.md 5.5).
            int last = parts.after(core);
            int handlers = Tune.getWord(core, CORE_HANDLERS_AT);
            if (last > PCREL_REACH && handlers == 0) {
                throw new IllegalArgumentException("the tunes end " + last + " bytes past the"
                        + " core's first byte, and a tick that reads a row through the program"
                        + " counter reaches " + PCREL_REACH);
            }
            if (last > PCREL_REACH) {
                throw new IllegalArgumentException("the tunes end " + last + " bytes past the"
                        + " core's first handler, at " + handlers + ", and a tick that reads a"
                        + " row through the program counter reaches " + PCREL_REACH);
            }
        }
        checkArea(core, set);
        int workspace = Tune.align(Tune.getWord(core, CORE_FIXED_AT) + state) + WORK_ROUNDING;
        byte[] clock = mixed ? Binaries.carried(Binaries.CLOCK.name()) : new byte[0];
        if (mixed) {
            Tune.putWord(clock, CLOCK_RATE_AT, rate);
        }
        return combine(core, set, tags, workspace, clock, parts);
    }

    /** The error for a subtune, counted from 0, with a rate of 0. */
    static IllegalArgumentException noRate(int subtune) {
        return new IllegalArgumentException("subtune " + (subtune + 1) + " plays at 0 Hz: an SNDH"
                + " file records a rate of 1 Hz or more");
    }

    /**
     * Tests that these parts of an SNDH file end at {@code end} or before it:
     * the subtune table, the first 24 bytes of each bound tune, its image
     * with the header of its table, and the workspace, the last part of the
     * file (BINARIES.md 2.6, 3.1). {@code core} is where the core begins. The
     * offsets do not have a sign, except that of an image.
     *
     * @throws ArrayIndexOutOfBoundsException if a part ends after {@code end}
     */
    static void inside(byte[] file, int core, long end) {
        part(core, CORE_DESCRIPTOR, end);
        int table = part(core + Layout.unsigned(file, core + CORE_TABLE_AT), 2, end);
        int subtunes = Tune.getWord(file, table);
        part(table, 2 + 4L * subtunes, end);
        long state = 0;
        for (int i = 0; i < subtunes; i++) {
            int tune = part(core + Layout.unsigned(file, table + 2 + 4 * i), Bound.INDEX_AT, end);
            int image = part((long) tune + Tune.getLong(file, tune + Bound.IMAGE_AT), 1, end);
            part(image + Layout.unsigned(file, tune + Bound.TABLE_AT), Dtx.HEADER, end);
            state = Math.max(state, Layout.unsigned(file, tune + Bound.STATE_AT));
        }
        part(core + Layout.unsigned(file, core + CORE_WORK_AT),
                (Tune.getWord(file, core + CORE_FIXED_AT) + state + 3 & ~3L) + WORK_ROUNDING,
                end);
    }

    /** {@code at}, if this number of bytes from there on ends at {@code end}
     *  or before it. */
    private static int part(long at, long bytes, long end) {
        if (at < 0 || at + bytes > end) {
            throw new ArrayIndexOutOfBoundsException();
        }
        return (int) at;
    }

    /** The layout of a set in which the subtunes stay where the file has
     *  them. A front is only used if with it the set needs fewer readers. */
    private static Front.Arrangement place(byte[] core, Bound.Set set, Bound.Set one) {
        return one.images().size() < set.images().size()
                ? Front.arranged(core, one, Binaries.carried(Binaries.FRONT.name()).length)
                : Front.arranged(core, set, 0);
    }

    /** The message for {@code -buffered} together with {@code -lean}. */
    static final String BUFFERED_LEAN = "-buffered is built without the lean"
            + " ticks: -lean names another core";

    /** Whether the tune needs a core with the deferred start. */
    static boolean defers(TuneFile tune) {
        return (tune.effects() & Columns.DEFERS) != 0;
    }

    /** Whether the tune needs a core with the lookup, which is also for cuts,
     *  copy from frame and pitch targets. */
    static boolean maps(TuneFile tune) {
        return (tune.effects() & (Columns.MAPS | Columns.CUTS | Columns.COPIES
                | Columns.PITCHES)) != 0;
    }

    /** Checks that the page area of the set fits within the reach of a page
     *  read.
     *
     *  @throws IllegalArgumentException if it does not fit, even with only
     *      the fallback pages */
    static void checkArea(byte[] core, Bound.Set set) {
        if (area(core, set) < 0) {
            int handlers = Tune.getWord(core, CORE_HANDLERS_AT);
            int least = 0;
            for (byte[] block : set.blocks()) {
                if (block.length > 0) {
                    least = Math.max(least, Bound.least(block, fallback(core)));
                }
            }
            throw new IllegalArgumentException("the page area ends "
                    + (even(core.length) + least - handlers) + " bytes past the core's first"
                    + " handler, at " + handlers + ", and a tick's page read reaches "
                    + PAGE_REACH);
        }
    }

    private static final int CLOCK_MAGIC = 0x594D5843; // YMXC
    private static final int CLOCK_MAGIC_AT = 12;
    private static final int CLOCK_CORE_AT = 16;
    static final int CLOCK_RATE_AT = 18;

    static boolean mixed(byte[] file, int at) {
        return at >= 0 && at <= file.length - CLOCK_RATE_AT - 2
                && Tune.getLong(file, at + CLOCK_MAGIC_AT) == CLOCK_MAGIC;
    }

    static int coreAt(byte[] file, int at) {
        return mixed(file, at) ? at + Tune.getWord(file, at + CLOCK_CORE_AT) : at;
    }

    static void checkVbl(Asked asked, int subtunes, int rate, boolean mixed) {
        if (asked == Asked.VBL && (mixed || (subtunes > 1 && rate != 50))) {
            throw new IllegalArgumentException("-vbl requires every subtune in a set"
                    + " to play at 50 Hz");
        }
    }

    /** The rate at which Timer C calls the clock entry for subtunes with
     *  different rates. If Timer C can exactly make a rate that is a multiple
     *  of all of them, it is that. Otherwise it is 200 or 400 calls a second,
     *  and the clock entry counts when each frame is due. */
    private static int mixedRate(int[] rates) {
        int fastest = Arrays.stream(rates).max().orElseThrow();
        if (fastest > Prg.MOST_TICKS) {
            throw new IllegalArgumentException("mixed-rate subtunes need rates at or below "
                    + Prg.MOST_TICKS + " Hz");
        }
        for (int rate = fastest; rate <= Prg.MOST_TICKS; rate++) {
            int candidate = rate;
            if (Arrays.stream(rates).allMatch(one -> candidate % one == 0)
                    && Prg.timer(rate).ticks() == rate && Prg.exact(Prg.timer(rate))) {
                return rate;
            }
        }
        return fastest <= Prg.OS_CLOCK.ticks() ? Prg.OS_CLOCK.ticks() : Prg.MOST_TICKS;
    }

    /** The effects with a handler for each row of a short loop in the core
     *  that {@link #chosen} returns for these tunes ({@link Loops#effects}).
     *  It is 0 for a complete core, and for one with deferred starts or with
     *  the ring, which does not have these handlers. */
    static int loops(Options options, boolean defers, List<TuneFile> tunes) {
        return options.link() && !defers && !options.buffered() ? Loops.effects(tunes) : 0;
    }

    /** The core that the options select, linked with only the blocks that the
     *  set needs, unless the caller selects the complete one (doc/LINKER.md).
     *  {@code loops} is the result of {@link #loops}. With {@code only} the
     *  core plays no other tunes than these, and its workspace is reduced to
     *  what they need. */
    static byte[] chosen(Options options, boolean pcrel, boolean defers, boolean maps,
                                 List<TuneFile> tunes, int loops, boolean only) {
        Binaries.Binary binary = Binaries.binary(options.monitor(), options.lean(), pcrel,
                defers, maps, options.callbacks(), options.buffered());
        byte[] core = Binaries.carried(binary.name());
        if (options.link() && Link.links(defers, maps)) {
            core = Link.link(core, Pieces.carried(binary),
                    Link.blocks(tunes, loops, options.buffered() && !defers),
                    only ? tunes : List.of());
        }
        return core;
    }

    /**
     * The size of the page area: the largest that a subtune needs, as far as
     * it fits within reach of the first handler ({@link Bound#area};
     * BINARIES.md 3.1, 5.6). It is 0 for a core without the lookup, and -1 if
     * not even the fallback pages of a subtune fit.
     */
    static int area(byte[] core, Bound.Set set) {
        if (core.length < CORE_PAGES_AT + 4
                || (Tune.getWord(core, CORE_FLAGS_AT) & CORE_MAP) == 0) {
            return 0;
        }
        int reach = reach(core);
        int most = 0;
        for (byte[] block : set.blocks()) {
            if (block.length > 0) {
                int one = Bound.area(block, reach, fallback(core));
                if (one < 0) {
                    return -1;
                }
                most = Math.max(most, one);
            }
        }
        return most;
    }

    /** How many bytes of the page area are within reach of the first handler
     *  of the core (BINARIES.md 5.6). */
    static int reach(byte[] core) {
        return PAGE_REACH - (even(core.length) - Tune.getWord(core, CORE_HANDLERS_AT));
    }

    /** The number of fallback pages for an effect: two for each bank of
     *  handlers (BINARIES.md 5.6). */
    static int fallback(byte[] core) {
        return (Tune.getWord(core, CORE_FLAGS_AT) & CORE_DEFER) != 0 ? 4 : 2;
    }

    /**
     * The end of the bound tunes with their sources, as the distance from the
     * first handler, which is the field at 26 of the core (BINARIES.md 2.1,
     * 3.1). The program counter of a tick is there or further on. In a core
     * without the lookup and without the ring this field is 0, and the
     * distance is from the first byte of the core.
     */
    static int tunesEnd(byte[] core, Bound.Set set, byte[] tags) {
        return Front.arranged(core, set, 0).after(core);
    }

    /** The version of these tune files as a set, which is also that of a
     *  multi file: 13 if a tune has a cut or a deferred start on a pitch
     *  source, otherwise 12 if a tune has a pitch block, 11 if a tune has cuts,
     *  10 if a tune has transformations, and otherwise 9. For a tune of version
     *  12 to 16, the effects used mark this (tools.md 11.1). */
    static int binds(List<byte[]> tuneFiles) {
        int most = Tune.UNMAPPED;
        for (byte[] tune : tuneFiles) {
            if (tune.length >= Tune.INDEX_AT) {
                int version = Tune.getWord(tune, 4);
                int pitches = (version >= Tune.PITCH ? Columns.PITCHES : 0)
                        | (version == Tune.PITCH_CUT ? Columns.PITCH_CUTS : 0);
                most = Math.max(most, Bound.layout(version, tune[8] & 0xFF | pitches));
            }
        }
        return most;
    }

    /**
     * Checks the descriptor of a core, that it can read tunes of this version,
     * and that it has the features that the caller selects. What it has is in
     * the flags of the core, and not in the name of the file.
     *
     * @throws IllegalArgumentException for a wrong descriptor, a version that
     *     the core cannot read, or a missing feature: raster monitor, lean
     *     ticks, deferred start or lookup
     */
    static void checkCore(byte[] core, boolean monitor, boolean lean, int binds) {
        checkCore(core, monitor, lean, false, binds);
    }

    static void checkCore(byte[] core, boolean monitor, boolean lean, boolean pcrel,
                          int binds) {
        checkCore(core, monitor, lean, pcrel, false, binds);
    }

    static void checkCore(byte[] core, boolean monitor, boolean lean, boolean pcrel,
                          boolean defers, int binds) {
        checkCore(core, monitor, lean, pcrel, defers, false, binds);
    }

    static void checkCore(byte[] core, boolean monitor, boolean lean, boolean pcrel,
                          boolean defers, boolean maps, int binds) {
        if (core.length < CORE_DESCRIPTOR || !Arrays.equals(CORE_MAGIC,
                Arrays.copyOfRange(core, CORE_MAGIC_AT, CORE_MAGIC_AT + 4))) {
            throw new IllegalArgumentException("not an SNDH core: no YMXS at " + CORE_MAGIC_AT);
        }
        int version = Tune.getWord(core, CORE_VERSION_AT);
        if (version != CORE_VERSION) {
            throw new IllegalArgumentException("the core's descriptor is version " + version
                    + ", and this writes " + CORE_VERSION);
        }
        int reads = Tune.getWord(core, CORE_READS_AT);
        if (reads < binds) {
            throw new IllegalArgumentException("the core reads bound tunes to version " + reads
                    + ", and this binds at " + binds);
        }
        int flags = Tune.getWord(core, CORE_FLAGS_AT);
        if (monitor && (flags & CORE_MONITOR) == 0) {
            throw new IllegalArgumentException("the core's flags at " + CORE_FLAGS_AT + " read "
                    + flags + ", and the raster monitor asked for needs bit 0 set");
        }
        if (lean && (flags & CORE_LEAN) == 0) {
            throw new IllegalArgumentException("the core's flags at " + CORE_FLAGS_AT + " read "
                    + flags + ", and the lean tick asked for needs bit 1 set");
        }
        if (pcrel && (flags & CORE_PCREL) == 0) {
            throw new IllegalArgumentException("the core's flags at " + CORE_FLAGS_AT + " read "
                    + flags + ", and the row read through the program counter asked for needs"
                    + " bit 2 set");
        }
        if (defers && (flags & CORE_DEFER) == 0) {
            throw new IllegalArgumentException("the core's flags at " + CORE_FLAGS_AT + " read "
                    + flags + ", and a subtune that defers a start needs bit 3 set");
        }
        if (maps && (flags & CORE_MAP) == 0) {
            throw new IllegalArgumentException("the core's flags at " + CORE_FLAGS_AT + " read "
                    + flags + ", and a subtune that maps a value, cuts a source, copies from"
                    + " frame or uses a pitch target needs bit 4 set");
        }
    }

    /** Why a program plays these tunes with lean ticks without {@code -lean},
     *  or "" if it does not (tools.md 13.1). One of them has a source on a
     *  pitch target, or one of them uses a timer and none uses two or more. A
     *  lean tick is 16 cycles shorter, and a pitch source has a tick for each
     *  row of its wave. For tunes without effects the lean core is a little
     *  larger. An error in a tune file is for {@link #of}, which reads all of
     *  it. */
    static String leanBy(List<byte[]> tuneFiles) {
        int most = 0;
        for (byte[] tune : tuneFiles) {
            if (tune.length <= Tune.EFFECTS_AT) {
                continue;
            }
            int version = Tune.getWord(tune, 4);
            if (version == Tune.PITCH || version == Tune.PITCH_CUT) {
                return "a tune has a source on a pitch target";
            }
            most = Math.max(most, Integer.bitCount(tune[Tune.EFFECTS_AT] & 0x0F));
        }
        return most == 1 ? "a tune uses one timer at most" : "";
    }

    /** The timers of a tune with these effects, a bit for each of A to D. */
    static int claims(int effects) {
        int claimed = 0;
        for (int i = 0; i < TIMER_OF_EFFECT.length; i++) {
            if ((effects & 1 << i) != 0) {
                claimed |= 1 << TIMER_OF_EFFECT[i];
            }
        }
        return claimed;
    }

    /** The text of the FLAG tag: '~', a letter a to d for each timer, and y
     *  for the YM2149. */
    static String flag(int claimed) {
        StringBuilder text = new StringBuilder("~");
        for (int timer = 0; timer < 4; timer++) {
            if ((claimed & 1 << timer) != 0) {
                text.append((char) ('a' + timer));
            }
        }
        return text.append('y').toString();
    }

    /** The clock tag, which sets when the host calls play (BINARIES.md 5.4).
     *  It is Timer C, 'TC' and the rate, unless the tunes use Timer C or the
     *  caller selects the VBL. Then it is the VBL, '!V' and the rate.
     *
     *  @throws IllegalArgumentException if the caller selects Timer C and the
     *      tunes use it */
    static String clock(int claimed, int rate, Asked asked) {
        if ((claimed & TIMER_C) != 0) {
            if (asked == Asked.TIMER_C) {
                throw new IllegalArgumentException("the set claims Timer C and the clock"
                        + " asked for is Timer C: the player's handler has that timer");
            }
            return VBL_CLOCK + rate;
        }
        return (asked == Asked.VBL ? VBL_CLOCK : TIMER_C_CLOCK) + rate;
    }

    /**
     * The tags, from 'SNDH' to 'HDNS'. They are TITL, COMM if there is a
     * composer, CONV, '##' with two digits, the clock tag with the rate, FLAG,
     * FRMS with a long for each subtune, '!#SN' if the subtunes have names,
     * and TIME with a word for each subtune. '!#SN' has a word for each
     * subtune, the offset of its name from the start of the tag, and then the
     * names. A text ends with a zero byte, and FRMS, TIME and HDNS are at even
     * addresses. '##' comes before FRMS, the names and TIME, because a reader
     * needs the number of subtunes to find the length of these.
     */
    static byte[] tags(Options options, int rate, int n, int[] frames, int claimed) {
        return tags(options, rate, n, frames, claimed, null);
    }

    private static byte[] tags(Options options, int rate, int n, int[] frames, int claimed,
                               int @Nullable [] rates) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        text(out, "SNDH");
        tag(out, "TITL", TagText.clean(named(options.title())));
        String composer = options.comm();
        if (composer != null) {
            tag(out, "COMM", TagText.clean(composer));
        }
        tag(out, "CONV", TagText.clean(options.conv()));
        tag(out, String.format(Locale.ROOT, "##%02d", n), "");
        Asked clock = rates == null || (claimed & TIMER_C) != 0 ? options.asked() : Asked.TIMER_C;
        tag(out, clock(claimed, rate, clock), "");
        tag(out, "FLAG", flag(claimed));
        pad(out);
        text(out, "FRMS");
        for (int i = 0; i < n; i++) {
            long calls = rates == null ? frames[i]
                    : ((long) frames[i] * rate + rates[i] - 1) / rates[i];
            if (calls > 0xFFFFFFFFL) {
                throw new IllegalArgumentException("subtune " + (i + 1)
                        + " exceeds the FRMS callback count");
            }
            int f = (int) calls;
            out.write(f >>> 24);
            out.write(f >>> 16);
            out.write(f >>> 8);
            out.write(f);
        }
        List<String> names = options.names();
        if (names != null) {
            text(out, "!#SN");
            int at = 4 + 2 * n;
            for (String name : names) {
                out.write(at >> 8);
                out.write(at);
                at += TagText.clean(named(name)).length() + 1;
            }
            for (String name : names) {
                text(out, TagText.clean(named(name)));
                out.write(0);
            }
        }
        pad(out);
        text(out, "TIME");
        for (int i = 0; i < n; i++) {
            int s = seconds(frames[i], rates == null ? rate : rates[i]);
            out.write(s >>> 8);
            out.write(s);
        }
        text(out, "HDNS");
        return out.toByteArray();
    }

    /**
     * The length of this many frames in seconds, rounded up, and at most
     * {@link #MAX_SECONDS}. A tune that repeats has 0 frames here, and so 0
     * seconds. A tune that plays once has at least 1.
     */
    static int seconds(int frames, int rate) {
        return (int) Math.min(((long) frames + rate - 1) / rate, MAX_SECONDS);
    }

    /**
     * The complete file from its parts: the entries, the tags, the core with
     * its offsets, the subtune table, the bound tunes, each at an even
     * address, and a workspace of zeros. An entry is a bra.w to the same
     * entry of the core, so all three have the same displacement, the size of
     * the header minus 2.
     */
    static byte[] combine(byte[] core, List<byte[]> tunes, byte[] tags, int workspace) {
        return combine(core, new Bound.Set(List.of(), List.of(), tunes,
                new int[tunes.size()], new int[tunes.size()],
                Collections.nCopies(tunes.size(), new byte[0])), tags, workspace);
    }

    /**
     * The same for a set with shared images: after the core comes the page
     * area, and after the bound tunes come the shared sources, the images and
     * the transformation blocks. The offsets of the image and the
     * transformation block in each bound tune are written here, relative to
     * that tune. A tune without a shared image has its image and
     * transformation block in its bound tune.
     */
    static byte[] combine(byte[] core, Bound.Set set, byte[] tags, int workspace) {
        return combine(core, set, tags, workspace, new byte[0],
                Front.arranged(core, set, 0));
    }

    private static byte[] combine(byte[] core, Bound.Set set, byte[] tags, int workspace,
                                  byte[] clock, Front.Arrangement parts) {
        List<byte[]> tunes = set.tunes();
        int entries = even(12 + tags.length);
        int header = entries + clock.length;
        // Without the clock code the play entry branches over the front (below).
        int farthest = entries - 2 + (clock.length > 0 ? 0 : parts.front());
        if (farthest > Short.MAX_VALUE) {
            throw new IllegalArgumentException((entries - 2 > Short.MAX_VALUE
                    ? "the tag block is " + tags.length + " bytes"
                    : "the play entry branches " + farthest
                            + " bytes, over the tag block and the front")
                    + ", and a bra.w reaches " + Short.MAX_VALUE);
        }
        int n = tunes.size();
        // The page area is directly after the core, within reach of the
        // lookup handlers, which are the last part of the core. After it come
        // the bound tunes, each at an even address (BINARIES.md 5.1), and the
        // shared sources. The images are not between them, because ticks that
        // read relative to the program counter only reach 32,767 bytes
        // (68k/player/switches.S, YMXR_PCREL; BINARIES.md 3.1).
        int at = parts.end();
        // Then the images, each at a multiple of four. All tunes with the
        // same kind of table use the same image, so the code of its reader is
        // there once (DTX abi.md 1).
        int[] imageAt = new int[set.images().size()];
        for (int i = 0; i < imageAt.length; i++) {
            at = Tune.align(at);
            imageAt[i] = at;
            at += set.images().get(i).length;
        }
        // Then the transformation blocks, which only frames read. Each
        // different transformation is there once.
        int[] blockAt = new int[n];
        Bound.Transformations transformations = Bound.transformations(set.blocks());
        int transformationsAt = 0;
        if (transformations.bytes().length > 0) {
            transformationsAt = Tune.align(at);
            for (int i = 0; i < n; i++) {
                if (transformations.at()[i] >= 0) {
                    blockAt[i] = transformationsAt + transformations.at()[i];
                }
            }
            at = transformationsAt + transformations.bytes().length;
        }
        int workAt = even(at);
        byte[] file = new byte[header + workAt + workspace];
        for (int entry = 0; entry < 12; entry += 4) {
            Tune.putWord(file, entry, BRA_W);
            Tune.putWord(file, entry + 2, entries - 2);
        }
        System.arraycopy(tags, 0, file, 12, tags.length);
        System.arraycopy(clock, 0, file, entries, clock.length);
        int front = parts.front();
        if (front > 0) {
            byte[] behind = Front.with(core);
            System.arraycopy(behind, 0, file, header, behind.length);
            // The core only sees a table of one subtune. This table is in the
            // front, and init writes its entry.
            Tune.putLong(file, header + front + CORE_TABLE_AT, Front.TABLE_AT - front);
            Tune.putLong(file, header + front + CORE_WORK_AT, workAt - front);
            if (parts.area() > 0) {
                Tune.putLong(file, header + front + CORE_PAGES_AT, parts.pages() - front);
            }
            Tune.putLong(file, header + Front.ROOM_AT, parts.room());
            // The play entry of the file branches directly to that of the
            // core, past the front, so a call costs the same as without one.
            int play = 8;
            if (clock.length > 0) {
                play = entries + CLOCK_RATE_AT + 2;
                while (Tune.getWord(file, play) != BRA_W
                        || play + 2 + Tune.getWord(file, play + 2) != header + 8) {
                    play += 2;
                }
            }
            Tune.putWord(file, play + 2, header + front + 8 - play - 2);
        } else {
            System.arraycopy(core, 0, file, header, core.length);
        }
        Tune.putLong(file, header + CORE_TABLE_AT, parts.table());
        Tune.putLong(file, header + CORE_WORK_AT, workAt);
        if (parts.area() > 0) {
            Tune.putLong(file, header + CORE_PAGES_AT, parts.pages());
        }
        Tune.putWord(file, header + parts.table(), n);
        List<ByteBuffer> shared = set.sources().tables();
        for (int i = 0; i < shared.size(); i++) {
            ByteBuffer source = shared.get(i);
            source.get(source.position(), file, header + parts.tables()[i],
                    source.remaining());
        }
        System.arraycopy(transformations.bytes(), 0, file, header + transformationsAt,
                transformations.bytes().length);
        for (int i = 0; i < imageAt.length; i++) {
            System.arraycopy(set.images().get(i), 0, file, header + imageAt[i],
                    set.images().get(i).length);
        }
        for (int i = 0; i < n; i++) {
            int offset = parts.tunes()[i];
            Tune.putLong(file, header + parts.table() + 2 + 4 * i, offset);
            int tune = header + offset;
            System.arraycopy(tunes.get(i), 0, file, tune, set.tuneBytes(i));
            int entry = tune + Bound.indexAt(Tune.getWord(file, tune + 4));
            for (int source : set.sources().of(i)) {
                int counted = Tune.getLong(file, entry) & Tune.COUNTED;
                Tune.putLong(file, entry, (parts.tables()[source] - offset) | counted);
                entry += 4;
            }
            if (imageAt.length > 0) {
                // the offset of the image, from the first byte of the bound
                // tune
                Tune.putLong(file, tune + Bound.IMAGE_AT, imageAt[set.image()[i]] - offset);
            }
            if (blockAt[i] > 0) {
                Tune.putLong(file, tune + Bound.TRANSFORMATIONS_AT, blockAt[i] - offset);
            }
            if (front > 0) {
                Tune.putWord(file, tune - Front.WORDS, set.periods()[i]);
                Tune.putWord(file, tune - 2, parts.copied()[i]
                        ? Tune.align(set.tuneBytes(i)) / 4 : 0);
            }
        }
        return file;
    }

    static int even(int at) {
        return at + (at & 1);
    }

    /** Writes a tag with a text: the name, the text and a zero byte. */
    private static void tag(ByteArrayOutputStream out, String name, String text) {
        text(out, name);
        text(out, text);
        out.write(0);
    }

    private static void text(ByteArrayOutputStream out, String text) {
        out.writeBytes(text.getBytes(StandardCharsets.ISO_8859_1));
    }

    /** Writes a zero byte if the length is odd. */
    private static void pad(ByteArrayOutputStream out) {
        if ((out.size() & 1) != 0) {
            out.write(0);
        }
    }

    /** The title or the name of a subtune in a tag, before cleaning: this
     *  text, or {@code (untitled)} if it is blank after cleaning (BINARIES.md
     *  3.2). */
    static String named(String text) {
        return TagText.clean(text).isBlank() ? "(untitled)" : text;
    }

    /** The text of {@code -t}, {@code -c} or {@code -w} without the white
     *  space around it, or null for a blank one, which counts as absent
     *  (tools.md 12.1). */
    static @Nullable String tagText(@Nullable String said) {
        return said == null || said.isBlank() ? null : said.strip();
    }

    /** The flag for a complete core, in the four tools that write SNDH files
     *  or programs. By default the core is linked. */
    static final String[] LINKS = {"-carried"};

    /** The flags for the claims of the implicit timers (doc/claims.md 4.3),
     *  in the tools that write SNDH files and programs: {@code -lazy}, and
     *  {@code -restoreG} with an optional number of frames. */
    static final String[] FILLS = {"-lazy", "-restore"};

    /** The flag for restores, without its number. */
    private static final String RESTORE = "-restore";

    /** Whether this is {@code -restoreG}, and not another flag that begins
     *  with {@code -r}. */
    static boolean restores(String flag) {
        return flag.startsWith(RESTORE);
    }

    /** The flag for a core with the raster monitor. */
    static final String RASTER = "-raster";

    /** Whether this is {@code -rROWS}, and not {@code -restoreG} or
     *  {@link #RASTER}. */
    static boolean countsRows(String flag) {
        return flag.startsWith("-r") && !restores(flag) && !flag.equals(RASTER);
    }

    /** The claims that the flags select: {@code -lazy}, and
     *  {@code -restoreG}, with {@link Claims.Fill#GAP} frames if there is no
     *  number. */
    static Claims.Fill fill(Tool tool, List<String> flags) {
        boolean lazy = false;
        int gap = -1;
        for (String flag : flags) {
            if (flag.equals("-lazy")) {
                lazy = true;
            } else if (restores(flag)) {
                String g = flag.substring(RESTORE.length());
                if (g.isEmpty()) {
                    gap = Claims.Fill.GAP;
                } else if (g.length() <= 9 && g.chars().allMatch(c -> c >= '0' && c <= '9')) {
                    gap = Integer.parseInt(g);
                } else {
                    throw tool.usage("not a gap of frames: " + flag);
                }
            }
        }
        return new Claims.Fill(lazy, gap);
    }

    /** The tune with claims added for its implicit timers, as {@code fill}
     *  selects them (doc/claims.md 4.3). */
    static TuneFile filled(TuneFile tune, Claims.Fill fill) {
        return fill.any() ? tune.withClaims(Claims.fill(tune.claims(), tune.table(),
                tune.effects(), fill)) : tune;
    }

    /** Two lists of flags as one. */
    static String[] read(String[] some, String[] more) {
        String[] all = Arrays.copyOf(some, some.length + more.length);
        System.arraycopy(more, 0, all, some.length, more.length);
        return all;
    }

    /**
     * {@code ymxr-sndh}: reads tune files and multi files (doc/BINARIES.md
     * 0), from the files in the call or from standard input, and writes an
     * SNDH file to standard output. The tunes of a multi file become subtunes
     * 1 and up, with the names in that file.
     *
     * <p>The title is the name of the first tune, or that of {@code -tTITLE}.
     * The CONV tag is {@link #CONVERTER}, or the text of {@code -wWRITER}.
     *
     * <p>These flags select the core, and can be combined: {@code -lean} for
     * lean ticks, which do not lower the interrupt level and do not write an
     * end of interrupt, {@code -raster} for the raster monitor, and
     * {@code -pcrel} for ticks that read relative to the program counter
     * (BINARIES.md 5.5). By default the core is linked with only the blocks
     * that the subtunes need (doc/LINKER.md), and with {@code -carried} it is
     * complete.
     *
     * <p>{@code -lazy} claims each implicit timer just before the first row
     * that uses it, and {@code -restoreG} restores it after a Stop if the
     * effect is then idle for at least G frames, or 50 without a number
     * (doc/claims.md 4.3). {@code -host} writes a host player instead of an
     * SNDH file ({@link Host}), with {@code -useFILE} for tunes that have
     * tables in a resident bank. {@code -bankN} writes such a bank ({@link
     * Bank}).
     */
    public static void main(String[] args) {
        Help.of("ymxr-sndh", args);
        List<String> flags = new ArrayList<>(Arrays.asList(args));
        Tool tool = Tool.of("ymxr-sndh", flags,
                read(read(read(read(read(Ymxs.TAGS, LINKS), FILLS), Host.FLAG), Bank.FLAG),
                        Bank.USE));
        List<String> files = Ymxs.files(flags);
        Ymxs.only(tool, flags, Ymxs.TAGS, LINKS, FILLS, Host.FLAG, Bank.FLAG, Bank.USE);
        int least = Bank.least(tool, flags);
        boolean host = Host.asked(tool, flags);
        Call call = call(tool, flags);
        @Nullable Bank bank = Bank.used(tool, flags, host);
        Report report = new Report(tool.reports());
        String instead = host || least > 0 ? Ymxs.TO_TUNE : "ymxs-to-sndh reads it";
        Tunes read = files.isEmpty() ? tunes(tool, tool.bytes(), instead)
                : tunes(tool, files, instead);
        if (least > 0) {
            byte[] made = Bank.made(tool, read.tunes(), least, report);
            tool.report(Report.count(made.length, "byte", "bytes") + ", for "
                    + Report.count(read.tunes().size(), "tune", "tunes"));
            Out.write(tool, made);
            return;
        }
        if (host) {
            byte[] player = Host.made(tool, call, read.tunes(), bank, report);
            tool.report(Report.count(player.length, "byte", "bytes") + ", for "
                    + Report.count(read.tunes().size(), "tune", "tunes"));
            Out.write(tool, player);
            return;
        }
        byte[] sndh = linked(tool, call, read, report, false);
        Ticked.print("ymxr-sndh", Ticked.warnings(sndh, null));
        tool.report(Report.count(sndh.length, "byte", "bytes") + ", "
                + Report.count(read.tunes().size(), "subtune", "subtunes"));
        Out.write(tool, sndh);
    }

    /** The flags of {@code ymxr-sndh}, which {@code ymxr-prg} also has for a
     *  tune file or a multi file: the texts of the tags, or null, the choice
     *  of the core, the clock, and the claims for the implicit timers. */
    record Call(@Nullable String title, @Nullable String composer, @Nullable String writer,
                boolean monitor, boolean lean, Ticks ticks, Asked asked, boolean link,
                Claims.Fill fill, boolean callbacks, boolean buffered) {
    }

    /** Reads the flags of {@code ymxr-sndh}. The caller has already checked
     *  that its tool has them. */
    static Call call(Tool tool, List<String> flags) {
        @Nullable String title = null;
        @Nullable String composer = null;
        @Nullable String writer = null;
        boolean monitor = false;
        boolean lean = false;
        boolean callbacks = false;
        boolean buffered = false;
        boolean link = true;
        Claims.Fill fill = fill(tool, flags);
        Asked asked = Ymxs.asked(tool, flags);
        Ticks ticks = Ticks.CHOSEN;
        for (String flag : flags) {
            if (flag.equals(RASTER)) {
                monitor = true;
            } else if (flag.equals("-lean")) {
                lean = true;
            } else if (flag.equals("-lazy") || restores(flag)) {
                // the claims, already read by fill
                continue;
            } else if (flag.equals("-pcrel")) {
                ticks = Ticks.PCREL;
            } else if (flag.equals("-abs")) {
                ticks = Ticks.ABSOLUTE;
            } else if (flag.equals("-carried")) {
                link = false;
            } else if (flag.equals("-callbacks")) {
                callbacks = true;
            } else if (flag.equals("-buffered") || flag.startsWith("-fill")) {
                // -fill of ymxr-prg fills a ring, so it needs a buffered core
                buffered = true;
            } else if (flag.startsWith("-copies") || flag.startsWith("-cap")
                    || flag.startsWith(Ymxs.Packing.PERIOD)) {
                throw tool.usage("not a flag of the tool: " + flag
                        + "; a tune file is packed already");
            } else if (flag.equals("-vbl") || flag.equals("-tc") || flag.equals("-pal")
                    || flag.startsWith("-r")) {
                // the clock, already read by Ymxs.asked, and the flags that
                // only ymxr-prg has, which it reads itself
                continue;
            } else if (flag.startsWith("-t")) {
                title = flag.substring(2);
            } else if (flag.startsWith("-c")) {
                composer = flag.substring(2);
            } else if (flag.startsWith("-w")) {
                writer = flag.substring(2);
            }
        }
        return new Call(tagText(title), tagText(composer), tagText(writer), monitor, lean, ticks,
                asked, link, fill, callbacks, buffered);
    }

    /** The subtunes of the input files, each with its name. */
    record Tunes(List<byte[]> tunes, List<String> names) {
    }

    /** Whether this is a tune file or a multi file, from its first bytes. */
    static boolean tunes(byte[] file) {
        return Multi.is(file) || file.length >= 4
                && new String(file, 0, 4, StandardCharsets.ISO_8859_1).equals("YMXR");
    }

    /** The subtunes of the file on standard input: that of a tune file,
     *  without a name, or those of a multi file, with their names. For a
     *  YMXS structure see {@link Ymxs#noStructure}. */
    static Tunes tunes(Tool tool, byte[] file, String instead) {
        Ymxs.noStructure(tool, "", file, instead);
        if (!Multi.is(file)) {
            return new Tunes(List.of(file), List.of(""));
        }
        try {
            Multi.Read read = Multi.read(file);
            return new Tunes(read.tunes(), read.names());
        } catch (IllegalArgumentException wrong) {
            throw tool.wrong(Tool.WRONG, String.valueOf(wrong.getMessage()));
        }
    }

    /** The subtunes of these files, in order. The name of a tune file is the
     *  one in it, or else the name of the file without its extension, as in
     *  {@code ymxr-multi}. A multi file has the names of its tunes. If a file
     *  cannot be read the exit code is 2, and for a multi file with an error
     *  it is 1, with the name of the file before the message. For a YMXS
     *  structure see {@link Ymxs#noStructure}. */
    static Tunes tunes(Tool tool, List<String> files, String instead) {
        List<byte[]> tunes = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (String name : files) {
            byte[] file;
            try {
                file = java.nio.file.Files.readAllBytes(java.nio.file.Path.of(name));
            } catch (java.io.IOException failed) {
                throw tool.wrong(Tool.FAILED, "cannot read " + name + ": "
                        + Ymxs.reason(failed));
            }
            Ymxs.noStructure(tool, name, file, instead);
            if (Multi.is(file)) {
                try {
                    Multi.Read read = Multi.read(file);
                    tunes.addAll(read.tunes());
                    names.addAll(read.names());
                } catch (IllegalArgumentException wrong) {
                    throw tool.wrong(Tool.WRONG, name + ": " + wrong.getMessage());
                }
            } else {
                String recorded = Tune.name(file);
                tunes.add(file);
                names.add(!recorded.isEmpty() ? recorded : Multi.stem(name));
            }
        }
        return new Tunes(tunes, names);
    }

    /** The SNDH file for these subtunes and flags, with a report. The title
     *  is that of {@code -t}, or else the name of the first subtune. The
     *  subtunes only get names if there are several. If the file is for a
     *  {@code program}, the tunes can select the lean ticks (leanBy). */
    static byte[] linked(Tool tool, Call call, Tunes read, Report report, boolean program) {
        List<byte[]> tunes = read.tunes();
        List<String> names = read.names();
        String title = call.title();
        if (title == null) {
            title = names.get(0).isBlank() ? "(untitled)" : names.get(0);
        }
        boolean lean = call.lean() || program && !call.buffered() && !leanBy(tunes).isEmpty();
        Options options = new Options(title, call.composer(),
                tunes.size() > 1 ? names : null, call.monitor(), lean, call.ticks(),
                call.asked(), call.link(), call.writer(), call.fill(), call.callbacks(),
                call.buffered(), program);
        byte[] sndh;
        try {
            sndh = of(tunes, options);
        } catch (IllegalArgumentException wrong) {
            throw tool.wrong(Tool.WRONG, String.valueOf(wrong.getMessage()));
        }
        Ticked.print(program ? "ymxr-prg" : "ymxr-sndh", TagText.warnings(options));
        made(report, options, call.lean(), names, tunes, sndh);
        return sndh;
    }

    /** The name of subtune {@code i} in the report. A blank one is
     *  {@code the tune} in a file with one subtune, and otherwise
     *  {@code subtune N}, with N from 1. */
    private static String called(List<String> names, int i) {
        if (!names.get(i).isBlank()) {
            return names.get(i);
        }
        return names.size() == 1 ? "the tune" : "subtune " + (i + 1);
    }

    /** Reports what is in the file: the core, by its flags, the tags, the
     *  bound tune of each subtune, and the workspace. {@code asked} is whether
     *  the call has {@code -lean}. */
    private static void made(Report report, Options options, boolean asked, List<String> names,
                             List<byte[]> tunes, byte[] sndh) {
        if (!report.says()) {
            return;
        }
        int at = coreAt(sndh, even(Tune.getWord(sndh, 2) + 2));
        int flags = Tune.getWord(sndh, at + CORE_FLAGS_AT);
        boolean monitor = (flags & CORE_MONITOR) != 0;
        boolean lean = (flags & CORE_LEAN) != 0;
        boolean pcrel = (flags & CORE_PCREL) != 0;
        boolean defer = (flags & CORE_DEFER) != 0;
        boolean map = (flags & CORE_MAP) != 0;
        boolean callbacks = (flags & CORE_CALLBACKS) != 0;
        boolean buffered = (flags & CORE_BUFFERED) != 0;
        Binaries.Binary binary = Binaries.binary(monitor, lean, pcrel, defer, map, callbacks,
                buffered);
        int carried = Binaries.core(monitor, lean, pcrel, defer, map, callbacks, buffered).length;
        int core = carried;
        List<TuneFile> read = new ArrayList<>();
        List<Claims> lists = new ArrayList<>();
        for (byte[] tune : tunes) {
            read.add(filled(TuneFile.read(tune), options.fill()));
            lists.add(read.get(read.size() - 1).claims());
        }
        int loops = loops(options, defer, read);
        if (options.link() && Link.links(defer, map)) {
            Pieces table = Pieces.carried(binary);
            Set<String> blocks = Link.blocks(read, loops,
                    options.buffered() && !defer);
            core = Link.link(Binaries.carried(binary.name()), table, blocks).length;
            List<String> out = Link.leftOut(table, blocks);
            report.say("the core: " + binary.name() + " linked for the set, "
                    + Report.count(core, "byte", "bytes") + " of " + carried
                    + (out.isEmpty() ? ", every block kept"
                    : ", the blocks left out: " + String.join(", ", out)));
        } else {
            report.say("the core: " + binary.name() + ", "
                    + Report.count(core, "byte", "bytes"));
        }
        List<String> switches = new ArrayList<>();
        if (monitor) {
            switches.add("-raster, the raster monitor in");
        }
        if (lean) {
            switches.add((asked ? "-lean, " : "") + "ticks that neither drop the interrupt"
                    + " level nor write an end of interrupt"
                    + (asked ? "" : ": " + leanBy(tunes)));
        }
        if (pcrel) {
            switches.add("ticks that read a row through the program counter");
        } else if (options.ticks() == Ticks.CHOSEN) {
            switches.add("ticks that read a row through an absolute address: the tunes end"
                    + " past the " + PCREL_REACH + " bytes a displacement reaches");
        } else {
            switches.add("-abs, ticks that read a row through an absolute address");
        }
        if (defer) {
            switches.add("the deferred start in: a subtune defers a start");
        }
        if (map) {
            switches.add("the lookup in: a subtune maps a value, cuts a source, copies from"
                    + " frame or uses a pitch target");
        }
        if (loops != 0) {
            List<String> timers = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                if ((loops & 1 << i) != 0) {
                    timers.add("Timer " + Ticked.TIMER[i]);
                }
            }
            switches.add("a handler for each row of the short loops on "
                    + String.join(", ", timers));
        }
        if (callbacks) {
            switches.add("-callbacks, the room after each handler's rte for a jmp to a"
                    + " host's callback");
        }
        if (buffered) {
            switches.add("-buffered, the ring the advance fills ahead of play, slots of "
                    + Report.count(Tune.getWord(sndh, at + frameAt(flags)), "byte", "bytes")
                    + " at most");
        }
        if (options.fill().lazy()) {
            switches.add("-lazy, each implicit timer claimed in the call before the first"
                    + " row that runs its effect");
        }
        if (options.fill().gap() >= 0) {
            switches.add("-restore" + options.fill().gap() + ", each implicit timer restored"
                    + " at a Stop followed by " + Report.count(options.fill().gap(), "frame",
                    "frames") + " or more before its effect runs again");
        }
        report.row("the switches", switches.isEmpty() ? "none, the plain core"
                : String.join("; ", switches));
        Prg.Tags tags = Prg.tags(sndh);
        report.say("the tags: TITL " + named(options.title())
                + (options.comm() == null ? "" : ", COMM " + options.comm())
                + ", CONV " + options.conv() + ", " + tags.clock() + tags.rate() + ", FLAG ~" + tags.flag()
                + (options.names() == null ? ""
                : ", !#SN with " + Report.count(options.names().size(), "name", "names")));
        Bound.Set set = Bound.of(tunes, lists, loops);
        int front = Front.core(sndh, at) - at;
        if (front > 0) {
            set = Front.oneReader(set, tunes);
            report.say("the front: " + Report.count(front, "byte", "bytes") + ", which writes"
                    + " the period of the subtune into its reader at init");
            int room = Front.room(sndh, at);
            if (room > 0) {
                List<String> copied = new ArrayList<>();
                for (int i = 0; i < tunes.size(); i++) {
                    if (Front.copied(sndh, at, i)) {
                        copied.add(called(names, i));
                    }
                }
                report.row("the room", Report.count(at + Tune.getLong(sndh, at + CORE_TABLE_AT)
                        - room, "byte", "bytes") + " within the reach of the ticks, into which"
                        + " init copies " + String.join(", ", copied));
            }
        }
        int bound = set.sources().bytes();
        int images = 0;
        for (byte[] image : set.images()) {
            images += image.length;
        }
        // a core with deferred starts reads the timers at play, without G
        boolean predicts = buffered && !defer;
        for (int i = 0; i < tunes.size(); i++) {
            int bytes = set.tuneBytes(i);
            bound += bytes;
            report.row(called(names, i),
                    Report.count(tunes.get(i).length, "byte", "bytes") + " bound to " + bytes
                    + ", its table in image " + (set.image()[i] + 1)
                    + (predicts ? ", G " + g(sndh, at, i) + " MFP cycles" : ""));
        }
        if (set.sources().bytes() > 0) {
            report.row("the shared sources", Report.count(set.sources().bytes(), "byte", "bytes"));
        }
        report.say("the images: " + Report.count(set.images().size(), "image", "images")
                + " of " + Report.count(images, "byte", "bytes")
                + ", DTX's reader once a set of tunes that share one");
        // A set has more than one image if its tables are not of the same
        // kind. This happens if the tune files were packed with different
        // units, with -k (SPEC.md 6, rule 6; tools.md, experiments.md).
        for (int i = 0; i < set.images().size(); i++) {
            int of = 0;
            for (int which : set.image()) {
                of += which == i ? 1 : 0;
            }
            report.row("image " + (i + 1), set.shapes().get(i) + ", "
                    + Report.count(of, "tune", "tunes"));
        }
        report.say("the file: " + Report.count(sndh.length, "byte", "bytes") + ", the core "
                + core + ", the images "
                + images + ", the tunes " + bound + ", the workspace and the rest "
                + (sndh.length - core - images - bound));
    }

}
