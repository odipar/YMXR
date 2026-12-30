package org.ymxr;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.dtx.Packager;
import org.jspecify.annotations.Nullable;
import org.ymxs.tool.Tool;

/**
 * One player for tunes that a host program loads itself, at any address
 * (doc/BINARIES.md 7).
 *
 * <p>A host player is the front {@code 68k/YMXR_host.S}, a core as in an SNDH
 * file, the page area, the room, and one DTX reader. A host tune is a tune
 * file that is bound without a reader ({@link Bound}): a header, the near
 * part, the packed table and the transformation block. The ticks read the
 * near part, and they can only reach a limited distance. Init therefore
 * copies it into the room. The player reads the rest of the tune where the
 * host loaded it.
 *
 * <pre>
 *   the front        bytes  what it is
 *   0                12     three bra.w, to init, exit and play
 *   12               4      YMXH
 *   16               2      the version, 1
 *   18               2      where the core begins
 *   20               4      the size of the workspace, for the player and
 *                           for the largest tune
 *   24               4      where the room begins
 *   28               4      the size of the room, 0 if the ticks read a row
 *                           through an absolute address
 *   32               4      where the reader begins
 *   36               4      the size of the player's part of the workspace
 *
 *   the host tune    bytes  what it is
 *   0                4      YMXT
 *   4                2      the version, 1. A tune with tables in a resident
 *                           bank has version 2 and a longer header (Bank)
 *   6                1      the DTX variant of the table
 *   7                1      its unit
 *   8                2      the period of its reader, P
 *   10               2      0
 *   12               4      the size of the near part, a multiple of 4
 *   16               4      where the packed table begins
 *   20               4      where the transformation block begins, or 0
 *   24               4      the size of the tune's part of the workspace
 *   28               ..     the near part, then the table and the block, each
 *                           at a multiple of 4
 * </pre>
 *
 * <p>All offsets count from the first byte of the player or of the tune.
 */
final class Host {

    static final byte[] PLAYER_MAGIC = {'Y', 'M', 'X', 'H'};
    static final byte[] TUNE_MAGIC = {'Y', 'M', 'X', 'T'};
    static final int MAGIC_AT = 12;
    static final int CORE_AT = 18;
    static final int WORK_AT = 20;
    static final int ROOM_AT = 24;
    static final int ROOM_BYTES_AT = 28;
    static final int READER_AT = 32;
    static final int PLAYER_MEMORY_AT = 36;

    /** Where the front has the subtune table for the core, with one tune. */
    static final int TABLE_AT = 40;

    /** Where the front has the number of its release. */
    static final int RELEASE_AT = 46;

    static final int VERSION = 1;
    static final int TUNE_VARIANT_AT = 6;
    static final int TUNE_UNIT_AT = 7;
    static final int TUNE_PERIOD_AT = 8;
    static final int TUNE_RELEASE_AT = 10;
    static final int TUNE_NEAR_AT = 12;
    static final int TUNE_TABLE_AT = 16;
    static final int TUNE_TRANSFORMATIONS_AT = 20;
    static final int TUNE_MEMORY_AT = 24;
    static final int TUNE_HEAD = 28;

    /** The version of a host tune with tables in a resident bank ({@link
     *  Bank}), the offsets of its extra fields, and the size of its header. */
    static final int BANK_VERSION = 2;
    static final int TUNE_BANK_AT = 28;
    static final int TUNE_ROOM_AT = 32;
    static final int TUNE_LISTED_AT = 36;
    static final int TUNE_BANK_HEAD = 40;

    /** The format block of the reader: the variant, the period, the unit and
     *  the width, and the end of the block (DTX, abi.md 1). */
    static final int VARIANT_AT = Bound.FORMAT_AT + 3;
    static final int PERIOD_AT = Bound.FORMAT_AT + 14;
    static final int UNIT_AT = Bound.FORMAT_AT + 18;
    static final int WIDTH_AT = Bound.FORMAT_AT + 19;
    private static final int FORMAT_END = Bound.FORMAT_AT + 28;

    /** The flag of the two tools that can write a host player and a host
     *  tune. */
    static final String[] FLAG = {"-host"};

    private Host() {
    }

    /** Whether {@code flags} has {@code -host}. This flag does not have a
     *  value, and it cannot be used with the flags for the tags. */
    static boolean asked(Tool tool, List<String> flags) {
        boolean asked = false;
        for (String flag : flags) {
            if (flag.equals(FLAG[0])) {
                asked = true;
            } else if (flag.startsWith(FLAG[0])) {
                throw tool.usage("not a flag of the tool: " + flag);
            }
        }
        for (String flag : flags) {
            boolean core = flag.equals("-callbacks") || flag.equals("-carried");
            if (asked && (flag.startsWith("-t") || flag.startsWith("-w")
                    || flag.startsWith("-vbl") || flag.startsWith("-c") && !core)) {
                throw tool.usage("a host player has no tag block: -host leaves out " + flag);
            }
        }
        return asked;
    }

    /** The host player that {@code ymxr-sndh -host} writes, and its report. */
    static byte[] made(Tool tool, Sndh.Call call, List<byte[]> tunes, @Nullable Bank bank,
                       Report report) {
        Player player;
        try {
            player = player(tunes, new Sndh.Options("", null, null, call.monitor(),
                    call.lean(), call.ticks(), call.asked(), call.link(), null, call.fill(),
                    call.callbacks(), call.buffered()), bank);
        } catch (IllegalArgumentException wrong) {
            throw tool.wrong(Tool.WRONG, String.valueOf(wrong.getMessage()));
        }
        if (report.says()) {
            report.say("a host player for " + Report.count(tunes.size(), "tune", "tunes"));
            report.row("the core", player.binary().name() + ", "
                    + Report.count(player.core(), "byte", "bytes")
                    + (call.link() ? ", linked for the tunes" : ""));
            if (player.area() > 0) {
                report.row("the page area", Report.count(player.area(), "byte", "bytes"));
            }
            report.row("the room", player.room() > 0
                    ? Report.count(player.room(), "byte", "bytes")
                            + ", the near part of the largest tune"
                    : "none, ticks that read a row through an absolute address");
            report.row("the reader", shape(player.file(),
                    Tune.getLong(player.file(), READER_AT)) + ", "
                    + Report.count(player.reader(), "byte", "bytes"));
            int fixed = Tune.getLong(player.file(), PLAYER_MEMORY_AT);
            report.row("the workspace", Report.count(player.workspace(), "byte", "bytes")
                    + ", which the host finds: " + fixed + " of the player and "
                    + (player.workspace() - fixed) + " of the largest tune");
        }
        return player.file();
    }

    /** A host player, with the values that the report needs. */
    record Player(byte[] file, Binaries.Binary binary, int core, int area, int room,
            int reader, int workspace) {
    }

    /** The reader for the table of a tune: the part of the image before the
     *  table. */
    private static byte[] reader(TuneFile tune) {
        return reader(Packager.image(tune.packed()));
    }

    /** The reader of an image: the bytes before its first table. */
    static byte[] reader(byte[] image) {
        return Arrays.copyOf(image, Tune.getLong(image, Bound.FORMAT_AT + Bound.FORMAT_TABLE_AT));
    }

    /** The variant and the unit of the reader at {@code at}, in words. */
    static String shape(byte[] reader, int at) {
        return "DTX" + reader[at + VARIANT_AT] + " at unit " + reader[at + UNIT_AT];
    }

    /**
     * The one reader for a set. It is the longest one, since a reader for a
     * table with copies can also read a table without them (DTX, abi.md 1).
     * @throws IllegalArgumentException if the tables need readers of
     *     different variants or units
     */
    private static byte[] reader(List<TuneFile> tunes) {
        byte[] longest = new byte[0];
        List<byte[]> readers = new ArrayList<>();
        for (TuneFile tune : tunes) {
            byte[] one = reader(tune);
            readers.add(one);
            if (one.length > longest.length) {
                longest = one;
            }
        }
        for (int i = 0; i < readers.size(); i++) {
            byte[] one = readers.get(i);
            if (one[VARIANT_AT] != longest[VARIANT_AT] || one[UNIT_AT] != longest[UNIT_AT]
                    || one[WIDTH_AT] != longest[WIDTH_AT]
                    || one.length == longest.length && !Arrays.equals(one, FORMAT_END,
                            one.length, longest, FORMAT_END, longest.length)) {
                throw new IllegalArgumentException("a host player has one reader, of "
                        + shape(longest, 0) + " here, and tune " + (i + 1) + " is " + shape(one, 0)
                        + ": pack each tune with the same -dtx and -k");
            }
        }
        return longest;
    }

    /**
     * The host player for these tune files. It has the core that an SNDH file
     * of these tunes would have, and a room and a workspace for the largest
     * of them.
     * @throws IllegalArgumentException if a tune file cannot be read, if the
     *     set needs more than one reader, or if the ticks cannot reach the
     *     end of the room in the way that was asked for
     */
    static Player player(List<byte[]> tuneFiles, Sndh.Options options) {
        return player(tuneFiles, options, null);
    }

    /** The same, for tunes that can have source tables in {@code bank}. If
     *  the bank has no table of these tunes, the player is the one without a
     *  bank. */
    static Player player(List<byte[]> tuneFiles, Sndh.Options options, @Nullable Bank bank) {
        if (tuneFiles.isEmpty()) {
            throw new IllegalArgumentException("no tune files: a host player is linked for"
                    + " one tune at least");
        }
        if (options.buffered() && options.lean()) {
            throw new IllegalArgumentException(Sndh.BUFFERED_LEAN);
        }
        List<TuneFile> tunes = new ArrayList<>();
        List<Claims> lists = new ArrayList<>();
        boolean defers = false;
        boolean maps = false;
        for (int i = 0; i < tuneFiles.size(); i++) {
            TuneFile tune;
            try {
                tune = Sndh.filled(TuneFile.read(tuneFiles.get(i)), options.fill());
            } catch (IllegalArgumentException wrong) {
                throw new IllegalArgumentException("tune " + (i + 1) + ": "
                        + wrong.getMessage(), wrong);
            }
            tunes.add(tune);
            lists.add(tune.claims());
            defers |= Sndh.defers(tune);
            maps |= Sndh.maps(tune);
        }
        byte[] reader = reader(tunes);
        // A host tune has the list of the pages for every player, so the area
        // for the pages has room for all of them, also for those that a
        // player with short loops does not read. The reader of a host player
        // has one ring in a page, also if the player is for one tune, because
        // a host can load others.
        Bound.Set set = Bound.of(tuneFiles, lists, 0, Packager::packaged);
        int loops = Sndh.loops(options, defers, tunes);
        int near = 0;
        int state = 0;
        for (byte[] tune : set.tunes()) {
            near = Math.max(near, tune.length);
            state = Math.max(state, Tune.getLong(tune, Bound.STATE_AT));
        }
        boolean pcrel = options.ticks() != Sndh.Ticks.ABSOLUTE;
        // The workspace keeps the room for every tune, because a host can load
        // one with more sources than these.
        byte[] core = Sndh.chosen(options, pcrel, defers, maps, tunes, loops, false);
        if (pcrel && roomEnd(core, set, near) > Sndh.PCREL_REACH) {
            if (options.ticks() == Sndh.Ticks.PCREL) {
                throw new IllegalArgumentException("the room of the tunes ends "
                        + roomEnd(core, set, near) + " bytes past the core's first handler,"
                        + " and a tick that reads a row through the program counter reaches "
                        + Sndh.PCREL_REACH);
            }
            pcrel = false;
            core = Sndh.chosen(options, false, defers, maps, tunes, loops, false);
        }
        Sndh.checkArea(core, set);
        boolean banked = bank != null && bank.uses(set.tunes());
        byte[] front = Binaries.carried((banked ? Binaries.HOST_BANK : Binaries.HOST).name());
        int area = Sndh.area(core, set);
        int room = pcrel ? near : 0;
        int pagesAt = Sndh.even(core.length);
        int roomAt = Tune.align(pagesAt + area);
        int readerAt = roomAt + room;
        int fixed = Tune.align(Tune.getWord(core, Sndh.CORE_FIXED_AT));
        int workspace = fixed + Tune.align(state);
        byte[] file = new byte[front.length + readerAt + reader.length];
        System.arraycopy(front, 0, file, 0, front.length);
        System.arraycopy(core, 0, file, front.length, core.length);
        System.arraycopy(reader, 0, file, front.length + readerAt, reader.length);
        Tune.putLong(file, WORK_AT, workspace);
        Tune.putLong(file, ROOM_AT, front.length + roomAt);
        Tune.putLong(file, ROOM_BYTES_AT, room);
        Tune.putLong(file, READER_AT, front.length + readerAt);
        Tune.putLong(file, PLAYER_MEMORY_AT, fixed);
        Tune.putLong(file, front.length + Sndh.CORE_TABLE_AT, TABLE_AT - front.length);
        if (area > 0) {
            Tune.putLong(file, front.length + Sndh.CORE_PAGES_AT, pagesAt);
        }
        return new Player(file, Binaries.binary(options.monitor(), options.lean(), pcrel,
                defers, maps, options.callbacks(), options.buffered()), core.length, area,
                room, reader.length, workspace);
    }

    /** The end of a room of {@code near} bytes after the page area, counted
     *  from the first handler, at field 26 of the core (BINARIES.md 2.1). */
    private static int roomEnd(byte[] core, Bound.Set set, int near) {
        return Tune.align(Sndh.even(core.length) + Math.max(0, Sndh.area(core, set))) + near
                - Tune.getWord(core, Sndh.CORE_HANDLERS_AT);
    }

    /** The host tune for a tune file. {@code fill} selects the claims to add
     *  for its implicit timers (doc/claims.md 4.3). */
    static byte[] tune(byte[] tuneFile, Claims.Fill fill) {
        return tune(tuneFile, fill, null);
    }

    /** The host tune for a tune file, without the source tables that are in
     *  {@code bank}. If the bank is null, or has no table of the tune, the
     *  host tune is of version 1. */
    static byte[] tune(byte[] tuneFile, Claims.Fill fill, @Nullable Bank bank) {
        TuneFile tune = Sndh.filled(TuneFile.read(tuneFile), fill);
        byte[] image = Packager.image(tune.packed());
        byte[] near = Bound.near(tuneFile,
                Tune.getLong(image, Bound.FORMAT_AT + Bound.FORMAT_STATE_AT), tune.claims());
        // the state block of the near part also has the workspace of the pitch
        // sources
        int state = Tune.getLong(near, Bound.STATE_AT);
        byte[] table = tune.packed();
        byte[] block = Bound.block(tuneFile);
        int room = near.length;
        byte[] listed = new byte[0];
        if (bank != null) {
            Bank.Split split = bank.split(near);
            near = split.near();
            listed = split.listed();
        }
        int head = listed.length > 0 ? TUNE_BANK_HEAD : TUNE_HEAD;
        int tableAt = head + near.length + listed.length;
        int blockAt = Tune.align(tableAt + table.length);
        byte[] out = new byte[blockAt + Tune.align(block.length)];
        System.arraycopy(TUNE_MAGIC, 0, out, 0, TUNE_MAGIC.length);
        Tune.putWord(out, 4, listed.length > 0 ? BANK_VERSION : VERSION);
        out[TUNE_VARIANT_AT] = image[VARIANT_AT];
        out[TUNE_UNIT_AT] = image[UNIT_AT];
        Tune.putWord(out, TUNE_PERIOD_AT, Tune.getWord(image, PERIOD_AT));
        Tune.putWord(out, TUNE_RELEASE_AT,
                Tune.getWord(Binaries.carried(Binaries.HOST.name()), RELEASE_AT));
        Tune.putLong(out, TUNE_NEAR_AT, near.length);
        Tune.putLong(out, TUNE_TABLE_AT, tableAt);
        Tune.putLong(out, TUNE_TRANSFORMATIONS_AT, block.length == 0 ? 0 : blockAt);
        Tune.putLong(out, TUNE_MEMORY_AT, Tune.align(state));
        if (bank != null && listed.length > 0) {
            Tune.putLong(out, TUNE_BANK_AT, bank.id());
            Tune.putLong(out, TUNE_ROOM_AT, room);
            Tune.putLong(out, TUNE_LISTED_AT, listed.length / Bank.ENTRY);
        }
        System.arraycopy(near, 0, out, head, near.length);
        System.arraycopy(listed, 0, out, head + near.length, listed.length);
        System.arraycopy(table, 0, out, tableAt, table.length);
        System.arraycopy(block, 0, out, blockAt, block.length);
        return out;
    }

    /** Whether {@code file} is a host tune, according to its first four
     *  bytes. */
    static boolean tune(byte[] file) {
        return file.length >= TUNE_HEAD
                && Arrays.equals(TUNE_MAGIC, Arrays.copyOf(file, TUNE_MAGIC.length));
    }
}
