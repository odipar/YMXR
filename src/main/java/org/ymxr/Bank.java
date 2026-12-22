package org.ymxr;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.CRC32;
import org.jspecify.annotations.Nullable;
import org.ymxs.tool.Tool;

/**
 * The resident bank of a host player (issue 543): the source tables that
 * several tunes of a game share, in a file the host loads once. Init reads
 * its address in d3.l.
 *
 * <pre>
 *  the bank         bytes  what it is
 *  0                4      YMXI
 *  4                2      the version, 1
 *  6                2      the tables
 *  8                4      the id, the CRC-32 of the tables
 *  12               ..     the DTX1 tables, each on a long
 * </pre>
 *
 * A host tune with tables in the bank has version 2 ({@link Host}). Its
 * header has three more longs, and a list follows the near part:
 *
 * <pre>
 *  28               4      the id of its bank
 *  32               4      the near part's bytes with its bank tables
 *  36               4      the entries of the list
 *  40               ..     the near part, whose index has bit 31 alone in
 *                          the entry of a bank table, then the list: a
 *                          long for where that entry is in the near part,
 *                          and one for the table's offset in the bank
 * </pre>
 */
final class Bank {

    private static final byte[] MAGIC = {'Y', 'M', 'X', 'I'};
    private static final int VERSION = 1;
    private static final int TABLES_AT = 6;
    private static final int ID_AT = 8;
    private static final int HEAD = 12;

    /** The bytes of an entry of a host tune's list. */
    static final int ENTRY = 8;

    /** The fewest tunes that share a table of the bank, where the call
     *  names no count. */
    static final int LEAST = 2;

    /** The flag of {@code ymxr-sndh} that writes a bank, {@code -bankN}
     *  for the source tables that N tunes or more use. */
    static final String[] FLAG = {"-bank"};

    /** The flag that names the bank of a host player or a host tune,
     *  {@code -useFILE}. */
    static final String[] USE = {"-use"};

    private final int id;
    private final Map<String, Integer> at;

    private Bank(int id, Map<String, Integer> at) {
        this.id = id;
        this.at = at;
    }

    /** The CRC-32 of the tables, which a host tune of this bank has. */
    int id() {
        return id;
    }

    /** A bank as written, and what the report has of it: the tables and
     *  bytes in the bank, those left in the tunes, and those of the tunes
     *  without a bank. */
    record Made(byte[] file, int tables, int bytes, int left, int leftBytes, int before) {
    }

    /**
     * The count of {@code -bankN}, {@link #LEAST} where N is absent, and 0
     * where the call has no such flag. The bank has the source tables
     * alone, so every other flag is wrong beside it.
     */
    static int least(Tool tool, List<String> flags) {
        int least = 0;
        for (String flag : flags) {
            if (!flag.startsWith(FLAG[0])) {
                continue;
            }
            least = LEAST;
            String n = flag.substring(FLAG[0].length());
            if (!n.isEmpty()) {
                least = 0;
                try {
                    least = Integer.parseInt(n);
                } catch (NumberFormatException wrong) {
                    // under LEAST, the error below
                }
                if (least < LEAST) {
                    throw tool.usage("-bank reads a number of tunes, " + LEAST + " or more: "
                            + flag);
                }
            }
        }
        if (least > 0 && flags.size() > 1) {
            throw tool.usage("-bank writes the source tables that tunes share, and reads no"
                    + " other flag");
        }
        return least;
    }

    /** The bank {@code -useFILE} names, null without the flag. Only a host
     *  player and a host tune have one. */
    static @Nullable Bank used(Tool tool, List<String> flags, boolean host) {
        @Nullable Bank bank = null;
        for (String flag : flags) {
            if (!flag.startsWith(USE[0])) {
                continue;
            }
            String name = flag.substring(USE[0].length());
            if (name.isEmpty()) {
                throw tool.usage("-use names the file of a bank: -useGAME.YMI");
            }
            if (!host) {
                throw tool.usage("a bank is for a host player and its tunes: -use needs -host");
            }
            byte[] file;
            try {
                file = Files.readAllBytes(Path.of(name));
            } catch (java.io.IOException failed) {
                throw tool.wrong(Tool.FAILED, "cannot read " + name + ": "
                        + failed.getMessage());
            }
            try {
                bank = read(file);
            } catch (IllegalArgumentException wrong) {
                throw tool.wrong(Tool.WRONG, name + ": " + wrong.getMessage());
            }
        }
        return bank;
    }

    /** The bank {@code ymxr-sndh -bank} writes, and its report. */
    static byte[] made(Tool tool, List<byte[]> tunes, int least, Report report) {
        Made bank;
        try {
            bank = of(tunes, least);
        } catch (IllegalArgumentException wrong) {
            throw tool.wrong(Tool.WRONG, String.valueOf(wrong.getMessage()));
        }
        if (report.says()) {
            report.say("a resident bank of the source tables that " + least
                    + " tunes or more use");
            report.row("the bank", Report.count(bank.tables(), "table", "tables") + ", "
                    + Report.count(bank.bytes(), "byte", "bytes"));
            report.row("left in the tunes", Report.count(bank.left(), "table", "tables") + ", "
                    + Report.count(bank.leftBytes(), "byte", "bytes"));
            report.row("without a bank", Report.count(bank.before(), "byte", "bytes")
                    + " in the tunes");
        }
        return bank.file();
    }

    /** The bytes of a table as a key of a map. */
    private static String key(byte[] table) {
        return new String(table, StandardCharsets.ISO_8859_1);
    }

    /** The DTX1 tables of a near part, each with its padding to a long. */
    private static List<byte[]> tables(byte[] near) {
        int index = Bound.indexAt(Tune.getWord(near, 4));
        int count = near[Tune.COUNT_AT];
        List<byte[]> tables = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            int from = Tune.getLong(near, index + 4 * i) & ~Tune.COUNTED;
            int to = i + 1 < count ? Tune.getLong(near, index + 4 * (i + 1)) & ~Tune.COUNTED
                    : near.length;
            tables.add(Arrays.copyOfRange(near, from, to));
        }
        return tables;
    }

    /**
     * The bank of these tune files: each source table that {@code least}
     * of them use or more, in first-use order. A tune counts once for a
     * table.
     *
     * @throws IllegalArgumentException for one tune, an unreadable tune
     *     file, or tunes that share no table
     */
    static Made of(List<byte[]> tuneFiles, int least) {
        if (tuneFiles.size() < 2) {
            throw new IllegalArgumentException("a bank has the source tables that tunes share:"
                    + " name two tunes or more");
        }
        Map<String, Integer> uses = new LinkedHashMap<>();
        List<byte[]> each = new ArrayList<>();
        int before = 0;
        for (int i = 0; i < tuneFiles.size(); i++) {
            byte[] near;
            try {
                near = Bound.near(tuneFiles.get(i), 0, Claims.NONE);
            } catch (IllegalArgumentException wrong) {
                throw new IllegalArgumentException("tune " + (i + 1) + ": "
                        + wrong.getMessage(), wrong);
            }
            Set<String> seen = new HashSet<>();
            for (byte[] table : tables(near)) {
                each.add(table);
                before += table.length;
                if (seen.add(key(table))) {
                    uses.merge(key(table), 1, Integer::sum);
                }
            }
        }
        int tables = 0;
        int bytes = 0;
        for (Map.Entry<String, Integer> one : uses.entrySet()) {
            if (one.getValue() >= least) {
                tables++;
                bytes += one.getKey().length();
            }
        }
        if (tables == 0) {
            throw new IllegalArgumentException("every source table is in fewer than " + least
                    + " of the tunes, so the bank has none");
        }
        byte[] file = new byte[HEAD + bytes];
        int at = HEAD;
        for (Map.Entry<String, Integer> one : uses.entrySet()) {
            if (one.getValue() >= least) {
                byte[] table = one.getKey().getBytes(StandardCharsets.ISO_8859_1);
                System.arraycopy(table, 0, file, at, table.length);
                at += table.length;
            }
        }
        int left = 0;
        int leftBytes = 0;
        for (byte[] table : each) {
            if (uses.getOrDefault(key(table), 0) < least) {
                left++;
                leftBytes += table.length;
            }
        }
        System.arraycopy(MAGIC, 0, file, 0, MAGIC.length);
        Tune.putWord(file, 4, VERSION);
        Tune.putWord(file, TABLES_AT, tables);
        Tune.putLong(file, ID_AT, sum(file));
        return new Made(file, tables, bytes, left, leftBytes, before);
    }

    /** The CRC-32 of the tables of a bank. */
    private static int sum(byte[] file) {
        CRC32 sum = new CRC32();
        sum.update(file, HEAD, file.length - HEAD);
        return (int) sum.getValue();
    }

    /**
     * The bank of a file.
     *
     * @throws IllegalArgumentException where it is not a bank, or its
     *     tables are not those of its id
     */
    static Bank read(byte[] file) {
        if (file.length < HEAD || !Arrays.equals(MAGIC, Arrays.copyOf(file, MAGIC.length))) {
            throw new IllegalArgumentException("not a YMXI file, which ymxr-sndh -bank writes");
        }
        if (Tune.getWord(file, 4) != VERSION) {
            throw new IllegalArgumentException("version " + Tune.getWord(file, 4)
                    + " of a bank is not " + VERSION);
        }
        int id = Tune.getLong(file, ID_AT);
        if (id != sum(file)) {
            throw new IllegalArgumentException("the tables of the bank do not match its id");
        }
        Map<String, Integer> tables = new HashMap<>();
        int at = HEAD;
        for (int i = 0; i < Tune.getWord(file, TABLES_AT); i++) {
            // a DTX1 table: its header, then its columns, each on a word
            long end = at + 16L;
            if (end <= file.length) {
                long rows = Integer.toUnsignedLong(Tune.getLong(file, at + 4));
                end += Tune.getWord(file, at + 8) * (rows + 1 & ~1L) + 3 & ~3L;
            }
            if (end > file.length) {
                throw new IllegalArgumentException("table " + (i + 1)
                        + " of the bank is outside the file");
            }
            tables.put(key(Arrays.copyOfRange(file, at, (int) end)), at);
            at = (int) end;
        }
        return new Bank(id, tables);
    }

    /** Whether a tune of these bound tunes has a table of the bank. */
    boolean uses(List<byte[]> tunes) {
        for (byte[] tune : tunes) {
            for (byte[] table : tables(tune)) {
                if (at.containsKey(key(table))) {
                    return true;
                }
            }
        }
        return false;
    }

    /** A near part without the tables the bank has, and the list of its
     *  entries that have one there. */
    record Split(byte[] near, byte[] listed) {
    }

    /** The near part split into the tables of the tune and those of the
     *  bank. */
    Split split(byte[] near) {
        int index = Bound.indexAt(Tune.getWord(near, 4));
        List<byte[]> tables = tables(near);
        int here = tables.isEmpty() ? near.length
                : Tune.getLong(near, index) & ~Tune.COUNTED;
        byte[] left = near.clone();
        byte[] listed = new byte[ENTRY * tables.size()];
        int entries = 0;
        for (int i = 0; i < tables.size(); i++) {
            byte[] table = tables.get(i);
            int entry = index + 4 * i;
            int counted = Tune.getLong(near, entry) & Tune.COUNTED;
            Integer where = at.get(key(table));
            if (where != null) {
                Tune.putLong(left, entry, counted);
                Tune.putLong(listed, ENTRY * entries, entry);
                Tune.putLong(listed, ENTRY * entries + 4, where);
                entries++;
                continue;
            }
            Tune.putLong(left, entry, counted | here);
            System.arraycopy(table, 0, left, here, table.length);
            here += table.length;
        }
        return new Split(Arrays.copyOf(left, here), Arrays.copyOf(listed, ENTRY * entries));
    }
}
