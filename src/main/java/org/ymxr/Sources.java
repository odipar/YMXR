package org.ymxr;

import java.util.List;

/**
 * The sources of a tune, with numbers from 1 (SPEC.md 2.2, 3.1). What a
 * source sounds like is part of YMXS (YMXS, SPEC.md 3.2). The marker, bit 7
 * of the last row, with which a tick finds the end of the source, is only
 * part of this format (SPEC.md 3.2).
 */
final class Sources {

    /** The highest number of sources in a tune, since the source column has
     *  seven bits for it. */
    static final int MOST = 127;

    /** The marker, bit 7 of the last row of a source. */
    static final int MARK = 0x80;

    /** A source, with its values in columns (SPEC.md 2.2.1). {@code repeat}
     *  is the row to which it repeats, or the number of rows if it plays
     *  once. The marker is bit 7 of the last row, in the column that the
     *  target selects (SPEC.md 3.2.1). A counted source does not have one,
     *  because its values use all eight bits. There the player counts the
     *  rows. */
    record Source(int kind, int data, byte[][] columns, int repeat, boolean counted) {

        /** A source with a marker. */
        Source(int kind, int data, byte[][] columns, int repeat) {
            this(kind, data, columns, repeat, false);
        }

        /** A source with one column, as made from a YM dump. */
        static Source of(int kind, int data, byte[] rows, int repeat) {
            return new Source(kind, data, new byte[][] {rows}, repeat);
        }

        /** The number of rows. */
        int rows() {
            return columns[0].length;
        }

        /** The number of columns, which is the number of values in a row
         *  (SPEC.md 3.1.3). */
        int width() {
            return columns.length;
        }
    }

    private final List<Source> list;

    /** The sources of a tune, with numbers from 1 in this order. */
    Sources(List<Source> passed) {
        list = List.copyOf(passed);
    }

    /** The source with this number, from 1. */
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
