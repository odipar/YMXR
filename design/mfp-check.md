# The rig's MFP timers (pass 3a, f60d968) against Hatari

## Method

- Trees: `new` = buffered-473-wip (f60d968), `old` = 2628548, both by `git archive` into
  this folder; tools from a copy of ~/git/YMXR-473/target (no mvn). TMPDIR=$D/tmp.
  Hatari ran with HOME=$D/home (a copy of the user's hatari.cfg); it wrote only
  `$D/home/Library/Application Support/Hatari/hatari.nvram` (TT and Falcon boots).
- `68k/test/emu/probe.py` in each tree (made by scripts/patch.py): the rig unchanged but
  for a JSON log of every tick, every timer control or data write, and every read of a
  data register. In the new tree the Hatari pass runs three models on one trace: `new`
  (the change), `old` (old Timers, `scaled=True`, as the old Hatari pass) and `oldu` (old
  Timers unscaled, as the old unicorn run); Hatari's trace also kept `mfp_start` and
  `mfp_read` lines (filtered out before the rig's parser).
- Unicorn runs: `-onlytunes -frames400`, every kit tune and fixture, old and new.
  Hatari runs: 400 rows (STUB_FRAMES 400, 800 VBLs), 8 tunes at 50 Hz.
- Hatari source: ~/git/hatari at d0483528 (2.6.1-devel); src/mfp.c's only change since
  the 2.6.1 release (710edf2a) adds lines, removes none. Binary: Hatari v2.6.1.

## Which events the change reaches

| event (400 frames, kit + fixtures) | where |
|---|---|
| read of a data register (change 1) | none: 0 reads in every log; the plain core reads no data register |
| select on a stopped timer with no data written since the stop (change 2) | the player's timers: none. Every start follows a data load, in the rig and on Hatari (e.g. counted 136 starts, sync-starts 257). Only a host timer's restore: claims.ymxr row 3 (rig), the stub's restore of TOS's Timer D (Hatari) |
| select written to a running timer, another prescaler (change 3) | synergy 12, DBA 5 24, retune 9, deferred 11, mapped 2, sync-starts 19, four-timers 9 |

## Unicorn rig, old against new (ticks, 400 frames or the tune's end)

| tune | frames | old | new | frames that differ |
|---|---|---|---|---|
| synergy.ymxr = Synergy Credits.ym | 400 | 2,621 (D 1,440) | 2,637 (D 1,456) | 66 |
| DBA 5.ym | 400 | 5,179 | 5,173 | 138 |
| retune.ymxr = Retrigger retune, built.ym | 400 | 3,309 | 3,313 | 127 |
| mapped.ymxr | 64 | 1,207 (B 392) | 1,210 (B 395) | 2 |
| four-timers.ymxr (60 Hz) | 210 | 5,162 | 5,162 | 2 (a tick moves from frame 29 to 27) |
| deferred.ymxr | 96 | 278 | 278 | 4 |
| claims.ymxr | 10 | 63 | fails at frame 3 | |

Every other kit tune and fixture: the same ticks in every frame. The play call and
advance figures of `-cycles -frames400` are the same on Synergy Credits, DBA 5 and
Retrigger retune; "the ticks N cycles a frame" moves 944 to 949, 1,761 to 1,759, 927 to 928.

## Hatari pass: Hatari's ticks against the three models on one trace (400 rows)

| tune, effect | Hatari | new | old (scaled) | oldu (old unicorn) |
|---|---|---|---|---|
| synergy, D | 1,439 | 1,448 | 1,448 | 1,428 |
| DBA 5, A | 5,153 | 5,175 | 5,175 | 5,177 |
| retune, A | 3,299 | 3,311 | 3,311 | 3,309 |
| deferred, A | 399 | 399 | 399 | 345 |
| sync-starts, A | 13,865 | 13,999 | 13,999 | 14,016 |
| mapped, B | 2,739 | 2,740 | 2,740 | 2,737 |

counted, preempt and every other effect: the three models agree. `new` and `old` agree in
every frame of every tune: the Hatari pass already rescaled (`scaled=True`), and every
start there follows a load, so the change leaves the pass's expectations as they were.
All models sit above Hatari by about 0.26% for a separate reason: MFP_PER_CPU is
2,457,600 / 8,000,000 (test_ymxr.py:377), so the pass takes a frame as 49,230.6 MFP
clocks where Hatari's is 49,100.2 (CPU 8,021,247 Hz).

## Hatari's MFP itself: a select written to a running timer

Each such select in the traces (scripts/events.py), the time to the next timeout:

| tune | selects | Hatari | new rig off Hatari, mean | old rig off Hatari, mean |
|---|---|---|---|---|
| synergy | 9 | stored counter x new prescaler, all 9 | 3,280 clocks | 5,254 |
| DBA 5 | 24 | the same, all 24 | 2,086 | 1,836 |
| retune | 7 | the same, all 7 | 3,652 | 5,981 |
| sync-starts | 17 | the same, all 17 | 989 | 1,160 |
| deferred | 9 | stored counter = the count, so = new rig | 21 | 29,929 |
| mapped | 1 | the same | 22 | 22,424 |

Example (synergy, Timer A, 64 to 100): 10,853 clocks left, count 170, data register 188;
Hatari starts again from 233, the count loaded at the timer's last start, and fires
23,303 clocks later (233 x 100). The datasheet rule of YMXS SPEC.md 3.3.5 ("the running
count continues") gives 17,000; the new rig 16,948; the old rig 10,853.

The source: `MFP_TimerACtrl_WriteByte` (mfp.c:3266-3277) and `MFP_TimerCDCtrl_WriteByte`
(3357-3367, 3370-3413) read the counter (`MFP_ReadTimerX`) only when the new control is 0.
A change between two prescalers calls `MFP_StartTimerX` (1730-1804), which passes
`Tx_MAINCOUNTER`, the value stored at the last stop, the last load while stopped or the
last read of the data register, to `MFP_StartTimer_AB/CD` (1442, 1564); that removes the
pending interrupt and adds one `TimerData x divider` from now (1497-1503, 1591-1597). So
Hatari 2.6.1 discards the count in progress and counts a whole period of a stale count:
it differs from SPEC.md 1.9.4 / YMXS SPEC.md 3.3.5. The MC68901 datasheet was not
checked: no copy here, and a web search did not return its passage on a prescaler change.

Other Hatari rules, against the new rig:
- a stop stores `ceil(left / prescaler)` (MFP_CYCLE_TO_REG, mfp.c:393), and a select on
  the stopped timer counts that many periods from the write: as the new rig. Hatari's
  stop of the stub's Timer D stored 39 and restarted from 39 (data register 99).
- a stop within the last prescaler period stores the data register (mfp.c:1656-1667 and 1699-1710,
  the 2025 fix); the new `counter()` stores 1 (`max(1, ...)`). Not reached here.
- a read returns `ceil(left / prescaler)`, as the new `counter()`.
- a handler's halt comes some 100 CPU cycles after the timeout, so at prescaler 4 or 10
  Hatari stores a few counts less than the data register; the rig halts at the fire time.

Which model matches: for restarts after a halt and for reads, both agree with Hatari on
every event these tunes make (the player always loads before a start). For a select on
a running timer neither does; the new rig is nearer in 5 of 6 tunes (equal to Hatari
where the stored counter is the running count), the old rig nearer on DBA 5.

## Figures the change can move

| path:line | figure | old | new | sentence |
|---|---|---|---|---|
| doc/performance.md:325-327 | 29.4 / 24.8 / 20.2 ticks a frame; 735, 620, 505 cycles | whole tunes, 10,756 / 19,444 / 22,264 frames: not run | 400 frames: Synergy +0.6%, DBA 5 -0.1%, DBA 2 the same | Synergy and DBA 5 may move; needs the full run |
| doc/performance.md:348-350 | 941 / 595 / 485 / 295 cycles (32 a tick) | as above, and Turrican 4-3, 3,680 frames | 400 frames: Turrican 4-3 and DBA 2 the same | as above |
| doc/performance.md:384-386 | retune 7.7 ticks a frame, 506 cycles, call 1,379 | 1,200 frames: not run | 400 frames: 3,309 to 3,313 (+0.1%); call 1,395 both | likely holds at one decimal; needs the 1,200-frame run |
| doc/performance.md:21-25 | the play call table | | 400 frames: the same on the three tunes with selects | likely holds; the fixtures' `-cycles` run confirms |
| doc/RELEASES.md:997-999 | Synergy, 2,350 cycles of ticks a frame | | 400 frames: 944 to 949 | a past release's note |
| doc/RELEASES.md:1961-1962, 2279-2280 | 70,239 / 9,722 / 36,675 ticks on Hatari's MFP | | | Hatari's count off the trace (`hatari()` returns `sum(counted)`, test_ymxr.py:8117); the Timers change does not enter. The WIP core could; 2,000-row `-hatari` runs confirm |
| doc/RELEASES.md:2114, 2158 | counted 154 ticks, envelope 201 ticks | | counted, envelope: the same old and new | past releases; holds |
| rig check lines (fallback 4,242 ticks, 196, 1,128, 3,680, 304, 242) | | same | same | unchanged |

Java and Go tests carry no tick count of the rig's timers; the kit's `.rows` records
leave ticks out (doc/conformance/README.md:12).

## What the change breaks

1. **claims.ymxr fails** in every `-kit` run (also `-kit -lazy`, `-kit -restore`):
   `frame 3: effect 3's timer restarted where the row sets no bit 6`. Row 3 restores Timer
   C to the host (68k/player/ticks.S RESTORE: stop, no data write since `CL_COUNT` is 0,
   then the host's control). The new `apply` counts a restart for every select on a
   stopped timer (test_ymxr.py:1973-1974); the check at 5065-5083 expects one only where
   the row sets bit 6 or selects. The old rig counted a restart only after a load
   (`loaded`). The new player with the old Timers class plays claims.ymxr (10 frames, 63
   ticks). A restart counted while `claimed(i)` alone, or the check skipping a timer not
   claimed, would restore it.
2. The Hatari pass's comparison: unaffected (above). Its 49,230.6-clock frame is a
   separate 0.26% bias.
3. Decision 9 reads "a select after a halt starts the count from the data register";
   the code resumes from the count the stop left. They agree for a halt at a tick (the
   rig stops at the fire time, the count is the data register) and differ for a stop
   mid-period without a load, where the code agrees with Hatari.

## Runs left for later

- Synergy Credits, DBA 2, DBA 5, Turrican 4-3 to their end, old and new (52,464 + 3,680
  frames), for performance.md:325-327 and 348-350; with `-cycles` for the table and
  RELEASES.md:999.
- Retrigger retune, built (1,200 frames) for performance.md:384-386.
- `-hatari` at 2,000 rows on counted, envelope-counted, voices for RELEASES.md's figures
  under the WIP core.

## The MFP clock, the VBL and the frame (Hatari 2.6.1)

Source: src/clocks_timings.c. `MFP_Timer_Freq = ATARI_MFP_XTAL = 2,457,600` on ST and
Mega ST (line 208), STE (240), Mega STE (275), TT (308) and Falcon (347). What differs on
the STE is SCLK, 8,010,613 Hz (line 145), which drives the YM2149 (SCLK / 4) and DMA sound;
the MFP's timers keep the 2.4576 MHz crystal. Every machine runs on PAL master clocks
(`ClocksTimings_InitMachine`; the NTSC constants are unused): CPU 8,021,247 Hz on ST/STE,
16,042,494 on Mega STE and Falcon, 32,084,988 on TT. The VBL comes every lines x cycles a
line (video.c:4915): 313 x 512 at 50 Hz, 263 x 508 at 60, 501 x 224 in mono (video.h:41-49),
scaled to the CPU's speed; the Falcon's from VIDEL.

Measurement (scripts/clocks.sh, clocks.py): each machine booted for 300 VBLs with no
program; TOS's Timer C (prescaler 64, data 192, 12,288 MFP cycles) against the frame, a
least-squares fit of its timeouts' positions over the last 600.

| machine, mode (TOS) | CPU cycles a frame | VBL Hz | MFP cycles a frame, measured | from the source | Timer C over 150 VBLs | rig, 2,457,600 / rate |
|---|---|---|---|---|---|---|
| ST, 50 Hz (TOS 2.06) | 160,256.7 | 50.053 | 49,100.1 | 49,100.2 | 599 | 49,152 at 50 (-0.106%) |
| STE, 50 Hz (TOS 2.06) | 160,260.9 | 50.053 | 49,099.7 | 49,100.2 | 599 | 49,152 at 50 |
| Mega STE, 50 Hz (TOS 2.06, 8 and 16 MHz) | 160,255 | 50.053 | 49,099.8 / 49,099.9 | 49,100.2 | | 49,152 at 50 |
| ST, 60 Hz (EmuTOS us) | 133,603.7 | 60.037 | 40,934.4 | 40,934.4 | 500 | 40,960 at 60 (-0.062%) |
| STE, 60 Hz (EmuTOS us) | 133,603.9 | 60.037 | 40,934.4 | 40,934.4 | 500 | 40,960 at 60 |
| ST, mono | 112,219.0 | 71.475 | 34,382.8 | 34,383.9 | 420 | 34,614.1 at 71 (-0.67%) |
| STE, mono | 112,224.0 | 71.475 | 34,383.8 | 34,383.9 | 420 | 34,614.1 at 71 |
| TT, rgb and vga (EmuTOS uk) | 534,416 (32 MHz) | 60.037 | 40,934.4 | 40,934.4 | 500 | 40,960 at 60 |
| TT, mono | 448,895.7 | 71.475 | 34,383.9 | 34,383.9 | 419 | 34,614.1 at 71 |
| Falcon, rgb (EmuTOS uk) | 320,510.9 (16 MHz) | 50.053 | 49,100.1 | 49,100.2 | 600 | 49,152 at 50 |
| Falcon, vga | 269,312.2 | 59.568 | 41,256.7 | | 503 | 40,960 at 60 (+0.72%) |
| Falcon, mono | 224,448.0 | 71.475 | 34,383.9 | 34,383.9 | 419 | 34,614.1 at 71 |

MFP cycles a CPU cycle, measured: 0.30638 on ST, STE and Mega STE (2,457,600 / 8,021,247
= 0.306386), 0.076597 on TT, 0.153193 on Falcon: the same 2.4576 MHz timer clock on all
five. The TT booted at 60 Hz under EmuTOS uk with either colour monitor, so its 50 Hz
frame was not measured. TOS 2.06 covers ST, STE and Mega STE; EmuTOS 1.4 512k (in
~/hatari-2.6.1_macos) covered TT and Falcon.

The frame at the tune's rate R (the word at 6, SPEC.md 3.3):
- From the VBL (`!V`): the frame is the VBL's, the table's measured column. It equals
  2,457,600 / R only on a machine whose VBL is R: at R = 50 a frame is 51.8 MFP cycles
  short on a PAL ST, STE, Mega STE or Falcon (-0.106%); at R = 60, 25.6 short on ST, STE
  and TT (-0.062%) and 296.7 long on a Falcon on VGA (+0.72%); a VBL of another rate than
  R plays the tune at the VBL's rate.
- From Timer C under ymxr-prg (BINARIES.md 4.10): a row every `ticks` / R ticks of
  2,457,600 / `ticks`, so exactly 2,457,600 / R on every machine where such `ticks` up to
  400 exists (50: 150 a second, 3 x 16,384 = 49,152; 60: 240, 4 x 10,240 = 40,960);
  otherwise whole ticks of 12,288 cycles at 200 Hz, averaging 2,457,600 / R.
- From a host's timer (`TC`): prescaler x count the host picks; 49,152 is no divisor x
  count of 1 to 256, so one timer at 50 Hz on its own is not exact (200 x 246 = 49,200).
