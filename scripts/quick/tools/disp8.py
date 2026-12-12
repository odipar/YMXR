"""disp8.py LISTING BINARY: each operand of the indexed modes d8(An,Xn)
and d8(PC,Xn) in an rmac listing (-l*) of an absolute build (-fr), its
displacement evaluated from the listing's equates and labels against the
signed byte of its extension word in the binary. rmac writes the low byte
of a displacement past -128 to 127 without an error. Prints each operand
out of range or whose byte differs, each operand it cannot evaluate, and
a count line last."""
import re
import sys

listing, binary = sys.argv[1], sys.argv[2]
with open(binary, "rb") as f:
    code = f.read()
lines = open(listing, encoding="latin-1").read().split("\n")

EQU = re.compile(r"^(\w+)\s+(?:equ|=)\s")
LABEL = re.compile(r"^(\.?[\w]+):")
STAR = re.compile(r"^(\w+)\s+equ\s+\*")
OPERAND = re.compile(r"((?:\([^()]*\)|[^\s,()])*)\((a[0-7]|sp|pc),\s*([ad][0-7]|sp)(?:\.[wl])?\)",
                     re.I)

equates, labels, scoped = {}, {}, []
scope = ""
rows = []
waiting = []
for text in lines:
    if len(text) < 40:
        continue
    head, src = text[:40], text[40:]
    if text[38:39] == "-":
        continue                        # a line left out by a conditional
    value = re.match(r"\s*\d*\s+=([0-9A-F]{8})", head)
    at = re.match(r"\s*\d*\s+([0-9A-F]{8})\s+([0-9A-Fx]*)", head)
    m = EQU.match(src)
    if m and value:
        v = int(value.group(1), 16)
        equates[m.group(1)] = v - (1 << 32) if v & 0x80000000 else v
        continue
    m = LABEL.match(src) or STAR.match(src)
    if m:
        name = m.group(1)
        if not name.startswith("."):
            scope = name
        waiting.append((scope, name))
    if not at:
        continue
    address = int(at.group(1), 16)
    size = len(at.group(2)) // 2
    for s, name in waiting:
        if name.startswith("."):
            scoped.append((s, name, address))
        else:
            labels[name] = address
    waiting = []
    if size:
        rows.append((address, size, scope, src.split(";")[0]))

local = {}
for s, name, address in scoped:
    local[(s, name)] = address


def evaluate(expr, scope):
    def symbol(m):
        name = m.group(0)
        if name.startswith("."):
            if (scope, name) not in local:
                raise KeyError(name)
            return str(local[(scope, name)])
        if name in equates:
            return str(equates[name])
        if name in labels:
            return str(labels[name])
        raise KeyError(name)
    if not expr:
        return 0
    text = re.sub(r"\$([0-9A-Fa-f]+)", lambda m: str(int(m.group(1), 16)), expr)
    text = re.sub(r"\.?[A-Za-z_]\w*", symbol, text)
    if not re.fullmatch(r"[\d\s+\-*/()]+", text):
        raise KeyError(expr)
    return int(eval(text.replace("/", "//")))


def signed(b):
    return b - 256 if b & 0x80 else b


checked, bad, unknown = 0, [], []
for address, size, scope, src in rows:
    parts = src.split(None, 2 if LABEL.match(src) else 1)
    operands = parts[-1] if len(parts) > (2 if LABEL.match(src) else 1) else ""
    for m in OPERAND.finditer(operands):
        expr, base, index = m.group(1), m.group(2).lower(), m.group(3).lower()
        try:
            v = evaluate(expr, scope)
        except (KeyError, SyntaxError):
            unknown.append("$%X %s: %s" % (address, scope, src.strip()))
            continue
        checked += 1
        words = [code[address + 2 * k:address + 2 * k + 2] for k in range(size // 2)]
        reg = (8 if index[0] == "a" or index == "sp" else 0) | (7 if index == "sp" else int(index[1]))
        ok = False
        for k in range(1, len(words)):
            w = words[k]
            if len(w) < 2 or w[0] >> 4 != reg or w[0] & 0x07:
                continue
            d = v - (address + 2 * k) if base == "pc" else v
            if -128 <= d <= 127 and signed(w[1]) == d:
                ok = True
                break
        if not ok:
            bad.append("$%X %s: %s, the displacement %d" % (address, scope, src.strip(), v))
for one in bad:
    print("OUT", one)
for one in unknown:
    print("UNEVALUATED", one)
print("checked %d, out of range or differing %d, not evaluated %d" % (
    checked, len(bad), len(unknown)))
