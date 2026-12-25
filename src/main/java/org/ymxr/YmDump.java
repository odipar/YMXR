package org.ymxr;

import java.nio.charset.StandardCharsets;
import org.ymxs.ym.Lha;

/**
 * Reads a YM3!, YM3b, YM5! or YM6! dump for {@code ymxr-check}. The converter
 * reads a dump through YMXS, so the check compares two independent readings.
 *
 * <p>The format is that of <a
 * href="http://leonard.oxg.free.fr/ymformat.html">the YM format page</a>, and
 * so are the names here, such as digidrum, slot, TP and TC. From
 * {@link Columns} on, the names are those of the schema. A dump has a fixed
 * header, optional extra data, the samples of the digidrums, three texts that
 * end with a zero byte, and the frames. The frames are either 16 vectors, one
 * for each register, or a record of 16 bytes for each frame. The result here
 * is 16 vectors in both cases.
 *
 * <p>A {@code .ym} file is usually an LHA archive with this data in it. The
 * reader unpacks it with {@link org.ymxs.ym.Lha}.
 */
public final class YmDump {

    /** A dump as the file has it: the values of the header, the frames, and
     *  the samples.
     *
     *  <p>{@code registers[r][frame]} is the value of register {@code r}. It
     *  has all sixteen registers, because the count of a timer is in the bits
     *  of the two I/O ports. Only the other fourteen become columns. */
    public record Song(String format, int frames, int playerHz, long masterClock, long loopFrame,
                       boolean interleaved, long attributes, byte[][] drums, String name,
                       String author, String comment, byte[][] registers) {

        /** The number of registers in the file: R0 to R15, of which the last
         *  two are the I/O ports. */
        public static final int YM_REGISTERS = 16;

        /** Attribute bit 2: the samples of the digidrums have values of 4
         *  bits, one in each byte. */
        public static final int A_DRUM4BITS = 4;

        /** The samples of the digidrums as the file has them: 8 bits without
         *  a sign, or values of 4 bits in bytes if {@link #A_DRUM4BITS} is
         *  set. */
        public byte[][] drums() {
            return drums;
        }

        public int digidrums() {
            return drums.length;
        }
    }

    /** The error for a file that this reader does not accept. */
    public static final class FormatException extends RuntimeException {
        public FormatException(String message) {
            super(message);
        }
    }

    private final byte[] data;
    private int at;

    private YmDump(byte[] data) {
        this.data = data;
    }

    /** Whether {@code data} is a dump of one of the four formats, after it is
     *  unpacked. */
    static boolean isDump(byte[] data) {
        if (data.length < 4) {
            return false;
        }
        String format = new String(data, 0, 4, java.nio.charset.StandardCharsets.ISO_8859_1);
        return format.equals("YM5!") || format.equals("YM6!")
                || format.equals("YM3!") || format.equals("YM3b");
    }

    /** The number of registers in a YM3 dump, R0 to R13. It does not have the
     *  I/O ports, which YM5 uses for the effects. */
    private static final int YM3_REGISTERS = 14;

    /** The rate of the player and the clock of the chip, which a YM3 dump
     *  does not have. */
    private static final int YM3_HZ = 50;
    private static final long YM3_CLOCK = 2000000L;

    public static Song read(byte[] data) {
        if (Lha.isArchive(data)) {
            try {
                data = Lha.unpack(data);
            } catch (IllegalArgumentException e) {
                throw new FormatException("cannot unpack this .ym's LHA wrapper: "
                        + e.getMessage());
            }
        }
        return new YmDump(data).run();
    }

    private Song run() {
        String format = ascii(4);
        if (format.equals("YM3!") || format.equals("YM3b")) {
            return ym3(format);
        }
        if (!format.equals("YM6!") && !format.equals("YM5!")) {
            throw new FormatException("not a YM3!/YM3b/YM5!/YM6! file (starts with \"" + format
                    + "\"); YM2 and YM4 are not supported");
        }
        String check = ascii(8);
        if (!check.equals("LeOnArD!")) {
            throw new FormatException("missing the LeOnArD! check string after " + format);
        }

        long frames = u32();
        long attributes = u32();
        int digidrums = u16();
        long masterClock = u32();
        int playerHz = u16();
        long loopFrame = u32();
        int additional = u16();
        skip(additional, "additional data");

        byte[][] drums = new byte[digidrums][];
        for (int i = 0; i < digidrums; i++) {
            long size = u32();
            if (size < 0 || size > data.length - at) {
                throw new FormatException("truncated file: digidrum " + i + " claims "
                        + size + " bytes");
            }
            drums[i] = new byte[(int) size];
            System.arraycopy(data, at, drums[i], 0, (int) size);
            at += size;
        }
        String name = string();
        String author = string();
        String comment = string();

        if (frames <= 0 || frames > Integer.MAX_VALUE) {
            throw new FormatException("unusable frame count " + frames);
        }
        if (playerHz <= 0) {
            throw new FormatException("unusable player frequency " + playerHz + " Hz");
        }
        int count = (int) frames;
        boolean interleaved = (attributes & 1) != 0;
        byte[][] registers = interleaved ? readInterleaved(count) : readPerFrame(count);

        // A dump ends with 'End!'. Some programs leave it out. All frames
        // have been read here, so this is a remark and not an error.
        if (at + 4 <= data.length && !ascii(4).equals("End!")) {
            System.err.println("Warning: no End! marker after the frames");
        }
        return new Song(format, count, playerHz, masterClock, loopFrame, interleaved,
                attributes, drums, name, author, comment, registers);
    }

    /**
     * Reads a YM3 dump: the four bytes of the format, and then fourteen
     * vectors, one for each register from R0 to R13. YM3b has four bytes
     * after these, the frame to which the dump repeats, least significant
     * byte first (YMXS, ym.md 2.6). The format does not have a header. The number of frames follows from the size, the rate is
     * 50 Hz, and the clock 2,000,000 Hz. R14 and R15 are 0, so there are no
     * effects.
     */
    private Song ym3(String format) {
        int trailing = format.equals("YM3b") ? 4 : 0;
        int rest = data.length - at - trailing;
        if (rest <= 0 || rest % YM3_REGISTERS != 0) {
            throw new FormatException(format + " has " + Math.max(rest, 0) + " bytes of"
                    + " frames, and a frame is " + YM3_REGISTERS + " bytes");
        }
        int frames = rest / YM3_REGISTERS;
        byte[][] registers = new byte[Song.YM_REGISTERS][];
        for (int r = 0; r < Song.YM_REGISTERS; r++) {
            registers[r] = new byte[frames];
            if (r < YM3_REGISTERS) {
                System.arraycopy(data, at, registers[r], 0, frames);
                at += frames;
            }
        }
        long loopFrame = 0;
        if (trailing > 0) {
            loopFrame = Integer.toUnsignedLong(Integer.reverseBytes((int) u32()));
        }
        return new Song(format, frames, YM3_HZ, YM3_CLOCK, loopFrame, true, 1,
                new byte[0][], "", "", "", registers);
    }

    private byte[][] readInterleaved(int frames) {
        need((long) frames * Song.YM_REGISTERS, "interleaved frame data");
        byte[][] registers = new byte[Song.YM_REGISTERS][];
        for (int r = 0; r < Song.YM_REGISTERS; r++) {
            registers[r] = new byte[frames];
            System.arraycopy(data, at, registers[r], 0, frames);
            at += frames;
        }
        return registers;
    }

    private byte[][] readPerFrame(int frames) {
        need((long) frames * Song.YM_REGISTERS, "frame data");
        byte[][] registers = new byte[Song.YM_REGISTERS][frames];
        for (int frame = 0; frame < frames; frame++) {
            for (int r = 0; r < Song.YM_REGISTERS; r++) {
                registers[r][frame] = data[at++];
            }
        }
        return registers;
    }

    private void need(long bytes, String what) {
        if (bytes > data.length - at) {
            throw new FormatException("truncated file: " + what + " needs " + bytes
                    + " bytes but only " + (data.length - at) + " are left");
        }
    }

    private void skip(int bytes, String what) {
        if (bytes < 0) {
            throw new FormatException("negative size for " + what);
        }
        need(bytes, what);
        at += bytes;
    }

    private String ascii(int bytes) {
        need(bytes, "header field");
        String text = new String(data, at, bytes, StandardCharsets.US_ASCII);
        at += bytes;
        return text;
    }

    private String string() {
        int end = at;
        while (end < data.length && data[end] != 0) {
            end++;
        }
        if (end == data.length) {
            throw new FormatException("unterminated header string");
        }
        String text = new String(data, at, end - at, StandardCharsets.ISO_8859_1);
        at = end + 1;
        return text;
    }

    private int u16() {
        need(2, "header field");
        return ((data[at++] & 0xFF) << 8) | (data[at++] & 0xFF);
    }

    private long u32() {
        return ((long) u16() << 16) | u16();
    }
}
