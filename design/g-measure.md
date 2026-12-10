# G for odipar/YMXR#473: the play call's time over four frames, measured

## Method

- Tree: `git archive buffered-473-wip` (2e6d32a) in g/tree, target/ copied from
  ~/git/YMXR-473; the plain SNDH cores and the stub, assembled from the tree by rmac,
  are byte for byte the copied bins. Hatari v2.6.1, TOS 2.06, `--machine st|ste
  --cpuclock 8 --cpu-exact on`, PAL colour, HOME=g/home (a copy of hatari.cfg), which
  Hatari left as it was (no nvram on ST or STE).
- Program: ymxr-sndh `-carried`, then the program of BINARIES.md 4.4 (scripts/make.py,
  byte for byte ymxr-prg's at 50 Hz); four-timers (60 Hz) has the VBL flag set by hand,
  so the 50.053 Hz VBL calls it. 400 rows, the first 4 dropped: 396 calls. The stub
  turns off every MFP interrupt the tune leaves and polls the keyboard.
- Clock: breakpoints (`:quiet :noinit :file`) print Hatari's global CPU cycle counter
  at the host's handler (H, the stub's `vbl` or `timer_c`), at the SNDH play entry (P)
  and at the call's return (R), in one stream with the `video_vbl, mfp_exception,
  cpu_exception` trace. MFP cycles = CPU cycles x 2,457,600 / 8,021,247, exact under
  Hatari; the Timer C host's fitted slope is 49,152.00, three of Timer C's 16,384.
- G4: the largest max - min, within 4 consecutive frames, of P's residual against a
  least-squares line through the 396 P times (slope = the frame). Step: the largest
  change between consecutive frames. Run: max - min over the run. Floor: the spread
  over frames with no interrupt between the request and the call.

## G, MFP cycles (ST / STE)

| host | tune (timers) | frame | G4 | step | run | floor | H part | H to P |
|---|---|---|---|---|---|---|---|---|
| VBL | counted (abcd) | 49,100.24 | 102 / 101 | 100 / 100 | 102 / 103 | 8 / 8 | 39 / 38 | 63 |
| VBL | four-timers (abcd, 60 Hz tune) | 49,100.24 | 63 / 61 | 61 / 61 | 66 / 65 | 10 / 11 | 53 / 51 | 56 |
| VBL | sync-starts (abcd, syncs) | 49,100.24 | 506 / 506 | 500 / 500 | 510 / 510 | 11 / 11 | 507 / 507 | 170 |
| VBL | Dopaminehufter (abd, -abs-map core) | 49,100.23 | 71 / 71 | 70 / 70 | 72 / 72 | 11 / 11 | 69 / 69 | 67 |
| VBL | DBA 5 (a) | 49,100.25 | 51 / 54 | 50 / 53 | 52 / 56 | 10 / 11 | 45 / 49 | 48 |
| VBL | Synergy Credits (ad) | 49,100.24 | 56 / 58 | 55 / 58 | 59 / 59 | 9 / 8 | 42 / 49 | 50 |
| VBL | sync (ab, -defer-map core) | 49,100.24 | 85 / 86 | 83 / 86 | 85 / 86 | 9 / 8 | 9 / 7 | 78 |
| Timer C | Dopaminehufter | 49,152.00 | 72 / 70 | 72 / 70 | 74 / 71 | 9 / 9 | 50 / 52 | 67 |
| Timer C | DBA 5 | 49,152.01 | 51 / 51 | 51 / 51 | 52 / 55 | 11 / 12 | 49 / 47 | 48 |
| Timer C | Synergy Credits | 49,152.00 | 55 / 57 | 54 / 55 | 56 / 58 | 10 / 10 | 32 / 46 | 50 |
| Timer C | sync | 49,152.00 | 85 / 85 | 85 / 83 | 85 / 86 | 9 / 9 | 85 / 85 | 78 |
| Timer C | Digidrum preempt (ad) | 49,152.00 | 51 / 50 | 49 / 50 | 52 / 51 | 9 / 9 | 8 / 31 | 50 |

H part: G4 of H against its own line, the host interrupt's latency. H to P: G4 of
P - H, the stub's path to the call (at least 69 under the VBL, 121 under Timer C).
counted, four-timers, sync-starts and voices claim Timer C: no Timer C host. ST and STE
agree within a few cycles; Hatari runs both MFPs at 2,457,600 Hz and both CPUs at
8,021,247 Hz, so it cannot test whether the STE's MFP has another clock.

## Causes

G4 equals the run's spread on every run: most frames sit at the floor (8 to 12, the
instruction in progress and the VBL's E-clock wait of 0 to 8 CPU cycles), and one tick
handler in a window moves a call by its length. Under the VBL, 8 (Synergy) to 73
(Dopaminehufter) of 396 frames are past the floor by 60 CPU cycles, 152 in sync-starts.

- A tick handler between the request and the call, 160 to 250 CPU cycles (50 to 75
  MFP): the square (`ymxr_sq0`, `ymxr_sq1`) in DBA 5 and Synergy, Timer A's envelope
  handler in sync (every ~1,300 CPU cycles), the lookup handlers (`ymxr_lk0`, `lk1`, A
  or D every 1,000 to 1,400) in Dopaminehufter, `ymxr_tick3` in four-timers. It runs
  after the stub's `bsr tick` under the VBL (P - H 116 to 147 against 69), after the
  stub's level drop under Timer C (169 to 200 against 121).
- The host's interrupt held at the request: the VBL (level 4) waits for any tick
  handler, which drops to level 5 only. counted, frame 43: Timer A's counted handler,
  entered at the frame's end, puts the VBL's acknowledge at frame cycle 204 (76 at the
  floor), then Timer C's counted handler runs between H and P: 332 CPU cycles, 102 MFP.
  sync under Timer C: Timer C's acknowledge waits for Timer A's envelope handler (85).
- sync-starts, 506: Timer C's handler of a target of a sync (`ymxr_syn3`), entered 104
  CPU cycles before the frame's end, writes its timed sync at the timer's level with up
  to 15 pads of 64 cycles, and Timer B's (`ymxr_syn2`) runs after it: the VBL is
  acknowledged at frame cycle 1,736, not 76 (1,660 CPU cycles). Two sync handlers back
  to back reach about 2,000 CPU cycles (650 MFP), estimated from the pads.

## The report's position

The report reads come after the frame's code and the register block: their time is the
entry plus the play call's cycles to that point. `-split -abs -frames400` on the copy
(scripts/split_frames.py keeps each frame; no tick fired; 68000 cycles, x 0.3064 MFP):

| tune | buffered play call, min to max (mean) | spread within 4 frames: max (MFP) | median (MFP) |
|---|---|---|---|
| four-timers | 186 to 1,774 (239) | 1,588 (487), rows 27 to 30: the start of all four effects | 48 (15) |
| counted | 186 to 1,742 (308) | 1,556 (477) | 24 (7) |
| sync-starts | 482 to 2,648 (1,295) | 2,166 (664) | 1,390 (426) |
| DBA 5 | 186 to 726 (385) | 540 (165) | 328 (100) |

On an ST a tick due inside the call adds its handler (50 to 75 MFP, a sync handler up
to about 420). As a separate term: four-timers 63 + 487 = 550, counted 102 + 477 = 579,
DBA 5 51 + 165 = 216, sync-starts 506 + 664 = 1,170 MFP cycles.

## A log program for a real ST and STE (design, not built)

A log build of the program stub, about 50 lines of YMXR_prg.S:

- Clock: a timer the tune leaves free, in delay mode with its interrupt off: Timer D,
  prescaler 4, data 0 (a count every 4 MFP cycles, period 1,024); where a second is
  free (C under the VBL host), prescaler 50, data 0 (period 12,800) to unwrap a change
  past +-512. With one free timer, prescaler 10 (unwraps +-1,280). TOS's Timer C and
  the 200 Hz count do not serve: the stub stops Timer C, and its count steps every 64.
- Hooks: a `move.b` of the data register into the log at the head of `vbl` and
  `timer_c` (H) and before and after `jsr 8(a1)` in `tick` (P, R), 4 bytes a frame
  with the second count; 3 minutes at 50 Hz is 36,000 bytes, Malloc'd at the start.
- Start arms the timers after the stub's step 3; a row count (`-r9000`) ends the run.
  After the restore of 4.6 step 6, in user mode, Fcreate, Fwrite and Fclose write
  `G_LOG.BIN`: a header (`YMXG`, version, `_MCH` cookie, TOS version, host, rate,
  timers, prescalers, frames), then the frames. A Mac script unwraps and prints this
  table's columns.
- The mean P to P is the MFP/VBL ratio: 49,100.2 within a few cycles where the MFP has
  a separate 2.4576 MHz crystal; an MFP clock off by x ppm moves it by 0.049 x. One
  log on each machine settles the STE question.

Needs from the user: an ST and an STE (PAL, colour, no accelerator, no resident
programs) and their TOS versions; a way to copy a PRG on and the log back (floppy,
Gotek, SD or ACSI drive); 3 minutes a run with keys and mouse left alone; tunes with a
free timer (DBA 5, Synergy Credits, sync, Digidrum preempt: the VBL host frees C and D,
the Timer C host B and D; counted, four-timers, sync-starts and voices use all four, so
their G remains Hatari's); and approval for the build (a switch in YMXR_prg.S and a
ymxr-prg flag, or a scratch source outside the tree).

## Open questions

1. One G: the floor and one tick handler (~100 MFP) cover every tune without a handler
   of a target of a sync; with syncs 510 measured, ~650 estimated. Or G by the tune's
   handlers, which the advance knows?
2. Read the counts and places at the play call's entry, before the frame's code? The
   position term (up to 487, 664 with syncs) drops out; a start the frame writes still
   lands at the entry plus its offset in the frame.
3. A real host adds interrupts the stub turns off: ACIA (keyboard, MIDI) at level 6,
   TOS's 200 Hz handler, rasters, level-7 code, a long instruction under the VBL.
4. A real ST may add acknowledge cycles Hatari's model leaves out; the ST log measures.

Files (g/): scripts/make.py, run.sh, run-all.sh, analyze.py, split_frames.py;
work/RUN/trace-st.txt, trace-ste.txt, an-*.txt, res-*.json; work/split-*.json.
