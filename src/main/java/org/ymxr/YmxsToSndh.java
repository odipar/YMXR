package org.ymxr;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.ymxs.YMXS.Multi;
import org.ymxs.tool.Tool;

/**
 * {@code ymxs-to-sndh}: a YMXS structure as JSON on standard input, an
 * SNDH file on standard output.
 *
 * <p>Every tune of the multi is a subtune, 1 upward in its order, behind
 * one core (doc/BINARIES.md 2). The title, the composer and the writer
 * are the first tune's unless {@code -t}, {@code -c} and {@code -w} name
 * others, the writer the CONV tag's text, and a tune's title names its
 * subtune where the multi has several.
 *
 * <p>{@code -perf} selects the core with the raster monitor in and
 * {@code -lean} the core whose ticks neither drop the interrupt level nor
 * write an end of interrupt (doc/performance.md). {@code -lazy} claims
 * each implicit timer at the first row that runs its effect, and
 * {@code -restoreG} restores it at each Stop followed by G frames or more
 * before its effect runs again (doc/claims.md 4.3). The core is linked
 * for the subtunes by default, and {@code -carried} writes the full core
 * selected by the switches (doc/LINKER.md). The packer's flags are
 * {@code ymxs-to-ymxr}'s.
 */
public final class YmxsToSndh {

    private YmxsToSndh() {
    }

    public static void main(String[] args) {
        Help.of("ymxs-to-sndh", args);
        List<String> flags = new ArrayList<>(Arrays.asList(args));
        Tool tool = Tool.of("ymxs-to-sndh", flags, Ymxs.PACKING);
        List<String> files = Ymxs.files(flags);
        Ymxs.only(tool, flags, Ymxs.PACKING, Ymxs.TAGS, Sndh.LINKS, Sndh.FILLS);
        Report report = new Report(tool.reports());
        Multi multi = Ymxs.read(tool, files);
        Made made = made(tool, multi, flags, report);
        Ticked.print("ymxs-to-sndh", made.warnings(null));
        Out.write(tool, made.sndh());
        for (String note : report.unsaid()) {
            System.err.println("  " + note);
        }
    }

    /** The SNDH file of a multi, and what the warning of a buffered core
     *  reads: the tune files under it, the claims filled in and whether
     *  the core is linked. */
    record Made(byte[] sndh, List<byte[]> tunes, Claims.Fill fill, boolean link) {

        /** The warnings of the file, or of {@code prg} around it where it
         *  is not null (Ticked). */
        List<String> warnings(byte @Nullable [] prg) {
            return Ticked.warnings(sndh, tunes, fill, link, prg);
        }
    }

    /** The SNDH file of the multi, as the flags ask for it. */
    static Made made(Tool tool, Multi multi, List<String> flags, Report report) {
        @Nullable String title = null;
        @Nullable String composer = null;
        @Nullable String writer = null;
        boolean monitor = false;
        boolean lean = false;
        boolean callbacks = false;
        boolean buffered = false;
        boolean link = true;
        Claims.Fill fill = Sndh.fill(tool, flags);
        Sndh.Asked asked = Ymxs.asked(tool, flags);
        Sndh.Ticks ticks = Sndh.Ticks.CHOSEN;
        for (String flag : flags) {
            if (flag.equals("-vbl") || flag.equals("-tc")) {
                // the clock asked for, read by Ymxs.asked above
                continue;
            } else if (flag.startsWith("-t")) {
                title = flag.substring(2);
            } else if (flag.equals("-carried")) {
                link = false;
            } else if (flag.equals("-callbacks")) {
                callbacks = true;
            } else if (flag.equals("-buffered") || flag.startsWith("-fill")) {
                // -fill, a flag of ymxs-to-prg, fills a ring of a buffered core
                buffered = true;
            } else if (flag.startsWith("-c") && !flag.startsWith("-copies")
                    && !flag.startsWith("-cap")) {
                composer = flag.substring(2);
            } else if (flag.startsWith("-w")) {
                writer = flag.substring(2);
            } else if (flag.equals("-perf")) {
                monitor = true;
            } else if (flag.equals("-lean")) {
                lean = true;
            } else if (flag.equals("-pcrel")) {
                ticks = Sndh.Ticks.PCREL;
            } else if (flag.equals("-abs")) {
                ticks = Sndh.Ticks.ABSOLUTE;
            }
        }
        org.ymxs.YMXS.Tune first = multi.tunes().get(0);
        if (title == null) {
            title = Ymxs.title(first);
        }
        if (composer == null && !first.composer().isBlank()) {
            composer = first.composer().strip();
        }
        if (writer == null && !first.writer().isBlank()) {
            writer = first.writer().strip();
        }
        List<String> names = new ArrayList<>();
        for (org.ymxs.YMXS.Tune tune : multi.tunes()) {
            names.add(Ymxs.title(tune));
        }
        List<byte[]> tunes = Ymxs.tuneFiles(tool, multi, Ymxs.Packing.of(tool, flags), report);
        try {
            return new Made(Sndh.of(tunes, new Sndh.Options(title, composer,
                    tunes.size() > 1 ? names : null, monitor, lean, ticks, asked, link,
                    writer, fill, callbacks, buffered)), tunes, fill, link);
        } catch (IllegalArgumentException wrong) {
            throw tool.wrong(Tool.WRONG, String.valueOf(wrong.getMessage()));
        }
    }
}
