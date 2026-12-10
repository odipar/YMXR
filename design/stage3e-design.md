# Pass 3e of odipar/YMXR#473: the host's frame length and the timer schedule

Decisions 11, 13 and 14 as the user revised them: the tools model the
timers, and the 68k reads their answer, the timer schedule, as a column
of the frame data. Following is pass 3a's model at the advance; tracking
the model row by row, the fallback.
Times are MFP cycles, L a frame's length, L0 the tune's nominal length
(2,457,600 over its rate), c_f = f L the play call of frame f.

## 1. The ring's header (decision 11)

| offset | size | field |
|---|---|---|
| 0 to 15 | | as 0.33.0: the ring, its bytes, the two indices, busy |
| 16 | long | L, whole MFP cycles; 0 for L0 |
| 20 | word | L's fraction, 1/65,536 of a cycle |
| 22 | word | 0 |

Init reads 16 and 20 at each subtune's init; the header without a host is
24 bytes in the workspace with L 0. The rig writes L0, or the length
`-length<cycles>` names (49100.24, or L0 + 1%), and places its play calls
L apart.

## 2. The fraction (decision 13)

WS_LF, WS_NF, FX_TF and FX_SF are words of 1/65,536 of a cycle. A byte
operation becomes the word operation of the same cycles; the model grows
by 4 bytes. The rig compares halts with no slack at every rate.

## 3. Which subtunes have the column: the rule the tools apply

1. Run the exact MFP model at L0 over the first pass and one pass of the
   loop. A *read* is a read of an effect's select by frame code before
   the frame writes it; its *answer* is 0 (the timer halted) or not.
2. Run following on the same frames (the buffered player without a
   schedule). An effect whose answer differs at some read is a
   *scheduled effect*. A subtune without one has no block and runs
   following at 3a's cost.
3. A subtune with a schedule runs no following: run it with the schedule
   of those effects, and add each effect a read then finds wrong, until
   none does.
4. The schedule column: at row r, bit e is 1 where the exact model halts
   scheduled effect e's timer between play calls r - 1 and r. Where a row
   of the loop's second pass gets other bits than its first, bit 0 of the
   block's byte 1 selects tracking (5); the column is in the table, unread.
5. Margins. For each read of a scheduled effect: m, the cycles from the
   read's play call to the nearest halt whose crossing changes the
   answer, and n, the frames since the timer's last restart (a select of
   the stopped timer). A host Δ = L - L0 off moves that halt by n Δ
   against the play call. tau = min over reads of (m - G) / n, 4,095
   cycles at most; a host with |Δ| <= tau needs no correction. tau of 1%
   of L0 or more covers a host 1% off.

## 4. The block and the column: a format for stage 5

Bound tune: bit 4 of byte 10 marks a buffered build with a schedule block,
8 bytes on a long at I + 4S, after the source index; the claim list and
the cut index follow it. The tune file (stage 5): version 17, a long at
28 the block's offset, the source index at 32; the name offset is below
4,096, which bit 4 needs (I + 4S is at most 540).

| offset | size | field |
|---|---|---|
| 0 | byte | the scheduled effects, bit e for effect e |
| 1 | byte | bit 0: the loop's halts differ from the first pass's (5) |
| 2 | word | G (decision 12), 0 in the rig |
| 4 | word | tau, 1/16 of a cycle a frame, 65,535 at most |
| 6 | word | 0 |

The column is the table's last, column C - 1, past the version's columns:
one byte a row, bits 3 to 0 the halts of effects 3 to 0, bits 7 to 4 0. It
shares the table's R, RR, unit and ring; DTX packs it with the others,
a run of 0 between halts. A reader of the version's columns treats C - 1
as the column count. The rig builds it as the packer will: the exact
model's halts written into the table's text, `dtx-write` at the table's
variant, unit, ring and copies, `dtx-package` for the image.

## 5. The 68k

- No block: following. Init does not scan; each site is written as
  without tracking (ymxr_mnone).
- A block with bit 0, or |Δ| above tau: tracking, the fallback
  (ymxr_mscan; review3's restore of the control column's read stays with
  it). The column is not read.
- Otherwise the schedule: init writes the head's count of the model as a
  call of ymxr_bsch (the row's column into d1, its halts cleared into the
  selects, and the flags of a count below 0, so the model's pass does not
  run) and FX_TRK $80 for each scheduled effect. Per frame: 54 cycles of
  the 68k over 3a's head and 15 to 18 of decoding the column (DTX3 to
  DTX5, measured), and no following; per halt about 30 more.
  ymxr_mscan's scan and its writes go for this path.

## 6. The correction (designed, not built)

Where |Δ| is above tau, a near halt (within n Δmax + G of a play call)
moves a frame. Stage 5 marks it in bits 7 to 4 of the column at the
earlier of the two rows, with n and m in two more columns, a run of 0
elsewhere: the advance computes n Δ (one muls) against m at that row and
clears the select there or a frame later (a pending bit, applied by the next
frame's read). Cost: two columns' decoding each frame, about 100 cycles
at a marked row. Until then such a host runs the fallback of 5.
