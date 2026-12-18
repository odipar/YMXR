# RELEASES

This file defines what a release contains, and each one published is listed
below it.

## What a release contains

`release/publish.sh` writes `dist/release` (tools.md), and
`release/manifest.sh` the manifest in it:

- one zip a platform, over six: Windows, macOS and Linux, each on x64 and
  arm64. A zip contains the sixteen tools as executables, twelve of YMXR
  and four of YMXS (tools.md 22), and each of the twelve contains the
  68000 binaries of BINARIES.md and DTX's fifty-eight images, so one
  converts a dump and writes a program on a machine where neither this
  repository nor a toolchain is installed
- one zip of the sixteen tools as one WebAssembly module, beside the
  scripts that run it in a web page and under Node (tools.md 20.5 to 20.7)
- `MANIFEST.txt`: every zip's size and sha256, what it contains, and the
  source commit the release was built from

The version names every file. It is read out of `pom.xml`, or is
the script's one argument.

The binaries are assembled from `68k/` by rmac on the machine
that cuts the release, so the caller's machine has an assembler to install
or not as it pleases. They are committed under `go/binaries/data`: a Go
module fetched by its import path contains the files a commit has in it,
and an executable built from one embeds these. `BinariesTest` reads them
against the assembly the build makes, so one that does not match what rmac
writes today fails the build.

A player pins a version of this format: a tune file is 9, 10 where a row
maps a value, 11 where a row cuts a source, 12 where a row starts copy from
frame, 13 where a row syncs a voice, 15 where a row has a sync length above
1 and 16 where the tune has a claim list, and a reader reads 14, which
0.19.0 and 0.20.0 wrote where a row listed a voice among its even syncs
(SPEC.md 3.3.5), and a bound tune the version of the tune file bound
(BINARIES.md 1), and a release's number names the tools rather than either.

## Published

### 0.41.1, 2026-12-18

<https://github.com/odipar/YMXR/releases/tag/v0.41.1>, built from the
commit tagged `v0.41.1`.

The raster monitor's yellow bar on a linked player. The load of a frame
counts a timer where its bit is set in the claims, and only the claims
block wrote them. A link leaves that block out for a song without a
claim list, so on such a player, which `ymxr-sndh -perf` and the program
tools write by default, the bar of 0.41.0 was 0 turns in every frame;
`-carried` showed it. With the monitor in, init now writes the claims as
the tune's effects, and the claims block, where a link keeps it, clears
them and sets them again from the claim list (#517).

The 48 cores with the raster monitor are 10 bytes larger, and play runs
the same instructions. The other 48 cores and the program stubs are the
bytes of 0.41.0. The rig requires a bar of a turn or more over a run
with the monitor where a tick comes once a call or more.

### 0.41.0, 2026-12-18

<https://github.com/odipar/YMXR/releases/tag/v0.41.0>, built from the
commit tagged `v0.41.0`.

The buffered core plays as the player without the ring in seven cases
where 0.40.0 played otherwise, each found by the rig (#473):

- After a source that loops, a start of a source that plays once under
  a cut, on a row that leaves the place as it is, follows the place of
  the loop: s12, the probe the tools of 0.40.0 warned of.
- A deferred start that play makes on a row that leaves timerReset clear
  keeps the running timer's phase. The model of 0.40.0 put the switch at
  the call, and each later tick came up to G before the model's.
- A row that writes a count or a select while a deferred start is
  pending moves the predicted switch, and after it the timer runs at the
  start's count until a later row writes one.
- A recut after a deferred start through a transformation reads the
  page of that transformation: on a probe 0.40.0 wrote 252 to R8 where
  the plain player writes 7.
- A deferred start after the halt of a source that a deferred switch
  started moves the model's anchor off the halted source.
- A deferred start plays after a start at the frame or a stop that
  dropped a pending one, where 0.40.0 left the timer stopped.
- A switch within G of the play call starts the timer at the call, on
  the count it reloads, as a timeout at the call leaves it.

buffered.md defines the timing that differs between the two players and
SPEC.md 4.2.1 allows: a tick between the two points of a timer write can
change by one the count of that timer's ticks before its next write.
SPEC.md 4.4 allows a row's frame values before or after its register
writes, the order of the buffered player with copy from frame.
BINARIES.md 2.12 bounds G below 31 times the shortest timer period of a
tune: at 32 ticks to an event, the play call leaves out the timer's
reload or the installer's writes.

The advance costs less. A start writes its mark and its frame alone, and
its first row inline; the arming of a deferred start reads a table of
four words in place of a multiplication and saves fewer registers; a
tick that ends a pass counts it only where the tune defers a start, and
in a linked core only on an effect whose rows defer one. Under `-split
-defer -map` five of the seven tunes of the kit are within the bound of
the two calls together, and `deferred` and `cuts` within its tolerance,
84 and 90 cycles past it on average (performance.md). On the core
without the lookup `deferred` is 126 cycles past the bound on average,
26 past the tolerance. In the buffered cores with the lookup the gap
before the first lookup instance of each bank is 0 bytes, so more of the
reach is left for sources, pages and a host's callbacks.

The raster monitor's yellow bar is the load of the ticks of the frame.
Once a frame the play call computes it from each running timer's rate,
the rows its source has left and the cycles of a tick of its handler, a
word before each handler: 404 cycles where no timer runs and 4,134 at
most over 18 tunes, between the red band and the bar, so neither has
those cycles in it. In three runs whose ticks write 1, 2 or 3 registers,
the bar in Hatari is 2,293, 3,081 and 3,869 cycles on average, where
0.40.0's was about 1,530 in each. A tick's colour is two exclusive ors
with the background, 40 cycles where it was 96. With the monitor a slot
of a buffered core is 8 bytes more, and the workspace 52 bytes more, 68
in a buffered core.

An exported program:

- ends two four-row tunes at `-r8` after 8 rows, where 0.40.0 played on;
- lists each subtune by name where a title has `HDNS` or `!#SN` at an
  even offset;
- keeps a digit typed before a subtune's end, and starts its subtune
  once the pause runs out;
- waits half a second for a second digit at each rate, where 0.40.0
  waited 25 rows;
- plays a tune from a clock of its rate alone: a 50 Hz tune whose
  effects claim Timer C plays from Timer D on a monochrome display,
  where 0.40.0 played it from the VBL at 71 rows a second; one whose
  effects claim Timers C and D, or one exported with `-vbl` or
  `-perf`, shows a message there;
- passes each byte of the keyboard to TOS, so a key released while it
  plays is up after it, and turns the key click off while it plays.

The tools:

- `ymxs-to-ymxr` writes a count or a prescaler that a change sets after
  a deferred start, where 0.40.0 left it out and the timer ran at the
  start's rate to the next row that set one.
- Each tool that writes an SNDH file or a program warns where the ticks
  leave the play call less than 6,656 cycles of an 8 MHz ST; the file
  and the exit are as without the warning.
- `ymxr-prg` makes the warning of the ticks from an SNDH input as from
  tune files, and `ymxr-sndh`, `ymxs-to-sndh` and `ymxs-to-prg` make it
  from the file they wrote.
- The tools read a CSV file that a spreadsheet saved, and a CSV or JSON
  file with a byte order mark at its start, through YMXS 0.14.1.

A link writes 0, the table's first byte, in the table of the handlers of
a target of a sync for each handler it leaves out, a `zero` line of the
library (LINKER.md). It moved such an entry to the next byte it keeps.
On `sync-volume`, linked with the raster monitor and absolute
addressing, that byte was the label of the lookup handler effect 1 runs,
and the player made a sync of voice A at a start of effect 1: five
writes of R0 and R1 more than the player makes unlinked.

The 32 cores without the ring and without the raster monitor are the
bytes of 0.40.0. The 32 with the monitor and without the ring are 554 to
6,162 bytes smaller. The 32 buffered cores are 128 to 2,378 bytes
larger, except six with the monitor and the lookup, 18 to 2,758 bytes
smaller. The program stubs are 296 and 298 bytes larger.

The rig: `-timed` sorts a frame that SPEC.md allows from a fault by
playing the plain player again with each tick at its place on the
buffered player, `-near` checks the frames after an early switch,
`-onlybars` reads each bar against the ticks of its frame, and the
linked players with the raster monitor pass. performance.md has the
play call counted on this version and the raster monitor's figures
measured on 0.40.0.

### 0.40.0, 2026-12-14

<https://github.com/odipar/YMXR/releases/tag/v0.40.0>, built from the
commit tagged `v0.40.0`.

The buffered core plays as the player without the ring in three cases
where 0.39.0 played otherwise (#473). With the deferred start and the
lookup, the aim of copy from frame leaves out an effect with a start
pending, as the plain player's aim does: on a probe 0.39.0 wrote R8 0
from a tick where the plain player writes 7. The same cores aim copy
from frame in the frame where the plain player aims it, where 0.39.0
aimed up to 4 frames sooner with the same writes. Init writes each
effect's record as a timer stopped at place 0, so the model of the ticks
follows a first start of a timer: of 22 probes that wrote otherwise than
the plain player, 21 play as it, and the tools warn of the one left, a
start after a source that loops. The tools' warning skips a recut's read
of a select, which leaves the writes as they are.

A sync tick that comes late inverts its voice for a half period, heard
as a crack where a tune syncs a voice by Timer B close to the sync
interval. The SNDH advance saved fourteen registers before it tested the
ring, and a host's main loop, which calls it at each pass, ran mostly
inside a MOVEM of 120 cycles and a restore of 124: Timer B's ticks came
up to 124 cycles late, against about 28 in the plain player's loop. The
advance now tests the ring first and returns where the ring is full,
with no instruction over 16 cycles.

In each frame the buffered core keeps the interrupt mask at 6 or more at
most 64 cycles longer than the plain player in the same frame. A claim's
restore, a start through the row's place or under a cut, and a synced
start's first count read before their windows, and the arming of a
deferred start at play writes its handler and installer at the call's
level where no hook of the effect is in place. Under the rig's -masked,
over the kit, the frames whose buffered stretch is longer by more than
64 cycles fall from 10,510 to 0 with the lookup and the deferred start,
and from 1,250 to 0 without either.

A deferred start armed at play tests whether the tick that ends the
running pass has come. The model put the switch's tick before the play
call, and the timer starts at the select, 310 MFP cycles later: where
that tick came while the arming masked it, the call made the start at
play and the latched tick ran the new handler, and on the kit's
sync-copies the drum came one tick early. With the deferred start each
effect of a buffered core counts its passes: a tick that ends a pass
adds 1, a start sets the count to 0, and the arming compares the count
with the pass the advance computes for the switch's tick. A tick that
ends a pass costs 46 cycles more, 38 in a tune of one effect, and drops
the level before its end of interrupt, so a tick of a faster timer can
nest there as in a step.

A select of another mode on a running timer restarts its prescaler. A
real MFP runs the count on from its value at the write, and Hatari
restarts it from the count kept at the timer's last start, timeout, stop
or read of the data register. Both players and the deferred start's
installer now read the data register just before such a select, 12
cycles, so in Hatari the restart comes from the live count, as on the
chip (SPEC.md 1.9.4). The program stub calls the advance right after
init, at level 7, so with the default ring of 4 frames no play call
finds the ring empty after a start: such a play call left the chip as it
was, and every later frame came one VBL late.

The 64 cores without the ring are 32 bytes larger than in 0.39.0, and
the 16 with the deferred start and without the lookup 48. The buffered
cores are 240 to 244 bytes larger, 112 to 116 with the lookup, 102 to
530 with the deferred start and 278 to 838 with both, except the two
absolute cores with both and the callbacks, 238 and 3,278 bytes smaller
as the lookup's padding moves. The program stubs are 8 bytes larger. The
slot of a sync and each entry of copy from frame grow by 2 bytes:
`FRAME_MAX` is 602 and 634 without the lookup, and 1,126 to 1,518 with
it.

The rig: -timed fires each tick at the cycle of the writes around it,
-masked compares the longest stretch of each frame at a mask of 6 or
more in the two players, -ring pairs frame writes by play call, -neart
latches an effect's tick at every second arming that tests its pass
count, and -advance with -defer runs a switch's installer and a stopped
timer's stop in both players. A read of the status register at a stop
keeps the condition codes, which Unicorn 2.1.4 returned from an earlier
state there.

### 0.39.0, 2026-12-13

<https://github.com/odipar/YMXR/releases/tag/v0.39.0>, built from the
commit tagged `v0.39.0`.

The buffered core of 0.38.0 (#473), with four changes. A play call whose
frame begins with a test performs the event at once where the tick has
not performed it, up to G MFP cycles early, and does not wait for the
tick (decision 28): a switch performed so aims the timer's vector at a
routine of the core, which makes the switch's writes of the timer at the
timer's tick. On the rig's twenty cases of a deferred start at G 2,048
with the lookup, such a play call is 1,496 cycles on average with one
test that acts, where the core before decision 28 waited 3,780. Init
divides the ring into slots of S bytes, computed for each subtune from
its effects, its syncs and G, in place of `FRAME_MAX` (decision 29,
BINARIES.md 2.12): on the kit with the lookup, the ring 4 frames ahead
is 2,075 bytes on average at the G the tools write, against 5,950 in
0.38.0. `FRAME_MAX` is the largest S of a core.

The model of the ticks follows a start of a source that plays once whose
timer or place runs on from the source before, and a row that changes the
timer of such a source without a start (#473, pass 3b): 0.38.0 left the
timer unfollowed from such a row to the next start. At the row the advance
reads the timer at the row's play call, its next tick to 1/65,536 of an
MFP cycle; in the next frame it applies the row's stop, reset, select and
count in the order of SPEC.md 4.3 and the place of SPEC.md 1.8.4, then
follows the timer to its halt as it follows a start (BINARIES.md 2.12,
buffered.md). A start costs the advance a test of 22 cycles where the
model does not follow the timer and about 80 where it does, and a row that
sets a count or the control column, or stops the timer, a test of 22
cycles. With the lookup, on the kit and the eleven tunes of ym/test, the
advance is 25 cycles more on average than before the pass over the 39
tunes, 0 to 131 by tune, and 480 to 954 more at most on `turrican`,
`turrican-2` and `preempt`, whose stops of a followed timer are such rows;
`four-timers` is 130 cycles past the bound of `-split` at most and
`mapped` 50, both within its tolerance. On p9, p10 and q1 to q12 of
ym/ticked, a row of pass 3b every 2 to 12 frames, the advance is 2,122
cycles on average against 1,355 before the pass. The code of pass 3b is
1,512 to 1,696 bytes of each buffered core, and each effect's record is 4
to 12 bytes larger.

On the eight buffered cores with the lookup and the deferred start,
`YMXR_sndh-defer-map-buf.bin` among them, 0.38.0 wrote the second and
later entries of a recut list 256 bytes before the list, into the record
of the effect before or, for effect 0, into the workspace's entries of
two sources of several columns: the displacement of the indexed mode is
a signed byte, and the list's fields are at 168 and 176 of the record.
Those cores now write the list through a register at the list.

`ymxr-sndh`, `ymxs-to-sndh`, `ymxr-prg` and `ymxs-to-prg` warn of a
subtune whose reads the model answers otherwise than the timers (decision
30, tools.md 12.5): the tools model the ticks as the core does, and the
rig's `-ticked` checks the core against the same reads. `ymxr-prg` and
`ymxs-to-prg` size a program's ring by the largest S of the file's
subtunes, 5 slots with and without `-fill`, and `-fillNf` N + 1 slots.

`YMXR_sndh-buf.bin` is 5,020 bytes larger than `YMXR_sndh.bin`, 3,376 in
0.38.0, and each buffered core 1,644 to 2,762 bytes larger than in
0.38.0; the sixty-four cores without the ring, the two program stubs and
the clock are 0.38.0's, byte for byte. `YMXR_FIXED` of a buffered core
is 3,612 to 5,960 bytes, 3,564 to 5,944 in 0.38.0. The buffered play
call and the call without the ring are 0.38.0's on every tune of
`-split`, and F is 366 cycles in place of 398: the advance of a frame
without code and without a register write costs 32 cycles less. On the
eleven tunes of performance.md the advance is from 32 cycles less to 10
more on average than in 0.38.0, and from 32 less to 530 more at most: on
Synergy Credits 2,165 and 4,804 cycles against 2,159 and 4,740, the play
call 418 and 1,044 in both. The tolerance of `-split` is the larger of
100 cycles and 10% of the bound, in place of 100 cycles (tools.md 17.1):
on the seven tunes of the kit in performance.md, `copy-from-frame` is 59
cycles past the bound on average, 73 in 0.38.0, and `mapped` 50 past it
at most.

### 0.38.0, 2026-12-12

<https://github.com/odipar/YMXR/releases/tag/v0.38.0>, built from the
commit tagged `v0.38.0`.

A buffered core of a ring of slots (#473), in place of the ring of frame
commands. The advance runs every frame, the frame procedure, DTX's advance
and a model of the ticks, and writes it into a slot of the ring: the
frame's register block and the 68000 code of its other writes. Play runs
the slot's code and writes the block to the chip. A write that depends on
the timers at play is code that reads them as play runs it, where 0.33.0
to 0.37.0 left a frame that reads the timers or the vectors to play. An
event the model puts within G MFP cycles of a frame's start gets a test at
the head of that frame's code. A recut while a start is pending appends an
entry, and the next advance replays it: on the rig's tune of two such
recuts in a frame, that frame is about 5,100 cycles over the call without
the ring, within the bound of `-split` at most, 5,287, and about 13,800
without the entry. A start that halts before its first recut's play call
leaves the recut out of the model, as the plain player leaves it out on a
stopped timer. The ring's header is 24 bytes, with L, the time from one
play call to the next, at 16 and G at 22 (BINARIES.md 2.12, buffered.md).
`FRAME_MAX`, the bytes of a slot, is 600, 632 with the deferred start, and
1,116 to 1,508 with the lookup. `YMXR_sndh-buf.bin` is 3,376 bytes larger
than `YMXR_sndh.bin`. The sixty-four cores without the ring are 0.37.0's,
byte for byte, and so is an SNDH file of one.

The program stub, version 4, and 5 for mixed rates, writes L and the
subtune's G into the ring's header before each init, and `ymxr-prg` and
`ymxs-to-prg` write G of each subtune into the program: 0, 102 or 506 MFP
cycles (BINARIES.md 4.11). On a buffered core Timer C counts each frame as
a whole number of MFP cycles, the nearest to the rate: 28,000 at 88 Hz
(BINARIES.md 4.10). A program on a buffered core has a ring 4 frames ahead
with `-fill` and without it. `-buffered` with `-carried`, an error in
0.37.0, writes the whole buffered core. A warning of the tools for a
subtune whose reads the model answers otherwise is left to a later
version; the rig's `-ticked` lists such reads. A program of a core without
the ring is 96 bytes larger, 72 for mixed rates: the stub's code that
writes the header.

On Synergy Credits the buffered play call is 418 cycles on average against
593 in 0.37.0, and 1,044 at most against 1,696; the advance is 2,159 on
average against 2,379. On the seven tunes of the kit, of which 0.37.0 left
1,316 to 3,000 frames of 3,000 to play, the buffered play call is under
the call without the ring on average and at most: on `sync` 493 cycles on
average against 4,884 in 0.37.0 and 4,248 without the ring
(performance.md, A buffered core). A tune within 100 cycles past the bound
of `-split` counts as within it (#473, decision 21): `copy-from-frame` is
73 cycles past it on average.

### 0.37.0, 2026-12-09

<https://github.com/odipar/YMXR/releases/tag/v0.37.0>, built from the
commit tagged `v0.37.0`.

Smaller tools (#468). A `field` line of a core's table writes a run of
pieces that follow one another in the table's `piece` lines with one
coefficient as one word, `first..last+c` (LINKER.md, The library). The
ninety-six tables are 4,168,392 bytes against 39,152,410, and each reads
to the moves of 0.36.0. `ymxr-sndh`, `ymxr-prg`, `ymxs-to-sndh` and
`ymxs-to-prg` embed every table: on macOS arm64 each is 9.9 to 10.9 MB
against 45.2 to 46.1 MB, and the sixteen tools 70 MB against 211 MB.
The cores are those of 0.36.0, byte for byte.

68k-optimizations.md lists optimizations of the 68000 player (#467).

### 0.36.0, 2026-12-09

<https://github.com/odipar/YMXR/releases/tag/v0.36.0>, built from the
commit tagged `v0.36.0`.

The buffered core with its fixed costs cut (#464), and the address of
each frame's register block in the ring (#465). Init writes the ring's
base, the header's fields and the workspace into immediates of the
advance, and the advance keeps its write pointer and limit there. The
play call jumps to the first command, and `C_END` writes the read index
and returns. Each frame in the ring begins with a long, the address of
its command 56, or 0 in a frame of the end of the tune alone, so a host
finds the register block of the next frame in one read and changes its
values before the play call (#451, buffered.md, The register block of
the next frame). `FRAME_MAX`, 768, is the most bytes of a frame and the
long after it, so the ring's sizes are those of 0.35.0. The play call
returns `d0` 0 as a long (BINARIES.md 5). `YMXR_sndh-buf.bin` is 6,734
bytes larger than `YMXR_sndh.bin`. The sixty-four cores without the ring
are 0.35.0's, byte for byte.

On Synergy Credits the buffered play call is 593 cycles on average
against 645 in 0.35.0, and the advance of one frame 2,379 against
2,539; the two are 1,013 cycles a frame over the play call without the
ring, against 1,225 (performance.md, A buffered core).

### 0.35.0, 2026-12-08

<https://github.com/odipar/YMXR/releases/tag/v0.35.0>, built from the
commit tagged `v0.35.0`.

A period multiple (#461), on DTX 0.17.0. `-periodQ`, with Q 1, 2 or 4,
packs each table at the least period of Q times its column count or
more, and the payload records Q; the candidate rings are multiples of
that period (tools.md 4.10). `ym-to-ymxr`, `ymxs-to-ymxr`,
`ymxs-to-sndh`, `ymxs-to-prg` and `ymxr-check` read the flag, a set
packs each file again at the Q of its payload, and `ymxr-sndh` reports
an error for it. A Q of 1, the default, writes the bytes of 0.34.0, and
the cores are those of 0.34.0. An image shares one period, so a set
places tables of two values of Q in two images (BINARIES.md 1.4).

On the eleven tunes of performance.md, a Q of 4 lowers the average play
call on ten of them and raises its costliest frame on ten, since a
refill decodes Q periods of rows. Under `-buffered` the play call is
the same as at a Q of 1 and the advance runs the refills
(performance.md, A period multiple).

### 0.34.0, 2026-12-08

<https://github.com/odipar/YMXR/releases/tag/v0.34.0>, built from the
commit tagged `v0.34.0`.

A cheaper buffered core (#459). The advance appends each write of the
frame procedure as a command inline, keeps the ring's write pointer and
a limit between calls, so it reads the read index only past the limit,
and appends a start as one command, executed behind level 7 at play. A
frame left to play runs inline in the play call, which makes each write
as the frame reaches it and writes the register block to the chip at its
end; the advance then tests the next frame. Play jumps from each command
to the next and writes the register block as an unrolled run of up to 14
writes, whose operand is -6 times its words (BINARIES.md 2.12).
`-fillNf` in the program writers puts a ring of N frames of `FRAME_MAX`
in the program's BSS. `YMXR_sndh-buf.bin` is 6,362 bytes larger than
`YMXR_sndh.bin`, and the tools read the field at 26, where the handlers
begin, as unsigned: in a buffered core with the lookup it is past
32,767. The sixty-four cores without the ring are 0.33.0's, byte for
byte.

On the eleven tunes of performance.md the buffered play call is under
the play call without the ring, on average and at most, and the advance
is over that call. On a tune whose frames are left to play the buffered
play call is over the call without the ring (performance.md, A buffered
core).

### 0.33.0, 2026-12-08

<https://github.com/odipar/YMXR/releases/tag/v0.33.0>, built from the
commit tagged `v0.33.0`.

The ring of frame commands (#456), behind the player's switch
`YMXR_BUFFERED`, off by default. In a buffered core an advance, which a
host calls from its main loop, runs the frame procedure ahead of play
and appends each frame's writes to a ring as commands, and play executes
one frame of them. Where `d1.l` and `d2.l` are both `YMXR` at the SNDH
init, `a4` is the ring's header; init returns the advance's address in
`a0`, and a core without a ring from the host uses a ring of one frame
in the workspace. A frame that reads the timers or the vectors as it runs
is left to play: the play call runs it, as each frame of a tune that
copies from frame or syncs a voice (BINARIES.md 2.12). Thirty-two of the
sixty-four cores, those without the lean tick, have a twin with `-buf`
before `.bin`, whose flags word sets bit 7, and `-buffered` selects it in
the SNDH writers. `-fill` in the program writers puts a ring in the
program's BSS, which the key loop fills through the advance (BINARIES.md
4.11). `FRAME_MAX`, the most bytes of one frame's commands, is at 36 of
the descriptor, or at 40 in a core with the lookup. `YMXR_sndh-buf.bin`
is 3,802 bytes larger than `YMXR_sndh.bin`. The sixty-four cores without
the ring are 0.32.0's, byte for byte.

On the eleven tunes of performance.md the buffered play call is under
the play call without the ring, on average and at most, and the advance
is about twice that call. On a tune whose frames are left to play the
buffered play call is over the call without the ring (performance.md, A
buffered core).

### 0.32.0, 2026-12-07

<https://github.com/odipar/YMXR/releases/tag/v0.32.0>, built from the
commit tagged `v0.32.0`.

Callbacks (#452), behind the player's switch `YMXR_CALLBACKS`, off by
default. With it, each path of a timer handler ends in an `rte` and four
bytes after it. Where `d1.l` and `d2.l` are both `YMXR` at the SNDH init,
`a0` to `a3` are the callbacks of Timers A to D, and init writes a `jmp
(xxx).l` over the `rte` of every handler of a timer the bound tune runs,
for each address of 0 or above; an init without them writes the `rte`
back (BINARIES.md 2.11). Each of the thirty-two cores has a twin with
`-cb` before `.bin`, sixty-four in all, whose flags word sets bit 6, and
`-callbacks` selects it in the SNDH and program writers. A twin is 638
bytes larger on the plain core and 924 with the lookup, where it leaves
512 bytes less page reach (BINARIES.md 2.1). The thirty-two cores without
callbacks are 0.31.0's, byte for byte.

### 0.31.0, 2026-12-07

<https://github.com/odipar/YMXR/releases/tag/v0.31.0>, built from the
commit tagged `v0.31.0`.

DTX 0.16.0 and MAAT 0.3.0. Every live column of a DTX5 table is a MAAT
stream of format version 3, where a call that is the last token of a
span goes on in the frame of the call around it, and a column's depth is
the most frames its stream has open at once. The writer packs the
streams and chooses the rings of 0.30.0, and the depths are smaller: over
the ten tunes of dtx5.md at unit 2 on the writer's ring the stacks are
2,460 bytes against 3,612, and at each setting file and state block
together 500 to 1,364 bytes less. The p99 of the play call summed over
the ten tunes moves by -0.24% to +0.01%. dtx5.md has the figures of this
release's DTX5. A reader reads a DTX5 table that 0.30.0 wrote. The 68000
player is 0.30.0's.

### 0.30.0, 2026-12-07

<https://github.com/odipar/YMXR/releases/tag/v0.30.0>, built from the
commit tagged `v0.30.0`.

DTX 0.15.0 and MAAT 0.2.1. A DTX5 payload has a byte for each live column
after its stream records, the column's depth: the most calls its stream
has open at once. D is the deepest of them, or 1 where each is 0. The
state block of a DTX5 table is DTX4's plus a stack of 4 bytes for each
call of a column's depth, against 8 D bytes a live column under 0.29.0.
Over the ten tunes of dtx5.md at unit 2 on the writer's ring the stacks
are 3,612 bytes against 10,576, and file and state block together 6,704
bytes less. A call costs 14 or 16 cycles more to open and 4 more to
close, and the p99 of the play call summed over the ten tunes is 0.1% to
0.6% higher. dtx5.md has the figures of this release's DTX5. A reader
rejects a DTX5 table that 0.29.0 wrote, with `D is X, the deepest of the
slots' depths or 1, not Y`, and the tune converts again from its YMXS or
its dump. The 68000 player is 0.29.0's.

### 0.29.0, 2026-12-06

<https://github.com/odipar/YMXR/releases/tag/v0.29.0>, built from the
commit tagged `v0.29.0`.

DTX5 beside DTX3 and DTX4 (tools.md 4.9, SPEC.md 3.3.3). The tools that
write a tune file pack its table as DTX5 of DTX 0.14.0 under `-dtx5`:
DTX4's layout with every live column a MAAT stream of format version 2,
whose calls may contain calls, at most 6 open at once. `-capT` sets the
cap under `-dtx4` and `-dtx5`, and `-copies[S]` is ignored under both.
The flags are those of `ym-to-ymxr`, `ymxs-to-ymxr`, `ymxs-to-sndh`,
`ymxs-to-prg`, `ymxr-check` and `ymxr-multi`, in the Java tree, the Go
tree and the WebAssembly module. A reader reads a tune's table of DTX3,
DTX4 or DTX5. A DTX5 payload has its column map at +10, behind D, and the
player's init reads the map there: the player is 14 bytes longer, 14,324
bytes, and so is each core. The
state block of a DTX5 table is DTX4's plus 8 D bytes a live column, its
stacks of open calls.

Against 0.28.2's Go tools, the eleven dumps of `ym/test` convert to the
same tune files under `-dtx3` and `-dtx4`. Under `-dtx5` the eleven are
44,316 bytes against 47,776 under `-dtx4`, 7.2 per cent less, and their
state blocks 20,808 bytes against 18,640; `DBA 5` packs to 13,016 bytes
against 14,928. On the rig the play call of `DBA 5`, `Synergy Credits`
and `Turrican - world 4-3` costs 1,582, 2,018 and 1,498 cycles on the
mean under `-dtx5` against 1,580, 1,930 and 1,490 under `-dtx4`, and
3,816, 4,610 and 3,594 at most against 3,816, 4,564 and 3,588. Checks:
`bin/suite`, 479 tests, on the release branch.

### 0.28.2, 2026-12-05

<https://github.com/odipar/YMXR/releases/tag/v0.28.2>, built from the
commit tagged `v0.28.2`.

DTX 0.13.2 and MAAT 0.1.3: the DTX4 reader's MAAT decoder keeps the
ring's bytes in `d0` and the offset alone in `d2`, loads a one-byte offset
with no move after, branches once on a far match, and reaches its ladder
with a short branch. On the rig, the first 3,000 frames of `DBA 5`,
`Synergy Credits` and `Turrican - world 4-3` under `-dtx4` play as the
specification reads, the play call 1,580, 1,930 and 1,490 cycles on the
mean against 1,588, 1,939 and 1,498 under 0.28.1, and 3,816, 4,564 and
3,588 at most against 3,872, 4,612 and 3,624. The DTX4 images are 4 to 8
bytes shorter; a tune file is 0.28.1's bytes. Checks: ConsistencyTest,
HouseStyleTest, ConversionTest, BinariesConformanceTest, the DTX4 cases
of ParityTest and WasmTest, `go test ./...`, and the three tunes on the
rig; the full suite did not run.

### 0.28.1, 2026-12-05

<https://github.com/odipar/YMXR/releases/tag/v0.28.1>, built from the
commit tagged `v0.28.1`.

DTX 0.13.1 and MAAT 0.1.2: under `-dtx4 -capT`, MAAT parses without the
cap first and writes that stream where every refill keeps the cap, and
runs the program under the cap, whose work grows with T, only where a
refill reads more. In `ymxr.wasm` under Node, `ym-to-ymxr -dtx4 -cap40`
runs 2.7 seconds on `DBA 5` against 26.3 for 0.28.0, 1.1 on `Synergy
Credits` against 13.5, and 0.5 on `Turrican - world 4-3` against 4.1:
the time of `-dtx4` alone. Where the cap binds, as `-cap2` does, the two
parses both run: 5.3 seconds on `DBA 5` against 3.1. On the three tunes
the tune files under `-dtx4`, `-cap40` and `-cap2` are 0.28.0's bytes,
and the executables and the module write the same bytes. Checks:
ConsistencyTest, HouseStyleTest, ConversionTest, the DTX4 case of
ParityTest and `go test ./...`; the full suite and the rig did not run.

### 0.28.0, 2026-12-05

<https://github.com/odipar/YMXR/releases/tag/v0.28.0>, built from the
commit tagged `v0.28.0`.

DTX4 beside DTX3 (#442; tools.md 4.9, SPEC.md 3.3.3). The tools that write
a tune file pack its table as DTX3 under `-dtx3`, the default, and as DTX4
of DTX 0.13.0 under `-dtx4`: every live column a MAAT stream in place of
an ST4 one, and a constant column its value as under DTX3. `-capT` sets
the payload's cap under `-dtx4`, the most tokens a refill of P rows
reads, and is ignored under `-dtx3`; `-copies[S]` is ignored under
`-dtx4`. The flags are those of `ym-to-ymxr`, `ymxs-to-ymxr`,
`ymxs-to-sndh`, `ymxs-to-prg`, `ymxr-check` and `ymxr-multi`, in the Java
tree, the Go tree and the WebAssembly module. A reader reads a tune's
table of DTX3 or DTX4, and the player's init reads an image of variant 3
or more: the branch of its variant check is `bcs` in place of `bne`, the
same size. Under `-dtx4` the progress line advances by a table's live
columns, once a ring.

Against 0.27.0's Go tools, the eleven dumps of `ym/test` convert to the
same tune files, and through `ymxr-sndh` to SNDH files that differ in one
byte, the branch of init. Under `-dtx4` the eleven tune files are 47,776
bytes against 54,252, 11.9 per cent less, and their state blocks 28,564
bytes against 32,644; `DBA 5` packs to 14,928 bytes against 17,900. On
the rig the play call of `DBA 5`, `Synergy Credits` and `Turrican - world
4-3` costs 1,607, 2,005 and 1,497 cycles on the mean under `-dtx4`
against 1,600, 2,031 and 1,546, and 4,050, 4,612 and 3,624 at most
against 3,834, 5,084 and 4,412. `ymxr.wasm` is 18,560,837 bytes, 166,268
more, with MAAT's packer and decoder. Checks: `bin/suite`, 477 tests, on
the release branch.

### 0.27.0, 2026-12-03

<https://github.com/odipar/YMXR/releases/tag/v0.27.0>, built from the
commit tagged `v0.27.0`.

Claims and restores (#440; claims.md, SPEC.md 3.6, 4.1.1, tools.md 4.8). A
tune file of version 16 has a claim list: the claims at init and entries,
each a claim or a restore of an effect's timer, which the player performs
at the end of a call after its last write, so the host has a timer from
its restore to the next claim. `ymxs-to-ymxr`, `ymxs-to-sndh` and
`ymxs-to-prg` write the list from the claims and restores of a structure
of YMXS 0.14.0, version 14 of its JSON and CSV. Two flags of
`ymxs-to-sndh`, `ymxs-to-prg`, `ymxr-sndh`, `ymxr-prg` and `ymxr-bind`
fill in the implicit timers of a tune file of version 9 to 16: `-lazy`
claims each at the end of the call before the first row that runs its
effect, and `-restore[G]` restores each at a `Stop` followed by G frames
or more, 50 where G is absent, and claims it again before the next run.
The fill places each change at a separate call where its stretch allows.
Every write of a frame comes at the cycle of the default core; the end of
a call runs a branch of 10 cycles for an empty list, and a comparison of
44 while an entry is to come (performance.md, The claim list).

Every core reads the list, so the 32 lazy cores of 0.26.0 go, and `-lazy`
writes a claim list in place of selecting a core; bit 5 of the flags word
is 0 in every core. The workspace has a claims block of 60 bytes
(BINARIES.md 5.2), and every core keeps the host's vector at $60 before
the player's init claims a timer, as 0.26.0's lazy core does. The linker
leaves the list's blocks out of a song whose tunes have every timer
implicit (LINKER.md).

Against 0.26.0's Go tools, the eleven dumps of `ym/test` convert to the
same tune files, and to the same structures but for the version, 14 in
place of 13. They convert to programs 60 bytes longer. The kit's 27 tunes
that 0.26.0 links, `ym/square-sync` and the eleven dumps link SNDH files
60 bytes longer on the plain core, `-lean`, `-abs` and `-perf -lean -abs`:
the subtune table, the tunes and their images are 0.26.0's bytes, and the
core differs in 79 to 139 bytes, all in a span of init of 80 to 134 bytes,
where the keep of the vector at $60 moved, and in words that each read 60
more or 60 less, `YMXR_FIXED` among them. With `-lazy`, the 124 links of
the 31 tunes that run an effect write a claim list, and the 32 links of
the other 8 are byte for byte the links without the flag. Checks:
`bin/suite`, 473 tests, on the release branch.

### 0.26.0, 2026-12-03

<https://github.com/odipar/YMXR/releases/tag/v0.26.0>, built from the commit
tagged `v0.26.0`.

`-lazy`, a flag of `ymxs-to-sndh`, `ymxr-sndh` and `ymxs-to-prg`, links the
lazy core (#435; lazy.md, SPEC.md 4.1.1, BINARIES.md 2.3). It claims each
timer at the end of the call before the first row that runs its effect, or
at init where row 0 runs it, reads the host's vector, control, enable and
mask registers of that timer at the claim, and writes them back at stop. A
tune that first runs an effect minutes in leaves Timer C, the operating
system's 200 Hz clock, with the host until then. Every tick, every write of
a frame and every sync of a voice come at the cycles of the default core.
The call ends later, after its last write: until every effect is claimed it
reads the next row, 100 cycles and for each effect 26 where it is claimed
and 82 where it is still to claim, 106 with the lookup in, and 10 cycles
after that. Each claim opens a window of 180 cycles at level 7. Bit 5 of
the SNDH core's flags word marks the lazy core. Without the flag every core
is 0.25.0's byte for byte, and the tune file and its version are those of
0.25.0.

Against 0.25.0's Go tools, the eleven dumps of `ym/test` convert to the
same structures and tune files and link the same SNDH files on the plain
core, `-lean`, `-abs` and `-perf -lean -abs`, and the same programs. The
kit's 27 tunes that link and `ym/square-sync` link the same SNDH files on
the four cores. With `-lazy`, each of those 156 links writes the lazy core.
Checks: `bin/suite`, 456 tests, on the release branch.

### 0.25.0, 2026-12-01

<https://github.com/odipar/YMXR/releases/tag/v0.25.0>, built from the commit
tagged `v0.25.0`.

The player syncs a voice in five writes (#425, #433; SPEC.md 1.12.3,
sync.md): 2 to the fine register, 0 to the coarse one 28 cycles later, 15
to the coarse one exactly 64n cycles after the first write, and then the
row's fine and coarse values. The steps at period 2 turn the square over n
times at every count and phase on an ST. On an STE a sync misses a step at
a count of 0 at write 1 alone, where the four writes of 0.24.2 missed at
about n * 0.13% of the syncs at every count: under Hatari 2.6.1, at a count
of 140 to 150, 0 of 20,000 syncs against 0.25% to 2.0% at sync lengths of 1
to 15. A tick of copy from frame is 192 cycles at a sync length of 1 and 64
more a step, 1,152 at 16, against 172 and 652, and a tick of a source's row
332 and 1,292 against 312 and 792 (performance.md). The tune file and its
version are those of 0.24.2, and a sync length chosen for the four writes
may restart the square at the other level under the five: a writer chooses
the lengths for the five writes (YMXS SPEC.md 3.9.4, odipar/YMXS#132).

Against 0.24.2's Go tools, the eleven dumps of `ym/test` convert to the
same tune files and link the same SNDH files on the plain core, `-lean`,
`-abs` and `-perf -lean -abs`. The kit's 28 tunes and `ym/square-sync`
check the same; the 20 that sync no voice link the same SNDH files on the
four cores, and the 9 that sync one link the five writes. Checks:
`bin/suite`, 407 tests, on #433.

### 0.24.2, 2026-11-30

<https://github.com/odipar/YMXR/releases/tag/v0.24.2>, built from the commit
tagged `v0.24.2`.

`ym-to-ymxs` writes each operation without the fields its timer keeps
already, through YMXS's `Tunes.lean` (YMXS, ym.md 8.4; tools.md 6.1), as
`ym-to-ymxr` reads a dump. Over the 555 dumps of `ym/test` and the corpus
the JSON is 74,495,467 bytes against 76,328,838, 2.4% smaller.
`ym-to-ymxr` writes the tune file of 0.24.1 from 550 dumps and from 5 a
tune file of the same record under `ymxr-trace`, frame for frame, and
`ym-to-ymxs` then `ymxs-to-ymxr` writes the bytes of `ym-to-ymxr` from
every dump.

Against 0.24.1's Go tools, the eleven dumps of `ym/test` convert to the same
tune files and link the same SNDH files on the plain core, `-lean`, `-abs`
and `-perf -lean -abs`, and the kit's tunes check the same and link the same
SNDH files. Checks: `go test` and 188 tests of the Java tree, ParityTest
among them, on #431; `bin/suite` ran on 0.24.0.

### 0.24.1, 2026-11-30

<https://github.com/odipar/YMXR/releases/tag/v0.24.1>, built from the commit
tagged `v0.24.1`.

The tools build against YMXS 0.13.1 (#429), whose changes are the
`ym-to-ymxs` of YMXS and its documents; this repository calls neither. Over
the 555 dumps of `ym/test` and the corpus and 33 JSON files as version 12
and as version 13, the 1,863 outputs of the Go tools are the same bytes as
those of 0.24.0.

Against 0.24.0's Go tools, the eleven dumps of `ym/test` convert to the same
tune files and link the same SNDH files on the plain core, `-lean`, `-abs`
and `-perf -lean -abs`, and the kit's tunes check the same and link the same
SNDH files. Checks: `go test` and 177 tests of the Java tree, ParityTest
among them; `bin/suite` ran on 0.24.0, and this release changes no code.

### 0.24.0, 2026-11-30

<https://github.com/odipar/YMXR/releases/tag/v0.24.0>, built from the commit
tagged `v0.24.0`.

`ymxr-prg` and `ymxs-to-prg` read `-pal`: the program plays from the VBL on
a colour display at 50 Hz and from Timer C on another, and reads the display
as each subtune starts (BINARIES.md 4.3, 4.7; tools.md 13.1). From Timer C a
tune at 50 Hz is called at 50.0000 Hz, and from the VBL of the 50 Hz display
at 50.0527 Hz, the ST's frame rate: over 768 rows a program from Timer C
ends 16.2 ms after one from the VBL.

- **The stub.** Bit 2 of the flags word. At each start, where bit 1 is clear
  and bit 2 set, the stub reads bit 1 of the shifter's resolution at $FF8260
  and bit 1 of the sync mode at $FF820A, and plays from the VBL in low or
  medium resolution at 50 Hz and from Timer C otherwise. The stubs are 24
  bytes longer, 1,808 bytes and 1,806 for the mixed-rate one; every other
  path runs the instructions of 0.23.0, a displacement across the new
  instructions 24 bytes longer. The descriptor is version 2, and 3 for the
  mixed-rate stub, as before: a stub of 0.23.0 leaves bit 2 unread and plays
  from Timer C.
- **The tools.** `-pal` sets bit 2 where bit 1 is clear; where the clock tag
  is `!V` or the FLAG letters have `c`, bit 1 is set and `-pal` leaves the
  program as it is. `-pal` with `-vbl` or `-tc` is `-vbl and -pal name two
  clocks` or `-tc and -pal name two clocks`, exit 2; on a file with a
  subtune at a rate other than 50 Hz, a mixed-rate file included, it is
  `-pal requires every subtune to play at 50 Hz`, exit 1. The row `it plays
  from` of `ymxr-prg` is `the VBL on a 50 Hz colour display, otherwise Timer
  C, 150 ticks a second and a row every 3` for a tune at 50 Hz.
  `ymxs-to-sndh` and `ymxr-sndh` report `not a flag of the tool: -pal`, exit
  2: an SNDH file's clock is its tag.
- **Under Hatari** 2.6.1, the ST at 8 MHz under TOS 2.06, `Turrican - world
  4-3` through `ymxs-to-prg -pal`, the play calls timed from the trace after
  the tenth: on the 50 Hz colour display a call every 160,256.0 cycles,
  50.0527 Hz, one a frame, and no Timer C tick; in high resolution
  (`--monitor mono`, its VBL at 71.4753 Hz) and on a 60 Hz colour display
  (the US TOS 2.06, its VBL at 60.0375 Hz) a call every 160,425.0 cycles,
  three Timer C ticks each, 50.0000 Hz. Without the flag the program plays
  from Timer C at 50.0000 Hz, and with `-vbl` from the VBL at 50.0527 Hz, as
  in 0.23.0. The program of a set of two subtunes that each play once reads
  the display at every start: each start installs the VBL handler on the 50
  Hz display and arms Timer C in high resolution.

The writer chooses the ring of a tune of version 15 among multiples of the
period (#423). At unit 2 a period divides by 2, and the writer's rings were
multiples of the column count. A table of 33, 37 or 41 columns, a tune with
a sync length above 1, packed through every ring but the first at a period
of 44, 74 or 82 rows, and the tools left out the first, of 66, 74 or 82
bytes, with a note such as `a ring of 66 has no period at unit 2`. The
period is now the column count rounded up to a multiple of the unit, 34, 38
or 42 rows, the rings are 2 to 64 periods, and a refill unpacks a period's
rows of one column (DTX, abi.md 4).

- **The kit.** `sync-even`, `sync-heads`, `sync-copies` and `sync-starts`,
  of 33 columns, pack through a ring of 68 bytes at a period of 34 rows,
  against 132 at 44, and `sync-start-copies`, of 37, through 76 at 38,
  against 148 at 74. Their tables are the same bytes, and their state blocks
  1,088 to 2,160 bytes smaller: 2,092 to 3,840 bytes, against 3,180 to
  6,000.
- **The play call**, counted by the rig's `-cycles` on the same player
  before and after. On the kit's five tunes the costliest call is 44 to 234
  cycles cheaper, and the average call 33 cycles cheaper to 148 dearer.
  `Synergy Credits` and `DBA 2` of `ym/test`, edited to sync voice A at a
  length of 2 for 8 rows in every 64, are tables of 33 columns: they packed
  through a ring of 132 at a period of 44, and pack through 136 at 34. Over
  9,722 frames their costliest call goes from 6,816 cycles to 6,634 and from
  5,884 to 5,202, since a refill unpacks 34 rows against 44. Their average
  call goes from 3,094 cycles to 3,163 and from 2,496 to 2,553, since each
  column is refilled every 34 rows against 44, more refills a frame. Their
  table and state block come to 68 and 60 bytes more.
- **`-mN`** rounds to a multiple of the period. On a table of 37 columns
  `-m100` was the error `N is a multiple of k from 2 to 32512, not 111`, and
  packs through a ring of 114.
- **At unit 4** a table of 30, 34 or 38 columns packs at a period of 32, 36
  or 40 rows through every ring, from a first ring of 64, 72 or 80 bytes. It
  packed at 32 or 40 rows, 64 or 68, and 64 or 76 by the ring, and the tools
  left out its first ring, of 60, 68 or 76 bytes, with the note. A table at
  unit 1, and one of 30, 34 or 38 columns at unit 2, packs as in 0.23.0.

YMXS 0.13.0 (odipar/YMXS#127, #128): the tools read version 13 of YMXS and
versions 3 to 12 as before, and `ym-to-ymxs` writes version 13 (ymxs.md).
Version 13 changes the form of the structure and keeps its meaning, so a
tune converts to the YM2149 writes of 0.23.0.

- **A start and a change.** A start runs with the target, the prescaler,
  the count and the parts its timer keeps after its row, and a change on
  an idle timer sets those values and leaves the rate columns unset: the
  next start writes them (SPEC.md 6, rules 2(l) and 4(e)). A start sets
  bit 6 of its control column where the structure sets `timerReset` (rule
  3). YMXS's rule 4 required `timerReset` of every start on a stopped
  timer, and there the player writes the same at either value of the bit.
- **The errors of the writer** (SPEC.md 6.5, tools.md 7.1): a start on
  `syncVoiceA` to `syncVoiceC`, targets 28 to 30, and a value a start
  leaves to its timer, a sync length, or the rate or the parts a change
  sets, that differs between the first pass and the loop where a column
  of a row is one value. YMXS's rule 5 goes, and with it the warning on a
  change of an idle timer, which `transformations.json` of YMXS's kit had.
- **The output against the Go tools of 0.23.0.** The 555 dumps of
  `ym/test` and the corpus, through `ym-to-ymxr` and through `ym-to-ymxs`
  and `ymxs-to-ymxr`: 1,110 tune files, each the same bytes. 33 JSON
  files, each as version 12 and as version 13 out of YMXS's `ymxs-merge`,
  through `ymxs-to-ymxr`, `ymxs-to-sndh` and `ymxs-to-prg`: 31 convert,
  and 2 are an error in both releases. Of the 62 tune files 46 are the
  same bytes, and 16, of 8 tunes with a sync length above 1, differ by the
  ring above and have the same record under the `ymxr-trace` of 0.23.0,
  frame for frame. Of the 62 SNDH files 46 are the same bytes and those 16
  differ by the ring; the 62 programs differ by the 24 bytes of the stub
  above. Each file that differs is the same bytes as main's before this
  change.
- **The player against the record.** The rig's `-kit` played 50 of those
  tune files, the 22 of the 11 dumps of `ym/test` and 28 of version 13, a
  tune each, every frame as the record has it. The 29th, a tune of 80,048
  bytes that maps a value, is past the reach of a displacement in the
  rig's link of the player with the lookup in, and its tune file and SNDH
  file are the same bytes as 0.23.0's. `-hatari` played 28 tunes through
  `ymxr-sndh` and `ymxr-prg` under Hatari, 2,000 frames each, every chip
  write as the specification reads.

Against 0.23.0's Go tools, the eleven dumps of `ym/test` convert to the same
tune files and link the same SNDH files on the plain core, `-lean`, `-abs`
and `-perf -lean -abs`, and the kit's tunes check the same and link the same
SNDH files. `bin/suite`: 407 tests, 0 skipped.

### 0.23.0, 2026-11-29

<https://github.com/odipar/YMXR/releases/tag/v0.23.0>, built from the commit
tagged `v0.23.0`.

A select that starts the timer of a target of a sync on a whole period syncs
the voice at once, YMXS's sync at a start (SPEC.md 4.3 step 7; YMXS, SPEC.md
3.9.5; #418, #419). In 0.22.0 the voice kept the period it had before the
start until the first tick, one timer period later.

- **The sync at a start.** A start on an idle timer, and a start or a
  Retune that resets a running timer, on `syncToneA` to `syncToneC`: after
  the select's write and the place's reset, a sync of the voice at its sync
  length in the row, to the row of the source at the place, or of copy from
  frame to the voice's frame values after the row. Write 1 follows the
  select's write by 168 cycles on the ST's bus, about the cycles from a
  timeout to a tick's write 1, and the first tick after the frame's
  register steps syncs at the row's sync length (SPEC.md 5.1). A deferred
  start on a target of a sync is still left to a later version (rule 2(k)).
- **Under Hatari** each sync at a start of the kit's tunes is 32, 32n and
  32 cycles on the bus at the row's sync length, its write 1 168 cycles
  after the select's write, 200 with the raster monitor in, and the first
  tick's write 1 a median of 4 cycles before a period after it on
  `sync-starts` and at it on `sync-start-copies`; a tick of another timer
  or the frame's syncs at level 7 delay some first ticks. On a variant
  of `ym/square-sync` whose timer stops and starts again, each start syncs
  voice A 168 cycles after the select, the first tick 52 to 80 cycles
  before a period after it, and every start restarts the square at the
  level of the ticks after it.
- **The cost.** A start pays from 1,098 cycles at a sync length of 1 to
  1,578 at 16 on a source's rows, and from 1,072 to 1,552 on copy from
  frame, with 132 to 160 for the read of the voice's row (performance.md).
  Every other select of a tune that syncs a voice pays 170 or 208, and a
  tune that syncs no voice runs the frame it ran before. A play call of
  `sync-targets` costs 6,296 cycles on average and 8,460 at most, against
  5,859 and 7,328 in 0.22.0.
- **The kit.** `sync-starts` and `sync-start-copies`, of version 15 (SPEC.md
  7.6). With the sync at a start left out of the player, the rig fails both,
  under unicorn and under Hatari.

The player is 12,336 bytes against 11,716 in 0.22.0, 31,398 with the lookup
in against 30,778, and 17,210 with the deferred start in against 16,590;
the SNDH core is 13,028 against 12,408 (LINKER.md). A tune converts to the
file 0.22.0 writes.

Against 0.22.0's Go tools, the eleven dumps of `ym/test` convert to the same
tune files and link the same SNDH files on the plain core, `-lean`, `-abs`
and `-perf -lean -abs`. The kit's tunes check the same, and those that run
no effect on a target of a sync link the same SNDH files; `sync-copies`,
`sync-even`, `sync-heads`, `sync-start-copies`, `sync-starts`,
`sync-targets` and `sync-volume`, which run one, link this release's start,
620 bytes longer. `bin/suite`: 390 tests, 0 skipped.

### 0.22.0, 2026-11-29

<https://github.com/odipar/YMXR/releases/tag/v0.22.0>, built from the commit
tagged `v0.22.0`.

The handler of a target of a sync uses no register, reads its second place
in its head, and runs copy from frame on a separate path: a tick of it is 82
cycles shorter at each sync length, and 208 on copy from frame (#415). The
reach of a source is measured from the first byte of the handlers. A tune
converts to the file 0.21.0 writes.

- **No register.** The head writes the sync with four moves of immediates:
  before write 1 a move copies the row's fine and one the row's coarse from
  the two places into the immediates of writes 3 and 4, and each pad between
  writes 2 and 3 is two `tst.l` of a long of RAM, 32 cycles in 8 bytes.
  Under Hatari each sync of the kit's tunes and of `ym/square-sync`, at a
  frame and at a tick, is 32, 32n and 32 cycles on the bus, as in 0.21.0.
- **The second place in the head.** The coarse's move reads the second place
  in its operand, which the start, the place's reset, the step and the loop
  write. A tick of a source's row is 312 cycles at a sync length of 1, 536
  at 8 and 792 at 16, against 394, 618 and 874 in 0.21.0, and one that ends
  a pass 298, 522 and 778, against 380, 604 and 860.
- **Copy from frame.** On copy from frame the handler runs writes 1 to 4 and
  the end of interrupt: the frame writes the row's fine and coarse into the
  immediates of writes 3 and 4 in the stretch that makes the row current at
  the targets of a sync (SPEC.md 4.4.1, 5.1). A tick is 172 cycles at a sync
  length of 1, 396 at 8 and 652 at 16, against 380, 604 and 860 in 0.21.0.
  The stretch at level 7 where one effect syncs a voice is 88 cycles in a
  tune that copies from frame, against 64 in 0.21.0, and stays 44 in one
  that does not.
- **The reach.** A source's reach and the page area's are measured from the
  first byte of the handlers, the head of the first handler of a target of a
  sync, which reads a source's row and comes before the general handlers: by
  init, and by a tool from the field at 26 of a core with the lookup in,
  which is that offset now (BINARIES.md 2.1, 5.5, 5.6). In 0.21.0 init, and
  a tool on a core with the lookup, measured from the general handler of
  effect 0, so a source that ended within 32,767 bytes of it and past a
  head's reach passed both checks, and the head's displacement wrapped. The
  page area of a core with the lookup is smaller by the bytes of the
  handlers of a target of a sync the core keeps: 1,624 in
  `YMXR_sndh-map.bin` as carried and 1,536 to 1,912 over the sixteen, 384 to
  478 for each one a linked core keeps, and none where the set runs no
  effect on a target of a sync.
- **The kit.** `sync-copies`, of version 15: copy from frame on two targets
  of a sync, a deferred start that replaces one, a source of rows that
  replaces the other and copy from frame that replaces that source, and a
  reset of a running source's place on the third target (SPEC.md 7.6).
- **The rig's** Hatari pass counts apart, and reports, a sync with a gap
  from a write stamped at cycles 56 to 411 of line 310 to one stamped at
  cycle 400 or later. Where the interrupt that restarts Hatari 2.6.1's video
  counter at cycle 56 of that line comes during an MFP access, each stamp up
  to cycle 400 is late by the cycles the access had run: on `sync-volume`
  under `-abs` the trace read a first gap of 20 cycles where Hatari's sound
  clock read 32 (tools.md 17.1).

The player is 11,716 bytes against 11,356 in 0.21.0, 30,778 with the lookup
in against 30,306, and 16,590 with the deferred start in against 16,230; a
handler of a target of a sync is 280 bytes against 246, and the SNDH core
12,408 against 12,048 (LINKER.md, BINARIES.md 2.1). A play call of a tune
that runs an effect on a target of a sync costs more than in 0.21.0:
`sync-targets` 5,859 cycles on average and 7,328 at most, against 5,750 and
7,178, past R4.5's 6,656 in both.

Against 0.21.0's Go tools, the eleven dumps of `ym/test` convert to the same
tune files and link the same SNDH files on the plain core, `-lean`, `-abs`
and `-perf -lean -abs`. The kit's tunes check the same, and those that run
no effect on a target of a sync link the same SNDH files; `sync-copies`,
`sync-even`, `sync-heads`, `sync-targets` and `sync-volume`, which run one,
link this release's handler, 256 to 580 bytes longer. `bin/suite`: 390
tests, 0 skipped.

### 0.21.0, 2026-11-28

<https://github.com/odipar/YMXR/releases/tag/v0.21.0>, built from the commit
tagged `v0.21.0`.

A sync keeps a voice's period at 0 for 1 to 16 steps, the row's sync length,
and a tune with a sync length above 1 converts to a tune file of version 15:
YMXS 0.12.0's sync lengths (SPEC.md 1.12, 3.3.5). YMXR requires YMXS 0.12.0.
The player makes each sync, at a frame and at a tick, with one sequence of
four writes (#413).

- **Version 15.** Three sync length columns follow the mapping and the cut
  columns the tune uses, one a voice, each the length less 1 in bits 3 to 0
  (SPEC.md 1.12.2). Bit 4 of a coarse column is unassigned again, and a
  reader reads version 14 with a sync length of 2 where that bit is 1 and of
  1 where it is 0. `wrong-version` is version $0010.
- **The sync.** A sync of a voice with sync length n writes 0 to the coarse
  register, 0 to the fine one a step later, the fine value n steps after
  that and the coarse value a step after it, at every value of the two
  registers (SPEC.md 1.12.3). The first tick after the row becomes current
  at the targets of a sync syncs with the sync length of the row before,
  unless the frame's row starts the effect or a start is pending on its
  timer (5.1).
- **One sync path in the player.** A tick of a target of a sync runs one
  head, its 15 pads 32 cycles each and its sync length the displacement of a
  `bra.w`, a word the frame writes, and the frame's sync makes the same four
  writes; the heads the frame wrote, the general head and the paths for a
  fine of 0 are gone. A tick of a source's row is 394 cycles at a sync
  length of 1 and 32 more a step, 618 at 8 and 874 at 16, against 232 to 406
  in 0.20.0.
- **A sync timed on the bus.** The rig times each gap of a sync from one
  write's bus access to the next: the cycle of Hatari's trace stamp plus the
  cycles of the instruction. Under Hatari each sync of the kit's tunes and
  of `ym/square-sync`, at a frame and at a tick, is 32, 32n and 32 cycles on
  the bus.
- **The program's first frame.** A program that plays from the VBL plays the
  first row at the second VBL after a start, at the start of a frame, where
  0.20.0 played it part way through a frame: the 68000 acknowledges a VBL
  that comes while a start runs at level 7 as the level drops (BINARIES.md
  4.7).
- **The row made current at one point.** A tick of a target of a sync plays
  the row before or the row whole (SPEC.md 4.4.1, 5.1). At its level the
  frame finds the first words of each handler of a target of a sync and, in
  a tune that copies from frame, the frame values of its voice, and writes
  them alone at level 7: 64 cycles where one effect syncs a voice in a tune
  that copies from frame and 44 in one that does not. In a tune that syncs a
  voice, copy from frame on R0 to R5 runs its counted handler, where 0.20.0
  ran its handler of `move.l` immediates. Under Hatari, #412's export of
  `square-sync`, at up to 5 steps of margin (YMXS, SPEC.md 3.9.4) and
  lengths of 1 to 16, restarts voice A's square at another level only at
  rows 192 and 384, where the timer restarts, at 1, 2 and 4 MB. The rig's
  Hatari pass reads each tick of a target of a sync against the row before
  and the row.

The player is 11,356 bytes against 12,406 in 0.20.0, 30,306 with the lookup
in against 31,842, and 16,230 with the deferred start in against 17,272. A
play call of each sync tune of the kit costs fewer cycles than in 0.20.0:
`sync-targets` 5,750 on average and 7,178 at most, against 7,694 and 10,618,
past R4.5's 6,656 in both.

Against 0.20.0's Go tools, the eleven dumps of `ym/test` convert to the same
tune files and link SNDH files 4 bytes longer on the plain core, `-lean`,
`-abs` and `-perf -lean -abs`: init of a core without the lookup reads the
column count off a table's header. The kit's tunes of versions 9 to 13 check
the same, and 0.20.0's tools report an error for `sync-even` and
`sync-heads`, of version 15. A tune of the kit that syncs no voice links an
SNDH file 4 bytes longer on a core without the lookup and 16 on one with it,
where init reads the mark of version 15 off the bound tune, and
`copy-from-frame` 52, 36 of them the test in the block `copy` for a tune
that syncs a voice. A tune that syncs a voice links this release's player,
668 to 1,456 bytes shorter. `bin/suite`: 387 tests, 0 skipped.

### 0.20.0, 2026-11-27

<https://github.com/odipar/YMXR/releases/tag/v0.20.0>, built from the commit
tagged `v0.20.0`.

The ticks cost fewer cycles: copy from frame through the identity ticks
from handlers the frame writes, every handler that steps a place ends a
pass on immediates, and the general head of a target of a sync reads its
registers off immediates and its parity off a word the frame writes. A
tune converts to the file 0.19.0 writes.

- **Copy from frame.** Through the identity, on a target other than a
  target of a sync, a tick runs a handler of `move.l` immediates of the
  registers and their frame values, which the register steps write: 56,
  80 and 104 cycles for one, two and three columns, against 154, 218 and
  282 in 0.19.0 (#405).
- **The end of a pass.** A counted handler compares the place with the
  last row's place, an immediate a start writes, and the loop cell is the
  immediate of the move at the head of the path that ends a pass, whose
  first word a start writes, or a `bra.s` to the halt where the source
  plays once. The general handler's marker to row `RR` is 82 cycles
  against 114, and the end of a pass of the counted handler of three
  columns 214 against 282 (#407).
- **The general head of a target of a sync.** Its registers are
  immediates a start writes, its parity a word the frame writes, and its
  pads shifts: a tick of its odd path is 342 cycles against 410, and a
  handler of a target of a sync 384 bytes against 560 (#408).
- **The rig's** Hatari pass times the syncs the model makes, where it
  read a period a dump of version 9 sets to 0 as a sync (#406).

The player is 12,406 bytes against 13,584 in 0.19.0, 31,842 with the
lookup in against 33,244, and 17,272 with the deferred start in against
19,002. Every call of the rig's tunes of copy from frame and of cuts is
within R4.5's 6,656 cycles as it counts them.

Against 0.19.0's Go tools, the eleven dumps of `ym/test` convert to the
same tune files; the four that run no effect link the same SNDH files on
the plain core, `-lean`, `-abs` and `-perf -lean -abs`, and the seven that
run one link this release's player. The kit's tunes check the same, and
those that run no effect link the same SNDH files. `bin/suite`: 386
tests, 0 skipped.

### 0.19.0, 2026-11-26

<https://github.com/odipar/YMXR/releases/tag/v0.19.0>, built from the commit
tagged `v0.19.0`.

A sync keeps a voice's period at 0 for an exact odd or even number of
steps of the tone generator, and a tune that lists a voice among its even
syncs converts to a tune file of version 14: YMXS 0.11.0's even syncs
(SPEC.md 1.12.3, 3.3.5). YMXR requires YMXS 0.11.0. A tick of a target of
a sync runs a head the frame writes. A tune that syncs no voice converts
to the file 0.18.0 writes and links the player 0.18.0 links.

- **Exact syncs.** From the write after which both registers of a
  voice's period are 0 to the write after which one is other than 0, the
  period is 0 for a whole number of steps, 32 cycles each: odd, or even
  where bit 4 of the voice's coarse column is 1, read on every row
  (SPEC.md 1.12.2, 1.12.3). At the frame and at a tick the player writes
  0 to the coarse register first unless the chip's value of the fine one
  is 0, and the Hatari pass reads each sync's steps (#400).
- **Ticks of a target of a sync.** Each handler of one has a room before
  its slot, into which the frame writes, every frame, the head its effect
  needs: for copy from frame the four writes of the period as `move.l`
  immediates, and for a source none of whose rows has a fine of 0 the
  registers as immediates. A tick of copy from frame is 126 cycles for an
  odd sync and 158 for an even one, against 330 in 0.18.0, and a tick of
  such a source 232 and 264, against 284. The general head runs the first
  tick after a start, a frame whose fine is 0 or changes from 0, a timer
  with a deferred start armed, and a source with a row whose fine is 0
  (#403).
- **The kit** has `sync-volume`, a target of a sync beside volumes
  through transformations (#398), and `sync-even` (#400) and `sync-heads`
  (#403), both of version 14: 25 tunes and 19,141 entries.
- **The rig's** `-kit -cycles` plays every kit tune (#401).

The player is 13,584 bytes against 11,066 in 0.18.0, 33,244 with the
lookup in against 29,944, and 19,002 with the deferred start in against
16,476; the bytes it gained are in the blocks a link keeps for a song
that syncs a voice.

Against 0.18.0's Go tools, the eleven dumps of `ym/test` convert to the
same tune files and link the same SNDH files on the plain core, `-lean`,
`-abs` and `-perf -lean -abs`; the kit's tunes of versions 9 to 12 check
the same and link the same SNDH files, and those of version 13 check the
same. `bin/suite`: 386 tests, 0 skipped.

### 0.18.0, 2026-11-26

<https://github.com/odipar/YMXR/releases/tag/v0.18.0>, built from the commit
tagged `v0.18.0`.

A tune that copies from frame converts to a tune file of version 12, and
one that syncs a voice to version 13: YMXS 0.9.0's copy from frame and YMXS
0.10.0's sync (SPEC.md 3.3.5). YMXR requires YMXS 0.10.0. A tune that does
neither converts to the file 0.17.0 writes and links the player 0.17.0
links.

- **Copy from frame** is source S of a tune of version 12, index entry 0. A
  start of it plays the frame values of the target's registers, each masked
  to its register's width, on the counted handler of the target's columns,
  one row a pass, through the identity or a transformation (SPEC.md 3.1.7,
  rule 2(j)). The cores with the lookup, `YMXR_MAP=1`, play it, and init of
  every other core reports -1 for such a tune. A frame reads the effects'
  records for the registers the ticks write after a row that sets a column
  of an effect, 618 to 1,618 cycles, and every other frame costs 62
  (performance.md, Copy from frame). The kit's `copy-from-frame.ymxr` links
  9,346 bytes.
- **The sync of a voice.** Bit 5 of a coarse column marks a voice the row
  syncs: at the frame the player writes 0 to the voice's two period
  registers, waits at least 36 cycles, and writes their frame values
  (SPEC.md 4.4.1). A start on `syncToneA` to `syncToneC`, targets 25 to 27,
  runs a handler that does the same at every tick (5.1). Every core plays
  the sync, and a song that syncs a voice links the blocks `sync` and
  `synced`, 1,736 bytes of the plain player. Under Hatari the kit's
  `sync-targets.ymxr` makes 276,768 syncs over 2,000 frames, the shortest
  wait 56 cycles. A target of a sync through a transformation, under a cut
  or started deferred is section 8's (8.10), and the converters report an
  error for a start of one.
- **A set** stores a transformation once where two subtunes index it;
  0.17.0 stored it in each block that indexed it (BINARIES.md 3.1). Play
  and the ticks run the cycles they ran.
- **The rig** switches the kit's subtunes as the program stub does, exit
  then init, and plays each after the switch against the same subtune on a
  fresh machine. The Hatari pass plays the core with the lookup and reads
  each sync's wait.

Against 0.17.0's Go tools, the eleven dumps of `ym/test` convert to the
same tune files and link the same SNDH files on the plain core, `-lean`,
`-abs` and `-perf -lean -abs`, and the kit's tunes of versions 9 to 11
check the same and link the same SNDH files. `bin/suite`: 384 tests, 0
skipped.

### 0.17.0, 2026-11-24

<https://github.com/odipar/YMXR/releases/tag/v0.17.0>, built from the commit
tagged `v0.17.0`.

A player linked for a song is smaller, a start and a recut under a cut of
a source of two or three columns are faster, and a stop writes back the
hook of a deferred start pending. The tune file and the bound tune are
0.16.0's.

- **Smaller players.** Init's and stop's work for the effects is a block a
  song keeps where it runs an effect, and the frame writes registers 11,
  12, 8 to 10 and 7 in one copy (LINKER.md, sizes.md). A song with no
  effect links 1,336 bytes where it linked 2,752, and the players of the
  544 dumps of the corpus are 45% fewer bytes. The one copy costs a dump's
  average call 24 to 40 cycles, and the costliest frame of the eleven dumps
  of `ym/test` is Synergy Credits' 5,074 cycles, 1,582 under R4.5's
  budget. A song that cuts a source and maps no value leaves out the
  lookup's routines and tables, 2,672 bytes: the kit's `cut.ymxr` links
  7,336 bytes.
- **Faster cuts.** A start under a cut of a source of two or three columns
  through the identity runs a separate path, 1,534 to 1,540 cycles on two
  columns and 1,752 on three against 1,968 to 1,974 and 2,216, and a recut
  that moves such a source to the counted handler runs another, 1,842 and
  2,086 cycles. A recut of a square to its two rows and every recut of a
  source of one row leave that handler running: 426 and 314 cycles, where
  the move to the counted handler cost about 1,050. R4.5 counts the
  routines of a start under a cut and of a recut apart, as it counts the
  lookup's, and every call of the rig's tunes of cuts is within its 6,656
  cycles (performance.md, A cut).
- **The link** keeps the counted kinds and `several` that a song's rows run
  under a cut, read by a walk of the rows, where 0.16.0's kept every
  counted kind of an effect that cuts and `several` for every song that
  cuts.
- **The converter** reports a cut or a counted source of more than 65,535
  rows, and a source of two or three columns of more than 65,534 rows,
  which a player plays wrong (SPEC.md 8.8).
- **A stop with a deferred start pending** writes back the word the start
  hooked into the running handler (performance.md, A deferred start).
  From 0.6.0 the stop left it, and the next init of the same loaded
  player, another subtune of a set or the same one started again, ran
  that handler with the hook in place: at its last row the tick ran the
  installer of the start armed before, and the voice played another
  source at another rate. A player with the deferred start in is 72 bytes
  larger.

Issues 364 to 368 are closed.

### 0.16.0, 2026-11-23

<https://github.com/odipar/YMXR/releases/tag/v0.16.0>, built from the commit
tagged `v0.16.0`.

A tune that cuts a source converts to a tune file of version 11: YMXS
0.8.0's cut on a `Start` and its `Recut`, encoded as a cut column for each
effect and a cut index, each cut a first and a last row of the source it
runs on (SPEC.md 1.11, 3.5). The cut columns are 30 to 33 where the tune
maps no value, and 34 to 37 past the mapping columns where it maps one. A
tune that cuts no source converts to the file 0.15.0 writes, at version 9
or 10.

- **The converter, the reader and the check** read and write version 11 in
  the Java and Go trees, byte for byte with each other. `ymxs-to-ymxr`
  writes a `Start` under a cut and a `Recut`, and in version 11 a frame's
  entry of the record ends each effect with its kept cut (SPEC.md 7.3).
  The conformance kit gains `cut.ymxr` and `cuts.ymxr`.
- **The player** reads version 11 in the cores with the lookup,
  `YMXR_MAP=1`. A start or a recut under a cut runs the counted handler of
  the source's columns at every shape of source, through the identity or a
  transformation, and the handler ends a pass at the cut's last row, where
  a deferred start under a cut switches. Init of every other core reports
  -1 for such a tune (BINARIES.md 1.5), and a bound tune of version 11 is
  version 11 ($000B).
- **The SNDH tools** put a subtune that cuts a source on a core with the
  lookup, and the link keeps the cut's code for a song that cuts a source
  alone: the kit's `cut.ymxr` links 11,302 bytes of 25,592.
- **The figures** (performance.md, A cut): a tick under a cut costs 20
  cycles more a row written than a marked source under cut 0, and 40 more
  at the end of a pass. At the frame a start under a cut costs 824 to 900
  cycles on a source of one column through the identity and 1,968 to 2,216
  on two or three columns, and a recut on the counted handler 1,106 to
  1,790. The player with the lookup in is 24,884 bytes against 21,966,
  2,674 of them the cut's blocks.

Open questions of the cut are issues 364 to 368; one of the rig's tunes of
cuts passes R4.5's 6,656 cycles at a row that starts four sources of two
and three columns under a cut (368).

### 0.15.0, 2026-11-09

<https://github.com/odipar/YMXR/releases/tag/v0.15.0>, built from the commit
tagged `v0.15.0`.

The SNDH core's play ends the host's Timer C interrupt before it calls the
player (BINARIES.md 2.9). A host that calls play from its Timer C handler in
software end-of-interrupt mode, as SND Player 1.51 does, left Timer C's
in-service bit set for the length of the call, and the MFP delayed Timer D
until the host's handler cleared it: a tune whose effect runs Timer D fast
crackled under such a host and played cleanly as a program. Play now writes
$DF to ISRB first, 6 bytes in every core and 16 cycles a call. Over the
eleven dumps under `ym/test`, the SNDH files come to 163,156 bytes, 72 more
than under 0.14.0, 4 to 8 a file.

Under Hatari, Synergy Credits on a host that calls play from Timer C at
level 3 and leaves the bit to the operating system: under 0.14.0, 0 Timer D
ticks ended inside a call and 126 within 400 cycles after the bit was
cleared; under 0.15.0, 22 and 12. Timer A, which ranks above Timer C, ended
41 and 42 ticks inside a call.

The CONV tag is the text of a new flag, `-wWRITER`, of `ymxr-sndh`,
`ymxs-to-sndh`, `ymxs-to-prg` and `bin/ymxr-set`; otherwise, of a YMXS
structure, the first tune's writer; and `YMXR (ym-to-ymxr)` where both are
blank (BINARIES.md 3.2). `ymxs-to-sndh` wrote `YMXR (ym-to-ymxr)` into every
file before. The tune file and the bound tune are 0.14.0's.

### 0.14.0, 2026-11-06

<https://github.com/odipar/YMXR/releases/tag/v0.14.0>, built from the commit
tagged `v0.14.0`.

Multi-tune SNDH files and Atari programs share byte-identical sample and
wavetable data across subtunes. They also share transformation blocks
whose lookup page lists match. The exporters check PC-relative reach
after placing the shared data and select absolute addressing when
the sources exceed that reach.

A six-subtune fixture used 26,778 bytes of loaded PRG text, down from
50,538 in 0.13.0. Its 6,360 measured timer ticks had identical 68000
cycle counts before and after pooling. In five default PRG export
workloads, median times stayed within 5% in native Go, Java, and
Chrome WebAssembly.

### 0.13.0, 2026-11-06

<https://github.com/odipar/YMXR/releases/tag/v0.13.0>, built from the commit
tagged `v0.13.0`.

Large `ymxs-to-prg` exports in WebAssembly pack live columns in up to
eight workers in the browser and under Node. The writer still chooses
the ring and assembles the program through DTX. The pool runs the plain
packing pass. With `-copies`, the copies search runs in the export
worker. Stopping a browser export ends its packing workers.

In Chrome on an Apple M2, Knucklebusters exported in 13.68 seconds with
eight workers and 16.88 seconds with four, using the default ring
search. The two runs wrote the same PRG.

### 0.12.0, 2026-11-06

<https://github.com/odipar/YMXR/releases/tag/v0.12.0>, built from the commit
tagged `v0.12.0`.

A set can contain subtunes with different frame rates. SNDH files use a
shared Timer C callback and play each subtune at its frame rate. The
standalone Atari program counts the rows played when it stops a subtune
or advances to the next one.

- **Sets at 50 Hz** use the single-tune defaults. Timer C is the default
  when free. An effect that claims Timer C or the `-perf` option selects
  VBL by default. `-vbl` and `-tc` select the clock explicitly when
  available.
- **Sets with a subtune at another rate** require Timer C and reject
  `-vbl` and `-perf`. A set that uses different rates supports frame rates
  up to 400 Hz.

### 0.11.0, 2026-11-05

<https://github.com/odipar/YMXR/releases/tag/v0.11.0>, built from the commit
tagged `v0.11.0`.

`ymxr-sndh`, `ymxs-to-sndh` and `ymxs-to-prg` link the player for the
subtunes by default. `-carried` writes the full core selected by the
switches. The tools still accept `-link` for existing calls. Over the
eleven dumps under `ym/test`, the default SNDH files total 163,084 bytes,
against 224,592 in 0.10.1 and 238,892 with `-carried` in this release.
The SNDH file from the kit's `mapped.ymxr` is 27,232 bytes.

- **The linker** keeps the blocks the subtunes use in the selected core.
  It links a set once for all its subtunes, including sets with remaps
  and deferred starts. The binaries kit includes five linked SNDH files
  and a program built from one of them.
- **Playback fixes.** Init patches read sites in the pieces present in
  the core. A counted handler keeps its last row when it stops, so a
  frame that reselects it can play that row again. Counted sources of
  three columns have handlers for the identity and both lookup orders.
- **Playback checks.** The rig plays generated sets with each of the
  eight combinations of monitor, lean ticks and addressing. The
  workflow runs the 32 core checks in four parallel jobs.

All ten jobs of [the test run](https://github.com/odipar/YMXR/actions/runs/42084073498)
passed on `7920227`. The merge at `62e9f6f` has the same tree.

### 0.10.1, 2026-11-04

<https://github.com/odipar/YMXR/releases/tag/v0.10.1>, built from the commit
tagged `v0.10.1`.

The player fixes two faults, writes two shapes of tick in fewer cycles, and
starts and remaps a source through a transformation in fewer; every core is
218 to 376 bytes smaller. The tools check a structure's remaps in time
linear in the tune, with YMXS 0.7.1. The tune file and the bound tune are
0.10.0's, and the tools are 0.10.0's but for the cores they contain and
YMXS's check. Over the eleven dumps under `ym/test`, the SNDH files come to
224,592 bytes, 2,640 less than under 0.10.0, 240 a file, the plain core's
difference.

- **A counted tick of one column** (SPEC.md 5.1 step 5). The counted
  handler of one column, and its lookup instance, stepped the place before
  they tested the counter, so a source that plays once halted with its place
  at R, where the specification leaves it at R - 1, and a later start with
  `placeReset` clear began a row on. The step follows the test: the row's
  path costs the same, and the end of a pass 20 cycles less, 28 where a tick
  reads an absolute address.
- **A row number modulo R.** `ymxr_rem` doubled R past 32 bits where the
  number was 2^31 or more, and did not return; a source header of R 2^31 or
  more reached it. It now stops at bit 31.
- **A square's tick and a one-row source's** (performance.md, A tick) write
  the select and the value in one long move: 8 cycles less a tick, 80 and 56
  as it is, 48 and 24 lean. Synergy Credits, whose effects are all squares,
  spends 2,350 cycles of ticks a frame, against 2,585 under 0.10.0.
- **A start and a remap through a transformation** (performance.md, A remap
  at the frame). A start at row 0 is 414 to 494 cycles on one column, 608 on
  a square and 494 on a source of one row, against 442 to 526, 756 and 636;
  a remap from the identity 1,452 to 1,456, against 1,698 to 1,702; moving a
  source between the identity and a lookup instance 426 cycles on one column
  to 946 on three, against 586 to 1,426. A copy of 16 entries at init is 214
  cycles, against 346.
- **The cores** are 218 to 376 bytes smaller: `YMXR_sndh.bin` is 8,836
  bytes, 240 less, `YMXR_sndh-map.bin` 17,954, 352 less, and
  `YMXR_sndh-defer-map.bin` 28,036, 376 less. Init is 188 to 292 bytes of
  that. The program stub is 0.10.0's byte for byte. `ymxr-sndh` writes the
  kit's `mapped.ymxr` as 40,224 bytes, 376 less.
- **YMXS 0.7.1** (tools.md 19.2, 19.3). The check reads each timer's starts
  once, at its first remap, and the lines of a mapping once a timer, where
  YMXS 0.7.0 read them again at every remap. `ymxs-to-ymxr` checks and
  converts a structure of 16,384 rows and 18,432 remaps through four
  transformations in 1.73 s, where the check of YMXS 0.7.0 alone ran in 733
  s. Every other output of the check is YMXS 0.7.0's.
- **The source.** `68k/YMXR.S` includes twenty files under `68k/player`,
  and an assembly of it alone names `-i68k` (tools.md 15.1).
- **The rig** reads a cycle figure of performance.md and plan.md as true
  within 5% of its count; sizes, counts and words exactly (tools.md 17.1).
- **The tools** contain the thirty-three binaries, and `ymxr.wasm` is
  5,816,156 bytes with Go 1.26.2, 7,949 more than 0.10.0's source builds
  with the same Go: YMXS 0.7.1's check adds 18,342, and the player's changes
  save 10,393.
- **The kits.** The tunes, the files and the records are 0.10.0's.

Checks: test.yml run 41886656211 on 5595fc7, every step green: `bin/suite`
with no test skipped, `RigCallsTest` on the 32 cores among it; `-refill`,
`-cycles -abs` and `-cycles -map` over the eleven fixtures; and the tunes
on Hatari's MFP and `-xpatch`. On cb983c5, which moves to YMXS 0.7.1, `go
test ./...` and `ParityTest`, `ConformanceTest`, `WriterTest`,
`ConsistencyTest` and `HouseStyleTest`, 100 tests and none skipped.

### 0.10.0, 2026-11-04

<https://github.com/odipar/YMXR/releases/tag/v0.10.0>, built from the commit
tagged `v0.10.0`.

A start or a remap through a transformation reads its page byte in a table
at the frame, and init fills each page a tune maps through once, in an area
right after the core. A volume's remap between two transformations costs 202
to 236 cycles, against 1,110 under 0.9.0 where a page of the effect had the
transformation, and 1,726 to 1,746 where the remap copied its 16 entries. A
host of a player with the lookup passes the area in `a2` at init. The tune
file is 0.9.0's, and a bound tune of version 10 lists its pages after its
transformation block, so its version stays 10. Over the eleven dumps under
`ym/test`, `ym-to-ymxr` writes 0.9.0's tune files, 11 of 11, `ym-to-ymxs`
0.9.0's structures, 11 of 11, and the SNDH files come to 227,232 bytes, as
under 0.9.0.

- **A start and a remap through a transformation** (performance.md). A
  remap between two transformations runs in each effect's frame code: it
  tests a byte of the effect's cache and the timer, reads the new
  transformation's page byte in the table of the source's form, and writes
  it. A start of a marked source of one column reads its instance and its
  vector as constants of the effect's frame code, and every other kind reads
  its descriptor, its instance and its page byte by index from tables. The
  cache and the addresses of the effect's tables are the last 28 bytes of
  each effect's record, 56 bytes, and 100 with the deferred start in, so
  `YMXR_FIXED` is 2,284 with the lookup in and 2,460 with both, 112 more
  than under 0.9.0.
- **The pages filled at init** (BINARIES.md 1.5, 5.6). Init fills each page
  of the bound tune's list once in the page area, after a table of T bytes
  for each effect and form the list names, byte n - 1 the page of
  transformation n. A start and a remap at the frame read the page byte of
  their transformation in one indexed byte of that table. Where the pages
  pass the reach of the core's first handler, init fills the first k of the
  list, and each effect of the rest has a fallback in the area, two pages a
  bank of handlers: a start or a remap whose table has 0 copies the
  transformation at the frame into the fallback page the handlers do not
  read.
- **The bound tune** (BINARIES.md 1.1, SPEC.md 3.4.4). A bound tune of
  version 10 lists its pages after its transformation block: the tag `YP`, a
  byte N, and for each page its effect, its form and its transformation, a
  byte each. The pages are the pairs of a transformation and a form that
  each effect's starts and remaps map through. A reader of the block through
  its index reads past the list, so the version stays 10.
- **The host interface** (BINARIES.md 1.5, 2.2, 5.1). A host of a player
  with the lookup passes the page area in `a2` at init, even and at or past
  the player's last byte, or 0 for a tune whose list counts no page. The
  core's descriptor gains the field at 36, the area's offset, which the
  tools patch, and the SNDH core passes the area at that offset in `a2`, or
  0 where the field is 0; the descriptor is bytes 12 to 39 on a core with
  the lookup. Init reports -1 for a bound tune of version 10 without the
  list, with an entry out of range, or with a list that counts a page and an
  area that is odd, below the player's last byte or too near the reach for
  the fallback, and leaves the area as it was.
- **The cores.** The sixteen with the lookup are 264 to 2,424 bytes smaller,
  their pages of 256 bytes moved to the page area: `YMXR_sndh-map.bin` is
  18,306 bytes, 520 less, `YMXR_sndh-defer-map.bin` 28,412, 2,128 less, and
  the largest, `YMXR_sndh-perf-abs-defer-map.bin`, 34,758, 2,424 less. The
  sixteen without the lookup and the program stub are 0.9.0's byte for byte.
- **The tools** that write an SNDH file reserve the page area right after a
  core with the lookup, the largest a subtune's list needs within the reach
  of the core's first handler, and patch the core's field at 36 with its
  offset; a list whose tables and fallbacks alone end past the reach is the
  error of BINARIES.md 2.10. `ymxr-layout` reports the field and the area
  (BINARIES.md 6.4). `ymxr-sndh` writes the kit's `mapped.ymxr` as 40,600
  bytes, 1,136 more than under 0.9.0: the core is 2,128 bytes smaller, and
  the page area of its 11 pages adds 3,116 bytes, the workspace 112 and the
  list 36.
- **The figures** (performance.md): a remap at the frame, the cost of 34
  columns and the sizes of the builds with the lookup, measured again and
  each read back by the rig. The frame that remaps four sources of 256
  entries to another transformation costs 2,930 cycles, against 14,042 under
  0.9.0, and the costliest call of the 32 tunes the rig plays through a
  transformation 8,182, against 17,734. One call passes R4.5's 6,656, where
  four did, and with the routines of its starts and remaps counted apart
  every call is within it. Init copies each page once, 308 to 2,228 cycles a
  page by its entries and form, the copies a start or a remap made at the
  frame under 0.9.0 where neither of the effect's two pages had the
  transformation.
- **The rig** checks the page each lookup instance reads against its place
  in the area, and `-onlyfallbacks` plays a tune whose pages pass the reach,
  effects 0 and 1 through their fallback, every tick against the model and
  every frame against the reader's record. The same check reads init's -1
  with no area, with an area below the player and without a list.
- **The tools** contain the thirty-three binaries, and `ymxr.wasm` is
  5,808,207 bytes, 61,667 more than 0.9.0's source builds with the same Go.
- **The kits.** The tunes, the files and the records are 0.9.0's.

Checks: `bin/suite` green, 307 tests and 0 skipped.

### 0.9.0, 2026-11-03

<https://github.com/odipar/YMXR/releases/tag/v0.9.0>, built from the commit
tagged `v0.9.0`.

Cores with deferred-start and lookup support now play tunes using both
features. A deferred start captures its mapping, while subsequent remaps
change the running effect. Under 0.8.0 init reported -1 for such a tune
and the tools reported the subtune. The tune format is 0.8.0's. Over the
eleven dumps under `ym/test`, `ym-to-ymxr` writes 0.8.0's tune files, 11
of 11, `ym-to-ymxs` 0.8.0's structures, 11 of 11, and the SNDH files
come to 227,232 bytes, as under 0.8.0.

- **A mapped deferred start** (SPEC.md 4.8, BINARIES.md 1.5). The arming
  fills the page of the bank the timer does not run with interrupts on,
  and aims the lookup instance there with its page byte, or writes the
  entries of a square or a source of one row into their immediates. The
  switch sets the mapping the running source plays through. A remap while
  a start is pending maps the running effect alone, and a fill a tick
  overtakes is made again into the other bank, once.
- **The cores.** The eight with both switches are 578 bytes larger:
  `YMXR_sndh-defer-map.bin` is 30,540 bytes, and the largest,
  `YMXR_sndh-perf-abs-defer-map.bin`, 37,182. The other twenty-four are
  0.8.0's byte for byte.
- **The tools** put a subtune that defers a start and maps a value on the
  core with both: `ymxr-sndh` writes the kit's `mapped.ymxr` as 39,464
  bytes, where 0.8.0 reported the subtune, exit 1.
- **The figures** (performance.md): a tick through a transformation, a
  remap at the frame, the cost of 34 columns and the sizes of the builds
  with the lookup, each read back by the rig. R4.5 counts the routines of
  a start or a remap through a transformation apart, as it counts the
  ticks.
- **The patched read.** The runs of `test_ymxr.py -xpatch` under Hatari
  in `68k/test/st/results` are its check, and a release requires no run
  on a real ST.
- **The rig** plays six tunes that defer a start and map a value, and the
  kit's `mapped.ymxr` under `-kit`; the hand-run workflow runs `-cycles
  -map`.
- **The tools** contain the thirty-three binaries, and `ymxr.wasm` is
  5,746,540 bytes, 1,280 more than 0.8.0's source builds with the same Go.
- **The kits.** The tunes and the records are 0.8.0's.

Checks: `bin/suite` green, 306 tests and 0 skipped.

### 0.8.0, 2026-11-03

<https://github.com/odipar/YMXR/releases/tag/v0.8.0>, built from the commit
tagged `v0.8.0`.

Optional transformations from YMXS 0.7.0 add lookup tables for source
values. A row selects a table for its target's last value; each tick
writes the entry selected by that source key. A tune using a lookup is
version 10; identity-only tunes remain version 9, as under 0.7.0.
Readers and players with lookup support read versions 7 to 10; players
without it read 7 to 9.
Over the eleven dumps under `ym/test`, `ym-to-ymxr` writes 0.7.0's tune
files, 11 of 11; `ym-to-ymxs` writes 0.7.0's structures but for version 7,
an empty list of transformations and a mapping column a timer, 11 of 11;
and the SNDH files come to 227,232 bytes, 24 a file fewer than under
0.7.0, the core's.

- **The tune file** (SPEC.md 1.10, 3.4): 34 columns, column 30 + i the
  mapping of effect i, bit 5 of the effects used, and the transformation
  index at the long at 16, the source index at 20. `ymxs-to-ymxr` writes
  version 10 where a row maps a value, and `ymxr-trace` records the
  mapping of each effect a frame.
- **The bound tune** (BINARIES.md 1): version 10 has the transformation
  block at the long at 24 and the source index at 28, and in an SNDH file
  the blocks follow the images.
- **The cores.** Thirty-two, one for each setting of five switches: the
  sixteen with the lookup in, `-map`, are 18,826 to 36,604 bytes. A tick
  of a source through a transformation writes its key into the low byte
  of the displacement of the read that follows, whose high byte selects
  one of two pages of 256 bytes, and that read writes the entry, a key
  write more than the tick of the identity. A file is on a core with the
  lookup in where a subtune maps a value, and the reach of a read through
  the program counter is measured from the core's first byte plus its
  field at 26, the offset of its first handler.
- **A deferred start and a mapping.** Init of every core reports -1 for
  a tune that defers a start and maps a value, and `ymxr-sndh`,
  `ymxs-to-sndh` and `ymxs-to-prg` report such a subtune, exit 1
  (BINARIES.md 3.3). A set where one subtune defers a start and another
  maps a value is on the core with both.
- **The patched read under Hatari.** `68k/test/st/results/XPATCH.TXT`
  has two runs of the real-ST program under Hatari 2.6.1, TOS 2.06, in
  place of a run on a real ST: cases A and I, the forms of the cores,
  read the new displacement in each of 50,000 iterations at levels 3 to 7.
- **Defects of 0.7.0, fixed.** The repeat row kept the select, the count
  and the counting flag of the first pass. `ymxr-bind` reported the bytes
  of the image and of the source tables wrong, the image at -140 bytes on
  four-timers, and `ymxr-layout` read bit 31 of a counted source's index
  entry into its offset. A start of a source of several columns read the
  running row before its window at level 7, so a tick between the two
  started the new source a row behind; and a start on the general handler
  aimed the vector after its window, so a tick due inside it ran the
  handler before the start.
- **The cores without the lookup** are 24 bytes smaller, 18 with the
  deferred start in: `YMXR_sndh.bin` 9,076 bytes and the deferred one
  4,408 bytes over it. Their play call counts what it counted.
- **The rig** plays the mapped tunes on the cores with the lookup in
  against its model and against `ymxr-trace`'s record a frame at a time,
  and `-onlyNAMES` runs the checks it names alone.
- **The tools** contain the thirty-three binaries, and `ymxr.wasm` is
  5,742,642 bytes, 505,588 more than 0.7.0's source builds with the same
  Go.
- **The kits.** The conformance kit gains `mapped.ymxr`, version 10: 17
  tunes and 18,945 entries; `wrong-version` is $000B. The binaries kit is
  0.7.0's.

Checks: `bin/suite` green, 306 tests and 0 skipped.

### 0.7.0, 2026-10-30

<https://github.com/odipar/YMXR/releases/tag/v0.7.0>, built from the commit
tagged `v0.7.0`.

A tune file is version 9, and encodes version 6 of YMXS's structure (YMXS
0.6.0): a deferred start with bit 5 of the control column at 0 places its
source at R, the row count of the source it follows, modulo the row count
of the source it starts, where version 8 placed it at R - 1 (SPEC.md
4.8). A square of two rows deferred after another begins at row 0, where
under version 8 it began at row 1 and played the half the square before
it ended on a second time. A reader and the player read 9, 8 and 7, and a
file of version 8 reads as version 9. Over the eleven dumps under
`ym/test`, `ym-to-ymxs` writes what 0.6.0's wrote but for the version, 11
structures of 11, `ym-to-ymxr` writes 0.6.0's tune files but for the
version word, 11 of 11, and the SNDH files come to 227,496 bytes, as under
0.6.0.

- **The place of a deferred start** (SPEC.md 4.8). The player arms the
  start at R modulo R' of the source started, one instruction fewer. A
  table under 4.8 lists the row a source begins at for six pairs of row
  counts, and a test recomputes it from the rule. Synergy Credits with
  every start deferred and the place kept writes each half of a square
  once over 1,000 frames under Hatari, where under 0.6.0 it wrote 262
  halves twice.
- **The installer on Timer C or D** writes the control register the two
  timers share at level 7, as the frame procedure writes it. Under 0.6.0
  a tick of the other timer, of a higher priority, could nest between the
  installer's read of the register and its write, and a tick that stopped
  its timer there had the installer run that timer again. The switch on
  Timer C or D costs 20 cycles more, 202 and 232 with `timerReset`.
- **The cores** with the deferred start in are 6 bytes larger, 4,402
  bytes over the core without it; the eight without it are 0.6.0's size,
  and their play call counts what it counted.
- **The rig** reads a tick of a timer of a higher priority past where it
  nests inside an installer under Hatari, and its counts of the whole tick
  read back the four rows of performance.md's table of the switch.
- **The tools** contain the seventeen binaries, and `ymxr.wasm` is
  5,234,451 bytes, 416 more.
- **The kits.** The conformance kit's tune files are version 9 and
  `wrong-version` $000A; the rows and the records are 0.6.0's.

0.6.1 was not published: its fix is in this release.

Checks: `bin/suite` green, 231 tests and 0 skipped.

### 0.6.0, 2026-10-29

<https://github.com/odipar/YMXR/releases/tag/v0.6.0>, built from the commit
tagged `v0.6.0`.

A tune file is version 8, and encodes version 5 of YMXS's structure (YMXS
0.5.0): a start can wait for the last row of the source its timer runs,
and a start with bit 5 of the control column at 0 leaves the place at its
number modulo the row count of the source it starts. A reader and the
player read version 7 as before. Over the eleven dumps under `ym/test`,
`ym-to-ymxs` writes what 0.5.1's wrote but for the version and the
`deferred` column, 11 structures of 11, and `ym-to-ymxr` writes 0.5.1's
tune files but for the version word, 11 of 11. The SNDH files come to
227,496 bytes against 226,220, 116 bytes more each: 98 of the core, for the
modulo, 16 of workspace and 2 of padding.

- **A deferred start** (SPEC.md 4.8, 5.1 step 5). Bit 3 of the control
  column defers a start, and bit 4 of the effects used marks a tune with
  one. The frame arms the start in the bank of handlers the timer does not
  run and writes one word into the running handler; the tick that reads
  the source's last row runs an installer, which writes the rate, the
  vector and the select. A stop or a start drops a pending start, a second
  deferred start replaces it, and a retune keeps it.
- **Sixteen cores** (BINARIES.md 2.1). The deferred start is in a core
  assembled with `YMXR_DEFER=1`, with `-defer` in its name and bit 3 of
  its flags word, and the tools put one under a file only where a subtune
  sets bit 4; init of a core without it reports -1 for such a tune.
  `YMXR_sndh.bin` is 9,100 bytes, 98 more than 0.5.1's, and
  `YMXR_sndh-defer.bin` 13,496.
- **What it costs** (performance.md). On a core without the deferred
  start, the play call of each of the eleven dumps counts what it counted
  under 0.5.1, at most Synergy Credits' 5,086 cycles. On a core with it,
  the switch costs 142 to 212 cycles against the 88 or 98 of the tick it
  replaces, and Synergy Credits' play call counts 2,005 cycles on average
  and 5,118 at most, against 1,995 and 5,086.
- **The checks.** `ymxr-check` reports a start past the file's sources
  alone, since every other start reads a row of its source. The rig plays
  fourteen built tunes of deferred starts against its model, every build
  of the player among them, and `-hatari` plays the conformance kit's
  `deferred` tune on Hatari's MFP.
- **The tools** contain the seventeen binaries, and `ymxr.wasm` is
  5,234,035 bytes, 106,838 more.
- **The kits.** The conformance kit has a sixteenth tune, `deferred`, and
  every other tune file differs from 0.5.1's by its version word. The
  binaries kit is 0.5.1's: its files are of version 7, which every reader
  and the player read.

Checks: `bin/suite` green, 230 tests and 0 skipped.

### 0.5.1, 2026-10-21

<https://github.com/odipar/YMXR/releases/tag/v0.5.1>, built from the commit
tagged `v0.5.1`.

A table packs at unit 2 by default again, and `-k1` packs at unit 1. At
0.5.0's unit 1 a refill is thirty units of a byte, and the costliest frame
of five of Scavenger's eleven tunes in the corpus passed R4.5's 6,656
cycles, DBA 4's at 7,214. At unit 2 a refill is fifteen units of two
bytes. Over 25 tunes of the corpus, Scavenger's eleven among them, the
costliest frame is within 5 per cent below and 7 per cent above 0.4.22's,
at most Synergy Credits' 5,086, the play call is 2 to 27 per cent cheaper
on average than under 0.4.22, and the SNDH files come to 915,678 bytes
against 1,463,170 under 0.4.22 and 867,494 under 0.5.0.

An SNDH file contains its workspace, so those figures are the memory the
tunes use as they play. The workspace is zero bytes, which a packer
removes: packed with ICE!, the files come to 433,824 bytes against 407,435
under 0.4.22, 6.5 per cent more, and larger for 24 of the 25. The writer
keeps the ring size whose table and state block come to the least, and a
table packs less tightly through a smaller ring. At `-m960`, 0.4.22's ring
size, the files come to 1,066,458 bytes in memory and to 400,489 packed,
1.7 per cent less than under 0.4.22 and smaller for each of the 25. 0.4.22
at the best of the ring sizes 60 to 960, through `-mN`, comes to 1,066,930
bytes in memory: the ring size and the constant columns each save 27.1 per
cent of the memory, and together 37.4.

- **The format is 0.5.0's.** A tune file is version 7, and a file 0.5.0
  wrote reads as it did. Over the eleven dumps under `ym/test`, the SNDH
  files come to 226,220 bytes in memory against 223,880 under 0.5.0 and
  525,428 under 0.4.22, and to 91,666 packed with ICE! against 92,516 and
  88,261; `ym-to-ymxs` writes what 0.5.0's wrote, 11 structures of 11.
- **The Go tree's packing report** rounds a ratio on a half as the Java
  tree does: 3,600 bytes of 57,600 read 6.2 per cent in Go, whose `%.1f`
  rounds half to even, and 6.3 in Java.
- **performance.md and plan.md** are measured again at unit 2, and the
  rig's comparison at the other unit is at unit 1. The conformance kit's
  tunes are written again, their rows and records as they were, and nine
  files of the binaries kit with their records.
- **0.5.0's entry is corrected.** Its figures of SNDH files added each
  file's workspace, which the file contains, a second time; it reads the
  SNDH files alone now.

Checks: `bin/suite` green, 217 tests and 0 skipped.

Corrected after the release: the figures of SNDH files are named as the
memory a tune uses, and the files packed with ICE! are beside them.

### 0.5.0, 2026-10-21

<https://github.com/odipar/YMXR/releases/tag/v0.5.0>, built from the commit
tagged `v0.5.0`.

A tune file is version 7, its table DTX3 (DTX 0.12.0): a constant column is
its value, each live column unpacks through a ring of the one size the
writer chooses for the table, and the ring sizes of a set are chosen for
the set. Over the eleven dumps under `ym/test`, the SNDH files the dumps
convert to come to 223,880 bytes against 525,428 under 0.4.22, 37 to 68 per
cent less each. An SNDH file contains its workspace, so that is the memory
a tune uses as it plays. The workspace is zero bytes, which a packer
removes: packed with ICE!, the files come to 92,516 bytes against 88,261,
4.8 per cent more, since a table packs less tightly through the smaller
rings the writer chooses.
`ym-to-ymxs` writes what 0.4.22's wrote, 11 structures of 11, and
`ym-to-ymxr`, `ymxr-bind`, `ymxr-sndh`, `ymxr-prg` and `ymxs-to-prg`
write 55 new files.

- **Version 7** (SPEC.md 3.3.3, 3.3.5). A column whose rows are one value
  is stored as that value, and init writes it into each read of the column
  as an immediate, so it has neither ring nor refill. Each table's payload
  has its ring size, which init reads. A tune file or a multi file of
  version 3 to 6 has DTX2 tables, and every reader rejects it with a line
  that names `ym-to-ymxr` and `ymxs-to-ymxr`, which write it again.
- **The ring size the writer chooses** (tools.md 4.1, 4.2). Without `-m`
  the writer packs the table through rings of each of 60, 120, 240, 480,
  960 and 1,920 bytes the player reaches and keeps the size whose table and
  state block come to the least. A table packs at unit 1 by default, and
  `-k2` packs at unit 2; `-copies[S]` packs with copies where they pay, as
  before.
- **A set's ring sizes** (tools.md 4.7). A set's subtunes share one
  workspace, so each tune packs through the ring size of the fewest table
  bytes under the state block that comes to the least for the set.
  `ymxr-multi` packs the tables of the tune files it reads again and reads
  `-mN` and `-copies[S]`; `ymxs-to-ymxr`, `ymxs-to-sndh` and `ymxs-to-prg`
  choose the ring sizes of a multi of several tunes. Three games of the
  corpus, 53 tunes as three SNDH files, come to 241,364 bytes in memory,
  against 313,936 with each tune at the ring size chosen for it alone and
  419,928 under 0.4.22, and to 130,603 packed with ICE! against 169,194
  under 0.4.22, 22.8 per cent less.
- **What it costs** (performance.md). The play call is cheaper on average
  on six of the eleven dumps and dearer on five, and its costliest frame
  is higher on every one, at most capture's 6,062 cycles against R4.5's
  6,656, where 0.4.22's was Synergy Credits' 5,094: a refill is thirty
  units at unit 1. The player is 8,318 bytes, 8,160 under 0.4.22, and
  7,962 where a tick reads an absolute address, against 7,804.
- **The tools** contain DTX 0.12.0's forty images, and `ymxr.wasm` is
  5,113,030 bytes, 138,456 more. The Go module's `ymxr.Written` has the
  table and the packings the writer chose among, and `Pack`, `ForSet` and
  `OfFiles` write a set's tune files.
- **The kits.** The conformance kit's tunes are version 7, their rows and
  records as they were. Nine of the binaries kit's eleven files are
  written again; `timers.prg` is 0.4.10's program, of stub descriptor
  version 1, and `armed.prg` 0.4.11's, of version 2.
- **performance.md and plan.md** are measured again at the new defaults,
  and the rig reads the new figures back: the idle turn, the three costs
  of a refill that parses no operation, the tunes that fit the ring, and
  each dump's bound tune and state block.

Checks: `bin/suite` green, 217 tests and 0 skipped.

Corrected after the release: the live columns of a table each have a ring,
of one size, where this entry read that they share one ring; the figures of
SNDH files are named as the memory a tune uses, and the files packed with
ICE! are beside them.

### 0.4.22, 2026-10-18

<https://github.com/odipar/YMXR/releases/tag/v0.4.22>, built from the commit
tagged `v0.4.22`.

The WebAssembly module runs YMXS's `ymxs-check` beside the twelve tools,
so a page checks a structure before writing a file of it as the desktop
does with YMXS's executable. The executables write what 0.4.21's wrote:
over the eleven dumps under `ym/test`, through `ym-to-ymxr`,
`ym-to-ymxs`, `ymxr-bind`, `ymxr-sndh`, `ymxr-prg` and `ymxs-to-prg`, 66
outputs of 66 match those of the 0.4.21 executables.

- **`ymxs-check` in the module.** It is the main of YMXS's command at the
  version go.mod requires, v0.4.9, line for line and over the same
  packages (tools.md 20.5). `WasmTest` reads it against YMXS's executable
  over every dump's structure, a structure the check warns of, and text
  outside the form; over the eleven dumps' structures the module's
  output, report and exit match those of the YMXS 0.4.9 release
  executable. The zips of executables leave it out, and `ymxr.wasm`
  grows by 5,836 bytes to 4,974,574.
- **A test of `ymxr.js`.** `src/test/js/ymxr.test.mjs` runs it under
  Node, with a thread of `worker_threads` for the Web Worker: a run
  against the same run without the worker, the order of the queue, the
  lines of standard error, a wrong call, `stop()` and a signal
  (tools.md 20.6).
- **`dist/`.** `ConsistencyTest` leaves out the output of
  `release/publish.sh`, so the suite passes after a publish.

Checks: `bin/suite` green, 206 tests and 0 skipped.

### 0.4.21, 2026-10-18

<https://github.com/odipar/YMXR/releases/tag/v0.4.21>, built from the commit
tagged `v0.4.21`.

`ymxr.js` stops the run in progress through `stop()`, for a page whose
interop passes no `AbortSignal`, as a .NET page's `[JSImport]` does. The
Go tree is 0.4.20's, and the tools write what 0.4.20's wrote: over the
eleven dumps under `ym/test`, through `ym-to-ymxr`, `ym-to-ymxs`,
`ymxr-bind`, `ymxr-sndh`, `ymxr-prg` and `ymxs-to-prg`, 66 outputs of 66
match those of the 0.4.20 executables.

- **`stop()`.** It stops the run in progress as its signal would: the
  worker ends, the run's `Promise` rejects with an `AbortError`, and the
  runs after it start as asked for (tools.md 20.6). In a browser,
  RhYMe's export dialog stopped a pack with copies through it within a
  second, and its next run started another worker.
- **From .NET.** The zip's README lists the two `[JSImport]`
  declarations, and the absolute URL `JSHost.ImportAsync` needs, since
  the runtime resolves a relative URL against `_framework/`.

Checks: `bin/suite` green, 204 tests and 0 skipped.

### 0.4.20, 2026-10-18

<https://github.com/odipar/YMXR/releases/tag/v0.4.20>, built from the commit
tagged `v0.4.20`.

The twelve tools are also one WebAssembly module, which a web page runs
in a worker, and `ymxr-check` reads a tune file against rule 3. A file
the executables write is the bytes it was: over the eleven dumps under
`ym/test`, through `ym-to-ymxr`, `ym-to-ymxs`, `ymxr-bind`, `ymxr-sndh`,
`ymxr-prg` and `ymxs-to-prg`, 66 outputs of 66 match those of the 0.4.19
executables.

- **The WebAssembly module.** A seventh zip, `ymxr-tools-wasm-v0.4.20.zip`,
  has `ymxr.wasm`, the twelve tools as one WASI module of 4.9 MB, its
  first argument the tool, and four scripts with no dependency:
  `ymxr.js`, whose `run` runs a tool in a Web Worker and sends each line
  of standard error as the tool writes it; the worker; the 21 WASI
  functions the module imports; and `ymxr-node.mjs`, which runs a tool
  under Node. The module writes the bytes, the report and the exit code
  of the executables, which `WasmTest` reads under Node; in a browser it
  wrote the SNDH file and the program of `DBA 2.ym` byte for byte while
  the page's thread stayed free. tools.md 20.5 to 20.7 and the zip's
  README define it.
- **`ymxr-check` on a tune file.** A file that opens with `YMXR` is read
  against rule 3: each start that leaves bit 5 at 0 outside rule 3(a) is
  a line, a tune file with one counts as wrong, and a directory
  contributes its `.ymxr` files. A file of neither kind reads `neither a
  YM3!/YM3b/YM5!/YM6! dump nor a tune file`, where 0.4.19 read `not a
  YM3!/YM3b/YM5!/YM6! dump`, and the summary counts the tune files
  (tools.md 8).
- **The Go module.** Each tool's `main` is in `go/internal/cli`, which
  `cmd/<tool>` and `go/wasm` call, and the exported API is as it was.

The rig reads a square that keeps its half across two starts with bits 5
and 6 at 0, and `bin/suite` and the workflow require `node` for
`WasmTest`.

Checks: `bin/suite` green, 204 tests and 0 skipped.

### 0.4.19, 2026-09-30

<https://github.com/odipar/YMXR/releases/tag/v0.4.19>, built from the commit
tagged `v0.4.19`.

A start that clears `placeReset` outside rule 3(a) of SPEC.md 6 is written
with bit 5 of its control column set, so the place is row 0 there. The
place such a start left could be a row the new source lacks, where SPEC.md
8.4 leaves what the next tick reads to a later version and the player's
general handler writes the bytes after the source's last row until one has
bit 7 set. YMXS's check warned of such a start, and 0.4.18 converted it as
it was.

- **The starts it covers.** A start on a timer that has run no source, a
  start of another row count than the one before it on the timer, and a
  start on another target. The wrap counts as well: from the second pass
  on, the first start on a timer at or after the repeat row follows the
  last start of the table, which YMXS's check reads no pass of, so bit 5
  is set there where that start differs. Rule 3(a) of SPEC.md reads the
  last start in frame order, through the wrap, and ymxs.md and tools.md
  7.2 define what the writer writes.
- **What moves.** A structure with such a start converts to other bytes:
  the rig's start on a timer that has run none is written with the
  control column `$C4` by 0.4.18 and `$E4` by this release. A structure
  under the rule converts as it did: over the eleven dumps under `ym/test`,
  through `ym-to-ymxr`, `ym-to-ymxs`, `ymxr-bind`, `ymxr-sndh`, `ymxr-prg`
  and `ymxs-to-prg`, 66 outputs of 66 match those of the 0.4.18
  executables, and both conformance kits build to the files they record.

The nine 68000 binaries are 0.4.18's, and the Go module's API is as it
was. The rig clears the bit again in the file it plays for the start
that moves no place, so the player's row 0 for a file of another writer
is read as before.

Checks: `bin/suite` green, 197 tests and 0 skipped.

### 0.4.18, 2026-09-30

<https://github.com/odipar/YMXR/releases/tag/v0.4.18>, built from the commit
tagged `v0.4.18`.

The tools read DTX 0.11.12 and YMXS 0.4.9, a count of 1 reads in the
singular, and the lines they report read the plain verb. A file a tool
writes is the bytes it was: over the eleven dumps under `ym/test`, through
`ym-to-ymxr`, `ym-to-ymxs`, `ymxr-bind`, `ymxr-sndh`, `ymxr-prg` and
`ymxs-to-prg`, 66 outputs of 66 match those of the 0.4.17 executables.
The 68000 sources moved comments and one label, so the nine 68000
binaries are 0.4.17's.

- **The libraries.** `pom.xml` and `go.mod` name DTX 0.11.12 and YMXS
  0.4.9, where 0.4.17 named DTX 0.11.10 and YMXS 0.4.4, and the Go tree
  reads ST4 0.1.11 beside them, which DTX requires. A line DTX or YMXS
  reports through a tool here reads as those releases word it.
- **The report.** A count of 1 reads in the singular: a dump of one frame
  reads `1 frame` and its table `1 row`, and a set of one tune `1 tune in
  a multi file`. The Go `ym-to-ymxs` prints a dump's name as it is, where
  0.4.17 quoted it with Go's escapes.
- **Reworded lines.** `the table is at A to B, and the file has F bytes`,
  `source N is at A to B`, `tune N is at A for B bytes` and `the entries
  of N tunes end past the file's F bytes`, where 0.4.17 read `stands at`
  and `stand past`; `the SNDH file's FRMS tag at A comes before the '##'
  count that sizes it`; `the '##' tag's two digits count at most 99
  subtunes`; the verdict `the converter fails on it: <message>` of
  `ymxr-check`; and `run: a build has kept <lock> for three minutes`.
  SPEC.md, BINARIES.md and tools.md quote the new lines.
- **The Go module.** The flag of an effect whose row set one of its
  columns is `trace.Effect.Set`, where 0.4.17 named it `Touched`, and a
  caller of `go/trace` changes with it. `report.Count` is new.

The workflow plays the tunes on Hatari's MFP, the suite plays every core
and the kit on the rig, the documents read what was measured, both
conformance kits read again cold, and a stale assembler listing is
dropped.

Checks: `bin/suite` green, 195 tests and 0 skipped.

### 0.4.17, 2026-09-23

<https://github.com/odipar/YMXR/releases/tag/v0.4.17>, built from the commit
tagged `v0.4.17`.

Every file a tool is built from matches 0.4.16, so the twelve
executables are that release's bytes and the nine 68000 binaries are
0.4.11's. What moves is the script a caller runs the suite through, and one
paragraph of performance.md.

- **The suite runs the same way here and on a runner.** A test that skips
  is a check that did not run. The workflow has failed on a nonzero skip
  count for some time, and a local `mvn test` did not: a bare run here
  reports 178 tests with 1 skipped, since `RigCallsTest` reads a table
  back through DTX's packer, where the workflow runs 178 with none.
  `bin/suite` (tools.md 19.6) requires go on the path, python3 with
  unicorn in it, rmac on the path or at `RMAC`, and DTX's packer on the
  path or at `DTX_WRITE`, exit 2 where one is absent and the release
  `pom.xml` requires named in the message; it reads `gofmt -l go` beside
  them, runs `mvn test`, and ends with 1 where the skip count is above 0.
  The workflow runs that script, so the two cannot drift. YMXS published
  0.4.6 from such a local run, and its workflow found a test reading a
  reworded error line after the release was out.
- **The refill that costs 378 is the one whose source crosses the ring.**
  0.4.16 recorded a figure with no cause behind it. A 334 refill and a 378
  one run the same code but for a branch at `budget_fits`: the branch
  reaches `copy`, and a fall-through runs eight instructions ending at
  `source_wrapped`, 46 cycles against the branch's 2, which is the 44
  between them. A match's source is the destination less the offset, and
  where it lands before the ring's start ST4 adds the ring's size back and
  cuts the segment at the crossing. The figure a tune reads is the cost
  most of its refills read, a mode rather than a property: `capture`
  crosses in 900 of the 1,700 refills of it that parse no operation, and
  `Chambers of Shaolin` in 71 of 914, where three other fixtures never
  cross. The rig reads the 44 back as the difference of the two figures.

### 0.4.16, 2026-09-23

<https://github.com/odipar/YMXR/releases/tag/v0.4.16>, built from the commit
tagged `v0.4.16`.

The nine 68000 binaries are 0.4.11's bytes: every file under `68k/` that
an assembler reads matches 0.4.15, and so does every file the
twelve tools write. One line a tool reports is reworded.

- **A YM3 dump is one of the rig's fixtures.** `capture.ym`, the corpus's
  one `YM3!` dump, was read by the converter's tests alone: a dump built
  in a test covers the format, and no run played a recorded YM3 tune
  through the converter, the binder and the player. It is the eleventh
  dump under `ym/test`, 921 rows at 50 Hz and no effect, so every
  ordinary run reads it. performance.md gains a row in each table, 1,844
  frames at 1,414 cycles a call on average and 3,422 at most, 1,657 and
  3,660 at unit 1; six of the eleven pack at unit 1 before SPEC.md 6 rule
  6, and seven fit the ring.
- **The rig's image check read seven fixtures wrong.** `-refill` compares
  DTX's packager's image against the image the binder wrote, for the
  labels that place ST4's decoder. The packager reads the tune file's
  tail, so its image has the sources' tables in it, where the binder
  packs each as a separate table: the comparison failed on every fixture
  with sources, and the mode reported four tunes in place of ten. It now
  compares the bytes the file has, which the labels need, and the ten
  fixtures then read back every figure performance.md has in it.
- **A dump of another format stopped a run.** 0.4.14 reworded the
  converter's line to `not a YM3!/YM3b/YM5!/YM6! file`, and the rig
  matched the line before it, so a corpus file of another format ended a
  run with an assertion in place of staying outside it.
- **A struck verb in an error line.** The YM3 length error read `YM3!
  holds 109 bytes of frames`; it reads `has` in both trees. The style
  check reads documents and comments, so a line a tool prints is
  outside it.

### 0.4.15, 2026-09-23

<https://github.com/odipar/YMXR/releases/tag/v0.4.15>, built from the commit
tagged `v0.4.15`.

The nine 68000 binaries are 0.4.11's bytes: a comment in `YMXR_prg.S` is
the one line under `68k/` that has moved. An SNDH file records how long
each subtune plays, and a file cut short records the same in both trees.

- **The SNDH file records each subtune's seconds.** The tag block ends
  with `TIME` before `HDNS`: a word a subtune, the frames of a tune that
  plays once divided by the rate of the set, rounded up and at most
  65,535, and 0 for one that repeats, as `FRMS` records it (BINARIES.md
  3.2). In SNDH, 0 in either tag marks a tune that loops without end, and
  rounding up keeps a tune under a second at 1. `ymxr-prg` and
  `ymxr-layout` read the tag, and `ymxr-layout` records it as `seconds`
  (BINARIES.md 6.4).
- **A rate of 0 is an error.** A tune file whose rate word is 0 made
  `ymxr-sndh` write an SNDH file naming `TC0`; it now reports `subtune 1
  plays at 0 Hz: an SNDH file records a rate of 1 Hz or more`, exit 1
  (tools.md 12.2).
- **A file cut short records the same in both trees.** The Go tree's
  `ymxr-layout` panicked, exit 2, where the Java tree reports `the record
  runs past the file's B bytes`, exit 1 (tools.md 9.7), and a program cut
  inside its stub ran the search for its SNDH file past the end in both
  trees. Every cut of the eleven files of the binaries kit, 377,463 cuts,
  records the same in both.
- **What an earlier release reads.** `ymxr-prg` and `ymxr-layout` of
  0.4.14 and earlier report `the SNDH file's tag TIME at A is not one this
  reads` on a file this release writes. An SNDH file or a program is 4 +
  2`N` bytes longer, `N` its subtunes.

Checks: `mvn -o clean test` green, 177 tests and no skip; the rig green
under its default, `-abs`, `-lean`, `-kit`, `-stub` and `-hatari`, 10, 10,
10, 14, 10 and 13 tunes. The corpus run was left out: it reads the
converter, the binder and the player, and none of them has moved since
0.4.14, when it read 544 of 544.

### 0.4.14, 2026-09-23

<https://github.com/odipar/YMXR/releases/tag/v0.4.14>, built from the commit
tagged `v0.4.14`.

The nine 68000 binaries are 0.4.11's bytes. The tools read a format they
could not read before, and performance.md records what the program's
clock costs.

- **A YM3 dump reads.** `YM3!` and `YM3b` are fourteen vectors of one
  register each and no header at all: the rate is 50 Hz, the clock
  2,000,000, and R14 and R15, which YM5 runs its effects through, are
  zero, so a YM3 dump runs no effect; `YM3b` names the frame it repeats
  to in a long after the vectors. A byte count that is no whole frame
  and a loop frame past the end are two lines of this reader, and the
  format
  gate `ymxr-check` reads opens on them too.
- **The corpus is 544 of 544.** The rig played every file of the corpus
  at 200 frames and each one plays as the specification reads, where
  `capture.ym`, the corpus's one YM3 dump, was outside a run before.
- **What the program's clock costs.** Read off Hatari's profiler over
  the handler's instructions: a tick that plays no row is 147 cycles,
  the interrupt's entry and the `rte` among them, and one that plays a
  row 283 before the play call it makes. A 50 Hz tune's 150 ticks a
  second cost 28,850 cycles, 0.36 per cent of the CPU, against the
  36,200 of the 200 Hz clock before 0.4.11; a 60 Hz tune's 240 ticks
  cost 43,440 against 37,560, the price of its rows landing evenly.

Checks: `mvn -o clean test` green, 172 tests and no skip; the rig green
under its default, `-abs`, `-lean`, `-kit`, `-stub` and `-hatari`, 10,
10, 10, 14, 10 and 13 tunes, and over the whole corpus, 544 of 544.

### 0.4.13, 2026-09-22

<https://github.com/odipar/YMXR/releases/tag/v0.4.13>, built from the commit
tagged `v0.4.13`.

The nine 68000 binaries are 0.4.11's bytes: no source under `68k/` has
moved since. What moves is the record `ymxr-layout` writes and the
clauses two more rounds of readers marked.

- **One key, one meaning.** `state` was the state byte's offset on the
  core line and the state block's bytes on a tune line, and `subtunes`
  was the subtune table's offset on the core line and the count of the
  `##` tag. A tune line reads `stateblock`, the core line
  `subtunetable` and the tag line `count`, so `ymxr-layout` writes
  different keys than 0.4.12 for those three values.
- **6.5 lists the offsets.** 6.1 reads every `at` and every other offset
  of the record from the file's first byte and 6.5 counts them from the
  program's first byte, and neither said which values those are. The
  clause names them: the entry line's `to`, every `at`, the core line's
  `state`, `subtunetable` and `work`, the subtunes line's `tunes` and a
  tune line's `image`.
- **The letters are carried over.** The core line reports `U` and `W`
  with `H` among them, and the subtunes line and the workspace line said
  `at` in those letters alone; each tag's length was in 4.5 step 2
  unnamed, which fixes the `at` of `!#SN` and `HDNS`; and the `##` count
  and a clock tag's rate read as digits against 6.1's integers.
- **Four readers read the document cold**, runs 6 and 7 of the binaries
  kit, two implementers at a time. Every record came back byte for byte
  from each, forty-four against forty-four, and one reader of run 6
  marked every note *leaves output as it is*, the first of the nine to
  do so. Over the seven runs the document moved in 26 places.

Checks: `mvn -o clean test` green, 168 tests and no skip; the rig green
under its default, `-abs`, `-lean`, `-kit`, `-stub` and `-hatari`, 10,
10, 10, 14, 10 and 13 tunes.

### 0.4.12, 2026-09-22

<https://github.com/odipar/YMXR/releases/tag/v0.4.12>, built from the commit
tagged `v0.4.12`.

The nine 68000 binaries are 0.4.11's bytes: no source under `68k/` moved.
What moves is `ymxr-layout`, the record it writes, and the checks the
documents are read under.

- **A record reads the timer a program is armed with.** BINARIES.md 6.5
  reported the stub's descriptor as far as the core's offset, which was
  the whole descriptor until 0.4.11 put the prescaler, the count and the
  ticks behind it. The stub line ends with those three where the version
  is 2 or above, and a program of an earlier release ends at `core`.
- **A text above $7E escapes the same in both trees.** The Java tool
  replaced a byte outside UTF-8 with U+FFFD and then wrote the record in
  US-ASCII, which put a `?` where the Go tool wrote `\ufffd`. 6.1
  defines the escape and the replacement character, and the Java tool
  escapes every character above $7E.
- **Five readers read BINARIES.md cold**, runs 3 to 5 of the binaries
  kit, the fifth two implementers at once. Every record came back byte
  for byte from each, and twenty places of the document moved for what
  they marked: 4.5 reported the stub's version as 1 where 4.2 reads 2,
  the entry line read `entry i at 4i` where an ordinal counts from 1, an
  image line read as one an offset or one a subtune, and the text of
  `FLAG` read two ways under a citation of 4.5.
- **The lines a table reports are read against both trees**, 52 of them:
  the longest run of words between the figures a tool writes into a line
  must be in the Java tree and the Go tree. The versions the
  documents report are driven through the tools rather than read, which
  is the check 4.5 lacked.
- **The rig reads the timer on Hatari's MFP.** `-stub` reads its tunes
  at 50 Hz, which divides 200, so the arming 0.4.11 changed made no
  difference to it; it reads the same tune at 60 Hz now, the period
  between the in-service bits the stub's handler clears, 4.164 to
  4.166 ms against the 4.167 of 240 ticks a second.

The kit under `doc/conformance-binaries` is eleven files and 153 record
lines, with a program of each descriptor version and a multi file whose
names are above $7E.

Checks: `mvn -o clean test` green, 168 tests and no skip; the rig green
under its default, `-abs`, `-lean`, `-kit`, `-stub` and `-hatari`, 10,
10, 10, 14, 10 and 13 tunes.

### 0.4.11, 2026-09-21

<https://github.com/odipar/YMXR/releases/tag/v0.4.11>, built from the commit
tagged `v0.4.11`.

A twelfth tool, and a program stub of 1,770 bytes whose descriptor is
version 2; the eight cores are 0.4.10's bytes, no source of the player
having moved.

- **Timer C ticks at a multiple of the tune's rate.** The stub armed the
  operating system's 200 Hz and counted the rate against it, so a 60 Hz
  tune's rows landed 3, 3, 4 ticks apart, 15 or 20 ms where 16.67 was
  wanted. A tool picks the timer now, the lowest multiple of the rate the
  MFP counts exactly, and writes the prescaler, the count and the ticks
  into three fields of the descriptor (BINARIES.md 4.10): a 50 Hz tune is
  150 ticks a second and a row every third, a 60 Hz tune 240 and a row
  every fourth, and a rate the MFP counts no multiple of under 400 falls
  back to the 200 Hz clock, whose accumulator spreads the rows over the
  second. Over
  rates 1 to 400 the two fields multiply to 2,457,600 and the ticks are a
  multiple of the rate.
- **`-tc` names Timer C**, over the VBL `-perf` names, in `ymxr-sndh`,
  `ymxs-to-sndh`, `ymxr-prg` and `ymxs-to-prg`, and in `bin/ymxr-set`,
  `ym/play.sh` and `ym/play-ymxs.sh`. Both flags together are `-vbl and
  -tc name two clocks`, exit 2, and a set that claims Timer C keeps the
  VBL, `-tc` with such a set reported by name.
- **`ymxr-layout` writes the record of a file**, the twelfth tool: a
  multi file, a bound tune, an SNDH file or a program on standard input,
  one line of JSON a part on standard output. BINARIES.md 6 defines that
  record, of the tags and their values, the core's descriptor, the
  subtune table, each bound tune with its sources, the images and the
  workspace, and of a program the PRG header, the stub's descriptor and
  where the SNDH file begins.
- **The binaries kit reads BINARIES.md cold**, nine files of the four
  kinds under `doc/conformance-binaries` with the record of each, 127
  lines over the nine. Two implementers read the document and wrote a
  reader from it: the first returned seven records of nine byte for byte
  and the two that differed were right, the workspace inside a program
  counting the relocation table in; the second returned all nine. The
  two runs moved 23 places of the document, `##` being 4 bytes and a zero
  byte in 4.5 step 2 among them.
- **The rig reads the stub's two clocks**, `-stub`: one SNDH file, two
  programs, one from Timer C and one from the VBL, and the writes the
  frame procedure makes are one stream in one order under either, over
  the same frames. `-hatari` names the VBL as the clock it cuts its
  frames at, where the clock tag of 0.4.10 had left it reading Timer C
  against a model of the VBL.

Checks: `mvn -o clean test` green, 166 tests and no skip; the rig green
under its default, `-abs`, `-lean`, `-kit`, `-stub` and `-hatari`, 10,
10, 10, 14, 10 and 13 tunes.

### 0.4.10, 2026-09-20

<https://github.com/odipar/YMXR/releases/tag/v0.4.10>, built from the commit
tagged `v0.4.10`.

The program stub is 1,760 bytes, 34 fewer than 0.4.9's, and the eight
cores are 0.4.9's bytes. What moves is the clock a host and a program
play from, which the SNDH header now names.

- **A set that claims Timer C names the VBL.** The tag block wrote `TC`
  and the rate for every set, so one whose tunes run an effect on Timer
  C asked its host for the timer the player's handler claims at init.
  SNDH v2.2 names a tag for each clock, `TA` to `TD` and `!V`, and the
  block's clock tag is now `!V` and the rate where the claims byte has
  Timer C, and `TC` and the rate where it leaves that timer free
  (BINARIES.md 3.2). `four-timers.ymxr` reads `!V60` and `chambers.ymxr`
  `TC50`. The `FLAG` letters are as they were, and a host that reads
  them sees the same claims.
- **A program plays from the clock its file names.** The stub read the
  screen's rate and played from the VBL where it matched the tune's rate,
  from Timer C where it did not, so a file naming Timer C was played from
  the VBL on a 50 Hz screen. It reads flag bit 1 alone now: the VBL where
  the clock tag names the VBL, where the `FLAG` letters claim Timer C, or
  where the VBL is asked for, and Timer C otherwise (BINARIES.md 4.3,
  4.7). The code that read the screen's rate is gone with it, and the
  stub loses 34 bytes.
- **`-vbl` is the VBL asked for** in `ymxr-sndh`, `ymxs-to-sndh`,
  `ymxr-prg` and `ymxs-to-prg`, and in `bin/ymxr-set`, `ym/play.sh` and
  `ym/play-ymxs.sh`, where it is read before `-vN`. The two writers put
  `!V` in the tag block and the two program tools set bit 1. `-perf`
  names the VBL too: the raster monitor paints one frame of calls, which
  reads against the raster where the tick comes from the VBL
  (performance.md).
- **The stub's reader reads either clock tag**, and the tags without one
  are `the SNDH file's tags have no TC or !V rate`. A file that names the
  VBL at a rate other than 50 is `the file plays from the VBL at H Hz:
  the stub's VBL is a 50 Hz clock, so this set needs a separate host or
  the VBL asked for`, and `-vbl` writes that program at the caller's
  asking. `bin/ymxr-set` reads `-pcrel` and `-abs`, which tools.md
  already listed among the flags reaching `ymxr-sndh` through it.

Checks: `mvn -o clean test` green, 156 tests and no skip; the rig green
under its default, `-abs`, `-lean` and `-kit`; `chambers.ymxr` played 300
frames from each clock under Hatari, and the report of every case read
back.

### 0.4.9, 2026-09-19

<https://github.com/odipar/YMXR/releases/tag/v0.4.9>, built from the commit
tagged `v0.4.9`.

The 68000 binaries are 0.4.8's bytes, every one of the nine: no source
under `68k/` moved. What moves is one figure a check reckons, and the
documents the tools are read against.

- **A digidrum's end row is reckoned from the count the timer counts.**
  6.4 read the count column where YMXS's 6.4 reads counted(C), and a
  count of 0 is the 256 the MFP counts down (1.9.1), so a drum started at
  0 was reckoned to end a frame after it began. `Columns.duration` reads
  counted(C) in both trees. Over the corpus's 543 readable dumps every
  start has a count of 1 to 255, measured through `ym-to-ymxs`, so the
  fix moves what a structure written by hand reckons and leaves every
  converted byte and every verdict of the corpus as it was.
- **Four readers read the specification cold**, runs 5.6 to 5.9 of the
  conformance kit, and every record of the kit came back byte for byte
  from each. Twenty-two places changed for what they marked: rule 2(e)
  forbade a tune the kit ships, 1.9.2 left the select's condition to two
  other clauses where 8,322 entries turn on it, 7.2 gave `rows` an order
  and no shape, and 7.4 never said which stream has the record on it.
  conformance/README.md records the four runs.
- **Every shape a tick has is read on a real MFP.** The rig told a chip
  write from the handler that wrote it by five shapes of seven, so the
  two counted shapes were outside the comparison since the counted
  handler arrived: `counted.ymxr` now plays 70,239 ticks on Hatari's MFP
  against the model, and `envelope-counted.ymxr` 9,722.
- **A run over the corpus plays 542 of 543 tunes** as the specification
  reads, the one failure being a YM3 dump, which the converter reads as
  another format and names.
  The rig took a directory for a dump before this and converted every
  dump of the corpus to build a set of four.
- **A citation of a specification lands on a clause**, which
  `ConsistencyTest` reads; `release/publish.sh` requires the nine
  binaries `go/binaries/binaries.go` embeds rather than the five it named;
  and tools.md 20.3 reads that a release is tagged twice, `v0.4.9` and
  `go/v0.4.9`.

### 0.4.8, 2026-09-19

<https://github.com/odipar/YMXR/releases/tag/v0.4.8>, built from the commit
tagged `v0.4.8`.

The player reads a row through the program counter unasked. The eight
cores move their bytes, four of them change name, and a fifth reader of
the specification moved seven of its clauses.

- **`YMXR_PCREL` is at 1.** A player assembled by hand reads each row
  through a signed word displacement from the instruction that reads it,
  where it read an absolute address: 96 cycles a tick that writes a row
  against 108, 114 on the loop against 130 and 124 on the stop against
  132, and 160 with the interrupt's entry and its `rte`. Every row of
  every source is within 32,767 bytes of the handlers, and a host
  that places a tune further off assembles the player with
  `-dYMXR_PCREL=0` (68k/YMXR.S; BINARIES.md 5.5). The player is 8,160
  bytes against 7,804.
- **The four cores that read an absolute address are named for it**:
  `YMXR_sndh-abs.bin`, `-perf-abs`, `-lean-abs` and `-perf-lean-abs`,
  where `-pcrel` named the other four before, and the four the tools
  choose keep the plain names, so a flags word of 4 to 7 is the ordinary
  case (BINARIES.md 2.1). A tool passed neither switch reads the
  displacement core and puts the absolute one under a file whose tunes
  end past the reach, as it did.
- **performance.md is the player as it is**, and an absolute address
  has a section with the figures it costs. Three of the ten fixture tunes
  read a cycle or two more a call, where a start turns a row's address
  into a displacement, and what a square's tick and a one-row source's
  save comes down with the general handler: 343 to 500 cycles a frame,
  and 445 on the kit's `retune`.
- **A fifth reader read the specification cold** and produced all fifteen
  records of the kit byte for byte. Seven places moved for what it marked
  as deciding output: the Conventions' offset counts bytes and one on a
  long is a multiple of 4; 3.1.2 has the offset of row n of column i, so
  the stride is without DTX's SPEC.md; 1.1.2's table records which
  marking bits a player reads on every row; 1.9.1 reads the count as 0 to
  255; 7.3 defines the effects of `e` once and names its four numbers as
  the kept values; 7.4 says where the line of an error of the file goes;
  and 8.3 names a tune's table whose RR is above R (conformance/README.md
  5.5).
- **The envelope's whole range, heard.** `ym/whole-byte.py` gains a sixth
  section, a counted source of two columns on `setEnvelope` whose 512
  rows step the period from 64 to 65,535 over eight seconds and then
  are: under Hatari the player writes 52 periods above 32,767, the half
  a marked source leaves unreachable, and the last is one cycle in 8.39
  seconds (experiments.md).

### 0.4.7, 2026-09-19

<https://github.com/odipar/YMXR/releases/tag/v0.4.7>, built from the commit
tagged `v0.4.7`.

The envelope period reaches its whole range. Version 6 of the tune file
counts a source of several columns, the player runs it on a sixth handler
shape, and a tune whose envelope a timer drives sounds the half it could
not reach.

- **A source on `setEnvelope` is counted.** Both registers of that target
  read every bit of their byte, so bit 7 of a row is a value and the
  marker took it: a source on it reached a period of 0 to 32,767, half
  what a row writes,
  and the tick that read its last row wrote the marker's bit into R12
  with the value, a period 32,768 above the rows before it. The kit's
  `envelope` tune jumps from 800 to 33,696 there. Such a source is
  counted now: its rows are whole bytes, a tick counts them, and it
  reaches 0 to 65,535, an envelope cycle of 8.39 seconds where it reached
  4.19 (SPEC.md 2.1.3, 3.1.6). The marked form remains for the files that
  have it, which 2.1.4 defines.
- **Version 6**, since a player of 5 would read a counted source of
  several columns as a counted source of one (3.3.5). It runs through the
  multi file, the bound tune, the core's descriptor and the player's init
  (BINARIES.md).
- **A sixth handler shape**: the wide handler with a word counter where
  the marked one tests bit 7, four instances of 138 bytes against the
  marked shape's 122. A tick that writes a row costs 196 cycles against
  176 and one that loops 246 against 206, measured on the kit's two
  envelope tunes; the player is 7,804 bytes against 6,934.
- **The kit has a fifteenth tune**, `envelope-counted`, whose high byte
  reaches 255 and whose two sources are counted.

### 0.4.6, 2026-09-19

<https://github.com/odipar/YMXR/releases/tag/v0.4.6>, built from the commit
tagged `v0.4.6`.

A structure reaches the mixer. The 68000 binaries are 0.4.5's bytes, and
the tools write one file differently: a counted source on `setR7` now has
the two port directions in its rows, which no structure could express
before.

- **A writer sets the port directions of a counted source on `setR7`.**
  2.1.2 names that target one whose register reads every bit of its byte,
  so a counted source may drive the mixer, and the structure's value for
  R7 is the mixer's six bits, 0 to 63: the converter reported a row above
  that, and such a tune file was writable by hand alone. Bits 7 and 6 are
  the directions of the two I/O ports, which a player writes as 1 on
  every write a row makes (1.4.2); a tick of a counted source writes the
  row whole, so rule 2(f) has the writer set them. A structure whose
  source reads 56 and 57 writes `$F8` and `$F9`.
- **A tune that spends version 5, in the tree.** `ym/whole-byte.py`
  writes five sections of 800 rows at 50 Hz, a timer driving `setR0`,
  `setR4`, `setR11` and `setR7` in turn under one melody, and
  experiments.md reads back what the sections come to. tools.md 18.6
  names it.
- **What the two cores do to a tune, measured.** Over 900 frames of
  Turrican under Hatari both write 9,589 values and 9,583 of them are the
  same value to the same register in the same order; a write lands at
  another cycle inside the frame, 24 later at the median. performance.md
  records that, the lean column of the new build, and what the raster
  monitor makes of it.
- **A relative work directory records its run.** `ym/hatari.sh` named its
  AVI under the directory it then ran inside, so a relative WORK left the
  run unrecorded and the read of the AVI reported a file that was never
  there.

### 0.4.5, 2026-09-18

<https://github.com/odipar/YMXR/releases/tag/v0.4.5>, built from the commit
tagged `v0.4.5`.

A source whose column fills its byte, and a tick that reads its row
through the program counter. Version 5 of the tune file encodes the
first; the second is a build of the player, and the tools put it under
a file unasked, so an SNDH file written by this release ticks 12 cycles
cheaper on every row it writes.

- **A source on a register that reads every bit of its byte.** `setR0`,
  `setR2`, `setR4`, `setR7`, `setR11` and `setR12` were left to a later
  version: the marker is in bit 7 of a row and those registers read
  that bit.
  A source on one of them is counted instead - bit 31 of its index entry
  marks it, every byte of a row is a value, and a tick reads R rows -
  and a file with one is version 5 (SPEC.md 3.1.6, 3.3.5). The player
  runs a fifth handler shape for it, 100 bytes an instance, whose word
  counter a start patches beside the place.
- **The kit has a fourteenth tune**, `counted`: a counted source on each
  of the six targets, rows with bit 7 set in every one of them, and a
  square on R8 beside them which the marker ends, so a player that reads
  the end of a source from the version word rather than from the index
  entry fails on it. Eighty frames and 154 ticks.
- **A tick reads its row through the program counter.** `YMXR_PCREL=1`
  builds a player whose place is a signed word displacement in the
  instruction that reads it: 96 cycles where a tick that writes a row and
  steps its place cost 108, 114 where the marker's loop cost 130 and 124
  where its stop cost 132. A square's handler and a one-row source's
  write a value the start patched into them and cost what they cost.
- **A file reads its rows that way unasked.** The tools read a file's
  last bound tune against the core's first byte: within the 32,767 bytes
  a displacement reaches they write the core that reads through the
  program counter, and further off the one that reads an address.
  `-pcrel` requires it and `-abs` puts the other core under the tunes.
  The cores are eight, one a setting of the three switches.
- **Two layouts moved** so the rows are beside the player: a bound
  tune's DTX1 tables now are before its image, and an SNDH file's
  subtunes before the images. Both are offsets the player follows rather
  than a fixed order, so no format moved.

### 0.4.4, 2026-09-18

<https://github.com/odipar/YMXR/releases/tag/v0.4.4>, built from the commit
tagged `v0.4.4`.

`setEnvelope` is a target this version encodes, and the targets of several
registers are heard as one form. The player is the size 0.4.3 has: the row
for target 20 was in `ymxr_wide` as zeros and this release fills it, so
a version 3 tune plays as it did and performance.md is as it was.

- **The envelope period is a target this version encodes.** Target 20,
  `setEnvelope`, was the one target of 14 to 24 left out: both its
  registers read eight bits, so no column of its rows had a bit to spare
  for the marker. The marker is in bit 7 of R12's column now, the
  envelope period's high byte, which leaves a source on this target a
  period of 0 to 32,767. The envelope frequency is 2,000,000 / (256 x
  envelope period), so 32,767 is one cycle in 4.19 seconds and 65,535 one
  in 8.39 seconds: the half this target leaves out is the envelope slower
  than 4.19 seconds a cycle, which a frame's R11 and R12 columns write.
  SPEC.md 2.1.3 defines the encoding and rule 2(e) the range, and
  `ConsistencyTest` recomputes the two cycles from terminology.md 1.4.
- **The kit has a thirteenth tune**, `envelope`, which reaches that target
  and the whole byte beside the marker's column: a source of two columns
  repeating to a row above 0, one that plays once and stops its timer at
  its marker with 127 in a row of its marked column, a start that changes
  the source on a running timer, and the envelope shape set from column 13
  while the period ticks. It plays 128 frames and 201 ticks on the player,
  the player's frames the reader's entries.
- **The targets of several registers are heard as one form.**
  `dist/ab/AB.PRG` plays one piece three ways, 1,536 rows at 50 Hz a
  subtune - two timers under version 3, one `setVoiceA`, one `setToneA` -
  and under Hatari the three sound the same. Of the 3,072 frames each
  record has, 3,024 are equal byte for byte across the three, and the 48
  that differ are the 48 that start a timer, where R0 moves from the
  frame's column to the first tick of the effect starting there.
  experiments.md records the run and what a record cannot reach: the ticks
  are outside it, and the ticks are where the three forms differ most.
- **A record reports the six bits of R7 alone.** SPEC.md 7.3 read "six for
  R7, whose bits 7 and 6 the player writes as 1" after "the value the
  register reads", which reads as an instruction to report those two bits
  with the six: 248 where the reference reports 56. A reader written from
  that section alone made that reading, and its first comparison failed on
  R7. The clause says which of the two a record reports, and names the
  range.
- **The task names the versions and the targets the kit reaches**, which
  it read as version 3 and targets 0 to 13 while the kit has carried a
  version 4 tune since 0.4.2.
- **One build runs at a time.** `bin/ym-to-ymxs < tune.ym | bin/ymxs-to-prg`
  starts both tools at once, and with a source newer than the last build
  both found a build owed and both ran Maven into the same
  `target/classes`. `bin/run` builds under the lock `target/.building`
  now, and an absent `target/classpath` owes a build as well.
- **A code span that wraps, and a fenced block, are quoted whole.** The
  style check read the words of a quoted message as prose: doc/tools.md
  19.2 carried the build lock's message and fired on a word inside it
  until the span was moved onto a separate line. 19.2 is rewrapped at
  the width of the document, so the document reads the check back.
- **DTX 0.11.10 and YMXS 0.4.4.** The three tools here that read YMXS JSON
  report `this is not JSON: EOF` for an empty input now, as the Go tree
  does; the parity tests read the error paths.

### 0.4.3, 2026-09-18

<https://github.com/odipar/YMXR/releases/tag/v0.4.3>, built from the commit
tagged `v0.4.3`.

The document checks are one package. Every file a tool is built from is
as 0.4.2 has it - `go/`, `68k/`, `bin/` and every document - so the player
is that release's, the eleven tools are its executables, and the ten dumps
under `ym/test` convert to the tune files it wrote.

- **`org.ymxr.doc.Documents`** reads a link that resolves, one wrap width, a
  glossary in order and the rows it is read from. Those four were written
  in each of the four repositories of the family, and the copies had
  drifted in both directions: this tree read fenced blocks and anchors
  where ST4 skipped them, and reported the line of no broken link, which
  YMXS did. The count of documents read, which says the check is awake,
  came from here. The package is carried from DTX, where it is kept, as
  `org.ymxr.style` is.
- **One drift the package exposed.** The row parser here returned two
  cells, the term and the third column, where the other three return all
  three; its two callers read `row[2]` now. The check that caught the shift
  is the one asserting it had opened more than twenty rows.
- The tools read DTX 0.11.9 and YMXS 0.4.3.

### 0.4.2, 2026-09-18

<https://github.com/odipar/YMXR/releases/tag/v0.4.2>, built from the commit
tagged `v0.4.2`.

The style check, and the LHA decoder read from YMXS rather than copied.
Every file under `68k/` matches v0.4.1, so the player is that
release's, and the ten dumps under `ym/test` convert to the tune files a
build of the tag before writes, measured.

- **The struck list is a document.** The check was a list of 104 phrases in
  a test class, matched as substrings. `org.ymxr.style` reads `STRUCK.md` -
  a section a rule of AGENTS.md, an entry a name, a pattern and the samples
  the pattern is and is not in - and runs over every document and every
  code comment. The package is carried from DTX, which wrote it, and the
  four repositories of the family run the same 370 lines. The cleft, struck
  in AGENTS.md since it was written and encoded in no list, found 30 of the
  50 lines reworded.
- **A code span is quoted material.** The check read what is between
  backticks as prose, so tools.md reported a hit on two of the messages the
  tools write, which it quotes. That line is in every copy now.
- **`Lha.java` goes.** It was 351 lines of code identical to YMXS's but for
  the class modifier, carried because the two calls it needs were
  package-private there, beside a Go tree that already imported the module
  and called the exported pair. YMXS 0.4.2 makes them public and this reads
  them.
- The tools read DTX 0.11.8 and YMXS 0.4.2.

### 0.4.1, 2026-09-17

<https://github.com/odipar/YMXR/releases/tag/v0.4.1>, built from the commit
tagged `v0.4.1`.

What a tick of a target of several registers writes, and the rig reading
one on a real MFP. Every file under `68k/` but the rig matches v0.4.0,
so the player is that release's, and the thirty files the ten dumps
under `ym/test` convert to - the tune file, the structure and the program
of each - are byte for byte 0.4.0's, measured against a build of its tag.

- **Section 8 names what 0.4.0 defines.** 8.2 left targets 14 to 127 to a
  later version and 8.3 a source of more than one column, and 0.4.0
  defined targets 14 to 24 and sources of two and three columns. 8.2 is
  targets 25 to 127, `setEnvelope` and a source of one column on the six
  registers that read every bit of their value; 8.3 is more than three
  columns, values wider than a byte, and RR above R.
- **5.1 was the hole that made**: its steps wrote the register of the
  target, and a target of several has no one register. A tick writes a
  column at a time in column order, the column the marker is in last,
  so the marker is the last byte written and a player reads it there. 1.8.2,
  1.8.3 and 4.3 step 3 read the registers of the kept target.
- **The order is the player's**, which YMXS 0.4.1 defines: 3.1.1's table
  read "registers, in the order it writes them", and the sound depends on
  two of those orderings alone. The marker-last rule satisfies both, since
  a tone and a voice name their coarse nibble for the marker and a buzzer
  names its shape. The tools read YMXS 0.4.1.
- **The rig reads a tick of several registers on a real MFP.** Its trace
  path placed a chip write by the handler whose range its PC fell in, and
  the two handlers of several registers were in none of them, so their
  writes were a tick of no effect: a run reported effect 0 ticking 0 times
  where the rates said 20,483. A tick of C registers is C writes of the
  trace besides, and the loop read one write a tick. A run that names no
  tune plays the conformance kit's `voices` after the fixtures, since no
  dump converts to a target of several registers: 2,000 frames and 36,675
  ticks on Hatari's MFP.

### 0.4.0, 2026-09-17

<https://github.com/odipar/YMXR/releases/tag/v0.4.0>, built from the commit
tagged `v0.4.0`.

A target that writes several registers, and the source of several columns
it runs. Every tune the tools converted before this is the file it was:
the version a writer writes is the lower of the two the tune reads under,
so the tune file of each of the ten dumps under `ym/test` is byte for byte
0.3.27's, measured against a build of its tag, and a player of version 3
reads it. The structure of each differs in its version word alone, which
YMXS 0.4.0 writes as 4. The SNDH file of each is 3,260 bytes longer: 2,212
of core, 4,736 bytes going to 6,948, and 1,048 of workspace. The program
stub is at 1,794 bytes.

- **Targets 14 to 24** (SPEC.md 2.1): `setToneA/B/C` writes R0 R1, R2 R3,
  R4 R5; `setVoiceA/B/C` those and the voice's volume; `setBuzzer` R11 R12
  R13; `setNoiseA/B/C` the noise period and one voice's volume. An effect
  runs a voice's period and its volume on one timer where it needed two.
  `setEnvelope` writes two registers of eight bits, so a source for it has
  no bit to spare for the marker and this version encodes none (2.1.3).
- **The marker is in the column the target names** (3.2.1), whose
  register reads seven bits or fewer: the coarse nibble of a tone or a
  voice, the envelope shape of a buzzer, the noise period of a noise. So a
  source runs on R0, which no source of version 3 could.
- **A tune file is version 3 or 4, and a writer writes the lower one**
  (3.3.5). The rule runs through the multi file and the bound tune, and
  the core's descriptor field at 18 is the highest bound tune version it
  reads (BINARIES.md 2), which the binder reads against the version it
  binds at.
- **A tune of version 3 costs the player what it cost before.** Two
  handlers an effect beside the three it had, and three branches that
  are elsewhere in a tune with a source of several columns, each a byte
  init writes. `-cycles` reads every figure of performance.md back
  unchanged. A tick of two registers is 244 cycles with the interrupt's
  entry and its rte and one of three is 328, against 176 for one. The
  player is 6,264 bytes where it was 4,052, and the workspace 2,120 where
  it was 1,072.
- **The conformance kit has a twelfth tune**, `voices`: one kind of target
  an effect, with the marker in a different column under each, so a reader
  that reads column 0 alone reports the wrong rows for three of the four.
  The kit reads 12 tunes and 18,444 entries, and the exercise plays 11.
- The tools read YMXS 0.4.0, whose structure this encodes: a start is a
  shape a width, pairing a target with the source of the values a row it
  reads.

### 0.3.27, 2026-09-17

<https://github.com/odipar/YMXR/releases/tag/v0.3.27>, built from the commit
tagged `v0.3.27`.

What a reader reports of a file written wrong. Every file under `68k/`
matches v0.3.26, so the player is that release's and the forty
files the ten dumps under `ym/test` convert to are byte for byte 0.3.26's,
measured against a build of its tag.

- **SPEC.md 8.1 is defined at 3.3.4 and goes.** The table of conditions
  gains a row for a table or a source that begins or ends outside the file,
  one for a table of a DTX variant other than 2, and one for a table other
  than 30 columns of one byte. A reader reports the first condition
  present, in the order of the table, and reads no further field; a name
  offset other than 16 + 4S is a field a reader follows (3.3.2).
- **The two trees read a file written wrong the same way.** The Java tree
  copied the bytes through the offsets before any check, so a file cut
  short ended in the exception the copy threw where the Go tree reported
  its line, which tools.md 19.5 carried as a difference between them; the
  row goes with the clause. Both trees read the table's variant and shape
  besides, which neither read before: a DTX1 table or a table of 29 columns
  was read as a tune.
- Section 8 says what a missing number means, since the numbers of the
  rest are: 8.1 is defined at 3.3.4 and 8.6 at 4.2.1 and 5.2.1.

### 0.3.26, 2026-09-17

<https://github.com/odipar/YMXR/releases/tag/v0.3.26>, built from the commit
tagged `v0.3.26`.

The place before the first start on a timer, and two measurements read
again. The player grew six bytes at init, so the SNDH file and the program
of every dump are six bytes longer than 0.3.25's and the tune file and the
structure of every dump are byte for byte that release's, measured against
a build of its tag.

- **The place of a timer before its first start is row 0 (SPEC.md 4.1
  step 4)**, which closes half of 8.4. The player computed a wild pointer
  there: the place a start that moves no place writes is the new source's
  first row plus the place less the source's first row, and before any
  start those two are the parked marker and 0. Init writes the parked
  marker into the kept first row of every effect, the six bytes, and the
  two cancel. 8.4 keeps its other half, the row a tick reads where the
  place is outside the rows of the source connected, which rule 3(a)
  keeps a tune clear of.
- **The rig writes that tune itself**, through YMXS's form and
  `ymxs-to-ymxr`: no conversion of a dump writes a start that moves no
  place with no start before it, and the tune fails on the player as
  0.3.25 has it.
- **`-refill` reads the advance's parts off the pass `-cycles` counts**,
  where the two walked every frame of every fixture separately: 2:30 for
  both against 2:26 for the call's figures alone (tools.md 17.1).
- **performance.md's Against YMX table is measured again** by the method
  the section describes, `ym/cost.sh` at `VBLS=2300`: YMXR reads 1,990 and
  1,651 cycles a call on average against 1,995 and 1,655, and 4,296 and
  4,692 at most against 4,464 and 5,056. At their worst YMXR is 10 per cent
  over YMX on Turrican - world 4-3 where the sentence read 18, and the
  section says which release each row is.

### 0.3.25, 2026-09-17

<https://github.com/odipar/YMXR/releases/tag/v0.3.25>, built from the commit
tagged `v0.3.25`.

SPEC.md 8.6 closed, and the play call's figures measured again. The player
grew four bytes at init, so the SNDH file and the program of every dump are
four bytes longer than 0.3.24's and the tune file and the structure of every
dump are byte for byte that release's, measured against a build of its tag.

- **Where a tick falls in a frame is defined (SPEC.md 4.2.1)**: between any
  two operations of a frame, with three that run whole against a tick - the
  two bytes of a register write, the write of the target, the place and the
  loop row at a start, and the write of a select. The rig asserts it rather
  than assuming it: it stops a play call at the head of each effect's step
  and after the last of them, on a row that moves what that effect's tick
  writes, and reads the tick against the model stepped that far.
- **A tick of a timer no row has started is defined (SPEC.md 5.2.1)**: it
  writes 0 to `$FFFF8800`, `$80` to `$FFFF8802` and stops the timer. The
  player wrote R8 there, the register the assembler left in the handler's
  immediate, which silenced voice A; init parks it at R0, the register of
  the target 4.1 step 4 keeps, for the four bytes.
- **performance.md's two tables are measured again.** Three DTX releases
  have gone under them since they were last read, each carrying the ST4
  decoder the advance calls: the call is 0 to 6 cycles cheaper on average
  and its costliest frame up to 304, and Turrican - world 4-3's heaviest
  refill fell from 4,130 to 3,826. plan.md's ranges, the advance's share,
  the tick savings' calls and the budget's margin follow the tables.
- **The advance's parts are measured rather than carried.** A refill spends
  450 cycles outside the decoder, and 412 where a column fits the ring; one
  that parses no operation adds 334 inside it on every tune; an operation
  costs 199 to 271 to parse by a fit over every refill, where the paragraph
  read 285 to 342. `test_ymxr.py -refill` measures these and reads the
  sentences carrying them back, as `-cycles` reads the tables back
  (tools.md 17.1).

### 0.3.24, 2026-09-17

<https://github.com/odipar/YMXR/releases/tag/v0.3.24>, built from the commit
tagged `v0.3.24`.

A rig that presses the program's keys. Every file under `src/main`, `go/`
and `68k/` matches v0.3.23, so the tools and the player are that
release's and the forty files the ten dumps under `ym/test` convert to are
byte for byte 0.3.23's.

- **`ym/keys.py` presses the keys BINARIES.md 4.6 step 4 defines**, which
  no check pressed before: the correction to `ym/play.sh` in 0.3.21 was
  read out of `68k/YMXR_prg.S` rather than run. The rig writes a program of
  twelve subtunes, each writing the number it is to R0, starts Hatari with
  a command fifo and a trace of the chip writes, and presses keys through
  it. RIGHT and DOWN step on, LEFT and UP step back, both wrap, two digits
  typed inside the pause reach subtune 12, and a digit no second can grow
  starts at once.
- The trace says which subtune plays, so each check waits for the chip
  rather than for a sleep, and Hatari ends the run itself at a VBL count
  with `--fast-boot` on: eleven seconds a run, with no dialog to answer and
  no emulator left behind. tools.md 17.2 defines it.

### 0.3.23, 2026-09-17

<https://github.com/odipar/YMXR/releases/tag/v0.3.23>, built from the commit
tagged `v0.3.23`.

YMXS 0.3.6 in the pom and in `go.mod`, so both libraries under this one are
their newest release: DTX 0.11.7 and YMXS 0.3.6, and ST4 go/v0.1.7 beneath
DTX.

**No byte of this release differs from 0.3.22's.** YMXS 0.3.6 moved a check
and no code, so the forty files the ten dumps under `ym/test` convert to, a
tune file, a structure, an SNDH file and a program each, are byte for byte
0.3.22's, measured against a build of that tag.

### 0.3.22, 2026-09-17

<https://github.com/odipar/YMXR/releases/tag/v0.3.22>, built from the commit
tagged `v0.3.22`.

DTX 0.11.7 in the pom and in `go.mod`, and a check that reads a citation
written through a link.

**No byte of this release differs from 0.3.21's.** DTX 0.11.7 has ST4 0.1.7
in it, whose packer is 0.1.6's, so the forty files the ten dumps under
`ym/test` convert to are byte for byte 0.3.21's, measured against a build
of that tag.

- `everyClauseCitedInAnotherDocumentIsDefined` read `tools.md 15` and passed
  over `[tools.md](tools.md) 15`, the form SPEC.md's Roles paragraph writes,
  so the clause a reader follows from there was read by no check. The
  closing bracket is part of the pattern now: 153 citations are read where
  140 were.
- The chain names a release at every link: ST4 go/v0.1.7, DTX 0.11.7, this.

### 0.3.21, 2026-09-17

<https://github.com/odipar/YMXR/releases/tag/v0.3.21>, built from the commit
tagged `v0.3.21`.

DTX 0.11.6 in the pom and in `go.mod`, for the ST4 packer that writes a
copy the offsets cannot reach as literals, and two play scripts that say
what the program does with a set of more than nine tunes.

**No byte of this release differs from 0.3.20's.** The forty files the ten
dumps under `ym/test` convert to, a tune file, a structure, an SNDH file
and a program each, are byte for byte 0.3.20's, measured against a build
of that tag.

- **The chain each link names a release again**: ST4 go/v0.1.6, DTX
  0.11.6, this. ST4 0.1.6 fixes a packer that read one call three ways: a
  copy whose source lay further back than an offset reaches ended the Go
  and C# packers and passed the Java one, which writes a container the
  format cannot express. It needs a literal stream of more than 32,512
  bytes behind the copy, which no tune of this repository reaches, so no
  table here packs differently.
- **The program picks a subtune past nine, and the scripts say so.**
  `ym/play.sh` wrote `N tunes, and the program's keys reach subtune 9`
  past nine tunes, and both play scripts said a tenth tune and past it
  play only under a host that selects a subtune by number. The stub
  selects them itself: a typed number is ten times itself plus the figure
  (BINARIES.md 4.6), and the arrow keys walk the set. The warning is gone
  and tools.md 16.1 cites 13.1 for what the program does.

### 0.3.20, 2026-09-16

<https://github.com/odipar/YMXR/releases/tag/v0.3.20>, built from the commit
tagged `v0.3.20`.

YMXS 0.3.5 in the pom and in `go.mod`, a script that writes a set of dumps
as one program, and the documents read back against the tree.

**No byte of this release differs from 0.3.19's.** YMXS 0.3.5 is 0.3.4's
code, and every file under `src/main`, `go/` and `68k/` matches
v0.3.19: the forty files the ten dumps under `ym/test` convert to, a tune
file, a structure, an SNDH file and a program each, are byte for byte
0.3.19's.

- **`bin/ymxr-set tune.ym [more.ym ...]` writes a set of dumps as one
  program on standard output** (tools.md 16.6): each dump converted, the
  tune files into one multi file, an SNDH file around them, and the program
  stub in front of that. It runs the Go tools, built with `go build` into
  `target/go` where one is older than a source of the tree, and every option
  of the four tools reaches the tool it belongs to, the program's row count
  under `-rowsN` since `-rRR` spells the converter's repeat row.
  `ParityTest` requires the program the same four calls write through the
  Java tools, byte for byte.
- **Two checks read a pointer and a figure back.** Every clause one document
  cites in another is one that document defines, and the releases the
  documents name are the ones the two trees require. Both failed on the text
  as it was: tools.md cited ymxs.md 1, 3, 3.4, 3.6 and 5 of a numbering
  that document never had, and tools.md 19.2 and 19.3 and requirements.md R1
  named DTX 0.10.1 and YMXS 0.3.2 while the build required 0.11.5 and 0.3.4.
- **experiments.md carried its crossover section twice**, the older copy
  left behind by the rewrite that replaced it, its table header broken.
- **performance.md read a frame procedure of 588 to 1,203 cycles**, a player
  of nine steps ago, beside the tested 510 to 1,092 above it, and put a
  practical ceiling of 25,600 ticks a second in terminology.md, which the
  specification rewrite dropped from it.
- **The house style, where no test reads it**: the cleft in terminology.md
  2.5 and two documents besides, one verdict, one sweep, and six negations
  where the operation has a name. AGENTS.md logs each strike, and
  `flatters`, `however many` and `nowhere` join the ban list.

### 0.3.19, 2026-09-16

<https://github.com/odipar/YMXR/releases/tag/v0.3.19>, built from the commit
tagged `v0.3.19`.

DTX 0.11.5, in the pom and in `go.mod`, so the ST4 under this tune comes
from ST4 go/v0.1.5 rather than from a commit no release had reached.

**No byte of this release differs from 0.3.18's.** DTX 0.11.5 is 0.11.4's
bytes, so a tune file, an SNDH and a program read as 0.3.18 wrote them. The
chain reads end to end now, each link naming a release: ST4 go/v0.1.5, DTX
0.11.5, this.

### 0.3.18, 2026-09-16

<https://github.com/odipar/YMXR/releases/tag/v0.3.18>, built from the commit
tagged `v0.3.18`.

DTX 0.11.4, in the pom and in `go.mod`, for the ST4 decoder that enters on
an instruction rather than on a branch. A tune file is the bytes 0.3.17
wrote; a bound tune is twelve bytes smaller.

- Over the ten dumps under `ym/test`, `ym-to-ymxr` and `ym-to-ymxs` write
  every one of their twenty files byte for byte as 0.3.17 did. The format
  is unchanged: the tune file's version is 3 and the bound tune's is 3.
- `ymxs-to-sndh` and `ymxs-to-prg` bind DTX's reader into the program, and
  that reader lost twelve bytes, so all twenty of their files move: 428,200
  bytes of SNDH over the ten becomes 428,080, and 446,664 of program
  446,544.
- The reader also runs a shorter init: three columns at `k` of 1 cost 7,700
  cycles where they cost 7,844. A frame is unchanged, an advance landing
  within a few cycles either way.

### 0.3.17, 2026-09-16

<https://github.com/odipar/YMXR/releases/tag/v0.3.17>, built from the commit
tagged `v0.3.17`.

DTX 0.11.3, in the pom and in `go.mod`, for the ST4 whose search aims two
moves. A dump converts to the same bytes as under 0.3.16: over the ten
dumps under `ym/test` through `ym-to-ymxr`, `ym-to-ymxs`, `ymxs-to-sndh`
and `ymxs-to-prg`, every one of the forty files is byte for byte 0.3.16's.
The format is unchanged.

- ST4's copies search gained a move that grows the dictionary where a copy
  reads from, and one that fills the gap between a literal run and the one
  after it. A column packed with a search of a second writes 1.20 per cent
  fewer bytes, and of three seconds 2.77.
- The converters here pack without seconds, so a tune weighs what
  it weighed. The gain is for a caller that spends the seconds.

### 0.3.16, 2026-09-16

<https://github.com/odipar/YMXR/releases/tag/v0.3.16>, built from the commit
tagged `v0.3.16`.

DTX 0.11.2, in the pom and in `go.mod`, for the ST4 whose search reads what
its moves save. A dump converts to the same bytes as under 0.3.15: over the
ten dumps under `ym/test` through `ym-to-ymxr`, `ym-to-ymxs`,
`ymxs-to-sndh` and `ymxs-to-prg`, every one of the forty files is byte for
byte 0.3.15's. The format is unchanged.

- ST4 weighted its search's odds by what each move saved: extending a
  literal run saves bits where freeing one at random is the walk the
  annealing makes. A column packed with a search of a second writes 0.51
  per cent fewer bytes, and of three seconds 1.3 per cent.
- A column packed without a search is the bytes it was, which is why every
  file of the ten dumps reads the same.
- `github.com/odipar/st4/go` is at v0.1.3 in `go.mod`, which is DTX's
  requirement reaching this module through it.

### 0.3.15, 2026-09-16

<https://github.com/odipar/YMXR/releases/tag/v0.3.15>, built from the commit
tagged `v0.3.15`.

DTX 0.11.1, in the pom and in `go.mod`, for the ST4 that packs faster. A
dump converts to the same bytes as under 0.3.14: over the ten dumps under
`ym/test` through `ym-to-ymxr`, `ym-to-ymxs`, `ymxs-to-sndh` and
`ymxs-to-prg`, every one of the forty files is byte for byte 0.3.14's. The
format is unchanged.

- ST4's literal channel reads its least in one step where it read a
  min-tree in a logarithm, so a search of a packed column fits a fifth more
  steps in a second at a small ring.
- `github.com/odipar/st4/go` is at v0.1.2 in `go.mod`, which is DTX's
  requirement reaching this module through it.

### 0.3.14, 2026-09-15

<https://github.com/odipar/YMXR/releases/tag/v0.3.14>, built from the commit
tagged `v0.3.14`.

The libraries under this one move: DTX 0.11.0 and YMXS 0.3.4, and the Go
module with them. A dump converts to the same bytes as under 0.3.13: over
the ten dumps under `ym/test` through `ym-to-ymxr`, `ym-to-ymxs`,
`ymxs-to-sndh` and `ymxs-to-prg`, every one of the forty files is byte for
byte 0.3.13's, and the conformance kit and the parity tests read the same.
The format is unchanged.

- **DTX 0.11.0** reads ST4 as a module in its Go tree, and its other two
  copy the ST4 that collects its node pool. Packing a column with
  copies costs a fifth of the memory it did, and the Java tools pack a
  48 KB file at `-Xmx1g` where they needed 12 GB.
- **YMXS 0.3.4** is its documents alone, so a tune file reads as it did.
- `github.com/odipar/st4/go` is in `go.mod` as an indirect requirement
  now, which is DTX's dependency reaching this module through it.

### 0.3.13, 2026-09-15

<https://github.com/odipar/YMXR/releases/tag/v0.3.13>, built from the commit
tagged `v0.3.13`.

Two tools come out, and one fault is reported rather than written. A dump
converts to the same bytes as under 0.3.12: over the ten dumps under
`ym/test` through `ym-to-ymxr`, `ym-to-ymxs`, `ymxs-to-sndh`, `ymxs-to-prg`,
`ymxr-bind`, `ymxr-sndh` and `ymxr-prg`, over the eleven tunes of the
conformance kit through `ymxr-trace`, and over sets of 2, 3, 5 and 10
through `ymxr-multi` and `ymxr-sndh`, every file is byte for byte 0.3.12's,
and every report on standard error reads the same. The format is unchanged,
YMXS 0.3.2 and DTX 0.10.1 with it.

- **`ymx-to-ymxr` and `ymx-to-ymxs` come out, leaving eleven tools.** YMX is
  a design document now, and the format, the player and the tools it had are
  in that repository's history. A tune packed by those tools reaches this
  player through 0.3.12, the last release that reads a `.ymx` file. These go
  with the two: the `.ymx` reader under each, the Go module
  `github.com/odipar/ymx/go`, `ym/parity.py`, `ymx/` and its four `.ymx`
  files, `ym/convert.py pairs`, and `YMX_DUMP`, `YMX_REPO`, `YMX_BIN` and
  `YMX_PAIRS`. tools.md loses section 7, so every section after it moves
  down one and every citation moves with it.
- **A frame rate above 65,535 is an error.** The frame rate is a word at
  offset 6 (BINARIES.md 1) and a YMXS rate reaches 2,147,483,647 (YMXS,
  SPEC.md 1.3), and the write was unbounded: a tune at 70,000 Hz was written
  at 4,464 Hz and the tool exited 0. Both trees name the rate and the bound
  and exit 1. The Java tree ended in a stack trace where the Go tree wrote
  one line; both write one line now.
- **Subtune 1 of a set begins on an even address.** Every bound tune of a set
  does (BINARIES.md 5.1), and the first was left at the byte after the last
  image, odd where that image's length is odd. The sets measured above are
  unchanged; a set whose first image is an odd length differs from 0.3.12's.
- README.md, LICENSE and the documents under `doc/` were rewritten against
  the code, and README.md, LICENSE and glossary.md name YMX as the family
  this repository belongs to. Documentation only.

### 0.3.12, 2026-09-13

<https://github.com/odipar/YMXR/releases/tag/v0.3.12>, built from the commit
tagged `v0.3.12`.

The converters changed; the player did not. A dump converts to the same
bytes as under 0.3.11 unless its loop is an odd number of frames and
shorter than 64; such a dump converts to a slightly larger file that plays
as the dump does. Every file reads under 0.3.11, since the format is
unchanged. YMXS 0.3.2 and DTX 0.10.1 are unchanged.

- **A short loop of odd length is written twice instead of padded.**
  0.3.11 made every table an even number of rows by adding a silent row,
  and where the loop was an odd number of rows that row landed inside the
  loop: a silent frame on every pass. Over the 543 dumps of the corpus
  that is 137 tunes. For 13 of them the loop is one row, a sustained
  ending, where the frame changes what is heard by no amount; for 121 the
  loop is 95 rows or more, where one frame is under one per cent of a
  pass; but for three the loop is short and moves every row (Masterblazer
  7, a tone slide over 7 rows; A Prehistoric Tale 6, a vibrato over 9;
  Crapman game over, an arpeggio over 17), and the frame slowed the figure
  by 14, 11 and 6 per cent on every pass. Now a loop of fewer than 64 rows
  is written again in full instead, so the tune plays as the dump does; a
  loop of 64 rows or more, and a tune that plays once, still gets the
  silent row at the end. Sixteen corpus tunes change, and the second copy
  packs as a match: 0 to 60 bytes more on the tunes measured. The rule is
  SPEC.md 6, rule 6, with the bound and its reason; the converter's report
  names what it did, as in `padded: the loop's 7 rows written twice, so
  the table packs at unit 2`.
- **The conformance kit changed in one tune.** `turrican-2` has a one-row
  loop, now written twice, so its bytes, its `.rows` file and the manifest
  differ. The other ten tunes are as in 0.3.11.
- experiments.md has the corpus scan behind the change, "Where a padded
  tune's added frame lands". Documentation only.

### 0.3.11, 2026-09-13

<https://github.com/odipar/YMXR/releases/tag/v0.3.11>, built from the commit
tagged `v0.3.11`.

The converters changed; the player did not. A dump with an even number of
frames and an even loop frame converts to the same bytes as under 0.3.10.
A dump where either is odd converts to a slightly larger file that costs
the player less to decode. Every file reads under 0.3.10, since the format
is unchanged. YMXS 0.3.2 and DTX 0.10.1 are unchanged.

- **Tunes with an odd frame count or an odd loop frame are padded.** DTX
  packs a tune in units of two bytes, which needs an even row count and an
  even loop row. A tune without them was packed in units of one byte
  instead, and the player then decoded twice as many units a frame. Now
  the converter adds a silent row: at the loop row where that is odd, then
  at the end where the count is odd. A silent row sets no register and
  leaves the timer effects running, so the tune plays one extra frame
  there; the converter reports each row it adds. This is rule 6 in SPEC.md
  section 6, and `-k1` still packs in units of one byte and adds no row.
  148 of the 543 dumps in the corpus have an odd frame count.
- **What it saves.** Five of the ten test tunes were affected. Measured on
  the rig, their play call costs a seventh to a sixth less on average and
  a tenth to more than a third less in the costliest frame. The worst
  frame over all ten tunes is now 5,144 cycles, down from 6,358, against
  the budget of 6,656. The files grow by the alignment: the three affected
  tunes in the conformance kit grew 0.9, 2.4 and 5.3 per cent.
- **Multi-tune programs with mixed tunes shrink.** A set of subtunes shares
  one DTX image per unit, so a set with both kinds of tune needed two
  images; now every tune packs at unit 2 and a set needs one. On the
  twenty-tune set measured in experiments.md the second image was 1,492
  bytes.
- **The conformance kit is regenerated.** Three of its eleven tunes,
  `turrican-2`, `synergy` and `fine-zero`, had an odd row count or loop
  row, so their bytes, their `.rows` files and the manifest differ. A
  reader that passed the 0.3.10 kit passes this one, since the format did
  not change.
- **performance.md is measured again.** Five of its ten tunes had been
  measured at units of one byte. The tables now show both, and the
  comparison with YMX 0.10.1 is a run of today's player: an eighth and a
  seventh less on average than YMX on the two tunes compared.
- The release notes for 0.3.8 to 0.3.10, experiments.md and plan.md were
  rewritten in plain language. Documentation only.

### 0.3.10, 2026-09-13

<https://github.com/odipar/YMXR/releases/tag/v0.3.10>, built from the commit
tagged `v0.3.10`.

The player changed; the tools around it did not. A tune file converts to
the same bytes as under 0.3.9 and reads under 0.3.9. A bound tune and a
program contain the new player, so those differ. YMXS 0.3.2 and DTX 0.10.1
are unchanged.

- **Switching subtunes could change how the next one sounded.** In a
  multi-tune program every subtune shares one copy of the player, and
  starting a subtune patches that copy for the effects it uses. Three of
  those patches were applied in one direction only: set for a subtune that
  needed them, never cleared for one that did not. So a subtune could
  inherit code from the one played before it. The most audible case: after
  a subtune that used one timer effect alone, a subtune using that same
  effect together with another lost the interrupt-level drop that lets the
  two timers interleave, which changes the timing of SID voices. Every one
  of these patches is now rewritten at every start, whether the subtune
  needs it or not.
- The four player cores grew by 8 to 16 bytes each: plain 4,726, monitor
  5,216, lean 4,492, lean monitor 4,982.
- The test rig now checks this directly. It starts every test tune on a
  fresh player, and again after every other tune, and requires the
  player's code to be identical both ways. Ninety ordered pairs pass on
  both cores, and removing one of the fixes makes the check fail at the
  exact byte.
- `ym/convert.py pairs` printed "YMX 0.7" for files that are 0.9; it now
  reads the version from the files. This is a script in the repository,
  not part of the release zips.

### 0.3.9, 2026-09-13

<https://github.com/odipar/YMXR/releases/tag/v0.3.9>, built from the commit
tagged `v0.3.9`.

Only the program stub changed. The player cores are byte-identical to
0.3.8, so a tune file and a bound tune convert to the same bytes as
before. YMXS 0.3.2 and DTX 0.10.1 are unchanged.

- **A program with more than eighteen subtunes scrolled its list off the
  top of the screen.** The list printed one line per subtune under a
  five-line header, so twenty-five subtunes needed thirty rows on a
  twenty-five-row screen. The list is now laid out in columns: at most
  eighteen entries per column, as many columns as needed (twenty-five
  subtunes in two, ninety-nine in six), numbered down each column.
  Eighteen or fewer subtunes print exactly as before.
- On a 40-column screen, names are cut to thirteen characters so that
  everything fits; on 80 columns they fit in full. Every subtune stays
  numbered and selectable either way.
- The stub is 1,794 bytes, up from 1,674.

### 0.3.8, 2026-09-13

<https://github.com/odipar/YMXR/releases/tag/v0.3.8>, built from the commit
tagged `v0.3.8`.

Two changes to what the tools write, and one to the player. YMXS 0.3.2 and
DTX 0.10.1 are unchanged. A tune file written by 0.3.8 is not
byte-identical to one from 0.3.7, because it now records the tune's name;
0.3.7 tools read such a file without trouble, since the name is in a
field they skip.

- **A subtune could sound different depending on which subtune played
  before it.** Stopping a tune silenced the three volume registers but
  left every other chip register - tone, noise, mixer, envelope - as the
  tune had set them. A tune that does not set one of those on its first
  row then inherited the previous tune's value. The envelope shape was the
  worst case, because writing it restarts the envelope: Turrican world 4-3
  does not set it until row 161, and DBA 5 not until row 774. Stopping a
  tune now resets every register and switches every channel off in the
  mixer. Verified under Hatari: Turrican world 4-3 plays identically after
  Deeper and after Synergy Credits.
- The timers were checked and were not at fault; they are unchanged.
- **The tune file now records the tune's name.** Two header bytes that
  were always zero, and that no reader looked at, now point at a name
  string in UTF-8 of at most 255 bytes. `ym-to-ymxr` fills it from the YM
  dump's song name and `ymxs-to-ymxr` from the YMXS title; `ymx-to-ymxr`
  leaves it empty, because a `.ymx` dump has no name. `ymxr-multi` now
  names each subtune from `-nNAME` where one names it, otherwise from this
  field, otherwise from the filename, so a multi-tune program built from a
  directory of dumps shows real titles instead of filenames.
- The conformance kit was regenerated for this: each fixture built from a
  dump grew by its name, and `four-timers`, built without a dump, is
  unchanged.
- **The program now clears the screen every time it starts.** It used to
  do so only when the raster monitor was included, so a normal program
  drew its banner over the desktop's leftover pixels. Flag bit 0 of the
  stub descriptor is now always zero. The stub shrank to 1,674 bytes from
  1,682.
- Measured and documented in experiments.md, with the defaults unchanged:
  packing one tune with a 120-byte ring and `-copies` cuts its memory use
  by 36 to 43 percent, but a set of about six or more tunes ends up
  larger, because a multi-tune program allocates one shared workspace and
  pays the larger file once per tune.

### 0.3.7, 2026-09-13

<https://github.com/odipar/YMXR/releases/tag/v0.3.7>, built from the commit
tagged `v0.3.7`.

The tune data structure is YMXS 0.3.2 and the table format is DTX 0.10.1.
The 68000 sources are unchanged since 0.3.6, so the five binaries are the
same bytes, the tune file is version 3 and the bound tune is version 3,
and a dump converts to the file 0.3.6 wrote, byte for byte.

- **A structure with two sources under one name reads here.** YMXS 0.3.1
  made them an error of the form and 0.3.2 took the rule off: an effect
  names its source by the number of the table it is in, so a name
  tells one from another in no form. A tune the tools of 0.3.6 rejected
  converts here.
- DTX 0.10.1 is the table format: its module is fetched by its import
  path, its twenty-two images are committed with it, and its rig reaches
  its tools again. No class, image or packaged byte of it moves, which
  `ConformanceTest` reads back: the eleven tunes of the kit are the bytes
  they were.

### 0.3.6, 2026-09-13

<https://github.com/odipar/YMXR/releases/tag/v0.3.6>, built from the commit
tagged `v0.3.6`.

The program a tool writes lists its subtunes, walks them and plays on to
the next. The player and the four cores are unchanged, so a tune file and
a bound tune read as 0.3.5 wrote them, both version 3, and the program stub
is 1,682 bytes against 836.

- **The set is on the screen, one subtune a line**: its number and the
  name the SNDH file's `!#SN` tag names it by, which `ymxs-to-sndh` writes
  from the tunes' titles. A file of one subtune has no such tag and its
  title is the name, read at a fixed place since `TITL` opens the tag
  block. The list writes a name whole.
- **A line says which subtune plays**, written over the line before it, so
  the list stays where it is. `Getrez` sets what the screen leaves a name:
  23 columns in low resolution and 63 in the other two.
- **The arrows walk the set**, left or up back and right or down on,
  wrapping at each end, so a set of any size is reached.
- **A number typed reaches past the ninth.** A digit joins the number
  before it, and half a second after the last digit it reaches the set: 1
  then 3 is 13, and 1 alone is 1. A digit that would put the number past
  the set starts it again at that digit, and a number no second digit can
  grow starts its subtune as the key is read.
- **A tune that ends starts the next one.** Bit 1 of the core's state byte
  marks a tune that has played its last row and repeats to no row, and the
  last ends at the first. A tune that repeats plays on, and a set of one
  has no next, so its tune goes quiet where it ends as 0.3.5 has it.

Driven under Hatari through its command fifo: the arrows read 02, 03, 04,
03, 02, 01, 02 and wrap both ways; 1 then 3 reads 13 and 1 then 0 reads
10; 4 alone reads 4 with no wait and 1 alone reads 1 once the pause runs
out; and three tunes that each play once read 01, 02, 03 three times over
with no key pressed.

### 0.3.5, 2026-09-13

<https://github.com/odipar/YMXR/releases/tag/v0.3.5>, built from the commit
tagged `v0.3.5`.

A conversion writes fewer bytes, and a player writes fewer MFP registers.
The 68000 sources are unchanged since 0.3.3, so the five binaries are the
same bytes, and the tune file is version 3 and the bound tune is version
3, as 0.3.0 set them. A file this release writes plays under 0.3.0 to
0.3.4 and a file those wrote plays here: the reading does not move, and
`doc/conformance/tunes/synergy.ymxr` is 7,596 bytes against 7,920 with
its reference record the same bytes.

- **A start on a running timer keeps the rate it finds.** A start wrote
  the control and count columns on every row, where a retune writes them
  only where they moved, so a row handing a running timer a second source
  at the rate it counts wrote that rate again and the player wrote two MFP
  registers it need not. SPEC.md 1.8 defines the reading, and now in as
  many words: a running timer runs at the rate the two columns set, or at
  the rate it already counts where the row sets neither.
- The encoder leaves the two columns 0 where no reset is asked, the select
  and the count are the ones in force, and the timer is known to be
  counting. A source that plays once clears that last, since it stops the
  timer at its marker and no row says when.
- A `.ymx` conversion is where it tells: YMX's `HOLD` that repatches a
  toggle's volume becomes a start of exactly that shape, and 58 to 92 per
  cent of the starts across the files with a dump beside them are one.

Measured over three `.ymx` tunes, a minute of each under Hatari against
the program YMX writes of the same file:

| | the rate columns | the packed table | MFP writes |
|---|---|---|---|
| Deeper | -6.7% | -2.6% | 6,536 to 3,634 |
| DitherDance | -35.3% | -14.3% | 5,352 to 1,472 |
| low | -12.4% | -4.7% | 7,118 to 2,792 |

Where this tree wrote 1.4 to 3.0 times YMX's timer traffic it writes less:
3,634 against 4,778, 1,472 against 1,800, 2,792 against 3,760. No frame
differs on a register no effect drives, the envelope restarts the rows ask
for are the same count both ways, and the end-of-interrupt counts move by
less than a tenth of a per cent.

### 0.3.4, 2026-09-12

<https://github.com/odipar/YMXR/releases/tag/v0.3.4>, built from the commit
tagged `v0.3.4`.

Every tool that reads a structure reads it the way `ymxs-check` does. The
68000 sources are unchanged since 0.3.3, so the five binaries are the same
bytes, the tune file is version 3 and the bound tune is version 3, and
`ym-to-ymxr` writes the file 0.3.3 wrote, byte for byte.

**The tune data structure is YMXS 0.3.1**, which puts the warnings of its
SPEC.md 6 where its errors already were. `Ymxs.read` and `flags.Read`
call them, which is the one place each tree reads a structure, so
`ymxs-to-ymxr`, `ymxs-to-sndh` and `ymxs-to-prg` name a fault a writer left
in rather than converting in silence. `-silent` does not quiet a warning:
that flag is about what a tool reports of its work, and a warning reports what
the tune gets wrong.

What YMXS 0.3.1 reads that 0.3.0 did not:

- rule 1's warnings as one line a run, where a run of two hundred rows was
  two hundred warnings
- rule 2, at the row a second timer starts on a register another runs on
- rule 1 at the wrap, where an effect running after the last row runs on
  into the row the tune repeats to
- a new rule 6: a `Stop` of a timer the tune has not started, with the row
  it repeats to excepted
- a rate no 68000 services, as an error: past 125,000 ticks a second a
  68000 at 8 MHz spends every cycle it has entering interrupts and leaving
  them
- a source no row starts, and two sources under one name, as errors of the
  form
- a JSON number past what an int reads, rejected in both trees

The rules are silent over `ym/test` through `ymxs-to-prg` and over the four
files under `ymx/test` through `ymxs-to-ymxr`, and over the 543 tunes of
the corpus in YMXS.

### 0.3.3, 2026-09-12

<https://github.com/odipar/YMXR/releases/tag/v0.3.3>, built from the commit
tagged `v0.3.3`.

The 68000 binaries move: the four cores are 38 bytes larger and the program
stub 8 bytes smaller. The tune file is version 3 and the bound tune is
version 3, as 0.3.0 set them, so a file of this release plays under 0.3.0
to 0.3.2 and the other way round, and `ym-to-ymxr` writes the file 0.3.2
wrote, byte for byte.

- **A handler at `$60` while a tune plays.** The MFP raises an interrupt
  and the 68000 acknowledges it an instruction or more later. A write of
  the player's that clears a pending bit or an enable bit inside that
  window leaves the MFP with no vector to place on the bus, and the 68000
  runs exception 24 rather than the timer's handler. The SNDH core keeps
  the host's vector at `$60` and puts an `rte` there at init, beside the
  four timer vectors it already keeps, and exit puts the host's back. The
  tick that acknowledge belonged to is the one the write cancelled, so
  returning is the whole handler. Raising the interrupt level around the
  write is no substitute: an acknowledge the 68000 has begun runs to its
  end at any level, and the MFP sets a pending bit whether the 68000 masks
  or not.
- The player is untouched. It saves and restores no vector, and its
  header names `$60` among what a host keeps around it. No cycle of a play
  call or a tick moves: init and exit alone.
- **A tune that ends stops no program.** The program left the machine the
  moment the core's state byte marked the tune over, so a tune that plays
  once played once and the desktop came back, and a set of subtunes ended
  with the first one that ran out. SPACE and ESC end the program now, and
  the rows patched in where a caller names a count. A tune that plays
  its last row goes quiet and the keys are, so another subtune is one
  keypress away.
- The banner named SPACE alone, where ESC has stopped the program since
  the stub was written. It names both. The rows field of the stub's
  descriptor reads as it always did, and 0 in it means what the stub always
  did with it: play on. Every document and both trees called that "the
  tune's row count", which was true only of a tune that plays once.
- SPEC.md 4 defines what reaches the chip, which section 7 defined for a
  reader's record alone: a player writes the column byte whole and each
  register drops the bits it does not have, so a row whose R13 column is
  `$AE` runs shape `$E`. The player has written that since it was written,
  and `ConsistencyTest` reads the widths back against the mask tables of
  the rig and `ym/parity.py`.

The rig drives the SNDH core's three entries under the emulator for the
first time and reads `$60` before init, after it and after exit. On
Hatari, a program of this release plays its rows and traces no line of ROM
after its last write, where the same program under 0.3.2 left 502,132
lines of desktop behind it.

**The spurious interrupt is gone on hardware.** 0.3.1 is the release the
fault was reported against, and it does not appear on an ST with this
release's handler in place.

### 0.3.2, 2026-09-11

<https://github.com/odipar/YMXR/releases/tag/v0.3.2>, built from the commit
tagged `v0.3.2`.

Three faults in the YMX conversion. The tune file is version 3 and the
bound tune is version 3, as 0.3.0 set them, so a file of this release plays
under 0.3.0 and 0.3.1 and the other way round. The 68000 sources are
unchanged since 0.3.1, so the five binaries are the same bytes.

- **A `.ymx` that plays once converted to one that starts over.** Bit 0 of
  the header's flags parts the two: `L` is 0 in a tune that plays once and
  0 in one that starts over from its first frame (YMX, SPEC.md 1.2), and
  neither reader read the flags word. A play-once file converted to a table
  repeating at row 0, and the SNDH its tools wrote named `FRMS 0` where
  YMX's named the tune's frame count.
- **A count of 0 was replaced by the count the channel already ran.** The
  MFP counts 256 at a count of 0, the slowest count the format reaches. The
  conversion dropped it under a comment citing the bound 0.3.0 removed when
  control bit 4 was assigned. One row of the four files under `ymx/test`
  reloads a timer to 0, and that stream ran 7% fast from there to its next
  reload.
- **A flag byte was read as a prescaler select.** An action byte's low bits
  are an index only for the five opcodes that program a timer; `HOLD`,
  `RELEASE` and a voiced `RESUME` read them as flags (YMX, SPEC.md 2.4).
  The note about a count or a select of 0 fired on 2,017 rows across the
  four files under `ymx/test`, and 2,016 of those were flag bytes, so the
  note is gone. An index of 0 on an opcode that programs is a malformed
  file, and that row produces a note and is left behind.

`ym/parity.py` reads a play-once `.ymx` against YMX's program 674 of 674
frames alike, where before the change 35 frames differed on R10 and R11,
registers no effect drives. `YmxTest` reads the corpus back on every build
with no emulator: the repeat each file's flags name, and the count and the
prescaler of all 7,477 rows that set a timer's rate.

`ym-to-ymxs`, `ym-to-ymxr` and every tool downstream of the structure are
untouched: a dump converts to the file 0.3.1 wrote, byte for byte, and
`ConformanceTest` pins that.

**A spurious interrupt on real hardware is not fixed here.** The remedy is
a dummy handler at vector `$60`, as 0.3.1 records.

### 0.3.1, 2026-09-11

<https://github.com/odipar/YMXR/releases/tag/v0.3.1>, built from the commit
tagged `v0.3.1`.

The pending register written whole, and three documents measured again.
The tune file is version 3 and the bound tune is version 3, as 0.3.0 set
them, so a file of this release plays under that one and the other way
round.

- **A tick the MFP latches during a clear is no longer dropped.** A
  pending bit clears on a written 0 and is unmoved by a written 1, and
  `bclr` read the byte and wrote it back: two bus cycles, with the MFP
  free to latch a tick of another timer between them, which the
  write-back then carried the read's 0 over. The five clears write the
  whole byte now. Raising the interrupt level is no substitute, since the
  MFP sets the bit whether the 68000 masks or not.
- The tick that ends a source costs 132 cycles rather than 136, and 116
  rather than 120 with the lean switch. No other tick reaches that path,
  and the five binaries are the size they were. `PERF_STOP` is 116, the
  figure the raster monitor bills a stop tick at.
- performance.md's play call and plan.md's closing figures are the ones
  the rig counts. The call moved where 0.3.0 assigned bit 4 and neither
  document was read again, and plan.md's ticks read 4,463 against 2,585.

**A spurious interrupt on real hardware is not fixed here.** A player that
changes a timer's parameters while an interrupt on that timer is live
races the 68000's acknowledge, and the remedy is a dummy handler at vector
`$60`. The fault is measured against this release.

### 0.3.0, 2026-09-11

<https://github.com/odipar/YMXR/releases/tag/v0.3.0>, built from the commit
tagged `v0.3.0`.

**The tune file is version 3 and the bound tune is version 3.** A file of
either older version is rejected by the tools and by the player here, and a
file this writes is rejected by 0.2.0's.

- **A count of 0 is a value.** The count column is the timer's data
  register, and every value of that register is a count: 1 counts one tick
  and 0 counts 256. The column reserves 0 for the row that does not set it,
  and bit 4 of the control column beside it marks that 0 as a value, as the
  bit beside a tone period byte marks its 0 (SPEC.md 1.1, 1.9). Bit 4 was
  unassigned, and R6.2 puts an assignment in a later version, which is why
  the version moves.
- The player masks the control column to bits 2 to 0 before it writes the
  select, so bit 4 never reached the MFP and is free to read. A bend, a row
  that moves the count alone, sets no control column and is untouched.
  The five binaries are 48 bytes larger, two instructions an effect.
- SPEC.md 1.9 said bits 4 to 0 belong to the register and a player writes
  them as the column has them. The player writes bits 2 to 0, and has since
  it was written.

**The tune data structure is YMXS 0.3.0**, where the count is the timer's
data register, 0 to 255. A structure of version 2 is read by no tool here.

The conformance kit is rewritten at the new version, and its wrong-version
tune at 4.

### 0.2.0, 2026-09-11

<https://github.com/odipar/YMXR/releases/tag/v0.2.0>, built from the commit
tagged `v0.2.0`.

**The tune data structure is YMXS 0.2.0, and `ym-to-ymxs` and
`ymx-to-ymxs` write version 2.** A row and a frame have one word each
there now: the tune key `frames` was the row count under a frame's name
and is `rows`, and the key `rows` was the columns a register and is
`registers`. The CSV form follows.

- A structure of version 1 is read by no tool here, and one this writes is
  read by no release before this. The tune file, the SNDH file and the
  program are untouched: their formats are at the versions 0.1.0 set,
  and a `.ymxr` from 0.1.2 plays here.
- No file in this repository names those keys. Every conversion reads and
  writes the structure through the library, so the move is the dependency
  and what the library writes.

The five 68000 binaries are the same bytes as 0.1.0's, and the format
versions are: the tune file's is 2 and the bound tune's is 2.

### 0.1.2, 2026-09-11

<https://github.com/odipar/YMXR/releases/tag/v0.1.2>, built from the commit
tagged `v0.1.2`.

The report three of the tools print where they are not silenced.

- `ymxr-sndh` left out the core's bytes, the `!#SN` tag, what each image
  fixes with the tunes that share it, and the file's parts. The image
  rows are the figure that reports whether a set of subtunes shares DTX's
  reader, and a release before this one had no row to read it from.
- `ymxr-bind` printed one line where five belong: the image's place and
  bytes, the source tables, the state block the host finds the workspace
  for, and what the binding came to over the tune file.
- `ymxr-prg` left out the stub's bytes, the clock it plays from and what
  becomes of the screen, both of which follow the core.

The three printed less than the Java tools they are read against, which
`ParityTest` missed because it ran every tool with `-silent`. It runs
them without the flag now, and reads a set of subtunes that shares one
image against a set split over two, so a report that drifts from the Java
tree fails the build.

Every file a tool writes is unchanged: a tune file, an SNDH file or a
program from 0.1.1 is byte for byte what 0.1.2 writes, and the five
68000 binaries an executable contains are the same bytes. The report is
the one field that moved.

### 0.1.1, 2026-09-11

<https://github.com/odipar/YMXR/releases/tag/v0.1.1>, built from the commit
tagged `v0.1.1`.

A released executable reads a `.ymx` with no other program installed.

- `ymx-to-ymxs` and `ymx-to-ymxr` ran YMX's `ymx-dump` and read the values
  it printed, so a released executable stopped with `cannot run ymx-dump`
  unless `YMX_DUMP` named a built copy of that tool. The two decode the
  file with YMX's reader now, `github.com/odipar/ymx/go`, which an
  executable contains: all thirteen run as they are.
- The Java tools go on running `ymx-dump`, which `YMX_DUMP` names, since
  YMX publishes no Java artifact for the reader. `ParityTest` reads the
  four files under `ymx/test` through both trees, so the two routes write
  one tune file, one JSON and one report.
- `release/publish.sh` runs the host's executables with an empty
  environment and puts a `.ymx` through them beside the dump, so a release
  that reads one only where `ymx-dump` is beside it is caught before it
  is published.

The 68000 sources are unchanged since 0.1.0, so the five binaries an
executable contains are the same bytes and the format versions are:
this release changes the tools only.

### 0.1.0, 2026-09-11

<https://github.com/odipar/YMXR/releases/tag/v0.1.0>, built from the commit
tagged `v0.1.0`.

The first release: the player, the format, the binaries and the thirteen
tools.

- The player of SPEC.md, its four effects on the MC68901's timers, and
  the four cores of BINARIES.md: the plain one, the one with the raster
  monitor in, the lean one and the one that is both.
- The tune file (SPEC.md 3.3), the bound tune, the SNDH file and the
  program stub, defined byte for byte in BINARIES.md.
- Every conversion passes through YMXS, the tune data structure
  (doc/ymxs.md): a dump or a YMX file is read into it and a schema maps
  that onto the columns.
- Thirteen tools, each reading standard input and writing standard
  output: the two converters, the structure's five filters, the multi
  file's maker, the binder, the two combiners, the trace and the check.
- The same thirteen in Go under `go/`, which `ParityTest` runs against
  the Java tree byte for byte. A release ships those, one zip a platform.
- The conformance kit (doc/conformance), the emulation rig
  (68k/test/emu) and the parity rig against YMX (ym/parity.py).
