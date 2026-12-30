package sndh_test

import (
	"bytes"
	"encoding/binary"
	"strings"
	"testing"

	"github.com/odipar/ymxr/go/internal/sndh"
	"github.com/odipar/ymxr/go/internal/ymxr"
)

// Each table must be either in the resident bank (issue 543) or in the tune.
// If no table of a tune is in the bank, its files must be those without a
// bank.
func TestBank(t *testing.T) {
	long := func(file []byte, at int) int { return int(binary.BigEndian.Uint32(file[at:])) }
	tune, other := tuneOf(t, "counted", 50), tuneOf(t, "mapped", 50)
	bank, err := sndh.BankOf([][]byte{tune, tune, other}, 2)
	if err != nil {
		t.Fatal(err)
	}
	plain, err := sndh.HostTune(tune, ymxr.NoFill)
	if err != nil {
		t.Fatal(err)
	}
	host, err := sndh.HostTuneOf(tune, ymxr.NoFill, &bank.Bank)
	if err != nil {
		t.Fatal(err)
	}
	head, room, listed := sndh.HostBanked(host)
	if head != 40 || room != long(plain, 12) || listed != int(plain[28+9]) {
		t.Errorf("the near part is at %d, %d bytes in the room, %d tables in the bank",
			head, room, listed)
	}
	// for each entry of the list, the table in the bank must be the one that
	// the tune had
	list := head + long(host, 12)
	for i := 0; i < listed; i++ {
		entry, at := long(host, list+8*i), long(host, list+8*i+4)
		from := long(plain, 28+entry)
		if from>>31 != long(host, head+entry)>>31 {
			t.Errorf("source %d: the counted bit differs", i+1)
		}
		from &= 1<<31 - 1
		if !bytes.Equal(bank.File[at:at+16], plain[28+from:28+from+16]) {
			t.Errorf("source %d is another table in the bank", i+1)
		}
	}
	without, err := sndh.HostTuneOf(other, ymxr.NoFill, &bank.Bank)
	if err != nil {
		t.Fatal(err)
	}
	if same, _ := sndh.HostTune(other, ymxr.NoFill); !bytes.Equal(same, without) {
		t.Error("a tune without a table of the bank is written otherwise than without one")
	}
	one, err := sndh.Host([][]byte{other}, sndh.Options{Link: true, Bank: &bank.Bank})
	if err != nil {
		t.Fatal(err)
	}
	if same, _ := sndh.Host([][]byte{other}, sndh.Options{Link: true}); !bytes.Equal(
		same.File, one.File) {
		t.Error("a player without a table of the bank is written otherwise than without one")
	}
}

func TestBankErrors(t *testing.T) {
	tune := tuneOf(t, "counted", 50)
	for _, one := range []struct {
		tunes [][]byte
		least int
		says  string
	}{
		{[][]byte{tune}, 2, "two tunes or more"},
		{[][]byte{tune, tune}, 3, "fewer than 3"},
		{[][]byte{tune, {1, 2}}, 2, "tune 2: "},
	} {
		if _, err := sndh.BankOf(one.tunes, one.least); err == nil ||
			!strings.Contains(err.Error(), one.says) {
			t.Errorf("the error is %v, without %q", err, one.says)
		}
	}
	bank, err := sndh.BankOf([][]byte{tune, tune}, 2)
	if err != nil {
		t.Fatal(err)
	}
	bank.File[len(bank.File)-1] ^= 1
	if _, err := sndh.ReadBank(bank.File); err == nil {
		t.Error("a bank with another byte reads")
	}
}
