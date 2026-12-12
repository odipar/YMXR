# Release 0.38.0 with step 3: a second candidate

The tree ~/git/YMXR-473-main-s3 (branch buffered-473-main-s3 at
origin/main 31e8e37, every change uncommitted) is the prepared release
of ~/git/YMXR-473-main with decision 20's step 3: s3/s3.patch, and the
fix of the first build below, ymxr_mcut. Its 68k/player/*.S equal
~/git/YMXR-473's. Logs are in r3/logs, the texts in r3/release.

## The first build: two calls past the pad's reach

The first `mvn -q test` stopped in the binaries step, exit 1 after 89 s
(logs/mvn1.log):

    binaries: no table cut from YMXR_sndh-defer-map-cb-buf.bin: rmac
    gave player/buffer.S 1783: Error: expression out of range

ymxr_mend's path under a cut called ymxr_xhead, ymxr_xrows and
ymxr_xpass of cut.S with `bsr.w`. To cut the table of a core with the
lookup, the build assembles the core again with a pad of 512 bytes past
each piece in turn (Pieces.cut, twice WIDE_PAD), so a call across a
padded piece reaches 32,255 bytes at most. The patch added 346 bytes
before cut.S in the cores with the deferred start and the lookup, 140
of them between these calls and cut.S.

The distance from each call to its target, in bytes:

| core | call | prepared | with s3.patch | past 32,255 |
|---|---|--:|--:|--:|
| YMXR_sndh-defer-map-cb-buf.bin | ymxr_xpass, line 1783 | 32,156 | 32,296 | 41 |
| YMXR_sndh-defer-map-cb-buf.bin | ymxr_xhead, line 1779 | 32,114 | 32,254 | within, by 1 |
| YMXR_sndh-perf-defer-map-cb-buf.bin | ymxr_xpass, line 1783 | 32,186 | 32,326 | 71 |
| YMXR_sndh-perf-defer-map-cb-buf.bin | ymxr_xhead, line 1779 | 32,144 | 32,284 | 29 |

The checks of s3/notes.md assemble each buffered core without a pad, so
they passed. The partial build's 40 files of go/binaries/data were
copied back from the prepared release before the fix.

The fix moved the path to a separate routine, ymxr_mcut, before
ymxr_bkrows in buffer.S; pad/padall.sh scans every word branch across a
piece's end in the 32 buffered cores. cutbuf.sh, Pieces.cut of each
buffered core one after another (logs/cut-buf-YMXR-473-main-s3.log):
32 cut, 0 failed, 156 s.

## Files changed beyond the patch

| file | change |
|---|---|
| go/binaries/data | the 24 buffered cores with the deferred start or the lookup and their 24 tables, as the build writes them; every other binary keeps its bytes |
| doc/BINARIES.md 2.1 | `YMXR_sndh-defer-map-buf.bin` 14,168 bytes larger than `YMXR_sndh-defer-map.bin`, 13,820 before: BinariesTest.aBufferedTwinIsTheSizeTheDocumentReads failed on it |
| doc/performance.md, A buffered core | five rows of the kit's table, the advance's ranges over the call without the ring, and the sentence of the bound: `mapped` is within it at most |
| doc/buffered.md | `sync-copies`' advance, and the sentence of the tolerance with `copy-from-frame` alone |
| src/test/java/org/ymxr/BufferedDocTest.java | theBoundOfSplitIsTheRigs reads the sentence of one tune past the bound, `copy-from-frame` on average, and requires each row of A buffered core within the bound at most by the sum of its two maxima |
| doc/RELEASES.md, 0.38.0 | the step 3 sentence, and the sentence of the tolerance with `copy-from-frame` alone |

The figures of doc/buffered keep their bytes: r3/svgfig.py, a copy of
s5/fig/svgfig.py, draws the same three from the new tables.

## The figures

`-split` (run-rig.sh): `ym/test` on the cores without the deferred
start and the lookup, exit 0 (50 s, logs/split-test.log); the seven kit
tunes under `-defer -map`, exit 0 (72 s, logs/split-kit.log); `ym/test`
at `YMXR_FLAGS=-period4`, exit 0 (44 s, logs/split-q4.log). The eleven
at a Q of 1 and of 4 count the prepared release's figures, and F is
398 cycles in each run. Of the kit, five rows change, in the advance
alone:

| tune | figure | prepared | step 3 |
|---|---|--:|--:|
| deferred | the advance on average | 1,695 | 1,719 |
| deferred | the advance at most | 4,516 | 4,560 |
| mapped | the advance on average | 2,617 | 2,610 |
| mapped | the advance at most | 7,774 | 7,674 |
| cuts | the advance on average | 3,737 | 3,760 |
| cuts | the advance at most | 5,530 | 5,642 |
| sync | the advance on average | 4,494 | 4,521 |
| sync-copies | the advance on average | 5,998 | 6,004 |

The figures the documents and the texts cite from them:

| figure | where | prepared | step 3 |
|---|---|--:|--:|
| the kit's advance over the call without the ring on average, least | performance.md | 246 | 268 |
| the same, most | performance.md | 733 | 733 |
| the kit's advance over the call without the ring at most, least | performance.md | 130 | 242 |
| the same, most | performance.md | 1,518 | 1,418 |
| `sync-copies`' advance under the call without the ring on average | performance.md | 535 | 529 |
| `sync-copies`' advance on average | buffered.md | 5,998 | 6,004 |
| `mapped` past the bound at most | performance.md, buffered.md, RELEASES.md | 24 | within it, about 80 under |
| `copy-from-frame` past the bound on average | performance.md, buffered.md, RELEASES.md | 73 | 73 |
| `YMXR_sndh-defer-map-buf.bin` over `YMXR_sndh-defer-map.bin`, bytes | BINARIES.md 2.1 | 13,820 | 14,168 |

Measured again and unchanged: `YMXR_sndh-buf.bin` 3,376 bytes over
`YMXR_sndh.bin`, the same bytes; on Synergy Credits the play call 418
and 1,044 and the advance 2,159; on `sync` the play call 493; at a Q of
4 on Synergy Credits the advance 1,868 and 8,156; `FRAME_MAX`; the
program stubs.

The two recut tunes under `-split -defer -map` (logs/split-recut.log,
29 s), the two calls over the call without the ring at most, from the
run's percentage: 5,084 against the bound's 5,287 on the tune of
deferred starts through a transformation recut while pending, and
4,593 against 4,660 on the tune of recuts while a start is pending, as
s3/notes.md reads. On average both stay past the bound, 1,667 and 1,486
against 1,063 and 1,036, so the run exits 1, as s3/notes.md lists under
Other targets. The texts round the first to about 5,100.

## Checks

The checks after the documents (logs; rel-summary.txt for the script):

| check | exit | time | result |
|---|---|--:|---|
| `mvn -q test`, before the documents | 1 | 817 s | 497 run, 106 skipped, 1 failure: BinariesTest.aBufferedTwinIsTheSizeTheDocumentReads, 13,820 against 14,168 (mvn2.log) |
| cutbuf.sh | 0 | 156 s | 32 cut, 0 failed |
| BufferedDocTest, BinariesTest, ConsistencyTest, LinkTest, HouseStyleTest and GlossaryTest | 0 | 100 s | 130 tests, after the documents (doctests.log) |
| suite, `bin/suite '-Dtest=!RigCallsTest'` | 0 | 644 s | 386 tests, 0 skipped |
| stub | 0 | 141 s | |
| hatari | 0 | 368 s | |
| clock | 0 | 6 s | |
| mixed-clock | 0 | 2 s | |
| cost | 1 | 14 s | as the prepared release: Synergy Credits 1942/3560/4688 against 1932/3528/4528, Turrican - world 4-3 1586/3608/4572 against 1573/3584/4560, where the prepared release's run measured 1587 on average |
| xpatch | 0 | 14 s | |
| refill | 0 | 269 s | |
| cycles-abs | 0 | 225 s | |
| cycles-map | 1 | 335 s | the prepared release's output line for line: A remap at the frame reads 0 to 40 and 0 to 92, where the rig counts 10 to 50 and 10 to 70 |
| ring | 0 | 45 s | |
| rig-none, `-Drig.parallel=2` | 0 | 656 s | 15 tests, 0 skipped |
| rig-cores | 0 | 2,085 s | 64 tests, 0 skipped |
| rig-linked | 0 | 794 s | 16 tests, 0 skipped |
| rig-generated | 0 | 301 s | 16 tests, 0 skipped |
| publish, into r3/dist | 0 | 28 s | the seven zips and MANIFEST.txt; each zip 11 to 55 KB larger than s5/dist's, the buffered cores in the tools |
| the six document tests again, after the last edit of RELEASES.md | 0 | 156 s | 130 tests (doctests2.log) |
| `-split -defer -map` of the seven again | 0 | 107 s | each row equals performance.md's (split-kit-check.log) |

The script ran from 05:57 to 07:36, 99 minutes. `-cost` and `-cycles
-map` fail as in the prepared release and in 0.37.0 on this Mac
(stage5-impl.md, The release); every other step exits 0. `-refill` and
`-cycles -abs` exit 0 in the first run, since the tree has the rename of
near_flag.

## The texts

r3/release/commit-message.txt, pr-body.md and releases-entry.md, from
s5/release's:

- the step 3 result in the list of changes: a recut while a start is
  pending appends an entry that the next advance replays, and the frame
  of two such recuts is about 5,100 cycles over the call without the
  ring, within the bound's 5,287 at most, against about 13,800 without
  the entry; in the commit message and the PR body, the move to
  ymxr_mcut as well;
- `mapped` within the bound at most, `copy-from-frame` 73 past it on
  average;
- Left to a later version: z1 to z4, and on average the two cut tunes
  and copy-from-frame-replaced, in place of the whole of step 3;
- the counts and the times of the checks above.

RELEASES.md's 0.38.0 entry is releases-entry.md.

## Ready in r3

- release-checks.sh: s5's script with T the work tree, L r3/logs, OUT
  r3/dist and `-Drig.parallel=2`.
- run-rig.sh: one rig run from the work tree into r3/logs.
- cutbuf.sh TREE: Pieces.cut of each of the 32 buffered cores of TREE,
  one after another, through cutbuf/org/ymxr/CutAll.java; exit 1 where
  one fails.
- splitdocs.py TREE LOG...: the rows of `-split`'s logs into
  performance.md, and the figures the prose cites from them.
- svgfig.py: s5/fig/svgfig.py.
