# Binary sources

Match each [binary](files) to its [reference record](records) by
file name. The command column identifies historical tools where
the version affects the layout.

| File | Command | Input | Bytes | SHA256 prefix | Coverage |
|---|---|---|---|---|---|
| `set.ymxr` | `bin/ymxr-multi -nCircus -nOnce circus.ymxr plays-once.ymxr` | two tunes of the other kit | 884 | 273dfac2c9156b44 | the entries, the names and the tune files of 0.2, and a name of six and one of four, so the names end on an odd byte and tune file 1 is aligned past them |
| `one.ymxb` | `bin/ymxr-bind < plays-once.ymxr` | `plays-once.ymxr` | 1844 | 22ac741d919320fe | a bound tune written alone: the field at 16 above 0 and the image last (1.3), and a tune of no sources, whose index is empty |
| `one.snd` | `bin/ymxr-sndh -tOnce` | `plays-once.ymxr` | 8232 | b159684cd4f59f34 | one subtune that plays once, so FRMS reads its row count; no composer and no names, so COMM and !#SN are absent; the clock tag TC |
| `two.snd` | `bin/ymxr-sndh -tTwo -cJochen Hippel` | `set.ymxr` | 8712 | 82d8aeacdff4c147 | two subtunes sharing one image, a composer, the !#SN names, FRMS of a tune that repeats beside one that plays once, and a pad before FRMS |
| `timers.snd` | `bin/ymxr-sndh -tTimers` | `four-timers.ymxr` | 40686 | 78c297fd2472a0b9 | a set claiming all four timers at 60 Hz: FLAG ~abcdy and the clock tag !V (3.2), and a subtune of five sources, so the index of 1.2 is read |
| `perf.snd` | `bin/ymxr-sndh -tWatched -perf` | `plays-once.ymxr` | 8288 | 5e18d60552578fd9 | the core with the raster monitor in: bit 0 of the flags word (2.3), and the VBL named as the clock |
| `abs.snd` | `bin/ymxr-sndh -tAbsolute -abs` | `plays-once.ymxr` | 8148 | e57488e71e900232 | the core whose ticks read an absolute address: bit 2 of the flags word clear, where every other file of the kit has it set |
| `two.prg` | `bin/ymxr-prg -r2000` | `two.snd` | 10514 | 4f7a325cf26ad1c7 | a program of 2,000 rows: the PRG header, the stub's descriptor with bit 1 clear, and the SNDH file at the stub's end |
| `timers.prg` | `bin/ymxr-prg -vbl` of release 0.4.10 | `timers.snd` of release 0.4.10 | 47132 | fd72d82d54186908 | a program playing from the VBL: bit 1 of the stub's flags word (4.3), and rows 0, which plays until a key stops it, its stub of descriptor version 1 |
| `armed.prg` | `bin/ymxr-prg -vbl` of release 0.4.11 | `timers.snd` of release 0.4.10 | 47142 | f88fff3c0b29a616 | a stub of descriptor version 2: the prescaler, the count and the ticks of the timer 4.10 picks for 60 Hz, 5, 160 and 240, where `timers.prg` is 0.4.10's and ends its descriptor at the core's offset |
| `named.ymxr` | `bin/ymxr-multi -nNaïve -nÜbung` | two tunes of the other kit | 888 | ea8f5943d78b4783 | names with characters above $7E, which the record escapes `\uXXXX` (6.1) |
