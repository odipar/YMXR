package org.ymxr;

/**
 * Reads the whole numbers in the flags of the tools. Integer.parseInt also
 * reads the digits of other scripts. Here only 0 to 9 are digits, as in the
 * Go tree and in the tools of YMXS.
 */
final class Numbers {

    private Numbers() {
    }

    /**
     * The whole number in {@code said}.
     *
     * @throws NumberFormatException if it is not a whole number, or does not
     *     fit in 32 bits
     */
    static int whole(String said) {
        return Integer.parseInt(ascii(said));
    }

    /**
     * The whole number in {@code said}, of up to 64 bits.
     *
     * @throws NumberFormatException if it is not a whole number, or does not
     *     fit in 64 bits
     */
    static long wholeLong(String said) {
        return Long.parseLong(ascii(said));
    }

    private static String ascii(String said) {
        if (said.chars().anyMatch(one -> one > 0x7E)) {
            throw new NumberFormatException("not a number: " + said);
        }
        return said;
    }
}
