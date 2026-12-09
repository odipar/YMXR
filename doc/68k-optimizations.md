# 68000 optimization opportunities

Narrowing the PRG register save cut the cost of the routine around
play by almost half in Hatari. Fast effects need cheaper ticks,
ordinary tunes need cheaper row reads and refills, and tunes with
sync, cuts or deferred starts need shorter paths through the frame
procedure.

The review covers the player, DTX interface, SNDH core, PRG stub and
mixed-rate clock at commit `3e4970c` (0.36.0). The experiments assembled
copies of the sources in a temporary directory. The proposals retain
the tune format unless they specify a new bound layout.

## Priorities

| Priority | Change | Cost it addresses | Evidence |
| --- | --- | --- | --- |
| First | Narrow the PRG register save | Every standalone play call | Hatari prototype |
| First | Specialize the play loop for repeating tunes without claims | Every eligible direct play call | Unicorn prototype on DTX3, DTX4 and DTX5 |
| First | Prefetch expensive DTX refills with a deadline | The slowest decoder frames | Refill measurements |
| First | Try marking the end of one hot cut in a private source copy | Fast counted ticks | Existing marked and counted handlers |
| Next | Pretranslate a hot mapped source | Fast lookup ticks | Existing PC-relative key store costs 24 cycles |
| Next | Compile sparse register writes and effect commands | Frame interpretation and buffered command dispatch | Ordinary fixtures average few PSG writes on several tunes |
| Next | Prepare handler operands outside level 7 | Start, recut, remap and deferred-start latency | Code review and existing timing traces |
| Later | Generate a playback program from the tune | Frame and tick work on a standalone build | Design experiment |

## Measurements

### Direct play

These are the first 1,024 successful play calls of each selected tune.
The rig assembled the carried player with rmac and counted instructions in
Unicorn through DTX's cycle counter. The dumps used the plain core and the
kit tunes used the deferred and lookup core. Prebuilt Go tools converted
and bound the tunes. Timer ticks were disabled for this run. The p99 is
the nearest-rank percentile. PSG writes count select/value pairs.

| Tune | Mean play | p99 play | Max play | Mean PSG writes |
| --- | ---: | ---: | ---: | ---: |
| Big - Samantha Fox Strip Poker 6 | 1,082.6 | 2,572 | 2,820 | 0.59 |
| Synergy Credits | 1,783.5 | 3,020 | 3,260 | 2.06 |
| Turrican - world 4-3 | 1,525.0 | 3,076 | 4,354 | 3.65 |
| Turrican 2 - world completed 1 | 1,505.2 | 2,662 | 4,122 | 11.17 |
| voices | 1,529.2 | 7,996 | 8,178 | 0.08 |
| cuts | 3,364.2 | 5,400 | 5,400 | 0.60 |
| sync-copies | 6,537.7 | 9,292 | 9,292 | 1.98 |

The `voices` tail warrants separate profiling. It is larger than the
tail on the selected dumps, even though its frame procedure rarely
writes the PSG. A smaller register emitter would chiefly help a tune
such as Big. The `voices` tail needs attention in the effect paths. The
full-tune DTX measurements and the runs with scheduled ticks are in
[performance.md](performance.md).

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
VBL and Timer C trace checks as well. [PRG wrapper](../68k/YMXR_prg.S#L668)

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
[Wide start and reset](../68k/player/start.S#L240) ·
[Deferred starts](../68k/player/deferred.S#L30) ·
[Copy start](../68k/player/copy.S#L130)

## Frame procedure

### A play loop for repeating tunes

`YMXR_play` checks `WS_ROWS` at entry, decrements it after the writes
and reloads it at the wrap. The claim list also reads that counter.
For a repeating tune without claim entries, DTX already produces the
repeat row after the last row. Give that case an entry past the
end-of-tune check and branch straight to the DTX advance. A link can
omit both checks for a set whose subtunes all qualify. A carried core
can patch the path at init and restore it on every subtune change.
Start with the unbuffered core. The buffered variant must also handle
`WS_LEFT` and `C_ENDED`.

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

A patched branch reduces the saving by the cost of dispatch. Keep the
common tail after the PSG/MFP writes to keep the refill outside their
timing from play entry. Circus loops in the DTX ring and Turrican
replays its loop. Test subtune changes in both directions between
the fast path and either a claim-bearing tune or a tune that plays
once. Read the DTX table chosen by the bound tune, including the
second and later tables in a shared image.
[Play entry and tail](../68k/player/play.S#L4) ·
[DTX image and loop bounds](../68k/player/init.S#L93)

### Register and effect columns

A direct frame tests each register column, including absent fine or
envelope bytes whose zero can be made explicit by a bit in another
column. It also reads the head of each active effect to separate idle,
count-only and full updates. The linker already omits unused effects
and can specialize several columns. The next step is to remove work
that varies by row.

- **Prepack the frame's PSG writes.** For ordinary frames, bind an
  ordered list of select/value words and enter the matching length of
  an unrolled writer. Its body can use the existing `YMWRITES`
  sequence. Preserve explicit zero writes, envelope retriggers,
  mixer port bits and register order. Preserve the compressed columns
  for old readers and compare a row-major compressed stream against a
  separate list. At a mean of `w` writes, a flat stream with a word
  count costs `2 + 2w` bytes per frame before indexing or compression.
  Sparse fixtures are a better first target than the dense
  Turrican 2 excerpt.
- **Encode the effect that changes.** Place a mask of the effects with
  work in the row beside their operands. Distinguish a count-only row
  from a row that sets a target, source, control, mapping or cut. A
  common mask can select a linked sequence of effect entries. Pending
  starts and restores also require live state, including which timers
  the player may access.
- **Try a register-write mask without changing the container.** Store
  the mask in a derived DTX column and reuse the original value
  columns. Let the packer report the extra live column's footprint and
  refill cost. Compare that with a compact opcode stream that replaces
  the tests and values together. The mask is useful only if dispatch
  plus the extra refill costs less than the tests it avoids.
- **Specialize a tune with a fixed target.** Resolve one effect's
  register select at init or link time where every start and target
  change can be proved to use that register. The selected PSG write
  and keep mask can then be encoded in the routine. Keep the general
  path for a target change on an already running timer. Resolve the
  select before the tick to avoid a test in the handler.

Test each representation against the ordered write trace with timer
ticks interleaved. Consecutive writes of the same PSG value can still
matter when a timer writes that register between them. The envelope
shape always requires its specified retrigger.
[Register columns](../68k/player/columns.S#L50) ·
[Effect head](../68k/player/effect.S#L76) ·
[Frame steps](../68k/player/play.S#L67)

## DTX refills

The frame already writes PSG/MFP values before advancing DTX. A
refill can still exhaust the caller's remaining frame budget.
Increasing the period can lower the average and raise the maximum.
Use the existing DTX3, DTX4 and DTX5 packers and ring and unit options
as the comparison. [Performance](performance.md#the-play-call) ·
[Period multiples](performance.md#a-period-multiple) ·
[DTX comparison](dtx5.md)

| Published Turrican - world 4-3 peak call | Cycles |
| --- | ---: |
| DTX advance | 3,716 |
| Total call | 4,402 |

- **Score the packing for deadlines.** Give the binder separate
  ceilings for file bytes, workspace and the slowest refill. For each
  eligible DTX image, score the actual sequence of column turns and
  operations across the intro, wrap and steady repeat. Include the
  frame's effect work at the row where each refill runs. A different
  scheduling order or phase can put an expensive refill on a cheap
  frame. It needs a DTX change and proof that the relevant column has
  enough valid decoded rows at every read. A larger period alone can
  group more expensive operations into one call.
- **Move only decoder work ahead of play.** Give DTX a producer and a
  published frontier of complete rows or periods. A host fills ahead
  in mainline time. The frame procedure still executes directly and
  reads the current vectors, timer state and source places. This can
  help a tune with sync or copy from frame, where live state is read
  during play. Start with a ring over the derived rows or a second
  decoded period. A later DTX ABI can split refills into
  resumable units with a cycle budget per call.
- **Price the tails at pack time.** Use the observed number of short
  operations and ring wraps to penalize bursts of token parsing. Try
  a parser that spends a few more bytes to emit a longer run or a
  literal on costly columns. Profile both the DTX work outside the
  decoder and the work inside it. The fixed refill cost can dominate
  if the packer only reduces token count.

The starting experiment is a trace-driven schedule search with existing
images. Compare identical row streams under `-cycles -refill` and
retain the worst row's effect cost and refill cost separately. Only
then change ring ownership or the DTX ABI.

## Timer ticks

### A cheaper place and end test

A marked tick reads its end marker from the source value as it writes
it. A counted tick compares its current place with an end place.
A wide tick repeats the place update for each column. These costs
multiply by the effect rate, independent of buffered playback.
[Tick handlers](../68k/player/ticks.S#L190) ·
[Wide ticks](../68k/player/ticks.S#L375)

- **Private marked copies for hot cuts.** For a marked source with
  spare bit 7, prebuild the used span with its end marker at the cut's
  last row and a loop cell for the cut's first row. Leave the original
  marker where the span requires it and clear it in a copy wherever
  it would end the pass early. Convert between private-copy addresses
  and logical source rows on reset, remap and recut. One hot fixed
  cut can use this first. Leave whole-byte targets and uncommon cuts
  on the counted path. Keep a live or armed copy immutable.
- **Store one wide place.** Transpose a hot two- or three-column
  source to row order. Prepack its select and value into longwords
  suitable for a single PSG write instruction. A candidate handler
  loads one row pointer, writes repeated `MOVE.L (An)+,(Am)` pairs,
  and publishes one advanced place. Charge the save/restore of the
  two address registers, the marker or end test, EOI and any level
  change. Compare total tick cycles, including those outside the writes.
  A non-register variant could prepack pairs into code beside each
  handler, but patching multiple PC-relative operands would retain
  much of the cost.
- **Keep a cursor in a register under a standalone ABI.** Reserve an
  address register for the busiest timer in a host that controls
  every mainline and interrupt path. This removes the per-tick cursor
  load and store from the row-order idea. Test it first without TOS
  calls, SNDH callbacks or arbitrary host code. Explicit ownership,
  startup, reset, exception and shutdown rules make this a separate
  ABI experiment.
- **Try a short source as a sequence of instructions.** Generalize
  the existing square and one-row handlers to a small repeating
  pattern of fixed immediate writes. Put a bounded set of entry
  points beside each other and use it to encode place. Count the
  dispatch or vector update on every tick. A two-phase handler that
  simply writes the next vector address can spend its saving on the
  vector write. Preserve selection, the current row on a non-reset
  start, and the precise boundary of a deferred start.

The published difference between a marked and counted ordinary tick
is 20 cycles. That is the gross ceiling for removing its compare
alone. A new source representation must earn back copy time, extra
RAM and any new setup work.
[Counted tick and cut baseline](performance.md#a-cut)

### Transformations and lookup pages

The lookup handler writes the key into the next instruction's
displacement and runs the page read. The page byte can change
independently of the source place. Prefill already removes many
runtime copies, and fallback pages already have bank and use tracking.
[Lookup tick](../68k/player/lookup_ticks.S#L16) ·
[Page selection and fill](../68k/player/lookup_pages.S#L42) ·
[Prefill](../68k/player/lookup_prefill.S#L21)

- **Pretranslate one hot source column.** Materialize transformed source
  bytes for a selected source and mapping pair. Aim the identity
  handler at the copy. A remap derives the logical place from the
  live handler and applies it to the new copy. The cache key must include
  all fill rules that change the bytes, including marker preservation
  or mixer port bits. Record which rows are legal inputs to the
  transformation. Use the existing lookup for frequently changing
  pairs and copies beyond the PC-relative window. The
  published ordinary mapped tick has 24 additional cycles available
  per tick before setup, memory and remap costs.
- **Prioritize costly misses at bind time.** Measure fallback fills
  by effect, transformation and fill kind. Give a prefill slot to
  the page that removes the most expensive misses or the largest
  peak. The tick remains a lookup even after prefill. The objective
  here is fewer costly frames. For valid immutable pages with
  identical bytes, try sharing them within an effect and then
  aligning read slots to share across effects. The low displacement
  byte and signed reach must allow the same physical page. Pending
  banks and current fallback pages still need separate writable
  room.
- **Unroll the fallback fill where it matters.** The plain fill
  already uses `MOVEM.L` in groups. The marker mirror and mixer
  paths use a per-long loop. Try fixed-size tails for common
  transformations or bind a pre-expanded mirror where the price of
  the largest miss warrants the bytes. Keep the interrupt window
  limited to selecting the finished page and any handler operands.

### Starts, recuts and claims

The start, remap, recut and deferred installer paths update
self-modifying handlers. Several of them derive the live place under
level 7. A tick inside that read-to-publish interval could otherwise
advance the old place and lose a row. Claim and restore also preserve
host-owned MFP state. [Wide start](../68k/player/start.S#L350) ·
[Recut](../68k/player/cut.S#L668) ·
[Remap](../68k/player/lookup_remap.S#L26) ·
[Claim list](../68k/player/play.S#L167)

- **Prepare an inactive handler, then publish.** Precompute target
  selects, static displacements, cells, format offsets and filled
  pages before raising the interrupt level. Read the live place,
  finish the place-dependent operands and select the finished handler
  inside the window. An inactive bank must be distinct from both the
  running handler and an armed deferred start. Begin with a
  place-reset case and a separate single-bank fallback. Count both
  total frame cycles and time at level 7.
- **Reduce modulo work on place transfer.** Keep the compare-first
  path in `ymxr_rem`. Add specializations for a power-of-two span
  and for a provable single subtraction. A binder can also attach
  the reduction and cut descriptor to a frequent source transition.
  A direct table of offsets for tiny spans is an option if a
  place-dependent lookup costs less than `DIVU`. Preserve the full
  absolute-address range and the specified cut and repeat semantics.
- **Compile sparse claim events.** Keep a due-row key and generate a
  combined action only for adjacent events whose order and MFP
  semantics permit it. The existing code already patches out an
  exhausted claim check. Concentrate on frames that perform a claim
  or restore and on the level-7 interval. Preserve the other nibble
  of Timer C/D control, enable and mask bits, the saved host vector
  and the cancellation of latched ticks.

## Sync and copy from frame

The short gaps of the five-write sync are part of the sound. The
long gap scales with the sync length. The code also sets a sync's
phase at a start and preserves the place of sources affected by the
sync. Start with work before the first bus access or after the last.
[sync.md](sync.md) · [Frame sync](../68k/player/sync.S#L241) ·
[Sync at a start](../68k/player/sync.S#L967)

- **Specialize fixed sync lengths.** If the binder can prove the
  length never changes for a handler, fix its entry into the pads
  and remove its per-tick write of the branch displacement. A
  bank copied from a template can keep only the delay it uses.
  Preserve the distinct timings for frame writes, source ticks and
  ticks of copy from frame. Use a bus trace for each before claiming
  a saving.
- **Use sync padding for fixed-cycle work.** For long syncs, replace
  an equal-cycle part of the pad sequence with an invariant RAM
  operation, such as a future place update or part of the next
  operand patch. Move work only if every path has identical timing
  and that update is unobservable before the final write. It saves
  work outside the gap. The full gap still runs at level 7.
  ST and STE traces and a real-machine listening
  check are appropriate here.
- **Publish copy ownership when it changes.** `ymxr_cregs` caches
  the ownership mask but rechecks effects while any deferred start
  is pending. Try updating a compact ownership or dirty mask at
  the operations that install, stop, expire, claim and restore an
  effect. A deferred tick that installs a handler must publish its
  update in the same transaction. The first experiment can retain
  the current recomputation and compare the cached mask against
  it on every interrupt boundary. Preserve the frame value and
  the scope of suppression for each target's registers.
- **Compile the stable copy path.** For a dominant ownership mask,
  emit only the tests and stores a frame needs, using the existing
  fast copy handlers. A mapped copy can resolve the new value and
  patch the existing immediate handler when the frame value or
  mapping changes. Check whether the extra frame work pays for
  fewer mapped ticks. Match the precise visibility of fine,
  coarse and envelope writes to ticks that interrupt a frame.

[Copy ownership scan](../68k/player/play.S#L389) ·
[Copy handler selection](../68k/player/copy.S#L469) ·
[Measured copy paths](performance.md#copy-from-frame)

## Buffered play

The current ring already patches its fast entry, keeps the advance's
write pointer and limit, and publishes the register-block address.
The best next experiment depends on how often it can prepare frames.
The published Synergy Credits run averages 593 cycles in play and
2,379 in advance, against 1,959 without the ring. The same comparison
for `sync-copies` leaves every frame to play, with a higher maximum
than the unbuffered core.
[Buffered measurements](performance.md#a-buffered-core) ·
[Ring ABI](buffered.md)

- **Make direct fallback direct.** `PUT*`, `LOCK` and related
  macros test the direct flag at each eligible site, and the
  fallback builds and emits a register block. Try linking separate
  producer and direct frame procedures for a mixed tune, or
  selecting the unbuffered core at bind time for a tune that
  always falls back. Preserve the visible register block and
  post-init advance entry for a host that requested them. A
  separate direct variant is easiest to judge on the public
  play entry before duplicating a large core.
- **Group commands with a common operation.** Try a typed command
  for a complete timer update or a run of stores. Resolve the
  static fields in advance. Keep the live read and all writes
  that depend on it in one play-time transaction. Reduce
  interpreter dispatch inside level 7 first. The ring still
  publishes complete frames, and its maximum frame size, wrap and
  alignment rules still apply. Keep the register block editable
  by a host between advance and play.
- **Feed the ring when it has room.** The PRG's key loop polls
  `fill`. Cache a low-water or room indication and retry when
  the consumer moves, while allowing an empty ring to make
  progress without waiting for an interrupt that never arrives.
  Keep the producer's publication of the write index atomic
  relative to the play call. Verify the protocol for a play
  interrupt while the producer has computed only part of a frame.

[Producer and room check](../68k/player/buffer.S#L301) ·
[Direct fallback and dispatch](../68k/player/buffer.S#L594) ·
[Inline command macros](../68k/player/puts.S#L73) ·
[PRG fill](../68k/YMXR_prg.S#L635)

## SNDH and program clocks

- **Cache the workspace address in the SNDH core.** Init already
  rounds the address relative to the core. Publish the absolute
  address after successful initialization and load it directly in
  play and advance. Keep the descriptor's offset for tools and
  callers that read it. Each successful init recomputes the
  address so a relocated SNDH file and every subtune get the
  correct pointer. Narrow the saved register set inside
  `sndh_play` and `sndh_advance` using the player's clobber list
  and the live registers in each wrapper. Recheck the public SNDH
  preservation contract on every normal, idle and end path.
- **Remove one wrapper in the standalone PRG.** A private
  register-clobbering play entry can share the PRG's interrupt
  save. Preserve the public SNDH entry and its conventions.
  A PRG that already clears Timer C's in-service bit can use an
  entry without the wrapper's duplicate EOI write after verifying
  Timer D still runs during a frame and a nested Timer C interrupt
  still adds its phase on time. Keep spurious interrupt and timer
  restoration behavior. An interrupt that lands during the
  call is part of the test.
- **Select an exact-divider Timer C handler at start.** Where the
  MFP rate is an exact multiple of the tune rate, a countdown
  can replace the add, compare and remainder on idle ticks.
  Select a separate entry if each tick plays a row. Keep the
  current phase accumulator for fractional rates and for catch-up
  across nested ticks. Preserve absolute cadence, including the
  first armed tick, and exercise a slow frame that crosses another
  Timer C tick before removing the busy test.
- **Specialize the mixed-rate wrapper when possible.** It reads the
  common callback rate and the active rate each callback, and
  publishes a byte that the PRG tests before counting a row. When
  the rates match, call play on every callback with fewer saves.
  For an exact divisor, compare a countdown with the accumulator.
  Keep the phase path for mixed fractions and reset the phase on
  every subtune selection. Confirm the descriptor offsets and
  the `played` flag stay valid for exported SNDH users.

[SNDH play and advance](../68k/YMXR_sndh.S#L176) ·
[Timer C](../68k/YMXR_prg.S#L738) ·
[Mixed clock](../68k/YMXR_clock.S#L31)

## Initialization, layout and linking

- **Allocate source records for the selected set.** Init resolves
  source starts and loop cells into `WS_SOURCES` and wider data
  into `WS_WIDE`. The two regions reserve 2,032 bytes together.
  A linked SNDH can size the regions from the maximum source count
  of its subtunes, or store the wide records separately for sources
  that use them. Compare direct indexed access with one extra
  indirection. Keep an old-workspace path for hosts of carried
  players, and account for the DTX state block, page area and
  standalone stack when reporting RAM.
- **Make common init patch lists short and reversible.** The player
  restores sites before applying the new tune's columns, effect
  branches, handler ends and sync settings. A linked set can
  store the few differences from a canonical template for each
  subtune, or share identical patch lists. A generated patch can
  include the exact previous byte restoration at sites that a
  previous subtune used. Publish vectors and enable timers only
  after the code and data are valid. Test ordered pairs of init
  calls across map, sync, defer and callbacks.
- **Place hot handlers near their data.** The current link
  already drops blocks and pieces by walking the song. Extend it
  to evaluate which source and page references are hot and where
  their operands land. Place hot sources and pages near the
  affected handlers and use an absolute handler for a cold source
  beyond signed reach. A mixed PC-relative/absolute core would
  require new descriptors or per-handler relocation metadata.
  Recheck every short branch, the alignment residue of lookup
  reads and the bounds of ring commands. Compare with the
  existing whole-core `-abs` choice.
- **Apply the same cost model to the linker and the binder.** Select
  code layout, page order, workspace size and DTX image together
  for a specified budget. Keep the default size-focused link for
  a storage-constrained set. A latency-focused profile can move
  code or data to reduce the slowest frame or the most expensive
  tick, with the size cost visible.

[Workspace layout](../68k/player/equates.S#L94) ·
[Source resolution](../68k/player/init.S#L112) ·
[Lookup reach checks](../68k/player/lookup_checks.S) ·
[Linker](LINKER.md)

## A compiled player

An offline compiler could translate the tune into small machine-code
routines, one per distinct event sequence and a compact frame stream
that selects routines and operands. Bare register updates could
become unrolled PSG writers. Precomputed starts and timer settings
could use the same entries as the buffered command experiments. Keep
the current live-state logic as a callable routine for a cut, sync or
deferred event whose outcome depends on the MFP. Deduplicate identical
sequences and keep loop points in the frame stream. Avoid storing a
full executable copy of every frame until measurements show a reason
to spend that much RAM or disk space.

One variant compiles the hot loop at init into executable RAM and
keeps the intro compressed. Another offline variant compiles both,
but selects the ordinary player when the size budget fails. Compare
the interpreter, packed event stream and compiled version on a
sparse tune, a dense tune and a set of several subtunes. Count
generated bytes, load or init time, mean and maximum play time,
worst time at level 7 and interrupt entry-to-write latency. Check
that an interrupt reads either the old handler or the fully prepared
new one.

A more experimental standalone build could render selected high-rate
effects to an STE DMA stream, freeing their MFP interrupts. That
changes the sound path, mixing, phase and machine requirements. It
belongs in a separately labeled renderer with audio comparison.
Ordinary ST playback still needs the PSG/MFP implementation above.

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
| Buffer and prefetch | Run `-split`, `-advance` and `-ring`. Check full, empty, wrapping and interrupted rings, frames left to play and host edits. |

Report play and advance independently, and also the total player and
timer cycles per frame. Include the maximum interval at level 7, the
size of the linked file, RAM above the host stack and startup cost.
This keeps a faster callback from disguising higher total CPU use
or a slower timer response. [Rig](../68k/test/emu/test_ymxr.py) ·
[MC68000 instruction timings](https://www.nxp.com/docs/en/reference-manual/MC68000UM.pdf)
