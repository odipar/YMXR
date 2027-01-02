"""Build and compare streamed 68000 players. See doc/rhyme-stream.md."""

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


def longword(n):
    return struct.pack(">I", n)


def absaddr(label):
    return t.CODE + s[label]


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

    workspace = t.BUFFERED_WS + (16384 - aligned if a.pitches else 0)
    return data, blob, len(image), state, stride, workspace


def machine(packed):
    data, _, image, _, _, workspace = packed
    m = t.Machine(code, s, data)
    m.ws = workspace
    result = m.call("init", a0=t.FILE, a1=m.ws, a3=0)
    assert result == 0, result
    begin = t.FILE + a.image_at
    m.span = (begin, begin + image)
    return m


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


def specialize(a, rows, tables):
    """Classify records offline. Keep the index, count column and record size."""
    kinds = {
        "airwolf": ("SQUARE", "SQUARE", "SQUARE"),
        "nightrider": ("NONE", "LOOP", "NONE"),
        "hard": ("ONE", "SYNC", "RATE"),
    }[args.tune]
    # An index can occur with different live counts. Use the short
    # path only if every occurrence has the required count flag.
    for i, events in enumerate(tables):
        kind = kinds[i]
        counts = {}
        for row in rows:
            at = 14 + i * 4
            counts.setdefault(row[at], set()).add(bool(row[at + 3]))
        scale = 2 if len(events) >= 64 else 4
        bias = 128 - 4 * sum(not event[2] for event in events) if a.pitches else 4
        tagged = {}
        for j, event in enumerate(events):
            ctrl, target, source, tag = event
            index = (j * 4 + bias) if a.pitches else (j + 1) * scale
            src = source & 127
            if not target and counts[index] == {bool(ctrl)}:
                if src and src != a.copy:
                    _, length, repeat, cols = a.sources[src]
                    if not repeat and len(cols) == 1:
                        if (
                            kind == "SQUARE"
                            and length == 2
                            and ctrl < 0x90
                            and src < 32
                        ):
                            tag = src * 8
                        if kind == "LOOP" and length > 2 and ctrl < 0x90 and src < 64:
                            tag = src * 4
                        if kind == "ONE" and length == 1 and ctrl >= 0xE0 and src < 32:
                            tag = src * 8
                if source == 0 and (ctrl & 0xF0) in (0x80, 0xC0):
                    if kind == "RATE" or (kind == "SYNC" and ctrl & 0x40):
                        tag = ctrl & 7
            tagged[bytes((ctrl, target, source, tag))] = events[event]
        tables[i] = tagged
    return kinds


def include(packed, targets, tables, rows):
    """Compile the live column offsets, constants and timer records for RMAC."""
    _, blob, _, _, stride, _ = packed
    slots = blob[24 : 24 + int.from_bytes(blob[8:10], "big")]
    constants = blob[24 + len(slots) :]

    def read(col):
        slot = slots[col]
        if slot == 255:
            return -1 - constants[slots[:col].count(255)]
        return slot * (1 if args.buffer == "rows" else stride)

    active = [(i, v) for i, vs in enumerate(targets) for v in vs]
    values = {k: int(v) for k, v in (flag[2:].split("=") for flag in t.DEFINES)}
    values.update(
        RH_LIMIT=s["ymxr_ref"] - s["ymxr_base"],
        RH_INLINE=args.tune == "nightrider",
        RH_VARIABLE=a.voice,
        RH_TWO=len(active) == 2,
        RH_LOCKS=sum(3 << (2 * v) for _, v in active),
        RH_MIXER=read(7),
        RH_MASK=read(15),
        RH_LENGTH=read(len(slots) - 3 + a.voice),
    )
    for n in range(6):
        values[f"RH_COL{n}"] = read(n)
    if args.specialize:
        tables = tables.copy()
        values["RH_PLANS"] = 1
        for n, kind in enumerate(("NONE", "SQUARE", "LOOP", "ONE", "SYNC", "RATE")):
            values["RH_" + kind] = n
        for i, kind in enumerate(specialize(a, rows, tables)):
            key = "abc"[i]
            values["RH_KIND" + key] = values["RH_" + kind]
            values["RH_COUNT" + key] = read(17 + 4 * i)
            if kind == "SQUARE":
                values["RH_REG" + key] = (8, 10, 9)[i]
    calls = ["                .macro  RH_TARGETS"]
    for key, (i, v) in zip("AB", active):
        values[f"RH_TIMER_{key}"] = i
        values[f"RH_VOICE_{key}"] = v
        values[f"RH_CTRL_{key}"] = t.TIMER[i]["ctrl"]
        calls.append(
            f"                RH_ACTIVE {i},{v},${t.TIMER[i]['vector']:X},ymxr_syn{i}"
        )
    calls.append("                .endm")
    records = ["                .macro  RH_RECORDS"]
    for i, events in enumerate(tables):
        key = "abc"[i]
        timer = t.TIMER[i]
        assert timer["shift"] == 0
        values[f"RH_INDEX{key}"] = read(14 + 4 * i)
        values[f"RH_DOUBLE{key}"] = len(events) >= 64 and not a.pitches
        values[f"RH_BIAS{key}"] = (
            128 - 4 * sum(not event[2] for event in events) if a.pitches else 4
        )
        values[f"RH_CTRL{key}"] = timer["ctrl"]
        values[f"RH_DROP{key}"] = 255 - (1 << timer["bit"])
        values[f"RH_IPR{key}"] = timer["ier"] + 4
        records.append(f"rh_table{key}:")
        for event in events:
            records.append(
                "                dc.b    " + ",".join(f"${b:02X}" for b in event)
            )
    records.append("                .endm")
    settings = [
        f"{k:16} equ     {int(v) if v<65536 else f'${v:X}'}" for k, v in values.items()
    ]
    return "\n".join(settings + calls + records) + "\n"


def assemble(directory, packed, targets, tables, rows):
    root = Path(t.ROOT) / "68k"
    source = root / "test/emu/rhyme_stream.S"
    directory.mkdir(parents=True, exist_ok=True)
    if any(directory.iterdir()):
        raise SystemExit("Use an empty build directory")
    (directory / "rhyme.inc").write_text(include(packed, targets, tables, rows))
    (directory / "tune.bin").write_bytes(packed[0])
    for fmt, out in [("-fb", "player.o"), ("-fr", "player.bin")]:
        subprocess.run(
            [t.RMAC, "-m68000", fmt, "-i" + str(root), "-o", out, str(source)],
            cwd=directory,
            check=True,
        )
    binary, symbols = t.object_file((directory / "player.o").read_bytes())
    assert binary == (directory / "player.bin").read_bytes()
    assert len(binary) == len(plain[0])
    if any(v != a.voice for group in targets for v in group):
        at = symbols["rh_fixed"]
        word = struct.pack(">H", symbols["TWS_D1"] & 65535)
        assert binary[at : at + 4] == word * 2, "invalid fixed sync displacements"
    return binary, symbols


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
    if "rh_tones" in s:
        steps[absaddr("rh_tones")] = "tones"
        steps[absaddr("rh_frame_values")] = "sfv"
        for i in (1, 2):
            steps[absaddr("rh_timer" + "abc"[i])] = f"tick{i}_over"
    else:
        begin = absaddr("ymxr_skregs")
        block = bytes(m.mu.mem_read(begin, 1600))
        steps[begin + block.index(bytes.fromhex("3004c07c0700"))] = "sfv"
        if args.buffer == "code":
            steps[begin + block.index(bytes.fromhex("47ea0008"))] = "tones"
        else:
            steps[begin + block.index(bytes.fromhex("396c0006000a196c0008000c"))] = (
                "lengths"
            )
    # Split the generated instructions at timer boundaries. The next
    # instruction at each boundary leaves a6 unchanged.
    boundaries = {}
    if args.buffer == "code" and "rh_tones" in s:
        boundaries = {absaddr("rh_timer" + key): i for i, key in enumerate("abc")}
        boundaries[absaddr("ymxr_regs")] = 3
        m.fragments = Counter()
        m.scans = 0
        m.model_calls = m.slot_writes = 0
        change, periods, recuts, stop = map(
            absaddr, ("ymxr_mtakek", "ymxr_mpre", "ymxr_bres", "ymxr_bstop")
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
            if boundaries:
                # The envelope steps can return to ymxr_regs. Only the
                # first visit ends the last timer fragment.
                if pc in boundaries and m.phase != "regs":
                    end = m.mu.reg_read(cycles.A[6])
                    if boundaries[pc]:
                        size = end - m.begin
                        assert 0 <= size <= m.slot_size
                        fragment = bytes(m.mu.mem_read(m.begin, size)) if size else b""
                        m.fragments[fragment] += 1
                    m.begin = end
                if pc in steps and steps[pc] == "bmodel":
                    m.scans += 1
            m.phase = steps.get(pc, m.phase)
            key = "reader" if m.span[0] <= pc < m.span[1] else m.phase
            elapsed = raw.cycles - old
            m.profile[key] += elapsed
            if boundaries and key in ("frame", "tick1_over", "tick2_over"):
                if change <= pc < periods or recuts <= pc < stop:
                    m.model_calls += elapsed
                # MOVE to (a6)+ or CLR.B/W/L (a6)+.
                op = (pending[1][0] << 8) | pending[1][1]
                if (op >> 12 in (1, 2, 3) and op & 0xFC0 == 0xCC0) or op in (
                    0x421E,
                    0x425E,
                    0x429E,
                ):
                    m.slot_writes += elapsed

    raw._settle = settle


def fixture():
    m = machine(pack(a, b, list(map(bytes, a.rows))))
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


def effects(m):
    """Compare the two internal pointers by symbol in a copy of the trace."""
    fx = bytearray(m.mu.mem_read(m.ws + s["WS_FX"], s["FX_SIZE"] * 4))
    if "rh_used" in s:
        parked = [s[key] for key in ("FX_FIRST", "FX_FIRST2", "FX_FIRST3")]
        if args.buffer == "code":
            parked.append(s["FX_FROM"])
        for label, offset, fields in (
            ("ymxr_park", 0, parked),
            ("ymxr_nomap", -1, [s["FX_LMAP"] + 4 * j for j in range(4)]),
        ):
            pointer = longword(absaddr(label) + offset)
            reference = longword(t.CODE + plain[1][label] + offset)
            for i in range(4):
                for field in fields:
                    pos = i * s["FX_SIZE"] + field
                    # A pitch select can replace the high byte of FX_FIRST2.
                    first = int(
                        field == s["FX_FIRST2"]
                        and args.buffer != "code"
                        and bool(a.pitches)
                    )
                    if fx[pos + first : pos + 4] == pointer[first:]:
                        fx[pos + first : pos + 4] = reference[first:]
    return bytes(fx)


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
    if args.tune == "sync-copies" or args.buffer == "code":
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
        log.append(effects(m))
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
    ram = image + state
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
        size = f"| {name} | {args.buffer} | {label} | {len(code)} | {s['YMXR_FIXED']} | {t.slot_bytes(a,(code,s),0)} | {ram} |"
    schedule = "varied" if args.varied else "regular"
    coverage = f"| {name} | {len(cost)} | {a.rate} | {schedule} | {ticks} |"
    print(coverage, result, size, sep="\n", flush=True)
    if args.tune == "hard" and args.buffer == "code":
        advance_profile(m, label)
    if args.buffer == "code" and label != "main":
        assert sum(m.fragments.values()) == 3 * len(cost)
        timer = sum(m.profile[k] for k in ("frame", "tick1_over", "tick2_over"))
        space = s["ymxr_ref"] - s["rh_used"]
        distinct = sum(map(len, m.fragments))
        emitted = sum(len(k) * v for k, v in m.fragments.items())
        row = f"| {name} | {label} | {timer/len(cost):.1f} | {m.scans} | {space} | {emitted} | {distinct} |"
        parts = f"| {name} | {label} | {m.profile['bmodel']/len(cost):.1f} | {m.model_calls/len(cost):.1f} | {m.slot_writes/len(cost):.1f} |"
        print(row, parts, sep="\n")
        if args.check:
            assert row in document and parts in document
    if args.check:
        assert result in document and size in document
        assert coverage in document
    return ram


def compare():
    global code, s
    targets = analyse(a)
    profiles = {
        "nightrider": (33, 2, [{2}, set(), set(), set()]),
        "airwolf": (33, 1, [{0}, set(), {1}, set()]),
        "hard": (45, 2, [set(), {2}, set(), set()]),
    }
    assert (len(a.rows[0]), a.voice, targets) == profiles[args.tune]

    rows, tables = encode(a)
    trial = pack(a, b, rows)
    if args.build:
        assemble(args.build, trial, targets, tables, rows)
        return
    with tempfile.TemporaryDirectory() as work:
        candidate = assemble(Path(work), trial, targets, tables, rows)
    t.with_movep(cycles)
    original = pack(a, b, list(map(bytes, a.rows)))
    orig = machine(original)
    ref, cost = play(a, orig, a.R, args.varied)
    budget = report("main", ref, cost, orig, *original[1:4], b"")
    code, s = candidate
    m = machine(trial)
    if args.buffer == "code":
        m.slot_size = t.slot_bytes(a, candidate, 0)
    data = b"".join(event for table in tables for event in table)
    trace, cost = play(a, m, a.R, args.varied)
    assert len(trace) == len(ref)
    for i, (before, after) in enumerate(zip(ref, trace)):
        assert before == after, f"trace mismatch at frame {i}"
    label = "compiled" if args.specialize else "trial"
    assert report(label, trace, cost, m, *trial[1:4], data) <= budget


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
    parser.add_argument(
        "--build", type=Path, help="assemble in an empty directory and skip emulation"
    )
    parser.add_argument(
        "--specialize",
        action="store_true",
        help="compile frequent timer changes for code slots",
    )
    args = parser.parse_args()
    if args.specialize and args.buffer != "code":
        parser.error("--specialize requires --buffer code")
    if args.build and (args.check or args.varied or args.tune == "sync-copies"):
        parser.error("--build needs a private tune and excludes --check and --varied")
    if args.check and args.buffer and (args.varied or args.pairs):
        parser.error("The buffered tables use regular ticks and single rings")
    pairs = ["-pairs"] if args.pairs else []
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
        t.with_movep(cycles)
        fixture()
    else:
        a, b = read(os.environ[args.tune.upper()])
        compare()
