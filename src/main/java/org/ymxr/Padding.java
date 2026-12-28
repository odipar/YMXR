package org.ymxr;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.OptionalInt;
import org.ymxs.Tunes;
import org.ymxs.YMXS.Row;
import org.ymxs.YMXS.Table;
import org.ymxs.YMXS.Tune;

/**
 * Adds rows to a tune, so that its table can be packed at the unit of the
 * tool (SPEC.md 6, rule 6).
 *
 * <p>DTX packs a column in units of {@code k} bytes, so the number of rows
 * and the repeat row must both be multiples of {@code k} (DTX R5.6, R5.11).
 * If they are not, the table can only be packed at unit 1, which costs more
 * in the player: a refill then has about twice as many units as at unit 2,
 * and up to twice as many operations to read (experiments.md).
 *
 * <p>Empty rows are therefore added in two places. The first is before the
 * repeat row, until that is a multiple of the unit. The second is the end of
 * the tune. If the loop is shorter than {@link #SHORT} rows, it is repeated
 * there instead, until the number of rows is a multiple.
 *
 * <p>An empty row does not set a register or stop a timer, so the tune lasts
 * one frame longer there and its effects continue. A repeated loop sounds the
 * same as before. Each place gets at most {@code k} - 1 empty rows, and a
 * tune that already fits is not changed.
 */
final class Padding {

    /** The length from which a loop gets empty rows. A shorter loop is
     *  repeated instead, since one more frame would make each pass of it more
     *  than a sixty-fourth longer, which slows the tune down
     *  (experiments.md). Repeated rows keep the tempo, and cost only one
     *  match in each packed column. */
    static final int SHORT = 64;

    /** An empty row. It does not set a register or stop a timer, and it keeps
     *  the sync length of each voice, so that the ticks in its frame are as
     *  long as before (SPEC.md 1.12.2, 6.3; YMXS, SPEC.md 1.6). */
    static final Row UNSET = Tunes.EMPTY;

    private Padding() {
    }

    /** A padded tune, and for each row the row of the original tune, or -1
     *  for an empty one. The rows of a repeated loop have the same original
     *  rows again. */
    record Padded(Tune tune, int[] frames) {
    }

    /**
     * The tune with rows added, so that its table can be packed at
     * {@code unit}, with a note in the report for each addition.
     */
    static Padded toUnit(Tune tune, int unit, Report report) {
        return toUnit(tune, unit, report, "");
    }

    /** The same for a tune of a call with several. Each note begins with
     *  {@code number}, the number of the tune (tools.md 7.1). */
    static Padded toUnit(Tune tune, int unit, Report report, String number) {
        Table<Row> table = tune.table();
        List<Row> rows = new ArrayList<>(table.rows());
        List<Integer> frames = new ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            frames.add(i);
        }
        OptionalInt repeat = table.repeat();
        int at = repeat.isPresent() ? repeat.getAsInt() : -1;
        if (unit > 1 && at >= 0 && at % unit != 0) {
            int added = unit - at % unit;
            rows.addAll(at, Collections.nCopies(added, UNSET));
            frames.addAll(at, Collections.nCopies(added, -1));
            report.note(number + noted(added, at, true, unit));
            at += added;
        }
        if (unit > 1 && rows.size() % unit != 0) {
            int loop = at >= 0 ? rows.size() - at : 0;
            if (loop > 0 && loop < SHORT) {
                List<Row> once = List.copyOf(rows.subList(at, rows.size()));
                List<Integer> onceFrames = List.copyOf(frames.subList(at, rows.size()));
                int times = 1;
                while (rows.size() % unit != 0) {
                    rows.addAll(once);
                    frames.addAll(onceFrames);
                    times++;
                }
                report.note(number + written(loop, times, unit));
            } else {
                int added = unit - rows.size() % unit;
                report.note(number + noted(added, rows.size(), false, unit));
                rows.addAll(Collections.nCopies(added, UNSET));
                frames.addAll(Collections.nCopies(added, -1));
            }
        }
        int[] of = frames.stream().mapToInt(Integer::intValue).toArray();
        if (rows.size() == table.rows().size()) {
            return new Padded(tune, of);
        }
        Table<Row> padded = new Table<>(List.copyOf(rows),
                at >= 0 ? OptionalInt.of(at) : OptionalInt.empty());
        return new Padded(new Tune(tune.title(), tune.composer(), tune.writer(), tune.rate(),
                tune.sources(), tune.transformations(), padded, tune.author(), tune.comments(),
                tune.toneScale(), tune.buzzerScale(), tune.detunes()), of);
    }

    /** The note for empty rows. The Go tree has the same text. */
    static String noted(int added, int at, boolean beforeRepeat, int unit) {
        return "padded: " + Report.count(added, "unset row", "unset rows") + " at row "
                + at + (beforeRepeat ? ", before the repeat row" : "")
                + ", so the table packs at unit " + unit;
    }

    /** The note for a repeated loop. The Go tree has the same text. */
    static String written(int loop, int times, int unit) {
        return "padded: the loop's " + Report.count(loop, "row", "rows") + " written "
                + (times == 2 ? "twice" : times + " times") + ", so the table packs at unit "
                + unit;
    }
}
