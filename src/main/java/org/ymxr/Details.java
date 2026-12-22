package org.ymxr;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * The details of a program's subtunes (doc/BINARIES.md 4.13), which the
 * stub prints as a subtune starts: the author, the composer, the writer,
 * the length and the notes of each, a text a subtune at the end of the
 * program's data, before its relocation table.
 */
final class Details {

    /** The flag of a note: {@code -noteTEXT} is the note of the first
     *  subtune, a second one that of the next. */
    static final String[] NOTES = {"-note"};

    /** Who made a subtune, who composed it and what wrote it, each empty
     *  where the input records none. */
    record Credits(String author, String composer, String writer) {
    }

    /** The byte before and after a label, which the stub prints in
     *  colour 1; the rows after the first of its paragraph are indented by
     *  its columns. */
    static final char LABEL = 1;

    /** The columns of a label, its spaces included, so the values of the
     *  four are in one column. */
    private static final int LABEL_WIDE = 10;

    /** The characters $80 to $BF of the ST's font. */
    private static final String FONT = "ÇüéâäàåçêëèïîìÄÅÉæÆôöòûùÿÖÜ¢£¥ßƒ"
            + "áíóúñÑªº¿⌐¬½¼¡«»ãõØøœŒÀÃÕ¨´†¶©®™";

    /** Marks a word processor writes and the ST's font lacks, and the
     *  character of the font for each. */
    private static final String MARKS = "\u2018\u2019\u201c\u201d\u2013\u2014\t\u00a0";
    private static final String PLAIN = "''\"\"--  ";

    private Details() {
    }

    /** The notes the flags name, a subtune each in order. */
    static List<String> notes(List<String> flags) {
        List<String> notes = new ArrayList<>();
        for (String flag : flags) {
            if (flag.startsWith(NOTES[0])) {
                notes.add(flag.substring(NOTES[0].length()));
            }
        }
        return notes;
    }

    /**
     * The program with the details of each subtune (BINARIES.md 4.13): a
     * zero byte where the data would continue at an odd address, a long a
     * subtune, the offset of its text from the first, and the texts, each
     * ended by a zero byte, padded to an even length.
     *
     * @param prg     the program, its ring's G words included
     * @param sndh    the SNDH file under it
     * @param credits a composer and a writer a subtune
     * @param notes   a note a subtune, and none for each subtune past them
     * @throws IllegalArgumentException where there are more notes than
     *     subtunes
     */
    static byte[] under(byte[] prg, byte[] sndh, List<Credits> credits, List<String> notes) {
        int subtunes = Tune.getWord(prg, Prg.HEADER + Prg.STUB_SUBTUNES_AT);
        if (notes.size() > subtunes) {
            throw new IllegalArgumentException(Report.count(notes.size(), "note", "notes")
                    + " for " + Report.count(subtunes, "subtune", "subtunes"));
        }
        int core = Tune.getLong(prg, Prg.HEADER + Prg.STUB_CORE_AT);
        List<byte[]> texts = new ArrayList<>();
        int bytes = 4 * subtunes;
        for (int i = 0; i < subtunes; i++) {
            byte[] text = text(credits.get(i), length(sndh, core, i),
                    i < notes.size() ? notes.get(i) : "").getBytes(StandardCharsets.ISO_8859_1);
            texts.add(text);
            bytes += text.length + 1;
        }
        int end = prg.length - 4;
        int at = Sndh.even(end);
        byte[] out = new byte[Sndh.even(at + bytes) + 4];
        System.arraycopy(prg, 0, out, 0, end);
        int text = at + 4 * subtunes;
        for (int i = 0; i < subtunes; i++) {
            Tune.putLong(out, at + 4 * i, text - at);
            System.arraycopy(texts.get(i), 0, out, text, texts.get(i).length);
            text += texts.get(i).length + 1;
        }
        Tune.putWord(out, Prg.HEADER + Prg.STUB_FLAGS_AT,
                Tune.getWord(out, Prg.HEADER + Prg.STUB_FLAGS_AT) | Prg.FLAG_DETAILS);
        Tune.putLong(out, Prg.PRG_DATA_AT, out.length - 4 - Prg.HEADER - Tune.getLong(out, 2));
        return out;
    }

    /** A subtune's text: a row for each of the four the input records,
     *  the author only where it differs from the composer, an empty row,
     *  and the note. */
    static String text(Credits credits, String length, String note) {
        List<String> rows = new ArrayList<>();
        if (!clean(credits.author()).strip().equals(clean(credits.composer()).strip())) {
            labelled(rows, "Author:", credits.author());
        }
        labelled(rows, "Composer:", credits.composer());
        labelled(rows, "Writer:", credits.writer());
        labelled(rows, "Length:", length);
        String body = clean(note);
        if (!body.isEmpty()) {
            if (!rows.isEmpty()) {
                rows.add("");
            }
            rows.add(body);
        }
        return String.join("\n", rows);
    }

    private static void labelled(List<String> rows, String label, String value) {
        String text = clean(value).replace('\n', ' ');
        if (!text.isEmpty()) {
            rows.add(LABEL + label + " ".repeat(LABEL_WIDE - label.length()) + LABEL + text);
        }
    }

    /**
     * How long subtune {@code subtune}, 0 up, plays: its seconds, a part of
     * one counted as one, as the TIME tag's are; its rate; and whether it
     * plays once or loops, and to which second it loops where that is past
     * the first row. Empty where the subtune's image is no DTX table.
     */
    static String length(byte[] sndh, int core, int subtune) {
        int table = core + Tune.getLong(sndh, core + Sndh.CORE_TABLE_AT);
        int tune = core + Tune.getLong(sndh, table + 2 + 4 * subtune);
        int rate = Tune.getWord(sndh, tune + Tune.FRAME_RATE_AT);
        int at = tune + Tune.getLong(sndh, tune + Bound.IMAGE_AT)
                + Tune.getLong(sndh, tune + Bound.TABLE_AT);
        if (at < 0 || at + 14 > sndh.length || rate == 0
                || sndh[at] != 'D' || sndh[at + 1] != 'T' || sndh[at + 2] != 'X') {
            return "";
        }
        long rows = Tune.getLong(sndh, at + 4) & 0xFFFFFFFFL;
        long repeat = Tune.getLong(sndh, at + 10) & 0xFFFFFFFFL;
        return clock((rows + rate - 1) / rate) + " at " + rate + " Hz, "
                + (repeat >= rows ? "once" : repeat == 0 ? "loops"
                : "loops to " + clock(repeat / rate));
    }

    /** {@code seconds} as minutes, a colon and two digits of seconds. */
    private static String clock(long seconds) {
        return seconds / 60 + ":" + (seconds % 60 < 10 ? "0" : "") + seconds % 60;
    }

    /**
     * A text in the ST's font, its characters as bytes: the printable
     * ASCII, and a letter the font has past it. A tab is a space, and a
     * character of neither is left out. The spaces at the end of a line,
     * and the empty lines before and after the text, are left out.
     */
    static String clean(String said) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < said.length(); i++) {
            char c = said.charAt(i);
            int mark = MARKS.indexOf(c);
            if (mark >= 0) {
                c = PLAIN.charAt(mark);
            }
            int letter = FONT.indexOf(c);
            if (c == '\n') {
                trim(out);
                out.append(c);
            } else if (c >= 0x20 && c < 0x7F) {
                out.append(c);
            } else if (letter >= 0) {
                out.append((char) (0x80 + letter));
            }
        }
        trim(out);
        int from = 0;
        int to = out.length();
        while (from < to && out.charAt(from) == '\n') {
            from++;
        }
        while (to > from && out.charAt(to - 1) == '\n') {
            to--;
        }
        return out.substring(from, to);
    }

    private static void trim(StringBuilder out) {
        int end = out.length();
        while (end > 0 && out.charAt(end - 1) == ' ') {
            end--;
        }
        out.setLength(end);
    }

    /** The characters of the texts of a program, and the subtunes of them
     *  with a note, for the report. */
    static String made(byte[] prg, List<String> notes) {
        int text = Prg.HEADER + Tune.getLong(prg, 2);
        int noted = 0;
        for (String note : notes) {
            if (!clean(note).isEmpty()) {
                noted++;
            }
        }
        int subtunes = Tune.getWord(prg, Prg.HEADER + Prg.STUB_SUBTUNES_AT);
        int from = (Tune.getWord(prg, Prg.HEADER + Prg.STUB_FLAGS_AT) & Prg.FLAG_FILL) != 0
                ? text + 2 * subtunes : Sndh.even(text);
        return Report.count(prg.length - 4 - from, "byte", "bytes") + " of text, a note for "
                + noted + " of " + Report.count(subtunes, "subtune", "subtunes");
    }
}
