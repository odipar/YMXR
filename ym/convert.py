"""Converts YM dumps to the columns of the schema, and measures the packed
size of each column.

Usage: convert.py corpus - all tunes of the corpus as DTX2 files with
                             each unit, the size of each column, and the
                             upper limits
       convert.py envelope - the envelope columns with the reserved 0, and
                             with set bits in the shape column
       convert.py frame    - the work of the player in each frame

The corpus is in YM_CORPUS (measure.py). The program dtx-write of DTX
writes the DTX2 files. It is the one in DTX_WRITE, or else the one in the
path, and is built from go/cmd/dtx-write of DTX. DTX_RING is the size of
the ring in bytes, which is 960 by default, as in dtx-write. JOBS is the
number of tunes that are converted at the same time.
"""
import collections, os, struct, subprocess, sys, tempfile, shutil
from concurrent.futures import ProcessPoolExecutor
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import measure as M

# The columns of doc/SPEC.md section 1: thirty columns of one byte. Column i
# is for register Ri from 0 to 13, and then there are four columns for each
# effect.
C = 30
NAMES = ["toneA.f", "toneA.c", "toneB.f", "toneB.c", "toneC.f", "toneC.c",
         "noise", "mix", "volA", "volB", "volC", "env.f", "env.c", "shape"]
NAMES += [f"{w}{i}" for i in range(4)
          for w in ("target", "source", "control", "count")]
EFFECT = 14                      # the target column of the first effect
# For each column that uses all bits of its byte: the column and the bit that
# mark a 0 as a value (SPEC 1.1). The four count columns do not have such a
# bit.
BESIDE = {0: (1, 0x40), 2: (3, 0x40), 4: (5, 0x40),
          11: (13, 0x40), 12: (13, 0x20)}
COUNTS = (17, 21, 25, 29)
# the high bits of the control column (SPEC 1.9)
TIMER_RESET, PLACE_RESET = 0x40, 0x20

# from the type in bits 7-6 of the code in a YM6 dump (ymxs.md, Reading) to
# the kind of source
YM_KIND = {0x00: 1, 0x40: 2, 0x80: 3, 0xC0: 4}
DTX_WRITE = os.environ.get("DTX_WRITE", "dtx-write")
RING = int(os.environ.get("DTX_RING", "960"))
# The flag for copies from the literal stream in DTX2: "-copies", or
# "-copiesS" for a search of S seconds (dtx-write of DTX).
COPIES = os.environ.get("DTX_COPIES", "")
JOBS = int(os.environ.get("JOBS", str(os.cpu_count() or 1)))

def load(path, tmp):
    """Returns (nf, get, format) for a file of the corpus, or None. The format
    is the first four bytes of the dump."""
    d = M.payload(path, tmp)
    got = M.regs(d) if d else None
    if not got:
        return None
    nf, g = got
    return nf, g, d[:4].decode("latin-1")

def effect_slots(r, ym6):
    """Returns the two effect slots of a frame, each as (kind, target, data,
    select, count), with kind 0 for an empty one. In YM6, bits 7-6 of the
    code are the kind. YM5 does not have these bits: its first slot is a
    SID voice and its second a digidrum (ymxs.md, Reading). The prescaler
    select of the dump is that of the MFP, 1 to 7, as in SPEC 1.9."""
    out = []
    for slot, (code_r, pre_r, cnt_r) in enumerate(((1, 6, 14), (3, 8, 15))):
        code = r[code_r] & 0xF0
        voice = ((code >> 4) & 3) - 1
        pre, cnt = r[pre_r] >> 5, r[cnt_r]
        if voice < 0 or pre == 0 or cnt == 0:
            out.append((0, 0, 0, 0, 0)); continue
        kind = YM_KIND[code & 0xC0] if ym6 else (1 if slot == 0 else 2)
        target = 13 if kind == 4 else 8 + voice
        out.append((kind, target, r[8 + voice] & 0x1F, pre, cnt))
    return out

def registers(r):
    """Returns R0 to R13 of a frame. The shape is None if the dump does not
    write R13. YM5 and YM6 have the flags of the effects in the unused bits
    (measure.py)."""
    return [r[0], r[1] & 15, r[2], r[3] & 15, r[4], r[5] & 15,
            r[6] & 0x1F, r[7] & 0x3F, r[8] & 0x1F, r[9] & 0x1F, r[10] & 0x1F,
            r[11], r[12], (r[13] & 15) if r[13] != 0xFF else None]

def rows(nf, g, ym6):
    """Returns the thirty columns of a tune, with one byte for each frame, and
    the number of its sources. A column is set if its value differs from
    the one that the player has. Otherwise it is 0, which the player does
    not read (R3.6), and which packed smallest of the values that were
    tried.

    In a YM dump, an effect is a kind and a value in a volume register.
    Each different pair becomes a source of the tune. They are numbered
    from 1 in the order in which they occur."""
    cols = [bytearray() for _ in range(C)]
    kept = [None] * 14               # the current R0 to R13 of the player
    fx_held = [None] * 4             # (target, source) of each effect
    target_held = [None] * 4
    rate_held = [None] * 4           # (select, count) of each timer
    sources = {}
    for f in range(nf):
        r = [g(i, f) for i in range(16)]
        fx = effect_slots(r, ym6)
        owned = {t for k, t, _, _, _ in fx if k}
        reg = registers(r)
        out = [0] * C
        # The columns that use all bits of their byte are written if the value
        # changes. For a change to 0, the bit beside them is set (SPEC 1.1).
        for c, (beside, bit) in BESIDE.items():
            if reg[c] != kept[c]:
                out[c] = reg[c]
                if reg[c] == 0:
                    out[beside] |= bit
                kept[c] = reg[c]
        # The columns with a set bit: coarse tone, noise, mixer and volumes. A
        # row does not write a register that an effect uses (section 6). The
        # row that stops the effect sets it again (1.3).
        for c in (1, 3, 5, 6, 7, 8, 9, 10):
            if c in owned:
                kept[c] = None
                continue
            if reg[c] != kept[c]:
                out[c] |= 0x80 | reg[c]
                kept[c] = reg[c]
        # The shape is set if the dump writes R13, which restarts the envelope
        # (1.6), except if an effect uses R13.
        if reg[13] is not None and 13 not in owned:
            out[13] |= 0x80 | reg[13]
        # The effects: a start sets the source, the rate, and the resets of
        # the timer and the place. A stop sets source 0 (1.8, 1.9, section 6).
        for i, (kind, target, data, pre, cnt) in enumerate(fx):
            t, s, ctl, count = (EFFECT + 4*i + j for j in range(4))
            if not kind:
                if fx_held[i] is not None:
                    out[s] = 0x80
                    fx_held[i] = None
                continue
            number = sources.setdefault((kind, data), len(sources) + 1)
            if target != target_held[i]:
                out[t] = 0x80 | target
                target_held[i] = target
            starting = fx_held[i] != (target, number)
            if starting:
                out[s] = 0x80 | (number & 0x7F)
                out[ctl] = 0x80 | TIMER_RESET | PLACE_RESET | pre
                out[count] = cnt
                fx_held[i] = (target, number)
            else:
                if rate_held[i][0] != pre:
                    out[ctl] = 0x80 | pre
                if rate_held[i][1] != cnt:
                    out[count] = cnt
            rate_held[i] = (pre, cnt)
        for c in range(C):
            cols[c].append(out[c])
    return cols, len(sources), {k for k, _ in sources}

def is_set(cols, c, f):
    """Whether row f sets column c: its set bit, or for a column that uses all
    bits of its byte, a value other than 0 or the bit beside it (SPEC 1.1)."""
    v = cols[c][f]
    if c in BESIDE:
        beside, bit = BESIDE[c]
        return v != 0 or bool(cols[beside][f] & bit)
    if c in COUNTS:
        return v != 0
    return bool(v & 0x80)

def frame_work(cols, nf):
    """Returns for each frame the number of columns that are set, of writes to
    the YM, of writes to the MFP, and of effects that start or stop. They
    come from the columns of the converter, so they are for the same rows
    as the packed sizes. Each of the columns 0 to 13 is one write to a
    register. A stop is one write to the control register. A start, and any
    control column with a reset of the timer, is three writes (SPEC 1.9). A
    select or a count for a running timer is one write each."""
    out = []
    for f in range(nf):
        set_columns = ym = mfp = fx = 0
        for c in range(C):
            if is_set(cols, c, f):
                set_columns += 1
                if c < 14:
                    ym += 1
        for i in range(4):
            t, s, ctl, count = (EFFECT + 4*i + j for j in range(4))
            if is_set(cols, s, f):
                fx += 1
                if cols[s][f] == 0x80:
                    mfp += 1
            if is_set(cols, ctl, f):
                mfp += 3 if cols[ctl][f] & TIMER_RESET else 1
            if is_set(cols, count, f) and not (cols[ctl][f] & TIMER_RESET):
                mfp += 1
        out.append((set_columns, ym, mfp, fx))
    return out

def envelope_designs(nf, g, ym6):
    """Returns the three envelope columns in two forms, with the shape first.
    In the form of SPEC.md, 0 is reserved in the two bytes of the period,
    with a bit beside each in the shape column (1.7). In the other form,
    the shape column has a set bit for each of these bytes. The bytes of
    the period are the same in both, and only the shape column differs."""
    spec = [bytearray() for _ in range(3)]
    hosted = [bytearray() for _ in range(3)]
    kept = [None, None]
    for f in range(nf):
        r = [g(i, f) for i in range(16)]
        owned = {t for k, t, _, _, _ in effect_slots(r, ym6) if k}
        shape = (r[13] & 15) if r[13] != 0xFF else None
        a = b = (0x80 | shape) if shape is not None and 13 not in owned else 0
        period = [0, 0]
        for j, (v, bit) in enumerate(((r[11], 0x40), (r[12], 0x20))):
            if v != kept[j]:
                period[j] = v
                b |= bit
                if v == 0:
                    a |= bit
                kept[j] = v
        spec[0].append(a); hosted[0].append(b)
        for j in range(2):
            spec[j + 1].append(period[j]); hosted[j + 1].append(period[j])
    return spec, hosted

def padded(cols, nf, k):
    """Rounds R rows up to a multiple of k (DTX R5.6) by repeating the last
    frame."""
    if nf % k == 0:
        return cols, nf
    more = k - nf % k
    return [col + col[-1:] * more for col in cols], nf + more

def dtx2(cols, rn, k, work):
    """Writes the columns as a DTX2 file with dtx-write and unit k. Returns
    its size, and the size of the data set of each column, with the padding
    to the next multiple of 4 (DTX SPEC.md 2.3)."""
    src, dst = os.path.join(work, "t.csv"), os.path.join(work, "t.dtx")
    with open(src, "w") as out:
        out.write(f"# {rn} rows, {len(cols)} columns, width 1, RR {rn}\n")
        for row in zip(*cols):
            out.write(",".join(map(str, row)))
            out.write("\n")
    r = subprocess.run([DTX_WRITE, src, dst, "-v2", "-w1", f"-k{k}",
                        f"-m{RING}"] + ([COPIES] if COPIES else []),
                       capture_output=True)
    if r.returncode or not os.path.exists(dst):
        raise SystemExit(f"dtx-write did not run: {r.stderr.decode()[:300]}")
    d = open(dst, "rb").read()
    c = struct.unpack(">H", d[8:10])[0]
    offsets = struct.unpack(f">{c}I", d[20:20 + 4 * c])
    spans = [(offsets[i + 1] if i + 1 < c else len(d) - 16) - offsets[i]
             for i in range(c)]
    return len(d), spans

def one(args):
    """All figures of a mode for one tune."""
    path, mode = args
    tmp, work = tempfile.mkdtemp(), tempfile.mkdtemp()
    try:
        got = load(path, tmp)
        if not got:
            return None
        nf, g, format = got
        ym6 = format == "YM6!"
        out = {"name": os.path.basename(path), "nf": nf, "format": format}
        if mode == "corpus":
            cols, out["sources"], out["kinds"] = rows(nf, g, ym6)
            out["files"] = {}
            for k in (1, 2, 4):
                pc, rn = padded(cols, nf, k)
                size, spans = dtx2(pc, rn, k, work)
                out["files"][k] = (size, rn - nf, spans)
        elif mode == "envelope":
            spec, hosted = envelope_designs(nf, g, ym6)
            out["spec"] = sum(dtx2(spec, nf, 1, work)[1])
            out["hosted"] = sum(dtx2(hosted, nf, 1, work)[1])
        elif mode == "frame":
            cols, _, _ = rows(nf, g, ym6)
            out["frames"] = frame_work(cols, nf)
        return out
    finally:
        shutil.rmtree(work, ignore_errors=True)
        shutil.rmtree(tmp, ignore_errors=True)

def each(paths, mode):
    with ProcessPoolExecutor(JOBS) as pool:
        for got in pool.map(one, [(p, mode) for p in paths]):
            if got:
                yield got

def corpus():
    """The dumps of the corpus. Only files count, because the corpus has
    directories with a name like that of a dump, in one of which 7z puts a
    dump."""
    return [os.path.join(M.CORPUS, f) for f in sorted(os.listdir(M.CORPUS))
            if f.lower().endswith(".ym")
            and os.path.isfile(os.path.join(M.CORPUS, f))]

def table(rows, frames, raw=None):
    """Prints the rows of a table with sizes: the name, the bytes, the bytes
    for a frame, and the ratio to raw if the call has it, or else to the
    first row."""
    first = rows[0][1]
    for label, size in rows:
        ratio = (f"{raw / size:.1f}x" if raw else f"{size / first:.2f}x")
        print(f"  {label:34} {size:>12,}   {size / frames:5.2f}   {ratio}")

def main():
    mode = sys.argv[1] if len(sys.argv) > 1 else "corpus"
    if mode == "corpus":
        n = frames = 0
        total = {k: 0 for k in (1, 2, 4)}
        padded_tunes = {k: 0 for k in (1, 2, 4)}
        padded_frames = {k: 0 for k in (1, 2, 4)}
        per = [0] * C
        sources = []
        # the kinds of the effects in a tune, each counted once for the tune
        kinds = {k: 0 for k in (1, 2, 3, 4)}
        named = 0
        formats = collections.Counter()
        for got in each(corpus(), "corpus"):
            n += 1; frames += got["nf"]
            formats[got["format"][:3]] += 1
            sources.append(got["sources"])
            named += bool(got["kinds"])
            for k in got["kinds"]:
                kinds[k] += 1
            for k, (size, pad, spans) in got["files"].items():
                total[k] += size
                padded_tunes[k] += pad > 0
                padded_frames[k] += pad
                if k == 1:
                    for c in range(C):
                        per[c] += spans[c]
        raw = C * frames
        print(f"{n} tunes, {formats['YM3']} YM3!/YM3b, {formats['YM5']} YM5!"
              f" and {formats['YM6']} YM6!, {frames:,} frames,"
              f" ring {RING}, {C} columns of one byte")
        print(f"  raw rows                           {raw:>12,}"
              f"   {C:5.2f}")
        table([(f"DTX2 files at k = {k}", total[k]) for k in (1, 2, 4)],
              frames, raw)
        for k in (2, 4):
            print(f"  at k = {k}, {padded_tunes[k]} tunes padded by"
                  f" {padded_frames[k]} frames")
        packed = sum(per)
        print(f"  the data sets at k = 1: {packed:,} bytes")
        for c in range(C):
            print(f"  {c:2} {NAMES[c]:10} {per[c]:>10,}  {100.0 * per[c] / packed:5.1f}%")
        tone = [per[v] + per[v + 1] for v in (0, 2, 4)]
        print(f"  tone periods, fine and coarse: "
              + ", ".join(f"{100.0 * t / packed:.1f}%" for t in tone)
              + f", {100.0 * sum(tone) / packed:.1f}% together")
        print(f"  effects, all sixteen columns: "
              f"{100.0 * sum(per[EFFECT:]) / packed:.1f}%;"
              f" the shape {100.0 * per[13] / packed:.1f}%")
        print(f"  columns 22 to 29, each: "
              + ", ".join(f"{per[c]:,}" for c in range(22, 30)))
        print(f"  sources a tune needs: most {max(sources)},"
              f" {sum(1 for x in sources if x > 127)} tunes over 127")
        print(f"  {named} tunes name a source: " + ", ".join(
            f"{kinds[k]} {name}" for k, name in
            ((1, "a square wave"), (2, "a digidrum"),
             (3, "a sinus SID"), (4, "a sync buzzer"))))
    elif mode == "envelope":
        n = frames = spec = hosted = 0
        for got in each(corpus(), "envelope"):
            n += 1; frames += got["nf"]
            spec += got["spec"]; hosted += got["hosted"]
        print(f"{n} tunes, {frames:,} frames, ring {RING}, k = 1")
        print(f"  envelope columns, 0 reserved and the bits beside  {spec:>10,}")
        print(f"  envelope columns, set bits in the shape column   {hosted:>10,}")
        print(f"  the reserved value saves                          {hosted - spec:>10,}")
    elif mode == "frame":
        hist = collections.Counter()
        worst, worst_tune = (0, 0, 0, 0), ""
        n = frames = 0
        totals = [0, 0, 0, 0]
        for got in each(corpus(), "frame"):
            n += 1
            for row in got["frames"]:
                frames += 1
                hist[row[1] + row[2]] += 1
                for i in range(4):
                    totals[i] += row[i]
                if row[1] + row[2] > worst[1] + worst[2]:
                    worst, worst_tune = row, got["name"]
        print(f"{n} tunes, {frames:,} frames")
        print(f"  a frame sets {totals[0] / frames:5.2f} columns on average,"
              f" of {C}")
        print(f"  and makes {totals[1] / frames:5.2f} YM register writes,"
              f" {totals[2] / frames:4.2f} MFP writes,"
              f" {totals[3] / frames:5.3f} effect starts or stops")
        run = 0
        for writes in sorted(hist):
            run += hist[writes]
            if run >= frames * 0.99:
                print(f"  p99: {writes} register writes a frame")
                break
        print(f"  the worst frame: {worst[0]} columns, {worst[1]} YM"
              f" writes, {worst[2]} MFP writes, {worst[3]} effects"
              f"  ({worst_tune})")
        most = max(hist)
        print(f"  the most any frame writes: {most} registers,"
              f" in {hist[most]:,} frames")
    else:
        raise SystemExit(__doc__)

if __name__ == "__main__":
    main()
