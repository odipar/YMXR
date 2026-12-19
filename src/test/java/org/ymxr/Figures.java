package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Arrays;
import java.util.List;

/** Read one data row by the first cell of its header and its row label. */
final class Figures {
    private Figures() {}

    static List<String> row(String text, String header, String label) {
        List<String> found = null;
        int width = 0;
        String[] lines = text.split("\\R");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (line.length() < 2 || !line.startsWith("|") || !line.endsWith("|")) {
                width = 0;
                continue;
            }
            String[] cells = line.substring(1, line.length() - 1).split("\\|", -1);
            if (width == 0) {
                if (cells[0].strip().equals(header) && i + 1 < lines.length
                        && lines[i + 1].matches("\\|(?:\\s*:?-+:?\\s*\\|)+")) {
                    width = cells.length;
                    String separator = lines[i + 1];
                    assertEquals(width, separator.chars().filter(c -> c == '|').count() - 1, line);
                    i++;
                }
            } else if (cells[0].strip().equals(label)) {
                assertEquals(width, cells.length, line);
                assertNull(found, "Duplicate row " + header + " / " + label);
                found = Arrays.stream(cells).skip(1).map(String::strip).toList();
            }
        }
        assertNotNull(found, "Missing row " + header + " / " + label);
        return found;
    }

    static long value(String text, String header, String label, int column) {
        return Long.parseLong(row(text, header, label).get(column).replace(",", ""));
    }
}
