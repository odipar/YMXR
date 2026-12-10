"""A bit-exact Python port of the buffered player's model of the timers'
ticks (odipar/YMXR#473, pass 3e; 68k/player/buffer.S, "the model", and
the advance's head in play.S), one 68000 instruction a line, each with
the line of buffer.S (or play.S) it follows.

The port runs on a CPU of eight data and eight address registers of 32
bits, the five flags, and a memory of the caller's: read and write by
address, big-endian. Registers keep the widths the 68000 writes: a word
operation leaves the high word of a data register as it was.

Fields are the player's equates, passed in as a dict (EQ). The paths init
writes into the code (ymxr_mpath, ymxr_mpatch) are the CPU's flags:
`tracking` where ymxr_mfx is a bra.w to ymxr_mtfx, `scheduled` where
ymxr_bhead is a bsr.w to ymxr_bsch, and the read of the schedule column
is the caller's (`column`).
"""

M8, M16, M32 = 0xFF, 0xFFFF, 0xFFFFFFFF
MASK = {1: M8, 2: M16, 4: M32}
MSB = {1: 0x80, 2: 0x8000, 4: 0x80000000}
MPRE = [None, 4, 10, 16, 50, 64, 100, 200]     # ymxr_mpre, buffer.S:1176


class DivideByZero(Exception):
    pass


class CPU:
    def __init__(self, mem, eq):
        self.mem = mem
        self.eq = eq
        self.d = [0] * 8
        self.a = [0] * 8
        self.X = self.N = self.Z = self.V = self.C = 0
        self.tracking = False
        self.scheduled = False
        self.column = None              # the schedule column's byte of a row
        self.notes = []
        self.fix = set()                # the fixes the report proposes, by name

    # --- memory -----------------------------------------------------
    def rb(self, at):
        return self.mem.rb(at & M32)

    def rw(self, at):
        return (self.mem.rb(at & M32) << 8) | self.mem.rb((at + 1) & M32)

    def rl(self, at):
        return (self.rw(at) << 16) | self.rw(at + 2)

    def wb(self, at, v):
        self.mem.wb(at & M32, v & M8)

    def ww(self, at, v):
        self.wb(at, v >> 8)
        self.wb(at + 1, v)

    def wl(self, at, v):
        self.ww(at, (v >> 16) & M16)
        self.ww(at + 2, v & M16)

    # --- registers of a width ---------------------------------------
    def setd(self, n, v, sz):
        m = MASK[sz]
        self.d[n] = (self.d[n] & ~m & M32) | (v & m)

    def dsz(self, n, sz):
        return self.d[n] & MASK[sz]

    # --- flags --------------------------------------------------------
    def nz(self, r, sz):
        self.N = 1 if r & MSB[sz] else 0
        self.Z = 1 if r & MASK[sz] == 0 else 0

    def logic(self, r, sz):
        r &= MASK[sz]
        self.nz(r, sz)
        self.V = self.C = 0
        return r

    def add(self, src, dst, sz, x=False, ext=0):
        m, s = MASK[sz], MSB[sz]
        src &= m
        dst &= m
        full = dst + src + ext
        r = full & m
        self.C = self.X = 1 if full > m else 0
        self.V = 1 if (~(src ^ dst) & (r ^ dst)) & s else 0
        self.N = 1 if r & s else 0
        if x:
            if r:
                self.Z = 0
        else:
            self.Z = 1 if r == 0 else 0
        return r

    def sub(self, src, dst, sz, x=False, ext=0, setx=True):
        m, s = MASK[sz], MSB[sz]
        src &= m
        dst &= m
        full = dst - src - ext
        r = full & m
        borrow = 1 if full < 0 else 0
        self.C = borrow
        if setx:
            self.X = borrow
        self.V = 1 if ((src ^ dst) & (r ^ dst)) & s else 0
        self.N = 1 if r & s else 0
        if x:
            if r:
                self.Z = 0
        else:
            self.Z = 1 if r == 0 else 0
        return r

    def cmp(self, src, dst, sz):
        self.sub(src, dst, sz, setx=False)

    def neg(self, v, sz):
        return self.sub(v, 0, sz)

    def mulu(self, src, n):
        r = (src & M16) * (self.d[n] & M16)
        self.d[n] = r
        self.nz(r, 4)
        self.V = self.C = 0

    def divu(self, src, n):
        """divu.w src,Dn: on an overflow V is set and Dn is left as it
        was (MC68000 UM, DIVU)."""
        src &= M16
        if src == 0:
            raise DivideByZero("divu by 0")
        q, rem = divmod(self.d[n], src)
        self.C = 0
        if q > M16:
            self.V = 1
            self.N = 1
            return
        self.d[n] = (rem << 16) | q
        self.V = 0
        self.N = 1 if q & 0x8000 else 0
        self.Z = 1 if q == 0 else 0

    def swap(self, n):
        v = self.d[n]
        self.d[n] = ((v << 16) | (v >> 16)) & M32
        self.logic(self.d[n], 4)

    def lsr(self, cnt, n, sz):
        v = self.d[n] & MASK[sz]
        out = (v >> (cnt - 1)) & 1
        r = v >> cnt
        self.setd(n, r, sz)
        self.nz(r, sz)
        self.V = 0
        self.C = self.X = out

    def lsl(self, cnt, n, sz):
        v = self.d[n] & MASK[sz]
        out = (v >> (8 * sz - cnt)) & 1
        r = (v << cnt) & MASK[sz]
        self.setd(n, r, sz)
        self.nz(r, sz)
        self.V = 0
        self.C = self.X = out

    def moveq(self, v, n):
        v &= M8
        r = v | (0xFFFFFF00 if v & 0x80 else 0)
        self.d[n] = r
        self.logic(r, 4)

    def mov(self, v, n, sz):
        """move.<sz> v,Dn: the low sz bytes, flags of the value."""
        self.setd(n, v, sz)
        self.logic(v, sz)

    def tst(self, v, sz):
        self.logic(v, sz)

    @staticmethod
    def sxw(v):
        v &= M16
        return v - 0x10000 if v & 0x8000 else v

    # the flags of the conditions
    def hi(self):
        return not self.C and not self.Z

    def ls(self):
        return bool(self.C or self.Z)


class Port(CPU):
    """The model's routines. a0 is the workspace on entry of each, as the
    player has it; a6 the workspace in ymxr_minit."""

    def E(self, name):
        return self.eq[name]

    def note(self, what):
        """A routine past the range its comment defines: kept, and the
        68000's result computed on."""
        self.notes.append(what)

    def pre(self, index):
        """ymxr_mpre-2(pc) at the byte index 2s: the prescaler of select
        s, 1 to 7; at select 0 the word before the table, pre0."""
        sel = index // 2
        if 1 <= sel <= 7:
            return MPRE[sel]
        self.note("the prescaler of select %d" % sel)
        return getattr(self, "pre0", 0)

    def fx(self, a, name):
        return a + self.eq[name]

    # ------------------------------------------------------------ play.S
    def bhead(self):
        """play.S:28 ymxr_bhead, the head's count: addq.l #1,WS_LEFT(a0);
        bpl.s ymxr_bmodel. In a subtune with a schedule a bsr.w ymxr_bsch.
        True where the model's pass runs."""
        if self.scheduled:
            self.bsch()
            return not self.N
        a0 = self.a[0]
        at = a0 + self.E("WS_LEFT")
        self.wl(at, self.add(1, self.rl(at), 4))         # play.S:28 addq.l #1,WS_LEFT(a0)
        if not self.N:                                    # play.S:29 bpl.s ymxr_bmodel
            self.model()
            return True
        return False

    # ------------------------------------------------------- ymxr_model
    def model(self):
        """buffer.S:1061 ymxr_model."""
        d, a = self.d, self.a
        a0 = a[0]
        self.mov(self.rl(a0 + self.E("WS_LEFT")), 0, 4)  # 1061 move.l WS_LEFT(a0),d0
        d[0] = self.neg(d[0], 4)                          # 1062 neg.l d0
        d[0] = self.logic(d[0] & 0xFFFFFF, 4)             # 1063 and.l #$FFFFFF,d0
        if not self.Z:                                    # 1064 beq.s .now
            # ymxr_mrel, 1067: bsr.w ymxr_mtimes, or bra.w ymxr_mcheap
            if self.tracking:
                self.wb(a0 + self.E("WS_LEFT"), 0xFF)     # 1137 st WS_LEFT(a0)
                return                                    # 1138 rts
            self.mtimes()                                 # 1068 bsr.w ymxr_mtimes
            at = a0 + self.E("WS_NF")
            self.ww(at, self.sub(d[2], self.rw(at), 2))   # 1069 sub.w d2,WS_NF(a0)
            d[0] = self.rl(a0 + self.E("WS_NEXT"))        # 1070 move.l WS_NEXT(a0),d0
            d[0] = self.sub(d[1], d[0], 4, x=True, ext=self.X)  # 1071 subx.l d1,d0
            self.wl(a0 + self.E("WS_NEXT"), d[0])         # 1072 move.l d0,WS_NEXT(a0)
        self.moveq(-1, 4)                                 # 1073 .now: moveq #-1,d4
        a[2] = a0 + self.E("WS_FX")                       # 1074 lea WS_FX(a0),a2
        self.moveq(3, 5)                                  # 1075 moveq #3,d5
        while True:
            self.fx_head()
            a[2] = (a[2] + self.E("FX_SIZE")) & M32       # 1131 .next: lea FX_SIZE(a2),a2
            w = (d[5] - 1) & M16                          # 1132 dbra d5,.fx
            self.setd(5, w, 2)
            if w == M16:
                break
        self.marm()                                       # 1133 bra.w ymxr_marm

    def fx_head(self):
        """One effect of the pass, from .fx (buffer.S:1079) to .next."""
        d, a = self.d, self.a
        a0, a2 = a[0], a[2]
        if self.tracking:                                 # ymxr_mfx: bra.w ymxr_mtfx
            return self.mtfx()
        self.mov(self.rb(self.fx(a2, "FX_MARK")), 0, 1)   # 1079 .fx: move.b FX_MARK(a2),d0
        return self.marked()

    def marked(self):
        d, a = self.d, self.a
        a0, a2 = a[0], a[2]
        if self.Z:                                        # 1080 .marked: beq.w .next
            return
        if not self.N:                                    # 1081 bpl.w .on
            return self.on()
        self.wb(self.fx(a2, "FX_MARK"), 0)                # 1082 clr.b FX_MARK(a2)
        self.setd(0, self.logic(~d[0], 1), 1)             # 1083 not.b d0
        self.setd(0, self.logic(d[0] & 0x60, 1), 1)       # 1084 and.b #$60,d0
        if not self.Z:                                    # 1085 bne.w .next
            return
        self.moveq(7, 0)                                  # 1086 moveq #7,d0
        self.setd(0, self.logic(d[0] & self.rb(self.fx(a2, "FX_SELECT")), 1), 1)  # 1087 and.b FX_SELECT(a2),d0
        if self.Z:                                        # 1088 beq.w .next
            return
        self.mrows()                                      # 1089 bsr.w ymxr_mrows
        self.setd(0, self.add(d[0], d[0], 2), 2)          # 1090 add.w d0,d0
        # 1091 lea ymxr_mpre-2(pc),a1; 1092 move.w (a1,d0.w),d1
        self.mov(self.pre(self.sxw(d[0])), 1, 2)
        self.moveq(0, 0)                                  # 1093 moveq #0,d0
        self.mov(self.rb(self.fx(a2, "FX_COUNT")), 0, 1)  # 1094 move.b FX_COUNT(a2),d0
        if self.Z:                                        # 1095 bne.s .count
            self.mov(256, 0, 2)                           # 1096 move.w #256,d0
        self.mulu(d[0], 1)                                # 1097 .count: mulu d0,d1
        self.ww(self.fx(a2, "FX_T"), d[1])                # 1098 move.w d1,FX_T(a2)
        self.mov(d[3], 0, 4)                              # 1099 move.l d3,d0
        self.swap(3)                                      # 1100 swap d3
        self.mulu(d[1], 3)                                # 1101 mulu d1,d3
        self.swap(3)                                      # 1102 swap d3
        self.setd(3, 0, 2)                                # 1103 clr.w d3
        self.mulu(d[1], 0)                                # 1104 mulu d1,d0
        d[3] = self.add(d[0], d[3], 4)                    # 1105 add.l d0,d3
        self.mov(self.rl(a0 + self.E("WS_NEXT")), 0, 4)   # 1106 move.l WS_NEXT(a0),d0
        d[0] = self.sub(self.rl(a0 + self.E("WS_L")), d[0], 4)  # 1107 sub.l WS_L(a0),d0
        self.mov(self.rw(a0 + self.E("WS_NF")), 2, 2)     # 1108 move.w WS_NF(a0),d2
        self.setd(2, self.sub(self.rw(a0 + self.E("WS_LF")), d[2], 2), 2)  # 1109 sub.w WS_LF(a0),d2
        if self.C:                                        # 1110 bcc.s .tf
            d[0] = self.sub(1, d[0], 4)                   # 1111 subq.l #1,d0
        self.ww(self.fx(a2, "FX_TF"), d[2])               # 1112 .tf: move.w d2,FX_TF(a2)
        d[0] = self.add(d[1], d[0], 4)                    # 1113 add.l d1,d0
        self.wl(self.fx(a2, "FX_TICK"), d[0])             # 1114 move.l d0,FX_TICK(a2)
        d[3] = self.add(d[0], d[3], 4)                    # 1115 add.l d0,d3
        self.wl(self.fx(a2, "FX_END"), d[3])              # 1116 move.l d3,FX_END(a2)
        self.wl(self.fx(a2, "FX_FROM"), self.rl(self.fx(a2, "FX_FIRST")))  # 1117 move.l FX_FIRST(a2),FX_FROM(a2)
        self.wb(self.fx(a2, "FX_MARK"), 1)                # 1118 move.b #1,FX_MARK(a2)
        return self.on()

    def on(self):
        d, a = self.d, self.a
        a0, a2 = a[0], a[2]
        self.mov(self.rl(self.fx(a2, "FX_FIRST")), 0, 4)  # 1119 .on: move.l FX_FIRST(a2),d0
        self.cmp(self.rl(self.fx(a2, "FX_FROM")), d[0], 4)  # 1120 cmp.l FX_FROM(a2),d0
        if not self.Z:                                    # 1121 bne.s .off
            self.wb(self.fx(a2, "FX_MARK"), 0)            # 1130 .off: clr.b FX_MARK(a2)
            return
        self.mov(self.rl(self.fx(a2, "FX_END")), 0, 4)    # 1122 move.l FX_END(a2),d0
        d[0] = self.sub(self.rl(a0 + self.E("WS_NEXT")), d[0], 4)  # 1123 sub.l WS_NEXT(a0),d0
        if self.N:                                        # 1124 bmi.s .halt
            return self.halt()
        if self.Z:                                        # 1125 bne.s .least
            self.mov(self.rw(a0 + self.E("WS_NF")), 1, 2)  # 1126 move.w WS_NF(a0),d1
            self.cmp(self.rw(self.fx(a2, "FX_TF")), d[1], 2)  # 1127 cmp.w FX_TF(a2),d1
            if self.hi():                                 # 1128 bhi.s .halt
                return self.halt()
        return self.least()

    def least(self):
        d = self.d
        self.cmp(d[4], d[0], 4)                           # 1129 .least: cmp.l d4,d0
        if self.C:                                        # bcc.s .next
            d[4] = d[0]                                   # move.l d0,d4
        # bra.s .next

    def halt(self):
        a2 = self.a[2]
        self.wb(self.fx(a2, "FX_SELECT"), 0)              # .halt: clr.b FX_SELECT(a2)
        self.wb(self.fx(a2, "FX_MARK"), 0)                # .off: clr.b FX_MARK(a2)

    def mtfx(self):
        """buffer.S:1141 ymxr_mtfx, the head of each effect in a tune with
        an effect init tracks."""
        d, a = self.d, self.a
        a0, a2 = a[0], a[2]
        self.tst(self.rb(self.fx(a2, "FX_TRK")), 1)       # tst.b FX_TRK(a2)
        if self.Z:                                        # bne.s .track
            self.mov(self.rb(self.fx(a2, "FX_MARK")), 0, 1)  # move.b FX_MARK(a2),d0
            return self.marked()                          # bra.w .marked
        self.wb(self.fx(a2, "FX_MARK"), 0)                # .track: sf FX_MARK(a2)
        self.tst(self.rb(self.fx(a2, "FX_RP")), 1)        # tst.b FX_RP(a2)
        if not self.Z:                                    # beq.s .counts
            self.wb(self.fx(a2, "FX_RP"), 0)              # sf FX_RP(a2)
            self.mend0()                                  # bsr.w ymxr_mend0
        self.tst(self.rb(a0 + self.E("WS_SKIP")), 1)      # .counts: tst.b WS_SKIP(a0)
        if not self.Z:                                    # bne.w .next
            return
        self.cmp(1, self.rb(self.fx(a2, "FX_ST")), 1)     # cmp.b #1,FX_ST(a2)
        if not self.Z:                                    # bne.s .next
            return
        self.mov(self.rw(self.fx(a2, "FX_R")), 0, 2)      # move.w FX_R(a2),d0
        self.cmp(self.rw(self.fx(a2, "FX_RR")), d[0], 2)  # cmp.w FX_RR(a2),d0
        if not self.Z:                                    # bne.s .next
            return
        self.mov(self.rl(self.fx(a2, "FX_END")), 0, 4)    # move.l FX_END(a2),d0
        d[0] = self.sub(self.rl(a0 + self.E("WS_NEXT")), d[0], 4)  # sub.l WS_NEXT(a0),d0
        if not self.N:                                    # bmi.s .stops
            if not self.Z:                                # bne.w .least
                return self.least()
            self.mov(self.rw(a0 + self.E("WS_NF")), 1, 2)  # move.w WS_NF(a0),d1
            self.cmp(self.rw(self.fx(a2, "FX_TF")), d[1], 2)  # cmp.w FX_TF(a2),d1
            if self.ls():                                 # bls.w .least
                return self.least()
        self.wb(self.fx(a2, "FX_ST"), 2)                  # .stops: move.b #2,FX_ST(a2)
        self.ww(self.fx(a2, "FX_P"), self.rw(self.fx(a2, "FX_LEFT")))  # move.w FX_LEFT(a2),FX_P(a2)
        self.ww(self.fx(a2, "FX_LEFT"), 0)                # clr.w FX_LEFT(a2)
        self.wb(self.fx(a2, "FX_SELECT"), 0)              # clr.b FX_SELECT(a2)

    # -------------------------------------------------------- ymxr_mrows
    def mrows(self):
        """buffer.S:1184 ymxr_mrows: d3.l the row whose tick stops the
        timer of the source the record a2 starts."""
        d, a = self.d, self.a
        a0, a2 = a[0], a[2]
        E = self.E
        self.moveq(0, 1)                                  # 1184 moveq #0,d1
        self.mov(self.rb(self.fx(a2, "FX_SHAPE")), 1, 1)  # 1185 move.b FX_SHAPE(a2),d1
        a[1] = self.rl(self.fx(a2, "FX_FIRST"))           # 1186 movea.l FX_FIRST(a2),a1
        if self.Z:                                        # 1187 bne.s .rows
            self.mov(self.rl(a[1] + E("DT_ROWS") - E("DT_PAYLOAD")), 3, 4)  # 1188 move.l DT_ROWS-DT_PAYLOAD(a1),d3
        else:
            self.mov(self.rl(self.fx(a2, "FX_ROWS")), 3, 4)  # 1190 .rows: move.l FX_ROWS(a2),d3
        d[3] = self.sub(1, d[3], 4)                       # 1191 .last: subq.l #1,d3
        self.tst(self.rb(a0 + E("WS_EARLY")), 1)          # 1192 tst.b WS_EARLY(a0)
        if self.Z:                                        # 1193 beq.s .done
            return
        self.cmp(3, d[1], 1)                              # 1194 cmp.b #3,d1
        if self.hi():                                     # 1195 bhi.s .done
            return
        self.tst(d[1], 1)                                 # 1196 tst.b d1
        if not self.Z:                                    # 1197 beq.s .marked
            self.lsl(2, 1, 2)                             # 1198 lsl.w #2,d1
            a[1] = self.rl(a2 + E("FX_FIRST") - 4 + self.sxw(d[1]))  # 1199 movea.l FX_FIRST-4(a2,d1.w),a1
        self.mov(self.rl(self.fx(a2, "FX_FIRST")), 1, 4)  # 1200 .marked: move.l FX_FIRST(a2),d1
        self.cmp(self.rl(self.fx(a2, "FX_FROM")), d[1], 4)  # 1201 cmp.l FX_FROM(a2),d1
        if self.Z:                                        # 1202 bne.s .scan
            self.mov(self.rw(self.fx(a2, "FX_T")), 1, 2)  # 1203 move.w FX_T(a2),d1
            if not self.Z:                                # 1204 beq.s .scan
                self.mov(self.rl(self.fx(a2, "FX_END")), 3, 4)  # 1205 move.l FX_END(a2),d3
                d[3] = self.sub(self.rl(self.fx(a2, "FX_TICK")), d[3], 4)  # 1206 sub.l FX_TICK(a2),d3
                self.divu(d[1], 3)                        # 1207 divu d1,d3
                if not self.V:                            # 1208 bvs.s .scan
                    self.swap(3)                          # 1209 swap d3
                    self.setd(3, 0, 2)                    # 1210 clr.w d3
                    self.swap(3)                          # 1211 swap d3
                    return                                # 1212 .done: rts
        first = a[1]                                      # 1213 .scan: move.l a1,-(sp)
        d[1] = a[1]                                       # 1214 move.l a1,d1
        found = False
        if d[1] & 1:                                      # 1215 btst #0,d1; beq.s .even
            v = self.rb(a[1])                             # 1217 tst.b (a1)+
            a[1] += 1
            found = bool(v & 0x80)                        # 1218 bmi.s .found
        if not found:
            d[3] = 0x80808080                             # 1219 .even: move.l #$80808080,d3
            while True:
                d[1] = self.rl(a[1]) & d[3]               # 1220 .long: move.l (a1)+,d1; and.l d3,d1
                a[1] += 4
                if d[1]:                                  # beq.s .long
                    break
            a[1] -= 4                                     # subq.l #4,a1
            while True:                                   # .byte: tst.b (a1)+; bpl.s .byte
                v = self.rb(a[1])
                a[1] += 1
                if v & 0x80:
                    break
        d[3] = (a[1] - first) & M32                       # .found: move.l a1,d3; sub.l (sp)+,d3
        d[3] = self.sub(1, d[3], 4)                       # subq.l #1,d3

    # --------------------------------------------------------- ymxr_marm
    def marm(self):
        """buffer.S:1242 ymxr_marm: the next event from d4."""
        d = self.d
        a0 = self.a[0]
        E = self.E
        self.mov(self.rl(a0 + E("WS_L")), 1, 4)           # 1242 move.l WS_L(a0),d1
        self.tst(self.rw(a0 + E("WS_LF")), 2)             # 1243 tst.w WS_LF(a0)
        slow = not self.Z                                 # 1244 bne.s .slow
        if not slow:
            self.cmp(0xFFFF, d[1], 4)                     # 1245 cmp.l #$FFFF,d1
            slow = self.hi()                              # 1246 bhi.s .slow
        if not slow:
            self.moveq(-1, 0)                             # 1247 moveq #-1,d0
            self.cmp(d[0], d[4], 4)                       # 1248 cmp.l d0,d4
            far = bool(self.Z)                            # 1249 beq.s .wfar
            if not far:
                self.mov(d[4], 0, 4)                      # 1250 move.l d4,d0
                self.divu(d[1], 0)                        # 1251 divu d1,d0
                far = bool(self.V)                        # 1252 bvs.s .wfar
            if not far:
                self.cmp(0xFFFF, d[0], 2)                 # 1253 cmp.w #-1,d0
                far = bool(self.Z)                        # 1254 beq.s .wfar
            if not far:
                self.moveq(0, 2)                          # 1255 moveq #0,d2
                self.swap(0)                              # 1256 swap d0
                self.mov(d[0], 2, 2)                      # 1257 move.w d0,d2
                d[4] = self.sub(d[2], d[4], 4)            # 1258 sub.l d2,d4
                d[4] = self.add(d[1], d[4], 4)            # 1259 add.l d1,d4
                at = a0 + E("WS_NEXT")
                self.wl(at, self.add(d[4], self.rl(at), 4))  # 1260 add.l d4,WS_NEXT(a0)
                self.swap(0)                              # 1261 swap d0
                self.moveq(0, 1)                          # 1262 moveq #0,d1
                self.mov(d[0], 1, 2)                      # 1263 move.w d0,d1
                d[1] = self.logic(~d[1], 4)               # 1264 not.l d1
                self.wl(a0 + E("WS_LEFT"), d[1])          # 1265 move.l d1,WS_LEFT(a0)
                return                                    # 1266 rts
            self.mov(d[1], 2, 4)                          # 1267 .wfar: move.l d1,d2
            self.swap(2)                                  # 1268 swap d2
            self.setd(2, 0, 2)                            # 1269 clr.w d2
            d[2] = self.sub(d[1], d[2], 4)                # 1270 sub.l d1,d2
            at = a0 + E("WS_NEXT")
            self.wl(at, self.add(d[2], self.rl(at), 4))   # 1271 add.l d2,WS_NEXT(a0)
            self.wl(a0 + E("WS_LEFT"), (-65535) & M32)    # 1272 move.l #-65535,WS_LEFT(a0)
            return                                        # 1273 rts
        # 1274 .slow
        self.moveq(-1, 0)                                 # 1274 moveq #-1,d0
        self.cmp(d[0], d[4], 4)                           # 1275 cmp.l d0,d4
        r = None
        if self.Z:                                        # 1276 beq.s .far
            r = 65535
        else:
            self.tst(self.rw(a0 + E("WS_LF")), 2)         # 1277 tst.w WS_LF(a0)
            one = False
            if not self.Z:                                # 1278 beq.s .word
                d[1] = self.add(1, d[1], 4)               # 1279 addq.l #1,d1
                d[4] = self.sub(1, d[4], 4)               # 1280 subq.l #1,d4
                one = bool(self.C)                        # 1281 bcs.s .one
            if one:
                r = 1                                     # .one: moveq #1,d0
            else:
                while True:
                    self.cmp(0xFFFF, d[1], 4)             # 1282 .word: cmp.l #$FFFF,d1
                    if self.ls():                         # 1283 bls.s .div
                        break
                    self.lsr(1, 4, 4)                     # 1284 lsr.l #1,d4
                    d[1] = self.add(1, d[1], 4)           # 1285 addq.l #1,d1
                    self.lsr(1, 1, 4)                     # 1286 lsr.l #1,d1
                self.divu(d[1], 4)                        # 1288 .div: divu d1,d4
                if self.V:                                # 1289 bvs.s .far
                    r = 65535
                else:
                    self.moveq(0, 0)                      # 1290 moveq #0,d0
                    self.mov(d[4], 0, 2)                  # 1291 move.w d4,d0
                    d[0] = self.add(1, d[0], 4)           # 1292 addq.l #1,d0
                    self.cmp(65535, d[0], 4)              # 1293 cmp.l #65535,d0
                    r = d[0] if self.ls() else 65535      # 1294 bls.s .arm; .far
        d[0] = r                                          # .far: move.l #65535,d0 / .one
        saved = d[0]                                      # .arm: move.l d0,-(sp)
        self.mtimes()                                     # bsr.w ymxr_mtimes
        at = a0 + E("WS_NF")
        self.ww(at, self.add(d[2], self.rw(at), 2))       # add.w d2,WS_NF(a0)
        self.mov(self.rl(a0 + E("WS_NEXT")), 2, 4)        # move.l WS_NEXT(a0),d2
        d[2] = self.add(d[1], d[2], 4, x=True, ext=self.X)  # addx.l d1,d2
        self.wl(a0 + E("WS_NEXT"), d[2])                  # move.l d2,WS_NEXT(a0)
        d[0] = saved                                      # move.l (sp)+,d0
        d[0] = self.neg(d[0], 4)                          # neg.l d0
        self.wl(a0 + E("WS_LEFT"), d[0])                  # move.l d0,WS_LEFT(a0)

    def mtimes(self):
        """buffer.S:1311 ymxr_mtimes: d0.l r below 65,536; d1.l the cycles
        of r frames and d2.w the fraction. d3 clobbered."""
        d = self.d
        a0 = self.a[0]
        E = self.E
        self.moveq(0, 2)                                  # moveq #0,d2
        self.mov(self.rw(a0 + E("WS_LF")), 2, 2)          # move.w WS_LF(a0),d2
        self.mov(self.rl(a0 + E("WS_L")), 1, 4)           # move.l WS_L(a0),d1
        self.swap(1)                                      # swap d1
        self.tst(d[1], 2)                                 # tst.w d1
        if self.Z:                                        # bne.s .long
            self.swap(1)                                  # swap d1
            self.mulu(d[0], 1)                            # mulu d0,d1
            self.tst(d[2], 2)                             # tst.w d2
            if self.Z:                                    # bne.s .fraction
                return                                    # rts
        else:
            self.mulu(d[0], 1)                            # .long: mulu d0,d1
            self.swap(1)                                  # swap d1
            self.setd(1, 0, 2)                            # clr.w d1
            self.mov(self.rw(a0 + E("WS_L") + 2), 3, 2)   # move.w WS_L+2(a0),d3
            self.mulu(d[0], 3)                            # mulu d0,d3
            d[1] = self.add(d[3], d[1], 4)                # add.l d3,d1
        self.mulu(d[0], 2)                                # .fraction: mulu d0,d2
        self.mov(d[2], 3, 4)                              # move.l d2,d3
        self.setd(3, 0, 2)                                # clr.w d3
        self.swap(3)                                      # swap d3
        d[1] = self.add(d[3], d[1], 4)                    # add.l d3,d1

    # --------------------------------------------------------- ymxr_minit
    def minit(self, rate):
        """buffer.S:1343 ymxr_minit, its arithmetic: L, L0 and the path's
        test (ymxr_mpath, returned), then WS_EARLY, WS_LW and the first
        event.
        a3 the ring's header, a0 the workspace. Returns the path: "none",
        "sched" or "scan", and the block (bytes 0 to 7) or None."""
        d, a = self.d, self.a
        a0, a3 = a[0], a[3]
        E = self.E
        self.wl(a0 + E("WS_L"), self.rl(a3 + 16))         # 1344 move.l 16(a3),WS_L(a0)
        self.ww(a0 + E("WS_LF"), self.rw(a3 + 20))        # 1345 move.w 20(a3),WS_LF(a0)
        self.mov(rate, 1, 2)                              # 1347 move.w TF_RATE(a1),d1
        d[0] = 2457600                                    # 1348 move.l #MFP_CLOCK,d0
        self.moveq(0, 2)                                  # 1349 moveq #0,d2
        self.swap(0)                                      # 1350 swap d0
        self.mov(d[0], 2, 2)                              # 1351 move.w d0,d2
        self.divu(d[1], 2)                                # 1352 divu d1,d2
        self.mov(d[2], 3, 2)                              # 1353 move.w d2,d3
        self.swap(3)                                      # 1354 swap d3
        self.swap(0)                                      # 1355 swap d0
        self.mov(d[0], 2, 2)                              # 1356 move.w d0,d2
        self.divu(d[1], 2)                                # 1357 divu d1,d2
        self.mov(d[2], 3, 2)                              # 1358 move.w d2,d3
        self.setd(2, 0, 2)                                # 1359 clr.w d2
        self.divu(d[1], 2)                                # 1360 divu d1,d2
        L0, L0F = d[3], d[2] & M16
        if self.rl(a0 + E("WS_L")) == 0 and self.rw(a0 + E("WS_LF")) == 0:  # 1361-1364
            self.wl(a0 + E("WS_L"), d[3])                 # 1365 move.l d3,WS_L(a0)
            self.ww(a0 + E("WS_LF"), d[2])                # 1366 move.w d2,WS_LF(a0)
        path = self.mpath_test(L0, L0F)                   # 1367 .host: bsr.w ymxr_mpath
        self.early()                                      # 1368 to 1398
        self.ww(a0 + E("WS_LW"), 0)                       # .rate: clr.w WS_LW(a0)
        self.tst(self.rw(a0 + E("WS_LF")), 2)             # tst.w WS_LF(a0)
        if self.Z:                                        # bne.s .lw
            self.tst(self.rw(a0 + E("WS_L")), 2)          # tst.w WS_L(a0)
            if self.Z:                                    # bne.s .lw
                self.ww(a0 + E("WS_LW"), self.rw(a0 + E("WS_L") + 2))  # move.w WS_L+2(a0),WS_LW(a0)
        self.wl(a0 + E("WS_NEXT"), 0)                     # .lw: clr.l WS_NEXT(a0)
        self.ww(a0 + E("WS_NF"), 0)                       # clr.w WS_NF(a0)
        self.moveq(-1, 4)                                 # moveq #-1,d4
        self.marm()                                       # bsr.w ymxr_marm
        at = a0 + E("WS_LEFT")
        self.wl(at, self.sub(1, self.rl(at), 4))          # subq.l #1,WS_LEFT(a0)
        return path

    def early(self):
        """buffer.S:1368 to 1398: WS_EARLY set where a source that plays
        once has a marker before its last row, in the column the handler
        writes last. a6 the workspace."""
        d, a = self.d, self.a
        a6 = a[6]
        E = self.E
        self.wb(a6 + E("WS_EARLY"), 0)                    # sf WS_EARLY(a6)
        a1 = self.rl(a6 + E("WS_TUNE"))                   # movea.l WS_TUNE(a6),a1
        if self.rb(a1 + E("TF_EFFECTS")) == 0:            # tst.b TF_EFFECTS(a1); beq.s .rate
            return
        n = self.rb(a1 + E("TF_SOURCES"))                 # moveq #0,d0; move.b TF_SOURCES(a1),d0
        a1 = a6 + E("WS_SOURCES")                         # lea WS_SOURCES(a6),a1
        for _ in range(n):                                # bra.s .source; .source: dbra d0,.each
            a3 = self.rl(a1)                              # .each: movea.l (a1)+,a3
            a2 = a3                                       # movea.l a3,a2
            cell = self.rl(a1 + 4)                        # move.l (a1)+,d1
            a1 += 8
            wide = a1 + E("WS_WIDE") - E("WS_SOURCES")
            if cell != 0:                                 # beq.s .rows
                cell = (cell + 3) & M32                   # addq.l #3,d1
                if cell != 0:                             # beq.s .two
                    cell = (cell + 1) & M32               # addq.l #1,d1
                    if cell != 0:                         # bne.s .source
                        continue
                    a2 += self.rw(wide - 4)               # moveq #0,d2; move.w WS_WIDE-WS_SOURCES-4(a1),d2; adda.l d2,a2
                if self.rl(wide - 8) != 0:                # .two: tst.l WS_WIDE-WS_SOURCES-8(a1); bne.s .source
                    continue
                a2 += self.rw(wide - 4)                   # moveq #0,d2; move.w ...,d2; adda.l d2,a2
            rows = self.rl(a3 + E("DT_ROWS") - E("DT_PAYLOAD"))  # .rows: move.l DT_ROWS-DT_PAYLOAD(a3),d1
            while True:
                rows = (rows - 1) & M32                   # .row: subq.l #1,d1
                if not (0 < rows < 0x80000000):           # bgt.s .test
                    break
                v = self.rb(a2)                           # .test: tst.b (a2)+
                a2 += 1
                if v & 0x80:                              # bmi.s .early
                    self.wb(a6 + E("WS_EARLY"), 0xFF)     # .early: st WS_EARLY(a6)
                    return

    def mpath_test(self, L0, L0F):
        """buffer.S:1424 ymxr_mpath's arithmetic: "none" without a block,
        "scan" where bit 0 of its byte 1 is set or L is past tau of L0, and
        otherwise "sched". The block is self.block (8 bytes) or None."""
        d = self.d
        a0 = self.a[0]
        E = self.E
        block = getattr(self, "block", None)
        if block is None:
            return "none"
        if block[1] & 1:
            return "scan"
        d[3], d[2] = L0, (d[2] & ~M16 & M32) | L0F
        self.mov(self.rw(a0 + E("WS_LF")), 1, 2)          # move.w WS_LF(a0),d1
        self.setd(1, self.sub(d[2], d[1], 2), 2)          # sub.w d2,d1
        self.mov(self.rl(a0 + E("WS_L")), 0, 4)           # move.l WS_L(a0),d0
        d[0] = self.sub(d[3], d[0], 4, x=True, ext=self.X)  # subx.l d3,d0
        d[0] = self.add(32768, d[0], 4)                   # add.l #32768,d0
        self.cmp(65535, d[0], 4)                          # cmp.l #65535,d0
        if self.hi():                                     # bhi.w ymxr_mscan
            return "scan"
        self.swap(0)                                      # swap d0
        self.setd(0, d[1], 2)                             # move.w d1,d0
        d[0] = self.logic(d[0] ^ 0x80000000, 4)           # eori.l #$80000000,d0
        if self.N:                                        # bpl.s .abs
            d[0] = self.neg(d[0], 4)                      # neg.l d0
        self.moveq(0, 1)                                  # .abs: moveq #0,d1
        self.mov((block[4] << 8) | block[5], 1, 2)        # move.w 4(a2),d1
        self.lsl(8, 1, 4)                                 # lsl.l #8,d1
        self.lsl(4, 1, 4)                                 # lsl.l #4,d1
        self.cmp(d[1], d[0], 4)                           # cmp.l d1,d0
        if self.hi():                                     # bhi.w ymxr_mscan
            return "scan"
        return "sched"

    # --------------------------------------------------------- ymxr_bsch
    def bsch(self):
        """buffer.S:1496 ymxr_bsch: self.column the row's byte of the
        schedule column."""
        a0 = self.a[0]
        self.mov(self.column, 1, 1)                       # ymxr_bschrd: move.b $7FFF(a1),d1
        if not self.Z:                                    # bne.s .halts
            at = a0 + self.E("WS_FX") + self.E("FX_SELECT")  # .halts: lea WS_FX+FX_SELECT(a0),a1
            while True:
                self.lsr(1, 1, 1)                         # .fx: lsr.b #1,d1
                if self.C:                                # bcc.s .next
                    self.wb(at, 0)                        # clr.b (a1)
                at += self.E("FX_SIZE")                   # .next: lea FX_SIZE(a1),a1
                self.tst(self.d[1], 1)                    # tst.b d1
                if self.Z:                                # bne.s .fx
                    break
        self.moveq(-1, 1)                                 # .count: moveq #-1,d1

    # ----------------------------------------------- the rows: tracking
    def mnow(self):
        """The macro MNOW: c into a4 and d5.w."""
        d, a = self.d, self.a
        a0 = a[0]
        E = self.E
        self.moveq(0, 4)                                  # moveq #0,d4
        self.setd(4, self.sub(self.rw(a0 + E("WS_LEFT") + 2), d[4], 2), 2)  # sub.w WS_LEFT+2(a0),d4
        self.mov(self.rw(a0 + E("WS_LW")), 3, 2)          # move.w WS_LW(a0),d3
        if not self.Z:                                    # beq.s .mc
            self.mulu(d[3], 4)                            # mulu d3,d4
            self.mov(self.rl(a0 + E("WS_NEXT")), 3, 4)    # move.l WS_NEXT(a0),d3
            d[3] = self.sub(d[4], d[3], 4)                # sub.l d4,d3
            a[4] = d[3]                                   # movea.l d3,a4
            self.mov(self.rw(a0 + E("WS_NF")), 5, 2)      # move.w WS_NF(a0),d5
        else:
            self.mc()                                     # .mc: bsr.w ymxr_mc

    def mc(self):
        """buffer.S ymxr_mc."""
        d, a = self.d, self.a
        a0 = a[0]
        E = self.E
        keep = d[0], d[1], d[2]                           # movem.l d0-d2,-(sp)
        d[0] = d[4]                                       # move.l d4,d0
        self.mtimes()                                     # bsr.w ymxr_mtimes
        self.mov(self.rl(a0 + E("WS_NEXT")), 3, 4)        # move.l WS_NEXT(a0),d3
        self.mov(self.rw(a0 + E("WS_NF")), 5, 2)          # move.w WS_NF(a0),d5
        self.setd(5, self.sub(d[2], d[5], 2), 2)          # sub.w d2,d5
        d[3] = self.sub(d[1], d[3], 4, x=True, ext=self.X)  # subx.l d1,d3
        a[4] = d[3]                                       # movea.l d3,a4
        d[0], d[1], d[2] = keep                           # movem.l (sp)+,d0-d2

    def msome(self):
        """buffer.S ymxr_msome: d0, d1 and d2 the source, count and control
        columns, a3 the record."""
        d, a = self.d, self.a
        a0, a3 = a[0], a[3]
        self.mov(d[2], 3, 1)                              # move.b d2,d3
        self.setd(3, self.logic(d[3] | d[0], 1), 1)       # or.b d0,d3
        if not self.N:                                    # bmi.s .some
            self.tst(d[1], 1)                             # tst.b d1
            if self.Z:                                    # bne.s .some
                self.cmp(1, self.rb(self.fx(a3, "FX_ST")), 1)  # cmp.b #1,FX_ST(a3)
                if not self.Z:                            # beq.s .some
                    return                                # rts
        self.mnow()                                       # .some: MNOW
        self.cmp(1, self.rb(self.fx(a3, "FX_ST")), 1)     # cmp.b #1,FX_ST(a3)
        if self.Z:                                        # bne.s .rows
            self.mov(self.rw(self.fx(a3, "FX_R")), 3, 2)  # move.w FX_R(a3),d3
            self.cmp(self.rw(self.fx(a3, "FX_RR")), d[3], 2)  # cmp.w FX_RR(a3),d3
            if self.Z:                                    # bne.s .rows
                self.mhalt()                              # bsr.w ymxr_mhalt
        self.tst(d[2], 1)                                 # .rows: tst.b d2
        if not self.N:                                    # bmi.s .control
            self.tst(d[0], 1)                             # tst.b d0
            if self.N:                                    # bmi.w ymxr_mrow
                return self.mrow()
            self.tst(d[1], 1)                             # tst.b d1
            if not self.Z:                                # bne.w ymxr_mcnt
                return self.mcnt()
            return                                        # rts
        self.moveq(0x60, 3)                               # .control: moveq #$60,d3
        self.setd(3, self.logic(d[3] & d[2], 1), 1)       # and.b d2,d3
        self.cmp(0x60, d[3], 1)                           # cmp.b #$60,d3
        if not self.Z:                                    # bne.w ymxr_mrow
            return self.mrow()
        self.tst(d[0], 1)                                 # tst.b d0
        if self.N:                                        # bpl.s .count
            self.setd(0, self.logic(d[0] & 0x7F, 2), 2)   # and.w #$7F,d0
            if not self.Z:                                # beq.s .count
                self.lsl(3, 0, 2)                         # lsl.w #3,d0
                a5 = self.rl(a0 + self.E("WS_SOURCES") - 8 + self.sxw(d[0]))  # movea.l WS_SOURCES-8(a0,d0.w),a5
                a[5] = a5
                E = self.E
                self.ww(self.fx(a3, "FX_R"), self.rw(a5 + E("DT_ROWS") - E("DT_PAYLOAD") + 2))
                self.ww(self.fx(a3, "FX_RR"), self.rw(a5 + E("DT_REPEAT") - E("DT_PAYLOAD") + 2))
        self.tst(d[1], 1)                                 # .count: tst.b d1
        if self.Z:                                        # bne.s .put
            if not d[2] & 0x10:                           # btst #4,d2; bne.s .put
                self.mov(self.rb(self.fx(a3, "FX_COUNT")), 1, 1)  # move.b FX_COUNT(a3),d1
        self.wb(self.fx(a3, "FX_MC"), d[1])               # .put: move.b d1,FX_MC(a3)
        self.ww(self.fx(a3, "FX_LEFT"), 0)                # clr.w FX_LEFT(a3)
        self.ww(self.fx(a3, "FX_P"), 0)                   # clr.w FX_P(a3)
        self.wb(self.fx(a3, "FX_PEND"), 0)                # sf FX_PEND(a3)
        self.moveq(7, 3)                                  # moveq #7,d3
        self.setd(3, self.logic(d[3] & d[2], 1), 1)       # and.b d2,d3
        if self.Z:                                        # bne.s .select
            self.tst(self.rb(self.fx(a3, "FX_ST")), 1)    # tst.b FX_ST(a3)
            if not self.Z:                                # beq.s .idle
                self.wb(self.fx(a3, "FX_ST"), 3)          # move.b #3,FX_ST(a3)
            return                                        # .idle: rts
        self.wb(self.fx(a3, "FX_PS"), d[3])               # .select: move.b d3,FX_PS(a3)
        self.setd(3, self.add(d[3], d[3], 2), 2)          # add.w d3,d3
        self.mov(self.pre(self.sxw(d[3])), 3, 2)          # lea ymxr_mpre-2(pc),a5; move.w (a5,d3.w),d3
        self.moveq(0, 4)                                  # moveq #0,d4
        self.mov(d[1], 4, 1)                              # move.b d1,d4
        if self.Z:                                        # bne.s .t
            self.mov(256, 4, 2)                           # move.w #256,d4
        self.mulu(d[3], 4)                                # .t: mulu d3,d4
        self.ww(self.fx(a3, "FX_T"), d[4])                # move.w d4,FX_T(a3)
        d[4] = self.add(a[4], d[4], 4)                    # add.l a4,d4
        self.wl(self.fx(a3, "FX_TICK"), d[4])             # move.l d4,FX_TICK(a3)
        self.ww(self.fx(a3, "FX_TF"), d[5])               # move.w d5,FX_TF(a3)
        self.wb(self.fx(a3, "FX_ST"), 1)                  # move.b #1,FX_ST(a3)
        return self.mend()                                # bra.w ymxr_mend

    def mcount(self):
        """buffer.S ymxr_mcount: d1 the count, a3 the record."""
        d, a = self.d, self.a
        a3 = a[3]
        self.wb(self.fx(a3, "FX_COUNT"), d[1])            # move.b d1,FX_COUNT(a3)
        self.cmp(1, self.rb(self.fx(a3, "FX_ST")), 1)     # cmp.b #1,FX_ST(a3)
        if not self.Z:                                    # bne.s ymxr_mcnt
            return self.mcnt()
        self.mnow()                                       # MNOW
        self.mov(self.rw(self.fx(a3, "FX_R")), 3, 2)      # move.w FX_R(a3),d3
        self.cmp(self.rw(self.fx(a3, "FX_RR")), d[3], 2)  # cmp.w FX_RR(a3),d3
        if self.Z:                                        # bne.s ymxr_mcnt
            self.mhalt()                                  # bsr.s ymxr_mhalt
        return self.mcnt()

    def mcnt(self):
        """buffer.S ymxr_mcnt."""
        d, a = self.d, self.a
        a3 = a[3]
        self.wb(self.fx(a3, "FX_MC"), d[1])               # move.b d1,FX_MC(a3)
        self.cmp(1, self.rb(self.fx(a3, "FX_ST")), 1)     # cmp.b #1,FX_ST(a3)
        if not self.Z:                                    # beq.s .counting
            self.ww(self.fx(a3, "FX_LEFT"), 0)            # clr.w FX_LEFT(a3)
            return                                        # rts
        self.mrb()                                        # .counting: bsr.w ymxr_mrb
        self.mperiod()                                    # bsr.w ymxr_mperiod
        return self.mend()                                # bra.w ymxr_mend

    def mhalt(self):
        """buffer.S ymxr_mhalt."""
        d, a = self.d, self.a
        a3 = a[3]
        self.mov(self.rl(self.fx(a3, "FX_END")), 3, 4)    # move.l FX_END(a3),d3
        d[3] = self.sub(a[4], d[3], 4)                    # sub.l a4,d3
        if not self.N:                                    # bmi.s .halt
            if not self.Z:                                # bne.s .on
                return
            self.cmp(self.rw(self.fx(a3, "FX_TF")), d[5], 2)  # cmp.w FX_TF(a3),d5
            if self.ls():                                 # bls.s .on
                return
        self.wb(self.fx(a3, "FX_ST"), 2)                  # .halt: move.b #2,FX_ST(a3)
        self.ww(self.fx(a3, "FX_P"), self.rw(self.fx(a3, "FX_LEFT")))  # move.w FX_LEFT(a3),FX_P(a3)
        self.ww(self.fx(a3, "FX_LEFT"), 0)                # clr.w FX_LEFT(a3)
        self.wb(self.fx(a3, "FX_SELECT"), 0)              # clr.b FX_SELECT(a3)

    def mrow(self):
        """buffer.S ymxr_mrow: d0 the source column, d1 the count column
        and d2 the control column."""
        d, a = self.d, self.a
        a0, a3 = a[0], a[3]
        E = self.E
        keep = d[6], d[7]                                 # movem.l d6-d7,-(sp)
        self.mov(d[0], 6, 1)                              # move.b d0,d6
        self.mov(d[1], 7, 1)                              # move.b d1,d7
        self.cmp(1, self.rb(self.fx(a3, "FX_ST")), 1)     # cmp.b #1,FX_ST(a3)
        if self.Z:                                        # bne.s .writes
            self.tst(d[2], 1)                             # tst.b d2
            run = True
            if self.N:                                    # bpl.s .run
                run = not (d[2] & 0x40)                   # btst #6,d2; bne.s .writes
            if run:
                self.cmp(0x80, d[6], 1)                   # .run: cmp.b #$80,d6
                if not self.Z:                            # beq.s .writes
                    self.mrb()                            # bsr.w ymxr_mrb
        self.tst(d[2], 1)                                 # .writes: tst.b d2
        if self.N and d[2] & 0x40:                        # bpl.s .source; btst #6,d2; beq.s .source
            self.mstop()                                  # bsr.w ymxr_mstop
            self.ww(self.fx(a3, "FX_LEFT"), 0)            # clr.w FX_LEFT(a3)
        self.tst(d[6], 1)                                 # .source: tst.b d6
        if self.N:                                        # bpl.s .count
            self.moveq(0x7F, 0)                           # moveq #$7F,d0
            self.setd(0, self.logic(d[0] & d[6], 1), 1)   # and.b d6,d0
            if self.Z:                                    # bne.s .start
                self.mstop()                              # bsr.w ymxr_mstop
            else:                                         # bra.s .count
                self.tst(self.rb(self.fx(a3, "FX_PEND")), 1)  # .start: tst.b FX_PEND(a3)
                if not self.Z:                            # beq.s .src
                    self.mres()                           # bsr.w ymxr_mres
                self.lsl(3, 0, 2)                         # .src: lsl.w #3,d0
                a5 = self.rl(a0 + E("WS_SOURCES") - 8 + self.sxw(d[0]))  # movea.l WS_SOURCES-8(a0,d0.w),a5
                a[5] = a5
                self.mov(self.rw(a5 + E("DT_ROWS") - E("DT_PAYLOAD") + 2), 1, 2)  # move.w DT_ROWS-DT_PAYLOAD+2(a5),d1
                self.ww(self.fx(a3, "FX_RR"), self.rw(a5 + E("DT_REPEAT") - E("DT_PAYLOAD") + 2))
                self.moveq(0, 0)                          # moveq #0,d0
                self.tst(d[2], 1)                         # tst.b d2
                placed = False
                if self.N:                                # bpl.s .kept
                    placed = bool(d[2] & 0x20)            # btst #5,d2; bne.s .placed
                if not placed:
                    self.tst(self.rb(self.fx(a3, "FX_ST")), 1)  # .kept: tst.b FX_ST(a3)
                    if not self.Z:                        # beq.s .placed
                        self.mov(self.rw(self.fx(a3, "FX_P")), 0, 2)  # move.w FX_P(a3),d0
                        self.cmp(d[1], d[0], 2)           # cmp.w d1,d0
                        if not self.C:                    # bcs.s .placed
                            self.divu(d[1], 0)            # divu d1,d0
                            self.swap(0)                  # swap d0
                self.ww(self.fx(a3, "FX_P"), d[0])        # .placed: move.w d0,FX_P(a3)
                self.ww(self.fx(a3, "FX_R"), d[1])        # move.w d1,FX_R(a3)
        # .count
        counted = False
        self.tst(d[7], 1)                                 # .count: tst.b d7
        if not self.Z:                                    # bne.s .counted
            counted = True
        else:
            self.tst(d[2], 1)                             # tst.b d2
            if self.N:                                    # bpl.s .select
                if d[2] & 0x10:                           # btst #4,d2; bne.s .counted
                    counted = True
                elif d[2] & 0x40:                         # btst #6,d2; beq.s .select
                    self.mov(self.rb(self.fx(a3, "FX_COUNT")), 7, 1)  # move.b FX_COUNT(a3),d7
                    counted = True
        if counted:
            self.wb(self.fx(a3, "FX_MC"), d[7])           # .counted: move.b d7,FX_MC(a3)
            self.cmp(1, self.rb(self.fx(a3, "FX_ST")), 1)  # cmp.b #1,FX_ST(a3)
            if self.Z:                                    # beq.s .pending
                self.mperiod()                            # .pending: bsr.w ymxr_mperiod
            else:
                self.ww(self.fx(a3, "FX_LEFT"), 0)        # clr.w FX_LEFT(a3); bra.s .select
        self.tst(d[2], 1)                                 # .select: tst.b d2
        if self.N:                                        # bpl.s .place
            self.moveq(7, 0)                              # moveq #7,d0
            self.setd(0, self.logic(d[0] & d[2], 1), 1)   # and.b d2,d0
            if self.Z:                                    # bne.s .sel
                self.mstop()                              # bsr.w ymxr_mstop; bra.s .place
            else:
                self.mov(self.rb(self.fx(a3, "FX_PS")), 1, 1)  # .sel: move.b FX_PS(a3),d1
                self.cmp(1, self.rb(self.fx(a3, "FX_ST")), 1)  # cmp.b #1,FX_ST(a3)
                if not self.Z:                            # beq.s .running
                    self.tst(self.rb(self.fx(a3, "FX_PEND")), 1)  # tst.b FX_PEND(a3)
                    if not self.Z:                        # beq.s .new
                        self.mres()                       # bsr.w ymxr_mres
                    self.wb(self.fx(a3, "FX_PS"), d[0])   # .new: move.b d0,FX_PS(a3)
                    self.mperiod()                        # bsr.w ymxr_mperiod
                    self.mov(self.rw(self.fx(a3, "FX_LEFT")), 4, 2)  # move.w FX_LEFT(a3),d4
                    if self.Z:                            # bne.s .first
                        self.mov(self.rb(self.fx(a3, "FX_MC")), 4, 1)  # move.b FX_MC(a3),d4
                        if self.Z:                        # bne.s .first
                            self.mov(256, 4, 2)           # move.w #256,d4
                    self.mulu(d[3], 4)                    # .first: mulu d3,d4
                    d[4] = self.add(a[4], d[4], 4)        # add.l a4,d4
                    self.wl(self.fx(a3, "FX_TICK"), d[4])  # move.l d4,FX_TICK(a3)
                    self.ww(self.fx(a3, "FX_TF"), d[5])   # move.w d5,FX_TF(a3)
                    self.wb(self.fx(a3, "FX_ST"), 1)      # move.b #1,FX_ST(a3); bra.s .place
                else:
                    self.wb(self.fx(a3, "FX_PS"), d[0])   # .running: move.b d0,FX_PS(a3)
                    self.cmp(d[0], d[1], 1)               # cmp.b d0,d1
                    if not self.Z:                        # beq.s .place
                        self.mscale()                     # bsr.w ymxr_mscale
        # .place
        reset5 = True
        self.tst(d[6], 1)                                 # .place: tst.b d6
        if self.N:                                        # bpl.s .reset5
            self.moveq(0x7F, 0)                           # moveq #$7F,d0
            self.setd(0, self.logic(d[0] & d[6], 1), 1)   # and.b d6,d0
            if not self.Z:                                # bne.s .end
                reset5 = False
        if reset5:
            self.tst(d[2], 1)                             # .reset5: tst.b d2
            if self.N and d[2] & 0x20:                    # bpl.s .end; btst #5,d2; beq.s .end
                self.tst(self.rb(self.fx(a3, "FX_PEND")), 1)  # tst.b FX_PEND(a3)
                if not self.Z:                            # beq.s .zero
                    self.mres()                           # bsr.w ymxr_mres
                self.ww(self.fx(a3, "FX_P"), 0)           # .zero: clr.w FX_P(a3)
        d[6], d[7] = keep                                 # .end: movem.l (sp)+,d6-d7
        self.cmp(1, self.rb(self.fx(a3, "FX_ST")), 1)     # cmp.b #1,FX_ST(a3)
        if self.Z:                                        # beq.w ymxr_mend
            return self.mend()

    def mperiod(self):
        """buffer.S ymxr_mperiod: FX_T, and d3.w the prescaler."""
        d, a = self.d, self.a
        a3 = a[3]
        self.moveq(7, 3)                                  # moveq #7,d3
        self.setd(3, self.logic(d[3] & self.rb(self.fx(a3, "FX_PS")), 1), 1)  # and.b FX_PS(a3),d3
        self.setd(3, self.add(d[3], d[3], 2), 2)          # add.w d3,d3
        self.mov(self.pre(self.sxw(d[3])), 3, 2)          # move.w (a5,d3.w),d3
        self.moveq(0, 4)                                  # moveq #0,d4
        self.mov(self.rb(self.fx(a3, "FX_MC")), 4, 1)     # move.b FX_MC(a3),d4
        if self.Z:                                        # bne.s .count
            self.mov(256, 4, 2)                           # move.w #256,d4
        self.mulu(d[3], 4)                                # .count: mulu d3,d4
        self.ww(self.fx(a3, "FX_T"), d[4])                # move.w d4,FX_T(a3)

    def mrb(self):
        """buffer.S ymxr_mrb: the counting timer moved on to its first
        tick at or past c (a4, d5.w)."""
        d, a = self.d, self.a
        a3 = a[3]
        d[4] = a[4]                                       # move.l a4,d4
        self.mov(d[4], 4, 4)
        self.cmp(self.rw(self.fx(a3, "FX_TF")), d[5], 2)  # cmp.w FX_TF(a3),d5
        if not self.hi():                                 # bhi.s .frac
            d[4] = self.sub(1, d[4], 4)                   # subq.l #1,d4
        self.mov(d[4], 3, 4)                              # .frac: move.l d4,d3
        d[3] = self.sub(self.rl(self.fx(a3, "FX_TICK")), d[3], 4)  # sub.l FX_TICK(a3),d3
        if "untouched" in self.fix:                       # fix: cmp.l #$FFFF0000,d3; bcc.s .done
            self.cmp(0xFFFF0000, d[3], 4)
            if not self.C:
                return
        elif self.N:                                      # bmi.s .done
            return
        self.moveq(0, 1)                                  # moveq #0,d1
        self.mov(self.rw(self.fx(a3, "FX_T")), 1, 2)      # move.w FX_T(a3),d1
        self.moveq(1, 0)                                  # moveq #1,d0
        self.cmp(d[1], d[3], 4)                           # cmp.l d1,d3
        if not self.C:                                    # bcs.s .tick
            d[3] = self.sub(d[1], d[3], 4)                # sub.l d1,d3
            self.moveq(2, 0)                              # moveq #2,d0
            self.cmp(d[1], d[3], 4)                       # cmp.l d1,d3
            if not self.C:                                # bcs.s .tick
                d[3] = self.sub(d[1], d[3], 4)            # sub.l d1,d3
                self.moveq(3, 0)                          # moveq #3,d0
                self.cmp(d[1], d[3], 4)                   # cmp.l d1,d3
                if not self.C:                            # bcs.s .tick
                    self.divu(d[1], 3)                    # divu d1,d3
                    if self.V:                            # bvs.s .long
                        return self.mrb_long()
                    self.setd(0, self.add(d[3], d[0], 2), 2)  # add.w d3,d0
                    if self.C:                            # bcc.s .m
                        d[0] = self.add(0x10000, d[0], 4)  # add.l #$10000,d0
                    self.swap(3)                          # .m: swap d3
                    d[3] = self.logic(d[3] & 0xFFFF, 4)   # and.l #$FFFF,d3
        d[4] = self.add(d[1], d[4], 4)                    # .tick: add.l d1,d4
        d[4] = self.sub(d[3], d[4], 4)                    # sub.l d3,d4
        self.wl(self.fx(a3, "FX_TICK"), d[4])             # move.l d4,FX_TICK(a3)
        self.mov(d[0], 3, 4)                              # move.l d0,d3
        self.moveq(0, 4)                                  # moveq #0,d4
        self.mov(self.rw(self.fx(a3, "FX_P")), 4, 2)      # move.w FX_P(a3),d4
        d[3] = self.add(d[4], d[3], 4)                    # add.l d4,d3
        self.mov(self.rw(self.fx(a3, "FX_R")), 1, 2)      # move.w FX_R(a3),d1
        self.cmp(d[1], d[3], 4)                           # cmp.l d1,d3
        if not self.C:                                    # bcs.s .put
            d[3] = self.sub(d[1], d[3], 4)                # sub.l d1,d3
            self.setd(1, self.sub(self.rw(self.fx(a3, "FX_RR")), d[1], 2), 2)  # sub.w FX_RR(a3),d1
            if self.Z:                                    # beq.s .last
                self.mov(self.rw(self.fx(a3, "FX_R")), 3, 2)  # .last: move.w FX_R(a3),d3
                if not self.Z:                            # beq.s .put
                    self.setd(3, self.sub(1, d[3], 2), 2)  # subq.w #1,d3
            else:
                self.cmp(1, d[1], 2)                      # cmp.w #1,d1
                if self.Z:                                # beq.s .one
                    self.moveq(0, 3)                      # .one: moveq #0,d3
                else:
                    self.cmp(d[1], d[3], 4)               # cmp.l d1,d3
                    if not self.C:                        # bcs.s .in
                        self.divu(d[1], 3)                # divu d1,d3
                        if self.V:
                            self.note("mrb: the place's divu overflows")
                        self.setd(3, 0, 2)                # clr.w d3
                        self.swap(3)                      # swap d3
                self.setd(3, self.add(self.rw(self.fx(a3, "FX_RR")), d[3], 2), 2)  # .in: add.w FX_RR(a3),d3
        self.ww(self.fx(a3, "FX_P"), d[3])                # .put: move.w d3,FX_P(a3)

    def mrb_long(self):
        """ymxr_mrb's .long: past 65,535 periods."""
        d, a = self.d, self.a
        a3 = a[3]
        keep2 = d[2]                                      # move.l d2,-(sp)
        three = d[0]                                      # move.l d0,-(sp)
        d[0] = d[3]                                       # move.l d3,d0
        self.mdiv()                                       # bsr.w ymxr_mdiv
        d[4] = self.add(d[1], d[4], 4)                    # add.l d1,d4
        d[4] = self.sub(d[2], d[4], 4)                    # sub.l d2,d4
        self.wl(self.fx(a3, "FX_TICK"), d[4])             # move.l d4,FX_TICK(a3)
        d[0] = self.add(three, d[0], 4)                   # add.l (sp)+,d0
        self.moveq(0, 1)                                  # moveq #0,d1
        self.mov(self.rw(self.fx(a3, "FX_P")), 1, 2)      # move.w FX_P(a3),d1
        d[0] = self.add(d[1], d[0], 4)                    # add.l d1,d0
        self.mwrap()                                      # bsr.w ymxr_mwrap
        self.ww(self.fx(a3, "FX_P"), d[0])                # move.w d0,FX_P(a3)
        d[2] = keep2                                      # move.l (sp)+,d2

    def mdiv(self):
        """buffer.S ymxr_mdiv: d0.l over d1.w, d0.l the quotient and d2.l
        the remainder."""
        d = self.d
        self.mov(d[0], 2, 4)                              # move.l d0,d2
        self.setd(2, 0, 2)                                # clr.w d2
        self.swap(2)                                      # swap d2
        self.cmp(d[1], d[2], 2)                           # cmp.w d1,d2
        if self.C:                                        # bcc.s .long
            self.mov(d[0], 2, 4)                          # move.l d0,d2
            self.divu(d[1], 2)                            # divu d1,d2
            self.moveq(0, 0)                              # moveq #0,d0
            self.mov(d[2], 0, 2)                          # move.w d2,d0
            self.setd(2, 0, 2)                            # clr.w d2
            self.swap(2)                                  # swap d2
            return
        self.divu(d[1], 2)                                # .long: divu d1,d2
        self.mov(d[2], 3, 2)                              # move.w d2,d3
        self.mov(d[0], 2, 2)                              # move.w d0,d2
        self.divu(d[1], 2)                                # divu d1,d2
        self.mov(d[3], 0, 2)                              # move.w d3,d0
        self.swap(0)                                      # swap d0
        self.mov(d[2], 0, 2)                              # move.w d2,d0
        self.setd(2, 0, 2)                                # clr.w d2
        self.swap(2)                                      # swap d2

    def mwrap(self):
        """buffer.S ymxr_mwrap: the row q, d0.l, a step on from row 0
        reaches."""
        d, a = self.d, self.a
        a3 = a[3]
        self.moveq(0, 1)                                  # moveq #0,d1
        self.mov(self.rw(self.fx(a3, "FX_R")), 1, 2)      # move.w FX_R(a3),d1
        if self.Z:                                        # beq.s .zero
            self.moveq(0, 0)
            return
        self.cmp(d[1], d[0], 4)                           # cmp.l d1,d0
        if self.C:                                        # bcs.s .in
            return
        d[0] = self.sub(d[1], d[0], 4)                    # sub.l d1,d0
        self.setd(1, self.sub(self.rw(self.fx(a3, "FX_RR")), d[1], 2), 2)  # sub.w FX_RR(a3),d1
        if self.Z:                                        # beq.s .last
            self.mov(self.rw(self.fx(a3, "FX_R")), 0, 2)  # .last: move.w FX_R(a3),d0
            self.setd(0, self.sub(1, d[0], 2), 2)         # subq.w #1,d0
            return
        self.mdiv()                                       # bsr.s ymxr_mdiv
        self.mov(self.rw(self.fx(a3, "FX_RR")), 0, 2)     # move.w FX_RR(a3),d0
        self.setd(0, self.add(d[2], d[0], 2), 2)          # add.w d2,d0

    def mstop(self):
        """buffer.S ymxr_mstop."""
        d, a = self.d, self.a
        a3 = a[3]
        self.mov(self.rb(self.fx(a3, "FX_ST")), 3, 1)     # move.b FX_ST(a3),d3
        if self.Z:                                        # beq.s .idle
            return
        self.setd(3, self.sub(1, d[3], 1), 1)             # subq.b #1,d3
        if self.Z:                                        # bne.s .stopped
            self.wl(self.fx(a3, "FX_END"), a[4])          # move.l a4,FX_END(a3)
            self.ww(self.fx(a3, "FX_SF"), d[5])           # move.w d5,FX_SF(a3)
            self.wb(self.fx(a3, "FX_PEND"), 0xFF)         # st FX_PEND(a3)
            self.ww(self.fx(a3, "FX_LEFT"), 0xFFFF)       # move.w #-1,FX_LEFT(a3)
        self.wb(self.fx(a3, "FX_ST"), 3)                  # .stopped: move.b #3,FX_ST(a3)

    def mres(self):
        """buffer.S ymxr_mres."""
        d, a = self.d, self.a
        a3 = a[3]
        self.wb(self.fx(a3, "FX_PEND"), 0)                # sf FX_PEND(a3)
        keep = d[0], d[1], d[5], a[4]                     # movem.l d0-d1/d5/a4,-(sp)
        a[4] = self.rl(self.fx(a3, "FX_END"))             # movea.l FX_END(a3),a4
        self.mov(self.rw(self.fx(a3, "FX_SF")), 5, 2)     # move.w FX_SF(a3),d5
        self.mrb()                                        # bsr.w ymxr_mrb
        self.cmp(0xFFFF, self.rw(self.fx(a3, "FX_LEFT")), 2)  # cmp.w #-1,FX_LEFT(a3)
        if self.Z:                                        # bne.s .kept
            self.moveq(7, 3)                              # moveq #7,d3
            self.setd(3, self.logic(d[3] & self.rb(self.fx(a3, "FX_PS")), 1), 1)  # and.b FX_PS(a3),d3
            self.setd(3, self.add(d[3], d[3], 2), 2)      # add.w d3,d3
            self.mov(self.pre(self.sxw(d[3])), 3, 2)      # move.w (a5,d3.w),d3
            self.mov(self.rl(self.fx(a3, "FX_TICK")), 4, 4)  # move.l FX_TICK(a3),d4
            d[4] = self.sub(a[4], d[4], 4)                # sub.l a4,d4
            self.cmp(self.rw(self.fx(a3, "FX_TF")), d[5], 2)  # cmp.w FX_TF(a3),d5
            if self.C:                                    # bcc.s .whole
                d[4] = self.add(1, d[4], 4)               # addq.l #1,d4
            d[4] = self.add(d[3], d[4], 4)                # .whole: add.l d3,d4
            d[4] = self.sub(1, d[4], 4)                   # subq.l #1,d4
            self.divu(d[3], 4)                            # divu d3,d4
            if self.V:
                self.note("mres: divu overflows")
            if self.Z:                                    # bne.s .left
                self.moveq(1, 4)                          # moveq #1,d4
            self.ww(self.fx(a3, "FX_LEFT"), d[4])         # .left: move.w d4,FX_LEFT(a3)
        d[0], d[1], d[5], a[4] = keep                     # .kept: movem.l (sp)+,d0-d1/d5/a4

    def mscale(self):
        """buffer.S ymxr_mscale: the select d0.b over d1.b at c."""
        d, a = self.d, self.a
        a3 = a[3]
        keep2 = d[2]                                      # move.l d2,-(sp)
        self.setd(1, self.logic(d[1] & 7, 2), 2)          # and.w #7,d1
        self.setd(1, self.add(d[1], d[1], 2), 2)          # add.w d1,d1
        before = self.pre(self.sxw(d[1]))                 # move.w (a5,d1.w),-(sp)
        self.mperiod()                                    # bsr.w ymxr_mperiod
        after = d[3] & M16                                # move.w d3,-(sp)
        self.mov(self.rl(self.fx(a3, "FX_TICK")), 0, 4)   # move.l FX_TICK(a3),d0
        d[0] = self.sub(a[4], d[0], 4)                    # sub.l a4,d0
        self.mov(self.rw(self.fx(a3, "FX_TF")), 4, 2)     # move.w FX_TF(a3),d4
        self.setd(4, self.sub(d[5], d[4], 2), 2)          # sub.w d5,d4
        if self.C:                                        # bcc.s .cycles
            d[0] = self.sub(1, d[0], 4)                   # subq.l #1,d0
        if d[0] > M16:
            self.note("mscale: X %d past a word" % d[0])
        self.mulu(after, 4)                               # .cycles: mulu (sp),d4
        self.mulu(after, 0)                               # mulu (sp)+,d0
        self.mov(before, 1, 2)                            # move.w (sp)+,d1
        self.mdiv()                                       # bsr.w ymxr_mdiv
        whole = d[0]                                      # move.l d0,-(sp)
        self.swap(2)                                      # swap d2
        d[2] = self.add(d[4], d[2], 4)                    # add.l d4,d2
        self.moveq(0, 0)                                  # moveq #0,d0
        self.mov(d[1], 0, 2)                              # move.w d1,d0
        self.lsr(1, 0, 2)                                 # lsr.w #1,d0
        d[0] = self.add(d[2], d[0], 4)                    # add.l d2,d0
        self.mdiv()                                       # bsr.w ymxr_mdiv
        self.mov(d[0], 4, 2)                              # move.w d0,d4
        self.setd(0, 0, 2)                                # clr.w d0
        self.swap(0)                                      # swap d0
        d[0] = self.add(whole, d[0], 4)                   # add.l (sp)+,d0
        self.setd(4, self.add(d[5], d[4], 2), 2)          # add.w d5,d4
        if self.C:                                        # bcc.s .tf
            d[0] = self.add(1, d[0], 4)                   # addq.l #1,d0
        self.ww(self.fx(a3, "FX_TF"), d[4])               # .tf: move.w d4,FX_TF(a3)
        d[0] = self.add(a[4], d[0], 4)                    # add.l a4,d0
        self.wl(self.fx(a3, "FX_TICK"), d[0])             # move.l d0,FX_TICK(a3)
        d[2] = keep2                                      # move.l (sp)+,d2

    def mend(self):
        """buffer.S ymxr_mend."""
        d, a = self.d, self.a
        a0, a3 = a[0], a[3]
        E = self.E
        self.mov(self.rw(self.fx(a3, "FX_R")), 3, 2)      # move.w FX_R(a3),d3
        self.cmp(self.rw(self.fx(a3, "FX_RR")), d[3], 2)  # cmp.w FX_RR(a3),d3
        if not self.Z:                                    # bne.s .none
            return
        self.tst(self.rb(a0 + E("WS_EARLY")), 1)          # tst.b WS_EARLY(a0)
        if not self.Z:                                    # bne.s .early
            self.wb(self.fx(a3, "FX_RP"), 0xFF)           # .early: st FX_RP(a3)
            return self.mnext()
        self.setd(3, self.sub(1, d[3], 2), 2)             # subq.w #1,d3
        if self.C:                                        # bcc.s .last
            self.moveq(0, 3)                              # moveq #0,d3
        self.ww(self.fx(a3, "FX_LEFT"), d[3])             # .last: move.w d3,FX_LEFT(a3)
        self.setd(3, self.sub(self.rw(self.fx(a3, "FX_P")), d[3], 2), 2)  # sub.w FX_P(a3),d3
        self.mulu(self.rw(self.fx(a3, "FX_T")), 3)        # mulu FX_T(a3),d3
        d[3] = self.add(self.rl(self.fx(a3, "FX_TICK")), d[3], 4)  # add.l FX_TICK(a3),d3
        self.wl(self.fx(a3, "FX_END"), d[3])              # move.l d3,FX_END(a3)
        self.tst(self.rb(a0 + E("WS_SKIP")), 1)           # tst.b WS_SKIP(a0)
        if not self.Z:                                    # bne.s .none
            return
        if "wrap" in self.fix:
            # the fix: both times from c, compared unsigned (+20 cycles)
            d[3] = self.sub(a[4], d[3], 4)                # sub.l a4,d3
            self.mov(self.rl(a0 + E("WS_NEXT")), 4, 4)    # move.l WS_NEXT(a0),d4
            d[4] = self.sub(a[4], d[4], 4)                # sub.l a4,d4
            self.cmp(d[4], d[3], 4)                       # cmp.l d4,d3
        else:
            self.cmp(self.rl(a0 + E("WS_NEXT")), d[3], 4)  # cmp.l WS_NEXT(a0),d3
        if self.C:                                        # bcs.s ymxr_mnext
            return self.mnext()

    def mnext(self):
        """buffer.S ymxr_mnext."""
        d, a = self.d, self.a
        a0 = a[0]
        E = self.E
        if "wrap" in self.fix:
            # the fix: WS_NEXT from c, the frame after c's at most L + 1
            # past it (+32 cycles where it writes the event, -16 where not)
            self.mov(self.rl(a0 + E("WS_NEXT")), 3, 4)    # move.l WS_NEXT(a0),d3
            d[3] = self.sub(a[4], d[3], 4)                # sub.l a4,d3
            d[3] = self.sub(1, d[3], 4)                   # subq.l #1,d3
            self.cmp(self.rl(a0 + E("WS_L")), d[3], 4)    # cmp.l WS_L(a0),d3
            if self.ls():                                 # bls.s .later
                return
        self.mov(a[4], 3, 4)                              # move.l a4,d3
        d[3] = self.add(self.rl(a0 + E("WS_L")), d[3], 4)  # add.l WS_L(a0),d3
        self.mov(d[5], 4, 2)                              # move.w d5,d4
        self.setd(4, self.add(self.rw(a0 + E("WS_LF")), d[4], 2), 2)  # add.w WS_LF(a0),d4
        if self.C:                                        # bcc.s .whole
            d[3] = self.add(1, d[3], 4)                   # addq.l #1,d3
        if "wrap" not in self.fix:
            self.cmp(self.rl(a0 + E("WS_NEXT")), d[3], 4)  # .whole: cmp.l WS_NEXT(a0),d3
        if "wrap" in self.fix or self.C:                  # bcc.s .later
            self.wl(a0 + E("WS_NEXT"), d[3])              # move.l d3,WS_NEXT(a0)
            self.ww(a0 + E("WS_NF"), d[4])                # move.w d4,WS_NF(a0)
            self.ww(a0 + E("WS_LEFT") + 2, 0xFFFF)        # move.w #-1,WS_LEFT+2(a0)
            self.wb(a0 + E("WS_LEFT") + 1, 0xFF)          # st WS_LEFT+1(a0)

    def mend0(self):
        """buffer.S ymxr_mend0, the record a2."""
        d, a = self.d, self.a
        a0, a2 = a[0], a[2]
        E = self.E
        self.mov(self.rw(self.fx(a2, "FX_R")), 0, 2)      # move.w FX_R(a2),d0
        last = bool(self.Z)                               # beq.s .last
        if not last:
            self.cmp(self.rw(self.fx(a2, "FX_RR")), d[0], 2)  # cmp.w FX_RR(a2),d0
            if not self.Z:                                # bne.s .none
                return
            self.setd(0, self.sub(1, d[0], 2), 2)         # subq.w #1,d0
            self.tst(self.rb(a0 + E("WS_EARLY")), 1)      # tst.b WS_EARLY(a0)
            last = bool(self.Z)                           # beq.s .last
        if not last:
            self.moveq(0, 1)                              # moveq #0,d1
            self.mov(self.rb(self.fx(a2, "FX_SHAPE")), 1, 1)  # move.b FX_SHAPE(a2),d1
            self.cmp(3, d[1], 1)                          # cmp.b #3,d1
            last = self.hi()                              # bhi.s .last
        if not last:
            a[1] = self.rl(self.fx(a2, "FX_FIRST"))       # movea.l FX_FIRST(a2),a1
            self.tst(d[1], 1)                             # tst.b d1
            if not self.Z:                                # beq.s .col
                self.lsl(2, 1, 2)                         # lsl.w #2,d1
                a[1] = self.rl(a2 + E("FX_FIRST") - 4 + self.sxw(d[1]))  # movea.l FX_FIRST-4(a2,d1.w),a1
            self.mov(self.rw(self.fx(a2, "FX_P")), 1, 2)  # .col: move.w FX_P(a2),d1
            a[1] = (a[1] + self.sxw(d[1])) & M32          # adda.w d1,a1
            d3 = a[1]                                     # move.l a1,d3
            self.setd(0, self.sub(d[1], d[0], 2), 2)      # sub.w d1,d0
            while True:                                   # .scan: tst.b (a1)+; dbmi d0,.scan
                v = self.rb(a[1])
                a[1] = (a[1] + 1) & M32
                if v & 0x80:
                    break
                w = (d[0] - 1) & M16
                self.setd(0, w, 2)
                if w == M16:
                    break
            d[0] = (a[1] - d3) & M32                      # move.l a1,d0; sub.l d3,d0
            self.setd(0, self.sub(1, d[0], 2), 2)         # subq.w #1,d0
            self.setd(0, self.add(d[1], d[0], 2), 2)      # add.w d1,d0
        self.ww(self.fx(a2, "FX_LEFT"), d[0])             # .last: move.w d0,FX_LEFT(a2)
        self.setd(0, self.sub(self.rw(self.fx(a2, "FX_P")), d[0], 2), 2)  # sub.w FX_P(a2),d0
        self.mulu(self.rw(self.fx(a2, "FX_T")), 0)        # mulu FX_T(a2),d0
        d[0] = self.add(self.rl(self.fx(a2, "FX_TICK")), d[0], 4)  # add.l FX_TICK(a2),d0
        self.wl(self.fx(a2, "FX_END"), d[0])              # move.l d0,FX_END(a2)
