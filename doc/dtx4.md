# DTX4 against DTX3

DTX4 uses MAAT in place of ST4 for live columns. The rest of the DTX3 tune
layout stays the same. Start with automatic sizing for the rings that
store decoded column data. The writer minimises the combined size of the
packed table and decoder RAM (the state block).

## Summary

**Will DTX4 save memory?** With automatic rings, total file size fell by
0.7% to 9.8% and state blocks by 24.5% to 37.6%, depending on the packing
unit. Four of the ten files grew at unit 2.

**Will it save CPU time?** The mean play call changed by at most 2%.
At unit 2, the peak fell from 9,222 to 8,824 cycles. The first frame
of `square-sync` set both peaks.

**Can I reduce the peak further?** Try `-cap2` to limit the number of
tokens per refill. In the nine-tune comparison the peak fell to 8,198
cycles at unit 2. Total file size rose by 6.7% to 23.1% across settings.

Release 0.28.2 tests cover up to 3,000 frames per tune. See
[DTX5](dtx5.md) for nested calls, [DTX6](dtx6.md) for fewer cycles or
[playback costs](performance.md) for interrupt timing.

## Appendix

[Method and tunes](dtx4/measurements.md) ·
[File sizes](dtx4/measurements.md#the-size-of-the-ten-tunes) ·
[Play calls](dtx4/measurements.md#the-play-call-over-the-ten-tunes) ·
[Copies and caps](dtx4/measurements.md#copies-and-a-cap) ·
[Multi files](dtx4/measurements.md#multi-files)
