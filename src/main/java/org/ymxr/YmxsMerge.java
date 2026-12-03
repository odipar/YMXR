package org.ymxr;

/**
 * {@code ymxs-merge}: several YMXS structures as JSON on standard input, one after another,
 * and one of their tunes on standard output.
 *
 * <p>YMXS's tool, {@code org.ymxs.tool.Merge} of the release pom.xml
 * requires, run here so a release of YMXR ships it, with {@code -help},
 * {@code -h} and {@code --help} read first (doc/tools.md 22).
 */
public final class YmxsMerge {

    private YmxsMerge() {
    }

    public static void main(String[] args) {
        Help.of("ymxs-merge", args);
        org.ymxs.tool.Merge.main(args);
    }
}
