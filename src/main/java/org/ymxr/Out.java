package org.ymxr;

import java.io.PrintStream;
import org.ymxs.tool.Tool;

/**
 * Writes a file to standard output. {@link Tool} writes text, but a tune
 * file, an SNDH file and a program are bytes.
 */
final class Out {

    private Out() {
    }

    /** Writes {@code file} to standard output. If this fails, for example
     *  because a pipe is closed, the exit code is 2. The stream does not
     *  throw an error but only sets a flag, which is tested here, as
     *  {@code Tool.write} does after text. */
    static void write(Tool tool, byte[] file) {
        PrintStream out = System.out;
        out.write(file, 0, file.length);
        out.flush();
        if (out.checkError()) {
            throw tool.wrong(Tool.FAILED, "cannot write standard output");
        }
    }
}
