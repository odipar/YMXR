package org.ymxr;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import org.dtx.Dtx;
import org.dtx.Packager;
import org.dtx.Table;
import org.jspecify.annotations.Nullable;

/**
 * A tune bound with DTX's reader for playback (doc/BINARIES.md 1).
 * Sources precede the reader image; optional transformation tables follow
 * it. Frames prepare lookups from those tables; ticks read source rows
 * and prepared lookup pages.
 *
 * <pre>
 *  offset  bytes  what it is
 *  0       4      YMXB
 *  4       2      the version, the tune file's, $0007 to $000A
 *  6       2      the frame rate, in Hz
 *  8       1      effects used, the tune file's
 *  9       1      S, the source count, 0 to 127
 *  10      2      bytes 10 and 11 of the tune file, which a player skips
 *  12      4      the state block's bytes the image's reader needs
 *  16      4      where the image begins, signed
 *  20      4      where this tune's table is, from the image's first byte
 *  24      4      versions 10 and 11: where the transformation block
 *                 begins, signed, 0 in version 11 without mapping columns
 *  28      4      version 11: where the cut index begins, signed
 *  24..32  4S     the source index, at 24, at 28 in version 10 and at 32 in
 *                 version 11: where source 1 to S's DTX1 table begins, bit
 *                 31 the mark of a counted source
 *          ..     version 11: the cut index, on a long, the tune file's
 *          ..     the DTX1 tables, each on a long
 *          ..     the image, on a long
 *          ..     version 10: the transformation block, on a long
 * </pre>
 *
 * Every offset counts from the first byte. The transformation block is
 * the tune file's transformation index and transformations byte for byte
 * (SPEC.md 3.4), each offset of its index counted from its first byte,
 * then the list of the pages the tune maps through ({@link Pages}).
 */
final class Bound {

    static final byte[] MAGIC = {'Y', 'M', 'X', 'B'};

    static final int STATE_AT = 12;
    /** The byte of the bound tune whose bit 7, SYNC_MARK, marks a tune that
     *  syncs a voice, a tune file of version 13, 14 or 15, or of version 16
     *  with bit 15 of its word at 10 set, and bit 6, LENGTH_MARK, a table
     *  with the sync length columns, a tune file of version 15, or of
     *  version 16 with bit 14 of that word set: byte 10, the high byte of
     *  the name's offset, whose bit 5 is 0 in a tune file, and bits 7 and 6
     *  in versions 7 to 15, the name being within 8,192 bytes of the start
     *  (BINARIES.md 1.1, 1.2). */
    static final int SYNC_AT = 10;
    static final int SYNC_MARK = 0x80;
    static final int LENGTH_MARK = 0x40;
    /** Bit 5 of byte 10: the claim list follows the source index (BINARIES.md
     *  1.2; SPEC.md 3.6). */
    static final int CLAIM_MARK = 0x20;
    /** Bit 4 of byte 10: the table has the bar column, the last (SPEC.md
     *  3.3.5), the name being within 4,096 bytes of the start. */
    static final int BAR_MARK = 0x10;
    static final int IMAGE_AT = 16;
    static final int TABLE_AT = 20;
    static final int INDEX_AT = 24;

    /**
     * Offset of the version 10 transformation-block pointer
     * (BINARIES.md 1.2).
     */
    static final int TRANSFORMATIONS_AT = 24;

    /** Offset of the version 11 cut-index pointer (BINARIES.md 1.2). */
    static final int CUTS_AT = 28;

    /** The image's format block, and where the state block's bytes and the
     *  first table are in it (DTX, abi.md 1). */
    static final int FORMAT_AT = 16;
    static final int FORMAT_STATE_AT = 4;
    static final int FORMAT_TABLE_AT = 8;

    private Bound() {
    }

    /**
     * Source-index offset: 24 in versions 7 to 9; 28 in version 10, after
     * the transformation-block pointer; 32 in version 11, after the
     * cut-index pointer (BINARIES.md 1.2).
     */
    static int indexAt(int version) {
        return version == Tune.CUT ? CUTS_AT + 4
                : version == Tune.VERSION ? TRANSFORMATIONS_AT + 4 : INDEX_AT;
    }

    /**
     * Shared images and bound tunes in input order. Tunes with the same
     * image parameters share reader code (DTX abi.md 1). Each bound
     * tune omits its image and transformation block; their offsets
     * remain 0 until the caller places and patches them.
     *
     * @param image image number for each tune
     *
     * @param table table offset within each tune's image
     *
     * @param periods each tune's period, which the front of the core
     * writes into the reader, in a set of {@link Front#oneReader} and
     * empty in another
     *
     * @param blocks transformation block per tune, empty below version
     * 10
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
            // with the sources pooled a subtune keeps its header, its index
            // and the claim list and, in version 11, the cut index after the
            // index (1.3)
            if (Tune.getWord(tune, 4) == Tune.CUT) {
                int cuts = Tune.getLong(tune, CUTS_AT);
                return cuts + 2 + 8 * Tune.getWord(tune, cuts);
            }
            int index = indexAt(Tune.getWord(tune, 4)) + 4 * sources.tune()[i].length;
            return index + claimBytes(tune, index);
        }
    }

    /** The shared source tables: each distinct table, which of them each
     *  source of each tune is, and the bytes of all, each on a long. */
    record SourcePool(List<ByteBuffer> tables, int[][] tune, int bytes) {
        static final SourcePool EMPTY = new SourcePool(List.of(), new int[0][], 0);

        /** The shared table of each source of tune {@code i}, and none
         *  where the set shares none. */
        int[] of(int i) {
            return bytes == 0 ? new int[0] : tune[i];
        }
    }

    /**
     * Whole DTX1 tables in first-use order, where at least two tunes share
     * a table. The counted bit belongs to the index entry.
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

    /** The bytes of the claim list of a bound tune at {@code at}, the end
     *  of its source index, and 0 where bit 5 of byte 10 is clear
     *  (BINARIES.md 1.2). */
    static int claimBytes(byte[] bound, int at) {
        return (bound[SYNC_AT] & CLAIM_MARK) == 0 ? 0
                : Claims.HEAD + Claims.ENTRY * Tune.getWord(bound, at);
    }

    /** The tune file read, as every binder reads it. */
    static TuneFile readable(byte[] tuneFile) {
        return TuneFile.read(tuneFile);
    }

    /**
     * The version a bound tune of the tune file records, the layout of its
     * header and index (BINARIES.md 1.2): the tune file's, and for a tune
     * file of version 12 to 15 the version of its columns, 11 where it cuts
     * a source, 10 where it maps a value and cuts none, and 9 otherwise.
     * Bit 7 of its effects byte marks copy from frame, which the index
     * leaves out: copy from frame is source S, the tables plus 1 (SPEC.md
     * 3.1.7). Bits 7 and 6 of byte 10 mark a tune file of versions 13 to 15
     * and of version 15 (SYNC_AT).
     */
    static int layout(TuneFile tune) {
        if (tune.version() < Tune.COPY) {
            return tune.version();
        }
        return Columns.cuts(tune.effects()) ? Tune.CUT
                : Columns.maps(tune.effects()) ? Tune.VERSION : Tune.UNMAPPED;
    }

    /** The set of tunes bound with as few images as the figures allow. */
    static Set of(List<byte[]> tuneFiles) {
        List<Claims> lists = new ArrayList<>();
        for (byte[] tuneFile : tuneFiles) {
            lists.add(readable(tuneFile).claims());
        }
        return of(tuneFiles, lists);
    }

    /** The set of tunes bound with as few images as the figures allow, each
     *  tune with the claim list of {@code lists} at its place, the list a
     *  tool fills in (doc/claims.md 4.3). */
    static Set of(List<byte[]> tuneFiles, List<Claims> lists) {
        // A tune joins the first group whose image would carry its table:
        // the packager reads a table that does not fit, so the key names what
        // it reads it against.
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
        List<byte[]> images = new ArrayList<>();
        for (List<Integer> group : groups) {
            List<byte[]> tables = new ArrayList<>();
            for (int i : group) {
                tables.add(TuneFile.read(tuneFiles.get(i)).packed());
            }
            Packager.Packaged made = Packager.packaged(tables);
            images.add(made.image());
            for (int j = 0; j < group.size(); j++) {
                table[group.get(j)] = made.headers()[j];
            }
        }
        List<byte[]> tunes = new ArrayList<>();
        List<byte[]> blocks = new ArrayList<>();
        for (int i = 0; i < tuneFiles.size(); i++) {
            tunes.add(build(tuneFiles.get(i), null, table[i],
                    Tune.getLong(images.get(image[i]), FORMAT_AT + FORMAT_STATE_AT),
                    lists.get(i)));
            blocks.add(block(tuneFiles.get(i)));
        }
        return new Set(images, keys, tunes, image, table, new int[0], blocks,
                poolSources(tunes));
    }

    /** What an image fixes once, as a key two tables are grouped by and as
     *  a reader of the report sees it: the variant, the width, the unit,
     *  the column count of a table of 34 or 38, and a period multiple of 2
     *  or 4 (DTX abi.md 1). Under DTX3 to DTX6 each table defines its ring,
     *  under DTX5 and DTX6 its D, and the image has the copy code where a
     *  table of it has copies, so none of the three separates two tables. The period follows C at the writer's
     *  unit, so tables of 30, 34 and 38 columns go into separate images,
     *  and the key of a table of 30 is the key of version 9. */
    private static String shape(byte[] packed) {
        Dtx.Header header = Dtx.header(packed);
        int payload = header.length();
        int multiple = 1 << ((packed[payload + 3] & org.dtx.Dtx3.MULTIPLE) >> 2);
        return "DTX" + header.variant() + " at unit " + (packed[payload + 2] & 0xFF)
                + (header.columns() != Columns.C ? ", " + header.columns() + " columns" : "")
                + (multiple > 1 ? ", period multiple " + multiple : "")
                + ", values of " + header.width();
    }

    /**
     * Binds a tune file: header, recomputed source index, unchanged
     * DTX1 tables, packaged DTX3 to DTX6 image and, in version 10,
     * transformation block (doc/BINARIES.md 1).
     */
    static byte[] of(byte[] tuneFile) {
        return of(tuneFile, Claims.Fill.NONE);
    }

    /** The bound tune of a tune file, with the claim list {@code fill}
     *  writes for its implicit timers (doc/claims.md 4.3). */
    static byte[] of(byte[] tuneFile, Claims.Fill fill) {
        TuneFile tune = Sndh.filled(readable(tuneFile), fill);
        byte[] image = Packager.image(tune.packed());
        return build(tuneFile, image,
                Tune.getLong(image, FORMAT_AT + FORMAT_TABLE_AT),
                Tune.getLong(image, FORMAT_AT + FORMAT_STATE_AT), tune.claims());
    }

    /**
     * The bound tune's transformation block of a version 10 tune file, or
     * an empty array for versions 7 to 9: the tune file's block, copied
     * unchanged, then the list of the pages the tune maps through
     * ({@link Pages}, BINARIES.md 1.2). The tune file's block begins at
     * the header's long at 16 and ends after its index or last entry,
     * whichever is later. Index offsets are relative to the block, so
     * relocation preserves them. The reader has already checked bounds
     * (SPEC.md 3.4.2).
     */
    static byte[] block(byte[] tuneFile) {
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
        byte[] list = Pages.of(TuneFile.read(tuneFile));
        byte[] block = Arrays.copyOf(Arrays.copyOfRange(tuneFile, at, end),
                end - at + list.length);
        System.arraycopy(list, 0, block, end - at, list.length);
        return block;
    }

    /** The transformation blocks of a set laid out one after another, and
     *  the offset of each tune's block in them, -1 for a tune without
     *  one. */
    record Transformations(byte[] bytes, int[] at) {
    }

    /**
     * The transformation blocks of a set laid out from an offset on a long
     * (BINARIES.md 3.1): the index of each distinct block, then each
     * distinct transformation once, and each block's list right after the
     * last transformation the block indexes first, or after a copy of its
     * shortest where an earlier block indexes each of its transformations.
     * A block's list is then past the furthest end of its index and of each
     * transformation it indexes, where init reads it (1.1, 1.5), and a
     * frame reads a transformation through its index entry at any
     * offset.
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

    /** The pages the list after a bound tune's transformation block at
     *  {@code block} counts, 0 where no list follows it (BINARIES.md
     *  1.1). */
    static int pages(byte[] bound, int block) {
        int at = listAt(bound, block);
        return tagged(bound, at) ? bound[at + Pages.TAG.length] & 0xFF : 0;
    }

    /** Whether the list's tag is at {@code at}. */
    private static boolean tagged(byte[] bytes, int at) {
        return at + Pages.TAG.length < bytes.length && bytes[at] == Pages.TAG[0]
                && bytes[at + 1] == Pages.TAG[1];
    }

    /** Where the list is after the transformation block at {@code block}:
     *  past its index and its last transformation. */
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
     * The page area the transformation block {@code block} needs within
     * {@code reach} bytes, its pages placed by the rule of BINARIES.md 5.6,
     * {@code fallback} pages for each effect a page of the list falls back
     * on; 0 where the list counts no page, and -1 where even the fallback
     * pages do not fit.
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

    /** The least page area the block {@code block} needs: its tables and a
     *  fallback for each effect of its list (BINARIES.md 5.6). */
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

    /** The near part of a host tune (BINARIES.md 7.2): the bound tune as
     *  far as the end of its sources, with the offsets of the reader, the
     *  table and the transformation block at 0 until init writes them. */
    static byte[] near(byte[] tuneFile, int state, Claims list) {
        return build(tuneFile, null, 0, state, list);
    }

    /**
     * Builds the bound header, source index and DTX1 tables. If an
     * image is supplied, append it and the version 10 transformation
     * block.
     *
     * @param image the image to append, or null for a shared image
     * placed by the caller, which patches {@code IMAGE_AT} and version
     * 10 {@code TRANSFORMATIONS_AT}
     * @param list the claim list the bound tune has
     */
    private static byte[] build(byte[] tuneFile, byte @Nullable [] image, int table,
                                int state, Claims list) {
        TuneFile tune = TuneFile.read(tuneFile);
        int version = layout(tune);
        int from = Tune.indexAt(tune.version());
        int index = indexAt(version);
        // the tables; copy from frame, source S, is the count plus 1
        int count = tune.sources().size();
        byte[][] tables = new byte[count][];
        for (int i = 0; i < count; i++) {
            int at = Tune.getLong(tuneFile, from + 4 * i) & ~Tune.COUNTED;
            int to = i + 1 < count
                    ? Tune.getLong(tuneFile, from + 4 * (i + 1)) & ~Tune.COUNTED
                    : tuneFile.length;
            tables[i] = Arrays.copyOfRange(tuneFile, at, to);
        }
        // Place sources before the image to preserve their reach
        // through the player's signed word displacements. Put the
        // transformation block last: frames read it, while ticks read
        // sources and prepared lookup pages. The cut index follows the
        // source index, where a subtune whose sources an SNDH file pools
        // keeps it (BINARIES.md 1.3).
        int here = Tune.align(index + 4 * count);
        // The claim list follows the source index, on a long, as the cut
        // index does where a subtune's sources are pooled (BINARIES.md 1.2).
        byte[] claims = list.empty() ? new byte[0] : list.bytes();
        here = Tune.align(here + claims.length);
        byte[] cuts = new byte[0];
        int cutsAt = 0;
        if (version == Tune.CUT) {
            int at = Tune.getLong(tuneFile, Tune.CUTS_AT);
            cuts = Arrays.copyOfRange(tuneFile, at, at + 2 + 8 * Tune.getWord(tuneFile, at));
            cutsAt = here;
            here = Tune.align(here + cuts.length);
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
        // bits 7 to 4 of byte 10 are marks here and part of the name's
        // offset in a tune file of version 7 to 15, so the marks begin
        // clear (BINARIES.md 1.1)
        bound[SYNC_AT] &= 0x0F;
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
        bound[Tune.COUNT_AT] = (byte) count;
        Tune.putLong(bound, STATE_AT, state);
        Tune.putLong(bound, IMAGE_AT, imageAt);
        // Where this tune's table is in the image it is packaged into. An
        // image of one names it in its format block; one of several
        // names the first, so a tune past the first records a separate offset.
        Tune.putLong(bound, TABLE_AT, table);
        if (version >= Tune.VERSION) {
            Tune.putLong(bound, TRANSFORMATIONS_AT, blockAt);
        }
        if (version == Tune.CUT) {
            Tune.putLong(bound, CUTS_AT, cutsAt);
            System.arraycopy(cuts, 0, bound, cutsAt, cuts.length);
        }
        // A counted source's mark is in the index a player reads, so
        // bit 31 is in the binding beside the offset (SPEC.md 3.1).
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
     * The tune of the bound tune at {@code at} of {@code file}, an SNDH file
     * or a bound tune written alone: its rate, its effects, its claim list
     * as the file has it, its sources and its cuts, and its table unpacked
     * from the image (BINARIES.md 1.2). The version is the bound tune's.
     * The packed table and the transformations are left empty, and a tune
     * file of version 14 reads as one of version 13, whose rows are the
     * same.
     *
     * @throws IllegalArgumentException where {@code at} is not a bound tune,
     *     or an offset or a table of it is outside the file
     */
    static TuneFile read(byte[] file, long at) {
        byte[] header = part(file, at, INDEX_AT + 8);
        int version = header.length < INDEX_AT + 8 ? 0 : Tune.getWord(header, 4);
        if (version < Tune.OLDEST || version > Tune.CUT
                || !Arrays.equals(Arrays.copyOf(header, 4), MAGIC)) {
            throw new IllegalArgumentException("no bound tune at " + at);
        }
        int count = header[Tune.COUNT_AT] & 0xFF;
        byte[] index = part(file, at + indexAt(version), 4 * count);
        if (index.length < 4 * count) {
            throw new IllegalArgumentException("the source index at " + (at + indexAt(version))
                    + " is outside the file");
        }
        Table table = Dtx.read(part(file, at + Tune.getLong(header, IMAGE_AT)
                + (Tune.getLong(header, TABLE_AT) & 0xFFFFFFFFL), file.length));
        List<Table> sources = new ArrayList<>();
        List<Boolean> counted = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            int entry = Tune.getLong(index, 4 * i);
            long from = at + (entry & ~Tune.COUNTED);
            Dtx.Header shape = Dtx.header(part(file, from, Dtx.HEADER));
            // a column at most a byte past its values (DTX, SPEC.md 2.2)
            sources.add(Dtx.read(part(file, from, shape.length()
                    + (long) shape.columns() * (shape.rows() * (long) shape.width() + 1))));
            counted.add((entry & Tune.COUNTED) != 0);
        }
        int marks = header[SYNC_AT];
        boolean claims = (marks & CLAIM_MARK) != 0;
        return new TuneFile(version, Tune.getWord(header, Tune.FRAME_RATE_AT),
                header[Tune.EFFECTS_AT] & 0xFF
                        | ((marks & SYNC_MARK) != 0 ? Columns.SYNCS : 0)
                        | ((marks & LENGTH_MARK) != 0 ? Columns.LENGTHS : 0)
                        | ((marks & BAR_MARK) != 0 ? Columns.BAR : 0)
                        | (claims ? Columns.CLAIMS : 0),
                new byte[0], table, sources, counted, List.of(),
                version == Tune.CUT
                        ? TuneFile.cuts(file, at + Tune.getLong(header, CUTS_AT)) : List.of(),
                claims ? TuneFile.claims(file, at + indexAt(version) + 4 * count)
                        : Claims.NONE);
    }

    /** The {@code bytes} bytes of {@code file} at {@code at}, or those up to
     *  its end where that is nearer. */
    private static byte[] part(byte[] file, long at, long bytes) {
        if (at < 0 || at > file.length) {
            throw new IllegalArgumentException(at + " is outside the file");
        }
        return Arrays.copyOfRange(file, (int) at, (int) Math.min(file.length, at + bytes));
    }
}
