# RhYMe square sync

This song tests the sync of a square wave at ticks. Timer A plays copy
from frame on `syncToneA`, so that each tick begins the wave of voice A
again. The rate of the timer is therefore the pitch that is heard, and
the tone period, which changes every four rows, is the colour of the
sound. In the rows where `evenSyncs` is 1 a sync has length 2, and in
the others length 1 (YMXS, SPEC.md 1.6, 3.9).

| file | what it is |
|---|---|
| `square-sync.rhs` | the [RhYMe](https://rhyme.st/) song |
| `square-sync.json` | the YMXS structure [RhYMe](https://rhyme.st/) exports from it, version 11 |
| `square-sync.ymxr` | `bin/ymxs-to-ymxr -dtx3 < square-sync.json`, a tune file of version 15 |

`test_ymxr.py -hatari` plays the tune file after the conformance kit's
tunes (tools.md).
