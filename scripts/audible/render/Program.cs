// Renders timed YM2149 writes to a mono 16-bit WAV with RhYMe's chip model,
// its measured mixing table and its Authentic output stage.
// Usage: render writes.txt out.wav startMfp endMfp [sampleRate [channel mask, 7 all]]
// writes.txt: one write a line, "time register value", time in MFP cycles
// from frame 0, in order. The chip runs from time 0; the WAV covers
// [startMfp, endMfp).
using System.Globalization;
using RhYMe.Audio.Rendering;
using RhYMe.Core.Engine;
using RhYMe.Emulation.Ym2149;

var inv = CultureInfo.InvariantCulture;
var writes = new List<(double Tick, int Reg, int Value)>();
foreach (var line in File.ReadLines(args[0]))
{
    var p = line.Split(' ', StringSplitOptions.RemoveEmptyEntries);
    if (p.Length < 3) continue;
    var tMfp = double.Parse(p[0], inv);
    writes.Add((tMfp * AtariStHardware.YmFclk / AtariStHardware.MfpClock, int.Parse(p[1]), int.Parse(p[2])));
}
var start = double.Parse(args[2], inv);
var end = double.Parse(args[3], inv);
var rate = args.Length > 4 ? int.Parse(args[4]) : 44100;
var mask = args.Length > 5 ? int.Parse(args[5]) : 7;

var psg = new Ym2149Psg();
var over = 4 * (int)Math.Ceiling(AtariStHardware.YmMasterClock / 8f / rate);
var chain = OutputStageChains.Create(OutputStage.Authentic, over);
chain.Prepare(rate);
var subPerSample = AtariStHardware.YmFclk / ((double)rate * over);
var sub = new float[over];
double acc = 0;
long tick = 0;
var next = 0;
var first = (long)Math.Floor(start * rate / AtariStHardware.MfpClock);
var last = (long)Math.Ceiling(end * rate / AtariStHardware.MfpClock);
var output = new List<short>();
float Out() => Ym2149VolumeTable.Mix((mask & 1) != 0 ? psg.GetChannelLevel(0) : 0, (mask & 2) != 0 ? psg.GetChannelLevel(1) : 0, (mask & 4) != 0 ? psg.GetChannelLevel(2) : 0);
var opening = Out();
for (long n = 0; n < last; n++)
{
    for (var s = 0; s < over; s++)
    {
        var until = 1 - acc;
        acc += subPerSample;
        var ticks = (int)acc;
        acc -= ticks;
        if (ticks == 0)
        {
            sub[s] = opening;
            continue;
        }
        var crossing = ticks == 1 ? Math.Clamp(until / subPerSample, 0, 1) : 0;
        for (var k = 0; k < ticks; k++)
        {
            while (next < writes.Count && writes[next].Tick <= tick)
            {
                psg.WriteRegister(writes[next].Reg, writes[next].Value);
                next++;
            }
            psg.Tick();
            tick++;
        }
        var closing = Out();
        sub[s] = opening == 0 && closing == 0 ? 0 : (float)(opening * crossing + closing * (1 - crossing));
        opening = closing;
    }
    var y = chain.FeedAndDecimate(sub);
    if (n >= first)
    {
        output.Add((short)Math.Clamp(Math.Round(y * 32767.0), -32768, 32767));
    }
}
using var fs = File.Create(args[1]);
using var w = new BinaryWriter(fs);
var bytes = output.Count * 2;
w.Write("RIFF"u8.ToArray()); w.Write(36 + bytes); w.Write("WAVE"u8.ToArray());
w.Write("fmt "u8.ToArray()); w.Write(16); w.Write((short)1); w.Write((short)1);
w.Write(rate); w.Write(rate * 2); w.Write((short)2); w.Write((short)16);
w.Write("data"u8.ToArray()); w.Write(bytes);
foreach (var v in output) w.Write(v);
