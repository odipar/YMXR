package org.ymxr;

/**
 * Reads the numbers in the flags of the tools. Integer.parseInt also reads the
 * digits of other scripts. Here only 0 to 9 are digits, as in the Go tree and
 * in the tools of YMXS.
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

    /**
     * The decimal number in {@code said}, such as 2, 0.5 or 1e-2.
     * Double.parseDouble also reads a number with spaces around it or a d or
     * an f at its end, a hexadecimal one, NaN and Infinity, and it returns
     * infinity for one that is too large. These are errors, as in the Go tree.
     *
     * @throws NumberFormatException if it is not a decimal number, or is too
     *     large
     */
    static double decimal(String said) {
        double at = said.chars().allMatch(one -> "0123456789.eE+-".indexOf(one) >= 0)
                ? Double.parseDouble(said) : Double.NaN;
        if (!Double.isFinite(at)) {
            throw new NumberFormatException("not a number: " + said);
        }
        return at;
    }

    private static String ascii(String said) {
        if (said.chars().anyMatch(one -> one > 0x7E)) {
            throw new NumberFormatException("not a number: " + said);
        }
        return said;
    }
}
