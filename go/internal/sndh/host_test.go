package sndh_test

import (
	"bytes"
	"encoding/binary"
	"strings"
	"testing"

	"github.com/odipar/ymxr/go/internal/sndh"
	"github.com/odipar/ymxr/go/internal/ymxr"
)

// This tests the host player and the host tune (BINARIES.md 7) in the same
// way as HostTest in the Java tree: each field against the bytes at its
// offset. ParityTest compares the files of the two trees.
func TestHostPlayer(t *testing.T) {
	tunes := [][]byte{tuneOf(t, "voices", 50), tuneOf(t, "mapped", 50)}
	made, err := sndh.Host(tunes, sndh.Options{Link: true})
	if err != nil {
		t.Fatal(err)
	}
	long := func(file []byte, at int) int { return int(binary.BigEndian.Uint32(file[at:])) }
	if string(made.File[12:16]) != "YMXH" {
		t.Errorf("the magic is %q", made.File[12:16])
	}
	if at, bytes := long(made.File, 24), long(made.File, 28); at+bytes != long(made.File, 32) {
		t.Errorf("the room is %d bytes at %d, and the reader at %d", bytes, at, long(made.File, 32))
	}
	near, memory := 0, 0
	for _, file := range tunes {
		host, err := sndh.HostTune(file, ymxr.NoFill)
		if err != nil {
			t.Fatal(err)
		}
		if string(host[:4]) != "YMXT" {
			t.Errorf("the magic is %q", host[:4])
		}
		near, memory = max(near, long(host, 12)), max(memory, long(host, 24))
		read, err := ymxr.Read(file)
		if err != nil {
			t.Fatal(err)
		}
		if at := long(host, 16); at != 28+long(host, 12) || !bytes.HasPrefix(host[at:], read.Packed) {
			t.Errorf("the table is not at %d", at)
		}
	}
	if sum := long(made.File, 36) + memory; sum != long(made.File, 20) {
		t.Errorf("the workspace is %d bytes, and the player and the largest tune use %d",
			long(made.File, 20), sum)
	}
	if near != long(made.File, 28) {
		t.Errorf("the room is %d bytes, and the largest near part %d", long(made.File, 28), near)
	}
}

func TestHostPlayerErrors(t *testing.T) {
	tune := tuneOf(t, "voices", 50)
	for _, one := range []struct {
		tunes   [][]byte
		options sndh.Options
		says    string
	}{
		{nil, sndh.Options{}, "no tune files"},
		{[][]byte{tune, {1, 2, 3}}, sndh.Options{}, "tune 2: "},
		{[][]byte{tune}, sndh.Options{Lean: true, Buffered: true}, "-buffered"},
	} {
		if _, err := sndh.Host(one.tunes, one.options); err == nil ||
			!strings.Contains(err.Error(), one.says) {
			t.Errorf("%d tunes: the error is %v, without %q", len(one.tunes), err, one.says)
		}
	}
}
