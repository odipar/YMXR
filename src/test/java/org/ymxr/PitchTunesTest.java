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
     *  the buzzer and for a volume, and its detunes. */
    private static final class Made {
        final List<Source> sources = new ArrayList<>();
        final List<Detune> detunes = new ArrayList<>();
        final List<Integer> tones = new ArrayList<>();
        final List<Integer> buzzers = new ArrayList<>();
        final List<Integer> volumes = new ArrayList<>();

        /** Adds a source, and its number to the list. */
        void add(List<Integer> to, Table<List<Integer>> table) {
            sources.add(new Source("source " + (sources.size() + 1), table));
            to.add(sources.size());
        }
    }

    /** A tune in which the timers start sources on pitch targets and on
     *  volumes, and copy from frame on the tones, and change them. */
    private static Tune randomTune(Dice d) {
        Scale tones = new Scale(((1000 + d.below(3000)) << 16) + d.below(65536),
                128 << d.below(8));
        Scale buzzer = new Scale(((100 + d.below(32000)) << 16) + d.below(65536),
                128 << d.below(8));
        Made made = new Made();
        randomDetunes(d, made.detunes);
        randomSources(d, made);
        List<List<Target>> targets = d.of(TARGETS);
        int size = 1 + d.below(24);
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
                if (d.one(3)) {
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
        return new Tune("random", "", "PitchTunesTest", 50, made.sources,
                List.of(PitchesTest.HALF, PitchesTest.THIRD),
                repeat < size ? Tunes.repeating(rows, repeat) : Tunes.once(rows), "", "",
                Optional.of(tones), Optional.of(buzzer), made.detunes);
    }

    /** Adds 1 to 6 detunes of 16 levels. Most of them have the levels in one
     *  order. */
    private static void randomDetunes(Dice d, List<Detune> detunes) {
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
    }

    /** Adds the sources. */
    private static void randomSources(Dice d, Made made) {
        int size = 1 + d.below(3);
        for (int i = 0; i < size; i++) {
            int rows = randomSize(d);
            int most = 1 + d.below(16);
            made.add(made.tones, Tunes.repeating(Stream.generate(() -> List.of(d.below(most)))
                    .limit(rows).toList(), 0));
        }
        size = 1 + d.below(2);
        for (int i = 0; i < size; i++) {
            int rows = randomSize(d);
            int most = 1 + d.below(8);
            made.add(made.buzzers, Tunes.repeating(
                    Stream.generate(() -> List.of(d.below(most), 8 + d.below(8)))
                            .limit(rows).toList(), 0));
        }
        for (boolean once : new boolean[] {false, true}) {
            List<List<Integer>> rows = Stream.generate(() -> List.of(d.below(16)))
                    .limit(2 + d.below(6)).toList();
            made.add(made.volumes, once ? Tunes.once(rows) : Tunes.repeating(rows, 0));
        }
    }

    private static int randomSize(Dice d) {
        return d.one(5) ? 1 : 1 + d.below(d.of(List.of(4, 12, 64)));
    }

    /** The fields of a change. */
    private static final class Fields {
        boolean rate;
        int count;
        Map<Register, Integer> mapping = Map.of();
        Optional<Cut> cut = Optional.empty();
        OptionalInt note = OptionalInt.empty();
        OptionalInt detune = OptionalInt.empty();
        boolean timerReset;
        boolean placeReset;

        Change change() {
            return new Change(rate ? Optional.of(Prescaler.BY_10) : Optional.empty(),
                    count == 0 ? OptionalInt.empty() : OptionalInt.of(count), mapping, cut,
                    note, detune, timerReset, placeReset);
        }
    }

    /** An operation for a timer that keeps these values. A start has a value
     *  that the timer does not keep yet, and leaves out some of the others.
     *  {@code volume} is the register of the timer for a volume. */
    private static Operation randomOperation(Dice d, Made made, Tunes.Kept kept,
                                             List<Target> targets, Register volume) {
        int note = 1500 + d.below(8000);
        int detune = 1 + d.below(made.detunes.size());
        if (kept.note().isPresent() && !d.one(3)) {
            note = Math.min(9500, Math.max(1500,
                    kept.note().getAsInt() + d.below(41) - 20));
        }
        int count = 50 + d.below(100);
        Fields change = new Fields();
        int thrown = d.below(10);
        if (thrown < 5) {
            Target target = Tunes.setting(volume);
            int source = d.of(made.volumes);
            boolean deferred = false;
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
            } else if (!targets.isEmpty() && targets.get(0) instanceof PitchTone tone
                    && d.one(3)) {
                source = Tunes.FRAME;
                target = new SetTone(tone.voice(), false);
                change.mapping = Map.of(Chip.coarse(tone.voice()), Tunes.IDENTITY);
            } else {
                deferred = d.one(6);
                if (d.one(4)) {
                    change.mapping = Map.of(volume, d.below(3));
                }
                if (d.one(4)) {
                    change.cut = Optional.of(new Cut(0, d.below(2)));
                }
            }
            if (kept.prescaler().isEmpty() || !d.one(3)) {
                change.rate = true;
                change.count = count;
            }
            change.timerReset = d.one(2);
            change.placeReset = !d.one(4);
            boolean leaves = kept.target().equals(Optional.of(target)) && d.one(2);
            return new Start(source, leaves ? Optional.empty() : Optional.of(target), deferred,
                    change.change());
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
                change.count = count;
                change.placeReset = d.one(3);
                if (d.one(4)) {
                    change.mapping = Map.of(Register.R1, 1);
                }
                if (d.one(6)) {
                    change.cut = Optional.of(new Cut(0, 0));
                }
            }
        }
        return change.change();
    }

    /**
     * The effects of a tune on the pitch targets as YMXS defines them (YMXS,
     * SPEC.md 3.10): for each timer the source that runs, or null, its place,
     * and the kept values. {@code copies} has the first register of a tone
     * that copy from frame writes, or -1.
     */
    private static final class TunePlayer {

        private final Tune tune;
        private final List<Row> rows;
        private final Map<Target, int[]> periods = new HashMap<>();
        private int at;

        final Tunes.Kept[] kept = new Tunes.Kept[4];
        final @Nullable Source[] source = new Source[4];
        final int[] place = new int[4];
        final int[] copies = {-1, -1, -1, -1};

        /** Whether the last row starts a pitch source or resets its place. The
         *  effect then writes a period at the frame. */
        final boolean[] writes = new boolean[4];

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

        /** Plays the operations of the next row, and returns it. */
        Row row() {
            Row row = rows.get(at);
            Arrays.fill(writes, false);
            for (Map.Entry<Timer, Operation> one : Tunes.operations(row).entrySet()) {
                int x = one.getKey().ordinal();
                kept[x] = kept[x].after(one.getValue());
                switch (one.getValue()) {
                    case Stop ignored -> restore(x);
                    case Start start -> {
                        restore(x);
                        Target on = kept[x].target().orElseThrow();
                        if (start.source() == Tunes.FRAME) {
                            copies[x] = register(x);
                        }
                        if (Tunes.isPitch(on)) {
                            Source next = tune.sources().get(start.source() - 1);
                            source[x] = next;
                            writes[x] = true;
                            place[x] %= Tunes.size(next);
                        }
                        if (start.change().placeReset()) {
                            place[x] = 0;
                        }
                    }
                    case Change change -> {
                        if (change.placeReset() && source[x] != null) {
                            place[x] = 0;
                            writes[x] = true;
                        }
                    }
                }
            }
            at++;
            if (at == rows.size()) {
                at = tune.table().repeat().orElse(at);
            }
            return row;
        }

        /** Ends the effect of a timer. */
        void restore(int x) {
            source[x] = null;
            copies[x] = -1;
        }

        /** The first register of the target of a timer. */
        int register(int x) {
            return Chip.number(Tunes.registers(kept[x].target().orElseThrow()).get(0));
        }

        /** Whether a source of this timer runs on the target. */
        boolean plays(int x, Target target) {
            return source[x] != null && kept[x].target().equals(Optional.of(target));
        }

        /** The row that is {@code back} rows before the place of the timer: its
         *  level, and for the buzzer its shape. */
        List<Integer> level(int x, int back) {
            List<List<Integer>> list = Objects.requireNonNull(source[x]).table().rows();
            return list.get((place[x] + list.size() - back) % list.size());
        }

        /** The period of that row. */
        int period(int x, int back) {
            Detune detune = tune.detunes().get(kept[x].detune().orElseThrow() - 1);
            int entry = kept[x].note().orElseThrow() + detune.entries().get(level(x, back).get(0));
            return Objects.requireNonNull(periods.get(kept[x].target().orElseThrow()))[entry];
        }
    }

    /**
     * Reads a tune file as the player does (SPEC.md 1.14, 3.7, 4.3). It reads
     * the pitch block from the bytes of the file. For each effect it has the
     * target, the source, or 0, the place and the periods of the levels, whose
     * high bytes stay as they are in a row without the coarse bit.
     */
    private static final class FilePlayer {

        private final byte[] file;
        private final TuneFile read;
        private final byte[][] column;
        private final byte[][] rows;
        private final int pitch;
        private int at;

        final int[] target = new int[4];
        final int[] source = new int[4];
        private final int[] place = new int[4];
        private final int[] pair = new int[4];
        private final int[][] low = {{}, {}, {}, {}};
        private final int[][] high = {{}, {}, {}, {}};

        /** The registers of the chip, and the values that the rows last set
         *  (SPEC.md 3.1.7). */
        final int[] registers = new int[14];
        private final int[] frame = new int[14];

        /** The effects that write a period in the last row. */
        final boolean[] writes = new boolean[4];

        FilePlayer(byte[] file) {
            this.file = file;
            this.read = TuneFile.read(file);
            this.column = Columns.of(read.table());
            this.rows = read.sources().stream().map(one -> one.column(0)).toArray(byte[][]::new);
            this.pitch = org.ymxr.Tune.getLong(file, 28);
        }

        private int word(int offset) {
            return org.ymxr.Tune.getWord(file, offset);
        }

        /** The value of a column in the row that is next. */
        private int column(int c) {
            return column[c][at] & 0xFF;
        }

        /** Whether the table has this column and the row sets it. */
        private boolean sets(int c) {
            return c >= 0 && column(c) >= 0x80;
        }

        /** Whether effect {@code i} is copy from frame on register {@code n} of
         *  a tone. */
        private boolean copies(int i, int n) {
            return read.copies() && source[i] == read.sources().size() + 1 && n < 6
                    && target[i] == Tunes.number(new SetTone(Voice.values()[n / 2], false));
        }

        private boolean copies(int n) {
            return IntStream.range(0, 4).anyMatch(i -> copies(i, n));
        }

        /** The bits of the row that is {@code back} rows before the place of
         *  the effect, and its level. */
        private int value(int i, int back) {
            byte[] values = rows[source[i] - 1];
            return values[(place[i] + values.length - back) % values.length] & 0x7F;
        }

        private int level(int i, int back) {
            return target[i] == 34 ? value(i, back) >> 4 : value(i, back);
        }

        /** Writes the period of the row that is {@code back} rows before the
         *  place. If {@code all} is false, it is a tick: it leaves out a level
         *  equal to the one before it, and a high byte equal to that of the
         *  level before it. */
        private void write(int i, int back, boolean all) {
            int level = level(i, back);
            int last = level(i, back + 1);
            int register = new int[] {0, 2, 4, 11}[target[i] - 31];
            if (all || level != last || target[i] == 34) {
                registers[register] = low[i][level];
            }
            if (all || high[i][level] != high[i][last]) {
                registers[register + 1] = high[i][level];
            }
            if (!all && target[i] == 34) {
                registers[13] = value(i, back) & 15;
            }
        }

        /** Reads the note and the detune of the row, and sets the periods of
         *  the levels. */
        private void fill(int i, int number, int note, boolean coarse) {
            int scale = target[i] == 34 ? pitch + 8 : pitch;
            int[] periods = Tunes.periods(new Scale(org.ymxr.Tune.getLong(file, scale),
                    word(scale + 6)), word(scale + 4));
            int list = pitch + word(pair[i] + 4);
            assertTrue(number < word(pair[i] + 6), () -> "row " + at + " selects detune " + number
                    + " of effect " + i + ", and its list has " + word(pair[i] + 6));
            int here = 2 * note;
            int detune = list + word(list + 2 * number);
            int levels = file[pair[i] + 3];
            int[] fine = new int[levels];
            int[] rough = new int[levels];
            for (int level = levels - 1; level >= 0; level--) {
                here = here + word(detune) & 0xFFFF;
                detune += 2;
                int period = periods[here / 2];
                fine[level] = period & 0xFF;
                rough[level] = period >> 8;
                if (!coarse && high[i][level] != period >> 8) {
                    fail("row " + at + " changes the high byte of level " + level + " on effect "
                            + i + " without the coarse bit");
                }
            }
            low[i] = fine;
            high[i] = rough;
        }

        /** Plays the next row of the file: the effects, the registers and the
         *  restores of the claim list. */
        void row() {
            int effects = read.effects();
            int pitches = Columns.pitch(effects);
            Arrays.fill(writes, false);
            for (int i = 0; i < 4; i++) {
                int control = column(16 + 4 * i);
                int start = column(15 + 4 * i);
                int set = column(pitches + 4 + i);
                if (sets(14 + 4 * i)) {
                    target[i] = column(14 + 4 * i) & 0x7F;
                }
                if (start == 0x80) {
                    source[i] = 0;
                }
                boolean starts = start > 0x80;
                if (starts) {
                    source[i] = start & 0x7F;
                    pair[i] = 0;
                } else if (target[i] >= 31) {
                    assertFalse(sets(Columns.mapping(effects, i)) || sets(Columns.cut(effects, i)),
                            "row " + at + " sets the mapping or the cut of effect " + i
                                    + ", whose last source is on a pitch target");
                }
                boolean runs = source[i] != 0 && target[i] >= 31;
                assertTrue(set >= 0x80 ? runs : !starts || !runs,
                        "row " + at + ": the set bit of effect " + i);
                if (!runs) {
                    continue;
                }
                if (starts) {
                    pair[i] = pair(i);
                    place[i] %= rows[source[i] - 1].length;
                }
                if (control >= 0x80 && (control & Columns.PLACE_RESET) != 0) {
                    place[i] = 0;
                    writes[i] = true;
                }
                if (set >= 0x80) {
                    boolean coarse = (set & 0x40) != 0;
                    assertTrue(coarse || !starts, "row " + at + " starts a source on effect " + i
                            + " without the coarse bit");
                    fill(i, column(pitches + i), (set & 0x3F) << 8 | column(pitches + 8 + i),
                            coarse);
                    writes[i] |= coarse;
                }
                if (writes[i]) {
                    write(i, 1, true);
                }
            }
            registers();
            for (Claims.Entry one : read.claims().entries()) {
                if (one.row() == at && one.restore()) {
                    source[one.effect()] = 0;
                }
            }
            at++;
            if (at == read.table().rows()) {
                at = read.table().repeat();
            }
        }

        /** The pair that the effect starts. */
        private int pair(int i) {
            for (int n = 0; n < word(pitch + 16); n++) {
                int found = pitch + Pitch.HEAD + Pitch.PAIR * n;
                if (file[found] == i && file[found + 1] == source[i]
                        && file[found + 2] == target[i] - 31) {
                    return found;
                }
            }
            return fail("row " + at + " starts source " + source[i] + " on target " + target[i]
                    + ", which is no pair of effect " + i);
        }

        /** Writes the registers that the row sets, and the periods of the
         *  voices that it syncs (SPEC.md 1.12). */
        private void registers() {
            for (int c = 0; c < 14; c++) {
                int value = column(c);
                boolean sets = value >= 0x80;
                if (c < 13 && Columns.BESIDE_COLUMN[c] >= 0) {
                    sets = value != 0
                            || (column(Columns.BESIDE_COLUMN[c]) & Columns.BESIDE_BIT[c]) != 0;
                } else {
                    value &= Chip.most(Chip.register(c));
                }
                if (sets) {
                    frame[c] = value;
                    registers[c] = copies(c) ? registers[c] : value;
                }
            }
            for (int v = 0; v < 3; v++) {
                if ((column(1 + 2 * v) & Columns.SYNC) == 0) {
                    continue;
                }
                for (int i = 0; i < 4; i++) {
                    assertFalse(source[i] != 0 && target[i] == 31 + v, "row " + at
                            + " syncs voice " + v + ", whose period effect " + i + " writes");
                }
                if (!copies(2 * v)) {
                    System.arraycopy(frame, 2 * v, registers, 2 * v, 2);
                }
            }
        }

        /** Plays a tick of effect {@code i}. */
        void tick(int i) {
            for (int n = 0; n < 6; n += 2) {
                if (copies(i, n)) {
                    System.arraycopy(frame, n, registers, n, 2);
                    return;
                }
            }
            write(i, 0, false);
            place[i] = (place[i] + 1) % rows[source[i] - 1].length;
        }
    }

    /**
     * Plays a tune and its file in the first pass and in two more, with a
     * random number of ticks after each row. After each tick the registers
     * have the period of the tune. After a change without the coarse bit that
     * is from the first tick on whose row has another level than the row
     * before it (YMXS, SPEC.md 3.10.6).
     *
     * <p>A register that no source writes has the value of the last row or
     * tick. That is not compared after a row that sets it while a source runs,
     * because the file leaves the register out.
     *
     * <p>The file must also follow the rules of ymxr-check (SPEC.md 6.2).
     */
    private static final class Both {

        private final Dice d;
        private final Tune tune;
        private final TunePlayer want;
        private final FilePlayer got;
        private final int[] registers = new int[14];
        private final int[] last = new int[14];
        private final boolean[] known = new boolean[14];
        private final boolean[] late = new boolean[14];

        Both(Dice d, Tune tune, byte[] file) {
            this.d = d;
            this.tune = tune;
            this.want = new TunePlayer(tune);
            this.got = new FilePlayer(file);
        }

        void play() {
            assertEquals(List.of(), Check.places(got.read), "the check of the file");
            int size = Tunes.size(tune.table());
            int frames = size + 2 * (size - tune.table().repeat().orElse(size));
            for (int frame = 0; frame < frames; frame++) {
                Row row = want.row();
                got.row();
                effects(frame, row);
                rows(row);
                for (int n = 0; n < 14; n++) {
                    if (known[n]) {
                        assertEquals(registers[n], got.registers[n], "frame " + frame + ": R" + n);
                    }
                }
                for (Timer timer : row.restores()) {
                    want.restore(timer.ordinal());
                }
                int ticks = d.below(4) * d.below(20);
                for (int tick = 0; tick < ticks; tick++) {
                    tick(frame, d.below(4));
                }
            }
        }

        private static int effect(int x) {
            return Schema.effect(Timer.values()[x]);
        }

        private void set(int n, int fine, int coarse) {
            registers[n] = fine;
            registers[n + 1] = coarse;
            known[n] = true;
            known[n + 1] = true;
        }

        private void unknown(int n) {
            known[n] = false;
            known[n + 1] = false;
        }

        /** The periods that the effects write at the frame. */
        private void effects(int frame, Row row) {
            for (int x = 0; x < 4; x++) {
                int i = effect(x);
                boolean runs = want.source[x] != null;
                assertTrue(runs == (got.source[i] != 0 && got.target[i] >= 31)
                        || row.restores().contains(Timer.values()[x]), "frame " + frame
                        + ": the pitch source of Timer " + Timer.values()[x]
                        + " runs in one of the two");
                if (!runs) {
                    continue;
                }
                int n = want.register(x);
                int period = want.period(x, 1);
                if (want.writes[x] || got.writes[i]) {
                    set(n, period & 0xFF, period >> 8);
                    late[n] = false;
                } else if (registers[n] != (period & 0xFF)) {
                    late[n] = true;
                    unknown(n);
                }
            }
        }

        /** The registers and the syncs of the row. */
        private void rows(Row row) {
            for (Map.Entry<Register, Integer> one : Tunes.registers(row).entrySet()) {
                int n = Chip.number(one.getKey());
                last[n] = one.getValue();
                if (n < 6 && Arrays.stream(want.copies).anyMatch(copy -> copy == (n & ~1))) {
                    continue;
                }
                registers[n] = one.getValue();
                known[n] = true;
                for (Timer timer : Timer.values()) {
                    int x = timer.ordinal();
                    if (want.source[x] != null && !row.restores().contains(timer)
                            && Tunes.registers(want.kept[x].target().orElseThrow())
                                    .contains(one.getKey())) {
                        known[n] = n == 13;
                    }
                }
            }
            for (Voice voice : row.syncs()) {
                int n = 2 * voice.ordinal();
                if (IntStream.range(0, 4).noneMatch(x -> want.copies[x] == n
                        || want.plays(x, new PitchTone(voice)))) {
                    set(n, last[n], last[n + 1]);
                }
            }
        }

        /** Plays a tick of timer {@code x} in both. */
        private void tick(int frame, int x) {
            int copy = want.copies[x];
            if (copy >= 0) {
                got.tick(effect(x));
                set(copy, last[copy], last[copy + 1]);
                assertEquals(List.of(last[copy], last[copy + 1]),
                        List.of(got.registers[copy], got.registers[copy + 1]),
                        "frame " + frame + ": copy from frame");
            }
            Source source = want.source[x];
            if (source == null) {
                return;
            }
            int period = want.period(x, 0);
            List<Integer> row = want.level(x, 0);
            boolean moves = !row.get(0).equals(want.level(x, 1).get(0));
            got.tick(effect(x));
            want.place[x] = (want.place[x] + 1) % Tunes.size(source);
            int n = want.register(x);
            set(n, period & 0xFF, period >> 8);
            int now = got.registers[n] | got.registers[n + 1] << 8;
            if (now != period) {
                assertTrue(late[n] && !moves, "frame " + frame + ": a tick of Timer "
                        + Timer.values()[x] + " writes the period " + now + ", and it is "
                        + period);
                unknown(n);
            } else {
                late[n] = false;
            }
            if (n == 11) {
                registers[13] = row.get(1);
                known[13] = true;
                assertEquals(row.get(1), got.registers[13], "frame " + frame + ": the shape");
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
    private static final long RANDOM_SUM = 0xdd8d0199L;

    /** The files of random tunes play the periods of the tunes. */
    @Test
    void theFileOfARandomTuneHasItsPeriods() {
        CRC32 sum = new CRC32();
        int plays = 0;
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
                byte[] file = PitchesTest.file(made);
                try {
                    new Both(d, tune, file).play();
                } catch (AssertionError wrong) {
                    throw new AssertionError("tune " + seed + ": " + wrong.getMessage(), wrong);
                }
            }
        }
        assertTrue(plays >= 1000, plays + " of the tunes have a pitch source");
        assertEquals(RANDOM_SUM, sum.getValue(), "the sum of the tunes in Go");
    }

    /** The pitch tune of the kit must play the two tables of YMXS, SPEC.md
     *  3.10.8: the registers of Timer A at frame 0 and at the four ticks after
     *  it, and those of Timer C at frame 2 and at two ticks. */
    @Test
    void thePitchTuneOfTheKitPlaysItsTables() {
        FilePlayer player = new FilePlayer(PitchesTest.file(Schema.of(tune(PITCH))));
        player.row();
        assertEquals("[222, 1]", registers(player, 0, 2), "frame 0");
        for (int low : new int[] {231, 222, 213, 222}) {
            player.tick(Schema.effect(Timer.A));
            assertEquals("[" + low + ", 1]", registers(player, 0, 2), "a tick of Timer A");
        }
        player.row();
        player.row();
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
                        org.ymxr.Tune.packers(variant, false, 0), new Report(), tune.title())
                        .file();
                TuneFile read = TuneFile.read(file);
                assertEquals(17, read.version());
                assertEquals(made.columns().pitch, read.pitch());
                new Both(d, padded.tune(), file).play();
                plays++;
            }
        }
        assertTrue(plays >= 30, plays + " files");
    }
}
