package org.ymxr;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.ymxs.YMXS.Multi;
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
 * display at 50 Hz and from a timer on another. Every other flag is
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
                Ymxs.CLOCKS, Prg.FILL);
        Report report = new Report(tool.reports());
        long rows = Ymxs.rows(tool, flags, 0);
        int ring = Prg.fill(tool, flags);
        boolean pal = Ymxs.pal(tool, flags);
        Multi multi = Ymxs.read(tool, files);
        byte[] sndh = YmxsToSndh.sndh(tool, multi, flags, report);
        byte[] program;
        try {
            program = Prg.filled(Prg.of(null, sndh, rows, Ymxs.asked(tool, flags), pal,
                    flags.contains(Ymxs.Packing.BAR)), sndh, ring);
        } catch (IllegalArgumentException wrong) {
            throw tool.wrong(Tool.WRONG, String.valueOf(wrong.getMessage()));
        }
        report.row("the program", Report.count(program.length, "byte", "bytes") + ", "
                + (rows == 0 ? "until a key stops it" : Report.count(rows, "row", "rows")));
        Ticked.print("ymxs-to-prg", Ticked.warnings(sndh, program));
        Out.write(tool, program);
        for (String note : report.unsaid()) {
            System.err.println("  " + note);
        }
    }
}
