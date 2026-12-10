# rigport: rig2 onto the rig of pass 3f (#473)

`68k/test/emu/test_ymxr.py` in ~/git/YMXR-473 alone, uncommitted; the change
against snapshot 2a52f67 is `rigport.diff`. Style hits 34, the same list.

## What was ported

- The end (hunks 5, 7): a start in the last row of a tune that plays once
  is loose; `before` returns at a frame past the last head (asserting the
  end). `ticked_runs` plays on to the frame cap: a -1 frame where the plain
  player writes the chip or the MFP fails, the others count in the summary
  (`%d frames past the end of a tune report -1 and leave every register as
  it is`).
- -hostc[l][200] (hunks 1-4, 6, 8, 12-20): `HOST_C`, `host_length`,
  `stub_timer`, `HostC`, `HostModel`, `host_report`, `play_at`, `shift`,
  the `-split` docstring, `main`'s parsing.
- Dropped: hunk 11 (`tracked`) and the tracked branches of `check` and
  `kept`; `kept` takes no record, and the model's halt comes from
  `follows` alone. rig2's `-length` comment sentence was left out.
- Pass 3f kept: a read of the frame code of another state than the timer's
  stays a warning (`self.wrong`, printed as before); only the model's
  select against the timer goes through `kept`. HostModel's list of wrong
  answers is `failures` (rig2: `wrong`, now taken by the warnings).

## Checks (logs/, all exit 0)

| run | ticks | past the end | rig2 |
|---|---|---|---|
| A New Sound -abs, 4196 frames | 225980 | 100 | same |
| En Route - Flashback -abs, 11236 | 711500 | 100 | same |
| I need rest -abs, 10852 | 730142 | 100 | same |
| Imperium -abs -hostc, 17788 | 1020776 | 100, 0 failures | same |
| plays-once -abs and PC-relative, 3000 | 0 | 2996 | same |
| rate60-four-timers -hostc / -hostc200 | 159682 / 159554 | 0 failures | same |
| rate60-gap -hostc / -hostc200 | 29500 / 29500 | 0 failures | same |
| rate70-four-timers -hostc / -hostc200 | 136898 / 136898 | 0 failures | same |
| rate70-gap -hostc / -hostc200 | 26500 / 26500 | 0 failures | same |

Timers, spreads and nearest halts equal rig2's table (240 Hz 1920/1920,
200 Hz 6016/1920 and 4376/280 at 60 Hz; 4576/9782.9 and 2336/5000 at 70).
The gap tune's starts are now left to pass 3b (tracking is gone), so
the model checks no start of it. -split of rate70-four-timers, 600 frames:
the same cycles with -hostc, -hostcl and neither.

Pass 3f's spots (s3f/spots.sh, every group): a baseline copy of the tree
matches s3f/logs/spots-fol.log exactly. After the port, ticks and warnings
are the same line for line. The only change is the new clause, 0 frames
past the end in all 28 summaries.
