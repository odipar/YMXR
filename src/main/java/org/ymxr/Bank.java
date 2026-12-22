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
 * The resident bank of a host player (issue 543, BINARIES.md 7.7). It is a
 * file with the source tables that several tunes of a game share. The host
 * loads it once, and passes its address to init in d3.l.
 *
 * <pre>
 *  the bank         bytes  what it is
 *  0                4      YMXI
 *  4                2      the version, 1
 *  6                2      the number of tables
 *  8                4      the id, the CRC-32 of the tables
 *  12               ..     the DTX1 tables, each on a long
 * </pre>
 *
 * A host tune with tables in the bank has version 2 ({@link Host}). Its
 * header has three more longs, and after the near part comes a list:
 *
 * <pre>
 *  28               4      the id of its bank
 *  32               4      the size of the near part together with the
 *                          tune's tables in the bank
 *  36               4      the number of entries in the list
 *  40               ..     the near part, then the list
 * </pre>
 *
 * The list has two longs for each table in the bank: the offset of its entry
 * of the source index in the near part, and the offset of the table in the
 * bank. In the file such an index entry is 0, or only has bit 31 if the
 * source is counted. Init writes the offset of the table to the other bits.
 */
final class Bank {

    private static final byte[] MAGIC = {'Y', 'M', 'X', 'I'};
    private static final int VERSION = 1;
    static final int TABLES_AT = 6;
    static final int ID_AT = 8;
    static final int HEAD = 12;

    /** The size of an entry in the list of a host tune. */
    static final int ENTRY = 8;

    /** The default N of {@code -bankN}, and its lowest value: a table is in
     *  the bank if at least this number of tunes use it. */
    static final int LEAST = 2;

    /** The flag of {@code ymxr-sndh} for a resident bank. {@code -bankN}
     *  writes the source tables that N or more of the tunes use. */
    static final String[] FLAG = {"-bank"};

    /** The flag {@code -useFILE}, in which FILE is the bank for a host player
     *  or a host tune. */
    static final String[] USE = {"-use"};

    private final int id;
    private final Map<String, Integer> at;

    private Bank(int id, Map<String, Integer> at) {
        this.id = id;
        this.at = at;
    }

    /** The CRC-32 of the tables. A host tune with tables in this bank has the
     *  same id. */
    int id() {
        return id;
    }

    /** The file of a bank, and the figures for the report: the number of
     *  tables in the bank and their bytes, the same for the tables that remain
     *  in the tunes, and the bytes of all tables in tunes without a bank. */
    record Made(byte[] file, int tables, int bytes, int left, int leftBytes, int before) {
    }

    /**
     * The N of {@code -bankN}, or {@link #LEAST} if the flag has no N. It is
     * 0 if the call does not have the flag. A bank only has source tables, so
     * any other flag in the same call is an error.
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
                    least = Numbers.whole(n);
                } catch (NumberFormatException wrong) {
                    // least is still 0, which is an error below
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

    /** The bank in FILE of {@code -useFILE}, or null without the flag.
     *  {@code host} is true if the call has {@code -host}. Without that the
     *  flag is an error, since only a host player and a host tune can use a
     *  bank. */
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

    /** The bank that {@code ymxr-sndh -bank} writes, and its report. */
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

    /** The bytes of a table as a string, which can be the key of a map. */
    private static String key(byte[] table) {
        return new String(table, StandardCharsets.ISO_8859_1);
    }

    /** The DTX1 tables of a near part, each with its padding up to the next
     *  long. */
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
     * The bank for these tune files. It has each source table that {@code
     * least} or more of them use, in the order of first use. A tune that has a
     * table twice counts once for it.
     *
     * @throws IllegalArgumentException if there is only one tune, if a tune
     *     file cannot be read, or if the bank would be empty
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
     * The bank in a file.
     *
     * @throws IllegalArgumentException if the file is not a bank, or if its
     *     tables do not match its id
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
            long end = at + 16L;
            if (end <= file.length) {
                end = at + bytes(Integer.toUnsignedLong(Tune.getLong(file, at + 4)),
                        Tune.getWord(file, at + 8));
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

    /** The size of a DTX1 table in the bank, with its padding: a header of 16
     *  bytes and then the columns, each on a word. */
    static long bytes(long rows, int columns) {
        return 16 + columns * (rows + 1 & ~1L) + 3 & ~3L;
    }

    /** Whether at least one of these bound tunes has a table that is in the
     *  bank. */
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

    /** A near part without the tables that are in the bank, and the list for
     *  those tables. */
    record Split(byte[] near, byte[] listed) {
    }

    /** Removes the tables that are in the bank from a near part, and makes the
     *  list for them. */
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
