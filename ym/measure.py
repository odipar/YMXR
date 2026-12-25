#!/usr/bin/env python3
"""Measures how the registers of the dumps in the corpus change from frame to
frame.

It reads every dump in YM_CORPUS, a YM3!, YM3b, YM5! or YM6! file, packed
or not. Over all frames it prints:

- for each voice, how often the coarse tone changes but not the fine tone,
  how often the level changes, and how often only the envelope bit changes
- the writes of the envelope shape, and those that write the current shape
  again
- the tunes in which the envelope period or the noise period never changes
- the frames with an envelope period of 0, and those in which a voice also
  uses the envelope
- the changes of the shape column in three forms of the bits for the bytes
  of the period
- for each voice, how often the fine tone changes to 0

doc/tools.md 18.7 has the list. ym/convert.py reads the corpus with the
functions reader, payload and regs of this file.

    ym/measure.py
"""
import os, struct, subprocess, sys, tempfile, shutil

CORPUS = os.environ.get("YM_CORPUS",
                        os.path.expanduser("~/git/jatari/data/ym_format"))

def payload(path, tmp):
    for f in os.listdir(tmp):
        os.remove(os.path.join(tmp, f))
    r = subprocess.run(["7z", "x", "-y", f"-o{tmp}", path],
                       capture_output=True)
    files = os.listdir(tmp)
    if not files:                       # not an archive: some are raw dumps
        return open(path, "rb").read()
    return open(os.path.join(tmp, files[0]), "rb").read()

def regs(d):
    """Returns (nframes, get(reg, frame)) for a YM3!, YM3b, YM5! or YM6! dump,
    or None.

    A YM3 dump has the four bytes of the format and then fourteen vectors
    of one register each. YM3b also has a long at the end, the frame to
    which it repeats (as the converter reads it, ymxs.md). R14 and R15,
    which have the counts of the effects in a YM5 dump, are 0."""
    if d[:4] in (b"YM3!", b"YM3b"):
        rest = len(d) - 4 - (4 if d[:4] == b"YM3b" else 0)
        if rest <= 0 or rest % 14:
            return None
        nf = rest // 14
        block = d[4:4 + 14 * nf]
        return nf, lambda r, f: block[r * nf + f] if r < 14 else 0
    if d[:4] not in (b"YM5!", b"YM6!") or d[4:12] != b"LeOnArD!":
        return None
    nf   = struct.unpack(">I", d[12:16])[0]
    attr = struct.unpack(">I", d[16:20])[0]
    ndd  = struct.unpack(">H", d[20:22])[0]
    at = 34 + struct.unpack(">H", d[32:34])[0]
    for _ in range(ndd):                      # digidrum samples
        at += 4 + struct.unpack(">I", d[at:at + 4])[0]
    for _ in range(3):                        # name, author, comment
        at = d.index(b"\0", at) + 1
    block = d[at:at + 16 * nf]
    if len(block) < 16 * nf:
        return None
    inter = bool(attr & 1)
    if inter:
        return nf, lambda r, f: block[r * nf + f]
    return nf, lambda r, f: block[f * 16 + r]

# YM5 and YM6 have the flags of the effects in the unused bits of these
# registers.
MASK = {1: 0x0F, 3: 0x0F, 5: 0x0F, 6: 0x1F,
        8: 0x1F, 9: 0x1F, 10: 0x1F, 13: 0xFF}
def m(r, v):
    return v & MASK.get(r, 0xFF)

def main():
    tmp = tempfile.mkdtemp()
    files = sorted(f for f in os.listdir(CORPUS) if f.lower().endswith(".ym")
                   and os.path.isfile(os.path.join(CORPUS, f)))
    read = unread = 0
    frames = 0
    coarse_alone = [0, 0, 0]        # per voice: coarse moved, fine did not
    follow_alone = [0, 0, 0]        # bit 4 moved, level did not
    level_moved  = [0, 0, 0]
    env_writes = env_restates = 0   # R13 != $FF ; and same shape as the last write
    tunes_env_fixed = tunes_noise_fixed = 0
    p0_frames = p0_live = 0         # envelope period 0; and with a voice following
    p0_tunes = set()
    churn_plain = churn_beside = churn_host = 0  # shape-column value changes:
        # the column alone; with the bits beside the period bytes (SPEC
        # 1.7); and with a set bit for each period byte in it instead
    fine_zero = [0, 0, 0]           # tone fine byte moved to 0: the coarse column's bit 6

    for name in files:
        d = payload(os.path.join(CORPUS, name), tmp)
        got = regs(d) if d else None
        if not got:
            unread += 1
            continue
        read += 1
        nf, g = got
        frames += nf - 1
        env_period_moved = noise_moved = False
        last_shape = None
        shape = 0
        prev_plain = prev_beside = prev_host = None
        for f in range(nf):
            if f:
                for v, (lo, hi) in enumerate(((0, 1), (2, 3), (4, 5))):
                    fine_d   = m(lo, g(lo, f)) != m(lo, g(lo, f - 1))
                    coarse_d = m(hi, g(hi, f)) != m(hi, g(hi, f - 1))
                    if coarse_d and not fine_d:
                        coarse_alone[v] += 1
                for v, r in enumerate((8, 9, 10)):
                    now, was = m(r, g(r, f)), m(r, g(r, f - 1))
                    if (now & 0x0F) != (was & 0x0F):
                        level_moved[v] += 1
                    elif (now & 0x10) != (was & 0x10):
                        follow_alone[v] += 1
                if g(11, f) != g(11, f - 1) or g(12, f) != g(12, f - 1):
                    env_period_moved = True
                if m(6, g(6, f)) != m(6, g(6, f - 1)):
                    noise_moved = True
            period = (g(12, f) << 8) | g(11, f)
            if period == 0:
                p0_frames += 1
                if any(m(r, g(r, f)) & 0x10 for r in (8, 9, 10)):
                    p0_live += 1
                    p0_tunes.add(name)
            if f:
                fine_moved = g(11, f) != g(11, f - 1)
                coarse_moved = g(12, f) != g(12, f - 1)
                if g(13, f) != 0xFF:
                    shape = g(13, f) & 0x0F
                plain = (0x80 if g(13, f) != 0xFF else 0) | shape
                beside = plain | (0x40 if fine_moved and g(11, f) == 0 else 0) \
                             | (0x20 if coarse_moved and g(12, f) == 0 else 0)
                host = plain | (0x40 if fine_moved else 0) | (0x20 if coarse_moved else 0)
                if prev_plain is not None and plain != prev_plain:
                    churn_plain += 1
                if prev_beside is not None and beside != prev_beside:
                    churn_beside += 1
                if prev_host is not None and host != prev_host:
                    churn_host += 1
                prev_plain, prev_beside, prev_host = plain, beside, host
                for v, lo in enumerate((0, 2, 4)):
                    if g(lo, f) == 0 and g(lo, f - 1) != 0:
                        fine_zero[v] += 1
            written = g(13, f)
            if written != 0xFF:
                shape = written & 0x0F
                env_writes += 1
                if written == last_shape:
                    env_restates += 1
                last_shape = written
        tunes_env_fixed   += not env_period_moved
        tunes_noise_fixed += not noise_moved

    shutil.rmtree(tmp, ignore_errors=True)
    pc = lambda n: f"{100.0 * n / frames:.2f}%"
    print(f"read {read} of {read + unread} files, {frames:,} frame steps")
    print(f"tone coarse moved alone   A {pc(coarse_alone[0])}  B {pc(coarse_alone[1])}  C {pc(coarse_alone[2])}")
    print(f"volume level moved        A {pc(level_moved[0])}  B {pc(level_moved[1])}  C {pc(level_moved[2])}")
    print(f"follow bit moved alone    A {pc(follow_alone[0])}  B {pc(follow_alone[1])}  C {pc(follow_alone[2])}")
    print(f"envelope shape writes     {env_writes:,}; of those repeating the shape already set {env_restates:,}"
          f" ({100.0 * env_restates / max(1, env_writes):.1f}%)")
    print(f"tunes with one envelope period throughout  {tunes_env_fixed} of {read}")
    print(f"tunes with one noise period throughout     {tunes_noise_fixed} of {read}")
    print(f"envelope period 0 frames  {p0_frames:,}; with a voice following"
          f" {p0_live} ({len(p0_tunes)} tunes)")
    print(f"shape column value changes  the column {churn_plain:,}; with the bits beside"
          f" the period bytes {churn_beside:,}; hosting their set bits {churn_host:,}")
    print(f"tone fine byte moved to 0  A {fine_zero[0]:,}  B {fine_zero[1]:,}"
          f"  C {fine_zero[2]:,} frames")


if __name__ == "__main__":
    main()
