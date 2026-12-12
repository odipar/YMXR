# Stage 5 of odipar/YMXR#473: the tools, the binaries and the docs

The worktree ~/git/YMXR-473-main, branch buffered-473-main, from
origin/main 31e8e37 (0.37.0). The design is design/stage5-design.md,
adapted: stages 2c, 2d, 3 and 4 are built, so its section 3 rejections
are moot; decision 22 puts #473 onto main, decision 23 accepts
`-buffered` with `-carried`. Notes, scripts and logs are in s5/.

## Choices

| choice | pick | the reason |
|---|---|---|
| base | #473 onto main (decision 22) | main's -periodQ, #468 and the buffered tool code come with it |
| `-buffered -carried` | accepted (decision 23) | the rig's SNDH checks use `-carried` |
| `d0` at the SNDH advance | `d0.w` the most frames, 0 until the ring is full, as 0.33.0 | the host interface of 0.33.0 stays (#473, The code); a host of 0.33.0 that passes `d0.w` 0 fills the ring |
| `-fill` | 4 frames ahead, 5 slots | the rig checks a ring of 4 frames (decision 5), and G covers the play call's variation over the frames in the ring (decision 1), which grows with the frames ahead |
| the claims block | placed from `FRAME_MAX` in BINARIES.md 5.2: the 60 bytes before the ring's block, the last 56 + 2 `FRAME_MAX` bytes of `YMXR_FIXED` | `FRAME_MAX` is in the descriptor already, which a host reads to size the ring; a doc test reads 56 from `BF_RING`, so a change of the block fails a build |
| buffered.md | rewritten for the slot ring | |
| G (decision 12) | computed by the tools per subtune: 0 where its bound tune starts no effect, 506 MFP cycles where byte 10 sets bit 7 (a voice synced), 102 otherwise (g-measure.md); reported by ymxr-sndh and ymxr-prg per subtune; the stub has a word per subtune in a table, copied into the header at 22 before each init | main's answer: a subtune with G 102 does not pay for another's 506 at each arming; no format change of the bound tune or the SNDH file |
| L in the stub's header | the PAL VBL's 49,100.24 MFP cycles from the VBL, and decision 16's whole length from Timer C, the long at 34 of the stub's descriptor, its fraction 0 | the core reads L once at init (the report of decisions 4 and 13 is not built), so the host writes its length in the header |
| the stub's descriptor | version 4, and 5 for a mixed-rate file (main's 2 and 3): the field at 34, the frame's length from Timer C, and the header of 24 bytes | a tool handed a stub of 0.37.0 writes 34 into its code, and its 16-byte header leaves L and G to the bytes after it; the tools read the version and report a stub of 2 or 3 |
| the timer of a program on a buffered core | decision 16's timer, from the tools, at a rate 4.10 misses: the whole frame length nearest the rate, its MFP cycles at 34 (design/hosttimer.md, NearestTimer); 4.10's timer otherwise | the core reads L once at init, and follows its sources at L |
| the data of a program | G a subtune, a word each, in the PRG's data segment after the SNDH file | the SNDH file and BINARIES.md 6.5's reading of a program (the file ends at 28 plus the long at 2) stay as they are |
| decision 17's warning | left out of this release (#473 decision 24, the user's); tools.md and buffered.md say that the rig's `-ticked` run reports a read that following answers otherwise, and that the warning of the tools is left to a later version | the warning needs following and the plain player's timers in Java and Go |

## The copies of the 68k files

copy68k.sh N copies these files from ~/git/YMXR-473 into the worktree and
keeps them in s5/copyN/src with their time, sums and the source tree's
status: 68k/YMXR.S, 68k/YMXR_sndh.S, 68k/YMXR_clock.S, every
68k/player/*.S (emits.S new, puts.S of main deleted),
68k/test/emu/test_ymxr.py, 68k/test/emu/source_sharing.py and
68k/test/sizes/two-copies.patch. 68k/YMXR_prg.S stays main's, the stub of
`-fill`, which pass 4 adapts. Every edit of a copied file after a copy is
kept as a patch in s5/patches, applied again after the next copy.

| copy | time | source |
|---|---|---|
| 1 | 2026-12-11 22:44:08 CET | ~/git/YMXR-473 at 2628548 with the uncommitted tree of 5a9e726 and the kit fixes (s5/copy1/head.txt) |
| 2 | 2026-12-12 00:29:00 CET | 68k/player/buffer.S and equates.S from am/tree, the tree of the fix: the current files with the arming fix of decision 1, the a0 fix and the claim-order fix; kept in s5/copy2/src, the files they replace in s5/copy2/before. BF_ARMN, BF_ARMT, WS_ARMN and WS_ARMT removed; BF_RING 56; FRAME_MAX and YMXR_FIXED as after the claim-order fix; BINARIES.md 2.1 reads 3,376 and 13,820 |

## Open for the user

The worktree has the recommended answer of each; the other answer is
listed with what it would change.

| question | in the worktree | the other answer | what it would change |
|---|---|---|---|
| a program on a buffered core without `-fill` | fills a ring 4 frames ahead, as `-fill` does: the frame length of decision 16 and G reach the core through the ring's header alone | an error, or a program of the two-slot ring in the workspace | an error: every call of ymxr-prg and ymxs-to-prg on a `-buffered` file adds `-fill`; the workspace ring: the core plays with L and G 0, so Timer C is armed at L0 and arming waits on no bound |
| G of a subtune without an effect | 0 | 102, as a subtune with one | the play is the same, since such a subtune arms no timer; the report lists 102 |
| G of a subtune that syncs a voice | 506 wherever bit 7 of byte 10 of its bound tune is set and it runs an effect, a sync at the frame included | 506 only for a subtune that runs a handler of a target of a sync, read from its rows | the tools read the rows of each subtune; a subtune that syncs at its frame alone gets 102 and pays less at each arming; the saving is not measured here: `-split` fires no tick, and an arming's cost needs `-ticked -near` runs of the sync tunes at G 102 and at 506 |
| ym/rhyme on main | left out (main's answer: the songs are the composer's); the rig's list skips a missing ym/rhyme folder | the folder copied onto main | a folder copy, and two more tunes in the rig's buffered set |

## Pass 1: the 68k files and the rig

Copy 1 of the 68k files (above), then:

- the rig: main's -periodQ diff (18d7f41) applied to #473's rig; the
  list of buffered tunes skips a missing ym/rhyme folder; the usage lists
  -length and -near, which RigCallsTest reads off the usage. All three in
  s5/patches/test_ymxr.patch, against copy 1's rig.
- 68k/test/sizes/two-copies.patch made again for #473's columns.S and
  play.S: the hunks of main's patch, each `movep.w dN,(a2)` as `YMW dN`
  and the offsets of #473's files (s5/patches/two-copies.patch.whole).
  The copied patch is older than #473's YMW, and SizesTest failed on it.
- doc/LINKER.md, doc/performance.md and RigCallsTest: #473's counts of
  the check of cuts, 15 tunes, and the two rows of recut cases
  (s5/rig473-docs.patch).
- doc/68k-optimizations.md: the link to main's puts.S, deleted, points at
  emits.S; pass 6 rewrites that section for the slot ring.

Checks, on the tree of copy 1 with the rig's -periodQ and rig473-docs:

| check | result |
|---|---|
| s5/cores473.sh | 131 compared, 2 differ: YMXR_prg and YMXR_prg-mixed, main's `-fill` stub; 96 cores and the clock byte for byte with 2628548 |
| bufcores.py | the 32 `-buf` cores assemble; FRAME_MAX 596 to 1,504; ymxr_handlers above 32,767 in the `-defer-map` cores |
| mvn -q test (13 min 42 s) | 493 run, 5 failures and 1 error, each expected or fixed above: BinariesTest.aBufferedTwinIsTheSizeTheDocumentReads (0.33.0's figures, pass 3); RigCallsTest.everyFlagTheRigPassesIsOneTheToolReads (-length, -near, fixed); SizesTest x2 (two-copies.patch, fixed); ParityTest.aRingOfFramesIsTheSameInBothTrees (no FRAME_MAX in the descriptor, passes 2 and 4); ConsistencyTest.everyLinkResolves (puts.S, fixed) |
| go test ./... | passes |

## Pass 2: the descriptor

68k/YMXR_sndh.S (s5/patches/YMXR_sndh.patch, against copy 1):

- the word after the descriptor's offsets in a buffered core is
  `FRAME_MAX`, the bytes of a slot: at 36, at 40 with the lookup in, where
  the tools of 0.33.0 read it;
- the field at 26 is `ymxr_handlers` in a buffered core as in a core with
  the lookup: init measures a source's reach from the handlers, which come
  after the ring's code, so a tool measures it from there as well. It is
  above 32,767 in the eight buffered cores with the lookup, 33,390 to
  41,806, an unsigned word as Link reads it;
- the SNDH advance reads `d0.w`, the most frames, and 0 for as many as the
  ring has room for (0.33.0's interface); #473 read `d0.l`.

ReachTest has a second test: in each buffered core past 32 KB every
offset of a label from `ymxr_bbase` (a `jsr d16(a4)` of a slot's code, a
displacement from `a4`) is a signed word, and every entry of
`ymxr_bsites` is 32,767 at most. rmac masks the operand of ECALL to a
word, so a label past the reach assembles. The largest core,
-perf-abs-defer-map-cb-buf, 70,488 bytes, measures 100 offsets, the
furthest 32,522 from `ymxr_bbase`.

| check | result |
|---|---|
| s5/cores473.sh | 131 compared, the 2 stubs differ; 96 cores and the clock byte for byte with 2628548 |
| bufcores.py | the 32 `-buf` cores assemble, 4 bytes larger than in pass 1 (the word and its pad) |
| `mvn -q test` | 11 min 49 s: 494 run, 3 failures, 106 skipped. BinariesTest.aBufferedTwinIsTheSizeTheDocumentReads (BINARIES.md 2.1's sizes of 0.33.0) and BinariesTest.eachOfTheNinetySixCoresHasFlagsThatReadItsSwitchesBack (one `FRAME_MAX` for all thirty-two: 596 and 628 now) go in pass 3; LinkTest.eachTableIsInTheCoresOrder reads the field at 26 as a field that moves in a core with the lookup alone, and it moves in `YMXR_sndh-buf.bin` now: pass 3 |
| `go test ./...` | exit 0, 1.5 s (the sndh package ran, the rest cached) |

## Pass 3: the binaries and their tables

s5/edits/binaries_test.py, binaries_md_2.py and pass3_more.py:

- BinariesTest: `FRAME_MAX` is one value for each setting of the ticks,
  the deferred start and the lookup (596, 628, 1,112, 1,184, 1,408,
  1,504), even; the field at 26 of a buffered core is past the entries,
  inside the core and even; a buffered core's `YMXR_FIXED` is its plain
  twin's and 56 + 2 `FRAME_MAX` at least. The buffered workspace is not
  that sum exactly: `WS_BASE` differs between the two (3,556 against
  2,196 + 56 + 2 x 596 = 3,444 for `YMXR_sndh-buf.bin`).
- BinariesTest.aBufferedTwinIsTheSizeTheDocumentReads reads BINARIES.md
  2.2's figures of the buffered cores back: the ring's block of 56 bytes
  (`BF_RING`), the six workspaces, and `FRAME_MAX` at 36 and at 40.
  PlayerTest reads the figures of row 20 before "In a buffered core", the
  four workspaces of 0.37.0 and the claims block.
- LinkTest: the field at 26 moves with a piece in a core with the lookup
  or the ring.
- BINARIES.md 2.1: the sizes (3,164 and 13,482 bytes over the plain
  twin), `-carried` writes the whole buffered core (decision 23), the
  field at 26 in a core with the ring; 2.2 rows 20, 26, 36 and 40; 2.3
  bit 7.
- the comments of `tunesEnd` (Java) and `TunesEnd` (Go), and
  go/binaries/data/README, which read thirty-five binaries and
  thirty-two cores since 0.33.0: ninety-nine and ninety-six.

| core setting | `FRAME_MAX` | `YMXR_FIXED` |
|---|---|---|
| without the deferred start and the lookup, either ticks | 596 | 3,556 |
| the deferred start, either ticks | 628 | 3,884 |
| the lookup, the row through the program counter | 1,112 | 4,832 |
| the lookup, an absolute address | 1,184 | 4,976 |
| the deferred start and the lookup, the program counter | 1,408 | 5,744 |
| the deferred start and the lookup, an absolute address | 1,504 | 5,936 |

| check | result |
|---|---|
| `mvn -q test` | 12 min 24 s: 494 run, 1 failure, 106 skipped: PlayerTest.theSndhCoreIsLaidOutAsBinariesDefines read bit 7's row of 2.3 by "the ring of frame commands", which this pass rewords; s5/edits/pass3_fix.py reads it by "the ring (`YMXR_BUFFERED=1`", and pass 4's run checks it. BinariesTest and LinkTest pass |
| `go test ./...` | exit 0, 1.5 s |

## Pass 4: the stub and the tools in both trees

68k/YMXR_prg.S (s5/work/YMXR_prg.S, saved as s5/patches/YMXR_prg.patch
against main's):

- the descriptor is version 4, 5 for the mixed-rate stub, and has a
  long at 34: the frame's length in MFP cycles, which the tools write
  on a file of a buffered core;
- the ring's header is 24 bytes; before each init the stub writes L and
  its fraction at 16 and 20 (Timer C: the length at 34 and 0; the VBL:
  49,100 and 15,729, 49,100.24 MFP cycles; the mixed-rate stub: 0 and 0,
  L0) and the subtune's G at 22, from a word a subtune in the program's
  data segment, whose address the stub reads from the basepage at 16;
- the key loop calls the advance with `d0.w` 0, as main's stub did.

The tools (Prg, Sndh, YmxsToPrg; prg.go, sndh.go, flags.go and the
commands):

- `-fill` alone and a program on a buffered core without `-fill`: a ring
  4 frames ahead, five slots; `-fillN` N bytes, 2 slots to 32,766 bytes;
  `-fillNf` N frames ahead, N + 1 slots; the errors of BINARIES.md 4.11;
- the program's data: G of each subtune, 0 where the bound tune starts no
  effect, 506 where its byte 10 sets bit 7 (a voice synced), 102
  otherwise; an SNDH file of an odd length is an error, since the data
  would begin on an odd address;
- the timer of decision 16 on a stub of version 4 (`nearest`,
  `NearestTimer`), and its frame length at 34;
- `-buffered` with `-carried` (decision 23);
- `ymxr-sndh` and `ymxr-prg` report G of each subtune on a buffered core,
  and `ymxr-prg` the ring's slots and frames ahead, the frame and G.
- the comments of the flag and the switch read "the ring of slots" for
  "the ring of frame commands" (Sndh, Binaries, sndh.go, binaries.go);
- the tests: ParityTest.aRingOfFramesIsTheSameInBothTrees for the slot
  ring (`-fill`, `-fill` with five slots' bytes and no `-fill` write the
  same program in both trees; `-fillNf` past 32,766 bytes and a ring under
  two slots are the errors of 4.11); two Go tests in go/sndh/prg_test.go,
  the timer of decision 16 (88 Hz: the prescaler 200, the count 140,
  28,000 MFP cycles; every rate of 1 to 400 within 0.5% of its frame) and
  a program on a buffered core;
- BINARIES.md 4.2 to 4.11 and tools.md 12 and 13 for the stub and the
  tools; go/help for `-buffered` and `-fill`.

Applied by s5/edits/pass4.sh. A program's reloc long is copied after the
data in both trees.

| check | result |
|---|---|
| `mvn -q test` | 11 min 48 s: 494 run, 1 failure, 106 skipped: PlayerTest.theProgramStubIsLaidOutAsBinariesDefines read bit 3 of the stub's flags by "`-fill` is passed", which 4.3 rewords; s5/edits/pass4_fix.py reads it by "the file's core is buffered" and reads the field at 34. pass3_fix's row of bit 7 passes. ParityTest and BinariesTest pass |
| `mvn -q test -Dtest=PlayerTest` | after pass4_fix: 9 run, 0 failures (1 min 50 s) |
| `go test -count=1 ./...` | exit 0, 2.4 s; the two new tests of go/sndh pass |
| rig `-stub` | 11 tunes play as the specification reads, from Timer C and from the VBL (147 s) |
| rig `-clock` | 192.51 cycles a tick at 50 Hz, 181.27 at 60 Hz, 416.00 around the play call, a tick without a row 147.56, as performance.md reads |

## Pass 5: the rig on files the tools build

The rig (s5/patches/test_ymxr.patch against copy 1, 431 lines):

- s5/edits/rig_ring.py: bit 128 of the flags in asked, flagged,
  core_name and linked_player, which passes `-buffered` to ymxr-sndh;
  main's `-ring` (RING_TUNES, RING_ROWS, RING_VBLS, RING_PAST,
  ring_runs) with three kinds of ring: the stub's 4 frames ahead,
  `-fill`, and `-fill1f`, the least ring.
- s5/edits/rig_split.py: `-split` prints a line of performance.md for
  each tune and compares it with the section's rows.
- s5/edits/rig_pieces.py: pieces_of reads a field's word
  first..last+c, which the tables have written since #468. #473's rig
  read a piece and a coefficient alone, so linked_player failed on
  every buffered table.

68k/player/buffer.S (s5/patches/buffer_a0.patch): ymxr_bring sets a0
to the workspace before ymxr_minit. ymxr_minit writes WS_G, WS_GB, WS_L
and the counts through a0, and the one instruction before it that sets
a0 is in init's claims_7 piece. A set linked without the claims block
ran the model on a stale a0: counted.ymxr lost every start of its
counted timers after frame 0. A copy of Go's link (s5/diag/linkbisect)
found the block, and the claims pieces kept one at a time found
claims_7 with claims_5 and claims_6. The fix is 2 bytes in each
buffered core: BINARIES.md 2.1 reads 3,166 and 13,484. Sent to main for
the 68k tree.

The order of a row's claims (sent to main, who wrote the fix): the play
call ran a slot's code, the claims of the row with it, before it wrote
the register block, while SPEC.md 4.2 performs the claim list (step 5)
after the register writes (step 4). In frame 6 of claims.ymxr the plain
core writes R8 and then claims Timer D; the buffered core claimed Timer
D and then wrote R8. `-advance` compares the chip and the MFP after a
frame and passed; `-ring` compares the writes in order and failed on
claims.ymxr. Main's s5/patches/claim_order.patch: ymxr_clrun first
appends a call of ymxr_bregs, which writes the slot's register block and
sets a5 past the block's write at .back. Applied without its two hunks
of the a0 fix (s5/patches/claim_order_no_a0.patch). FRAME_MAX grows by
4, a buffered core by 110 bytes: BINARIES.md 2.1 reads 3,276 and 13,594,
2.2 reads `YMXR_FIXED` 3,564 to 5,944 and `FRAME_MAX` 600, 632, 1,116,
1,188, 1,412 and 1,508, and docs6.py's 5.2 range 3,564 to 5,944.

| check | result |
|---|---|
| `-ring`, before the a0 fix | counted.ymxr, claims.ymxr and Turrican - world 4-3.ym differ |
| `-ring`, after it | 8 of 9 tunes as the plain core, on the three rings; claims.ymxr differs at frame write 50 of 4,173, the order above (44 s) |
| `mvn -q test`, the a0 fix | exit 0, 692 s |
| `-ring`, the claim fix | 9 of 9 tunes as the plain core, on the stub's ring and the least ring; claims.ymxr 4,173 frame writes the same (44 s) |
| `mvn -q test`, the claim fix | exit 0, 642 s |
| `go test -count=1 ./...`, the claim fix | exit 0 |

### After copy 2

| check | result |
|---|---|
| `-ring` | 9 of 9 tunes as the plain core on both rings (44 s) |
| `-stub` | 11 tunes play as the specification reads (149 s) |
| `mvn -q test` | exit 0, 569 s |
| `go test -count=1 ./...` | exit 0, 9 packages ok |

## Pass 6: the documents and the figures

The figures, from `-split` after copy 2 (s5/logs/pass6-split*.log):

| run | result |
|---|---|
| `-split` on the eleven of `ym/test` | exit 0 (51 s); F 398 cycles; the eleven within F + 25% on average and F + 40% at most |
| `-split -defer -map` on seven kit tunes | exit 1 (74 s): mapped.ymxr 2,924 cycles over at most against 2,900, copy-from-frame.ymxr 1,309 over on average against 1,236; both within 100 cycles of the bound |
| `YMXR_FLAGS=-period4 -split` on the eleven | exit 0 (45 s); the buffered play call the same as at a Q of 1 on each, the advance lower on average on each and higher at most on ten |

The documents (s5/edits/docs6.py, glossary.py, relink.py, rig_period.py;
s5/work for the texts):

- performance.md, A buffered core: the two tables of `-split`, seven
  figures a row, and the prose of each; A period multiple: a table of the
  eleven at a Q of 4 on the buffered core in place of the paragraph of
  the first implementation.
- buffered.md: the draft, its three prose paragraphs against the
  figures, the claim call of a slot, and A period multiple with
  Synergy Credits at a Q of 4.
- BINARIES.md 2.12 (s5/work/b212.md, with the claim call in step 3 and
  play's write of the block where the code has not written it), 2.9, 5.2
  (3,564 to 5,944) and the claims block; README.md; the glossary;
  tools.md 17.1 (`-ring`, `-advance`, `-ticked`, `-split`, the last with
  the core cell and the tables it reads).
- 68k-optimizations.md: the section of buffered play from
  s5/work/opt-buffered.md; every line link moved to the line it marked on
  main (relink.py), since #473's 68k and the stub moved them: a label of
  main's line, main's line where it is unique, and by hand the effect
  head's `.if YMXR_MAP` and the claim list's piece.
- doc/buffered: 1-play-call-at-most.svg, 2-frame-on-average.svg and
  3-kit-play-call.svg from performance.md (s5/fig/svgfig.py);
  3-left-to-play.svg removed.
- BufferedDocTest (s5/work/BufferedDocTest.java): the tables of A buffered
  core and of A period multiple, the bars of each figure, the prose of
  buffered.md and of performance.md against the tables, the figures of
  the tools in buffered.md (G 102 and 506, the VBL's 49,100.24, 28,000
  at 88 Hz and 0.26%), and the slot and the header against equates.S.
- The rig (s5/edits/rig_period.py): `-split`'s core cell lists
  `-periodQ` of `YMXR_FLAGS` among the switches, and the rig reads the
  rows of A period multiple as well as those of A buffered core: 18 and
  11 rows.

| check | result |
|---|---|
| style of each changed file | the hits of main's file: 0 in each document and BufferedDocTest, 2 in BinariesTest, 34 in the rig |
| `mvn -q test -Dtest=BufferedDocTest,BinariesTest` | exit 0 (106 s), after three fixes of the drafts: a regular expression escaped for Java, a lookup made non-null for NullAway, and the last section of performance.md read to the file's end |
| `-split` at a Q of 4 and of 1, against the new tables | exit 0 (44 s and 52 s) |
| `mvn -q test` | 561 s: 496 run, 1 failure, 106 skipped: ConsistencyTest.everyGlossaryTermIsNamedWhereItIsExplained, the glossary's ring of slots explained in BINARIES.md 2.12, which did not name it. 2.12 now opens "A *ring*, the ring of slots, is a header", as main's opened with the ring of frame commands; ConsistencyTest and BufferedDocTest pass (101 s) |
| `mvn -q test` | exit 0, 565 s |
| `go test -count=1 ./...` | exit 0, 9 packages ok |

## After pass 6: the tolerance of decision 21

- The rig (s5/edits/rig_tolerance.py, rig_f.py): SPLIT_TOLERANCE = 100,
  citing #473, decision 21. A tune past decision 2's bound by 100 cycles
  or fewer gets a separate line within the tolerance, and the run exits
  0; past it by more, the run fails. Where the run's tunes have rows in
  A buffered core, the rig compares its F with the F performance.md
  reads.
- The documents (s5/edits/docs_tolerance.py): performance.md defines the
  bound and F, 398 cycles, and reads `mapped` 24 cycles past it at most
  and `copy-from-frame` 73 on average, within the tolerance of 100;
  buffered.md cites the two; tools.md 17.1's `-split` row reads the
  tolerance.
- BufferedDocTest.theBoundOfSplitIsTheRigs reads SPLIT_TOLERANCE from the
  rig, F and the two figures from performance.md against the tables, and
  the 100 in buffered.md and tools.md.

| check | result |
|---|---|
| `-split -defer -map` on the seven | exit 0 (74 s): copy-from-frame.ymxr and mapped.ymxr within the tolerance |
| `-split` on the eleven | exit 0 (52 s) |
| `mvn -q test -Dtest=BufferedDocTest` | exit 0 (104 s) |

## The release

The process (doc/RELEASES.md, tools.md 19.2 and 19.6,
.github/workflows/test.yml, the release PR #469): a release changes
doc/RELEASES.md and the version in pom.xml; the checks are the
workflow's jobs, `bin/suite` in each, the rig's whole-set runs and the
Hatari runs; `release/publish.sh` builds the zips of a published
release.

- pom.xml 0.38.0; doc/RELEASES.md 0.38.0, 2026-12-12
  (s5/release/releases-entry.md).
- s5/release/commit-message.txt and pr-body.md: one change for the
  branch and the release. Main's releases come in two PRs, the work and
  then RELEASES.md with pom.xml alone (#468 and #469); the texts serve
  either, the release's part being the last item of the documents.
- Builds without the ring (s5/plaincmp, 0.37.0's Go tools from `git
  archive origin/main`): the sixty-four cores, YMXR_clock.bin and their
  tables are 0.37.0's byte for byte; 116 SNDH files, the kit's 29 tunes
  under none, `-perf`, `-abs` and `-lean`, and their reports are the
  same; `ym-to-ymxr` writes the same bytes; a program's stub is 2,042
  bytes against 1,946, 2,016 against 1,944 for mixed rates, and the
  report of `ymxr-prg` differs in those sizes alone.
- s5/release-checks.sh runs the checks one after another into
  s5/logs/rel-*.log and rel-summary.txt, RigCallsTest with
  `-Drig.parallel=4`.
- A fault of #473's rig: main() bound `near` to the argument `-near`
  (copy 1, line 11801), so each call of the function `near` in main()
  read None and `-refill` and `-cycles -abs` failed with a TypeError.
  The local is `near_flag` now, lines 12042 to 12046, edited between
  two runs; both runs then exit 0 (rel-refill-2.log,
  rel-cycles-abs-2.log). s5/patches/test_ymxr.patch has the rename.
- `-cost` fails on this machine: Synergy Credits 1942/3560/4688 against
  the table's 1932/3528/4528, Turrican - world 4-3 1587/3608/4572
  against 1573/3584/4560, past 2 on average and 64 a call. A program of
  0.37.0's `ymxr-prg` on the same SNDH file, which 0.37.0's `ymxr-sndh`
  writes byte for byte, measures the same under TOS 2.06
  (s5/costcmp/costcmp.py), and the rig's functions of `-cost` and its
  Hatari settings are 0.37.0's: 0.37.0 fails here as well.
- `-cycles -map` fails on one sentence of A remap at the frame: "0 to 40
  cycles more on average ... and 0 to 92 more at most" over the eleven
  fixtures, where the run counts 10 to 50 and 10 to 70. The sentence
  subtracts The play call's table, and that table is 10 cycles under
  today's count on average: capture 1,296 against 1,286, Circus
  Attractions 2 1,495 against 1,485. 0.37.0's rig, run from s5/hyb
  (links to the tree, 0.37.0's rig, the Go tools), counts the same
  1,296 and 1,495 on the same cores, so 0.37.0 fails here as well;
  `-refill` and `-cycles -abs` pass since near() allows 5%. The table
  and the sentences over it are left as they are for this release.
- The checks, s5/logs/rel-summary.txt: bin/suite 386 tests, 0 skipped;
  RigCallsTest 15, 64, 16 and 16 tests, 0 skipped; `-stub`, `-hatari`,
  `-clock`, `-mixed-clock`, `-xpatch` and `-ring` exit 0; `-refill` and
  `-cycles -abs` exit 0 after the rename (the summary's exit 1 lines
  are the runs before it); `-cycles -map` and `-cost` fail as above;
  `release/publish.sh 0.38.0` exit 0 into s5/dist. After the entry was
  redrafted: ConsistencyTest, LinkTest, HouseStyleTest, GlossaryTest
  and BufferedDocTest, 79 tests, exit 0.
- Untracked files that a commit adds: 68k/player/emits.S, in place of
  puts.S, and doc/buffered/3-kit-play-call.svg, in place of
  3-left-to-play.svg.
