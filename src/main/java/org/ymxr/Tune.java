package org.ymxr;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.SortedMap;
import java.util.TreeMap;
import org.dtx.Dtx;
import org.dtx.Dtx1;
import org.dtx.Dtx3;
import org.dtx.Dtx4;
import org.dtx.Packager;
import org.dtx.Packer;
import org.dtx.St4;
import org.dtx.Table;

/**
 * A tune file: metadata, DTX3 to DTX6 tune table and DTX1 sources
 * (SPEC.md 3.3).
 * Version 10 adds optional transformation tables, and version 11 a cut
 * index; identity-only tunes under the whole table use version 9. Files
 * contain data alone; {@link Bound} adds DTX's reader for playback
 * (doc/BINARIES.md).
 *
 * <pre>
 *  offset  bytes  what it is
 *  0       4      YMXR
 *  4       2      the version, $0009, $000A where a row maps a value,
 *                 $000B where a row cuts a source, $000C where a row
 *                 starts copy from frame, or $000D where a row syncs a
 *                 voice
 *  6       2      the frame rate, in Hz
 *  8       1      effects used: bits 3 to 0 the effects, bit 4 a deferred
 *                 start, bit 5 the mapping columns, bit 6 the cut columns,
 *                 bit 7 copy from frame
 *  9       1      S, the source count, 0 to 127
 *  10      2      where the name begins, or zero where the tune has none
 *  12      4      where the DTX3 to DTX6 table begins
 *  16      4      versions 10 to 13: where the transformation index
 *                 begins, 0 in versions 11 to 13 where bit 5 is clear
 *  20      4      versions 11 to 13: where the cut index begins, 0 in
 *                 versions 12 and 13 where bit 6 is clear
 *  16..24  4S     the source index, at 16, at 20 in version 10 and at 24
 *                 in versions 11 to 13: where source 1 to S's DTX1 table
 *                 begins, and where bit 7 is set entry S 0, copy from
 *                 frame
 *          ..     the name, its bytes and a zero, where there is one
 *          ..     where bit 5 is set: the transformation index, on a long,
 *                 a word T and T longs, each where a transformation begins
 *                 counted from the index's first byte; then the T
 *                 transformations, each on a long, a word E and E entries
 *          ..     where bit 6 is set: the cut index, on a long, a word U and U
 *                 cuts, each a long first row and a long last row
 *          ..     the DTX3 to DTX6 table, on a long
 *          ..     the DTX1 tables, each on a long
 * </pre>
 *
 * Every offset but the T offsets of the transformation index counts from
 * the file's first byte. The name reads as the dump or the YMXS file
 * titles the tune, in UTF-8 and ended by a zero byte. It lies between the
 * source index and the tables, so its offset fits the word at 10.
 */
final class Tune {

    static final byte[] MAGIC = {'Y', 'M', 'X', 'R'};

    /**
     * The version written when a row selects a transformation and every
     * cut is the whole table. Its table has four mapping columns, and
     * header offset 16 points to the transformation index (SPEC.md 3.3.5).
     */
    static final int VERSION = 0x000A;

    /**
     * The version written when a row selects a cut 1 to 127: four cut columns, after the mapping columns where bit 5 of the
     * effects used is set, and the cut index at the header's long at 20
     * (SPEC.md 3.3.5).
     */
    static final int CUT = 0x000B;

    /**
     * The version written where a row starts copy from frame and syncs
     * no voice: the header of version 11, the mapping and the cut columns
     * where bits 5 and 6 of the effects used are set, and index entry S 0
     * (SPEC.md 3.1.7, 3.3.5).
     */
    static final int COPY = 0x000C;

    /**
     * The version written where a row syncs a voice, at its frame or
     * through a target of a sync, and every sync length is 1: the header
     * of version 12, bit 7 of the effects used where a row starts copy from
     * frame, and bit 5 of each coarse column read on every row (SPEC.md
     * 1.12, 3.3.5).
     */
    static final int SYNC = 0x000D;

    /** Version 13 with bit 4 of each coarse column read on every row, a
     *  sync length of 2 or 1, which a reader reads and a writer writes as
     *  version 15 (SPEC.md 1.12.2, 3.3.5). */
    static final int EVEN = 0x000E;

    /** The version written where a row has a sync length above 1:
     *  version 13 with the three sync length columns after the mapping and
     *  the cut columns (SPEC.md 1.12.2, 3.3.5). */
    static final int LENGTH = 0x000F;

    /** The highest supported version, written where a row claims or
     *  restores a timer: version 15 with the claim list at the header's
     *  long at 24 and the source index at 28, bit 15 of the word at 10 where
     *  a row syncs a voice and bit 14 where the table has the sync length
     *  columns (SPEC.md 3.3.5, 3.6). */
    static final int CLAIM = 0x0010;

    /** In version 16, the bits of the word at 10 that mark a tune that
     *  syncs a voice, a table with the sync length columns and a table
     *  with the bar column, and the bits of the name's offset (SPEC.md
     *  3.3). */
    static final int SYNC_MARK = 0x8000;
    static final int LENGTH_MARK = 0x4000;
    static final int BAR_MARK = 0x2000;
    static final int NAME_BITS = 0x1FFF;

    /** Writer version for identity-only tunes: thirty DTX3 columns without
     *  a transformation index. Deferred starts remain available (SPEC.md
     *  3.3.5). */
    static final int UNMAPPED = 0x0009;

    /** The first version with a deferred start: a file of version 8 reads
     *  as version 9 (SPEC.md 3.3.5). */
    static final int DEFERRED = 0x0008;

    /** The oldest version a reader reads: a file of version 7 has bit 3 of
     *  every control column at 0 (SPEC.md 3.3.5). */
    static final int OLDEST = 0x0007;

    /** The versions a reader reads, as its report names them. */
    static final String READS = OLDEST + ", " + DEFERRED + ", " + UNMAPPED + ", " + VERSION
            + ", " + CUT + ", " + COPY + ", " + SYNC + ", " + EVEN + ", " + LENGTH + " or "
            + CLAIM;

    /** Whether a reader reads a file of that version. */
    static boolean reads(int version) {
        return version >= OLDEST && version <= CLAIM;
    }

    /** The version of a table of those effects: 16 where the tune has a
     *  claim list, 15 where a row has a sync
     *  length above 1, 13 where a row syncs a voice, 12 where it copies from
     *  frame, 11 where it cuts a source, 10 where it maps a value and cuts
     *  none, and 9 otherwise (SPEC.md 3.3.5); and 14 for the columns of a
     *  file of version 14 read back. */
    static int version(int effects) {
        return Columns.claims(effects) || Columns.bar(effects) ? CLAIM : Columns.lengths(effects) ? LENGTH : Columns.evens(effects) ? EVEN
                : Columns.syncs(effects) ? SYNC
                : Columns.copies(effects) ? COPY
                : Columns.cuts(effects) ? CUT : Columns.maps(effects) ? VERSION : UNMAPPED;
    }

    /** The column count of a table of that version and effects byte: 34
     *  in version 10, 34 or 38 in version 11 by bit 5, 30, 34 or 38 in
     *  versions 12 to 14 by bits 5 and 6, 33, 37 or 41 in version 15, and
     *  30 in 7 to 9 (SPEC.md 3.3.3). */
    static int columns(int version, int effects) {
        return version >= CUT
                ? Columns.count(version == LENGTH ? effects | Columns.LENGTHS : effects)
                : version == VERSION ? Columns.MAPPED : Columns.C;
    }

    /**
     * Source-index offset: 16 in versions 7 to 9; 20 in version 10, after
     * the transformation-index pointer; 24 in versions 11 to 15, after the
     * cut-index pointer; 28 in version 16, after the claim list's pointer
     * (SPEC.md 3.3).
     */
    static int indexAt(int version) {
        return version == CLAIM ? CLAIMS_AT + 4 : version >= CUT ? CUTS_AT + 4
                : version == VERSION ? TRANSFORMATIONS_AT + 4 : INDEX_AT;
    }

    /** The first and the last version whose table is DTX2, which a reader
     *  reports with the tool that writes the tune again (SPEC.md 3.3.4). */
    static final int VERSION_DTX2 = 0x0003;
    static final int VERSION_DTX2_LAST = 0x0006;

    /** Bit 31 of a source's index entry: the source's rows are whole
     *  bytes and a player counts them (SPEC.md 3.1). */
    static final int COUNTED = 0x80000000;

    static final int FRAME_RATE_AT = 6;

    /** The largest frame rate the word at {@link #FRAME_RATE_AT} reads. A
     *  YMXS rate reaches 2,147,483,647 (YMXS, SPEC.md 1.3), so a writer
     *  reads this bound rather than writing the low sixteen bits of a
     *  rate above it. */
    static final int MOST_RATE = 65535;

    /** The most rows of a tune's table (SPEC.md 3.3.3): the 1,048,576 of a
     *  tune structure and the 192 of its padding, 3 rows before the repeat
     *  row and three copies of a loop of 63 (6.3). */
    static final int MOST_ROWS = (1 << 20) + 192;
    static final int EFFECTS_AT = 8;
    static final int COUNT_AT = 9;
    static final int NAME_AT = 10;
    static final int TABLE_AT = 12;

    /** Where the source index begins in versions 7 to 9, and the bytes of
     *  their header. */
    static final int INDEX_AT = 16;

    /**
     * Offset of the version 10 transformation-index pointer (SPEC.md
     * 3.3).
     */
    static final int TRANSFORMATIONS_AT = 16;

    /** Offset of the version 11 cut-index pointer (SPEC.md 3.3, 3.5.2). */
    static final int CUTS_AT = 20;

    /** Offset of the version 16 claim list's pointer (SPEC.md 3.3, 3.6). */
    static final int CLAIMS_AT = 24;

    /** The most bytes a name reaches, its zero aside. A longer one is cut
     *  to this: the player reads a name onto a screen of forty columns and
     *  an SNDH tag numbers its bytes in a word. */
    static final int MOST_NAME = 255;

    /** What a writer's ring reads where none is named: the writer chooses
     *  one of {@link #ringsOf} (SPEC.md 3.3.3). */
    static final int CHOOSE = 0;

    /** The period multiples a payload records: 1, 2 and 4 (DTX SPEC.md
     *  2.4 to 2.7). */
    static final int[] MULTIPLES = {1, 2, 4};

    /** The period of a table of {@code columns} columns packed at
     *  {@code unit}: the column count rounded up to a multiple of the unit,
     *  the least period DTX's packager writes at that unit (DTX abi.md 4).
     *  At unit 2 it is the column count where that is even, and one row
     *  more for the 33, 37 or 41 columns of version 15. */
    static int period(int columns, int unit) {
        return period(columns, unit, 1);
    }

    /** The period of the same table at a period multiple of
     *  {@code multiple}: the multiple of the column count rounded up to a
     *  multiple of the unit. */
    static int period(int columns, int unit, int multiple) {
        return (multiple * columns + unit - 1) / unit * unit;
    }

    /** The rings a writer chooses among for a table of {@code columns}
     *  columns packed at {@code unit}: two periods and each double of that,
     *  to 64 periods; at unit 2, 60 to 1,920 for thirty columns, and 68 to
     *  2,176 for thirty-four. The packager finds the period for each. */
    static int[] ringsOf(int columns, int unit) {
        return ringsOf(columns, unit, 1);
    }

    /** The same at a period multiple of {@code multiple}. */
    static int[] ringsOf(int columns, int unit, int multiple) {
        int[] rings = new int[6];
        for (int i = 0; i < rings.length; i++) {
            rings[i] = 2 * period(columns, unit, multiple) << i;
        }
        return rings;
    }

    /** The furthest the player reads a column from the row pointer: a
     *  16-bit displacement. */
    static final int REACH = 32767;

    /** The heading's words for a ring the writer chose: for the tune, and
     *  for the set it is a subtune of (tools.md 4.5, 4.7). */
    static final String CHOSE = ", the one the writer chose";
    static final String CHOSE_FOR_SET = ", the one the writer chose for the set";

    /** A table packed: its bytes, and the state block its reader needs. */
    record Packed(byte[] table, int state) {
    }

    /** A tune file written: the file, the row it repeats to, `R` where it
     *  plays once, its table, the table's rows and unit, and the
     *  sources' tables, rows and bytes the packing report reads (tools.md
     *  4.5). `plain` is the table packed without copies through each ring
     *  the writer chose among, by ring, and empty where a ring was named:
     *  a set's rings are chosen among these (tools.md 4.7). */
    record Written(byte[] file, int repeat, byte[] table, int frames, int unit, int multiple,
                   int sources, int sourceRows, int sourceBytes,
                   SortedMap<Integer, Packed> plain) {

        /** The same tune in another file, its table as it is. */
        Written withFile(byte[] other) {
            return new Written(other, repeat, table, frames, unit, multiple, sources,
                    sourceRows, sourceBytes, plain);
        }
    }

    private Tune() {
    }

    /** What a live column packs with by default: ST4 without copies from
     *  the literal stream (SPEC.md 3.3.3). */
    static List<Packer> packers() {
        return List.of(new St4());
    }

    /** What a live column packs with under {@code -copies}: ST4 with copies
     *  and without, the smaller kept, the copies searched for
     *  {@code seconds} beyond ST4's opening passes. */
    static List<Packer> packers(double seconds) {
        return List.of(new St4(), new St4(true, seconds));
    }

    /** The variant of a tune's table the flags name, and its cap:
     *  {@link Dtx#DTX3} under {@code -dtx3}, the default, {@link Dtx#DTX4}
     *  under {@code -dtx4}, {@link Dtx#DTX5} under {@code -dtx5} and
     *  {@link Dtx#DTX6} under {@code -dtx6}, and under {@code -dtx4} and
     *  {@code -dtx5} the T of {@code -capT}, 0 for no cap. The cap is 0
     *  under DTX3 and DTX6. */
    record Variant(int dtx, int cap) {

        /** Whether the variant packs a live column with MAAT: DTX4 to
         *  DTX6. */
        boolean maat() {
            return dtx != Dtx.DTX3;
        }

        /** Whether the variant has a cap: DTX4 and DTX5. */
        boolean capped() {
            return dtx == Dtx.DTX4 || dtx == Dtx.DTX5;
        }

        /** Whether the variant has calls inside a call: DTX5 and DTX6. */
        boolean nested() {
            return dtx >= Dtx.DTX5;
        }

        /** Why a table packs through a ring of {@code at} bytes where
         *  {@code -m} names another. */
        String ringNote(int at) {
            return "the ring is " + Report.count(at, "byte", "bytes") + (dtx == Dtx.DTX6
                    ? ": the ring of DTX6"
                    : ": a multiple of the period within the player's reach");
        }
    }

    /** The variant the packers write: that of the mark under {@code -dtx4}
     *  to {@code -dtx6}, and otherwise DTX3. */
    static Variant variant(List<Packer> packers) {
        return packers.get(0) instanceof Maat maat ? maat.variant() : DTX3;
    }

    /** The variant of {@code -dtx3}, the default. */
    static final Variant DTX3 = new Variant(Dtx.DTX3, 0);

    /** What the packing flags name: under {@code -dtx4} to {@code -dtx6}
     *  the mark of the variant with its cap, where {@code -copies} is
     *  ignored, and under {@code -dtx3} ST4 as {@link #packers()} and
     *  {@link #packers(double)} pack. */
    static List<Packer> packers(Variant variant, boolean copies, double seconds) {
        if (variant.maat()) {
            return List.of(new Maat(variant));
        }
        return copies ? packers(seconds) : packers();
    }

    /** The mark of DTX4 to DTX6 among the packers: the table is written as
     *  the variant, every live column a MAAT stream and at most the cap's
     *  tokens a refill of P rows reads, 0 for no cap (DTX SPEC.md 2.5), and
     *  under DTX5 and DTX6 at most {@link Dtx4#DEPTH} calls open at once
     *  (DTX SPEC.md 2.6, 2.7). DTX packs the live columns of a table in one
     *  call, so {@link #table} writes the table where the first packer is
     *  this one, and the call of {@link #pack} is an error.
     *  {@code packing} reads the live columns of a table before it is
     *  written, so the progress of {@link Watched} advances by a table
     *  where ST4 advances it by a column. */
    record Maat(Variant variant, java.util.function.IntConsumer packing) implements Packer {

        Maat(Variant variant) {
            this(variant, live -> { });
        }

        @Override
        public byte[] pack(byte[] column, int unit, int ring, int loop) {
            throw new UnsupportedOperationException("DTX" + variant.dtx() + " packs the live"
                    + " columns of a table in one call");
        }
    }


    /** The file: its table packed at `unit` through a ring of `ring` bytes,
     *  or the ring the writer chooses where `ring` is {@link #CHOOSE}, as a
     *  DTX3 file, or as a DTX4 to DTX6 file where the first packer is
     *  {@link Maat}. A DTX6 table packs through its one ring, {@link
     *  Dtx4#RING6}.
     *
     *  <p>The table is the tune's rows, the row it repeats to the tune's,
     *  and this adds no row. A column's bytes and its loop begin on a
     *  unit (DTX's R8.9), which {@link Padding} provides before
     *  the columns are made (SPEC.md 6, rule 6); a table that does not
     *  divide packs at unit 1. A constant column is its value, and each
     *  live column is packed by every packer named, the smallest kept:
     *  with copies from the literal stream and without, the smaller kept,
     *  where `-copies` names both. The table packs at a period of `C`
     *  rows, `C` its column count, the smallest DTX allows, since a refill
     *  decodes a period's rows of one column at once and a refill costs a
     *  period; the ring is a multiple of `C` for that. The writer packs the
     *  table with the first packer through each of {@link #ringsOf} the
     *  player reaches and keeps the one whose bytes and state block come to
     *  the least; with a second packer, it packs with every packer through
     *  the two that came to the least and keeps the one of those two that
     *  comes to the less. A ring named is the multiple of `C` nearest it
     *  within that reach. A loop longer than the ring is replayed at its
     *  exact rows by DTX's reader. */
    static Written write(Columns columns, Sources sources, int frameRate, int unit, int ring,
                         Report report) {
        return write(columns, sources, frameRate, unit, ring, packers(), report, "");
    }

    /** The same, with the tune named. */
    static Written write(Columns columns, Sources sources, int frameRate, int unit, int ring,
                         Report report, String name) {
        return write(columns, sources, frameRate, unit, ring, packers(), report, name);
    }

    /** The same, packed by the packers the tool's flags asked for. */
    static Written write(Columns columns, Sources sources, int frameRate, int unit, int ring,
                         List<Packer> packers, Report report) {
        return write(columns, sources, frameRate, unit, ring, packers, report, "");
    }

    /** The same, with the tune named. */
    static Written write(Columns columns, Sources sources, int frameRate, int unit, int ring,
                         List<Packer> packers, Report report, String name) {
        return write(columns, sources, frameRate, unit, 1, ring, packers, report, name);
    }

    /** The same, at a period multiple of {@code multiple}: the table packs
     *  at the least period of {@code multiple} times `C` rows or more. */
    static Written write(Columns columns, Sources sources, int frameRate, int unit,
                         int multiple, int ring, List<Packer> packers, Report report,
                         String name) {
        Written written = pack(columns, sources, frameRate, unit, multiple, ring, packers,
                report, name);
        packed(report, written, ring == CHOOSE ? CHOSE : "");
        return written;
    }

    static IllegalArgumentException tooManyRows(int rows) {
        return new IllegalArgumentException("the table is " + rows + " rows, and a tune's"
                + " table is " + MOST_ROWS + " at most (SPEC.md 3.3.3)");
    }

    /** The tune file {@link #write} writes, without the packing report: a
     *  set reports its tunes once their rings are chosen for it. */
    static Written pack(Columns columns, Sources sources, int frameRate, int unit, int ring,
                        List<Packer> packers, Report report, String name) {
        return pack(columns, sources, frameRate, unit, 1, ring, packers, report, name);
    }

    /** The same, at a period multiple of {@code multiple}. */
    static Written pack(Columns columns, Sources sources, int frameRate, int unit,
                        int multiple, int ring, List<Packer> packers, Report report,
                        String name) {
        if (frameRate < 1 || frameRate > MOST_RATE) {
            throw new IllegalArgumentException("a frame rate of " + frameRate
                    + ", and the frame rate is a word, 1 to " + MOST_RATE);
        }
        int frames = columns.column[0].length;
        if (frames > MOST_ROWS) {
            throw tooManyRows(frames);
        }
        int repeat = columns.repeat;
        // Padding runs before this in every tool (SPEC.md 6, rule 6), so a
        // table reaching here divides; one from a caller that skipped it
        // packs at unit 1, which the note reports.
        if (unit > 1 && (frames % unit != 0 || (repeat < frames && repeat % unit != 0))) {
            report.note("packed at unit 1: " + (frames % unit != 0 ? "the row count " + frames
                    : "the repeat row " + repeat) + " does not divide by " + unit);
            unit = 1;
        }
        int live = live(columns.column);
        Variant variant = variant(packers);
        boolean chosen = ring == CHOOSE;
        List<Integer> rings = new ArrayList<>();
        if (chosen) {
            rings = rings(live, columns.count(), unit, multiple, variant);
        } else {
            int at = ringOf(ring, live, columns.count(), unit, multiple, variant);
            if (at != ring) {
                report.note(variant.ringNote(at));
            }
            rings.add(at);
        }
        // The copies search is the most of a packing's time, so every ring
        // is tried with the first packer alone, and the two that come to the
        // least with every packer, where there is a second.
        int tried = packers.size() > 1 ? Math.min(2, rings.size()) : 1;
        Watched watched = new Watched(report, live * (chosen ? rings.size() : 0)
                + (packers.size() > 1 || !chosen ? live * packers.size() * tried : 0));
        List<Packer> first = List.of(watched.around(packers.get(0)));
        List<Packer> every = new ArrayList<>();
        for (Packer packer : packers) {
            every.add(watched.around(packer));
        }
        List<Integer> kept = rings;
        byte[] table = new byte[0];
        int at = 0;
        long least = Long.MAX_VALUE;
        SortedMap<Integer, Packed> plain = new TreeMap<>();
        if (chosen) {
            plain = candidates(columns.column, frames, repeat, unit, multiple, rings,
                    first.get(0), report);
            // in ring order, and the sort is stable: of two that come to the
            // same, the smaller ring is first
            List<java.util.Map.Entry<Integer, Packed>> cheapest =
                    new ArrayList<>(plain.entrySet());
            cheapest.sort(java.util.Comparator.comparingLong(
                    one -> one.getValue().table().length + (long) one.getValue().state()));
            Packed best = cheapest.get(0).getValue();
            least = best.table().length + (long) best.state();
            table = best.table();
            at = cheapest.get(0).getKey();
            // With one packer the pass above is the packing: its least is
            // the table.
            kept = new ArrayList<>();
            if (packers.size() > 1) {
                for (int i = 0; i < Math.min(tried, cheapest.size()); i++) {
                    kept.add(cheapest.get(i).getKey());
                }
                least = Long.MAX_VALUE;
            }
        }
        for (int one : kept) {
            byte[] made = table(columns.column, frames, repeat, unit, multiple, one, every);
            long cost = made.length + state(made);
            if (cost < least || cost == least && one < at) {
                least = cost;
                table = made;
                at = one;
            }
        }
        List<Sources.Source> all = sources.all();
        byte[][] tables = new byte[all.size()][];
        int sourceRows = 0;
        int sourceBytes = 0;
        for (int i = 0; i < tables.length; i++) {
            Sources.Source s = all.get(i);
            tables[i] = Dtx1.write(Table.of(s.rows(), s.repeat(), 1, s.columns()));
            sourceRows += s.rows();
            sourceBytes += tables[i].length;
        }
        byte[] named = named(name);
        int version = version(columns.effects);
        int index = indexAt(version);
        // Copy from frame is index entry S, after the tables (SPEC.md 3.1.7).
        int count = tables.length + (Columns.copies(columns.effects) ? 1 : 0);
        int after = index + 4 * count;
        int nameAt = named.length == 0 ? 0 : after;
        int here = align(after + named.length);
        // Place the transformations after the name, then the version 11
        // cut index, and the table after both. The table then ends at
        // source 1, as in version 9 (SPEC.md 3.4.3, 3.5.3).
        boolean maps = Columns.maps(columns.effects);
        byte[] block = maps ? transformations(columns.transformations) : new byte[0];
        int blockAt = here;
        here = align(here + block.length);
        byte[] cuts = Columns.cuts(columns.effects) ? cutIndex(columns.cuts) : new byte[0];
        int cutsAt = here;
        here = align(here + cuts.length);
        byte[] claims = version == CLAIM ? columns.claims.bytes() : new byte[0];
        int claimsAt = here;
        here = align(here + claims.length);
        int tableAt = here;
        here = align(here + table.length);
        int[] sourceAt = new int[tables.length];
        for (int i = 0; i < tables.length; i++) {
            sourceAt[i] = here;
            here = align(here + tables[i].length);
        }
        byte[] file = new byte[here];
        System.arraycopy(MAGIC, 0, file, 0, 4);
        putWord(file, 4, version);
        putWord(file, FRAME_RATE_AT, frameRate);
        file[EFFECTS_AT] = (byte) columns.effects;
        file[COUNT_AT] = (byte) count;
        // In version 16 the word at 10 marks the sync beside the name's
        // offset, as the bound tune does (SPEC.md 3.3).
        putWord(file, NAME_AT, nameAt | (version == CLAIM && Columns.syncs(columns.effects)
                ? SYNC_MARK : 0) | (version == CLAIM && Columns.lengths(columns.effects)
                ? LENGTH_MARK : 0) | (Columns.bar(columns.effects) ? BAR_MARK : 0));
        putLong(file, TABLE_AT, tableAt);
        if (version == CLAIM) {
            putLong(file, CLAIMS_AT, claimsAt);
            System.arraycopy(claims, 0, file, claimsAt, claims.length);
        }
        if (maps) {
            putLong(file, TRANSFORMATIONS_AT, blockAt);
            System.arraycopy(block, 0, file, blockAt, block.length);
        }
        if (Columns.cuts(columns.effects)) {
            putLong(file, CUTS_AT, cutsAt);
            System.arraycopy(cuts, 0, file, cutsAt, cuts.length);
        }
        System.arraycopy(named, 0, file, nameAt, named.length);
        for (int i = 0; i < tables.length; i++) {
            putLong(file, index + 4 * i,
                    sourceAt[i] | (all.get(i).counted() ? COUNTED : 0));
        }
        System.arraycopy(table, 0, file, tableAt, table.length);
        for (int i = 0; i < tables.length; i++) {
            System.arraycopy(tables[i], 0, file, sourceAt[i], tables[i].length);
        }
        return new Written(file, repeat < frames ? repeat : frames, table, frames, unit,
                multiple, tables.length, sourceRows, sourceBytes, plain);
    }

    /**
     * Encodes a transformation block from offset 0: word T, then T long
     * offsets relative to the block. Each aligned table has a word E
     * followed by E byte entries. The block itself starts on a
     * four-byte boundary (SPEC.md 3.4).
     */
    static byte[] transformations(List<byte[]> tables) {
        int here = align(2 + 4 * tables.size());
        int[] at = new int[tables.size()];
        for (int n = 0; n < tables.size(); n++) {
            at[n] = here;
            here = align(here + 2 + tables.get(n).length);
        }
        byte[] block = new byte[here];
        putWord(block, 0, tables.size());
        for (int n = 0; n < tables.size(); n++) {
            putLong(block, 2 + 4 * n, at[n]);
            putWord(block, at[n], tables.get(n).length);
            System.arraycopy(tables.get(n), 0, block, at[n] + 2, tables.get(n).length);
        }
        return block;
    }

    /** The cut index from offset 0: a word U, then each cut's first row
     *  and last row, a long each (SPEC.md 3.5.2). */
    static byte[] cutIndex(List<org.ymxs.YMXS.Cut> cuts) {
        byte[] index = new byte[2 + 8 * cuts.size()];
        putWord(index, 0, cuts.size());
        for (int n = 0; n < cuts.size(); n++) {
            putLong(index, 2 + 8 * n, cuts.get(n).first());
            putLong(index, 6 + 8 * n, cuts.get(n).last());
        }
        return index;
    }

    /** The table packed with `packer` through each of `rings`, by ring. A
     *  ring with no period at this unit and period multiple is left out,
     *  with a note (DTX abi.md 4): at a unit of 4 a period divides by 4.
     *
     *  @throws IllegalArgumentException where no ring has a period: DTX's
     *      message where there is one ring, as DTX6 has */
    static SortedMap<Integer, Packed> candidates(byte[][] column, int frames, int repeat,
                                                 int unit, int multiple, List<Integer> rings,
                                                 Packer packer, Report report) {
        SortedMap<Integer, Packed> plain = new TreeMap<>();
        for (int one : rings) {
            try {
                byte[] made = table(column, frames, repeat, unit, multiple, one,
                        List.of(packer));
                plain.put(one, new Packed(made, state(made)));
            } catch (IllegalArgumentException unbound) {
                if (rings.size() == 1) {
                    throw unbound;
                }
                report.note("a ring of " + one + " has no period at unit " + unit);
            }
        }
        if (plain.isEmpty()) {
            throw new IllegalArgumentException("no ring the writer chooses among has a"
                    + " period at unit " + unit + " (DTX abi.md 4)");
        }
        return plain;
    }

    /** The rings the writer chooses among for a table of `columns`
     *  columns packed at `unit`, `live` of them live: each of
     *  {@link #ringsOf} the player reaches, at a period multiple of
     *  `multiple`. */
    static List<Integer> rings(int live, int columns, int unit, int multiple) {
        List<Integer> rings = new ArrayList<>();
        for (int one : ringsOf(columns, unit, multiple)) {
            if (one <= reach(live)) {
                rings.add(one);
            }
        }
        return rings;
    }

    /** The same for a table of {@code variant}: the one ring of DTX6, and
     *  otherwise the rings above. */
    static List<Integer> rings(int live, int columns, int unit, int multiple,
                               Variant variant) {
        return variant.dtx() == Dtx.DTX6 ? List.of(Dtx4.RING6)
                : rings(live, columns, unit, multiple);
    }

    /**
     * Replaces the table, moves following sources by the size
     * difference and updates their index offsets. Earlier
     * transformation tables remain unchanged, and so does the entry of
     * copy from frame, 0 (SPEC.md 3.1.7, 3.3).
     */
    static byte[] withTable(byte[] file, byte[] table) {
        int tableAt = getLong(file, TABLE_AT);
        int count = (file[COUNT_AT] & 0xFF)
                - (Columns.copies(file[EFFECTS_AT] & 0xFF) ? 1 : 0);
        int index = indexAt(getWord(file, 4));
        int from = count == 0 ? file.length : getLong(file, index) & ~COUNTED;
        int to = align(tableAt + table.length);
        byte[] out = new byte[to + file.length - from];
        System.arraycopy(file, 0, out, 0, tableAt);
        System.arraycopy(table, 0, out, tableAt, table.length);
        System.arraycopy(file, from, out, to, file.length - from);
        for (int i = 0; i < count; i++) {
            int entry = getLong(out, index + 4 * i);
            putLong(out, index + 4 * i, ((entry & ~COUNTED) + to - from)
                    | (entry & COUNTED));
        }
        return out;
    }

    /**
     * What a name comes to in the file: its UTF-8 and a zero, cut to
     * {@link #MOST_NAME} bytes. A name of no printable characters writes
     * none, and the file records zero for it. Bytes under a space are
     * dropped, since a name reaches an ST screen and an SNDH tag.
     */
    private static byte[] named(String name) {
        StringBuilder kept = new StringBuilder();
        for (int i = 0; i < name.length(); i++) {
            char one = name.charAt(i);
            if (one >= ' ') {
                kept.append(one);
            }
        }
        byte[] said = kept.toString().strip()
                .getBytes(java.nio.charset.StandardCharsets.UTF_8);
        if (said.length == 0) {
            return said;
        }
        int cut = Math.min(said.length, MOST_NAME);
        // a cut lands on a whole character, so the name stays UTF-8
        while (cut > 0 && cut < said.length && (said[cut] & 0xC0) == 0x80) {
            cut--;
        }
        byte[] out = new byte[cut + 1];
        System.arraycopy(said, 0, out, 0, cut);
        return out;
    }

    /**
     * The name a tune file records, or an empty string where it records
     * none. A file of a version before the name reads as none, since the
     * word was zero there.
     */
    static String name(byte[] file) {
        if (file.length < INDEX_AT) {
            return "";
        }
        // in version 16 bits 15 and 14 of the word mark the sync (3.3)
        int at = getWord(file, NAME_AT) & (getWord(file, 4) == CLAIM ? NAME_BITS : 0xFFFF);
        if (at == 0 || at >= file.length) {
            return "";
        }
        int end = at;
        while (end < file.length && file[end] != 0) {
            end++;
        }
        return new String(file, at, end - at, java.nio.charset.StandardCharsets.UTF_8);
    }

    /** The columns as a DTX3 file, packed, or as a DTX4 to DTX6 file where
     *  the first packer is {@link Maat}. */
    static byte[] table(byte[][] column, int frames, int repeat, int unit, int multiple,
                        int ring, List<Packer> packers) {
        int rr = repeat < frames ? repeat : frames;
        Table table = Table.of(frames, rr, 1, column);
        if (packers.get(0) instanceof Maat maat) {
            maat.packing().accept(live(column));
            Variant variant = maat.variant();
            return switch (variant.dtx()) {
                case Dtx.DTX6 -> Dtx4.write6(table, unit, Dtx4.DEPTH, multiple);
                case Dtx.DTX5 -> Dtx4.write5(table, unit, ring, variant.cap(), Dtx4.DEPTH,
                        multiple);
                default -> Dtx4.write(table, unit, ring, variant.cap(), multiple);
            };
        }
        return Dtx3.write(table, packers, unit, ring, multiple);
    }

    /** What the payload of a tune's table defines, under DTX3 to DTX6
     *  (DTX SPEC.md 2.4 to 2.7): the variant, the ring, the unit, the
     *  period multiple, the cap of DTX4 and DTX5 or 0, D of DTX5 and DTX6
     *  or 0, a constant column's value in its column, and a live column's stream
     *  bytes in its column, -1 in a constant column's. */
    record Payload(int variant, int ring, int unit, int multiple, int cap, int depth,
                   long[] constants, int[] bytes) {

        /** The live columns. */
        int live() {
            int live = 0;
            for (int b : bytes) {
                live += b >= 0 ? 1 : 0;
            }
            return live;
        }

        /** Whether column {@code c} is live. */
        boolean live(int c) {
            return bytes[c] >= 0;
        }
    }

    /** What the payload of the DTX3 to DTX6 table {@code table}
     *  defines. */
    static Payload payload(byte[] table) {
        int size = table.length - Dtx.HEADER;
        int variant = Dtx.header(table).variant();
        if (variant != Dtx.DTX3) {
            Dtx4.Payload p = Dtx4.payload(table);
            int[] bytes = new int[p.map().length];
            for (int c = 0; c < bytes.length; c++) {
                bytes[c] = p.live(c) ? p.bytes(p.map()[c], size) : -1;
            }
            return new Payload(variant, p.ring(), p.unit(), p.multiple(), p.cap(),
                    variant == Dtx.DTX4 ? 0 : p.depth(), p.constants(), bytes);
        }
        Dtx3.Payload p = Dtx3.payload(table);
        int[] bytes = new int[p.map().length];
        for (int c = 0; c < bytes.length; c++) {
            bytes[c] = p.live(c) ? p.bytes(p.map()[c], size) : -1;
        }
        return new Payload(Dtx.DTX3, p.ring(), p.unit(), p.multiple(), 0, 0, p.constants(),
                bytes);
    }

    /** The state block a reader of this table needs, in bytes, as the
     *  format block of its image defines it (DTX abi.md 1). */
    static int state(byte[] table) {
        return getLong(Packager.image(table), Bound.FORMAT_AT + Bound.FORMAT_STATE_AT);
    }

    /** The columns whose values change, which DTX3 to DTX6 pack:
     *  every other is constant and is its value. */
    static int live(byte[][] column) {
        int live = 0;
        for (byte[] c : column) {
            for (byte b : c) {
                if (b != c[0]) {
                    live++;
                    break;
                }
            }
        }
        return live;
    }

    /** The widest ring the player reaches with `live` live columns: the
     *  last slot is that many less one rings past the first, through a
     *  16-bit displacement, and DTX3 bounds a ring at 32,512. DTX4 and
     *  DTX5 bound it at 32,768, and a DTX4 or DTX5 table is bound at DTX3's
     *  ring as well, so the rings of a writer are the same under each. The
     *  one ring of DTX6 is within the reach of any row. */
    static int reach(int live) {
        return Math.min(Dtx3.MAX_RING, live < 2 ? Dtx3.MAX_RING : REACH / (live - 1));
    }

    /**
     * A packer that reports how far through the packing a write is: every
     * packer the file is written with is one of these around it, and the
     * count runs over each pack of a live column. DTX packs the columns at
     * once, so the count is one every pack shares.
     */
    static final class Watched {

        private final Report report;
        private final int total;
        private final java.util.concurrent.atomic.AtomicInteger done =
                new java.util.concurrent.atomic.AtomicInteger();

        Watched(Report report, int total) {
            this.report = report;
            this.total = total;
        }

        Packer around(Packer inner) {
            if (inner instanceof Maat maat) {
                return new Maat(maat.variant(), live -> report.progress("packing the columns",
                        done.getAndAdd(live), total));
            }
            return new Packer() {
                @Override
                public byte[] pack(byte[] column, int unit, int ring, int loop) {
                    report.progress("packing the columns", done.getAndIncrement(), total);
                    return inner.pack(column, unit, ring, loop);
                }

                @Override
                public boolean copies() {
                    return inner.copies();
                }
            };
        }
    }

    /** What the packing came to, a column at a time and in all. */
    static void packed(Report report, Written written, String chose) {
        if (!report.says()) {
            return;
        }
        byte[] table = written.table();
        int frames = written.frames();
        int columns = Dtx.header(table).columns();
        int effects = marked(written.file());
        Payload payload = payload(table);
        report.say("the table: " + Report.count(columns, "column", "columns") + " of "
                + Report.count(frames, "row", "rows") + ", "
                + Report.count((long) columns * frames, "byte", "bytes") + ", packed at unit "
                + written.unit() + (payload.multiple() > 1 ? " and period multiple "
                + payload.multiple() : "") + " through a ring of " + payload.ring()
                + (payload.variant() == Dtx.DTX6 ? "" : chose)
                + ", " + Report.count(payload.live(), "live column", "live columns")
                + (payload.variant() == Dtx.DTX3 ? "" : ", as DTX" + payload.variant()
                + (payload.cap() > 0 ? " under a cap of " + payload.cap() : "")
                + (payload.depth() > 0 ? ", D of " + payload.depth() : "")));
        for (int c = 0; c < columns; c++) {
            if (!payload.live(c)) {
                report.row(name(c, effects), String.format(Locale.ROOT, "%7d -> constant %d",
                        frames, payload.constants()[c]));
                continue;
            }
            int bytes = payload.bytes()[c];
            report.row(name(c, effects), String.format(Locale.ROOT, "%7d -> %6d bytes  (%5.1f%%)",
                    frames, bytes, 100.0 * bytes / frames));
        }
        report.say("the sources: " + Report.count(written.sources(), "table", "tables") + " of "
                + Report.count(written.sourceRows(), "row", "rows") + ", "
                + Report.count(written.sourceBytes(), "byte", "bytes"));
        int raw = columns * frames;
        report.say(String.format(Locale.ROOT, "packed %s into %d (%.1f%%), the state block %s,"
                        + " the file %s",
                Report.count(raw, "byte", "bytes"), table.length, 100.0 * table.length / raw,
                Report.count(state(table), "byte", "bytes"),
                Report.count(written.file().length, "byte", "bytes")));
    }

    /** The effects byte of a tune file, with the bits above it of the
     *  marks of the word at 10 in version 16: the sync length columns and
     *  the bar column (SPEC.md 3.3). */
    static int marked(byte[] file) {
        int effects = file[EFFECTS_AT] & 0xFF;
        if (getWord(file, 4) == CLAIM) {
            int marks = getWord(file, NAME_AT);
            effects |= ((marks & LENGTH_MARK) != 0 ? Columns.LENGTHS : 0)
                    | ((marks & BAR_MARK) != 0 ? Columns.BAR : 0);
        }
        return effects;
    }

    /**
     * Column label for a report, in the layout of a table that maps a
     * value and cuts a source: register number, effect and part, effect
     * mapping, or effect cut (SPEC.md 1).
     */
    static String name(int c) {
        if (c < Columns.EFFECT) {
            return "R" + c;
        }
        if (c >= Columns.LENGTH) {
            return "voice " + (char) ('A' + c - Columns.LENGTH) + " sync length";
        }
        if (c >= Columns.CUT) {
            return "effect " + (c - Columns.CUT) + " cut";
        }
        if (c >= Columns.MAPPING) {
            return "effect " + (c - Columns.MAPPING) + " mapping";
        }
        int effect = (c - Columns.EFFECT) / 4;
        return "effect " + effect + " " + switch ((c - Columns.EFFECT) % 4) {
            case 0 -> "target";
            case 1 -> "source";
            case 2 -> "timer control";
            default -> "timer count";
        };
    }

    /** Column label for a report in the table of those effects, whose cut
     *  columns are 30 to 33 where it has no mapping columns, whose sync
     *  length columns follow the groups it has, and whose bar column is
     *  the last (SPEC.md 1.12.2, 1.13, 3.3.5). */
    static String name(int c, int effects) {
        if (Columns.bar(effects) && c == Columns.count(effects) - 1) {
            return "the bar";
        }
        int length = Columns.length(effects, 0);
        if (length >= 0 && c >= length) {
            return name(Columns.LENGTH + c - length);
        }
        if (c >= Columns.MAPPING && Columns.cuts(effects) && !Columns.maps(effects)) {
            return "effect " + (c - Columns.MAPPING) + " cut";
        }
        return name(c);
    }

    /** The ring a table of `columns` columns packed at `unit` packs
     *  through: the multiple of the period nearest `ring`, at least two
     *  periods and at most what the player reaches with `live` live
     *  columns. */
    static int ringOf(int ring, int live, int columns, int unit) {
        return ringOf(ring, live, columns, unit, 1);
    }

    /** The same at a period multiple of `multiple`. */
    static int ringOf(int ring, int live, int columns, int unit, int multiple) {
        int period = period(columns, unit, multiple);
        int nearest = Math.round((float) ring / period) * period;
        return Math.max(2 * period, Math.min(reach(live) / period * period, nearest));
    }

    /** The same for a table of {@code variant}: under DTX6 its one ring. */
    static int ringOf(int ring, int live, int columns, int unit, int multiple,
                      Variant variant) {
        return variant.dtx() == Dtx.DTX6 ? Dtx4.RING6
                : ringOf(ring, live, columns, unit, multiple);
    }

    static int align(int at) {
        return (at + 3) & ~3;
    }

    static void putWord(byte[] b, int at, int value) {
        b[at] = (byte) (value >> 8);
        b[at + 1] = (byte) value;
    }

    static void putLong(byte[] b, int at, int value) {
        putWord(b, at, value >>> 16);
        putWord(b, at + 2, value);
    }

    static int getWord(byte[] b, int at) {
        return (b[at] & 0xFF) << 8 | (b[at + 1] & 0xFF);
    }

    static int getLong(byte[] b, int at) {
        return getWord(b, at) << 16 | getWord(b, at + 2);
    }
}
