package main

import (
	"bytes"
	"encoding/binary"
	"errors"
	"fmt"
	"hash/fnv"
	"io"
	"os"

	"github.com/odipar/dtx/go/st4"
	"github.com/odipar/ymxr/go/internal/cli/ymxstoprg"
)

// The runner and this program exchange records. Each has its length before
// it, as a big-endian long, and begins with three longs: the unit, the ring
// and the signed loop. A job then has the bytes of a column. A result has the
// hash of the column and its ST4 data.
const (
	packedFile = "/.ymxr-packed-columns"
	maxPlan    = 32 << 20
	settings   = 12
	hashSize   = 16
)

// hashOf returns the hash of the columns of a job, by which the tool finds
// their result. It is FNV-1a, because each program that links a crypto
// package has the 32 MB buffer of its random generator, and the memory of
// every instance of the module begins with it.
func hashOf(columns ...[]byte) [hashSize]byte {
	hash := fnv.New128a()
	for _, column := range columns {
		hash.Write(column)
	}
	return [hashSize]byte(hash.Sum(nil))
}

func columnTool(name string) bool {
	var err error
	switch name {
	case "_ymxr-plan-prg":
		os.Args = os.Args[1:]
		err = planColumns()
	case "_ymxr-pack-columns":
		err = packColumns()
	case "_ymxr-assemble-prg":
		os.Args = os.Args[1:]
		err = assembleColumns()
	case "_ymxr-plan-rows":
		os.Args = os.Args[1:]
		err = planRows()
	case "_ymxr-run-job":
		os.Args = os.Args[1:]
		err = runJob()
	case "_ymxr-end-round":
		err = endRound()
	case "_ymxr-assemble-rows":
		os.Args = os.Args[1:]
		err = assembleRows()
	default:
		return false
	}
	if err != nil {
		fmt.Fprintln(os.Stderr, err)
		os.Exit(2)
	}
	return true
}

func planColumns() error {
	var plan bytes.Buffer
	err := ymxstoprg.Plan(func(column []byte, unit, ring, loop int) error {
		if plan.Len()+4+settings+len(column) > maxPlan {
			return errors.New("column jobs exceed the worker plan limit")
		}
		var header [4 + settings]byte
		binary.BigEndian.PutUint32(header[0:], uint32(settings+len(column)))
		binary.BigEndian.PutUint32(header[4:], uint32(unit))
		binary.BigEndian.PutUint32(header[8:], uint32(ring))
		binary.BigEndian.PutUint32(header[12:], uint32(loop))
		plan.Write(header[:])
		plan.Write(column)
		return nil
	})
	if err != nil {
		return err
	}
	_, err = plan.WriteTo(os.Stdout)
	return err
}

func packColumns() error {
	jobs, err := io.ReadAll(io.LimitReader(os.Stdin, maxPlan+1))
	if err != nil {
		return err
	}
	if len(jobs) > maxPlan {
		return errors.New("column jobs exceed the worker plan limit")
	}
	packer := st4.Packer{}
	return readRecords(jobs, settings+1, func(job []byte) error {
		unit, ring, loop := readSettings(job)
		column := job[settings:]
		packed, err := packer.Pack(column, unit, ring, loop)
		if err != nil {
			return err
		}
		hash := hashOf(column)
		var length [4]byte
		binary.BigEndian.PutUint32(length[:], uint32(settings+len(hash)+len(packed)))
		for _, part := range [][]byte{length[:], job[:settings], hash[:], packed} {
			if _, err := os.Stdout.Write(part); err != nil {
				return err
			}
		}
		return nil
	})
}

func assembleColumns() error {
	data, err := os.ReadFile(packedFile)
	if err != nil {
		return err
	}
	packed := packedColumns{}
	err = readRecords(data, settings+hashSize+1, func(record []byte) error {
		unit, ring, loop := readSettings(record)
		hash := [hashSize]byte(record[settings:])
		packed[columnKey{hash, unit, ring, loop}] = record[settings+hashSize:]
		return nil
	})
	if err != nil {
		return err
	}
	ymxstoprg.Run(packed)
	return nil
}

type columnKey struct {
	hash             [hashSize]byte
	unit, ring, loop int
}

type packedColumns map[columnKey][]byte

func (p packedColumns) Pack(column []byte, unit, ring, loop int) ([]byte, error) {
	if bytes, ok := p[columnKey{hashOf(column), unit, ring, loop}]; ok {
		return bytes, nil
	}
	return (st4.Packer{}).Pack(column, unit, ring, loop)
}

func (packedColumns) Copies() bool { return false }

func readSettings(record []byte) (int, int, int) {
	return int(binary.BigEndian.Uint32(record)), int(binary.BigEndian.Uint32(record[4:])),
		int(int32(binary.BigEndian.Uint32(record[8:])))
}

func readRecords(data []byte, minimum int, visit func([]byte) error) error {
	for len(data) > 0 {
		if len(data) < 4 {
			return errors.New("short column record length")
		}
		length := int(binary.BigEndian.Uint32(data))
		data = data[4:]
		if length < minimum || length > len(data) {
			return errors.New("invalid column record length")
		}
		if err := visit(data[:length]); err != nil {
			return err
		}
		data = data[length:]
	}
	return nil
}
