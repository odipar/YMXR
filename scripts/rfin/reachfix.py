"""reachfix.py DIR: the reach fix of the cores with the deferred start and
the lookup, in DIR/effect.S, init.S and sync.S."""
import sys, os
d = sys.argv[1]
def sub(p, old, new):
    p = os.path.join(d, p)
    t = open(p).read()
    assert t.count(old) == 1, (p, t.count(old))
    open(p, "w").write(t.replace(old, new))
sub("effect.S", """\\{tick}_look:   lea     \\fx(a0),a3              ; the record, the effect's
                lea     \\lk(pc),a5              ; instance of the general
""", """\\{tick}_look:   lea     \\fx(a0),a3              ; the record, the effect's
                .if     YMXR_BUFFERED&YMXR_DEFER&YMXR_MAP&YMXR_PERF
                lea     \\tick(pc),a5            ; instance of the general
                adda.w  #\\lk-\\tick,a5           ; (past the reach of a
                .else                           ; displacement with the
                lea     \\lk(pc),a5              ; monitor in)
                .endif
""")
sub("init.S", """                PIECE   envelope_1
                lea     ymxr_env0(pc),a5
""", """                PIECE   envelope_1
                .if     YMXR_BUFFERED&YMXR_DEFER&YMXR_MAP&YMXR_PERF
                lea     ymxr_tick0(pc),a5       ; ymxr_env0 is past the
                adda.w  #ymxr_env0-ymxr_tick0,a5 ; reach of a displacement
                .else
                lea     ymxr_env0(pc),a5
                .endif
""")
sub("sync.S", """                add.w   #ymxr_pws-ymxr_pw,2(a2) ; the writer of this handler
""", """                .if     YMXR_DEFER&YMXR_MAP&YMXR_CALLBACKS
                sub.w   #ymxr_pw-ymxr_bbase,2(a2) ; the writer of this
                add.w   #ymxr_pws-ymxr_bbase,2(a2) ; handler, in two words:
                .else                           ; ymxr_pws is 32,768 bytes
                add.w   #ymxr_pws-ymxr_pw,2(a2) ; or more past ymxr_pw
                .endif
""")
