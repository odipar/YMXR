# DTX5 against DTX3 and DTX4

DTX5 is [DTX4](dtx4.md) with one addition: a repeated part of a column
can itself have repeated parts, as nested calls. That often makes a file
smaller. For each level of nesting a changing column needs 4 more bytes
of stack. Use it for a host player if memory is too short ([which
flags](../README.md#choice)).

    ymxs-to-ymxr -dtx5 < tune.ymxs > tune.ymxr

## Summary

**Which uses the least memory?** DTX5, on the ten tunes together, except
at unit 1 with a ring of 1,024 bytes. The table is for unit 2 with
automatic rings. It has the total memory, the mean of the ten mean play
calls, and the highest peak. The DTX5 figures are from release 0.31.0,
and the others from 0.28.2. At unit 1 DTX5 also needed less than DTX7
for one tune with its player, both with automatic rings and with the
code of the reader included. For a set DTX7 needs less.

| Format | Files plus state blocks (bytes) | Mean play (cycles) | Peak play (cycles) |
|---|---:|---:|---:|
| DTX3 | 495,648 | 1,981 | 9,222 |
| DTX4 | 456,288 | 1,971 | 8,824 |
| DTX5 | 423,532 | 2,034 | 8,824 |

**Does a smaller file mean faster playback?** No. DTX5 often uses
smaller rings, which saves memory but makes the mean play call longer.
Use a larger ring (`-m`) if CPU time is more important. The peak was the
same as with DTX4 at every setting.

**Is there a faster format?** Yes, [DTX7](dtx7.md) has the shortest mean
play call. At unit 2, [DTX6](dtx6.md) lowers the mean by 12.9% against
DTX5 with automatic rings, and by 8.6% against DTX5 with rings of about
256 bytes, the size in DTX6.

**What about short tunes?** They have little to gain. `square-sync`
needs 20 more bytes in the file and 8 more on the stack than with DTX4.
Its first frame is also the longest call in all three formats, for at
most 3,000 frames of each tune.

## Appendix

[Method and stack depth](dtx5/measurements.md) ·
[Memory](dtx5/measurements.md#the-size-of-the-ten-tunes) ·
[Play calls](dtx5/measurements.md#the-play-call-over-the-ten-tunes) ·
[Individual tunes](dtx5/measurements.md#the-play-call-of-each-tune)
