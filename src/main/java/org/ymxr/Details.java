package org.ymxr;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * The details of the subtunes of a program (doc/BINARIES.md 4.13). The stub
 * prints those of a subtune when it starts: the author, the composer, the
 * writer, the length and the notes. They are one text for each subtune, at
 * the end of the data of the program, before its relocation table.
 */
final class Details {

    /** The flag for a note. The first {@code -noteTEXT} is for the first
     *  subtune, the second for the next, and so on. */
    static final String[] NOTES = {"-note"};

    /** Who made a subtune, who composed it, and with what it was written.
     *  Each is empty if the input does not have it. */
    record Credits(String author, String composer, String writer) {
    }

    /** The byte before and after a label. The stub prints a label in colour
     *  1, and indents the other rows of its paragraph to the column after it.
     */
    static final char LABEL = 1;

    /** The width of a label with its spaces. It is the same for all four, so
     *  that their values are below each other. */
    private static final int LABEL_WIDE = 10;

    /** The characters $80 to $BF of the font of the ST. */
    private static final String FONT = "ÇüéâäàåçêëèïîìÄÅÉæÆôöòûùÿÖÜ¢£¥ßƒ"
            + "áíóúñÑªº¿⌐¬½¼¡«»ãõØøœŒÀÃÕ¨´†¶©®™";

    /** The characters that word processors write but the font of the ST
     *  lacks. {@link #clean} replaces each by one that it has. */
    private static final String MARKS = "\u2018\u2019\u201c\u201d\u2013\u2014\t\u00a0";
    private static final String PLAIN = "''\"\"--  ";

    private Details() {
    }

    /** The notes in the flags, one for each subtune in order. */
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
     * The program with the details of each subtune added (BINARIES.md 4.13):
     * for each subtune the offset of its text from the first of these
     * offsets, a long, and then the texts, each ended by a zero byte. A zero
     * byte comes before or after them if that is needed for an even address.
     *
     * @param prg the program, in which the size of the ring (G) is already
     *     filled in
     * @param sndh the SNDH file in it
     * @param credits the credits of each subtune
     * @param notes the notes, at most one for each subtune
     * @throws IllegalArgumentException if there are more notes than subtunes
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

    /** The text of a subtune: a row for each of the four values that the
     *  input has, an empty row, and the note. The author is left out if it is
     *  the same as the composer. */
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
     * How long subtune {@code subtune} plays, counted from 0: its length in
     * seconds, rounded up as in the TIME tag, its rate, and whether it plays
     * once or loops. If it does not loop to its first row, the text also has
     * the second to which it loops. The result is empty if the image of the
     * subtune is not a DTX table.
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

    /** {@code seconds} as minutes, a colon and two digits for the seconds. */
    private static String clock(long seconds) {
        return seconds / 60 + ":" + (seconds % 60 < 10 ? "0" : "") + seconds % 60;
    }

    /**
     * A text in the font of the ST, with its characters as bytes. It keeps
     * the printable ASCII characters and the letters that the font has after
     * them. A tab becomes a space, and other characters are left out. Spaces
     * at the end of a line and empty lines before and after the text are left
     * out too.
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

    /** The number of characters in the details of a program and the number of
     *  subtunes with a note, for the report. */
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
