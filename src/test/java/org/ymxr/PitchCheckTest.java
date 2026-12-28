package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.ymxs.YMXS.Cut;

/** Tests the check of a tune file with a pitch block ({@link PitchCheck}, SPEC.md
 *  6.2, rule 7). The cases are those of {@code go/check/pitch_test.go}. */
final class PitchCheckTest {

    private static final int COARSE = Pitch.SET | Pitch.COARSE;
    private static final int IMMEDIATE = 0x80 | Columns.TIMER_RESET;

    /** A tune with a pitch block, which a case changes. */
    private static final class PitchTune {
        final byte[][] column = BuiltTunes.pitched().column;
        final List<Sources.Source> sources = new ArrayList<>(BuiltTunes.pitchSources().all());
        final List<List<Integer>> detunes = new ArrayList<>(BuiltTunes.pitchBlock().detunes());
        Claims claims = Claims.NONE;

        /** Sets the pitch columns of an effect. {@code high} has the set bit
         *  and the coarse bit, or is 0 to clear the three columns. */
        void note(int row, int effect, int high, int note, int detune) {
            column[Columns.C + effect][row] = (byte) detune;
            column[Columns.C + 4 + effect][row] = (byte) (high | note >> 8);
            column[Columns.C + 8 + effect][row] = (byte) note;
        }

        /** Sets the target, the source, the control and the count of an
         *  effect. */
        void effect(int row, int effect, int... values) {
            for (int c = 0; c < values.length; c++) {
                column[Columns.EFFECT + 4 * effect + c][row] = (byte) values[c];
            }
        }

        /** Replaces a source by one with these columns. */
        void source(int number, int repeat, int[]... columns) {
            byte[][] values = new byte[columns.length][];
            for (int c = 0; c < values.length; c++) {
                values[c] = bytes(columns[c]);
            }
            Sources.Source old = sources.get(number - 1);
            sources.set(number - 1, new Sources.Source(old.kind(), 0, values, repeat));
        }

        byte[] file() {
            Pitch block = BuiltTunes.pitchBlock();
            Columns columns = new Columns(column, 4, BuiltTunes.pitched().effects, List.of(),
                    List.of(), Claims.NONE,
                    new Pitch(block.scales(), block.pairs(), block.lists(), detunes));
            return Tune.write(columns, new Sources(sources), 50, 1, 256, Tune.packers(),
                    new Report(), "pitch").file();
        }

        List<String> lines() {
            return Check.places(TuneFile.read(file()).withClaims(claims));
        }
    }

    private static byte[] bytes(int... values) {
        byte[] out = new byte[values.length];
        for (int i = 0; i < out.length; i++) {
            out[i] = (byte) values[i];
        }
        return out;
    }

    private static final Sources.Source OTHER =
            Sources.Source.of(Effects.SID, 0, bytes(15, 10, 5, 0x80), 0);

    /** Each case with its lines. In {@link BuiltTunes#pitched} Timers A and B
     *  play a tone and Timer D the buzzer. It repeats from row 4. */
    private static Map<Consumer<PitchTune>, List<String>> cases() {
        Map<Consumer<PitchTune>, List<String>> out = new LinkedHashMap<>();
        out.put(p -> { }, List.of());
        // the pitch block and its sources
        out.put(p -> p.source(2, 0, new int[] {0, 0, 1, 0x81}, new int[4]),
                List.of("source 2 has 2 columns, and a pitch source has 1"));
        out.put(p -> p.source(2, 0, new int[] {0x80}),
                List.of("source 2 has 1 row, and a pitch source has 2 to 64"));
        int[] rows = new int[65];
        rows[64] = 0x81;
        out.put(p -> p.source(2, 0, rows),
                List.of("source 2 has 65 rows, and a pitch source has 2 to 64"));
        out.put(p -> p.source(2, 4, new int[] {0, 0, 1, 0x81}),
                List.of("source 2 plays once, and a pitch source repeats from row 0"));
        out.put(p -> p.source(2, 1, new int[] {0, 0, 1, 0x81}),
                List.of("source 2 repeats from row 1, and a pitch source repeats from row 0"));
        out.put(p -> p.source(2, 0, new int[] {0x80, 0, 1, 1}),
                List.of("source 2 row 0 is a marker", "source 2 row 3 is not the marker"));
        out.put(p -> {
            p.source(2, 0, new int[] {0, 2, 1, 0x81});
            p.source(3, 0, new int[] {0x08, 0x1A, 0x2C, 0xBE});
        }, List.of("source 2 row 1 has level 2, and its pair has 2 levels",
                "source 3 row 3 has level 3, and its pair has 3 levels"));
        out.put(p -> {
            p.detunes.set(2, List.of(6, -6));
            p.detunes.set(4, List.of(20, 0, -20));      // the buzzer can have any
        }, List.of("detune 0 of pair 3 has a lower entry for level 1 than for level 0, and the"
                + " levels of a tone are in the order of their entries"));
        // the starts
        out.put(p -> p.effect(3, 0, 0, 0x83),
                List.of("3: effect 0 starts source 3 on target 31, and the pitch block does not"
                        + " have this pair"));
        out.put(p -> p.effect(8, 2, 0x80 | 32),
                List.of("8: effect 2 starts source 1 on target 32, and its pair is for target 33"));
        out.put(p -> p.effect(3, 0, 0, 0x84),
                List.of("3: effect 0 starts source 4, and the file has 3 sources"));
        out.put(p -> p.effect(3, 0, 0, 0x82, 0x80 | Columns.DEFERRED | 5),
                List.of("3: effect 0 defers the start of source 2, and a start from or to a pitch"
                        + " source is immediate"));
        out.put(p -> {
            p.sources.add(OTHER);
            p.effect(8, 2, 0x80 | 10, 0x84);
            p.note(8, 2, 0, 0, 0);
        }, List.of("8: effect 2 starts source 4 at the place of source 1, and only one of the two"
                + " is a pitch source"));
        out.put(p -> {
            p.sources.add(OTHER);
            p.effect(8, 2, 0x80 | 10, 0x84, IMMEDIATE | Columns.PLACE_RESET | 6);
            p.note(8, 2, 0, 0, 0);
            p.effect(4, 2, 0x80 | 33, 0x81, IMMEDIATE | 6);     // only in the loop
        }, List.of("4: effect 2 starts source 1 at the place of source 4, and only one of the two"
                + " is a pitch source"));
        out.put(p -> p.note(3, 0, 0, 0, 0),
                List.of("3: effect 0 starts source 2, and its note is unset"));
        // the notes
        out.put(p -> {
            p.note(6, 2, COARSE, 100, 0);               // the row that stops it
            p.note(7, 2, COARSE, 100, 0);
            p.note(7, 3, COARSE, 100, 0);               // an effect without a start
        }, List.of("6: effect 2 sets its note, and it does not run a pitch source",
                "7: effect 2 sets its note, and it does not run a pitch source",
                "7: effect 3 sets its note, and it does not run a pitch source"));
        out.put(p -> {
            p.claims = new Claims(2, List.of(new Claims.Entry(9, 1, true),
                    new Claims.Entry(11, 1, false)));
            p.column[11][10] = 1;                       // the restore leaves R11 to the rows
        }, List.of("11: effect 1 sets its note, and it does not run a pitch source"));
        out.put(p -> {
            p.note(3, 0, COARSE, 240, 1);
            p.note(10, 0, COARSE, 256, 2);
        }, List.of("3: effect 0 selects detune 1, and the list of source 2 has 1 detune",
                "10: effect 0 selects detune 2, and the list of source 1 has 2 detunes"));
        out.put(p -> {
            p.note(7, 0, COARSE, 5, 0);
            p.note(10, 0, COARSE, 420, 0);
            p.note(11, 1, COARSE, 141, 0);
        }, List.of("7: effect 0 selects entry -7 for level 0, and the scale has 425 entries",
                "10: effect 0 selects entry 432 for level 3, and the scale has 425 entries",
                "11: effect 1 selects entry 181 for level 2, and the scale has 181 entries"));
        out.put(p -> {
            p.note(2, 0, Pitch.SET, 100, 0);            // 888 to 755 for level 2
            p.note(3, 0, Pitch.SET, 240, 0);
            p.note(9, 1, Pitch.SET, 140, 0);
        }, List.of("2: effect 0 sets its note with a coarse bit of 0, and the coarse half of"
                        + " level 2 changes",
                "3: effect 0 sets its note with a coarse bit of 0, and it starts source 2",
                "9: effect 1 sets its note with a coarse bit of 0, and it resets the place"));
        out.put(p -> {
            p.source(3, 0, new int[] {0x18, 0x1A, 0x1C, 0x9E});
            p.note(2, 1, Pitch.SET, 140, 0);            // 349 to 281
        }, List.of("2: effect 1 sets its note with a coarse bit of 0, and source 3 has one level"));
        out.put(p -> {
            p.effect(3, 0, 0, 0);
            p.effect(4, 0, 0, 0, 0, 0);
            p.note(4, 0, Pitch.SET, 241, 0);            // after 240 in row 3, and 300 in row 11
        }, List.of("4: effect 0 sets its note with a coarse bit of 0, and the coarse half of"
                + " level 0 changes"));
        // the registers of the targets
        out.put(p -> {
            p.column[0][5] = 1;
            p.column[1][5] = (byte) 0x81;
            p.column[4][5] = 1;
            p.column[12][5] = 1;
            p.column[13][5] = (byte) 0x88;              // R13 is without this rule
            p.column[5][6] = (byte) 0x81;               // the row that stops effect 2
        }, List.of("5: R0's column is set while effect 0 runs on it",
                "5: R1's column is set while effect 0 runs on it",
                "5: R12's column is set while effect 1 runs on it",
                "5: R4's column is set while effect 2 runs on it"));
        return out;
    }

    /** The tune files of these cases by their lines, for {@code ParityTest}. The
     *  case with claims is left out, because the file does not have them. */
    static Map<List<String>, byte[]> wrong() {
        Map<List<String>, byte[]> out = new LinkedHashMap<>();
        cases().forEach((change, lines) -> {
            PitchTune tune = new PitchTune();
            change.accept(tune);
            if (!lines.isEmpty() && tune.claims.equals(Claims.NONE)) {
                out.put(lines, tune.file());
            }
        });
        return out;
    }

    /** Each condition of rule 7 has its lines (SPEC.md 6.2, 6.4). */
    @Test
    void aPitchTuneIsCheckedAgainstRule7() {
        cases().forEach((change, want) -> {
            PitchTune tune = new PitchTune();
            change.accept(tune);
            assertEquals(want, tune.lines());
        });
    }

    /** A pitch source uses the whole source, so a cut that it does not have is
     *  not a fault. The next source on another target still gets it (SPEC.md
     *  1.11.1). */
    @Test
    void aPitchSourceIsNotCheckedAgainstTheCut() {
        Columns built = BuiltTunes.pitchedCut();
        byte[][] c = built.column;
        Arrays.fill(c[Columns.CUT + 3], (byte) 0);
        for (int row : new int[] {0, 1, 3}) {           // a start, a row between two and a start
            c[Columns.CUT][row] = (byte) 0x81;
        }
        c[Columns.EFFECT][8] = (byte) (0x80 | 8);
        c[Columns.EFFECT + 1][8] = (byte) 0x84;
        c[Columns.EFFECT + 2][8] = (byte) (0x80 | Columns.PLACE_RESET | 5);
        for (int at = Columns.PITCH; at < Columns.PITCH + Pitch.COLUMNS; at += 4) {
            Arrays.fill(c[at], 8, 12, (byte) 0);        // no note of effect 0 after row 7
        }
        Columns columns = new Columns(c, built.repeat, built.effects, built.transformations,
                List.of(new Cut(1, 9)), built.claims, built.pitch);
        assertEquals(List.of("8: effect 0 runs source 4 of 4 rows under cut 1, rows 1 to 9"),
                Check.places(TuneFile.read(BuiltTunes.pitchFile(columns))));
    }
}
