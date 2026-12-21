package org.ymxr;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.dtx.Packager;
import org.jspecify.annotations.Nullable;

/**
 * The front of the core in an SNDH file (doc/BINARIES.md 3.5). A set whose
 * tunes need one DTX reader at more than one period has one reader and the
 * front, {@code 68k/YMXR_set.S}, whose init writes the period of the
 * subtune into it. A set whose tunes end past the reach of the PC-relative
 * ticks has the front and a room within the reach, into which init copies
 * the subtune. Every other file is the core alone.
 *
 * <p>The front has the entries and the descriptor of a core, with its
 * offsets from the front, so every reader of a core reads a core with the
 * front.
 */
final class Front {

    /** Bit 8 of the flags word, set in the descriptor of a front. */
    static final int FLAG = 256;

    /** Where the front records its bytes, after which the core begins, a
     *  word; the room's offset, a long, 0 where no subtune is copied; and
     *  the core's subtune table. */
    static final int CORE_AT = 42;
    static final int ROOM_AT = 44;
    static final int TABLE_AT = 48;

    /** The bytes before each bound tune behind a front: the period of its
     *  reader, and the longs init copies into the room. */
    static final int WORDS = 4;

    private Front() {
    }

    /** Where the core begins whose descriptor or whose front's is at
     *  {@code at}. */
    static int core(byte[] file, int at) {
        return fronts(file, at) ? at + Tune.getWord(file, at + CORE_AT) : at;
    }

    private static boolean fronts(byte[] file, int at) {
        return (Tune.getWord(file, at + Sndh.CORE_FLAGS_AT) & FLAG) != 0;
    }

    /** Where the room of the front at {@code at} begins, and 0 where the
     *  file has none. It ends at the subtune table. */
    static int room(byte[] file, int at) {
        int room = fronts(file, at) ? Tune.getLong(file, at + ROOM_AT) : 0;
        return room == 0 ? 0 : at + room;
    }

    /** Whether init copies subtune {@code subtune}, from 0, into the room
     *  of the front at {@code at}. */
    static boolean copied(byte[] file, int at, int subtune) {
        if (room(file, at) == 0) {
            return false;
        }
        int table = at + Tune.getLong(file, at + Sndh.CORE_TABLE_AT);
        int tune = at + Tune.getLong(file, table + 2 + 4 * subtune);
        return Tune.getWord(file, tune - 2) != 0;
    }

    /** The core behind its front: the front's descriptor is the core's,
     *  bit 8 set and the offsets of the state byte and of the handlers from
     *  the front. */
    static byte[] with(byte[] core) {
        byte[] front = Binaries.carried(Binaries.FRONT.name());
        int bytes = front.length;
        int flags = Tune.getWord(core, Sndh.CORE_FLAGS_AT);
        byte[] out = Arrays.copyOf(front, bytes + core.length);
        System.arraycopy(core, 0, out, bytes, core.length);
        System.arraycopy(core, Sndh.CORE_READS_AT, out, Sndh.CORE_READS_AT,
                Sndh.CORE_TABLE_AT - Sndh.CORE_READS_AT);
        Tune.putWord(out, Sndh.CORE_FLAGS_AT, flags | FLAG);
        for (int at : new int[] {Sndh.CORE_STATE_AT, Sndh.CORE_HANDLERS_AT}) {
            Tune.putWord(out, at, bytes + Tune.getWord(core, at));
        }
        if ((flags & Sndh.CORE_BUFFERED) != 0) {
            Tune.putWord(out, Sndh.frameAt(flags), Tune.getWord(core, Sndh.frameAt(flags)));
        }
        return out;
    }

    /** The set with one image a variant, unit and width: the longest reader
     *  of its tables, since the reader of a table with copies reads a table
     *  without them (DTX, abi.md 1), then the tables. The front writes the
     *  period, which the images of {@link Bound#of} separate the tables
     *  by. */
    static Bound.Set oneReader(Bound.Set set, List<byte[]> tuneFiles) {
        int n = tuneFiles.size();
        List<String> keys = new ArrayList<>();
        List<byte[]> readers = new ArrayList<>();
        List<Integer> states = new ArrayList<>();
        int[] image = new int[n];
        int[] table = new int[n];
        int[] periods = new int[n];
        List<byte[]> packed = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            packed.add(Bound.readable(tuneFiles.get(i)).packed());
            byte[] one = Packager.image(packed.get(i));
            byte[] reader = Host.reader(one);
            periods[i] = Tune.getWord(one, Host.PERIOD_AT);
            String key = Host.shape(reader, 0) + ", values of " + reader[Host.WIDTH_AT];
            int state = Tune.getLong(one, Bound.FORMAT_AT + Bound.FORMAT_STATE_AT);
            int at = keys.indexOf(key);
            if (at < 0) {
                at = keys.size();
                keys.add(key);
                readers.add(reader);
                states.add(state);
            }
            if (reader.length > readers.get(at).length) {
                readers.set(at, reader);
            }
            states.set(at, Math.max(states.get(at), state));
            image[i] = at;
        }
        List<byte[]> images = new ArrayList<>();
        List<byte[]> tunes = new ArrayList<>(set.tunes());
        for (int k = 0; k < keys.size(); k++) {
            byte[] out = readers.get(k).clone();
            Tune.putLong(out, Bound.FORMAT_AT + Bound.FORMAT_STATE_AT, states.get(k));
            for (int i = 0; i < n; i++) {
                if (image[i] == k) {
                    table[i] = Tune.align(out.length);
                    out = Arrays.copyOf(out, table[i] + packed.get(i).length);
                    System.arraycopy(packed.get(i), 0, out, table[i], packed.get(i).length);
                    byte[] tune = tunes.get(i).clone();
                    Tune.putLong(tune, Bound.TABLE_AT, table[i]);
                    tunes.set(i, tune);
                }
            }
            images.add(out);
        }
        return new Bound.Set(images, keys, tunes, image, table, periods, set.blocks(),
                set.sources());
    }

    /**
     * Where the parts of an SNDH file up to its images are, from the core's
     * first byte, or from its front's.
     *
     * @param front the front's bytes, 0 for the core alone
     *
     * @param tunes where each subtune's bound tune is
     *
     * @param tables where each table of the shared sources is
     *
     * @param copied each subtune init copies into the room
     *
     * @param reached the end of what a tick reads
     *
     * @param end the end of the bound tunes and the shared sources
     */
    record Arrangement(int front, int pages, int area, int room, int table, int[] tunes,
            int[] tables, boolean[] copied, int reached, int end) {

        /** The end of what a tick reads from the core's field 26. */
        int after(byte[] core) {
            return reached - front - Tune.getWord(core, Sndh.CORE_HANDLERS_AT);
        }
    }

    /** The arrangement of a set whose subtunes stay where the file has them,
     *  behind the core alone, or its front of {@code front} bytes. */
    static Arrangement arranged(byte[] core, Bound.Set set, int front) {
        return arranged(core, set, front, inOrder(set), set.tunes().size(), 0);
    }

    /** A set behind the core, or its front of {@code front} bytes. The
     *  subtunes of {@code order} from the first {@code moved} on play from a
     *  room of {@code bytes} bytes, and the others before them. */
    private static Arrangement arranged(byte[] core, Bound.Set set, int front,
                                        List<Integer> order, int moved, int bytes) {
        int n = set.tunes().size();
        List<java.nio.ByteBuffer> shared = set.sources().tables();
        int pages = front + Sndh.even(core.length);
        int area = Math.max(0, Sndh.area(core, set));
        int at = pages + area;
        int room = 0;
        int reached = 0;
        if (bytes > 0) {
            room = Tune.align(at);
            at = room + bytes;
            reached = at;
        }
        int table = Sndh.even(at);
        at = table + 2 + 4 * n;
        int words = front > 0 ? WORDS : 0;
        int[] tunes = new int[n];
        boolean[] copied = new boolean[n];
        for (int k = 0; k < n; k++) {
            int i = order.get(k);
            tunes[i] = Sndh.even(at) + words;
            at = tunes[i] + set.tuneBytes(i);
            copied[i] = k >= moved;
            if (k < moved) {
                reached = at;
            }
        }
        // The shared sources come after every bound tune, since an index
        // entry is unsigned, those of the subtunes in the reach first.
        boolean[] near = new boolean[shared.size()];
        for (int i : order.subList(0, moved)) {
            for (int source : set.sources().of(i)) {
                near[source] = true;
            }
        }
        int[] tables = new int[shared.size()];
        for (boolean first : new boolean[] {true, false}) {
            for (int source = 0; source < tables.length; source++) {
                if (near[source] == first) {
                    tables[source] = Tune.align(at);
                    at = tables[source] + Tune.align(shared.get(source).remaining());
                    if (first) {
                        reached = at;
                    }
                }
            }
        }
        return new Arrangement(front, pages, area, room, table, tunes, tables, copied, reached,
                at);
    }

    /** The subtunes of the set from the first. */
    private static List<Integer> inOrder(Bound.Set set) {
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < set.tunes().size(); i++) {
            order.add(i);
        }
        return order;
    }

    /** The bytes a subtune needs of the room: its bound tune and each shared
     *  source it reads, each on a long. */
    private static int near(Bound.Set set, int i) {
        int bytes = Tune.align(set.tuneBytes(i));
        for (int source : set.sources().of(i)) {
            bytes += Tune.align(set.sources().tables().get(source).remaining());
        }
        return bytes;
    }

    /** The arrangement of a set past the reach with the smallest room: the
     *  subtunes of the most bytes stay in the reach, as many as fit beside a
     *  room for the largest of the rest. Null for a set of one, and where
     *  the ticks reach no such room. */
    static @Nullable Arrangement roomed(byte[] core, Bound.Set set, int front) {
        List<Integer> order = inOrder(set);
        if (order.size() < 2) {
            return null;
        }
        order.sort((a, b) -> near(set, b) - near(set, a));
        for (int moved = order.size() - 1; moved >= 0; moved--) {
            Arrangement at = arranged(core, set, front, order, moved,
                    near(set, order.get(moved)));
            if (at.after(core) <= Sndh.PCREL_REACH) {
                return at;
            }
        }
        return null;
    }
}
