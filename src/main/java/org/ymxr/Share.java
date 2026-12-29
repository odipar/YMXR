package org.ymxr;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;
import org.jspecify.annotations.Nullable;
import org.ymxs.Chip;
import org.ymxs.Tunes;
import org.ymxs.YMXS.Change;
import org.ymxs.YMXS.Operation;
import org.ymxs.YMXS.Register;
import org.ymxs.YMXS.Row;
import org.ymxs.YMXS.SetRegister;
import org.ymxs.YMXS.Source;
import org.ymxs.YMXS.Start;
import org.ymxs.YMXS.Table;
import org.ymxs.YMXS.Timer;
import org.ymxs.YMXS.Transformation;
import org.ymxs.YMXS.Tune;

/**
 * Makes one source of a sample that plays at several volumes.
 *
 * <p>A sample is a source that only starts on a volume register, without a
 * transformation. If a map of the volumes makes its rows from those of
 * another sample, its starts use that other one, through a transformation
 * with this map. The transformations of the tune are used first, and a new
 * one is added if none of them fits.
 *
 * <p>The sources are then smaller, but a player with transformations is
 * larger, and a tick through one needs more cycles. The tools therefore only
 * do this where it saves bytes ({@link #saves}), unless a flag makes the
 * choice ({@link When}).
 */
final class Share {

    /** When a sample uses the source of another one: where that saves bytes,
     *  always with {@code -share}, or never with {@code -separate}. */
    enum When {
        SMALLER, ALWAYS, NEVER
    }

    /** The lowest number of rows of a sample that is replaced. A
     *  transformation needs a page of 256 bytes in the workspace of the
     *  player for each timer that uses it (BINARIES.md 5.6). A sample of this
     *  length is as large as the pages for all four timers. */
    static final int LEAST = 1024;

    // The bytes that the transformations of shared samples need. They are
    // measured, and ShareTest compares them with the files of the tools.

    /** The lookups in the player that is linked for a tune. */
    static final int LOOKUPS = 6 << 10;

    /** The same in a buffered player, in addition. */
    static final int BUFFERED = 2 << 10;

    /** The same in a complete core ({@code -carried}), in addition. */
    static final int CARRIED = 18 << 10;

    /** The same in a complete buffered core, in addition to both. */
    static final int BOTH = 6 << 10;

    /** The first mapping of a timer: the ring and the decoder of its column,
     *  and the page for the identity. */
    static final int COLUMN = 1 << 10;

    /** The number of rows for which a packed mapping column has one byte. */
    static final int ROWS_A_BYTE = 32;

    /** A transformation in the file, with its place in the index. */
    static final int TRANSFORMATION = 40;

    /** The header of a source, with its place in the index. */
    static final int HEADER = 20;

    /** Marks a volume without a value, and two samples without a map. */
    private static final int OPEN = -1;

    /** A tune that writes the same values, and the number of samples that
     *  were replaced in it. */
    record Shared(Tune tune, int replaced) {
    }

    /** What the starts of a replaced sample use: the number of the other
     *  sample, and the part of the mapping. */
    private record Use(int source, int part) {
    }

    private Share() {
    }

    static Shared of(Tune tune) {
        if (tune.sources().stream().filter(one -> one.table().rows().size() >= LEAST)
                .count() < 2) {
            return new Shared(tune, 0);
        }
        List<Row> rows = Tunes.rows(tune);
        int repeat = tune.table().repeat().orElse(rows.size());
        Schema.Passes passes = Schema.Passes.of(rows, repeat);
        // The entries that each part of a mapping selects. Part 0 is the
        // identity.
        List<List<Integer>> parts = new ArrayList<>();
        parts.add(IntStream.rangeClosed(0, Chip.most(Register.R8)).boxed().toList());
        for (Transformation one : tune.transformations()) {
            parts.add(one.entries());
        }
        Map<Integer, Use> replaced = new HashMap<>();
        List<Integer> kept = new ArrayList<>();
        for (int n : samples(tune, rows, repeat, passes)) {
            for (int other : kept) {
                int part = part(parts, tune.sources().get(other - 1),
                        tune.sources().get(n - 1));
                if (part != OPEN) {
                    replaced.put(n, new Use(other, part));
                    break;
                }
            }
            if (!replaced.containsKey(n)) {
                kept.add(n);
            }
        }
        if (replaced.isEmpty()) {
            return new Shared(tune, 0);
        }
        List<Row> out = new ArrayList<>();
        for (int f = 0; f < rows.size(); f++) {
            Row row = rows.get(f);
            Map<Timer, Operation> operations = new EnumMap<>(Timer.class);
            for (Map.Entry<Timer, Operation> one : row.operations().entrySet()) {
                Operation operation = one.getValue();
                if (operation instanceof Start start) {
                    Use use = replaced.get(start.source());
                    Map<Register, Integer> mapping = mapping(start,
                            passes.after(f, one.getKey()), use);
                    if (mapping == null) {
                        return new Shared(tune, 0);
                    }
                    Change change = start.change();
                    operation = new Start(use == null ? start.source() : use.source(),
                            start.target(), start.deferred(),
                            new Change(change.prescaler(), change.count(), mapping,
                                    change.cut(), change.note(), change.detune(),
                                    change.levelPart(), change.shapePart(),
                                    change.timerReset(), change.placeReset()));
                }
                operations.put(one.getKey(), operation);
            }
            out.add(new Row(row.registers(), operations, row.syncs(), row.syncSteps(),
                    row.claims(), row.restores()));
        }
        List<Transformation> list = new ArrayList<>(tune.transformations());
        for (int n = list.size() + 1; n < parts.size(); n++) {
            list.add(new Transformation("volumes " + n, parts.get(n)));
        }
        return new Shared(new Tune(tune.title(), tune.composer(), tune.writer(), tune.rate(),
                tune.sources(), list, new Table<>(out, tune.table().repeat()), tune.author(),
                tune.comments(), tune.toneScale(), tune.buzzerScale(), tune.detunes()),
                replaced.size());
    }

    /**
     * Whether the tunes of a call need at most as many bytes with the shared
     * samples as without. This is an estimate from the tunes, before they are
     * packed, and it can be too low (tools.md 7.8). A set has the table of a
     * source once, and one player and one workspace for all its tunes.
     * {@code lookups} is the number of bytes by which a player with
     * transformations is larger. It counts if the shared samples bring the
     * first transformation of the call.
     */
    static boolean saves(List<Tune> tunes, List<Shared> shared, int lookups) {
        Set<Table<List<Integer>>> before = new HashSet<>();
        Set<Table<List<Integer>>> after = new HashSet<>();
        boolean transforms = false;
        boolean needs = false;
        int files = 0;
        int workspace = 0;
        for (int n = 0; n < tunes.size(); n++) {
            Tune tune = tunes.get(n);
            Tune made = shared.get(n).tune();
            Schema.started(Tunes.rows(tune)).forEach(one ->
                    before.add(tune.sources().get(one - 1).table()));
            Schema.started(Tunes.rows(made)).forEach(one ->
                    after.add(made.sources().get(one - 1).table()));
            Map<Timer, Set<Integer>> had = selected(tune);
            Map<Timer, Set<Integer>> has = selected(made);
            int pages = 0;
            int columns = 0;
            for (Map.Entry<Timer, Set<Integer>> one : has.entrySet()) {
                Set<Integer> added = new HashSet<>(one.getValue());
                added.removeAll(had.getOrDefault(one.getKey(), Set.of()));
                pages += added.size();
                columns += had.containsKey(one.getKey()) ? 0 : 1;
            }
            workspace = Math.max(workspace, Sndh.PAGE_BYTES * pages + COLUMN * columns);
            files += TRANSFORMATION * (count(has) - count(had))
                    + Tunes.rows(tune).size() / ROWS_A_BYTE * columns;
            transforms |= !had.isEmpty();
            needs |= !has.isEmpty();
        }
        return bytes(before) - bytes(after)
                >= files + workspace + (needs && !transforms ? lookups : 0);
    }

    /** The transformations that each timer of the tune selects. */
    private static Map<Timer, Set<Integer>> selected(Tune tune) {
        Map<Timer, Set<Integer>> out = new EnumMap<>(Timer.class);
        for (Row row : Tunes.rows(tune)) {
            for (Map.Entry<Timer, Operation> one : row.operations().entrySet()) {
                for (int part : Tunes.mapping(one.getValue()).values()) {
                    if (part != Tunes.IDENTITY) {
                        out.computeIfAbsent(one.getKey(), timer -> new HashSet<>()).add(part);
                    }
                }
            }
        }
        return out;
    }

    /** The number of different transformations of all timers. */
    private static int count(Map<Timer, Set<Integer>> selected) {
        Set<Integer> all = new HashSet<>();
        selected.values().forEach(all::addAll);
        return all.size();
    }

    /** The size of these tables in a tune file. A column has an even number
     *  of bytes. */
    private static int bytes(Set<Table<List<Integer>>> tables) {
        int out = 0;
        for (Table<List<Integer>> one : tables) {
            int rows = one.rows().size();
            out += HEADER + one.rows().get(0).size() * (rows + rows % 2);
        }
        return out;
    }

    /** The mapping of a start. A timer keeps its mapping for the next start.
     *  Every start therefore sets the part that it had, which is in
     *  {@code passes}, or that of its sample. A part can also differ between
     *  the first pass and the loop. The start then cannot set it, and the
     *  result is null. */
    private static @Nullable Map<Register, Integer> mapping(Start start,
            List<Tunes.Kept> passes, @Nullable Use use) {
        Map<Register, Integer> mapping = new EnumMap<>(Register.class);
        for (Tunes.Kept after : passes) {
            List<Register> registers = Tunes.registers(after.target().orElseThrow());
            Register last = registers.get(registers.size() - 1);
            int part = use == null ? after.part(last) : use.part();
            Integer before = mapping.put(last, part);
            if (before != null && before != part) {
                return null;
            }
        }
        start.change().mapping().forEach(mapping::putIfAbsent);
        return mapping;
    }

    /**
     * The numbers of the sources that can be replaced, or used for another
     * one. They have {@link #LEAST} rows or more, and only start on a volume
     * register with the identity. No remap comes while they can run, since it
     * would replace the transformation of the start.
     *
     * <p>The samples with the most different volumes come first, because a
     * sample can only replace one that has as many or fewer.
     */
    private static List<Integer> samples(Tune tune, List<Row> rows, int repeat,
                                         Schema.Passes passes) {
        Set<Integer> others = new HashSet<>();
        Map<Timer, Set<Integer>> running = new EnumMap<>(Timer.class);
        for (int from : new int[] {0, repeat}) {
            for (int f = from; f < rows.size(); f++) {
                for (Map.Entry<Timer, Operation> one
                        : Tunes.operations(rows.get(f)).entrySet()) {
                    Set<Integer> now = running.computeIfAbsent(one.getKey(),
                            timer -> new HashSet<>());
                    if (one.getValue() instanceof Start start) {
                        // The source before a deferred start runs on until the
                        // switch.
                        if (!start.deferred()) {
                            now.clear();
                        }
                        now.add(start.source());
                        for (Tunes.Kept after : passes.after(f, one.getKey())) {
                            if (!(after.target().orElseThrow() instanceof SetRegister set)
                                    || set.register().compareTo(Register.R8) < 0
                                    || set.register().compareTo(Register.R10) > 0
                                    || after.part(set.register()) != Tunes.IDENTITY) {
                                others.add(start.source());
                            }
                        }
                    } else if (one.getValue() instanceof Change change
                            && !change.mapping().isEmpty()) {
                        others.addAll(now);
                    }
                }
            }
        }
        Map<Integer, Integer> volumes = new HashMap<>();
        List<Integer> out = new ArrayList<>();
        for (int n : Schema.started(rows)) {
            List<List<Integer>> values = tune.sources().get(n - 1).table().rows();
            if (!others.contains(n) && values.size() >= LEAST) {
                volumes.put(n, new HashSet<>(values).size());
                out.add(n);
            }
        }
        out.sort(Comparator.comparing(volumes::get, Comparator.reverseOrder()));
        return out;
    }

    /** The first of the parts that makes the rows of {@code to} from those of
     *  {@code from}. If there is none, one is added. The result is OPEN if the
     *  rows of {@code to} are not a map of those of {@code from}, or if the
     *  tune would have too many transformations. */
    private static int part(List<List<Integer>> parts, Source from, Source to) {
        List<List<Integer>> keys = from.table().rows();
        List<List<Integer>> values = to.table().rows();
        if (!from.table().repeat().equals(to.table().repeat())
                || keys.size() != values.size()) {
            return OPEN;
        }
        List<Integer> entries = new ArrayList<>(
                Collections.nCopies(Chip.most(Register.R8) + 1, OPEN));
        for (int r = 0; r < keys.size(); r++) {
            int value = values.get(r).get(0);
            int before = entries.set(keys.get(r).get(0), value);
            if (before != OPEN && before != value) {
                return OPEN;
            }
        }
        for (int n = 0; n < parts.size(); n++) {
            List<Integer> part = parts.get(n);
            if (IntStream.range(0, entries.size()).allMatch(volume ->
                    entries.get(volume) == OPEN || volume < part.size()
                            && entries.get(volume).equals(part.get(volume)))) {
                return n;
            }
        }
        if (parts.size() > Columns.MOST_TRANSFORMATIONS) {
            return OPEN;
        }
        entries.replaceAll(entry -> Math.max(entry, 0));
        parts.add(entries);
        return parts.size() - 1;
    }
}
