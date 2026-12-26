# DTX4 against DTX3

DTX4 packs the changing columns of a tune with MAAT, where DTX3 uses
ST4. The rest of the file is the same. Leave the size of the rings, the
buffers for unpacked data, to the tool at first. It chooses the size for
which the packed table and the memory of the decoder, its state block,
are smallest together. The [questions in the README](../README.md#choice)
lead to DTX7 or DTX5.

    ymxs-to-ymxr -dtx4 < tune.ymxs > tune.ymxr

## Summary

**Will DTX4 save memory?** Yes, on the ten tunes together. With
automatic rings the files were 0.7% to 9.8% smaller, depending on the
packing unit, and the state blocks 24.5% to 37.6%. At unit 2 four of the
ten files were larger than before.

**Will it save CPU time?** Hardly. With automatic rings the mean play
call changed by at most 2%. At unit 2 the longest call fell from 9,222
to 8,824 cycles. In both formats that is the first frame of
`square-sync`.

**Can I reduce the peak further?** Try `-cap2`, which limits the number
of tokens that one refill reads. On nine tunes the longest call fell to
8,198 cycles at unit 2. The files became 6.7% to 23.1% larger, depending
on the other settings.

The figures are from release 0.28.2, for at most 3,000 frames of each
tune. See [DTX5](dtx5.md) for nested calls, [DTX6](dtx6.md) and
[DTX7](dtx7.md) for fewer cycles or [playback costs](performance.md) for
interrupt timing.

## Appendix

[Method and tunes](dtx4/measurements.md) ·
[File sizes](dtx4/measurements.md#the-size-of-the-ten-tunes) ·
[Play calls](dtx4/measurements.md#the-play-call-over-the-ten-tunes) ·
[Copies and caps](dtx4/measurements.md#copies-and-a-cap) ·
[Multi files](dtx4/measurements.md#multi-files)
