# Lazy claims

This document is the design of the lazy core: a player assembled with
`YMXR_LAZY=1`, which claims a timer one call before the first row that
runs the timer's effect, keeps the host's settings of that timer at the
claim, and restores them at stop. It is informative: once the lazy core is
built, [SPEC.md](SPEC.md), [BINARIES.md](BINARIES.md) and
[tools.md](tools.md) define it, and where this document and those differ,
they are the rule. A player assembled with `YMXR_LAZY=0`, the default, is
the player of release 0.25.0 byte for byte.

## Why

The default core claims, at init, the timer of every effect the effects
used byte marks (SPEC.md 4.1 step 6), so the player owns each of those
timers from init, also where the tune first runs the effect minutes later.
Timer C is the operating system's 200 Hz clock and Timer D the clock of
the serial port. The lazy core leaves each timer with the host until the
call before the first row that runs its effect, and at stop puts back the
settings the host had at the claim.

## The switch

| part | lazy core |
|---|---|
| assembly switch | `YMXR_LAZY=1` (rmac `-dYMXR_LAZY=1`); 0 by default |
| tool flag | `-lazy`, of `ymxs-to-sndh` and `ymxr-sndh` |
| name in the documents | lazy claims |
| descriptor flag | bit 5 of the SNDH core's flags word (BINARIES.md 2.3) |
| cores | one for each combination of the other switches: 32 SNDH cores become 64 |

`-lazy` combines with `-perf`, `-lean`, `-abs` and the switches a tool
selects from the tune, as `-lean` does with the others. A program's stub
stops all four timers itself before the core's init (BINARIES.md 4), so a
program plays the same on either core, and the program tools leave the
flag out.

## When a timer is claimed

A row *runs* effect i where it sets the effect's source, control, count,
mapping or cut column. Each such row writes the timer's registers, or
reads them as the player's: a start writes the select and the vector, a
row that sets the count writes the data register, a stop and a reset
write the select, and a remap and a recut read the select to test whether
the timer counts. A row that sets the target column alone leaves the timer
as it is (SPEC.md 4.3).

The lazy core claims the timer of effect i, effects in order 0 to 3:

1. at init, after it reads row 0, where row 0 runs effect i;
2. otherwise at the end of the call before the first row that runs effect
   i: once the advance has read the next row, for each effect still
   unclaimed that the next row runs.

The claim comes after the last write of the call, so every write of every
frame comes at the cycle at which the default core makes it. The host has
the timer until one frame before the row that runs the effect.

Until every effect of the effects used is claimed, the end of each call
reads the five columns of each unclaimed effect: under 100 cycles an
effect, counted from the 68000's manual, after the last write; the rig
measures the built figure. Once every
effect is claimed, a branch of 10 cycles passes over the reads. Init
patches these reads as it patches the frame's read sites: a constant
column reads as its constant, and a column the tune's version leaves out
reads as unset.

The first pass through the rows reaches every row, so by the time a tune
that repeats reads row RR again, every effect it runs is claimed.

## Before the claim

Each frame, the player reads the select of every timer of the effects
used, also of effects the row leaves alone:

- the sync's test of the voices a counting timer writes (`SBUSY`), in a
  tune that syncs a voice;
- copy from frame's reread of the effects' records (`ymxr_cread`, and its
  test in copy.S), in a tune that copies from frame;
- the sync's first words (`ymxr_sfirst`), which compare each vector with
  the handler of a target of a sync.

Before the claim, the host's timer may count, and TOS's Timer C always
does. A read of its select would count the host's timer as the player's:
the frame would leave out of its sync the voice the player's target of
that effect writes, and copy from frame would read a record of an effect
the tune has yet to start.

Until its claim, each such read of timer i reads its select as 0, a
stopped timer:

- init writes 0 over the select mask in `SBUSY` and over the timer's mask
  byte in `ymxr_timers`, and the claim writes the masks back;
- an `and.b` with a mask of 0 costs the cycles an `and.b` with the mask
  costs, so the frame runs at the cycles of the default core;
- the host's vector is the address of a host handler, so `ymxr_sfirst`'s
  comparison fails, as it fails in the default core for the tick handler
  init aims the vector at, and both cores branch the same way.

Init writes both masks on every init, as it writes the level drop of
every handler: a set inits one loaded copy for each subtune.

## The claim

The claim keeps the host's settings and claims the timer in one window at
level 7:

1. Read the vector, the control register, the enable register and the
   mask register into data registers: 52 cycles.
2. Claim the timer (SPEC.md 2.3.3): the six writes of the default core's
   claim, 100 cycles.

After the window, the player stores the four values in the workspace and
writes the masks back. The window with the change of level is under 200
cycles, counted. A tick of another timer due inside it waits for its end,
once for each timer a tune claims; a sync of length 16 runs at level 7 for
over 1,000 cycles (SPEC.md 1.12.3).

The workspace of a lazy core has a block after the transformations' block:

| bytes | meaning |
|---|---|
| 8 a timer, effect order | the vector, the control register, the enable register and the mask register as the claim read them, and the host's count, a word |
| 1 | the claims: bit i set once the timer of effect i is claimed |
| 1 | 0 |

The descriptor's field at 20 is the fixed workspace of each core
(BINARIES.md 2.2), so the tools read the larger figure of a lazy core from
it.

## The restore at stop

In place of the release of SPEC.md 4.7 step 1, for each effect whose bit
of the claims is set, in order 0 to 3, at level 7:

1. Write 0 to the timer's four bits of the control register, the other
   four as they are, and clear its pending bit.
2. Where the host's count is 1 to 256, write it to the data register, 256
   as 0. A write to a stopped timer's data register sets the count and the
   reload value.
3. Write the kept vector.
4. Set or clear the enable bit and the mask bit as the kept registers
   have them.
5. Write the timer's four bits of the control register as kept, the other
   four as they are: the host's timer counts again.

Then clear the claims. The stop leaves a timer whose bit of the claims is
clear as it is.

## What the MFP leaves to the host

- **A latched tick.** The claim clears the timer's pending bit (SPEC.md
  2.3.3), so a tick the host's timer latched before the claim is dropped.
  Left pending, it would run the player's handler. That is one tick at
  most, as at init in the default core.
- **The rate.** A read of the data register returns the count running
  down, and the reload value is write-only. The restore writes
  the host's count where the host wrote it into the workspace, a word for
  each timer, between init and stop; otherwise the host's timer counts on
  from the count the player wrote last. An SNDH host reaches only the
  three entries, so BINARIES.md 2.8's note on data registers applies to
  it.
- **The phase.** The host's timer starts a new period at the restore.

The claim and the restore leave the rest as they were:

- Timers C and D share a control register. A select written to a counting
  timer neither stops it nor reloads its count (SPEC.md 1.9), so the
  claim and the restore of one of the two write the other's bits back as
  they read them, and TOS's clock counts on.
- The enable and mask bits are changed a bit at a time at level 7, the
  other bits of each register as they are.
- A write that clears a pending bit as the MFP raises the interrupt runs
  the vector at `$60` (SPEC.md 2.3.4). The SNDH core writes its `rte`
  there at init, before any lazy claim; a host that calls the player
  directly provides the `rte` while a tune plays, as it does for the
  default core.

## Timing

The lazy core keeps the timing of the default core in:

- every tick: the handlers are the same code, and each period is the
  period the row sets;
- every write of every frame, at the same cycle from the start of the
  call;
- every sync of a voice: the five writes of SPEC.md 1.12.3, with 2n steps
  from write 1 to write 3; at a start, the select's write and write 1
  `SSTART_CYCLES` apart; and the sync of a tick of a target of a sync;
- each frame's reads of the select of each timer, through the masks
  above.

It differs in three places:

- The call ends later: under 100 cycles for each effect still unclaimed,
  10 once every effect is claimed, all after the last write.
- One window at level 7, under 200 cycles, for each timer a tune claims,
  at the end of the call before the timer's first row.
- Until its claim, the host's interrupts on a timer keep running, as
  Timer C's do today under a tune that leaves effect 3 out.

### The square sync

The sync depends on three intervals, and each is the same in both cores:

- The five writes are one routine at level 7, and the claim runs at the
  end of a call, outside it.
- At a start, the claim has already run, one call earlier, when the start
  writes the select, so the interval from the select's write to write 1
  is `SSTART_CYCLES` in both cores. The timer is stopped at the start in
  both, so the start runs the path of a stopped timer.
- A tick of a target of a sync syncs inside its handler, the same code in
  both cores.

Which voices a frame syncs depends on `SBUSY`, and the masks above keep an
unclaimed timer stopped there.

## The SNDH core

The lazy SNDH core differs from BINARIES.md 2.7 to 2.9 in two steps:

- Init keeps the vector at `$60` alone, and writes its `rte` there; the
  player keeps each timer at its claim.
- Exit calls the stop, which restores the claimed timers, and then
  restores `$60`.

Play is the same, its write of `$DF` to ISRB included. The SNDH file's
`FLAG` tag and its clock tag are the same too: they list every timer the
set claims at some row, and a host leaves each of them to the player for
the whole tune.

## What the change edits

| part | change |
|---|---|
| `68k/player/switches.S` | `YMXR_LAZY`, 0 by default |
| `68k/player/equates.S` | the workspace block of a lazy core |
| `68k/player/init.S` | the claims of row 0's effects, a select mask of 0 for every other effect, the end-of-call reads' sites |
| `68k/player/play.S` | the end-of-call reads and the claims |
| `68k/player/ticks.S` | the claim with its keep, and the restore |
| `68k/player/stop.S` | the restore in place of the release |
| `68k/player/sync.S`, `68k/player/tables.S` | the masks as patch sites |
| `68k/YMXR_sndh.S` | the lazy core's init and exit |
| `68k/player/pieces.S`, LINKER.md | the pieces of each effect's claim and restore |
| the Java and Go trees | `-lazy`, the cores' names, descriptor bit 5 |
| `go/binaries/data` | the 32 lazy cores and their pieces; the 32 default cores byte for byte |
| SPEC.md | 2.3.3 the restore; 4.1 step 6 and 4.2 the lazy claim; 4.7 step 1 the restore |
| BINARIES.md | 2.3 bit 5; 2.2 the workspace block and the host's counts; 2.7 to 2.8 the lazy core |
| tools.md | `-lazy`, and the rig's `-lazy` mode |
| glossary.md, terminology.md | lazy claim, restore |
| README.md, RELEASES.md | this document; the release note |

## Tests

The rig, `68k/test/emu/test_ymxr.py`, gains a `-lazy` mode:

1. Every tune of the kit and the corpus writes the chip on the lazy core
   as on the default core: the same writes at the same cycle from the
   start of each call, and the same ticks.
2. A host's Timer D with a separate vector, count, enable bit and mask
   bit, its vector changed between init and the claim: every register of
   Timer D is the host's until the call before effect 1's first row; after
   stop, the vector, the control bits, the enable bit and the mask bit are
   those of the claim, and the data register is the host's count where the
   host wrote one.
3. Timer C counting at TOS's rate under a tune whose effect 3 first runs
   at row N: Timer C's bits of the control register are `$50` until the
   call before row N, and the voices each frame syncs are those of the
   default core.
4. The cycles of the end-of-call reads and of the claim's window against
   the figures above.

The Java and Go suites read the core's name, the flag and bit 5 of the
descriptor. A build after the change leaves each default core in
`go/binaries/data` byte for byte as it is.
