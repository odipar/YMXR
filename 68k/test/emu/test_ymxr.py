"""Tests the player on an emulated 68000, against a model of SPEC.md 4 and 5.

The rig converts every tune under ym/test and plays it row by row. For each
frame it compares the writes to the chip and the settings of the timers
with the model. It also checks the place of each handler in its source, and
every write of a tick. The model is made here from the tables of the tune,
so the player is tested against the specification and not against the
converter.

Usage: test_ymxr.py [tune.ym ...] the fixtures under ym/test by default
       test_ymxr.py -corpus [N]        a sample of the corpus instead of the
                                       fixtures, 40 tunes unless N sets it
       test_ymxr.py -framesN [tunes]   each tune for at most N frames, for
                                       a short run over every shape
       test_ymxr.py -onlyNAMES         only the checks in NAMES, a list with
                                       commas, after one build of the
                                       player. The names are in CHECKS
                                       below, and the checks run in that
                                       order. Tunes are played only if
                                       "tunes" is in the list
       test_ymxr.py -cycles [tunes]    also the cycles of the play call
       test_ymxr.py -refill [tunes]    -cycles, and the parts of the advance
                                       from the same pass: the cycles of a
                                       refill outside ST4's decoder and
                                       inside it
       test_ymxr.py -hatari [tunes]    the same tunes on a real MFP, under
                                       Hatari, and the voices of the kit,
                                       because no dump converts to a target
                                       of several registers
       test_ymxr.py -stub [tunes]      the two clocks of the program stub,
                                       under Hatari: one SNDH file played
                                       from Timer C and from the VBL, which
                                       must play the same rows, and the
                                       tune at 60 Hz, whose rows must come
                                       at the period of the timer
       test_ymxr.py -clock             the Timer C handler of the stub under
                                       Hatari's profiler, with one tune at
                                       50 Hz and at 60 Hz, against
                                       performance.md
       test_ymxr.py -mixed-clock       a program with subtunes at 50 Hz and
                                       at 60 Hz, played from Timer C
       test_ymxr.py -cost              the runs of the raster monitor under
                                       Hatari, as ym/cost.sh makes them:
                                       the two tunes against YMX, one at
                                       unit 1, and the first write of
                                       DBA 2, against performance.md
       test_ymxr.py -perf [tunes]      the player with the raster monitor,
                                       against the same model: the monitor
                                       must not change a write to the chip
       test_ymxr.py -lean [tunes]      the player with YMXR_NEST=0 and
                                       YMXR_AEOI=1, whose ticks do not lower
                                       the interrupt level, against the
                                       same model
       test_ymxr.py -defer [tunes]     every tune on the player with the
                                       deferred start, YMXR_DEFER=1
       test_ymxr.py -kit [tunes]       the tune files of the conformance
                                       kit: each frame of the player
                                       against the entries of the reader
       test_ymxr.py -abs [tunes]       the player with YMXR_PCREL=0, whose
                                       ticks read a row through an absolute
                                       address (68k/player/switches.S),
                                       against the same model. It can be
                                       combined with the switches above
       test_ymxr.py -map [tunes]       every tune on the player with the
                                       lookup, YMXR_MAP=1, against the same
                                       model. It can be combined with the
                                       switches above
       test_ymxr.py -loops [tunes]     the player with YMXR_LOOPS=1, with a
                                       handler for each row of a short loop
                                       (68k/player/loops.S), against the
                                       same model. It can be combined with
                                       -map, -lean, -perf, -abs and -cb
       test_ymxr.py -ring [tunes]      the buffered core under Hatari, with
                                       a key loop that fills a ring 4
                                       frames ahead and one of two slots.
                                       Each frame must have the same writes
                                       as on the core without the ring.
                                       With -abs, -cb and -perf it runs the
                                       other buffered cores
       test_ymxr.py -advance [tunes]   the buffered player, YMXR_BUFFERED=1
                                       (#473), against the plain player:
                                       the advance and the play call, with
                                       the ring of a header and with the
                                       ring in the workspace. It plays the
                                       tunes of the kit, the fixtures,
                                       ym/square-sync, and ym/rhyme if that
                                       folder is there. -corpus adds a
                                       sample of the corpus. A tune that is
                                       left out is reported with its reason
       test_ymxr.py -ticked [tunes]    the buffered player against the plain
                                       player with ticks, with an advance
                                       in every frame, and with two in
                                       every other frame
       test_ymxr.py -timed[N] [tunes]  the buffered player against the plain
                                       player, with each tick at its cycle
                                       between the writes of each player. A
                                       frame in another order passes if
                                       SPEC.md 4.2.1 allows it, and is a
                                       fault otherwise. N is the number of
                                       allowed orders to print for each
                                       tune. After the tunes of -ticked it
                                       plays tunes whose tick moves through
                                       the play call by a few cycles in
                                       each frame
       test_ymxr.py -masked [tunes]    the longest time at an interrupt mask
                                       of 6 or 7 in each frame, on the
                                       buffered and on the plain player,
                                       with each tick at its cycle. A frame
                                       fails if that time is more than
                                       MASKED_SLACK cycles longer on the
                                       buffered player
       test_ymxr.py -split [tunes]     the cycles of the advance and the
                                       play call of the buffered player,
                                       against those of the plain play call
                                       on the same tunes
       test_ymxr.py -blocks [tunes]    the buffered player that ymxr-sndh
                                       links for each tune, against the
                                       whole core: init, play, the ticks, a
                                       stop with a deferred start pending,
                                       and a switch to another subtune and
                                       back. The writes must be the same,
                                       and no block that was left out may
                                       be used. With -lazy and -restoreG
                                       also the restores of a claim list
       test_ymxr.py -sfx [tunes]       the example 68k/examples/sfx.S on the
                                       buffered player, which plays a tone
                                       on voice A through the register
                                       block of the next frame. The chip
                                       after each play call is compared
                                       with the buffered player without it,
                                       and each register must be written
                                       once in a call
       test_ymxr.py -jN                N checks and tunes at the same time,
                                       each in a forked process, with the
                                       output of a run in one process.
                                       -generated, -ring, -clock,
                                       -mixed-clock, -cost and -xpatch
                                       always run in one process
       test_ymxr.py -hostc[l][200]     with -ticked: the play calls as the
                                       program stub makes them from Timer
                                       C, at the timer of BINARIES.md 4.10,
                                       or at 200 Hz with 200. With -ticked
                                       and -split the header has L 0, or
                                       with l the frame of the timer, and
                                       with l200 L0
       test_ymxr.py -lengthL           with -advance, -ticked and -split: L,
                                       the length of a frame of the host in
                                       MFP cycles, in the header of the
                                       ring. The play calls of -ticked are
                                       L apart
       test_ymxr.py -passcost          with -ticked: how many cycles more
                                       each tick costs on the buffered core
                                       than on the plain core, by the path
                                       that ends a pass and by whether the
                                       effect counts its passes, against
                                       performance.md. It plays the tunes
                                       that defer a start, and with -defer
                                       every tune. With -map as well, every
                                       path has a tune
       test_ymxr.py -kdefer            with -advance, -ticked and -split:
                                       ymxr_k_defer on both cores as the
                                       linker writes it, with the effects
                                       whose rows defer a start
       test_ymxr.py -heads             the constants for the head of each
                                       effect as the linker writes them from
                                       the rows of the tune, so that init
                                       writes a shorter head if it can
                                       (68k/player/tables.S, ymxr_k_target)
       test_ymxr.py -near[j|a|t][G]    with -ticked or -split: G in the
                                       header of the ring, 2048 unless G
                                       sets it (#473, decision 28). Each
                                       test whose event is still to come
                                       then performs it at play, against
                                       the plain player whose ticks came up
                                       to G earlier. With j the odd calls
                                       come G / 2 late. With a the tick of
                                       the event is latched at every second
                                       call that acts. With t the tick of
                                       an arming's tail is latched at every
                                       second call whose arming tests the
                                       pass count
       test_ymxr.py -cb [tunes]        callbacks, YMXR_CALLBACKS=1, and the
                                       SNDH twins with -cb. It can be
                                       combined with the switches above
       test_ymxr.py -lazy [tunes]      each tune bound with claims for its
       test_ymxr.py -restore[G] [tunes] implicit timers (doc/claims.md 4.3).
                                       Each timer belongs to the host until
                                       the list claims it, and again after
                                       each restore. It is played against
                                       the same model, and can be combined
                                       with the switches above
       test_ymxr.py -linked [tunes]    each tune on the player that
                                       ymxr-sndh links for it
                                       (doc/LINKER.md). The core of the
                                       tool is compared with the link of
                                       the rig. It can be combined with the
                                       switches above, -kit, -corpus and
                                       -generated, and with the modes of
                                       the buffered core, whose plain core
                                       is still the assembled one
       test_ymxr.py -generated[N]      N tunes of the generator instead of
                                       the fixtures, 20 unless N sets it.
                                       Each subtune is compared with the
                                       model and with the record of the
                                       reader. The checks before the tunes
                                       are left out. The run prints what
                                       its rows covered. A tune that fails
                                       is written to a folder, whose path
                                       the run prints
       test_ymxr.py -seedS             with -generated: the tunes from tune
                                       S on, 0 unless S sets it. Tune I of
                                       the run is tune S + I
       test_ymxr.py -xpatch            the real-ST program of 68k/test/st
                                       under Hatari: the line of each case
                                       in the XPATCH.TXT that it writes,
                                       against the table in its README.md

The fixtures under ym/test were chosen for the shapes that a tune can have,
one of each. -corpus reads tunes that were not chosen for the player. After
a failure the run goes on with the next tune, so it reports every tune that
fails.

The player reads a bound tune (doc/BINARIES.md 1), so each tune file is
bound with bin/ymxr-bind first. The rig also checks that a tune file of
another version is rejected by the binder and by the reader, and that the
player rejects a bound tune of another version.

Unicorn does not raise interrupts, so the timers are modelled here, and the
rig runs every tick at the time that the model computes. It also runs two
ticks that do not come from the timers: one of a timer that no row has
started (SPEC.md 5.2.1), and one inside a frame, at each point where
SPEC.md 4.2.1 allows a tick (inside).

Under Hatari the MFP makes the ticks. The tune goes into an SNDH file and a
program with bin/ymxr-sndh and bin/ymxr-prg (BINARIES.md 3 and 4). The
program claims the machine and plays the tune from the VBL, which has the
rate of the tune, 50 Hz. So -hatari needs tunes at 50 Hz. The rig reads the
trace of all writes to the chip against the same model. It divides the
trace into frames at the VBL, and counts the ticks against the rates that
the trace shows for the timers.

A run writes its files into a temporary folder. If the run passes, the
folder is removed. If it fails, the folder is kept, and its path is
printed. A tune of -generated that fails is also copied to
GENERATED_FOLDER.

The rig needs:

- rmac (RMAC, or on the path)
- dtx-write of DTX (DTX_WRITE, or on the path), to read a table back, and
  to pack it again with a row that the rig has changed
- unicorn (pip install unicorn)
- the converter, the binder, the maker of multi files, and the two tools
  for SNDH files and programs, under bin/
- the rig of DTX, at DTX_REPO/68k/test/emu, to count cycles, if it is found
- hatari (HATARI) with a TOS image (TOS), to play a tune on a real MFP and
  to run the real-ST program with -xpatch

If YMXR_CACHE is set, that folder keeps the output of each tool and each
assembly for later runs, under a hash of the inputs.
"""
import collections
import copy
import ctypes
import fcntl
import hashlib
import io
import itertools
import json, os
import pickle
from collections import Counter
import random
import re
import shutil
import struct
import subprocess
import sys
import tempfile
import threading
import time
import warnings

from unicorn import (Uc, UcError, UC_ARCH_M68K, UC_MODE_BIG_ENDIAN,
                     UC_HOOK_MEM_WRITE, UC_HOOK_MEM_READ, UC_HOOK_CODE, UC_MEM_WRITE,
                     UC_HOOK_INTR, UC_HOOK_BLOCK, UC_ERR_EXCEPTION)
from unicorn.unicorn_py3.unicorn import uclib
from unicorn.m68k_const import (UC_CPU_M68K_M68000, UC_M68K_REG_D0,
                                UC_M68K_REG_D1, UC_M68K_REG_D2, UC_M68K_REG_D3,
                                UC_M68K_REG_D4,
                                UC_M68K_REG_D5, UC_M68K_REG_D6, UC_M68K_REG_D7,
                                UC_M68K_REG_A0, UC_M68K_REG_A1, UC_M68K_REG_A2,
                                UC_M68K_REG_A3, UC_M68K_REG_A4, UC_M68K_REG_A5,
                                UC_M68K_REG_A6, UC_M68K_REG_A7,
                                UC_M68K_REG_PC, UC_M68K_REG_SR)

def spawned(argv, **kw):
    """Runs a command as subprocess.run does, but so that Python starts the
    child with posix_spawn. CPython needs three things for that: close_fds
    is false, the executable has a path, and there is no working directory.
    Otherwise CPython forks on macOS. A fork of this process needs about
    0.3 s, because it maps the memory of the emulator, and a run of the rig
    starts about 200 children. Python opens every descriptor as
    non-inheritable (PEP 446), so the child has the same descriptors with
    close_fds=False as with close_fds=True."""
    if kw.get("cwd") is None:
        kw.setdefault("close_fds", False)
        if not os.path.dirname(argv[0]):
            argv = [shutil.which(argv[0]) or argv[0]] + list(argv[1:])
    return subprocess.run(argv, **kw)


# The folder that keeps the output of tools and assemblies for later runs
# (YMXR_CACHE). The name of each file is a hash of the inputs. Without it, a
# run executes every tool.
CACHE = os.environ.get("YMXR_CACHE")
# for each tool, the hash of the sources that it depends on (tools_of)
_TOOLS = {}


def files_of(root, names, suffix=""):
    """A hash of files under root: their paths and their bytes. A name can be
    a file or a folder with everything in it. With suffix only the files in
    the folders that end in it are used."""
    h = hashlib.sha256()
    for name in names:
        top = os.path.join(root, name)
        found = [top] if os.path.isfile(top) else sorted(
            os.path.join(folder, f) for folder, _, files in os.walk(top)
            for f in files if f.endswith(suffix))
        for at in found:
            h.update(os.path.relpath(at, root).encode() + b"\0")
            with open(at, "rb") as f:
                h.update(hashlib.sha256(f.read()).digest())
    return h.hexdigest()


def tools_of(tool):
    """A hash of everything that the output of a tool depends on besides its
    input, or None for a tool that is always run. For a tool under bin/
    these are its script and the sources from which bin/run builds the
    tools. For dtx-write they are the same files of DTX (bin/dtx-run), and
    for rmac it is the executable."""
    if tool not in _TOOLS:
        _TOOLS[tool] = None
        if os.path.dirname(tool) == os.path.join(ROOT, "bin"):
            _TOOLS[tool] = files_of(ROOT, ["bin", "src/main/java", "go/help", "pom.xml"]) \
                + files_of(ROOT, ["68k"], ".S")
        elif tool in (DTX_WRITE, RMAC):
            at = shutil.which(tool)
            if at and tool == RMAC:
                _TOOLS[tool] = files_of(os.path.dirname(os.path.realpath(at)),
                                        [os.path.basename(os.path.realpath(at))])
            elif at:
                root = os.path.dirname(os.path.dirname(os.path.realpath(at)))
                if os.path.isdir(os.path.join(root, "src", "main", "java")):
                    _TOOLS[tool] = files_of(root, ["bin", "src/main/java"]) \
                        + files_of(root, ["68k"], ".S")
    return _TOOLS[tool]


def kept(kind, inputs, make):
    """The result of make(), kept in CACHE. The file is in the folder kind,
    under a hash of inputs, a tuple of strings, bytes and numbers. If the
    file is there, it is read. Otherwise make is called, and its result is
    written unless it is None. If several runs need the same result at the
    same time, one of them calls make, and the others wait and read the
    file. Without CACHE this is just make()."""
    if not CACHE:
        return make()
    at = os.path.join(CACHE, kind, hashlib.sha256(pickle.dumps(inputs)).hexdigest())

    def read():
        try:
            with open(at, "rb") as f:
                return pickle.load(f)
        except (OSError, EOFError, pickle.UnpicklingError):
            return None
    value = read()
    if value is not None:
        return value
    os.makedirs(os.path.dirname(at), exist_ok=True)
    with open(at + ".lock", "wb") as lock:
        # the system releases the lock when the file is closed or the process
        # ends
        fcntl.flock(lock, fcntl.LOCK_EX)
        value = read()
        if value is None:
            value = make()
            if value is not None:
                part = "%s.%d" % (at, os.getpid())
                with open(part, "wb") as f:
                    pickle.dump(value, f)
                os.replace(part, at)
    return value


def ran(argv, data=b"", reads=()):
    """Runs a command with data on its standard input, and returns
    (returncode, stdout, stderr). A tool always writes the same output for
    the same input, so the result is kept in CACHE if the tool returns 0
    and tools_of has a hash for it. reads has the names of the files that
    the tool reads, which are part of the input."""
    done = []

    def run():
        r = spawned(argv, input=data, capture_output=True)
        done.append((r.returncode, r.stdout, r.stderr))
        return done[0] if r.returncode == 0 else None
    tools = tools_of(argv[0])
    if tools is None:
        run()
        return done[0]
    contents = tuple(open(at, "rb").read() for at in reads)
    return kept("tool", (tools, tuple(argv), data, contents), run) or done[0]


# The number of processes for the checks and the tunes, which -jN sets
# (in_parts)
JOBS = 1


def in_parts(run, items, work, order=None):
    """Yields run(item, work) for each of the items, in their order. If JOBS
    is 1, an item runs when the loop over the results reaches it. Otherwise
    that many forked processes run the items, each in a separate folder
    under work. The result of an item and the lines that it prints come
    back in a file. When the loop reaches the item, the lines are printed,
    and an exception of the item is raised, so the output is the same as
    from one process. INIT_COPIES and START_COSTS also get what the item
    has added to them. order is a list of the numbers of the items, in the
    order in which the processes start."""
    if JOBS < 2 or len(items) < 2:
        for item in items:
            yield run(item, work)
        return
    sys.stdout.flush()
    sys.stderr.flush()
    running, ended, left = {}, {}, list(order or range(len(items)))
    try:
        for n in range(len(items)):
            while n not in ended:
                if left and len(running) < JOBS:
                    one = left.pop(0)
                    at = os.path.join(work, "part%d" % one)
                    running[forked(run, items[one], at)] = one
                    continue
                pid, status = os.wait()
                if pid in running:
                    ended[running.pop(pid)] = status
            at = os.path.join(work, "part%d" % n)
            try:
                with open(os.path.join(at, "result"), "rb") as f:
                    (how, value), printed, copies, costs = pickle.load(f)
            except OSError:
                raise AssertionError("item %d of -j ended with status %d" % (n, ended[n]))
            shutil.rmtree(at, ignore_errors=True)
            add(INIT_COPIES, copies)
            add(START_COSTS, costs)
            sys.stdout.write(printed)
            if how == "raised":
                raise value
            yield value
    finally:
        for pid in running:
            os.kill(pid, 15)
            os.waitpid(pid, 0)


def add(counts, more):
    """Adds the sets in more to those in counts, both by key. A value can also
    be a dictionary of the same form."""
    for key, value in more.items():
        if isinstance(value, dict):
            add(counts.setdefault(key, {}), value)
        else:
            counts.setdefault(key, set()).update(value)


def forked(run, item, at):
    """Starts a forked process that runs run(item, at) in a new folder at, and
    returns its process id. The process writes the file at/result, with
    ("returned", the result) or ("raised", the exception), the lines that
    it printed, INIT_COPIES and START_COSTS (in_parts)."""
    os.mkdir(at)
    with warnings.catch_warnings():
        # the thread of the watchdog is there if a machine has run
        warnings.simplefilter("ignore", DeprecationWarning)
        pid = os.fork()
    if pid:
        return pid
    status = 1
    try:
        sys.stdout = io.StringIO()
        try:
            out = ("returned", run(item, at))
        except BaseException as raised:
            out = ("raised", raised)
        data = io.BytesIO()
        try:
            Parted(data).dump((out, sys.stdout.getvalue(), INIT_COPIES, START_COSTS))
        except Exception as bad:
            data = io.BytesIO()
            pickle.dump((("raised", AssertionError("-j: %r" % bad)), sys.stdout.getvalue(),
                         {}, {}), data)
        with open(os.path.join(at, "result"), "wb") as f:
            f.write(data.getvalue())
        WATCHDOG.report()
        status = 0
    finally:
        os._exit(status)


class Parted(pickle.Pickler):
    """Writes the result of an item to a file, for -j. Of a model it only
    writes the counts that TickModel.summary reads (Counts). For an error
    of Unicorn it adds the code, which is not in the arguments of the
    exception."""

    def reducer_override(self, obj):
        if isinstance(obj, TickModel):
            return Counts, ({name: getattr(obj, name) for name in Counts.NAMES},)
        if isinstance(obj, UcError):
            return UcError, (obj.errno,) + obj.args
        return NotImplemented


class Counts:
    """The counts of a model in another process, which TickModel.summary adds
    up (in_parts)."""
    NAMES = ("followed", "refollowed", "counted", "halted", "selects", "resolved", "gaps",
             "later", "reads", "wrong", "deferred", "performed", "read_later", "ended_unread",
             "rowed", "zero", "rowed_timed", "same")

    def __init__(self, counts):
        self.__dict__.update(counts)



# The tools that a run starts are short, and with only the C1 compiler of the
# JVM they need about half the time (bin/run).
os.environ.setdefault("YMXR_JVM_FLAGS", "-XX:TieredStopAtLevel=1")

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.normpath(os.path.join(HERE, "..", "..", ".."))
RMAC = os.environ.get("RMAC", "rmac")
DTX_WRITE = os.environ.get("DTX_WRITE", "dtx-write")
DTX_REPO = os.environ.get("DTX_REPO", os.path.join(ROOT, "..", "DTX"))
HATARI = os.environ.get("HATARI", "hatari")
TOS = os.environ.get("TOS", os.path.expanduser("~/hatari-2.6.1_macos/tos-2.06.rom"))
# The options for every run of Hatari. With fast boot, TOS 2.06 skips its test
# of the 4 MB of memory. Without it, that test can last longer than the VBLs
# that a run waits for the program to start. Both floppy drives are off, so
# TOS does not look for a disk. Hatari quits without a question, and shows a
# dialog only for a fatal message, the lowest level that it knows. If
# SDL_VIDEODRIVER and SDL_AUDIODRIVER are not set, a run has no window and no
# sound, by the dummy drivers of SDL. Its input is closed, and a time limit
# ends a run that waits for a dialog.
HATARI_FLAGS = ["--fast-boot", "on", "--drive-a", "off", "--drive-b", "off",
                "--confirm-quit", "off", "--alert-level", "fatal"]
HATARI_ENV = dict(os.environ)
HATARI_ENV.setdefault("SDL_VIDEODRIVER", "dummy")
HATARI_ENV.setdefault("SDL_AUDIODRIVER", "dummy")
# How many rows the program plays before it stops (bin/ymxr-prg -r).
STUB_FRAMES = 2000

# -masked compares the longest time at an interrupt mask of 6 or 7 in a frame
# on both players. The frame fails if that time is more than this many cycles
# longer on the buffered player.
MASKED_SLACK = 64

# How many frames -stub plays from each clock. It compares the rows, not the
# whole tune.
STUB_CLOCKS = 600
# The versions of a tune file that a reader accepts (SPEC.md 3.3.5). A writer
# uses the lowest version that can encode the tune:
#
#   16  a claim list or a bar column
#   15  a row has a sync length above 1
#   13  a row syncs a voice
#   12  a row starts copy from frame
#   11  a row cuts a source
#   10  a row maps a value
#   9   any other tune
#
# A reader also accepts three versions that a writer no longer uses. In 14,
# bit 4 of a coarse column is a sync length of 2. 8 is read as 9, and in 7 bit
# 3 of the control column is 0. The binder writes the versions from 12 on in
# the layout of 9, 10 or 11 (BINARIES.md 1).
TUNE_VERSIONS = (16, 15, 14, 13, 12, 11, 10, 9, 8, 7)
WRITTEN = 9
MAPPED = 10
CUT = 11
COPY = 12
SYNC = 13
EVEN = 14
LENGTH = 15
CLAIM = 16
# The first target for a sync, syncToneA (SPEC.md 2.1).
SYNC_TARGET = 25

# Bit 31 of a source's entry in the index: the values of this source fill
# their bytes, so the player counts its rows (SPEC.md 3.1).
COUNTED = 1 << 31


def bound_versions(symbols):
    """The versions of a bound tune that this player accepts: 7 to 11 with the
    lookup, and 7 to 9 without it (BINARIES.md 1.5; YMXR_MAP).
    """
    return (7, 8, 9, 10, 11) if "ymxr_look" in symbols else (7, 8, 9)


# The background colour, which the raster monitor changes in a tick.
PALETTE = 0xFFFF8240

# The memory map: the player, the tune, the workspace, a stack, and an address
# to which a call returns. The tune is two bytes after a multiple of 4, to
# test that its fields need not be on one. The workspace is on a multiple of
# 4.
CODE = 0x1000
# The address of the tune. It must be within reach of a signed word from the
# handlers, as in an SNDH file and a program (doc/BINARIES.md 2, 3). The size
# of the player depends on the deferred start and the lookup, so placed
# computes the address for each Machine. One address for all players could be
# out of reach for a smaller one.
FILE = None


def placed(length):
    """The address of the tune after a player of `length` bytes at CODE: two
    bytes after the next multiple of 256, so that no field can rely on a
    multiple of 4. With -abs the ticks read an absolute address and reach
    any offset. The tune is then 32,768 bytes further, which a displacement
    cannot reach."""
    end = CODE + length + (0 if PCREL else 0x8000)
    return ((end + 0xFF) & ~0xFF) + 2


# The sizes for the page area: 256 bytes for each page, and 255 bytes because
# the pages of each effect begin at an offset modulo 256 (BINARIES.md 3.1,
# 5.6). LIST_TAG begins the list of pages.
PAGE_BYTES = 256
PAGE_SPAN = 255
LIST_TAG = b"YP"


def list_of(tune_bytes):
    """The number of transformations in a bound tune, and the entries in its
    list of pages, each (effect, form, transformation). It returns None for
    a tune without a transformation block, and None for the entries if
    there is no list after the block (BINARIES.md 1.1)."""
    if tune_bytes[:4] != b"YMXB" or struct.unpack(">H", tune_bytes[4:6])[0] < MAPPED:
        return None
    block = struct.unpack(">i", tune_bytes[24:28])[0]
    if block <= 0:
        return None
    count = struct.unpack(">H", tune_bytes[block:block + 2])[0]
    last = block + 2 + 4 * count
    for n in range(count):
        at = block + long_at(tune_bytes, block + 2 + 4 * n)
        last = max(last, at + 2 + struct.unpack(">H", tune_bytes[at:at + 2])[0])
    if tune_bytes[last:last + 2] != LIST_TAG:
        return count, None
    return count, [tuple(tune_bytes[last + 3 + 3 * k:last + 6 + 3 * k])
                   for k in range(tune_bytes[last + 2])]


def plan_of(count, entries, reach, fallback):
    """How many pages init fills, k, and the size of the page area, by the
    rule in BINARIES.md 5.6. The area has QT + 255 + 256 X bytes and must
    fit in reach. X counts the first k pages, and the fallback pages of
    each effect that has an entry after these. It returns None if not even
    the fallback pages fit."""
    if not entries:
        return 0, 0
    tables = len({(e, f) for e, f, _ in entries}) * count + PAGE_SPAN
    most = (reach - tables) // PAGE_BYTES
    last = {e: j + 1 for j, (e, _, _) in enumerate(entries)}
    k, dropped = len(entries), 0
    while k + fallback * dropped > most:
        k -= 1
        if k < 0:
            return None
        dropped = sum(1 for one in last.values() if one > k)
    return k, tables + PAGE_BYTES * (k + fallback * dropped)


def reach_of(symbols, area):
    """How many bytes after the start of an area the first handler can reach.
    The first handler is at ymxr_handlers (BINARIES.md 5.6)."""
    return 32767 - (area - (CODE + symbols["ymxr_handlers"]))


def fallback_of(symbols):
    """The number of fallback pages for an effect, two for each bank of
    handlers."""
    return 4 if "ymxr_bank1" in symbols else 2


def area_of(tune_bytes, symbols, area=None, reach=None):
    """The size of the page area that a bound tune needs on a player with the
    lookup. The area begins at area, or it must fit in reach bytes. It
    returns 0 for a player without the lookup or a tune without pages, and
    None if the area does not fit."""
    listed = list_of(tune_bytes)
    if "ymxr_look" not in symbols or not listed or not listed[1]:
        return 0
    if reach is None:
        reach = reach_of(symbols, area)
    plan = plan_of(listed[0], listed[1], reach, fallback_of(symbols))
    return plan and plan[1]


def page_at(symbols, area, tune, effect, form, run, reach):
    """The address at which init puts the page for a transformation (run) in a
    form on an effect (68k/player/lookup_prefill.S, ymxr_prefill). The area
    begins with the tables. After these are the pages of each effect, and
    its fallback pages if it has any, at the offset of the effect modulo
    256, in the order of these offsets. For a page that init leaves out,
    the result is the list of fallback pages of the effect."""
    entries = tune.pages
    count = len(tune.transformations)
    fallback = fallback_of(symbols)
    k = plan_of(count, entries, reach, fallback)[0]
    base = area + count * len({(e, f) for e, f, _ in entries})
    ref = [CODE + symbols["ymxr_ref%d" % e] for e in range(4)]
    off = [(ref[e] - base) & 0xFF for e in range(4)]
    placed = [sum(1 for e_, _, _ in entries[:k] if e_ == e) for e in range(4)]
    falls = [any(e_ == e for e_, _, _ in entries[k:]) for e in range(4)]
    size = [placed[e] + (fallback if falls[e] else 0) for e in range(4)]
    region = base + off[effect] + 256 * sum(size[f] for f in range(4) if off[f] < off[effect])
    mine = [p for p in entries[:k] if p[0] == effect]
    if (effect, form, run) in mine:
        return region + 256 * mine.index((effect, form, run))
    return [region + 256 * (placed[effect] + n) for n in range(fallback if falls[effect] else 0)]


WORK = 0x40000
STACK = 0x80000
DONE = 0x90000
PSG = 0xFFFF8800
MFP = 0xFFFFFA00

MFP_CLOCK = 2457600
# The clock of the ST's CPU in Hz, in which a trace counts. Hatari divides its
# PAL master clock of 32,084,988 Hz by 4 (src/clocks_timings.c).
CPU_CLOCK = 8021247.0
# MFP cycles for each cycle of the 68000.
MFP_PER_CPU = MFP_CLOCK / CPU_CLOCK
PRESCALER = [0, 4, 10, 16, 50, 64, 100, 200]
# A vector that the cores do not use, through which -advance runs an
# installer (advance_tune).
SPARE = 0x3FC
# The timer of each effect (SPEC.md 2.3): the control register and its shift
# in a shared register, the data register, the enable register and its bit,
# and the vector.
TIMER = [dict(ctrl=0xFFFFFA19, shift=0, data=0xFFFFFA1F, ier=0xFFFFFA07, bit=5, vector=0x134),
         dict(ctrl=0xFFFFFA1D, shift=0, data=0xFFFFFA25, ier=0xFFFFFA09, bit=4, vector=0x110),
         dict(ctrl=0xFFFFFA1B, shift=0, data=0xFFFFFA21, ier=0xFFFFFA07, bit=0, vector=0x120),
         dict(ctrl=0xFFFFFA1D, shift=4, data=0xFFFFFA23, ier=0xFFFFFA09, bit=5, vector=0x114)]
# The effects that use each of these registers, in the order of the effects.
# From this the trace of the MFP tells which effect a frame has reached.
# Timers C and D share a control register, so that one has two effects.
OWNS = {reg: [i for i in range(4) if reg in (TIMER[i]["ctrl"], TIMER[i]["data"])]
        for t in TIMER for reg in (t["ctrl"], t["data"])}
C = 30
EFFECT = 14
# The bits that each register keeps of a byte (SPEC.md 4). The player writes
# the whole byte of the column, with its set bit and other flags, and the chip
# ignores the rest.
FITS = [0xFF, 0x0F, 0xFF, 0x0F, 0xFF, 0x0F, 0x1F, 0xFF, 0x1F, 0x1F, 0x1F, 0xFF, 0xFF, 0x0F]


# The writes of YMXR_stop to the chip: the volumes of the three voices to 0,
# then every register to 0, then the mixer with all channels off. A row only
# writes the registers that it sets. Without this, a tune could play with a
# value that the tune before it had left (68k/player/stop.S, YMXR_stop).
HUSHED = ([(8, 0), (9, 0), (10, 0)] + [(r, 0) for r in range(13, -1, -1)]
          + [(7, 0xFF)])

def masked(writes):
    return [(reg, value & FITS[reg]) for reg, value in writes]


# The cycles for an interrupt entry, 44, and for an rte, 20, from the 68000
# manual. The cycle counter here does not include them. The 160 cycles of a
# tick in performance.md are its 96 and these.
ENTRY = 64

PERF = "-perf" in sys.argv
LEAN = "-lean" in sys.argv
# With -defer every tune plays on the player with the deferred start
# (YMXR_DEFER=1). Without it, check only uses that player for a tune whose
# effects byte has bit 4 set.
DEFER = "-defer" in sys.argv

# The row in the table of performance.md for each kind of tick (tick_read).
TICK_ROW = {"on": "a row written, the place stepped",
            "loop": "the marker, the place to row `RR`",
            "stop": "the marker, the timer stopped",
            "square": "a square's two rows, no place stepped",
            "one": "a source of one row, no place stepped"}
# A kind of tick that ends in HIGHEST is for the highest effect of the tune.
# Its ticks do not have the instruction that lowers the interrupt level, of
# LOWERS cycles (68k/player/init.S, ymxr_tail). A lean tick never has it. Only
# a tick that writes a row can have it, and not one that ends a pass. The last
# word of its kind is then one of these.
HIGHEST = " highest"
LOWERS = 0 if LEAN else 16
WRITING = ("on", "move", "square", "one")
# The values of the equates of the player for these switches, with which its
# source is assembled (equate).
DEFINED = {"YMXR_PERF": 1 if PERF else 0,
           "YMXR_NEST": 0 if LEAN else 1, "YMXR_AEOI": 1 if LEAN else 0}

# With -map every tune plays on the player with the lookup (YMXR_MAP=1).
# Without it, check only uses that player for a tune that needs it (needs).
MAP = "-map" in sys.argv
# With -cb every tune plays on the player with callbacks (YMXR_CALLBACKS=1),
# and on its SNDH twins (BINARIES.md 2.11).
CB = "-cb" in sys.argv
CB_ON = "-dYMXR_CALLBACKS=1"
# With -loops every tune plays on the player that uses the short loops
# (YMXR_LOOPS=1), for all four effects. A link of the SNDH core uses them for
# the effects that gain from them (doc/LINKER.md). The complete core has their
# code and does not use it (YMXR_LOOPS=2). A player that defers starts or has
# the ring does not have them.
LOOPS = "-loops" in sys.argv
LOOPS_ON = "-dYMXR_LOOPS=1"
LOOPS_IN = "-dYMXR_LOOPS=2"
# With -linked each tune plays on the player that ymxr-sndh links for it
# (doc/LINKER.md), and the other checks of the run are left out.
LINKED = "-linked" in sys.argv
# With -kdefer both cores of a buffered check get ymxr_k_defer as the linker
# writes it, with a bit for each effect whose rows defer a start
# (doc/LINKER.md). The assembled core has the bit of every effect.
KDEFER = "-kdefer" in sys.argv
# With -heads every machine gets the three constants that tell init what the
# head of each effect has to test, as the linker writes them (with_heads). The
# assembled core has the bit of every effect, and so the complete head.
SHORT_HEADS = "-heads" in sys.argv
# With -passcost each tick of -ticked is counted on both cores with the
# deferred start, by the path that ends a pass and by whether the effect
# counts its passes (pass_read).
PASS_COST = "-passcost" in sys.argv
# -lazy and -restore[G] add claims for the implicit timers of each tune that
# the rig binds, with ymxr-bind and ymxr-sndh (doc/claims.md 4.3).
FILLS = [a for a in sys.argv[1:] if a == "-lazy" or a.startswith("-restore")]

# The switches for this run, and the players that were assembled. check adds
# YMXR_DEFER or YMXR_MAP for a tune that needs it (needs).
DEFINES = []
DEFER_ON = "-dYMXR_DEFER=1"
MAP_ON = "-dYMXR_MAP=1"
_BUILT = {}


def build(defines, source="YMXR.S"):
    """The bytes and the symbols of a source that is assembled with these
    switches. Each combination is assembled once in a run. The switch for the
    short loops is left out with one that excludes it."""
    if DEFER_ON in defines or BUF_ON in defines:
        defines = [d for d in defines if d not in (LOOPS_ON, LOOPS_IN)]
    key = (source, tuple(sorted(set(defines))))
    if key not in _BUILT:
        _BUILT[key] = assemble(source, key[1])
    return _BUILT[key]


def switched(defines, defer=False, lookup=False):
    """Adds the switches for the deferred start and the lookup if they are
    needed. Switches that are already there are kept.
    """
    out = [d for d in defines if d not in (DEFER_ON, MAP_ON)]
    if defer or DEFER_ON in defines:
        out.append(DEFER_ON)
    if lookup or MAP_ON in defines:
        out.append(MAP_ON)
    return out


def deferring(defines):
    """The bytes and the symbols of the player with these switches and the
    deferred start (YMXR_DEFER=1)."""
    return build(switched(defines, defer=True))


def needs(effects):
    """Whether a tune needs the deferred start, and whether it needs the
    lookup, from its effects byte. Bit 4 is for deferred starts. Bits 5 to
    7 are for mappings, cuts and copy from frame, which all need the core
    with the lookup (BINARIES.md 2.1).
    """
    return bool(effects & 0x10), bool(effects & 0xE0)


def layout_of(effects):
    """The version in which the binder writes a tune file of version 12 or
    higher: 11 if a row cuts a source, 10 if a row maps a value, and
    otherwise 9 (BINARIES.md 1.2)."""
    return CUT if effects & 0x40 else MAPPED if effects & 0x20 else WRITTEN


# A number of cycles in the documents is correct if it is within this fraction
# of what the rig counts (tools.md 17.1). Sizes, words, and the numbers of
# frames, ticks and pages must be exactly the same, and are compared without
# near.
CYCLES_WITHIN = 0.05


def near(said, counted):
    """Whether a number of cycles in a document agrees with the count of the
    rig, within CYCLES_WITHIN. Tuples and lists are compared number by
    number. In a text the numbers are compared, and the rest must be the
    same. A set of counts must have only one count in it."""
    if isinstance(counted, set):
        return len(counted) == 1 and near(said, next(iter(counted)))
    if isinstance(said, (tuple, list)) or isinstance(counted, (tuple, list)):
        return (isinstance(said, (tuple, list)) and isinstance(counted, (tuple, list))
                and len(said) == len(counted)
                and all(near(a, b) for a, b in zip(said, counted)))
    if isinstance(said, (int, float)) and isinstance(counted, (int, float)):
        return abs(said - counted) <= CYCLES_WITHIN * abs(counted)
    if not isinstance(said, str) or not isinstance(counted, str):
        return said == counted
    figure = r"\d[\d,]*"
    if re.sub(figure, "#", said) != re.sub(figure, "#", counted):
        return False
    return near([int(f.replace(",", "")) for f in re.findall(figure, said)],
                [int(f.replace(",", "")) for f in re.findall(figure, counted)])


def read_doc(name="performance"):
    with open(os.path.join(ROOT, "doc", name + ".md"), encoding="utf-8") as f:
        return f.read()


def table_rows(text, header, second=None):
    """The rows of the table whose first column has this heading, and whose
    second column has the heading second, if that is there."""
    width = 0
    lines = iter(text.splitlines())
    for line in lines:
        line = line.strip()
        if not (line.startswith("|") and line.endswith("|")):
            width = 0
            continue
        cells = tuple(cell.strip() for cell in line[1:-1].split("|"))
        if width:
            assert len(cells) == width, "wrong column count in " + line
            yield cells
        elif cells[0] == header and (second is None or cells[1:2] == (second,)):
            separator = next(lines, "").strip()
            if re.fullmatch(r"\|(?:\s*:?-+:?\s*\|)+", separator):
                width = len(cells)
                assert separator.count("|") == width + 1, "wrong separator width in " + line


def doc_row(text, header, label):
    rows = [r[1:] for r in table_rows(text, header) if r[0] == label]
    assert len(rows) == 1, "%s / %s has %d rows" % (header, label, len(rows))
    return rows[0]


def numbers(text, header, label):
    return tuple(int(cell.replace(",", "")) for cell in doc_row(text, header, label))


def compare_row(stale, text, header, label, *expected, cycles=None):
    """Compares a row of a table with what was measured, and adds it to stale
    if it differs. cycles has the numbers of the columns that are cycles,
    for which near is used. Without it that is so for all columns."""
    actual = doc_row(text, header, label)
    def matches(i, cell, value):
        if cycles is None or i in cycles:
            return near(cell, str(value))
        if isinstance(value, int):
            return cell.replace(",", "") == str(value)
        return cell == str(value)
    if len(actual) != len(expected) or not all(
            matches(i, cell, value) for i, (cell, value) in enumerate(zip(actual, expected))):
        stale.append("%s / %s lists %s, measured %s" % (header, label, actual, expected))


_SOURCE = {}


def player_source(name="YMXR.S"):
    """The source of the player as rmac reads it, with each .include line
    replaced by the lines of that file under 68k/. It is read once in a
    run."""
    if name not in _SOURCE:
        lines = []
        for line in open(os.path.join(ROOT, "68k", name)):
            m = re.match(r'\s+\.include\s+"([^"]+)"', line)
            lines.append(player_source(m.group(1)) if m else line)
        _SOURCE[name] = "".join(lines)
    return _SOURCE[name]


def equate(name, symbols=None):
    """The value of an equate in the source of the player, so that the rig
    uses the same values. Other equates in it are looked up as well. A name
    that the assembly defines has the value from there. Offsets in a tick
    are calculated from the labels of its handler, so for these the symbols
    of the assembly are needed."""
    if name in DEFINED:
        return DEFINED[name]
    if symbols and name in symbols:
        return symbols[name]
    m = re.search(r"^%s\s+equ\s+([-$\w+*]+)" % name, player_source(), re.M)
    assert m, name + " is not an equate of the player's source"
    whole = 0
    for signed in re.finditer(r"([+-]?)([$\w*]+)", m.group(1)):
        product = 1
        for factor in signed.group(2).split("*"):
            if factor.startswith("$"):
                product *= int(factor[1:], 16)
            elif factor.isdigit():
                product *= int(factor)
            else:
                product *= equate(factor, symbols)
        whole += -product if signed.group(1) == "-" else product
    return whole


# PCREL tells how the handlers read a row. Normally this is a displacement
# from the instruction that reads it, and the rig reads the place in the same
# way. -abs assembles the player that uses an absolute address, and sets this
# to False.
#
# The names below are the offsets of the operands in the tick handlers: the
# register that the handler selects, and the place that it reads. For a square
# it is the register and the row, and for a source of one row it is the
# register and the value. main sets them after the player is assembled, since
# they are calculated from the labels.
PCREL = True

TICK_SEL = TICK_PTR = SQ_SEL = SQ_VAL = ONE_SEL = ONE_VAL = 0
TICKC_SEL = TICKC_PTR = 0
TWC_SEL1 = TWC_PTR1 = 0
TW_SEL1 = TW_PTR1 = (0, 0)

# For each target the registers that it writes, each with the column in the
# row, in the order in which a tick writes them (SPEC.md 2.1). The column with
# the marker is the last one. The move that writes it then leaves the marker
# in N, where the handler tests it (3.2.1).
TARGETS = {n: [(n, 0)] for n in range(14)}
TARGETS.update({14: [(0, 0), (1, 1)], 15: [(2, 0), (3, 1)], 16: [(4, 0), (5, 1)],
                17: [(0, 0), (8, 2), (1, 1)], 18: [(2, 0), (9, 2), (3, 1)],
                19: [(4, 0), (10, 2), (5, 1)],
                20: [(11, 0), (12, 1)], 21: [(11, 0), (12, 1), (13, 2)],
                22: [(8, 1), (6, 0)], 23: [(9, 1), (6, 0)], 24: [(10, 1), (6, 0)],
                25: [(0, 0), (1, 1)], 26: [(2, 0), (3, 1)], 27: [(4, 0), (5, 1)]})

# For each target the column that a mapping can change, which has the last
# value of the target. For setRn it is the only value, for setToneX the coarse
# nibble, for a target of voice or noise the volume, for setEnvelope the high
# byte, and for setBuzzer the shape (SPEC.md 1.10.1, 2.1).
LAST_VALUE = {n: 0 for n in range(14)}
LAST_VALUE.update({14: 1, 15: 1, 16: 1, 17: 2, 18: 2, 19: 2, 20: 1, 21: 2,
                   22: 1, 23: 1, 24: 1, 25: 1, 26: 1, 27: 1})


def assemble(source="YMXR.S", defines=(), sources=None):
    """The bytes and the symbols of a source under 68k/, or under the folder
    sources: the player, or the SNDH core, which includes the player. The
    result is kept in the cache if there is one."""
    sources = sources or os.path.join(ROOT, "68k")
    tools = tools_of(RMAC)
    if tools is not None:
        def make():
            code, symbols = assembled(source, defines, sources)
            return code, dict(symbols), sorted(symbols.text)
        code, named, text = kept("assembly", (tools, files_of(sources, ["."], ".S"), source,
                                              tuple(defines)), make)
        symbols = Symbols(named)
        symbols.text = frozenset(text)
        return code, symbols
    return assembled(source, defines, sources)


def assembled(source, defines, sources):
    """The same as assemble, without the cache: runs rmac. It writes an
    object file, which has the bytes of the code and the symbols. A listing
    also has the symbols, but is forty times the work for rmac."""
    out = os.path.join(tempfile.mkdtemp(), "code.o")
    r = spawned([RMAC, "-m68000", "-fb", "-i" + sources]
                       + list(defines) + ["-o", out, os.path.join(sources, source)],
                       capture_output=True)
    assert r.returncode == 0, r.stdout.decode() + r.stderr.decode()
    return object_file(open(out, "rb").read())


def object_file(file):
    """The code and the symbols of an object file. The format is a.out with
    big-endian numbers: a header of 32 bytes, the text, the data, the
    relocations of both, the symbols and their names. A symbol has 12 bytes:
    the offset of its name, its type, and its value at 8. Bit 0 of the type
    is set if other files can use the symbol. Without that bit, the type of
    a label of the text section is 4, and that of an equate is 2. Of the
    local labels with the same name the first one is kept."""
    text, data, _, size, _, moved, moved_data = struct.unpack(">7I", file[4:32])
    assert not data and not moved and not moved_data, \
        "the code has a data section or an address that a loader adds to"
    at = 32 + text
    names = at + size
    symbols, labels = Symbols(), set()
    for name, kind, _, _, value in struct.iter_unpack(">IBBHI", file[at:names]):
        name = file[names + name:file.index(b"\0", names + name)].decode()
        if kind & ~1 in (2, 4):
            symbols.setdefault(name, value)
            if kind & ~1 == 4:
                labels.add(name)
    symbols.text = frozenset(labels)
    return file[32:at], symbols


class Symbols(dict):
    """The symbols of an assembly, with the value of each name. text has the
    names that are labels of the text section. These are offsets in the
    code, which change in a link (doc/LINKER.md). Every other symbol is an
    equate."""
    text = frozenset()


CORPUS = os.environ.get("YM_CORPUS",
                        os.path.expanduser("~/git/jatari/data/ym_format"))

# How many tunes -corpus reads without a number. Forty tunes need about eleven
# minutes, which is short enough to wait for.
CORPUS_TUNES = 40

# The check of what init patches reads at most this many tunes, and makes a
# set of SET_TUNES of them. It runs init for every ordered pair, so the second
# number limits that work. The first limits how many tunes are converted for
# it.
SET_READS = 24
SET_TUNES = 10

# The largest number of frames for each tune, which -frames sets. With None
# every tune is played completely.
MOST_FRAMES = None
# With -length, the length of a frame of the host in MFP cycles. The rig
# writes it in the header of the ring, and the play calls of -ticked are that
# far apart. With None the length is L0, 2,457,600 divided by the rate of the
# tune (#473, decision 11).
HOST_LENGTH = None
# With -hostc, the play calls of -ticked come as the Timer C handler of the
# program stub makes them (HostC). The header has L 0, or with -hostcl the
# length of the handler's frame, and with -hostcl200 L0. The value is None
# without -hostc, and otherwise (whether L is written, whether Timer C runs at
# 200 Hz for every rate, as with -hostc200).
HOST_C = None
# With -near, how events near the start of a frame are played (#473, decisions
# 1 and 28). The value is None, or a tuple of four:
#
# - G in MFP cycles
# - whether the calls of the odd frames come G / 2 late (-nearj)
# - whether at every second call whose test acts, the tick of the event is
#   latched (-neara)
# - whether at every second call where the tail of an arming tests the pass
#   count, the tick of that effect is latched (-neart)
#
# With -split only G in the header matters. That run has no ticks, so each
# test whose event is still to come acts at play.
NEAR = None

# The names for -only, in the order in which the checks run, after the player
# is built and before the tunes: the SNDH cores, the two sets of subtunes, and
# then the functions below.
CHECKS = ("cores", "sets", "switches", "unplaced", "deferred", "cutting", "copying", "mapped",
          "fallbacks", "rejected", "deferred_sizes", "mapped_sizes", "absolute_sizes", "halves",
          "loops",
          "voices", "widekept", "envelope", "wholebyte", "outofreach", "heads", "sizes",
          "claims", "program", "tunes")


def spread(most):
    """A sample of `most` tunes from the corpus: every Nth file by name, so
    that the tunes are not all from one composer."""
    if not os.path.isdir(CORPUS):
        raise SystemExit("no corpus at " + CORPUS + ": YM_CORPUS names it")
    # only files: the corpus has a directory whose name ends in .ym, and the
    # converter cannot read that
    every = sorted(os.path.join(CORPUS, f) for f in os.listdir(CORPUS)
                   if f.lower().endswith(".ym")
                   and os.path.isfile(os.path.join(CORPUS, f)))
    if not every:
        raise SystemExit("no .ym file under " + CORPUS)
    return every[::max(1, len(every) // most)][:most]


class AnotherFormat(Exception):
    """A dump in a format that the converter does not read. It reads YM3!,
    YM3b, YM5! and YM6! dumps, packed or not (doc/tools.md 5.1), and a
    corpus can have others. Such a file is left out of the run, and does
    not count as a tune that played wrongly."""


def convert(ym, work):
    """The bytes of a tune file, and the last report of the converter. A YM
    dump goes through the converter, and a YMXS structure as JSON through
    bin/ymxs-to-ymxr. A tune file is read as it is."""
    if ym.endswith(".ymxr"):
        return open(ym, "rb").read(), ""
    if ym.endswith(".ymxs"):
        code, out, err = ran([os.path.join(ROOT, "bin", "ymxs-to-ymxr"), "-silent", ym],
                             reads=(ym,))
        assert code == 0, err.decode()
        return out, ""
    flags = os.environ.get("YMXR_FLAGS", "").split()
    code, out, err = ran([os.path.join(ROOT, "bin", "ym-to-ymxr")] + flags,
                         open(ym, "rb").read())
    if code != 0 and "not a YM3!/YM3b/YM5!/YM6! file" in err.decode():
        raise AnotherFormat(err.decode().strip().splitlines()[-1])
    assert code == 0, err.decode()
    # The tool reports on standard error. The last line tells what it has
    # written.
    said = [line for line in err.decode().splitlines() if line.startswith("ym-to-ymxr: ")]
    return out, said[-1][len("ym-to-ymxr: "):] if said else ""


# The bound tune for each tune file, and the text of each table that was read
# back. A tool writes the same bytes for the same input, so each is run only
# once.
_BOUND = {}
_TEXT = {}


def bind(file, work):
    """The bound tune for a tune file, made with bin/ymxr-bind, or None if the
    binder rejects the file."""
    key = (file, tuple(FILLS))
    if key not in _BOUND:
        code, out, err = ran([os.path.join(ROOT, "bin", "ymxr-bind"), "-silent"] + FILLS, file)
        if code == 1 and err.startswith(b"ymxr-bind: "):
            _BOUND[key] = None
        else:
            assert code == 0, err.decode()
            _BOUND[key] = out
    return _BOUND[key]


def trace(file, work, calls):
    """The record of the Java reader for a tune file, with one entry for each
    call (SPEC.md 7), made with bin/ymxr-trace."""
    code, out, err = ran([os.path.join(ROOT, "bin", "ymxr-trace"), "-r%d" % calls, "-silent"],
                         file)
    assert code == 0, err.decode()
    return [json.loads(line) for line in out.decode().splitlines() if line]


def entry(model, writes, listed=True):
    """The entry of the reader for the frame that the model has just played:
    the writes of the row, including those that it leaves to the ticks of
    copy from frame, and the effects that the row sets."""
    w = {}
    for reg, value in masked(writes):
        # bits 7 and 6 of R7 belong to the host, so the reader reports bits 5
        # to 0
        w[str(reg)] = value & 0x3F if reg == 7 else value
    e = {}
    for i in range(4):
        fx = model.fx[i]
        if not fx["set"]:
            continue
        kept = fx["kept"]
        one = {"target": fx["target"], "source": kept["source"]}
        one["select"] = kept["select"]
        one["count"] = kept["count"]
        one["timer"] = bool(fx["bits"] & 0x40)
        one["place"] = bool(fx["bits"] & 0x20)
        one["deferred"] = bool(fx["bits"] & 0x08)
        if model.tune.written >= MAPPED:
            # the kept mapping after the row (SPEC.md 7.3)
            one["mapping"] = fx["mapping"]
        if model.tune.written >= CUT:
            # the kept cut after the row (7.3)
            one["cut"] = fx["cut"]
        e[str(i)] = one
    out = {"result": 0, "w": w}
    if model.tune.syncs:
        # the voices whose bit 5 the row sets, also if the frame leaves the
        # voice to an effect (SPEC.md 7.3)
        s = ["ABC"[v] for v in range(3) if model.playing[2 * v + 1] & 0x20]
        if s:
            out["s"] = s
    if model.tune.written == EVEN:
        # in version 14, the voices whose bit 4 the row sets, which is a sync
        # length of 2 (SPEC.md 7.3)
        even = ["ABC"[v] for v in range(3) if model.playing[2 * v + 1] & 0x10]
        if even:
            out["even"] = even
    if model.tune.lengths:
        # In version 15, and in version 16 if bit 14 of the word at 10 is set,
        # the voices with a sync length above 1. The length is bits 3 to 0 of
        # the column plus 1 (SPEC.md 1.12.2, 7.3).
        lengths = {"ABC"[v]: (model.playing[model.tune.length_at + v] & 15) + 1
                   for v in range(3)}
        lengths = {voice: n for voice, n in lengths.items() if n > 1}
        if lengths:
            out["lengths"] = lengths
    if listed and model.tune.claim_list is not None:
        # In version 16, the effects whose timers the list claims before the
        # frame, at init or at the end of the call before, and those that it
        # restores at the end of this call (SPEC.md 7.3).
        init, entries = model.tune.claim_list
        claims = [i for i in range(4) if init & 1 << i] if model.before is None \
            else sorted(i for row, i, restore in entries
                        if row == model.before and not restore)
        restores = sorted(i for row, i, restore in entries
                          if row == model.played and restore)
        if claims:
            out["claims"] = claims
        if restores:
            out["restores"] = restores
    out["e"] = e
    return out


def long_at(d, at):
    return struct.unpack(">I", d[at:at + 4])[0]


class Loaded(bytes):
    """The bytes of an SNDH file from its core on. front has the bytes of the
    front of a set, which is before the core, or b"" if there is none
    (BINARIES.md 3.5). A machine loads the front before CODE, so that every
    offset of the core is the same as without a front."""
    front = b""


def from_front(body):
    """A Loaded from the bytes of an SNDH file that begin at its core or its
    front. Bit 8 of the flags marks a front, and the word at 42 is its
    size."""
    out = Loaded(body)
    if struct.unpack(">H", body[22:24])[0] & 256:
        front = struct.unpack(">H", body[42:44])[0]
        out = Loaded(body[front:])
        out.front = bytes(body[:front])
    return out


def table_of(body):
    """The offset of the subtune table from the core, and the offset of each
    bound tune. In a file with a front the offsets in the file count from
    the front."""
    front = len(getattr(body, "front", b""))
    head = body.front if front else body
    table = long_at(head, 28) - front
    count = struct.unpack(">H", body[table:table + 2])[0]
    return table, [long_at(body, table + 2 + 4 * i) - front for i in range(count)]


def room_of(body):
    """The offset of the room from the core, or 0 if there is none
    (BINARIES.md 3.5)."""
    front = getattr(body, "front", b"")
    return long_at(front, 44) - len(front) if front and long_at(front, 44) else 0


class Tune:
    """A bound tune that is read back: the header, the rows from the table in
    its image, read with dtx-write, and the rows of the sources."""

    def __init__(self, file, work):
        assert file[:4] == b"YMXB", "not a bound tune"
        self.version = struct.unpack(">H", file[4:6])[0]
        # The version of the tune file, which the reader uses. It is that of
        # the bound tune, except for a tune file of version 12 or higher,
        # which is bound in the layout of a lower version. The rig then sets
        # this field.
        self.written = self.version
        self.rate = struct.unpack(">H", file[6:8])[0]
        self.effects = file[8]
        # whether the tune syncs a voice, versions 13 and up, and whether its
        # table has the columns for the sync length (BINARIES.md 1.2)
        self.syncs = bool(file[10] & 0x80)
        self.lengths = bool(file[10] & 0x40)
        count = file[9]
        # The number of sources with a table. Copy from frame does not have
        # one, so its number is one higher. The tune has it if bit 7 of the
        # effects byte is set (SPEC.md 3.1.7, BINARIES.md 1.2).
        self.tables = count
        self.copy = count + 1 if self.effects & 0x80 else None
        self.state = long_at(file, 12)
        self.image_at = long_at(file, 16)
        # Where the table of this tune is in its image. An image with several
        # tables only has the offset of the first one in its format block, so
        # a bound tune has the offset of its table (BINARIES.md 2, DTX abi.md
        # 1).
        self.table_at = long_at(file, 20)
        # From version 10 on there is a signed long at 24 with the offset of
        # the transformation block, and the source index begins at 28
        # (BINARIES.md 1.2). The block has a word T and T offsets, and then
        # for each table a word E and E entries. Transformation n is
        # transformations[n - 1] (SPEC.md 3.4.2).
        self.transformations = []
        # The pages through which the tune maps, from the list after the last
        # transformation. Each is (effect, form, transformation), with form 0
        # for plain, 1 for marked and 2 for the ports of setR7 (BINARIES.md
        # 1.2).
        self.pages = []
        # In version 11 the long at 24 is 0 if the tune does not map a value.
        # The offset of the cut index is at 28, and the source index begins at
        # 32. The cut index has a word U, and for each cut a long with its
        # first row and a long with its last row. Cut n is cuts[n - 1], (F, L)
        # (BINARIES.md 1.2, SPEC.md 3.5).
        self.cuts = []
        # The first column of the mappings and of the cuts in a row, or None.
        # The mappings are at 30, in version 10, and in version 11 if bit 5 is
        # set. The cuts are only in version 11, at 30, or at 34 after the
        # mappings (SPEC.md 3.3.5).
        self.mapping_at = C if self.version == MAPPED or (
            self.version == CUT and self.effects & 0x20) else None
        self.cut_at = (C + 4 if self.effects & 0x20 else C) if self.version == CUT else None
        index_at, end = 24, len(file)
        block = struct.unpack(">i", file[24:28])[0] if self.version >= MAPPED else 0
        if self.version == CUT:
            index_at = 32
            at = struct.unpack(">i", file[28:32])[0]
            self.cuts = [(long_at(file, at + 2 + 8 * k), long_at(file, at + 6 + 8 * k))
                         for k in range(struct.unpack(">H", file[at:at + 2])[0])]
        if block:
            index_at, end = (28 if self.version == MAPPED else 32), block
            t = struct.unpack(">H", file[block:block + 2])[0]
            last = block + 2 + 4 * t
            for n in range(t):
                at = block + long_at(file, block + 2 + 4 * n)
                e = struct.unpack(">H", file[at:at + 2])[0]
                self.transformations.append(list(file[at + 2:at + 2 + e]))
                last = max(last, at + 2 + e)
            # without this tag the tune has no list
            if file[last:last + 2] == LIST_TAG:
                self.pages = [tuple(file[last + 3 + 3 * k:last + 6 + 3 * k])
                              for k in range(file[last + 2])]
            else:
                self.pages = None
        # Bit 31 of an entry marks a source whose values fill their bytes. Its
        # rows do not have a marker, and the player counts them (SPEC.md 3.1).
        entries = [long_at(file, index_at + 4 * i) for i in range(count)]
        index = [at & ~COUNTED for at in entries]
        # The claim list after the source index, or None if bit 5 of byte 10
        # is 0. It has a word N, a byte with the claims at init, a byte 0, and
        # N entries. Each entry has a long with the row, the effect, and 0 for
        # a claim or 1 for a restore (BINARIES.md 1.2, SPEC.md 3.6).
        self.claim_list = None
        if file[10] & 0x20:
            at = index_at + 4 * count
            n = struct.unpack(">H", file[at:at + 2])[0]
            self.claim_list = (file[at + 2], [(long_at(file, at + 4 + 6 * k),
                                               file[at + 8 + 6 * k], file[at + 9 + 6 * k])
                                              for k in range(n)])
        self.counted = [False] + [bool(at & COUNTED) for at in entries]
        # The image with the reader comes after the sources. It ends at the
        # transformation block, or at the end of the file if there is none
        # (BINARIES.md 1.2).
        self.image_end = end
        image = file[self.image_at:end]
        table_at = self.table_at
        csv = os.path.join(work, "table.csv")
        # dtx-write reads standard input and writes to standard output (DTX,
        # doc/tools.md)
        if image[table_at:] not in _TEXT:
            code, out, err = ran([DTX_WRITE, "-text"], image[table_at:])
            assert code == 0, err.decode()
            _TEXT[image[table_at:]] = out
        open(csv, "wb").write(_TEXT[image[table_at:]])
        self.rows = []
        for line in open(csv):
            if line.startswith("#") or line.startswith("c0") or not line.strip():
                continue
            self.rows.append([int(x) for x in line.split(",")])
        header = image[table_at:table_at + 16]
        self.R = long_at(header, 4)
        self.RR = long_at(header, 10)
        assert len(self.rows) == self.R
        # the columns for the sync length, the last three of the table
        # (SPEC.md 1.12.2)
        self.length_at = struct.unpack(">H", header[8:10])[0] - 3 if self.lengths else None
        # A source is (the offset of its first row in the file, R, RR, a list
        # for each column). The table is stored column by column, and each
        # column is padded to a word, so the next column is (R + 1) & ~1 bytes
        # further (SPEC.md 3.1.3).
        self.sources = [None]
        for at in index:
            r_, rr = long_at(file, at + 4), long_at(file, at + 10)
            c = struct.unpack(">H", file[at + 8:at + 10])[0]
            stride = (r_ + 1) & ~1
            columns = [list(file[at + 16 + i * stride:at + 16 + i * stride + r_])
                       for i in range(c)]
            self.sources.append((at + 16, r_, rr, columns))
        if self.copy:
            # Copy from frame has one row that repeats. Its values are the
            # frame values of the registers of its target (SPEC.md 2.2.3).
            self.sources.append((None, 1, 0, None))
            self.counted.append(False)


def row_writes(r):
    """The writes for all registers that row r sets, in the order of SPEC.md
    4.4, including those that the frame leaves to the ticks of copy from
    frame."""
    writes = []
    for fine, coarse in ((0, 1), (2, 3), (4, 5)):
        if r[fine] != 0 or r[coarse] & 0x40:
            writes.append((fine, r[fine]))
        if r[coarse] & 0x80:
            writes.append((coarse, r[coarse] & 0x7F))
    if r[6] & 0x80:
        writes.append((6, r[6] & 0x7F))
    if r[11] != 0 or r[13] & 0x40:
        writes.append((11, r[11]))
    if r[12] != 0 or r[13] & 0x20:
        writes.append((12, r[12]))
    for v in (8, 9, 10):
        if r[v] & 0x80:
            writes.append((v, r[v] & 0x7F))
    if r[7] & 0x80:
        writes.append((7, (r[7] & 0x3F) | 0xC0))
    if r[13] & 0x80:
        writes.append((13, r[13] & 0x7F))
    return writes


class Model:
    """Plays the rows of a tune by SPEC.md 4 and 5. It has the chip writes of
    a frame, the state of the timers after it, and the writes of each tick."""

    def __init__(self, tune):
        self.tune = tune
        self.row = 0
        # The row of the current frame, which begin reads and the steps and
        # writes below use, then its number, and the number of the frame
        # before. These are None before the first frame.
        self.playing = None
        self.played = None
        self.before = None
        # The state of each effect. Some values have a kept version, which the
        # rows set for the next start, and a running one, which the ticks use
        # (SPEC.md 1.10, 1.11.3, 4.8):
        #
        # - target is kept, and using is running
        # - mapping is kept, and run is running: 0 is the identity, and n is
        #   transformation n
        # - cut is kept, and crun is running: 0 is the whole table, and n is
        #   cut n
        # - pending is a deferred start that has not happened, or None
        # - counting tells whether a start with a cut, or a recut, has put the
        #   source on the counted handler of the player, for a source of any
        #   shape (68k/player/cut.S)
        self.fx = [dict(target=0, using=0, source=0, select=0, count=0, place=None,
                        running=False, pending=None, mapping=0, run=0, cut=0, crun=0,
                        counting=False)
                   for _ in range(4)]
        # fv has the frame value of each register, 0 until a row sets its
        # column (SPEC.md 3.1.7, 4.1 step 4). row_writes has the writes of the
        # last row, including those that are left to the ticks of copy from
        # frame, which the reader reports (7.3). fv_at is the address of the
        # frame value of R0 in the player, and fv_stride the distance to the
        # next one. check sets these two for running (68k/player/copy.S,
        # ymxr_fv).
        self.fv = [0] * 14
        self.row_writes = []
        self.fv_at = None
        self.fv_stride = None
        # the value of each register after the writes of the model, 0 before
        # the first one
        self.chip = [0] * 14
        # The current sync length of each voice less 1. The register steps of
        # a frame set it to that of the row (SPEC.md 1.12.2, 4.4.1).
        # lengths_due tells whether that is still to be done in this frame.
        self.slen = [0, 0, 0]
        self.lengths_due = False
        # What the Hatari pass uses to check each tick of a sync target
        # (hatari; SPEC.md 4.4.1, 5.1).
        #
        # - started has the effects that the row of the frame starts on such a
        #   target, each with the sync length less 1 that the start writes.
        # - point is made when the sync lengths of the row become current. For
        #   each effect on such a target it has the sync length less 1 of its
        #   first tick after that, the length for later ticks, its voice, and
        #   whether it is copy from frame.
        # - point_fv has the frame values after the row.
        self.started = {}
        self.point = {}
        self.point_fv = list(self.fv)
        # the syncs at a start in this frame, in their order, each (effect,
        # voice, writes) (SPEC.md 4.3 step 7)
        self.starts = []

    def apply(self, writes):
        """Updates the values on the chip with these writes."""
        for register, value in writes or []:
            self.chip[register] = value

    def synced(self, fine, coarse, f, c):
        """The five writes of a sync of the voice with fine register f and
        coarse register c: 2 to the fine register, 0 and then 15 to the
        coarse one, and then the period, fine before coarse. They are the
        same for every period (SPEC.md 1.12.3)."""
        return [(f, 2), (c, 0), (c, 15), (f, fine), (c, coarse)]

    def length_of(self, r, v):
        """The sync length of voice v in row r, less 1. It is in the column
        for it, or in a tune without these columns in bit 4 of the coarse
        column (SPEC.md 1.12.2)."""
        if self.tune.length_at is not None:
            return r[self.tune.length_at + v] & 15
        return r[2 * v + 1] >> 4 & 1

    def copying(self, i):
        """Whether the source of effect i is copy from frame."""
        source = self.fx[i]["source"]
        return bool(source) and source == self.tune.copy

    def rows_of(self, cut, R):
        """The first and the last row of a cut, for a source of R rows. For
        cut 0 these are 0 and R - 1 (SPEC.md 1.11.4)."""
        return (0, R - 1) if cut == 0 else self.tune.cuts[cut - 1]

    def loop_row(self, i):
        """The row to which a source that repeats returns after the last row
        of its cut: RR if that is in the cut, and otherwise the first row
        of the cut (SPEC.md 1.11.4)."""
        fx = self.fx[i]
        at, R, RR, columns = self.tune.sources[fx["source"]]
        F, L = self.rows_of(fx["crun"], R)
        return RR if F <= RR <= L else F

    def frame(self):
        """Plays a frame, and returns its chip writes in order."""
        self.begin()
        for i in range(4):
            self.step(i)
        writes = self.started_writes() + self.writes()
        self.apply(writes)
        return writes

    def started_writes(self, starts=None):
        """The writes of the syncs at a start, in their order: those of this
        frame, or those in starts."""
        return [w for _, _, writes in (self.starts if starts is None else starts)
                for w in writes]

    def begin(self):
        """Reads the row for this frame, and sets the number of the next."""
        self.playing = self.tune.rows[self.row]
        self.before = self.played
        self.played = self.row
        self.lengths_due = True
        self.started = {}
        self.starts = []
        self.row += 1
        if self.row == self.tune.R:
            self.row = self.tune.RR

    def step(self, i):
        """Does the step for the four columns of effect i. The four effects
        are done in order, and all chip writes of the row come after them.
        A tick between two steps therefore finds the effects before it with
        the values of this row, and those after it with the values of the
        row before (SPEC.md 4.2.1)."""
        r = self.playing
        t = EFFECT + 4 * i
        fx = self.fx[i]
        # A table can have a column for the mapping of each effect, and one
        # for its cut (SPEC.md 3.3.5). Without a mapping column every mapping
        # is the identity (SPEC.md 1.10.1).
        tune = self.tune
        m = r[tune.mapping_at + i] if tune.mapping_at is not None else 0
        x = r[tune.cut_at + i] if tune.cut_at is not None else 0
        # whether the timer is stopped before the row: a select then starts it
        # with a whole period (SPEC.md 4.3 step 5)
        fx["idle"] = not fx["running"]
        if r[t] & 0x80:
            fx["target"] = r[t] & 0x7F
        fx["restart"] = False
        # Whether the row writes the select of the timer. A select starts a
        # stopped timer, with or without bit 6 (SPEC.md 1.9).
        fx["selected"] = False
        fx["reset_place"] = False
        fx["set"] = bool((r[t] | r[t + 1] | r[t + 2] | m | x) & 0x80) or r[t + 3] != 0
        # Whether a tick has performed a deferred start since the last row
        # that set a column of this effect. The player updates its record at
        # the first such row, but only after a recut in it. The code for an
        # effect skips a row that sets none of its columns. So a recut in that
        # row still finds the start as pending (68k/player/effect.S, _retune;
        # cut.S, ymxr_recut).
        switched = fx.pop("switched", False) if fx["set"] else fx.get("switched", False)
        if not r[t + 1] & 0x80 and m & 0x80:
            # A remap changes the kept mapping, and the running one if the
            # timer runs before this row. The source, the place and the rate
            # stay the same. A stopped timer remains stopped, and a pending
            # start keeps its mapping (SPEC.md 1.10.2, 1.10.3).
            fx["mapping"] = m & 0x7F
            if fx["running"]:
                fx["run"] = fx["mapping"]
        elif r[t + 1] & 0x7F and m & 0x80:
            # A start can change the kept mapping. In a row with a stop the
            # mapping column is ignored (SPEC.md 1.10.3).
            fx["mapping"] = m & 0x7F
        if not r[t + 1] & 0x80 and x & 0x80:
            # A recut, which comes after the remap (SPEC.md 4.3.2). It changes
            # the kept cut. If the timer runs, it also changes the running
            # cut, and moves the place to the first row of the cut if it is
            # outside the cut. A stopped timer keeps its running cut and its
            # place, and a pending start keeps the cut of its row.
            #
            # The player then puts the source on its counted handler, except
            # in two cases (68k/player/cut.S, ymxr_recut). One is a recut from
            # cut 0 to cut 0. The other is a square or a source of one row
            # whose new cut has the whole table, if no start is pending. In
            # the record of the player a start is pending from its row until
            # the frame after the tick that performs it.
            fx["cut"] = x & 0x7F
            if fx["running"]:
                whole = fx["pending"] is None and not switched and (
                    self.onerow(i) or self.square(i)
                    and self.rows_of(fx["cut"], 2) == (0, 1))
                if (fx["crun"] or fx["cut"]) and not whole:
                    fx["counting"] = True
                fx["crun"] = fx["cut"]
                F, L = self.rows_of(fx["crun"], tune.sources[fx["source"]][1])
                if not F <= fx["place"] <= L:
                    fx["place"] = F
        elif r[t + 1] & 0x7F and x & 0x80:
            # the cut column of a start sets the kept cut, and that of a stop
            # is ignored (4.3.2)
            fx["cut"] = x & 0x7F
        # What the reader reports for the row (SPEC.md 7.3): the source of the
        # last row that set that column, the kept select and count, and the
        # control bits of this row. For a deferred start these are the values
        # of its row, although the timer still runs with the values before it,
        # which are in the fields below.
        kept = fx.setdefault("kept", dict(source=0, select=0, count=0))
        fx["bits"] = r[t + 2] if r[t + 2] & 0x80 else 0
        if r[t + 1] & 0x80:
            kept["source"] = r[t + 1] & 0x7F
        if r[t + 2] & 0x80:
            kept["select"] = r[t + 2] & 7
            if r[t + 3] or r[t + 2] & 0x10:
                kept["count"] = r[t + 3]
        elif r[t + 3]:
            kept["count"] = r[t + 3]
        if r[t + 1] & 0x80:
            source = r[t + 1] & 0x7F
            if r[t + 2] & 0x80 and r[t + 2] & 0x08 and source and fx["running"]:
                # A deferred start on a running timer. The row does not change
                # the timer, its source, its rate or its place. The start
                # happens in the tick that reads the last row of the running
                # cut (SPEC.md 4.8). With bit 5 the new source begins at the
                # first row of its cut. Otherwise it begins at row L + 1 of
                # the running cut, modulo R of the new source, or at the first
                # row of its cut if that row is outside it. With cut 0, L + 1
                # is the number of rows of the running source.
                fx["pending"] = dict(
                    source=source, using=fx["target"], reset=bool(r[t + 2] & 0x20),
                    select=r[t + 2] & 7,
                    count=r[t + 3] if r[t + 3] or r[t + 2] & 0x10 else fx["count"],
                    mapping=fx["mapping"], cut=fx["cut"])
                return
            # a stop, and a start in the frame itself, drop a pending start
            # (4.8)
            fx["pending"] = None
            fx["source"] = source
            if source == 0:
                # a stop does not move the place, so a later start can
                # continue from there (SPEC.md 1.9)
                fx["running"] = False
            else:
                at, R, RR, columns = self.tune.sources[source]
                # With bit 5 of the control column the source starts at the
                # first row of the kept cut, which is row 0 for cut 0. Without
                # it, it starts at the place modulo R of this source, or at
                # the first row of the cut if that is outside the cut (SPEC.md
                # 1.8.4, 4.3 step 3).
                fx["crun"] = fx["cut"]
                fx["counting"] = fx["crun"] != 0
                F, L = self.rows_of(fx["crun"], R)
                if r[t + 2] & 0x20:
                    fx["place"] = F
                else:
                    fx["place"] = (fx["place"] or 0) % R
                    if not F <= fx["place"] <= L:
                        fx["place"] = F
                fx["using"] = fx["target"]
                # A start on a sync target uses the handler for it. Its ticks
                # before the register steps of the frame have the current sync
                # length of the voice, and the first one after these has that
                # of the row (SPEC.md 5.1; 68k/player/sync.S, ymxr_syncwide).
                fx["synced"] = fx["using"] >= SYNC_TARGET
                if fx["synced"]:
                    v = fx["using"] - SYNC_TARGET
                    fx.update(voice=v, fresh=True, first=self.slen[v], rowl=self.slen[v])
                    self.started[i] = self.slen[v]
                # The mapping of the row, or the kept one if the row does not
                # set its column (SPEC.md 1.10.2).
                fx["run"] = fx["mapping"]
                # The effect runs from here. A select starts a stopped timer,
                # with or without bit 6. In a row with a source the select
                # cannot be 0, so the timer always runs (SPEC.md 1.9).
                fx["running"] = True
        if r[t + 2] & 0x80:
            if r[t + 2] & 0x40:
                fx["restart"] = True
                fx["running"] = True
            # The MFP counts 256 for a count of 0. In the count column 0 means
            # that the row does not set it, so bit 4 of the control column
            # marks this value (SPEC.md 1.1, 1.9).
            if r[t + 3] or r[t + 2] & 0x10:
                fx["count"] = r[t + 3]
            fx["select"] = r[t + 2] & 7
            fx["selected"] = bool(r[t + 2] & 7)
            if r[t + 2] & 0x20:
                # the first row of the running cut, of the source that was
                # started last (4.3 step 6)
                fx["reset_place"] = True
                fx["place"] = tune.cuts[fx["crun"] - 1][0] if fx["crun"] else 0
        elif r[t + 3]:
            fx["count"] = r[t + 3]
        if self.starting(i, fx["idle"]):
            self.start_at(i)

    def starting(self, i, idle):
        """Whether the step of effect i writes a select that starts its timer
        with a whole period, on a sync target. That is so if the step
        resets the timer or if the timer was stopped before (idle), and if
        the handler of the timer is the one for a sync target (SPEC.md 4.3
        step 7; 68k/player/sync.S, ymxr_ssel)."""
        k = self.playing[EFFECT + 4 * i + 2]
        fx = self.fx[i]
        return bool(k & 0x80 and k & 7 and (k & 0x40 or idle) and fx.get("synced")
                    and fx["using"] >= SYNC_TARGET and fx["source"])

    def start_at(self, i):
        """The sync at the start of effect i, after the step has read the row.
        It syncs the voice to the values that the next tick will write: the
        row at the place in the source, or for copy from frame the frame
        values after this row (SPEC.md 4.3 step 7). The first tick after
        the register steps of the frame has the sync length of the row."""
        fx = self.fx[i]
        v = fx["using"] - SYNC_TARGET
        if self.copying(i):
            sets = dict(row_writes(self.playing))
            fine = sets.get(2 * v, self.fv[2 * v])
            coarse = sets.get(2 * v + 1, self.fv[2 * v + 1])
        else:
            columns = self.tune.sources[fx["source"]][3]
            fine, coarse = columns[0][fx["place"]], columns[1][fx["place"]]
        fx["fresh"] = True
        self.starts.append((i, v, self.synced(fine, coarse, 2 * v, 2 * v + 1)))

    def sets_select(self, i):
        """Whether the step of effect i writes the control register of the
        timer: the row sets the select, or it stops the effect. Timers C
        and D share this register, so each write to it is compared with
        this."""
        r = self.playing
        t = EFFECT + 4 * i
        return bool(r[t + 2] & 0x80) or (r[t + 1] & 0x80 and not r[t + 1] & 0x7F)

    def writes(self):
        """The chip writes of the row, in order, after the steps of all four
        effects. Those that the row leaves to the ticks of copy from frame
        are not in it."""
        writes = row_writes(self.playing)
        if self.tune.syncs and self.lengths_due:
            # The sync lengths of the row become current here. Each handler
            # for a sync target gets the length for its next tick just before
            # that. It is the length of the row if the effect was started
            # after the last frame or has a start pending, and otherwise the
            # current one (SPEC.md 4.4.1, 5.1).
            self.lengths_due = False
            new = [self.length_of(self.playing, v) for v in range(3)]
            self.point = {}
            for i, fx in enumerate(self.fx):
                if fx.get("synced"):
                    v = fx["voice"]
                    fx["first"] = new[v] if fx["fresh"] or fx["pending"] else self.slen[v]
                    fx["rowl"] = new[v]
                    fx["fresh"] = False
                    self.point[i] = (fx["first"], fx["rowl"], v, self.copying(i))
            self.slen = new
        # Every register that the row sets gets that value as its frame value,
        # without the other bits of the column, such as the sync (3.1.7).
        # If copy from frame runs on a register after the steps, the ticks
        # write it and the row does not (SPEC.md 3.1.7, 4.4).
        self.row_writes = writes
        for register, value in writes:
            self.fv[register] = value & FITS[register]
        self.point_fv = list(self.fv)
        copied = {register for i in range(4) if self.fx[i]["running"] and self.copying(i)
                  for register, _ in TARGETS[self.fx[i]["using"]]}
        left = [(register, value) for register, value in writes if register not in copied]
        # the voices that the frame syncs, whose times the Hatari pass checks
        # (hatari)
        self.synced_now = []
        if not self.tune.syncs:
            return left
        # Every voice whose bit 5 the row sets is synced to its frame values,
        # one after the other, before the other writes of the row. A voice is
        # left out if an effect runs on a register of its period (SPEC.md
        # 4.4.1).
        r = self.playing
        busy = {register for i in range(4) if self.fx[i]["running"]
                for register, _ in TARGETS.get(self.fx[i]["using"], [])}
        synced = [v for v in range(3)
                  if r[2 * v + 1] & 0x20 and not {2 * v, 2 * v + 1} & busy]
        self.synced_now = synced
        syncs = []
        for v in synced:
            syncs += self.synced(self.fv[2 * v], self.fv[2 * v + 1], 2 * v, 2 * v + 1)
        return syncs + [(register, value) for register, value in left
                        if register > 5 or register // 2 not in synced]

    def tick(self, i):
        """Does a tick of effect i. Returns its writes, one for each register
        of the target, and what happened: 'on', 'loop', 'stop' or 'switch'."""
        fx = self.fx[i]
        at, R, RR, columns = self.tune.sources[fx["source"]]
        write = self.ticking(i)
        self.apply(write)
        # Whether this is the last row of the source. With a cut, and for a
        # source whose values fill their bytes, that follows from the number
        # of the row. For every other source it is the marker, bit 7 in the
        # column that is written last (SPEC.md 3.2, 5.1 step 3).
        if fx.get("synced"):
            # the sync length for this tick; later ticks have that of the row
            # (SPEC.md 5.1)
            fx["n"] = fx["first"] + 1
            fx["first"] = fx["rowl"]
        F, L = self.rows_of(fx["crun"], R)
        if fx["crun"] or self.tune.counted[fx["source"]] or self.copying(i):
            last = fx["place"] == L
        else:
            last = bool(columns[TARGETS[fx["using"]][-1][1]][fx["place"]] & 0x80)
        if last:
            pending = fx["pending"]
            if pending:
                # A pending start happens in the tick of the last row of the
                # running cut, also if the source repeats. The next tick reads
                # the new source with the mapping and the cut of the row that
                # deferred it. The kept mapping and the kept cut do not change
                # (SPEC.md 4.8, 1.10.3, 1.11.3).
                R2 = self.tune.sources[pending["source"]][1]
                F2, L2 = self.rows_of(pending["cut"], R2)
                place = F2 if pending["reset"] else (L + 1) % R2
                fx.update(source=pending["source"], using=pending["using"],
                          place=place if F2 <= place <= L2 else F2,
                          select=pending["select"], count=pending["count"], running=True,
                          pending=None, run=pending["mapping"], crun=pending["cut"],
                          counting=pending["cut"] != 0, switched=True, synced=False)
                return write, "switch"
            if RR < R:
                fx["place"] = self.loop_row(i)
                return write, "loop"
            fx["running"] = False
            return write, "stop"
        fx["place"] += 1
        return write, "on"

    def ticking(self, i):
        """The writes that a tick of effect i would make now, without a change
        to the place."""
        fx = self.fx[i]
        if not fx["running"]:
            return None
        if self.copying(i):
            # The frame value of each register of the target, the last one
            # through the mapping. For R7, bits 7 and 6 are 1 (SPEC.md 2.1.5,
            # 5.1).
            writes = [(register, self.through(i, c, self.fv[register]
                                              | (0xC0 if register == 7 else 0)))
                      for register, c in TARGETS[fx["using"]]]
        else:
            at, R, RR, columns = self.tune.sources[fx["source"]]
            writes = [(register, self.through(i, c, columns[c][fx["place"]]))
                      for register, c in TARGETS[fx["using"]]]
        if fx["using"] >= SYNC_TARGET:
            # a sync target syncs its voice to the two values of the row
            # (SPEC.md 5.1)
            (f, fine), (c, coarse) = writes
            return self.synced(fine, coarse, f, c)
        return writes

    def through(self, i, c, byte):
        """A value of a source after the running mapping. It only changes the
        last value of the target, in column c. The key has 7 bits if the
        byte has a marker in bit 7, and 6 bits if it is for setR7 with the
        bits of the ports. These bits are kept (SPEC.md 2.1.5). Otherwise
        the whole byte is the key.
        """
        fx = self.fx[i]
        if not fx["run"] or c != LAST_VALUE[fx["using"]]:
            return byte
        entries = self.tune.transformations[fx["run"] - 1]
        # Copy from frame uses the form of its handler (2.1.5). It is a
        # counted handler, whose values fill their bytes.
        counted = self.counted(i)
        if counted and fx["using"] == 7:
            assert byte & 0xC0 == 0xC0, \
                "a row of %02x on setR7 through a transformation, its port bits clear" % byte
            key, keep = byte & 0x3F, 0xC0
        elif not counted and c == TARGETS[fx["using"]][-1][1]:
            key, keep = byte & 0x7F, byte & 0x80
        else:
            key, keep = byte, 0
        assert key < len(entries), "key %d of transformation %d of %d entries" % (
            key, fx["run"], len(entries))
        return entries[key] | keep

    def fill(self, i):
        """The form of the lookup page for effect i: "ports" for a counted
        source on setR7, "mirror" if the mapped column also has the marker,
        and otherwise "plain" (68k/player/lookup_pages.S, ymxr_fill).
        """
        fx = self.fx[i]
        counted = self.counted(i)
        if counted and fx["using"] == 7:
            return "ports"
        if not counted and LAST_VALUE[fx["using"]] == TARGETS[fx["using"]][-1][1]:
            return "mirror"
        return "plain"

    def moved(self, i):
        """The writes of a tick of effect i before and after the step of the
        next row, or None if the step does not change them. Call this
        before the frame. The steps of the other effects do not matter,
        because each only changes its effect."""
        was = self.ticking(i)
        if was is None:
            return None
        keep, playing, starts = copy.deepcopy(self.fx), self.playing, list(self.starts)
        self.playing = self.tune.rows[self.row]
        self.step(i)
        then = self.ticking(i)
        self.fx, self.playing, self.starts = keep, playing, starts
        return (was, then) if then is not None and then != was else None

    def counted(self, i):
        """Whether the source of effect i has values that fill their bytes, so
        that the player uses a counted handler (68k/player/ticks.S, TICKC)."""
        fx = self.fx[i]
        if self.copying(i):
            # copy from frame uses the counted handler for the columns of its
            # target (68k/player/copy.S)
            return True
        return fx["source"] != 0 and self.tune.counted[fx["source"]]

    def counting(self, i):
        """Whether effect i runs on a counted handler of the player. That is
        so for a counted source, for any source after a start with a cut or
        a recut (68k/player/cut.S), and for a sync target, which uses the
        counted handler of two columns (68k/player/handlers.S)."""
        return self.counted(i) or (self.fx[i]["source"] != 0 and (
            self.fx[i]["counting"] or self.syncing(i)))

    def syncing(self, i):
        """Whether effect i runs on a sync target (SPEC.md 5.1)."""
        return self.fx[i]["running"] and self.fx[i]["using"] >= SYNC_TARGET

    # For how many rows each effect has a handler (row_handlers).
    most = (2, 2, 2, 2)

    def square(self, i):
        """Whether the source of effect i has a handler for each row: a square,
        and in a player with short loops also one of those (68k/player/ticks.S,
        ROWS). A source on a counted handler is left out."""
        fx = self.fx[i]
        if fx["source"] == 0 or self.counting(i) or self.copying(i):
            return False
        return by_rows(self.tune, fx["source"], self.most[i])

    def onerow(self, i):
        """Whether the source of effect i has one row that repeats, for which
        the player has a separate handler (68k/player/ticks.S, ONEROW)."""
        fx = self.fx[i]
        if fx["source"] == 0 or self.counting(i) or self.copying(i):
            return False
        at, R, RR, columns = self.tune.sources[fx["source"]]
        return len(columns) == 1 and R == 1 and RR == 0

    def value(self, i, row=None):
        """The value at the place of effect i, or at the row in row, after its
        mapping. It is for the handlers of a square and of one row, whose
        sources have one column.
        """
        fx = self.fx[i]
        at, R, RR, columns = self.tune.sources[fx["source"]]
        return self.through(i, 0, columns[0][fx["place"] if row is None else row])

    def wide(self, i):
        """The number of columns of effect i's source if there are several,
        for which the player has handlers that write several registers
        (68k/player/ticks.S, TICKW). For one column it is 0."""
        fx = self.fx[i]
        if fx["source"] == 0:
            return 0
        if self.copying(i):
            columns = len(TARGETS[fx["using"]])
        else:
            columns = len(self.tune.sources[fx["source"]][3])
        return columns if columns > 1 else 0

    def left(self, i):
        """How many rows a counted handler still has to play: from the place
        up to and including the last row of the running cut, or of the
        source for cut 0 (68k/player/ticks.S, TICKC)."""
        fx = self.fx[i]
        at, R, RR, columns = self.tune.sources[fx["source"]]
        return self.rows_of(fx["crun"], R)[1] - fx["place"] + 1

    def place_address(self, i):
        """The address in the place of the handler: the row that it reads
        next, in the column that it writes first (68k/player/ticks.S,
        TICKW)."""
        fx = self.fx[i]
        if fx["place"] is None or fx["source"] == 0:
            return None
        if self.copying(i):
            # the frame value of the first register that the handler writes
            return self.fv_at + self.fv_stride * TARGETS[fx["using"]][0][0] + fx["place"]
        at, R, RR, columns = self.tune.sources[fx["source"]]
        stride = (R + 1) & ~1
        return FILE + at + TARGETS[fx["using"]][0][1] * stride + fx["place"]


def ticks_at(symbols):
    """The offset where the code of the ticks begins: ymxr_handlers, or the
    first installer if that is in the core and comes before the handlers
    (YMXR.S). That is so in a buffered core with the lookup and the
    deferred start."""
    return min([symbols[one] for one in ["ymxr_handlers"] + ["ymxr_inst%d" % e for e in range(4)]
                if one in symbols] or [0])


# What the head of an effect can test besides the source, each the name of a
# block that has no code (doc/LINKER.md).
HEAD_TESTS = ("target", "control", "count")


def head_tests(tune):
    """What the head of each effect has to test besides the source, as names of
    blocks, such as target0 (doc/LINKER.md). They are about the rows that
    leave the source of the effect unset:

    - target: such a row sets the target or the cut
    - control: such a row sets the mapping, or the control column without a
      count
    - count: such a row has a count"""
    out = set()
    for i in range(4):
        if not tune.effects & 1 << i:
            continue
        for row in tune.rows:
            target, source, control, count = row[EFFECT + 4 * i:EFFECT + 4 * i + 4]
            if source & 0x80:
                continue
            mapping = row[tune.mapping_at + i] if tune.mapping_at is not None else 0
            cut = row[tune.cut_at + i] if tune.cut_at is not None else 0
            for name, needed in zip(HEAD_TESTS, (
                    (target | cut) & 0x80,
                    mapping & 0x80 or control & 0x80 and not count, count)):
                if needed:
                    out.add("%s%d" % (name, i))
    return out


# The result of head_tests by the bytes of a bound tune.
_HEADS = {}


def with_heads(code, symbols, bound):
    """The player with the constants of head_tests for a bound tune, as a link
    writes them. A player without them, and a tune that init rejects for its
    version, leave the code as it is."""
    if "ymxr_k_target" not in symbols \
            or struct.unpack(">H", bound[4:6])[0] not in bound_versions(symbols):
        return code
    key = bytes(bound)
    if key not in _HEADS:
        _HEADS[key] = head_tests(Tune(bound, tempfile.mkdtemp()))
    made = bytearray(code)
    for name in HEAD_TESTS:
        at = symbols["ymxr_k_" + name]
        made[at:at + 2] = struct.pack(">H", sum(1 << i for i in range(4)
                                                if "%s%d" % (name, i) in _HEADS[key]))
    return bytes(made)


class Machine:
    """An emulated 68000 that records the writes to the chip and the MFP for
    each call.

    The bound tune is loaded at FILE, an address after the code that placed
    computes for this machine. A caller reads FILE after the machine is
    made.

    A tick with a lookup writes the key into the operand of its next
    instruction. Unicorn translates blocks of code in advance, so it would
    still use the previous key. When a key byte is written, the machine
    therefore discards the translation of that instruction and starts again
    at its address. The cycle counter counts the instruction once
    (68k/player/lookup_ticks.S, LKEY).

    A hook on every instruction costs about a microsecond for each one, and
    a limit on the number of instructions costs as much. So there are two
    kinds of machine:

    - With every, all instructions have a hook (_code), and each run has a
      limit. Only this machine can stop a call at an address (call,
      window_end). hook_every changes another machine into this kind.
    - Without it, there are hooks only on the instruction of each key
      (_key) and on the addresses in stops (_wait). An rte is found by the
      exception that Unicorn raises for it (_raised). The instructions of a
      tick are counted by blocks (_block). A call has no limit, but the
      watchdog stops it if it runs too long (Watchdog).
    """

    def __init__(self, code, symbols, tune_bytes, every=False):
        global FILE
        if SHORT_HEADS:
            code = with_heads(code, symbols, tune_bytes)
        # The page area comes directly after the player, as the tools place it
        # after the core (BINARIES.md 3.1), and then the tune. With AREA_AFTER
        # the area comes after the tune, in what is left of the reach.
        if AREA_AFTER:
            FILE = placed(len(code))
            at = (FILE + len(tune_bytes) + 1) & ~1
        else:
            at = CODE + ((len(code) + 1) & ~1)
        pages = area_of(tune_bytes, symbols, at) or 0
        self.area = at if pages else 0
        self.reach = reach_of(symbols, at) if pages else 0
        self.pages = (self.area, self.area + pages)
        self.filling = False
        # the fallback pages, which a frame can fill (ymxr_lfill), each (first
        # address, end)
        self.falls = []
        if pages:
            count, entries = list_of(tune_bytes)
            listed = type("Listed", (), {"pages": entries, "transformations": [0] * count})
            for effect in range(4):
                one = page_at(symbols, self.area, listed, effect, 9, 0, self.reach)
                if one:
                    self.falls.append((min(one), max(one) + 256))
        if not AREA_AFTER:
            FILE = placed(((len(code) + 1) & ~1) + pages)
        self.code, self.symbols = code, symbols
        self.size = len(code)
        # the address of the key byte in every lookup: the low byte of the
        # displacement with which it reads the page
        self.keys = {CODE + at + 3 for name, at in symbols.items()
                     if name.endswith("_key") and re.match(r"ymxr_l[a-z][0-3]b?_key$", name)}
        self.stale = False
        self.restart = None
        # the addresses of waits at which a call stops (stops of call), and
        # the one that the next run passes once (go_on)
        self.stops, self.skip = set(), None
        self.counter = None
        self.until = None
        self.ending = None
        mu = Uc(UC_ARCH_M68K, UC_MODE_BIG_ENDIAN)
        mu.ctl_set_cpu_model(UC_CPU_M68K_M68000)
        # mem_read of Unicorn makes a new buffer for each read. This machine
        # has one buffer for reads of up to 16 bytes, which the cycle counter
        # of DTX also uses (_mem_read).
        self._bytes = ctypes.create_string_buffer(16)
        mu.mem_read = self._mem_read
        # The code and the tune are in one area up to the workspace. With -abs
        # the tune is further away (placed).
        for at, size in ((0, 0x1000), (CODE, WORK - CODE),
                         (WORK, 0x40000), (STACK, 0x10000), (DONE, 0x1000),
                         (0xFFFF8000, 0x1000), (0xFFFFF000, 0x1000)):
            mu.mem_map(at, size)
        mu.mem_write(CODE, code)
        # The front of a set is before the core. Init and exit are called
        # through it.
        self.entry = CODE - len(getattr(code, "front", b""))
        mu.mem_write(self.entry, getattr(code, "front", b""))
        mu.mem_write(FILE, tune_bytes)
        # The MFP as TOS leaves it: Timer C runs at 200 Hz, D is stopped, and
        # both are enabled and not masked.
        mu.mem_write(MFP + 0x1D, bytes([0x50]))
        mu.mem_write(MFP + 0x23, bytes([192]))
        mu.mem_write(MFP + 0x09, bytes([0x30]))
        mu.mem_write(MFP + 0x15, bytes([0x30]))
        self.mu = mu
        self.psg = []
        self.mfp = []
        # With a cycle counter, all writes to the chip and the MFP in order.
        # Each has the cycles before its instruction, the address of the
        # instruction, and ("psg", register, value) or ("mfp", address,
        # value).
        self.timed = []
        self.select = None
        # The value of each register after the writes. A read of the select
        # register returns that of the selected register, because a sync reads
        # the value of the coarse register (68k/player/ticks.S, sync.S).
        self.regs = [0] * 16
        self.stray = []
        self.palette = []
        # Where the images of bound tunes are. For a table with copies, init
        # of DTX writes the size of the ring into the code of the decoder
        # (DTX, abi.md 2). A write there is therefore correct.
        self.images = []
        self.image(FILE, tune_bytes)
        # _write ignores a write to the vectors, the code, the workspace or
        # the stack, unless it changes a key. So its hooks only cover the
        # addresses from the end of the code to the workspace, those after the
        # stack, and each key with the 3 bytes before it.
        spans = []
        for at in sorted(self.keys):
            if spans and spans[-1][1] >= at - 4:
                spans[-1] = (spans[-1][0], at)
            else:
                spans.append((at - 3, at))
        spans += [(CODE + len(code), WORK - 1), (STACK + 0x10000, 0xFFFFFFFF)]
        for begin, end in spans:
            mu.hook_add(UC_HOOK_MEM_WRITE, self._write, begin=begin, end=end)
        self.rte_at = None
        # with -near a call can run the rte of a handler (event A of #473,
        # decision 1)
        self.rte_call = NEAR is not None
        self.stopped = None
        self.beam = 0
        self.every = False
        # the addresses in stops that have a hook of _wait
        self.waits = set()
        if every:
            self.hook_every()
        else:
            for at in sorted(at - 3 for at in self.keys):
                mu.hook_add(UC_HOOK_CODE, self._key, begin=at, end=at)
            mu.hook_add(UC_HOOK_INTR, self._raised)
            # The memory before the code and from ticks_at on. Ticks run
            # there, and calls do not. A block that a tick enters there is
            # counted (_block).
            for begin, end in ((0, CODE - 1), (CODE + ticks_at(symbols), 0xFFFFFFFF)):
                mu.hook_add(UC_HOOK_BLOCK, self._block, begin=begin, end=end)
            self.blocks = {}
            self.runs_left = 0
        # the registers that a call and a tick read and write, each group with
        # one call of the library
        self._call_in = Batch(mu, (UC_M68K_REG_D0, UC_M68K_REG_D1, UC_M68K_REG_D2,
                                   UC_M68K_REG_A3, UC_M68K_REG_D6, UC_M68K_REG_D7,
                                   UC_M68K_REG_A6, UC_M68K_REG_A0, UC_M68K_REG_A1,
                                   UC_M68K_REG_A2, UC_M68K_REG_SR, UC_M68K_REG_A7))
        self._call_out = Batch(mu, (UC_M68K_REG_PC, UC_M68K_REG_D6, UC_M68K_REG_D7,
                                    UC_M68K_REG_A6, UC_M68K_REG_D0))
        self._tick_in = Batch(mu, (UC_M68K_REG_PC, UC_M68K_REG_SR, UC_M68K_REG_A7))
        self._tick_sp = Batch(mu, (UC_M68K_REG_A7, UC_M68K_REG_SR))
        self._tick_out = Batch(mu, (UC_M68K_REG_A7, UC_M68K_REG_SR, UC_M68K_REG_PC))
        # The registers that a handler leaves behind, the CPU context to which
        # a tick returns, and one that is used around a read of SR (status).
        self._tick_regs = Batch(mu, (UC_M68K_REG_D0, UC_M68K_REG_D1, UC_M68K_REG_D2,
                                     UC_M68K_REG_D3, UC_M68K_REG_D4, UC_M68K_REG_D5,
                                     UC_M68K_REG_D6, UC_M68K_REG_D7, UC_M68K_REG_A0,
                                     UC_M68K_REG_A1, UC_M68K_REG_A2, UC_M68K_REG_A3,
                                     UC_M68K_REG_A4, UC_M68K_REG_A5, UC_M68K_REG_A6))
        self._stopped = mu.context_save()
        self._status = mu.context_save()
        mu.hook_add(UC_HOOK_MEM_READ, self._register, begin=PSG, end=PSG + 1)
        # with ticks, the timers whose counts a read of a data register
        # returns (Timers)
        self.timers = None
        # The bits in service in ISRA and in ISRB. A tick runs until its rte
        # (fire), so there are none at a call, unless a check sets one here.
        self.service = [0, 0]
        mu.hook_add(UC_HOOK_MEM_READ, self._service, begin=MFP + 0x0F, end=MFP + 0x12)
        # for -timed (TimedTicks): a function for the time of the timers at a
        # read, one that is called for each write to the MFP, and one for each
        # restart of a run
        self.clock, self.on_mfp, self.between = None, None, None
        # for -masked: the times at an interrupt mask of 6 or 7 (Levels)
        self.levels = None
        mu.hook_add(UC_HOOK_MEM_READ, self._count, begin=0xFFFFFA1E, end=0xFFFFFA25)

    def _register(self, mu, access, address, size, value, data):
        """A read of the select register returns the value of the selected
        register."""
        if self.select is not None:
            mu.mem_write(PSG, bytes([self.regs[self.select & 0x0F]]))

    def _service(self, mu, access, address, size, value, data):
        """A read of ISRA or ISRB returns the bits in service."""
        for at, bits in zip((MFP + 0x0F, MFP + 0x11), self.service):
            mu.mem_write(at, bytes([bits]))

    def _count(self, mu, access, address, size, value, data):
        """A read of a timer's data register returns its main counter
        (Timers.counter), which is 0 for a count of 256."""
        if self.timers is not None:
            if self.clock is not None:
                self.timers.now = self.clock()
            for i, t in enumerate(TIMER):
                if address <= t["data"] < address + size:
                    mu.mem_write(t["data"], bytes([self.timers.counter(i) & 0xFF]))

    def image(self, at, tune_bytes):
        """Adds the image of the bound tune at at to images. It ends at the
        transformation block, if there is one, or at the end of the file
        (BINARIES.md 1.2).
        """
        if tune_bytes[:4] == b"YMXB":
            image_at = struct.unpack(">i", tune_bytes[16:20])[0]
            end = len(tune_bytes)
            if struct.unpack(">H", tune_bytes[4:6])[0] >= MAPPED:
                end = struct.unpack(">i", tune_bytes[24:28])[0] or end
            if image_at > 0:
                self.images.append((at + image_at, at + end))

    def _code(self, mu, address, size, data):
        if self.stale:
            # the instruction after the write of a key: translate its block
            # again before it runs
            self.stale = False
            mu.ctl_remove_cache(address, address + size)
            self.restart = address
            mu.emu_stop()
        elif self.rte_at is not None and self.word(address) == 0x4E73:
            self.rte_at = address
            mu.emu_stop()
        elif self.rte_call and bytes(mu.mem_read(address, 2)) == b"\x4e\x73":
            # An rte in a call, which is done here, because the 68000 of
            # Unicorn raises an exception for it (event A of #473, decision 1,
            # ymxr_pnact).
            sp = mu.reg_read(UC_M68K_REG_A7)
            sr, pc = struct.unpack(">HI", mu.mem_read(sp, 6))
            mu.reg_write(UC_M68K_REG_A7, sp + 6)
            mu.reg_write(UC_M68K_REG_SR, sr)
            self.restart = pc
            mu.emu_stop()
        elif address in self.stops:
            if self.skip == address:
                self.skip = None        # the one pass of go_on
            else:
                mu.emu_stop()           # a wait in the play call
        elif address == self.stopped and (self.until is None or self.until(mu)):
            mu.emu_stop()               # the address at which to stop
        elif self.ending == "next":
            self.ending = None          # the window has ended (window_end)
            mu.emu_stop()
        elif self.ending and self.word(address) == 0x46DF:
            self.ending = "next"

    def _key(self, mu, address, size, data):
        """Does the first case of _code for the instruction with a key, which
        LKEY places directly after the write of the key."""
        if self.stale:
            self.stale = False
            mu.ctl_remove_cache(address, address + size)
            self.blocks.clear()
            self.restart = address
            mu.emu_stop()

    def hook_every(self):
        """From here on every instruction has the hook _code. Call this before
        other code hooks are added. The hook of a cycle counter (CyclesOn)
        then does not see an rte, because _code stops the tick there. A
        block that is already translated only calls the hooks that covered
        it then, so all blocks are translated again."""
        if not self.every:
            self.every = True
            self.mu.hook_add(UC_HOOK_CODE, self._code)
            self.mu.ctl_flush_tb()

    def _wait(self, mu, address, size, data):
        """Stops a call at an address in stops. On a machine that hooks every
        instruction, _code does this."""
        if address in self.stops and not self.every:
            if self.skip == address:
                self.skip = None        # the one pass of go_on
            else:
                mu.emu_stop()           # a wait in the play call

    def _raised(self, mu, intno, data):
        """Handles an exception. Unicorn raises one for an rte, and without
        this hook it stops the run with UC_ERR_EXCEPTION. During a tick the
        rte is the end of the tick. With rte_call an rte in a call returns
        through the frame on the stack, as in _code."""
        at = mu.reg_read(UC_M68K_REG_PC)
        if self.word(at) != 0x4E73 or self.rte_at is None and not self.rte_call:
            raise UcError(UC_ERR_EXCEPTION)
        if self.rte_at is not None:
            self.rte_at = at
        else:
            sp = mu.reg_read(UC_M68K_REG_A7)
            sr, pc = struct.unpack(">HI", self._read(sp, 6))
            mu.reg_write(UC_M68K_REG_A7, sp + 6)
            mu.reg_write(UC_M68K_REG_SR, sr)
            self.restart = pc
        mu.emu_stop()

    def _block(self, mu, address, size, data):
        """Counts the instructions of a tick by blocks, on a machine without
        every. The tick stops before the block with which it would have too
        many instructions, and so does not reach its rte. The number of
        instructions in a block comes from Unicorn's translation at that
        address. If that has another size, it is one for each 2 bytes, the
        size of the shortest instruction."""
        if self.rte_at is not None and not self.every:
            ran = self.blocks.get((address, size))
            if ran is None:
                at, ran, whole = mu.ctl_request_cache(address)
                if (at, whole) != (address, size):
                    ran = size // 2
                self.blocks[(address, size)] = ran
            self.runs_left -= ran
            if self.runs_left < 0:
                mu.emu_stop()

    def _write(self, mu, access, address, size, value, data):
        if PSG <= address < PSG + 4:
            for lane in range(size):
                byte = (value >> (8 * (size - 1 - lane))) & 0xFF
                at = address + lane
                if at == PSG:
                    self.select = byte
                elif at == PSG + 2:
                    self.psg.append((self.select, byte))
                    if self.counter is not None:
                        self.timed.append((self.counter.cycles, self.counter.pending
                                           and self.counter.pending[0],
                                           ("psg", self.select, byte)))
                    if self.select is not None:
                        self.regs[self.select & 0x0F] = byte
        elif MFP <= address < MFP + 0x40:
            for lane in range(size):
                byte = (value >> (8 * (size - 1 - lane))) & 0xFF
                self.mfp.append((address + lane, byte))
                if address + lane in (MFP + 0x0F, MFP + 0x11):
                    self.service[address + lane - MFP - 0x0F >> 1] &= byte
                if self.counter is not None:
                    self.timed.append((self.counter.cycles, self.counter.pending
                                       and self.counter.pending[0],
                                       ("mfp", address + lane, byte)))
                if self.on_mfp is not None:
                    self.on_mfp(address + lane, byte)
        elif PERF and PALETTE <= address < PALETTE + 2:
            # a colour of the raster monitor, and the number of chip writes
            # before it in this call
            self.palette.append((value & 0xFFFF, len(self.psg)))
        elif address < 0x1000 or CODE <= address < CODE + self.size:
            # a vector, or a write of the player to its code
            if any(at in self.keys for at in range(address, address + size)):
                self.stale = True
        elif any(lo <= address < hi for lo, hi in self.images):
            pass                        # init of DTX writes its decoder
        elif self.pages[0] <= address < self.pages[1] and self.filling:
            pass                        # init writes the page area
        elif any(lo <= address < hi for lo, hi in self.falls):
            pass                        # a fallback page is filled
        elif not (WORK <= address < WORK + 0x40000 or STACK <= address < STACK + 0x10000):
            self.stray.append((address, size, value))

    def call(self, name, a0=0, a1=0, d0=0, at=None, until=None, d1=0, d2=0, a2=None, a3=0,
             sr=0x2000, stops=()):
        """Calls an entry of the jump table, and returns d0 when the call is
        back at DONE. The entries of the core are in another order than
        those of the player (BINARIES.md 2), so each has a name of the form
        "core-init".

        With at, the call stops at that address, and resume continues it. A
        tick between the two comes at that point (SPEC.md 4.2.1), and the
        chip writes keep the order in which they happen. With until as
        well, it only stops there if until(mu) is true. In a routine that
        every effect calls, it can then stop for one effect.

        With stops, the call returns None if it stops at one of these
        addresses, which are in the loop of a wait (go_on).

        d1, d2, a2 and a3 are for the callbacks of the core's init
        (BINARIES.md 2.7). Without a2, the player's init gets the page area
        in it, and the core gets 0. sr is the status register during the
        call."""
        mu = self.mu
        slot = {"init": 0, "play": 4, "stop": 8, "advance": 12,
                "core-init": 0, "core-exit": 4, "core-play": 8}[name]
        self.filling = name == "init"
        sp = STACK + 0x8000
        mu.mem_write(sp - 4, struct.pack(">I", DONE))
        # the page area for init, or 0 if the tune does not need one (5.1)
        self._call_in.write(d0, d1, d2, a3, 0x6D6D6D6D, 0x7D7D7D7D, 0x00046000, a0, a1,
                            a2 if a2 is not None else self.area if name == "init" else 0,
                            sr, sp - 4)
        self.psg, self.mfp, self.stray, self.palette = [], [], [], []
        self.timed = []
        assert at is None or self.every, \
            "a call stops at an address on a machine that hooks every instruction"
        self.stopped, self.until = at, until
        self.stops, self.skip = set(stops), None
        if not self.every:
            for wait in self.stops - self.waits:
                self.waits.add(wait)
                mu.hook_add(UC_HOOK_CODE, self._wait, begin=wait, end=wait)
        # play is called in the core, because the play entry of a file with a
        # front only branches to it
        self._run((self.entry if name in ("core-init", "core-exit") else CODE) + slot, name)
        if mu.reg_read(UC_M68K_REG_PC) in self.stops:
            return None
        self.stops = set()
        if at is not None:
            assert mu.reg_read(UC_M68K_REG_PC) == at, \
                "%s ran past %x" % (name, at)
            return None
        result = self._returned(name)
        if name in ("init", "core-init") and result == 0:
            late = drop_ends(self)
            assert not late, "a tick runs past its level drop: " + ", ".join(
                "%s, %04x at %x" % fault for fault in late[:4])
        return result

    def routine(self, at, name, d0=0, a0=0, a1=0, a2=0):
        """Calls code at an address outside the jump table with d0, a0, a1 and
        a2, and returns d0 when it is back at DONE. The other registers are
        as in call."""
        sp = STACK + 0x8000
        self.mu.mem_write(sp - 4, struct.pack(">I", DONE))
        self._call_in.write(d0, 0, 0, 0, 0x6D6D6D6D, 0x7D7D7D7D, 0x00046000, a0, a1, a2,
                            0x2000, sp - 4)
        self.psg, self.mfp, self.stray, self.palette, self.timed = [], [], [], [], []
        self.stopped, self.until, self.stops, self.skip = None, None, set(), None
        self._run(at, name)
        return self._returned(name)

    def resume(self, name="play"):
        """Continues a call that was stopped at an address until it is back at
        DONE."""
        at, self.stopped, self.until = self.stopped, None, None
        assert at is not None, "no call is at an address"
        self._run(self.mu.reg_read(UC_M68K_REG_PC), name)
        return self._returned(name)

    def keep(self):
        """The state of the machine between two calls, for back."""
        return ([(low, bytes(self.mu.mem_read(low, high - low + 1)))
                 for low, high, _ in self.mu.mem_regions()], self.select, list(self.regs))

    def back(self, kept):
        """Puts the machine back in the state from keep, and clears its
        translated code."""
        memory, self.select, regs = kept
        for low, data in memory:
            self.mu.mem_write(low, data)
        self.mu.ctl_flush_tb()
        self.regs, self.stale = list(regs), False

    def go_on(self, name="play"):
        """Continues a call that is stopped at a wait (stops of call) for one
        pass of its loop. It returns None if the call stops at a wait
        again, and otherwise the result of the call."""
        mu = self.mu
        at = mu.reg_read(UC_M68K_REG_PC)
        self.skip = at
        self._run(at, name)
        if mu.reg_read(UC_M68K_REG_PC) in self.stops:
            return None
        self.stops = set()
        return self._returned(name)

    def pending_bits(self):
        """Models the pending registers IPRA and IPRB of the MFP. A 0 that is
        written clears a bit, a 1 leaves it, and a read returns the bits.
        It returns latch(effect), which sets the bit of an effect, as a
        timeout does whose tick has not been served (#473, decision 28)."""
        bits = {0xFFFFFA0B: 0, 0xFFFFFA0D: 0}

        def wrote(mu, access, address, size, value, data):
            for lane in range(size):
                at = address + lane
                if at in bits:
                    bits[at] &= (value >> (8 * (size - 1 - lane))) & 0xFF

        def read(mu, access, address, size, value, data):
            for at in bits:
                if address <= at < address + size:
                    mu.mem_write(at, bytes([bits[at]]))
        self.mu.hook_add(UC_HOOK_MEM_WRITE, wrote, begin=0xFFFFFA0B, end=0xFFFFFA0D)
        self.mu.hook_add(UC_HOOK_MEM_READ, read, begin=0xFFFFFA0B, end=0xFFFFFA0D)

        def latch(e):
            t = TIMER[e]
            bits[t["ier"] + 4] |= 1 << t["bit"]

        def acknowledge(e):
            # Clears the bit of a latched tick, as the 68000 does when it
            # acknowledges the interrupt. Returns whether the tick was still
            # latched.
            t = TIMER[e]
            was = bool(bits[t["ier"] + 4] & 1 << t["bit"])
            bits[t["ier"] + 4] &= ~(1 << t["bit"]) & 0xFF
            return was
        latch.acknowledge = acknowledge
        return latch

    def window_end(self):
        """Continues a stopped call up to the instruction after the move.w
        (sp)+,sr that ends its window at level 7. A tick that is due in the
        window is served there. This is one emu_start. With single steps, a
        read of the status register between two of them leaves wrong flags
        in Unicorn for the branch after it."""
        mu = self.mu
        assert self.every, "a window's end is found on a machine that hooks every instruction"
        self.stopped, self.until, self.ending = None, None, True
        self._go(mu.reg_read(UC_M68K_REG_PC), DONE, 50_000_000)
        assert self.ending is None, "the call ran past its window's end"
        self.stopped = mu.reg_read(UC_M68K_REG_PC)

    def _go(self, at, until, count):
        """Runs from `at` with emu_start. If the write of a key stops the run,
        it starts again there, so that the next instruction is translated
        again. The cycle counter still counts that instruction once."""
        while True:
            if self.levels is not None:
                self.levels.sync(at)
            self._start(at, until, count)
            if self.restart is None:
                return
            at, self.restart = self.restart, None
            counter = self.counter
            if counter is not None and counter.pending is not None \
                    and counter.pending[0] == at:
                # the counter has already seen the instruction at the stop,
                # and sees it again when the run starts
                counter.pending = None
            if self.between is not None:
                self.between(at)

    def _start(self, at, until, count):
        """Runs emu_start. On a machine that hooks every instruction it stops
        after count instructions. On another the watchdog limits it, and
        count is the limit for the blocks of a tick (_block)."""
        if self.every:
            self.mu.emu_start(at, until, count=count)
            return
        self.runs_left = count
        WATCHDOG.start(self.mu, at)
        try:
            self.mu.emu_start(at, until)
        finally:
            WATCHDOG.stop()

    def _run(self, at, name):
        try:
            self._go(at, DONE, 50_000_000)
        except UcError as bad:
            raise AssertionError("%s stopped: %s at pc %x"
                                 % (name, bad, self.mu.reg_read(UC_M68K_REG_PC)))

    def _returned(self, name):
        """Checks a call that is back at DONE: it must not have written
        outside its memory, and must have kept the registers that it has to
        keep. Returns d0."""
        pc, d6, d7, a6, d0 = self._call_out.read()
        assert pc == DONE, name + " did not return"
        assert not self.stray, name + " wrote outside its memory: " + repr(self.stray[:4])
        assert d6 == 0x6D6D6D6D, name + " moved d6"
        assert d7 == 0x7D7D7D7D, name + " moved d7"
        assert a6 == 0x00046000, name + " moved a6"
        return d0

    def fire(self, vector):
        """Runs a tick through its vector, up to the rte of its handler. The
        frame for the return is pushed on the stack as it is, so a tick in
        a stopped call leaves that call as it was.

        The run then continues from the context of the CPU before the tick,
        with the data and address registers that the handler leaves. A7, PC
        and the status register are those from before, with the exact
        condition codes. The condition codes in the frame itself come from
        a read of SR, and need not be correct (status)."""
        mu = self.mu
        handler = self.long(vector)
        mu.context_update(self._stopped)
        pc, sr, sp = self._tick_in.read()
        mu.mem_write(sp - 6, struct.pack(">HI", sr, pc))
        self._tick_sp.write(sp - 6, 0x2600)
        self.rte_at = 0
        try:
            self._go(handler, DONE, 1000)
        except UcError as bad:
            raise AssertionError("a tick stopped: %s at pc %x" % (bad, mu.reg_read(UC_M68K_REG_PC)))
        assert self.rte_at, "the tick did not reach its rte"
        self.returned_at, self.rte_at = self.rte_at, None
        left = self._tick_regs.read()
        mu.context_restore(self._stopped)
        self._tick_regs.write(*left)
        assert not self.stray, "a tick wrote outside its memory: " + repr(self.stray[:4])

    def interrupt(self, vector):
        """Runs a tick through its vector, outside a call."""
        self._tick_out.write(STACK + 0x8000, 0x2000, DONE)
        self.psg, self.mfp, self.stray = [], [], []
        self.timed = []
        self.fire(vector)

    def _read(self, at, size):
        """Reads size bytes at `at`, at most 16, with one call of the library
        (uc_mem_read)."""
        status = uclib.uc_mem_read(self.mu._uch, at, self._bytes, size)
        if status:
            raise UcError(status, at, size)
        return self._bytes[:size]

    def _mem_read(self, at, size):
        """The mem_read of Unicorn for this machine."""
        if size > 16:
            return Uc.mem_read(self.mu, at, size)
        return bytearray(self._read(at, size))

    def byte(self, at):
        return self._read(at, 1)[0]

    def place(self, at, off):
        """The address of the row that a handler reads. With -abs the field
        has the address. Otherwise it has the displacement from the field."""
        if not PCREL:
            return self.long(at + off)
        one = self.word(at + off)
        return at + off + (one - 0x10000 if one >= 0x8000 else one)

    def word(self, at):
        return int.from_bytes(self._read(at, 2), "big")

    def long(self, at):
        return int.from_bytes(self._read(at, 4), "big")

    def status(self):
        """The status register, read so that the condition codes stay the same
        (status)."""
        return status(self.mu, self._status)


def status(mu, context):
    """The status register of machine mu, read so that its condition codes
    stay the same. When a run stops inside a translation block, a read of
    SR in Unicorn returns wrong condition codes, and also leaves them for
    the instructions after the stop (flags_check). So the context of the
    CPU is saved in context before the read, and restored after it. In the
    result the mask bits are exact, but the condition codes are not."""
    mu.context_update(context)
    sr = mu.reg_read(UC_M68K_REG_SR)
    mu.context_restore(context)
    return sr


def flags_check():
    """Checks that status leaves the condition codes as they are. A run stops
    after an and.w that clears Z, before a bra.w to a beq, and is then
    resumed. The beq must not branch, so that the moveq after it sets d2.
    With Unicorn 2.1.4, a normal read of SR at the stop sets Z, and the beq
    branches."""
    mu = Uc(UC_ARCH_M68K, UC_MODE_BIG_ENDIAN)
    mu.ctl_set_cpu_model(UC_CPU_M68K_M68000)
    mu.mem_map(0x1000, 0x1000)
    # moveq #0,d1; move.b #$82,d1; bpl.w; and.w #$7F,d1; bra.w; beq.s; moveq
    # #1,d2
    mu.mem_write(0x1000, bytes.fromhex("7200123c00826a0000020241007f6000000267027401"))
    stop, end = 0x100E, 0x1016
    stopped = []

    def at(uc, address, size, data):
        if address == stop and not stopped:
            stopped.append(address)
            uc.emu_stop()
    mu.hook_add(UC_HOOK_CODE, at)
    mu.emu_start(0x1000, end)
    assert stopped and mu.reg_read(UC_M68K_REG_PC) == stop, "the check did not stop at its bra.w"
    status(mu, mu.context_save())
    mu.emu_start(stop, end)
    if mu.reg_read(UC_M68K_REG_D2) != 1:
        raise SystemExit("Unicorn: Z changed across a stop and a read of the status register"
                         " through status()")


class Batch:
    """Reads or writes some registers of a machine with one call of Unicorn's
    library, in the order of the list (uc_reg_read_batch,
    uc_reg_write_batch)."""

    def __init__(self, mu, registers):
        self.uc, self.count = mu._uch, len(registers)
        self.registers = (ctypes.c_int * self.count)(*registers)
        self.values = (ctypes.c_uint32 * self.count)()
        self.at = (ctypes.c_void_p * self.count)(*(
            ctypes.addressof(self.values) + 4 * n for n in range(self.count)))

    def read(self):
        status = uclib.uc_reg_read_batch(self.uc, self.registers, self.at, self.count)
        if status:
            raise UcError(status)
        return tuple(self.values)

    def write(self, *values):
        self.values[:] = values
        status = uclib.uc_reg_write_batch(self.uc, self.registers, self.at, self.count)
        if status:
            raise UcError(status)


class Watchdog:
    """Limits the time of a run on a machine that does not hook every
    instruction. A thread stops a run after RUNAWAY seconds. A limit on the
    number of instructions would need a hook on each of them. A machine
    that has these hooks stops a call after 50,000,000 instructions
    (Machine). If YMXR_LONGEST is set, each process adds its longest run
    and the address where it started to that file (report)."""

    RUNAWAY = 60.0

    def __init__(self):
        self.forget()
        self.longest = (0.0, 0)
        os.register_at_fork(after_in_child=self.forget)

    def forget(self):
        """Starts without a run and without a thread, also in a forked process
        (in_parts), which does not have the threads of its parent."""
        self.running = []               # by run: Unicorn, start time, address
        self.thread = None

    def start(self, mu, at):
        if self.thread is None:
            self.thread = threading.Thread(target=self.watch, daemon=True)
            self.thread.start()
        self.running.append((mu, time.monotonic(), at))

    def stop(self):
        _, began, at = self.running.pop()
        self.longest = max(self.longest, (time.monotonic() - began, at))

    def watch(self):
        while True:
            time.sleep(1.0)
            for mu, began, _ in list(self.running):
                if time.monotonic() - began > self.RUNAWAY:
                    mu.emu_stop()

    def report(self):
        if os.environ.get("YMXR_LONGEST"):
            with open(os.environ["YMXR_LONGEST"], "a") as f:
                f.write("%.3f s from %x\n" % self.longest)


WATCHDOG = Watchdog()

class Timers:
    """The four timers of the MFP as the player programs them: which ones run,
    their period, and when each has its next tick, in MFP cycles. It is fed
    the writes to the MFP in their order."""

    def __init__(self, effects, mode, count, ier, imr):
        self.effects = effects          # the effects of the tune: only
                                        # their timers belong to the player
        self.mode = list(mode)          # the control field, 0 if stopped
        self.count = list(count)
        self.pending = [None] * 4
        self.phase = [float(PRESCALER[self.mode[i] & 7] * self.count[i]) for i in range(4)]
        self.restarts = [0, 0, 0, 0]
        self.now = 0.0                  # time of the writes: 0 at the start of
                                        # a frame, in a tick that of the tick
        self.ier = dict(ier)            # by the address of the register
        self.imr = dict(imr)
        self.left = [None] * 4          # main counter after a stop, from which
                                        # a select continues
        self.claims = None              # for a claim list: the claims
                                        # byte in the workspace of the machine
                                        # (claims_of)

    @staticmethod
    def of_machine(m, effects, claims=None):
        timers = Timers(effects,
                        [(m.byte(t["ctrl"]) >> t["shift"]) & 0x0F for t in TIMER],
                        [m.byte(t["data"]) or 256 for t in TIMER],
                        {0xFFFFFA07: m.byte(0xFFFFFA07), 0xFFFFFA09: m.byte(0xFFFFFA09)},
                        {0xFFFFFA13: m.byte(0xFFFFFA13), 0xFFFFFA15: m.byte(0xFFFFFA15)})
        timers.claims = claims
        return timers

    KEPT = ("mode", "count", "pending", "phase", "ier", "imr", "left")

    def keep(self):
        """A copy of the state of the timers, for back."""
        return {name: copy.copy(getattr(self, name)) for name in self.KEPT}

    def back(self, kept):
        """Restores the state that keep returned, also from another machine."""
        for name, value in kept.items():
            setattr(self, name, copy.copy(value))

    def claimed(self, i):
        """Whether the timer of effect i belongs to the player. Without a
        claim list that is so for every effect of the tune. With one, it is
        so from a claim to the next restore (SPEC.md 3.6). Between a
        restore and a claim the timer runs for the host, with the host's
        settings. The model then keeps the time to its next tick as it was
        at the claim, as for a timer that init stops."""
        return self.claims is None or bool(self.claims() & 1 << i)

    def apply(self, writes):
        """Handles the writes of a call to the MFP, in order (SPEC.md 1.9).

        - A control register of 0 stops the main counter at its count. A
          select then starts it from that count, with one period of the
          prescaler for each count. So a timer that a tick has halted
          counts a whole period after the select.
        - A write to the data register while the control register is 0
          loads the counter.
        - A select that is written to a running timer keeps its count."""
        for reg, value in writes:
            if reg in self.ier:
                self.ier[reg] = value
            elif reg in self.imr:
                self.imr[reg] = value
            for i, t in enumerate(TIMER):
                if reg == t["ctrl"]:
                    mode = (value >> t["shift"]) & 0x0F
                    was = self.mode[i]
                    if was and not mode:
                        self.left[i] = self.counter(i)
                    if mode and was and mode != was:
                        self.phase[i] = self.now + (self.phase[i] - self.now) \
                            * PRESCALER[mode & 7] / PRESCALER[was & 7]
                    self.mode[i] = mode
                    if mode and not was:
                        self.restarts[i] += 1
                        left = self.left[i] if self.left[i] is not None else self.count[i]
                        self.phase[i] = self.now + PRESCALER[mode & 7] * left
                        self.left[i] = None
                elif reg == t["data"]:
                    if self.mode[i] == 0:
                        self.count[i] = value or 256
                        self.pending[i] = None
                        self.left[i] = None
                    else:
                        self.pending[i] = value or 256

    def counter(self, i):
        """The value that a read of effect i's data register returns, which is
        the main counter. For a running timer it is the time to the next
        tick in periods of the prescaler, rounded up. For a stopped one it
        is the count that the stop left, or the one that was loaded."""
        if self.mode[i]:
            prescaler = PRESCALER[self.mode[i] & 7]
            return max(1, int(-(-(self.phase[i] - self.now) // prescaler)))
        return self.left[i] if self.left[i] is not None else self.count[i]

    def period(self, i):
        return PRESCALER[self.mode[i] & 7] * self.count[i]

    def enabled(self, i):
        t = TIMER[i]
        return bool(self.ier[t["ier"]] & 1 << t["bit"]) and bool(self.imr[t["ier"] + 12] & 1 << t["bit"])

    def live(self, i):
        return bool(self.effects & 1 << i) and self.claimed(i) and self.mode[i] != 0 \
            and self.enabled(i)

    def due(self, clocks):
        """Yields the effect of each tick in the next `clocks` MFP cycles, in
        the order of time. The handler that the caller runs in between may
        change a timer."""
        while True:
            soonest = None
            for i in range(4):
                if self.live(i) and self.phase[i] < clocks:
                    if soonest is None or self.phase[i] < self.phase[soonest]:
                        soonest = i
            if soonest is None:
                break
            i = soonest
            if self.pending[i] is not None:
                self.count[i] = self.pending[i]
                self.pending[i] = None
            self.now = self.phase[i]
            self.phase[i] += self.period(i)
            yield i
            self.now = 0.0
        for i in range(4):
            if self.mode[i] and self.claimed(i):
                self.phase[i] -= clocks

    def soonest(self, limit):
        """The effect whose tick comes first, if that is before limit, or
        None."""
        soonest = None
        for i in range(4):
            if self.live(i) and self.phase[i] < limit and (
                    soonest is None or self.phase[i] < self.phase[soonest]):
                soonest = i
        return soonest

    def fire_soonest(self, limit):
        """Does the first tick before limit as due does, and returns its
        effect, or None. now has the time of the tick."""
        i = self.soonest(limit)
        if i is None:
            return None
        if self.pending[i] is not None:
            self.count[i] = self.pending[i]
            self.pending[i] = None
        self.now = self.phase[i]
        self.phase[i] += self.period(i)
        return i

    def fire_next(self, i, limit):
        """Does the next tick of effect i if it comes before limit, and
        returns whether it did. now has the time of the tick."""
        if not self.live(i) or self.phase[i] >= limit:
            return False
        if self.pending[i] is not None:
            self.count[i] = self.pending[i]
            self.pending[i] = None
        self.now = self.phase[i]
        self.phase[i] += self.period(i)
        return True

    def fire_now(self, i, now):
        """Moves the next tick of effect i to now, together with the timeout
        and the reload, as for a plain player whose timer ended at that
        time (#473, decision 28). Returns the time that the tick had
        before."""
        was = self.phase[i]
        if self.pending[i] is not None:
            self.count[i] = self.pending[i]
            self.pending[i] = None
        self.now = now
        self.phase[i] = now + self.period(i)
        return was

    def shift(self, clocks):
        """Counts the times of the running timers from the play call of the
        next frame, which is clocks later. due does this at its end, and a
        caller that does the ticks one at a time calls this."""
        self.now = 0.0
        for i in range(4):
            if self.mode[i] and self.claimed(i):
                self.phase[i] -= clocks

    def expected(self, i, clocks):
        """How many ticks of effect i fit in the next `clocks`, after which
        its time is moved on. The real MFP makes the same number, or one
        more or less."""
        if not self.live(i):
            return 0
        n = 0
        while self.phase[i] < clocks:
            if self.pending[i] is not None:
                self.count[i] = self.pending[i]
                self.pending[i] = None
            self.phase[i] += self.period(i)
            n += 1
        self.phase[i] -= clocks
        return n


def claims_of(m, workspace, symbols, listed):
    """A function that reads the claims byte in the workspace of the machine
    (SPEC.md 3.6). Bit i is set while the tune has the timer of effect i.
    Returns None for a tune without a claim list, whose timers belong to
    the tune from init to stop. A link for a set of such tunes leaves out
    the code for the list, and this byte with it."""
    if not listed:
        return None
    at = workspace + equate("WS_CLAIM", symbols) + equate("CL_CLAIMS", symbols)
    return lambda: m.byte(at)


def host_kept(m, i, host, host_mfp, where):
    """Checks that the timer of effect i has the settings of the host that
    init found: its vector, its bits in the control register, and its
    enable and mask bits."""
    t = TIMER[i]
    assert m.long(t["vector"]) == host[i], "%s: the vector at %x, not the host's %x" % (
        where, m.long(t["vector"]), host[i])
    ctrl = (m.byte(t["ctrl"]) >> t["shift"]) & 0x0F
    was = (host_mfp[t["ctrl"]] >> t["shift"]) & 0x0F
    assert ctrl == was, "%s: the control bits at %x, not the host's %x" % (where, ctrl, was)
    for reg in (t["ier"], t["ier"] + 12):
        bit = 1 << t["bit"]
        assert m.byte(reg) & bit == host_mfp[reg] & bit, \
            "%s: bit %d of the register at %x is %d, not the host's" % (
                where, t["bit"], reg, m.byte(reg) & bit and 1)


def owners(tune, f):
    """The effects whose timers the tune has after the call of frame f, as bit
    i for effect i, calculated from the claim list (SPEC.md 3.6). It begins
    with the claims at init and the effects that are not in the list. Then
    it applies the entries for the row of each call up to f, in the order
    of the list. With f = -1 it is the state after init."""
    init, entries = tune.claim_list
    explicit = init
    for _, i, _ in entries:
        explicit |= 1 << i
    own = init | (tune.effects & 0x0F & ~explicit)
    for call in range(f + 1):
        r = call if call < tune.R else tune.RR + (call - tune.R) % (tune.R - tune.RR)
        for row, i, restore in entries:
            if row == r:
                own = own & ~(1 << i) if restore else own | 1 << i
    return own


def restored(tune, f):
    """The effects whose timers the call of frame f restores."""
    r = f if f < tune.R else tune.RR + (f - tune.R) % (tune.R - tune.RR)
    return {i for row, i, restore in tune.claim_list[1] if row == r and restore}


def runs(tune, r, i):
    """Whether row r uses the timer of effect i: it sets the source, control,
    mapping or cut column, or a count, as the player tests it (SPEC.md
    4.1.1). -lazy and -restore claim an implicit timer before such a row. A
    row that only sets the target does not change the timer."""
    t = EFFECT + 4 * i
    m = r[tune.mapping_at + i] if tune.mapping_at is not None else 0
    x = r[tune.cut_at + i] if tune.cut_at is not None else 0
    return bool((r[t + 1] | r[t + 2] | m | x) & 0x80) or r[t + 3] != 0


# The highest number of frames in which inside tests ticks within a frame. It
# tests a point in the first row that changes what the effect's tick writes.
# For a tune with few such rows, only the points that these frames reach are
# tested.
INSIDE_FRAMES = 2000


def widens(tune, r, i):
    """Whether row r starts effect i through ymxr_widestart while the timer
    runs on. That is so for a source of more than one row that is counted
    or has several columns. No effect before it may start or stop in this
    row."""
    t = EFFECT + 4 * i
    s = r[t + 1] & 0x7F if r[t + 1] & 0x80 else 0
    return bool(s) and tune.sources[s][1] > 1 \
        and (len(tune.sources[s][3]) > 1 or tune.counted[s]) \
        and r[t + 2] & 0xC0 != 0xC0 \
        and not any(r[EFFECT + 4 * j + 1] & 0x80 for j in range(i))


def aims(tune, r, i, most):
    """Whether row r starts effect i in the frame itself while the timer runs
    on, with a source for the general handler: one column with more than
    two rows, or with a loop, which does not have a handler for each row
    (by_rows)."""
    t = EFFECT + 4 * i
    s = r[t + 1] & 0x7F if r[t + 1] & 0x80 else 0
    if not s or s == tune.copy or tune.counted[s] or len(tune.sources[s][3]) != 1 \
            or by_rows(tune, s, most):
        return False
    _, R, RR, _ = tune.sources[s]
    return (R > 2 or RR != 0) and r[t + 2] & 0xC0 != 0xC0 and r[t + 2] & 0x88 != 0x88


def reaches(model, i, kind):
    """Whether the next frame reaches the point `kind` of inside. The heads of
    the effects and the end of the last one are reached in every row.

    With the lookup these are the switch from one page to another, the
    window at the start of a lookup, and the point between the two writes in
    a remap of a square. All of these need a timer that runs and is not
    reset.

    A start with the identity has windows in ymxr_widestart, for a source
    that is counted or has several columns, and in the start of the general
    handler. The effects before it may not start or stop in this row,
    because the first effect that reaches the shared routine is the one
    that is tested.
    """
    if kind is None:
        return True
    r = model.tune.rows[model.row]
    t = EFFECT + 4 * i
    at = model.tune.mapping_at
    m = r[at + i] if at is not None else 0
    if kind in ("wide", "wide end", "aim", "aim end"):
        # a start with a mapping uses ymxr_lstart instead, and one with a cut
        # ymxr_xstart (68k/player/cut.S)
        if m & 0x7F if m & 0x80 else model.fx[i]["mapping"]:
            return False
        if model.tune.cut_at is not None:
            x = r[model.tune.cut_at + i]
            if x & 0x7F if x & 0x80 else model.fx[i]["cut"]:
                return False
        if kind in ("aim", "aim end"):
            return aims(model.tune, r, i, model.most[i])
        return widens(model.tune, r, i)
    fx = model.fx[i]
    if r[t + 2] & 0x80 and r[t + 2] & 0x40:
        return False
    if kind in ("page", "square row 0", "square row 1"):
        if r[t + 1] & 0x80 or not m & 0x80 or not fx["running"] or fx["pending"]:
            return False
        n = m & 0x7F
        if kind != "page":
            return model.square(i) and n != fx["run"] and fx["place"] == int(kind[-1])
        return (not model.square(i) and not model.onerow(i)
                and n != 0 and fx["run"] != 0 and n != fx["run"])
    source = r[t + 1] & 0x7F
    if not r[t + 1] & 0x80 or not source:
        return False
    if r[t + 2] & 0x80 and r[t + 2] & 0x08 and fx["running"]:
        return False
    if not (m & 0x7F if m & 0x80 else fx["mapping"]):
        return False
    if model.tune.cut_at is not None:
        # a start with a cut uses ymxr_kstart, which does not have these
        # windows
        x = r[model.tune.cut_at + i]
        if x & 0x7F if x & 0x80 else fx["cut"]:
            return False
    if source == model.tune.copy:
        # copy from frame starts as a counted source does, in the window that
        # all kinds share (68k/player/copy.S, ymxr_copylook)
        return kind == "window"
    at, R, RR, columns = model.tune.sources[source]
    if kind == "window counted once":
        return bool(r[t + 2] & 0x80) and model.tune.counted[source] and R == RR == 1
    shaped = not model.tune.counted[source] and len(columns) == 1 and RR == 0 \
        and (R <= 2 or by_rows(model.tune, source, model.most[i]))
    # a marked source of one column starts in the window of the general
    # handler (ymxr_lkwindow), and every other source in the window that all
    # kinds share
    one = not model.tune.counted[source] and len(columns) == 1
    return not shaped and one == (kind == "window one")


def window(code, lo):
    """The offset of the first window at level 7 from lo on. It begins with a
    move.w sr,-(sp), and then either ori.w #$0700,sr or move.w #$2700,sr,
    which are six bytes together."""
    return next(a for a in range(lo, len(code), 2)
                if code[a:a + 6] in (b"\x40\xe7\x00\x7c\x07\x00", b"\x40\xe7\x46\xfc\x27\x00"))


def inside(code, symbols, bound, tune, workspace):
    """Runs a tick at each point inside a frame where SPEC.md 4.2.1 allows
    one, and compares its writes with the model. A tick before the step of
    its effect uses the values of the row before, and a tick after it those
    of this row. The play goes on after each point, so that the places move
    as usual. Returns the kinds of the points that were tested, with None
    for the head of an effect and for the end of the last one.

    A start has a window at level 7 in ymxr_widestart, and in the start of
    the general handler, in which it reads and writes the place. A tick
    before the window moves the old place before the start reads it. A tick
    that is due in the window comes after it, with the new source.

    With the lookup there are three more kinds: the switch to another page,
    which is one write, the window at the start of a lookup, and the point
    between the two writes in a remap of a square. A tick before the switch
    uses the old mapping. A tick that a window delays uses the new values of
    the effect. A tick between the two writes for a square uses the new
    mapping on row 0, whose write is the first, and the old one on row 1.
    """
    if not tune.effects:
        return []
    at = []
    most = row_handlers(code, symbols)
    for i in range(4):
        if tune.effects & 1 << i:
            # The points inside a step come first, because only a few rows
            # reach them. The code branches over the head of an effect that
            # the tune does not use. The point after effect 3 is reached in
            # every row.
            if "ymxr_look" in symbols and tune.effects & 0x20:
                # the part of the effect's code for a remap, which a linked
                # player only has if the effect maps a value
                if "ymxr_tick%d_rpage" % i in symbols:
                    at.append((i, i, CODE + symbols["ymxr_tick%d_rpage" % i], "page"))
                at.append((i, i + 1, CODE + symbols["ymxr_lwindow"], "window"))
                # A counted source of one row can stop the timer before the
                # frame writes its select.
                at.insert(0, (i, i + 1, CODE + symbols["ymxr_lwindow"], "window counted once"))
                at.append((i, i + 1, CODE + symbols["ymxr_lkwindow"], "window one"))
                if "ymxr_rlevel" in symbols:
                    at.append((i, i + 1, CODE + symbols["ymxr_rlevel"], "square row 0"))
                    at.append((i, i, CODE + symbols["ymxr_rlevel"], "square row 1"))
            if any(widens(tune, r, i) for r in tune.rows):
                # the window in the start of a source with several columns, if
                # the player has that routine: a linked player for a tune
                # without such a source does not (doc/LINKER.md)
                wide = CODE + window(code, symbols["ymxr_widestart"])
                at.append((i, i, wide, "wide"))
                at.append((i, i + 1, wide + 6, "wide end"))
            if any(aims(tune, r, i, most[i]) for r in tune.rows):
                aim = CODE + window(code, symbols["ymxr_tick%d_aim" % i])
                at.append((i, i, aim, "aim"))
                at.append((i, i + 1, aim + 6, "aim end"))
            at.append((i, i, CODE + symbols["ymxr_tick%d_over" % i], None))
            at.append((i, 4, CODE + symbols["ymxr_tick3_done"], None))
    m = Machine(code, symbols, bound, every=True)
    model = Model(tune)
    model.most = most
    timers = Timers.of_machine(m, tune.effects,
                               claims_of(m, workspace, symbols, tune.claim_list is not None))
    m.timers = timers
    assert m.call("init", a0=FILE, a1=workspace) == 0, "init rejected the tune"
    timers.apply(m.mfp)
    clocks = MFP_CLOCK / tune.rate
    left = list(at)
    fired = []
    for f in range(min(INSIDE_FRAMES, MOST_FRAMES or INSIDE_FRAMES)):
        if f == tune.R + tune.R - tune.RR:
            # a point inside a step that was not reached in one pass and one
            # loop is never reached
            left = [one for one in left if one[3] is None]
        # after the last row of a tune that plays once the call reports the
        # end (4.6), and the model does not have a row
        if not left or model.row == tune.R:
            break
        # This selects the first point left whose effect this row changes. If
        # the row changes none of them, a tick at any point writes the same,
        # and the row is played as a normal frame. A remap only reaches the
        # switch of its page byte if the cache in the record of the effect is
        # valid, FX_LOK. Otherwise it goes through ymxr_remap, as after a row
        # with a deferred start. The model does not have this cache, so FX_LOK
        # is read from the player.
        pick = next(((one, moves) for one in left
                     for moves in [model.moved(one[0])]
                     if moves and reaches(model, one[0], one[3])
                     and (one[3] != "page" or m.byte(
                         workspace + equate("WS_FX", symbols) + one[0] * equate(
                             "FX_SIZE", symbols) + equate("FX_LOK", symbols)))), None)
        if pick is None:
            d0 = m.call("play", a0=workspace)
            want = model.frame()
        else:
            (i, step, address, kind), (was, then) = pick
            # in a routine that every effect calls, stop only for effect i,
            # whose record is in a3
            record = workspace + equate("WS_FX", symbols) + i * equate("FX_SIZE", symbols)
            m.call("play", a0=workspace, at=address,
                   until=None if kind in (None, "aim", "aim end") else
                   (lambda mu: mu.reg_read(UC_M68K_REG_A3) == record))
            level = (m.status() >> 8) & 7
            if kind in ("window", "window counted once", "window one", "wide end",
                        "aim end"):
                assert level == 7, \
                    "frame %d: effect %d's %s boundary is at level %d, not inside its window" % (
                        f, i, kind, level)
                m.window_end()
                level = (m.status() >> 8) & 7
            assert level < 6, "frame %d: effect %d's boundary at %x is at level %d" % (
                f, i, address, level)
            model.begin()
            for j in range(step):
                model.step(j)
            within = kind is not None and step > i
            if within:
                # A point inside step i, after its window. The sync at a start
                # in this step comes after the tick, and reads the place that
                # the tick leaves.
                model.starts = [one for one in model.starts if one[0] != i]
            pre = model.started_writes()
            write, ended = model.tick(i)    # the place moves as in a tick
            assert write == (was if step <= i else then), \
                "frame %d: the model reads effect %d at boundary %d as %s, not %s" % (
                    f, i, step, write, (was, then))
            if within and ended == "stop" and model.fx[i]["selected"]:
                # The tick comes inside the step, after the start and before
                # the writes of the rate, and ends a source that plays once.
                # The select that the step writes after it starts the timer
                # again, with the place at the last row (SPEC.md 1.9.4, 5.1
                # step 5).
                model.fx[i]["running"] = True
            if within and model.starting(i, model.fx[i]["idle"] or ended == "stop"):
                model.start_at(i)
            before = len(m.psg)
            m.fire(TIMER[i]["vector"])
            assert masked(m.psg[before:]) == masked(write), \
                "frame %d: a tick of effect %d at boundary %d%s wrote %s, not %s" % (
                    f, i, step, "" if kind is None else " (%s)" % kind, m.psg[before:], write)
            left.remove((i, step, address, kind))
            fired.append(kind)
            d0 = m.resume()
            for j in range(step, 4):
                model.step(j)
            want = pre + write + model.started_writes()[len(pre):] + model.writes()
        assert masked(m.psg) == masked(want), \
            "frame %d: the frame writes %s, not %s" % (f, m.psg, want)
        if d0 != 0:
            break                       # the tune has ended (4.6)
        timers.apply(m.mfp)
        for k in timers.due(clocks):
            assert model.fx[k]["running"], \
                "frame %d: a tick of effect %d with no source running" % (f, k)
            write, _ = model.tick(k)
            m.interrupt(TIMER[k]["vector"])
            assert masked(m.psg) == masked(write), \
                "frame %d: a tick of effect %d wrote %s, not %s" % (f, k, m.psg, write)
            timers.apply(m.mfp)
    return fired


# The warning of YMXS about a period that is set, or on which an effect runs,
# while the tone or the noise is silent (YMXS, SPEC.md 6, rule 5).
IN_SILENCE = re.compile(r" has volume 0 or its (?:tone|noise) off\b")


def built(name, tune, checked=False):
    """Makes a tune file from a tune that is written here as a YMXS structure,
    with ymxs-to-ymxr. Returns its path and the version in it (SPEC.md
    3.3.5). With checked, the tool may not report a warning, so the tune
    must follow the writing rules that YMXS checks (YMXS, SPEC.md 6.3;
    tools.md 7.2). Rule 5 is the exception. The player writes a period in
    silence as it writes any other, and the tunes here test the player."""
    code, out, err = ran([os.path.join(ROOT, "bin", "ymxs-to-ymxr"), "-silent"],
                         json.dumps(tune).encode())
    assert code == 0, err.decode()
    warned = [line for line in err.decode().splitlines()
              if ": warning: " in line and not IN_SILENCE.search(line)]
    assert not checked or not warned, "%s: %s" % (name, warned[0])
    at = os.path.join(tempfile.mkdtemp(), name + ".ymxr")
    with open(at, "wb") as f:
        f.write(out)
    return at, struct.unpack(">H", out[4:6])[0]


def unplaced(code, symbols):
    """Checks a start that does not set the place, on a timer that was not
    started before. The place must then be row 0 of its source (SPEC.md 4.1
    step 4).

    The tune is a YMXS structure with placeReset 0, which ymxs-to-ymxr
    writes as bit 5 at 0 (doc/ymxs.md). The model has the place at row 0,
    and check compares the player with it.
    """
    rows = 8
    def column(at, value):
        return [value if r == at else -1 for r in range(rows)]
    tune = {"format": "ymxs", "version": 3, "tunes": [{
        "title": "A start that moves no place", "composer": "",
        "writer": "68k/test/emu/test_ymxr.py", "rate": 50, "rows": rows,
        "repeat": 0,
        "sources": [{"name": "four rows", "repeat": 0, "values": [9, 10, 11, 12]}],
        "registers": {"r7": column(0, 56), "r0": column(0, 100)},
        "timerA": {"shape": column(0, 0), "target": column(0, 8),
                   "source": column(0, 1), "prescaler": column(0, 50),
                   "count": column(0, 200), "timerReset": column(0, 1),
                   "placeReset": column(0, 0)}}]}
    at = built("unplaced", tune)[0]
    frames = check(at, code, symbols)[0]
    return "a start that moves no place is at row 0: %d frames" % frames


def short_heads(code, symbols):
    """Checks every head that init can write for an effect (68k/player/play.S,
    ymxr_head2), on each of the four timers. A tune has a timer of each of
    these kinds, and four tunes have them on the timers in turn:

    - with starts and stops only, so that the source column decides, and
      with a source of two columns, whose kind init has to keep while it
      writes the heads
    - with counts as well, alone and with the control column
    - with a reset of the place, which sets the control column alone, and in
      a player with the lookup also with a remap
    - with a row that sets the target alone, which needs the complete head

    The player gets the constants of head_tests, as a link writes them. The
    first branch of each head after init is the one of the head that they
    select."""
    global SHORT_HEADS
    mapped = "ymxr_look" in symbols
    loop = ("a loop", [15, 13, 11, 9, 7, 5, 3, 1], 0)
    once = ("a source that plays once", [1 + r * 5 % 15 for r in range(40)], None)
    square = ("a square", [12, 0], 0)
    tone = ("a tone", [[10, 1], [20, 2], [30, 3]], 0)

    def start(source, target, mapping=0):
        return ("start", source, target, 50, 200, 1, 1, 0) + ((mapping,) if mapped else ())
    kinds = [
        lambda target: {0: start(1, target), 9: start(4, 14), 15: ("stop",),
                        18: start(3, target)},
        lambda target: {0: start(3, target), 5: ("retune", 50, 180, 0, 0),
                        9: ("retune", 64, 90, 0, 0), 14: start(1, target),
                        20: ("retune", 64, 100, 1, 0)},
        lambda target: {0: start(1, target, [1]), 7: ("retune", 50, 200, 0, 1),
                        16: start(2, target, [1]),
                        **({4: ("remap", 0), 12: ("remap", [1])} if mapped else {})},
        lambda target: {0: start(1, target), 8: ("retune", 50, 150, 0, 0),
                        17: start(3, target)}]
    # by the tests of a head, the offset and the first byte of its branch
    more = 4 if mapped else 0
    branches = {(): (4, 0x6A), ("count",): (4, 0x6B), ("control",): (8 + more, 0x6B),
                ("target", "count"): (12 + more, 0x6B)}
    frames = ticks = 0
    before, SHORT_HEADS = SHORT_HEADS, True
    try:
        for turn in range(4):
            # kind k is on effect (k + turn) & 3, and writes the volume of
            # voice A, B or C. One timer in each tune writes the noise period.
            on = {(k + turn) & 3: k for k in range(4)}
            timers = {"ADBC"[e]: kinds[k]((8, 9, 10, 6)[k]) for e, k in on.items()}
            made = effects_tune("Heads in turn %d" % turn, 24, [loop, once, square, tone], timers,
                                transformations=[("half", [v // 2 for v in range(32)])]
                                if mapped else None)
            at = built("heads", made)[0]
            with open(at, "rb") as f:
                file = f.read()
            # the control column alone, and the target alone, which no writer
            # of a tune makes (SPEC.md 6, rule 2(c))
            control, target = (EFFECT + 4 * ((k + turn) & 3) for k in (2, 3))
            file = edited(file, {(7, control + 2): 0xA0 | 4, (7, control + 3): 0,
                                 (5, target): 0x80 | 6})
            with open(at, "wb") as f:
                f.write(file)
            work = tempfile.mkdtemp()
            bound = bind(file, work)
            tests = head_tests(Tune(bound, work))
            machine = Machine(code, symbols, bound)
            assert machine.call("init", a0=FILE, a1=WORK + 0x100) == 0, "init rejects the tune"
            for e, k in on.items():
                needed = tuple(name for name in HEAD_TESTS if "%s%d" % (name, e) in tests)
                assert needed == ((), ("count",), ("control",), ("target", "count"))[k], \
                    "the timer of kind %d needs the tests %s" % (k, needed)
                offset, first = branches[needed]
                head = CODE + symbols["ymxr_tick%d_over" % e]
                found = next((at, machine.byte(head + at)) for at in range(4, 20, 4)
                             if machine.byte(head + at) & 0xFE == 0x6A)
                assert found == (offset, first), \
                    "effect %d has its branch %02x at %d, and the tests %s have %02x at %d" % (
                        e, found[1], found[0], needed, first, offset)
            played = check(at, code, symbols)
            frames, ticks = frames + played[0], ticks + played[1]
    finally:
        SHORT_HEADS = before
    return "the four heads on each of the four timers: %d frames, %d ticks" % (frames, ticks)


def effects_tune(title, rows, sources, timers, registers=None, repeat=0,
                 transformations=None, cuts=False, copies=False):
    """A tune as YMXS JSON, made from operations on timers. For each timer
    there is a dictionary from a row to a tuple: a start, a retune or a
    stop. The sources have numbers from 1, and each is (name, values,
    repeat row).

    - Without transformations the version is 5.
    - With transformations, a list of (name, entries), it is 7. A start
      then has its mapping after deferred, and ("remap", mapping) changes
      it. Mapping 0 is the identity. Any other is a list with one part for
      each value of the target: 0 for the identity, or the number of a
      table (YMXS, json.md 6.7).
    - With cuts the version is 8. A start has its cut, (first, last), after
      the mapping, and plays the whole table without one. ("recut", first,
      last) changes the cut (json.md 6.1).
    - With copies it is 9, with the same columns as 8. A start of source 0
      starts copy from frame, whose cut is its one row (YMXS, SPEC.md 3.8).

    A remap to mapping 0 in a tune without transformations also makes
    version 7.
    """
    cuts = cuts or copies
    remaps = any(op[0] == "remap" for ops in timers.values() for op in ops.values())
    keys = ("shape", "target", "source", "prescaler", "count", "timerReset",
            "placeReset", "deferred") + (("mapping",) if transformations or remaps or cuts
                                         else ()) \
        + (("first", "last") if cuts else ())

    def timer(ops):
        columns = {key: [-1] * rows for key in keys}
        for at, op in ops.items():
            if op[0] == "start":
                _, source, target, by, count, tr, pr, deferred = op[:8]
                for key, value in (("shape", 0), ("target", target), ("source", source),
                                   ("prescaler", by), ("count", count), ("timerReset", tr),
                                   ("placeReset", pr), ("deferred", deferred)):
                    columns[key][at] = value
                if transformations or remaps or cuts:
                    columns["mapping"][at] = op[8] if len(op) > 8 else 0
                if cuts:
                    whole = (0, len(sources[source - 1][1]) - 1 if source else 0)
                    columns["first"][at], columns["last"][at] = \
                        op[9] if len(op) > 9 and op[9] else whole
            elif op[0] == "recut":
                columns["shape"][at] = 4
                columns["first"][at], columns["last"][at] = op[1], op[2]
            elif op[0] == "retune":
                _, by, count, tr, pr = op
                for key, value in (("shape", 1), ("prescaler", by), ("count", count),
                                   ("timerReset", tr), ("placeReset", pr)):
                    columns[key][at] = value
            elif op[0] == "remap":
                columns["shape"][at] = 3
                columns["mapping"][at] = op[1]
            else:
                columns["shape"][at] = 2
        return columns
    tune = {"title": title, "composer": "", "writer": "68k/test/emu/test_ymxr.py",
            "rate": 50, "rows": rows, "repeat": repeat,
            "sources": [{"name": name, "repeat": rr, "values": values}
                        for name, values, rr in sources],
            "registers": ({"r7": [56] + [-1] * (rows - 1)} if registers is None
                          else registers)}
    if transformations or remaps or cuts:
        tune["transformations"] = [{"name": name, "entries": list(entries)}
                                   for name, entries in transformations or ()]
    for letter, ops in timers.items():
        tune["timer" + letter] = timer(ops)
    return {"format": "ymxs",
            "version": 9 if copies else 8 if cuts else 7 if transformations or remaps else 5,
            "tunes": [tune]}


# The tunes that cutting plays, each made once in a run (cut_cases).
_CUT_TUNES = []


def cut_cases():
    """The tunes that cutting plays, each as (title, path, deferred), with
    deferred set if a row defers a start. They have, in this order:

    - A cut that begins after row 0 and does not have the repeat row, with
      a reset of the place after a recut to the whole table. Also that
      reset for a source of one row that started with cut 0, on a timer
      with cuts. This tune does not have a source of several columns.
    - Starts at the running row, inside a cut and outside it.
    - A source that plays once. It stops at the last row of the cut, and a
      select starts it again at that row.
    - A square, a source of one row and a counted source, each with a cut,
      a recut to the whole table and one back, and a reset of the place of
      the source of one row after its recut.
    - A recut on a stopped timer, whose cut the next start uses.
    - Starts with the whole table after a cut, each with a reset of the
      place. Also recuts of a loop and a square that started with the whole
      table, that of the square first to its two rows and then to one.
    - Deferred starts with a cut, one at row L + 1 of the running cut and
      one at the first row of its cut. Between them is a recut on the
      handler to which the first one has switched.
    - Deferred starts between a cut and the whole table.
    - Recuts while a start is pending, on the general handler and on a
      square. For a pending square, one recut moves the start from row 0
      to row 1, and another from row 1 to row 0.
    - Marked and counted sources of two and three columns, with a cut, and
      marked ones with the whole table, which a recut moves to the counted
      handler.
    - Starts with a mapping and a cut, of a marked source, a counted one
      and a square. Also remaps with a cut to and from the identity, and
      recuts on a lookup handler, beside a timer that maps a source with
      the whole table.
    - Deferred starts with a mapping and a cut, and of two columns, with a
      recut while they are pending.
    - Deferred starts with a mapping and the whole table, of marked
      sources, a counted one and a square, with a recut after the switch.
    - Deferred starts after the end of a source that a deferred start had
      started, with a recut after each second one.
    - Recuts on the two timers that share a control register.
    - A source that plays once, which following follows, with a recut to a
      longer cut on its running timer and one after its end (#473, rule 2
      of stage 2c).
    - The same with a recut to a shorter cut, and a select after the end.

    YMXS warns about three of them (YMXS, SPEC.md 6.3): the third and the
    last retune an idle timer, and the fifth recuts one. The others follow
    the writing rules, except that Timer C writes the noise period in the
    tenth while no voice has noise (rule 5)."""
    if _CUT_TUNES:
        return _CUT_TUNES
    loop = ("loop of eight", [15, 14, 13, 12, 11, 10, 9, 8], 2)
    fall = ("fall", list(range(15, -1, -1)), None)
    six = ("six", [1, 2, 3, 4, 5, 6], 0)
    square = ("square", [15, 0], 0)
    held = ("one row", [11], 0)
    counted = ("counted", [200, 150, 100, 50, 25], 1)
    wave = ("wave", [1, 3, 5, 7, 9], 0)
    brief = ("brief", [6, 7, 8, 9, 1, 2, 3], None)
    slow, quick = (200, 200), (50, 100)

    tone = ("tone", [[10, 1], [20, 2], [30, 3], [40, 4], [50, 5]], 0)
    tones = ("tones", [[60, 6], [70, 7], [80, 8], [90, 9]], 1)
    voice = ("voice", [[1, 1, 15], [2, 1, 12], [3, 2, 9], [4, 2, 6], [5, 3, 3], [6, 3, 0]], 1)
    envelope = ("envelope", [[10, 200], [20, 150], [30, 100], [40, 50]], 0)
    keys = ("keys", [200, 100, 50, 25, 130], 2)
    noise = ("noise", [[4, 10], [8, 12], [12, 14], [16, 15], [20, 13]], 1)
    V10, V5 = ([k * n // 15 for k in range(16)] for n in (10, 5))
    maps = [("V10", V10), ("V5", V5), ("keys", [k % 32 for k in range(256)])]

    def start(source, cut=None, target=8, rate=slow, tr=1, pr=1, deferred=0, mapping=0):
        return ("start", source, target, rate[0], rate[1], tr, pr, deferred, mapping, cut)

    def remap(mapping):
        return ("remap", mapping)

    def recut(first, last):
        return ("recut", first, last)
    cases = [
        ("place resets for a cut starting after row 0 that excludes the repeat row,"
         " after a recut to the whole table and for a one-row source under cut 0",
         [loop, held],
         {"A": {0: start(1, (3, 6)), 5: ("retune", 200, 200, 0, 1), 7: recut(1, 5),
                11: ("retune", 200, 200, 0, 1), 14: recut(0, 7),
                16: ("retune", 200, 200, 0, 1)},
          "D": {0: start(1, (2, 5), target=9), 4: start(2, (0, 0), target=9),
                6: ("retune", 200, 200, 0, 1)}}),
        ("starts at the running row, inside a cut and outside it", [loop, six],
         {"A": {0: start(1), 3: start(2, (1, 4), pr=0), 6: start(1, (5, 7), pr=0),
                9: start(2, (0, 2), pr=0)}}),
        ("a source that plays once under a cut, started again by a select", [fall],
         {"A": {0: start(1, (4, 9), rate=quick), 8: ("retune", 50, 100, 1, 0),
                12: recut(2, 12), 13: ("retune", 50, 100, 1, 0)}}, "warned"),
        ("a square, one row and a counted source under a cut, recut to the whole table",
         [square, held, counted],
         {"A": {0: start(1, (1, 1)), 3: recut(0, 1), 6: recut(0, 0), 9: recut(1, 1)},
          "B": {0: start(3, (2, 4), target=11), 4: recut(0, 4), 8: recut(1, 3)},
          "D": {0: start(2, (0, 0), target=9), 5: recut(0, 0),
                8: ("retune", 200, 200, 0, 1)}}),
        ("a recut on a stopped timer, read by the start after it", [loop, six],
         {"A": {0: start(1, (2, 5)), 3: ("stop",), 5: recut(1, 3), 7: start(2, (1, 3)),
                10: start(1, (4, 7), pr=0)}}, "warned"),
        ("starts under the whole table after a cut, each place reset after, and recuts of a"
         " loop and a square started under it", [loop, held, counted, square],
         {"A": {0: start(1, (3, 6)), 4: start(1), 6: ("retune", 200, 200, 0, 1),
                15: recut(2, 5)},
          "C": {0: start(4, target=10), 5: recut(0, 1), 9: recut(1, 1)},
          "B": {0: start(3, (2, 4), target=11), 4: start(3, target=11),
                7: ("retune", 200, 200, 0, 1)},
          "D": {0: start(2, (0, 0), target=9), 3: start(2, target=9),
                5: ("retune", 200, 200, 0, 1)}}),
        ("deferred starts under a cut, at L + 1 of the running cut and at the cut's first"
         " row, and a recut between them", [loop, six],
         {"A": {0: start(1, (2, 5)), 3: start(2, (1, 4), pr=0, deferred=1), 7: recut(0, 3),
                9: start(1, (3, 6), pr=0, deferred=1), 15: start(2, (2, 4), deferred=1)}}),
        ("deferred starts between a cut and the whole table", [loop, six, fall],
         {"A": {0: start(1, (2, 5)), 3: start(2, pr=0, deferred=1),
                8: start(1, (2, 4), pr=0, deferred=1)},
          "D": {0: start(3, (3, 8), target=9, rate=quick),
                1: start(2, (0, 3), target=9, rate=quick, pr=0, deferred=1)}}),
        ("recuts while a start is pending: the hook and the armed place move",
         [loop, six, square],
         {"A": {0: start(1), 2: start(2, (0, 3), pr=0, deferred=1), 3: recut(0, 2),
                8: start(1, pr=0, deferred=1), 9: recut(1, 4), 14: start(2, (2, 5))},
          "B": {0: start(3, target=9), 2: start(1, (1, 6), target=9, pr=0, deferred=1),
                3: recut(1, 1)},
          "D": {0: start(1, target=10), 2: start(3, target=10, pr=0, deferred=1),
                3: recut(0, 0), 7: start(1, (0, 2), target=10),
                8: start(3, target=10, tr=0, pr=0, deferred=1), 9: recut(0, 1)}}),
        ("sources of two and three columns under a cut and under the whole table, recut, and a"
         " place's reset", [tone, voice, envelope, noise],
         {"A": {0: start(1, (1, 3), target=14), 4: recut(0, 2),
                7: ("retune", 200, 200, 0, 1), 10: recut(0, 4), 12: start(1, target=14),
                14: recut(1, 3)},
          "B": {0: start(2, (2, 4), target=18), 5: recut(1, 3), 9: recut(0, 5),
                12: start(2, target=18), 14: recut(1, 4)},
          "C": {0: start(4, (2, 4), target=24), 3: recut(0, 3),
                6: start(4, (1, 2), target=24, pr=0)},
          "D": {0: start(3, (1, 2), target=20), 4: recut(0, 3), 8: recut(2, 3)}}),
        ("starts through a transformation under a cut, remaps under it, and recuts, beside a"
         " timer that maps a source under the whole table", [loop, keys, square, six],
         {"A": {0: start(1, (2, 5), mapping=[1]), 4: remap([2]), 7: remap(0),
                9: remap([1]), 12: recut(1, 6)},
          "B": {0: start(2, (1, 3), target=9, mapping=[3]), 5: recut(0, 4), 9: remap([3])},
          "C": {0: start(4, target=11, mapping=[2]), 6: remap([1])},
          "D": {0: start(3, target=10, mapping=[1]), 3: recut(1, 1), 7: recut(0, 1)}}, maps),
        ("deferred starts under a cut through a transformation and of two columns, recut while"
         " pending", [loop, six, tone, tones],
         {"A": {0: start(1, mapping=[1]), 2: start(2, (0, 3), pr=0, deferred=1, mapping=[2]),
                3: recut(0, 2), 9: start(1, (2, 5), deferred=1, mapping=[1])},
          "B": {0: start(3, target=15), 2: start(4, (1, 3), target=15, pr=0, deferred=1),
                3: recut(0, 2)}}, maps[:2]),
        ("deferred starts through a transformation under the whole table, each recut after its"
         " switch, and a second one", [loop, keys, square, tone, tones],
         {"A": {0: start(1, rate=quick), 2: start(1, deferred=1, mapping=[1]),
                5: recut(0, 5), 8: start(1, deferred=1, mapping=[2]), 15: recut(2, 4)},
          "B": {0: start(1, target=9, rate=quick),
                2: start(2, target=9, deferred=1, mapping=[3]), 5: recut(1, 3)},
          "C": {0: start(4, target=16, rate=quick),
                2: start(5, target=16, deferred=1, mapping=[0, 1]), 5: recut(0, 2)},
          "D": {0: start(1, target=10, rate=quick),
                2: start(3, target=10, deferred=1, mapping=[1]), 5: recut(1, 1)}}, maps),
        ("a deferred start after a deferred switch to a source that has halted, then another"
         " and a recut", [wave, brief],
         {"A": {0: start(1, rate=(50, 90)), 2: start(2, rate=(50, 90), deferred=1),
                3: start(1, rate=(50, 60), deferred=1), 9: start(1, rate=(50, 90), deferred=1),
                15: recut(0, 2)},
          "B": {0: start(1, target=9, rate=(50, 60)),
                2: start(2, (0, 2), target=9, rate=(50, 120), tr=0, deferred=1),
                9: start(1, target=9, rate=(50, 90), deferred=1),
                10: start(1, target=9, rate=(50, 90), deferred=1), 11: recut(4, 4)},
          "D": {0: start(1, target=10, rate=(50, 60)),
                2: start(2, target=10, rate=(50, 120), tr=0, deferred=1),
                9: start(1, target=10, rate=(50, 90), deferred=1),
                10: start(2, target=10, rate=(50, 90), deferred=1), 11: recut(4, 4)}}),
        ("recuts on the timers that share a control register", [loop, six],
         {"C": {0: start(1, (3, 7), target=9), 4: recut(2, 4)},
          "D": {0: start(2, (1, 5), target=10, rate=quick), 3: recut(0, 2), 6: recut(3, 5)}}),
        ("a recut that lengthens a followed source, then a recut past the first halt", [fall],
         {"A": {0: start(1, (2, 5)), 2: recut(0, 12), 6: recut(0, 9)}}, 12),
        ("a recut that shortens a followed source, then a recut and a select after its halt",
         [fall], {"A": {0: start(1, (2, 12)), 2: recut(0, 4), 5: recut(0, 9),
                        7: ("retune", 200, 200, 1, 0)}}, 12, "warned"),
    ]
    for title, sources, timers, *more in cases:
        through = next((one for one in more if isinstance(one, list)), None)
        rows = next((one for one in more if isinstance(one, int)), 18)
        tune = effects_tune(title, rows, sources, timers, cuts=True, transformations=through)
        at, version = built(re.sub(r"[^a-z0-9]+", "-", title), tune,
                            checked="warned" not in more)
        assert version == CUT, "%s: ymxs-to-ymxr wrote version %d" % (title, version)
        deferred = any(op[0] == "start" and op[7] for ops in timers.values()
                       for op in ops.values())
        _CUT_TUNES.append((title, at, deferred))
    return _CUT_TUNES


def cutting(code, symbols):
    """Plays the tunes of cut_cases, which have starts, recuts and resets of
    the place with a cut. It compares every tick with the model and every
    frame with the record of the reader (SPEC.md 1.11, 4.3.2, 5.1)."""
    played = 0
    for title, at, _ in cut_cases():
        try:
            frames, ticks = check(at, *played_on(at, code, symbols), kit=True)[:2]
        except AssertionError as e:
            raise AssertionError("%s: %s" % (title, e))
        assert ticks, "%s: no tick" % title
        played += 1
    return ("cuts: %d tunes, every tick against the model and every frame against the"
            " reader's record" % played)


# The tunes that copying plays, each made once in a run (copy_cases).
_COPY_TUNES = []


def copy_cases():
    """The tunes with copy from frame that copying plays, each as (title,
    path) (SPEC.md 3.1.7, 4.8, rule 2(j)). The rows set each register on
    which copy from frame runs. The tunes have:

    - a register for each kind of handler
    - targets of two and three registers
    - copy from frame that replaces a source and is replaced by one, in the
      frame and by a deferred start without a reset of the place, with a
      recut to its one row, a deferred start after that, a stop and a new
      start
    - copy from frame beside a source with a mapping, on a timer that is
      remapped to mapping 0
    - copy from frame with mappings, with remaps and a deferred start,
      beside a source with a mapping"""
    if _COPY_TUNES:
        return _COPY_TUNES

    def start(source, target, by, count, tr=1, pr=1, deferred=0, mapping=0):
        return ("start", source, target, by, count, tr, pr, deferred, mapping)

    def registers(rows, sets):
        out = {}
        for name, by_row in sets.items():
            out[name] = [by_row.get(r, -1) for r in range(rows)]
        return out
    cases = [
        ("copy from frame on a register of each kind of handler", 20, 10, [],
         {"A": {0: start(0, 0, 16, 96), 10: start(0, 0, 16, 96)},
          "B": {0: start(0, 8, 4, 150), 10: start(0, 8, 4, 150)},
          "C": {0: start(0, 20, 50, 100), 10: start(0, 20, 50, 100)},
          "D": {0: start(0, 18, 64, 200), 10: start(0, 18, 64, 200)}},
         {"r0": {0: 100, 3: 150, 7: 0, 12: 220, 16: 5},
          "r8": {0: 15, 5: 9, 9: 31, 13: 0, 17: 12},
          "r11": {0: 30, 4: 0, 8: 255, 14: 77}, "r12": {0: 2, 4: 9, 11: 0},
          "r2": {0: 40, 2: 0, 6: 255}, "r3": {0: 1, 6: 15, 15: 0},
          "r9": {0: 14, 2: 16, 10: 3}, "r13": {0: 8, 6: 12}, "r7": {0: 56}}, None),
        ("copy from frame on targets of two and three registers", 16, 8, [],
         {"A": {0: start(0, 14, 16, 96), 8: start(0, 14, 16, 96)},
          "B": {0: start(0, 23, 4, 150), 8: start(0, 23, 4, 150)},
          "C": {0: start(0, 21, 50, 100), 8: start(0, 21, 50, 100)},
          "D": {0: start(0, 7, 64, 200), 8: start(0, 7, 64, 200)}},
         {"r0": {0: 10, 3: 0, 9: 200}, "r1": {0: 1, 5: 0, 12: 15},
          "r9": {0: 7, 4: 20}, "r6": {0: 0, 2: 31, 11: 5},
          "r11": {0: 1, 6: 128}, "r12": {0: 0, 6: 3}, "r13": {0: 10, 3: 14, 13: 8},
          "r7": {0: 56, 4: 7, 10: 63}}, None),
        ("copy from frame replaced and replacing, at the frame and deferred, and recut",
         24, 0,
         [("loop of three", [9, 6, 3], 0), ("bytes", [200, 100], 0),
          ("tone", [[0, 1], [128, 2], [64, 3]], 0), ("square", [12, 0], 0)],
         {"A": {0: start(0, 8, 4, 150), 3: start(1, 8, 4, 150, 0, 0, 1),
                6: start(0, 8, 4, 150, 0, 0, 1), 9: ("recut", 0, 0),
                11: start(4, 8, 4, 150, 0, 0, 1), 14: start(0, 8, 16, 96),
                17: ("stop",), 19: start(0, 8, 16, 96, 1, 0)},
          "B": {0: start(0, 12, 50, 100), 4: start(2, 12, 50, 100, 0, 0, 1),
                8: start(0, 12, 50, 100, 0, 0, 1), 12: ("recut", 0, 0),
                13: start(2, 12, 50, 100, 0, 0, 1), 18: start(0, 12, 50, 100)},
          "D": {0: start(0, 15, 64, 200), 5: start(3, 15, 64, 200, 0, 0, 1),
                10: start(0, 15, 64, 200, 0, 1, 1), 15: ("recut", 0, 0),
                16: start(3, 15, 64, 200, 0, 0, 1), 20: start(0, 15, 64, 200, 1, 0)}},
         {"r7": {0: 56}, "r8": {0: 20, 1: 7, 2: 31, 7: 11, 8: 2, 10: 4, 15: 30, 16: 1,
                                18: 25, 20: 13, 22: 6},
          "r12": {0: 3, 1: 9, 2: 130, 9: 0, 10: 77, 12: 250, 19: 1, 21: 66},
          "r2": {0: 50, 1: 0, 3: 255, 12: 7, 13: 0, 14: 128, 21: 33, 23: 0},
          "r3": {0: 2, 1: 9, 3: 15, 12: 0, 14: 4, 21: 6, 23: 11}}, None),
        ("copy from frame beside a mapped source, its timer remapped to mapping 0", 16, 0,
         [("loop of four", [15, 12, 9, 6], 0)],
         {"A": {0: start(1, 9, 16, 96, mapping=[1]), 8: ("remap", 0), 12: ("remap", [1])},
          "B": {0: start(0, 10, 4, 150), 6: ("remap", 0), 9: start(0, 10, 4, 150, 0, 0)}},
         {"r7": {0: 56}, "r10": {0: 9, 2: 31, 5: 0, 7: 14, 11: 3, 14: 22}},
         [("halves", [v // 2 for v in range(32)])]),
        ("copy from frame through transformations, remapped, deferred and beside a"
         " mapped source", 16, 0,
         [("loop of four", [15, 12, 9, 6], 0)],
         {"A": {0: start(0, 13, 16, 96, mapping=[1]), 4: ("remap", [4]), 8: ("remap", 0),
                12: ("remap", [1])},
          "B": {0: start(0, 12, 50, 100, mapping=[2]), 6: start(0, 12, 50, 100, 0, 0),
                10: start(0, 12, 50, 100, 0, 0, mapping=[2])},
          "C": {0: start(1, 8, 64, 200, mapping=[3])},
          "D": {0: start(0, 18, 4, 150), 5: start(0, 18, 4, 150, 0, 0, 1, [0, 0, 5]),
                11: ("remap", 0)}},
         {"r7": {0: 56}, "r13": {0: 3, 2: 9, 5: 14, 9: 0, 13: 7},
          "r12": {0: 200, 3: 17, 7: 0, 11: 99, 14: 255},
          "r2": {0: 40, 4: 0, 8: 250}, "r3": {0: 5, 6: 12},
          "r9": {0: 30, 3: 7, 7: 16, 12: 1}},
         [("down", [15 - v for v in range(16)]), ("bytes down", [255 - v for v in range(256)]),
          ("volume down", [31 - v for v in range(32)]), ("half", [v // 2 for v in range(16)]),
          ("volume half", [v // 2 for v in range(32)])])]
    for title, rows, repeat, sources, timers, sets, through in cases:
        tune = effects_tune(title, rows, sources, timers, registers=registers(rows, sets),
                            repeat=repeat, transformations=through, copies=True)
        at, version = built(re.sub(r"[^a-z0-9]+", "-", title), tune)
        assert version == COPY, "%s: ymxs-to-ymxr wrote version %d" % (title, version)
        _COPY_TUNES.append((title, at))
    return _COPY_TUNES


_NEAR_STARTS = []


def near_starts():
    """A tune for -near whose deferred starts leave the timer running and
    change its prescaler, as (title, path) in a list.

    The tick that reads the last row of the running source comes within G
    before the play call in which each start is armed. The call then does
    the start itself (buffer.S, ymxr_ptailn). The count that is left in the
    timer continues with the new prescaler: 200 instead of 10 on Timer A,
    and 10 instead of 50 on Timer B.

    Each start is of a source that plays once. If the model placed the
    first tick a whole period after the call, its end on Timer A would come
    a frame too late. If it left out the change of the prescaler, the end
    on Timer B would come a frame too early. The deferred start on Timer A
    after that end happens in the frame, because the timer is stopped."""
    if _NEAR_STARTS:
        return _NEAR_STARTS
    title = "deferred starts that change the prescaler of a running timer near a frame"
    tune = effects_tune(title, 24, [("one row", [11], 0), ("fall", [15, 12, 9, 6], None),
                                    ("long fall", [15 - k % 16 for k in range(51)], None)],
                        {"A": {0: ("start", 1, 8, 10, 250, 1, 1, 0),
                               1: ("start", 2, 8, 200, 100, 0, 1, 1),
                               3: ("start", 1, 8, 10, 250, 1, 1, 1)},
                         "B": {0: ("start", 1, 9, 50, 100, 1, 1, 0),
                               4: ("start", 3, 9, 10, 200, 0, 1, 1)}})
    at, version = built(re.sub(r"[^a-z0-9]+", "-", title), tune)
    assert version == WRITTEN, "%s: ymxs-to-ymxr wrote version %d" % (title, version)
    _NEAR_STARTS.append((title, at))
    return _NEAR_STARTS


# The tunes in a file of ym/ticked, by its name, each made once in a run.
_TICKED = {}


def ticked_tunes(name):
    """The tunes in ym/ticked/<name>.json, as (title, path) in a list."""
    if name not in _TICKED:
        with open(os.path.join(ROOT, "ym", "ticked", name + ".json")) as f:
            text = f.read()
        at, tunes = 0, []
        while text[at:].strip():
            tune, end = json.JSONDecoder().raw_decode(text[at:])
            at += end + 1
            title = tune["tunes"][0]["title"]
            path, version = built(re.sub(r"[^a-z0-9]+", "-", title), tune)
            assert version == (CUT if "cut" in title else MAPPED), \
                "%s: ymxs-to-ymxr wrote version %d" % (title, version)
            tunes.append((title, path))
        _TICKED[name] = tunes
    return _TICKED[name]


_NEAR_SWITCHES = []


def near_switches():
    """A tune whose deferred starts switch 96 cycles after a play call, in a
    frame whose row writes the same timer, as (title, path) in a list.

    Three periods of the timers are 48 cycles longer than a frame. The
    running source has six rows, so it ends two frames after its start. A
    start that is armed in an odd row therefore has its switch in the tick
    just after the call for the next row. With every G that the tools
    write, the call does that switch before the writes of the row
    (buffer.S, ymxr_pnatonce), and the later ticks of the timer come up to
    G earlier. The starts leave the timer running.

    The rows after the starts write in turn:

    - Timer A: the same rate, another count, a reset of the place, and a
      reset of the timer and the place.
    - Timer B: a start without a reset, one that resets the place, one that
      resets both, and one of a source that plays once.
    - Timer C: another deferred start.
    - Timer D: another prescaler, the first prescaler again, and a stop."""
    if _NEAR_SWITCHES:
        return _NEAR_SWITCHES
    title = "deferred switches just past a call whose row writes the timer"

    def start(source, target, tr, pr, deferred=0):
        return ("start", source, target, 200, 82, tr, pr, deferred)

    def pairs(target, *ops, first=1):
        # a start, and then a deferred one in each odd row with one of the
        # operations after it
        rows = {0: start(first, target, 1, 1)}
        for k in range(16):
            rows[2 * k + 1] = start(first + 1 - k % 2, target, 0, 1, 1)
            rows[2 * k + 2] = ops[k % len(ops)]
        return rows

    def rate(by, count, tr=0, pr=0):
        return ("retune", by, count, tr, pr)
    timers = {
        "A": pairs(8, rate(200, 82), rate(200, 83), rate(200, 82, 0, 1), rate(200, 82, 1, 1)),
        "B": pairs(9, start(1, 9, 0, 0), start(2, 9, 0, 1), start(1, 9, 1, 1),
                   start(3, 9, 0, 1), start(1, 9, 1, 1)),
        "C": pairs(10, start(1, 10, 0, 1, 1), start(2, 10, 0, 1, 1)),
        "D": pairs(12, rate(100, 164), rate(200, 82), first=4),
    }
    for at in range(24, 33, 4):
        timers["D"].update({at: start(4, 12, 1, 1), at + 1: start(5, 12, 0, 1, 1),
                            at + 2: ("stop",)})
        timers["D"].pop(at + 3, None)
    tune = effects_tune(title, 36, [("six", [1, 2, 3, 4, 5, 6], 0),
                                    ("six two", [10, 11, 12, 13, 14, 15], 0),
                                    ("once", [15, 14, 13, 12, 11, 10, 9, 8], None),
                                    ("bytes", [10, 20, 30, 40, 50, 60], 0),
                                    ("bytes two", [110, 120, 130, 140, 150, 160], 0)], timers)
    at, version = built(re.sub(r"[^a-z0-9]+", "-", title), tune)
    assert version == WRITTEN, "%s: ymxs-to-ymxr wrote version %d" % (title, version)
    _NEAR_SWITCHES.append((title, at))
    return _NEAR_SWITCHES


_LATE_CALLS = []


def late_calls():
    """Three tunes for -neara, in which a call comes at the tick of a switch,
    as (title, path) in a list. A deferred start on Timer A resets the
    timer and the place. Its switch comes 96 cycles after the play call of
    the second row after it.

    - In the first tune the row after the switch sets another count, on the
      timer that the latched tick has started.
    - In the second one a row sets another count on Timer D in the frame of
      the switch. A tick of Timer D comes 48 cycles after the play call, so
      before the tick of the switch. A call at that switch comes after
      both. The model still has the row before it for Timer D, and the run
      ends there (NearModel.slip).
    - In the third one that row starts a source that plays once, with a
      reset of the timer and the place. The tick is then the last one of
      the source before it."""
    if _LATE_CALLS:
        return _LATE_CALLS

    def start(source, target, tr, pr, deferred=0):
        return ("start", source, target, 200, 82, tr, pr, deferred)
    rate = ("retune", 200, 83, 0, 0)
    sources = [("six", [1, 2, 3, 4, 5, 6], 0), ("six two", [10, 11, 12, 13, 14, 15], 0),
               ("once", [15, 14, 13, 12, 11, 10, 9, 8], None)]
    switches, late, again = {}, {}, {}
    for k in range(0, 36, 6):
        switches.update({k: start(1, 8, 1, 1), k + 1: start(2, 8, 1, 1, 1)})
        late.update({k + 1: start(1, 10, 1, 1), k + 2: rate})
        again.update({k + 1: start(3, 10, 1, 1), k + 2: start(3, 10, 1, 1)})
    for title, timers in (
            ("a count after a deferred start that resets the timer at a late call",
             {"A": {**switches, **{k + 3: rate for k in range(0, 36, 6)}}}),
            ("a count past a tick that comes before a late call", {"A": switches, "D": late}),
            ("a start past a tick that comes before a late call", {"A": switches, "D": again})):
        used = sources if "start past" in title else sources[:2]
        at, version = built(re.sub(r"[^a-z0-9]+", "-", title),
                            effects_tune(title, 36, used, timers))
        assert version == WRITTEN, "%s: ymxs-to-ymxr wrote version %d" % (title, version)
        _LATE_CALLS.append((title, at))
    return _LATE_CALLS


def pending_rows():
    """The tunes in ym/ticked/pending-rows.json, as (title, path) in a list.
    They have deferred starts with a row that writes the running timer
    before the switch.

    The count and the select in such a row are for the running timer
    (SPEC.md 4.8). The switch then comes in another tick, which the model
    predicts again (buffer.S, ymxr_mprate). After it, the timer runs with
    the count of the start until a row writes one.

    The tunes have a shorter and a longer count, a prescaler, a reset of
    the timer and of the place, a row and a start after the switch, a
    running source that plays once, a start that is replaced and one that
    is dropped while it is pending, a recut between two counts, a source
    that plays once with a cut of its first rows, and the gap. After the
    last end each timer has a remap, which reads the select."""
    return ticked_tunes("pending-rows")


def dropped_starts():
    """The tunes in ym/ticked/dropped-starts.json, as (title, path) in a list.
    They have a row that drops a deferred start before its switch, and
    another deferred start after the end of the source that this row or a
    later one started.

    The model continues to follow the running timer from the anchor of the
    dropped start (buffer.S, ymxr_mdrop). So it knows that end, and the
    last start happens in the frame.

    The start is dropped by a start of a source that plays once or repeats,
    and by a stop. This is after a row that wrote the rate, beside a
    running source that plays once, after a switch, and with a cut and a
    recut. In the last tune Timer D drops it by a start that resets the
    timer and the place."""
    return ticked_tunes("dropped-starts")


# The tunes of sweep_cases, each made once in a run, and for each path the
# length of a frame in MFP cycles.
_SWEEPS = []
SWEEP_LENGTH = {}


def sweep_cases():
    """The tunes of -timed in which a tick moves through the play call, as
    (title, path) in a list. Those that need the lookup are only there with
    -map.

    A tick comes every 49,200 MFP cycles, 200 times 246. A frame is longer
    than that by 1 cycle divided by the number of rows in the loop, and at
    least by a quarter. So each time that a row of the loop comes back, its
    tick is 3.3 CPU cycles earlier in the call, which is less than an
    instruction. For the deferred starts, with loops of 8 and 16 rows, it
    is 6.5 and 13 cycles. The rows of the loop start, remap, recut or
    retune the timer with two sources or two targets in turn, so that a
    tick between any two writes of the operation would read values of both.
    Row 0 starts the timer with a count that is one higher, and row 1 sets
    it back. The first ticks therefore come after the end of the call.

    A start that resets the timer determines when the later ticks come.
    Those starts, and the stops, are 1, 2 and up to 76 frames after the
    start before, with a frame that is 1.6 cycles longer. The tick is then
    5 CPU cycles earlier each time.

    A deferred start happens in the tick that reads the last row. The run
    has G at 0, which leaves out the test for such a tick near the call
    (BINARIES.md 2.12). -near checks that test. The timer of these tunes
    has three ticks in two frames. The tick inside the call reads another
    row, and the last row comes in the middle of a frame.

    For copy from frame, one tune has rows that only set the register of
    the ticks. The other has rows that set R8 and R9, of which the ticks
    write one and the call writes the other. The buffered player sets the
    frame values of a row before it writes a register, which SPEC.md 4.4
    allows. So a tick between the two writes R9 of the row before the call
    writes R8 of it (PlacedTicks)."""
    if _SWEEPS:
        return _SWEEPS
    one, two = ("one", [1, 2, 3, 4, 5], 0), ("two", [11, 12, 13, 14, 15], 0)
    alike, like = ("alike", [7, 1, 7, 3], 0), ("like", [7, 9, 7, 4], 0)
    square, other = ("square", [15, 0], 0), ("square two", [13, 2], 0)
    held = ("one row", [11], 0)
    tone = ("tone", [[10, 1], [20, 2], [30, 3], [40, 4], [50, 5]], 0)
    tones = ("tone two", [[60, 6], [70, 7], [80, 8], [90, 9]], 0)
    voice = ("voice", [[1, 1, 15], [2, 1, 12], [3, 2, 9], [4, 2, 6]], 0)
    voices = ("voice two", [[5, 3, 3], [6, 3, 1], [7, 4, 2], [8, 4, 5]], 0)
    counted = ("counted", [200, 150, 100, 50, 25], 0)
    counts = ("counted two", [10, 60, 110, 160, 210], 0)
    four, six = ("four", [1, 2, 3, 4], 0), ("six", [1, 2, 3, 4, 5, 6], 0)
    sixes = ("six two", [10, 11, 12, 13, 14, 15], 0)
    maps = [("V10", [k * 10 // 15 for k in range(16)]),
            ("V5", [k * 5 // 15 for k in range(16)])]

    def start(source, target=8, pr=0, tr=0, deferred=0, mapping=0, cut=None, count=246):
        return ("start", source, target, 200, count, tr, pr, deferred, mapping, cut)

    def late(source, target=8, mapping=0):
        return start(source, target, pr=1, deferred=1, mapping=mapping, count=164)

    def through(*ops, first=None):
        """The operations for a timer in a loop from row 2 on, with None for a
        row without one. first is for row 0, or else it is the first
        operation. Row 1 sets the count."""
        first = first or ops[0]
        count = first[4]
        rows = {0: first[:4] + (count + 1,) + first[5:], 1: ("retune", 200, count, 0, 0)}
        rows.update((k, op) for k, op in enumerate(ops, 2) if op)
        return rows, len(ops) + 2, 2, max(1 / len(ops), 0.25)

    def apart(*ops):
        """The operations for a timer in turn, each n frames after the one
        before, with n from 1 to 76."""
        ats = [n * (n + 1) // 2 for n in range(77)]
        return {at: ops[n % len(ops)] for n, at in enumerate(ats)}, ats[-1] + 1, 0, 1.6

    def beside():
        """The operations for a timer that defers a start two frames after
        each reset of the timer and the place. In turn with the resets
        there are stops, each with a start one frame later that does not
        set the place. They are 4, 6 and up to 98 frames after the row
        before."""
        rows, at = {0: start(1, pr=1, tr=1, count=164)}, 0
        for n in range(4, 100, 2):
            at += n
            if n % 4:
                rows[at] = ("stop",)
                at += 1
                rows[at] = start(1 + n // 4 % 2, tr=1, count=164)
            else:
                rows[at] = ("retune", 200, 164, 1, 1)
                rows[at + 2] = late(1 + n // 4 % 2, 9 - n // 4 % 2)
        return rows, at + 5, 0, 1.2

    again = ("retune", 200, 246, 0, 1)
    cases = [
        ("starts that reset the place", [one, two],
         {"A": through(start(1, pr=1), start(2, 9, pr=1))}),
        ("starts that keep the place", [one, two], {"A": through(start(1), start(2, 9))}),
        ("starts of two sources alike on one target", [alike, like],
         {"A": through(start(1, pr=1), None, start(2, pr=1), None)}),
        ("starts of a square", [square, other], {"A": through(start(1), start(2, 9))}),
        ("starts of a square and a loop", [square, one],
         {"A": through(start(1), start(2, 9))}),
        ("starts of one row and a loop", [held, one], {"A": through(start(1), start(2, 9))}),
        ("starts of two columns", [tone, tones], {"A": through(start(1, 14), start(2, 15))}),
        ("starts of three columns", [voice, voices],
         {"A": through(start(1, 18), start(2, 19))}),
        ("starts of a counted source", [counted, counts],
         {"A": through(start(1, 0), start(2, 2))}),
        ("starts and retunes", [one, two],
         {"A": through(start(1), again, start(2, 9), again)}),
        ("starts on two timers", [one, two, four, six],
         {"A": through(start(1), start(2, 9)), "D": through(start(3, 10), start(4, 10))}),
        ("starts that reset the timer", [one, two],
         {"A": apart(start(1, pr=1, tr=1), start(2, 9, pr=1, tr=1))}),
        ("stops and starts", [one, two],
         {"A": apart(start(1, pr=1, tr=1), ("stop",), start(2, 9, pr=1, tr=1), ("stop",))}),
        ("deferred starts", [four, six, sixes],
         {"A": through(late(2), None, late(3, 9), None, late(3, 9), None, late(2), None,
                       first=start(1, count=164))}),
        ("deferred starts of a square", [square, other],
         {"A": through(late(2, 9), None, None, None, late(1), None, None, None,
                       first=start(1, count=164))}),
        ("resets and stops beside deferred starts", [four, ("four two", [12, 13, 14, 15], 0)],
         {"A": beside()}),
    ]
    if MAP:
        cases += [
            ("starts under a cut", [one, two],
             {"A": through(start(1, cut=(0, 3)), start(2, 9, cut=(0, 3)))}, dict(cuts=True)),
            ("starts through a transformation", [one, two],
             {"A": through(start(1, mapping=[1]), start(2, 9, mapping=[2]))},
             dict(transformations=maps)),
            ("deferred starts through a transformation", [four, six, sixes],
             {"A": through(late(2, mapping=[1]), None, late(3, 9, mapping=[2]), None,
                           late(3, 9, mapping=[1]), None, late(2, mapping=[2]), None,
                           first=start(1, count=164))}, dict(transformations=maps)),
            ("remaps", [one],
             {"A": through(("remap", [2]), ("remap", 0), ("remap", [1]),
                           first=start(1, mapping=[1]))}, dict(transformations=maps)),
            ("recuts", [one],
             {"A": through(("recut", 0, 2), ("recut", 0, 4), ("recut", 1, 4),
                           first=start(1, cut=(1, 4)))}, dict(cuts=True)),
            ("recuts beside deferred starts", [six, sixes],
             {"A": through(late(2, 9), None, ("recut", 0, 2), None, ("recut", 1, 4), None, None,
                           None, late(1), None, ("recut", 0, 2), None, ("recut", 1, 4), None,
                           None, None, first=start(1, cut=(0, 3), count=164))},
             dict(cuts=True)),
            ("recuts of a square", [square],
             {"A": through(("recut", 0, 0), ("recut", 0, 1), ("recut", 1, 1),
                           first=start(1))}, dict(cuts=True)),
            ("starts of copy from frame", [one],
             {"A": through(start(0), start(1), start(0), start(1))},
             dict(copies=True, registers={"r7": [56, -1, -1, -1, -1, -1],
                                          "r8": [3, -1, 5, -1, 9, -1]})),
            ("copy from frame on two registers", [],
             {"A": through(start(0), start(0, 9))},
             dict(copies=True, registers={"r7": [56, -1, -1, -1], "r8": [3, 4, 5, 6],
                                          "r9": [7, 8, 9, 10]})),
        ]
    for title, sources, timers, *more in cases:
        rows, repeat, longer = next(iter(timers.values()))[1:]
        at, _ = built("sweep-" + title.replace(" ", "-"),
                      effects_tune("sweep: " + title, rows, sources,
                                   {letter: ops for letter, (ops, *_) in timers.items()},
                                   repeat=repeat, **(more[0] if more else {})))
        SWEEP_LENGTH[at] = 49200 + longer
        _SWEEPS.append((title, at))
    return _SWEEPS


def copying(code, symbols):
    """Plays the tunes of copy_cases, which have copy from frame. It compares
    every tick with the model and every frame with the record of the reader
    (SPEC.md 3.1.7, 4.4, 5.1)."""
    played = 0
    for title, at in copy_cases():
        try:
            frames, ticks = check(at, *played_on(at, code, symbols), kit=True)[:2]
        except AssertionError as e:
            raise AssertionError("%s: %s" % (title, e))
        assert ticks, "%s: no tick" % title
        played += 1
    return ("copy from frame: %d tunes, every tick against the model and every frame"
            " against the reader's record" % played)


def deferred(code, symbols):
    """Checks deferred starts tick by tick (SPEC.md 4.8). The last row ends
    the running source, also if it repeats, and the pending start becomes
    the running one. The next tick then reads the new source. The tunes
    have the handlers of all shapes in both banks, starts that are dropped
    and replaced, stopped timers, the place modulo the new length, and the
    control register that two timers share.

    With the lookup it also compares each frame with the record. These
    tunes have mappings in both banks for a square, a source of one row and
    one of several columns, remaps while a start is pending, a later start
    that uses the kept mapping, changes between the identity and a lookup,
    and a start that is replaced by one with another mapping. The pending
    start keeps its mapping, while a remap changes the ticks before the
    switch (SPEC.md 1.10.3).
    """
    loop = ("loop of four", [15, 12, 9, 6], 0)
    fall = ("fall", list(range(15, -1, -1)), None)
    square = ("square", [15, 0], 0)
    other = ("square two", [13, 2], 0)
    held = ("one row", [11], 0)
    three = ("three rows", [10, 5, 1], 0)
    voice = ("voice A", [[0, 1, 15], [128, 1, 12], [0, 2, 9], [128, 2, 6]], 0)
    slow, quick = (200, 200), (50, 100)
    V10, V5, V0 = ([k * n // 15 for k in range(16)] for n in (10, 5, 0))
    two_maps, three_maps = [("V10", V10), ("V5", V5)], [("V10", V10), ("V5", V5), ("V0", V0)]
    def start(source, target=8, rate=slow, tr=1, pr=1, deferred=0, mapping=None):
        return ("start", source, target, rate[0], rate[1], tr, pr, deferred) + (
            () if mapping is None else (mapping,))
    def remap(mapping):
        return ("remap", mapping)
    cases = [
        ("a fall after a loop", [loop, fall],
         {"A": {0: start(1), 3: start(2, rate=quick, tr=0, deferred=1)}}),
        ("a fall after a loop, the place kept modulo R", [loop, fall],
         {"A": {0: start(1), 3: start(2, rate=quick, pr=0, deferred=1)}}),
        ("a loop after a loop, the general handler in both banks", [loop, three],
         {"A": {0: start(1), 2: start(2, pr=0, deferred=1), 12: start(1, pr=0, deferred=1)}}),
        ("a fall after a square", [square, fall],
         {"A": {0: start(1), 5: start(2, rate=quick, deferred=1)}}),
        ("a square after a square, both banks", [square, other],
         {"A": {0: start(1), 4: start(2, pr=0, deferred=1), 9: start(1, pr=0, deferred=1)}}),
        ("a square after a fall", [fall, square],
         {"A": {0: start(1), 1: start(2, deferred=1)}}),
        ("a fall after one row", [held, fall],
         {"A": {0: start(1), 3: start(2, rate=quick, deferred=1)}}),
        ("a stop before the switch", [loop, fall],
         {"A": {0: start(1), 2: start(2, deferred=1), 3: ("stop",), 6: start(1)}}),
        ("a start before the switch", [loop, fall, square],
         {"A": {0: start(1), 2: start(2, deferred=1), 3: start(3)}}),
        ("a retune before the switch", [loop, fall],
         {"A": {0: start(1), 2: start(2, rate=quick, deferred=1),
                3: ("retune", 200, 150, 0, 0)}}),
        ("a second deferred start before the switch", [loop, fall, three],
         {"A": {0: start(1), 2: start(2, deferred=1), 3: start(3, deferred=1)}}),
        ("a deferred start on a stopped timer", [fall, loop],
         {"A": {0: start(1, rate=quick), 8: start(2, deferred=1)}}),
        ("a fall after a loop on Timer C", [loop, fall],
         {"C": {0: start(1, target=9), 3: start(2, target=9, rate=quick, deferred=1)}}),
        ("two timers, one deferred start each", [loop, fall, square],
         {"A": {0: start(1), 3: start(2, rate=quick, deferred=1)},
          "D": {0: start(3, target=9), 2: start(2, target=9, tr=0, deferred=1)}}),
        ("a deferred start through a mapping, in both banks", [loop, three],
         {"A": {0: start(1, rate=quick, mapping=[1]),
                4: start(2, rate=quick, deferred=1, mapping=[2]),
                12: start(1, rate=quick, deferred=1, mapping=[1])}}, two_maps),
        ("deferred starts through a mapping of a square, one row and three columns",
         [loop, square, held, voice],
         {"A": {0: start(1, target=10, mapping=[1]),
                3: start(2, target=10, deferred=1, mapping=[2]),
                10: start(3, target=10, deferred=1, mapping=[1]), 11: remap([1]),
                16: start(1, target=10, deferred=1, mapping=[2])},
          "B": {0: start(1, target=9, mapping=[1]),
                3: start(4, target=17, deferred=1, mapping=[0, 0, 2])}}, two_maps),
        ("a remap of a square while a start is pending, the frames at 200 Hz", [square, held],
         {"A": {0: start(1, target=10, mapping=[2]),
                2: start(2, target=10, deferred=1, mapping=[1]), 3: remap([1])}},
         two_maps, 200),
        ("a remap before the switch, a retune after it, a start that keeps the mapping",
         [fall, loop],
         {"A": {0: start(1, mapping=[1]), 2: start(2, deferred=1, mapping=[2]),
                4: remap([3]), 15: ("retune", 200, 200, 0, 1),
                18: start(2, mapping=[3])}}, three_maps),
        ("remaps between the identity and a transformation while a start is pending",
         [fall, loop],
         {"A": {0: start(1, mapping=0), 2: start(2, deferred=1, mapping=[1]),
                4: remap([2])},
          "D": {0: start(1, target=9, mapping=[1]),
                2: start(2, target=9, deferred=1, mapping=[2]), 4: remap(0),
                18: remap(0)}}, two_maps),
        ("a pending start replaced by one through a mapping", [fall, loop, three],
         {"A": {0: start(1, mapping=[1]), 2: start(2, deferred=1, mapping=0),
                3: start(3, deferred=1, mapping=[2])},
          "D": {0: start(1, target=9, mapping=0),
                2: start(2, target=9, deferred=1, mapping=[1]),
                3: start(3, target=9, deferred=1, mapping=[2])}}, two_maps),
    ]
    played = mapped = stops = 0
    for title, sources, timers, *through in cases:
        tune = effects_tune(title, 24, sources, timers,
                            transformations=through[0] if through else None)
        if len(through) > 1:
            tune["tunes"][0]["rate"] = through[1]
        at, version = built(re.sub(r"[^a-z]+", "-", title), tune)
        assert version == MAPPED or not through, \
            "%s: ymxs-to-ymxr wrote version %d" % (title, version)
        ticked = []
        frames, ticks = check(at, *played_on(at, code, symbols), kit=bool(through),
                              ticked=ticked)[:2]
        assert ticks, "%s: no tick" % title
        stops += pending_stops(title, at, 24, *played_on(at, code, symbols))
        played += 1
        mapped += bool(through)
    assert stops, "no frame of the cases leaves a start pending"
    rows, places = pending_ticks(code, symbols)
    return ("deferred starts: %d tunes, every tick against the model, and the %d that map"
            " a value every frame against the reader's record; a stop at each of %d frames"
            " with a start pending writes the hooked word back; the tick of the switch at"
            " each of %d places in %d rows with a start pending plays as before the call or"
            " after it" % (played, mapped, stops, places, rows))


def pending_ticks(code, symbols):
    """Plays rows for an effect with a start pending, each many times. Every
    time the tick that makes this start (SPEC.md 4.8) comes at another
    instruction of the call, from the first to the last one with an
    interrupt mask below 6. This tick and the later ones must then write the
    same as if it had come before the call or after it (4.2.1).

    The rows reset the place, replace the mapping or the cut, or defer
    another start. The source before the switch and the one after it are
    each a loop, a square, a source of one row or one of two columns, so the
    switch goes from each kind of handler to another kind. The deferred
    start does not set the place. So the new source can begin at another row
    than its first one, to which a reset goes.

    An immediate start is not in the list. A tick can then also come after
    the pending start is discarded and before the source is connected
    (4.2.1).

    Returns the number of rows, and that of the places over all of them."""
    loop, three = ("loop of four", [15, 12, 9, 6], 0), ("three rows", [10, 5, 1], 0)
    fall, square = ("fall", [14, 13, 11, 10], None), ("square", [15, 0], 0)
    held, others = ("one row", [11], 0), ("three others", [7, 3, 2], 0)
    tone = ("tone", [[10, 1], [20, 2], [30, 3], [40, 4], [50, 5]], 0)
    tones = ("tone two", [[60, 6], [70, 7], [80, 8]], 0)
    maps = [("V10", [k * 10 // 15 for k in range(16)]),
            ("V5", [k * 5 // 15 for k in range(16)])]
    reset = ("retune", 200, 246, 0, 1)

    def start(source, target=8, pr=0, deferred=0, mapping=0, cut=None):
        return ("start", source, target, 200, 246, pr, pr, deferred, mapping, cut)

    def late(source, target=8, mapping=0, cut=None):
        return start(source, target, deferred=1, mapping=mapping, cut=cut)

    # the title, the sources, the start in row 0, the ticks up to the last
    # row of its source, the deferred start in row 2, and row 3
    cases = [
        ("a reset between two loops", [loop, three], start(1, pr=1), 3, late(2), reset),
        ("a reset between a loop and a square", [fall, square], start(1, pr=1), 3, late(2),
         reset),
        ("a reset between a square and a loop", [square, three], start(1, pr=1), 1, late(2),
         reset),
        ("a reset between one row and a loop", [held, three], start(1, pr=1), 0, late(2),
         reset),
        ("a reset between two sources of two columns", [tone, tones], start(1, 14, pr=1), 4,
         late(2, 14), reset),
        ("another deferred start", [loop, three, others], start(1, pr=1), 3, late(2), late(3)),
        ("a reset between two mappings", [loop, three], start(1, pr=1, mapping=[1]), 3,
         late(2, mapping=[2]), reset, dict(transformations=maps)),
        ("a remap between two mappings", [loop, three], start(1, pr=1, mapping=[1]), 3,
         late(2, mapping=[2]), ("remap", [2]), dict(transformations=maps)),
        ("a reset between two cuts", [loop, three], start(1, pr=1, cut=(1, 2)), 1,
         late(2, cut=(1, 2)), reset, dict(cuts=True)),
        ("a recut between two cuts", [loop, three], start(1, pr=1, cut=(1, 3)), 2,
         late(2, cut=(1, 2)), ("recut", 0, 1), dict(cuts=True)),
    ]
    vector, workspace, places = TIMER[0]["vector"], WORK + 0x100, 0

    def ticks(m, count):
        out = []
        for _ in range(count):
            m.interrupt(vector)
            out.append(tuple(m.psg))
        return out

    def later(m):
        """The ticks after the call, and after the call of the next row."""
        out = ticks(m, 7)
        m.call("play", a0=workspace)
        return out + ticks(m, 7)

    for title, sources, first, before, second, op, *more in cases:
        at, _ = built("pending-" + title.replace(" ", "-"),
                      effects_tune(title, 6, sources, {"A": {0: first, 2: second, 3: op}},
                                   **(more[0] if more else {})))
        bound = bind(open(at, "rb").read(), None)
        core = played_on(at, code, symbols)
        if not LINKED and needs(bound[8])[1] and "ymxr_look" not in symbols:
            core = build(switched(DEFINES, True, True))
        m = Machine(*core, bound, every=True)
        assert m.call("init", a0=FILE, a1=workspace) == 0, "%s: init rejected the tune" % title
        for count in (0, before, 0):
            m.call("play", a0=workspace)
            ticks(m, count)
        assert m.byte(workspace + equate("WS_FX", core[1]) + equate("FX_PENDING", core[1])), \
            "%s: no start is pending" % title
        row = m.keep()
        allowed = []
        for early in (1, 0):
            m.back(row)
            out = ticks(m, early)
            m.call("play", a0=workspace)
            allowed.append(out + ticks(m, 1 - early) + later(m))
        m.back(row)
        run = []
        hook = m.mu.hook_add(UC_HOOK_CODE, lambda mu, address, size, data: run.append(address))
        m.call("play", a0=workspace)
        m.mu.hook_del(hook)
        for n, address in enumerate(run):
            m.back(row)
            passes = itertools.count(1)
            nth = run[:n + 1].count(address)
            m.call("play", a0=workspace, at=address, until=lambda mu: next(passes) == nth)
            if m.status() & 0x0700 >= 0x0600:
                continue
            m.psg = []
            m.fire(vector)
            out = [tuple(m.psg)]
            m.resume()
            out += later(m)
            label = max((at, name) for name, at in core[1].items() if at <= address - CODE)
            assert out in allowed, \
                "%s: with the switch at instruction %d of the call, %d bytes past %s, the" \
                " ticks write %s, not %s or %s" % (title, n + 1, address - CODE - label[0],
                                                   label[1], out, *allowed)
            places += 1
    return len(cases), places


def pending_stops(title, at, rows, code, symbols):
    """Stops the player after each frame that leaves a deferred start pending,
    and checks that the stop restores each hooked word (SPEC.md 4.8). A set
    uses one loaded player for all its subtunes. A hook that stayed in a
    handler would send a tick of the next subtune into the installer of the
    old start, at the last row of its source. There are no ticks here, so a
    start on a running timer stays pending until a row drops or replaces
    it. Returns the number of frames after which it has stopped the player."""
    work = tempfile.mkdtemp()
    file, _ = convert(at, work)
    bound = bind(file, work)
    if not LINKED and needs(bound[8])[1] and "ymxr_look" not in symbols:
        code, symbols = build(switched(DEFINES, True, True))
    workspace = WORK + 0x100
    size = equate("FX_SIZE", symbols)
    record = workspace + equate("WS_FX", symbols)
    pend, hook, word = (equate(name, symbols) for name in ("FX_PENDING", "FX_HOOK", "FX_HOOKW"))

    def pending(m):
        return [i for i in range(4) if m.byte(record + i * size + pend)]

    def played(frames):
        m = Machine(code, symbols, bound)
        assert m.call("init", a0=FILE, a1=workspace) == 0, "%s: init rejected the tune" % title
        for _ in range(frames):
            m.call("play", a0=workspace)
        return m
    m = played(0)
    at_frames = []
    for f in range(1, rows + 1):
        m.call("play", a0=workspace)
        if pending(m):
            at_frames.append(f)
    for f in at_frames:
        m = played(f)
        hooked = []
        for i in pending(m):
            one = record + i * size
            hooked.append((i, m.long(one + hook), m.word(one + word)))
            assert m.word(m.long(one + hook)) != m.word(one + word), \
                "%s: effect %d has a start pending at frame %d and no hook" % (title, i, f)
        m.call("stop", a0=workspace)
        for i, address, was in hooked:
            assert m.word(address) == was, \
                "%s: the stop at frame %d left effect %d's hook, $%04X where the word was" \
                " $%04X" % (title, f, i, m.word(address), was)
            assert not m.byte(record + i * size + pend), \
                "%s: the stop at frame %d left effect %d's start pending" % (title, f, i)
    return len(at_frames)


def tune_file(file):
    """Fields from the header of a tune file (SPEC.md 3.3): the version, the
    number of sources, and the offsets of the table, of the transformation
    index, which is there from version 10 on, and of the source index. The
    source index begins at 16. It is at 20 in version 10, at 24 in versions
    11 to 15, after the offset of the cut index, and at 28 in version 16,
    after that of the claim list.
    """
    version = struct.unpack(">H", file[4:6])[0]
    return (version, file[9], long_at(file, 12),
            long_at(file, 16) if version >= MAPPED else None,
            {MAPPED: 20, CUT: 24, COPY: 24, SYNC: 24, EVEN: 24, LENGTH: 24,
             CLAIM: 28}.get(version, 16))


def edited(file, edits):
    """A tune file in which some values in the rows are changed. `edits` has
    the new byte for each (row, column).

    The table is read with dtx-write and packed again with the same unit,
    ring, copies and period multiple. These are in the header of the table
    at 16, 18 and 19, with the log2 of the multiple in bits 2 and 3 of 19.
    The sources come after the table, each on a multiple of 4, and their
    entries in the index are changed for that. Every other byte stays the
    same (SPEC.md 3.3.1). Copy from frame does not have a table, so its
    entry stays 0 (3.1.7)."""
    _, count, table_at, _, index_at = tune_file(file)
    entries = [long_at(file, index_at + 4 * n) for n in range(count)]
    starts = [entry & ~COUNTED for entry in entries if entry]
    table = file[table_at:starts[0] if starts else len(file)]
    code, out, err = ran([DTX_WRITE, "-text"], table)
    assert code == 0, err.decode()
    lines = out.decode().splitlines()
    rows = [line.split(",") for line in lines if line and line[0].isdigit()]
    for (row, column), byte in edits.items():
        rows[row][column] = str(byte)
    text = "\n".join([line for line in lines if not line or not line[0].isdigit()]
                     + [",".join(row) for row in rows]) + "\n"
    ring = struct.unpack(">H", table[16:18])[0]
    code, packed, err = ran([DTX_WRITE, "-v3", "-k%d" % table[18], "-m%d" % ring,
                             "-period%d" % (1 << (table[19] >> 2 & 3))]
                            + (["-copies"] if table[19] & 1 else []), text.encode())
    assert code == 0, err.decode()
    out = bytearray(file[:table_at]) + packed
    for n, at in enumerate(starts):
        out += b"\0" * (-len(out) % 4)
        rows_, columns = long_at(file, at + 4), struct.unpack(">H", file[at + 8:at + 10])[0]
        struct.pack_into(">I", out, index_at + 4 * n, len(out) | (entries[n] & COUNTED))
        out += file[at:at + 16 + (columns - 1) * ((rows_ + 1) & ~1) + rows_]
    return bytes(out)


def reformed(file, forms):
    """A tune file with some sources in the other form of SPEC.md 3.1.6, which
    the writer of YMXS does not choose for them. `forms` has for the number
    of a source the column of its marker (2.1) and whether it is to be
    counted. A counted source has bit 31 set in its index entry, and does
    not have a marker in the last row of that column. A marked one has bit
    31 clear and the marker there, which for setEnvelope is the form of
    2.1.4. Every other byte stays the same."""
    out = bytearray(file)
    index_at = tune_file(file)[4]
    for n, (column, counted) in forms.items():
        entry = long_at(out, index_at + 4 * (n - 1))
        at = entry & ~COUNTED
        rows = long_at(out, at + 4)
        last = at + 16 + column * ((rows + 1) & ~1) + rows - 1
        assert bool(entry & COUNTED) != counted, "source %d is in that form" % n
        assert bool(out[last] & 0x80) == counted, \
            "source %d has %02x in the last row of column %d" % (n, out[last], column)
        struct.pack_into(">I", out, index_at + 4 * (n - 1), at | (COUNTED if counted else 0))
        out[last] ^= 0x80
    return bytes(out)


# The tunes of version 9 with which the cycles that the lookup adds to a frame
# are measured, against the core without it (performance.md, A remap at the
# frame). They are made once in a run. V9_PATHS has the rows of that table,
# each with the name of its path in v9_tunes.
_V9 = []
V9_PATHS = (("the head of each effect the tune runs, a frame", None),
            ("a start at row 0", "start"),
            ("a start at the running source's row, after a source that steps a place",
             "start kept"),
            ("a start of a counted source or of one of several columns", "wide start"),
            ("a square's start at row 0", "square start"),
            ("a square's start at the running source's row, after a source that steps a"
             " place", "square start kept"),
            ("a square's start over a running square", "square over"),
            ("a place's reset", "reset"),
            ("a square's place reset", "square reset"),
            ("a counted source's place reset", "counted reset"),
            ("a place's reset of a source of several columns", "wide reset"))


def v9_tunes():
    """Tunes without mappings, each as (title, path, the path for each row
    that starts a source or resets its place). They only use effect A. One
    has a source of one column and a square, each started at row 0 and at
    the row of the running source, after a source that moves its place,
    with a reset of the place. The square is also started while it runs.
    The other has a source of several columns and a counted source, each
    with a start and a reset of the place (V9_PATHS)."""
    if _V9:
        return _V9
    loop = ("loop of four", [15, 12, 9, 6], 0)
    square = ("square", [15, 0], 0)
    toned = ("tone A", [[0, 1], [128, 2], [64, 3], [32, 4]], 0)
    whole = ("whole bytes", [200, 150, 100, 50, 25], 0)
    reset = ("retune", 50, 100, 0, 1)

    def start(source, target, reset=1):
        return ("start", source, target, 50, 100, reset, reset, 0)
    cases = [
        ("a loop and a square, started and their places reset", [loop, square],
         {0: (start(1, 8), "start"), 4: (reset, "reset"), 8: (start(1, 8, 0), "start kept"),
          12: (start(2, 8, 0), "square start kept"), 16: (reset, "square reset"),
          20: (start(2, 8), "square start"), 22: (start(2, 8, 0), "square over")}),
        ("a source of several columns, started and its place reset", [toned],
         {0: (start(1, 14), "wide start"), 9: (reset, "wide reset"),
          15: (reset, "wide reset")}),
        ("a counted source, started and its place reset", [whole],
         {0: (start(1, 0), "wide start"), 6: (reset, "counted reset"),
          15: (reset, "counted reset")})]
    for title, sources, rows in cases:
        tune = effects_tune(title, 24, sources, {"A": {r: op for r, (op, _) in rows.items()}})
        at, version = built(re.sub(r"[^a-z0-9]+", "-", title.lower()), tune)
        assert version == WRITTEN, "%s: ymxs-to-ymxr wrote version %d" % (title, version)
        _V9.append((title, at, {r: path for r, (_, path) in rows.items()}))
    return _V9


# A change of volume with a second copy of the source, on the cores without
# the lookup (performance.md, A remap at the frame). Each of the rows in
# COPY_ROWS starts the other one of two sources at the row of the running one.
_COPIES = []
COPY_ROWS = (5, 11, 17)


def copies_tune():
    """A tune without mappings on effect A with two marked sources of one
    column and four rows. The second source is the first one at a lower
    volume. The first starts at row 0, and each row in COPY_ROWS starts the
    other one, without timerReset and placeReset. The timer therefore runs
    on, and the place stays at the row of the running source."""
    if _COPIES:
        return _COPIES[0]
    loud, soft = ("loop of four", [15, 12, 9, 6], 0), ("loop of four, softer", [10, 8, 6, 4], 0)
    rows = {0: ("start", 1, 8, 50, 100, 1, 1, 0)}
    rows.update({r: ("start", 2 - n % 2, 8, 50, 100, 0, 0, 0) for n, r in enumerate(COPY_ROWS)})
    at, version = built("copies", effects_tune("copies of a loop at two volumes", 24,
                                               [loud, soft], {"A": rows}))
    assert version == WRITTEN, "the copies' tune is of version %d" % version
    _COPIES.append(at)
    return at


# The tunes with mappings (SPEC.md 1.10), made once in a run (mapped_tunes).
_MAPPED = []

# The kinds of handler that have played a source with a mapping: a lookup, a
# square or one row. running adds them, because run and mapped do not keep
# them.
RAN = set()

# The effects that have used a fallback page for a tick (pages).
FELL = set()

# Where Machine puts the page area: directly after the player, as the tools
# put it after the core, or after the tune (fallbacks).
AREA_AFTER = False

# For each kind of copy that init makes into the page area, (fill kind, E),
# its cycles from ymxr_fill to the return into ymxr_prefill, for the tunes
# that a run of -cycles plays (check).
INIT_COPIES = {}

# The cycles of the routine for a sync at a start (68k/player/sync.S,
# ymxr_ssel), for the tunes that a run of -cycles plays (check). A call is
# counted from the bsr.w where an effect writes its select up to the
# instruction after it.
#
# - "other" has calls for a handler that is not for a sync target, and
#   "counts" those for a running timer. Both leave the select to the caller.
# - "read" has the read of the voice's row (ymxr_srds), without its rts.
# - "starts" has the syncs without that read, by (the source, "rows" or
#   "copy", the sync length, whether the row resets the place, the effect,
#   whether the core has the lookup).
START_COSTS = {"other": set(), "counts": set(), "read": set(), "starts": {}}

# How many tunes with a lookup come before the ordinary fixtures in
# patched_code_follows_the_subtune.
SET_MAPPED = 6


def mapped_tunes():
    """The tunes with mappings, each as (title, path, kinds of handler). They
    are YMXS structures of version 7, converted with ymxs-to-ymxr. edited
    changes values of columns that YMXS cannot write, and reformed the form
    of sources that the writer does not choose. The tunes have:

    - For values: fades of the volume of a sample, the immediates of a
      square and of one row, changes between the identity and a lookup,
      byte keys, every column that can be mapped, short tables, a table of
      32 entries in the mirrored and in the plain form, and the bits of the
      ports in setR7.
    - For state: rows that only set the target, the place kept and reset,
      remaps on a stopped timer, a remap with a retune or a reset, the
      control register that C and D share, a mapping column that a stop
      ignores, and a remap with a new target.
    - For encoding: mirrored markers, plain pages, the older marked form of
      setEnvelope, and counted sources of several columns.

    They reach the loop and the stop with all kinds of handlers and
    effects. One row remaps four counted sources with tables for whole
    bytes (performance.md, The cost of 34 columns). Deferred starts with a
    mapping are in deferred.
    """
    if _MAPPED:
        return _MAPPED
    def volume(n):
        return [k * n // 15 for k in range(16)]
    V15, V10, V5, V0 = volume(15), volume(10), volume(5), volume(0)
    V32 = [k * 15 // 31 for k in range(32)]
    tone, tone2 = [(k + 3) & 15 for k in range(16)], [15 - k for k in range(16)]
    shape, shape2 = [8 + (k & 7) for k in range(16)], [15 - (k & 7) for k in range(16)]
    sample, sample2 = [k >> 3 for k in range(256)], [31 - (k >> 3) for k in range(256)]
    period, period2 = [(16 * k) & 255 for k in range(16)], [255 - 16 * k for k in range(16)]
    high, high2 = [(5 * k) & 127 for k in range(16)], [(7 * k + 3) & 127 for k in range(16)]
    ten, ten2 = [9 - k for k in range(10)], [3 * k for k in range(10)]
    mixer, mixer2 = [k ^ 0x3F for k in range(64)], [(k + 7) & 63 for k in range(64)]
    loop = ("loop of four", [15, 12, 9, 6], 0)
    fall = ("fall", list(range(15, -1, -1)), None)
    square = ("square", [15, 0], 0)
    held = ("one row", [11], 0)
    voice = ("voice A", [[0, 1, 15], [128, 1, 12], [0, 2, 9], [128, 2, 6]], 0)
    toned = ("tone A", [[0, 1], [128, 2], [64, 3], [32, 4]], 0)
    buzz = ("buzzer", [[0, 2, 8], [128, 3, 10], [0, 5, 12], [64, 8, 14]], 0)
    noise = ("noise A", [[3, 15], [7, 11], [11, 8], [15, 4]], 0)
    envelope = ("envelope", [[0, 2], [128, 3], [0, 5], [64, 8]], 0)
    wave = ("sample", [0, 40, 90, 140, 200, 255, 180, 110, 60, 20], 0)
    tens = ("ten keys", [9, 5, 2, 7, 0], 0)
    mix = ("mixer", [56, 48, 62, 7], 0)
    whole = ("whole bytes", [200, 150, 100, 50, 25], 0)
    quick = (50, 100)

    def once(source):
        return (source[0] + " once", source[1], None)

    def start(source, target, mapping, rate=quick, tr=1, pr=1, deferred=0):
        return ("start", source, target, rate[0], rate[1], tr, pr, deferred, mapping)

    def remap(mapping):
        return ("remap", mapping)

    cases = [
        ("a fade on setR8", [loop], [("V15", V15), ("V10", V10), ("V5", V5), ("V0", V0)],
         {"A": {0: start(1, 8, [1]), 4: remap([2]), 8: remap([3]), 12: remap([4]),
                16: remap(0), 20: remap([1])}}, None, {"lk"}),
        ("a fade of setVoiceA's volume", [voice], [("V15", V15), ("V10", V10), ("V5", V5)],
         {"A": {0: start(1, 17, [0, 0, 1]), 6: remap([0, 0, 2]), 12: remap([0, 0, 3]),
                18: remap(0), 20: remap([0, 0, 1])}}, None, {"lv"}),
        ("a mapped square and its remap", [("square", [15, 6], 0)],
         [("V10", V10), ("V5", V5)],
         # a remap in every row, so that a run of 24 frames has one at each row
         # of the square
         {"A": {0: start(1, 8, [1]), **{r: remap([[2], 0, [1]][r % 3]) for r in range(3, 24)}}},
         None, {"sq"}),
        ("a mapped source of one row and its remap", [held], [("V10", V10), ("V5", V5)],
         {"A": {0: start(1, 9, [1]), 6: remap([2]), 12: remap(0), 18: remap([1])}},
         None, {"one"}),
        ("a source remapped from the identity to T, to T' and back", [loop],
         [("V10", V10), ("V5", V5)],
         {"A": {0: start(1, 10, 0), 4: remap([1]), 8: remap([2]), 12: remap(0),
                16: remap([1])}}, None, {"lk"}),
        ("a remap on an idle timer and on a stopped one, each kept by a start",
         [loop], [("V5", V5), ("V10", V10)],
         {"A": {0: remap([1]), 4: start(1, 8, [1]), 10: ("stop",), 12: remap([2]),
                14: start(1, 8, [2])}}, None, {"lk"}),
        ("an 8-bit sample on setR10 through 256 entries", [wave],
         [("sample", sample), ("sample again", sample2)],
         {"B": {0: start(1, 10, [1]), 8: remap([2]), 16: remap([1])}}, None, {"lc"}),
        ("the coarse nibble of setToneA", [toned], [("tone", tone), ("tone again", tone2)],
         {"A": {0: start(1, 14, [0, 1]), 6: remap([0, 2]), 9: ("retune", 50, 100, 0, 1),
                12: remap(0), 18: remap([0, 1])}}, None, {"lt"}),
        ("the shape of setBuzzer", [buzz], [("shape", shape), ("shape again", shape2)],
         {"C": {0: start(1, 21, [0, 0, 1]), 6: remap([0, 0, 2]), 12: remap(0),
                18: remap([0, 0, 1])}}, None, {"lb"}),
        ("the volume of setNoiseA", [noise], [("V10", V10), ("V5", V5)],
         {"D": {0: start(1, 22, [0, 1]), 6: remap([0, 2]), 12: remap(0),
                18: remap([0, 1])}}, None, {"ln"}),
        ("the high byte of setEnvelope", [envelope],
         [("period", period), ("period again", period2)],
         {"B": {0: start(1, 20, [0, 1]), 6: remap([0, 2]), 9: ("retune", 64, 120, 0, 1),
                12: remap(0), 18: remap([0, 1]), 21: ("retune", 64, 120, 0, 1)}},
         None, {"le"}),
        ("a table of 10 entries on setR9", [tens], [("ten", ten), ("ten again", ten2)],
         {"A": {0: start(1, 9, [1]), 8: remap([2]), 16: remap([1])}}, None, {"lk"}),
        ("setR7 through a transformation", [mix], [("mixer", mixer), ("mixer again", mixer2)],
         {"A": {0: start(1, 7, [1]), 8: remap([2]), 11: ("retune", 50, 100, 0, 1),
                14: remap(0), 18: remap([1])}}, None, {"lc"}),
        ("a start through T on setToneA, the target alone to setNoiseA, a place's"
         " reset and a remap", [toned, noise], [("tone", tone), ("tone again", tone2),
                                                 ("V10", V10)],
         {"A": {0: start(1, 14, [0, 1]), 6: ("retune", 50, 100, 0, 1), 10: remap([0, 2]),
                14: start(2, 22, [0, 3])}}, {(3, 14): 0x80 | 22}, {"lt", "ln"}),
        ("a start through T on setVoiceA, the target alone to setBuzzer, a place's"
         " reset and a remap", [voice, buzz], [("V15", V15), ("V5", V5), ("shape", shape)],
         {"A": {0: start(1, 17, [0, 0, 1]), 6: ("retune", 50, 100, 0, 1),
                10: remap([0, 0, 2]), 14: start(2, 21, [0, 0, 3])}},
         {(3, 14): 0x80 | 21}, {"lv", "lb"}),
        ("a counted source on setR7 remapped from the identity after the target alone",
         [mix], [("mixer", mixer)],
         {"A": {0: start(1, 7, 0), 6: remap([1]), 10: remap(0), 14: remap([1])}},
         {(3, 14): 0x80 | 0}, {"lc"}),
        ("starts through a new mapping with placeReset clear while a source ticks",
         [loop, fall], [("V15", V15), ("V5", V5), ("V10", V10)],
         {"A": {0: start(1, 8, [1]), 5: start(2, 8, [2], tr=0, pr=0),
                12: start(1, 8, [3], tr=0, pr=0), 18: start(2, 8, [1], tr=0, pr=0)}},
         None, {"lk"}),
        ("a remap and a retune with timerReset on a running timer", [loop],
         [("V15", V15), ("V10", V10), ("V5", V5)],
         {"A": {0: start(1, 8, [1]), 6: remap([2]), 12: remap([3])}},
         {(6, 16): 0xC4, (6, 17): 100, (12, 16): 0xC4, (12, 17): 120}, {"lk"}),
        ("a remap and a retune with timerReset on a stopped timer, kept by a start",
         [fall], [("V15", V15), ("V10", V10)],
         {"B": {0: start(1, 9, [1]), 8: remap([2]), 14: start(1, 9, [2])}},
         {(8, 24): 0xC4, (8, 25): 100}, {"lk"}),
        ("a place's reset on a mapped square, loop and counted source, three effects",
         [square, loop, ("whole bytes", [200, 150, 100, 50, 25], 0)],
         [("V10", V10), ("V5", V5), ("sample", sample)],
         {"A": {0: start(1, 8, [1]), 4: ("retune", 50, 100, 0, 1), 9: remap([2]),
                13: ("retune", 50, 90, 0, 1)},
          "B": {0: start(2, 9, [2]), 6: ("retune", 50, 110, 0, 1), 12: remap([1]),
                18: ("retune", 50, 110, 0, 1)},
          "D": {0: start(3, 0, [3]), 6: ("retune", 64, 100, 0, 1),
                15: ("retune", 64, 100, 0, 1)}}, None, {"sq", "lk", "lc"}),
        ("one transformation through the mirror and through the plain fill",
         [loop, noise], [("V10", V10)],
         {"A": {0: start(1, 8, [1]), 6: start(2, 22, [0, 1], tr=0), 12: start(1, 8, [1], tr=0),
                18: start(2, 22, [0, 1], tr=0)}}, None, {"lk", "ln"}),
        ("a transformation of 32 entries through the mirror and through the plain fill",
         [loop, noise], [("V32", V32)],
         {"A": {0: start(1, 8, [1]), 6: start(2, 22, [0, 1], tr=0), 12: start(1, 8, [1], tr=0),
                18: start(2, 22, [0, 1], tr=0)}}, None, {"lk", "ln"}),
        ("squares and a loop started through a new mapping with placeReset clear",
         [square, ("square two", [13, 2], 0), loop], [("V15", V15), ("V10", V10), ("V5", V5)],
         {"A": {0: start(1, 8, [1]), 5: start(2, 8, [2], tr=0, pr=0),
                11: start(3, 8, [3], tr=0, pr=0), 17: start(1, 8, [2], tr=0, pr=0)}},
         None, {"sq", "lk"}),
        ("starts with placeReset clear while a source of several columns runs",
         [voice, buzz, toned], [("V15", V15), ("shape", shape), ("tone", tone)],
         {"A": {0: start(1, 17, [0, 0, 1]), 6: start(2, 21, [0, 0, 2], tr=0, pr=0),
                12: start(3, 14, [0, 3], tr=0, pr=0), 18: start(1, 17, [0, 0, 1], tr=0, pr=0)}},
         None, {"lv", "lb", "lt"}),
        ("remaps on Timers C and D, which share a control register, each idle while"
         " the other runs", [loop], [("V10", V10), ("V5", V5)],
         {"D": {0: start(1, 9, [1]), 8: ("stop",), 10: remap([2]), 12: start(1, 9, [2]),
                16: remap([1])},
          "C": {2: remap([2]), 6: start(1, 10, [2]), 14: remap(0)}}, None, {"lk"}),
        ("a remap and a retune with timerReset on a running square", [square],
         [("V10", V10), ("V5", V5)],
         {"A": {0: start(1, 8, [1]), 6: remap([2]), 12: remap(0)}},
         {(6, 16): 0xC4, (6, 17): 100, (12, 16): 0xC4, (12, 17): 90}, {"sq"}),
        ("a stop row with the mapping column set, then a start with it unset", [loop],
         [("V10", V10), ("V5", V5)],
         {"A": {0: start(1, 8, [1]), 8: ("stop",), 12: start(1, 8, [1]), 20: remap([2])}},
         {(8, 30): 0x80 | 2}, {"lk"}),
        ("a remap in the row that sets the target to setNoiseA", [toned, noise],
         [("tone", tone), ("tone again", tone2)],
         {"A": {0: start(1, 14, [0, 1]), 6: remap([0, 2]), 12: start(2, 22, [0, 2])}},
         {(6, 14): 0x80 | 22}, {"lt", "ln"}),
        ("a marked source on setEnvelope through T, a remap, a place's reset and a remap"
         " from the identity", [envelope], [("high", high), ("high again", high2)],
         {"B": {0: start(1, 20, [0, 1]), 6: remap([0, 2]), 9: ("retune", 64, 120, 0, 1),
                12: remap(0), 15: ("retune", 64, 120, 0, 1), 18: remap([0, 1]),
                21: ("retune", 64, 120, 0, 1)}}, None, {"lt"}, {1: (1, False)}),
        ("counted sources of two columns on setToneA and setNoiseA through T, a remap, a"
         " place's reset and a remap from the identity", [toned, noise],
         [("tone", tone), ("tone again", tone2), ("V10", V10), ("V5", V5)],
         {"A": {0: start(1, 14, [0, 1]), 6: remap([0, 2]), 9: ("retune", 50, 100, 0, 1),
                12: remap(0), 18: remap([0, 1])},
          "D": {0: start(2, 22, [0, 3]), 6: remap([0, 4]), 9: ("retune", 50, 100, 0, 1),
                12: remap(0), 15: ("retune", 50, 100, 0, 1), 18: remap([0, 3]),
                21: ("retune", 50, 100, 0, 1)}}, None, {"le", "lf"}, {1: (1, True), 2: (0, True)}),
        ("sources that play once on seven lookup kinds and loop on five, two effects",
         [fall, once(voice), once(buzz), once(toned), once(noise), once(envelope),
          once(whole), voice, buzz, toned, noise, wave],
         [("sample", sample), ("V15", V15), ("shape", shape), ("tone", tone), ("V10", V10),
          ("period", period)],
         {"A": {0: start(1, 8, [1]), 4: start(2, 17, [0, 0, 2]), 8: start(3, 21, [0, 0, 3]),
                12: start(4, 14, [0, 4]), 16: start(5, 22, [0, 5]), 20: start(6, 20, [0, 6])},
          "B": {0: start(7, 0, [1]), 4: start(8, 18, [0, 0, 2]), 9: start(9, 21, [0, 0, 3]),
                13: start(10, 15, [0, 4]), 17: start(11, 23, [0, 5]), 21: start(12, 10, [1])}},
         None, {"lk", "lv", "lb", "lt", "ln", "le", "lc"}),
        ("sources that play once on seven lookup kinds, one effect",
         [fall, once(voice), once(buzz), once(toned), once(noise), once(envelope), once(whole)],
         [("V15", V15), ("shape", shape), ("tone", tone), ("V10", V10), ("period", period),
          ("sample", sample)],
         {"A": {0: start(1, 8, [1]), 3: start(2, 17, [0, 0, 1]), 6: start(3, 21, [0, 0, 2]),
                9: start(4, 14, [0, 3]), 12: start(5, 22, [0, 4]), 15: start(6, 20, [0, 5]),
                18: start(7, 0, [6])}},
         None, {"lk", "lv", "lb", "lt", "ln", "le", "lc"}),
        ("four sources through 256 entries remapped in one row", [whole],
         [("sample", sample), ("sample again", sample2)],
         {letter: {0: start(1, target, [1]), 8: remap([2]), 16: remap([1])}
          for letter, target in (("A", 0), ("B", 2), ("C", 4), ("D", 11))}, None, {"lc"}),
    ]
    for title, sources, transformations, timers, edits, kinds, *forms in cases:
        tune = effects_tune(title, 24, sources, timers, transformations=transformations)
        at, version = built(re.sub(r"[^a-z0-9]+", "-", title.lower()), tune)
        assert version == MAPPED, "%s: ymxs-to-ymxr wrote version %d" % (title, version)
        if edits or forms:
            with open(at, "rb") as f:
                file = f.read()
            if edits:
                file = edited(file, edits)
            if forms:
                file = reformed(file, forms[0])
            with open(at, "wb") as f:
                f.write(file)
        _MAPPED.append((title, at, kinds))
    return _MAPPED


def mapped(code, symbols):
    """Plays mapped_tunes. It compares each tick with the model and each frame
    with the record of the reader (SPEC.md 7). All shapes of a lookup must
    occur, and a tick at the points that inside has for the lookup.

    A player without the lookup must reject each tune in init (BINARIES.md
    1.5). Only the first tune is then played, on a player with the lookup.
    -map plays all of them.
    """
    tunes = mapped_tunes()
    if "ymxr_look" not in symbols:
        work = tempfile.mkdtemp()
        for title, at, _ in tunes:
            with open(at, "rb") as f:
                bound = bind(f.read(), work)
            assert Machine(code, symbols, bound).call("init", a0=FILE, a1=WORK + 0x100) \
                & 0xFFFFFFFF == 0xFFFFFFFF, "%s: init of a player without the lookup took it" % title
        tunes = tunes[:1]
    played = 0
    inner = {"page": 0, "window": 0, "window one": 0}
    if "ymxr_rlevel" in symbols:
        # a remap of a square; that of a short loop is checked in short_loops
        inner.update({"square row 0": 0, "square row 1": 0})
    for title, at, kinds in tunes:
        ticked = []
        RAN.clear()
        player = played_on(at, code, symbols)
        result = check(at, *player, kit=True, perf=PERF, ticked=ticked)
        assert ticked, "%s: no tick" % title
        if "lk" in kinds and max(row_handlers(*player)) > 2:
            # a short loop has a handler for each row there, and the general
            # one is for the other marked sources
            work = tempfile.mkdtemp()
            with open(at, "rb") as f:
                tune = Tune(bind(f.read(), work), work)
            if "general" not in {source_shape(tune, s) for s in range(1, len(tune.sources))}:
                kinds = kinds - {"lk"}
        assert kinds <= RAN, "%s: a source ran through a transformation in %s, and in none of %s" % (
            title, sorted(RAN), sorted(kinds - RAN))
        for kind in result[6]:
            if kind in inner:
                inner[kind] += 1
        played += 1
    if "ymxr_look" not in symbols:
        return ("tunes that map a value: init reports -1 for each of %d, and the first plays"
                " on the player with the lookup in, every tick against the model and every"
                " frame against the reader's record" % len(mapped_tunes()))
    assert all(inner.values()), "a tick fell inside the boundaries of the lookup %s times" % inner
    return ("tunes that map a value: %d tunes, every tick against the model and every"
            " frame against the reader's record, a tick inside a remap's page switch at %d"
            " rows, in a start's window at %d, %d of them the general kind's, and between the"
            " two writes for a square at %d"
            % (played, inner["page"], inner["window"] + inner["window one"],
               inner["window one"], inner.get("square row 0", 0) + inner.get("square row 1", 0)))


# The tune whose pages do not all fit in the reach (fallback_tune), made once
# in a run. From row FALLBACK_FROM on, every second row fills a page of effect
# 0's fallback in the frame. FALLBACK_FILLS has for each of these rows whether
# it is a start or a remap, and the number of entries in its transformation
# (performance.md, A remap at the frame).
_FALLBACK = {}
FALLBACK_FROM = 100
FALLBACK_FILLS = (("remap", 16), ("remap", 32), ("start", 16), ("start", 32))


# The sizes for fallback_tune: how many transformations effect 0 and effect 1
# use before the rows that fill a page in the frame. The first is the complete
# tune. The others are smaller, for a core that leaves less room within the
# reach after the tune (fallbacks).
FALLBACK_SIZES = ((FALLBACK_FROM, 20), (16, 8), (12, 6), (8, 4), (4, 1))


def fallback_tune(size=FALLBACK_SIZES[0]):
    """A tune whose pages do not all fit in the reach of the first handler. In
    the full size, effect 0 remaps through 100 transformations of 16
    entries, one in each row, and effect 1 through 20 of them in rows 81 to
    99. Init fills the first pages of the list, and each effect uses its
    fallback for the others, both in the same rows.

    After these, effect 0 has the rows of FALLBACK_FILLS, one in every
    second row: a start at row 0 or a remap, with a transformation of 16 or
    32 entries that no row before it has used. Each fills a page of the
    fallback in the frame. With another size there are fewer
    transformations before these rows, so that the page area fits after the
    tune on a larger core."""
    if size in _FALLBACK:
        return _FALLBACK[size]
    first, second = size
    tables = [("T%d" % n, [(k * (2 * (n % 8) + 1) + n // 8 + 1) % 16 for k in range(16)])
              for n in range(first + second)]
    ramp = ("ramp", list(range(16)), 0)
    a = {0: ("start", 1, 8, 50, 100, 1, 1, 0, [1])}
    a.update({r: ("remap", [1 + r]) for r in range(1, first)})
    d = {0: ("start", 1, 9, 50, 100, 1, 1, 0, [first + 1])}
    d.update({r: ("remap", [second + 1 + r]) for r in range(first - second + 1, first)})
    rows = first
    for what, entries in FALLBACK_FILLS:
        # the step is even, so that each table differs from those above
        n = len(tables) + 1
        tables.append(("W%d" % n, [(2 * k + n) % 16 for k in range(entries)]))
        a[rows] = ("remap", [n]) if what == "remap" else ("start", 1, 8, 50, 100, 1, 1, 0, [n])
        rows += 2
    tune = effects_tune("two effects through their fallback", rows, [ramp],
                        {"A": a, "D": d}, transformations=tables)
    at, version = built("fallbacks", tune)
    assert version == MAPPED, "the fallback's tune is of version %d" % version
    _FALLBACK[size] = at
    return at


def fallbacks(code, symbols):
    """Plays fallback_tune, and compares each tick with the model and each
    frame with the record of the reader (BINARIES.md 5.6). Then it checks
    what init rejects. On a PC-relative core that does not leave
    enough reach after the smallest tune, it uses the twin with absolute
    addresses."""
    global AREA_AFTER, PCREL
    if "ymxr_look" not in symbols:
        code, symbols = build(switched(DEFINES, lookup=True))
    work = tempfile.mkdtemp()
    # The pages of this tune fill the reach, so on a PC-relative player the
    # sources come before the area. A larger core needs a smaller tune to
    # leave room for the area. This selects the first of FALLBACK_SIZES whose
    # pages fit while both effects still need their fallback.
    for size in FALLBACK_SIZES:
        at = fallback_tune(size)
        with open(at, "rb") as f:
            bound = bind(f.read(), work)
        if not PCREL:
            break
        count, entries = list_of(bound)
        after = (placed(len(code)) + len(bound) + 1) & ~1
        plan = plan_of(count, entries, reach_of(symbols, after), fallback_of(symbols))
        if plan is not None and {e for e, _, _ in entries[plan[0]:]} == {0, 1}:
            break
    else:
        # The player with perf, the deferred start and the lookup leaves about
        # 2,000 bytes of reach after the smallest tune. With a fallback for
        # both effects 8 pages and the tables are needed. The twin with
        # absolute addresses does the check instead, because its area can be
        # anywhere after the player.
        twin = build(switched(DEFINES + ["-dYMXR_PCREL=0"], lookup=True))
        PCREL = False
        try:
            return fallbacks(*twin) + ", on the absolute twin"
        finally:
            PCREL = True
    count, entries = list_of(bound)
    # Play all frames, also with -frames, so that both effects use a fallback.
    global MOST_FRAMES
    AREA_AFTER, most = PCREL, MOST_FRAMES
    MOST_FRAMES = None
    try:
        return refused(code, symbols, at, bound, count, entries, work)
    finally:
        AREA_AFTER, MOST_FRAMES = False, most


def refused(code, symbols, at, bound, count, entries, work):
    """Checks that fallback_tune plays with a fallback for both effects, and
    which page areas init rejects (5.1). For a tune with mappings it must
    report -1 if a2 is 0, if the area is before the player or out of its
    reach, and if there is no list of pages. It may not write to the area
    before the player. For a list without pages it must report 0, with a2
    at 0."""
    m = Machine(code, symbols, bound)
    plan = plan_of(count, entries, m.reach, fallback_of(symbols))
    assert plan is not None, "the fallback page area is past the player's reach"
    k = plan[0]
    dropped = {e for e, _, _ in entries[k:]}
    assert dropped == {0, 1}, "init fills %d of %d pages, and effects %s fall back" % (
        k, len(entries), sorted(dropped))
    FELL.clear()
    frames, ticks = check(at, code, symbols, kit=True)[:2]
    assert FELL == {0, 1}, "effects %s ran a page of their fallback" % sorted(FELL)
    # init reports -1, and leaves the memory that it was called with unchanged
    mapped_bound = bound
    workspace = WORK + 0x100
    m = Machine(code, symbols, mapped_bound)
    m.area = 0
    assert m.call("init", a0=FILE, a1=workspace) == 0xFFFFFFFF, \
        "init took a tune that maps a value with no page area"
    m = Machine(code, symbols, mapped_bound)
    below = CODE - 0x400
    m.area = below
    was = bytes(m.mu.mem_read(below, 0x400))
    assert m.call("init", a0=FILE, a1=workspace) == 0xFFFFFFFF, \
        "init took a page area below the player"
    assert bytes(m.mu.mem_read(below, 0x400)) == was, "init wrote below the player"
    m = Machine(code, symbols, mapped_bound)
    m.area = CODE + symbols["ymxr_handlers"] + 32768
    assert m.call("init", a0=FILE, a1=workspace) == 0xFFFFFFFF, \
        "init took a page area past the player's reach"
    block = struct.unpack(">i", mapped_bound[24:28])[0]
    count = struct.unpack(">H", mapped_bound[block:block + 2])[0]
    tag = block + 2 + 4 * count
    for n in range(count):
        at = block + long_at(mapped_bound, block + 2 + 4 * n)
        tag = max(tag, at + 2 + struct.unpack(">H", mapped_bound[at:at + 2])[0])
    assert mapped_bound[tag:tag + 2] == LIST_TAG, "the kit's list is untagged"
    untagged = mapped_bound[:tag] + bytes(2) + mapped_bound[tag + 2:]
    m = Machine(code, symbols, untagged)
    m.area = (FILE + len(untagged) + 1) & ~1
    assert m.call("init", a0=FILE, a1=workspace) == 0xFFFFFFFF, \
        "init took a tune that maps a value without a list"
    square = built("a-mapped-square", effects_tune(
        "a mapped square", 8, [("square", [15, 0], 0)],
        {"A": {0: ("start", 1, 8, 50, 100, 1, 1, 0, [1])}},
        transformations=[("V", [15 - k for k in range(16)])]))[0]
    with open(square, "rb") as f:
        none = bind(f.read(), work)
    assert list_of(none)[1] == [], "the mapped square lists pages"
    m = Machine(code, symbols, none)
    assert m.area == 0 and m.call("init", a0=FILE, a1=workspace) == 0, \
        "init rejected a tune that lists no page, with no area"
    return ("the fallback: %d of %d pages in the area and effects 0 and 1 through their"
            " fallback, %d frames, %d ticks; init reports -1 with no area, with one below the"
            " player, past its reach and without a list, and 0 for a list of no page with no area"
            % (k, len(entries), frames, ticks))


# The cores of rejected: with the ring, with the lookup and the lean tick, and
# with the lookup and the ring. The tune with mappings also needs the deferred
# start (BINARIES.md 2.3).
REJECTED = (0x84, 0x1E, 0x9C)


def rejected():
    """Checks that the chip, the MFP and the vectors of the four timers are
    the same after an init that returns -1 (SPEC.md 4.1). init finds two
    errors only after it has read most of the tune:

    - On a core with the lookup, a tune with mappings has no page area.
    - On a buffered core, the ring has fewer than two slots. This runs for a
      tune with implicit timers and for one with claims at init.

    Without the error, init returns 0 for the same tune and claims its
    timers."""
    work, ran = tempfile.mkdtemp(prefix="ymxr-rejected"), []

    def tune(name):
        """Binds a tune of the kit without -lazy and -restore. These replace
        the implicit timers by a claim list, and init then leaves them to
        the entries of that list."""
        filled = list(FILLS)
        FILLS.clear()
        try:
            with open(os.path.join(ROOT, "doc", "conformance", "tunes", name), "rb") as f:
                return bind(f.read(), work)
        finally:
            FILLS[:] = filled

    def host(m):
        """The registers of the MFP and the vectors of its interrupts."""
        return bytes(m.mu.mem_read(MFP, 0x30)), bytes(m.mu.mem_read(0x100, 0x40))

    def inits(flags, bound, error, area=None, ring=0, enough=0):
        """Calls init with the error, which is another page area or a ring of
        ring bytes, and without it, on the core with these flags. The host
        has its timers, and its handlers end their interrupts themselves."""
        code, symbols = build(flagged(flags))
        name = "%s on %s" % (error, core_name(flags))
        for wrong in (True, False):
            m = Machine(code, symbols, bound)
            if wrong and area is not None:
                m.area = area
            for at, value in ((0x17, 0x48), (0x19, 5), (0x1B, 2), (0x07, 0x20), (0x13, 0x21)):
                m.mu.mem_write(MFP + at, bytes([value]))
            for i, vector in enumerate((0x110, 0x114, 0x120, 0x134)):
                m.mu.mem_write(vector, struct.pack(">I", 0x00FC0000 + 0x100 * i))
            m.mu.mem_write(BUFFERED_HEAD, ring_header(ring if wrong else enough, 0))
            was = host(m)
            got = m.call("init", a0=FILE, a1=BUFFERED_WS, a3=BUFFERED_HEAD if enough else 0)
            assert not m.psg, "init writes %r to the chip: %s" % (m.psg, name)
            if wrong:
                assert got == 0xFFFFFFFF, "init returns %X: %s" % (got, name)
                assert not m.mfp and host(m) == was, \
                    "init returns -1 and writes to the MFP: %s: %s" % (
                        name, ", ".join("%X = $%02X" % (at & 0xFFFFFF, v) for at, v in m.mfp))
                continue
            assert got == 0, "init returns %X without %s" % (got, name)
            claims = m.byte(BUFFERED_WS + equate("WS_CLAIM", symbols)
                            + equate("CL_CLAIMS", symbols))
            assert claims == bound[8] & 15, "init claims %X of the timers %X, without %s" % (
                claims, bound[8] & 15, name)
        ran.append(name)

    # claims.ymxr with claims at init for the timers of its list
    listed = bytearray(tune("claims.ymxr"))
    listed[24 + 4 * listed[9] + 2] = listed[8] & 15
    for flags in REJECTED:
        if not PCREL:
            flags &= ~4                 # the tune may be out of reach
        if flags & 0x10:
            inits(flags, tune("mapped.ymxr"), "mappings without a page area", area=0)
        if flags & 0x80:
            for title, bound in (("implicit timers", tune("four-timers.ymxr")),
                                 ("claims at init", bytes(listed))):
                two = 2 * slot_bytes(Tune(bound, work), build(flagged(flags)), 0)
                inits(flags, bound, "a ring of one slot with " + title, ring=two - 2, enough=two)
    shutil.rmtree(work, ignore_errors=True)
    return "an init that returns -1 leaves the chip, the MFP and the vectors: " + "; ".join(ran)


def fallback_fills(code, symbols, cycles_of):
    """Counts the cycles of the rows in FALLBACK_FILLS on the player with the
    lookup, with the area after the tune as in fallbacks. In every pass
    each of these rows must start or remap only effect 0, and fill one page
    in the mirrored form in the frame, with the number of entries of its
    transformation. Returns for each (start or remap, shape, (fill kind,
    E)) the set of its counts: (the routines from the call to the return,
    the copy) (check, lookup_regions)."""
    global AREA_AFTER, MOST_FRAMES
    AREA_AFTER, most = PCREL, MOST_FRAMES
    MOST_FRAMES = None
    try:
        where = check(fallback_tune(), code, symbols, CyclesOn(cycles_of))[5]
    finally:
        AREA_AFTER, MOST_FRAMES = False, most
    R, fills = where[1], {}
    for f, (events, spent, filled) in enumerate(where[8]):
        row = f % R - FALLBACK_FROM
        if row < 0:
            continue
        if row % 2:
            assert not events and not filled, \
                "frame %d: row %d starts or remaps %s and fills %s" % (f, f % R, events, filled)
            continue
        what, entries = FALLBACK_FILLS[row // 2]
        want = [(0, {"remap": "switch", "start": "start"}[what], "lk")]
        assert events == want and filled == [(1, entries)], \
            "frame %d: row %d runs %s and fills %s, not %s and a page of %d entries" % (
                f, f % R, events, filled, want, entries)
        fills.setdefault((events[0][1], events[0][2], filled[0]), set()).add(
            (spent["routine"], spent["copy"]))
    return fills


def deferred_sizes():
    """Compares the sizes of the player with the deferred start in
    performance.md (A deferred start) with four builds: with and without
    it, each with PC-relative and with absolute addresses. It also compares
    one wide handler and one marked handler of two columns in each."""
    built = {(pcrel, defer): assemble(defines=([] if pcrel else ["-dYMXR_PCREL=0"])
                                      + (["-dYMXR_DEFER=1"] if defer else []))
             for pcrel in (True, False) for defer in (True, False)}
    text = read_doc()
    for defer, label in ((False, "Plain"), (True, "Deferred")):
        counted = tuple(len(built[(pc, defer)][0]) for pc in (True, False))
        assert numbers(text, "Player bytes", label) == counted, (label, counted)
    def instance(defer, shape):
        symbols = built[(True, defer)][1]
        return symbols["ymxr_%s1" % shape] - symbols["ymxr_%s0" % shape]
    for label, shape in (("Wide", "env"), ("Marked pair", "two")):
        counted = instance(True, shape), instance(False, shape)
        assert numbers(text, "PC-relative handler bytes", label) == counted, (label, counted)
    return ("the deferred start: the player %d bytes against %d, every size performance.md"
            " reads" % (len(built[(True, True)][0]), len(built[(True, False)][0])))


def mapped_sizes():
    """Compares the sizes of the player in performance.md with the builds for
    every combination of the address mode, the deferred start and the
    lookup (A deferred start). It also compares the sizes in the section on
    a cut: the four players with the lookup, the bytes that a cut adds to
    them against the release beside it, and the blocks for a cut, each part
    from its label to its end (doc/LINKER.md)."""
    built = {(pcrel, defer, look): build(([] if pcrel else ["-dYMXR_PCREL=0"])
                                         + ([DEFER_ON] if defer else [])
                                         + ([MAP_ON] if look else []))
             for pcrel in (True, False) for defer in (False, True) for look in (True, False)}
    sizes = {key: len(code) for key, (code, _) in built.items()}
    text = read_doc()
    for defer, labels in enumerate((("Plain", "Lookup"), ("Deferred", "Lookup and deferred"))):
        for lookup, label in enumerate(labels):
            counted = tuple(sizes[(pc, defer, lookup)] for pc in (True, False))
            assert numbers(text, "Player bytes", label) == counted, (label, counted)

    def linked(name):
        return numbers(text, "Lookup core (bytes)", name)

    def pieces(defer, block="cut"):
        symbols = built[(True, defer, True)][1]
        return {name[len("ymxr_p_"):]: symbols["ymxr_e_" + name[len("ymxr_p_"):]] - at
                for name, at in symbols.items() if name.startswith("ymxr_p_" + block)}
    now, now_defer = pieces(False), pieces(True)
    effects = {now[name] for name in now if re.match(r"cut\d_", name)}
    old = linked("PC-relative in 0.15.0")
    assert all(linked("Absolute in 0.15.0")), "missing absolute sizes"
    assert linked("PC-relative growth") == tuple(
        sizes[(True, d, True)] - old[d] for d in (False, True))
    assert linked("Cuts") == (sum(now.values()), sum(now_defer.values()))
    routines = sum(v for name, v in now.items() if not re.match(r"cut\d_", name))
    routine_bytes, per_effect = numbers(text, "Cut code", "Without deferred starts")
    assert (routine_bytes, {per_effect}) == (routines, effects)
    assert linked("Copy from frame") == tuple(
        sum(v for name, v in pieces(d, "copy").items() if name.startswith("copy_"))
        for d in (False, True))
    assert linked("Sync and handlers") == tuple(
        sum(pieces(d, "sync").values()) + sum(pieces(d, "copysync").values())
        for d in (False, True))
    assert linked("Claim list") == tuple(sum(pieces(d, "claim").values()) for d in (False, True))
    return ("the lookup: the player %d bytes against %d, every size performance.md reads"
            % (sizes[(True, False, True)], sizes[(True, False, False)]))


def absolute_sizes():
    """Compares the sizes in performance.md for a player with absolute
    addresses (A tick through an absolute address) with the two builds
    without the deferred start: the players, the handlers and the frame
    code of a timer, and the rest. The frame code of the four timers is
    from ymxr_frame to ymxr_regs, and their handlers are from ymxr_tick0 to
    ymxr_reach."""
    near, near_symbols = assemble()
    far, far_symbols = assemble(defines=["-dYMXR_PCREL=0"])
    def span(symbols, first, last):
        return symbols[last] - symbols[first]
    handlers = (span(far_symbols, "ymxr_tick0", "ymxr_reach")
                - span(near_symbols, "ymxr_tick0", "ymxr_reach")) // 4
    frame = (span(near_symbols, "ymxr_frame", "ymxr_regs")
             - span(far_symbols, "ymxr_frame", "ymxr_regs")) // 4
    rest = len(near) - len(far) - 4 * (frame - handlers)
    text = read_doc()
    assert numbers(text, "Player bytes", "Plain") == (len(near), len(far))
    assert numbers(text, "PC-relative vs absolute", "Bytes") == (handlers, frame, rest)
    return "the absolute build: %d bytes against %d, every size performance.md reads" % (
        len(far), len(near))


def halves(code, symbols):
    """Checks a square that is started again on the same target while the
    timer runs, with bits 5 and 6 of the control column at 0 (rule 3(a) of
    SPEC.md 6). The place keeps its row (1.8.4) and the timer its period
    (1.9). So each tick reads the row after the one before, also across the
    two starts, and no half of the wave is written twice.

    The second start is for a square with the two levels exchanged. The row
    moves on and the level comes from the new source, so there the level of
    the tick before is written again.

    check compares every tick with the model. This check reads the rows of
    the ticks in order, and the levels that they write.

    A second tune changes the register of the square: in a start, and in a
    row that sets the target alone, after which a start leaves the target
    unset (5.2.1). A player that writes only the two levels of a new square
    has to write the register as well in these two starts.
    """
    rows = 24
    starts = {0: 1, 8: 2, 16: 3}
    def column(value, first=None):
        return [(first if r == 0 and first is not None else value)
                if r in starts else -1 for r in range(rows)]
    tune = {"format": "ymxs", "version": 3, "tunes": [{
        "title": "A square that keeps its half", "composer": "",
        "writer": "68k/test/emu/test_ymxr.py", "rate": 50, "rows": rows,
        "repeat": 0,
        "sources": [{"name": "fifteen", "repeat": 0, "values": [15, 0]},
                    {"name": "twelve", "repeat": 0, "values": [12, 3]},
                    {"name": "twelve swapped", "repeat": 0, "values": [3, 12]}],
        "registers": {"r7": [0x3E if r == 0 else -1 for r in range(rows)]},
        "timerA": {"shape": column(0), "target": column(8),
                   "source": [starts.get(r, -1) for r in range(rows)],
                   "prescaler": column(200), "count": column(60),
                   "timerReset": column(0, first=1),
                   "placeReset": column(0, first=1)}}]}
    at = built("halves", tune)[0]
    ticked = []
    frames, ticks = check(at, code, symbols, ticked=ticked)[:2]
    mine = [(f, source, row, writes[0][1] & 0x7F)
            for f, i, source, row, writes in ticked if i == 0]
    # One pass has the rows of the table once. The start in row 0 sets bit 5,
    # so each pass begins at row 0 of its first source.
    passes = [[one for one in mine if one[0] // rows == k]
              for k in range(frames // rows)]
    for ran in passes:
        assert [row for _, _, row, _ in ran] == [k % 2 for k in range(len(ran))], \
            "a tick reads the row the tick before it read: %s" % ran
        sources = [source for _, source, _, _ in ran]
        assert sources == sorted(sources) and set(sources) == {1, 2, 3}, \
            "the three squares play in turn: %s" % sources
        one, two = sources.index(2), sources.index(3)
        assert ran[one][3] != ran[one - 1][3], \
            "the first start writes the new square's level: %s" % ran[one - 1:one + 1]
        assert ran[two][3] == ran[two - 1][3], \
            "the second start writes the level again, the row moved on: %s" % (
                ran[two - 1:two + 1],)
    levels = [("fifteen", [15, 0], 0), ("twelve", [12, 3], 0), ("nine", [9, 1], 0)]
    turns = {0: (1, 8), 4: (2, 8), 8: (3, 9), 12: (1, 9), 18: (2, 10), 21: (3, 10)}
    at = built("registers", effects_tune("A square that changes its register", rows, levels, {
        "A": {r: ("start", source, register, 200, 60, int(r == 0), int(r == 0), 0)
              for r, (source, register) in turns.items()}}))[0]
    with open(at, "rb") as f:
        file = f.read()
    with open(at, "wb") as f:
        f.write(edited(file, {(16, EFFECT): 0x80 | 10, (18, EFFECT): 0}))
    ticked = []
    more = check(at, code, symbols, ticked=ticked)[0]
    registers = [writes[0][0] for _, _, _, _, writes in ticked]
    assert {8, 9, 10} == set(registers), "the ticks write the registers %s" % sorted(set(registers))
    return ("a square started again with bits 5 and 6 at 0 keeps its half:"
            " %d frames, %d ticks, and over a change of its register: %d frames, %d ticks"
            % (frames, len(mine), more, len(ticked)))


def loop_tune(mapped, linked=False):
    """A tune whose timers go between short loops and other sources, for
    short_loops. Its sources are a square, short loops of 3, 8, 12 and 16
    rows, one row, and three that have no handler for each row: a loop to row
    3, one of 17 rows and one that plays once. Without mappings there is also
    one of two columns.

    Each timer starts every source over every other and over itself, once
    with a reset of the place and once without. The row after a start is empty,
    or has one of these, in turn: another count, a reset of the place alone, a
    stop, and in a mapped tune a remap. The first two are left out after a
    source that plays once.

    With linked, the short loops of the four timers have at most 3, 8, 12 and
    16 rows, in the order of their effects. There are more ticks between two
    starts, so that a link uses the short loops (doc/LINKER.md, Short loops)."""
    sources = [("a square", [15, 2], 0), ("three rows", [14, 7, 1], 0),
               ("eight rows", [15, 13, 11, 9, 7, 5, 3, 1], 0),
               ("twelve rows", [3, 5, 8, 11, 13, 14, 15, 13, 10, 7, 4, 2], 0),
               ("sixteen rows", list(range(16)), 0), ("one row", [9], 0),
               ("a loop to row 3", [2, 4, 6, 8, 10, 12, 14, 15], 3),
               ("seventeen rows", [1 + r * 5 % 15 for r in range(17)], 0),
               ("a source that plays once", [1 + r * 7 % 15 for r in range(40)], None),
               ("a tone", [[10, 1], [20, 2], [30, 3]], 0)]
    if mapped:
        # a remap has a part for each register of every target of its timer
        # (YMXS, json.md 2.4), so all targets have one
        sources = sources[:-1]

    def circuit(numbers):
        # every ordered pair of two sources once: from each source to those
        # that have not yet come after it (an Eulerian circuit)
        left = {a: list(numbers) for a in numbers}
        path, stack = [], [1]
        while stack:
            if left[stack[-1]]:
                stack.append(left[stack[-1]].pop())
            else:
                path.append(stack.pop())
        return path
    every = 5 if linked else 3
    rates = ((50, 61), (64, 40), (16, 200), (100, 30)) if linked else (
        (50, 97), (64, 151), (50, 219), (100, 60))
    paths = [circuit([s for s, (name, values, _) in enumerate(sources, 1)
                      if not linked or s not in (2, 3, 4, 5) or len(values) <= most])
             for most in (3, 8, 12, 16)]
    timers = {}
    rows = every * 2 * max(len(path) for path in paths)
    for turn, (letter, path) in enumerate(zip("ADBC", paths)):
        ops, register, tone = {}, (8, 9, 10, 6)[turn], (14, 15, 16, 14)[turn]
        for n in range(rows // every):
            at = every * n
            source = path[(n + 7 * turn) % len(path)]
            place = (n + turn) // len(path) % 2
            wide = isinstance(sources[source - 1][1][0], list)
            by, period = rates[(n + turn) % 4]
            run = [0, [1], [2], [1], 0, [2], [2]][(n + turn) % 7] if mapped else 0
            ops[at] = ("start", source, tone if wide else register, by, period,
                       int(n % 3 == 0), place, 0) + ((run,) if mapped else ())
            then = (n * 5 + n // len(path) + turn) % (7 if mapped else 4)
            if then in (1, 2) and sources[source - 1][2] is None:
                # At the end of this source the timer stops, and a row that
                # sets the rate would start it again (SPEC.md 1.9).
                continue
            if then == 1:
                ops[at + 1] = ("retune", by, period + 20, 0, 0)
            elif then == 2:
                ops[at + 1] = ("retune", by, period, 0, 1)
            elif then == 3:
                ops[at + 1] = ("stop",)
            elif then > 3:
                ops[at + 1] = ("remap", [0, [1], [2]][(n + n // 3) % 3])
        timers[letter] = ops
    tables = [("half", [v // 2 for v in range(32)]),
              ("turned", [15 - v if v < 16 else v for v in range(32)])]
    tune = effects_tune("Short loops", rows, sources, timers,
                        transformations=tables if mapped else None)
    return tune, rows


def loop_ticks(at, code, symbols, every, first):
    """Plays a tune, and runs ticks between the rows that a start or a remap
    of a short loop writes (68k/player/loops.S, ymxr_lprows): before each of
    them, counted from `first`, whose number is a multiple of `every`. A tick
    that is due at level 7 comes at the end of the window.

    The start or the remap must come between two ticks: those before it play
    the old source, and those after it the new one, each at the row after the
    one before. Returns the number of ticks that ran inside a call."""
    with open(at, "rb") as f:
        file = f.read()
    work = tempfile.mkdtemp()
    bound = bind(file, work)
    tune = Tune(bound, work)
    m = Machine(code, symbols, bound, every=True)
    workspace = WORK + 0x100
    model = Model(tune)
    model.most = row_handlers(code, symbols)
    timers = Timers.of_machine(m, tune.effects,
                               claims_of(m, workspace, symbols, tune.claim_list is not None))
    m.timers = timers
    assert m.call("init", a0=FILE, a1=workspace) == 0, "init rejected the tune"
    timers.apply(m.mfp)
    # the writes of a row: movep.w d3,SQ_SEL(a5)
    begin = symbols["ymxr_lprows"]
    writes = {CODE + a for a in range(begin, begin + 100, 2) if code[a:a + 2] == b"\x07\x8d"}
    assert len(writes) == (2 if "ymxr_look" in symbols else 1), "the writes of a row: %s" % writes
    records = {workspace + equate("WS_FX", symbols) + i * equate("FX_SIZE", symbols): i
               for i in range(4)}
    ran = 0
    for f in range(tune.R - 1):
        was = copy.deepcopy(model, {id(tune): tune})
        inside, seen = {}, Counter()

        def tick(i):
            before = len(m.psg)
            m.fire(TIMER[i]["vector"])
            inside.setdefault(i, []).append(masked(m.psg[before:]))
            del m.psg[before:]
        done = m.call("play", a0=workspace, stops=writes)
        while done is None:
            i = records[m.mu.reg_read(UC_M68K_REG_A3)]
            seen[i] += 1
            if was.fx[i]["running"] and seen[i] >= first and (seen[i] - first) % every == 0:
                if (m.status() >> 8) & 7 == 7:
                    stops, m.stops = m.stops, set()
                    m.window_end()
                    m.stops, m.stopped = stops, None
                tick(i)
            done = m.go_on()
        assert done == 0, "frame %d: the tune has ended" % f
        frame = m.psg
        # the start comes after s of the n ticks of its effect
        for i, wrote in inside.items():
            ran += len(wrote)
        fits = None
        for s in itertools.product(*[range(len(wrote) + 1) for wrote in inside.values()]):
            one = copy.deepcopy(was, {id(tune): tune})
            ok = all(masked(one.tick(i)[0]) == w for (i, wrote), n in zip(inside.items(), s)
                     for w in wrote[:n])
            if ok:
                want = one.frame()
                ok = all(masked(one.tick(i)[0]) == w for (i, wrote), n in zip(inside.items(), s)
                         for w in wrote[n:])
            if ok:
                fits = one
                break
        assert fits is not None, "frame %d: the ticks between the rows write %s, which is neither" \
            " the source before nor the one after" % (f, inside)
        model = fits
        assert masked(frame) == masked(want), "frame %d: the frame writes %s, not %s" % (
            f, frame, want)
        timers.apply(m.mfp)
        for i in range(4):
            if model.fx[i]["running"]:
                running(m, symbols, model, i, "frame %d, ticks between the rows: " % f)
        for k in timers.due(MFP_CLOCK / tune.rate):
            write, _ = model.tick(k)
            m.interrupt(TIMER[k]["vector"])
            assert masked(m.psg) == masked(write), \
                "frame %d: a tick of effect %d wrote %s, not %s" % (f, k, m.psg, write)
            timers.apply(m.mfp)
    return ran


def fewer_rows(code, symbols, most):
    """The player with handlers for the rows of a short loop as a link can
    leave them: up to row most[i] - 1 for effect i, or those of a square for
    2. It has the two words that the link writes (doc/LINKER.md): the mask of
    the effects, and the distance to the last handler. The handlers that a
    link leaves out are still in the code."""
    code = bytearray(code)
    at = symbols["ymxr_k_four"]
    code[at:at + 2] = struct.pack(">H", sum(1 << i for i in range(4) if most[i] > 2))
    for i in range(4):
        at = symbols["ymxr_sq%d" % i] + equate("LP_ROWS")
        code[at:at + 2] = struct.pack(">H", (most[i] - 1) * symbols["SQ_OTHER"])
    return bytes(code)


def short_loops(defines):
    """Checks the short loops, which have a handler for each row
    (68k/player/loops.S), in the player with YMXR_LOOPS=1, and with the lookup
    also through transformations. loop_tune has the tunes. In the edits, a row
    sets the target alone, and the start after it leaves its target unset
    (SPEC.md 5.2.1). check compares every tick, the rows in the handlers and
    the vector with the model, and loop_ticks the ticks between the rows that a
    start writes. Then the same tune plays on two players in which each effect
    has another number of handlers (fewer_rows). A short loop with more rows is
    on the general handler there. The last player is that of the complete core
    (YMXR_LOOPS=2), where every short loop is on the general handler.

    With -linked, the players are those that ymxr-sndh links for the two tunes.
    Each effect must have the handlers for its longest short loop. Without
    -linked and without other switches, loop_costs counts the starts."""
    out = [] if LINKED or defines else [loop_costs()]
    for mapped in (False, True) if LINKED else ():
        at = built("linked-loops", loop_tune(mapped, linked=True)[0])[0]
        code, symbols, said, _ = linked_player(at, defines)
        assert row_handlers(code, symbols) == [4, 8, 12, 16], \
            "the link has handlers for %s rows" % row_handlers(code, symbols)
        out.append("%s%d frames, %d ticks, on %s" % (
            ("through transformations: " if mapped else "",) + check(at, code, symbols)[:2]
            + (said.split(",")[0],)))
    for mapped in () if LINKED else (False, True):
        code, symbols = build(switched(defines, lookup=mapped) + [LOOPS_ON])
        assert row_handlers(code, symbols) == [16] * 4, "the player has handlers for 16 rows"
        tune, rows = loop_tune(mapped)
        at = built("short-loops", tune)[0]
        with open(at, "rb") as f:
            file = f.read()
        # a row that sets the target alone, before a start or a remap that
        # leaves it unset
        edits = {}
        for n in range(4, rows - 3, 21):
            edits[(n + 1, EFFECT)] = 0x80 | (9 if n % 2 else 8)
            if n % 3 == 0:
                edits[(n + 2, EFFECT)] = 0
        with open(at, "wb") as f:
            f.write(edited(file, edits))
        frames, ticks = check(at, code, symbols)[:2]
        between = sum(loop_ticks(at, code, symbols, every, first)
                      for every, first in ((1, 1), (2, 1), (3, 2), (100, 1), (100, 2), (100, 3)))
        for most in ([2, 4, 8, 12], [12, 8, 2, 16]):
            other = fewer_rows(code, symbols, most)
            assert row_handlers(other, symbols) == most, "the player has handlers for %s rows" % most
            more = check(at, other, symbols)[:2]
            frames, ticks = frames + more[0], ticks + more[1]
        whole, symbols = build(switched(defines, lookup=mapped) + [LOOPS_IN])
        assert row_handlers(whole, symbols) == [2] * 4, "the complete core uses short loops"
        more = check(at, whole, symbols)[:2]
        frames, ticks = frames + more[0], ticks + more[1]
        out.append("%s%d frames, %d ticks, and %d between the rows of a start" % (
            "through transformations: " if mapped else "", frames, ticks, between))
    return "short loops of 2 to 16 rows, over each other and over other sources: " + "; ".join(out)


# The starts and the remaps of loop_costs: the label of the row in
# performance.md, and the frame of the tune.
LOOP_COSTS = (("The first start", 0), ("A start over a loop with as many rows", 8),
              ("The same with a place reset", 16), ("A start over a source of one row", 32),
              ("A start over a loop with one row more", 48), ("A remap", 56),
              ("A remap to the identity", 60), ("A remap from the identity", 64))


def loop_costs():
    """Compares the cycles of a start and of a remap of a short loop with
    performance.md, Short loops: those that they add to a frame of the player
    with YMXR_LOOPS=1, against the same frame of the player without it. Timer A
    plays the loops, first without and then with transformations. The first
    start is read in the first pass of the tune, and the others in the
    second."""
    sys.path.insert(0, os.path.join(DTX_REPO, "68k", "test", "emu"))
    import test_dtx
    with_movep(test_dtx)
    rows, lengths, text, stale = 72, (2, 4, 8, 16), read_doc(), []
    tables = [("half", [v // 2 for v in range(32)]),
              ("turned", [15 - v if v < 16 else v for v in range(32)])]
    def start(s, by, place, *mapping):
        return ("start", s, 8, 50, 97, by, place, 0) + mapping
    for mapped, table in ((False, "Added to a frame, by rows"),
                          (True, "Added through a transformation, by rows")):
        added = {}
        for length in lengths:
            one = ([1],) if mapped else ()
            sources = [("a", [(r * 5 + 3) % 15 for r in range(length)], 0),
                       ("b", [(r * 7 + 1) % 15 for r in range(length)], 0), ("one row", [9], 0),
                       ("a row more", [(r * 7 + 1) % 15 for r in range(length + 1)], 0)]
            ops = {0: start(1, 1, 1, *one), 8: start(2, 0, 0, *one), 16: start(1, 0, 1, *one),
                   24: start(3, 0, 0, *([0] if mapped else [])), 32: start(2, 0, 0, *one),
                   40: start(4, 0, 0, *one), 48: start(1, 0, 0, *one)}
            if mapped:
                ops.update({52: ("remap", [2]), 56: ("remap", [1]), 60: ("remap", 0),
                            64: ("remap", [1])})
            at = built("loop-costs", effects_tune("The costs of a short loop", rows, sources,
                       {"A": ops}, transformations=tables if mapped else None))[0]
            cost = [check(at, *build(switched([], lookup=mapped) + loops), CyclesOn(test_dtx))[2]
                    for loops in ([], [LOOPS_ON])]
            for label, frame in LOOP_COSTS[:8 if mapped else 5]:
                f = frame + rows if frame else 0
                added.setdefault(label, []).append(cost[1][f] - cost[0][f])
        for label, cycles in added.items():
            compare_row(stale, text, table, label, *cycles)
    assert not stale, "; ".join(stale)
    return "the starts and the remaps with the cycles of performance.md"


def voices(code, symbols):
    """Checks targets that write several registers (SPEC.md 2.1). A source of
    three columns on setVoiceA changes the period and the volume of the
    voice at once, and one of two columns plays on setNoiseB.

    A YM dump names one register for each of its effects, not a voice, so
    no dump converts to such a tune, and it is made here as a YMXS
    structure. The model has one write for each column, and check compares
    the player with it: the handler, the place and the vector.
    """
    rows = 32
    def column(ats, value):
        return [value if r in ats else -1 for r in range(rows)]
    starts = (0, 8, 16, 24)
    tune = {"format": "ymxs", "version": 4, "tunes": [{
        "title": "A target of several registers", "composer": "",
        "writer": "68k/test/emu/test_ymxr.py", "rate": 50, "rows": rows,
        "repeat": 0,
        "sources": [
            {"name": "voice A", "repeat": 0,
             "values": [[0, 1, 15], [128, 1, 12], [0, 2, 9], [128, 2, 6],
                        [0, 1, 11], [64, 1, 14], [0, 3, 7], [64, 3, 10]]},
            {"name": "noise B", "repeat": 0,
             "values": [[3, 15], [7, 11], [11, 8], [15, 4]]}],
        "registers": {"r7": column((0,), 0x34), "r10": column((0,), 0),
                      "r11": column((0,), 0), "r12": column((0,), 0),
                      "r13": column((0,), 0)},
        "timerA": {"shape": column(starts, 0), "target": column(starts, 17),
                   "source": column(starts, 1), "prescaler": column(starts, 50),
                   "count": column(starts, 80), "timerReset": column(starts, 1),
                   "placeReset": column(starts, 1)},
        "timerD": {"shape": column(starts, 0), "target": column(starts, 23),
                   "source": column(starts, 2), "prescaler": column(starts, 100),
                   "count": column(starts, 90), "timerReset": column(starts, 1),
                   "placeReset": column(starts, 1)}}]}
    at, version = built("voices", tune)
    assert version == WRITTEN, \
        "a tune with a source of several columns is version 7 (SPEC.md 3.3.5)"
    frames, ticks = check(at, code, symbols)[:2]
    return ("a target of three registers and one of two: %d frames, %d ticks"
            % (frames, ticks))


def widekept(code, symbols):
    """Checks starts through ymxr_widestart, for a source that is counted or
    has several columns, with bits 5 and 6 of the control column at 0 and a
    running timer. The place must keep its row, modulo R of the new source
    (SPEC.md 1.8.4).

    inside runs one tick where the window at level 7 of the routine begins,
    and one where it ends. The first tick reads the old source, and the
    start must read the place that this tick leaves. If the start read the
    place before the window, the new source would begin a row too early.
    The second tick must read the new source at that place. If the vector
    were set after the window, that tick would run the old handler, and the
    new source would again be a row behind.

    There are five tunes on Timer A, each with two sources in turn at rows
    0, 6, 12, 18 and 24. In the first one both have two columns on
    setToneA. In the other four, the first source has one column on R10,
    for the general handler. The second is a kind that the routine starts:
    two columns on setToneA, three on setVoiceA, a counted column on R0,
    and two counted columns on setEnvelope.

    Each tune has ticks at four points: the two of the window, the head of
    the step of effect 0, and the point after the last step. The four with
    the general handler have two more, for the window of its start, at rows
    12 and 24, where the source for R10 starts after the other one. If that
    start set the vector after its window, a tick due in the window would
    run the handler of the other source.
    """
    rows = 30
    starts = (0, 6, 12, 18, 24)
    def column(at):
        return [at(starts.index(r)) if r in starts else -1 for r in range(rows)]
    tones = [[16 * k + 2, 2] for k in range(6)]
    kinds = (
        ("Two sources of two columns", ("eight tones", [[16 * k + 1, 1] for k in range(8)]),
         ("six tones", tones), (14, 14), {"r7": 0x3E, "r8": 15}),
        ("A source of two columns after the general handler", None,
         ("six tones", tones), (10, 14), {"r7": 0x3E, "r8": 15}),
        ("A source of three columns after the general handler", None,
         ("voice A", [[0, 1, 15], [128, 1, 12], [0, 2, 9], [128, 2, 6], [0, 1, 11],
                      [64, 1, 14]]), (10, 17), {"r7": 0x3E}),
        ("A counted source after the general handler", None,
         ("sweep", [200, 220, 240, 255, 240, 220]), (10, 0), {"r7": 0x3E, "r1": 1, "r8": 12}),
        ("A counted source of two columns after the general handler", None,
         ("sweep", [[0, 2], [128, 3], [0, 5], [64, 8], [0, 13], [192, 21]]), (10, 20),
         {"r7": 0x3E, "r8": 0x10, "r13": 10}))
    global MOST_FRAMES
    # The five tunes have 300 frames in all. They are played completely, also
    # with -frames, because the points are in rows 6 to 24.
    most, MOST_FRAMES = MOST_FRAMES, None
    frames = ticks = 0
    try:
        for title, first, then, targets, registers in kinds:
            want = 4 if first else 6
            # 17 rows, for which no player has a handler each
            first = first or ("volumes", [k % 8 + 4 for k in range(17)])
            tune = {"format": "ymxs", "version": 4, "tunes": [{
                "title": title, "composer": "", "writer": "68k/test/emu/test_ymxr.py",
                "rate": 50, "rows": rows, "repeat": 0,
                "sources": [{"name": name, "repeat": 0, "values": values}
                            for name, values in (first, then)],
                "registers": {r: [v] + [-1] * (rows - 1) for r, v in registers.items()},
                "timerA": {"shape": column(lambda k: 0),
                           "target": column(lambda k: targets[k % 2]),
                           "source": column(lambda k: 1 + k % 2),
                           "prescaler": column(lambda k: 50), "count": column(lambda k: 80),
                           "timerReset": column(lambda k: 1 if k == 0 else 0),
                           "placeReset": column(lambda k: 1 if k == 0 else 0)}}]}
            at = built("widekept", tune)[0]
            played = check(at, code, symbols)
            assert len(played[6]) == want, "%s: a tick at %d boundaries, not %d" % (
                title, len(played[6]), want)
            frames, ticks = frames + played[0], ticks + played[1]
    finally:
        MOST_FRAMES = most
    return ("a start of several columns or of a counted source at the running row, and one"
            " of the general handler after it, a tick where each window opens and one where"
            " it closes: %d tunes, %d frames, %d ticks" % (len(kinds), frames, ticks))


def envelope(code, symbols):
    """Checks setEnvelope (SPEC.md 2.1.3) with a source of two columns on
    target 20. The marker is bit 7 of the high byte of the envelope period,
    so that column has values from 0 to 127. The rows change the period
    with a repeating shape, with voice A on the envelope (R8 bit 4) and its
    tone on.

    This target writes R11 and R12, which both have eight bits. Every other
    target of several registers has its marker in a register of seven bits
    or fewer. The model reads the marker from the high byte, and check
    compares the player with it.
    """
    rows = 24
    def column(ats, value):
        return [value if r in ats else -1 for r in range(rows)]
    starts = (0, 12)
    tune = {"format": "ymxs", "version": 4, "tunes": [{
        "title": "The envelope period a source", "composer": "",
        "writer": "68k/test/emu/test_ymxr.py", "rate": 50, "rows": rows,
        "repeat": 0,
        "sources": [
            {"name": "sweep", "repeat": 0,
             "values": [[0, 2], [128, 3], [0, 5], [64, 8], [0, 13], [192, 21]]}],
        "registers": {"r7": column((0,), 0x3E), "r0": column((0,), 0x80),
                      "r1": column((0,), 1), "r8": column((0,), 0x10),
                      "r13": column(starts, 10)},
        "timerB": {"shape": column(starts, 0), "target": column(starts, 20),
                   "source": column(starts, 1), "prescaler": column(starts, 64),
                   "count": column(starts, 120), "timerReset": column(starts, 1),
                   "placeReset": column(starts, 1)}}]}
    at, version = built("envelope", tune)
    assert version == WRITTEN, \
        "a source on setEnvelope is counted, in a tune of version 7 (SPEC.md 3.3.5)"
    frames, ticks = check(at, code, symbols)[:2]
    return ("the envelope period a counted source of two columns: %d frames, %d ticks"
            % (frames, ticks))


def sources_end(bound):
    """The offset of the last byte of the sources in a bound tune: the end of
    the last column in the DTX1 table of each source, which is (C - 1)
    strides after its first column (SPEC.md 3.1.2, BINARIES.md 1.2)."""
    version = struct.unpack(">H", bound[4:6])[0]
    index = 24 + 4 * max(0, version - 9)
    last = 0
    for s in range(bound[9]):
        table = long_at(bound, index + 4 * s) & 0x7FFFFFFF
        rows = long_at(bound, table + 4)
        columns = struct.unpack(">H", bound[table + 8:table + 10])[0]
        last = max(last, table + 16 + ((rows + 1) & ~1) * (columns - 1) + rows - 1)
    return last


def outofreach(code, symbols):
    """Checks that init reports -1 for a tune whose sources are out of the
    reach of a signed word (BINARIES.md 5.5). In the other checks the
    sources are always within reach.

    The reach counts from ymxr_handlers, the first byte of the handlers.
    This is the head of the first handler for a sync target. Init must
    report 0 for sources that end within 32,767 bytes of it. It must report
    -1 for sources that end a byte or two later, although these are still
    within reach of ymxr_tick0.
    """
    work = tempfile.mkdtemp()
    with open(os.path.join(ROOT, "doc", "conformance", "tunes",
                           "turrican.ymxr"), "rb") as f:
        bound = bind(f.read(), work)
    assert bound is not None, "the binder rejected the tune"
    workspace = WORK + 0x100
    assert Machine(code, symbols, bound).call("init", a0=FILE, a1=workspace) == 0, \
        "init rejected a tune the handlers reach"
    far = WORK - 0x10000
    m = Machine(code, symbols, bound)
    m.mu.mem_write(far, bound)
    m.image(far, bound)
    assert m.call("init", a0=far, a1=workspace) & 0xFFFFFFFF == 0xFFFFFFFF, \
        "init took a tune %d bytes from the handlers" % (far - CODE)
    first = CODE + symbols["ymxr_handlers"]
    assert first + 32768 <= CODE + symbols["ymxr_tick0"] + 32767, \
        "the handlers of a target of a sync are not before ymxr_tick0"
    last = sources_end(bound)
    said = []
    for end, want in ((first + 32767, 0), (first + 32768, 0xFFFFFFFF)):
        # the tune is on an even address, with the last byte of its sources at
        # end or one byte after it
        at = (end - last + (1 if want else 0)) & ~1
        m = Machine(code, symbols, bound)
        m.mu.mem_write(at, bound)
        m.image(at, bound)
        got = m.call("init", a0=at, a1=workspace) & 0xFFFFFFFF
        assert got == want, "init reports %d for sources that end %d bytes past the first" \
            " byte of the handlers" % (got - (1 << 32) if got >> 31 else got, at + last - first)
        said.append(at + last - first)
    return ("a tune %d bytes off: init reports -1; sources that end %d and %d bytes past the"
            " handlers' first byte: init reports 0 and -1" % (far - CODE, said[0], said[1]))


# The patch in 68k/test/sizes that adds a second copy of steps 6 and 7 of the
# frame, for a row with 0 in the shape column (sizes.md), and how many frames
# of each dump the check of sizes counts.
SIZES_PATCH = "two-copies.patch"
SIZES_FRAMES = 1000


def patched(names):
    """The bytes and the symbols of the player after the patches of
    68k/test/sizes with these names, applied in order to a copy of 68k/.
    The copy is in a folder with a short path outside the folder of the
    run, because rmac stops on an include path longer than about 130
    characters. The copy is removed if it assembles, and kept if it does
    not."""
    work = tempfile.mkdtemp(prefix="ymxr", dir="/tmp" if os.path.isdir("/tmp") else None)
    shutil.copytree(os.path.join(ROOT, "68k"), os.path.join(work, "68k"),
                    ignore=shutil.ignore_patterns("test"))
    for name in names:
        r = spawned(["patch", "-s", "-p1", "-d", work, "-i",
                     os.path.join(ROOT, "68k", "test", "sizes", name)], capture_output=True)
        assert r.returncode == 0, "%s does not apply: %s" % (name, r.stdout.decode()
                                                            + r.stderr.decode())
    built = assemble("YMXR.S", DEFINES, os.path.join(work, "68k"))
    shutil.rmtree(work)
    return built


def sizes(code, symbols):
    """Compares the cycles in sizes.md with a count of every call and every
    tick in the first SIZES_FRAMES frames of the eleven dumps in ym/test.
    The cycle counter of DTX counts them on the player as it is and on the
    patched one. The player has only one copy of steps 6 and 7. A call on
    it must cost as many more cycles as sizes.md has, and a tick the same."""
    global MOST_FRAMES
    assert not DEFINES, "the check of sizes counts the player as it is, with no switch"
    sys.path.insert(0, os.path.join(DTX_REPO, "68k", "test", "emu"))
    import test_dtx
    with_movep(test_dtx)
    players = [(code, symbols), patched([SIZES_PATCH])]
    dumps = sorted(os.path.join(ROOT, "ym", "test", f)
                   for f in os.listdir(os.path.join(ROOT, "ym", "test")) if f.endswith(".ym"))
    most, MOST_FRAMES = MOST_FRAMES, SIZES_FRAMES
    try:
        counted = [[check(ym, one, named, CyclesOn(test_dtx))[2:5] for ym in dumps]
                   for one, named in players]
    finally:
        MOST_FRAMES = most
    now, copy_ = counted
    means, calls, ticks = [], [], []
    for a, b in zip(now, copy_):
        more = [x - y for x, y in zip(a[0], b[0])]
        means.append(sum(more) / len(more))
        calls.extend(more)
        ticks.append(a[1:] == b[1:])
    assert all(ticks), "the second copy of steps 6 and 7 moves a tick"
    expected = (str(len(dumps)), "{:,}".format(SIZES_FRAMES),
                "%+d to %+d" % (round(min(means)), round(max(means))),
                "%+d to %+d" % (min(calls), max(calls)), "0")
    row = doc_row(read_doc("sizes"), "Change", "One copy")
    assert row[:5] == expected, (row, expected)
    return ("one copy of steps 6 and 7 against two: %d dumps, a call %d to %d more on average,"
            " %+d to %+d, the ticks as they are" % (len(dumps), round(min(means)), round(max(means)),
                                        min(calls), max(calls)))


def placing(defines):
    """The bytes and the symbols of the player with these switches. It also
    sets the address of the tune and the offsets in the handlers, which the
    checks read, to those of this player."""
    global FILE
    global TICK_SEL, TICK_PTR, SQ_SEL, SQ_VAL, ONE_SEL, ONE_VAL
    global TW_SEL1, TW_PTR1
    global TICKC_SEL, TICKC_PTR
    global TWC_SEL1, TWC_PTR1
    code, symbols = build(defines)
    FILE = placed(len(code))
    TICK_SEL = equate("TICK_SEL", symbols)
    TICK_PTR = equate("TICK_PTR", symbols)
    SQ_SEL = equate("SQ_SEL", symbols)
    SQ_VAL = equate("SQ_VAL", symbols)
    ONE_SEL = equate("ONE_SEL", symbols)
    ONE_VAL = equate("ONE_VAL", symbols)
    TW_SEL1 = (equate("TW2_SEL1", symbols), equate("TW3_SEL1", symbols))
    TW_PTR1 = (equate("TW2_PTR1", symbols), equate("TW3_PTR1", symbols))
    TICKC_SEL = equate("TICKC_SEL", symbols)
    TICKC_PTR = equate("TICKC_PTR", symbols)
    TWC_SEL1 = equate("TWC_SEL1", symbols)
    TWC_PTR1 = equate("TWC_PTR1", symbols)
    return code, symbols


# The tunes of the kit with which the cycles of a claim list are counted, each
# bound with -lazy -restore2. Together they have all cases. Each of the four
# timers is claimed for the first time, restored at the end of a call, and
# claimed again. A call has one entry of the list, and two. After its entries
# the list can continue within the pass, or be at its end in a loop with
# entries. In turrican-2 it can be at its end in a loop without entries.
CLAIM_TUNES = ("four-timers.ymxr", "sync-starts.ymxr", "chambers.ymxr", "counted.ymxr",
               "deferred.ymxr", "voices.ymxr", "turrican-2.ymxr")


def claim_cycles(defines):
    """Compares the cycles of the claim list in performance.md with a count.
    The cycle counter of DTX counts them for CLAIM_TUNES, on the player of
    this run and on that player with the lookup. The table has the branch
    past the comparison, the comparison if the next entry is for a later
    row, the rest of a call with entries, each claim and each restore, its
    window at level 7, and the writes of the masks."""
    sys.path.insert(0, os.path.join(DTX_REPO, "68k", "test", "emu"))
    import test_dtx
    with_movep(test_dtx)
    kit = os.path.join(ROOT, "doc", "conformance", "tunes")
    was, filled = list(DEFINES), list(FILLS)
    FILLS[:] = ["-lazy", "-restore2"]
    counted = ClaimCycles(test_dtx)
    try:
        for lookup in (False, True):
            DEFINES[:] = switched(defines, lookup=lookup)
            code, symbols = build(DEFINES)
            for name in CLAIM_TUNES:
                check(os.path.join(kit, name), code, symbols, counted, kit=True)
    finally:
        DEFINES[:] = was
        FILLS[:] = filled
    text = read_doc()
    def values(found, what):
        assert found, "the check of the claim list's cycles counted no " + what
        return sorted(set(found))

    past, compare, pass_, wrap, branch, extra = (
        numbers(text, "Call path", label)[0] for label in (
            "Skip comparison", "Later row", "Entries then later row",
            "Entries then loop", "Entries then skip", "Each additional entry"))
    first, window = numbers(text, "Entry", "Claim")
    again, kept_window = numbers(text, "Entry", "Claim with saved handler")
    assert window == kept_window
    restore, windows = doc_row(text, "Entry", "Restore")
    low, high = map(int, restore.split(" or "))
    w_low, w_high = map(int, windows.split(" or "))
    deferred, w_deferred = numbers(text, "Entry", "Deferred restore surcharge")
    masks = [n for label in ("Default", "Lookup") for n in numbers(text, "Mask writes", label)]
    base = {kind: rest for count, rest, kind in counted.runs if count == 1}
    over = {(rest - base[kind]) // (count - 1) for count, rest, kind in counted.runs
            if count > 1 and kind in base and (rest - base[kind]) % (count - 1) == 0}
    unmatched = [(count, rest, kind) for count, rest, kind in counted.runs
                 if kind not in base or count > 1 and rest - base[kind] not in
                 [(count - 1) * x for x in over]]
    assert not unmatched and len(over) == 1, \
        "the calls with entries ran %s" % sorted(set(counted.runs))
    claims = {kept: values([c for _, _, r, k, c in counted.entries if not r and k == kept],
                           "claim") for kept in (False, True)}
    restores = {defer: values([c for (_, d), _, r, _, c in counted.entries if r and d == defer],
                              "restore") for defer in (False, True)}
    windows = {what: values([c for (_, d), c, n in counted.windows
                             if n.startswith(what[0]) and d == what[1]], what[0] + " window")
               for what in (("claim", False), ("claim", True), ("restore", False),
                            ("restore", True))}
    spans = [f(values([c for (l, _), c in counted.masks if l == lookup], "masks"))
             for lookup in (False, True) for f in (min, max)]
    got = {"the branch past the comparison": (values(counted.past, "branch"), [past]),
           "the comparison": (values(counted.compared, "comparison"), [compare]),
           "the rest of a call with entries": (
               [base.get("pass"), base.get("wrap"), base.get("branch"), min(over)],
               [pass_, wrap, branch, extra]),
           "a claim at the tick handler": (claims[False], [first]),
           "a claim at a kept handler": (claims[True], [again]),
           "a restore": (restores[False], [low, high]),
           # with the deferred start, only the restores that deferred.ymxr
           # does are counted, each with one of the two numbers
           "a restore with the deferred start in": (
               restores[True], [x + deferred for x in (low, high)
                                if x + deferred in restores[True]]),
           "the window of a claim": (windows[("claim", False)] + windows[("claim", True)],
                                     [window, window]),
           "the window of a restore": (windows[("restore", False)], [w_low, w_high]),
           "the window of a restore with the deferred start in": (
               windows[("restore", True)], [x + w_deferred for x in (w_low, w_high)
                                            if x + w_deferred in windows[("restore", True)]]),
           "the masks": (spans, masks)}
    changes = {(l, i, r) for (l, _), i, r, _, _ in counted.entries}
    assert changes == {(l, i, r) for l in (False, True) for i in range(4)
                       for r in (False, True)}, \
        "the check of the claim list's cycles performed %s alone" % sorted(changes)
    wrong = ["%s: %s, and performance.md reads %s" % (what, count, doc)
             for what, (count, doc) in got.items() if count != doc]
    assert not wrong, "the counted cycles of the claim list: " + "; ".join(wrong)
    return ("the claim list over %d tunes of the kit bound with -lazy -restore2: the branch past"
            " the comparison %d cycles, the comparison %d, a call with entries %d more, a"
            " claim %d and a restore %d to %d, as performance.md reads them"
            % (len(CLAIM_TUNES), past, compare, pass_, first, low, high))


def wholebyte(code, symbols):
    """Checks a source whose one column fills its byte (SPEC.md 3.1). setR0 is
    the fine byte of the tone, which uses all bits. Its rows therefore do
    not have a marker, and the player counts them. In the source index of a
    tune from version 7 on, bit 31 marks such a source.

    The rows have values up to 255, which do not fit beside a marker, so no
    version before 7 could have this tune. The model counts the rows as the
    handler does. check compares the player with it: the handler, the
    place, the counter and the vector.
    """
    rows = 24
    def column(ats, value):
        return [value if r in ats else -1 for r in range(rows)]
    starts = (0, 12)
    tune = {"format": "ymxs", "version": 4, "tunes": [{
        "title": "A column that fills its byte", "composer": "",
        "writer": "68k/test/emu/test_ymxr.py", "rate": 50, "rows": rows,
        "repeat": 0,
        "sources": [
            {"name": "sweep", "repeat": 0,
             "values": [200, 220, 240, 255, 240, 220]},
            {"name": "fall", "repeat": None,
             "values": [128, 160, 192, 224]}],
        "registers": {"r7": column((0,), 0x3E), "r1": column((0,), 1),
                      "r8": column((0,), 12)},
        "timerA": {"shape": column(starts, 0), "target": column(starts, 0),
                   "source": [1 if r == 0 else (2 if r == 12 else -1)
                              for r in range(rows)],
                   "prescaler": column(starts, 50),
                   "count": column(starts, 100), "timerReset": column(starts, 1),
                   "placeReset": column(starts, 1)}}]}
    at, version = built("wholebyte", tune)
    assert version == WRITTEN, \
        "a tune with a counted source is version 7 (SPEC.md 3.3.5)"
    frames, ticks = check(at, code, symbols)[:2]
    return ("a column that fills its byte: %d frames, %d ticks"
            % (frames, ticks))


def aimed(m, symbols, i):
    """Whether the vector of effect i is that of its handler for copy from
    frame (68k/player/copy.S, ymxr_cx0, ymxr_cxon)."""
    if "ymxr_cx0" not in symbols:
        return False
    at = CODE + symbols["ymxr_cx%d" % i]
    return at <= m.long(TIMER[i]["vector"]) < at + symbols["ymxr_cx1"] - symbols["ymxr_cx0"]


def row_handlers(code, symbols):
    """For how many rows each effect of a player has a handler: 2, those of a
    square, or more if the player uses short loops for the effect. The bit
    of the effect in ymxr_k_four is then set, and LP_ROWS is the distance to
    its last handler (68k/player/ticks.S, ROWS)."""
    def word(at):
        return struct.unpack(">H", code[at:at + 2])[0]
    used = word(symbols["ymxr_k_four"]) if "ymxr_k_four" in symbols else 0
    return [word(symbols["ymxr_sq%d" % i] + equate("LP_ROWS")) // symbols["SQ_OTHER"] + 1
            if used >> i & 1 else 2 for i in range(4)]


def by_rows(tune, s, most):
    """Whether source s has a handler for each row in a player that has them
    for `most` rows. It is a marked source of one column that repeats from
    row 0. In a tune with cuts only a square has them (68k/player/init.S)."""
    if s == tune.copy or tune.counted[s]:
        return False
    _, R, RR, columns = tune.sources[s]
    return len(columns) == 1 and RR == 0 and 2 <= R <= (2 if tune.cut_at is not None else most)


def aim_of(m, symbols, at, i):
    """The handler at which the one at `at` aims the vector of effect i. It
    writes the low word, or the whole address if its handlers are in two
    blocks of 64 KB (68k/player/init.S)."""
    word = at + symbols["SQ_AIM"]
    vector = TIMER[i]["vector"]
    if m.word(word) == 0x31FC:
        assert m.word(word + 4) == vector + 2, "a handler aims at %x" % m.word(word + 4)
        return at & ~0xFFFF | m.word(word + 2)
    assert (m.word(word), m.word(word + 6)) == (0x21FC, vector), \
        "a handler aims with %04x at %x" % (m.word(word), m.word(word + 6))
    return m.long(word + 2)


def vector_of(m, symbols, i):
    """The vector of effect i. If it is that of the handler for copy from
    frame (aimed), the result is the handler in the record of the effect,
    which ymxr_xback keeps."""
    if aimed(m, symbols, i):
        return m.long(CODE + symbols["ymxr_xback"] + 4 * i)
    return m.long(TIMER[i]["vector"])


def bank_of(symbols):
    """The distance in bytes between a handler in bank 0 and the same one in
    bank 1 (68k/player/handlers.S, BANK)."""
    return symbols["ymxr_bank1"] - symbols["ymxr_tick0"]


def handler_at(m, symbols, name, i):
    """The address of effect i's handler with this name: tick, sq, one, cnt,
    two, three, env, cwide or syn, or a kind of lookup. For a square it is
    the one for row 0. It is in the bank to which the vector points, or in
    bank 0 if the vector points to another handler (68k/player/handlers.S,
    BANK).
    """
    at = CODE + symbols["ymxr_%s%d" % (name, i)]
    if "ymxr_bank1" not in symbols:
        # a player without the deferred start only has bank 0
        return at
    bank = bank_of(symbols)
    named = (0, symbols["SQ_OTHER"]) if name == "sq" else (0,)
    return at + bank if vector_of(m, symbols, i) - at - bank in named else at


def lookup_kind(model, i):
    """The kind of lookup for the running source, with the target from its
    start (68k/player/lookup_kinds.S, ymxr_kinds). The kinds for a marked
    source and for a counted one are:

      one column                                      lk, lc
      two columns, a tone or the envelope: the last
      write is mapped                                 lt, le
      two columns, noise: the first write is mapped   ln, lf
      three columns, the buzzer: the last write is
      mapped                                          lb, lg
      three columns, a voice: the middle write is
      mapped                                          lv, lh
    """
    using = model.fx[i]["using"]
    columns = model.wide(i)
    first = using in (22, 23, 24)
    if model.counting(i):
        if columns == 3:
            return "lg" if using == 21 else "lh"
        return ("lf" if first else "le") if columns else "lc"
    if columns == 2:
        return "ln" if first else "lt"
    if columns == 3:
        return "lb" if using == 21 else "lv"
    return "lk"


def copy_regions(symbols):
    """The regions of the register steps in a frame with copy from frame, for
    the cycle counter (68k/player/play.S, ymxr_cregs):

    - "copy test": the test of the mark and the mask, up to ymxr_cread
    - "copy records": the read of the records of the effects, from there to
      ymxr_csteps
    - "copy bit": ymxr_cbit, which that read calls
    - "copy registers": the steps for each register, from ymxr_csteps on
    - "copy marks": the stubs that mark a row (68k/player/copy.S,
      ymxr_csome)
    - "copy aim": ymxr_cxon, which the steps call to test a vector and to
      set it to a handler for copy from frame"""
    return {"copy bit": (CODE + symbols["ymxr_cbit"], CODE + symbols["ymxr_cregs"]),
            "copy test": (CODE + symbols["ymxr_cregs"], CODE + symbols["ymxr_cread"]),
            "copy records": (CODE + symbols["ymxr_cread"], CODE + symbols["ymxr_csteps"]),
            "copy registers": (CODE + symbols["ymxr_csteps"], CODE + symbols["ymxr_copysites"]),
            "copy marks": (CODE + symbols["ymxr_csome"], CODE + symbols["ymxr_csomeend"]),
            "copy aim": (CODE + symbols["ymxr_cxon"], CODE + symbols["ymxr_e_copy_4"])}


def highest(effects):
    """The highest effect of a tune, from its effects byte: the one whose timer
    has the highest priority. The MFP has the timers in the order of effects
    0, 2, 3 and 1."""
    return next((i for i in (0, 2, 3, 1) if effects >> i & 1), None)


def levelled(tick_cost):
    """The cycles of the ticks of a tune by kind, with those of its highest
    effect also under the kind of the other effects, LOWERS cycles more for a
    tick that writes a row. If the tune has both and they differ, this
    fails. A tick that makes a deferred start is the exception, since its
    cycles also depend on the timer."""
    out = {kind: set(spent) for kind, spent in tick_cost.items()}
    for kind, spent in tick_cost.items():
        if not kind.endswith(HIGHEST):
            continue
        other = kind[:-len(HIGHEST)]
        path = other.split()[-1]
        lowering = {n + (LOWERS if path in WRITING else 0) for n in spent}
        others = tick_cost.get(other, lowering)
        assert path == "switch" or len(others) > 1 or len(lowering) > 1 or others == lowering, \
            "a tick %s costs %s on the highest effect, and %s on another" % (
                other, sorted(spent), sorted(others))
        out.setdefault(other, set()).update(lowering)
    return out


def copy_kind(model, i, deferred=True):
    """How effect i uses copy from frame, as copy_read needs it: the number of
    columns of its handler, with "mapped" before it if there is a mapping.
    With deferred, "pending" is before that if a start of it is pending.
    The result is None if effect i does not use it."""
    fx = model.fx[i]
    pending = fx["pending"]
    if deferred and pending and pending["source"] == model.tune.copy:
        columns = len(TARGETS[pending["using"]])
        return "pending %s%d" % ("mapped " if pending["mapping"] else "", columns)
    if not model.copying(i):
        return None
    return "%s%d" % ("mapped " if fx["run"] else "", model.wide(i) or 1)


def lookup_regions(symbols):
    """The regions of the work for a lookup, for the cycle counter:

    - "page": the choice of a page (ymxr_page)
    - "fill": what a start or a remap from one transformation to another
      does with the page that is not in use (ymxr_lfill)
    - "table": the reads of the table and its entries (ymxr_tab,
      ymxr_entry)
    - "copy": the copy into the page (ymxr_fill)
    - "move": a change between the identity and a lookup (ymxr_move)
    - "switch0" to "switch3": the switch to another page in one write
      (ymxr_tickN_rpage)
    - "reset": the reset of the place for several columns (ymxr_widereset)

    Whole starts and remaps are counted separately, from call to return
    (check), because starts with the identity also use ymxr_rem.
    """
    at = {name: CODE + symbols[name] for name in (
        "ymxr_page", "ymxr_lfill", "ymxr_tab", "ymxr_fill", "ymxr_runrow",
        "ymxr_move", "ymxr_widereset", "ymxr_widestart")}
    # The write of the page byte by a remap, in the code of each effect. A
    # linked player only has it for an effect that maps a value
    # (doc/LINKER.md).
    switches = {"switch%d" % i: (CODE + symbols["ymxr_tick%d_rpage" % i],
                                 CODE + symbols["ymxr_tick%d_remapped" % i])
                for i in range(4) if "ymxr_tick%d_rpage" % i in symbols}
    return dict(switches, **{
        "page": (at["ymxr_page"], at["ymxr_tab"]),
        "fill": (at["ymxr_lfill"], at["ymxr_page"]),
        "table": (at["ymxr_tab"], at["ymxr_fill"]),
        "copy": (at["ymxr_fill"], at["ymxr_runrow"]),
        "move": (at["ymxr_move"], at["ymxr_lfill"]),
        "reset": (at["ymxr_widereset"], at["ymxr_widestart"])})


# The routines for a start or a remap with a transformation, each counted from
# its call to its return: a start in the frame or one that is armed, and a
# remap from its beginning or from after its tests. REMAPS has the remap in
# the code of each effect. This is counted from its first instruction to the
# branch at its end, or to the return of the routine that it calls.
ROUTINES = ("ymxr_lstart", "ymxr_copylook", "ymxr_remap", "ymxr_rmove")
REMAPS = ("ymxr_tick%d_remap", "ymxr_tick%d_remapped")
# The routines for a start with a cut and for a recut, each counted from its
# call to its return (performance.md, A cut). They are counted separately from
# ROUTINES. R4.5 has both separately.
CUT_ROUTINES = ("ymxr_kone", "ymxr_kstart", "ymxr_recut")
# The routine for a start of copy from frame with the identity
# (performance.md, Copy from frame). Init sets the calls of ymxr_widestart to
# it (copy.S, ymxr_copywide). It is counted from its entry to the return after
# that call, separately from ROUTINES, which has ymxr_copylook for a start
# with a transformation. R4.5 has both separately.
COPY_ROUTINES = ("ymxr_copystart",)


def routine_calls(code, symbols):
    """The offsets after each bsr.w to a routine of ROUTINES or CUT_ROUTINES,
    to which that routine returns, and the end of each effect's remap
    (REMAPS).
    """
    called = {symbols[name] for name in ROUTINES + CUT_ROUTINES if name in symbols}
    if "ymxr_copystart" in symbols:
        # ymxr_copystart returns to the same address as ymxr_widestart
        called.add(symbols["ymxr_widestart"])
    return [at + 4 for at in range(0, len(code) - 3, 2)
            if code[at:at + 2] == b"\x61\x00"
            and at + 2 + struct.unpack(">h", code[at + 2:at + 4])[0] in called] + [
        symbols[REMAPS[1] % i] for i in range(4) if REMAPS[1] % i in symbols]


def shape_of(model, i):
    """The shape of the handler on which effect i runs: "square", "one", or a
    kind of lookup_kind. It is None if the effect does not run.
    """
    fx = model.fx[i]
    if not fx["running"] or fx["source"] == 0:
        return None
    if model.square(i):
        return "square" if max(model.most) == 2 else "loop"
    if model.onerow(i):
        return "one"
    return lookup_kind(model, i)


def lookup_events(model, before, row):
    """What a row does with lookups, as a list of (effect, operation, shape),
    from the model before and after it (SPEC.md 1.10.2). A start resets the
    place to 0 or keeps it. A remap is on a stopped timer ("stopped"), sets
    the transformation that the source already has ("same"), or goes from
    one table to another ("switch"), from the identity or to the identity.
    """
    events = []
    for i in range(4):
        t = EFFECT + 4 * i
        mapping = row[model.tune.mapping_at + i] if model.tune.mapping_at is not None else 0
        fx = model.fx[i]
        shape, ran = before[i]
        if row[t + 1] & 0x80:
            if row[t + 1] & 0x7F and fx["running"] and fx["run"] and not fx["pending"]:
                kept = row[t + 2] & 0xA0 != 0xA0
                events.append((i, "start, the place kept" if kept else "start",
                               shape_of(model, i)))
        elif mapping & 0x80:
            if shape is None:
                what = "stopped"
            elif fx["run"] == ran:
                what = "same"
            elif not fx["run"]:
                what = "to the identity"
            elif not ran:
                what = "from the identity"
            else:
                what = "switch"
            events.append((i, what, shape))
    return events


def cut_events(model, before, row):
    """The starts and recuts of a row in version 11, as a list of (effect,
    operation, shape), from the state of the effects before the row and the
    model after it (SPEC.md 4.3.2). The operations are:

    - "recut": the timer runs, on the counted handler
    - "recut, moved": it runs on another handler, and the recut moves the
      source to the counted one
    - "recut, kept": it runs on the handler for a square or for one row,
      which the recut leaves
    - "recut, stopped": the timer is stopped
    - "start under a cut" or "start under cut 0": a start in the frame,
      with ", the place kept" if bit 5 is clear

    The shape is that of cut_shape, for the source that was started or
    recut. "mapped " is before it if the source has a transformation after
    the row. A recut in a row that also sets the mapping column is left
    out, and so is a deferred start."""
    tune = model.tune
    events = []
    for i in range(4):
        t = EFFECT + 4 * i
        fx, was = model.fx[i], before[i]
        x = row[tune.cut_at + i]
        m = row[tune.mapping_at + i] if tune.mapping_at is not None else 0
        if row[t + 1] & 0x80:
            if not row[t + 1] & 0x7F or fx["pending"]:
                continue
            what = "start under a cut" if fx["crun"] else "start under cut 0"
            if not row[t + 2] & 0x80 or not row[t + 2] & 0x20:
                what += ", the place kept"
        elif x & 0x80 and not m & 0x80:
            what = "recut, stopped"
            if was["running"] and was["source"]:
                counted = was["counting"] or tune.counted[was["source"]]
                what = "recut" if counted else "recut, kept" if not fx["counting"] \
                    else "recut, moved"
        else:
            continue
        source = fx["source"] or was["source"]
        if not source:
            continue
        events.append((i, what, ("mapped " if fx["run"] else "") + cut_shape(tune, source)))
    return events


def cut_shape(tune, source):
    """The shape of a source with the words of performance.md (A cut): "one
    column", "a square", "one row", "two columns" or "three columns", with
    "counted " before it for a counted source."""
    _, R, RR, columns = tune.sources[source]
    shape = {2: "two columns", 3: "three columns"}.get(len(columns), "one column")
    if len(columns) == 1 and R == 2 and RR == 0:
        shape = "a square"
    elif len(columns) == 1 and R == 1:
        shape = "one row"
    return ("counted " if tune.counted[source] else "") + shape


def page_of(m, symbols, at, name):
    """The address of the page that the lookup handler at at reads, calculated
    from its displacement word with key 0. name is its kind
    (68k/player/lookup_ticks.S, LKEY).
    """
    word = at + symbols[name.upper() + "_KEY"] - 1
    high = m.byte(word)
    return word + ((high << 8) - (0x10000 if high & 0x80 else 0))


def pairs(m, symbols):
    """Checks in every lookup handler that the write of the key comes just
    before the read of the page, and writes the low byte of the
    displacement in that read. The source is read PC-relative or with an
    absolute address, as the build has it. Returns the number of handlers.
    Unicorn tests the order of the instructions. The program for a real ST
    tests the prefetch (68k/test/st).
    """
    count = 0
    for name, at in symbols.items():
        one = re.match(r"ymxr_(l[a-z])[0-3]b?$", name)
        if not one:
            continue
        key = CODE + at + symbols[one.group(1).upper() + "_KEY"]
        read = key - 3
        write = read - (8 if PCREL else 10)
        assert m.word(write) == (0x13FA if PCREL else 0x13F9), \
            "%s writes its key with %04x" % (name, m.word(write))
        assert (m.word(read), m.word(read + 4)) == (0x11FA, 0x8802), \
            "%s reads its page with %04x %04x" % (name, m.word(read), m.word(read + 4))
        assert m.long(read - 4) == key, \
            "%s writes its key at %x, and the page read's key is at %x" % (
                name, m.long(read - 4), key)
        count += 1
    return count


def running(m, symbols, model, i, said, ticked=False):
    """Compares the handler of effect i with the model: the immediate values
    for a square and for one row, the place and the rows left for other
    sources, the lookup handler and its page, the first register of the
    target, and the vector. After a tick (ticked) the last two are left
    out, because a tick only changes the vector of a square. For a square,
    all of it is compared each time: the register and the value in each of
    its two handlers, at which handler each aims the vector, and the
    vector, which names the one of its row (68k/player/ticks.S, ROWS). A
    short loop is compared in the same way. said is put before the message
    of an error. The kinds of handlers with a mapping are added to RAN.
    """
    fx = model.fx[i]
    first = TARGETS[fx["using"]][0][0]
    if model.square(i):
        at, other = handler_at(m, symbols, "sq", i), symbols["SQ_OTHER"]
        rows = model.tune.sources[fx["source"]][1]
        for row in range(rows):
            half = at + row * other
            got = m.byte(half + SQ_SEL), m.byte(half + SQ_VAL)
            assert got == (first, model.value(i, row)), \
                "%seffect %d's square has R%d and %02x for row %d, not R%d and %02x" % (
                    (said, i) + got + (row, first, model.value(i, row)))
            assert "SQ_ROW" not in symbols or m.byte(half + symbols["SQ_ROW"]) == row, \
                "%seffect %d's row %d has the number %d" % (
                    said, i, row, m.byte(half + symbols["SQ_ROW"]))
            if row == rows - 1 and fx["pending"] is not None:
                continue        # the hook of the start is in its place (68k/player/deferred.S)
            then = at + (row + 1) % rows * other
            assert aim_of(m, symbols, half, i) == then, \
                "%seffect %d's row %d of %d aims at %x, not at %x" % (
                    said, i, row, rows, aim_of(m, symbols, half, i), then)
        assert vector_of(m, symbols, i) == at + fx["place"] * other, \
            "%seffect %d's vector is at %x, not at row %d of its square at %x" % (
                said, i, vector_of(m, symbols, i), fx["place"], at)
        if fx["run"]:
            RAN.add("sq")
        return
    if model.onerow(i):
        name = "one"
        at = handler_at(m, symbols, "one", i)
        assert m.byte(at + ONE_VAL) == model.value(i), \
            "%seffect %d's one row is %02x, not %02x" % (
                said, i, m.byte(at + ONE_VAL), model.value(i))
        sel = ONE_SEL
    else:
        # every other handler has its place at TICK_PTR and its first register
        # at TICK_SEL (68k/player/handlers.S, HANDLEQU, and the assertions
        # after it in lookup_checks.S)
        if fx["run"]:
            name = lookup_kind(model, i)
        elif model.syncing(i):
            name = "syn"
        elif model.counting(i):
            name = {0: "cnt", 2: "env", 3: "cwide"}[model.wide(i)]
        else:
            name = {0: "tick", 2: "two", 3: "three"}[model.wide(i)]
        at = handler_at(m, symbols, name, i)
        place = model.place_address(i)
        assert m.place(at, TICK_PTR) == place, \
            "%seffect %d's place is %x, not %x" % (said, i, m.place(at, TICK_PTR), place)
        if model.counting(i):
            # The rows left are the place of the last row minus the place.
            # Only the word that the handler compares is used: the
            # displacement, or the low word of the address.
            offset = name.upper() if fx["run"] else {0: "TICKC", 2: "TWC", 3: "TWCT"}[model.wide(i)]
            lastp = equate(offset + "_LASTP", symbols)
            low = TICK_PTR + (0 if PCREL else 2)
            left = ((m.word(at + lastp) - m.word(at + low)) & 0xFFFF) + 1
            assert left == model.left(i), \
                "%seffect %d has %d rows left, not %d" % (
                    said, i, left, model.left(i))
        if fx["run"]:
            pages(m, symbols, model, i, at, name, said)
        sel = TICK_SEL
    if fx["run"]:
        RAN.add(name)
    if ticked:
        return
    assert m.byte(at + sel) == first, \
        "%seffect %d's handler selects R%d first, not R%d" % (said, i, m.byte(at + sel), first)
    assert vector_of(m, symbols, i) == at, \
        "%seffect %d's vector is at %x, not at its handler at %x" % (
            said, i, vector_of(m, symbols, i), at)


def pages(m, symbols, model, i, at, name, said):
    """Compares the page of the running lookup handler with the transformation
    in the model (SPEC.md 2.1.5; rule 2(f)). A plain page has the entries
    from 0 on. A page for a marker has up to 128 entries, and the same ones
    from 128 on with bit 7 set. A page for setR7 has keys 0 to 63 from 192
    on, with both bits of the ports set.
    """
    fx = model.fx[i]
    base = page_of(m, symbols, at, name)
    fill = model.fill(i)
    form = {"plain": 0, "mirror": 1, "ports": 2}[fill]
    # a start with a transformation finds its page in the list of the binder,
    # for which init has made the area (BINARIES.md 1.2, 3.1)
    assert (i, form, fx["run"]) in model.tune.pages, \
        "%seffect %d runs transformation %d in form %d, outside the list %s" % (
            said, i, fx["run"], form, model.tune.pages)
    want = page_at(symbols, m.area, model.tune, i, form, fx["run"], m.reach)
    if isinstance(want, list):
        # init has left this page out, so it is in the fallback of the effect
        # (BINARIES.md 5.6)
        assert base in want, "%seffect %d's %s instance reads %x, outside its fallback at %s" % (
            said, i, name, base, [hex(one) for one in want])
        FELL.add(i)
    else:
        assert base == want, \
            "%seffect %d's %s instance reads %x, not its page at %x" % (said, i, name, base, want)
    entries = model.tune.transformations[fx["run"] - 1]
    page = bytes(m.mu.mem_read(base, 256))
    if fill == "plain":
        want = dict(enumerate(entries))
    elif fill == "mirror":
        half = entries[:128]
        want = dict(enumerate(half))
        want.update({128 + k: e | 0x80 for k, e in enumerate(half)})
    else:
        want = {192 + k: e | 0xC0 for k, e in enumerate(entries[:64])}
    wrong = [k for k, e in sorted(want.items()) if page[k] != e]
    assert not wrong, "%seffect %d's page has %02x at %d, not %02x of transformation %d (%s)" % (
        said, i, page[wrong[0]], wrong[0], want[wrong[0]], fx["run"], fill)


def check(ym, code, symbols, cycles=None, kit=False, perf=False, parts=False,
          ticked=None, spans=None, kinds=None, cuts=None):
    """Plays a tune on the player, and compares each frame and each tick with
    the model. With kit it also compares each frame with the entry of the
    reader, and plays a tune that plays once up to the call that reports
    its end.

    These arguments collect results:

    - ticked is a list that gets (frame, effect, source, row, writes) for
      each tick: the row that it read, and what the player wrote.
    - spans is a list for a run with cycles, which gets (frame, effect,
      label, cycles) for each start and remap in the frame. With label
      "now" the cycles count from the start in the code of the effect
      (EFFECT, _now), and with "unset" from its branch on the set bit of
      the source column (_unset). Both count up to the rate.
    - parts lets the counter separate ST4's decoder from the rest of the
      advance, and count the operations that each refill reads. One pass
      over the frames then has the numbers for the table and for the parts
      below it (refills).
    - kinds is a Counter that gets the operations of each row, as in
      row_kinds.
    - cuts is a list that gets (frame, effect, operation, shape) for each
      start and recut of a tune of version 11, as in cut_events."""
    work = tempfile.mkdtemp()
    file, report = convert(ym, work)
    workspace = WORK + 0x100
    version = struct.unpack(">H", file[4:6])[0]
    if version not in TUNE_VERSIONS:
        # The binder and the reader reject the file, so the player never gets
        # it. The player in turn must reject a bound tune whose version is
        # higher than those that it supports.
        assert bind(file, work) is None, "the binder took a tune file of version %d" % version
        if kit:
            assert trace(file, work, 1) == [], "the reader reports something of version %d" % version
        # bind it as version 9, whose table has 30 columns
        bound = bind(file[:4] + struct.pack(">H", WRITTEN) + file[6:], work)
        assert bound is not None, "the file is not a tune of the version it records"
        assert Machine(code, symbols, bound).call("init", a0=FILE, a1=workspace) == 0, \
            "init rejected the bound tune before its version was moved"
        past = max(bound_versions(symbols)) + 1
        moved = bound[:4] + struct.pack(">H", past) + bound[6:]
        m = Machine(code, symbols, moved)
        assert m.call("init", a0=FILE, a1=workspace) & 0xFFFFFFFF == 0xFFFFFFFF, \
            "init took a bound tune of version %d" % past
        return 0, 0, [], {}, 0, (0, 0, 0, [], [], 0, b"", (0, 0), [], 0, [], symbols), [], None
    bound = bind(file, work)
    assert bound is not None, "the binder rejected the tune"
    tune = Tune(bound, work)
    tune.written = version
    assert tune.version == (layout_of(tune.effects)
                            if version in (COPY, SYNC, EVEN, LENGTH, CLAIM) else version), \
        "the binder wrote version %d of a tune file of %d" % (tune.version, version)
    # In version 16, bits 15 and 14 of the word at 10 tell whether the tune
    # has syncs and columns for the sync length. The offset of the claim list
    # is in the long at 24 (SPEC.md 3.3).
    marks = file[10] if version == CLAIM else 0
    assert bool(bound[10] & 0x80) == (version in (SYNC, EVEN, LENGTH) or bool(marks & 0x80)), \
        "bit 7 of byte 10 of the bound tune of a tune file of version %d" % version
    assert bool(bound[10] & 0x40) == (version == LENGTH or bool(marks & 0x40)), \
        "bit 6 of byte 10 of the bound tune of a tune file of version %d" % version
    # -lazy and -restore write a list for the implicit timers, which is only
    # in the bound tune. The binder leaves out a list without initial claims
    # and without entries, as in a tune that has version 16 for its bar column
    # (BINARIES.md 1.1).
    listed = long_at(file, 24) if version == CLAIM else 0
    assert FILLS or bool(bound[10] & 0x20) == (listed != 0 and any(file[listed:listed + 3])), \
        "bit 5 of byte 10 of the bound tune of a tune file of version %d" % version
    defer, lookup = needs(tune.effects)
    have = ("ymxr_bank1" in symbols, "ymxr_look" in symbols)
    if (defer and not have[0]) or (lookup and not have[1]):
        # Check first that init rejects the tune if the player does not have
        # the deferred start or the lookup and the tune needs it. Then play it
        # on a player that has it (BINARIES.md 1.5).
        assert Machine(code, symbols, bound).call("init", a0=FILE, a1=workspace) \
            & 0xFFFFFFFF == 0xFFFFFFFF, \
            "init of a player without the switch a tune of effects %s needs took it" % (
                format(tune.effects, "06b"))
        code, symbols = build(switched(DEFINES, defer or have[0], lookup or have[1]))
    m = Machine(code, symbols, bound)
    if cycles:
        # The image with the reader starts at the offset at 16, and ends at
        # the transformation block or at the end of the bound tune. Cycles in
        # it count as work of the reader. The steps of the effects are from
        # ymxr_frame to ymxr_regs, and those of the registers from there to
        # ymxr_played. dense has other code for these two regions.
        regions = None if perf else {
            "effects": (CODE + symbols["ymxr_frame"], CODE + symbols["ymxr_regs"]),
            "registers": (CODE + symbols["ymxr_regs"], CODE + symbols["ymxr_played"])}
        if regions and "ymxr_look" in symbols:
            regions.update(lookup_regions(symbols))
        if regions and tune.copy:
            regions.update(copy_regions(symbols))
        cycles.attach(m, (FILE + tune.image_at, FILE + tune.image_end),
                      *(decoder_of(file, bound, tune, cycles.module)
                        if parts else ()), regions=regions)
    # each copy into a page, as (fill kind, E), kept for a frame together with
    # its starts and remaps (lookup_events)
    copies = []
    if cycles and not perf and "ymxr_look" in symbols:
        def copied(mu, address, size, data):
            table = mu.reg_read(UC_M68K_REG_A2)
            copies.append((mu.reg_read(UC_M68K_REG_D5) & 0xFF,
                           struct.unpack(">H", bytes(mu.mem_read(table, 2)))[0]))
        m.mu.hook_add(UC_HOOK_CODE, copied, begin=CODE + symbols["ymxr_fill"],
                      end=CODE + symbols["ymxr_fill"])
        # the copies of init, each from its call to its return into the
        # prefill
        filling = {}

        def fill_from(mu, address, size, data):
            filling.update(at=cycles.counter.cycles, key=(
                mu.reg_read(UC_M68K_REG_D5) & 0xFF,
                struct.unpack(">H", bytes(mu.mem_read(mu.reg_read(UC_M68K_REG_A2), 2)))[0]))

        def filled(mu, address, size, data):
            if filling:
                INIT_COPIES.setdefault(filling["key"], set()).add(
                    cycles.counter.cycles - filling["at"])
        m.mu.hook_add(UC_HOOK_CODE, fill_from, begin=CODE + symbols["ymxr_fill"],
                      end=CODE + symbols["ymxr_fill"])
        m.mu.hook_add(UC_HOOK_CODE, filled, begin=CODE + symbols["ymxr_filled"],
                      end=CODE + symbols["ymxr_filled"])
    # Count each call of a routine in ROUTINES from its entry after the bsr to
    # the instruction after its rts (routine_calls). The calls of CUT_ROUTINES
    # are counted separately in "cut", and those of COPY_ROUTINES in "copy".
    routine = {"cycles": 0, "cut": 0, "copy": 0, "at": None, "into": "cycles"}
    looking = ()
    if cycles and "copy" in cycles.regions:
        looking = tuple(lookup_regions(symbols)) + ("routine", "cut routine", "copy routine")

        def entering(into):
            def entered(mu, address, size, data):
                # a remap in the code of the effect includes the routine that
                # it calls
                if routine["at"] is None:
                    routine.update(at=cycles.counter.cycles, into=into)
            return entered

        def returned(mu, address, size, data):
            if routine["at"] is not None:
                routine[routine["into"]] += cycles.counter.cycles - routine["at"]
                routine["at"] = None
        for names, into in ((ROUTINES + tuple(REMAPS[0] % i for i in range(4)), "cycles"),
                            (CUT_ROUTINES, "cut"), (COPY_ROUTINES, "copy")):
            for name in names:
                if name in symbols:
                    m.mu.hook_add(UC_HOOK_CODE, entering(into), begin=CODE + symbols[name],
                                  end=CODE + symbols[name])
        for at in routine_calls(code, symbols):
            m.mu.hook_add(UC_HOOK_CODE, returned, begin=CODE + at, end=CODE + at)
    if cycles and not perf and "ymxr_ssel" in symbols:
        # The sync at a start (START_COSTS): where each effect writes its
        # select, the read of the row and its rts, and the instruction after
        # the call.
        calling = {}

        def ssel(mu, address, size, data):
            calling.clear()
            calling.update(at=cycles.counter.cycles, k=mu.reg_read(UC_M68K_REG_D2) & 0xFF)

        def read_in(mu, address, size, data):
            calling["from"] = cycles.counter.cycles

        def read_out(mu, address, size, data):
            if "from" in calling:
                calling["read"] = cycles.counter.cycles - calling.pop("from")
                START_COSTS["read"].add(calling["read"])

        def ssel_out(i):
            def hook(mu, address, size, data):
                if "at" not in calling:
                    return
                spent = cycles.counter.cycles - calling["at"]
                # A call that reads the row does a sync. The flags are not
                # read, because Unicorn calculates them only when they are
                # needed.
                if "read" not in calling:
                    vector = struct.unpack(">I", bytes(mu.mem_read(TIMER[i]["vector"], 4)))[0]
                    START_COSTS["other" if vector != CODE + symbols["ymxr_syn%d" % i]
                                else "counts"].add(spent)
                else:
                    v = m.byte(CODE + symbols["ymxr_sv"] + i)
                    n = m.byte(CODE + symbols["ymxr_srow"] + 10 + v) + 1
                    entry = m.byte(CODE + symbols["ymxr_syn%d" % i] + equate("TWS_ENTRY", symbols))
                    kind = "rows" if entry == equate("TWS_ENTRYW", symbols) else "copy"
                    START_COSTS["starts"].setdefault(
                        (kind, n, bool(calling["k"] & 0x20), i, "ymxr_look" in symbols),
                        set()).add(spent - calling["read"])
                calling.clear()
            return hook
        for i in range(4):
            at = CODE + symbols["ymxr_tick%d_sel" % i]
            m.mu.hook_add(UC_HOOK_CODE, ssel, begin=at, end=at)
        for name, after in (("ymxr_srd0", "ymxr_srd1"), ("ymxr_srd1", "ymxr_srd2"),
                            ("ymxr_srd2", "ymxr_ureads")):
            m.mu.hook_add(UC_HOOK_CODE, read_in, begin=CODE + symbols[name],
                          end=CODE + symbols[name])
            m.mu.hook_add(UC_HOOK_CODE, read_out, begin=CODE + symbols[after] - 2,
                          end=CODE + symbols[after] - 2)
        for i in range(4):
            at = CODE + symbols["ymxr_tick%d_sel" % i] + 4
            m.mu.hook_add(UC_HOOK_CODE, ssel_out(i), begin=at, end=at)
    lookups = []
    # The starts of a marked source of one column at row 0, with the identity
    # or a transformation. Each is counted from the start in the code of the
    # frame (EFFECT, _mapped) to the rate where it ends. starts has (path,
    # cycles) for each.
    begun = {"at": None, "path": None, "starts": []}
    if looking:
        sources = equate("WS_SOURCES", symbols)

        def mapped_start(mu, address, size, data):
            cell = struct.unpack(">i", bytes(mu.mem_read(
                mu.reg_read(UC_M68K_REG_A0) + sources - 4
                + 8 * (mu.reg_read(UC_M68K_REG_D1) & 0x7F), 4)))[0]
            row0 = mu.reg_read(UC_M68K_REG_D2) & 0x20
            begun.update(at=cycles.counter.cycles if cell >= 0 and row0 else None, path=None)

        def through(path):
            def mark(mu, address, size, data):
                if begun["at"] is not None and begun["path"] is None:
                    begun["path"] = path
            return mark

        def started(mu, address, size, data):
            if begun["at"] is not None and begun["path"]:
                begun["starts"].append((begun["path"], cycles.counter.cycles - begun["at"]))
            begun["at"] = None
        for i in range(4):
            for name, hook in (("ymxr_tick%d_mapped", mapped_start),
                               ("ymxr_tick%d_start", through("identity")),
                               ("ymxr_tick%d_rate", started)):
                m.mu.hook_add(UC_HOOK_CODE, hook, begin=CODE + symbols[name % i],
                              end=CODE + symbols[name % i])
        m.mu.hook_add(UC_HOOK_CODE, through("lookup"), begin=CODE + symbols["ymxr_lstart"],
                      end=CODE + symbols["ymxr_lstart"])
    # each start and remap in a frame, from _now and from _unset to _rate, by
    # the number of the frame
    playing = {"frame": None, "at": {}}
    if cycles and spans is not None:
        def opened(i, label):
            def hook(mu, address, size, data):
                playing["at"][(i, label)] = cycles.counter.cycles
            return hook

        def rate(i):
            def hook(mu, address, size, data):
                for label in ("now", "unset"):
                    if (i, label) in playing["at"]:
                        spans.append((playing["frame"], i, label, cycles.counter.cycles
                                      - playing["at"].pop((i, label))))
            return hook
        for i in range(4):
            for name, hook in (("ymxr_tick%d_now", opened(i, "now")),
                               ("ymxr_tick%d_unset", opened(i, "unset")),
                               ("ymxr_tick%d_rate", rate(i))):
                m.mu.hook_add(UC_HOOK_CODE, hook, begin=CODE + symbols[name % i],
                              end=CODE + symbols[name % i])
    model = Model(tune)
    model.most = row_handlers(code, symbols)
    if tune.copy:
        model.fv_at = CODE + symbols["ymxr_fv"]
        model.fv_stride = equate("FV_STRIDE")
    timers = Timers.of_machine(m, tune.effects,
                               claims_of(m, workspace, symbols, tune.claim_list is not None))
    m.timers = timers
    host = [m.long(t["vector"]) for t in TIMER]
    # the control, enable and mask registers of the host
    host_mfp = {at: m.byte(at) for at in (0xFFFFFA07, 0xFFFFFA09, 0xFFFFFA13, 0xFFFFFA15,
                                          0xFFFFFA19, 0xFFFFFA1B, 0xFFFFFA1D)}
    assert m.call("init", a0=FILE, a1=workspace) == 0, "init rejected the tune"
    # the code of the frame after init has patched it: a column that is
    # constant is read as an immediate (68k/player/init.S, ymxr_put)
    patched = bytes(m.mu.mem_read(CODE, len(code)))
    if "ymxr_look" in symbols:
        pairs(m, symbols)
    # In a tune with a claim list, init claims the implicit timers of the
    # effects in use, and the explicit ones that are claimed at init. The
    # others remain with the host until the entry that claims them (SPEC.md
    # 3.6, 4.1).
    listed = tune.claim_list is not None
    # the handler of the player at each restore, to which the next claim sets
    # the vector again (ticks.S, KEEP)
    left = {}
    if listed:
        assert timers.claims() == owners(tune, -1), \
            "init claims the timers of effects %s, and the list %s" % (
                bin(timers.claims()), bin(owners(tune, -1)))
        for i in range(4):
            if "ymxr_restore%d" % i in symbols:
                def restoring(mu, address, size, data, i=i):
                    left[i] = m.long(TIMER[i]["vector"])
                at = CODE + symbols["ymxr_restore%d" % i]
                m.mu.hook_add(UC_HOOK_CODE, restoring, begin=at, end=at)
    # The bits of Timer C in the control register are the 200 Hz clock of the
    # host. They stay the same unless effect 3 is used, and with a claim list
    # until its claim.
    nibble = 0 if tune.effects & 8 and timers.claimed(3) else 0x50
    assert m.byte(MFP + 0x1D) & 0x70 == nibble, "init moved Timer C's nibble"
    timers.apply(m.mfp)
    for i in range(4):
        if tune.effects & 1 << i and not timers.claimed(i):
            assert m.long(TIMER[i]["vector"]) == host[i], \
                "init aimed effect %d's vector before its claim" % i
        elif tune.effects & 1 << i:
            assert timers.enabled(i), "effect %d's timer is not enabled" % i
            assert m.long(TIMER[i]["vector"]) == CODE + symbols["ymxr_tick%d" % i], \
                "effect %d's vector" % i
            # A tick of a timer that no row has started (SPEC.md 5.2.1). Init
            # leaves the place at a marker and the register at R0, so this
            # tick writes $80 to R0 and stops the timer. Rule 4(c) is there so
            # that a tune does not have such a tick. Here it leaves the player
            # as init left it: the place stays, and the timer was already
            # stopped.
            m.interrupt(TIMER[i]["vector"])
            assert m.psg == [(0, 0x80)], \
                "effect %d: a tick with no source connected wrote %s" % (i, m.psg)
            timers.apply(m.mfp)
            assert timers.mode[i] == 0, \
                "effect %d: a tick with no source connected left its timer running" % i
    # the values on the chip, on which the order of the writes of a sync
    # depends
    model.chip = list(m.regs[:14])
    ticks = 0
    tick_cost = {}
    tick_cycles = 0                     # the instructions of every tick
    costliest = [0]
    advance = []
    clocks = MFP_CLOCK / tune.rate
    once = tune.RR == tune.R
    frames = tune.R + 1 if once else min(tune.R + tune.R - tune.RR, 4 * tune.R)
    # -frames limits a long tune, because every frame is emulated, and a tune
    # of ten thousand rows needs minutes. The frames that are played are
    # compared as in a full run, but the wrap and the end are not reached.
    if MOST_FRAMES and frames > MOST_FRAMES:
        frames = MOST_FRAMES
        once = False
    entries = trace(file, work, frames) if kit else None
    if kit:
        assert len(entries) == frames + 1, "the reader writes %d lines, not %d" % (len(entries), frames + 1)
        first = {"rate": tune.rate, "effects": tune.effects,
                 # all values of row 0, one for each column, then those of row
                 # 1 and so on (SPEC.md 7.2)
                 "sources": [{"rows": [c[r] for r in range(r_) for c in columns],
                              "repeat": rr}
                             for _, r_, rr, columns in tune.sources[1:tune.tables + 1]]}
        if tune.effects & 0x20:
            # the entries of each transformation, from transformation 1 on
            # (7.2)
            first["transformations"] = tune.transformations
        if tune.effects & 0x40:
            # the first and the last row of each cut, from cut 1 on, for
            # version 11 and higher if a row cuts a source (7.2)
            first["cuts"] = [{"first": f, "last": l} for f, l in tune.cuts]
        assert entries[0] == first, "the reader's first line is %s, the tune header is %s" % (entries[0], first)
        entries = entries[1:]
    cost = []
    refills_of = []
    # for each frame the cycles in the steps of the effects and in the
    # register columns, and whether its row sets a column of an effect
    steps = []
    # For each frame of a tune with copy from frame: the cycles of its
    # register steps, those for reading the records, each effect after the
    # frame, those for testing the mark, and those of the stubs that mark a
    # row, with the number of their calls (copy_read).
    copied = []
    marked = [0]
    if cycles and tune.copy and "ymxr_csome" in symbols:
        def mark(mu, address, size, data):
            marked[0] += 1
        size = symbols["ymxr_csome2"] - symbols["ymxr_csome"]
        for k in range(4):
            at = CODE + symbols["ymxr_csome"] + k * size
            m.mu.hook_add(UC_HOOK_CODE, mark, begin=at, end=at)
    for f in range(frames):
        playing["frame"] = f
        if cycles:
            cycles._settle(None)
        spent_before = dict(cycles.spent) if cycles else {}
        spent_before["routine"] = routine["cycles"]
        spent_before["cut routine"] = routine["cut"]
        spent_before["copy routine"] = routine["copy"]
        copies.clear()
        before = cycles.cycles if cycles else 0
        image_before = cycles.image if cycles else 0
        decoder_before = cycles.decoder if cycles else 0
        parsed_before = sum(cycles.hits.values()) if cycles else 0
        d0 = m.call("play", a0=workspace)
        if cycles:
            cycles._settle(None)
            cost.append(cycles.cycles - before)
            advance.append(cycles.image - image_before)
            if parts and d0 == 0:
                # the call after the last row of a tune that plays once does
                # not use a decoder, so it is left out here
                within = cycles.decoder - decoder_before
                refills_of.append((cycles.image - image_before - within, within,
                                   sum(cycles.hits.values()) - parsed_before))
            if cost[-1] == max(cost):
                costliest[0] = f
        if once and f == tune.R:
            # the call after the last row must report the end and may not
            # write a register
            assert d0 & 0xFFFFFFFF == 0xFFFFFFFF, \
                "play gave %d after the last row of a tune that plays once" % d0
            assert not m.psg, "the call after the last row wrote %s" % m.psg
            if kit:
                assert entries[f] == {"result": -1}, "the reader's last entry is %s" % entries[f]
            break
        assert d0 == 0, "play gave %d at frame %d" % (d0, f)
        if perf:
            # Only ticks are marked by the monitor (ticks.S, MARK). The
            # program around the call sets the background, and each tick in
            # the call must restore the colour that it found.
            colours = [colour for colour, _ in m.palette]
            assert len(colours) % 2 == 0 and not any(colours[1::2]), \
                "frame %d: the call's writes of the background are %s" % (
                    f, [hex(x) for x in colours])
        if looking:
            shapes = [(shape_of(model, i), model.fx[i]["run"]) for i in range(4)]
            row = model.tune.rows[model.row]
        if kinds is not None:
            kinds.update(row_kinds(model))
        if cuts is not None and model.tune.cut_at is not None:
            held = [dict(model.fx[i]) for i in range(4)]
            cut_row = model.tune.rows[model.row]
        want = model.frame()
        if listed:
            # Check the entries of the row at the end of its call: who has
            # each timer after it, and that each restored timer has the
            # settings of the host from before the claim.
            assert timers.claims() == owners(tune, f), \
                "frame %d: the tune has the timers of effects %s after the call, and the" \
                " list %s" % (f, bin(timers.claims()), bin(owners(tune, f)))
            # a claim sets the vector to the handler that was there at the
            # last restore of the timer, or to the tick handler before its
            # first restore
            for i in range(4):
                if owners(tune, f) >> i & 1 and not owners(tune, f - 1) >> i & 1:
                    handler = left.get(i, CODE + symbols["ymxr_tick%d" % i])
                    assert m.long(TIMER[i]["vector"]) == handler, \
                        "frame %d: the claim of effect %d aims its vector at %x, not %x" % (
                            f, i, m.long(TIMER[i]["vector"]), handler)
            for i in sorted(restored(tune, f)):
                host_kept(m, i, host, host_mfp, "frame %d: the restore of effect %d" % (f, i))
                # the restore stops the timer and drops a pending start, and
                # the effect ends with this frame (YMXS, SPEC.md 4.7)
                model.fx[i]["running"] = False
                model.fx[i]["pending"] = None
        if cuts is not None and model.tune.cut_at is not None:
            cuts.extend((f,) + event for event in cut_events(model, held, cut_row))
        if looking:
            spent = dict(cycles.spent, routine=routine["cycles"])
            spent["cut routine"] = routine["cut"]
            spent["copy routine"] = routine["copy"]
            delta = {name: spent[name] - spent_before[name] for name in looking}
            delta["starts"] = tuple(begun["starts"])
            begun["starts"].clear()
            lookups.append((lookup_events(model, shapes, row), delta, list(copies)))
        if cycles and cycles.regions:
            steps.append((cycles.spent["effects"] - spent_before["effects"],
                          cycles.spent["registers"] - spent_before["registers"],
                          any(model.fx[i]["set"] for i in range(4)), model.playing))
        if cycles and "copy records" in cycles.regions:
            def spent_in(*names):
                return sum(cycles.spent[name] - spent_before[name] for name in names)
            copied.append((spent_in("registers", "copy test", "copy bit", "copy records",
                                    "copy registers"),
                           spent_in("copy bit", "copy records"),
                           [copy_kind(model, i) for i in range(4)],
                           spent_in("copy test"), spent_in("copy marks"), marked[0],
                           # armed, from the row that arms a start to the row
                           # in which the player updates its record after it
                           # (Model.step)
                           any(model.fx[i]["pending"] or model.fx[i].get("switched")
                               for i in range(4)),
                           spent_in("copy aim")))
            marked[0] = 0
        assert masked(m.psg) == masked(want), "frame %d writes %s, not %s" % (f, m.psg, want)
        if kit:
            # the record of the tune file has its claim list, but -lazy and
            # -restore only write one in the bound tune
            if FILLS:
                for key in ("claims", "restores"):
                    entries[f].pop(key, None)
            assert entries[f] == entry(model, model.row_writes, not FILLS), \
                "frame %d: the reader reports %s, the player %s" % (
                    f, entries[f], entry(model, model.row_writes))
        restarts = list(timers.restarts)
        stopped = [mode == 0 for mode in timers.mode]
        timers.apply(m.mfp)
        # A restore comes after the last write of the call. It stops the timer
        # and writes the select of the host. If that is not 0, it starts the
        # timer of the host and not the effect (SPEC.md 2.3.3, 4.1.1).
        for i in restored(tune, f) if listed else ():
            t = TIMER[i]
            restarts[i] += (host_mfp[t["ctrl"]] >> t["shift"]) & 0x0F != 0
        for i in range(4):
            fx = model.fx[i]
            # The timer must restart if the row sets bit 6, and also if it was
            # stopped and the row writes a select, since a select starts a
            # stopped timer in both cases (SPEC.md 1.9). A source that plays
            # once stops its timer at its last row, so a writer cannot always
            # know which of the two it is (section 6 rule 5).
            if fx["restart"] or (stopped[i] and fx["selected"]):
                assert timers.restarts[i] == restarts[i] + 1, \
                    "frame %d: effect %d's timer was not restarted" % (f, i)
            else:
                # bit 6 is clear and the timer runs: a row that changes the
                # rate or the target of a running effect leaves the count that
                # is running (1.9)
                assert timers.restarts[i] == restarts[i], \
                    "frame %d: effect %d's timer restarted where the row sets no bit 6" % (f, i)
            if fx["running"]:
                assert timers.mode[i] == fx["select"], "frame %d: effect %d runs at select %d, not %d" % (f, i, timers.mode[i], fx["select"])
                # A 0 in the data register makes the timer count 256 (SPEC.md
                # 1.9), so the value of the column is changed to that before
                # it is compared. The name ticks is already used for the total
                # of the run.
                count = fx["count"] or 256
                assert (timers.pending[i] or timers.count[i]) == count, \
                    "frame %d: effect %d counts %d ticks, not %d" % (
                        f, i, timers.pending[i] or timers.count[i], count)
            elif fx["source"] == 0 and tune.effects & 1 << i and timers.claimed(i):
                assert timers.mode[i] == 0, "frame %d: effect %d's timer runs with no source" % (f, i)
            if model.place_address(i) is not None and fx["running"]:
                running(m, symbols, model, i, "frame %d: " % f)
        for i in timers.due(clocks):
            fx = model.fx[i]
            assert fx["running"], "frame %d: a tick of effect %d with no source running" % (f, i)
            read = (fx["source"], fx["place"])
            # ticks with a transformation are counted separately from those
            # with the identity
            mapping = fx["run"]
            # whether the source has a cut and runs on the counted handler: a
            # cut can leave a square or a source of one row on its handler
            crun = fx["crun"] and model.counting(i)
            # for copy from frame, the columns of its handler (copy_read), and
            # whether the tick runs its separate handler
            copy = copy_kind(model, i, deferred=False)
            moved = copy and aimed(m, symbols, i)
            if fx.get("synced"):
                # the word that the frame writes: the displacement of the
                # bra.w into the pads for n - 1 steps, with TPAD bytes for
                # each pad (68k/player/ticks.S, TICKW)
                first = symbols["ymxr_syn%d_first" % i]
                one = symbols["ymxr_syn%d_w3" % i] - first - 2
                pad = equate("TPAD", symbols)
                assert m.word(CODE + first + 2) == (one - pad * fx["first"]) & 0xFFFF, \
                    "frame %d: a tick of effect %d syncs for %d steps, not %d" % (
                        f, i, (one - (m.word(CODE + first + 2) - 0x10000)) // pad + 1,
                        fx["first"] + 1)
            want, then = model.tick(i)
            if cycles:
                cycles._settle(None)
            before = cycles.cycles if cycles else 0
            m.interrupt(TIMER[i]["vector"])
            if cycles:
                cycles._settle(None)
                kind = then
                if model.square(i):
                    kind = "square"
                elif model.onerow(i):
                    kind = "one"
                elif model.counting(i):
                    # a counted handler, for one column or for several
                    kind = ("counted wide " if model.wide(i) else "counted ") + then
                elif model.wide(i) == 3:
                    kind = "three " + then
                elif model.wide(i):
                    kind = "wide " + then
                if mapping:
                    kind = "mapped " + kind
                if copy:
                    kind = "copy %s %s" % (copy, "move" if moved else then)
                if model.syncing(i):
                    # the handler for a sync target, and its path for copy
                    # from frame (68k/player/ticks.S, TICKW)
                    kind = ("synced copy " if copy else "synced ") + then
                elif crun and not copy:
                    # The counted handler for a cut, by the shape of the
                    # source. Copy from frame uses the same handler after a
                    # recut to its one row. Its ticks keep the kind for copy
                    # from frame, which copy_read compares with this one.
                    kind = "cut %s%s %s" % ("mapped " if mapping else "",
                                            cut_shape(tune, read[0]), then)
                if i == highest(tune.effects):
                    kind += HIGHEST
                tick_cost.setdefault(kind, set()).add(cycles.cycles - before)
                tick_cycles += cycles.cycles - before
            ticks += 1
            assert masked(m.psg) == masked(want), "frame %d: tick of effect %d wrote %s, not %s" % (f, i, m.psg, want)
            if ticked is not None:
                ticked.append((f, i) + read + (list(m.psg),))
            timers.apply(m.mfp)
            if then == "stop" and not model.square(i) and not model.onerow(i):
                assert timers.mode[i] == 0, \
                    "frame %d: effect %d ran out and its timer runs on" % (f, i)
            else:
                running(m, symbols, model, i, "frame %d: after a tick " % f, ticked=True)
    boundaries = inside(code, symbols, bound, tune, workspace)
    if kinds is not None:
        kinds["counted one-row race"] += boundaries.count("window counted once")
    m.call("stop", a0=workspace)
    timers.apply(m.mfp)
    for i in range(4):
        if tune.effects & 1 << i:
            assert timers.mode[i] == 0 or i == 3, "stop left effect %d's timer running" % i
    if listed:
        # Stop restores each explicit timer with all settings that the host
        # had at the claim, and releases the implicit ones (SPEC.md 4.7).
        init, entries = tune.claim_list
        explicit = init
        for _, i, _ in entries:
            explicit |= 1 << i
        for i in range(4):
            if explicit & 1 << i:
                host_kept(m, i, host, host_mfp, "stop, effect %d" % i)
        if explicit & 8:
            nibble = 0x50
        assert timers.claims() & explicit == 0, "stop left the claims at %s" % bin(
            timers.claims())
    assert m.byte(MFP + 0x1D) & 0x70 == nibble, "stop moved Timer C's nibble"
    return (frames, ticks, cost, levelled(tick_cost), tick_cycles,
            (costliest[0], tune.R, tune.RR, advance, steps, tune.effects, patched,
             (len(bound), long_at(bound, 12)), lookups, len(tune.rows[0]), copied, symbols),
            boundaries, refill_parts(refills_of, file, bound, tune))


def refill_parts(rows, file, bound, tune):
    """The result of parts_of for the frames of a run, with some fields added.
    From the table, whose offset is in the tune file at 12, come "replayed"
    and "live" (DTX's SPEC.md 2.4). "replayed" is bit 1 of the flags at 19,
    for a loop that is longer than the ring. "live" is L at 20, the number
    of live columns. "loop" is the number of rows in the loop. "period" is
    P, the number of turns after which a refill comes round, and "unit" is
    k. These two are in the format block of the image in the bound tune,
    which begins at 16, at +14 and +18 (DTX, abi.md 1)."""
    if not rows:
        return None
    parts = parts_of(rows)
    table = long_at(file, 12)
    parts["replayed"] = bool(file[table + 19] & 2)
    parts["live"] = struct.unpack(">H", file[table + 20:table + 22])[0]
    parts["loop"] = tune.R - tune.RR
    parts["period"], parts["unit"] = image_period(bound)
    return parts


def image_period(bound):
    """P and k from the format block of a bound tune's image, which begins 16
    bytes into the image (DTX, abi.md 1). P is the period that the packager
    has set, at least the number of columns, and k is the unit. The offset
    of the image is at 16 (BINARIES.md 1.1)."""
    block = long_at(bound, 16) + 16
    return struct.unpack(">H", bound[block + 14:block + 16])[0], bound[block + 18]


WRITE = re.compile(r"ym write data reg=0x([0-9a-f]+) val=0x([0-9a-f]+) .* pc=([0-9a-f]+)")
MFPW = re.compile(r"mfp write \S+ ([0-9a-f]+)=0x([0-9a-f]+) video_cyc=(\d+) .* pc=([0-9a-f]+)")
VBLA = re.compile(r"^VBL=(\d+) clock=(\d+)")
# The video cycle at which the VBL comes, and for how many cycles it is
# pending. video_cyc counts from the first cycle of the video frame, which is
# a few dozen before the VBL. The exception, in the line above it, waits until
# a handler of a higher level returns.
VBLV = re.compile(r"^VBL \d+ video_cyc=(\d+) pending_cyc=(\d+)")
VIDEO_CYC = re.compile(r"video_cyc=(\d+)")
CYCLE = re.compile(r"video_cyc=(\d+)")
# The last field of the line for a write to the chip: the cycles of its
# instruction by the table of the 68000. video_cyc is the cycle at which the
# instruction starts. For two writes of a sync, the difference of video_cyc
# plus the difference of these cycles is the time between their bus accesses
# on Hatari's sound clock. The rig uses that for the timing of a sync.
ACCESS = re.compile(r"instr_cycle (\d+)")

# The cycles of a video frame of the ST under Hatari, at 50 Hz: 313 lines of
# 512 cycles. After these, video_cyc starts again at 0. The trace has the VBL
# line of a frame at cycle VBL_AT, after the instruction that then runs.
VIDEO_FRAME = 313 * 512
VBL_AT = 64

# Hatari 2.6.1 writes a time that is too late for some writes on lines 260 and
# 310 of a frame (src/video.c). On both lines its HBL interrupt also comes at
# cycle 56, to restart the video counter: on line 260 at 60 Hz, and on line 310
# at 50 Hz. If the interrupt comes during an MFP access, the handler returns
# before it clears Video_GetPosition_ForceInc, the cycles that the instruction
# of the access has already run. Every time then includes these, until the
# interrupt at the end of the line, at cycle 400, clears them.
#
# An end of interrupt, move.b #eoi,$fffa0f.w, writes after 12 cycles. A write
# whose instruction starts between the two is therefore 12 cycles late in the
# trace, but on time on Hatari's sound clock. A sync does not have an MFP
# access between its writes, so a gap in it is only wrong across cycle 400:
# from a write that has a time from 56 to 411 on such a line to one that has
# 400 or later.
LATE_LINES = (260, 310)
LATE_FROM = 56
LATE_TO = 400
LATE_BY = 12


def late_across(a, b):
    """Whether the gap between a write at video cycle a and one at b, both the
    start of the instruction, goes from the late times of a line of LATE_LINES
    to those after it."""
    return any(at + LATE_FROM <= a < at + LATE_TO + LATE_BY and b >= at + LATE_TO
               for at in (512 * line for line in LATE_LINES))


def steps(spans):
    """For the four gaps in a sync, whether each is as SPEC.md 1.12.3 defines
    it. A step is 32 cycles. Write 2 comes less than a step after write 1,
    and write 3 comes 2n steps after write 1, with n at least 1. Writes 4
    and 5 each come less than a step after the write before."""
    hold = spans[0] + spans[1]
    return [0 < spans[0] < 32, hold >= 64 and hold % 64 == 0,
            0 < spans[2] < 32, 0 < spans[3] < 32]


ROM = 0xE00000


def tick_read(tick_cost):
    """Compares the ticks of a tune (levelled) with the table of performance.md
    for the general handler, a square and a source of one row. It has a
    column for the highest effect of a tune, for every other effect, and for
    the lean player. The player with absolute addresses has a separate
    table."""
    text = read_doc()
    if not PCREL:
        text = text.split("## A tick through an absolute address")[1]
    stale = []
    for then, name in TICK_ROW.items():
        row = re.search(r"^\| %s \| (\d+) \| (\d+) \| (\d+) \|$" % re.escape(name), text, re.M)
        for column, kind in ((3, then),) if LEAN else ((1, then + HIGHEST), (2, then)):
            spent = tick_cost.get(kind)
            if spent and not (row and near(int(row.group(column)), spent)):
                stale.append("performance.md's tick %s is %s, and the rig counts %s" % (
                    kind, row and row.group(column), sorted(spent)))
    return stale


def period_read(stem, multiple, counted, footprint):
    """Compares the row of performance.md for a fixture at a period multiple
    with what was counted (A period multiple). It has the number of frames,
    the mean and the highest cycles of the play call, those of the advance
    on average and in its worst frame, within CYCLES_WITHIN, and the bytes
    of the bound tune and of its state block."""
    text = read_doc()
    section = text[text.find("## A period multiple"):]
    section = section[:section.find("\n## ", 1)]
    row = re.search(r"^\| %s \| %d \|((?: [\d,]+ \|){7})$" % (re.escape(stem), multiple),
                    section, re.M)
    if not row:
        return ["performance.md has no row of %s at a period multiple of %d, and the rig"
                " counts %s" % (stem, multiple, counted + tuple(footprint))]
    said = tuple(int(x.replace(",", "")) for x in row.group(1).split("|") if x.strip())
    if said[0] != counted[0] or not near(said[1:5], counted[1:]) \
            or said[5:] != tuple(footprint):
        return ["performance.md says %s for %s at a period multiple of %d, and the rig counts"
                " %s" % (said, stem, multiple, counted + tuple(footprint))]
    return []


def footprint_read(footprints):
    """Compares the sizes of the bound tunes and state blocks in
    performance.md, one row for each fixture, with the output of the binder
    and with the field at 12 in it (BINARIES.md 1.1). The columns beside
    them are for an older release, and the last column has the sum of the
    two compared with that release."""
    text = read_doc()
    stale = []
    for stem, (bound, state) in sorted(footprints.items()):
        row = re.search(r"^\| %s \| (\d+) \| (\d+) \| (\d+) \| (\d+) \| (-?\d+)%% \|$"
                        % re.escape(stem), text, re.M)
        if not row:
            stale.append("performance.md has no footprint of " + stem)
            continue
        was_bound, was_state, said_bound, said_state, share = (int(x) for x in row.groups())
        got = round(100.0 * (bound + state) / (was_bound + was_state) - 100)
        if (said_bound, said_state, share) != (bound, state, got):
            stale.append("performance.md reads %d, %d and %d%% for %s's footprint, and the rig"
                         " counts %d, %d and %d%%" % (said_bound, said_state, share, stem,
                                                      bound, state, got))
    return stale


def call_read(calls):
    """Compares the summaries in the documents with full runs, including the
    frame without the advance."""
    perf, plan = read_doc(), read_doc("plan")
    stale = []
    nearest = max(calls, key=lambda stem: calls[stem][2])
    peak = calls[nearest][2]
    total, budget, top, spare = numbers(perf, "Closest to R4.5", nearest)
    if total != len(calls) or not near((top, spare), (peak, budget - peak)):
        stale.append("R4.5 margin for %s at %s cycles" % (nearest, peak))
    for label, column in (("Mean call", 1), ("Peak call", 2), ("Mean frame procedure", None)):
        values = [row[column] if column else row[1] - row[3] for row in calls.values()]
        low, high = doc_row(plan, "Across tunes", label)[:2]
        if not near((low, high), (str(min(values)), str(max(values)))):
            stale.append("plan.md range for " + label)
    rows = list(table_rows(perf, "tune", "frames"))
    if len(rows) != len(calls) or {r[0] for r in rows} != set(calls):
        stale.append("play call fixtures")
    for name, frames, *cycles in rows:
        if name in calls and (int(frames) != calls[name][0]
                              or not near(tuple(map(int, cycles)), calls[name][1:])):
            stale.append("play call for " + name)
    for label, column in (("Mean call", 1), ("Peak call", 2), ("Advance in the costliest frame", 4)):
        if not near(numbers(perf, "Measure", label)[1], calls["Turrican - world 4-3"][column]):
            stale.append("unit 2 " + label)
    return stale


def dense_read(savings, costs):
    """Compares the dense register columns in performance.md with the rig: the
    cycles of a write and of the test, those of the old test, and what the
    columns cost or save in each frame for the eleven fixtures. The costs
    are the lowest and the highest for the tunes that become slower, and
    the savings the same for the others, each rounded to a cycle. The table
    has a row for each of the two that has a tune."""
    text = read_doc()
    stale = []
    rounded = [int(round(saved)) for saved, _ in savings.values()]
    cost = sorted(-r for r in rounded if r < 0)
    save = sorted(r for r in rounded if r >= 0)
    compare_row(stale, text, "Dense register test", "Cycles",
                costs["write"], costs["skip"], costs["then"])
    for label, data in (("Extra cycles", cost), ("Saved cycles", save)):
        if data:
            compare_row(stale, text, "Change per frame", label, len(data), data[0], data[-1], cycles=(1, 2))
        elif any(row[0] == label for row in table_rows(text, "Change per frame")):
            stale.append("performance.md has a row for %s, and the rig has no such tune" % label)
    return stale


# The tunes of the kit for the section on a counted tick of two columns: a
# marked and a counted source on setEnvelope, and a counted source of one
# column on each target whose register uses the whole byte.
ENVELOPE_TUNES = ("envelope.ymxr", "envelope-counted.ymxr")
COUNTED_TUNE = "counted.ymxr"
# The rows of the table, each with the path of its tick.
COUNTED_ROWS = {"a row written, the places stepped": "on",
                "the end, the places to row `RR`": "loop",
                "the end, the timer stopped": "stop"}


def checked(runs, cycles_of, **lists):
    """Plays tunes with the cycle counter for a comparison with a document, in
    JOBS processes (in_parts). A run is (path, code, symbols). lists has
    the names of the lists for which check has an argument, spans or cuts,
    each with True. Yields for each run what check returns, and then a
    dictionary with these lists."""
    def one(run, work):
        made = {name: [] for name in lists}
        return check(*run, CyclesOn(cycles_of), **made), made
    return in_parts(one, runs, tempfile.mkdtemp(prefix="ymxr68"))


def counted_read(code, symbols, cycles_of, general):
    """Compares the section on a counted tick of two columns in performance.md
    with this build. It checks:

    - the two columns of the table for this build, with the marked and the
      counted ticks of the two envelope tunes in the kit
    - a counted tick of one column, from the counted tune of the kit,
      against the general tick of the fixtures (general, by kind)
    - the differences that the section has between them
    - the sizes of the handlers and of the core
    - the last two periods of the envelope tune, the last one with the
      marker added"""
    text = read_doc()
    section = text[text.index("## A counted tick of two columns"):
                   text.index("## A tick through an absolute address")]
    stale = []
    kit = os.path.join(ROOT, "doc", "conformance", "tunes")
    names = ENVELOPE_TUNES + (COUNTED_TUNE,)
    got = {name: result[3] for name, (result, _) in zip(names, checked(
        [(os.path.join(kit, name), code, symbols) for name in names], cycles_of))}

    def one(name, kind):
        costs = got[name].get(kind, set())
        if len(costs) != 1:
            stale.append("%s ticks %s at %s, not one figure" % (name, kind, sorted(costs)))
            return None
        return next(iter(costs))

    column = 0 if PCREL else 2
    ticked = {}
    for row, then in COUNTED_ROWS.items():
        m = re.search(r"^\| %s \| (\d+) \| (\d+) \| (\d+) \| (\d+) \|$" % re.escape(row), section, re.M)
        if not m:
            stale.append("performance.md's counted ticks have no row for " + row)
            continue
        counted = (one(ENVELOPE_TUNES[0], "wide %s" % then),
                   one(ENVELOPE_TUNES[1], "counted wide %s" % then))
        ticked[then] = counted
        read = (int(m.group(column + 1)), int(m.group(column + 2)))
        if not near(read, counted):
            stale.append("performance.md reads the ticks %s as %s, and the rig counts %s"
                         % (row, read, counted))
    row_more, loop_more = numbers(section, "Extra cycles", "Counted handler")
    one_column = one(COUNTED_TUNE, "counted on")
    general_on = general.get("on", set())
    if len(general_on) != 1 or "on" not in ticked or "loop" not in ticked:
        stale.append("performance.md has no difference of a counted tick the rig reads")
    else:
        if not near(row_more, ticked["on"][1] - ticked["on"][0]) or \
                not near(row_more, one_column - next(iter(general_on))):
            stale.append("performance.md reads %d cycles more a counted tick that writes a row,"
                         " and the rig counts %d on two columns and %d on one"
                         % (row_more, ticked["on"][1] - ticked["on"][0],
                            one_column - next(iter(general_on))))
        if not near(loop_more, ticked["loop"][1] - ticked["loop"][0]):
            stale.append("performance.md reads %d cycles more on the loop, and the rig counts %d"
                         % (loop_more, ticked["loop"][1] - ticked["loop"][0]))
    wide_size = symbols["ymxr_env1"] - symbols["ymxr_env0"]
    marked_size = symbols["ymxr_two1"] - symbols["ymxr_two0"]
    shapes = 4 * sum(symbols["ymxr_%s1" % kind] - symbols["ymxr_%s0" % kind]
                     for kind in ("cnt", "env", "cwide"))
    if not (DEFER or MAP):
        label = "PC-relative" if PCREL else "Absolute"
        actual = numbers(section, "Build (bytes)", label)
        if actual != (wide_size, marked_size, len(code), shapes):
            stale.append("handler and player sizes for " + label)
    marker = numbers(section, "Envelope period", "First source")
    work = tempfile.mkdtemp(prefix="ymxr68")
    with open(os.path.join(kit, ENVELOPE_TUNES[0]), "rb") as f:
        tune = Tune(bind(f.read(), work), work)
    at, R, RR, columns = tune.sources[1]
    periods = [columns[0][r] | columns[1][r] << 8 for r in range(R)]
    # the marker is bit 7 of R12, the high byte, so bit 15 of the period
    counted = (1 << 15, periods[-2], periods[-1], periods[-1] - (1 << 15))
    if marker != counted:
        stale.append("envelope marker %s, expected %s" % (marker, counted))
    return stale


# The rows of performance.md for ticks with a lookup, each with its kind.
def _mapped_rows():
    rows = [("a row written, the place stepped", "mapped on"),
            ("the marker, the place to row `RR`", "mapped loop"),
            ("the marker, the timer stopped", "mapped stop")]
    for shape, kind, paths in (
            ("counted", "counted", ("a row written", "the end, the place to row `RR`",
                                    "the end, the timer stopped")),
            ("two columns", "wide", ("a row written", "the marker, the places to row `RR`",
                                     "the marker, the timer stopped")),
            ("three columns", "three", ("a row written", "the marker, the places to row `RR`",
                                        "the marker, the timer stopped")),
            ("two counted columns", "counted wide", ("a row written",
                                                     "the end, the places to row `RR`",
                                                     "the end, the timer stopped"))):
        for path, then in zip(paths, ("on", "loop", "stop")):
            rows.append(("%s, %s" % (shape, path), "mapped %s %s" % (kind, then)))
    return tuple(rows)


MAPPED_TICKS = _mapped_rows()

# The starts and remaps in a frame that are measured, and the shapes of the
# source, with the names of lookup_events.
MAPPED_STEPS = (("a start at row 0", "start"),
                ("a remap between two transformations", "switch"),
                ("a remap from the identity", "from the identity"),
                ("a remap to the identity", "to the identity"))
MAPPED_SHAPES = ("lk", "square", "one")

# Two other ways to read the page, with which the table for the read of a row
# compares the write of the key: the address of the table in a0 with an
# indexed read, and an indexed read through the program counter. Both save and
# restore the registers that they use, and include the branch for the marker.
# The table is the word before the code, and the branch goes to the next
# instruction.
LEA_READ = ("t:      dc.w    0\n"
            "        move.w  d0,-(sp)\n        move.l  a0,-(sp)\n        clr.w   d0\n"
            "        move.b  t(pc),d0\n        lea     t(pc),a0\n"
            "        move.b  (a0,d0.w),$FFFF8802.w\n        bmi.s   e\n"
            "        movea.l (sp)+,a0\n        move.w  (sp)+,d0\ne:\n")
PC_READ = ("t:      dc.w    0\n"
           "        move.w  d0,-(sp)\n        clr.w   d0\n        move.b  t(pc),d0\n"
           "        move.b  t(pc,d0.w),$FFFF8802.w\n        bmi.s   e\n"
           "        move.w  (sp)+,d0\ne:\n")

# Tunes whose ticks with the identity are compared with those of a lookup:
# sources of several columns and counted ones, with loops and stops. The
# ordinary fixtures, and the paths with the identity in tunes with mappings,
# are added to these.
IDENTITY_TUNES = ENVELOPE_TUNES + (COUNTED_TUNE, "voices.ymxr")

# The tune of mapped_tunes with the most expensive call, which the section on
# the cost of 34 columns has.
FOUR_REMAPS = "four sources through 256 entries remapped in one row"

# The tune of mapped_tunes whose remaps in a frame are compared with a change
# to another copy of the source. Those of effect 0 are all from one
# transformation to another, with the page already there and the timer
# running.
FADE = "a fade on setR8"


def instructions(module, code, at, n, to=None):
    """The cycles and the bytes of n instructions of code from at on, counted
    as for the player. A branch goes to the next instruction, or to `to`."""
    start, total = at, 0
    for _ in range(n):
        words = struct.unpack(">5H", (code[at:at + 10] + bytes(10))[:10])
        after = (to or at + 2) if words[0] >> 12 == 6 else None
        cycles, size = module.cycles_of(words, 0, None, at, after, None)
        total += cycles
        at += 2 * size
    return total, at - start


def span(values, comma=","):
    """A text with one number, or with the lowest and the highest one, with a
    comma between the thousands unless comma is ""."""
    low, high = format(min(values), comma), format(max(values), comma)
    return low if low == high else "%s to %s" % (low, high)


def mapped_read(code, symbols, cycles_of, general, plays):
    """Compares the sections of performance.md on lookups with this build: the
    cycles of ticks by kind, beside the same tick with the identity, the
    routines for starts and remaps in a frame, and the choice, the copy and
    the switch of a page. It also checks the worst frame of each tune with
    and without these routines, the period and the unit, and what the
    lookup core costs more for the ordinary fixtures. general has the
    cycles of ticks in the ordinary fixtures, by kind.
    """
    text = read_doc()
    stale = []

    def section(heading, then):
        if heading not in text or then not in text:
            stale.append("performance.md has no section %s before %s" % (heading, then))
            return ""
        return text[text.index(heading):text.index(then)]
    ticks_at = section("## A tick through a transformation", "## A remap at the frame")
    frame_at = section("## A remap at the frame", "## The cost of 34 columns")
    cost_at = section("## The cost of 34 columns", "## A counted tick of two columns")

    played, widths, spans_of = [], set(), {}
    tunes = mapped_tunes()
    for (title, at, kinds), (result, made) in zip(tunes, checked(
            [(at, code, symbols) for _, at, _ in tunes], cycles_of, spans=True)):
        spans_of.setdefault(title, []).extend(made["spans"])
        with open(at, "rb") as f:
            bound = bind(f.read(), None)
        played.append((title, result[2], result[3], result[5][8], image_period(bound)))
        widths.add(result[5][9])
    ticked = {}
    for _, _, tick_cost, _, _ in played:
        for kind, spent in tick_cost.items():
            ticked.setdefault(kind, set()).update(spent)
    identity = {kind: set(spent) for kind, spent in general.items()}
    kit = os.path.join(ROOT, "doc", "conformance", "tunes")
    for result, _ in checked([(os.path.join(kit, name), code, symbols)
                              for name in IDENTITY_TUNES], cycles_of):
        for kind, spent in result[3].items():
            identity.setdefault(kind, set()).update(spent)
    for kind, spent in ticked.items():
        if not kind.startswith("mapped "):
            identity.setdefault(kind, set()).update(spent)

    # the ticks, with one column for each build: normal, lean and absolute
    column = {(True, False): 1, (True, True): 2, (False, False): 3}.get((PCREL, LEAN))
    read = set()
    for row, kind in MAPPED_TICKS:
        m = re.search(r"^\| %s \| (\d+) \| (\d+) \| (\d+) \|$" % re.escape(row), ticks_at, re.M)
        spent = ticked.get(kind, set())
        read.add(kind)
        if not m or not spent or column is None:
            stale.append("performance.md's ticks through a transformation read %s for %s, and"
                         " the rig counts %s" % (m and m.groups(), row, sorted(spent)))
        elif not near(int(m.group(column)), spent):
            stale.append("performance.md reads the tick %s through a transformation as %s,"
                         " and the rig counts %s" % (row, m.group(column), sorted(spent)))
    # the table is for the effects other than the highest one (levelled)
    unread = sorted(kind for kind in ticked if kind.startswith("mapped ") and kind not in read
                    and not kind.startswith(("mapped square", "mapped one"))
                    and not kind.endswith(HIGHEST))
    if unread:
        stale.append("performance.md has no row for the ticks %s" % unread)
    # each compared with the tick of the same shape with the identity
    more = numbers(ticks_at, "Lookup overhead", "Extra cycles")
    paired = Counter()
    for kind, spent in sorted(ticked.items()):
        base = kind[len("mapped "):]
        if not kind.startswith("mapped ") or base not in identity \
                or base.startswith(("square", "one")):
            continue
        loops = " loop" in kind
        # a stop branches to the halt of the effect through a bra.w after the
        # loop of the handler, because the loop word only reaches that
        want = more[1 if "stop" in base.split() else 0]
        if len(spent) != 1 or len(identity[base]) != 1 or \
                next(iter(spent)) - next(iter(identity[base])) != want:
            stale.append("the tick %s is %s through a transformation and %s through the identity,"
                         " not %s more" % (base, sorted(spent), sorted(identity[base]), want))
        paired["loop" if loops else "stop" if " stop" in kind else "on"] += 1
    if set(paired) != {"on", "loop", "stop"}:
        stale.append("performance.md's ticks through a transformation are read against the"
                     " identity's on %s" % dict(paired))
    # The 24 cycles in parts, for the builds that read the row PC-relative and
    # with an absolute address: the write of the key, the read of the page,
    # and the read of the row with the identity, which these replace.
    parts = {}
    for pcrel in (True, False):
        built_ = build([d for d in DEFINES if d != "-dYMXR_PCREL=0"]
                       + ([] if pcrel else ["-dYMXR_PCREL=0"]))
        key = instructions(cycles_of, built_[0], built_[1]["ymxr_lk0_ptr"], 1)
        page = instructions(cycles_of, built_[0], built_[1]["ymxr_lk0_ptr"] + key[1], 1)[0]
        parts[pcrel] = (key[0], page, instructions(cycles_of, built_[0],
                                                   built_[1]["ymxr_tick0_row"] + 6, 1)[0])
    if any(key + page - read != more[0] for key, page, read in parts.values()):
        stale.append("the key's write, the page read and the identity's read are %s, not %s more"
                     % (parts, more[0]))
    key, page, read = parts[False]
    compare_row(stale, ticks_at, "Lookup read", "Absolute", key, page, read - page, read)
    if not near(more[0], parts[True][0]):
        stale.append("lookup overhead differs from the key write")
    if parts[True][1] != parts[True][2]:
        stale.append("the page read and the identity's read through the program counter are %s"
                     % (parts[True],))
    if any(len(row) != 4 for row in table_rows(ticks_at, "tick through a transformation")):
        stale.append("expected three lookup builds")
    for kind in ("square", "one"):
        if "mapped " + kind in ticked and ticked["mapped " + kind] != identity.get(kind):
            stale.append("a %s through a transformation ticks at %s, and through the identity at"
                         " %s" % (kind, sorted(ticked["mapped " + kind]), identity.get(kind)))
    def one(kind, within=ticked):
        spent = within.get(kind, set())
        return next(iter(spent)) if len(spent) == 1 else None
    if not near(more[2], (one("mapped counted on") or 0) - (one("mapped on") or 0)):
        stale.append("one-column counted overhead")
    rows, extra, hz = numbers(ticks_at, "Mapped example", "One source")
    if one("on", identity) is None or one("mapped on") is None or not hz:
        stale.append("missing tick or rate for mapped example")
    elif not near(extra, int(rows / float(hz) * (one("mapped on") - one("on", identity)))):
        stale.append("mapped example cycles per frame")
    if not PCREL or LEAN or DEFER:
        # the numbers for the read of a row and for the frame are those of the
        # normal player
        return stale

    # a page has 256 bytes, because the key is a byte
    assert numbers(frame_at, "Lookup storage", "Bytes")[3] == 256
    # The read of the row in the general handler and in its lookup handler,
    # and the two others to compare, each with the branch for the marker.
    module = cycles_of
    through = instructions(module, code, symbols["ymxr_tick0_row"] + 6, 2)
    looked = instructions(module, code, symbols["ymxr_lk0_ptr"], 3)
    handler = one("on", identity)
    if not near(more[0], looked[0] - through[0]):
        stale.append("mapped read overhead")
    for row, read, whole in (
            ("through the identity", through, handler),
            ("through a transformation", looked, one("mapped on")),
            ("for comparison: `lea` the table", LEA_READ, None),
            ("for comparison: an indexed read through the program counter", PC_READ, None)):
        if whole is None:
            snippet = assemble_text(read)[2:]
            cycles, size = counted(module, snippet, False), len(snippet)
            whole = handler - through[0] + cycles
        else:
            cycles, size = read
        if whole != handler - through[0] + cycles:
            stale.append("the tick %s is %s, and its read and the rest %d" % (
                row, whole, handler - through[0] + cycles))
        m = re.search(r"^\| %s[^|]* \| (\d+) \| (\d+) \| (\d+) \|$" % re.escape(row), ticks_at, re.M)
        if not m or int(m.group(2)) != size or not near(
                (int(m.group(1)), int(m.group(3))), (cycles, whole)):
            stale.append("performance.md reads the row's read %s as %s, and the rig counts %s"
                         % (row, m and m.groups(), (cycles, size, whole)))

    # The frame: each row with one start or one remap of one effect, whose
    # routine is counted from the call to the return.
    steps, pages, moves, copies, totals, switched = {}, {}, {}, {}, {}, set()
    for _, _, _, lookups, _ in played:
        for events, spent, filled in lookups:
            if len(filled) == 1:
                copies.setdefault(filled[0], set()).add(spent["copy"])
            switches = sum(1 for _, what, shape in events
                           if what == "switch" and shape not in ("square", "one"))
            if switches:
                switched.add(sum(spent["switch%d" % i] for i in range(4)) // switches)
            if len(events) != 1:
                continue
            _, what, shape = events[0]
            # the choice of the page in the routine, or the copy into the page
            # that is not in use, each with the address of the table
            page = (spent["page"] + spent["fill"] + spent["table"]
                    if spent["page"] or spent["fill"] else 0)
            steps.setdefault((what, shape), set()).add(spent["routine"] - page - spent["copy"])
            if spent["page"]:
                pages.setdefault("filled" if filled else "found", set()).add(page)
            if spent["fill"]:
                pages.setdefault("fill", set()).add(page)
            if spent["move"]:
                moves.setdefault(shape, set()).add(spent["move"])
            totals.setdefault((what, shape, tuple(filled)), set()).add(spent["routine"])
    for row, what in MAPPED_STEPS:
        m = re.search(r"^\| %s \| ([^|]+?) \| ([^|]+?) \| ([^|]+?) \|$" % re.escape(row),
                      frame_at, re.M)
        counted_ = tuple(span(steps[(what, shape)], "") if (what, shape) in steps else None
                         for shape in MAPPED_SHAPES)
        if not m or not near(m.groups(), counted_):
            stale.append("performance.md reads %s at the frame as %s, and the rig counts %s"
                         % (row, m and m.groups(), counted_))
    def spans(*keys):
        values = set()
        for key in keys:
            values |= steps.get(key, set())
        return span(values) if values else None
    others = sorted({shape for _, shape in steps if shape not in MAPPED_SHAPES + (None,)})
    compare_row(stale, frame_at, "Running start", "Keep place",
                spans(("start, the place kept", "lk")), spans(("start, the place kept", "square")))
    compare_row(stale, frame_at, "Remap operation", "Stopped timer", spans(("stopped", None)))
    compare_row(stale, frame_at, "Source", "Counted or multiple columns",
                *(spans(*[(what, shape) for shape in others])
                  for what in ("start", "switch", "from the identity", "to the identity")))
    # every page is in the list, so a remap may not fill a page of the
    # fallback
    if pages.get("fill") or pages.get("filled"):
        stale.append("a remap fills a page at the frame: %s" % sorted(pages))
    compare_row(stale, frame_at, "Remap operation", "Select page from identity",
                span(pages.get("found", {0})))
    # the cache, which is the last bytes of the record (68k/player/equates.S,
    # FX_LBYTE)
    deferred = build([d for d in DEFINES if d != DEFER_ON] + [DEFER_ON])[1]
    compare_row(stale, frame_at, "Lookup storage", "Bytes",
                symbols["FX_SIZE"] - symbols["FX_LBYTE"], symbols["FX_SIZE"], deferred["FX_SIZE"], 256, cycles=())
    if deferred["FX_SIZE"] - deferred["FX_LBYTE"] != symbols["FX_SIZE"] - symbols["FX_LBYTE"]:
        stale.append("the cache is %d bytes of the record with the deferred start in"
                     % (deferred["FX_SIZE"] - deferred["FX_LBYTE"]))
    compare_row(stale, frame_at, "Remap operation", "Atomic page change", span(switched or {0}))
    # A start at row 0 of a marked source of one column, from the start in the
    # code of the effect to its rate: with the identity, and with a
    # transformation in a frame that only has this start and whose page is
    # already there.
    ident, looked = set(), set()
    for _, _, _, lookups, _ in played:
        for events, spent, filled in lookups:
            for path, n in spent.get("starts", ()):
                if path == "identity":
                    ident.add(n)
                elif [what for _, what, shape in events] == ["start"] \
                        and events[0][2] == "lk" and not filled:
                    looked.add(n)
    compare_row(stale, frame_at, "Start at row 0", "Marked column",
                span(ident or {0}), span(looked or {0}))
    three = moves.get("lb", set()) | moves.get("lv", set())
    every = set().union(*moves.values()) if moves else {0}
    if moves.get("lk") != {min(every)} or three != {max(every)}:
        stale.append("the moves between the identity and a transformation are %s" % moves)
    compare_row(stale, frame_at, "Remap operation", "Move one column", span(moves.get("lk", {0})))
    compare_row(stale, frame_at, "Remap operation", "Move three columns", span(three or {0}))
    # The table of the copy, with a row for each fill kind and number of
    # entries, against the copies that init makes (INIT_COPIES).
    copies = {key: set(v) for key, v in INIT_COPIES.items()}
    kind, listed = None, set()
    for label, entries, cycles in table_rows(frame_at, "the copy"):
        kind = {"entry k at k": 0, "the same": kind}.get(
            label, 1 if label.startswith("a marked column") else
            2 if label.startswith("a counted source on `setR7`") else None)
        key = (kind, int(entries))
        listed.add(key)
        # the offset in the label must be that of the second write in the
        # mirrored form, or of the first in the form for the ports, as they
        # are in the code of ymxr_fill: move.l d1,d16(a4) after a move.l to
        # (a4)+, and lea d16(a4),a4
        fill = code[symbols["ymxr_fill"]:symbols["ymxr_runrow"]]
        at = re.search(r"at k \+ (\d+)", label)
        if label != "the same" and kind in (1, 2) and (not at or int(at.group(1)) != (
                struct.unpack(">h", fill[fill.index(b"\x29\x41") + 2:][:2])[0] + 4 if kind == 1
                else struct.unpack(">h", fill[fill.index(b"\x49\xec") + 2:][:2])[0])):
            stale.append("performance.md reads the copy %s at an offset ymxr_fill does not write"
                         % label)
        if not near(int(cycles.replace(",", "")), copies.get(key, set())):
            stale.append("performance.md reads the copy %s of %s entries as %s, and the rig counts"
                         " %s" % (label, entries, cycles, copies.get(key)))
    # Init copies every page of a list, so more sizes are counted than the
    # table has. Each size in the table must be one of them.
    if not listed <= set(copies):
        stale.append("performance.md's copies are %s, and the rig counts %s"
                     % (sorted(listed, key=str), sorted(copies)))
    routine = doc_row(frame_at, "the row", "a remap between two transformations")[0]
    if not near(routine, span(totals.get(("switch", "lk", ()), {0}))):
        stale.append("volume remap with a prefilled page")
    # A change of volume with a second copy of the source, on the cores
    # without the lookup: each start in COPY_ROWS, from _now and from _unset
    # to _rate, without the deferred start and with it. Beside it, with a
    # transformation on this core: each remap of FADE from one transformation
    # to another, from _unset to _rate.
    now_, unset_ = [], []
    cores = [build([d for d in DEFINES if d not in (MAP_ON, DEFER_ON)] + defer)
             for defer in ([], [DEFER_ON])]
    for result, made in checked([(copies_tune(), *core_) for core_ in cores], cycles_of,
                                spans=True):
        R = result[5][1]
        for label, into in (("now", now_), ("unset", unset_)):
            into.append({n for f, _, at, n in made["spans"]
                         if f % R in COPY_ROWS and at == label})
    fade = next((lookups for title, _, _, lookups, _ in played if title == FADE), [])
    remapped = {n for f, i, at, n in spans_of.get(FADE, ())
                if at == "unset" and fade[f][0] == [(0, "switch", "lk")] and not fade[f][2]}
    compare_row(stale, frame_at, "Start point", "Effect start",
                *(span(values or {0}) for values in now_), "-", "-")
    less = (next(iter(unset_[0])) - next(iter(remapped))
            if len(unset_[0]) == 1 and len(remapped) == 1 else None)
    compare_row(stale, frame_at, "Start point", "Effect 0 source test",
                span(unset_[0] or {0}), span(unset_[1] or {0}), span(remapped or {0}), less)
    # only the rows of the table with the copy and the rest
    fills = fallback_fills(code, symbols, cycles_of)
    what, listed = None, set()
    for row in table_rows(frame_at, "Fallback"):
        what = what if row[0] == "the same" else dict(MAPPED_STEPS).get(row[0])
        key = (what, "lk", (1, int(row[1])))
        listed.add(key)
        got = fills.get(key, set())
        counted_ = tuple(span(values, "") for values in (
            {r for r, _ in got}, {c for _, c in got}, {r - c for r, c in got})) if got else None
        if row[2:] != counted_:
            stale.append("performance.md reads the fill of %s at the frame as %s, and the rig"
                         " counts %s" % (key, row[2:], counted_))
    if listed != set(fills):
        stale.append("performance.md's fills at the frame are %s, and the rig counts %s"
                     % (sorted(listed, key=str), sorted(fills, key=str)))
    for key, got in fills.items():
        if {c for _, c in got} != INIT_COPIES.get(key[2]):
            stale.append("the copy of %s at the frame is %s, and init's %s"
                         % (key, sorted(c for _, c in got), INIT_COPIES.get(key[2])))
    if {kind for _, _, (kind, _) in fills} != {1} or {shape for _, shape, _ in fills} != {"lk"}:
        stale.append("expected marked single-column fallback fills")
    # What the lookup adds to a frame of version 9, from the tunes of v9_tunes
    # with and without it. Rows without a start or a reset of the place have
    # only the code at the head of each effect. The others are for the path of
    # V9_PATHS that they have.
    plain = build([d for d in DEFINES if d != MAP_ON])
    heads, paths, narrow = set(), {}, set()
    starts_ = {}
    both = checked([(at, *core_) for _, at, _ in v9_tunes() for core_ in ((code, symbols), plain)],
                   cycles_of, spans=True)
    for title, at, rows in v9_tunes():
        (looked, _), (without, lists) = next(both), next(both)
        spans_ = lists["spans"]
        effects, R = bin(looked[5][5] & 0x0F).count("1"), looked[5][1]
        for f, _, label, n in spans_:
            if label == "now":
                starts_.setdefault((title, rows[f % R]), set()).add(n)
        narrow.add(looked[5][9])
        gained = [a - b for a, b in zip(looked[2], without[2])]
        head = {d // effects for f, d in enumerate(gained) if f % R not in rows}
        heads |= head
        for f, d in enumerate(gained):
            if f % R in rows and len(head) == 1:
                paths.setdefault(rows[f % R], set()).add(d - effects * next(iter(head)))
    paths[None] = heads
    for row, path in V9_PATHS:
        m = re.search(r"^\| %s \| (-?\d+) \|$" % re.escape(row), frame_at, re.M)
        if not m or not near(int(m.group(1)), paths.get(path, set())):
            stale.append("performance.md reads the path %s of a tune of version 9 as %s, and the"
                         " rig counts %s" % (row, m and m.group(1), paths.get(path)))
    # the starts of the same tunes on the plain core, from _now to _rate (A
    # tick, Starts)
    (both, _, _), (several, _, _), (counted_, _, _) = v9_tunes()
    def begins(title, path):
        return span(starts_.get((title, path), {0}))
    for row, title, zero, kept in (
            ("One column", both, "start", "start kept"),
            ("Square", both, "square start", "square start kept"),
            ("Square over a running square", both, None, "square over"),
            ("Two columns", several, "wide start", None),
            ("Counted, one column", counted_, "wide start", None)):
        compare_row(stale, read_doc(), "Start up to the rate", row,
                    *(begins(title, path) if path else "-" for path in (zero, kept)))
    def path(name):
        return next(iter(paths[name])) if len(paths.get(name, ())) == 1 else None
    fixture = next(((patched, effects) for _, _, patched, effects, _ in plays.values()
                    if effects & 0x0F), None)
    if fixture is None:
        stale.append("no fixture runs an effect on the core with the lookup in")
    else:
        # the read of each mapping column at the head, as init has patched it,
        # and the branch at the start
        patched, effects = fixture
        if {instructions(module, patched, symbols["q_%d" % (C + i)], 1)[0]
                for i in range(4) if effects & 1 << i} != {path(None)}:
            stale.append("the heads of the mapping columns of a fixture are not %s" % path(None))
        now = symbols["ymxr_tick0_now"]
        aimed = now + 2 + struct.unpack(">h", patched[now + 2:now + 4])[0]
        branch = numbers(frame_at, "a path of the frame", "a start at row 0")[0]
        added = instructions(module, patched, now, 1, to=aimed)[0]
        if not near(branch, added):
            stale.append("identity start branch")
        if aimed != symbols["ymxr_tick0_start"] or path("start") != added:
            stale.append("init aims a start of a tune that maps no value at %x, not at _start"
                         % aimed)
    vector = (path("start kept") or 0) - (path("start") or 0)
    compare_row(stale, frame_at, "a path of the frame", "a place's reset", vector)
    if path("reset") != vector:
        stale.append("a place's reset is %s more, and a start at the running row %d"
                     % (path("reset"), vector))
    record = (symbols["FX_SIZE"], plain[1]["FX_SIZE"])
    times = (path("wide start") or 0) - (path("start") or 0)
    compare_row(stale, frame_at, "Effect record", "Start offset", *record, times, cycles=(2,))
    # mulu is 38 cycles, and 2 more for each bit that is set in its source
    # (68000 manual)
    if times != 2 * (bin(record[0]).count("1") - bin(record[1]).count("1")):
        stale.append("a start of several columns is %d more than a start, not its multiply's" % times)
    more_on = [got[1] - said[1] for said, got, _, _, _ in plays.values()]
    more_at = [got[2] - said[2] for said, got, _, _, _ in plays.values()]
    compare_row(stale, frame_at, "Lookup core", "Version 9", len(v9_tunes()), len(plays),
                span(more_on or [0]), span(more_at or [0]), cycles=(2, 3))

    # The number of columns, the period, the unit and the worst frame of
    # version 10, with and without the routines for a lookup.
    fixtures = {width for _, _, _, effects, width in plays.values() if not effects & 0x20}
    periods = {period for _, _, _, _, period in played}
    if len(widths) != 1 or len(narrow) != 1 or fixtures != narrow or len(periods) != 1:
        stale.append("inconsistent mapping widths or periods")
    else:
        wide_, narrow_ = next(iter(widths)), next(iter(narrow))
        period, k = next(iter(periods))
        compare_row(stale, cost_at, "Format", "Version 9", narrow_, "-", k, narrow_, narrow_ // k, cycles=())
        compare_row(stale, cost_at, "Format", "Version 10",
                    narrow_, wide_ - narrow_, k, period, period // k, cycles=())
    budget = numbers(read_doc("requirements"), "Call limit", "R4.5")[0]
    rows = re.findall(r"^\| ([^|]+?) \| (\d+) \| (\d+) \|$", cost_at, re.M)
    if [title for title, _, _ in rows] != [title for title, _, _, _, _ in played]:
        stale.append("performance.md's costliest calls are of %s, and the rig plays %s"
                     % ([title for title, _, _ in rows], [title for title, _, _, _, _ in played]))
    over = []
    for title, cost, _, lookups, _ in played:
        apart = max(c - spent["routine"] for c, (_, spent, _) in zip(cost, lookups))
        said = next(((int(most), int(less)) for named, most, less in rows if named == title), None)
        if not near(said, (max(cost), apart)):
            stale.append("performance.md reads the costliest call of %s as %s, and the rig counts"
                         " %s" % (title, said, (max(cost), apart)))
        if apart > budget:
            stale.append("%s passes R4.5 with the routines of its starts and remaps apart, at %d"
                         % (title, apart))
        if max(cost) > budget:
            over.append(title)
    costliest = sorted((max(cost), title) for title, cost, _, _, _ in played)
    for title, cost, _, lookups, _ in played:
        if title not in over:
            continue
        f = cost.index(max(cost))
        events, _, filled = lookups[f]
        starts = [shape for _, what, shape in events if what.startswith("start")]
        if f or len(starts) < 2 or filled:
            stale.append("%s: its costliest frame, %d, starts %s and fills %d pages"
                         % (title, f, starts, len(filled)))
    if costliest[-1][1] != FOUR_REMAPS:
        stale.append("the costliest tune through a transformation is %s" % costliest[-1][1])
    four = next((cost[f] for title, cost, _, lookups, _ in played if title == FOUR_REMAPS
                 for f, (events, _, filled) in enumerate(lookups)
                 if len(events) == 4 and all(what == "switch" for _, what, _ in events)), None)
    # the starts and copies in its first row, and those in its row with four
    # remaps
    frames = next((lookups for title, _, _, lookups, _ in played if title == FOUR_REMAPS), [])
    begun = frames[0] if frames else ([], {}, [])
    remapped = next((frame for frame in frames if len(frame[0]) == 4
                     and all(what == "switch" for _, what, _ in frame[0])), ([], {}, []))
    shapes = {shape for _, what, shape in begun[0] if what == "start"}
    compare_row(stale, cost_at, "Mapped calls", "Kit", len(played), len(over),
                len(begun[0]) if shapes == {"lc"} else shapes, len(remapped[0]), four, cycles=(4,))
    return stale


# The rows in the table of ticks with a cut, each with the number of columns
# of the source and the path (cut_read).
CUT_TICKS = (("one column, a row written", 1, "on"),
             ("one column, the end of a pass, the place to its loop row", 1, "loop"),
             ("one column, the end of a pass, the timer stopped", 1, "stop"),
             ("two columns, a row written", 2, "on"),
             ("two columns, the end of a pass, the places to its loop row", 2, "loop"),
             ("three columns, a row written", 3, "on"),
             ("three columns, the end of a pass, the places to its loop row", 3, "loop"))

# The rows in the table of a start and a recut in a frame, each with the
# shapes of cut_events that belong to it.
CUT_FRAMES = (("one column", ("one column", "a square", "one row", "counted one column",
                              "counted a square", "counted one row")),
              ("two columns", ("two columns", "counted two columns")),
              ("three columns", ("three columns", "counted three columns")),
              ("one column, through a transformation",
               tuple("mapped " + shape for shape in ("one column", "a square", "one row",
                                                     "counted one column", "counted a square",
                                                     "counted one row"))))


def cut_read(code, symbols, cycles_of, general):
    """Compares the section on a cut in performance.md with the rig, on the
    normal player with the lookup. The tunes are those of cut_cases without
    a deferred start. It checks:

    - each tick with a cut, by the columns and the shape of the source,
      against that of a marked source with cut 0: the fixtures for one
      column (general, by kind), and voices.ymxr of the kit for two and
      three
    - a start with a cut and a recut in a frame (cut_events)
    - the most expensive call of each tune, complete and as R4.5 counts it,
      without the routines of the lookup and of the cut"""
    text = read_doc()
    if "\n## A cut\n" not in text:
        return ["performance.md has no section on a cut"]
    section = text[text.index("\n## A cut\n") + 1:]
    if "\n## " in section:
        section = section[:section.index("\n## ")]
    stale = []
    played, ticked, frames = [], {}, {}
    cases = [(title, at) for title, at, deferred in cut_cases() if not deferred]
    for (title, _), (result, made) in zip(cases, checked(
            [(at, code, symbols) for _, at in cases], cycles_of, spans=True, cuts=True)):
        spans, cuts = made["spans"], made["cuts"]
        for kind, spent in result[3].items():
            ticked.setdefault(kind, set()).update(spent)
        events = {(f, i): (what, shape) for f, i, what, shape in cuts}
        for f, i, label, n in spans:
            what, shape = events.get((f, i), (None, None))
            if (label, what and what.startswith("recut")) in (("now", False), ("unset", True)):
                frames.setdefault((what, shape), set()).add(n)
        played.append((title, result[2], result[5][8], cuts))

    def under(columns, then, mapped=False):
        """The cycles of the ticks with a cut on this path, for all shapes
        with this number of columns."""
        shapes = CUT_FRAMES[3 if mapped else columns - 1][1]
        return {n for shape in shapes for n in ticked.get("cut %s %s" % (shape, then), ())}
    kit = os.path.join(ROOT, "doc", "conformance", "tunes")
    voices = check(os.path.join(kit, "voices.ymxr"), code, symbols, CyclesOn(cycles_of))[3]
    # with cut 0: the ticks of the fixtures and those of the tunes with cuts
    general = {kind: set(general.get(kind, set())) | ticked.get(kind, set())
               for kind in set(general) | set(ticked)}
    marked = {(1, then): general.get(then, set()) for then in ("on", "loop", "stop")}
    marked.update({(columns, then): voices.get("%s %s" % (name, then), set())
                   for columns, name in ((2, "wide"), (3, "three")) for then in ("on", "loop")})
    more = {}
    for row, columns, then in CUT_TICKS:
        m = re.search(r"^\| %s \| (\d+) \| (\d+) \|$" % re.escape(row), section, re.M)
        counted = (marked[(columns, then)], under(columns, then))
        if not m or not near((int(m.group(1)), int(m.group(2))), counted):
            stale.append("performance.md reads the tick %s as %s, and the rig counts %s"
                         % (row, m and m.groups(), counted))
        elif all(len(one) == 1 for one in counted):
            more.setdefault("on" if then == "on" else "end", set()).add(
                next(iter(counted[1])) - next(iter(counted[0])))
    assert len({columns for _, columns, _ in CUT_TICKS}) == 3
    compare_row(stale, section, "Tick cost", "Comparison overhead",
                span(more.get("on", {0})), span(more.get("end", {0})))
    square = (ticked.get("cut a square on", set()), ticked.get("cut a square loop", set()))
    ones = sorted(kind for kind in ticked if kind.startswith(("cut one row", "cut mapped one row")))
    if ones:
        stale.append("a source of one row ticks the counted handler under a cut: %s" % ones)
    compare_row(stale, section, "Tick cost", "Square after one-row cut",
                span(square[0] or {0}), span(square[1] or {0}))
    plain = numbers(text[:text.index("## A tick through an absolute address")],
                    "tick", TICK_ROW["square"])[1]
    if not near(plain, general.get("square", {0})):
        stale.append("ordinary square tick")
    same = all(ticked.get("counted " + then) == ticked.get("cut counted one column " + then)
               and ticked.get("counted " + then) for then in ("on", "loop"))
    if not same:
        stale.append("a counted source ticks %s under cut 0 and %s under a cut" % (
            [ticked.get("counted " + then) for then in ("on", "loop")],
            [ticked.get("cut counted one column " + then) for then in ("on", "loop")]))
    looked = (under(1, "on", True), under(1, "loop", True))
    if all(len(one) == 1 for one in looked + (under(1, "on"), under(1, "loop"))):
        write, loop = (next(iter(values)) for values in looked)
        compare_row(stale, section, "Tick cost", "Mapping overhead",
                    write - next(iter(under(1, "on"))), loop - next(iter(under(1, "loop"))))
        compare_row(stale, section, "Tick cost", "Mapped column", write, loop)
    else:
        stale.append("missing or inconsistent one-column cut ticks")

    # the frame: a start with a cut at row F, and a recut on a running timer,
    # by the columns of the source
    for row, shapes in CUT_FRAMES:
        m = re.search(r"^\| %s \| ([^|]+?) \| ([^|]+?) \|$" % re.escape(row), section, re.M)
        counted = tuple(span(set().union(*(frames.get((what, shape), set())
                                          for shape in shapes)) or {0}, "")
                        for what in ("start under a cut", "recut"))
        if not m or not near(m.groups(), counted):
            stale.append("performance.md reads %s at the frame under a cut as %s, and the rig"
                         " counts %s" % (row, m and m.groups(), counted))
    kept = [set().union(*(frames.get(("start under a cut, the place kept", shape), set())
                          for shape in shapes)) or {0} for _, shapes in CUT_FRAMES[:2]]
    compare_row(stale, section, "Operation", "Start with place kept", span(kept[0]), span(kept[1]), "-")
    compare_row(stale, section, "Operation", "Recut to counted, identity",
                span(set().union(*(frames.get(("recut, moved", shape), set())
                                   for shape in CUT_FRAMES[0][1])) or {0}),
                span(frames.get(("recut, moved", "two columns"), {0})),
                span(frames.get(("recut, moved", "three columns"), {0})))
    for label, key in (
            ("Mapped square to counted", ("recut, moved", "mapped a square")),
            ("Keep square handler", ("recut, kept", "a square")),
            ("Keep one-row handler", ("recut, kept", "one row")),
            ("Stopped timer", ("recut, stopped", "one column")),
            ("Marked column at row 0 under cut 0", ("start under cut 0", "one column"))):
        compare_row(stale, section, "Other operations", label, span(frames.get(key, {0})))

    # the most expensive call of each tune, complete and as R4.5 counts it,
    # without the routines of the lookup and of the cut
    budget = numbers(read_doc("requirements"), "Call limit", "R4.5")[0]
    table = section[section.index("| tune | the costliest call |"):] \
        if "| tune | the costliest call |" in section else ""
    table = table[:table.index("\n\n")] if "\n\n" in table else table
    rows = re.findall(r"^\| ([^|]+?) \| (\d+) \| (\d+) \|$", table, re.M)
    if [title for title, _, _ in rows] != [title for title, _, _, _ in played]:
        stale.append("performance.md's costliest calls under a cut are of %s, and the rig"
                     " plays %s" % ([title for title, _, _ in rows],
                                    [title for title, _, _, _ in played]))
    whole, within = [], 0
    for title, cost, lookups, cuts in played:
        apart = [c - spent["routine"] - spent["cut routine"]
                 for c, (_, spent, _) in zip(cost, lookups)]
        counted = (max(cost), max(apart))
        row = next((tuple(int(x) for x in got[1:]) for got in rows if got[0] == title), None)
        if not near(row, counted):
            stale.append("performance.md reads the costliest call of %s as %s, and the rig"
                         " counts %s" % (title, row, counted))
        within = max(within, max(apart))
        if max(cost) > budget:
            f = cost.index(max(cost))
            whole.append((max(cost), f, [(what, shape) for g, _, what, shape in cuts
                                         if g == f and what.startswith("start")]))
    # The complete calls that are over the budget, the most expensive one
    # first. Each must be at the first row of its tune, and all must start the
    # same number of sources. The first has them with a transformation, and
    # the second has sources of two and three columns with a cut.
    whole.sort(reverse=True)
    wide = ("two columns", "three columns", "counted two columns", "counted three columns")
    starts = {len(begun) for _, _, begun in whole}
    if any(f for _, f, _ in whole) or len(starts) != 1:
        stale.append("the calls past R4.5 counted whole are at %s"
                     % [(cost, f, begun) for cost, f, begun in whole])
    if within > budget or len(whole) != 2 or len(starts) != 1:
        stale.append("cut call peaks or starts differ from the budget comparison")
    else:
        (_, _, a), (_, _, b) = whole
        compare_row(stale, section, "Cut sample", "First rows by cost",
                    len(played), len(whole), next(iter(starts)),
                    sum(shape.startswith("mapped ") for _, shape in a),
                    sum("under a cut" in what for what, _ in a),
                    sum("under a cut" in what and shape in wide for what, shape in b), cycles=())
    return stale


# The rows in the table of a tick of copy from frame (performance.md, Copy
# from frame). Each has the kind under which check counts the tick: that of
# copy_kind, with "move" if the tick runs the handler for copy from frame, and
# "loop" at the end of a pass. The last field is the row in the table of a cut
# that has the same path, or None.
COPY_TICKS = (("one column", "1 move", None),
              ("two columns", "2 move", None),
              ("three columns", "3 move", None),
              ("one column, on the counted handler", "1 loop",
               "one column, the end of a pass, the place to its loop row"),
              ("two columns, on the counted handler", "2 loop",
               "two columns, the end of a pass, the places to its loop row"),
              ("three columns, on the counted handler", "3 loop",
               "three columns, the end of a pass, the places to its loop row"),
              ("one column, through a transformation", "mapped 1 loop", None),
              ("three columns, through a transformation", "mapped 3 loop", None))


def frame_registers(at, code, symbols, cycles_of, frames):
    """The cycles in the register steps of the ordinary frame, from ymxr_regs
    to ymxr_played, for each frame of a tune with copy from frame. The tune
    is bound and played on the same player as in check, but with the first
    read of the frame put back where init has written a branch
    (ymxr_copysites). Only the play call is run, without ticks."""
    work = tempfile.mkdtemp()
    file, _ = convert(at, work)
    bound = bind(file, work)
    tune = Tune(bound, work)
    defer, lookup = needs(tune.effects)
    if defer and "ymxr_bank1" not in symbols:
        code, symbols = build(switched(DEFINES, True, lookup))
    m = Machine(code, symbols, bound)
    cycles = CyclesOn(cycles_of)
    cycles.attach(m, (FILE + tune.image_at, FILE + tune.image_end), regions={
        "registers": (CODE + symbols["ymxr_regs"], CODE + symbols["ymxr_played"])})
    workspace = WORK + 0x100
    assert m.call("init", a0=FILE, a1=workspace) == 0, "init rejected the tune"
    # The first read of the frame is that of the fine period of tone A, into
    # d1. It is through a1, or an immediate if the column is constant
    # (ymxr_col). Init writes the read of the same column in the steps of copy
    # from frame in the same way.
    same = CODE + symbols["k_0"]
    regs = symbols["ymxr_regs"]
    assert code[regs:regs + 2] == b"\x12\x29", "the frame's first read is not move.b d16(a1),d1"
    assert bytes(m.mu.mem_read(same, 2)) in (b"\x12\x29", b"\x12\x3c"), \
        "the read of R0 in copy from frame's register steps is not the frame's"
    m.mu.mem_write(CODE + regs, bytes(m.mu.mem_read(same, 4)))
    out = []
    for _ in range(frames):
        cycles._settle(None)
        before = cycles.spent["registers"]
        assert m.call("play", a0=workspace) == 0, "the play call ended the tune"
        cycles._settle(None)
        out.append(cycles.spent["registers"] - before)
    return out


def synced_read(general):
    """Compares the section on a tick of a sync target in performance.md with
    the ticks of that handler in the kit, on the normal player. A row, the
    end of a pass and copy from frame are each checked at sync lengths 1, 8
    and 16. Each step of the length adds a pad of 64 cycles
    (68k/player/ticks.S, TICKW)."""
    text = read_doc()
    if "\n## A tick of a target of a sync\n" not in text:
        return ["performance.md has no section on a tick of a target of a sync"]
    section = text[text.index("\n## A tick of a target of a sync\n") + 1:]
    section = section[:section.index("\n## ")] if "\n## " in section else section
    stale = []
    for row, kind in (("a row written, the places stepped", "synced on"),
                      ("the end, the places to row `RR`", "synced loop"),
                      ("copy from frame", "synced copy loop")):
        m = re.search(r"^\| %s \| ([\d,]+) \| ([\d,]+) \| ([\d,]+) \|$" % re.escape(row),
                      section, re.M)
        spent = general.get(kind, set())
        if not spent:
            stale.append("the kit runs no tick of a target of a sync as %s" % kind)
            continue
        least = min(spent)
        want = (least, least + 7 * 64, least + 15 * 64)
        missing = [w for w in want[1:] if w not in spent]
        if missing:
            stale.append("the kit runs %s at %s cycles, without %s" % (
                kind, sorted(spent), missing))
        if not m:
            stale.append("performance.md's section on a tick of a target of a sync has no"
                         " row \"%s\"" % row)
        elif tuple(int(x.replace(",", "")) for x in m.groups()) != want:
            stale.append("performance.md reads %s for %s of a target of a sync, and the rig"
                         " counts %s" % (m.groups(), row, want))
    return stale


def start_read(symbols):
    """Compares the section on a sync at a start in performance.md with the
    starts on a sync target in the kit (START_COSTS), on the normal player
    (68k/player/sync.S, ymxr_ssel). One table has a start of a source with
    rows and one of copy from frame, on Timer A or B at sync lengths 1, 8
    and 16, without the read of the voice's row, as the lowest number of
    all cores. The other table has the waits from the write of the select
    to write 1, the read, Timers C and D, the reset of the place, and a
    select that the routine leaves to the caller."""
    text = read_doc()
    if "\n## A sync at a start\n" not in text:
        return ["performance.md has no section on a sync at a start"]
    section = text[text.index("\n## A sync at a start\n") + 1:]
    section = section[:section.index("\n## ")] if "\n## " in section else section
    starts = START_COSTS["starts"]
    stale = []

    def least(kind, n, reset, effects, lookup=None):
        spent = [c for (k, at, r, e, lk), cs in starts.items() for c in cs
                 if k == kind and at == n and r == reset and e in effects
                 and (lookup is None or lk == lookup)]
        return min(spent) if spent else None
    for row, kind in (("a source's rows", "rows"), ("copy from frame", "copy")):
        want = tuple(least(kind, n, False, (0, 2)) for n in (1, 8, 16))
        if None in want:
            stale.append("the kit makes no sync at a start of %s on Timer A or B at a sync"
                         " length of %s" % (kind, " or ".join(
                             str(n) for n, w in zip((1, 8, 16), want) if w is None)))
            continue
        if (want[1] - want[0], want[2] - want[0]) != (7 * 64, 15 * 64):
            stale.append("a sync at a start of %s is %s cycles at 1, 8 and 16, not a pad of"
                         " 64 cycles a step of the sync length apart" % (kind, want))
        m = re.search(r"^\| %s \| ([\d,]+) \| ([\d,]+) \| ([\d,]+) \|$" % re.escape(row),
                      section, re.M)
        if not m or tuple(int(x.replace(",", "")) for x in m.groups()) != want:
            stale.append("performance.md reads %s for a sync at a start of %s, and the rig"
                         " counts %s" % (m and m.groups(), row, want))

    def apart(effects, reset, lookup):
        # For each start, its cycles minus the lowest ones on Timer A or B
        # with the same source and sync length, and for a reset of the place
        # also on the same core.
        out = set()
        for (k, n, r, e, lk), cs in starts.items():
            base = least(k, n, False, (0, 2), lk if reset else None)
            if e in effects and r == reset and (lookup is None or lk == lookup) and base:
                out.update(c - base for c in cs)
        return out
    parts = {"read": START_COSTS["read"], "C": apart((3,), False, None),
             "D": apart((1,), False, None), "reset": apart((0, 2), True, False),
             "reset map": apart((0, 2), True, True), "other": START_COSTS["other"],
             "counts": START_COSTS["counts"]}
    empty = [name for name, values in parts.items() if not values]
    if empty:
        return stale + ["the kit makes no sync at a start that reads %s" % ", ".join(empty)]
    for header, keys in (("Start overhead", ("read", "C", "D", "reset", "reset map")),
                         ("Caller sets select", ("other", "counts"))):
        expected = tuple(span(parts[key]) for key in keys)
        if header == "Start overhead":
            expected = (str(equate("SSTART_CYCLES", symbols)),) + expected
        if doc_row(section, header, "Cycles") != expected:
            stale.append("%s differs from %s" % (header, expected))
    return stale


def copy_read(code, symbols, cycles_of):
    """Compares the section on copy from frame in performance.md with the rig.
    The tunes are those of copy_cases, on the normal player with the
    lookup, and with the deferred start for a tune that needs it. It
    checks:

    - each tick, by the columns of its handler, against the counted handler
      with a cut
    - the register steps of each frame against those of the ordinary frame
      for the same rows (frame_registers), separately for frames that read
      the records again and those that keep the mask, and the stubs that
      mark a row
    - a start in a frame, by the columns of its target
    - the most expensive call of each tune, complete and as R4.5 counts it"""
    text = read_doc()
    if "\n## Copy from frame\n" not in text:
        return ["performance.md has no section on copy from frame"]
    section = text[text.index("\n## Copy from frame\n") + 1:]
    if "\n## " in section:
        section = section[:section.index("\n## ")]
    stale = []
    ticked, starts, played = {}, {}, []
    steps, reread, kept, marks, aims, wrong = set(), {}, {}, set(), set(), []

    def one(case, work):
        spans = []
        result = check(case[1], code, symbols, CyclesOn(cycles_of), spans=spans)
        return result, spans, frame_registers(case[1], code, symbols, cycles_of,
                                              len(result[5][10]))
    cases = copy_cases()
    for (title, _), (result, spans, plain) in zip(cases, in_parts(
            one, cases, tempfile.mkdtemp(prefix="ymxr68"))):
        defers = needs(result[5][5])[0]
        for kind, spent in result[3].items():
            if kind.startswith("copy "):
                ticked.setdefault(kind, set()).update(spent)
        copied = result[5][10]
        for f, ((whole, read, kinds, test, marked, calls, pending, aim), own) in enumerate(
                zip(copied, plain)):
            steps.add(whole - test - read - own)
            aims.add(aim)
            if read:
                reread.setdefault(defers, set()).add(test + read)
            else:
                kept.setdefault(defers, set()).add(test)
            if calls:
                marks.add(marked / calls)
            # the records must be read again after a row that marks the frame
            # and while a start is armed, and only then
            if bool(read) != bool(calls or pending):
                wrong.append((title, f, read, calls, pending))
        # each start of copy from frame in a frame, from _now to the rate, by
        # the number of the frame
        begun = {}
        for f, i, label, n in spans:
            kind = copied[f][2][i]
            if label == "now" and kind and not kind.startswith("pending"):
                starts.setdefault((defers, kind), set()).add(n)
                begun[f] = begun.get(f, 0) + 1
        cost = result[2]
        apart = [c - spent["routine"] - spent["cut routine"] - spent["copy routine"]
                 for c, (_, spent, _) in zip(cost, result[5][8])]
        f = cost.index(max(cost))
        played.append((title, defers, max(cost), max(apart), f, begun.get(f, 0)))
    if wrong:
        stale.append("the frame reads the effects' records again on frames other than those a"
                     " row marks or an armed start: %s" % wrong[:4])

    # each tick, by the columns of its handler, and the same path with a cut
    cut = text[text.index("\n## A cut\n"):] if "\n## A cut\n" in text else ""
    alike = True
    for row, kind, under in COPY_TICKS:
        m = re.search(r"^\| %s \| (\d+) \|$" % re.escape(row), section, re.M)
        counted = ticked.get("copy %s" % kind, set())
        if not m or not near(int(m.group(1)), counted):
            stale.append("performance.md reads the tick of copy from frame on %s as %s, and the"
                         " rig counts %s" % (row, m and m.group(1), sorted(counted)))
        if under:
            there = re.search(r"^\| %s \| \d+ \| (\d+) \|$" % re.escape(under), cut, re.M)
            alike = alike and bool(there) and near(int(there.group(1)), counted)
    mapped = numbers(cut, "Tick cost", "Mapped column")[1]
    alike = alike and near(mapped, ticked.get("copy mapped 1 loop", set()))
    if not alike:
        stale.append("a tick of copy from frame costs %s, and a tick of the counted handler at"
                     " the end of a pass under a cut is another figure" % (
                         {kind: sorted(spent) for kind, spent in ticked.items()}))
    left = sorted(kind for kind in ticked if not kind.endswith(HIGHEST)
                  and not kind.endswith((" loop", " switch", " move")))
    if left:
        stale.append("a tick of copy from frame runs another path than the end of a pass or"
                     " the handler of copy from frame: %s"
                     % left)

    # The register steps of a frame against those of the ordinary frame for
    # the same rows, with the records read again or the mask kept, and the
    # stubs that mark a row.
    compare_row(stale, section, "Frame operation", "Extra register work", span(steps))
    compare_row(stale, section, "Frame operation", "Test handler and set vector", span(aims))
    compare_row(stale, section, "Frame operation", "Mark row and restore vector",
                span({round(n) for n in marks} or {0}))
    for label, counts in (("Read records", reread), ("Reuse mask", kept)):
        compare_row(stale, section, "Frame mask", label,
                    span(counts.get(False, {0})), span(counts.get(True, {0})))

    # a start in a frame, by the columns of the target, on both players
    for columns, kind in (("one", "1"), ("two", "2"), ("three", "3")):
        m = re.search(r"^\| %s \| ([^|]+?) \| ([^|]+?) \|$" % columns, section, re.M)
        counted = tuple(span(starts.get((defers, kind), {0}), "") for defers in (False, True))
        if not m or not near(m.groups(), counted):
            stale.append("performance.md reads a start of copy from frame on %s as %s, and the"
                         " rig counts %s" % (columns, m and m.groups(), counted))
    compare_row(stale, section, "Mapped start", "One column",
                span(starts.get((True, "mapped 1"), {0})))
    others = sorted(key for key in starts
                    if key[1] not in ("1", "2", "3") and key != (True, "mapped 1"))
    if others:
        stale.append("the table of a start of copy from frame has no row of %s" % others)

    # the most expensive call of each tune, complete and as R4.5 counts it
    budget = numbers(read_doc("requirements"), "Call limit", "R4.5")[0]
    table = section[section.index("| tune | the costliest call |"):] \
        if "| tune | the costliest call |" in section else ""
    table = table[:table.index("\n\n")] if "\n\n" in table else table
    rows = re.findall(r"^\| ([^|]+?) \| (\d+) \| (\d+) \|$", table, re.M)
    if [title for title, _, _ in rows] != [one[0] for one in played]:
        stale.append("performance.md's costliest calls of copy from frame are of %s, and the"
                     " rig plays %s" % ([title for title, _, _ in rows], [one[0] for one in played]))
    for title, _, whole, apart, _, _ in played:
        row = next((tuple(int(x) for x in got[1:]) for got in rows if got[0] == title), None)
        if not near(row, (whole, apart)):
            stale.append("performance.md reads the costliest call of %s as %s, and the rig"
                         " counts %s" % (title, row, (whole, apart)))
    within = max(one[3] for one in played)
    past = [one for one in played if one[2] > budget]
    begun = {one[5] for one in past}
    if within > budget or any(one[4] != 0 for one in past):
        stale.append("copy from frame exceeds budget outside first-row starts")
    compare_row(stale, section, "Copy sample", "First rows", len(played),
                sum(bool(one[1]) for one in played), len(past),
                " or ".join(map(str, sorted(begun))), cycles=())
    return stale


def decoder_of(file, bound, tune, dtx):
    """Where the decoder of ST4 is in the image of a bound tune, and where its
    two parse heads are.

    The image is the output of DTX's packager. DTX's rig assembles the same
    template to get its labels. ST4_resume is the first byte of the
    decoder, and ST4_init is the byte after its last one, so the pc tells
    whether a cycle is in the decoder. Each entry to one of the two heads
    is an operation: a new offset or a run of literals.
    """
    image, labels = dtx.package(file[long_at(file, 12):])
    at = FILE + tune.image_at
    # The packager gets the end of the tune file, which includes the sources,
    # and the binder packages the table separately. So only the part with the
    # reader is compared. In version 10 this ends at the transformation block,
    # and otherwise at the end of the bound file (BINARIES.md 1.2).
    have = bound[tune.image_at:tune.image_end]
    over = min(len(image), len(have))
    assert image[:over] == have[:over], \
        "the packager's image is not the image the binder wrote"
    return ((at + labels["ST4_resume"], at + labels["ST4_init"]),
            (at + labels["new_offset"], at + labels["begin_literals"]))


def parts_of(every):
    """The numbers on refills in performance.md, for the frames of a run. Each
    frame is (cycles outside the decoder, cycles in it, operations parsed).
    A turn after the last slot does not run a decoder (DTX, abi.md 4). Its
    cycles are those of an idle turn, and the numbers on refills are from
    the other frames.

    A refill that does not parse an operation copies within a match, and
    this has a few different costs. `idles` counts each of them, and `idle`
    is the lowest one that at least a twentieth of those refills have. A
    refill that ends at the end of the ring moves the pointer back by N.
    `outsides` therefore lists the costs outside the decoder that at least
    a twentieth of the refills have."""
    turns = Counter(out for out, dec, _ in every if dec == 0)
    rows = [row for row in every if row[1]] or every
    idles = Counter(dec for _, dec, ops in rows if ops == 0)
    common = sorted(c for c, n in idles.items() if 20 * n >= sum(idles.values()))
    outs = Counter(out for out, _, _ in rows)
    heaviest = max(rows, key=lambda row: row[1])
    # A linear fit of the cycles in the decoder on the number of operations,
    # over all refills. Its slope is the cost to parse one operation. If all
    # refills of a tune parse the same number, there is no slope.
    mean_o = sum(ops for _, _, ops in rows) / len(rows)
    mean_d = sum(dec for _, dec, _ in rows) / len(rows)
    var = sum((ops - mean_o) ** 2 for _, _, ops in rows)
    cov = sum((ops - mean_o) * (dec - mean_d) for _, dec, ops in rows)
    return {"frames": len(rows),
            "turn": turns.most_common(1)[0][0] if turns else None,
            "outside": min(outs),
            "outsides": sorted(c for c, n in outs.items() if 20 * n >= len(rows)),
            "idle": common[0] if common else None, "idles": idles,
            "heaviest": heaviest[1], "operations": heaviest[2],
            "slope": cov / var if var else None}


def refill(ym, code, symbols, dtx, unit):
    """The parts of the advance over all frames of a tune that is converted
    with another unit. check has them for the unit that the converter
    chooses."""
    kept = os.environ.get("YMXR_FLAGS")
    os.environ["YMXR_FLAGS"] = (kept + " " + unit) if kept else unit
    work = tempfile.mkdtemp()
    try:
        file, report = convert(ym, work)
    finally:
        if kept is None:
            del os.environ["YMXR_FLAGS"]
        else:
            os.environ["YMXR_FLAGS"] = kept
    bound = bind(file, work)
    assert bound is not None, "the binder rejected the tune"
    tune = Tune(bound, work)
    cycles = CyclesOn(dtx)
    m = Machine(code, symbols, bound)
    end = FILE + (long_at(bound, 20) if bound[9] else len(bound))
    cycles.attach(m, (FILE + tune.image_at, end),
                  *decoder_of(file, bound, tune, dtx))
    workspace = WORK + 0x100
    assert m.call("init", a0=FILE, a1=workspace) == 0, "init rejected the tune"
    once = tune.RR == tune.R
    frames = tune.R + 1 if once else min(tune.R + tune.R - tune.RR, 4 * tune.R)
    if MOST_FRAMES and frames > MOST_FRAMES:
        frames = MOST_FRAMES
    rows = []
    for f in range(frames):
        cycles._settle(None)
        was = (cycles.image, cycles.decoder, sum(cycles.hits.values()))
        d0 = m.call("play", a0=workspace)
        cycles._settle(None)
        if d0 != 0:
            break                       # the tune has ended (SPEC.md 4.6)
        rows.append((cycles.image - was[0] - (cycles.decoder - was[1]),
                     cycles.decoder - was[1],
                     sum(cycles.hits.values()) - was[2]))
    return parts_of(rows)


def refills(parts, tunes, code, symbols, dtx, whole=True):
    """Compares performance.md with the parts of a refill that a run has
    measured, with one entry in parts for each tune (check).

    The numbers in the document are for the eleven fixtures, so what it
    says about all of them can only be checked on a run of all of them.
    `whole` is set for such a run.
    """
    text = read_doc()
    stale = []

    def refill_cost(label, values):
        if len(values) != 1:
            stale.append("inconsistent %s costs %s" % (label, values))
        else:
            compare_row(stale, text, "Refill work", label, values[0])
    if whole:
        # A run that is shorter than a period refills each slot once after the
        # seed, so its lowest cost is left out here. The period is that of the
        # tune (refill_parts): 30 turns for 30 columns, and 34 for 34.
        full = {stem: one for stem, one in parts.items() if one["frames"] >= one["period"]}
        replayed = sorted({one["outside"] for one in full.values() if one["replayed"]})
        fitting = sorted({one["outside"] for one in full.values() if not one["replayed"]})
        refill_cost("Refill outside decoder", replayed)
        refill_cost("Loop fits ring", fitting)
        fits = {stem for stem, one in parts.items() if not one["replayed"]}
        if fits != {row[0] for row in table_rows(text, "Loop in ring")}:
            stale.append("loops fitting the ring differ from %s" % sorted(fits))
        for stem in fits:
            compare_row(stale, text, "Loop in ring", stem, parts[stem]["loop"], cycles=())
        steps = sorted({one["outsides"][1] - one["outsides"][0]
                        for one in full.values() if len(one["outsides"]) > 1})
        refill_cost("Ring end surcharge", steps)
        for stem, one in parts.items():
            if stem not in full:
                compare_row(stale, text, "Short run", stem, one["frames"], one["outside"], cycles=(1,))
        lives = [one["live"] for one in parts.values()]
        compare_row(stale, text, "Across tunes", "Live columns", min(lives), max(lives), cycles=())
        refill_cost("Idle turn", sorted({one["turn"] for one in parts.values() if one["turn"]}))
        # the three costs of a refill that does not parse an operation, for
        # all fixtures together
        idles = Counter()
        for one in parts.values():
            idles.update(one["idles"])
        three = sorted(c for c, _ in idles.most_common(3))
        at_one = refill(tunes[0], code, symbols, dtx, "-k1")["idle"]
        for label, value, delta in (
                ("After ring start", three[0], "Baseline"),
                ("Before ring start", three[1], three[1] - three[0]),
                ("Across ring start", three[2], three[2] - three[0]),
                ("Unit 1", at_one, "-")):
            compare_row(stale, text, "Copy source", label, value, delta)
        slopes = sorted((one["slope"], stem) for stem, one in parts.items()
                        if one["slope"])
        compare_row(stale, text, "Refill work", "Short operation (approx.)",
                    "%d to %d" % (round(slopes[0][0] / 10) * 10, round(slopes[-1][0] / 10) * 10))
        compare_row(stale, text, "Across tunes", "Slope (cycles per operation)",
                    round(slopes[0][0]), round(slopes[-1][0]))
        if doc_row(text, "Across tunes", "Tune at slope limit") != (slopes[0][1], slopes[-1][1]):
            stale.append("unexpected tunes at the slope limits")
        ends = sorted((one["heaviest"] - one["idle"]) / one["operations"]
                      for one in parts.values() if one["operations"] >= 10)
        compare_row(stale, text, "Across tunes", "Endpoint estimate", int(ends[0]), int(ends[-1]))
    one = parts.get("Turrican - world 4-3")
    if one:
        if numbers(text, "Measure", "Live turns")[1] != one["live"]:
            stale.append("live turns on Turrican - world 4-3")
        compare_row(stale, text, "Copy source", "After ring start", one["idle"], "Baseline")
        extra = one["heaviest"] - one["idle"]
        compare_row(stale, text, "Decoder", "Turrican - world 4-3",
                    one["heaviest"], extra, one["operations"], int(extra / one["operations"]), cycles=(0, 1, 3))
    return stale


def under_hatari(work, name, vbls, trace_kinds="psg_write,video_vbl"):
    """Runs a program under Hatari for this number of VBLs. Returns the writes
    to the chip in order, each with the number of its VBL, the register,
    the value, the address of the instruction and the cycle of the run at
    which it comes, and also the address at which the SNDH file was loaded."""
    trace = os.path.join(work, name + ".trace")
    r = spawned([HATARI, "--tos", TOS, "--machine", "st", "--cpuclock", "8",
                        "--cpu-exact", "on", "--compatible", "on", "--memsize", "4",
                        *HATARI_FLAGS,
                        "--sound", "off", "--conout", "2", "--fast-forward", "on",
                        "--disable-video", "1", "--run-vbls", str(vbls),
                        "--log-level", "fatal", "--trace", trace_kinds,
                        "--trace-file", trace, name], cwd=work, env=HATARI_ENV,
                       stdin=subprocess.DEVNULL, capture_output=True, timeout=900)
    said = re.search(BANNER, r.stdout.decode(errors="replace"))
    assert said, "%s printed no address: %s" % (
        name, r.stdout.decode(errors="replace")[-300:])
    at = int(said.group(1), 16)
    writes = []
    frame = 0
    # The cycle of the run at which the video frame began. This counts the
    # video frames and not the VBL exceptions: a handler of a higher level
    # delays the exception of a frame, and at level 7 a frame has none.
    began = 0

    def run_cycle(video_cyc):
        """The cycle of the run for a cycle of the video frame. Before
        VBL_AT the trace does not have the line of the new frame yet."""
        return began + video_cyc + (VIDEO_FRAME if video_cyc < VBL_AT else 0)

    for line in open(trace, errors="replace"):
        if VBLV.match(line):
            began += VIDEO_FRAME
            continue
        if VBLA.match(line):
            frame += 1
            continue
        w = WRITE.search(line)
        if w and int(w.group(3), 16) < ROM:
            writes.append((frame, int(w.group(1), 16), int(w.group(2), 16),
                           int(w.group(3), 16),
                           run_cycle(int(CYCLE.search(line).group(1)))))
            continue
        w = MFPW.search(line)
        if w and int(w.group(4), 16) < ROM:
            # The step of an effect writes its timer before the chip writes of
            # the row. So a run with mfp_write in its trace shows where the
            # code of the frame begins.
            writes.append((frame, 0xFF000000 | int(w.group(1), 16),
                           int(w.group(2), 16), int(w.group(4), 16),
                           run_cycle(int(w.group(3)))))
    return writes, at


def mixed_clock():
    """Checks an SNDH file with a subtune at 50 Hz and one at 60 Hz: first its
    entries with the clock of a host, then the program from it under
    Hatari. Then a program with subtunes at 124, 50, 88 and 60 Hz, of which
    the first and the last have an effect on Timer C, so that their rows come
    from Timer D (BINARIES.md 4.15)."""
    with tempfile.TemporaryDirectory(prefix="ymxr-mixed") as work:
        def tool(name, *args, data=None):
            run = spawned([os.path.join(ROOT, "bin", name), "-silent", *args],
                                 input=data, capture_output=True)
            assert run.returncode == 0, run.stderr.decode()
            return run.stdout

        fixture = os.path.join(ROOT, "doc", "conformance", "tunes", "plays-once.ymxr")
        with open(fixture, "rb") as f:
            first = f.read()
        second = bytearray(first)
        struct.pack_into(">H", second, 6, 60)
        path = os.path.join(work, "sixty.ymxr")
        with open(path, "wb") as f:
            f.write(second)
        packed = tool("ymxr-multi", fixture, path)
        sndh = tool("ymxr-sndh", "-carried", data=packed)
        assert b"TC300\0" in sndh[:sndh.index(b"HDNS")]
        code, symbols = assemble("YMXR_sndh.S")
        core = sndh.index(b"YMXS", sndh.index(b"HDNS")) - 12
        assert sndh[core:core + 28] == code[:28]
        # the volume of voice A, which each of the four rows sets
        volume, rows = 8, [15, 12, 13, 15]

        machine = Machine(sndh, {}, b"")
        for number, interval in ((1, 6), (2, 5), (1, 6)):
            machine.call("core-init", d0=number)
            for tick in range(1, interval * len(rows) + 1):
                machine.call("core-play")
                wrote = [value for reg, value in masked(machine.psg) if reg == volume]
                expect = [rows[tick // interval - 1]] if tick % interval == 0 else []
                assert wrote == expect, "subtune %d, callback %d: %s" % (number, tick, wrote)
        machine.call("core-exit")

        def in_program(name, *args):
            with open(os.path.join(work, name), "wb") as f:
                f.write(tool("ymxr-prg", *args, data=sndh))
            writes, loaded = under_hatari(work, name, 500)
            frame = (loaded + core + symbols["ymxr_frame"],
                     loaded + core + symbols["ymxr_reads"])
            return [(value & FITS[reg], cycle) for _, reg, value, pc, cycle in writes
                    if reg == volume and frame[0] <= pc < frame[1]]

        played = in_program("MIXED.PRG", "-r8")
        assert [value for value, _ in played] == rows * 2, played
        for rate, at in ((50, 0), (60, 4)):
            # without the first row, because the program writes the playing
            # line on the console when a subtune starts
            cycles = [cycle for _, cycle in played[at + 1:at + 4]]
            gaps = [right - left for left, right in zip(cycles, cycles[1:])]
            assert all(abs(gap - CPU_CLOCK / rate) < CPU_CLOCK / rate * 0.02 for gap in gaps), \
                "%d Hz has these row gaps: %s" % (rate, gaps)
        for most in (3, 5):
            limited = in_program("LIMIT.PRG", "-r%d" % most)
            assert [value for value, _ in limited] == (rows * 2)[:most], limited

        values, sets = list(range(64, 104)), ((124, "C"), (50, ""), (88, "D"), (60, "AC"))
        tunes = [small_tune("%d Hz" % rate, rate, None, values, timers) for rate, timers in sets]
        with open(os.path.join(work, "FOUR.PRG"), "wb") as f:
            f.write(tool("ymxs-to-prg", "-carried", "-r%d" % (len(sets) * len(values)),
                         data=json.dumps(dict(format="ymxs", version=7, tunes=tunes)).encode()))
        writes, _ = under_hatari(work, "FOUR.PRG", 500)
        played = [(value, cycle) for _, reg, value, _, cycle in writes if reg == 0 and value]
        assert [value for value, _ in played] == values * len(sets), played
        for i, (rate, timers) in enumerate(sets):
            cycles = [cycle for _, cycle in played[i * len(values):(i + 1) * len(values)]][1:]
            gaps = [right - left for left, right in zip(cycles, cycles[1:])]
            assert all(abs(gap - CPU_CLOCK / rate) < CPU_CLOCK / rate * 0.02 for gap in gaps), \
                "%d Hz with effects on %r has these row gaps: %s" % (rate, timers, gaps)
    return ("mixed subtunes at 50 and 60 Hz, under an SNDH host and on Timer C under Hatari, and"
            " at 124, 50, 88 and 60 Hz on Timers C and D")


def clocks(ym, code, symbols):
    """Compares the two clocks of the stub on one SNDH file (BINARIES.md 4.3,
    4.7). The program plays from Timer C, which is in the clock tag of the
    file, and with -vbl from the VBL. The code of the frame must write the
    same rows in both, one row in each frame.

    The handler of an effect writes the chip from its timer, which has a
    separate period, so its writes come at other places between the rows
    with the other clock. These are counted, but not compared."""
    work = tempfile.mkdtemp()
    file, report = convert(ym, work)
    bound = bind(file, work)
    assert bound is not None, "the binder rejected the tune"
    rate = Tune(bound, work).rate
    assert rate == 50, "-stub requires tunes at 50 Hz, and this one plays at %d" % rate
    r = spawned([os.path.join(ROOT, "bin", "ymxr-sndh"), "-silent", "-carried",
                        "-t" + os.path.basename(ym)] + ([] if PCREL else ["-abs"]),
                       input=file, capture_output=True)
    assert r.returncode == 0, r.stderr.decode()
    sndh_bytes = r.stdout
    tags = sndh_bytes[12:sndh_bytes.find(b"HDNS")]
    assert b"TC" in tags, "the file names Timer C: " + repr(tags)
    played = {}
    for name, asked in (("TIMERC.PRG", False), ("VBL.PRG", True)):
        r = spawned([os.path.join(ROOT, "bin", "ymxr-prg"), "-silent",
                            "-r%d" % STUB_CLOCKS] + (["-vbl"] if asked else []),
                           input=sndh_bytes, capture_output=True)
        assert r.returncode == 0, r.stderr.decode()
        open(os.path.join(work, name), "wb").write(r.stdout)
        flags = r.stdout[28 + 12] << 8 | r.stdout[28 + 13]
        # bit 6, for the details, is set in every program that the tool makes
        assert flags == 64 + (2 if asked else 0), "%s reads flags %d" % (name, flags)
        writes, at = under_hatari(work, name, STUB_CLOCKS + 400)
        core = sndh_bytes.find(b"YMXS") - 12
        assert core >= 12, "the core is not in the SNDH file"
        assert sndh_bytes[core:core + 28] == code[:28] \
            and sndh_bytes[core + 36:core + len(code)] == code[36:], \
            "the core in the file is not the one assembled, its two patched longs aside"
        base = at + core
        frame = (base + symbols["ymxr_frame"], base + symbols["ymxr_reads"])
        played[name] = [(f, reg, value, frame[0] <= pc < frame[1], cycle)
                        for f, reg, value, pc, cycle in writes]
    timer, vbl = played["TIMERC.PRG"], played["VBL.PRG"]
    rows = [[(reg, value) for _, reg, value, row, _ in w if row] for w in (timer, vbl)]
    assert rows[0] == rows[1], \
        "the two clocks played %d writes of a row and %d, or wrote different values" % (
            len(rows[0]), len(rows[1]))
    assert rows[0], "the frame procedure wrote no register"
    spans = []
    for w in (timer, vbl):
        of = [f for f, _, _, row, _ in w if row]
        spans.append(of[-1] - of[0])
    # A row without columns that are set leaves all registers, and the last
    # rows of a tune can be like that, so the time from the first to the last
    # write can be shorter than the rows played. With both clocks these writes
    # must last the same number of frames, because each plays one row a frame,
    # except for the phase of the first row and the last.
    assert abs(spans[0] - spans[1]) <= 2 and max(spans) <= STUB_CLOCKS + 1, \
        "%d rows took %d frames from Timer C and %d from the VBL" % (
            STUB_CLOCKS, spans[0], spans[1])
    ticked = len(timer) - len(rows[0])
    return len(rows[0]), ticked, spans[0], spans[1], evenness(ym, work, code, symbols)


def evenness(ym, work, code, symbols):
    """Checks on Hatari's MFP the timer that the tool sets for a rate that
    does not divide the 200 Hz clock of the operating system (BINARIES.md
    4.10). The same tune is played at 60 Hz, with divisor 64 and count 160,
    which is 240 ticks a second.

    The handler of the stub clears its in-service bit on every tick, so the
    time between these writes is the period of the timer. While a row
    plays, at level 5, a tick can be late, and the next one is then early,
    so the mean over the run is used. Returns the mean time of a tick in
    milliseconds. This is 4.167 for 240 ticks a second. With the 200 ticks
    of the clock that was used before, it would be 5.000."""
    file, report = convert(ym, work)
    at = bytearray(file)
    at[6], at[7] = 0, 60                # the frame rate, a word at 6
    r = spawned([os.path.join(ROOT, "bin", "ymxr-sndh"), "-silent", "-tSixty"]
                       + ([] if PCREL else ["-abs"]), input=bytes(at), capture_output=True)
    assert r.returncode == 0, r.stderr.decode()
    r = spawned([os.path.join(ROOT, "bin", "ymxr-prg"), "-silent",
                        "-r%d" % STUB_CLOCKS], input=r.stdout, capture_output=True)
    assert r.returncode == 0, r.stderr.decode()
    prg = r.stdout
    ticks = prg[28 + 28] << 8 | prg[28 + 29]
    assert ticks == 240, "the tool armed %d ticks a second for 60 Hz" % ticks
    sndh_at = 28
    while prg[sndh_at + 12:sndh_at + 16] != b"SNDH":
        sndh_at += 2
    open(os.path.join(work, "SIXTY.PRG"), "wb").write(prg)
    writes, loaded = under_hatari(work, "SIXTY.PRG", STUB_CLOCKS + 400,
                                  "psg_write,mfp_write,video_vbl")
    stub = (loaded - (sndh_at - 28), loaded)
    # ISRB, in which the handler of the stub clears bit 5 when it begins
    of = [cycle for _, reg, _, pc, cycle in writes
          if reg == 0xFFFFFA11 and stub[0] <= pc < stub[1]]
    assert len(of) > 100, "the stub's handler wrote its in-service bit %d times" % len(of)
    mean = (of[-1] - of[0]) / (len(of) - 1) / CPU_CLOCK * 1000
    assert abs(mean - 1000.0 / ticks) <= 0.02, \
        "the timer ticked every %.3f ms, and %d ticks a second is %.3f" % (
            mean, ticks, 1000.0 / ticks)
    return mean


class Program:
    """Runs a complete exported program (BINARIES.md 4) on an emulated 68000,
    with the parts of TOS that it calls: Getrez, Supexec, Cconws, Crawcin,
    Pterm0, Kbdvbase with its keyboard routine, Bconstat, Bconin and
    Bconout.

    The VBL interrupts the program at the rate of the display, which is one
    of DISPLAYS or LOW. Each of the four timers interrupts it if the
    registers of the MFP show that it runs. This is in the MFP's order of
    priority, and only if its in-service bit and those of the timers above
    it are clear. While bit 3 of the vector register is clear, the MFP ends
    each interrupt itself, and no in-service bit is ever set.

    A byte from the keyboard waits in its ACIA until TOS's routine reads
    it. A key that is pressed is then down and goes to the buffer of the
    BIOS, a key that is released is up, and the bytes of a report are
    skipped.

    Time is counted in instructions, so that a run is the same on every
    host. There are GAP instructions between two slots for interrupts, and
    SLOTS slots in a fiftieth of a second. The instructions of a handler
    are not counted.

    TOS writes a character to the screen whose address is in its variable
    at $44E: the character as one byte in the first line of pixels of the
    row, and its colour 80 bytes later. The screen that the video base
    shows can therefore be read from memory (screen). A character in the
    last column is an error, because a screen with auto-wrap moves the
    cursor after it, and so is a line feed on the last row, which scrolls.

    An interrupt saves the context of the CPU, and the rte of the handler
    restores it, because reading SR inside a translation block returns
    wrong condition codes (status). A handler that changes a register would
    not be seen that way, so the registers at the rte are compared with
    those at the interrupt."""

    BASE, SLOTS, GAP = 0x10000, 60, 50

    # TOS's table of keyboard vectors, the routine for its last one, which is
    # a trap for the model and an rts, and the byte for the key click. REPORTS
    # has for each first byte of a report, $F6 to $FF, how many bytes come
    # after it.
    VECTORS, IKBDSYS, CONTERM = 0x900, 0x940, 0x484
    REPORTS = [7, 5, 2, 2, 2, 2, 6, 2, 1, 1]

    # a display: the slots for each VBL, the result of Getrez, the resolution
    # of the shifter and the sync mode
    DISPLAYS = {"colour at 50 Hz": (60, 1, 1, 2), "colour at 60 Hz": (50, 1, 1, 0),
                "monochrome": (42, 2, 2, 2)}
    LOW = (60, 0, 0, 2)

    # the address of the screen with which TOS begins, its size and the bytes
    # of a row, the variable from which TOS reads its address, and the two
    # bytes of the video base
    SCREEN, SCREEN_BYTES, ROW, V_BAS_AD = 0xF8000, 32000, 1280, 0x44E
    VIDEO = 0xFFFF8201

    # the palette of TOS, and that of the program: the background, a label,
    # the playing line and the text (BINARIES.md 4.6)
    DESKTOP = [0x777, 0x700, 0x070, 0x770, 0x007, 0x707, 0x077, 0x555,
               0x333, 0x733, 0x373, 0x773, 0x337, 0x737, 0x377, 0x000]
    INKS = [0x000, 0x733, 0x070, 0x777]

    # The timers, with the highest priority first. Each has its vector, its
    # data and control registers, the shift of its prescaler, its enable
    # register and its bit. The pending, in-service and mask registers are 4,
    # 8 and 12 bytes after the enable register.
    TIMERS = {"A": (0x134, 0xFFFFFA1F, 0xFFFFFA19, 0, 0xFFFFFA07, 0x20),
              "B": (0x120, 0xFFFFFA21, 0xFFFFFA1B, 0, 0xFFFFFA07, 0x01),
              "C": (0x114, 0xFFFFFA23, 0xFFFFFA1D, 4, 0xFFFFFA09, 0x20),
              "D": (0x110, 0xFFFFFA25, 0xFFFFFA1D, 0, 0xFFFFFA09, 0x10)}

    # the vector register, its value under TOS, and that with the lean ticks
    VECTOR, SOFTWARE, AUTOMATIC = 0xFFFFFA17, 0x48, 0x40

    def __init__(self, prg, display="colour at 50 Hz", top=0xF0000):
        text, data, bss = struct.unpack(">III", prg[2:14])
        mu = self.mu = Uc(UC_ARCH_M68K, UC_MODE_BIG_ENDIAN)
        mu.ctl_set_cpu_model(UC_CPU_M68K_M68000)
        for at, size in ((0, 0x100000), (0xFFFF8000, 0x1000), (0xFFFFF000, 0x1000)):
            mu.mem_map(at, size)
        mu.mem_write(self.BASE, bytes(prg[28:28 + text + data]))
        # the basepage, and the stack with the address of the basepage after a
        # return address
        mu.mem_write(0x1000 + 16, struct.pack(">IIIII", self.BASE + text, data,
                                              self.BASE + text + data, bss, 0))
        mu.mem_write(top, struct.pack(">II", 0, 0x1000))
        mu.reg_write(UC_M68K_REG_SR, 0x2300)
        mu.reg_write(UC_M68K_REG_A7, top)
        # the memory in which the program may write a page
        self.free = (self.BASE + text + data + bss, top)
        mu.mem_write(self.V_BAS_AD, struct.pack(">I", self.SCREEN))
        mu.mem_write(self.VIDEO, bytes([self.SCREEN >> 16]))
        mu.mem_write(self.VIDEO + 2, bytes([self.SCREEN >> 8 & 0xFF]))
        mu.mem_write(PALETTE, struct.pack(">16H", *self.DESKTOP))
        self.cursor, self.pen, self.escape = [0, 0], 15, b""
        self.pc, self.raised, self.ended = self.BASE, False, False
        self.slot, self.vbl = 0, False
        self.vbls, self.getrez, resolution, sync = self.DISPLAYS.get(display, display)
        self.wide = 80 if self.getrez else 40
        mu.mem_write(0xFFFF8260, bytes([resolution]))
        mu.mem_write(0xFFFF820A, bytes([sync]))
        self.ticks = dict.fromkeys(self.TIMERS, 0.0)
        self.pending = {0xFFFFFA07: 0, 0xFFFFFA09: 0}
        self.service = {0xFFFFFA07: 0, 0xFFFFFA09: 0}
        self.served = dict.fromkeys(self.TIMERS, 0)
        # the values of the vector register at the ticks
        self.modes = set()
        mu.mem_write(self.VECTOR, bytes([self.SOFTWARE]))
        # the handlers of the host, each an rte, its masks and its two clocks
        for i, at in enumerate([0x70] + [timer[0] for timer in self.TIMERS.values()]):
            mu.mem_write(0x800 + 2 * i, b"\x4e\x73")
            mu.mem_write(at, struct.pack(">I", 0x800 + 2 * i))
        mu.mem_write(0xFFFFFA13, b"\x1e")
        mu.mem_write(0xFFFFFA15, b"\x70")
        mu.mem_write(0xFFFFFA1D, b"\x51")
        mu.mem_write(0xFFFFFA23, b"\xc0")
        mu.mem_write(0xFFFFFA25, b"\x02")
        mu.mem_write(self.VECTORS + 32, struct.pack(">I", self.IKBDSYS))
        mu.mem_write(self.IKBDSYS, b"\x4e\x4f\x4e\x75")
        mu.mem_write(self.CONTERM, b"\x07")
        self.said, self.keys, self.select, self.waited = "", [], 0, False
        # the keys that are down for TOS, those in the buffer of the BIOS, how
        # many bytes of a report are still to come, and whether a key made a
        # click
        self.down, self.buffer, self.report, self.clicked = set(), [], 0, False
        # for each handler that runs, the context and the registers at its
        # interrupt
        self.inside, self._status = [], mu.context_save()
        self.registers = Batch(mu, (UC_M68K_REG_D0, UC_M68K_REG_D1, UC_M68K_REG_D2,
                                    UC_M68K_REG_D3, UC_M68K_REG_D4, UC_M68K_REG_D5,
                                    UC_M68K_REG_D6, UC_M68K_REG_D7, UC_M68K_REG_A0,
                                    UC_M68K_REG_A1, UC_M68K_REG_A2, UC_M68K_REG_A3,
                                    UC_M68K_REG_A4, UC_M68K_REG_A5, UC_M68K_REG_A6))
        # each value above 0 that the program writes to R0, with its frame,
        # and the slot in which each of them came
        self.rows, self.slots = [], []
        mu.hook_add(UC_HOOK_INTR, self._raised)
        mu.hook_add(UC_HOOK_MEM_WRITE, self._psg, begin=PSG, end=PSG + 3)
        mu.hook_add(UC_HOOK_MEM_READ, self._acia, begin=0xFFFFFC00, end=0xFFFFFC02)
        mu.hook_add(UC_HOOK_MEM_WRITE, self._mfp, begin=0xFFFFFA0B, end=self.VECTOR)
        mu.hook_add(UC_HOOK_MEM_READ, self._service, begin=0xFFFFFA0F, end=0xFFFFFA12)

    @property
    def frame(self):
        return self.slot // self.SLOTS

    @property
    def machine(self):
        """What the program must restore at its end: the five vectors, the
        byte for the key click, the two of the video base, the palette, and
        the vector, enable, mask, control and data registers of the MFP."""
        read = lambda at, size: bytes(self.mu.mem_read(at, size))
        return [read(at, 4) for at in (0x70, 0x110, 0x114, 0x120, 0x134)] + [
            read(self.CONTERM, 1), read(self.VIDEO, 1), read(self.VIDEO + 2, 1),
            read(PALETTE, 32)] + [
            read(0xFFFFFA00 + at, 1)
            for at in (0x17, 0x07, 0x09, 0x13, 0x15, 0x19, 0x1B, 0x1D, 0x23, 0x25)]

    def _mfp(self, mu, access, address, size, value, data):
        """Handles a write to a pending or in-service register, in which a 0
        clears a bit, and to the vector register, in which a 0 in bit 3
        clears every bit in service."""
        for lane in range(size):
            at, byte = address + lane, value >> 8 * (size - 1 - lane) & 0xFF
            if at == self.VECTOR and not byte & 8:
                self.service = dict.fromkeys(self.service, 0)
            for bits, past in ((self.pending, 4), (self.service, 8)):
                if at - past in bits:
                    bits[at - past] &= byte

    def _service(self, mu, access, address, size, value, data):
        """A read of ISRA or ISRB returns the bits in service."""
        for enable, bits in self.service.items():
            mu.mem_write(enable + 8, bytes([bits]))

    def _raised(self, mu, number, data):
        self.raised = True
        mu.emu_stop()

    def _psg(self, mu, access, address, size, value, data):
        for lane in range(size):
            byte = value >> 8 * (size - 1 - lane) & 0xFF
            if address + lane == PSG:
                self.select = byte
            elif address + lane == PSG + 2 and self.select == 0 and byte:
                self.rows.append((self.frame, byte))
                self.slots.append(self.slot)

    def _acia(self, mu, access, address, size, value, data):
        if address == 0xFFFFFC00:
            mu.mem_write(address, bytes([2 | bool(self.keys)]))
        else:
            raise AssertionError("the program reads the keyboard's byte, which is TOS's to read")

    def _keyboard(self):
        """Does what the keyboard routine of TOS does: it reads the byte in
        the ACIA."""
        assert self.mu.reg_read(UC_M68K_REG_A5) == 0, "ikbdsys called with a5 other than 0"
        if not self.keys:
            return
        byte = self.keys.pop(0)
        if self.report:
            self.report -= 1
        elif byte >= 0xF6:
            self.report = self.REPORTS[byte - 0xF6]
        elif byte & 0x80:
            self.down.discard(byte & 0x7F)
        else:
            self.down.add(byte)
            self.buffer.append(byte)
            self.clicked |= bool(self.mu.mem_read(self.CONTERM, 1)[0] & 1)

    def _written(self, byte):
        """Handles a byte that is written to the screen of TOS: a character at
        the cursor, a carriage return, a line feed, or a byte of one of the
        VT52 escapes E, K, b and Y."""
        self.said += chr(byte)
        mu, base = self.mu, struct.unpack(">I", self.mu.mem_read(self.V_BAS_AD, 4))[0]
        assert base == self.SCREEN or self.free[0] <= base <= self.free[1] - 4096 \
            - self.SCREEN_BYTES and not base & 255, "TOS writes a screen at $%X" % base
        at = base + self.cursor[0] * self.ROW + self.cursor[1]
        if self.escape or byte == 27:
            self.escape += bytes([byte])
            kind, more = self.escape[1:2], self.escape[2:]
            if len(more) < {b"": 1, b"b": 1, b"Y": 2}.get(kind, 0):
                return
            if kind == b"E":
                mu.mem_write(base, bytes(self.SCREEN_BYTES))
                self.cursor = [0, 0]
            elif kind == b"K":
                mu.mem_write(at, bytes(self.wide - self.cursor[1]))
            elif kind == b"b":
                self.pen = more[0] & 15
            else:
                assert kind == b"Y", "the escape %s" % self.escape
                self.cursor = [more[0] - 32, more[1] - 32]
                assert 0 <= self.cursor[0] < 25 and 0 <= self.cursor[1] < self.wide, self.cursor
            self.escape = b""
        elif byte == 13:
            self.cursor[1] = 0
        elif byte == 10:
            self.cursor[0] += 1
            assert self.cursor[0] < 25, "the screen scrolls: %r" % self.said[-160:]
        else:
            assert byte >= 32, "the character %d" % byte
            assert self.cursor[1] < self.wide - 1, "row %d reaches the last column: %r" % (
                self.cursor[0], self.said[-160:])
            mu.mem_write(at, bytes([byte]))
            mu.mem_write(at + 80, bytes([self.pen]))
            self.cursor[1] += 1

    @property
    def inks(self):
        """The words in the palette with which the screen shows the background
        and TOS's text colours 1, 2 and 15. The colour numbers are cut to
        the planes of the resolution. High resolution has one plane, and
        bit 0 of the first word is its background."""
        words = struct.unpack(">16H", self.mu.mem_read(PALETTE, 32))
        if self.getrez == 2:
            return self.INKS if not words[0] & 1 else list(words[:1])
        return [words[pen & (15, 3)[self.getrez]] for pen in (0, 1, 2, 15)]

    def screen(self):
        """The rows of the screen that the video base shows, each as its text
        and the colours in it, in order and without those of spaces."""
        read = lambda at, size: bytes(self.mu.mem_read(at, size))
        base = read(self.VIDEO, 1)[0] << 16 | read(self.VIDEO + 2, 1)[0] << 8
        rows = []
        for row in range(25):
            text, pens = (read(base + row * self.ROW + past, self.wide) for past in (0, 80))
            text = text.replace(b"\0", b" ").decode("latin-1").rstrip()
            colours = [pen for char, pen in zip(text, pens) if char != " "]
            rows.append((text, [pen for i, pen in enumerate(colours)
                                if not i or colours[i - 1] != pen]))
        return rows

    def _push(self, kind, *values):
        sp = self.mu.reg_read(UC_M68K_REG_A7) - struct.calcsize(kind)
        self.mu.mem_write(sp, struct.pack(kind, *values))
        self.mu.reg_write(UC_M68K_REG_A7, sp)

    def _exception(self):
        """Does the trap or the rte at which the 68000 stopped."""
        mu, self.raised = self.mu, False
        sp = mu.reg_read(UC_M68K_REG_A7)
        at = struct.unpack(">H", mu.mem_read(self.pc, 2))[0]
        if at == 0x4E73:
            rte, self.pc = self.pc, struct.unpack(">I", mu.mem_read(sp + 2, 4))[0]
            left = self.registers.read()
            context, found = self.inside.pop()
            mu.context_restore(context)
            assert mu.reg_read(UC_M68K_REG_A7) == sp + 6, "an rte at another stack"
            assert left == found, "the handler with the rte at $%X changes a register: %s, and" \
                " %s at the interrupt" % (rte, ["%X" % v for v in left], ["%X" % v for v in found])
            return
        call, value = struct.unpack(">HI", mu.mem_read(sp, 6))
        self.pc += 2
        # a call to TOS keeps d3 to d7 and a3 to a6
        for register in (UC_M68K_REG_D1, UC_M68K_REG_D2, UC_M68K_REG_A0, UC_M68K_REG_A1,
                         UC_M68K_REG_A2):
            mu.reg_write(register, 0x5A5A5A5A)
        if at == 0x4E4F:
            self._keyboard()
            return
        mu.reg_write(UC_M68K_REG_D0, self.getrez)
        if (at, call) == (0x4E41, 9):
            text = bytes(mu.mem_read(value, 256))
            for byte in text[:text.index(0)]:
                self._written(byte)
        elif (at, call) == (0x4E41, 7):
            self.waited = True
        elif (at, call) == (0x4E41, 0):
            self.ended = True
        elif (at, call) == (0x4E4E, 38):
            self._push(">I", self.pc)
            self.pc = value
        elif (at, call) == (0x4E4E, 34):
            mu.reg_write(UC_M68K_REG_D0, self.VECTORS)
        elif (at, call, value >> 16) == (0x4E4D, 1, 2):
            mu.reg_write(UC_M68K_REG_D0, 0xFFFFFFFF if self.buffer else 0)
        elif (at, call, value >> 16) == (0x4E4D, 2, 2):
            mu.reg_write(UC_M68K_REG_D0, self.buffer.pop(0) << 16)
        elif (at, call, value >> 16) == (0x4E4D, 3, 2):
            self._written(value & 0xFF)
        else:
            assert (at, call) == (0x4E4E, 4), "the trap %04x, call %d" % (at, call)

    def _interrupts(self):
        """Does the VBL and the ticks of a slot. Each is pending until the
        level of the 68000 is below its level, and a tick also until its
        timer is served."""
        mu, self.slot = self.mu, self.slot + 1
        self.vbl |= self.slot % self.vbls == 0
        read = lambda at: mu.mem_read(at, 1)[0]
        for name, (_, data, control, shift, enable, bit) in self.TIMERS.items():
            prescaler = read(control) >> shift & 7
            if prescaler:
                self.ticks[name] += 2457600.0 / (PRESCALER[prescaler] * (read(data) or 256)) / (
                    50 * self.SLOTS)
                if self.ticks[name] >= 1 and read(enable) & bit:
                    self.pending[enable] |= bit
                self.ticks[name] %= 1
        for name, (vector, _, _, _, enable, bit) in self.TIMERS.items():
            if self.service[enable] & bit:
                break
            if self.pending[enable] & read(enable + 12) & bit:
                if self._interrupt(6, vector):
                    self.served[name] += 1
                    self.modes.add(read(self.VECTOR))
                    self.pending[enable] &= ~bit
                    if read(self.VECTOR) & 8:
                        self.service[enable] |= bit
                    mu.mem_write(enable + 8, bytes([self.service[enable]]))
                break
        if self.vbl and self._interrupt(4, 0x70):
            self.vbl = False

    def _interrupt(self, level, vector):
        """Enters the handler at a vector if the level of the 68000 is below
        that of the interrupt. Returns whether it did."""
        mu, sr = self.mu, status(self.mu, self._status)
        if sr >> 8 & 7 >= level:
            return False
        self.inside.append((mu.context_save(), self.registers.read()))
        self._push(">HI", sr, self.pc)
        mu.reg_write(UC_M68K_REG_SR, 0x2000 | level << 8)
        self.pc = struct.unpack(">I", mu.mem_read(vector, 4))[0]
        return True

    def run(self, frames, until=lambda: False):
        """Continues the program for this number of frames, until its end, or
        until `until` returns true in a slot. Returns whether it stopped
        before the frames were over."""
        last = self.slot + frames * self.SLOTS
        while self.slot < last and not self.ended and not until():
            self.mu.emu_start(self.pc, 0xFFFFFFF0, count=self.GAP)
            self.pc = self.mu.reg_read(UC_M68K_REG_PC)
            if self.raised:
                self._exception()
            else:
                self._interrupts()
        return self.slot < last


# The keys for the check of the program, as scan codes of the IKBD.
LEFT_KEY, RIGHT_KEY, UP_KEY, DOWN_KEY = 0x4B, 0x4D, 0x48, 0x50
DIGIT = {"1": 0x02, "2": 0x03}
SPACE_KEY, RETURN_KEY, RELEASED = 0x39, 0x1C, 0x80
MODIFIERS = {"left Shift": 0x2A, "right Shift": 0x36, "Control": 0x1D, "Alternate": 0x38}


def small_tune(title, rate, repeat, values, timers=""):
    """A tune with these values of R0, and for each timer in timers a
    source of two volumes at 75 ticks a second."""
    once = lambda value: [value] + [-1] * (len(values) - 1)
    effect = dict(shape=once(0), target=once(8), source=once(1), prescaler=once(200),
                  count=once(164), timerReset=once(1), placeReset=once(1),
                  deferred=once(0), mapping=once(0), first=once(0), last=once(1))
    return dict(title=title, composer="", writer="", rate=rate, rows=len(values),
                repeat=repeat, transformations=[], registers=dict(r0=values),
                sources=[dict(name="two", repeat=0, values=[15, 0])] if timers else [],
                **{"timer" + timer: effect for timer in timers})


def program():
    """Checks exported programs in complete runs (Program), against
    BINARIES.md 4.3 to 4.10:

    - a program with several subtunes: the row limit across a change of
      subtune, the titles in the list, and typing a digit of a number,
      whose pause must be half a second at every rate, also if a subtune
      ends in it
    - the screens with the details (program_details)
    - a key that is down when the program starts and is released while it
      plays or when it ends, whose release TOS must read
    - on each display: the rows at the rate of the tune, from the clock
      that the claims of the set leave free, the message if they do not
      leave one, and the machine as it was before after the program ends
    - a set whose subtunes have different rates: each of them at its rate,
      from the timer that its claims leave free
    - which programs have lean ticks (tools.md 13.1), and the vector
      register of the MFP after each way in which such a program ends"""
    tune = small_tune

    def written(tunes, *flags):
        run = spawned([os.path.join(ROOT, "bin", "ymxs-to-prg"), "-silent", *flags],
                      input=json.dumps(dict(format="ymxs", version=7, tunes=tunes)).encode(),
                      capture_output=True)
        assert run.returncode == 0, run.stderr.decode()
        return run.stdout

    def made(tunes, *flags):
        return Program(written(tunes, *flags))

    first, second = [64, 65, 66, 67], [96, 97, 98, 99]
    limits = 0
    for flags in ([], ["-vbl"], ["-buffered"]):
        for rate in (50, 60)[:1 if flags == ["-vbl"] else 2]:
            for rows in (3, 4, 5, 8, 11):
                one = made([tune("First", 50, None, first), tune("Second", rate, None, second)],
                           "-r%d" % rows, *flags)
                one.run(100)
                wrote = [value for _, value in one.rows]
                assert one.ended and wrote == (first + second + first)[:rows], \
                    "-r%d %s at 50 and %d Hz: %s, and the program %s" % (
                        rows, flags, rate, wrote, "ended" if one.ended else "plays on")
                limits += 1
    # A set of one tune does not have a next subtune after its last row. The
    # calls after it count, so the program ends.
    one = made([tune("One", 50, None, first)], "-r11")
    one.run(100)
    assert one.ended and [value for _, value in one.rows] == first, one.rows

    names = ["%s%s" % (pad, text) for text in ("HDNS", "!#SN", "FRMS", "TIME")
             for pad in ("", "X", "XX", "XXX")]
    for composer in ("", "HDNS", "an odd one"):
        one = made([dict(tune(name, 50, 0, first), composer=composer, writer=composer)
                    for name in names], "-r1")
        one.run(20)
        listed = re.findall(r"^  (\d\d)  (.*?) *\r$", one.said, re.M)
        assert listed == [("%02d" % (i + 1), name) for i, name in enumerate(names)], \
            "the composer %r: %s" % (composer, listed)

    def typed(rates, rows, repeat, *keys):
        """The frames from the first key to the start of each subtune after
        it, with the number of that subtune. There are twelve cues, and
        RIGHT selects the second one. Then come the keys, each with the
        number of frames after the one before."""
        one = made([tune("Cue %d" % i, rates[i % len(rates)], repeat, [64 + i] * rows)
                    for i in range(1, 13)])
        playing = lambda: one.rows and one.rows[-1][1] - 64
        assert one.run(100, lambda: playing() == 1), one.rows
        one.keys.append(RIGHT_KEY)
        assert one.run(20, lambda: playing() == 2), one.rows
        from_, seen = one.frame, []
        for frames, key in keys:
            one.run(frames)
            from_ = from_ if seen else one.frame
            seen.append(key)
            one.keys.append(key)
        one.run(60)
        came = []
        for frame, value in one.rows:
            if frame >= from_ and value - 64 != (came[-1][1] if came else 2):
                came.append((frame - from_, value - 64))
        return came

    pauses = []
    for rates in ([50], [60], [200], [50, 200], [200, 50]):
        # the cues loop: one digit is used after half a second, and a second
        # digit is accepted within it
        alone = typed(rates, 200, 0, (2, DIGIT["1"]))
        assert [cue for _, cue in alone] == [1] and 24 <= alone[0][0] <= 28, (rates, alone)
        pauses.append(alone[0][0])
        pair = typed(rates, 200, 0, (2, DIGIT["1"]), (20, DIGIT["2"]))
        assert [cue for _, cue in pair] == [12] and 20 <= pair[0][0] <= 23, (rates, pair)
    # the cues play once and have sixteen rows: the digit remains when cue 3
    # starts, and an arrow drops it
    alone = typed([50], 16, None, (4, DIGIT["1"]))
    assert [cue for _, cue in alone][:2] == [3, 1] and 24 <= alone[1][0] <= 30, alone
    pair = typed([50], 16, None, (4, DIGIT["1"]), (18, DIGIT["2"]))
    assert [cue for _, cue in pair][:2] == [3, 12] and 18 <= pair[1][0] <= 21, pair
    arrow = typed([50], 200, 0, (2, DIGIT["1"]), (5, RIGHT_KEY))
    assert [cue for _, cue in arrow] == [3], arrow

    # A key that is down when the program starts, with a key typed before it.
    # It is released while the tune plays, after a report of the mouse that
    # has the byte of SPACE in it, or together with the SPACE that ends the
    # program. TOS must then have the key as up, without a click, and the
    # setting of the click must be the same after the program as before.
    released = 0
    for flags in ([], ["-buffered"]):
        prg = written([tune("Down", 50, 0, first)], *flags)
        for name, key in list(MODIFIERS.items()) + [("Return", RETURN_KEY)]:
            for early in (True, False):
                one = Program(prg)
                one.down, one.buffer, before = {key}, [SPACE_KEY], one.machine
                at = "%s down at the start, %s, %s" % (name, "released in the tune" if early
                                                       else "released at the end", flags)
                assert not one.run(20) and one.down == {key} and len(one.rows) > 10, at
                if early:
                    one.keys += [0xF8, SPACE_KEY, SPACE_KEY, key | RELEASED]
                    assert not one.run(20) and not one.down, at
                    one.keys.append(SPACE_KEY)
                else:
                    one.keys += [SPACE_KEY, key | RELEASED]
                one.run(5)
                assert one.ended and one.down == {SPACE_KEY} and not one.clicked \
                    and not one.buffer and not one.keys and one.machine == before, \
                    "%s: %s down, %s" % (at, one.down, one.buffer)
                released += 1

    def rows_of(one):
        """The fiftieths of a second from the first row to the last."""
        return one.rows[-1][0] - one.rows[0][0]

    # a tune of 101 rows on each display: how long its rows last at its rate,
    # the clock that plays them, and the machine after them
    values, needs = [64 + i for i in range(101)], "This tune needs a 50 Hz colour display"
    timed, turned, modes = 0, 0, {False: Program.SOFTWARE, True: Program.AUTOMATIC}
    for claims, free, rates in (("", "C", (50, 60, 88, 56)), ("A", "C", (60,)),
                                ("D", "C", (60,)), ("AD", "C", (50, 60)),
                                ("C", "D", (50, 60, 88, 56)), ("ABC", "D", (50, 60)),
                                ("CD", None, (50,)), ("ABCD", None, (50,))):
        for rate in rates:
            for flags in ([], ["-buffered"], ["-pal"], ["-vbl"])[:4 if rate == 50 else 2]:
                prg = written([tune("One", rate, 0, values, claims)], "-r101", *flags)
                for display in Program.DISPLAYS:
                    one = Program(prg, display)
                    before = one.machine
                    at = "%s claimed, %d Hz, %s, %s" % (claims or "none", rate, display, flags)
                    one.run(200)
                    # the count of Timer D reads as the count that is running,
                    # so an effect on that timer changes it
                    last = -1 if "D" in claims else None
                    assert one.ended and one.machine[:last] == before[:last], at
                    lean = len(claims) == 1 and flags != ["-buffered"]
                    assert one.modes <= {modes[lean]}, "%s: a tick at %s" % (at, one.modes)
                    fifty = display == "colour at 50 Hz"
                    if not fifty and (flags == ["-vbl"] or not free):
                        assert needs in one.said and one.waited and not one.rows, at
                        turned += 1
                        continue
                    assert needs not in one.said and not one.waited, at
                    assert [value for _, value in one.rows] == values, at
                    assert abs(rows_of(one) - 100 * 50.0 / rate) <= 1, "%s: 100 rows last %d" \
                        " fiftieths of a second" % (at, rows_of(one))
                    vbl = fifty and rate == 50 and ("C" in claims or flags in (["-pal"], ["-vbl"]))
                    for timer, ticks in one.served.items():
                        assert (ticks > 0) == (timer in claims or timer == free and not vbl), \
                            "%s: Timer %s ticks %d times" % (at, timer, ticks)
                    timed += 1
    # A set whose subtunes claim different timers. The timer for the frames
    # must be one that no subtune claims, and must keep its rate at a change
    # of subtune. Between the rows of the two is the init of the second one.
    # It has about 10,000 instructions, 3 or 4 fiftieths of a second here.
    for flags in ([], ["-buffered"]):
        one = Program(written([tune("First", 50, 0, values, "C"),
                               tune("Second", 50, 0, values, "A")], "-r101", *flags),
                      "monochrome")
        assert one.run(100, lambda: len(one.rows) == 30), flags
        one.keys.append(RIGHT_KEY)
        one.run(200)
        assert one.ended and [value for _, value in one.rows] == values[:30] + values[:71] \
            and 99 <= rows_of(one) <= 103 and one.served["D"] > 200 and not one.served["B"], \
            (flags, rows_of(one), one.served)
        assert one.modes == {modes[not flags]}, (flags, one.modes)
    # A set whose subtunes have different rates (BINARIES.md 4.15). Each plays
    # as in a program with that subtune alone: at its rate, with an equal time
    # between its rows, from Timer C, or from Timer D if its effect is on
    # Timer C. There are 60 slots in a fiftieth of a second, and the timer and
    # the row can each come a slot later. The first row starts the effects,
    # which needs some slots more, so the times are those from the second row
    # on. A table of 104 rows has no padding, which the row limit would count.
    even = [64 + i for i in range(104)]
    mixed = (("First", 124, "C"), ("Second", 50, ""), ("Third", 88, "D"), ("Fourth", 60, "AC"),
             ("Fifth", 50, "BD"))
    for flags in ([], ["-buffered"]):
        for display in Program.DISPLAYS:
            one = Program(written([tune(title, rate, None, even, claims)
                                   for title, rate, claims in mixed],
                                  "-r%d" % (len(mixed) * len(even)), *flags), display)
            before = one.machine
            for i, (title, rate, claims) in enumerate(mixed):
                at, first_row = "%s, %d Hz, %s, %s" % (title, rate, display, flags), \
                    i * len(even)
                assert one.run(100, lambda: len(one.rows) > first_row), at
                ticks = dict(one.served)
                one.run(200, lambda: len(one.rows) == first_row + len(even))
                assert [value for _, value in one.rows[first_row:]] == even, at
                gaps = [right - left for left, right in zip(one.slots[first_row + 1:],
                                                            one.slots[first_row + 2:])]
                assert all(abs(gap - 50.0 * Program.SLOTS / rate) <= 2 for gap in gaps), \
                    "%s: the slots between two rows are %d to %d" % (at, min(gaps), max(gaps))
                for timer, came in one.served.items():
                    assert (came > ticks[timer]) == (
                        timer in claims or timer == ("D" if "C" in claims else "C")), \
                        "%s: Timer %s ticks %d times" % (at, timer, came - ticks[timer])
            one.run(20)
            assert one.ended and one.machine == before, (flags, display)
    # The ends of a program with lean ticks, from the frame timer and from the
    # VBL. A bound tune with an unknown version is one for which init returns
    # -1. The rows of a set begin with those of the first subtune that plays.
    plays, once, ends = tune("Plays", 50, 0, first, "A"), tune("Once", 50, None, second, "B"), 0
    for how, tunes, limit, key, wrong, rows in (
            ("SPACE in a tune", [plays], 0, None, False, first),
            ("the last of the rows", [plays], 11, None, False, first),
            ("SPACE after a tune that plays once", [once], 0, None, False, second),
            ("SPACE in the next subtune", [plays, once], 0, RIGHT_KEY, False, first),
            ("the rows after an init that returns -1", [plays], 11, None, True, []),
            ("SPACE after an init that returns -1", [plays], 0, None, True, []),
            ("SPACE in the subtune after one", [plays, once], 0, RIGHT_KEY, True, second)):
        for clock in ("-tc", "-vbl"):
            prg = written(tunes, clock, "-r%d" % limit)
            if wrong:
                version = re.search(rb"YMXB\0[\7-\x0b]", prg).start() + 4
                prg = prg[:version] + b"\0\x63" + prg[version + 2:]
            one = Program(prg)
            before = one.machine
            assert one.run(20) == bool(limit), (how, clock)
            if not limit:
                one.keys += [key, key | RELEASED] if key else []
                one.run(20)
                one.keys.append(SPACE_KEY)
                one.run(5)
            wrote = [value for _, value in one.rows]
            assert one.ended and one.machine == before and wrote[:4] == rows \
                and (not key or set(second) <= set(wrote)), \
                "%s, %s: %s, %s" % (how, clock, "ended" if one.ended else "plays on", wrote)
            seen = {modes[False]} if wrong and clock == "-tc" else set()
            seen |= {modes[True]} if rows else set()
            assert one.modes == seen, "%s, %s: a tick at %s" % (how, clock, one.modes)
            ends += 1
    return ("the program: %d row limits over a change of subtune, %d names in the list under 3"
            " composers, a digit's pause of %d to %d frames at 50, 60 and 200 Hz, and a digit"
            " kept where a subtune ends; %d keys down at the start and released; on three displays %d programs at the rate of the tune"
            " and %d that print the display they need; lean ticks for one timer, and the vector"
            " register after %d ends of such a program; a set at %s Hz, each subtune with an"
            " equal time between its rows; the bar column of %d programs on DTX3 to"
            " DTX7 tables; the VBL at %d places of the HBL handler of the bands;"
            " %d screens of the details of sets of 1 to 99 subtunes" % (
                limits, len(names), min(pauses), max(pauses), released, timed, turned, ends,
                ", ".join(str(rate) for _, rate, _ in mixed), program_bars(),
                program_bands(), program_details(written)))


def detail_rows(text, wide, rows):
    """Wraps a text of the details to rows (BINARIES.md 4.13). Returns the
    rows, each as its text and its colours, and the text that is left after
    them. rows is the highest number of rows, or None for all of them.

    A row is one column shorter than the screen. It ends at the last space
    that fits, or within a word that is longer than the row. In a paragraph
    with a label, the rows after the first one begin under the text after
    the label."""
    out, indent = [], 0
    while text and (rows is None or len(out) < rows):
        lead, pens = " " * indent, []
        if text[0] == "\1":
            _, lead, text = text.split("\1", 2)
            indent, pens = len(lead), [1]
        end = text.find("\n")
        end, fits = len(text) if end < 0 else end, wide - 1 - indent
        if end <= fits:
            row, text, indent = text[:end], text[end + 1:], 0
        else:
            space = text.rfind(" ", 0, fits + 1)
            row = text[:space if space >= 0 else fits]
            text = text[len(row):].lstrip(" ")
        out.append(((lead + row).rstrip(), pens + [15] * bool(row.strip())))
    return out, text


def program_details(written):
    """Compares the screens of the program, as TOS writes them, with a model
    of their text (BINARIES.md 4.9 and 4.13). Returns the number of screens
    compared.

    The sets have 1 to 99 subtunes and are shown in the three resolutions,
    with texts that fit in the rows under the list and texts of several
    pages. Every page is reached with DOWN and left with UP. A subtune is
    selected on the list, on a page, and with keys that are pressed while
    its pages are written. The memory has room for all pages, for two, or
    for zero. Each screen must have the colours of the program, and at the
    end the palette must be that of TOS."""
    screens, words = 0, ("a tune of the set with a note of some length, and one_word_longer_than"
                         "_the_forty_columns_of_a_row to cut").split(" ")

    def tune(title):
        return dict(title=title, composer="", writer="", rate=50, rows=4, repeat=0,
                    transformations=[], registers=dict(r0=[64, 65, 66, 67]), sources=[])

    def text_of(length, seed):
        """A text with the three labels and a note of `length` words, in
        paragraphs of 23."""
        note = [words[(seed + i) % len(words)] + ("\n\n" if i % 23 == 22 else " ")
                for i in range(length)]
        return ("\1Composer: \1Somebody of the group %d\n\1Length:   \0010:01 at 50 Hz, loops"
                "\n\n%s" % (seed, "".join(note).replace(" \n", "\n"))).strip()

    def detailed(prg, texts):
        """The program with these texts in place of its details."""
        text, data = struct.unpack(">II", prg[2:10])
        flags = prg[28 + 12] << 8 | prg[28 + 13]
        assert flags & 64, "the program has no details"
        at = 28 + text + (2 * len(texts) if flags & 8 else 0)
        at += at & 1
        longs, body = b"", b""
        for one in texts:
            longs += struct.pack(">I", 4 * len(texts) + len(body))
            body += one.encode("latin-1") + b"\0"
        body += bytes(len(body) & 1)
        out = bytearray(prg[:at] + longs + body + bytes(4))
        out[6:10] = struct.pack(">I", at - 28 - text + len(longs + body))
        return bytes(out)

    def model(one, names, texts):
        """A model of the screens of the program. Returns a function of the
        subtune, from 1, and of the page, where 0 is the list, a function
        for the number of pages of a subtune, and how many pages fit in the
        memory. The last is 0 if all details fit under the list."""
        count, wide = len(names), one.wide
        green = 2 if one.getrez < 2 else 15
        columns = (count - 1) // 18 + 1
        rows = (count - 1) // columns + 1
        said_row = 1 if count == 1 else 3 + rows
        under = said_row + 2 + (said_row + 2 <= 21)
        fits = all(not detail_rows(text, wide, 25 - under)[1] for text in texts)
        first = (one.free[0] + 255) & ~255
        room = 0 if fits else max(0, (one.free[1] - 4096 - first) // 32000)

        def playing(subtune):
            return [("playing %02d/%02d" % (subtune, count), [green]),
                    ("  " + names[subtune - 1][:wide - 3].rstrip(), [green])]

        def cut(text, rows, on):
            """The rows of the text, and the text that is left. The last row
            ends with three points if there is more text and `on` is false."""
            out, left = detail_rows(text, wide, rows)
            if left and not on and rows:
                before, rest = detail_rows(text, wide, rows - 1)
                # the indent of the row before it, which the shortened row
                # also has
                indent = len(re.match(" *", out[-1][0]).group()) if rest[0] != "\1" else 0
                last = detail_rows(rest, wide - 3 - indent, 1)[0][0]
                out = before + [(" " * indent + last[0] + "...", last[1] or [15])]
            return out, left

        def pages(subtune):
            out, left = [], texts[subtune - 1]
            while not out or left:
                number = len(out) + 1
                body, left = cut(left, 20, number < room)
                left = left.lstrip("\n")
                keys = "UP back, " if number > 1 or count == 1 else "UP list, "
                keys += "DOWN more, " if left and number < room else ""
                body += [("", [])] * (20 - len(body))
                out.append(playing(subtune) + [("", [])] + body + [
                    ("", []), (keys + "SPACE or ESC ends", [1])])
                if number == room:
                    break
            return out

        def listed(subtune):
            banner = BANNER.match(one.said[one.said.index("YMXR"):])
            assert banner and int(banner.group(1), 16) == one.BASE + one.sndh, one.said[:80]
            out = [(banner.group() + ", SPACE ends", [15])]
            if count > 1:
                out += [("LEFT, RIGHT or a number" + (", DOWN for notes" if room
                                                      else " picks a tune"),
                         [15] + [1] * bool(room)), ("", [])]
                width = wide // columns
                for row in range(rows):
                    cells = ["  %02d  %s" % (i + 1, names[i][:max(0, width - 7)])
                             for i in range(row, count, rows)]
                    out.append(("".join(cell.ljust(width) for cell in cells).rstrip(), [15]))
            out += playing(subtune)
            if room:
                body = [("", []), ("DOWN for notes", [1])] if count == 1 else []
            else:
                body = [("", [])] * (under - len(out)) + cut(texts[subtune - 1], 25 - under,
                                                             False)[0]
            return (out + body + [("", [])] * 25)[:25]

        return (lambda subtune, page: pages(subtune)[page - 1] if page else listed(subtune)), \
            (lambda subtune: len(pages(subtune)) if room else 0), room

    def checked(prg, names, texts, display, top=0xF0000):
        """Runs the program once and compares the screens."""
        one, seen = Program(prg, display, top), 0
        one.sndh = next(at for at in range(0, len(prg) - 28, 2)
                        if prg[28 + at + 12:28 + at + 16] == b"SNDH")
        shown, pages, room = model(one, names, texts)
        before, count = one.machine, len(names)

        def compared(subtune, page, on):
            nonlocal seen
            got, needs = one.screen(), shown(subtune, page)
            assert one.inks == one.INKS, "%s: the colours %s" % (display, one.inks)
            for row, (a, b) in enumerate(zip(got, needs)):
                assert a == b, "%d subtunes, %s, %d pages of memory, %s: subtune %d, page %d," \
                    " row %d is %r, and the model's %r" % (
                        count, display, room, on, subtune, page, row, a, b)
            seen += 1

        def key(*codes):
            one.keys += codes
            played = len(one.rows)
            assert one.run(60, lambda: not one.keys and not one.buffer
                           and len(one.rows) > played + 1), "the keys %s" % (codes,)

        assert one.run(60, lambda: len(one.rows) > 1), "%d subtunes: no row plays" % count
        page = 1 if room and count == 1 else 0
        compared(1, page, "the start")
        if room:
            while page < pages(1):
                key(DOWN_KEY)
                page += 1
                compared(1, page, "DOWN")
            key(DOWN_KEY)
            compared(1, page, "DOWN on the last page")
            while page:
                key(UP_KEY)
                page -= 1
                compared(1, page, "UP")
            key(UP_KEY)
            compared(1, 0, "UP on the list")
        if count > 1:
            key(LEFT_KEY)
            compared(count, 0, "LEFT on the list")
            if room:
                # keys that are pressed before the subtune that LEFT selects
                # has its pages
                key(LEFT_KEY, DOWN_KEY)
                compared(count - 1, 1, "LEFT and DOWN")
                key(DOWN_KEY, RIGHT_KEY)
                compared(count, 1, "DOWN and RIGHT")
                key(RIGHT_KEY)
                compared(1, 1, "RIGHT on a page")
        one.keys.append(SPACE_KEY)
        one.run(5)
        assert one.ended and one.machine == before, "%d subtunes, %s: the machine after" % (
            count, display)
        return seen

    for count in (1, 4, 13, 18, 19, 27, 36, 54, 99):
        names = [("%d. A cue, " % (i + 1) + "and more of its name " * (i % 5)).strip()[:90]
                 for i in range(count)]
        flags = ["-buffered"] if count == 13 else ["-vbl"] if count == 18 else []
        plain = written([tune(name) for name in names], *flags)
        for display in (Program.LOW, "colour at 50 Hz", "monochrome"):
            for length in (0, 9, 60) if count > 4 else (0, 9, 24, 60, 100, 400):
                if flags == ["-vbl"] and display == "monochrome":
                    continue
                texts = [text_of(length + i % 3 * bool(length), i) for i in range(count)]
                prg = detailed(plain, texts)
                screens += checked(prg, names, texts, display)
                if count in (1, 4) and length == 400:
                    # memory for two pages, and for less than one
                    loaded = Program.BASE + len(prg) - 32 + 256 + 4096
                    for top in (loaded + 2 * 32000 + 512, loaded + 20000):
                        screens += checked(prg, names, texts, display, top & ~3)
    return screens


def program_bars():
    """Checks where a program with -perf reads the bar column (SPEC.md 1.13),
    for a table of each variant of DTX (DTX, SPEC.md 2.4 to 2.8). Returns
    the number of programs checked.

    A live column is read at its slot times N after the row pointer, and in
    DTX7 at its slot times the stride in the format block of the image. The
    value of a constant one comes after the column map. An effect that starts
    at row 24 of a tune that plays once has a live bar, and one from row 0 a
    constant bar."""
    symbols, count = assemble("YMXR_prg.S")[1], 0
    for variant in (3, 4, 5, 6, 7):
        for start in (24, 0):
            once = lambda value: [value if row == start else -1 for row in range(64)]
            effect = dict(shape=once(0), target=once(8), source=once(1), prescaler=once(4),
                          count=once(60), timerReset=once(1), placeReset=once(1),
                          deferred=once(0), mapping=once(0), first=once(0), last=once(1))
            tune = dict(title="Bar", composer="", writer="", rate=50, rows=64, repeat=None,
                        transformations=[], registers=dict(r0=[64] * 64), timerA=effect,
                        sources=[dict(name="two", repeat=0, values=[15, 0])])
            made = []
            for name in ("ymxs-to-ymxr", "ymxs-to-prg"):
                run = spawned([os.path.join(ROOT, "bin", name), "-silent", "-perf",
                               "-dtx%d" % variant],
                              input=json.dumps(dict(format="ymxs", version=7,
                                                    tunes=[tune])).encode(),
                              capture_output=True)
                assert run.returncode == 0, run.stderr.decode()
                made.append(run.stdout)
            at = "DTX%d, an effect from row %d" % (variant, start)
            table = made[0][long_at(made[0], 12):]
            assert table[3] == variant, "%s: the table is DTX%d" % (at, table[3])
            columns = struct.unpack(">H", table[8:10])[0]
            block = made[1].index(b"DTX%c" % variant)   # before the table
            stride = long_at(made[1], block + 24) if variant == 7 \
                else table[16] << 8 | table[17]
            map_at = 26 if variant in (5, 6) else 24
            column_map = table[map_at:map_at + columns]
            code, out, err = ran([DTX_WRITE, "-text"], table)
            assert code == 0, err.decode()
            bars = {int(line.split(",")[-1]) for line in out.decode().splitlines()
                    if line and line[0].isdigit()}
            one = Program(made[1])
            one.run(3)
            read = lambda name, size: bytes(one.mu.mem_read(one.BASE + symbols[name], size))
            if start:
                assert len(bars) > 1 and read("bar_live", 1)[0] and struct.unpack(
                    ">H", read("bar_at", 2))[0] == column_map[-1] * stride, "%s: bars %s at %s" % (
                        at, bars, read("bar_at", 2).hex())
            else:
                assert column_map[-1] == 0xFF and bars == {read("bar_value", 1)[0]} \
                    and not read("bar_live", 1)[0], "%s: bars %s, the program's %d" % (
                        at, bars, read("bar_value", 1)[0])
            count += 1
    return count


def program_bands():
    """Checks that a program with -perf plays the next frame also if its VBL
    comes during the HBL handler (BINARIES.md 4.12). Returns the number of
    runs, each with the VBL at another place.

    The yellow band of a frame with many ticks lasts until the VBL. That sets
    the count of lines to -1 and the HBL vector to the handler. The handler
    counts a line at each HBL, and restores the vector at the last one. The
    VBL comes after a number of its instructions, or later if the level is
    then 4 or higher. After both handlers, the count and the vector must be
    those that the VBL has set."""
    symbols, runs = assemble("YMXR_prg.S")[1], 0
    run = spawned([os.path.join(ROOT, "bin", "ymxs-to-prg"), "-silent", "-perf"],
                  input=json.dumps(dict(format="ymxs", version=7, tunes=[
                      small_tune("Bands", 50, 0, [64] * 64, "A")])).encode(),
                  capture_output=True)
    assert run.returncode == 0, run.stderr.decode()
    for left in (1, 2):
        place, within = 0, True
        while within:
            one, steps, came = Program(run.stdout), 0, False
            assert one.run(9, lambda: one.frame == 3 and not one.inside), "no third frame"
            count, hbl = one.BASE + symbols["lines"], one.BASE + symbols["hbl"]
            one.mu.mem_write(count, struct.pack(">h", left))
            one.mu.mem_write(0x68, struct.pack(">I", hbl))
            # The VBL lowers the level in its stack frame, and the rte of the
            # model restores the level from before the interrupt.
            one.mu.reg_write(UC_M68K_REG_SR, 0x2100)
            assert one._interrupt(2, 0x68), "the program masks the HBL"
            while one.inside or not came:
                if steps == place:
                    within = bool(one.inside)
                if steps >= place and not came:
                    came = one._interrupt(4, 0x70)
                one.mu.emu_start(one.pc, 0xFFFFFFF0, count=1)
                one.pc = one.mu.reg_read(UC_M68K_REG_PC)
                if one.raised:
                    one._exception()
                steps += 1
            after = struct.unpack(">h", one.mu.mem_read(count, 2))[0]
            vector = struct.unpack(">I", one.mu.mem_read(0x68, 4))[0]
            assert after < 0 and vector == hbl, "the VBL after %d instructions of the HBL" \
                " handler, with %d lines left: the count is %d, and the vector %s" % (
                    place, left, after, "the handler" if vector == hbl else "$%X" % vector)
            place, runs = place + 1, runs + 1
    return runs


# The tune on which the clock of the program is measured, and the number of
# VBLs in a run: the boot of the operating system, and then a few thousand
# ticks.
CLOCK_TUNE = os.path.join(ROOT, "ym", "test", "Circus Attractions  2.ym")
CLOCK_VBLS = 1000
PROFILED = re.compile(r"^([0-9a-f]{8}) (.*?)\s[\d.]+% \((\d+), (\d+), ", re.M)


def clock_program(work, rate):
    """Writes the program CLOCK.PRG, with the tune for the clock at `rate`.
    Returns where the SNDH file is in it: the stub is the text of the
    program, and the SNDH file comes after it."""
    file, report = convert(CLOCK_TUNE, work)
    at = bytearray(file)
    at[6], at[7] = 0, rate              # the frame rate, a word at 6
    r = spawned([os.path.join(ROOT, "bin", "ymxr-sndh"), "-silent", "-tClock"],
                       input=bytes(at), capture_output=True)
    assert r.returncode == 0, r.stderr.decode()
    r = spawned([os.path.join(ROOT, "bin", "ymxr-prg"), "-silent"],
                       input=r.stdout, capture_output=True)
    assert r.returncode == 0, r.stderr.decode()
    prg = r.stdout
    sndh_at = 28
    while prg[sndh_at + 12:sndh_at + 16] != b"SNDH":
        sndh_at += 2
    open(os.path.join(work, "CLOCK.PRG"), "wb").write(prg)
    return sndh_at


# The first text of the program: the version for which it was assembled, and
# the address of the SNDH file.
BANNER = re.compile(r"YMXR [0-9.]+ at \$([0-9A-F]{8})")


def clock_run(work, vbls, script=None, program="CLOCK.PRG"):
    """Runs a program under Hatari and returns what it writes to the console.
    With a script of commands for the debugger, the output of these is also
    in it. The input is empty, so that the debugger only reads the script."""
    out = os.path.join(work, "out.txt")
    spawned([HATARI, "--tos", TOS, "--machine", "st", "--cpuclock", "8",
                    "--cpu-exact", "on", "--compatible", "on", "--memsize", "4",
                    *HATARI_FLAGS,
                    "--sound", "off", "--conout", "2", "--fast-forward", "on",
                    "--disable-video", "1", "--run-vbls", str(vbls),
                    "--log-level", "fatal"] + (["--parse", script] if script else [])
                   + [program], cwd=work, env=HATARI_ENV, stdin=subprocess.DEVNULL,
                   stdout=open(out, "wb"), stderr=subprocess.STDOUT, timeout=600)
    return open(out, errors="replace").read()


def clock_profile(rate, symbols):
    """Measures the Timer C handler of the stub in one run at `rate`, with
    Hatari's profiler. Returns the number of ticks, how many of them play a
    row, the cycles in the instructions of the handler, and those in the
    routine around the play call.

    The profile is listed from an address, so a first run is needed to get
    the address of the program. The debugger is entered once, at a VBL
    after the boot, and lists the profile. On some hosts a listing ends
    after a page of a few lines. So a listing begins at every 16 bytes in
    the two routines, which is at most eight instructions, and each routine
    is read up to its last instruction: the rts of the routine and the rte
    of the handler."""
    work = tempfile.mkdtemp(prefix="ymxr68")
    sndh_at = clock_program(work, rate)
    said = re.search(BANNER, clock_run(work, 400))
    assert said, "the program printed no address"
    stub = int(said.group(1), 16) - (sndh_at - 28)
    lists = os.path.join(work, "lists.txt")
    open(lists, "w").write("".join(
        "profile addresses $%x\n" % (stub + at)
        for at in range(symbols["tick"], symbols["clear"], 16)) + "cont\n")
    script = os.path.join(work, "profile.txt")
    open(script, "w").write("profile on\nb VBL > %d :once :quiet :file %s\n"
                            % (CLOCK_VBLS - 20, lists))
    runs, cycles, said = {}, {}, {}
    for m in PROFILED.finditer(clock_run(work, CLOCK_VBLS, script)):
        at = int(m.group(1), 16)
        said[at], runs[at], cycles[at] = m.group(2), int(m.group(3)), int(m.group(4))

    def spent(first, last, ends):
        inside = [at for at in cycles if stub + symbols[first] <= at < stub + symbols[last]]
        assert any(re.search(r"\b%s\b" % ends, said[at]) for at in inside), \
            "the profile of %s at %d Hz stops before its %s" % (first, rate, ends)
        return sum(cycles[at] for at in inside)

    ticks = runs.get(stub + symbols["timer_c"], 0)
    rows = runs.get(stub + symbols["tick"], 0)
    assert ticks > 1000 and rows > 200, \
        "the profile at %d Hz read %d ticks and %d rows" % (rate, ticks, rows)
    return ticks, rows, spent("timer_c", "clear", "rte"), spent("tick", "timer_c", "rts")


def clock():
    """Compares the numbers for the clock of the program in performance.md
    with Hatari's profiler (-clock). The same tune is played at 50 Hz and
    at 60 Hz, with a row on every third and on every fourth tick. In each
    run, the mean cycles of the handler for a tick and those of the routine
    around the play call for a row must be within one cycle of the section.

    The cost of a tick without a row is calculated from the two runs
    together. The section has two numbers for it, and one of them must
    match. The rte needs more cycles on some returns, depending on the code
    to which it returns, and so on the operating system."""
    code, symbols = assemble("YMXR_prg.S")
    got = {rate: clock_profile(rate, symbols) for rate in (50, 60)}
    (t5, r5, c5, w5), (t6, r6, c6, w6) = got[50], got[60]
    fifty, sixty = c5 / float(t5), c6 / float(t6)
    around = (w5 + w6) / float(r5 + r6)
    across = (t5 - r5) * r6 - (t6 - r6) * r5
    plain = (c5 * r6 - c6 * r5) / float(across)
    runs = "at 50 Hz %d ticks, %d rows, %d and %d cycles; at 60 Hz %d, %d, %d and %d" % (
        t5, r5, c5, w5, t6, r6, c6, w6)
    text = read_doc()
    _, save, plain_limits = doc_row(text, "Clock", "Timer stub")
    for what, reads, counted in (("a tick at 50 Hz", doc_row(text, "Rate", "50 Hz")[2], fifty),
                                 ("a tick at 60 Hz", doc_row(text, "Rate", "60 Hz")[2], sixty),
                                 ("the routine around the play call", save, around)):
        assert abs(int(reads) - counted) < 1, \
            "performance.md reads %s cycles for %s, and the profiler counts %.2f (%s)" % (
                reads, what, counted, runs)
    assert round(plain) in tuple(map(int, plain_limits.split(" to "))), (plain_limits, plain, runs)
    return ("the program's clock over %d ticks at 50 Hz and %d at 60 Hz: %.2f cycles a tick"
            " and %.2f, %.2f around the play call, a tick without a row %.2f, as"
            " performance.md reads" % (t5, t6, fifty, sixty, around, plain))


# The two tunes with which performance.md compares the player with YMX, and
# the tune in the paragraph on the raster monitor about where the writes of a
# row come.
COST_TUNES = ("Synergy Credits", "Turrican - world 4-3")
FIRST_TUNE = "DBA 2"



def cost_program(file, work, name, flags, prg=()):
    """Writes the program COST.PRG for a tune file, in the way of ym/cost.sh:
    bin/ymxr-sndh with flags, and then bin/ymxr-prg with the flags in prg.
    Returns the SNDH file. Bit 6 of the program's flags is cleared, so that
    it does not print details (BINARIES.md 4.13), and the tune starts at
    the same frame for every text."""
    r = spawned([os.path.join(ROOT, "bin", "ymxr-sndh"), "-silent", "-carried", "-t" + name]
                       + flags,
                       input=file, capture_output=True)
    assert r.returncode == 0, r.stderr.decode()
    sndh = r.stdout
    r = spawned([os.path.join(ROOT, "bin", "ymxr-prg"), "-silent"] + list(prg),
                       input=sndh, capture_output=True)
    assert r.returncode == 0, r.stderr.decode()
    out = bytearray(r.stdout)
    assert out[28 + 13] & 64, "the program has no details"
    out[28 + 13] &= ~64
    open(os.path.join(work, "COST.PRG"), "wb").write(out)
    return sndh


def cost_run(work, vbls, kinds):
    """Runs COST.PRG under Hatari for `vbls` VBLs, in the way of ym/cost.sh.
    Returns what the program printed, and the path of the trace of `kinds`."""
    r = spawned([HATARI, "--tos", TOS, "--machine", "st", "--cpuclock", "8",
                        "--cpu-exact", "on", "--compatible", "on", "--memsize", "4",
                        *HATARI_FLAGS,
                        "--sound", "off", "--conout", "2", "--fast-forward", "on",
                        "--disable-video", "1", "--run-vbls", str(vbls),
                        "--log-level", "fatal", "--trace", kinds,
                        "--trace-file", "trace.txt", "COST.PRG"],
                       cwd=work, env=HATARI_ENV, stdin=subprocess.DEVNULL, capture_output=True,
                       timeout=900)
    return r.stdout.decode(errors="replace"), os.path.join(work, "trace.txt")


def monitor_run(ym, vbls, first, unit=None):
    """Runs a program with -perf (ym/cost.py) that must have at least `first`
    play calls. Returns the cycles of each call, those of each tick, and
    the scanlines of each bar, in the order of the run."""
    sys.path.insert(0, os.path.join(ROOT, "ym"))
    import cost as raster
    work = tempfile.mkdtemp(prefix="ymxr68")
    r = spawned([os.path.join(ROOT, "bin", "ym-to-ymxr")] + (["-k%d" % unit] if unit else []),
                       stdin=open(ym, "rb"), capture_output=True)
    assert r.returncode == 0, r.stderr.decode()
    cost_program(r.stdout, work, os.path.basename(ym)[:-3], ["-raster"], ["-perf"])
    _, trace = cost_run(work, vbls, "video_color")
    work_cycles, ticks, bars = raster.spans(raster.read(trace))
    assert len(work_cycles) >= first, "the run of %s makes %d calls, not %d" % (
        os.path.basename(ym), len(work_cycles), first)
    return work_cycles, ticks, [bar / raster.LINE for bar in bars]


def entry_cycles(ym):
    """The mean cycles that a call of play in an SNDH file costs more than the
    play call of the player alone, in a program of ymxr-prg -perf. ym/cost.py
    subtracts them from the red band, so that the play call of the player
    remains, with which the tables of performance.md are measured.

    In the program these are the jsr of the stub, the bra.w at 8 in the core,
    and sndh_play up to its rts, without the row that it calls. They are from
    Hatari's profiler. The player alone has the instructions of
    YMXR_play around the same row. The program does not run these, so they
    are counted from the manual, each rounded up to a multiple of four for
    the bus of the ST. As in clock_profile, a first run is needed to get the
    address of the program."""
    work = tempfile.mkdtemp(prefix="ymxr68")
    r = spawned([os.path.join(ROOT, "bin", "ym-to-ymxr")], stdin=open(ym, "rb"),
                capture_output=True)
    assert r.returncode == 0, r.stderr.decode()
    sndh = cost_program(r.stdout, work, os.path.basename(ym)[:-3], ["-raster"], ["-perf"])
    prg = open(os.path.join(work, "COST.PRG"), "rb").read()
    sndh_at = 28
    while prg[sndh_at + 12:sndh_at + 16] != b"SNDH":
        sndh_at += 2
    play = 8
    while sndh[play:play + 2] == b"\x60\x00":         # the bra.w of the file,
        entry = play                                  # and that of the core
        play += 2 + struct.unpack(">h", sndh[play + 2:play + 4])[0]
    stub_code, stub_symbols = assemble("YMXR_prg.S")
    core_code, core_symbols = assemble("YMXR_sndh.S", ["-dYMXR_PERF=1"])
    assert sndh[play:play + 24] == core_code[core_symbols["sndh_play"]:][:24], \
        "the SNDH file's play entry is another than the -raster core's sndh_play"
    sys.path.insert(0, os.path.join(DTX_REPO, "68k", "test", "emu"))
    import test_dtx
    with_movep(test_dtx)
    alone, at, opcode = 0, core_symbols["YMXR_play"], None
    while opcode != b"\x4e\x75":                      # up to and with its rts
        opcode = core_code[at:at + 2]
        spent, size = instructions(test_dtx, core_code, at, 1)
        alone += (spent + 3) & ~3
        at += size
    said = re.search(BANNER, clock_run(work, 400, program="COST.PRG"))
    assert said, "the program printed no address"
    at_sndh = int(said.group(1), 16)
    stub = at_sndh - (sndh_at - 28)
    ranges = {"jsr": (stub + stub_symbols["banded"], 48), "bra": (at_sndh + entry, 4),
              "play": (at_sndh + play, 48)}
    lists = os.path.join(work, "lists.txt")
    open(lists, "w").write("".join("profile addresses $%x\n" % at
                                   for first, length in ranges.values()
                                   for at in range(first, first + length, 16)) + "cont\n")
    script = os.path.join(work, "profile.txt")
    open(script, "w").write("profile on\nb VBL > %d :once :quiet :file %s\n"
                            % (CLOCK_VBLS - 20, lists))
    runs, cycles, text = {}, {}, {}
    for m in PROFILED.finditer(clock_run(work, CLOCK_VBLS, script, program="COST.PRG")):
        at = int(m.group(1), 16)
        text[at], runs[at], cycles[at] = m.group(2), int(m.group(3)), int(m.group(4))

    def to_rts(name):
        first, length = ranges[name]
        out = []
        for at in sorted(at for at in cycles if first <= at < first + length):
            out.append(at)
            if re.search(r"\brts\b", text[at]):
                return out
        raise AssertionError("the profile of %s stops before its rts" % name)
    first, length = ranges["jsr"]
    jsr = [at for at in cycles if first <= at < first + length and re.search(r"\bjsr\b", text[at])]
    assert len(jsr) == 1, "the profile of banded has %d jsr" % len(jsr)
    calls = runs.get(ranges["play"][0], 0)
    assert calls > 500 and runs.get(jsr[0]) == calls == runs.get(ranges["bra"][0]), \
        "the profile reads %d calls of sndh_play, %s of the stub's jsr and %s of the bra.w" % (
            calls, runs.get(jsr[0]), runs.get(ranges["bra"][0]))
    return ((cycles[jsr[0]] + cycles[ranges["bra"][0]] + sum(cycles[at] for at in to_rts("play")))
            / float(calls) - alone)


def calls(ym, vbls, first, unit=None):
    """The first `first` play calls in a run with the raster monitor. Returns
    the number of calls in the run, and of the first ones the mean, the
    99th percentile and the maximum. If an operating system boots faster,
    the tune starts earlier and the run has more calls. The numbers are
    therefore for the first calls, and not for the whole run."""
    work_cycles, _, _ = monitor_run(ym, vbls, first, unit)
    made = len(work_cycles)
    work_cycles = sorted(work_cycles[:first])
    return made, int(sum(work_cycles) / first), work_cycles[int(first * 0.99)], work_cycles[-1]


def first_writes(ym, frames):
    """The cycles from the VBL to the first chip write by the code of the
    frame, for each of the first `frames` frames in which the call writes.
    It uses the plain core, played from the VBL. The labels of the player
    separate the writes of the frame from those of ticks."""
    code, symbols = assemble("YMXR_sndh.S")
    work = tempfile.mkdtemp(prefix="ymxr68")
    file, _ = convert(ym, work)
    sndh = cost_program(file, work, os.path.basename(ym)[:-3], ["-vbl"])
    said, trace = cost_run(work, frames + 700, "psg_write,video_vbl")
    at = re.search(BANNER, said)
    assert at, "the program printed no address"
    base = int(at.group(1), 16) + sndh.find(b"YMXS") - 12
    low, high = base + symbols["ymxr_frame"], base + symbols["ymxr_reads"]
    vbl = re.compile(r"^VBL \d+ video_cyc=(\d+)")
    write = re.compile(r"ym write data reg=0x[0-9a-f]+ val=0x[0-9a-f]+ video_cyc=(\d+) .*pc=([0-9a-f]+)")
    out, since, seen = [], None, True
    for line in open(trace, errors="replace"):
        v = vbl.match(line)
        if v:
            since, seen = int(v.group(1)), False
            continue
        w = write.search(line)
        if w and not seen and since is not None and low <= int(w.group(2), 16) < high:
            out.append(int(w.group(1)) - since)
            seen = True
    assert len(out) >= frames, "the run reads %d frames of %s's calls, not %d" % (
        len(out), os.path.basename(ym), frames)
    return out[:frames]


def monitor_runs():
    """Compares the numbers in performance.md on runs with -perf with Hatari
    (-cost):

    - the cycles that the SNDH entry adds to the play call of the player,
      with those that ym/cost.py subtracts and those in the section
    - the two tunes that are compared with YMX, each for the run and the
      number of first calls in the section: the mean, the 99th percentile
      and the maximum, with the YMXR rows of the table
    - the maximum of Synergy Credits packed at unit 1, for a run of the
      same length
    - for DBA 2, the lowest number of cycles from the VBL to the first chip
      write of the frame, with the paragraph on the raster monitor

    The table may differ from a run by the tolerance in the section,
    because the entry and the rte of a tick can be inside a call or outside
    it, depending on when the tick comes."""
    text = read_doc()
    vbls, _, counted = numbers(text, "Run", "Hatari")
    # How much a run may differ from the table under another operating system
    # or another build of Hatari, measured under TOS 2.06. A single call may
    # differ by the entry and the rte of a tick, which can be inside a call or
    # outside it. The longest call may differ by a tick for each of two
    # timers. For the mean the section has a number.
    average_within, call_within, most_within = numbers(text, "Tolerance", "`-cost`")
    assert (call_within, most_within) == (ENTRY, 2 * ENTRY), "performance.md bounds a call by" \
        " %d and %d, and a tick's entry and rte are %d" % (call_within, most_within, ENTRY)
    stale, read = [], []
    sys.path.insert(0, os.path.join(ROOT, "ym"))
    import cost as raster
    entry = entry_cycles(os.path.join(ROOT, "ym", "test", COST_TUNES[0] + ".ym"))
    subtracted, tolerance = numbers(text, "Overhead", "SNDH entry")
    assert tolerance == 1, "allow one cycle for the profiler"
    if subtracted != raster.ENTRY or abs(entry - raster.ENTRY) >= tolerance:
        stale.append("performance.md reads %d cycles of the SNDH entry and ym/cost.py subtracts"
                     " %d, and the profiler counts %.2f" % (subtracted, raster.ENTRY, entry))
    read.append("the SNDH entry %.2f cycles a call" % entry)
    for tune in COST_TUNES:
        row = re.search(r"^\| %s \| YMXR \| (\d+) \| (\d+) \| (\d+) \|$" % re.escape(tune), text, re.M)
        assert row, "performance.md's table has no YMXR row for " + tune
        made, average, near, most = calls(os.path.join(ROOT, "ym", "test", tune + ".ym"), vbls, counted)
        said_row = tuple(int(x) for x in row.groups())
        if not (abs(average - said_row[0]) <= average_within and abs(near - said_row[1]) <= call_within
                and abs(most - said_row[2]) <= most_within):
            stale.append("performance.md reads %s for %s, and the run measures %s" % (
                "/".join(row.groups()), tune, "/".join(str(x) for x in (average, near, most))))
        read.append("%s %d/%d/%d over the first %d of %d calls" % (tune, average, near, most, counted, made))
    _, unit, peak = numbers(text, "Synergy Credits", "YMXR")
    assert unit == 30, "unit 1 refill width"
    _, _, _, most = calls(os.path.join(ROOT, "ym", "test", "Synergy Credits.ym"), vbls, counted, unit=1)
    if abs(most - peak) > most_within:
        stale.append("Synergy Credits at unit 1 lists %d, measured %d" % (peak, most))
    read.append("Synergy Credits at unit 1 %d at most" % most)
    frames, earliest = numbers(text, "First write after VBL", FIRST_TUNE)
    got = first_writes(os.path.join(ROOT, "ym", "test", FIRST_TUNE + ".ym"), frames)
    # The lowest number changes with the phase of the VBL to the instruction
    # that it interrupts: a title that was one byte longer changed it by 2
    # cycles. It must be within one bus slot of the shifter, 4 cycles.
    if abs(min(got) - earliest) > 4:
        stale.append("first write on %s lists %d, measured %d" % (FIRST_TUNE, earliest, min(got)))
    read.append("%s's first write at least %d cycles after the VBL over %d frames, %.0f on average"
                % (FIRST_TUNE, min(got), frames, sum(got) / float(frames)))
    assert not stale, "\n".join(stale)
    return "the runs of a program of -perf as performance.md reads them: " + "; ".join(read)


# The program for a real ST that tests the read with a patched displacement:
# its source, its builder, and the README.md with the table with which -xpatch
# compares a run.
XPATCH_DIR = os.path.join(ROOT, "68k", "test", "st")
# The number of VBLs for a run of it under Hatari. TOS boots, its desktop
# starts the program, and then come six cases at five levels each and the wait
# for a key.
XPATCH_VBLS = 8000
XPATCH_CASES = "ZAHEIP"
# The line for a case: its letter and level, the counts N, O and X, and the
# form of its store.
XPATCH_LINE = re.compile(r"([ZAHEIP])([0-7]) N=(\d{5}) O=(\d{5}) X=(\d{5}) \S.*")


def xpatch_levels(said):
    """The levels in a cell of README.md's table, such as 3, "6 and 7" or "3
    to 7"."""
    m = re.fullmatch(r"(\d) to (\d)", said)
    if m:
        return list(range(int(m.group(1)), int(m.group(2)) + 1))
    m = re.fullmatch(r"(\d) and (\d)", said)
    if m:
        return [int(m.group(1)), int(m.group(2))]
    assert re.fullmatch(r"\d", said), "README.md's table names the levels %r" % said
    return [int(said)]


def xpatch_count(said):
    """A count in README.md's table as (lowest, highest), from a text such as
    0, 50,000 or "1 to 99". It is None for "the rest"."""
    if said == "the rest":
        return None
    m = re.fullmatch(r"([\d,]+)(?: to ([\d,]+))?", said)
    assert m, "README.md's table counts %r" % said
    least = int(m.group(1).replace(",", ""))
    return least, int((m.group(2) or m.group(1)).replace(",", ""))


def xpatch_table():
    """Reads README.md. Returns its text, the number of iterations of a case,
    and the counts under Hatari. These have for each case and level the
    lowest and the highest of N, O and X, and which of the three is the
    rest, that is, the iterations minus the other two."""
    text = open(os.path.join(XPATCH_DIR, "README.md")).read()
    output = re.search(r"`XPATCH, (\d+) iterations a case`", text)
    assert output, "missing XPATCH output header"
    iterations = int(output.group(1))
    at = text.find("## The counts under Hatari")
    assert at >= 0, "README.md has no counts under Hatari"
    table = {}
    for row in re.finditer(r"^\| ([A-Z]) \| ([^|]+) \| ([^|]+) \| ([^|]+) \| ([^|]+) \|$",
                           text[at:], re.M):
        counts = [xpatch_count(cell.strip()) for cell in row.groups()[2:]]
        rest = [i for i, count in enumerate(counts) if count is None]
        assert len(rest) <= 1, "README.md's %s row has two rests" % row.group(1)
        if rest:
            least = sum(count[0] for count in counts if count is not None)
            most = sum(count[1] for count in counts if count is not None)
            counts[rest[0]] = (iterations - most, iterations - least)
        for level in xpatch_levels(row.group(2).strip()):
            assert (row.group(1), level) not in table, \
                "README.md's table counts %s%d twice" % (row.group(1), level)
            table[row.group(1), level] = (counts, rest[0] if rest else None)
    every = [(case, level) for case in XPATCH_CASES for level in range(3, 8)]
    assert sorted(table) == sorted(every), \
        "README.md's table counts %s" % " ".join("%s%d" % key for key in sorted(table))
    return text, iterations, table


def xpatch():
    """Runs the program for a real ST in 68k/test/st under Hatari (-xpatch),
    and compares the line for each case in its XPATCH.TXT with the table in
    its README.md. The builder makes the program. It is run twice in the
    same folder, cycle-exact on an ST at 8 MHz, under the TOS image in TOS.
    The first run creates the file, and the second adds its lines to it.

    The first line of a run has the iterations, the machine and the TOS.
    Then comes a line for each case, Z to P, at level 3, which TOS leaves,
    and at levels 4 to 7. The console shows the lines of the run in the
    same order. README.md must quote the first line and the line of a case
    exactly as the program writes them."""
    text, iterations, table = xpatch_table()
    work = tempfile.mkdtemp(prefix="xpatch")
    program = os.path.join(work, "XPATCH.PRG")
    built = spawned([sys.executable, os.path.join(XPATCH_DIR, "build.py"), program],
                           capture_output=True)
    assert built.returncode == 0, built.stdout.decode() + built.stderr.decode()
    before = b""
    for run in (1, 2):
        console = os.path.join(work, "console%d.txt" % run)
        spawned([HATARI, "--tos", TOS, "--machine", "st", "--cpuclock", "8",
                        "--cpu-exact", "on", "--compatible", "on", "--memsize", "4",
                        *HATARI_FLAGS,
                        "--sound", "off", "--conout", "2", "--fast-forward", "on",
                        "--disable-video", "1", "--run-vbls", str(XPATCH_VBLS),
                        "--log-level", "fatal", "XPATCH.PRG"], cwd=work, env=HATARI_ENV,
                       stdin=subprocess.DEVNULL, stdout=open(console, "wb"),
                       stderr=subprocess.STDOUT, timeout=600)
        shown = open(console, "rb").read()
        written = os.path.join(work, "XPATCH.TXT")
        assert os.path.isfile(written), \
            "XPATCH.TXT is absent after XPATCH.PRG ran under %s for %d VBLs; the console ends:\n%s" % (
                TOS, XPATCH_VBLS, shown[-600:].decode("latin-1"))
        whole = open(written, "rb").read()
        assert whole.startswith(before), \
            "run %d of XPATCH.PRG left XPATCH.TXT without the lines of run 1 at its head" % run
        assert len(whole) > len(before), "run %d of XPATCH.PRG added 0 bytes to XPATCH.TXT" % run
        kept, before = whole[len(before):], whole
        assert kept in shown, "the console's lines differ from XPATCH.TXT's under %s:\n%s" % (
            TOS, kept.decode("latin-1"))
        lines = kept.decode("latin-1").split("\r\n")
        assert lines[-1] == "", "XPATCH.TXT ends in a line without CR and LF"
        lines = lines[:-1]
        opens = "XPATCH, %d iterations a case" % iterations
        assert lines[0] == opens, "run %d's lines in XPATCH.TXT open with %r, and README.md" \
            " reads %r" % (run, lines[0], opens)
        assert lines[1] == "_MCH $00000000 ST, _CPU 0", \
            "XPATCH.TXT reads Hatari's ST as %r" % lines[1]
        assert re.fullmatch(r"(EmuTOS, )?TOS \d\.\d\d( in the header)?", lines[2]), \
            "XPATCH.TXT reads the TOS as %r" % lines[2]
        cases = [XPATCH_LINE.fullmatch(line) for line in lines[3:]]
        assert all(cases), "XPATCH.TXT has the lines %r" % lines[3:]
        ran = [(m.group(1), int(m.group(2))) for m in cases]
        every = [(case, level) for case in XPATCH_CASES for level in range(3, 8)]
        assert ran == every, "XPATCH.TXT has the cases %s" % " ".join("%s%d" % key for key in ran)
        assert "`%s`" % lines[0] in text, "README.md quotes another first line than %r" % lines[0]
        forms = {m.group(1): m.group(0).split(" ", 4)[4] for m in cases}
        quoted = [XPATCH_LINE.fullmatch(line.strip()) for line in text.split("\n")
                  if re.fullmatch(r" +[ZAHEIP][0-7] N=.*", line)]
        assert quoted and all(m and m.group(0).split(" ", 4)[4] == forms[m.group(1)]
                              for m in quoted), \
            "README.md quotes a case's line in another form than %r" % forms
        departs, ranged = [], []
        for m in cases:
            key = (m.group(1), int(m.group(2)))
            counts, rest = table[key]
            got = [int(m.group(i)) for i in (3, 4, 5)]
            if sum(got) != iterations or not all(least <= n <= most
                                                 for n, (least, most) in zip(got, counts)):
                departs.append("%s, and README.md's table reads %s" % (m.group(0), ", ".join(
                    "%s=%d" % (what, least) if least == most else
                    "%s=%d to %d" % (what, least, most)
                    for what, (least, most) in zip("NOX", counts))))
            ranged += ["%s%d %s=%d" % (key + ("NOX"[i], got[i])) for i, (least, most)
                       in enumerate(counts) if least != most and i != rest]
        assert not departs, "under %s:\n%s" % (TOS, "\n".join(departs))
    return ("XPATCH.PRG of %d bytes under %s, %s: the %d lines read as README.md's table, %s"
            % (os.path.getsize(program), os.path.basename(TOS), lines[2], len(cases),
               ", ".join(ranged)))


def hatari(ym, code, symbols, perf=False):
    """Plays a tune under Hatari, in a program with an SNDH file. It compares
    the frames in the trace with the model and counts the ticks. code and
    symbols are those of the SNDH core, which includes the player. With
    perf the core has the raster monitor. The switches of this run also
    select the core in the SNDH file."""
    work = tempfile.mkdtemp()
    file, report = convert(ym, work)
    bound = bind(file, work)
    assert bound is not None, "the binder rejected the tune"
    tune = Tune(bound, work)
    # The trace is cut into frames at the VBL, and with -vbl below the program
    # plays from it (BINARIES.md 4.3). The ST of Hatari refreshes at 50 Hz
    # here, so the tune must also play at 50 Hz.
    assert tune.rate == 50, "-hatari requires tunes at 50 Hz, and this one plays at %d" % tune.rate
    defer, lookup = needs(tune.effects)
    defer, lookup = defer or "ymxr_bank1" in symbols, lookup or "ymxr_look" in symbols
    if defer != ("ymxr_bank1" in symbols) or lookup != ("ymxr_look" in symbols):
        # If a row needs the deferred start or the lookup (a mapping, a cut or
        # copy from frame), the tool writes a core that has it (BINARIES.md
        # 2.1), so assemble the same one here.
        code, symbols = assemble("YMXR_sndh.S", defines=[
            d for d in DEFINES if d not in (DEFER_ON, MAP_ON)]
            + ([DEFER_ON] if defer else []) + ([MAP_ON] if lookup else []))
    sndh = os.path.join(work, "TUNE.SND")
    # These switches select the core in the file. The comparison below fails
    # if it is not the core that was assembled here, so a switch that is
    # missing here is found. PC-relative reads are the default of the tool,
    # and a run with -abs passes -abs for the other core.
    r = spawned([os.path.join(ROOT, "bin", "ymxr-sndh"), "-silent", "-carried", "-vbl",
                        "-t" + os.path.basename(ym)] + (["-raster"] if perf else [])
                       + (["-lean"] if LEAN else [])
                       + ([] if PCREL else ["-abs"]),
                       input=file, capture_output=True)
    assert r.returncode == 0, r.stderr.decode()
    sndh_bytes = r.stdout
    open(sndh, "wb").write(sndh_bytes)
    prg = os.path.join(work, "YMXR.PRG")
    r = spawned([os.path.join(ROOT, "bin", "ymxr-prg"), "-silent",
                        "-r%d" % STUB_FRAMES], input=sndh_bytes, capture_output=True)
    assert r.returncode == 0, r.stderr.decode()
    open(prg, "wb").write(r.stdout)
    core = sndh_bytes.find(b"YMXS") - 12
    assert core >= 12, "the core is not in the SNDH file"
    # the longs at 28 and 32, and in a core with the lookup also the one at
    # 36, are offsets in the file (BINARIES.md 2.2)
    patched = 40 if "ymxr_look" in symbols else 36
    assert sndh_bytes[core:core + 28] == code[:28] \
        and sndh_bytes[core + patched:core + len(code)] == code[patched:], \
        "the core in the file is not the one assembled, its patched longs aside"
    trace = os.path.join(work, "trace.txt")
    r = spawned([HATARI, "--tos", TOS, "--machine", "st", "--cpuclock", "8",
                        "--cpu-exact", "on", "--compatible", "on", "--memsize", "4",
                        *HATARI_FLAGS,
                        "--sound", "off", "--conout", "2", "--fast-forward", "on",
                        "--disable-video", "1", "--run-vbls", str(STUB_FRAMES + 400),
                        "--log-level", "fatal", "--trace", "psg_write,video_vbl,mfp_write",
                        "--trace-file", trace, "YMXR.PRG"],
                       cwd=work, env=HATARI_ENV, stdin=subprocess.DEVNULL,
                       capture_output=True, timeout=900)
    said = re.search(BANNER, r.stdout.decode(errors="replace"))
    assert said, "the program did not print its address: " + r.stdout.decode(errors="replace")[-300:]
    sndh_at = int(said.group(1), 16)
    base = sndh_at + core
    frame = (base + symbols["ymxr_frame"], base + symbols["ymxr_reads"])
    stop = (base + symbols["YMXR_stop"], base + symbols["YMXR_play"])
    # one macro makes all four handlers, so the distance between the first two
    # is the length of each; in the build with the monitor they are longer
    handler = symbols["ymxr_tick1"] - symbols["ymxr_tick0"]
    ticks = [(base + symbols["ymxr_tick%d" % i], base + symbols["ymxr_tick%d" % i] + handler)
             for i in range(4)]
    # the handlers for a square come after these, two for each effect, and
    # then those for a source of one row
    square = symbols["ymxr_sq1"] - symbols["ymxr_sq0"]
    squares = [(base + symbols["ymxr_sq%d" % i], base + symbols["ymxr_sq%d" % i] + square)
               for i in range(4)]
    one = symbols["ymxr_one1"] - symbols["ymxr_one0"]
    ones = [(base + symbols["ymxr_one%d" % i], base + symbols["ymxr_one%d" % i] + one)
            for i in range(4)]
    # the two handlers for a target that writes several registers, also one
    # for each effect (68k/player/ticks.S, TICKW)
    two = symbols["ymxr_two1"] - symbols["ymxr_two0"]
    twos = [(base + symbols["ymxr_two%d" % i], base + symbols["ymxr_two%d" % i] + two)
            for i in range(4)]
    three = symbols["ymxr_three1"] - symbols["ymxr_three0"]
    threes = [(base + symbols["ymxr_three%d" % i],
               base + symbols["ymxr_three%d" % i] + three) for i in range(4)]
    # The two counted handlers, for one column and for several
    # (68k/player/ticks.S, TICKC and TICKW with a counter). Without a handler
    # in these lists, its writes would not belong to an effect. Its ticks
    # would then not be counted, and its registers not compared with the
    # model.
    cnt = symbols["ymxr_cnt1"] - symbols["ymxr_cnt0"]
    cnts = [(base + symbols["ymxr_cnt%d" % i], base + symbols["ymxr_cnt%d" % i] + cnt)
            for i in range(4)]
    env = symbols["ymxr_env1"] - symbols["ymxr_env0"]
    envs = [(base + symbols["ymxr_env%d" % i], base + symbols["ymxr_env%d" % i] + env)
            for i in range(4)]
    # the counted handler for three columns, which a start and a recut with a
    # cut use (68k/player/cut.S)
    cwide = symbols["ymxr_cwide1"] - symbols["ymxr_cwide0"]
    cwides = [(base + symbols["ymxr_cwide%d" % i], base + symbols["ymxr_cwide%d" % i] + cwide)
              for i in range(4)]
    # in a core with the lookup, each kind of lookup handler, from its label
    # to the label of its end (68k/player/lookup_ticks.S)
    looks = [[(base + symbols["ymxr_%s%d" % (kind, i)], base + symbols["ymxr_%s%d_end" % (kind, i)])
              for kind in ("lk", "lc", "lt", "ln", "lb", "lv", "le", "lf", "lg", "lh")
              if "ymxr_%s%d_end" % (kind, i) in symbols]
             for i in range(4)]
    # With the deferred start, every handler has a copy in bank 1, BANK bytes
    # further. Each effect then has an installer, which the tick that makes a
    # pending start runs, so its writes belong to that tick. The installers
    # come after the banks. In a core with the lookup they come before bank 1,
    # and with the ring also before the handlers. So the last one ends at the
    # first of ymxr_reach, ymxr_bank1 and ymxr_handlers that comes after it.
    bank = bank_of(symbols) if "ymxr_bank1" in symbols else None
    installers = []
    if bank is not None:
        last = min(symbols[name] for name in ("ymxr_reach", "ymxr_bank1", "ymxr_handlers")
                   if symbols[name] > symbols["ymxr_inst3"])
        ends = [symbols["ymxr_inst1"], symbols["ymxr_inst2"], symbols["ymxr_inst3"], last]
        installers = [(base + symbols["ymxr_inst%d" % i], base + ends[i]) for i in range(4)]

    # the register steps of a tune with syncs, which belong to the frame, and
    # the handler of each effect for a sync target, from its beginning
    # (68k/player/sync.S, handlers.S). After the steps comes ymxr_syncfix, or
    # ymxr_syncinit in a core without the lookup and the ring.
    synced = [(base + symbols["ymxr_sregs"],
               base + symbols.get("ymxr_syncfix", symbols["ymxr_syncinit"]))]
    if "ymxr_skregs" in symbols:
        synced.append((base + symbols["ymxr_skregs"], base + symbols["ymxr_treads"]))
    syn = symbols["ymxr_syn1"] - symbols["ymxr_syn0"]
    syns = [(base + symbols["ymxr_syn%d_pads" % i], base + symbols["ymxr_syn%d_pads" % i] + syn)
            for i in range(4)]
    # the handler of each effect for copy from frame, in a core with the
    # lookup (68k/player/copy.S)
    cxs = [(0, 0)] * 4
    if "ymxr_cx0" in symbols:
        cx = symbols["ymxr_cx1"] - symbols["ymxr_cx0"]
        cxs = [(base + symbols["ymxr_cx%d" % i], base + symbols["ymxr_cx%d" % i] + cx)
               for i in range(4)]

    def where(pc):
        if frame[0] <= pc < frame[1] or any(lo <= pc < hi for lo, hi in synced):
            return "frame"
        if stop[0] <= pc < stop[1]:
            return "stop"
        for i in range(4):
            if installers and installers[i][0] <= pc < installers[i][1]:
                return i
        if bank is not None and base + symbols["ymxr_bank1"] <= pc < base + symbols["ymxr_bank1"] + bank:
            pc -= bank
        for i in range(4):
            if (ticks[i][0] <= pc < ticks[i][1]
                    or squares[i][0] <= pc < squares[i][1]
                    or ones[i][0] <= pc < ones[i][1]
                    or twos[i][0] <= pc < twos[i][1]
                    or threes[i][0] <= pc < threes[i][1]
                    or cnts[i][0] <= pc < cnts[i][1]
                    or envs[i][0] <= pc < envs[i][1]
                    or cwides[i][0] <= pc < cwides[i][1]
                    or syns[i][0] <= pc < syns[i][1]
                    or cxs[i][0] <= pc < cxs[i][1]
                    or any(lo <= pc < hi for lo, hi in looks[i])):
                return i
        return None

    # The trace as a list of frames. Each has its events as (kind, reg,
    # value), its length in MFP clocks, and by effect the time when a handler
    # stopped its timer and when an installer changed it.
    frames = []
    clock = None
    current = []
    stops = {}
    installed = {}
    start = 0                           # the video cycle at which the VBL
                                        # exception of the frame came
    last = 0                            # the video cycle of the latest line
    wrapped = False                     # a video frame began in this frame
    frame_cycles = 0
    stamped = []                        # every chip write: its owner, register
                                        # and value, the video cycle of its
                                        # bus access, whether a handler for a
                                        # sync target wrote it, and the video
                                        # cycle at which its instruction
                                        # starts
    stamped_frame = []                  # the frame of each write
    # The bus access of each chip write and of each write to the control
    # register of a timer, in cycles from the first video frame of the trace.
    # video_cyc starts again at 0 in each video frame. This is seen from a
    # value that is more than half a frame below the one before.
    stamped_at = []
    controls = []                       # (register, value, cycle)
    wraps, seen = 0, 0

    def since(video_cyc):
        """The MFP clocks from the VBL exception of the frame to a write. If
        the exception waits for a tick until after the first cycle of the
        next video frame, that tick is counted on from the video frame
        before."""
        return (video_cyc - start + (frame_cycles if wrapped else 0)) * MFP_PER_CPU

    for line in open(trace, errors="replace"):
        v = VBLV.match(line)
        if v:
            last = int(v.group(1)) + int(v.group(2))
            wrapped = True
            continue
        v = VIDEO_CYC.search(line)
        if v:
            last = int(v.group(1))
            if last < seen - VIDEO_FRAME // 2:
                wraps += 1
            seen = last
        v = VBLA.match(line)
        if v:
            now = int(v.group(2))
            if clock is not None:
                frame_cycles = now - clock
                frames.append((current, (now - clock) * MFP_PER_CPU, stops, installed))
            clock = now
            start = last
            wrapped = False
            current = []
            stops = {}
            installed = {}
            continue
        w = WRITE.search(line)
        if w:
            pc = int(w.group(3), 16)
            if pc < ROM:
                current.append((where(pc), int(w.group(1), 16), int(w.group(2), 16)))
                cyc, access = CYCLE.search(line), ACCESS.search(line)
                stamped.append((where(pc), int(w.group(1), 16), int(w.group(2), 16),
                                int(cyc.group(1)) + int(access.group(1))
                                if cyc and access else None,
                                any(lo <= pc < hi for lo, hi in syns),
                                int(cyc.group(1)) if cyc else None))
                stamped_frame.append(len(frames))
                stamped_at.append(wraps * VIDEO_FRAME + int(cyc.group(1)) + int(access.group(1))
                                  if cyc and access else None)
            continue
        w = MFPW.search(line)
        if w:
            pc = int(w.group(4), 16)
            if pc < ROM:
                # a write by a handler, such as a timer that stops itself at
                # the marker, belongs to a tick, and any other one to the
                # frame
                reg, value = 0xFF000000 | int(w.group(1), 16), int(w.group(2), 16)
                access = ACCESS.search(line)
                if access and any(reg == t["ctrl"] for t in TIMER):
                    controls.append((reg, value, wraps * VIDEO_FRAME + int(w.group(3))
                                     + int(access.group(1))))
                at = where(pc)
                kind = "mfp_tick" if at in (0, 1, 2, 3) else "mfp"
                if kind == "mfp_tick" and installers \
                        and installers[at][0] <= pc < installers[at][1]:
                    # a write of an installer, in the tick that makes a
                    # pending start: from this time on the timer has its new
                    # rate
                    kind = "mfp_install"
                    installed.setdefault(at, (since(int(w.group(3))), []))[1].append(
                        (reg, value))
                elif kind == "mfp_tick" and reg == TIMER[at]["ctrl"] \
                        and (value >> TIMER[at]["shift"]) & 0x0F == 0:
                    stops[at] = since(int(w.group(3)))
                current.append((kind, reg, value))
    first = next(i for i, (events, _, _, _) in enumerate(frames)
                 if any(kind == "frame" for kind, _, _ in events))
    model = Model(tune)
    timers = Timers(tune.effects, [0, 0, 0, 0], [256] * 4,
                    {0xFFFFFA07: 0, 0xFFFFFA09: 0}, {0xFFFFFA13: 0, 0xFFFFFA15: 0})
    for events, _, _, _ in frames[:first]:
        timers.apply([(reg, value) for kind, reg, value in events if kind in ("mfp", "mfp_tick")])
    played = 0
    counted = [0, 0, 0, 0]
    expected = [0, 0, 0, 0]
    # The call runs early in a VBL, first the four steps of the effects in
    # order, and then all chip writes of the row. A tick can come between any
    # two of these operations (SPEC.md 4.2.1). It reads the effects whose step
    # has been done as the row leaves them, and the others as they were
    # before. The model is therefore stepped one effect at a time, and the
    # trace shows how far the call has come. Each step programs one timer, so
    # a write to the control or data register of an effect shows where that
    # step is. The first chip write of the frame shows that all four are done.
    #
    # For two ticks this is not in the trace. One comes in a row that does not
    # program a timer for its effect, before the first chip write of the
    # frame. The other comes within the step of its effect, which sets the
    # handler for the new source before it writes the timer. Both are compared
    # with the source that the effect was running, and if that does not match,
    # with the source of the step.
    def replay(events, f):
        """Compares the events of a frame with the model, and leaves the model
        as it is after the frame."""
        model.begin()
        # the effects at the start of the frame, for a frame without a chip
        # write in a tune with syncs
        before_ticks = None
        if tune.syncs:
            before_ticks = copy.copy(model)
            before_ticks.starts = []
            before_ticks.fx = copy.deepcopy(model.fx)
            before_ticks.fv = list(model.fv)
            before_ticks.chip = list(model.chip)
        # each effect as it was before its step, for a tick between the two
        # writes of a stop
        prestep = {}
        stepped = [False, False, False, False]
        writes = []
        want = None
        # the frame values before the register steps of the frame
        values = list(model.fv)

        def upto(i):
            """Steps effects 0 to i that have not been stepped, in the order
            of the frame."""
            for j in range(i + 1):
                if not stepped[j]:
                    prestep[j] = copy.deepcopy(model.fx[j])
                    model.step(j)
                    stepped[j] = True

        def owner(reg):
            """The effect whose step wrote a timer register, or None if the
            trace does not show it."""
            of = [i for i in OWNS.get(reg, ()) if tune.effects & 1 << i]
            if len(of) == 1:
                return of[0]
            of = [i for i in of if model.sets_select(i)]
            if len(of) == 1:
                return of[0]
            # Timers C and D share this register, and both effects write it.
            # The first write is that of effect 1. Later ones can be from
            # either, so they do not show which source runs.
            return of[0] if of and not stepped[of[0]] else None

        def wrote(at, kind, n):
            """The n writes of one tick of effect `kind`, from event `at` on,
            or None if there are other events between them. A handler
            writes its registers at the level of the interrupt, so a tick
            of another timer cannot come between two of them."""
            if at + n > len(events):
                return None
            got = []
            for one in events[at:at + n]:
                if one[0] != kind:
                    return None
                got.append((one[1], one[2]))
            return got

        def installs(at, kind):
            """Whether the tick of effect `kind` at event `at` writes the data
            register of its timer before the next tick of the effect. Only
            the installer of a deferred start writes the count there. Other
            handlers only write the chip and the end of interrupt. A timer
            with a higher priority can have a tick within the installer, so
            the ticks of other effects are skipped."""
            for one in events[at + 1:]:
                if one[0] == kind:
                    return False
                if one[0] == "mfp_install" and one[1] == TIMER[kind]["data"]:
                    return True
            return False

        def latched(at, kind):
            """Whether the tick of effect `kind` at event `at` comes between
            the two writes with which a step stops its timer: after the
            frame writes 0 to the select, and before it clears the pending
            bit."""
            timer = TIMER[kind]
            for one in reversed(events[:at]):
                if one[0] != "mfp":
                    continue
                if one[1] == timer["ier"] + 4 and not one[2] >> timer["bit"] & 1:
                    return False
                if one[1] == timer["ctrl"]:
                    return (one[2] >> timer["shift"]) & 0x0F == 0
            return False

        # A recut or a remap does not write a timer register, so the trace
        # does not show where its step is among the ticks. The replay does
        # that step at the first tick that does not match. This can be too
        # late. After a recut, for instance, the new cut can have the same
        # rows as the old one for some time. The replay then goes back to a
        # tick of the effect before that, the latest one first, does the step
        # there, and reads the events again from there. For this it keeps a
        # snapshot before each tick of an effect whose step has not been done.
        marks, tried = [], set()

        def snapshot():
            return (copy.deepcopy(model.fx), list(model.fv), list(model.row_writes),
                    list(stepped), list(writes), copy.deepcopy(want), list(counted),
                    list(model.chip), list(model.starts))

        at = 0
        while at < len(events):
            kind, reg, value = events[at]
            if kind == "mfp":
                i = owner(reg)
                if i is not None:
                    upto(i)
            elif kind == "frame":
                # The writes of a sync at a start are made in the step of its
                # effect, before the effects after it (SPEC.md 4.3 step 7). So
                # the steps are done up to the one with that sync, and the
                # writes of the frame come after all four.
                while len(writes) >= len(model.started_writes()) and not all(stepped):
                    upto(stepped.index(False))
                if want is None and len(writes) >= len(model.started_writes()):
                    started = model.started_writes()
                    want = model.writes()
                    # the chip after the syncs of the frame
                    model.apply(started + want)
                    want = started + want
                writes.append((reg, value))
            elif kind in (0, 1, 2, 3):
                if not stepped[kind] and not model.fx[kind]["running"]:
                    # before the step the effect did not run, so the tick is
                    # after it
                    upto(kind)
                if not stepped[kind] and installs(at, kind):
                    # The tick runs the installer of a start that the step has
                    # armed (SPEC.md 4.8), so it is after the step. A frame
                    # that arms a start does not write the chip or the timer.
                    upto(kind)
                if not stepped[kind]:
                    marks.append((at, kind, snapshot()))
                fx = model.fx[kind]
                if stepped[kind] and prestep.get(kind, {}).get("running") \
                        and (not fx["running"] or latched(at, kind)):
                    # A tick that was pending before a stop or a timer reset
                    # runs between the two writes of the step: the stop of the
                    # timer, and the clear of its pending bit. It reads the
                    # source that the step has stopped (SPEC.md 2.3.3, 4.2.1).
                    stopped = model.fx[kind]
                    model.fx[kind] = copy.deepcopy(prestep[kind])
                    w, then = model.tick(kind)
                    got = wrote(at, kind, len(w))
                    model.fx[kind] = stopped
                    assert got is not None and masked(got) == masked(w), \
                        "frame %d: a tick of effect %d after its stop wrote %s, not %s" % (
                            f, kind, got, w)
                    counted[kind] += 1
                    at += len(w)
                    continue
                assert fx["running"], \
                    "frame %d: a tick of effect %d with no source running; the frame's events %s" % (
                        f, kind, events)
                before = dict(fx)
                # the order of the writes of a sync depends on the chip
                chip = list(model.chip)
                w, then = model.tick(kind)
                got = wrote(at, kind, len(w))
                if not stepped[kind] and (got is None or masked(got) != masked(w)):
                    # the tick came after the step of the effect
                    model.fx[kind] = before
                    model.chip = list(chip)
                    tried.add(at)
                    upto(kind)
                    assert model.fx[kind]["running"], \
                        "frame %d: a tick of effect %d with no source running" % (f, kind)
                    w, then = model.tick(kind)
                    got = wrote(at, kind, len(w))
                if model.copying(kind) and (got is None or masked(got) != masked(w)):
                    # Copy from frame reads the frame values that the register
                    # steps have stored before the tick. These are the values
                    # of the row up to one of the steps, in their order. Which
                    # step this is, is not in the trace if the row does not
                    # write a register there (SPEC.md 4.4).
                    upto(3)
                    steps = row_writes(model.playing)
                    kept = model.fv
                    model.chip = list(chip)
                    for k in range(len(steps) + 1):
                        model.fv = list(values)
                        for register, value in steps[:k]:
                            model.fv[register] = value
                        stored = model.ticking(kind)
                        got = wrote(at, kind, len(stored))
                        if got is not None and masked(got) == masked(stored):
                            w = stored
                            break
                    model.fv = kept
                    model.chip = list(chip)
                    model.apply(w)
                if got is None or masked(got) != masked(w):
                    back = next((mark for mark in reversed(marks)
                                 if mark[1] == kind and mark[0] not in tried), None)
                    if back is not None:
                        mat, _, (fxs, fv, rw, was, wrote_, wanted, ticks, chip, starts) = back
                        tried.add(mat)
                        del marks[marks.index(back):]
                        model.fx, model.fv, model.row_writes = copy.deepcopy(fxs), list(fv), list(rw)
                        model.chip, model.starts = list(chip), list(starts)
                        stepped[:], writes[:], counted[:] = was, wrote_, ticks
                        want = copy.deepcopy(wanted)
                        upto(kind)
                        at = mat
                        continue
                assert got is not None, \
                    "frame %d: a tick of effect %d writes %d registers and the trace has %s" % (
                        f, kind, len(w), events[at:at + len(w)])
                assert masked(got) == masked(w), \
                    "frame %d: a tick of effect %d wrote %s, not %s; the frame's events %s; the row %s" % (
                        f, kind, got, w, events, model.playing)
                counted[kind] += 1
                at += len(w) - 1
            at += 1
        upto(3)
        if want is None:
            started = model.started_writes()
            want = model.writes()
            model.apply(started + want)
            want = started + want
        if not writes and want and tune.syncs:
            # If the trace does not have a chip write for a frame, its place
            # among the ticks is not known, and its step 4 may come before
            # them. The syncs that it leaves to an effect are then those of
            # the effects before the ticks (SPEC.md 4.4.1).
            for j in range(4):
                before_ticks.step(j)
            if not before_ticks.started_writes() + before_ticks.writes():
                want = []
        assert masked(writes) == masked(want), "frame %d writes %s, not %s" % (f, writes, want)

    row_lengths = []
    synced_at = []                      # the voices that each frame syncs
    started_at = []                     # the syncs at a start of each frame,
                                        # as (effect, voice)
    # for each frame its frame values before it, and the row as it becomes
    # current at a sync target (Model.point), with which each tick is compared
    # below
    rows_made = []
    for f, (events, clocks, stops, installed) in enumerate(frames[first:first + STUB_FRAMES]):
        if model.row == tune.R:
            # after the last row of a tune that plays once, the call reports
            # the end and leaves every register (SPEC.md 4.6), and the model
            # does not have a row for it
            assert not [one for one in events if one[0] == "frame"], \
                "frame %d: the call after the last row writes %s" % (f, events)
            break
        was = list(counted)
        fv_before = list(model.fv)
        replay(events, f)
        # the voices that the frame syncs in step 4, and those that its steps
        # sync at a start (SPEC.md 4.3 step 7)
        synced_at.append(set(getattr(model, "synced_now", []))
                         | {v for _, v, _ in model.starts})
        started_at.append([(i, v) for i, v, _ in model.starts])
        rows_made.append((fv_before, dict(model.point), list(model.point_fv),
                           dict(model.started)))
        # the sync length of each voice in the row, less 1 (SPEC.md 1.12.2)
        row_lengths.append([model.length_of(model.playing, v) for v in range(3)])
        played += 1
        timers.apply([(reg, value) for kind, reg, value in events if kind == "mfp"])
        for i in range(4):
            # the ticks from the replay, because a tick for a target of
            # several registers has several writes in the trace
            got = counted[i] - was[i]
            # A timer that its handler stopped only has ticks until that
            # write. One that an installer changed has its old rate before the
            # write, and the new one after it.
            end = stops.get(i, clocks)
            if i in installed:
                at, writes = installed[i]
                want_ticks = timers.expected(i, at)
                timers.apply(writes)
                want_ticks += timers.expected(i, end - at)
            else:
                want_ticks = timers.expected(i, end)
            expected[i] += want_ticks
            if os.environ.get("YMXR_TICKS") and abs(got - want_ticks) > 1:
                print("frame %d: effect %d ticked %d, the rates say %d; mode %s count %s;"
                      " stopped at %s, installed at %s, of %d clocks" % (
                          f, i, got, want_ticks, timers.mode, timers.count, stops.get(i),
                          installed[i][0] if i in installed else None, clocks))
        timers.apply([(reg, value) for kind, reg, value in events if kind == "mfp_tick"])
    # The number of ticks tests the rates, not the phase. A timer that is
    # stopped or restarted within a frame is counted for the whole frame, so a
    # difference of five in a hundred is allowed. With a wrong prescaler it
    # would be half or more. The value of every tick is compared with its row
    # above. YMXR_TICKS=1 prints the frames in which the two numbers differ.
    #
    # The build with the monitor needs more time, for a mark at each end of a
    # handler and for the bar in the call, so a real MFP misses ticks of a
    # fast timer. With perf the number may therefore be lower.
    for i in range(4):
        if expected[i] or counted[i]:
            allowed = 1 + expected[i] // 20
            assert counted[i] - expected[i] <= allowed, \
                "effect %d ticked %d times, the rates allow %d" % (i, counted[i], expected[i])
            assert perf or expected[i] - counted[i] <= allowed, \
                "effect %d ticked %d times, the rates say %d" % (i, counted[i], expected[i])
    stopped = [(reg, value) for events, _, _, _ in frames[first + STUB_FRAMES - 1:first + STUB_FRAMES + 3]
               for kind, reg, value in events if kind == "stop"]
    assert masked(stopped) == masked(HUSHED), "the stop wrote %s" % stopped
    # Each sync, of a frame or of a tick, must have the five writes of SPEC.md
    # 1.12.3 in a row and from one owner:
    #
    # 1. 2 to the fine register
    # 2. 0 to the coarse one, less than a step later
    # 3. 15 to the coarse one, 2n steps after the first write
    # 4. the fine value, less than a step later
    # 5. the coarse value, less than a step later
    #
    # A step of the tone generator is 32 cycles of the ST's CPU, in which
    # Hatari counts. Each write is timed at its bus access (ACCESS).
    #
    # n is the sync length of the voice. In a sync of the frame it is that of
    # the frame's row. In a tick it is that of the row or of the row before.
    # Once a tick of an effect in a frame has that of the row, all later ones
    # have it too (5.1). The run under Unicorn checks which tick has which,
    # from the first byte of the handler.
    #
    # A sync belongs to the frame if the model syncs that voice in the frame,
    # and to a tick if a handler for a sync target writes it. If a gap in a
    # sync goes across the end of the late times on a line of LATE_LINES, the
    # sync is counted separately, and that gap is not checked. All other gaps
    # are.
    waits = []
    apart = []                          # each sync with a gap across it:
                                        # (frame, owner, voice, gaps, which)
    # (frame, effect) of each tick with the length of the row
    rows_of_ticks = set()
    tick_syncs = []                     # the sync of each tick: (frame,
                                        # effect, voice, steps, fine, coarse)

    def gap(a, b):
        # a gap can go across the start of a video frame, where the video
        # cycles of the trace start again at 0
        return b - a if b >= a else b - a + VIDEO_FRAME
    past = 0                            # the write after the last sync
    starts_timed = []                   # each sync at a start: (frame,
                                        # effect, the cycle of write 1)
    tick_times = {}                     # write 1 of each tick, by effect
    for k, (owner, reg, value, at, by_sync, _) in enumerate(stamped):
        if k < past or reg > 5 or reg % 2 == 1 or value != 2 or at is None:
            continue
        v = reg // 2
        f = stamped_frame[k] - first
        syncing = by_sync or (owner == "frame" and 0 <= f < len(synced_at)
                              and v in synced_at[f])
        if not syncing:
            continue
        five = stamped[k:k + 5]
        assert [(o, r) for o, r, _, _, _, _ in five] == [(owner, 2 * v), (owner, 2 * v + 1),
                                                          (owner, 2 * v + 1), (owner, 2 * v),
                                                          (owner, 2 * v + 1)] \
            and five[1][2] == 0 and five[2][2] == 15 and None not in [w[3] for w in five], \
            "frame %d: a sync of voice %s by %s writes %s" % (
                f, "ABC"[v], owner, [(r, x) for _, r, x, _, _, _ in five])
        past = k + 5
        if owner == "frame" and 0 <= f < len(started_at) \
                and v in [w for _, w in started_at[f]]:
            starts_timed.append((f, next(i for i, w in started_at[f] if w == v), stamped_at[k]))
        elif by_sync:
            tick_times.setdefault(owner, []).append(stamped_at[k])
        spans = [gap(five[j][3], five[j + 1][3]) for j in range(4)]
        across = [late_across(five[j][5], five[j + 1][5]) for j in range(4)]
        # the time from write 1 to write 3 goes across it if one of the two
        # gaps does
        across[1] = across[0] or across[1]
        good = steps(spans)
        if any(across):
            apart.append((f, owner, v, spans, across))
        assert all(good[j] or across[j] for j in range(4)), \
            "frame %d: a sync of voice %s by %s has gaps of %s cycles, not under 32," \
            " 64n from write 1 to write 3, under 32 and under 32" % (
                f, "ABC"[v], owner, spans)
        if not good[1]:
            # the first two gaps go across it and do not match, so the sync
            # length cannot be read
            continue
        waits.append(spans[0] + spans[1])
        n = (spans[0] + spans[1]) // 64
        if owner != "frame" and 0 <= f < len(rows_made):
            tick_syncs.append((f, owner, v, n, five[3][2], five[4][2]))
        if 0 <= f < len(row_lengths):
            row = row_lengths[f][v] + 1
            if owner == "frame":
                assert n == row, "frame %d: the frame syncs voice %s for %d steps, and the" \
                    " row's sync length is %d" % (f, "ABC"[v], n, row)
            else:
                before = row_lengths[f - 1][v] + 1 if f > 0 else 1
                assert n in (row, before), "frame %d: a tick of effect %s syncs voice %s for %d" \
                    " steps, and the sync lengths are %d and %d before" % (
                        f, owner, "ABC"[v], n, row, before)
                if n == row != before:
                    rows_of_ticks.add((f, owner))
                assert not (n == before != row and (f, owner) in rows_of_ticks), \
                    "frame %d: a tick of effect %s has the row before's sync length after one" \
                    " with the row's" % (f, owner)
    if tune.syncs:
        assert waits, "a tune that syncs a voice has no sync on Hatari"
    one_state(tick_syncs, rows_made)
    # For each sync at a start, two times from the trace (SPEC.md 4.3 step 7).
    # The first is the cycles from the bus access of the write that starts its
    # timer to that of write 1. The second is the time from write 1 to write 1
    # of the first tick, less a period. This is 0 if the sync is timed as that
    # of a tick at the start of the period would be. The period is the median
    # of the times between the next PERIODS ticks, because each tick can be
    # late.
    timed = []
    for f, i, at in starts_timed:
        timer = TIMER[i]
        control = [c for reg, value, c in controls if reg == timer["ctrl"] and c < at
                   and (value >> timer["shift"]) & 0x0F]
        after = [c for c in tick_times.get(i, []) if c > at][:PERIODS + 1]
        if control and len(after) == PERIODS + 1:
            period = sorted(b - a for a, b in zip(after, after[1:]))[PERIODS // 2]
            timed.append((f, i, at - control[-1], after[0] - at - period))
    # The player makes write 1 SSTART_CYCLES after the write of the select
    # (68k/player/sync.S). The first tick comes a period later, plus the
    # latency of its interrupt, less that of a tick at the start of the
    # period. A tick of another timer, or a sync of the frame at level 7, can
    # make this longer, so the median must be within 5 steps of 0.
    wait = equate("SSTART_CYCLES", symbols) if "SSTART_CYCLES" in symbols else None
    for f, i, offset, _ in timed:
        assert offset == wait, "frame %d: write 1 of effect %d's sync at a start is %d" \
            " cycles after the timer's start, not %d" % (f, i, offset, wait)
    if timed:
        middle = sorted(one[3] for one in timed)[len(timed) // 2]
        assert abs(middle) <= 5 * 32, "the first tick after a sync at a start is a median" \
            " of %d cycles from a period after it" % middle
    return played, sum(counted), waits, apart, timed


# The number of times between ticks after a sync at a start from which its
# period is measured.
PERIODS = 7


def one_state(tick_syncs, rows_made):
    """Compares each tick of a sync target with one side of the operation that
    makes a row current for the sync targets (SPEC.md 4.4.1, 5.1). A tick
    before it syncs with the length from the row before, and in copy from
    frame it goes to the frame values from before the row. A tick after it
    has the length of the row, and the frame values after it. The first
    tick after a start, or after the row becomes current, has the length
    for the first tick, and those after it have the length for the next
    ticks.

    tick_syncs has the sync of each tick, in the order of the trace, as
    (frame, effect, voice, steps, fine, coarse). rows_made has for each
    frame the frame values before it, and what the model has recorded for
    its row (Model.point).

    The operation does not have a write in the trace. The check therefore
    tries every place among the ticks of the frame, keeps those that match
    the ticks, and fails at a tick for which none is left."""
    def frozen(state):
        return tuple(sorted(state.items()))

    def current(state, begun, started, point):
        # first the starts of the frame, then the row becomes current
        state = dict(state)
        for i, length in started.items():
            if i not in begun:
                state[i] = (length, length)
        for i, (first, rowl, _, _) in point.items():
            state[i] = (first, rowl)
        return state

    by_frame = {}
    for one in tick_syncs:
        by_frame.setdefault(one[0], []).append(one)
    carried = {frozen({})}
    # The record of the row before. If its source was copy from frame, a tick
    # that comes before the frame starts its effect again still runs it.
    earlier = {}
    for f, (before, point, after, started) in enumerate(rows_made):
        # (whether the row is current, the effects that have started, and for
        # each effect its sync length less 1 for the next tick and for those
        # after it)
        live = {(False, frozenset(), state) for state in carried}
        for _, i, v, n, fine, coarse in by_frame.get(f, []):
            ways = set()
            for made, begun, state in live:
                state = dict(state)
                if made:
                    ways.add((True, begun, frozen(state)))
                    continue
                ways.add((False, begun, frozen(state)))
                if i in started and i not in begun:
                    # the tick comes after the start of the effect in the
                    # frame
                    ways.add((False, begun | {i},
                              frozen({**state, i: (started[i], started[i])})))
                ways.add((True, frozenset(started),
                          frozen(current(state, begun, started, point))))
            kept, seen = set(), []
            for made, begun, state in ways:
                state = dict(state)
                if i not in state:
                    # the frame starts the effect on a sync target, and it did
                    # not run on one before, so its tick is after the start
                    if i not in started:
                        kept.add((made, begun, frozen(state)))
                    continue
                first, rowl = state[i]
                ran = point if made or i in begun or i not in started else earlier
                copying = ran.get(i, (0, 0, 0, False))[3]
                values = after if made else before
                # the four bits of the coarse register (SPEC.md 4.4)
                period = (values[2 * v], values[2 * v + 1] & 0x0F)
                seen.append(("the row's" if made else "the row before's", first + 1,
                             period if copying else None))
                if first + 1 != n:
                    continue
                if copying and (fine, coarse & 0x0F) != period:
                    continue
                state[i] = (rowl, rowl)
                kept.add((made, begun, frozen(state)))
            assert kept, \
                "frame %d: a tick of effect %d syncs voice %s to %d, %d for %d steps, against" \
                " %s" % (
                    f, i, "ABC"[v], fine, coarse, n,
                    "; ".join("%s %d steps%s" % (side, steps, "" if period is None
                                                 else " to %d, %d" % period)
                              for side, steps, period in sorted(set(seen))))
            live = kept
        # the row becomes current after the last tick of the frame
        carried = {frozen(dict(state) if made else current(dict(state), begun, started, point))
                   for made, begun, state in live}
        earlier = point


# The vector that the 68000 uses if it does not find a vector on the bus when
# it acknowledges an interrupt: exception 24, the spurious interrupt.
SPURIOUS = 0x60


# The first word in the code of an effect (68k/player/effect.S, the EFFECT
# macro). For an effect that the tune does not use, it is a bra.w over its
# columns. For one that it uses, it is the opcode of the read: move.b
# d16(a1),d1 if the target column is live, and move.b #v,d1 if it is constant
# (DTX, SPEC.md 2.4). Init writes one of these. So if a subtune uses an effect
# and the next one does not, the word must be the branch again.
HEAD_BRANCH = 0x6000
HEAD_READ = (0x1229, 0x123C)


def heads(m, symbols):
    """The first words of the four effects after init."""
    return [int.from_bytes(bytes(m.mu.mem_read(
        CODE + symbols["ymxr_tick%d_over" % i], 2)), "big") for i in range(4)]


def want_heads(effects):
    return [HEAD_READ if effects & (1 << i) else (HEAD_BRANCH,) for i in range(4)]


def heads_are(got, effects):
    """Whether init writes these words for these effects."""
    return all(one in want for one, want in zip(got, want_heads(effects)))


# The three places in the code of each effect that read the mapping column
# (EFFECT in 68k/player/effect.S): the or at the head, and the reads for a
# start and for a remap. A live column is read with a displacement from a1,
# and a constant one as an immediate. For versions 7 to 9 all three are
# patched to the constant 0 (ymxr_col).
MAP_SITES = (("q", (0x8229, 0x0001)), ("c", (0x1229, 0x123C)), ("m", (0x1229, 0x123C)))


def mapping_sites(m, symbols):
    """The opcode and the operand at these three places for each effect. It is
    an empty list for a player without the lookup.
    """
    if "ymxr_look" not in symbols:
        return []
    return [[(m.word(CODE + symbols["%s_%d" % (site, 30 + i)]),
              m.word(CODE + symbols["%s_%d" % (site, 30 + i)] + 2))
             for site, _ in MAP_SITES] for i in range(4)]


def sites_are(got, version, effects):
    """Whether each of these places is right for the version of the table
    (68k/player/init.S, ymxr_col and ymxr_xcol). In version 10, and in
    version 11 for a tune with mappings (bit 5 of its effects byte), each
    reads a live column or a constant. In version 11 without mappings, the
    or at the head reads the cut column at 30 + i, live or constant, and
    the other two are the constant 0. For a table of 30 columns all are the
    constant 0.
    """
    maps = version == MAPPED or version == CUT and effects & 0x20
    for sites in got:
        for (site, ops), (op, operand) in zip(MAP_SITES, sites):
            if op not in ops:
                return False
            either = maps or version == CUT and site == "q"
            if not either and (op, operand) != (ops[1], 0):
                return False
    return True


# The tune of the kit with a deferred start. It is the first one in a set and
# in an SNDH file for a run with -defer (opening).
DEFERRING = os.path.join(ROOT, "doc", "conformance", "tunes", "deferred.ymxr")


def opening(defines):
    """The tunes to put first in a set, one for the deferred start and one for
    the lookup if the player of this run has it. ymxr-sndh then chooses the
    core that this run tests (BINARIES.md 2.1).
    """
    out = []
    if DEFER_ON in defines:
        out.append(DEFERRING)
    if MAP_ON in defines:
        out.append(mapped_tunes()[0][1])
    return out


def asked(defines):
    """The bits in the word of flags that the switches of the run set
    (BINARIES.md 2.3): 0 for the raster monitor, 1 for the lean tick, 2 for
    PC-relative reads, 6 for callbacks, and 7 for the ring."""
    return ((1 if "-dYMXR_PERF=1" in defines else 0)
            | (2 if "-dYMXR_AEOI=1" in defines else 0)
            | (0 if "-dYMXR_PCREL=0" in defines else 4)
            | (64 if CB_ON in defines else 0)
            | (128 if BUF_ON in defines else 0))


def flagged(flags):
    """The switches for the core whose word of flags is `flags` (BINARIES.md
    2.3), as main uses them to assemble the player."""
    return ((["-dYMXR_PERF=1"] if flags & 1 else [])
            + ([] if flags & 4 else ["-dYMXR_PCREL=0"])
            + (["-dYMXR_NEST=0", "-dYMXR_AEOI=1"] if flags & 2 else [])
            + ([DEFER_ON] if flags & 8 else []) + ([MAP_ON] if flags & 16 else [])
            + ([CB_ON] if flags & 64 else []) + ([BUF_ON] if flags & 128 else [])
            + ([] if flags & 136 else [LOOPS_IN]))


def pieces_of(name):
    """Reads the table of a core from go/binaries/data, where the build writes
    it beside the core (doc/LINKER.md, The library). It has:

    - pieces: (name, first byte, byte after the last)
    - masks and zeros: (offset, prefix)
    - twins: (copy, first)
    - aligns: (gap, base, anchor, add, word), with -1 as the word if add is
      a constant
    - fields: (offset, width, {piece: c}). In the file, first..last+c is
      for all pieces from first to last in the order of the table, each
      with c."""
    pieces, masks, zeros, twins, aligns, fields = [], [], [], [], [], []
    with open(os.path.join(ROOT, "go", "binaries", "data",
                           name.replace(".bin", ".pieces"))) as f:
        for line in f:
            word = line.split()
            if word and word[0] == "piece":
                pieces.append((word[1], int(word[2]), int(word[3])))
            elif word and word[0] == "mask":
                masks.append((int(word[1]), word[2]))
            elif word and word[0] == "zero":
                zeros.append((int(word[1]), word[2]))
            elif word and word[0] == "twin":
                twins.append((word[1], word[2]))
            elif word and word[0] == "align":
                aligns.append((word[1], int(word[2]), int(word[3]), int(word[4]),
                               int(word[5]) if len(word) == 6 else -1))
            elif word and word[0] == "field":
                moves = {}
                order = [piece[0] for piece in pieces]
                for one in word[3:]:
                    m = re.match(r"([a-z][a-z0-9]*_[0-9]+)(?:\.\.([a-z][a-z0-9]*_[0-9]+))?"
                                 r"([+-][0-9]+)$", one)
                    first = order.index(m.group(1))
                    last = order.index(m.group(2)) if m.group(2) else first
                    for piece in order[first:last + 1]:
                        moves[piece] = int(m.group(3))
                fields.append((int(word[1]), int(word[2]), moves))
    return pieces, masks, zeros, twins, aligns, fields


# The start and the remap of a square. A link with the short loops has other
# pieces for these, in the blocks of the short loops (68k/player/loops.S).
SQUARE_STARTS = ["square%d_3" % i for i in range(4)] + ["lookup_8", "lookup_10"]


def pieces_out(pieces, blocks_out):
    """The names of the pieces that a link without blocks_out leaves out."""
    blocks = {name.rsplit("_", 1)[0] for name, _, _ in pieces}
    looped = "loop" in blocks and "loop" not in blocks_out
    return {name for name, _, _ in pieces
            if name.rsplit("_", 1)[0] in blocks_out or looped and name in SQUARE_STARTS}


def link(core, table, blocks_out, tests):
    """Links the core without the pieces of the blocks in blocks_out
    (doc/LINKER.md, The link). Returns the bytes, and how many bytes each
    piece loses. The output of the tool is compared with this link. tests has
    the names of the blocks without code that remain (head_tests).

    Each gap gets the length that its align sets. Every field is lowered by
    c times the bytes that each piece in it loses. Each mask is written for
    the blocks that remain. In each table of a zero line, a handler that is
    left out has 0."""
    pieces, masks, zeros, twins, aligns, fields = table
    out = pieces_out(pieces, blocks_out)
    lost = {name: to - at for name, at, to in pieces if name in out}
    where = {name: (at, to) for name, at, to in pieces}

    def free(references, offset):
        while offset in references.values():
            offset = (offset + 2) & 255
        return offset

    def gaps(lost, references, pick):
        # The length of each gap for the reference of its effect. With pick,
        # the reference is chosen at the first gap of the effect that remains:
        # the one for which that gap has 0 bytes, or 2 bytes further if
        # another effect already has that one.
        def linked(x):
            return x - sum(lost.get(name, 0) for name, _, to in pieces if to <= x)
        for gap, base, anchor, add, word in aligns:
            if gap in lost:
                continue
            at, to = where[gap]
            if word >= 0:
                if pick and word not in references:
                    references[word] = free(references,
                                            (linked(at) + base - linked(anchor)) & 255)
                add = references[word]
            length = (linked(anchor) + add - linked(at) - base) % 256
            lost[gap] = (to - at) - length
    # The gaps are calculated for the references in the core and for the
    # chosen ones. The link uses the shorter result, and that of the core if
    # both are the same.
    carried = {}
    for one in aligns:
        if one[4] >= 0:
            carried.setdefault(one[4], struct.unpack(">h", core[one[4]:one[4] + 2])[0])
    as_carried, picked, references = dict(lost), dict(lost), {}
    gaps(as_carried, carried, False)
    gaps(picked, references, True)
    for word in carried:
        if word not in references:
            references[word] = free(references, carried[word])
    if sum(picked.values()) <= sum(as_carried.values()):
        lost, references = as_carried, carried
    else:
        lost = picked
    for copy, first in twins:
        assert lost.get(copy, 0) == lost.get(first, 0), \
            "piece %s loses %d bytes and %s, which it copies, %d" % (
                copy, lost.get(copy, 0), first, lost.get(first, 0))
    moved = bytearray(core)
    for at, width, moves in fields:
        by = sum(c * lost.get(name, 0) for name, c in moves.items())
        if by:
            # The word at 26 is the offset of the handlers from the first byte
            # of the core. It is unsigned (BINARIES.md 2.2), and more than
            # 32,767 in a buffered core with the lookup. Every other field is
            # a signed displacement, and a value that does not fit in it is an
            # error.
            form = ">b" if width == 1 else ">H" if at == 26 else ">h"
            moved[at:at + width] = struct.pack(form, struct.unpack(form, core[at:at + width])[0] - by)
    kept = set(one[0].rsplit("_", 1)[0] for one in pieces) - set(blocks_out) | tests
    for at, prefix in masks:
        moved[at:at + 2] = struct.pack(">H", sum(1 << i for i in range(16)
                                                 if "%s%d" % (prefix, i) in kept))
    for at, prefix in zeros:
        for i in range(4):
            if "%s%d" % (prefix, i) not in kept:
                moved[at + 2 * i:at + 2 * i + 2] = bytes(2)
    for at, offset in references.items():
        moved[at:at + 2] = struct.pack(">H", offset)
    out, start = bytearray(), 0
    for name, at, to in pieces:
        if lost.get(name, 0):
            out += moved[start:at] + bytes((to - at) - lost[name])
            start = to
    out += moved[start:]
    return bytes(out), lost


# An SNDH file that ymxr-sndh has linked (linked_file): its bytes from the
# first one of the core, the flags and the name of the core, the blocks left
# out, the assembled core and its symbols, its table (pieces_of), the bytes of
# the linked core, and how many bytes each piece loses.
LinkedFile = collections.namedtuple(
    "LinkedFile", "body flags name blocks_out core symbols table linked lost")


def linked_file(ym, defines):
    """Makes an SNDH file with ymxr-sndh for one tune, or for a list of tune
    files that ymxr-multi joins in their order. Returns a LinkedFile. The
    assembled core is linked here with the same blocks left out as the tool
    reports, and the bytes must be the same, except for the longs that the
    tool patches (doc/LINKER.md, The check)."""
    work = tempfile.mkdtemp()
    if isinstance(ym, list):
        r = spawned([os.path.join(ROOT, "bin", "ymxr-multi"), "-silent"] + ym,
                           capture_output=True)
        assert r.returncode == 0, r.stderr.decode()
        file = r.stdout
    else:
        file, _ = convert(ym, work)
    bits = asked(defines)
    r = spawned([os.path.join(ROOT, "bin", "ymxr-sndh")]
                       + (["-raster"] if bits & 1 else []) + (["-lean"] if bits & 2 else [])
                       + (["-pcrel"] if bits & 4 else ["-abs"])
                       + (["-callbacks"] if bits & 64 else [])
                       + (["-buffered"] if bits & 128 else []) + FILLS,
                       input=file, capture_output=True)
    assert r.returncode == 0, r.stderr.decode()
    said = re.search(r"the core: (\S+) linked for the set, (\d+) bytes? of (\d+)"
                     r"(?:, the blocks left out: ([a-z0-9, ]+))?", r.stderr.decode())
    assert said, "ymxr-sndh reports no linked core: " + r.stderr.decode()
    name, blocks_out = said.group(1), (said.group(4) or "").split(", ")
    made = r.stdout
    at = struct.unpack(">h", made[2:4])[0] + 2
    body = from_front(made[at:])
    flags = struct.unpack(">H", body[22:24])[0]
    assert core_name(flags) == name, "the file's flags read %s, and the report %s" % (
        core_name(flags), name)
    core_code, core_symbols = build(flagged(flags), "YMXR_sndh.S")
    table = pieces_of(name)
    # The report has only the blocks with code. What the heads test is read
    # from the rows of each tune here.
    tests = set()
    for one in ym if isinstance(ym, list) else [ym]:
        tests |= head_tests(Tune(bind(convert(one, work)[0], work), work))
    ours, lost = link(core_code, table, blocks_out, tests)
    assert len(ours) == int(said.group(2)), "the rig links %d bytes, and the tool %s" % (
        len(ours), said.group(2))
    # the longs at 28 and 32, and in a core with the lookup also the one at
    # 36, are offsets in the file (BINARIES.md 2.2)
    patched = 40 if "map" in name else 36
    assert body[:28] == ours[:28] and body[patched:len(ours)] == ours[patched:], \
        "the core ymxr-sndh linked is not the rig's link of %s, its patched longs aside" % name
    return LinkedFile(body, flags, name, blocks_out, core_code, core_symbols, table, ours, lost)


def moved_labels(symbols, first, made):
    """The symbols of the player, which begins at byte `first` of the core, at
    their places after the link in the LinkedFile made. Labels in pieces
    that are left out are not in it."""
    table, lost = made.table, made.lost
    # the pieces that are left out; a gap that remains can also have 0 bytes
    names = pieces_out(table[0], made.blocks_out)
    out = [(name, a, to) for name, a, to in table[0] if name in names]
    moved = Symbols()
    for sym, value in symbols.items():
        if sym not in symbols.text:
            moved[sym] = value
            continue
        # A label in a piece that is left out is left out too. A label of
        # BETWEEN keeps its distance to the first byte of the piece, counted
        # from the byte that the link has there, as a field does
        # (doc/LINKER.md).
        if sym not in BETWEEN and any(a <= first + value < to for _, a, to in out):
            continue
        # a label of the player moves by the bytes that the pieces of the
        # player before it lose
        moved[sym] = value - sum(lost.get(name, 0) for name, a, to in table[0]
                                 if a >= first and to <= first + value)
    moved.text = frozenset(sym for sym in symbols.text if sym in moved)
    return moved


def linked_player(ym, defines):
    """The player that ymxr-sndh links for one tune, or for a list of tune
    files as a set. It is cut out of the SNDH file (linked_file), and must
    be the same as the player that is assembled alone. Returns its bytes,
    its symbols at their places after the link, the line that the run
    prints for it, and the name of the core with the blocks left out."""
    made = linked_file(ym, defines)
    name, table, lost, ours = made.name, made.table, made.lost, made.linked
    code, symbols = build(flagged(made.flags))
    first = made.symbols["YMXR_init"] - symbols["YMXR_init"]
    assert made.core[first:] == code, "the player in %s is not the player assembled" % name
    moved = moved_labels(symbols, first, made)
    # the first byte of the player in the linked core, after the pieces of the
    # wrapper that are left out: for each effect the claim and the restore of
    # its timer
    start = first - sum(lost.get(name, 0) for name, _, to in table[0] if to <= first)
    # the reference of each effect, which the link chooses, from ymxr_refat
    if "ymxr_refat" in moved:
        for e in range(4):
            at = moved["ymxr_refat"] + 2 * e
            moved["ymxr_ref%d" % e] = moved["ymxr_ref"] + struct.unpack(
                ">H", ours[start + at:start + at + 2])[0]
    return ours[start:], moved, "%s linked, %d bytes of %d, %s left out" % (
        name, len(ours), len(made.core), ", ".join(made.blocks_out) or "no block"), \
        (name, set(made.blocks_out) - {""})


# The labels between pieces, each at the first byte of a piece. After the link
# they are at the first byte that is there (doc/LINKER.md):
#
# - ymxr_frame, before the code of effect 0
# - ymxr_handlers, from which the reach is measured
# - ymxr_tick0, the first general handler, from which bank 1 is measured
# - ymxr_bank1, before the first handler of that bank
# - ymxr_look, before the lookup handlers, which shows that a core has the
#   lookup
BETWEEN = ("ymxr_frame", "ymxr_handlers", "ymxr_tick0", "ymxr_bank1", "ymxr_look")


def played_on(at, code, symbols):
    """The player for a tune file: with -linked the one that ymxr-sndh links
    for it (doc/LINKER.md), and otherwise the assembled one."""
    if LINKED:
        linked = linked_player(at, DEFINES)
        return linked[0], linked[1]
    return code, symbols


# The checks before the tunes that get their player from played_on. With
# -linked these play their tunes on linked players.
LINKABLE = ("deferred", "mapped", "cutting", "copying", "loops")

# The tunes of -generated. Tune N comes from a random generator with seed N.
# So tune I of a run from seed S is tune S + I, and -generated1 -seedN plays
# only tune N. Without a number after the flag there are GENERATED_TUNES
# tunes, and without -seed the first seed is GENERATED_SEED.
GENERATED_TUNES = 20
GENERATED_SEED = 0

# The lanes of a generated tune. A lane is a group of targets that one timer
# can use. Each has the targets, the highest value of each column in a row of
# a source (YMXS, SPEC.md 2.1), the number of keys in a transformation of the
# last value, and the highest value of its entries (3.6).
#
# The targets of a lane have the same width, and their sources have the same
# form (SPEC.md 2.1, rules 2(d) and 2(f)). So each source of a lane can run on
# each of its targets, with each of its transformations. A source of `keys`
# has one column with a key of 128 or more. Every start maps it with 256
# entries, so the writer makes it a counted source (SPEC.md 3.1.6).
LANES = {"low": ((1, 3, 5, 13), (15,), 16, 15),
         "volume": ((6, 8, 9, 10), (31,), 32, 31),
         "keys": ((6, 8, 9, 10), (255,), 256, 31),
         "bytes": ((0, 2, 4, 11, 12), (255,), 256, 255),
         "mixer": ((7,), (63,), 64, 63),
         "tone": ((14, 15, 16), (255, 15), 16, 15),
         "noise": ((22, 23, 24), (31, 31), 32, 31),
         "envelope": ((20,), (255, 255), 256, 255),
         "voice": ((17, 18, 19), (255, 15, 31), 32, 31),
         "buzzer": ((21,), (255, 255, 15), 16, 15)}

# The lanes for which the generator sometimes writes a source in the other
# form of SPEC.md 3.1.6: counted where the writer would use a marker. For
# setEnvelope it is marked, in the form of 2.1.4, with a high byte from 0 to
# 127.
REFORMED = ("tone", "noise", "voice", "buzzer")

# The highest rate of a generated start or retune, in ticks a second. For
# divisor 4 only its ten slowest counts and 0 are used, which is at most 2,497
# ticks a second.
GENERATED_RATE = 1000

# The key for copy from frame among the sources of a generated tune, and the
# fraction of subtunes that can use it.
COPY_KEY = ("copy from frame", 0)
COPYING = 0.4


class Draws(random.Random):
    """A random.Random that uses only random() for each draw, so that a seed
    has the same sequence in every version of Python 3. random() and the
    seeding with a whole number do not change between versions, but choice,
    randrange and sample have changed."""

    def randrange(self, start, stop=None):
        if stop is None:
            start, stop = 0, start
        return start + int(self.random() * (stop - start))

    def randint(self, a, b):
        return self.randrange(a, b + 1)

    def choice(self, seq):
        return seq[self.randrange(len(seq))]

    def sample(self, population, k):
        pool, out = list(population), []
        for _ in range(k):
            out.append(pool.pop(self.randrange(len(pool))))
        return out


def reckoned(rows, by, count, rate=50):
    """For how many frames a source of `rows` rows that plays once runs from
    its start, with divisor `by` and count `count`, calculated as in the
    check of YMXS (YMXS, SPEC.md 6.4)."""
    return (rows * by * (count or 256) * rate + 153600 + 2457599) // 2457600


def drawn_rate(rng):
    """A divisor and a count for at most GENERATED_RATE ticks a second, or
    with divisor 4, which has a chance of one in thirteen."""
    by = rng.choice((4, 10, 10, 16, 16, 50, 50, 64, 64, 100, 100, 200, 200))
    least = min(-(-MFP_CLOCK // (GENERATED_RATE * by)), 246)
    return by, rng.choice([0] + list(range(least, 256)))


def drawn_source(rng, lane, name, marked):
    """A source for a lane. In the lanes with one marked column it is a
    square, a source of one row, or one with other rows. In the others it
    has 1 to 6 rows, and loops to a row or plays once. With marked, the
    high byte in each row for setEnvelope is from 0 to 127.

    For a player with short loops (-loops, -linked), a source of 3 to 6 rows
    with one marked column that loops is one: it loops to row 0, and has up
    to 16 rows. With -linked only one with an odd second row is, and the
    others are for the general handler. This draws no more numbers, so the
    rest of the tune is that of the other players."""
    _, most, _, _ = LANES[lane]
    shape = rng.choice(("square", "one", "rows")) if lane in ("low", "volume") else "rows"
    if shape == "square":
        count, repeat = 2, 0
    elif shape == "one":
        count, repeat = 1, 0
    else:
        count = rng.randint(1, 6)
        repeat = rng.choice(list(range(count)) + [None])
    highs = [127 if marked and c == 1 else most[c] for c in range(len(most))]
    rows = [[rng.randint(0, high) for high in highs] for _ in range(count)]
    if lane == "keys" and all(row[0] < 128 for row in rows):
        rows[rng.randrange(count)][0] = rng.randint(128, 255)
    if lane in ("low", "volume") and count > 2 and repeat is not None \
            and (LOOPS or LINKED and rows[1][0] & 1):
        # up to three times the rows, each time with other values
        repeat, times = 0, 1 + rows[0][0] % 3
        rows = [[(row[0] + 3 * k) % (highs[0] + 1)] for k in range(times) for row in rows][:16]
    return name, [row[0] if len(row) == 1 else row for row in rows], repeat


def generated_tune(rng, title, maps, defers, letters, cuts=None, copies=None):
    """Generates a tune on the timers in `letters`. Returns its structure, the
    edits of its rows and the forms of its sources, for effects_tune,
    edited and reformed.

    It has 8 to 24 rows at 50 Hz, and loops or plays once. R and the repeat
    row are multiples of 4, so the writer does not pad the table (tools.md
    4.4), and an edit of row N is in row N. Each timer has a lane whose
    registers no other timer of the tune writes. The register columns are
    therefore unset, except R7 at row 0 and a few registers that no lane
    writes, and the tune follows rules 1 and 2. Every register is the
    target of a lane with one register, so a timer finds a lane as long as
    there is a free register for each timer after it.

    The first start of a timer is in the first half of the rows. Each later
    row can have one operation for it:

    - a start of any source of the lane, in the frame or deferred, on a
      timer that runs or not. It can have the running rate with both resets
      clear, and then also the kept target and mapping, so that the row
      only sets the source column (SPEC.md 1.8.4).
    - a retune, or a remap to a transformation of the lane or to the
      identity. These only come if the effect runs both on the player and
      in the check of YMXS: with a source that loops, or with a deferred
      start of one that is pending. A source that plays once can end on the
      player before the row that the check calculates (YMXS, SPEC.md 6.4),
      and a retune after that would start a timer without a source.
    - a stop, if the check has an effect there (YMXS, SPEC.md 6.3 and 6.4)

    The repeat row starts or stops every timer, so that the settings after
    the wrap are defined (rule 1(d)).

    A row can also set only the target column, to any target, as an edit of
    the tune file. The next start of the timer sets the kept target again,
    so it plays as the structure has it (SPEC.md 1.8.2, rule 2(c)). A
    source of REFORMED can be counted, and one for setEnvelope is marked in
    a lane where all are.

    The other arguments add operations:

    - maps: starts and remaps can have a transformation.
    - defers: starts can be deferred.
    - cuts is a second random generator, for starts with a cut and recuts
      (SPEC.md 1.11). A start with a cut is in the frame, for a source that
      loops, with a cut within its rows. A recut comes if the effect runs a
      source that loops and no start is pending, and its cut is within the
      rows of every source of the lane. A timer with a cut does not defer a
      start.
    - copies is a third random generator, for copy from frame. A start can
      then have it as its source, with cut 0 (rule 2(j)), and with a
      transformation of the lane as for any other source. While it runs,
      rows can set each register of its target. The row of the start sets
      those that no row before it has set. A deferred start of it on a
      running timer therefore comes after a row that sets each of them
      (YMXS, SPEC.md rules 1(e) and 7).

    Because cuts and copies have separate generators, a tune without them
    is the same as before these were added. A subtune without copy from
    frame only draws once from copies."""
    rows = 4 * rng.randint(2, 6)
    repeat = None if rng.random() < 0.25 else 4 * rng.randrange(rows // 4)
    if copies is not None and copies.random() >= COPYING:
        copies = None

    def writes(targets):
        return {register for target in targets for register, _ in TARGETS[target]}
    claimed, lanes = set(), {}
    letters = sorted(letters)
    for at, letter in enumerate(letters):
        after = len(letters) - at - 1
        for lane in rng.sample(sorted(LANES), len(LANES)):
            if lane == "keys" and not maps:
                continue
            free = [t for t in LANES[lane][0] if not writes([t]) & claimed]
            kept = rng.sample(free, rng.randint(1, len(free))) if free else []
            # leave a free register for each timer after this one
            while kept and 14 - len(claimed | writes(kept)) < after:
                kept = kept[:-1]
            if kept:
                claimed |= writes(kept)
                lanes[letter] = (lane, kept)
                break
        assert letter in lanes, "%s: Timer %s finds no lane" % (title, letter)
    # The timers that can start copy from frame. Their recuts are in its one
    # row, and their remaps map its values, because a recut and a remap are
    # checked against every source that the timer starts. In the lane of keys
    # every start maps a key of 128 or more, and a remap to mapping 0 would
    # write that to a register for which it is too high. A timer with that
    # lane therefore does not have copy from frame.
    copying = {letter for letter in sorted(lanes)
               if copies and lanes[letter][0] != "keys" and copies.random() < 0.6}
    pools, tables, marked, counted = {}, {}, {}, {}
    for lane in sorted({lane for lane, _ in lanes.values()}):
        marked[lane] = lane == "envelope" and rng.random() < 0.5
        pools[lane] = [drawn_source(rng, lane, "%s %d" % (lane, k), marked[lane])
                       for k in range(rng.randint(1, 3))]
        # the form of each source: counted if the writer makes it so, and
        # sometimes for a source in the lanes of REFORMED (SPEC.md 3.1.6)
        for k in range(len(pools[lane])):
            counted[(lane, k)] = (lane in ("keys", "bytes", "mixer")
                                  or (lane == "envelope" and not marked[lane])
                                  or (lane in REFORMED and rng.random() < 1 / 3))
        if maps:
            _, _, keys, top = LANES[lane]
            if marked[lane]:
                keys, top = 128, 127
            tables[lane] = [("%s T%d" % (lane, k), [rng.randint(0, top) for _ in range(keys)])
                            for k in range(rng.randint(1, 3))]

    def mapping(lane):
        # 0, which is the identity, or a transformation of the lane
        if lane not in tables or (lane != "keys" and rng.random() < 0.35):
            return 0
        return (lane, rng.randrange(len(tables[lane])))

    def source_of(key):
        if key == COPY_KEY:
            # one row that loops to row 0 (YMXS, SPEC.md 3.8.2)
            return "copy from frame", [0], 0
        return pools[key[0]][key[1]]

    def run_of(start, n):
        # the effect in the model of the check: its source, its target, its
        # rate, and the row from which its source has ended
        _, values, rr = source_of(start["source"])
        return dict(source=start["source"], target=start["target"], by=start["by"],
                    count=start["count"],
                    until=float("inf") if rr is not None
                    else n + reckoned(len(values), start["by"], start["count"]))
    # Each timer in the model of the check, and as the writer has it: the kept
    # rate, whether the timer counts at that rate, the kept target and the
    # kept mapping (SPEC.md rules 2(c), 2(g) and 4(e)).
    state = {letter: dict(effect=None, pending=None, started=False, rate=None,
                          counting=False, target=None, mapping=0, cut=False)
             for letter in lanes}
    # the first row that sets each register, and the values that rows set in
    # the registers for copy from frame, by register and row
    first_set, copied = {}, {}
    first = {letter: rng.randrange(rows // 2) for letter in lanes}
    ops = {letter: {} for letter in lanes}
    aimed = []
    for n in range(rows):
        for letter in sorted(lanes):
            s = state[letter]
            if s["pending"] and s["effect"]["until"] <= n:
                s["effect"], s["pending"] = run_of(s["pending"], n), None
        for letter in sorted(lanes):
            lane, targets = lanes[letter]
            s = state[letter]
            effect = s["effect"]
            runs = effect is not None and n < effect["until"]
            sure = runs and source_of((s["pending"] or effect)["source"])[2] is not None
            if n == repeat:
                kinds = ["start"] if n == first[letter] else ["start", "stop"]
            elif n == first[letter] and not s["started"]:
                kinds = ["start"]
            elif s["started"] and rng.random() < 0.3:
                kinds = (["start"] * 3 + ["retune"] * 2 * sure
                         + ["remap"] * 3 * (sure and lane in tables)
                         + ["stop"] * (effect is not None))
            else:
                kinds = []
            kind = rng.choice(kinds) if kinds else None
            if kind == "start":
                by, count = drawn_rate(rng)
                one = dict(kind=kind, source=(lane, rng.randrange(len(pools[lane]))),
                           target=rng.choice(targets), by=by, count=count,
                           tr=rng.randint(0, 1) if sure else 1,
                           pr=rng.randint(0, 1) if s["started"] else 1,
                           deferred=int(defers and rng.random() < 0.4), mapping=mapping(lane))
                if letter in copying and copies.random() < 0.35:
                    one["source"] = COPY_KEY        # copy from frame
                if sure and s["counting"] and rng.random() < 0.3:
                    # the running rate again with both resets clear, and
                    # sometimes also the kept target and mapping
                    one.update(by=s["rate"][0], count=s["rate"][1], tr=0, pr=0, deferred=0)
                    if rng.random() < 0.5:
                        one.update(target=s["target"], mapping=s["mapping"])
                if cuts and one["deferred"] and s["cut"] and runs:
                    # a timer with a cut does not defer a start
                    one["deferred"] = 0
                if one["source"] == COPY_KEY and one["deferred"] and runs and any(
                        first_set.get(register, n) >= n for register in writes([one["target"]])):
                    one["deferred"] = 0         # rule 7: start in the frame
                _, values, rr = source_of(one["source"])
                one["cut"] = None
                if cuts and not (one["deferred"] and runs) and rr is not None \
                        and one["source"] != COPY_KEY and cuts.random() < 0.35:
                    low = cuts.randrange(len(values))
                    one["cut"] = (low, low + cuts.randrange(len(values) - low))
                if one["deferred"] and runs:
                    s["pending"] = one
                    effect["until"] = min(effect["until"], n + reckoned(
                        len(source_of(effect["source"])[1]), effect["by"], effect["count"]))
                else:
                    s["effect"], s["pending"], s["started"] = run_of(one, n), None, True
                    s["cut"] = one["cut"] is not None
                s["target"], s["mapping"] = one["target"], one["mapping"]
                if one["deferred"]:
                    s["rate"], s["counting"] = None, False
                else:
                    s["rate"] = (one["by"], one["count"])
                    s["counting"] = source_of(one["source"])[2] is not None
            elif kind == "retune":
                by, count = drawn_rate(rng)
                one = dict(kind=kind, by=by, count=count, tr=rng.randint(0, 1),
                           pr=rng.randint(0, 1))
                s["rate"] = (by, count)
            elif kind == "remap":
                one = dict(kind=kind, mapping=mapping(lane))
                s["mapping"] = one["mapping"]
            elif kind == "stop":
                one = dict(kind=kind)
                s["effect"], s["pending"], s["counting"] = None, None, False
                s["cut"] = False
            elif cuts and sure and not s["pending"] and cuts.random() < 0.15:
                # a recut, within the rows of every source of the lane, and of
                # copy from frame if the timer starts it
                most = 1 if letter in copying else min(
                    len(values) for _, values, _ in pools[lane])
                low = cuts.randrange(most)
                one = dict(kind="recut", first=low, last=low + cuts.randrange(most - low))
                s["cut"] = True
                ops[letter][n] = one
            if kind:
                ops[letter][n] = one
            if kind in (None, "retune", "remap") and rng.random() < 0.1:
                aimed.append((n, letter, rng.randrange(25)))
            running = s["effect"] if s["effect"] and n < s["effect"]["until"] else None
            if copies and running and running["source"] == COPY_KEY:
                # The registers that copy from frame uses at step 4. Each is
                # set sometimes, and always if no row before has set it (rules
                # 1(e) and 7).
                for register in sorted(writes([running["target"]])):
                    if register not in first_set or copies.random() < 0.35:
                        # for marked sources on setEnvelope the key of a
                        # transformation of 128 entries, 0 to 127
                        high = 63 if register == 7 else 127 if register == 12 and marked[lane] \
                            else FITS[register]
                        copied.setdefault(register, {})[n] = copies.randint(0, high)
                        first_set.setdefault(register, n)
    # the sources in the order of their first start and the transformations in
    # the order of their first use (YMXS, SPEC.md 1.9), as the structure has
    # them (json.md 3.4, 3.8)
    order, used = [], []
    for n in range(rows):
        for letter in sorted(ops):
            one = ops[letter].get(n)
            if one and one["kind"] == "start" and one["source"] not in order \
                    and one["source"] != COPY_KEY:
                order.append(one["source"])
            if one and one["kind"] in ("start", "remap") and one["mapping"] \
                    and one["mapping"] not in used:
                used.append(one["mapping"])

    def parts(lane, m):
        width = len(LANES[lane][1])
        return [0] * (width - 1) + [used.index(m) + 1] if m else 0
    timers = {}
    for letter, by_row in ops.items():
        lane = lanes[letter][0]
        timers[letter] = {}
        for n, one in by_row.items():
            if one["kind"] == "start":
                number = 0 if one["source"] == COPY_KEY else order.index(one["source"]) + 1
                timers[letter][n] = ("start", number, one["target"],
                                     one["by"], one["count"], one["tr"], one["pr"],
                                     one["deferred"], parts(lane, one["mapping"]), one["cut"])
            elif one["kind"] == "recut":
                timers[letter][n] = ("recut", one["first"], one["last"])
            elif one["kind"] == "retune":
                timers[letter][n] = ("retune", one["by"], one["count"], one["tr"], one["pr"])
            elif one["kind"] == "remap":
                timers[letter][n] = ("remap", parts(lane, one["mapping"]))
            else:
                timers[letter][n] = ("stop",)
    free = sorted(set(range(14)) - claimed)
    registers = {}
    if 7 in free:
        registers["r7"] = [56] + [-1] * (rows - 1)
    for _ in range(rng.randint(0, 3) if free else 0):
        register = rng.choice(free)
        registers.setdefault("r%d" % register, [-1] * rows)[rng.randrange(rows)] = \
            rng.randint(0, 63 if register == 7 else FITS[register])
    for register, by_row in copied.items():
        column = registers.setdefault("r%d" % register, [-1] * rows)
        for n, value in by_row.items():
            column[n] = value
    cut = any(one["kind"] == "recut" or one.get("cut") for by_row in ops.values()
              for one in by_row.values())
    tune = effects_tune(title, rows, [source_of(key) for key in order], timers,
                        registers=registers, repeat=repeat,
                        transformations=[tables[lane][k] for lane, k in used] or None,
                        cuts=cut, copies=any(one["kind"] == "start" and one["source"] == COPY_KEY
                                             for by_row in ops.values()
                                             for one in by_row.values()))
    # each row that only sets the target column, and the next start of its
    # timer, which sets it again
    edits = {}
    for n, letter, target in aimed:
        # effects 0 to 3 are Timers A, D, B and C (SPEC.md 2.3)
        column = EFFECT + 4 * "ADBC".index(letter)
        edits[(n, column)] = 0x80 | target
        after = [at for at in sorted(ops[letter]) if at > n and ops[letter][at]["kind"] == "start"]
        if after:
            edits[(after[0], column)] = 0x80 | ops[letter][after[0]]["target"]
    forms = {}
    for number, (lane, k) in enumerate(order, 1):
        marker = TARGETS[LANES[lane][0][0]][-1][1]
        if lane in REFORMED and counted[(lane, k)]:
            forms[number] = (marker, True)
        elif marked[lane]:
            forms[number] = (marker, False)
    return tune, edits, forms


def generated_song(number):
    """Tune `number` of the generator, from a random generator with this
    number as its seed. It is one tune, or a set of two or three subtunes.
    For each it is drawn whether it has mappings and deferred starts.
    Returns for each its title, its structure, the edits of its rows and
    the forms of its sources."""
    rng = Draws(number)
    count = 1 if rng.random() < 0.7 else rng.randint(2, 3)
    drawn = [(rng.random() < 0.6, rng.random() < 0.5, set(rng.sample("ABCD", rng.randint(1, 4))))
             for _ in range(count)]
    titles = (["generated %d" % number] if count == 1
              else ["generated %d.%d" % (number, k + 1) for k in range(count)])
    # cuts and copy from frame each have a separate generator for every
    # subtune
    return [(title,) + generated_tune(rng, title, maps, defers, letters,
                                      Draws(2 ** 32 + 4 * number + k),
                                      Draws(2 ** 33 + 4 * number + k))
            for k, (title, (maps, defers, letters)) in enumerate(zip(titles, drawn))]


# The operations in the list of issue #341, with the names that the line on
# coverage of -generated prints, and the shapes of the sources that a start
# runs, with the names of their kinds of handler (doc/LINKER.md, Blocks).
KINDS = ("starts at the frame on an idle timer", "starts at the frame on a running timer",
         "deferred starts on an idle timer", "deferred starts on a running timer",
         "starts that set the source column alone", "starts at the running rate",
         "retunes", "stops", "remaps between transformations", "remaps to the identity",
         "remaps from the identity", "rows that set the target column alone",
         "tunes that repeat to a row", "tunes that play once", "sets of several subtunes",
         "starts under a cut", "recuts", "starts of copy from frame",
         "starts of copy from frame through a transformation",
         "rows that set a register copy from frame runs on")
SHAPES = ("square", "one", "loop", "general", "counted", "two", "three", "envelope",
          "countedthree", "copy")


def source_shape(tune, s):
    """The shape of source s (doc/LINKER.md, Blocks): "square"; "one" for one
    row; "loop" for a short loop, of 3 to 16 rows from row 0 on; "general"
    for another marked column; "counted" for one counted column;
    "two" and "three" for marked sources of several columns; "envelope" and
    "countedthree" for counted ones; and "copy" for copy from frame, whose
    handler depends on its target (68k/player/copy.S)."""
    if s == tune.copy:
        return "copy"
    _, R, RR, columns = tune.sources[s]
    if tune.counted[s]:
        return ("counted", "envelope", "countedthree")[len(columns) - 1]
    if len(columns) > 1:
        return "two" if len(columns) == 2 else "three"
    return ("general" if RR != 0 or R > 16 else "one" if R == 1 else "square" if R == 2
            else "loop")


def row_kinds(model):
    """The operations in the row that the model plays next, with the state of
    each effect before it. Each is a name of KINDS. For each start there
    are also ("shape", the shape), ("effect", i), ("pair", i, the shape)
    and ("target", the target). A start at the running rate is on a running
    timer, in a row that does not set the control and count columns. If the
    row does not set the target and mapping columns either, it only sets
    the source column."""
    tune, r = model.tune, model.tune.rows[model.row]
    out = []
    for i in range(4):
        if not tune.effects & 1 << i:
            continue
        t = EFFECT + 4 * i
        fx = model.fx[i]
        m = r[tune.mapping_at + i] if tune.mapping_at is not None else 0
        rate = bool(r[t + 2] & 0x80 or r[t + 3])
        if r[t + 1] & 0x80 and r[t + 1] & 0x7F:
            s = r[t + 1] & 0x7F
            where = "on a running timer" if fx["running"] else "on an idle timer"
            if r[t + 2] & 0x88 == 0x88:
                out.append("deferred starts " + where)
            else:
                out.append("starts at the frame " + where)
            if fx["running"] and not rate:
                out.append("starts at the running rate")
                if not r[t] & 0x80 and not m & 0x80:
                    out.append("starts that set the source column alone")
            x = r[tune.cut_at + i] if tune.cut_at is not None else 0
            if x & 0x7F if x & 0x80 else fx["cut"]:
                out.append("starts under a cut")
            shape = source_shape(tune, s)
            if s == tune.copy:
                out.append("starts of copy from frame")
                if m & 0x7F if m & 0x80 else fx["mapping"]:
                    out.append("starts of copy from frame through a transformation")
            out += [("shape", shape), ("effect", i), ("pair", i, shape),
                    ("target", r[t] & 0x7F if r[t] & 0x80 else fx["target"])]
        elif r[t + 1] & 0x80:
            out.append("stops")
        elif tune.cut_at is not None and r[tune.cut_at + i] & 0x80:
            out.append("recuts")
        elif m & 0x80:
            run, to = fx["run"], m & 0x7F
            if run and to and run != to:
                out.append("remaps between transformations")
            elif run and not to:
                out.append("remaps to the identity")
            elif to and not run:
                out.append("remaps from the identity")
        elif rate:
            out.append("retunes")
        elif r[t] & 0x80:
            out.append("rows that set the target column alone")
    copied = {register for i in range(4) if model.fx[i]["running"] and model.copying(i)
              for register, _ in TARGETS[model.fx[i]["using"]]}
    if copied & {register for register, _ in row_writes(r)}:
        out.append("rows that set a register copy from frame runs on")
    return out


def coverage(kinds):
    """The line on coverage that a run of -generated prints: how often each
    name of KINDS came, and how many shapes of SHAPES, effects, pairs of a
    shape and an effect, and targets from 0 to 24 were started."""
    pairs = sum(1 for key in kinds if key[0] == "pair")
    return ("coverage: %s; starts of %d shapes of %d, on %d effects of 4, %d pairs of a shape"
            " and an effect of %d, of %d targets of 25" % (
                ", ".join("%d %s" % (kinds[name], name) for name in KINDS),
                sum(1 for shape in SHAPES if kinds[("shape", shape)]), len(SHAPES),
                sum(1 for i in range(4) if kinds[("effect", i)]), pairs, 4 * len(SHAPES),
                sum(1 for target in range(25) if kinds[("target", target)])))


def generated_files(song, work):
    """Writes the tune files for the subtunes of a generated tune, in the
    folder work. Each structure is converted with ymxs-to-ymxr, and then
    its rows are edited and its sources changed to their other form."""
    paths = []
    for k, (title, tune, edits, forms) in enumerate(song, 1):
        at, _ = built(re.sub(r"[^a-z0-9]+", "-", title), tune, checked=True)
        with open(at, "rb") as f:
            file = f.read()
        rows = tune["tunes"][0]["rows"]
        assert long_at(file, long_at(file, 12) + 4) == rows, \
            "%s: the writer padded the table of %d rows" % (title, rows)
        if edits:
            file = edited(file, edits)
        if forms:
            file = reformed(file, forms)
        paths.append(os.path.join(work, "%d.ymxr" % k))
        with open(paths[-1], "wb") as f:
            f.write(file)
    return paths


# The folder for generated tunes that fail: YMXR_GENERATED, or the temporary
# folder of the system if that is not set.
GENERATED_FOLDER = os.environ.get("YMXR_GENERATED") or tempfile.gettempdir()

# The version of Python, which is printed in each line that has a seed.
PYTHON = "%d.%d.%d" % sys.version_info[:3]


def plural(n, one, many):
    return "%d %s" % (n, one if n == 1 else many)


def generated(count, seed, code, symbols):
    """Plays tunes seed to seed + count - 1 of the generator. Each tick of
    each subtune is compared with the model, and each frame with the record
    of the reader. With -linked they are played on the player that
    ymxr-sndh links for the tune, where a set of several subtunes is linked
    as one. Otherwise they are played on the assembled player, or on one
    with the switches that the effects need (check).

    Each subtune plays at most one pass and one loop, and at most the
    frames of -frames. This includes ticks within a frame (inside). The run
    prints a line on the coverage of its rows (coverage), and with -linked
    a line for each core.

    A tune that fails is written to a new folder in GENERATED_FOLDER, and
    the run prints its path with the number of the tune. The folder has for
    each subtune its structure as JSON, its tune file, and the edits of its
    rows and the forms of its sources, which are not in the structure."""
    global MOST_FRAMES
    most = MOST_FRAMES
    wrong, subtunes, kept, kinds = [], 0, {}, Counter()
    for number in range(seed, seed + count):
        song = generated_song(number)
        work = tempfile.mkdtemp()
        drawn = Counter()
        try:
            paths = generated_files(song, work)
            name = "tune %d" % number + (", %d subtunes" % len(song) if len(song) > 1 else "")
            playing = (code, symbols)
            if LINKED:
                playing = linked_player(paths if len(paths) > 1 else paths[0], DEFINES)
                print("%-45s %s" % (name, playing[2]))
                core, out = playing[3]
                kept.setdefault(core, []).append(out)
            for (title, tune, _, _), path in zip(song, paths):
                rows, repeat = tune["tunes"][0]["rows"], tune["tunes"][0]["repeat"]
                whole = rows + 1 if repeat is None else rows + rows - repeat
                MOST_FRAMES = min(most or whole, whole)
                ticked = []
                try:
                    frames = check(path, playing[0], playing[1], kit=True, ticked=ticked,
                                   kinds=drawn)[0]
                finally:
                    MOST_FRAMES = most
                drawn["tunes that play once" if repeat is None
                      else "tunes that repeat to a row"] += 1
                print("%-45s %6d frames, %6d ticks, the player's frames are the reader's"
                      " entries" % (title, frames, len(ticked)))
            drawn["sets of several subtunes"] += len(song) > 1
            subtunes += len(song)
            kinds.update(drawn)
        except Exception as failed:
            # this can be an error in the rig or a tune that the player plays
            # wrong, and in both cases the tune is written
            os.makedirs(GENERATED_FOLDER, exist_ok=True)
            folder = tempfile.mkdtemp(prefix="ymxr-generated-%d-" % number, dir=GENERATED_FOLDER)
            for k, (title, tune, edits, forms) in enumerate(song, 1):
                with open(os.path.join(folder, "%d.json" % k), "w") as f:
                    json.dump(tune, f, indent=1)
                with open(os.path.join(folder, "%d.edits.json" % k), "w") as f:
                    json.dump({"edits": [[n, c, b] for (n, c), b in sorted(edits.items())],
                               "forms": [[n, c, counted] for n, (c, counted)
                                         in sorted(forms.items())]}, f)
                if os.path.exists(os.path.join(work, "%d.ymxr" % k)):
                    with open(os.path.join(work, "%d.ymxr" % k), "rb") as f, \
                            open(os.path.join(folder, "%d.ymxr" % k), "wb") as out:
                        out.write(f.read())
            wrong.append(number)
            said = str(failed).strip().split("\n")[0]
            if not isinstance(failed, AssertionError):
                said = "%s: %s" % (type(failed).__name__, said)
            print("%-45s FAILED: %s" % ("tune %d" % number, said[:120]))
            print("%-45s written to %s, seed %d under Python %s, tune %d of the run:"
                  " -generated1 -seed%d plays it alone" % (
                      "", folder, seed, PYTHON, number - seed, number))
    print(coverage(kinds))
    if kinds["counted one-row race"]:
        print("ticks that end a counted one-row source before the select: %d"
              % kinds["counted one-row race"])
    for core, outs in sorted(kept.items()):
        every = {piece.rsplit("_", 1)[0] for piece, _, _ in pieces_of(core)[0]}
        out = sorted(set.intersection(*outs) & every)
        print("%s: %s, %d of its %d blocks kept by one or more%s" % (
            core, plural(len(outs), "tune", "tunes"), len(every) - len(out), len(every),
            ", %s left out by every tune" % ", ".join(out) if out else ""))
    if wrong:
        raise SystemExit("%d of %s failed, seed %d under Python %s: %s" % (
            len(wrong), plural(count, "generated tune", "generated tunes"), seed, PYTHON,
            ", ".join("tune %d" % n for n in wrong)))
    return "%s, %s, %s, %s as the specification reads%s, seed %d under Python %s" % (
        plural(count, "generated tune", "generated tunes"),
        "tune %d" % seed if count == 1 else "tunes %d to %d" % (seed, seed + count - 1),
        plural(subtunes, "subtune", "subtunes"), "plays" if count == 1 else "play",
        (" on the player linked for it" if count == 1 else " on the players linked for them")
        if LINKED else "", seed, PYTHON)


def core_name(flags):
    """The name of the core with these flags (BINARIES.md 2.1)."""
    return "YMXR_sndh%s%s%s%s%s%s%s.bin" % (
        "-perf" if flags & 1 else "", "-lean" if flags & 2 else "",
        "" if flags & 4 else "-abs", "-defer" if flags & 8 else "",
        "-map" if flags & 16 else "", "-cb" if flags & 64 else "",
        "-buf" if flags & 128 else "")


# The end of the line in BINARIES.md 2.10 for a tune that is out of the reach
# of a displacement.
PAST_THE_REACH = b"a tick that reads a row through the program counter reaches 32767"


def sndh_of(files, defines, work):
    """Makes an SNDH file of tune files, in their order, with ymxr-multi and
    ymxr-sndh. The flags of this run select the monitor, the lean tick and
    the address mode. The effects bytes of the subtunes select the deferred
    start and the lookup (BINARIES.md 2.1, 3). Returns None if the sources
    are out of the reach of a displacement.
    """
    if len(files) > 1:
        paths = []
        for n, file in enumerate(files):
            paths.append(os.path.join(work, "%d.ymxr" % (n + 1)))
            with open(paths[-1], "wb") as f:
                f.write(file)
        r = spawned([os.path.join(ROOT, "bin", "ymxr-multi"), "-silent"] + paths,
                           capture_output=True)
        assert r.returncode == 0, r.stderr.decode()
        file = r.stdout
    else:
        file = files[0]
    bits = asked(defines)
    r = spawned([os.path.join(ROOT, "bin", "ymxr-sndh"), "-silent", "-carried"]
                       + (["-raster"] if bits & 1 else []) + (["-lean"] if bits & 2 else [])
                       + (["-pcrel"] if bits & 4 else ["-abs"])
                       + (["-callbacks"] if bits & 64 else [])
                       + (["-buffered"] if bits & 128 else []) + FILLS,
                       input=file, capture_output=True)
    if r.returncode == 1 and PAST_THE_REACH in r.stderr:
        return None
    assert r.returncode == 0, r.stderr.decode()
    return r.stdout


def from_core(made, defines):
    """Loads an SNDH file with its core at CODE. Returns its bytes from the
    core on, the assembled core with the same flags and its symbols, the
    flags, the end of the subtune table, and where each bound tune begins
    and ends.

    The core in the file must be the same as the assembled one, except for
    the fields that the tool patches, at 28 and 32. The flags for the
    deferred start and the lookup must match bits 4 and 5 of the effects
    bytes. Bits 6 and 7, for a cut and copy from frame, also need the
    lookup. The table comes after the core, on an even address (BINARIES.md
    2.1, 3.1).
    """
    at = struct.unpack(">h", made[2:4])[0] + 2
    body = from_front(made[at:])
    assert len(body) <= WORK - CODE, \
        "the SNDH file is %d bytes from its core, and the code's memory %d" % (
            len(body), WORK - CODE)
    flags = struct.unpack(">H", body[22:24])[0]
    table, starts = table_of(body)
    count = len(starts)
    images = min(one + struct.unpack(">i", body[one + 16:one + 20])[0] for one in starts)
    effects = 0
    for one in starts:
        effects |= body[one + 8]
    want = asked(defines) | (effects & 0x30) >> 1 | (0x10 if effects & 0xC0 else 0)
    assert flags == want, \
        "ymxr-sndh wrote %s, flags %d, and the run and the subtunes select %s" % (
            core_name(flags), flags, core_name(want))
    code, symbols = build(flagged(flags), "YMXR_sndh.S")
    # with the lookup, the offset of the page area at 36 is patched too, and
    # the area is between the core and the table (BINARIES.md 2.2, 3.1)
    patched = 40 if flags & 16 else 36
    assert body[:28] == code[:28] and body[patched:len(code)] == code[patched:], \
        "%s in the SNDH file is not the one assembled, its patched longs aside" % (
            core_name(flags))
    pages = long_at(body, 36) if flags & 16 else 0
    # the reach of the area from the first handler of the core, whose offset
    # is at 26
    reach = 32767 - (((len(code) + 1) & ~1) - struct.unpack(">H", body[26:28])[0])
    most = max([area_of(body[one:], symbols, reach=reach) or 0 for one in starts
                if body[one + 8] & 0x20] + [0]) if pages else 0
    assert pages in (0, (len(code) + 1) & ~1), \
        "the page area is at %d, and the core is %d bytes" % (pages, len(code))
    # there can be a room between the page area and the table (BINARIES.md
    # 3.5)
    assert (room_of(body) or table) == (((len(code) + 1) & ~1) + most + 1) & ~1, \
        "the subtune table is at %d, and the core is %d bytes and its page area %d" % (
            table, len(code), most)
    # Each bound tune ends where the next one in the file begins, and the last
    # one at the images. In a file with a front it ends two words before that.
    words = 4 if body.front else 0
    after = sorted(starts) + [images + words]
    return (body, code, symbols, flags, table + 2 + 4 * count,
            [(one, after[after.index(one) + 1] - words) for one in starts])


def that_map(count):
    """The part in the line for a set with the number of subtunes that map a
    value."""
    return ", %d that map%s a value" % (count, "s" if count == 1 else "")


def that_copy(count):
    """The part in the line for a set with the number of subtunes that copy
    from frame, if it has any."""
    return ", %d that cop%s from frame" % (count, "ies" if count == 1 else "y") if count else ""


def patched_code_follows_the_subtune(defines, tunes):
    """Checks that what init patches only depends on the subtune that is
    selected. For each pair of subtunes in one SNDH file, init for the one
    after the other must leave the same as init for it in a freshly loaded
    file. The code of the player and the selected bound tune are compared.
    The shared images, the workspace and the other tunes are left out,
    because the init of DTX can change an image that tables of the same
    shape share.

    opening makes the set need the deferred start and the lookup if this
    run has them. Tunes with another frame rate than the first one are left
    out, because an SNDH file has one rate (BINARIES.md 1.4, 2.1, 3.3).
    """
    work = tempfile.mkdtemp()
    first = opening(defines)
    files = []
    rate, others = None, 0
    # The set has the first few tunes of the list. That is enough, because the
    # number of pairs below is the square of it, and otherwise a run over a
    # large folder would convert every dump for a set of four.
    for ym in (first + [one for one in tunes if one not in first])[:SET_READS]:
        try:
            file, _ = convert(ym, work)
        except AnotherFormat:
            continue
        bound = bind(file, work)
        if bound is None:
            continue
        rate = rate or file[6:8]
        if file[6:8] != rate:
            others += 1
            continue
        files.append((os.path.basename(ym), file))
        if len(files) == SET_TUNES:
            break
    made = sndh_of([file for _, file in files], defines, work)
    # A tick of a PC-relative core reaches 32,767 bytes. The tool measures
    # this from the first byte of the core plus its field at 26, and reports a
    # set whose bound tunes end after that (BINARIES.md 2.1, 2.10). In that
    # case, only add a subtune if the set with it is still within the reach.
    left = 0
    if made is None:
        fits = []
        for one in files:
            tried = sndh_of([file for _, file in fits + [one]], defines, work)
            if tried is not None:
                fits.append(one)
                made = tried
        left = len(files) - len(fits)
        files = fits
    if len(files) < 2:
        return "one subtune: no pair to init one after the other"
    body, code, symbols, flags, shared, spans = from_core(made, defines)

    def image(m):
        return bytes(m.mu.mem_read(CODE, len(body)))

    alone = []
    for i in range(len(files)):
        m = Machine(body, symbols, b"")
        m.call("core-init", d0=i + 1)
        alone.append(image(m))
    pairs = 0
    for a in range(len(files)):
        for b in range(len(files)):
            if a == b:
                continue
            m = Machine(body, symbols, b"")
            m.call("core-init", d0=a + 1)
            m.call("core-init", d0=b + 1)
            got = image(m)
            # Two parts of the code are left out. In the page area between the
            # core and the subtune table, pages after those of the next
            # subtune can still be there, but its ticks do not read them
            # (BINARIES.md 3.1). In a room, the bytes after the subtune that
            # is copied into it are from an earlier copy (BINARIES.md 3.5).
            area = long_at(body, 36) if flags & 16 else 0
            table, _ = table_of(body)
            for name, lo, hi in (("the code", 0, area or room_of(body) or table),
                                 ("the code", table, shared),
                                 ("the tune", spans[b][0], spans[b][1])):
                if got[lo:hi] != alone[b][lo:hi]:
                    where = [i for i in range(lo, hi) if got[i] != alone[b][i]]
                    near = {}
                    for sym, at in symbols.items():
                        if not sym.startswith(".") and at <= where[0]:
                            near[at] = sym
                    label = near[max(near)] if near and lo == 0 else "?"
                    raise AssertionError(
                        "%s after %s then %s differs from %s alone at %d byte(s), "
                        "the first at %s+%d ($%X): %02X where %02X" % (
                            name, files[a][0], files[b][0], files[b][0], len(where),
                            label, where[0] - (max(near) if near and lo == 0 else lo),
                            CODE + where[0], got[where[0]], alone[b][where[0]]))
            pairs += 1
    return "%d subtunes in one SNDH file of ymxr-sndh on %s%s: the code after any one" \
        " then another is the code after the other alone, %d ordered pairs%s%s" % (
            len(files), core_name(flags),
            (that_map(sum(1 for _, file in files if file[8] & 0x20))
             + that_copy(sum(1 for _, file in files if file[8] & 0x80))) if flags & 16 else "",
            pairs,
            "" if left == 0 else "; %d past the displacement's reach left out" % left,
            "" if others == 0 else "; %d at a rate other than the first's left out" % others)


# When the check below switches from a subtune: at frames 1 and 13, and within
# its first SWITCH_FRAMES frames also at the first frame of each period with
# the hook of a deferred start in a handler. SWITCHED_FRAMES is how many
# frames of the next subtune are then compared.
SWITCH_AT = (1, 13)
SWITCH_FRAMES = 60
SWITCHED_FRAMES = 24


def switches(defines):
    """Switches between subtunes in the way of the program stub (BINARIES.md
    4.7): exit, and then init of the next one, in one loaded SNDH file. The
    chip writes of the next subtune are compared, frame by frame and with
    the ticks of its timers, with those of the same subtune on a fresh
    machine.

    The set has the tunes of the conformance kit at 50 Hz, because an SNDH
    file has one rate (BINARIES.md 3.3). The check switches from each
    subtune to each one, also to itself, at SWITCH_AT, and at the first
    frame of each period in which the hook of a deferred start is in a
    handler (SPEC.md 4.8). Stop must then write the original word back.

    A start is pending in its record from the frame that arms it until the
    next row that reads the record. The tick that makes the start before
    that writes the word back first. The hook is therefore there if the
    word at the address in the record is not the one that the record has
    saved.

    After each switch the memory and the timers are restored, so that the
    subtune before it plays on from the same place. The check of a set
    before this one calls init for one subtune after another without
    playing a frame, and here each switch comes after frames that have been
    played."""
    kit = os.path.join(ROOT, "doc", "conformance", "tunes")
    names, files = [], []
    for name in sorted(os.listdir(kit)):
        if name.endswith(".ymxr") and name != "wrong-version.ymxr":
            with open(os.path.join(kit, name), "rb") as f:
                file = f.read()
            if struct.unpack(">H", file[6:8])[0] == 50:
                names.append(name[:-len(".ymxr")])
                files.append(file)
    work = tempfile.mkdtemp()
    made = sndh_of(files, defines, work)
    # A set can be out of the reach of a PC-relative tick, as with the core
    # that has the raster monitor. Then only add a tune if the set with it is
    # still within the reach (BINARIES.md 2.1, 2.10).
    left = 0
    if made is None:
        kept = []
        for one in zip(names, files):
            tried = sndh_of([file for _, file in kept + [one]], defines, work)
            if tried is not None:
                kept.append(one)
                made = tried
        left = len(files) - len(kept)
        names, files = [name for name, _ in kept], [file for _, file in kept]
    body, code, symbols, flags, _, spans = from_core(made, defines)
    assert "ymxr_bank1" in symbols, "the kit's set is on %s, without the deferred start" % (
        core_name(flags))
    workspace = CODE + ((long_at(body, 32) + 3) & ~3)
    records = [workspace + equate("WS_FX", symbols) + i * equate("FX_SIZE", symbols)
               for i in range(4)]
    pend, hook, word = (equate(name, symbols) for name in ("FX_PENDING", "FX_HOOK", "FX_HOOKW"))

    def hooked(m):
        return any(m.byte(at + pend) and m.word(m.long(at + hook)) != m.word(at + word)
                   for at in records)
    clocks = MFP_CLOCK / 50
    # the memory that a switch changes, and the registers of the chip and the
    # MFP
    regions = ((0, 0x1000), (CODE, WORK - CODE), (WORK, 0x40000),
               (0xFFFF8000, 0x1000), (0xFFFFF000, 0x1000))

    class Played:
        """A machine with the file, and the timers of the subtune that plays:
        those of the effects in its effects byte. The others are left to
        the host."""

        def __init__(self):
            self.m = Machine(body, symbols, b"")
            self.timers = Timers.of_machine(self.m, 0)
            self.m.timers = self.timers

        def start(self, s):
            for name, d0 in (("core-exit", 0), ("core-init", s)):
                self.m.call(name, d0=d0)
                self.timers.apply(self.m.mfp)
            assert self.m.byte(CODE + symbols["sndh_state"]) & 1, \
                "the core's init rejected %s" % names[s - 1]
            self.timers.effects = body[spans[s - 1][0] + 8] & 15
            self.timers.claims = claims_of(self.m, workspace, symbols,
                                           body[spans[s - 1][0] + 10] & 0x20)

        def frame(self):
            m = self.m
            m.call("core-play")
            self.timers.apply(m.mfp)
            writes = list(m.psg)
            for i in self.timers.due(clocks):
                m.interrupt(TIMER[i]["vector"])
                self.timers.apply(m.mfp)
                writes.extend(m.psg)
            return tuple(writes)

        def kept(self):
            return ([bytes(self.m.mu.mem_read(at, n)) for at, n in regions],
                    copy.deepcopy(self.timers.__dict__), self.m.select, list(self.m.regs))

        def back(self, kept):
            memory, timers, select, regs = kept
            for (at, n), one in zip(regions, memory):
                self.m.mu.mem_write(at, one)
            self.m.mu.ctl_flush_tb()
            self.timers.__dict__.update(copy.deepcopy(timers))
            self.m.select = select
            self.m.regs = list(regs)

    count = len(files)
    alone = {}
    for b in range(1, count + 1):
        p = Played()
        p.start(b)
        alone[b] = [p.frame() for _ in range(SWITCHED_FRAMES)]
    made_at = armed = 0
    for a in range(1, count + 1):
        p = Played()
        p.start(a)
        was = False
        for f in range(1, SWITCH_FRAMES + 1):
            p.frame()
            now = hooked(p.m)
            if f in SWITCH_AT or (now and not was):
                kept = p.kept()
                for b in range(1, count + 1):
                    p.start(b)
                    for k in range(SWITCHED_FRAMES):
                        got = p.frame()
                        if got != alone[b][k]:
                            raise AssertionError(
                                "%s after %s at its frame %d plays frame %d otherwise than"
                                " %s alone: %s where %s" % (
                                    names[b - 1], names[a - 1], f, k, names[b - 1],
                                    got[:8], alone[b][k][:8]))
                    p.back(kept)
                    made_at += 1
                    armed += now
            was = now
    assert armed, "no switch of the kit's set is made with a deferred start's hook in place"
    return ("switches: the kit's %d tunes at 50 Hz in one SNDH file on %s, %d switches as the"
            " program makes them, %d with a deferred start's hook in place: the subtune after"
            " each plays its first %d frames as it plays alone%s"
            % (count, core_name(flags), made_at, armed, SWITCHED_FRAMES,
               "" if left == 0 else "; %d past the displacement's reach left out" % left))


# For the check of callbacks below: the address of a callback for each MFP
# timer, which is an rte in the memory of the stack, below the stack of a
# call; the magic value that init reads in d1.l and d2.l; and the timer and
# the vector of each effect. Effects 0 to 3 are on Timers A, D, B and C.
CALLED = {"A": STACK + 0x100, "B": STACK + 0x104, "C": STACK + 0x108, "D": STACK + 0x10C}
MAGIC_YMXR = 0x594D5852
EFFECT_TIMERS = "ADBC"
EFFECT_VECTORS = (0x134, 0x110, 0x120, 0x114)
# the label at the end of a handler (ticks.S, RETURN), with the name of the
# handler and the number of its effect
HANDLER_END = re.compile(r"(ymxr_[a-z]+(\d)b?(?:_other)?)_x(\d)$")


def four_timers():
    """A tune for the check of callbacks below. It uses all four effects, each
    with a source of four rows that loops."""
    rows = [0, 5, 10, 15]
    start = ("start", 1, 8, 64, 50, 1, 1, 0)
    tune = effects_tune("four timers", 8, [("ramp", rows, 0)],
                        {letter: {0: start[:2] + (target,) + start[3:]}
                         for letter, target in zip("ABCD", (8, 9, 10, 6))})
    at, _ = built("four-timers", tune)
    with open(at, "rb") as f:
        return f.read()


def handler_ends(symbols, effects, called=0):
    """The offset of each end of a handler after an init for a tune with this
    effects byte, and its effect. called has a bit for each effect with a
    callback. The first end of a handler comes after the instruction that
    lowers the interrupt level, at the label _sr. For the highest effect init
    leaves that instruction out, so the end is 4 bytes earlier, unless the
    effect has a callback (68k/player/init.S, ymxr_tail). In a tune without
    effects the highest is effect 1."""
    first = next((i for i in (0, 2, 3) if effects >> i & 1), 1)
    if called >> first & 1:
        first = None
    ends = []
    for label, at in symbols.items():
        end = HANDLER_END.match(label)
        if end:
            name, e, path = end.group(1), int(end.group(2)), end.group(3)
            if LOWERS and e == first and path == "1" and name + "_sr" in symbols:
                at -= 4
            ends.append((at, e))
    return sorted(ends)


def callbacks(body, symbols, effects, number):
    """Checks the callbacks of a core (BINARIES.md 2.7). It calls init for
    subtune `number` three times with callbacks and once without, and reads
    the end of every handler after each one. In a core with callbacks, an
    end must be a jmp (xxx).l to the callback of its timer if d1.l and d2.l
    are both 'YMXR', the bound tune uses an effect on that timer, and the
    address is not negative. Otherwise it must be an rte. In a core without
    callbacks every end is an rte (2.1).

    The first init has a negative address for Timer C, and the second one
    for Timers A and D, so each timer is checked with and without a
    callback. The third has the magic value only in d1.l.

    On the normal core, a tick that writes a row lowers the interrupt level
    before it goes to its callback. In a tune with one effect it has two nops
    there instead.

    After each init, a tick of each timer that the tune uses must return
    through the rte of its callback, or without one through an rte of the
    core. This is only checked if init has set the vector to a handler,
    because with -lazy it leaves the vector (claims.md). Returns the number
    of ends, and the number of jmps that were found."""
    m = Machine(body, symbols, b"")
    for at in CALLED.values():
        m.mu.mem_write(at, b"\x4e\x73")
    both = (MAGIC_YMXR, MAGIC_YMXR)
    room = "ymxr_jumps" in symbols
    level = b"\x46\xfc\x25\x00" if effects & 0x0F & (effects & 0x0F) - 1 else b"\x4e\x71" * 2
    jumps = 0
    for magic, minus in ((both, "C"), (both, "AD"), ((MAGIC_YMXR, 0), ""), ((0, 0), "")):
        given = {t: (-1 if t in minus else CALLED[t]) & 0xFFFFFFFF for t in CALLED}
        m.call("core-init", d0=number, d1=magic[0], d2=magic[1], a0=given["A"],
               a1=given["B"], a2=given["C"], a3=given["D"])
        assert m.byte(CODE + symbols["sndh_state"]) & 1, "the core's init rejected the tune"
        # init has written the ends after a tick ran them, so clear the
        # translated code to run them as they are now
        m.mu.ctl_remove_cache(CODE, CODE + len(body))
        called = sum(1 << e for e in range(4) if room and magic == both and effects >> e & 1
                     and given[EFFECT_TIMERS[e]] < 0x80000000)
        ends = handler_ends(symbols, effects, called)
        for e in range(4):
            if LOWERS and called >> e & 1:
                got = bytes(m.mu.mem_read(CODE + symbols["ymxr_tick%d_sr" % e], 4))
                assert got == level, "a tick of Timer %s has %s before its callback, and not %s," \
                    " in a tune of effects %s" % (EFFECT_TIMERS[e], got.hex(), level.hex(),
                                                  format(effects & 0x0F, "04b"))
        for at, e in ends:
            to = given[EFFECT_TIMERS[e]]
            want = struct.pack(">HI", 0x4EF9, to) if called >> e & 1 else b"\x4e\x73"
            got = bytes(m.mu.mem_read(CODE + at, len(want)))
            jumps += want != b"\x4e\x73"
            assert got == want, "the end at %04X of effect %d is %s and not %s, d1 %08X d2" \
                " %08X, Timers A to D at %s" % (at, e, got.hex(), want.hex(), magic[0],
                                                magic[1], given)
        for e in range(4):
            if effects >> e & 1 and \
                    CODE <= m.long(EFFECT_VECTORS[e]) < CODE + len(body):
                m.interrupt(EFFECT_VECTORS[e])
                to = given[EFFECT_TIMERS[e]]
                if room and magic == both and to < 0x80000000:
                    assert m.returned_at == to, \
                        "a tick of Timer %s returned at %X and not through its callback" \
                        % (EFFECT_TIMERS[e], m.returned_at)
                else:
                    assert CODE <= m.returned_at < CODE + len(body), \
                        "a tick of Timer %s returned at %X, outside the core" \
                        % (EFFECT_TIMERS[e], m.returned_at)
    assert jumps or not room or not effects & 0x0F, \
        "no end of a handler of the tune's effects %s became a jmp" % format(effects, "04b")
    return len(ends), jumps


def end_steps(m, at):
    """The address of each instruction from at to the return of a handler.
    The end of a tick only has the instructions below."""
    steps = []
    while True:
        steps.append(at)
        op = m.word(at)
        if op in (0x4E73, 0x4EF9):              # rte, jmp (xxx).l
            return steps
        if op == 0x6000:                        # bra.w, bra.s
            at += 2 + struct.unpack(">h", m.mu.mem_read(at + 2, 2))[0]
        elif op >> 8 == 0x60:
            at += 2 + struct.unpack(">b", bytes([op & 0xFF]))[0]
        else:                                   # nop, the level, the mark, the
            size = {0x4E71: 2, 0x46FC: 4, 0x0A78: 6, 0x11FC: 6, 0x5239: 6}.get(op)
            assert size, "the end of a tick has the word %04X at %X" % (op, at)
            at += size                          # end of interrupt, the count


# a vector that no other check uses, for the address where a tick goes on
GOES_ON = 0x3F0


def interrupted(body, symbols, tune_at, number):
    """Checks an init that a handler of the host calls when it has interrupted
    a tick (68k/player/init.S). A tick can only be interrupted after it has
    lowered the interrupt level. It then goes on in the end of its handler,
    which init may have written again for another subtune.

    Subtune `number`, whose bound tune is at tune_at in body, uses all four
    effects, so the ticks of Timers D, B and C lower the level. After its
    init, this reads from which addresses each of their handlers can go on,
    and which writes to the MFP are left there. Then the tune gets only one
    of these effects, whose ticks no longer have to lower the level, and
    init is called again. If the end of interrupt is one of the writes that
    are left, the in-service bit of the timer is set in that call. From
    each of the addresses the handler must still make those writes, and
    return through an rte or its callback.

    The handler of the host calls play before that init, and play must leave
    the in-service bit (YMXR_sndh.S, sndh_play). A core with callbacks is
    checked with and without them before and after the second init. Returns
    the number of addresses."""
    m = Machine(body, symbols, b"")
    for at in CALLED.values():
        m.mu.mem_write(at, b"\x4e\x73")

    def init(effects, called):
        m.mu.mem_write(CODE + tune_at + 8, bytes([effects]))
        given = [CALLED[t] if called else 0xFFFFFFFF for t in "ABCD"]
        m.call("core-init", d0=number, d1=MAGIC_YMXR, d2=MAGIC_YMXR, a0=given[0], a1=given[1],
               a2=given[2], a3=given[3])
        assert m.byte(CODE + symbols["sndh_state"]) & 1, "the core's init rejected the tune"
        m.mu.ctl_remove_cache(CODE, CODE + len(body))

    def rest(at):
        """The writes to the MFP of a tick that goes on at `at`."""
        m.mu.mem_write(GOES_ON, struct.pack(">I", at))
        m.interrupt(GOES_ON)
        assert CODE <= m.returned_at < CODE + len(body) or m.returned_at in CALLED.values(), \
            "it returned at %X" % m.returned_at
        return m.mfp

    count = 0
    ways = (False, True) if "ymxr_jumps" in symbols else (False,)
    for e, before, after, service in itertools.product((1, 2, 3), ways, ways, (True, False)):
        timer = TIMER[e]
        served = (timer["ier"] + 8, 0xFF & ~(1 << timer["bit"]))
        init(0x0F, before)
        left = {}
        for label, at in symbols.items():
            if re.fullmatch(r"ymxr_[a-z]+%db?(_other)?_p?sr" % e, label):
                assert m.long(CODE + at) == 0x46FC2500 or "_one" in label or "_psr" in label, \
                    "%s is %08X, and the ticks of Timer %s are below those of Timer A" % (
                        label, m.long(CODE + at), EFFECT_TIMERS[e])
                for one in end_steps(m, CODE + at)[1:]:
                    writes = rest(one)
                    if (served in writes) == service:
                        left[one] = (label, writes)
        bits = [0, 0]
        bits[(timer["ier"] - 0xFFFFFA07) // 2] = service << timer["bit"]
        m.service = list(bits)
        m.call("core-play")
        assert m.service == bits, "play cleared the in-service bit of Timer %s, which the" \
            " tune uses" % EFFECT_TIMERS[e]
        init(1 << e, after)
        m.service = [0, 0]
        for one, (label, writes) in left.items():
            try:
                now = rest(one)
            except AssertionError as bad:
                now = bad
            assert now == writes, "a tick of Timer %s, interrupted %d bytes after %s, goes on" \
                " after an init for another subtune with %s, and not with %s" % (
                    EFFECT_TIMERS[e], one - CODE - symbols[label], label, now, writes)
        count += len(left)
        # In a tune that leaves Timer C to the host, play clears its bit.
        m.service = [0, 0x20]
        m.call("core-play")
        assert m.service == [0, 0x20 if e == 3 else 0], "play left ISRB at %02X in a tune of" \
            " Timer %s" % (m.service[1], EFFECT_TIMERS[e])
        m.service = [0, 0]
    return count


def core(defines, ym):
    """Checks that the SNDH core saves the vector of the host at $60 in init
    and sets it to an rte, and that exit restores it (BINARIES.md 2). If a
    pending or enable bit of the MFP is cleared before the interrupt is
    acknowledged, the 68000 can run this spurious exception instead of the
    interrupt of the timer.

    The tune is the last subtune, after the tunes of opening, so that the
    core has the deferred start and the lookup if this run has them. The
    check also reads the patched places for the mapping columns, the order
    in which a key is written and its page read (pairs), and the callbacks.
    Returns the name of the core, its size, and the numbers of lookup
    handlers and of ends of handlers.
    """
    work = tempfile.mkdtemp()
    files = [four_timers()] + [convert(one, work)[0] for one in opening(defines) if one != ym]
    files.append(convert(ym, work)[0])
    made = sndh_of(files, defines, work)
    assert made is not None, \
        "ymxr-sndh reports %s past the reach of a displacement" % os.path.basename(ym)
    body, code, symbols, flags, _, spans = from_core(made, defines)
    bound = body[spans[-1][0]:spans[-1][1]]
    m = Machine(body, symbols, b"")
    host = 0x00ABCDE0
    m.mu.mem_write(SPURIOUS, struct.pack(">I", host))
    # The core keeps every register, so it reports through its state byte and
    # not in d0. Bit 0 is set while a tune plays.
    m.call("core-init", d0=len(files))
    assert m.byte(CODE + symbols["sndh_state"]) & 1, \
        "the core's init rejected " + os.path.basename(ym)
    at = m.long(SPURIOUS)
    assert at == CODE + symbols["sndh_spurious"], \
        "init left $60 at %08x, not the core's handler at %08x" % (
            at, CODE + symbols["sndh_spurious"])
    assert bytes(m.mu.mem_read(at, 2)) == b"\x4e\x73", "the handler at $60 is not an rte"
    assert heads_are(heads(m, symbols), bound[8]), \
        "init left the effect heads at %s, not %s for effects %s" % (
            ["%04X" % h for h in heads(m, symbols)],
            ["/".join("%04X" % o for o in h) for h in want_heads(bound[8])],
            format(bound[8], "04b"))
    version = struct.unpack(">H", bound[4:6])[0]
    assert sites_are(mapping_sites(m, symbols), version, bound[8]), \
        "init left the mapping sites at %s for a tune of version %d" % (
            [["%04X %04X" % one for one in sites] for sites in mapping_sites(m, symbols)],
            version)
    instances = pairs(m, symbols) if "ymxr_look" in symbols else 0
    # each subtune of the set, of which the first uses every effect
    ends, jumps = 0, 0
    for number, (at, _) in enumerate(spans, 1):
        some, more = callbacks(body, symbols, body[at + 8], number)
        ends, jumps = some, jumps + more
    places = interrupted(body, symbols, spans[0][0], 1) if LOWERS else 0
    m.call("core-exit")
    assert not m.byte(CODE + symbols["sndh_state"]) & 1, "the core's exit left the tune playing"
    assert masked(m.psg) == masked(HUSHED), \
        "exit wrote %s, not the chip state a tune starts from" % masked(m.psg)
    assert m.long(SPURIOUS) == host, "exit left $60 at %08x, not the host's %08x" % (
        m.long(SPURIOUS), host)
    said = ("%d jmps to a callback over four inits a subtune" % jumps if "ymxr_jumps" in symbols
            else "each an rte after four inits a subtune, two with the magic")
    if places:
        said += ", %d places where an interrupted tick goes on after an init" % places
    return core_name(flags), len(code), instances, ends, said


# For the buffered player (#473): the switch with which it is assembled, how
# many frames of a tune a check plays at most, the workspace, and the
# addresses of the header and the bytes of the ring, in the memory of the
# workspace after its state. A ring for BUFFERED_AHEAD frames has one more
# slot, because the slot after the last frame that was written is the one that
# play reads next.
BUF_ON = "-dYMXR_BUFFERED=1"
BUFFERED_FRAMES = 3000
BUFFERED_WS = WORK + 0x100
BUFFERED_HEAD, BUFFERED_RING = 0x70000, 0x70100
BUFFERED_AHEAD = 4


def buffered_frames():
    """How many frames of a tune a check of the buffered player plays at most:
    BUFFERED_FRAMES, or fewer with -frames."""
    return min(BUFFERED_FRAMES, MOST_FRAMES or BUFFERED_FRAMES)


# The tunes of the kit with a deferred start for which -map also checks a copy
# without it (undeferred).
UNDEFERRED = ("mapped.ymxr", "sync-volume.ymxr", "cuts.ymxr")


def undeferred(path, work):
    """A copy of the tune at path in which each deferred start is made in its
    row (SPEC.md 4.8). Bit 3 of each control column is cleared if bit 7 is
    set, and so is bit 4 of the effects byte. The file is in work and has
    the name of the tune with -nodefer."""
    with open(path, "rb") as f:
        file = f.read()
    _, count, table_at, _, index_at = tune_file(file)
    entries = [long_at(file, index_at + 4 * n) for n in range(count)]
    starts = [entry & ~COUNTED for entry in entries if entry]
    table = file[table_at:starts[0] if starts else len(file)]
    code, out, err = ran([DTX_WRITE, "-text"], table)
    assert code == 0, err.decode()
    rows = [list(map(int, line.split(","))) for line in out.decode().splitlines()
            if line and line[0].isdigit()]
    edits = {(n, c): row[c] & ~0x08 for n, row in enumerate(rows) for c in (16, 20, 24, 28)
             if row[c] & 0x88 == 0x88}
    out = bytearray(edited(file, edits))
    out[8] &= ~0x10
    at = os.path.join(work, os.path.basename(path)[:-len(".ymxr")] + "-nodefer.ymxr")
    with open(at, "wb") as f:
        f.write(bytes(out))
    return at


def buffered_names(args, wide, swept=False):
    """The tunes for a check of the buffered player. These are the tunes in
    the arguments, or without any those of the conformance kit, the
    fixtures in ym/test, the hard sync of ym/square-sync, and the songs of
    ym/rhyme if that folder is there. With -corpus a selection from the
    corpus comes after them.

    With -map these come after them: the tunes of mapped_tunes, the copies
    for UNDEFERRED, the tune of fallback_tune, and those of copy_cases,
    near_starts, near_switches, late_calls, pending_rows, dropped_starts
    and cut_cases, with a copy of each that has a deferred start. With
    swept also those of sweep_cases. An argument that is not a path selects
    the one of these tunes with that file name, with or without .ymxr."""
    if args and all(map(os.path.exists, args)):
        return args
    made = []
    if MAP:
        work = tempfile.mkdtemp(prefix="ymxr-undeferred")
        kit = os.path.join(ROOT, "doc", "conformance", "tunes")
        made = [at for _, at, _ in mapped_tunes()]
        made += [undeferred(os.path.join(kit, one), work) for one in UNDEFERRED]
        made.append(fallback_tune())
        made += [at for _, at in copy_cases()]
        made += [at for _, at in near_starts()]
        made += [at for _, at in near_switches()]
        made += [at for _, at in late_calls()]
        made += [at for _, at in pending_rows()]
        made += [at for _, at in dropped_starts()]
        cuts = cut_cases()
        made += [at for _, at, _ in cuts]
        made += [undeferred(at, work) for _, at, deferred in cuts if deferred]
    if swept:
        made += [at for _, at in sweep_cases()]
    if args:
        by_name = {os.path.basename(at): at for at in made}
        by_name.update({name[:-len(".ymxr")]: at for name, at in list(by_name.items())})
        return [a if os.path.exists(a) else by_name.get(a, a) for a in args]
    kit = os.path.join(ROOT, "doc", "conformance", "tunes")
    test = os.path.join(ROOT, "ym", "test")
    rhyme = os.path.join(ROOT, "ym", "rhyme")
    names = sorted(os.path.join(kit, n) for n in os.listdir(kit) if n.endswith(".ymxr"))
    names += sorted(os.path.join(test, n) for n in os.listdir(test) if n.endswith(".ym"))
    names.append(os.path.join(ROOT, "ym", "square-sync", "square-sync.ymxr"))
    if os.path.isdir(rhyme):
        names += sorted(os.path.join(rhyme, n) for n in os.listdir(rhyme)
                        if n.endswith(".ymxs"))
    names += made
    if wide is not None:
        names += spread(int(wide[len("-corpus"):] or CORPUS_TUNES))
    return names


# Why a tune with bit 5, 6 or 7 of its effects cannot play on the buffered
# player without -map. The lookup, a cut and copy from frame are all only in
# the core with -map. A tune with syncs plays if it does not need one of
# these. A tune with bit 4, the deferred start, plays on the two cores with
# YMXR_DEFER (buffered_pair).
BUFFERED_LATER = ("the lookup is in the core with -map", "a cut is in the core with -map",
                  "copy from frame is in the core with -map")

def host_length(rate, path=None):
    """L, the length of a frame, in 1/65,536 of a cycle. It is the first of
    these that applies:

    - the value of -length
    - the length for a tune of sweep_cases at path
    - with -hostc 0, a 0, as from a host that leaves it to the player
    - with -hostcl, what the program stub writes: the MFP cycles that its
      timer counts for a frame (BINARIES.md 4.10)
    - L0, which is 2,457,600 divided by the rate and rounded down, as the
      player calculates it if L is 0 in the header"""
    if HOST_LENGTH is not None:
        return int(HOST_LENGTH * 65536)
    if path in SWEEP_LENGTH:
        return int(SWEEP_LENGTH[path] * 65536)
    if HOST_C is not None and not HOST_C[0]:
        return 0
    if HOST_C is not None and not HOST_C[1]:
        nibble, count, ticks = stub_timer(rate)
        return PRESCALER[nibble] * count * (ticks // rate) * 65536
    return MFP_CLOCK * 65536 // rate


def ring_header(size, length, near=0):
    """The header of the ring (BINARIES.md 2.12; #473, decisions 11 and 1).
    The ring is at BUFFERED_RING and has size bytes, and the indices and
    busy are 0. L is length, in 1/65,536 of a cycle, written as a long with
    the cycles and a word with the fraction. G is near, in MFP cycles."""
    return struct.pack(">IIHHIIHH", BUFFERED_RING, size, 0, 0, 0, length >> 16,
                       length & 0xFFFF, near)


def slot_bytes(tune, buffered, near):
    """The size of a slot for this tune with G near, on the buffered core with
    this code and these symbols. It is the calculation in its init
    (buffer.S, ymxr_bslot), with which a tool chooses the size of a ring.

    It is the sum of SB_FRAME and the longest path of an effect for each
    effect that the tune uses. That path is in ymxr_sbe, by bits 4 to 6 of
    the effects byte, and in its second half for a tune with syncs. SB_SYNC
    is added for a tune with syncs, SB_CLAIMS for one with a claim list,
    FX_COPY if a row starts copy from frame, and FX_NEAR if G is not 0. The
    result is at least SB_END."""
    code, symbols = buffered
    at = symbols["ymxr_sbe"] + 2 * ((tune.effects >> 4 & 7) + (8 if tune.syncs else 0))
    size = equate("SB_FRAME", symbols) + bin(tune.effects & 15).count("1") \
        * struct.unpack(">H", code[at:at + 2])[0]
    if tune.syncs:
        size += equate("SB_SYNC", symbols)
    if tune.claim_list is not None:
        size += equate("SB_CLAIMS", symbols)
    if tune.effects & 0x80:
        size += equate("FX_COPY", symbols)
    if near:
        size += equate("FX_NEAR", symbols)
    return max(size, equate("SB_END", symbols))


def defer_mask(m, symbols, tune):
    """Writes ymxr_k_defer on machine m as a link does, for -kdefer. Bit i is
    set if the tune has deferred starts (bit 4 of its effects), and a row
    sets bits 7 and 3 in the control column of effect i, where bit 3 defers
    the start (SPEC.md 3.3, doc/LINKER.md)."""
    if "ymxr_k_defer" not in symbols:
        return
    mask = 0
    if tune.effects & 0x10:
        for i in range(4):
            c = EFFECT + 4 * i + 2
            if any(len(row) > c and row[c] & 0x88 == 0x88 for row in tune.rows):
                mask |= 1 << i
    m.mu.mem_write(CODE + symbols["ymxr_k_defer"], struct.pack(">H", mask))


# The linked buffered players of this run, by the path of the tune.
_BUFFERED_LINKED = {}


def buffered_linked(path):
    """The code and the symbols of the buffered player that ymxr-sndh
    -buffered links for the tune at path (linked_player). It is linked once
    for each tune, because a check makes two machines for every run of it."""
    if path not in _BUFFERED_LINKED:
        linked = linked_player(path, DEFINES + [BUF_ON])
        print("%-40s %s" % (os.path.basename(path)[:40], linked[2]))
        _BUFFERED_LINKED[path] = linked[:2]
    return _BUFFERED_LINKED[path]


def buffered_pair(path, work, plain, buffered, frames):
    """Loads a tune on the plain core and on the buffered core, each as its
    code and symbols, and calls init on both. Returns the tune and the two
    machines. The ring has room for `frames` frames, or is the one of two
    slots in the workspace if that is 0.

    If the tune cannot be played, the result is the reason: bits 5 to 7 of
    its effects without -map (BUFFERED_LATER), another format, or an error
    from the binder or from init of the plain core. A tune with bit 4 plays
    on the two cores with YMXR_DEFER (deferring_builds) and not on plain
    and buffered, and each machine has the symbols of its core. With
    -linked the buffered core is the one that ymxr-sndh links for the tune
    (buffered_linked), and the plain core is still the assembled one.

    For the tune of fallback_tune on a PC-relative core, the page area
    comes after the tune, as in fallbacks. An area before the tune would
    fill the reach of the first handler. placed puts the tune at the first
    multiple of 256 bytes after the area, and with some lengths of the core
    this is so far that the last rows of its sources are out of reach."""
    global AREA_AFTER
    try:
        file, _ = convert(path, work)
    except AnotherFormat:
        return "another format"
    bound = bind(file, work)
    if bound is None:
        return "the binder rejects it"
    tune = Tune(bound, work)
    later = [BUFFERED_LATER[b - 5] for b in range(5, 8) if tune.effects >> b & 1 and not MAP]
    if later:
        return ", ".join(later)
    if tune.effects & 0x10 and DEFER_ON not in DEFINES:
        plain, buffered = deferring_builds()
    if LINKED:
        buffered = buffered_linked(path)
    AREA_AFTER = PCREL and path in _FALLBACK.values()
    try:
        one = Machine(plain[0], plain[1], bound)
        if KDEFER:
            defer_mask(one, plain[1], tune)
        if one.call("init", a0=FILE, a1=BUFFERED_WS) != 0:
            return "the plain core's init reports -1"
        other = Machine(buffered[0], buffered[1], bound)
        if KDEFER:
            defer_mask(other, buffered[1], tune)
    finally:
        AREA_AFTER = False
    head, near = 0, NEAR[0] if NEAR is not None and frames else 0
    slot = slot_bytes(tune, buffered, near)
    if frames:
        head = BUFFERED_HEAD
        other.mu.mem_write(head, ring_header((frames + 1) * slot,
                                             host_length(tune.rate, path), near))
    assert other.call("init", a0=FILE, a1=BUFFERED_WS, a3=head) == 0, \
        "%s: the buffered core's init reports -1" % os.path.basename(path)
    ring = BUFFERED_RING if frames else BUFFERED_WS + other.symbols["WS_BUF"] \
        + other.symbols["BF_RING"]
    assert other.word(ring + other.symbols["BS_NEXT"]) == slot, \
        "%s: init divides the ring into slots of %d bytes, and the rule %d" % (
            os.path.basename(path), other.word(ring + other.symbols["BS_NEXT"]), slot)
    other.slot = slot
    return tune, one, other


class Advances:
    """Watches the buffered machine m. It records each read of the registers
    of the chip and the MFP and each access to the vector of a timer during
    an advance, the size in bytes of the largest slot, where the code in
    each slot ends, and the play calls that find the ring empty."""

    def __init__(self, m, symbols):
        self.m, self.reads, self.largest, self.empty = m, [], 0, 0
        self.vectors = []
        self.ends = {}
        self.running = False

        def read(mu, access, address, size, value, data):
            if self.running:
                self.reads.append(address)

        def vector(mu, access, address, size, value, data):
            if self.running:
                self.vectors.append(address)

        def filled(mu, address, size, data):
            # after the last instruction of the code: a2 is the slot, and a6
            # its end
            slot, end = mu.reg_read(UC_M68K_REG_A2), mu.reg_read(UC_M68K_REG_A6)
            self.largest = max(self.largest, end - slot)
            self.ends[slot] = end

        def empty(mu, address, size, data):
            self.empty += 1

        for begin, end in ((PSG, PSG + 3), (MFP, MFP + 0x3F)):
            m.mu.hook_add(UC_HOOK_MEM_READ, read, begin=begin, end=end)
        for at in (t["vector"] for t in TIMER):
            m.mu.hook_add(UC_HOOK_MEM_READ | UC_HOOK_MEM_WRITE, vector, begin=at, end=at + 3)
        past = CODE + symbols["ymxr_clpast"] + 4
        m.mu.hook_add(UC_HOOK_CODE, filled, begin=past, end=past)
        at = CODE + symbols["ymxr_bempty"]
        m.mu.hook_add(UC_HOOK_CODE, empty, begin=at, end=at)

    def advance(self, name):
        """Runs one advance, which must leave the chip, the MFP and the
        vectors of the timers. Returns 1 if it wrote a frame, and 0 if the
        ring is full or the tune has ended."""
        self.running = True
        wrote = self.m.call("advance", a0=BUFFERED_WS)
        self.running = False
        assert not self.reads and not self.vectors and not self.m.psg and not self.m.mfp, \
            "%s: an advance read %r, read or wrote the vectors at %r and wrote %r %r" % (
                name, self.reads[:4], self.vectors[:4], self.m.psg[:4], self.m.mfp[:4])
        return wrote

    def patch(self, name):
        """Inverts the low bit of the first value in the register block of the
        slot that play reads next. Returns the number of words in the
        block, that word and the new one. The result is None for the frame
        at the end of the tune and for an empty block. The first long of
        the slot is the address of the block. The block begins with the
        word 56, and then -6 times the number, as in 0.36.0."""
        mu = self.m.mu
        read = struct.unpack(">H", mu.mem_read(BUFFERED_HEAD + 8, 2))[0]
        block = long_at(bytes(mu.mem_read(BUFFERED_RING + read, 4)), 0)
        if block == 0:
            return None
        mark, words = struct.unpack(">Hh", mu.mem_read(block, 4))
        assert block == BUFFERED_RING + read + self.m.symbols["BS_MARK"] and mark == 56, \
            "%s: the slot's first long is %X, and the word there %d" % (name, block, mark)
        count = -words // 6
        if count == 0:
            return None
        register, value = mu.mem_read(block + 4, 2)
        mu.mem_write(block + 5, bytes([value ^ 1]))
        return count, (register, value), (register, value ^ 1)


def buffered_builds(defines=None):
    """The plain core and the buffered core for the switches of this run, or
    for defines, with the lookup if -map is set. With the lookup, the
    buffered core may not have more bytes from ymxr_handlers to its end
    than the plain one. These bytes reduce the reach for a page and for a
    source after the core (reach_of, BINARIES.md 5.5 and 5.6)."""
    if LEAN:
        raise SystemExit("the buffered cores are without the lean tick")
    defines = DEFINES if defines is None else defines
    plain, buffered = build(defines), build(defines + [BUF_ON])
    if MAP:
        tails = [len(code) - symbols["ymxr_handlers"] for code, symbols in (plain, buffered)]
        assert tails[1] <= tails[0], (
            "the buffered core is %d bytes from ymxr_handlers to its end, and the plain core %d"
            % (tails[1], tails[0]))
    return plain, buffered


# The frames of -blocks: how many of the tune are played at most before the
# first stop, and how many of each subtune after a switch.
BLOCKS_FRAMES, BLOCKS_SWITCHED = 60, 24


class CodeAccesses:
    """Records the bytes of a core that its instructions read and write as
    data. `made` has ("read" or "write", the offset of the instruction, the
    offset of the byte) for each access since it was last cleared.

    For the whole core, `where` has for each byte its offset in the linked
    core, or None if the link has left it out. `made` then has the offsets
    of the linked core, and does not have the accesses of instructions that
    were left out."""

    def __init__(self, m, size, where=None):
        self.made = set()
        self.pc = None
        where = where or range(size)

        def ran(mu, address, length, data):
            # in a hook for an access, the program counter of Unicorn is not
            # that of the instruction
            self.pc = where[address - CODE] if address - CODE < size else size

        def access(kind):
            def one(mu, access, address, length, value, data):
                if self.pc is not None:
                    self.made.update((kind, self.pc, at)
                                     for at in where[address - CODE:address - CODE + length])
            return one
        m.mu.hook_add(UC_HOOK_CODE, ran)
        for kind, hook in (("read", UC_HOOK_MEM_READ), ("write", UC_HOOK_MEM_WRITE)):
            m.mu.hook_add(hook, access(kind), begin=CODE, end=CODE + size - 1)


def blocks_runs(names):
    """Compares the buffered player that ymxr-sndh -buffered links for each
    tune with the whole core for the same switches (-blocks). Each file has
    two subtunes: the tune, and one of the kit at the same rate and without
    a deferred start. They are called through the entries of the core, with
    the ticks of the timers, and each play call prepares its frame.

    The tune plays until the first frame with the hook of a deferred start
    in a handler, or for BLOCKS_FRAMES frames, and stops. The other subtune
    then plays BLOCKS_SWITCHED frames and stops, and the tune plays its
    first frames again and stops. With -lazy and -restoreG the claim list
    also restores the timers during the tune.

    Each call and each tick must make the same writes to the chip and the
    MFP as on the whole core. In the linked core, a label in a piece that
    is left out is at the byte after that piece (doc/LINKER.md). An
    instruction that uses the piece on the whole core would then use the
    bytes of another piece.

    The run fails if this happens (CodeAccesses): if an instruction uses a
    piece that is left out, or if it uses a byte in the linked core that it
    does not use on the whole one. If a mask sends the linked core on
    another path, the instructions on that path are not checked."""
    work = tempfile.mkdtemp(prefix="ymxr-blocks")
    kit = os.path.join(ROOT, "doc", "conformance", "tunes")
    others = {}
    for name in sorted(os.listdir(kit)):
        with open(os.path.join(kit, name), "rb") as f:
            file = f.read()
        if name.endswith(".ymxr") and name != "wrong-version.ymxr" and not file[8] & 0x10:
            others.setdefault(file[6:8], []).append((name, file))

    def tune_run(path, work):
        """The counts for the run of a tune, or why it is left out."""
        name = os.path.basename(path)
        try:
            file, _ = convert(path, work)
        except AnotherFormat:
            return "another format"
        if bind(file, work) is None:
            return "the binder rejects it"
        other = next((one for one in others.get(file[6:8], []) if one[0] != name), None)
        files = [file] + ([other[1]] if other else [])
        whole = sndh_of(files, DEFINES + [BUF_ON], work)
        if whole is None:
            return "the set is past the displacement's reach"
        paths = []
        for n, one in enumerate(files):
            paths.append(os.path.join(work, "subtune%d.ymxr" % (n + 1)))
            with open(paths[-1], "wb") as f:
                f.write(one)
        made = linked_file(paths, DEFINES + [BUF_ON])
        # for each byte of the whole core its offset in the linked core
        where, start, gone = [], 0, 0
        for piece, at, to in made.table[0]:
            where += range(start - gone, at - gone)
            where += [None] * (to - at) if made.lost.get(piece) else range(at - gone, to - gone)
            start, gone = to, gone + made.lost.get(piece, 0)
        where += range(start - gone, len(made.core) - gone)
        assert len(where) == len(made.core) and len(made.core) - gone == len(made.linked)
        body = from_front(whole[struct.unpack(">h", whole[2:4])[0] + 2:])
        assert struct.unpack(">H", body[22:24])[0] == made.flags, (
            "%s: the core of -carried is not the core linked, %s" % (name, made.name))
        symbols, moved = made.symbols, moved_labels(made.symbols, 0, made)
        one, two = Machine(body, symbols, b""), Machine(made.body, moved, b"")
        reads = (CodeAccesses(one, len(made.core), where), CodeAccesses(two, len(made.linked)))
        timers = Timers.of_machine(one, 0)
        one.timers = two.timers = timers
        clocks = MFP_CLOCK / struct.unpack(">H", file[6:8])[0]
        table, workspace = table_of(body)[0], CODE + ((long_at(body, 32) + 3) & ~3)
        records = [workspace + equate("WS_FX", symbols) + e * equate("FX_SIZE", symbols)
                   for e in range(4)]
        names_of = sorted((at, label) for label, at in moved.items() if label in moved.text)
        state = {"calls": 0, "hooked": 0, "restored": 0, "ticks": 0}

        def label(at):
            """The label of the linked core before byte `at`, with the number
            of bytes after it."""
            first, name = max((one for one in names_of if one[0] <= at), default=(0, ""))
            return "%s+%d" % (name, at - first)

        def both(what, act):
            """Runs act on both machines, and compares each write and each
            access to the code with those on the whole core."""
            for m, accesses in zip((one, two), reads):
                accesses.made.clear()
                act(m)
            assert (one.psg, one.mfp) == (two.psg, two.mfp), (
                "%s: %s writes %r %r, and on the whole core %r %r"
                % (name, what, two.psg[:6], two.mfp[:6], one.psg[:6], one.mfp[:6]))
            was, now = reads[0].made, reads[1].made
            for kind, pc, at in sorted(now - was):
                assert (kind, pc, None) not in was, (
                    "%s: %s %ss the code at %s, at %s, which on the whole core %ss a piece"
                    " the link left out" % (name, what, kind, label(at), label(pc), kind))
            timers.apply(one.mfp)
            state["calls"] += 1

        def hooked():
            """Whether the hook of a deferred start is in a handler of the
            whole core: the word where an installer has its last hook is
            then the branch that was written when the start was armed."""
            for e in range(4) if "ymxr_inst0" in symbols else ():
                branch = one.word(records[e] + equate("FX_HOOKW", symbols))
                site = one.long(CODE + symbols["ymxr_inst%d" % e]
                                + equate("INST_BACKA", symbols))
                if branch and one.word(site) == branch:
                    return True
            return False

        def start(s):
            both("the init of subtune %d" % s, lambda m: m.call("core-init", d0=s))
            assert one.byte(CODE + symbols["sndh_state"]) & 1, (
                "%s: the core's init rejects subtune %d" % (name, s))
            bound = table_of(body)[1][s - 1]
            timers.effects = body[bound + 8] & 15
            timers.claims = claims_of(one, workspace, symbols, body[bound + 10] & 0x20)

        def frame(s, f):
            owned = timers.claims() if timers.claims else 0
            both("subtune %d's frame %d" % (s, f), lambda m: m.call("core-play"))
            wrote = list(one.psg)
            state["restored"] += bin(owned & ~(timers.claims() if timers.claims else 0)).count("1")
            for i in timers.due(clocks):
                both("a tick of effect %d in subtune %d's frame %d" % (i, s, f),
                     lambda m: m.interrupt(TIMER[i]["vector"]))
                wrote += one.psg
                state["ticks"] += 1
            return wrote

        def leave(s):
            state["hooked"] += hooked()
            both("the exit of subtune %d" % s, lambda m: m.call("core-exit"))
        start(1)
        alone = []
        for f in range(min(BLOCKS_FRAMES, MOST_FRAMES or BLOCKS_FRAMES)):
            alone.append(frame(1, f))
            if hooked():
                break
        leave(1)
        for s in (len(files), 1):
            start(s)
            for f in range(BLOCKS_SWITCHED):
                wrote = frame(s, f)
                assert s != 1 or f >= len(alone) or wrote == alone[f], (
                    "%s: frame %d after a switch is not the frame after the first init"
                    % (name, f))
            leave(s)
        return state, made.blocks_out
    left, total = 0, Counter()
    defers = Counter()
    for path, run in zip(names, in_parts(tune_run, names, work)):
        name = os.path.basename(path)
        if isinstance(run, str):
            print("%-40s left out: %s" % (name[:40], run))
            left += 1
            continue
        total.update(run[0])
        total["tunes"] += 1
        # the effects whose installer is left out by the link, if it kept one
        # for another effect
        gone = [one for one in run[1] if re.match("defer[0-3]$", one)]
        defers[len(gone) if len(gone) < 4 else 0] += 1
        print("%-40s %d calls and ticks, %d stops with a hook in place, %d restores, %s" % (
            name[:40], run[0]["calls"], run[0]["hooked"], run[0]["restored"],
            ", ".join(gone) + " left out" if 0 < len(gone) < 4 else "every installer or none"))
    shutil.rmtree(work, ignore_errors=True)
    return ("%d tunes, %d left out, %d with an installer kept and one left out: each init, play"
            " call, tick and stop on the linked buffered player writes as on the whole core, and"
            " none uses a piece left out, %d calls, %d of them ticks, %d stops with a hook in"
            " place, %d restores"
            % (total["tunes"], left, sum(n for k, n in defers.items() if k), total["calls"],
               total["ticks"], total["hooked"], total["restored"]))


def deferring_builds():
    """The cores of buffered_builds with the deferred start (YMXR_DEFER=1),
    for a tune with bit 4 of its effects."""
    return buffered_builds(switched(DEFINES, defer=True))


# The tunes of -ring: tunes of the kit at 50 Hz that have effects, a claim
# list, a counted source or a source for the envelope, and two dumps.
RING_TUNES = [os.path.join(ROOT, "doc", "conformance", "tunes", one)
              for one in ("chambers.ymxr", "claims.ymxr", "counted.ymxr",
                          "envelope.ymxr", "envelope-counted.ymxr", "preempt.ymxr",
                          "plays-once.ymxr")] + \
             [os.path.join(ROOT, "ym", "test", one)
              for one in ("Turrican - world 4-3.ym", "Synergy Credits.ym")]
# The number of rows that a program of -ring plays, and the number of VBLs for
# a run of it.
RING_ROWS = 500
RING_VBLS = RING_ROWS + 400


# Labels that can come after the handlers: those of the code for a start, of
# the tables, and of the end of the player. The handlers end at the first of
# these after ymxr_handlers. In a core without the lookup the code for a start
# comes after them, and in one with it they are at the end of the player. A
# link that leaves out the handlers also leaves out the labels for a start.
RING_PAST = ("ymxr_widereset", "ymxr_widestart", "ymxr_rem", "ymxr_k_effect",
             "ymxr_end")
# A write to ISRB by the frame marks a play call. The play entry of the SNDH
# file makes it before the core reads the ring (YMXR_sndh.S). The installers
# also make it, but from the code of the handlers, so it counts as a write of
# a tick.
RING_MARK = 0xFFFFFA11


def ring_calls(writes, first, last, at):
    """Divides the writes of a -ring run by play call. The result has first
    the writes of the frame and those of ticks before the first play call,
    each as (frame, register, value), with the frames counted from the
    first write. Then it has for each play call its writes of the frame and
    of ticks, from its mark to the next one, each as (frames since the
    mark, register, value), and the frame of its mark."""
    zero = writes[0][0]
    head, calls = ([], []), []
    for f, reg, value, pc, _ in writes:
        tick = first <= pc - at < last
        if not tick and reg == RING_MARK:
            calls.append(([], [], f))
        if calls:
            frame, ticks, marked = calls[-1]
            (ticks if tick else frame).append((f - marked, reg, value))
        else:
            head[tick].append((f - zero, reg, value))
    return head, [(frame, ticks, marked - zero) for frame, ticks, marked in calls]


def ring_runs(names):
    """Compares the buffered core under Hatari with the core without the ring
    (-ring). Each tune is in a program that plays from the VBL. It is run
    once on the linked core without the ring, and twice on the buffered
    core, where the key loop fills the ring: with -fill, 4 frames ahead,
    and with -fill1f, two slots, one frame ahead. The stub writes the
    length of the PAL VBL and the G of the subtune into the header of the
    ring.

    The trace has the writes to the chip and the MFP. A write from the code
    of the tick handlers is a write of a tick, and every other one a write
    of the frame. RING_MARK marks each play call. The writes before the
    first play call are compared by frame, counted from the first write of
    the program. Those from each mark to the next are compared by play
    call, by the number of frames after the mark.

    Each buffered run must make the same writes of the frame as the run
    without the ring: the same registers and values in the same order and
    in the same frame, and each play call in the same frame. For a tune
    that differs, the first difference is printed, and the run goes on with
    the other tunes.

    Two differences at the start are allowed, and reported:

    - The first play call can come a frame later, if the buffered start
      continues past a VBL and the other start does not. Every later play
      call then also comes later.
    - A play call with an empty ring only writes the mark, where the run
      without the ring plays a frame. It is left out of the comparison, and
      every later play call comes a frame later. The buffered run then
      plays a frame fewer, so the last frame of the other run is not
      compared, and neither is the stop after the last frame of the
      buffered run. An empty ring after the buffered run has played two
      frames is an error.

    The writes of ticks are counted, but can differ. The buffered play call
    writes the operands of the handlers and the timers earlier in the frame
    than the ordinary one, so a tick between these two times reads the row
    after a start in one run and the row before it in the other. The line
    for a tune has the number of tick writes in each run, and the number of
    play calls in which they differ."""
    work = tempfile.mkdtemp(prefix="ymxr-ring")
    failed = []
    # -raster, -abs and -cb select one of the eight buffered cores
    defines = ((["-dYMXR_PERF=1"] if PERF else []) + ([] if PCREL else ["-dYMXR_PCREL=0"])
               + ([CB_ON] if CB else []))
    switches = ((["-raster"] if PERF else []) + ([] if PCREL else ["-abs"])
                + (["-callbacks"] if CB else []))
    stub = len(open(os.path.join(ROOT, "go", "binaries", "data", "YMXR_prg.bin"),
                    "rb").read())
    for tune in names or RING_TUNES:
        name = os.path.basename(tune)
        file, _ = convert(tune, work)
        rate = file[6] << 8 | file[7]
        if rate != 50:
            print("%-40s left out: it plays at %d Hz, and -ring plays from the VBL"
                  % (name, rate))
            continue
        spans = {}
        for buffered in (False, True):
            player, symbols = linked_player(tune, defines + ([BUF_ON] if buffered else []))[:2]
            # the handlers and their installers end at the first label of
            # RING_PAST that comes after them and that the link keeps
            spans[buffered] = (player, ticks_at(symbols),
                               min(symbols[k] for k in RING_PAST if k in symbols
                                   and symbols[k] > symbols["ymxr_handlers"]))
        played = {}
        # The program without the ring is made from an SNDH file. One that is
        # made from a tune with one timer has lean ticks (tools.md 13.1), and
        # then also writes the vector register of the MFP.
        r = spawned([os.path.join(ROOT, "bin", "ymxr-sndh"), "-silent", *switches], input=file,
                    capture_output=True)
        assert r.returncode == 0, "%s: %s" % (name, r.stderr.decode())
        for kind, source, flags in (("plain", r.stdout, []),
                                    ("-fill", file, [*switches, "-fill"]),
                                    ("least", file, [*switches, "-fill1f"])):
            r = spawned([os.path.join(ROOT, "bin", "ymxr-prg"), "-silent", "-vbl",
                         "-r%d" % RING_ROWS, *flags], input=source, capture_output=True)
            assert r.returncode == 0, "%s, %s: %s" % (name, kind, r.stderr.decode())
            prg = r.stdout
            # the SNDH file comes after the stub, and the long at 20 of the
            # stub has the place of the core in it
            sndh = 28 + stub
            player, first, last = spans[kind != "plain"]
            found = prg.find(player)
            assert found > sndh, "%s, %s: the linked player is not in the program" % (
                name, kind)
            first += found - sndh
            last += found - sndh
            program = "R%d.PRG" % len(played)
            with open(os.path.join(work, program), "wb") as f:
                f.write(prg)
            writes, at = under_hatari(work, program, RING_VBLS,
                                      "psg_write,video_vbl,mfp_write")
            assert writes, "%s, %s: the run wrote no register" % (name, kind)
            played[kind] = ring_calls(writes, first, last, at)
        (base_head, base_head_ticks), base = played["plain"]
        said = ["%d play calls, %d frame writes, %d tick writes"
                % (len(base), len(base_head) + sum(len(c[0]) for c in base),
                   len(base_head_ticks) + sum(len(c[1]) for c in base))]
        for kind in ("-fill", "least"):
            (head, head_ticks), got = played[kind]
            # A play call that only writes the mark, where the run without the
            # ring plays a frame, found the ring empty. It is left out, and
            # the run plays a frame fewer.
            paired, empty = [], []
            for n, call in enumerate(got):
                if ([reg for _, reg, _ in call[0]] == [RING_MARK] and len(paired) < len(base)
                        and base[len(paired)][0] != call[0]):
                    empty.append((n + 1, len(paired)))
                    continue
                paired.append(call)
            # how many frames later the first play call comes than in the run
            # without the ring, because the start went on past a VBL
            shift = got[0][2] - base[0][2] if got and base else 0
            differs = None
            if head != base_head:
                n = next((i for i, (a, b) in enumerate(zip(base_head, head)) if a != b),
                         min(len(base_head), len(head)))
                differs = "frame write %d before the first play call differs, %s against %s" % (
                    n, base_head[n] if n < len(base_head) else None,
                    head[n] if n < len(head) else None)
            elif len(got) != len(base):
                differs = "%d play calls against %d" % (len(got), len(base))
            elif any(before > 1 for _, before in empty):
                differs = "play call %d on the empty ring after %d frames" % next(
                    (n, before) for n, before in empty if before > 1)
            else:
                for i, call in enumerate(paired):
                    one = base[i][0]
                    # each play call must be in the same frame as without the
                    # ring, plus this shift, and one more for each play call
                    # with an empty ring before it
                    at = base[i][2] + shift + sum(1 for _, before in empty if before <= i)
                    if call[2] != at:
                        differs = "play call %d at frame %d against %d" % (i + 1, call[2], at)
                        break
                    # if the run plays fewer frames, the stop comes after its
                    # last one, while the run without the ring stops a frame
                    # later
                    other = call[0][:len(one)] if empty and i == len(paired) - 1 else call[0]
                    if other != one:
                        n = next((j for j, (a, b) in enumerate(zip(one, other)) if a != b),
                                 min(len(one), len(other)))
                        differs = "play call %d, frame write %d of %d and %d differs, %s against %s" % (
                            i + 1, n, len(one), len(other), one[n] if n < len(one) else None,
                            other[n] if n < len(other) else None)
                        break
            if differs:
                said.append("%s: %s" % (kind, differs))
                failed.append(name)
                continue
            notes = []
            if shift:
                notes.append("the first play call %d frame%s %s" % (
                    abs(shift), "" if abs(shift) == 1 else "s", "later" if shift > 0 else "earlier"))
            if empty:
                notes.append("%d play call%s on the empty ring at the start (%s), the last %d of"
                             " the run without the ring unpaired"
                             % (len(empty), "" if len(empty) == 1 else "s",
                                ", ".join(str(n) for n, _ in empty), len(empty)))
            moved = sum(1 for i, call in enumerate(paired) if call[1] != base[i][1]) \
                + (head_ticks != base_head_ticks)
            if not moved and not notes:
                said.append("%s same" % kind)
                continue
            said.append("%s: %sframe writes same, %d tick writes, %d play calls of ticks differ"
                        % (kind, "".join(x + "; " for x in notes),
                           len(head_ticks) + sum(len(c[1]) for c in got), moved))
        print("%-32s %s" % (name, "; ".join(said)))
    if failed:
        raise SystemExit("-ring: %s differ, the files in %s" % (", ".join(sorted(set(failed))),
                                                                  work))
    shutil.rmtree(work, ignore_errors=True)
    return "the buffered core writes the frame writes of the core without the ring"


def advance_runs(names):
    """Checks the advance and the play call of the buffered player, without
    ticks (-advance). This is check 1 of #473 and the interface of the host
    in 0.33.0. For each tune, on a ring for BUFFERED_AHEAD frames:

    - Advances fill the ring, and the next one returns 0.
    - The frames play as on the plain core.
    - With an empty ring and busy set, a play call leaves the chip, the MFP
      and the read index. With busy clear it runs the advance and plays its
      frame.
    - Then two advances come after every second frame, up to the end of the
      tune. Both cores return -1 there, and an advance after it returns 0.

    Without a header, init makes a ring of two slots in the workspace, and
    each play call runs the advance. An advance may not read or write the
    chip, the MFP or the vector of a timer, and every slot must fit in
    FRAME_MAX.

    On cores with the deferred start, each core runs the installer for each
    switch that the model makes. A timer that the model stops is also
    stopped in each core before the code of the frame, as a tick would do
    it (advance_tune)."""
    plain, buffered = buffered_builds()
    work = tempfile.mkdtemp(prefix="ymxr-advance")
    played, largest, left = 0, 0, 0
    models = []
    most = buffered_frames()

    def tune_run(path, work):
        """Runs buffered_pair and advance_tune for a tune. Returns the reason
        why it is left out, or its largest slot and its model."""
        pair = buffered_pair(path, work, plain, buffered, BUFFERED_AHEAD)
        if isinstance(pair, str):
            return pair
        its = []
        return advance_tune(os.path.basename(path), path, work, plain, buffered, pair, most,
                            its), its
    for path, run in zip(names, in_parts(tune_run, names, work)):
        name = os.path.basename(path)
        if isinstance(run, str):
            print("%-40s left out: %s" % (name[:40], run))
            left += 1
            continue
        largest = max(largest, run[0])
        models += run[1]
        played += 1
    shutil.rmtree(work, ignore_errors=True)
    return ("%d tunes, %d left out: no advance reads or writes the chip, the MFP or a timer's"
            " vector, the ring's indices and busy byte as 0.33.0 has them, and the largest"
            " slot is %d bytes of FRAME_MAX's %d; %s"
            % (played, left, largest, buffered[1]["FRAME_MAX"],
               TickModel.summary(models, ticked=False)))



# For -sfx: the addresses of the example's code and of its variables, the
# frame of the first effect, the number of frames from one effect to the next,
# and the period after which the ring is emptied. In each SFX_DRAIN frames,
# the last BUFFERED_AHEAD + 2 are played without an advance. Two play calls
# then find the ring empty, and in the first one busy is set.
SFX_AT, SFX_VARIABLES = 0x7E000, 0x7F000
SFX_FIRST, SFX_EVERY, SFX_DRAIN = 30, 40, 200

# The registers of voice A that 68k/examples/sfx.S writes: the period, the
# mixer and the volume.
SFX_VOICE = (0, 1, 7, 8)


def sfx_example():
    """Assembles 68k/examples/sfx.S. Returns its code and its symbols."""
    return assemble("sfx.S", sources=os.path.join(ROOT, "68k", "examples"))


def sfx_tune(path, work, plain, buffered, example, test_dtx):
    """Plays the tune at path for -sfx on two buffered machines, the second
    one with the example, for at most buffered_frames frames. Returns the
    number of effects and three lists of the cycles of sfx_over: in frames
    without an effect, in frames with one, and in the frame after one. If
    the tune is left out, the result is the reason.

    In each frame the chip of the second machine is calculated from the
    writes of the first one. In a frame with an effect, R0, R1 and R8 are
    those of the effect, and R7 is that of the first machine with bit 0
    clear and bit 3 set. In the frame after the last one of an effect, the
    four registers are those of the first machine. A tune is left out if
    its frames write one of the four outside the register block, because
    the example needs voice A to be free for the host."""
    code, symbols = example
    pairs = [buffered_pair(path, work, plain, buffered, BUFFERED_AHEAD) for _ in range(2)]
    for pair in pairs:
        if isinstance(pair, str):
            return pair
    name = os.path.basename(path)
    a, b = pairs[0][2], pairs[1][2]
    b.mu.mem_write(SFX_AT, code)
    b.mu.mem_write(SFX_VARIABLES, bytes(symbols["O_SIZE"]))
    counter = CyclesOn(test_dtx)
    counter.attach(b)
    tone = [struct.unpack(">HHH", code[at:at + 6])
            for at in range(symbols["sfx_tone"], len(code) - 2, 6)]
    assert code[-2:] == b"\xff\xff", "the example's effect ends in a word other than -1"
    head, slots = BUFFERED_HEAD, BUFFERED_RING
    want = list(b.regs[:14])
    idle, played, after = [], [], []
    k, restore, effects, busied = None, False, 0, False
    for f in range(buffered_frames()):
        if f % SFX_DRAIN < SFX_DRAIN - BUFFERED_AHEAD - 2:
            busied = False
            for m in (a, b):
                while m.call("advance", a0=BUFFERED_WS):
                    pass
        if f >= SFX_FIRST and (f - SFX_FIRST) % SFX_EVERY == 0:
            b.routine(SFX_AT + symbols["sfx_start"], "sfx_start", a1=SFX_VARIABLES,
                      a2=SFX_AT + symbols["sfx_tone"])
            k, effects = 0, effects + 1
        read = a.word(head + 8)
        empty = read == a.word(head + 10)
        assert (read, empty) == (b.word(head + 8), b.word(head + 8) == b.word(head + 10)), \
            "%s frame %d: the two rings differ" % (name, f)
        busy = empty and not busied
        if busy:
            for m in (a, b):
                m.mu.mem_write(head + 12, b"\xff")
            busied = True
        ended = not empty and long_at(bytes(a.mu.mem_read(slots + read, 4)), 0) == 0
        counter._settle(None)
        before = counter.cycles
        b.routine(SFX_AT + symbols["sfx_over"], "sfx_over", a0=head, a1=SFX_VARIABLES)
        counter._settle(None)
        spent = counter.cycles - before
        assert not b.psg and not b.mfp, "%s frame %d: sfx_over wrote %r %r" % (
            name, f, b.psg, b.mfp)
        ra = a.call("play", a0=BUFFERED_WS)
        rb = b.call("play", a0=BUFFERED_WS)
        music, written, timers = list(a.psg), list(b.psg), (list(a.mfp), list(b.mfp))
        b.routine(SFX_AT + symbols["sfx_after"], "sfx_after", a0=head, a1=SFX_VARIABLES)
        assert not b.psg and not b.mfp, "%s frame %d: sfx_after wrote %r %r" % (
            name, f, b.psg, b.mfp)
        if busy:
            for m in (a, b):
                m.mu.mem_write(head + 12, b"\x00")
        assert ra == rb, "%s frame %d: play returns %X and %X" % (name, f, ra, rb)
        if ra == 0xFFFFFFFF:
            break
        if a.word(head + 8) != read:
            block = slots + read + symbols["BS_WORDS"]
            count = -struct.unpack(">h", a.mu.mem_read(slots + read + symbols["BS_COUNT"], 2))[0] // 6
            words = collections.Counter(tuple(a.mu.mem_read(block + 2 * n, 2)) for n in range(count))
            outside = collections.Counter(music) - words
            if any(r in SFX_VOICE for r, _ in outside):
                return "frame %d writes voice A outside its register block, %r" % (
                    f, sorted(outside))
        assert timers[0] == timers[1], "%s frame %d: the MFP %r against %r" % (
            name, f, timers[1], timers[0])
        others = [w for w in music if w[0] not in SFX_VOICE]
        assert [w for w in written if w[0] not in SFX_VOICE] == others, \
            "%s frame %d: the writes %r against %r" % (name, f, written, music)
        assert all(sum(1 for r, _ in written if r == one) <= 1 for one in SFX_VOICE), \
            "%s frame %d: a register of voice A written twice, %r" % (name, f, written)
        for r, v in music:
            want[r] = v
        if empty or ended:
            pass
        elif k is not None:
            period, coarse, volume = tone[k]
            want[0], want[1], want[8] = period & 0xFF, coarse & 0xFF, volume & 0xFF
            want[7] = a.regs[7] & 0xFE | 0x08
            played.append(spent)
            k += 1
            if k == len(tone):
                k, restore = None, True
        elif restore:
            for r in SFX_VOICE:
                want[r] = a.regs[r]
            after.append(spent)
            restore = False
        else:
            idle.append(spent)
        assert list(b.regs[:14]) == want, "%s frame %d: the chip %r against the model %r" % (
            name, f, list(b.regs[:14]), want)
    return effects, idle, played, after


def sfx_runs(names):
    """Checks 68k/examples/sfx.S on the buffered player, without ticks (-sfx).
    It runs sfx_tune for each tune, on a ring for BUFFERED_AHEAD frames.
    The example's equates for a slot must be those of the core."""
    plain, buffered = buffered_builds()
    example = sfx_example()
    for equate in ("BS_BLOCK", "BS_COUNT", "BS_WORDS"):
        assert example[1][equate] == buffered[1][equate], \
            "68k/examples/sfx.S has %s %d, and the core %d" % (
                equate, example[1][equate], buffered[1][equate])
    sys.path.insert(0, os.path.join(DTX_REPO, "68k", "test", "emu"))
    import test_dtx
    with_movep(test_dtx)
    work = tempfile.mkdtemp(prefix="ymxr-sfx")
    played, left = 0, 0
    most = [0, 0, 0]

    def tune_run(path, work):
        return sfx_tune(path, work, plain, buffered, example, test_dtx)

    def span(cycles):
        cycles = sorted(cycles)
        return "%d to %d, median %d" % (cycles[0], cycles[-1], cycles[len(cycles) // 2]) \
            if cycles else "none"
    for path, run in zip(names, in_parts(tune_run, names, work)):
        name = os.path.basename(path)
        if isinstance(run, str):
            print("%-40s left out: %s" % (name[:40], run))
            left += 1
            continue
        effects, idle, frames, after = run
        print("%-40s %d effects; sfx_over %s cycles without an effect, %s in an effect's"
              " frame, %s in the frame after one" % (name[:40], effects, span(idle),
                                                     span(frames), span(after)))
        for n, cycles in enumerate((idle, frames, after)):
            most[n] = max([most[n]] + cycles)
        played += 1
    shutil.rmtree(work, ignore_errors=True)
    return ("%d tunes, %d left out: after each play call the chip is the music's, with an"
            " effect's R0, R1 and R8 and voice A's bits of R7 in its frames and the music's"
            " four registers from the frame after its last, and each of the four written at"
            " most once a call; sfx_over at most %d cycles without an effect, %d in an"
            " effect's frame and %d in the frame after one" % (played, left, *most))

def copy_state(m, symbols):
    """The state of copy from frame on machine m after a play call (copy.S):
    the frame values of R0 to R13, and for each effect its handler for copy
    from frame (ymxr_cx0 to ymxr_cx3). If the vector is at one of its
    entries, that is the number of the entry, 0 to 2, and the immediates of
    the slots from there on. For another vector it is None."""
    mu = m.mu
    fv, stride = CODE + symbols["ymxr_fv"], equate("FV_STRIDE", symbols)
    values = b"".join(bytes(mu.mem_read(fv + r * stride, 1)) for r in range(14))
    size, w3 = equate("CX_SIZE", symbols), equate("CX_W3", symbols)
    entry, step = (equate("CX_E3", symbols), equate("CX_ESTEP", symbols)) if PERF else (w3, 8)
    aimed = []
    for i in range(4):
        cx = CODE + symbols["ymxr_cx%d" % i]
        vector = long_at(bytes(mu.mem_read(TIMER[i]["vector"], 4)), 0)
        k, off = divmod(vector - cx - entry, step)
        if not cx <= vector < cx + size or off or not 0 <= k < 3:
            aimed.append(None)
            continue
        aimed.append((k, b"".join(bytes(mu.mem_read(cx + w3 + 8 * j + 2, 4))
                                  for j in range(k, 3)).hex()))
    return values.hex(), aimed


def copy_differs(tune, one, plain, other, buffered):
    """Compares copy_state of the plain machine one and the buffered machine
    other, for a tune with copy from frame. Returns None if they are the
    same, and otherwise a text with both."""
    if not tune.effects & 0x80:
        return None
    first, then = copy_state(one, plain), copy_state(other, buffered)
    return None if first == then else "the frame values and the handlers of copy from" \
        " frame %r against %r" % (first, then)


def advance_tune(name, path, work, plain, buffered, pair, most, models):
    """Runs the checks of advance_runs for one tune, with the result of
    buffered_pair in pair, for at most `most` frames. Returns the largest
    slot. The TickModel of each run is added to models. It checks the
    starts without ticks."""
    largest = 0
    tune, one, other = pair
    plain, buffered = (one.code, one.symbols), (other.code, other.symbols)
    watch = Advances(other, buffered[1])
    model = TickModel(other, buffered[1], tune)
    models.append(model)
    mu = other.mu

    # the code of the frame in the buffered core, after the advance that a
    # play call with an empty ring runs (buffer.S, ymxr_bframe)
    slot_code = CODE + buffered[1]["ymxr_bframe"]

    def frame(at):
        then = other.call("play", a0=BUFFERED_WS, stops=(slot_code,))
        # The model compares some rows with the head of their frame
        # (read_row). If the ring is empty, the play call prepares that head.
        said = []
        model.rows(at, said)
        for line in said:
            print("%-40s %s" % (name[:40], line))
        if then is None:
            halted(at, True)
            then = other.go_on("play")
        else:
            halted(at, False)
        first = one.call("play", a0=BUFFERED_WS)
        assert (first, one.psg, one.mfp) == (then, other.psg, other.mfp), \
            "%s frame %d: %r against %r" % (name, at, (first, one.psg[:6], one.mfp[:6]),
                                            (then, other.psg[:6], other.mfp[:6]))
        copied = copy_differs(tune, one, plain[1], other, buffered[1])
        assert copied is None, "%s frame %d: %s" % (name, at, copied)
        wrote = model.follow()
        assert wrote is None, "%s %s" % (name, wrote)
        return first == 0xFFFFFFFF

    def install(m, symbols, e, inside):
        """Runs the installer of effect e on machine m through a spare vector,
        as the tick that makes the switch would. With inside this is in a
        play call that has stopped at the code of its frame, and the writes
        of the installer are left out of those of the call."""
        m.mu.mem_write(SPARE, struct.pack(">I", CODE + symbols["ymxr_inst%d" % e]))
        if not inside:
            m.interrupt(SPARE)
            return
        psg, mfp = len(m.psg), len(m.mfp)
        m.fire(SPARE)
        del m.psg[psg:], m.mfp[mfp:]

    def halted(at, inside):
        # Without ticks the timers do not stop, but a frame reads the control
        # register. The plain core does this when it arms a deferred start
        # (deferred.S, ymxr_arm and ymxr_pend), and both cores when a row
        # writes a timer whose control register is shared.
        #
        # So before the code of frame `at`, two things are done on each core.
        # If a start is pending on the plain core and the model makes the
        # switch in this frame, the core runs its installer through a spare
        # vector. If the model has stopped a timer, as a tick would, it is
        # also stopped in the register of the core. The play call of the
        # buffered core stops at the code of its frame for this, with inside
        # true. This is after the advance, which reads the head of the frame
        # if the ring is empty.
        #
        # If the model reads a start later (#473, decision 19), its timer
        # stops at the halt that the rig has calculated for it
        # (TickModel.select), after the frames before it have been followed.
        if not model.defers or not 0 < at < len(model.heads):
            return
        # a timer that the tune has not claimed at this time belongs to the
        # host, and its bits stay as the host has set them (claims_of)
        claimed = claims_of(one, BUFFERED_WS, plain[1], tune.claim_list is not None)
        wrote = model.follow()
        assert wrote is None, "%s %s" % (name, wrote)
        for e in range(4):
            now = model.heads[at][e]
            pending = one.byte(BUFFERED_WS + equate("WS_FX", plain[1])
                               + e * equate("FX_SIZE", plain[1])
                               + equate("FX_PENDING", plain[1]))
            if tune.effects >> e & 1 and pending and not now["FX_PENDING"] \
                    and now["FX_PF"] == at:
                install(one, plain[1], e, False)
                install(other, buffered[1], e, inside)
            if tune.effects >> e & 1 and not model.select(at, e) & 7 \
                    and (claimed is None or claimed() >> e & 1):
                ctrl, shift = TIMER[e]["ctrl"], TIMER[e]["shift"]
                for m in (one, other):
                    byte = m.mu.mem_read(ctrl, 1)[0]
                    m.mu.mem_write(ctrl, bytes([byte & ~(7 << shift) & 0xFF]))
    filled = 0
    while watch.advance(name):
        filled += 1
    assert filled == BUFFERED_AHEAD and watch.advance(name) == 0, \
        "%s: a ring of %d frames filled with %d" % (name, BUFFERED_AHEAD, filled)
    at, ended = 0, False
    for _ in range(filled):
        ended = frame(at)
        at += 1
    index = bytes(mu.mem_read(BUFFERED_HEAD + 8, 4))
    mu.mem_write(BUFFERED_HEAD + 12, b"\xff")
    assert other.call("play", a0=BUFFERED_WS) == 0 and not other.psg and not other.mfp \
        and bytes(mu.mem_read(BUFFERED_HEAD + 8, 4)) == index, \
        "%s: a play call on the empty ring with busy set wrote %r %r" % (
            name, other.psg[:4], other.mfp[:4])
    mu.mem_write(BUFFERED_HEAD + 12, b"\x00")
    before = watch.empty
    while not ended and at < most:
        ended = frame(at)
        at += 1
        if at % 2 == 0:
            watch.advance(name)
            watch.advance(name)
    assert watch.empty > before, "%s: no play call ran the advance" % name
    if ended:
        assert watch.advance(name) == 0 and other.call("play", a0=BUFFERED_WS) \
            == 0xFFFFFFFF, "%s: a frame past the end of the tune" % name
        read = struct.unpack(">H", mu.mem_read(BUFFERED_HEAD + 8, 2))[0]
        assert bytes(mu.mem_read(BUFFERED_RING + read, 4)) == bytes(4), \
            "%s: the first long of the frame of the end of the tune" % name
    largest = max(largest, watch.largest)
    tune, one, other = buffered_pair(path, work, plain, buffered, 0)
    watch = Advances(other, buffered[1])
    model = TickModel(other, buffered[1], tune)
    models.append(model)
    for at in range(most):
        if frame(at):
            break
    assert watch.empty == at + 1, "%s: the ring in the workspace" % name
    largest = max(largest, watch.largest)
    assert largest <= other.slot <= buffered[1]["FRAME_MAX"], \
        "%s: a slot of %d bytes, past the subtune's %d" % (name, largest, other.slot)
    return largest


def sync_gaps(m, start):
    """The syncs of a voice (SPEC.md 1.12.3) in the timed writes of the last
    call or tick. A sync is five chip writes in a row to a fine register r
    and the coarse register r + 1: (r, 2), (r + 1, 0), (r + 1, 15), and
    then the two values. For each, the result has r, the cycles between the
    writes, and for a sync at a start the cycles from the write of the
    timer's control register to write 1. start tells from the address of an
    instruction whether its write of a control register is that of a start."""
    timed, found = m.timed, []
    for k in range(len(timed) - 4):
        five = [w for _, _, w in timed[k:k + 5]]
        if any(w[0] != "psg" for w in five):
            continue
        r = five[0][1]
        if r not in (0, 2, 4) or [w[1:] for w in five[:3]] != [(r, 2), (r + 1, 0), (r + 1, 15)] \
                or (five[3][1], five[4][1]) != (r, r + 1):
            continue
        gaps = [timed[k + j + 1][0] - timed[k + j][0] for j in range(4)]
        lead = None
        if k and timed[k - 1][2][0] == "mfp" and timed[k - 1][2][1] - MFP in (0x19, 0x1B, 0x1D) \
                and start(timed[k - 1][1]):
            lead = timed[k][0] - timed[k - 1][0]
        found.append((r, lead, gaps))
    return found


class TickModel:
    """Checks the buffered core's model of the ticks of the timers (#473 stage
    3; buffer.S, ymxr_mfol). In this text, a timer change is a row that
    changes the timer of a followed source without a start that resets both
    the timer and the place, which #473 calls a row of pass 3b. The gap is
    a start with bit 6 or bit 5 of the control column clear.

    The records are read at the head of each advance, after the pass of the
    model (ymxr_bmodeled), and kept by the serial number of the frame that
    the advance prepares. From each record comes the select. If the model
    follows a source that plays once, the record also has its period T, the
    row that stops the timer, and the frame of the halt. From these the rig
    calculates the first tick, and the last one, which reads that row and
    stops the timer. Times are in MFP cycles from the play call of frame 0,
    in 1/65,536 of a cycle.

    With the ticks (-ticked), these must match the timers of the rig:

    - The select before each play call is 0 if the timer is stopped, and
      only then.
    - A followed effect has its ticks in the frames in which the model has
      them, and its timer stops at the last tick of the model.

    What the model follows:

    - A start of a source that plays once, as the start sets it. A recut
      without a start on a running timer changes this (refollow).
    - A timer change: a stop, after which the handler and its place stay, a
      row that sets the control column or a count, or the gap. The model
      follows the timer from that row (follow_rows). With the ticks, the
      next tick, the period and the main counter after the row must be
      those of the timer, and the ticks and the halt are checked as for a
      start. Before its first start a timer is stopped at place 0, so the
      gap of a first start is also followed.
    - The source of a timer change plays once. At the gap it can also be a
      square or a source of one row after a source that plays once. On an
      effect with deferred starts it can be every source, and for one that
      loops a recut without a start is also a timer change.
    - For a source that loops only the next tick and the period are
      followed, because its timer does not halt. If a row stops its timer,
      the select in the record is that of the timer.

    A timer change on a timer that the model does not follow pauses the
    checks of the effect until a start of another source.

    Deferred starts (SPEC.md 4.8), with bits 7 and 3 of the control column
    set:

    - If the model has stopped the timer, before the first start of the
      effect or from the frame of the halt on, the start is made at once,
      and is followed as one that is not deferred.
    - On another timer the core can arm it. The checks of the effect then
      pause until a timer change after the switch, which the model follows
      from the anchor.
    - Each switch that an installer makes must be in the frame in which the
      pass of the model makes it. In the head of the frame after the tick,
      the pending byte is then clear, and FX_PF has that frame (#473 stage
      4; buffer.S, ymxr_mpf).

    With the lookup, the core puts recuts in a list and resolves it at a
    later read (#473, decision 18; buffer.S, ymxr_bres). The select of a
    head whose record has such a list is skipped. Each head that a resolve
    leaves is compared with refollow, and with the ticks the select of each
    resolve with the timer before the play call of the frame.

    A start is then also followed only at the first read that sets later
    frames (#473, decision 19). The rig calculates from the period and the
    source what the model must follow, and compares each resolve of a start
    with it. A recut can add recuts to such a start (ymxr_bxsel), and its
    resolve is then checked as one of recuts.

    Each time the code of the frame reads a select before the frame writes
    it, for an effect whose timer is claimed, the select is compared with
    the state of the timer, 0 for a stopped one. If they differ, this is
    the warning of the tools (#473, decision 17), which is reported and is
    not a failure. If a recut reads a select that is not 0, of a start that
    the model has not read, this is left out (ymxr_bxhead), because the
    entry of the recut in the list tests the timer at play.

    It is a failure if the code of the frame reads a select outside a
    resolve while the record has a list of recuts or a start that has not
    been read. This does not apply to the frame of that start. The select
    there is the one that the start has written, which is that of the timer
    at the play call, and a resolve leaves the start to a later read
    (buffer.S, ymxr_bsts)."""

    FIELDS = ("FX_SELECT", "FX_MARK", "FX_SHAPE", "FX_T", "FX_FROM", "FX_FIRST", "FX_FSTOP",
              "FX_FHALT", "FX_FPH", "FX_FPHF", "FX_FSTART", "FX_RLIM")
    LONGS = ("FX_FROM", "FX_FIRST", "FX_FSTOP", "FX_FHALT", "FX_FPH", "FX_FSTART", "FX_RLIM")
    WORDS = ("FX_T", "FX_FPHF")

    def __init__(self, m, symbols, tune):
        self.m, self.tune = m, tune
        self.defers = "FX_PF" in symbols
        # whether the core can read a start later (decision 19)
        self.lazy = "ymxr_bstq" in symbols
        self.fields = self.FIELDS + (("FX_PENDING", "FX_PF", "FX_AR") if self.defers else ()) \
            + ("FX_COUNT",) + (("FX_XN",) if self.lazy else ()) \
            + (("FX_CRUN",) if "FX_CRUN" in symbols else ())
        self.at = {f: equate(f, symbols) for f in self.fields + ("FX_SIZE", "WS_FX", "WS_L",
                                                                 "WS_LF", "WS_EARLY")}
        # the offset and the size of each field, with the offsets from the
        # first field on
        sizes = [(f, self.at[f], 4 if f in self.LONGS + ("FX_PF", "FX_AR") else 2
                  if f in self.WORDS else 1) for f in self.fields]
        low = min(at for _, at, _ in sizes)
        self.layout = (low, max(at + size for _, at, size in sizes) - low,
                       [(f, at - low, at - low + size) for f, at, size in sizes])
        self.heads = []                 # by the serial number of the frame
        self.timers = None              # those of the rig, with ticks
        self.halts = [[] for _ in range(4)]     # the halts in the frame
        self.follows = [None] * 4       # R, T and the first and last tick
        self.place = [0] * 4            # the row that the first tick reads
        self.running = [0] * 4          # the cut that is running
        self.shape = [0] * 4            # the shape of the handler, FX_SHAPE
        self.source = [None] * 4        # the source of the last start
        self.refollows = []             # recuts that change the following
        # With the lookup: the mark of a record with a list of recuts; the
        # resolves as (effect, select), by serial number; for each frame what
        # must be followed after its rows, as (J, halt) or None for each
        # effect; and the next head to compare with it.
        self.recuts = symbols.get("MARK_RECUTS") if "ymxr_bresd" in symbols else None
        self.resolves, self.truth, self.seen = {}, {}, 1
        self.loose = [False] * 4        # whether the checks are paused
        self.once = [False] * 4         # the last source plays once
        self.stop = [False] * 4         # the last start is of source 0
        self.pending = []               # the followed starts, by frame
        self.last = [None] * 4          # the frame of the last start
        self.cut = [0] * 4              # the kept cut (SPEC.md 4.3.2)
        self.followed = self.counted = self.halted = self.selects = 0
        self.gaps = self.later = self.refollowed = self.resolved = 0
        self.deferred = self.performed = 0
        # The timer changes that the model follows, by frame, and the timer
        # after each of them in a run with ticks, by (frame, effect): ("run",
        # the cycles to the next tick, T) or ("stop", the main counter). Then
        # for each effect the place where a row stopped its timer, and whether
        # a row still waits for its head.
        self.rowing, self.after = [], {}
        # each row with only a count that the model leaves out, because the
        # timer already counts with it: (frame, effect, select, count)
        self.again = []
        # before its first start each timer is stopped at place 0 (buffer.S,
        # ymxr_minit)
        self.rest = [0] * 4
        self.idle = [False] * 4
        self.serial = [0] * 4           # the starts and rows of each effect
        self.waiting = [False] * 4
        # Whether the source of the last start loops, which includes copy from
        # frame only on an effect with deferred starts; whether the model
        # counts its place; and whether a deferred start pauses the checks.
        self.repeats = [False] * 4
        self.ring = [False] * 4
        self.armed = [False] * 4
        # on an effect with a deferred start, FX_DEFERS, the model follows
        # every source
        mask = m.word(CODE + symbols["ymxr_k_defer"]) \
            if self.defers and tune.effects & 0x10 else 0
        self.tracks = [bool(mask & 1 << e) for e in range(4)]
        self.frame = None
        self.rowed = self.zero = self.rowed_timed = self.same = 0
        self.performs = [[] for _ in range(4)]  # the switches in the frame
        # the starts that the model reads later, by (effect, s + 1), each as
        # (frame, rows, T, halt, cut, shape), and the record of each resolve
        self.later_starts, self.start_reads = {}, {}
        self.start_halts = {}           # the halt of each, with the same key
        self.read_later = self.ended_unread = 0
        self.suspended = False
        # for each effect, how much later the ticks of the timer are than
        # those of the model, in 1/65,536 of a cycle: 0 if the play calls are
        # L apart (HostModel changes it)
        self.shift = [0] * 4
        self.wait = 0.0                 # cycles a call waits for a tick
        self.reads = 0
        self.wrong = []                 # (frame, effect) of each read of a
                                        # state that is not that of the timer
        # how the code of the frame first uses each select, by serial number:
        # None, "w" for a write, or the select that it reads
        self.first, self.inside = [], False
        # The reads of a select in a record that the model has not resolved,
        # as (frame, effect, offset of the instruction). The routines of the
        # list are left out (buffer.S, ymxr_bfol to ymxr_bstop), because they
        # read the state of the list.
        self.unresolved = []
        lists = (symbols.get("ymxr_bfol", 0), symbols.get("ymxr_brest", 0))
        select = [BUFFERED_WS + self.at["WS_FX"] + e * self.at["FX_SIZE"]
                  + self.at["FX_SELECT"] for e in range(4)]
        mark = self.at["FX_MARK"] - self.at["FX_SELECT"]
        # A recut can read the select of a start that the model has not read
        # (buffer.S, ymxr_bxhead). If this is not 0, the recut goes into the
        # list, and its entry there tests the timer at play, or the list is
        # resolved first. This read is left out, and the next use of the
        # select in the frame counts as the first one.
        head = symbols.get("ymxr_bxhead")
        # What the model itself reads to follow a timer is also left out: for
        # a count alone, a stop, and the resolve of a kept stop (ymxr_mtcount
        # to ymxr_mlate). So is the test whether a count is the same as that
        # in the record (emits.S, ECOUNT), because it does not change a tick
        # of a running timer, and leaves the count of a stopped one.
        follows = range(symbols.get("ymxr_mtcount", 0), symbols.get("ymxr_mtakes", 0))
        alike = {at for label, at in symbols.items() if label.startswith(".alike")}

        def left(mu, address, size, data):
            self.inside = False

        def started(e):
            # a start that the model has not read (FX_XN is XN_START), in its
            # frame: FX_FSTART is s + 1 (select), where s is the frame that is
            # being prepared
            if not self.lazy:
                return False
            r = select[e] - self.at["FX_SELECT"]
            if m.byte(r + self.at["FX_XN"]) != 0xFF:
                return False
            return m.long(r + self.at["FX_FSTART"]) == len(self.first)

        def access(mu, kind, address, size, value, e):
            if not self.inside or self.suspended:
                return
            pc = mu.reg_read(UC_M68K_REG_PC) - CODE
            if pc in follows or pc in alike:
                return
            if self.first[-1][e] is None and not (
                    kind != UC_MEM_WRITE and m.byte(address) & 7 and pc == head):
                self.first[-1][e] = "w" if kind == UC_MEM_WRITE else m.byte(address)
            if kind != UC_MEM_WRITE and self.recuts is not None \
                    and m.byte(select[e] + mark) == self.recuts and not started(e):
                if not lists[0] <= pc < lists[1]:
                    self.unresolved.append((len(self.first) - 1, e, pc))
        m.mu.hook_add(UC_HOOK_CODE, left, begin=CODE + symbols["ymxr_bread"],
                      end=CODE + symbols["ymxr_bread"])
        for e, at in enumerate(select):
            m.mu.hook_add(UC_HOOK_MEM_READ | UC_HOOK_MEM_WRITE, access, user_data=e,
                          begin=at, end=at)
        m.mu.hook_add(UC_HOOK_CODE, self._head, begin=CODE + symbols["ymxr_bmodeled"],
                      end=CODE + symbols["ymxr_bmodeled"])
        if self.recuts is not None:
            m.mu.hook_add(UC_HOOK_CODE, self._resolve, begin=CODE + symbols["ymxr_bresd"],
                          end=CODE + symbols["ymxr_bresd"])
        # The halt of each handler, which is the andi.b that stops the timer,
        # also in bank 1, which a switch installs. The halt of a lookup kind
        # is a bra.w to that for the identity (lookup_ticks.S).
        halts = {CODE + at: int(halt.group(1)) for halt, at in (
            (re.match(r"ymxr_[a-z]+([0-3])b?_halt$", label), at) for label, at in symbols.items())
            if halt and bytes(m.mu.mem_read(CODE + at, 2)) == b"\x02\x38"}
        for at, e in halts.items():
            m.mu.hook_add(UC_HOOK_CODE, self._halt, user_data=e, begin=at, end=at)
        # The resolve of a start that the model reads later, up to its end
        # (_resolve). Its reads of the select are not counted as reads by the
        # code of the frame (#473, decision 19).
        if self.lazy:
            def suspend(mu, address, size, data):
                self.suspended = True
            for label in ("ymxr_bsts", "ymxr_bstl"):
                m.mu.hook_add(UC_HOOK_CODE, suspend, begin=CODE + symbols[label],
                              end=CODE + symbols[label])
            for label in ("ymxr_bstq", "ymxr_bste", "ymxr_bstl"):
                m.mu.hook_add(UC_HOOK_CODE, self._start_read, user_data=label[-1],
                              begin=CODE + symbols[label], end=CODE + symbols[label])
        # The first instruction of each installer, which makes a switch
        # (ticks.S, INSTALL). A link leaves out the installer of an effect
        # without a deferred start (doc/LINKER.md).
        for e in range(4) if self.defers else ():
            if "ymxr_inst%d" % e in symbols:
                at = CODE + symbols["ymxr_inst%d" % e]
                m.mu.hook_add(UC_HOOK_CODE, self._perform, user_data=e, begin=at, end=at)

    def _head(self, mu, address, size, data):
        m, at = self.m, self.at
        records = []
        for e in range(4):
            records.append(self.record(BUFFERED_WS + at["WS_FX"] + e * at["FX_SIZE"]))
        self.heads.append(records)
        self.first.append([None] * 4)
        self.inside = True
        self.L = m.long(BUFFERED_WS + at["WS_L"]) * 65536 + m.word(BUFFERED_WS + at["WS_LF"])
        self.early = m.byte(BUFFERED_WS + at["WS_EARLY"])

    def _resolve(self, mu, address, size, data):
        # the end of a resolve, with the record in a3
        at = self.at
        r = mu.reg_read(UC_M68K_REG_A3)
        e = (r - BUFFERED_WS - at["WS_FX"]) // at["FX_SIZE"]
        self.resolves.setdefault(len(self.heads) - 1, []).append(
            (e, self.m.byte(r + at["FX_SELECT"])))
        self.suspended = False

    def _start_read(self, mu, address, size, kind):
        # The end of the resolve of a start, with the record in a3. The kind
        # is q if the model follows the start, e if the start ends what was
        # followed, and l if the record has a list of recuts of the start,
        # before T is calculated.
        at = self.at
        r = mu.reg_read(UC_M68K_REG_A3)
        e = (r - BUFFERED_WS - at["WS_FX"]) // at["FX_SIZE"]
        record = self.record(r)
        self.start_reads[(e, record["FX_FSTART"])] = (kind, record)

    def record(self, r):
        """The fields of the record of an effect at r, all unsigned. The bytes
        from the first field to the end of the last one are read at once."""
        low, size, fields = self.layout
        data = bytes(self.m.mu.mem_read(r + low, size))
        return {f: int.from_bytes(data[begin:end], "big") for f, begin, end in fields}

    def _halt(self, mu, address, size, e):
        if self.timers is not None:
            self.halts[e].append(self.timers.now)

    def _perform(self, mu, address, size, e):
        if self.timers is not None:
            self.performs[e].append(self.timers.now)

    def row_of(self, f):
        """The row of the tune in frame f, or None after the end of a tune
        that plays once."""
        tune = self.tune
        if f >= tune.R == tune.RR:
            return None
        return tune.rows[f if f < tune.R else tune.RR + (f - tune.R) % (tune.R - tune.RR)]

    def rows(self, f, said):
        """Reads the row of frame f for each effect (read_row), which compares
        some rows with the head of that frame. Then keeps what the record
        in the next head must follow: (J, halt) for each effect, or None if
        it is not followed."""
        assert f < len(self.heads) or self.row_of(f) is None, \
            "frame %d: the rig reads the row before the head" % f
        self.frame = f
        self.read_row(f, said)
        if self.recuts is not None:
            self.truth[f] = [None if self.loose[e] or self.follows[e] is None
                             else (self.follows[e][0],
                                   self.halt_frame(self.follows[e][3], self.last[e]))
                             for e in range(4)]

    def read_row(self, f, said):
        """Reads the row of frame f for each effect: the starts that the model
        follows, and the timer changes with the gap (follow_rows). said is
        not used."""
        tune = self.tune
        row = self.row_of(f)
        if row is None:
            return                      # after the end of the tune
        for e in range(4):
            if not tune.effects & 1 << e:
                continue
            c = EFFECT + 4 * e
            src, ctl, count = row[c + 1], row[c + 2], row[c + 3]
            x = row[tune.cut_at + e] if tune.cut_at is not None else 0
            cut = x & 0x80
            if count and not (src | ctl) & 0x80:
                # a row with only a count that the timer already has (emits.S,
                # ECOUNT) does not change its ticks or what is followed
                record = self.heads[f][e]
                if record["FX_SELECT"] & 7 and record["FX_COUNT"] == count \
                        and not record.get("FX_PENDING"):
                    self.again.append((f, e, record["FX_SELECT"] & 7, count))
                    count = 0
            if cut and src != 0x80:
                # a recut, or the cut column of a start; a stop leaves the
                # kept cut
                self.cut[e] = x & 0x7F
            # whether the model follows the source also in rows without a
            # start
            tracked = self.once[e] or self.repeats[e] and self.tracks[e]
            # a deferred start for which the model has made the switch, and
            # which it follows from the anchor
            resumed = False
            if self.armed[e] and self.loose[e]:
                record = self.heads[f][e]
                resumed = not record["FX_PENDING"] and \
                    record["FX_MARK"] & ~self.MARK_DONE in (self.MARK_SWITCH, self.MARK_LSWITCH)
            ring = self.ring[e] and not self.loose[e]
            if src & 0x80:
                n = src & 0x7F
                followed = resumed or not self.loose[e] and (
                    self.follows[e] is not None or self.rest[e] is not None or self.waiting[e])
                was = self.follows[e]
                # whether the model's timer is stopped at the play call of the
                # row: before the first start, or from the frame of the halt
                # of a followed start on
                stopped = self.last[e] is None or not self.loose[e] and was is not None \
                    and self.halt_frame(was[3], self.last[e], e) <= f
                self.serial[e] += 1
                if not n and tracked and (followed or ring):
                    # a stop of a followed timer is a timer change: the
                    # handler and its place stay
                    self.rowing.append((f, e, self.serial[e], False, was))
                    self.follows[e] = None
                    self.waiting[e] = True
                    self.ring[e] = self.loose[e] = self.armed[e] = False
                    continue
                # a stop of a timer that is not followed leaves the handler of
                # a source that plays once
                self.idle[e] = not n and self.once[e]
                self.last[e] = f
                self.source[e] = n
                source = tune.sources[n] if 0 < n < len(tune.sources) else None
                self.once[e] = source is not None and source[2] == source[1]
                self.repeats[e] = source is not None and not self.once[e] \
                    and (source[3] is not None or self.tracks[e])
                self.stop[e] = source is None
                self.follows[e] = None
                self.rest[e] = None
                self.waiting[e] = False
                self.loose[e] = False
                self.ring[e] = self.armed[e] = False
                # The gap is followed for a source that plays once, on an
                # effect with deferred starts for every other source, and
                # otherwise for a square or a source of one row after a source
                # that plays once.
                small = self.repeats[e] and not tune.counted[n] and source[3] is not None \
                    and len(source[3]) == 1 and source[2] == 0 and source[1] <= 2
                gap = ctl & 0xE0 != 0xE0 and source is not None and (followed or ring) \
                    and (self.once[e] or self.tracks[e] or small and not ring)
                deferred = ctl & 0x88 == 0x88 and self.defers
                if deferred:
                    self.deferred += 1
                if deferred and not (self.once[e] and ctl & 0xE0 == 0xE0 and stopped):
                    # On a running timer the core arms a deferred start, and
                    # the checks of the effect pause. If the model has stopped
                    # the timer, the start is made at once, and is followed as
                    # one that is not deferred.
                    self.loose[e] = self.armed[e] = True
                elif self.once[e] and ctl & 0xE0 == 0xE0 and f + 1 == tune.R == tune.RR:
                    # In the last row of a tune that plays once, the advance
                    # writes the frame of the end without the pass of the
                    # model, and the frames after it do not read a select.
                    self.loose[e] = True
                elif self.once[e] and ctl & 0xE0 == 0xE0:
                    self.pending.append((f, e, n, self.cut[e]))
                elif gap:
                    # the gap, as a timer change
                    self.rowing.append((f, e, self.serial[e], True, was))
                    self.waiting[e] = True
                elif self.once[e]:
                    # the gap on a timer that the model does not follow
                    self.later += 1
                    self.loose[e] = True
                else:
                    # for a source that loops, the model counts the place from
                    # a start that resets the timer and the place
                    self.ring[e] = self.repeats[e] and ctl & 0xE0 == 0xE0
            elif self.once[e] and cut and not ctl & 0x80 and not count and not self.loose[e]:
                # a recut without a start; a stopped timer keeps its cut and
                # its place
                if self.follows[e] is not None:
                    self.refollow(f, e)
            elif self.repeats[e] and self.tracks[e] and cut and not ctl & 0x80 and not count \
                    and (ring or resumed):
                # a recut without a start for a source that loops, which is a
                # timer change
                self.serial[e] += 1
                self.rowing.append((f, e, self.serial[e], None, None))
                self.waiting[e] = True
                self.ring[e] = self.loose[e] = self.armed[e] = False
            elif self.stop[e] and (ctl & 0x80 or count or cut) and not self.loose[e]:
                # After a stop the handler from before it stays. That of a
                # source that loops does not halt the timer, so the select in
                # the record is that of the timer.
                if self.idle[e]:
                    self.later += 1
                    self.loose[e] = True
                else:
                    self.zero += 1
            elif tracked and (ctl & 0x80 or count) and (resumed or not self.loose[e]):
                if self.follows[e] is None and self.rest[e] is None \
                        and not (self.waiting[e] or ring or resumed):
                    # a timer that the model does not follow stays so
                    self.later += 1
                    self.loose[e] = True
                    continue
                # a timer change, which is followed from the next head on
                # (follow)
                self.serial[e] += 1
                self.rowing.append((f, e, self.serial[e], False, self.follows[e]))
                self.follows[e] = None
                self.rest[e] = None
                self.waiting[e] = True
                self.ring[e] = self.loose[e] = self.armed[e] = False
            elif ctl & 0x80 or count:
                self.ring[e] = False    # the model stops following

    def before(self, f, timers):
        """Before the play call of frame f, compares the select of each effect
        in the model with whether the timer of the rig runs, and collects
        the reads of another state by the code of the frame (wrong).
        Returns the text of a failure, or None. After a difference the run
        continues if kept returns true. The frame at the end of a tune that
        plays once, and those after it, do not read a select."""
        if f >= len(self.heads):
            assert f >= self.tune.R == self.tune.RR, "frame %d: no frame prepared" % f
            return None
        head = self.heads[f]
        for frame, e, pc in self.unresolved:
            if frame == f:
                return "frame %d, effect %d: the frame code reads the select at $%X of a" \
                       " record whose recuts or start the model has not resolved" % (f, e, pc)
        for e in range(4):
            if not self.tune.effects & 1 << e or not timers.claimed(e):
                continue
            read = self.first[f][e] if f < len(self.first) else None
            if read not in (None, "w"):
                self.reads += 1
                if bool(read & 7) != bool(timers.mode[e]):
                    self.wrong.append((f, e))
            if self.loose[e] or head[e]["FX_MARK"] == self.recuts:
                continue
            self.selects += 1
            select = head[e]["FX_SELECT"] & 7
            if bool(select) != bool(timers.mode[e]):
                text = "frame %d, effect %d: the model's select %d, and the timer's %d" % (
                    f, e, select, timers.mode[e])
                if not self.kept(f, e, text, timers):
                    return text
        # each resolve in the advance of the frame, except for an effect for
        # which its row starts a source or writes the select
        row = self.row_of(f)
        for e, select in self.resolves.pop(f, []):
            c = EFFECT + 4 * e
            if not self.tune.effects & 1 << e or not timers.claimed(e) or self.loose[e] \
                    or row is not None and (row[c + 1] | row[c + 2]) & 0x80:
                continue
            self.resolved += 1
            if bool(select & 7) != bool(timers.mode[e]):
                text = "frame %d, effect %d: the select %d of a resolve of recuts, and the" \
                    " timer's %d" % (f, e, select & 7, timers.mode[e])
                if not self.kept(f, e, text, timers):
                    return text
        return None

    def play_at(self, f):
        """The play call of frame f in 1/65,536 of a cycle from that of frame
        0, which is f times L. HostModel has it where the host makes it."""
        return f * self.L

    def kept(self, f, e, text, timers):
        """Whether the run continues after a wrong result. In this class it
        does not."""
        return False

    def halt_frame(self, last, base, e=None):
        """The frame of the halt for a last tick at `last`, of a start of
        effect e in frame base: the first frame whose play call comes after
        it."""
        return last // self.L + 1

    def edge(self, f, e=None):
        """The time from which ticks of effect e belong to frame f, which is
        its play call."""
        return self.play_at(f)

    def stop_row(self, n, shape, cut=0):
        """The row that stops the timer of source n on a handler of this shape
        (FX_SHAPE) and with this cut. With a cut from 1 to 127 and a
        counted kind, shape 4 to 10, it is L - F, for the rows from F to L
        (SPEC.md 1.11.4). It is R - 1 if the handler counts the rows, which
        are shapes above 3, with 255 for a square. Otherwise it is the
        first row with the marker, bit 7, in the last column of the source
        (SPEC.md 2.1), or R - 1 if none comes before it."""
        _, R, _, columns = self.tune.sources[n]
        if cut and 4 <= shape <= 10:
            first, last = self.tune.cuts[cut - 1]
            return last - first
        if shape > 3:
            return R - 1
        last = columns[-1]
        return next((r for r in range(R - 1) if last[r] & 0x80), R - 1)

    def follow(self, period=None):
        """Checks the starts that the model follows, once the next frame has
        been prepared, from the head of its advance. The period must be the
        one that the start sets, and in a run with ticks that of the timer
        after the writes of the start, in period. The rig reads from the
        source which row stops the timer (stop_row). With WS_EARLY and
        without a cut, the row of the model must be the same.

        If the select stays on, the halt in the model must be for that row.
        Otherwise the tick for that row must come before the next play
        call. Returns the text of a failure, or None."""
        wrong = self.follow_rows()
        if wrong:
            return wrong
        while self.pending and self.pending[0][0] + 1 < len(self.heads):
            f, e, n, cut = self.pending.pop(0)
            R = self.tune.sources[n][1]
            record = self.heads[f + 1][e]
            if self.lazy and record["FX_MARK"] == self.recuts and record["FX_XN"] == 0xFF:
                wrong = self.start_later(f, e, n, cut, record, period)
                if wrong:
                    return wrong
                continue
            T = record["FX_T"]
            # if the last tick of a source is in its first frame, it halts
            # before the next advance, which clears the mark and the select
            if record["FX_MARK"] != 1 and record["FX_SELECT"] & 7:
                return "frame %d, effect %d: a start the model does not follow, the mark" \
                       " %02X" % (f, e, record["FX_MARK"])
            if period is not None and T != period[e]:
                return "frame %d, effect %d: the model's period %d, and the timer's %d" % (
                    f, e, T, period[e])
            # The model counts in frames (buffer.S, ymxr_mfol). The first tick
            # is T after the play call of the start. The row that stops the
            # timer comes a whole number of periods after it, which the check
            # of the halt compares with the timer. The halt is in the first
            # frame whose play call comes after the tick for that row.
            rows = self.stop_row(n, record["FX_SHAPE"], cut)
            first = f * self.L + T * 65536
            last = first + rows * T * 65536
            halt = self.halt_frame(last, f, e)
            if self.early and not (cut and 4 <= record["FX_SHAPE"] <= 10) \
                    and record["FX_FSTOP"] != rows:
                return "frame %d, effect %d: the model's row %d, and the source's %d" % (
                    f, e, record["FX_FSTOP"], rows)
            if record["FX_MARK"] == 1:
                model = record["FX_FHALT"]
                wrong = model != halt or record["FX_FROM"] != record["FX_FIRST"]
            else:
                model = f + 1
                wrong = model != halt
            if wrong:
                return "frame %d, effect %d: the model's halt in frame %d, and for row %d," \
                       " R %d and T %d the halt in frame %d" % (f, e, model, rows, R, T, halt)
            if self.last[e] == f:
                self.follows[e] = (rows + 1, T * 65536, first, last)
                self.running[e] = cut
                self.shape[e] = record["FX_SHAPE"]
                self.place[e] = self.tune.cuts[cut - 1][0] if cut and \
                    4 <= record["FX_SHAPE"] <= 10 else 0
            self.followed += 1
        for key in sorted(set(self.later_starts) & set(self.start_reads)):
            wrong = self.start_read(key)
            if wrong:
                return wrong
        while self.refollows and self.refollows[0][0] + 1 < len(self.heads):
            f, e = self.refollows.pop(0)
            self.shape[e] = self.heads[f + 1][e]["FX_SHAPE"]
        # each head that a resolve of recuts leaves (FX_MARK 3), compared with
        # what must be followed after the rows before it
        while self.seen < len(self.heads) and self.seen - 1 in self.truth:
            g = self.seen
            truth = self.truth.pop(g - 1)
            for e in range(4):
                record, was = self.heads[g][e], self.heads[g - 1][e]
                if record["FX_MARK"] != 3 or truth[e] is None \
                        or record["FX_FROM"] != record["FX_FIRST"] \
                        or (was["FX_MARK"], was["FX_FHALT"], was["FX_FSTOP"]) \
                        == (3, record["FX_FHALT"], record["FX_FSTOP"]):
                    continue
                J, halt = truth[e]
                if record["FX_FHALT"] != halt or record["FX_FSTOP"] != -J & 0xFFFFFFFF:
                    return "frame %d, effect %d: recuts the model resolves, the halt in frame" \
                           " %d and the row %d, and for %d ticks the halt in frame %d" % (
                               g - 1, e, record["FX_FHALT"], record["FX_FSTOP"], J, halt)
                self.refollowed += 1
            self.seen += 1
        return None

    PRESCALERS = (4, 10, 16, 50, 64, 100, 200)

    # the marks of the core (equates.S): a timer stopped by a row, and a
    # source that has halted
    MARK_STOP, MARK_DONE = 6, 0x10
    # added at a stop whose place and count have not been read by a row
    MARK_LATE = 0x20
    # after a switch, and for a source that loops: from a start, from a row,
    # and after a switch
    MARK_SWITCH, MARK_LOOP, MARK_LROW, MARK_LSWITCH = 4, 8, 9, 10

    # How much the next tick of the model after a row can differ from that of
    # the timer, in 1/65,536 of a cycle. Each select that changes the
    # prescaler of a running timer scales the fraction from before it, by at
    # most 50, and drops the part below 1.
    SCALED = 256

    # for NearModel: whether the calls of odd frames are late
    late = False

    def follow_rows(self):
        """Checks the timer changes (read_row). After the play call of a
        frame, in a run with ticks, the timer of the rig is recorded for
        each of them. Once the next head has been prepared, the record in
        it is compared with this, to 1/65,536 of a cycle. The record
        depends on the row:

        - A running timer has FX_MARK 3, or MARK_LROW for a source that
          loops, for which only the next tick is checked. FX_FSTOP is -J,
          and FX_T is T. The next tick comes FX_FPH and FX_FPHF plus T
          after the play call of the row, which is at f times L. The halt
          is in the frame after its last tick. If it halts in this frame,
          the mark is 3 with MARK_DONE, and the select is 0.
        - A recut without a start for a source that loops has gap None. It
          is one of these, or it leaves the mark of a source that loops if
          there is no row for the model to read.
        - A row that resets the timer and the place of a source that loops
          has MARK_LOOP. Its first tick comes T after the play call, with T
          from FX_SELECT and FX_COUNT.
        - A timer that the row stops has MARK_STOP, with the main counter
          in FX_FPH and the place in FX_FHALT. For a stop that no row has
          read, MARK_LATE is added to the mark, and FX_FHALT is the frame
          of the stop.
        - If the timer halted before the row and the row leaves it stopped,
          the mark has MARK_DONE, with the halt in that frame or before.
          What the rig follows stays as it was.
        - With FX_MARK 0 the model stops following.

        After this the rig follows what the record has: each tick and the
        halt are compared with the timer (check). A recut needs the row
        that the first tick reads (refollow). For shapes 4 to 10 this is
        the row that stops the timer, minus J, plus 1. For the others it is
        the complement of FX_RLIM.

        At a late call, and for a timer whose ticks come after those of the
        model, the difference between the two next ticks is the shift of
        the timer from this row on. The main counter of a stopped timer is
        then not checked. Returns the text of a failure, or None."""
        t = self.timers
        again, self.again = self.again, []
        for f, e, select, count in again:
            if f != self.frame or t is None or not t.mode[e]:
                continue
            now = t.pending[e] if t.pending[e] is not None else t.count[e]
            if t.mode[e] & 7 != select or now != count:
                return "frame %d, effect %d: a count the model reads as the timer's, the select" \
                       " %d and the count %d, and the timer's %d and %d" % (
                           f, e, select, count, t.mode[e] & 7, now)
            self.same += 1
        for f, e, _, _, _ in self.rowing:
            if f == self.frame and (f, e) not in self.after and t is not None \
                    and (self.late or self.play_at(f) == f * self.L):
                if t.mode[e]:
                    count = t.pending[e] if t.pending[e] is not None else t.count[e]
                    self.after[(f, e)] = ("run", t.phase[e] - t.now + self.wait,
                                          PRESCALER[t.mode[e] & 7] * count)
                else:
                    self.after[(f, e)] = ("stop", t.counter(e))
        while self.rowing and self.rowing[0][0] + 1 < len(self.heads):
            f, e, serial, gap, was = self.rowing.pop(0)
            record = self.heads[f + 1][e]
            after = self.after.pop((f, e), None)
            mark = record["FX_MARK"]
            on = serial == self.serial[e]
            moved = self.shift[e] != 0 or self.play_at(f) != f * self.L
            if mark & self.MARK_DONE and (record["FX_FHALT"] <= f
                                          or mark == self.MARK_DONE + 1):
                # The timer halted before the row, and the row leaves it
                # stopped, so what is followed stays as it was. FX_FHALT is
                # not written if the halt came in the frame after the start
                # (buffer.S, ymxr_mone). A row that reads a running timer
                # makes the mark 3.
                if after is not None and after[0] != "stop":
                    return "frame %d, effect %d: a row of pass 3b the model leaves halted," \
                           " and the timer's %r" % (f, e, after)
                if on:
                    self.waiting[e] = False
                    self.follows[e] = was
                self.rowed += 1
                continue
            if mark & self.MARK_LATE:
                # A stop that the model has not read has the frame of the
                # stop, or that of an earlier one if the timer has been
                # stopped since (rest). A later row that reads it is compared
                # with the timer.
                halt = record["FX_FHALT"]
                if after is not None and after[0] != "stop" \
                        or halt != f and halt != self.rest[e] or record["FX_SELECT"] & 7:
                    return "frame %d, effect %d: a stop the model keeps from frame %d with the" \
                           " select %d, and the timer's %r" % (
                               f, e, halt, record["FX_SELECT"] & 7, after)
                if on:
                    self.waiting[e] = False
                    self.rest[e] = halt
                self.rowed += 1
                continue
            if gap is None and mark in (self.MARK_LOOP, self.MARK_LROW, self.MARK_LSWITCH) \
                    and (mark != self.MARK_LROW or record["FX_FSTART"] != f + 1):
                # a recut that leaves the handler and the place
                if on:
                    self.waiting[e] = False
                    self.ring[e] = True
                continue
            if gap and mark:
                self.gaps += 1
                self.rowed -= 1
            if on:
                self.waiting[e] = False
            if mark == 0:
                if on:
                    self.later += 1
                    self.loose[e] = True
                continue
            if mark == self.MARK_STOP:
                # FX_FPH is 0 for a count that no row has written (ymxr_minit)
                if after is not None and (after[0] != "stop" or record["FX_FPH"] and not moved
                                          and after[1] != record["FX_FPH"]):
                    return "frame %d, effect %d: a row the model stops, the main counter %d," \
                           " and the timer's %r" % (f, e, record["FX_FPH"], after)
                if on:
                    self.rest[e] = record["FX_FHALT"]
                self.rowed += 1
                continue
            # a row that resets the timer and the place of a source that loops
            # is followed as a start, with MARK_LOOP from the row on
            restarted = mark == self.MARK_LOOP and record["FX_FSTART"] == f + 1
            looped = restarted or mark == self.MARK_LROW and record["FX_FSTART"] == f + 1
            if not looped and (mark not in (3, 3 | self.MARK_DONE) or mark != 3 and (
                    record["FX_SELECT"] & 7 or record["FX_FHALT"] > f + 1)):
                return "frame %d, effect %d: a row of pass 3b, and the mark %02X and the" \
                       " select %d" % (f, e, mark, record["FX_SELECT"] & 7)
            J = -record["FX_FSTOP"] & 0xFFFFFFFF
            T = record["FX_T"]
            O = (record["FX_FPH"] ^ 0x80000000) - 0x80000000
            first = f * self.L + (O + T) * 65536 + record["FX_FPHF"]
            if restarted:
                T = PRESCALER[record["FX_SELECT"] & 7] * (record["FX_COUNT"] or 256)
                first = f * self.L + T * 65536
            last = first + (J - 1) * T * 65536
            if moved and on and after is not None and after[0] == "run":
                shift = self.play_at(f) + int(round(after[1] * 65536)) - first
                if not self.late and abs(shift - self.shift[e]) > SLACK * 65536:
                    return "frame %d, effect %d: a row of pass 3b, the timer's ticks %.4f" \
                           " cycles past the model's, and %.4f by the calls" % (
                               f, e, shift / 65536.0, self.shift[e] / 65536.0)
                self.shift[e] = shift
            halt = self.halt_frame(last, f, e)
            if after is not None:
                if after[0] != "run" or after[2] != T or not moved \
                        and abs(int(round(after[1] * 65536)) - (first - f * self.L)) \
                        > self.SCALED:
                    return "frame %d, effect %d: a row of pass 3b, the model's next tick" \
                           " %.4f and T %d, and the timer's %r" % (
                               f, e, (first - f * self.L) / 65536.0, T, after)
                self.rowed_timed += 1
            if looped:
                # for a source that loops only the next tick
                self.rowed += 1
                if on:
                    self.ring[e] = True
                continue
            if record["FX_FHALT"] != halt and not (mark != 3 and halt <= f + 1):
                return "frame %d, effect %d: a row of pass 3b, the model's halt in frame %d," \
                       " and for J %d and T %d the halt in frame %d" % (
                           f, e, record["FX_FHALT"], J, T, halt)
            self.rowed += 1
            if on:
                crun = record.get("FX_CRUN", 0)
                shape = record["FX_SHAPE"]
                n = self.source[e]
                cut = crun if crun and 4 <= shape <= 10 else 0
                F = self.tune.cuts[cut - 1][0] if cut else 0
                self.follows[e] = (J, T * 65536, first, last)
                self.running[e] = crun
                self.shape[e] = shape
                self.place[e] = F + self.stop_row(n, shape, cut) - J + 1 \
                    if 4 <= shape <= 10 else record["FX_RLIM"] ^ 0xFFFFFFFF
        return None

    def start_later(self, f, e, n, cut, record, period):
        """Handles a start in frame f that the model reads later (#473,
        decision 19). What it must follow is calculated as in follow. T is
        the period of the timer in a run with ticks, and otherwise the
        prescaler times the count in the record. The result is kept to
        compare with the record of the resolve (start_read). Returns the
        text of a failure, or None."""
        select, count = record["FX_SELECT"] & 7, record["FX_COUNT"] or 256
        T = period[e] if period is not None else \
            self.PRESCALERS[select - 1] * count if select else 0
        rows = self.stop_row(n, record["FX_SHAPE"], cut)
        first = f * self.L + T * 65536
        last = first + rows * T * 65536
        halt = self.halt_frame(last, f, e)
        if self.last[e] == f:
            self.follows[e] = (rows + 1, T * 65536, first, last)
            self.running[e] = cut
            self.shape[e] = record["FX_SHAPE"]
            self.place[e] = self.tune.cuts[cut - 1][0] if cut and \
                4 <= record["FX_SHAPE"] <= 10 else 0
        for key in sorted(k for k in self.later_starts if k[0] == e):
            if key in self.start_reads:
                wrong = self.start_read(key)
                if wrong:
                    return wrong
            else:
                # this start ends it before it was read
                del self.later_starts[key]
                self.ended_unread += 1
        self.later_starts[(e, f + 1)] = (f, rows, T, halt, cut, record["FX_SHAPE"])
        self.start_halts[(e, f + 1)] = halt
        self.followed += 1
        self.read_later += 1
        return None

    def select(self, f, e):
        """The select of effect e in the head of frame f. For a start that the
        model reads later (#473, decision 19), it is 0 from the halt that
        start_later has calculated, which a recut can change (refollow).
        FX_FSTART in the head is s + 1, where s is the frame of the start
        (emits.S, ETAKES). It stays so if the record gets a list of recuts
        (buffer.S, ymxr_bxsel)."""
        record = self.heads[f][e]
        if self.lazy and record["FX_MARK"] == self.recuts:
            halt = self.start_halts.get((e, record["FX_FSTART"]))
            if halt is not None and f >= halt:
                return 0
        return record["FX_SELECT"]

    def start_read(self, key):
        """Compares the resolve of a start that the model reads later with
        what start_later has calculated: the period, the row that stops the
        timer if WS_EARLY is set, and the halt. If the resolve ends what is
        followed, the halt must be in the frame after the start. Returns
        the text of a failure, or None."""
        f, rows, T, halt, cut, shape = self.later_starts.pop(key)
        kind, record = self.start_reads.pop(key)
        e = key[0]
        if self.loose[e] and self.last[e] == f:
            return None                 # a row that the model does not follow
        if kind == "l":
            return None                 # checked as a resolve of recuts
        if kind == "e":
            if record["FX_MARK"] not in (0, 1 | self.MARK_DONE) or T and halt != f + 1:
                return "frame %d, effect %d: a resolve that ends the following, the mark" \
                       " %02X, and for row %d and T %d the halt in frame %d" % (
                           f, e, record["FX_MARK"], rows, T, halt)
            return None
        if record["FX_T"] != T:
            return "frame %d, effect %d: the resolve's period %d, and the timer's %d" % (
                f, e, record["FX_T"], T)
        if self.early and not (cut and 4 <= shape <= 10) and record["FX_FSTOP"] != rows:
            return "frame %d, effect %d: the resolve's row %d, and the source's %d" % (
                f, e, record["FX_FSTOP"], rows)
        if record["FX_FHALT"] != halt or record["FX_FROM"] != record["FX_FIRST"]:
            return "frame %d, effect %d: the resolve's halt in frame %d, and for row %d and T" \
                   " %d the halt in frame %d" % (f, e, record["FX_FHALT"], rows, T, halt)
        return None

    def refollow(self, f, e):
        """Handles a row of frame f that only recuts effect e, whose source
        the model follows (#473, rule 2 of stage 2c; buffer.S, ymxr_bfol).
        What is followed does not change in two cases:

        - The last tick of the model comes before the play call of the
          frame, at f times L, so the timer is stopped.
        - The recut leaves the handler running: from cut 0 to cut 0, on the
          handler for one row, and on that for a square with cut 0 or a cut
          to its two rows.

        Otherwise, k is the number of ticks before the play call, and p is
        the row that the next tick reads, which is the row of the first
        tick plus k. The new cut has the rows from F to L, or 0 to R - 1
        for cut 0. J is then k + L - p + 1 ticks if p is from F to L, and k
        + L - F + 1 otherwise. The record in the next head is compared with
        this (follow)."""
        R, T, first, last = self.follows[e]
        play = f * self.L
        cut = self.cut[e]
        kept = not (cut or self.running[e]) or self.shape[e] == 1 or self.shape[e] == 0xFF \
            and (not cut or tuple(self.tune.cuts[cut - 1]) == (0, 1))
        if kept:
            self.running[e] = cut
        if last < play or kept:
            return
        k = 0 if first >= play else (play - first - 1) // T + 1
        p = self.place[e] + k
        F, L = self.tune.cuts[cut - 1] if cut else (0, self.tune.sources[self.source[e]][1] - 1)
        J = k + L - (p if F <= p <= L else F) + 1
        self.place[e] = L - J + 1
        self.running[e] = cut
        last = first + (J - 1) * T
        self.follows[e] = (J, T, first, last)
        self.refollows.append((f, e))
        if (e, self.last[e] + 1) in self.start_halts:
            self.start_halts[(e, self.last[e] + 1)] = self.halt_frame(last, self.last[e], e)

    def check(self, f, fired):
        """After frame f has been played with its ticks, compares the ticks of
        each followed effect in the frame and its halt with those of the
        model. fired has the number of ticks for each effect. Returns the
        text of a failure, or None.

        A frame lasts from its play call to the next one (play_at), which
        is L, as the header has it (#473, decision 11). Its ticks for an
        effect begin at the edge. The ticks of a timer are those of the
        model plus its shift, and a halt must be the same to 1/65,536 of a
        cycle.

        A switch that a tick makes must be in the frame in which the model
        has it: in the next head the pending byte is 0, with the switch in
        the frame after. If the model has left the start pending ($FE), it
        does not predict the switch (buffer.S, ymxr_mpf)."""
        slack = self.SCALED

        def same(stops, lasts):
            return len(stops) == len(lasts) and all(
                abs(stop - last) <= slack for stop, last in zip(stops, lasts))
        for e in range(4):
            begin, end = self.edge(f, e), self.edge(f + 1, e)
            halts, self.halts[e] = self.halts[e], []
            performs, self.performs[e] = self.performs[e], []
            if performs and f + 1 < len(self.heads) \
                    and self.heads[f + 1][e]["FX_PENDING"] != 0xFE:
                now = self.heads[f + 1][e]
                if now["FX_PENDING"] or now["FX_PF"] != f + 1:
                    return "frame %d, effect %d: a switch, and in the next frame's head the" \
                           " model's pending byte %02X and switch in frame %d" % (
                               f, e, now["FX_PENDING"], now["FX_PF"])
                self.performed += len(performs)
            if self.loose[e] or self.waiting[e]:
                continue
            if self.follows[e] is None:
                if halts:
                    return "frame %d, effect %d: a halt the model does not follow" % (f, e)
                continue
            R, T, first, last = self.follows[e]
            last += self.shift[e]
            due = sum(1 for k in range(R) if begin <= first + k * T + self.shift[e] < end)
            self.counted += fired[e]
            if due != fired[e]:
                return "frame %d, effect %d: %d ticks, and the model's %d" % (
                    f, e, fired[e], due)
            stops = [begin + int(round(now * 65536)) for now in halts]
            if not same(stops, [last] if begin <= last < end else []):
                return "frame %d, effect %d: the timer stopped at %r, and the model's last" \
                       " tick is %r" % (f, e, [x / 65536.0 for x in stops], last / 65536.0)
            self.halted += len(stops)
        return None

    @staticmethod
    def summary(models, ticked=True):
        """The counts of the models of all runs, for the last line."""
        n = [sum(getattr(one, k) for one in models)
             for k in ("followed", "refollowed", "counted", "halted", "selects", "resolved")]
        b = [sum(getattr(one, k) for one in models)
             for k in ("rowed", "rowed_timed", "zero", "gaps", "later")]
        u = [sum(one.reads for one in models), sum(len(one.wrong) for one in models)]
        d = [sum(one.deferred for one in models), sum(one.performed for one in models)]
        later = "" if not d[0] else (
            "; %d deferred starts, %d switches in the model's frame" % tuple(d) if ticked
            else "; %d deferred starts" % d[0])
        r = [sum(one.read_later for one in models), sum(one.ended_unread for one in models)]
        if r[0]:
            later += "; the model reads %d of the starts at a later read (#473, decision" \
                " 19), and %d of them end unread" % tuple(r)
        rows = "it follows %d rows that change such a timer without a start and %d starts of" \
            " the gap (pass 3b)%s, and the select of %d rows of source 0 is the timer's; %d" \
            " starts and rows change a timer the model does not follow" % (
                b[0], b[3], ", %d of them against the timer's next tick" % b[1] if ticked
                else "", b[2], b[4])
        same = sum(one.same for one in models)
        if same:
            rows += ", and %d counts alone are the count their timer reloads" % same
        if not ticked:
            return ("the model of the ticks follows %d starts of a source that plays once as"
                    " the starts set it and refollows %d resolves of recuts; %s%s" % (
                        n[0], n[1], rows, later))
        return ("the model of the ticks follows %d starts of a source that plays once and"
                " refollows %d resolves of recuts, %d of their ticks and %d halts as the timers"
                " fire them, %d selects and %d selects of a resolve against the timers; %s;"
                " %d reads of a select by the frame code, %d of them of another state than the"
                " timer's, the warning of the tools%s" % tuple(n + [rows] + u + [later]))


def stub_timer(rate):
    """The timer that the program stub sets for a rate (BINARIES.md 4.10): the
    prescaler as its value in the control register, the count from 1 to
    256, and the number of ticks a second. This number is a multiple of the
    rate up to 400, or the rate itself if that is higher. Of all these
    timers it is the one for which the MFP clocks in a second are nearest
    to 2,457,600. If several are equally near, it is the one with the
    fewest ticks, then with the lowest prescaler value, and then with the
    lowest count."""
    _, ticks, nibble, count = min(
        (abs(count * PRESCALER[nibble] * ticks - MFP_CLOCK), ticks, nibble, count)
        for ticks in range(rate, max(rate, 400) + 1, rate)
        for nibble in range(1, 8)
        for count in range(1, 257))
    return nibble, count, ticks


class HostC:
    """The play calls of the program stub from Timer C (-hostc; BINARIES.md
    4.8, 68k/YMXR_prg.S, timer_c). The timer is that of stub_timer, or with
    -hostc200 the clock of the operating system for every rate.

    Timer C ticks every P cycles, which is the divisor of the prescaler
    times the count. Each tick adds the rate to an accumulator, a word that
    begins at 0. If the sum is at least ticks, the handler subtracts ticks
    and makes a play call, and repeats this while at least ticks is left. A
    play call lasts 0 cycles here, so a tick within a call, which the busy
    flag would defer, does not occur."""

    def __init__(self, rate, clock=None):
        self.rate = rate
        self.nibble, self.count, self.ticks = clock or stub_timer(rate)
        self.P = PRESCALER[self.nibble] * self.count
        self.calls, self.tick, self.acc = [], 0, 0

    def at(self, f):
        """The play call of frame f, in 1/65,536 of a cycle from that of frame
        0."""
        while len(self.calls) <= f:
            self.tick += 1
            self.acc = (self.acc + self.rate) & 0xFFFF
            if self.acc < self.ticks:
                continue
            while True:
                self.acc = (self.acc - self.ticks) & 0xFFFF
                self.calls.append(self.tick)
                if self.acc < self.ticks:
                    break
        return (self.calls[f] - self.calls[0]) * self.P * 65536


class HostModel(TickModel):
    """A TickModel for -hostc, with the play calls at the times of calls, a
    HostC. The ticks of a timer are later than those of the model by its
    shift: the time of the play call of its last start, less that frame
    times L (started).

    A wrong result is added to failures, and the run continues (kept). It
    has the halts of the model and of the timer in cycles from the play
    call, which are negative before it. That of the model is from f times
    L, if it follows a source that plays once. That of the timer is from
    the call of the host, and check adds it if the halt is still to come.
    nearest has the halt nearest to a play call, and that of the model
    nearest to f times L, each as (cycles, frame, effect)."""

    def __init__(self, m, symbols, tune, calls):
        TickModel.__init__(self, m, symbols, tune)
        self.calls = calls
        self.restarts = [0] * 4
        self.stopped = [None] * 4       # the time of the timer's last halt
        self.answers = [[] for _ in range(4)]   # the halt is to come
        self.failures = []
        self.nearest = [None, None]

    def play_at(self, f):
        return self.calls.at(f)

    def started(self, f):
        """After the play call of frame f, sets the shift of each timer that
        the call has started: the time of the call minus f times L."""
        for e in range(4):
            if self.timers.restarts[e] != self.restarts[e]:
                self.shift[e] = self.play_at(f) - f * self.L
        self.restarts = list(self.timers.restarts)

    def kept(self, f, e, text, timers):
        model = None if self.follows[e] is None else self.follows[e][3]
        one = {"frame": f, "effect": e, "text": text, "real": None,
               "model": None if model is None else (model - f * self.L) / 65536.0}
        if timers.mode[e]:
            self.answers[e].append(one)
        elif self.stopped[e] is not None:
            one["real"] = (self.stopped[e] - self.play_at(f)) / 65536.0
        self.failures.append(one)
        return True

    def check(self, f, fired):
        begin, end = self.play_at(f), self.play_at(f + 1)
        for e in range(4):
            for stop in [begin + int(round(now * 65536)) for now in self.halts[e]]:
                for one in self.answers[e]:
                    one["real"] = (stop - self.play_at(one["frame"])) / 65536.0
                self.answers[e] = []
                self.stopped[e] = stop
                h = (stop - self.shift[e]) % self.L
                for k, near in enumerate((min(stop - begin, end - stop), min(h, self.L - h))):
                    if self.nearest[k] is None or near < self.nearest[k][0] * 65536:
                        self.nearest[k] = (near / 65536.0, f, e)
        return TickModel.check(self, f, fired)


# By how many cycles the tick of the model may differ from that of the timer
# with -near if a row and a tick come together (NearModel.slip). A change of
# the prescaler without a reset loses less than one count of each prescaler.
SLACK = 6


class NearModel(TickModel):
    """A TickModel for -near (#473, decisions 1 and 28). It differs in three
    ways:

    - If a halt comes within G of the play call of a frame, the model of
      the core counts it as before that call (rule).
    - The ticks of an effect belong to a frame from after the last tick of
      that effect in its call (edge).
    - The ticks of some timers are later than those of the model, by their
      shift: a timer that the writes of a frame start at a late call
      (started), one whose prescaler is changed by a start that is made at
      play (at_play), one that a row changes at a late call or after one
      (follow_rows), and one for which the call makes the switch before its
      tick (near_runs). A change of the prescaler scales the shift
      (scaled).

    For a start with a shift, past_band counts each near halt that comes
    more than G after the play call of its frame. outside has each halt
    that is not in the frame of the core, or for a near one within G after
    its call."""

    def __init__(self, m, symbols, tune, G, late):
        TickModel.__init__(self, m, symbols, tune)
        self.G = G * 65536
        self.late = late                # odd frames are G / 2 late
        self.calm = set()               # the frames whose call is on time
        self.ends = {}                  # by frame and effect, the call,
                                        # or after the last tick within it
        self.clock = 0                  # the call the timers count from
        self.times = [[] for _ in range(4)]     # the halts since the last check
        self.late_halts = 0
        self.past_band = 0              # near halts more than G after the call
        self.at_plays = 0               # the halts of starts made at play
        self.outside = []               # (frame, effect, shift in cycles, halt's frame)
        self.ticked = {}                # by effect, cycles from the last tick
                                        # to the next play call
        self.slipped = []               # (frame, effect)

    def play_at(self, f):
        if self.late and f % 2 and f not in self.calm:
            return f * self.L + self.G // 2
        return f * self.L

    def lateness(self, f):
        """How many cycles after f times L the play call of frame f comes."""
        return (self.play_at(f) - f * self.L) / 65536.0

    def slip(self, f, at):
        """Finds the rows of frame f that come on the other side of a tick
        than in the model. `at` is the time of the play call on the timers.
        Such a row writes a column of effect e, and a tick of e comes
        before the call where the model has it after, or the other way
        round. The ticks of the model are those of the timer less its
        shift, compared with f times L. SLACK is the fraction that is lost
        at a change of the prescaler.

        From such a row on, the model counts one tick more or one fewer
        than the timer. Its next event for e is therefore one tick away,
        until a start in a frame resets the timer and the place."""
        row, ticked, t = self.row_of(f), self.ticked, self.timers
        self.ticked = {}
        for e in range(4) if row is not None else ():
            c = EFFECT + 4 * e
            if not any(row[c:c + 4]) and not (self.tune.cut_at is not None
                                              and row[self.tune.cut_at + e]):
                continue
            if row[c + 1] > 0x80 and row[c + 2] & 0xE8 == 0xE0:
                self.slipped = [x for x in self.slipped if x[1] != e]
                continue
            past = self.lateness(f) + at - self.shift[e] / 65536.0
            if past > 0 and ticked.get(e, past + SLACK) < past + SLACK \
                    or past < 0 and t.live(e) and t.phase[e] - at < SLACK - past:
                self.slipped.append((f, e))

    def edge(self, f, e=None):
        return self.play_at(f) + self.ends.get(f, {}).get(e, 0)

    def rule(self, t, base):
        """The frame for an event at time t, of a start in frame base, and
        whether the event is near the play call of that frame (buffer.S,
        ymxr_mnear)."""
        k = t // self.L
        if k >= base + 1 and t - k * self.L <= self.G:
            return k, True
        if (k + 1) * self.L - t <= self.G:
            return k + 1, True
        return k + 1, False

    def halt_frame(self, last, base, e=None):
        h, near = self.rule(last, base)
        if e is not None and self.shift[e]:
            self.late_halt(last, base, e, self.shift[e], h, near)
        return h

    def late_halt(self, last, base, e, shift, h, near):
        """Counts the halt at `last` of a start of effect e in frame base,
        whose ticks come `shift` after those of the model, which has the
        halt in frame h. It is added to past_band and to outside if it
        belongs there."""
        self.late_halts += 1
        t = last + shift
        self.past_band += near and t > self.play_at(h) + self.G
        if not self.play_at(h - 1) <= t <= self.play_at(h) + (self.G if near else -1):
            self.outside.append((base, e, shift / 65536.0, h))

    def at_play(self, f, e, was, restarts):
        """Checks a deferred start of effect e that the call of frame f makes
        at play (buffer.S, ymxr_ptailn). was is the field of the timer in
        the control register before the call, and restarts how often the
        timer had been started. If the source plays once, the halt of the
        model in the next head is compared with that for a call at f times
        L after frame 0.

        The first tick comes a period after that call if the start resets
        the timer. Otherwise it comes after the rest of the running period,
        counted with the prescaler of the start. Then come the rows from
        FX_AR to the one that stops the timer. A later call starts the
        timer later, or leaves another rest to count with the new
        prescaler. The halt is then that of a late start (late_halt).
        Returns the text of a failure, or None."""
        if f + 1 >= len(self.heads) or not self.once[e]:
            return None
        t, record = self.timers, self.heads[f + 1][e]
        if not t.mode[e] or record["FX_PENDING"] or record["FX_PF"] != f + 1:
            return None
        n, T = self.source[e], record["FX_T"]
        late = self.lateness(f)
        next_tick = t.phase[e] - t.now
        if t.restarts[e] != restarts:
            first = T
        else:
            scale = PRESCALER[t.mode[e] & 7] / PRESCALER[was & 7]
            whole = PRESCALER[was & 7] * t.count[e]
            rest = next_tick / scale + late
            first = (rest - whole if rest > whole else rest) * scale
        shape, cut = record["FX_SHAPE"], record.get("FX_CRUN", 0)
        F = self.tune.cuts[cut - 1][0] if cut and 4 <= shape <= 10 else 0
        rows = F + self.stop_row(n, shape, cut) - record["FX_AR"]
        last = f * self.L + int(round((first + rows * T) * 65536))
        # the core has the times of the tick and of the rest in whole cycles
        frames = {self.rule(last + off * 65536, f)[0] for off in (-2, 0, 2)}
        if record["FX_FHALT"] not in frames:
            return "frame %d, effect %d: a start made at play, the model's halt in frame %d," \
                   " and for a first tick at %.1f, %d rows past it and T %d the halt in frame" \
                   " %d" % (f, e, record["FX_FHALT"], first, rows, T, self.rule(last, f)[0])
        self.at_plays += 1
        shift = int(round((late + next_tick - first) * 65536))
        if shift:
            h, near = self.rule(last, f)
            self.late_halt(last, f, e, shift, h, near)
        return None

    def started(self, f, wait, restarts):
        """Sets the shift of each timer that the writes of frame f have
        started. wait is how many cycles after its play call they come,
        because of a tick that was pending at the call. restarts has the
        counts of starts before them."""
        for e in range(4):
            if self.timers.restarts[e] != restarts[e]:
                self.shift[e] = self.play_at(f) + int(round(wait * 65536)) - f * self.L

    def scaled(self, f, modes, started):
        """Changes the shift of each timer whose prescaler the writes of frame
        f change without starting it. modes has the fields of the control
        registers before them. The cycles to the next tick change by the
        ratio R of the prescalers. For the timer this is from the call on,
        and in the model from f times L. For a call that is W late, a shift
        S therefore becomes W - W R + S R."""
        for e in range(4):
            was, now = modes[e] & 7, self.timers.mode[e] & 7
            if was and now and was != now and not started[e]:
                ratio = PRESCALER[now] / PRESCALER[was]
                late = self.play_at(f) + self.wait * 65536 - f * self.L
                self.shift[e] = int(round(late - late * ratio + self.shift[e] * ratio))

    def _halt(self, mu, address, size, e):
        if self.timers is not None:
            self.times[e].append(self.clock + int(round(self.timers.now * 65536)))

    def check(self, f, fired):
        for e in range(4):
            begin = self.edge(f, e)
            self.halts[e] = [(t - begin) / 65536.0 for t in self.times[e]]
            self.times[e] = []
        return TickModel.check(self, f, fired)


def host_report(model, frames, every):
    """The lines for a run of -ticked with -hostc: the timer for the play
    calls, the number of ticks from one call to the next, how far the calls
    are from f times L over `frames` frames, and the halts nearest to a
    play call, in cycles. Then come the failures of the model. For the run
    with an advance in every frame these are the first 8, and for the one
    with two advances in every second frame only their number."""
    host, L = model.calls, model.L
    off = [(host.at(f) - f * L) / 65536.0 for f in range(frames + 1)]
    gaps = sorted(set(host.calls[f + 1] - host.calls[f] for f in range(frames)))
    lines = ["the advance every %d frames, Timer C at %d Hz, $%X and %d, a play call %s ticks"
             " of %d cycles apart, %.1f to %.1f cycles from f times L over %d frames; %d"
             " failures of the model" % (every, host.ticks, host.nibble, host.count % 256,
                                         " or ".join(map(str, gaps)), host.P, min(off),
                                         max(off), frames + 1, len(model.failures))]
    if model.nearest[0] is not None:
        lines[0] += "; the halt nearest a play call %.1f cycles from it (frame %d, effect %d)," \
            " the model's %.1f from f times L (frame %d, effect %d)" % (
                model.nearest[0] + model.nearest[1])
    for one in model.failures[:8] if every == 1 else []:
        said = one["text"]
        if one.get("model") is not None:
            said += "; the model's halt %+.1f cycles from f times L" % one["model"]
        if one.get("real") is not None:
            said += ", the timer's %+.1f from the play call" % one["real"]
        lines.append(said)
    return lines


# The paths of a tick at the end of a pass on a buffered core with the
# deferred start (-passcost), each with the label of an instruction on it:
#
# - "halt": the halt of the general handler, which continues in the tail
# - "start": the installer clears the count at a deferred start (INSTALL)
# - "one": the write of a source with one row, which also continues in the
#   tail
# - "tail": the end to which all other paths branch (68k/player/ticks.S,
#   PASSEND)
# - "square": the handler for row 1 of a square, which ends a pass
# - "copy": the add for copy from frame
#
# The path of a tick is the first of these, in this order, whose label it
# runs.
PASS_PATHS = (("halt", r"ymxr_tick\d+b?_halt$"), ("start", r"ymxr_inst\d+_zero$"),
              ("one", r"ymxr_one\d+b?_sel$"), ("tail", r"ymxr_tick\d+b?_padd$"),
              ("square", r"ymxr_sq\d+b?_other$"), ("copy", r"ymxr_cx\d+_pass$"))


def pass_paths(m):
    """Adds hooks to machine m that put each path of PASS_PATHS in m.paths
    when its instruction runs."""
    m.paths = []
    for name, at in m.symbols.items():
        for path, pattern in PASS_PATHS:
            if re.match(pattern, name):
                def hit(mu, address, size, data, path=path):
                    m.paths.append(path)
                m.mu.hook_add(UC_HOOK_CODE, hit, begin=CODE + at, end=CODE + at)
    m.mu.ctl_flush_tb()


def pass_path(paths):
    """The path that a tick has run, which is the first one of PASS_PATHS that
    is in paths, or "within" for a tick within a pass."""
    return next((path for path, _ in PASS_PATHS if path in paths), "within")


# In a tune with cuts, the buffered core can run a source on the counted
# handler of one column where the plain core has it on the general one. The
# paths of its ticks have this after their name.
ON_COUNTED = ", counted handler"


def counted_handlers(m):
    """The addresses of the counted handlers of one column in machine m."""
    return {CODE + at for name, at in m.symbols.items() if re.match(r"ymxr_cnt\d+b?$", name)}


def pass_read(costs):
    """Compares the numbers of -passcost with performance.md. costs has a set
    of cycles more than on the plain core, by (path, whether the effect
    counts its passes, whether it is the highest effect of the tune).
    Returns the lines for the run, also for paths that its ticks have not
    measured, and a line for each number that differs from the section."""
    def of(path, counts, top=None):
        return set().union(*[spent for (p, c, a), spent in costs.items()
                             if p == path and c == counts and top in (None, a)])
    lines = ["%s on an effect that %s, %s: %s more cycles" % (
        path, "counts its passes" if counts else "branches past the add",
        "the highest effect" if top else "another effect", ", ".join(map(str, sorted(spent))))
        for (path, counts, top), spent in sorted(costs.items())]
    text = read_doc()
    longer = numbers(text, "Special cases", "Counted handler in place of the general one")[0]
    # a row for each path, with four cells: past the add and counted, for the
    # other effects and then for the highest one
    figures = []
    for path, label, name in (
            ("tail", "Pass end", "the tail"),
            ("one", "One-row source", "a one-row source's tick"),
            ("halt", "Halt", "a halt"),
            ("square", "Square row 1", "a square"),
            ("copy", "Copy from frame", "a tick of copy from frame")):
        read = numbers(text, "Extra cycles over unbuffered", label)
        for column, (top, counts) in enumerate(((False, False), (False, True),
                                                (True, False), (True, True))):
            figures.append(("%s %s on %s" % (
                name, "counted" if counts else "past the add",
                "the highest effect" if top else "another effect"),
                of(path, counts, top), {read[column]}))
            if path == "tail":
                figures.append((figures[-1][0] + ON_COUNTED,
                                of(path + ON_COUNTED, counts, top), {read[column] + longer}))
    stale = []
    for name, spent, figure in figures + [
            ("a tick that makes a deferred start", of("start", True) | of("start", False),
             set(numbers(text, "Special cases", "Clear count on deferred start"))),
            ("a tick within a pass", of("within", False) | of("within", True), {0}),
            ("a tick within a pass" + ON_COUNTED, of("within" + ON_COUNTED, False)
             | of("within" + ON_COUNTED, True), {longer})]:
        if spent and spent != figure:
            stale.append("performance.md reads %s as %s more cycles, and the rig counts %s" % (
                name, sorted(figure), sorted(spent)))
        elif not spent:
            lines.append("%s: unmeasured" % name)
    return lines, stale


def ticked_runs(names):
    """Compares the buffered player with the plain one, with the ticks of the
    timers (-ticked). These are checks 1, 2 and 4 of #473. Each tune is
    played twice on a ring for BUFFERED_AHEAD frames: with an advance in
    every frame, and with two advances in every second frame. A run first
    fills the ring. In each frame it then runs the advance, play on both
    machines, and each tick that is due on both, in the order of the timers
    as the plain player programs them. It checks:

    - Each play call and each tick makes the same writes to the chip and
      the MFP on both machines.
    - In every eighth frame, the first long of the slot is the address of
      its register block, and a value that the rig writes into the block is
      written to the chip at play.
    - An advance does not read or write the chip, the MFP or the vector of
      a timer.
    - A play call never finds the ring empty.
    - In a tune with syncs, each sync of a play call or of a tick has the
      same gaps between its writes as on the plain player, also the one
      from the write of the select at a start (sync_gaps). Each machine has
      a cycle counter for this.
    - A tune that plays once continues after its end. From the frame of the
      end on, each play call reports -1 on both and leaves every register
      (SPEC.md 4.6), and the timers that still run have their ticks.

    With -hostc the play calls come when the Timer C handler of the program
    stub makes them (HostC), and L in the header is 0, or L0 with -hostcl.
    Each wrong result of the model is listed with its halt and that of the
    timer, in cycles from the play call, and the tune then fails. The run
    prints the timer, and how far the play calls are from f times L."""
    sys.path.insert(0, os.path.join(DTX_REPO, "68k", "test", "emu"))
    import test_dtx
    with_movep(test_dtx)
    builds = buffered_builds()
    work = tempfile.mkdtemp(prefix="ymxr-ticked")
    played, ticks, patched, failed, left, synced, started = 0, 0, 0, [], 0, 0, 0
    models, past = [], 0
    most = buffered_frames()
    # In each player the write of the select at a start, after which write 1
    # comes SSTART_CYCLES later (sync.S, ymxr_ssel and ymxr_pss). A link
    # leaves this out if no source starts on a sync target.

    def gaps_of(one, other):
        sel = (CODE + one.symbols["ymxr_ssel"], CODE + one.symbols["ymxr_srds"])
        pss = (CODE + other.symbols["ymxr_pss"], CODE + other.symbols["ymxr_srds"]) \
            if "ymxr_pss" in other.symbols else (0, 0)
        return (sync_gaps(one, lambda at: sel[0] <= at < sel[1]),
                sync_gaps(other, lambda at: pss[0] <= at < pss[1]))

    def tune_run(path, work):
        """The two runs of a tune. Returns what they add to the counts, the
        names that fail, the models, and the cycles of the ticks."""
        played, ticks, patched, failed, left, synced, started = 0, 0, 0, [], 0, 0, 0
        models, past, costs = [], 0, {}
        name = os.path.basename(path)
        for every in (1, 2):
            pair = buffered_pair(path, work, *builds, BUFFERED_AHEAD)
            if isinstance(pair, str):
                print("%-40s left out: %s" % (name[:40], pair))
                left += 1
                break
            tune, one, other = pair
            plain, buffered = (one.code, one.symbols), (other.code, other.symbols)
            played += every == 1
            costing = PASS_COST and HOST_C is None and every == 1 \
                and "ymxr_k_defer" in buffered[1]
            if tune.syncs or costing:
                for m in (one, other):
                    CyclesOn(test_dtx).attach(m)
            if costing:
                pass_paths(other)
                on_counted = counted_handlers(one), counted_handlers(other)
                mask = other.word(CODE + buffered[1]["ymxr_k_defer"]) \
                    if tune.effects & 0x10 else 0
                top = highest(tune.effects)
            watch = Advances(other, buffered[1])
            if HOST_C is None:
                model = TickModel(other, buffered[1], tune)
            else:
                model = HostModel(other, buffered[1], tune,
                                  HostC(tune.rate, (5, 192, 200) if HOST_C[1] else None))
            models.append(model)
            timers = Timers.of_machine(one, tune.effects, claims_of(
                one, BUFFERED_WS, plain[1], tune.claim_list is not None))
            one.timers = other.timers = model.timers = timers
            timers.apply(one.mfp)
            clocks = host_length(tune.rate) / 65536.0
            while watch.advance(name):
                pass
            wrote, frame = None, 0
            for frame in range(most):
                if frame % every == 0:
                    for _ in range(every):
                        watch.advance(name)
                flipped = watch.patch(name) if frame % 8 == 7 else None
                wrote = model.before(frame, timers)
                if wrote:
                    break
                said = []
                model.rows(frame, said)
                for line in said if every == 1 else []:
                    print("%-40s %s" % (name[:40], line))
                first = one.call("play", a0=BUFFERED_WS)
                then = other.call("play", a0=BUFFERED_WS)
                expected = list(one.psg)
                if flipped is not None:
                    count, was, now = flipped
                    at = len(expected) - count
                    assert expected[at] == was, "%s frame %d: the block's first word" \
                        " %r, and the plain core writes %r" % (name, frame, was, expected[at])
                    expected[at] = now
                    patched += 1
                if (first, expected, one.mfp) != (then, other.psg, other.mfp):
                    wrote = "frame %d: %r against %r" % (
                        frame, (first, expected[:6], one.mfp[:6]),
                        (then, other.psg[:6], other.mfp[:6]))
                    break
                copied = copy_differs(tune, one, plain[1], other, buffered[1])
                if copied:
                    wrote = "frame %d: %s" % (frame, copied)
                    break
                if tune.syncs:
                    gaps, others = gaps_of(one, other)
                    if gaps != others:
                        wrote = "frame %d: syncs of gaps %r against %r" % (frame, gaps, others)
                        break
                    synced += len(gaps)
                    started += sum(lead is not None for _, lead, _ in gaps)
                if first == 0xFFFFFFFF and (one.psg or one.mfp):
                    wrote = "frame %d, past the end of the tune: the plain player writes %r" \
                        " %r" % (frame, one.psg[:6], one.mfp[:6])
                    break
                past += first == 0xFFFFFFFF and every == 1
                timers.apply(one.mfp)
                if HOST_C is not None:
                    model.started(frame)
                    clocks = (model.play_at(frame + 1) - model.play_at(frame)) / 65536.0
                wrote = model.follow([timers.period(e) for e in range(4)])
                if wrote:
                    break
                fired = [0, 0, 0, 0]
                for i in timers.due(clocks):
                    if costing:
                        for m in (one, other):
                            m.counter._settle(None)
                        before = [m.counter.cycles for m in (one, other)]
                        other.paths = []
                        runs = [m.long(TIMER[i]["vector"]) in handlers
                                for m, handlers in zip((one, other), on_counted)]
                    one.interrupt(TIMER[i]["vector"])
                    other.interrupt(TIMER[i]["vector"])
                    if costing:
                        for m in (one, other):
                            m.counter._settle(None)
                        spent = [m.counter.cycles - b for m, b in zip((one, other), before)]
                        taken = pass_path(other.paths) + (ON_COUNTED if runs == [False, True]
                                                          else "")
                        costs.setdefault((taken, bool(mask >> i & 1), i == top),
                                         set()).add(spent[1] - spent[0])
                    ticks += 1
                    fired[i] += 1
                    if (one.psg, one.mfp) != (other.psg, other.mfp):
                        wrote = "frame %d, a tick of effect %d: %r against %r" % (
                            frame, i, (one.psg, one.mfp), (other.psg, other.mfp))
                        break
                    if tune.syncs:
                        gaps, others = gaps_of(one, other)
                        if gaps != others:
                            wrote = "frame %d, a tick of effect %d: syncs of gaps %r" \
                                " against %r" % (frame, i, gaps, others)
                            break
                        synced += len(gaps)
                    timers.apply(one.mfp)
                wrote = wrote or model.check(frame, fired)
                if wrote:
                    break
            if not wrote and watch.empty:
                wrote = "%d play calls found the ring empty" % watch.empty
            if every == 1 and model.wrong:
                print("%-40s warning: %d reads of a select of another state than the timer's,"
                      " the first in frame %d, effect %d" % ((name[:40], len(model.wrong))
                                                              + model.wrong[0]))
            if HOST_C is not None:
                for line in host_report(model, frame, every):
                    print("%-40s %s" % (name[:40], line))
                if model.failures and not wrote:
                    wrote = "%d failures of the model under the play calls of Timer C" % len(
                        model.failures)
            if wrote:
                failed.append(name)
                print("%-40s the advance every %d frames, %s" % (name[:40], every, wrote))
                break
        return (played, ticks, patched, left, synced, started, past), failed, models, costs
    costs = {}
    for added, failing, its, spent in in_parts(tune_run, names, work):
        played, ticks, patched, left, synced, started, past = (
            a + b for a, b in zip((played, ticks, patched, left, synced, started, past), added))
        failed += failing
        models += its
        for key, one in spent.items():
            costs.setdefault(key, set()).update(one)
    shutil.rmtree(work, ignore_errors=True)
    if PASS_COST:
        lines, stale = pass_read(costs)
        for line in lines:
            print("-passcost: " + line)
        failed += stale
    if failed:
        raise SystemExit("-ticked: %s" % ", ".join(failed))
    return ("%d tunes, %d left out, %d ticks, the advance once a frame and two frames every"
            " other frame: each frame, each tick and %d values written into a register block"
            " play as the plain player, %d syncs with the plain player's gaps, %d of them at"
            " a start, no advance reads or writes the chip, the MFP or a timer's vector, and"
            " no play call finds the ring empty; %d frames past the end of a tune report -1"
            " and leave every register as it is%s; %s" % (
                played, left, ticks, patched, synced, started, past,
                "; the play calls of the stub's Timer C, the header's L %s" % (
                    "0" if not HOST_C[0] else "L0" if HOST_C[1] else "the timer's frame")
                if HOST_C is not None else "",
                TickModel.summary(models)))


# The labels where the tick handlers lower the interrupt level
# (68k/player/ticks.S). _DROPS has for each table of symbols the names and
# offsets of these places (drop_ends).
DROP_LABEL = re.compile(r"ymxr_\w+_p?sr$")
_DROPS = {}


def drop_ends(m):
    """Checks what each tick does after it lowers the interrupt level, on
    machine m after init (SPEC.md 5.1.2). It begins at each move.w
    #$2500,sr that init has left at a label of DROP_LABEL, and follows the
    instructions through each branch to the end of the handler. Only these
    may come: the end of the monitor's mark, the end of interrupt, a nop, a
    branch, and the rte or the jmp to a callback that init writes there. A
    frame that interrupts the tick there then reads each place and pass
    count as after the rte.

    Returns a fault for each path with another instruction: the label of
    its beginning, and the first word and the address of the instruction."""
    kept = _DROPS.get(id(m.symbols))
    if kept is None or kept[0] is not m.symbols:
        kept = (m.symbols, sorted((at, name) for name, at in m.symbols.items()
                                  if DROP_LABEL.match(name)))
        _DROPS[id(m.symbols)] = kept
    faults = []
    for at, name in kept[1]:
        pc = CODE + at
        if m.long(pc) != 0x46FC2500:
            continue                    # the two nops that init writes
        pc += 4
        for _ in range(32):
            op = m.word(pc)
            if op in (0x4E73, 0x4EF9):  # the rte, or the jmp of a callback
                break
            if op == 0x4E71:            # a nop
                pc += 2
            elif op == 0x0A78 and m.word(pc + 4) == PALETTE & 0xFFFF:
                pc += 6                 # the end of the mark
            elif op == 0x11FC and m.word(pc + 4) in (0xFA0F, 0xFA11):
                pc += 6                 # the end of interrupt
            elif op == 0x6000:          # bra.w
                pc += 2 + (m.word(pc + 2) ^ 0x8000) - 0x8000
            elif op & 0xFF00 == 0x6000:  # bra.s
                pc += 2 + (op & 0xFF ^ 0x80) - 0x80
            else:
                faults.append((name, op, pc))
                break
    return faults


def writes_sr(op):
    """Whether the instruction with opcode op writes the status register: a
    move to it, an ori, andi or eori to it, an rte or a stop."""
    return op & 0xFFC0 == 0x46C0 or op in (0x007C, 0x027C, 0x0A7C, 0x4E73, 0x4E72)


def reads_flags(op):
    """Whether the instruction with opcode op reads the condition codes or
    jumps through a register. These are Bcc, DBcc and Scc, the instructions
    that read X (addx, subx, negx, abcd, sbcd, nbcd, roxl, roxr), a move
    from the status register, jmp and jsr. -timed only stops a run before
    other instructions (TimedTicks.code)."""
    return (op & 0xF000 == 0x6000 and op >> 8 & 0xF >= 2) or op & 0xF0C0 == 0x50C0 \
        or op & 0xB130 == 0x9100 or op & 0xFF00 == 0x4000 or op & 0xB1F0 == 0x8100 \
        or op & 0xFFC0 in (0x4800, 0x40C0, 0x4EC0, 0x4E80) or op & 0xF018 == 0xE010 \
        or op & 0xFEC0 == 0xE4C0


class TimedTicks:
    """Runs the ticks of machine m at the CPU cycle at which they are due
    (-timed). DTX's cycle counter counts the cycles (CyclesOn), with
    MFP_PER_CPU MFP cycles for each CPU cycle, and each write to the MFP
    reaches the timers at its cycle.

    A play call starts at the time of its frame. A tick that is due within
    the call runs at the first instruction from its time on at which the
    interrupt mask is below 6. The 44 cycles of the exception come before
    its handler, and the 20 of its rte after it. After the call, the ticks
    that are due before the next frame run at their times, each after the
    rte of the one before.

    For each frame the result has the writes of the call in order, and each
    tick with its effect, its writes to the chip and the MFP, and how many
    writes of the call came before it. In a core with copy from frame it
    also has the frame values that the call stores, and which of them came
    before each tick in the call."""

    def __init__(self, module, m, timers):
        CyclesOn(module).attach(m)
        # The frame values that the call stores, in order. Each has a key
        # (whether it is an immediate in a handler, the register), the
        # address, the value, and the number of writes of the call before it.
        # seen has the keys that came before each tick in the call.
        self.values, self.seen = [], []
        if "ymxr_cx0" in m.symbols:
            for name, size in (("ymxr_fv", 14 * m.symbols["FV_STRIDE"]),
                               ("ymxr_cx0", 4 * m.symbols["CX_SIZE"])):
                at = CODE + m.symbols[name]
                m.mu.hook_add(UC_HOOK_MEM_WRITE, self.valued, at, begin=at, end=at + size - 1)
        self.m, self.timers, self.c = m, timers, m.counter
        self.base, self.at = 0.0, 0     # the time at a count of cycles
        self.next = None                # the time of the next tick
        self.calling = self.firing = self.masked = self.wrote_sr = False
        self.ticks, self.inside = [], 0
        # by its place in the writes of the call, the bits of IERA, IERB, IMRA
        # and IMRB that each MFP write changes
        self.changes = {}
        m.timers = timers
        m.clock, m.on_mfp, m.between = self.now, self.wrote, self.between
        m.mu.hook_add(UC_HOOK_CODE, self.code)
        self.soonest()

    def valued(self, mu, access, address, size, value, low):
        """Records a byte that the call stores in the frame values at ymxr_fv,
        which are FV_STRIDE apart, or in an immediate of a handler for copy
        from frame, which is two bytes after its register."""
        if not self.calling or self.m.rte_at is not None or size != 1:
            return
        immediate = low != CODE + self.m.symbols["ymxr_fv"]
        register = mu.mem_read(address - 2, 1)[0] if immediate \
            else (address - low) // self.m.symbols["FV_STRIDE"]
        self.values.append(((immediate, register), address, value & 0xFF, len(self.m.timed)))

    def now(self):
        return self.base + (self.c.cycles - self.at) * MFP_PER_CPU

    def soonest(self):
        t = self.timers
        due = [t.phase[i] for i in range(4) if t.live(i)]
        self.next = min(due) if due else None

    def wrote(self, address, value):
        t = self.timers
        if self.calling and self.m.rte_at is None:
            was = t.ier.get(address, t.imr.get(address))
            if was is not None:
                self.changes[len(self.m.timed) - 1] = (address, was ^ value)
        t.now = self.now()
        t.apply([(address, value)])
        self.soonest()

    def code(self, mu, address, size, data):
        """Runs before each instruction of a play call. It stops the call if a
        tick is due and the mask must be read, which between does outside
        the run."""
        if not self.calling or self.next is None or self.m.rte_at is not None:
            return
        c = self.c
        if c.pending is not None and c.pending[0] != address:
            c._settle(address)
        if self.masked:
            if not self.wrote_sr:
                self.wrote_sr = writes_sr(self.m.word(address))
                return
        elif self.now() < self.next:
            return
        if reads_flags(self.m.word(address)):
            return                      # the instruction after it
        self.wrote_sr = False
        self.firing = True
        self.m.restart = address
        mu.emu_stop()

    def between(self, at):
        """Handles a stop at `at` for a tick. If the mask is below 6 the tick
        runs. Otherwise it stays due until an instruction writes the status
        register."""
        if not self.firing:
            return
        self.firing = False
        sr = self.m.status()
        self.masked = sr & 0x0700 >= 0x0600
        if not self.masked:
            now = self.now()
            i = self.timers.fire_soonest(now + 1e-6)
            if i is not None:
                self.inside += 1
                self.seen.append({key for key, *_ in self.values})
                self.fire(i, now, len(self.m.timed))

    def fire(self, i, time, before):
        """Runs a tick of effect i at this time, in a call after `before` of
        its writes, or after the call. Its writes are kept separate from
        those of the call."""
        m, c = self.m, self.c
        self.base, self.at = time, c.cycles
        c.cycles += 44
        psg, mfp, timed = len(m.psg), len(m.mfp), len(m.timed)
        m.fire(TIMER[i]["vector"])
        if c.pending is not None:
            c._settle(m.returned_at)
        c.cycles += 20
        if m.levels is not None:
            m.levels.sync()
        self.ticks.append((i, tuple(m.psg[psg:]), tuple(m.mfp[mfp:]), before))
        del m.psg[psg:], m.mfp[mfp:], m.timed[timed:]
        self.soonest()

    def play(self):
        """Runs the play call of a frame and returns its result. The writes of
        the call are in m.timed."""
        c = self.c
        if c.pending is not None:
            c._settle(None)
        self.base, self.at = 0.0, c.cycles
        self.ticks, self.changes, self.values, self.seen = [], {}, [], []
        self.calling, self.masked, self.wrote_sr = True, False, False
        try:
            return self.m.call("play", a0=BUFFERED_WS)
        finally:
            self.calling = False

    def after(self, clocks):
        """Runs the ticks that are due from the end of the call to the next
        frame, at clocks. Returns the writes of the call, which are in
        m.timed until the first of these ticks."""
        c, t = self.c, self.timers
        if c.pending is not None:
            c._settle(None)
        writes = [w for _, _, w in self.m.timed]
        end = self.now()
        for i in t.due(clocks):
            self.alone(i, max(t.now, end), len(writes))
            end = self.now()
        self.soonest()
        return writes

    def alone(self, i, time, before):
        """Runs a tick of effect i at this time, after the call and its
        `before` writes."""
        m = self.m
        m._tick_out.write(STACK + 0x8000, 0x2000, DONE)
        m.psg, m.mfp, m.stray, m.timed = [], [], [], []
        self.fire(i, time, before)

    def frame(self, clocks):
        """Plays a frame: the call, and the ticks up to the next one. Returns
        a Play."""
        result = self.play()
        inside = len(self.ticks)
        return Play(result, self.after(clocks), self.ticks, inside, self.changes, self.values,
                    self.seen)


# A frame that a player has played (TimedTicks.frame): the result of the call,
# its writes, each tick as (effect, chip writes, MFP writes, number of writes
# of the call before it), how many of these ticks were in the call, the bits
# that the MFP writes of the call change, the frame values that the call
# stored, and the keys of those before each tick in the call.
Play = collections.namedtuple("Play", "result writes ticks inside changes values seen")


def same_play(one, other):
    """Whether two plays of a frame have the same writes in the same order."""
    return one[:3] == other[:3]


class PlacedTicks(TimedTicks):
    """The plain player of -timed. It is a TimedTicks that can also play a
    frame again with each tick at the place among the writes of the call
    that it had in another play of the frame (SPEC.md 4.2.1). Between two
    writes of the call, a tick can be at the first instruction with an
    interrupt mask below 6, and after each store to a vector or to the code
    of the player, which has the operands of the ticks.

    From step 4 of the frame on, a frame value can change to that of the
    row at any time before the write of its register (SPEC.md 4.4). In such
    a play each tick must read the frame values that it had in the other
    play. What this player stores later in the call is therefore stored
    before the tick (early)."""

    def __init__(self, module, m, timers):
        super().__init__(module, m, timers)
        self.due = None         # the ticks to come in a play with places, each
                                # with the number of places to skip and the
                                # frame values stored before it
        self.row = []           # the frame values that the frame stores
        self.stores = self.passed = 0
        self.spot = None        # the place where the call stopped last
        m.mu.hook_add(UC_HOOK_MEM_WRITE, self.stored, begin=0, end=CODE + m.size - 1)

    def stored(self, mu, access, address, size, value, data):
        if self.m.rte_at is None:
            self.stores += 1

    def code(self, mu, address, size, data):
        """In a play with places, stops at each place between the two writes
        for the next tick. The mask is read outside the run (between)."""
        if self.due is None:
            super().code(mu, address, size, data)
            return
        if not self.calling or self.m.rte_at is not None or not self.due \
                or len(self.m.timed) != self.due[0][0][3]:
            return
        if self.masked:
            if not self.wrote_sr:
                self.wrote_sr = writes_sr(self.m.word(address))
                return
        elif self.spot == (len(self.m.timed), self.stores):
            return
        if reads_flags(self.m.word(address)):
            return                      # the instruction after it
        self.wrote_sr = False
        self.firing = True
        self.m.restart = address
        mu.emu_stop()

    def between(self, at):
        if self.due is None:
            super().between(at)
            return
        if not self.firing:
            return
        self.firing = False
        self.masked = self.m.status() & 0x0700 >= 0x0600
        if self.masked:
            return
        self.spot = len(self.m.timed), self.stores
        while self.due and self.due[0][0][3] == self.spot[0]:
            (i, *_), over, seen = self.due[0]
            if self.passed < over:
                self.passed += 1
                return
            self.passed = 0
            self.due.pop(0)
            if self.timers.live(i):
                self.early(seen)
                self.fire(i, self.now(), self.spot[0])
            else:
                self.ticks.append((i, None, None, self.spot[0]))

    def early(self, seen):
        """Stores the frame values of the row for the keys in seen that the
        call has not stored yet. This is only done if the call has made the
        writes that come before its step 4, which are those before it first
        stores a frame value."""
        if not self.row or len(self.m.timed) < self.row[0][3]:
            return
        done = {key for key, *_ in self.values}
        for key, address, value, _ in self.row:
            if key in seen and key not in done:
                self.m.mu.mem_write(address, bytes([value]))

    def again(self, past):
        """Plays the frame of past (PastFrame) from the present state of the
        machine, with each tick at its place in past.play. Returns the
        Play. It has None as the writes of a tick whose timer is stopped,
        and of one between two writes that the call makes without lowering
        interrupt level 7."""
        ticks, inside = past.play.ticks, past.play.inside
        self.due = [(ticks[n], past.over.get(n, 0), past.play.seen[n]) for n in range(inside)]
        self.passed, self.spot, self.row = 0, None, past.row
        try:
            result = self.play()
            late = [tick for tick, *_ in self.due]
        finally:
            self.due = None
        past.placed = inside - len(late)
        writes = [w for _, _, w in self.m.timed]
        for i, _, _, before in late + ticks[inside:]:
            if before == len(writes) and self.timers.live(i):
                self.alone(i, self.now(), before)
            else:
                self.ticks.append((i, None, None, before))
        return Play(result, writes, self.ticks, past.placed, self.changes, self.values, self.seen)

    def keep(self):
        """The state of the machine at the end of a frame, for back."""
        return self.m.keep(), self.timers.keep()

    def back(self, kept):
        """Puts the machine back in the state from keep."""
        state, timers = kept
        self.m.back(state)
        self.c.pending = None
        self.follow(timers)

    def follow(self, timers):
        """Sets the timers to those of another machine, from keep of Timers."""
        self.timers.back(timers)
        self.soonest()

    def replay(self, past, n):
        """Plays the frames of past again, from the start of the n-th one on.
        Returns None if each is the same as its play, and otherwise the
        number of the first one that differs, with the new play."""
        self.back(past[n].start)
        for k in range(n, len(past)):
            if k > n:
                past[k].start = self.keep()
            play = self.again(past[k])
            if not same_play(play, past[k].play):
                return k, play
            self.follow(past[k].timers)
        return None

    def matched(self, past, n):
        """Repeats replay. Each time, the first tick of the n-th frame that
        differs from its play goes to its next place, until the ticks in
        the call are the same as in the play. Returns None if the frames
        are then the same. Otherwise it returns the first play that
        differs. If a tick differs at each of its places, this is the play
        with that tick at its first place."""
        one = past[n]
        before, at, found = one.over, None, None
        while True:
            wrong = self.replay(past, n)
            if wrong is None:
                return None
            k, play = wrong
            tick = next((t for t in range(one.play.inside)
                         if play.ticks[t] != one.play.ticks[t]), None) if k == n else None
            if tick is None:
                return play
            if tick != at:
                at, found = tick, play
            if one.placed <= tick:          # after the last place of the call
                one.over = before
                return found
            one.over = {**one.over, tick: one.over.get(tick, 0) + 1}

    def placed(self, past):
        """Plays the last frame of past again with each tick at the place that
        it has in its play (matched). Returns None if this results in the
        same play, and otherwise the play that differs.

        If it differs, one tick is moved to another place between its two
        writes. If that does not help for any tick, the same is done from
        the frame before it, and then from each frame before that. This is
        needed because a tick can write the same before and after a start
        or a recut, but leave another row for the next tick."""
        first = None
        for n in reversed(range(len(past))):
            wrong = self.matched(past, n)
            if wrong is None:
                return None
            first = first or wrong
            one = past[n]
            before = one.over
            for tick in range(one.play.inside):
                for over in itertools.count():
                    if over == before.get(tick, 0):
                        continue
                    one.over = {**before, tick: over}
                    if self.replay(past, n) is None:
                        return None
                    if one.placed <= tick:
                        break           # after the last place of the call
            one.over = before
        return first


class PastFrame:
    """A frame of -timed. It has the state of the plain player at its start
    (PlacedTicks.keep) and the frame values of the row that this player
    stores, the Play of the buffered player and the timers after it, and
    for each tick, by its number, how many places it skips in a play with
    places."""

    def __init__(self, start, row, play, timers):
        self.start, self.row, self.play, self.timers = start, row, play, timers
        self.over, self.placed = {}, 0


def timed_text(writes):
    """A short text for writes to the chip and the MFP, such as R9=128 for a
    register of the chip and $FA1B=0 for one of the MFP."""
    return " ".join("R%d=%d" % (w[1], w[2]) if w[0] == "psg" else "$%X=%d" % (w[1] & 0xFFFF, w[2])
                    for w in writes[:8]) + (" ..." if len(writes) > 8 else "")


TIMER_NAMES = "ADBC"
# how many lines -timed prints for a tune about orders that SPEC.md 4.2.1
# allows: 0, or the number after the flag (-timed8)
TIMED_LINES = 0
# how many frames -timed goes back for the place of a tick
# (PlacedTicks.placed)
TIMED_PAST = 8


def timed_acts(i, play):
    """The places of the MFP writes in the call of a play that change the
    timer of effect i: those to its control and data registers, and those
    that change its bit in IERA, IERB, IMRA or IMRB."""
    t = TIMER[i]
    marks = set()
    for k, w in enumerate(play.writes):
        if w[0] != "mfp":
            continue
        bits = play.changes.get(k)
        if w[1] in (t["ctrl"], t["data"]) or bits is not None and bits[0] in (
                t["ier"], t["ier"] + 12) and bits[1] & 1 << t["bit"]:
            marks.add(k)
    return marks


def timed_lines(effects, plain, buffered):
    """Lines that tell where the order of two plays of a frame differs: the
    writes of the call, and for each effect the first tick that writes
    other values or is on the other side of a write that matters for it.
    Such a write changes the timer of the tick, or is to a register of the
    chip that the tick also writes. A tick that is only in one play has a
    line if such a write comes after it. Otherwise it comes after the end
    of the frame in the other play."""
    lines = write_lines(plain, buffered)
    for i in range(4):
        if not effects & 1 << i:
            continue
        sides = []
        for play in (plain, buffered):
            acts, side = timed_acts(i, play), []
            for e, psg, mfp, before in play.ticks:
                if e == i:
                    meets = [k for k, w in enumerate(play.writes)
                             if k in acts or w[0] == "psg" and any(w[1] == r for r, _ in psg)]
                    side.append((psg, mfp, sum(k < before for k in meets), len(meets), before))
            sides.append(side)
        for n, (a, b) in enumerate(itertools.zip_longest(*sides)):
            if a and b and a[:3] == b[:3] or not (a and b) and (a or b)[2] == (a or b)[3]:
                continue
            lines.append("Timer %s, tick %d: %s, against %s in the plain player%s" % (
                TIMER_NAMES[i], n + 1, tick_text(buffered, b and (i, b[0], b[1], b[4])),
                tick_text(plain, a and (i, a[0], a[1], a[4])),
                ", a store to the tick's operands between the two"
                if a and b and a[4] == b[4] else ""))
            break
    return lines


def fault_lines(placed, buffered):
    """Lines that describe a fault: the first tick that differs between the
    play with places and that of the buffered player, and the writes of the
    call."""
    lines = []
    for n, (a, b) in enumerate(zip(placed.ticks, buffered.ticks)):
        if a != b:
            lines.append("Timer %s, tick %d: %s, against %s in the plain player" % (
                TIMER_NAMES[b[0]], sum(e == b[0] for e, *_ in buffered.ticks[:n + 1]),
                tick_text(buffered, b), tick_text(placed, a)))
            break
    return lines + write_lines(placed, buffered)


def write_lines(plain, buffered):
    """A list with a line on the writes of the calls of two plays, from the
    first one that differs, or an empty list."""
    if (plain.result, plain.writes) == (buffered.result, buffered.writes):
        return []
    k = next((k for k, (a, b) in enumerate(zip(plain.writes, buffered.writes)) if a != b),
             min(len(plain.writes), len(buffered.writes)))
    return ["the call's writes from write %d on: %s, against %s in the plain player" % (
        k + 1, timed_text(buffered.writes[k:]) or "none", timed_text(plain.writes[k:]) or "none")]


def tick_text(play, tick):
    """A text with the writes of a tick and its place among the writes of the
    call."""
    if not tick:
        return "none"
    _, psg, mfp, before = tick
    said = "none" if psg is None else timed_text(
        [("psg",) + w for w in psg] + [("mfp",) + w for w in mfp])
    said += " at %d of %d writes" % (before, len(play.writes))
    if before:
        said += ", after " + timed_text(play.writes[before - 1:before])
    if before < len(play.writes):
        said += (" and" if before else ",") + " before " + timed_text(play.writes[before:before + 1])
    return said


def timed_runs(names):
    """Compares the buffered player with the plain one, with each tick at the
    CPU cycle at which it is due (-timed, TimedTicks). There is an advance
    in every frame, and the timers of both have the same counts at the
    start of each frame.

    The plain player plays the frame with each tick at its cycle. If the
    writes of the call and of the ticks then differ from those of the
    buffered player, or come in another order, it plays the frame again.
    Each tick then comes between the two writes of the call where the
    buffered player had it (PlacedTicks). If this results in the writes of
    the buffered player, SPEC.md 4.2.1 allows the order and the frame
    passes. -timedN lists the first N of these frames in a tune.

    Otherwise the frame is a fault. The run prints the tick with its writes
    and its place among the writes of the call in each player, and goes on
    to the next tune. The tunes of sweep_cases come last, each with its
    length of a frame (host_length)."""
    sys.path.insert(0, os.path.join(DTX_REPO, "68k", "test", "emu"))
    import test_dtx
    with_movep(test_dtx)
    builds = buffered_builds()
    work = tempfile.mkdtemp(prefix="ymxr-timed")
    most = buffered_frames()

    def tune_run(path, work):
        name = os.path.basename(path)
        pair = buffered_pair(path, work, *builds, BUFFERED_AHEAD)
        if isinstance(pair, str):
            print("%-40s left out: %s" % (name[:40], pair))
            return (0, 1, 0, 0, 0), []
        tune, one, other = pair
        plain, buffered = (one.code, one.symbols), (other.code, other.symbols)
        watch = Advances(other, buffered[1])
        timed = []
        for ticks, m, (_, symbols) in ((PlacedTicks, one, plain), (TimedTicks, other, buffered)):
            timers = Timers.of_machine(m, tune.effects, claims_of(
                m, BUFFERED_WS, symbols, tune.claim_list is not None))
            timers.apply(m.mfp)
            timed.append(ticks(test_dtx, m, timers))
        placing, other = timed
        clocks = host_length(tune.rate, path) / 65536.0
        while watch.advance(name):
            pass
        past = collections.deque(maxlen=TIMED_PAST)
        faults, orders, listed, ticks = [], 0, 0, 0
        for frame in range(most):
            watch.advance(name)
            start = placing.keep()
            played, play = placing.frame(clocks), other.frame(clocks)
            ticks += len(play.ticks)
            past.append(PastFrame(start, played.values, play, other.timers.keep()))
            if not same_play(played, play):
                lines = timed_lines(tune.effects, played, play)
                wrong = placing.placed(past)
                if wrong is not None:
                    faults = ["fault, frame %d: %s" % (frame, line)
                              for line in fault_lines(wrong, play)]
                    break
                orders += bool(lines)
                for line in lines[:TIMED_LINES - listed]:
                    listed += 1
                    print("%-40s allowed, frame %d: %s" % (name[:40], frame, line))
            placing.follow(past[-1].timers)
        if not faults and watch.empty:
            faults.append("%d play calls found the ring empty" % watch.empty)
        for line in faults:
            print("%-40s %s" % (name[:40], line))
        return (1, 0, ticks, other.inside, orders), [name] if faults else []

    played, left, ticks, inside, orders, moved, failed = 0, 0, 0, 0, 0, 0, []
    for (p, l, k, n, o), failing in in_parts(tune_run, names, work):
        played, left, ticks, inside = played + p, left + l, ticks + k, inside + n
        orders, moved = orders + o, moved + bool(o)
        failed += failing
    shutil.rmtree(work, ignore_errors=True)
    if failed:
        raise SystemExit("-timed: %s" % ", ".join(failed))
    return ("%d tunes, %d left out, the advance once a frame, %d ticks of the buffered player,"
            " each at its MFP cycle against the CPU cycles of the writes, %d of them inside a"
            " play call: the plain player with each tick at the same place among the writes of"
            " its call makes the same writes; in %d frames of %d tunes a tick is at another"
            " place than at the plain player's cycles, each an order SPEC.md 4.2.1 allows" % (played, left, ticks, inside, orders, moved))


class Levels:
    """Measures how long machine m runs with an interrupt mask of 6 or more,
    which masks the interrupts of the MFP (-masked). The cycle counter of
    TimedTicks counts these stretches. Each begins after the instruction
    that raises the mask, or with the handler of a tick, and ends with the
    instruction that lowers it, including the cycles of the rte for a tick.

    The mask is read from the status register at each start of a run and at
    the end of a tick. In between it is calculated before each instruction
    that writes the register, because a hook may not read the register (the
    counter of DTX). The longest stretch of the tune is kept, and also the
    longest since the last frame, with the cycles of each of its
    instructions by address."""

    def __init__(self, m):
        self.m, self.c = m, m.counter
        self.mask, self.since, self.start = 0, None, None
        self.longest, self.at = 0, None
        self.after = None               # (address of the writer, its mask)
        self.parts = None
        self.most = (0, None, {})       # for the frame: cycles, start, parts
        m.levels = self

    def set(self, mask, at):
        if mask >= 6 and self.mask < 6:
            self.since, self.start, self.parts = self.c.cycles, at, {}
        elif mask < 6 and self.mask >= 6 and self.since is not None:
            n = self.c.cycles - self.since
            if n > self.longest:
                self.longest, self.at = n, self.start
            if n > self.most[0]:
                self.most = (n, self.start, self.parts)
            self.since, self.parts = None, None
        self.mask = mask

    def frame(self):
        """The longest stretch since the last call, as its cycles, its start
        and its parts. The count for the next frame then begins."""
        most, self.most = self.most, (0, None, {})
        return most

    def sync(self, at=None):
        """Reads the mask from the status register, outside a hook, before the
        instruction at `at`."""
        self.after = None
        self.set(self.m.status() >> 8 & 7, at)

    def step(self, next_pc, done=None, n=0):
        """Runs when the counter settles, before the instruction at next_pc.
        The instruction at done took n cycles, which are added to the
        stretch in which it ran. If it wrote the status register, the mask
        that it left now applies. If the instruction at next_pc writes it,
        the mask that it will leave is calculated."""
        if self.parts is not None and done is not None:
            self.parts[done] = self.parts.get(done, 0) + n
        if self.after is not None and self.after[0] != next_pc:
            self.set(self.after[1], next_pc)
            self.after = None
        if next_pc is None:
            return
        op = self.m.word(next_pc)
        if writes_sr(op):
            self.after = (next_pc, self.written(op, next_pc))

    def written(self, op, at):
        """The mask that the instruction op at `at` leaves, calculated from
        the registers and the memory before it runs."""
        mu, m = self.m.mu, self.m
        if op in (0x007C, 0x027C, 0x0A7C, 0x4E72):
            v = m.word(at + 2) >> 8 & 7
            return {0x007C: self.mask | v, 0x027C: self.mask & v,
                    0x0A7C: self.mask ^ v, 0x4E72: v}[op]
        if op == 0x4E73:
            return m.word(mu.reg_read(UC_M68K_REG_A7)) >> 8 & 7
        mode, reg = op >> 3 & 7, op & 7
        an = [UC_M68K_REG_A0, UC_M68K_REG_A1, UC_M68K_REG_A2, UC_M68K_REG_A3,
              UC_M68K_REG_A4, UC_M68K_REG_A5, UC_M68K_REG_A6, UC_M68K_REG_A7]
        dn = [UC_M68K_REG_D0, UC_M68K_REG_D1, UC_M68K_REG_D2, UC_M68K_REG_D3,
              UC_M68K_REG_D4, UC_M68K_REG_D5, UC_M68K_REG_D6, UC_M68K_REG_D7]
        if mode == 0:
            v = mu.reg_read(dn[reg])
        elif mode in (2, 3):
            v = m.word(mu.reg_read(an[reg]))
        elif mode == 4:
            v = m.word(mu.reg_read(an[reg]) - 2)
        elif mode == 5:
            v = m.word(mu.reg_read(an[reg]) + ((m.word(at + 2) ^ 0x8000) - 0x8000))
        elif mode == 7 and reg == 4:
            v = m.word(at + 2)
        else:
            raise AssertionError("a move to the status register of mode %d at %x"
                                 % (mode, at))
        return v >> 8 & 7

    def label(self, at, symbols):
        """The global label of the core before address at, with the number of
        bytes after it, or "outside the core"."""
        at -= CODE
        if not 0 <= at < len(self.m.code):
            return "outside the core"
        name, v = max(((k, v) for k, v in symbols.items() if k in symbols.text and v <= at
                       and not k.startswith(".")), key=lambda q: q[1], default=("$0", 0))
        return "%s+%d" % (name, at - v)

    def where(self, symbols, at=-1):
        """The start of the longest stretch of the tune, or the address at, as
        the global label before it and the number of bytes after that."""
        at = self.at if at == -1 else at
        return "-" if at is None else self.label(at, symbols)

    def parts_of(self, stretch, symbols, most=6):
        """The cycles of a stretch from frame() by the global label of each
        instruction, with the `most` largest ones, the largest first. Code
        outside the core is one entry. "between" has the exception and the
        rte of a tick, which the counter adds between instructions."""
        n, _, parts = stretch
        by = {}
        for at, k in parts.items():
            name = self.label(at, symbols).split("+")[0]
            by[name] = by.get(name, 0) + k
        rest = n - sum(by.values())
        if rest:
            by["between"] = rest
        return ", ".join("%s %d" % one for one in sorted(by.items(), key=lambda q: -q[1])[:most])


def masked_runs(names):
    """Compares how long the plain and the buffered player keep the interrupt
    mask at 6 or more (-masked). Both have their ticks at the CPU cycles at
    which they are due (TimedTicks), with an advance in every frame. Levels
    measures the longest stretch of each machine in each frame. In the
    plain player these are the windows in the code of the frame and the
    handlers, and in the buffered player also the advance. A frame is the
    advance, the play call, and the ticks up to the next frame.

    A tune fails if the longest stretch of the buffered player in a frame
    is more than MASKED_SLACK cycles longer than that of the plain player
    in the same frame. The line has the number of such frames, the number
    of frames that are longer by at most MASKED_SLACK, and the frame with
    the largest difference, with each stretch by label."""
    sys.path.insert(0, os.path.join(DTX_REPO, "68k", "test", "emu"))
    import test_dtx
    with_movep(test_dtx)
    builds = buffered_builds()
    work = tempfile.mkdtemp(prefix="ymxr-masked")
    most = buffered_frames()

    def tune_run(path, work):
        name = os.path.basename(path)
        pair = buffered_pair(path, work, *builds, BUFFERED_AHEAD)
        if isinstance(pair, str):
            print("%-40s left out: %s" % (name[:40], pair))
            return (0, 1, [0, 0], 0, 0), []
        tune, one, other = pair
        plain, buffered = (one.code, one.symbols), (other.code, other.symbols)
        watch = Advances(other, buffered[1])
        timed, levels = [], []
        for m, (_, symbols) in ((one, plain), (other, buffered)):
            timers = Timers.of_machine(m, tune.effects, claims_of(
                m, BUFFERED_WS, symbols, tune.claim_list is not None))
            timers.apply(m.mfp)
            timed.append(TimedTicks(test_dtx, m, timers))
            levels.append(Levels(m))
        clocks = host_length(tune.rate) / 65536.0
        while watch.advance(name):
            pass
        for one in levels:
            one.frame()
        over, within, worst = 0, 0, None
        for frame in range(most):
            watch.advance(name)
            for t in timed:
                t.play()
            for t in timed:
                t.after(clocks)
            pair = [one.frame() for one in levels]
            if pair[1][0] > pair[0][0]:
                if pair[1][0] - pair[0][0] > MASKED_SLACK:
                    over += 1
                else:
                    within += 1
                if worst is None or pair[1][0] - pair[0][0] > worst[2][0] - worst[1][0]:
                    worst = (frame, pair[0], pair[1])
        longest = [one.longest for one in levels]
        print("%-40s interrupts masked: %d cycles at most by the plain player (%s), %d by"
              " the buffered player (%s); %d of %d frames longer in the buffered player by"
              " more than %d cycles, %d by %d or less" % (
                  name[:40], longest[0], levels[0].where(plain[1]), longest[1],
                  levels[1].where(buffered[1]), over, most, MASKED_SLACK, within,
                  MASKED_SLACK))
        if worst is not None:
            frame, p, b = worst
            for who, one, stretch, symbols in (("buffered", levels[1], b, buffered[1]),
                                               ("plain", levels[0], p, plain[1])):
                print("%-40s   frame %d, the %s player: %d (%s): %s" % (
                    name[:40], frame, who, stretch[0], one.where(symbols, stretch[1]),
                    one.parts_of(stretch, symbols)))
        return (1, 0, longest, over, most), [name] if over else []

    played, left, longest, over, frames, failed = 0, 0, [0, 0], 0, 0, []
    for (p, l, k, o, f), failing in in_parts(tune_run, names, work):
        played, left = played + p, left + l
        longest = [max(longest[0], k[0]), max(longest[1], k[1])]
        over, frames = over + o, frames + f
        failed += failing
    shutil.rmtree(work, ignore_errors=True)
    if failed:
        raise SystemExit("-masked: %d of %d frames: %s" % (over, frames, ", ".join(failed)))
    return ("%d tunes, %d left out, %d frames, the advance once a frame, each tick at its MFP"
            " cycle: the buffered player masks the MFP's interrupts %d cycles at most, the plain"
            " player %d, and in each frame at most %d cycles longer than the plain player" % (
                played, left, frames, longest[1], longest[0], MASKED_SLACK))


class CallCycles:
    """The cycle counter of test_dtx on machine m, for only the part from
    start to stop. Its hook is added at start and removed at stop, and the
    translated blocks are cleared each time so that they call it. It also
    counts the cycles at the addresses from lo to hi, for the cost of the
    play call with -near."""

    def __init__(self, module, m, lo=0, hi=0):
        self.module, self.m, self.lo, self.hi = module, m, lo, hi
        self.counter, self.handle, self.inside = None, None, 0

    def start(self):
        c = self.module.Cycles.__new__(self.module.Cycles)
        c.mu, c.cycles, c.instructions, c.pending = self.m.mu, 0, 0, None
        inner, meter = c._settle, self
        self.inside = 0

        def settle(next_pc):
            pending, before = c.pending, c.cycles
            inner(next_pc)
            if pending is not None and meter.lo <= pending[0] < meter.hi:
                meter.inside += c.cycles - before
        c._settle = settle
        self.counter = c
        self.handle = self.m.mu.hook_add(UC_HOOK_CODE, c._code)
        self.m.mu.ctl_flush_tb()

    def at(self, address):
        """The cycles before the instruction at address, and those of them
        from lo to hi, for a code hook there."""
        c = self.counter
        if c is None:
            return None
        if c.pending is not None and c.pending[0] != address:
            c._settle(address)
        return c.cycles, self.inside

    def stop(self):
        c = self.counter
        c._settle(None)
        self.m.mu.hook_del(self.handle)
        self.m.mu.ctl_flush_tb()
        self.counter = None
        return c.cycles


def near_cost(cost):
    """The line of -near with the cycles of the play call in frames with a
    test, for each case, and those of the parts of A: how many there are,
    the highest and the mean."""
    def of(xs):
        return "%d, %d at most, %.0f on average" % (
            len(xs), max(xs) if xs else 0, sum(xs) / len(xs) if xs else 0)
    tests = "".join(", %d tests acting %s" % (k, of(cost["tests"][k]))
                    for k in sorted(cost["tests"]))
    return ("the play call in cycles: frames whose test finds the event done %s; frames"
            " whose tests act, one run each, %s%s; with more runs %s; latched %s; of a halt"
            " of one run, A's code %s, the run %s; of a switch of one run, A's code %s, the"
            " run %s; the late routine at the timer's tick, its entry and rte in, the"
            " switch's writes %s, a timeout counted off %s" % (
                of(cost["done"]), of(cost["one"]), tests, of(cost["more"]),
                of(cost["latched"]), of(cost["halt code"]), of(cost["halt run"]),
                of(cost["switch code"]), of(cost["switch run"]), of(cost["late"]),
                of(cost["off"])))


def near_runs(names):
    """Checks the buffered player with G in the header of the ring (-near;
    #473, decisions 1 and 28). The model of the core then counts an event
    within G of the play call of a frame as before that call, and the frame
    tests for it at the beginning of its code. The runs are those of
    ticked_runs, with these changes.

    Each machine has separate timers, which its writes program. The
    buffered call never stops: if a test finds that its event is still to
    come, the core does it at once (buffer.S, ymxr_pnact). This is called A
    here. The plain machine has the ticks of the event before its call,
    like a plain player whose ticks came up to G earlier. The ticks of a
    halt come at the call, and its timer times out there. Those of a switch
    come at their times, with the timer writes of the installer, and the
    later ticks of the timer come where the model has them.

    The writes of the two calls are compared: those to the chip in order,
    and those of the frame to the MFP in order. The writes of the ticks
    that the call does are compared in order, or as multisets if the core
    makes the writes of the installer at play. These are left out:

    - the writes that the core leaves to the late routine
    - the writes of A: the mask bit, the clear of a pending tick, the count
      of a halt, and the start of a timer on the count that it reloads

    After the calls, the ticks run on both machines in the order of their
    times. If the timer of the buffered machine times out while its vector
    is the late routine of the effect, this only happens there. It must
    leave the registers of the chip, and at its last timeout it makes the
    writes of the installer that the plain machine has made. For the model,
    a halt that the call does is at the time of the halt on the plain
    machine, at most G after the call. The core must count as many acts of
    A as the rig. A frame is checked after the call of the next one, and
    its ticks for an effect begin after the last tick that the call did
    (NearModel.edge).

    There are three variants:

    - -nearj: the calls of odd frames come G / 2 late, except for a frame
      in which arming a start writes the hook without the test
      (ymxr_ptail).
    - -neara: this is for frames whose test finds one event still to come,
      with the next tick of its timer within G, unless a tick of an armed
      start is kept. In every second one, that tick is pending at the call.
      The ticks before it run on both machines, the call comes at the tick,
      at level 6, and A clears the tick and does its work. The plain
      machine has the tick before its call. A frame with an earlier tick of
      an effect that is being armed has its normal call. Without -neara,
      the first such frame is called at level 6 with the event still to
      come.
    - -neart: this is for ticks at the end of a pass, described below.

    If the row of the frame writes the timer or the vector of the effect,
    or the frame tests its halt, the call makes the writes of the installer
    at play (ymxr_pnatonce). The ticks of the switch are then at the call
    on the plain machine, and its timer times out there. The later ticks of
    the timer come before those of the model, by the time from the call to
    the tick of the switch, until the timer stops or a start resets it
    (#479). The rig keeps these cycles as the shift of the timer. A run
    whose calls are on time fails if a timer that the model follows has
    another shift. A change of the prescaler scales the shift
    (NearModel.scaled). The run prints the highest number of cycles for one
    switch.

    If an armed start ends with ymxr_ptailn, the tick of its effect that
    ends the pass can come from G before the planned time of the call on.
    It then runs at its time on the buffered machine, and after the call on
    the plain one. The test compares the number of passes of the effect
    (WS_NPASS) with m_s, the number after that tick. It finds that the tick
    has come (WS_NARM), and the start is made at play. The writes are then
    compared as multisets, with the control registers after them. A frame
    has one test for each start that it arms, each with a tick of its
    effect. The writes of the tick are at its time on both timers.

    With -neart, every second such tick, in a frame that arms one start in
    this way, is pending at the call instead. The call finds a pass count
    below m_s, and arming the start writes the hook. The buffered machine
    runs the tick when the call returns, through the vector that the call
    leaves. The plain machine runs it after its call, and both must make
    the same writes.

    If the call makes a deferred start of a source that plays once at play,
    the halt of the model is compared with that for a call on time
    (NearModel.at_play).

    For a start whose writes come late, the halt is compared with the frame
    of the core and with G after its call (NearModel.outside). The same is
    done for a start made at play that changes the prescaler of a timer
    without resetting it. If a row comes on the other side of a tick of its
    timer than in the model, the model is one tick away from the timer
    (NearModel.slip). A failure after one of these ends the run of the
    tune, but is only reported.

    The run prints the cycles of the play call in frames with a test
    (near_cost): if the event has been done, if the tests act with one run
    each or with more, and if the tick is pending. For a halt and for a
    switch of one run it prints the cycles in the code of A and in the run,
    and for the late routine those at the tick of the timer, with the entry
    and the rte of the interrupt (ENTRY)."""
    sys.path.insert(0, os.path.join(DTX_REPO, "68k", "test", "emu"))
    import test_dtx
    with_movep(test_dtx)
    builds = buffered_builds()
    work = tempfile.mkdtemp(prefix="ymxr-near")
    G, late, acts, tails = NEAR
    played, ticks, failed, left, past = 0, 0, [], 0, 0
    # for a switch that the call makes: the time from the call to its tick
    farthest = 0.0
    n = dict(tested=0, acting=0, performed=0, latched=0, before=0, level6=0, late=0,
             routines=0, multisets=0, tails=0, started=0, calm=0, explained=0, once=0,
             shared=0, caught=0)
    models, explained = [], []
    by_effect = [0, 0, 0, 0]            # the late routines by effect
    cost = {k: [] for k in ("done", "one", "more", "latched", "halt code", "halt run",
                            "switch code", "switch run", "late", "off")}
    # the frames with one run each, by the number of tests that act
    cost["tests"] = {}
    most = buffered_frames()
    for path in names:
        name = os.path.basename(path)
        for every in (1, 2):
            pair = buffered_pair(path, work, *builds, BUFFERED_AHEAD)
            if isinstance(pair, str):
                print("%-40s left out: %s" % (name[:40], pair))
                left += 1
                break
            tune, one, other = pair
            plain, buffered = (one.code, one.symbols), (other.code, other.symbols)
            s, r = other.symbols, one.symbols
            played += every == 1
            watch = Advances(other, s)
            model = NearModel(other, s, tune, G, late)
            models.append(model)
            other.rte_call = True
            latch = other.pending_bits()
            apart, ends = [], []

            def mine(mu, address, size, data):
                apart.append(len(other.mfp))

            def end(mu, address, size, data):
                ends.append((len(other.psg), len(other.mfp) + 1))
            for label in ("ymxr_pnmask", "ymxr_pndrop", "ymxr_pnload", "ymxr_pnback",
                          "ymxr_pnstop", "ymxr_pnfall", "ymxr_pncount", "ymxr_pnstart"):
                # the last four are only there with the deferred start
                if label in s:
                    other.mu.hook_add(UC_HOOK_CODE, mine, begin=CODE + s[label],
                                      end=CODE + s[label])
            other.mu.hook_add(UC_HOOK_CODE, end, begin=CODE + s["ymxr_pnback"],
                              end=CODE + s["ymxr_pnback"])
            # The cost of the play call. The code of A is ymxr_pntest and
            # ymxr_pnact. Its run is the cycles in other code from the entry
            # of ymxr_pnact to ymxr_pnback.
            meter = CallCycles(test_dtx, other, CODE + s["ymxr_pntest"], CODE + s["ymxr_pntab"])
            marks = []

            def act_at(mu, address, size, data):
                mark = meter.at(address)
                if mark is not None:
                    marks.append(mark)
            for label in ("ymxr_pnact", "ymxr_pnback"):
                other.mu.hook_add(UC_HOOK_CODE, act_at, begin=CODE + s[label],
                                  end=CODE + s[label])
            base = s.get("ymxr_base", 0) + 32768

            def call_of(label):
                return b"\x4e\xac" + struct.pack(">H", (s[label] - base) & 0xFFFF) \
                    if label in s else None
            at_once = call_of("ymxr_pnatonce")
            tests = {call_of("ymxr_pnhalt"): "h", call_of("ymxr_pnswitch"): "s", at_once: "s"}
            tailn, tail = call_of("ymxr_ptailn"), call_of("ymxr_ptail")
            counts = [BUFFERED_WS + equate(f, s) for f in ("WS_NACT", "WS_NARM")]
            npass = BUFFERED_WS + equate("WS_NPASS", s) if "ymxr_ptailn" in s else None
            code_at = equate("BS_CODE", s)
            # the installer of an effect and its late routine, which a link
            # leaves out for an effect without a deferred start
            armed_of = [(CODE + m.symbols["ymxr_inst%d" % e] + equate("INST_VEC", m.symbols))
                        if "ymxr_inst%d" % e in m.symbols else None
                        for m in (one, other) for e in range(4)]
            routines = [CODE + s["ymxr_late%d" % e] if "ymxr_late%d" % e in s else None
                        for e in range(4)]

            def code():
                slot = BUFFERED_RING + other.word(BUFFERED_HEAD + 8)
                if not other.long(slot):
                    return b""                  # the frame of the end
                end = watch.ends.get(slot, slot + code_at)
                return bytes(other.mu.mem_read(slot + code_at, max(0, end - slot - code_at)))

            def head(c):
                said, i = [], 0
                while c[i:i + 4] in tests:
                    said.append((tests[c[i:i + 4]], c[i + 5] >> 3, c[i:i + 4] == at_once))
                    i += 6
                return said

            def armed(c):
                # For each effect whose start this frame arms with a test of
                # the count, its m_s.
                found, at = {}, c.find(tailn) if tailn else -1
                while at >= 0:
                    if at % 2 == 0:
                        found[c[at + 24] >> 3] = c[at + 25]
                    at = c.find(tailn, at + 1)
                return found

            def passes(e):
                return other.byte(npass + (TIMER[e]["vector"] >> 2 & 9))

            def to_come(m, kind, e):
                # whether the event of a test is still to come on machine m
                t = TIMER[e]
                if kind == "h":
                    return bool(m.byte(t["ctrl"]) & 7 << t["shift"])
                return m.long(t["vector"]) != m.long(armed_of[4 * (m is other) + e])

            def timer_writes(e, writes):
                # the writes to the control, data and pending registers of
                # effect e, which are those of an installer that the core can
                # leave to the late routine
                t = TIMER[e]
                return [w for w in writes if w[0] in (t["ctrl"], t["data"], t["ier"] + 4)]

            def shared_free(writes, pending):
                # Timers C and D share a control register. If the late routine
                # makes the writes of an installer, the bits of that effect
                # differ on the two machines until its last timeout.
                mask = 0xFF
                for e in pending:
                    if TIMER[e]["ctrl"] == 0xFFFFFA1D:
                        mask &= ~(0x0F << TIMER[e]["shift"]) & 0xFF
                if mask == 0xFF:
                    return list(writes)
                return [(a, v & mask) if a == 0xFFFFFA1D else (a, v) for a, v in writes]
            listed = tune.claim_list is not None
            tr = Timers.of_machine(one, tune.effects, claims_of(one, BUFFERED_WS, r, listed))
            tb = Timers.of_machine(other, tune.effects, claims_of(other, BUFFERED_WS, s, listed))
            one.timers, other.timers, model.timers = tr, tb, tb
            tr.apply(one.mfp)
            tb.apply(other.mfp)
            while watch.advance(name):
                pass
            wrote, frame, fired_was, kept, armt = None, 0, None, [], {}
            level6 = False
            gone = 0                        # the frames whose test acts, for -neara
            near_tails = 0                  # ticks for an armed start (-neart)
            # by effect, the writes of the late routine
            due = {}
            for frame in range(most):
                if frame % every == 0:
                    for _ in range(every):
                        watch.advance(name)
                flipped = watch.patch(name) if frame % 8 == 7 else None
                model.clock = model.play_at(frame)
                was = [other.byte(at) for at in counts]
                fired = [0, 0, 0, 0]
                into = fired_was if fired_was is not None else [0, 0, 0, 0]
                said = head(code())
                n["tested"] += bool(said)
                acting = [(k, e, v) for k, e, v in said if to_come(other, k, e)]
                for k, e, v in said:
                    if to_come(one, k, e) != to_come(other, k, e):
                        wrote = "frame %d, effect %d: the %s to come on one machine alone" % (
                            frame, e, "halt" if k == "h" else "switch")
                if wrote:
                    break
                first_psg, first_mfp = [], []
                # the armed starts whose tick has come, and the tick that is
                # pending at the call
                caught = next((e for e, _, _, held in kept if held), None)
                came = [e for e, m_s in armt.items() if (passes(e) - m_s) & 0xFF < 128]
                if caught is None and sorted(came) != sorted({e for e, _, _, _ in kept}):
                    wrote = "frame %d: the pass counts have the ticks of effects %r come, and" \
                        " the rig %r" % (frame, sorted(came), sorted({k[0] for k in kept}))
                    break
                # The call comes at its normal time. With -neara it comes at
                # the tick of the effect with the event, which is then
                # pending, after the ticks before it have run on both
                # machines.
                at, sr, latched = 0.0, 0x2000, None
                if acting:
                    gone += 1
                    e = acting[0][1]
                    if acts and gone % 2 == 0 and len(acting) == 1 and not kept \
                            and tb.live(e) and tb.phase[e] < G and tr.phase[e] == tb.phase[e] \
                            and not any(tb.live(i) and tb.phase[i] < tb.phase[e] for i in armt):
                        latched, at, sr = e, tb.phase[e], 0x2600
                    elif not level6 and not acts:
                        level6, sr = True, 0x2600
                        n["level6"] += 1
                while latched is not None:
                    i, j = tb.soonest(at), tr.soonest(at)
                    if i is None and j is None:
                        break
                    if i != j or tb.phase[i] != tr.phase[j]:
                        wrote = "frame %d, before the latched tick: the buffered timer's tick" \
                            " of effect %s, and the plain timer's of %s" % (frame, i, j)
                        break
                    tb.fire_next(i, at)
                    tr.fire_next(i, at)
                    one.interrupt(TIMER[i]["vector"])
                    other.interrupt(TIMER[i]["vector"])
                    ticks += 1
                    into[i] += 1
                    model.ticked[i] = at - tb.now
                    n["before"] += 1
                    if (one.psg, one.mfp) != (other.psg, other.mfp):
                        wrote = "frame %d, a tick of effect %d before the latched tick: %r" \
                            " against %r" % (frame, i, (one.psg, one.mfp),
                                             (other.psg, other.mfp))
                        break
                    tr.apply(one.mfp)
                    tb.apply(other.mfp)
                if wrote:
                    break
                # the ticks of each event on the plain machine, first the one
                # that is pending
                event_psg, event_mfp, later, last = [], [], {}, {}
                halts, runs_all = {}, 0
                # for each effect the tick of a switch whose writes the call
                # makes: from the test, or the pending tick at its time
                moved = {}
                for k, e, v in acting:
                    runs, time = 0, 0.0
                    # the latest time for the tick of the event: G after the
                    # call, plus the shift of the timer from the ticks of the
                    # model
                    bound = at + G + max(0.0, model.shift[e] / 65536.0)
                    while to_come(one, k, e):
                        if runs == 32:
                            wrote = "frame %d, effect %d: the event past 32 ticks" % (frame, e)
                            break
                        if latched == e and runs == 0:
                            assert tr.fire_next(e, at + 1)
                            time = tr.now
                        elif k == "h" or v:
                            # The time of the tick before it is moved to the
                            # call. This is done for a halt, and for a switch
                            # if the call makes the writes of the installer.
                            # The timers of both machines then start at the
                            # call.
                            time = time + tr.period(e) if runs else tr.phase[e]
                            if not tr.live(e) or time > bound:
                                wrote = "frame %d, effect %d: the %s's tick past G" % (
                                    frame, e, "halt" if k == "h" else "switch")
                                break
                            tr.fire_now(e, at)
                        else:
                            if not tr.fire_next(e, bound + 1):
                                wrote = "frame %d, effect %d: the switch's tick past G" % (
                                    frame, e)
                                break
                            time = tr.now
                        one.interrupt(TIMER[e]["vector"])
                        runs += 1
                        ticks += 1
                        into[e] += 1
                        # the ticks after a switch whose writes the call makes
                        # come after the call
                        last[e] = at if k == "s" and v else max(last.get(e, 0.0), time)
                        event_psg += one.psg
                        if k == "s" and (v or latched == e) and not to_come(one, k, e):
                            moved[e] = time
                            n["once"] += v
                        if k == "s" and not v and not to_come(one, k, e) \
                                and not (latched == e and runs == 1):
                            later[e] = timer_writes(e, one.mfp)
                            event_mfp += [w for w in one.mfp if w not in later[e]]
                        else:
                            event_mfp += one.mfp
                        if k == "h" and not to_come(one, k, e):
                            halts[e] = time
                        tr.apply(one.mfp)
                    if wrote:
                        break
                    n["performed"] += runs
                    runs_all += runs
                if wrote:
                    break
                tr.now = at
                if latched is not None:
                    n["latched"] += 1
                    latch(latched)
                    assert tb.fire_next(latched, at + 1)
                tb.now = at
                del apart[:]
                del ends[:]
                del marks[:]
                if said:
                    meter.start()
                shared_was = other.byte(0xFFFFFA1D)
                then = other.call("play", a0=BUFFERED_WS, sr=sr)
                if said:
                    spent = meter.stop()
                    case = "done" if not acting else "latched" if latched is not None \
                        else "one" if runs_all == len(acting) else "more"
                    cost[case].append(spent)
                    if case == "one":
                        cost["tests"].setdefault(len(acting), []).append(spent)
                    if case == "one" and len(acting) == 1 and len(marks) == 2:
                        (c0, i0), (c1, i1) = marks
                        kind = "halt" if acting[0][0] == "h" else "switch"
                        cost[kind + " code"].append(meter.inside)
                        cost[kind + " run"].append(c1 - c0 - (i1 - i0))
                n["acting"] += len(acting)
                now = [other.byte(at_) for at_ in counts]
                delta = [(b - a) & 0xFF for a, b in zip(was, now)]
                n["started"] += delta[1]
                if delta[0] != len(acting):
                    wrote = "frame %d: the core's acts %d, and the rig's %d" % (
                        frame, delta[0], len(acting))
                elif caught is None and delta[1] != len(came):
                    wrote = "frame %d: the call makes %d starts at play, and the ticks of %d" \
                        " armings have come" % (frame, delta[1], len(came))
                elif caught is not None and delta[1]:
                    wrote = "frame %d: the arming makes the start at play, and the tick of" \
                        " effect %d is latched at the call" % (frame, caught)
                # For the model, each halt that the call did is at the time of
                # that on the plain machine, at most G after the call. A
                # handler that the model does not follow halts at an
                # instruction that it does not watch.
                for e, time in halts.items():
                    if model.times[e]:
                        model.times[e][-1] = model.clock + int(round(time * 65536))
                # the ticks of the frame begin at its call, and for each
                # effect after the last tick that the call did
                model.ends[frame] = {e: max(int(at * 65536), int(last.get(e, -1) * 65536) + 1)
                                     for e in range(4)}
                if fired_was is not None and not wrote:
                    wrote = model.check(frame - 1, fired_was)
                if wrote:
                    break
                wrote = model.before(frame, tr)
                if wrote:
                    break
                lines = []
                model.slip(frame, at)
                # after the ticks for the events of the call
                modes = list(tr.mode)
                model.rows(frame, lines)
                for line in lines if every == 1 else []:
                    print("%-40s %s" % (name[:40], line))
                first = one.call("play", a0=BUFFERED_WS)
                calls = (list(one.psg), list(one.mfp))
                late_psg, late_mfp = [], []
                for e, _, _, held in kept if came else ():
                    one.interrupt(TIMER[e]["vector"])
                    late_psg += one.psg
                    late_mfp += one.mfp
                expected = first_psg + event_psg + calls[0]
                if flipped is not None:
                    count, was_word, now_word = flipped
                    at_ = len(expected) - count
                    assert expected[at_] == was_word, "%s frame %d: the block's first word" \
                        " %r, and the plain core writes %r" % (name, frame, was_word,
                                                                expected[at_])
                    expected[at_] = now_word
                split = ends[-1] if ends else (0, 0)
                theirs = [w for i, w in enumerate(other.mfp) if i not in apart]
                cut = split[1] - sum(1 for i in apart if i < split[1])
                pending = [e for e in due] + [e for e in later]
                frame_mine = shared_free(theirs[cut:], pending)
                frame_theirs = shared_free(calls[1], pending)
                n["shared"] += frame_mine == frame_theirs and theirs[cut:] != calls[1]
                # The bits that shared_free leaves out. If the switch of a
                # timer is still to come, its bits must keep their value from
                # before the call, because the late routine writes the select
                # of the switch at the tick of the timer, up to G after the
                # call (#473, decision 28).
                kept_bits = 0
                for e in pending:
                    if TIMER[e]["ctrl"] == 0xFFFFFA1D:
                        kept_bits |= 0x0F << TIMER[e]["shift"]
                for a_, v_ in theirs[cut:] if kept_bits else ():
                    if a_ == 0xFFFFFA1D and (v_ ^ shared_was) & kept_bits:
                        wrote = "frame %d: $FFFFFA1D written %02X, the bits %02X of a switch" \
                            " to come %02X before the call" % (frame, v_, kept_bits,
                                                               shared_was & kept_bits)
                if wrote:
                    break
                multiset = came or any(latched == e for _, e, _ in acting)
                if came:
                    n["multisets"] += 1
                    for e in came:
                        model.performs[e].append(0.0)
                    mine_all = (sorted([w for k in kept for w in k[1]] + other.psg),
                                sorted([w for k in kept for w in k[2]] + theirs))
                    theirs_all = (sorted(expected + late_psg),
                                  sorted(first_mfp + event_mfp + calls[1] + late_mfp))
                    # Only the control registers are compared. A data register
                    # reads as the count of the timer (Machine._count), and
                    # the handlers of the two cores are at different
                    # addresses. The ticks after the frame test which handler
                    # a vector has.
                    state = [one.byte(t["ctrl"]) == other.byte(t["ctrl"]) for t in TIMER]
                    if (first, theirs_all) != (then, mine_all) or not all(state):
                        wrote = "frame %d, the start made at play: %r against %r, the" \
                            " control registers alike %r" % (
                                frame, (first, theirs_all), (then, mine_all), state)
                        break
                elif (first, expected) != (then, other.psg) \
                        or frame_mine != frame_theirs:
                    wrote = "frame %d: %r against %r" % (
                        frame, (first, expected[:8], calls[1][:8]),
                        (then, other.psg[:8], theirs[cut:][:8]))
                    break
                else:
                    mine_ev, theirs_ev = theirs[:cut], first_mfp + event_mfp
                    if multiset:
                        n["multisets"] += 1
                        mine_ev, theirs_ev = sorted(mine_ev), sorted(theirs_ev)
                    if mine_ev != theirs_ev:
                        wrote = "frame %d: the ticks the call performs write %r, and the" \
                            " plain machine's %r" % (frame, mine_ev[:8], theirs_ev[:8])
                        break
                kept, armt = [], {}
                # the late routines to which the call has set a vector
                for e in later:
                    if other.long(TIMER[e]["vector"]) != routines[e]:
                        wrote = "frame %d, effect %d: the vector at %x, not the late" \
                            " routine's" % (frame, e, other.long(TIMER[e]["vector"]))
                        break
                    due[e] = later[e]
                    n["routines"] += 1
                    by_effect[e] += 1
                if wrote:
                    break
                copied = copy_differs(tune, one, r, other, s)
                if copied:
                    wrote = "frame %d: %s" % (frame, copied)
                    break
                if first == 0xFFFFFFFF and (calls[0] or calls[1]):
                    wrote = "frame %d, past the end of the tune: the plain player writes" \
                        " %r %r" % (frame, calls[0][:6], calls[1][:6])
                    break
                past += first == 0xFFFFFFFF and every == 1
                restarts, fields = list(tb.restarts), list(tb.mode)
                tb.now = at
                tb.apply(other.mfp)
                for e in came:
                    wrote = wrote or model.at_play(frame, e, fields[e], restarts[e])
                if wrote:
                    break
                tr.now = at
                again, before = list(tr.restarts), list(model.shift)
                tr.apply(calls[1])
                if came:
                    tr.apply(late_mfp)
                if caught is not None:
                    # The tick that is pending at the call. The buffered
                    # machine runs it when the call returns, through the
                    # vector that the call leaves, unless the call has cleared
                    # it. The plain machine runs it after its call, with the
                    # start pending, and makes the switch at that tick.
                    e = caught
                    mine = None
                    if latch.acknowledge(e):
                        other.interrupt(TIMER[e]["vector"])
                        mine = (list(other.psg), list(other.mfp))
                    one.interrupt(TIMER[e]["vector"])
                    theirs_ = (list(one.psg), list(one.mfp))
                    n["caught"] += 1
                    ticks += 1
                    if mine != theirs_:
                        wrote = "frame %d, the tick of effect %d latched at the call: %r" \
                            " against the plain machine's %r" % (frame, e, mine, theirs_)
                        break
                    tb.apply(mine[1])
                    tr.apply(theirs_[1])
                model.wait = at
                model.started(frame, at, restarts)
                # a switch whose writes the call makes, on a timer that the
                # writes of the frame leave running: its ticks come before
                # those of the model, by the time from the call to the tick of
                # the switch
                for e, time in moved.items():
                    farthest = max(farthest, time - at)
                    if tr.restarts[e] == again[e]:
                        model.shift[e] = before[e] + int(round((at - time) * 65536))
                model.scaled(frame, modes, [a != b for a, b in zip(tr.restarts, again)])
                wrote = model.follow([tr.period(e) for e in range(4)])
                if wrote:
                    break
                # The next frame. Its call is on time if arming a start writes
                # the hook without the test. A tick for an armed start with
                # ymxr_ptailn is kept until after the call of the plain
                # machine.
                c = code()
                if late and (frame + 1) % 2 and tail and tail in c:
                    model.calm.add(frame + 1)
                    n["calm"] += 1
                armt = armed(c)
                n["tails"] += len(armt)
                clocks = (model.play_at(frame + 1) - model.play_at(frame)) / 65536.0
                while not wrote:
                    i = tb.soonest(clocks)
                    if i is not None and other.long(TIMER[i]["vector"]) == routines[i]:
                        tb.fire_next(i, clocks)
                        meter.start()
                        other.interrupt(TIMER[i]["vector"])
                        spent = meter.stop() + ENTRY
                        n["late"] += 1
                        made = [w for w in other.mfp if w[0] != TIMER[i]["ier"] + 8]
                        last_one = other.long(TIMER[i]["vector"]) != routines[i]
                        cost["late" if last_one else "off"].append(spent)
                        want = due.pop(i) if last_one else []
                        others = [x for x in range(4) if x != i]
                        n["shared"] += made != want and shared_free(made, others) == \
                            shared_free(want, others)
                        if other.psg or shared_free(made, others) != shared_free(want, others):
                            wrote = "frame %d, effect %d: the late routine writes %r %r," \
                                " and the plain machine's installer %r" % (
                                    frame, i, other.psg, made, want)
                            break
                        tb.apply(other.mfp)
                        continue
                    j = tr.soonest(clocks)
                    if i is None and j is None:
                        break
                    if i != j or tb.phase[i] != tr.phase[j]:
                        wrote = "frame %d: the buffered timer's tick of effect %s at %s, and" \
                            " the plain timer's of %s at %s" % (
                                frame, i, i is not None and tb.phase[i], j,
                                j is not None and tr.phase[j])
                        break
                    tb.fire_next(i, clocks)
                    tr.fire_next(i, clocks)
                    # the planned time of the next call is f times L after
                    # that of frame 0, and the call comes then or later
                    past_plan = tb.now - (clocks - model.lateness(frame + 1))
                    near_tail = i in armt and past_plan >= -G
                    model.ticked[i] = clocks - tb.now
                    fired[i] += 1
                    if near_tail and tails and len(armt) == 1 and not kept:
                        near_tails += 1
                        if near_tails % 2 == 0:
                            # with -neart the tick is pending, and the call
                            # finds a pass count below m_s
                            latch(i)
                            kept.append((i, [], [], True))
                            continue
                    count = passes(i) if i in armt else None
                    other.interrupt(TIMER[i]["vector"])
                    ticks += 1
                    if near_tail and (count != armt[i] == passes(i)
                                      or any(k[0] == i for k in kept)):
                        kept.append((i, list(other.psg), list(other.mfp), False))
                        tb.apply(other.mfp)
                        continue
                    one.interrupt(TIMER[i]["vector"])
                    if (one.psg, one.mfp) != (other.psg, other.mfp):
                        wrote = "frame %d, a tick of effect %d: %r against %r" % (
                            frame, i, (one.psg, one.mfp), (other.psg, other.mfp))
                        break
                    tr.apply(one.mfp)
                    tb.apply(other.mfp)
                if wrote:
                    break
                if due:
                    wrote = "frame %d: the late routine of effect %d past the frame" % (
                        frame, next(iter(due)))
                    break
                tb.shift(clocks)
                tr.shift(clocks)
                fired_was = fired
            if not wrote and watch.empty:
                wrote = "%d play calls found the ring empty" % watch.empty
            if wrote and any(f <= frame for f, _, _, _ in model.outside):
                f, e, shift, h = next(x for x in model.outside if x[0] <= frame)
                explained.append("%s: a start in frame %d, effect %d, %.1f cycles late, its"
                                 " halt outside frame %d and G past its call; then %s" % (
                                     name, f, e, shift, h, wrote))
                n["explained"] += 1
                wrote = None
                break
            named = [int(e) for e in re.findall(r"effects? \[?(\d)", wrote or "")]
            slips = [x for x in model.slipped if not named or x[1] in named]
            if wrote and slips:
                explained.append("%s: a row in frame %d, effect %d, on the other side of a tick"
                                 " than the model has it; then %s" % (
                                     (name,) + slips[0] + (wrote,)))
                n["explained"] += 1
                wrote = None
                break
            if wrote:
                failed.append(name)
                print("%-40s the advance every %d frames, %s" % (name[:40], every, wrote))
                break
    shutil.rmtree(work, ignore_errors=True)
    for line in explained[:8]:
        print("run ended: " + line)
    print("G %d: %s" % (G, near_cost(cost)))
    if failed:
        raise SystemExit("-near: %s" % ", ".join(failed))
    late_halts = sum(one.late_halts for one in models)
    past_band = sum(one.past_band for one in models)
    outside = sum(len(one.outside) for one in models)
    return ("G %d%s%s: %d tunes, %d left out, %d ticks; %d frames with a test, %d tests whose"
            " event is to come, %d ticks the calls performed, %d of them latched, %d ticks"
            " before a latched tick, %d calls at level 6; %d late routines, of effects A,"
            " D, B and C %s, %d timeouts of them, %d frames whose shared control register"
            " differs by a select to come; %d armings whose tail tests the pass count, %d of"
            " their ticks latched at the call, %d starts made at play, the halts of %d of them"
            " the model's, %d frames compared as multisets; %d calls kept on time for an"
            " arming's hook; %d switches with the writes at play, their timer's later ticks"
            " up to %.1f cycles before the model's; %d halts of a late start,"
            " %d of them near and more than G after the call, %d outside the frame and G"
            " past its call, %d runs ended there; each frame and each tick play as the"
            " plain player whose event's ticks came up to G earlier, and the core's count"
            " of acts is the rig's; %d frames past the end of a tune report -1; %s" % (
                G, ", the odd calls G / 2 late" if late else "",
                ", every second act's tick latched" if acts else
                ", every second arming's tick latched" if tails else "",
                played, left, ticks, n["tested"], n["acting"], n["performed"], n["latched"],
                n["before"], n["level6"], n["routines"],
                ", ".join(str(x) for x in by_effect), n["late"], n["shared"], n["tails"],
                n["caught"], n["started"], sum(one.at_plays for one in models),
                n["multisets"], n["calm"], n["once"], farthest, late_halts,
                past_band, outside, n["explained"], past, TickModel.summary(models)))


# The limits of -split (#473, decision 2): how many cycles above F the advance
# and the play call together may cost more than the plain call, for the mean
# and for the maximum of a tune. They are in cycles, because this extra cost
# depends on what the rows do. With a longer refill period the plain call is
# cheaper, and the extra cost is the same.
SPLIT_MEAN = 1000
SPLIT_MOST = 2700


# The tune on which -split measures F if the tunes of a run do not have a
# frame without code and without a register write. It is made once in a run
# (split_reference).
_SPLIT_REFERENCE = []


def split_reference():
    """Makes a tune that writes the mixer in row 0, and neither a register nor
    an effect in the 15 rows after it. Each frame after row 0 is therefore
    without code and without a register write, and -split measures F on
    these."""
    if not _SPLIT_REFERENCE:
        tune = effects_tune("frames without a write", 16, [], {})
        _SPLIT_REFERENCE.append(built("frames-without-a-write", tune)[0])
    return _SPLIT_REFERENCE[0]


def split_tune(path, work, plain, buffered, test_dtx):
    """Counts the cycles of the tune at path for -split, for at most
    buffered_frames frames, with an advance before each play call. Returns
    lists with an entry for each frame: the cycles of the plain call, of
    the advance and of the play call. Then come the extra cost over the
    plain call for each frame without code and without a register write in
    both cores, and the cycles of the play call for each frame whose code
    begins with a test of an event near its start (#473, decision 28). If
    buffered_pair leaves the tune out, the result is the reason.

    A frame of the plain core is without code if its call leaves the
    registers of the chip and the MFP, the vectors and the core. This must
    be tested, because without ticks a timer still runs in the plain core
    after its halt. The code of its frame then writes the handler, for
    example for a recut, while the slot of the buffered core does not have
    code."""
    pair = buffered_pair(path, work, plain, buffered, 1)
    if isinstance(pair, str):
        return pair
    _, one, other = pair
    plain, buffered = (one.code, one.symbols), (other.code, other.symbols)
    watch = Advances(other, buffered[1])
    if NEAR is not None:
        other.pending_bits()            # no tick is pending
    counters = (CyclesOn(test_dtx), CyclesOn(test_dtx))
    counters[0].attach(one)
    counters[1].attach(other)
    patched = []

    def patch(mu, access, address, size, value, data):
        patched.append(address)
    one.mu.hook_add(UC_HOOK_MEM_WRITE, patch, begin=0, end=0xFFF)
    one.mu.hook_add(UC_HOOK_MEM_WRITE, patch, begin=CODE, end=CODE + len(plain[0]) - 1)

    def spent(c, m, call):
        c._settle(None)
        before = c.cycles
        d0 = m.call(call, a0=BUFFERED_WS)
        c._settle(None)
        return d0, c.cycles - before

    empty = buffered[1]["BS_CODE"] + 2          # a slot whose code is jmp (a5)
    # the call of a test, jsr d16(a4) (buffer.S, ymxr_bnmove)
    base = buffered[1].get("ymxr_base", 0) + 32768
    tests = [b"\x4e\xac" + struct.pack(">H", (buffered[1][label] - base) & 0xFFFF)
             for label in ("ymxr_pnhalt", "ymxr_pnswitch") if label in buffered[1]]
    plays, advances, rings, fixed, tested = [], [], [], [], []
    for _ in range(buffered_frames()):
        watch.largest = 0
        _, a = spent(counters[1], other, "advance")
        slot = BUFFERED_RING + other.word(BUFFERED_HEAD + 8)
        test = bytes(other.mu.mem_read(slot + buffered[1]["BS_CODE"], 4)) in tests
        patched.clear()
        d0, p = spent(counters[0], one, "play")
        _, b = spent(counters[1], other, "play")
        if d0 == 0xFFFFFFFF:
            break
        plays.append(p)
        advances.append(a)
        rings.append(b)
        if watch.largest == empty and not (one.psg or one.mfp or patched):
            fixed.append(a + b - p)
        if test:
            tested.append(b)
    return plays, advances, rings, fixed, tested


def split_runs(names):
    """Compares the cycles of the buffered player's advance and play call with
    those of the plain play call (-split), which is check 3 of #473. It
    runs on the emulated 68000 without ticks. The tunes are those of
    buffered_names, for at most buffered_frames frames, with an advance
    before each play call. With -hostc, L in the header is 0, or L0 with
    -hostcl. Without ticks, the times of the play calls do not change the
    cycles.

    The line for a tune has the cycles of the plain call, the advance, and
    the play call, each as the mean and the maximum, and the extra cost of
    the last two together over the plain call. After the tunes come:

    - F, the fixed part of the extra cost. This is the lowest extra cost of
      a frame without code and without a register write, measured on the
      tunes, or on the tune of split_reference if they do not have such a
      frame.
    - With -near, the maximum and the mean of the play call in the frames
      whose code begins with a test, each of which does its event at play.
    - Each tune whose extra cost is more than F + SPLIT_MEAN cycles on
      average, or F + SPLIT_MOST at most. The run then fails.
    - The tunes with the highest extra cost, on average and at most.
    - A line for each tune in the form of the tables for a buffered core in
      performance.md: the frames, and then the plain call, the play call
      and the advance, each as the mean and the maximum. The cell for the
      core has the switches of the run, with -periodQ from YMXR_FLAGS, or
      "plain".

    If a table in the sections A buffered core or A period multiple has a
    line for the tune on the same core, its frames must be the same, and
    its cycles within CYCLES_WITHIN. If the run has such a line, F in A
    buffered core must also be within CYCLES_WITHIN of that of the run.
    Otherwise the run fails."""
    sys.path.insert(0, os.path.join(DTX_REPO, "68k", "test", "emu"))
    import test_dtx
    with_movep(test_dtx)
    plain, buffered = buffered_builds()
    periods = [f for f in os.environ.get("YMXR_FLAGS", "").split()
               if re.match(r"-period\d+$", f)]
    core = " ".join((["-abs"] if not PCREL else []) + (["-defer"] if DEFER else [])
                    + (["-map"] if MAP else []) + periods) or "plain"
    text = read_doc()
    said = {}
    said_f = int(doc_row(text, "Split limit", "`-split`")[0])
    for heading in ("## A buffered core", "## A period multiple"):
        section = text[text.index(heading):]
        section = section[:section.find("\n## ", 5)]
        # a row in the table of a buffered core: the cell for the core is
        # plain, or has the switches of the run
        for row in re.findall(r"^\| ([^|]+) \| (plain|-[^|]+) \|((?: [\d,]+ \|){7})$",
                              section, re.M):
            said[(row[0], row[1])] = [int(f.replace(",", "")) for f in row[2].split("|")
                                      if f.strip()]
    lines, differ = [], []
    work = tempfile.mkdtemp(prefix="ymxr-split")
    print("%-34s %6s %6s %6s %6s %6s %6s %6s %6s" % (
        "tune", "plain", "most", "adv", "most", "play", "most", "sum", "most"))
    tunes, left, fixed, tested = [], 0, [], []
    runs = in_parts(lambda path, work: split_tune(path, work, plain, buffered, test_dtx),
                    names, work)
    for path, run in zip(names, runs):
        name = os.path.basename(path)
        if isinstance(run, str):
            print("%-34s left out: %s" % (name[:34], run))
            left += 1
            continue
        plays, advances, rings, frames, tests = run
        fixed += frames
        tested += tests
        if not plays:
            continue
        n = len(plays)
        both = [a + b for a, b in zip(advances, rings)]
        tunes.append((name, sum(plays) / n, max(plays), sum(both) / n, max(both)))
        print("%-34s %6.0f %6d %6.0f %6d %6.0f %6d %5.1f%% %5.1f%%" % (
            name[:34], sum(plays) / n, max(plays), sum(advances) / n, max(advances),
            sum(rings) / n, max(rings), 100 * (sum(both) / sum(plays) - 1),
            100 * (max(both) / max(plays) - 1)))
        counted = [n] + [f(v) for v in (plays, rings, advances)
                         for f in (lambda v: round(sum(v) / n), max)]
        stem = os.path.splitext(name)[0]
        lines.append("| %s | %s | %s |" % (stem, core, " | ".join("{:,}".format(c)
                                                                 for c in counted)))
        doc = said.get((stem, core))
        if doc is not None and not (doc[0] == counted[0] and near(doc[1:], counted[1:])):
            differ.append(stem)
    measured = "the tunes"
    if not fixed:
        reference = split_reference()
        fixed = split_tune(reference, work, plain, buffered, test_dtx)[3]
        measured = os.path.basename(reference)
    shutil.rmtree(work, ignore_errors=True)
    assert fixed, "-split: no frame without code and without a register write, to measure F"
    f = min(fixed)
    print("F: %d cycles, the least over %d frames of %s without code and without a register"
          " write, the most %d" % (f, len(fixed), measured, max(fixed)))
    if any((os.path.splitext(t[0])[0], core) in said for t in tunes) and not near(said_f, f):
        differ.append("F")
        print("performance.md lists F as %d cycles, measured %d" % (said_f, f))
    if NEAR is not None:
        print("G %d: the play call in %d frames with a test, %d cycles at most, %.0f on"
              " average" % (NEAR[0], len(tested), max(tested or [0]),
                            sum(tested) / max(1, len(tested))))
    past = []
    for how, above, extra in (
            ("on average", SPLIT_MEAN, {t[0]: t[3] - t[1] - f for t in tunes}),
            ("at most", SPLIT_MOST, {t[0]: t[4] - t[2] - f for t in tunes})):
        for name, over in extra.items():
            if over > above:
                past.append(name)
                print("%-34s %.0f cycles above F %s, and the limit is %d" % (
                    name[:34], over, how, above))
        if extra:
            highest = max(extra, key=extra.get)
            print("the highest %s is %s, %.0f cycles above F" % (
                how, highest, extra[highest]))
    summary = ("%d tunes, %d left out, F %d cycles: %d within F + %d cycles on average"
               " and F + %d at most" % (len(tunes), left, f, len(tunes) - len(set(past)),
                                        SPLIT_MEAN, SPLIT_MOST))
    print("\n".join(lines))
    for stem in differ:
        if stem != "F":
            print("performance.md reads %s as %s, and the run counts %s" % (
                stem, said[(stem, core)],
                next(l for l in lines if l.startswith("| %s |" % stem))))
    if differ:
        raise SystemExit("-split: %s; %s differ from performance.md" % (
            summary, ", ".join(differ)))
    if past:
        raise SystemExit("-split: %s; over the limit: %s" % (
            summary, ", ".join(sorted(set(past)))))
    return summary


def main():
    flags_check()
    if "-mixed-clock" in sys.argv:
        print(mixed_clock())
        return
    if "-clock" in sys.argv:
        print(clock())
        return
    if "-cost" in sys.argv:
        print(monitor_runs())
        return
    if "-xpatch" in sys.argv:
        print(xpatch())
        return
    if "-ring" in sys.argv:
        print(ring_runs([a for a in sys.argv[1:] if not a.startswith("-")]))
        return
    # the number for -corpus and -generated and the seed for -seed can be in
    # the flag or in the next argument
    argv = list(sys.argv[1:])
    for flag in ("-corpus", "-generated", "-seed"):
        at = argv.index(flag) if flag in argv else -1
        if 0 <= at < len(argv) - 1 and argv[at + 1].isdigit():
            argv[at:at + 2] = [flag + argv[at + 1]]
    args = [a for a in argv if not a.startswith("-")]
    count = "-cycles" in sys.argv
    parts = "-refill" in sys.argv
    real = "-hatari" in sys.argv
    stub = "-stub" in sys.argv
    kit = "-kit" in sys.argv
    global PCREL, FILE
    PCREL = "-abs" not in sys.argv
    perf = PERF
    wide = next((a for a in argv if a.startswith("-corpus")), None)
    picked = next((a for a in sys.argv[1:] if a.startswith("-only")), None)
    only = None
    if picked is not None:
        only = picked[len("-only"):].split(",")
        unknown = [name for name in only if name not in CHECKS]
        if unknown:
            raise SystemExit("-only reads the names %s and not %s"
                             % (", ".join(CHECKS), ", ".join(unknown)))
    parted = next((a for a in sys.argv[1:] if a.startswith("-j")), None)
    if parted is not None:
        said = parted[len("-j"):]
        if not said.isdigit() or int(said) < 1:
            raise SystemExit("-j reads a count of 1 or more and not " + said)
        global JOBS
        JOBS = int(said)
    capped = next((a for a in sys.argv[1:] if a.startswith("-frames")), None)
    if capped is not None:
        said = capped[len("-frames"):]
        if not said.isdigit() or int(said) < 1:
            raise SystemExit("-frames reads a count of 1 or more and not " + said)
        global MOST_FRAMES
        MOST_FRAMES = int(said)
    length = next((a for a in sys.argv[1:] if a.startswith("-length")), None)
    if length is not None:
        said = length[len("-length"):]
        try:
            cycles = float(said)
        except ValueError:
            cycles = 0
        if not 1 <= cycles < 65536 * 64:
            raise SystemExit("-length reads a frame's length in MFP cycles and not " + said)
        global HOST_LENGTH
        HOST_LENGTH = cycles
    hostc = next((a for a in sys.argv[1:] if a.startswith("-hostc")), None)
    if hostc is not None:
        said = hostc[len("-hostc"):]
        if said not in ("", "l", "200", "l200"):
            raise SystemExit("-hostc reads l, 200 or l200 after it and not " + said)
        if length is not None:
            raise SystemExit("-hostc places the play calls, and -length with it")
        global HOST_C
        HOST_C = (said.startswith("l"), said.endswith("200"))
    near_flag = next((a for a in sys.argv[1:] if a.startswith("-near")), None)
    if near_flag is not None:
        said = re.match(r"-near([jat]?)(\d*)$", near_flag)
        if said is None or said.group(2) and not 1 <= int(said.group(2)) <= 32767:
            raise SystemExit("-near reads j, a or t, then G from 1 to 32,767, and not "
                             + near_flag)
        if hostc is not None or not {"-ticked", "-split"} & set(sys.argv):
            raise SystemExit("-near runs with -ticked or -split, and without -hostc")
        global NEAR
        NEAR = (int(said.group(2) or 2048), said.group(1) == "j", said.group(1) == "a",
                said.group(1) == "t")
    timed = next((a for a in sys.argv[1:] if a.startswith("-timed")), None)
    if timed is not None:
        said = timed[len("-timed"):]
        if said and (not said.isdigit() or int(said) < 1):
            raise SystemExit("-timed reads a count of 1 or more and not " + said)
        if near_flag is not None or hostc is not None:
            raise SystemExit("-timed runs without -near and -hostc")
        global TIMED_LINES
        TIMED_LINES = int(said or 0)
        sys.argv.append("-timed")
    drawn = next((a for a in argv if a.startswith("-generated")), None)
    seeded = next((a for a in argv if a.startswith("-seed")), None)
    if drawn is not None:
        drawing = drawn[len("-generated"):]
        if drawing and (not drawing.isdigit() or int(drawing) < 1):
            raise SystemExit("-generated reads a count of 1 or more and not " + drawing)
        if args or wide is not None or kit or only is not None:
            raise SystemExit("-generated plays the tunes it draws, without a tune named,"
                             " -corpus, -kit or -only")
    if seeded is not None:
        if drawn is None:
            raise SystemExit("-seed is read with -generated")
        if seeded[len("-seed"):] and not seeded[len("-seed"):].isdigit():
            raise SystemExit("-seed reads a whole number and not " + seeded[len("-seed"):])
    if kit:
        where = os.path.join(ROOT, "doc", "conformance", "tunes")
        tunes = args or sorted(os.path.join(where, f) for f in os.listdir(where)
                               if f.endswith(".ymxr"))
        # The binder and the reader must both reject the tune of the kit with
        # a wrong version (doc/conformance/README.md), so it does not have a
        # record to compare with. This is checked here, and the tune is left
        # out of those that are played.
        left = [one for one in tunes
                if os.path.basename(one) == "wrong-version.ymxr"]
        tunes = [one for one in tunes if one not in left]
        for one in left:
            with open(one, "rb") as f:
                file = f.read()
            said = spawned(
                [os.path.join(ROOT, "bin", "ymxr-trace"), "-silent"],
                input=file, capture_output=True)
            assert said.returncode != 0 and not said.stdout, \
                "%s: the reader read a tune of another version" % os.path.basename(one)
            assert bind(file, tempfile.mkdtemp(prefix="ymxr68")) is None, \
                "%s: the binder bound a tune of another version" % os.path.basename(one)
            print("%-45s the binder and the reader reject it"
                  % os.path.basename(one))
    elif wide is not None:
        said = wide[len("-corpus"):]
        if said and not said.isdigit():
            raise SystemExit("-corpus reads a count and not " + said)
        tunes = args or spread(int(said or CORPUS_TUNES))
    else:
        tunes = args or sorted(os.path.join(ROOT, "ym", "test", f)
                               for f in os.listdir(os.path.join(ROOT, "ym", "test"))
                               if f.endswith(".ym"))
        # No dump converts to a tune with a target of several registers, a
        # counted source, a deferred start, a mapping, a cut, or copy from
        # frame. A run on a real MFP therefore ends with tunes of the kit:
        # those of versions 4 to 6, the one with a deferred start, and those
        # of versions 10 to 14. Together with the dumps, these compare every
        # kind of handler with the same model as in the other runs, including
        # the counted handlers for one and for several columns and the lookup
        # handlers, and also the switches of the cores with the deferred start
        # and the lookup.
        if real and not args:
            tunes = tunes + [os.path.join(ROOT, "doc", "conformance", "tunes", one)
                             for one in ("voices.ymxr", "counted.ymxr",
                                         "envelope-counted.ymxr", "deferred.ymxr",
                                         "mapped.ymxr", "cut.ymxr", "cuts.ymxr",
                                         "copy-from-frame.ymxr", "sync.ymxr",
                                         "sync-targets.ymxr", "sync-volume.ymxr",
                                         "sync-even.ymxr", "sync-heads.ymxr",
                                         "sync-copies.ymxr", "sync-starts.ymxr",
                                         "sync-start-copies.ymxr")]
            # a hard sync whose period changes every four rows, together with
            # the rate of its timer (ym/square-sync)
            tunes.append(os.path.join(ROOT, "ym", "square-sync", "square-sync.ymxr"))
    defines = ["-dYMXR_PERF=1"] if perf else []
    if not PCREL:
        defines += ["-dYMXR_PCREL=0"]
    if LEAN:
        defines += ["-dYMXR_NEST=0", "-dYMXR_AEOI=1"]
    if DEFER:
        defines += [DEFER_ON]
    if MAP:
        defines += [MAP_ON]
    if CB:
        defines += [CB_ON]
    if LOOPS:
        defines += [LOOPS_ON]
    DEFINES[:] = defines
    code, symbols = placing(defines)
    for flag, run in (("-advance", advance_runs),
                      ("-ticked", ticked_runs if NEAR is None else near_runs),
                      ("-timed", timed_runs),
                      ("-masked", masked_runs),
                      ("-split", split_runs),
                      ("-blocks", blocks_runs),
                      ("-sfx", sfx_runs)):
        if flag in sys.argv:
            print(run(buffered_names(args, wide, swept=run is timed_runs)))
            return
    print("the player: %d bytes%s%s%s%s, the tune at $%X" % (
        len(code), ", the raster monitor in" if perf else "",
        ", the lean tick" if LEAN else "",
        ", the deferred start in" if DEFER else "",
        ", the lookup in" if MAP else "", FILE))
    if FILLS:
        print("the claims of the implicit timers filled in: %s (doc/claims.md 4.3)"
              % " ".join(FILLS))
    if drawn is not None:
        print(generated(int(drawing or GENERATED_TUNES),
                        int(seeded[len("-seed"):] or GENERATED_SEED) if seeded else GENERATED_SEED,
                        code, symbols))
        return
    # The checks and the tunes run through in_parts, each as a function
    # without arguments. With -jN they run in N processes, and their output is
    # that of a run in one process.
    items = []
    # The checks below use one tune of the list. This is the first one that
    # the converter can read, because a dump in another format is not part of
    # a run (convert). The run reports such dumps when it comes to them.
    opens = tempfile.mkdtemp()
    first = None
    for one in tunes:
        try:
            file, _ = convert(one, opens)
        except AnotherFormat:
            continue
        first = one
        break
    if first is not None:
        def wanted(name):
            return (only is None or name in only) and (not LINKED or name in LINKABLE)
        lookup = mapped_tunes() if wanted("cores") or wanted("sets") else None
        if wanted("cores"):
            def plain_core():
                name, size, _, ends, jumps = core(defines, first)
                print("the SNDH core of ymxr-sndh, %s: %d bytes, $60 kept and put back, %d"
                      " handler ends, %s" % (name, size, ends, jumps))
            items += [plain_core, lambda: print(
                "the SNDH core with the lookup in, %s: %d bytes, $60 kept and put back, the"
                " mapping sites as the table has them, %d lookup instances each with its"
                " key's write before its page read, %d handler ends, %s"
                % core(defines, lookup[0][1]))]
        if wanted("sets"):
            # On the core with the lookup, a mapped tune for each kind of
            # lookup handler and a tune with copy from frame come before the
            # fixtures.
            items += [lambda: print("    %s" % patched_code_follows_the_subtune(defines, tunes)),
                      lambda: print("    %s" % patched_code_follows_the_subtune(
                          defines, [at for _, at, kinds in lookup][:SET_MAPPED]
                          + [copy_cases()[0][1]] + tunes))]
        for name, run in (("switches", lambda: switches(defines)),
                          ("unplaced", lambda: unplaced(code, symbols)),
                          ("deferred", lambda: deferred(*deferring(defines))),
                          ("cutting", lambda: cutting(code, symbols)),
                          ("copying", lambda: copying(code, symbols)),
                          ("mapped", lambda: mapped(code, symbols)),
                          ("fallbacks", lambda: fallbacks(code, symbols)),
                          ("rejected", rejected),
                          ("deferred_sizes", deferred_sizes),
                          ("mapped_sizes", mapped_sizes),
                          ("absolute_sizes", absolute_sizes),
                          ("halves", lambda: halves(code, symbols)),
                          ("loops", lambda: short_loops(defines)),
                          ("voices", lambda: voices(code, symbols)),
                          ("widekept", lambda: widekept(code, symbols)),
                          ("envelope", lambda: envelope(code, symbols)),
                          ("wholebyte", lambda: wholebyte(code, symbols)),
                          ("outofreach", lambda: outofreach(code, symbols)),
                          ("heads", lambda: short_heads(code, symbols)),
                          ("sizes", lambda: sizes(code, symbols)),
                          ("claims", lambda: claim_cycles(defines)),
                          ("program", program)):
            # These five only run if -only has their name. sizes counts the
            # cycles of 22 runs, switches plays the set of the kit through
            # every switch, claims counts seven tunes on two players, loops
            # plays on players that only a link has, and program checks the
            # program of the tools and not the player.
            # outofreach is for PC-relative addresses, and heads for the
            # players that can have a shorter head, which are the ones without
            # the ring.
            if wanted(name) and (PCREL or name != "outofreach") \
                    and (name != "loops" or not DEFER) \
                    and ("ymxr_k_target" in symbols or name != "heads") \
                    and (name not in ("sizes", "switches", "claims", "loops", "program")
                         or only is not None):
                items.append(lambda run=run: print("    %s" % run()))
    checks = len(items)
    # with -onlytunes the tunes are played after the checks, and without it
    # the run ends after them
    if only is not None and "tunes" not in only:
        for _ in in_parts(lambda run, work: run(), items, tempfile.mkdtemp(prefix="ymxr68")):
            pass
        print("%d %s whole: %s" % (len(only), "check runs" if len(only) == 1
                                   else "checks run", ", ".join(only)))
        return
    sndh = build(defines, "YMXR_sndh.S") if real or stub else None
    cycles_of = None
    if count or parts:
        sys.path.insert(0, os.path.join(DTX_REPO, "68k", "test", "emu"))
        import test_dtx
        with_movep(test_dtx)
        cycles_of = test_dtx
    costs = dense(cycles_of, code, symbols) if cycles_of and not perf else None
    # by tune, what the dense columns save, and its effects
    savings = {}
    # by tune, the bytes of the bound tune and of its state block
    footprints = {}
    # by tune, the row in the table of the play call
    calls = {}
    # the cycles of every tick in the fixtures, by kind
    general = {}
    # the walk through the register steps, made if a run counts cycles
    walker = None
    # Only a run of all eleven fixtures in ym/test, which are the tunes in the
    # tables of performance.md and plan.md, compares its numbers with these
    # documents. A run of the kit, of the corpus or of tunes in the arguments
    # only prints its numbers.
    #
    # A run with a period multiple, which is Q of -periodQ in YMXR_FLAGS, only
    # compares the play call with the section on the period multiple in
    # performance.md, for every Q, because all other tables are for a Q of 1.
    # The numbers in the documents are for complete tunes that are packed with
    # the defaults of the writer. A run with -frames, or with any other flag
    # in YMXR_FLAGS, such as -k1, therefore also only prints its numbers.
    named = re.search(r"(?:^| )-period(\d+)(?: |$)", os.environ.get("YMXR_FLAGS", ""))
    multiple = int(named.group(1)) if named else 1
    packing = [flag for flag in os.environ.get("YMXR_FLAGS", "").split()
               if not re.fullmatch(r"-period\d+", flag)]
    documented = not packing and MOST_FRAMES is None
    periodic = not args and wide is None and not kit and documented
    fixtures = periodic and multiple == 1
    stale = []
    wrong = []
    # by tune, the parts of a refill, with -refill
    measured = {}
    # by tune, the play call in the table and that of the lookup core
    plays = {}
    another = []

    def played_tune(ym):
        """Plays a tune, and returns what the run measured and None, or None and
        the error, because the run goes on after a tune that fails."""
        try:
            if stub:
                return clocks(ym, *sndh), None
            if real:
                return hatari(ym, *sndh, perf), None
            playing = (code, symbols)
            if LINKED:
                # a tune that needs the deferred start or the lookup is played
                # on the linked core that has it
                playing = linked_player(ym, defines)
                print("%-45s %s" % (os.path.basename(ym), playing[2]))
            return check(ym, playing[0], playing[1], cycles_of and CyclesOn(cycles_of),
                         kit, perf, parts), None
        except (AnotherFormat, AssertionError) as failed:
            return None, failed
    items += [lambda ym=ym: played_tune(ym) for ym in tunes]
    # With -jN the largest files start first, because they are the longest
    # tunes, and then the checks.
    results = in_parts(lambda run, work: run(), items, tempfile.mkdtemp(prefix="ymxr68"),
                       sorted(range(checks, len(items)),
                              key=lambda n: -os.path.getsize(tunes[n - checks]))
                       + list(range(checks)))
    for _ in range(checks):
        next(results)
    for ym in tunes:
        ran, failed = next(results)
        try:
            if failed is not None:
                raise failed
            if stub:
                writes, ticked, timed, framed, worst = ran
                line = ("%-45s %6d writes of a row, one stream from both clocks, over %d"
                        " frames from Timer C and %d from the VBL"
                        % (os.path.basename(ym), writes, timed, framed))
                if ticked:
                    line += ", %d writes of a tick beside them" % ticked
                line += ", the same tune at 60 Hz ticking every %.3f ms" % worst
                print(line)
                continue
            if real:
                frames, ticks, waits, apart, timed = ran
                # the wait of each sync is known, unless a gap up to write 3
                # does not match
                off = sum(1 for one in apart if not all(steps(one[3])))
                syncs = len(waits) + sum(1 for one in apart if not steps(one[3])[1])
                print("%-45s %6d frames, %6d ticks on Hatari's MFP%s%s%s" % (
                    os.path.basename(ym), frames, ticks,
                    ", %d syncs, the shortest wait %d cycles" % (syncs, min(waits))
                    if waits else "",
                    ", %d with a gap across the end of the late times of line %s, %d of them"
                    " off SPEC.md 1.12.3's gaps" % (
                        len(apart), " or ".join(map(str, LATE_LINES)), off) if apart else "",
                    ", %d syncs at a start, write 1 %s cycles after the timer's start and"
                    " the first tick's a median of %d cycles from a period after it, %d"
                    " within 5 steps" % (
                        len(timed), span(sorted({one[2] for one in timed})),
                        sorted(one[3] for one in timed)[len(timed) // 2],
                        sum(1 for one in timed if abs(one[3]) <= 5 * 32)) if timed else ""))
                continue
            frames, ticks, cost, tick_cost, tick_cycles, where, boundaries, refills_of = ran
            for kind, spent in tick_cost.items():
                general.setdefault(kind, set()).update(spent)
            line = "%-45s %6d frames, %6d ticks" % (os.path.basename(ym), frames, ticks)
            if boundaries:
                line += ", a tick at %d boundaries of the frame" % len(boundaries)
            if refills_of:
                measured[os.path.basename(ym)[:-3].replace("  ", " ")] = refills_of
            if kit:
                line += ", the player's frames are the reader's entries"
            if cost and perf:
                line += ", no cost figures: the monitor's cycles run inside the call"
            if cost and not perf:
                average = int(sum(cost) / len(cost))
                adv = where[3]
                line += ", play %5d cycles on average, %5d at most, at frame %d of R %d RR %d" % (
                    average, max(cost), where[0], where[1], where[2])
                line += "; the advance %5d on average, %5d at most, %5d in the costliest frame" % (
                    sum(adv) / len(adv), max(adv), adv[where[0]])
                # A tick also costs the entry and the rte of the 68000, which
                # the counter does not include here: 44 and 20 cycles from the
                # manual. These 64 are the difference between 96 and 160 in
                # performance.md.
                ticked = int(round((tick_cycles + ENTRY * ticks) / float(frames)))
                # The walk begins at the first read of the tone steps, at the
                # addresses of the player on which check has played the tune,
                # which has the lookup if the tune needs it. For a tune with
                # copy from frame or with syncs, init writes a bra.w over that
                # read, to ymxr_cregs or ymxr_sregs. The walk does not model
                # these, so such a tune is left out, and only the count of the
                # rig measures its register steps.
                played = where[11]
                regs = played["ymxr_regs"]
                if costs and where[4] and PCREL and not LEAN \
                        and where[6][regs:regs + 2] != b"\x60\x00":
                    # the walk through the code of the frame must give the
                    # count of the rig in every frame
                    walker = walker or FrameWalk(cycles_of, code, symbols)
                    tune_walk = FrameWalk(cycles_of, where[6], played)
                    for f, (_, counted, _, row) in enumerate(where[4]):
                        if tune_walk.registers(row) != counted:
                            stale.append("%s frame %d: the walk of the register steps reads %d,"
                                         " and the rig counts %d" % (os.path.basename(ym), f,
                                                                     tune_walk.registers(row), counted))
                            break
                if costs and where[4]:
                    savings[os.path.basename(ym)[:-3].replace("  ", " ")] = (
                        saving(where[4], where[5], costs), bin(where[5]).count("1"))
                    line += "; dense columns %+4.0f a frame" % savings[
                        os.path.basename(ym)[:-3].replace("  ", " ")][0]
                if ticks:
                    line += "; the ticks %5d cycles a frame, %5d with the call" % (
                        ticked, average + ticked)
                for then in sorted(tick_cost):
                    line += ", a tick %s %s" % (then, "/".join(str(c) for c in sorted(tick_cost[then])))
                stem = os.path.basename(ym)[:-3].replace("  ", " ")
                footprints[stem] = where[7]
                row = re.search(r"^\| %s \| (\d+) \| (\d+) \| (\d+) \| (\d+) \| (\d+) \|$"
                                % re.escape(stem),
                                open(os.path.join(ROOT, "doc", "performance.md")).read(), re.M)
                said = row and tuple(int(x) for x in row.groups())
                counted = (frames, average, max(cost), int(sum(adv) / len(adv)), adv[where[0]])
                if fixtures and PCREL and not DEFER and not MAP:
                    calls[stem] = counted
                # Each build is compared with its tables for the play call and
                # for ticks. Reads with an absolute address change the
                # calculation at a start and the cost of a tick. The ordinary
                # tables are for the player without the deferred start and the
                # lookup. With -defer the section on a deferred start is used,
                # and with -map the cost for the fixtures in the section on a
                # remap at the frame (plays).
                if PCREL and MAP and not DEFER and not LEAN and said:
                    plays[stem] = (said, counted, where[6], where[5], where[9])
                if periodic and PCREL and not DEFER and not MAP and not LEAN \
                        and not where[5] & 0x20:
                    stale += period_read(stem, multiple, counted, where[7])
                if fixtures and PCREL and not DEFER and not MAP and not where[5] & 0x20 \
                        and (not said or said[0] != counted[0] or not near(said[1:], counted[1:])):
                    stale.append("performance.md lists %s for %s, and the rig counts %s" % (
                        said, stem, counted))
                # the table that compares with 0.4.22: the call of that
                # release and of this one, on average and at most
                against = re.search(r"^\| %s \| (\d+) \| (\d+) \| (\d+) \| (\d+) \|$"
                                    % re.escape(stem),
                                    open(os.path.join(ROOT, "doc", "performance.md")).read(), re.M)
                if fixtures and PCREL and not DEFER and not MAP and not where[5] & 0x20 and (
                        not against or not near((int(against.group(2)), int(against.group(4))),
                                                (average, max(cost)))):
                    stale.append("performance.md's table against 0.4.22 reads %s for %s, and the"
                                 " rig counts %d and %d" % (against and against.groups(), stem,
                                                            average, max(cost)))
                if stem == "Synergy Credits" and not LEAN and PCREL and DEFER and not MAP \
                        and multiple == 1 and documented:
                    # the play call of the build with the deferred start,
                    # compared with the build without it (A deferred start)
                    compare_row(stale, read_doc(), "Deferred build", stem, average, max(cost))
                if stem == "Synergy Credits" and not LEAN and PCREL and not DEFER and not MAP \
                        and multiple == 1 and documented:
                    # the number of the worst frame, counted from 1, which
                    # according to the section against YMX is after its run
                    nth = numbers(read_doc(), "Synergy Credits", "YMXR")[0]
                    if nth != where[0] + 1:
                        stale.append("Synergy Credits peak at frame %d, measured %d" % (nth, where[0] + 1))
                    compare_row(stale, read_doc("plan"), "Synergy Credits", "After changes",
                                average, ticked, average + ticked)
                stale += tick_read(tick_cost)
            if refills_of:
                # the parts from the same pass, after the numbers for the call
                line += ("; a refill %4d cycles outside the decoder and %4d"
                         " inside it at no operation, %5d at its heaviest,"
                         " %2d operations" % (
                             refills_of["outside"], refills_of["idle"],
                             refills_of["heaviest"], refills_of["operations"]))
                if refills_of["slope"]:
                    line += ", %3.0f an operation fitted" % refills_of["slope"]
                line += ", a period of %d rows at unit %d" % (refills_of["period"],
                                                             refills_of["unit"])
            print(line)
        except AnotherFormat as said:
            another.append(os.path.basename(ym))
            print("%-45s %s" % (os.path.basename(ym), said))
        except AssertionError as failed:
            # The name of a tune that fails is kept, and the run goes on, so
            # that one run finds every tune that fails. It prints one line for
            # each, as bin/ymxr-check does. A run with only that tune shows
            # the complete message.
            wrong.append(os.path.basename(ym))
            said = str(failed).strip().split("\n")[0]
            print("%-45s FAILED: %s" % (os.path.basename(ym), said[:120]))
    if costs and fixtures and not LEAN:
        # a run of the eleven fixtures also compares the section on a counted
        # tick of two columns with the tunes of the kit for it
        stale += counted_read(code, symbols, cycles_of, general)
    if costs and MAP and fixtures and not DEFER \
            and (PCREL or not LEAN):
        # A run of the eleven fixtures with the lookup also compares the
        # sections A tick through a transformation, A remap at the frame, and
        # The cost of 34 columns with the mapped tunes.
        stale += mapped_read(code, symbols, cycles_of, general, plays)
        if PCREL and not LEAN:
            # the sections on a cut and on copy from frame, on the normal
            # player
            stale += cut_read(code, symbols, cycles_of, general)
            stale += copy_read(code, symbols, cycles_of)
    if costs and kit and not args and PCREL and not LEAN:
        # the ticks of a sync target and the syncs at a start in the kit,
        # compared with performance.md
        stale += synced_read(general)
        stale += start_read(symbols)
    if costs and fixtures and PCREL and not LEAN:
        # the shares, gates and parts in plan.md for the eleven fixtures
        stale += plan_read(walker or FrameWalk(cycles_of, code, symbols), tunes, measured)
    if footprints and fixtures and PCREL and not LEAN:
        # the bound tunes and their state blocks, compared with their table in
        # performance.md
        stale += footprint_read(footprints)
    if calls and fixtures and PCREL and not LEAN:
        # the tables with a summary of the eleven fixtures
        stale += call_read(calls)
    if savings and fixtures and PCREL and not LEAN and not MAP:
        # a run of the eleven fixtures also compares the section on the dense
        # columns of YMX with its count
        stale += dense_read(savings, costs)
    if measured:
        # the tables of refills, compared with the same pass
        stale += refills(measured, tunes, code, symbols, cycles_of,
                         fixtures)
    assert not stale, "\n".join(sorted(set(stale)))
    played = len(tunes) - len(another)
    if wrong:
        raise SystemExit("%d of %d tunes failed: %s"
                         % (len(wrong), played, ", ".join(wrong)))
    print("%d tunes play as the specification reads%s" % (
        played, ", and %d of another format is outside the run: %s"
        % (len(another), ", ".join(another)) if another else ""))


def assemble_text(text):
    """Assembles a few lines of 68000 code at address 0 with rmac. Returns the
    bytes."""
    work = tempfile.mkdtemp()
    source, out = os.path.join(work, "part.S"), os.path.join(work, "part.bin")
    open(source, "w").write(text)
    r = spawned([RMAC, "-m68000", "-fr", "-o", out, source], capture_output=True)
    assert r.returncode == 0, r.stdout.decode() + r.stderr.decode()
    return open(out, "rb").read()


def counted(module, code, jumps):
    """The cycles of the instructions in code, in order, counted as for the
    player. A short branch jumps if `jumps` is true."""
    at, total = 0, 0
    while at < len(code):
        words = struct.unpack(">5H", (code[at:at + 10] + bytes(10))[:10])
        op = words[0]
        after = None
        if op >> 12 == 6 and op & 0xFF:
            after = at + 2 + ((op & 0xFF) ^ 0x80) - 0x80 if jumps else at + 2
        cycles, size = module.cycles_of(words, 0, None, at, after, None)
        total += cycles
        at += 2 * size
    return total


def dense(module, code, symbols):
    """Counts what it would cost this player to write the register columns
    without a condition (performance.md, Against YMX). Returns these
    cycles:

    - "write": one register, in the form in which the player writes a
      column that is set: the select and the column in d0, and one movep
    - "block": fourteen of these
    - "skip" and "run": one bit for all effects, tested as the player tests
      the set bit of a column, with the code of the test in WRITE _6.
      "skip" is with the branch over the steps of the effects, for a row
      that does not set an effect column, and "run" is without it.
    - "then": the test that the player had when it made the select before
      it, which is one move before the same two instructions"""
    one = assemble_text("        move.w  #$0600,d0\n        move.b  $7FFF(a1),d0\n"
                        "        movep.w d0,(a2)\n")
    block = assemble_text("".join("        move.w  #$%02X00,d0\n        move.b  $7FFF(a1),d0\n"
                                  "        movep.w d0,(a2)\n" % r for r in range(14)))
    test = code[symbols["c_6"]:symbols["c_6"] + 6]
    assert struct.unpack(">H", test[4:6])[0] >> 8 == 0x6A, "WRITE _6 is not a read and a bpl.s"
    select = assemble_text("        move.w  #$0600,d1\n")
    return {"write": counted(module, one, False), "block": counted(module, block, False),
            "skip": counted(module, test, True), "run": counted(module, test, False),
            "then": counted(module, select, False) + counted(module, test, True)}


class FrameWalk:
    """Counts the cycles of the register steps of a frame, 4 to 8, for a row.
    It walks through the instructions of the player with the table of DTX,
    as in the count of the rig. The branches of each macro go as its tests
    would find the bytes of the row. A run of the fixtures compares this
    with the count of the rig for every frame. The walk can therefore also
    be used for a path that the player never runs, such as that of a gate."""

    def __init__(self, module, code, symbols):
        self.module, self.code, self.at = module, code, symbols

    def walk(self, start, stop, decide, code=None):
        """The cycles from start to stop. The n-th conditional branch jumps if
        decide(n) is true, and a bra always does."""
        code = self.code if code is None else code
        at, total, n = start, 0, 0
        while at != stop:
            words = struct.unpack(">5H", (code[at:at + 10] + bytes(10))[:10])
            op = words[0]
            after = None
            if op >> 12 == 6:
                disp = op & 0xFF
                size = 2 if disp else 4
                target = at + 2 + ((disp ^ 0x80) - 0x80 if disp else (words[1] ^ 0x8000) - 0x8000)
                jump = True if op >> 8 & 0xF == 0 else decide(n)
                if op >> 8 & 0xF:
                    n += 1
                after = target if jump else at + size
            cycles, size = self.module.cycles_of(words, 0, None, at, after, None)
            total += cycles
            at = after if after is not None else at + 2 * size
            assert 0 <= at <= len(code) and total < 5000, "the walk left the code at %x" % at
        return total

    def tones(self, r):
        """Step 4: the three pairs of tone columns, TONE fine,coarse."""
        total = 0
        for fine, coarse, stop in ((0, 1, "c_2"), (2, 3, "c_4"), (4, 5, "c_6")):
            f, c = r[fine], r[coarse]
            if f != 0:
                went = [True, not c & 0x80]
            elif c == 0:
                went = [False, True]
            else:
                went = [False, False, not c & 0x40, not c & 0x80]
            total += self.walk(self.at["c_%d" % fine], self.at[stop], lambda n, w=went: w[n])
        return total

    def volumes(self, r):
        """The three volume columns of step 6, each with WRITE."""
        return sum(self.walk(self.at["c_%d" % v], self.at["c_%d" % stop],
                             lambda n, v=v: not r[v] & 0x80)
                   for v, stop in ((8, 9), (9, 10), (10, 7)))

    def envelope(self, r):
        """The rest of step 5: the test of R11, R12 and the shape together,
        and the writes of R11 and R12."""
        fine, coarse, shape = r[11:14]
        went = [True] if fine else [False, not coarse | shape, not shape & 0x40]
        went += [True] if coarse else [False, not shape & 0x20]
        return self.walk(self.at["c_13"], self.at["c_8"], lambda n: went[n])

    def registers(self, r):
        """Steps 4 to 8 for the row, from ymxr_regs to ymxr_played."""
        at = self.at
        # In a tune that never sets the envelope, init has written a moveq over
        # the read of the shape, and branches past the steps (ymxr_envinit).
        never = self.code[at["c_13"]] == 0x74
        total = self.tones(r) + self.walk(at["c_6"], at["c_8" if never else "c_13"],
                                          lambda n: not r[6] & 0x80)
        total += (0 if never else self.envelope(r)) + self.volumes(r)
        return total + self.walk(at["c_7"], at["ymxr_played"],
                                 lambda n: not r[7] & 0x80 if n == 0 else not r[13] & 0x80)

    def snippet(self, text, decide):
        part = assemble_text(text)
        return self.walk(0, len(part), decide, part)


# The number of rows of each tune on which the shares and gates in plan.md are
# measured.
PLAN_ROWS = 40000


def plan_figures(walker, tunes):
    """The numbers in plan.md for the code of the frame, from PLAN_ROWS rows
    of each of `tunes`, with its loop. For each tune these are the share of
    rows that do not set a tone, a volume or an envelope column, the mean
    number of register columns in a row, and what each of three gates would
    cost or save in a frame, as a mean over the rows.

    A gate is a bit that a row sets if it sets a column of a group, and
    that is tested before the group. The test is 20 cycles if it skips the
    group and 18 if it does not, according to the walk. The gate for the
    volumes in column 13 is a bit of the shape column. If a row sets a
    volume and column 13 was 0, the column is then no longer 0, and the
    walk counts this. A gate for the volumes in column 6, and that for the
    tones, read their bit in every row, with a move of 12 cycles."""
    gate = "        btst    #4,d2\n        beq.s   over\n        nop\nover:\n"
    skip = walker.snippet(gate, lambda n: True)
    part = assemble_text(gate)
    run = walker.walk(0, len(part) - 2, lambda n: False, part)
    read = walker.snippet("        move.b  $7FFF(a1),d3\n", lambda n: False)
    unset = [0] * 30
    figures = {"skip": skip, "run": run, "read": read,
               "column": walker.walk(walker.at["c_6"], walker.at["c_13"], lambda n: True),
               "pair": walker.tones(unset) // 3, "volumes": walker.volumes([0] * 13 + [1] + [0] * 16),
               "tones": walker.tones(unset), "tunes": {}}

    def one(ym, work):
        """The figures of a tune."""
        work = tempfile.mkdtemp(prefix="ymxr68")
        file, _ = convert(ym, work)
        bound = bind(file, work)
        tune = Tune(bound, work)
        model = Model(tune)
        # the code of the frame after init has patched it for the tune
        m = Machine(walker.code, walker.at, bound)
        assert m.call("init", a0=FILE, a1=WORK + 0x100) == 0, "init rejected the tune"
        patched = FrameWalk(walker.module, bytes(m.mu.mem_read(CODE, len(walker.code))), walker.at)
        none = {"tone": 0, "volume": 0, "envelope": 0}
        columns = 0
        net = {"13": 0, "6": 0, "tone": 0}
        for n in range(PLAN_ROWS):
            model.begin()
            r = model.playing
            wrote = {register for register, _ in model.writes()}
            columns += len(wrote)
            tone = bool(wrote & {0, 1, 2, 3, 4, 5})
            volume = bool(wrote & {8, 9, 10})
            none["tone"] += not tone
            none["volume"] += not volume
            none["envelope"] += not wrote & {11, 12, 13}
            if volume:
                moved = 0
                if r[13] == 0:
                    gated = list(r)
                    gated[13] = 0x10            # bit 4, the gate: the longer path
                    moved = patched.registers(gated) - patched.registers(r)
                net["13"] += run + moved
                net["6"] += read + run
            else:
                net["13"] += skip - patched.volumes(r)
                net["6"] += read + skip - patched.volumes(r)
            net["tone"] += read + (run if tone else skip - patched.tones(r))
        its = {"no " + k: 100.0 * v / PLAN_ROWS for k, v in none.items()}
        its.update({"columns": columns / float(PLAN_ROWS),
                    "net 13": net["13"] / float(PLAN_ROWS),
                    "net 6": net["6"] / float(PLAN_ROWS),
                    "net tone": net["tone"] / float(PLAN_ROWS)})
        return its
    for ym, its in zip(tunes, in_parts(one, tunes, tempfile.mkdtemp(prefix="ymxr68"))):
        figures["tunes"][os.path.basename(ym)[:-3].replace("  ", " ")] = its
    return figures


def sample_tick(walker):
    """The cycles of a tick in the general handler, by instruction, on the
    path that writes a row and steps the place. They are divided into the
    two chip writes, the test for the marker, the lower interrupt level,
    the step, and the end of interrupt. It also has the read and the step
    that an address register would replace."""
    code, at = walker.code, walker.at["ymxr_tick0"]
    parts = []
    while struct.unpack(">H", code[at:at + 2])[0] != 0x4E73:          # rte
        words = struct.unpack(">5H", (code[at:at + 10] + bytes(10))[:10])
        after = at + 2 if words[0] >> 12 == 6 else None
        cycles, size = walker.module.cycles_of(words, 0, None, at, after, None)
        parts.append((words[0], cycles))
        at += 2 * size
    kinds = {"writes": 0, "test": 0, "level": 0, "step": 0, "end": 0}
    writes = 0
    for op, cycles in parts:
        if op >> 12 == 6:
            kinds["test"] += cycles
        elif op == 0x46FC:
            kinds["level"] += cycles
        elif op >> 12 == 5:
            kinds["step"] += cycles
            step = cycles
        elif op >> 12 == 1 and writes < 2:
            kinds["writes"] += cycles
            writes += 1
            read = cycles
        else:
            kinds["end"] += cycles
    kinds["whole"] = sum(c for _, c in parts)
    kinds["through"] = read + step
    kinds["register"] = walker.snippet("        move.b  (a0)+,$FFFF8802.w\n", lambda n: False)
    return kinds


def plan_read(walker, tunes, parts):
    """Compares plan.md with the rig: the groups that a row leaves unset and
    the columns that it sets, the costs of a column, of a pair and of the
    volume group, the three gates, and the parts of the sample tick. If the
    run has counted the parts of a refill, it also compares the operations
    of Turrican 2 - world completed 1."""
    text = read_doc("plan")
    fig = plan_figures(walker, tunes)
    tune = fig["tunes"]
    stale = []

    groups = {r[0]: r[1:] for r in table_rows(text, "tune", "tone unset")}
    net = {r[0]: r[1:] for r in table_rows(text, "tune", "rows with the volume unset")}
    if set(groups) != set(tune) or set(net) != set(tune):
        stale.append("plan.md fixture names")
    for name, v in tune.items():
        unset = tuple("%.0f%%" % v["no " + k] for k in ("tone", "volume", "envelope"))
        if groups.get(name) != unset + ("%.1f" % v["columns"],):
            stale.append("unset groups or write count on " + name)
        change = round(v["net 13"])
        expected = (unset[1], "%+d" % change if change > 0 else str(change))
        actual = tuple(x.strip("*") for x in net.get(name, ()))
        if not actual or actual[0] != expected[0] or not near(actual[1:], expected[1:]):
            stale.append("column 13 gate on " + name)
    columns = sorted(v["columns"] for v in tune.values())
    compare_row(stale, text, "Rows by tune", "Registers set",
                *("%.1f" % c for c in (columns[0], columns[len(columns) // 2], columns[-1])), cycles=())
    for group, share in (("Volume", 40), ("Envelope", 62)):
        count = sum(round(v["no " + group.lower()]) >= share for v in tune.values())
        compare_row(stale, text, "Group", group, "%d%%" % share, count, cycles=())
    compare_row(stale, text, "Register tests", "Cycles per test", fig["column"], fig["pair"], fig["volumes"])
    means = {k: sum(v[k] for v in tune.values()) / len(tune) for k in ("net 13", "net 6", "net tone")}
    for col, read in ((13, 0), (6, fig["read"])):
        key = "net %d" % col
        slower = [n for n, v in tune.items() if round(v[key]) > 0]
        compare_row(stale, text, "Gate", "Volume in column %d" % col,
                    read, fig["skip"], fig["run"], round(means[key]), len(slower), cycles=(0, 1, 2, 3))
        if col == 6 and sorted(doc_row(text, "Column 6", "Volume gate")[0].split(", ")) != sorted(slower):
            stale.append("slower tunes for the column 6 gate")
    if means["net 13"] >= means["net 6"]:
        stale.append("column 13 no longer costs less than column 6")
    idle = [v["no tone"] for v in tune.values()]
    share = sum(idle) / len(idle) / 100.0
    compare_row(stale, text, "Gate", "Six tone columns",
                "%.0f%% to %.0f%%" % (min(idle), max(idle)), "1/%d" % round(1 / share),
                fig["tones"] - fig["skip"] - fig["read"], fig["read"] + fig["run"],
                "%+d" % round(means["net tone"]), cycles=(2, 3, 4))
    tick = sample_tick(walker)
    compare_row(stale, text, "Tick", "Digidrum",
                *(tick[k] for k in ("writes", "step", "end", "level", "test")))
    if not near(numbers(text, "Handler", "Row (digidrum)")[0], tick["whole"]):
        stale.append("digidrum instruction total")
    compare_row(stale, text, "Read and step", "Cycles per sample", tick["register"], tick["through"])
    name = "Turrican 2 - world completed 1"
    if parts and name in parts:
        compare_row(stale, text, "Unit 2 refill", name, parts[name]["operations"], cycles=())
    return stale


def saving(steps, effects, costs):
    """The mean number of cycles that dense register columns would save in
    each frame of this tune. It is negative if they cost more. If the tune
    does not use an effect, both versions jump over the steps of the
    effects. Otherwise the dense one tests the bit, and only runs the steps
    for rows that set an effect column."""
    saved = 0
    for effect_cycles, register_cycles, touched, _ in steps:
        now = effect_cycles + register_cycles
        if not effects:
            then = costs["block"] + effect_cycles
        elif touched:
            then = costs["block"] + costs["run"] + effect_cycles
        else:
            then = costs["block"] + costs["skip"]
        saved += now - then
    return saved / float(len(steps))


def with_movep(module):
    """Adds movep to the tables of DTX, whose reader never uses it: 16 cycles
    for a word and 24 for a long in both directions, from the manual. It
    also keeps the count of each instruction that does not read a data
    register or a source, by its words, the status register, its address
    and that of the next one, because the tables always have the same count
    for these."""
    inner = module.cycles_of
    known = {}

    def cycles_of(words, sr, dn, pc, next_pc, source):
        op = words[0]
        if op & 0xF138 == 0x0108:
            return (24 if op & 0x0040 else 16), 2
        if dn is not None or source is not None:
            return inner(words, sr, dn, pc, next_pc, source)
        key = (words, sr, pc, next_pc)
        if key not in known:
            known[key] = inner(words, sr, dn, pc, next_pc, source)
        return known[key]
    module.cycles_of = cycles_of


class CyclesOn:
    """The cycle counter of DTX on the machine of this rig, once that exists.
    It separately counts the cycles in the image, which is the advance of
    DTX, and within these the cycles in the decoder of ST4 and the entries
    to the heads that a caller wants to count (refill)."""

    def __init__(self, module):
        self.module = module
        self.counter = None
        self.cycles = 0
        self.image = 0
        self.decoder = 0
        self.range = (0, 0)
        self.inner = (0, 0)
        self.hits = {}
        # address ranges of the player by name, and the cycles in each
        self.regions = {}
        self.spent = {}

    def attach(self, m, image=(0, 0), decoder=(0, 0), heads=(), regions=None):
        m.hook_every()
        self.counter = self.module.Cycles(m)
        m.counter = self.counter
        self.range = image
        self.inner = decoder
        self.hits = {at: 0 for at in heads}
        self.regions = dict(regions or {})
        self.spent = {name: 0 for name in self.regions}
        inner = self.counter._settle
        counter = self.counter
        rig = self

        def settle(next_pc):
            pending = counter.pending
            before = counter.cycles
            inner(next_pc)
            if pending is None:
                return
            if rig.range[0] <= pending[0] < rig.range[1]:
                rig.image += counter.cycles - before
                if rig.inner[0] <= pending[0] < rig.inner[1]:
                    rig.decoder += counter.cycles - before
            for name, (low, high) in rig.regions.items():
                if low <= pending[0] < high:
                    rig.spent[name] += counter.cycles - before
            if pending[0] in rig.hits:
                rig.hits[pending[0]] += 1

        def settled(next_pc):
            done, before = counter.pending, counter.cycles
            settle(next_pc)
            if m.levels is not None:
                m.levels.step(next_pc, done and done[0], counter.cycles - before)
        self.counter._settle = settled

    def _settle(self, at):
        if self.counter:
            self.counter._settle(at)
            self.cycles = self.counter.cycles



# The number of bytes in an entry of the claim list (SPEC.md 3.6).
ENTRY_BYTES = 6


def mark_of(marks, at):
    """The name of the claim or restore of the window at cycle at."""
    return [n for n, c, *_ in marks if c <= at and n[:-1] in ("claim", "restore")][-1]


class ClaimCycles(CyclesOn):
    """The cycle counter of DTX for a run, which divides the end of each call
    of a tune with a claim list into parts (SPEC.md 3.6):

    - the beginning, which is a branch past the comparison, or the
      comparison
    - in a call with entries, each claim and each restore, from its first
      instruction to the one after its call
    - the window of each, from the ori that raises the level to the
      instruction after the move to the status register
    - the writes of the masks
    - the rest of the call

    A call with a tick in it is left out. The numbers are kept separately
    for cores with and without the lookup and the deferred start. For a
    claim it is also kept whether it sets the vector to a handler that a
    restore has saved. For a call with entries it is kept whether these end
    the list, and if so, whether the loop has an entry."""

    def __init__(self, module):
        super().__init__(module)
        self.past = []                  # the branch past the comparison
        self.compared = []              # the comparison without an entry
        self.runs = []                  # the rest of a call with entries
        self.entries = []               # ((lookup, defer), effect, restore, kept, cycles)
        self.windows = []               # ((lookup, defer), cycles, claim or restore)
        self.masks = []                 # ((lookup, defer), cycles)

    def attach(self, m, *args, **kwargs):
        super().attach(m, *args, **kwargs)
        symbols, rig, counter = m.symbols, self, self.counter
        if "ymxr_clsite" not in symbols:
            return
        lookup = "ymxr_look" in symbols, "ymxr_bank1" in symbols
        call = {}
        fire = m.fire

        def fired(vector):
            call["ticked"] = True
            fire(vector)
        m.fire = fired

        def hooked(at, hook):
            m.mu.hook_add(UC_HOOK_CODE, hook, begin=CODE + at, end=CODE + at)

        block = equate("WS_CLAIM", symbols)

        def when(mu, address, size, data):
            # The place in the list and its end. A call whose entries end the
            # list sets the place back to the entry for the wrap.
            a0 = mu.reg_read(UC_M68K_REG_A0)
            call.clear()
            call.update(when=counter.cycles, ticked=False, marks=[],
                        branch=m.word(CODE + symbols["ymxr_clsite"]) == 0x6000,
                        place=m.long(a0 + block + equate("CL_PLACE", symbols)),
                        end=m.long(a0 + block + equate("CL_END", symbols)))

        def mark(name):
            def hook(mu, address, size, data):
                if "when" in call:
                    call["marks"].append((name, counter.cycles))
            return hook

        def claiming(i):
            # whether the claim sets the vector to a handler that a restore
            # has saved
            def hook(mu, address, size, data):
                if "when" in call:
                    a6 = mu.reg_read(UC_M68K_REG_A6)
                    kept = m.long(a6 + block + i * equate("CL_STRIDE", symbols)) != 0
                    call["marks"].append(("claim%d" % i, counter.cycles, kept))
            return hook

        def past(mu, address, size, data):
            if "when" not in call:
                return
            if not call["ticked"]:
                call["branched"] = m.word(CODE + symbols["ymxr_clsite"]) == 0x6000
                rig.measured(lookup, call, counter.cycles)
            call.clear()

        hooked(symbols["ymxr_clsite"], when)
        hooked(symbols["ymxr_clpast"], past)
        hooked(symbols["ymxr_clback"], mark("back"))
        hooked(symbols["ymxr_clmasks"], mark("masks"))
        hooked(symbols["ymxr_clmasked"], mark("masked"))
        code = bytes(m.mu.mem_read(CODE, symbols["ymxr_clmasks"]))
        for i in range(4):
            for name in ("claim", "restore"):
                at = symbols["ymxr_%s%d" % (name, i)]
                hooked(at, claiming(i) if name == "claim" else mark("restore%d" % i))
                ori = code.index(b"\x00\x7c\x07\x00", at)
                back = code.index(b"\x46\xdf", ori) + 2
                hooked(ori, mark("in"))
                hooked(back, mark("out"))

    def measured(self, lookup, call, now):
        """Divides the end of a call into parts by its marks."""
        marks = call["marks"]
        whole = now - call["when"]
        if not marks:
            (self.past if call["branch"] else self.compared).append(whole)
            return
        entries = 0
        count = 0
        for (n1, c1, *kept), (n2, c2, *_) in zip(marks, marks[1:]):
            if n1.startswith("claim") or n1.startswith("restore"):
                back = [c for n, c, *_ in marks if n == "back" and c > c1][0]
                self.entries.append((lookup, int(n1[-1]), n1.startswith("restore"),
                                     bool(kept and kept[0]), back - c1))
                entries += back - c1
                count += 1
            if n1 == "in" and n2 == "out":
                self.windows.append((lookup, c2 - c1, mark_of(marks, c1)))
            if n1 == "masks" and n2 == "masked":
                self.masks.append((lookup, c2 - c1))
                entries += c2 - c1
        ends = call["place"] + ENTRY_BYTES * count == call["end"]
        self.runs.append((count, whole - entries,
                          ("branch" if call["branched"] else "wrap") if ends else "pass"))


if __name__ == "__main__":
    # every mkdtemp in the run makes its folder in this one
    tempfile.tempdir = tempfile.mkdtemp(prefix="ymxr-run-")
    passed = False
    try:
        main()
        passed = True
    except SystemExit as ended:
        passed = ended.code in (None, 0)
        raise
    finally:
        WATCHDOG.report()
        if passed:
            shutil.rmtree(tempfile.tempdir, ignore_errors=True)
        else:
            print("the run's files are in " + tempfile.tempdir, file=sys.stderr)
