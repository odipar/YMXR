package org.ymxr;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.dtx.Dtx;
import org.dtx.Table;

/**
 * A decoded tune file: metadata, packed DTX3 to DTX6 table and the
 * table it unpacks to, sources, optional transformation entries and cuts.
 * Transformation n and cut n are at index n - 1; source key k selects entry
 * k. A file without mapping columns has an empty transformation list, and
 * one without cut columns an empty cut list (SPEC.md 3.3, 3.4, 3.5). The
 * sources are the tables; in version 12, and in version 13 where bit 7 of
 * the effects used is set, copy from frame is source S, after them, and has
 * none (3.1.7). In versions 13 to 15 the effects carry
 * {@link Columns#SYNCS}, in version 14 {@link Columns#EVENS} and in version
 * 15 {@link Columns#LENGTHS} (3.3.5); in version 16 {@link Columns#CLAIMS},
 * and the two others as bits 15 and 14 of the word at 10 mark them (3.3).
 */
record TuneFile(int version, int frameRate, int effects, byte[] packed, Table table,
                List<Table> sources, List<Boolean> counted, List<byte[]> transformations,
                List<Cut> cuts, Claims claims) {

    /** A cut of the index: its first row and its last row, each a long the
     *  file reads as 0 to 4,294,967,295 (SPEC.md 3.5). */
    record Cut(long first, long last) {
    }

    /** The tune with {@code list} in place of its claim list, the list a
     *  tool fills in for the implicit timers (doc/claims.md 4.3). */
    TuneFile withClaims(Claims list) {
        int marked = list.empty() ? effects & ~Columns.CLAIMS : effects | Columns.CLAIMS;
        return new TuneFile(version, frameRate, marked, packed, table, sources, counted,
                transformations, cuts, list);
    }

    /** Whether a row starts copy from frame, source S (SPEC.md 3.1.7). */
    boolean copies() {
        return Columns.copies(effects);
    }

    /** S, the source count: the tables, and copy from frame where a row
     *  starts it (SPEC.md 3.1.7, 3.3). */
    int count() {
        return sources.size() + (copies() ? 1 : 0);
    }

    /** The table's mapping column of effect i, or -1 where it has none. */
    int mapping(int i) {
        return Columns.mapping(effects, i);
    }

    /** The table's cut column of effect i, or -1 where it has none. */
    int cut(int i) {
        return Columns.cut(effects, i);
    }

    static TuneFile read(byte[] file) {
        if (file.length < Tune.INDEX_AT || !Arrays.equals(Arrays.copyOf(file, 4), Tune.MAGIC)) {
            throw new IllegalArgumentException("not a YMXR file");
        }
        int version = Tune.getWord(file, 4);
        // SPEC.md 3.3.5: versions 3 to 6 have a DTX2 table, which a player of
        // this version reads wrongly, and the tools write the tune again from
        // what it was converted from.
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
        // SPEC.md 3.3: bit 5 of the effects used is 1 in version 10, either
        // in versions 11 to 13, and 0 in versions 7 to 9; bit 6 is 1 in
        // version 11, either in versions 12 and 13, and 0 in every other
        // version; bit 7 is 1 in version 12, either in version 13, and 0 in
        // every other version.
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
                || version == Tune.CLAIM && file.length < Tune.CLAIMS_AT + 4) {
            throw new IllegalArgumentException("not a YMXR file");
        }
        List<byte[]> transformations = maps ? transformations(file) : List.of();
        List<Cut> cutList = cuts ? cuts(file, Tune.getLong(file, Tune.CUTS_AT) & 0xFFFFFFFFL)
                : List.of();
        Claims claims = version == Tune.CLAIM
                ? claims(file, Tune.getLong(file, Tune.CLAIMS_AT) & 0xFFFFFFFFL) : Claims.NONE;
        int index = Tune.indexAt(version);
        int count = file[Tune.COUNT_AT] & 0xFF;
        // SPEC.md 3.3.4: each offset of the header is read against the
        // file's length before a byte is read through it, so a file cut
        // short or written wrong is a line rather than an exception the
        // reader's caller sees. The source index comes first, since the
        // table ends at its first entry.
        if (index + 4 * count > file.length) {
            throw new IllegalArgumentException("the source index at " + index
                    + " is outside the file");
        }
        // SPEC.md 3.1.7: where bit 7 is set index entry S is copy from
        // frame, 0, and every entry before it is the offset of a table.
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
        byte[] packed = Arrays.copyOfRange(file, (int) tableAt, end);
        int variant = packed.length > 3 ? packed[3] & 0xFF : 0;
        if (variant < Dtx.DTX3 || variant > Dtx.DTX6) {
            throw new IllegalArgumentException("the table is DTX" + variant
                    + ", and a tune's table is DTX3 to DTX6 (SPEC.md 3.3.3)");
        }
        // The shape is read off the header before the payload: a DTX3 to
        // DTX6 payload's map is a byte a column, so a table of another C
        // reads as no payload at all (DTX, SPEC.md 2.4 to 2.7).
        Dtx.Header shape = Dtx.header(packed);
        // in version 16, bit 14 of the word at 10 marks the sync length
        // columns (SPEC.md 3.3)
        boolean lengths = version == Tune.CLAIM
                && (Tune.getWord(file, Tune.NAME_AT) & Tune.LENGTH_MARK) != 0;
        // and bit 13 the bar column
        boolean bar = version == Tune.CLAIM
                && (Tune.getWord(file, Tune.NAME_AT) & Tune.BAR_MARK) != 0;
        int columns = Tune.columns(version, effects | (lengths ? Columns.LENGTHS : 0)
                | (bar ? Columns.BAR : 0));
        if (shape.columns() != columns || shape.width() != 1) {
            throw new IllegalArgumentException("the table is " + shape.columns()
                    + " columns of " + shape.width() + " bytes, and a tune's table is "
                    + columns + " of one (SPEC.md 3.3.3)");
        }
        // A payload that loops is a few bytes for any R, so R is read
        // against the most before a column is unpacked.
        if (shape.rows() > Tune.MOST_ROWS) {
            throw Tune.tooManyRows(shape.rows());
        }
        Table table = Dtx.read(packed);
        if (version == Tune.CLAIM) {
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
            Table source = Dtx.read(Arrays.copyOfRange(file, at, to));
            // SPEC.md 3.1.3: a source is one, two or three columns of one
            // byte, the row shape the target that runs it reads (2.1). A
            // wider value is a later version's, and the player would read
            // its rows a byte at a time and play something else, so it is
            // rejected here as a tune of another version is.
            if (source.columns() < 1 || source.columns() > 3 || source.width() != 1) {
                throw new IllegalArgumentException("source " + (i + 1) + " is "
                        + source.columns() + " columns of " + source.width()
                        + " bytes, and a source is one, two or three columns of one"
                        + " (SPEC.md 3.1)");
            }
            sources.add(source);
        }
        // SPEC.md 3.3.5: versions 13 to 15 are tunes that sync a voice, 14
        // one whose bit 4 of a coarse column is a sync length and 15 one
        // with the sync length columns, which the effects carry in the bits
        // above their byte.
        int marks = Tune.getWord(file, Tune.NAME_AT);
        boolean claiming = version == Tune.CLAIM;
        return new TuneFile(version, Tune.getWord(file, Tune.FRAME_RATE_AT),
                effects | (claiming ? Columns.CLAIMS : 0)
                        | ((claiming ? (marks & Tune.SYNC_MARK) != 0 : version >= Tune.SYNC)
                        ? Columns.SYNCS : 0)
                        | (version == Tune.EVEN ? Columns.EVENS : 0)
                        | ((claiming ? (marks & Tune.LENGTH_MARK) != 0 : version == Tune.LENGTH)
                        ? Columns.LENGTHS : 0) | (bar ? Columns.BAR : 0), packed, table,
                sources, counted, transformations, cutList, claims);
    }

    /**
     * Reads the claim list at {@code at}, that of a tune file of version 16
     * or of a bound tune, in validation order: its first four bytes, the
     * entries' bytes, the claims at init, then each entry in order, its
     * effect, its change and its place after the entry before it (SPEC.md
     * 3.3.4, 3.6).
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
            if (!entries.isEmpty() && !after(entries.get(entries.size() - 1), row, effect,
                    change == 1)) {
                throw new IllegalArgumentException("entry " + k + " of the claim list comes"
                        + " before entry " + (k - 1) + ": the entries are in row order, and"
                        + " within a row the restores before the claims, effects 0 to 3");
            }
            entries.add(new Claims.Entry((int) Math.min(row, Integer.MAX_VALUE), effect,
                    change == 1));
        }
        return new Claims(init, entries);
    }

    /** Whether an entry of row {@code row} comes after {@code before} in
     *  the list's order (SPEC.md 3.6). */
    private static boolean after(Claims.Entry before, long row, int effect, boolean restore) {
        if (row != before.row()) {
            return row > before.row();
        }
        if (restore != before.restore()) {
            return !restore;
        }
        return effect > before.effect();
    }

    /**
     * Reads each entry of the claim list against the table: its row below
     * R, and which of the host and the tune has the timer it claims or
     * restores, read in the list's order from init; then, in a tune that
     * repeats, which has each timer after the last row's call against the
     * frame of the repeat row in the first pass (SPEC.md 3.3.4, 3.6).
     * {@code file} is the tune file, for the row of an entry outside the
     * table.
     */
    private static void owners(Claims claims, int rows, int repeat, byte[] file) {
        int tune = claims.init();
        List<Claims.Entry> entries = claims.entries();
        long at = Tune.getLong(file, Tune.CLAIMS_AT) & 0xFFFFFFFFL;
        for (int k = 1; k <= entries.size(); k++) {
            Claims.Entry entry = entries.get(k - 1);
            if (entry.row() >= rows) {
                // the row from the file, since an entry clamps a row above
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
        // the frame of row RR in the first pass reads the timers as the
        // calls before it left them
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
     * Reads the cut index at {@code at}, that of a tune file or of a bound
     * tune, in validation order: the word U, its count, the 8U bytes after
     * it, then each cut's two rows in number order (SPEC.md 3.3.4, 3.5).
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
     * Reads version 10 transformations in validation order: header
     * offset, index bounds and count, then each table's bounds and
     * entry count in number order (SPEC.md 3.3.4). Offsets are unsigned
     * and checked against the file length before reading entries.
     * Earlier versions return an empty list.
     */
    private static List<byte[]> transformations(byte[] file) {
        // the header of version 10 has the long at 16 before the source
        // index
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
