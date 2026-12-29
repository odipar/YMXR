package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.zip.CRC32;
import org.junit.jupiter.api.Test;
import org.ymxr.Waits.TimerRow;

/** The starts that can still run while a deferred start waits. */
class WaitsTest {

    /** The start of a source at divisor 200 and count 122, a little less than
     *  half a frame at 50 Hz, with this number of rows and both resets. */
    private static TimerRow starting(int rows, boolean deferred) {
        TimerRow row = new TimerRow();
        row.starts = true;
        row.deferred = deferred;
        row.repeats = true;
        row.select = 7;
        row.count = 122;
        row.rows = rows;
        row.timer = true;
        row.place = true;
        return row;
    }

    /** This row with a change. */
    private static TimerRow with(TimerRow row, Consumer<TimerRow> change) {
        change.accept(row);
        return row;
    }

    /** The lists of the starts, of which each has the rows in one text such as
     *  {@code "- 0 0,1"} for no start, that of row 0, and two. */
    private static List<List<Integer>> lists(String text) {
        List<List<Integer>> lists = new ArrayList<>();
        for (String one : text.split(" ")) {
            List<Integer> list = new ArrayList<>();
            for (String row : one.equals("-") ? new String[0] : one.split(",")) {
                list.add(Integer.parseInt(row));
            }
            lists.add(list);
        }
        return lists;
    }

    private static Waits waits(int repeat, List<TimerRow> rows) {
        return Waits.of(rows.size(), repeat, 50, (pass, row) -> rows.get(row));
    }

    /** Checks {@code after} in the first pass and in the loop. */
    private static void after(String name, String once, String again, int repeat,
                              TimerRow... rows) {
        assertEquals(List.of(lists(once), lists(again)), waits(repeat, List.of(rows)).after(),
                name);
    }

    /** Checks {@code places} in the first pass and in the loop. */
    private static void places(String name, String once, String again, int repeat,
                               TimerRow... rows) {
        assertEquals(List.of(lists(once), lists(again)), waits(repeat, List.of(rows)).places(),
                name);
    }

    private static void after(String name, String both, TimerRow... rows) {
        after(name, both, both, rows.length, rows);
    }

    private static void places(String name, String both, TimerRow... rows) {
        places(name, both, both, rows.length, rows);
    }

    private final TimerRow left = new TimerRow();
    private final TimerRow stops = with(new TimerRow(), row -> row.stops = true);
    private final TimerRow restores = with(new TimerRow(), row -> row.restores = true);
    private final TimerRow plays = starting(4, false);
    private final TimerRow waits = starting(4, true);
    private final TimerRow once = with(starting(4, false), row -> row.repeats = false);

    /** Each of these tables has the rows in which a source before a deferred
     *  start can still run. A start waits for the ticks of the rows and one
     *  more. */
    @Test
    void aDeferredStartWaitsForTheRowsOfTheSource() {
        TimerRow resets = with(new TimerRow(), row -> row.timer = true);
        after("4 rows and one tick are 2.5 frames", "- 0 0 0 - -",
                plays, waits, left, left, left, left);
        after("a reset of the timer adds a tick, and 3 frames end before row 4",
                "- 0 0 0 - -", plays, waits, resets, left, left, left);
        after("two resets add two", "- 0 0 0 0 -", plays, waits, resets, resets, left, left);
        after("the ticks that are left have the new rate", "- 0 0 - - -",
                plays, waits, with(new TimerRow(), row -> row.count = 41), left, left, left);
        after("a slower rate", "- 0 0 0 0 - - -", plays, waits,
                with(new TimerRow(), row -> row.count = 244), left, left, left, left, left);
        after("a reset of the place starts the rows again", "- 0 0 0 0 0 - -", plays, waits,
                left, with(new TimerRow(), row -> row.place = true), left, left, left, left);
        after("another cut has other rows", "- 0 0 0 0 0 0 - -", plays, waits,
                with(new TimerRow(), row -> row.rows = 8), left, left, left, left, left, left);
        after("1.997 frames, and one tick more for each 512 rows", "- 0 0 0 -",
                with(starting(2972, false), row -> {
                    row.select = 1;
                    row.count = 8;
                }), waits, left, left, left);
        after("a stop ends the wait", "- 0 - -", plays, waits, stops, left);
        after("a restore ends it after the row", "- 0 0 -", plays, waits, restores, left);
        after("an immediate start ends it", "- 0 - -", plays, waits, plays, left);
        after("a second deferred start can come after the switch to the first",
                "- 0 0,1 0,1 1 - -", plays, waits, waits, left, left, left, left);
        after("it does not come before the switch if that is certain", "- 0 0 0 1 1 1 -",
                plays, waits, left, left, waits, left, left, left);
        after("on a stopped timer it does not wait", "- - - -", waits, left, stops, left);
        after("a source that plays once can still run, or has ended", "- - 0 -",
                once, left, waits, left);
        after("it has ended for certain", "- - - - -", once, left, left, waits, left);
        after("the start waits through the wrap", "- - - 0", "- - - 0", 0,
                plays, left, left, waits);
        after("the start waits in the rows after the wrap", "- - - 0", "- 0,3 0,3 3", 1,
                plays, left, left, waits);
        after("the period of the source before it goes on", "- 0 0,1 0,1 1 - -", plays,
                with(starting(4, true), row -> row.timer = false),
                with(starting(4, true), row -> row.count = 41), left, left, left, left);
        TimerRow slow = with(starting(4, true), row -> row.count = 244);
        TimerRow faster = with(new TimerRow(), row -> row.count = 41);
        after("a start that leaves the rate has that of the timer, which can be the slow one",
                "- 0 0 - 3 3 3 3 3 -", plays, slow, faster, with(starting(4, false), row -> {
                    row.select = -1;
                    row.count = -1;
                    row.timer = false;
                }), waits, left, left, left, left, left);
        after("a start that sets the count alone", "- 0 0 - 3 -", plays, slow, faster,
                with(starting(4, false), row -> {
                    row.select = -1;
                    row.count = 41;
                    row.timer = false;
                }), waits, left);
    }

    /** The place of a timer is that of the last source that ran. A stop, a
     *  restore and an immediate start each end a wait, and it is then not known
     *  whether the deferred start was performed. The next start is performed for
     *  certain, except a deferred one on a timer that runs. */
    @Test
    void theSourcesThatCanBeTheLastOne() {
        places("a stop", "- - 0 0 0 0 -", plays, waits, stops, left, stops, plays, left);
        places("a stop after the switch", "- - 0 0 - - -", plays, waits, left, left, stops,
                plays, left);
        places("a restore", "- - 0 0 0", plays, waits, restores, left, waits);
        places("a restore in the row of the start", "- - 0 0", plays,
                with(starting(4, true), row -> row.restores = true), left, plays);
        places("an immediate start", "- - 0 - -", plays, waits, plays, plays, left);
        places("two deferred starts", "- - 0 0,1 0,1", plays, waits, waits, stops, plays);
        places("a stop before the wrap", "- - 0", "0 - 0", 0, plays, waits, stops);
        // In the first pass the rate is faster, and the wait ends before the stop.
        List<TimerRow> rows = List.of(plays, waits, left, stops);
        TimerRow quick = with(starting(4, false), row -> row.count = 41);
        assertEquals(List.of(lists("- - - -"), lists("0 - 0 0")), Waits.of(4, 0, 50,
                (pass, row) -> pass == 0 && row == 0 ? quick : rows.get(row)).places(),
                "a stop in the loop");
    }

    /** The numbers of a sequence that depends on its first value, the same as in
     *  the Go test. */
    private static final class Sequence {

        private int state;

        Sequence(int first) {
            state = first;
        }

        int below(int most) {
            state = state * 1664525 + 1013904223;
            return (state >>> 16) % most;
        }

        boolean one(int faces) {
            return below(faces) == 0;
        }
    }

    /** A row for a timer. Most rows are changes without an effect. One start in
     *  four leaves the select as it is, and one in four the count. */
    private static TimerRow random(Sequence s) {
        TimerRow row = new TimerRow();
        switch (s.below(8)) {
            case 0, 1, 2 -> {
                row.starts = true;
                row.deferred = !s.one(3);
                row.repeats = !s.one(4);
                row.select = 1 + s.below(7);
                row.count = s.below(256);
                row.rows = 1 + s.below(new int[] {4, 64, 3000}[s.below(3)]);
                row.timer = s.one(2);
                row.place = s.one(2);
                row.select = s.one(4) ? -1 : row.select;
                row.count = s.one(4) ? -1 : row.count;
            }
            case 3 -> {
                if (s.one(2)) {
                    row.select = 1 + s.below(7);
                }
                if (s.one(2)) {
                    row.count = s.below(256);
                }
                if (s.one(6)) {
                    row.rows = 1 + s.below(16);
                }
                row.timer = s.one(3);
                row.place = s.one(6);
            }
            case 4 -> row.stops = s.one(6);
            default -> { }
        }
        row.restores = s.one(40);
        return row;
    }

    /** Plays the rows of a timer in units of which a frame has
     *  {@link Columns#MFP}. The row of a source is that of its start, or -1 if
     *  the timer is stopped. {@code last} has the row of the source that ran
     *  last, also after a stop. {@code keptSelect} and {@code keptCount} are
     *  the last ones that a row set. */
    private static final class Player {

        static final int RATE = 50;

        final Sequence s;
        long next;
        TimerRow runs = new TimerRow();
        TimerRow waits = new TimerRow();
        int keptSelect = Columns.PRESCALER.length - 1;
        int keptCount;
        int row = -1;
        int pending = -1;
        int last = -1;
        int place;
        int rows;
        int select;
        int count;
        long divisor = 1;

        Player(Sequence s) {
            this.s = s;
        }

        /** Sets a rate at this time. A new divisor applies to the steps that are
         *  left of the period, and a new count is used from the next period
         *  on. */
        void sets(long now, boolean resets) {
            long by = (long) Columns.PRESCALER[select] * RATE;
            if (resets) {
                next = now + by * steps();
            } else if (by != divisor) {
                next = now + (next - now + divisor - 1) / divisor * by;
            }
            divisor = by;
        }

        int steps() {
            return count == 0 ? 256 : count;
        }

        /** Connects a source at this time. The place is random without a
         *  reset. */
        void connects(long now, int f, TimerRow start) {
            boolean stopped = row < 0;
            runs = start;
            row = f;
            last = f;
            rows = start.rows;
            pending = -1;
            place = s.below(rows);
            if (start.place) {
                place = 0;
            }
            select = start.select;
            count = start.count;
            sets(now, start.timer || stopped);
        }

        /** The start with its rate. An immediate one on a timer that runs can
         *  leave the rate as it is, and any other one then has the kept one. */
        TimerRow rated(TimerRow start) {
            boolean goes = row >= 0 && !start.deferred;
            TimerRow out = starting(start.rows, start.deferred);
            out.repeats = start.repeats;
            out.timer = start.timer;
            out.place = start.place;
            out.select = start.select >= 0 ? start.select : goes ? select : keptSelect;
            out.count = start.count >= 0 ? start.count : goes ? count : keptCount;
            return out;
        }

        /** Performs a row at this time. */
        void plays(long now, int f, TimerRow operation) {
            keptSelect = operation.select >= 0 ? operation.select : keptSelect;
            keptCount = operation.count >= 0 ? operation.count : keptCount;
            if (operation.stops) {
                stops();
            } else if (operation.starts && operation.deferred && row >= 0) {
                waits = rated(operation);
                pending = f;
            } else if (operation.starts) {
                connects(now, f, rated(operation));
            } else if (row >= 0) {
                select = operation.select >= 0 ? operation.select : select;
                count = operation.count >= 0 ? operation.count : count;
                sets(now, operation.timer);
                rows = operation.rows >= 0 ? operation.rows : rows;
                place = operation.place || place >= rows ? 0 : place;
            }
        }

        void stops() {
            row = -1;
            pending = -1;
        }

        /** Plays the ticks before this time. */
        void ticks(long end) {
            while (row >= 0 && next < end) {
                long now = next;
                next += divisor * steps();
                if (place < rows - 1) {
                    place++;
                } else if (pending >= 0) {
                    connects(now, pending, waits);
                } else if (runs.repeats) {
                    place = 0;
                } else {
                    row = -1;
                }
            }
        }
    }

    /**
     * A timer that plays random rows must not have a source before a deferred
     * start in a row where the lists do not have it. Before a row, the source
     * that ran last must be that of the last start, or one in the list for the
     * place. A frame is a thousandth shorter here than at 50 Hz, and a row comes
     * up to a sixteenth of a frame later. The lists are those of the Go test.
     */
    @Test
    void noStartWaitsLongerThanTheLists() {
        CRC32 sum = new CRC32();
        int waits = 0;
        int longest = 0;
        int others = 0;
        for (int seed = 0; seed < 3000; seed++) {
            Sequence s = new Sequence(seed);
            int size = 1 + s.below(30);
            List<TimerRow> rows = new ArrayList<>();
            for (int f = 0; f < size; f++) {
                rows.add(random(s));
            }
            int repeat = s.below(size + 1);
            Waits found = waits(repeat, rows);
            sum.update((found.before() + " " + found.after() + " " + found.places())
                    .replace(",", "").getBytes(StandardCharsets.US_ASCII));
            Player p = new Player(s);
            int f = 0;
            int since = 0;
            int last = -1;
            for (int frame = 0; frame < 400 && f < size; frame++) {
                int pass = Math.min(1, frame / size);
                long now = (long) frame * (Columns.MFP - Columns.MFP / 1000)
                        + s.below(Columns.MFP / 16);
                p.ticks(now);
                String at = "list " + seed + ", frame " + frame + ", row " + f;
                if (p.pending >= 0) {
                    assertTrue(found.before().get(pass).get(f).contains(p.row), at + ", before");
                    waits++;
                } else {
                    since = frame;
                }
                if (p.last != last) {
                    others += p.row < 0 ? 1 : 0;
                    assertTrue(found.places().get(pass).get(f).contains(p.last),
                            at + ", the source that ran last");
                }
                last = rows.get(f).starts ? f : last;
                p.plays(now, f, rows.get(f));
                if (p.pending >= 0) {
                    assertTrue(found.after().get(pass).get(f).contains(p.row), at + ", after");
                    waits++;
                    longest = Math.max(longest, frame - since);
                } else {
                    since = frame;
                }
                if (rows.get(f).restores) {
                    p.stops();
                }
                f = f + 1 == size ? repeat : f + 1;
            }
        }
        assertTrue(waits >= 50000 && longest >= 20 && others >= 1000, waits + " rows have a"
                + " start that waits, up to " + longest + " frames, and " + others + " a stopped"
                + " timer whose last start was not performed, and the test is for 50000, 20 and"
                + " 1000 or more");
        assertEquals(0x0d85173bL, sum.getValue(),
                "the sum of the lists, which is that of the Go test");
    }
}
