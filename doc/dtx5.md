# DTX5 against DTX3 and DTX4

DTX5 keeps the [DTX4](dtx4.md) layout and permits nested calls in MAAT
streams. Each live column needs 4 stack bytes per level of nesting.

## Summary

**Which uses the least memory?** DTX5 had the lowest total across ten
tunes except at unit 1 with a 1,024-byte ring. The table compares unit 2
with automatic rings. It sums memory, averages the ten means and reports
the highest peak. DTX5 results are from release 0.31.0.

| Format | Files plus state blocks (bytes) | Mean play (cycles) | Peak play (cycles) |
|---|---:|---:|---:|
| DTX3 | 495,648 | 1,981 | 9,222 |
| DTX4 | 456,288 | 1,971 | 8,824 |
| DTX5 | 423,532 | 2,034 | 8,824 |

**Does a smaller file mean faster playback?** DTX5 often uses smaller
rings. This saves RAM but raises the mean play cost. Try a larger ring
(`-m`) if CPU time matters more. DTX4 and DTX5 had the same peak at
every tested setting.

**What about short tunes?** Check file and stack together. Compared with
DTX4, `square-sync` used 20 extra file bytes and 8 extra stack bytes.
Its first frame set the peak for all three formats in the sample of
up to 3,000 frames per tune.

## Appendix

[Method and stack depth](dtx5/measurements.md) ·
[Memory](dtx5/measurements.md#the-size-of-the-ten-tunes) ·
[Play calls](dtx5/measurements.md#the-play-call-over-the-ten-tunes) ·
[Individual tunes](dtx5/measurements.md#the-play-call-of-each-tune)
