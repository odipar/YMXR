package org.ymxr;

import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

/**
 * The text that each tool of YMXR prints for {@code -help}, {@code -h} or
 * {@code --help}, and the release that it prints for {@code -version} or
 * {@code --version}. The text is a file for each tool,
 * {@code go/help/<tool>.txt}, and the release is in
 * {@code go/help/version.txt}. The build copies them into the classes. The Go
 * tools have the same files, so both print the same (doc/tools.md 3.8). The
 * five commands of YMXS print the texts of YMXS.
 */
final class Help {

    /** The three names of the flag for the help. */
    static final List<String> FLAGS = List.of("-help", "-h", "--help");

    /** The two names of the flag for the release. */
    static final List<String> VERSIONS = List.of("-version", "--version");

    /** The word in the link of a text that {@link #text} replaces with the
     *  release. */
    private static final String RELEASE = "VERSION";

    private Help() {
    }

    /** The release of the tools, such as 0.48.3. */
    static String version() {
        return read("version").strip();
    }

    /** The help of a tool. Its link is to the documents of the release. */
    static String text(String tool) {
        return read(tool).replace(RELEASE, version());
    }

    /** A file of {@code go/help}. */
    private static String read(String name) {
        try (InputStream in = Help.class.getResourceAsStream("help/" + name + ".txt")) {
            if (in == null) {
                throw new IllegalStateException("no help for " + name);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException failed) {
            throw new UncheckedIOException(failed);
        }
    }

    /**
     * Prints the help of a tool or its release, and exits with 0, if
     * {@code args} has one of the flags. With both, it prints the help. This
     * comes before the other arguments and standard input are read. If the
     * text cannot be written, the exit code is 2, as for the output of a tool
     * (tools.md 3.5).
     */
    static void of(String tool, String[] args) {
        List<String> called = Arrays.asList(args);
        boolean help = called.stream().anyMatch(FLAGS::contains);
        if (!help && called.stream().noneMatch(VERSIONS::contains)) {
            return;
        }
        byte[] text = (help ? text(tool) : tool + " " + version() + "\n")
                .getBytes(StandardCharsets.UTF_8);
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
