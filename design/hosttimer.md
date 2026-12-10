# The timer that calls play at a rate 4.10 misses (#473)

`origin/main` (31e8e37, v0.37.0) in `main/`, `buffered-473-wip` (46309af) in
`b473/`; MFP cycles; figures in `tools/`, rig runs in `logs/`, PCREL.

## The answer

Timer C at the nearest whole frame length L, with L in the ring's header: at
88 Hz the prescaler 200 and the count 140, 28,000 cycles (87.771 Hz, 0.26%
slow). Imperium, the one real tune at such a rate with an effect, runs
Timers A, D and B ($07), so Timers A and D are claimed. A set that claims C
writes `!V`, and the stub plays `!V` at 50 Hz alone (BINARIES.md 3.3 step
5, 4.5): every file the stub plays at another rate leaves C free. The stub
arms C from its descriptor (4.7 step 5), so the timer is a change of the
tools alone; L in the header is a change of the stub (section 3).

## 1. Free timers and tags

- Effects 0 to 3 run Timers A, D, B and C; FLAG lists the claims byte,
  explicit timers included. The stub plays from Timer C or the VBL and
  reads `TC` and `!V` alone; the Go and Java writers write `TC` where C is
  free and `!V` where claimed, at 4.10's timer.
- The repository has no SNDH format document: RELEASES.md 0.4.10 records
  `TA` to `TD` and `!V` of SNDH v2.2, and 0.15.0 SND Player 1.51's play
  from Timer C. What a host does with `TD88` or `TC88` needs a test on it.
- Order: C (play ends its interrupt, 2.9 step 1); D, below A, B and C, the
  serial port's clock (lazy.md); B and A, above C (MC68901 channels 8 and
  13), where a host's handler ends its interrupt before play.

## 2. The tunes at such rates

The corpus's 4,493 YM dumps are at 50 Hz but one at 56, one at 60, one at
100 and two at 200 (97 unreadable); the 18 RhYMe exports at 50 Hz but
Imperium. At 60 Hz 4.10 is exact (64 and 160, 240 ticks, L 40,960). L is k
d n: d the prescaler, n the count, k the ticks a frame, 1 in this table.

| tune | rate | effects on | free | timer, d, n | L | Hz | error |
|---|---|---|---|---|---|---|---|
| Imperium (RhYMe) | 88 | A, D, B | C | C, 200, 140 | 28,000 | 87.771 | -0.26% |
| Tetris title (Whittaker) | 56 | none | A to D | C, 200, 219 | 43,800 | 56.110 | +0.20% |
| rate70-gap | 70 | A | B, C, D | C, 200, 176 | 35,200 | 69.818 | -0.26% |
| rate70-four-timers | 70 | A to D | none | `!V70`, a note | - | - | - |

Over the 363 rates of 1 to 400 that 4.10 misses, the fewest ticks a frame
and the nearest L: 333 at one tick (48 Hz up), 30 at 2 to 7 ticks; the
frame rate within 0.405% (398 Hz), median 0.118%. At k - 1 interrupts more
a frame, 88 Hz is 27,904 (k 2, +0.083%) and 70 Hz 35,100 (k 3, +0.024%).

## 3. The header and following

`-ticked` in `b473/`, the play calls the host's L apart:

| tune | host | frames | -ticked |
|---|---|---|---|
| Imperium | 28,000, in the header | 17,688 | passes; no source plays once |
| four-timers at 70, 88, 124 Hz | the whole L, in the header | 2,000 | passes, 90 halts followed |
| four-timers, gap at 60 Hz | L0, 40,960 | 120 | passes |
| gap at 70 Hz | 35,200, in the header | 120 | passes; 20 starts left to pass 3b |
| four-timers at 88 Hz | 200 Hz accumulator, L0 | 2,000 | the select wrong at frame 98 |
| four-timers at 124 Hz | 200 Hz accumulator, L0 | 2,000 | the select wrong at frame 9 |
| four-timers at 70 Hz | 200 Hz accumulator, L0 | 2,000 | passes |
| four-timers at 70 Hz | 35,200, L0 in the header | 2,000 | passes |

The last four rows run with `tools/rig-hosts.diff` and check the select at
each play call; the full check of the last row fails at frame 7, a halt
182.9 cycles from the model's. Of every source a start that plays once can
have (`tools/whole.py`), a host at 28,000 with L0 in the header flips 92.0%:
each of 385 frames or more, and a shorter one with a chance of about 0.26%
a frame. The accumulator flips 14.54% (longrun.md). Following needs
the host's L in the header, and a timer at a whole L makes that L exact.

The stub on main writes a ring header of 16 bytes; the core at 46309af reads
L at 16 and 20, the stub's `advance` and `rows_left`. Stage 5 needs a header
of 24 bytes and L from a descriptor long the tools patch with `Length`.

## 4. The prototype (`hosttimer.diff`)

- `NearestTimer`, `Timer.Exact`, `Timer.Length`, `TimerOf` (prg.go): 4.10's
  timer where exact, else the rule of 2; the program of a buffered core arms
  it, Imperium's stub at 7, 140 and 88.
- `HostClock` (sndh.go), in `tagsOf` for `-buffered`: Clock's where exact
  or asked for, else `TC`, `TD`, `TB` or `TA`, the first free; none free,
  Clock's and a note, which `ymxr-sndh` and `ymxr-prg` report. `ReadTags`
  reads `TA` to `TD`, and the program of such a file is an error.
- Three tests in prg_test.go; `go test ./...` passes. Left: the Java twin
  (ParityTest), the stub's header, BINARIES.md 3.2, 3.3, 4.2, 4.5, 4.10 and
  5.4, tools.md, the note in `ymxs-to-sndh`.
