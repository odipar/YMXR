"""events.py -split -map TUNE: per frame of the advance, the routines among
the select's readers and the model's events entered, and each record's
FX_MARK, FX_SELECT and FX_FHALT after the advance. NF frames (env)."""
import sys, os, re, tempfile, collections
C = '/private/tmp/claude-504/s/030295990810/scratchpad/rapm'
TREE = os.environ.get('TREE', C + '/tree')
os.environ['TMPDIR'] = C + '/tmp'
tempfile.tempdir = C + '/tmp'
os.environ['DTX_REPO'] = os.path.expanduser('~/git/DTX')
os.environ['DTX_WRITE'] = os.path.expanduser('~/git/DTX/bin/dtx-write')
sys.path.insert(0, TREE + '/68k/test/emu')
os.chdir(TREE + '/68k/test/emu')
import test_ymxr as t
t.DTX_WRITE = os.environ['DTX_WRITE']
def mine(names):
    sys.path.insert(0, os.path.join(t.DTX_REPO, "68k", "test", "emu"))
    import test_dtx
    t.with_movep(test_dtx)
    plain, buffered = t.buffered_builds()
    work = tempfile.mkdtemp(prefix="events")
    for path in names:
        _, one, other = t.buffered_pair(path, work, plain, buffered, 1)
        syms = other.symbols
        pat = re.compile(r'ymxr_(tick\d_(xunset|rmk|remap|rck|defer|kept)|cread|clentry|bcxon|mmarker|mrows|bfol|bres|bxsel|bxrun|brecut|bxrecut|mone|mscan|mperf|mpf|mlater)$')
        watch = {v: k[5:] for k, v in syms.items() if isinstance(v, int) and pat.match(k)}
        mu = getattr(other, "mu", None)
        from unicorn import UC_HOOK_CODE
        seen = []
        def hit(m, addr, size, data):
            k = watch.get(addr - t.CODE)
            if k: seen.append(k)
        mu.hook_add(UC_HOOK_CODE, hit)
        def rd(addr, n):
            return int.from_bytes(bytes(mu.mem_read(addr, n)), 'big')
        ws = t.BUFFERED_WS
        for f in range(int(os.environ.get('NF', '40'))):
            seen.clear()
            other.call("advance", a0=ws)
            ev = [k for k in seen]
            one.call("play", a0=t.PLAIN_WS if hasattr(t, 'PLAIN_WS') else ws)
            other.call("play", a0=ws)
            recs = []
            for i in range(4):
                b = ws + syms['WS_FX'] + i * syms['FX_SIZE']
                recs.append("%02X/%02X/%d" % (rd(b + syms['FX_MARK'], 1), rd(b + syms['FX_SELECT'], 1),
                                              rd(b + syms['FX_FHALT'], 4)) + "/%X/%d" % (rd(b + syms['FX_FSTOP'], 4), rd(b + syms['FX_FROM'], 4) == rd(b + syms['FX_FIRST'], 4)))
            print("f%-3d %-60s %s" % (f, " ".join(dict.fromkeys(ev)), " ".join(recs)))
    return "done"
t.split_runs = mine
t.main()
