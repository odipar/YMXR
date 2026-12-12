# Release 0.38.0 with step 3: a second candidate

The tree ~/git/YMXR-473-main-s3 (branch buffered-473-main-s3 at
origin/main 31e8e37, every change uncommitted) is the prepared release
of ~/git/YMXR-473-main with s3/s3.patch applied: buffer.S, deferred.S
and lookup_start.S. Logs are in r3/logs.

## Result

The candidate does not build. `mvn -q test` stops in the binaries step,
exit 1 after 89 s (logs/mvn1.log):

    binaries: no table cut from YMXR_sndh-defer-map-cb-buf.bin: rmac
    gave player/buffer.S 1783: Error: expression out of range

The task requires a stop at a failure of another kind than a figure, so
steps 2 to 5 were not run. bin/suite, the first step of the check
script, runs the same build and would stop at the same line. The
documents, the release texts and RELEASES.md are the prepared release's.

## The cause

ymxr_mend's path under a cut (buffer.S 1773 to 1789, under
`.if YMXR_MAP`) calls ymxr_xhead, ymxr_xrows and ymxr_xpass of cut.S
with `bsr.w`. To cut the table of a core with the lookup, the build
assembles the core again with a pad of 512 bytes past each piece in
turn (Pieces.cut, twice WIDE_PAD), so a call across a padded piece
reaches 32,255 bytes at most. In the cores with the deferred start and
the lookup the patch adds 346 bytes before cut.S, 140 of them between
these calls and cut.S.

The distance from each call to its target, in bytes:

| core | call | prepared | with step 3 | past 32,255 |
|---|---|--:|--:|--:|
| YMXR_sndh-defer-map-cb-buf.bin | ymxr_xpass, line 1783 | 32,156 | 32,296 | 41 |
| YMXR_sndh-defer-map-cb-buf.bin | ymxr_xhead, line 1779 | 32,114 | 32,254 | within, by 1 |
| YMXR_sndh-perf-defer-map-cb-buf.bin | ymxr_xpass, line 1783 | 32,186 | 32,326 | 71 |
| YMXR_sndh-perf-defer-map-cb-buf.bin | ymxr_xhead, line 1779 | 32,144 | 32,284 | 29 |

Both trees, assembled with `-dYMXR_PADSIZE=512 -dYMXR_PAD_sync_1=1`
and the defines of the first core: the prepared release assembles, and
this tree fails at line 1783. Pieces.cut on each of the 32 buffered
cores, one after another (logs/cut-buf-YMXR-473-main-s3.log, 143 s): 30
cut, and the two cores of the table fail. A fix moves the two calls 71
bytes or more nearer their targets, or reaches cut.S through a routine
nearer it; the patch is the place for either.

The checks of s3/notes.md assemble each buffered core without a pad, so
they pass on this tree.

## The work tree

The failed build had written 40 files of go/binaries/data, the 20
buffered cores before the failing one and their tables
(logs/data-restored.txt). They were copied back from the prepared
release, so the tree differs from it in the three files of the patch
alone. target/ has the output of the failed build.

## Figures for a later pass

The sizes the build reported before it stopped, against
s5/logs/pass6-mvn2.log, and the four cores after the failing one
assembled with rmac:

| buffered cores | bytes more than in the prepared release |
|---|--:|
| without the deferred start and without the lookup | 0 |
| with the lookup alone | 2 |
| with the deferred start alone | 138 |
| with the deferred start and the lookup | 346 |

`YMXR_sndh-buf.bin` keeps its bytes, so the 3,376 of BINARIES.md 2.1
and of the RELEASES.md entry remain. `YMXR_sndh-defer-map-buf.bin` is
61,376 bytes, 14,166 more than `YMXR_sndh-defer-map.bin`, where
BINARIES.md 2.1 reads 13,820. The figures of `-split` were not measured.

## Checks

| check | result |
|---|---|
| `mvn -q test` | exit 1, 89 s: the table cut of YMXR_sndh-defer-map-cb-buf.bin |
| Pieces.cut of the 32 buffered cores | 30 cut, 2 out of range, 143 s |
| the check script | not run |
| grep for the private songs in the tree and r3 | 0 files |

## Ready in r3

- release-checks.sh: s5's script with T the work tree, L r3/logs, OUT
  r3/dist and `-Drig.parallel=2`.
- run-rig.sh: one rig run from the work tree into r3/logs.
- svgfig.py: s5/fig/svgfig.py, which writes the prepared release's three
  figures byte for byte from its performance.md.
