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
| none | 165,506 | 55,278 | 27,620 | 56,668 | 47,608 |
| `-k2` | 163,846 | 57,990 | 27,728 | 59,380 | 50,320 |
| `-m64` | 163,098 | 59,358 | 28,932 | 60,748 | 51,816 |
| `-dtx5 -k1` | 156,046 | 57,194 | 24,420 | 59,732 | 53,840 |

- Each of the twelve SNDH files has one tune, and the table has their
  sum. The one SNDH file has all twelve tunes. The workspace is in the
  file, so its size is also the memory that it needs.
- The host player is in memory with its workspace and the largest of the
  host tunes, or with all twelve.
- The files for the host player are the player and the twelve host
  tunes.

**Is one tune always smaller with `-m64`?** No. *Hydrophobic Sealant* is
then 22,432 bytes in place of 25,128. Seven of the dumps keep their
size, because their rings have 64 bytes already. Two are 152 and 148
bytes smaller, and two are 36 and 552 bytes larger.

**And with `-dtx5 -k1`?** An SNDH file of one tune is smaller for ten of
the twelve tunes. *Hydrophobic Sealant* is then 22,056 bytes. The mean
play call of the dumps is 51% longer than without flags, and with `-m64`
5% longer ([the formats](performance.md)).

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
| none of these | 6,996 to 7,480 |
| deferred starts | 11,652 |
| mappings, cuts or copies from frame | 12,928 to 15,368 |
| both | 19,640 to 22,716 |

## Tunes with the same samples

Three tunes start the same sample of 6,000 bytes. They are the tune
`digidrum.json` of YMXS with a longer sample, and with three titles.

| Output | Memory, all tunes | Memory, one tune | Files |
|---|---:|---:|---:|
| One SNDH file | 21,574 | - | 21,574 |
| Host player and host tunes | 39,920 | 26,800 | 32,608 |
| The same with a bank | 28,094 | 26,990 | 20,782 |

One SNDH file has the sample once. With a [resident
bank](BINARIES.md#7-the-host-player-and-the-host-tune) it is on the disk
once. The memory for one tune then grows by 190 bytes.
