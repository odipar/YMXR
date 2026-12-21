# RhYMe square sync

Timer A copies the frame values to `syncToneA`. The prescaler and count
set the tick rate. The tone period changes every four rows. In this YMXS
version 11 tune, voice A uses sync length 2 on even syncs and 1 otherwise
(YMXS, SPEC.md 1.6, 3.9).

| file | what it is |
|---|---|
| `square-sync.rhs` | the [RhYMe](https://rhyme.st/) song |
| `square-sync.json` | the YMXS structure [RhYMe](https://rhyme.st/) exports from it, version 11 |
| `square-sync.ymxr` | `bin/ymxs-to-ymxr < square-sync.json`, a tune file of version 15 |

`test_ymxr.py -hatari` plays the tune file after the conformance kit's
tunes (tools.md).
