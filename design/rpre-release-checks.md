# The release tree of 0.39.0 before pass 3b

The tree is ~/git/YMXR-473-r4, release-0.39.0 at ddf8122 with every
change uncommitted. Logs are in rpre/logs, scripts in rpre and
rpre/tools. Main's figures come from main's documents, or from main's
rig on rpre/main, an rsync copy of ~/git/YMXR-473-main-s3 whose files are
ddf8122's (logs/main-*.log).

## Checks

| check | exit | time | result |
|---|--:|--:|---|
| `mvn -q process-classes`, the binaries | 0 | 95 s | 99 binaries and 96 tables written (mvn-process-classes.log) |
| `mvn -q test` | 0 | 2,633 s | 507 tests, 0 failures, 0 skipped; with `DTX_WRITE`, `DTX_REPO` and `YMXS_REPO` set, RigCallsTest runs its 111 tests (mvn1.log) |
| `go test -count=1 ./...` in go | 0 | 2 s | 9 packages ok (gotest.log) |
| `go vet ./...` | 0 | | (govet.log) |
| `gofmt -l .` | | | no file |
| the rig, 7 runs of runs.sh | see below | 906 s | logs/pre-*.log |
| the documents' tests after the figures | 0 | 129 s | BufferedDocTest, BinariesTest, GlossaryTest, HouseStyleTest, ConsistencyTest, SlotTest and TickedTest, 122 tests (doctests.log) |
| the three `-split` runs again, reading performance.md back | 0, 0, 0 | 282 s | split 150 s, splitdm 82 s, splitq4 50 s: every row as in the first runs, F 366 (logs/pre-back-*.log) |
| `bin/suite -o` | 0 | 2,780 s | 507 tests, 0 skipped: go test, the build, then every test, RigCallsTest among them (logs/suite.log) |

The rig's runs (runs.sh, one at a time):

| run | arguments | exit | time | result |
|---|---|--:|--:|---|
| split | `-split` on the kit less wrong-version and the eleven of ym/test | 1 | 142 s | 29 tunes, 10 left out; F 366, and performance.md read 398 |
| splitmap | `-map -split` on the same tunes | 0 | 276 s | 39 tunes, each within the bound |
| splitdm | `-defer -map -split` on the seven kit tunes of performance.md | 1 | 77 s | F 366 against 398; `copy-from-frame` 15 cycles past the bound on average, within the tolerance |
| splitq4 | `-split` on the eleven, `YMXR_FLAGS=-period4` | 1 | 47 s | F 366 against 398 |
| near | `-ticked -near2048` on the fix set | 0 | 67 s | 14 tunes, 6 left out (the lookup) |
| nearmap | `-map -ticked -near2048` on the fix set | 0 | 171 s | 20 tunes |
| slots | `-map -advance` on the kit, through tools/slots.py | 0 | 126 s | 28 tunes, a line of each tune's S |

Each `-split` run that failed failed on F alone: every row was within 5%
of performance.md. The brief names `-split` and `-map -split`; the
`-defer -map` and `-period4` runs are the two other tables of
performance.md, which the rig reads back only on those cores, and
BufferedDocTest requires the play call at a Q of 4 to be the play call at
a Q of 1.

## Fixes

1. **The rig's `-split` called a function the merge removed.**
   split_runs called `in_parts`, which the merged rig does not define:
   `-split` would stop with a NameError before its first tune (the fix
   came before the first run). The merge base 4e601f9 and the wip
   ab8c86f have the rig of rs/rig-speed.md: `-jN` (`JOBS`, `in_parts`,
   `forked`, `Parted`, `Counts`) and the faster machines (`hook_every`,
   `WATCHDOG`, `buffered_starts`). Main's rig of 0.38.0 has none of
   them, so `git merge-file` took main's side and dropped them, and kept
   the wip's hunk of split_runs around the call, which decision 28
   changed. RigCallsTest does not run `-split`, so `mvn -q test` passes
   with the call in place. The fix is main's loop, `for path in names`
   with `split_tune` in it, and decision 28's list of the frames with a
   test kept. An AST scan of the rig (tools/undefined.py) finds no other
   name it reads and does not define. The tree's rig does not read
   `-j6`: tools.md 17.1 has no `-j`, the flag starts with `-` and is not
   a tune, and every run here ran one process. Porting `-j` and the
   faster machines into 0.39.0 is a separate change, for the user.
2. **BINARIES.md 2.1**: `YMXR_sndh-buf.bin` is 3,482 bytes larger than
   `YMXR_sndh.bin` (3,376 on main), and `YMXR_sndh-defer-map-buf.bin`
   15,284 larger than `YMXR_sndh-defer-map.bin` (14,218).
   BinariesTest.aBufferedTwinIsTheSizeTheDocumentReads reads both; the
   edit came before the first `mvn -q test`, so the test passed there.
3. **performance.md, buffered.md and doc/buffered/2-frame-on-average.svg**:
   the rows of the three tables of a buffered core (tools/splitdocs.py),
   F 366 in both sentences, the advance's ranges, `sync-copies`, the
   bound of `copy-from-frame` and the Q of 4 sentence (tools/prose.py,
   which writes the same edits from main's documents), and the figure
   drawn from the tables (tools/svgfig.py, which draws main's three
   figures byte for byte from main's tables). Figures 1 and 3 keep
   their bytes: the play call and the call without the ring do not move.
4. **glossary.md**: `FRAME_MAX` read "the bytes of a slot" and slot read
   "`FRAME_MAX` bytes of the ring", as before decision 29. Now
   `FRAME_MAX` is the bytes of the largest slot, the largest S of the
   core, and a slot is S bytes, S the bytes of the subtune's largest
   frame, which init computes from its effects and G.
5. **buffered.md**: the paragraph of decision 28 had a line of 39
   characters before "the play call's start moves"; rewrapped at 72.

The style check reports 0 hits on performance.md, buffered.md,
glossary.md and BINARIES.md. On test_ymxr.py it reports 37, all in code
(`refused`, `hold`), as on the wip's rig; main's rig has 34, and the fix
adds none.

## 1. The binaries

The 64 cores without the ring, the two program stubs and the clock keep
main's bytes. The 32 buffered cores and their tables differ, the cores by
family (sizes.txt):

| buffered cores | cores | more bytes than main |
|---|--:|--:|
| no switch, `-abs`, `-perf`, each with and without `-cb` | 8 | 106 |
| `-defer`, the same eight | 8 | 636 |
| `-map`, `-perf -map`, each with and without `-cb` | 4 | 528 |
| `-abs -map`, `-perf -abs -map`, each with and without `-cb` | 4 | 572 |
| `-defer -map`, `-perf -defer -map`, each with and without `-cb` | 4 | 1,066 |
| `-abs -defer -map`, `-perf -abs -defer -map`, each with and without `-cb` | 4 | 1,110 |

`YMXR_sndh-buf.bin` is 18,510 bytes (18,404 on main),
`YMXR_sndh-defer-map-buf.bin` 62,494 (61,428). BINARIES.md 2.1 now reads
both differences (fix 2). buffered.md does not cite a size: it reads
"BINARIES.md 2.1 lists the size of two twins against their cores", which
is true. `FRAME_MAX` is main's: the rig's runs read 1,116 and 1,412, as
BINARIES.md 2.2 has them.

## 2. The rig's figures

### The cost of the two calls

On every tune of every run the call without the ring and the buffered
play call are main's figures, on average and at most. The advance costs
32 cycles less a frame on the eleven, on average and at most. On the
kit's tunes it costs 0 to 119 cycles less on average, and up to 176 less
at most, but on three rows, where it costs more at most: `mapped` 28
cycles under `-map` and `-defer -map`, `cut` 10 under `-defer -map`, and
`sync-start-copies` 8 under `-map`. F is 366 cycles in each run, 398 on
main.

The eleven on `YMXR_sndh-buf.bin` against `YMXR_sndh.bin`, performance.md's
first table (main / tree where the figure moves):

| tune | advance, on average | at most |
|---|--:|--:|
| Big - Samantha Fox Strip Poker 6 | 1,296 / 1,264 | 3,210 / 3,178 |
| Chambers of Shaolin 5 - you blew it! | 1,374 / 1,342 | 4,018 / 3,986 |
| Circus Attractions  2 | 1,350 / 1,318 | 1,984 / 1,952 |
| DBA 2 | 1,695 / 1,663 | 4,336 / 4,304 |
| DBA 5 | 1,792 / 1,760 | 3,996 / 3,964 |
| Digidrum preempt, built | 1,897 / 1,865 | 4,336 / 4,304 |
| Retrigger retune, built | 1,604 / 1,572 | 3,022 / 2,990 |
| Synergy Credits | 2,159 / 2,127 | 4,740 / 4,708 |
| Turrican - world 4-3 | 1,828 / 1,796 | 4,612 / 4,580 |
| Turrican 2 - world completed 1 | 1,683 / 1,651 | 4,326 / 4,294 |
| capture | 1,489 / 1,457 | 3,874 / 3,842 |

At a Q of 4 (performance.md, A period multiple) each of the eleven's
advance is 32 cycles less on average and at most as well: Synergy Credits
1,836 and 8,124 (1,868 and 8,156), Turrican - world 4-3 11,402 at most
(11,434).

The seven of the kit on `YMXR_sndh-defer-map-buf.bin`, performance.md's
second table:

| tune | advance, on average | at most |
|---|--:|--:|
| deferred | 1,719 / 1,659 | 4,560 / 4,452 |
| mapped | 2,610 / 2,597 | 7,674 / 7,702 |
| cut | 2,248 | 3,482 / 3,492 |
| cuts | 3,760 / 3,716 | 5,642 / 5,540 |
| copy-from-frame | 4,084 / 3,994 | 6,118 / 6,032 |
| sync | 4,521 / 4,449 | 7,226 / 7,086 |
| sync-copies | 6,004 / 5,958 | 8,866 / 8,854 |

The prose of performance.md and buffered.md from these tables:

| figure | main | tree |
|---|--:|--:|
| F | 398 | 366 |
| the eleven's advance over the call without the ring, on average | 165 to 283 | 133 to 251 |
| the same, at most | 154 to 270 | 122 to 238 |
| the kit's advance over it on six tunes, on average | 268 to 733 | 201 to 643 |
| the same, at most | 242 to 1,418 | 140 to 1,446 |
| `sync-copies`' advance under it, on average and at most | 529 and 426 | 575 and 438 |
| `copy-from-frame` past the bound on average, within the tolerance of 100 | 73 | 15 |
| Synergy Credits, the play call and the advance on average (buffered.md) | 418 and 2,159 | 418 and 2,127 |
| `sync-copies`' advance on average (buffered.md) | 6,004 | 5,958 |

Every other tune of the four runs is within F + 25% of the call without
the ring on average and F + 40% at most, as on main.

### The kit and the eleven under `-split` and `-map -split`

Not in performance.md. Main's rig on rpre/main against the tree's
(logs/main-split.log, main-splitmap.log, pre-split.log,
pre-splitmap.log), main / tree where the figure moves. The kit's tunes
of a lookup, a cut or copy from frame are left out without `-map`. The
call without the ring and the play call are the same on every row, so
the table has the advance.

`-split`, F 398 on main and 366 on the tree:

| tune | advance, on average | at most |
|---|--:|--:|
| chambers | 1,374 / 1,342 | 4,018 / 3,986 |
| circus | 1,350 / 1,318 | 1,984 / 1,952 |
| claims | 2,710 / 2,678 | 3,508 / 3,476 |
| counted | 2,019 / 1,979 | 6,140 / 6,012 |
| deferred | 1,678 / 1,621 | 4,300 / 4,200 |
| envelope-counted | 1,190 / 1,157 | 3,260 / 3,196 |
| envelope | 1,187 / 1,154 | 3,158 / 3,094 |
| fine-zero | 1,296 / 1,264 | 3,210 / 3,178 |
| four-timers | 1,907 / 1,875 | 4,654 / 4,622 |
| plays-once | 1,016 / 992 | 1,196 / 1,164 |
| preempt | 1,897 / 1,865 | 4,336 / 4,304 |
| retune | 1,604 / 1,572 | 3,022 / 2,990 |
| sync-even | 2,933 / 2,901 | 5,420 / 5,388 |
| sync-starts | 4,691 / 4,659 | 7,672 / 7,640 |
| synergy | 2,159 / 2,127 | 4,740 / 4,708 |
| turrican-2 | 1,683 / 1,651 | 4,326 / 4,294 |
| turrican | 1,828 / 1,796 | 4,612 / 4,580 |
| voices | 1,707 / 1,673 | 8,146 / 7,986 |

The eleven of ym/test read performance.md's first table (above).

`-map -split`, F 398 on main and 366 on the tree; each of the 39 tunes
within the bound on both:

| tune | without the ring, on average | at most | play call, on average | at most | advance, on average | at most |
|---|--:|--:|--:|--:|--:|--:|
| chambers | 1,172 | 3,830 | 245 | 522 | 1,374 / 1,342 | 4,018 / 3,986 |
| circus | 1,164 | 1,824 | 342 | 498 | 1,350 / 1,318 | 1,984 / 1,952 |
| claims | 2,913 | 3,754 | 897 | 1,112 | 2,989 / 2,957 | 3,842 / 3,810 |
| copy-from-frame | 3,272 | 4,762 | 576 | 1,022 | 3,843 / 3,724 | 5,570 / 5,446 |
| counted | 1,806 | 5,852 | 308 | 1,658 | 2,062 / 2,022 | 6,556 / 6,416 |
| cut | 1,958 | 2,750 | 378 | 490 | 2,181 / 2,161 | 3,082 / 3,072 |
| cuts | 3,362 | 5,400 | 488 | 866 | 3,760 / 3,716 | 5,642 / 5,540 |
| deferred | 1,314 | 3,996 | 251 | 868 | 1,719 / 1,659 | 4,560 / 4,452 |
| envelope-counted | 968 | 3,022 | 201 | 708 | 1,187 / 1,154 | 3,374 / 3,306 |
| envelope | 965 | 2,928 | 200 | 692 | 1,184 / 1,150 | 3,272 / 3,204 |
| fine-zero | 1,086 | 2,998 | 200 | 498 | 1,296 / 1,264 | 3,210 / 3,178 |
| four-timers | 1,694 | 4,516 | 230 | 1,630 | 1,920 / 1,888 | 5,074 / 5,042 |
| mapped | 2,293 | 6,256 | 393 | 1,406 | 2,610 / 2,597 | 7,674 / 7,702 |
| plays-once | 824 | 1,036 | 342 | 498 | 1,016 / 992 | 1,196 / 1,164 |
| preempt | 1,664 | 4,092 | 344 | 724 | 1,890 / 1,858 | 4,528 / 4,496 |
| retune | 1,421 | 2,838 | 311 | 534 | 1,614 / 1,582 | 3,030 / 2,998 |
| sync-copies | 6,533 | 9,292 | 1,005 | 1,906 | 6,004 / 5,958 | 8,866 / 8,854 |
| sync-even | 3,295 | 6,140 | 872 | 1,650 | 3,022 / 2,990 | 5,704 / 5,672 |
| sync-heads | 5,296 | 8,688 | 980 | 1,906 | 5,041 / 5,009 | 8,140 / 8,108 |
| sync-start-copies | 7,300 | 11,498 | 1,346 | 2,736 | 6,717 / 6,678 | 11,390 / 11,398 |
| sync-starts | 5,491 | 8,390 | 1,284 | 2,648 | 4,976 / 4,944 | 7,410 / 7,378 |
| sync-targets | 6,441 | 8,688 | 1,373 | 1,906 | 6,084 / 6,052 | 8,140 / 8,108 |
| sync-volume | 3,976 | 6,888 | 563 | 1,554 | 3,903 / 3,878 | 6,664 / 6,652 |
| sync | 4,248 | 6,842 | 493 | 1,170 | 4,521 / 4,449 | 7,226 / 7,086 |
| synergy | 1,998 | 4,678 | 418 | 1,044 | 2,249 / 2,217 | 4,944 / 4,912 |
| turrican-2 | 1,526 | 4,130 | 484 | 832 | 1,689 / 1,657 | 4,334 / 4,302 |
| turrican | 1,553 | 4,420 | 298 | 808 | 1,771 / 1,739 | 4,620 / 4,588 |
| voices | 1,510 | 7,922 | 228 | 2,162 | 1,734 / 1,699 | 8,630 / 8,454 |
| Big - Samantha Fox Strip Poker 6 | 1,086 | 2,998 | 200 | 498 | 1,296 / 1,264 | 3,210 / 3,178 |
| Chambers of Shaolin 5 - you blew it! | 1,172 | 3,830 | 245 | 522 | 1,374 / 1,342 | 4,018 / 3,986 |
| Circus Attractions  2 | 1,164 | 1,824 | 342 | 498 | 1,350 / 1,318 | 1,984 / 1,952 |
| DBA 2 | 1,514 | 4,124 | 321 | 738 | 1,747 / 1,715 | 4,370 / 4,338 |
| DBA 5 | 1,608 | 3,830 | 325 | 714 | 1,840 / 1,808 | 4,098 / 4,066 |
| Digidrum preempt, built | 1,664 | 4,092 | 344 | 724 | 1,890 / 1,858 | 4,528 / 4,496 |
| Retrigger retune, built | 1,421 | 2,838 | 311 | 534 | 1,614 / 1,582 | 3,030 / 2,998 |
| Synergy Credits | 1,998 | 4,678 | 418 | 1,044 | 2,249 / 2,217 | 4,944 / 4,912 |
| Turrican - world 4-3 | 1,553 | 4,420 | 298 | 808 | 1,771 / 1,739 | 4,620 / 4,588 |
| Turrican 2 - world completed 1 | 1,526 | 4,130 | 484 | 832 | 1,689 / 1,657 | 4,334 / 4,302 |
| capture | 1,290 | 3,698 | 267 | 498 | 1,489 / 1,457 | 3,874 / 3,842 |

The advance at most rises on `mapped` (28 cycles) and `sync-start-copies`
(8), and falls on every other tune of this run.

### A play call that performs a near event

`-ticked -near2048` on the fix set, the play call in the frames whose
code begins with a test, in cycles of the emulated 68000:

| run | frames | count | at most | on average |
|---|---|--:|--:|--:|
| fix set, G 2048 | the event done | 500 | 328 | 328 |
| fix set, G 2048 | one test acts | 250 | 1,464 | 1,464 |
| fix set, `-map`, G 2048 | the event done | 500 | 328 | 328 |
| fix set, `-map`, G 2048 | one test acts | 500 | 1,488 | 1,476 |
| fix set, `-map`, G 2048 | two tests act | 500 | 2,782 | 2,782 |
| fix set, `-map`, G 2048 | a test acts, either | 1,000 | 2,782 | 2,129 |

Each act is a switch of one run: A's code 972 cycles, the run 150
without the lookup and 162 on average with it (174 at most). The late
routine at the timer's tick, its entry and rte in, is 280 cycles without
the lookup and 293 on average with it (320 at most). No call is
latched, and no switch makes its writes at play. Each frame and tick
plays as the plain player whose ticks came up to G earlier in both runs.

Main's rig has no count of these cycles (near_cost came after 0.38.0),
and main's core waits for the tick. a28/notes.md measured the core
before decision 28 on the same runs with a counter added to its rig: a
frame whose one test waits, 3,780 cycles on average and 3,792 at most;
two tests, 4,466; the event done, 316. Those are the nearest figures of
main; they are not measured here.

### The ring 4 frames ahead

`-map -advance` on the kit, 28 tunes, 7 of them on the core with the
deferred start. The rig sizes the ring as 5 slots of the tune's S at G
0; main's rig as 5 slots of the core's `FRAME_MAX`, 1,116 bytes, or 1,412
with the deferred start in. The tools write G of each subtune into a
program (0 without an effect, 506 with one and a sync of a voice, 102
otherwise), and S at that G is the ring of a program:

| ring 4 frames ahead, on average | bytes |
|---|--:|
| main | 5,950 |
| the tree, G 0 (the rig's ring) | 1,869 |
| the tree, at the tools' G | 2,075 |

| tune | G | S at G 0 | S at G | main's slot, `FRAME_MAX` |
|---|--:|--:|--:|--:|
| chambers | 0 | 42 | 42 | 1,116 |
| circus | 0 | 42 | 42 | 1,116 |
| claims | 102 | 386 | 434 | 1,116 |
| copy-from-frame | 102 | 570 | 618 | 1,116 |
| counted | 102 | 432 | 480 | 1,116 |
| cut | 102 | 196 | 244 | 1,116 |
| cuts | 102 | 452 | 500 | 1,412 |
| deferred | 102 | 252 | 300 | 1,412 |
| envelope-counted | 102 | 138 | 186 | 1,116 |
| envelope | 102 | 138 | 186 | 1,116 |
| fine-zero | 0 | 42 | 42 | 1,116 |
| four-timers | 102 | 432 | 480 | 1,116 |
| mapped | 102 | 792 | 840 | 1,412 |
| plays-once | 0 | 42 | 42 | 1,116 |
| preempt | 102 | 236 | 284 | 1,116 |
| retune | 102 | 138 | 186 | 1,116 |
| sync-copies | 506 | 700 | 748 | 1,412 |
| sync-even | 506 | 224 | 272 | 1,116 |
| sync-heads | 506 | 676 | 724 | 1,116 |
| sync-start-copies | 506 | 1,104 | 1,152 | 1,412 |
| sync-starts | 506 | 548 | 596 | 1,116 |
| sync-targets | 506 | 676 | 724 | 1,116 |
| sync-volume | 506 | 680 | 728 | 1,412 |
| sync | 506 | 584 | 632 | 1,412 |
| synergy | 102 | 236 | 284 | 1,116 |
| turrican-2 | 102 | 138 | 186 | 1,116 |
| turrican | 102 | 138 | 186 | 1,116 |
| voices | 102 | 432 | 480 | 1,116 |

The S of each tune at G 0 and at the tools' G is ym/slots/kit.txt's
figure on the same core. The run passes: each frame fits its slot, the
largest frame written is 268 bytes, and no advance reads or writes the
chip, the MFP or a vector.

## 3. What pass 3b can change

Pass 3b changes the advance's model of the ticks (68k/player/buffer.S),
the rig's TickModel, and the tools' model (Ticked.java, ticked.go) after
it.

Figures and checks pass 3b can change:

- the bytes of the 32 buffered cores and their tables in
  go/binaries/data, and the two figures of BINARIES.md 2.1;
- the advance's cycles: every advance column of performance.md's three
  tables of a buffered core, the ranges and the bound of its prose, and
  buffered.md's Synergy Credits, `sync-copies`, `copy-from-frame` and Q of
  4 sentences and its figure 2;
- F, the least a frame without code and without a register write costs
  over the call without the ring: its advance runs the model;
- which tune is past the bound of `-split`: `copy-from-frame` is 15
  cycles past it on average, within the tolerance;
- the checks of `-ticked`, `-ticked -near`, `-advance` and `-split`, and
  the counts of `-ticked`: the starts the model follows and the selects
  it reads;
- which frames of the fix set test a near event, and so the counts of
  the near runs;
- the tools' warning and their tests: TickedTest, ParityTest,
  ym/ticked, and RigCallsTest in the suite.

Figures pass 3b leaves as they are, if the play call's code, S and the
ring stay:

- the 64 cores without the ring, the stubs and the clock;
- the call without the ring in every run;
- the buffered play call in every run, and figures 1 and 3 of
  buffered.md;
- the cost of a play call that acts on a near event: A's code is play's
  (972 cycles of a switch), though the frames that act can change;
- S of each tune and the ring 4 frames ahead, ym/slots/kit.txt and
  SlotTest; `FRAME_MAX` and BINARIES.md 2.2 and 2.12.

None of the runs here meets a row left to pass 3b: the near runs and the
`-advance` run each report 0 starts of the gap and 0 rows that change
such a timer without a start.

## 4. The rerun after pass 3b

rerun.sh, once pass 3b is merged into the tree:

1. `sh rerun.sh measure` (about 17 minutes): `mvn -q process-classes`,
   the sizes against main and against this run (tools/sizes.sh, which
   writes BINARIES.md 2.1's two figures), the seven runs of runs.sh, the
   rows into performance.md (splitdocs.py), the prose figures
   (prose.py) and figure 2 (svgfig.py). It prints F, the near lines, the
   ring, and in logs/post-prose.txt each sentence it changed and each
   one to edit by hand: a count of tunes or a tune past the bound that
   the tables no longer bear out, or a line to rewrap. post-compare.txt
   lists each table figure that moved since this run.
2. Edit what post-prose.txt lists by hand, and the RELEASES.md entry.
3. `sh rerun.sh check` (about 53 minutes): the documents' tests, the
   three `-split` runs again (each reads performance.md back and must
   exit 0), go test, vet and gofmt, then `bin/suite -o`.

The play call, the call without the ring and S are in the same runs, so
the rerun checks that they stay as they are: post-compare.txt lists
every figure that moves.

The rig of p3b/base and p3b/tree is the wip's, with `-j` and `in_parts`
(fix 1). A merge of pass 3b's rig into this tree applies TickModel's
hunks and keeps this tree's split_runs loop; `rerun.sh measure` runs
tools/undefined.py on the rig first, which lists a name the merge leaves
undefined.

## 5. For the RELEASES.md entry

The draft (r4/releases-039-draft.md) reads "The buffered play call costs
[measure] cycles less than in 0.38.0 before its frame's code, F [measure]
in place of 398". On these runs the play call is 0.38.0's on every tune,
and the advance costs 32 cycles less a frame on the eleven: F is 366 in
place of 398. The sentence needs the advance in place of the play call.
The other figures of the draft:

- a play call that performs a near event, fix set, G 2048, `-map`: 1,476
  cycles on average with one act, 2,782 with two; the core before
  decision 28 waited 3,780 and 4,466 (a28/notes.md, not measured here);
- the ring 4 frames ahead on the kit with the lookup: 1,869 bytes on
  average at G 0, 2,075 at the tools' G, against 5,950 in 0.38.0;
- `YMXR_sndh-buf.bin` 3,482 bytes over `YMXR_sndh.bin` (3,376 in 0.38.0);
  the 64 cores without the ring are 0.38.0's byte for byte;
- Synergy Credits: the play call 418 on average and 1,044 at most, the
  advance 2,127 and 4,708 (2,159 and 4,740).

"The frames that arm a timer are within [measure] cycles of the bound" is
not measured here: no run of the brief measures the frames that arm a
timer apart.

## Short report

- Every check passes on the tree as it is: `mvn -q test` (507 tests, 0
  skipped), go test, vet and gofmt, the rig's runs once performance.md
  reads the new figures, and `bin/suite -o` (507 tests, 0 skipped, 46
  minutes).
- The merge broke the rig's `-split`: split_runs called `in_parts`, which
  main's rig does not have. Fixed with main's loop. The tree's rig does
  not read `-j6`, so each run here was one process; the `-j` machinery
  and the faster machines of the wip are not in this tree (a choice for
  the user), and pass 3b's rig has them.
- BINARIES.md 2.1: 3,482 and 15,284 bytes (3,376 and 14,218 on main). The
  32 buffered cores grow by 106 to 1,110 bytes; every other binary is
  main's.
- The play call and the call without the ring are main's on every tune.
  The advance costs 32 cycles less a frame on the eleven, and 0 to 119
  less on average on the kit's tunes; F is 366 cycles, 398 on main. performance.md's three
  tables, its prose, buffered.md and figure 2 carry the new figures, and
  `copy-from-frame` is 15 cycles past the bound on average (73 on main).
- A play call that acts on a near event, fix set at G 2048 with `-map`:
  1,476 cycles on average with one act and 2,782 with two; the core
  before decision 28 waited 3,780 and 4,466 (a28/notes.md).
- The ring 4 frames ahead on the kit with the lookup: 1,869 bytes on
  average at G 0 and 2,075 at the tools' G, against 5,950 on main.
- glossary.md's `FRAME_MAX` and slot rows follow decision 29.
- The draft of RELEASES.md credits the play call with the cycles the
  advance saves; section 5 has the figures.
- After pass 3b: `sh rerun.sh measure`, the hand edits it lists, then
  `sh rerun.sh check`, about 70 minutes in all.
