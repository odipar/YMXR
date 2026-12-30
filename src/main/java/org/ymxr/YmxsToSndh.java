package org.ymxr;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.ymxs.YMXS.Multi;
import org.ymxs.tool.Tool;

/**
 * {@code ymxs-to-sndh}: reads YMXS structures as JSON, from the files in the call
 * or from standard input, and writes an SNDH file on standard output.
 *
 * <p>Every tune is a subtune, in the same order, behind one core
 * (doc/BINARIES.md 2). The title, the composer and the converter come from
 * {@code -t}, {@code -c} and {@code -w}, or else from the first tune. With
 * several tunes, the title of each is the name of its subtune.
 *
 * <p>{@code -raster} selects the core with the raster monitor, and
 * {@code -lean} the core whose ticks do not lower the interrupt level and do
 * not write an end of interrupt (doc/performance.md). {@code -perf} adds the
 * bar column to each subtune (SPEC.md 1.13). {@code -lazy} and
 * {@code -restoreG} add claims for the implicit timers (doc/claims.md 4.3).
 * By default the core is linked for the subtunes, and {@code -carried}
 * selects the complete core (doc/LINKER.md). The flags for the packer are
 * those of {@code ymxs-to-ymxr}.
 */
public final class YmxsToSndh {

    private YmxsToSndh() {
    }

    public static void main(String[] args) {
        Help.of("ymxs-to-sndh", args);
        List<String> flags = new ArrayList<>(Arrays.asList(args));
        Tool tool = Tool.of("ymxs-to-sndh", flags,
                Sndh.read(new String[] {Tool.UNHEARD}, Ymxs.PACKING));
        List<String> files = Ymxs.files(flags);
        Ymxs.only(tool, flags, Ymxs.PACKING, Ymxs.TAGS, Sndh.LINKS, Sndh.FILLS);
        Report report = new Report(tool.reports());
        Multi multi = Ymxs.read(tool, files);
        byte[] sndh = sndh(tool, multi, flags, report, false);
        Ticked.print("ymxs-to-sndh", Ticked.warnings(sndh, null));
        Out.write(tool, sndh);
        for (String note : report.unsaid()) {
            System.err.println("  " + note);
        }
    }

    /** The SNDH file for these tunes, according to the flags. If it is for a
     *  {@code program}, the tunes can select the lean ticks
     *  ({@link Sndh#leanBy}). */
    static byte[] sndh(Tool tool, Multi multi, List<String> flags, Report report,
                       boolean program) {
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
                // the clock, which Ymxs.asked has read above
                continue;
            } else if (flag.startsWith("-t")) {
                title = flag.substring(2);
            } else if (flag.equals("-carried")) {
                link = false;
            } else if (flag.equals("-callbacks")) {
                callbacks = true;
            } else if (flag.equals("-buffered") || flag.startsWith("-fill")) {
                // -fill is a flag of ymxs-to-prg, and fills the ring of a
                // buffered core
                buffered = true;
            } else if (flag.startsWith("-c") && !flag.startsWith("-copies")
                    && !flag.startsWith("-cap")) {
                composer = flag.substring(2);
            } else if (flag.startsWith("-w")) {
                writer = flag.substring(2);
            } else if (flag.equals(Sndh.RASTER)) {
                monitor = true;
            } else if (flag.equals("-lean")) {
                lean = true;
            } else if (flag.equals("-pcrel")) {
                ticks = Sndh.Ticks.PCREL;
            } else if (flag.equals("-abs")) {
                ticks = Sndh.Ticks.ABSOLUTE;
            }
        }
        title = Sndh.tagText(title);
        composer = Sndh.tagText(composer);
        writer = Sndh.tagText(writer);
        org.ymxs.YMXS.Tune first = multi.tunes().get(0);
        org.ymxs.YMXS.Metadata metadata = first.metadata();
        if (title == null) {
            title = Ymxs.title(first);
        }
        if (composer == null) {
            // COMM is for the person who made the music: the author of the
            // first tune, or its composer if it does not have an author that
            // a tag can have
            String made = TagText.clean(metadata.author()).isBlank() ? metadata.composer()
                    : metadata.author();
            if (!made.isBlank()) {
                composer = made.strip();
            }
        }
        if (writer == null && !metadata.writer().isBlank()) {
            writer = metadata.writer().strip();
        }
        List<String> names = new ArrayList<>();
        for (org.ymxs.YMXS.Tune tune : multi.tunes()) {
            names.add(Ymxs.title(tune));
        }
        Ymxs.Packing.checkPairs(tool, flags, names.size());
        List<byte[]> tunes = Ymxs.tuneFiles(program ? "ymxs-to-prg" : "ymxs-to-sndh", tool, multi,
                Ymxs.Packing.of(tool, flags).alone(), report);
        lean |= program && !buffered && !Sndh.leanBy(tunes).isEmpty();
        try {
            Sndh.Options options = new Sndh.Options(title, composer,
                    tunes.size() > 1 ? names : null, monitor, lean, ticks, asked, link,
                    writer, fill, callbacks, buffered, program);
            byte[] sndh = Sndh.of(tunes, options);
            Ticked.print(program ? "ymxs-to-prg" : "ymxs-to-sndh", TagText.warnings(options));
            return sndh;
        } catch (IllegalArgumentException wrong) {
            throw tool.wrong(Tool.WRONG, String.valueOf(wrong.getMessage()));
        }
    }
}
