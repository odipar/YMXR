"""The equates the port reads, out of the buffered core's assembly (PC,
without the lookup), into eq.json."""
import json, os, sys
sys.argv = ["x"]
import validate as v
t = v.t
code, symbols = t.build(t.DEFINES + [t.BUF_ON])
eq = {n: t.equate(n, symbols) for n in v.NAMES}
eq["ymxr_mpre"] = symbols["ymxr_mpre"]
eq["pre0"] = int.from_bytes(code[symbols["ymxr_mpre"] - 2:symbols["ymxr_mpre"]], "big")
json.dump(eq, open(os.path.join(v.HERE, "eq.json"), "w"), indent=1, sort_keys=True)
print(eq)
