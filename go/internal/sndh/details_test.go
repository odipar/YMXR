package sndh_test

import (
	"bytes"
	"strings"
	"testing"

	"github.com/odipar/ymxr/go/internal/sndh"
	"github.com/odipar/ymxr/go/internal/ymxr"
)

// detailsOf returns the texts of the details in a program without a ring,
// which are found with the longs at their start.
func detailsOf(prg []byte) []string {
	at := sndh.Header + ymxr.GetLong(prg, 2)
	at += at & 1
	var texts []string
	for i := 0; i < ymxr.GetWord(prg, sndh.Header+10); i++ {
		from := at + ymxr.GetLong(prg, at+4*i)
		texts = append(texts, string(prg[from:from+bytes.IndexByte(prg[from:], 0)]))
	}
	return texts
}

// The details come after the data, and every other byte must be the same as
// without them.
func TestTheDetailsFollowTheData(t *testing.T) {
	file := sndhOf(t, sndh.AskedChosen, tuneOf(t, "chambers", 50), tuneOf(t, "plays-once", 50))
	plain, err := sndh.Program(file, 0, sndh.AskedChosen)
	if err != nil {
		t.Fatal(err)
	}
	credits := []sndh.Credits{{Author: "Zo\u00eb", Composer: "Zo\u00eb"}, {Writer: "A tracker"}}
	prg, err := sndh.Details(plain, file, credits, []string{"One\n\nmore"})
	if err != nil {
		t.Fatal(err)
	}
	texts := detailsOf(prg)
	if len(texts) != 2 || !strings.HasPrefix(texts[0], "\x01Composer: \x01Zo\x89\n\x01Length:   \x01") ||
		!strings.HasSuffix(texts[0], "\n\nOne\n\nmore") ||
		!strings.HasPrefix(texts[1], "\x01Writer:   \x01A tracker\n") ||
		!strings.HasSuffix(texts[1], " Hz, once") {
		t.Fatalf("the texts are %q", texts)
	}
	if got := ymxr.GetLong(prg, sndh.PrgDataAt); len(prg) != len(plain)+got || len(prg)&1 != 0 {
		t.Fatalf("%d bytes of data in %d bytes, and %d without", got, len(prg), len(plain))
	}
	if stubFlags(prg) != stubFlags(plain)|sndh.FlagDetails {
		t.Fatalf("the flags read %d", stubFlags(prg))
	}
	same := append([]byte(nil), prg[:len(plain)-4]...)
	ymxr.PutWord(same, sndh.Header+sndh.StubFlagsAt, stubFlags(plain))
	ymxr.PutLong(same, sndh.PrgDataAt, 0)
	if !bytes.Equal(same, plain[:len(plain)-4]) {
		t.Fatal("the details change a byte before them")
	}
	if _, err := sndh.Details(plain, file, credits, []string{"", "", ""}); err == nil ||
		err.Error() != "3 notes for 2 subtunes" {
		t.Fatalf("a note more than the subtunes: %v", err)
	}
}
