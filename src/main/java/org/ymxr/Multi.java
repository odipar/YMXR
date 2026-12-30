package org.ymxr;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.ymxs.tool.Tool;

/**
 * A multi file has several tune files, each with a name (doc/BINARIES.md 0).
 * It is only for passing a set of tunes between tools, such as to
 * {@code ymxr-sndh}, which makes a subtune of each. A player only reads tune
 * files (SPEC.md 3.3).
 *
 * <p>{@code ymxr-multi tune.ymxr more.ymxr [-nNAME]... [-mN] [-copies[S]]
 * [-dtx3|-dtx4|-dtx5|-dtx6|-dtx7] [-extraN] [-capT] [-dD]} writes one to
 * standard output. Each table is packed again, with a ring that is chosen for
 * the set (tools.md 4.7). {@code ymxs-to-ymxr} also writes one if its input
 * has several tunes.
 */
final class Multi {

    /** The first four bytes of a multi file. */
    static final byte[] MAGIC = {'Y', 'M', 'X', 'M'};

    static final int COUNT_AT = 6;
    static final int INDEX_AT = 8;

    /** The size of an entry: the offset of a tune file and its length. */
    private static final int ENTRY = 8;

    /** The highest number of tunes in a file, which is that of the subtunes
     *  in an SNDH file. */
    static final int MOST = Sndh.MAX_SUBTUNES;

    /** The tune files of a multi file and their names, in the order of the
     *  file. */
    record Read(List<byte[]> tunes, List<String> names) {
    }

    private Multi() {
    }

    /** Whether a file begins as a multi file. */
    static boolean is(byte[] file) {
        return file.length >= INDEX_AT && Arrays.equals(Arrays.copyOf(file, 4), MAGIC);
    }

    /** A multi file with these tune files and their names.
     *
     *  @throws IllegalArgumentException if the lists are not of the same
     *      length, if there are no tunes or more than {@link #MOST}, or if
     *      one is not a tune file that can be read */
    static byte[] of(List<byte[]> tunes, List<String> names) {
        if (tunes.size() != names.size()) {
            throw new IllegalArgumentException(names.size() + " names for " + tunes.size()
                    + " tunes");
        }
        if (tunes.isEmpty()) {
            throw new IllegalArgumentException("no tunes: a multi file has one at least");
        }
        if (tunes.size() > MOST) {
            throw new IllegalArgumentException(tunes.size() + " tunes, and a multi file has "
                    + MOST + " at most");
        }
        List<byte[]> said = new ArrayList<>();
        int text = 0;
        for (int i = 0; i < tunes.size(); i++) {
            TuneFile.read(tunes.get(i));
            byte[] name = names.get(i).getBytes(StandardCharsets.UTF_8);
            said.add(name);
            text += name.length + 1;
        }
        int at = Tune.align(INDEX_AT + ENTRY * tunes.size() + text);
        int bytes = at;
        for (byte[] tune : tunes) {
            bytes = Tune.align(bytes + tune.length);
        }
        byte[] file = new byte[bytes];
        System.arraycopy(MAGIC, 0, file, 0, 4);
        // the version of the set: 9 to 13 (tools.md 11.1)
        Tune.putWord(file, 4, Sndh.binds(tunes));
        Tune.putWord(file, COUNT_AT, tunes.size());
        int name = INDEX_AT + ENTRY * tunes.size();
        for (int i = 0; i < tunes.size(); i++) {
            Tune.putLong(file, INDEX_AT + ENTRY * i, at);
            Tune.putLong(file, INDEX_AT + ENTRY * i + 4, tunes.get(i).length);
            System.arraycopy(said.get(i), 0, file, name, said.get(i).length);
            name += said.get(i).length + 1;
            System.arraycopy(tunes.get(i), 0, file, at, tunes.get(i).length);
            at = Tune.align(at + tunes.get(i).length);
        }
        return file;
    }

    /** The tune files of a multi file and their names.
     *
     *  @throws IllegalArgumentException if it is not a multi file of a known
     *      version, or if an entry is outside the file */
    static Read read(byte[] file) {
        if (!is(file)) {
            throw new IllegalArgumentException("not a YMXM file");
        }
        int version = Tune.getWord(file, 4);
        if (version >= Tune.VERSION_DTX2 && version <= Tune.VERSION_DTX2_LAST) {
            throw new IllegalArgumentException("version " + version + " has DTX2 tables,"
                    + " and this reads " + Tune.READS + ": write the tunes again with"
                    + " ym-to-ymxr or ymxs-to-ymxr");
        }
        if (!Tune.reads(version)) {
            throw new IllegalArgumentException("version " + version + " is not "
                    + Tune.READS);
        }
        int count = Tune.getWord(file, COUNT_AT);
        if (count < 1 || count > MOST) {
            throw new IllegalArgumentException(count + " tunes, and a multi file has 1 to "
                    + MOST);
        }
        int name = INDEX_AT + ENTRY * count;
        if (name > file.length) {
            throw new IllegalArgumentException("the entries of " + count
                    + " tunes end past the file's " + file.length + " bytes");
        }
        List<byte[]> tunes = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            long at = Integer.toUnsignedLong(Tune.getLong(file, INDEX_AT + ENTRY * i));
            long bytes = Integer.toUnsignedLong(Tune.getLong(file, INDEX_AT + ENTRY * i + 4));
            if (at + bytes > file.length) {
                throw new IllegalArgumentException("tune " + (i + 1) + " is at " + at
                        + " for " + bytes + " bytes, and the file has " + file.length);
            }
            tunes.add(Arrays.copyOfRange(file, (int) at, (int) (at + bytes)));
            int end = name;
            while (end < file.length && file[end] != 0) {
                end++;
            }
            names.add(new String(file, name, end - name, StandardCharsets.UTF_8));
            name = Math.min(end + 1, file.length);
        }
        return new Read(tunes, names);
    }

    /** The name of a file without its directory and extension, which is used
     *  as the name of the tune. */
    static String stem(String file) {
        String name = Path.of(file).getFileName().toString();
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    /**
     * {@code ymxr-multi}: writes the tune files as one multi file to standard
     * output. Each table is packed again, with the ring that is chosen for
     * the set, or that of {@code -mN}. With {@code -copies[S]} it uses copies
     * if they make the table smaller (tools.md 4.2, 4.3, 4.7). The first
     * {@code -nNAME} is the name of the first tune, and so on. A tune without
     * one has the name in its tune file, or else that of the file.
     */
    public static void main(String[] args) {
        Help.of("ymxr-multi", args);
        List<String> flags = new ArrayList<>(Arrays.asList(args));
        Tool tool = Tool.of("ymxr-multi", flags, "-n", "-m", "-copies", "-dtx3", "-dtx4",
                "-dtx5", "-dtx6", "-dtx7", "-cap", Ymxs.Packing.DEPTH, Ymxs.Packing.EXTRA);
        List<String> named = new ArrayList<>();
        List<String> files = new ArrayList<>();
        List<String> packing = new ArrayList<>();
        for (String flag : flags) {
            if (flag.startsWith("-n")) {
                named.add(flag.substring(2));
            } else if (flag.startsWith("-m") || flag.startsWith("-copies")
                    || flag.startsWith("-dtx") || flag.startsWith("-cap")
                    || Ymxs.Packing.isDepth(flag) || flag.startsWith(Ymxs.Packing.EXTRA)) {
                packing.add(flag);
            } else if (flag.startsWith("-")) {
                throw tool.usage("not a flag of the tool: " + flag);
            } else {
                files.add(flag);
            }
        }
        // The flags are checked before a file is read, so with a wrong number
        // the exit code is 2 and the files are not read.
        Ymxs.Packing packed = Ymxs.Packing.of(tool, packing);
        if (files.isEmpty()) {
            throw tool.usage("ymxr-multi tune.ymxr [more.ymxr ...] [-nNAME]... [-mN]"
                    + " [-copies[S]] [-dtx3|-dtx4|-dtx5|-dtx6|-dtx7] [-extraN] [-capT] [-dD]");
        }
        if (named.size() > files.size()) {
            throw tool.usage(named.size() + " names for " + files.size() + " tune files");
        }
        List<byte[]> tunes = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (int i = 0; i < files.size(); i++) {
            try {
                tunes.add(Files.readAllBytes(Path.of(files.get(i))));
            } catch (IOException failed) {
                throw tool.wrong(Tool.FAILED, "cannot read " + files.get(i) + ": "
                        + Ymxs.reason(failed));
            }
            Ymxs.noStructure(tool, files.get(i), tunes.get(i), Ymxs.TO_TUNE);
            // the name of -n, or else the name in the tune file, or else that
            // of the file
            String recorded = Tune.name(tunes.get(tunes.size() - 1));
            names.add(i < named.size() ? named.get(i)
                    : !recorded.isEmpty() ? recorded : stem(files.get(i)));
        }
        if (tunes.size() > MOST) {
            // checked here, because packing all the tunes first is slow
            throw tool.wrong(Tool.WRONG, tunes.size() + " tunes, and a multi file has " + MOST
                    + " at most");
        }
        Report report = new Report(tool.reports());
        byte[] file;
        try {
            List<Tune.Written> set = SetRings.ofFiles(tunes, packed.packers(), packed.ring(),
                    report);
            tunes.clear();
            for (Tune.Written tune : set) {
                Tune.packed(report, tune, packed.ring() == Tune.CHOOSE ? Tune.CHOSE_FOR_SET : "");
                tunes.add(tune.file());
            }
            SetRings.say(report, set);
            file = of(tunes, names);
        } catch (IllegalArgumentException wrong) {
            throw tool.wrong(Tool.WRONG, String.valueOf(wrong.getMessage()));
        }
        for (int i = 0; i < tunes.size(); i++) {
            tool.report(names.get(i) + ": " + Report.count(tunes.get(i).length, "byte", "bytes"));
        }
        tool.report(Report.count(tunes.size(), "tune", "tunes") + ", "
                + Report.count(file.length, "byte", "bytes"));
        for (String note : report.unsaid()) {
            System.err.println("  " + note);
        }
        Out.write(tool, file);
    }
}
