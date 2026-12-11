# A faster YMXR rig

rig-speed.patch edits 68k/test/emu/test_ymxr.py of 867626a
(buffered-473-wip). A run prints the same lines as before, timing lines
aside, and -split prints the same figures. The figures below are pending
until the suites end.

## What changed

### Two kinds of machine

Unicorn 2.1.4 on this Mac costs about a microsecond for each call of a
hook, a hook written in C included. A hook on every instruction costs
that on every instruction, and so does `count`, which Unicorn implements
as a hook on every instruction.

- A machine made with `stops=True` is the machine of before: `_code` on
  every instruction, and each run counted. inside() makes one, since its
  calls stop at an address (`call(at=)`, `window_end`, `resume`).
- Any other machine hooks:
  - each key's instruction (`_key`), for the stale code after a key's
    write (`ctl_remove_cache` and a restart, as before);
  - the exception Unicorn raises at an rte (`_raised`, UC_HOOK_INTR): an
    rte while a tick runs ends the tick, as `_code` ends one, and any
    other exception stops the run with UC_ERR_EXCEPTION, as before;
  - the blocks of a tick's memory (`_block`), for the bound of a tick:
    see below.
- `hook_every()` adds `_code` to a machine from then on. CyclesOn.attach
  calls it, so DTX's cycle counter reads the instructions of before.
- `ending` (0x46DF) and `stopped` are read by `_code` only, so a machine
  without stops leaves them as they are; `call` and `window_end` assert
  a machine with stops where they are used.

Methods measured and not used:

| Method | Tick |
|---|---|
| 867626a, `_code` on every instruction | 48.6 us |
| exits at the 340 rte words (`ctl_exits`) | 35.7 us |
| `until` at the handler's last rte | 26 us |
| about 480 code hooks bounded to each rte | slower emu_start |
| the rte as an exception (this patch) | 18 to 20 us |

A write inside a hook cannot stop a run: `emu_stop` in a memory-write
hook rolls PC back.

### The bound of a tick

867626a runs a tick with `count=1000`, and a tick past 1,000 instructions
fails with "the tick did not reach its rte". A machine without stops
hooks the blocks of the memory before the code and from `ymxr_handlers`
on (`_block`, UC_HOOK_BLOCK): each block a tick enters there counts its
instructions against the 1,000 of the tick, and a block past them stops
the tick before its first instruction, and the tick fails with the same
message.

- The instructions of a block are the count of Unicorn's translation
  block at its address (`ctl_request_cache`), kept by address and size.
  Where that block is of another size, the count is one for each 2
  bytes. Over 337,656 tick blocks of five kit tunes at 150 frames, each
  of the 410 blocks matched its translation block.
- A key's restart clears the counts, as the code after it can change,
  and starts a count of 1,000 again, as 867626a's emu_start does.
- A tick whose handler is a loop of dbra, 400 to 5,003 instructions,
  and a branch to itself: both rigs pass the tick at 1,000 instructions,
  the rte included, and fail it at 1,001 (exp/runaway.py).
- Two cases differ from 867626a, both of a failing core. A tick that
  runs past 1,000 instructions in the player's frame code, between the
  code's start and `ymxr_handlers`, is not counted there: it passes
  where it reaches its rte, and the watchdog stops it where it does not.
  A tick whose 1,000th instruction is in a block that raises an
  exception before the block's end fails with "the tick did not reach
  its rte" in place of the exception. Play calls run in the frame code,
  so a hook there costs a call of the hook on each of about 100 blocks
  of a play call.
- The longest tick of the kit at 150 frames is 20 instructions.
- Cost: fix -map -ticked, twice with and twice without the bound: 31.9
  and 31.0 s of processor time without it, 29.0 and 31.0 s with it, the
  same output. The difference is within the noise of a loaded machine.

### The watchdog

A machine without stops runs a call uncounted (867626a: 50,000,000
instructions), under a thread that stops a run past RUNAWAY seconds.
Pending: the longest call measured and RUNAWAY. So far: 1.457 s, a
call at 0x100c in kit -map -ticked (RUNAWAY 60 s).

### Registers and memory

- Batch reads or writes the registers of a call or a tick in one call of
  the library (`uc_reg_read_batch`, `uc_reg_write_batch`).
- `byte`, `word` and `long` read through one buffer of 16 bytes
  (`uc_mem_read`), and the machine's `mem_read` uses it for 16 bytes or
  fewer: DTX's cycle counter reads 10 bytes an instruction.
- TickModel reads an effect record in one read (`record`).
- with_movep keeps the count of an instruction that reads no data
  register and no source, under its words, status register, address and
  next address.

### The cache (YMXR_CACHE)

With YMXR_CACHE set, a folder keeps the output of each tool (ym-to-ymxr,
ymxs-to-ymxr, ymxr-bind, ymxr-trace, dtx-write) and each assembly
(rmac), under a hash of:

- the tool's arguments, its standard input and the files it reads;
- for a tool under bin/: bin, src/main/java, go/help, pom.xml and every
  .S file under 68k;
- for dtx-write: DTX's bin, src/main/java and .S files;
- for rmac: its executable, and every .S file of the sources folder, the
  source and the defines.

A tool that exits with a code other than 0 runs each time. Unset, a run
runs every tool. The cache of these runs: pending.

### -jN

`-jN` with -ticked, -advance and -split runs the tunes N at a time, each
in a forked process (`in_parts`, `forked`). The output of each tune is
printed in the order of a run of one process, and an exception of a
tune is raised where a run of one process raises it.

- -ticked: a tune leaves its cores to the tunes after it (a tune that
  defers a start switches to `deferring_builds`). `buffered_starts`
  finds the cores of each tune first; where it raises an exception the
  run is a run of one process.
- A model comes back as its counts (`Counts`), which
  `TickModel.summary` adds up; UcError comes back with its code.

### Candidate 3, the plain machine's results

Not done. Under -advance, `halted()` writes the buffered model into the
plain machine, so the plain run depends on the buffered core.

## Merge with -near

fire() and interrupt() keep their lines; the register reads and writes
are each one Batch call. `_start` replaces `emu_start` in `_go`.

## Spot checks, orig and new back to back

The queue runs were stopped (SIGSTOP) during these, so each ran beside
the other agents' rigs only. Processor time is user plus system time of
the rig and the tools it starts; the original starts a JVM for each
tool, which runs on several threads, so its processor time exceeds its
wall time.

| Run | orig wall | orig processor | new wall | new processor | Processor ratio | Same |
|---|---|---|---|---|---|---|
| cuts -map -ticked | 96.4 s | 113.1 s | 41.6 s | 41.3 s | 2.74 | yes |
| sync, sync-heads -map -ticked -frames150 | 45.1 s | 58.5 s | 16.7 s | 16.6 s | 3.52 | yes |

The first run of the rebuilt rig on the sync tunes, 29.7 s of wall time,
ran each tool once to fill the empty cache.

## Suites

Runs in progress (started 20:10): before.jobs (orig) and after.jobs (new),
one run each at a time, under load from the other agents' rigs (load
average 9 to 15). logs/orig and logs/new have each run's log, its wall
and processor times (NAME.time) and, for new, the longest run under the
watchdog (NAME.longest). Then: same.sh on each pair, afterj.jobs at -j3,
and failing.sh.

| Suite | orig | new | new -j3 | Same |
|---|---|---|---|---|
| kit -map -ticked | running | 2,210 s wall, 1,748 s processor | | |

## Files

All under /Users/rapido/git/YMXR-473-work/rs:

- rig-speed.patch, rig-speed.md;
- apply.py with parts1.json: the patch from 867626a's test_ymxr.py;
  mkpatch.sh writes rig-speed.patch and applies it to 867626a's file;
- exp: the measurements (runaway.py, tbcheck.py, sizes.py, bench.py);
- tree-broken and tree-stray: the copies of the failing runs
  (failing.sh);
- rig.sh, job.sh, queue.sh, same.sh, cached.sh, and before.jobs,
  after.jobs, afterj.jobs;
- tree: 867626a with target/; logs: the runs;
- cache: the cache of tool outputs and assemblies.
