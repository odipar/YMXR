package org.ymxr;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.ymxs.tool.Tool;

/**
 * {@code ymxr-bind}: a tune file on standard input, its bound tune
 * ({@link Bound}) on standard output, which is the layout the player
 * reads. A tune file this does not bind, one of another version for one,
 * is a line on standard error and an exit of 1. {@code -lazy} and
 * {@code -restoreG} fill in the claims of the implicit timers, as the
 * SNDH writers do (doc/claims.md 4.3).
 */
final class Bind {

    private Bind() {
    }

    public static void main(String[] args) {
        Help.of("ymxr-bind", args);
        List<String> flags = new ArrayList<>(Arrays.asList(args));
        // -silent, -help and the two fills are its flags: any other
        // argument is a wrong call
        Tool tool = Tool.of("ymxr-bind", flags, Sndh.FILLS);
        Ymxs.only(tool, flags, Sndh.FILLS);
        Claims.Fill fill = Sndh.fill(tool, flags);
        Report report = new Report(tool.reports());
        byte[] tune = tool.bytes();
        if (Multi.is(tune)) {
            throw tool.wrong(Tool.WRONG, "this is a multi file of several tunes, and a bound"
                    + " tune is one tune: ymxr-sndh reads a multi file");
        }
        byte[] bound;
        try {
            read(report, tune);
            bound = Bound.of(tune, fill);
        } catch (IllegalArgumentException wrong) {
            throw tool.wrong(Tool.WRONG, String.valueOf(wrong.getMessage()));
        }
        bound(report, tune, bound);
        tool.report(Report.count(bound.length, "byte", "bytes"));
        Out.write(tool, bound);
    }

    /** The tune file as it was read. */
    private static void read(Report report, byte[] tune) {
        if (!report.says()) {
            return;
        }
        TuneFile file = TuneFile.read(tune);
        report.say("the tune file: " + Report.count(tune.length, "byte", "bytes"));
        report.row("the table", Report.count(file.table().rows(), "row", "rows") + " of "
                + Report.count(file.table().columns(), "column", "columns")
                + ", repeating at row " + file.table().repeat());
        report.row("the frame rate", file.frameRate() + " Hz");
        report.row("the sources", String.valueOf(file.sources().size()));
    }

    /** What the binding came to, and what the player needs of a host. */
    private static void bound(Report report, byte[] tune, byte[] bound) {
        if (!report.says()) {
            return;
        }
        int state = Tune.getLong(bound, Bound.STATE_AT);
        int image = Tune.getLong(bound, Bound.IMAGE_AT);
        // Sources occupy the bytes between their first table and the
        // image. The image ends at the transformation block when
        // present, or at the file's end (BINARIES.md 1.3).
        TuneFile file = TuneFile.read(tune);
        int sources = file.sources().size();
        int block = file.version() >= Tune.VERSION
                ? Tune.getLong(bound, Bound.TRANSFORMATIONS_AT) : 0;
        int ends = block > 0 ? block : bound.length;
        report.say("bound: DTX's reader for the table in place of the table");
        report.row("the reader's image", "at " + image + ", "
                + Report.count(ends - image, "byte", "bytes"));
        if (sources > 0) {
            int first = Tune.getLong(bound, Bound.indexAt(Tune.getWord(bound, 4)))
                    & ~Tune.COUNTED;
            report.row("the source tables", sources + " of "
                    + Report.count(image - first, "byte", "bytes"));
        }
        if (block > 0) {
            report.row("the transformations", "at " + block + ", "
                    + file.transformations().size() + " of "
                    + Report.count(bound.length - block, "byte", "bytes"));
        }
        if ((bound[Bound.SYNC_AT] & Bound.CLAIM_MARK) != 0) {
            int at = Bound.indexAt(Tune.getWord(bound, 4)) + 4 * sources;
            int init = bound[at + 2];
            report.row("the claim list", "at " + at + ", "
                    + Report.count(Tune.getWord(bound, at), "entry", "entries")
                    + (init == 0 ? "" : ", the claims at init of " + effects(init)));
        }
        report.row("the state block", Report.count(state, "byte", "bytes")
                + ", which the host finds the workspace for");
        report.row("in all", Report.count(bound.length, "byte", "bytes") + ", "
                + (bound.length - tune.length) + " over the tune file");
    }

    /** The effects of a byte, bit i for effect i, as a list in words. */
    private static String effects(int bits) {
        List<String> named = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            if ((bits & 1 << i) != 0) {
                named.add(String.valueOf(i));
            }
        }
        return (named.size() == 1 ? "effect " : "effects ") + String.join(", ", named);
    }
}
