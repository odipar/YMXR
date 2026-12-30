package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import java.util.zip.CRC32;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.ymxs.Chip;
import org.ymxs.Text;
import org.ymxs.Tunes;
import org.ymxs.YMXS.Change;
import org.ymxs.YMXS.Cut;
import org.ymxs.YMXS.Detune;
import org.ymxs.YMXS.Metadata;
import org.ymxs.YMXS.Operation;
import org.ymxs.YMXS.PitchTone;
import org.ymxs.YMXS.Prescaler;
import org.ymxs.YMXS.Register;
import org.ymxs.YMXS.Row;
import org.ymxs.YMXS.Scale;
import org.ymxs.YMXS.SetTone;
import org.ymxs.YMXS.Source;
import org.ymxs.YMXS.Start;
import org.ymxs.YMXS.Stop;
import org.ymxs.YMXS.Table;
import org.ymxs.YMXS.Target;
import org.ymxs.YMXS.Timer;
import org.ymxs.YMXS.Transformation;
import org.ymxs.YMXS.Tune;
import org.ymxs.YMXS.Voice;

/**
 * Plays tunes with pitch targets and their files, each with a player for that
 * alone, and compares the registers. The tunes are two of YMXS and random
 * ones, which are the same as in the Go test.
 */
final class PitchTunesTest {

    /** The tune of pitch.json in the conformance kit of YMXS. Timer A plays a
     *  tone at three levels, Timer B a chord and then the source of Timer A,
     *  and Timer C the buzzer. */
    private static final String PITCH = """
            {
              "format": "ymxs",
              "version": 16,
              "tunes": [
                {
                  "title": "Pitch targets",
                  "composer": "",
                  "writer": "by hand",
                  "rate": 50,
                  "rows": 8,
                  "repeat": 1,
                  "sources": [
                    {"name": "triangle", "repeat": 0, "values": [0,1,2,1]},
                    {"name": "chord", "repeat": 0, "values": [0,1,2]},
                    {"name": "buzzer", "repeat": 0, "values": [[0,8],[1,12]]}
                  ],
                  "transformations": [
                    {"name": "half", "entries": [0,0,1,1,2,2,3,3,4,4,5,5,6,6,7,7]}
                  ],
                  "toneScale": {
                    "period": 250478592,
                    "octave": 512
                  },
                  "buzzerScale": {
                    "period": 15654912,
                    "octave": 1024
                  },
                  "detunes": [
                    {"name": "around", "entries": [-14,0,14]},
                    {"name": "major", "entries": [0,171,299]},
                    {"name": "flat", "entries": [0,0,0]},
                    {"name": "octave", "entries": [0,1024]}
                  ],
                  "registers": {
                    "r7": [56,-7],
                    "r8": [12,-7],
                    "r9": [0,10,-6],
                    "r10": [0,-1,16,-2,0,-2]
                  },
                  "timerA": {
                    "source": [1,1,-6],
                    "target": [31,-7],
                    "prescaler": [200,-7],
                    "count": [123,-7],
                    "timerReset": [1,1,-6],
                    "placeReset": [1,1,-6],
                    "note": [1536,-1,1579,-1,1664,-1,1536,-1],
                    "detune": [1,-2,3,1,-3]
                  },
                  "timerB": {
                    "source": [-1,2,-2,1,-3],
                    "target": [-1,32,-6],
                    "prescaler": [-1,200,-6],
                    "count": [-1,246,-6],
                    "timerReset": [-1,1,-6],
                    "placeReset": [-1,1,-1,1,-4],
                    "mapping": {
                      "r3": [1,-7]
                    },
                    "note": [2048,-4,2091,-1,2048],
                    "detune": [2,-4,3,-1,2]
                  },
                  "timerC": {
                    "source": [-2,3,-5],
                    "target": [-2,34,-5],
                    "prescaler": [-2,64,-5],
                    "count": [-2,96,-1,90,-3],
                    "timerReset": [-2,1,-5],
                    "placeReset": [-2,1,-5],
                    "note": [-2,1024,-1,1120,-3],
                    "detune": [-2,4,-5],
                    "stop": [-5,1,-2]
                  }
                }
              ]
            }
            """;

    /** The tune of vibrato.json, an example of YMXS. One start plays four
     *  notes, and two detunes one after the other. */
    private static final String VIBRATO = """
            {
              "format": "ymxs",
              "version": 16,
              "tunes": [
                {
                  "title": "Four notes with a vibrato",
                  "composer": "",
                  "writer": "by hand",
                  "rate": 50,
                  "rows": 64,
                  "repeat": 0,
                  "sources": [
                    {"name": "sine", "repeat": 0, "values": [7,8,10,11,12,13,13,14,14,14,13,13,
                        12,11,10,8,7,6,4,3,2,1,1,0,0,0,1,1,2,3,4,6]}
                  ],
                  "transformations": [],
                  "toneScale": {
                    "period": 250478592,
                    "octave": 512
                  },
                  "detunes": [
                    {"name": "narrow", "entries": [-14,-12,-10,-8,-6,-4,-2,0,2,4,6,8,10,12,
                        14]},
                    {"name": "wide", "entries": [-28,-24,-20,-16,-12,-8,-4,0,4,8,12,16,20,24,
                        28]}
                  ],
                  "registers": {
                    "r7": [62,-63],
                    "r8": [12,-63]
                  },
                  "timerA": {
                    "source": [1,-63],
                    "target": [31,-63],
                    "prescaler": [200,-63],
                    "count": [64,-63],
                    "timerReset": [1,-63],
                    "placeReset": [1,-63],
                    "first": [0,-63],
                    "last": [31,-63],
                    "note": [1536,-15,1707,-15,1835,-15,2048,-15],
                    "detune": [1,-55,2,-7]
                  }
                }
              ]
            }
            """;

    /** The numbers of a sequence that depends on its first value, the same as
     *  in the Go test. */
    private static final class Dice {

        private int state;

        Dice(int state) {
            this.state = state;
        }

        /** The next number, from 0 to {@code most} - 1. */
        int below(int most) {
            state = state * 1664525 + 1013904223;
            return (state >>> 16) % most;
        }

        /** Whether a throw with this number of faces is 0. */
        boolean one(int faces) {
            return below(faces) == 0;
        }

        /** One of these values. */
        <T> T of(List<T> values) {
            return values.get(below(values.size()));
        }
    }

    private static final PitchTone TONE_C = new PitchTone(Voice.C);

    /** The targets of the timers A to D. A timer has two in the second and the
     *  third set. */
    private static final List<List<List<Target>>> TARGETS = List.of(
            List.of(List.of(PitchesTest.TONE_A), List.of(PitchesTest.TONE_B), List.of(TONE_C),
                    List.of(PitchesTest.BUZZER)),
            List.of(List.of(PitchesTest.TONE_A, PitchesTest.TONE_B), List.of(TONE_C),
                    List.of(PitchesTest.BUZZER), List.of()),
            List.of(List.of(PitchesTest.TONE_A, PitchesTest.BUZZER),
                    List.of(PitchesTest.TONE_B), List.of(), List.of(TONE_C)));

    /** A random tune: its sources, with the numbers of those for a tone, for
     *  the buzzer and for a volume, its detunes and its transformations. A cut
     *  of a change must be inside each source of its timer, so it is in the
     *  first {@code least} rows, and each source has this number of rows or
     *  more. */
    private static final class Made {
        final int least;
        final List<Source> sources = new ArrayList<>();
        final List<Detune> detunes = new ArrayList<>();
        final List<Transformation> transformations = new ArrayList<>();
        final List<Integer> tones = new ArrayList<>();
        final List<Integer> buzzers = new ArrayList<>();
        final List<Integer> volumes = new ArrayList<>();

        Made(int least) {
            this.least = least;
        }

        /** Adds a source, and its number to the list. */
        void add(List<Integer> to, Table<List<Integer>> table) {
            sources.add(new Source("source " + (sources.size() + 1), table));
            to.add(sources.size());
        }
    }

    /** The random tune with this number, for {@code ParityTest}. */
    static Tune randomTune(int seed) {
        return randomTune(new Dice(seed));
    }

    /** A tune in which the timers start sources on pitch targets and on
     *  volumes, and copy from frame on the tones, and change them. */
    private static Tune randomTune(Dice d) {
        Scale tones = new Scale(((1000 + d.below(3000)) << 16) + d.below(65536),
                128 << d.below(8));
        Scale buzzer = new Scale(((100 + d.below(32000)) << 16) + d.below(65536),
                128 << d.below(8));
        List<Detune> detunes = new ArrayList<>();
        List<Transformation> transformations =
                new ArrayList<>(List.of(PitchesTest.HALF, PitchesTest.THIRD));
        List<Integer> order = randomDetunes(d, detunes);
        if (d.one(3)) {
            randomParts(d, transformations, order);
        }
        // Copy from frame has one row, and is in the tunes with a source of
        // one.
        Made made = new Made(d.of(List.of(1, 1, 4)));
        made.detunes.addAll(detunes);
        made.transformations.addAll(transformations);
        randomSources(d, made);
        List<List<Target>> targets = d.of(TARGETS);
        int size = 1 + d.below(24);
        int seldom = d.of(List.of(3, 3, 8));
        int repeat = d.one(4) ? size : d.below(size);
        // Timer A can be one that the tune claims in row 0 and restores in the
        // last row.
        boolean claims = (repeat == size || repeat == 0) && d.one(4);
        List<Row> rows = new ArrayList<>();
        Tunes.Kept[] kept = new Tunes.Kept[4];
        Arrays.fill(kept, Tunes.Kept.NONE);
        for (int f = 0; f < size; f++) {
            Map<Timer, Operation> operations = new EnumMap<>(Timer.class);
            for (Timer timer : Timer.values()) {
                int x = timer.ordinal();
                if (d.one(seldom)) {
                    Operation operation = randomOperation(d, made, kept[x], targets.get(x),
                            Register.values()[8 + x % 3]);
                    operations.put(timer, operation);
                    kept[x] = kept[x].after(operation);
                }
            }
            Map<Register, Integer> registers = new EnumMap<>(Register.class);
            while (d.one(3)) {
                Register register = Register.values()[d.below(14)];
                int n = Chip.number(register);
                if (n < 6 || n >= 11) {
                    registers.put(register, d.below(Chip.most(register) + 1));
                }
            }
            Set<Voice> syncs = EnumSet.noneOf(Voice.class);
            if (d.one(12)) {
                syncs.add(Voice.values()[d.below(3)]);
            }
            rows.add(new Row(registers, operations, syncs, Map.of(),
                    claims && f == 0 ? Set.of(Timer.A) : Set.of(),
                    claims && f == size - 1 ? Set.of(Timer.A) : Set.of()));
        }
        return new Tune(new Metadata("random", "", "PitchTunesTest"), 50, made.sources,
                made.transformations,
                repeat < size ? Tunes.repeating(rows, repeat) : Tunes.once(rows),
                Optional.of(tones), Optional.of(buzzer), made.detunes);
    }

    /** Adds 1 to 6 detunes of 16 levels. Most of them have the levels in one
     *  order, which it returns. */
    private static List<Integer> randomDetunes(Dice d, List<Detune> detunes) {
        List<Integer> order = new ArrayList<>(IntStream.range(0, 16).boxed().toList());
        if (d.one(2)) {
            for (int left = 15; left > 0; left--) {
                Collections.swap(order, left, d.below(left + 1));
            }
        }
        int size = 1 + d.below(6);
        for (int number = 1; number <= size; number++) {
            List<Integer> entries = new ArrayList<>(Collections.nCopies(16, 0));
            int here = -d.below(1500);
            int step = 1 + d.below(100);
            for (int level : order) {
                entries.set(level, here);
                if (!d.one(4)) {
                    here += d.below(step);
                }
            }
            if (d.one(20)) {
                Collections.swap(entries, 0, 1);
            }
            detunes.add(new Detune("detune " + number, entries));
        }
        return order;
    }

    /** Adds three transformations for the level parts and the shape parts. Most
     *  of them keep this order of the levels, and one in two leaves the ones in
     *  the middle as they are. */
    private static void randomParts(Dice d, List<Transformation> to, List<Integer> order) {
        for (int number = 1; number <= 3; number++) {
            List<Integer> entries = new ArrayList<>(Collections.nCopies(16, 0));
            int first = d.below(8);
            int last = 15 - d.below(8);
            boolean steps = d.one(2);
            for (int at = 0; at < 16; at++) {
                if (steps && at > 0) {
                    first = Math.min(15, first + d.below(3));
                }
                entries.set(order.get(at), order.get(
                        steps ? first : Math.min(Math.max(at, first), last)));
            }
            if (d.one(20)) {
                Collections.swap(entries, 0, 1);
            }
            to.add(new Transformation("part " + number, entries));
        }
    }

    /** Adds the sources. */
    private static void randomSources(Dice d, Made made) {
        int size = 1 + d.below(3);
        for (int i = 0; i < size; i++) {
            int rows = randomSize(d, made.least);
            int most = 1 + d.below(16);
            made.add(made.tones, Tunes.repeating(Stream.generate(() -> List.of(d.below(most)))
                    .limit(rows).toList(), 0));
        }
        size = 1 + d.below(2);
        for (int i = 0; i < size; i++) {
            int rows = randomSize(d, made.least);
            int most = 1 + d.below(8);
            made.add(made.buzzers, Tunes.repeating(
                    Stream.generate(() -> List.of(d.below(most), 8 + d.below(8)))
                            .limit(rows).toList(), 0));
        }
        for (boolean once : new boolean[] {false, true}) {
            List<List<Integer>> rows = Stream.generate(() -> List.of(d.below(16)))
                    .limit(Math.max(2, made.least) + d.below(6)).toList();
            made.add(made.volumes, once ? Tunes.once(rows) : Tunes.repeating(rows, 0));
        }
    }

    private static int randomSize(Dice d, int least) {
        return d.one(5) ? least : Math.min(64, least + d.below(d.of(List.of(4, 12, 64))));
    }

    /** A cut of a source with this number of rows. */
    private static Optional<Cut> randomCut(Dice d, int rows) {
        int first = d.below(rows);
        return Optional.of(new Cut(first, first + d.below(rows - first)));
    }

    /** The fields of a change. */
    private static final class Fields {
        Optional<Prescaler> prescaler = Optional.empty();
        OptionalInt count = OptionalInt.empty();
        Map<Register, Integer> mapping = Map.of();
        Optional<Cut> cut = Optional.empty();
        OptionalInt note = OptionalInt.empty();
        OptionalInt detune = OptionalInt.empty();
        OptionalInt level = OptionalInt.empty();
        OptionalInt shape = OptionalInt.empty();
        boolean timerReset;
        boolean placeReset;

        Change change() {
            return new Change(prescaler, count, mapping, cut, note, detune, level, shape,
                    timerReset, placeReset);
        }
    }

    /** An operation for a timer that keeps these values. A start has a value
     *  that the timer does not keep yet, and leaves out some of the others.
     *  {@code volume} is the register of the timer for a volume. The parts of
     *  the levels and the shapes are the identity and the transformations of
     *  {@link #randomParts}. */
    private static Operation randomOperation(Dice d, Made made, Tunes.Kept kept,
                                             List<Target> targets, Register volume) {
        int note = 1500 + d.below(8000);
        int detune = 1 + d.below(made.detunes.size());
        if (kept.note().isPresent() && !d.one(3)) {
            note = Math.min(9500, Math.max(1500,
                    kept.note().getAsInt() + d.below(41) - 20));
        }
        int count = 50 + d.below(100);
        Prescaler prescaler = Chip.prescaler(d.of(List.of(10, 64, 200)));
        Fields change = new Fields();
        if (made.transformations.size() > 2) {
            List<Integer> numbers = List.of(0, 3, 4, 5);
            if (d.one(3)) {
                change.level = OptionalInt.of(d.of(numbers));
            }
            if (d.one(2)) {
                change.shape = OptionalInt.of(d.of(numbers));
            }
        }
        int thrown = d.below(10);
        if (thrown < 5) {
            Target target = Tunes.setting(volume);
            int source = d.of(made.volumes);
            if (thrown < 4 && !targets.isEmpty()) {
                target = d.of(targets);
                source = d.of(made.tones);
                if (target.equals(PitchesTest.BUZZER)) {
                    source = d.of(made.buzzers);
                }
                if (kept.note().isEmpty() || !d.one(5)) {
                    change.note = OptionalInt.of(note);
                }
                if (kept.detune().isEmpty() || !d.one(5)) {
                    change.detune = OptionalInt.of(detune);
                }
                if (d.one(4)) {
                    change.cut = randomCut(d, Tunes.size(made.sources.get(source - 1)));
                }
            } else if (!targets.isEmpty() && targets.get(0) instanceof PitchTone tone
                    && made.least == 1 && d.one(3)) {
                source = Tunes.FRAME;
                target = new SetTone(tone.voice(), false);
                change.mapping = Map.of(Chip.coarse(tone.voice()), Tunes.IDENTITY);
            } else {
                if (d.one(4)) {
                    change.mapping = Map.of(volume, d.below(3));
                }
                if (d.one(4)) {
                    change.cut = Optional.of(new Cut(0, d.below(2)));
                }
            }
            if (kept.prescaler().isEmpty() || !d.one(3)) {
                change.prescaler = Optional.of(prescaler);
                change.count = OptionalInt.of(count);
            }
            change.timerReset = d.one(2);
            change.placeReset = !d.one(6);
            boolean deferred = d.one(3);
            boolean leaves = kept.target().equals(Optional.of(target)) && d.one(2);
            return new Start(source, leaves ? Optional.empty() : Optional.of(target), deferred,
                    change.change());
        }
        if ((change.level.isPresent() || change.shape.isPresent()) && d.one(2)) {
            return change.change();
        }
        switch (thrown) {
            case 5, 6 -> change.note = OptionalInt.of(note);
            case 7 -> change.detune = OptionalInt.of(detune);
            case 8 -> {
                change.note = OptionalInt.of(note);
                change.detune = OptionalInt.of(detune);
                change.placeReset = d.one(3);
            }
            default -> {
                if (d.one(3)) {
                    return new Stop();
                }
                change.count = OptionalInt.of(count);
                change.placeReset = d.one(3);
                if (d.one(3)) {
                    change.mapping = d.one(2) ? Map.of(volume, d.below(3))
                            : Map.of(Register.R1, 1);
                }
                if (d.one(3)) {
                    change.prescaler = Optional.of(prescaler);
                    change.timerReset = d.one(2);
                }
            }
        }
        if (d.one(6)) {
            change.cut = randomCut(d, made.least);
        }
        return change.change();
    }

    /** The time of a frame at 50 Hz, in cycles of the MFP. */
    private static final int FRAME = Columns.MFP / 50;

    /** The timer of an effect: the divisor and the count of its next periods,
     *  and the time of its next tick. The divisor of a stopped one is 0. */
    private static final class Clock {
        int divisor;
        int count;
        int next;

        /** Sets a rate at this time. A new divisor applies to the steps that
         *  are left of the period, and a new count is used from the next period
         *  on (YMXS, SPEC.md 3.3.5). */
        void sets(int now, int divisor, int count, boolean resets) {
            if (resets || this.divisor == 0) {
                next = now + divisor * count;
            } else if (divisor != this.divisor) {
                next = now + (next - now + this.divisor - 1) / this.divisor * divisor;
            }
            this.divisor = divisor;
            this.count = count;
        }

        /** The time of the tick that is next. The one after it is a period
         *  later. */
        int tick() {
            int now = next;
            next += divisor * count;
            return now;
        }
    }

    private static Clock[] clocks() {
        return Stream.generate(Clock::new).limit(4).toArray(Clock[]::new);
    }

    /** The place, or the first row of the cut if the place is outside the cut,
     *  or if {@code resets} is true. */
    private static int within(int place, Cut cut, boolean resets) {
        return resets || place < cut.first() || place > cut.last() ? cut.first() : place;
    }

    /** The row that is {@code back} rows before the place in this cut. */
    private static int before(int place, Cut cut, int back) {
        int rows = Tunes.size(cut);
        return cut.first() + (place - cut.first() + rows - back) % rows;
    }

    /** A source of the tune that runs on a timer, or that waits for its
     *  switch. {@code rows} is empty for copy from frame. {@code levels} and
     *  {@code shapes} are the level part and the shape part. The rate is that
     *  of a running effect, and the resets are those of the start. */
    private static final class Playing {
        final List<List<Integer>> rows;
        final boolean repeats;
        final Target target;
        final boolean pitch;
        final Map<Register, Integer> parts;
        final boolean timer;
        final boolean place;

        /** Marks a source of one row on a pitch target. It has two rows here,
         *  as in the file, so its last row comes at the same tick in both. */
        final boolean single;

        Cut cut;
        int note;
        int detune;
        int levels;
        int shapes;
        int divisor;
        int count;

        /** The source of a start with the values kept after its row. */
        Playing(Tune tune, Start start, Tunes.Kept kept) {
            this.repeats = Tunes.repeats(tune, start.source());
            this.target = kept.target().orElseThrow();
            this.pitch = Tunes.isPitch(target);
            this.parts = new EnumMap<>(kept.parts());
            this.timer = start.change().timerReset();
            this.place = start.change().placeReset();
            this.levels = kept.levelPart().orElseThrow();
            this.shapes = kept.shapePart().orElseThrow();
            this.divisor = Chip.divides(kept.prescaler().orElseThrow());
            this.count = Chip.ticks(kept.count().orElseThrow());
            List<List<Integer>> list = start.source() == Tunes.FRAME ? List.of()
                    : tune.sources().get(start.source() - 1).table().rows();
            this.single = pitch && list.size() == 1;
            this.rows = single ? List.of(list.get(0), list.get(0)) : list;
            this.cut = single ? new Cut(0, 1) : Tunes.cut(tune, start);
            if (pitch) {
                note = kept.note().orElseThrow();
                detune = kept.detune().orElseThrow();
            }
        }

        boolean writes(Register register) {
            return Tunes.registers(target).contains(register);
        }
    }

    /** Plays a tune as YMXS defines it (YMXS, SPEC.md 3 to 5). {@code last} has
     *  the last source of each timer, also after a stop. */
    private static final class TunePlayer {

        private final Tune tune;
        private final List<Row> rows;
        private final Map<Target, int[]> periods = new HashMap<>();
        private int at;

        private final Tunes.Kept[] kept = new Tunes.Kept[4];
        final @Nullable Playing[] runs = new Playing[4];
        final @Nullable Playing[] waits = new Playing[4];
        private final @Nullable Playing[] last = new Playing[4];
        final int[] place = new int[4];
        final Clock[] clocks = clocks();
        final int[] registers = new int[14];
        private final int[] frame = new int[14];

        /** The timers whose source on a pitch target writes a period at the
         *  last frame, and the voices that its row syncs. */
        final boolean[] writes = new boolean[4];
        final boolean[] syncs = new boolean[3];

        TunePlayer(Tune tune) {
            this.tune = tune;
            this.rows = Tunes.rows(tune);
            Arrays.fill(kept, Tunes.Kept.NONE);
            for (Target target : List.of(PitchesTest.TONE_A, PitchesTest.TONE_B, TONE_C,
                    PitchesTest.BUZZER)) {
                Tunes.scale(tune, target).ifPresent(scale -> periods.put(target,
                        Tunes.periods(scale, Tunes.LAST_NOTE + 1)));
            }
        }

        /** Performs the operations of the next row at this time, and returns
         *  the row. */
        Row operations(int now) {
            Row row = rows.get(at);
            Arrays.fill(writes, false);
            for (Map.Entry<Timer, Operation> one : Tunes.operations(row).entrySet()) {
                int x = one.getKey().ordinal();
                kept[x] = kept[x].after(one.getValue());
                switch (one.getValue()) {
                    case Stop ignored -> stop(x);
                    case Start start -> {
                        Playing next = new Playing(tune, start, kept[x]);
                        if (start.deferred() && runs[x] != null) {
                            waits[x] = next;
                        } else {
                            start(x, now, next, place[x]);
                            writes[x] = next.pitch;
                        }
                    }
                    case Change change -> writes[x] = change(x, now, change);
                }
                if (writes[x]) {
                    write(x, 1);
                }
            }
            at++;
            if (at == rows.size()) {
                at = tune.table().repeat().orElse(at);
            }
            return row;
        }

        /** Connects a source, which goes on at this place without a reset. The
         *  place in a source of one row is 0. */
        private void start(int x, int now, Playing next, int from) {
            Playing before = last[x];
            boolean single = before != null && before.single && runs[x] != next && !next.single
                    && waits[x] != next;
            runs[x] = next;
            last[x] = next;
            waits[x] = null;
            place[x] = within(single ? 0 : from % Math.max(1, next.rows.size()), next.cut,
                    next.place);
            clocks[x].sets(now, next.divisor, next.count, next.timer);
        }

        /** Ends the source of a timer and the start that waits. */
        void stop(int x) {
            runs[x] = null;
            waits[x] = null;
            clocks[x].divisor = 0;
        }

        /** Performs a change, and returns whether the source writes a
         *  period. */
        private boolean change(int x, int now, Change change) {
            Playing on = runs[x];
            if (on == null) {
                return false;
            }
            on.divisor = change.prescaler().map(Chip::divides).orElse(on.divisor);
            on.count = change.count().isPresent() ? Chip.ticks(change.count().getAsInt())
                    : on.count;
            if (change.prescaler().isPresent() || change.count().isPresent()
                    || change.timerReset()) {
                clocks[x].sets(now, on.divisor, on.count, change.timerReset());
            }
            on.note = change.note().orElse(on.note);
            on.detune = change.detune().orElse(on.detune);
            on.levels = change.levelPart().orElse(on.levels);
            on.shapes = change.shapePart().orElse(on.shapes);
            if (!on.single) {
                on.cut = change.cut().orElse(on.cut);
            }
            on.parts.putAll(change.mapping());
            place[x] = within(place[x], on.cut, change.placeReset());
            return change.placeReset() && on.pitch;
        }

        /** Writes the registers of the row, and the periods of the voices that
         *  it syncs (YMXS, SPEC.md 3.9, 4.4). */
        void sets(Row row) {
            for (Map.Entry<Register, Integer> one : Tunes.registers(row).entrySet()) {
                int n = Chip.number(one.getKey());
                frame[n] = one.getValue();
                if (!writes(one.getKey(), true)) {
                    registers[n] = one.getValue();
                }
            }
            for (Voice voice : Voice.values()) {
                int v = voice.ordinal();
                syncs[v] = row.syncs().contains(voice) && !writes(Chip.fine(voice), false);
                if (syncs[v]) {
                    System.arraycopy(frame, 2 * v, registers, 2 * v, 2);
                }
            }
        }

        /** Whether a timer writes to this register, by copy from frame alone if
         *  {@code copies} is true. */
        private boolean writes(Register register, boolean copies) {
            return Arrays.stream(runs).anyMatch(on -> on != null
                    && (!copies || on.rows.isEmpty()) && on.writes(register));
        }

        /** The level and the shape of the row that is {@code back} rows before
         *  the place of the timer, each through its part (YMXS, SPEC.md
         *  3.10.4). The shape of a tone is 0. */
        List<Integer> level(int x, int back) {
            Playing on = Objects.requireNonNull(runs[x]);
            List<Integer> row = on.rows.get(before(place[x], on.cut, back));
            return List.of(through(on.levels, row.get(0)),
                    row.size() > 1 ? through(on.shapes, row.get(1)) : 0);
        }

        private int through(int part, int value) {
            return part == Tunes.IDENTITY ? value
                    : tune.transformations().get(part - 1).entries().get(value);
        }

        /** Whether the source of the timer has one level under its cut. */
        boolean single(int x) {
            return IntStream.range(0, Tunes.size(Objects.requireNonNull(runs[x]).cut))
                    .map(back -> level(x, back).get(0)).distinct().count() == 1;
        }

        /** Writes the period of that row, and returns the first register. */
        int write(int x, int back) {
            Playing on = Objects.requireNonNull(runs[x]);
            int entry = on.note
                    + tune.detunes().get(on.detune - 1).entries().get(level(x, back).get(0));
            int period = Objects.requireNonNull(periods.get(on.target))[entry];
            int n = Chip.number(Tunes.registers(on.target).get(0));
            registers[n] = period & 0xFF;
            registers[n + 1] = period >> 8;
            return n;
        }

        /** Plays a tick of a timer (YMXS, SPEC.md 5.2). */
        void tick(int x) {
            Playing on = Objects.requireNonNull(runs[x]);
            int now = clocks[x].tick();
            if (on.pitch) {
                if (write(x, 0) == 11) {
                    registers[13] = level(x, 0).get(1);
                }
            } else {
                List<Register> to = Tunes.registers(on.target);
                for (int c = 0; c < to.size(); c++) {
                    int n = Chip.number(to.get(c));
                    int value = on.rows.isEmpty() ? frame[n] : on.rows.get(place[x]).get(c);
                    int part = on.parts.getOrDefault(to.get(c), Tunes.IDENTITY);
                    registers[n] = part == Tunes.IDENTITY ? value
                            : Tunes.written(tune.transformations().get(part - 1), value);
                }
            }
            Playing next = waits[x];
            if (place[x] != on.cut.last()) {
                place[x]++;
            } else if (next != null) {
                start(x, now, next, on.single ? 1 : on.cut.last() + 1);
            } else if (on.repeats) {
                place[x] = on.cut.first();
            } else {
                stop(x);
            }
        }
    }

    /**
     * A source of the file that runs on an effect, or that waits for its
     * switch. It has the number of the source, the target, the mapping, the cut
     * and the pair, and the periods of the levels for a pitch source, whose
     * high bytes stay as they are in a row without the coarse bit. {@code whole}
     * is whether the next tick writes both halves, after a switch to the source
     * or a cut with other rows. The rate and the resets are those of the start.
     */
    private static final class FilePlays {
        final int source;
        final int target;
        final boolean pitch;
        int mapping;
        int pair;
        Cut cut = new Cut(0, 0);
        int[] low = {};
        int[] high = {};
        boolean whole;
        int divisor;
        int count;
        boolean timer;
        boolean place;

        FilePlays(int source, int target) {
            this.source = source;
            this.target = target;
            this.pitch = target >= 31;
        }
    }

    /**
     * Plays a tune file as the player does (SPEC.md 1.9 to 1.14, 3.7, 4.3,
     * 4.8). It reads the pitch block from the bytes of the file. The arrays of
     * numbers have the kept values of each effect. {@code last} has the source
     * of each effect that ran last, also after a stop.
     */
    private static final class FilePlayer {

        private final byte[] file;
        final TuneFile read;
        private final byte[][] column;
        private final List<byte[][]> sources;
        private final int pitch;
        private int at;

        private final int[] target = new int[4];
        private final int[] mapping = new int[4];
        private final int[] cut = new int[4];
        private final int[] divisor = new int[4];
        private final int[] count = new int[4];
        final @Nullable FilePlays[] runs = new FilePlays[4];
        final @Nullable FilePlays[] waits = new FilePlays[4];
        private final @Nullable FilePlays[] last = new FilePlays[4];
        final int[] place = new int[4];
        final Clock[] clocks = clocks();

        /** The registers of the chip, and the values that the rows last set
         *  (SPEC.md 3.1.7). */
        final int[] registers = new int[14];
        private final int[] frame = new int[14];

        /** The registers as the pitch sources of each effect alone write
         *  them. */
        final int[][] pitches = new int[4][14];

        /** The effects that write a period at the last frame, and the registers
         *  and the voices that its row sets and syncs. */
        final boolean[] writes = new boolean[4];
        final boolean[] sets = new boolean[14];
        final boolean[] syncs = new boolean[3];

        FilePlayer(byte[] file) {
            this.file = file;
            this.read = TuneFile.read(file);
            this.column = Columns.of(read.table());
            this.sources = read.sources().stream().map(Columns::of).toList();
            this.pitch = org.ymxr.Tune.getLong(file, 28);
        }

        private int word(int offset) {
            return org.ymxr.Tune.getWord(file, offset);
        }

        /** The value of a column in the row that is next, or 0 if the table
         *  does not have it. */
        private int column(int c) {
            return c < 0 ? 0 : column[c][at] & 0xFF;
        }

        /** The number of the rows of a source. Copy from frame has one. */
        private int rows(FilePlays on) {
            return copies(on) ? 1 : read.sources().get(on.source - 1).rows();
        }

        private boolean copies(FilePlays on) {
            return on.source > read.sources().size();
        }

        /** The bits of the row that is {@code back} rows before the place of
         *  the effect, and its level. */
        private int value(int i, FilePlays on, int back) {
            return sources.get(on.source - 1)[0][before(place[i], on.cut, back)] & 0x7F;
        }

        private int level(int i, FilePlays on, int back) {
            return on.target == 34 ? value(i, on, back) >> 4 : value(i, on, back);
        }

        /** Writes the period of the row that is {@code back} rows before the
         *  place. If {@code all} is false, it is a tick: it leaves out a level
         *  equal to the one before it, and a high byte equal to that of the
         *  level before it. */
        private void write(int i, FilePlays on, int back, boolean all) {
            int level = level(i, on, back);
            int before = level(i, on, back + 1);
            int register = List.of(0, 2, 4, 11).get(on.target - 31);
            if (all || level != before) {
                set(i, register, on.low[level]);
            }
            if (all || on.high[level] != on.high[before]) {
                set(i, register + 1, on.high[level]);
            }
            if (back == 0 && on.target == 34) {
                set(i, 13, value(i, on, 0) & 15);
            }
        }

        private void set(int i, int n, int value) {
            registers[n] = value;
            pitches[i][n] = value;
        }

        /** The source of a start on effect {@code i} with the kept values. */
        private FilePlays starting(int i, int source, boolean timer, boolean reset) {
            FilePlays next = new FilePlays(source, target[i]);
            next.mapping = mapping[i];
            next.divisor = divisor[i];
            next.count = count[i];
            next.timer = timer;
            next.place = reset;
            cuts(next, cut[i]);
            if (next.pitch) {
                next.pair = pair(i, next);
            }
            return next;
        }

        /** The pair that the effect starts. */
        private int pair(int i, FilePlays on) {
            for (int n = 0; n < word(pitch + 16); n++) {
                int found = pitch + Pitch.HEAD + Pitch.PAIR * n;
                if (file[found] == i && file[found + 1] == on.source
                        && file[found + 2] == on.target - 31) {
                    return found;
                }
            }
            return fail("row " + at + " starts source " + on.source + " on target " + on.target
                    + ", which is no pair of effect " + i);
        }

        /** Sets the cut of a source by its number. Cut 0 is the whole
         *  source. */
        private void cuts(FilePlays on, int number) {
            int rows = rows(on);
            on.cut = new Cut(0, rows - 1);
            if (number > 0) {
                TuneFile.Cut one = read.cuts().get(number - 1);
                on.cut = new Cut((int) one.first(), (int) one.last());
            }
            assertTrue(on.cut.last() < rows, () -> "row " + at + ": cut " + number
                    + " ends at row " + on.cut.last() + " of source " + on.source);
        }

        /** A pitch source must have this flag of version 18 in its pair. */
        private void flag(FilePlays on, int flag) {
            assertTrue(!on.pitch || read.version() == org.ymxr.Tune.PITCH_CUT
                    && (word(on.pair + 6) & flag) == flag, () -> "row " + at + ": the pair of"
                    + " source " + on.source + " does not have the flag "
                    + Integer.toHexString(flag));
        }

        /** Reads the note and the detune of the row, and sets the periods of
         *  the levels. */
        private void fill(int i, FilePlays on) {
            int from = Columns.pitch(read.effects());
            int number = column(from + i);
            int set = column(from + 4 + i);
            int scale = on.target == 34 ? pitch + 8 : pitch;
            int[] periods = Tunes.periods(new Scale(org.ymxr.Tune.getLong(file, scale),
                    word(scale + 6)), word(scale + 4));
            int list = pitch + word(on.pair + 4);
            int count = word(on.pair + 6) & 0x3FFF;
            assertTrue(number < count, () -> "row " + at + " selects detune " + number
                    + " of effect " + i + ", and its list has " + count);
            int here = 2 * ((set & 0x3F) << 8 | column(from + 8 + i));
            int detune = list + word(list + 2 * number);
            int levels = file[on.pair + 3];
            int[] fine = new int[levels];
            int[] rough = new int[levels];
            for (int level = levels - 1; level >= 0; level--) {
                here = here + word(detune) & 0xFFFF;
                detune += 2;
                int period = periods[here / 2];
                fine[level] = period & 0xFF;
                rough[level] = period >> 8;
                if ((set & Pitch.COARSE) == 0 && on.high[level] != period >> 8) {
                    fail("row " + at + " changes the high byte of level " + level + " on effect "
                            + i + " without the coarse bit");
                }
            }
            on.low = fine;
            on.high = rough;
        }

        /** Performs the columns of the effects in the next row at this time. */
        void operations(int now) {
            for (int i = 0; i < 4; i++) {
                writes[i] = operation(i, now);
            }
        }

        /** Performs the columns of an effect, and returns whether it writes a
         *  period. */
        private boolean operation(int i, int now) {
            int effects = read.effects();
            int source = column(15 + 4 * i);
            int control = column(16 + 4 * i);
            int counted = column(17 + 4 * i);
            int maps = column(Columns.mapping(effects, i));
            int cuts = column(Columns.cut(effects, i));
            int high = column(Columns.pitch(effects) + 4 + i);
            boolean starts = source > 0x80;
            boolean noted = high >= 0x80;
            boolean coarse = (high & Pitch.COARSE) != 0;
            Clock clock = clocks[i];
            if (source == 0x80) {
                assertEquals(0, maps | cuts | high, () -> "row " + at + " stops effect " + i
                        + " and sets another column");
                runs[i] = null;
                waits[i] = null;
                clock.divisor = 0;
                return false;
            }
            int on = column(14 + 4 * i);
            target[i] = on >= 0x80 ? on & 0x7F : target[i];
            mapping[i] = maps >= 0x80 ? maps & 0x7F : mapping[i];
            cut[i] = cuts >= 0x80 ? cuts & 0x7F : cut[i];
            boolean counts = counted != 0 || (control & 0x90) == 0x90;
            if (counts) {
                count[i] = Chip.ticks(counted);
            }
            divisor[i] = control >= 0x80 ? Columns.PRESCALER[control & 7] : divisor[i];
            boolean timer = (control & 0xC0) == 0xC0;
            boolean reset = (control & 0xA0) == 0xA0;
            FilePlays running = clock.divisor == 0 ? null : runs[i];
            if (starts) {
                FilePlays next = starting(i, source & 0x7F, timer, reset);
                assertTrue(next.pitch ? noted && coarse : !noted, () -> "row " + at
                        + " starts source " + next.source + " on effect " + i
                        + ", and the note column is " + high);
                if (noted) {
                    fill(i, next);
                }
                if (cut[i] > 0) {
                    flag(next, 0x8000);
                }
                if ((control & 0x88) == 0x88) {
                    flag(next, 0x8000);
                    if (running != null) {
                        flag(running, 0xC000);
                        waits[i] = next;
                        return false;
                    }
                }
                start(i, next, place[i]);
            } else {
                changes(i, running, maps, cuts, high);
            }
            // A timer without a new count in the row goes on with the one in
            // its data register, and a stopped one starts with the kept count.
            int ticks = counts || timer || clock.divisor == 0 ? count[i] : clock.count;
            if (control >= 0x80) {
                clock.sets(now, divisor[i], ticks, timer);
            } else {
                clock.count = ticks;
            }
            FilePlays plays = runs[i];
            if (plays == null) {
                return false;
            }
            if (reset) {
                place[i] = plays.cut.first();
            }
            boolean writes = plays.pitch && (starts || reset || coarse && !plays.whole);
            if (writes) {
                write(i, plays, 1, true);
                plays.whole = false;
            }
            return writes;
        }

        /** Performs the mapping, the cut and the note of a row without a start.
         *  {@code on} is the source that runs, or null. */
        private void changes(int i, @Nullable FilePlays on, int maps, int cuts, int high) {
            FilePlays next = waits[i];
            boolean pitch = on != null && on.pitch;
            boolean noted = high >= 0x80;
            assertFalse((cuts >= 0x80 || noted) && next != null && (pitch || next.pitch),
                    () -> "row " + at + " changes effect " + i + " while a deferred start waits");
            assertFalse(noted && !pitch || pitch && cuts >= 0x80 && (high & Pitch.COARSE) == 0,
                    () -> "row " + at + ": the note column of effect " + i + " is " + high);
            if (on == null) {
                return;
            }
            if (cuts >= 0x80) {
                flag(on, 0x8000);
                Cut was = on.cut;
                cuts(on, cut[i]);
                place[i] = within(place[i], on.cut, false);
                on.whole |= pitch && !on.cut.equals(was);
            }
            if (maps >= 0x80) {
                on.mapping = mapping[i];
            }
            if (noted) {
                fill(i, on);
            }
        }

        /** Connects a source, which goes on at this place without a reset. The
         *  player has the place of a pitch source apart from that of another
         *  source, and both at a switch. */
        private void start(int i, FilePlays next, int from) {
            FilePlays before = last[i];
            if (before != null && !next.place && waits[i] != next && before.pitch != next.pitch) {
                fail("row " + at + " starts source " + next.source + " on effect " + i
                        + " at the place of source " + before.source);
            }
            runs[i] = next;
            last[i] = next;
            waits[i] = null;
            place[i] = within(from % rows(next), next.cut, next.place);
        }

        /** Writes the registers that the row sets, and the periods of the
         *  voices that it syncs (SPEC.md 1.12, 4.4), and performs the
         *  restores. */
        void sets() {
            for (int c = 0; c < 14; c++) {
                int value = column(c);
                if (c < 13 && Columns.BESIDE_COLUMN[c] >= 0) {
                    sets[c] = value != 0
                            || (column(Columns.BESIDE_COLUMN[c]) & Columns.BESIDE_BIT[c]) != 0;
                } else {
                    sets[c] = value >= 0x80;
                    value &= Chip.most(Chip.register(c));
                }
                if (sets[c]) {
                    frame[c] = value;
                    registers[c] = writing(c, true) ? registers[c] : value;
                }
            }
            for (int v = 0; v < 3; v++) {
                syncs[v] = (column(1 + 2 * v) & Columns.SYNC) != 0 && !writing(2 * v, false);
                if (syncs[v]) {
                    System.arraycopy(frame, 2 * v, registers, 2 * v, 2);
                }
            }
            for (Claims.Entry one : read.claims().entries()) {
                if (one.row() == at && one.restore()) {
                    runs[one.effect()] = null;
                    waits[one.effect()] = null;
                    clocks[one.effect()].divisor = 0;
                }
            }
            at++;
            if (at == read.table().rows()) {
                at = read.table().repeat();
            }
        }

        /** Whether an effect whose timer counts writes to register {@code n},
         *  by copy from frame alone if {@code copies} is true. */
        private boolean writing(int n, boolean copies) {
            for (int i = 0; i < 4; i++) {
                FilePlays on = runs[i];
                if (on != null && clocks[i].divisor != 0 && (!copies || copies(on))
                        && Tunes.registers(Tunes.target(on.target)).contains(Chip.register(n))) {
                    return true;
                }
            }
            return false;
        }

        /** Plays the ticks at this time, and returns the time of the next one,
         *  or {@code end} without one before it. */
        int ticks(int now, int end) {
            int next = end;
            for (int i = 0; i < 4; i++) {
                if (clocks[i].divisor != 0 && clocks[i].next == now) {
                    tick(i);
                }
                if (clocks[i].divisor != 0) {
                    next = Math.min(next, clocks[i].next);
                }
            }
            return next;
        }

        /** Plays a tick of effect {@code i} (SPEC.md 5.1). */
        void tick(int i) {
            FilePlays on = Objects.requireNonNull(runs[i]);
            int now = clocks[i].tick();
            if (on.pitch) {
                write(i, on, 0, on.whole);
                on.whole = false;
            } else {
                List<Register> to = Tunes.registers(Tunes.target(on.target));
                for (int c = 0; c < to.size(); c++) {
                    int n = Chip.number(to.get(c));
                    int value = copies(on) ? frame[n]
                            : sources.get(on.source - 1)[c][place[i]] & 0x7F;
                    registers[n] = c == to.size() - 1 && on.mapping > 0
                            ? read.transformations().get(on.mapping - 1)[value] : value;
                }
            }
            FilePlays next = waits[i];
            if (place[i] != on.cut.last()) {
                place[i]++;
            } else if (next != null) {
                next.whole = next.pitch;
                start(i, next, on.cut.last() + 1);
                clocks[i].sets(now, next.divisor, next.count, next.timer);
            } else if (copies(on) || read.sources().get(on.source - 1).repeat() < rows(on)) {
                place[i] = on.cut.first();
            } else {
                clocks[i].divisor = 0;
            }
        }
    }

    /**
     * Plays a tune and its file in the first pass and in two more of the loop,
     * tick by tick, and compares the effects and the registers. A row comes up
     * to a sixteenth of a frame later than the frame.
     *
     * <p>{@code known} has the registers that are the same in both. After a
     * note change without the coarse bit a register is late: it has the period
     * of the tune from the first tick on whose row has another level than the
     * row before it, each through the level part. If all rows of the cut have
     * one level, it is not late (YMXS, SPEC.md 3.10.6). A register is mixed if
     * a row of the file sets it while a pitch source runs, up to the switch to
     * a deferred start: a tick then leaves out the byte that is the same as in
     * the row before it. {@code lost} has the effects whose timer a row of the
     * file starts again after a source that played once, for which the
     * converter has a warning.
     *
     * <p>The file must also follow the rules of ymxr-check (SPEC.md 6.2).
     */
    private static final class Both {

        private final Dice d;
        private final Tune tune;
        private final TunePlayer want;
        private final FilePlayer got;
        private int at;
        private final boolean[] known = new boolean[14];
        private final boolean[] late = new boolean[14];
        private final boolean[] mixed = new boolean[14];
        private final boolean[] lost = new boolean[4];

        /** The frame of the last start of each timer. */
        private final int[] since = new int[4];

        /** The number of deferred starts, from or to a source on a pitch
         *  target, that a tick performed after the frame of the start. */
        private int later;

        /** The number of changes that start a source in the file, which has
         *  other shapes. */
        private int shapes;

        Both(Dice d, Tune tune, byte[] file) {
            this.d = d;
            this.tune = tune;
            this.want = new TunePlayer(tune);
            this.got = new FilePlayer(file);
            Arrays.fill(known, true);
        }

        /** Plays both. */
        void play() {
            assertEquals(List.of(), Check.places(got.read), "the check of the file");
            int size = Tunes.size(tune.table());
            int frames = size + 2 * (size - tune.table().repeat().orElse(size));
            int next = 0;
            for (at = 0; at < frames; at++) {
                int now = next;
                next = (at + 1) * FRAME + d.below(FRAME / 16);
                if (!row(now)) {
                    break;
                }
                while (tick(next)) {
                    // plays each tick of the frame
                }
            }
        }

        private static int effect(int x) {
            return Schema.effect(Timer.values()[x]);
        }

        private AssertionError wrong(String what) {
            return new AssertionError("frame " + at + ": " + what);
        }

        /** Plays a row in both. It returns false if a deferred start comes on a
         *  lost effect, which waits in the file alone. */
        private boolean row(int now) {
            @Nullable Playing[] was = want.runs.clone();
            @Nullable FilePlays[] ran = got.runs.clone();
            Row row = want.operations(now);
            got.operations(now);
            for (Timer timer : Timer.values()) {
                int x = timer.ordinal();
                int i = effect(x);
                Playing on = want.runs[x];
                Operation operation = row.operations().get(timer);
                if (operation instanceof Start start) {
                    if (lost[i] && start.deferred()) {
                        return false;
                    }
                    lost[i] = false;
                    since[x] = at;
                } else if (operation instanceof Stop) {
                    lost[i] = false;
                } else if (operation instanceof Change change) {
                    shapes += got.runs[i] != ran[i] ? 1 : 0;
                    lost[i] = on == null && got.clocks[i].divisor != 0;
                    if (on != null && on.pitch) {
                        int n = Chip.number(Tunes.registers(on.target).get(0));
                        late[n] |= was[x] == on && (change.note().isPresent()
                                || change.detune().isPresent() || change.levelPart().isPresent());
                        late[n] &= !want.single(x);
                    }
                }
                places(x);
                if (got.writes[i]) {
                    int n = want.write(x, 1);
                    known[n] = true;
                    known[n + 1] = true;
                    late[n] = false;
                    mixed[n] = false;
                    mixed[n + 1] = false;
                } else if (want.writes[x]) {
                    throw wrong("the row leaves out the period of Timer " + timer);
                }
            }
            want.sets(row);
            got.sets();
            for (Register register : Tunes.registers(row).keySet()) {
                sets(register);
            }
            for (int v = 0; v < 3; v++) {
                if (want.syncs[v] && !got.syncs[v]) {
                    known[2 * v] = false;
                    known[2 * v + 1] = false;
                    if (!newest(Chip.register(2 * v))) {
                        throw wrong("the file leaves out the sync of voice " + v);
                    }
                }
            }
            for (Timer timer : row.restores()) {
                want.stop(timer.ordinal());
            }
            same("the row");
            return true;
        }

        /** Compares a register that the row of the tune sets. */
        private void sets(Register register) {
            int n = Chip.number(register);
            known[n] = got.sets[n];
            if (!got.sets[n]) {
                if (n < 6 && !newest(register)) {
                    throw wrong("the file leaves out " + register);
                }
                return;
            }
            for (int i = 0; i < 4; i++) {
                FilePlays on = got.runs[i];
                Playing other = want.runs[Schema.timer(i).ordinal()];
                if (on != null && on.pitch && n != 13 && other != null
                        && other.writes(register)) {
                    mixed[n] = true;
                    if (got.waits[i] == null) {
                        throw wrong("the file sets " + register + " under effect " + i);
                    }
                }
            }
        }

        /** Sets the cut and the place of a source of one row to those of the
         *  file. The file has this row twice, and each cut of it plays the
         *  same. */
        private void places(int x) {
            Playing one = want.runs[x];
            FilePlays other = got.runs[effect(x)];
            if (one != null && one.single && other != null) {
                one.cut = other.cut;
                want.place[x] = got.place[effect(x)];
            }
        }

        /** Whether the last start of a timer is on a pitch target with this
         *  register, or a source before it that still runs. */
        private boolean newest(Register register) {
            return Stream.concat(Arrays.stream(want.runs), Arrays.stream(want.waits))
                    .anyMatch(one -> one != null && one.pitch && one.writes(register));
        }

        /** Plays the next tick before this time in both, or returns false. */
        private boolean tick(int end) {
            int x = 0;
            int now = end;
            for (int timer = 0; timer < 4; timer++) {
                for (Clock one : List.of(want.clocks[timer], got.clocks[effect(timer)])) {
                    if (one.divisor != 0 && one.next < now) {
                        x = timer;
                        now = one.next;
                    }
                }
            }
            if (now == end) {
                return false;
            }
            int i = effect(x);
            Timer timer = Timer.values()[x];
            if (lost[i]) {
                Target target = Tunes.target(Objects.requireNonNull(got.runs[i]).target);
                got.tick(i);
                for (Register register : Tunes.registers(target)) {
                    known[Chip.number(register)] = false;
                }
                return true;
            }
            Playing on = want.runs[x];
            Playing next = want.waits[x];
            if (on == null || want.clocks[x].next != now || got.clocks[i].next != now
                    || got.clocks[i].divisor == 0) {
                throw wrong("a tick of Timer " + timer + " comes in one of the two");
            }
            boolean moves = on.pitch
                    && !want.level(x, 0).get(0).equals(want.level(x, 1).get(0));
            want.tick(x);
            got.tick(i);
            places(x);
            if (next != null && want.waits[x] == null && since[x] < at
                    && (on.pitch || next.pitch)) {
                later++;
            }
            List<Register> registers = Tunes.registers(on.target);
            int first = Chip.number(registers.get(0));
            for (Register register : registers) {
                int n = Chip.number(register);
                boolean same = got.registers[n] == want.registers[n];
                known[n] = same;
                boolean open = on.rows.isEmpty() && next != null && next.pitch;
                if (on.pitch && n != 13) {
                    open = mixed[n] || late[first] && !moves;
                    mixed[n] &= !same;
                    if (n == first + 1 && known[first] && same) {
                        late[first] = false;
                    }
                }
                if (!same && !open) {
                    throw wrong("a tick of Timer " + timer + " writes " + got.registers[n]
                            + " to " + register + ", and it is " + want.registers[n]);
                }
            }
            same("a tick of Timer " + timer);
            return true;
        }

        private static String state(int target, int place, Cut cut, int next, boolean waits) {
            return "target " + target + " at row " + place + " of " + cut + ", tick at " + next
                    + ", waiting " + waits;
        }

        /** Compares the effects and the known registers of the two. */
        private void same(String what) {
            for (int x = 0; x < 4; x++) {
                int i = effect(x);
                if (lost[i]) {
                    continue;
                }
                Playing one = want.runs[x];
                FilePlays other = got.clocks[i].divisor == 0 ? null : got.runs[i];
                String expected = one == null ? "no source" : state(Tunes.number(one.target),
                        want.place[x], one.cut, want.clocks[x].next, want.waits[x] != null);
                String found = other == null ? "no source" : state(other.target, got.place[i],
                        other.cut, got.clocks[i].next, got.waits[i] != null);
                if (!expected.equals(found)) {
                    throw wrong("after " + what + " Timer " + Timer.values()[x] + " has " + found
                            + ", and it is " + expected);
                }
            }
            for (int n = 0; n < 14; n++) {
                if (known[n] && got.registers[n] != want.registers[n]) {
                    throw wrong("after " + what + " R" + n + " is " + got.registers[n]
                            + ", and it is " + want.registers[n] + " in the tune");
                }
            }
        }
    }

    /** What the converter makes of a tune: its error, or the columns, the
     *  sources, the pitch block and the warnings. */
    private static byte[] bytes(Schema.@Nullable Made made, String error) {
        if (made == null) {
            return error.getBytes(StandardCharsets.UTF_8);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] column : made.columns().column) {
            out.writeBytes(column);
        }
        for (Sources.Source source : made.sources().all()) {
            out.writeBytes(source.columns()[0]);
        }
        if (Columns.pitches(made.columns().effects)) {
            out.writeBytes(made.columns().pitch.bytes());
        }
        out.writeBytes(String.join("\n", made.warnings()).getBytes(StandardCharsets.UTF_8));
        return out.toByteArray();
    }

    /** The sum of {@link #bytes} for the random tunes 0 to 2,999. The Go test
     *  has the same one, so both converters make the same file of each
     *  tune. */
    private static final long RANDOM_SUM = 0xbc9690c8L;

    /** The files of random tunes play the periods of the tunes. */
    @Test
    void theFileOfARandomTuneHasItsPeriods() {
        CRC32 sum = new CRC32();
        int plays = 0;
        int cuts = 0;
        int parts = 0;
        int later = 0;
        int shapes = 0;
        for (int seed = 0; seed < 3000; seed++) {
            Dice d = new Dice(seed);
            Tune tune = randomTune(d);
            Schema.Made made = null;
            String error = "";
            try {
                made = Schema.of(tune);
            } catch (IllegalArgumentException wrong) {
                error = String.valueOf(wrong.getMessage());
            }
            sum.update(bytes(made, error));
            if (made != null && Columns.pitches(made.columns().effects)) {
                plays++;
                cuts += Columns.pitchCuts(made.columns().effects) ? 1 : 0;
                parts += Tunes.mapsPitches(tune) ? 1 : 0;
                Both both = new Both(d, tune, PitchesTest.file(made));
                try {
                    both.play();
                } catch (AssertionError wrong) {
                    throw new AssertionError("tune " + seed + ": " + wrong.getMessage(), wrong);
                }
                later += both.later;
                shapes += both.shapes;
            }
        }
        assertTrue(plays >= 1000 && cuts >= 500 && parts >= 300 && later >= 80 && shapes >= 80,
                plays + " of the tunes have a pitch source, " + cuts + " a cut or a deferred"
                + " start on one, and " + parts + " a level part or a shape part. " + later
                + " such starts are performed in a later frame, and " + shapes + " changes start"
                + " a source in the file. The test is for 1000, 500, 300, 80 and 80 or more");
        assertEquals(RANDOM_SUM, sum.getValue(), "the sum of the tunes in Go");
    }

    /** The model of ymxr-sndh for the ticks of a tune writes the same periods as
     *  the player of these tests, at the same times. The tunes have one
     *  prescaler, because the two round the rest of a period in another way at a
     *  new one. */
    @Test
    void theModelPlaysThePitchesOfARandomTune() {
        int plays = 0;
        int parts = 0;
        for (int seed = 0; seed < 1500; seed++) {
            Tune tune = divided(randomTune(seed),
                    Chip.prescaler(List.of(10, 64, 200).get(seed % 3)));
            Schema.Made made;
            try {
                made = Schema.of(tune);
            } catch (IllegalArgumentException wrong) {
                continue;
            }
            if (!Columns.pitches(made.columns().effects)) {
                continue;
            }
            plays++;
            parts += Columns.pitchCuts(made.columns().effects) ? 1 : 0;
            FilePlayer player = new FilePlayer(PitchesTest.file(made));
            int rows = player.read.table().rows();
            int frames = rows + 2 * (rows - player.read.table().repeat());
            List<Ticked.PitchWrite> writes = Objects.requireNonNull(
                    Ticked.pitchWrites(player.read, Ticked.length(50), frames), "tune " + seed);
            int[][] chip = new int[4][14];
            int n = 0;
            for (int frame = 0; frame < frames; frame++) {
                int start = frame * FRAME;
                player.operations(start);
                player.sets();
                int now = start;
                while (now < start + FRAME) {
                    int next = player.ticks(now, start + FRAME);
                    for (; n < writes.size() && writes.get(n).frame() == frame
                            && writes.get(n).time() == now - start; n++) {
                        Ticked.PitchWrite one = writes.get(n);
                        chip[one.effect()][one.register()] = one.value();
                    }
                    if (!Arrays.deepEquals(player.pitches, chip)) {
                        fail("tune " + seed + ", frame " + frame + ", cycle " + (now - start)
                                + ": the model writes " + Arrays.deepToString(chip) + ", not "
                                + Arrays.deepToString(player.pitches));
                    }
                    now = next;
                }
            }
            assertEquals(writes.size(), n, "tune " + seed + ": the writes with a tick");
        }
        assertTrue(plays >= 500 && parts >= 250, plays + " of the tunes have a pitch source, and "
                + parts + " a cut or a deferred start on one");
    }

    /** The tune with this prescaler in each operation that has one. */
    private static Tune divided(Tune tune, Prescaler prescaler) {
        List<Row> rows = new ArrayList<>();
        for (Row row : Tunes.rows(tune)) {
            Map<Timer, Operation> operations = new EnumMap<>(Timer.class);
            for (Map.Entry<Timer, Operation> one : row.operations().entrySet()) {
                operations.put(one.getKey(), switch (one.getValue()) {
                    case Start start -> new Start(start.source(), start.target(),
                            start.deferred(), divided(start.change(), prescaler));
                    case Change change -> divided(change, prescaler);
                    case Stop stop -> stop;
                });
            }
            rows.add(new Row(row.registers(), operations, row.syncs(), row.syncSteps(),
                    row.claims(), row.restores()));
        }
        return new Tune(tune.metadata(), tune.rate(), tune.sources(),
                tune.transformations(), new Table<>(rows, tune.table().repeat()),
                tune.toneScale(), tune.buzzerScale(), tune.detunes());
    }

    private static Change divided(Change change, Prescaler prescaler) {
        return new Change(change.prescaler().map(one -> prescaler), change.count(),
                change.mapping(), change.cut(), change.note(), change.detune(),
                change.levelPart(), change.shapePart(), change.timerReset(),
                change.placeReset());
    }

    /** The pitch tune of the kit must play the two tables of YMXS, SPEC.md
     *  3.10.8: the registers of Timer A at frame 0 and at the four ticks after
     *  it, and those of Timer C at frame 2 and at two ticks. */
    @Test
    void thePitchTuneOfTheKitPlaysItsTables() {
        FilePlayer player = new FilePlayer(PitchesTest.file(Schema.of(tune(PITCH))));
        player.operations(0);
        player.sets();
        assertEquals("[222, 1]", registers(player, 0, 2), "frame 0");
        for (int low : new int[] {231, 222, 213, 222}) {
            player.tick(Schema.effect(Timer.A));
            assertEquals("[" + low + ", 1]", registers(player, 0, 2), "a tick of Timer A");
        }
        for (int frame = 1; frame < 3; frame++) {
            player.operations(frame * FRAME);
            player.sets();
        }
        assertEquals("[60, 0]", registers(player, 11, 13), "frame 2");
        for (String want : List.of("[119, 0, 8]", "[60, 0, 12]")) {
            player.tick(Schema.effect(Timer.C));
            assertEquals(want, registers(player, 11, 14), "a tick of Timer C");
        }
    }

    private static String registers(FilePlayer player, int from, int to) {
        return Arrays.toString(Arrays.copyOfRange(player.registers, from, to));
    }

    /** The first tune of a YMXS structure. */
    private static Tune tune(String structure) {
        return Text.read(structure).tunes().get(0);
    }

    /** The columns of a tune with pitch targets go through the packers of the
     *  tools, with the rows that DTX3 needs, and come back. The tunes are two
     *  of YMXS and random ones. */
    @Test
    void aFileOfEachFormatHasThePitches() {
        int plays = 0;
        for (int seed = 0; seed < 60; seed++) {
            Dice d = new Dice(seed);
            Tune tune = randomTune(d);
            if (seed < 2) {
                tune = tune(List.of(PITCH, VIBRATO).get(seed));
            }
            for (String format : List.of("-dtx3", "-dtx7")) {
                org.ymxr.Tune.Variant variant = Ymxs.Packing.variant(List.of(format));
                Padding.Padded padded = Padding.toUnit(tune, variant.unit(), new Report());
                Schema.Made made;
                try {
                    made = Schema.of(padded);
                } catch (IllegalArgumentException wrong) {
                    assertTrue(seed >= 2, String.valueOf(wrong.getMessage()));
                    continue;
                }
                if (!Columns.pitches(made.columns().effects)) {
                    continue;
                }
                byte[] file = org.ymxr.Tune.write(made.columns(), made.sources(), made.rate(),
                        variant.unit(), 1, org.ymxr.Tune.CHOOSE,
                        org.ymxr.Tune.packers(variant, false, 0), new Report(),
                        tune.metadata().title())
                        .file();
                TuneFile read = TuneFile.read(file);
                assertEquals(org.ymxr.Tune.version(made.columns().effects), read.version());
                assertEquals(made.columns().pitch, read.pitch());
                new Both(d, padded.tune(), file).play();
                plays++;
            }
        }
        assertTrue(plays >= 30, plays + " files");
    }
}
