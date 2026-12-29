package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.ymxr.Version12.Effect;
import org.ymxr.Version12.OneConnection;
import org.ymxr.Version12.Row;
import org.ymxr.Version12.Single;
import org.ymxr.Version12.Start;
import org.ymxr.Version12.Timing;
import org.ymxr.Version12.Transformation;
import org.ymxs.Chip;
import org.ymxs.YMXS.Register;
import org.ymxs.YMXS.Timer;

/**
 * Tests which effects of a linked player have a handler for each row of a
 * short loop (Loops; doc/LINKER.md, Short loops). ParityTest links the same
 * tunes in both trees.
 */
final class LoopsTest {

    /** The number of rows of each tune. It repeats from row 0, so a start in
     *  that row comes once in every 50 frames. */
    private static final int ROWS = 50;

    /** A prescaler and a count, and the number of ticks in a frame of 50 Hz
     *  that they set. */
    private record Rate(int divisor, int count, int ticks) {
    }

    private static final Rate ONE = new Rate(64, 0, 3);
    private static final Rate FOUR = new Rate(64, 192, 4);
    private static final Rate SIX = new Rate(64, 128, 6);
    private static final Rate TWO = new Rate(200, 123, 2);
    private static final Rate FAST = new Rate(4, 0, 48);

    private static final Transformation HALF = new Transformation("half",
            IntStream.range(0, 32).mapToObj(v -> v / 2).toList());

    /** The source of a timer, its rate, whether every row starts it again,
     *  and whether it goes through {@link #HALF}. */
    private record Voice(Single source, Rate rate, boolean every, boolean mapped) {
    }

    private static Voice voice(int rows, Rate rate) {
        return new Voice(loop(rows), rate, false, false);
    }

    /** A source of this many rows, with one column, that repeats from row
     *  0. */
    private static Single loop(int rows) {
        return Version12.repeating("loop of " + rows,
                IntStream.range(0, rows).mapToObj(r -> 15 - r % 16).toList(), 0);
    }

    private static final Map<Timer, Register> TARGETS = Map.of(Timer.A, Register.R8,
            Timer.D, Register.R9, Timer.B, Register.R10, Timer.C, Register.R6);

    /** A tune of {@link #ROWS} rows in which each timer has one source. */
    private static Version12.Tune tune(String title, Map<Timer, Voice> voices) {
        List<Row> rows = new ArrayList<>();
        for (int r = 0; r < ROWS; r++) {
            Map<Timer, Effect> effects = new LinkedHashMap<>();
            for (var one : voices.entrySet()) {
                Voice voice = one.getValue();
                if (r == 0 || voice.every()) {
                    effects.put(one.getKey(), new Start(new OneConnection(
                            Version12.setting(java.util.Objects.requireNonNull(
                                    TARGETS.get(one.getKey()))), voice.source()),
                            new Timing(Chip.prescaler(voice.rate().divisor()),
                                    voice.rate().count(), true, true), false,
                            voice.mapped() ? Version12.mapping(HALF) : Version12.NO_PARTS,
                            Version12.whole(voice.source())));
                }
            }
            rows.add(new Row(Map.of(), effects, Set.of(), Map.of()));
        }
        return new Version12.Tune(title, "", "LoopsTest", 50, Version12.repeating(rows, 0));
    }

    /** A tune in which two loops start in turn on Timer A, one in each row,
     *  without a reset of the timer or the place. */
    private static Version12.Tune turns(String title, int one, int two) {
        Single second = Version12.repeating("the other loop of " + two,
                IntStream.range(0, two).mapToObj(r -> r % 16).toList(), 0);
        List<Row> rows = new ArrayList<>();
        for (int r = 0; r < ROWS; r++) {
            Single source = r % 2 == 0 ? loop(one) : second;
            rows.add(new Row(Map.of(), Map.of(Timer.A, new Start(new OneConnection(
                    Version12.setting(Register.R8), source),
                    new Timing(Chip.prescaler(50), 66, false, false), false,
                    Version12.NO_PARTS, Version12.whole(source))), Set.of(), Map.of()));
        }
        return new Version12.Tune(title, "", "LoopsTest", 50, Version12.repeating(rows, 0));
    }

    /** A tune, and the effects of a player for it that have the handlers. */
    record Case(Version12.Tune tune, int effects) {
    }

    /**
     * The tunes. A start of a source of 8 rows with a reset of the place adds
     * 526 cycles over the same loop, which are 11 a frame with one start in 50
     * frames.
     *
     * <ul>
     * <li>With 6 ticks a frame, 8 rows save 146 cycles less 11, and with 4
     *     ticks 97 less 11.
     * <li>An effect with 2 ticks a frame saves 45 cycles less 11, which is
     *     enough beside another effect that saves more. One with 3 ticks and
     *     16 rows that starts in every row saves less than it adds.
     * <li>With a transformation, 4 ticks save 193 cycles.
     * <li>With 48 ticks a frame, the loop also saves more than a start in
     *     every row adds.
     * <li>A square that starts in every row adds 274 cycles a frame in a
     *     player with short loops. This is more than 6 ticks save, and less
     *     than 48.
     * <li>A square and a source of 17 rows are no short loops.
     * <li>Two loops in turn, with a start in every row and 15 ticks a frame. A
     *     start over a loop with another number of rows adds more than the
     *     ticks save. If both have 4 rows, it adds 58.
     * </ul>
     */
    static List<Case> cases() {
        Voice again = new Voice(loop(2), SIX, true, false);
        return List.of(
                new Case(tune("6 ticks", Map.of(Timer.A, voice(8, SIX))), 1),
                new Case(tune("4 ticks", Map.of(Timer.A, voice(8, FOUR))), 0),
                new Case(tune("a second effect", Map.of(Timer.A, voice(3, SIX),
                        Timer.D, voice(8, TWO))), 3),
                new Case(tune("one that starts in every row", Map.of(Timer.B, voice(12, SIX),
                        Timer.C, new Voice(loop(16), ONE, true, false))), 4),
                new Case(tune("mapped", Map.of(Timer.D,
                        new Voice(loop(16), FOUR, false, true))), 2),
                new Case(tune("a start in every row", Map.of(Timer.A,
                        new Voice(loop(8), FAST, true, false))), 1),
                new Case(tune("a square beside 6 ticks", Map.of(Timer.A, voice(8, SIX),
                        Timer.B, again)), 0),
                new Case(tune("a square beside 48 ticks", Map.of(Timer.C, voice(4, FAST),
                        Timer.B, again)), 8),
                new Case(tune("a square", Map.of(Timer.A, voice(2, FAST))), 0),
                new Case(tune("17 rows", Map.of(Timer.A, voice(17, FAST))), 0),
                new Case(turns("3 and 4 rows", 3, 4), 0),
                new Case(turns("4 and 5 rows", 4, 5), 0),
                new Case(turns("4 and 4 rows", 4, 4), 1));
    }

    /** A tune with a source of this many rows at 1,536 ticks a frame. */
    static TuneFile fast(int rows, boolean mapped) {
        return read(tune("fast", Map.of(Timer.A,
                new Voice(loop(rows), new Rate(4, 8, 1536), false, mapped))));
    }

    private static TuneFile read(Version12.Tune tune) {
        return TuneFile.read(ConformanceTest.schema(tune).file());
    }

    @Test
    void anEffectHasTheHandlersIfTheySaveEnough() {
        for (Case one : cases()) {
            assertEquals(one.effects(), Loops.effects(List.of(read(one.tune()))),
                    one.tune().title());
        }
    }

    /** The mean is over the frames of all tunes in the file. A tune without
     *  effects beside the first tune halves what its loops save. */
    @Test
    void theMeanIsOverAllTunesOfTheFile() {
        TuneFile loops = read(cases().getFirst().tune());
        TuneFile silent = read(tune("silent", Map.of()));
        assertEquals(1, Loops.effects(List.of(loops)));
        assertEquals(1, Loops.effects(List.of(loops, loops)));
        assertEquals(0, Loops.effects(List.of(loops, silent)));
        assertEquals(0, Loops.effects(List.of(silent)));
        assertEquals(0, Loops.effects(List.of()));
    }

    /** A short loop has 3 to 16 rows, one column and a marker, and repeats
     *  from row 0. */
    @Test
    void aShortLoopHasThreeToSixteenRows() throws IOException {
        for (int rows = 1; rows < 20; rows++) {
            TuneFile tune = read(tune("rows", Map.of(Timer.A, voice(rows, SIX))));
            assertEquals(rows > 2 && rows < 17, Loops.in(tune, 1), rows + " rows");
            assertTrue(!Loops.in(tune, 0) && !Loops.in(tune, 2), "a source of the file");
        }
        Single later = Version12.repeating("later", List.of(15, 12, 9, 6), 1);
        Single once = Version12.once("once", List.of(15, 12, 9, 6));
        for (Single source : List.of(later, once)) {
            assertTrue(!Loops.in(read(tune("another end", Map.of(Timer.A,
                    new Voice(source, SIX, false, false)))), 1), source.name());
        }
        // a cut plays a part of any source, so the tune has the counted
        // handlers
        TuneFile cut = TuneFile.read(LinkTest.cutAlone());
        assertEquals(6, cut.sources().getFirst().rows());
        assertTrue(!Loops.in(cut, 1), "a tune with cuts");
        // l4 and l6 of ym/load: two columns, and a counted source
        List<TuneFile> loads = TickedTest.tunes("../load/loads.json");
        assertTrue(Loops.in(loads.get(2), 1), "l3");
        assertTrue(!Loops.in(loads.get(3), 1), "l4");
        assertTrue(!Loops.in(loads.get(5), 1), "l6");
    }

    /** A complete core does not play with these handlers, and a core with
     *  deferred starts or with the ring does not have them. */
    @Test
    void onlyALinkedCoreWithoutDeferredStartsAndWithoutTheRingHasThem() {
        List<TuneFile> tunes = List.of(read(cases().getFirst().tune()));
        for (int set = 0; set < 8; set++) {
            boolean link = (set & 1) != 0;
            boolean buffered = (set & 2) != 0;
            boolean defers = (set & 4) != 0;
            Sndh.Options options = new Sndh.Options("loops", null, null, false, false,
                    Sndh.Ticks.CHOSEN, Sndh.Asked.CHOSEN, link, null, Claims.Fill.NONE, false,
                    buffered);
            assertEquals(set == 1 ? 1 : 0, Sndh.loops(options, defers, tunes), "set " + set);
        }
    }

    /** The handlers of a short loop have the results of the transformation,
     *  so its page is only in the list for every player. */
    @Test
    void aShortLoopThroughATransformationNeedsNoPage() {
        Case one = cases().get(4);
        assertEquals("mapped", one.tune().title());
        TuneFile mapped = read(one.tune());
        assertEquals(List.of("lk1", "lk"), lookups(mapped, 0));
        assertEquals(List.of(), lookups(mapped, 2));
        int with = Pages.of(mapped).length;
        assertTrue(Pages.of(mapped, 2).length < with, "the list without the page");
        assertEquals(with, Pages.of(mapped, 1).length, "the handlers of another effect");
    }

    private static List<String> lookups(TuneFile tune, int loops) {
        return Link.blocks(List.of(tune), loops, false).stream()
                .filter(block -> Link.LOOKUPS.contains(block.replaceAll("[0-3]$", "")))
                .sorted(java.util.Comparator.comparing(String::length).reversed()).toList();
    }

    /** The core in an SNDH file must be the one that is linked with these
     *  handlers. */
    @Test
    void theFileHasTheCoreWithTheHandlers() {
        byte[] file = ConformanceTest.schema(cases().get(2).tune()).file();
        Sndh.Options linked = new Sndh.Options("loops", null, null, false, false,
                Sndh.Ticks.CHOSEN, Sndh.Asked.CHOSEN, true);
        byte[] sndh = Sndh.of(List.of(file), linked);
        int at = Tune.getWord(sndh, 2) + 2;
        byte[] core = Link.link(Binaries.core(), Pieces.carried(Binaries.CORE),
                Link.blocks(List.of(TuneFile.read(file)), 3, false),
                List.of(TuneFile.read(file)));
        assertEquals(core.length, Tune.getLong(sndh, at + Sndh.CORE_TABLE_AT));
        // the longs at 28 and 32 are filled in
        assertArrayEquals(Arrays.copyOf(core, 28), Arrays.copyOfRange(sndh, at, at + 28));
        assertArrayEquals(Arrays.copyOfRange(core, 36, core.length),
                Arrays.copyOfRange(sndh, at + 36, at + core.length));
    }

    /** LINKER.md has the cycles of the model and the two limits. */
    @Test
    void theDocumentReadsTheModel() throws IOException {
        String doc = Files.readString(Path.of("doc/LINKER.md"));
        Map<String, int[]> figures = Map.ofEntries(
                Map.entry("Saved by a tick", Loops.TICK),
                Map.entry("Saved by the tick of the last row", Loops.LAST),
                Map.entry("The same for the highest effect", new int[] {
                    Loops.LAST[0] + Load.HIGHEST, Loops.LAST[1] + Load.HIGHEST}),
                Map.entry("Added by a start or a remap, for each row", Loops.ROW),
                Map.entry("Added by a start over a loop with as many rows", Loops.OVER),
                Map.entry("Added by any other start", Loops.START),
                Map.entry("Added if that start does not reset the place",
                        new int[] {Loops.KEPT, Loops.KEPT}),
                Map.entry("Added if the place is then not row 0",
                        new int[] {Loops.INSIDE, Loops.INSIDE}),
                Map.entry("Added if the last loop had another number of rows",
                        new int[] {Loops.CLOSED, Loops.CLOSED}),
                Map.entry("Added by a start of a square over a square", Loops.SQUARE_OVER),
                Map.entry("Added by a remap of a square",
                        new int[] {Loops.SQUARE_REMAP, Loops.SQUARE_REMAP}));
        for (var one : figures.entrySet()) {
            for (int mapped = 0; mapped < 2; mapped++) {
                assertEquals(one.getValue()[mapped],
                        Figures.value(doc, "Short loop", one.getKey(), mapped), one.getKey());
            }
        }
        assertEquals(Loops.TO_IDENTITY,
                Figures.value(doc, "Short loop", "Added by a remap to the identity", 0));
        assertEquals(Loops.FROM_IDENTITY,
                Figures.value(doc, "Short loop", "Added by a remap from the identity", 1));
        assertEquals(Loops.REMAP, Figures.value(doc, "Short loop",
                "Added by a remap between two transformations", 1));
        assertEquals(Loops.EACH, Figures.value(doc, "Least saving", "Of an effect in a frame", 0));
        assertEquals(Loops.LEAST, Figures.value(doc, "Least saving", "Of a player in a frame", 0));
        assertEquals(Loops.TICK[1], Loops.TICK[0] + Load.MAPPED);
        assertEquals(Loops.LAST[1], Loops.LAST[0] + Load.MAPPED);
    }

    /** performance.md has the cycles of a tick that plays a row of a short
     *  loop: those of a square, and what the model saves against the general
     *  handler. */
    @Test
    void theTicksOfTheDocumentAreThoseOfTheModel() throws IOException {
        String doc = Files.readString(Path.of("doc/performance.md"));
        String table = "A row of a short loop";
        for (int column = 0; column < 3; column++) {
            long row = Figures.value(doc, table, "A handler for each row", column);
            long general = Figures.value(doc, table, "The general handler", column);
            long mapped = Figures.value(doc, table, "The handler with the lookup", column);
            assertEquals(Loops.TICK[0], general - row);
            assertEquals(Loops.TICK[1], mapped - row);
            assertEquals(Loops.TICK[0], Figures.value(doc, table, "Saved", column));
            assertEquals(Loops.TICK[1],
                    Figures.value(doc, table, "Saved through a transformation", column));
        }
        String ticks = doc.substring(doc.indexOf("\n## A tick\n"),
                doc.indexOf("\n## A tick through a transformation\n"));
        assertEquals(Figures.row(ticks, "tick", "a square's two rows, no place stepped"),
                Figures.row(doc, table, "A handler for each row"));
        assertEquals(Figures.row(ticks, "tick", "a row written, the place stepped"),
                Figures.row(doc, table, "The general handler"));
    }
}
