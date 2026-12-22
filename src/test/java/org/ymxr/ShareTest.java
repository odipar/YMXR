package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.IntUnaryOperator;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.ymxs.Tunes;
import org.ymxs.YMXS.Change;
import org.ymxs.YMXS.Operation;
import org.ymxs.YMXS.Prescaler;
import org.ymxs.YMXS.Register;
import org.ymxs.YMXS.Row;
import org.ymxs.YMXS.Source;
import org.ymxs.YMXS.Start;
import org.ymxs.YMXS.Timer;
import org.ymxs.YMXS.Transformation;
import org.ymxs.YMXS.Tune;

/** Tests the one source of a sample that plays at several volumes. */
final class ShareTest {

    private static final Source SAMPLE = sample("sample", volume -> volume);
    private static final Source LOWER = sample("lower", volume -> Math.max(0, volume - 2));

    /** A sample with every volume from 0 to 15, through a map. */
    private static Source sample(String name, IntUnaryOperator map) {
        return Tunes.once(name, IntStream.range(0, Share.LEAST)
                .map(row -> map.applyAsInt(row * 7 % 16)).boxed().toList());
    }

    /** A start of source {@code number} on Timer A, with the part of its
     *  register. */
    private static Start start(int number, Register register, int part) {
        return new Start(number, Optional.of(Tunes.setting(register)), false,
                new Change(Optional.of(Prescaler.BY_50), OptionalInt.of(100),
                        Map.of(register, part), Optional.empty(), true, true));
    }

    /** A start that leaves the target, the rate and the mapping to the
     *  timer. */
    private static Start leaves(int number) {
        return new Start(number, Optional.empty(), false,
                new Change(Optional.empty(), OptionalInt.empty(), Map.of(), Optional.empty(),
                        true, true));
    }

    private static Tune tune(List<Source> sources, List<Transformation> transformations,
                             Operation... rows) {
        List<Row> out = new ArrayList<>();
        for (Operation one : rows) {
            out.add(new Row(Map.of(), Map.of(Timer.A, one), Set.of(), Map.of(), Set.of(),
                    Set.of()));
        }
        return new Tune("", "", "ShareTest", 50, sources, transformations,
                Tunes.repeating(out, 1));
    }

    /** The values that each start writes, in the first pass and in the loop. */
    private static List<List<Integer>> writes(Tune tune) {
        List<Row> rows = Tunes.rows(tune);
        Schema.Passes passes = Schema.Passes.of(rows, tune.table().repeat().orElseThrow());
        List<List<Integer>> out = new ArrayList<>();
        for (int f = 0; f < rows.size(); f++) {
            if (!(rows.get(f).operations().get(Timer.A) instanceof Start start)) {
                continue;
            }
            for (Tunes.Kept kept : List.of(passes.first().get(f).get(Timer.A),
                    passes.loop().get(f).get(Timer.A))) {
                int part = kept.parts(kept.target().orElseThrow()).get(0);
                out.add(tune.sources().get(start.source() - 1).table().rows().stream()
                        .map(row -> part == Tunes.IDENTITY ? row.get(0)
                                : Tunes.written(tune.transformations().get(part - 1), row.get(0)))
                        .toList());
            }
        }
        return out;
    }

    /** The numbers of the sources that start, after a check of the writes and
     *  of the number of replaced samples. */
    private static List<Integer> shared(int replaced, Tune tune) {
        Share.Shared shared = Share.of(tune);
        assertEquals(replaced, shared.replaced());
        assertEquals(writes(tune), writes(shared.tune()));
        return Schema.started(Tunes.rows(shared.tune()));
    }

    /** A tune with a sample at two volumes, as two sources. */
    static Tune volumes() {
        return tune(List.of(LOWER, SAMPLE), List.of(), start(1, Register.R8, 0),
                start(2, Register.R9, 0), leaves(1), leaves(2));
    }

    @Test
    void aSampleAtTwoVolumesIsOneSource() {
        Tune tune = volumes();
        assertEquals(List.of(2), shared(1, tune), "the one with more volumes");
        List<Transformation> made = Share.of(tune).tune().transformations();
        assertEquals(1, made.size());
        assertEquals(IntStream.range(0, 32).map(key -> key < 16 ? Math.max(0, key - 2) : 0)
                .boxed().toList(), made.get(0).entries());
    }

    @Test
    void aTransformationOfTheTuneIsUsedIfItFits() {
        Transformation other = new Transformation("other", List.of(0, 1, 2));
        Transformation fits = new Transformation("fits", IntStream.range(0, 32)
                .map(key -> Math.max(0, key - 2)).boxed().toList());
        Tune tune = tune(List.of(SAMPLE, LOWER), List.of(other, fits),
                start(1, Register.R8, 0), start(2, Register.R8, 0));
        assertEquals(List.of(1), shared(1, tune));
        assertEquals(List.of(other, fits), Share.of(tune).tune().transformations());
    }

    @Test
    void anEqualSampleIsReplacedWithoutATransformation() {
        Tune tune = tune(List.of(SAMPLE, sample("again", volume -> volume)), List.of(),
                start(1, Register.R8, 0), start(2, Register.R8, 0));
        assertEquals(List.of(1), shared(1, tune));
        assertEquals(List.of(), Share.of(tune).tune().transformations());
    }

    @Test
    void aSourceThatIsNotTheSampleAtAVolumeStays() {
        List<Integer> rows = new ArrayList<>(LOWER.table().rows().stream()
                .map(row -> row.get(0)).toList());
        rows.set(5, 14);
        List<Integer> half = rows.subList(0, Share.LEAST - 1);
        for (List<Source> sources : List.of(
                List.of(SAMPLE, Tunes.once("one row differs", rows)),
                List.of(SAMPLE, Tunes.repeating("repeats", LOWER.table().rows().stream()
                        .map(row -> row.get(0)).toList(), 0)),
                List.of(Tunes.once("short", half), Tunes.once("short too", half)))) {
            assertEquals(List.of(1, 2), shared(0, tune(sources, List.of(),
                    start(1, Register.R8, 0), start(2, Register.R8, 0))));
        }
    }

    /** A part of the mapping belongs to the timer, so a start or a remap that
     *  sets another one would replace that of the sample. */
    @Test
    void aSampleWithAMappingOrAnotherTargetStays() {
        List<Source> sources = List.of(SAMPLE, LOWER);
        List<Transformation> one = List.of(new Transformation("one",
                IntStream.range(0, 16).map(key -> 15 - key).boxed().toList()));
        assertEquals(List.of(1, 2), shared(0, tune(sources, one, start(1, Register.R8, 0),
                start(2, Register.R8, 1))), "a start through a transformation");
        assertEquals(List.of(1, 2), shared(0, tune(sources, one, start(1, Register.R8, 0),
                start(2, Register.R8, 0), Tunes.remap(Map.of(Register.R8, 1)))), "a remap");
        assertEquals(List.of(1, 2), shared(0, tune(sources, one, start(1, Register.R8, 0),
                start(2, Register.R13, 0))), "a start on another register");
    }

    /** The start in row 1 has part 0 in the first pass, and in the loop part
     *  1, which row 3 sets. */
    @Test
    void aPartThatDiffersInTheLoopLeavesTheTuneAsItIs() {
        List<Transformation> one = List.of(new Transformation("one",
                IntStream.range(0, 16).boxed().toList()));
        Tune tune = tune(List.of(SAMPLE, LOWER, Tunes.repeating("square", List.of(15, 0), 0)),
                one, start(1, Register.R8, 0), leaves(3), start(2, Register.R8, 0),
                start(3, Register.R8, 1));
        assertSame(tune, Share.of(tune).tune());
    }
}
