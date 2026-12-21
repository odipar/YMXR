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

**Is there a faster format?** [DTX6](dtx6.md) lowers the mean play call
by 12.9% against DTX5 at unit 2, with a ring of 256 bytes.

**What about short tunes?** For `square-sync`, DTX5 used 20 more file
bytes and 8 more stack bytes than DTX4. Its first frame had the highest
play cost in all three formats (up to 3,000 frames per tune).

## Appendix

[Method and stack depth](dtx5/measurements.md) ·
[Memory](dtx5/measurements.md#the-size-of-the-ten-tunes) ·
[Play calls](dtx5/measurements.md#the-play-call-over-the-ten-tunes) ·
[Individual tunes](dtx5/measurements.md#the-play-call-of-each-tune)
