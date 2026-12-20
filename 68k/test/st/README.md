# Which displacement does the 68000 read?

`XPATCH.PRG` checks whether a `move.b d16(pc),d0` uses the old or
new displacement after a nearby store. The 68000 can fetch the
extension word before the store changes it.

Hatari's cycle-exact 68000 reads the new displacement in cases A, H,
I and P below. Compare the counts at the end of this file with those
from an ST, STE or Mega STE.

## The cases

Restore the old displacement from a register, store the key and read one
byte. Case Z stores to a spare byte as a control. Other cases overwrite
the displacement's low byte.

N counts new `N` bytes, O old `O` bytes and X all others.

| case | the store | where it stores | between it and the read |
|---|---|---|---|
| Z | `move.b d16(pc),abs.l` | a spare byte | adjacent |
| A | `move.b d16(pc),abs.l` | the read's displacement | adjacent |
| H | `move.b d16(pc),-(An)` | the read's displacement | a `nop` |
| E | `move.b d16(pc),-(An)` | the read's displacement | adjacent |
| I | `move.b abs.l,abs.l` | the read's displacement | adjacent |
| P | `move.b d16(pc),abs.l` | the read's displacement | adjacent |

I uses absolute addresses like `YMXR_PCREL=0`. P uses A's instruction
pair in a PSG tick handler. Select register 0 via `$FFFF8800` before
the store, write the byte to `$FFFF8802` and read it back via `$FFFF8800`.

Each case starts at TOS level 3 (VBL and MFP interrupts), then runs
at 4 and 5 (MFP only), then 6 and 7 (both masked). On Mega STE,
`$FFFF8E21` selects 8 MHz without cache (0), then 16 MHz with cache
(3). Restore its initial value after both runs.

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
