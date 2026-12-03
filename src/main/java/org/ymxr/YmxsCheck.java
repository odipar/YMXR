package org.ymxr;

/**
 * {@code ymxs-check}: a YMXS structure as JSON on standard input, the text read on standard
 * output where it is a structure, and each warning of YMXS's rules for
 * writing on standard error.
 *
 * <p>YMXS's tool, {@code org.ymxs.tool.Checking} of the release pom.xml
 * requires, run here so a release of YMXR ships it, with {@code -help},
 * {@code -h} and {@code --help} read first (doc/tools.md 22).
 */
public final class YmxsCheck {

    private YmxsCheck() {
    }

    public static void main(String[] args) {
        Help.of("ymxs-check", args);
        org.ymxs.tool.Checking.main(args);
    }
}
