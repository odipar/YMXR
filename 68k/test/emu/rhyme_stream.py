"""Compare streamed 68000 play calls. See doc/rhyme-stream.md.

The generated instructions replace parts of a single initialised emulator
image. They depend on the layout of the player at the measured revision.
"""

import argparse
import os
from pathlib import Path
import statistics
import struct
import subprocess
import sys
import tempfile

import test_ymxr as t

sys.path.insert(0, os.path.join(t.DTX_REPO, "68k/test/emu"))
import test_dtx as cycles

# Separate read-only table in the emulator address space.
BASE = 0x100000


def w(n):
    return struct.pack(">H", n & 65535)


def longword(n):
    return struct.pack(">I", n)


def absaddr(label):
    return t.CODE + s[label]


def moveq(reg, v):
    return w(0x7000 | (reg << 9) | (v & 255))


def destination(m, address):
    disp = m.word(address + 2)
    return address + 2 + (disp if disp < 32768 else disp - 65536)


def branch(src, dest, op=0x6000):
    assert -32768 <= dest - src - 2 < 32768
    return w(op) + w(dest - src - 2)


class Table:
    def __init__(self, blob, stride):
        self.map = blob[24 : 24 + int.from_bytes(blob[8:10], "big")]
        self.constants = blob[24 + len(self.map) :]
        self.stride = stride

    def read(self, col, reg=0):
        slot = self.map[col]
        if slot == 255:
            return w(0x103C + reg * 512) + w(self.constants[self.map[:col].count(255)])
        if not slot:
            return w(0x1011 + reg * 512)
        return w(0x1029 + reg * 512) + w(slot * self.stride)


def dtx(data, width, repeat):
    rows = len(data) // width
    assert len(data) == rows * width
    csv = "".join(
        ",".join(str(v) for v in data[i : i + width]) + "\n"
        for i in range(0, len(data), width)
    ).encode()
    writer = os.environ["DTX_WRITE"]
    blob = invoke(
        [
            writer,
            *pairs,
            "-v7",
            "-w1",
            "-m128" if pairs else "-m256",
            "-k1",
            "-r" + str(repeat),
        ],
        csv,
    )
    unpacked = invoke([writer, "-text"], blob).decode().splitlines()
    result = bytes(
        int(x)
        for line in unpacked
        if line and line[0].isdigit()
        for x in line.split(",")
    )
    assert result == data
    return blob


def invoke(args, data):
    return subprocess.run(args, input=data, stdout=subprocess.PIPE, check=True).stdout


def read(path):
    with tempfile.TemporaryDirectory() as work:
        bound = t.bind(t.convert(path, work)[0], work)
        a = t.Tune(bound, work)
        return a, bound


def pack(a, bound, rows):
    blob = dtx(b"".join(rows), len(rows[0]), a.RR)
    image = invoke(cycles.JAVA + ["org.dtx.Packager"] + pairs, blob)
    state, tab = struct.unpack_from(">II", image, 20)
    stride = struct.unpack_from(">I", image, 40)[0]
    offset = a.image_at
    if a.pitches:
        # Keep the pitch handlers after the aligned state block (BINARIES.md 1.3).
        old = (t.long_at(bound, offset + 20) + 3) & ~3
        aligned = (state + 3) & ~3
        at = t.long_at(bound, 32) + s["PB_STATE"]
        assert t.long_at(bound, at) == old
        bound = bound[:at] + longword(aligned) + bound[at + 4 :]
        state = aligned + t.long_at(bound, 12) - old
    data = (
        bound[:12]
        + longword(state)
        + longword(offset)
        + longword(tab)
        + bound[24:offset]
        + image
    )
    if a.image_end != len(bound):
        assert struct.unpack_from(">I", bound, 24)[0] == a.image_end
        data += bytes(len(data) % 2)
        data = data[:24] + longword(len(data)) + data[28:] + bound[a.image_end :]
    assert stride == (128 if pairs else 256)
    m = t.Machine(*plain, data)
    # Place the pitch handlers at the same addresses for the trace comparison.
    m.ws = t.BUFFERED_WS + (16384 - aligned if a.pitches else 0)
    result = m.call("init", a0=t.FILE, a1=m.ws, a3=0)
    assert result == 0, result
    m.span = (t.FILE + offset, t.FILE + offset + len(image))
    return m, blob, len(image), state, stride


def writes(r):
    for i in (0, 2, 4):
        if r[i] or r[i + 1] & 64:
            yield i
        if r[i + 1] & 128:
            yield i + 1
    if r[6] & 128:
        yield 6
    if r[11] or r[13] & 64:
        yield 11
    if r[12] or r[13] & 32:
        yield 12
    for i in (8, 9, 10, 7, 13):
        if r[i] & 128:
            yield i


def voices(r):
    return sum(1 << i for i in range(3) if r[2 * i + 1] & 32)


def analyse(a):
    assert a.RR in (0, a.R) and a.copy and a.lengths and a.effects == 135
    assert bool(a.pitches) == (args.tune == "hard")
    assert not a.claim_list and all(not voices(r) for r in a.rows)
    (a.voice,) = [i for i in range(3) if any(r[-3 + i] for r in a.rows)]
    targets = [set() for _ in range(4)]
    for i in range(3):
        target = None
        for r in a.rows:
            x, y = r[14 + 4 * i : 16 + 4 * i]
            if x & 128:
                target = x & 127
            if y & 128 and y & 127:
                assert target is not None
                if y & 127 == a.copy:
                    assert 25 <= target <= 27
                    targets[i].add(target - 25)
                else:
                    assert target < 25 or a.pitches and target >= 28
        assert len(targets[i]) <= 1
    return targets


def encode(a):
    """Replace timer fields by indices. Column 15 can encode tone writes."""
    tables = [{} for _ in range(3)]
    result = []
    for row in a.rows:
        r = bytearray(row)
        for i in range(3):
            off = 14 + 4 * i
            x, y, c = [b if b & 128 else 0 for b in r[off : off + 3]]
            event = bytes([c, x, y, 0])
            r[off : off + 3] = bytes(
                (
                    (
                        tables[i].setdefault(event, len(tables[i]) + 1)
                        if any(event)
                        else 0
                    ),
                    0,
                    0,
                )
            )
        regs = list(writes(r))
        r[15] = sum(1 << j for j in regs if j < 6) + 128 * any(j > 5 for j in regs)
        if args.tune == "nightrider":
            for j in (1, 3, 5):
                assert j not in regs or j - 1 in regs
                if j - 1 in regs and j not in regs:
                    r[j] = 64
                if j - 1 not in regs:
                    r[j] = 0
            if r[15] & 128 and 7 not in regs:
                r[7] = 64
            r[15] = 0
        result.append(r)
    for i, d in enumerate(tables):
        assert len(d) <= 127
        if a.pitches:
            # Put the first record with a source at offset 128. PITCHROW
            # tests the sign of this index before it changes the pitch.
            order = sorted(d, key=lambda event: bool(event[2]))
            split = sum(not event[2] for event in order)
            assert split < 32 and len(order) - split <= 32
            offsets = {d[event]: 128 + 4 * (j - split) for j, event in enumerate(order)}
            for r in result:
                r[14 + 4 * i] = offsets.get(r[14 + 4 * i], 0)
            tables[i] = {event: j for j, event in enumerate(order)}
            continue
        for r in result:
            r[14 + 4 * i] *= 4 if len(d) < 64 else 2
    return result, tables


def timers(m, tab, tables, fix):
    """Read control, target and source from a record. Retain the live count."""
    data = b""
    for i, d in enumerate(tables):

        def loc(k):
            return absaddr(f"ymxr_tick{i}_{k}")

        start = loc("over")

        def mem(k, n):
            return bytes(m.mu.mem_read(loc(k), n))

        # Keep the existing count path at its original address.
        entry = moveq(0, 0) + tab.read(14 + 4 * i)
        recuts = args.buffer == "code" and args.tune == "nightrider"
        code_at = loc("some") - (6 if recuts else 2)
        entry += branch(start + len(entry), code_at, 0x6600)
        entry += branch(start + len(entry), loc("count"))
        assert start + len(entry) <= loc("count")
        fix[start] = entry
        code = w(0xD040) if len(d) >= 64 else b""
        if recuts:
            code = w(0x50E8) + w(s["WS_CDIRTY"]) + code
        bias = 4
        if a.pitches:
            bias = 128 - 4 * sum(not event[2] for event in d)
            at = absaddr(f"ymxr_p{i}_cs")
            read = tab.read(14 + 4 * i, 1)
            assert len(read) in (2, 4) and m.word(at + 4) >> 8 == 0x6B
            fix[at] = read + (w(0x4E71) if len(read) == 2 else b"")
        code += w(0x287C) + longword(BASE + len(data) - bias) + w(0xD8C0)
        # Code slots emit three longwords for a stop. The plain and
        # row players write the MFP directly.
        coded_slot = args.buffer == "code"
        stop = mem("rstop", 18 if coded_slot else 12)
        code += w(0x141C) + w(0x0802) + w(6) + w(0x6700 + len(stop)) + stop
        fx = s["WS_FX"] + i * s["FX_SIZE"]
        target = w(0xC27C) + w(127) + w(0x1141) + w(fx)
        if not coded_slot:
            target += w(0x08A8) + w(6) + w(fx + s["FX_SHAPE"])
        code += w(0x121C) + w(0x6A00 + len(target)) + target
        code += w(0x1214)
        code += branch(code_at + len(code), loc("sget"), 0x6B00)
        code += branch(code_at + len(code), destination(m, loc("unset")))
        assert code_at + len(code) <= loc("sget"), (len(code), loc("sget") - code_at)
        fix[code_at] = code
        data += b"".join(d)
    return data


def copy_mask(m, targets, fix):
    """Test FX_FIRST and the MFP control only for possible sync copies."""
    start = absaddr("ymxr_cregs")
    code = moveq(3, 0)
    for i, vs in enumerate(targets):
        if not vs:
            continue
        v = next(iter(vs))
        fx = s["WS_FX"] + i * s["FX_SIZE"]
        fv = absaddr("ymxr_fv") + 2 * v * s["FV_STRIDE"]
        code += w(0x0CA8) + longword(fv) + w(fx + s["FX_FIRST"]) + w(0x660E)
        code += (
            w(0x1038) + w([0xFA19, 0xFA1D, 0xFA1B][i]) + w(0x0200) + w(7) + w(0x6704)
        )
        code += w(0x0043) + w(3 << (2 * v))
    code += branch(start + len(code), absaddr("ymxr_skregs"))
    assert start + len(code) < absaddr("ymxr_cread")
    fix[start] = code
    # Copy starts are confined to sync. Bypass the redirection scan.
    k = absaddr("ymxr_kvolumes")
    at = k + bytes(m.mu.mem_read(k, 250)).index(bytes.fromhex("6100"))
    assert destination(m, at) == absaddr("ymxr_cxon")
    fix[at] = branch(at, absaddr("ymxr_played"))


def prepare_voice(a, tab, mem):
    # Prepare the frame values. Nightrider encodes a fine write by a
    # nonzero coarse byte and a coarse write by the sign bit.

    if args.tune == "nightrider":
        data = moveq(4, 0) + tab.read(32, 1) + w(0x1941) + w(8)
        for i in (0, 2, 4):
            data += tab.read(i + 1) + w(0x1940) + w(i + 1)
            part = tab.read(i, 1) + w(0x1741) + w(i) + w(0x887C) + w(256 << (i // 2))
            part += w(0x4A00) + w(0x6A08) + w(0x0200) + w(15) + w(0x1740) + w(i + 1)
            data += w(0x6700 + len(part)) + part
        if args.buffer == "code":
            return data
        addr = absaddr("ymxr_at_synced")
        data += (
            w(0x2A78)
            + w(t.TIMER[0]["vector"])
            + w(0xBBFC)
            + longword(addr + int.from_bytes(mem(addr, 2), "big", signed=True))
            + w(0x6604)
        )
    else:
        data = (
            moveq(4, 0)
            + tab.read(15, 5)
            + tab.read(len(a.rows[0]) - 3 + a.voice, 1)
            + w(0x1941)
            + w(6 + a.voice)
        )
        for i in range(6):
            part = tab.read(i)
            if i & 1:
                part += w(0x0200) + w(15)
            part += w(0x1740) + w(i)
            part += w(0x887C) + w(256 << (i // 2))
            data += w(0x0805) + w(i) + w(0x6700 + len(part)) + part
    return data


def install_sync(a, m, tab, targets):
    """Emit the fixed voice paths in the space for the unused register path."""
    begin = absaddr("ymxr_skregs")
    spare = absaddr("ymxr_sregs")
    spare_end = absaddr("ymxr_ssync")

    def mem(at, n):
        return bytes(m.mu.mem_read(at, n))

    def find(start, pattern, limit=900):
        return start + mem(start, limit).index(bytes.fromhex(pattern))

    space = bytearray()
    patches = {}

    def here():
        return spare + len(space)

    def emit(b):
        space.extend(b)

    def go(at, op=0x6000):
        emit(branch(here(), at, op))

    slen = find(begin, "396c0006000a196c0008000c")
    first = slen - 4
    assert m.word(first) == 0x6100
    busy = slen + 12
    assert m.word(busy) == 0x4A04
    stone = find(busy + 6, "0804000066")
    assert stone == absaddr("ymxr_cstone0")

    tail = absaddr("ymxr_cnoise")
    finish = find(absaddr("ymxr_kvolumes"), "6100", 250)
    assert destination(m, finish) == absaddr("ymxr_cxon")
    sfv = find(busy, "3004c07c0700")
    assert sfv < stone
    # Keep the protected write sequence of ymxr_sfirst.
    sf = absaddr("ymxr_sfirst")
    if args.buffer:
        start = sf + 16
        assert m.word(start) == 0x1E28
    else:
        start = sf + 12
        assert m.word(start) == 0x7400
    end = find(start, "2e0943fa")
    patches[start] = branch(start, here())
    emit(branch(here(), absaddr("ymxr_sdisp"), 0x47FA))
    for i, selection in enumerate(targets):
        if not selection:
            continue
        v = next(iter(selection))
        handlers = absaddr("ymxr_at_synced")
        disp = m.word(handlers + 2 * i)
        handler = handlers + (disp if disp < 32768 else disp - 65536)

        def length(off):
            return moveq(1, 0) + w(0x122C) + w(off + v) + w(0xD241)

        # Only one length varies. For that voice, use the old length
        # unless a new sync starts on this row.
        if v != a.voice:
            fixed = m.word(absaddr("ymxr_sdisp"))
            part = (
                w(0x22FC)
                + longword(handler - 2)
                + w(0x51EB)
                + w(36 + i)
                + w(0x22FC)
                + w(fixed) * 2
            )
        else:
            part = (
                w(0x22FC)
                + longword(handler - 2)
                + length(6)
                + w(0x3C33)
                + w(0x1000)
                + w(0x4A2B)
                + w(36 + i)
                + w(0x51EB)
                + w(36 + i)
                + w(0x6608)
                + length(10)
                + w(0x32F3)
                + w(0x1000)
                + w(0x32C6)
            )
        part += (
            w(0x22FC)
            + longword(absaddr("ymxr_fv") + 2 * v * s["FV_STRIDE"])
            + w(0x32EC)
            + w(2 * v - 6)
            + w(0x0244)
            + w(~(256 << v))
        )
        assert len(part) < 128
        emit(
            w(0x2A78)
            + w(t.TIMER[i]["vector"])
            + w(0xBBFC)
            + longword(handler)
            + w(0x6600 + len(part))
            + part
        )
    go(end)
    b = begin + 8
    data = prepare_voice(a, tab, mem)
    if args.buffer:
        # Advance prepares the slot before play can start a sync.
        # Only play can test the running vector.
        split = len(data) - (12 if args.tune == "nightrider" else 0)
        voices_at = absaddr("tvoices")
        assert voices_at + split + 2 <= absaddr("tadv")
        patches[voices_at] = data[:split] + w(0x4E75)
        data = data[split:]
        b = first
    data += branch(b + len(data), absaddr("ymxr_sfirst"), 0x6100)
    if not args.buffer:
        data += w(0x196C) + w(6 + a.voice) + w(10 + a.voice)
    data += branch(b + len(data), sfv)
    assert b + len(data) < sfv
    patches[b] = data
    # Write unlocked tone registers via MOVEP. R7 marks the remaining
    # writes on Nightrider. The other tunes use bit 7 of the mask.
    if args.tune == "nightrider":
        data = b""
        for i in (0, 2, 4):
            fine = w(0x303C) + w(i << 8) + tab.read(i) + w(0x018A) + w(0)
            coarse = w(0x303C) + w((i + 1) << 8) + w(0x1001) + w(0x018A) + w(0)
            part = fine + w(0x4A01) + w(0x6A00 + len(coarse)) + coarse
            if i == 4:
                part = w(0x0803) + w(i) + w(0x6600 + len(part)) + part
            data += w(0x122C) + w(i + 1) + w(0x6700 + len(part)) + part
        data += tab.read(7)
        data += branch(stone + len(data), finish, 0x6700)
    else:
        data = tab.read(15, 5)
        for i in range(6):
            part = w(0x303C) + w(i << 8) + tab.read(i) + w(0x018A) + w(0)
            part = w(0x0803) + w(i) + w(0x6600 + len(part)) + part
            data += w(0x0805) + w(i) + w(0x6700 + len(part)) + part
        data += w(0x4A05) + branch(stone + len(data) + 2, finish, 0x6A00)
    data += branch(stone + len(data), absaddr("ymxr_fv"), 0x47FA)
    data += branch(stone + len(data), tail)
    assert stone + len(data) <= absaddr("ymxr_treads")
    patches[stone] = data
    assert here() <= spare_end
    patches[spare] = bytes(space)
    return patches


def coded(m, targets, tab):
    """Use only the sync targets of the tune when building code slots."""

    def mem(at, n):
        return bytes(m.mu.mem_read(at, n))

    # Nightrider resolves recuts in the original copy checks.
    patches = {}
    k = absaddr("ymxr_kvolumes")
    finish = next(
        p
        for p in range(k, k + 300, 2)
        if m.word(p) == 0x6100 and destination(m, p) == absaddr("ymxr_bcxon")
    )
    if args.tune != "nightrider":
        start = absaddr("ymxr_cregs")
        out = w(0x2F0E) + moveq(3, 0)
        # Advance models the timer. Read its select from the effect.
        for i, vs in enumerate(targets):
            if vs:
                v = next(iter(vs))
                fx = s["WS_FX"] + i * s["FX_SIZE"]
                fv = absaddr("ymxr_fv") + 2 * v * s["FV_STRIDE"]
                out += w(0x0CA8) + longword(fv) + w(fx + s["FX_FIRST"]) + w(0x660A)
                out += (
                    w(0x4A28)
                    + w(fx + s["FX_SELECT"])
                    + w(0x6704)
                    + w(0x0043)
                    + w(3 << (2 * v))
                )
        out += branch(start + len(out), absaddr("ymxr_csteps"))
        assert start + len(out) < absaddr("ymxr_csteps")
        patches = {start: out}
        patches[finish] = branch(finish, absaddr("ymxr_played"))
        finish = absaddr("ymxr_played")
    # Emit the existing slot layout directly for each active sync.
    sf = absaddr("ymxr_sfirst")
    begin = sf + mem(sf, 60).index(bytes.fromhex("2c0e47e8")) + 2
    end = begin + mem(begin, 240).index(bytes.fromhex("bdc66604"))
    code = branch(begin, absaddr("ymxr_sdisp"), 0x4BFA)
    code += branch(begin + len(code), absaddr("ymxr_afv"), 0x47FA)
    for i, vs in enumerate(targets):
        if not vs:
            continue
        v = next(iter(vs))
        addr = absaddr("ymxr_at_synced")
        handler = addr + int.from_bytes(mem(addr + 2 * i, 2), "big", signed=True)
        part = w(0x2CFC) + longword(handler - 2)

        def length(offset):
            return moveq(1, 0) + w(0x122C) + w(offset + v) + w(0xD241)

        if v == a.voice:
            part += length(6) + w(0x3A35) + w(0x1000)
            part += w(0x4A2D) + w(36 + i) + w(0x51ED) + w(36 + i) + w(0x6608)
            part += length(10) + w(0x3CF5) + w(0x1000) + w(0x3CC5)
        else:
            part += (
                w(0x51ED) + w(36 + i) + w(0x2CFC) + w(m.word(absaddr("ymxr_sdisp"))) * 2
            )
        part += w(0x2CFC) + longword(absaddr("ymxr_fv") + 2 * v * s["FV_STRIDE"])
        part += (
            w(0x3CEC)
            + w(2 * v - 6)
            + w(0x376C)
            + w(2 * v - 6)
            + w(2 * v)
            + w(0x0244)
            + w(~(256 << v))
        )
        assert len(part) < 128
        code += (
            w(0x0C28)
            + w(10)
            + w(s["WS_FX"] + i * s["FX_SIZE"] + s["FX_SHAPE"])
            + w(0x6600 + len(part))
            + part
        )
    code += branch(begin + len(code), end)
    assert begin + len(code) <= end
    if a.voice == 1:
        patches[begin] = code
    else:
        # A single possible sync needs a fixed slot length. Skip the
        # whole call when the model has a different shape.
        (sync_timer,) = [j for j, vs in enumerate(targets) if vs]
        call = mem(sf + 8, 6)
        assert call[:4] == bytes.fromhex("2cfc4eac")
        body = call + w(0x3CFC) + w(s["SLOT"])
        body += branch(sf + len(body), absaddr("ymxr_sdisp"), 0x4BFA)
        body += branch(sf + len(body), absaddr("ymxr_afv"), 0x47FA)
        body += part + w(0x429E)
        body += branch(sf + len(body), absaddr("ymxr_sfv"), 0x47FA) + w(0x4E75)
        assert sf + len(body) < end
        patches[sf] = body

    # Play runs one or two groups of protected writes. Preserve the
    # writes at level 7. Only Airwolf can have a second group.
    p = absaddr("ymxr_pfirstc")
    old = mem(p, 150)
    assert old[:6] == bytes.fromhex("245f48e70316")
    single = old[32:62]
    assert single[-2:] == w(0x46C6)
    ret = w(0x4CDF) + w(0x28C0) + w(0x588A) + w(0x4ED2)
    op = w(0x245F) + w(0x48E7) + w(0x0314)
    if a.voice == 2:
        op += w(0x548A) + old[12:26] + single + ret
    else:
        op += w(0x3E1A) + old[12:30] + w(0x6600 + len(single) + len(ret)) + single + ret
        op += old[64 : old.index(w(0xB5CE), 90)] + w(0x46C6) + ret
    assert len(op) <= old.index(w(0x4ED2)) + 2
    patches[p] = op
    # Compute the selected period and length once. The existing
    # code still emits the updates for unlocked frame values.
    sk = absaddr("ymxr_skregs")
    at = sk + 8
    block = mem(sk, 1600)
    fv = sk + block.index(bytes.fromhex("3004c07c0700"))
    body = prepare_voice(a, tab, mem)
    if a.voice == 2:
        body += (
            w(0x0C28)
            + w(s["SHAPE_SYNCED"])
            + w(s["WS_FX"] + sync_timer * s["FX_SIZE"] + s["FX_SHAPE"])
            + w(0x6604)
        )
    body += branch(at + len(body), sf, 0x6100)
    body += w(0x196C) + w(6 + a.voice) + w(10 + a.voice)
    body += branch(at + len(body), fv)
    assert at + len(body) <= fv
    patches[at] = body

    # Store register words in the slot. The high word of d3 is the
    # copy mask and the low word counts the bytes of the write steps.
    at = sk + block.index(bytes.fromhex("47ea0008"))
    body = mem(at, 4)
    output = w(0x36C0) + w(0x5D43)
    if args.tune == "nightrider":
        for i in (0, 2, 4):
            fine = w(0x303C) + w(i << 8) + tab.read(i) + output
            coarse = w(0x303C) + w((i + 1) << 8) + w(0x1001) + output
            part = fine + w(0x4A01) + w(0x6A00 + len(coarse)) + coarse
            if i == 4:
                part = w(0x0803) + w(i + 16) + w(0x6600 + len(part)) + part
            body += w(0x122C) + w(i + 1) + w(0x6700 + len(part)) + part
        body += tab.read(7)
        condition = 0x6700
    else:
        body += tab.read(15, 5)
        for i in range(6):
            part = w(0x303C) + w(i << 8) + tab.read(i) + output
            if any(i // 2 in vs for vs in targets):
                part = w(0x0803) + w(i + 16) + w(0x6600 + len(part)) + part
            body += w(0x0805) + w(i) + w(0x6700 + len(part)) + part
        body += w(0x4A05)
        condition = 0x6A00
    body += branch(at + len(body), finish, condition)
    body += branch(at + len(body), absaddr("ymxr_afv"), 0x49FA)
    body += branch(at + len(body), absaddr("ymxr_cnoise"))
    assert at + len(body) < absaddr("ymxr_treads")
    patches[at] = body
    return patches


def install(m, memory, patches):
    if memory:
        m.mu.mem_map(BASE, (len(memory) + 4095) & ~4095)
        m.mu.mem_write(BASE, bytes(memory))

    for label, blob in patches.items():
        assert t.CODE <= label and label + len(blob) <= t.CODE + len(code)
        m.mu.mem_write(label, blob)
    m.mu.ctl_remove_cache(t.CODE, t.CODE + len(code))
    if memory:
        m.mu.mem_protect(BASE, (len(memory) + 4095) & ~4095, 5)


def profile_steps(m, counter):
    """Count cycles between step entries during play or advance."""
    from collections import Counter

    if args.buffer == "code":
        labels = (
            "bhead",
            "bmodel",
            "bmodeled",
            "pitches",
            "frame",
            "tick1_over",
            "tick2_over",
            "regs",
            "cregs",
            "skregs",
            "sfirst",
            "cnoise",
            "kvolumes",
            "bcxon",
            "played",
        )
    else:
        labels = (
            "frame",
            "regs",
            "cregs",
            "skregs",
            "sfirst",
            "cstone0",
            "cnoise",
            "cxon",
            "played",
        )
    steps = {absaddr("ymxr_" + key): key for key in labels}
    begin = absaddr("ymxr_skregs")
    block = bytes(m.mu.mem_read(begin, 1600))
    steps[begin + block.index(bytes.fromhex("3004c07c0700"))] = "sfv"
    if args.buffer == "code":
        steps[begin + block.index(bytes.fromhex("47ea0008"))] = "tones"
    else:
        steps[begin + block.index(bytes.fromhex("396c0006000a196c0008000c"))] = (
            "lengths"
        )
    m.profile = Counter()
    m.phase = None
    raw = counter.counter
    inner = raw._settle

    def settle(nxt):
        old = raw.cycles
        pending = raw.pending
        inner(nxt)
        if pending and m.phase:
            pc = pending[0]
            m.phase = steps.get(pc, m.phase)
            key = "reader" if m.span[0] <= pc < m.span[1] else m.phase
            m.profile[key] += raw.cycles - old

    raw._settle = settle


def fixture():
    m, _, _, _, _ = pack(a, b, list(map(bytes, a.rows)))
    _, cost = play(a, m, 512)
    count = m.profile
    assert sum(count.values()) == sum(cost)
    for name, value in (
        ("play", sum(cost)),
        ("ymxr_sfirst", count["sfirst"]),
        ("ymxr_cregs", count["cregs"]),
        ("ymxr_cxon", count["cxon"]),
        ("lengths and sync", count["lengths"]),
        ("DTX", count["reader"]),
    ):
        line = f"| {name} | {value/len(cost):.1f} |"
        print(line)
        if args.check:
            assert line in document


def play(tune, m, n, varied=False):
    m.ticking = True
    timers = t.Timers.of_machine(
        m,
        tune.effects,
        t.claims_of(m, m.ws, m.symbols, tune.claim_list is not None),
    )
    timers.apply(m.mfp)
    counter = t.CyclesOn(cycles)
    counter.attach(m, image=m.span)
    m.ct = counter
    if args.tune == "sync-copies" or (args.tune == "hard" and args.buffer == "code"):
        profile_steps(m, counter)
    trace, plays = [], []

    def measure(call):
        counter._settle(None)
        m.phase = "entry" if call == "advance" or args.tune == "sync-copies" else None
        before = counter.cycles
        assert m.call(call, a0=m.ws) == int(call == "advance")
        counter._settle(None)
        m.phase = None
        return counter.cycles - before

    def observe():
        gaps = (
            t.sync_gaps(
                m,
                lambda at: absaddr("ymxr_pss" if args.buffer == "code" else "ymxr_ssel")
                <= at
                < absaddr("ymxr_ssites"),
            )
            if tune.syncs
            else []
        )
        return (
            tuple(write for _, _, write in m.timed),
            tuple(m.long(d["vector"]) for d in t.TIMER),
            gaps,
        )

    m.advances = []
    for i in range(n):
        if args.buffer:
            m.advances.append(measure("advance"))
            assert not m.mfp and not m.psg
        plays.append(measure("play"))
        log = [observe()]
        log.append(bytes(m.mu.mem_read(m.ws + s["WS_FX"], s["FX_SIZE"] * 4)))
        if tune.syncs:
            state = tuple(
                bytes(m.mu.mem_read(absaddr(label), n))
                for label, n in [("ymxr_slen", 3), ("ymxr_sfv", 6), ("ymxr_snew", 3)]
            )
            if tune.copy:
                state += tuple(
                    m.byte(absaddr("ymxr_fv") + j * s["FV_STRIDE"]) for j in range(14)
                )
            log[1] = (log[1], state)
        timers.apply(m.mfp)
        scale = (0.75, 1.25, 1.0, 1.0)[i % 4] if varied else 1.0
        for j in timers.due(scale * t.MFP_CLOCK / tune.rate):
            if t.can_tick(m, j):
                m.interrupt(t.TIMER[j]["vector"])
                log.append((j, observe()))
            timers.apply(m.mfp)
        trace.append(log)
    return trace, plays


def advance_profile(m, label):
    groups = {
        "Ring and calls": ("entry", "bhead", "bmodel", "bmodeled", "regs", "played"),
        "Pitch changes": ("pitches",),
        "Timer steps": ("frame", "tick1_over", "tick2_over"),
        "Copy checks": ("cregs", "bcxon"),
        "Voice preparation": ("skregs", "sfirst", "sfv"),
        "Register block": ("tones", "cnoise", "kvolumes"),
        "DTX": ("reader",),
    }
    total = 0
    for name, keys in groups.items():
        value = sum(m.profile[key] for key in keys)
        total += value
        row = f"| {name} | {label} | {value/len(m.advances):.1f} |"
        print(row)
        if args.check:
            assert row in document
    assert total == sum(m.advances)


def report(label, trace, cost, m, blob, image, state, records):
    ram = image + state + len(records)
    mean = statistics.mean(cost)
    ticks = sum(len(log) - 2 for log in trace)
    slots = int.from_bytes(blob[20:22], "big")
    tag = "pairs" if pairs else "single"
    name = args.tune
    result = f"| {name} | {tag} | {label} | {mean:.1f} | {max(cost)} | {m.ct.image/len(cost):.1f} | {ram} |"
    size = f"| {name} | {tag} | {label} | {slots} | {len(blob)} | {image} | {state} | {len(records)} |"
    if args.buffer:
        adv = m.advances
        total = statistics.mean([x + y for x, y in zip(cost, adv)])
        result = f"| {name} | {tag} | {args.buffer} | {label} | {mean:.1f} | {max(cost)} | {statistics.mean(adv):.1f} | {max(adv)} | {total:.1f} |"
        size = f"| {name} | {args.buffer} | {label} | {len(code)} | {s['YMXR_FIXED']} | {t.slot_bytes(a,plain,0)} | {ram} |"
    schedule = "varied" if args.varied else "regular"
    coverage = f"| {name} | {len(cost)} | {a.rate} | {schedule} | {ticks} |"
    print(coverage, result, size, sep="\n", flush=True)
    if args.tune == "hard" and args.buffer == "code":
        advance_profile(m, label)
    if args.check:
        assert result in document and size in document
        assert coverage in document
    return ram


def compare():
    targets = analyse(a)
    profiles = {
        "nightrider": (33, 2, [{2}, set(), set(), set()]),
        "airwolf": (33, 1, [{0}, set(), {1}, set()]),
        "hard": (45, 2, [set(), {2}, set(), set()]),
    }
    assert (len(a.rows[0]), a.voice, targets) == profiles[args.tune]
    orig, blob, image, state, _ = pack(a, b, list(map(bytes, a.rows)))
    ref, cost = play(a, orig, a.R, args.varied)
    budget = report("main", ref, cost, orig, blob, image, state, b"")
    rows, tables = encode(a)
    m, blob, image, state, stride = pack(a, b, rows)
    tab = Table(blob, 1 if args.buffer == "rows" else stride)
    if args.buffer == "code":
        fix = coded(m, targets, tab)
    else:
        fix = install_sync(a, m, tab, targets)
        copy_mask(m, targets, fix)
        if args.buffer:
            # The host leaves the register block unchanged in this trial.
            # The slot already has a valid BS_BLOCK after init.
            ready = absaddr("ymxr_bgathered")
            fix[ready + 6] = branch(ready + 6, absaddr("tadv"), 0x6100) + branch(
                ready + 10, absaddr("ymxr_bkeep") + 4
            )
            merge = absaddr("ymxr_bfrow")
            fix[merge] = branch(merge, absaddr("ymxr_frow"), 0x6100)
    data = timers(m, tab, tables, fix)
    install(m, data, fix)
    trace, cost = play(a, m, a.R, args.varied)
    assert len(trace) == len(ref)
    for i, (before, after) in enumerate(zip(ref, trace)):
        assert before == after, f"trace mismatch at frame {i}"
    assert report("trial", trace, cost, m, blob, image, state, data) <= budget


if __name__ == "__main__":
    if not __debug__:
        raise SystemExit("Run with assertions enabled")
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "tune", choices=["airwolf", "nightrider", "hard", "sync-copies"]
    )
    parser.add_argument("--buffer", choices=["rows", "code"])
    parser.add_argument("--pairs", action="store_true")
    parser.add_argument("--varied", action="store_true")
    parser.add_argument(
        "--check", action="store_true", help="verify the tables in doc/rhyme-stream.md"
    )
    args = parser.parse_args()
    if args.check and args.buffer and (args.varied or args.pairs):
        parser.error("The buffered tables use regular ticks and single rings")
    pairs = ["-pairs"] if args.pairs else []
    t.with_movep(cycles)
    t.MAP = True
    t.DEFINES = [t.MAP_ON, t.DEFER_ON]
    if args.buffer:
        t.DEFINES.append(t.BUF_ON)
        if args.buffer == "code":
            t.DEFINES.remove(t.DEFER_ON)
    if args.tune == "nightrider":
        t.PCREL = False
        t.DEFINES.append("-dYMXR_PCREL=0")
    plain = t.build(t.DEFINES)
    code, s = plain
    if args.check:
        document = (Path(t.ROOT) / "doc/rhyme-stream.md").read_text().splitlines()
    if args.tune == "sync-copies":
        if args.buffer or pairs or args.varied:
            parser.error("Use the plain core for the fixture")
        a, b = read(os.path.join(t.ROOT, "doc/conformance/tunes/sync-copies.ymxr"))
        fixture()
    else:
        a, b = read(os.environ[args.tune.upper()])
        compare()
