# Decision 2's bound on five tunes of the kit (odipar/YMXR#473)

Step 2 of decision 20: the bound on the tunes that miss it at 867626a.
Copies under kb: base is `git archive` of 867626a (buffered-473-wip),
and each other copy is base with some of the patches in kb/patch,
applied by kb/mkfix.py (kb/mkpatch.sh writes the patch files out of
it). The worktree and the branch are as they were. Plain reference:
2628548. Of the copies, base, tree, fx/j, fx/s and fx/t are kept;
`python3 kb/mkfix.py COPY LETTERS` on an archive of 867626a rebuilds
the others.

The chosen set is A, B, C, F, G, I, J and K, one patch against 867626a:
kb/patch/kit-bound-set.patch (copy kb/fx/t). The set first chosen, A,
B, C, E, G and J (kb/patch/kit-bound-set-with-e.patch, copy kb/fx/s),
fails `-map -ticked` through E (see E and Correctness). Under decision 21
a tune within about 100 cycles of the bound counts as within, and a
change under about 100 cycles is neither a saving nor a regression.

Every figure is judged at F 398, the F of 867626a; every run measured F
398.

## How it was measured

- kb/rig.sh runs the rig of a copy. `-map -split` and `-map -split -abs`
  on the five tunes give each tune's cost over the plain call;
  kb/margins.py reads the over and the margin out of the table at F
  398. The table's percentages have one decimal, so an over on average
  is to about 2 cycles and an over at most to 0.05% of the plain call's
  most (2 to 4 cycles on these tunes).
- kb/prof.py runs the same pair of a tune and splits each frame's cycles
  by routine, from each `ymxr_` label to the next; `slot` is the frame's
  code in the ring and `core` the core's code before its first label. Its
  figures are exact. The breakdowns below and the figures marked "exact"
  are prof.py's.
- Each run prints the F it measures. Every copy below measures F 398.

At 867626a, with `-map` (exact):

| tune | build | bound | over | allowed |
|---|---|---|---|---|
| four-timers | PCREL | at most | 2,362 | 2,204.4 |
| four-timers | -abs | at most | 2,428 | 2,184.4 |
| mapped | PCREL | at most | 3,144 | 2,900.4 |
| mapped | -abs | at most | 3,100 | 2,898.8 |
| counted | -abs | at most | 2,784 | 2,676.4 |
| voices | -abs | at most | 3,796 | 3,435.6 |
| copy-from-frame | -abs | average | 1,222.5 | 1,207.2 |

These are the brief's figures to within 3 cycles.

## The frames past the bound

A deferred start does not arm, switch or start in any of these frames,
and none is a recut or a remap while a start is pending: no routine of
deferred.S, cut.S or lookup_remap.S runs in them. The cost-phase list
(the lazy switch and the others) does not apply: the cost is in starts,
selects and the register block of ordinary frames.

Each table lists the routines whose advance and play call cost more than
the plain call, then the plain call's routines that the buffered player
replaces. Cycles of one frame at 867626a.

### four-timers

Frames: 30 and every 90th after it (120, 210, and so on); in 930, 1920
and 2910 the DTX decoder costs 44 cycles more. Each such frame stops
the four timers and starts four sources: a square on effect 0, a
general source on effects 1 and 3 whose rows reset the place, and a
source of one row on effect 2; it writes four selects, two of them to
the control register of timers C and D, and 14 registers.

Frame 30, `-abs`: advance 5,092, play 1,758, plain 4,422, over 2,428
(PCREL, frame 930: 2,362).

| routine | advance | play | plain | over |
|---|---|---|---|---|
| ymxr_etick, the general starts' calls and values | 424 | 0 | 0 | 424 |
| ymxr_bframe, the register block of 14 registers | 0 | 420 | 0 | 420 |
| other (the decoder and the frame's code) | 760 | 366 | 760 | 366 |
| ymxr_tick1_pz and ymxr_tick3_pz, the place read at play | 0 | 356 | 0 | 356 |
| ymxr_esquare, ymxr_ps0, ymxr_psrow0, the square | 148 | 166 | 0 | 314 |
| ymxr_eone and ymxr_pone, the source of one row | 76 | 138 | 0 | 214 |
| ymxr_pcdd and ymxr_pcdc, the shared register | 0 | 228 | 0 | 228 |
| the ring's head and end (F) | 314 | 84 | 0 | 398 |
| ymxr_tick1_put and ymxr_tick3_put, the plain starts | 0 | 0 | 300 | -300 |
| ymxr_tick0_square, ymxr_tick2_one | 264 | 0 | 410 | -146 |
| ymxr_tick1_sel and ymxr_tick3_sel | 230 | 0 | 274 | -44 |
| the rest: stops, counts, the other two selects | | | | 198 |

The plain call writes each start into its handler and aims the vector
inside the tick's code (ymxr_tick1_put, 154 cycles), and writes each
shared select by a read, a mask and a write at level 7 inside
ymxr_tick1_sel and ymxr_tick3_sel. The buffered player splits each of
these into a call and its values in the advance and a writer at play: a
call of a writer costs about 38 cycles (`jsr d16(a4)`, the pop of the
return address and `jmp (a2)`) and its level-7 window about 50. A
general start whose row resets the place appends the running handler, R
and the place at row 0 (ymxr_erow through the model, ymxr_brun), which
the writer at play reads back. The 14 registers cost the block 24 cycles
each at play. A start costs the buffered player 170 to 250 cycles more
than the plain one; four starts and two shared selects in one frame put
it past the bound.

### mapped

Frames: 0, which sets the at most, and 66 others from 48 on (48, 112,
176, 192, 240 and so on), 212 cycles below frame 0 and with the same
starts. Frame 0 starts three sources through transformations, one of
one column (ymxr_elk) and two of several (ymxr_elkind, the map's columns
in ymxr_lwmap), and a square through a transformation (ymxr_elsquare);
with the deferred start the advance computes the anchor of each start
(ymxr_banchor); one select goes to the shared register.

Frame 0, PCREL: advance 7,972, play 1,428, plain 6,218, over 3,182
(`-abs`: 3,186).

| routine | advance | play | plain | over |
|---|---|---|---|---|
| ymxr_banchor, the anchors | 660 | 0 | 0 | 660 |
| ymxr_lwmap, the map's columns | 466 | 0 | 34 | 432 |
| ymxr_elkind and ymxr_elk, the calls and values | 600 | 0 | 0 | 600 |
| ymxr_pl0 and ymxr_pk0, the writers | 0 | 534 | 0 | 534 |
| ymxr_lkind and ymxr_p_lookup_1, the lookup's kinds | 1,350 | 0 | 1,014 | 336 |
| other | 1,048 | 278 | 1,048 | 278 |
| ymxr_bframe, the register block | 0 | 252 | 0 | 252 |
| ymxr_elsquare, ymxr_ps0, ymxr_psrow0, the square | 132 | 166 | 0 | 298 |
| ymxr_pcdd | 0 | 114 | 0 | 114 |
| ymxr_lwindow and ymxr_lkwindow, the plain starts | 0 | 0 | 1,142 | -1,142 |

The plain call writes each start through a transformation inside a
level-7 window (ymxr_lwindow, ymxr_lkwindow). The buffered player
appends the call and the values (the instance, the page byte, each
column's register, place and loop cell) and writes them at play. The
anchor exists only in the buffered player's model: 220 cycles a start,
48 of them two 8-bit shifts for a sign extension and 48 two clears;
after the anchor each start tests the list of recuts (14 cycles).

### counted

Frames: 48, then 944, 1904 and 2864. Frame 48 starts a counted source
of two columns through the several columns' handler (ymxr_widestart) and
a square, and writes both selects of the shared register.

Frame 48, `-abs`: advance 6,730, play 1,750, plain 5,696, over 2,784.

| routine | advance | play | plain | over |
|---|---|---|---|---|
| other | 984 | 366 | 984 | 366 |
| ymxr_wstart_handler, the start's slots | 696 | 0 | 402 | 294 |
| ymxr_eat, the call of the writer | 168 | 0 | 0 | 168 |
| ymxr_pw0, ymxr_pw1, ymxr_pwc0, ymxr_pwend, the writer | 0 | 822 | 0 | 822 |
| ymxr_widestart | 522 | 0 | 480 | 42 |
| ymxr_esquare, ymxr_ps0, ymxr_psrow0, the square | 148 | 166 | 0 | 314 |
| ymxr_tick1_square, the plain square | 146 | 0 | 244 | -98 |
| ymxr_pcdd and ymxr_pcdc | 0 | 228 | 0 | 228 |

### voices

Frames: 32 of the 3,000, in runs of five 64 frames apart from frames
32, 480, 992, 1440, 1952, 2400 and 2912; in 992, 1952 and 2912 both
calls cost 182 cycles more. Frame 32 starts four sources of several
columns and writes both selects of the shared register.

Frame 32, `-abs`: advance 8,826, play 2,382, plain 7,412, over 3,796.

| routine | advance | play | plain | over |
|---|---|---|---|---|
| ymxr_wstart_handler, the starts' slots | 3,514 | 0 | 2,792 | 722 |
| ymxr_pw0, ymxr_pw1, ymxr_pwc0, ymxr_pwend, the writers | 0 | 1,524 | 0 | 1,524 |
| other | 760 | 366 | 760 | 366 |
| ymxr_eat, the calls of the writers | 224 | 0 | 0 | 224 |
| ymxr_pcdd and ymxr_pcdc | 0 | 228 | 0 | 228 |
| ymxr_bframe | 0 | 180 | 0 | 180 |
| ymxr_widestart | 792 | 0 | 736 | 56 |
| ymxr_waimed | 344 | 0 | 408 | -64 |

The plain call writes the slots of a several-column handler and aims the
vector at the start (ymxr_widestart, ymxr_wstart_handler). The buffered
player appends each slot's register, place and loop cell, and at each
start of 867626a saves and restores d1 and d4 around ymxr_eat (52
cycles), moves R and the effect into them, and computes the model's
first register (FX_BSEL) out of the map's row and then the same row
again for the aim of a counted source of two or three columns: about 150
cycles a start that the plain call does not spend.

### copy-from-frame

The miss is on average. The tune repeats a cycle of four frames (4 to 7
in the first 8), each of which runs ymxr_bcxon, the advance's test of
copy from frame: 124, 124, 212 and 124 cycles. In three of the four
frames the test ends at bit 7 of ymxr_xnew, after the routine has saved
and restored d3 and a2 (52 cycles).

`-abs`: over 1,222.5 on average against 1,207.2.

## The fixes

Patches against 867626a in kb/patch; k-one-row-level.patch applies after
f-one-row.patch. Each applies alone and assembles; A to G give kb/tree
(the seven), all ten give kb/fx/j (the ten), A, B, C, E, G and J give
kb/fx/s (kit-bound-set-with-e.patch), and A, B, C, F, G, I, J and K
give kb/fx/t (the chosen set, kit-bound-set.patch). Every fix changes
buffered code alone, and for kb/tree, kb/fx/j, kb/fx/e, kb/fx/s and
kb/fx/t:

- the plain cores are byte for byte as at 2628548 (131 cores compared);
- the 64 buffered variants and the two buffered SNDH cores assemble;
- every buffered core lies before ymxr_handlers with the tail as at
  867626a (map 10,110, map `-abs` 10,274, map with the deferred start
  19,648, and `-abs` 19,818);
- no pc-relative reference is past 32,760 bytes;
- the changed sources pass the style check of STRUCK.md.

The preparation stays in the advance, and the advance does not read or
write the chip or the MFP (the rig's `-split` and `-ticked` check each
advance for it).

The saving of a fix alone is measured against 867626a, at F 398, before
the wipe of /private/tmp for A to D, F and G (prof.py, exact), and on
the copy kb/fx/e for E; I and J come out of the ten with and without
them. Sizes are of the `-map` buffered core and of the `-map` core with
the deferred start, against 42,764 and 58,504 bytes at 867626a.

### A. The test of copy from frame (a-copy-test.patch)

ymxr_bcxon saved d3 and a2 before it tested bit 7 of ymxr_xnew, the bit
set where the frame read the records, and restored them on the exit at
that bit. The save now comes after the test. 0 bytes; the path past the
test costs 2 cycles less.

- copy-from-frame `-abs`: 1,222.5 to 1,181.5 over on average (-41.0,
  exact; allowed 1,207.2); at most 1,958 to 1,904.

### B. The start of several columns (b-wide-start.patch)

- ymxr_eat reads R out of FX_ROWS of the record and the effect out of
  d6 on the path that reads the row at play; ymxr_widestart drops the
  save and the restore of d1 and d4 around the call and the two moves
  into them. The path at row 0, which the starts of these frames run,
  costs 72 cycles less; the path that reads the row saves d1 alone and
  costs 8 less.
- The model's first register (FX_BSEL) of a target of several registers
  comes out of the row of the map that the aim computes; at 867626a the
  start computed the row twice, once for FX_BSEL and once for the aim.

-56 bytes, both cores.

- voices `-abs`: at most 3,796 to 3,188 (-608, exact; allowed 3,435.6);
  on average 469.9 to 458.8.
- counted `-abs`: at most 2,784 to 2,538 (-246, exact; allowed 2,676.4).

### C. The anchor of a start (c-anchor.patch)

- ymxr_banchor extends the sign of bit 23 by `swap`, `ext.w`, `swap` (12
  cycles) in place of two 8-bit shifts (48), and writes FX_AO and FX_AR
  from a register cleared once.
- With the deferred start, the test of the list of recuts after a start
  whose row leaves the select as it is moves from ymxr_tick*_now into the
  exit of ymxr_banchor where the anchor is clear: a start whose row resets
  the timer and the place skips it. Without the deferred start _now
  keeps the test.

0 bytes, -52 with the deferred start.

- mapped: at most 3,144 to 2,946 PCREL and 3,100 to 2,902 `-abs` (-198
  each, exact); on average -12.4.

### D. The starts through a transformation (d-lookup-start.patch)

- ymxr_elk and ymxr_elkind write FX_BLOOK and FX_BSEL by one word write,
  and ymxr_elk reads the target once.
- ymxr_elkind keeps the loop word in d0, which it does not write after
  the entry, in place of a copy in d7 that it saved and restored; the
  descriptor's offset from ymxr_bbase is a word subtraction through a1
  in place of `pea` and `sub.l (sp)+`; the one-column row of the map is
  built on the stack by `clr.w` and `move.b` in place of `lsl.w #8`.
- The column of a slot is a multiple of the stride, `mulu` (38 cycles at
  least): ymxr_lwmap and the emission of a slot's values (EWDATA) skip
  it where the column is 0. A column other than 0 costs the test, 8
  cycles. EWDATA grows by 2 bytes, so a `bra.s` in ymxr_bcopywide
  becomes `bra.w`.

+34 bytes, both cores.

- mapped: at most 3,144 to 3,052 PCREL and 3,100 to 3,008 `-abs` (-92
  each, exact); on average -4.8.
- voices `-abs`: at most 3,796 to 3,720 (-76, exact).

### E. One write for both selects of the shared register (e-shared-select.patch)

Timer D's select (effect 1) comes before Timer C's (effect 3) in the
frame procedure. D's select writes the offset of its call in the slot
into BS_COUNT, the slot's word for the count of the register block. The
frame's end writes the count there, -6 times the words, 0 or less; init
and the frame of the tune's end write 0. So from the head of the advance
to D's select the word is 0 or less, and after it greater than 0. C's
select tests the word. Where it is greater than 0, C's select writes
`bra.s` over D's call and its word and appends one `move.b #(C << 4) |
D` to the control register in place of its call; after the two calls
the register is that value, so the state after the play call is as
before. Otherwise C's select appends its call as at 867626a.

To keep each effect's `_done` within the sync's `bne.s` of its select
(127 bytes), the square's reset in `_sel` loads its address with `lea`
in place of `pea`, and ymxr_bxrun gains an entry for each effect that
loads the record. `_done` is 118, 124, 118 and 126 bytes past `_sel` for
effects 0 to 3 (867626a: 126, 124, 126 and 126), so the `bne.s` at byte
4 of `_sel` reaches it with a displacement of 120 at most.

+34 bytes, both cores.

The first version of E kept the address of D's call in a long that the
head of the advance cleared: 28 cycles in every frame, and the rig
measured F 426. With the word in the slot, a frame without a select of
Timer C or D costs no cycle more, and the rig measures F 398 again. In
a frame where the select does not merge, the advance costs 20 cycles
more for D's select (`move.w a6,d0`, `sub.w a2,d0`, `move.w
d0,BS_COUNT(a2)`) and 24 more for C's (`tst.w BS_COUNT(a2)` and a
`bgt.w` that does not branch); the play call is as at 867626a.

- four-timers: at most 2,362 to 2,222 PCREL (-140) and 2,428 to 2,291
  `-abs` (-137).
- counted `-abs`: at most 2,784 to 2,649 (-135).
- mapped: at most +21 PCREL and +20 `-abs`. Frame 0 writes D's select
  alone, which does not merge.
- copy-from-frame `-abs`: +4 on average.

E fails `-map -ticked` on four-timers (frame 30), counted (frame 48)
and voices (frame 32), the frames where the two selects merge: the rig
compares the play call's writes to the MFP with the plain call's, and
the plain call writes the control register twice where E writes it
once. The register's value after the call is the same. E also moves the
write of Timer D's select from D's point in the play call to C's, so a
tick of Timer D between the two points runs on D's select of the frame
before. E needs a decision on the design row of #473 that has the play
call write the shared register by a read, a mask and a write at each
select, and on the rig's check; until then it stays out of the set.
The rework above came before decision 21; e-shared-select.patch is the
reworked version, and the first version was lost in the wipe.

### F. A writer of a source of one row for each effect (f-one-row.patch)

A start of a source of one row appended a call of ymxr_pone with the
handler's address, the register, the row and the vector (ymxr_eone).
Each effect now has a writer, ymxr_pone_effect0 to 3, with the handler
and the vector as constants; the frame's code appends the call and two
bytes. ymxr_pone stays for the deferred start and the lookup.

+80 bytes, both cores.

- four-timers: at most 2,362 to 2,276 PCREL and 2,428 to 2,342 `-abs`
  (-86 each, exact).

### G. The arming's test without the deferred start (g-mark-test.patch)

EMARK, the head of a followed start, tested WS_ARMING in every core with
the lookup. Init clears WS_ARMING only with the deferred start, and every
other test of it is under `YMXR_DEFER`; in a `-map` core without the
deferred start the test read a byte of the workspace that init leaves
as the host wrote it. The test is now under `YMXR_DEFER`.

-160 bytes without the deferred start, 0 with it.

- four-timers (a core without the deferred start): at most -20, PCREL
  and `-abs` (exact).

### I. The shared register's writer (i-select-writer.patch)

ymxr_pcdd and ymxr_pcdc keep the status register in d0 in place of the
stack, read the select by `or.b 1(a2)` and return by `jmp 2(a2)`: 104
cycles in place of 114. The register is still read, masked and written
once inside the window. +4 bytes.

- The ten without I: mapped at most +6 PCREL and +13 `-abs`,
  copy-from-frame `-abs` +3 on average; four-timers is as with I, its
  frame merges both selects.

### J. The level of the start's writers in a register (j-writer-level.patch, k-one-row-level.patch)

A writer of a start opened its window by `move.w sr,-(sp)` and closed it
by `move.w (sp)+,sr`, 30 cycles. The general handler's writers (both
entries) and the square's (ymxr_ps, ymxr_psh, ymxr_ps0) keep the level
in d1, which they and ymxr_prow leave as it is: 18 cycles, 12 less a
start. PAIMD is PAIM with the level out of d1. After F, each effect's
writer of one row keeps it in d0 (k-one-row-level.patch). 0 bytes.

- The ten without J and K: four-timers at most +50 PCREL and +49
  `-abs`, mapped +12 PCREL and +13 `-abs`.

## The five tunes after the fixes

At F 398, `-map`, from the rig's tables (to the precision of
margins.py; 867626a exact): the over and, in brackets, the margin to
the bound, in bold where the tune is past it. Average for
copy-from-frame, at most for the others. Every run measured F 398.

| copy | four-timers PCREL | four-timers -abs | mapped PCREL | mapped -abs | counted -abs | voices -abs | copy-from-frame -abs |
|---|---|---|---|---|---|---|---|
| 867626a | 2362 (**-158**) | 2428 (**-244**) | 3144 (**-244**) | 3100 (**-201**) | 2784 (**-108**) | 3796 (**-360**) | 1222.5 (**-15**) |
| E alone | 2222 (**-17**) | 2291 (**-107**) | 3166 (**-265**) | 3120 (**-221**) | 2649 (28) | 3660 (**-225**) | 1226.8 (**-20**) |
| the seven, A to G | 2118 (86) | 2184 (0.4) | 2872 (29) | 2832 (67) | 2398 (278) | 2954 (482) | 1191.2 (16) |
| the ten, A to G, I, J, K | 2068 (136) | 2135 (50) | 2853 (48) | 2807 (92) | 2387 (290) | 2954 (482) | 1188.0 (19) |
| the ten without A | 2068 (136) | 2135 (50) | 2853 (48) | 2807 (92) | 2387 (290) | 2954 (482) | 1226.8 (**-20**) |
| the ten without B | 2068 (136) | 2135 (50) | 2853 (48) | 2807 (92) | 2632 (45) | 3562 (**-126**) | 1188.0 (19) |
| the ten without C | 2068 (136) | 2135 (50) | 3053 (**-153**) | 3007 (**-108**) | 2387 (290) | 2954 (482) | 1188.0 (19) |
| the ten without D | 2068 (136) | 2135 (50) | 2947 (**-46**) | 2901 (**-2**) | 2387 (290) | 3030 (406) | 1181.5 (26) |
| the ten without E | 2186 (19) | 2255 (**-71**) | 2834 (66) | 2788 (110) | 2506 (170) | 3076 (360) | 1181.5 (26) |
| the ten without F and K | 2168 (37) | 2233 (**-49**) | 2853 (48) | 2807 (92) | 2387 (290) | 2954 (482) | 1188.0 (19) |
| the ten without G | 2091 (113) | 2157 (27) | 2853 (48) | 2807 (92) | 2387 (290) | 2977 (459) | 1188.0 (19) |
| the ten without I | 2068 (136) | 2135 (50) | 2859 (41) | 2820 (79) | 2387 (290) | 2954 (482) | 1191.2 (16) |
| the ten without J and K | 2118 (86) | 2184 (0.4) | 2865 (35) | 2820 (79) | 2398 (278) | 2954 (482) | 1191.2 (16) |

four-timers `-abs` with the seven is 2,184 exact against 2,184.4.

The chosen set, A, B, C, F, G, I, J and K, and the set first chosen,
with E:

| copy | four-timers PCREL | four-timers -abs | mapped PCREL | mapped -abs | counted -abs | voices -abs | copy-from-frame -abs |
|---|---|---|---|---|---|---|---|
| the chosen set | 2186 (19) | 2255 (**-71**) | 2922 (**-21**) | 2882 (17) | 2506 (170) | 3152 (284) | 1175.0 (32) |
| A, B, C, E, G, J | 2168 (37) | 2233 (**-49**) | 2953 (**-52**) | 2907 (**-8**) | 2387 (290) | 3030 (406) | 1184.7 (23) |

At F 398 the rig's check counts four-timers `-abs` (71 past) and mapped
PCREL (21 past) of the chosen set as past the bound; under decision 21
all five tunes are within. The seven are within by the rig's check:
four-timers `-abs` by 0.4 cycles, the others by 16 or more.

## The bound set

The rig's `-map -split` and `-map -split -abs` on every tune of the run
(the kit, ym/test, ym/square-sync, ym/rhyme and the rig's `-map`
fixtures), at F 398, tunes within by the rig's check:

| copy | `-map -split` | `-map -split -abs` |
|---|---|---|
| 867626a | 94 of 102 | 92 of 103 |
| the ten | 97 of 102 | 99 of 103 |

With the ten, the margin of one tune shrinks by more than the noise:
a-cut-past-row-0-that-excludes-the-repeat-row by 8 cycles at most (12
`-abs`), under decision 21 neither a saving nor a regression. Past at
867626a and with the ten:

- copy-from-frame-replaced-and-replacing (on average; at most `-abs`
  at 867626a only), and four-sources-through-256-entries (PCREL at
  most; 39 past with the ten, 492 at 867626a);
- deferred-starts-under-a-cut-at-1, recuts-while-a-start-is-pending
  and deferred-starts-under-a-cut-through: their margins move by 18
  cycles at most against 867626a.

The bound set of the chosen set and of the ten without E is not
measured; the commands for the chosen set are in kb/jobs-remaining.txt.
The chosen set is the ten without D and E. With the ten, no tune
outside the five lost more than 12 cycles of margin.

## Correctness

The chosen set (kb/fx/t), on the kit's 29 tunes and the 20 of
s4impl/fix (wrong-version is left out, the binder rejects it):

- `-map -ticked`: 48 tunes, 8,420,276 ticks; each frame, each tick and
  6,022 values written into a register block play as the plain player,
  and no advance reads or writes the chip, the MFP or a timer's vector.
- `-map -ticked -abs`: running at the hand-over, log
  kb/logs/tk-fx-t-map-abs.log.
- `-map -advance` and `-map -advance -abs`: not run; the commands are in
  kb/jobs-remaining.txt.
- cores473: the 131 plain cores are byte for byte as at 2628548.
- bvar: the 64 buffered variants and the two buffered SNDH cores
  assemble.
- reachall: no pc-relative reference past 32,760 bytes.
- tails: every buffered core lies before ymxr_handlers, with the tails of
  867626a; the `-map` core is 42,632 bytes (-132), and 58,480 (-24)
  with the deferred start.

The set first chosen, with E (kb/fx/s), fails `-map -ticked` on
four-timers (frame 30), counted (frame 48) and voices (frame 32): the
frames where E merges the two selects write the control register once
in place of twice. Its other checks (cores473, bvar, reachall, tails)
pass.

## Ranking

By the largest saving at most on the five tunes (cycles, at F 398),
against the bytes of the `-map` buffered core (with the deferred start
where it differs). The rule of the set: a fix stays out where it saves
under about 100 cycles on every tune and adds code, and a fix that
fails `-ticked` stays out.

| fix | saving | bytes | chosen |
|---|---|---|---|
| B | voices 608, counted 246 | -56 | yes |
| C | mapped 198 | 0 (-52) | yes |
| E | four-timers 140, counted 135, voices 122; mapped +20 | +34 | no: fails `-ticked` |
| D | mapped 92, voices 76 | +34 | no |
| F | four-timers 86 | +80 | yes |
| J | four-timers 50, mapped 13 (in the ten) | 0 | yes |
| A | copy-from-frame 41 on average | 0 | yes |
| G | four-timers 20 | -160 (0) | yes |
| I | four-timers 20 without E, mapped 6 to 13 | +4 | yes |
| K | four-timers 12, after F | 0 | yes |

A, J, G and K save under 100 cycles and do not add code; G removes 160
bytes and a read of a byte of the workspace that init does not write
without the deferred start. Without E, four-timers `-abs` needs F, I, J
and K together: their savings add up to about 155 cycles (F 86, J and K
49, I 20 by count of cycles), and without them it is more than 100
cycles past. F adds 80 bytes and I 4. D saves 92 cycles on mapped and
stays out: mapped is 21 past without it.

Which sets bring all five within:

- By the rig's check at F 398: the seven (four-timers `-abs` by 0.4
  cycles), the ten, and the ten without G, I or J. Each has E.
- Under decision 21, also the chosen set (four-timers `-abs` 71 past,
  mapped PCREL 21 past), the ten without E or without D, and A, B, C,
  E, G and J.
- Every set without B or C misses by more than 100 cycles: without B
  voices `-abs` by 126, without C mapped by 153. Without A
  copy-from-frame `-abs` is 20 past on average, within under decision
  21.

## Summary

- The five tunes miss the bound in ordinary frames of starts, selects and
  the register block; none of them is a deferred event, so the
  cost-phase list does not apply.
- The chosen set t is A, B, C, F, G, I, J and K:
  kb/patch/kit-bound-set.patch against 867626a, tree kb/fx/t. The
  `-map` core is 132 bytes smaller (24 with the deferred start).
- Dropped: E, which fails `-map -ticked` (it writes the shared control
  register once where the plain player writes it twice) and needs a
  decision on the design row; D, which saves 92 cycles on mapped and
  adds 34 bytes.
- The five tunes with t at F 398, over against allowed: four-timers
  2,186 / 2,204.4 PCREL and 2,255 / 2,184.4 `-abs` (71 past), mapped
  2,922 / 2,900.4 PCREL (21 past) and 2,882 / 2,898.8 `-abs`, counted
  `-abs` 2,506 / 2,676.4, voices `-abs` 3,152 / 3,435.6,
  copy-from-frame `-abs` 1,175.0 / 1,207.2 on average. Under decision
  21 all five are within. With E in place of D, F, I and K (A, B, C, E,
  G and J) the misses are 49 and 52; with all ten fixes all five are
  within by the rig's check.
- Correctness of t: `-map -ticked` passes on the kit and s4impl/fix;
  cores473, bvar, reachall, tails and the style check pass.
- Remaining: `-map -ticked -abs` (running, kb/logs/tk-fx-t-map-abs.log),
  `-map -advance` and `-map -advance -abs`, and the bound set (`-map
  -split`, `-map -split -abs`) of t; the commands are in
  kb/jobs-remaining.txt.
