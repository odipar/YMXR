"""The timer as the model reads it at each row of pass 3b, not part of
the rig: rowread.py TREE ARGS runs the rig of TREE in this process with
ARGS, which leave out -j, and at each entry of ymxr_mnew prints the
frame n after the row, the effect, and FX_ROWF, FX_FPH, FX_FPHF and
FX_FHALT of its record as ymxr_mat wrote them at the row: bit 0 of
FX_ROWF set where the model read the timer counting there, FX_FPH and
FX_FPHF its next tick past the row's play call, and FX_FHALT the row
that tick reads; bit 0 clear where the model read it stopped, FX_FPH the
main counter and FX_FHALT the place."""
import sys, os, tempfile
tree = sys.argv[1]
W = '/Users/rapido/git/YMXR-473-work'
TMP = W + '/s3/tmp'
os.makedirs(TMP, exist_ok=True)
os.environ['TMPDIR'] = TMP
os.environ['YMXR_JVM_FLAGS'] = '-Djava.io.tmpdir=' + TMP
os.environ['DTX_REPO'] = os.path.expanduser('~/git/DTX')
os.environ['DTX_WRITE'] = os.path.expanduser('~/git/DTX/bin/dtx-write')
tempfile.tempdir = TMP
sys.argv = ['test_ymxr.py'] + sys.argv[2:]
os.chdir(tree + '/68k/test/emu')
sys.path.insert(0, tree + '/68k/test/emu')
import test_ymxr as t

init = t.TickModel.__init__
NAMES = ('FX_ROWF', 'FX_FPH', 'FX_FPHF', 'FX_FHALT', 'WS_FX', 'FX_SIZE')


def reading(self, m, symbols, tune):
    init(self, m, symbols, tune)
    at = {name: t.equate(name, symbols) for name in NAMES}

    def mnew(mu, address, size, data):
        a2 = mu.reg_read(t.UC_M68K_REG_A2)
        n = mu.reg_read(t.UC_M68K_REG_D2)
        e = (a2 - t.BUFFERED_WS - at['WS_FX']) // at['FX_SIZE']
        rowf = m.byte(a2 + at['FX_ROWF'])
        fph = m.long(a2 + at['FX_FPH'])
        fph = fph - (1 << 32) if fph & 0x80000000 else fph
        kind = 'counting, next tick %.4f past the play call, row %d' % (
            fph + m.word(a2 + at['FX_FPHF']) / 65536.0, m.long(a2 + at['FX_FHALT'])) \
            if rowf & 1 else 'stopped, main counter %d, place %d' % (
                fph, m.long(a2 + at['FX_FHALT']))
        print('the row of frame %d, effect %d, flags %02X: %s' % (n - 1, e, rowf, kind))
    m.mu.hook_add(t.UC_HOOK_CODE, mnew, begin=t.CODE + symbols['ymxr_mnew'],
                  end=t.CODE + symbols['ymxr_mnew'])


t.TickModel.__init__ = reading
t.main()
