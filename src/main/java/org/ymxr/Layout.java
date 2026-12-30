package org.ymxr;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.TreeSet;
import org.jspecify.annotations.Nullable;
import org.ymxs.tool.Tool;

/**
 * Writes the record of BINARIES.md 6: it reads a file that this repository
 * writes, and reports each part as a line of JSON. The program is
 * {@code ymxr-layout} (tools.md 9.5).
 *
 * <p>It uses only the file, as someone does who implements the document. If
 * two of these records differ, the document was therefore read in two ways.
 */
final class Layout {

    private Layout() {
    }

    /** The program: it reads a file on standard input, and writes its record
     *  on standard output. */
    public static void main(String[] args) {
        Help.of("ymxr-layout", args);
        List<String> flags = new ArrayList<>(Arrays.asList(args));
        // -silent and -help are the only flags, and any other argument is an
        // error
        Tool tool = Tool.of("ymxr-layout", flags, Help.FLAGS.toArray(new String[0]));
        Ymxs.only(tool, flags);
        byte[] file = tool.bytes();
        Report report = new Report(tool.reports());
        String record;
        try {
            record = of(file);
        } catch (IllegalArgumentException | ArrayIndexOutOfBoundsException wrong) {
            throw tool.wrong(Tool.WRONG, wrong instanceof IllegalArgumentException
                    ? String.valueOf(wrong.getMessage())
                    : "the record runs past the file's " + file.length + " bytes");
        }
        List<String> lines = record.lines().toList();
        report.say("the file: " + Report.count(file.length, "byte", "bytes") + ", kind "
                + kind(file));
        for (String part : List.of("tag", "tune", "source", "image", "table")) {
            long of = lines.stream().filter(line -> line.contains("\"part\":\"" + part + "\""))
                    .count();
            if (of > 0) {
                report.row("the " + part + (of == 1 ? "" : "s"), String.valueOf(of));
            }
        }
        tool.report(Report.count(lines.size(), "line", "lines"));
        Out.write(tool, record.getBytes(StandardCharsets.US_ASCII));
    }

    /** The record of a file: the first line of 6.1, and then the lines of 6.2
     *  to 6.8 for its kind, each with a line feed at the end. */
    static String of(byte[] file) {
        StringBuilder out = new StringBuilder();
        String kind = kind(file);
        out.append("{\"kind\":\"").append(kind).append("\",\"bytes\":").append(file.length)
                .append("}\n");
        switch (kind) {
            case "multi" -> multi(out, file);
            case "bound" -> bound(out, file);
            case "hosttune" -> HostLayout.tune(out, file);
            case "bank" -> HostLayout.bank(out, file);
            case "hostplayer" -> HostLayout.player(out, file);
            case "program" -> program(out, file);
            default -> sndh(out, file, 0, file.length);
        }
        return out.toString();
    }

    /** The kind of a file (6.1) from its first bytes. */
    private static String kind(byte[] file) {
        if (ascii(file, 0, 4).equals("YMXM")) {
            return "multi";
        }
        if (ascii(file, 0, 4).equals("YMXB")) {
            return "bound";
        }
        if (ascii(file, 0, 4).equals("YMXT")) {
            return "hosttune";
        }
        if (ascii(file, 0, 4).equals("YMXI")) {
            return "bank";
        }
        if (file.length >= 2 && word(file, 0) == Prg.PRG_MAGIC) {
            return "program";
        }
        if (ascii(file, 12, 4).equals("YMXH")) {
            return "hostplayer";
        }
        if (ascii(file, 12, 4).equals("SNDH")) {
            return "sndh";
        }
        throw new IllegalArgumentException("not a file BINARIES.md defines: no YMXM, YMXB,"
                + " YMXT, YMXI, $601A, YMXH or SNDH");
    }

    /** Reports a tune set (6.2): the header, and then a line for each tune. */
    private static void multi(StringBuilder out, byte[] file) {
        List<String> names = Multi.read(file).names();
        out.append("{\"part\":\"header\",\"version\":").append(word(file, 4))
                .append(",\"tunes\":").append(names.size()).append("}\n");
        for (int i = 0; i < names.size(); i++) {
            out.append("{\"part\":\"tune\",\"number\":").append(i + 1)
                    .append(",\"at\":").append(unsigned(file, 8 + 8 * i))
                    .append(",\"bytes\":").append(unsigned(file, 12 + 8 * i))
                    .append(",\"name\":").append(text(names.get(i)))
                    .append("}\n");
        }
    }

    /**
     * Reports a bound tune (6.3): the header, the claim list, the cut index
     * and the pitch block if the tune has them, the sources, the image, and
     * the transformation block if the tune has mappings.
     */
    private static void bound(StringBuilder out, byte[] file) {
        out.append("{\"part\":\"header\"").append(fields(file, 0)).append("}\n");
        claims(out, file, 0);
        cuts(out, file, 0);
        pitch(out, file, 0);
        sources(out, file, 0);
        int block = word(file, 4) >= Tune.VERSION ? Tune.getLong(file, 24) : 0;
        int image = Tune.getLong(file, 16);
        if (image > 0) {
            // The image ends at the transformation block if the long at 24 is
            // set, and otherwise at the end of the file.
            out.append("{\"part\":\"image\",\"at\":").append(image)
                    .append(",\"bytes\":").append((block > 0 ? block : file.length) - image)
                    .append("}\n");
        }
        if (block > 0) {
            out.append("{\"part\":\"transformations\",\"at\":").append(block)
                    .append(",\"count\":").append(word(file, block))
                    .append(",\"bytes\":").append(file.length - block).append("}\n");
        }
    }

    /** Reports a program (6.5): the PRG header, the stub, where the SNDH file
     *  begins, and the lines of that file. The SNDH file ends at 28 plus the
     *  long at 2, where the relocation table begins. */
    private static void program(StringBuilder out, byte[] file) {
        int at = 28;
        // Find the first SNDH at an even offset. If the file is cut off
        // before it, the search stops at the end, and the read of the tags
        // below then fails (tools.md 9.7).
        while (at + 16 <= file.length && !ascii(file, at + 12, 4).equals("SNDH")) {
            at += 2;
        }
        out.append("{\"part\":\"prg\",\"text\":").append(unsigned(file, 2)).append("}\n");
        int version = word(file, 28 + 8);
        out.append("{\"part\":\"stub\",\"at\":28,\"bytes\":").append(at - 28)
                .append(",\"version\":").append(version)
                .append(",\"subtunes\":").append(word(file, 28 + 10))
                .append(",\"flags\":").append(word(file, 28 + 12))
                .append(",\"rate\":").append(word(file, 28 + 14))
                .append(",\"rows\":").append(unsigned(file, 28 + 16))
                .append(",\"core\":").append(at + unsigned(file, 28 + 20));
        if (version >= 2) {
            // the timer that the stub starts (4.10), for which a program of
            // an older version does not have a field
            out.append(",\"prescaler\":").append(word(file, 28 + Prg.STUB_PRESCALER_AT))
                    .append(",\"count\":").append(word(file, 28 + Prg.STUB_COUNT_AT))
                    .append(",\"ticks\":").append(word(file, 28 + Prg.STUB_TICKS_AT));
        }
        if (version >= CLOCKS_VERSION
                && (word(file, 28 + Prg.STUB_FLAGS_AT) & Prg.FLAG_CLOCKS) != 0) {
            clocks(out, file);
        }
        out.append("}\n");
        out.append("{\"part\":\"sndh\",\"at\":").append(at).append("}\n");
        long ends = 28 + unsigned(file, 2);
        long zeros = version >= Prg.STUB_VERSION ? unsigned(file, 28 + Prg.STUB_ZEROS_AT) : 0;
        if (ends <= file.length && zeros > 0 && zeros <= MOST_ZEROS) {
            // the SNDH file with the zero bytes that the BSS has (4.4)
            file = Arrays.copyOf(Arrays.copyOf(file, (int) ends), (int) (ends + zeros));
            ends += zeros;
        }
        sndh(out, file, at, ends);
    }

    /** The first version of the descriptor whose programs have clocks. */
    private static final int CLOCKS_VERSION = 7;

    /** The largest number of zero bytes for which the layout is that of the
     *  whole SNDH file, 4 MB, the memory of the machine. */
    private static final int MOST_ZEROS = 4 << 20;

    /** Reports the clock of each subtune, at the start of the data of a
     *  program (4.15). */
    private static void clocks(StringBuilder out, byte[] file) {
        int data = 28 + Tune.getLong(file, 2);
        for (int i = 0; i < word(file, 28 + Prg.STUB_SUBTUNES_AT); i++) {
            int at = data + Prg.CLOCK_BYTES * i;
            out.append(i == 0 ? ",\"clocks\":[" : ",")
                    .append("{\"rate\":").append(word(file, at))
                    .append(",\"flags\":").append(word(file, at + 2))
                    .append(",\"prescaler\":").append(word(file, at + 4))
                    .append(",\"count\":").append(word(file, at + 6))
                    .append(",\"ticks\":").append(word(file, at + 8))
                    .append(",\"frame\":").append(unsigned(file, at + 10)).append("}");
        }
        out.append("]");
    }

    /** Reports an SNDH file (6.4): the three entries, the tags, the core, the
     *  front, the page area and the room if it has them, the subtune table,
     *  the subtunes with their claims, cuts, pitch block and sources, the
     *  tables of shared sources, the images, and the workspace.
     *
     *  <p>The SNDH file runs from {@code from} to {@code ends}, and every
     *  offset counts from its first byte. A tag block that fails the check of
     *  4.5 is an error, and one that is cut off is read to the end of the
     *  file (tools.md 9.7). */
    private static void sndh(StringBuilder out, byte[] file, int from, long ends) {
        if (from + 16 <= file.length) {
            try {
                Prg.tags(Arrays.copyOfRange(file, from, file.length));
            } catch (IllegalArgumentException wrong) {
                if (!Prg.NO_END.equals(wrong.getMessage())) {
                    throw wrong;
                }
            }
        }
        entries(out, file, from);
        int hdns = tags(out, file, from);
        int core = Sndh.coreAt(file, Sndh.even(hdns + 4));
        Sndh.inside(file, core, Math.min(ends, file.length));
        int table = core + Tune.getLong(file, core + 28);
        long work = core + unsigned(file, core + 32);
        int pages = core(out, file, core, work);
        // the front of a set, and its room (BINARIES.md 3.5)
        int behind = Front.core(file, core);
        int words = behind == core ? 0 : Front.WORDS;
        if (behind != core) {
            out.append("{\"part\":\"front\",\"at\":").append(core)
                    .append(",\"bytes\":").append(behind - core).append("}\n");
        }
        int room = Front.room(file, core);
        if (pages != 0) {
            out.append("{\"part\":\"pages\",\"at\":").append(core + pages)
                    .append(",\"bytes\":").append((room == 0 ? table : room) - core - pages)
                    .append("}\n");
        }
        if (room != 0) {
            out.append("{\"part\":\"room\",\"at\":").append(room)
                    .append(",\"bytes\":").append(table - room).append("}\n");
        }
        int n = word(file, table);
        List<Integer> tunes = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            tunes.add(core + Tune.getLong(file, table + 2 + 4 * i));
        }
        out.append("{\"part\":\"subtunes\",\"at\":").append(table).append(",\"tunes\":[");
        for (int i = 0; i < n; i++) {
            out.append(i == 0 ? "" : ",").append(tunes.get(i));
        }
        out.append("]}\n");
        if (n == 0) {
            // a set has at least one tune (tools.md 9.7)
            throw new ArrayIndexOutOfBoundsException();
        }
        TreeSet<Long> images = new TreeSet<>();
        for (int at : tunes) {
            images.add((long) at + Tune.getLong(file, at + 16));
        }
        // A subtune ends where the next one begins, and the last at the
        // shared sources or the first image. The sources are shared if a
        // subtune before the last has one that lies after the next subtune.
        TreeSet<Integer> placed = new TreeSet<>(tunes);
        long first = images.first();
        boolean shared = false;
        for (int at : tunes) {
            Integer next = placed.higher(at);
            int index = at + Bound.indexAt(word(file, at + 4));
            for (int j = 0; j < (file[at + 9] & 0xff); j++) {
                long source = (long) at + (Tune.getLong(file, index + 4 * j) & ~Tune.COUNTED);
                first = Math.min(first, source);
                shared |= next != null && source >= next;
            }
        }
        long poolAt = shared ? first : images.first();
        for (int i = 0; i < n; i++) {
            int at = tunes.get(i);
            Integer next = placed.higher(at);
            long upto = next == null ? poolAt : next - words;
            out.append("{\"part\":\"tune\",\"number\":").append(i + 1)
                    .append(",\"at\":").append(at)
                    .append(",\"bytes\":").append(upto - at)
                    .append(fields(file, at)).append("}\n");
            claims(out, file, at);
            cuts(out, file, at);
            pitch(out, file, at);
            sources(out, file, at);
        }
        if (poolAt < images.first()) {
            out.append("{\"part\":\"sourcepool\",\"at\":").append(poolAt)
                    .append(",\"bytes\":").append(images.first() - poolAt).append("}\n");
        }
        int number = 1;
        for (long image : images) {
            out.append("{\"part\":\"image\",\"number\":").append(number++)
                    .append(",\"at\":").append(image).append("}\n");
        }
        out.append("{\"part\":\"workspace\",\"at\":").append(work)
                .append(",\"bytes\":").append(ends - work).append("}\n");
    }

    /** Reports where the three branches at {@code from} go to. */
    static void entries(StringBuilder out, byte[] file, int from) {
        out.append("{\"part\":\"entry\",\"to\":[");
        for (int i = 0; i < 3; i++) {
            out.append(i == 0 ? "" : ",").append(from + 4 * i + 2
                    + (short) word(file, from + 4 * i + 2));
        }
        out.append("]}\n");
    }

    /**
     * Reports the descriptor of the core at {@code core} (2.2), and returns
     * the offset of its page area from the start of the core, or 0.
     * {@code work} is where the workspace is, and null leaves it out of the
     * line.
     */
    static int core(StringBuilder out, byte[] file, int core, @Nullable Long work) {
        out.append("{\"part\":\"core\",\"at\":").append(core)
                .append(",\"version\":").append(word(file, core + 16))
                .append(",\"binds\":").append(word(file, core + 18))
                .append(",\"fixed\":").append(word(file, core + 20))
                .append(",\"flags\":").append(word(file, core + 22))
                .append(",\"state\":").append(core + word(file, core + 24))
                .append(",\"subtunetable\":").append((long) core + Tune.getLong(file, core + 28));
        if (work != null) {
            out.append(",\"work\":").append(work);
        }
        // with the lookup, the offset of the page area is at 36 (BINARIES.md
        // 2.2)
        boolean map = (word(file, core + 22) & Sndh.CORE_MAP) != 0;
        int pages = map ? Tune.getLong(file, core + Sndh.CORE_PAGES_AT) : 0;
        if (map) {
            out.append(",\"pages\":").append(pages == 0 ? 0 : core + pages);
        }
        out.append("}\n");
        return pages;
    }

    /** Reports the tags (3.2), a line for each from 16 to HDNS, and returns
     *  where HDNS is. */
    private static int tags(StringBuilder out, byte[] file, int from) {
        int at = from + 16;
        int subtunes = 0;
        while (true) {
            if (file[at] == 0) {
                at++;
                continue;
            }
            String name = ascii(file, at, 4);
            if (name.equals("HDNS")) {
                out.append("{\"part\":\"tag\",\"name\":\"HDNS\",\"at\":").append(at)
                        .append("}\n");
                return at;
            }
            if (name.startsWith("##")) {
                subtunes = Integer.parseInt(name.substring(2));
                out.append("{\"part\":\"tag\",\"name\":\"##\",\"at\":").append(at)
                        .append(",\"count\":").append(subtunes).append("}\n");
                at += 5;
            } else if (name.startsWith(Sndh.TIMER_C_CLOCK) || name.startsWith(Sndh.VBL_CLOCK)) {
                int to = zero(file, at + 2);
                out.append("{\"part\":\"tag\",\"name\":\"").append(name, 0, 2)
                        .append("\",\"at\":").append(at).append(",\"rate\":")
                        .append(rate(file, at + 2, to))
                        .append("}\n");
                at = to + 1;
            } else if (name.equals("FRMS")) {
                out.append("{\"part\":\"tag\",\"name\":\"FRMS\",\"at\":").append(at)
                        .append(",\"frames\":[");
                for (int i = 0; i < subtunes; i++) {
                    out.append(i == 0 ? "" : ",")
                            .append(Integer.toUnsignedLong(Tune.getLong(file, at + 4 + 4 * i)));
                }
                out.append("]}\n");
                at += 4 + 4 * subtunes;
            } else if (name.equals("TIME")) {
                out.append("{\"part\":\"tag\",\"name\":\"TIME\",\"at\":").append(at)
                        .append(",\"seconds\":[");
                for (int i = 0; i < subtunes; i++) {
                    out.append(i == 0 ? "" : ",").append(Tune.getWord(file, at + 4 + 2 * i));
                }
                out.append("]}\n");
                at += 4 + 2 * subtunes;
            } else if (name.equals("!#SN")) {
                out.append("{\"part\":\"tag\",\"name\":\"!#SN\",\"at\":").append(at)
                        .append(",\"names\":[");
                int named = at + 4 + 2 * subtunes;
                for (int i = 0; i < subtunes; i++) {
                    int to = zero(file, named);
                    out.append(i == 0 ? "" : ",").append(text(new String(file, named,
                            to - named, StandardCharsets.UTF_8)));
                    named = to + 1;
                }
                out.append("]}\n");
                at = named;
            } else {
                int to = zero(file, at + 4);
                out.append("{\"part\":\"tag\",\"name\":\"").append(name).append("\",\"at\":")
                        .append(at).append(",\"text\":")
                        .append(text(new String(file, at + 4, to - at - 4,
                                StandardCharsets.UTF_8))).append("}\n");
                at = to + 1;
            }
        }
    }

    /** Reports the claim list of the bound tune at {@code at}, if bit 5 of
     *  byte 10 is set: where it is, which is after the source index, its
     *  count N, and its size of 4 + 6N bytes (BINARIES.md 1.2). */
    static void claims(StringBuilder out, byte[] file, int at) {
        if ((file[at + Bound.SYNC_AT] & Bound.CLAIM_MARK) == 0) {
            return;
        }
        int claims = at + Bound.indexAt(word(file, at + 4)) + 4 * (file[at + 9] & 0xFF);
        int count = word(file, claims);
        out.append("{\"part\":\"claims\",\"at\":").append(claims).append(",\"count\":")
                .append(count).append(",\"bytes\":").append(Claims.HEAD + Claims.ENTRY * count)
                .append("}\n");
    }

    /** Whether the bound tune at {@code at} has a cut index: each one of
     *  version 11, and one of version 12 or 13 with cuts (BINARIES.md 1.2). */
    static boolean hasCuts(byte[] file, int at) {
        int version = word(file, at + 4);
        return version == Tune.CUT || version >= Bound.PITCH && Columns.cuts(file[at + 8]);
    }

    /** Reports the cut index of the bound tune at {@code at}, if it has one:
     *  where it is, its count U, and its size of 2 + 8U bytes. */
    static void cuts(StringBuilder out, byte[] file, int at) {
        if (!hasCuts(file, at)) {
            return;
        }
        int cuts = at + Tune.getLong(file, at + Bound.CUTS_AT);
        int count = word(file, cuts);
        out.append("{\"part\":\"cuts\",\"at\":").append(cuts).append(",\"count\":")
                .append(count).append(",\"bytes\":").append(2 + 8 * count).append("}\n");
    }

    /** Reports the pitch block of the bound tune at {@code at}, from version
     *  12 on: where it is, its number of pairs, and its size, the word at 18 of
     *  the block (BINARIES.md 1.2). */
    static void pitch(StringBuilder out, byte[] file, int at) {
        if (word(file, at + 4) < Bound.PITCH) {
            return;
        }
        int pitch = at + Tune.getLong(file, at + Bound.PITCH_AT);
        out.append("{\"part\":\"pitch\",\"at\":").append(pitch).append(",\"count\":")
                .append(word(file, pitch + 16)).append(",\"bytes\":")
                .append(word(file, pitch + Bound.PITCH_SIZE_AT)).append("}\n");
    }

    /** Reports the sources of the bound tune at {@code at}, in the order of
     *  the index. The index is at 24, or at 28 in version 10, at 32 in version
     *  11, at 36 in version 12 or at 40 in version 13. Bit 31 of an entry marks
     *  a counted source, and is not part of the offset. */
    private static void sources(StringBuilder out, byte[] file, int at) {
        int sources = file[at + 9] & 0xFF;
        int index = at + Bound.indexAt(word(file, at + 4));
        for (int i = 0; i < sources; i++) {
            out.append("{\"part\":\"source\",\"number\":").append(i + 1)
                    .append(",\"at\":")
                    .append((long) at + (Tune.getLong(file, index + 4 * i) & ~Tune.COUNTED))
                    .append("}\n");
        }
    }

    /**
     * Reports the fields of the bound tune at {@code at}, with where they
     * point to: the image, and if the tune has them the transformation block,
     * the cut index and the pitch block (BINARIES.md 1.2).
     */
    private static String fields(byte[] file, int at) {
        int version = word(file, at + 4);
        return ",\"version\":" + version
                + ",\"rate\":" + word(file, at + 6)
                + ",\"effects\":" + (file[at + 8] & 0xFF)
                + ",\"sources\":" + (file[at + 9] & 0xFF)
                + ",\"stateblock\":" + unsigned(file, at + 12)
                + ",\"image\":" + ((long) at + Tune.getLong(file, at + 16))
                + ",\"table\":" + unsigned(file, at + 20)
                + (version == Tune.VERSION || version > Tune.VERSION && Columns.maps(file[at + 8])
                        ? ",\"transformations\":" + ((long) at + Tune.getLong(file, at + 24)) : "")
                + (hasCuts(file, at)
                        ? ",\"cuts\":" + ((long) at + Tune.getLong(file, at + Bound.CUTS_AT)) : "")
                + (version >= Bound.PITCH
                        ? ",\"pitch\":" + ((long) at + Tune.getLong(file, at + Bound.PITCH_AT)) : "");
    }

    /** Where the next zero byte is, from {@code from} on. */
    private static int zero(byte[] file, int from) {
        int at = from;
        while (file[at] != 0) {
            at++;
        }
        return at;
    }

    /** A JSON string, with its quotes. A quote and a backslash get a
     *  backslash before them. A character below a space or above $7E is
     *  escaped, so that the record is JSON in US-ASCII (6.1). Bytes that are
     *  not UTF-8 were read as the replacement character, and are written as
     *  $FFFD. */
    private static String text(String said) {
        StringBuilder out = new StringBuilder("\"");
        for (int i = 0; i < said.length(); i++) {
            char c = said.charAt(i);
            if (c == '"' || c == '\\') {
                out.append('\\').append(c);
            } else if (c < ' ' || c > 0x7E) {
                out.append(String.format("\\u%04x", (int) c));
            } else {
                out.append(c);
            }
        }
        return out.append('"').toString();
    }

    private static String ascii(byte[] file, int at, int bytes) {
        return at + bytes > file.length ? ""
                : new String(file, at, bytes, StandardCharsets.US_ASCII);
    }

    /** The decimal digits at the start of a clock tag (BINARIES.md 4.5). */
    private static int rate(byte[] file, int at, int to) {
        int rate = 0;
        for (int i = at; i < to && file[i] >= '0' && file[i] <= '9'; i++) {
            rate = rate * 10 + file[i] - '0';
        }
        return rate;
    }

    static long unsigned(byte[] file, int at) {
        return Integer.toUnsignedLong(Tune.getLong(file, at));
    }

    private static int word(byte[] file, int at) {
        return Tune.getWord(file, at);
    }
}
