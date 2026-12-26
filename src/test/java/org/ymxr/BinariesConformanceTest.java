package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * Tests the kit for the binaries (doc/conformance-binaries). Every file in
 * {@code files} is read as BINARIES.md 6 describes, and compared with the
 * record beside it. The manifest must agree with both, and the numbers of
 * lines in TASK.md with the records. Somebody who writes a reader from the
 * document has to produce the same records.
 */
final class BinariesConformanceTest {

    private static final Path KIT = Path.of("doc", "conformance-binaries");
    private static final Path FILES = KIT.resolve("files");
    private static final Path RECORDS = KIT.resolve("records");

    /** The files of the kit, in the order of MANIFEST.txt. */
    private static List<String> named() throws IOException {
        List<String> names = new ArrayList<>();
        for (String line : Files.readAllLines(KIT.resolve("MANIFEST.txt"))) {
            if (line.startsWith("#")) {
                continue;
            }
            String file = line.substring(line.lastIndexOf(' ') + 1);
            if (file.startsWith("files/")) {
                names.add(file.substring("files/".length()));
            }
        }
        return names;
    }

    @Test
    void everyFileOfTheKitRecordsAsTheReferenceReads() throws IOException {
        List<String> names = named();
        assertEquals(16, names.size(), "the kit is sixteen files");
        for (String name : names) {
            String record = Layout.of(Files.readAllBytes(FILES.resolve(name)));
            assertEquals(Files.readString(RECORDS.resolve(name + ".jsonl")), record,
                    "the record of " + name);
        }
    }

    @Test
    void theManifestReadsEveryFileAndEveryRecord() throws IOException {
        List<String> lines = Files.readAllLines(KIT.resolve("MANIFEST.txt"));
        assertEquals("# sha256  bytes  file", lines.get(0));
        List<String> listed = new ArrayList<>();
        for (String line : lines.subList(1, lines.size())) {
            String[] said = line.split("  ");
            assertEquals(3, said.length, line);
            Path at = KIT.resolve(said[2]);
            byte[] file = Files.readAllBytes(at);
            assertEquals(said[0], sha256(file), said[2] + "'s sha256");
            assertEquals(Integer.parseInt(said[1]), file.length, said[2] + "'s bytes");
            listed.add(said[2]);
        }
        List<String> under = new ArrayList<>();
        for (Path at : List.of(FILES, RECORDS)) {
            try (Stream<Path> found = Files.list(at)) {
                found.forEach(p -> under.add(KIT.relativize(p).toString()));
            }
        }
        under.sort(null);
        List<String> sorted = new ArrayList<>(listed);
        sorted.sort(null);
        assertEquals(sorted, under, "the manifest lists what is under the kit");
    }

    @Test
    void theTaskReadsTheLinesOfEveryRecord() throws IOException {
        String task = Files.readString(KIT.resolve("TASK.md"));
        String readme = Files.readString(KIT.resolve("README.md"));
        String sources = Files.readString(KIT.resolve("SOURCES.md"));
        var files = named();
        assertEquals(files.size(), Figures.rows(task, "file").size());
        assertEquals(files.size(), Figures.rows(sources, "File").size());
        assertEquals(files.size(), Figures.value(readme, "Binary kit", "Total", 0));
        long total = 0;
        for (String name : files) {
            String label = "`" + name + "`";
            byte[] binary = Files.readAllBytes(FILES.resolve(name));
            assertEquals(binary.length, Figures.value(sources, "File", label, 2), name);
            assertEquals(sha256(binary).substring(0, 16), Figures.row(sources, "File", label).get(3), name);
            long lines = Files.readString(RECORDS.resolve(name + ".jsonl")).lines().count();
            assertEquals(lines, Figures.value(task, "file", label, 1), name);
            total += lines;
        }
        assertEquals(total, Figures.value(readme, "Binary kit", "Total", 1));
    }

    /** The form of a record: US-ASCII, in which every line is an object
     *  without spaces and ends with a line feed. */
    @Test
    void everyRecordIsTheShapeTheDocumentDefines() throws IOException {
        for (String name : named()) {
            String record = Files.readString(RECORDS.resolve(name + ".jsonl"));
            assertTrue(record.endsWith("}\n"), name + " ends in a line feed");
            for (String line : record.lines().toList()) {
                assertTrue(line.startsWith("{") && line.endsWith("}"), name + ": " + line);
                assertEquals(-1, outsideText(line), name + ": " + line);
                for (int i = 0; i < line.length(); i++) {
                    assertTrue(line.charAt(i) < 128, name + " reads US-ASCII: " + line);
                }
            }
        }
    }

    /** The position of a space in the line that is not inside a text, or -1. */
    private static int outsideText(String line) {
        boolean inside = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '\\') {
                i++;
            } else if (c == '"') {
                inside = !inside;
            } else if (c == ' ' && !inside) {
                return i;
            }
        }
        return -1;
    }

    private static String sha256(byte[] file) {
        try {
            StringBuilder out = new StringBuilder();
            for (byte b : MessageDigest.getInstance("SHA-256").digest(file)) {
                out.append(String.format("%02x", b));
            }
            return out.toString();
        } catch (NoSuchAlgorithmException none) {
            throw new IllegalStateException(none);
        }
    }

    /** The first line of every record has the kind of its file. Together the
     *  files of the kit must have the seven kinds of the document. */
    @Test
    void theKitHasAFileOfEveryKind() throws IOException {
        List<String> kinds = new ArrayList<>();
        for (String name : named()) {
            String first = Files.readString(RECORDS.resolve(name + ".jsonl")).lines()
                    .findFirst().orElseThrow();
            String kind = first.substring(first.indexOf(':') + 2, first.indexOf("\",\"bytes"));
            if (!kinds.contains(kind)) {
                kinds.add(kind);
            }
        }
        kinds.sort(null);
        assertEquals(List.of("bank", "bound", "hostplayer", "hosttune", "multi", "program",
                "sndh"), kinds);
    }

    /** The names in a multi file are UTF-8 (0.3). Those of set.ymxr are ASCII,
     *  and those of named.ymxr have characters above $7E, which the record
     *  escapes (6.1). Both records are ASCII. */
    @Test
    void theRecordOfTheNamesIsAscii() throws IOException {
        for (String file : List.of("set.ymxr", "named.ymxr")) {
            String record = Layout.of(Files.readAllBytes(FILES.resolve(file)));
            assertTrue(record.contains(file.equals("set.ymxr") ? "\"name\":\"Circus\""
                    : "\"name\":\"Na\\u00efve\""), record);
            assertEquals(record, new String(record.getBytes(StandardCharsets.US_ASCII),
                    StandardCharsets.US_ASCII));
        }
    }
}
