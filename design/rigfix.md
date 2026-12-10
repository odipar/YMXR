# Three fixes to the rig, 68k/test/emu/test_ymxr.py (odipar/YMXR#473)

Base: buffered-473-wip, 2e6d32a (pass 3b), as `tree` and `pristine` here. Patch
`rigfix.diff`: test_ymxr.py alone, 4 hunks at lines 373, 2917, 5065 and 5280, with
TickModel (10033) left as it is. `patch -p1 --dry-run` applies it to a copy of
~/git/YMXR-473's file taken at 18:49, which then matched the snapshot. Style check: 34
hits before and after, the same lines. Runs: target/ copied from ~/git/YMXR-473 with
.built touched (no mvn), TMPDIR here, and Hatari with HOME=home (a copy of hatari.cfg)
and TOS=~/hatari-2.6.1_macos/tos-2.06.rom.

## 1. claims.ymxr: the restore's select counted as a restart

Row 3's restore of Timer C (SPEC.md 2.3.3) writes 0 to C's bits and then the host's
select 5. `apply` counts every select on a stopped timer as a restart, so the check finds
a start on a row that sets no bit 6.

On the MFP the restore's select is a start (1.9.4, YMXS 3.3.5). The entries come after
the call's last write (4.1.1), and a restore makes the host the owner (3.6.2). So that
start belongs to the host's timer, and every write of the row comes earlier, while the
tune owns the timer. Both suggestions read the owner after the call (the claims byte).
That is wrong for "both at row N" (claims.md 3.2): claims.ymxr row 2 claims Timer D
(effect 1), starts it with bit 6, and restores it after the call.
- Counting a restart only while `claimed(i)` drops row 2's start. Measured under -kit,
  -lazy and -restore: `FAILED: frame 2: effect 1's timer was not restarted`.
- Skipping unclaimed timers in the check passes. It also skips every start on a row whose
  call restores the timer, so none of Timer D's starts is checked (the tune owns D only
  at row 2). A select the player wrote to a host's timer would also go unchecked.

Fix: `Timers` stays a model of the MFP. Before the check, for each effect the call
restores (`restored(tune, f)`), one restart is added to the baseline where the host's
kept select (`host_mfp`) is other than 0. That is the start the restore makes after it
stops the timer. Every effect is still checked on every frame.

| run | before | after |
|---|---|---|
| claims, -kit / -kit -lazy / -kit -restore | FAILED: frame 3: effect 3's timer restarted where the row sets no bit 6 | 10 frames, 63 ticks, the player's frames are the reader's entries |
| the same three with -abs | not run | 10 frames, 63 ticks (the old Timers' 63, mfp-check.md) |
| four-timers, counted, -kit -restore | 210 frames 5162 ticks; 80 frames 2238 ticks | the same |
| four-timers + counted, -ticked -frames60, PCREL and -abs | 5486 ticks; 8 starts, 16 ticks, 8 halts, 960 selects | the same line, byte for byte |

## 2. tune_file: the source index of versions 14 to 16

SPEC.md 3.3 puts I at 16 (versions 7 to 9), 20 (10), 24 (11 to 15) and 28 (16). The long
at 16 is O in 10 to 16, because the clauses of 13 apply to 14 to 16 (3.3.5). BINARIES.md
1.1 to 1.3 cover the bound tune (class Tune). They read the tune file's cut index at the
long at 20, as SPEC.md does, and leave its source index to SPEC.md. The reader used 16
for versions 14, 15 and 16. It now uses 24, 24 and 28, and the docstring says so. Its
callers, `edited`, `reformed` and `undeferred`, get only version 13 or below today
(generator 9 to 12, mapped fixtures 10, undeferred's mapped and sync-volume), so no run
had hit the error yet. `check_index.py TREE` prints the index tune_file finds, whether
each entry is a DTX1 table, and whether `edited(file, {})` gives the same reader record
as the file. No tool writes version 14 (a writer writes 15 in its place), so v14 is
sync.ymxr (v13) with its version word set to 14; the layout is the same (3.3.5).

| tune | before | after |
|---|---|---|
| sync.ymxr v13 | at 24: DTX1 DTX1 0; edited reads as the file | the same |
| sync.ymxr as v14 | at 16: 0 0 DTX1; edited differs | at 24: DTX1 DTX1 0; reads as the file |
| sync-even.ymxr v15 | at 16: 0; edited differs | at 24: DTX1; reads as the file |
| sync-start-copies.ymxr v15 | at 16: 44? 0 DTX1 DTX1; edited fails, "the text does not contain a row" | at 24: DTX1 DTX1 DTX1 0; reads as the file |
| claims.ymxr v16 | at 16: 0; edited differs | at 28: DTX1; reads as the file |

## 3. The Hatari pass's CPU clock

MFP_PER_CPU is used only in `hatari()`: in `since()` (stops, installers) and for each
frame's length, from the trace's VBL cycles. The pass boots `--machine st --cpuclock 8`.
On that ST, Hatari's CPU_Freq is CLK8 = 32,084,988 / 4 = 8,021,247 Hz, and the timer
clock is 2,457,600 (src/clocks_timings.c 137, 190-208). A trace frame averages 160,256.7
CPU cycles, or 49,100.2 MFP clocks (mfp-check.md's fit of Timer C: 49,100.1). The pass
checks against Hatari, so the figure has to follow Hatari's machine. `CPU_CLOCK =
8021247.0` already existed for the stub's checks. It now sits beside MFP_CLOCK, and
MFP_PER_CPU = MFP_CLOCK / CPU_CLOCK.

The real pass on counted.ymxr (`-hatari -onlytunes`, 2,000 rows) passes before and after,
`2000 frames, 70243 ticks on Hatari's MFP`. That is Hatari's count, so the fix leaves it
as it was; RELEASES.md cites 70,239. probe.py writes a copy of each tree's rig with
STUB_FRAMES set and one line giving each effect's Hatari ticks / the ticks the rates
expect (removed after):

| rows | before (0.307200, frame 49,230.6) | after (0.306386, frame 49,100.2) |
|---|---|---|
| 400 | A 3091/3113, D 563/563, B 372/372, C 9517/9565 | A 3091/3091, D 563/563, B 372/372, C 9517/9541 |
| 2,000 | A 15291/15413, D 2763/2763, B 1872/1872, C 50317/50565 | A 15291/15291, D 2763/2763, B 1872/1872, C 50317/50441 |

For C the rates are still 0.25% above Hatari. With YMXR_TICKS at a threshold of 0 (400
rows), C's frames differ by one tick either way: 51 frames +1, 73 frames -1 and one -2, a
net of -24, mostly at prescaler 16 and count 120. That pattern suggests a phase effect,
not a rate error: the rig starts a restarted timer at the frame's 0 and Hatari at the
select's write. This was not measured further. The pass allows 5%, so it passed before
the fix as well.
