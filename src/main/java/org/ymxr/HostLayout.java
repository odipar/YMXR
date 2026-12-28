package org.ymxr;

import java.util.HashMap;
import java.util.Map;

/**
 * Writes the records of the files for a host (BINARIES.md 6.6 to 6.8): the
 * host player, the host tune and the resident bank. {@link Layout} has the
 * other kinds.
 *
 * <p>The longs of a file do not have a sign, so the offsets here are of type
 * long.
 */
final class HostLayout {

    private HostLayout() {
    }

    /** Reports a host player (6.6): the three entries, the header, the core,
     *  the page area, the room and the DTX reader. */
    static void player(StringBuilder out, byte[] file) {
        Layout.entries(out, file, 0);
        out.append("{\"part\":\"header\",\"version\":").append(Tune.getWord(file, 16))
                .append(",\"workspace\":").append(Layout.unsigned(file, Host.WORK_AT))
                .append(",\"player\":").append(Layout.unsigned(file, Host.PLAYER_MEMORY_AT))
                .append("}\n");
        int core = Tune.getWord(file, Host.CORE_AT);
        long room = Layout.unsigned(file, Host.ROOM_AT);
        long size = Layout.unsigned(file, Host.ROOM_BYTES_AT);
        long reader = Layout.unsigned(file, Host.READER_AT);
        // init writes the offset of the workspace, so the line leaves it out
        long pages = Integer.toUnsignedLong(Layout.core(out, file, core, null));
        if (pages != 0) {
            part(out, file, "pages", core + pages, room - core - pages);
        }
        if (size != 0) {
            part(out, file, "room", room, size);
        }
        within(file, reader, file.length - reader);
        out.append("{\"part\":\"reader\",\"at\":").append(reader)
                .append(",\"bytes\":").append(file.length - reader)
                .append(",\"variant\":").append(file[(int) reader + Host.VARIANT_AT] & 0xFF)
                .append(",\"unit\":").append(file[(int) reader + Host.UNIT_AT] & 0xFF)
                .append("}\n");
    }

    /** Reports a host tune (6.7): the header, the near part with its claims,
     *  cuts, pitch block and sources, the list of the tables in the bank in
     *  version 2, the packed table and the transformation block. */
    static void tune(StringBuilder out, byte[] file) {
        int version = Tune.getWord(file, 4);
        boolean bank = version == Host.BANK_VERSION;
        long near = Layout.unsigned(file, Host.TUNE_NEAR_AT);
        long table = Layout.unsigned(file, Host.TUNE_TABLE_AT);
        long block = Layout.unsigned(file, Host.TUNE_TRANSFORMATIONS_AT);
        out.append("{\"part\":\"header\",\"version\":").append(version)
                .append(",\"variant\":").append(file[Host.TUNE_VARIANT_AT] & 0xFF)
                .append(",\"unit\":").append(file[Host.TUNE_UNIT_AT] & 0xFF)
                .append(",\"period\":").append(Tune.getWord(file, Host.TUNE_PERIOD_AT))
                .append(",\"workspace\":").append(Layout.unsigned(file, Host.TUNE_MEMORY_AT));
        int head = bank ? Host.TUNE_BANK_HEAD : Host.TUNE_HEAD;
        long listed = bank ? Layout.unsigned(file, Host.TUNE_LISTED_AT) : 0;
        if (bank) {
            out.append(",\"bank\":").append(Layout.unsigned(file, Host.TUNE_BANK_AT))
                    .append(",\"room\":").append(Layout.unsigned(file, Host.TUNE_ROOM_AT));
        }
        out.append("}\n");
        within(file, head, near);
        // the list has the offset in the bank for an entry of the source index
        long list = head + near;
        within(file, list, Bank.ENTRY * listed);
        Map<Long, Long> banked = new HashMap<>();
        for (int i = 0; i < listed; i++) {
            int at = (int) list + Bank.ENTRY * i;
            banked.put(Layout.unsigned(file, at), Layout.unsigned(file, at + 4));
        }
        int bound = Tune.getWord(file, head + 4);
        int sources = file[head + Tune.COUNT_AT] & 0xFF;
        out.append("{\"part\":\"near\",\"at\":").append(head)
                .append(",\"bytes\":").append(near)
                .append(",\"version\":").append(bound)
                .append(",\"rate\":").append(Tune.getWord(file, head + 6))
                .append(",\"effects\":").append(file[head + Tune.EFFECTS_AT] & 0xFF)
                .append(",\"sources\":").append(sources)
                .append(",\"stateblock\":").append(Layout.unsigned(file, head + Bound.STATE_AT));
        if (Layout.hasCuts(file, head)) {
            out.append(",\"cuts\":")
                    .append((long) head + Tune.getLong(file, head + Bound.CUTS_AT));
        }
        if (bound >= Bound.PITCH) {
            out.append(",\"pitch\":")
                    .append((long) head + Tune.getLong(file, head + Bound.PITCH_AT));
        }
        out.append("}\n");
        Layout.claims(out, file, head);
        Layout.cuts(out, file, head);
        Layout.pitch(out, file, head);
        int index = Bound.indexAt(bound);
        for (int i = 0; i < sources; i++) {
            int entry = index + 4 * i;
            Long at = banked.get((long) entry);
            out.append("{\"part\":\"source\",\"number\":").append(i + 1);
            if (at != null) {
                out.append(",\"bank\":").append(at);
            } else {
                out.append(",\"at\":").append((long) head
                        + (Tune.getLong(file, head + entry) & ~Tune.COUNTED));
            }
            out.append("}\n");
        }
        if (bank) {
            out.append("{\"part\":\"list\",\"at\":").append(list)
                    .append(",\"count\":").append(listed)
                    .append(",\"bytes\":").append(Bank.ENTRY * listed).append("}\n");
        }
        part(out, file, "packed", table, (block != 0 ? block : file.length) - table);
        if (block != 0) {
            out.append("{\"part\":\"transformations\",\"at\":").append(block)
                    .append(",\"count\":").append(Tune.getWord(file, (int) block))
                    .append(",\"bytes\":").append(file.length - block).append("}\n");
        }
    }

    /** Reports a resident bank (6.8): the header, and a line for each
     *  table. */
    static void bank(StringBuilder out, byte[] file) {
        int tables = Tune.getWord(file, Bank.TABLES_AT);
        out.append("{\"part\":\"header\",\"version\":").append(Tune.getWord(file, 4))
                .append(",\"tables\":").append(tables)
                .append(",\"id\":").append(Layout.unsigned(file, Bank.ID_AT)).append("}\n");
        int at = Bank.HEAD;
        for (int i = 0; i < tables; i++) {
            long rows = Layout.unsigned(file, at + 4);
            int columns = Tune.getWord(file, at + 8);
            long size = Bank.bytes(rows, columns);
            within(file, at, size);
            out.append("{\"part\":\"table\",\"number\":").append(i + 1)
                    .append(",\"at\":").append(at)
                    .append(",\"bytes\":").append(size)
                    .append(",\"rows\":").append(rows)
                    .append(",\"columns\":").append(columns).append("}\n");
            at += (int) size;
        }
    }

    /** Reports a part of a file for a host: its name, where it is, and its
     *  size. */
    private static void part(StringBuilder out, byte[] file, String name, long at, long size) {
        within(file, at, size);
        out.append("{\"part\":\"").append(name).append("\",\"at\":").append(at)
                .append(",\"bytes\":").append(size).append("}\n");
    }

    /** Checks that the file has the part with {@code size} bytes from {@code
     *  at} on. If it does not, the tool reports the error of tools.md 9.7. */
    private static void within(byte[] file, long at, long size) {
        if (at < 0 || size < 0 || at + size > file.length) {
            throw new ArrayIndexOutOfBoundsException();
        }
    }
}
