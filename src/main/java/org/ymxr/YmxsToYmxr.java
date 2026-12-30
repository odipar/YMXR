package org.ymxr;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.ymxs.YMXS.Multi;
import org.ymxs.tool.Tool;

/**
 * {@code ymxs-to-ymxr}: reads YMXS structures as JSON, from the files in the call
 * or from standard input, and writes a tune file (SPEC.md 3.3) on standard output.
 *
 * <p>Every conversion here uses this step (doc/ymxs.md). A tune file has only
 * one tune, so several tunes become a multi file (doc/BINARIES.md 0).
 * {@code ymxr-sndh} reads that as a set of subtunes, each with the title of
 * its tune as its name.
 */
public final class YmxsToYmxr {

    private YmxsToYmxr() {
    }

    public static void main(String[] args) {
        Help.of("ymxs-to-ymxr", args);
        List<String> flags = new ArrayList<>(Arrays.asList(args));
        Tool tool = Tool.of("ymxs-to-ymxr", flags,
                Sndh.read(new String[] {Tool.UNHEARD}, Ymxs.PACKING));
        List<String> files = Ymxs.files(flags);
        Ymxs.only(tool, flags, Ymxs.PACKING);
        Report report = new Report(tool.reports());
        Multi multi = Ymxs.read(tool, files);
        Ymxs.Packing.checkPairs(tool, flags, multi.tunes().size());
        List<byte[]> tunes = Ymxs.tuneFiles("ymxs-to-ymxr", tool, multi,
                Ymxs.Packing.of(tool, flags), report);
        byte[] file;
        if (tunes.size() == 1) {
            file = tunes.get(0);
        } else {
            List<String> names = new ArrayList<>();
            for (org.ymxs.YMXS.Tune tune : multi.tunes()) {
                names.add(Ymxs.title(tune));
            }
            try {
                file = org.ymxr.Multi.of(tunes, names);
            } catch (IllegalArgumentException wrong) {
                throw tool.wrong(Tool.WRONG, String.valueOf(wrong.getMessage()));
            }
            tool.report(Report.count(tunes.size(), "tune", "tunes") + " in a multi file, "
                    + Report.count(file.length, "byte", "bytes"));
        }
        for (String note : report.unsaid()) {
            System.err.println("  " + note);
        }
        Out.write(tool, file);
    }
}
