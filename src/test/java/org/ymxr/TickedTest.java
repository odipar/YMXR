package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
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
 * Compares the model of the ticks (Ticked) with the {@code -ticked} check of
 * the rig (tools.md 17). For each tune of the conformance kit and of
 * ym/ticked, the number of reads of a select, and which of them are wrong,
 * must be the same as in the rig. The run has the 3,000 frames of the rig,
 * with L0 of the rate of the tune, on the core that the tools link for that
 * tune alone. The figures are from a run of the rig with the current 68000
 * source.
 */
final class TickedTest {

    private static final Path KIT = Path.of("doc/conformance/tunes");

    private static final Path TICKED = Path.of("ym/ticked");

    /** The number of reads of a select in each tune of the kit, as the rig
     *  counted them. A tune that is not in the list does not have any. */
    private static final Map<String, Integer> KIT_READS = Map.ofEntries(
            Map.entry("claims.ymxr", 749),
            Map.entry("copy-from-frame.ymxr", 2250),
            Map.entry("counted.ymxr", 1),
            Map.entry("cut.ymxr", 2750),
            Map.entry("cuts.ymxr", 3000),
            Map.entry("deferred.ymxr", 314),
            Map.entry("four-timers.ymxr", 67),
            Map.entry("mapped.ymxr", 2429),
            Map.entry("pitch-cut.ymxr", 4127),
            Map.entry("pitch-deferred.ymxr", 4128),
            Map.entry("pitch.ymxr", 2248),
            Map.entry("retune.ymxr", 55),
            Map.entry("sync-copies.ymxr", 4950),
            Map.entry("sync-even.ymxr", 2252),
            Map.entry("sync-heads.ymxr", 3004),
            Map.entry("sync-start-copies.ymxr", 7750),
            Map.entry("sync-starts.ymxr", 625),
            Map.entry("sync-targets.ymxr", 6750),
            Map.entry("sync-volume.ymxr", 2250),
            Map.entry("sync.ymxr", 4875),
            Map.entry("synergy.ymxr", 1197),
            Map.entry("voices.ymxr", 47));

    /** The reads in each tune of deferred-starts.json, in their order. */
    private static final int[] DEFERRED_READS = {125, 125, 250, 125, 250, 125, 125, 125,
            125, 250, 125, 125, 125, 250, 375, 875, 375, 625, 875, 750};

    /** The reads in p1 to p14. The one of a recut, for a start that the model
     *  has not followed yet, is not counted if the select is not 0. */
    private static final int[] PROBE_READS = {250, 250, 250, 250, 500, 500, 500, 750, 750,
            500, 500, 750, 1000, 1000};

    /** The reads in w1, a remap after the end of a source whose start the
     *  model does not follow. */
    private static final int WARNED_READS = 750;

    /** The reads in s12, s2 and s13, a remap and a select after the end of a
     *  source that was started without a reset of the place. In s12 a source
     *  that repeats runs before it, in s2 there is none, and in s13 it is copy
     *  from frame through a transformation. */
    private static final int[] LOOP_READS = {1000, 750, 3};

    /** The first frame with a wrong read in w1, on Timer A. After it there is
     *  one in every 12 frames. */
    private static final int WARNED_FIRST = 3;

    /** The reads in c4, c4p, c4b and c5, with copy from frame beside a
     *  deferred start. */
    private static final int[] COPY_READS = {500, 500, 1000, 1126};

    /** The reads in h1 to h6, with sources of two columns on setNoiseA and
     *  copy from frame on syncToneC. */
    private static final int[] COLUMN_READS = {0, 376, 376, 376, 751, 751};

    /** The reads in s15, a remap after the end of a source with a recut and a
     *  mapping. */
    private static final int RESOLVE_READS = 1001;

    /** The reads in c6 and c7, with a restore of the timer on which copy from
     *  frame runs. */
    private static final int[] RESTORED_READS = {2, 1000};

    /** The reads in q1 to q12, with timer changes. */
    private static final int[] ROW_READS = {500, 0, 0, 0, 0, 1000, 250, 0, 500, 250, 500,
            250};

    /** The reads in g1 to g7, with the gap to a square or to a source of one
     *  row. */
    private static final int[] GAP_READS = {751, 751, 563, 751, 751, 563, 751};

    /** The first frame with a wrong read in g7, on Timer A. After it there is
     *  one in every 16 frames. */
    private static final int GAP_FIRST = 11;

    /** The reads in d1 to d17: a deferred start after a timer change or a
     *  recut, or after the end of a source that a switch started, and a
     *  switch to a square with a cut. */
    private static final int[] DEFERRED_ROW_READS = {751, 563, 751, 939, 939, 751, 939, 751,
            751, 751, 563, 751, 1126, 752, 834, 750, 500};

    /** The reads in n1 to n6, with rows that write the timer while a deferred
     *  start is waiting. */
    private static final int[] PENDING_ROW_READS = {1500, 1500, 2000, 2125, 1625, 1875};

    /** The reads in m1 to m5, with rows that drop a deferred start before its
     *  switch. */
    private static final int[] DROPPED_READS = {1875, 2250, 2125, 2125, 2000};

    /** The reads in r1 to r6, with a restore of a timer that a later row
     *  claims again. */
    private static final int[] RESTORED_START_READS = {1, 2, 2, 1, 2, 3};

    /** The reads in e1 to e10, with a marker before the last row of the
     *  falling source. */
    private static final int[] MARKER_READS = {250, 0, 250, 250, 750, 750, 752, 751, 500,
            500};

    /** The row of the falling source with the extra marker in e1 to e10. */
    private static final int MARKED = 5;

    /** The reads in u1 to u4, starts after the end of a source. */
    private static final int[] LATER_READS = {1250, 1500, 750, 1250};

    /** A row that sets rate columns after the end of a source that plays
     *  once: the first word of the title, the effect, the row, the control
     *  and the count. */
    private record Late(String named, int effect, int row, int control, int count) {
    }

    /** The changes after the end of a source. The converter leaves their
     *  columns unset, and the one of release 0.45.0 set them, so the model
     *  still has to follow such rows. */
    private static final List<Late> LATE = List.of(new Late("s12", 0, 4, 0xA7, 255),
            new Late("s2", 0, 2, 0xA7, 255), new Late("s15", 0, 5, 0xA7, 255),
            new Late("e2", 0, 6, 0, 100), new Late("q4", 0, 5, 0xC4, 100),
            new Late("q7", 2, 5, 0, 40));

    /** The tune file of each structure in a file of ym/ticked, as
     *  {@code ymxs-to-ymxr} writes it, with the rows of {@link #LATE}. */
    static List<byte[]> files(String name) throws IOException {
        return files(name, Tune.DTX3);
    }

    /** The same, with the table in {@code variant}. */
    private static List<byte[]> files(String name, Tune.Variant variant) throws IOException {
        List<byte[]> out = new ArrayList<>();
        for (Multi multi : Text.readAll(Files.readString(TICKED.resolve(name)))) {
            for (org.ymxs.YMXS.Tune tune : multi.tunes()) {
                Report report = new Report(false);
                Schema.Made made = Schema.of(Padding.toUnit(tune, variant.unit(), report));
                for (Late one : LATE) {
                    if (tune.metadata().title().startsWith(one.named() + " ")) {
                        int at = Columns.EFFECT + 4 * one.effect();
                        made.columns().column[at + 2][one.row()] = (byte) one.control();
                        made.columns().column[at + 3][one.row()] = (byte) one.count();
                    }
                }
                out.add(Tune.write(made.columns(), made.sources(), made.rate(),
                        variant.unit(), 1, Tune.CHOOSE, Tune.packers(variant, false, 0),
                        report, tune.metadata().title()).file());
            }
        }
        return out;
    }

    /** The same, as tunes that have been read. */
    static List<TuneFile> tunes(String name) throws IOException {
        return files(name).stream().map(TuneFile::read).toList();
    }

    /** The core that the tools select for {@code tune} alone, complete. */
    private static Ticked.Core core(TuneFile tune) {
        int effects = tune.effects();
        boolean mapped = (effects & (Columns.MAPS | Columns.CUTS | Columns.COPIES
                | Columns.PITCHES)) != 0;
        return Ticked.Core.carried(mapped, (effects & Columns.DEFERS) != 0);
    }

    /** Runs the model over the frames of the rig. */
    private static Ticked.Run run(TuneFile tune) {
        Ticked.Run run = Ticked.run(tune, Ticked.length(tune.frameRate()), core(tune),
                Ticked.FRAMES);
        assertNotNull(run, "the model reads the tune");
        return run;
    }

    /** A wrong read of Timer A in frame {@code first}, and in every 12th
     *  frame after it, up to the last one of the rig. */
    private static List<Ticked.Read> everyTwelfth(int first) {
        return every(first, 12);
    }

    /** A wrong read of Timer A in frame {@code first}, and then every
     *  {@code rows} frames, up to the last one of the rig. */
    private static List<Ticked.Read> every(int first, int rows) {
        return IntStream.iterate(first, f -> f < Ticked.FRAMES, f -> f + rows)
                .mapToObj(f -> new Ticked.Read(f, 0)).toList();
    }

    @Test
    void theKitHasTheReadsOfTheRigAndAnswersEachAsTheTimer() throws IOException {
        List<Path> files;
        try (Stream<Path> at = Files.list(KIT)) {
            // every tune except the one with a version that the readers do
            // not know
            files = at.filter(one -> one.toString().endsWith(".ymxr")
                    && !one.endsWith("wrong-version.ymxr")).sorted().toList();
        }
        assertEquals(32, files.size(), "the kit's tunes");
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

    /** A recut can read a select that is not 0 for a start that the model has
     *  not followed yet, and this read is not counted (buffer.S,
     *  ymxr_bxhead). In p1, a recut to the cut (0, 2) comes after the end of
     *  the source, when the select is 4, and there must not be a warning. */
    @Test
    void aRecutOfAStartTheModelHasNotReadWarnsOfNoRead() throws IOException {
        List<TuneFile> tunes = tunes("probes.json").subList(0, 1);
        assertEquals(List.of(), Ticked.warnings(tunes,
                List.of(new long[] {Ticked.length(50)}), core(tunes.get(0))));
    }

    /** w1: a row that only writes the count makes the model lose the count of
     *  the timer, here for a source that repeats. The model then cannot
     *  follow the next start, of a source that plays once, because it leaves
     *  the place as it is. A remap after the end of that source reads the
     *  select, which is wrong, and gets a warning. */
    @Test
    void aRemapAfterAStartTheModelDoesNotFollowWarns() throws IOException {
        List<TuneFile> tunes = tunes("warned.json");
        assertEquals(1, tunes.size(), "w1");
        Ticked.Run run = run(tunes.get(0));
        assertEquals(WARNED_READS, run.reads(), "w1: the reads");
        assertEquals(everyTwelfth(WARNED_FIRST), run.otherwise(), "w1");
    }

    /** w2: its source ends at a time between L0 of 108 Hz and 22,784 MFP
     *  cycles, which is the length of a frame in a program with Timer C. With
     *  L0 every read of the model is right, and in the program the read of
     *  the remap is wrong. */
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

    /** A source that plays once and starts without a reset of the place. In
     *  s12 it comes after a source that repeats, whose start reset the timer
     *  and the place. The model counts the place of that source from its
     *  start, and can follow the new one (emits.S, ETAKES). s2 has the same
     *  start without a source before it. In s13 copy from frame through a
     *  transformation comes before it. */
    @Test
    void aStartAfterASourceThatLoopsHasTheReadsOfTheRigAndAnswersEachAsTheTimer()
            throws IOException {
        List<TuneFile> tunes = tunes("loops.json");
        assertEquals(LOOP_READS.length, tunes.size(), "s12, s2 and s13");
        for (int i = 0; i < tunes.size(); i++) {
            Ticked.Run run = run(tunes.get(i));
            String named = List.of("s12", "s2", "s13").get(i);
            assertEquals(LOOP_READS[i], run.reads(), named + ": the reads");
            assertEquals(List.of(), run.otherwise(), named);
        }
    }

    /** u1 to u4: a source that plays once has ended, and a row starts another
     *  one with a new prescaler and count, without a reset of both the timer
     *  and the place. In all but u3 that row reads the select, in u2 for the
     *  sync at the start. The start of the first source is still to be
     *  resolved then. */
    @Test
    void aLaterStartWithAnotherRateHasTheReadsOfTheRig() throws IOException {
        List<TuneFile> tunes = tunes("later-starts.json");
        assertEquals(LATER_READS.length, tunes.size(), "u1 to u4");
        for (int i = 0; i < tunes.size(); i++) {
            Ticked.Run run = run(tunes.get(i));
            String named = "u" + (i + 1);
            assertEquals(LATER_READS[i], run.reads(), named + ": the reads");
            assertEquals(List.of(), run.otherwise(), named);
        }
    }

    /** Copy from frame together with deferred starts, on the core with
     *  lookups and deferred starts. c4 has a read in the frame of a start
     *  that the model has not followed yet. c4p and c5 have one and two
     *  deferred starts after a change of the rate, which the model follows
     *  for copy from frame. In c4b, copy from frame gets a new target while a
     *  deferred start waits on another timer. In the player without the ring,
     *  the check for copy from frame does not restart or change any effect in
     *  a frame in which a start waits. The code of the frame then reads the
     *  select in the same places as in the rig. */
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

    /** The restores in c6 and c7 are of the timer on which copy from frame
     *  runs. The frame after a row with an entry of the claim list reads the
     *  records of all effects again. */
    @Test
    void aRestoreOfATimerOfCopyFromFrameHasTheReadsOfTheRig() throws IOException {
        List<TuneFile> tunes = tunes("restored-copies.json");
        assertEquals(RESTORED_READS.length, tunes.size(), "c6 and c7");
        for (int i = 0; i < tunes.size(); i++) {
            Ticked.Run run = run(tunes.get(i));
            assertEquals(RESTORED_READS[i], run.reads(), "c" + (i + 6) + ": the reads");
            assertEquals(List.of(), run.otherwise(), "c" + (i + 6));
        }
    }

    /** A target whose first register does not have the first column of the
     *  source: the second column on setNoiseA (h1 to h4), and the frame value
     *  of register 4 for copy from frame on syncToneC (h5, h6). h1 does not
     *  have a deferred start, and the others have two. */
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

    /** s15: a remap after the end of a source with a recut and a mapping. The
     *  resolve of the recuts finds that the source ended in this frame or
     *  before it, and writes the select. That is the first access to the
     *  select in the frame, in each pass except the first. */
    @Test
    void aResolvePastTheHaltWritesTheSelect() throws IOException {
        List<TuneFile> tunes = tunes("resolves.json");
        assertEquals(1, tunes.size(), "s15");
        Ticked.Run run = run(tunes.get(0));
        assertEquals(RESOLVE_READS, run.reads(), "s15: the reads");
        assertEquals(List.of(), run.otherwise(), "s15");
    }

    /** A row that changes the timer of a source that plays once without a
     *  start, and a start that does not reset the timer or the place. The
     *  model follows the timer from that row, and every read must be right.
     */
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

    /** The gap from a source that plays once to a square or to a source of
     *  one row, and back, and a first start of a square without resets (g1 to
     *  g6). The model counts the place of the source that repeats from the
     *  row, and every read must be right. In g7, the gap from a square to a
     *  square makes the model lose the count, in a tune without deferred
     *  starts, so the read of the select after the end of the source gets a
     *  warning. */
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

    /** A deferred start after a timer change, a recut or a switch, or after
     *  the end of a source that a switch started. The model calculates the
     *  time of the start from the timer that it follows, and every read must
     *  be right. After a switch to a square with a cut of its second row, the
     *  place must be that row. */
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

    /** A row that writes the count or the select of the running timer while a
     *  deferred start is waiting (SPEC.md 4.8), the rows after the switch,
     *  and a switch to the rows of a cut. The model has separate counts for
     *  the waiting start and for the running timer, and ends a source that
     *  plays once at the last row of the cut. Every read must be right. */
    @Test
    void aRowWhileAStartIsPendingHasTheReadsOfTheRigAndAnswersEachAsTheTimer()
            throws IOException {
        List<TuneFile> tunes = tunes("pending-rows.json");
        assertEquals(PENDING_ROW_READS.length, tunes.size(), "n1 to n6");
        for (int i = 0; i < tunes.size(); i++) {
            String named = "n" + (i + 1);
            assertTrue(core(tunes.get(i)).defers(), named + " defers");
            Ticked.Run run = run(tunes.get(i));
            assertEquals(PENDING_ROW_READS[i], run.reads(), named + ": the reads");
            assertEquals(List.of(), run.otherwise(), named);
        }
    }

    /** A start and a stop that drop a deferred start before its switch
     *  (SPEC.md 4.8). The model still follows the running timer, and finds
     *  the end of the source that a later row starts. Every read must be
     *  right. */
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

    /** A restore of a timer that a later row claims again (SPEC.md 4.1.1). The
     *  model stops the effect at the restore and drops its pending start, so
     *  a later start goes on from the place there. Every read must be right. */
    @Test
    void aRestoreStopsTheEffectInTheModel() throws IOException {
        List<TuneFile> tunes = tunes("restored-starts.json");
        assertEquals(RESTORED_START_READS.length, tunes.size(), "r1 to r6");
        for (int i = 0; i < tunes.size(); i++) {
            String named = "r" + (i + 1);
            assertTrue(core(tunes.get(i)).defers(), named + " defers");
            Ticked.Run run = run(tunes.get(i));
            assertEquals(RESTORED_START_READS[i], run.reads(), named + ": the reads");
            assertEquals(List.of(), run.otherwise(), named);
        }
    }

    /** A timer change, the gap and a remap for a falling source with an extra
     *  marker in row 5, where it ends (SPEC.md 3.2.2). The model follows the
     *  timer from the place to the first row with a marker, and every read
     *  must be right. e5 and e6 read the select after the end in that row,
     *  and before the time of the last row. In e9 and e10 the marker is not
     *  in the last column (SPEC.md 2.1). */
    @Test
    void aMarkerBeforeTheLastRowStopsTheFollowingAndEachReadIsTheTimers()
            throws IOException {
        List<byte[]> files = files("markers.json");
        assertEquals(MARKER_READS.length, files.size(), "e1 to e10");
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

    /** The first position of {@code part} in {@code file} from {@code from}
     *  on, or -1. */
    private static int find(byte[] file, byte[] part, int from) {
        for (int at = from; at + part.length <= file.length; at++) {
            if (Arrays.equals(file, at, at + part.length, part, 0, part.length)) {
                return at;
            }
        }
        return -1;
    }

    /** A warning lists the first five frames of a timer and the number of the
     *  others, then the next timer. If the file has several subtunes, it has
     *  the number of the subtune (tools.md 7.2). */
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

    /** An SNDH file only gets a warning with a buffered core, and the file is
     *  the same with the warning as without it. */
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

    /** The SNDH file of {@code files} with a buffered core. */
    private static byte[] buffered(List<byte[]> files, boolean link, Claims.Fill fill) {
        return Sndh.of(files, new Sndh.Options("a set", null, null, false, false,
                Sndh.Ticks.CHOSEN, Sndh.Asked.CHOSEN, link, null, fill, false, true));
    }

    /** Checks that each subtune of {@code sndh} is read as the same tune as
     *  its tune file, with the claims that {@code fill} adds, and that
     *  {@link Ticked#core} finds how the core was linked. */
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
            // the mark of version 14 and that of an empty claim list are left
            // out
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

    /** A subtune in an SNDH file must be read as the same tune as its tune
     *  file (Bound.read). This is tested with each tune of the kit alone,
     *  with those of 50 Hz as a set, and with each set of ym/ticked, whose
     *  subtunes share an image and sources. The core is linked or complete,
     *  the flags can add claims, and the tables are DTX3 to DTX7. */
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
                    new Tune.Variant(Dtx.DTX6, 0), new Tune.Variant(Dtx.DTX7, 0))) {
                List<byte[]> files = files(name, variant);
                for (boolean link : List.of(true, false)) {
                    reads(buffered(files, link, lazy), files, link, lazy,
                            name + " under " + variant);
                }
            }
        }
    }

    /** An SNDH file with a subtune that cannot be read does not get a
     *  warning: an offset in the subtune table after the end of the file, a
     *  bound tune without its magic, an image whose table does not start with
     *  DTX or has too many rows, a source in another variant than DTX1, and a
     *  file that is cut off after its core. */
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
        int index = tune + Bound.indexAt(Tune.getWord(sndh, tune + 4));
        byte[] zero = sndh.clone();
        zero[tune + (Tune.getLong(sndh, index) & ~Tune.COUNTED) + 3] = 0;
        assertEquals("variant 0 is not DTX1", assertThrows(IllegalArgumentException.class,
                () -> Bound.read(zero, tune)).getMessage());
        assertEquals(List.of(), Ticked.warnings(zero, null), "a source in DTX0");
        byte[] rows = sndh.clone();
        Tune.putLong(rows, packed + 4, Tune.MOST_ROWS + 64);
        assertEquals("the table is 1048832 rows, and a tune's table is 1048768 at most"
                + " (SPEC.md 3.3.3)", assertThrows(IllegalArgumentException.class,
                () -> Bound.read(rows, tune)).getMessage());
        assertEquals(List.of(), Ticked.warnings(rows, null), "a table with too many rows");
        for (int end = table; end < packed + 64; end++) {
            assertEquals(List.of(), Ticked.warnings(Arrays.copyOf(sndh, end), null),
                    end + " bytes");
        }
    }
}
