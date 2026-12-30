package org.ymxr;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.dtx.Dtx;
import org.dtx.Dtx1;
import org.dtx.Packager;
import org.dtx.Table;
import org.jspecify.annotations.Nullable;

/**
 * A bound tune: a tune file prepared for the player, with DTX's reader and
 * the table together in an image (doc/BINARIES.md 1). The sources come before
 * the image, and the transformations after it. Only frames read the
 * transformations. The ticks read the sources, and the lookup pages that the
 * frames made.
 *
 * <pre>
 *   offset  bytes  what it is
 *   0       4      YMXB
 *   4       2      the version, $0007 to $000D
 *   6       2      the frame rate, in Hz
 *   8       1      the effects used, as in the tune file
 *   9       1      S, the number of sources with a table, 0 to 127
 *   10      2      flags in bits 7 to 4 of the first byte, below
 *   12      4      the size of the state block for the reader
 *   16      4      the offset of the image, signed
 *   20      4      the offset of the table in the image
 *   24      4      from version 10: the offset of the transformation
 *                 block, signed
 *   28      4      from version 11: the offset of the cut index, signed
 *   32      4      from version 12: the offset of the pitch block, signed
 *   36      4      version 13: 0
 *   I       4S     the source index: the offset of the DTX1 table of each
 *                 source. I is 24, 28 in version 10, 32 in version 11, 36 in
 *                 version 12 and 40 in version 13
 *           ..     the claim list, the cut index, the pitch block and the
 *                 DTX1 tables
 *           ..     in a separate bound tune: the image
 *           ..     in a separate bound tune: the transformation block,
 *                 which is that of the tune file and then the list of
 *                 its lookup pages ({@link Pages})
 * </pre>
 *
 * <p>An offset is from the first byte of the bound tune. In a set, the image
 * and the transformation block are elsewhere in the file, since tunes can
 * share them.
 */
final class Bound {

    static final byte[] MAGIC = {'Y', 'M', 'X', 'B'};

    static final int STATE_AT = 12;
    /** The offset of the byte with flags. {@code SYNC_MARK}, bit 7, means
     *  that the tune syncs a voice, and {@code LENGTH_MARK}, bit 6, that the
     *  table has sync length columns (BINARIES.md 1.1, 1.2). In a tune file
     *  this is the high byte of the offset of the name, which a bound tune
     *  does not need. */
    static final int SYNC_AT = 10;
    static final int SYNC_MARK = 0x80;
    static final int LENGTH_MARK = 0x40;
    /** Bit 5 of that byte: a claim list follows the source index (BINARIES.md
     *  1.2; SPEC.md 3.6). */
    static final int CLAIM_MARK = 0x20;
    /** Bit 4 of that byte: the last column of the table is the bar column
     *  (SPEC.md 3.3.5). */
    static final int BAR_MARK = 0x10;
    /** The offset of the byte with a bit for each effect that starts the
     *  envelope before its timer (BINARIES.md 1.1, SPEC.md 4.3.4). In a tune
     *  file this is the low byte of the offset of the name. */
    static final int RESTARTS_AT = 11;
    static final int IMAGE_AT = 16;
    static final int TABLE_AT = 20;
    static final int INDEX_AT = 24;

    /**
     * The offset of the field for the transformation block, from version 10
     * on (BINARIES.md 1.2).
     */
    static final int TRANSFORMATIONS_AT = 24;

    /** The offset of the field for the cut index, from version 11 on
     *  (BINARIES.md 1.2). */
    static final int CUTS_AT = 28;

    /** The offset of the field for the pitch block, from version 12 on
     *  (BINARIES.md 1.2). Version 13 has a long more after it, which is 0. */
    static final int PITCH_AT = 32;

    /** The version of a bound tune with a pitch block. The offset of the
     *  transformation block or of the cut index in it is 0 if the tune does
     *  not have that block (BINARIES.md 1.2). */
    static final int PITCH = 0x000C;

    /** The version of a bound tune with a cut or a deferred start on a pitch
     *  source. Its header has the fields of version 12 and a long more
     *  (BINARIES.md 1.2). */
    static final int PITCH_CUT = 0x000D;

    /** The word of a pitch block that has its size in a bound tune, and the
     *  long with the size of the state block of the table, a multiple of 4
     *  (BINARIES.md 1.1). In a tune file both are 0. */
    static final int PITCH_SIZE_AT = 18;
    static final int PITCH_STATE_AT = 20;

    /** Where the format block is in an image, and where in that block are the
     *  size of the state block and the offset of the first table (DTX, abi.md
     *  1). */
    static final int FORMAT_AT = 16;
    static final int FORMAT_STATE_AT = 4;
    static final int FORMAT_TABLE_AT = 8;

    /** Where the variant and the stride are in that block: the distance from
     *  a value to that of the next column. */
    static final int FORMAT_VARIANT_AT = 3;
    static final int FORMAT_STRIDE_AT = 24;

    private Bound() {
    }

    /**
     * The offset of the source index: 24 in versions 7 to 9, 28 in version
     * 10, 32 in version 11, 36 in version 12 and 40 in version 13 (BINARIES.md
     * 1.2). From version 9 on it is 4 bytes more for each version, and the
     * player calculates it from the version.
     */
    static int indexAt(int version) {
        return version == PITCH_CUT ? PITCH_AT + 8
                : version == PITCH ? PITCH_AT + 4 : version == Tune.CUT ? CUTS_AT + 4
                : version == Tune.VERSION ? TRANSFORMATIONS_AT + 4 : INDEX_AT;
    }

    /**
     * A set of bound tunes in the order of the tune files, with their images.
     * Tunes with the same kind of table share an image, and with it the code
     * of the reader (DTX abi.md 1). The bound tunes here do not have an image
     * or a transformation block in them. The offsets of these are 0 until the
     * caller has put them in the file.
     *
     * @param image for each tune, the number of its image
     *
     * @param table for each tune, the offset of its table in the image
     *
     * @param periods for each tune, its period, if a front writes this into
     *     the reader ({@link Front#oneReader}), and otherwise empty
     *
     * @param blocks for each tune, its transformation block, which is empty
     *     below version 10
     */
    record Set(List<byte[]> images, List<String> shapes, List<byte[]> tunes,
            int[] image, int[] table, int[] periods, List<byte[]> blocks,
            SourcePool sources) {
        Set(List<byte[]> images, List<String> shapes, List<byte[]> tunes,
                int[] image, int[] table, List<byte[]> blocks) {
            this(images, shapes, tunes, image, table, new int[0], blocks, SourcePool.EMPTY);
        }

        int tuneBytes(int i) {
            byte[] tune = tunes.get(i);
            if (sources.bytes() == 0) {
                return tune.length;
            }
            // with shared sources a subtune only has its header, the source
            // index, the claim list, in version 11 the cut index, and from
            // version 12 on the pitch block (BINARIES.md 1.2, 3.1)
            if (Tune.getWord(tune, 4) >= PITCH) {
                int pitch = Tune.getLong(tune, PITCH_AT);
                return pitch + Tune.getWord(tune, pitch + PITCH_SIZE_AT);
            }
            if (Tune.getWord(tune, 4) == Tune.CUT) {
                int cuts = Tune.getLong(tune, CUTS_AT);
                return cuts + 2 + 8 * Tune.getWord(tune, cuts);
            }
            int index = indexAt(Tune.getWord(tune, 4)) + 4 * sources.tune()[i].length;
            return index + claimBytes(tune, index);
        }
    }

    /** The shared source tables: each different table once, for each source
     *  of each tune the number of its table, and the size of all tables
     *  together, each rounded up to a multiple of four. */
    record SourcePool(List<ByteBuffer> tables, int[][] tune, int bytes) {
        static final SourcePool EMPTY = new SourcePool(List.of(), new int[0][], 0);

        /** The numbers of the tables for the sources of tune {@code i}, or
         *  none if the set does not share tables. */
        int[] of(int i) {
            return bytes == 0 ? new int[0] : tune[i];
        }
    }

    /**
     * The source tables of a set in the order of their first use, if at least
     * two tunes have the same table. Whether a source is counted is in the
     * index entry, not in the table, so it does not matter here.
     */
    private static SourcePool poolSources(List<byte[]> tunes) {
        if (tunes.size() < 2) {
            return SourcePool.EMPTY;
        }
        record Location(int tune, int table) {
        }
        Map<ByteBuffer, Location> seen = new HashMap<>();
        List<ByteBuffer> tables = new ArrayList<>();
        int[][] which = new int[tunes.size()][];
        int bytes = 0;
        boolean shared = false;
        for (int i = 0; i < tunes.size(); i++) {
            byte[] tune = tunes.get(i);
            int index = indexAt(Tune.getWord(tune, 4));
            int count = tune[Tune.COUNT_AT] & 0xff;
            which[i] = new int[count];
            for (int j = 0; j < count; j++) {
                int at = Tune.getLong(tune, index + 4 * j) & ~Tune.COUNTED;
                int end = j + 1 < count
                        ? Tune.getLong(tune, index + 4 * (j + 1)) & ~Tune.COUNTED
                        : tune.length;
                ByteBuffer table = ByteBuffer.wrap(tune, at, end - at);
                Location where = seen.get(table);
                if (where == null) {
                    where = new Location(i, tables.size());
                    seen.put(table, where);
                    tables.add(table);
                    bytes += Tune.align(table.remaining());
                }
                shared |= where.tune() != i;
                which[i][j] = where.table();
            }
        }
        return shared ? new SourcePool(tables, which, bytes) : SourcePool.EMPTY;
    }

    /** The size of the claim list at {@code at}, the end of the source index,
     *  or 0 without one (BINARIES.md 1.2). */
    static int claimBytes(byte[] bound, int at) {
        return (bound[SYNC_AT] & CLAIM_MARK) == 0 ? 0
                : Claims.HEAD + Claims.ENTRY * Tune.getWord(bound, at);
    }

    /** Reads the tune file, as everything that binds does. */
    static TuneFile readable(byte[] tuneFile) {
        return TuneFile.read(tuneFile);
    }

    /**
     * The version for the bound tune, which determines its header
     * (BINARIES.md 1.2). For tune files up to version 11 it is the same.
     * After that it is 13 for version 18, 12 if the tune has a pitch block, 11
     * if it has cuts, 10 if it only has transformations, and otherwise 9. The
     * rest is in flags: copy from frame in bit 7 of the effects used, and
     * syncs, sync lengths, claims and the bar column in byte 10. Copy from
     * frame does not have an entry in the source index here. It is the source
     * after the last table (SPEC.md 3.1.7).
     */
    static int layout(TuneFile tune) {
        return layout(tune.version(), tune.effects());
    }

    /** The same for a tune file of this version with these effects. */
    static int layout(int version, int effects) {
        return version < Tune.COPY ? version : Columns.pitchCuts(effects) ? PITCH_CUT
                : Columns.pitches(effects) ? PITCH : Columns.cuts(effects) ? Tune.CUT
                : Columns.maps(effects) ? Tune.VERSION : Tune.UNMAPPED;
    }

    /** These tunes as a set, bound with as few images as possible. */
    static Set of(List<byte[]> tuneFiles) {
        List<Claims> lists = new ArrayList<>();
        for (byte[] tuneFile : tuneFiles) {
            lists.add(readable(tuneFile).claims());
        }
        return of(tuneFiles, lists, 0);
    }

    /** The same with a claim list for each tune, in which a tool has filled
     *  in the implicit timers (doc/claims.md 4.3), for a player in which the
     *  effects in {@code loops} have a handler for each row of a short loop
     *  ({@link Loops#effects}).
     *
     *  <p>One tune has the reader and its state block for itself. If it is a
     *  DTX7 tune with a ring of 128 bytes or less, that reader can have two
     *  rings in a page of 256 bytes, and a smaller state block ({@link
     *  Tune#alone}, SPEC.md 3.3.3). Several tunes share the state block, and
     *  have one ring in a page. */
    static Set of(List<byte[]> tuneFiles, List<Claims> lists, int loops) {
        return of(tuneFiles, lists, loops,
                tuneFiles.size() == 1 ? Tune::alone : Packager::packaged);
    }

    /** The same with the images that a method of DTX's packager makes. */
    static Set of(List<byte[]> tuneFiles, List<Claims> lists, int loops,
                  Function<List<byte[]>, Packager.Packaged> images) {
        // A tune joins the group with the same kind of table. The shape marks
        // the kind, and has everything for which DTX's packager would not
        // accept two tables in one image.
        List<List<Integer>> groups = new ArrayList<>();
        List<String> keys = new ArrayList<>();
        int[] image = new int[tuneFiles.size()];
        int[] table = new int[tuneFiles.size()];
        for (int i = 0; i < tuneFiles.size(); i++) {
            String key = shape(readable(tuneFiles.get(i)).packed());
            int at = keys.indexOf(key);
            if (at < 0) {
                at = keys.size();
                keys.add(key);
                groups.add(new ArrayList<>());
            }
            groups.get(at).add(i);
            image[i] = at;
        }
        List<byte[]> made = new ArrayList<>();
        for (List<Integer> group : groups) {
            List<byte[]> tables = new ArrayList<>();
            for (int i : group) {
                tables.add(TuneFile.read(tuneFiles.get(i)).packed());
            }
            Packager.Packaged one = images.apply(tables);
            if (Tune.paired(one.image())) {
                keys.set(made.size(), keys.get(made.size()) + Tune.TWO_RINGS);
            }
            made.add(one.image());
            for (int j = 0; j < group.size(); j++) {
                table[group.get(j)] = one.headers()[j];
            }
        }
        List<byte[]> tunes = new ArrayList<>();
        List<byte[]> blocks = new ArrayList<>();
        for (int i = 0; i < tuneFiles.size(); i++) {
            tunes.add(build(tuneFiles.get(i), null, table[i],
                    Tune.getLong(made.get(image[i]), FORMAT_AT + FORMAT_STATE_AT),
                    lists.get(i)));
            blocks.add(block(tuneFiles.get(i), loops));
        }
        return new Set(made, keys, tunes, image, table, new int[0], blocks,
                poolSources(tunes));
    }

    /** What all tables of an image must have in common, as text, which is
     *  also used in the report: the variant, the unit, the number of columns,
     *  the period multiple, and the size of a value (DTX abi.md 1). Thirty
     *  columns and a multiple of 1 are not mentioned. Tables with other
     *  rings, depths or copies can share an image: each table has its ring
     *  and depth, and the image has the code for copies if one of its tables
     *  needs it. DTX7 tables can also have other numbers of columns, since
     *  their period does not depend on it. */
    private static String shape(byte[] packed) {
        Dtx.Header header = Dtx.header(packed);
        if (header.variant() == Dtx.DTX7) {
            return "DTX7 at unit " + org.dtx.Dtx7.payload(packed).rows().unit()
                    + ", values of " + header.width();
        }
        int payload = header.length();
        int multiple = 1 << ((packed[payload + 3] & org.dtx.Dtx3.MULTIPLE) >> 2);
        return "DTX" + header.variant() + " at unit " + (packed[payload + 2] & 0xFF)
                + (header.columns() != Columns.C ? ", " + header.columns() + " columns" : "")
                + (multiple > 1 ? ", period multiple " + multiple : "")
                + ", values of " + header.width();
    }

    /**
     * A tune file as a bound tune with its image and transformation block
     * (doc/BINARIES.md 1). The DTX1 tables stay as they are. The image is for
     * this tune alone, as in {@link #of(List, List, int)}.
     */
    static byte[] of(byte[] tuneFile) {
        return of(tuneFile, Claims.Fill.NONE);
    }

    /** The same with claims added for the implicit timers, as {@code fill}
     *  selects them (doc/claims.md 4.3). */
    static byte[] of(byte[] tuneFile, Claims.Fill fill) {
        TuneFile tune = Sndh.filled(readable(tuneFile), fill);
        byte[] image = Tune.alone(List.of(tune.packed())).image();
        return build(tuneFile, image,
                Tune.getLong(image, FORMAT_AT + FORMAT_TABLE_AT),
                Tune.getLong(image, FORMAT_AT + FORMAT_STATE_AT), tune.claims());
    }

    /**
     * The transformation block of the bound tune, or an empty array for a
     * tune without transformations. It is the block of the tune file, and
     * then the list of the lookup pages ({@link Pages}, BINARIES.md 1.1). The
     * block of the tune file begins at the offset at 16 in its header and
     * ends after the index or the last table, whichever comes later. The
     * offsets inside it are from its first byte, so they stay correct when it
     * moves. The reader has already checked them (SPEC.md 3.4.2).
     */
    static byte[] block(byte[] tuneFile) {
        return block(tuneFile, 0);
    }

    /** The same, with the list for a player in which these effects have a
     *  handler for each row of a short loop. */
    private static byte[] block(byte[] tuneFile, int loops) {
        if (!Columns.maps(tuneFile[Tune.EFFECTS_AT] & 0xFF)) {
            return new byte[0];
        }
        int at = Tune.getLong(tuneFile, Tune.TRANSFORMATIONS_AT);
        int count = Tune.getWord(tuneFile, at);
        int end = at + 2 + 4 * count;
        for (int n = 0; n < count; n++) {
            int table = at + Tune.getLong(tuneFile, at + 2 + 4 * n);
            end = Math.max(end, table + 2 + Tune.getWord(tuneFile, table));
        }
        byte[] list = Pages.of(TuneFile.read(tuneFile), loops);
        byte[] block = Arrays.copyOf(Arrays.copyOfRange(tuneFile, at, end),
                end - at + list.length);
        System.arraycopy(list, 0, block, end - at, list.length);
        return block;
    }

    /** The transformation blocks of a set together, and the offset of each
     *  tune's block in them, or -1 for a tune without one. */
    record Transformations(byte[] bytes, int[] at) {
    }

    /**
     * Puts the transformation blocks of a set together (BINARIES.md 3.1).
     * First come the indexes of all different blocks, and then the
     * transformations, each different one only once.
     *
     * <p>Init finds the list of a block after the last byte of its index and
     * its transformations (BINARIES.md 1.1, 1.5). The list is therefore
     * directly after the last transformation that this block adds. If a block
     * does not add one, because earlier blocks already have all of them, a
     * copy of its shortest is added for this.
     */
    static Transformations transformations(List<byte[]> blocks) {
        List<List<byte[]>> entries = new ArrayList<>();
        List<byte[]> lists = new ArrayList<>();
        Map<ByteBuffer, Integer> known = new HashMap<>();
        int[] which = new int[blocks.size()];
        for (int i = 0; i < blocks.size(); i++) {
            byte[] block = blocks.get(i);
            which[i] = -1;
            if (block.length == 0) {
                continue;
            }
            Integer d = known.get(ByteBuffer.wrap(block));
            if (d == null) {
                int count = Tune.getWord(block, 0);
                List<byte[]> one = new ArrayList<>();
                int end = 2 + 4 * count;
                for (int n = 0; n < count; n++) {
                    int p = Tune.getLong(block, 2 + 4 * n);
                    one.add(Arrays.copyOfRange(block, p, p + 2 + Tune.getWord(block, p)));
                    end = Math.max(end, p + one.get(n).length);
                }
                d = entries.size();
                known.put(ByteBuffer.wrap(block), d);
                entries.add(one);
                lists.add(Arrays.copyOfRange(block, end, block.length));
            }
            which[i] = d;
        }
        int size = 0;
        int[] index = new int[entries.size()];
        for (int d = 0; d < entries.size(); d++) {
            size = Tune.align(size);
            index[d] = size;
            size += 2 + 4 * entries.get(d).size();
        }
        Map<ByteBuffer, Integer> placed = new HashMap<>();
        int[][] where = new int[entries.size()][];
        int[] listAt = new int[entries.size()];
        for (int d = 0; d < entries.size(); d++) {
            List<byte[]> one = entries.get(d);
            where[d] = new int[one.size()];
            boolean added = false;
            for (int n = 0; n < one.size(); n++) {
                Integer p = placed.get(ByteBuffer.wrap(one.get(n)));
                if (p != null) {
                    where[d][n] = p;
                    continue;
                }
                size = Tune.align(size);
                placed.put(ByteBuffer.wrap(one.get(n)), size);
                where[d][n] = size;
                size += one.get(n).length;
                added = true;
            }
            if (!added) {
                int shortest = 0;
                for (int n = 0; n < one.size(); n++) {
                    if (one.get(n).length < one.get(shortest).length) {
                        shortest = n;
                    }
                }
                size = Tune.align(size);
                where[d][shortest] = size;
                size += one.get(shortest).length;
            }
            listAt[d] = size;
            size += lists.get(d).length;
        }
        byte[] out = new byte[size];
        for (int d = 0; d < entries.size(); d++) {
            List<byte[]> one = entries.get(d);
            Tune.putWord(out, index[d], one.size());
            for (int n = 0; n < one.size(); n++) {
                Tune.putLong(out, index[d] + 2 + 4 * n, where[d][n] - index[d]);
                System.arraycopy(one.get(n), 0, out, where[d][n], one.get(n).length);
            }
            System.arraycopy(lists.get(d), 0, out, listAt[d], lists.get(d).length);
        }
        int[] at = new int[blocks.size()];
        for (int i = 0; i < blocks.size(); i++) {
            at[i] = which[i] < 0 ? -1 : index[which[i]];
        }
        return new Transformations(out, at);
    }

    /** The number of pages in the list after the transformation block at
     *  {@code block}, or 0 without a list (BINARIES.md 1.1). */
    static int pages(byte[] bound, int block) {
        int at = listAt(bound, block);
        return tagged(bound, at) ? bound[at + Pages.TAG.length] & 0xFF : 0;
    }

    /** Whether the tag of such a list is at {@code at}. */
    private static boolean tagged(byte[] bytes, int at) {
        return at + Pages.TAG.length < bytes.length && bytes[at] == Pages.TAG[0]
                && bytes[at + 1] == Pages.TAG[1];
    }

    /** Where the list of a transformation block is: after its index and its
     *  last transformation. */
    private static int listAt(byte[] bound, int block) {
        int count = Tune.getWord(bound, block);
        int end = block + 2 + 4 * count;
        for (int n = 0; n < count; n++) {
            int table = block + Tune.getLong(bound, block + 2 + 4 * n);
            end = Math.max(end, table + 2 + Tune.getWord(bound, table));
        }
        return end;
    }

    /**
     * The size of the page area for this transformation block, if at most
     * {@code reach} bytes are possible (BINARIES.md 5.6). Pages that do not
     * fit are left out, and each effect with such a page gets
     * {@code fallback} pages instead. The result is 0 if the list is empty,
     * and -1 if not even the fallback pages fit.
     */
    static int area(byte[] block, int reach, int fallback) {
        int at = listAt(block, 0);
        int pages = pages(block, 0);
        if (pages == 0) {
            return 0;
        }
        int first = at + Pages.TAG.length + 1;
        HashSet<Integer> pairs = new HashSet<>();
        int[] last = new int[4];
        for (int j = 0; j < pages; j++) {
            int effect = block[first + 3 * j] & 0xFF;
            pairs.add(effect << 8 | block[first + 3 * j + 1] & 0xFF);
            last[effect & 3] = j + 1;
        }
        int tables = pairs.size() * Tune.getWord(block, 0) + Sndh.PAGE_SPAN;
        int most = Math.floorDiv(reach - tables, Sndh.PAGE_BYTES);
        int placed = pages;
        int dropped = 0;
        while (placed + fallback * dropped > most) {
            placed--;
            if (placed < 0) {
                return -1;
            }
            dropped = 0;
            for (int one : last) {
                dropped += one > placed ? 1 : 0;
            }
        }
        return tables + Sndh.PAGE_BYTES * (placed + fallback * dropped);
    }

    /** The smallest page area for this block: its tables, and the fallback
     *  pages of each effect in the list (BINARIES.md 5.6). */
    static int least(byte[] block, int fallback) {
        int at = listAt(block, 0);
        int pages = pages(block, 0);
        int first = at + Pages.TAG.length + 1;
        HashSet<Integer> pairs = new HashSet<>();
        HashSet<Integer> effects = new HashSet<>();
        for (int j = 0; j < pages; j++) {
            effects.add(block[first + 3 * j] & 0xFF);
            pairs.add((block[first + 3 * j] & 0xFF) << 8 | block[first + 3 * j + 1] & 0xFF);
        }
        return pairs.size() * Tune.getWord(block, 0) + Sndh.PAGE_SPAN
                + Sndh.PAGE_BYTES * fallback * effects.size();
    }

    /** The near part of a host tune (BINARIES.md 7.2): the bound tune up to
     *  the end of its sources. The offsets of the reader, the table and the
     *  transformation block are 0 until init writes them. */
    static byte[] near(byte[] tuneFile, int state, Claims list) {
        return build(tuneFile, null, 0, state, list);
    }

    /**
     * Writes a bound tune: the header, the source index, the claim list, the
     * cut index, the pitch block and the DTX1 tables. With an image, this and
     * the transformation block follow.
     *
     * @param image the image, or null if the caller puts it and the
     *     transformation block elsewhere, and writes {@code IMAGE_AT} and
     *     {@code TRANSFORMATIONS_AT}
     * @param list the claim list for the bound tune
     */
    private static byte[] build(byte[] tuneFile, byte @Nullable [] image, int table,
                                int state, Claims list) {
        TuneFile tune = TuneFile.read(tuneFile);
        int version = layout(tune);
        int from = Tune.indexAt(tune.version());
        int index = indexAt(version);
        // only the sources with a table, so without copy from frame
        int count = tune.sources().size();
        byte[][] tables = new byte[count][];
        for (int i = 0; i < count; i++) {
            int at = Tune.getLong(tuneFile, from + 4 * i) & ~Tune.COUNTED;
            int to = i + 1 < count
                    ? Tune.getLong(tuneFile, from + 4 * (i + 1)) & ~Tune.COUNTED
                    : tuneFile.length;
            tables[i] = Arrays.copyOfRange(tuneFile, at, to);
        }
        // The sources come before the image, because ticks can only reach
        // them with a signed word as displacement. The transformation block
        // is last, because only frames read it. The cut index and the pitch
        // block come directly after the source index and the claim list, as
        // they do when the sources are shared (BINARIES.md 1.2, 3.1).
        int here = Tune.align(index + 4 * count);
        // The claim list is directly after the source index, at a multiple of
        // four, also when the sources are shared (BINARIES.md 1.2).
        byte[] claims = list.empty() ? new byte[0] : list.bytes();
        here = Tune.align(here + claims.length);
        byte[] cuts = new byte[0];
        int cutsAt = 0;
        if (Columns.cuts(tune.effects())) {
            int at = Tune.getLong(tuneFile, Tune.CUTS_AT);
            cuts = Arrays.copyOfRange(tuneFile, at, at + 2 + 8 * Tune.getWord(tuneFile, at));
            cutsAt = here;
            here = Tune.align(here + cuts.length);
        }
        // The scales and the tick handlers of the pitch sources come after the
        // state block of this table. Its size is in the pitch block, because
        // an image can have the reader and the size of another table.
        int pitchAt = here;
        byte[] pitch = new byte[0];
        if (version >= PITCH) {
            pitch = tune.pitch().bytes();
            Tune.putWord(pitch, PITCH_SIZE_AT, pitch.length);
            Tune.putLong(pitch, PITCH_STATE_AT, Tune.align(state));
            here = Tune.align(here + pitch.length);
            state = Tune.align(state)
                    + tune.pitch().room(tune.sources(), version == PITCH_CUT);
        }
        int[] sourceAt = new int[count];
        for (int i = 0; i < count; i++) {
            sourceAt[i] = here;
            here = Tune.align(here + tables[i].length);
        }
        int imageAt = image == null ? 0 : here;
        if (image != null) {
            here = Tune.align(here + image.length);
        }
        byte[] block = image == null ? new byte[0] : block(tuneFile);
        int blockAt = block.length == 0 ? 0 : here;
        here = Tune.align(here + block.length);
        byte[] bound = new byte[here];
        System.arraycopy(tuneFile, 0, bound, 0, Tune.TABLE_AT);
        System.arraycopy(MAGIC, 0, bound, 0, 4);
        Tune.putWord(bound, 4, version);
        // In a tune file bytes 10 and 11 have the offset of the name. Here
        // they are flags, so they are cleared first (BINARIES.md 1.1).
        bound[SYNC_AT] = 0;
        bound[RESTARTS_AT] = 0;
        for (int i = 0; i < 4; i++) {
            if (Link.restarts(tune, i)) {
                bound[RESTARTS_AT] |= (byte) (1 << i);
            }
        }
        if (Columns.bar(tune.effects())) {
            bound[SYNC_AT] |= (byte) BAR_MARK;
        }
        if (Columns.syncs(tune.effects())) {
            bound[SYNC_AT] |= (byte) SYNC_MARK;
        }
        if (Columns.lengths(tune.effects())) {
            bound[SYNC_AT] |= (byte) LENGTH_MARK;
        }
        if (claims.length > 0) {
            bound[SYNC_AT] |= (byte) CLAIM_MARK;
            System.arraycopy(claims, 0, bound, index + 4 * count, claims.length);
        }
        if (version >= PITCH) {
            Tune.putLong(bound, PITCH_AT, pitchAt);
            System.arraycopy(pitch, 0, bound, pitchAt, pitch.length);
        }
        bound[Tune.COUNT_AT] = (byte) count;
        Tune.putLong(bound, STATE_AT, state);
        Tune.putLong(bound, IMAGE_AT, imageAt);
        // The offset of this table in its image. The format block of an image
        // only has that of the first table, so every bound tune has the
        // offset of its table here.
        Tune.putLong(bound, TABLE_AT, table);
        if (version >= Tune.VERSION) {
            Tune.putLong(bound, TRANSFORMATIONS_AT, blockAt);
        }
        if (Columns.cuts(tune.effects())) {
            Tune.putLong(bound, CUTS_AT, cutsAt);
            System.arraycopy(cuts, 0, bound, cutsAt, cuts.length);
        }
        // bit 31 of the entry means that the source is counted, and it stays
        // set here for the player (SPEC.md 3.1)
        for (int i = 0; i < count; i++) {
            Tune.putLong(bound, index + 4 * i,
                    sourceAt[i] | (tune.counted().get(i) ? Tune.COUNTED : 0));
        }
        if (image != null) {
            System.arraycopy(image, 0, bound, imageAt, image.length);
        }
        System.arraycopy(block, 0, bound, blockAt, block.length);
        for (int i = 0; i < count; i++) {
            System.arraycopy(tables[i], 0, bound, sourceAt[i], tables[i].length);
        }
        return bound;
    }

    /**
     * Reads the bound tune at {@code at} in a file, which is an SNDH file or
     * a single bound tune. It reads the rate, the effects, the claim list,
     * the sources, the cuts, the pitch block, and the table, unpacked from
     * the image (BINARIES.md 1.2). The packed table and the transformations
     * are left empty. The version is that of the bound tune, and a tune file
     * of version 14 reads as one of version 13, with the same rows.
     *
     * @throws IllegalArgumentException if there is not a bound tune at
     *     {@code at}, if something in it is outside the file, or if its table
     *     has more rows than a tune can have (SPEC.md 3.3.3)
     */
    static TuneFile read(byte[] file, long at) {
        byte[] header = part(file, at, INDEX_AT + 8);
        int version = header.length < INDEX_AT + 8 ? 0 : Tune.getWord(header, 4);
        if (version < Tune.OLDEST || version > PITCH_CUT
                || !Arrays.equals(Arrays.copyOf(header, 4), MAGIC)) {
            throw new IllegalArgumentException("no bound tune at " + at);
        }
        int count = header[Tune.COUNT_AT] & 0xFF;
        byte[] index = part(file, at + indexAt(version), 4 * count);
        if (index.length < 4 * count) {
            throw new IllegalArgumentException("the source index at " + (at + indexAt(version))
                    + " is outside the file");
        }
        byte[] packed = part(file, at + Tune.getLong(header, IMAGE_AT)
                + (Tune.getLong(header, TABLE_AT) & 0xFFFFFFFFL), file.length);
        // too many rows are an error before the table is unpacked
        int rows = Dtx.header(packed).rows();
        if (rows > Tune.MOST_ROWS) {
            throw Tune.tooManyRows(rows);
        }
        Table table = Dtx.read(packed);
        List<Table> sources = new ArrayList<>();
        List<Boolean> counted = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            int entry = Tune.getLong(index, 4 * i);
            long from = at + (entry & ~Tune.COUNTED);
            Dtx.Header shape = Dtx.header(part(file, from, Dtx.HEADER));
            // a column has at most one byte more than its values (DTX,
            // SPEC.md 2.2)
            sources.add(Dtx1.read(part(file, from, shape.length()
                    + (long) shape.columns() * (shape.rows() * (long) shape.width() + 1))));
            counted.add((entry & Tune.COUNTED) != 0);
        }
        int effects = header[Tune.EFFECTS_AT] & 0xFF;
        List<TuneFile.Cut> cuts = Columns.cuts(effects)
                ? TuneFile.cuts(file, at + Tune.getLong(header, CUTS_AT)) : List.of();
        Pitch pitch = version >= PITCH ? pitch(file, at, count, version == PITCH_CUT)
                : Pitch.NONE;
        int marks = header[SYNC_AT];
        boolean claims = (marks & CLAIM_MARK) != 0;
        return new TuneFile(version, Tune.getWord(header, Tune.FRAME_RATE_AT),
                effects | (version >= PITCH ? Columns.PITCHES : 0)
                        | (version == PITCH_CUT ? Columns.PITCH_CUTS : 0)
                        | ((marks & SYNC_MARK) != 0 ? Columns.SYNCS : 0)
                        | ((marks & LENGTH_MARK) != 0 ? Columns.LENGTHS : 0)
                        | ((marks & BAR_MARK) != 0 ? Columns.BAR : 0)
                        | (claims ? Columns.CLAIMS : 0),
                new byte[0], table, sources, counted, List.of(), cuts,
                claims ? TuneFile.claims(file, at + indexAt(version) + 4 * count)
                        : Claims.NONE, pitch);
    }

    /** The pitch block of the bound tune at {@code at}, for so many sources.
     *  Its size is in the block. {@code cuts} is true if its pairs can have
     *  flags. */
    private static Pitch pitch(byte[] file, long at, int sources, boolean cuts) {
        long from = at + Tune.getLong(part(file, at + PITCH_AT, 4), 0);
        if (from < 0 || from + Pitch.HEAD > file.length) {
            throw Pitch.outside(from);
        }
        return Pitch.read(file, from,
                from + Tune.getWord(file, (int) from + PITCH_SIZE_AT), sources, cuts);
    }

    /** The bytes of the file from {@code at} on, at most {@code bytes} of
     *  them. */
    private static byte[] part(byte[] file, long at, long bytes) {
        if (at < 0 || at > file.length) {
            throw new IllegalArgumentException(at + " is outside the file");
        }
        return Arrays.copyOfRange(file, (int) at, (int) Math.min(file.length, at + bytes));
    }
}
