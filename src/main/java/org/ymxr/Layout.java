package org.ymxr;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.TreeSet;
import org.ymxs.tool.Tool;

/**
 * The record of BINARIES.md 6: a file this repository writes read back
 * and reported part by part, one line of JSON a part. The reader here
 * reads the file alone, as an implementer of the document does, so a
 * record that differs from the reference is the document read two ways.
 *
 * <p>{@code ymxr-layout} (tools.md 9.5) writes it.
 */
final class Layout {

    private Layout() {
    }

    /** The tool: a file on standard input, its record on standard
     *  output. */
    public static void main(String[] args) {
        Help.of("ymxr-layout", args);
        List<String> flags = new ArrayList<>(Arrays.asList(args));
        // -silent and -help are its flags: any other argument is a wrong call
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
        for (String part : List.of("tag", "tune", "source", "image")) {
            long of = lines.stream().filter(line -> line.contains("\"part\":\"" + part + "\""))
                    .count();
            if (of > 0) {
                report.row("the " + part + (of == 1 ? "" : "s"), String.valueOf(of));
            }
        }
        tool.report(Report.count(lines.size(), "line", "lines"));
        Out.write(tool, record.getBytes(StandardCharsets.US_ASCII));
    }

    /** The record of the file: 6.1's first line, then the lines of 6.2
     *  to 6.5 by kind, each ended by a line feed. */
    static String of(byte[] file) {
        StringBuilder out = new StringBuilder();
        String kind = kind(file);
        out.append("{\"kind\":\"").append(kind).append("\",\"bytes\":").append(file.length)
                .append("}\n");
        switch (kind) {
            case "multi" -> multi(out, file);
            case "bound" -> bound(out, file);
            case "program" -> program(out, file);
            default -> sndh(out, file, 0, file.length);
        }
        return out.toString();
    }

    /** The kind of 6.1, read off the file's first bytes. */
    private static String kind(byte[] file) {
        if (ascii(file, 0, 4).equals("YMXM")) {
            return "multi";
        }
        if (ascii(file, 0, 4).equals("YMXB")) {
            return "bound";
        }
        if (file.length >= 2 && word(file, 0) == Prg.PRG_MAGIC) {
            return "program";
        }
        if (ascii(file, 12, 4).equals("SNDH")) {
            return "sndh";
        }
        throw new IllegalArgumentException("not a file BINARIES.md defines: no YMXM, YMXB,"
                + " $601A or SNDH");
    }

    /** 6.2: the header, then a line a tune. */
    private static void multi(StringBuilder out, byte[] file) {
        int tunes = word(file, 6);
        out.append("{\"part\":\"header\",\"version\":").append(word(file, 4))
                .append(",\"tunes\":").append(tunes).append("}\n");
        int name = 8 + 8 * tunes;
        for (int i = 0; i < tunes; i++) {
            int to = zero(file, name);
            out.append("{\"part\":\"tune\",\"number\":").append(i + 1)
                    .append(",\"at\":").append(Tune.getLong(file, 8 + 8 * i))
                    .append(",\"bytes\":").append(Tune.getLong(file, 12 + 8 * i))
                    .append(",\"name\":").append(text(new String(file, name, to - name,
                            StandardCharsets.UTF_8)))
                    .append("}\n");
            name = to + 1;
        }
    }

    /**
     * the bound header, the cut index in version 11, sources and image,
     * plus the transformation block where the tune maps a value
     * (BINARIES.md 6.3).
     */
    private static void bound(StringBuilder out, byte[] file) {
        out.append("{\"part\":\"header\"").append(fields(file, 0)).append("}\n");
        claims(out, file, 0);
        cuts(out, file, 0);
        sources(out, file, 0);
        int block = word(file, 4) >= Tune.VERSION ? Tune.getLong(file, 24) : 0;
        int image = Tune.getLong(file, 16);
        if (image > 0) {
            // The image ends at the transformation block when offset 24
            // is set; otherwise it ends at the file's end.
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

    /** 6.5: the PRG header, the stub, where the SNDH file begins, and
     *  that file's lines. The SNDH file ends at 28 plus the long at 2,
     *  the relocation table after it. */
    private static void program(StringBuilder out, byte[] file) {
        int at = 28;
        // the first SNDH on an even offset; a file cut before it ends the
        // search at its end, and the tags below read past it (tools.md 9.7)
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
                .append(",\"core\":").append(at + Tune.getLong(file, 28 + 20));
        if (version >= 2) {
            // the timer the stub arms (4.10), which a program of an
            // earlier version has no field for
            out.append(",\"prescaler\":").append(word(file, 28 + Prg.STUB_PRESCALER_AT))
                    .append(",\"count\":").append(word(file, 28 + Prg.STUB_COUNT_AT))
                    .append(",\"ticks\":").append(word(file, 28 + Prg.STUB_TICKS_AT));
        }
        out.append("}\n");
        out.append("{\"part\":\"sndh\",\"at\":").append(at).append("}\n");
        sndh(out, file, at, 28 + unsigned(file, 2));
    }

    /** 6.4: the entry triple, the tags, the core, the subtune table, a
     *  subtunes and their sources, the shared source tables, images,
     *  and the workspace. The SNDH file runs from {@code from} to {@code ends},
     *  and every offset counts from the file's first byte. A tag block
     *  that fails the check of 4.5 is that error, and one cut short is read
     *  to the file's end (tools.md 9.7). */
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
        out.append("{\"part\":\"entry\",\"to\":[");
        for (int i = 0; i < 3; i++) {
            out.append(i == 0 ? "" : ",").append(from + 4 * i + 2
                    + (short) word(file, from + 4 * i + 2));
        }
        out.append("]}\n");
        int hdns = tags(out, file, from);
        int core = Sndh.coreAt(file, Sndh.even(hdns + 4));
        int table = core + Tune.getLong(file, core + 28);
        int work = core + Tune.getLong(file, core + 32);
        out.append("{\"part\":\"core\",\"at\":").append(core)
                .append(",\"version\":").append(word(file, core + 16))
                .append(",\"binds\":").append(word(file, core + 18))
                .append(",\"fixed\":").append(word(file, core + 20))
                .append(",\"flags\":").append(word(file, core + 22))
                .append(",\"state\":").append(core + word(file, core + 24))
                .append(",\"subtunetable\":").append(table)
                .append(",\"work\":").append(work);
        // with the lookup in, the page area's offset at 36, and the area
        // to the subtune table (BINARIES.md 2.2, 3.1)
        boolean map = (word(file, core + 22) & Sndh.CORE_MAP) != 0;
        int pages = map ? Tune.getLong(file, core + Sndh.CORE_PAGES_AT) : 0;
        if (map) {
            out.append(",\"pages\":").append(pages == 0 ? 0 : core + pages);
        }
        out.append("}\n");
        // the front of a set, and the room within the reach (BINARIES.md 3.5)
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
        TreeSet<Integer> images = new TreeSet<>();
        for (int at : tunes) {
            images.add(at + Tune.getLong(file, at + 16));
        }
        // A subtune ends where the next begins, the last at the shared
        // sources or the first image. The sources of every subtune are
        // shared where one before the last has a source past the next.
        TreeSet<Integer> placed = new TreeSet<>(tunes);
        int first = images.first();
        boolean shared = false;
        for (int at : tunes) {
            Integer next = placed.higher(at);
            int index = at + Bound.indexAt(word(file, at + 4));
            for (int j = 0; j < (file[at + 9] & 0xff); j++) {
                int source = at + (Tune.getLong(file, index + 4 * j) & ~Tune.COUNTED);
                first = Math.min(first, source);
                shared |= next != null && source >= next;
            }
        }
        int poolAt = shared ? first : images.first();
        for (int i = 0; i < n; i++) {
            int at = tunes.get(i);
            Integer next = placed.higher(at);
            int upto = next == null ? poolAt : next - words;
            out.append("{\"part\":\"tune\",\"number\":").append(i + 1)
                    .append(",\"at\":").append(at)
                    .append(",\"bytes\":").append(upto - at)
                    .append(fields(file, at)).append("}\n");
            claims(out, file, at);
            cuts(out, file, at);
            sources(out, file, at);
        }
        if (poolAt < images.first()) {
            out.append("{\"part\":\"sourcepool\",\"at\":").append(poolAt)
                    .append(",\"bytes\":").append(images.first() - poolAt).append("}\n");
        }
        int number = 1;
        for (int image : images) {
            out.append("{\"part\":\"image\",\"number\":").append(number++)
                    .append(",\"at\":").append(image).append("}\n");
        }
        out.append("{\"part\":\"workspace\",\"at\":").append(work)
                .append(",\"bytes\":").append(ends - work).append("}\n");
    }

    /** The tags of 3.2, a line each from 16 to HDNS, and where HDNS
     *  is. */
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

    /** The line of the claim list of the bound tune at {@code at}, where
     *  bit 5 of byte 10 is set: where it is, after the source index, its
     *  count N and its 4 + 6N bytes (BINARIES.md 1.2). */
    private static void claims(StringBuilder out, byte[] file, int at) {
        if ((file[at + Bound.SYNC_AT] & Bound.CLAIM_MARK) == 0) {
            return;
        }
        int claims = at + Bound.indexAt(word(file, at + 4)) + 4 * (file[at + 9] & 0xFF);
        int count = word(file, claims);
        out.append("{\"part\":\"claims\",\"at\":").append(claims).append(",\"count\":")
                .append(count).append(",\"bytes\":").append(Claims.HEAD + Claims.ENTRY * count)
                .append("}\n");
    }

    /** The line of the cut index of the bound tune at {@code at}, in
     *  version 11: where it is, its count U and its 2 + 8U bytes. */
    private static void cuts(StringBuilder out, byte[] file, int at) {
        if (word(file, at + 4) != Tune.CUT) {
            return;
        }
        int cuts = at + Tune.getLong(file, at + Bound.CUTS_AT);
        int count = word(file, cuts);
        out.append("{\"part\":\"cuts\",\"at\":").append(cuts).append(",\"count\":")
                .append(count).append(",\"bytes\":").append(2 + 8 * count).append("}\n");
    }

    /** A line a source of the bound tune at {@code at}, in index order:
     *  the index at 24, at 28 in version 10 and at 32 in version 11, each
     *  entry's bit 31 the mark of a counted source and outside the
     *  offset. */
    private static void sources(StringBuilder out, byte[] file, int at) {
        int sources = file[at + 9] & 0xFF;
        int index = at + Bound.indexAt(word(file, at + 4));
        for (int i = 0; i < sources; i++) {
            out.append("{\"part\":\"source\",\"number\":").append(i + 1)
                    .append(",\"at\":")
                    .append(at + (Tune.getLong(file, index + 4 * i) & ~Tune.COUNTED))
                    .append("}\n");
        }
    }

    /**
     * the bound fields at the supplied offset, resolving the image and
     * transformation block where the tune maps a value and the version 11
     * cut index (BINARIES.md 1.2).
     */
    private static String fields(byte[] file, int at) {
        int version = word(file, at + 4);
        return ",\"version\":" + version
                + ",\"rate\":" + word(file, at + 6)
                + ",\"effects\":" + (file[at + 8] & 0xFF)
                + ",\"sources\":" + (file[at + 9] & 0xFF)
                + ",\"stateblock\":" + Tune.getLong(file, at + 12)
                + ",\"image\":" + (at + Tune.getLong(file, at + 16))
                + ",\"table\":" + Tune.getLong(file, at + 20)
                + (version == Tune.VERSION || version == Tune.CUT && Columns.maps(file[at + 8])
                        ? ",\"transformations\":" + (at + Tune.getLong(file, at + 24)) : "")
                + (version == Tune.CUT
                        ? ",\"cuts\":" + (at + Tune.getLong(file, at + Bound.CUTS_AT)) : "");
    }

    /** Where the next zero byte from {@code from} is. */
    private static int zero(byte[] file, int from) {
        int at = from;
        while (file[at] != 0) {
            at++;
        }
        return at;
    }

    /** JSON text: the quotes, a backslash before a quote and a
     *  backslash, and every character above $7E escaped, so the record
     *  reads US-ASCII (6.1). A byte sequence outside UTF-8 reads as
     *  U+FFFD, the replacement character, and escapes as $FFFD. */
    private static String text(String said) {
        StringBuilder out = new StringBuilder("\"");
        for (int i = 0; i < said.length(); i++) {
            char c = said.charAt(i);
            if (c == '"' || c == '\\') {
                out.append('\\').append(c);
            } else if (c > 0x7E) {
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

    /** The leading decimal digits of a clock tag (BINARIES.md 4.5). */
    private static int rate(byte[] file, int at, int to) {
        int rate = 0;
        for (int i = at; i < to && file[i] >= '0' && file[i] <= '9'; i++) {
            rate = rate * 10 + file[i] - '0';
        }
        return rate;
    }

    private static long unsigned(byte[] file, int at) {
        return Integer.toUnsignedLong(Tune.getLong(file, at));
    }

    private static int word(byte[] file, int at) {
        return Tune.getWord(file, at);
    }
}
