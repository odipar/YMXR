# Listening guide: the plain player against following (odipar/YMXR#473)

Each pair plays one tune twice from its first frame. `_plain` is the plain core under the
rig's timers. `_following` is the same core with each frame-time read of whether a timer
counts, or of a timer's vector, made to return following's value (pass 3a's rule as
exact.py computes it) where that value differs. Both files of a pair cover the same span,
start at the same time and have the same gain: 44.1 kHz, 16 bits, one channel, rendered by
RhYMe's YM2149 model with its STF mixing table and Authentic output stage. Times below are
seconds from the start of the file. Peak and RMS are of following minus plain, full scale
1.0; the RMS of the plain file is beside them for comparison.

## Pairs that differ

### deferred (kit), voice A

| pair | span | where it differs | difference peak, RMS (in the spans) | plain RMS |
|---|---|---|---|---|
| `deferred_f12_plain.wav`, `deferred_f12_following.wav` | 0 to 2.24 | 0.256 to 0.602, 1.216 to 1.562, 2.176 to the end | 0.083, 0.013 (0.021) | 0.096 |
| `deferred_f12_voiceA_plain.wav`, `deferred_f12_voiceA_following.wav` | 0 to 2.24, voice A alone | as above | 0.083, 0.013 (0.022) | 0.058 |
| `deferred_long_plain.wav`, `deferred_long_following.wav` | 0 to 10 | 0.256 + 0.96 k to 0.602 + 0.96 k, k = 0 to 10 | 0.085, 0.013 (0.021) | 0.091 |

What to listen for: at 0.256 s the plain file starts a note on voice A, a 356 Hz square whose
volume steps 10, 5, 1 every 16.3 ms (a 20 Hz flutter) to 0.42 s, then stays at volume 5 to
0.602 s. In the following file voice A is silent over those 0.35 s. The fall at 0.602 s
(volume 15 to 0 in 30 ms) and voice B play the same in both. The note is missing once in
every 0.96 s pass of the tune. The waveforms differ from 0.25 to 0.63 s: the 30 ms past
0.602 s is the decay of the output stage's coupling filter.

### sync (kit), voice C

| pair | span | where it differs | difference peak, RMS (in the spans) | plain RMS |
|---|---|---|---|---|
| `sync_f7_plain.wav`, `sync_f7_following.wav` | 0 to 2.14 | pitch: 0.14 to 0.22, then every 0.32 (0.46, 0.78, 1.10, 1.42, 1.74, 2.06); phase: 0.14 to 0.56, 0.78 to 1.20, 1.42 to 1.84, 2.06 to the end | 0.659, 0.267 (0.337) | 0.299 |
| `sync_f7_voiceC_plain.wav`, `sync_f7_voiceC_following.wav` | 0 to 2.14, voice C alone | as above | 0.691, 0.361 (0.461) | 0.264 |
| `sync_long_plain.wav`, `sync_long_following.wav` | 0 to 10 | pitch: 0.14 + 0.32 k for 0.08, k = 0 to 30 | 0.670, 0.276 (0.341) | 0.297 |

What to listen for: voice C glides down from 223.0 Hz (period 562) to 217.2 Hz (577) and
returns to 223.0 Hz with a restart of its square at 0.14 s in the plain file. In the
following file the return comes 80 ms late, at 0.22 s, and without the restart: voice C
plays 46 cents flat for 80 ms in each 0.32 s pass. Voices A and B are the same in both files.
From 0.22 s the two voice C squares are at the same pitch but at another phase until both
files restart the square (0.54 s), which makes the large waveform difference above. The
spectra of voice C alone (2,048-sample blocks) differ by more than 10% only from 0.11 to
0.26 s around each 80 ms span: listen to the solo pair to hear whether the phase offset is
audible.

## Pairs that are identical, sample for sample

Following's value differs from the plain player's at a read in each of these tunes, and the
two runs write the same chip and MFP values for 1,000 frames (20 s). Each pair starts at 0
and ends 2 s past the frame of the first such read.

| pair (`<stem>_plain.wav`, `<stem>_following.wav`) | first read where following differs | plain RMS |
|---|---|---|
| `cuts_f3` | frame 3 (0.06 s), effect 0: the recut's read of whether Timer A counts, the start's read of its vector | 0.204 |
| `sync-copies_f13` | frame 13 (0.26 s), effect 0: copy from frame's read of whether Timer A counts | 0.295 |
| `sync-start-copies_f9` | frame 9 (0.18 s), effect 2: copy from frame's read of whether Timer B counts | 0.299 |
| `lookup-remap-stopped-timer_f14` | frame 14 (0.28 s), effect 2: the reset remap's read of Timer B | 0.029 |
| `lookup-new-mapping-placereset-clear_f24` | frame 24 (0.48 s), effect 0: the reset remap's read of Timer A | 0.078 |
| `map-v2_f3`, `map-v4_f3`, `map-v5_f3`, `map-v6_f3`, `map-v8_f3` | frame 3 (0.06 s), effect 0: the reset remap's read of Timer A | 0.042 |
| `crafted-gapped_f4` | frame 4 (0.08 s), effect 0: the remap's read of Timer A | 0.008 |
| `crafted-drifting_f6` | frame 6 (0.12 s), effect 0: the remap's read of Timer A | 0.009 |

On an STE the YM2149 and the MFP run at the clocks of the ST, so the writes and the
differences above are the same. The STE's output stage (the LMC1992 and the DMA sound mixed
in) is left out of the renders.

## Heard

The user listened to the pairs: only the deferred pair differs audibly,
the note left out on voice A. The sync pair, voice C 46 cents flat for
80 ms and its phase after, sounds equal, as every other pair does.
