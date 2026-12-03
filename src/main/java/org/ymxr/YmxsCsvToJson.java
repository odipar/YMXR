package org.ymxr;

/**
 * {@code ymxs-csv-to-json}: a YMXS structure as CSV on standard input, and as JSON on standard
 * output.
 *
 * <p>YMXS's tool, {@code org.ymxs.tool.ToJson} of the release pom.xml
 * requires, run here so a release of YMXR ships it, with {@code -help},
 * {@code -h} and {@code --help} read first (doc/tools.md 22).
 */
public final class YmxsCsvToJson {

    private YmxsCsvToJson() {
    }

    public static void main(String[] args) {
        Help.of("ymxs-csv-to-json", args);
        org.ymxs.tool.ToJson.main(args);
    }
}
