"""Assembles XPATCH.PRG from XPATCH.S in this folder (README.md).

Usage: build.py [out.prg] without out.prg, XPATCH.PRG in this folder

rmac writes the program. Every optimisation is off, so that each
instruction is assembled in the form that the source has, because each case
tests the order and the form of its instructions. This needs rmac, from
RMAC or the path. It prints the path of the program and its size in bytes."""
import os
import subprocess
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
RMAC = os.environ.get("RMAC", "rmac")
SOURCE = "XPATCH.S"


def build(out):
    """Assembles the program to `out` and returns its size in bytes. rmac runs
    in this folder with only the name of the source, because rmac 2.4.3
    stops with SIGTRAP if the path of the source has 128 bytes or more."""
    out = os.path.abspath(out)
    r = subprocess.run([RMAC, "-m68000", "-p", "~oall", "-o", out, SOURCE],
                       cwd=HERE, capture_output=True)
    if r.returncode or not os.path.isfile(out):
        raise SystemExit("rmac fails on %s, exit %d:\n%s%s" % (
            os.path.join(HERE, SOURCE), r.returncode, r.stdout.decode(),
            r.stderr.decode()))
    return os.path.getsize(out)


if __name__ == "__main__":
    out = sys.argv[1] if len(sys.argv) > 1 else os.path.join(HERE, "XPATCH.PRG")
    print("%s, %d bytes" % (out, build(out)))
