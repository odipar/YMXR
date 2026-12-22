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
