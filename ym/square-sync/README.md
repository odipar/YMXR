# RhYMe square sync

This song uses copy from frame on `syncToneA`. Timer A changes rate
as the prescaler and count change. The tone period changes every four
rows. In the exported YMXS version 11 file, an even sync selects
length 2 for voice A. Other rows use length 1 (YMXS, SPEC.md 1.6, 3.9).

| file | what it is |
|---|---|
| `square-sync.rhs` | the RhYMe song |
| `square-sync.json` | the YMXS structure RhYMe exports from it, version 11 |
| `square-sync.ymxr` | `bin/ymxs-to-ymxr < square-sync.json`, a tune file of version 15 |

`test_ymxr.py -hatari` plays the tune file after the conformance kit's
tunes (tools.md).
