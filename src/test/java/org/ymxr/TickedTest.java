package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.dtx.Dtx;
import org.dtx.Dtx1;
import org.junit.jupiter.api.Test;
import org.ymxs.Text;
import org.ymxs.YMXS.Multi;

/**
 * The model of the ticks (Ticked) against the 68000 rig's {@code -ticked}
 * check (tools.md 17): on each tune of the kit and of ym/ticked, the reads
 * of a select it counts and those it answers otherwise are the rig's, over
 * the rig's 3,000 frames at L0 of the tune's rate, on the core the tools
 * build for the tune alone. The figures are those of the rig at the same
 * 68000 source.
 */
final class TickedTest {

    private static final Path KIT = Path.of("doc/conformance/tunes");

    private static final Path TICKED = Path.of("ym/ticked");

    /** The rig's reads of a select in each tune of the kit with any; the
     *  others have none. */
    private static final Map<String, Integer> KIT_READS = Map.ofEntries(
            Map.entry("copy-from-frame.ymxr", 2250),
            Map.entry("cut.ymxr", 2750),
            Map.entry("cuts.ymxr", 3000),
            Map.entry("deferred.ymxr", 314),
            Map.entry("mapped.ymxr", 2429),
            Map.entry("sync-copies.ymxr", 4950),
            Map.entry("sync-even.ymxr", 2252),
            Map.entry("sync-heads.ymxr", 3004),
            Map.entry("sync-start-copies.ymxr", 7750),
            Map.entry("sync-starts.ymxr", 625),
            Map.entry("sync-targets.ymxr", 6750),
            Map.entry("sync-volume.ymxr", 2250),
            Map.entry("sync.ymxr", 4875));

    /** The rig's reads of a select in each case of a deferred start, in
     *  the order of deferred-starts.json. */
    private static final int[] DEFERRED_READS = {125, 125, 250, 125, 250, 125, 125, 125, 125,
        125, 125, 125, 125, 250, 375, 875, 375, 500, 875, 750};

    /** The rig's reads of a select in p1 to p14, a recut's read of a
     *  select other than 0 of a start the model has not read left out. */
    private static final int[] PROBE_READS = {250, 250, 250, 250, 500, 500, 500, 750, 500,
        500, 500, 750, 1000, 1000};

    /** The rig's reads of a select in w1, a remap after the halt of a
     *  start the model does not follow. */
    private static final int WARNED_READS = 750;

    /** The rig's reads of a select in s12 and s2, a remap and a select
     *  after the halt of a start without the place's reset, after a
     *  source that loops and after no source. */
    private static final int[] LOOP_READS = {750, 500};

    /** The first frame of w1 the rig answers otherwise, on Timer A, one
     *  every 12 frames after it. */
    private static final int WARNED_FIRST = 3;

    /** The rig's reads of a select in c4, c4p, c4b and c5, copy from
     *  frame beside a deferred start. */
    private static final int[] COPY_READS = {500, 500, 1000, 1126};

    /** The rig's reads of a select in h1 to h6, sources of two columns on
     *  setNoiseA and copy from frame on syncToneC. */
    private static final int[] COLUMN_READS = {0, 376, 376, 376, 751, 751};

    /** The rig's reads of a select in s15, a remap after the halt of a
     *  recut of a lookup kind. */
    private static final int RESOLVE_READS = 751;

    /** The rig's reads of a select in q1 to q12, the rows of pass 3b. */
    private static final int[] ROW_READS = {0, 0, 0, 0, 0, 750, 0, 0, 0, 0, 250, 0};

    /** The rig's reads of a select in g1 to g7, the gap to a square or a
     *  source of one row. */
    private static final int[] GAP_READS = {375, 375, 375, 375, 375, 187, 375};

    /** The first frame of g7 the rig answers otherwise, on Timer A, one
     *  every 16 frames after it. */
    private static final int GAP_FIRST = 11;

    /** The rig's reads of a select in d1 to d17, a deferred start after a
     *  row of pass 3b or a recut, or after the halt of a switch, and a
     *  switch to a square under a cut. */
    private static final int[] DEFERRED_ROW_READS = {563, 563, 563, 563, 751, 563, 751, 563,
            563, 751, 563, 751, 938, 564, 834, 750, 375};

    /** The rig's reads of a select in n1 to n5, rows that write the timer
     *  while a deferred start is pending. */
    private static final int[] PENDING_ROW_READS = {1125, 1250, 1500, 1500, 1250};

    /** The rig's reads of a select in m1 to m5, rows that drop a deferred
     *  start before its switch. */
    private static final int[] DROPPED_READS = {1625, 2000, 1500, 1875, 1750};

    /** The rig's reads of a select in e1 to e8, a marker before the last
     *  row of the fall. */
    private static final int[] MARKER_READS = {0, 0, 0, 0, 500, 500, 376, 751};

    /** The row of the fall whose marker e1 to e8 set, before its last. */
    private static final int MARKED = 5;

    /** The tune file of each structure of a file under ym/ticked, as
     *  {@code ymxs-to-ymxr} writes it. */
    private static List<byte[]> files(String name) throws IOException {
        return files(name, Tune.DTX3);
    }

    /** The same, the table packed as {@code variant}. */
    private static List<byte[]> files(String name, Tune.Variant variant) throws IOException {
        List<byte[]> out = new ArrayList<>();
        for (Multi multi : Text.readAll(Files.readString(TICKED.resolve(name)))) {
            for (org.ymxs.YMXS.Tune tune : multi.tunes()) {
                Report report = new Report(false);
                Schema.Made made = Schema.of(Padding.toUnit(tune, YmToYmxr.UNIT, report));
                out.add(Tune.write(made.columns(), made.sources(), made.rate(),
                        YmToYmxr.UNIT, 1, Tune.CHOOSE, Tune.packers(variant, false, 0),
                        report, tune.title()).file());
            }
        }
        return out;
    }

    /** The same, read. */
    static List<TuneFile> tunes(String name) throws IOException {
        return files(name).stream().map(TuneFile::read).toList();
    }

    /** The core the tools build for {@code tune} alone, as carried. */
    private static Ticked.Core core(TuneFile tune) {
        int effects = tune.effects();
        boolean mapped = (effects & (Columns.MAPS | Columns.CUTS | Columns.COPIES)) != 0;
        return Ticked.Core.carried(mapped, (effects & Columns.DEFERS) != 0);
    }

    /** The model's run over the rig's frames. */
    private static Ticked.Run run(TuneFile tune) {
        Ticked.Run run = Ticked.run(tune, Ticked.length(tune.frameRate()), core(tune),
                Ticked.FRAMES);
        assertNotNull(run, "the model reads the tune");
        return run;
    }

    /** The reads of Timer A from {@code first}, one every 12 frames, to
     *  the rig's last frame. */
    private static List<Ticked.Read> everyTwelfth(int first) {
        return every(first, 12);
    }

    /** The reads of Timer A from {@code first}, one every {@code rows}
     *  frames, to the rig's last frame. */
    private static List<Ticked.Read> every(int first, int rows) {
        return IntStream.iterate(first, f -> f < Ticked.FRAMES, f -> f + rows)
                .mapToObj(f -> new Ticked.Read(f, 0)).toList();
    }

    @Test
    void theKitHasTheReadsOfTheRigAndAnswersEachAsTheTimer() throws IOException {
        List<Path> files;
        try (Stream<Path> at = Files.list(KIT)) {
            // every tune but the one of a version past the readers'
            files = at.filter(one -> one.toString().endsWith(".ymxr")
                    && !one.endsWith("wrong-version.ymxr")).sorted().toList();
        }
        assertEquals(28, files.size(), "the kit's tunes");
        for (Path file : files) {
            String name = file.getFileName().toString();
            TuneFile tune = TuneFile.read(Files.readAllBytes(file));
            Ticked.Run run = run(tune);
            assertEquals(KIT_READS.getOrDefault(name, 0), run.reads(), name + ": the reads");
            assertEquals(List.of(), run.otherwise(), name);
            Ticked.Core linked = Ticked.Core.linked(core(tune).mapped(), core(tune).defers(),
                    List.of(tune));
            assertEquals(List.of(), Ticked.warnings(List.of(tune),
                    List.of(new long[] {Ticked.length(tune.frameRate())}), linked), name);
        }
    }

    @Test
    void theRigsDeferredStartsHaveItsReadsAndAnswerEachAsTheTimer() throws IOException {
        List<TuneFile> tunes = tunes("deferred-starts.json");
        assertEquals(DEFERRED_READS.length, tunes.size(), "the cases");
        for (int i = 0; i < tunes.size(); i++) {
            Ticked.Run run = run(tunes.get(i));
            assertTrue(core(tunes.get(i)).defers(), "case " + (i + 1) + " defers");
            assertEquals(DEFERRED_READS[i], run.reads(), "case " + (i + 1) + ": the reads");
            assertEquals(List.of(), run.otherwise(), "case " + (i + 1));
        }
    }

    @Test
    void theProbesHaveTheReadsOfTheRigAndAnswerEachAsTheTimer() throws IOException {
        List<TuneFile> tunes = new ArrayList<>(tunes("probes.json"));
        tunes.addAll(tunes("deferred-probes.json"));
        assertEquals(PROBE_READS.length, tunes.size(), "p1 to p14");
        for (int i = 0; i < tunes.size(); i++) {
            Ticked.Run run = run(tunes.get(i));
            String named = "p" + (i + 1);
            assertEquals(PROBE_READS[i], run.reads(), named + ": the reads");
            assertEquals(List.of(), run.otherwise(), named);
        }
    }

    /** A recut's read of a select other than 0 of a start the model has
     *  not read is left out (buffer.S, ymxr_bxhead): p1 recuts its start
     *  under the cut (0, 2) after the halt, the select 4, and warns of no
     *  read. */
    @Test
    void aRecutOfAStartTheModelHasNotReadWarnsOfNoRead() throws IOException {
        List<TuneFile> tunes = tunes("probes.json").subList(0, 1);
        assertEquals(List.of(), Ticked.warnings(tunes,
                List.of(new long[] {Ticked.length(50)}), core(tunes.get(0))));
    }

    /** A remap after the halt of a start of a source that plays once
     *  whose row leaves the place as it is, after a source that loops
     *  and a row that writes the count alone (w1): a row that writes the
     *  count alone ends the model's count, the model does not follow the
     *  start, and the frame code's read of the select remains in the
     *  warning. */
    @Test
    void aRemapAfterAStartTheModelDoesNotFollowWarns() throws IOException {
        List<TuneFile> tunes = tunes("warned.json");
        assertEquals(1, tunes.size(), "w1");
        Ticked.Run run = run(tunes.get(0));
        assertEquals(WARNED_READS, run.reads(), "w1: the reads");
        assertEquals(everyTwelfth(WARNED_FIRST), run.otherwise(), "w1");
    }

    /** w2, whose source halts between L0 of 108 Hz and the 22,784 MFP cycles
     *  of a program's frame from Timer C: the model answers each read as the
     *  timer at L0, and the remap's otherwise in the program. */
    @Test
    void aHaltBetweenTheTwoLengthsWarnsInTheProgramAlone() throws IOException {
        List<byte[]> files = files("lengths.json");
        assertEquals(1, files.size(), "w2");
        TuneFile tune = TuneFile.read(files.get(0));
        Ticked.Run run = run(tune);
        assertEquals(WARNED_READS, run.reads(), "w2: the reads");
        assertEquals(List.of(), run.otherwise(), "w2 at L0");
        run = Ticked.run(tune, 22784L * 65536, core(tune), Ticked.FRAMES);
        assertNotNull(run, "the model reads w2");
        assertEquals(WARNED_READS, run.reads(), "w2: the reads of the program");
        assertEquals(everyTwelfth(WARNED_FIRST), run.otherwise(), "w2 in the program");
        byte[] sndh = buffered(files, true, Claims.Fill.NONE);
        assertEquals(List.of(), Ticked.warnings(sndh, null), "the SNDH file");
        byte[] prg = Prg.filled(Prg.of(sndh, 0, Sndh.Asked.CHOSEN, false), sndh, -4);
        assertEquals(22784, Tune.getLong(prg, Prg.HEADER + Prg.STUB_LENGTH_AT));
        assertEquals(1, Ticked.warnings(sndh, prg).size(), "the program");
    }

    /** A start of a source that plays once whose row leaves the place as
     *  it is, after a start of a source that loops whose row resets the
     *  timer and the place (s12): the model counts the place of the loop
     *  from its start and follows the start (emits.S, ETAKES); s2
     *  has the same start after no source. */
    @Test
    void aStartAfterASourceThatLoopsHasTheReadsOfTheRigAndAnswersEachAsTheTimer()
            throws IOException {
        List<TuneFile> tunes = tunes("loops.json");
        assertEquals(LOOP_READS.length, tunes.size(), "s12 and s2");
        for (int i = 0; i < tunes.size(); i++) {
            Ticked.Run run = run(tunes.get(i));
            String named = i == 0 ? "s12" : "s2";
            assertEquals(LOOP_READS[i], run.reads(), named + ": the reads");
            assertEquals(List.of(), run.otherwise(), named);
        }
    }

    /** Copy from frame beside a deferred start, on the core with the
     *  lookup and the deferred start: a read in the frame of a start the
     *  model has not read (c4), one deferred start and two after a rate
     *  change, which the model follows on copy from frame (c4p, c5), and an
     *  aim while another timer has a start pending (c4b). The test of copy
     *  from frame starts again and aims no effect in a frame where a start
     *  is pending in the player without the ring (WS_XPEND), so the frame
     *  code reads the select where the rig reads it. */
    @Test
    void theCopiesBesideADeferredStartHaveTheReadsOfTheRig() throws IOException {
        List<TuneFile> tunes = tunes("copies.json");
        assertEquals(COPY_READS.length, tunes.size(), "c4, c4p, c4b and c5");
        for (int i = 0; i < tunes.size(); i++) {
            assertTrue(core(tunes.get(i)).defers(), "tune " + (i + 1));
            Ticked.Run run = run(tunes.get(i));
            assertEquals(COPY_READS[i], run.reads(), "tune " + (i + 1) + ": the reads");
            assertEquals(List.of(), run.otherwise(), "tune " + (i + 1));
        }
    }

    /** A target whose first register's place is past the source's first
     *  row: the second column on setNoiseA (h1 to h4), and the frame value
     *  of register 4 for copy from frame on syncToneC (h5, h6). h1 defers
     *  no start, and the others defer two. */
    @Test
    void theColumnsHaveTheReadsOfTheRig() throws IOException {
        List<TuneFile> tunes = tunes("columns.json");
        assertEquals(COLUMN_READS.length, tunes.size(), "h1 to h6");
        for (int i = 0; i < tunes.size(); i++) {
            assertEquals(i > 0, core(tunes.get(i)).defers(), "h" + (i + 1));
            Ticked.Run run = run(tunes.get(i));
            assertEquals(COLUMN_READS[i], run.reads(), "h" + (i + 1) + ": the reads");
            assertEquals(List.of(), run.otherwise(), "h" + (i + 1));
        }
    }

    /** A remap after the halt of a recut of a lookup kind (s15): the
     *  resolve of the recuts finds the halt in the frame or before it and
     *  writes the select, the frame's first access to it in each pass but
     *  the first. */
    @Test
    void aResolvePastTheHaltWritesTheSelect() throws IOException {
        List<TuneFile> tunes = tunes("resolves.json");
        assertEquals(1, tunes.size(), "s15");
        Ticked.Run run = run(tunes.get(0));
        assertEquals(RESOLVE_READS, run.reads(), "s15: the reads");
        assertEquals(List.of(), run.otherwise(), "s15");
    }

    /** A row that changes the timer of a source that plays once without a
     *  start, and a start whose row leaves the timer or the place as it
     *  is: the model follows the timer from the row (pass 3b), and
     *  answers each read as the timer. */
    @Test
    void theRowsOfPass3bHaveTheReadsOfTheRigAndAnswerEachAsTheTimer() throws IOException {
        List<TuneFile> tunes = tunes("rows.json");
        assertEquals(ROW_READS.length, tunes.size(), "q1 to q12");
        for (int i = 0; i < tunes.size(); i++) {
            Ticked.Run run = run(tunes.get(i));
            String named = "q" + (i + 1);
            assertEquals(ROW_READS[i], run.reads(), named + ": the reads");
            assertEquals(List.of(), run.otherwise(), named);
        }
    }

    /** The gap from a source that plays once to a square and to a source
     *  of one row, and back, and a first start of a square whose row
     *  leaves the timer and the place as they are (g1 to g6): the model
     *  counts the place of the source that loops from the row, and answers
     *  each read as the timer. The gap from a square to a square (g7) ends
     *  the model's count in a tune whose starts are each at the frame, and
     *  the read of the select after the halt remains in the warning. */
    @Test
    void theGapToASquareHasTheReadsOfTheRigAndAnswersEachAsTheTimer() throws IOException {
        List<TuneFile> tunes = tunes("gaps.json");
        assertEquals(GAP_READS.length, tunes.size(), "g1 to g7");
        for (int i = 0; i < tunes.size(); i++) {
            Ticked.Run run = run(tunes.get(i));
            String named = "g" + (i + 1);
            assertEquals(GAP_READS[i], run.reads(), named + ": the reads");
            assertEquals(i < 6 ? List.of() : every(GAP_FIRST, 16), run.otherwise(), named);
        }
    }

    /** A deferred start after a row of pass 3b, a recut, a switch or the
     *  halt of a switch's source: the model derives the start's anchor from
     *  the timer it follows, and answers each read as the timer. After a
     *  switch to a square under a cut of its second row the place is that
     *  row. */
    @Test
    void aDeferredStartAfterARowHasTheReadsOfTheRigAndAnswersEachAsTheTimer()
            throws IOException {
        List<TuneFile> tunes = tunes("deferred-rows.json");
        assertEquals(DEFERRED_ROW_READS.length, tunes.size(), "d1 to d17");
        for (int i = 0; i < tunes.size(); i++) {
            String named = "d" + (i + 1);
            assertTrue(core(tunes.get(i)).defers(), named + " defers");
            Ticked.Run run = run(tunes.get(i));
            assertEquals(DEFERRED_ROW_READS[i], run.reads(), named + ": the reads");
            assertEquals(List.of(), run.otherwise(), named);
        }
    }

    /** A row that writes the running timer's count or select while a
     *  deferred start is pending (SPEC.md 4.8), the rows after its switch,
     *  and a switch to a cut's rows: the model keeps the count of the
     *  start apart from the running timer's, ends a source that plays once
     *  at the cut's last row, and answers each read as the timer. */
    @Test
    void aRowWhileAStartIsPendingHasTheReadsOfTheRigAndAnswersEachAsTheTimer()
            throws IOException {
        List<TuneFile> tunes = tunes("pending-rows.json");
        assertEquals(PENDING_ROW_READS.length, tunes.size(), "n1 to n5");
        for (int i = 0; i < tunes.size(); i++) {
            String named = "n" + (i + 1);
            assertTrue(core(tunes.get(i)).defers(), named + " defers");
            Ticked.Run run = run(tunes.get(i));
            assertEquals(PENDING_ROW_READS[i], run.reads(), named + ": the reads");
            assertEquals(List.of(), run.otherwise(), named);
        }
    }

    /** A start and a stop that drop a deferred start before its switch
     *  (SPEC.md 4.8): the model follows the running timer on, has the halt
     *  of the source a later row starts, and answers each read as the
     *  timer. */
    @Test
    void aStartDroppedBeforeItsSwitchLeavesTheTimerFollowed() throws IOException {
        List<TuneFile> tunes = tunes("dropped-starts.json");
        assertEquals(DROPPED_READS.length, tunes.size(), "m1 to m5");
        for (int i = 0; i < tunes.size(); i++) {
            String named = "m" + (i + 1);
            assertTrue(core(tunes.get(i)).defers(), named + " defers");
            Ticked.Run run = run(tunes.get(i));
            assertEquals(DROPPED_READS[i], run.reads(), named + ": the reads");
            assertEquals(List.of(), run.otherwise(), named);
        }
    }

    /** A row of pass 3b, the gap and a remap on the fall with the marker
     *  of row 5 set, which ends the pass at that row (SPEC.md 3.2.2): the
     *  model follows the timer from the place to the first marked row,
     *  answers each read as the timer, and e5 and e6 read the select after
     *  that row's halt, before the last row's. */
    @Test
    void aMarkerBeforeTheLastRowStopsTheFollowingAndEachReadIsTheTimers()
            throws IOException {
        List<byte[]> files = files("markers.json");
        assertEquals(MARKER_READS.length, files.size(), "e1 to e8");
        byte[] fall = new byte[16];
        for (int row = 0; row < 15; row++) {
            fall[row] = (byte) (15 - row);
        }
        fall[15] = (byte) 0x80;
        for (int i = 0; i < files.size(); i++) {
            String named = "e" + (i + 1);
            byte[] file = files.get(i);
            int at = find(file, fall, 0);
            assertTrue(at > 0 && find(file, fall, at + 1) < 0, named + ": the fall once");
            file[at + MARKED] |= (byte) 0x80;
            Ticked.Run run = run(TuneFile.read(file));
            assertEquals(MARKER_READS[i], run.reads(), named + ": the reads");
            assertEquals(List.of(), run.otherwise(), named);
        }
    }

    /** The first place of {@code part} in {@code file} from {@code from},
     *  or -1. */
    private static int find(byte[] file, byte[] part, int from) {
        for (int at = from; at + part.length <= file.length; at++) {
            if (Arrays.equals(file, at, at + part.length, part, 0, part.length)) {
                return at;
            }
        }
        return -1;
    }

    /** The warning lists the first five frames of a timer and a count of
     *  the rest, a timer after another, and the subtune where the file
     *  has several (tools.md 7.2). */
    @Test
    void theWarningListsTheFramesOfEachTimer() throws IOException {
        String said = "the buffered core's model of the ticks answers reads of a select"
                + " otherwise than the timer: ";
        assertEquals(said + "Timer A in frames 1, 13, 25, 37, 49 and 245 more",
                Ticked.warning(everyTwelfth(1)));
        assertEquals(said + "Timer D in frame 3",
                Ticked.warning(List.of(new Ticked.Read(3, 1))));
        assertEquals(said + "Timer A in frames 1, 2 and 3; Timer C in frames 4 and 5",
                Ticked.warning(List.of(new Ticked.Read(1, 0), new Ticked.Read(2, 0),
                        new Ticked.Read(3, 0), new Ticked.Read(4, 3), new Ticked.Read(5, 3))));
        List<TuneFile> tunes = new ArrayList<>(tunes("warned.json"));
        tunes.add(tunes("probes.json").get(3));
        List<long[]> lengths = List.of(new long[] {Ticked.length(50)},
                new long[] {Ticked.length(50)});
        assertEquals(List.of("tune 1: " + said + "Timer A in frames 3, 15, 27, 39, 51 and 245"
                + " more"), Ticked.warnings(tunes, lengths, core(tunes.get(0))));
        assertEquals(List.of(said + "Timer A in frames 3, 15, 27, 39, 51 and 245 more"),
                Ticked.warnings(tunes.subList(0, 1), lengths, core(tunes.get(0))));
    }

    /** An SNDH file warns on a buffered core alone, and the file is the
     *  same with the warning as without it. */
    @Test
    void aFileWarnsOnABufferedCoreAlone() throws IOException {
        List<byte[]> files = files("warned.json");
        for (boolean buffered : List.of(false, true)) {
            Sndh.Options options = new Sndh.Options("w1", null, null, false, false,
                    Sndh.Ticks.CHOSEN, Sndh.Asked.CHOSEN, true, null, Claims.Fill.NONE, false,
                    buffered);
            byte[] sndh = Sndh.of(files, options);
            assertEquals(buffered ? 1 : 0,
                    Ticked.warnings(sndh, null).size(),
                    buffered ? "the buffered core" : "the core without the ring");
        }
    }

    /** The SNDH file of {@code files} on a buffered core. */
    private static byte[] buffered(List<byte[]> files, boolean link, Claims.Fill fill) {
        return Sndh.of(files, new Sndh.Options("a set", null, null, false, false,
                Sndh.Ticks.CHOSEN, Sndh.Asked.CHOSEN, link, null, fill, false, true));
    }

    /** Whether each subtune of {@code sndh} reads as its tune file with the
     *  claims {@code fill} fills in, and the core as it was linked. */
    private static void reads(byte[] sndh, List<byte[]> files, boolean link,
                              Claims.Fill fill, String named) {
        int at = Sndh.coreAt(sndh, Sndh.even(Tune.getWord(sndh, 2) + 2));
        int table = at + Tune.getLong(sndh, at + Sndh.CORE_TABLE_AT);
        List<TuneFile> tunes = new ArrayList<>();
        for (int i = 0; i < files.size(); i++) {
            String one = named + ", subtune " + (i + 1);
            TuneFile want = Sndh.filled(TuneFile.read(files.get(i)), fill);
            TuneFile got = Bound.read(sndh, at + Tune.getLong(sndh, table + 2 + 4 * i));
            assertEquals(Bound.layout(want), got.version(), one);
            assertEquals(want.frameRate(), got.frameRate(), one);
            // the mark of version 14, and of an empty claim list, is left out
            int marks = Columns.EVENS | (want.claims().empty() ? Columns.CLAIMS : 0);
            assertEquals(want.effects() & ~marks, got.effects(), one);
            assertArrayEquals(Dtx1.write(want.table()), Dtx1.write(got.table()), one);
            assertEquals(want.sources().size(), got.sources().size(), one);
            for (int s = 0; s < want.sources().size(); s++) {
                assertArrayEquals(Dtx1.write(want.sources().get(s)),
                        Dtx1.write(got.sources().get(s)), one + ", source " + (s + 1));
            }
            assertEquals(want.counted(), got.counted(), one);
            assertEquals(want.cuts(), got.cuts(), one);
            assertEquals(want.claims(), got.claims(), one);
            tunes.add(want);
        }
        int flags = Tune.getWord(sndh, at + Sndh.CORE_FLAGS_AT);
        boolean mapped = (flags & Sndh.CORE_MAP) != 0;
        boolean defers = (flags & Sndh.CORE_DEFER) != 0;
        assertEquals(link ? Ticked.Core.linked(mapped, defers, tunes)
                : Ticked.Core.carried(mapped, defers), Ticked.core(sndh, at, flags, tunes),
                named);
    }

    /** A subtune reads out of an SNDH file as its tune file (Bound.read):
     *  each tune of the kit alone, those of 50 Hz as a set, and each set of
     *  ym/ticked, whose subtunes share an image and sources, linked and
     *  carried, with the claims of the fills, under DTX3 to DTX6. */
    @Test
    void aSubtuneReadsAsItsTuneFile() throws IOException {
        Claims.Fill lazy = new Claims.Fill(true, 50);
        List<Path> kit;
        try (Stream<Path> at = Files.list(KIT)) {
            kit = at.filter(one -> one.toString().endsWith(".ymxr")
                    && !one.endsWith("wrong-version.ymxr")).sorted().toList();
        }
        List<byte[]> set = new ArrayList<>();
        for (Path one : kit) {
            List<byte[]> file = List.of(Files.readAllBytes(one));
            for (Claims.Fill fill : List.of(Claims.Fill.NONE, lazy)) {
                reads(buffered(file, true, fill), file, true, fill, one.toString());
            }
            if (TuneFile.read(file.get(0)).frameRate() == 50) {
                set.add(file.get(0));
            }
        }
        assertTrue(set.size() > 20, "the kit's tunes of 50 Hz");
        reads(buffered(set, true, lazy), set, true, lazy, "the kit");
        reads(buffered(set, false, Claims.Fill.NONE), set, false, Claims.Fill.NONE, "the kit");
        for (String name : List.of("gaps.json", "copies.json", "deferred-rows.json")) {
            for (Tune.Variant variant : List.of(Tune.DTX3,
                    new Tune.Variant(Dtx.DTX4, 0), new Tune.Variant(Dtx.DTX5, 0),
                    new Tune.Variant(Dtx.DTX6, 0))) {
                List<byte[]> files = files(name, variant);
                for (boolean link : List.of(true, false)) {
                    reads(buffered(files, link, lazy), files, link, lazy,
                            name + " under " + variant);
                }
            }
        }
    }

    /** An SNDH file with a subtune that does not read has no warning: an
     *  offset of the subtune table past the file, a bound tune without its
     *  magic, an image whose table has another magic than DTX, and a file
     *  cut short past its core. */
    @Test
    void aSubtuneThatDoesNotReadHasNoWarning() throws IOException {
        byte[] sndh = buffered(files("warned.json"), true, Claims.Fill.NONE);
        assertEquals(1, Ticked.warnings(sndh, null).size(), "w1");
        int at = Sndh.coreAt(sndh, Sndh.even(Tune.getWord(sndh, 2) + 2));
        int table = at + Tune.getLong(sndh, at + Sndh.CORE_TABLE_AT);
        int tune = at + Tune.getLong(sndh, table + 2);
        int packed = tune + Tune.getLong(sndh, tune + Bound.IMAGE_AT)
                + Tune.getLong(sndh, tune + Bound.TABLE_AT);
        for (int byteAt : new int[] {table + 2, tune, packed}) {
            byte[] broken = sndh.clone();
            broken[byteAt] = 0x7F;
            assertEquals(List.of(), Ticked.warnings(broken, null), "byte " + byteAt);
        }
        for (int end = table; end < packed + 64; end++) {
            assertEquals(List.of(), Ticked.warnings(Arrays.copyOf(sndh, end), null),
                    end + " bytes");
        }
    }
}
