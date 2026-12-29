# Tune sources

Match `.ymxr` and `.rows` files by name in [tunes](tunes). For the
independent exercise, distribute only the [listed files](README.md).

| tune | Source | Title | Composer | Flags | Bytes | SHA256 prefix | Coverage |
|---|---|---|---|---|---|---|---|
| `chambers` | `Chambers of Shaolin 5 - you blew it!.ym` | Chambers of Shaolin: you blew it. | Jochen Hippel | `-dtx3` | 976 | 032bcac046c1d653 | YM6, no effects. Noise and envelope are never heard, so every row leaves R6 and R11 to R13 unset. |
| `circus` | `Circus Attractions  2.ym` | Circus Attractions #2 | Mad Max | `-dtx3` | 316 | 74dd012746e52ae6 | YM5, four frames within a 30-row DTX3 period (DTX, abi.md 1). |
| `plays-once` | `Circus Attractions  2.ym` | Circus Attractions #2 | Mad Max | `-dtx3 -r` | 288 | 2587fe48fda97f85 | Four frames, RR = R. Next call reports -1. |
| `turrican` | `Turrican - world 4-3.ym` | Turrican | Jochen Hippel (Chris Huelsbeck) | `-dtx3` | 3696 | 31e3db34938dc6df | Three marker-ended drums on D. RR = 160. Exact replay beyond ring length. Repeated R13 write. |
| `turrican-2` | `Turrican 2 - world completed 1.ym` | Turrican 2 - World completed | Jochen Hippel (Chris Huelsbeck) | `-dtx3` | 1280 | 88fa8c65334c502a | Six drums before odd RR = 177. A row stops the last. Unit 2 inserts an unset row before RR and doubles the one-row loop. |
| `turrican-2-dtx7` | `Turrican 2 - world completed 1.ym` | Turrican 2 - World completed | Jochen Hippel (Chris Huelsbeck) | `-dtx7` | 1132 | 7fdc3384df69d9e9 | The dump of `turrican-2` in DTX7, at unit 1. R = 178 and RR = 177, without inserted rows. |
| `synergy` | `Synergy Credits.ym` | Synergy Credits Screen. | Scavenger / Synergy | `-dtx3` | 9852 | 03f13c66c809c443 | Nine SIDs on A and D concurrently, six shared. Same-target square replacement preserves place. Separate select and count changes, row stop, fine byte 0 with coarse flag. Unit 2 pads 5,377 rows at end. |
| `preempt` | `Digidrum preempt, built.ym` | Synthetic | Test | `-dtx3` | 1060 | a5fdc90580b82a52 | Drum interrupts SID on the same voice. SID resumes afterwards. Only ticks write R8 during the switch. |
| `retune` | `Retrigger retune, built.ym` | Synthetic | Test | `-dtx3` | 2068 | ea437ade2a455df1 | One-row R13 buzzer restarts on a running timer at a new rate. Select 7. Stop only at wrap. |
| `fine-zero` | `BuiltTunes.fineZero` | none | none | none | 500 | be2f733a3fc8478d | Fine byte 0 on A, B and C, each with the coarse register unset and with it set. R6 falls to 0. The three voices and the noise are heard. |
| `four-timers` | `BuiltTunes.fourTimers` | none | none | none | 1592 | 51b9cdf2074a7516 | A, D, B, C at 60 Hz. Beyond dumps (section 4). Count or select alone, bit 5 alone or with a new source while running, bit 6 alone. Stop with volume or while idle. Repeated source, target set while running for next start, non-volume target. Bit 7 is set in row 1 of the drum, so its second tick ends it. R13 beside buzzer. Repeat to row 2. Unset data. Marked nonzero fine and envelope bytes. |
| `voices` | `BuiltTunes.voices` | none | none | none | 960 | 78530bf206d5269d | Marker on coarse for A (voice) and C (tone), noise period for D, buzzer shape for B. Repeat to 0 or later, or stop at marker. Equal-length switch preserves place. |
| `envelope` | `BuiltTunes.envelope` | none | none | none | 440 | 5e3b6645a5ce0f9a | `setEnvelope` marks R12 (0 to 127), leaving R11 full width. Two columns, repeat above 0 or stop at marker (127 present). Switch while running. Column 13 sets shape during period ticks. After the last tick, one R13 write with both envelope-period-0 flags. |
| `counted` | `BuiltTunes.counted` | none | none | none | 1176 | 88c6b8ef08d7380a | Bit 7 on `setR0` and `setR4` (A), `setR7` (D), `setR11` (B), `setR12` and `setR2` (C). Index bit 31 = 1, offset bits 30 to 0. Marked R8 square. Single row, counted stop, repeat above 0, target for next start and R12 write at stop. |
| `envelope-counted` | `BuiltTunes.envelopeCounted` | none | none | none | 432 | ed3f75919ad4686d | Counted `setEnvelope` with two full bytes. High byte exceeds 127, reaches 255 (periods to 65,535). Repeat above 0 or stop at count. Switch while running. Column 13 sets shape during period ticks. |
| `deferred` | `BuiltTunes.deferred` | none | none | none | 596 | 748dbe8c08a964bb | Control bit 3 on A and C. Fall after loop, place modulo new length with bit 5 clear, cancellation by stop and deferral on idle timer. |
| `mapped` | `ConformanceTest.mapped` | none | none | none | 1880 | a45b35ccafde7de9 | Optional lookups, fades, snapshots and retained mappings. See [Mapped transformations](#mapped-transformations). |
| `cut` | `ConformanceTest.cut` | none | none | none | 468 | ee8b5188a8d44391 | 16-row cut on 32-row triangle. Move two rows per frame, narrow to 8 then 4. |
| `cuts` | `ConformanceTest.cuts` | none | none | none | 592 | d58da3dee064b479 | Repeat inside and outside cut. Whole-table start. Recut during pending deferred start under a play-once cut. |
| `copy-from-frame` | `CopyTest.tune` | none | none | none | 632 | ae855eb258161ee7 | Source S, index 0. A copies `setR13` from row 0, D copies `setVoiceB` from row 1. B runs R10 square. Ticks write R13, R2 and R9. After stops at row 3 the frame writes R2 and R9 at row 0. |
| `sync` | `SyncTest.tune` | none | none | none | 740 | a1389aa2ade7e4ea | Coarse bit 5 syncs all voices or one with period unset. A copies `setToneB`, suppressing frame sync. B runs `setToneC` with a deferred `setR8` drum pending across two C sync rows. |
| `sync-targets` | `SyncTest.targets` | none | none | none | 804 | 27cbe0e34101a7fd | `syncToneA` and `syncToneC` copy from frame on A and C. Two-row `syncToneB` on B. Each tick syncs. Frame sync yields to A while active. |
| `sync-volume` | `SyncTest.volume` | none | none | none | 964 | 84b1d32a5bb75f4d | Identity `syncToneA` square on A. B maps a sample to `setR8` on the same voice. D defers it on `setR10` through another mapping. Frame sync requests include one while A runs. |
| `sync-even` | `SyncTest.lengths` | none | none | none | 708 | 4567455d11534209 | Frame syncs on each voice at lengths 1, 2, 3, 8, 11 and 16 with zero and nonzero fine. Four-row `syncToneA` square on A, two fine zeros, lengths 2, 3 and 16. C length change without sync. |
| `sync-heads` | `SyncTest.ticks` | none | none | none | 944 | 8842edafe436de22 | A and C copy `syncToneA` and `syncToneC`. B runs four-row `syncToneB`. Lengths 1, 2, 3, 8, 9 and 16. Fine goes to 0 and back on A then C. |
| `sync-copies` | `SyncTest.copies` | none | none | none | 1004 | 19510345ff949f9f | Deferred `setR8` drum replaces `syncToneA` copy on A. C switches from `syncToneC` copy to four rows at current place and back. B resets timer and place during four-row `syncToneB`. Frame sets A and C periods during copies. Lengths 1, 8 and 16. |
| `sync-starts` | `SyncTest.starts` | none | none | none | 1216 | f14ee8b6750bee06 | `syncToneA` to `syncToneC` on A to C, three and four rows. Idle starts including after exhaustion. Starts and Retunes reset running timer with or without place reset. Retune without restart. D runs `setR8` square beside C. Lengths 1, 2, 3, 4, 8 and 16. |
| `sync-start-copies` | `SyncTest.startCopies` | none | none | none | 1248 | 4255e10f0cd6e116 | `syncToneA` and `syncToneC` copies start with both, one or neither period register set. Four-row source replaces copy and switches back with timer reset. D runs `syncToneB` beside C. B maps sample and defers start. Lengths 1, 3, 8 and 16. |
| `claims` | `ClaimsTest.tune` | none | none | none | 580 | b4f078069460d870 | YMXS `claims.json`, six rows repeating to 2. Claim C at 1 and 5, restore at 3. Claim and restore D at repeat, claiming after row 1 and after each last row. Implicit A at init. |
| `pitch` | `BuiltTunes.pitch` | none | none | none | 1168 | 79fecf0bb48354e4 | Pitch sources on A (`pitchToneA`), D (`pitchBuzzer`) and B (`pitchToneC`), one of them with two pairs. New notes with coarse bit 1 and 0, another detune, a start at the place of the last source, a place reset alone and with a note, a stop. |
| `pitch-cut` | `BuiltTunes.pitchCut` | none | none | none | 1404 | d85a9899e79c192a | `pitch` with mapping and cut columns, so that the pitch columns begin at 38. C runs `setR10` through a mapping and a cut. |
| `pitch-deferred` | `BuiltTunes.pitchDeferred` | none | none | none | 1488 | 8af0949bd392e136 | `pitch-cut` with cuts on the pitch sources of A and D, which later rows change, and a start on A that waits from one pitch source to the other. B has neither. |
| `wrong-version` | `ConformanceTest.wrongVersion` | none | none | none | 976 | 9754bc2c5bb16872 | Copy of `chambers` with an unsupported version. Expect an empty record. |

### Mapped transformations

| Timer | Target | Transformations before repeat | Operation |
|---|---|---|---|
| A | `setR8` | V15 V12 V9 V6 V3 V0 | Fade, then identity |
| B | `setR9` | V10 V5 V10 V12 V12 | Square, fall, deferred square, remap of the fall. A later start reuses the kept mapping with its mapping column unset. |
| C | `setToneC` | Coarse nibble | Remap before the first start. The start reuses it. Restore identity after the repeat row. |
| D | `setR10` | Two tables | Remap the counted source to the second table, then back after the repeat row. |

| Case | Value |
|---|---:|
| A, rows between remaps | 2 |
| D, maximum key | 255 |
| D, entries | 256 |

The repeat row restarts A, B and C through their initial mappings and
retunes D. D's record reports the kept mapping preserved through the
wrap. The pending start on B retains its captured mapping independently
of the later kept value (SPEC.md 1.10.3, 4.5).
