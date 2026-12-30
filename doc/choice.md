# The size of each output

The [questions in the README](../README.md#choice) lead to an output and
its flags. This page has the sizes behind the answers. The cycles are in
[performance.md](performance.md).

The figures are in bytes, for twelve tunes: the eleven dumps of
`ym/test`, converted with `ym-to-ymxs`, and Steen's [*Hydrophobic
Sealant*][song]. `ChoiceTest` compares them with the tools.

[song]: https://github.com/odipar/YMXS/blob/main/doc/tunes/hydrophobic.ymxs

## The flags

| Flags | Twelve SNDH files | One SNDH file | Host player, one tune | Host player, all tunes | Files for the host player |
|---|---:|---:|---:|---:|---:|
| none | 138,098 | 53,742 | 27,864 | 56,880 | 47,820 |
| `-k2` | 137,870 | 56,470 | 27,944 | 59,608 | 50,548 |
| `-m64` | 135,606 | 57,814 | 29,172 | 60,952 | 52,020 |
| `-dtx5 -k1` | 133,214 | 55,690 | 24,664 | 59,976 | 54,084 |

- Each of the twelve SNDH files has one tune, and the table has their
  sum. The one SNDH file has all twelve tunes. The workspace is in the
  file, so its size is also the memory that it needs.
- The host player is in memory with its workspace and the largest of the
  host tunes, or with all twelve.
- The files for the host player are the player and the twelve host
  tunes.

**Is one tune always smaller with `-m64`?** No. *Hydrophobic Sealant* is
then 20,420 bytes in place of 23,184. Seven of the dumps keep their
size, because their rings have 64 bytes already. Two are 148 and 132
bytes smaller, and two are 40 and 512 bytes larger.

**And with `-dtx5 -k1`?** An SNDH file of one tune is smaller for nine
of the twelve tunes. *Hydrophobic Sealant* is then 20,552 bytes. The
mean play call of the dumps is 51% longer than without flags, and with
`-m64` 6% longer ([the formats](performance.md)).

**Where are DTX4 and DTX6?** They are not among the answers. In DTX4 a
short tune is only slightly smaller than in DTX5. In DTX6 the longest
call is 5% shorter than with `-k2` on one of the eleven dumps, and
longer on the other ten.

## Buffered play

With `-buffered` an SNDH file has a ring for the frames that are ready,
and a larger player. The table is for the tunes of the [conformance
kit](conformance/README.md), each in one SNDH file.

| Features of the tune | Bytes more |
|---|---:|
| no effects | 1,156 |
| effects without these | 3,796 to 7,096 |
| deferred starts | 2,756 |
| mappings, cuts or copies from frame | 8,236 to 8,812 |
| both | 2,780 to 3,200 |
| pitch sources | 6,896 to 10,328 |

## Tunes with the same samples

Three tunes start the same sample of 6,000 bytes. They are the tune
`digidrum.json` of YMXS with a longer sample, and with three titles.

| Output | Memory, all tunes | Memory, one tune | Files |
|---|---:|---:|---:|
| One SNDH file | 19,606 | - | 19,606 |
| Host player and host tunes | 39,956 | 26,836 | 32,644 |
| The same with a bank | 28,130 | 27,026 | 20,818 |

One SNDH file has the sample once. With a [resident
bank](BINARIES.md#7-the-host-player-and-the-host-tune) it is on the disk
once. The memory for one tune then grows by 190 bytes.
