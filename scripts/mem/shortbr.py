"""The word branches of an rmac listing whose displacement fits a byte:
bra.w, bsr.w and bcc.w with a displacement of -128 to 127 other than 0,
whose instruction and target are in the same piece or both outside any
piece. shortbr.py LISTING BINARY prints the file, the address, the
displacement and the source line of each."""
import re, sys

lst, binf = sys.argv[1], sys.argv[2]
code = open(binf, "rb").read()
sym = {}
for m in re.finditer(r"\s(ymxr_[pe]_\w+) ([0-9A-F]{16}) ", open(lst, errors="replace").read()):
    sym[m.group(1)] = int(m.group(2), 16)
pieces = []
for name, at in sym.items():
    if name.startswith("ymxr_p_") and "ymxr_e_" + name[7:] in sym:
        pieces.append((at, sym["ymxr_e_" + name[7:]], name[7:]))


def piece(a):
    for b, e, n in pieces:
        if b <= a < e:
            return n
    return None


stack, cur, expect = [], "top", 1
for l in open(lst, errors="replace").read().split("\n"):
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
    hexf, addr = l[17:38].strip(), l[7:15].strip()
    if mark in " @" and re.fullmatch(r"[0-9A-F]{8}", addr) and len(hexf) == 8 \
            and hexf[0] == "6" and hexf[2:4] == "00":
        a = int(addr, 16)
        if a + 4 > len(code) or code[a] >> 4 != 6 or code[a + 1] != 0:
            continue
        d = int.from_bytes(code[a + 2:a + 4], "big", signed=True)
        if d != 0 and -128 <= d <= 127 and piece(a) == piece(a + 2 + d):
            print("%s %X %d %s%s" % (cur, a, d, "@" if mark == "@" else " ", src.strip()[:70]))
