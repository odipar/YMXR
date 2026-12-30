package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.ymxs.Chip;
import org.ymxs.YMXS.Cut;
import org.ymxr.Version12.Effect;
import org.ymxr.Version12.Mapping;
import org.ymxr.Version12.OneConnection;
import org.ymxr.Version12.Pair;
import org.ymxr.Version12.Part;
import org.ymxr.Version12.Recut;
import org.ymxs.YMXS.Register;
import org.ymxr.Version12.Remap;
import org.ymxr.Version12.Retune;
import org.ymxr.Version12.Row;
import org.ymxs.YMXS.SetTone;
import org.ymxr.Version12.Single;
import org.ymxr.Version12.Start;
import org.ymxs.YMXS.Timer;
import org.ymxr.Version12.Timing;
import org.ymxr.Version12.Transformation;
import org.ymxr.Version12.Two;
import org.ymxr.Version12.TwoConnection;
import org.ymxs.YMXS.Voice;

/**
 * Checks that the converter still writes the conformance kit. Every tune in
 * {@code doc/conformance/tunes} comes from the dump in its row of SOURCES.md,
 * with the options there, or from a method that builds it. Every reference is
 * the record that the reader makes of the tune (SPEC.md 7). This test makes
 * them all again, so it fails if a change in the converter or the reader
 * changes a byte of the kit. It writes files that are missing beside the kit.
 */
final class ConformanceTest {

    static final Path KIT = Path.of("doc", "conformance");
    static final Path TUNES = KIT.resolve("tunes");

    /** A tune of the kit: its dump in {@code ym/test} with the options, or
     *  the method that builds it. */
    record Fixture(String name, @Nullable String dump, List<String> options,
                   @Nullable Supplier<Tune.Written> built) {

        static Fixture of(String name, String dump, String options) {
            return new Fixture(name, dump, options.isEmpty() ? List.of() : List.of(options.split(" ")),
                    null);
        }

        static Fixture built(String name, String builder, Supplier<Tune.Written> built) {
            return new Fixture(name, builder, List.of(), built);
        }
    }

    /** The version in {@code wrong-version}, one higher than the reader knows
     *  (SPEC.md 3.3.5). */
    static final int WRONG_VERSION = Tune.PITCH_CUT + 1;

    /** The rows of SOURCES.md, one for each tune. */
    static final List<Fixture> FIXTURES = List.of(
            Fixture.of("chambers", "Chambers of Shaolin 5 - you blew it!.ym", "-dtx3"),
            Fixture.of("circus", "Circus Attractions  2.ym", "-dtx3"),
            Fixture.of("plays-once", "Circus Attractions  2.ym", "-dtx3 -r"),
            Fixture.of("turrican", "Turrican - world 4-3.ym", "-dtx3"),
            Fixture.of("turrican-2", "Turrican 2 - world completed 1.ym", "-dtx3"),
            Fixture.of("turrican-2-dtx7", "Turrican 2 - world completed 1.ym", "-dtx7"),
            Fixture.of("synergy", "Synergy Credits.ym", "-dtx3"),
            Fixture.of("preempt", "Digidrum preempt, built.ym", "-dtx3"),
            Fixture.of("retune", "Retrigger retune, built.ym", "-dtx3"),
            Fixture.built("fine-zero", "`BuiltTunes.fineZero`", BuiltTunes::fineZero),
            Fixture.built("four-timers", "`BuiltTunes.fourTimers`", BuiltTunes::fourTimers),
            Fixture.built("voices", "`BuiltTunes.voices`", BuiltTunes::voices),
            Fixture.built("envelope", "`BuiltTunes.envelope`", BuiltTunes::envelope),
            Fixture.built("counted", "`BuiltTunes.counted`", BuiltTunes::counted),
            Fixture.built("envelope-counted", "`BuiltTunes.envelopeCounted`",
                    BuiltTunes::envelopeCounted),
            Fixture.built("deferred", "`BuiltTunes.deferred`", BuiltTunes::deferred),
            Fixture.built("mapped", "`ConformanceTest.mapped`", () -> schema(mapped())),
            Fixture.built("cut", "`ConformanceTest.cut`", () -> schema(cut())),
            Fixture.built("cuts", "`ConformanceTest.cuts`", () -> schema(cuts())),
            Fixture.built("copy-from-frame", "`CopyTest.tune`", () -> schema(CopyTest.tune())),
            Fixture.built("sync", "`SyncTest.tune`", () -> schema(SyncTest.tune())),
            Fixture.built("sync-targets", "`SyncTest.targets`", () -> schema(SyncTest.targets())),
            Fixture.built("sync-volume", "`SyncTest.volume`", () -> schema(SyncTest.volume())),
            Fixture.built("sync-even", "`SyncTest.lengths`", () -> schema(SyncTest.lengths())),
            Fixture.built("sync-heads", "`SyncTest.ticks`", () -> schema(SyncTest.ticks())),
            Fixture.built("sync-copies", "`SyncTest.copies`", () -> schema(SyncTest.copies())),
            Fixture.built("sync-starts", "`SyncTest.starts`", () -> schema(SyncTest.starts())),
            Fixture.built("sync-start-copies", "`SyncTest.startCopies`",
                    () -> schema(SyncTest.startCopies())),
            Fixture.built("claims", "`ClaimsTest.tune`", () -> schema(ClaimsTest.tune())),
            Fixture.built("pitch", "`BuiltTunes.pitch`", BuiltTunes::pitch),
            Fixture.built("pitch-cut", "`BuiltTunes.pitchCut`", BuiltTunes::pitchCut),
            Fixture.built("pitch-deferred", "`BuiltTunes.pitchDeferred`",
                    BuiltTunes::pitchDeferred),
            Fixture.built("wrong-version", "`ConformanceTest.wrongVersion`", () -> wrongVersion()));

    /** chambers with another version in its header, for which a reader must
     *  report an error (R6.1). */
    static Tune.Written wrongVersion() {
        try {
            byte[] dump = Files.readAllBytes(Path.of("ym", "test", "Chambers of Shaolin 5 - you blew it!.ym"));
            Tune.Written it = YmToYmxr.convert(dump, List.of("-dtx3"), new Report()).written();
            byte[] file = it.file().clone();
            Tune.putWord(file, 4, WRONG_VERSION);
            return it.withFile(file);
        } catch (IOException failed) {
            throw new IllegalStateException(failed);
        }
    }

    /** A YMXS structure as {@code ymxs-to-ymxr} writes it, with the padding
     *  for the default unit, the columns of the schema (doc/ymxs.md), the
     *  ring that the writer chooses, and the title as the name (tools.md 7).
     */
    static Tune.Written schema(Version12.Tune tune) {
        return schema(Version12.read(tune));
    }

    /** The same for a tune of version 13. */
    static Tune.Written schema(org.ymxs.YMXS.Tune tune) {
        Report report = new Report();
        Schema.Made made = Schema.of(Padding.toUnit(tune, YmToYmxr.UNIT, report));
        return Tune.write(made.columns(), made.sources(), made.rate(), YmToYmxr.UNIT,
                Tune.CHOOSE, Tune.packers(), report, tune.metadata().title());
    }

    /**
     * The volume table Vn, with sixteen entries and entry k = floor(k * n /
     * 15) (YMXS, SPEC.md 3.6.5).
     */
    private static Transformation volume(int n) {
        List<Integer> entries = new ArrayList<>();
        for (int k = 0; k < 16; k++) {
            entries.add(k * n / 15);
        }
        return new Transformation("V" + n, entries);
    }

    /**
     * A table from keys of a whole byte to volumes, with entry k = floor(k /
     * 17), or 15 minus that if {@code down} is set.
     */
    private static Transformation steps(boolean down) {
        List<Integer> entries = new ArrayList<>();
        for (int k = 0; k < 256; k++) {
            entries.add(down ? 15 - k / 17 : k / 17);
        }
        return new Transformation(down ? "steps down" : "steps", entries);
    }

    /** A start of {@code source} on {@code register} with both resets. */
    private static Start start(Register register, Single source, int by, int count,
                               Mapping mapping) {
        return Version12.start(new OneConnection(Version12.setting(register), source),
                new Timing(Chip.prescaler(by), count, true, true), false, mapping);
    }

    /**
     * The rows of {@link #mapped} in which something happens: the start of
     * the fall, the remap while the next start waits, the later start with
     * the kept mapping, and the repeat row.
     */
    static final int FALL = 6;
    static final int PENDING = 10;
    static final int UNSET = 20;
    static final int REPEAT = 32;

    /**
     * The tune with mappings of the kit, in version 10 (SPEC.md 1.10, 3.4).
     * It is converted with the schema, as the tools do with a YMXS structure.
     *
     * <ul>
     * <li>Timer A fades a loop on setR8 through volume tables that become
     *     quieter.
     * <li>Timer B starts a fall and then a deferred square, and remaps the
     *     fall while the square waits with its first mapping. A later start
     *     uses the mapping of the remap, which is the kept one.
     * <li>Timer C has a remap before it starts setToneC, and later returns to
     *     the identity.
     * <li>Timer D runs a counted source with keys of a whole byte through two
     *     volume tables.
     * </ul>
     *
     * <p>The repeat row restarts A, B and C, and retunes D, which keeps its
     * mapping.
     */
    static Version12.Tune mapped() {
        Single pulse = Version12.repeating("pulse", List.of(15, 12, 9, 6), 0);
        Single square = Version12.repeating("square 15", List.of(15, 0), 0);
        List<Integer> falling = new ArrayList<>();
        List<Integer> keys = new ArrayList<>();
        for (int r = 0; r < 16; r++) {
            falling.add(15 - r);
            keys.add(r * 17);
        }
        Single fall = Version12.once("fall", falling);
        Single ramp = Version12.repeating("ramp", keys, 0);
        Pair arpeggio = new Pair("arpeggio", Version12.repeating(
                List.of(new Two(0x00, 2), new Two(0x80, 1), new Two(0x40, 1)), 0));
        List<Integer> raised = new ArrayList<>();
        for (int k = 0; k < 16; k++) {
            raised.add(Math.min(k + 1, 15));
        }
        Mapping up = Version12.mapping(Version12.IDENTITY, new Transformation("coarse up", raised));
        Start tone = Version12.start(new TwoConnection(new SetTone(Voice.C, false), arpeggio),
                new Timing(Chip.prescaler(200), 100, true, true), false, up);
        Start fading = start(Register.R8, pulse, 50, 100, Version12.mapping(volume(15)));
        Start loud = start(Register.R9, square, 50, 140, Version12.mapping(volume(10)));
        Start sweep = start(Register.R10, ramp, 200, 192, Version12.mapping(steps(false)));
        List<Map<Timer, Effect>> effects = new ArrayList<>();
        for (int r = 0; r < 48; r++) {
            effects.add(new EnumMap<>(Timer.class));
        }
        int[] fade = {12, 9, 6, 3, 0};
        for (int pass : new int[] {0, 30}) {
            for (int s = 0; s < fade.length; s++) {
                effects.get(pass + 4 + 2 * s).put(Timer.A,
                        new Remap(Version12.mapping(volume(fade[s]))));
            }
            effects.get(pass + 14).put(Timer.A, new Remap(Version12.NO_PARTS));
        }
        for (int r : new int[] {0, REPEAT}) {
            effects.get(r).put(Timer.A, fading);
            effects.get(r).put(Timer.B, loud);
        }
        effects.get(0).put(Timer.D, sweep);
        effects.get(2).put(Timer.C, new Remap(up));
        effects.get(4).put(Timer.C, tone);
        effects.get(FALL).put(Timer.B, start(Register.R9, fall, 200, 150,
                Version12.mapping(volume(5))));
        effects.get(8).put(Timer.B, Version12.start(new OneConnection(Version12.setting(Register.R9),
                square), new Timing(Chip.prescaler(50), 140, false, true), true,
                Version12.mapping(volume(10))));
        effects.get(PENDING).put(Timer.B, new Remap(Version12.mapping(volume(12))));
        effects.get(UNSET).put(Timer.B, start(Register.R9, square, 50, 140,
                Version12.mapping(volume(12))));
        effects.get(16).put(Timer.D, new Remap(Version12.mapping(steps(true))));
        effects.get(20).put(Timer.C, Version12.STOP);
        effects.get(REPEAT).put(Timer.C, tone);
        effects.get(REPEAT).put(Timer.D,
                new Retune(new Timing(Chip.prescaler(200), 160, false, false)));
        effects.get(36).put(Timer.B, new Remap(Version12.mapping(volume(12))));
        effects.get(38).put(Timer.C, new Remap(Version12.NO_PARTS));
        effects.get(40).put(Timer.D, new Remap(Version12.mapping(steps(false))));
        effects.get(44).put(Timer.B, new Remap(Version12.mapping(volume(5))));
        effects.get(44).put(Timer.C, Version12.STOP);
        // the tones of the three voices, where the period of voice C is that
        // in the first row of the arpeggio
        Map<Register, Integer> first = Map.of(Register.R0, 0x1C, Register.R1, 1,
                Register.R2, 0x7D, Register.R3, 1, Register.R4, 0x00, Register.R5, 2,
                Register.R7, 0x38);
        List<Row> rows = new ArrayList<>();
        for (int r = 0; r < effects.size(); r++) {
            rows.add(new Row(r == 0 ? first : Map.of(), effects.get(r), Set.of(), Map.of()));
        }
        return new Version12.Tune("mapped", "", "ConformanceTest", 50,
                Version12.repeating(rows, REPEAT));
    }

    /**
     * The window of doc/tunes/cut.json in YMXS (SPEC.md 3.7.4 there). A
     * triangle of 32 rows on setR8 starts with the cut of rows 0 to 15.
     * Recuts move this window two rows in each frame up to rows 16 to 31, and
     * then make it smaller, to 16 to 23 and to 20 to 23. The last row stops
     * it.
     */
    static Version12.Tune cut() {
        List<Integer> values = new ArrayList<>();
        for (int n = 0; n < 32; n++) {
            values.add(n < 16 ? n : 31 - n);
        }
        Single triangle = Version12.repeating("triangle", values, 0);
        List<Row> rows = new ArrayList<>();
        rows.add(new Row(Map.of(Register.R7, 63), Map.of(Timer.A, new Start(
                new OneConnection(Version12.setting(Register.R8), triangle),
                new Timing(Chip.prescaler(4), 40, true, true), false, Version12.NO_PARTS,
                new Cut(0, 15))), Set.of(), Map.of()));
        int[][] windows = {{2, 17}, {4, 19}, {6, 21}, {8, 23}, {10, 25}, {12, 27}, {14, 29},
                           {16, 31}, {16, 23}, {20, 23}};
        for (int[] one : windows) {
            rows.add(new Row(Map.of(), Map.of(Timer.A, new Recut(new Cut(one[0], one[1]))), Set.of(), Map.of()));
        }
        rows.add(new Row(Map.of(Register.R8, 0), Map.of(Timer.A, Version12.STOP), Set.of(), Map.of()));
        return new Version12.Tune("cut", "", "ConformanceTest", 50,
                Version12.repeating(rows, 0));
    }

    /**
     * The cuts of cuts.json in the conformance kit of YMXS. On Timer A, a
     * wave of six rows starts with the cut 1 to 3, without its repeat row,
     * and is recut to 0 to 3, with that row. Then a falling source that plays
     * once has a deferred start with the cut 1 to 2, and is recut to 0 to 1
     * while it waits. Timer B starts the wave with all its rows. The last row
     * stops both. The timers have 164 ticks a second, and in cuts.json 6,144.
     * At that rate the deferred start switches and ends before the recut.
     */
    static Version12.Tune cuts() {
        Single wave = Version12.repeating("wave", List.of(0, 5, 10, 15, 10, 5), 0);
        Single fall = Version12.once("fall", List.of(12, 8, 4, 0));
        Timing both = new Timing(Chip.prescaler(100), 150, true, true);
        List<Map<Timer, Effect>> effects = new ArrayList<>();
        for (int r = 0; r < 5; r++) {
            effects.add(new EnumMap<>(Timer.class));
        }
        effects.get(0).put(Timer.A, new Start(new OneConnection(Version12.setting(Register.R8),
                wave), both, false, Version12.NO_PARTS, new Cut(1, 3)));
        effects.get(1).put(Timer.A, new Recut(new Cut(0, 3)));
        effects.get(1).put(Timer.B, new Start(new OneConnection(Version12.setting(Register.R9),
                wave), both, false, Version12.NO_PARTS, new Cut(0, 5)));
        effects.get(2).put(Timer.A, new Start(new OneConnection(Version12.setting(Register.R8),
                fall), new Timing(Chip.prescaler(100), 150, false, true), true,
                Version12.NO_PARTS, new Cut(1, 2)));
        effects.get(3).put(Timer.A, new Recut(new Cut(0, 1)));
        effects.get(4).put(Timer.A, Version12.STOP);
        effects.get(4).put(Timer.B, Version12.STOP);
        List<Row> rows = new ArrayList<>();
        for (int r = 0; r < effects.size(); r++) {
            rows.add(new Row(r == 0 ? Map.of(Register.R7, 63)
                    : r == 4 ? Map.of(Register.R8, 0, Register.R9, 0) : Map.of(), effects.get(r), Set.of(), Map.of()));
        }
        return new Version12.Tune("cuts", "", "ConformanceTest", 50,
                Version12.repeating(rows, 0));
    }

    /** The tune of a fixture, from its dump or from its method. */
    static Tune.Written make(Fixture f) throws IOException {
        if (f.built() != null) {
            return f.built().get();
        }
        byte[] dump = Files.readAllBytes(Path.of("ym", "test", f.dump()));
        return YmToYmxr.convert(dump, f.options(), new Report()).written();
    }

    /** The name and the author in the header of the dump, as two cells of the
     *  table. The file does not have any other credits. For a tune without a
     *  dump the cells are empty. */
    static String credit(Fixture f) throws IOException {
        if (f.built() != null) {
            return "none | none";
        }
        YmDump.Song song = YmDump.read(Files.readAllBytes(Path.of("ym", "test", f.dump())));
        return song.name() + " | " + song.author();
    }

    /** The reference: the record that the reader makes of the tune, for the
     *  number of frames in the kit. */
    static byte[] reference(byte[] tune) {
        return Trace.record(tune, -1);
    }

    /** Keeps what is written to it, and the largest number of bytes in one
     *  write. After {@code last} writes it throws an error. */
    private static final class Blocks extends ByteArrayOutputStream {

        private final int last;
        private int writes;
        private int largest;

        Blocks(int last) {
            this.last = last;
        }

        @Override
        public synchronized void write(byte[] block, int at, int length) {
            if (++writes > last) {
                throw new IllegalStateException("full");
            }
            largest = Math.max(largest, length);
            super.write(block, at, length);
        }
    }

    /** A record is written in blocks while it is made, and a write that fails
     *  is the last one. */
    @Test
    void aRecordIsWrittenInBlocks() throws IOException {
        byte[] file = Files.readAllBytes(Path.of("doc/conformance/tunes/circus.ymxr"));
        TuneFile tune = TuneFile.read(file);
        int calls = 5000;
        Blocks all = new Blocks(1000);
        Trace.trace(tune, calls, all);
        assertArrayEquals(Trace.record(file, calls), all.toByteArray());
        assertTrue(all.writes >= 3 && all.largest <= 64 << 10,
                all.size() + " bytes are " + all.writes + " writes, the largest of "
                        + all.largest + " bytes");
        Blocks one = new Blocks(1);
        assertThrows(IllegalStateException.class, () -> Trace.trace(tune, calls, one));
        assertEquals(2, one.writes);
    }

    /** The unpacked DTX0 table, which is empty for a version that is not
     *  supported. */
    static byte[] rows(byte[] tune) {
        try {
            return org.dtx.Dtx0.write(TuneFile.read(tune).table());
        } catch (IllegalArgumentException another) {
            return new byte[0];
        }
    }

    static String sha256(byte[] bytes) {
        try {
            return java.util.HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    /** The row of a fixture in SOURCES.md. */
    static String row(Fixture f, byte[] tune, String coverage) throws IOException {
        String from = f.built() != null ? f.dump() : "`" + f.dump() + "`";
        String options = f.options().isEmpty() ? "none" : "`" + String.join(" ", f.options()) + "`";
        return "| `" + f.name() + "` | " + from + " | " + credit(f) + " | " + options + " | "
                + tune.length + " | " + sha256(tune).substring(0, 16) + " | " + coverage + " |";
    }

    /** The three lines of a fixture in MANIFEST.txt: for the tune, for its
     *  rows, and for the reference, which is not in the kit. */
    static String manifest(Fixture f, byte[] tune, byte[] rows, byte[] reference) {
        return sha256(tune) + "  " + tune.length + "  tunes/" + f.name() + ".ymxr\n"
                + sha256(rows) + "  " + rows.length + "  tunes/" + f.name() + ".rows\n"
                + sha256(reference) + "  " + reference.length + "  " + f.name() + ".jsonl";
    }

    /** The number of lines in a record. */
    static long lines(byte[] record) {
        return record.length == 0 ? 0 : new String(record, StandardCharsets.US_ASCII).lines().count();
    }

    @Test
    void everyTuneMatchesItsRowsFile() throws IOException {
        List<String> missing = new ArrayList<>();
        for (Fixture f : FIXTURES) {
            byte[] tune = make(f).file();
            Path at = TUNES.resolve(f.name() + ".ymxr");
            if (!Files.exists(at)) {
                Files.write(at, tune);
                missing.add(at + " written");
            } else {
                assertArrayEquals(Files.readAllBytes(at), tune,
                        at + " does not match its SOURCES.md row");
            }
            Path rowsAt = TUNES.resolve(f.name() + ".rows");
            if (!Files.exists(rowsAt)) {
                Files.write(rowsAt, rows(tune));
                missing.add(rowsAt + " written");
            } else {
                assertArrayEquals(Files.readAllBytes(rowsAt), rows(tune),
                        rowsAt + " is not the table's rows");
            }
        }
        assertTrue(missing.isEmpty(), () -> String.join("\n", missing));
    }

    @Test
    void sourceMetadataMatchesTheFiles() throws IOException {
        var sources = Figures.rows(Files.readString(KIT.resolve("SOURCES.md")), "tune");
        List<String> generated = new ArrayList<>();
        List<String> different = new ArrayList<>();
        for (Fixture f : FIXTURES) {
            String label = "`" + f.name() + "`";
            var cells = sources.getOrDefault(label, List.of());
            String coverage = cells.isEmpty() ? "" : cells.getLast();
            byte[] tune = Files.readAllBytes(TUNES.resolve(f.name() + ".ymxr"));
            String expected = row(f, tune, coverage);
            generated.add(expected);
            if (coverage.isBlank() || !expected.equals("| " + label + " | " + String.join(" | ", cells) + " |")) {
                different.add(f.name());
            }
        }
        if (!different.isEmpty() || sources.size() != FIXTURES.size()) {
            Files.writeString(KIT.resolve("SOURCES.generated.md"), String.join("\n", generated) + "\n");
        }
        assertEquals(FIXTURES.size(), sources.size());
        assertTrue(different.isEmpty(), "Check SOURCES.generated.md for " + different);
    }

    @Test
    void everyReferenceIsInTheManifest() throws IOException {
        String task = Files.readString(KIT.resolve("TASK.md"));
        StringBuilder want = new StringBuilder("# sha256  bytes  file\n");
        for (Fixture f : FIXTURES) {
            byte[] tune = Files.readAllBytes(TUNES.resolve(f.name() + ".ymxr"));
            byte[] record = reference(tune);
            assertEquals(lines(record), Figures.value(task, "File", "`" + f.name() + ".ymxr`", 3));
            want.append(manifest(f, tune, rows(tune), record)).append('\n');
        }
        Path at = KIT.resolve("MANIFEST.txt");
        String have = Files.exists(at) ? Files.readString(at) : "";
        if (!have.equals(want.toString())) {
            Files.writeString(KIT.resolve("MANIFEST.generated.txt"), want.toString());
        }
        assertEquals(want.toString(), have,
                "MANIFEST.txt does not match the tunes and the reader; MANIFEST.generated.txt does");
    }

    /** The example of SPEC.md 7.5 has the whole record of plays-once, and
     *  frames 0 and 8 of retune. */
    @Test
    void theExampleOfTheSpecificationIsInTheRecords() throws IOException {
        String spec = Files.readString(Path.of("doc", "SPEC.md"));
        List<String> example = spec.substring(spec.indexOf("### 7.5 "), spec.indexOf("### 7.6 "))
                .lines().filter(line -> line.startsWith("    {")).map(String::strip).toList();
        List<String> expected = new ArrayList<>(entries("plays-once"));
        List<String> retune = entries("retune");
        expected.add(retune.get(1));
        expected.add(retune.get(1 + 8));
        assertEquals(expected, example);
    }

    /** The lines of the record of a tune. */
    private static List<String> entries(String name) throws IOException {
        byte[] record = reference(Files.readAllBytes(TUNES.resolve(name + ".ymxr")));
        return new String(record, StandardCharsets.US_ASCII).lines().toList();
    }

    /** The DTX0 tables must have the rows in which the target is written
     *  (SPEC.md 1.8.2). */
    @Test
    void targetRangeMatchesTheRows() throws IOException {
        var targets = new TreeSet<Integer>();
        for (Fixture f : FIXTURES) {
            byte[] rows = Files.readAllBytes(TUNES.resolve(f.name() + ".rows"));
            if (rows.length == 0) {
                continue;
            }
            int width = Tune.getWord(rows, 8);
            assertTrue(width >= Columns.C);
            for (int at = 16; at < rows.length; at += width) {
                for (int column = Columns.EFFECT; column < Columns.C; column += 4) {
                    int target = rows[at + column] & 0xFF;
                    if ((target & 0x80) != 0) {
                        targets.add(target & 0x7F);
                    }
                }
            }
        }
        assertEquals(0, targets.first());
        assertEquals(Pitch.BUZZER, targets.last());
        String task = Files.readString(KIT.resolve("TASK.md"));
        assertEquals(List.of("" + targets.first(), "" + targets.last()), Figures.row(task, "Input", "Target"));
    }

    @Test
    void theReadmeCountsTheKit() throws IOException {
        String readme = Files.readString(KIT.resolve("README.md"));
        String task = Files.readString(KIT.resolve("TASK.md"));
        assertEquals(FIXTURES.size(), Figures.value(readme, "Kit", "Total", 0));
        assertEquals(FIXTURES.size(), Figures.rows(task, "File").size());
        long entries = 0;
        for (Fixture f : FIXTURES) {
            byte[] rows = Files.readAllBytes(TUNES.resolve(f.name() + ".rows"));
            long lines = 0;
            if (rows.length > 0) {
                long count = big(rows, 4, 4);
                long repeat = big(rows, 10, 4);
                lines = 1 + count + (repeat == count ? 1 : count - repeat);
            }
            assertEquals(lines, Figures.value(task, "File", "`" + f.name() + ".ymxr`", 3), f.name());
            entries += lines;
        }
        assertEquals(entries, Figures.value(readme, "Kit", "Total", 1));
    }

    @Test
    void theDocumentsReadTheColumnsAndTheVersionOfEachTune() throws IOException {
        String task = Files.readString(KIT.resolve("TASK.md"));
        assertEquals(List.of(String.format(Locale.ROOT, "$%04X", Tune.OLDEST),
                String.format(Locale.ROOT, "$%04X", Tune.PITCH_CUT)), Figures.row(task, "Input", "Version word"));
        for (var field : Map.of("R", List.of("4", "4"), "C", List.of("8", "2"),
                "RR", List.of("10", "4"), "W", List.of("14", "1"), "Rows", List.of("16", "C × R")).entrySet()) {
            assertEquals(field.getValue(), Figures.row(task, "Field", field.getKey()).subList(0, 2));
        }
        for (int version = Tune.OLDEST; version <= Tune.PITCH_CUT; version++) {
            Set<Integer> widths = new TreeSet<>();
            for (int mask : List.of(0, Columns.MAPS, Columns.CUTS, Columns.CUTS | Columns.MAPS)) {
                if (version == Tune.CUT && (mask & Columns.CUTS) == 0) {
                    continue;
                }
                widths.add(Tune.columns(version, mask));
                if (version >= Tune.CLAIM) {
                    widths.add(Tune.columns(version, mask | Columns.LENGTHS));
                }
            }
            String label = version <= Tune.UNMAPPED ? Tune.OLDEST + " to " + Tune.UNMAPPED
                    : version >= Tune.COPY && version < Tune.LENGTH ? Tune.COPY + " to " + (Tune.LENGTH - 1)
                    : Integer.toString(version);
            String bar = version < Tune.CLAIM ? "" : ", and one more with a bar";
            assertEquals(String.join(", ", widths.stream().map(String::valueOf).toList()) + bar,
                    Figures.row(task, "Version", label).getFirst(), label);
        }
        assertEquals(Tune.columns(Tune.CLAIM, 0) + 1, Tune.columns(Tune.CLAIM, Columns.BAR));
        int mapped = 0;
        for (Fixture f : FIXTURES) {
            byte[] file = Files.readAllBytes(TUNES.resolve(f.name() + ".ymxr"));
            byte[] rows = Files.readAllBytes(TUNES.resolve(f.name() + ".rows"));
            int version = Tune.getWord(file, 4);
            var cells = Figures.row(task, "File", "`" + f.name() + ".ymxr`");
            if (!Tune.reads(version)) {
                assertEquals(String.format(Locale.ROOT, "$%04X", version), cells.getFirst());
                assertEquals("wrong-version", f.name());
                assertEquals(WRONG_VERSION, version);
                assertEquals(0, rows.length);
                assertEquals(List.of("-", "-", "0"), cells.subList(1, 4));
                continue;
            }
            assertEquals(version, Integer.parseInt(cells.getFirst()), f.name());
            if (version == Tune.VERSION) {
                mapped++;
            }
            org.dtx.Table table = TuneFile.read(file).table();
            assertEquals(table.rows(), big(rows, 4, 4), f.name());
            assertEquals(table.columns(), big(rows, 8, 2), f.name());
            assertEquals(table.repeat(), big(rows, 10, 4), f.name());
            assertEquals(1, rows[14], f.name());
            assertEquals(16 + table.columns() * table.rows(), rows.length, f.name());
            assertEquals(Tune.columns(version, file[Tune.EFFECTS_AT] & 0xFF), table.columns(), f.name());
            assertEquals(Tune.getWord(file, Tune.FRAME_RATE_AT), Integer.parseInt(cells.get(1)), f.name());
            assertEquals(table.columns(), Integer.parseInt(cells.get(2)), f.name());
        }
        assertEquals(1, mapped);
    }

    /**
     * The documentation of the mapped tune must agree with it: the order of
     * the transformations on A and B, the intervals of the fade, the highest
     * key of the ramp and the length of the table.
     */
    @Test
    void theDocumentsReadTheFiguresOfTheMappedTune() throws IOException {
        List<Row> rows = Version12.rows(mapped());
        String sources = Files.readString(KIT.resolve("SOURCES.md"));
        List<Integer> fade = new ArrayList<>();
        for (Timer timer : List.of(Timer.A, Timer.B)) {
            List<String> through = new ArrayList<>();
            for (int r = 0; r < REPEAT; r++) {
                Effect e = rows.get(r).effects().get(timer);
                Mapping mapping = e == null ? null : Version12.mapping(e);
                if (mapping == null) {
                    continue;
                }
                if (timer == Timer.A && e instanceof Remap) {
                    fade.add(r);
                }
                for (Part part : mapping.parts()) {
                    if (part instanceof Transformation t && t.name().matches("V\\d+")) {
                        through.add(t.name());
                    }
                }
            }
            assertEquals(String.join(" ", through), Figures.row(sources, "Timer", timer.name()).get(1));
        }
        Set<Integer> gaps = new TreeSet<>();
        for (int i = 1; i < fade.size(); i++) {
            gaps.add(fade.get(i) - fade.get(i - 1));
        }
        assertEquals(1, gaps.size(), "the rows between the remaps of the fade: " + fade);
        assertEquals(gaps.iterator().next().longValue(), Figures.value(sources, "Case", "A, rows between remaps", 0));
        if (!(rows.get(0).effects().get(Timer.D) instanceof Start ramp)
                || !(ramp.mapping().parts().get(0) instanceof Transformation steps)) {
            throw new AssertionError("row 0 starts no source on Timer D through a transformation");
        }
        int keys = Collections.max(Version12.values(
                java.util.Objects.requireNonNull(Version12.source(ramp.connection()))));
        assertEquals(keys, Figures.value(sources, "Case", "D, maximum key", 0));
        assertEquals(steps.entries().size(), Figures.value(sources, "Case", "D, entries", 0));
    }

    /** The number in {@code bytes} bytes at {@code at}, with the most
     *  significant byte first. */
    private static long big(byte[] file, int at, int bytes) {
        long out = 0;
        for (int i = 0; i < bytes; i++) {
            out = out << 8 | file[at + i] & 0xFF;
        }
        return out;
    }

    /**
     * The fall must end after the remap, which comes while the next start
     * waits, and before the later start. The remap then changes the fall, the
     * square starts with its first mapping, and the later start uses the kept
     * mapping (SPEC.md 1.10.3).
     */
    @Test
    void theMappedTuneRemapsWhileAStartIsPending() {
        List<Row> rows = Version12.rows(mapped());
        if (!(rows.get(FALL).effects().get(Timer.B) instanceof Start fall)) {
            throw new AssertionError("row " + FALL + " starts no source on Timer B");
        }
        Timing rate = fall.timing();
        long ticks = (long) Version12.size(fall.connection())
                * Chip.divides(rate.prescaler()) * Chip.ticks(rate.count());
        assertTrue(rate.timerReset() && ticks * mapped().rate()
                > (long) (PENDING - FALL) * Chip.CLOCK, "the fall ends before row " + PENDING);
        assertTrue(ticks * mapped().rate() < (long) (UNSET - FALL) * Chip.CLOCK,
                "the fall ends after row " + UNSET);
        List<Effect> between = new ArrayList<>();
        for (int r = FALL + 1; r < PENDING; r++) {
            Effect e = rows.get(r).effects().get(Timer.B);
            if (e != null) {
                between.add(e);
            }
        }
        assertTrue(between.size() == 1 && between.get(0) instanceof Start s && s.deferred(),
                "Timer B between rows " + FALL + " and " + PENDING + ": " + between);
        assertTrue(rows.get(PENDING).effects().get(Timer.B) instanceof Remap,
                "row " + PENDING + " remaps Timer B");
        for (int r = PENDING + 1; r < UNSET; r++) {
            assertNull(rows.get(r).effects().get(Timer.B), "row " + r + " on Timer B");
        }
        assertTrue(rows.get(UNSET).effects().get(Timer.B) instanceof Start start
                && !start.deferred(), "row " + UNSET + " starts Timer B at its frame");
    }

    @Test
    void everyDumpOfTheKitReplaysToItsDumpAtItsOptions() throws IOException {
        for (Fixture f : FIXTURES) {
            if (f.built() != null) {
                continue;
            }
            List<String> wrong = Check.of(Files.readAllBytes(Path.of("ym", "test", f.dump())),
                    f.options());
            assertTrue(wrong.isEmpty(), () -> f.name() + ":\n" + String.join("\n", wrong));
        }
    }
}
