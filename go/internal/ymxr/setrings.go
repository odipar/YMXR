package ymxr

import (
	"fmt"
	"math"
	"sort"

	"github.com/odipar/dtx/go/dtx"

	"github.com/odipar/ymxr/go/internal/report"
)

// Choosing the rings for the tables of a set (tools.md 4.7). The subtunes of
// a set share one workspace, which is as large as the largest state block
// needs (BINARIES.md 3.1). A tune with a smaller one can therefore use a
// larger ring, up to that size, without making the workspace larger.
//
// Each table is first packed without copies through all rings, as for a
// single tune (tools.md 4.2). Then each size of state block that was found is
// tried as the limit. Each tune uses the ring with the smallest table within
// the limit, and the result is the size of all tables plus the limit. The set
// uses the limit with the smallest result. With -copies, each tune is then
// packed again with copies through its ring, and that is used if it is
// smaller.

// ChooseRings returns the ring for each tune. The options of a tune have, for
// each ring, the size of the table and of the state block for its reader. A
// tune without options is an error.
func ChooseRings(options []map[int][2]int) ([]int, error) {
	seen := map[int]bool{}
	var budgets []int
	for i, one := range options {
		if len(one) == 0 {
			return nil, fmt.Errorf("tune %d has no ring to choose", i+1)
		}
		for _, cost := range one {
			if !seen[cost[1]] {
				seen[cost[1]] = true
				budgets = append(budgets, cost[1])
			}
		}
	}
	sort.Ints(budgets)
	var best []int
	least := int64(math.MaxInt64)
	for _, budget := range budgets {
		rings := make([]int, len(options))
		var tables int64
		fits := true
		for i := 0; i < len(options) && fits; i++ {
			ring, bytes := -1, math.MaxInt
			// from small to large, so of two equal tables the smaller ring is
			// used
			for _, one := range ascending(options[i]) {
				if cost := options[i][one]; cost[1] <= budget && cost[0] < bytes {
					ring, bytes = one, cost[0]
				}
			}
			fits = ring >= 0
			rings[i] = ring
			tables += int64(bytes)
		}
		if fits && tables+int64(budget) < least {
			least, best = tables+int64(budget), rings
		}
	}
	return best, nil
}

// ascending returns the rings of a tune, from small to large.
func ascending(option map[int][2]int) []int {
	rings := make([]int, 0, len(option))
	for one := range option {
		rings = append(rings, one)
	}
	sort.Ints(rings)
	return rings
}

// ForSet returns the tunes of a set, each packed through the ring that is
// chosen for the set. The choice is among the tables without copies that each
// tune has from the first packing. If there are several packers, the tune is
// packed with all of them through that ring. A tune that was packed through
// one selected ring does not have these tables, which is an error.
func ForSet(tunes []Written, packers []dtx.Packer, said *report.Report) ([]Written, error) {
	options := make([]map[int][2]int, len(tunes))
	for i, tune := range tunes {
		options[i] = map[int][2]int{}
		for ring, packed := range tune.Plain {
			options[i][ring] = [2]int{len(packed.Table), packed.State}
		}
	}
	rings, err := ChooseRings(options)
	if err != nil {
		return nil, err
	}
	live := 0
	if len(packers) > 1 {
		for i, tune := range tunes {
			payload, err := PayloadOf(tune.Plain[rings[i]].Table)
			if err != nil {
				return nil, err
			}
			live += payload.Live()
		}
	}
	count := &watched{said: said, total: live * len(packers)}
	every := make([]dtx.Packer, len(packers))
	for i, packer := range packers {
		every[i] = around(packer, count)
	}
	out := make([]Written, len(tunes))
	for i, tune := range tunes {
		packed, ok := tune.Plain[rings[i]]
		if !ok {
			return nil, fmt.Errorf("no table through a ring of %d", rings[i])
		}
		table := packed.Table
		if len(packers) > 1 {
			read, err := dtx.ReadDtx3(table)
			if err != nil {
				return nil, err
			}
			if table, err = dtx.WriteDtx3Period(read, every, tune.Unit, rings[i],
				tune.Multiple); err != nil {
				return nil, err
			}
		}
		tune.File, tune.Table = WithTable(tune.File, table), table
		out[i] = tune
	}
	return out, nil
}

// OfFiles reads the tune files of a set and packs each table again. If ring
// is Choose, the rings are chosen for the set. Otherwise each tune uses the
// nearest multiple of its period that the player can reach. The unit and the
// period multiple stay those of the file, but DTX7 packs a table of unit 4 at
// 2. A file that cannot be read is an error, with "subtune N: " and the
// message of the reader (writing.md 7).
func OfFiles(files [][]byte, packers []dtx.Packer, ring int,
	said *report.Report) ([]Written, error) {
	read := make([]File, len(files))
	payloads := make([]Payload, len(files))
	packs := 0
	for i, file := range files {
		one, err := Read(file)
		if err != nil {
			return nil, fmt.Errorf("subtune %d: %w", i+1, err)
		}
		payload, err := PayloadOf(one.Packed)
		if err != nil {
			return nil, fmt.Errorf("subtune %d: %w", i+1, err)
		}
		read[i], payloads[i] = one, payload
		if ring == Choose {
			packs += payload.Live() * len(packedAs(packers).ringsOf(payload.Live(),
				one.Table.Columns(), payload.Unit, payload.Multiple))
		} else {
			packs += payload.Live() * len(packers)
		}
	}
	count := &watched{said: said, total: packs}
	first := around(packers[0], count)
	every := make([]dtx.Packer, len(packers))
	for i, packer := range packers {
		every[i] = around(packer, count)
	}
	tunes := make([]Written, len(files))
	for i, one := range read {
		table := one.Table
		column := make([][]byte, table.Columns())
		for c := range column {
			column[c] = table.Column(c)
		}
		sourceRows, sourceBytes := 0, 0
		for _, source := range one.Sources {
			sourceRows += source.Rows()
			sourceBytes += len(dtx.WriteDtx1(source))
		}
		busy := busyOfFile(packers, one)
		unit := packedAs(packers).unitOf(payloads[i].Unit, said)
		multiple, live := payloads[i].Multiple, Live(column)
		plain := map[int]Packed{}
		var packed []byte
		if ring == Choose {
			var err error
			plain, err = Candidates(column, table.Rows(), table.Repeat(), busy, unit, multiple,
				packedAs(packers).ringsOf(live, len(column), unit, multiple), first, said)
			if err != nil {
				return nil, err
			}
			// any of the tables will do here, since it is replaced below
			packed = plain[sortedRings(plain)[0]].Table
		} else {
			at := packedAs(packers).ringOf(ring, live, len(column), unit, multiple)
			if at != ring {
				said.Note(packedAs(packers).ringNote(at))
			}
			var err error
			if packed, err = packTable(column, table.Rows(), table.Repeat(), busy, unit,
				multiple, at, every); err != nil {
				return nil, err
			}
		}
		tunes[i] = Written{File: WithTable(files[i], packed), Repeat: table.Repeat(),
			Table: packed, Frames: table.Rows(), Unit: unit, Multiple: multiple,
			Sources: len(one.Sources), SourceRows: sourceRows, SourceBytes: sourceBytes,
			Plain: plain}
	}
	if ring == Choose {
		return ForSet(tunes, packers, said)
	}
	return tunes, nil
}

// SaySet writes the heading of the report for a set: the number of tunes, the
// size of their tables, and the largest state block (tools.md 4.7).
func SaySet(said *report.Report, set []Written) error {
	tables, state := 0, 0
	for _, tune := range set {
		tables += len(tune.Table)
		one, err := State(tune.Table, tune.Pairs)
		if err != nil {
			return err
		}
		if one > state {
			state = one
		}
	}
	said.Say(fmt.Sprintf("the set: %s, the tables %s, the state block %s",
		report.Count(len(set), "tune", "tunes"), report.Count(tables, "byte", "bytes"),
		report.Count(state, "byte", "bytes")))
	return nil
}

// Report writes the packing report of a tune. chose is the text on how the
// ring was chosen (tools.md 4.5).
func Report(said *report.Report, written Written, chose string) error {
	return packed(said, written, chose)
}
