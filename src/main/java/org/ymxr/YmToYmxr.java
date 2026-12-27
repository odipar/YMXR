package org.ymxr;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.OptionalInt;
import org.dtx.Dtx;
import org.ymxs.tool.Tool;
import org.ymxs.ym.Dump;
import org.ymxs.ym.Read;

/**
 * {@code ym-to-ymxr}: converts a YM3!, YM3b, YM5! or YM6! dump to a tune
 * file. The frames of the dump become a YMXS tune first, and the schema
 * converts that to columns (doc/ymxs.md). The result is therefore the same as
 * that of {@code ym-to-ymxs | ymxs-to-ymxr -separate}, except for a timer
 * above 125,000 ticks a second (doc/tools.md 5.1).
 *
 * <p>The flags are those of {@code go/help/ym-to-ymxr.txt}. The report has
 * what was read, the flags, the sources that were found, and the packed size
 * of each column.
 */
public final class YmToYmxr {

    /** The default unit of a table. DTX7 has another one
     *  ({@link Tune.Variant#unit}). */
    static final int UNIT = 2;

    /** The flag that turns the report of a tool off. Every tool has it. */
    static final String SILENT = "-silent";

    /** Attribute bit 0 of a dump: the frames are stored as a vector for each
     *  register. If it is clear, they are stored as a record for each frame.
     */
    private static final int VECTORS = 1;

    private YmToYmxr() {
    }

    /** The result of a conversion: the tune file, its sources, and the text
     *  that the tool prints. {@code frames} has the frame of the dump for
     *  each row of the table (SPEC.md 6, rule 6). It is -1 for a row that
     *  does not set a column. When rows of a loop are repeated in the table,
     *  their frames are repeated here too. */
    record Converted(Tune.Written written, Sources sources, String said, int[] frames) {
    }

    /** An error in the flags for the repeat row, for which the exit code is 2
     *  (YMXS, doc/tools.md 9.2). */
    static final class WrongCall extends IllegalArgumentException {
        WrongCall(String message) {
            super(message);
        }
    }

    /** The choice of the call: {@code -rRR} with row RR, or {@code -r} for a
     *  tune that plays once, or neither. */
    record Repeat(boolean given, OptionalInt row) {

        /** Reads this choice from the flags. A call can have only one of
         *  them. */
        static Repeat of(List<String> flags) {
            OptionalInt row = OptionalInt.empty();
            String chosen = "";
            for (String flag : flags) {
                if (!Sndh.countsRows(flag)) {
                    continue;
                }
                if (!flag.equals("-r")) {
                    row = row(flag);
                }
                if (!chosen.isEmpty()) {
                    throw new WrongCall(chosen + " and " + flag
                            + " are two repeat options, and one is the most");
                }
                chosen = flag;
            }
            return new Repeat(!chosen.isEmpty(), row);
        }

        private static OptionalInt row(String flag) {
            try {
                int row = Numbers.whole(flag.substring(2));
                if (row >= 0) {
                    return OptionalInt.of(row);
                }
            } catch (NumberFormatException no) {
                // the same message as for a row below 0
            }
            throw new WrongCall(flag + " is not a row number");
        }
    }

    /** Converts a dump with the flags of the tool. The rules for the import
     *  and for the repeat row are those of {@code ym-to-ymxs} (YMXS,
     *  doc/tools.md 9.2). */
    static Converted convert(byte[] dump, List<String> flags, Report report) {
        return convert(Dump.read(dump), flags, report);
    }

    static Converted convert(Dump.Song song, List<String> flags, Report report) {
        int multiple = 1;
        int ring = Tune.CHOOSE;
        boolean copies = false;
        double seconds = 0;
        // the variant of the table, with the cap for DTX4 and DTX5 and the
        // depth for DTX5 to DTX7
        Tune.Variant variant = Ymxs.Packing.variant(flags);
        int unit = variant.unit();
        for (String flag : flags) {
            if (flag.startsWith("-dtx") || flag.startsWith("-cap")
                    || Ymxs.Packing.isDepth(flag) || flag.equals(Ymxs.Packing.PAIRS)
                    || flag.startsWith(Ymxs.Packing.EXTRA)) {
                continue;
            } else if (flag.startsWith("-k")) {
                unit = Numbers.whole(flag.substring(2));
                // the padding adds rows up to a multiple of the unit, so the
                // unit is checked before it
                variant.checkUnit(unit);
            } else if (flag.startsWith("-m")) {
                ring = Numbers.whole(flag.substring(2));
            } else if (flag.startsWith(Ymxs.Packing.PERIOD)) {
                multiple = Numbers.whole(flag.substring(Ymxs.Packing.PERIOD.length()));
                int asked = multiple;
                if (java.util.Arrays.stream(Tune.MULTIPLES).noneMatch(one -> one == asked)) {
                    throw new IllegalArgumentException("the period multiple is 1, 2 or 4, not "
                            + multiple);
                }
            } else if (flag.startsWith("-copies")) {
                // -copies packs a live column with and without copies, and
                // uses the smaller result; -copiesS searches S seconds for
                // better copies (as in dtx-write)
                copies = true;
                seconds = flag.length() > 7 ? Numbers.decimal(flag.substring(7)) : 0;
            } else if (!flag.equals(SILENT) && !Sndh.countsRows(flag)) {
                throw new IllegalArgumentException("not a flag of the tool: " + flag);
            }
        }
        Repeat option = Repeat.of(flags);
        OptionalInt repeat = option.given() ? option.row() : OptionalInt.of(Read.row(song));
        Read.Reading reading;
        try {
            // the tune has the name of the tool ym-to-ymxs in it, as if that
            // tool had written it
            reading = Read.of(song, "ym-to-ymxs", repeat);
        } catch (IllegalArgumentException outside) {
            throw new WrongCall(String.valueOf(outside.getMessage()));
        }
        report.sinus = reading.said().unsupported();
        report.missingDrums = reading.said().missing();
        report.preempted = reading.said().preempted();
        report.cutAtRepeat = reading.said().cutAtRepeat();
        read(report, song);
        if (!option.given() && Read.row(song) != song.loopFrame()) {
            report.note("the dump's loop frame " + song.loopFrame()
                    + " is past its last frame: the tune repeats to row 0");
        }
        flagsRead(report, flags, unit, multiple, ring, repeated(song, option), copies, seconds,
                variant);
        if (!variant.periods()) {
            multiple = 1;
        }
        Padding.Padded padded = Padding.toUnit(reading.tune(), unit, report);
        Schema.Made made = Schema.of(padded);
        Columns columns = made.columns();
        Sources sources = made.sources();
        found(report, sources, columns);
        Tune.Written written = Tune.write(columns, sources, song.playerHz(), unit,
                multiple, ring, Tune.packers(variant, copies, seconds), report, song.name());
        String said = Report.count(song.frames(), "frame", "frames") + " at "
                + song.playerHz() + " Hz, " + Report.count(sources.count(), "source", "sources")
                + ", effects " + Integer.toBinaryString(columns.effects) + ", repeats at "
                + (repeat.isPresent() ? "row " + written.repeat() : "no row") + ": "
                + Report.count(written.file().length, "byte", "bytes");
        return new Converted(written, sources, said, padded.frames());
    }

    /** The repeat row for the report, and where it comes from: the flag, the
     *  loop frame of the dump, or the default. */
    private static String repeated(Dump.Song song, Repeat option) {
        if (option.given()) {
            return option.row().isPresent() ? option.row().getAsInt() + ", asked for"
                    : "none, the tune plays once";
        }
        return Read.row(song) + (Read.row(song) == song.loopFrame() ? ", the dump's loop frame"
                : ", the first row");
    }

    /** Reports what the dump is. */
    private static void read(Report report, Dump.Song song) {
        String title = song.name().isBlank() ? "(untitled)" : song.name().strip();
        report.say(song.format() + ": " + title
                + (song.author().isBlank() ? "" : " by " + song.author().strip()));
        int seconds = song.frames() / Math.max(1, song.playerHz());
        report.row("frames", String.format(Locale.ROOT, "%d at %d Hz (%d:%02d)%s",
                song.frames(),
                song.playerHz(), seconds / 60, seconds % 60,
                (song.attributes() & VECTORS) != 0 ? ", interleaved" : ", a record a frame"));
        report.row("the loop frame", song.loopFrame() + " of the dump's header");
        if (song.drums().length > 0) {
            int bytes = 0;
            for (byte[] drum : song.drums()) {
                bytes += drum.length;
            }
            report.row("digidrums", song.drums().length + " of "
                    + Report.count(bytes, "byte", "bytes") + " in all");
        }
    }

    /** Reports the flags and the settings that follow from them. */
    private static void flagsRead(Report report, List<String> flags, int unit, int multiple,
                                  int ring, String repeat, boolean copies, double seconds,
                                  Tune.Variant variant) {
        report.say("the flags: " + (flags.isEmpty() ? "none, so the defaults below"
                : String.join(" ", flags)));
        report.row("-k, the unit", unit + (unit == variant.unit() ? ", the default"
                : ", asked for"));
        boolean asked = flags.stream().anyMatch(f -> f.startsWith(Ymxs.Packing.PERIOD));
        if (variant.periods()) {
            report.row("-period, the multiple", multiple + (asked ? ", asked for"
                    : ", the default"));
        } else if (asked) {
            report.row("-period", "ignored: a DTX" + variant.dtx()
                    + " table does not have a period multiple");
        }
        report.row("-m, the ring", ring == Tune.CHOOSE
                ? variant.dtx() == Dtx.DTX6 ? "256 bytes, the ring of DTX6"
                : "the one the writer chooses, the default"
                : Report.count(ring, "byte", "bytes") + ", asked for");
        report.row("-r, the repeat row", repeat);
        int cap = variant.cap();
        report.row("-dtx" + variant.dtx() + ", the variant", "DTX" + variant.dtx()
                + (flags.stream().anyMatch(f -> f.startsWith("-dtx")) ? ", asked for"
                : ", the default")
                + (!variant.capped() ? "" : cap == 0 ? ", without a cap"
                : ", under a cap of " + cap + " tokens a refill")
                + (variant.nested() ? ", at most " + Report.count(variant.depth(),
                "call", "calls") + " open at once" : ""));
        if (variant.maat()) {
            capIgnored(report, flags, variant);
            depthIgnored(report, flags, variant);
            pairsRead(report, flags, variant);
            extraRead(report, flags, variant);
            report.row("-copies", (copies ? "ignored" : "no") + ": DTX" + variant.dtx()
                    + " packs a live column with MAAT");
            return;
        }
        capIgnored(report, flags, variant);
        depthIgnored(report, flags, variant);
        pairsRead(report, flags, variant);
        extraRead(report, flags, variant);
        report.row("-copies", !copies ? "no, the default: a live column packs without copies"
                : (seconds == 0 ? "yes, the opening passes alone"
                : "yes, " + plain(seconds)
                + " seconds of search, which packs another parse a run")
                + ", where copies pack a live column smaller");
    }

    /** A number of seconds without an exponent, and a whole one without a
     *  decimal point, as in the Go tree. */
    private static String plain(double seconds) {
        return new BigDecimal(Double.toString(seconds)).stripTrailingZeros().toPlainString();
    }

    /** Reports a {@code -capT} that the variant ignores. */
    private static void capIgnored(Report report, List<String> flags, Tune.Variant variant) {
        if (!variant.capped() && flags.stream().anyMatch(f -> f.startsWith("-cap"))) {
            report.row("-cap", "ignored: the cap is DTX4's and DTX5's, and the table is DTX"
                    + variant.dtx());
        }
    }

    /** Reports a {@code -dD} that the variant ignores. */
    private static void depthIgnored(Report report, List<String> flags, Tune.Variant variant) {
        if (!variant.nested() && flags.stream().anyMatch(Ymxs.Packing::isDepth)) {
            report.row(Ymxs.Packing.DEPTH, "ignored: nested calls are those of DTX5 to DTX7,"
                    + " and the table is DTX" + variant.dtx());
        }
    }

    /** Reports {@code -pairs}, which every variant except DTX7 ignores. */
    private static void pairsRead(Report report, List<String> flags, Tune.Variant variant) {
        if (variant.pairs()) {
            report.row(Ymxs.Packing.PAIRS, "yes: two rings in a page of 256 bytes, if they are"
                    + " 128 bytes or less");
        } else if (flags.contains(Ymxs.Packing.PAIRS)) {
            report.row(Ymxs.Packing.PAIRS, "ignored: two rings in a page are DTX7's, and the"
                    + " table is DTX" + variant.dtx());
        }
    }

    /** Reports {@code -extraN}, which every variant except DTX7 ignores. */
    private static void extraRead(Report report, List<String> flags, Tune.Variant variant) {
        if (flags.stream().noneMatch(f -> f.startsWith(Ymxs.Packing.EXTRA))) {
            return;
        }
        report.row(Ymxs.Packing.EXTRA, variant.dtx() == Dtx.DTX7
                ? "at most " + Report.count(variant.extra(), "thousandth", "thousandths")
                + " more bytes, for a shorter longest play call"
                : "ignored: a shorter longest play call is DTX7's, and the table is DTX"
                + variant.dtx());
    }

    /** Reports the sources and the effects of the dump. */
    private static void found(Report report, Sources sources, Columns columns) {
        if (!report.says()) {
            return;
        }
        int[] rows = new int[Effects.BUZZER + 1];
        int[] kinds = new int[Effects.BUZZER + 1];
        for (Sources.Source source : sources.all()) {
            kinds[source.kind()]++;
            rows[source.kind()] += source.rows();
        }
        report.say("the effects: " + Integer.bitCount(columns.effects & 0x0F) + " of 4 run, "
                + Report.count(sources.count(), "source", "sources") + ", at most " + Sources.MOST);
        for (int kind = 0; kind <= Effects.BUZZER; kind++) {
            if (kinds[kind] > 0) {
                report.row(kindName(kind), kinds[kind] + ", "
                        + Report.count(rows[kind], "row", "rows") + " in all");
            }
        }
    }

    /** The name of a kind of source. */
    private static String kindName(int kind) {
        return switch (kind) {
            case Effects.SID -> "square waves";
            case Effects.DRUM -> "digidrums";
            case Effects.SINUS -> "sinus SIDs";
            case Effects.BUZZER -> "buzzers";
            default -> "kind " + kind;
        };
    }

    /** The flags for a dump. Those for the bar column and for one source at
     *  several volumes are flags of the tools that read a structure. */
    static final String[] FLAGS = {"-k", "-m", "-copies", "-r", "-dtx3", "-dtx4", "-dtx5",
        "-dtx6", "-dtx7", Ymxs.Packing.PAIRS, Ymxs.Packing.EXTRA, "-cap", Ymxs.Packing.DEPTH,
        Ymxs.Packing.PERIOD};

    public static void main(String[] args) {
        Help.of("ym-to-ymxr", args);
        List<String> flags = new ArrayList<>(Arrays.asList(args));
        Tool tool = Tool.of("ym-to-ymxr", flags, FLAGS);
        Ymxs.only(tool, flags, FLAGS);
        // The flags are read before the input, so that an error in a number
        // ends the tool with exit 2 before it reads standard input.
        Ymxs.numbers(tool, flags);
        Report report = new Report(tool.reports());
        Converted converted;
        try {
            converted = convert(tool.bytes(), flags, report);
        } catch (WrongCall no) {
            throw tool.usage(String.valueOf(no.getMessage()));
        } catch (Dump.Unreadable | IllegalArgumentException | IllegalStateException no) {
            throw tool.wrong(Tool.WRONG, String.valueOf(no.getMessage()));
        }
        tool.report(converted.said());
        // Warnings are printed even with -silent. With the report on, those
        // that were already printed are left out here.
        for (String note : report.unsaid()) {
            System.err.println("  " + note);
        }
        Out.write(tool, converted.written().file());
    }

}
