# 68000 optimization opportunities

This review covers commit `3e4970c` (0.36.0). Prototype builds used
temporary copies of the sources. The proposals preserve the tune
format unless they specify a new bound layout.

In Hatari, saving fewer registers almost halved the PRG work around
play. For ordinary tunes, focus on [row reads](#frame-procedure)
and [DTX refills](#dtx-refills). For fast effects, examine
[timer ticks](#timer-ticks). See [direct play measurements](#direct-play).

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

`YMXR_play` tests `WS_ROWS`, decrements it after writes and reloads it at
wrap. Claims also use it. For repeating tunes without claims, DTX already
supplies the repeat row. Skip both checks and advance after the PSG/MFP
writes to preserve their timing.

Omit both checks at link time if all subtunes qualify. Otherwise patch at
init and restore on each change. Deduct dispatch from the [measured
savings](#repeating-tunes). Start unbuffered. Buffering also needs
`WS_LEFT` and `BF_ENDED`.

Test transitions both ways with claims and play-once tunes. Include later
tables in shared images, loops in the ring (Circus) and replayed loops
(Turrican).

[Play entry and tail](../68k/player/play.S#L54) ·
[DTX image and loop bounds](../68k/player/init.S#L88)

### Register and effect columns

The linker omits unused effects. Direct play still tests each register
and reads each active effect's head. Compare four alternatives.

- **Prepack writes.** Bind ordered select/value words and enter
  `YMWRITES` at the matching length. A count and `w` words cost `2 + 2w`
  bytes per frame before indexing or compression. Compare a separate list
  with compressed rows on sparse tunes and dense Turrican 2. Retain
  columns for old readers.
- **Mark active effects.** A mask beside the operands can select linked
  entries. Separate count changes from target, source, control, mapping
  and cut updates. Pending starts and restores still need live state and
  timer access rights.
- **Mark register writes.** Add a DTX mask column beside the existing
  values. Compare its size, refill and dispatch costs with the tests
  saved and with a stream combining operations and values.
- **Fix a target.** Encode the select and keep mask at link or init when
  every start and change uses one register. Resolve before the tick.
  Retain the general path for changes on running timers.

Compare ordered writes with ticks interleaved. Preserve explicit zeros
(including fine and envelope bytes set through other columns), mixer port
bits and envelope retriggers. A tick can make repeated writes
significant.

[Register columns](../68k/player/columns.S#L62) ·
[Effect head](../68k/player/effect.S#L121) ·
[Frame steps](../68k/player/play.S#L92)

## DTX refills

The frame already writes PSG/MFP values before advancing DTX. A
refill can still exhaust the caller's remaining frame budget.
Increasing the period can lower the average and raise the maximum.
Use the existing DTX3, DTX4 and DTX5 packers and ring and unit options
as the comparison. [Performance](performance.md#the-play-call) ·
[Period multiples](performance.md#a-period-multiple) ·
[DTX comparison](dtx5.md)

See the [refill example](#peak-refill).

- **Schedule refills.** Set separate limits for file, workspace and peak
  cost. Across intro, wrap and repeat, pair each refill with that row's
  effect work. Moving an expensive refill to a cheaper row requires a DTX
  change and proof that every row is ready before use.
- **Decode ahead.** In the main loop, fill a ring of derived rows or a
  second decoded period. Mark complete rows or periods ready. Leave live
  vectors, timers and places to direct play, especially for sync and copy
  from frame. A later DTX ABI could allow partial refills with a cycle
  limit.
- **Limit parsing bursts.** At pack time count short operations and
  wraps. Try longer matches or literals at a small byte cost. Include
  fixed costs outside the decoder.

First compare schedules on identical streams and existing images with
`-cycles -refill`. Record effect and refill costs separately for the
worst row before changing the ABI or ring ownership.

</details>

<details>
<summary>Timer ticks, transformations, starts and recuts</summary>

## Timer ticks

### A cheaper place and end test

A marked tick reads its end marker from the source value as it writes
it. A counted tick compares its current place with an end place.
A wide tick repeats the place update for each column. These costs
multiply by the effect rate, independent of buffered playback.
[Tick handlers](../68k/player/ticks.S#L192) ·
[Wide ticks](../68k/player/ticks.S#L377)

- **Mark a frequent cut.** If bit 7 is free, copy the span. Mark the last
  row, clear premature markers and loop to the first. Translate addresses
  to logical rows on reset, remap and recut. Keep live and armed copies
  immutable. Use counts for whole bytes and rare cuts. Removing the
  compare saves at most 20 cycles per ordinary tick before copying, RAM
  and setup.
- **Share a place.** Store two or three columns by row as select/value
  longwords. Load one pointer, repeat `MOVE.L (An)+,(Am)` and save the
  new place once. Include both address registers' saves and restores, end
  test, EOI and level changes. Pairs in code may still need several
  PC-relative patches.
- **Reserve a register.** A standalone host controlling every path could
  keep its busiest timer's place in an address register. Define
  ownership, startup, reset, exception and shutdown in a separate ABI.
  Test without TOS calls, SNDH callbacks or arbitrary host code.
- **Compile short patterns.** Extend immediate square and one-row writes
  to a bounded sequence of entries encoding place. Count dispatch or
  vector changes per tick. Preserve selection, place on starts without
  reset and the timing of deferred starts.

### Transformations and lookup pages

The lookup handler writes the key into the next instruction's
displacement and runs the page read. The page byte can change
independently of the source place. Prefill already removes many
runtime copies, and fallback pages already have bank and use tracking.
[Lookup tick](../68k/player/lookup_ticks.S#L16) ·
[Page selection and fill](../68k/player/lookup_pages.S#L51) ·
[Prefill](../68k/player/lookup_prefill.S#L21)

- **Precompute a mapped column.** Run the identity handler on a copy.
  Cache by source, mapping, valid input rows and fill rules, including
  markers and mixer bits. Transfer the live logical place on remap.
  Retain lookup for frequent changes or copies beyond PC-relative reach.
  An ordinary mapped tick costs 24 extra cycles before setup and remap
  costs.
- **Prefill costly pages.** Rank misses by effect, transformation and
  fill kind. Reduce total or peak fill cost. Ticks still use lookups.
  Share identical immutable pages within an effect, then across effects
  if low displacement bytes and signed reach permit. Reserve separate
  writable pending and fallback banks.
- **Shorten fallback fills.** Plain fills use grouped `MOVEM.L`. Try
  fixed lengths for marker and mixer loops or store an expanded mirror.
  Mask interrupts only to select the completed page and operands.

### Starts, recuts and claims

The start, remap, recut and deferred installer paths update
self-modifying handlers. Several of them derive the live place under
level 7. A tick inside that read-to-publish interval could otherwise
advance the old place and lose a row. Claim and restore also preserve
host-owned MFP state. [Wide start](../68k/player/start.S#L580) ·
[Recut](../68k/player/cut.S#L673) ·
[Remap](../68k/player/lookup_remap.S#L32) ·
[Claim list](../68k/player/play.S#L224)

- **Prepare an inactive handler.** Use a bank separate from running and
  armed handlers. Prepare selects, displacements, cells, offsets and
  pages first. At level 7 read the live place, finish operands and select
  the handler. Start with place reset and a single-bank fallback. Count
  both total and masked time.
- **Reduce place transfer cost.** Keep `ymxr_rem`'s initial compare. Try
  powers of two, a proven single subtraction or bound reduction and cut
  descriptors for common transitions. Compare small offset tables with
  `DIVU`. Preserve absolute reach, cut and repeat rules.
- **Combine claim events.** Keep the due row. Combine adjacent events
  only where order and MFP behaviour permit. Exhausted checks already
  disappear. Measure claim and restore frames and time at level 7.
  Preserve the other Timer C/D nibble, enable and mask bits, host vector
  and cancellation of latched ticks.

</details>

<details>
<summary>Sync, copy from frame and buffering</summary>

## Sync and copy from frame

The short gaps of the five-write sync are part of the sound. The
long gap scales with the sync length. The code also sets a sync's
phase at a start and preserves the place of sources affected by the
sync. Start with work before the first bus access or after the last.
[sync.md](sync.md) · [Frame sync](../68k/player/sync.S#L327) ·
[Sync at a start](../68k/player/sync.S#L1546)

- **Fix constant sync lengths.** Bind the entry into the delay and omit
  the per-tick displacement write. Copy only the needed delay into each
  bank. Check bus timing separately for frames, source ticks and copy
  ticks.
- **Use sync delays.** Replace part of a long delay with a fixed-time RAM
  update only if every path costs the same and the update remains
  invisible until the last write. The full gap runs at level 7. Compare
  ST and STE traces and listen on hardware.
- **Update copy ownership on changes.** `ymxr_cregs` rechecks effects
  during pending starts. Update ownership or mark changes at install,
  stop, expiry, claim and restore. Commit deferred changes with the
  handler. Compare with recomputation at every interrupt boundary.
  Preserve frame values and register suppression per target.
- **Compile common copy paths.** Emit only required tests and stores.
  Patch mapped immediates when the frame value or mapping changes.
  Compare added frame cost with tick savings. Preserve when ticks see
  fine, coarse and envelope writes.

[Copy ownership scan](../68k/player/play.S#L468) ·
[Copy handler selection](../68k/player/copy.S#L495) ·
[Measured copy paths](performance.md#copy-from-frame)

## Buffered play

Advance emits code and a register block in the main loop. Play runs
the code and writes the block. When G exceeds 0, each arming also
checks events near frame start.

[Buffered measurements](performance.md#a-buffered-core) ·
[Ring ABI](buffered.md)

- **Emit immediate writes** when the model shows the timer stopped at
  start. Otherwise read the timer at play. Compare bytes per slot and
  play cycles on kit starts.
- **Set G per subtune.** The tools use 506 for voice sync and 102 for
  effects. Try 102 if a sync target's handler never runs a sync. A
  smaller G reduces arming cost.
- **Check the indices** before calling advance with `d0.w` set to 0 in
  the key loop. Skip the call if the slot after the write index is
  occupied. A full ring already returns at the first test.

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
routines and operands and includes loop points. Use unrolled PSG writes
and buffered slot entries for prepared starts and timers. Retain live MFP
reads for cuts, sync and deferred events. Compare full compilation with
compiling only the loop at init and leaving the intro compressed. Fall
back to the ordinary player when space runs out.

Compare interpreted, packed and compiled playback on sparse tunes, dense
tunes and sets. Count bytes, load or init time, mean and peak play,
maximum time at level 7 and interrupt entry to first write. Interrupts
must see either the old handler or the complete new one.

A separate STE DMA renderer could replace high-rate MFP effects. Compare
sound, mixing and phase. ST playback still needs PSG and MFP.

</details>

<details>
<summary>Verification by build and timing model</summary>

## Verification

Run the matching cases from the existing rig before promoting a
prototype. The Unicorn checks compare operations and report nominal
instruction cycles. Hatari reports bus timing and interrupt behavior.
Real hardware remains the final check for changes to PSG timing,
MFP priority or self-modifying code near an instruction fetch.

| Change | Check |
| --- | --- |
| Play loop and register emission | Compare ordered PSG writes with `-cycles`, `-kit` and `-linked`. Check explicit zeros and repeated envelope shapes. |
| Tick layout and remap | Run `-hatari` and `-xpatch` with the applicable `-map`, `-abs`, `-defer` and `-cb` modes. Include marker and pass boundaries, pending starts and callbacks. |
| Cut and claims | Run `-onlycutting,claims`, `-lazy` and `-restore`. Verify the live place and host state around ownership changes. |
| Sync and copy | Run `-hatari` over the sync kit and `ym/square-sync`. Compare the five bus writes, the phase at start and ticks landing during frames. |
| Init and linker | Run `-onlysets,switches,outofreach` and `-linked`. Check placed data and ordered subtune changes through the same core. |
| PRG and SNDH | Run `-clock`, `-stub` and `-mixed-clock`. Check row counts, callback register preservation and Timer D service during play. |
| Buffer and prefetch | Run `-split`, `-advance`, `-ticked` and `-ring`. Check full, empty and interrupted rings, the slot of the end of the tune and host edits. |

Report play and advance independently, and also the total player and
timer cycles per frame. Include the maximum interval at level 7, the
size of the linked file, RAM above the host stack and startup cost.
This keeps a faster callback from disguising higher total CPU use
or a slower timer response. [Rig](../68k/test/emu/test_ymxr.py) ·
[MC68000 instruction timings](https://www.nxp.com/docs/en/reference-manual/MC68000UM.pdf)

</details>

## Appendix - prototype results

<details>
<summary>Direct play, PRG register saves and effect lookup</summary>

## Measurements

### Direct play

The rig measured the first 1,024 successful calls per tune without ticks.
Prebuilt Go tools converted and bound the tunes. The rig assembled carried
players with rmac (plain for dumps, deferred and lookup for kit tunes) and
counted instructions in Unicorn with DTX's cycle counter. P99 uses nearest
rank. Each PSG write is a select/value pair.

| Tune | Mean play | p99 play | Max play | Mean PSG writes |
| --- | ---: | ---: | ---: | ---: |
| Big - Samantha Fox Strip Poker 6 | 1,082.6 | 2,572 | 2,820 | 0.59 |
| Synergy Credits | 1,783.5 | 3,020 | 3,260 | 2.06 |
| Turrican - world 4-3 | 1,525.0 | 3,076 | 4,354 | 3.65 |
| Turrican 2 - world completed 1 | 1,505.2 | 2,662 | 4,122 | 11.17 |
| voices | 1,529.2 | 7,996 | 8,178 | 0.08 |
| cuts | 3,364.2 | 5,400 | 5,400 | 0.60 |
| sync-copies | 6,537.7 | 9,292 | 9,292 | 1.98 |

The `voices` peak exceeds the dump peaks despite few PSG writes.
Inspect effects first. Reducing the cost per register write can help
tunes such as Big. See [playback costs](performance.md) for full
passes and scheduled ticks.

### PRG register save

The PRG's `tick` uses `d0/a0-a1`. Its SNDH call preserves the other
registers. Saving those three registers in place of the full
`d0-d7/a0-a6` set changes two `MOVEM.L` register masks.
Both PRG stubs assembled at the same size. Hatari's profiler measured the
ordinary Timer C stub on the clock fixture at each rate below. The
counts include the wrapper's instructions and exclude the SNDH play
call. The timer tick and row counts matched within each pair of runs.

| Rate | Timer ticks per run | Rows per run | Baseline cycles per row | Prototype cycles per row |
| --- | ---: | ---: | ---: | ---: |
| 50 Hz | 2,161 | 720 | 416 | 224 |
| 60 Hz | 3,458 | 864 | 416 | 224 |

The mixed-rate stub was assembled with the same change. The timed runs
used the ordinary stub. A release change should run the mixed-rate,
VBL and Timer C trace checks as well. [PRG wrapper](../68k/YMXR_prg.S#L713)

### Effect record lookup

A second prototype replaced the effect-index multiply and address
formation in `ymxr_widestart` and both builds of `ymxr_widereset` with
a table of workspace offsets. The table belongs beside the routines in
the same linker piece. It added 16 bytes to each assembled core. Both
cores produced identical return values and ordered PSG and MFP writes
over the eleven dumps and ten kit tunes in the direct-play experiment.
The table reports the applicable savings in cycles per play call.

| Tune | Mean saved | Most saved in one call |
| --- | ---: | ---: |
| voices | 2.13 | 104 |
| counted | 6.35 | 78 |
| sync | 1.62 | 26 |
| sync-copies | 1.29 | 26 |
| sync-starts | 2.18 | 26 |

The eleven dumps saved zero. The measured gain makes this a small
improvement for dense starts and resets. The same technique is a
candidate for the effect offsets in `ymxr_arm`, `ymxr_pend` and
`ymxr_copywide`. Check where a caller needs the unscaled index again.
[Wide start and reset](../68k/player/start.S#L480) ·
[Deferred starts](../68k/player/deferred.S#L523) ·
[Copy start](../68k/player/copy.S#L132)

</details>

<details>
<summary>Repeating tunes and the peak refill</summary>

### Repeating tunes

The temporary build omitted both checks. Both builds returned the same
status and made the same ordered PSG and MFP writes over the measured
calls, including loop wraps. Timer ticks were disabled. This build
assumed an eligible tune. Selecting that path at link or init remains
part of the implementation.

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
