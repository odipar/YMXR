"""The bytes of an rmac listing by source file and by routine: each line
with code begins a run of bytes up to the next such line by address,
which goes to the file it is in and to the last label of that file
before it; a macro's lines go to the file and label of the line that
calls the macro. lstsize.py LISTING BINARY prints file, label and
bytes."""
import os, re, sys

LABEL = re.compile(r"^([A-Za-z_]\w*):")
# with -m, a label inside a macro's lines begins a routine as well
MACRO = "-m" in sys.argv
if MACRO:
    sys.argv.remove("-m")


def sizes(path, size):
    stack, cur, expect, last, rows = [], "top", 1, {}, []
    for l in open(path, errors="replace").read().split("\n"):
        if len(l) < 39:
            continue
        num, mark, src = l[0:5].strip(), l[38], l[40:]
        if num.isdigit():
            n = int(num)
            while n != expect and stack and n == stack[-1][1] + 1:
                cur, _ = stack.pop()
            expect = n + 1
            m = re.match(r'\s+\.include\s+"([^"]+)"', src) if mark == " " else None
            if m:
                stack.append((cur, n))
                cur, expect = m.group(1).split("/")[-1], 1
                continue
            m = LABEL.match(src) if mark == " " else None
            if m:
                last[cur] = m.group(1)
        elif MACRO and mark == "@":
            m = LABEL.match(src)
            if m:
                last[cur] = m.group(1)
        hexf, addr = l[17:38].strip(), l[7:15].strip()
        if mark in " @" and re.fullmatch(r"[0-9A-F]{8}", addr) and hexf \
                and re.fullmatch(r"[0-9A-Fx]+", hexf):
            rows.append((int(addr, 16), (cur, last.get(cur, "-"))))
    rows.sort(key=lambda r: r[0])
    out = {}
    for (a, key), (b, _) in zip(rows, rows[1:] + [(size, None)]):
        out[key] = out.get(key, 0) + b - a
    return out


if __name__ == "__main__":
    for (f, lab), n in sorted(sizes(sys.argv[1], os.path.getsize(sys.argv[2])).items()):
        print("%s %s %d" % (f, lab, n))
