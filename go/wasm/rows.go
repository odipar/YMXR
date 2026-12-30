package main

import (
	"encoding/binary"
	"fmt"
	"io"
	"os"
	"strconv"

	"github.com/odipar/dtx/go/dtx"
	"github.com/odipar/maat/go/maat"
	"github.com/odipar/ymxs/go/tool"
	"github.com/odipar/ymxs/go/ymxs"

	"github.com/odipar/ymxr/go/internal/cli/ymxstoprg"
	"github.com/odipar/ymxr/go/internal/cli/ymxstosndh"
	"github.com/odipar/ymxr/go/internal/cli/ymxstoymxr"
	"github.com/odipar/ymxr/go/internal/flags"
	"github.com/odipar/ymxr/go/internal/ymxr"
)

// A DTX7 table is packed in rounds of jobs (maat.RowPacking). The runner
// starts a program for each job and one at the end of a round, and they
// exchange the state of the packing as a record: the number of jobs of the
// next round and of all rounds left, a long each, the hash of the table, and
// the state itself. The output of a job is a record too.
const (
	packedRows = "/.ymxr-packed-rows"
	rowState   = 8 + hashSize
)

// exports has the tools whose tables are packed in this way.
var exports = map[string]func(dtx.Packer){
	"ymxs-to-prg":  ymxstoprg.Run,
	"ymxs-to-sndh": ymxstosndh.Run,
	"ymxs-to-ymxr": ymxstoymxr.Run,
}

// planRows writes the state of each table of an export before its first
// round.
func planRows(t *tool.Tool, multi ymxs.Multi, packing flags.Packing) error {
	if packing.Variant.DTX != dtx.DTX7 {
		return nil
	}
	return flags.RowTables(t, multi, packing,
		func(columns [][]byte, o maat.RowOptions) error {
			packed, err := maat.NewRowPacking(columns, o)
			if err != nil {
				return err
			}
			return writeRows(tableOf(columns, o), packed)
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
// packing is behind its last round. The tool packs a table itself that the
// file does not have. As the workers had packed the tables of the same call,
// that is a fault, and the tool reports it as a warning, with -silent too.
func assembleRows() error {
	data, err := os.ReadFile(packedRows)
	if err != nil {
		return err
	}
	tables := map[[hashSize]byte]*maat.RowPacking{}
	if err := readRecords(data, rowState+1, func(record []byte) error {
		hash, packed, err := rowsOf(record)
		tables[hash] = packed
		return err
	}); err != nil {
		return err
	}
	run := exports[os.Args[1]]
	os.Args = os.Args[1:]
	read, packs := 0, 0
	run(ymxr.Maat{Variant: ymxr.Variant{DTX: dtx.DTX7},
		Rows: func(columns [][]byte, o maat.RowOptions) (maat.RowResult, error) {
			if packed := tables[tableOf(columns, o)]; packed != nil {
				read++
				return packed.Result()
			}
			packs++
			return maat.PackRows(columns, o)
		}})
	if read == 0 || packs > 0 {
		warnAgain(os.Args[0])
	}
	return nil
}

func warnAgain(tool string) {
	fmt.Fprintln(os.Stderr, tool+
		": warning: the tool packed a table again that the workers had packed")
}

// tableOf returns the hash of a table with its options.
func tableOf(columns [][]byte, o maat.RowOptions) [hashSize]byte {
	return hashOf(append([][]byte{fmt.Appendf(nil, "%+v", o)}, columns...)...)
}

// readRows reads the state at the start of standard input, and returns the
// rest too.
func readRows() (hash [hashSize]byte, packed *maat.RowPacking, rest []byte, err error) {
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

func rowsOf(record []byte) ([hashSize]byte, *maat.RowPacking, error) {
	packed := &maat.RowPacking{}
	return [hashSize]byte(record[8:]), packed, packed.UnmarshalBinary(record[rowState:])
}

func writeRows(hash [hashSize]byte, packed *maat.RowPacking) error {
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
