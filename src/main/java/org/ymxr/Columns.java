package org.ymxr;

import java.util.List;
import org.dtx.Table;
import org.ymxs.YMXS.Cut;

/**
 * The columns of a tune, with a byte for each frame (SPEC.md 1), and what
 * belongs to them: the repeat row, the effects used, and the optional
 * transformations, cuts, claims and pitch block. {@link Schema} makes them
 * from a YMXS tune. For a YM dump, the importer of YMXS makes that tune first
 * (doc/ymxs.md).
 *
 * <p>Every tune has the first thirty columns. After these come four mapping
 * columns, four cut columns, twelve pitch columns, three sync length columns
 * and the bar column, each group only if the tune needs it.
 */
final class Columns {

    /** The number of columns that every tune has, and all of them in versions
     *  7 to 9. */
    static final int C = 30;

    /** Every column of a table. {@link Table#column} makes a copy at each
     *  call, so a loop over the rows should use these. */
    static byte[][] of(Table table) {
        byte[][] columns = new byte[table.columns()][];
        for (int c = 0; c < columns.length; c++) {
            columns[c] = table.column(c);
        }
        return columns;
    }

    /**
     * The first mapping column. Effect i has column 30 + i (SPEC.md 1.10).
     */
    static final int MAPPING = 30;

    /**
     * The number of columns with the mapping columns, as in version 10
     * (SPEC.md 3.3.5).
     */
    static final int MAPPED = 34;

    /** The first cut column in a table that also has mapping columns, and the
     *  number of columns with both groups (SPEC.md 3.3.5). Without mapping
     *  columns, the cut columns are 30 to 33. */
    static final int CUT = 34;
    static final int ALL = 38;

    /** The first pitch column in a table with all 53 columns (SPEC.md
     *  1.14). */
    static final int PITCH = 38;

    /** The first sync length column, that of voice A, in a table with all 53
     *  columns, and that number (SPEC.md 1.12.2). A writer first makes such a
     *  table, and then removes the groups that the tune does not use. */
    static final int LENGTH = 50;
    static final int WHOLE = 53;

    /** The longest sync length n. A sync waits 2n steps of the tone generator
     *  at period 2 (YMXS, SPEC.md 3.9.1). A sync length column has n - 1, in
     *  four bits (SPEC.md 1.12.2). */
    static final int MOST_SYNC_LENGTH = 16;

    /** The highest cut number. Numbers 1 to 127 select a cut of the index,
     *  and 0 the whole table (SPEC.md 1.11). */
    static final int MOST_CUTS = 127;

    /** The highest number of rows that a tick handler counts, in a word. This
     *  is a limit for a cut, and for a source without a marker (SPEC.md
     *  section 8). */
    static final int MOST_COUNTED_ROWS = 65535;

    /** The highest number of rows of a source with two or three columns. The
     *  player has the distance between the columns, align(R), in a word
     *  (SPEC.md 3.1.3, section 8). */
    static final int MOST_WIDE_ROWS = 65534;

    /**
     * The highest transformation number. Numbers 1 to 127 select a lookup
     * table, and 0 uses the value unchanged (SPEC.md 1.10).
     */
    static final int MOST_TRANSFORMATIONS = 127;

    /**
     * The highest number of entries of a transformation, one for each value
     * of a byte (SPEC.md 3.4).
     */
    static final int MOST_ENTRIES = 256;

    /** The target column of effect 0. Each effect has four columns. */
    static final int EFFECT = 14;

    static final int TIMER_RESET = 0x40;
    static final int PLACE_RESET = 0x20;
    /** Bit 3 of a control column: a deferred start (SPEC.md 1.9, 4.8). */
    static final int DEFERRED = 0x08;
    /** Bit 4 of the effects used: a row has a deferred start (SPEC.md 3.3). */
    static final int DEFERS = 0x10;
    /**
     * Bit 5 of the effects used: the table has mapping columns, and the file
     * has transformations (SPEC.md 3.3).
     */
    static final int MAPS = 0x20;
    /** Bit 6 of the effects used: the table has cut columns, and the file has
     *  a cut index (SPEC.md 3.3). */
    static final int CUTS = 0x40;
    /** Bit 7 of the effects used: a row starts copy from frame, which is the
     *  last entry of the source index (SPEC.md 3.1.7, 3.3). */
    static final int COPIES = 0x80;
    /** A row syncs a voice, at its frame or by a sync target (SPEC.md 1.12,
     *  3.3.5). This bit and the ones below are above the effects byte, so
     *  they are not part of the byte in the file. There the version marks
     *  them, or from version 16 on the word at 10. */
    static final int SYNCS = 0x100;
    /** Bit 5 of a coarse column, 1, 3 or 5, from version 13 on: this row
     *  syncs the voice. The bit is read in every row (SPEC.md 1.2.2, 1.12).
     */
    static final int SYNC = 0x20;
    /** The file is of version 14, in which bit 4 of a coarse column is a sync
     *  length of 2 (SPEC.md 1.12.2, 3.3.5). */
    static final int EVENS = 0x200;
    /** Bit 4 of a coarse column, 1, 3 or 5, in version 14: the sync length of
     *  the voice in this row is 2 if it is set, and 1 if not (SPEC.md 1.2.2,
     *  1.12.2). */
    static final int EVEN = 0x10;
    /** The table has the three sync length columns, because a row has a sync
     *  length above 1 (SPEC.md 1.12.2, 3.3.5). */
    static final int LENGTHS = 0x400;
    /** The tune has a claim list (SPEC.md 3.3.5, 3.6). */
    static final int CLAIMS = 0x800;
    /** The table has the bar column, which is always the last (SPEC.md 1.13,
     *  3.3.5). */
    static final int BAR = 0x1000;
    /** The table has the twelve pitch columns, and the file a pitch block
     *  (SPEC.md 1.14, 3.7). */
    static final int PITCHES = 0x2000;
    /** A pitch source can have a cut and a deferred start, which is in version
     *  18. {@link #PITCHES} is then set too (SPEC.md 3.3.5). */
    static final int PITCH_CUTS = 0x4000;
    /** The number of frames for one value of the bar column. Each group
     *  starts at a row that is a multiple of 4. */
    static final int BAR_ROWS = 4;
    /** The unit of the bar column as a shift: a value of 1 is 1,024 cycles,
     *  which is two lines of 512. */
    static final int BAR_SHIFT = 10;
    /** The first sync target, {@code syncToneA}. 26 and 27 are
     *  {@code syncToneB} and {@code syncToneC} (SPEC.md 2.1). */
    static final int SYNC_TARGET = 25;

    /** Whether the ticks on a target write the shape, R13: setShape,
     *  setBuzzer and pitchBuzzer (SPEC.md 2.1). */
    static boolean shapes(int target) {
        return target == 13 || target == 21 || target == 34;
    }

    /** Bit 4 of a control column: the 0 in the count column is a value, with
     *  which the MFP counts 256, and does not mean that the column is not set
     *  (SPEC.md 1.1, 1.9). */
    static final int COUNT_VALUE = 0x10;

    /** The bits of each register that belong to it. The other bits are flags
     *  in a YM dump. */
    static final int[] MASK = {0xFF, 0x0F, 0xFF, 0x0F, 0xFF, 0x0F, 0x1F, 0x3F,
                               0x1F, 0x1F, 0x1F, 0xFF, 0xFF, 0x0F};

    /** For each target, the column of a source with the marker, or -1 if the
     *  source is counted (SPEC.md 2.1, 3.1.6). The marker is bit 7, so it
     *  must be in a column for a register that does not use that bit. Targets
     *  0 to 13 set one register, and are counted if it uses all eight bits.
     *  14 to 19 have the marker in the coarse period, 21 in the envelope
     *  shape, 22 to 24 in the noise period, and the sync targets 25 to 27 in
     *  the coarse period. 20, {@code setEnvelope}, sets two registers of
     *  eight bits, so it is counted. */
    static final int[] MARKER = {-1, 0, -1, 0, -1, 0, 0, -1, 0, 0, 0, -1, -1, 0,
                                 1, 1, 1, 1, 1, 1, -1, 2, 0, 0, 0, 1, 1, 1};

    /** Bits 7 and 6 of R7, the directions of the two I/O ports, which must be
     *  1 on an Atari ST (SPEC.md 1.4.2). When a row sets R7, the player adds
     *  them. A tick of a source on {@code setR7} writes the byte as it is, so
     *  there the writer must set them in every row (rule 2(f)). */
    static final int PORTS = 0xC0;

    /** The target for R7, the mixer (SPEC.md 2.1). */
    static final int MIXER_TARGET = 7;

    /**
     * The highest key of a transformation for {@code setR7}. A key has the
     * mixer in bits 5 to 0. In the file it is 192 higher, since both port
     * bits are set (SPEC.md 6, rule 2(f)).
     */
    static final int MOST_MIXER_KEY = ~PORTS & 0xFF;

    /** For the columns that use all eight bits, another column and a bit in
     *  it. A 0 in such a column is a value if that bit is set, and otherwise
     *  it means that the register is not set (SPEC.md 1.1). */
    static final int[] BESIDE_COLUMN = {1, -1, 3, -1, 5, -1, -1, -1, -1, -1, -1, 13, 13};
    static final int[] BESIDE_BIT = {0x40, 0, 0x40, 0, 0x40, 0, 0, 0, 0, 0, 0, 0x40, 0x20};

    static final int MFP = 2457600;
    static final int[] PRESCALER = {0, 4, 10, 16, 50, 64, 100, 200};

    /** {@code column[c][frame]}. */
    final byte[][] column;

    /** The repeat row, or {@code R} for a tune that plays once. */
    final int repeat;

    /**
     * The effects used: bits 3 to 0 for the effects, bit 4 for deferred
     * starts, bits 5 to 7 for mappings, cuts and copy from frame (SPEC.md
     * 3.3), and above these {@link #SYNCS} to {@link #PITCH_CUTS}.
     */
    final int effects;

    /**
     * The lookup tables. Transformation n is at index n - 1, and its entry k
     * is the result for value k (SPEC.md 3.4).
     */
    final List<byte[]> transformations;

    /** The cuts. Cut n is at index n - 1 (SPEC.md 3.5). */
    final List<Cut> cuts;

    /** The claim list, or {@link Claims#NONE} (SPEC.md 3.6). */
    final Claims claims;

    /** The pitch block, or {@link Pitch#NONE} (SPEC.md 3.7). */
    final Pitch pitch;

    /**
     * The columns of a tune without transformations, cuts and claims.
     * {@code repeat} is the repeat row, or the number of frames for a tune
     * that plays once.
     */
    Columns(byte[][] column, int repeat, int effects) {
        this(column, repeat, effects, List.of());
    }

    /**
     * The same with transformations.
     */
    Columns(byte[][] column, int repeat, int effects, List<byte[]> transformations) {
        this(column, repeat, effects, transformations, List.of());
    }

    /** The same with transformations and cuts. */
    Columns(byte[][] column, int repeat, int effects, List<byte[]> transformations,
            List<Cut> cuts) {
        this(column, repeat, effects, transformations, cuts, Claims.NONE);
    }

    /** The same with transformations, cuts and a claim list. If the list is
     *  not empty, {@link #CLAIMS} is added to the effects. */
    Columns(byte[][] column, int repeat, int effects, List<byte[]> transformations,
            List<Cut> cuts, Claims claims) {
        this(column, repeat, effects, transformations, cuts, claims, Pitch.NONE);
    }

    /** The same with transformations, cuts, a claim list and a pitch block.
     *  If the block has a pair, {@link #PITCHES} is added to the effects. */
    Columns(byte[][] column, int repeat, int effects, List<byte[]> transformations,
            List<Cut> cuts, Claims claims, Pitch pitch) {
        this.column = column;
        this.repeat = repeat;
        this.effects = effects | (claims.empty() ? 0 : CLAIMS) | (pitch.empty() ? 0 : PITCHES);
        this.transformations = List.copyOf(transformations);
        this.cuts = List.copyOf(cuts);
        this.claims = claims;
        this.pitch = pitch;
    }

    /** The number of columns, which is also the size of a row in bytes. */
    int count() {
        return column.length;
    }

    /** Whether a table with these effects has mapping columns. */
    static boolean maps(int effects) {
        return (effects & MAPS) != 0;
    }

    /** Whether it has cut columns. */
    static boolean cuts(int effects) {
        return (effects & CUTS) != 0;
    }

    /** Whether a row starts copy from frame. */
    static boolean copies(int effects) {
        return (effects & COPIES) != 0;
    }

    /** Whether a row syncs a voice, at its frame or by a sync target (SPEC.md
     *  3.3.5). */
    static boolean syncs(int effects) {
        return (effects & SYNCS) != 0;
    }

    /** Whether the file is of version 14, with sync lengths in bit 4 of the
     *  coarse columns (SPEC.md 3.3.5). */
    static boolean evens(int effects) {
        return (effects & EVENS) != 0;
    }

    /** Whether the table has sync length columns (SPEC.md 1.12.2, 3.3.5). */
    static boolean lengths(int effects) {
        return (effects & LENGTHS) != 0;
    }

    /** Whether the tune has a claim list (SPEC.md 3.3.5, 3.6). */
    static boolean claims(int effects) {
        return (effects & CLAIMS) != 0;
    }

    /** Whether the table has the bar column (SPEC.md 3.3.5). */
    static boolean bar(int effects) {
        return (effects & BAR) != 0;
    }

    /** Whether the table has the pitch columns (SPEC.md 1.14, 3.3.5). */
    static boolean pitches(int effects) {
        return (effects & PITCHES) != 0;
    }

    /** Whether a pitch source can have a cut and a deferred start. */
    static boolean pitchCuts(int effects) {
        return (effects & PITCH_CUTS) != 0;
    }

    /** The number of columns of a table with these effects: 30, plus 4 for
     *  mappings, 4 for cuts, 12 for pitches, 3 for sync lengths and 1 for the
     *  bar (SPEC.md 3.3.5). */
    static int count(int effects) {
        return C + (maps(effects) ? 4 : 0) + (cuts(effects) ? 4 : 0)
                + (pitches(effects) ? Pitch.COLUMNS : 0) + (lengths(effects) ? 3 : 0)
                + (bar(effects) ? 1 : 0);
    }

    /** The bar column, which is the last, or -1 if the table does not have
     *  one. */
    static int bar(int effects, int columns) {
        return bar(effects) ? columns - 1 : -1;
    }

    /** The sync length column of voice {@code v}, or -1 if the table does not
     *  have one (SPEC.md 1.12.2). */
    static int length(int effects, int v) {
        return lengths(effects) ? count(effects & (MAPS | CUTS | PITCHES)) + v : -1;
    }

    /** The first of the twelve pitch columns, or -1 if the table does not have
     *  them (SPEC.md 1.14). */
    static int pitch(int effects) {
        return pitches(effects) ? count(effects & (MAPS | CUTS)) : -1;
    }

    /** The mapping column of effect {@code i}, or -1 if the table does not
     *  have one (SPEC.md 1.10). */
    static int mapping(int effects, int i) {
        return maps(effects) ? MAPPING + i : -1;
    }

    /** The cut column of effect {@code i}, or -1 if the table does not have
     *  one. It is 34 + i after mapping columns, and 30 + i without them
     *  (SPEC.md 1.11.1). */
    static int cut(int effects, int i) {
        return cuts(effects) ? (maps(effects) ? CUT : MAPPING) + i : -1;
    }

    /** R0 to R13 in one frame of a dump, without the flag bits, and -1 for
     *  R13 if the dump does not write it. */
    static int[] registers(YmDump.Song song, int frame) {
        byte[][] r = song.registers();
        int[] out = new int[14];
        for (int i = 0; i < 14; i++) {
            out[i] = r[i][frame] & MASK[i];
        }
        if ((r[13][frame] & 0xFF) == 0xFF) {
            out[13] = -1;
        }
        return out;
    }

    /** How many frames a source of this many rows runs, rounded up. A
     *  sixteenth of a frame is added first, because the source starts a
     *  little after the beginning of its frame. A count of 0 is 256 (SPEC.md
     *  1.9.1, 6.4). */
    static int duration(int rows, int select, int count, int frameRate) {
        long divisor = (long) PRESCALER[select] * (count == 0 ? 256 : count);
        long scaled = (long) rows * divisor * frameRate + MFP / 16;
        return (int) ((scaled + MFP - 1) / MFP);
    }
}
