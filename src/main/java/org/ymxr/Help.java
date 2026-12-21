package org.ymxr;

import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.util.List;

/**
 * The text each tool of YMXR writes for {@code -help}, {@code -h} or
 * {@code --help}: a file a tool, {@code go/help/<tool>.txt}, which the
 * build copies onto the class path and the Go tree embeds, so both trees
 * write the same bytes (doc/tools.md 3.8). The five commands of YMXS write
 * the texts of YMXS.
 */
final class Help {

    /** The three names of the flag. */
    static final List<String> FLAGS = List.of("-help", "-h", "--help");

    private Help() {
    }

    /** Whether {@code args} has one of the three names. */
    static boolean asked(String[] args) {
        for (String arg : args) {
            if (FLAGS.contains(arg)) {
                return true;
            }
        }
        return false;
    }

    /** The help of the tool named, as the file has it. */
    static byte[] text(String tool) {
        try (InputStream in = Help.class.getResourceAsStream("help/" + tool + ".txt")) {
            if (in == null) {
                throw new IllegalStateException("no help for " + tool);
            }
            return in.readAllBytes();
        } catch (IOException failed) {
            throw new UncheckedIOException(failed);
        }
    }

    /**
     * The help of the tool named on standard output and an exit of 0 where
     * {@code args} has one of the three names, before any other argument
     * or standard input is read; otherwise a return. A write that fails is
     * an exit of 2, as a tool's output is (tools.md 3.5).
     */
    static void of(String tool, String[] args) {
        if (!asked(args)) {
            return;
        }
        byte[] text = text(tool);
        PrintStream out = System.out;
        out.write(text, 0, text.length);
        out.flush();
        if (out.checkError()) {
            System.err.println(tool + ": cannot write standard output");
            System.exit(2);
        }
        System.exit(0);
    }
}
