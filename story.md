# A new player in town

*by [odipar/soep][odipar]*

Do you remember the [DBA 6 magazine][intro]?

Or should I say, do you remember the music from the intro?

I have a slight problem with that intro. BAT and I did the code,
Zanac did the graphics and Scavenger did the music. Now, without
looking, can you tell me what my bit of code did?

OK. Can you hum Scavenger's bit?

Exactly. :)

To me, DBA 6 marked the official birth of the SID chiptune on the
ST. Yes, I know there were [earlier ones][earlier].

Oh, and if you're wondering what odipar/soep had to do with that
intro, read the bit before the slash backwards. :)

I don't really remember how we came up with the SID effect.
But I do remember how particular Scavenger was about the sound.
He didn't want any *clicks*. It had to be absolutely perfect.

Well, maybe not with the first versions. :)

Enter [RhYMe][rhyme] and [YMX][ymx]!

[steen/soep][steen] and I have been just as obsessed as Scavenger
with getting as much quality as possible out of our beloved YM.

“AI!” I hear you cry.

Oh yes, we went all in. Claude Code wrote most of YMXR, including
the assembly, the tools and the tests. I directed the work, read
the changes and merged them.

What I find rather wonderful about this whole AI business is that
you may have helped us. Imagine you spent an evening in 2003
explaining some obscure MFP behaviour on an Atari forum. Three
views. Two of them were you checking for typos.

If that post ended up in the training data, you may just have
tipped the odds of the next token in our favour. I've no idea
if it happened. But just in case, thank you!

Some of you I can thank by name. Leonard for the YM format and
ST-Sound, gwEm for maxYMiser and Steven Tattersall for MinYMiser.

Right. Where to start?

## Precalc, of course!

**Why do something in real time if you can do it beforehand?**

Remember the sine scroller? Did you calculate a sine for every
letter while drawing it? Of course you didn't. You made a table.

Suppose steen/soep adds a particularly ridiculous vibrato to
RhYMe. You put it on an instrument, add a slide and play an
arpeggio with it. How much code do I have to add to the ST
player to support all that?

None. :)

RhYMe already calculated the pitch so you could hear it in the
tracker. Save the resulting YM register writes when you export
the tune. There's our YMX philosophy. Precalc to the max!

We called the description of the tune [YMXS][ymxs]. You can
read and edit it as JSON or CSV. [YMXR][ymxr] is our file
format and our 68000 player.

At 50 frames a second we have 20 milliseconds between calls to
the player. Plenty of time for a vibrato.

Now I'd like to do the whole vibrato *inside one cycle of the
note*. And do it again in the next cycle.

Did I mention the YM has a strange sister? The MFP!

With four timers she can interrupt the poor 68000 at four
different rates. Once a frame we read a row of the tune. In
between, on each timer interrupt, or *tick*, we play a row of
a little table.

## Tone tables

Have you ever drawn a waveform in a tracker? I'm going to draw
one here. Bear with me, I'm a coder.

A straight line.

Switch off tone and noise and play my masterpiece through a
volume register as a wavetable. After the initial change of
level you'll hear very little.

Now switch the tone on and use the same drawing to vary the
**tone period**. A flat line means constant pitch. We've got
a perfectly ordinary square wave.

Right. I think I'm ready to put a bump in it.

[Listen to the tone table](doc/story/tone-table.wav). First the
straight line, then the bump. Then both an octave lower.

![Plain and modulated squares on the first note](doc/story/tone-table.svg)

*My [eight rows of artistic endeavour][curve]. Before you ask,
the volume stays the same. I've moved the dashes in a bit so
you can see both squares. In green the solid square flips twice
as fast as the plain one. In orange, half as fast. For clarity
each column spans 128 tone steps. On the ST the YM and MFP
clocks run independently.*

In RhYMe the curve plays once per cycle of the note. A little
depth can sound quite hollow. Turn it up and it gets metallic,
almost like FM. In my example I kept the timer rate fixed so you
can hear the same curve against two different notes.

And the volume register is still free. I can put the hardware
envelope on it.

Hang on. Can I do this trick with the envelope itself?

## Shape tables

Switch the square off again. Leave the volume on the hardware
envelope. Now listen to [the shape table](doc/story/shape-table.wav).

That's the bit I like. We've switched off **both** tone and
noise. Try explaining that to somebody in the next room. :)

In RhYMe you can fit four envelope shapes into one cycle of a
note. I picked down, up, up, down. Each time the timer goes off
we write the shape to R13 and the envelope starts again.

![One cycle with the two versions overlaid](doc/story/shape-table.svg)

*The [same four shapes][shapes] in both passes. Follow the
dashed line for the first second, the solid one for the next.
They overlap on the way down. Then you hear the pair an octave
lower. I've left out the tiny steps in each ramp.*

Look at the two ups. In green I halved the envelope period
from 8 to 4. Twice as fast, so we get two complete ramps.
In orange I doubled it to 16. We only get halfway up before
the next tick.

I haven't changed a single shape. In RhYMe you can even move
the depth while you play. The first ramp keeps its speed and
the other three change while your finger's still on the key.

With `pitchBuzzer` each row pairs a pitch level with a shape.
We set the envelope period first, then write R13. Even if we
just wrote 12 to R13 and the next shape is 12 again?

Especially then. That's how we get the second up.

## A little more precalc

Do I have to store all those periods for every note on the
keyboard and every depth of the effect?

Have another look at my first drawing. The whole [pitch
source][pitch] is `1, 2, 2, 1, 1, 0, 0, 1`. Each level selects
an offset in a **detune** table. Add the offset to the note and
look up the period in a scale. Here, 1 plays the note, 2 goes
up an octave and 0 goes down an octave. Set all the offsets to
zero and there's my straight line again.

So much for precalc, eh? A scale lookup in a timer interrupt!

Well, at init we build a little piece of 68000 code for each
row. When the note or detune changes we calculate the periods
in the frame and put the values **in the instructions**.

See the two green columns in the tone table? Same period twice.
On the second tick we can skip both writes. The [normal
handler][costs] uses 32 cycles in that case, 56 for one register
and 80 for both, excluding interrupt entry and return.

Now you see why I picked two ups in a row. :)

## About those clicks

Yes, we got a [crackle][crackle].

We wrote the right value to R13. A fraction of a millisecond
late. When a frame started or stopped a timer and restarted the
envelope, we wrote R13 at the end of the frame procedure.

We tested one tune at 50 Hz without buffering. Over 800 frames,
156 of 187 first ramps were at least a step too short. After
moving the R13 write to the timer change, it was 1 of 270.

I can imagine which *one* Scavenger would like me to have
another look at. :)

## One snare, please

I made [one snare][snare] out of noise and a few damped
oscillations. Play it once through a volume register and
you've got a digidrum.

Could we have that snare again, [a little quieter][quiet]?

Change the [**mapping**][mapping]. Where the sample has a 15,
we now write 12 to the volume register. A 14 becomes 11 and
so on, down to zero. You can even change the mapping while
the snare plays to fade it out.

[Just the attack][short] this time, please.

A [**cut**][cut] selects the first and last rows. Here we play
rows 0 to 511. At 10,240 ticks a second that's 50 ms of a
250 ms snare.

![A quieter snare and a shorter snare](doc/story/snare.svg)

*Each clip starts with the full hit in purple. I've drawn the
peaks of the second hit over it in green. Same scale throughout.*

You can cut a tone table too. Put several curves in one source
and change the cut on each step of the instrument. If the
current row is still inside the cut, we carry on. Otherwise
we jump to the first row of the cut.

Could I at least finish the one I'm playing? :)

With a [**deferred start**][deferred] you can. The timer plays
the last row of the current cut before switching to the new
source. Here are some [YMXS examples][deferred-examples].
A tick can also write several registers together, say noise
and volume.

## I need Timer B for my rasters!

So do we. When do you need it?

You can claim and restore timers during the tune. With `-lazy`
we wait until the first use. With `-restore` we return timers
during long gaps. A demo can run a callback after a tick too.

Still too much music code in your vertical blank interrupt?
I've got a brilliant new idea.

Precalc. This time on the ST. :)

The **buffered player** prepares upcoming frames in the main
loop. You can even [edit the next frame][game] to borrow a
plain voice for an explosion while the music plays on.

On Scavenger's *Synergy Credits* the longest play call fell
from 3,072 to 822 cycles. Average work per frame went **up**
from 1,189 to 1,987 cycles, including 1,662 in the main loop.
That's [3,000 frames][cycles] on an emulated 68000 with DTX7,
excluding timer ticks.

So I've used more of your CPU time and you might even thank
me for it. You can change the colour of the sky on the right
scanline again.

## And how many disks will I need?

We unpack the tune as we play it. [DTX7][dtx] packs the
changing columns together with MAAT. The linker trims the
player to the features your tunes use.

In our [test set][sizes], twelve separate SNDH files came to
139,034 bytes. One SNDH file with all twelve subtunes came to
54,582 bytes. A game loading one tune at a time needed 28,718
bytes in RAM for the host player, workspace and largest tune.

Subtunes can share samples. A game can keep a bank of them in
memory between tunes.

I did say *one* snare.

## Try it on your ST

I recorded the clips in Hatari. To play along, get the
[YMXR 1.0 tools][release] and run this from the repository root.

```sh
ymxs-to-prg -perf -raster doc/story/tone-table.json \
  doc/story/shape-table.json doc/story/snare.json > TEST.PRG
```

Run `TEST.PRG` on a 50 Hz colour ST or in Hatari. Press **1**
for the tone table, **2** for the shape table or **3** for the
snare. SPACE stops playback.

I couldn't resist putting some [rasters][raster] in there.
Red marks the play call, yellow the estimated cost of the ticks.
With `-raster` you can see each tick too.

RhYMe exports SNDH files and TOS programs directly. You can
mix frame rates in a set, loop from a chosen row or play once.
The [tools][tools] also convert older YM files, check the
result and trace the register writes. They run [in a browser][wasm]
too.

One last favour. In [tone-table.json][curve], change
`[-128,0,128]` to `[-8,0,8]` and build it again. Have a listen.

There you go. You've edited an ST instrument in a text editor.

Please don't tell steen/soep. He spent ages on that tracker. :)

[odipar]: <https://demozoo.org/sceners/31979/>
[steen]: <https://demozoo.org/sceners/51055/>
[crackle]: <https://github.com/odipar/YMXR/blob/v1.0.0/doc/RELEASES.md#0490-2026-12-30>
[curve]: doc/story/tone-table.json
[cut]: <https://github.com/odipar/YMXR/blob/v1.0.0/doc/SPEC.md#111-cuts>
[cycles]: <https://github.com/odipar/YMXR/blob/v1.0.0/doc/performance.md#a-buffered-core>
[costs]: <https://github.com/odipar/YMXR/blob/v1.0.0/doc/performance.md#a-pitch-source>
[deferred]: <https://github.com/odipar/YMXR/blob/v1.0.0/doc/SPEC.md#48-a-deferred-start>
[deferred-examples]: ym/ticked/deferred-starts.json
[dtx]: <https://github.com/odipar/YMXR/blob/v1.0.0/doc/dtx7.md>
[earlier]: <https://www.pouet.net/prod.php?which=13861>
[game]: <https://github.com/odipar/YMXR/blob/v1.0.0/doc/buffered.md#the-register-block-of-the-next-frame>
[intro]: <https://demozoo.org/productions/72564/>
[mapping]: <https://github.com/odipar/YMXR/blob/v1.0.0/doc/SPEC.md#110-mapping>
[pitch]: <https://github.com/odipar/YMXR/blob/v1.0.0/doc/ymxs.md#pitch-targets>
[quiet]: doc/story/snare-mapping.wav
[raster]: <https://github.com/odipar/YMXR/blob/v1.0.0/doc/performance.md#reading-the-bar>
[release]: <https://github.com/odipar/YMXR/releases/tag/v1.0.0>
[rhyme]: <https://rhyme.st/>
[short]: doc/story/snare-cut.wav
[sizes]: <https://github.com/odipar/YMXR/blob/v1.0.0/doc/choice.md>
[snare]: doc/story/snare.json
[tools]: <https://github.com/odipar/YMXR/blob/v1.0.0/doc/tools.md>
[wasm]: wasm/README.md
[ymx]: <https://github.com/odipar/YMX>
[ymxr]: <https://github.com/odipar/YMXR/tree/v1.0.0>
[ymxs]: <https://github.com/odipar/YMXS>
[shapes]: doc/story/shape-table.json
