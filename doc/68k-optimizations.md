# 68000 optimization opportunities

Review of `3e4970c` (0.36.0). Prototypes used temporary source copies.
Unless specified, proposals keep the tune format and bound layout.

Saving fewer registers almost halved PRG overhead in Hatari. For
[direct play](#direct-play), examine [row reads](#frame-procedure)
and [refills](#dtx-refills). For fast effects, start with
[timer ticks](#timer-ticks).

## Priorities

| Priority | Change | Cost it addresses | Evidence |
| --- | --- | --- | --- |
| First | Narrow the PRG register save | Every standalone play call | Hatari prototype |
| First | Specialize the play loop for repeating tunes without claims | Every eligible direct play call | Unicorn prototype on DTX3, DTX4 and DTX5 |
| First | Prefetch expensive DTX refills with a deadline | The slowest decoder frames | Refill measurements |
| First | Try marking the end of one hot cut in a private source copy | Fast counted ticks | Existing marked and counted handlers |
| Next | Pretranslate a hot mapped source | Fast lookup ticks | Existing PC-relative key store costs 24 cycles |
| Next | Compile sparse register writes and effect commands | Frame interpretation and the code of a buffered slot | Ordinary fixtures average few PSG writes on several tunes |
| Next | Prepare handler operands outside level 7 | Start, recut, remap and deferred-start latency | Code review and existing timing traces |
| Later | Generate a playback program from the tune | Frame and tick work on a standalone build | Design experiment |

## Proposed changes

<details>
<summary>Frame procedure and DTX refills</summary>

## Frame procedure

### A play loop for repeating tunes

`YMXR_play` tests `WS_ROWS`, decrements it after writes and reloads
it at wrap. Claims need it. For repeating tunes without claims, DTX
supplies the repeat row. Skip both checks. Preserve timing by
advancing after PSG/MFP writes.

If all subtunes qualify, omit checks at link time. Otherwise patch
at init and restore on changes. Subtract dispatch from the
[measured savings](#repeating-tunes). Start unbuffered. Buffering
also needs `WS_LEFT` and `BF_ENDED`.

Test transitions both ways with claims and play-once tunes, later
tables in shared images, loops in the ring (Circus) and replayed
loops (Turrican).

[Play entry and tail](../68k/player/play.S#L54) ·
[DTX image and loop bounds](../68k/player/init.S#L88)

### Register and effect columns

Linking removes unused effects. Direct play still tests every
register and reads active effect heads.

- **Prepack writes.** Bind ordered select/value words. Enter
  `YMWRITES` by length. A count and `w` words cost `2 + 2w` bytes per
  frame before indexing or compression. Compare separate lists and
  compressed rows on sparse tunes and dense Turrican 2. Keep columns
  for old readers.
- **Mark active effects.** Use a mask beside operands to select linked
  entries. Distinguish count changes from target, source, control,
  mapping and cut updates. Pending starts and restores still require
  live timer state and access rights.
- **Mark register writes.** Compare an extra DTX mask column with
  combined operations and values. Weigh size, refill and dispatch
  costs against tests saved.
- **Fix a target.** If starts and changes all use one register, encode
  select and keep mask at link or init before the tick. Retain the
  general path for changes on running timers.

Interleave ticks when comparing write order. Preserve explicit zeros
(including fine and envelope bytes set through other columns), mixer
port bits, envelope retriggers and repeated writes affected by ticks.

[Register columns](../68k/player/columns.S#L62) ·
[Effect head](../68k/player/effect.S#L121) ·
[Frame steps](../68k/player/play.S#L92)

## DTX refills

DTX advances after PSG/MFP writes. A [refill](#peak-refill) can
still exceed the remaining frame budget. Longer periods can lower the
mean and raise the peak. Compare with current DTX3, DTX4 and DTX5
packers, rings and units. [Performance](performance.md#the-play-call) ·
[Periods](performance.md#a-period-multiple) · [Formats](dtx5.md)

- **Schedule refills.** Limit file bytes, workspace and peak cost
  separately. Pair refills with each row's effect cost across intro,
  wrap and repeat. Moving work to cheaper rows requires a DTX change
  and proof that every row is ready on time.
- **Decode ahead.** Fill a ring of derived rows or a second decoded
  period in the main loop. Mark only complete rows or periods ready.
  Direct play retains live vectors, timers and places, especially for
  sync and copy from frame. A later DTX ABI could bound cycles with
  partial refills.
- **Limit parsing bursts.** At packing, count short operations and
  wraps. Try longer matches or literals for a few extra bytes.
  Include fixed costs outside the decoder.

Before changing ABI or ring ownership, compare schedules on identical
streams and existing images (`-cycles -refill`). Separate effect and
refill costs on the worst row.

</details>

<details>
<summary>Timer ticks, transformations, starts and recuts</summary>

## Timer ticks

### A cheaper place and end test

Marked ticks test the output value's end marker. Counted ticks
compare place with end place. Wide ticks advance each column. In
either playback mode, cycles per second equal tick cost times rate.
[Tick handlers](../68k/player/ticks.S#L192) · [Wide
ticks](../68k/player/ticks.S#L377)

- **Mark a frequent cut.** If bit 7 is free, copy the span, clear
  early markers, mark the last row and loop to the first. Convert
  addresses to logical rows on reset, remap and recut. Keep live
  and armed copies immutable. Use counted handlers for full-byte
  values and rare cuts.
  Omitting the comparison saves at most 20 cycles per ordinary tick
  before copy, RAM and setup costs.
- **Share a place.** Store two or three columns by row as select/value
  longwords. Load one pointer, repeat `MOVE.L (An)+,(Am)` and save
  one place. Count saving and restoring both address registers, end
  test, EOI and level changes. Pairs in code may still need several
  PC-relative patches.
- **Reserve a register.** A standalone host controlling every path
  could reserve an address register for its busiest timer's place.
  Define ownership, startup, reset, exception and shutdown in a
  separate ABI. Exclude TOS calls, SNDH callbacks and arbitrary host
  code from tests.
- **Compile short patterns.** Extend immediate square and one-row
  writes to bounded sequences encoding place. Count dispatch or vector
  changes per tick. Preserve selection, place on starts without reset
  and deferred start timing.

### Transformations and lookup pages

Lookup patches the next instruction's displacement with the key
before reading the page. The page byte can change independently of
place. Prefill avoids many runtime copies. Fallback pages already
track bank and use.
[Lookup tick](../68k/player/lookup_ticks.S#L16) ·
[Page selection and fill](../68k/player/lookup_pages.S#L51) ·
[Prefill](../68k/player/lookup_prefill.S#L21)

- **Precompute a mapped column.** An ordinary mapped tick adds 24
  cycles before setup and remaps. Try an identity handler on a copy
  cached by source, mapping, valid rows and fill rules (including
  markers and mixer bits). Transfer logical place on remap. Keep
  lookup for frequent changes and copies beyond PC-relative reach.
- **Prefill costly pages.** Rank misses by effect, transformation and
  fill kind to reduce total or peak fill cost. Ticks retain lookups.
  Share identical immutable pages within effects, then across them
  if low displacement bytes and signed reach permit. Reserve separate
  writable pending and fallback banks.
- **Shorten fallback fills.** Plain fills group `MOVEM.L` operations.
  Try fixed marker and mixer loop lengths or an expanded mirror. Mask
  interrupts only to select the completed page and operands.

### Starts, recuts and claims

Starts, remaps, recuts and deferred installs patch handlers. Keep
level 7 from reading the live place to installing the new handler. A tick
advancing the old place could lose a row. Claims and restores must
preserve host MFP settings. [Wide start](../68k/player/start.S#L580) ·
[Recut](../68k/player/cut.S#L673) ·
[Remap](../68k/player/lookup_remap.S#L32) ·
[Claim list](../68k/player/play.S#L224)

- **Prepare an inactive handler.** In a bank separate from running
  and armed handlers, prepare selects, displacements, cells, offsets
  and pages. At level 7 read live place, finish operands and select
  the handler. Start with place reset and a single-bank fallback.
  Count total and masked time.
- **Reduce place transfer cost.** Keep `ymxr_rem`'s initial compare.
  Try powers of two, a proven single subtraction or bound reduction,
  and cut descriptors for common transitions. Compare small offset
  tables with `DIVU`. Preserve absolute reach, cut and repeat rules.
- **Combine claim events.** Keep the due row. Group adjacent events
  only if order and MFP behaviour permit. Checks already end at list
  exhaustion. Measure claim and restore frames and level 7 duration.
  Preserve the other C/D nibble, enable and mask bits, host vector
  and cancellation of latched ticks.

</details>

<details>
<summary>Sync, copy from frame and buffering</summary>

## Sync and copy from frame

Five-write sync depends on fixed short gaps and a long gap scaled
by sync length. Preserve start phase and affected source places.
Optimize before the first bus access or after the last.
[sync.md](sync.md) · [Frame sync](../68k/player/sync.S#L327) ·
[Sync at a start](../68k/player/sync.S#L1546)

- **Fix constant sync lengths.** Bind delay entry to skip displacement
  writes per tick. Copy only the required delay per bank. Check bus
  timing separately for frames, source ticks and copy ticks.
- **Use sync delays.** Replace part of a long delay with a RAM update
  only at equal cost on every path and with results hidden until the
  last write. Keep level 7 throughout. Compare ST and STE traces and
  listen on hardware.
- **Update copy ownership on changes.** `ymxr_cregs` rechecks effects
  during pending starts. Update or mark ownership at install, stop,
  expiry, claim and restore. Apply deferred changes with the handler.
  Compare with recomputation at every interrupt boundary. Preserve
  frame values and per-target register suppression.
- **Compile common copy paths.** Emit required tests and stores only.
  Patch mapped immediates on value or mapping changes. Compare frame
  cost with tick savings. Preserve when ticks observe fine, coarse
  and envelope writes.

[Copy ownership scan](../68k/player/play.S#L468) ·
[Copy handler selection](../68k/player/copy.S#L495) ·
[Measured copy paths](performance.md#copy-from-frame)

## Buffered play

Advance builds code and a register block in the main loop. Play runs
the code and writes the block. For G > 0 arming also checks events
near frame start.

[Buffered measurements](performance.md#a-buffered-core) ·
[Ring ABI](buffered.md)

- **Emit immediate writes** for timers modelled as stopped at start.
  Otherwise read at play. Compare slot bytes and play cycles on kit
  starts.
- **Set G per subtune.** Voice sync uses 506, effects 102. Try 102
  when a sync target's handler never syncs to reduce arming cost.
- **Check indices** in the key loop. Skip advance (`d0.w` = 0) if
  the slot after the write index is occupied. A full ring already
  returns at the first test.

[Advance](../68k/player/play.S#L39) ·
[Ring at init](../68k/player/buffer.S#L6457) ·
[Slot code macros](../68k/player/emits.S#L12) ·
[PRG ring](../68k/YMXR_prg.S)

</details>

<details>
<summary>Clocks, linking and a compiled player</summary>

## SNDH and program clocks

- **Cache the aligned workspace address** after each successful init,
  including relocation and subtune changes. Keep the descriptor offset.
  Save only live registers that `sndh_play` and `sndh_advance` can
  change. Check public preservation rules on normal, idle and end paths.
- **Share the PRG interrupt save** with a private play entry. Keep public
  SNDH conventions. Omit a duplicate Timer C EOI only after checking
  Timer D progress and nested Timer C phase updates during play. Preserve
  spurious interrupt handling and timer restoration.
- **Select a countdown** for exact MFP divisors and a direct entry for
  one row per tick. Keep phase accumulation for fractional rates and
  nested catch-up. Check cadence from the first armed tick through a slow
  frame crossing another Timer C tick before removing the busy test.
- **Compare callback and active rates.** Play every callback with fewer
  saves at equal rates. Try a countdown for exact divisors and keep phase
  for fractions. Reset phase on selection. Preserve descriptor offsets
  and the `played` flag used by PRG and SNDH hosts.

[SNDH play and advance](../68k/YMXR_sndh.S#L177) ·
[Timer C](../68k/YMXR_prg.S#L783) ·
[Mixed clock](../68k/YMXR_clock.S#L31)

## Initialization, layout and linking

- **Size records per set.** `WS_SOURCES` (starts and loops) and `WS_WIDE`
  reserve 2,032 bytes. Use the maximum subtune source count or allocate
  wide records separately. Compare indexing with one extra indirection.
  Keep the previous workspace for carried players. Include DTX state,
  pages and stack in RAM totals.
- **Make init patches reversible.** Share identical lists or store
  changes from a template. Restore previous bytes for columns, effects,
  handler ends and sync. Set vectors and enable timers last. Test ordered
  init pairs across mapping, sync, deferral and callbacks.
- **Place frequent sources and pages near handlers.** Use absolute
  addressing beyond signed reach. Mixed addressing needs descriptors or
  relocation data per handler. Check short branches, lookup alignment and
  slot bounds against whole-core `-abs`.
- **Choose layout and packing together.** Compare page order, workspace,
  code and DTX images. Keep size as the default. Report extra bytes for a
  lower peak or cheaper ticks.

[Workspace layout](../68k/player/equates.S#L94) ·
[Source resolution](../68k/player/init.S#L107) ·
[Lookup reach checks](../68k/player/lookup_checks.S) ·
[Linker](LINKER.md)

## A compiled player

Compile each distinct event sequence once. A frame stream selects
routines, operands and loop points. Unroll PSG writes. Use buffered
slot entries for prepared starts and timers. Keep live MFP reads for
cuts, sync and deferred events. Compare full compilation with compiling
only the loop at init, leaving the intro compressed. Fall back to
ordinary play if space runs out.

Compare interpreted, packed and compiled playback on sparse tunes,
dense tunes and sets using the measures below. Include interrupt entry
to first write. Interrupts must see either the old handler or the
complete new one.

For high-rate MFP effects compare a separate STE DMA renderer on
sound, mixing and phase. ST playback still needs PSG and MFP.

</details>

<details>
<summary>Verification by build and timing model</summary>

## Verification

Before adopting a prototype, use the matching cases below. Unicorn
checks operations and nominal instruction cycles. Hatari measures bus
timing and interrupt behaviour. Check PSG timing, MFP priority and
self-modifying code near instruction fetch on hardware.

| Change | Check |
| --- | --- |
| Play loop and register emission | Compare ordered PSG writes with `-cycles`, `-kit` and `-linked`. Check explicit zeros and repeated envelope shapes. |
| Tick layout and remap | Run `-hatari` and `-xpatch` with the applicable `-map`, `-abs`, `-defer` and `-cb` modes. Include marker and pass boundaries, pending starts and callbacks. |
| Cut and claims | Run `-onlycutting,claims`, `-lazy` and `-restore`. Verify the live place and host state around ownership changes. |
| Sync and copy | Run `-hatari` over the sync kit and `ym/square-sync`. Compare the five bus writes, the phase at start and ticks landing during frames. |
| Init and linker | Run `-onlysets,switches,outofreach` and `-linked`. Check placed data and ordered subtune changes through the same core. |
| PRG and SNDH | Run `-clock`, `-stub` and `-mixed-clock`. Check row counts, callback register preservation and Timer D service during play. |
| Buffer and prefetch | Run `-split`, `-advance`, `-ticked` and `-ring`. Check full, empty and interrupted rings, the slot of the end of the tune and host edits. |

Report mean and peak play, advance and combined player and timer
cycles per frame. Include maximum time at level 7, linked bytes, RAM
above the host stack and startup cost (load or init). Faster callbacks
can increase total CPU use or delay ticks.
[Rig](../68k/test/emu/test_ymxr.py) ·
[MC68000 instruction timings](https://www.nxp.com/docs/en/reference-manual/MC68000UM.pdf)

</details>

## Appendix - prototype results

<details>
<summary>Direct play, PRG register saves and effect lookup</summary>

## Measurements

### Direct play

First 1,024 successful calls per tune, ticks disabled. Prebuilt Go tools
converted and bound tunes. rmac assembled plain players for dumps and
deferred and lookup players for kit tunes. Unicorn used DTX cycle counts.
P99 uses nearest rank. One PSG write pairs select and value.

| Tune | Mean play | p99 play | Max play | Mean PSG writes |
| --- | ---: | ---: | ---: | ---: |
| Big - Samantha Fox Strip Poker 6 | 1,082.6 | 2,572 | 2,820 | 0.59 |
| Synergy Credits | 1,783.5 | 3,020 | 3,260 | 2.06 |
| Turrican - world 4-3 | 1,525.0 | 3,076 | 4,354 | 3.65 |
| Turrican 2 - world completed 1 | 1,505.2 | 2,662 | 4,122 | 11.17 |
| voices | 1,529.2 | 7,996 | 8,178 | 0.08 |
| cuts | 3,364.2 | 5,400 | 5,400 | 0.60 |
| sync-copies | 6,537.7 | 9,292 | 9,292 | 1.98 |

`voices` peaked above the dumps despite few writes. Check effects there
and register writes on Big. See [full passes with ticks](performance.md).

### PRG register save

PRG `tick` uses `d0/a0-a1`. SNDH preserves the rest. Two `MOVEM.L` masks
reduced saves from `d0-d7/a0-a6` without changing either stub's size.
Hatari counted ordinary Timer C wrapper instructions on the clock fixture,
excluding SNDH play. Paired runs matched ticks and rows.

| Rate | Timer ticks per run | Rows per run | Baseline cycles per row | Prototype cycles per row |
| --- | ---: | ---: | ---: | ---: |
| 50 Hz | 2,161 | 720 | 416 | 224 |
| 60 Hz | 3,458 | 864 | 416 | 224 |

The mixed-rate stub was assembled only. Before release, check mixed-rate,
VBL and Timer C traces.
[PRG wrapper](../68k/YMXR_prg.S#L713)

### Effect record lookup

A workspace offset table replaced index arithmetic in `ymxr_widestart` and
both `ymxr_widereset` builds. Keep it in the same linker piece (+16 bytes
per core). Direct play matched return values and ordered PSG and MFP
writes on eleven dumps and ten kit tunes.

| Tune | Mean saved | Most saved in one call |
| --- | ---: | ---: |
| voices | 2.13 | 104 |
| counted | 6.35 | 78 |
| sync | 1.62 | 26 |
| sync-copies | 1.29 | 26 |
| sync-starts | 2.18 | 26 |

The eleven dumps saved zero. For `ymxr_arm`, `ymxr_pend` and
`ymxr_copywide`, check whether callers reuse the unscaled index.

[Wide start and reset](../68k/player/start.S#L480) ·
[Deferred starts](../68k/player/deferred.S#L523) ·
[Copy start](../68k/player/copy.S#L132)

</details>

<details>
<summary>Repeating tunes and the peak refill</summary>

### Repeating tunes

Omitting both checks preserved status and ordered PSG and MFP writes
across loop wraps with ticks disabled. The prototype assumed eligibility.
Check it at link or init.

| Tune | DTX image | Calls | Mean cycles saved | Cycles saved at wrap |
| --- | ---: | ---: | ---: | ---: |
| Circus Attractions 2 | 3 | 1,024 | 76.00 | 118 |
| Circus Attractions 2 | 4 | 1,024 | 76.00 | 118 |
| Circus Attractions 2 | 5 | 1,024 | 76.00 | 118 |
| Turrican - world 4-3 | 3 | 3,840 | 62.03 | 118 |

| Ordinary call between wraps, MC68000 timings | Cycles |
| --- | ---: |
| Entry test and word branch that falls through | 28 |
| Long decrement and short branch to advance | 34 |
| Measured saving with both checks omitted | 62 |

### Peak refill

| Published Turrican - world 4-3 peak call | Cycles |
| --- | ---: |
| DTX advance | 3,716 |
| Total call | 4,412 |

</details>
