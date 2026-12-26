# Which displacement does the 68000 read?

The player changes some of its instructions while it runs: it writes a new
displacement into a `move.b d16(pc),d0` shortly before that instruction.
The 68000 reads instructions ahead, so it may already have the old
displacement at that moment. `XPATCH.PRG` tests which one it uses.

In Hatari, with exact cycles, it is the new one in the cases A, H, I and
P below, as the player needs. Run the program on an ST, STE or Mega STE,
and compare its counts with those at the end of this file.

## The cases

Each iteration puts the old displacement back from a register, writes
the new low byte, and reads one byte through the instruction. Case Z is
a control, and writes to a spare byte in place of the displacement.

The new displacement reads an `N` and the old one an `O`. The program
counts both, and any other byte as X.

| case | the store | where it stores | between it and the read |
|---|---|---|---|
| Z | `move.b d16(pc),abs.l` | a spare byte | adjacent |
| A | `move.b d16(pc),abs.l` | the read's displacement | adjacent |
| H | `move.b d16(pc),-(An)` | the read's displacement | a `nop` |
| E | `move.b d16(pc),-(An)` | the read's displacement | adjacent |
| I | `move.b abs.l,abs.l` | the read's displacement | adjacent |
| P | `move.b d16(pc),abs.l` | the read's displacement | adjacent |

Case I has absolute addresses, as the player with `YMXR_PCREL=0`. Case P
has the two instructions of A as a tick handler has them. It selects
register 0 through `$FFFF8800` before the store, writes the byte to
`$FFFF8802`, and reads it back through `$FFFF8800`.

Each case runs at five interrupt levels. At 3, the level of TOS, both
the VBL and the MFP can interrupt, at 4 and 5 only the MFP, and at 6 and
7 neither. On a Mega STE all this runs twice, at 8 MHz without the cache
and at 16 MHz with it (`$FFFF8E21` = 0 and 3). The program then puts the
first value of that register back.

## XPATCH.TXT

Each level's results appear on screen. At exit the program appends
the run to `XPATCH.TXT` in the program folder, in this order.

1. `XPATCH, 50000 iterations a case`
2. Machine cookies, e.g. `_MCH $00010000 STE, _CPU 0`. A missing
   cookie reads `absent` (both if TOS lacks a cookie jar).
3. ROM version, e.g. `TOS 1.62` or `EmuTOS, TOS 1.04 in the header`.
4. On Mega STE each set begins with `8 MHz, the cache off` or
   `16 MHz, the cache on`.
5. Case, level, counts and store per line.

       E4 N=00021 O=49979 X=00000 pc,-(An)

The mouse reappears before writing. At a TOS write-protection alert,
remove protection and select Retry or select Cancel. Check the path
and status on screen.

- `written` indicates success.
- `not written:` precedes a GEMDOS error (-13 on Cancel) or
  `N of M bytes` if the disk filled after Fwrite wrote N bytes.

## Building it

    python3 68k/test/st/build.py

This assembles [XPATCH.S](XPATCH.S) with rmac (`RMAC` or search path).
All optimisations are off to preserve instruction forms. The builder
prints the output path and size. Append a path to override
`68k/test/st/XPATCH.PRG`.

## Running it on an ST

1. Copy `XPATCH.PRG` to a writable floppy or GEMDOS drive. Use the
   same disk on each STF, STE or Mega STE.
2. Launch from the desktop. Avoid mouse and keyboard input until
   `Press a key.` or a TOS alert. At levels 6 and 7 a second byte
   overruns the first while the keyboard ACIA interrupt is masked.
3. Press a key at the prompt to return to the desktop.

## What the counts mean

- **Z** always reads O. Any N or X invalidates the run.
- **A, H, I and P** read N if the CPU fetches the extension word
  after the store, O if before.
- **P** can read X if an interrupt selects another PSG register
  before read-back, as the TOS VBL handler can at level 3.
- **E** fetches before the `-(An)` write. Expect O at 6 and 7.
  At 3 to 5 each interrupt between store and read refills the
  prefetch on return, producing one N.

## The counts under Hatari

`test_ymxr.py -xpatch` ([tools.md 17.1](../../../doc/tools.md)) builds
and runs twice in one folder on a cycle-exact 8 MHz ST in Hatari
2.6.1 (image `TOS`). Both runs must match this table and the console.
Run one creates the file, run two must append. Subtract the other
two counts from the iterations for “the rest”.

| case | levels | N | O | X |
|---|---|---|---|---|
| Z | 3 to 7 | 0 | 50,000 | 0 |
| A | 3 to 7 | 50,000 | 0 | 0 |
| H | 3 to 7 | 50,000 | 0 | 0 |
| E | 3 to 5 | 1 to 99 | the rest | 0 |
| E | 6 and 7 | 0 | 50,000 | 0 |
| I | 3 to 7 | 50,000 | 0 | 0 |
| P | 3 | the rest | 0 | 0 to 99 |
| P | 4 to 7 | 50,000 | 0 | 0 |

Program layout, TOS, boot and interrupt phase vary between runs,
hence the ranges for E at 3 to 5 and P at 3.

## The run kept

`results/XPATCH.TXT` contains two unedited `test_ymxr.py -xpatch`
runs under TOS 2.06 with the settings above. Both matched every
case. This checks patched reads on lookup cores (BINARIES.md 2.1).
Physical ST runs are optional for release.
