package org.ymxr;

/**
 * {@code ymxs-json-to-csv}: a YMXS structure as JSON on standard input, and as CSV on standard
 * output.
 *
 * <p>YMXS's tool, {@code org.ymxs.tool.ToCsv} of the release pom.xml
 * requires, run here so a release of YMXR ships it, with {@code -help},
 * {@code -h} and {@code --help} read first (doc/tools.md 22).
 */
public final class YmxsJsonToCsv {

    private YmxsJsonToCsv() {
    }

    public static void main(String[] args) {
        Help.of("ymxs-json-to-csv", args);
        org.ymxs.tool.ToCsv.main(args);
    }
}
