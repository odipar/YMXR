package org.ymxr;

import com.fasterxml.jackson.core.JsonProcessingException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.ymxs.Check;
import org.ymxs.Text;
import org.ymxs.YMXS.Multi;
import org.ymxs.tool.Tool;

/**
 * What the tools that read a YMXS file share: the flags they read, the
 * structure read off standard input, and the tune files it maps to
 * (doc/ymxs.md).
 *
 * <p>A YMXS multi of several tunes is a set of subtunes: one tune file
 * each, which {@link Sndh} puts behind one core.
 */
final class Ymxs {

    /** What the packer reads: the unit, the period multiple, the ring, the
     *  search for a better parse, the variant of the table with its cap,
     *  and whether the table has the bar column. */
    record Packing(int unit, int multiple, int ring, boolean copies, double seconds,
                   Tune.Variant variant, boolean bar) {

        /** The flag of the period multiple, {@code -periodQ}. */
        static final String PERIOD = "-period";

        /** The flag of the bar column (SPEC.md 1.13). */
        static final String BAR = "-perf";

        static Packing of(Tool tool, List<String> flags) {
            int unit = YmToYmxr.UNIT;
            int multiple = 1;
            int ring = Tune.CHOOSE;
            boolean copies = false;
            double seconds = 0;
            Tune.Variant variant;
            try {
                variant = variant(flags);
            } catch (IllegalArgumentException no) {
                throw tool.usage(String.valueOf(no.getMessage()));
            }
            for (String flag : flags) {
                if (flag.startsWith("-copies")) {
                    copies = true;
                    seconds = flag.length() > 7 ? decimal(tool, flag.substring(7), flag) : 0;
                } else if (flag.startsWith("-k")) {
                    unit = number(tool, flag.substring(2), flag);
                } else if (flag.startsWith("-m")) {
                    ring = number(tool, flag.substring(2), flag);
                } else if (flag.startsWith(PERIOD)) {
                    multiple = multiple(tool, flag);
                }
            }
            return new Packing(unit, multiple, ring, copies, seconds, variant,
                    flags.contains(BAR));
        }

        /** The multiple {@code -periodQ} names: 1, 2 or 4, and otherwise
         *  a usage error. */
        static int multiple(Tool tool, String flag) {
            int multiple = number(tool, flag.substring(PERIOD.length()), flag);
            if (Arrays.stream(Tune.MULTIPLES).noneMatch(one -> one == multiple)) {
                throw tool.usage("the period multiple is 1, 2 or 4, not " + multiple);
            }
            return multiple;
        }

        /** The variant the flags name: the last of {@code -dtx3},
         *  {@code -dtx4}, {@code -dtx5} and {@code -dtx6}, {@link Tune#DTX3}
         *  where none is named, and under {@code -dtx4} and {@code -dtx5}
         *  the T of {@code -capT}, 0 where {@code -cap} is absent.
         *  {@code -capT} is ignored under {@code -dtx3} and
         *  {@code -dtx6}. */
        static Tune.Variant variant(List<String> flags) {
            int variant = org.dtx.Dtx.DTX3;
            int cap = 0;
            for (String flag : flags) {
                if (flag.equals("-dtx3")) {
                    variant = org.dtx.Dtx.DTX3;
                } else if (flag.equals("-dtx4")) {
                    variant = org.dtx.Dtx.DTX4;
                } else if (flag.equals("-dtx5")) {
                    variant = org.dtx.Dtx.DTX5;
                } else if (flag.equals("-dtx6")) {
                    variant = org.dtx.Dtx.DTX6;
                } else if (flag.startsWith("-dtx")) {
                    throw new IllegalArgumentException("not a flag of the tool: " + flag);
                } else if (flag.startsWith("-cap")) {
                    try {
                        cap = Integer.parseInt(flag.substring(4));
                    } catch (NumberFormatException no) {
                        throw new IllegalArgumentException("not a number: " + flag);
                    }
                    if (cap < 0 || cap > 65535) {
                        throw new IllegalArgumentException("the cap is 0 to 65535, not " + cap);
                    }
                }
            }
            Tune.Variant named = new Tune.Variant(variant, cap);
            return named.capped() ? named : new Tune.Variant(variant, 0);
        }

        java.util.List<org.dtx.Packer> packers() {
            return Tune.packers(variant, copies, seconds);
        }
    }

    private Ymxs() {
    }

    /** The files the arguments name, removed from {@code flags}: each
     *  argument that begins with a character other than {@code -}. */
    static List<String> files(List<String> flags) {
        List<String> files = new ArrayList<>();
        for (java.util.Iterator<String> at = flags.iterator(); at.hasNext(); ) {
            String flag = at.next();
            if (!flag.startsWith("-")) {
                files.add(flag);
                at.remove();
            }
        }
        return files;
    }

    /** The multi of the structures the call names, read and checked: those
     *  of the files named, one file after another, else those of standard
     *  input.
     *
     * <p>A text is every structure in it, one after another, as
     * {@code ymxs-merge} reads several concatenated (YMXS, doc/tools.md
     * 8.1), and the multi is their tunes in that order. A file that fails
     * to read exits 2; a text that is not this form, or a structure no
     * player plays, exits 1, the file's name before the message where
     * files are named. A structure that plays, but not as written,
     * produces the warnings of YMXS, SPEC.md 6 on standard error and
     * passes: every tool that reads a tune reports those, so a fault a
     * writer left in is named where the tune is used rather than only
     * where it is checked.
     *
     * @throws RuntimeException where a file fails to read, or a text is not
     *     this form or is a structure no player plays: the tool exits and
     *     reports what
     */
    static Multi read(Tool tool, List<String> files) {
        List<org.ymxs.YMXS.Tune> tunes = new ArrayList<>();
        if (files.isEmpty()) {
            tunes.addAll(tunes(tool, "", tool.text()));
        }
        for (String name : files) {
            byte[] read;
            try {
                read = java.nio.file.Files.readAllBytes(java.nio.file.Path.of(name));
            } catch (java.io.IOException failed) {
                throw tool.wrong(Tool.FAILED, "cannot read " + name + ": " + failed.getMessage());
            }
            tunes.addAll(tunes(tool, name + ": ",
                    new String(read, java.nio.charset.StandardCharsets.UTF_8)));
        }
        Multi multi = new Multi(tunes);
        tool.warnings(multi);
        return multi;
    }

    /** The tunes of every structure in {@code text}, each checked, and an
     *  exit of 1 with the message after {@code named} where one is wrong.
     *  A text with no structure in it is not JSON. */
    private static List<org.ymxs.YMXS.Tune> tunes(Tool tool, String named, String text) {
        List<Multi> read;
        try {
            read = Text.readAll(text);
        } catch (IllegalArgumentException wrong) {
            // the parser's message without the location Jackson adds to
            // it, as the reader of one structure writes it
            String said = wrong.getCause() instanceof JsonProcessingException parse
                    ? "this is not JSON: " + parse.getOriginalMessage()
                    : String.valueOf(wrong.getMessage());
            throw tool.wrong(Tool.WRONG, named + said);
        }
        if (read.isEmpty()) {
            throw tool.wrong(Tool.WRONG, named + "this is not JSON: EOF");
        }
        List<org.ymxs.YMXS.Tune> tunes = new ArrayList<>();
        for (Multi one : read) {
            List<String> faults = Check.of(one);
            if (!faults.isEmpty()) {
                throw tool.wrong(Tool.WRONG, named + String.join("\n", faults));
            }
            tunes.addAll(one.tunes());
        }
        return tunes;
    }

    /** One tune file a tune, in the multi's order. A multi of several
     *  tunes is a set, and without {@code -m} its rings are chosen for it
     *  (tools.md 4.7). */
    static List<byte[]> tuneFiles(Tool tool, Multi multi, Packing packing, Report report) {
        List<byte[]> out = new ArrayList<>();
        if (multi.tunes().size() == 1 || packing.ring() != Tune.CHOOSE) {
            for (org.ymxs.YMXS.Tune tune : multi.tunes()) {
                out.add(tuneFile(tool, tune, packing, report));
            }
            return out;
        }
        List<Schema.Made> made = new ArrayList<>();
        List<Tune.Written> written = new ArrayList<>();
        List<Tune.Written> set;
        try {
            for (org.ymxs.YMXS.Tune tune : multi.tunes()) {
                Schema.Made one = bar(Schema.of(Padding.toUnit(tune, packing.unit(), report)),
                        packing, tune.title());
                made.add(one);
                // without copies: the set's choice packs with them through
                // the ring it chooses
                written.add(Tune.pack(one.columns(), one.sources(), one.rate(), packing.unit(),
                        packing.multiple(), Tune.CHOOSE, List.of(packing.packers().get(0)),
                        report, tune.title()));
            }
            set = SetRings.forSet(written, packing.packers(), report);
        } catch (IllegalArgumentException wrong) {
            throw tool.wrong(Tool.WRONG, String.valueOf(wrong.getMessage()));
        }
        for (int i = 0; i < set.size(); i++) {
            org.ymxs.YMXS.Tune tune = multi.tunes().get(i);
            Tune.packed(report, set.get(i), Tune.CHOSE_FOR_SET);
            row(report, tune, made.get(i), set.get(i).file());
            out.add(set.get(i).file());
        }
        SetRings.say(report, set);
        return out;
    }

    /** One tune file: the structure mapped onto the columns and packed. */
    static byte[] tuneFile(Tool tool, org.ymxs.YMXS.Tune tune, Packing packing, Report report) {
        Schema.Made made;
        Tune.Written written;
        try {
            made = bar(Schema.of(Padding.toUnit(tune, packing.unit(), report)), packing,
                    tune.title());
            // The writer's faults of the encoding are reported here as the
            // schema's are: a structure the columns or the header cannot
            // carry is the tune's, and the tool names it and exits 1.
            written = Tune.write(made.columns(), made.sources(), made.rate(),
                    packing.unit(), packing.multiple(), packing.ring(), packing.packers(),
                    report, tune.title());
        } catch (IllegalArgumentException wrong) {
            throw tool.wrong(Tool.WRONG, String.valueOf(wrong.getMessage()));
        }
        row(report, tune, made, written.file());
        return written.file();
    }

    /** {@code made} with the bar column after its other columns where
     *  {@code packing} names it, and otherwise as it is: the columns are
     *  packed once as DTX3 for the load model to read them (Load#bar). */
    private static Schema.Made bar(Schema.Made made, Packing packing, String name) {
        if (!packing.bar()) {
            return made;
        }
        Columns columns = made.columns();
        List<Integer> rings = Tune.rings(Tune.live(columns.column), columns.count(),
                packing.unit(), packing.multiple());
        int ring = packing.ring() != Tune.CHOOSE ? packing.ring()
                : rings.isEmpty() ? Tune.CHOOSE : rings.get(0);
        byte[] file = Tune.pack(columns, made.sources(), made.rate(), packing.unit(),
                packing.multiple(), ring, Tune.packers(), new Report(), name).file();
        TuneFile tune = TuneFile.read(file);
        byte[] bar = Load.bar(tune);
        byte[][] column = Arrays.copyOf(columns.column, columns.count() + 1);
        column[columns.count()] = bar;
        return new Schema.Made(new Columns(column, columns.repeat,
                columns.effects | Columns.BAR, columns.transformations, columns.cuts,
                columns.claims), made.sources(), made.rate());
    }

    /** A tune's row of the report (tools.md 7.3). */
    private static void row(Report report, org.ymxs.YMXS.Tune tune, Schema.Made made,
                            byte[] file) {
        report.row(title(tune), Report.count(org.ymxs.Tunes.size(tune.table()), "row", "rows")
                + " at " + made.rate() + " Hz, "
                + Report.count(made.sources().count(), "source", "sources") + ": "
                + Report.count(file.length, "byte", "bytes"));
    }

    /** What a tune is called, its writer where it has no title. */
    static String title(org.ymxs.YMXS.Tune tune) {
        return tune.title().isBlank() ? "(untitled)" : tune.title().strip();
    }

    /** The flags a tool reads beyond {@code -silent}, so that
     *  {@link Tool#of} leaves them for the tool. */
    static final String[] PACKING = {"-k", "-m", "-copies", "-dtx3", "-dtx4", "-dtx5",
        "-dtx6", "-cap", Packing.PERIOD, Packing.BAR};

    /** The tags {@code ymxs-to-sndh} reads, the switches that select the
     *  core among the ninety-six (BINARIES.md 2.1), and the clock asked
     *  for. */
    static final String[] TAGS = {"-t", "-c", "-w", Sndh.RASTER, "-lean", "-pcrel", "-abs",
        "-callbacks", "-buffered", "-vbl", "-tc"};

    /** The row count {@code ymxs-to-prg} reads. */
    static final String[] ROWS = {"-r"};

    /** The clocks the two program writers read: {@code -vbl} and
     *  {@code -tc}, each over the clock the file names, and {@code -pal},
     *  the VBL on a 50 Hz colour display and Timer C on another. */
    static final String[] CLOCKS = {"-vbl", "-tc", "-pal"};

    /** The clock asked for, where the two flags name one; a call that
     *  names both is wrong (exit 2). */
    static Sndh.Asked asked(Tool tool, List<String> flags) {
        Sndh.Asked asked = Sndh.Asked.CHOSEN;
        for (String flag : flags) {
            if (flag.equals("-vbl") || flag.equals("-tc")) {
                Sndh.Asked one = flag.equals("-vbl") ? Sndh.Asked.VBL : Sndh.Asked.TIMER_C;
                if (asked != Sndh.Asked.CHOSEN && asked != one) {
                    throw tool.usage("-vbl and -tc name two clocks");
                }
                asked = one;
            }
        }
        return asked;
    }

    /** Whether {@code -pal} is passed: the stub then reads the display as
     *  it starts a subtune (BINARIES.md 4.7). A call that passes it with
     *  {@code -vbl} or {@code -tc}, or passes those two, is wrong (exit
     *  2), the first two of the three it passes named in that order. */
    static boolean pal(Tool tool, List<String> flags) {
        Sndh.Asked asked = asked(tool, flags);
        if (!flags.contains("-pal")) {
            return false;
        }
        if (asked != Sndh.Asked.CHOSEN) {
            throw tool.usage((asked == Sndh.Asked.VBL ? "-vbl" : "-tc")
                    + " and -pal name two clocks");
        }
        return true;
    }

    /** Every argument checked against the flags the tool reads: a call
     *  that passes another, or a file name, is wrong (exit 2). */
    static void only(Tool tool, List<String> flags, String[]... reads) {
        for (String flag : flags) {
            boolean read = false;
            for (String[] set : reads) {
                for (String one : set) {
                    read |= flag.startsWith(one);
                }
            }
            if (!read) {
                throw tool.usage("not a flag of the tool: " + flag);
            }
        }
    }

    /** Every flag with a number in it read, so a call this cannot read is
     *  an exit of 2 before standard input is read. */
    static void numbers(Tool tool, List<String> flags) {
        Packing.of(tool, flags);
        for (String flag : flags) {
            if (Sndh.countsRows(flag) && !flag.equals("-r")) {
                rows(tool, List.of(flag), 0);
            }
        }
    }

    /** The row count {@code -rROWS} names, {@code none} where the call
     *  names none. */
    static long rows(Tool tool, List<String> flags, long none) {
        for (String flag : flags) {
            if (Sndh.countsRows(flag)) {
                try {
                    return Long.parseLong(flag.substring(2));
                } catch (NumberFormatException no) {
                    throw tool.usage("not a row count: " + flag);
                }
            }
        }
        return none;
    }

    private static int number(Tool tool, String said, String flag) {
        try {
            return Integer.parseInt(said);
        } catch (NumberFormatException no) {
            throw tool.usage("not a number: " + flag);
        }
    }

    private static double decimal(Tool tool, String said, String flag) {
        try {
            return Double.parseDouble(said);
        } catch (NumberFormatException no) {
            throw tool.usage("not a number: " + flag);
        }
    }
}
