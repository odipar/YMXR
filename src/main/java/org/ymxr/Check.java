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
 * Compares a converted tune with its YM recording, frame by frame:
 * register writes, effect source, target and rate. Registers used by
 * effects are checked against unset frame columns because ticks write
 * them.
 *
 * <p>For a tune file alone, {@link #places} checks source and
 * transformation numbers against file counts and reports a set mapping
 * column on a stop (SPEC.md 6.4).
 */
final class Check {

    /** The wrong frames listed for one tune, at most. */
    static final int MOST = 20;

    private Check() {
    }

    /** What is wrong with the dump's conversion at the tool's defaults, or
     *  an empty list where every frame replays to the dump. */
    static List<String> of(byte[] dump) {
        return of(dump, List.of());
    }

    /**
     * What is wrong with the dump's conversion at the tool's flags, or
     * an empty list where every frame replays to the dump: the tune's rows are
     * stepped through one pass and the loop once, as the kit's record runs
     * (SPEC.md 7), each row checked against its frame of the dump. The
     * converter reads the dump through YMXS, and the frames, slots and
     * sources it is checked against are read here ({@link YmDump},
     * {@link Effects}, {@link Sounds}).
     */
    static List<String> of(byte[] dumped, List<String> flags) {
        List<String> wrong = new ArrayList<>();
        YmToYmxr.Converted converted = YmToYmxr.convert(dumped, flags, new Report());
        YmDump.Song song = YmDump.read(dumped);
        Sounds sounds = new Sounds(song);
        Sources sources = converted.sources();
        Tune.Written written = converted.written();
        TuneFile tune = TuneFile.read(written.file());
        if (tune.frameRate() != song.playerHz()) {
            wrong.add("the frame rate is " + tune.frameRate() + ", not " + song.playerHz());
        }
        // the frame of the dump each row of the table answers to (SPEC.md
        // 6, rule 6): -1 for a row that sets no column, and the rows of a
        // loop written again answer to its frames again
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
        Replay model = new Replay(tune.table(), tune.effects());
        int[] drumEnd = {-1, -1};
        int calls = Trace.calls(tune.table());
        for (int call = 0; call < calls && wrong.size() < MOST; call++) {
            int r = model.row();
            if (r == rows) {
                break;                              // a tune that plays once has played
            }
            model.step();
            int f = frames[r];
            if (f < 0) {
                // a row that sets no column: every register keeps its value, and the
                // effects run on through it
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
            for (int i = 0; i < 2; i++) {
                Replay.Effect e = model.effect[i];
                Effects.Slot slot = slots[i];
                // A drum on a voice preempts a SID there: while the other
                // effect runs a drum on this slot's voice, the SID the dump
                // flags runs no source.
                Replay.Effect o = model.effect[1 - i];
                boolean preempted = slot.kind() == Effects.SID && o.source() != 0
                        && Sounds.kind(tune.sources().get(o.source() - 1)) == Effects.DRUM
                        && o.target() == slot.target();
                Sources.Source flagged = sounds.of(slot);
                if (preempted) {
                    if (e.source() != 0) {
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
                            if (!e.started()) {
                                wrong.add(f + ": the drum is not started");
                            }
                            drumEnd[i] = r + Columns.duration(
                                    tune.sources().get(e.source() - 1).rows(), slot.select(),
                                    slot.count(), song.playerHz());
                        }
                    }
                } else if (e.source() != 0) {
                    boolean drum = Sounds.kind(tune.sources().get(e.source() - 1)) == Effects.DRUM;
                    if (!drum || r >= drumEnd[i]) {
                        wrong.add(f + ": effect " + i + " runs source " + e.source()
                                + " where the dump flags no effect");
                    }
                }
                if (e.source() != 0 && e.target() < 13) {
                    owned |= 1 << e.target();
                    if (Sounds.kind(tune.sources().get(e.source() - 1)) == Effects.DRUM) {
                        mixer |= 0x09 << (e.target() - 8);
                    }
                }
            }
            for (int c = 0; c < 13; c++) {
                int want = c == 7 ? dump[7] | mixer : dump[c];
                if ((owned & 1 << c) != 0) {
                    // While an effect runs on a volume register no row sets
                    // that column (SPEC.md 1.3, section 6 rule 1).
                    if (c >= 8 && c <= 10 && model.written[c] >= 0) {
                        wrong.add(f + ": R" + c + "'s column is set to " + model.written[c]
                                + " while an effect runs on it");
                    }
                } else if (model.registers[c] != want) {
                    wrong.add(f + ": R" + c + " is " + model.registers[c] + ", not " + want);
                }
            }
            if (model.envelopeWritten != (dump[13] >= 0)
                    || (dump[13] >= 0 && model.registers[13] != dump[13])) {
                wrong.add(f + ": R13 " + (model.envelopeWritten ? "written " + model.registers[13]
                        : "not written") + ", the dump " + (dump[13] >= 0 ? "writes " + dump[13]
                        : "does not write"));
            }
        }
        return wrong;
    }

    /** The number of the file's source with the rows of {@code sound}: the
     *  running one where it has them, else the first, and 0 where the file
     *  has none. */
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

    /** What a file is to the tool: a dump, a tune file, or neither. */
    enum Kind { DUMP, TUNE, NEITHER }

    /** What one line of the tool reports of a file: its kind, and an empty
     *  list, or the faults. */
    record Result(Path file, Kind kind, List<String> wrong) {
    }

    /**
     * reports source numbers above the file's source count,
     * transformation numbers above its transformation count, cut numbers
     * above its cut count, stops with a set mapping or cut column, and a
     * start or a recut under a cut that ends past the last row of the
     * source it runs (SPEC.md 6.4, rules 2(b), 2(i), 3(c)). A stop ignores
     * those two columns.
     */
    static List<String> places(TuneFile file) {
        Table table = file.table();
        int transformations = file.transformations().size();
        // S counts copy from frame, source S without a table (3.1.7)
        int sources = file.count();
        // the kept cut of each effect after the row, and the source last
        // started on it, 0 before the first start (SPEC.md 1.11.3)
        int[] kept = new int[4];
        int[] last = new int[4];
        List<String> said = new ArrayList<>();
        byte[][] columns = Columns.of(table);
        for (int r = 0; r < table.rows(); r++) {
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
                    last[i] = source & 0x7F;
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
            }
        }
        return said;
    }

    /** The file at {@code path}, checked at the tool's flags; a dump the
     *  converter rejects is one line saying why. */
    static Result of(Path path, List<String> flags) {
        byte[] data;
        try {
            data = Files.readAllBytes(path);
        } catch (IOException failed) {
            return new Result(path, Kind.DUMP, List.of("unreadable: " + failed.getMessage()));
        }
        return of(data, path, flags);
    }

    /** The dump or the tune file in {@code data}, under the name it is
     *  reported by. */
    static Result of(byte[] data, Path path, List<String> flags) {
        if (data.length >= 4 && Arrays.equals(Arrays.copyOf(data, 4), Tune.MAGIC)) {
            try {
                return new Result(path, Kind.TUNE, places(TuneFile.read(data)));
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

    /** The files named, and every {@code .ym} and {@code .ymxr} under a
     *  directory named. */
    static List<Path> dumps(String[] args) throws IOException {
        List<Path> out = new ArrayList<>();
        for (String arg : args) {
            Path path = Path.of(arg);
            if (Files.isDirectory(path)) {
                try (Stream<Path> files = Files.list(path)) {
                    out.addAll(files.filter(p -> p.toString().toLowerCase().endsWith(".ym")
                            || p.toString().toLowerCase().endsWith(".ymxr")).sorted().toList());
                }
            } else {
                out.add(path);
            }
        }
        return out;
    }

    /**
     * {@code ymxr-check}: a YM5!/YM6! dump on standard input, one line on
     * standard output saying whether the tune it converts to replays to
     * that dump, and the wrong frames under it where it does not. The
     * flags are the converter's, and an exit of 1 marks a dump that does not
     * replay. A tune file on standard input is read as SPEC.md 6.4
     * defines ({@link #places}), and exit 1 marks one with a line of it.
     *
     * <p>A corpus is read by naming files and directories instead:
     * {@code ymxr-check corpus/} reads every {@code .ym} and {@code .ymxr}
     * under it, in parallel, one line a file and a count at the end. The tool reports how
     * far through it is on standard error, which a run of thousands runs
     * for minutes.
     */
    public static void main(String[] args) {
        Help.of("ymxr-check", args);
        List<String> args2 = new ArrayList<>(Arrays.asList(args));
        Tool tool = Tool.of("ymxr-check", args2, "-k", "-m", "-r", "-copies", "-dtx3",
                "-dtx4", "-dtx5", "-dtx6", "-cap", Ymxs.Packing.PERIOD);
        List<String> flags = new ArrayList<>();
        List<String> named = new ArrayList<>();
        for (String arg : args2) {
            (arg.startsWith("-") ? flags : named).add(arg);
        }
        Ymxs.numbers(tool, flags);
        Report report = new Report(tool.reports());
        if (named.isEmpty()) {
            Result result = of(tool.bytes(), Path.of("standard input"), flags);
            said(result);
            System.out.flush();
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
        System.out.println(Report.count(dumps, "dump", "dumps") + ", " + failed + " wrong"
                + (tunes == 0 ? "" : ", " + Report.count(tunes, "tune file", "tune files")
                + ", " + placed + " wrong")
                + (others == 0 ? "" : ", " + Report.count(others, "file", "files")
                + " neither a dump nor a tune file"));
        System.out.flush();
        System.exit(failed == 0 && placed == 0 ? Tool.DONE : Tool.WRONG);
    }

    /** One file's verdict, on standard output, which the tool is for. */
    private static void said(Result result) {
        String name = result.file().getFileName().toString();
        if (result.kind() == Kind.NEITHER) {
            System.out.println(name + ": neither a YM3!/YM3b/YM5!/YM6! dump nor a tune file");
        } else if (result.wrong().isEmpty()) {
            System.out.println(name + (result.kind() == Kind.DUMP ? ": replays to its dump"
                    : ": every start follows rule 3"));
        } else {
            System.out.println(name + ":");
            for (String line : result.wrong()) {
                System.out.println("  " + line);
            }
        }
    }
}
