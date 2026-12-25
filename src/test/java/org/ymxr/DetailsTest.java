package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.ymxr.Details.Credits;

/** Tests the details of the subtunes in a program (BINARIES.md 4.13). */
class DetailsTest {

    private static byte[] tune(String name) throws IOException {
        return Files.readAllBytes(Path.of("doc", "conformance", "tunes", name + ".ymxr"));
    }

    /** The texts of the details in a program, which are found with the longs
     *  at their start. */
    private static List<String> texts(byte[] prg) {
        int subtunes = Tune.getWord(prg, Prg.HEADER + Prg.STUB_SUBTUNES_AT);
        int at = Prg.HEADER + Tune.getLong(prg, 2);
        if ((Tune.getWord(prg, Prg.HEADER + Prg.STUB_FLAGS_AT) & Prg.FLAG_FILL) != 0) {
            at += 2 * subtunes;
        }
        at += at % 2;
        List<String> texts = new ArrayList<>();
        for (int i = 0; i < subtunes; i++) {
            int from = at + Tune.getLong(prg, at + 4 * i);
            int to = from;
            while (prg[to] != 0) {
                to++;
            }
            texts.add(new String(prg, from, to - from, StandardCharsets.ISO_8859_1));
        }
        return texts;
    }

    private static byte[] sndh(String... names) throws IOException {
        List<byte[]> files = new ArrayList<>();
        for (String name : names) {
            files.add(tune(name));
        }
        return Sndh.of(files, new Sndh.Options("A set", "Somebody", null, false, false));
    }

    @Test
    void theDetailsFollowTheDataAndEveryOtherByteIsAsItWas() throws IOException {
        byte[] sndh = sndh("chambers", "plays-once");
        byte[] plain = Prg.of(sndh, 0);
        byte[] prg = Details.under(plain, sndh, List.of(new Credits("", "Somebody", ""),
                new Credits("", "", "A tracker")), List.of("One\n\nmore"));
        List<String> texts = texts(prg);
        assertEquals(2, texts.size());
        assertEquals("\1Composer: \1Somebody", texts.get(0).lines().toList().get(0));
        assertEquals(List.of("", "One", "", "more"),
                texts.get(0).lines().toList().subList(2, 6));
        assertEquals("\1Writer:   \1A tracker", texts.get(1).lines().toList().get(0));
        assertEquals(2, texts.get(1).lines().count(), "a subtune without a note");
        assertEquals(prg.length, Prg.HEADER + Tune.getLong(prg, 2)
                + Tune.getLong(prg, Prg.PRG_DATA_AT) + 4);
        assertEquals(0, prg.length % 2);
        assertEquals(0, Tune.getLong(prg, prg.length - 4), "the relocation table");
        byte[] same = Arrays.copyOf(prg, plain.length - 4);
        Tune.putWord(same, Prg.HEADER + Prg.STUB_FLAGS_AT,
                Tune.getWord(same, Prg.HEADER + Prg.STUB_FLAGS_AT) - Prg.FLAG_DETAILS);
        Tune.putLong(same, Prg.PRG_DATA_AT, 0);
        assertArrayEquals(Arrays.copyOf(plain, plain.length - 4), same);
    }

    /** An SNDH file with an odd length is followed by a zero byte, so that
     *  the longs are at an even address. */
    @Test
    void theLongsAreAtAnEvenAddress() throws IOException {
        byte[] even = sndh("chambers");
        byte[] sndh = Arrays.copyOf(even, even.length + 1);
        byte[] plain = Prg.of(sndh, 0);
        byte[] prg = Details.under(plain, sndh, List.of(new Credits("", "", "")),
                List.of("odd"));
        assertEquals(1, plain.length % 2);
        assertEquals(0, prg.length % 2);
        assertEquals("odd", texts(prg).get(0).lines().toList().getLast());
        assertEquals(4, Tune.getLong(prg, plain.length - 4 + 1), "the first long");
    }

    @Test
    void moreNotesThanSubtunesAreAnError() throws IOException {
        byte[] sndh = sndh("chambers");
        byte[] prg = Prg.of(sndh, 0);
        assertEquals("2 notes for 1 subtune", assertThrows(IllegalArgumentException.class,
                () -> Details.under(prg, sndh, List.of(new Credits("", "", "")),
                        List.of("", ""))).getMessage());
    }

    /** The length follows from the table: its rows at the rate of the tune,
     *  rounded up to a second, and the time of the row to which it repeats.
     */
    @Test
    void theLengthIsThatOfTheTable() throws IOException {
        for (String name : List.of("chambers", "plays-once", "circus")) {
            byte[] sndh = sndh(name);
            int core = Tune.getLong(Prg.of(sndh, 0), Prg.HEADER + Prg.STUB_CORE_AT);
            byte[] tune = tune(name);
            int table = Tune.getLong(tune, 12);
            assertEquals("DTX", new String(tune, table, 3, StandardCharsets.ISO_8859_1), name);
            int rows = Tune.getLong(tune, table + 4);
            int repeat = Tune.getLong(tune, table + 10);
            int rate = Tune.getWord(tune, Tune.FRAME_RATE_AT);
            int seconds = (rows + rate - 1) / rate;
            assertEquals(String.format(Locale.ROOT, "%d:%02d at %d Hz, %s", seconds / 60,
                    seconds % 60,
                    rate, repeat == rows ? "once" : repeat == 0 ? "loops"
                    : String.format(Locale.ROOT, "loops to %d:%02d", repeat / rate / 60,
                    repeat / rate % 60)), Details.length(sndh, core, 0), name);
        }
    }

    /** A text uses the font of the ST: its letters that are not ASCII are $80
     *  to $BF, and a character that the font lacks becomes a plain one or is
     *  left out. */
    @Test
    void aTextIsInTheLettersOfTheFont() {
        assertEquals("Zo\u0089", Details.clean("Zo\u00eb"));
        assertEquals("\u0080\u0081\u00bf", Details.clean("\u00c7\u00fc\u2122"));
        assertEquals("'a' \"b\" - c", Details.clean("\u2018a\u2019 \u201cb\u201d \u2013\tc"));
        assertEquals("ab", Details.clean("a\u2603\r\1b"));
        assertEquals("a\n\n  b", Details.clean("\n \na  \n\n  b \n\n"));
        assertEquals("", Details.clean(" \n "));
    }

    @Test
    void aBlankFieldHasNoRow() {
        assertEquals("", Details.text(new Credits(" ", " ", ""), "", " "));
        assertEquals("One", Details.text(new Credits("", "", ""), "", "One"));
        assertEquals("\1Length:   \0010:01", Details.text(new Credits("", "", ""), "0:01", ""));
    }

    /** The author comes first, and the four values are in one column. If the
     *  author is the same as the composer, the row is left out. */
    @Test
    void theAuthorComesFirstWhereItDiffersFromTheComposer() {
        assertEquals(String.join("\n", "\1Author:   \1Steen", "\1Composer: \1Sandor",
                        "\1Writer:   \1RhYMe", "\1Length:   \0011:22 at 50 Hz, once", "", "A note"),
                Details.text(new Credits("Steen", "Sandor", "RhYMe"), "1:22 at 50 Hz, once",
                        "A note"));
        assertEquals("\1Composer: \1Steen", Details.text(new Credits("Steen ", "Steen", ""),
                "", ""));
        assertEquals("\1Author:   \1Steen", Details.text(new Credits("Steen", "", ""), "", ""));
    }
}
