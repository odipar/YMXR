package org.ymxr;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.ymxs.YMXS.Metadata;
import org.ymxs.YMXS.Multi;
import org.ymxs.YMXS.Tune;
import org.ymxs.tool.Tool;

/**
 * {@code ymxs-to-prg}: reads YMXS structures as JSON, from the files in the call
 * or from standard input, and writes a program for TOS on standard output.
 *
 * <p>The program is the SNDH file of {@code ymxs-to-sndh} with a stub before
 * it (doc/BINARIES.md 4). It plays the tune from the VBL or a timer in
 * supervisor mode. In a set, LEFT, RIGHT or a number selects a subtune, and
 * SPACE or ESC ends the program and restores the machine.
 *
 * <p>{@code -rROWS} stops the program after this number of rows. With 0 it
 * plays until a key stops it. With {@code -pal} it plays from the VBL on a
 * colour display at 50 Hz, and from a timer on others. Each {@code -noteTEXT}
 * is the note of a tune, in order. The program prints it below the composer,
 * the writer and the length ({@link Details}). The other flags are those of
 * {@code ymxs-to-sndh}.
 */
public final class YmxsToPrg {

    private YmxsToPrg() {
    }

    public static void main(String[] args) {
        Help.of("ymxs-to-prg", args);
        List<String> flags = new ArrayList<>(Arrays.asList(args));
        Tool tool = Tool.of("ymxs-to-prg", flags, Sndh.read(new String[] {Tool.UNHEARD},
                Sndh.read(Ymxs.PACKING, Prg.FILL)));
        List<String> files = Ymxs.files(flags);
        Ymxs.only(tool, flags, Ymxs.PACKING, Ymxs.TAGS, Ymxs.ROWS, Sndh.LINKS, Sndh.FILLS,
                Ymxs.CLOCKS, Prg.FILL, Details.NOTES);
        Report report = new Report(tool.reports());
        long rows = Ymxs.rows(tool, flags, 0);
        int ring = Prg.fill(tool, flags);
        boolean pal = Ymxs.pal(tool, flags);
        Multi multi = Ymxs.read(tool, files);
        List<String> notes = notes(multi, Details.notes(flags));
        byte[] sndh = YmxsToSndh.sndh(tool, multi, flags, report, true);
        byte[] program;
        try {
            program = Prg.filled(Prg.of(null, sndh, rows, Ymxs.asked(tool, flags), pal,
                    flags.contains(Ymxs.Packing.BAR)), sndh, ring);
            program = Details.under(program, sndh, credits(multi, flags), notes);
        } catch (IllegalArgumentException wrong) {
            throw tool.wrong(Tool.WRONG, String.valueOf(wrong.getMessage()));
        }
        report.row("the details", Details.made(program, notes));
        report.row("the program", Report.count(program.length, "byte", "bytes") + ", "
                + (rows == 0 ? "until a key stops it" : Report.count(rows, "row", "rows")));
        Ticked.print("ymxs-to-prg", Ticked.warnings(sndh, program));
        Out.write(tool, program);
        for (String note : report.unsaid()) {
            System.err.println("  " + note);
        }
    }

    /** The note of each tune: the {@code -note} at its place, which can be
     *  empty, or else the comments of the tune. {@link Details#under} reports
     *  an error if there are more notes than tunes. */
    private static List<String> notes(Multi multi, List<String> flags) {
        List<String> notes = new ArrayList<>(flags);
        for (int i = notes.size(); i < multi.tunes().size(); i++) {
            notes.add(multi.tunes().get(i).metadata().comments());
        }
        return notes;
    }

    /** The author, the composer and the writer of each tune. {@code -c} and
     *  {@code -w} replace the composer and the writer, unless they are
     *  blank. */
    private static List<Details.Credits> credits(Multi multi, List<String> flags) {
        String composer = "";
        String writer = "";
        for (String flag : flags) {
            if (flag.startsWith("-w")) {
                writer = flag.substring(2).strip();
            } else if (flag.startsWith("-c") && !flag.startsWith("-copies")
                    && !flag.startsWith("-cap") && !flag.equals("-callbacks")
                    && !flag.equals("-carried")) {
                composer = flag.substring(2).strip();
            }
        }
        List<Details.Credits> credits = new ArrayList<>();
        for (Tune tune : multi.tunes()) {
            Metadata metadata = tune.metadata();
            credits.add(new Details.Credits(metadata.author(),
                    composer.isEmpty() ? metadata.composer() : composer,
                    writer.isEmpty() ? metadata.writer() : writer));
        }
        return credits;
    }
}
