package org.ymxr;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeSet;
import org.dtx.Dtx1;
import org.dtx.Dtx3;
import org.dtx.Packer;
import org.dtx.Table;

/**
 * Chooses the rings for the tables of a set (tools.md 4.7). The subtunes of a
 * set share one workspace, which is as large as the largest state block needs
 * (BINARIES.md 3.1). A tune with a smaller one can therefore use a larger
 * ring, up to that size, without making the workspace larger.
 *
 * <p>Each table is first packed without copies through all rings, as for a
 * single tune (tools.md 4.2). Then each size of state block that was found is
 * tried as the limit. Each tune uses the ring with the smallest table within
 * the limit, and the result is the size of all tables plus the limit. The set
 * uses the limit with the smallest result. With {@code -copies}, each tune is
 * then packed again with copies through its ring, and that is used if it is
 * smaller.
 */
final class SetRings {

    private SetRings() {
    }

    /**
     * The ring for each tune. The options of a tune have, for each ring, the
     * size of the table and of the state block for its reader.
     *
     * @throws IllegalArgumentException if a tune does not have options
     */
    static int[] choose(List<SortedMap<Integer, int[]>> options) {
        TreeSet<Integer> budgets = new TreeSet<>();
        for (int i = 0; i < options.size(); i++) {
            if (options.get(i).isEmpty()) {
                throw new IllegalArgumentException("tune " + (i + 1) + " has no ring to"
                        + " choose");
            }
            for (int[] one : options.get(i).values()) {
                budgets.add(one[1]);
            }
        }
        int[] best = new int[0];
        long least = Long.MAX_VALUE;
        for (int budget : budgets) {
            int[] rings = new int[options.size()];
            long tables = 0;
            boolean fits = true;
            for (int i = 0; i < options.size() && fits; i++) {
                int ring = -1;
                int bytes = Integer.MAX_VALUE;
                // from small to large, so of two equal tables the smaller
                // ring is used
                for (Map.Entry<Integer, int[]> one : options.get(i).entrySet()) {
                    if (one.getValue()[1] <= budget && one.getValue()[0] < bytes) {
                        ring = one.getKey();
                        bytes = one.getValue()[0];
                    }
                }
                fits = ring >= 0;
                rings[i] = ring;
                tables += bytes;
            }
            if (fits && tables + budget < least) {
                least = tables + budget;
                best = rings;
            }
        }
        return best;
    }

    /**
     * The tunes of a set, each packed through the ring that is chosen for the
     * set. The choice is among the tables without copies that each tune has
     * from the first packing. If there are several packers, the tune is
     * packed with all of them through that ring.
     *
     * @throws IllegalArgumentException if a tune was packed through one
     *     selected ring, and so does not have these tables
     */
    static List<Tune.Written> forSet(List<Tune.Written> tunes, List<Packer> packers,
                                     Report report) {
        List<SortedMap<Integer, int[]>> options = new ArrayList<>();
        for (Tune.Written tune : tunes) {
            SortedMap<Integer, int[]> one = new java.util.TreeMap<>();
            for (Map.Entry<Integer, Tune.Packed> packed : tune.plain().entrySet()) {
                one.put(packed.getKey(), new int[] {packed.getValue().table().length,
                    packed.getValue().state()});
            }
            options.add(one);
        }
        int[] rings = choose(options);
        int live = 0;
        if (packers.size() > 1) {
            for (int i = 0; i < tunes.size(); i++) {
                live += Tune.payload(plain(tunes.get(i), rings[i]).table()).live();
            }
        }
        Tune.Watched watched = new Tune.Watched(report, live * packers.size());
        List<Packer> every = new ArrayList<>();
        for (Packer packer : packers) {
            every.add(watched.around(packer));
        }
        List<Tune.Written> out = new ArrayList<>();
        for (int i = 0; i < tunes.size(); i++) {
            Tune.Written tune = tunes.get(i);
            byte[] table = plain(tune, rings[i]).table();
            if (packers.size() > 1) {
                table = Dtx3.write(Dtx3.read(table), every, tune.unit(), rings[i],
                        tune.multiple());
            }
            out.add(new Tune.Written(Tune.withTable(tune.file(), table), tune.repeat(), table,
                    tune.pairs(), tune.frames(), tune.unit(), tune.multiple(), tune.sources(),
                    tune.sourceRows(), tune.sourceBytes(), tune.plain()));
        }
        return out;
    }

    private static Tune.Packed plain(Tune.Written tune, int ring) {
        Tune.Packed packed = tune.plain().get(ring);
        if (packed == null) {
            throw new IllegalArgumentException("no table through a ring of " + ring);
        }
        return packed;
    }

    /**
     * Reads the tune files of a set and packs each table again. If
     * {@code ring} is {@link Tune#CHOOSE}, the rings are chosen for the set.
     * Otherwise each tune uses the nearest multiple of its period that the
     * player can reach. The unit and the period multiple stay those of the
     * file, but DTX7 packs a table of unit 4 at 2. A file that cannot be read
     * is an error, with {@code subtune N: } and the message of the reader
     * (writing.md 7).
     */
    static List<Tune.Written> ofFiles(List<byte[]> files, List<Packer> packers, int ring,
                                      Report report) {
        List<TuneFile> read = new ArrayList<>();
        int packs = 0;
        for (byte[] file : files) {
            TuneFile one;
            Tune.Payload payload;
            try {
                one = TuneFile.read(file);
                payload = Tune.payload(one.packed());
            } catch (IllegalArgumentException wrong) {
                throw new IllegalArgumentException("subtune " + (read.size() + 1) + ": "
                        + wrong.getMessage(), wrong);
            }
            read.add(one);
            int live = payload.live();
            packs += live * (ring == Tune.CHOOSE
                    ? Tune.rings(live, one.table().columns(), payload.unit(),
                            payload.multiple(), Tune.variant(packers)).size()
                    : packers.size());
        }
        Tune.Watched watched = new Tune.Watched(report, packs);
        Packer first = watched.around(packers.get(0));
        List<Packer> every = new ArrayList<>();
        for (Packer packer : packers) {
            every.add(watched.around(packer));
        }
        List<Tune.Written> tunes = new ArrayList<>();
        for (int i = 0; i < files.size(); i++) {
            TuneFile one = read.get(i);
            Table table = one.table();
            Tune.Payload payload = Tune.payload(one.packed());
            int unit = Tune.variant(packers).unitOf(payload.unit(), report);
            int multiple = payload.multiple();
            byte[][] column = new byte[table.columns()][];
            for (int c = 0; c < column.length; c++) {
                column[c] = table.column(c);
            }
            int sourceRows = 0;
            int sourceBytes = 0;
            for (Table source : one.sources()) {
                sourceRows += source.rows();
                sourceBytes += Dtx1.write(source).length;
            }
            int[] busy = RowCycles.busy(packers, one);
            int tableLive = Tune.live(column);
            SortedMap<Integer, Tune.Packed> plain = new java.util.TreeMap<>();
            byte[] packed;
            if (ring == Tune.CHOOSE) {
                plain = Tune.candidates(column, table.rows(), table.repeat(), busy, unit,
                        multiple, Tune.rings(tableLive, column.length, unit, multiple,
                                Tune.variant(packers)), first, report);
                // any of the tables will do here, since it is replaced below
                packed = plain.values().iterator().next().table();
            } else {
                Tune.Variant variant = Tune.variant(packers);
                int at = Tune.ringOf(ring, tableLive, column.length, unit, multiple, variant);
                if (at != ring) {
                    report.note(variant.ringNote(at));
                }
                packed = Tune.table(column, table.rows(), table.repeat(), busy, unit, multiple,
                        at, every);
            }
            tunes.add(new Tune.Written(Tune.withTable(files.get(i), packed), table.repeat(),
                    packed, Tune.variant(packers).pairs(), table.rows(), unit, multiple,
                    one.sources().size(), sourceRows, sourceBytes, plain));
        }
        return ring == Tune.CHOOSE ? forSet(tunes, packers, report) : tunes;
    }

    /** Writes the heading of the report for a set: the number of tunes, the
     *  size of their tables, and the largest state block (tools.md 4.7). */
    static void say(Report report, List<Tune.Written> set) {
        long tables = 0;
        int state = 0;
        for (Tune.Written tune : set) {
            tables += tune.table().length;
            state = Math.max(state, Tune.state(tune.table(), tune.pairs()));
        }
        report.say("the set: " + Report.count(set.size(), "tune", "tunes") + ", the tables "
                + Report.count(tables, "byte", "bytes") + ", the state block "
                + Report.count(state, "byte", "bytes"));
    }
}
