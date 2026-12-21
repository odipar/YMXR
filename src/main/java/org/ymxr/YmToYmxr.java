package org.ymxr;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.dtx.Dtx;
import org.dtx.Dtx4;
import org.ymxs.tool.Tool;

/**
 * A YM5!/YM6! dump into a tune file.
 *
 * <pre>
 * ym-to-ymxr in.ym out.ymxr [-kK] [-mN] [-rRR] [-copies[S]]
 * [-dtx3|-dtx4|-dtx5|-dtx6] [-capT] [-silent]
 * </pre>
 *
 * {@code -k} is the unit the table packs at, 1 by default; {@code -m} the
 * ring in bytes, which the writer chooses by default; {@code -copies} packs
 * each live column with copies and without and keeps the smaller, and
 * {@code -copiesS} searches the copies S seconds; {@code -dtx4} packs
 * the table as DTX4, every live column a MAAT stream, under a cap of T
 * tokens a refill where {@code -capT} names T, and ignores
 * {@code -copies}; {@code -dtx5} packs it as DTX5 as {@code -dtx4} packs
 * DTX4, with at most six calls open at once; {@code -dtx6} packs it as
 * DTX6, those calls in MAAT's jump form through a ring of 256 bytes, and
 * ignores {@code -capT} as well; {@code -dtx3}, the default, packs it as
 * DTX3; {@code -r} the row the tune repeats to, the dump's loop
 * frame by default, and {@code -r} alone a tune that plays once.
 * The tool reports what it read, the flags it took, the sources it found
 * and what each column packed to; {@code -silent} leaves the summary
 * line and the notes.
 */
public final class YmToYmxr {

    /** The unit a table packs at unless {@code -k} names another. */
    static final int UNIT = 2;

    /** The flag that turns a tool's report off. Every tool reads it, and
     *  the tools that accept the converter's flags pass it through. */
    static final String SILENT = "-silent";

    private YmToYmxr() {
    }

    /** A conversion: the tune file written, the dump's frame the tune
     *  repeats to, or its frame count where it plays once, and what the
     *  tool prints of it. */
    /** {@code frames} is the frame of the dump each row of the table
     *  answers to, once the table is padded to its unit (SPEC.md 6, rule
     *  6): -1 for a row that sets no column, and the rows of a loop
     *  written again answer to its frames again. */
    record Converted(Tune.Written written, int repeat, Sources sources, String said,
                     int[] frames) {
    }

    /** The dump converted with the tool's flags, {@code -kK}, {@code -mN},
     *  {@code -rRR} or {@code -r}, {@code -copies[S]}, {@code -dtx3},
     *  {@code -dtx4}, {@code -dtx5} or {@code -dtx6}, {@code -capT}, as
     *  the tool does it. */
    static Converted convert(byte[] dump, List<String> flags, Report report) {
        return convert(YmDump.read(dump), flags, report);
    }

    static Converted convert(YmDump.Song song, List<String> flags, Report report) {
        int unit = UNIT;
        int multiple = 1;
        int ring = Tune.CHOOSE;
        int repeat = -1;
        boolean once = false;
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
            } else if (flag.equals("-r")) {
                once = true;
            } else if (flag.startsWith("-r")) {
                repeat = Integer.parseInt(flag.substring(2));
            } else if (!flag.equals(SILENT)) {
                throw new IllegalArgumentException("not a flag of the tool: " + flag);
            }
        }
        if (once) {
            repeat = song.frames();
        } else if (repeat > song.frames()) {
            throw new IllegalArgumentException("the repeat row " + repeat + " is past the dump's "
                    + song.frames() + " frames");
        } else if (repeat < 0) {
            repeat = (int) Math.min(song.loopFrame(), song.frames());
            if (song.loopFrame() >= song.frames()) {
                report.note("the dump's loop frame " + song.loopFrame()
                        + " is past its last frame: the tune plays once");
            }
        }
        read(report, song);
        flagsRead(report, flags, unit, multiple, ring, repeat, once, copies, seconds, variant);
        Sources sources = new Sources(song);
        Padding.Padded padded = Padding.toUnit(Ym.read(song, sources, repeat, report), unit,
                report);
        Schema.Made made = Schema.of(padded);
        Columns columns = made.columns();
        found(report, sources, columns);
        Tune.Written written = Tune.write(columns, made.sources(), song.playerHz(), unit,
                multiple, ring, Tune.packers(variant, copies, seconds), report, song.name());
        String said = Report.count(song.frames(), "frame", "frames") + " at "
                + song.playerHz() + " Hz, " + Report.count(sources.count(), "source", "sources")
                + ", effects " + Integer.toBinaryString(columns.effects) + ", repeats at "
                + (repeat < song.frames() ? "row " + written.repeat() : "no row") + ": "
                + Report.count(written.file().length, "byte", "bytes");
        return new Converted(written, repeat, sources, said, padded.frames());
    }

    /** The dump as it was read. */
    private static void read(Report report, YmDump.Song song) {
        String title = song.name().isBlank() ? "(untitled)" : song.name().strip();
        report.say(song.format() + ": " + title
                + (song.author().isBlank() ? "" : " by " + song.author().strip()));
        int seconds = song.frames() / Math.max(1, song.playerHz());
        report.row("frames", String.format(Locale.ROOT, "%d at %d Hz (%d:%02d)%s",
                song.frames(),
                song.playerHz(), seconds / 60, seconds % 60,
                song.interleaved() ? ", interleaved" : ", a record a frame"));
        report.row("the loop frame", song.loopFrame() + " of the dump's header");
        if (song.digidrums() > 0) {
            int bytes = 0;
            for (byte[] drum : song.drums()) {
                bytes += drum.length;
            }
            report.row("digidrums", song.digidrums() + " of "
                    + Report.count(bytes, "byte", "bytes") + " in all");
        }
    }

    /** The flags the tool read and what each came to. */
    private static void flagsRead(Report report, List<String> flags, int unit, int multiple,
                                  int ring, int repeat, boolean once, boolean copies,
                                  double seconds, Tune.Variant variant) {
        report.say("the flags: " + (flags.isEmpty() ? "none, so the defaults below"
                : String.join(" ", flags)));
        report.row("-k, the unit", unit + (unit == UNIT ? ", the default" : ", asked for"));
        report.row("-period, the multiple", multiple + (flags.stream().anyMatch(
                f -> f.startsWith(Ymxs.Packing.PERIOD)) ? ", asked for" : ", the default"));
        report.row("-m, the ring", ring == Tune.CHOOSE
                ? variant.dtx() == Dtx.DTX6 ? "256 bytes, the ring of DTX6"
                : "the one the writer chooses, the default"
                : Report.count(ring, "byte", "bytes") + ", asked for");
        report.row("-r, the repeat row", once ? "none, the tune plays once"
                : repeat + (flags.stream().anyMatch(f -> f.startsWith("-r")) ? ", asked for"
                : ", the dump's loop frame"));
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
        } catch (YmDump.FormatException | IllegalArgumentException | IllegalStateException no) {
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
