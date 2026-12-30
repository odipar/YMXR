package ymxr

import (
	"fmt"
	"strconv"
	"strings"
	"unicode"
	"unicode/utf8"
)

// Number returns the whole number in a flag. A number that does not fit in 32
// bits is an error, as it is in the Java tree.
func Number(said string) (int, error) {
	at, err := strconv.ParseInt(said, 10, 32)
	return int(at), err
}

// Decimal returns the decimal number in a flag, such as 2, 0.5 or 1e-2.
// strconv.ParseFloat also reads a hexadecimal number, one with an underscore,
// nan and inf. These are errors, as in the Java tree, and so is a number that
// is too large.
func Decimal(said string) (float64, error) {
	if strings.Trim(said, "0123456789.eE+-") != "" {
		return 0, fmt.Errorf("not a number: %s", said)
	}
	return strconv.ParseFloat(said, 64)
}

// Text decodes the bytes of a text in a file as UTF-8. The longest invalid
// part of a character becomes one U+FFFD, as in the Java tree
// (doc/BINARIES.md 6.1). Go has one for each byte of it.
func Text(bytes []byte) string {
	var out strings.Builder
	for at := 0; at < len(bytes); {
		one, size := utf8.DecodeRune(bytes[at:])
		if one == utf8.RuneError && size == 1 {
			size = invalid(bytes[at:])
		}
		out.WriteRune(one)
		at += size
	}
	return out.String()
}

// invalid returns the number of bytes in the longest invalid part of a
// character with which these bytes begin: the first byte, and the bytes after
// it that can follow in a valid character. An encoded surrogate, $ED and then
// $A0 to $BF and $80 to $BF, is one part too, as in Java.
func invalid(bytes []byte) int {
	most := 1
	switch first := bytes[0]; {
	case first >= 0xC2 && first <= 0xDF:
		most = 2
	case first >= 0xE0 && first <= 0xEF:
		most = 3
	case first >= 0xF0 && first <= 0xF4:
		most = 4
	}
	low, high := byte(0x80), byte(0xBF)
	switch bytes[0] {
	case 0xE0:
		low = 0xA0
	case 0xF0:
		low = 0x90
	case 0xF4:
		high = 0x8F
	}
	at := 1
	for at < most && at < len(bytes) && bytes[at] >= low && bytes[at] <= high {
		low, high = 0x80, 0xBF
		at++
	}
	return at
}

// Strip returns a text without the white space before and after it. It uses
// the definition of Java's Character.isWhitespace, so that both trees write
// the same name: a no-break space remains, and U+001C to U+001F are removed.
// strings.TrimSpace differs in these characters.
func Strip(said string) string {
	return strings.TrimFunc(said, func(one rune) bool {
		switch one {
		case 0x85, 0xA0, 0x2007, 0x202F:
			return false
		case 0x1C, 0x1D, 0x1E, 0x1F:
			return true
		}
		return unicode.IsSpace(one)
	})
}
