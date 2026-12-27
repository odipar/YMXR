package org.ymxr;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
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
        write(tool, file, 0, file.length);
    }

    private static void write(Tool tool, byte[] file, int at, int length) {
        System.out.write(file, at, length);
        flush(tool);
    }

    /** Flushes standard output. If this or an earlier write failed, the exit
     *  code is 2, as above. */
    static void flush(Tool tool) {
        if (System.out.checkError()) {
            throw tool.wrong(Tool.FAILED, "cannot write standard output");
        }
    }

    /** Prints a line on standard output, in UTF-8 in every locale. */
    static void line(String line) {
        byte[] text = (line + "\n").getBytes(StandardCharsets.UTF_8);
        System.out.write(text, 0, text.length);
    }

    /** The standard output of a tool, for a result that is written in blocks.
     *  It counts the bytes, and a write that fails ends the tool, as above.
     */
    static final class Counted extends OutputStream {

        private final Tool tool;
        private long bytes;

        Counted(Tool tool) {
            this.tool = tool;
        }

        /** The number of bytes written so far. */
        long bytes() {
            return bytes;
        }

        @Override
        public void write(int one) {
            write(new byte[] {(byte) one}, 0, 1);
        }

        @Override
        public void write(byte[] block, int at, int length) {
            Out.write(tool, block, at, length);
            bytes += length;
        }
    }
}
