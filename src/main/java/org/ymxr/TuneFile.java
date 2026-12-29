package org.ymxr;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.dtx.Dtx;
import org.dtx.Dtx1;
import org.dtx.Dtx7;
import org.dtx.Table;

/**
 * A tune file that was read: the header fields, the table as packed and
 * unpacked, the sources, and the optional transformations, cuts, claims and
 * pitch block (SPEC.md 3.3 to 3.7). Transformation n and cut n are at index n
 * - 1, and entry k of a transformation is the result for value k. Copy from
 * frame is source S, but it is not in the list of sources, since it does not
 * have a table (SPEC.md 3.1.7). The effects have the bits from
 * {@link Columns#SYNCS} on above the byte of the file, as the version or the
 * word at 10 marks them (SPEC.md 3.3, 3.3.5).
 */
record TuneFile(int version, int frameRate, int effects, byte[] packed, Table table,
                List<Table> sources, List<Boolean> counted, List<byte[]> transformations,
                List<Cut> cuts, Claims claims, Pitch pitch) {

    /** A cut of a source: its first and its last row, each an unsigned long
     *  in the file (SPEC.md 3.5). */
    record Cut(long first, long last) {
    }

    /** The tune with another claim list, for a tool that fills in the
     *  implicit timers (doc/claims.md 4.3). */
    TuneFile withClaims(Claims list) {
        int marked = list.empty() ? effects & ~Columns.CLAIMS : effects | Columns.CLAIMS;
        return new TuneFile(version, frameRate, marked, packed, table, sources, counted,
                transformations, cuts, list, pitch);
    }

    /** Whether a row starts copy from frame (SPEC.md 3.1.7). */
    boolean copies() {
        return Columns.copies(effects);
    }

    /** S, the number of sources, with copy from frame if the tune has it
     *  (SPEC.md 3.1.7, 3.3). */
    int count() {
        return sources.size() + (copies() ? 1 : 0);
    }

    /** The mapping column of effect {@code i}, or -1 if the table does not
     *  have one. */
    int mapping(int i) {
        return Columns.mapping(effects, i);
    }

    /** The cut column of effect {@code i}, or -1 if the table does not have
     *  one. */
    int cut(int i) {
        return Columns.cut(effects, i);
    }

    static TuneFile read(byte[] file) {
        if (file.length < Tune.INDEX_AT || !Arrays.equals(Arrays.copyOf(file, 4), Tune.MAGIC)) {
            throw new IllegalArgumentException("not a YMXR file");
        }
        int version = Tune.getWord(file, 4);
        // Versions 3 to 6 have a DTX2 table, which a player of this version
        // cannot read. The tool that made the tune must write it again
        // (SPEC.md 3.3.5).
        if (version >= Tune.VERSION_DTX2 && version <= Tune.VERSION_DTX2_LAST) {
            throw new IllegalArgumentException("version " + version + " has a DTX2"
                    + " table, and this reads " + Tune.READS + ": write the tune again"
                    + " with ym-to-ymxr or ymxs-to-ymxr");
        }
        if (!Tune.reads(version)) {
            throw new IllegalArgumentException("version " + version + " is not "
                    + Tune.READS);
        }
        int effects = file[Tune.EFFECTS_AT] & 0xFF;
        // Bits 5, 6 and 7 of the effects used are for mappings, cuts and copy
        // from frame. Each is 1 in the version that added it, 10, 11 and 12,
        // is 0 in the versions before that, and can be either in later ones
        // (SPEC.md 3.3).
        boolean maps = Columns.maps(effects);
        if (version == Tune.VERSION && !maps || version < Tune.VERSION && maps) {
            throw new IllegalArgumentException("version " + version + " with bit 5 of the"
                    + " effects used " + (maps ? "set" : "clear"));
        }
        boolean cuts = Columns.cuts(effects);
        if (version == Tune.CUT && !cuts || version < Tune.CUT && cuts) {
            throw new IllegalArgumentException("version " + version + " with bit 6 of the"
                    + " effects used " + (cuts ? "set" : "clear"));
        }
        boolean copies = Columns.copies(effects);
        if (version == Tune.COPY && !copies || version < Tune.COPY && copies) {
            throw new IllegalArgumentException("version " + version + " with bit 7 of the"
                    + " effects used " + (copies ? "set" : "clear"));
        }
        if (version >= Tune.CUT && file.length < Tune.CUTS_AT + 4
                || version == Tune.CLAIM && file.length < Tune.CLAIMS_AT + 4
                || version >= Tune.PITCH && file.length < Tune.PITCH_AT + 4) {
            throw new IllegalArgumentException("not a YMXR file");
        }
        List<byte[]> transformations = maps ? transformations(file) : List.of();
        List<Cut> cutList = cuts ? cuts(file, Tune.getLong(file, Tune.CUTS_AT) & 0xFFFFFFFFL)
                : List.of();
        Claims claims = version >= Tune.CLAIM
                ? claims(file, Tune.getLong(file, Tune.CLAIMS_AT) & 0xFFFFFFFFL) : Claims.NONE;
        int index = Tune.indexAt(version);
        int count = file[Tune.COUNT_AT] & 0xFF;
        // Every offset is compared with the length of the file before it is
        // used, so a file that is cut short or damaged is an error with a
        // message and not an exception of an array. The source index comes
        // first, because the table ends at its first entry (SPEC.md 3.3.4).
        if (index + 4 * count > file.length) {
            throw new IllegalArgumentException("the source index at " + index
                    + " is outside the file");
        }
        // With bit 7 set, entry S of the index is 0, for copy from frame, and
        // all others are offsets of tables (SPEC.md 3.1.7).
        if (copies && (count == 0 || Tune.getLong(file, index + 4 * (count - 1)) != 0)) {
            throw new IllegalArgumentException("version " + version + " with source "
                    + count + " other than copy from frame");
        }
        int tables = copies ? count - 1 : count;
        for (int i = 0; copies && i < tables; i++) {
            if (Tune.getLong(file, index + 4 * i) == 0) {
                throw new IllegalArgumentException("source " + (i + 1) + " is copy from"
                        + " frame, and copy from frame is source " + count);
            }
        }
        long tableAt = Tune.getLong(file, Tune.TABLE_AT) & 0xFFFFFFFFL;
        int end = tables == 0 ? file.length
                : Tune.getLong(file, index) & ~Tune.COUNTED;
        if (end > file.length || tableAt > end) {
            throw new IllegalArgumentException("the table is at " + tableAt + " to "
                    + end + ", and the file has " + file.length + " bytes");
        }
        Pitch pitch = version >= Tune.PITCH
                ? Pitch.read(file, Tune.getLong(file, Tune.PITCH_AT) & 0xFFFFFFFFL, tableAt,
                        tables, version == Tune.PITCH_CUT) : Pitch.NONE;
        byte[] packed = Arrays.copyOfRange(file, (int) tableAt, end);
        int variant = packed.length > 3 ? packed[3] & 0xFF : 0;
        if (variant < Dtx.DTX3 || variant > Dtx.DTX7) {
            throw new IllegalArgumentException("the table is DTX" + variant
                    + ", and a tune's table is DTX3 to DTX7 (SPEC.md 3.3.3)");
        }
        // The number of columns is checked before the payload is read. A
        // payload has one byte for each column, so with another number it
        // would not be a valid one (DTX, SPEC.md 2.4 to 2.8).
        Dtx.Header shape = Dtx.header(packed);
        // from version 16 on, bit 14 of the word at 10 is for the sync length
        // columns (SPEC.md 3.3)
        boolean lengths = version >= Tune.CLAIM
                && (Tune.getWord(file, Tune.NAME_AT) & Tune.LENGTH_MARK) != 0;
        // and bit 13 for the bar column
        boolean bar = version >= Tune.CLAIM
                && (Tune.getWord(file, Tune.NAME_AT) & Tune.BAR_MARK) != 0;
        int columns = Tune.columns(version, effects | (lengths ? Columns.LENGTHS : 0)
                | (bar ? Columns.BAR : 0));
        if (shape.columns() != columns || shape.width() != 1) {
            throw new IllegalArgumentException("the table is " + shape.columns()
                    + " columns of " + shape.width() + " bytes, and a tune's table is "
                    + columns + " of one (SPEC.md 3.3.3)");
        }
        // A payload with a loop can be a few bytes for any number of rows.
        // The limit is therefore checked before a column is unpacked.
        if (shape.rows() > Tune.MOST_ROWS) {
            throw Tune.tooManyRows(shape.rows());
        }
        if (variant == Dtx.DTX7) {
            playable(packed);
        }
        Table table = Dtx.read(packed);
        if (variant != Dtx.DTX7) {
            reachable(packed);
        }
        if (version >= Tune.CLAIM) {
            owners(claims, table.rows(), table.repeat(), file);
        }
        List<Table> sources = new ArrayList<>();
        List<Boolean> counted = new ArrayList<>();
        for (int i = 0; i < tables; i++) {
            int entry = Tune.getLong(file, index + 4 * i);
            int at = entry & ~Tune.COUNTED;
            counted.add((entry & Tune.COUNTED) != 0);
            int to = i + 1 < tables
                    ? Tune.getLong(file, index + 4 * (i + 1)) & ~Tune.COUNTED
                    : file.length;
            if (at < 0 || to > file.length || at > to) {
                throw new IllegalArgumentException("source " + (i + 1) + " is at " + at
                        + " to " + to + ", and the file has " + file.length + " bytes");
            }
            Table source = Dtx1.read(Arrays.copyOfRange(file, at, to));
            // A source has one, two or three columns of one byte, as its
            // target needs (SPEC.md 2.1, 3.1.3). The player would read wider
            // values wrongly, so they are an error here.
            if (source.columns() < 1 || source.columns() > 3 || source.width() != 1) {
                throw new IllegalArgumentException("source " + (i + 1) + " is "
                        + source.columns() + " columns of " + source.width()
                        + " bytes, and a source is one, two or three columns of one"
                        + " (SPEC.md 3.1)");
            }
            sources.add(source);
        }
        // The columns of a tune also have these marks in the bits above the
        // effects byte (SPEC.md 3.3.5): version 13 has a sync, 14 also a sync
        // length in bit 4 of the coarse columns, 15 sync length columns, 17
        // pitch columns, and 18 also cuts and deferred starts on their sources.
        // From version 16 on the word at 10 has the marks, and there is a claim
        // list.
        int marks = Tune.getWord(file, Tune.NAME_AT);
        boolean claiming = version >= Tune.CLAIM;
        return new TuneFile(version, Tune.getWord(file, Tune.FRAME_RATE_AT),
                effects | (claiming ? Columns.CLAIMS : 0)
                        | ((claiming ? (marks & Tune.SYNC_MARK) != 0 : version >= Tune.SYNC)
                        ? Columns.SYNCS : 0)
                        | (version == Tune.EVEN ? Columns.EVENS : 0)
                        | ((claiming ? (marks & Tune.LENGTH_MARK) != 0 : version == Tune.LENGTH)
                        ? Columns.LENGTHS : 0) | (bar ? Columns.BAR : 0)
                        | (version >= Tune.PITCH ? Columns.PITCHES : 0)
                        | (version == Tune.PITCH_CUT ? Columns.PITCH_CUTS : 0), packed, table,
                sources, counted, transformations, cutList, claims, pitch);
    }

    /** Checks that a tune can have this DTX7 table. The player reads each
     *  live column from its slot, and one reader plays all tunes of a unit
     *  (SPEC.md 3.3.3). */
    private static void playable(byte[] packed) {
        Dtx7.Payload payload = Dtx7.payload(packed);
        if (payload.groups() > 0) {
            throw new IllegalArgumentException("the table has columns in groups, and in a"
                    + " tune's DTX7 table each live column has a slot (SPEC.md 3.3.3)");
        }
        int refill = payload.rows().refill();
        if (refill != Tune.REFILL) {
            throw new IllegalArgumentException("the table has refills of " + refill
                    + " bytes, and a tune's DTX7 table has refills of " + Tune.REFILL
                    + " (SPEC.md 3.3.3)");
        }
    }

    /** Checks that the player can reach the ring of each live column of a
     *  table in DTX3 to DTX6, with a displacement of 16 bits (SPEC.md 3.3.3).
     *  {@link Tune#reach} is the limit for the packers. It is also at most
     *  32,512, and a DTX4 or DTX5 table with one or two live columns can have
     *  a larger ring. */
    private static void reachable(byte[] packed) {
        Tune.Payload payload = Tune.payload(packed);
        int live = payload.live();
        if (live > 1 && payload.ring() > Tune.REACH / (live - 1)) {
            throw new IllegalArgumentException("the table has a ring of " + payload.ring()
                    + " bytes for each of " + live + " live columns, and in a tune's table it"
                    + " is " + Tune.REACH / (live - 1) + " at most (SPEC.md 3.3.3)");
        }
    }

    /**
     * Reads the claim list at {@code at}, in a tune file from version 16 on or
     * in a bound tune. It checks, in this order, the first four bytes, the size,
     * the claims at init, and then each entry: its effect, its operation, and
     * that it comes after the entry before it (SPEC.md 3.3.4, 3.6).
     */
    static Claims claims(byte[] file, long at) {
        if (at < 0 || at + Claims.HEAD > file.length) {
            throw new IllegalArgumentException("the claim list at " + at
                    + " is outside the file");
        }
        int n = Tune.getWord(file, (int) at);
        if (at + Claims.HEAD + (long) Claims.ENTRY * n > file.length) {
            throw new IllegalArgumentException("the claim list at " + at
                    + " is outside the file");
        }
        int init = file[(int) at + 2] & 0xFF;
        int spare = file[(int) at + 3] & 0xFF;
        if (init > 15 || spare != 0) {
            throw new IllegalArgumentException("the claim list begins with " + init + " and "
                    + spare + ", and a claim at init is of effects 0 to 3 and the byte after"
                    + " it 0");
        }
        List<Claims.Entry> entries = new ArrayList<>();
        // the row of the last entry as in the file, because an entry limits a
        // row to 2,147,483,647
        long last = 0;
        for (int k = 1; k <= n; k++) {
            int entry = (int) at + Claims.HEAD + Claims.ENTRY * (k - 1);
            long row = Tune.getLong(file, entry) & 0xFFFFFFFFL;
            int effect = file[entry + 4] & 0xFF;
            int change = file[entry + 5] & 0xFF;
            if (effect > 3 || change > 1) {
                throw new IllegalArgumentException("entry " + k + " of the claim list is"
                        + " effect " + effect + " and change " + change + ", and an entry is"
                        + " of effect 0 to 3, a claim 0 or a restore 1");
            }
            if (!entries.isEmpty() && !after(entries.get(entries.size() - 1), last, row, effect,
                    change == 1)) {
                throw new IllegalArgumentException("entry " + k + " of the claim list comes"
                        + " before entry " + (k - 1) + ": the entries are in row order, and"
                        + " within a row the restores before the claims, effects 0 to 3");
            }
            entries.add(new Claims.Entry((int) Math.min(row, Integer.MAX_VALUE), effect,
                    change == 1));
            last = row;
        }
        return new Claims(init, entries);
    }

    /** Whether an entry for this row comes after {@code before}, for row
     *  {@code last}, in the order of the list (SPEC.md 3.6). */
    private static boolean after(Claims.Entry before, long last, long row, int effect,
                                 boolean restore) {
        if (row != last) {
            return row > last;
        }
        if (restore != before.restore()) {
            return !restore;
        }
        return effect > before.effect();
    }

    /**
     * Checks the claim list against the table. The row of each entry must be
     * below R. A claim must be for a timer that the host has, and a restore
     * for one that the tune has, in the order of the list from init on. In a
     * tune that repeats, each timer must have the same owner after the last
     * row as at the repeat row in the first pass (SPEC.md 3.3.4, 3.6).
     * {@code file} is only used for the message about a row that is too high.
     */
    private static void owners(Claims claims, int rows, int repeat, byte[] file) {
        int tune = claims.init();
        List<Claims.Entry> entries = claims.entries();
        long at = Tune.getLong(file, Tune.CLAIMS_AT) & 0xFFFFFFFFL;
        for (int k = 1; k <= entries.size(); k++) {
            Claims.Entry entry = entries.get(k - 1);
            if (entry.row() >= rows) {
                // the row as in the file, because an entry limits a row to
                // 2,147,483,647
                long row = Tune.getLong(file, (int) at + Claims.HEAD + Claims.ENTRY * (k - 1))
                        & 0xFFFFFFFFL;
                throw new IllegalArgumentException("entry " + k + " of the claim list is at"
                        + " row " + row + ", and the table has " + rows + " rows");
            }
            int bit = 1 << entry.effect();
            boolean has = (tune & bit) != 0;
            if (has != entry.restore()) {
                throw new IllegalArgumentException("entry " + k + " of the claim list "
                        + (has ? "claims" : "restores") + " the timer of effect "
                        + entry.effect() + " at row " + entry.row() + ", which the "
                        + (has ? "tune" : "host") + " has already");
            }
            tune ^= bit;
        }
        if (repeat >= rows) {
            return;
        }
        // the owners at row RR in the first pass, after all calls before it
        int before = claims.init();
        for (Claims.Entry entry : entries) {
            if (entry.row() < repeat) {
                before ^= 1 << entry.effect();
            }
        }
        for (int i = 0; i < 4; i++) {
            int bit = 1 << i;
            if ((tune & bit) != (before & bit)) {
                boolean has = (tune & bit) != 0;
                throw new IllegalArgumentException("the " + (has ? "tune" : "host")
                        + " has the timer of effect " + i + " after the last row, and the "
                        + (has ? "host" : "tune") + " at the repeat row");
            }
        }
    }

    /**
     * Reads the cut index at {@code at}, in a tune file or in a bound tune.
     * It checks, in this order, the count U, the size, and then the two rows
     * of each cut (SPEC.md 3.3.4, 3.5).
     */
    static List<Cut> cuts(byte[] file, long at) {
        if (at < 0 || at + 2 > file.length) {
            throw new IllegalArgumentException("the cut index at " + at
                    + " is outside the file");
        }
        int u = Tune.getWord(file, (int) at);
        if (u < 1 || u > Columns.MOST_CUTS) {
            throw new IllegalArgumentException("the file has " + u + " cuts, and a version "
                    + Tune.CUT + " file has 1 to " + Columns.MOST_CUTS);
        }
        if (at + 2 + 8L * u > file.length) {
            throw new IllegalArgumentException("the cut index at " + at
                    + " is outside the file");
        }
        List<Cut> out = new ArrayList<>();
        for (int n = 1; n <= u; n++) {
            long first = Tune.getLong(file, (int) at + 2 + 8 * (n - 1)) & 0xFFFFFFFFL;
            long last = Tune.getLong(file, (int) at + 6 + 8 * (n - 1)) & 0xFFFFFFFFL;
            if (last < first) {
                throw new IllegalArgumentException("cut " + n + " is rows " + first + " to "
                        + last + ", and a cut ends at or after the row it begins at");
            }
            out.add(new Cut(first, last));
        }
        return List.copyOf(out);
    }

    /**
     * Reads the transformations of a file with mapping columns. It checks, in
     * this order, the offset in the header, the index and its count, and then
     * the position and the size of each table (SPEC.md 3.3.4). An offset is
     * an unsigned number, and is checked before it is used. A file without
     * mapping columns has an empty list.
     */
    private static List<byte[]> transformations(byte[] file) {
        // from version 10 on, the header has the offset at 16
        if (file.length < Tune.TRANSFORMATIONS_AT + 4) {
            throw new IllegalArgumentException("not a YMXR file");
        }
        long at = Tune.getLong(file, Tune.TRANSFORMATIONS_AT) & 0xFFFFFFFFL;
        if (at + 2 > file.length) {
            throw new IllegalArgumentException("the transformation index at " + at
                    + " is outside the file");
        }
        int t = Tune.getWord(file, (int) at);
        if (t < 1 || t > Columns.MOST_TRANSFORMATIONS) {
            throw new IllegalArgumentException("the file has " + t + " transformations, and a"
                    + " version " + Tune.VERSION + " file has 1 to "
                    + Columns.MOST_TRANSFORMATIONS);
        }
        if (at + 2 + 4L * t > file.length) {
            throw new IllegalArgumentException("the transformation index at " + at
                    + " is outside the file");
        }
        List<byte[]> tables = new ArrayList<>();
        for (int n = 1; n <= t; n++) {
            long table = at + (Tune.getLong(file, (int) at + 2 + 4 * (n - 1)) & 0xFFFFFFFFL);
            if (table + 2 > file.length) {
                throw new IllegalArgumentException("transformation " + n + " at " + table
                        + " is outside the file");
            }
            int e = Tune.getWord(file, (int) table);
            if (e < 1 || e > Columns.MOST_ENTRIES) {
                throw new IllegalArgumentException("transformation " + n + " has " + e
                        + " entries, and a transformation has 1 to " + Columns.MOST_ENTRIES);
            }
            if (table + 2 + e > file.length) {
                throw new IllegalArgumentException("transformation " + n + " at " + table
                        + " is outside the file");
            }
            tables.add(Arrays.copyOfRange(file, (int) table + 2, (int) table + 2 + e));
        }
        return List.copyOf(tables);
    }
}
