# rhyme

Two songs by Steen from RhYMe, a tracker that writes YMXS structures, as
the JSON RhYMe exports. The checks of the buffered player play each
against the plain player (`test_ymxr.py -advance`, `-ticked` and
`-split`), converted through `bin/ymxs-to-ymxr`, after the conformance
kit's tunes, the fixtures under `ym/test` and `ym/square-sync`.

| file | what it is |
|---|---|
| `Dopaminehufter.ymxs` | YMXS version 14: 9,954 rows at 50 Hz and 79 sources; the tune file uses the lookup, bit 5 of its effects |
| `Hydrophobic Sealant.ymxs` | YMXS version 13: 8,064 rows at 50 Hz and 18 sources |
