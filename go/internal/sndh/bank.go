package sndh

import (
	"bytes"
	"errors"
	"fmt"
	"hash/crc32"

	"github.com/odipar/ymxr/go/internal/ymxr"
)

// The resident bank of a host player (issue 543, BINARIES.md 7.7). It is a
// file with the source tables that several tunes of a game share. The host
// loads it once, and passes its address to init in d3.l.
//
//	the bank         bytes  what it is
//	0                4      YMXI
//	4                2      the version, 1
//	6                2      the number of tables
//	8                4      the id, the CRC-32 of the tables
//	12               ..     the DTX1 tables, each on a long
//
// A host tune with tables in the bank has version 2. Its header has three
// more longs, and after the near part comes a list:
//
//	28               4      the id of its bank
//	32               4      the size of the near part together with the
//	                        tune's tables in the bank
//	36               4      the number of entries in the list
//	40               ..     the near part, then the list
//
// The list has two longs for each table in the bank: the offset of its entry
// of the source index in the near part, and the offset of the table in the
// bank. In the file such an index entry is 0, or only has bit 31 if the
// source is counted. Init writes the offset of the table to the other bits.
const (
	bankVersion  = 1
	bankTablesAt = 6
	bankIDAt     = 8
	bankHead     = 12
	bankEntry    = 8

	hostBankAt     = 28
	hostRoomNeedAt = 32
	hostListedAt   = 36
	// HostBankHead is the size of the header in a host tune of version 2.
	HostBankHead = 40

	// BankLeast is the default N of -bankN, and its lowest value: a table is
	// in the bank if at least this number of tunes use it.
	BankLeast = 2
)

var bankMagic = []byte("YMXI")

// Bank is a resident bank: its file, its id, and the offset of each table.
type Bank struct {
	File []byte
	ID   int
	at   map[string]int
}

// BankMade is a bank and the figures for the report: the number of tables in
// the bank and their bytes, the same for the tables that remain in the tunes,
// and the bytes of all tables in tunes without a bank.
type BankMade struct {
	Bank
	Tables, Bytes, Left, LeftBytes, Before int
}

// tablesOf returns the DTX1 tables of a near part, each with its padding up
// to the next long, and the offset of the first one.
func tablesOf(near []byte) ([][]byte, int) {
	index := BoundIndex(ymxr.GetWord(near, 4))
	count := int(near[ymxr.CountAt])
	first, tables := len(near), make([][]byte, count)
	for i := range tables {
		at := ymxr.GetLong(near, index+4*i) &^ ymxr.Counted
		end := len(near)
		if i+1 < count {
			end = ymxr.GetLong(near, index+4*(i+1)) &^ ymxr.Counted
		}
		tables[i] = near[at:end]
		first = min(first, at)
	}
	return tables, first
}

// BankOf returns the bank for these tune files. It has each source table that
// least or more of them use, in the order of first use. A tune that has a
// table twice counts once for it.
func BankOf(tuneFiles [][]byte, least int) (BankMade, error) {
	var made BankMade
	if len(tuneFiles) < 2 {
		return made, errors.New("a bank has the source tables that tunes share: name two" +
			" tunes or more")
	}
	uses := map[string]int{}
	var order []string
	var each [][][]byte
	for i, file := range tuneFiles {
		near, err := build(file, nil, 0, 0, ymxr.Claims{})
		if err != nil {
			return made, fmt.Errorf("tune %d: %w", i+1, err)
		}
		tables, _ := tablesOf(near)
		each = append(each, tables)
		seen := map[string]bool{}
		for _, table := range tables {
			made.Before += len(table)
			if key := string(table); !seen[key] {
				seen[key] = true
				if uses[key] == 0 {
					order = append(order, key)
				}
				uses[key]++
			}
		}
	}
	out := make([]byte, bankHead)
	copy(out, bankMagic)
	ymxr.PutWord(out, 4, bankVersion)
	for _, key := range order {
		if uses[key] >= least {
			out = append(out, key...)
			made.Tables++
			made.Bytes += len(key)
		}
	}
	if made.Tables == 0 {
		return made, fmt.Errorf("every source table is in fewer than %d of the tunes, so"+
			" the bank has none", least)
	}
	for _, tables := range each {
		for _, table := range tables {
			if uses[string(table)] < least {
				made.Left++
				made.LeftBytes += len(table)
			}
		}
	}
	ymxr.PutWord(out, bankTablesAt, made.Tables)
	ymxr.PutLong(out, bankIDAt, int(crc32.ChecksumIEEE(out[bankHead:])))
	bank, err := ReadBank(out)
	if err != nil {
		return made, err
	}
	made.Bank = *bank
	return made, nil
}

// ReadBank returns the bank in a file.
func ReadBank(file []byte) (*Bank, error) {
	if len(file) < bankHead || !bytes.HasPrefix(file, bankMagic) {
		return nil, errors.New("not a YMXI file, which ymxr-sndh -bank writes")
	}
	if version := ymxr.GetWord(file, 4); version != bankVersion {
		return nil, fmt.Errorf("version %d of a bank is not %d", version, bankVersion)
	}
	id := ymxr.GetLong(file, bankIDAt)
	if id != int(crc32.ChecksumIEEE(file[bankHead:])) {
		return nil, errors.New("the tables of the bank do not match its id")
	}
	bank := &Bank{File: file, ID: id, at: map[string]int{}}
	at := bankHead
	for i := 0; i < ymxr.GetWord(file, bankTablesAt); i++ {
		if at+16 > len(file) {
			return nil, fmt.Errorf("table %d of the bank is outside the file", i+1)
		}
		end := at + bankTableBytes(ymxr.GetLong(file, at+4), ymxr.GetWord(file, at+8))
		if end > len(file) {
			return nil, fmt.Errorf("table %d of the bank is outside the file", i+1)
		}
		bank.at[string(file[at:end])] = at
		at = end
	}
	return bank, nil
}

// bankTableBytes returns the size of a DTX1 table in the bank, with its
// padding: a header of 16 bytes and then the columns, each on a word.
func bankTableBytes(rows, columns int) int {
	return ymxr.Align(16 + columns*((rows+1)&^1))
}

// HostBanked returns the offset of the near part in a host tune, the space
// that the tune needs in the room, and the number of its tables in the bank,
// which is 0 in version 1.
func HostBanked(host []byte) (head, room, listed int) {
	if ymxr.GetWord(host, 4) != hostBankVersion {
		return HostHead, ymxr.GetLong(host, HostNearAt), 0
	}
	return HostBankHead, ymxr.GetLong(host, hostRoomNeedAt), ymxr.GetLong(host, hostListedAt)
}

// uses reports whether at least one of these bound tunes has a table that is
// in the bank.
func (bank *Bank) uses(tunes [][]byte) bool {
	for _, tune := range tunes {
		tables, _ := tablesOf(tune)
		for _, table := range tables {
			if _, found := bank.at[string(table)]; found {
				return true
			}
		}
	}
	return false
}

// split returns the near part without the tables that are in the bank, and
// the list for those tables.
func (bank *Bank) split(near []byte) (left, listed []byte) {
	tables, first := tablesOf(near)
	index := BoundIndex(ymxr.GetWord(near, 4))
	left = append([]byte(nil), near[:first]...)
	for i, table := range tables {
		entry := index + 4*i
		counted := ymxr.GetLong(near, entry) & ymxr.Counted
		if at, found := bank.at[string(table)]; found {
			ymxr.PutLong(left, entry, counted)
			one := make([]byte, bankEntry)
			ymxr.PutLong(one, 0, entry)
			ymxr.PutLong(one, 4, at)
			listed = append(listed, one...)
			continue
		}
		ymxr.PutLong(left, entry, counted|len(left))
		left = append(left, table...)
	}
	return left, listed
}
