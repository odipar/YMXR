package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.IntFunction;
import java.util.function.IntUnaryOperator;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.ymxs.Tunes;
import org.ymxs.YMXS.Change;
import org.ymxs.YMXS.Metadata;
import org.ymxs.YMXS.Operation;
import org.ymxs.YMXS.Prescaler;
import org.ymxs.YMXS.Register;
import org.ymxs.YMXS.Row;
import org.ymxs.YMXS.Source;
import org.ymxs.YMXS.Start;
import org.ymxs.YMXS.Timer;
import org.ymxs.YMXS.Transformation;
import org.ymxs.YMXS.Tune;
import org.ymxs.tool.Tool;

/** Tests the one source of a sample that plays at several volumes. */
final class ShareTest {

    private static final Source SAMPLE = sample("sample", volume -> volume);
    private static final Source LOWER = sample("lower", volume -> Math.max(0, volume - 2));

    /** The limit for the bytes that the rule can be above the real cost, and
     *  the one with both {@code -buffered} and {@code -carried}. */
    private static final int ABOVE = 5 << 10;
    private static final int ABOVE_BOTH = 7 << 10;

    static final List<Timer> ONE = List.of(Timer.A);
    static final List<Timer> THREE = List.of(Timer.A, Timer.B, Timer.D);
    private static final List<Register> VOLUMES =
            List.of(Register.R8, Register.R9, Register.R10);

    /** A sample with every volume from 0 to 15, through a map. */
    private static Source sample(String name, IntUnaryOperator map) {
        return sample(name, Share.LEAST, map);
    }

    private static Source sample(String name, int rows, IntUnaryOperator map) {
        return Tunes.once(name, IntStream.range(0, rows)
                .map(row -> map.applyAsInt(row * 7 % 16)).boxed().toList());
    }

    /** A tune of 64 rows. Each of the timers plays a sample of this length on
     *  another voice, at two volumes in turn, which are two sources. */
    static Tune drums(int length, List<Timer> timers) {
        List<Row> rows = new ArrayList<>();
        for (int f = 0; f < 64; f++) {
            int voice = f % 8;
            rows.add(new Row(Map.of(), voice >= timers.size() ? Map.of()
                    : Map.of(timers.get(voice), start(1 + f / 8 % 2, VOLUMES.get(voice), 0)),
                    Set.of(), Map.of(), Set.of(), Set.of()));
        }
        return new Tune(new Metadata("", "", "ShareTest"), 50, List.of(
                sample("sample", length, volume -> volume),
                sample("lower", length, volume -> Math.max(0, volume - 2))), List.of(),
                Tunes.repeating(rows, 0));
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
        return new Tune(new Metadata("", "", "ShareTest"), 50, sources, transformations,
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

    private static boolean saves(int lookups, Tune... tunes) {
        return Share.saves(List.of(tunes), Arrays.stream(tunes).map(Share::of).toList(), lookups);
    }

    /** The lowest even length of a sample at which the tunes share. */
    private static int least(int lookups, IntFunction<Tune[]> tunes) {
        int low = Share.LEAST - 2;
        int high = 1 << 16;
        while (high - low > 2) {
            int length = (low + high) / 4 * 2;
            if (saves(lookups, tunes.apply(length))) {
                high = length;
            } else {
                low = length;
            }
        }
        return high;
    }

    /** The source that is left out has its rows and 20 bytes more. This is
     *  compared with 6 KB for the lookups, 40 bytes for the transformation,
     *  and for each timer a page of 256 bytes and a column of 1 KB and one
     *  byte for 32 rows. The Go tree has the same test. */
    @Test
    void theRuleCountsWhatTheTransformationsNeed() {
        assertEquals(6144 + 40 + 256 + 1024 + 2 - 20,
                least(Share.LOOKUPS, length -> new Tune[] {drums(length, ONE)}));
        assertEquals(6144 + 40 + 3 * (256 + 1024 + 2) - 20,
                least(Share.LOOKUPS, length -> new Tune[] {drums(length, THREE)}));
    }

    /** The table of tools.md 7.8 must have the numbers of the rule. */
    @Test
    void theDocumentHasTheNumbersOfTheRule() throws Exception {
        String doc = Files.readString(Path.of("doc/tools.md"));
        for (String row : List.of(
                "| Saved: a source that every tune leaves out | " + Share.HEADER
                        + ", and 1 for each row |",
                "| A transformation that a tune adds | " + Share.TRANSFORMATION + " |",
                "| A timer with its first mapping, in the tune file | 1 for each "
                        + Share.ROWS_A_BYTE + " rows of the tune |",
                String.format(Locale.ROOT,
                        "| A timer with its first mapping, in the workspace | %,d |",
                        Share.COLUMN),
                "| A transformation that a timer adds, in the workspace | " + Sndh.PAGE_BYTES
                        + " |",
                String.format(Locale.ROOT,
                        "| The lookups in the player, if these samples bring the first"
                        + " transformation of the call | %,d |", Share.LOOKUPS),
                String.format(Locale.ROOT, "| The same with `-buffered` or `-fill` | %,d more |",
                        Share.BUFFERED),
                String.format(Locale.ROOT,
                        "| The same with `-carried` | %,d more |", Share.CARRIED),
                String.format(Locale.ROOT, "| The same with `-carried` and one of"
                        + " `-buffered` and `-fill` | %,d more than both |", Share.BOTH))) {
            assertEquals(2, doc.split(Pattern.quote(row), -1).length, row);
        }
        assertTrue(doc.replaceAll("\\s+", " ").contains("The sum is above the real cost, by"
                + " less than " + (ABOVE >> 10) + " KB in the tunes of `ShareTest`, or "
                + (ABOVE_BOTH >> 10) + " KB with `-buffered -carried`."),
                "the difference to a real file");
    }

    /** A set has one player and one workspace, and the table of a source
     *  once. */
    @Test
    void theRuleIsForAllTunesOfASet() {
        assertEquals(6144 + 256 + 1024 + 2 * (40 + 2) - 20, least(Share.LOOKUPS,
                length -> new Tune[] {drums(length, ONE), drums(length, ONE)}));
        Tune tune = drums(20_000, ONE);
        assertTrue(saves(Share.LOOKUPS, tune));
        List<Transformation> one = List.of(new Transformation("one",
                IntStream.range(0, 16).map(key -> 15 - key).boxed().toList()));
        Tune keeps = tune(tune.sources(), one, start(1, Register.R8, 0),
                start(2, Register.R8, 1));
        assertFalse(saves(Share.LOOKUPS, tune, keeps), "another tune needs both sources");
    }

    @Test
    void aTuneWithTransformationsHasTheLookups() {
        List<Source> sources = List.of(SAMPLE, LOWER,
                Tunes.repeating("square", List.of(15, 0), 0));
        List<Transformation> one = List.of(new Transformation("one",
                IntStream.range(0, 16).map(key -> 15 - key).boxed().toList()));
        assertFalse(saves(Share.LOOKUPS, tune(sources, one, start(1, Register.R8, 0),
                start(2, Register.R8, 0), start(3, Register.R8, 0))));
        assertTrue(saves(Share.LOOKUPS, tune(sources, one, start(1, Register.R8, 0),
                start(2, Register.R8, 0), start(3, Register.R8, 1))));
    }

    @Test
    void anEqualSampleSavesInEveryTune() {
        assertTrue(saves(Share.LOOKUPS, tune(List.of(SAMPLE, sample("again", volume -> volume)),
                List.of(), start(1, Register.R8, 0), start(2, Register.R8, 0))));
    }

    /** The SNDH file for a tune, and the line on the samples in the report. */
    private record Written(byte[] sndh, String line) {
    }

    /** Converts a tune with {@code ymxs-to-sndh} and these flags. */
    private static Written written(Tune tune, String... flags) {
        List<String> all = new ArrayList<>(List.of(flags));
        Tool tool = Tool.of("ymxs-to-sndh", all, Ymxs.PACKING);
        ByteArrayOutputStream said = new ByteArrayOutputStream();
        byte[] sndh = YmxsToSndh.sndh(tool, Tunes.multi(tune), all,
                new Report(true, new PrintStream(said, true, StandardCharsets.UTF_8)), false);
        return new Written(sndh, said.toString(StandardCharsets.UTF_8).lines()
                .filter(line -> line.startsWith("the samples:"))
                .collect(Collectors.joining("\n")));
    }

    @Test
    void theToolsShareWhereItSavesBytes() {
        int least = least(Share.LOOKUPS, length -> new Tune[] {drums(length, ONE)});
        Tune small = drums(least - 2, ONE);
        Tune large = drums(least, ONE);
        assertArrayEquals(written(small, "-separate").sndh(), written(small).sndh());
        assertEquals("the samples: 1 kept, because using another one at its volume needs more"
                + " bytes", written(small).line());
        assertArrayEquals(written(large, "-share").sndh(), written(large).sndh());
        assertEquals("the samples: 1 replaced by another one at its volume",
                written(large).line());
    }

    @Test
    void theLastOfTheTwoFlagsCounts() {
        Tune small = drums(Share.LEAST, ONE);
        Tune large = drums(20_000, ONE);
        assertEquals("the samples: 1 replaced by another one at its volume",
                written(small, "-separate", "-share").line());
        assertEquals("", written(large, "-share", "-separate").line());
        assertEquals(2, Schema.started(Tunes.rows(large)).size());
        assertTrue(written(large, "-separate").sndh().length
                > written(large).sndh().length + 10_000);
    }

    /** Most tunes have no such sample, and a report without a line on it. */
    @Test
    void aTuneWithoutSuchASampleHasTheLineOnlyWithTheFlag() {
        Tune tune = tune(List.of(SAMPLE), List.of(), start(1, Register.R8, 0),
                start(1, Register.R9, 0));
        assertEquals("", written(tune).line());
        assertEquals("the samples: 0 replaced by another one at its volume",
                written(tune, "-share").line());
        assertArrayEquals(written(tune, "-separate").sndh(), written(tune, "-share").sndh());
    }

    /**
     * The bytes that {@link Share#saves} calculates, against the files of the
     * tool. At the lowest length at which the samples share, the SNDH file
     * is not larger than with separate sources, and less than ABOVE or
     * ABOVE_BOTH smaller, so that the calculation stays close to the player.
     */
    @Test
    void aFileWithSharedSamplesIsNotLarger() {
        for (String player : List.of("", "-lean", "-raster", "-buffered", "-carried",
                "-buffered -carried")) {
            int lookups = Share.LOOKUPS + (player.contains("-buffered") ? Share.BUFFERED : 0)
                    + (player.contains("-carried") ? Share.CARRIED : 0)
                    + (player.equals("-buffered -carried") ? Share.BOTH : 0);
            int above = player.equals("-buffered -carried") ? ABOVE_BOTH : ABOVE;
            for (List<Timer> timers : List.of(ONE, THREE)) {
                Tune tune = drums(least(lookups, length -> new Tune[] {drums(length, timers)}),
                        timers);
                for (String variant : List.of("-dtx3", "-dtx5", "-dtx6", "-dtx7")) {
                    String[] flags = (variant + " " + player).trim().split(" +");
                    String[] separate = Arrays.copyOf(flags, flags.length + 1);
                    separate[flags.length] = "-separate";
                    Written shared = written(tune, flags);
                    assertEquals("the samples: 1 replaced by another one at its volume",
                            shared.line());
                    int saved = written(tune, separate).sndh().length - shared.sndh().length;
                    assertTrue(saved >= 0 && saved < above, String.join(" ", flags) + " on "
                            + timers.size() + " timers saves " + saved + " bytes");
                }
            }
        }
    }
}
