# Opportunities for savings

This document has thirteen proposals that make playback cheaper or tunes
smaller, in order of gain against work. A second list has ways to make
the projects simpler. Proposals 1, 2 and 4 are [in the
player](#in-the-player) now, proposals 3 and 6 are in the tools, and
proposal 7 is [DTX7](../dtx7.md). Those marked *built* ran in a test
copy of the player or the DTX reader. The figures of the others come
from test packers or were counted, and each table has the basis.

The figures are of December 2026, from YMXR after 0.42.0 with DTX
0.18.0. DTX7 came later, and only its [table](#in-the-player) and the
[estimate](#all-proposals-together) of all proposals include it. Cycles
are those of the 68000, without waits for the bus, and the mean of a
frame unless a table has another heading. A frame is the play call and
the ticks up to the next call. Memory is the tune file plus the state
block. The tunes of a set share one state block, as large as the largest
of them needs. A *dump* is a converted YM file, and a *song* is one of
the [ten tunes](../dtx4/measurements.md#the-tunes) of the DTX guides.

**What should come first?** New 68000 code, because every tune file
stays as it is. One entry for play, cheaper ticks and a shorter DTX
reader make a frame [8% to 28%
cheaper](#cheaper-code-in-the-same-format). With lean ticks as well, six
tunes with effects become 17% to 24% cheaper. The entry, the ticks and
cheaper steps for the registers and the effects are in the player now,
and save 12% to 28% of a frame. A handler for each row of a short loop
saves [another 13%](#in-the-player) in Eeyore, a song with many of them.
A program for tunes with one timer also has lean ticks now.

**What does DTX7 add?** It is [one
routine](#one-routine-for-the-reader-and-the-decoder) for the DTX reader
and its decoder, the largest step after that. In a prototype of
[MAAT](https://github.com/odipar/MAAT), the packer of DTX4 to DTX7, the
routine saves 447 cycles a frame against DTX3, and 261 against DTX6. In
the player of today a play call with `-dtx7` is 38% to 45% cheaper than
before, and a frame with its ticks 22% to 45%.

![The new code lowers the cost of a frame in all seven tunes, and lean ticks lower it further in the six that were measured.](opportunities/frame.svg)

**What do they save together?** With lean ticks and grouped columns as
well, a play call becomes 41% to 48% cheaper, and a frame with its ticks
30% to 47%. This is [an estimate](#all-proposals-together), which
subtracts the gain of grouped columns from a count of the player with
DTX7.

**What saves the most memory?** One index column for each [group of
registers that change together](#columns-that-change-together). A dump
with its state block becomes 22% to 26% smaller, a song 14% to 18%, and
a set 10% to 13%. The frame becomes cheaper too. The tune format needs a
new version for it. With the prototype of MAAT the gain for one tune
stays, but a set no longer becomes smaller.

**Can empty refills go?** Their turns should stay, and their work can
go. An empty turn makes the refill period longer, and a longer period is
a larger budget for every other refill. A third of the refills write
rows that the ring has already. A shorter DTX reader that [skips
them](#refills-that-can-be-skipped-or-spread) costs another 14% to 18%
less.

**Where are the bytes of a song?** Half of them are in the sources. A
sample at several volumes is several sources today. It can be [one
source with a transformation for each volume](#smaller-files), in the
format and the player of today. The tools do this now where it saves
bytes, and Dopaminehufter becomes 46% smaller.

**Is a set different?** Yes. Its tunes share one state block, so a new
layout saves mostly in the files. Of DTX3 to DTX6, DTX5 needs the least
memory for one tune, and DTX6 for a set at unit 2. DTX7 needs less for a
set ([measured](../dtx7.md#summary)). A [longer refill
period](#sets-of-tunes) saves cycles there with equal memory.

**What can the projects do without?** Mostly work in the build and the
tests. The cache of the rig is on now, and saves 82% of the CPU time of
the test matrix. The 96 cores can become 24. See [simpler
projects](#simpler-projects).

**What is still to be checked?** The figures are from an emulator of the
processor alone, which runs one tick after another. The first two
proposals also ran in Hatari, and the third did in [programs for one
timer](#cheaper-ticks), under TOS.

## Ranking

| | Change | Cycles a frame | Memory | Work |
|---|---|---|---|---|
| 1 | [One entry for play](#cheaper-code-in-the-same-format) | 272 fewer, or 190 in a tune that plays once | 110 bytes more | [In the player](#in-the-player) |
| 2 | [Cheaper ticks](#cheaper-ticks): the level lowered only where it helps, two handlers for a square, and one for each row of a short loop | 97 to 458 fewer in six tunes with effects. With short loops, another 216 in Imperium and 1,917 in Eeyore | 54 to 158 bytes more. With short loops, another 1,140 in Imperium, but 6,340 less in Eeyore | [In the player](#in-the-player) |
| 3 | [Lean ticks](#cheaper-ticks) in the programs that the tools write | 196 to 722 fewer, after 2 | 92 to 156 bytes less | In the tools, for tunes with one timer |
| 4 | [Three saved registers](#cheaper-code-in-the-same-format) in the program stub | 192 fewer, in programs only | the same | [In the player](#in-the-player) |
| 5 | [A longer refill period](#refills-that-can-be-skipped-or-spread): `-period2` with DTX6, and with DTX5 in a set | 48 to 205 fewer, with a higher peak | the same | A choice in the tools |
| 6 | [One source](#smaller-files) for a sample at several volumes | 667 more in Dopaminehufter, 4% of its ticks | 46% less for Dopaminehufter | In the tools, by default |
| 7 | [One routine for the DTX reader and its decoder](#one-routine-for-the-reader-and-the-decoder), version 5 of MAAT | 447 fewer than with DTX3, 261 fewer than with DTX6, both in the prototype | 10% less than with DTX6 | In the tools, with `-dtx7` |
| 8 | [A shorter DTX reader](#cheaper-code-in-the-same-format) | 40 to 60 fewer in dumps, 12 to 45 in songs | 530 to 700 bytes less | 387 lines for each reader, built |
| 9 | [Grouped columns](#columns-that-change-together) | With DTX5, about 170 fewer in dumps and 390 to 480 in songs | 10% to 26% less | About 4,500 lines, and a new version of the tune format |
| 10 | [Refills skipped](#refills-that-can-be-skipped-or-spread) where the ring has the rows | 62 to 140 fewer | 57 to 74 bytes more with DTX6 | About 1,200 lines, and a new field in DTX |
| 11 | [Streams shared](#smaller-files) between columns and tunes | the same | 3% less for a tune, 14% to 16% less for two sets | The packers and the file of a set |
| 12 | [Refills in a queue](#refills-that-can-be-skipped-or-spread), with DTX3 | 99 to 132 fewer, with a lower peak | 584 to 915 bytes more | About 1,200 lines, and a new field in DTX |
| 13 | [A pool of blocks](#a-pool-of-blocks) in place of the rings | 350 to 390 fewer, after 9 | equal to 9 for a dump, more for most sets | 5,600 to 9,700 lines, and a new DTX variant |

Work is the number of lines added and removed. For a change that is
still to be written, it is the size of the last change of the same kind.
Proposal 7 makes 8, 10 and 12 unnecessary.

## Appendix - measurements and ideas

<details>
<summary>Where the cycles and the bytes go today</summary>

## Where the cycles and the bytes go

A play call has three parts: the DTX reader, which unpacks the next row,
the steps that write the registers, and the SNDH entry. In a dump the
three cost about the same. In four of the seven tunes
[below](#cheaper-code-in-the-same-format), the ticks cost more than the
three together.

| Part of the play call | Dumps | Songs | Measured on |
|---|---:|---:|---|
| DTX5 reader with automatic rings | 587 | 792 | 19 dumps, 6 songs |
| DTX6 reader | 446 | 581 | the same |
| Steps for the 14 registers | 461 | 411 | 40 dumps, 7 songs |
| SNDH entry and return | 487 | 487 | Hatari |

An effect that the row leaves as it is adds 66 cycles, or 78 with
lookup. The SNDH entry and, in a linked player, the test of such an
effect are shorter [now](#in-the-player).

| Tunes, in bytes | Files | State blocks | Sum |
|---|---:|---:|---:|
| 19 dumps with DTX5 | 61,716 | 39,788 | 101,504 |
| 19 dumps with DTX6 | 52,572 | 92,716 | 145,288 |
| Ten songs with DTX5 | 384,172 | 39,160 | 423,332 |
| Ten songs as one set with DTX6, sources left out | 183,322 | 9,580 | 192,902 |

The sources of the ten songs are 173,870 bytes, 49% of the files with
DTX6. A live column needs 304 bytes of the state block with DTX6, and
336 where the loop is replayed. With DTX5 and a ring of 60 bytes it
needs 108 or 140.

</details>

<details>
<summary>Code for play, for the DTX reader and for the program stub</summary>

## Cheaper code in the same format

Each change ran in a test copy beside the present code. The writes to
the YM2149 and the MFP were equal, and so was every row that the changed
DTX readers unpacked.

| Change outside the ticks | Cycles saved | Lines added | Lines removed |
|---|---|---:|---:|
| One entry for play | 284 a call, 230 in a tune that plays once | 80 | 0 |
| The same entry in the buffered core | 204 a call | 23 | 4 |
| Three saved registers in the [program stub](68k-optimizations.md#prg-register-save), in place of fifteen | 192 a call, in programs only | 3 | 3 |
| A shorter DTX reader | 40 to 60 a frame in dumps, 12 to 45 in songs | 194 | 193 |
| The fine tone column read first, and one test for R11 and R12 | 23 to 54 a frame in dumps, but 24 more in two tunes of the kit | 27 | 13 |

These are the cycles in the test copy. In the player the single entry
saves 272 a call, 190 in a tune that plays once, and 164 in the buffered
core.

**One entry for play.** Init writes the address of the workspace into
the entry. The test of the state, one call and most of the work to count
rows then go.

**The tunes.** The next two tables have all these changes and the
cheaper ticks together. The tunes are packed as DTX3, and play includes
the SNDH entry.

| Cost of a frame | Frames | 0.42.0 | New code | Saved | With lean ticks | Saved |
|---|---:|---:|---:|---:|---:|---:|
| Synergy Credits | 5,378 | 6,723 | 5,860 | 13% | 5,138 | 24% |
| DBA 2 | 20,000 | 5,224 | 4,432 | 15% | 4,046 | 23% |
| DBA 5 | 20,000 | 4,745 | 4,023 | 15% | 3,705 | 22% |
| A New Sound | 4,097 | 6,110 | 5,627 | 8% | 4,907 | 20% |
| Imperium | 6,000 | 4,049 | 3,501 | 14% | 3,239 | 20% |
| Turrican - world 4-3 | 3,840 | 3,851 | 3,379 | 12% | 3,183 | 17% |
| Turrican 2 - world completed 1 | 3,840 | 2,029 | 1,705 | 16% | not run | |

| Play call and ticks | Play, 0.42.0 | Play, new code | Ticks, 0.42.0 | Ticks, new code |
|---|---:|---:|---:|---:|
| Synergy Credits | 2,472 | 2,068 | 4,250 | 3,792 |
| DBA 2 | 1,938 | 1,533 | 3,286 | 2,899 |
| DBA 5 | 2,041 | 1,638 | 2,703 | 2,385 |
| A New Sound | 2,239 | 1,984 | 3,871 | 3,643 |
| Imperium | 2,125 | 1,849 | 1,924 | 1,652 |
| Turrican - world 4-3 | 1,986 | 1,611 | 1,865 | 1,768 |
| Turrican 2 - world completed 1 | 1,959 | 1,639 | 70 | 66 |

Four dumps without ticks cost 1,523 to 1,731 cycles with 0.42.0 and
1,142 to 1,361 with the new code, 21% to 25% less. With DTX5 the savings
are the same to within one percent of the frame. With DTX6 the three
dumps that were run save 18% to 28%.

**The shorter DTX reader.** An idle turn only moves the pointer on. It
costs 92 cycles in place of 154, or 84 with DTX6. The state of a column
is 32 bytes in place of 48. Today every row has a test for the end of
the ring, although a ring can only end where a refill period does. The
budget, the loop mark, its phase and the end of the ring were equal for
every column in all 812 periods compared, so one copy for the table is
enough.

| Mean cycles, by variant | 12 dumps, today | 12 dumps, shorter | 6 songs, today | 6 songs, shorter |
|---|---:|---:|---:|---:|
| DTX3 | 575 | 535 | 798 | 786 |
| DTX5 | 569 | 529 | 797 | 784 |
| DTX6 | 420 | 360 | 566 | 521 |
| DTX6 with `-period2` | 359 | 294 | 491 | 433 |

The code becomes 292 to 312 bytes smaller, and the state block 239 bytes
in dumps and 393 in songs. Jumps and replayed loops were compared as
well. With DTX6 the peak of the dumps rises from 1,624 to 1,846 cycles,
because the work at the end of a refill period moves to a turn with a
refill. One more test in the idle turn would move it back, for 8 cycles
an idle turn.

### In the player

The single entry for play, the cheaper ticks and the shorter save of the
program stub were built into the player after this report was written.
So were cheaper steps for the registers, for effects that a row leaves
as they are, and for the start of a square. The handlers for the rows of
short loops came last, and have the table [below](#short-loops). This
one has whole tunes of `ym/test`, counted like the tables above. They
play on the default core, with the effect heads of a [linked
player](../LINKER.md#blocks) if they have effects.

| In the player, a frame | Play before | Play now | Ticks before | Ticks now | Saved |
|---|---:|---:|---:|---:|---:|
| Big - Samantha Fox Strip Poker 6 | 1,538 | 1,100 | 0 | 0 | 28% |
| capture | 1,736 | 1,433 | 0 | 0 | 17% |
| DBA 2 | 1,946 | 1,550 | 3,373 | 2,976 | 15% |
| DBA 5 | 2,041 | 1,647 | 2,746 | 2,423 | 15% |
| Synergy Credits | 2,475 | 2,027 | 4,250 | 3,792 | 13% |
| Turrican - world 4-3 | 1,987 | 1,638 | 1,866 | 1,768 | 12% |

**And with DTX7?** The tables above are for DTX3. The next one has the
same tunes and the same player, packed with `-dtx7` at unit 1. The
shorter reader and the shorter frame procedure add up.

| With DTX7, a frame | Play before, DTX3 | Play now | Ticks now | Play saved | Frame saved |
|---|---:|---:|---:|---:|---:|
| Big - Samantha Fox Strip Poker 6 | 1,538 | 850 | 0 | 45% | 45% |
| capture | 1,736 | 1,040 | 0 | 40% | 40% |
| DBA 2 | 1,946 | 1,157 | 2,976 | 41% | 22% |
| DBA 5 | 2,041 | 1,263 | 2,423 | 38% | 23% |
| Synergy Credits | 2,475 | 1,487 | 3,792 | 40% | 22% |
| Turrican - world 4-3 | 1,987 | 1,095 | 1,768 | 45% | 26% |

The longest play call becomes shorter too. Without the SNDH entry it
falls from 2,804 to 1,942 cycles in Big - Samantha Fox Strip Poker 6,
and from 5,072 to 3,394 in Synergy Credits.

| Part | Cycles before | Cycles now | Basis |
|---|---:|---:|---|
| The SNDH entry around the player | 487 | 242 | Hatari |
| From the VBL to the first write to the chip, DBA 2 | 772 | 508 | Hatari |
| A square started over a running one, up to the rate | 328 or 346 | 150 or 170 | Counted |
| A play call of the buffered core, on `capture` | 706 | 542 | Counted |
| The steps for the envelope, in a row that leaves it as it is | 106 | 72, or 12 in a tune that never sets it | Counted |
| An effect that a row leaves as it is, in a linked player | 66 | 22, 42 or 54 | Counted |

**What changed in the converter?** It leaves a register unset that is
never heard: R6 in a tune without noise, and R11 to R13 in one without
an envelope. Of 68 dumps, 55 have no envelope and 15 no noise. Their
files become 2% smaller and their state blocks 6%, and the table above
includes the shorter play call.

**And with YMXS 0.19.0?** Its import of a dump also leaves out the period
of a tone while that tone is silent, and the period of the noise while no
voice has noise. The tables above were counted before that. In another
sample of 68 dumps the files become 5% smaller, 470,536 bytes instead of
496,636. Without the SNDH entry, a play call of Big - Samantha Fox Strip
Poker 6 costs 728 cycles instead of 880, one of Turrican - world 4-3 7%
less, and one of Synergy Credits 3% less. Every heard row has the same
registers as before. The phase in which a tone returns after a silence
can be another one, as it is between two starts of the same tune.

**What does it cost?** A linked player without the lookup and without
deferred starts is 198 bytes larger, and one with effects 454 to 560 in
the tunes of `ym/test`. As SNDH files, 14 of 17 songs are 212 to 624
bytes larger, and Imperium is 1,736 larger with the handlers of its
short loops. Eeyore is 5,776 bytes smaller, and Dopaminehufter 35,768
with its [shared samples](#smaller-files), so all 17 together are 3.8%
smaller. A handler of the host with a higher priority than the timers of
the tune waits up to 20 cycles longer.

**Which cores have it?** Every core has the single entry, the shorter
ticks of the highest effect, the two handlers of a square and the
cheaper register steps. A linked player without a ring has the shorter
tests of the effects. One without a ring and without deferred starts can
also have the handlers for short loops.

<a id="short-loops"></a>

**What do short loops save?** A wavetable of 3 to 16 rows that repeats
from its first row is a [short loop](../LINKER.md#short-loops). A linked
player can have a handler for each of its rows. A tick then costs 24
cycles less, or 48 through a transformation, but a start writes every
row. The linker selects these handlers if a model of the tune saves 100
cycles or more in a frame.

Three of the ten songs have wavetables. The model saves enough in Eeyore
and Imperium. In Dopaminehufter the starts cost more than the ticks
save, so its player keeps one handler for all rows. The eleven dumps of
`ym/test` have squares and samples, but no player with these handlers.

| Short loops, a frame | Play before | Play now | Ticks before | Ticks now | Saved |
|---|---:|---:|---:|---:|---:|
| Eeyore, first 1,000 frames | 1,791 | 2,045 | 17,651 | 13,415 | 20% |
| Eeyore, first 20,000 frames | 2,059 | 2,302 | 13,029 | 10,869 | 13% |
| Imperium, first 1,000 frames | 1,447 | 1,468 | 1,056 | 1,056 | -1% |
| Imperium, all 17,688 frames | 1,658 | 1,710 | 3,960 | 3,692 | 4% |

These are the players that `ymxr-sndh` links for the two songs, without
the SNDH entry, which stays the same. Before is the link without the
handlers for short loops. In the first 1,000 frames of Imperium the
timers play squares alone, and the start of a square costs more in a
player with short loops.

| SNDH file, in bytes | Core before | Core now | File before | File now |
|---|---:|---:|---:|---:|
| Eeyore | 9,976 | 10,660 | 136,312 | 129,972 |
| Imperium | 5,094 | 6,234 | 49,214 | 50,354 |

The file of Eeyore becomes smaller, because a short loop does not need a
page of its transformation. That leaves 7,024 bytes out of the
workspace, which is part of the file.

</details>

<details>
<summary>Timer handlers: built changes, ideas and lean ticks</summary>

## Cheaper ticks

In a tune with many ticks the handlers are the largest cost: 4,250 of
6,723 cycles a frame in Synergy Credits. Of the 160 cycles of a [tick
that reads a row](plan.md#what-a-samples-tick-costs), 64 are the entry
of the interrupt and `rte`. Only fewer ticks can save those.

| Cycles of a tick, with entry and `rte` | Today | New | New, highest effect | Lean | Lean, new |
|---|---:|---:|---:|---:|---:|
| Square | 144 | 136 | 120 | 112 | 104 |
| One row, such as an envelope restart | 120 | 120 | 104 | 88 | 88 |
| Row of a source | 160 | 160 | 144 | 128 | 128 |
| Row through a transformation | 184 | 184 | 168 | 152 | 152 |

The highest effect is the one on the timer with the highest priority in
the tune. In a tune with one effect a tick of today is 8 cycles cheaper
than in the table, because two `nop` replace the instruction that lowers
the interrupt level.

| Built, with equal writes | Cycles saved | Lines added | Lines removed |
|---|---|---:|---:|
| The interrupt level lowered only below another effect | 16 a tick, or 8 in a tune with one effect | 58 | 3 |
| Two handlers for a square | 8 a tick, and about 80 a start | 91 | 87 |
| A handler for each row of a short loop, of 3 to 16 rows | 24 a tick, or 48 through a transformation, less a [longer start](../performance.md#short-loops) | 562 | 56 |
| Shorter parts at interrupt level 7 in a start | up to 14 a start | 8 | 9 |

The table counts the lines of the player. For short loops the linker and
its model are another 365 lines in Java and 397 in Go.

**Why lower the level at all?** A timer with a higher priority can then
interrupt the tick 20 cycles earlier (SPEC.md 5.1.2). The highest effect
is above all others, so init can leave the step out there. A handler of
the host with a higher priority then waits up to 20 cycles longer.

**How do two handlers save time?** Each one writes its row and sets the
vector to the other, so the place is in the vector. A start writes four
bytes. A short loop does the same with up to 16 handlers, and [saves
most](#short-loops) in songs with fast wavetables.

**What do lean ticks add?** 196 to 722 cycles a frame in the six tunes,
after the other changes. The MFP ends the interrupt, and every tick
stays at one level. The tools have this as `-lean`. In a program for
tunes with one timer it is the default now ([tools.md
13.1](../tools.md#13-ymxr-prg)). A lean tick cannot be interrupted, so
with more timers a tick of another one waits until it has finished. An
SNDH file and a host player have lean ticks only with `-lean`, because
these also change the interrupts of the host.

**Which tunes have one timer?** 10 of 68 dumps, in which the default
saves 105 to 1,022 cycles a frame, and `square-sync` of the ten tunes of
the DTX guides. The others there have three timers or none.

**Does a program play the same with them?** Yes. In Hatari, programs
with and without lean ticks played DBA 2 and Turrican - world 4-3 for a
minute, from Timer C. Both wrote the same values, with 30,749 and 37,094
ticks. Except around a start, the time between two ticks differed by at
most 184 cycles from the period of the timer, and by at most 181 without
lean ticks.

| Idea, still to be built | Saves | Cost | Basis |
|---|---|---|---|
| A source stored with its transformation applied | 24 cycles a tick. In Eeyore 1,208 a frame, with 34 such sources, in a player that has one handler for all rows | 950 bytes in the tune | Counted |
| A square with two rows of 0 written as a stop | 144 cycles a tick. In A New Sound 270 a frame | The writer alone | Ticks counted in a run |
| A step of the low word alone, for sources read at an absolute address | 8 cycles a tick. In Dopaminehufter about 600 a frame | 70 bytes, and a source has to be inside one block of 64 KB | Counted |
| A test for the end only in the last frame of a source that plays once | 8 cycles a tick. In Dopaminehufter about 500 a frame, less the check in the frame | A second handler for each effect, and a guard for a late play call | Counted |

**Can one tick write a run of equal values?** It was tried and set
aside. Many ticks write a value that the register has already: 65% in
Dopaminehufter, 48% in Deeper, 25% in Eeyore, and 0% in every square. A
tick for a run also has to write the next timer count, so it costs 204
cycles in place of 160, and one count spans one to three rows. The ticks
of Deeper would cost 24% less and those of Dopaminehufter 13% less.
Turrican - world 4-3 would become 125 cycles a frame slower.

</details>

<details>
<summary>Refills: the skip, a queue and a longer period</summary>

## Refills that can be skipped or spread

In each frame the DTX reader has one *turn*, in which it
[refills](../performance.md#the-advance-of-dtx3) one live column. A turn
without a column is idle. A third of the refills write rows that the
ring has already, because the ring keeps the last rows of a column. An
unset column, a steady value and a short pattern all come out equal to
the rows that they replace. The writer can mark such a refill, and the
DTX reader then only moves its pointer on.

**Why keep the turn?** With a refill period of the live columns alone,
the DTX reader would cost 36% more in dumps with DTX6, and 48% more with
DTX3.

| Mean cycles of the DTX reader | DTX3, 61 dumps | DTX3, 7 songs | DTX6, 61 dumps | DTX6, 7 songs |
|---|---:|---:|---:|---:|
| Today | 561 | 800 | 449 | 587 |
| Today with `-period2` | 458 | 645 | 389 | 511 |
| Shorter DTX reader | 516 | 761 | 394 | 541 |
| Shorter DTX reader with the skip | 444 | 621 | 332 | 450 |
| The same with `-period2` | 375 | 524 | 294 | 401 |
| Shorter DTX reader with a queue | 417 | 629 | as without | as without |

| Peak of the DTX reader, mean of the tunes | DTX3, 61 dumps | DTX3, 7 songs | DTX6, 61 dumps | DTX6, 7 songs |
|---|---:|---:|---:|---:|
| Today | 2,976 | 3,323 | 1,646 | 1,864 |
| Today with `-period2` | 4,435 | 5,252 | 2,354 | 2,748 |
| Shorter DTX reader | 2,912 | 3,270 | 1,560 | 1,803 |
| Shorter DTX reader with the skip | 2,934 | 3,294 | 1,584 | 1,827 |
| The same with `-period2` | 4,389 | 5,242 | 2,291 | 2,711 |
| Shorter DTX reader with a queue | 2,284 | 2,713 | as without | as without |

The rows with the skip are calculated from the measured refills. With
the skip the DTX reader costs 21% to 26% less than today, and its peak
stays below that of today. `-period2` with DTX6 is an option that the
tools have. It saves 13% for the same memory, and raises the peak by 700
to 900 cycles.

DTX4 and DTX5 have as many refills to skip: 32% on 31 dumps, against 34%
with DTX3 and 33% with DTX6. Their rings are smaller, 120 and 60 rows at
the median. Only the refills were counted, so the cycles are still to be
measured.

**What does the skip cost?** One bit a refill. With the marked rows left
out of the streams, a tune grows by 57 to 74 bytes with DTX6 and by 620
to 1,224 with DTX3. A mark has to be right in every pass of a loop. In
55 of the 63 tunes with a loop, refill periods that end where the loop
ends make it so, for 1% more refills. The other eight would play as they
do today.

**Can a long refill be spread over idle turns?** Yes, with a queue. A
turn goes on where the last one ended, and ends after two to five
operations of the decoder. The writer can then select a longer refill
period with a low peak. With DTX3 the mean falls by 26% in dumps and the
peak by 23%. A tune grows by 584 bytes for dumps and by 915 for songs,
because a longer period needs larger rings. For equal memory the queue
saves 17% in dumps and 14% in songs. It is still to be measured with
DTX4 and DTX5.

A refill that ends late would leave wrong rows, so the writer has to
play the queue in every phase of the loop. That check passed for limits
of 3 to 5 operations, apart from four tunes that need more than 3 with
`-period2`. A limit of 2, the choice for 41 of the 61 dumps, is still to
be checked.

The skip and the queue each need a new field in the data of DTX, and a
change in each packer. The last new field was 1,181 lines.

</details>

<details>
<summary>One routine for the DTX reader and its decoder, from MAAT</summary>

## One routine for the reader and the decoder

MAAT packs the columns of DTX4, DTX5 and DTX6. For its version 5 there
is a [prototype](https://github.com/odipar/MAAT/tree/main/proto/rows) in
which one routine reads the table and unpacks its streams.
[DTX7](../dtx7.md) is the format that came from it, and this section has
the figures of the prototype. The state of a column begins with the
address of the code for its next step, so a turn is one jump. A [skipped
refill](#refills-that-can-be-skipped-or-spread) is a token in the
stream, and one stream has all columns of a tune. Another new token
copies earlier rows and adds a constant to each, as for a vibrato on
another note.

On the tables of MAAT the prototype needs 222 cycles a row, against 563
with DTX6. Those tables have up to 16 columns, with refills of 16 rows.
A tune table has at least 30 columns, so its refills are 30 rows
already, and the gain is smaller. The next table has ten dumps of
`ym/test` and the song of the YMXS documents, with refills of 32 rows in
the prototype. Every row was equal.

| Reader, cycles a row | DTX3 | DTX6 | Prototype | Prototype, grouped columns |
|---|---:|---:|---:|---:|
| Big - Samantha Fox Strip Poker 6 | 547 | 388 | 197 | 163 |
| Chambers of Shaolin 5 | 575 | 428 | 227 | 195 |
| DBA 2 | 664 | 522 | 237 | 198 |
| DBA 5 | 740 | 554 | 329 | 269 |
| Digidrum preempt | 777 | 596 | 260 | 198 |
| Retrigger retune | 668 | 531 | 216 | 177 |
| Synergy Credits | 903 | 652 | 352 | 259 |
| Turrican - world 4-3 | 779 | 533 | 270 | 202 |
| Turrican 2 - world completed 1 | 697 | 498 | 300 | 227 |
| capture | 663 | 456 | 248 | 202 |
| hydrophobic, a song | 858 | 673 | 318 | 239 |
| Mean | 716 | 530 | 269 | 212 |

| The same eleven tunes | DTX6 | Prototype | Prototype, grouped columns |
|---|---:|---:|---:|
| Packed columns, with the tables of the groups, in bytes | 42,164 | 37,638 | 40,726 |
| State blocks, in bytes | 67,272 | 57,512 | 35,048 |
| Peak of the reader, mean of the tunes, in cycles | 1,563 | 1,286 | 1,319 |

The state block of the prototype still lacks a header and the alignment
of the rings, about 270 bytes a tune.

**Which proposals does it replace?** The shorter DTX reader, the skipped
refills and the queue. The prototype has a short idle turn and the skip,
and its peak is lower than that of DTX6. A stop token could lower the
peak by another 20%, by an estimate in the report of MAAT. After the
prototype and grouped columns, the pool of blocks would save about 100
cycles a row, in place of 350 to 390.

**Are grouped columns still useful?** Yes, for one tune. They save 57
cycles a row in the reader, the same cycles in the frame procedure as
before, and 20% of the memory. The packed columns grow by 8%, because
the prototype finds the same repeats by itself. In a set the two effects
cancel. The six tunes of Great Giana Sisters need 1,104 bytes more in
the files, and about 900 less in the state block that they share.

**What does a set gain?** One stream for the six tunes of Great Giana
Sisters is 13,028 bytes, against 13,542 with a stream for each tune and
15,284 with DTX6. Two DBA tunes share only 22 bytes. The format could
allow one stream for a set from the start.

**What did the format add?** Init, constant columns and jumps, which the
prototype leaves out. The prototype has at most 32 rows in a refill, and
so 32 live columns, while a tune table has up to 54 columns. Above 32
live columns DTX7 refills two of them in some rows (SPEC.md 3.3.3).

**What is in use already?** The converter leaves out the period of a
tone while that tone is silent ([since YMXS 0.19.0](#in-the-player)). By
the measurements of MAAT this makes the streams of DTX6 3% smaller.

</details>

<details>
<summary>Grouped columns: sizes and cycles with DTX4, DTX5 and DTX6</summary>

## Columns that change together

A tune table has 30 to 54 columns of one byte. Each live column needs a
refill in every refill period, and up to 304 bytes of the state block.
The columns of one voice or one effect mostly change in the same row.

A *group* has one index byte a row, and a short table of the values that
occur together. The groups are the tone period of each voice, noise with
mixing, the three envelope registers, and each effect. The volumes stay
as they are. The live columns fall from 13.3 to 8.3 in dumps, and from
22.3 to 14.2 in songs.

| 19 dumps | Bytes | Mean cycles | Peak cycles |
|---|---:|---:|---:|
| Today, DTX4 | 116,444 | 570 | 2,750 |
| Today, DTX5 | 101,504 | 587 | 2,870 |
| Today, DTX6 | 145,288 | 446 | 1,624 |
| Grouped, DTX4 with `-period2` | 86,157 | 426 | |
| Grouped, DTX5 | 77,789 | 631 | 1,860 |
| Grouped, DTX5 with `-period2` | 79,115 | 458 | 2,432 |
| Grouped, DTX6 with `-period2` | 108,669 | 343 | 1,618 |

| 6 songs | Bytes | Mean cycles | Peak cycles |
|---|---:|---:|---:|
| Today, DTX4 | 110,406 | 748 | 2,108 |
| Today, DTX5 | 99,472 | 792 | 3,074 |
| Today, DTX6 | 110,470 | 581 | 1,992 |
| Grouped, DTX4 with `-period2` | 90,032 | 503 | |
| Grouped, DTX5 | 84,601 | 658 | 2,318 |
| Grouped, DTX5 with `-period2` | 85,171 | 527 | 2,734 |
| Grouped, DTX6 with `-period2` | 91,394 | 420 | 1,992 |

The bytes are the files with a state block for each, and the cycles are
those of the DTX reader. The peak is the mean of the tunes. For DTX4
with groups only the mean was measured. With `-period2` a refill period
has two turns for each column, so a refill covers twice the rows.

**Which variant gains the most?** DTX5. Grouped and with `-period2`, it
needs 46% less memory than DTX6 of today for dumps, and 458 cycles
against 446. For songs it needs 23% less, and 527 cycles against 581.
With the shorter DTX reader the mean falls further, to 417 in dumps and
493 in songs. With DTX6 it falls to 284 and 366. Every row was equal in
all 25 tunes.

**What does the frame procedure save?** The steps for the registers cost
331 cycles against 411 in seven songs, and 413 against 458 in 20 dumps,
because one test of the index replaces two to six. An effect that a row
leaves as it is costs 22 to 26 cycles in place of 66 to 78. Depending on
the tune, that is 35% to 99% of the rows of an effect, and saves 44 to
132 cycles a frame.

**Is there a smaller step?** Yes, a column of two bytes for each pair of
registers. With DTX5 it saves 20% for dumps and 11% for songs, and the
values stay in the table. The DTX reader then needs columns of two
widths. It costs 638 cycles in dumps and 776 in songs, or 503 and 649
with `-period2`.

**What does it cost?** A new version of the tune format, with an
exception to R3.5 of the
[requirements](../requirements.md#r3-the-schema), one byte a value and
one column a register. The writers change in both trees, and the frame
procedure in all 96 cores. DTX stays as it is. The claim lists of
0.27.0, which also changed the format, the writers and the player, were
4,482 lines.

</details>

<details>
<summary>An estimate of all proposals together</summary>

## All proposals together

The proposals were measured one at a time, and this table combines them
for six dumps. Before is the player of 0.42.0 with DTX3. After has the
[changes in the player](#in-the-player), DTX7, lean ticks and grouped
columns.

| All proposals, a frame | Play before | Play after | Ticks before | Ticks after | Play saved | Frame saved |
|---|---:|---:|---:|---:|---:|---:|
| Big - Samantha Fox Strip Poker 6 | 1,538 | 816 | 0 | 0 | 47% | 47% |
| capture | 1,736 | 994 | 0 | 0 | 43% | 43% |
| DBA 2 | 1,946 | 1,118 | 3,373 | 2,579 | 43% | 30% |
| DBA 5 | 2,041 | 1,203 | 2,746 | 2,100 | 41% | 31% |
| Synergy Credits | 2,475 | 1,394 | 4,250 | 3,070 | 44% | 34% |
| Turrican - world 4-3 | 1,987 | 1,027 | 1,866 | 1,572 | 48% | 33% |

The play call after is the one that is counted [with
DTX7](#in-the-player), less the cycles that grouped columns save in the
prototype. The ticks after are those of the lean core. The register
steps and the tests of the effects are shorter in the player now, so the
gain of groups there is smaller than in the table of [grouped
columns](#columns-that-change-together), and the estimate leaves it out.

The pool of blocks is left out as well. It saves about 100 cycles a
frame. The six dumps do not have short loops.

</details>

<details>
<summary>Sources, shared streams and other ways to a smaller file</summary>

## Smaller files

| Idea | Saves | Cost | Basis |
|---|---|---|---|
| One source for a sample at several volumes, with a transformation for each volume | 36,440 of the 79,788 bytes of Dopaminehufter with DTX3, for 30 of its 79 sources | 24 cycles more a tick through a transformation. A tune without other transformations also needs the lookups in the player, and pages in the workspace | In the tools |
| Streams shared between columns and between the tunes of a set | 3% of the packed table of a tune. In a set, 16% for Delta and 14% for Great Giana Sisters | The packers change, and a set needs one place for the shared streams. The DTX reader stays as it is | Packed and read back |
| One table of tone periods for the three voices | 2.6% of the packed tables of 37 dumps, but 13 of 34 grow | An index of one byte, which fits 34 of the 37 | Packed |
| Values that only row 0 sets, moved to the header | 0.6% of the packed table, and 0.6 of a live column. The steps for the envelope could then leave the player in 37 of 56 dumps, 66 cycles a frame | A field in the tune format, useful as part of a larger change | Packed |
| The workspace of the player in the gap before the DTX6 rings | About 205 bytes a tune | The rings begin at a multiple of 256 bytes, and the gap is empty today | Estimated |

The first idea is the largest saving here and the smallest change, since
the format and the player have transformations. The tools use it now for
samples of 1,024 rows or more, if it [saves more bytes than it
needs](../tools.md#7-ymxs-to-ymxr-ymxs-to-sndh-and-ymxs-to-prg). In four
other songs the sources are short, and one source for each of them would
save 270 to 1,817 bytes.

</details>

<details>
<summary>Sets of tunes: layouts, and a longer refill period</summary>

## Sets of tunes

The tunes of a set share one state block, as large as the largest of
them needs. A new layout therefore saves mostly in the files.

| Seven sets, 61 tunes: files and one state block for each set | DTX4 | DTX5 | DTX6 |
|---|---:|---:|---:|
| Today | 366,584 | 346,984 | 337,896 |
| Pairs of registers | 339,135 | 312,399 | 309,063 |
| Grouped columns | 317,863 | 308,255 | 304,014 |
| The smallest of the three for each tune | 312,638 | 300,084 | 296,992 |

The sets are Delta, DBA, Dragon Flight, Enchanted Lands, Great Giana
Sisters, Lethal Xcess and six songs. Groups save 10% to 13% there,
against 22% to 26% for a dump. The last row shows that a new format
should let the writer select the layout for each tune.

**Can a set play faster with equal memory?** Yes. With DTX5 the shared
ring already has room for a longer refill period. The tools can select
`-period2` or `-period4` for each tune, and the files, the state block
and the player stay as they are.

| Set, with DTX5 | Tunes measured | Mean today | Mean, longer period | Peak today | Peak, longer period |
|---|---:|---:|---:|---:|---:|
| Lethal Xcess | 1 of 7 | 631 | 426 | 2,210 | 4,442 |
| Dragon Flight | 3 of 16 | 464 | 324 | 2,750 | 5,036 |
| Enchanted Lands | 3 of 10 | 486 | 345 | 2,428 | 4,354 |
| Six songs | 3 of 6 | 591 | 460 | 2,162 | 4,224 |
| Great Giana Sisters | 6 of 6 | 534 | 469 | 2,696 | 4,094 |
| Delta | 10 of 10 | 516 | 468 | 2,430 | 3,116 |

The peak of the DTX reader rises by 700 to 2,300 cycles. The tools
should compare it with the 6,656 cycles a call of R4.5 in the
[requirements](../requirements.md#r4-the-player).

</details>

<details>
<summary>Simpler projects: build, tests, cores and old formats</summary>

## Simpler projects

The first six rows leave every tune file and every cycle as it is.

| Change | What goes | Work and risk |
|---|---|---|
| Switch on the cache of the rig, `YMXR_CACHE` | 82% of the CPU time of the matrix, from 78.6 to 14.4 seconds | Done: `RigCallsTest` and [the jobs on GitHub](../tools.md#19-the-two-trees) set it |
| Move several pads at once when the build makes the tables of the linker | 37,200 runs of the assembler became 2,890 | Done, with [16 sets of pieces](../LINKER.md#the-library) |
| Test every combination of three switches, in place of all six | 64 runs of the matrix become 12 | Small. A fault that needs four switches together would pass |
| Use the document checks in the jar of YMXS | 929 lines in YMXR, and 2,610 in DTX, ST4 and MAAT | Small. The other three need the jar for their tests |
| Make raster and callbacks a choice of the linker | 96 cores become 24: 144 files, 5.3 of 7.0 MB | Medium. Two more choices in the linkers of Java, Go and RhYMe |
| Go on from 24 cores to 6 | 36 more files, 1.0 MB | Large |
| Drop the warning about the ticks of a buffered tune | About 3,400 lines, and up to 1,270 of tests | A decision. The warning was silent on 555 dumps and 18 songs |
| Read YMXS files from version 13 on | About 1,630 lines, and up to 3,850 of tests | 33 files have to be converted first |
| Drop CSV from YMXS | About 2,300 lines, and 2,800 of tests | Ask users outside the repositories first |
| Drop recuts from the format and the player | About 900 lines of 68000 code | RhYMe writes tunes without them. Check other writers |

Each DTX reader has the code of a refill three times, and `DTX_step`
repeats `DTX_advance` for jumps. One copy would add 34 cycles to a turn
with a refill.

**Is one implementation enough?** It is the largest saving here, and the
largest risk. YMXR and YMXS are both written twice: 25,100 lines of Java
and 25,300 of Go, without tests. Of the last 100 commits that changed
either tree of YMXR, 93 changed both. The jar, the WebAssembly build and
the parity tests all depend on the pair.

</details>

<details>
<summary>A pool of blocks, and ideas that need an experiment</summary>

## Ideas that need an experiment

### A pool of blocks

Cut each grouped column into blocks of 8 or 16 rows, and keep each
different block once. The player follows a list of offsets, which is cut
and shared in the same way. A row then costs a few reads through
pointers, without a ring and without unpacking.

| Files and state blocks | Bytes | Mean cycles | Peak cycles |
|---|---:|---:|---:|
| 19 dumps, DTX5 today | 101,504 | 587 | 2,870 |
| 19 dumps, DTX6 today | 145,288 | 446 | 1,624 |
| 19 dumps, pool | 77,894 | 112 | 924 |
| 6 songs, DTX5 today | 99,472 | 792 | 3,074 |
| 6 songs, DTX6 today | 110,470 | 581 | 1,992 |
| 6 songs, pool | 102,546 | 135 | 1,428 |

For a dump the pool needs the memory of grouped DTX5 and a fifth of its
cycles. In a set the files weigh more. Against DTX6 of today the pool is
9% to 12% smaller for Great Giana Sisters and Delta, and 17% to 35%
larger for the five other sets. Its code is 294 to 536 bytes, against
1,460 to 2,000 for a DTX reader.

The measured code writes into its instructions, so it has to run in RAM.
On a 68030 it needs a flush of the cache, or about 10 cycles more a
column.

**The experiment:** after the grouped columns, write the pool as one
more DTX variant in one language. Let the writer select the pool or DTX5
for each tune, and run the conformance kit. The variants DTX4 and DTX6
were 5,632 and 9,688 lines.

### Further ideas

| Idea | Possible gain | Experiment |
|---|---|---|
| Two rows of a volume source in one byte | Half of the bytes of a source with up to 16 values, for about 26 cycles more a tick (counted) | Build two handlers that read the same byte through two pages, and pack the sources of the ten songs this way |
| Sources packed in the file, and unpacked at init | All tunes of a set share one place for unpacked sources, as large as the largest tune needs. Sources are 174 of the 357 KB of the ten songs | Pack those sources with DTX3 to DTX6, and compare the packed files and the place for them with today |
| Two YM2149 registers in one `movep.l` | About 34 cycles for each tone period that a row writes (counted). It depends on the mirrored addresses of the YM2149 in the ST and the STE | Run it on both machines, and keep the present code for others |
| A player that the linker puts together from parts | One set of parts in place of 96 cores and their tables. A new switch then needs only its part | Link one core from parts, and compare it byte by byte with the present one |
| The program clock at one tick of Timer C a row, in place of three | About 370 cycles a row at 50 Hz, in programs only (counted). The rates become 49.95 and 59.94 Hz | Run it in Hatari at 50 and 60 Hz |
| One implementation in place of two | 25,000 lines of Java or of Go | Run the tests against the Go tools as WebAssembly, and check their speed and the users of the jar |

</details>

<details>
<summary>Ideas that were tried or parked</summary>

## Tried or parked

| Idea | Result | Source |
|---|---|---|
| A mask column for groups that a row leaves unset | 216 cycles less where a row skips all three groups. It raises the longest refill, and R3.5 does not allow it | [plan.md](plan.md#what-was-measured-and-left) |
| Two gate bits in columns | 9 cycles less on average, but 7 to 24 more in six of eleven tunes | [plan.md](plan.md#what-was-measured-and-left) |
| Two steps of the ST4 decoder combined at the end of a gamma code | All three attempts decoded wrongly | [plan.md](plan.md#what-was-measured-and-left) |
| Rings by slot, and more single rings | 3% less memory | [odipar/DTX#145](https://github.com/odipar/DTX/pull/145), closed without a merge |
| A ring of a different size for each column | Left for a later DTX variant | |
| Plain timing for the buffered player | Dropped. SPEC.md 4.2.1 allows the difference | [odipar/YMXR#477](https://github.com/odipar/YMXR/issues/477) |
| A guard against overload in the player | Declined. The tools report a warning | [odipar/YMXR#356](https://github.com/odipar/YMXR/issues/356) |
| A third core, with one interrupt level and software end of interrupt | Parked | |
| Phrases of variable length with events | 42% more bytes in the files than a pool of blocks | 19 dumps |
| Unset rows written as repeated values | 1.6% fewer packed bytes, and 2.3 more register writes a frame | 37 dumps |
| A routine for each combination of registers that a row sets | The steps for the registers fall from 411 to 155 cycles. The column that selects the routine adds 30% to the register columns, and the routines about 2,000 bytes | 7 songs |

</details>

<details>
<summary>How the figures were made</summary>

## How the figures were made

The play call, the DTX readers and the ticks ran in Unicorn, with the
cycle counts of DTX. A tick includes 44 cycles for the entry of the
interrupt and 20 for `rte`. The ticks ran one after another, at the rate
of their timers.

Each built change ran beside the present core, and a script compared
every write to the YM2149 and the MFP. The new entry and the new ticks
were compared on 11 dumps and songs, 14 tunes of the kit and 40 random
tunes. The comparison included init, the end of a tune, later calls,
exit and a second init. For the new square a tick also came at each
instruction of a call that starts it.

The sizes are of tables that a changed packer wrote. The grouped columns
and the shared streams were unpacked again and compared with the rows of
the tune. A figure with *counted* as its basis was calculated from the
cycles of the instructions and the number of times they run. The changed
sources and the scripts were temporary.

</details>
