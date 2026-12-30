package org.ymxr;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import org.dtx.Table;
import org.ymxs.tool.Tool;
import org.ymxs.ym.Lha;

/**
 * Compares a converted tune with the dump that it was converted from. It
 * plays the rows of the tune file with the model of {@link Replay}, and
 * compares the registers of each frame, and the source, the target, the rate
 * and the count of each effect. While an effect writes a volume register, it
 * checks instead that the row does not set that register. The period of a
 * silent tone or of silent noise is compared only if the row sets it.
 *
 * <p>For a tune file without a dump, {@link #places} checks the numbers of
 * sources, transformations and cuts, the columns that a stop ignores, and the
 * pitch block with its columns (SPEC.md 6.4).
 */
final class Check {

    /** The number of listed differences after which the check of a tune
     *  stops. The differences of the last frame are still all listed. */
    static final int MOST = 20;

    private Check() {
    }

    /** The differences between a dump and its conversion with the default
     *  flags. The list is empty if every frame is the same. */
    static List<String> of(byte[] dump) {
        return of(dump, List.of());
    }

    /**
     * The differences between a dump and its conversion with these flags. The
     * list is empty if every frame is the same.
     *
     * <p>It plays the first pass and one pass of the loop, as the records of
     * the conformance kit do (SPEC.md 7), and compares each row with its
     * frame of the dump.
     *
     * <p>The converter reads the dump through YMXS. This check reads the
     * frames, the slots and the sources itself ({@link YmDump},
     * {@link Effects}, {@link Sounds}), so that it compares two independent
     * readings.
     */
    static List<String> of(byte[] dumped, List<String> flags) {
        return of(dumped, YmToYmxr.convert(dumped, flags, new Report()));
    }

    /** The differences between a dump and this conversion of it. */
    static List<String> of(byte[] dumped, YmToYmxr.Converted converted) {
        List<String> wrong = new ArrayList<>();
        YmDump.Song song = YmDump.read(dumped);
        Sounds sounds = new Sounds(song);
        Sources sources = converted.sources();
        Tune.Written written = converted.written();
        TuneFile tune = TuneFile.read(written.file());
        if (tune.frameRate() != song.playerHz()) {
            wrong.add("the frame rate is " + tune.frameRate() + ", not " + song.playerHz());
        }
        // the frame of the dump for each row of the table (SPEC.md 6, rule
        // 6): -1 for a row that does not set a column; when rows of a loop
        // are repeated in the table, their frames are repeated here too
        int[] frames = converted.frames();
        int rows = frames.length;
        if (tune.table().rows() != rows) {
            wrong.add("the table has " + tune.table().rows() + " rows, not " + rows);
        }
        if (tune.table().repeat() != written.repeat()) {
            wrong.add("the table repeats at " + tune.table().repeat() + ", not "
                    + written.repeat());
        }
        if (tune.sources().size() != sources.count()) {
            wrong.add("the file has " + tune.sources().size() + " sources, not "
                    + sources.count());
        }
        for (int i = 0; i < Math.min(sources.count(), tune.sources().size()); i++) {
            Table s = tune.sources().get(i);
            byte[] values = s.column(0);
            int want = sources.get(i + 1).rows();
            if (s.columns() != 1 || values.length != want) {
                wrong.add("source " + (i + 1) + " is " + s.columns() + " columns of "
                        + values.length + " rows, not one of " + want);
                continue;
            }
            for (int r = 0; r < values.length; r++) {
                boolean marker = (values[r] & 0x80) != 0;
                if (marker != (r == values.length - 1)) {
                    wrong.add("source " + (i + 1) + " row " + r + (marker ? " is a marker"
                            : " is not the marker"));
                }
            }
        }
        if (!wrong.isEmpty()) {
            return wrong;
        }
        byte[][] columns = Columns.of(tune.table());
        boolean envelope = envelope(columns);
        Replay model = new Replay(tune.table(), tune.effects());
        int[] drumEnd = {-1, -1};
        int calls = Trace.calls(tune.table());
        int repeat = tune.table().repeat();
        int first = repeat < rows ? frames[repeat] : -1;    // the frame of the repeat row
        for (int call = 0; call < calls && wrong.size() < MOST; call++) {
            int r = model.row();
            if (r == rows) {
                break;                              // a tune that plays once ends
            }
            Replay.Effect[] was = model.effect.clone();
            model.step();
            int f = frames[r];
            if (f < 0) {
                // a row that does not set a column: the registers keep their
                // values, and the effects continue
                for (int c = 0; c < 13; c++) {
                    if (model.written[c] >= 0) {
                        wrong.add(r + ": a row that sets no column wrote R" + c);
                    }
                }
                if (model.envelopeWritten) {
                    wrong.add(r + ": a row that sets no column wrote R13");
                }
                continue;
            }
            int[] dump = Columns.registers(song, f);
            Effects.Slot[] slots = Effects.of(song, f);
            int owned = 0;
            int mixer = 0;
            // A drum has priority over a SID on the same voice. While the
            // other effect plays a drum on the voice of a slot, the SID of
            // the dump does not run, and the slot counts as off. An earlier
            // drum of the slot on another voice goes on.
            boolean[] under = new boolean[2];
            for (int i = 0; i < 2; i++) {
                Replay.Effect o = model.effect[1 - i];
                under[i] = slots[i].kind() == Effects.SID && o.source() != 0
                        && Sounds.kind(tune.sources().get(o.source() - 1)) == Effects.DRUM
                        && o.target() == slots[i].target();
            }
            // If both slots then have the same target, the second one plays.
            // The first counts as off, and an earlier drum of it ends (YMXS,
            // ym.md 7.3).
            boolean second = sounds.of(slots[0]) != null && sounds.of(slots[1]) != null
                    && !under[0] && !under[1] && slots[0].target() == slots[1].target();
            for (int i = 0; i < 2; i++) {
                Replay.Effect e = model.effect[i];
                Effects.Slot slot = slots[i];
                Replay.Effect o = model.effect[1 - i];
                boolean preempted = under[i];
                boolean replaced = second && i == 0;
                Sources.Source flagged = sounds.of(slot);
                if (f == first || replaced || flagged != null && !preempted
                        && slot.kind() != Effects.DRUM) {
                    drumEnd[i] = -1;        // the repeat row and another effect end a drum
                }
                if (e.source() == 0) {
                    // The dump marks only the start of a drum. A drum of the
                    // other effect on the same register ends it.
                    boolean ended = o.source() != 0 && o.target() == was[i].target();
                    if ((preempted || flagged == null) && r < drumEnd[i] && !ended) {
                        wrong.add(f + ": effect " + i
                                + " runs no source, and its drum has not ended");
                    }
                    drumEnd[i] = -1;
                }
                boolean own = e.source() != 0 && r < drumEnd[i]
                        && Sounds.kind(tune.sources().get(e.source() - 1)) == Effects.DRUM;
                if (own && (preempted || flagged == null) && (e.started() || e.timer()
                        || e.place() || e.source() != was[i].source()
                        || e.target() != was[i].target() || e.select() != was[i].select()
                        || e.count() != was[i].count())) {
                    wrong.add(f + ": effect " + i + " changes a drum that has not ended");
                }
                if (replaced) {
                    if (e.source() != 0) {
                        wrong.add(f + ": effect 0 runs source " + e.source()
                                + ", and effect 1 has the same target");
                    }
                } else if (preempted) {
                    if (e.source() != 0 && !own) {
                        wrong.add(f + ": effect " + i + " runs source " + e.source()
                                + " under a drum on its voice");
                    }
                } else if (flagged != null) {
                    if (e.source() == 0) {
                        wrong.add(f + ": effect " + i + " runs no source where the dump flags kind "
                                + slot.kind());
                    } else {
                        int number = number(tune.sources(), flagged, e.source());
                        if (e.source() != number || e.target() != slot.target()
                                || e.select() != slot.select() || e.count() != slot.count()) {
                            Table s = tune.sources().get(e.source() - 1);
                            wrong.add(f + ": effect " + i + " runs source " + e.source()
                                    + " (kind " + Sounds.kind(s) + " value " + sounds.value(s)
                                    + ") on R" + e.target() + " at " + e.select() + "/" + e.count()
                                    + ", not source " + number + " (kind " + flagged.kind()
                                    + " value " + flagged.data() + ") on R" + slot.target()
                                    + " at " + slot.select() + "/" + slot.count());
                        }
                        if (slot.kind() == Effects.DRUM) {
                            if (!e.started() || !e.place()) {
                                wrong.add(f + ": the drum is not started");
                            }
                            drumEnd[i] = r + Columns.duration(
                                    tune.sources().get(e.source() - 1).rows(), slot.select(),
                                    slot.count(), song.playerHz());
                        }
                    }
                } else if (e.source() != 0 && !own) {
                    wrong.add(f + ": effect " + i + " runs source " + e.source()
                            + " where the dump flags no effect");
                }
                if (i == 1 && !second && e.source() != 0 && o.source() != 0
                        && e.target() == o.target()) {
                    wrong.add(f + ": effect 0 and effect 1 run on R" + e.target());
                }
                if (e.source() != 0 && e.target() < 13) {
                    owned |= 1 << e.target();
                    if (Sounds.kind(tune.sources().get(e.source() - 1)) == Effects.DRUM) {
                        mixer |= 0x09 << (e.target() - 8);
                    }
                }
            }
            int silent = silent(dump, dump[7] | mixer, owned);
            for (int c = 0; c < 13; c++) {
                int want = c == 7 ? dump[7] | mixer : dump[c];
                if ((owned & 1 << c) != 0) {
                    // While an effect writes a volume register, a row does
                    // not set that column (SPEC.md 1.3, section 6 rule 1).
                    if (c >= 8 && c <= 10 && model.written[c] >= 0) {
                        wrong.add(f + ": R" + c + "'s column is set to " + model.written[c]
                                + " while an effect runs on it");
                    }
                } else if (model.registers[c] != want && (c < 11 || envelope)
                        && ((silent & 1 << c) == 0 || model.written[c] >= 0)) {
                    wrong.add(f + ": R" + c + " is " + model.registers[c] + ", not " + want);
                }
            }
            if (envelope && (model.envelopeWritten != (dump[13] >= 0)
                    || (dump[13] >= 0 && model.registers[13] != dump[13]))) {
                wrong.add(f + ": R13 " + (model.envelopeWritten ? "written " + model.registers[13]
                        : "not written") + ", the dump " + (dump[13] >= 0 ? "writes " + dump[13]
                        : "does not write"));
            }
        }
        return wrong;
    }

    /** The period registers of a frame that are silent, one bit for each
     *  register. The tone of a voice is silent where {@code mixer}, the value
     *  of R7, turns it off, or where the volume is 0 without an effect on it.
     *  R6 is silent where the noise of all three voices is. A row can leave
     *  such a period out (YMXS, SPEC.md 6, rule 5), and the check then does
     *  the same. */
    static int silent(int[] dump, int mixer, int owned) {
        int off = mixer;                // bits 0 to 2 the tones, 3 to 5 the noise
        for (int v = 0; v < 3; v++) {
            if (dump[8 + v] == 0 && (owned & 1 << 8 + v) == 0) {
                off |= 0x09 << v;
            }
        }
        int out = (off & 0x38) == 0x38 ? 1 << 6 : 0;
        for (int v = 0; v < 3; v++) {
            if ((off & 1 << v) != 0) {
                out |= 3 << 2 * v;
            }
        }
        return out;
    }

    /** Whether a row sets one of R11 to R13, or uses the envelope as a volume.
     *  Without either the converter leaves the three unset, and the check
     *  leaves them out. */
    private static boolean envelope(byte[][] columns) {
        for (int r = 0; r < columns[0].length; r++) {
            if ((columns[11][r] | columns[12][r] | columns[13][r]) != 0
                    || ((columns[8][r] | columns[9][r] | columns[10][r]) & 0x10) != 0) {
                return true;
            }
        }
        return false;
    }

    /** The number of the source in the file that has the rows of
     *  {@code sound}: the running one if it has them, otherwise the first
     *  one, and 0 if there is none. */
    private static int number(List<Table> sources, Sources.Source sound, int running) {
        if (Sounds.same(sources.get(running - 1), sound)) {
            return running;
        }
        for (int i = 0; i < sources.size(); i++) {
            if (Sounds.same(sources.get(i), sound)) {
                return i + 1;
            }
        }
        return 0;
    }

    /** The kind of a file: a dump, a tune file, or neither. */
    enum Kind { DUMP, TUNE, NEITHER }

    /** The result for a file: its kind, and its faults, which can be none. */
    record Result(Path file, Kind kind, boolean pitched, List<String> wrong) {

        Result(Path file, Kind kind, List<String> wrong) {
            this(file, kind, false, wrong);
        }
    }

    /**
     * Checks a tune file without a dump (SPEC.md 6.4, rules 2(b), 2(i),
     * 3(c)). It reports:
     *
     * <ul>
     * <li>the number of a source, a transformation or a cut that the file
     *     does not have
     * <li>a stop that sets a mapping or a cut column, which a stop ignores
     * <li>a start or a change of the cut after which the cut ends beyond the
     *     last row of its source
     * <li>in a file with a pitch block, what does not follow rule 7: first in
     *     the block, then in the rows, and last in one more pass of the loop
     * </ul>
     */
    static List<String> places(TuneFile file) {
        PitchCheck pitch = Columns.pitches(file.effects()) ? new PitchCheck(file) : null;
        Table table = file.table();
        int transformations = file.transformations().size();
        // this count includes copy from frame, the last source, which does
        // not have a table (3.1.7)
        int sources = file.count();
        // the cut of each effect after the row, and the source that was last
        // started on it, 0 before the first start (SPEC.md 1.11.3) and for a
        // pitch source of version 17, which does not use the cut (1.11.1)
        int[] kept = new int[4];
        int[] last = new int[4];
        List<String> said = pitch == null ? new ArrayList<>() : pitch.block();
        byte[][] columns = Columns.of(table);
        for (int r = 0; r < table.rows(); r++) {
            if (pitch != null) {
                pitch.step();
            }
            for (int i = 0; i < 4; i++) {
                int source = columns[Columns.EFFECT + 4 * i + 1][r] & 0xFF;
                if ((source & 0x80) != 0 && (source & 0x7F) > sources) {
                    said.add(r + ": effect " + i + " starts source " + (source & 0x7F)
                            + ", and the file has " + Report.count(sources,
                            "source", "sources"));
                }
                int m = file.mapping(i);
                int mapping = m < 0 ? 0 : columns[m][r] & 0xFF;
                if ((mapping & 0x80) != 0 && source == 0x80) {
                    said.add(r + ": effect " + i + " stops and sets its mapping column, and a"
                            + " stop leaves the mapping as it is");
                } else if ((mapping & 0x80) != 0 && (mapping & 0x7F) > transformations) {
                    said.add(r + ": effect " + i + " maps through transformation "
                            + (mapping & 0x7F) + ", and the file has "
                            + Report.count(transformations, "transformation",
                            "transformations"));
                }
                boolean starts = (source & 0x80) != 0 && (source & 0x7F) >= 1
                        && (source & 0x7F) <= sources;
                if (starts) {
                    last[i] = pitch == null || pitch.cuts(i) ? source & 0x7F : 0;
                }
                int x = file.cut(i);
                int cut = x < 0 ? 0 : columns[x][r] & 0xFF;
                if ((cut & 0x80) != 0 && source == 0x80) {
                    said.add(r + ": effect " + i + " stops and sets its cut column, and a stop"
                            + " leaves the cut as it is");
                } else if ((cut & 0x80) != 0 && (cut & 0x7F) > file.cuts().size()) {
                    said.add(r + ": effect " + i + " runs under cut " + (cut & 0x7F)
                            + ", and the file has " + Report.count(file.cuts().size(), "cut",
                            "cuts"));
                } else {
                    if ((cut & 0x80) != 0) {
                        kept[i] = cut & 0x7F;
                    }
                    boolean recuts = (source & 0x80) == 0 && (cut & 0x80) != 0;
                    if ((starts || recuts) && kept[i] > 0 && last[i] > 0) {
                        TuneFile.Cut under = file.cuts().get(kept[i] - 1);
                        // copy from frame is a source of one row (3.1.7)
                        int rows = last[i] > file.sources().size() ? 1
                                : file.sources().get(last[i] - 1).rows();
                        if (under.last() >= rows) {
                            said.add(r + ": effect " + i + " runs source " + last[i] + " of "
                                    + Report.count(rows, "row", "rows") + " under cut "
                                    + kept[i] + ", rows " + under.first() + " to "
                                    + under.last());
                        }
                    }
                }
                if (pitch != null) {
                    said.addAll(pitch.effect(i));
                }
            }
        }
        if (pitch != null) {
            said.addAll(pitch.again(said));
        }
        return said;
    }

    /** Checks the file at {@code path} with the flags of the tool. For a dump
     *  that the converter does not accept, the fault is the message of the
     *  converter. */
    static Result of(Path path, List<String> flags) {
        byte[] data;
        try {
            data = Files.readAllBytes(path);
        } catch (IOException failed) {
            return new Result(path, Kind.DUMP, List.of("unreadable: " + Ymxs.reason(failed)));
        }
        return of(data, path, flags);
    }

    /** Checks a dump or a tune file in {@code data}. {@code path} is its name
     *  in the result. */
    static Result of(byte[] data, Path path, List<String> flags) {
        if (data.length >= 4 && Arrays.equals(Arrays.copyOf(data, 4), Tune.MAGIC)) {
            try {
                TuneFile file = TuneFile.read(data);
                return new Result(path, Kind.TUNE, Columns.pitches(file.effects()), places(file));
            } catch (RuntimeException failed) {
                return new Result(path, Kind.TUNE, List.of("the tune file does not read: "
                        + failed.getMessage()));
            }
        }
        if (Lha.isArchive(data)) {
            try {
                data = Lha.unpack(data);
            } catch (RuntimeException failed) {
                return new Result(path, Kind.DUMP, List.of("the archive does not unpack: "
                        + failed.getMessage()));
            }
        }
        if (!YmDump.isDump(data)) {
            return new Result(path, Kind.NEITHER, List.of());
        }
        try {
            return new Result(path, Kind.DUMP, of(data, flags));
        } catch (RuntimeException failed) {
            return new Result(path, Kind.DUMP, List.of("the converter fails on it: "
                    + failed.getMessage()));
        }
    }

    /** The files to check: those that are named, and for a directory the
     *  {@code .ym} and {@code .ymxr} files directly in it. The path of an
     *  empty name is that of the current directory, but it is a file here,
     *  which cannot be read. A directory without these is an error. */
    static List<Path> dumps(String[] args) throws IOException {
        List<Path> out = new ArrayList<>();
        for (String arg : args) {
            Path path = Path.of(arg);
            if (!arg.isEmpty() && Files.isDirectory(path)) {
                List<Path> under;
                try (Stream<Path> files = Files.list(path)) {
                    under = files.filter(p -> !Files.isDirectory(p)
                            && (p.toString().toLowerCase().endsWith(".ym")
                            || p.toString().toLowerCase().endsWith(".ymxr"))).sorted().toList();
                } catch (IOException failed) {
                    throw new IOException("cannot read " + arg + ": " + Ymxs.reason(failed),
                            failed);
                }
                if (under.isEmpty()) {
                    throw new IOException("no .ym or .ymxr file in " + arg);
                }
                out.addAll(under);
            } else {
                out.add(path);
            }
        }
        return out;
    }

    /**
     * {@code ymxr-check}: reads a dump or a tune file on standard input, and
     * prints a line with the result, with the faults below it. The exit code
     * is 1 if there are faults.
     *
     * <p>A dump is converted with the flags of the converter and compared
     * with the result. A tune file is checked by {@link #places}.
     *
     * <p>With files and directories as arguments, it checks all of these in
     * parallel, and prints a line for each and the totals at the end. For a
     * directory these are the {@code .ym} and {@code .ymxr} files directly in
     * it. The progress is on standard error, because thousands of files can
     * need minutes.
     */
    public static void main(String[] args) {
        Help.of("ymxr-check", args);
        List<String> args2 = new ArrayList<>(Arrays.asList(args));
        Tool tool = Tool.of("ymxr-check", args2, YmToYmxr.FLAGS);
        List<String> flags = new ArrayList<>();
        List<String> named = new ArrayList<>();
        for (String arg : args2) {
            (arg.startsWith("-") ? flags : named).add(arg);
        }
        // The flags are also checked for a tune file, which does not use them
        Ymxs.only(tool, flags, YmToYmxr.FLAGS);
        Ymxs.numbers(tool, flags);
        Report report = new Report(tool.reports());
        if (named.isEmpty()) {
            Result result = of(tool.bytes(), Path.of("standard input"), flags);
            said(result);
            Out.flush(tool);
            System.exit(result.kind() != Kind.NEITHER && result.wrong().isEmpty()
                    ? Tool.DONE : Tool.WRONG);
            return;
        }
        List<Path> files;
        try {
            files = dumps(named.toArray(new String[0]));
        } catch (IOException failed) {
            throw tool.wrong(Tool.FAILED, String.valueOf(failed.getMessage()));
        }
        report.say(Report.count(files.size(), "file", "files") + " to read"
                + (flags.isEmpty() ? "" : ", at " + String.join(" ", flags)));
        AtomicInteger read = new AtomicInteger();
        List<Result> results = files.parallelStream()
                .map(path -> {
                    Result result = of(path, flags);
                    report.progress("read", read.incrementAndGet(), files.size());
                    return result;
                }).toList();
        int dumps = 0;
        int failed = 0;
        int tunes = 0;
        int placed = 0;
        for (Result result : results) {
            if (result.kind() == Kind.DUMP) {
                dumps++;
                failed += result.wrong().isEmpty() ? 0 : 1;
            } else if (result.kind() == Kind.TUNE) {
                tunes++;
                placed += result.wrong().isEmpty() ? 0 : 1;
            }
            said(result);
        }
        int others = results.size() - dumps - tunes;
        Out.line(Report.count(dumps, "dump", "dumps") + ", " + failed + " wrong"
                + (tunes == 0 ? "" : ", " + Report.count(tunes, "tune file", "tune files")
                + ", " + placed + " wrong")
                + (others == 0 ? "" : ", " + Report.count(others, "file", "files")
                + " neither a dump nor a tune file"));
        Out.flush(tool);
        System.exit(failed == 0 && placed == 0 ? Tool.DONE : Tool.WRONG);
    }

    /** Prints the result for a file on standard output. */
    private static void said(Result result) {
        String name = result.file().getFileName().toString();
        if (result.kind() == Kind.NEITHER) {
            Out.line(name + ": neither a YM3!/YM3b/YM5!/YM6! dump nor a tune file");
        } else if (result.wrong().isEmpty()) {
            Out.line(name + (result.kind() == Kind.DUMP ? ": replays to its dump"
                    : result.pitched()
                    ? ": the source, mapping, cut and pitch numbers pass the check"
                    : ": the source, mapping and cut numbers pass the check"));
        } else {
            Out.line(name + ":");
            for (String line : result.wrong()) {
                Out.line("  " + line);
            }
        }
    }
}
