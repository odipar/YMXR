package org.ymxr;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.dtx.Packager;
import org.jspecify.annotations.Nullable;

/**
 * The front of an SNDH file: code before the core, for a set of tunes that
 * the core alone cannot play (doc/BINARIES.md 3.5). The code is
 * {@code 68k/YMXR_set.S}.
 *
 * <p>A front has the same entries and the same descriptor as a core, with
 * offsets from the front. A program that can read a core can therefore read a
 * core with a front. There are two reasons for a front:
 *
 * <ul>
 * <li>The tunes use the same DTX reader with different periods. The file then
 *     has this reader once, and init writes the period of the subtune into
 *     it.
 * <li>The set is too large for the ticks, which can only read a limited
 *     distance after their code. The file then has a room within that
 *     distance, into which init copies the subtune.
 * </ul>
 */
final class Front {

    /** Bit 8 of the flags in the descriptor, which is set for a front. */
    static final int FLAG = 256;

    /** Offsets in the front: its size, a word, which is where the core
     *  begins; the offset of the room, a long, which is 0 if init does not
     *  copy a subtune; and the subtune table for the core. */
    static final int CORE_AT = 42;
    static final int ROOM_AT = 44;
    static final int TABLE_AT = 48;

    /** The number of bytes that come before each bound tune in a file with a
     *  front: the period of its reader, and the number of longs that init
     *  copies into the room. */
    static final int WORDS = 4;

    private Front() {
    }

    /** Where the core begins, if the descriptor at {@code at} is that of a
     *  core or of its front. */
    static int core(byte[] file, int at) {
        return fronts(file, at) ? at + Tune.getWord(file, at + CORE_AT) : at;
    }

    private static boolean fronts(byte[] file, int at) {
        return (Tune.getWord(file, at + Sndh.CORE_FLAGS_AT) & FLAG) != 0;
    }

    /** Where the room of the front at {@code at} begins, or 0 if the file
     *  does not have one. The room ends at the subtune table. */
    static int room(byte[] file, int at) {
        int room = fronts(file, at) ? Tune.getLong(file, at + ROOM_AT) : 0;
        return room == 0 ? 0 : at + room;
    }

    /** Whether init copies this subtune, counted from 0, into the room of the
     *  front at {@code at}. */
    static boolean copied(byte[] file, int at, int subtune) {
        if (room(file, at) == 0) {
            return false;
        }
        int table = at + Tune.getLong(file, at + Sndh.CORE_TABLE_AT);
        int tune = at + Tune.getLong(file, table + 2 + 4 * subtune);
        return Tune.getWord(file, tune - 2) != 0;
    }

    /** The core with a front before it. The descriptor of the front is that
     *  of the core, with bit 8 set and with the offsets of the state byte and
     *  of the handlers counted from the front. */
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

    /** The set with one image for each combination of variant, unit and
     *  width: a reader, and then all tables for it. The reader is the longest
     *  one of these tables, since a reader for a table with copies can also
     *  read a table without them (DTX, abi.md 1). The tables can have
     *  different periods, because the front writes the period. In the images
     *  of {@link Bound#of} they cannot. */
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
     * Where each part of an SNDH file is, up to the images. The offsets count
     * from the first byte of the core, or of the front if there is one.
     * @param front the size of the front, 0 for a core alone
     * @param tunes where the bound tune of each subtune is
     * @param tables where each table of the shared sources is
     * @param copied whether init copies each subtune into the room
     * @param reached the end of the bytes that a tick reads
     * @param end the end of the bound tunes and the shared sources
     */
    record Arrangement(int front, int pages, int area, int room, int table, int[] tunes,
            int[] tables, boolean[] copied, int reached, int end) {

        /** How far a tick reads: the end of the bytes that it reads, counted
         *  from the handlers of the core (field 26). */
        int after(byte[] core) {
            return reached - front - Tune.getWord(core, Sndh.CORE_HANDLERS_AT);
        }
    }

    /** The arrangement if init does not copy a subtune: the subtunes stay in
     *  the order of the file, after the core or after the core and a front of
     *  {@code front} bytes. */
    static Arrangement arranged(byte[] core, Bound.Set set, int front) {
        return arranged(core, set, front, inOrder(set), set.tunes().size(), 0);
    }

    /** The arrangement of a set after the core, or after the core and a front
     *  of {@code front} bytes. The first {@code moved} subtunes of
     *  {@code order} are played where they are. The others are copied into a
     *  room of {@code bytes} bytes before they are played. */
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
        // The shared sources come after all bound tunes, since the entries of
        // an index are unsigned. Those for the subtunes that are played where
        // they are come first, so that the ticks can reach them.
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

    /** The numbers of the subtunes in the order of the set. */
    private static List<Integer> inOrder(Bound.Set set) {
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < set.tunes().size(); i++) {
            order.add(i);
        }
        return order;
    }

    /** The number of bytes that a subtune needs in the room: its bound tune
     *  and each shared source that it uses, each at a multiple of four. */
    private static int near(Bound.Set set, int i) {
        int bytes = Tune.align(set.tuneBytes(i));
        for (int source : set.sources().of(i)) {
            bytes += Tune.align(set.sources().tables().get(source).remaining());
        }
        return bytes;
    }

    /** The arrangement with the smallest room for a set that is too large for
     *  the ticks. The largest subtunes are played where they are, as many as
     *  fit beside a room for the largest of the others. The result is null
     *  for a set of one tune, or if the ticks cannot reach the end of even
     *  the smallest arrangement. */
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
