"""The figures the prose of performance.md (A buffered core, A period
multiple) and buffered.md cites from the tables of a buffered core, written
from the tables as they are and F from -split's logs, as BufferedDocTest
reads them.

    prose.py TREE LOG... [-n]

Each LOG is a log of -split; its line "F: N cycles" is F, and the logs must
agree on it. Each sentence is found with its figures and its words as
written, and only the figures change; -n prints the changes and leaves the
files as they are. A sentence whose words the tables no longer bear out (a
count of tunes, a tune past the bound) is printed as a line to edit by
hand, and a line past 74 characters after the change as a line to
rewrap."""
import re
import sys

args = [a for a in sys.argv[1:] if a != "-n"]
dry = "-n" in sys.argv
tree, logs = args[0], args[1:]
PERF, BUF = tree + "/doc/performance.md", tree + "/doc/buffered.md"
perf, buf = open(PERF).read(), open(BUF).read()
FR, WA, WM, PA, PM, AA, AM = range(7)
WORDS = ("none", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine",
         "ten", "eleven")
by_hand = []


def c(n):
    return "{:,}".format(n)


fs = set()
for log in logs:
    m = re.search(r"^F: (\d+) cycles", open(log).read(), re.M)
    if m:
        fs.add(int(m.group(1)))
if len(fs) != 1:
    sys.exit("prose.py: the logs read F as %s" % sorted(fs))
F = fs.pop()


def tables(text, heading):
    at = text.index(heading)
    end = text.find("\n## ", at + 5)
    section = text[at:end if end > 0 else len(text)]
    out, cur = [], None
    for line in section.split("\n"):
        if line.startswith("| tune | core |"):
            cur = {}
            out.append(cur)
        elif cur is not None and line.startswith("| ") and not line.startswith("|---"):
            cells = [x.strip() for x in line.strip("|").split("|")]
            cur[cells[0]] = [int(x.replace(",", "")) for x in cells[2:]]
        elif cur is not None and not line.startswith("|"):
            cur = None
    return out


one, kit = tables(perf, "## A buffered core")
four = tables(perf, "## A period multiple")[-1]


def over(table, a, w, above):
    d = [n[a] - n[w] for n in table.values() if (n[a] - n[w] > 0) == above]
    return (min(abs(x) for x in d), max(abs(x) for x in d)) if d else (0, 0)


def figures(text, pattern, values, name):
    """The text with the numbers of the one match of pattern, a regular
    expression whose groups are the figures, replaced by values."""
    ms = list(re.finditer(pattern, text))
    if len(ms) != 1:
        by_hand.append("%s: %d sentences match, edit it by hand" % (name, len(ms)))
        return text
    m = ms[0]
    out, last = [], m.start()
    for i, v in enumerate(values, 1):
        out.append(text[last:m.start(i)])
        out.append(v)
        last = m.end(i)
    out.append(text[last:m.end()])
    new = "".join(out)
    if new != m.group(0):
        print("%s:\n  - %s\n  + %s" % (name, " ".join(m.group(0).split()),
                                       " ".join(new.split())))
    return text[:m.start()] + new + text[m.end():]


S = r"\s+"
N = r"([\d,]+)"
# performance.md, A buffered core: the eleven
a, m = over(one, AA, WA, True), over(one, AM, WM, True)
if not all(n[AA] > n[WA] and n[AM] > n[WM] for n in one.values()):
    by_hand.append("the advance is not over the call without the ring on each of the eleven")
perf = figures(perf, S.join(["The", "advance", "is", "over", "the", "call", "without", "the",
                             "ring", "by", N, "to", N, "cycles", "on", "average", "and", "by",
                             N, "to", N, "at", "most:"]),
               [c(a[0]), c(a[1]), c(m[0]), c(m[1])], "performance.md, the eleven's advance")
perf = figures(perf, S.join(["call", "without", "the", "ring:", N, "cycles", "on", "these",
                             r"tunes\."]), [c(F)], "performance.md, F")
# the seven of the kit
above = [k for k, n in kit.items() if n[AA] > n[WA] and n[AM] > n[WM]]
under = [k for k, n in kit.items() if n[AA] < n[WA] and n[AM] < n[WM]]
if len(above) != 6 or under != ["sync-copies"]:
    by_hand.append("the kit's advance: over on %s, under on %s" % (above, under))
a, m = over(kit, AA, WA, True), over(kit, AM, WM, True)
sc = kit["sync-copies"]
perf = figures(perf, S.join(["ring", "on", "six", "of", "them,", "by", N, "to", N, "cycles",
                             "on", "average", "and", "by", N, "to", N, "at", "most,", "and",
                             "under", "it", "on", "`sync-copies`,", "by", N, "cycles", "on",
                             "average", "and", N, "at", r"most\."]),
               [c(a[0]), c(a[1]), c(m[0]), c(m[1]), c(sc[WA] - sc[AA]), c(sc[WM] - sc[AM])],
               "performance.md, the kit's advance")
# the bound: copy-from-frame past it on average, every other row within
past = {}
for name, n in list(one.items()) + list(kit.items()):
    avg = n[PA] + n[AA] - n[WA] - (F + 0.25 * n[WA])
    most = n[PM] + n[AM] - n[WM] - (F + 0.40 * n[WM])
    if most > 0:
        by_hand.append("%s: past the bound at most by the sum of its two maxima, %.1f" % (
            name, most))
    if name != "copy-from-frame" and avg >= 2:
        by_hand.append("%s: past the bound on average by %.1f" % (name, avg))
    past[name] = avg
cf = past["copy-from-frame"]
if not 0 < round(cf) <= 100:
    by_hand.append("copy-from-frame: %.1f cycles past the bound on average" % cf)
perf = figures(perf, S.join(["On", "`copy-from-frame`", "the", "two", "calls", "together",
                             "are", N, "cycles", "past", "the", "bound", "on", "average,", "F",
                             N, "cycles", "on", "these", "tunes", "as", "well;"]),
               [c(round(cf)), c(F)], "performance.md, the bound")
# A period multiple
same = all(four[k][PA] == one[k][PA] and four[k][PM] == one[k][PM] for k in four)
lower = sum(four[k][AA] < one[k][AA] for k in four)
higher = sum(four[k][AM] > one[k][AM] for k in four)
if not same or lower != len(four):
    by_hand.append("A period multiple: the play call the same at a Q of 1 and 4: %s, the"
                   " advance lower on average on %d" % (same, lower))
t1, t4 = one["Turrican - world 4-3"], four["Turrican - world 4-3"]
perf = figures(perf, S.join(["higher", "at", "most", "on", r"(\w+):", "on", "Turrican", "-",
                             "world", "4-3,", N, "cycles", "at", "a", "Q", "of", "1", "are", N,
                             "at", "a", "Q", "of", r"4\."]),
               [WORDS[higher], c(t1[AM]), c(t4[AM])], "performance.md, a Q of 4")
# buffered.md
s, sy = one["Synergy Credits"], kit["sync"]
if not all(3 * n[PM] < n[WM] for n in one.values()):
    by_hand.append("buffered.md: the play call at most is not under a third on each of the"
                   " eleven")
buf = figures(buf, S.join(["ring:", N, "cycles", "against", N, "on", "Synergy",
                           r"Credits\."]),
              [c(s[PM]), c(s[WM])], "buffered.md, the play call at most")
buf = figures(buf, S.join(["ring:", N, "and", N, "cycles", "against", N, "on", "Synergy",
                           r"Credits\."]),
              [c(s[PA]), c(s[AA]), c(s[WA])], "buffered.md, a frame on average")
buf = figures(buf, S.join([N, "cycles", "against", N, "on", "average", "on", r"`sync`\."]),
              [c(sy[PA]), c(sy[WA])], "buffered.md, sync")
buf = figures(buf, S.join(["the", "call", "without", "the", "ring", "as", "well:", N, "cycles",
                           "against", N, "on", r"average\."]),
              [c(sc[AA]), c(sc[WA])], "buffered.md, sync-copies")
buf = figures(buf, S.join(["within", "its", "tolerance", "of", "100", "cycles:", N, "cycles",
                           "past", "it", "on", "average"]),
              [c(round(cf))], "buffered.md, the bound")
s4 = four["Synergy Credits"]
buf = figures(buf, S.join(["At", "a", "Q", "of", "4", "on", "Synergy", "Credits", "the",
                           "advance", "is", N, "cycles", "on", "average", "against", N + ",",
                           "and", N, "at", "most", "against", N]),
              [c(s4[AA]), c(s[AA]), c(s4[AM]), c(s[AM])], "buffered.md, a Q of 4")
for path, text in ((PERF, perf), (BUF, buf)):
    for k, line in enumerate(text.split("\n"), 1):
        if len(line) > 74 and not line.startswith(("|", "!", "<")):
            old = open(path).read().split("\n")
            if k > len(old) or old[k - 1] != line:
                by_hand.append("%s line %d is %d characters: rewrap its paragraph" % (
                    path.rsplit("/", 1)[1], k, len(line)))
print("F %d cycles" % F)
for line in by_hand:
    print("by hand: " + line)
if not dry:
    open(PERF, "w").write(perf)
    open(BUF, "w").write(buf)
