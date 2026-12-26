# Binary sources

Match [binaries](files) to [records](records) by name. The files are
from older releases, with the tunes of that release: `set.ymxr`,
`one.ymxb` and `named.ymxr` from 0.5.1, `abs.snd`, `one.snd`,
`perf.snd`, `timers.snd`, `two.snd` and `two.prg` from 0.11.0, and the
files for a host from 0.44.0. `rates.prg` is from commit 1df9bf68. A
later tool can write another file with the same command. The command of
`perf.snd` needs a release before 0.42.0, because later tools are
without `-perf`. For new files use `-raster -vbl` for coloured ticks and
a VBL clock. See [display options](../tools.md#13-ymxr-prg).

| File | Command | Input | Bytes | SHA256 prefix | Coverage |
|---|---|---|---|---|---|
| `set.ymxr` | `bin/ymxr-multi -dtx3 -nCircus -nOnce circus.ymxr plays-once.ymxr` | two tunes of the other kit | 884 | 273dfac2c9156b44 | Entries, names and tunes (0.2). Names of length six and four end where tune 1 begins. |
| `one.ymxb` | `bin/ymxr-bind < plays-once.ymxr` | `plays-once.ymxr` | 1844 | 22ac741d919320fe | Standalone binding (1.3). Positive offset at 16, empty source index, image last. |
| `one.snd` | `bin/ymxr-sndh -tOnce` | `plays-once.ymxr` | 8232 | b159684cd4f59f34 | One pass. FRMS = rows, clock TC, COMM and !#SN absent. |
| `two.snd` | `bin/ymxr-sndh -tTwo -cJochen Hippel` | `set.ymxr` | 8712 | 82d8aeacdff4c147 | Shared image, composer, !#SN names, pad before FRMS, repeat and single pass. |
| `timers.snd` | `bin/ymxr-sndh -tTimers` | `four-timers.ymxr` | 40686 | 78c297fd2472a0b9 | All four timers at 60 Hz. FLAG ~abcdy, clock !V (3.2), five indexed sources (1.2). |
| `perf.snd` | `bin/ymxr-sndh -tWatched -perf` | `plays-once.ymxr` | 8288 | 5e18d60552578fd9 | Raster monitor (bit 0, 2.3), VBL clock. |
| `abs.snd` | `bin/ymxr-sndh -tAbsolute -abs` | `plays-once.ymxr` | 8148 | e57488e71e900232 | Absolute tick reads. Only core with bit 2 clear. |
| `two.prg` | `bin/ymxr-prg -r2000` | `two.snd` | 10514 | 4f7a325cf26ad1c7 | PRG header, 2,000 rows, stub bit 1 clear, SNDH after stub. |
| `timers.prg` | `bin/ymxr-prg -vbl` of release 0.4.10 | `timers.snd` of release 0.4.10 | 47132 | fd72d82d54186908 | VBL (stub bit 1, 4.3), 0 rows (until key), descriptor version 1. |
| `armed.prg` | `bin/ymxr-prg -vbl` of release 0.4.11 | `timers.snd` of release 0.4.10 | 47142 | f88fff3c0b29a616 | Descriptor version 2 adds 60 Hz settings after core offset (4.10). Prescaler 5, count 160, 240 ticks/s. |
| `rates.prg` | `bin/ymxr-prg -tRates -r2000` | `plays-once.ymxr` at 50 Hz, `deferred.ymxr` at 60 Hz and `plays-once.ymxr` at 124 Hz (byte 7), as a set | 16526 | bb8deb579082ee8c | Subtunes with different rates (stub bit 7, 4.15). Clock of each subtune, the second on Timer D. |
| `named.ymxr` | `bin/ymxr-multi -dtx3 -nNaïve -nÜbung` | two tunes of the other kit | 888 | ea8f5943d78b4783 | Names above $7E escaped as `\uXXXX` (6.1). The names end two bytes before tune 1. |
| `bank.ymi` | `bin/ymxr-sndh -bank` | the kit tunes `four-timers`, `mapped`, `retune`, `sync-heads` and `sync-starts`, in this order | 76 | 5bc3bdf5bb8e3cfa | Resident bank (7.7). Tables of one and two columns, one with an odd number of rows. |
| `player.bin` | `bin/ymxr-sndh -host -usebank.ymi` | the same five tunes | 29258 | 5fe3b23f7a9df314 | Host player (7.1) that can use a bank. Page area, room and reader, subtune table before the core. |
| `banked.ymt` | `bin/ymxr-bind -host -usebank.ymi` | `mapped.ymxr` | 1944 | f1c4e52267514495 | Host tune of version 2 (7.2). One source of five in the bank, and a transformation block. |
| `cuts.ymt` | `bin/ymxr-bind -host -lazy` | `cuts.ymxr` | 624 | 04ab3c5e3317c589 | Host tune of version 1. Empty claim list, and the cut index of version 11. |
