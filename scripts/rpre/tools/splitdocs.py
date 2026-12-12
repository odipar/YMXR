"""The rows of -split's logs into performance.md's tables of a buffered
core, and the figures the prose over them cites, as BufferedDocTest
reads them.

    splitdocs.py TREE LOG... [-n]

Each line of a log of the form | stem | core | n | ... | replaces the row
of that stem and core in A buffered core or A period multiple; -n prints
the rows that differ and leaves the file as it is. Then the ranges and the
figures of the prose, from the tables as written (prose.py writes them)."""
import re
import sys

args = [a for a in sys.argv[1:] if a != "-n"]
dry = "-n" in sys.argv
tree, logs = args[0], args[1:]
path = tree + "/doc/performance.md"
text = open(path).read()
ROW = re.compile(r"^\| ([^|]+) \| (plain|-[^|]+) \|((?: [\d,]+ \|){7})$", re.M)

new = {}
for log in logs:
    for m in ROW.finditer(open(log).read()):
        new[(m.group(1), m.group(2))] = m.group(0)

changed = []


def replace(section_text):
    def one(m):
        key = (m.group(1), m.group(2))
        if key in new and new[key] != m.group(0):
            changed.append((m.group(0), new[key]))
            return new[key]
        return m.group(0)
    return ROW.sub(one, section_text)


for heading in ("## A buffered core", "## A period multiple"):
    at = text.index(heading)
    end = text.find("\n## ", at + 5)
    end = len(text) if end < 0 else end
    text = text[:at] + replace(text[at:end]) + text[end:]

for old, row in changed:
    print("- " + old)
    print("+ " + row)
print("%d rows differ" % len(changed))
if not dry:
    open(path, "w").write(text)


def tables(heading):
    at = text.index(heading)
    end = text.find("\n## ", at + 5)
    section = text[at:end if end > 0 else len(text)]
    out, cur = [], None
    for line in section.split("\n"):
        if line.startswith("| tune | core |"):
            cur = {}
            out.append(cur)
        elif cur is not None and line.startswith("| ") and not line.startswith("|---"):
            cells = [c.strip() for c in line.strip("|").split("|")]
            try:
                cur[cells[0]] = [int(c.replace(",", "")) for c in cells[2:]]
            except ValueError:
                cur = None
        elif cur is not None and not line.startswith("|"):
            cur = None
    return [t for t in out if t and len(next(iter(t.values()))) == 7]


FR, WA, WM, PA, PM, AA, AM = range(7)
one, kit = tables("## A buffered core")
four = tables("## A period multiple")[0]


def over(table, a, w, above):
    d = [n[a] - n[w] for n in table.values() if (n[a] - n[w] > 0) == above]
    return min(abs(x) for x in d), max(abs(x) for x in d)


c = "{:,}".format
s = one["Synergy Credits"]
print("eleven: over by %s to %s on average, %s to %s at most" % tuple(
    map(c, over(one, AA, WA, True) + over(one, AM, WM, True))))
print("eleven: advance over on each: %s" % all(
    n[AA] > n[WA] and n[AM] > n[WM] for n in one.values()))
print("eleven: play at most under a third on each: %s" % all(
    3 * n[PM] < n[WM] for n in one.values()))
print("seven: over on %d, by %s to %s on average, %s to %s at most" % (
    sum(n[AA] > n[WA] and n[AM] > n[WM] for n in kit.values()),
    *map(c, over(kit, AA, WA, True) + over(kit, AM, WM, True))))
sc = kit["sync-copies"]
print("sync-copies: under by %s on average, %s at most; advance %s against %s" % (
    c(sc[WA] - sc[AA]), c(sc[WM] - sc[AM]), c(sc[AA]), c(sc[WA])))
print("Synergy: play %s/%s, without %s/%s, advance %s/%s" % tuple(
    map(c, (s[PA], s[PM], s[WA], s[WM], s[AA], s[AM]))))
sy = kit["sync"]
print("sync: play %s on average, without %s" % (c(sy[PA]), c(sy[WA])))
F = 398
m = re.search(r"without the ring: ([\d,]+) cycles on these tunes", re.sub(r"\s+", " ", text))
F = int(m.group(1).replace(",", "")) if m else F
for name, n in list(one.items()) + list(kit.items()):
    avg = n[PA] + n[AA] - n[WA] - (F + 0.25 * n[WA])
    most = n[PM] + n[AM] - n[WM] - (F + 0.40 * n[WM])
    if avg > 0 or most > 0:
        print("%s: past the bound on average %.1f, at most (sum of the two maxima) %.1f" % (
            name, avg, most))
higher = sum(four[k][AM] > one[k][AM] for k in four)
lower = sum(four[k][AA] < one[k][AA] for k in four)
same = all(four[k][PA] == one[k][PA] and four[k][PM] == one[k][PM] for k in four)
print("Q4: play the same as Q1 on each: %s; advance lower on average on %d, higher at most on %d"
      % (same, lower, higher))
t1, t4 = one["Turrican - world 4-3"], four["Turrican - world 4-3"]
print("Turrican 4-3 advance at most: %s at Q1, %s at Q4" % (c(t1[AM]), c(t4[AM])))
s4 = four["Synergy Credits"]
print("Synergy Q4 advance: %s on average against %s, %s at most against %s" % (
    c(s4[AA]), c(s[AA]), c(s4[AM]), c(s[AM])))
