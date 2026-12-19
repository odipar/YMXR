# RhYMe square sync

Timer A uses copy from frame on `syncToneA`. Prescaler and count changes
set its rate. The period changes every four rows. In YMXS version 11,
voice A uses length 2 on even syncs and 1 elsewhere (YMXS, SPEC.md 1.6,
3.9).

| file | what it is |
|---|---|
| `square-sync.rhs` | the RhYMe song |
| `square-sync.json` | the YMXS structure RhYMe exports from it, version 11 |
| `square-sync.ymxr` | `bin/ymxs-to-ymxr < square-sync.json`, a tune file of version 15 |

`test_ymxr.py -hatari` plays the tune file after the conformance kit's
tunes (tools.md).
