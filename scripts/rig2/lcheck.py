"""WS_L and WS_LF as the model reads them, by -hostc mode: usage lcheck.py flags... tune."""
import sys, os
E = '/private/tmp/claude-504/s/030295990810/scratchpad/rig2/tree/68k/test/emu'
sys.path.insert(0, E)
os.chdir(E)
import test_ymxr as t
report = t.host_report
def shown(model, frames, every):
    print("model L %d (%d cycles and %d/65536), header %s" % (model.L, model.L >> 16, model.L & 0xFFFF, t.HOST_C))
    return report(model, frames, every)
t.host_report = shown
t.main()
