package org.ymxr;

import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Prints what a tool does, and collects its warnings.
 *
 * <p>A tool prints its report by default, and -silent turns it off. Code that
 * uses this as a library passes a quiet report, so that a test or a run over
 * thousands of dumps only prints its lines.
 *
 * <p>The report goes to standard error, and the result of the tool to
 * standard output. A program or a file that reads the result therefore gets
 * the same with and without the report.
 *
 * <p>A long run prints its progress. A line comes when another tenth of the
 * run is done, but not within a second after the one before it. A short run
 * therefore does not print progress, and one of minutes prints about ten
 * lines. These are ordinary lines, so a log file has them too.
 */
final class Report {

    /** The width of the name in a row of the report. */
    private static final int NAME = 22;

    /** The shortest time between two lines of progress, in nanoseconds. */
    private static final long APART = 1_000_000_000L;

    private final List<String> notes = new ArrayList<>();

    /** Whether this report prints anything besides warnings. */
    private final boolean says;

    private final PrintStream to;

    /** The tenth of the run at the last line of progress, and the time of
     *  that line. A run over many files counts them in several threads, so
     *  these are only used while this object is locked. */
    private int tenth = -1;

    private long last;

    /** The number of frames in which a drum kept a SID on the same voice from
     *  running. */
    int preempted;

    int sinus;
    int missingDrums;
    int cutAtRepeat;

    /** A report that does not print. */
    Report() {
        this(false, System.err);
    }

    /** A report that prints if {@code says} is set. */
    Report(boolean says) {
        this(says, System.err);
    }

    Report(boolean says, PrintStream to) {
        this.says = says;
        this.to = to;
        this.last = System.nanoTime();
    }

    /** A count with its noun: {@code one} for a count of 1, and {@code many}
     *  for the others (tools.md 1.9). */
    static String count(long count, String one, String many) {
        return count + " " + (count == 1 ? one : many);
    }

    /** Whether this report prints. Code that needs much work for a line tests
     *  this first. */
    boolean says() {
        return says;
    }

    /** Prints a line in UTF-8, without an indent. {@code println} would use
     *  the locale, and print a {@code ?} for each character that it does not
     *  have. */
    synchronized void say(String line) {
        if (says) {
            byte[] text = (line + "\n").getBytes(StandardCharsets.UTF_8);
            to.write(text, 0, text.length);
            to.flush();
        }
    }

    /** Prints a line with an indent, as a detail of the line above it. */
    void step(String line) {
        say("  " + line);
    }

    /** Prints a row of a table: a name and its value. The width counts
     *  characters, and {@code String.format} counts an emoji as two. */
    void row(String name, String what) {
        if (says) {
            int length = name.codePointCount(0, name.length());
            say("  " + name + " ".repeat(Math.max(0, NAME - length)) + " " + what);
        }
    }

    /**
     * Prints how many steps of a run are done. It only prints when another
     * tenth of the run is done, and at least a second after the last line of
     * progress.
     */
    synchronized void progress(String what, int done, int of) {
        if (!says || of <= 0) {
            return;
        }
        int now = done * 10 / of;
        long clock = System.nanoTime();
        if (now == tenth || clock - last < APART) {
            return;
        }
        tenth = now;
        last = clock;
        say(String.format(Locale.ROOT, "  %s %d of %d (%d%%)", what, done, of,
                done * 100 / of));
    }

    synchronized void note(String text) {
        notes.add(text);
        say("  note: " + text);
    }

    /** The warnings that the tool still has to print. These are the counts,
     *  which are only complete at the end, and with a quiet report also the
     *  other ones. */
    synchronized List<String> unsaid() {
        List<String> all = notes();
        return says ? all.subList(notes.size(), all.size()) : all;
    }

    synchronized List<String> notes() {
        List<String> out = new ArrayList<>(notes);
        if (sinus > 0) {
            out.add(count(sinus, "sinus SID frame", "sinus SID frames")
                    + " dropped: the reference player runs an empty handler for them");
        }
        if (missingDrums > 0) {
            out.add(count(missingDrums, "digidrum trigger", "digidrum triggers")
                    + " dropped: the file has no sample at that number");
        }
        if (cutAtRepeat > 0) {
            out.add(count(cutAtRepeat, "digidrum", "digidrums")
                    + " stopped at the row the tune repeats to");
        }
        if (preempted > 0) {
            out.add(count(preempted, "frame", "frames")
                    + " on which a drum kept a SID from running on its voice");
        }
        return out;
    }
}
