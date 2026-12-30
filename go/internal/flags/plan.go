package flags

import (
	"errors"

	"github.com/odipar/ymxs/go/tool"
	"github.com/odipar/ymxs/go/ymxs"
)

// A Plan reads the tunes of a call and the settings of the packer, for a
// program that divides the packing over workers (go/wasm). A tool runs with
// it in the place of a packer: TuneFiles calls it before the first table is
// packed, and then ends the program. A wrong call or a wrong tune therefore
// ends the tool before the plan, with every check that the tool has.
type Plan func(t *tool.Tool, multi ymxs.Multi, packing Packing) error

// Pack returns an error: a plan does not pack a column.
func (Plan) Pack([]byte, int, int, int) ([]byte, error) {
	return nil, errors.New("a plan does not pack a column")
}

// Copies returns false.
func (Plan) Copies() bool {
	return false
}
