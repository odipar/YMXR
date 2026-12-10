"""Spot check of tune_file: argv[1] the tree whose rig is imported. For a
tune of each version 13 to 16 (14 made from a kit tune of 13 by its version
word), the source index tune_file finds and whether each entry is a DTX1
table, then edited(file, {}) against the reader's record of the file."""
import os
import struct
import sys
import tempfile

tree = sys.argv[1]
sys.path.insert(0, os.path.join(tree, "68k", "test", "emu"))
sys.argv = ["test_ymxr.py"]
import test_ymxr as t  # noqa: E402

tempfile.tempdir = tempfile.mkdtemp(prefix="index-")
kit = os.path.join(tree, "doc", "conformance", "tunes")


def record(file):
    r = t.spawned([os.path.join(tree, "bin", "ymxr-trace"), "-silent"], input=file,
                  capture_output=True)
    return r.returncode, r.stdout


files = []
for name in ("sync.ymxr", "sync-even.ymxr", "sync-start-copies.ymxr", "claims.ymxr"):
    with open(os.path.join(kit, name), "rb") as f:
        files.append((name, f.read()))
v13 = files[0][1]
files.insert(1, ("sync.ymxr as version 14", v13[:4] + struct.pack(">H", 14) + v13[6:]))
for name, file in files:
    version, count, table_at, _, index_at = t.tune_file(file)
    entries = [t.long_at(file, index_at + 4 * n) for n in range(count)]
    tables = ["DTX1" if e and file[(e & ~t.COUNTED):(e & ~t.COUNTED) + 4] == b"DTX\x01"
              else ("0" if not e else "%X?" % e) for e in entries]
    line = "%-26s v%d index at %d: %s" % (name, version, index_at, " ".join(tables))
    try:
        same = record(t.edited(file, {})) == record(file)
        line += "; edited(file, {}) reads as the file: %s" % same
    except Exception as e:  # noqa: BLE001
        line += "; edited(file, {}) fails: %s" % (str(e).splitlines() or [type(e).__name__])[0][:90]
    print(line)
