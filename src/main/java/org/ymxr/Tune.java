package org.ymxr;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.SortedMap;
import java.util.TreeMap;
import org.dtx.Dtx;
import org.dtx.Dtx1;
import org.dtx.Dtx3;
import org.dtx.Dtx4;
import org.dtx.Dtx7;
import org.dtx.Packager;
import org.dtx.Packer;
import org.dtx.St4;
import org.dtx.Table;

/**
 * A tune file (SPEC.md 3.3). It has, in this order: the header, the index of
 * the sources, the name, the optional transformations, cuts, claim list and
 * pitch block, the DTX3 to DTX7 table of the tune, and a DTX1 table for each
 * source.
 * SPEC.md 3.3 has the offset of each field. A block begins on a long, and
 * offsets are from the first byte of the file, except for those inside the
 * transformation index.
 *
 * <p>The file only has data. To play it, bind it first, which adds DTX's
 * reader ({@link Bound}, doc/BINARIES.md).
 */
final class Tune {

    static final byte[] MAGIC = {'Y', 'M', 'X', 'R'};

    /**
     * The version with transformations and without cuts. The table has the
     * four mapping columns, and the header the offset of the transformation
     * index, at 16 (SPEC.md 3.3.5).
     */
    static final int VERSION = 0x000A;

    /**
     * The version with a cut 1 to 127. The table has four cut columns, after
     * the mapping columns if there are any, and the header the offset of the
     * cut index, at 20 (SPEC.md 3.3.5).
     */
    static final int CUT = 0x000B;

    /**
     * The version with copy from frame and without a sync. The header is that
     * of version 11. The mapping and the cut columns are there if bits 5 and
     * 6 of the effects used are set. Entry S of the source index is 0
     * (SPEC.md 3.1.7, 3.3.5).
     */
    static final int COPY = 0x000C;

    /**
     * The version with a sync, at a frame or by a sync target, with all sync
     * lengths 1. The header is that of version 12, and bit 7 of the effects
     * used is set if there is copy from frame. Bit 5 of the coarse columns is
     * read in every row (SPEC.md 1.12, 3.3.5).
     */
    static final int SYNC = 0x000D;

    /** Version 13 with a sync length of 1 or 2 in bit 4 of the coarse
     *  columns. A reader reads it, but a writer writes version 15 instead
     *  (SPEC.md 1.12.2, 3.3.5). */
    static final int EVEN = 0x000E;

    /** The version with a sync length above 1. It is version 13 with three
     *  sync length columns, after the mapping and cut columns (SPEC.md
     *  1.12.2, 3.3.5). */
    static final int LENGTH = 0x000F;

    /** The first version with a claim list or a bar column. The header has the
     *  offset of the claim list at 24, and the source index begins at 28. Bits
     *  15 to 13 of the word at 10 are marks for syncs, sync length columns and
     *  the bar column (SPEC.md 3.3.5, 3.6). */
    static final int CLAIM = 0x0010;

    /** The version with twelve pitch columns and a pitch block. The header has
     *  the offset of that block at 28, and the source index begins at 32. The
     *  rest is as in version 16 (SPEC.md 1.14, 3.3.5, 3.7). */
    static final int PITCH = 0x0011;

    /** The highest version, with a cut or a deferred start on a pitch source.
     *  The rest is as in version 17 (SPEC.md 1.11.1, 3.3.5, 3.7). */
    static final int PITCH_CUT = 0x0012;

    /** From version 16 on, the marks in the word at 10: the tune has a sync,
     *  the table has sync length columns, the table has a bar column. The other
     *  bits are the offset of the name (SPEC.md 3.3). */
    static final int SYNC_MARK = 0x8000;
    static final int LENGTH_MARK = 0x4000;
    static final int BAR_MARK = 0x2000;
    static final int NAME_BITS = 0x1FFF;

    /** The version of a tune without any of these: thirty columns and no
     *  transformation index. It can have deferred starts (SPEC.md 3.3.5). */
    static final int UNMAPPED = 0x0009;

    /** The first version with deferred starts. A file of version 8 is read as
     *  one of version 9 (SPEC.md 3.3.5). */
    static final int DEFERRED = 0x0008;

    /** The oldest version that a reader reads. In version 7, bit 3 of every
     *  control column is 0 (SPEC.md 3.3.5). */
    static final int OLDEST = 0x0007;

    /** The versions that a reader reads, as text for an error. */
    static final String READS = OLDEST + ", " + DEFERRED + ", " + UNMAPPED + ", " + VERSION
            + ", " + CUT + ", " + COPY + ", " + SYNC + ", " + EVEN + ", " + LENGTH + ", "
            + CLAIM + ", " + PITCH + " or " + PITCH_CUT;

    /** Whether a reader reads this version. */
    static boolean reads(int version) {
        return version >= OLDEST && version <= PITCH_CUT;
    }

    /** The version of a tune with these effects, the lowest one that has what
     *  the tune uses (SPEC.md 3.3.5). It is 18 for a cut or a deferred start on
     *  a pitch source, 17 for a pitch target, 16 for a claim list or a bar
     *  column, 15 for a sync length above 1, 13 for a sync, 12 for copy from
     *  frame, 11 for a cut, 10 for a transformation, and otherwise 9. Only
     *  columns that were read from a file of version 14 have that version
     *  again. */
    static int version(int effects) {
        return Columns.pitchCuts(effects) ? PITCH_CUT
                : Columns.pitches(effects) ? PITCH
                : Columns.claims(effects) || Columns.bar(effects) ? CLAIM
                : Columns.lengths(effects) ? LENGTH
                : Columns.evens(effects) ? EVEN
                : Columns.syncs(effects) ? SYNC
                : Columns.copies(effects) ? COPY
                : Columns.cuts(effects) ? CUT : Columns.maps(effects) ? VERSION : UNMAPPED;
    }

    /** The number of columns of a table of this version with these effects
     *  (SPEC.md 3.3.3). Versions 7 to 9 have 30 and version 10 has 34. From
     *  version 11 on there are 30, plus 4 for mappings, 4 for cuts, 12 for
     *  pitches, 3 for sync lengths and 1 for the bar, for those that the table
     *  has. */
    static int columns(int version, int effects) {
        return switch (version) {
            case PITCH, PITCH_CUT -> Columns.count(effects | Columns.PITCHES);
            case LENGTH -> Columns.count(effects | Columns.LENGTHS);
            default -> version >= CUT ? Columns.count(effects)
                    : version == VERSION ? Columns.MAPPED : Columns.C;
        };
    }

    /**
     * The offset of the source index. It comes after the header, which is a
     * long larger for each optional block: 16 in versions 7 to 9, 20 in
     * version 10, 24 in versions 11 to 15, 28 in version 16 and 32 in versions
     * 17 and 18 (SPEC.md 3.3).
     */
    static int indexAt(int version) {
        return version >= PITCH ? PITCH_AT + 4 : version == CLAIM ? CLAIMS_AT + 4
                : version >= CUT ? CUTS_AT + 4
                : version == VERSION ? TRANSFORMATIONS_AT + 4 : INDEX_AT;
    }

    /** The first and the last version with a DTX2 table. A reader reports
     *  these with the tool that writes the tune again (SPEC.md 3.3.4). */
    static final int VERSION_DTX2 = 0x0003;
    static final int VERSION_DTX2_LAST = 0x0006;

    /** Bit 31 of an entry of the source index: the rows of the source are
     *  whole bytes, without a marker, and the player counts them (SPEC.md
     *  3.1). */
    static final int COUNTED = 0x80000000;

    static final int FRAME_RATE_AT = 6;

    /** The highest frame rate that fits the word at {@link #FRAME_RATE_AT}.
     *  YMXS permits rates up to 2,147,483,647 (YMXS, SPEC.md 1.3), so a
     *  writer must check this. */
    static final int MOST_RATE = 65535;

    /** The highest number of rows of a table (SPEC.md 3.3.3). A tune
     *  structure has at most 1,048,576. Padding can add 192: 3 rows before
     *  the repeat row, and three copies of a loop of 63 rows (SPEC.md 6.3).
     */
    static final int MOST_ROWS = (1 << 20) + 192;
    static final int EFFECTS_AT = 8;
    static final int COUNT_AT = 9;
    static final int NAME_AT = 10;
    static final int TABLE_AT = 12;

    /** The offset of the source index in versions 7 to 9, which is also the
     *  size of their header. */
    static final int INDEX_AT = 16;

    /**
     * The offset of the field for the transformation index, from version 10
     * on (SPEC.md 3.3).
     */
    static final int TRANSFORMATIONS_AT = 16;

    /** The offset of the field for the cut index, from version 11 on (SPEC.md
     *  3.3, 3.5.2). */
    static final int CUTS_AT = 20;

    /** The offset of the field for the claim list, from version 16 on (SPEC.md
     *  3.3, 3.6). */
    static final int CLAIMS_AT = 24;

    /** The offset of the field for the pitch block, from version 17 on (SPEC.md
     *  3.3, 3.7). */
    static final int PITCH_AT = 28;

    /** The highest number of bytes of a name, without its zero. A longer name
     *  is cut. */
    static final int MOST_NAME = 255;

    /** The ring size with which the writer chooses one of {@link #ringsOf}
     *  (SPEC.md 3.3.3). */
    static final int CHOOSE = 0;

    /** If the unit is 1, 2 or 4, the units that DTX packs at. */
    static boolean unit(int unit) {
        return unit == 1 || unit == 2 || unit == 4;
    }

    /** The multiples of the period that a payload can have: 1, 2 and 4 (DTX
     *  SPEC.md 2.4 to 2.7). A DTX7 table does not have one. */
    static final int[] MULTIPLES = {1, 2, 4};

    /** The period of a DTX3, DTX4 or DTX5 table with this number of columns
     *  at this unit: the number of columns, rounded up to a multiple of the
     *  unit. This is the shortest that DTX's packager writes (DTX abi.md 4).
     *  For example, 33 columns at unit 2 have a period of 34 rows. */
    static int period(int columns, int unit) {
        return period(columns, unit, 1);
    }

    /** The same for a period multiple: the number of columns times
     *  {@code multiple}, rounded up to a multiple of the unit. */
    static int period(int columns, int unit, int multiple) {
        return (multiple * columns + unit - 1) / unit * unit;
    }

    /** The ring sizes from which a writer chooses: two periods, and that
     *  doubled again and again, up to 64 periods. At unit 2 that is 60 to
     *  1,920 bytes for 30 columns, and 68 to 2,176 for 34. */
    static int[] ringsOf(int columns, int unit) {
        return ringsOf(columns, unit, 1);
    }

    /** The same for a period multiple. */
    static int[] ringsOf(int columns, int unit, int multiple) {
        int[] rings = new int[6];
        for (int i = 0; i < rings.length; i++) {
            rings[i] = 2 * period(columns, unit, multiple) << i;
        }
        return rings;
    }

    /** How far from the row pointer the player can read a column, with a
     *  displacement of 16 bits. */
    static final int REACH = 32767;

    /** The words in the heading of a report if the writer chose the ring, for
     *  one tune or for a set (tools.md 4.5, 4.7). */
    static final String CHOSE = ", the one the writer chose";
    static final String CHOSE_FOR_SET = ", the one the writer chose for the set";

    /** A packed table and the size of the state block for its reader. */
    record Packed(byte[] table, int state) {
    }

    /** A tune file, with the figures for the packing report (tools.md 4.5):
     *  the repeat row, or {@code R} for a tune that plays once, the table,
     *  whether it was packed with {@code pairs} ({@link Variant}), its rows
     *  and unit, and the tables, rows and bytes of the sources. If the writer
     *  chose the ring, {@code plain} has the table for each ring that it
     *  tried, packed without copies. The ring of a set is chosen from these
     *  (tools.md 4.7). */
    record Written(byte[] file, int repeat, byte[] table, boolean pairs, int frames, int unit,
                   int multiple, int sources, int sourceRows, int sourceBytes,
                   SortedMap<Integer, Packed> plain) {

        /** The same tune in another file, with the same table. */
        Written withFile(byte[] other) {
            return new Written(other, repeat, table, pairs, frames, unit, multiple, sources,
                    sourceRows, sourceBytes, plain);
        }
    }

    private Tune() {
    }

    /** The default packer of a live column: ST4 without copies from the
     *  literal stream (SPEC.md 3.3.3). */
    static List<Packer> packers() {
        return List.of(new St4());
    }

    /** The packers for {@code -copies}: ST4 without copies and with them, of
     *  which the smaller result is used. The search for copies runs for this
     *  number of seconds after the first passes of ST4. */
    static List<Packer> packers(double seconds) {
        return List.of(new St4(), new St4(true, seconds));
    }

    /** The number of bytes in a refill of a DTX7 table. DTX also has refills
     *  of 16 bytes, but with one size a reader can play every DTX7 tune of
     *  its unit, as a host player and a set need (SPEC.md 3.3.3). */
    static final int REFILL = 32;

    /** {@link Variant#extra} without {@code -extraN}: 1% of the streams. */
    static final int EXTRA = 10;

    /** The format of a tune's table, DTX3 to DTX7, as selected by
     *  {@code -dtx3} to {@code -dtx7}, the default, with two limits. The cap
     *  is the T of {@code -capT}, or 0 without one, which only DTX4 and DTX5
     *  have. The depth is the D of {@code -dD}, the most calls that are open
     *  at once. DTX5 to DTX7 have it, and it is {@link Dtx4#DEPTH} by
     *  default.
     *
     *  <p>{@code pairs} is for the DTX7 table of a tune that has the player
     *  for itself. The bytes of its state block are then in the price of each
     *  ring, and the reader is that of {@link #alone}, with two rings in a
     *  page of 256 bytes if they are 128 bytes or less (tools.md 4.2). The
     *  tunes of a set and of a host player share a state block.
     *
     *  <p>{@code extra} is by how many thousandths the packer of DTX7 can
     *  make the streams longer for a shorter longest play call: the N of
     *  {@code -extraN}, by default {@link #EXTRA}. It is 0 for DTX3 to
     *  DTX6. */
    record Variant(int dtx, int cap, int depth, boolean pairs, int extra) {

        /** A variant with the default depth and {@code extra}, without {@code
         *  pairs}. */
        Variant(int dtx, int cap) {
            this(dtx, cap, Dtx4.DEPTH, false, dtx == Dtx.DTX7 ? EXTRA : 0);
        }

        /** This variant with a depth, which only DTX5 to DTX7 have. */
        Variant withDepth(int value) {
            return nested() ? new Variant(dtx, cap, value, pairs, extra) : this;
        }

        /** This variant with {@code pairs}, which only DTX7 has. */
        Variant withPairs(boolean value) {
            return new Variant(dtx, cap, depth, value && dtx == Dtx.DTX7, extra);
        }

        /** This variant with {@code extra}, which only DTX7 has. */
        Variant withExtra(int value) {
            return new Variant(dtx, cap, depth, pairs, dtx == Dtx.DTX7 ? value : 0);
        }

        /** Whether this variant packs with MAAT: DTX4 to DTX7. */
        boolean maat() {
            return dtx != Dtx.DTX3;
        }

        /** Whether this variant can have a cap: DTX4 and DTX5. */
        boolean capped() {
            return dtx == Dtx.DTX4 || dtx == Dtx.DTX5;
        }

        /** Whether this variant has nested calls: DTX5 to DTX7. */
        boolean nested() {
            return dtx >= Dtx.DTX5;
        }

        /** Whether this variant has a period multiple: DTX3 to DTX6. */
        boolean periods() {
            return dtx != Dtx.DTX7;
        }

        /** The default unit for this variant: 1 for DTX7, and otherwise
         *  {@link YmToYmxr#UNIT}. */
        int unit() {
            return dtx == Dtx.DTX7 ? 1 : YmToYmxr.UNIT;
        }

        /** Checks that this variant has this unit. DTX7 has 1 and 2, and the
         *  others also have 4. */
        void checkUnit(int unit) {
            if (dtx == Dtx.DTX7 && unit != 1 && unit != 2) {
                throw new IllegalArgumentException("the unit of DTX7 is 1 or 2, not " + unit);
            }
            if (!Tune.unit(unit)) {
                throw new IllegalArgumentException("the unit is 1, 2 or 4, not " + unit);
            }
        }

        /** The unit for a table that has this one in its file. DTX7 does not
         *  have a unit of 4, and packs such a table at 2. */
        int unitOf(int unit, Report report) {
            if (dtx == Dtx.DTX7 && unit > 2) {
                report.note("packed at unit 2: the unit of DTX7 is 1 or 2");
                return 2;
            }
            return unit;
        }

        /** The reason why the ring is {@code at} bytes and not the size of
         *  {@code -m}. */
        String ringNote(int at) {
            return "the ring is " + Report.count(at, "byte", "bytes") + switch (dtx) {
                case Dtx.DTX6 -> ": the ring of DTX6";
                case Dtx.DTX7 -> ": DTX7 has the multiples of 32 from 64 to 256";
                default -> ": a multiple of the period within the player's reach";
            };
        }
    }

    /** The variant that these packers write: that of a {@link Maat}, or
     *  otherwise DTX3. */
    static Variant variant(List<Packer> packers) {
        return packers.get(0) instanceof Maat maat ? maat.variant() : DTX3;
    }

    /** The variant whose columns are packed with ST4. */
    static final Variant DTX3 = new Variant(Dtx.DTX3, 0);

    /** The packers for a variant: for DTX4 to DTX7 a {@link Maat}, for which
     *  {@code -copies} does not have an effect, and for DTX3 those of
     *  {@link #packers(double)} with copies, or of {@link #packers()}
     *  without. */
    static List<Packer> packers(Variant variant, boolean copies, double seconds) {
        if (variant.maat()) {
            return List.of(new Maat(variant));
        }
        return copies ? packers(seconds) : packers();
    }

    /** DTX4 to DTX7 in a list of packers. It is not a packer of columns,
     *  since DTX packs all live columns of such a table in one call.
     *  {@link #table} therefore writes the table itself if the first packer
     *  is this one, and {@link #pack} throws. The cap is the highest number
     *  of tokens in a refill, or 0 (DTX SPEC.md 2.5). DTX5 to DTX7 have at
     *  most {@code depth} calls open at once (DTX SPEC.md 2.6 to 2.8).
     *  {@code packing} is called with the number of live columns before a
     *  table is written, so the progress of {@link Watched} advances by a
     *  table, where with ST4 it advances by a column. */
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


    /** Writes the tune file, with its table packed at {@code unit}, as DTX3,
     *  or as DTX4 to DTX7 if the first packer is a {@link Maat}. {@code ring}
     *  is the size of the ring, or {@link #CHOOSE}. A DTX6 table always has a
     *  ring of {@link Dtx4#RING6}. The table has the rows of the tune,
     *  without padding. The number of rows and the repeat row must be
     *  multiples of the unit (DTX's R8.9), for which the rows are padded
     *  before the columns are made (SPEC.md 6, rule 6). A table for which
     *  they are not is packed at unit 1.
     *
     *  <p>A constant column is stored as its value. In DTX3 a live column is
     *  packed by each of the packers, and the smallest result is used. MAAT
     *  packs each live column separately for DTX4 to DTX6, and all of them
     *  together for DTX7. The period is the shortest that DTX permits,
     *  because a refill unpacks a period of one column at once, so a longer
     *  one costs more in a frame.
     *
     *  <p>If the writer chooses the ring, it packs the table with the first
     *  packer through each of the rings that the player can reach. It uses
     *  the one for which the table and the state block are smallest together.
     *  With a second packer, it packs again with all packers through the best
     *  two rings, and uses the better of these. For DTX7 it uses the ring
     *  that DTX chooses. A ring that the caller selects is rounded to the
     *  nearest multiple of the period that the player can reach, or for DTX7
     *  of {@link #REFILL}. DTX's reader replays a loop that is longer than
     *  the ring. */
    static Written write(Columns columns, Sources sources, int frameRate, int unit, int ring,
                         Report report) {
        return write(columns, sources, frameRate, unit, ring, packers(), report, "");
    }

    /** The same with a name for the tune. */
    static Written write(Columns columns, Sources sources, int frameRate, int unit, int ring,
                         Report report, String name) {
        return write(columns, sources, frameRate, unit, ring, packers(), report, name);
    }

    /** The same with these packers. */
    static Written write(Columns columns, Sources sources, int frameRate, int unit, int ring,
                         List<Packer> packers, Report report) {
        return write(columns, sources, frameRate, unit, ring, packers, report, "");
    }

    /** The same with a name for the tune. */
    static Written write(Columns columns, Sources sources, int frameRate, int unit, int ring,
                         List<Packer> packers, Report report, String name) {
        return write(columns, sources, frameRate, unit, 1, ring, packers, report, name);
    }

    /** The same for a period multiple. */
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

    /** The file of {@link #write} without a packing report. The tunes of a
     *  set are reported later, when their ring has been chosen. */
    static Written pack(Columns columns, Sources sources, int frameRate, int unit, int ring,
                        List<Packer> packers, Report report, String name) {
        return pack(columns, sources, frameRate, unit, 1, ring, packers, report, name);
    }

    /** The same for a period multiple. */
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
        // Every tool pads the rows before this (SPEC.md 6, rule 6). If a
        // caller did not, the table is packed at unit 1, with a note in the
        // report.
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
        // The search for copies is the slowest part. Every ring is therefore
        // tried with the first packer only, and just the best two with all
        // packers.
        int tried = packers.size() > 1 ? Math.min(2, rings.size()) : 1;
        Watched watched = new Watched(report, live * (chosen ? rings.size() : 0)
                + (packers.size() > 1 || !chosen ? live * packers.size() * tried : 0));
        List<Packer> first = List.of(watched.around(packers.get(0)));
        List<Packer> every = new ArrayList<>();
        for (Packer packer : packers) {
            every.add(watched.around(packer));
        }
        int[] busy = RowCycles.busy(packers, columns.column, repeat, columns.effects,
                sources.all(), columns.pitch);
        List<Integer> kept = rings;
        byte[] table = new byte[0];
        int at = 0;
        long least = Long.MAX_VALUE;
        SortedMap<Integer, Packed> plain = new TreeMap<>();
        if (chosen) {
            plain = candidates(columns.column, frames, repeat, busy, unit, multiple, rings,
                    first.get(0), report);
            // the sort is stable, so of two equal results the smaller ring is
            // first
            List<java.util.Map.Entry<Integer, Packed>> cheapest =
                    new ArrayList<>(plain.entrySet());
            cheapest.sort(java.util.Comparator.comparingLong(
                    one -> one.getValue().table().length + (long) one.getValue().state()));
            Packed best = cheapest.get(0).getValue();
            least = best.table().length + (long) best.state();
            table = best.table();
            at = cheapest.get(0).getKey();
            // With one packer, the table is already packed.
            kept = new ArrayList<>();
            if (packers.size() > 1) {
                for (int i = 0; i < Math.min(tried, cheapest.size()); i++) {
                    kept.add(cheapest.get(i).getKey());
                }
                least = Long.MAX_VALUE;
            }
        }
        for (int one : kept) {
            byte[] made = table(columns.column, frames, repeat, busy, unit, multiple, one,
                    every);
            long cost = made.length + state(made, variant.pairs());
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
        // Copy from frame is entry S of the index, after the tables (SPEC.md
        // 3.1.7).
        int count = tables.length + (Columns.copies(columns.effects) ? 1 : 0);
        int after = index + 4 * count;
        int nameAt = named.length == 0 ? 0 : after;
        int here = align(after + named.length);
        // The transformations come after the name, then the cut index, the claim
        // list and the pitch block, and then the table. The table therefore
        // always ends where source 1 begins (SPEC.md 3.4.3, 3.5.3).
        boolean maps = Columns.maps(columns.effects);
        byte[] block = maps ? transformations(columns.transformations) : new byte[0];
        int blockAt = here;
        here = align(here + block.length);
        byte[] cuts = Columns.cuts(columns.effects) ? cutIndex(columns.cuts) : new byte[0];
        int cutsAt = here;
        here = align(here + cuts.length);
        byte[] claims = version >= CLAIM ? columns.claims.bytes() : new byte[0];
        int claimsAt = here;
        here = align(here + claims.length);
        byte[] pitch = version >= PITCH ? columns.pitch.bytes() : new byte[0];
        int pitchAt = here;
        here = align(here + pitch.length);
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
        // From version 16 on the word at 10 also has the marks (SPEC.md 3.3).
        putWord(file, NAME_AT, nameAt | (version >= CLAIM && Columns.syncs(columns.effects)
                ? SYNC_MARK : 0) | (version >= CLAIM && Columns.lengths(columns.effects)
                ? LENGTH_MARK : 0) | (Columns.bar(columns.effects) ? BAR_MARK : 0));
        putLong(file, TABLE_AT, tableAt);
        if (version >= CLAIM) {
            putLong(file, CLAIMS_AT, claimsAt);
            System.arraycopy(claims, 0, file, claimsAt, claims.length);
        }
        if (version >= PITCH) {
            putLong(file, PITCH_AT, pitchAt);
            System.arraycopy(pitch, 0, file, pitchAt, pitch.length);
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
        return new Written(file, repeat < frames ? repeat : frames, table, variant.pairs(),
                frames, unit, multiple, tables.length, sourceRows, sourceBytes, plain);
    }

    /**
     * The transformation index with its tables. It begins with a word T and T
     * longs, the offsets of the tables from the start of the block. Each
     * table begins on a long, with a word E and then E bytes (SPEC.md 3.4).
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

    /** The cut index: a word U, and for each cut the first and the last row,
     *  a long each (SPEC.md 3.5.2). */
    static byte[] cutIndex(List<org.ymxs.YMXS.Cut> cuts) {
        byte[] index = new byte[2 + 8 * cuts.size()];
        putWord(index, 0, cuts.size());
        for (int n = 0; n < cuts.size(); n++) {
            putLong(index, 2 + 8 * n, cuts.get(n).first());
            putLong(index, 6 + 8 * n, cuts.get(n).last());
        }
        return index;
    }

    /** The table packed with {@code packer} through each of the rings. A ring
     *  for which DTX has an error is left out, with a note. {@code busy} is
     *  that of {@link RowCycles#busy}.
     *
     *  @throws IllegalArgumentException if all rings are left out. It is the
     *      last error of DTX */
    static SortedMap<Integer, Packed> candidates(byte[][] column, int frames, int repeat,
                                                 int[] busy, int unit, int multiple,
                                                 List<Integer> rings, Packer packer,
                                                 Report report) {
        SortedMap<Integer, Packed> plain = new TreeMap<>();
        List<Packer> packers = List.of(packer);
        String reason = "";
        for (int one : rings) {
            try {
                byte[] made = table(column, frames, repeat, busy, unit, multiple, one, packers);
                plain.put(one, new Packed(made, state(made, variant(packers).pairs())));
            } catch (IllegalArgumentException unbound) {
                if (rings.size() == 1) {
                    throw unbound;
                }
                reason = String.valueOf(unbound.getMessage());
                report.note("no table through a ring of " + one + ": " + reason);
            }
        }
        if (plain.isEmpty()) {
            throw new IllegalArgumentException(reason);
        }
        return plain;
    }

    /** The rings of {@link #ringsOf} that the player can reach with
     *  {@code live} live columns. */
    static List<Integer> rings(int live, int columns, int unit, int multiple) {
        List<Integer> rings = new ArrayList<>();
        for (int one : ringsOf(columns, unit, multiple)) {
            if (one <= reach(live)) {
                rings.add(one);
            }
        }
        return rings;
    }

    /** The same for a variant. DTX6 has only one ring, and for DTX7 the choice
     *  is that of DTX, so {@link #CHOOSE} is the only one. */
    static List<Integer> rings(int live, int columns, int unit, int multiple,
                               Variant variant) {
        return switch (variant.dtx()) {
            case Dtx.DTX6 -> List.of(Dtx4.RING6);
            case Dtx.DTX7 -> List.of(CHOOSE);
            default -> rings(live, columns, unit, multiple);
        };
    }

    /**
     * The file with another table. The source tables after it move, and their
     * offsets in the index are changed. The entry of copy from frame stays 0
     * (SPEC.md 3.1.7, 3.3).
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
     * The bytes of a name in the file: UTF-8, at most {@link #MOST_NAME}
     * bytes, and a zero. Characters below a space are left out, since a name
     * is shown on the screen of an ST and in an SNDH tag, and so are spaces
     * at both ends. A name without any other character is left out of the
     * file.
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
        // do not cut inside a character of UTF-8
        while (cut > 0 && cut < said.length && (said[cut] & 0xC0) == 0x80) {
            cut--;
        }
        byte[] out = new byte[cut + 1];
        System.arraycopy(said, 0, out, 0, cut);
        return out;
    }

    /**
     * The name in a tune file, or an empty string without one. In files from
     * before there were names, the word is 0.
     */
    static String name(byte[] file) {
        if (file.length < INDEX_AT) {
            return "";
        }
        // from version 16 on the upper bits of this word are marks (SPEC.md 3.3)
        int at = getWord(file, NAME_AT) & (getWord(file, 4) >= CLAIM ? NAME_BITS : 0xFFFF);
        if (at == 0 || at >= file.length) {
            return "";
        }
        int end = at;
        while (end < file.length && file[end] != 0) {
            end++;
        }
        return new String(file, at, end - at, java.nio.charset.StandardCharsets.UTF_8);
    }

    /** Packs the columns as a DTX3 file, or as a DTX4 to DTX7 file if the
     *  first packer is a {@link Maat}. {@code busy} is that of {@link
     *  RowCycles#busy}. DTX packs the columns in parallel, and Java wraps an
     *  error of another thread in a new one. The error here is that of DTX,
     *  so its message is the same in both trees. */
    static byte[] table(byte[][] column, int frames, int repeat, int[] busy, int unit,
                        int multiple, int ring, List<Packer> packers) {
        try {
            return packTable(column, frames, repeat, busy, unit, multiple, ring, packers);
        } catch (IllegalArgumentException wrong) {
            IllegalArgumentException first = wrong;
            while (first.getCause() instanceof IllegalArgumentException cause) {
                first = cause;
            }
            throw first;
        }
    }

    private static byte[] packTable(byte[][] column, int frames, int repeat, int[] busy,
                                    int unit, int multiple, int ring, List<Packer> packers) {
        int rr = repeat < frames ? repeat : frames;
        Table table = Table.of(frames, rr, 1, column);
        if (packers.get(0) instanceof Maat maat) {
            maat.packing().accept(live(column));
            Variant variant = maat.variant();
            return switch (variant.dtx()) {
                case Dtx.DTX7 -> Dtx7.write(table, Dtx7.Options.DEFAULT
                        .at(unit, ring, REFILL).withDepth(variant.depth())
                        .withPairs(variant.pairs()).withExtra(variant.extra(), busy)
                        .withShorter(variant.pairs() ? Packager.shorter(unit, REFILL) : 0));
                case Dtx.DTX6 -> Dtx4.write6(table, unit, variant.depth(), multiple);
                case Dtx.DTX5 -> Dtx4.write5(table, unit, ring, variant.cap(),
                        variant.depth(), multiple);
                default -> Dtx4.write(table, unit, ring, variant.cap(), multiple);
            };
        }
        return Dtx3.write(table, packers, unit, ring, multiple);
    }

    /** The fields of the payload of a DTX3 to DTX7 table (DTX SPEC.md 2.4 to
     *  2.8). The cap is 0 for a variant without one, and so is D. The
     *  multiple of DTX7 is 1. For each column there is the value, if it is
     *  constant, and the number of bytes of its stream, which is -1 for a
     *  constant column. */
    record Payload(int variant, int ring, int unit, int multiple, int cap, int depth,
                   long[] constants, int[] bytes) {

        /** The number of live columns. */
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

    /** Reads the payload of a DTX3 to DTX7 table. */
    static Payload payload(byte[] table) {
        int size = table.length - Dtx.HEADER;
        int variant = Dtx.header(table).variant();
        if (variant == Dtx.DTX7) {
            Dtx7.Payload p = Dtx7.payload(table);
            int[] starts = p.rows().starts();
            int[] bytes = new int[p.map().length];
            for (int c = 0; c < bytes.length; c++) {
                bytes[c] = -1;
                if (p.live(c)) {
                    // A stream ends where the next one in the file begins. The
                    // slots can be in another order than their streams.
                    int start = starts[p.map()[c]];
                    bytes[c] = Arrays.stream(starts).filter(one -> one > start).min()
                            .orElse(p.rows().bytes().length) - start;
                }
            }
            return new Payload(variant, p.rows().ring(), p.rows().unit(), 1, 0,
                    p.rows().depth(), p.constants(), bytes);
        }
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

    /** The size of the state block for a table, as DTX has it in the format
     *  block of the image (DTX abi.md 1). With {@code pairs}, the image is
     *  that of a tune that has the player for itself ({@link #alone}). */
    static int state(byte[] table, boolean pairs) {
        return stateIn(pairs ? alone(List.of(table)).image() : Packager.image(table));
    }

    /** The size of the state block from the format block of an image. */
    private static int stateIn(byte[] image) {
        return getLong(image, Bound.FORMAT_AT + Bound.FORMAT_STATE_AT);
    }

    /** The image for the table of a tune that has the player for itself, and
     *  where the table is in it. For a DTX7 table with a ring of 128 bytes or
     *  less, DTX has a reader with one ring in a page of 256 bytes and one
     *  with two. This is the image with the smaller state block. It has two
     *  rings in a page, except for a table with one live column and for some
     *  tables with a D of 12 or more (DTX, abi.md 3). If the table is without
     *  the added match, the reader is the shorter one, which does not have
     *  that token. */
    static Packager.Packaged alone(List<byte[]> tables) {
        Packager.Packaged one = Packager.packaged(tables, new Packager.Reader(false, false));
        Packager.Packaged two = Packager.packaged(tables, new Packager.Reader(true, false));
        return stateIn(two.image()) < stateIn(one.image()) ? two : one;
    }

    /** Whether the reader of an image has two rings in a page. The stride in
     *  its format block is then less than that of one ring (DTX, abi.md 1). */
    static boolean paired(byte[] image) {
        return image[Bound.FORMAT_AT + Bound.FORMAT_VARIANT_AT] == Dtx.DTX7
                && getLong(image, Bound.FORMAT_AT + Bound.FORMAT_STRIDE_AT) < Dtx7.STRIDE;
    }

    /** The text in a report for a reader with two rings in a page of 256
     *  bytes (tools.md 4.5). */
    static final String TWO_RINGS = ", two rings a page";

    /** The number of columns whose value changes. Only these are packed. */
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

    /** The largest ring that the player can reach with this number of live
     *  columns. The last slot is one ring less than that number from the
     *  first, and the displacement has 16 bits. DTX3 also has a limit of
     *  32,512 bytes. DTX4 and DTX5 permit 32,768, but the limit of DTX3 is
     *  used for them too, so that all have the same rings. The rings of DTX6
     *  and DTX7 are always within reach. */
    static int reach(int live) {
        return Math.min(Dtx3.MAX_RING, live < 2 ? Dtx3.MAX_RING : REACH / (live - 1));
    }

    /**
     * A packer that reports the progress of a packing. All packers of a file
     * share one count, because DTX packs several columns at the same time.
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

    /** Prints the result of the packing, for each column and in total. */
    static void packed(Report report, Written written, String chose) {
        if (!report.says()) {
            return;
        }
        byte[] table = written.table();
        int frames = written.frames();
        int columns = Dtx.header(table).columns();
        int effects = marked(written.file());
        Payload payload = payload(table);
        String chosen = switch (payload.variant()) {
            case Dtx.DTX6 -> "";
            // for each table, also in a set (tools.md 4.7)
            case Dtx.DTX7 -> chose.isEmpty() ? "" : CHOSE;
            default -> chose;
        };
        report.say("the table: " + Report.count(columns, "column", "columns") + " of "
                + Report.count(frames, "row", "rows") + ", "
                + Report.count((long) columns * frames, "byte", "bytes") + ", packed at unit "
                + written.unit() + (payload.multiple() > 1 ? " and period multiple "
                + payload.multiple() : "") + " through a ring of " + payload.ring()
                + chosen
                + ", " + Report.count(payload.live(), "live column", "live columns")
                + (payload.variant() == Dtx.DTX3 ? "" : ", as DTX" + payload.variant()
                + (payload.cap() > 0 ? " under a cap of " + payload.cap() : "")
                + (payload.depth() > 0 ? ", D of " + payload.depth() : "")
                + (written.pairs() && paired(alone(List.of(table)).image()) ? TWO_RINGS : "")));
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
                Report.count(state(table, written.pairs()), "byte", "bytes"),
                Report.count(written.file().length, "byte", "bytes")));
    }

    /** The effects byte of a tune file. From version 16 on, the marks for
     *  sync length columns and the bar column are added in the bits above it,
     *  from version 17 on also {@link Columns#PITCHES}, and in version 18
     *  {@link Columns#PITCH_CUTS} (SPEC.md 3.3). */
    static int marked(byte[] file) {
        int effects = file[EFFECTS_AT] & 0xFF;
        int version = getWord(file, 4);
        if (version >= CLAIM) {
            int marks = getWord(file, NAME_AT);
            effects |= ((marks & LENGTH_MARK) != 0 ? Columns.LENGTHS : 0)
                    | ((marks & BAR_MARK) != 0 ? Columns.BAR : 0)
                    | (version >= PITCH ? Columns.PITCHES : 0)
                    | (version == PITCH_CUT ? Columns.PITCH_CUTS : 0);
        }
        return effects;
    }

    /**
     * The name of a column in a report, for a table with every group but the
     * bar (SPEC.md 1).
     */
    static String name(int c) {
        if (c < Columns.EFFECT) {
            return "R" + c;
        }
        if (c >= Columns.LENGTH) {
            return "voice " + (char) ('A' + c - Columns.LENGTH) + " sync length";
        }
        if (c >= Columns.PITCH) {
            return "effect " + (c - Columns.PITCH) % 4 + switch ((c - Columns.PITCH) / 4) {
                case 0 -> " detune";
                case 1 -> " note, high";
                default -> " note, low";
            };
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

    /** The name of a column in a report, for a table with these effects. The
     *  groups that it does not have are left out, so the later ones have
     *  lower numbers (SPEC.md 1.12.2, 1.13, 3.3.5). */
    static String name(int c, int effects) {
        if (Columns.bar(effects) && c == Columns.count(effects) - 1) {
            return "the bar";
        }
        int length = Columns.length(effects, 0);
        if (length >= 0 && c >= length) {
            return name(Columns.LENGTH + c - length);
        }
        int pitch = Columns.pitch(effects);
        if (pitch >= 0 && c >= pitch) {
            return name(Columns.PITCH + c - pitch);
        }
        if (c >= Columns.MAPPING && Columns.cuts(effects) && !Columns.maps(effects)) {
            return "effect " + (c - Columns.MAPPING) + " cut";
        }
        return name(c);
    }

    /** The ring for a table if {@code ring} is selected with {@code -m}: the
     *  nearest multiple of the period, at least two periods, and at most what
     *  the player can reach with {@code live} live columns. */
    static int ringOf(int ring, int live, int columns, int unit) {
        return ringOf(ring, live, columns, unit, 1);
    }

    /** The same for a period multiple. */
    static int ringOf(int ring, int live, int columns, int unit, int multiple) {
        int period = period(columns, unit, multiple);
        long nearest = Math.round((double) ring / period) * period;
        return (int) Math.max(2 * period, Math.min(reach(live) / period * period, nearest));
    }

    /** The same for a variant. DTX6 has only one ring, and DTX7 has the
     *  multiples of {@link #REFILL} from two of them to 256. */
    static int ringOf(int ring, int live, int columns, int unit, int multiple,
                      Variant variant) {
        return switch (variant.dtx()) {
            case Dtx.DTX6 -> Dtx4.RING6;
            case Dtx.DTX7 -> (int) Math.max(2 * REFILL,
                    Math.min(Math.round((double) ring / REFILL) * REFILL, Dtx7.STRIDE));
            default -> ringOf(ring, live, columns, unit, multiple);
        };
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
