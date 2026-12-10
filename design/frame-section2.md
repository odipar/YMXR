### The frame

Requirement 3 sets the format: the play call runs a frame at a cost near
the plain player's writes, and the advance appends a write at a cost near
one store. A frame is a slot of the ring, `FRAME_MAX` bytes:

| Offset | Bytes | Field |
|---|---|---|
| 0 | 4 | the address of the register block, which init writes; 0 in the frame of the end of the tune |
| 4 | 32 | the register block as 0.36.0 has it: the word 56, the word -6 times n, and room for 14 words |
| 36 | 2 | the index of the next slot, which init writes |
| 38 | | the 68000 code of the frame's other writes, which ends in `jmp (a5)` |

- The advance emits a write to an MFP register as one instruction with the
  value as an immediate: `move.b #v,abs.w`, and `andi.b #v,abs.w` where a
  stop clears bits of a control register. A place's reset is `move.x
  #v,d16(a1)` after a `lea` of the handler inside a level-7 window, or
  `move.x #v,abs.l` where the frame writes one operand of a handler.
- A start is `jsr d16(a4)`, the call of a writer of the play call, with
  the start's values after the call. A writer pops the address of the
  values, opens a level-7 window, writes the values into the handler,
  aims the vector at it, closes the window and returns past the values.
  Four writers cover the shapes: the general handler; a square; the
  handler of one row; and one writer for the handlers of two and three
  columns and the counted handlers, whose columns' register and place
  operands are a fixed distance apart.
- The values of a start: the handler's address, each column's register,
  place at row 0 and loop cell, the loop word, the offset of the last
  row's place and that place where the handler counts, and the vector's
  word address. The several columns' writer writes column k's register
  and place k times a fixed distance into the handler, and its loop cell
  k cells past the first cell, whose offset in the handler is one of the
  values.
- The play call runs the code with a4 the core's first byte and a5 the
  address after it, writes the block with a jump into the plain player's
  unrolled writes, and moves the read index to the next slot.
- A frame's fixed costs are the read index against the write index, the
  jump into the code and back, the jump into the writes, and the next
  slot's index.

### The reads at play

- The place of a start with bit 5 of K at 0. The general handler's, a
  square's and the several columns' writers each have two entries: the
  first reads the row the running handler's place is at, out of the
  running handler, R and the place at row 0 after the call, or a square's
  half, bit 7 of its value; the second writes the source from row 0, for
  a start with bit 5 at 1 or after a source of one row.
- The control register of timers C and D: the call of a writer with the
  mask of the other timer's bits and the select after it, which reads,
  masks and writes the register inside a window.
- Stages 2 to 4 add the tests of decision 1, the claim's saves and the
  report.

### The size of a frame

`FRAME_MAX` is 432 bytes, of which the largest frame of stage 1 uses
308: 38 before the code; each of the four effects'
longest path, a stop (12 bytes), a start of a counted source of three
columns under `YMXR_PCREL=0` that reads the row at play (62), a count (6)
and a select (6); eight entries of the claim list (6 each); and the last
instruction (2).
