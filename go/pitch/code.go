package pitch

import "fmt"

// code is 68000 code with labels. A branch and a pea have a word that is the
// distance to a label, which is written when all labels are known.
type code struct {
	words  []uint16
	labels map[string]int
	fixes  []fix
}

type fix struct {
	at, from int
	label    string
	short    bool
}

func (c *code) at() int { return 2 * len(c.words) }

func (c *code) put(words ...int) {
	for _, word := range words {
		c.words = append(c.words, uint16(word))
	}
}

func (c *code) label(name string) { c.labels[name] = c.at() }

// far writes an instruction with a word for the distance to a label.
func (c *code) far(op int, label string) {
	c.put(op)
	c.fixes = append(c.fixes, fix{at: len(c.words), from: c.at(), label: label})
	c.put(0)
}

// near writes a branch with a byte for the distance.
func (c *code) near(op int, label string) {
	c.fixes = append(c.fixes, fix{at: len(c.words), from: c.at() + 2, label: label, short: true})
	c.put(op)
}

// word writes the offset of a label from the first byte of the program.
func (c *code) word(label string) {
	c.fixes = append(c.fixes, fix{at: len(c.words), from: 0, label: label})
	c.put(0)
}

func (c *code) bytes() ([]byte, error) {
	for _, one := range c.fixes {
		to, found := c.labels[one.label]
		if !found {
			return nil, fmt.Errorf("the program has no label %s", one.label)
		}
		distance := to - one.from
		if one.short {
			if distance == 0 || distance < -128 || distance > 127 {
				return nil, fmt.Errorf("%s is %d bytes from its branch", one.label, distance)
			}
			c.words[one.at] |= uint16(distance) & 0xFF
			continue
		}
		if distance < -32768 || distance > 32767 {
			return nil, fmt.Errorf("%s is %d bytes away", one.label, distance)
		}
		c.words[one.at] = uint16(distance)
	}
	out := make([]byte, c.at())
	for i, word := range c.words {
		out[2*i], out[2*i+1] = byte(word>>8), byte(word)
	}
	return out, nil
}

// The instructions of a program. a4 is a place in the period table, a5 the set
// and d1 the depth.
const (
	rts            = 0x4E75
	addDepth       = 0xD8C1 // adda.w d1,a4
	subDepth       = 0x98C1 // suba.w d1,a4
	addD0          = 0xD8C0 // adda.w d0,a4
	subD0          = 0x98C0 // suba.w d0,a4
	depthToD0      = 0x3001 // move.w d1,d0
	addDepthD0     = 0xD041 // add.w d1,d0
	twiceD0        = 0xD040 // add.w d0,d0
	readToSet      = 0x1B54 // move.b (a4),d16(a5)
	readD0         = 0x1014 // move.b (a4),d0
	d0ByteToSet    = 0x1B40 // move.b d0,d16(a5)
	d0ToSet        = 0x3B40 // move.w d0,d16(a5)
	readD4         = 0x1814 // move.b (a4),d4
	d4ByteToSet    = 0x1B44 // move.b d4,d16(a5)
	d4ToSet        = 0x3B44 // move.w d4,d16(a5)
	pastBound      = 0xB9CE // cmpa.l a6,a4
	ifPast         = 0x6500 // bcs.s
	ifNot          = 0x6400 // bcc.s
	nextHigh       = 0xD843 // add.w d3,d4
	nextBound      = 0x2C5B // movea.l (a3)+,a6
	push           = 0x487A // pea d16(pc)
	list           = 0x34FC // move.w #n,(a2)+
	endList        = 0x4252 // clr.w (a2)
	setToSet       = 0x1B6D // move.b d16(a5),d16(a5)
	immediateD0    = 0x303C // move.w #n,d0
	immediateToSet = 0x3B7C // move.w #n,d16(a5)
	addBase        = 0xD045 // add.w d5,d0
	branch         = 0x6000 // bra.s
)

// times moves a4 by n times the depth, for n from -15 to 15.
func (c *code) times(n int) {
	one, wide := addDepth, addD0
	if n < 0 {
		one, wide, n = subDepth, subD0, -n
	}
	if n > 8 {
		c.put(depthToD0, twiceD0, twiceD0, twiceD0, wide)
		n -= 8
	}
	switch n {
	case 1:
		c.put(one)
	case 2:
		c.put(one, one)
	case 3:
		c.put(depthToD0, twiceD0, addDepthD0, wide)
	case 4:
		c.put(depthToD0, twiceD0, twiceD0, wide)
	case 5:
		c.put(depthToD0, twiceD0, twiceD0, addDepthD0, wide)
	case 6:
		c.put(depthToD0, twiceD0, addDepthD0, twiceD0, wide)
	case 7:
		c.put(depthToD0, twiceD0, addDepthD0, twiceD0, addDepthD0, wide)
	case 8:
		c.put(depthToD0, twiceD0, twiceD0, twiceD0, wide)
	}
}
