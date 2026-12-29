package org.ymxr;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.dtx.Table;
import org.jspecify.annotations.Nullable;

/**
 * Checks the pitch block and the pitch columns of a tune file (SPEC.md 6.2,
 * rule 7), for {@link Check#places}. The model of {@link Replay} has the note
 * and the detune that each effect keeps.
 */
final class PitchCheck {

    private final TuneFile file;
    private final byte[][] columns;
    private final Replay model;
    private final int[][] periods = new int[2][0];
    private final Set<Claims.Entry> restores = new HashSet<>();

    /** The row of the last step, and the effects before it. */
    private int row;
    private Replay.Effect[] was = new Replay.Effect[0];

    /** The pair of the pitch source that runs on each effect, or null.
     *  {@code wrong} is true if the source that was started does not have
     *  one. */
    private final Pitch.@Nullable Pair[] runs = new Pitch.Pair[4];
    private final boolean[] wrong = new boolean[4];

    /** The last start on each effect. A deferred start is here as if it was
     *  performed at its row. */
    private final Begun[] last = {Begun.NONE, Begun.NONE, Begun.NONE, Begun.NONE};

    /** Whether the source that was last started repeats and was not stopped,
     *  so that a deferred start waits for its switch (SPEC.md 4.8). */
    private final boolean[] repeats = new boolean[4];

    /** Whether the version is 18, in which a pitch source plays under a cut,
     *  and a start from or to one can be deferred. */
    private final boolean parts;

    /** The pass: 0 is the first one, and 1 the loop. */
    private int pass;

    /** For each effect, the starts that can still wait, the start in each row,
     *  and the row of the last one. */
    private final List<Waits> waits = new ArrayList<>();
    private final List<Map<Integer, Begun>> begun = List.of(new HashMap<>(), new HashMap<>(),
            new HashMap<>(), new HashMap<>());
    private final int[] start = new int[4];

    /** The lines about the flags of a pair, of which each comes once. */
    private final Set<String> flagged = new HashSet<>();

    /** A start of the table: its source, the pair, or null for a source
     *  without one, and whether its target is a pitch target. The source is 0
     *  before the first start. */
    private record Begun(int source, Pitch.@Nullable Pair pair, boolean pitch) {
        static final Begun NONE = new Begun(0, null, false);
    }

    PitchCheck(TuneFile file) {
        this.file = file;
        columns = Columns.of(file.table());
        model = new Replay(file.table(), file.effects());
        parts = file.version() >= Tune.PITCH_CUT;
        for (int i = 0; i < 2; i++) {
            Pitch.Scale scale = file.pitch().scales().get(i);
            if (scale.entries() > 0) {
                periods[i] = scale.periods();
            }
        }
        for (Claims.Entry entry : file.claims().entries()) {
            if (entry.restore()) {
                restores.add(entry);
            }
        }
        if (parts) {
            waits();
        }
    }

    /** Whether the check of a cut is for this source of effect {@code i} too,
     *  which was started in the last step. A pitch source of version 17 does
     *  not use the cut (SPEC.md 1.11.1). */
    boolean cuts(int i) {
        return parts || !Pitch.is(model.effect[i].target());
    }

    /** Finds the deferred starts of each effect that can still wait in a
     *  row. */
    private void waits() {
        int rows = file.table().rows();
        int repeat = file.table().repeat();
        Replay replay = new Replay(file.table(), file.effects());
        List<Replay.Effect[]> after = new ArrayList<>();    // the first pass, and then the loop
        for (int n = 0; n < 2 * rows - repeat; n++) {
            replay.step();
            after.add(replay.effect.clone());
        }
        for (int i = 0; i < 4; i++) {
            int effect = i;
            waits.add(Waits.of(rows, repeat, file.frameRate(), (n, r) ->
                    timerRow(effect, r, after.get(n * (rows - repeat) + r)[effect])));
        }
    }

    /** What row {@code r} does to the timer of effect {@code i}, whose state
     *  after the row is {@code now}. A reset of the timer writes the kept count
     *  (SPEC.md 1.9.1). */
    private Waits.TimerRow timerRow(int i, int r, Replay.Effect now) {
        int t = Columns.EFFECT + 4 * i;
        Waits.TimerRow out = new Waits.TimerRow();
        out.timer = now.timer();
        out.place = now.place();
        out.restores = restores.contains(new Claims.Entry(r, i, true));
        int control = columns[t + 2][r] & 0xFF;
        int count = columns[t + 3][r] & 0xFF;
        if ((control & 0x80) != 0) {
            out.select = now.select();
        }
        if (now.timer() || count != 0
                || (control & 0x80) != 0 && (control & Columns.COUNT_VALUE) != 0) {
            out.count = now.count();
        }
        if (now.started() || setsCut(i, r)) {
            TuneFile.Cut under = under(now.source(), now.cut());
            out.rows = (int) (under.last() - under.first()) + 1;
        }
        out.starts = now.started();
        out.deferred = now.deferred();
        out.repeats = now.started() && repeating(now.source());
        out.stops = columns[t + 1][r] == (byte) 0x80;
        return out;
    }

    /** Whether row {@code r} sets the cut column of effect {@code i}, and does
     *  not stop the effect. */
    private boolean setsCut(int i, int r) {
        int c = file.cut(i);
        return c >= 0 && (columns[c][r] & 0x80) != 0
                && columns[Columns.EFFECT + 4 * i + 1][r] != (byte) 0x80;
    }

    /** The rows that a source plays under a cut. A cut that the file does not
     *  have, or that is not inside the source, has its line and is the whole
     *  source here. */
    private TuneFile.Cut under(int source, int cut) {
        // 1 is for copy from frame, and for a source that the file does not have
        int rows = source > 0 && source <= file.sources().size()
                ? file.sources().get(source - 1).rows() : 1;
        if (cut > 0 && cut <= file.cuts().size() && file.cuts().get(cut - 1).last() < rows) {
            return file.cuts().get(cut - 1);
        }
        return new TuneFile.Cut(0, rows - 1);
    }

    /** Whether a source repeats, as copy from frame does. */
    private boolean repeating(int source) {
        return source > file.sources().size()
                || file.sources().get(source - 1).repeat() < file.sources().get(source - 1).rows();
    }

    /** Checks the pairs of the pitch block: the rows of each source, the
     *  flags, and for a tone the order of its levels. */
    List<String> block() {
        List<String> lines = new ArrayList<>();
        int source = 0;
        List<Pitch.Pair> pairs = file.pitch().pairs();
        for (int k = 0; k < pairs.size(); k++) {
            Pitch.Pair pair = pairs.get(k);
            // the pairs of a source are next to each other, and have one N
            if (pair.source() != source) {
                source = pair.source();
                source(pair, lines);
            }
            if (pair.waits() && !pair.cuts()) {
                lines.add("pair " + (k + 1) + " has bit 14 set, and its bit 15 is 0");
            }
            if (pair.again() && !pair.waits()) {
                lines.add("pair " + (k + 1) + " has bit 13 set, and its bit 14 is 0");
            }
            if (pair.target() == Pitch.BUZZER) {
                continue;
            }
            List<Integer> list = file.pitch().lists().get(pair.list());
            for (int d = 0; d < list.size(); d++) {
                List<Integer> entries = file.pitch().detunes().get(list.get(d));
                for (int v = 1; v < entries.size(); v++) {
                    if (entries.get(v) < entries.get(v - 1)) {
                        lines.add("detune " + d + " of pair " + (k + 1) + " has a lower entry for"
                                + " level " + v + " than for level " + (v - 1) + ", and the"
                                + " levels of a tone are in the order of their entries");
                        break;
                    }
                }
            }
        }
        return lines;
    }

    /** Checks the source of a pair. */
    private void source(Pitch.Pair pair, List<String> lines) {
        Table source = file.sources().get(pair.source() - 1);
        String name = "source " + pair.source();
        if (source.columns() != 1) {
            lines.add(name + " has " + source.columns() + " columns, and a pitch source has 1");
            return;
        }
        int rows = source.rows();
        if (rows < 2 || rows > Pitch.ROWS) {
            lines.add(name + " has " + Report.count(rows, "row", "rows") + ", and a pitch source"
                    + " has 2 to " + Pitch.ROWS);
        }
        int repeat = source.repeat();
        if (repeat >= rows) {
            lines.add(name + " plays once, and a pitch source repeats from row 0");
        } else if (repeat > 0) {
            lines.add(name + " repeats from row " + repeat + ", and a pitch source repeats from"
                    + " row 0");
        }
        byte[] values = source.column(0);
        int[] levels = Pitch.levels(source, pair.target());
        for (int r = 0; r < values.length; r++) {
            boolean marker = (values[r] & Sources.MARK) != 0;
            if (marker != (r == rows - 1)) {
                lines.add(name + " row " + r + (marker ? " is a marker" : " is not the marker"));
            }
            if (levels[r] >= pair.levels()) {
                lines.add(name + " row " + r + " has level " + levels[r] + ", and its pair has "
                        + pair.levels() + " levels");
            }
        }
    }

    /** Plays the next row of the table, for the calls of {@link #effect} for
     *  this row. */
    void step() {
        row = model.row();
        was = model.effect.clone();
        model.step();
    }

    /** Checks the columns of effect {@code i} in the row of the last step. */
    List<String> effect(int i) {
        List<String> lines = new ArrayList<>();
        String at = row + ": effect " + i + " ";
        Replay.Effect now = model.effect[i];
        boolean noted = (columns[Columns.pitch(file.effects()) + 4 + i][row] & Pitch.SET) != 0;
        Pitch.Pair under = runs[i];
        boolean waits = now.started() && now.deferred() && repeats[i] && parts;
        if (now.started() && now.source() > file.count()) {
            runs[i] = null;
            wrong[i] = true;
        } else if (now.started()) {
            starts(i, now, waits, at, lines);
            if (runs[i] != null && !noted) {
                lines.add(at + "starts source " + now.source() + ", and its note is unset");
            }
        } else if (now.source() == 0) {
            stops(i);
        }
        Pitch.Pair pair = runs[i];
        if (noted && pair != null) {
            note(i, pair, now, at, lines);
        } else if (noted && !wrong[i] && !meanwhile(i, now)) {
            lines.add(at + "sets its note, and it does not run a pitch source");
        }
        if (parts) {
            part(i, now, under, noted, at, lines);
        }
        if (restores.contains(new Claims.Entry(row, i, true))) {
            stops(i);           // at the end of the frame
            return lines;
        }
        pair = waits ? under : runs[i];     // the source before the start runs up to the switch
        if (pair == null) {
            return lines;
        }
        int first = pair.target() == Pitch.BUZZER ? 11 : 2 * (pair.target() - Pitch.TARGET);
        for (int c = first; c < first + 2; c++) {
            if (model.written[c] >= 0) {
                lines.add(row + ": R" + c + "'s column is set while effect " + i + " runs on it");
            }
        }
        return lines;
    }

    private void stops(int i) {
        runs[i] = null;
        wrong[i] = false;
        repeats[i] = false;
    }

    /** Checks what version 18 adds: a cut of a pitch source, and a deferred
     *  start from or to one. {@code under} is the pair of the pitch source
     *  that runs before the row, or null, and {@code noted} is true if the row
     *  sets the note. */
    private void part(int i, Replay.Effect now, Pitch.@Nullable Pair under, boolean noted,
                      String at, List<String> lines) {
        Pitch.Pair pair = runs[i];
        boolean cuts = setsCut(i, row);
        if (now.started()) {
            List<Begun> before = new ArrayList<>(earlier(i));
            before.add(new Begun(0, under, under != null));
            flags(i, now, pairs(before), at, lines);
            start[i] = row;
            return;
        }
        if (meanwhile(i, now)) {
            for (String sets : List.of("note", "cut")) {
                if (sets.equals("note") ? noted : cuts) {
                    lines.add(at + "sets its " + sets + " while the start of row " + start[i]
                            + " can still wait, and that start is from or to a pitch source");
                }
            }
        } else if (cuts && !noted && pair != null && recuts(i, pair, now)) {
            lines.add(at + "changes the cut of source " + pair.source()
                    + ", and its note is unset");
        }
        if (cuts) {
            flags(i, now, List.of(), at, lines);
        }
    }

    /** The starts of effect {@code i} whose source can still run before this
     *  row although a later start waits. */
    private List<Begun> earlier(int i) {
        return parts ? startsOf(waits.get(i).before(), i) : List.of();
    }

    /** The starts of effect {@code i} in a list of the waits for this row. One
     *  of a source that the file does not have is without a source here. */
    private List<Begun> startsOf(List<List<List<Integer>>> list, int i) {
        return list.get(pass).get(row).stream()
                .map(at -> begun.get(i).getOrDefault(at, Begun.NONE)).toList();
    }

    /** The pairs of these starts, without those on another target. */
    private static List<Pitch.Pair> pairs(List<Begun> starts) {
        List<Pitch.Pair> out = new ArrayList<>();
        for (Begun one : starts) {
            Pitch.Pair pair = one.pair();
            if (pair != null) {
                out.add(pair);
            }
        }
        return out;
    }

    /** Whether a start can still wait in this row, and the source before it or
     *  its source is a pitch source. This is false if the row starts a source
     *  or stops the timer. */
    private boolean meanwhile(int i, Replay.Effect now) {
        List<Begun> earlier = earlier(i);
        return !now.started() && now.source() != 0 && !earlier.isEmpty()
                && (runs[i] != null || !pairs(earlier).isEmpty());
    }

    /** Checks bits 15 to 13 of the pairs for a row that starts a source or
     *  changes the cut. {@code before} has the pairs of the sources that can
     *  run before the row. Each line comes once for a pair. */
    private void flags(int i, Replay.Effect now, List<Pitch.Pair> before, String at,
                       List<String> lines) {
        Pitch.Pair pair = runs[i];
        if (pair != null && !under(pair.source(), now.cut()).equals(under(pair.source(), 0))) {
            once(i, pair.cuts(), "runs source " + pair.source()
                    + " under a cut, and bit 15 of its pair is 0", at, lines);
        }
        if (!now.started() || !now.deferred()) {
            return;
        }
        List<Pitch.Pair> all = new ArrayList<>(before);
        if (pair != null) {
            all.add(pair);
        }
        for (Pitch.Pair one : all) {
            once(i, one.cuts(), "defers a start from or to source " + one.source()
                    + ", and bit 15 of its pair is 0", at, lines);
        }
        for (Pitch.Pair one : before) {
            once(i, one.waits(), "defers a start while source " + one.source()
                    + " runs, and bit 14 of its pair is 0", at, lines);
            once(i, one.again() || !one.equals(pair), "defers another start of source "
                    + one.source() + ", which runs, and bit 13 of its pair is 0", at, lines);
        }
    }

    private void once(int i, boolean right, String line, String at, List<String> lines) {
        if (!right && flagged.add(i + line)) {
            lines.add(at + line);
        }
    }

    /** Whether the row changes the rows that a pitch source plays. */
    private boolean recuts(int i, Pitch.Pair pair, Replay.Effect now) {
        return parts && !under(pair.source(), now.cut())
                .equals(under(pair.source(), was[i].cut()));
    }

    /** Checks the start of a source, and keeps its pair. {@code waits} is true
     *  for a deferred start that waits for its switch. */
    private void starts(int i, Replay.Effect now, boolean waits, String at,
                        List<String> lines) {
        boolean pitch = Pitch.is(now.target());
        Pitch.Pair pair = file.pitch().pair(i, now.source());
        wrong[i] = pair == null ? pitch : pair.target() != now.target();
        if (pitch && pair == null) {
            lines.add(at + "starts source " + now.source() + " on target " + now.target()
                    + ", and the pitch block does not have this pair");
        } else if (pair != null && wrong[i]) {
            lines.add(at + "starts source " + now.source() + " on target " + now.target()
                    + ", and its pair is for target " + pair.target());
            pair = null;
        }
        if (now.deferred() && (pitch || runs[i] != null) && !parts) {
            lines.add(at + "defers the start of source " + now.source() + ", and a start from or"
                    + " to a pitch source is immediate");
        }
        if (!now.place() && !waits) {
            place(i, now, pitch, at, lines);
        }
        runs[i] = pair;
        last[i] = new Begun(now.source(), pair, pitch);
        begun.get(i).put(row, last[i]);
        repeats[i] = repeating(now.source());
    }

    /** Checks a start without a reset of the place that is performed at its
     *  row. The source that ran last must be on a pitch target too, or neither
     *  of the two. It is not known which one that is if a stop, a restore or
     *  this start ends the wait of a deferred start. A deferred start instead
     *  waits for the sources that can still run, and is performed at once
     *  after the last one alone. */
    private void place(int i, Replay.Effect now, boolean pitch, String at, List<String> lines) {
        List<Begun> all = new ArrayList<>();
        if (parts && (!now.deferred() || earlier(i).isEmpty())) {
            all.addAll(startsOf(waits.get(i).places(), i));
        }
        String starts = all.isEmpty() ? "starts" : "can start";
        all.add(last[i]);
        for (Begun one : all) {
            if (one.source() > 0 && one.pitch() != pitch) {
                lines.add(at + starts + " source " + now.source() + " at the place of source "
                        + one.source() + ", and only one of the two is a pitch source");
                return;
            }
        }
    }

    /** Checks the note, the detune and the coarse bit that the row sets for a
     *  pitch source. */
    private void note(int i, Pitch.Pair pair, Replay.Effect now, String at, List<String> lines) {
        Pitch pitch = file.pitch();
        List<Integer> detune = pitch.detune(pair, now.detune());
        if (detune == null) {
            lines.add(at + "selects detune " + now.detune() + ", and the list of source "
                    + pair.source() + " has " + Report.count(pitch.lists().get(pair.list()).size(),
                    "detune", "detunes"));
            return;
        }
        int entries = pitch.scale(pair.target()).entries();
        for (int v = 0; v < detune.size(); v++) {
            int entry = now.note() + detune.get(v);
            if (entry < 0 || entry >= entries) {
                lines.add(at + "selects entry " + entry + " for level " + v + ", and the scale has "
                        + Report.count(entries, "entry", "entries"));
                return;
            }
        }
        String reason = now.coarse() ? "" : coarse(i, pair, now, detune);
        if (!reason.isEmpty()) {
            lines.add(at + "sets its note with a coarse bit of 0, and " + reason);
        }
    }

    /** Why the coarse bit is 1 in this row, or an empty string if it can be
     *  0. */
    private String coarse(int i, Pitch.Pair pair, Replay.Effect now, List<Integer> detune) {
        if (now.started()) {
            return "it starts source " + now.source();
        }
        if (now.place()) {
            return "it resets the place";
        }
        if (recuts(i, pair, now)) {
            return "it changes the cut";
        }
        List<Integer> before = file.pitch().detune(pair, was[i].detune());
        if (before == null || was[i].note() == now.note() && was[i].detune() == now.detune()) {
            return "";
        }
        int[] scale = periods[(pair.target() - Pitch.TARGET) / 3];
        int[] levels = Pitch.levels(file.sources().get(pair.source() - 1), pair.target());
        TuneFile.Cut whole = under(pair.source(), 0);
        TuneFile.Cut cut = parts ? under(pair.source(), now.cut()) : whole;
        boolean one = true;
        for (int r = 0; r < levels.length; r++) {
            int v = levels[r];
            one &= r < cut.first() || r > cut.last() || v == levels[(int) cut.first()];
            if (v >= pair.levels()) {
                continue;
            }
            int from = was[i].note() + before.get(v);
            if (from >= 0 && from < scale.length
                    && scale[from] >> 8 != scale[now.note() + detune.get(v)] >> 8) {
                return "the coarse half of level " + v + " changes";
            }
        }
        if (one && !cut.equals(whole)) {
            return "source " + pair.source() + " has one level under cut " + now.cut();
        }
        return one ? "source " + pair.source() + " has one level" : "";
    }

    /** Plays one pass of the loop, and returns the lines that are not in the
     *  list yet. The effects then begin as the last row leaves them. */
    List<String> again(List<String> lines) {
        Set<String> known = new HashSet<>(lines);
        pass = 1;
        List<String> out = new ArrayList<>();
        for (int r = file.table().repeat(); r < file.table().rows(); r++) {
            step();
            for (int i = 0; i < 4; i++) {
                for (String one : effect(i)) {
                    if (known.add(one)) {
                        out.add(one);
                    }
                }
            }
        }
        return out;
    }
}
