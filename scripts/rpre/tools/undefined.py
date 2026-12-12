"""The names a Python file reads that it does not define or import and
that are not builtins, a line each with the line of the first read: the
scan of fix 1 of notes.md. undefined.py FILE"""
import ast
import builtins
import sys

tree = ast.parse(open(sys.argv[1]).read())
defined, read = {"__file__", "__name__"}, {}
for n in ast.walk(tree):
    if isinstance(n, (ast.FunctionDef, ast.AsyncFunctionDef, ast.ClassDef)):
        defined.add(n.name)
    elif isinstance(n, ast.Name) and isinstance(n.ctx, (ast.Store, ast.Del)):
        defined.add(n.id)
    elif isinstance(n, (ast.Import, ast.ImportFrom)):
        defined.update((a.asname or a.name).split(".")[0] for a in n.names)
    elif isinstance(n, ast.arg):
        defined.add(n.arg)
    elif isinstance(n, ast.ExceptHandler) and n.name:
        defined.add(n.name)
    elif isinstance(n, ast.Global):
        defined.update(n.names)
    elif isinstance(n, ast.Name):
        read.setdefault(n.id, n.lineno)
missing = sorted((line, name) for name, line in read.items()
                 if name not in defined and not hasattr(builtins, name))
for line, name in missing:
    print("%s: line %d reads %s, which the file does not define" % (sys.argv[1], line, name))
print("%d names undefined" % len(missing))
