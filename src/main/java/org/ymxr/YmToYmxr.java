package org.ymxr;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.OptionalInt;
import org.dtx.Dtx;
import org.dtx.Dtx4;
import org.ymxs.tool.Tool;
import org.ymxs.ym.Dump;
import org.ymxs.ym.Read;

/**
 * A YM3!, YM3b, YM5! or YM6! dump into a tune file.
 *
 * <pre>
 * ym-to-ymxr in.ym out.ymxr [-kK] [-mN] [-rRR|-r] [-copies[S]]
 * [-dtx3|-dtx4|-dtx5|-dtx6] [-capT] [-silent]
 * </pre>
 *
 * {@code -k} is the unit the table packs at, 2 by default; {@code -m} the
 * ring in bytes, which the writer chooses by default; {@code -copies} packs
 * each live column with copies and without and keeps the smaller, and
 * {@code -copiesS} searches the copies S seconds; {@code -dtx4} packs
 * the table as DTX4, every live column a MAAT stream, under a cap of T
 * tokens a refill where {@code -capT} names T, and ignores
 * {@code -copies}; {@code -dtx5} packs it as DTX5 as {@code -dtx4} packs
 * DTX4, with at most six calls open at once; {@code -dtx6} packs it as
 * DTX6, those calls in MAAT's jump form through a ring of 256 bytes, and
 * ignores {@code -capT} as well; {@code -dtx3}, the default, packs it as
 * DTX3. {@code -rRR} repeats the tune to row RR and {@code -r} plays it
 * once. By default the tune repeats to the dump's loop frame, or to row 0
 * where that is past the last row. The import and the repeat rules are
 * those of YMXS's {@code ym-to-ymxs} (YMXS, doc/tools.md 9.2), so this
 * writes the file {@code ym-to-ymxs} and {@code ymxs-to-ymxr} write in
 * turn. The tool reports what it read, the flags it took, the sources it
 * found and what each column packed to; {@code -silent} leaves the notes.
 */
public final class YmToYmxr {

    /** The unit a table packs at unless {@code -k} names another. */
    static final int UNIT = 2;

    /** The flag that turns a tool's report off. Every tool reads it, and
     *  the tools that accept the converter's flags pass it through. */
    static final String SILENT = "-silent";

    /** Attribute bit 0 of a dump: the frames are a vector a register, and
     *  a record a frame where the bit is clear. */
    private static final int VECTORS = 1;

    private YmToYmxr() {
    }

    /** A conversion: the tune file written, its sources, and what the tool
     *  prints of it. {@code frames} is the frame of the dump each row of
     *  the table answers to, once the table is padded to its unit (SPEC.md
     *  6, rule 6): -1 for a row that sets no column, and the rows of a loop
     *  written again answer to its frames again. */
    record Converted(Tune.Written written, Sources sources, String said, int[] frames) {
    }

    /** A call with a wrong repeat option, an exit of 2 (YMXS, doc/tools.md
     *  9.2). */
    static final class WrongCall extends IllegalArgumentException {
        WrongCall(String message) {
            super(message);
        }
    }

    /** The repeat option of a call: {@code -rRR}, {@code -r}, which has no
     *  row, or neither. */
    record Repeat(boolean given, OptionalInt row) {

        /** The option among the flags. A call has one at most. */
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
                int row = Integer.parseInt(flag.substring(2));
                if (row >= 0) {
                    return OptionalInt.of(row);
                }
            } catch (NumberFormatException no) {
                // the same line as a row below 0
            }
            throw new WrongCall(flag + " is not a row number");
        }
    }

    /** The dump converted with the tool's flags, {@code -kK}, {@code -mN},
     *  {@code -rRR} or {@code -r}, {@code -copies[S]}, {@code -dtx3},
     *  {@code -dtx4}, {@code -dtx5} or {@code -dtx6}, {@code -capT}, as
     *  the tool does it. */
    static Converted convert(byte[] dump, List<String> flags, Report report) {
        return convert(Dump.read(dump), flags, report);
    }

    static Converted convert(Dump.Song song, List<String> flags, Report report) {
        int unit = UNIT;
        int multiple = 1;
        int ring = Tune.CHOOSE;
        boolean copies = false;
        double seconds = 0;
        // the variant of the table: DTX3, the default, DTX4 or DTX5 under a
        // cap of T tokens a refill, 0 for no cap, or DTX6
        Tune.Variant variant = Ymxs.Packing.variant(flags);
        for (String flag : flags) {
            if (flag.startsWith("-dtx") || flag.startsWith("-cap")) {
                continue;
            } else if (flag.startsWith("-k")) {
                unit = Integer.parseInt(flag.substring(2));
            } else if (flag.startsWith("-m")) {
                ring = Integer.parseInt(flag.substring(2));
            } else if (flag.startsWith(Ymxs.Packing.PERIOD)) {
                multiple = Integer.parseInt(flag.substring(Ymxs.Packing.PERIOD.length()));
                int asked = multiple;
                if (java.util.Arrays.stream(Tune.MULTIPLES).noneMatch(one -> one == asked)) {
                    throw new IllegalArgumentException("the period multiple is 1, 2 or 4, not "
                            + multiple);
                }
            } else if (flag.startsWith("-copies")) {
                // the packer's, spelled as DTX's dtx-write spells it: a
                // live column is packed with copies from its literal stream
                // and without, the smaller kept, and -copiesS searches S
                // seconds for a better parse with them
                copies = true;
                seconds = flag.length() > 7 ? Double.parseDouble(flag.substring(7)) : 0;
            } else if (!flag.equals(SILENT) && !Sndh.countsRows(flag)) {
                throw new IllegalArgumentException("not a flag of the tool: " + flag);
            }
        }
        Repeat option = Repeat.of(flags);
        OptionalInt repeat = option.given() ? option.row() : OptionalInt.of(Read.row(song));
        Read.Reading reading;
        try {
            // the tune ym-to-ymxs writes, which has the name of that tool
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

    /** The repeat row of a report: the row, and the option or the frame of
     *  the dump it is from. */
    private static String repeated(Dump.Song song, Repeat option) {
        if (option.given()) {
            return option.row().isPresent() ? option.row().getAsInt() + ", asked for"
                    : "none, the tune plays once";
        }
        return Read.row(song) + (Read.row(song) == song.loopFrame() ? ", the dump's loop frame"
                : ", the first row");
    }

    /** The dump as it was read. */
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

    /** The flags the tool read and what each came to. */
    private static void flagsRead(Report report, List<String> flags, int unit, int multiple,
                                  int ring, String repeat, boolean copies, double seconds,
                                  Tune.Variant variant) {
        report.say("the flags: " + (flags.isEmpty() ? "none, so the defaults below"
                : String.join(" ", flags)));
        report.row("-k, the unit", unit + (unit == UNIT ? ", the default" : ", asked for"));
        report.row("-period, the multiple", multiple + (flags.stream().anyMatch(
                f -> f.startsWith(Ymxs.Packing.PERIOD)) ? ", asked for" : ", the default"));
        report.row("-m, the ring", ring == Tune.CHOOSE
                ? variant.dtx() == Dtx.DTX6 ? "256 bytes, the ring of DTX6"
                : "the one the writer chooses, the default"
                : Report.count(ring, "byte", "bytes") + ", asked for");
        report.row("-r, the repeat row", repeat);
        if (variant.maat()) {
            int cap = variant.cap();
            report.row("-dtx" + variant.dtx() + ", the variant", "DTX" + variant.dtx()
                    + ", asked for" + (!variant.capped() ? "" : cap == 0 ? ", without a cap"
                    : ", under a cap of " + cap + " tokens a refill")
                    + (variant.nested()
                    ? ", at most " + Dtx4.DEPTH + " calls open at once" : ""));
            capIgnored(report, flags, variant);
            report.row("-copies", (copies ? "ignored" : "no") + ": DTX" + variant.dtx()
                    + " packs a live column with MAAT");
            return;
        }
        capIgnored(report, flags, variant);
        report.row("-copies", !copies ? "no, the default: a live column packs without copies"
                : (seconds == 0 ? "yes, the opening passes alone"
                : "yes, " + seconds + " seconds of search, which packs another parse a run")
                + ", where copies pack a live column smaller");
    }

    /** The row of a {@code -capT} the variant ignores. */
    private static void capIgnored(Report report, List<String> flags, Tune.Variant variant) {
        if (!variant.capped() && flags.stream().anyMatch(f -> f.startsWith("-cap"))) {
            report.row("-cap", "ignored: the cap is DTX4's and DTX5's, and the table is DTX"
                    + variant.dtx());
        }
    }

    /** The sources and the effects the dump's frames came to. */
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

    /** What a source of a kind is called. */
    private static String kindName(int kind) {
        return switch (kind) {
            case Effects.SID -> "square waves";
            case Effects.DRUM -> "digidrums";
            case Effects.SINUS -> "sinus SIDs";
            case Effects.BUZZER -> "buzzers";
            default -> "kind " + kind;
        };
    }

    public static void main(String[] args) {
        Help.of("ym-to-ymxr", args);
        List<String> flags = new ArrayList<>(Arrays.asList(args));
        Tool tool = Tool.of("ym-to-ymxr", flags, "-k", "-m", "-copies", "-r", "-dtx3", "-dtx4",
                "-dtx5", "-dtx6", "-cap", Ymxs.Packing.PERIOD);
        Ymxs.only(tool, flags, Ymxs.PACKING, Ymxs.ROWS);
        // The call is read before the input is, so a flag that is not a
        // number is an exit of 2 and standard input is left unread.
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
        // A note is a warning and is written whether the report is on or off.
        // Where the report is on, a note it said where it happened is not
        // said twice, and the counted ones are reached only here.
        for (String note : report.unsaid()) {
            System.err.println("  " + note);
        }
        Out.write(tool, converted.written().file());
    }

}
