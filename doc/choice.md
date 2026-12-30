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
| none | 136,786 | 53,438 | 27,560 | 56,576 | 47,516 |
| `-k2` | 136,558 | 56,166 | 27,640 | 59,304 | 50,244 |
| `-m64` | 134,294 | 57,510 | 28,868 | 60,648 | 51,716 |
| `-dtx5 -k1` | 131,902 | 55,386 | 24,360 | 59,672 | 53,780 |

- Each of the twelve SNDH files has one tune, and the table has their
  sum. The one SNDH file has all twelve tunes. The workspace is in the
  file, so its size is also the memory that it needs.
- The host player is in memory with its workspace and the largest of the
  host tunes, or with all twelve.
- The files for the host player are the player and the twelve host
  tunes.

**Is one tune always smaller with `-m64`?** No. *Hydrophobic Sealant* is
then 19,956 bytes in place of 22,720. Seven of the dumps keep their
size, because their rings have 64 bytes already. Two are 148 and 132
bytes smaller, and two are 40 and 512 bytes larger.

**And with `-dtx5 -k1`?** An SNDH file of one tune is smaller for nine
of the twelve tunes. *Hydrophobic Sealant* is then 20,088 bytes. The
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
| effects without these | 3,796 to 7,600 |
| deferred starts | 2,756 |
| mappings, cuts or copies from frame | 8,392 to 9,192 |
| both | 2,780 to 3,200 |
| pitch sources | 7,276 to 10,708 |

## Tunes with the same samples

Three tunes start the same sample of 6,000 bytes. They are the tune
`digidrum.json` of YMXS with a longer sample, and with three titles.

| Output | Memory, all tunes | Memory, one tune | Files |
|---|---:|---:|---:|
| One SNDH file | 19,462 | - | 19,462 |
| Host player and host tunes | 39,812 | 26,692 | 32,500 |
| The same with a bank | 27,986 | 26,882 | 20,674 |

One SNDH file has the sample once. With a [resident
bank](BINARIES.md#7-the-host-player-and-the-host-tune) it is on the disk
once. The memory for one tune then grows by 190 bytes.
