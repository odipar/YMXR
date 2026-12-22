package org.ymxr;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.ymxs.YMXS.Multi;
import org.ymxs.YMXS.Tune;
import org.ymxs.tool.Tool;

/**
 * {@code ymxs-to-prg}: a YMXS structure as JSON on standard input, a TOS
 * program on standard output.
 *
 * <p>The SNDH file {@code ymxs-to-sndh} makes, with the program stub in
 * front of it (doc/BINARIES.md 4): a program that claims the machine under
 * Supexec, plays the tune from the VBL or a timer, switches subtunes on
 * the keys 1 to 9, and releases the machine on SPACE or ESC.
 *
 * <p>{@code -rROWS} stops the run after that many rows, 0 to play on
 * until a key stops it, and {@code -pal} plays from the VBL on a colour
 * display at 50 Hz and from a timer on another. A {@code -noteTEXT} a
 * tune, in order, is its note, which the program prints under its
 * composer, writer and length ({@link Details}). Every other flag is
 * {@code ymxs-to-sndh}'s.
 */
public final class YmxsToPrg {

    private YmxsToPrg() {
    }

    public static void main(String[] args) {
        Help.of("ymxs-to-prg", args);
        List<String> flags = new ArrayList<>(Arrays.asList(args));
        Tool tool = Tool.of("ymxs-to-prg", flags, Sndh.read(Ymxs.PACKING, Prg.FILL));
        List<String> files = Ymxs.files(flags);
        Ymxs.only(tool, flags, Ymxs.PACKING, Ymxs.TAGS, Ymxs.ROWS, Sndh.LINKS, Sndh.FILLS,
                Ymxs.CLOCKS, Prg.FILL, Details.NOTES);
        Report report = new Report(tool.reports());
        long rows = Ymxs.rows(tool, flags, 0);
        int ring = Prg.fill(tool, flags);
        boolean pal = Ymxs.pal(tool, flags);
        Multi multi = Ymxs.read(tool, files);
        List<String> notes = notes(multi, Details.notes(flags));
        byte[] sndh = YmxsToSndh.sndh(tool, multi, flags, report);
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

    /** The note of each tune: its comments, or the {@code -note} at its
     *  place where the flags set one, an empty one included.
     *  {@link Details#under} reports more notes than tunes. */
    private static List<String> notes(Multi multi, List<String> flags) {
        List<String> notes = new ArrayList<>(flags);
        for (int i = notes.size(); i < multi.tunes().size(); i++) {
            notes.add(multi.tunes().get(i).comments());
        }
        return notes;
    }

    /** The author, the composer and the writer of each tune, those
     *  {@code -c} and {@code -w} name over the composer and the writer. */
    private static List<Details.Credits> credits(Multi multi, List<String> flags) {
        String composer = "";
        String writer = "";
        for (String flag : flags) {
            if (flag.startsWith("-w")) {
                writer = flag.substring(2);
            } else if (flag.startsWith("-c") && !flag.startsWith("-copies")
                    && !flag.startsWith("-cap") && !flag.equals("-callbacks")
                    && !flag.equals("-carried")) {
                composer = flag.substring(2);
            }
        }
        List<Details.Credits> credits = new ArrayList<>();
        for (Tune tune : multi.tunes()) {
            credits.add(new Details.Credits(tune.author(),
                    composer.isEmpty() ? tune.composer() : composer,
                    writer.isEmpty() ? tune.writer() : writer));
        }
        return credits;
    }
}
