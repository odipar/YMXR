package org.ymxr;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/** The texts in the tags of an SNDH file, which have only the characters $20
 *  to $7E (BINARIES.md 3.2). */
final class TagText {

    /** Pairs: the characters that a tag has for a letter with an accent or for
     *  a sign that word processors write, and all characters that become
     *  these. {@code go/internal/sndh/tagtext.go} has the same pairs. */
    private static final String[] PLAIN = {
        "A", "ÀÁÂÃÄÅĀĂĄ", "a", "àáâãäåāăą", "AE", "Æ", "ae", "æ", "C", "ÇĆĈĊČ", "c", "çćĉċč",
        "D", "ÐĎĐ", "d", "ðďđ", "E", "ÈÉÊËĒĔĖĘĚ", "e", "èéêëēĕėęě", "G", "ĜĞĠĢ", "g", "ĝğġģ",
        "H", "ĤĦ", "h", "ĥħ", "I", "ÌÍÎÏĨĪĬĮİ", "i", "ìíîïĩīĭįı", "IJ", "Ĳ", "ij", "ĳ",
        "J", "Ĵ", "j", "ĵ", "K", "Ķ", "k", "ķĸ", "L", "ĹĻĽĿŁ", "l", "ĺļľŀł", "N", "ÑŃŅŇŊ",
        "n", "ñńņňŉŋ", "O", "ÒÓÔÕÖØŌŎŐ", "o", "òóôõöøōŏő", "OE", "Œ", "oe", "œ", "R", "ŔŖŘ",
        "r", "ŕŗř", "S", "ŚŜŞŠȘ", "s", "śŝşšſș", "SS", "ẞ", "ss", "ß", "T", "ŢŤŦȚ",
        "t", "ţťŧț", "Th", "Þ", "th", "þ", "U", "ÙÚÛÜŨŪŬŮŰŲ", "u", "ùúûüũūŭůűų", "W", "Ŵ",
        "w", "ŵ", "Y", "ÝŶŸ", "y", "ýÿŷ", "Z", "ŹŻŽ", "z", "źżž", "'", "\u2018\u2019\u201a",
        "\"", "\u201c\u201d\u201e", "-", "\u2010\u2011\u2013\u2014", "...", "\u2026",
        " ", "\t\u00a0",
    };

    /** The replacement for each character in {@link #PLAIN}. */
    private static final Map<Character, String> IN_TAGS = new HashMap<>();

    static {
        for (int i = 0; i < PLAIN.length; i += 2) {
            for (char c : PLAIN[i + 1].toCharArray()) {
                IN_TAGS.put(c, PLAIN[i]);
            }
        }
    }

    private TagText() {
    }

    /** A text as a tag has it, with only the characters $20 to $7E. A letter
     *  with an accent becomes the letter without it. Any other character is
     *  left out: a title can come from the header of a dump, which can have
     *  any bytes. */
    static String clean(String text) {
        StringBuilder out = new StringBuilder();
        for (char c : text.toCharArray()) {
            if (c >= 0x20 && c < 0x7F) {
                out.append(c);
            } else {
                out.append(IN_TAGS.getOrDefault(c, ""));
            }
        }
        return out.toString();
    }

    /** A line for each text of a file with these options that the tags have in
     *  other characters (tools.md 12.1). */
    static List<String> warnings(Sndh.Options options) {
        List<String> out = new ArrayList<>();
        String title = options.title();
        String composer = options.comm();
        changed(out, "the title", title, clean(Sndh.named(title)));
        changed(out, "the composer", options.composer(), composer == null ? "" : clean(composer));
        changed(out, "the converter", options.converter(), clean(options.conv()));
        List<String> names = options.names() == null ? List.of() : options.names();
        for (int i = 0; i < names.size(); i++) {
            String name = names.get(i);
            if (!name.equals(title)) {
                changed(out, "the name of subtune " + (i + 1), name, clean(Sndh.named(name)));
            }
        }
        return out;
    }

    private static void changed(List<String> out, String what, @Nullable String asked,
                                String written) {
        if (asked == null || asked.isBlank() || asked.equals(written)) {
            return;
        }
        out.add(what + (written.isEmpty() ? " is not in the tags"
                : " in the tags is \"" + written + "\"")
                + ": a tag has only the characters $20 to $7E");
    }
}
