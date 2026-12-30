package org.ymxr;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.ymxs.Tunes;
import org.ymxs.YMXS.Cut;
import org.ymxs.YMXS.Multi;
import org.ymxs.YMXS.Operation;
import org.ymxs.YMXS.Prescaler;
import org.ymxs.YMXS.Register;
import org.ymxs.YMXS.SetRegister;
import org.ymxs.YMXS.Table;
import org.ymxs.YMXS.Target;
import org.ymxs.YMXS.Timer;
import org.ymxs.YMXS.Voice;

/**
 * A tune of version 12 of the structure, which is converted to version 13 in
 * the way that YMXS reads a file of version 12 (json.md 2.4):
 *
 * <ul>
 * <li>The sources are in the order of their first start, and equal sources
 *     become one.
 * <li>The transformations are in the order of their first use: by row, then
 *     by timer from A to D, then by part from 0. Equal ones become one.
 * <li>A start sets its target, its rate, its cut and the mapping of every
 *     register of its target.
 * <li>A remap sets part i for register i of each target that a start on its
 *     timer uses.
 * <li>A retune and a recut become changes.
 * <li>A row sets the sync length of a voice if it differs from the row
 *     before, or in the repeat row also if it differs from the last row.
 * </ul>
 *
 * <p>Tests that were written for version 12 make their tunes with this class,
 * so they check what YMXR writes for a file of that version. The records and
 * the methods are those of YMXS 0.12.0, with the targets of version 13.
 */
final class Version12 {

    private Version12() {
    }

    record Tune(String title, String composer, String writer, int rate, Table<Row> table) {
    }

    record Row(Map<Register, Integer> registers, Map<Timer, Effect> effects, Set<Voice> syncs,
               Map<Voice, Integer> syncSteps) {
    }

    sealed interface Effect permits Start, Retune, Stop, Remap, Recut {
    }

    record Start(Connection connection, Timing timing, boolean deferred, Mapping mapping,
                 Cut cut) implements Effect {
    }

    sealed interface Connection permits OneConnection, TwoConnection, ThreeConnection,
            CopyFromFrame {
    }

    record OneConnection(Target target, Single source) implements Connection {
    }

    record TwoConnection(Target target, Pair source) implements Connection {
    }

    record ThreeConnection(Target target, Triple source) implements Connection {
    }

    record CopyFromFrame(Target target) implements Connection {
    }

    record Timing(Prescaler prescaler, int count, boolean timerReset, boolean placeReset) {
    }

    record Retune(Timing timing) implements Effect {
    }

    record Stop() implements Effect {
    }

    record Remap(Mapping mapping) implements Effect {
    }

    record Recut(Cut cut) implements Effect {
    }

    sealed interface Source permits Single, Pair, Triple {
    }

    record Single(String name, Table<Integer> table) implements Source {
    }

    record Pair(String name, Table<Two> table) implements Source {
    }

    record Triple(String name, Table<Three> table) implements Source {
    }

    record Two(int first, int second) {
    }

    record Three(int first, int second, int third) {
    }

    record Mapping(List<Part> parts) {
    }

    sealed interface Part permits Identity, Transformation {
    }

    record Identity() implements Part {
    }

    record Transformation(String name, List<Integer> entries) implements Part {
    }

    static final Stop STOP = new Stop();

    static final Identity IDENTITY = new Identity();

    static final Mapping NO_PARTS = new Mapping(List.of());

    static final Row EMPTY = new Row(Map.of(), Map.of(), Set.of(), Map.of());

    static <T> Table<T> repeating(List<T> rows, int repeat) {
        return Tunes.repeating(rows, repeat);
    }

    static <T> Table<T> once(List<T> rows) {
        return Tunes.once(rows);
    }

    static Single repeating(String name, List<Integer> values, int repeat) {
        return new Single(name, Tunes.repeating(values, repeat));
    }

    static Single once(String name, List<Integer> values) {
        return new Single(name, Tunes.once(values));
    }

    static Target setting(Register register) {
        return new SetRegister(register);
    }

    static Target target(int number) {
        return Tunes.target(number);
    }

    static Mapping mapping(Part... parts) {
        return new Mapping(List.of(parts));
    }

    /** The mapping of a start or a remap, or null for another effect. */
    static @Nullable Mapping mapping(Effect effect) {
        return switch (effect) {
            case Start start -> start.mapping();
            case Remap remap -> remap.mapping();
            case Retune ignored -> null;
            case Stop ignored -> null;
            case Recut ignored -> null;
        };
    }

    static List<Row> rows(Tune tune) {
        return tune.table().rows();
    }

    /** The effects of a row, in the order of the timers. */
    static Map<Timer, Effect> effects(Row row) {
        Map<Timer, Effect> out = new LinkedHashMap<>();
        for (Timer timer : Timer.values()) {
            Effect effect = row.effects().get(timer);
            if (effect != null) {
                out.put(timer, effect);
            }
        }
        return out;
    }

    static Target target(Connection connection) {
        return switch (connection) {
            case OneConnection one -> one.target();
            case TwoConnection two -> two.target();
            case ThreeConnection three -> three.target();
            case CopyFromFrame copy -> copy.target();
        };
    }

    static @Nullable Source source(Connection connection) {
        return switch (connection) {
            case OneConnection one -> one.source();
            case TwoConnection two -> two.source();
            case ThreeConnection three -> three.source();
            case CopyFromFrame ignored -> null;
        };
    }

    static int size(Source source) {
        return switch (source) {
            case Single single -> Tunes.size(single.table());
            case Pair pair -> Tunes.size(pair.table());
            case Triple triple -> Tunes.size(triple.table());
        };
    }

    static int size(Connection connection) {
        Source source = source(connection);
        return source == null ? 1 : size(source);
    }

    static Cut whole(Connection connection) {
        return new Cut(0, size(connection) - 1);
    }

    static Cut whole(Source source) {
        return new Cut(0, size(source) - 1);
    }

    static List<Integer> values(Source source) {
        if (source instanceof Single single) {
            return single.table().rows();
        }
        throw new IllegalArgumentException("a source of more than one value a row");
    }

    static String name(Source source) {
        return switch (source) {
            case Single single -> single.name();
            case Pair pair -> pair.name();
            case Triple triple -> triple.name();
        };
    }

    private static Connection connection(Target target, Source source) {
        int columns = Tunes.columns(target);
        return switch (source) {
            case Single single when columns == 1 -> new OneConnection(target, single);
            case Pair pair when columns == 2 -> new TwoConnection(target, pair);
            case Triple triple when columns == 3 -> new ThreeConnection(target, triple);
            default -> throw new IllegalArgumentException("a source on " + Tunes.name(target)
                    + " of another width");
        };
    }

    static Start starting(Target target, Source source, Prescaler prescaler, int count,
                          boolean timerReset, boolean placeReset, boolean deferred,
                          Mapping mapping, Cut cut) {
        return new Start(connection(target, source),
                new Timing(prescaler, count, timerReset, placeReset), deferred, mapping, cut);
    }

    static Start copying(Target target, Prescaler prescaler, int count, boolean timerReset,
                         boolean placeReset, boolean deferred, Mapping mapping, Cut cut) {
        return new Start(new CopyFromFrame(target),
                new Timing(prescaler, count, timerReset, placeReset), deferred, mapping, cut);
    }

    static Start start(Connection connection, Timing timing, boolean deferred,
                       Mapping mapping) {
        return new Start(connection, timing, deferred, mapping, whole(connection));
    }

    static Start struck(Target target, Single source, Prescaler prescaler, int count) {
        return start(new OneConnection(target, source),
                new Timing(prescaler, count, true, true), false, NO_PARTS);
    }

    /** The sources that the rows start, in the order of their first start,
     *  without duplicates. */
    static List<Source> sources(Tune tune) {
        List<Source> out = new ArrayList<>();
        for (Row row : rows(tune)) {
            for (Effect effect : effects(row).values()) {
                if (effect instanceof Start start) {
                    Source source = source(start.connection());
                    if (source != null && !out.contains(source)) {
                        out.add(source);
                    }
                }
            }
        }
        return out;
    }

    /** The transformations that the rows use, in the order of their first
     *  use, without duplicates. */
    static List<Transformation> transformations(Tune tune) {
        List<Transformation> out = new ArrayList<>();
        for (Row row : rows(tune)) {
            for (Effect effect : effects(row).values()) {
                Mapping mapping = effect instanceof Start start ? start.mapping()
                        : effect instanceof Remap remap ? remap.mapping() : NO_PARTS;
                for (Part part : mapping.parts()) {
                    if (part instanceof Transformation transformation
                            && !out.contains(transformation)) {
                        out.add(transformation);
                    }
                }
            }
        }
        return out;
    }

    /** The number of {@code part} in {@code list}, where 0 is the identity. */
    static int number(List<Transformation> list, Part part) {
        return part instanceof Transformation transformation ? list.indexOf(transformation) + 1
                : Tunes.IDENTITY;
    }

    /** These tunes as version 13, in a multi. */
    static Multi multi(Tune... tunes) {
        List<org.ymxs.YMXS.Tune> out = new ArrayList<>();
        for (Tune tune : tunes) {
            out.add(read(tune));
        }
        return new Multi(out);
    }

    /** {@code tune} as version 13. */
    static org.ymxs.YMXS.Tune read(Tune tune) {
        List<Source> sources = sources(tune);
        List<Transformation> used = transformations(tune);
        Map<Timer, Set<Target>> targets = new EnumMap<>(Timer.class);
        for (Row row : rows(tune)) {
            for (Map.Entry<Timer, Effect> one : effects(row).entrySet()) {
                if (one.getValue() instanceof Start start) {
                    targets.computeIfAbsent(one.getKey(), timer -> new LinkedHashSet<>())
                            .add(target(start.connection()));
                }
            }
        }
        List<org.ymxs.YMXS.Row> rows = new ArrayList<>();
        List<Row> all = rows(tune);
        for (int at = 0; at < all.size(); at++) {
            Row row = all.get(at);
            Map<Timer, Operation> operations = new EnumMap<>(Timer.class);
            for (Map.Entry<Timer, Effect> one : effects(row).entrySet()) {
                Operation operation = switch (one.getValue()) {
                    case Start start -> {
                        Map<Register, Integer> mapping = new EnumMap<>(Register.class);
                        put(mapping, target(start.connection()), start.mapping(), used);
                        Source source = source(start.connection());
                        Timing timing = start.timing();
                        yield Tunes.starting(source == null ? Tunes.FRAME
                                        : sources.indexOf(source) + 1,
                                target(start.connection()), timing.prescaler(), timing.count(),
                                timing.timerReset(), timing.placeReset(), start.deferred(),
                                mapping, start.cut());
                    }
                    case Remap remap -> {
                        Map<Register, Integer> mapping = new EnumMap<>(Register.class);
                        for (Target target : targets.getOrDefault(one.getKey(), Set.of())) {
                            put(mapping, target, remap.mapping(), used);
                        }
                        yield mapping.isEmpty() ? null : Tunes.remap(mapping);
                    }
                    case Retune retune -> Tunes.retune(retune.timing().prescaler(),
                            retune.timing().count(), retune.timing().timerReset(),
                            retune.timing().placeReset());
                    case Recut recut -> Tunes.recut(recut.cut());
                    case Stop ignored -> Tunes.STOP;
                };
                if (operation != null) {
                    operations.put(one.getKey(), operation);
                }
            }
            rows.add(new org.ymxs.YMXS.Row(row.registers(), operations, row.syncs(),
                    lengths(all, at, tune.table().repeat()), Set.of(), Set.of()));
        }
        List<org.ymxs.YMXS.Source> listed = new ArrayList<>();
        for (Source source : sources) {
            listed.add(new org.ymxs.YMXS.Source(name(source), rows(source)));
        }
        List<org.ymxs.YMXS.Transformation> transformations = new ArrayList<>();
        for (Transformation one : used) {
            transformations.add(new org.ymxs.YMXS.Transformation(one.name(), one.entries()));
        }
        return new org.ymxs.YMXS.Tune(new org.ymxs.YMXS.Metadata(tune.title(),
                tune.composer(), tune.writer()), tune.rate(), listed, transformations,
                new Table<>(rows, tune.table().repeat()));
    }

    /** The rows of a source, each as a list of its values. */
    static Table<List<Integer>> rows(Source source) {
        return switch (source) {
            case Single single -> new Table<>(single.table().rows().stream()
                    .map(List::of).toList(), single.table().repeat());
            case Pair pair -> new Table<>(pair.table().rows().stream()
                    .map(row -> List.of(row.first(), row.second())).toList(),
                    pair.table().repeat());
            case Triple triple -> new Table<>(triple.table().rows().stream()
                    .map(row -> List.of(row.first(), row.second(), row.third())).toList(),
                    triple.table().repeat());
        };
    }

    /** Sets part i of {@code mapping} for register i of {@code target}, with
     *  its number in {@code used}. If the mapping does not have any parts, it
     *  sets the identity for every register. */
    private static void put(Map<Register, Integer> out, Target target, Mapping mapping,
                            List<Transformation> used) {
        List<Register> registers = Tunes.registers(target);
        for (int at = 0; at < registers.size(); at++) {
            out.put(registers.get(at), mapping.parts().isEmpty() ? Tunes.IDENTITY
                    : number(used, mapping.parts().get(at)));
        }
    }

    /** The sync lengths that row {@code at} must set: for each voice whose
     *  length differs from the row before it, where the length before row 0
     *  is 1, and in the repeat row also if it differs from the last row. */
    private static Map<Voice, Integer> lengths(List<Row> rows, int at, OptionalInt repeat) {
        Map<Voice, Integer> out = new EnumMap<>(Voice.class);
        for (Voice voice : Voice.values()) {
            int length = length(rows.get(at), voice);
            int before = at == 0 ? Tunes.FIRST_STEPS : length(rows.get(at - 1), voice);
            boolean loops = repeat.isPresent() && repeat.getAsInt() == at
                    && length != length(rows.get(rows.size() - 1), voice);
            if (length != before || loops) {
                out.put(voice, length);
            }
        }
        return out;
    }

    private static int length(Row row, Voice voice) {
        Integer length = row.syncSteps().get(voice);
        return length == null ? Tunes.FIRST_STEPS : length;
    }
}
