package org.ymxr;

import java.util.List;
import org.dtx.Table;
import org.ymxs.YMXS.Cut;

/**
 * Tune columns, one byte per column per frame, plus the repeat row,
 * effects used, optional transformations and cuts (SPEC.md 1). Version 9
 * has thirty columns; version 10 adds four mapping columns, version 11
 * four cut columns after the mapping columns where the tune has them, and
 * version 15 three sync length columns after both. Mapping 0 uses source
 * values unchanged, and cut 0 is the whole table.
 *
 * <p>{@link Schema} encodes a YMXS tune; {@link Ym} imports a dump into
 * that structure. Constants here define register columns, set bits,
 * prescalers and source-duration arithmetic (doc/ymxs.md).
 */
final class Columns {

    /** The column count of versions 7 to 9, and a row's bytes there. */
    static final int C = 30;

    /** Every column of a table, each copied once: {@link Table#column}
     *  copies the column on each call, so a loop over the rows reads
     *  these. */
    static byte[][] of(Table table) {
        byte[][] columns = new byte[table.columns()][];
        for (int c = 0; c < columns.length; c++) {
            columns[c] = table.column(c);
        }
        return columns;
    }

    /**
     * The first mapping column. Effect i uses column 30 + i in version
     * 10 (SPEC.md 1.10).
     */
    static final int MAPPING = 30;

    /**
     * The version 10 column count, including four mapping columns
     * (SPEC.md 3.3.5).
     */
    static final int MAPPED = 34;

    /** The first cut column where the tune maps a value, and the column
     *  count of a table that maps a value and cuts a source (SPEC.md
     *  3.3.5). Where the tune maps none, the cut columns are 30 to 33. */
    static final int CUT = 34;
    static final int ALL = 38;

    /** The first sync length column in the layout of 41 a writer writes
     *  the rows in, voice A's, before the groups a tune leaves unused are
     *  dropped; and that layout's column count (SPEC.md 1.12.2). */
    static final int LENGTH = 38;
    static final int WHOLE = 41;

    /** The most steps a sync keeps a voice's period at 0: a sync length
     *  column is the length less 1 in four bits (SPEC.md 1.12.2). */
    static final int MOST_SYNC_LENGTH = 16;

    /** The cut limit: cut numbers 1 to 127 select a cut of the index; 0 is
     *  the whole table (SPEC.md 1.11). */
    static final int MOST_CUTS = 127;

    /** The rows the counted handler counts, in a word: of a cut, and of a
     *  source that fills its byte (SPEC.md section 8). */
    static final int MOST_COUNTED_ROWS = 65535;

    /** The rows of a source of two or three columns: a player keeps the
     *  stride of its columns, align(R), in a word (SPEC.md 3.1.3, section
     *  8). */
    static final int MOST_WIDE_ROWS = 65534;

    /**
     * The transformation limit: mapping numbers 1 to 127 select
     * lookups; 0 selects identity (SPEC.md 1.10).
     */
    static final int MOST_TRANSFORMATIONS = 127;

    /**
     * The entry-count limit for a transformation: one entry per byte
     * key (SPEC.md 3.4).
     */
    static final int MOST_ENTRIES = 256;

    /** The first effect's target column; four columns an effect. */
    static final int EFFECT = 14;

    static final int TIMER_RESET = 0x40;
    static final int PLACE_RESET = 0x20;
    /** Bit 3 of the control column, a deferred start (SPEC.md 1.9, 4.8). */
    static final int DEFERRED = 0x08;
    /** Bit 4 of the effects used: a row defers a start (SPEC.md 3.3). */
    static final int DEFERS = 0x10;
    /**
     * Effects-used bit 5: version 10 mapping columns and transformation
     * block are present (SPEC.md 3.3).
     */
    static final int MAPS = 0x20;
    /** Effects-used bit 6: version 11, its cut columns and cut index
     *  (SPEC.md 3.3). */
    static final int CUTS = 0x40;
    /** Effects-used bit 7: version 12, a row starts copy from frame, the
     *  last entry of the source index (SPEC.md 3.1.7, 3.3). */
    static final int COPIES = 0x80;
    /** A bit above the effects byte, which the file leaves out: a row
     *  syncs a voice, at its frame or through a target of a sync, which
     *  version 13 marks (SPEC.md 1.12, 3.3.5). */
    static final int SYNCS = 0x100;
    /** Bit 5 of a coarse column, 1, 3 or 5, in version 13: the row syncs
     *  the voice, read on every row (SPEC.md 1.2.2, 1.12). */
    static final int SYNC = 0x20;
    /** A bit above the effects byte, which the file leaves out: a tune
     *  file of version 14, whose bit 4 of a coarse column is a sync length
     *  of 2, read on every row (SPEC.md 1.12.2, 3.3.5). */
    static final int EVENS = 0x200;
    /** Bit 4 of a coarse column, 1, 3 or 5, in version 14: the voice's
     *  sync length in the row is 2, and 1 where the bit is 0 (SPEC.md
     *  1.2.2, 1.12.2). */
    static final int EVEN = 0x10;
    /** A bit above the effects byte, which the file leaves out: a row has
     *  a sync length above 1, and the table has the three sync length
     *  columns, which version 15 marks (SPEC.md 1.12.2, 3.3.5). */
    static final int LENGTHS = 0x400;
    /** A bit above the effects byte, which the file leaves out: the tune
     *  has a claim list, which version 16 marks (SPEC.md 3.3.5, 3.6). */
    static final int CLAIMS = 0x800;
    /** A bit above the effects byte, which the file leaves out: the table
     *  has the bar column after every other column, which bit 13 of the
     *  word at 10 marks in version 16 (SPEC.md 3.3.5). */
    static final int BAR = 0x1000;
    /** The frames a value of the bar column covers: a group of rows from
     *  a row that divides by 4. */
    static final int BAR_ROWS = 4;
    /** The cycles of a unit of the bar column: a value V is 2V lines of
     *  512 cycles. */
    static final int BAR_SHIFT = 10;
    /** The first target of a sync, `syncToneA`; 26 and 27 are `syncToneB`
     *  and `syncToneC` (SPEC.md 2.1). */
    static final int SYNC_TARGET = 25;

    /** Bit 4 of a control column: the count column beside it is 0, and
     *  that 0 is the value the MFP counts 256 for (SPEC.md 1.1, 1.9). */
    static final int COUNT_VALUE = 0x10;

    /** The register bits a YM dump uses for its flags, masked off. */
    static final int[] MASK = {0xFF, 0x0F, 0xFF, 0x0F, 0xFF, 0x0F, 0x1F, 0x3F,
                               0x1F, 0x1F, 0x1F, 0xFF, 0xFF, 0x0F};

    /** The column of a source's row the marker is in, a target
     *  (SPEC.md 2.1): the column whose register reads seven bits or fewer,
     *  and -1 where every column writes a register that reads all eight,
     *  which is a counted source (3.1.6). Targets 0 to 13 write one
     *  register, so the marker is in their one column where the
     *  register leaves bit 7 and the source is counted where it does not;
     *  14 to 19 mark the coarse nibble, 20, `setEnvelope`, writes two
     *  whole bytes and is counted, 21 marks the envelope shape, 22 to 24
     *  the noise period, and 25 to 27, the targets of a sync, the coarse
     *  nibble. */
    static final int[] MARKER = {-1, 0, -1, 0, -1, 0, 0, -1, 0, 0, 0, -1, -1, 0,
                                 1, 1, 1, 1, 1, 1, -1, 2, 0, 0, 0, 1, 1, 1};

    /** Bits 7 and 6 of R7, the directions of the two I/O ports, which an
     *  Atari ST writes as 1 (SPEC.md 1.4.2). A row's write reads them
     *  from the player; a tick of a counted source on `setR7` writes the
     *  row whole, so a writer sets them in every row of such a source
     *  (rule 2(f)). */
    static final int PORTS = 0xC0;

    /** The target whose register is R7, the mixer (SPEC.md 2.1). */
    static final int MIXER_TARGET = 7;

    /**
     * The largest setR7 lookup key. Keys use bits 5 to 0; stored key k
     * is k + 192, with both port-direction bits set (SPEC.md 6, rule
     * 2(f)).
     */
    static final int MOST_MIXER_KEY = ~PORTS & 0xFF;

    /** A column that fills its byte, and the column and bit beside it that
     *  keep its 0 a value (SPEC.md 1.1). */
    static final int[] BESIDE_COLUMN = {1, -1, 3, -1, 5, -1, -1, -1, -1, -1, -1, 13, 13};
    static final int[] BESIDE_BIT = {0x40, 0, 0x40, 0, 0x40, 0, 0, 0, 0, 0, 0, 0x40, 0x20};

    static final int MFP = 2457600;
    static final int[] PRESCALER = {0, 4, 10, 16, 50, 64, 100, 200};

    /** {@code column[c][frame]}. */
    final byte[][] column;

    /** The row the tune repeats to, `R` where it does not. */
    final int repeat;

    /**
     * Effects used: bits 3 to 0 select effects, bit 4 marks deferred
     * starts, and bit 5 marks version 10 mapping columns (SPEC.md 3.3).
     */
    final int effects;

    /**
     * Optional lookup tables: transformation n is at index n - 1 and
     * key k selects entry k. Empty with thirty columns (SPEC.md 3.4).
     */
    final List<byte[]> transformations;

    /** The cut index: cut n is at index n - 1, and empty below version 11
     *  (SPEC.md 3.5). */
    final List<Cut> cuts;

    /** The claim list, {@link Claims#NONE} below version 16 (SPEC.md 3.6). */
    final Claims claims;

    /**
     * Builds columns directly: {@code column[c][frame]}, repeat row or
     * frame count for a tune played once, and effects used. This
     * constructor uses identity without transformation tables.
     */
    Columns(byte[][] column, int repeat, int effects) {
        this(column, repeat, effects, List.of());
    }

    /**
     * Builds columns with the lookup tables selected by their mapping
     * columns. Transformation n is at index n - 1.
     */
    Columns(byte[][] column, int repeat, int effects, List<byte[]> transformations) {
        this(column, repeat, effects, transformations, List.of());
    }

    /** Builds columns with the lookup tables and the cuts their columns
     *  select: transformation n and cut n are at index n - 1. */
    Columns(byte[][] column, int repeat, int effects, List<byte[]> transformations,
            List<Cut> cuts) {
        this(column, repeat, effects, transformations, cuts, Claims.NONE);
    }

    /** Builds columns with the lookup tables, the cuts and the claim list;
     *  the effects carry {@link #CLAIMS} where the list has an entry or a
     *  claim at init. */
    Columns(byte[][] column, int repeat, int effects, List<byte[]> transformations,
            List<Cut> cuts, Claims claims) {
        this.column = column;
        this.repeat = repeat;
        this.effects = effects | (claims.empty() ? 0 : CLAIMS);
        this.transformations = List.copyOf(transformations);
        this.cuts = List.copyOf(cuts);
        this.claims = claims;
    }

    /** The column count, 30, 34 or 38, or 33, 37 or 41 in version 15, and
     *  a row's bytes. */
    int count() {
        return column.length;
    }

    /** Whether the effects byte marks the mapping columns, bit 5. */
    static boolean maps(int effects) {
        return (effects & MAPS) != 0;
    }

    /** Whether the effects byte marks the cut columns, bit 6. */
    static boolean cuts(int effects) {
        return (effects & CUTS) != 0;
    }

    /** Whether the effects byte marks copy from frame, bit 7. */
    static boolean copies(int effects) {
        return (effects & COPIES) != 0;
    }

    /** Whether a row syncs a voice, at its frame or through a target of a
     *  sync: the bit above the effects byte (SPEC.md 3.3.5). */
    static boolean syncs(int effects) {
        return (effects & SYNCS) != 0;
    }

    /** Whether the file is of version 14, whose bit 4 of a coarse column
     *  is a sync length: the bit above the effects byte that version 14
     *  marks (SPEC.md 3.3.5). */
    static boolean evens(int effects) {
        return (effects & EVENS) != 0;
    }

    /** Whether the table has the sync length columns: the bit above the
     *  effects byte that version 15 marks (SPEC.md 1.12.2, 3.3.5). */
    static boolean lengths(int effects) {
        return (effects & LENGTHS) != 0;
    }

    /** Whether the tune has a claim list: the bit above the effects byte
     *  that version 16 marks (SPEC.md 3.3.5, 3.6). */
    static boolean claims(int effects) {
        return (effects & CLAIMS) != 0;
    }

    /** Whether the table has the bar column: the bit above the effects
     *  byte that bit 13 of the word at 10 marks in version 16 (SPEC.md
     *  3.3.5). */
    static boolean bar(int effects) {
        return (effects & BAR) != 0;
    }

    /** The column count of a table of that effects byte: 30, with four
     *  mapping columns where bit 5 is 1, four cut columns where bit 6 is 1,
     *  three sync length columns in version 15 and the bar column (SPEC.md
     *  3.3.5). */
    static int count(int effects) {
        return C + (maps(effects) ? 4 : 0) + (cuts(effects) ? 4 : 0)
                + (lengths(effects) ? 3 : 0) + (bar(effects) ? 1 : 0);
    }

    /** The bar column, the last, or -1 where the table has none. */
    static int bar(int effects, int columns) {
        return bar(effects) ? columns - 1 : -1;
    }

    /** Voice v's sync length column, after the mapping and the cut columns,
     *  or -1 where the table has none (SPEC.md 1.12.2). */
    static int length(int effects, int v) {
        return lengths(effects) ? C + (maps(effects) ? 4 : 0) + (cuts(effects) ? 4 : 0) + v
                : -1;
    }

    /** Effect i's mapping column, 30 + i, or -1 where the table has no
     *  mapping columns (SPEC.md 1.10). */
    static int mapping(int effects, int i) {
        return maps(effects) ? MAPPING + i : -1;
    }

    /** Effect i's cut column, 30 + i where the tune maps no value and
     *  34 + i where it maps one, or -1 where the table has no cut columns
     *  (SPEC.md 1.11.1). */
    static int cut(int effects, int i) {
        return cuts(effects) ? (maps(effects) ? CUT : MAPPING) + i : -1;
    }

    /** R0 to R13 of one frame with the dump's flag bits masked off, and -1
     *  for R13 where the dump does not write it. */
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

    /** The frames a source of `rows` rows runs for at a rate, rounded up,
     *  with a sixteenth of a frame added for a start that falls inside the
     *  frame it begins in. A count of 0 is the 256 the MFP counts
     *  (SPEC.md 1.9.1, 6.4). */
    static int duration(int rows, int select, int count, int frameRate) {
        long divisor = (long) PRESCALER[select] * (count == 0 ? 256 : count);
        long scaled = (long) rows * divisor * frameRate + MFP / 16;
        return (int) ((scaled + MFP - 1) / MFP);
    }
}
