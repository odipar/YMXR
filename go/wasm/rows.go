package main

import (
	"crypto/sha256"
	"encoding/binary"
	"fmt"
	"io"
	"os"
	"strconv"

	"github.com/odipar/dtx/go/dtx"
	"github.com/odipar/maat/go/maat"
	"github.com/odipar/ymxs/go/tool"

	"github.com/odipar/ymxr/go/flags"
	"github.com/odipar/ymxr/go/internal/cli/ymxstoprg"
	"github.com/odipar/ymxr/go/internal/cli/ymxstosndh"
	"github.com/odipar/ymxr/go/internal/cli/ymxstoymxr"
	"github.com/odipar/ymxr/go/ymxr"
)

// A DTX7 table is packed in rounds of jobs (maat.RowPacking). The runner
// starts a program for each job and one at the end of a round, and they
// exchange the state of the packing as a record: the number of jobs of the
// next round and of all rounds left, a long each, the hash of the table, and
// the state itself. The output of a job is a record too.
const (
	packedRows = "/.ymxr-packed-rows"
	rowState   = 8 + sha256.Size
)

// exports has the tools whose tables are packed in this way.
var exports = map[string]func(dtx.Packer){
	"ymxs-to-prg":  ymxstoprg.Run,
	"ymxs-to-sndh": ymxstosndh.Run,
	"ymxs-to-ymxr": ymxstoymxr.Run,
}

// planRows writes the state of each table of an export before its first
// round. The arguments are the name of the tool and its flags.
func planRows() error {
	t, args := tool.Of(os.Args[1], os.Args[2:], append([]string{tool.Unheard},
		flags.PackingFlags...)...)
	files, args := flags.Files(args)
	packing := flags.PackingOf(t, args)
	if packing.Variant.DTX != dtx.DTX7 {
		return nil
	}
	return flags.RowTables(t, flags.Read(t, files), packing,
		func(columns [][]byte, o maat.RowOptions) error {
			packed, err := maat.NewRowPacking(columns, o)
			if err != nil {
				return err
			}
			return writeRows(hashOf(columns, o), packed)
		})
}

// runJob writes the output of the job in the first argument.
func runJob() error {
	job, err := strconv.Atoi(os.Args[1])
	if err != nil {
		return err
	}
	_, packed, _, err := readRows()
	if err != nil {
		return err
	}
	output, err := packed.Run(job)
	if err != nil {
		return err
	}
	return writeRecord(output)
}

// endRound reads a state and the outputs of its jobs, and writes the state
// before the next round.
func endRound() error {
	hash, packed, rest, err := readRows()
	if err != nil {
		return err
	}
	var outputs [][]byte
	if err := readRecords(rest, 0, func(output []byte) error {
		outputs = append(outputs, output)
		return nil
	}); err != nil {
		return err
	}
	if err := packed.Next(outputs); err != nil {
		return err
	}
	return writeRows(hash, packed)
}

// assembleRows runs the tool with the tables of the file, in which every
// packing is behind its last round.
func assembleRows() error {
	data, err := os.ReadFile(packedRows)
	if err != nil {
		return err
	}
	tables := map[[sha256.Size]byte]*maat.RowPacking{}
	if err := readRecords(data, rowState+1, func(record []byte) error {
		hash, packed, err := rowsOf(record)
		tables[hash] = packed
		return err
	}); err != nil {
		return err
	}
	run := exports[os.Args[1]]
	os.Args = os.Args[1:]
	run(ymxr.Maat{Variant: ymxr.Variant{DTX: dtx.DTX7},
		Rows: func(columns [][]byte, o maat.RowOptions) (maat.RowResult, error) {
			if packed := tables[hashOf(columns, o)]; packed != nil {
				return packed.Result()
			}
			return maat.PackRows(columns, o)
		}})
	return nil
}

// hashOf returns the hash of a table with its options.
func hashOf(columns [][]byte, o maat.RowOptions) [sha256.Size]byte {
	hash := sha256.New()
	fmt.Fprintf(hash, "%+v", o)
	for _, column := range columns {
		hash.Write(column)
	}
	return [sha256.Size]byte(hash.Sum(nil))
}

// readRows reads the state at the start of standard input, and returns the
// rest too.
func readRows() (hash [sha256.Size]byte, packed *maat.RowPacking, rest []byte, err error) {
	data, err := io.ReadAll(os.Stdin)
	if err != nil {
		return hash, nil, nil, err
	}
	if len(data) < 4+rowState {
		return hash, nil, nil, fmt.Errorf("short state of a packing")
	}
	end := 4 + int(binary.BigEndian.Uint32(data))
	if end < 4+rowState || end > len(data) {
		return hash, nil, nil, fmt.Errorf("invalid length of the state of a packing")
	}
	hash, packed, err = rowsOf(data[4:end])
	return hash, packed, data[end:], err
}

func rowsOf(record []byte) ([sha256.Size]byte, *maat.RowPacking, error) {
	packed := &maat.RowPacking{}
	return [sha256.Size]byte(record[8:]), packed, packed.UnmarshalBinary(record[rowState:])
}

func writeRows(hash [sha256.Size]byte, packed *maat.RowPacking) error {
	state, err := packed.MarshalBinary()
	if err != nil {
		return err
	}
	var jobs [8]byte
	binary.BigEndian.PutUint32(jobs[0:], uint32(packed.Jobs()))
	binary.BigEndian.PutUint32(jobs[4:], uint32(packed.Left()))
	return writeRecord(jobs[:], hash[:], state)
}

// writeRecord writes the parts of a record, with its length before it.
func writeRecord(parts ...[]byte) error {
	size := 0
	for _, part := range parts {
		size += len(part)
	}
	var length [4]byte
	binary.BigEndian.PutUint32(length[:], uint32(size))
	for _, part := range append([][]byte{length[:]}, parts...) {
		if _, err := os.Stdout.Write(part); err != nil {
			return err
		}
	}
	return nil
}
