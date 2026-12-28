package org.ymxr;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The starts on one timer whose source can still run although there is a later
 * start, because that one is deferred and can still wait for its switch
 * (SPEC.md 4.8). A start has the number of its row.
 *
 * <p>{@code before} has these starts for each row before its operation, and
 * {@code after} those after it. {@code places} has the starts, before the
 * operation, whose source can be the last one that ran although there is a
 * later start. These are the starts of {@code before}, and after a stop or a
 * restore those that could still run when it came: it is not known whether the
 * deferred start was performed.
 *
 * <p>The first list of each is for the first pass, and the second one for all
 * later passes together, where the rows before the repeat row are those of the
 * first pass.
 */
record Waits(List<List<List<Integer>>> before, List<List<List<Integer>>> after,
             List<List<List<Integer>>> places) {

    /** The waits of a timer without a pitch source, which has no lists. */
    static final Waits NONE = new Waits(List.of(), List.of(), List.of());

    /**
     * The operation of a row on one timer: a start, a stop or a restore, or
     * without these a change. {@code repeats} is about the source of the
     * start. {@code select}, {@code count} and {@code rows} are the rate and
     * the rows of the cut after the row, each -1 if the row leaves it as it
     * is. A start always has {@code rows}. {@code timer} and {@code place} are
     * the two resets.
     */
    static final class TimerRow {

        boolean starts;
        boolean deferred;
        boolean repeats;
        boolean stops;
        boolean restores;
        int select = -1;
        int count = -1;
        int rows = -1;
        boolean timer;
        boolean place;
    }

    /** The rows of a timer in the first pass, 0, and in the loop, 1. */
    interface Rows {

        TimerRow at(int pass, int row);
    }

    /**
     * Finds the waits in a table with these rows and this repeat row, for a
     * tune at {@code rate} Hz.
     *
     * <p>The rows do not determine the tick of the switch, so this counts how
     * late it can be. A start waits for the ticks of all rows of the cut that
     * runs, and one tick more. Each row that resets the timer in that time adds
     * a tick. The rate is the one after each row. A new count is used from the
     * next period on (YMXS, SPEC.md 3.3.5), so the period that runs can be
     * longer than the ones after it. A timer that runs goes on at its rate
     * through a start that leaves the rate as it is.
     *
     * <p>If a source plays once and can have ended, the start can be performed
     * at its row, and can also wait as long as for another source.
     */
    static Waits of(int rows, int repeat, int rate, Rows at) {
        Waits out = new Waits(lists(rows), lists(rows), lists(rows));
        Waiting now = new Waiting(Math.max(1, rate));
        out.play(0, 0, now, at);
        for (List<List<List<Integer>>> list : List.of(out.before, out.after, out.places)) {
            for (int f = 0; f < repeat; f++) {
                list.get(1).set(f, list.get(0).get(f));
            }
        }
        while (repeat < rows) {
            Waiting before = now.copy();
            for (Running one : now.earlier) {
                one.loops = true;
            }
            out.play(1, repeat, now, at);
            if (now.within(before)) {
                break;
            }
        }
        return out;
    }

    /** An empty list for each row, in both passes. */
    private static List<List<List<Integer>>> lists(int rows) {
        return List.of(new ArrayList<>(Collections.nCopies(rows, List.of())),
                new ArrayList<>(Collections.nCopies(rows, List.of())));
    }

    /** Plays the rows of a pass from this one on, and adds the starts that can
     *  still run to the lists. */
    private void play(int pass, int from, Waiting now, Rows at) {
        for (int f = from; f < before.get(pass).size(); f++) {
            TimerRow row = at.at(pass, f);
            List<Integer> earlier = now.earlier();
            also(before.get(pass), f, earlier);
            also(places.get(pass), f, earlier);
            also(places.get(pass), f, now.dropped);
            now.plays(f, row);
            also(after.get(pass), f, now.earlier());
            if (row.restores) {
                now.stops();
            }
            now.frame();
        }
    }

    /** Adds these starts to the list of row {@code f}, each once. */
    private static void also(List<List<Integer>> lists, int f, List<Integer> starts) {
        lists.set(f, Schema.union(lists.get(f), starts));
    }

    /**
     * A timer after a row: the last start, as if it was performed at its row,
     * and the earlier ones that can still run while it waits, the first one
     * first. The row of the last start is -1 if the timer is stopped.
     */
    private static final class Waiting {

        final long rate;
        Running last = new Running();
        List<Running> earlier = new ArrayList<>();

        /** The earlier ones that could still run at the last stop, or an empty
         *  list after a start. */
        List<Integer> dropped = List.of();

        /** The last select and count that a row set, for a start on a stopped
         *  timer. */
        int select;
        int count;

        Waiting(long rate) {
            this.rate = rate;
        }

        Waiting copy() {
            Waiting out = new Waiting(rate);
            out.last = last.copy();
            for (Running one : earlier) {
                out.earlier.add(one.copy());
            }
            out.dropped = dropped;
            out.select = select;
            out.count = count;
            return out;
        }

        /** The rows of the earlier starts. */
        List<Integer> earlier() {
            return earlier.stream().map(one -> one.row).toList();
        }

        /** Performs the operation of a row. */
        void plays(int f, TimerRow row) {
            select = row.select >= 0 ? row.select : select;
            count = row.count >= 0 ? row.count : count;
            if (row.stops) {
                stops();
            } else if (row.starts) {
                starts(f, row);
            } else if (last.row >= 0) {
                for (Running one : earlier) {
                    one.changes(row, rate);
                }
                Running changed = last.copy();
                changed.changes(row, rate);
                if (!earlier.isEmpty()) {
                    changed.or(last, rate);
                }
                last = changed;
            }
        }

        /** Ends the source and every wait. */
        void stops() {
            if (!earlier.isEmpty()) {
                dropped = earlier();
            }
            last = new Running();
            earlier = new ArrayList<>();
        }

        /** Begins a source, at once or after the one that runs. A timer without
         *  a reset goes on with its period, which has the count of the source
         *  before. If an immediate start leaves the select or the count as it
         *  is, the timer has that of the source before, and the largest one if
         *  this can be one of several. */
        void starts(int f, TimerRow row) {
            List<Running> runs = new ArrayList<>(earlier);
            if (last.row >= 0) {
                runs.add(last);
            }
            Running next = new Running();
            next.row = f;
            next.repeats = row.repeats;
            next.rows = row.rows;
            next.divisor = divisor(select);
            next.count = steps(count);
            if (!row.deferred && row.select < 0) {
                next.divisor = runs.stream().mapToLong(one -> one.divisor).max()
                        .orElse(next.divisor);
            }
            if (!row.deferred && row.count < 0) {
                next.count = runs.stream().mapToLong(one -> one.count).max().orElse(next.count);
            }
            next.rest = next.whole(rate);
            for (Running one : runs) {
                if (!row.timer) {
                    next.extra = Math.max(next.extra,
                            one.left(next.divisor, rate) - next.period(rate));
                }
            }
            dropped = List.of();
            earlier = row.deferred ? runs : new ArrayList<>();
            last = next;
        }

        /** The time of one frame. A source that plays once then can have ended
         *  for certain, so that its timer is stopped. */
        void frame() {
            if (earlier.isEmpty() && last.row >= 0) {
                last.passes();
                if (last.repeats) {
                    last.rest = last.whole(rate);
                } else if (last.rest <= 0) {
                    stops();
                }
            }
            for (Running one : earlier) {
                one.passes();
            }
            earlier.removeIf(one -> one.rest <= 0);
        }

        /** Whether each wait after this state also comes after another one. An
         *  earlier source that has run since the last wrap was already in each
         *  row of the loop. */
        boolean within(Waiting other) {
            return last.within(other.last) && other.dropped.containsAll(dropped)
                    && earlier.stream().allMatch(one -> one.loops
                            || other.earlier.stream().anyMatch(one::within));
        }
    }

    /**
     * A source that a start runs. {@code row} is the row of the start, or -1
     * for a stopped timer, and {@code rows} the number of rows of the cut. The
     * times are in units of which a frame has {@link Columns#MFP}.
     */
    private static final class Running {

        int row = -1;
        boolean repeats;
        long rows;
        long divisor;
        long count;

        /** The most time up to the tick of the last row, and the time by which
         *  the period that runs can be longer than the ones after it. */
        long rest;
        long extra;

        /** Whether the source has run since the last wrap. */
        boolean loops;

        Running copy() {
            Running out = new Running();
            out.row = row;
            out.repeats = repeats;
            out.rows = rows;
            out.divisor = divisor;
            out.count = count;
            out.rest = rest;
            out.extra = extra;
            out.loops = loops;
            return out;
        }

        boolean within(Running other) {
            return row == other.row && rows <= other.rows && divisor <= other.divisor
                    && count <= other.count && rest <= other.rest && extra <= other.extra;
        }

        /** The time of a period. */
        long period(long rate) {
            return divisor * count * rate;
        }

        /** The most time that a start waits for a source whose place can be any
         *  row. The time in a frame at which a row comes varies, so the tick
         *  more is at least a sixteenth of a frame. A frame of a VBL is about a
         *  thousandth shorter than one of 50 Hz, for which each 512 rows add a
         *  tick. */
        long whole(long rate) {
            return (rows + rows / 512) * period(rate) + Math.max(period(rate), Columns.MFP / 16);
        }

        /** The most time that the period that runs can still have if the clock
         *  is divided by {@code by} from now on. It has 256 steps at most, which
         *  then have another length. */
        long left(long by, long rate) {
            long step = divisor * rate;
            long time = Math.min(period(rate) + extra, 256 * step);
            return by == divisor ? time : (time + step - 1) / step * by * rate;
        }

        /** The time of a frame for this source. */
        void passes() {
            long used = Math.min(extra, Columns.MFP);
            extra -= used;
            rest -= Columns.MFP - used;
        }

        /** Performs a change on this source, whose ticks that are left then have
         *  the new rate. A row with the rate of the source and without a reset
         *  leaves the times as they are. */
        void changes(TimerRow row, long rate) {
            if (row.select >= 0 || row.count >= 0 || row.timer) {
                long was = divisor * count;
                long by = row.select >= 0 ? divisor(row.select) : divisor;
                long left = left(by, rate);
                divisor = by;
                if (row.count >= 0) {
                    count = steps(row.count);
                }
                long now = divisor * count;
                rest = rest / was * now + (rest % was * now + was - 1) / was;
                if (row.timer) {
                    rest += period(rate);
                    extra = 0;
                } else {
                    extra = Math.max(0, left - period(rate));
                }
            }
            if (row.rows >= 0) {
                rows = row.rows;
            }
            if (row.rows >= 0 || row.place) {
                rest = whole(rate);
            }
            rest = Math.min(rest, whole(rate));
        }

        /** Changes this source to the slower of two, if a change can be one of
         *  the source that a start waits for alone. */
        void or(Running other, long rate) {
            rows = Math.max(rows, other.rows);
            divisor = Math.max(divisor, other.divisor);
            count = Math.max(count, other.count);
            extra = Math.max(extra, other.extra);
            rest = whole(rate);
        }
    }

    /** The number of steps of a count. */
    private static long steps(int count) {
        return count == 0 ? 256 : count;
    }

    /** The number by which a select divides the clock. A file has no select of
     *  0, which stops the timer, and the slowest one is used for it. */
    private static long divisor(int select) {
        int[] all = Columns.PRESCALER;
        return all[select == 0 ? all.length - 1 : select];
    }
}
