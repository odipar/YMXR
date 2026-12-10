"""Symbols of an rmac listing (as the rig's assemble reads them): name -> offset."""
import sys
def symbols(lst):
    s = {}
    for line in open(lst, errors="replace"):
        parts = line.split()
        for i in range(0, len(parts) - 2, 3):
            if parts[i + 2] in ("t", "a") and len(parts[i + 1]) == 16:
                try:
                    s.setdefault(parts[i], int(parts[i + 1], 16))
                except ValueError:
                    pass
    return s
if __name__ == "__main__":
    s = symbols(sys.argv[1])
    for n in sys.argv[2:]:
        print(n, hex(s[n]) if n in s else None)
