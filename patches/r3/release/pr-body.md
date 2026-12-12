The buffered player of #473 on main, and release 0.38.0: the 68000
core and the rig of #473 in place of the ring of frame commands, the
tools and the program stub for it, the documents, and the entry in
doc/RELEASES.md with the version in pom.xml.

## What changes

- **The buffered core.** The advance runs every frame, the frame
  procedure, DTX's advance and a model of the ticks, ahead of play,
  and writes it into a slot of the ring: the register block and the
  68000 code of the frame's other writes. Play runs the slot. A write
  that depends on the timers at play is code that reads them as play
  runs it, where 0.37.0 left such a frame to play. The ring's header
  is 24 bytes, with L at 16 and G at 22 (BINARIES.md 2.12,
  buffered.md).
- **A recut while a start is pending** appends an entry, and the next
  advance replays it: the frame of two such recuts falls from about
  13,800 cycles over the call without the ring to about 5,100, within
  the bound of `-split` at most, 5,287 (#473, decision 20, step 3).
  ymxr_mend's path under a cut is a separate routine, `ymxr_mcut`,
  nearer cut.S, so its calls reach their targets in the assemblies that
  cut the table.
- **Two faults** that `-ring` found on programs the tools build, fixed
  in #473's core: init loads `a0` with the model's workspace before
  the model's init, which read a stale `a0` in a core linked without
  the claims block; and a slot writes the register block to
  the chip before the row's claims (SPEC.md 4.2, steps 4 and 5).
- **The program stub**, version 4 and 5 for mixed rates, writes L and
  the subtune's G into the header before each init; `ymxr-prg` and
  `ymxs-to-prg` write G of each subtune, 0, 102 or 506 MFP cycles. On
  a buffered core Timer C counts each frame as the whole number of MFP
  cycles nearest the rate, 28,000 at 88 Hz (BINARIES.md 4.10, #473
  decision 16), and a plain build keeps 0.37.0's accumulator. A
  program on a buffered core has a ring 4 frames ahead with `-fill`
  and without it. `-buffered` with `-carried`, an error in 0.37.0,
  writes the whole buffered core.
- **The rig** of #473, with 0.37.0's `-ring` and its nine tunes, and
  `-split` read against performance.md under the tolerance of decision
  21: a tune within 100 cycles past the bound counts as within it.
- **The documents**: BINARIES.md, buffered.md and its figures,
  performance.md, A cut with the rig's two recut tunes among them,
  tools.md, LINKER.md, the glossary, README.md and
  68k-optimizations.md.

## For builds without the ring

The sixty-four cores without the ring and their tables are 0.37.0's,
byte for byte, and so is every SNDH file of them: 0.37.0's `ymxr-sndh`
and this one write the same bytes and the same report for the kit's 28
tunes with no switch, `-perf`, `-abs` and `-lean`, and the same error
for `wrong-version`. A program is 96 bytes larger, 72 for mixed rates,
the stub's code that writes the ring's header: of the kit's tunes under
`-vbl`, `-tc` and neither, 72 programs differ in the stub's and the
program's size alone, and the 15 that `ymxr-prg` reports as an error
get the same error. Under Hatari `-stub` plays eleven tunes as the
specification reads, and `-clock` reads 0.37.0's figures of the
program's clock (performance.md, The program's clock).

## Checks

On this machine, the jobs of `.github/workflows/test.yml` one after
another (tools.md 19.2), then `release/publish.sh`:

- `bin/suite '-Dtest=!RigCallsTest'`: 386 tests, 0 skipped.
- RigCallsTest with `-Drig.shard=none`, on the cores, on the linked
  players and on the generated tunes: 15, 64, 16 and 16 tests, 0
  skipped.
- `test_ymxr.py -refill`, `-cycles -abs`, `-ring`, `-stub`, `-hatari`,
  `-clock`, `-mixed-clock` and `-xpatch`: exit 0. `-refill` and
  `-cycles -abs` exit 0 after a fix of #473's rig in this change:
  main() bound the name `near` to the argument `-near`, and each call
  of the function `near` there failed.
- `-cycles -map` fails on one sentence of performance.md, A remap at
  the frame: 0 to 40 cycles more on average and 0 to 92 at most, where
  the run counts 10 to 50 and 10 to 70. The sentence subtracts The play
  call's table, which is 10 cycles under today's count: capture 1,296
  against 1,286. 0.37.0's rig counts the same on the same cores.
- `-cost` fails on the raster monitor's table: Synergy Credits
  1942/3560/4688 against 1932/3528/4528, and Turrican - world 4-3
  1586/3608/4572, 1587 on average in an earlier run, against
  1573/3584/4560. A program of 0.37.0's tools on the same SNDH file
  measures the same here, within that cycle.
- `release/publish.sh 0.38.0`: the seven zips and MANIFEST.txt, and a
  dump through two tools outside the repository, as executables and
  under Node.

## Left to a later version

- The warning of the tools for a subtune whose reads the model answers
  otherwise (#473, decision 24); the rig's `-ticked` lists such reads.
- The cost of the test tunes made for a single event: z1 to z4, and on
  average the two cut tunes and copy-from-frame-replaced (#473,
  decision 20).
- The play call's table and the raster monitor's table measured again:
  `-cycles -map` and `-cost` fail on them with 0.37.0's rig and
  programs as well.
- The open questions of the user: a program on a buffered core without
  `-fill`, an error or the ring of the workspace in place of 4 frames
  ahead; G 102 in place of 0 for a subtune without an effect; G 506
  from the rows of a subtune in place of the sync bit; and ym/rhyme on
  main, a folder copy and two more tunes in the rig's buffered set.

🤖 Generated with [Claude Code](https://claude.com/claude-code)
