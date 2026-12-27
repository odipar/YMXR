package org.ymxr;

import java.nio.file.Path;

/** The assembler for the tests that assemble a core. */
final class Rmac {

    private Rmac() {
    }

    /** The assembler that the property {@code rmac} names, as in
     *  {@code mvn -Drmac=PATH}. Without that property it is the one in the
     *  variable {@code RMAC}, and without both the {@code rmac} on the
     *  path. */
    static Path path() {
        return Path.of(System.getProperty("rmac",
                System.getenv().getOrDefault("RMAC", "rmac")));
    }
}
