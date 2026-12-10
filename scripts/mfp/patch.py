"""Make probe.py beside a rig's test_ymxr.py: the same rig, logging the
timers' events and each tick as JSON lines to $PROBE_OUT. argv: the rig,
the output, "old" or "new", and for "new" the old rig (its Timers class is
copied in as OldTimers for the Hatari pass)."""
import re
import sys

src, out, which = sys.argv[1], sys.argv[2], sys.argv[3]
text = open(src).read()


def sub(old, new, count=1):
    global text
    n = text.count(old)
    assert n >= count, "%r found %d times" % (old[:60], n)
    text = text.replace(old, new, count)


HELPERS = '''
PROBE = os.environ.get("PROBE_OUT")
PROBE_F = [None]


def probe(*rec):
    if PROBE:
        with open(PROBE, "a") as fh:
            fh.write(json.dumps([PROBE_F[0]] + list(rec)) + "\\n")

'''

# helpers after the imports
sub("\ndef spawned(argv, **kw):", HELPERS + "\ndef spawned(argv, **kw):")

WRAP = '''

Timers.tag = "uni"
_orig_apply = Timers.apply


def _probe_apply(self, writes):
    for reg, value in writes:
        before = (list(self.mode), list(self.phase), list(self.count), list(self.pending),
                  list(getattr(self, "left", [None] * 4)), list(getattr(self, "loaded", [None] * 4)))
        _orig_apply(self, [(reg, value)])
        for i, t in enumerate(TIMER):
            if reg == t["ctrl"] and before[0][i] != self.mode[i]:
                probe(self.tag, "ctrl", i, self.now, before[0][i], self.mode[i],
                      before[1][i] - self.now, self.phase[i] - self.now, before[2][i],
                      self.count[i], before[4][i], before[5][i], self.claimed(i),
                      bool(self.effects & 1 << i))
            elif reg == t["data"]:
                probe(self.tag, "data", i, self.now, self.mode[i], value)


Timers.apply = _probe_apply


def claims_of('''
sub("\n\ndef claims_of(", WRAP)

# the frame number and each tick of the unicorn run (check)
sub("    for f in range(frames):\n        playing[\"frame\"] = f\n",
    "    for f in range(frames):\n        PROBE_F[0] = f\n        playing[\"frame\"] = f\n")
sub("        for i in timers.due(clocks):\n            fx = model.fx[i]\n",
    "        for i in timers.due(clocks):\n            probe(\"tick\", i, timers.now)\n"
    "            fx = model.fx[i]\n")
sub('                    "frame %d: effect %d\'s timer was not restarted" % (f, i)\n',
    '                    "frame %d: effect %d\'s timer was not restarted" % (f, i)\n', 1)

if which == "new":
    # reads of a data register
    sub("    def _count(self, mu, access, address, size, value, data):\n",
        "    def _count(self, mu, access, address, size, value, data):\n"
        "        if self.timers is not None:\n"
        "            probe(\"read\", address, size)\n")
    # the old Timers class, as OldTimers
    old = open(sys.argv[4]).read()
    a = old.index("class Timers:")
    b = old.index("\ndef claims_of(", a)
    oldcls = old[a:b].replace("class Timers:", "class OldTimers:", 1)
    oldcls = oldcls.replace("Timers(effects,", "OldTimers(effects,")
    MULTI = '''

OldTimers.tag = "old"


def _probe_old_apply(self, writes, _orig=OldTimers.apply):
    for reg, value in writes:
        before = (list(self.mode), list(self.phase), list(self.count))
        _orig(self, [(reg, value)])
        for i, t in enumerate(TIMER):
            if reg == t["ctrl"] and before[0][i] != self.mode[i]:
                probe(self.tag, "ctrl", i, self.now, before[0][i], self.mode[i],
                      before[1][i] - self.now, self.phase[i] - self.now, before[2][i],
                      self.count[i], None, list(self.loaded)[i], self.claimed(i),
                      bool(self.effects & 1 << i))


OldTimers.apply = _probe_old_apply


class Multi:
    """The new model, with the old one (scaled as the old Hatari pass set
    it) and the old one unscaled (as the old unicorn run) beside it."""

    def __init__(self, new, *others):
        self.models = [new] + list(others)
        self.acc = {}

    def __getattr__(self, name):
        return getattr(self.models[0], name)

    def apply(self, writes):
        for m in self.models:
            m.apply(writes)

    def reset(self):
        self.acc = {}

    def expected(self, i, clocks):
        got = [m.expected(i, clocks) for m in self.models]
        acc = self.acc.setdefault(i, [0] * len(got))
        for k, n in enumerate(got):
            acc[k] += n
        return got[0]

'''
    sub("\n\ndef claims_of(", "\n\n" + oldcls + MULTI + "\ndef claims_of(")

    # the Hatari pass: a short run, the full trace kept, the three models
    sub("STUB_FRAMES = 2000\n", "STUB_FRAMES = int(os.environ.get(\"PROBE_STUB\", \"2000\"))\n")
    sub('HATARI_ENV.setdefault("SDL_AUDIODRIVER", "dummy")\n',
        'HATARI_ENV.setdefault("SDL_AUDIODRIVER", "dummy")\n'
        'if os.environ.get("PROBE_HOME"):\n'
        '    HATARI_ENV["HOME"] = os.environ["PROBE_HOME"]\n')
    sub('"--log-level", "fatal", "--trace", "psg_write,video_vbl,mfp_write",\n',
        '"--log-level", "fatal", "--trace", "psg_write,video_vbl,mfp_write,mfp_start,mfp_read",\n')
    at = text.index("def hatari(ym, code, symbols, perf=False):")
    head, text = text[:at], text[at:]
    sub('''    said = re.search(r"YMXR at \\$([0-9A-F]{8})", r.stdout.decode(errors="replace"))\n''',
        '''    if os.environ.get("PROBE_TRACE"):
        shutil.copyfile(trace, os.environ["PROBE_TRACE"])
    kept = [line for line in open(trace, errors="replace")
            if not re.match(r"^mfp (start|stop|read) ", line)]
    open(trace, "w").writelines(kept)
    said = re.search(r"YMXR at \\$([0-9A-F]{8})", r.stdout.decode(errors="replace"))\n''')
    sub('''    timers = Timers(tune.effects, [0, 0, 0, 0], [256] * 4,
                    {0xFFFFFA07: 0, 0xFFFFFA09: 0}, {0xFFFFFA13: 0, 0xFFFFFA15: 0})
''', '''    def made(kind, scaled=None):
        one = kind(tune.effects, [0, 0, 0, 0], [256] * 4,
                   {0xFFFFFA07: 0, 0xFFFFFA09: 0}, {0xFFFFFA13: 0, 0xFFFFFA15: 0})
        if scaled is not None:
            one.scaled = scaled
        return one
    timers = Multi(made(Timers), made(OldTimers, True), made(OldTimers, False))
    timers.models[0].tag, timers.models[1].tag, timers.models[2].tag = "hnew", "hold", "holdu"
''')
    sub('''    for f, (events, clocks, stops, installed) in enumerate(frames[first:first + STUB_FRAMES]):
''', '''    for f, (events, clocks, stops, installed) in enumerate(frames[first:first + STUB_FRAMES]):
        PROBE_F[0] = f
        timers.reset()
''')
    sub('''            expected[i] += want_ticks
''', '''            expected[i] += want_ticks
            probe("h", i, got, timers.acc.get(i), clocks, stops.get(i),
                  installed[i][0] if i in installed else None)
''')
    text = head + text

open(out, "w").write(text)
print("wrote", out)
