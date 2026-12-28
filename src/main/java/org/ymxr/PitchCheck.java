package org.ymxr;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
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

    /** The source that was last started on each effect, 0 before the first
     *  start, and whether that was on a pitch target. */
    private final int[] last = new int[4];
    private final boolean[] pitched = new boolean[4];

    PitchCheck(TuneFile file) {
        this.file = file;
        columns = Columns.of(file.table());
        model = new Replay(file.table(), file.effects());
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
    }

    /** Checks the pairs of the pitch block: the rows of each source, and for
     *  a tone the order of its levels. */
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

    /** Whether the target of effect {@code i} is a pitch target after the last
     *  step. */
    boolean target(int i) {
        return Pitch.is(model.effect[i].target());
    }

    /** Checks the columns of effect {@code i} in the row of the last step. */
    List<String> effect(int i) {
        List<String> lines = new ArrayList<>();
        String at = row + ": effect " + i + " ";
        Replay.Effect now = model.effect[i];
        boolean noted = (columns[Columns.pitch(file.effects()) + 4 + i][row] & Pitch.SET) != 0;
        if (now.started() && now.source() > file.count()) {
            runs[i] = null;
            wrong[i] = true;
        } else if (now.started()) {
            starts(i, now, at, lines);
            if (runs[i] != null && !noted) {
                lines.add(at + "starts source " + now.source() + ", and its note is unset");
            }
        } else if (now.source() == 0) {
            runs[i] = null;
            wrong[i] = false;
        }
        Pitch.Pair pair = runs[i];
        if (noted && pair != null) {
            note(i, pair, now, at, lines);
        } else if (noted && !wrong[i]) {
            lines.add(at + "sets its note, and it does not run a pitch source");
        }
        if (restores.contains(new Claims.Entry(row, i, true))) {
            runs[i] = null;     // the effect stops at the end of the frame
            wrong[i] = false;
        }
        pair = runs[i];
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

    /** Checks the start of a source, and keeps its pair. */
    private void starts(int i, Replay.Effect now, String at, List<String> lines) {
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
        if (now.deferred() && (pitch || runs[i] != null)) {
            lines.add(at + "defers the start of source " + now.source() + ", and a start from or"
                    + " to a pitch source is immediate");
        }
        if (last[i] > 0 && pitched[i] != pitch && !now.place()) {
            lines.add(at + "starts source " + now.source() + " at the place of source " + last[i]
                    + ", and only one of the two is a pitch source");
        }
        runs[i] = pair;
        last[i] = now.source();
        pitched[i] = pitch;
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
        List<Integer> before = file.pitch().detune(pair, was[i].detune());
        if (before == null || was[i].note() == now.note() && was[i].detune() == now.detune()) {
            return "";
        }
        int[] scale = periods[(pair.target() - Pitch.TARGET) / 3];
        int[] levels = Pitch.levels(file.sources().get(pair.source() - 1), pair.target());
        boolean one = true;
        for (int v : levels) {
            one &= v == levels[0];
            if (v >= pair.levels()) {
                continue;
            }
            int from = was[i].note() + before.get(v);
            if (from >= 0 && from < scale.length
                    && scale[from] >> 8 != scale[now.note() + detune.get(v)] >> 8) {
                return "the coarse half of level " + v + " changes";
            }
        }
        return one ? "source " + pair.source() + " has one level" : "";
    }

    /** Plays one pass of the loop, and returns the lines that are not in the
     *  list yet. The effects then begin as the last row leaves them. */
    List<String> again(List<String> lines) {
        Set<String> known = new HashSet<>(lines);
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
