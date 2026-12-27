package ymxr

import "testing"

func TestANumberFitsIn32Bits(t *testing.T) {
	for said, want := range map[string]int{"2147483647": 2147483647, "-2147483648": -2147483648,
		"+3": 3, "007": 7} {
		if at, err := Number(said); err != nil || at != want {
			t.Errorf("%s is %d, %v", said, at, err)
		}
	}
	for _, said := range []string{"2147483648", "-2147483649", "99999999999999999999", "", " 3",
		"1_0"} {
		if at, err := Number(said); err == nil {
			t.Errorf("%q is read as %d", said, at)
		}
	}
}

// Go also reads nan, inf, 0_1 and 0x1p-4 as a number, and Java 1d and a number
// with a space. Both report an error for them, and for one that is too large.
func TestADecimalNumberHasDigitsAPointAndAnExponent(t *testing.T) {
	for said, want := range map[string]float64{"2": 2, "0.5": 0.5, "1e-2": 0.01, ".5": 0.5,
		"+1.E2": 100, "-1": -1, "1e-999": 0} {
		if at, err := Decimal(said); err != nil || at != want {
			t.Errorf("%s is %g, %v", said, at, err)
		}
	}
	for _, said := range []string{"", ".", "1e", "1-1", "1e999", "-1e999", "nan", "inf", "-inf",
		"Infinity", "0_1", "0x1p-4", "1d", "0.1f", " 1", "1 ", "\u0663"} {
		if at, err := Decimal(said); err == nil {
			t.Errorf("%q is read as %g", said, at)
		}
	}
}

// The longest invalid part of a character is one U+FFFD, as in Java. A
// surrogate is one part too, which is three in the Unicode standard (3.9).
func TestTheLongestInvalidPartOfACharacterIsReplacedOnce(t *testing.T) {
	const r = "\uFFFD"
	for said, want := range map[string]string{
		"":                              "",
		"A\u00E9\u20AC\uFFFD\U0001F600": "A\u00E9\u20AC\uFFFD\U0001F600",
		"\xFF\xFEA":                     r + r + "A",
		"A\xE2\x82":                     "A" + r,
		"\xE2\x82A":                     r + "A",
		"\xC3A\xC3":                     r + "A" + r,
		"\xC0\x80":                      r + r,
		"\xE0\x9F\x80":                  r + r + r,
		"\xE0\xA0A":                     r + "A",
		"\xED\xA0\x80A":                 r + "A",
		"\xED\xA0A":                     r + "A",
		"\xF0\x90\x80A":                 r + "A",
		"\xF0\x8F\x80\x80":              r + r + r + r,
		"\xF4\x8F\xBF":                  r,
		"\xF4\x90\x80\x80":              r + r + r + r,
		"\xF5\x80":                      r + r,
	} {
		if got := Text([]byte(said)); got != want {
			t.Errorf("%q is decoded as %q, not %q", said, got, want)
		}
	}
}

func TestStripRemovesTheWhiteSpaceOfJava(t *testing.T) {
	for _, one := range " \t\n\v\f\r\x1C\x1D\x1E\x1F\u1680\u2000\u2006\u2008\u200A\u2028\u2029\u205F\u3000" {
		if got := Strip(string(one) + "A" + string(one) + "B" + string(one)); got !=
			"A"+string(one)+"B" {
			t.Errorf("U+%04X remains at an end: %q", one, got)
		}
	}
	for _, one := range "\u0085\u00A0\u2007\u202F\u200B\uFEFF" {
		text := string(one) + "A" + string(one)
		if got := Strip(text); got != text {
			t.Errorf("U+%04X is removed: %q", one, got)
		}
	}
}
