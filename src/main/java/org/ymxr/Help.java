package org.ymxr;

import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.util.List;

/**
 * The text that each tool of YMXR prints for {@code -help}, {@code -h} or
 * {@code --help}. It is a file for each tool, {@code go/help/<tool>.txt},
 * which the build copies into the classes. The Go tools have the same files,
 * so both print the same text (doc/tools.md 3.8). The five commands of YMXS
 * print the texts of YMXS.
 */
final class Help {

    /** The three names of the flag. */
    static final List<String> FLAGS = List.of("-help", "-h", "--help");

    private Help() {
    }

    /** Whether {@code args} has one of these names. */
    static boolean asked(String[] args) {
        for (String arg : args) {
            if (FLAGS.contains(arg)) {
                return true;
            }
        }
        return false;
    }

    /** The help of a tool, as it is in the file. */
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
     * Prints the help of a tool and exits with 0, if {@code args} has one of
     * the three names. This comes before the other arguments and standard
     * input are read. If the text cannot be written, the exit code is 2, as
     * for the output of a tool (tools.md 3.5).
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
