package org.ymxr;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.dtx.Table;

/**
 * The list of the pages that a tune needs for its mappings (SPEC.md 3.4.4). A
 * page is a table of 256 bytes, in which the handler looks up a value. It is
 * for one transformation, in one form, on one effect.
 *
 * <p>A bound tune has the list after its transformation block
 * (doc/BINARIES.md 1.2): the tag YP, a count, and for each page its effect,
 * its form and its transformation, a byte each.
 *
 * <p>The rows are read in the order in which a player reads them. The loop is
 * read again and again, until every effect is at the repeat row in a state
 * that it had there before. The state of an effect has its target, its
 * mapping, whether a source runs on it, and the forms of the handlers that its
 * timer can run. A deferred start adds its form to those before it, since the
 * tick in which it happens is not in the rows.
 */
final class Pages {

    /** The form of a page, which is the place of the entry for the value k
     *  (SPEC.md 3.4.4). In this one it is at k. In {@link #MARKED}, for a
     *  column with a marker, it is at k, and for k up to 127 at k + 128 with
     *  bit 7 set. In {@link #PORTS}, for a counted source on setR7, it is for
     *  k up to 63 at k + 192 with bits 7 and 6 set. */
    static final int PLAIN = 0;
    static final int MARKED = 1;
    static final int PORTS = 2;

    /** The highest number of pages in a list, since its count is a byte. */
    static final int MOST = 255;

    /** The two bytes at the start of a list, by which it is found after the
     *  transformation block. */
    static final byte[] TAG = {'Y', 'P'};

    /** Targets for which the form of a page is different: setNoiseA is the
     *  first target with two columns where the mapped value does not have the
     *  marker, and setBuzzer is the only one with three where it does
     *  (SPEC.md 1.10.1, 2.1). */
    private static final int NOISE = 22;
    private static final int BUZZER = 21;

    /** setR7, on which a counted source writes the bits of the ports
     *  (2.1.5). */
    private static final int MIXER = 7;

    private Pages() {
    }

    /** The state of an effect while the rows are read. */
    private static final class Effect {
        int target;
        int mapping;
        boolean running;
        Set<Integer> forms = new TreeSet<>();

        List<Integer> state() {
            List<Integer> state = new ArrayList<>(List.of(target, mapping, running ? 1 : 0));
            state.addAll(forms);
            return state;
        }
    }

    /** The list for a tune file, which is empty without mapping columns. */
    static byte[] of(TuneFile tune) {
        return of(tune, 0);
    }

    /** The same, for a player in which these effects have a handler for each
     *  row of a short loop ({@link Loops#effects}). Such a short loop does not
     *  need a page. */
    static byte[] of(TuneFile tune, int loops) {
        if (!Columns.maps(tune.effects())) {
            return new byte[0];
        }
        List<LinkedHashSet<Integer>> pages = new ArrayList<>();
        Effect[] effects = new Effect[4];
        for (int i = 0; i < 4; i++) {
            pages.add(new LinkedHashSet<>());
            effects[i] = new Effect();
        }
        Table table = tune.table();
        byte[][] columns = new byte[Columns.MAPPED][];
        for (int c = Columns.EFFECT; c < Columns.MAPPED; c++) {
            columns[c] = table.column(c);
        }
        // the mapping columns are 30 to 33 in every table that has them
        // (SPEC.md 3.3.5)
        for (int row = 0; row < table.rows(); row++) {
            play(tune, columns, row, effects, loops, pages);
        }
        // the loop, until every effect is at the repeat row in a state that
        // it had there before
        Set<List<List<Integer>>> seen = new HashSet<>();
        while (table.repeat() < table.rows()) {
            List<List<Integer>> state = new ArrayList<>();
            for (Effect one : effects) {
                state.add(one.state());
            }
            if (!seen.add(state)) {
                break;
            }
            for (int row = table.repeat(); row < table.rows(); row++) {
                play(tune, columns, row, effects, loops, pages);
            }
        }
        // The list keeps a place for each later effect that needs a page. An
        // effect without a page in the list has no fallback pages (BINARIES.md
        // 1.1, 5.6).
        int later = (int) pages.stream().filter(one -> !one.isEmpty()).count();
        List<Integer> listed = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            later -= pages.get(i).isEmpty() ? 0 : 1;
            for (int key : pages.get(i)) {
                if (listed.size() / 3 < MOST - later) {
                    listed.add(i);
                    listed.add(key & 0xFF);
                    listed.add(key >> 8);
                }
            }
        }
        byte[] list = new byte[TAG.length + 1 + listed.size()];
        System.arraycopy(TAG, 0, list, 0, TAG.length);
        list[TAG.length] = (byte) (listed.size() / 3);
        for (int k = 0; k < listed.size(); k++) {
            list[TAG.length + 1 + k] = listed.get(k).byteValue();
        }
        return list;
    }

    /** Reads the columns of each effect in one row (SPEC.md 4.3, 1.10.2). */
    private static void play(TuneFile tune, byte[][] columns, int row, Effect[] effects,
                             int loops, List<LinkedHashSet<Integer>> pages) {
        for (int i = 0; i < 4; i++) {
            if ((tune.effects() & 1 << i) == 0) {
                continue;
            }
            Effect one = effects[i];
            int t = Columns.EFFECT + 4 * i;
            int target = columns[t][row] & 0xFF;
            int source = columns[t + 1][row] & 0xFF;
            int control = columns[t + 2][row] & 0xFF;
            int mapping = columns[Columns.MAPPING + i][row] & 0xFF;
            if ((target & 0x80) != 0) {
                one.target = target & 0x7F;
            }
            if ((source & 0x80) != 0) {
                int s = source & 0x7F;
                if (s == 0) {
                    // a stop, which ignores its mapping column
                    one.running = false;
                    one.forms.clear();
                    continue;
                }
                if ((mapping & 0x80) != 0) {
                    one.mapping = mapping & 0x7F;
                }
                int form = (loops & 1 << i) != 0 && Loops.in(tune, s) ? -1
                        : form(tune, s, one.target);
                if (one.mapping != 0 && form >= 0) {
                    pages.get(i).add(one.mapping << 8 | form);
                }
                boolean deferred = (control & 0x80) != 0 && (control & Columns.DEFERRED) != 0;
                if (!deferred || !one.running) {
                    one.forms.clear();
                }
                if (form >= 0) {
                    one.forms.add(form);
                }
                one.running = true;
            } else if ((mapping & 0x80) != 0) {
                one.mapping = mapping & 0x7F;
                if (one.running && one.mapping != 0) {
                    for (int form : one.forms) {
                        pages.get(i).add(one.mapping << 8 | form);
                    }
                }
            }
        }
    }

    /** The form of a page for copy from frame on {@code target}. It is that
     *  of a counted source: {@link #PORTS} on setR7, and {@link #PLAIN} on
     *  the others (SPEC.md 3.4.4). */
    static int copyForm(int target) {
        return target == MIXER ? PORTS : PLAIN;
    }

    /**
     * The form of a page for source {@code s} on {@code target}, or -1 if it
     * does not need a page (SPEC.md 3.4.4).
     *
     * <ul>
     * <li>A square or a source of one row does not need a page, because the
     *     handler has the mapped values itself. This is different if the tune
     *     has cut columns: with a cut, a tick reads such a source like any
     *     other source of one column.
     * <li>A counted source is plain, or has the form of the ports on setR7.
     * <li>A source of one column with a marker is marked.
     * <li>One of two columns is plain on the targets for noise, and marked on
     *     the others.
     * <li>One of three columns is marked on setBuzzer, and plain on the
     *     voices.
     * <li>A source on a pitch target does not need a page.
     * </ul>
     */
    static int form(TuneFile tune, int s, int target) {
        if (tune.copies() && s == tune.count()) {
            return copyForm(target);
        }
        if (s > tune.sources().size() || Pitch.is(target)) {
            return -1;
        }
        Table source = tune.sources().get(s - 1);
        if (tune.counted().get(s - 1)) {
            return target == MIXER ? PORTS : PLAIN;
        }
        if (source.columns() == 1) {
            boolean shaped = source.repeat() == 0 && (source.rows() == 1 || source.rows() == 2);
            return shaped && !Columns.cuts(tune.effects()) ? -1 : MARKED;
        }
        if (source.columns() == 2) {
            return target >= NOISE ? PLAIN : MARKED;
        }
        return target == BUZZER ? MARKED : PLAIN;
    }
}
