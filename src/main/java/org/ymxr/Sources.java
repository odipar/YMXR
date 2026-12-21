package org.ymxr;

import java.util.List;

/**
 * The sources a tune names (SPEC.md 2.2, 3.1), numbered from 1. What the
 * shape of a source sounds is YMXS's (YMXS, SPEC.md 3.2). The last row of
 * a source has bit 7 set, the marker a tick ends on, which is this
 * format's and not the structure's (SPEC.md 3.2).
 */
final class Sources {

    /** The most sources a tune names: the source column's seven bits. */
    static final int MOST = 127;

    /** Bit 7 of a source's last row. */
    static final int MARK = 0x80;

    /** One source: a column a value of the row (SPEC.md 2.2.1), each
     *  column the R values of that column in row order, and the row it
     *  repeats to, `R` where it plays once. The marker is in bit 7 of
     *  the last row of the column the target names (SPEC.md 3.2.1), other
     *  than on a source whose column fills its byte, where every row is a
     *  whole byte and the end is in the count a player keeps. */
    record Source(int kind, int data, byte[][] columns, int repeat, boolean counted) {

        /** A source the marker ends. */
        Source(int kind, int data, byte[][] columns, int repeat) {
            this(kind, data, columns, repeat, false);
        }

        /** One column, the shape a YM dump converts to. */
        static Source of(int kind, int data, byte[] rows, int repeat) {
            return new Source(kind, data, new byte[][] {rows}, repeat);
        }

        /** The rows of every column. */
        int rows() {
            return columns[0].length;
        }

        /** The values a row: C, the source's columns (SPEC.md 3.1.3). */
        int width() {
            return columns.length;
        }
    }

    private final List<Source> list;

    /** The sources of a tune, numbered 1 upward in that order. */
    Sources(List<Source> passed) {
        list = List.copyOf(passed);
    }

    /** Source `number`, 1 upward. */
    Source get(int number) {
        return list.get(number - 1);
    }

    int count() {
        return list.size();
    }

    List<Source> all() {
        return list;
    }
}
