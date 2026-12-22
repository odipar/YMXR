package org.ymxr;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import org.dtx.Table;
import org.jspecify.annotations.Nullable;
import org.ymxs.tool.Tool;

/**
 * An SNDH file from tune files (doc/BINARIES.md 3): the entry triple, the
 * tag block, the core with its two offsets patched, the subtune table,
 * each tune bound ({@link Bound}) on an even address, and the workspace,
 * two bytes more than the state needs, since init rounds its address up
 * to a long. Any SNDH host plays it, and {@link Prg} puts a program
 * around it.
 *
 * <p>The core's descriptor, from the core's first byte:
 *
 * <pre>
 *  offset  bytes  what it is
 *  0       12     three bra.w, to init, exit and play
 *  12      4      YMXS
 *  16      2      the descriptor's version, 1
 *  18      2      the bound tune's version the core reads
 *  20      2      YMXR_FIXED, the workspace's bytes before the state block
 *  22      2      flags: bits 0 to 5, the six switches below
 *  24      2      where the core's state byte is
 *  26      2      where the handlers begin, the reach measured from there
 *  28      4      the subtune table's offset, patched here
 *  32      4      the workspace's offset, patched here
 *  36      4      with the lookup in, the page area's offset, patched here
 * </pre>
 */
final class Sndh {

    /** The most the '##' tag's two digits reach. */
    static final int MAX_SUBTUNES = 99;

    /** The most seconds a TIME word reaches. */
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

    /** The page area's offset in a core with the lookup in (BINARIES.md
     *  2.2, 3.1), 0 where the file has none. */
    static final int CORE_PAGES_AT = 36;

    /** The page area's bytes for a list of P pages besides its tables:
     *  256 bytes a page, and the 255 bytes over which each effect's pages
     *  begin at its offset modulo 256 (BINARIES.md 3.1). */
    static final int PAGE_BYTES = 256;
    static final int PAGE_SPAN = 255;

    /** What a page read reaches: its displacement is a signed word from
     *  the instruction that reads it (68k/player/lookup_ticks.S, LKEY). */
    static final int PAGE_REACH = 32767;

    /** The core's flag bit 0: the player's raster monitor assembled in
     *  (doc/performance.md). */
    static final int CORE_MONITOR = 1;

    /** The core's flag bit 1: a tick neither drops the interrupt level
     *  nor writes an end of interrupt (the player's YMXR_NEST=0 and
     *  YMXR_AEOI=1, doc/performance.md). */
    static final int CORE_LEAN = 2;

    /** The core's flag bit 2: a tick reads its row through a displacement
     *  from the instruction that reads it (the player's YMXR_PCREL=1,
     *  doc/performance.md), which reaches 32,767 bytes, so the file's
     *  tunes are within that of the core (BINARIES.md 5.5). */
    static final int CORE_PCREL = 4;

    /** The core's flag bit 3: the deferred start assembled in (the
     *  player's YMXR_DEFER=1, doc/performance.md), which a tune whose
     *  effects byte sets bit 4 requires (SPEC.md 3.3). */
    static final int CORE_DEFER = 8;

    /**
     * core flag bit 4, transformation support (YMXR_MAP=1). Effects
     * byte bit 5 and bit 6 require this core, which reads bound versions
     * 7 to 11 (SPEC.md 1.10, 1.11, 3.3).
     */
    static final int CORE_MAP = 16;

    /** The core's flag bit 5: lazy claims, in a core of release 0.26.0
     *  (doc/lazy.md). A core of a later release has bit 5 at 0, and every
     *  core reads the claim list (doc/claims.md 4.4). */
    static final int CORE_LAZY = 32;

    /** The core's flag bit 6: callbacks (the player's YMXR_CALLBACKS=1),
     *  the room for a jmp after each handler's rte (BINARIES.md 2.11). */
    static final int CORE_CALLBACKS = 64;

    /** The core's flag bit 7: the ring of slots (the player's
     *  YMXR_BUFFERED=1), filled ahead of play by the advance whose address
     *  init returns (BINARIES.md 2.12). */
    static final int CORE_BUFFERED = 128;

    /** Where a buffered core records its largest frame in bytes, a word,
     *  in a core without the lookup; past the page area's offset, at 40,
     *  in a core with it. */
    static final int CORE_FRAME_AT = 36;

    /** Where a buffered core of the flags word records its largest frame. */
    static int frameAt(int flags) {
        return (flags & CORE_MAP) != 0 ? CORE_FRAME_AT + 4 : CORE_FRAME_AT;
    }

    /** G of a subtune that runs an effect, in MFP cycles: the most the
     *  play call's start moved over four frames of a VBL or Timer C host,
     *  measured (#473, decision 12). */
    static final int G_EFFECTS = 102;

    /** G of a subtune that runs an effect and syncs a voice, measured as
     *  {@link #G_EFFECTS} on a tune whose handler syncs a voice. */
    static final int G_SYNCS = 506;

    /**
     * G of subtune {@code subtune}, from 0, of the file whose core begins
     * at {@code core} in {@code bytes} (#473, decision 12): 0 where its
     * bound tune starts no effect, bits 0 to 3 of byte 8 clear, since it
     * arms no timer; {@link #G_SYNCS} where it starts one and bit 7 of
     * byte 10 is set, a tune that syncs a voice; {@link #G_EFFECTS}
     * otherwise. The warning of a subtune whose reads of a select the
     * model of the ticks answers otherwise is {@link Ticked}'s (#473,
     * decision 17).
     */
    static int g(byte[] bytes, int core, int subtune) {
        int table = core + Tune.getLong(bytes, core + CORE_TABLE_AT);
        int tune = core + Tune.getLong(bytes, table + 2 + 4 * subtune);
        if ((bytes[tune + 8] & 0x0F) == 0) {
            return 0;
        }
        return (bytes[tune + 10] & 0x80) != 0 ? G_SYNCS : G_EFFECTS;
    }

    /** S's first term, the slot's head and the frame's last instruction
     *  (#473, decision 29): the core's {@code SB_FRAME} (equates.S). */
    static final int SLOT_FRAME = 40;

    /** The least S, the frame of the end of the tune: {@code SB_END}. */
    static final int SLOT_END = 42;

    /** S's term where the subtune syncs a voice, the writes of a frame's
     *  sync: {@code SB_SYNC}. */
    static final int SLOT_SYNC = 78;

    /** S's term where the subtune has a claim list, the call of the
     *  register block and eight of its entries: {@code SB_CLAIMS}. */
    static final int SLOT_CLAIMS = 52;

    /** S's term where the subtune copies from frame on a core with the
     *  lookup, the writes of copy from frame: {@code FX_COPY}. */
    static final int SLOT_COPY = 244;

    /** S's term where G is other than 0, the tests of the events near a
     *  frame's start: {@code FX_NEAR}. */
    static final int SLOT_NEAR = 48;

    /** An effect's longest path on the buffered cores without the lookup
     *  and without the deferred start, either ticks. */
    private static final int[] LONGEST = {86, 86, 86, 86, 86, 86, 86, 86,
        96, 96, 96, 96, 96, 96, 96, 96};

    /** The same with the deferred start in, either ticks. */
    private static final int[] LONGEST_DEFER = {86, 98, 86, 98, 86, 98, 86, 98,
        96, 104, 96, 104, 96, 104, 96, 104};

    /** The same with the lookup in, ticks through the program counter. */
    private static final int[] LONGEST_MAP = {98, 98, 98, 98, 156, 156, 156, 156,
        108, 108, 108, 108, 166, 166, 166, 166};

    /** The same with the lookup in, ticks through an absolute address. */
    private static final int[] LONGEST_ABS_MAP = {104, 104, 104, 104, 174, 174, 174, 174,
        114, 114, 114, 114, 184, 184, 184, 184};

    /** The same with the deferred start and the lookup in, ticks through
     *  the program counter. */
    private static final int[] LONGEST_DEFER_MAP = {98, 106, 98, 188, 156, 206, 156, 230,
        108, 116, 108, 188, 166, 216, 166, 240};

    /** The same with the deferred start and the lookup in, ticks through
     *  an absolute address. */
    private static final int[] LONGEST_ABS_DEFER_MAP = {104, 112, 104, 206, 174, 230, 174,
        254, 114, 122, 114, 206, 184, 240, 184, 264};

    /**
     * An effect's longest path on the buffered core of the flags word
     * {@code flags}, the 16 words of the core's {@code ymxr_sbe}: word i
     * where bit 0 of i is the deferred start, bit 1 the lookup and bit 2
     * the cut, bits 4 to 6 of the bound tune's effects byte, and bit 3 a
     * sync of a voice, bit 7 of its byte 10. The words follow the ticks,
     * the deferred start and the lookup of the core; the raster monitor
     * and callbacks leave them as they are, and so do the ticks of a core
     * without the lookup.
     */
    static int[] longest(int flags) {
        boolean defer = (flags & CORE_DEFER) != 0;
        if ((flags & CORE_MAP) == 0) {
            return (defer ? LONGEST_DEFER : LONGEST).clone();
        }
        boolean pcrel = (flags & CORE_PCREL) != 0;
        return (defer ? pcrel ? LONGEST_DEFER_MAP : LONGEST_ABS_DEFER_MAP
                : pcrel ? LONGEST_MAP : LONGEST_ABS_MAP).clone();
    }

    /**
     * S, the bytes of a slot of a subtune on the buffered core of the
     * flags word {@code flags} (#473, decision 29; BINARIES.md 2.12), as
     * the core's init computes it (buffer.S, ymxr_bslot): {@link
     * #SLOT_FRAME}; an effect's longest path ({@link #longest}) for each
     * effect the subtune runs, bits 0 to 3 of {@code effects}, the bound
     * tune's byte 8; {@link #SLOT_SYNC} and {@link #SLOT_CLAIMS} where
     * bits 7 and 5 of {@code sync}, its byte 10, are set; {@link
     * #SLOT_COPY} where bit 7 of {@code effects} is set on a core with the
     * lookup; {@link #SLOT_NEAR} where {@code g} is other than 0; {@link
     * #SLOT_END} where the sum is less.
     */
    static int slot(int flags, int effects, int sync, int g) {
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

    /** S of subtune {@code subtune}, from 0, of the file whose buffered
     *  core begins at {@code core} in {@code bytes}, at the G a program
     *  writes for it ({@link #g}). */
    static int slot(byte[] bytes, int core, int subtune) {
        int table = core + Tune.getLong(bytes, core + CORE_TABLE_AT);
        int tune = core + Tune.getLong(bytes, table + 2 + 4 * subtune);
        return slot(Tune.getWord(bytes, core + CORE_FLAGS_AT), bytes[tune + 8] & 0xFF,
                bytes[tune + 10] & 0xFF, g(bytes, core, subtune));
    }

    /** The largest S of the {@code subtunes} subtunes of that file, the
     *  slot a program sizes its ring by (BINARIES.md 4.11). */
    static int largestSlot(byte[] bytes, int core, int subtunes) {
        int largest = 0;
        for (int i = 0; i < subtunes; i++) {
            largest = Math.max(largest, slot(bytes, core, i));
        }
        return largest;
    }

    /** What a displacement reaches, the bytes from the core's first byte
     *  plus its field at 26 a bound tune of a file built on the core above
     *  ends within. */
    static final int PCREL_REACH = 32767;

    /** The word of a bra.w, before its displacement. */
    static final int BRA_W = 0x6000;

    /** The workspace's bytes past what the state needs: the player uses
     *  its workspace on a long, an SNDH host loads the file on an even
     *  address, and init rounds the workspace's address up to a long. */
    static final int WORK_ROUNDING = 2;

    /** The CONV tag's text where the caller names no converter: the
     *  player, and the converter that writes its tune files. */
    static final String CONVERTER = "YMXR (ym-to-ymxr)";

    /** The timer each of the four effects runs, a bit a timer, A to D:
     *  effects 0 to 3 run Timers A, D, B and C. */
    private static final int[] TIMER_OF_EFFECT = {0, 3, 1, 2};

    /** Timer C's bit in a claims byte, the third of A to D. */
    static final int TIMER_C = 1 << 2;

    /** The clock tag's two names: Timer C, and the VBL. */
    static final String TIMER_C_CLOCK = "TC";
    static final String VBL_CLOCK = "!V";

    /**
     * Which ticks the file's core reads a row with (BINARIES.md 2.1).
     * A tool writes {@code CHOSEN} unasked: it puts the core that reads
     * a row through the program counter under a file whose tunes end
     * within the reach (5.5), and the one that reads an absolute address
     * under a file whose tunes end further off. {@code PCREL} reports
     * such a file rather than putting the other core under it, and
     * {@code ABSOLUTE} writes the core that reads an address at any
     * length of file.
     */
    enum Ticks { CHOSEN, PCREL, ABSOLUTE }

    /** The clock the caller asks the tag block to name: the one the set
     *  and the core select, the VBL, or Timer C (tools.md 12.1). */
    enum Asked { CHOSEN, VBL, TIMER_C }

    /** The tag block's text: the title, the composer where there is one,
     *  and a name a subtune where the caller names them; and the core the
     *  file uses, which {@code monitor} and {@code lean} select a switch
     *  of and {@code ticks} the third; and with {@code link}, the core
     *  linked for the set, its blocks the subtunes need (doc/LINKER.md);
     *  the converter, {@link #CONVERTER} where it is null or blank; and
     *  the claims {@code fill} writes for the implicit timers
     *  (doc/claims.md 4.3); and with {@code callbacks}, the core with
     *  callbacks (BINARIES.md 2.11); and with {@code buffered}, the core
     *  with the ring of slots (BINARIES.md 2.12). */
    record Options(String title, @Nullable String composer, @Nullable List<String> names,
            boolean monitor, boolean lean, Ticks ticks, Asked asked, boolean link,
            @Nullable String converter, Claims.Fill fill, boolean callbacks,
            boolean buffered) {

        /** The core without the ring. */
        Options(String title, @Nullable String composer, @Nullable List<String> names,
                boolean monitor, boolean lean, Ticks ticks, Asked asked, boolean link,
                @Nullable String converter, Claims.Fill fill, boolean callbacks) {
            this(title, composer, names, monitor, lean, ticks, asked, link, converter, fill,
                    callbacks, false);
        }

        /** The core without callbacks. */
        Options(String title, @Nullable String composer, @Nullable List<String> names,
                boolean monitor, boolean lean, Ticks ticks, Asked asked, boolean link,
                @Nullable String converter, Claims.Fill fill) {
            this(title, composer, names, monitor, lean, ticks, asked, link, converter, fill,
                    false);
        }

        /** Each implicit timer claimed at init. */
        Options(String title, @Nullable String composer, @Nullable List<String> names,
                boolean monitor, boolean lean, Ticks ticks, Asked asked, boolean link,
                @Nullable String converter) {
            this(title, composer, names, monitor, lean, ticks, asked, link, converter,
                    Claims.Fill.NONE);
        }

        /** The CONV tag's text, {@link #CONVERTER} by default. */
        Options(String title, @Nullable String composer, @Nullable List<String> names,
                boolean monitor, boolean lean, Ticks ticks, Asked asked, boolean link) {
            this(title, composer, names, monitor, lean, ticks, asked, link, null);
        }

        /** The core as carried, not linked for the set. */
        Options(String title, @Nullable String composer, @Nullable List<String> names,
                boolean monitor, boolean lean, Ticks ticks, Asked asked) {
            this(title, composer, names, monitor, lean, ticks, asked, false);
        }

        /** The two switches the tag block reads, the third chosen, and the
         *  clock tag left to the set. */
        Options(String title, @Nullable String composer, @Nullable List<String> names,
                boolean monitor, boolean lean) {
            this(title, composer, names, monitor, lean, Ticks.CHOSEN, Asked.CHOSEN);
        }

        /** The same, with the ticks named. */
        Options(String title, @Nullable String composer, @Nullable List<String> names,
                boolean monitor, boolean lean, Ticks ticks) {
            this(title, composer, names, monitor, lean, ticks, Asked.CHOSEN);
        }

        /** The CONV tag's text before cleaning: the converter named, or
         *  {@link #CONVERTER} where it is null or blank. */
        String conv() {
            String named = converter();
            return named == null || named.isBlank() ? CONVERTER : named;
        }
    }

    private Sndh() {
    }

    /**
     * Builds an SNDH file from tune files in subtune order. Options
     * select raster monitoring, lean ticks and source addressing. Any
     * subtune with deferred starts enables that support; any subtune
     * using a transformation enables lookups.
     *
     * @throws IllegalArgumentException for unreadable tune files,
     * incompatible core versions, clock conflicts or too many
     * subtunes for the '##' tag
     */
    static byte[] of(List<byte[]> tuneFiles, Options options) {
        return build(null, tuneFiles, options);
    }

    /** The same, around the core named. */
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
                throw new IllegalArgumentException("subtune " + (i + 1) + " plays at 0"
                        + " Hz: an SNDH file records a rate of 1 Hz or more");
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
        if (n > 1 && (mixed || rates[0] != 50)) {
            if ((claimed & TIMER_C) != 0) {
                throw new IllegalArgumentException("a set with a non-50 Hz subtune needs Timer C"
                        + " for playback and a subtune claims it for an effect");
            }
        }
        // The tunes are bound as a set, so those that agree on what an
        // image fixes once share one and the reader's code appears once for
        // them (DTX abi.md 1, doc/BINARIES.md 2).
        Bound.Set set = Bound.of(tuneFiles, lists);
        int state = 0;
        for (byte[] b : set.tunes()) {
            state = Math.max(state, Tune.getLong(b, Bound.STATE_AT));
        }
        int rate = mixed ? mixedRate(rates) : rates[0];
        byte[] tags = tags(options, rate, n, frames, claimed, mixed ? rates : null);
        // Which core is under the tunes: the one the caller named, or
        // the one the switches select, which reads a row through the
        // program counter unless the file's tunes end past the reach
        // (BINARIES.md 5.5).
        boolean pcrel = options.ticks() != Ticks.ABSOLUTE;
        byte[] core = named;
        if (core != null && options.ticks() == Ticks.CHOSEN) {
            // the caller chose by handing a core over: its flags word says
            // which ticks it has
            pcrel = (Tune.getWord(core, CORE_FLAGS_AT) & CORE_PCREL) != 0;
        }
        if (core == null) {
            core = chosen(options, pcrel, defers, maps, read);
        }
        // A front writes the period of the subtune into the one reader of
        // its variant and unit, so a set of several periods has fewer
        // readers.
        Bound.Set one = Front.oneReader(set, tuneFiles);
        Front.Arrangement parts = place(core, set, one);
        if (pcrel && parts.after(core) > PCREL_REACH) {
            Front.Arrangement near = Front.roomed(core, one,
                    Binaries.carried(Binaries.FRONT.name()).length);
            if (near != null) {
                parts = near;
            } else if (named == null && options.ticks() == Ticks.CHOSEN) {
                pcrel = false;
                core = chosen(options, false, defers, maps, read);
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
            // A tick of this core reads its row through a displacement
            // from the instruction that reads it, which reaches
            // PCREL_REACH bytes, so every row of every subtune is
            // within that of the handlers (BINARIES.md 5.5).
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

    /** The arrangement of a set whose subtunes stay where the file has them,
     *  behind the front where one reader serves several of its images. */
    private static Front.Arrangement place(byte[] core, Bound.Set set, Bound.Set one) {
        return one.images().size() < set.images().size()
                ? Front.arranged(core, one, Binaries.carried(Binaries.FRONT.name()).length)
                : Front.arranged(core, set, 0);
    }

    /** The message of a call with {@code -buffered} and {@code -lean}. */
    static final String BUFFERED_LEAN = "-buffered is built without the lean"
            + " ticks: -lean names another core";

    /** Whether the tune needs the core with the deferred start. */
    static boolean defers(TuneFile tune) {
        return (tune.effects() & Columns.DEFERS) != 0;
    }

    /** Whether the tune needs the core with the lookup, which reads cuts
     *  and copy from frame too. */
    static boolean maps(TuneFile tune) {
        return (tune.effects() & (Columns.MAPS | Columns.CUTS | Columns.COPIES)) != 0;
    }

    /** Whether the page area of the set fits the reach of a page read.
     *
     *  @throws IllegalArgumentException where a subtune's fallback pages
     *      end past it
     */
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

    /** A common Timer C callback rate. Use an exact multiple of each
     *  subtune's rate where the timer can generate it, or count each
     *  subtune's phase against 200 or 400 callbacks a second. */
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

    /** The core the switches select, linked for the blocks the set needs
     *  unless the caller selects the carried core (doc/LINKER.md). */
    static byte[] chosen(Options options, boolean pcrel, boolean defers, boolean maps,
                                 List<TuneFile> tunes) {
        Binaries.Binary binary = Binaries.binary(options.monitor(), options.lean(), pcrel,
                defers, maps, options.callbacks(), options.buffered());
        byte[] core = Binaries.carried(binary.name());
        if (options.link() && Link.links(defers, maps)) {
            core = Link.link(core, Pieces.carried(binary), Link.blocks(tunes));
        }
        return core;
    }

    /**
     * The page area's bytes (BINARIES.md 3.1, 5.6): for a core with the
     * lookup in, the largest area a subtune's list needs within the reach
     * of the core's first handler, from the area's offset right after the
     * core ({@link Bound#area}); -1 where a list's fallback pages do not
     * fit, and 0 for a core without the lookup.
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

    /** The bytes past the page area's offset that the core's first handler
     *  reaches (BINARIES.md 5.6). */
    static int reach(byte[] core) {
        return PAGE_REACH - (even(core.length) - Tune.getWord(core, CORE_HANDLERS_AT));
    }

    /** The fallback pages of an effect, two a bank of handlers (BINARIES.md
     *  5.6). */
    static int fallback(byte[] core) {
        return (Tune.getWord(core, CORE_FLAGS_AT) & CORE_DEFER) != 0 ? 4 : 2;
    }

    /**
     * The end of the bound tunes and their sources relative to the first
     * handler, at the core's field 26 (BINARIES.md 2.1, 3.1). Program-counter
     * displacements are measured from there. Cores without the lookup or
     * the ring have field 26 set to 0, so their reach is measured from the
     * core's first byte.
     */
    static int tunesEnd(byte[] core, Bound.Set set, byte[] tags) {
        return Front.arranged(core, set, 0).after(core);
    }

    /** The version a set of these tune files binds at, and the version of
     *  a multi file of them: 11 where one of them is version 11, 10 where
     *  one is version 10 and none 11, and 9 otherwise, a tune file of
     *  version 12 to 15 counted at the version it binds at (tools.md
     *  11.1). */
    static int binds(List<byte[]> tuneFiles) {
        int most = Tune.UNMAPPED;
        for (byte[] tune : tuneFiles) {
            if (tune.length >= Tune.INDEX_AT) {
                int version = Tune.getWord(tune, 4);
                if (version >= Tune.COPY) {
                    int effects = tune[8] & 0xFF;
                    version = Columns.cuts(effects) ? Tune.CUT
                            : Columns.maps(effects) ? Tune.VERSION : Tune.UNMAPPED;
                }
                if (version == Tune.CUT || version == Tune.VERSION) {
                    most = Math.max(most, version);
                }
            }
        }
        return most;
    }

    /**
     * Checks the core descriptor, supported bound version and required
     * switches. Descriptor flags determine capabilities, independently
     * of the filename.
     *
     * @throws IllegalArgumentException for an invalid descriptor,
     * unsupported bound version or missing raster, lean-tick,
     * deferred-start or lookup support requested by the arguments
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
                    + flags + ", and a subtune that maps a value, cuts a source or copies"
                    + " from frame needs bit 4 set");
        }
    }

    /** The timers a tune's effects claim, a bit a timer, A to D. */
    static int claims(int effects) {
        int claimed = 0;
        for (int i = 0; i < TIMER_OF_EFFECT.length; i++) {
            if ((effects & 1 << i) != 0) {
                claimed |= 1 << TIMER_OF_EFFECT[i];
            }
        }
        return claimed;
    }

    /** The FLAG tag's text: '~', a letter for each timer claimed, a to d,
     *  and y for the YM2149. */
    static String flag(int claimed) {
        StringBuilder text = new StringBuilder("~");
        for (int timer = 0; timer < 4; timer++) {
            if ((claimed & 1 << timer) != 0) {
                text.append((char) ('a' + timer));
            }
        }
        return text.append('y').toString();
    }

    /** The clock tag: '!V' and the rate, the VBL, where the claims byte
     *  has Timer C, since the player's handler then has that timer, or
     *  where the VBL is asked for; 'TC' and the rate, Timer C,
     *  otherwise. A host calls play from that clock (BINARIES.md 5.4).
     *
     *  @throws IllegalArgumentException where Timer C is asked for and
     *      the claims byte has it
     */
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
     * The tag block, 'SNDH' through 'HDNS': TITL, COMM where there is a
     * composer, CONV, '##' and two digits, the clock tag and the rate,
     * FLAG, each text ended by a zero byte, a pad to an even length, FRMS
     * with a long a subtune, '!#SN' where the caller names them with a
     * word a subtune, the name's offset from the tag's first byte, then
     * the names each ended by a zero byte, a pad to an even length, TIME
     * with a word a subtune, and HDNS. The '##' count is before FRMS,
     * the names and TIME, since a reader sizes each by it.
     */
    static byte[] tags(Options options, int rate, int n, int[] frames, int claimed) {
        return tags(options, rate, n, frames, claimed, null);
    }

    private static byte[] tags(Options options, int rate, int n, int[] frames, int claimed,
                               int @Nullable [] rates) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        text(out, "SNDH");
        tag(out, "TITL", clean(options.title()));
        String composer = options.composer();
        if (composer != null && !composer.isEmpty()) {
            tag(out, "COMM", clean(composer));
        }
        tag(out, "CONV", clean(options.conv()));
        tag(out, String.format(Locale.ROOT, "##%02d", n), "");
        Asked clock = rates == null ? options.asked() : Asked.TIMER_C;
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
                at += clean(name).length() + 1;
            }
            for (String name : names) {
                text(out, clean(name));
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
     * The seconds {@code frames} frames last at {@code rate} frames a
     * second, rounded up and at most {@link #MAX_SECONDS}: 0 frames, a
     * tune that repeats, is 0 seconds, and a tune that plays once for
     * under a second is 1.
     */
    static int seconds(int frames, int rate) {
        return (int) Math.min(((long) frames + rate - 1) / rate, MAX_SECONDS);
    }

    /**
     * The file: the entry triple, the tag block padded even, the core with
     * its offsets patched, the subtune table, the bound tunes each on an
     * even address, and {@code workspace} zero bytes. Each entry is a
     * bra.w to the same entry of the core's triple, so all three
     * displacements are the header's bytes less 2.
     */
    static byte[] combine(byte[] core, List<byte[]> tunes, byte[] tags, int workspace) {
        return combine(core, new Bound.Set(List.of(), List.of(), tunes,
                new int[tunes.size()], new int[tunes.size()],
                Collections.nCopies(tunes.size(), new byte[0])), tags, workspace);
    }

    /**
     * Combines a set with shared images: the page area follows the core,
     * bound tunes follow the subtune table, then shared source tables,
     * images and transformation blocks, each distinct transformation once.
     * Patch each tune's offsets relative to that tune.
     * A tune without a shared image is packaged separately with its
     * image and block.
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
        if (entries - 2 > Short.MAX_VALUE) {
            throw new IllegalArgumentException("the tag block is " + tags.length
                    + " bytes, and a bra.w reaches " + Short.MAX_VALUE);
        }
        int n = tunes.size();
        // The page area right after the core, within reach of the lookup
        // handlers, the core's last bytes, then the bound tunes, each on an
        // even address (5.1), and the shared sources: a player whose ticks
        // read a row through a displacement reaches 32,767 bytes
        // (68k/player/switches.S, YMXR_PCREL), and an image between them
        // would be in the way (BINARIES.md 3.1).
        int at = parts.end();
        // Then the images, each on a long: the reader's code appears once a
        // set of tunes that agree on what an image fixes once (DTX abi.md
        // 1), and every bound tune of that set reaches it.
        int[] imageAt = new int[set.images().size()];
        for (int i = 0; i < imageAt.length; i++) {
            at = Tune.align(at);
            imageAt[i] = at;
            at += set.images().get(i).length;
        }
        // Then the transformation blocks, which frames read, each distinct
        // transformation once (Bound.transformations).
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
            // The core's table of one subtune is in the front, and init
            // writes its entry.
            Tune.putLong(file, header + front + CORE_TABLE_AT, Front.TABLE_AT - front);
            Tune.putLong(file, header + front + CORE_WORK_AT, workAt - front);
            if (parts.area() > 0) {
                Tune.putLong(file, header + front + CORE_PAGES_AT, parts.pages() - front);
            }
            Tune.putLong(file, header + Front.ROOM_AT, parts.room());
            // The play entry, the file's or the clock's, branches past the
            // front to the core's, so a call costs what it costs without
            // one.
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
                // The bound tune reaches its image from its first byte,
                // and the images are after it.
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

    /** One text tag: the name, the text, a zero byte. */
    private static void tag(ByteArrayOutputStream out, String name, String text) {
        text(out, name);
        text(out, text);
        out.write(0);
    }

    private static void text(ByteArrayOutputStream out, String text) {
        out.writeBytes(text.getBytes(StandardCharsets.ISO_8859_1));
    }

    /** A zero byte where the block's length is odd. */
    private static void pad(ByteArrayOutputStream out) {
        if ((out.size() & 1) != 0) {
            out.write(0);
        }
    }

    /** The printable ASCII of a text: a title comes out of a dump's
     *  header, which accepts any bytes. */
    static String clean(String text) {
        StringBuilder out = new StringBuilder();
        for (char c : text.toCharArray()) {
            if (c >= 0x20 && c < 0x7F) {
                out.append(c);
            }
        }
        return out.toString();
    }

    /** The core selection flags of the three tools that write SNDH files.
     *  {@code -link} is accepted as the default for existing calls. */
    static final String[] LINKS = {"-carried", "-link"};

    /** The flags that fill in the claims of the implicit timers
     *  (doc/claims.md 4.3), which the two SNDH writers and the two program
     *  writers read: {@code -lazy}, and {@code -restoreG}, G a whole number
     *  of frames or absent. */
    static final String[] FILLS = {"-lazy", "-restore"};

    /** The flag of the restores, before its G. */
    private static final String RESTORE = "-restore";

    /** Whether {@code flag} is {@code -restoreG}, which the flags that
     *  begin with {@code -r} leave to this class. */
    static boolean restores(String flag) {
        return flag.startsWith(RESTORE);
    }

    /** The flag of the rasters of the ticks: the core with the raster
     *  monitor in. */
    static final String RASTER = "-raster";

    /** Whether {@code flag} is {@code -rROWS}: a flag that begins with
     *  {@code -r}, other than {@code -restoreG} and {@link #RASTER}. */
    static boolean countsRows(String flag) {
        return flag.startsWith("-r") && !restores(flag) && !flag.equals(RASTER);
    }

    /** The fill the flags name: {@code -lazy}, and {@code -restoreG} with
     *  its gap, {@link Claims.Fill#GAP} frames where G is absent. */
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

    /** The tune with the claim list {@code fill} writes for its implicit
     *  timers (doc/claims.md 4.3). */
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
     * {@code ymxr-sndh}: a tune file or a multi file (doc/BINARIES.md 0)
     * on standard input, an SNDH file on standard output. A multi file's
     * tunes are subtunes 1 up in its order, each named by the name the
     * multi file records for it. The title is the first tune's name unless
     * {@code -tTITLE} names another, and the CONV tag's text is
     * {@link #CONVERTER} unless {@code -wWRITER} names another.
     * {@code -lean} puts the core whose ticks neither drop the interrupt
     * level nor write an end of interrupt under the tunes,
     * {@code -raster} puts the core with the raster monitor in there, for
     * reading a run, and {@code -pcrel} the core whose ticks read a row
     * through the program counter (BINARIES.md 5.5). The three are one
     * switch each, and any two together select the core that is both, so
     * {@code -raster -lean} marks the ticks of a lean run. The core is linked
     * for the subtunes by default (doc/LINKER.md). {@code -carried} writes
     * the full core selected by the switches. {@code -lazy} claims each
     * implicit timer at the first row that runs its effect, and
     * {@code -restoreG} restores it at each Stop followed by G frames or
     * more before its effect runs again, 50 where G is absent; the player
     * restores the host's settings of each such timer at stop
     * (doc/claims.md 4.3). {@code -host} writes a host player in place of
     * the SNDH file ({@link Host}).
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
        Tunes read = files.isEmpty() ? tunes(tool, tool.bytes()) : tunes(tool, files);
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
        byte[] sndh = linked(tool, call, read, report);
        Ticked.print("ymxr-sndh", Ticked.warnings(sndh, null));
        tool.report(Report.count(sndh.length, "byte", "bytes") + ", "
                + Report.count(read.tunes().size(), "subtune", "subtunes"));
        Out.write(tool, sndh);
    }

    /** The flags of {@code ymxr-sndh}, which {@code ymxr-prg} reads of a
     *  tune file or a multi file: the tags they name, null where they name
     *  none, the core's switches, the clock asked for, the claims filled
     *  in, the core with callbacks and the core with the ring. */
    record Call(@Nullable String title, @Nullable String composer, @Nullable String writer,
                boolean monitor, boolean lean, Ticks ticks, Asked asked, boolean link,
                Claims.Fill fill, boolean callbacks, boolean buffered) {
    }

    /** The flags of {@code ymxr-sndh} in {@code flags}, which the caller
     *  has read against the flags of its tool. */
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
                // the claims filled in, read by fill above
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
                // -fill, a flag of ymxr-prg, fills a ring of a buffered core
                buffered = true;
            } else if (flag.startsWith("-copies") || flag.startsWith("-cap")
                    || flag.startsWith(Ymxs.Packing.PERIOD)) {
                throw tool.usage("not a flag of the tool: " + flag
                        + "; a tune file is packed already");
            } else if (flag.equals("-vbl") || flag.equals("-tc") || flag.equals("-pal")
                    || flag.startsWith("-r")) {
                // the clock asked for, read by Ymxs.asked above, and the
                // flags of ymxr-prg, which that tool reads
                continue;
            } else if (flag.startsWith("-t")) {
                title = flag.substring(2);
            } else if (flag.startsWith("-c")) {
                composer = flag.substring(2);
            } else if (flag.startsWith("-w")) {
                writer = flag.substring(2);
            }
        }
        return new Call(title, composer, writer, monitor, lean, ticks, asked, link, fill,
                callbacks, buffered);
    }

    /** The subtunes of the files read, each with its name. */
    record Tunes(List<byte[]> tunes, List<String> names) {
    }

    /** Whether {@code file} is a tune file or a multi file, which
     *  {@code ymxr-sndh} reads, by its first four bytes. */
    static boolean tunes(byte[] file) {
        return Multi.is(file) || file.length >= 4
                && new String(file, 0, 4, StandardCharsets.ISO_8859_1).equals("YMXR");
    }

    /** The subtunes of a file on standard input: a tune file, one subtune
     *  without a name, or a multi file, its tunes and the names it
     *  records. */
    static Tunes tunes(Tool tool, byte[] file) {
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

    /** The subtunes of the files named, in order: a tune file one, named by
     *  the name it records, else by the stem of its file name, as
     *  {@code ymxr-multi} names it, and a multi file its tunes and the
     *  names it records. A file that fails to read exits 2; a multi file
     *  the reader rejects exits 1, the file's name before the message. */
    static Tunes tunes(Tool tool, List<String> files) {
        List<byte[]> tunes = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (String name : files) {
            byte[] file;
            try {
                file = java.nio.file.Files.readAllBytes(java.nio.file.Path.of(name));
            } catch (java.io.IOException failed) {
                throw tool.wrong(Tool.FAILED, "cannot read " + name + ": "
                        + failed.getMessage());
            }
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

    /** The SNDH file of the subtunes read, as the flags of
     *  {@code ymxr-sndh} ask for it, and its report. The title is the
     *  first subtune's name unless {@code -t} names one, and the subtunes
     *  are named where there are several. */
    static byte[] linked(Tool tool, Call call, Tunes read, Report report) {
        List<byte[]> tunes = read.tunes();
        List<String> names = read.names();
        String title = call.title();
        if (title == null) {
            title = names.get(0).isBlank() ? "(untitled)" : names.get(0);
        }
        Options options = new Options(title, call.composer(),
                tunes.size() > 1 ? names : null, call.monitor(), call.lean(), call.ticks(),
                call.asked(), call.link(), call.writer(), call.fill(), call.callbacks(),
                call.buffered());
        byte[] sndh;
        try {
            sndh = of(tunes, options);
        } catch (IllegalArgumentException wrong) {
            throw tool.wrong(Tool.WRONG, String.valueOf(wrong.getMessage()));
        }
        made(report, options, names, tunes, sndh);
        return sndh;
    }

    /** What the file was made of: the core that went under the tunes,
     *  read back off the file's flags word, the tags written, each
     *  subtune's bound tune, and the workspace under them. */
    private static void made(Report report, Options options, List<String> names,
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
        if (options.link() && Link.links(defer, map)) {
            Pieces table = Pieces.carried(binary);
            core = Link.link(Binaries.carried(binary.name()), table, Link.blocks(read)).length;
            List<String> out = Link.leftOut(table, Link.blocks(read));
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
            switches.add("-lean, ticks that neither drop the interrupt level nor write"
                    + " an end of interrupt");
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
            switches.add("the lookup in: a subtune maps a value, cuts a source or copies"
                    + " from frame");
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
            switches.add("-lazy, each implicit timer claimed at the first row that runs its"
                    + " effect");
        }
        if (options.fill().gap() >= 0) {
            switches.add("-restore" + options.fill().gap() + ", each implicit timer restored"
                    + " at a Stop followed by " + Report.count(options.fill().gap(), "frame",
                    "frames") + " or more before its effect runs again");
        }
        report.row("the switches", switches.isEmpty() ? "none, the plain core"
                : String.join("; ", switches));
        Prg.Tags tags = Prg.tags(sndh);
        report.say("the tags: TITL " + options.title()
                + (options.composer() == null ? "" : ", COMM " + options.composer())
                + ", CONV " + options.conv() + ", " + tags.clock() + tags.rate() + ", FLAG ~" + tags.flag()
                + (options.names() == null ? ""
                : ", !#SN with " + Report.count(options.names().size(), "name", "names")));
        Bound.Set set = Bound.of(tunes, lists);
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
                        copied.add(names.get(i));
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
        for (int i = 0; i < tunes.size(); i++) {
            int bytes = set.tuneBytes(i);
            bound += bytes;
            // A subtune is called by the name the multi file records for
            // it; a tune file records none, and one tune is one subtune.
            report.row(names.get(i).isBlank() ? "the tune" : names.get(i),
                    Report.count(tunes.get(i).length, "byte", "bytes") + " bound to " + bytes
                    + ", its table in image " + (set.image()[i] + 1)
                    + (buffered ? ", G " + g(sndh, at, i) + " MFP cycles" : ""));
        }
        if (set.sources().bytes() > 0) {
            report.row("the shared sources", Report.count(set.sources().bytes(), "byte", "bytes"));
        }
        report.say("the images: " + Report.count(set.images().size(), "image", "images")
                + " of " + Report.count(images, "byte", "bytes")
                + ", DTX's reader once a set of tunes that share one");
        // What an image fixes once splits a set into more than one,
        // and only a flag moves the unit, -k on one dump and not another:
        // a tune whose row count or repeat row is odd is padded to the
        // unit named (SPEC.md 6, rule 6; tools.md, experiments.md).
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
