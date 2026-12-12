"""The buffered core's model of the ticks, following (buffer.S, ymxr_mfol),
and the accesses of the frame code to each effect's select, as the rig's
-ticked check records them: a prototype of the tools' model."""

from plain import PRESCALER, EFFECT, MARKER

RECUTS = 2
XN_START = -1
XN_LIST = 0x40
XN_MOST = 7
XC_SELECT = 0xFF


class Rec:
    def __init__(self):
        self.sel = 0            # FX_SELECT
        self.count = 0          # FX_COUNT
        self.target = 0
        self.mark = 0           # FX_MARK: 0, 1, 3, RECUTS, or a start's
        self.xn = 0             # control byte (non-map, negative)
        self.first = 0          # the source FX_FIRST is of, 0 the park
        self.frm = 0            # FX_FROM
        self.xd = 0             # with XN_START, the start's source
        self.fstart = 0
        self.fhalt = 0
        self.fstop = -1
        self.xr = 0xFF
        self.ent = []           # each (d, cut or XC_SELECT)
        self.cut = 0
        self.crun = 0
        self.map = 0
        self.run = 0
        self.shape = 0
        self.blook = False
        self.T = 0
        self.key = None
        self.pending = 0        # FX_PENDING: a deferred start armed
        self.asel = 0           # FX_ASEL, the running timer's select
        self.armed = None       # the armed start
        self.aok = False        # FX_AOK, the anchor of rule 4
        self.as_ = 0            # FX_AS, the frame of the anchor
        self.ao = 0             # FX_AO, tick 0 past its play call
        self.ar = 0             # FX_AR, the row tick 1 reads
        self.acount = 0         # FX_AC, the running count at the arming


class Follow:
    def __init__(self, tune, L, mapped, defers, kmap=0xF, kcut=0xF, kdefer=0xF, plain=None):
        self.tune, self.L, self.mapped, self.defers = tune, L, mapped, defers
        self.plain = plain
        self.rec = [Rec() for _ in range(4)]
        self.next = 65535
        self.left_hi = 0        # the starts that add 2 (non-map)
        self.early = self.early_of(tune)
        self.claims = 0
        if tune.claim_list is not None:
            init, entries = tune.claim_list
            explicit = 0
            for _, i, _ in entries:
                explicit |= 1 << i
            self.claims = init | (tune.effects & 0x0F & ~explicit)
        else:
            self.claims = tune.effects & 0x0F
        self.first = None       # the frame's first access to each select
        self.n = 0
        self.dirty = True
        self.xnew = 0
        self.xon = 0
        self.some = [False] * 4
        self.d3 = 0
        # each effect's paths of the lookup: those of a mapping where a row
        # sets its mapping column, and of a cut where a row sets its cut
        # column (init.S; doc/LINKER.md)
        self.mapE = [bool(mapped and tune.effects & 0x20 and kmap & 1 << e) for e in range(4)]
        self.cutE = [bool(mapped and tune.cut_at is not None and tune.effects & 0x40
                          and kcut & 1 << e) for e in range(4)]
        self.deferE = [bool(defers and tune.effects & 0x10 and kdefer & 1 << e)
                       for e in range(4)]

    # ------------------------------------------------------------ init
    @staticmethod
    def early_of(tune):
        """WS_EARLY: a source that plays once has a marker before its last
        row in the column its handler writes last (ymxr_minit)."""
        for s in range(1, len(tune.sources)):
            if tune.sources[s] is None or tune.counted[s]:
                continue
            at, R, RR, columns = tune.sources[s]
            if RR != R:
                continue
            last = columns[-1]
            if any(last[r] & 0x80 for r in range(R - 1)):
                return True
        return False

    # ------------------------------------------------------------ access
    def access(self, e, kind):
        """The frame code reads (kind 'r') or writes ('w') effect e's
        select; the first access of the frame is kept."""
        if self.first[e] is None:
            self.first[e] = 'w' if kind == 'w' else self.rec[e].sel

    def read(self, e):
        self.access(e, 'r')
        return self.rec[e].sel

    def write(self, e, value):
        self.access(e, 'w')
        self.rec[e].sel = value

    # ------------------------------------------------------------ helpers
    def rows(self, s):
        return self.tune.sources[s][1]

    def cut_rows(self, c, R):
        return (0, R - 1) if c == 0 else self.tune.cuts[c - 1]

    def T_of(self, r):
        p = PRESCALER[r.sel & 7]
        return p * (r.count or 256)

    def q_of(self, D):
        """D over L rounded down, D in cycles."""
        return D * 65536 // self.L

    def stop_rows(self, r):
        """R as ymxr_mone reads it: the rows from the first tick to the one
        that stops the timer."""
        s = r.first
        _, R, _, columns = self.tune.sources[s]
        if self.mapped and r.shape >= 4 and r.shape != 0xFF and r.crun:
            F, L = self.tune.cuts[r.crun - 1]
            r.fstop = -1
            return L - F + 1
        if self.early:
            stop = self.mrows(r, R - 1)
            r.fstop = stop
            r.frm = s
            return stop + 1
        return R

    def mrows(self, r, last):
        s = r.first
        if r.shape > 3 or r.shape < 0:
            return last
        _, R, _, columns = self.tune.sources[s]
        col = columns[MARKER[r.target]] if r.shape > 0 and len(columns) > 1 else columns[0]
        for row in range(last):
            if col[row] & 0x80:
                return row
        return last

    # ------------------------------------------------------------ mone
    def mone(self, r, n):
        """Follow the start of the record r from frame n (ymxr_mone): the
        halt n + q, or the following ended, the timer stopped or the halt
        in frame n. Returns q, or None where the following ended."""
        if (r.sel, r.count) != r.key:
            if r.sel & 7 == 0:
                r.mark = 0
                return None
            r.key = (r.sel, r.count)
            r.T = self.T_of(r)
        R = self.stop_rows(r)
        r.frm = r.first
        D = R * r.T
        if D >= 1 << 32:
            return 0x7FFF0000
        q = self.q_of(D)
        if q == 0:
            r.sel = 0           # a write of the model, not the frame code's
            r.mark = 0
            return None
        return q

    # ------------------------------------------------------------ pass
    def model_pass(self, n, switched=False):
        """The pass at the head of frame n's advance (ymxr_mfol)."""
        hi = self.left_hi
        self.left_hi = 0
        due = n >= self.next or switched
        if not due and not hi:
            return
        if not self.mapped and not due and hi == 2:
            # one start, no event (ymxr_mlater)
            for e in range(4):
                r = self.rec[e]
                if r.mark < 0:
                    q = self.mone(r, n)
                    if q is not None:
                        r.fhalt = n + q
                        r.mark = 1
                        if n + q < self.next:
                            self.next = n + q
                    break
            return
        least = None
        for e in range(4):
            r = self.rec[e]
            if r.mark == 0:
                continue
            if self.mapped and r.mark == RECUTS:
                continue
            if not self.mapped and r.mark < 0:
                q = self.mone(r, n)
                if q is not None:
                    r.fhalt = n + q
                    r.mark = 1
                    d = q
                    if least is None or d < least:
                        least = d
                continue
            if r.first != r.frm:
                r.mark = 0
                continue
            d = r.fhalt - n
            if d <= 0:
                r.sel = 0
                r.mark = 0
                continue
            if least is None or d < least:
                least = d
        if least is None or least > 65535:
            least = 65535
        self.next = n + least

    # ------------------------------------------------------------ resolves
    def bres(self, e, n):
        """The resolve of the record of effect e at frame n (ymxr_bres)."""
        r = self.rec[e]
        if r.xn == XN_START:
            if r.first != r.xd:
                r.mark = 0
                return
            s1 = r.fstart + 1   # s + 1
            if s1 > n:
                return          # a read in frame s
            r.fstart = s1
            r.mark = 0
            q = self.mone(r, s1)
            if q is None:
                return
            r.fhalt = s1 + q
            r.mark = 1
            self.event(r, n)
            return
        if r.first != r.frm:
            r.mark = 0
            return
        if r.xn >= XN_LIST:
            if (r.sel, r.count) != r.key:
                r.key = (r.sel, r.count)
                r.T = self.T_of(r)
        T = r.T
        entries = list(r.ent)
        if r.xr != 0xFF:
            r.crun = r.xr
            if r.xn >= XN_LIST:
                if r.xr == 0:
                    J = self.rows(r.first)
                    P = 0
                else:
                    F, Lc = self.tune.cuts[r.xr - 1]
                    P, J = F, Lc - F + 1
            else:
                P = self.tune.cuts[r.xr - 1][0] if r.xr else 0
                J = None
        else:
            P = ~r.fstop
            J = None
        for d, c in entries:
            Y = d * self.L      # 1/65,536 of a cycle
            if Y <= 0:
                k = 0
            else:
                k = -(-Y // (T * 65536)) - 1
            if J is not None and k >= J:
                # past the halt
                if c == XC_SELECT:
                    J = 0
                    rest = entries[entries.index((d, c)) + 1:]
                    for d2, c2 in rest:
                        if c2 != XC_SELECT:
                            r.crun = c2
                    break
                continue
            if c == XC_SELECT:
                continue
            r.crun = c
            R = self.rows(r.first)
            F2, L2 = self.cut_rows(c, R)
            p = P + k
            if not F2 <= p <= L2:
                p = F2
            J = L2 - p + k + 1
            P = p - k
        r.ent = []
        r.xn = 0
        if J == 0:
            r.mark = 0
            r.fstop = -1
            return
        if J is None:
            # a following's list with no live entry: J past every k
            J = None
        r.fstop = -J if J is not None else r.fstop
        D = (J or 0) * T
        q = self.q_of(D) if D < 1 << 32 else 0x7FFF0000
        r.fhalt = r.fstart + q
        r.mark = 3
        if r.fhalt <= n:
            r.sel = 0
            r.mark = 0
            return
        self.event(r, n)

    def event(self, r, n):
        if r.fhalt <= n:
            r.sel = 0
            r.mark = 0
            return
        if r.fhalt < self.next:
            self.next = r.fhalt

    # ------------------------------------------------------------ lists
    def day(self, r, n):
        """The frame less s (XDAY), FX_FSTART s + 1."""
        return n - r.fstart + 1

    def bxsel(self, e, K, n):
        """A recut's read of the select where the record lists recuts
        (ymxr_bxsel): the select, or -1 or 7 where the recut joins the
        list."""
        r = self.rec[e]
        reset = K & 0xC0 == 0xC0
        if r.first == r.frm and r.xn != XN_START:
            if reset:
                return self.bxres(e, K, n)
            # .open
            if (r.xn & (XN_LIST - 1)) >= XN_MOST or not self.bxjoin(r):
                return self.bxres(e, K, n)
            d = self.day(r, n)
            if d > 65535 or d - r.ent[-1][0] > 15:
                return self.bxres(e, K, n)
            r.ent.append((d, r.cut))
            r.xn += 1
            return self.jclass(r)
        if r.first == r.frm and r.xn == XN_START:
            if reset:
                return self.bxres(e, K, n)
            if r.xd != r.first:
                return self.bxres(e, K, n)
        else:
            if r.xn != XN_START or r.xd != r.first or reset:
                return self.bxres(e, K, n)
            r.frm = r.first
            r.fstop = -1
        # .head: the select as the start wrote it
        v = self.read(e)
        if v & 7 == 0 or not self.bxroom(r):
            return self.bxres(e, K, n)
        s1 = r.fstart + 1
        d = n - s1 + 1
        if d > 65535:
            return self.bxres(e, K, n)
        r.fstart = s1
        r.xr = r.crun
        r.ent = [(d, r.cut)]
        r.xn = XN_LIST + 1
        return self.jclass(r)

    def bxres(self, e, K, n):
        self.bres(e, n)
        v = self.read(e)
        if K & 0xC0 == 0xC0:
            self.d3 = v
        return v

    def bxroom(self, r):
        if r.cut == 0 and r.crun == 0:
            return False
        if r.shape < 4 or r.shape == 0xFF:
            return False
        if r.run:
            return True
        if not r.blook:
            return True
        return r.shape not in (4, 7)

    def bxjoin(self, r):
        return self.bxroom(r)

    def jclass(self, r):
        if r.run == 0 and r.shape in (4, 7):
            return -1
        return 7

    def bxrun(self, e, sel, n):
        """A select the row writes where the record lists recuts
        (ymxr_bxrun)."""
        r = self.rec[e]
        if r.first != r.frm or sel == 0 or (r.xn & (XN_LIST - 1)) >= XN_MOST:
            return self.bres(e, n)
        d = self.day(r, n)
        if d > 65535 or d - r.ent[-1][0] > 15:
            return self.bres(e, n)
        r.ent.append((d, XC_SELECT))
        r.xn += 1

    def bstop(self, e, n):
        r = self.rec[e]
        if r.xn == XN_START:
            r.mark = 0
        else:
            self.bres(e, n)

    def bfol(self, e, n):
        """A recut of a source following follows, listed (ymxr_bfol)."""
        r = self.rec[e]
        if r.mark not in (1, 3, 4) or r.first != r.frm:
            return
        d = self.day(r, n)
        if d > 65535:
            r.mark = 0
            r.fstop = -1
            return
        if r.mark == 1:
            r.xr = r.crun if r.shape >= 4 and r.shape != 0xFF else 0
        elif r.mark == 3:
            if r.crun:
                end = self.tune.cuts[r.crun - 1][1]
            else:
                end = self.rows(r.first) - 1
            p0 = end + r.fstop + 1
            r.fstop = ~p0
            r.xr = 0xFF
        r.mark = RECUTS
        r.ent = [(d, r.cut)]
        r.xn = 1

    def brecut(self, e, n):
        """A recut of a running timer (ymxr_brecut): the running cut, the
        handler's class, and a following listed."""
        r = self.rec[e]
        if r.mark == RECUTS and r.xn != XN_START:
            return              # the list has the recut
        if r.first == 0 or (r.cut == 0 and r.crun == 0):
            return
        if r.shape == 1:
            r.crun = r.cut
            return
        if r.shape == 0xFF:
            F, Lc = self.tune.cuts[r.cut - 1] if r.cut else (0, 1)
            if r.cut == 0 or (F == 0 and Lc == 1):
                r.crun = r.cut
                return
        if r.mark != 0:
            self.bfol(e, n)
        if r.shape in (0, 0xFF):
            r.shape = 7
        elif r.shape in (2, 3):
            r.shape += 6
        r.crun = r.cut

    # ------------------------------------------------------------ starts
    def plays_once(self, s):
        src = self.tune.sources[s]
        return src is not None and src[2] == src[1]

    def shape_of(self, r, s):
        tune = self.tune
        _, R, RR, columns = tune.sources[s]
        if columns is None:
            return 0            # copy from frame
        cols = len(columns)
        counted = tune.counted[s]
        if r.target >= 25 and tune.syncs:
            return 10
        if cols == 1 and not counted and RR == 0 and R <= 2:
            return 0xFF if R == 2 else 1
        if r.crun:
            return (4 if counted else 7) + cols - 1
        if counted:
            return 4 + cols - 1
        if self.mapped and tune.cut_at is not None and not self.early and cols == 1 \
                and RR == R and not r.run:
            return 7
        if cols > 1:
            return cols
        return 0

    def start(self, e, s, K, n):
        r = self.rec[e]
        r.first = s
        r.shape = self.shape_of(r, s)
        r.blook = False
        if self.plays_once(s):
            if K >= 0xE0:
                if self.mapped:
                    r.mark = RECUTS
                    r.xn = XN_START
                    r.fstart = n
                    r.xd = s
                else:
                    r.mark = K - 256
                    self.left_hi = 2
            else:
                r.mark = 0

    # ------------------------------------------------------------ the frame
    def effect(self, e, row, n):
        tune, r = self.tune, self.rec[e]
        c = EFFECT + 4 * e
        Tc, S, K, N = row[c], row[c + 1], row[c + 2], row[c + 3]
        X = row[tune.cut_at + e] if tune.cut_at is not None else 0
        M = row[tune.mapping_at + e] if tune.mapping_at is not None else 0
        if not (Tc | S | K | M | X) & 0x80:
            if N:
                self.ecount(e, n)
                if self.defers and r.count != N:
                    r.aok = False       # ANEW
                r.count = N
            return
        self.some[e] = True
        self.d3 = 0
        defer = self.deferE[e]
        if K & 0xC0 == 0xC0:
            if self.mapE[e] or self.cutE[e]:
                if r.mark != RECUTS:
                    self.d3 = self.read(e)
                if not (defer and K & 0x08):
                    r.aok = False
            elif not (defer and K & 0x08):
                r.aok = False
        if Tc & 0x80:
            r.target = Tc & 0x7F
        if S & 0x80:
            s = S & 0x7F
            if defer and self.cutE[e] and s and X & 0x80:
                r.cut = X & 0x7F        # _xcheck
            if s == 0:
                if defer and r.pending:
                    self.pend(e, True)
                if self.mapped and r.mark == RECUTS:
                    self.bstop(e, n)
                self.write(e, 0)
                self.ecount(e, n)
            else:
                if defer:
                    if r.pending:
                        self.pend(e, not (K & 0x88 == 0x88))
                    if K & 0x88 == 0x88:
                        if M & 0x80 and self.mapE[e]:
                            r.map = M & 0x7F
                        if self.arm(e, s, K, N, n):
                            return
                        K &= ~0x08
                if self.defers:
                    self.banchor(e, K, n)
                elif self.mapped and not K & 0x80 and r.mark == RECUTS:
                    self.bres(e, n)
                if X & 0x80 and self.cutE[e]:
                    r.cut = X & 0x7F
                if self.cutE[e]:
                    r.crun = r.cut
                if M & 0x80 and self.mapE[e]:
                    r.map = M & 0x7F
                if self.mapE[e]:
                    r.run = r.map
                self.start(e, s, K, n)
        else:
            if self.cutE[e] and X & 0x80:
                self.recut(e, X, K, n)
            if self.mapE[e] and M & 0x80:
                r.map = M & 0x7F
                if r.mark == RECUTS:
                    self.bres(e, n)
                    if K & 0xC0 == 0xC0:
                        self.d3 = r.sel
                self.read(e)
            if defer and r.pending:
                self.pend(e, False)
            self.ecount(e, n)
        if K & 0x80:
            if K & 0x40:
                cnt = N if N or K & 0x10 else r.count
                r.count = cnt
            else:
                if self.defers:
                    r.aok = False       # a select written alone
                if N or K & 0x10:
                    r.count = N
            self.sel(e, K & 7, K, n)
        elif N:
            if self.defers and r.count != N:
                r.aok = False           # ANEW
            r.count = N

    def banchor(self, e, K, n):
        """The anchor of a start at the frame (buffer.S, ymxr_banchor)."""
        r = self.rec[e]
        if K >= 0xE0:
            r.aok = True
            return
        r.aok = False
        if self.mapped and not K & 0x80 and r.mark == RECUTS:
            self.bres(e, n)

    def pend(self, e, drop):
        """A row that acts on an effect with a start pending (deferred.S,
        ymxr_pend): dropped where drop is set."""
        r = self.rec[e]
        if drop:
            r.pending = 0
            r.armed = None

    def arm(self, e, s, K, N, n):
        """A deferred start (deferred.S, ymxr_arm): True where it is armed,
        False where the timer is stopped and the start is at the frame."""
        r = self.rec[e]
        if not r.pending:
            if r.first == 0:
                return False
            if self.mapped and r.mark == RECUTS:
                self.bres(e, n)
            v = self.read(e)
            if v & 7 == 0:
                return False
            r.asel = v & 7
            r.acount = r.count
        cnt = N if N or K & 0x10 else r.count
        r.count = cnt
        self.write(e, K & 7)
        cut = r.cut
        r.armed = dict(source=s, K=K, cut=cut, map=r.map, target=r.target)
        if not r.pending:
            r.pending = 0x80
            r.as_ = n
            self.left_hi += 4
            r.mark = 0          # the switch replaces the halt
        return True

    def ecount(self, e, n):
        r = self.rec[e]
        if self.mapped and r.mark == RECUTS and r.xn == XN_START:
            self.bres(e, n)

    def recut(self, e, X, K, n):
        r = self.rec[e]
        r.cut = X & 0x7F
        if r.mark == RECUTS:
            v = self.bxsel(e, K, n)
            if v < 0:
                return          # joined, under cnt
        else:
            v = self.read(e)
        if K & 0xC0 == 0xC0:
            v = self.d3
        if v & 7 == 0:
            return
        self.brecut(e, n)

    def sel(self, e, value, K, n):
        r = self.rec[e]
        if self.tune.syncs and r.shape == 10:
            if self.mapped and r.mark == RECUTS:
                self.bres(e, n)
            if not K & 0x40 and self.claims & 1 << e and self.read(e):
                pass
            else:
                self.write(e, value)
                return
        if self.mapped and r.mark == RECUTS and r.xn != XN_START:
            self.bxrun(e, value, n)
        self.write(e, value)

    def syncs(self, row, n):
        """A sync's busy voices (sync.S, SBUSY), where the row syncs a
        voice: each effect's select."""
        if not self.tune.syncs:
            return
        if not any(row[v] & 0x20 for v in (1, 3, 5)):
            return
        for e in range(4):
            if self.tune.effects & 1 << e:
                if self.mapped and self.rec[e].mark == RECUTS:
                    self.bres(e, n)
                self.read(e)

    def cread(self, n):
        """Copy from frame's read of the records (play.S, ymxr_cread),
        where a row set a column of an effect."""
        if self.tune.copy is None or not self.dirty:
            return
        self.dirty = False
        for e in (3, 2, 1, 0):
            if self.tune.effects & 1 << e:
                if self.mapped and self.rec[e].mark == RECUTS:
                    self.bres(e, n)
                self.read(e)
        self.xnew = 0x8F

    def bcxon(self, n):
        """The test of one effect a frame for its handler of copy from
        frame (buffer.S, ymxr_bcxon)."""
        if self.tune.copy is None or not self.xnew:
            return
        if self.xnew & 0x80:
            self.xnew &= 0x7F
            return
        e = max(i for i in range(4) if self.xnew & 1 << i)
        self.xnew &= ~(1 << e)
        if self.xon & 1 << e or not self.tune.effects & 1 << e:
            return
        if self.mapped and self.rec[e].mark == RECUTS:
            self.bres(e, n)
        self.read(e)

    def claim_rows(self, rowno, n):
        if self.tune.claim_list is None:
            return
        for at, i, restore in self.tune.claim_list[1]:
            if at != rowno:
                continue
            if restore:
                self.claims &= ~(1 << i)
            else:
                self.claims |= 1 << i
                if self.mapped and self.rec[i].mark == RECUTS:
                    self.bstop(i, n)
                self.write(i, 0)

    def switch(self, e, n, now, place):
        """The switch of the start armed on effect e, which a tick made in
        frame n - 1, now cycles past its play call, the armed source's
        first tick at row place: the record the armed start's, and its
        source followed where it plays once (buffer.S, ymxr_mperf)."""
        r = self.rec[e]
        a = r.armed
        if r.pending != 0xFF or a is None:
            return
        r.first = a['source']
        r.crun = a['cut'] if self.cutE[e] else 0
        if self.mapE[e]:
            r.run = a['map']
        r.shape = self.shape_of(r, r.first)
        r.pending = 0
        r.armed = None
        r.mark = 0
        self.dirty = True
        if r.sel & 7 == 0:
            r.aok = False
            return
        P = PRESCALER[r.sel & 7]
        cnt = r.count or 256
        pd = (n - 1 - r.as_) * self.L / 65536.0 + now
        if a['K'] & 0x40:
            ao = pd
        else:
            ao = pd + ((r.acount or 256) - cnt) * P
        r.ao, r.ar = ao, place
        r.aok = True
        T = P * cnt
        if self.mapped and T != r.T:
            r.T = T
            r.key = None
        if not self.plays_once(r.first) or r.shape in (0xFF, 1):
            return
        _, R, _, _ = self.tune.sources[r.first]
        E = R - 1
        if self.early and 0 <= r.shape <= 3:
            E = self.mrows(r, R - 1)
        if place > E:
            return
        D = (E - place + 1) * T + ao
        r.fhalt = r.as_ + 1 + int(D * 65536 // self.L)
        r.frm = r.first
        r.mark = 4 if self.mapped else 1
        if r.fhalt < self.next:
            self.next = r.fhalt

    def end_row(self, r):
        """The row whose tick ends the running source (ymxr_mend)."""
        _, R, _, columns = self.tune.sources[r.first]
        if r.crun and r.shape not in (0xFF, 1):
            return self.tune.cuts[r.crun - 1][1]
        if self.early and 0 <= r.shape <= 3:
            return self.mrows(r, R - 1)
        return R - 1

    def frame(self, n, rowno, row, switches=()):
        """Frame n: the pass, the head (returned), then the frame code of
        row rowno, the first access to each select in self.first."""
        for r in self.rec:
            if r.pending == 0x80:
                # the pass after the arming: the switch predicted
                # (ymxr_mpf), or the start left pending
                r.pending = 0xFF if r.aok else 0xFE
        switched = False
        for e, now, place in switches:
            if self.rec[e].pending == 0xFF:
                self.switch(e, n, now, place)
                switched = True
        self.model_pass(n, switched)
        head = [(r.sel, r.mark) for r in self.rec]
        self.first = [None] * 4
        self.some = [False] * 4
        if row is not None:
            for e in range(4):
                if self.tune.effects & 1 << e:
                    self.effect(e, row, n)
            if any(self.some):
                self.dirty = True
            self.cread(n)
            self.syncs(row, n)
            self.bcxon(n)
            self.claim_rows(rowno, n)
        return head
