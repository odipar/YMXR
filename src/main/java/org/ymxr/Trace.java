package org.ymxr;

import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.dtx.Table;
import org.ymxs.tool.Tool;

/**
 * Makes the record of a tune (SPEC.md 7): a line for each call of play, with
 * the result of the call, the registers that the frame writes, and the
 * effects that the row sets. The reference records of the conformance kit
 * come from this program, and the rig compares the 68000 player with it.
 */
final class Trace {

    /** The size of the blocks in which a record is written, in bytes. */
    private static final int BLOCK = 64 << 10;

    private Trace() {
    }

    /** The number of calls in a record of the kit: the first pass and one
     *  pass of the loop, or for a tune that plays once the first pass and the
     *  call that reports the end. */
    static int calls(Table table) {
        int rows = table.rows();
        int repeat = table.repeat();
        return repeat < rows ? rows + rows - repeat : rows + 1;
    }

    /** The size of the table of a tune and its repeat row, for the reports of
     *  {@code ymxr-trace} and {@code ymxr-bind} (tools.md 9.2). */
    static String said(Table table) {
        return Report.count(table.rows(), "row", "rows") + " of "
                + Report.count(table.columns(), "column", "columns")
                + (table.repeat() < table.rows() ? ", repeating at row " + table.repeat()
                        : ", playing once");
    }

    /**
     * Writes the first line of a record: the rate, the effects and the
     * sources, then the transformations if the file has mapping columns, the
     * cuts if it has cut columns, and the scales and the pairs if it has a
     * pitch block (SPEC.md 7.2). Copy from frame does not have a table, and is
     * left out.
     */
    private static void header(Writer line, TuneFile tune) throws IOException {
        line.append("{\"rate\":" + tune.frameRate() + ",\"effects\":" + (tune.effects() & 0xFF)
                + ",\"sources\":[");
        for (int i = 0; i < tune.sources().size(); i++) {
            Table s = tune.sources().get(i);
            line.append(i == 0 ? "" : ",").append("{\"rows\":[");
            // row by row, a byte for each column (SPEC.md 7.2)
            byte[][] columns = Columns.of(s);
            for (int r = 0; r < s.rows(); r++) {
                for (int c = 0; c < columns.length; c++) {
                    line.append(r == 0 && c == 0 ? "" : ",")
                            .append(String.valueOf(columns[c][r] & 0xFF));
                }
            }
            line.append("],\"repeat\":" + s.repeat() + '}');
        }
        line.append(']');
        if (Columns.maps(tune.effects())) {
            line.append(",\"transformations\":[");
            for (int n = 0; n < tune.transformations().size(); n++) {
                byte[] entries = tune.transformations().get(n);
                line.append(n == 0 ? "" : ",").append('[');
                for (int k = 0; k < entries.length; k++) {
                    line.append(k == 0 ? "" : ",").append(String.valueOf(entries[k] & 0xFF));
                }
                line.append(']');
            }
            line.append(']');
        }
        if (Columns.cuts(tune.effects())) {
            line.append(",\"cuts\":[");
            for (int n = 0; n < tune.cuts().size(); n++) {
                TuneFile.Cut one = tune.cuts().get(n);
                line.append(n == 0 ? "" : ",").append("{\"first\":" + one.first()
                        + ",\"last\":" + one.last() + '}');
            }
            line.append(']');
        }
        if (Columns.pitches(tune.effects())) {
            pitches(line, tune.pitch());
        }
        line.append("}\n");
    }

    /** Writes the two scales of a pitch block, and its pairs with their
     *  detunes. A detune has the distance of each level from the note, from
     *  level 0 on (SPEC.md 7.2). */
    private static void pitches(Writer line, Pitch block) throws IOException {
        line.append(",\"scales\":[");
        for (int i = 0; i < block.scales().size(); i++) {
            Pitch.Scale scale = block.scales().get(i);
            line.append(i == 0 ? "" : ",").append("{\"period\":" + scale.period()
                    + ",\"entries\":" + scale.entries() + ",\"octave\":" + scale.octave() + '}');
        }
        line.append("],\"pairs\":[");
        for (int n = 0; n < block.pairs().size(); n++) {
            Pitch.Pair pair = block.pairs().get(n);
            line.append(n == 0 ? "" : ",").append("{\"effect\":" + pair.effect()
                    + ",\"source\":" + pair.source() + ",\"target\":" + pair.target()
                    + ",\"detunes\":[");
            List<Integer> list = block.lists().get(pair.list());
            for (int k = 0; k < list.size(); k++) {
                // a list in Java has spaces after its commas
                line.append(k == 0 ? "" : ",").append(block.detunes().get(list.get(k))
                        .toString().replace(" ", ""));
            }
            line.append("]}");
        }
        line.append(']');
    }

    /**
     * Writes the first line and a line for each frame to {@code to}, up to
     * {@code calls} frames. A line with result -1 is the last one. From
     * version 10 on an effect has its mapping, from version 11 on its cut, and
     * from version 17 on its note, its detune and the coarse bit (SPEC.md
     * 7.3).
     *
     * <p>A record can be much larger than its tune, so it is written in
     * blocks while it is made.
     */
    static void trace(TuneFile tune, long calls, OutputStream to) throws IOException {
        Writer out = new OutputStreamWriter(new BufferedOutputStream(to, BLOCK),
                StandardCharsets.US_ASCII);
        header(out, tune);
        boolean mapped = tune.version() >= Tune.VERSION;
        boolean cuts = tune.version() >= Tune.CUT;
        boolean pitches = Columns.pitches(tune.effects());
        Table table = tune.table();
        Replay model = new Replay(table, tune.effects());
        int before = -1;
        for (long call = 0; call < calls; call++) {
            if (model.row() == table.rows()) {
                out.append("{\"result\":-1}\n");
                break;
            }
            int f = model.row();
            model.step();
            StringBuilder line = new StringBuilder("{\"result\":0,\"w\":{");
            boolean first = true;
            for (int c = 0; c < 14; c++) {
                if (model.written[c] >= 0) {
                    line.append(first ? "" : ",").append('"').append(c).append("\":")
                            .append(model.written[c]);
                    first = false;
                }
            }
            line.append('}');
            // After w come, if there are any, the voices with a sync, then in
            // version 14 those with bit 4 set, and in a file with sync length
            // columns the lengths above 1 (SPEC.md 7.3).
            voices(line, "s", model.syncs);
            voices(line, "even", model.evens);
            if (Columns.lengths(tune.effects())) {
                lengths(line, model.lengths);
            }
            // From version 16 on come the effects whose timers are claimed
            // before this frame, at init or at the end of the call before it,
            // and those that are restored at the end of this call (SPEC.md
            // 7.3).
            Claims claims = tune.claims();
            effects(line, "claims", before < 0 ? claims.init() : claims.claimed(before));
            effects(line, "restores", claims.restored(f));
            before = f;
            line.append(",\"e\":{");
            first = true;
            for (int i = 0; i < 4; i++) {
                Replay.Effect e = model.effect[i];
                if (!e.set()) {
                    continue;
                }
                line.append(first ? "" : ",").append('"').append(i).append("\":{\"target\":")
                        .append(e.target()).append(",\"source\":").append(e.source())
                        .append(",\"select\":").append(e.select()).append(",\"count\":")
                        .append(e.count()).append(",\"timer\":").append(e.timer())
                        .append(",\"place\":").append(e.place())
                        .append(",\"deferred\":").append(e.deferred());
                if (mapped) {
                    line.append(",\"mapping\":").append(e.mapping());
                }
                if (cuts) {
                    line.append(",\"cut\":").append(e.cut());
                }
                if (pitches) {
                    line.append(",\"note\":").append(e.note()).append(",\"detune\":")
                            .append(e.detune()).append(",\"coarse\":").append(e.coarse());
                }
                line.append('}');
                first = false;
            }
            line.append("}}\n");
            out.append(line);
        }
        out.flush();
    }

    /** The record of a tune file, which is empty if this reader does not
     *  support the version of the file (R6.1). */
    static byte[] record(byte[] file, int calls) {
        TuneFile tune;
        try {
            tune = TuneFile.read(file);
        } catch (IllegalArgumentException another) {
            return new byte[0];
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try {
            trace(tune, calls < 0 ? calls(tune.table()) : calls, bytes);
        } catch (IOException none) {
            throw new UncheckedIOException(none);
        }
        return bytes.toByteArray();
    }

    /** {@code ymxr-trace}: reads a tune file on standard input, and writes
     *  its record on standard output. {@code -rROWS} sets the number of rows.
     *  By default these are the first pass and one pass of the loop. */
    public static void main(String[] args) {
        Help.of("ymxr-trace", args);
        List<String> flags = new ArrayList<>(Arrays.asList(args));
        Tool tool = Tool.of("ymxr-trace", flags, Ymxs.ROWS);
        Ymxs.only(tool, flags, Ymxs.ROWS);
        long calls = Ymxs.rows(tool, flags, -1);
        Report report = new Report(tool.reports());
        byte[] tune = tool.bytes();
        Ymxs.noStructure(tool, "", tune, Ymxs.TO_TUNE);
        if (Multi.is(tune)) {
            throw tool.wrong(Tool.WRONG, "this is a multi file of several tunes, and a record"
                    + " is of one tune");
        }
        TuneFile file;
        try {
            file = TuneFile.read(tune);
            report.say("the tune file: " + Report.count(tune.length, "byte", "bytes"));
            report.row("the table", said(file.table()));
            report.row("the frame rate", file.frameRate() + " Hz");
            report.row("the sources", String.valueOf(file.sources().size()));
            report.row("the rows to record", calls >= 0 ? String.valueOf(calls)
                    : file.table().repeat() < file.table().rows() ? "one pass and the loop once"
                    : "one pass");
        } catch (IllegalArgumentException wrong) {
            report.say("the tune file: " + Report.count(tune.length, "byte", "bytes"));
            // A file that this reader does not support has no record (SPEC.md
            // 3.3.4, 7.4). The exit code is then an error, for programs that
            // test it (R6.1).
            throw tool.wrong(Tool.WRONG, "no record: " + wrong.getMessage());
        }
        Out.Counted rows = new Out.Counted(tool);
        try {
            trace(file, calls < 0 ? calls(file.table()) : calls, rows);
        } catch (IOException wrong) {
            throw tool.wrong(Tool.FAILED, "cannot write standard output");
        }
        tool.report(Report.count(rows.bytes(), "byte", "bytes") + " of rows");
    }

    /** Writes a list with the numbers of the effects in {@code bits}, in
     *  ascending order. The key is left out if there are none (SPEC.md 7.3).
     */
    private static void effects(StringBuilder line, String key, int bits) {
        if (bits == 0) {
            return;
        }
        line.append(",\"").append(key).append("\":[");
        boolean first = true;
        for (int i = 0; i < 4; i++) {
            if ((bits & 1 << i) != 0) {
                line.append(first ? "" : ",").append(i);
                first = false;
            }
        }
        line.append(']');
    }

    /** Writes an object with the sync lengths above 1, with the letter of
     *  each voice as the key. The object is left out if there are none
     *  (SPEC.md 7.3). */
    private static void lengths(StringBuilder line, int[] lengths) {
        boolean first = true;
        for (int v = 0; v < 3; v++) {
            if (lengths[v] > 1) {
                line.append(first ? ",\"lengths\":{" : ",").append('"')
                        .append((char) ('A' + v)).append("\":").append(lengths[v]);
                first = false;
            }
        }
        if (!first) {
            line.append('}');
        }
    }

    /** Writes a list with the letters of the voices in {@code mask}, voice A
     *  in bit 0 to voice C in bit 2. The key is left out if there are none
     *  (SPEC.md 7.3). */
    private static void voices(StringBuilder line, String key, int mask) {
        if (mask == 0) {
            return;
        }
        line.append(",\"").append(key).append("\":[");
        for (int v = 0; v < 3; v++) {
            if ((mask & 1 << v) != 0) {
                line.append(Integer.bitCount(mask & (1 << v) - 1) == 0 ? "" : ",")
                        .append('"').append((char) ('A' + v)).append('"');
            }
        }
        line.append(']');
    }
}
