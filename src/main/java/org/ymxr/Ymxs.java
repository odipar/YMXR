package org.ymxr;

import com.fasterxml.jackson.core.JsonProcessingException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessDeniedException;
import java.nio.file.FileSystemException;
import java.nio.file.NoSuchFileException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.ymxs.Check;
import org.ymxs.Text;
import org.ymxs.YMXS.Multi;
import org.ymxs.tool.Tool;

/**
 * Has what the tools share that read a YMXS file: their flags, the read of
 * the structure, and the conversion to tune files (doc/ymxs.md).
 *
 * <p>A structure with several tunes is a set. Each tune becomes a tune file,
 * and {@link Sndh} puts these behind one core as subtunes.
 */
final class Ymxs {

    /** The settings of the packer: the unit, the multiple of the period, the
     *  size of the ring, whether and how long to search for copies, the DTX
     *  variant with its limits, whether the table gets the bar column, when
     *  the volumes of a sample share one source, and the bytes of the lookups
     *  that the player then needs. */
    record Packing(int unit, int multiple, int ring, boolean copies, double seconds,
                   Tune.Variant variant, boolean bar, Share.When share, int lookups) {

        /** The flag for the multiple of the period, {@code -periodQ}. */
        static final String PERIOD = "-period";

        /** The flag for the bar column (SPEC.md 1.13). */
        static final String BAR = "-perf";

        /** The flags for one source for a sample that plays at several
         *  volumes, and for a separate source for each ({@link Share}). By
         *  default this depends on the number of bytes. */
        static final String SHARE = "-share";
        static final String SEPARATE = "-separate";

        /** The flag for a DTX7 tune that has the player for itself
         *  ({@link Tune.Variant}). */
        static final String PAIRS = "-pairs";

        /** The flag for the most calls that are open at once, {@code -dD}
         *  ({@link Tune.Variant}). */
        static final String DEPTH = "-d";

        /** The flag for {@link Tune.Variant#extra}. */
        static final String EXTRA = "-extra";

        /** Whether a flag is {@code -dD}. The flags for the variants begin
         *  with {@code -d} too. */
        static boolean isDepth(String flag) {
            return flag.startsWith(DEPTH) && !flag.startsWith("-dtx");
        }

        static Packing of(Tool tool, List<String> flags) {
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
            int unit = variant.unit();
            Share.When share = Share.When.SMALLER;
            for (String flag : flags) {
                if (flag.equals(SHARE)) {
                    share = Share.When.ALWAYS;
                } else if (flag.equals(SEPARATE)) {
                    share = Share.When.NEVER;
                } else if (flag.startsWith("-copies")) {
                    copies = true;
                    seconds = flag.length() > 7 ? decimal(tool, flag.substring(7), flag) : 0;
                } else if (flag.startsWith("-k")) {
                    unit = number(tool, flag.substring(2), flag);
                    try {
                        variant.checkUnit(unit);
                    } catch (IllegalArgumentException no) {
                        throw tool.usage(String.valueOf(no.getMessage()));
                    }
                } else if (flag.startsWith("-m")) {
                    ring = number(tool, flag.substring(2), flag);
                } else if (flag.startsWith(PERIOD)) {
                    multiple = multiple(tool, flag);
                }
            }
            try {
                checkFlags(variant, flags);
            } catch (IllegalArgumentException no) {
                throw tool.usage(String.valueOf(no.getMessage()));
            }
            return new Packing(unit, multiple, ring, copies,
                    seconds, variant, flags.contains(BAR), share, lookups(flags));
        }

        /** These settings with this variant. */
        private Packing with(Tune.Variant other) {
            return new Packing(unit, multiple, ring, copies, seconds, other, bar, share,
                    lookups);
        }

        /** These settings for a file of one tune, which has the player for
         *  that tune alone. {@code -pairs} is then the default for DTX7. */
        Packing alone() {
            return with(variant.withPairs(true));
        }

        /** These settings for a call with this number of tunes. Several tunes
         *  share a state block, so {@code -pairs} is only for a call with
         *  one. */
        Packing shared(int tunes) {
            return with(variant.withPairs(variant.pairs() && tunes == 1));
        }

        /** The number of bytes by which the player of these flags is larger
         *  with transformations. For a tune file it is that of the player
         *  that is linked for it, which is the default. */
        private static int lookups(List<String> flags) {
            boolean buffered = flags.stream().anyMatch(flag -> flag.equals("-buffered")
                    || flag.startsWith(Prg.FILL[0]));
            return Share.LOOKUPS + (buffered ? Share.BUFFERED : 0)
                    + (flags.contains("-carried")
                            ? Share.CARRIED + (buffered ? Share.BOTH : 0) : 0);
        }

        /** The multiple in {@code -periodQ}, which is 1, 2 or 4. Another
         *  value is an error in the call. */
        static int multiple(Tool tool, String flag) {
            int multiple = number(tool, flag.substring(PERIOD.length()), flag);
            if (Arrays.stream(Tune.MULTIPLES).noneMatch(one -> one == multiple)) {
                throw tool.usage("the period multiple is 1, 2 or 4, not " + multiple);
            }
            return multiple;
        }

        /** The variant that the flags select: the last one of {@code -dtx3}
         *  to {@code -dtx7}, or DTX7 by default. {@code -capT} sets the cap
         *  for DTX4 and DTX5, which is 0 by default, and {@code -dD} the
         *  depth for DTX5 to DTX7. A flag that the variant does not have is
         *  not an error here ({@link #checkFlags}). */
        static Tune.Variant variant(List<String> flags) {
            int variant = org.dtx.Dtx.DTX7;
            int cap = 0;
            int depth = org.dtx.Dtx4.DEPTH;
            int extra = Tune.EXTRA;
            for (String flag : flags) {
                if (flag.equals(PAIRS)) {
                    continue;
                } else if (flag.equals("-dtx3")) {
                    variant = org.dtx.Dtx.DTX3;
                } else if (flag.equals("-dtx4")) {
                    variant = org.dtx.Dtx.DTX4;
                } else if (flag.equals("-dtx5")) {
                    variant = org.dtx.Dtx.DTX5;
                } else if (flag.equals("-dtx6")) {
                    variant = org.dtx.Dtx.DTX6;
                } else if (flag.equals("-dtx7")) {
                    variant = org.dtx.Dtx.DTX7;
                } else if (flag.startsWith("-dtx") || flag.startsWith(PAIRS)) {
                    throw new IllegalArgumentException("not a flag of the tool: " + flag);
                } else if (flag.startsWith("-cap")) {
                    try {
                        cap = Numbers.whole(flag.substring(4));
                    } catch (NumberFormatException no) {
                        throw new IllegalArgumentException("not a number: " + flag);
                    }
                    if (cap < 0 || cap > 65535) {
                        throw new IllegalArgumentException("the cap is 0 to 65535, not " + cap);
                    }
                } else if (flag.startsWith(EXTRA)) {
                    try {
                        extra = Numbers.whole(flag.substring(EXTRA.length()));
                    } catch (NumberFormatException no) {
                        throw new IllegalArgumentException("not a number: " + flag);
                    }
                    if (extra < 0 || extra > org.maat.RowPacker.EXTRA_MOST) {
                        throw new IllegalArgumentException("the extra is 0 to "
                                + org.maat.RowPacker.EXTRA_MOST + " thousandths, not " + extra);
                    }
                } else if (isDepth(flag)) {
                    try {
                        depth = Numbers.whole(flag.substring(DEPTH.length()));
                    } catch (NumberFormatException no) {
                        throw new IllegalArgumentException("not a number: " + flag);
                    }
                    if (depth < 1 || depth > org.maat.MaatFormat.DEPTH_MOST) {
                        throw new IllegalArgumentException("the depth is 1 to "
                                + org.maat.MaatFormat.DEPTH_MOST + ", not " + depth);
                    }
                }
            }
            Tune.Variant named = new Tune.Variant(variant, cap);
            return (named.capped() ? named : new Tune.Variant(variant, 0))
                    .withDepth(depth).withPairs(flags.contains(PAIRS)).withExtra(extra);
        }

        /** Throws for the first flag that this variant does not have (tools.md
         *  4.9). The value of a flag is checked before this. */
        static void checkFlags(Tune.Variant variant, List<String> flags) {
            for (String flag : flags) {
                String name = "";
                String tables = "";
                boolean fits = true;
                if (flag.startsWith("-copies")) {
                    name = "-copies";
                    fits = !variant.maat();
                    tables = "DTX3";
                } else if (flag.startsWith("-cap")) {
                    name = "-cap";
                    fits = variant.capped();
                    tables = "DTX4 and DTX5";
                } else if (flag.startsWith(PERIOD)) {
                    name = PERIOD;
                    fits = variant.periods();
                    tables = "DTX3 to DTX6";
                } else if (flag.startsWith(EXTRA) || flag.equals(PAIRS)) {
                    name = flag.equals(PAIRS) ? PAIRS : EXTRA;
                    fits = variant.dtx() == org.dtx.Dtx.DTX7;
                    tables = "DTX7";
                } else if (isDepth(flag)) {
                    name = DEPTH;
                    fits = variant.nested();
                    tables = "DTX5 to DTX7";
                } else if (flag.startsWith("-m")) {
                    name = "-m";
                    fits = variant.dtx() != org.dtx.Dtx.DTX6;
                    tables = "DTX3 to DTX5 and DTX7";
                }
                if (!fits) {
                    throw new IllegalArgumentException(name + " is a flag for " + tables
                            + ", and the table is DTX" + variant.dtx());
                }
            }
        }

        /** Ends the tool if {@code -pairs} is passed for this number of tunes
         *  and it is not one: several tunes share a state block. */
        static void checkPairs(Tool tool, List<String> flags, int tunes) {
            if (tunes != 1 && flags.contains(PAIRS)) {
                throw tool.usage(PAIRS + " is for one tune, and the call has " + tunes);
            }
        }

        java.util.List<org.dtx.Packer> packers() {
            return Tune.packers(variant, copies, seconds);
        }
    }

    private Ymxs() {
    }

    /** The files in the arguments, which are removed from {@code flags}. A
     *  file is an argument that does not begin with {@code -}. */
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

    /** Reads the structures of the call and checks them. They come from the
     *  files, one after another, or from standard input if there are no
     *  files. A file can have several structures after each other, as for
     *  {@code ymxs-merge} (YMXS, doc/tools.md 8.1). The result has all their
     *  tunes in this order.
     *
     *  <p>A file that cannot be read ends the tool with exit 2. A file that
     *  is not UTF-8 or not a structure, or a structure that cannot be played,
     *  ends it with exit 1. The name of the file comes before the message.
     *
     *  <p>The warnings of YMXS go to standard error (YMXS, SPEC.md 6). They
     *  are for a structure that can be played, but not exactly as it is
     *  written. Every tool that reads a tune prints them, because many people
     *  never run the check.
     *
     *  <p>With {@code -unheard} the tunes are those without the periods of
     *  silent voices, and so are the warnings (YMXS, doc/tools.md 3.9). */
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
                throw tool.wrong(Tool.FAILED, "cannot read " + name + ": " + reason(failed));
            }
            String text;
            try {
                text = Text.decoded(read);
            } catch (IllegalArgumentException wrong) {
                throw tool.wrong(Tool.WRONG, name + ": " + wrong.getMessage());
            }
            tunes.addAll(tunes(tool, name + ": ", text));
        }
        Multi multi = tool.heard(new Multi(tunes));
        tool.warnings(multi);
        return multi;
    }

    /** The end of the message of {@link #noStructure} for a tool that needs a
     *  tune file. */
    static final String TO_TUNE = "ymxs-to-ymxr makes a tune file from it";

    /** Ends the tool with exit code 1 if the file is a YMXS structure (tools.md
     *  3.9). {@code file} is the name of the file, or empty for standard
     *  input, and {@code instead} is the end of the message, with the tool for
     *  a structure. */
    static void noStructure(Tool tool, String file, byte[] data, String instead) {
        if (isStructure(data)) {
            throw tool.wrong(Tool.WRONG, (file.isEmpty() ? "" : file + ": ")
                    + "this is a YMXS structure: " + instead);
        }
    }

    /** Whether the data begins as JSON and has the string "ymxs", the format
     *  of a structure. */
    static boolean isStructure(byte[] data) {
        int at = data.length >= 3 && (data[0] & 0xFF) == 0xEF && (data[1] & 0xFF) == 0xBB
                && (data[2] & 0xFF) == 0xBF ? 3 : 0;
        while (at < data.length && " \t\r\n".indexOf(data[at]) >= 0) {
            at++;
        }
        return at < data.length && data[at] == '{'
                && new String(data, StandardCharsets.ISO_8859_1).contains("\"ymxs\"");
    }

    /** The reason why a file cannot be read, in the words of the Go tree. The
     *  message of Java begins with the name of the file, and has only that
     *  name if the file is not there or may not be read. */
    static String reason(IOException failed) {
        if (failed instanceof NoSuchFileException) {
            return "no such file or directory";
        }
        if (failed instanceof AccessDeniedException) {
            return "permission denied";
        }
        String said = failed instanceof FileSystemException at && at.getReason() != null
                ? at.getReason() : String.valueOf(failed.getMessage());
        return said.isEmpty() ? said : said.substring(0, 1).toLowerCase(Locale.ROOT)
                + said.substring(1);
    }

    /** The tunes of all structures in {@code text}, after a check of each. If
     *  one is wrong, the tool ends with exit 1, and the message begins with
     *  {@code named}. An empty text is not JSON. */
    private static List<org.ymxs.YMXS.Tune> tunes(Tool tool, String named, String text) {
        List<Multi> read;
        try {
            read = Text.readAll(text);
        } catch (IllegalArgumentException wrong) {
            // the message of the parser without the location that Jackson
            // adds, as for a single structure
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

    /** A tune file for each tune, in the same order. For a set without
     *  {@code -m}, the size of the ring is chosen for all tunes together
     *  (tools.md 4.7). {@code named} is the tool, for the warnings. */
    static List<byte[]> tuneFiles(String named, Tool tool, Multi multi, Packing call,
                                  Report report) {
        Packing packing = call.shared(multi.tunes().size());
        List<org.ymxs.YMXS.Tune> tunes = shared(multi.tunes(), packing, report);
        List<byte[]> out = new ArrayList<>();
        if (tunes.size() == 1 || packing.ring() != Tune.CHOOSE) {
            for (int i = 0; i < tunes.size(); i++) {
                out.add(tuneFile(named, numbered(tunes, i), tool, tunes.get(i), packing, report));
            }
            return out;
        }
        List<Schema.Made> made = new ArrayList<>();
        List<Tune.Written> written = new ArrayList<>();
        List<Tune.Written> set;
        String number = "";
        try {
            for (int i = 0; i < tunes.size(); i++) {
                org.ymxs.YMXS.Tune tune = tunes.get(i);
                number = numbered(tunes, i);
                Schema.Made one = bar(prepared(named, number, tune, packing, report),
                        packing, tune.metadata().title());
                made.add(one);
                // Without copies here. They depend on the size of the ring,
                // which is chosen after this, and then the tunes are packed
                // again.
                written.add(Tune.pack(one.columns(), one.sources(), one.rate(), packing.unit(),
                        packing.multiple(), Tune.CHOOSE, List.of(packing.packers().get(0)),
                        report, tune.metadata().title()));
            }
            // an error of forSet is about the whole set
            number = "";
            set = SetRings.forSet(written, packing.packers(), report);
        } catch (IllegalArgumentException wrong) {
            throw tool.wrong(Tool.WRONG, number + wrong.getMessage());
        }
        for (int i = 0; i < set.size(); i++) {
            Tune.packed(report, set.get(i), Tune.CHOSE_FOR_SET);
            row(report, tunes.get(i), made.get(i), set.get(i).file());
            out.add(set.get(i).file());
        }
        SetRings.say(report, set);
        return out;
    }

    /** The number of tune {@code i}, for a message about it. It is empty for
     *  a call with one tune (tools.md 7.1, 7.2). */
    private static String numbered(List<org.ymxs.YMXS.Tune> tunes, int i) {
        return tunes.size() == 1 ? "" : "tune " + (i + 1) + ": ";
    }

    /** A tune file for one tune: its columns, packed. Each message about the
     *  tune begins with {@code number}. */
    private static byte[] tuneFile(String named, String number, Tool tool,
                                   org.ymxs.YMXS.Tune tune, Packing packing, Report report) {
        Schema.Made made;
        Tune.Written written;
        try {
            made = bar(prepared(named, number, tune, packing, report), packing,
                    tune.metadata().title());
            // A structure can have more than the columns or the header can
            // store. This is an error in the tune, so it is reported in the
            // same way as an error of the schema, with exit 1.
            written = Tune.write(made.columns(), made.sources(), made.rate(),
                    packing.unit(), packing.multiple(), packing.ring(), packing.packers(),
                    report, tune.metadata().title());
        } catch (IllegalArgumentException wrong) {
            throw tool.wrong(Tool.WRONG, number + wrong.getMessage());
        }
        row(report, tune, made, written.file());
        return written.file();
    }

    /** The tunes of a call, in which a sample that is another one at a
     *  different volume is replaced by that one. By default this depends on
     *  the number of bytes of all tunes together ({@link Share#saves}). */
    private static List<org.ymxs.YMXS.Tune> shared(List<org.ymxs.YMXS.Tune> tunes,
                                                   Packing packing, Report report) {
        if (packing.share() == Share.When.NEVER) {
            return tunes;
        }
        List<Share.Shared> shared = tunes.stream().map(Share::of).toList();
        int replaced = shared.stream().mapToInt(Share.Shared::replaced).sum();
        if (packing.share() == Share.When.SMALLER) {
            if (replaced == 0) {
                return tunes;
            }
            if (!Share.saves(tunes, shared, packing.lookups())) {
                report.say("the samples: " + replaced
                        + " kept, because using another one at its volume needs more bytes");
                return tunes;
            }
        }
        report.say("the samples: " + replaced + " replaced by another one at its volume");
        return shared.stream().map(Share.Shared::tune).toList();
    }

    /** The columns of a tune, with rows added until the length fits the
     *  unit. Prints the warnings about them. Each of these, and each note
     *  about the added rows, has {@code number} before it. */
    private static Schema.Made prepared(String named, String number, org.ymxs.YMXS.Tune tune,
                                        Packing packing, Report report) {
        Schema.Made made = Schema.of(Padding.toUnit(tune, packing.unit(), report, number));
        made.warnings().forEach(one -> System.err.println(named + ": warning: " + number + one));
        return made;
    }

    /** {@code made} with the bar column added if {@code packing} has it. The
     *  load model reads a tune file, so the columns are first packed as DTX3
     *  for it ({@link Load#bar}). */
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
                columns.claims, columns.pitch), made.sources(), made.rate(), made.warnings());
    }

    /** Prints the row of a tune in the report (tools.md 7.3). */
    private static void row(Report report, org.ymxs.YMXS.Tune tune, Schema.Made made,
                            byte[] file) {
        report.row(title(tune), Report.count(org.ymxs.Tunes.size(tune.table()), "row", "rows")
                + " at " + made.rate() + " Hz, "
                + Report.count(made.sources().count(), "source", "sources") + ": "
                + Report.count(file.length, "byte", "bytes"));
    }

    /** The title of a tune without the characters below a space (tools.md
     *  4.6), or {@code (untitled)}. In a multi file and in an SNDH file a zero
     *  byte ends a name. */
    static String title(org.ymxs.YMXS.Tune tune) {
        String title = tune.metadata().title().codePoints().filter(one -> one >= ' ')
                .collect(StringBuilder::new, StringBuilder::appendCodePoint,
                        StringBuilder::append).toString().strip();
        return title.isEmpty() ? "(untitled)" : title;
    }

    /** The flags for the packer, which {@link Tool#of} leaves to the tool. */
    static final String[] PACKING = {"-k", "-m", "-copies", "-dtx3", "-dtx4", "-dtx5",
        "-dtx6", "-dtx7", Packing.PAIRS, Packing.EXTRA, "-cap", Packing.DEPTH, Packing.PERIOD,
        Packing.BAR, Packing.SHARE, Packing.SEPARATE};

    /** The flags of {@code ymxs-to-sndh} for the tags, for the choice of the
     *  core (BINARIES.md 2.1), and for the clock. */
    static final String[] TAGS = {"-t", "-c", "-w", Sndh.RASTER, "-lean", "-pcrel", "-abs",
        "-callbacks", "-buffered", "-vbl", "-tc"};

    /** The flag of {@code ymxs-to-prg} for the number of rows after which a
     *  program stops. */
    static final String[] ROWS = {"-r"};

    /** The flags for the clock of a program. {@code -vbl} and {@code -tc}
     *  replace the clock of the file. With {@code -pal} the program plays
     *  from the VBL on a colour display at 50 Hz, and from a timer on others.
     */
    static final String[] CLOCKS = {"-vbl", "-tc", "-pal"};

    /** The clock that {@code -vbl} or {@code -tc} selects. It is an error to
     *  pass both (exit 2). */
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

    /** Whether {@code -pal} is passed. The program then looks at the display
     *  when it starts a subtune (BINARIES.md 4.7). It is an error to pass two
     *  of {@code -vbl}, {@code -tc} and {@code -pal} (exit 2). The message
     *  has the first two in this order. */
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

    /** The flags with a value directly after the name. Any other flag is
     *  compared in full, so {@code -leanx} is not {@code -lean}. */
    private static final Set<String> VALUED = Set.of("-k", "-m", "-copies", "-cap",
            Packing.DEPTH, Packing.PERIOD, Packing.EXTRA, "-t", "-c", "-w", "-r", "-restore",
            "-bank", "-use", "-fill", "-note");

    /** Checks that every argument is a flag of the tool. Another flag or the
     *  name of a file is an error (exit 2). -raster and -restore are other
     *  flags than -rROWS. */
    static void only(Tool tool, List<String> flags, String[]... reads) {
        for (String flag : flags) {
            boolean read = false;
            for (String[] set : reads) {
                for (String one : set) {
                    read |= VALUED.contains(one) ? flag.startsWith(one)
                            && (!one.equals(Packing.DEPTH) || Packing.isDepth(flag))
                            && (!one.equals(ROWS[0]) || Sndh.countsRows(flag))
                            : flag.equals(one);
                }
            }
            if (!read) {
                throw tool.usage("not a flag of the tool: " + flag);
            }
        }
    }

    /** Reads all flags with a number, so that an error in one of them ends
     *  the tool with exit 2 before it reads standard input. */
    static void numbers(Tool tool, List<String> flags) {
        Packing.of(tool, flags);
        try {
            YmToYmxr.Repeat.of(flags);
        } catch (YmToYmxr.WrongCall no) {
            throw tool.usage(String.valueOf(no.getMessage()));
        }
    }

    /** The number of rows in the last {@code -rROWS}, or {@code none} if the
     *  flag is not passed. */
    static long rows(Tool tool, List<String> flags, long none) {
        long rows = none;
        for (String flag : flags) {
            if (Sndh.countsRows(flag)) {
                try {
                    rows = Numbers.wholeLong(flag.substring(2));
                } catch (NumberFormatException no) {
                    throw tool.usage("not a row count: " + flag);
                }
            }
        }
        return rows;
    }

    private static int number(Tool tool, String said, String flag) {
        try {
            return Numbers.whole(said);
        } catch (NumberFormatException no) {
            throw tool.usage("not a number: " + flag);
        }
    }

    private static double decimal(Tool tool, String said, String flag) {
        try {
            return Numbers.decimal(said);
        } catch (NumberFormatException no) {
            throw tool.usage("not a number: " + flag);
        }
    }
}
