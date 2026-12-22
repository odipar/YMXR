"""The player under emulation, against a model of SPEC.md 4 and 5.

Every tune under ym/test is converted, then played row by row on an
emulated 68000: the chip writes of every frame against the frame
procedure's, the timers' programming against the rate columns', the place
each handler keeps against the source's rows, and every tick's write
against the row its place names. The model is built here from the
tune's tables, so the player is checked against the specification and not
against the converter.

Usage: test_ymxr.py [tune.ym ...]      the fixtures under ym/test by default
       test_ymxr.py -corpus [N]        a spread of the corpus in place of the
                                       fixtures, 40 tunes unless N sets it
       test_ymxr.py -framesN [tunes]   each tune played for N frames at most,
                                       for a short run over every shape
       test_ymxr.py -onlyNAMES         the checks NAMES names alone, a comma
                                       between two, after one build of the
                                       player and with no tune played: of
                                       the CHECKS below, in their order
       test_ymxr.py -cycles [tunes]    the play call's cost as well
       test_ymxr.py -refill [tunes]    -cycles and the advance's parts off
                                       one pass: what a refill spends
                                       outside ST4's decoder and inside it
       test_ymxr.py -hatari [tunes]    the same tunes on a real MFP, under
                                       Hatari, and the kit's voices beside
                                       them: no dump converts to a target
                                       of several registers
       test_ymxr.py -stub [tunes]      the program stub's two clocks under
                                       Hatari: one SNDH file played from
                                       Timer C and from the VBL, the rows
                                       one stream either way, and the same
                                       tune at 60 Hz, whose rows land on
                                       the period the timer is armed at
       test_ymxr.py -clock             the stub's Timer C handler under
                                       Hatari's profiler, one tune at 50 Hz
                                       and at 60 Hz, against performance.md
       test_ymxr.py -cost              the raster monitor's runs under
                                       Hatari, as ym/cost.sh makes them:
                                       the two tunes against YMX, one at
                                       unit 1, and DBA 2's first write,
                                       against performance.md
       test_ymxr.py -perf [tunes]      the player built with the raster
                                       monitor in, against the same model:
                                       the monitor moves no chip write
       test_ymxr.py -lean [tunes]      the player built with YMXR_NEST=0 and
                                       YMXR_AEOI=1, whose ticks omit the
                                       interrupt-level drop, against the
                                       same model
       test_ymxr.py -kit [tunes]       the conformance kit's tune files, the
                                       player's frames against the reader's
                                       entries a frame at a time
       test_ymxr.py -abs [tunes]       the player built with YMXR_PCREL=0,
                                       whose ticks read a row through an
                                       absolute address
                                       (68k/player/switches.S): the same
                                       model, and it joins the switches
                                       above
       test_ymxr.py -map [tunes]       optional lookup support, YMXR_MAP=1,
                                       checked against the same model;
                                       combines with the switches above
       test_ymxr.py -ring [tunes]      the buffered core under Hatari, the
                                       key loop filling a ring 4 frames
                                       ahead and of two slots, against
                                       the core without the ring: the
                                       same frame writes in each frame;
                                       with -abs, -cb and -perf the other
                                       buffered cores
       test_ymxr.py -advance [tunes]   the buffered player, YMXR_BUFFERED=1
                                       (#473): the advance and the play
                                       call on the ring of a header and on
                                       the ring in the workspace, against
                                       the plain player; the kit's tunes,
                                       the fixtures, ym/square-sync and,
                                       where the folder is there,
                                       ym/rhyme, and -corpus adds a spread
                                       of the corpus; each tune left out
                                       is named with its reason
       test_ymxr.py -ticked [tunes]    the buffered player against the
                                       plain player with the ticks fired,
                                       the advance once a frame and two
                                       frames every other frame
       test_ymxr.py -timed[N] [tunes]  the buffered player against the
                                       plain player, each tick at the
                                       cycle of each player's writes: a
                                       frame in another order passes
                                       where SPEC.md 4.2.1 allows it and
                                       is a fault otherwise; N lines of
                                       each tune's allowed orders; after
                                       the tunes of -ticked, tunes whose
                                       tick moves through the play call a
                                       few cycles a frame
       test_ymxr.py -masked [tunes]    the longest stretch at an interrupt
                                       mask of 6 or more in each frame,
                                       the buffered player against the
                                       plain player, each tick at the
                                       cycle of each player's writes; a
                                       frame fails where the buffered
                                       player's is longer by more than
                                       MASKED_SLACK cycles
       test_ymxr.py -split [tunes]     the cycles of the buffered player's
                                       advance and play call against the
                                       plain play call, on the same tunes
       test_ymxr.py -blocks [tunes]    the buffered player ymxr-sndh links
                                       for each tune against the whole
                                       core: init, play, the ticks, a
                                       stop with a deferred start pending
                                       and a switch to another subtune
                                       and back, each with the writes of
                                       the whole core and without a use of
                                       a block left out; with -lazy and
                                       -restoreG, the restores of a claim
                                       list
       test_ymxr.py -sfx [tunes]       the example of 68k/examples/sfx.S
                                       on the buffered player, a tone on
                                       voice A through the register block
                                       of the next frame, against the
                                       buffered player without it: the
                                       chip after each play call, each
                                       register written once a call
       test_ymxr.py -jN                with -ticked, -timed, -masked,
                                       -advance, -split, -blocks and
                                       -sfx, the tunes N at a time, each
                                       in a forked process, and the
                                       output of a run of one process
       test_ymxr.py -hostc[l][200]     with -ticked, the play calls of the
                                       program stub from Timer C, at the
                                       timer of BINARIES.md 4.10, or at
                                       200 Hz with 200; with -ticked and
                                       -split, the header's L 0, or with
                                       l the timer's frame, L0 with l200
       test_ymxr.py -lengthL           with -advance, -ticked and -split,
                                       L in the ring's header, the host's
                                       frame length in MFP cycles, and the
                                       play calls of -ticked L apart
       test_ymxr.py -passcost          with -ticked, the cycles of each
                                       tick on the buffered core over the
                                       plain core's, by the path that ends
                                       a pass and by whether the effect
                                       counts its passes, against
                                       performance.md: the tunes that
                                       defer a start, and with -defer
                                       every tune; with -map too, every
                                       path has a tune
       test_ymxr.py -kdefer            with -advance, -ticked and -split,
                                       ymxr_k_defer on both cores as a
                                       link writes it: the effects whose
                                       rows defer a start
       test_ymxr.py -near[j|a|t][G]    with -ticked or -split, G in the
                                       ring's header, 2048 unless G sets
                                       it (#473, decision 28): each test
                                       whose event is to come performs it
                                       at play, against the plain player
                                       whose ticks came up to G earlier;
                                       the odd calls G / 2 late with j,
                                       with a the event's tick latched
                                       at every second call that acts,
                                       and with t the tick of an arming's
                                       tail latched at every second call
                                       whose arming tests the pass count
       test_ymxr.py -cb [tunes]        callbacks, YMXR_CALLBACKS=1, and the
                                       SNDH twins with -cb; combines with
                                       the switches above
       test_ymxr.py -lazy [tunes]      each tune bound with the claims of
       test_ymxr.py -restore[G] [tunes] its implicit timers filled in
                                       (doc/claims.md 4.3): each timer the
                                       host's until the list claims it,
                                       and after each restore; the same
                                       model, and it joins the switches
                                       above
       test_ymxr.py -linked [tunes]    each tune on the player ymxr-sndh
                                       links for it (doc/LINKER.md),
                                       the tool's core against the rig's
                                       link; combines with the switches
                                       above, -kit, -corpus and -generated,
                                       and with the modes of the buffered
                                       core, whose plain core stays the
                                       one assembled
       test_ymxr.py -generated[N]      N tunes of the generator in place of
                                       the fixtures, 20 unless N sets it,
                                       each subtune against the model and
                                       the reader's record, the checks
                                       before the tunes left out; the run
                                       prints the coverage of its rows,
                                       and a tune that fails is written to
                                       a folder, whose path the run prints
       test_ymxr.py -seedS             with -generated, the tunes from tune
                                       S on, 0 unless S sets it: tune I of
                                       the run is tune S + I
       test_ymxr.py -xpatch           the real-ST program of 68k/test/st
                                       under Hatari: each case's line of
                                       the XPATCH.TXT it writes against
                                       the table of its README.md

The fixtures under ym/test are chosen for the shapes a tune has, one of
each; -corpus reads the corpus instead, which no fixture was chosen for. A
tune that fails is named and the rest are read, so one run reports every
tune that fails rather than the first.

The player reads a bound tune (doc/BINARIES.md 1): each tune file is bound
through bin/ymxr-bind before it is played, and a tune file of another
version is checked to be rejected by the binder, the reader and, its bound
form's version moved, the player.

Under unicorn the timers are modelled here, since it raises no interrupt:
every tick is fired here at the time the model computes. Two ticks the timers
do not produce are fired besides: one of a timer no row has started (SPEC.md
5.2.1), and one inside a frame, at each boundary SPEC.md 4.2.1 has a tick
falling on (inside). Under Hatari the MFP fires them: the tune goes into an
SNDH file and a program around it through bin/ymxr-sndh and bin/ymxr-prg
(BINARIES.md 3 and 4), the program claims the machine and plays the tune on
the VBL, since the screen's rate is the tune's 50 Hz, and the trace of every
chip write is read against the same model, the frames cut at the VBL and the
ticks counted against the rates the trace shows the timers programmed at. So
-hatari requires tunes at 50 Hz.

A run writes its files into one temporary folder. A run that passes
removes the folder, and a run that fails keeps it and prints its path; a
tune of -generated that fails is copied to GENERATED_FOLDER as well.

Needs rmac (RMAC, or on the path), DTX's dtx-write (DTX_WRITE, or on the
path) to read the table back and to pack one again with a row set by hand,
unicorn (pip install unicorn), and the converter, the binder, the multi
file's maker and the two combiners under bin/. DTX's rig, at
DTX_REPO/68k/test/emu, counts the cycles where it is found; hatari
(HATARI) with a TOS image (TOS) plays the tune on a real MFP, and runs the
real-ST program under -xpatch. With YMXR_CACHE a folder keeps the output
of each tool and each assembly, under a hash of their inputs, for the runs
after it.
"""
import collections
import copy
import ctypes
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
    """subprocess.run of argv, the child started by posix_spawn under the
    conditions CPython requires for it: close_fds false, a path to the
    executable, and no working directory. Under any other, CPython forks
    on macOS, and a fork of this process, which maps the emulator's
    memory, costs some 0.3 s, where a run of the rig starts some 200
    children. Python opens every descriptor non-inheritable (PEP 446), so
    a child has the descriptors under close_fds=False that it has under
    close_fds=True."""
    if kw.get("cwd") is None:
        kw.setdefault("close_fds", False)
        if not os.path.dirname(argv[0]):
            argv = [shutil.which(argv[0]) or argv[0]] + list(argv[1:])
    return subprocess.run(argv, **kw)


# The folder of the cache of a run's tool outputs and assemblies
# (YMXR_CACHE): each output is a file named after a hash of the inputs it
# is made of. Unset, a run runs every tool.
CACHE = os.environ.get("YMXR_CACHE")
# a hash of each tree's sources, by the tool that reads them (tools_of)
_TOOLS = {}


def files_of(root, names, suffix=""):
    """A hash of the files of names under root, the folders among them
    whole, or with suffix the files of the folders whose names end in it:
    each file's path under root and its bytes."""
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
    """A hash of what the output of a tool depends on besides its input,
    or None for a tool the cache leaves to run: for a tool under bin/, its
    script and the sources bin/run builds the tools of; for dtx-write,
    the same of DTX (bin/dtx-run); for rmac, its executable."""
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
    """make(), the value kept in CACHE under kind and a hash of inputs,
    a tuple of strings, bytes and numbers: read where it is there, and
    written there where make returns it. Without CACHE, make()."""
    if not CACHE:
        return make()
    at = os.path.join(CACHE, kind, hashlib.sha256(pickle.dumps(inputs)).hexdigest())
    try:
        with open(at, "rb") as f:
            return pickle.load(f)
    except (OSError, EOFError, pickle.UnpicklingError):
        pass
    value = make()
    if value is not None:
        os.makedirs(os.path.dirname(at), exist_ok=True)
        part = "%s.%d" % (at, os.getpid())
        with open(part, "wb") as f:
            pickle.dump(value, f)
        os.replace(part, at)
    return value


def ran(argv, data=b"", reads=()):
    """spawned of argv with data on its standard input, as (returncode,
    stdout, stderr), kept in CACHE where the tool exits with 0 and
    tools_of has its hash: a tool writes the same output for the same
    input, the files reads names included."""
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


# The processes that run the tunes of -ticked, -timed, -masked, -advance,
# -split and -sfx, which -jN sets (in_parts)
JOBS = 1


def in_parts(run, items, work):
    """run(item, work) for each of items in their order, each where the
    loop over the results reaches it. With JOBS above 1, as many forked
    processes run the items, each in a separate folder under work: an
    item's result and the lines it prints come back through a file, and
    where the loop reaches the item the lines are printed and an exception
    of the item is raised, as a run of one process prints and raises
    them."""
    if JOBS < 2 or len(items) < 2:
        for item in items:
            yield run(item, work)
        return
    sys.stdout.flush()
    sys.stderr.flush()
    running, ended, ahead = {}, {}, 0
    try:
        for n in range(len(items)):
            while n not in ended:
                if ahead < len(items) and len(running) < JOBS:
                    at = os.path.join(work, "part%d" % ahead)
                    running[forked(run, items[ahead], at)] = ahead
                    ahead += 1
                    continue
                pid, status = os.wait()
                if pid in running:
                    ended[running.pop(pid)] = status
            at = os.path.join(work, "part%d" % n)
            try:
                with open(os.path.join(at, "result"), "rb") as f:
                    (how, value), printed = pickle.load(f)
            except OSError:
                raise AssertionError("item %d of -j ended with status %d" % (n, ended[n]))
            shutil.rmtree(at, ignore_errors=True)
            sys.stdout.write(printed)
            if how == "raised":
                raise value
            yield value
    finally:
        for pid in running:
            os.kill(pid, 15)
            os.waitpid(pid, 0)


def forked(run, item, at):
    """The process id of a forked process that runs run(item, at) in a new
    folder at, and writes at/result: ("returned", the result) or
    ("raised", the exception), and the lines it printed (in_parts)."""
    os.mkdir(at)
    with warnings.catch_warnings():
        # a thread of the watchdog runs where a machine has run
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
            Parted(data).dump((out, sys.stdout.getvalue()))
        except Exception as bad:
            data = io.BytesIO()
            pickle.dump((("raised", AssertionError("-j: %r" % bad)), sys.stdout.getvalue()),
                        data)
        with open(os.path.join(at, "result"), "wb") as f:
            f.write(data.getvalue())
        WATCHDOG.report()
        status = 0
    finally:
        os._exit(status)


class Parted(pickle.Pickler):
    """The pickler of an item's result under -j: a model is written as the
    counts TickModel.summary reads of it (Counts), and Unicorn's error with
    its code, which its arguments leave out."""

    def reducer_override(self, obj):
        if isinstance(obj, TickModel):
            return Counts, ({name: getattr(obj, name) for name in Counts.NAMES},)
        if isinstance(obj, UcError):
            return UcError, (obj.errno,) + obj.args
        return NotImplemented


class Counts:
    """The counts of a model of another process, which TickModel.summary
    adds up (in_parts)."""
    NAMES = ("followed", "refollowed", "counted", "halted", "selects", "resolved", "gaps",
             "later", "reads", "wrong", "deferred", "performed", "read_later", "ended_unread",
             "rowed", "zero", "rowed_timed", "same")

    def __init__(self, counts):
        self.__dict__.update(counts)



# The tools a run starts are short, and a JVM that compiles with C1 alone
# runs one in about half the time of the default (bin/run).
os.environ.setdefault("YMXR_JVM_FLAGS", "-XX:TieredStopAtLevel=1")

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.normpath(os.path.join(HERE, "..", "..", ".."))
RMAC = os.environ.get("RMAC", "rmac")
DTX_WRITE = os.environ.get("DTX_WRITE", "dtx-write")
DTX_REPO = os.environ.get("DTX_REPO", os.path.join(ROOT, "..", "DTX"))
HATARI = os.environ.get("HATARI", "hatari")
TOS = os.environ.get("TOS", os.path.expanduser("~/hatari-2.6.1_macos/tos-2.06.rom"))
# Each Hatari run passes HATARI_FLAGS. Fast boot: TOS 2.06 skips its test
# of the 4 MB of memory, which with fast boot off in the emulator's
# configuration outlasts the VBLs a run allows before the program starts.
# Both floppy drives off: TOS addresses no disk. Quit with no confirmation,
# and a dialog only for a fatal message, the lowest level Hatari reads.
# Where SDL_VIDEODRIVER and SDL_AUDIODRIVER are unset, a run is headless
# and silent, with SDL's dummy video and audio drivers; its input is
# closed, and a time limit ends a run that waits on a dialog.
HATARI_FLAGS = ["--fast-boot", "on", "--drive-a", "off", "--drive-b", "off",
                "--confirm-quit", "off", "--alert-level", "fatal"]
HATARI_ENV = dict(os.environ)
HATARI_ENV.setdefault("SDL_VIDEODRIVER", "dummy")
HATARI_ENV.setdefault("SDL_AUDIODRIVER", "dummy")
# The rows the program is asked to play before it stops (bin/ymxr-prg -r).
STUB_FRAMES = 2000

# The cycles by which a frame's longest stretch at an interrupt mask of 6
# or more in the buffered player passes the plain player's of the same
# frame before -masked fails the frame.
MASKED_SLACK = 64

# The frames a run of -stub plays from each clock, where the row stream is
# read rather than the tune.
STUB_CLOCKS = 600
# The versions of a tune file (SPEC.md 3.3.5) and of a bound tune
# (BINARIES.md 1): 15, which a writer writes where a row has a sync length
# above 1, 14, which a reader reads, its bit 4 of a coarse column a sync
# length of 2, 13, which a writer writes where a row syncs a voice, and 12,
# which it writes where a row starts copy from frame, each of which the
# binder binds at the layout of 9, 10 or 11; 11,
# which it writes where a row cuts a source, 10, which it writes where a
# row maps a value, 9, which it writes otherwise, 8, read as 9, and 7,
# whose control columns have bit 3 at 0, each a tune whose table is DTX3,
# which a reader reads.
TUNE_VERSIONS = (16, 15, 14, 13, 12, 11, 10, 9, 8, 7)
WRITTEN = 9
MAPPED = 10
CUT = 11
COPY = 12
SYNC = 13
EVEN = 14
LENGTH = 15
CLAIM = 16
# The first target of a sync, syncToneA (SPEC.md 2.1).
SYNC_TARGET = 25

# Bit 31 of a source's index entry: the source's rows are whole bytes and
# a player counts them (SPEC.md 3.1).
COUNTED = 1 << 31


def bound_versions(symbols):
    """Supported bound versions: 7 to 11 with lookup support, 7 to 9
    without it (BINARIES.md 1.5; YMXR_MAP).
    """
    return (7, 8, 9, 10, 11) if "ymxr_look" in symbols else (7, 8, 9)


# The background, which a tick of the raster monitor marks.
PALETTE = 0xFFFF8240

# The memory map: the player, the tune two bytes past a long so no field
# assumes one, the workspace on a long, a stack, and a sentinel a call
# returns to.
CODE = 0x1000
# Place each tune within signed-word reach of the assembled handlers, as
# SNDH and PRG layouts require (doc/BINARIES.md 2, 3). Builds differ
# with deferred and lookup support, so placed computes an address per
# Machine; using one address for all builds can exceed a smaller core's
# reach.
FILE = None


def placed(length):
    """Where a tune is loaded after a build of `length` bytes at CODE: the
    first 256-byte boundary past it, two bytes on so no field assumes a
    long. Under -abs, whose ticks read an absolute address and reach any
    offset, 32,768 bytes further, past a displacement's reach from the
    build's end."""
    end = CODE + length + (0 if PCREL else 0x8000)
    return ((end + 0xFF) & ~0xFF) + 2


# The page area of a list of P pages besides its tables: 256 bytes a
# page, and the 255 bytes over which each effect's pages begin at its
# offset modulo 256 (BINARIES.md 3.1, 5.6), and the list's tag.
PAGE_BYTES = 256
PAGE_SPAN = 255
LIST_TAG = b"YP"


def list_of(tune_bytes):
    """A bound tune's transformation count and its list's entries, (effect,
    form, transformation) each; None for a tune of no block, and entries of
    None where no list follows the block (BINARIES.md 1.1)."""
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
    """The pages init fills, k, and the area's bytes, by the rule of
    BINARIES.md 5.6: QT + 255 + 256 X within reach, X the first k pages and
    the fallback pages of each effect of an entry at or past k; None where
    even the fallbacks do not fit."""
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
    """The bytes past an area at area the first handler reaches: the
    first byte of the handlers, ymxr_handlers (BINARIES.md 5.6)."""
    return 32767 - (area - (CODE + symbols["ymxr_handlers"]))


def fallback_of(symbols):
    """An effect's fallback pages, two a bank of handlers."""
    return 4 if "ymxr_bank1" in symbols else 2


def area_of(tune_bytes, symbols, area=None, reach=None):
    """The page area's bytes a bound tune needs on a player with the
    lookup, its area at area, or reach bytes before the first handler's
    reach; 0 for a player without it or a tune of no page, and None where
    it does not fit."""
    listed = list_of(tune_bytes)
    if "ymxr_look" not in symbols or not listed or not listed[1]:
        return 0
    if reach is None:
        reach = reach_of(symbols, area)
    plan = plan_of(listed[0], listed[1], reach, fallback_of(symbols))
    return plan and plan[1]


def page_at(symbols, area, tune, effect, form, run, reach):
    """Where init puts the page of transformation run in form on an effect:
    the tables first, then each effect's pages, and its fallback where it
    has one, at its offset modulo 256 past them, in the order of those
    offsets (68k/player/lookup_prefill.S, ymxr_prefill). The page's address,
    or the effect's fallback pages for a page init leaves out."""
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
# The ST's CPU, cycles a second: the clock a trace counts in, Hatari's ST
# at its PAL master clock of 32,084,988 Hz over 4 (src/clocks_timings.c).
CPU_CLOCK = 8021247.0
# The MFP's clock against the 68000's.
MFP_PER_CPU = MFP_CLOCK / CPU_CLOCK
PRESCALER = [0, 4, 10, 16, 50, 64, 100, 200]
# The timers by effect (SPEC.md 2.3): control register, its shift in a
# shared one, data register, enable register and bit, vector.
# A vector the cores leave as it is, through which -advance runs an
# installer (advance_tune).
SPARE = 0x3FC
TIMER = [dict(ctrl=0xFFFFFA19, shift=0, data=0xFFFFFA1F, ier=0xFFFFFA07, bit=5, vector=0x134),
         dict(ctrl=0xFFFFFA1D, shift=0, data=0xFFFFFA25, ier=0xFFFFFA09, bit=4, vector=0x110),
         dict(ctrl=0xFFFFFA1B, shift=0, data=0xFFFFFA21, ier=0xFFFFFA07, bit=0, vector=0x120),
         dict(ctrl=0xFFFFFA1D, shift=4, data=0xFFFFFA23, ier=0xFFFFFA09, bit=5, vector=0x114)]
# The effects each of those registers belongs to, in effect order, so a
# trace of the MFP reports which effect the frame procedure has stepped.
# Timers C and D share a control register, and that one has two.
OWNS = {reg: [i for i in range(4) if reg in (TIMER[i]["ctrl"], TIMER[i]["data"])]
        for t in TIMER for reg in (t["ctrl"], t["data"])}
C = 30
EFFECT = 14
# The bits each register reads of a byte written to it (SPEC.md 4): the
# player writes the column byte whole, set bit and bits beside included,
# and the chip drops the rest.
FITS = [0xFF, 0x0F, 0xFF, 0x0F, 0xFF, 0x0F, 0x1F, 0xFF, 0x1F, 0x1F, 0x1F, 0xFF, 0xFF, 0x0F]


# What YMXR_stop leaves on the chip: the three voices silenced first, then
# every register zero, then the mixer with each channel off. A row sets the
# registers it names alone, so a tune that follows one which set a register
# it leaves unset would read that value (68k/player/stop.S, YMXR_stop).
HUSHED = ([(8, 0), (9, 0), (10, 0)] + [(r, 0) for r in range(13, -1, -1)]
          + [(7, 0xFF)])

def masked(writes):
    return [(reg, value & FITS[reg]) for reg, value in writes]


# What the player is assembled with: the raster monitor's switch, which
# an equate of the source reads as the assembly defines it.
# The 68000's interrupt entry and its rte, which the cycle counter here
# does not reach: 44 and 20 from the manual. performance.md's 160 for a
# tick is its 96 and these.
ENTRY = 64

PERF = "-perf" in sys.argv
LEAN = "-lean" in sys.argv
# -defer runs every tune on the player with the deferred start in
# (YMXR_DEFER=1); without it, check plays a tune whose effects byte sets
# bit 4 on that player and every other tune on the player without it.
DEFER = "-defer" in sys.argv

# The row of performance.md's lean table each kind of tick reads, the
# five kinds being what a lean tick has: it drops no interrupt level, so
# the path a tune of one effect runs is the path every other tune runs.
LEAN_ROW = {"on": "a row written, the place stepped",
            "loop": "the marker, the place to row `RR`",
            "stop": "the marker, the timer stopped",
            "square": "a square's two rows, no place stepped",
            "one": "a source of one row, no place stepped"}
DEFINED = {"YMXR_PERF": 1 if PERF else 0,
           "YMXR_NEST": 0 if LEAN else 1, "YMXR_AEOI": 1 if LEAN else 0}

# -map enables YMXR_MAP=1 for every tune. Otherwise check enables it
# only for tunes with effects bit 5 set.
MAP = "-map" in sys.argv
# -cb runs every tune on the player with callbacks (YMXR_CALLBACKS=1) and
# its SNDH twins (BINARIES.md 2.11).
CB = "-cb" in sys.argv
CB_ON = "-dYMXR_CALLBACKS=1"
# Each tune played on the player ymxr-sndh links for it
# (doc/LINKER.md), where the run's other checks are left out.
LINKED = "-linked" in sys.argv
# -kdefer writes ymxr_k_defer on both cores of a buffered check as a link
# writes it: the effects whose rows defer a start (doc/LINKER.md), where
# the assembled core has every effect's bit.
KDEFER = "-kdefer" in sys.argv
# -passcost costs each tick of -ticked on both cores, by the path that
# ends a pass and by whether the effect counts its passes (pass_read), on
# the cores with the deferred start.
PASS_COST = "-passcost" in sys.argv
# -lazy and -restore[G] fill in the claims of the implicit timers of each
# tune the rig binds, through ymxr-bind and ymxr-sndh (doc/claims.md 4.3).
FILLS = [a for a in sys.argv[1:] if a == "-lazy" or a.startswith("-restore")]

# Build switches and assembled variants for this run. Deferred tunes
# require YMXR_DEFER; version 10 tunes require YMXR_MAP (check).
DEFINES = []
DEFER_ON = "-dYMXR_DEFER=1"
MAP_ON = "-dYMXR_MAP=1"
_BUILT = {}


def build(defines, source="YMXR.S"):
    """The bytes a source assembles to with a define set, and its symbols,
    assembled once a run."""
    key = (source, tuple(sorted(set(defines))))
    if key not in _BUILT:
        _BUILT[key] = assemble(source, key[1])
    return _BUILT[key]


def switched(defines, defer=False, lookup=False):
    """Add requested deferred-start and lookup defines, preserving switches
    already present.
    """
    out = [d for d in defines if d not in (DEFER_ON, MAP_ON)]
    if defer or DEFER_ON in defines:
        out.append(DEFER_ON)
    if lookup or MAP_ON in defines:
        out.append(MAP_ON)
    return out


def deferring(defines):
    """The player assembled with those switches and the deferred start in
    (YMXR_DEFER=1), and its symbols."""
    return build(switched(defines, defer=True))


def needs(effects):
    """Required switches from the effects byte: bit 4 for deferred starts,
    bit 5 for lookups, and bits 6 and 7, the cuts of version 11 and copy
    from frame, for the lookup core too (BINARIES.md 2.1).
    """
    return bool(effects & 0x10), bool(effects & 0xE0)


def layout_of(effects):
    """The version a binder binds a tune file of version 12 or 13 at: the
    layout of 11 where a row cuts a source, of 10 where a row maps a value,
    and of 9 otherwise (BINARIES.md 1.2)."""
    return CUT if effects & 0x40 else MAPPED if effects & 0x20 else WRITTEN


# A cycle figure the documents read is true where it is within this share
# of the cycles the rig counts (tools.md 17.1). Sizes, counts of frames,
# ticks or pages, and words are read exactly, and are compared without
# near.
CYCLES_WITHIN = 0.05


def near(said, counted):
    """Whether the cycles a document reads are the rig's count within
    CYCLES_WITHIN: a number against a number, a tuple or a list figure by
    figure, a text by the figures in it with the rest of the text equal,
    and a set of counts where it has one count."""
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
    """Select a table by its first heading and, if needed, its second."""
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
    """Apply the rig's tolerance to cycle columns only (all by default)."""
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
    """The player's source as rmac reads it: each .include line replaced
    by the lines of the file it includes, under 68k/. Read once a run."""
    if name not in _SOURCE:
        lines = []
        for line in open(os.path.join(ROOT, "68k", name)):
            m = re.match(r'\s+\.include\s+"([^"]+)"', line)
            lines.append(player_source(m.group(1)) if m else line)
        _SOURCE[name] = "".join(lines)
    return _SOURCE[name]


def equate(name, symbols=None):
    """An equate out of the player's source, so the rig reads what the
    player reads. A term that names another equate is read through to its
    figures, one that names a label is the address the assembly gave it,
    and a name the assembly defines reads as the value it was defined
    with. A tick's offsets are measured off the handler's labels, so they
    are read with the symbols the assembly gave."""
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


# A tick handler's operands: the register it selects, and the place it
# reads; a square handler's, the register it selects and the row it
# is at; and a one-row source handler's, the same two. Every offset
# is measured off its handler's labels, so they are fixed once the
# player is assembled (main).
# The player as it is assembled: a handler reads its row through a
# displacement from the instruction that reads it, and the rig reads the
# place the same way. -abs assembles the player that reads an absolute
# address, and clears this.
PCREL = True

TICK_SEL = TICK_PTR = SQ_SEL = SQ_VAL = SQ_MASK = ONE_SEL = ONE_VAL = 0
TICKC_SEL = TICKC_PTR = 0
TWC_SEL1 = TWC_PTR1 = 0
TW_SEL1 = TW_PTR1 = (0, 0)

# The registers a target writes and the column of the row each writes,
# in the order a tick writes them (SPEC.md 2.1): the column the marker
# is in comes last, so the move that writes it leaves the marker in N
# and the handler tests it there (3.2.1).
TARGETS = {n: [(n, 0)] for n in range(14)}
TARGETS.update({14: [(0, 0), (1, 1)], 15: [(2, 0), (3, 1)], 16: [(4, 0), (5, 1)],
                17: [(0, 0), (8, 2), (1, 1)], 18: [(2, 0), (9, 2), (3, 1)],
                19: [(4, 0), (10, 2), (5, 1)],
                20: [(11, 0), (12, 1)], 21: [(11, 0), (12, 1), (13, 2)],
                22: [(8, 1), (6, 0)], 23: [(9, 1), (6, 0)], 24: [(10, 1), (6, 0)],
                25: [(0, 0), (1, 1)], 26: [(2, 0), (3, 1)], 27: [(4, 0), (5, 1)]})

# Source column eligible for the optional lookup: the target's last
# value. Sole value for setRn, the coarse nibble for setToneX, volume for
# voice/noise, high envelope byte for setEnvelope, or shape for
# setBuzzer (SPEC.md 1.10.1, 2.1).
LAST_VALUE = {n: 0 for n in range(14)}
LAST_VALUE.update({14: 1, 15: 1, 16: 1, 17: 2, 18: 2, 19: 2, 20: 1, 21: 2,
                   22: 1, 23: 1, 24: 1, 25: 1, 26: 1, 27: 1})


def assemble(source="YMXR.S", defines=(), sources=None):
    """The bytes a source under 68k/, or under the folder sources names,
    assembles to, and its symbols: the player's, or the SNDH core's, which
    includes the player."""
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
    """assemble's bytes and symbols, through rmac."""
    work = tempfile.mkdtemp()
    out, lst = os.path.join(work, "code.bin"), os.path.join(work, "code.lst")
    r = spawned([RMAC, "-m68000", "-fr", "-l*" + lst, "-i" + sources]
                       + list(defines) + ["-o", out, os.path.join(sources, source)],
                       capture_output=True)
    assert r.returncode == 0, r.stdout.decode() + r.stderr.decode()
    symbols = Symbols()
    text = set()
    for line in open(lst):
        parts = line.split()
        for i in range(0, len(parts) - 2, 3):
            # a label of the text section, or an equate, which rmac lists
            # as an absolute: an offset a macro writes is here alone,
            # since the source has no line to read it off
            if parts[i + 2] in ("t", "a") and len(parts[i + 1]) == 16:
                try:
                    symbols.setdefault(parts[i], int(parts[i + 1], 16))
                except ValueError:
                    continue
                if parts[i + 2] == "t":
                    text.add(parts[i])
    symbols.text = frozenset(text)
    return open(out, "rb").read(), symbols


class Symbols(dict):
    """An assembly's symbols, each name's value, and in text the names
    that are labels of the text section: an offset of the code, which a
    link moves (doc/LINKER.md), where every other symbol is an equate."""
    text = frozenset()


CORPUS = os.environ.get("YM_CORPUS",
                        os.path.expanduser("~/git/jatari/data/ym_format"))

# How many tunes -corpus reads where no count follows it. Forty is about
# eleven minutes, which is a net a reader runs and waits for.
CORPUS_TUNES = 40

# The tunes the check of init's patching reads to build one set, and how
# many of those it is in the set: it inits every ordered pair, so the
# second bounds the work, and the first bounds what a run converts for it.
SET_READS = 24
SET_TUNES = 10

# The frames a tune is played for at most, which -frames sets. None plays
# every tune whole, as a full run does.
MOST_FRAMES = None
# -length: the host's frame length in MFP cycles that the rig writes in the
# ring's header and places the play calls of -ticked apart, or None for L0,
# 2,457,600 over the tune's rate (#473, decision 11).
HOST_LENGTH = None
# -hostc: the play calls of -ticked placed as the program stub's Timer C
# handler places them (HostC), and the header's L 0, or the length of the
# handler's frame with -hostcl, L0 with -hostcl200; None without -hostc, or
# (whether L is written, whether Timer C runs at 200 Hz for every rate, as
# with -hostc200).
HOST_C = None
# -near: the events near the start of a frame (#473, decisions 1 and 28),
# None, or (G in MFP cycles, whether the odd frames' calls come G / 2 late
# with -nearj, whether every second call whose test acts finds the event's
# tick latched with -neara, whether every second call whose arming's tail
# tests the pass count finds that effect's tick latched with -neart). With
# -split G is in the header and the run fires no tick, so each test whose
# event is to come acts at play.
NEAR = None

# The checks a run makes after it builds the player and before it plays the
# tunes, in their order, by the names -only reads: the SNDH cores, the two
# sets of subtunes, and one each of the functions below.
CHECKS = ("cores", "sets", "switches", "unplaced", "deferred", "cutting", "copying", "mapped",
          "fallbacks", "deferred_sizes", "mapped_sizes", "absolute_sizes", "halves", "voices",
          "widekept", "envelope", "wholebyte", "outofreach", "sizes", "claims",
          "program", "tunes")


def spread(most):
    """A spread of `most` tunes off the corpus: every Nth file by name, so
    a sample covers the corpus rather than one composer's run of it."""
    if not os.path.isdir(CORPUS):
        raise SystemExit("no corpus at " + CORPUS + ": YM_CORPUS names it")
    # a dump is a file: the corpus has a directory named like one in it,
    # and a converter reading it stops the run
    every = sorted(os.path.join(CORPUS, f) for f in os.listdir(CORPUS)
                   if f.lower().endswith(".ym")
                   and os.path.isfile(os.path.join(CORPUS, f)))
    if not every:
        raise SystemExit("no .ym file under " + CORPUS)
    return every[::max(1, len(every) // most)][:most]


class AnotherFormat(Exception):
    """A dump the converter reads as another format: it reads a YM3!, a
    YM3b, a YM5! or a YM6! dump, packed or plain (doc/tools.md 5.1), and a
    corpus may have a file of another in it. Such a file is outside a
    run rather than among the tunes that played wrong."""


def convert(ym, work):
    """A tune file out of a YM dump, through the converter; a tune file
    out of YMXS structures as JSON, through bin/ymxs-to-ymxr; a tune file
    named as it is."""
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
    # The tool reports on standard error, the last line being what it wrote.
    said = [line for line in err.decode().splitlines() if line.startswith("ym-to-ymxr: ")]
    return out, said[-1][len("ym-to-ymxr: "):] if said else ""


# The bound tune of each tune file a run binds, and the text of each table
# it reads back: a tool writes the same bytes for the same input, so each
# is run once a run.
_BOUND = {}
_TEXT = {}


def bind(file, work):
    """The bound tune of a tune file, through bin/ymxr-bind; None where the
    binder rejects the file, which it reports on a separate line."""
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
    """What the Java reader reports of a tune file, one entry a call
    (SPEC.md 7), through bin/ymxr-trace."""
    code, out, err = ran([os.path.join(ROOT, "bin", "ymxr-trace"), "-r%d" % calls, "-silent"],
                         file)
    assert code == 0, err.decode()
    return [json.loads(line) for line in out.decode().splitlines() if line]


def entry(model, writes, listed=True):
    """The reader's entry for a frame the model just stepped: the writes
    of the row, those it leaves to the ticks of copy from frame among
    them, and the effects the row set."""
    w = {}
    for reg, value in masked(writes):
        # R7's two host bits belong to the host: the reader reports bits 5 to 0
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
        # the voices whose bit 5 the row sets, a voice the frame leaves to
        # an effect among them (SPEC.md 7.3)
        s = ["ABC"[v] for v in range(3) if model.playing[2 * v + 1] & 0x20]
        if s:
            out["s"] = s
    if model.tune.written == EVEN:
        # in version 14 the voices whose bit 4 the row sets, a sync length
        # of 2 (SPEC.md 7.3)
        even = ["ABC"[v] for v in range(3) if model.playing[2 * v + 1] & 0x10]
        if even:
            out["even"] = even
    if model.tune.lengths:
        # in version 15, and in version 16 where bit 14 of the word at 10
        # marks them, the voices whose sync length is above 1, each with
        # its length, bits 3 to 0 of its column and 1 (SPEC.md 1.12.2, 7.3)
        lengths = {"ABC"[v]: (model.playing[model.tune.length_at + v] & 15) + 1
                   for v in range(3)}
        lengths = {voice: n for voice, n in lengths.items() if n > 1}
        if lengths:
            out["lengths"] = lengths
    if listed and model.tune.claim_list is not None:
        # in version 16 the effects whose timers the list claims before the
        # frame, at init or at the end of the call before it, and those it
        # restores at the end of the frame's call (SPEC.md 7.3)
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
    """The bytes of an SNDH file from its core on, and in front the bytes
    of the front of a set before the core, b"" where the file has none
    (BINARIES.md 3.5). A machine loads the front before CODE, so each
    offset of the core is where it is without a front."""
    front = b""


def from_front(body):
    """The bytes of an SNDH file from its core or its front on, as Loaded.
    Flags bit 8 marks a front, whose word at 42 is its bytes."""
    out = Loaded(body)
    if struct.unpack(">H", body[22:24])[0] & 256:
        front = struct.unpack(">H", body[42:44])[0]
        out = Loaded(body[front:])
        out.front = bytes(body[:front])
    return out


def table_of(body):
    """The offset of the subtune table of a Loaded body from its core, and
    the offset of each bound tune from it. Behind a front the table and
    its offsets count from the front."""
    front = len(getattr(body, "front", b""))
    head = body.front if front else body
    table = long_at(head, 28) - front
    count = struct.unpack(">H", body[table:table + 2])[0]
    return table, [long_at(body, table + 2 + 4 * i) - front for i in range(count)]


def room_of(body):
    """The offset of the room of a Loaded body from its core, 0 without
    one (BINARIES.md 3.5)."""
    front = getattr(body, "front", b"")
    return long_at(front, 44) - len(front) if front and long_at(front, 44) else 0


class Tune:
    """A bound tune read back: the header, the rows out of the image's
    table through dtx-write, and the sources' rows."""

    def __init__(self, file, work):
        assert file[:4] == b"YMXB", "not a bound tune"
        self.version = struct.unpack(">H", file[4:6])[0]
        # the version of the tune file, which the reader reads: the bound
        # tune's but where copy from frame binds a tune file of version 12
        # at the layout of another, and the rig sets it there
        self.written = self.version
        self.rate = struct.unpack(">H", file[6:8])[0]
        self.effects = file[8]
        # a tune file of versions 13 to 15, which syncs a voice, and of
        # version 15, whose table has the sync length columns (BINARIES.md
        # 1.2)
        self.syncs = bool(file[10] & 0x80)
        self.lengths = bool(file[10] & 0x40)
        count = file[9]
        # The tables, and copy from frame, source S, past them where bit 7
        # of the effects byte is 1: the index lists the tables alone, so S
        # is their count and one (SPEC.md 3.1.7, BINARIES.md 1.2).
        self.tables = count
        self.copy = count + 1 if self.effects & 0x80 else None
        self.state = long_at(file, 12)
        self.image_at = long_at(file, 16)
        # Where this tune's table is in the image it is packaged
        # into: an image of one names it in its format block, and one
        # shared by several names the first, so a bound tune records a
        # separate offset
        # (BINARIES.md 2, DTX abi.md 1).
        self.table_at = long_at(file, 20)
        # Version 10 points to its transformation block with a signed
        # long at 24; its source index starts at 28 (BINARIES.md 1.2).
        # The block has word T, T relative offsets, then word E and E
        # entries per table. Transformation n is transformations[n - 1]
        # (SPEC.md 3.4.2).
        self.transformations = []
        # the pages the tune maps through, after the block's index and its
        # last transformation: (effect, form, transformation) a page, the
        # forms 0 plain, 1 marked and 2 setR7's ports (BINARIES.md 1.2)
        self.pages = []
        # Version 11 has the block at 24, or 0 where the tune maps no
        # value, the cut index at 28 and the source index at 32: a word U,
        # then a long first row and a long last row a cut. Cut n is
        # cuts[n - 1], (F, L) (BINARIES.md 1.2, SPEC.md 3.5).
        self.cuts = []
        # Where a row's mapping columns and cut columns begin, or None:
        # mapping columns at 30 in version 10 and in version 11 where bit
        # 5 is 1, and cut columns in version 11 at 30, or at 34 after the
        # mapping columns (SPEC.md 3.3.5).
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
            # the list's tag, and a tune without one has no list
            if file[last:last + 2] == LIST_TAG:
                self.pages = [tuple(file[last + 3 + 3 * k:last + 6 + 3 * k])
                              for k in range(file[last + 2])]
            else:
                self.pages = None
        # bit 31 of an index entry marks a source whose column fills its
        # byte: its rows carry no marker and a player counts them
        # (SPEC.md 3.1).
        entries = [long_at(file, index_at + 4 * i) for i in range(count)]
        index = [at & ~COUNTED for at in entries]
        # The claim list after the source index where bit 5 of byte 10 is
        # 1: a word N, the claims at init, a byte 0, then N entries, each a
        # long row, an effect, and 0 for a claim or 1 for a restore
        # (BINARIES.md 1.2, SPEC.md 3.6). None for a tune without one.
        self.claim_list = None
        if file[10] & 0x20:
            at = index_at + 4 * count
            n = struct.unpack(">H", file[at:at + 2])[0]
            self.claim_list = (file[at + 2], [(long_at(file, at + 4 + 6 * k),
                                               file[at + 8 + 6 * k], file[at + 9 + 6 * k])
                                              for k in range(n)])
        self.counted = [False] + [bool(at & COUNTED) for at in entries]
        # The reader image follows sources and ends at the optional
        # transformation block, or at the bound file's end (BINARIES.md
        # 1.2).
        self.image_end = end
        image = file[self.image_at:end]
        table_at = self.table_at
        csv = os.path.join(work, "table.csv")
        # dtx-write reads its input on standard input and writes its
        # output on standard output (DTX, doc/tools.md).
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
        # the sync length columns, the last three of a table of version 15
        # (SPEC.md 1.12.2)
        self.length_at = struct.unpack(">H", header[8:10])[0] - 3 if self.lengths else None
        # a source: (the offset of its first row in the file, R, RR, a
        # column a value of the row). DTX1 lays a table out column by
        # column and pads each column to a word, so column i is a
        # stride of (R + 1) & ~1 from the one before it (SPEC.md 3.1.3).
        self.sources = [None]
        for at in index:
            r_, rr = long_at(file, at + 4), long_at(file, at + 10)
            c = struct.unpack(">H", file[at + 8:at + 10])[0]
            stride = (r_ + 1) & ~1
            columns = [list(file[at + 16 + i * stride:at + 16 + i * stride + r_])
                       for i in range(c)]
            self.sources.append((at + 16, r_, rr, columns))
        if self.copy:
            # copy from frame: one row repeating to row 0, whose values are
            # the frame values of its target's registers (SPEC.md 2.2.3)
            self.sources.append((None, 1, 0, None))
            self.counted.append(False)


def row_writes(r):
    """The writes of the registers row r sets, in the order of SPEC.md
    4.4: those the frame writes, and those it leaves to the ticks of copy
    from frame."""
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
    """SPEC.md 4 and 5 over the tune's rows: the chip writes a frame makes,
    the timers' state after it, and each tick's write."""

    def __init__(self, tune):
        self.tune = tune
        self.row = 0
        # the row the frame plays, read by begin and used by the steps
        # and the writes below; its number, and that of the frame before,
        # None before the first
        self.playing = None
        self.played = None
        self.before = None
        # target is kept for later starts; using is the running target.
        # pending is an armed deferred start or None. mapping is kept
        # for later starts; run is used by current ticks. Mapping 0 is
        # identity; n selects transformation n (SPEC.md 1.10, 4.8). cut is
        # the kept cut and crun the running cut, 0 the whole table and n
        # cut n (1.11.3); counting marks the player's counted handler on
        # a source of any shape, which a start under a cut and a recut
        # aim (68k/player/cut.S).
        self.fx = [dict(target=0, using=0, source=0, select=0, count=0, place=None,
                        running=False, pending=None, mapping=0, run=0, cut=0, crun=0,
                        counting=False)
                   for _ in range(4)]
        # The frame value of each register, 0 before a row sets its column
        # (SPEC.md 3.1.7, 4.1 step 4); the writes of the row the frame last
        # read, those it leaves to the ticks of copy from frame among them,
        # which the reader reports (7.3); and the address of the player's
        # frame value of R0 and the bytes from one register's to the
        # next, which check sets for running (68k/player/copy.S, ymxr_fv).
        self.fv = [0] * 14
        self.row_writes = []
        self.fv_at = None
        self.fv_stride = None
        # the value of each register as the writes the model makes leave it,
        # 0 before the first
        self.chip = [0] * 14
        # each voice's current sync length less 1, which a frame's register
        # steps make the row's (SPEC.md 1.12.2, 4.4.1), and whether the
        # frame being played has made them so
        self.slen = [0, 0, 0]
        self.lengths_due = False
        # What the Hatari pass reads each tick of a target of a sync against
        # (hatari): the effects the frame's row starts on one, each with the
        # current sync length less 1 the start writes; and as the row's
        # sync lengths become current, each effect on one with the sync
        # length less 1 of its first tick after that and of the ticks after
        # it, its voice and whether it copies from frame, and the frame
        # values after the row (SPEC.md 4.4.1, 5.1).
        self.started = {}
        self.point = {}
        self.point_fv = list(self.fv)
        # each sync at a start the frame's steps make, in their order, as
        # (effect, voice, writes) (SPEC.md 4.3 step 7)
        self.starts = []

    def apply(self, writes):
        """The chip after writes."""
        for register, value in writes or []:
            self.chip[register] = value

    def synced(self, fine, coarse, f, c):
        """The five writes of a sync of the voice of fine register f and
        coarse register c to the period fine, coarse: 2 to the fine one, 0
        to the coarse one, 15 to the coarse one, the fine and the coarse,
        at every value of the two (SPEC.md 1.12.3)."""
        return [(f, 2), (c, 0), (c, 15), (f, fine), (c, coarse)]

    def length_of(self, r, v):
        """Voice v's sync length less 1 in row r: its sync length column
        in a tune of version 15, and bit 4 of its coarse column otherwise
        (SPEC.md 1.12.2)."""
        if self.tune.length_at is not None:
            return r[self.tune.length_at + v] & 15
        return r[2 * v + 1] >> 4 & 1

    def copying(self, i):
        """Whether effect i's source is copy from frame."""
        source = self.fx[i]["source"]
        return bool(source) and source == self.tune.copy

    def rows_of(self, cut, R):
        """The first and the last row of a cut of a source of R rows:
        0 and R - 1 under cut 0 (SPEC.md 1.11.4)."""
        return (0, R - 1) if cut == 0 else self.tune.cuts[cut - 1]

    def loop_row(self, i):
        """The row after the last of effect i's running cut, where its
        source repeats: RR where the cut includes it, and its first row
        where it excludes it (SPEC.md 1.11.4)."""
        fx = self.fx[i]
        at, R, RR, columns = self.tune.sources[fx["source"]]
        F, L = self.rows_of(fx["crun"], R)
        return RR if F <= RR <= L else F

    def frame(self):
        """(the chip writes in order, the effects' state after the row)."""
        self.begin()
        for i in range(4):
            self.step(i)
        writes = self.started_writes() + self.writes()
        self.apply(writes)
        return writes

    def started_writes(self, starts=None):
        """The writes of the syncs at a start of the frame's steps, or of
        starts, in their order."""
        return [w for _, _, writes in (self.starts if starts is None else starts)
                for w in writes]

    def begin(self):
        """The row this frame plays, read and the next one placed."""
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
        """Effect i's four columns. The four effects are stepped in order,
        and every chip write of the row comes after all four, so a tick
        between two steps reads the effects before it as the row leaves
        them and the ones after it as they were (SPEC.md 4.2.1)."""
        r = self.playing
        t = EFFECT + 4 * i
        fx = self.fx[i]
        # Version 10 has 34 columns, including mapping columns, and
        # version 11 a cut column an effect besides (SPEC.md 3.3.5).
        # Thirty-column tables use identity throughout (SPEC.md 1.10.1).
        tune = self.tune
        m = r[tune.mapping_at + i] if tune.mapping_at is not None else 0
        x = r[tune.cut_at + i] if tune.cut_at is not None else 0
        # whether the timer is stopped before the row, which a select it
        # writes starts on a whole period (SPEC.md 4.3 step 5)
        fx["idle"] = not fx["running"]
        if r[t] & 0x80:
            fx["target"] = r[t] & 0x7F
        fx["restart"] = False
        # Whether this row writes the timer a select. A stopped timer starts
        # on one, bit 6 set or clear (SPEC.md 1.9), so a restart is due for
        # a stopped timer on the select alone.
        fx["selected"] = False
        fx["reset_place"] = False
        fx["set"] = bool((r[t] | r[t + 1] | r[t + 2] | m | x) & 0x80) or r[t + 3] != 0
        # Whether a tick performed a pending start since the effect's last
        # row that set a column of it: the player settles the record at the
        # first such row, after a recut, and the effect's head skips a row
        # that sets none of its columns, so a recut on that row reads the
        # start as pending (68k/player/effect.S, _retune; cut.S, ymxr_recut)
        switched = fx.pop("switched", False) if fx["set"] else fx.get("switched", False)
        if not r[t + 1] & 0x80 and m & 0x80:
            # Remap changes kept and running mappings, preserving
            # source, place and rate. Use timer state before any reset
            # in this row. A stopped timer remains stopped; a pending
            # start retains its captured mapping (SPEC.md 1.10.2,
            # 1.10.3).
            fx["mapping"] = m & 0x7F
            if fx["running"]:
                fx["run"] = fx["mapping"]
        elif r[t + 1] & 0x7F and m & 0x80:
            # A start can replace kept mapping. A stop ignores its
            # mapping column (SPEC.md 1.10.3).
            fx["mapping"] = m & 0x7F
        if not r[t + 1] & 0x80 and x & 0x80:
            # A recut, after the remap: the kept cut, and on a running
            # timer the running cut, the place moved to the cut's first
            # row where the cut excludes it. A stopped timer keeps its
            # running cut and its place; a pending start keeps the cut of
            # its row (SPEC.md 4.3.2). The player aims its counted
            # handler at any cut but a recut from cut 0 to cut 0, and
            # but the square's handler and the one-row source's under
            # their whole table with no start pending, each of which it
            # leaves as it is (68k/player/cut.S, ymxr_recut): pending in
            # its record from the arming to the frame after the tick that
            # performs it.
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
            # a start's cut column replaces the kept cut; a stop ignores
            # it (4.3.2)
            fx["cut"] = x & 0x7F
        # What the reader records of the row (SPEC.md 7.3): the source the
        # last row that set the column named, the kept select and count,
        # and the control bits the row sets. A deferred start's are the
        # row's, where the timer runs on the effect before it until the
        # switch, which the fields below follow.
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
                # A deferred start on a running timer is armed: the row
                # leaves the timer, its source, its rate and its place as
                # they are, and the tick that reads the last row of the
                # running cut performs it, at the first row of its cut with
                # bit 5 and otherwise at L + 1 of the running cut modulo R
                # of this source, the first row of its cut where that row
                # is outside it; under cut 0, L + 1 is the running source's
                # R, the count of the rows it played (SPEC.md 4.8).
                fx["pending"] = dict(
                    source=source, using=fx["target"], reset=bool(r[t + 2] & 0x20),
                    select=r[t + 2] & 7,
                    count=r[t + 3] if r[t + 3] or r[t + 2] & 0x10 else fx["count"],
                    mapping=fx["mapping"], cut=fx["cut"])
                return
            # a stop and a start at the frame drop a pending start (4.8)
            fx["pending"] = None
            fx["source"] = source
            if source == 0:
                # a row that stops an effect moves no place, so a source
                # that starts again reads from it (SPEC.md 1.9)
                fx["running"] = False
            else:
                at, R, RR, columns = self.tune.sources[source]
                # the first row of the kept cut, row 0 under cut 0, where
                # the row sets bit 5 of the control column, and where it
                # does not, the row number already in the place modulo R
                # of this source, the cut's first row where that row is
                # outside the cut (SPEC.md 1.8.4, 4.3 step 3)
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
                # A start on a target of a sync runs its handler, whose
                # first tick until the frame's register steps has the
                # voice's current sync length, and the first after them
                # the row's (SPEC.md 5.1; 68k/player/sync.S, ymxr_syncwide)
                fx["synced"] = fx["using"] >= SYNC_TARGET
                if fx["synced"]:
                    v = fx["using"] - SYNC_TARGET
                    fx.update(voice=v, fresh=True, first=self.slen[v], rowl=self.slen[v])
                    self.started[i] = self.slen[v]
                # Use the explicit mapping or reuse kept when its column
                # is unset (SPEC.md 1.10.2).
                fx["run"] = fx["mapping"]
                # The effect runs from here: a stopped timer starts on the
                # select the row writes, bit 6 set or clear, and select 0 is
                # unassigned in that column, so a row naming a source writes
                # its timer a select that runs it (SPEC.md 1.9).
                fx["running"] = True
        if r[t + 2] & 0x80:
            if r[t + 2] & 0x40:
                fx["restart"] = True
                fx["running"] = True
            # bit 4 marks the count column's 0 as the value the MFP counts
            # 256 for, and a player reads it where the row sets this column
            # (SPEC.md 1.1, 1.9)
            if r[t + 3] or r[t + 2] & 0x10:
                fx["count"] = r[t + 3]
            fx["select"] = r[t + 2] & 7
            fx["selected"] = bool(r[t + 2] & 7)
            if r[t + 2] & 0x20:
                # the first row of the running cut, of the source last
                # started (4.3 step 6)
                fx["reset_place"] = True
                fx["place"] = tune.cuts[fx["crun"] - 1][0] if fx["crun"] else 0
        elif r[t + 3]:
            fx["count"] = r[t + 3]
        if self.starting(i, fx["idle"]):
            self.start_at(i)

    def starting(self, i, idle):
        """Whether effect i's step writes a select that starts its timer on
        a whole period, the timer stopped at the step's reset or idle
        before the write, where the effect runs on a target of a sync: its
        timer's handler is the effect's handler of a target of a sync
        (SPEC.md 4.3 step 7; 68k/player/sync.S, ymxr_ssel)."""
        k = self.playing[EFFECT + 4 * i + 2]
        fx = self.fx[i]
        return bool(k & 0x80 and k & 7 and (k & 0x40 or idle) and fx.get("synced")
                    and fx["using"] >= SYNC_TARGET and fx["source"])

    def start_at(self, i):
        """The sync at a start of effect i's voice, after the frame's
        reads in its step: to the values the next tick writes, the row of
        the source at the place, or of copy from frame the frame values
        after the row (SPEC.md 4.3 step 7). The first tick after the
        frame's register steps syncs at the row's sync length."""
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
        """Whether effect i's step writes the timer's control register:
        the row writes the select, or the source column stops the effect.
        Timers C and D share the register, and a write to it is read
        against this."""
        r = self.playing
        t = EFFECT + 4 * i
        return bool(r[t + 2] & 0x80) or (r[t + 1] & 0x80 and not r[t + 1] & 0x7F)

    def writes(self):
        """The chip writes the row makes, in order, after all four effect
        steps: the row's writes but those it leaves to the ticks of copy
        from frame."""
        writes = row_writes(self.playing)
        if self.tune.syncs and self.lengths_due:
            # the row's sync lengths current, and before them each effect's
            # handler of a target of a sync has its first tick's: the
            # current one, and the row's after a start since the frame
            # before or with a start pending (SPEC.md 4.4.1, 5.1)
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
        # Each register the row sets has the row's value as its frame
        # value, and the row leaves a register copy from frame runs on
        # after the steps to the ticks (SPEC.md 3.1.7, 4.4).
        self.row_writes = writes
        for register, value in writes:
            self.fv[register] = value
        self.point_fv = list(self.fv)
        copied = {register for i in range(4) if self.fx[i]["running"] and self.copying(i)
                  for register, _ in TARGETS[self.fx[i]["using"]]}
        left = [(register, value) for register, value in writes if register not in copied]
        # the voices the frame syncs, which the Hatari pass times (hatari)
        self.synced_now = []
        if not self.tune.syncs:
            return left
        # The sync of each voice whose bit 5 the row sets and on a register
        # of whose period no effect runs, one after another, each to the
        # voice's frame values, before the row's other writes (SPEC.md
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
        """The writes a tick of effect i makes, one a register of its
        target, and what follows: 'on', 'loop' or 'stop'."""
        fx = self.fx[i]
        at, R, RR, columns = self.tune.sources[fx["source"]]
        write = self.ticking(i)
        self.apply(write)
        # Under a cut 1 to 127 the source ends on the cut's last row L. A
        # source whose column fills its byte ends on the row its count
        # runs out at; every other ends on the marker, bit 7 of the
        # column written last, the marker's column of the row (SPEC.md
        # 3.2, 5.1 step 3).
        if fx.get("synced"):
            # the tick's sync length, and the next tick's from the row's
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
                # At the last row of the running cut, install a pending
                # start even for a repeating source. The next tick reads
                # the new source through its captured mapping, under its
                # captured cut; the kept mapping and the kept cut remain
                # unchanged (SPEC.md 4.8, 1.10.3, 1.11.3).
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
        """The writes a tick of effect i would make, the place left where
        it is."""
        fx = self.fx[i]
        if not fx["running"]:
            return None
        if self.copying(i):
            # the frame value of each register of the target, R7's with
            # bits 7 and 6 at 1, the last value through the tick's mapping
            # (SPEC.md 2.1.5, 5.1)
            writes = [(register, self.through(i, c, self.fv[register]
                                              | (0xC0 if register == 7 else 0)))
                      for register, c in TARGETS[fx["using"]]]
        else:
            at, R, RR, columns = self.tune.sources[fx["source"]]
            writes = [(register, self.through(i, c, columns[c][fx["place"]]))
                      for register, c in TARGETS[fx["using"]]]
        if fx["using"] >= SYNC_TARGET:
            # a target of a sync syncs its voice to the row's two values
            # (SPEC.md 5.1)
            (f, fine), (c, coarse) = writes
            return self.synced(fine, coarse, f, c)
        return writes

    def through(self, i, c, byte):
        """Apply the running mapping to source byte in column c. Identity
        and earlier target columns preserve the byte. For the target's
        last value, select an entry by key, preserving marker bit 7 or
        setR7 port bits 7 and 6 as applicable (SPEC.md 2.1.5). Other
        columns use the full byte key.
        """
        fx = self.fx[i]
        if not fx["run"] or c != LAST_VALUE[fx["using"]]:
            return byte
        entries = self.tune.transformations[fx["run"] - 1]
        # copy from frame reads its key in the form of its handler's column
        # (2.1.5): counted where the register fills its byte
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
        """Lookup page encoding for effect i: ports for counted setR7,
        mirror for a mapped marker column, plain otherwise
        (68k/player/lookup_pages.S, ymxr_fill).
        """
        fx = self.fx[i]
        counted = self.counted(i)
        if counted and fx["using"] == 7:
            return "ports"
        if not counted and LAST_VALUE[fx["using"]] == TARGETS[fx["using"]][-1][1]:
            return "mirror"
        return "plain"

    def moved(self, i):
        """The write a tick of effect i makes before the row's step and
        the write it makes after it, where the row moves one to the
        other, and None where the row leaves it as it is. Read before the
        frame, so the row is the one the next frame plays: a step moves
        one effect alone, and the steps before it leave this one as
        the frame before left it."""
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
        """Whether effect i's source has its column filling its byte, which
        the player's counted handler runs (68k/player/ticks.S, TICKC)."""
        fx = self.fx[i]
        if self.copying(i):
            # copy from frame runs the counted handler of its target's
            # columns (68k/player/copy.S)
            return True
        return fx["source"] != 0 and self.tune.counted[fx["source"]]

    def counting(self, i):
        """Whether effect i runs the player's counted handler: on a
        counted source, on a source of any shape that a start under a cut
        or a recut aimed it at (68k/player/cut.S), and on a target of a
        sync, whose handler is the counted one of two columns
        (68k/player/handlers.S)."""
        return self.counted(i) or (self.fx[i]["source"] != 0 and (
            self.fx[i]["counting"] or self.syncing(i)))

    def syncing(self, i):
        """Whether effect i runs on a target of a sync (SPEC.md 5.1)."""
        return self.fx[i]["running"] and self.fx[i]["using"] >= SYNC_TARGET

    def square(self, i):
        """Whether effect i's source is two rows repeating to row 0, which
        the player's square handler uses (68k/player/ticks.S, SQUARE). A
        counted source runs the counted handler at any shape."""
        fx = self.fx[i]
        if fx["source"] == 0 or self.counting(i) or self.copying(i):
            return False
        at, R, RR, columns = self.tune.sources[fx["source"]]
        return len(columns) == 1 and R == 2 and RR == 0

    def onerow(self, i):
        """Whether effect i's source is one row repeating, which the
        player's one-row handler uses (68k/player/ticks.S, ONEROW)."""
        fx = self.fx[i]
        if fx["source"] == 0 or self.counting(i) or self.copying(i):
            return False
        at, R, RR, columns = self.tune.sources[fx["source"]]
        return len(columns) == 1 and R == 1 and RR == 0

    def value(self, i, row=None):
        """Value at the handler's immediate place, or explicit row, through
        its mapping. Square and one-row handlers both use one-column
        sources.
        """
        fx = self.fx[i]
        at, R, RR, columns = self.tune.sources[fx["source"]]
        return self.through(i, 0, columns[0][fx["place"] if row is None else row])

    def wide(self, i):
        """The columns of effect i's source where it has several, which
        the player's handlers of several registers run (68k/player/ticks.S,
        TICKW), and 0 where it is one column."""
        fx = self.fx[i]
        if fx["source"] == 0:
            return 0
        if self.copying(i):
            columns = len(TARGETS[fx["using"]])
        else:
            columns = len(self.tune.sources[fx["source"]][3])
        return columns if columns > 1 else 0

    def left(self, i):
        """The rows a counted handler has left: from the row its place
        is at to the last row of the running cut, the end of the source
        under cut 0: one more than the handler's last row's place less
        its place (68k/player/ticks.S, TICKC)."""
        fx = self.fx[i]
        at, R, RR, columns = self.tune.sources[fx["source"]]
        return self.rows_of(fx["crun"], R)[1] - fx["place"] + 1

    def place_address(self, i):
        """The address the running handler's place is at: the row it
        reads in the column it writes first (68k/player/ticks.S, TICKW)."""
        fx = self.fx[i]
        if fx["place"] is None or fx["source"] == 0:
            return None
        if self.copying(i):
            # the frame value of the register the handler selects first
            return self.fv_at + self.fv_stride * TARGETS[fx["using"]][0][0] + fx["place"]
        at, R, RR, columns = self.tune.sources[fx["source"]]
        stride = (R + 1) & ~1
        return FILE + at + TARGETS[fx["using"]][0][1] * stride + fx["place"]


def ticks_at(symbols):
    """The first byte of the handlers and the installers: ymxr_handlers,
    or the first installer the link keeps where it comes before the
    handlers (YMXR.S), in a buffered core with the lookup and the deferred
    start."""
    return min([symbols[one] for one in ["ymxr_handlers"] + ["ymxr_inst%d" % e for e in range(4)]
                if one in symbols] or [0])


class Machine:
    """Emulated 68000 with chip and MFP writes recorded per call.

    A lookup tick modifies the next instruction's operand. Unicorn
    translates blocks in advance, so cached code would use the previous
    key. Mark key-byte writes, invalidate that instruction's translation
    and restart at its address. The cycle counter records it once
    (68k/player/lookup_ticks.S, LKEY).

    Load the bound tune at this machine's FILE address, computed beyond
    its code by placed. Callers read FILE after construction.

    A hook on every instruction costs about a microsecond an
    instruction, and so does the count of a limited run. A machine made
    with every hooks every instruction (_code) and counts each run, and
    its calls stop at an address (call, window_end); hook_every hooks
    every instruction of a machine from then on. Any other machine hooks
    each key's instruction (_key) and each address of a call's stops
    (_wait), reads an rte as the exception Unicorn raises at one
    (_raised), counts the instructions of a tick by its blocks (_block),
    and runs each call uncounted under the watchdog (Watchdog).
    """

    def __init__(self, code, symbols, tune_bytes, every=False):
        global FILE
        # the page area right after the player, as the tools place it after
        # the core (BINARIES.md 3.1), and the tune past it; with AREA_AFTER
        # the area past the tune, within the reach that is left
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
        # the fallback pages a frame fills (ymxr_lfill), (first, past) each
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
        # the key byte of every lookup instance: its page read's
        # displacement, low byte
        self.keys = {CODE + at + 3 for name, at in symbols.items()
                     if re.match(r"ymxr_l[a-z][0-3]b?_key$", name)}
        self.stale = False
        self.restart = None
        # the waits a call stops at (call's stops), and the one a run from
        # it passes once (go_on)
        self.stops, self.skip = set(), None
        self.counter = None
        self.until = None
        self.ending = None
        mu = Uc(UC_ARCH_M68K, UC_MODE_BIG_ENDIAN)
        mu.ctl_set_cpu_model(UC_CPU_M68K_M68000)
        # Unicorn's mem_read makes a buffer a read: a read of 16 bytes or
        # fewer through this machine, DTX's cycle counter's among them,
        # uses one (_mem_read)
        self._bytes = ctypes.create_string_buffer(16)
        mu.mem_read = self._mem_read
        # The code and the tune after it, to the workspace: -abs loads the
        # tune further off (placed).
        for at, size in ((0, 0x1000), (CODE, WORK - CODE),
                         (WORK, 0x40000), (STACK, 0x10000), (DONE, 0x1000),
                         (0xFFFF8000, 0x1000), (0xFFFFF000, 0x1000)):
            mu.mem_map(at, size)
        mu.mem_write(CODE, code)
        # the front of a set before the core, through which init and exit go
        self.entry = CODE - len(getattr(code, "front", b""))
        mu.mem_write(self.entry, getattr(code, "front", b""))
        mu.mem_write(FILE, tune_bytes)
        # the host's MFP: Timer C running for the system at 200 Hz, D
        # stopped, both enabled and unmasked as TOS leaves them
        mu.mem_write(MFP + 0x1D, bytes([0x50]))
        mu.mem_write(MFP + 0x23, bytes([192]))
        mu.mem_write(MFP + 0x09, bytes([0x30]))
        mu.mem_write(MFP + 0x15, bytes([0x30]))
        self.mu = mu
        self.psg = []
        self.mfp = []
        # with a counter, each write of the chip and the MFP in order: the
        # cycles before its instruction, the instruction's address, and the
        # write, ("psg", register, value) or ("mfp", address, value)
        self.timed = []
        self.select = None
        # each register's value as the writes leave it, which a read of the
        # select register reads where it selects the register: a sync reads
        # the coarse register's value (68k/player/ticks.S, sync.S)
        self.regs = [0] * 16
        self.stray = []
        self.palette = []
        # The image of a bound tune: DTX's init writes the ring's size into
        # the decoder's code where the table has copies (DTX, abi.md 2), so
        # a write there is the reader's, wherever the tune is loaded.
        self.images = []
        self.image(FILE, tune_bytes)
        # _write leaves a write to the vectors, the code, the workspace or
        # the stack as it is unless it reaches a key, so its hooks cover
        # the writes that start past the code and before the workspace,
        # past the stack, and on a key or the 3 bytes before it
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
        # A of #473 decision 1 runs a handler's rte inside a call
        self.rte_call = NEAR is not None
        self.stopped = None
        self.beam = 0
        self.every = False
        # the addresses of call's stops that _wait hooks
        self.waits = set()
        if every:
            self.hook_every()
        else:
            for at in sorted(at - 3 for at in self.keys):
                mu.hook_add(UC_HOOK_CODE, self._key, begin=at, end=at)
            mu.hook_add(UC_HOOK_INTR, self._raised)
            # the memory before the code and from ticks_at on, where a
            # tick runs and a call does not: a block a tick enters there
            # counts its instructions against the tick's count (_block)
            for begin, end in ((0, CODE - 1), (CODE + ticks_at(symbols), 0xFFFFFFFF)):
                mu.hook_add(UC_HOOK_BLOCK, self._block, begin=begin, end=end)
            self.blocks = {}
            self.runs_left = 0
        # the registers a call and a tick read and write, each set in one
        # call of the library
        self._call_in = Batch(mu, (UC_M68K_REG_D0, UC_M68K_REG_D1, UC_M68K_REG_D2,
                                   UC_M68K_REG_A3, UC_M68K_REG_D6, UC_M68K_REG_D7,
                                   UC_M68K_REG_A6, UC_M68K_REG_A0, UC_M68K_REG_A1,
                                   UC_M68K_REG_A2, UC_M68K_REG_SR, UC_M68K_REG_A7))
        self._call_out = Batch(mu, (UC_M68K_REG_PC, UC_M68K_REG_D6, UC_M68K_REG_D7,
                                    UC_M68K_REG_A6, UC_M68K_REG_D0))
        self._tick_in = Batch(mu, (UC_M68K_REG_PC, UC_M68K_REG_SR, UC_M68K_REG_A7))
        self._tick_sp = Batch(mu, (UC_M68K_REG_A7, UC_M68K_REG_SR))
        self._tick_out = Batch(mu, (UC_M68K_REG_A7, UC_M68K_REG_SR, UC_M68K_REG_PC))
        # the registers a tick's handler leaves, the context of the CPU a
        # tick returns to, and the one around a read of SR (status)
        self._tick_regs = Batch(mu, (UC_M68K_REG_D0, UC_M68K_REG_D1, UC_M68K_REG_D2,
                                     UC_M68K_REG_D3, UC_M68K_REG_D4, UC_M68K_REG_D5,
                                     UC_M68K_REG_D6, UC_M68K_REG_D7, UC_M68K_REG_A0,
                                     UC_M68K_REG_A1, UC_M68K_REG_A2, UC_M68K_REG_A3,
                                     UC_M68K_REG_A4, UC_M68K_REG_A5, UC_M68K_REG_A6))
        self._stopped = mu.context_save()
        self._status = mu.context_save()
        mu.hook_add(UC_HOOK_MEM_READ, self._register, begin=PSG, end=PSG + 1)
        # the timers a read of a data register reads the count of (Timers),
        # where a run fires the ticks
        self.timers = None
        # -timed (TimedTicks): the timers' time at a read, a function of
        # each MFP write, and a function run at each restart of a run
        self.clock, self.on_mfp, self.between = None, None, None
        # -masked: the stretches at an interrupt mask of 6 or more (Levels)
        self.levels = None
        mu.hook_add(UC_HOOK_MEM_READ, self._count, begin=0xFFFFFA1E, end=0xFFFFFA25)

    def _register(self, mu, access, address, size, value, data):
        """A read of the select register: the value of the register it
        selects."""
        if self.select is not None:
            mu.mem_write(PSG, bytes([self.regs[self.select & 0x0F]]))

    def _count(self, mu, access, address, size, value, data):
        """A read of a timer's data register: its main counter
        (Timers.counter), 0 for a count of 256."""
        if self.timers is not None:
            if self.clock is not None:
                self.timers.now = self.clock()
            for i, t in enumerate(TIMER):
                if address <= t["data"] < address + size:
                    mu.mem_write(t["data"], bytes([self.timers.counter(i) & 0xFF]))

    def image(self, at, tune_bytes):
        """Reader image in the bound tune at at, ending at the optional
        version 10 transformation block or file end (BINARIES.md 1.2).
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
            # the instruction after a key's write: its block translated
            # again before it runs
            self.stale = False
            mu.ctl_remove_cache(address, address + size)
            self.restart = address
            mu.emu_stop()
        elif self.rte_at is not None and self.word(address) == 0x4E73:
            self.rte_at = address
            mu.emu_stop()
        elif self.rte_call and bytes(mu.mem_read(address, 2)) == b"\x4e\x73":
            # an rte inside a call, made here: unicorn's 68000 raises an
            # exception on it (A of #473, decision 1, ymxr_pnact)
            sp = mu.reg_read(UC_M68K_REG_A7)
            sr, pc = struct.unpack(">HI", mu.mem_read(sp, 6))
            mu.reg_write(UC_M68K_REG_A7, sp + 6)
            mu.reg_write(UC_M68K_REG_SR, sr)
            self.restart = pc
            mu.emu_stop()
        elif address in self.stops:
            if self.skip == address:
                self.skip = None        # the pass go_on runs
            else:
                mu.emu_stop()           # a wait of the play call
        elif address == self.stopped and (self.until is None or self.until(mu)):
            mu.emu_stop()               # the call stopped at a boundary
        elif self.ending == "next":
            self.ending = None          # the window ended (window_end)
            mu.emu_stop()
        elif self.ending and self.word(address) == 0x46DF:
            self.ending = "next"

    def _key(self, mu, address, size, data):
        """A key's instruction: _code's first case, the instruction after a
        key's write, which LKEY places after the write."""
        if self.stale:
            self.stale = False
            mu.ctl_remove_cache(address, address + size)
            self.blocks.clear()
            self.restart = address
            mu.emu_stop()

    def hook_every(self):
        """_code on every instruction from here on, before each code hook
        added after it: a cycle counter's (CyclesOn) reads no rte, as
        _code stops a tick there. A block translated before it calls the
        hooks of the instructions a bounded hook covers, so the blocks are
        translated again, each calling the hooks of every instruction."""
        if not self.every:
            self.every = True
            self.mu.hook_add(UC_HOOK_CODE, self._code)
            self.mu.ctl_flush_tb()

    def _wait(self, mu, address, size, data):
        """An address of a call's stops: _code's case of a wait, which
        _code reads on a machine that hooks every instruction."""
        if address in self.stops and not self.every:
            if self.skip == address:
                self.skip = None        # the pass go_on runs
            else:
                mu.emu_stop()           # a wait of the play call

    def _raised(self, mu, intno, data):
        """An exception: Unicorn raises one at an rte, and with no hook of
        exceptions stops the run with UC_ERR_EXCEPTION. An rte while a
        tick runs is the tick's end, and with rte_call an rte inside a call
        returns through the frame on the stack, as _code reads them."""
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
        """A block of a tick's memory, on a machine without every: its
        instructions count against the tick's count, and a block past it
        stops the tick before the block's first instruction, short of its
        rte. The instructions of a block are those of Unicorn's translation
        block at its address, or where that block is of another size, one
        for each 2 bytes, the shortest instruction."""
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
                if self.counter is not None:
                    self.timed.append((self.counter.cycles, self.counter.pending
                                       and self.counter.pending[0],
                                       ("mfp", address + lane, byte)))
                if self.on_mfp is not None:
                    self.on_mfp(address + lane, byte)
        elif PERF and PALETTE <= address < PALETTE + 2:
            # a mark of the raster monitor: the colour, and how many chip
            # writes of the call are before it
            self.palette.append((value & 0xFFFF, len(self.psg)))
        elif address < 0x1000 or CODE <= address < CODE + self.size:
            # a vector, or the player patching itself
            if any(at in self.keys for at in range(address, address + size)):
                self.stale = True
        elif any(lo <= address < hi for lo, hi in self.images):
            pass                        # DTX's init writing its decoder
        elif self.pages[0] <= address < self.pages[1] and self.filling:
            pass                        # init writing the page area
        elif any(lo <= address < hi for lo, hi in self.falls):
            pass                        # a fill of a fallback page
        elif not (WORK <= address < WORK + 0x40000 or STACK <= address < STACK + 0x10000):
            self.stray.append((address, size, value))

    def call(self, name, a0=0, a1=0, d0=0, at=None, until=None, d1=0, d2=0, a2=None, a3=0,
             sr=0x2000, stops=()):
        """One call through the jump table, back at the sentinel. The
        core's three entries are in another order than the player's
        (BINARIES.md 2), so each set has a name a slot.

        With at, the call stops at that address and resume runs it on:
        a tick fired between the two falls there (SPEC.md 4.2.1), and the
        call's chip writes keep the order the tick fell in. With until as
        well, it stops there where until(mu) is true, so a routine every
        effect calls stops for one effect. d1, d2, a2 and a3 select the
        core init's callbacks (BINARIES.md 2.7); a2 is otherwise the page
        area of the player's init, and 0 for the core's. With stops, the
        call returns None where it stops at one of those addresses, the
        loop of a wait (go_on); sr is the status register of the call."""
        mu = self.mu
        slot = {"init": 0, "play": 4, "stop": 8, "advance": 12,
                "core-init": 0, "core-exit": 4, "core-play": 8}[name]
        self.filling = name == "init"
        sp = STACK + 0x8000
        mu.mem_write(sp - 4, struct.pack(">I", DONE))
        # the page area init fills, 0 where the tune needs none (5.1)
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
        # the file's play entry branches past a front to the core's play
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
        """One call of code at an address outside the jump table, back at
        the sentinel, with d0, a0, a1 and a2, the other registers as call
        sets them: d0 as it returns."""
        sp = STACK + 0x8000
        self.mu.mem_write(sp - 4, struct.pack(">I", DONE))
        self._call_in.write(d0, 0, 0, 0, 0x6D6D6D6D, 0x7D7D7D7D, 0x00046000, a0, a1, a2,
                            0x2000, sp - 4)
        self.psg, self.mfp, self.stray, self.palette, self.timed = [], [], [], [], []
        self.stopped, self.until, self.stops, self.skip = None, None, set(), None
        self._run(at, name)
        return self._returned(name)

    def resume(self, name="play"):
        """The call stopped at an address, run on to the sentinel."""
        at, self.stopped, self.until = self.stopped, None, None
        assert at is not None, "no call is at an address"
        self._run(self.mu.reg_read(UC_M68K_REG_PC), name)
        return self._returned(name)

    def go_on(self, name="play"):
        """A call stopped at a wait (call's stops) run on for one pass of
        the wait's loop: None where it stops at a wait again, and otherwise
        the call back at the sentinel."""
        mu = self.mu
        at = mu.reg_read(UC_M68K_REG_PC)
        self.skip = at
        self._run(at, name)
        if mu.reg_read(UC_M68K_REG_PC) in self.stops:
            return None
        self.stops = set()
        return self._returned(name)

    def pending_bits(self):
        """The pending registers IPRA and IPRB as the MFP keeps them: a
        written 0 clears a bit and a written 1 leaves it, a read finds the
        bits, and latch sets one, as a timeout the rig leaves unserved
        does (#473, decision 28). Returns latch(effect)."""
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
            # the bit of a latched tick, cleared as the 68000's acknowledge
            # clears it: whether the tick was still latched
            t = TIMER[e]
            was = bool(bits[t["ier"] + 4] & 1 << t["bit"])
            bits[t["ier"] + 4] &= ~(1 << t["bit"]) & 0xFF
            return was
        latch.acknowledge = acknowledge
        return latch

    def isr_zero(self):
        """ISRA and ISRB read 0: the rig serves each tick to its rte, so
        no interrupt is in service at a play call (#473, decision 1)."""
        def zero(mu, access, address, size, value, data):
            mu.mem_write(address, bytes(size))
        self.mu.hook_add(UC_HOOK_MEM_READ, zero, begin=0xFFFFFA0F, end=0xFFFFFA12)

    def window_end(self):
        """The stopped call run on to the instruction after the move.w
        (sp)+,sr that ends its window at level 7, where a tick due inside
        the window is served. The run is one emu_start: the status register
        read between two single steps leaves unicorn's flags of the
        instruction before it wrong for the branch after it."""
        mu = self.mu
        assert self.every, "a window's end is found on a machine that hooks every instruction"
        self.stopped, self.until, self.ending = None, None, True
        self._go(mu.reg_read(UC_M68K_REG_PC), DONE, 50_000_000)
        assert self.ending is None, "the call ran past its window's end"
        self.stopped = mu.reg_read(UC_M68K_REG_PC)

    def _go(self, at, until, count):
        """emu_start from `at`, started again where a key's write stopped
        it: the instruction there is translated afresh, and the cycle
        counter settles it once."""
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
                # the counter read the instruction before the stop, and
                # reads it again where the run starts
                counter.pending = None
            if self.between is not None:
                self.between(at)

    def _start(self, at, until, count):
        """emu_start, limited to count instructions on a machine that hooks
        every instruction, and on any other under the watchdog, with count
        the instructions a tick's blocks may run (_block)."""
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
        """The call back at the sentinel, with the registers it keeps."""
        pc, d6, d7, a6, d0 = self._call_out.read()
        assert pc == DONE, name + " did not return"
        assert not self.stray, name + " wrote outside its memory: " + repr(self.stray[:4])
        assert d6 == 0x6D6D6D6D, name + " moved d6"
        assert d7 == 0x7D7D7D7D, name + " moved d7"
        assert a6 == 0x00046000, name + " moved a6"
        return d0

    def fire(self, vector):
        """One tick through its vector, run to the handler's rte, on the
        stack and the registers as they are: the frame the handler
        returns through is pushed below the stack pointer it finds, so a
        tick inside a stopped call leaves the call as it was. The run goes
        on from the CPU's context saved before the tick, with the data and
        address registers the handler leaves: A7, PC and the status
        register are as the run stopped, with exact condition codes. The
        condition codes in the frame are those of a read of SR (status)."""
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
        """One tick through its vector, outside any call."""
        self._tick_out.write(STACK + 0x8000, 0x2000, DONE)
        self.psg, self.mfp, self.stray = [], [], []
        self.timed = []
        self.fire(vector)

    def _read(self, at, size):
        """size bytes at `at`, 16 at most, read with one call of the
        library (uc_mem_read)."""
        status = uclib.uc_mem_read(self.mu._uch, at, self._bytes, size)
        if status:
            raise UcError(status, at, size)
        return self._bytes[:size]

    def _mem_read(self, at, size):
        """Unicorn's mem_read of this machine."""
        if size > 16:
            return Uc.mem_read(self.mu, at, size)
        return bytearray(self._read(at, size))

    def byte(self, at):
        return self._read(at, 1)[0]

    def place(self, at, off):
        """The row a handler reads: the field is the row's address, and
        under the PC-relative build its displacement from the field."""
        if not PCREL:
            return self.long(at + off)
        one = self.word(at + off)
        return at + off + (one - 0x10000 if one >= 0x8000 else one)

    def word(self, at):
        return int.from_bytes(self._read(at, 2), "big")

    def long(self, at):
        return int.from_bytes(self._read(at, 4), "big")

    def status(self):
        """The status register, the condition codes left as they were
        (status)."""
        return status(self.mu, self._status)


def status(mu, context):
    """The status register of machine mu, read with the condition codes
    left as they were. After a run stops inside a translation block,
    Unicorn's read of SR returns wrong condition codes and leaves them for
    the instructions after the stop (flags_check), so the read comes
    between a save of the CPU's context into context and its restore. The
    mask bits read are exact, and the condition codes read are not."""
    mu.context_update(context)
    sr = mu.reg_read(UC_M68K_REG_SR)
    mu.context_restore(context)
    return sr


def flags_check():
    """The condition codes across a stop and a read of the status register
    (status): a run stopped after an and.w that clears Z, before a bra.w to
    a beq, and resumed. The beq falls through to the moveq that sets d2;
    under Unicorn 2.1.4 a plain read of SR at the stop sets Z, and the beq
    branches past it."""
    mu = Uc(UC_ARCH_M68K, UC_MODE_BIG_ENDIAN)
    mu.ctl_set_cpu_model(UC_CPU_M68K_M68000)
    mu.mem_map(0x1000, 0x1000)
    # moveq #0,d1; move.b #$82,d1; bpl.w; and.w #$7F,d1; bra.w; beq.s; moveq #1,d2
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
    """Registers of a machine read or written in one call of Unicorn's
    library, in the order of the list (uc_reg_read_batch, uc_reg_write_batch)."""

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
    """The limit of a run of a machine that leaves most instructions
    without a hook: a thread stops a run past RUNAWAY seconds, where a
    machine that hooks every instruction counts 50,000,000 instructions
    of a call. A count hooks every instruction (Machine). With
    YMXR_LONGEST each process of a run adds to that file the longest
    run it watched and the address the run started at (report)."""

    RUNAWAY = 60.0

    def __init__(self):
        self.forget()
        self.longest = (0.0, 0)
        os.register_at_fork(after_in_child=self.forget)

    def forget(self):
        """No run and no thread: a forked process (in_parts) starts with
        no thread."""
        self.running = []               # (machine's Unicorn, its start) a run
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
    """The MFP's four timers as the player programs them, in MFP clocks:
    which run, at what period, and when each next fires. Fed the MFP
    writes as they come, in order."""

    def __init__(self, effects, mode, count, ier, imr):
        self.effects = effects          # the effects the tune runs: only
                                        # their timers are the player's
        self.mode = list(mode)          # the control field, 0 stopped
        self.count = list(count)
        self.pending = [None] * 4
        self.phase = [float(PRESCALER[self.mode[i] & 7] * self.count[i]) for i in range(4)]
        self.restarts = [0, 0, 0, 0]
        self.now = 0.0                  # where the writes fall: 0 at a
                                        # frame, a tick's time inside one
        self.ier = dict(ier)            # by register address
        self.imr = dict(imr)
        self.left = [None] * 4          # the main counter a stop leaves,
                                        # which a select resumes from
        self.claims = None              # a tune with a claim list: the
                                        # claims byte of the workspace as
                                        # the machine has it (claims_of)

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
        """The timers as they are, for back."""
        return {name: copy.copy(getattr(self, name)) for name in self.KEPT}

    def back(self, kept):
        """The timers as keep found them, or another machine's."""
        for name, value in kept.items():
            setattr(self, name, copy.copy(value))

    def claimed(self, i):
        """Whether effect i's timer is the player's: every timer of the
        tune's effects in a tune without a claim list, and in a tune with
        one each from a claim to the restore after it (SPEC.md 3.6). Between
        a restore and a claim the host's timer runs as the host set it,
        and the model reads its time to the next fire where the claim left
        it, as a timer init stops."""
        return self.claims is None or bool(self.claims() & 1 << i)

    def apply(self, writes):
        """The MFP writes of a call, in order.

        A control register of 0 stops the main counter at its count, and
        a select written to the stopped timer starts it: the counter
        counts on from there, one prescaler's period a count, so a
        timer a tick halted counts a whole period from the select. The
        data register written while the control register is 0 loads the
        counter, and a select written to a running timer keeps its count
        (SPEC.md 1.9)."""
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
        """The data register of effect i's timer as a read finds it: the
        main counter, which for a running timer is the time to its next
        fire in periods of the prescaler, rounded up, and for a stopped
        one the count the stop left or the data register loaded."""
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
        """The ticks due in the next `clocks`, each effect in turn as its
        time comes; a handler run in between may reprogram a timer."""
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
        """The effect of the soonest tick due before limit, or None."""
        soonest = None
        for i in range(4):
            if self.live(i) and self.phase[i] < limit and (
                    soonest is None or self.phase[i] < self.phase[soonest]):
                soonest = i
        return soonest

    def fire_soonest(self, limit):
        """The soonest tick due before limit, as due yields it, its time in
        now: the effect, or None."""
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
        """The next tick of effect i where it is due before limit, as
        fire_soonest makes it: True, its time in now; False where it is
        not due."""
        if not self.live(i) or self.phase[i] >= limit:
            return False
        if self.pending[i] is not None:
            self.count[i] = self.pending[i]
            self.pending[i] = None
        self.now = self.phase[i]
        self.phase[i] += self.period(i)
        return True

    def fire_now(self, i, now):
        """The next tick of effect i moved to now, the timeout and the
        reload with it, as the tick of a plain player whose timer timed out
        then (#473, decision 28): its time, the time it had."""
        was = self.phase[i]
        if self.pending[i] is not None:
            self.count[i] = self.pending[i]
            self.pending[i] = None
        self.now = now
        self.phase[i] = now + self.period(i)
        return was

    def shift(self, clocks):
        """The times of the running timers from the next frame's play call,
        clocks on: the end of due, where the ticks are fired one at a time."""
        self.now = 0.0
        for i in range(4):
            if self.mode[i] and self.claimed(i):
                self.phase[i] -= clocks

    def expected(self, i, clocks):
        """How many ticks of effect i the next `clocks` have room for, the phase
        advanced: the count the real MFP fires, within one."""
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
    """The claims byte of the workspace as the machine has it, read through
    a function at each look (SPEC.md 3.6): bit i set while the tune has
    the timer of effect i. None for a tune without a claim list, whose
    timers are the tune's from init to stop: a link for a set of such
    tunes leaves the code of the list out, and the byte with it."""
    if not listed:
        return None
    at = workspace + equate("WS_CLAIM", symbols) + equate("CL_CLAIMS", symbols)
    return lambda: m.byte(at)


def host_kept(m, i, host, host_mfp, where):
    """The timer of effect i with the host's settings: its vector, its
    bits of the control register, and its enable and mask bits, as init
    found them."""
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
    """The effects whose timers the tune has after the call of frame f,
    bit i for effect i, read off the claim list (SPEC.md 3.6): the claims
    at init and the effects the list leaves out, then each entry of the
    row of each call to f, in the list's order. f of -1 is after init."""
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
    """Whether row r runs effect i: sets its source, control, mapping or
    cut column, or a count, as the effect's head reads them (SPEC.md
    4.1.1), which the fill claims each implicit timer before. A row that
    sets the target column alone leaves the timer as it is."""
    t = EFFECT + 4 * i
    m = r[tune.mapping_at + i] if tune.mapping_at is not None else 0
    x = r[tune.cut_at + i] if tune.cut_at is not None else 0
    return bool((r[t + 1] | r[t + 2] | m | x) & 0x80) or r[t + 3] != 0


# The frames a boundary run plays at most. A tick is fired at a boundary
# on the first row that moves what the effect's tick writes, so a tune
# whose rows move few of them is read at the boundaries its first
# INSIDE_FRAMES rows reach.
INSIDE_FRAMES = 2000


def widens(tune, r, i):
    """Whether row r starts on effect i, through ymxr_widestart, a source
    of several columns or a counted source, of more than one row, with the
    timer running on, and leaves the source column of each effect before
    it unset."""
    t = EFFECT + 4 * i
    s = r[t + 1] & 0x7F if r[t + 1] & 0x80 else 0
    return bool(s) and tune.sources[s][1] > 1 \
        and (len(tune.sources[s][3]) > 1 or tune.counted[s]) \
        and r[t + 2] & 0xC0 != 0xC0 \
        and not any(r[EFFECT + 4 * j + 1] & 0x80 for j in range(i))


def aims(tune, r, i):
    """Whether row r starts on effect i, at the frame, a source the
    general handler runs, a column of more than two rows or of a loop,
    with the timer running on."""
    t = EFFECT + 4 * i
    s = r[t + 1] & 0x7F if r[t + 1] & 0x80 else 0
    if not s or s == tune.copy or tune.counted[s] or len(tune.sources[s][3]) != 1:
        return False
    _, R, RR, _ = tune.sources[s]
    return (R > 2 or RR != 0) and r[t + 2] & 0xC0 != 0xC0 and r[t + 2] & 0x88 != 0x88


def reaches(model, i, kind):
    """Whether the next frame reaches boundary kind from inside. Lookup
    cases are a page switch between transformations, a lookup-start
    window and a square-level remap. Each requires a running timer
    without reset. Effect heads and the end of effect processing occur
    on every row.

    Identity starts also expose windows in ymxr_widestart for
    multi-column or counted sources, and in the general handler start.
    Earlier effects must leave their source columns unset so the
    selected effect reaches the shared routine first.
    """
    if kind is None:
        return True
    r = model.tune.rows[model.row]
    t = EFFECT + 4 * i
    at = model.tune.mapping_at
    m = r[at + i] if at is not None else 0
    if kind in ("wide", "wide end", "aim", "aim end"):
        # a start through a transformation runs ymxr_lstart in its place,
        # and a start under a cut ymxr_xstart (68k/player/cut.S)
        if m & 0x7F if m & 0x80 else model.fx[i]["mapping"]:
            return False
        if model.tune.cut_at is not None:
            x = r[model.tune.cut_at + i]
            if x & 0x7F if x & 0x80 else model.fx[i]["cut"]:
                return False
        if kind in ("aim", "aim end"):
            return aims(model.tune, r, i)
        return widens(model.tune, r, i)
    fx = model.fx[i]
    if r[t + 2] & 0x80 and r[t + 2] & 0x40:
        return False
    if kind in ("page", "square"):
        if r[t + 1] & 0x80 or not m & 0x80 or not fx["running"] or fx["pending"]:
            return False
        n = m & 0x7F
        if kind == "square":
            return model.square(i) and n != fx["run"]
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
        # a start under a cut runs ymxr_kstart, apart from these windows
        x = r[model.tune.cut_at + i]
        if x & 0x7F if x & 0x80 else fx["cut"]:
            return False
    if source == model.tune.copy:
        # copy from frame starts on a counted kind, in the window of every
        # kind (68k/player/copy.S, ymxr_copylook)
        return kind == "window"
    at, R, RR, columns = model.tune.sources[source]
    if kind == "window counted once":
        return bool(r[t + 2] & 0x80) and model.tune.counted[source] and R == RR == 1
    shaped = not model.tune.counted[source] and len(columns) == 1 and R <= 2 and RR == 0
    # a marked source of one column starts in the window of the general
    # kind (ymxr_lkwindow), every other in the window of every kind
    one = not model.tune.counted[source] and len(columns) == 1
    return not shaped and one == (kind == "window one")


def inside(code, symbols, bound, tune, workspace):
    """Inject a tick at a frame boundary and compare with the model
    (SPEC.md 4.2.1). Before an effect step, ticks use its previous
    values; afterward they use the updated values. Continue playback
    around the boundary so source places advance normally. Return
    boundary kinds, with None for effect heads and the end of effect
    processing.

    Start windows in ymxr_widestart and the general handler cover place
    reads and writes. A tick before the window advances the old place
    before the start reads it. A tick due inside the window runs
    afterward on the new source.

    Lookup cases add the atomic page-byte switch, the lookup-start
    window and the square-level remap window. Before a page switch, a
    tick uses the previous mapping; ticks delayed by a level-7 window
    use the updated effect.
    """
    if not tune.effects:
        return []
    at = []
    for i in range(4):
        if tune.effects & 1 << i:
            # The boundaries inside a step first, since a few rows reach
            # them. The head of an effect the tune does not run is branched
            # over; the point after effect 3 is reached on every row.
            if "ymxr_look" in symbols and tune.effects & 0x20:
                # the remap's piece of the effect's frame code, which a
                # linked player keeps where the effect maps a value
                if "ymxr_tick%d_rpage" % i in symbols:
                    at.append((i, i, CODE + symbols["ymxr_tick%d_rpage" % i], "page"))
                at.append((i, i + 1, CODE + symbols["ymxr_lwindow"], "window"))
                # A counted one-row source can stop the timer before
                # the frame writes its select.
                at.insert(0, (i, i + 1, CODE + symbols["ymxr_lwindow"], "window counted once"))
                at.append((i, i + 1, CODE + symbols["ymxr_lkwindow"], "window one"))
                at.append((i, i + 1, CODE + symbols["ymxr_rlevel"], "square"))
            if any(widens(tune, r, i) for r in tune.rows):
                # the window of the start of several columns, in a player
                # that has the routine: one linked for a tune without such
                # a source leaves it out (doc/LINKER.md)
                wide = CODE + next(a for a in range(symbols["ymxr_widestart"], len(code), 2)
                                   if code[a:a + 6] == b"\x40\xe7\x00\x7c\x07\x00")
                at.append((i, i, wide, "wide"))
                at.append((i, i + 1, wide + 6, "wide end"))
            if any(aims(tune, r, i) for r in tune.rows):
                lo = symbols["ymxr_tick%d_aim" % i]
                aim = CODE + next(a for a in range(lo, len(code), 2)
                                  if code[a:a + 6] == b"\x40\xe7\x00\x7c\x07\x00")
                at.append((i, i, aim, "aim"))
                at.append((i, i + 1, aim + 6, "aim end"))
            at.append((i, i, CODE + symbols["ymxr_tick%d_over" % i], None))
            at.append((i, 4, CODE + symbols["ymxr_tick3_done"], None))
    m = Machine(code, symbols, bound, every=True)
    model = Model(tune)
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
            # a boundary inside a step is reached in a pass and a loop or
            # not at all
            left = [one for one in left if one[3] is None]
        # past the last row of a tune that plays once the call reports the
        # end (4.6), and the model has no row to read
        if not left or model.row == tune.R:
            break
        # the first boundary left whose effect this row moves: where the
        # row leaves every one of them as it is, the two readings at
        # each boundary are one and the row plays as a frame of a run. A
        # remap writes its page byte at the page switch where the effect's
        # record has its cache in force, FX_LOK, and runs ymxr_remap
        # otherwise, as after the arming of a deferred start; the rig reads
        # FX_LOK off the player, and the model tracks no cache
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
            # a routine every effect calls stops for effect i, whose record
            # it reads through a3
            record = workspace + equate("WS_FX", symbols) + i * equate("FX_SIZE", symbols)
            m.call("play", a0=workspace, at=address,
                   until=None if kind in (None, "aim", "aim end") else
                   (lambda mu: mu.reg_read(UC_M68K_REG_A3) == record))
            level = (m.status() >> 8) & 7
            if kind in ("window", "window counted once", "window one", "square",
                        "wide end", "aim end"):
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
                # a boundary inside step i, after its window: the sync at a
                # start of the step comes after the tick, and reads the
                # place the tick leaves
                model.starts = [one for one in model.starts if one[0] != i]
            pre = model.started_writes()
            write, ended = model.tick(i)    # the place stepped, as a tick steps it
            assert write == (was if step <= i else then), \
                "frame %d: the model reads effect %d at boundary %d as %s, not %s" % (
                    f, i, step, write, (was, then))
            if within and ended == "stop" and model.fx[i]["selected"]:
                # a tick inside the step, after the start and before the
                # rate's writes, that ends a source that plays once: the
                # select the step writes after it starts the timer again,
                # its place at the last row (SPEC.md 1.9.4, 5.1 step 5)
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


def built(name, tune, checked=False):
    """A tune written here through YMXS's form rather than converted from a
    dump, as a file to play: ymxs-to-ymxr converts it, and the version word
    of the file comes back beside its path (SPEC.md 3.3.5). With checked,
    the tool reports no warning: YMXS's check of the writing rules finds
    none (YMXS, SPEC.md 6.3; tools.md 7.2)."""
    code, out, err = ran([os.path.join(ROOT, "bin", "ymxs-to-ymxr"), "-silent"],
                         json.dumps(tune).encode())
    assert code == 0, err.decode()
    warned = [line for line in err.decode().splitlines() if ": warning: " in line]
    assert not checked or not warned, "%s: %s" % (name, warned[0])
    at = os.path.join(tempfile.mkdtemp(), name + ".ymxr")
    with open(at, "wb") as f:
        f.write(out)
    return at, struct.unpack(">H", out[4:6])[0]


def unplaced(code, symbols):
    """A start that moves no place, and no start on that timer before it:
    the place is row 0 of the source the row names (SPEC.md 4.1 step 4).

    The tune is written through YMXS's form with placeReset clear, which
    ymxs-to-ymxr writes as bit 5 at 0 (doc/ymxs.md). The model reads the
    place as row 0 and check reads the player against it.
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


def effects_tune(title, rows, sources, timers, registers=None, repeat=0,
                 transformations=None, cuts=False, copies=False):
    """Build YMXS JSON from timer operations. Each timer maps row numbers
    to start, retune or stop tuples; sources are numbered from 1 and
    contain name, values and repeat position.

    Without transformations, emit version 5. With (name, entries)
    tables, emit version 7: starts append a mapping after deferred, and
    ("remap", mapping) changes it. Mapping 0 is identity; a nonempty
    mapping lists one part per target value, 0 for identity or a table
    number (YMXS, json.md 6.7). With cuts, emit version 8: a start's
    tuple has its cut, (first, last), after its mapping, the whole table
    where it is absent, and ("recut", first, last) recuts (json.md 6.1).
    With copies, emit version 9, its columns those of version 8: a start
    of source 0 starts copy from frame, its cut the one row of it (YMXS,
    SPEC.md 3.8). A remap to mapping 0 in a tune that maps through no
    transformation emits version 7 with no transformation.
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


# The tunes of the check of cuts, each built once a run (cut_cases).
_CUT_TUNES = []


def cut_cases():
    """The tunes of the check of cuts, each as (title, path, deferred):
    deferred where a row defers a start. A cut whose first row is past row
    0 and which excludes its source's repeat row, its place's reset after a
    recut to the whole table, and the reset of a source of one row started
    under cut 0 on a timer that cuts, with no source of several columns; a
    start at the running row, inside a cut and outside it; a source that
    plays once, stopped at the cut's last row and started again at that row
    by a select; a square, a source of one row and a counted source under a
    cut, recut to the whole table and back, and a place's reset of the
    source of one row after its recut; a recut on a stopped timer, read
    by the start after it; starts under the whole table after a cut, and a
    place's reset after each, and recuts of a loop and a square started
    under the whole table, the square's to its two rows and then to one;
    deferred starts under a cut, at L + 1 of the
    running cut and at the cut's first row, with a recut between them on
    the handler the first switched to, and between a cut and the whole
    table; recuts while a start is pending, of the general handler and of a
    square; sources of two and three columns, marked and counted, under a
    cut, and marked ones under the whole table, which a recut moves to the
    counted handler; starts through a transformation under a cut, of a marked source, a
    counted one and a square, remaps under a cut to and from the identity,
    and recuts of a lookup instance, beside a timer that maps a source under
    the whole table; deferred starts under a cut through a transformation
    and of two columns, recut while pending; deferred starts through a
    transformation under the whole table, of marked sources, a counted one
    and a square, recut after the switch; deferred starts after the halt of a
    source a deferred switch started, with a recut after each second one; the
    timers that share a control register; and a source that plays once, which
    following follows, recut on its running timer to a longer cut and to a
    shorter one, then recut after its halt (#473, stage 2c's rule 2). The third
    and the last retune an idle timer and the fifth recuts one, which
    YMXS's check of the writing rules warns of (YMXS, SPEC.md 6.3), and
    every other follows the rules."""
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
                3: recut(1, 1)}}),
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
    """Check starts, recuts and places' resets under a cut, tick by tick and
    every frame against the reader's record (SPEC.md 1.11, 4.3.2, 5.1), on
    the tunes of cut_cases."""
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


# The tunes of the check of copy from frame, each built once a run
# (copy_cases).
_COPY_TUNES = []


def copy_cases():
    """Tunes that start copy from frame, each (title, tune file): on a
    register of each kind of handler and on targets of two and three
    registers, the rows setting each register copy from frame runs on;
    copy from frame replaced by a source and replacing one, at the frame
    and deferred, the place of each deferred start kept, recut to its one
    row and a deferred start after the recut, stopped and started again;
    and beside a source mapped through a transformation, its timer
    remapped to mapping 0 (SPEC.md 3.1.7, 4.8, rule 2(j))."""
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
    """A tune whose deferred starts leave the timer running and change its
    prescaler, as (title, tune file) in a list: under -near the tick that
    reads the last row of the running source comes within G before the
    play call that arms each, so the call makes the start (buffer.S,
    ymxr_ptailn), and the count the timer has left counts on at the new
    prescaler, 200 for 10 on Timer A and 10 for 50 on Timer B. Each start
    is of a source that plays once, whose halt comes a frame later where
    the model puts the first tick a period past the call, on Timer A, and
    a frame earlier where it leaves the prescaler out, on Timer B; and the
    deferred start of Timer A after its halt starts at the frame, the
    timer stopped."""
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


# The tunes of a file of ym/ticked, by its name, each built once a run.
_TICKED = {}


def ticked_tunes(name):
    """The tunes of ym/ticked/<name>.json, as (title, tune file) in a list."""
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
    """A tune whose deferred starts switch 96 cycles past a play call, in a
    frame whose row writes the same timer, as (title, tune file) in a
    list. The timers tick three times in a frame and 48 cycles, and the
    running source of six rows ends two frames after its start, so a start
    armed at each odd row has its switch at the tick just past the call of
    the row after it. At every G of the tools the call performs that
    switch before the row's writes (buffer.S, ymxr_pnatonce), and the
    timer's later ticks come up to G early. The starts leave the timer
    running. The rows write, in turn, the rate alike, another count, the
    place, and the timer and the place on Timer A; a start that resets
    neither the timer nor the place, one that resets the place, one that
    resets both and one of a source that plays once on Timer B; another
    deferred start on Timer C; and on Timer D another prescaler, the
    prescaler back, and a stop."""
    if _NEAR_SWITCHES:
        return _NEAR_SWITCHES
    title = "deferred switches just past a call whose row writes the timer"

    def start(source, target, tr, pr, deferred=0):
        return ("start", source, target, 200, 82, tr, pr, deferred)

    def pairs(target, *ops, first=1):
        # a start, then a deferred one at each odd row and an op after it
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
    """Three tunes for a call that comes at the tick of a switch, under
    -neara, as (title, tune file) in a list. A deferred start of Timer A
    resets the timer and the place, and has its switch 96 cycles past the
    play call of the second row after it. In the first tune the row after
    the switch sets another count, against the timer the latched tick
    started. In the second a row of Timer D sets another count in the frame
    of the switch, where a tick of Timer D comes 48 cycles past the play
    call: a call at the switch's tick comes after that tick, the model has
    the row before it, and the run ends there (NearModel.slip). In the
    third that row starts a source that plays once and resets the timer and
    the place: the tick is the last of the source before it."""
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
    """The tunes of ym/ticked/pending-rows.json, as (title, tune file) in a
    list: deferred starts with a row that writes the running timer before
    the tick of the switch. The count and the select of such a row are the
    running timer's (SPEC.md 4.8), so the switch comes at another tick,
    which the model predicts again (buffer.S, ymxr_mprate), and after it
    the timer runs at the start's count until a row writes one. The tunes
    have counts shorter and longer than the one before, a prescaler, the
    timer's reset and the place's, a row and a start after the switch, a
    running source that plays once, a start replaced and one dropped while
    pending, a recut between two counts, a source that plays once under a
    cut of its first rows, and the gap. Each timer remaps after the last
    halt, which reads the select."""
    return ticked_tunes("pending-rows")


def dropped_starts():
    """The tunes of ym/ticked/dropped-starts.json, as (title, tune file) in
    a list: a row that drops a deferred start before its switch, and a
    deferred start after the halt of the source that row or a later one
    started. The model follows the running timer on from the anchor of the
    dropped start (buffer.S, ymxr_mdrop), so it has the halt, and the last
    start is a start at the frame. The tunes drop the start by a start of
    a source that plays once or loops and by a stop, after a row that
    wrote the rate, beside a running source that plays once, after a
    switch, and under a cut and a recut. Timer D of the last tune drops it
    by a start that resets the timer and the place."""
    return ticked_tunes("dropped-starts")


# The tunes of sweep_cases, each built once a run, and the frame length of
# each by its path, in MFP cycles.
_SWEEPS = []
SWEEP_LENGTH = {}


def sweep_cases():
    """The tunes of -timed that move one tick through the play call, as
    (title, tune file) in a list, the tunes of the lookup under -map
    alone. A tick comes every 49,200 MFP cycles, 200 times 246, and a
    frame is 1 over the rows of the loop longer, a quarter of a cycle at
    least, so each row of the loop has its tick 3.3 CPU cycles earlier in
    the call than the time before, less than an instruction. Under the
    deferred starts, whose loops are of 8 and 16 rows, that is 6.5 and 13
    cycles. The rows of the loop start, remap, recut or retune the timer,
    two sources or two targets in turn, so a tick between any two writes
    of the operation reads operands of both. Row 0 starts the timer at a
    count of one more, which row 1 sets back, so the first ticks come
    after the call's end.

    A start that resets the timer sets the place of the ticks after it.
    Those starts, and the stops, come 1, 2 and on up to 76 frames after
    the start before, at a frame 1.6 cycles longer, so the tick comes 5 CPU
    cycles earlier at each.

    A deferred start comes at the tick that reads the last row, and the
    run's G of 0 leaves out the test of such a tick near the call
    (BINARIES.md 2.12), which -near checks. The timer of those tunes ticks
    three times in two frames: the tick inside the call reads another row,
    and the last row comes in the middle of a frame.

    Under copy from frame one tune has rows that set the register of the
    ticks alone, and the other rows that set R8 and R9, one of which the
    ticks write and the call the other. The buffered player sets the frame
    values of a row before it writes a register, an order of SPEC.md 4.4,
    so a tick between the two writes R9 of the row before the call writes
    R8 of it (PlacedTicks)."""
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
        """A timer whose rows from row 2 on are ops, None a row without
        one: first, or the first of ops, at row 0."""
        first = first or ops[0]
        count = first[4]
        rows = {0: first[:4] + (count + 1,) + first[5:], 1: ("retune", 200, count, 0, 0)}
        rows.update((k, op) for k, op in enumerate(ops, 2) if op)
        return rows, len(ops) + 2, 2, max(1 / len(ops), 0.25)

    def apart(*ops):
        """A timer whose rows are ops in turn, each n frames after the one
        before, n 1 to 76."""
        ats = [n * (n + 1) // 2 for n in range(77)]
        return {at: ops[n % len(ops)] for n, at in enumerate(ats)}, ats[-1] + 1, 0, 1.6

    def beside():
        """A timer that defers a start two frames after each reset of the
        timer and the place. The resets come in turn with stops, each stop
        with a start a frame later whose row leaves the place as it is, 4,
        6 and on up to 98 frames after the row before."""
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
    """Check copy from frame tick by tick and every frame against the
    reader's record (SPEC.md 3.1.7, 4.4, 5.1), on the tunes of
    copy_cases."""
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
    """Check deferred starts tick by tick (SPEC.md 4.8): the last row ends
    even a repeating source, installs the pending start, and the next
    tick reads the new source. Cover handler shapes in both banks,
    cancellation/replacement, stopped timers, place modulo and shared
    timer control.

    With lookups, also compare frame records. Check captured mappings in
    both banks for square, one-row and multi-column sources; remaps
    while pending; later reuse of kept; identity/lookup transitions; and
    replacement by another mapped start. Pending retains its mapping
    while remaps change current ticks (SPEC.md 1.10.3).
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
    return ("deferred starts: %d tunes, every tick against the model, and the %d that map"
            " a value every frame against the reader's record; a stop at each of %d frames"
            " with a start pending writes the hooked word back" % (played, mapped, stops))


def pending_stops(title, at, rows, code, symbols):
    """Stop the player at each frame that leaves a deferred start pending,
    and check that the stop writes each hooked word back (SPEC.md 4.8). A
    set inits one loaded player for each subtune, and a hook left in a
    handler sends the next subtune's tick at its last row into the
    installer of the start armed before. The rows play with no tick
    fired, so a start armed on a running timer stays pending until a row
    drops or replaces it. Returns the count of frames stopped at."""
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
    """Tune-file header fields: version, source count, DTX3 offset,
    optional transformation-index offset of versions 10 to 16, and
    source-index offset: 16, 20 in version 10, 24 in versions 11 to 15
    after the cut index's, and 28 in version 16 after the claim list's
    (SPEC.md 3.3).
    """
    version = struct.unpack(">H", file[4:6])[0]
    return (version, file[9], long_at(file, 12),
            long_at(file, 16) if version >= MAPPED else None,
            {MAPPED: 20, CUT: 24, COPY: 24, SYNC: 24, EVEN: 24, LENGTH: 24,
             CLAIM: 28}.get(version, 16))


def edited(file, edits):
    """A tune file with columns of its rows set by hand: `edits` maps a row
    and a column to the byte of the column there. The DTX3 table is read
    out and packed again through dtx-write at its unit, its ring, its
    copies and its period multiple (DTX3 header fields at 16, 18 and 19,
    the multiple's log2 in bits 2 and 3 of 19), and the sources follow it,
    each on a long and their index entries moved, every other byte as it
    was (SPEC.md 3.3.1). Copy from frame, index entry S of version 12, has
    no table, and its entry stays 0 (3.1.7)."""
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
    """A tune file with sources in the other form of SPEC.md 3.1.6: `forms`
    maps a source's number to the column of its marker (2.1) and whether
    it is counted. A counted source has bit 31 of its index entry set and
    the marker cleared from the last row of that column; a marked one has
    bit 31 clear and the marker set there, the form of 2.1.4 on
    setEnvelope. Every other byte as it was. YMXS's writer encodes each
    such source in the other form (3.1.6)."""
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


# Version 9 fixtures used to measure frame overhead with lookup support
# against the core without it (performance.md, A remap at the frame).
# Build once per run. Each table row identifies a measured path,
# starting with an effect's head.
_V9 = []
V9_PATHS = (("the head of each effect the tune runs, a frame", None),
            ("a start at row 0", "start"),
            ("a start at the running source's row, after a source that steps a place",
             "start kept"),
            ("a start of a counted source or of one of several columns", "wide start"),
            ("a square's start at row 0", "square start"),
            ("a square's start at the running source's row, after a source that steps a"
             " place", "square start kept"),
            ("a place's reset", "reset"),
            ("a square's place reset", "square reset"),
            ("a counted source's place reset", "counted reset"),
            ("a place's reset of a source of several columns", "wide reset"))


def v9_tunes():
    """Tunes that map no value, each (title, tune file, the path of each
    row that starts a source or resets its place, by row), on effect A
    alone: a source of one column and a square, each started at row 0
    and at the running source's row, after a source that steps a place,
    and its place reset; and a source of several columns and a counted
    source, each started and its place reset (V9_PATHS)."""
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
          20: (start(2, 8), "square start")}),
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


# A volume's change through copies of a source, on the cores without the
# lookup (performance.md, A remap at the frame): the rows of COPY_ROWS
# each start the other of two sources at the running source's row.
_COPIES = []
COPY_ROWS = (5, 11, 17)


def copies_tune():
    """A tune that maps no value, on effect A alone: two marked sources of
    one column and four rows, the second the first at a lower volume,
    the first started at row 0 and then each row of COPY_ROWS a start of
    the other with timerReset and placeReset clear, so the timer runs on
    and the place is the running source's row."""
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


# The tunes that map a value (SPEC.md 1.10), built once a run (mapped_tunes).
_MAPPED = []

# Handler names used by mapped sources: lookup kind, square or one-row.
# Preserve these after run or mapped clears the active field (running).
RAN = set()

# The effects whose running page is in their fallback (pages).
FELL = set()

# Where Machine puts the page area: right after the player, as the tools
# put it after the core, or past the tune (fallbacks).
AREA_AFTER = False

# Each copy init makes into the page area, (its fill kind, E): the cycles
# from ymxr_fill to the return into ymxr_prefill, over the tunes a run of
# -cycles plays (check).
INIT_COPIES = {}

# Each call of the sync at a start's routine from an effect's select site
# (68k/player/sync.S, ymxr_ssel), over the tunes a run of -cycles plays
# (check), from the site's bsr.w to the instruction after it: the cycles of
# a call that leaves the select to the site, by "other", a handler other
# than a target of a sync's, or "counts", the timer running; of each read of
# the voice's row (ymxr_srds), its rts aside; and of each sync at a start
# less that read, by (the source, "rows" or "copy", the sync length, whether
# the row resets the place, the effect, whether the core has the lookup).
START_COSTS = {"other": set(), "counts": set(), "read": set(), "starts": {}}

# Number of lookup tunes before the ordinary fixtures in
# patched_code_follows_the_subtune.
SET_MAPPED = 6


def mapped_tunes():
    """Lookup fixtures as (title, tune file, handler kinds). Encode YMXS
    version 7 through ymxs-to-ymxr. edited adds raw-column cases;
    reformed adds source encodings omitted by the writer.

    Coverage includes sample-volume fades; square and one-row
    immediates; identity/lookup transitions; remaps on idle and stopped
    timers; byte keys; all eligible last-value columns; short tables;
    a table of 32 entries in the mirror and the plain form; and setR7
    port bits.

    State cases cover target-only rows, place preservation/reset, remap
    with retune/reset, shared C/D control, ignored mapping on stop, and
    remap with a target-column change. Encoding cases cover marker
    mirrors, plain pages, legacy marked envelopes and counted
    multi-column sources.

    Playback reaches loop and stop paths across handler kinds and
    effects, including four counted sources remapped through full
    byte-key tables in one frame (performance.md, The cost of 34
    columns). deferred checks mapped deferred starts separately.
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
        ("a mapped square and its remap", [square], [("V10", V10), ("V5", V5)],
         {"A": {0: start(1, 8, [1]), 6: remap([2]), 12: remap(0), 18: remap([1])}},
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
    """Play mapped_tunes tick by tick against the model and frame by frame
    against the reader record (SPEC.md 7). Check all lookup shapes and
    inject ticks at the three lookup boundaries (inside). Without lookup
    support, require init to reject each fixture, then play the first on
    a supported build; -map plays all of them (BINARIES.md 1.5).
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
    inner = {"page": 0, "window": 0, "window one": 0, "square": 0}
    for title, at, kinds in tunes:
        ticked = []
        RAN.clear()
        result = check(at, *played_on(at, code, symbols), kit=True, perf=PERF, ticked=ticked)
        assert ticked, "%s: no tick" % title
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
            " rows, in a start's window at %d, %d of them the general kind's, and between a"
            " square's mask and level at %d"
            % (played, inner["page"], inner["window"] + inner["window one"],
               inner["window one"], inner["square"]))


# The tune whose pages pass the reach (fallback_tune), built once a run,
# and the rows from FALLBACK_FROM on, every second one, that fill a page
# of effect 0's fallback at the frame, each the one start or remap of its
# row: the start or the remap, and the entries of its transformation
# (performance.md, A remap at the frame).
_FALLBACK = {}
FALLBACK_FROM = 100
FALLBACK_FILLS = (("remap", 16), ("remap", 32), ("start", 16), ("start", 32))


# The sizes of fallback_tune: the transformations effect 0 and effect 1
# remap through before the starts and remaps that fill a page at the
# frame, the full fixture first and then the compact ones, each smaller,
# for a core whose reach leaves less room past the tune (fallbacks).
FALLBACK_SIZES = ((FALLBACK_FROM, 20), (16, 8), (12, 6), (8, 4), (4, 1))


def fallback_tune(size=FALLBACK_SIZES[0]):
    """A tune whose pages pass the reach of the first handler: effect 0
    remaps through 100 transformations of 16 entries, one a row, and
    effect 1 through 20 in rows 81 to 99, so init fills the first pages of
    the list and each effect maps the rest through its fallback, both in
    the same rows. From row FALLBACK_FROM, in every second row, effect 0
    alone runs a row of FALLBACK_FILLS, a start at row 0 or a remap,
    through a transformation of 16 or 32 entries that each row before it
    leaves unused, and fills a page of its fallback at the frame.
    A compact fixture uses fewer transformations before those starts and
    remaps, size, so the page area fits after the tune on a larger
    core."""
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
        # an even step, so each table differs from the ones above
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
    """The tune of fallback_tune, every tick against the model and every
    frame against the reader's record (BINARIES.md 5.6). Then init
    reports -1 for a tune that maps a value with a2 at 0, with an area
    below the player, past its reach and without a list. It leaves the
    area below as it was and reports 0 for a list of no page with a2
    at 0 (5.1). Where the smallest fixture leaves too little reach past
    it on a PC-relative core, the check runs on the absolute twin."""
    global AREA_AFTER, PCREL
    if "ymxr_look" not in symbols:
        code, symbols = build(switched(DEFINES, lookup=True))
    work = tempfile.mkdtemp()
    # The fixture fills the available page reach, so its source rows go
    # before the area on PC-relative builds. On larger cores a compact
    # fixture leaves room for the area: the first of FALLBACK_SIZES whose
    # pages fit with both effects falling back.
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
        # The player with perf, the deferred start and the lookup in leaves
        # about 2,000 bytes of reach past the smallest fixture, and both
        # effects falling back need 8 pages and the tables. The absolute
        # twin, whose area is anywhere past the player, runs the check.
        twin = build(switched(DEFINES + ["-dYMXR_PCREL=0"], lookup=True))
        PCREL = False
        try:
            return fallbacks(*twin) + ", on the absolute twin"
        finally:
            PCREL = True
    count, entries = list_of(bound)
    # Play every frame under -frames too, so both effects use a fallback.
    global MOST_FRAMES
    AREA_AFTER, most = PCREL, MOST_FRAMES
    MOST_FRAMES = None
    try:
        return refused(code, symbols, at, bound, count, entries, work)
    finally:
        AREA_AFTER, MOST_FRAMES = False, most


def refused(code, symbols, at, bound, count, entries, work):
    """Check fallback playback and the page areas init rejects."""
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
    # init reports -1, and leaves the bytes it was handed as they were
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


def fallback_fills(code, symbols, cycles_of):
    """The tune of fallback_tune counted on the player with the lookup in,
    the area past the tune as fallbacks places it: each row of
    FALLBACK_FILLS, on every pass, required to start or remap effect 0
    alone and to fill one page in the mirror form at the frame, of the
    entries the row names. By the start or the remap, the shape and the
    page's (fill kind, E), the set of (the routines from the call to the
    return, the copy) it counts (check, lookup_regions)."""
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
    """performance.md's sizes of the player with the deferred start in
    (A deferred start), against the four builds of the two switches: the
    player with it and without it, each with the row read through the
    program counter and through an absolute address, and an instance of
    the wide handler and of the marked shape of two columns in each."""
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
    """Verify performance.md player sizes across combinations of source
    addressing, deferred starts and lookup support (A deferred start),
    and the sizes of the section on a cut: the four players with the
    lookup in, the bytes the cut adds to them against the release's
    figures beside them, and the cut's blocks, a piece of each from its
    label to its end (doc/LINKER.md)."""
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
    """performance.md's sizes of the player whose ticks read a row through
    an absolute address (A tick through an absolute address), against the
    two builds without the deferred start: the players, a timer's handlers
    and frame code, and the rest. The frame code of the four timers is from
    ymxr_frame to ymxr_regs, and their handlers from ymxr_tick0 to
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
    """A square started again with bits 5 and 6 of the control column at
    0, on the target of the square before it and at its row count, with
    the timer running (rule 3(a) of SPEC.md 6): the place keeps its row
    number (1.8.4) and the timer its period (1.9), so each tick reads the
    row after the one the tick before it read, across both starts, and no
    half of the wave is written twice. The second start names a square of
    the first's two levels swapped: the row moves on and the level is the
    new source's, so the level of the tick before the start is written
    again.

    check reads every tick against the model; this reads the rows the
    ticks read, in order, and the levels they write.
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
    # a pass is the table's rows once: row 0's start sets bit 5, so each
    # pass begins at row 0 of its first source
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
    return ("a square started again with bits 5 and 6 at 0 keeps its half:"
            " %d frames, %d ticks" % (frames, len(mine)))


def voices(code, symbols):
    """A target that writes several registers (SPEC.md 2.1): a source of
    three columns on setVoiceA, whose rows move the voice's period and its
    volume at once, and one of two columns on setNoiseB.

    No dump converts to such a tune - a YM dump names a register a slot,
    not a voice - so the tune is written here through YMXS's form. The
    model reads a write a column and check reads the player against it,
    handler, place and vector.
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
    """A start through ymxr_widestart, of a source of several columns or of
    a counted source, with bits 5 and 6 of the control column at 0 and the
    timer running on: the place keeps its row number modulo R of the new
    source (SPEC.md 1.8.4). inside() fires a tick where the routine opens
    its level-7 window and one where the window closes. The first reads
    the source that runs before the start, and the start reads the place
    that tick stepped; a start that reads the place before the window
    starts the new source a row behind. The second reads the new source at
    the place the start read; where the vector is aimed after the window,
    that tick runs the handler before the start, and the new source plays
    a row behind again.

    Five tunes on Timer A, each starting two sources in turn at rows 0, 6,
    12, 18 and 24. In the first both are of two columns on setToneA; in
    the other four the first is a source of one column on R10, which the
    general handler runs, and the second is of a kind the routine starts:
    two columns on setToneA, three on setVoiceA, a counted column on R0
    and a counted two on setEnvelope. Each tune fires a tick at four
    boundaries: the two of the window, the head of effect 0's step and the
    point after the last step. The four with the general handler fire two
    more, the two of its start's window at rows 12 and 24, where the
    source of R10 starts after the other: a start that aims the vector
    after its window has a tick due inside it run the other's handler.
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
    # the five tunes are 300 frames in all, read whole under -frames as
    # well, since the boundaries come at rows 6 to 24
    most, MOST_FRAMES = MOST_FRAMES, None
    frames = ticks = 0
    try:
        for title, first, then, targets, registers in kinds:
            want = 4 if first else 6
            first = first or ("eight volumes", [k + 4 for k in range(8)])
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
    """setEnvelope (SPEC.md 2.1.3): a source of two columns on target 20,
    the marker in bit 7 of the envelope period's high byte, so that column
    is a value of 0 to 127. The rows sweep the period under a repeating
    shape, with voice A on the envelope (R8 bit 4) and its tone open.

    The two registers of this target are R11 and R12, both of eight bits,
    where every other wide target marks a register of seven bits or fewer;
    the model reads the marker off the high byte and check reads the
    player against it.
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
    """The offset in a bound tune of its sources' last byte: of each
    source's DTX1 table, the rows of its last column, (C - 1) strides past
    its first row (SPEC.md 3.1.2, BINARIES.md 1.2)."""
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
    """Load sources beyond signed-word reach and require init to report -1
    (BINARIES.md 5.5). Other tests place sources within reach of their
    assembled handlers. The reach past the player is measured from the
    first byte of the handlers, the head of the first handler of a target
    of a sync, ymxr_handlers: init reports 0 for a tune whose sources end
    within 32,767 bytes of it and -1 for one whose sources end a byte or
    two further, within the reach of ymxr_tick0.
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
        # the tune on an even address, its sources' last byte at end or
        # the byte past it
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


# The patch of 68k/test/sizes: the second copy of the frame's steps 6 and
# 7, for a row that leaves the shape column 0 (sizes.md). The check of
# sizes counts this many frames of each dump.
SIZES_PATCH = "two-copies.patch"
SIZES_FRAMES = 1000


def patched(names):
    """The player assembled from a copy of 68k/ with the patches of
    68k/test/sizes named applied in order, and its symbols. The copy is in
    a folder of a short path, outside the run's folder: rmac stops on an
    include path past about 130 characters. A copy that assembles is
    removed, and one that fails is kept."""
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
    """sizes.md's cycles: every call and every tick of the eleven dumps
    of ym/test over their first SIZES_FRAMES frames, counted with DTX's
    cycle counter on the player assembled as it is and with the patch of
    68k/test/sizes. The player as it is, with one copy of steps 6 and 7,
    costs a call the cycles sizes.md reads more than the player with the
    second copy, and a tick the same."""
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
    """The player of a define set and its symbols, with the place of a tune
    and the handlers' offsets the checks read set to that player's."""
    global FILE
    global TICK_SEL, TICK_PTR, SQ_SEL, SQ_VAL, SQ_MASK, ONE_SEL, ONE_VAL, TW_SEL1, TW_PTR1
    global TICKC_SEL, TICKC_PTR
    global TWC_SEL1, TWC_PTR1
    code, symbols = build(defines)
    FILE = placed(len(code))
    TICK_SEL = equate("TICK_SEL", symbols)
    TICK_PTR = equate("TICK_PTR", symbols)
    SQ_SEL = equate("SQ_SEL", symbols)
    SQ_VAL = equate("SQ_VAL", symbols)
    SQ_MASK = equate("SQ_MASK", symbols)
    ONE_SEL = equate("ONE_SEL", symbols)
    ONE_VAL = equate("ONE_VAL", symbols)
    TW_SEL1 = (equate("TW2_SEL1", symbols), equate("TW3_SEL1", symbols))
    TW_PTR1 = (equate("TW2_PTR1", symbols), equate("TW3_PTR1", symbols))
    TICKC_SEL = equate("TICKC_SEL", symbols)
    TICKC_PTR = equate("TICKC_PTR", symbols)
    TWC_SEL1 = equate("TWC_SEL1", symbols)
    TWC_PTR1 = equate("TWC_PTR1", symbols)
    return code, symbols


# The kit's tunes the check of the claim list's cycles plays, each bound
# with -lazy -restore2: between them each of the four timers is claimed
# and restored at the end of a call, claimed first and claimed again after
# a restore,
# a call performs one entry and two, and its entries leave the place on
# an entry of the pass, end the list of a loop with entries, and end the
# list of turrican-2, whose loop has none.
CLAIM_TUNES = ("four-timers.ymxr", "sync-starts.ymxr", "chambers.ymxr", "counted.ymxr",
               "deferred.ymxr", "voices.ymxr", "turrican-2.ymxr")


def claim_cycles(defines):
    """performance.md's cycles of the claim list, counted with DTX's cycle
    counter over CLAIM_TUNES of the kit, each bound with -lazy -restore2,
    on the run's player and on that player with the lookup in: the branch
    past the comparison, the comparison where the next entry is of a later
    row, the rest of a call that performs entries, each claim and each
    restore, its window at level 7, and the writes of the masks. The
    figures the document reads are those the counter counts."""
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
           # a restore with the deferred start in is counted on the
           # restores deferred.ymxr performs, each one of the two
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
    """A source whose one column fills its byte (SPEC.md 3.1): setR0 is
    the tone's fine byte, which reads every bit, so its rows carry no
    marker and the player counts them. Bit 31 of the source's index entry
    marks it, in a tune of version 7.

    The rows here run to 255, which the marker's 0 to 127 could not carry,
    so this tune is one no version before wrote. The model counts the rows
    as the handler does and check reads the player against it, handler,
    place, counter and vector.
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
    """Whether the frame aimed effect i's vector at its handler of copy
    from frame (68k/player/copy.S, ymxr_cx0, ymxr_cxon)."""
    if "ymxr_cx0" not in symbols:
        return False
    at = CODE + symbols["ymxr_cx%d" % i]
    return at <= m.long(TIMER[i]["vector"]) < at + symbols["ymxr_cx1"] - symbols["ymxr_cx0"]


def vector_of(m, symbols, i):
    """Effect i's vector, or where the frame aimed it at its handler of
    copy from frame (aimed), the handler the effect's record names, which
    ymxr_xback keeps."""
    if aimed(m, symbols, i):
        return m.long(CODE + symbols["ymxr_xback"] + 4 * i)
    return m.long(TIMER[i]["vector"])


def bank_of(symbols):
    """The bytes from a handler of bank 0 to the same one of bank 1
    (68k/player/handlers.S, BANK)."""
    return symbols["ymxr_bank1"] - symbols["ymxr_tick0"]


def handler_at(m, symbols, name, i):
    """Resolve effect i's handler by shape name: tick, sq, one, cnt, two,
    three, env or cwide, or a lookup kind.
    Select the bank containing the vector, or bank 0 when neither
    matches (68k/player/handlers.S, BANK).
    """
    at = CODE + symbols["ymxr_%s%d" % (name, i)]
    if "ymxr_bank1" not in symbols:
        # a player without the deferred start has bank 0 alone
        return at
    bank = bank_of(symbols)
    return at + bank if vector_of(m, symbols, i) == at + bank else at


def lookup_kind(model, i):
    """Lookup kind for the running source, using the target captured at its
    start (68k/player/lookup_kinds.S, ymxr_kinds). One-column sources use lc
    when counted, otherwise lk. Two-column tone/envelope sources map the
    last write, lt marked or le counted; noise maps the first write, ln
    marked or lf counted. Three-column buzzer maps the last write, lb or
    lg. Voice maps the middle write, lv or lh.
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
    """Cycle-counter regions of the register steps of a frame of copy
    from frame (68k/player/play.S, ymxr_cregs): the test of the mark and
    the mask up to ymxr_cread; the read of the effects' records from there
    up to ymxr_csteps, and ymxr_cbit, which that read calls; the steps a
    register from ymxr_csteps; the stubs that mark a row
    (68k/player/copy.S, ymxr_csome); and the test and the aim of a vector
    at a handler of copy from frame, ymxr_cxon, which the steps call."""
    return {"copy bit": (CODE + symbols["ymxr_cbit"], CODE + symbols["ymxr_cregs"]),
            "copy test": (CODE + symbols["ymxr_cregs"], CODE + symbols["ymxr_cread"]),
            "copy records": (CODE + symbols["ymxr_cread"], CODE + symbols["ymxr_csteps"]),
            "copy registers": (CODE + symbols["ymxr_csteps"], CODE + symbols["ymxr_copysites"]),
            "copy marks": (CODE + symbols["ymxr_csome"], CODE + symbols["ymxr_csomeend"]),
            "copy aim": (CODE + symbols["ymxr_cxon"], CODE + symbols["ymxr_e_copy_4"])}


def copy_kind(model, i, deferred=True):
    """Effect i's copy from frame as copy_read reads it: the columns of its
    handler, "mapped" before them through a transformation, and, with
    deferred, "pending" before those where a start of it is pending; None
    where effect i neither copies from frame nor has a start of it
    pending."""
    fx = model.fx[i]
    pending = fx["pending"]
    if deferred and pending and pending["source"] == model.tune.copy:
        columns = len(TARGETS[pending["using"]])
        return "pending %s%d" % ("mapped " if pending["mapping"] else "", columns)
    if not model.copying(i):
        return None
    return "%s%d" % ("mapped " if fx["run"] else "", model.wide(i) or 1)


def lookup_regions(symbols):
    """Cycle-counter regions for lookup preparation: page selection
    (ymxr_page), the fill a start or a remap between two transformations
    makes of the page not in use (ymxr_lfill), table/entry reads
    (ymxr_tab, ymxr_entry), filling (ymxr_fill), identity/lookup
    movement (ymxr_move), atomic page switch (ymxr_tickN_rpage), and
    multi-column place reset (ymxr_widereset). Count complete start/remap
    routines separately from call to return (check), since ymxr_rem is
    shared with identity starts.
    """
    at = {name: CODE + symbols[name] for name in (
        "ymxr_page", "ymxr_lfill", "ymxr_tab", "ymxr_fill", "ymxr_runrow",
        "ymxr_move", "ymxr_widereset", "ymxr_widestart")}
    # the page byte's write of each effect's remap, in its frame code: in
    # the remap's piece, which a linked player keeps where the effect maps
    # a value (doc/LINKER.md)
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


# The routines of a start or a remap through a transformation, each
# counted from its call to its return: the start, at the frame and armed,
# and the remap, from its head or past its tests; and the remap in each
# effect's frame code, counted from its first instruction to the branch it
# ends at, or to the return of the routine it calls.
ROUTINES = ("ymxr_lstart", "ymxr_copylook", "ymxr_remap", "ymxr_rmove")
REMAPS = ("ymxr_tick%d_remap", "ymxr_tick%d_remapped")
# The routines of a start under a cut and of a recut, each counted from
# its call to its return, apart from those of ROUTINES (performance.md,
# A cut); R4.5 counts both apart.
CUT_ROUTINES = ("ymxr_kone", "ymxr_kstart", "ymxr_recut")
# The routine of a start of copy from frame through the identity, counted
# from its entry to the return after the call of ymxr_widestart that init
# aims at it (copy.S, ymxr_copywide), apart from those of ROUTINES, where
# ymxr_copylook, its start through a transformation, is (performance.md,
# Copy from frame); R4.5 counts both apart.
COPY_ROUTINES = ("ymxr_copystart",)


def routine_calls(code, symbols):
    """Return addresses after each bsr.w calling a routine of ROUTINES or
    of CUT_ROUTINES, and the end of each effect's remap (REMAPS).
    """
    called = {symbols[name] for name in ROUTINES + CUT_ROUTINES if name in symbols}
    if "ymxr_copystart" in symbols:
        # ymxr_copystart returns where ymxr_widestart would
        called.add(symbols["ymxr_widestart"])
    return [at + 4 for at in range(0, len(code) - 3, 2)
            if code[at:at + 2] == b"\x61\x00"
            and at + 2 + struct.unpack(">h", code[at + 2:at + 4])[0] in called] + [
        symbols[REMAPS[1] % i] for i in range(4) if REMAPS[1] % i in symbols]


def shape_of(model, i):
    """Running handler shape for effect i: square, one, or a stepping
    lookup kind from lookup_kind. Return None when idle.
    """
    fx = model.fx[i]
    if not fx["running"] or fx["source"] == 0:
        return None
    if model.square(i):
        return "square"
    if model.onerow(i):
        return "one"
    return lookup_kind(model, i)


def lookup_events(model, before, row):
    """Classify row lookup events from the model before and after it.
    Return (effect, operation, shape) entries. Starts distinguish
    reset-to-zero from preserved place. Remaps distinguish stopped,
    unchanged, table-to-table switch, from identity and to identity
    (SPEC.md 1.10.2).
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
    """The starts and the recuts of a row of version 11, from the effects'
    records before it (before) and the model after it, as (effect,
    operation, shape): "recut" on a running timer whose source the counted
    handler runs, "recut, moved" on one whose source another handler runs,
    which the recut moves to the counted handler, "recut, kept" on one
    whose square's or one-row source's handler the recut leaves running,
    and "recut, stopped" on a stopped timer, the shape the source's; and
    "start under a cut" or
    "start under cut 0" at the frame, ", the place kept" where bit 5 is
    clear, the shape the started source's (SPEC.md 4.3.2): cut_shape's,
    "mapped " before it where a transformation runs the source after the
    row. A recut whose row sets the mapping column as well is left out,
    and so is a deferred start."""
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
    """A source's shape as the section on a cut reads it (performance.md,
    A cut): "one column", "a square", "one row", "two columns" or "three
    columns", "counted " before it where the source is counted."""
    _, R, RR, columns = tune.sources[source]
    shape = {2: "two columns", 3: "three columns"}.get(len(columns), "one column")
    if len(columns) == 1 and R == 2 and RR == 0:
        shape = "a square"
    elif len(columns) == 1 and R == 1:
        shape = "one row"
    return ("counted " if tune.counted[source] else "") + shape


def page_of(m, symbols, at, name):
    """Resolve the page read by lookup instance at, kind name, from its
    displacement word with key 0 (68k/player/lookup_ticks.S, LKEY).
    """
    word = at + symbols[name.upper() + "_KEY"] - 1
    high = m.byte(word)
    return word + ((high << 8) - (0x10000 if high & 0x80 else 0))


def pairs(m, symbols):
    """Count and validate each lookup instance's key write followed by its
    page read. The key write targets the read's low displacement byte;
    source addressing is program-counter or absolute according to the
    build. Unicorn checks instruction order; the real-ST program checks
    prefetch behavior (68k/test/st).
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
    """Compare the running handler with the model: immediate levels for
    square/one-row sources; place and remaining count for stepping
    sources; selected lookup instance and page; first target register
    and vector. After a tick, omit register/vector checks because those
    remain unchanged. Prefix diagnostics with said and record lookup
    handlers in RAN.
    """
    fx = model.fx[i]
    if model.square(i):
        name = "sq"
        at = handler_at(m, symbols, "sq", i)
        assert m.byte(at + SQ_VAL) == model.value(i), \
            "%seffect %d's square is at %02x, not %02x" % (
                said, i, m.byte(at + SQ_VAL), model.value(i))
        # the two rows' difference, which moves the immediate between them
        mask = model.value(i, 0) ^ model.value(i, 1)
        assert m.byte(at + SQ_MASK) == mask, \
            "%seffect %d's square moves by %02x, not %02x" % (
                said, i, m.byte(at + SQ_MASK), mask)
        sel = SQ_SEL
    elif model.onerow(i):
        name = "one"
        at = handler_at(m, symbols, "one", i)
        assert m.byte(at + ONE_VAL) == model.value(i), \
            "%seffect %d's one row is %02x, not %02x" % (
                said, i, m.byte(at + ONE_VAL), model.value(i))
        sel = ONE_SEL
    else:
        # every handler that steps a place has it at TICK_PTR and its first
        # register at TICK_SEL (68k/player/handlers.S, HANDLEQU, and
        # lookup_checks.S, the assertions after it)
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
            # the last row's place less the place: the word of the place
            # the compare reads, the displacement or the address's low word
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
    first = TARGETS[fx["using"]][0][0]
    assert m.byte(at + sel) == first, \
        "%seffect %d's handler selects R%d first, not R%d" % (said, i, m.byte(at + sel), first)
    assert vector_of(m, symbols, i) == at, \
        "%seffect %d's vector is at %x, not at its handler at %x" % (
            said, i, vector_of(m, symbols, i), at)


def pages(m, symbols, model, i, at, name, said):
    """Verify the running instance's page against the model transformation.
    Plain pages copy entries from 0. Marker pages duplicate up to 128
    entries at offset 128 with bit 7 set. setR7 pages place keys 0 to 63
    at offset 192 with both port bits set (SPEC.md 2.1.5; rule 2(f)).
    """
    fx = model.fx[i]
    base = page_of(m, symbols, at, name)
    fill = model.fill(i)
    form = {"plain": 0, "mirror": 1, "ports": 2}[fill]
    # a start through a transformation finds its page in the list the
    # binder wrote, which init put in the area (BINARIES.md 1.2, 3.1)
    assert (i, form, fx["run"]) in model.tune.pages, \
        "%seffect %d runs transformation %d in form %d, outside the list %s" % (
            said, i, fx["run"], form, model.tune.pages)
    want = page_at(symbols, m.area, model.tune, i, form, fx["run"], m.reach)
    if isinstance(want, list):
        # a page init left out, in the effect's fallback (BINARIES.md 5.6)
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
    """The tune on the player, against the model frame by frame and tick
    by tick; with kit, each frame against the reader's entry as well,
    and a tune that plays once to the call that reports its end. With
    ticked, a list, each tick is added to it as (frame, effect, source,
    row, writes): the row the tick read, the writes the player made.
    With cycles and spans, a list, each start and each remap at the
    frame is added to it as (frame, effect, label, cycles): the cycles to
    the effect's rate from its start in the frame code (EFFECT, _now),
    label "now", or from its branch on the set bit of its source column
    (_unset), label "unset".

    With parts, the counter splits ST4's decoder out of the advance and
    counts the operations each refill parses, so one pass over the frames
    reads the table's figures and the parts below it (refills). With
    kinds, a Counter, each row's operations are added to it as row_kinds
    reads them. With cuts, a list, each start and each recut of a tune of
    version 11 is added to it as (frame, effect, operation, shape), as
    cut_events reads them."""
    work = tempfile.mkdtemp()
    file, report = convert(ym, work)
    workspace = WORK + 0x100
    version = struct.unpack(">H", file[4:6])[0]
    if version not in TUNE_VERSIONS:
        # the binder and the reader reject the file; the player, which never
        # sees it, rejects a bound tune whose version word is moved past the
        # versions it reads
        assert bind(file, work) is None, "the binder took a tune file of version %d" % version
        if kit:
            assert trace(file, work, 1) == [], "the reader reports something of version %d" % version
        # bound at 9, the version of a table of 30 columns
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
    # a tune file of version 16 marks the sync and the sync length columns
    # in bits 15 and 14 of its word at 10, and its claim list in the long
    # at 24 (SPEC.md 3.3)
    marks = file[10] if version == CLAIM else 0
    assert bool(bound[10] & 0x80) == (version in (SYNC, EVEN, LENGTH) or bool(marks & 0x80)), \
        "bit 7 of byte 10 of the bound tune of a tune file of version %d" % version
    assert bool(bound[10] & 0x40) == (version == LENGTH or bool(marks & 0x40)), \
        "bit 6 of byte 10 of the bound tune of a tune file of version %d" % version
    # a fill writes the list of the implicit timers in the bound tune alone
    assert FILLS or bool(bound[10] & 0x20) == (version == CLAIM and long_at(file, 24) != 0), \
        "bit 5 of byte 10 of the bound tune of a tune file of version %d" % version
    defer, lookup = needs(tune.effects)
    have = ("ymxr_bank1" in symbols, "ymxr_look" in symbols)
    if (defer and not have[0]) or (lookup and not have[1]):
        # First verify that init rejects a tune when its required
        # deferred or lookup support is absent. Then run it on the build
        # with that support (BINARIES.md 1.5).
        assert Machine(code, symbols, bound).call("init", a0=FILE, a1=workspace) \
            & 0xFFFFFFFF == 0xFFFFFFFF, \
            "init of a player without the switch a tune of effects %s needs took it" % (
                format(tune.effects, "06b"))
        code, symbols = build(switched(DEFINES, defer or have[0], lookup or have[1]))
    m = Machine(code, symbols, bound)
    if cycles:
        # The reader image starts at header offset 16 and ends at the
        # transformation block or bound file end. Count cycles there as
        # reader work. Count effect steps from ymxr_frame to ymxr_regs
        # and register steps from there to ymxr_played; dense replaces
        # those two regions.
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
    # each copy into a page, as (its fill kind, E), a frame's copies kept
    # beside its starts and remaps (lookup_events)
    copies = []
    if cycles and not perf and "ymxr_look" in symbols:
        def copied(mu, address, size, data):
            table = mu.reg_read(UC_M68K_REG_A2)
            copies.append((mu.reg_read(UC_M68K_REG_D5) & 0xFF,
                           struct.unpack(">H", bytes(mu.mem_read(table, 2)))[0]))
        m.mu.hook_add(UC_HOOK_CODE, copied, begin=CODE + symbols["ymxr_fill"],
                      end=CODE + symbols["ymxr_fill"])
        # init's copies, each from its call to its return into the prefill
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
    # Measure each call of a routine of ROUTINES from entry after bsr
    # to the instruction after its rts (routine_calls), and each call of
    # one of CUT_ROUTINES apart, in "cut".
    routine = {"cycles": 0, "cut": 0, "copy": 0, "at": None, "into": "cycles"}
    looking = ()
    if cycles and "copy" in cycles.regions:
        looking = tuple(lookup_regions(symbols)) + ("routine", "cut routine", "copy routine")

        def entering(into):
            def entered(mu, address, size, data):
                # the remap of the frame code counts the routine it calls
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
        # the sync at a start (START_COSTS): each effect's select site, the
        # read of the row and its rts, and the instruction after the call
        # at the site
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
                # a call that reads the row syncs; the flags are left
                # unread, as unicorn computes them lazily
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
    # a start of a marked source of one column at row 0, through the
    # identity or a transformation, counted from the frame's start path
    # (EFFECT, _mapped) to the rate it ends at: (path, cycles) a frame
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
    # each start and each remap at the frame, from _now and from _unset to
    # _rate, by the frame it is in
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
    if tune.copy:
        model.fv_at = CODE + symbols["ymxr_fv"]
        model.fv_stride = equate("FV_STRIDE")
    timers = Timers.of_machine(m, tune.effects,
                               claims_of(m, workspace, symbols, tune.claim_list is not None))
    m.timers = timers
    host = [m.long(t["vector"]) for t in TIMER]
    # the control, enable and mask registers as the host has them
    host_mfp = {at: m.byte(at) for at in (0xFFFFFA07, 0xFFFFFA09, 0xFFFFFA13, 0xFFFFFA15,
                                          0xFFFFFA19, 0xFFFFFA1B, 0xFFFFFA1D)}
    assert m.call("init", a0=FILE, a1=workspace) == 0, "init rejected the tune"
    # the frame procedure as init patched it: a constant column's read is
    # an immediate (68k/player/init.S, ymxr_put)
    patched = bytes(m.mu.mem_read(CODE, len(code)))
    if "ymxr_look" in symbols:
        pairs(m, symbols)
    # A tune with a claim list: init claims the implicit timers of the
    # effects used and the explicit timers of the claims at init, and leaves
    # the rest with the host until the entry that claims each (SPEC.md 3.6,
    # 4.1).
    listed = tune.claim_list is not None
    # the player's handler at each restore, which the next claim of the
    # timer aims its vector at again (ticks.S, KEEP)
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
    # Timer C's nibble is the host's 200 Hz clock, kept unless effect 3 runs,
    # and with a claim list until its claim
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
            # A tick of a timer no row has started (SPEC.md 5.2.1): init
            # leaves the place at a marker and the register at R0, so such
            # a tick writes $80 to R0 and stops the timer. Rule 4(c) keeps
            # a tune clear of one, and one here leaves the player as init
            # left it: the place remains and the timer was stopped already.
            m.interrupt(TIMER[i]["vector"])
            assert m.psg == [(0, 0x80)], \
                "effect %d: a tick with no source connected wrote %s" % (i, m.psg)
            timers.apply(m.mfp)
            assert timers.mode[i] == 0, \
                "effect %d: a tick with no source connected left its timer running" % i
    # the chip as the machine has it, which a sync's writes are ordered by
    model.chip = list(m.regs[:14])
    ticks = 0
    tick_cost = {}
    tick_cycles = 0                     # every tick's instructions
    costliest = [0]
    advance = []
    clocks = MFP_CLOCK / tune.rate
    once = tune.RR == tune.R
    frames = tune.R + 1 if once else min(tune.R + tune.R - tune.RR, 4 * tune.R)
    # -frames caps a long tune: every frame is emulated, so a tune of ten
    # thousand rows is minutes by itself. A capped run reads the frames it
    # plays against the model as a whole run does, and reaches neither the
    # wrap nor the end.
    if MOST_FRAMES and frames > MOST_FRAMES:
        frames = MOST_FRAMES
        once = False
    entries = trace(file, work, frames) if kit else None
    if kit:
        assert len(entries) == frames + 1, "the reader writes %d lines, not %d" % (len(entries), frames + 1)
        first = {"rate": tune.rate, "effects": tune.effects,
                 # a byte a column of the row, row 0's columns first
                 # (SPEC.md 7.2)
                 "sources": [{"rows": [c[r] for r in range(r_) for c in columns],
                              "repeat": rr}
                             for _, r_, rr, columns in tune.sources[1:tune.tables + 1]]}
        if tune.effects & 0x20:
            # each transformation's entries, transformation 1 first (7.2)
            first["transformations"] = tune.transformations
        if tune.effects & 0x40:
            # each cut's first and last row, cut 1 first, in version 11 and
            # in version 12 where a row cuts a source (7.2)
            first["cuts"] = [{"first": f, "last": l} for f, l in tune.cuts]
        assert entries[0] == first, "the reader's first line is %s, the tune header is %s" % (entries[0], first)
        entries = entries[1:]
    cost = []
    refills_of = []
    # each frame's cycles in the effects' steps and in the register
    # columns', and whether its row sets a column of any effect
    steps = []
    # each frame of a tune that copies from frame: the cycles of its
    # register steps, those of the records' read among them, each effect
    # after the frame, those of the test of the mark, and those of the
    # stubs that mark a row with the count of their calls (copy_read)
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
                # the call after the last row of a tune that plays once
                # leaves every decoder as it is, so it is left out here
                within = cycles.decoder - decoder_before
                refills_of.append((cycles.image - image_before - within, within,
                                   sum(cycles.hits.values()) - parsed_before))
            if cost[-1] == max(cost):
                costliest[0] = f
        if once and f == tune.R:
            # the call after the last row: the end reported, no register written
            assert d0 & 0xFFFFFFFF == 0xFFFFFFFF, \
                "play gave %d after the last row of a tune that plays once" % d0
            assert not m.psg, "the call after the last row wrote %s" % m.psg
            if kit:
                assert entries[f] == {"result": -1}, "the reader's last entry is %s" % entries[f]
            break
        assert d0 == 0, "play gave %d at frame %d" % (d0, f)
        if perf:
            # the monitor marks the ticks alone (ticks.S, MARK): the call
            # leaves the background to the program around it, and each
            # tick in the call puts back the background it found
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
            # each entry of the row at the end of its call: the owner of each
            # timer after the call, and each timer the call restores with
            # the host's settings, as the claim kept them
            assert timers.claims() == owners(tune, f), \
                "frame %d: the tune has the timers of effects %s after the call, and the" \
                " list %s" % (f, bin(timers.claims()), bin(owners(tune, f)))
            # a claim aims the vector at the handler the timer's last restore
            # replaced, and at the tick handler before its first restore
            for i in range(4):
                if owners(tune, f) >> i & 1 and not owners(tune, f - 1) >> i & 1:
                    handler = left.get(i, CODE + symbols["ymxr_tick%d" % i])
                    assert m.long(TIMER[i]["vector"]) == handler, \
                        "frame %d: the claim of effect %d aims its vector at %x, not %x" % (
                            f, i, m.long(TIMER[i]["vector"]), handler)
            for i in sorted(restored(tune, f)):
                host_kept(m, i, host, host_mfp, "frame %d: the restore of effect %d" % (f, i))
                # the restore stops the timer and drops the start pending on
                # it, and an effect running ends with the frame (YMXS,
                # SPEC.md 4.7)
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
                           # armed, from the row that arms it to the row that
                           # settles it (Model.step)
                           any(model.fx[i]["pending"] or model.fx[i].get("switched")
                               for i in range(4)),
                           spent_in("copy aim")))
            marked[0] = 0
        assert masked(m.psg) == masked(want), "frame %d writes %s, not %s" % (f, m.psg, want)
        if kit:
            # the record of a tune file has its list, and a fill writes the
            # list of the bound tune alone
            if FILLS:
                for key in ("claims", "restores"):
                    entries[f].pop(key, None)
            assert entries[f] == entry(model, model.row_writes, not FILLS), \
                "frame %d: the reader reports %s, the player %s" % (
                    f, entries[f], entry(model, model.row_writes))
        restarts = list(timers.restarts)
        stopped = [mode == 0 for mode in timers.mode]
        timers.apply(m.mfp)
        # A restore, after the call's last write, stops the timer and writes
        # the host's select: a select other than 0 starts the host's timer,
        # not the effect's (SPEC.md 2.3.3, 4.1.1).
        for i in restored(tune, f) if listed else ():
            t = TIMER[i]
            restarts[i] += (host_mfp[t["ctrl"]] >> t["shift"]) & 0x0F != 0
        for i in range(4):
            fx = model.fx[i]
            # A restart is due where the row sets bit 6, and where the timer
            # was stopped and the row writes it a select: a select
            # runs an MFP timer, so a stopped one starts on it either way
            # (SPEC.md 1.9). A source that plays once stops its timer at
            # its last row, so a writer cannot always determine which
            # (section 6 rule 5).
            if fx["restart"] or (stopped[i] and fx["selected"]):
                assert timers.restarts[i] == restarts[i] + 1, \
                    "frame %d: effect %d's timer was not restarted" % (f, i)
            else:
                # bit 6 clear and the timer running: a row that retunes or
                # reaims a running effect leaves the count it is running (1.9)
                assert timers.restarts[i] == restarts[i], \
                    "frame %d: effect %d's timer restarted where the row sets no bit 6" % (f, i)
            if fx["running"]:
                assert timers.mode[i] == fx["select"], "frame %d: effect %d runs at select %d, not %d" % (f, i, timers.mode[i], fx["select"])
                # The timer counts the ticks its data register names, and a
                # register of 0 counts 256 (SPEC.md 1.9), so the column's
                # count is read as ticks to compare with what the MFP counts.
                # `ticks` is the run's total, so the count has a separate name.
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
            # a tick through a transformation, whose kind the counts keep
            # apart from the identity's
            mapping = fx["run"]
            # the counted handler a cut runs, where the cut leaves the
            # square's or the one-row source's handler running
            crun = fx["crun"] and model.counting(i)
            # copy from frame, by the columns of its handler (copy_read),
            # and whether the tick runs the handler of copy from frame
            copy = copy_kind(model, i, deferred=False)
            moved = copy and aimed(m, symbols, i)
            if fx.get("synced"):
                # the word the frame writes, the displacement of the bra.w
                # into the pads of n - 1 steps, TPAD bytes a pad
                # (68k/player/ticks.S, TICKW)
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
                    # a counted handler, of one column or of several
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
                    # the handler of a target of a sync, and its path of
                    # copy from frame (68k/player/ticks.S, TICKW)
                    kind = ("synced copy " if copy else "synced ") + then
                elif crun and not copy:
                    # the counted handler of a cut, by the source's shape;
                    # copy from frame recut to its one row runs the same
                    # handler, and its tick keeps the kind of copy from
                    # frame, which copy_read reads against this handler's
                    kind = "cut %s%s %s" % ("mapped " if mapping else "",
                                            cut_shape(tune, read[0]), then)
                if bin(tune.effects & 0x0F).count("1") == 1:
                    kind += " alone"        # init took the level's drop out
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
        # stop restores each explicit timer, every setting the host had as
        # the claim kept it, and releases the implicit ones (SPEC.md 4.7)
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
    return (frames, ticks, cost, tick_cost, tick_cycles,
            (costliest[0], tune.R, tune.RR, advance, steps, tune.effects, patched,
             (len(bound), long_at(bound, 12)), lookups, len(tune.rows[0]), copied, symbols),
            boundaries, refill_parts(refills_of, file, bound, tune))


def refill_parts(rows, file, bound, tune):
    """parts_of a run's frames, with what the table's payload marks: a
    DTX3 table at the tune file's field at 12, its flags at 19 past it
    (DTX's SPEC.md 2.4), bit 1 a loop longer than the ring, replayed, and
    L, the live columns, at 20; the loop's rows; and the period, P, the
    turns a refill comes round in, and the unit, k, which the bound tune's
    image has in its format block at 16, at +14 and +18 (DTX, abi.md 1)."""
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
    """P and k of a bound tune's image, out of its format block, 16 bytes
    into the image (DTX, abi.md 1): the period the packager set, the
    column count or above, and the unit. The image is at the field at 16
    (BINARIES.md 1.1)."""
    block = long_at(bound, 16) + 16
    return struct.unpack(">H", bound[block + 14:block + 16])[0], bound[block + 18]


WRITE = re.compile(r"ym write data reg=0x([0-9a-f]+) val=0x([0-9a-f]+) .* pc=([0-9a-f]+)")
MFPW = re.compile(r"mfp write \S+ ([0-9a-f]+)=0x([0-9a-f]+) video_cyc=(\d+) .* pc=([0-9a-f]+)")
VBLA = re.compile(r"^VBL=(\d+) clock=(\d+)")
# the video cycle the VBL comes at, and the cycles it is pending: a
# write's video_cyc counts from the video frame's first cycle, a few dozen
# before the VBL, and the exception, the line above, waits for a handler
# of a higher level to return
VBLV = re.compile(r"^VBL \d+ video_cyc=(\d+) pending_cyc=(\d+)")
VIDEO_CYC = re.compile(r"video_cyc=(\d+)")
CYCLE = re.compile(r"video_cyc=(\d+)")
# The cycles of a chip write's instruction by the 68000's table, the
# line's last field. video_cyc is the cycle the instruction starts at.
# Between two writes of the player's syncs, the gap of video_cyc plus
# these cycles is the gap of their bus accesses on Hatari's sound clock,
# and the rig times a sync there.
ACCESS = re.compile(r"instr_cycle (\d+)")

# A video frame of the ST under Hatari, at 50 Hz: 313 lines of 512 cycles,
# the cycles a write's video_cyc counts to before it starts again at 0.
VIDEO_FRAME = 313 * 512

# Hatari 2.6.1 stamps a write late on line 310 of a frame at 50 Hz
# (src/video.c). Its HBL interrupt restarts the video counter there at
# cycle 56, and where the interrupt comes during an MFP access, the
# handler returns before it clears Video_GetPosition_ForceInc, the
# cycles the access's instruction had run; every stamp includes them
# until the end-of-line interrupt at cycle 400 clears them. An end of
# interrupt, move.b #eoi,$fffa0f.w, writes 12 cycles in, so a write
# whose instruction starts between the two is stamped 12 cycles late,
# and Hatari's sound clock has it on time. A sync has no MFP access
# between its writes, so a gap of it is wrong only across cycle 400:
# from a write stamped on line 310 at cycles 56 to 411 to one stamped at
# cycle 400 or later.
LATE_LINE = 310
LATE_FROM = 56
LATE_TO = 400
LATE_BY = 12


def late_across(a, b):
    """Whether a gap from a write whose instruction starts at video cycle a
    to one at b crosses the end of line 310's late stamps."""
    line = LATE_LINE * 512
    return line + LATE_FROM <= a < line + LATE_TO + LATE_BY and b >= line + LATE_TO


def steps(spans):
    """Of a sync's four gaps, each whether it is as SPEC.md 1.12.3
    defines: write 2 less than a step after write 1, write 3 2n steps
    after write 1, n 1 or more, and writes 4 and 5 each less than a step
    after the write before, a step 32 cycles."""
    hold = spans[0] + spans[1]
    return [0 < spans[0] < 32, hold >= 64 and hold % 64 == 0,
            0 < spans[2] < 32, 0 < spans[3] < 32]


ROM = 0xE00000


def period_read(stem, multiple, counted, footprint):
    """performance.md's row of a fixture at a period multiple, in the
    section on the multiple: the frames, the play call on average and at
    most, the advance on average and in the costliest frame, within
    CYCLES_WITHIN, and the bound tune and its state block in bytes."""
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
    """performance.md's bound tunes and state blocks, a fixture a row,
    against the binder's and the field at 12 of what it bound (BINARIES.md
    1.1); the release's columns beside them are that release's, and the
    last column is the two together against them."""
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
    """Check summaries against full runs, including the frame outside advance."""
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
    """performance.md's dense register columns against the rig: the write
    and the test the section names, the old test, and what the columns
    cost or save a frame over the eleven fixtures, a cost the least to the
    most on the tunes they cost and a saving the least to the most on the
    rest, each figure rounded to a cycle."""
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
        else:
            stale.append("no fixtures for " + label)
    return stale


# The kit's tunes the section on a counted tick of two columns reads: a
# marked and a counted source on setEnvelope, and a counted source of one
# column on each target whose register reads a whole byte.
ENVELOPE_TUNES = ("envelope.ymxr", "envelope-counted.ymxr")
COUNTED_TUNE = "counted.ymxr"
# The table's rows, each the path its tick runs.
COUNTED_ROWS = {"a row written, the places stepped": "on",
                "the end, the places to row `RR`": "loop",
                "the end, the timer stopped": "stop"}


def counted_read(code, symbols, cycles_of, general):
    """performance.md's section on a counted tick of two columns against the
    rig, for the build assembled: its table's two columns of that build, the
    marked and the counted ticks of the kit's two envelope tunes; a counted
    tick of one column on the kit's counted tune against the general tick
    the fixtures measured (general, by kind); the differences the section
    draws; the handlers' sizes and the player's; and the envelope tune's
    last two periods, the marker added to the last."""
    text = read_doc()
    section = text[text.index("## A counted tick of two columns"):
                   text.index("## A tick through an absolute address")]
    stale = []
    kit = os.path.join(ROOT, "doc", "conformance", "tunes")
    got = {name: check(os.path.join(kit, name), code, symbols, CyclesOn(cycles_of))[3]
           for name in ENVELOPE_TUNES + (COUNTED_TUNE,)}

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
        counted = (one(ENVELOPE_TUNES[0], "wide %s alone" % then),
                   one(ENVELOPE_TUNES[1], "counted wide %s alone" % then))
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
    # the marker is bit 7 of R12, the high byte: 1 << 15 of the period
    counted = (1 << 15, periods[-2], periods[-1], periods[-1] - (1 << 15))
    if marker != counted:
        stale.append("envelope marker %s, expected %s" % (marker, counted))
    return stale


# Lookup tick paths measured against performance.md. The general
# instance alone replaces interrupt-level lowering with two nops for a
# one-effect tune; other lookup kinds use one row for both cases.
def _mapped_rows():
    rows = [("a row written, the place stepped", ("mapped on",)),
            ("the marker, the place to row `RR`", ("mapped loop", "mapped loop alone")),
            ("the marker, the timer stopped", ("mapped stop", "mapped stop alone")),
            ("a row written, the tune running one effect", ("mapped on alone",))]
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
            rows.append(("%s, %s" % (shape, path),
                         ("mapped %s %s" % (kind, then), "mapped %s %s alone" % (kind, then))))
    return tuple(rows)


MAPPED_TICKS = _mapped_rows()

# Measured remap-frame paths and source shapes, using lookup_events
# labels.
MAPPED_STEPS = (("a start at row 0", "start"),
                ("a remap between two transformations", "switch"),
                ("a remap from the identity", "from the identity"),
                ("a remap to the identity", "to the identity"))
MAPPED_SHAPES = ("lk", "square", "one")

# The two reads the table of a row's read compares with the key's write,
# each with the marker's branch: the table's address into a0 and an
# indexed read, and an indexed read through the program counter, the
# registers each uses saved and put back. The table is the word before
# the code, and the branch falls through to the next instruction.
LEA_READ = ("t:      dc.w    0\n"
            "        move.w  d0,-(sp)\n        move.l  a0,-(sp)\n        clr.w   d0\n"
            "        move.b  t(pc),d0\n        lea     t(pc),a0\n"
            "        move.b  (a0,d0.w),$FFFF8802.w\n        bmi.s   e\n"
            "        movea.l (sp)+,a0\n        move.w  (sp)+,d0\ne:\n")
PC_READ = ("t:      dc.w    0\n"
           "        move.w  d0,-(sp)\n        clr.w   d0\n        move.b  t(pc),d0\n"
           "        move.b  t(pc,d0.w),$FFFF8802.w\n        bmi.s   e\n"
           "        move.w  (sp)+,d0\ne:\n")

# Identity-tick fixtures for comparison with lookup ticks: multi-column
# and counted shapes, covering loops and stops, plus ordinary fixtures
# and identity paths in mapped tunes.
IDENTITY_TUNES = ENVELOPE_TUNES + (COUNTED_TUNE, "voices.ymxr")

# The tune of mapped_tunes whose costliest call the cost of 34 columns
# names.
FOUR_REMAPS = "four sources through 256 entries remapped in one row"

# The tune of mapped_tunes whose remaps a remap at the frame reads
# against a change of copy: effect 0's, each between two
# transformations, the page found and the timer running.
FADE = "a fade on setR8"


def instructions(module, code, at, n, to=None):
    """The cycles and the bytes of n instructions of code from at, counted
    as the rig counts the player's, a branch among them falling through to
    the next instruction, or branching to `to`."""
    start, total = at, 0
    for _ in range(n):
        words = struct.unpack(">5H", (code[at:at + 10] + bytes(10))[:10])
        after = (to or at + 2) if words[0] >> 12 == 6 else None
        cycles, size = module.cycles_of(words, 0, None, at, after, None)
        total += cycles
        at += 2 * size
    return total, at - start


def span(values, comma=","):
    """Format one count or a range with a configurable thousands separator."""
    low, high = format(min(values), comma), format(max(values), comma)
    return low if low == high else "%s to %s" % (low, high)


def mapped_read(code, symbols, cycles_of, general, plays):
    """Verify the lookup sections of performance.md on the selected build:
    tick costs by kind against identity equivalents, frame start/remap
    routines, page selection, copying and switching. Also check each
    tune's worst frame with and without those routines, period and unit,
    plus ordinary-fixture overhead on the lookup core. general contains
    ordinary-fixture tick counts by kind.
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
    for title, at, kinds in mapped_tunes():
        result = check(at, code, symbols, CyclesOn(cycles_of), spans=spans_of.setdefault(title, []))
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
    for name in IDENTITY_TUNES:
        for kind, spent in check(os.path.join(kit, name), code, symbols,
                                 CyclesOn(cycles_of))[3].items():
            identity.setdefault(kind, set()).update(spent)
    for kind, spent in ticked.items():
        if not kind.startswith("mapped "):
            identity.setdefault(kind, set()).update(spent)

    # the ticks, a column a build: as it is, lean, and absolute
    column = {(True, False): 1, (True, True): 2, (False, False): 3}.get((PCREL, LEAN))
    read = set()
    for row, kinds in MAPPED_TICKS:
        m = re.search(r"^\| %s \| (\d+) \| (\d+) \| (\d+) \|$" % re.escape(row), ticks_at, re.M)
        spent = set()
        for kind in kinds:
            spent |= ticked.get(kind, set())
            read.add(kind)
        if not m or not spent or column is None:
            stale.append("performance.md's ticks through a transformation read %s for %s, and"
                         " the rig counts %s" % (m and m.groups(), row, sorted(spent)))
        elif not near(int(m.group(column)), spent):
            stale.append("performance.md reads the tick %s through a transformation as %s,"
                         " and the rig counts %s" % (row, m.group(column), sorted(spent)))
    unread = sorted(kind for kind in ticked if kind.startswith("mapped ") and kind not in read
                    and not kind.startswith(("mapped square", "mapped one")))
    if unread:
        stale.append("performance.md has no row for the ticks %s" % unread)
    # each against the identity's tick of its shape
    more = numbers(ticks_at, "Lookup overhead", "Extra cycles")
    paired = Counter()
    for kind, spent in sorted(ticked.items()):
        base = kind[len("mapped "):]
        if not kind.startswith("mapped ") or base not in identity \
                or base.startswith(("square", "one")):
            continue
        loops = " loop" in kind
        # a stop branches to the effect's halt through the instance's
        # bra.w after its loop, which the loop word reaches
        want = more[1 if "stop" in base.split() else 0]
        if len(spent) != 1 or len(identity[base]) != 1 or \
                next(iter(spent)) - next(iter(identity[base])) != want:
            stale.append("the tick %s is %s through a transformation and %s through the identity,"
                         " not %s more" % (base, sorted(spent), sorted(identity[base]), want))
        paired["loop" if loops else "stop" if " stop" in kind else "on"] += 1
    if set(paired) != {"on", "loop", "stop"}:
        stale.append("performance.md's ticks through a transformation are read against the"
                     " identity's on %s" % dict(paired))
    # the 24 in its parts, on the builds that read the row through the
    # program counter and through an absolute address: the key's write,
    # the page read, and the identity's read of the row it replaces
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
    for kind in ("square", "square alone", "one", "one alone"):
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
        # the row's read and the frame are the player as it is
        return stale

    # a page: the 256 bytes a key reaches, since the key is a byte
    assert numbers(frame_at, "Lookup storage", "Bytes")[3] == 256
    # the row's read: the general handler's and its lookup instance's,
    # and the two for comparison, each with the marker's branch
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

    # the frame: each row with one start or one remap of one effect, its
    # routine from the call to the return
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
            # the page's selection in its routine, or the fill of the
            # page not in use, each with the table's address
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
    # every page in the list: no remap fills a page of the fallback
    if pages.get("fill") or pages.get("filled"):
        stale.append("a remap fills a page at the frame: %s" % sorted(pages))
    compare_row(stale, frame_at, "Remap operation", "Select page from identity",
                span(pages.get("found", {0})))
    # the cache, the last bytes of the record (68k/player/equates.S,
    # FX_LBYTE)
    deferred = build([d for d in DEFINES if d != DEFER_ON] + [DEFER_ON])[1]
    compare_row(stale, frame_at, "Lookup storage", "Bytes",
                symbols["FX_SIZE"] - symbols["FX_LBYTE"], symbols["FX_SIZE"], deferred["FX_SIZE"], 256, cycles=())
    if deferred["FX_SIZE"] - deferred["FX_LBYTE"] != symbols["FX_SIZE"] - symbols["FX_LBYTE"]:
        stale.append("the cache is %d bytes of the record with the deferred start in"
                     % (deferred["FX_SIZE"] - deferred["FX_LBYTE"]))
    compare_row(stale, frame_at, "Remap operation", "Atomic page change", span(switched or {0}))
    # a start at row 0 of a marked source of one column from the effect's
    # start in the frame code to its rate: through the identity, and
    # through a transformation in a frame that starts it alone, the page
    # found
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
    # the copy table: a row a fill kind and a count of entries, the copies
    # init makes (INIT_COPIES)
    copies = {key: set(v) for key, v in INIT_COPIES.items()}
    kind, listed = None, set()
    for label, entries, cycles in table_rows(frame_at, "the copy"):
        kind = {"entry k at k": 0, "the same": kind}.get(
            label, 1 if label.startswith("a marked column") else
            2 if label.startswith("a counted source on `setR7`") else None)
        key = (kind, int(entries))
        listed.add(key)
        # the mirror's second write and the ports' first, out of the copy
        # (ymxr_fill): move.l d1,d16(a4) after a move.l to (a4)+, and lea
        # d16(a4),a4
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
    # init copies every page of a list, so the rig counts more sizes than
    # the table has rows, and each row is a size it counts
    if not listed <= set(copies):
        stale.append("performance.md's copies are %s, and the rig counts %s"
                     % (sorted(listed, key=str), sorted(copies)))
    routine = doc_row(frame_at, "the row", "a remap between two transformations")[0]
    if not near(routine, span(totals.get(("switch", "lk", ()), {0}))):
        stale.append("volume remap with a prefilled page")
    # a volume's change through copies, on the cores without the lookup:
    # each start of COPY_ROWS from _now and from _unset to _rate, without
    # the deferred start and with it; and through a transformation on this
    # core, each remap of FADE between two transformations, from _unset to
    # _rate
    now_, unset_ = [], []
    for defer in (False, True):
        core_ = build([d for d in DEFINES if d not in (MAP_ON, DEFER_ON)]
                      + ([DEFER_ON] if defer else []))
        spans_ = []
        R = check(copies_tune(), core_[0], core_[1], CyclesOn(cycles_of), spans=spans_)[5][1]
        for label, into in (("now", now_), ("unset", unset_)):
            into.append({n for f, _, at, n in spans_ if f % R in COPY_ROWS and at == label})
    fade = next((lookups for title, _, _, lookups, _ in played if title == FADE), [])
    remapped = {n for f, i, at, n in spans_of.get(FADE, ())
                if at == "unset" and fade[f][0] == [(0, "switch", "lk")] and not fade[f][2]}
    compare_row(stale, frame_at, "Start point", "Effect start",
                *(span(values or {0}) for values in now_), "-", "-")
    less = (next(iter(unset_[0])) - next(iter(remapped))
            if len(unset_[0]) == 1 and len(remapped) == 1 else None)
    compare_row(stale, frame_at, "Start point", "Effect 0 source test",
                span(unset_[0] or {0}), span(unset_[1] or {0}), span(remapped or {0}), less)
    # Restrict the fallback check to the table with the copy and remainder.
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
    # Measure version 9 frame overhead with and without lookup support.
    # Rows without a start or place reset use the effect-head path;
    # other rows use their V9_PATHS label.
    plain = build([d for d in DEFINES if d != MAP_ON])
    heads, paths, narrow = set(), {}, set()
    for title, at, rows in v9_tunes():
        looked = check(at, code, symbols, CyclesOn(cycles_of))
        without = check(at, plain[0], plain[1], CyclesOn(cycles_of))
        effects, R = bin(looked[5][5] & 0x0F).count("1"), looked[5][1]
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
    def path(name):
        return next(iter(paths[name])) if len(paths.get(name, ())) == 1 else None
    fixture = next(((patched, effects) for _, _, patched, effects, _ in plays.values()
                    if effects & 0x0F), None)
    if fixture is None:
        stale.append("no fixture runs an effect on the core with the lookup in")
    else:
        # the head's read of each mapping column, as init patched it, and
        # the branch at the start
        patched, effects = fixture
        if {instructions(module, patched, symbols["q_%d" % (C + i)], 1)[0]
                for i in range(4) if effects & 1 << i} != {path(None)}:
            stale.append("the heads of the mapping columns of a fixture are not %s" % path(None))
        now = symbols["ymxr_tick0_now"]
        aimed = now + 2 + struct.unpack(">h", patched[now + 2:now + 4])[0]
        branch = numbers(frame_at, "a path of the frame", "a start at row 0")[0]
        if not near(branch, instructions(module, patched, now, 1, to=aimed)[0]):
            stale.append("identity start branch")
        if aimed != symbols["ymxr_tick0_start"] or path("start") != \
                instructions(module, patched, now, 1, to=aimed)[0]:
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
    # mulu is 38 cycles and 2 a bit set of its source (the 68000's manual)
    if times != 2 * (bin(record[0]).count("1") - bin(record[1]).count("1")):
        stale.append("a start of several columns is %d more than a start, not its multiply's" % times)
    level = (path("square start") or 0) - (path("start") or 0)
    compare_row(stale, frame_at, "Square level", "Row 0", level, -(path("square reset") or 0))
    if path("square start kept") != level + path("start kept"):
        stale.append("a square's start at the running row is %s, not %d"
                     % (path("square start kept"), level + path("start kept")))
    more_on = [got[1] - said[1] for said, got, _, _, _ in plays.values()]
    more_at = [got[2] - said[2] for said, got, _, _, _ in plays.values()]
    compare_row(stale, frame_at, "Lookup core", "Version 9", len(v9_tunes()), len(plays),
                span(more_on or [0]), span(more_at or [0]), cycles=(2, 3))

    # Verify version 10 column count, period, unit and worst frame cost,
    # including and excluding lookup routines.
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
    # its first row's starts and copies, and its row of four remaps'
    frames = next((lookups for title, _, _, lookups, _ in played if title == FOUR_REMAPS), [])
    begun = frames[0] if frames else ([], {}, [])
    remapped = next((frame for frame in frames if len(frame[0]) == 4
                     and all(what == "switch" for _, what, _ in frame[0])), ([], {}, []))
    shapes = {shape for _, what, shape in begun[0] if what == "start"}
    compare_row(stale, cost_at, "Mapped calls", "Kit", len(played), len(over),
                len(begun[0]) if shapes == {"lc"} else shapes, len(remapped[0]), four, cycles=(4,))
    return stale


# The rows of the section on a cut's table of ticks, each with the
# columns of the source and the path (cut_read).
CUT_TICKS = (("one column, a row written", 1, "on"),
             ("one column, the end of a pass, the place to its loop row", 1, "loop"),
             ("one column, the end of a pass, the timer stopped", 1, "stop"),
             ("two columns, a row written", 2, "on"),
             ("two columns, the end of a pass, the places to its loop row", 2, "loop"),
             ("three columns, a row written", 3, "on"),
             ("three columns, the end of a pass, the places to its loop row", 3, "loop"))

# The rows of its table of a start and a recut at the frame, each with the
# shapes cut_events reads that it covers.
CUT_FRAMES = (("one column", ("one column", "a square", "one row", "counted one column",
                              "counted a square", "counted one row")),
              ("two columns", ("two columns", "counted two columns")),
              ("three columns", ("three columns", "counted three columns")),
              ("one column, through a transformation",
               tuple("mapped " + shape for shape in ("one column", "a square", "one row",
                                                     "counted one column", "counted a square",
                                                     "counted one row"))))


def cut_read(code, symbols, cycles_of, general):
    """performance.md's section on a cut against the rig, on the player as
    it is with the lookup in, over the tunes of the check of cuts that
    defer no start (cut_cases): each tick under a cut by the source's
    columns and shape, against a marked source's under cut 0, the fixtures'
    of one column (general, by kind) and the kit's voices.ymxr's of two and
    three; a start under a cut and a recut at the frame (cut_events); and
    each tune's costliest call, whole and as R4.5 counts it, the routines
    of the lookup and of the cut apart."""
    text = read_doc()
    if "\n## A cut\n" not in text:
        return ["performance.md has no section on a cut"]
    section = text[text.index("\n## A cut\n") + 1:]
    if "\n## " in section:
        section = section[:section.index("\n## ")]
    stale = []
    played, ticked, frames = [], {}, {}
    for title, at, deferred in cut_cases():
        if deferred:
            continue
        spans, cuts = [], []
        result = check(at, code, symbols, CyclesOn(cycles_of), spans=spans, cuts=cuts)
        for kind, spent in result[3].items():
            # a tick under a cut costs the same on a tune of one effect
            ticked.setdefault(kind, set()).update(spent)
        events = {(f, i): (what, shape) for f, i, what, shape in cuts}
        for f, i, label, n in spans:
            what, shape = events.get((f, i), (None, None))
            if (label, what and what.startswith("recut")) in (("now", False), ("unset", True)):
                frames.setdefault((what, shape), set()).add(n)
        played.append((title, result[2], result[5][8], cuts))

    def under(columns, then, mapped=False, alone=None):
        """The ticks under a cut of every shape of that many columns, on
        that path, of the tunes of one effect, of several, or both."""
        shapes = CUT_FRAMES[3 if mapped else columns - 1][1]
        return {n for kind, spent in ticked.items() for n in spent
                for shape in shapes
                if kind in ("cut %s %s" % (shape, then), "cut %s %s alone" % (shape, then))
                and (alone is None or kind.endswith(" alone") == alone)}
    kit = os.path.join(ROOT, "doc", "conformance", "tunes")
    voices = check(os.path.join(kit, "voices.ymxr"), code, symbols, CyclesOn(cycles_of))[3]
    # under cut 0, the fixtures' ticks and those of the tunes of cuts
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
    plain = numbers(text.split("| tick | as it is | lean |")[0],
                    "tick", "a square's two rows, no place stepped")[0]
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
    for columns, then in ((1, "on"), (1, "loop")):
        if under(columns, then, alone=True) and under(columns, then, alone=True) != \
                under(columns, then, alone=False):
            stale.append("a tick under a cut %s costs %s on a tune of one effect and %s on"
                         " several" % (then, under(columns, then, alone=True),
                                       under(columns, then, alone=False)))

    # the frame: a start under a cut at row F and a recut on a running
    # timer, by the source's columns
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

    # each tune's costliest call, whole and as R4.5 counts it, the routines
    # of the lookup and of the cut apart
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
    # the calls past the budget counted whole, the costliest first: each at
    # its first row, which starts as many sources; the first's through a
    # transformation, the second's of two and three columns under a cut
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


# The rows of the table of a tick of copy from frame (performance.md, Copy
# from frame), each with the kind check counts the tick under (copy_kind,
# then move where the tick runs the handler of copy from frame and loop at
# the end of a pass) and the row of the table of a cut whose column under
# a cut is the same path, or None.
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
    """Each frame's cycles in the frame's register steps, ymxr_regs to
    ymxr_played, of a tune that copies from frame, on the same rows: the
    tune bound and played on the player check plays it on, with the
    frame's first read written back over the branch init writes there
    (ymxr_copysites), and the play call alone, without a tick."""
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
    # The first read of each is the coarse period of tone A: through a1,
    # or an immediate where the column is constant (ymxr_put), and init
    # writes the copy's as it writes the frame's.
    first = CODE + min(symbols["k_%d" % n] for n in range(14))
    regs = symbols["ymxr_regs"]
    assert code[regs:regs + 2] == b"\x14\x29", "the frame's first read is not move.b d16(a1),d2"
    assert bytes(m.mu.mem_read(first, 2)) in (b"\x14\x29", b"\x14\x3c"), \
        "the first read of copy from frame's register steps is not the frame's"
    m.mu.mem_write(CODE + regs, bytes(m.mu.mem_read(first, 4)))
    out = []
    for _ in range(frames):
        cycles._settle(None)
        before = cycles.spent["registers"]
        assert m.call("play", a0=workspace) == 0, "the play call ended the tune"
        cycles._settle(None)
        out.append(cycles.spent["registers"] - before)
    return out


def synced_read(general):
    """performance.md's section on a tick of a target of a sync against
    the kit's ticks of that handler, on the player as it is: a row
    written, the end of a pass and copy from frame, each at the sync
    lengths 1, 8 and 16, a pad of 64 cycles a step of the sync length
    between them (68k/player/ticks.S, TICKW)."""
    text = read_doc()
    if "\n## A tick of a target of a sync\n" not in text:
        return ["performance.md has no section on a tick of a target of a sync"]
    section = text[text.index("\n## A tick of a target of a sync\n") + 1:]
    section = section[:section.index("\n## ")] if "\n## " in section else section
    counted = {}
    for kind, spent in general.items():
        counted.setdefault(kind.replace(" alone", ""), set()).update(spent)
    stale = []
    for row, kind in (("a row written, the places stepped", "synced on"),
                      ("the end, the places to row `RR`", "synced loop"),
                      ("copy from frame", "synced copy loop")):
        m = re.search(r"^\| %s \| ([\d,]+) \| ([\d,]+) \| ([\d,]+) \|$" % re.escape(row),
                      section, re.M)
        spent = counted.get(kind, set())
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
    """performance.md's section on a sync at a start against the kit's
    starts on a target of a sync (START_COSTS), on the player as it is: the
    table of a start of a source's rows and of copy from frame on Timer A or
    B at the sync lengths 1, 8 and 16, the read of the voice's row aside,
    the least over the cores, and the table of waits from the
    select's write to write 1, the read, Timers C and D, the place's reset
    and a select the routine leaves to the site (68k/player/sync.S,
    ymxr_ssel)."""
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
        # each start's cycles less the least on Timer A or B at its source,
        # its sync length and, for the place's reset, its core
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
    """performance.md's section on copy from frame against the rig, over
    the tunes of its check (copy_cases), each on the player as it is with
    the lookup in and with the deferred start in as well where the tune
    defers a start: each tick by its handler's columns, against the
    counted handler's under a cut; the register steps of each frame
    against the frame's on the same rows (frame_registers), the records
    read again or the mask kept apart, and the stubs that mark a row; a
    start at the frame by its target's columns; and each tune's costliest
    call, whole and as R4.5 counts it."""
    text = read_doc()
    if "\n## Copy from frame\n" not in text:
        return ["performance.md has no section on copy from frame"]
    section = text[text.index("\n## Copy from frame\n") + 1:]
    if "\n## " in section:
        section = section[:section.index("\n## ")]
    stale = []
    ticked, starts, played = {}, {}, []
    steps, reread, kept, marks, aims, wrong = set(), {}, {}, set(), set(), []
    for title, at in copy_cases():
        spans = []
        result = check(at, code, symbols, CyclesOn(cycles_of), spans=spans)
        defers = needs(result[5][5])[0]
        for kind, spent in result[3].items():
            if kind.startswith("copy "):
                ticked.setdefault(kind.replace(" alone", ""), set()).update(spent)
        copied = result[5][10]
        plain = frame_registers(at, code, symbols, cycles_of, len(copied))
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
            # the records read again after a row that marks the frame and
            # while a deferred start is armed, and on no other frame
            if bool(read) != bool(calls or pending):
                wrong.append((title, f, read, calls, pending))
        # each start of copy from frame at the frame, from _now to the
        # rate, by the frame it is in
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

    # each tick, by its handler's columns, and the same path under a cut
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
    left = sorted(kind for kind in ticked if not kind.endswith((" loop", " switch", " move")))
    if left:
        stale.append("a tick of copy from frame runs another path than the end of a pass or"
                     " the handler of copy from frame: %s"
                     % left)

    # the register steps of a frame against the frame's on the same rows,
    # the records read again or the mask kept, and the stubs that mark a row
    compare_row(stale, section, "Frame operation", "Extra register work", span(steps))
    compare_row(stale, section, "Frame operation", "Test handler and set vector", span(aims))
    compare_row(stale, section, "Frame operation", "Mark row and restore vector",
                span({round(n) for n in marks} or {0}))
    for label, counts in (("Read records", reread), ("Reuse mask", kept)):
        compare_row(stale, section, "Frame mask", label,
                    span(counts.get(False, {0})), span(counts.get(True, {0})))

    # a start at the frame, by the target's columns, on either player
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

    # each tune's costliest call, whole and as R4.5 counts it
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
    """Where ST4's decoder is in a bound tune's image, and the two
    parse heads inside it.

    The image is DTX's packager's output, and DTX's rig assembles the same
    template for its labels, so ST4_resume is the decoder's first byte and
    ST4_init the byte after its last: a cycle of the image is inside the
    decoder or outside it by its pc. An operation is an entry to one of the
    two heads, a new offset or a run of literals.
    """
    image, labels = dtx.package(file[long_at(file, 12):])
    at = FILE + tune.image_at
    # The packager reads the tune-file tail, including sources; the
    # binder packages the tune table separately. Compare their
    # reader-image regions only, ending at the transformation block in
    # version 10 or the bound file's end otherwise (BINARIES.md 1.2).
    have = bound[tune.image_at:tune.image_end]
    over = min(len(image), len(have))
    assert image[:over] == have[:over], \
        "the packager's image is not the image the binder wrote"
    return ((at + labels["ST4_resume"], at + labels["ST4_init"]),
            (at + labels["new_offset"], at + labels["begin_literals"]))


def parts_of(every):
    """The refill figures of performance.md over a run's frames, each frame
    (the cycles outside the decoder, the cycles inside it, the operations
    parsed). A turn past the last slot runs no decoder (DTX, abi.md 4): its
    cycles are the idle turn's, and the refill figures read the rest.

    A refill that parses no operation copies inside a match, at one of a
    few costs: `idles` counts each, and `idle` is the least of the ones a
    twentieth of those refills or more read. A refill that ends at
    the ring's end puts the pointer back by N, so `outsides` lists the
    costs outside the decoder a twentieth of the refills or more read."""
    turns = Counter(out for out, dec, _ in every if dec == 0)
    rows = [row for row in every if row[1]] or every
    idles = Counter(dec for _, dec, ops in rows if ops == 0)
    common = sorted(c for c, n in idles.items() if 20 * n >= sum(idles.values()))
    outs = Counter(out for out, _, _ in rows)
    heaviest = max(rows, key=lambda row: row[1])
    # The fit of the decoder's cycles on the operations parsed, over every
    # refill: its slope is an operation's cost to parse. A tune whose
    # refills all parse the same count has no slope to read.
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
    """The advance's parts over every frame of one tune converted at
    another unit, which check reads at the unit the converter picks."""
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
    """performance.md read against the refill parts a run measured, one
    tune a key (check).

    The document's figures are of the eleven fixtures, so the claims over
    the set are read back on a run of the set: `whole` says this is one.
    """
    text = read_doc()
    stale = []

    def refill_cost(label, values):
        if len(values) != 1:
            stale.append("inconsistent %s costs %s" % (label, values))
        else:
            compare_row(stale, text, "Refill work", label, values[0])
    if whole:
        # A run shorter than a period refills each slot once, after the
        # seed, so its floor is read apart from the others. The period is
        # the tune's (refill_parts): 30 turns at 30 columns, and 34 at 34.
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
        # the three costs of a refill that parses no operation, over the set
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
    """One program under Hatari for that many VBLs: the chip writes in
    order, each with the VBL it lands in, the cycle of the run it lands
    at and the address that wrote it, and where the SNDH file loaded."""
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
    clock = 0
    for line in open(trace, errors="replace"):
        v = VBLA.match(line)
        if v:
            frame += 1
            clock = int(v.group(2))
            continue
        w = WRITE.search(line)
        if w and int(w.group(3), 16) < ROM:
            # video_cyc counts the cycles into the frame, and the VBL
            # line the cycle the frame opened at
            cyc = CYCLE.search(line)
            writes.append((frame, int(w.group(1), 16), int(w.group(2), 16),
                           int(w.group(3), 16),
                           clock + (int(cyc.group(1)) if cyc else 0)))
            continue
        w = MFPW.search(line)
        if w and int(w.group(4), 16) < ROM:
            # an effect's step writes its timer before the row's chip
            # writes, so a run traced with mfp_write reads where the
            # frame procedure opened
            writes.append((frame, 0xFF000000 | int(w.group(1), 16),
                           int(w.group(2), 16), int(w.group(4), 16),
                           clock + int(w.group(3))))
    return writes, at


def mixed_clock():
    """The SNDH entries under a host clock, then the program under Hatari."""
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
        rows = [163, 142, 251, 89]

        machine = Machine(sndh, {}, b"")
        for number, interval in ((1, 6), (2, 5), (1, 6)):
            machine.call("core-init", d0=number)
            for tick in range(1, interval * len(rows) + 1):
                machine.call("core-play")
                wrote = [value for reg, value in machine.psg if reg == 0]
                expect = [rows[tick // interval - 1]] if tick % interval == 0 else []
                assert wrote == expect, "subtune %d, callback %d: %s" % (number, tick, wrote)
        machine.call("core-exit")

        def in_program(name, *args):
            with open(os.path.join(work, name), "wb") as f:
                f.write(tool("ymxr-prg", *args, data=sndh))
            writes, loaded = under_hatari(work, name, 500)
            frame = (loaded + core + symbols["ymxr_frame"],
                     loaded + core + symbols["ymxr_reads"])
            return [(value, cycle) for _, reg, value, pc, cycle in writes
                    if reg == 0 and frame[0] <= pc < frame[1]]

        played = in_program("MIXED.PRG", "-r8")
        assert [value for value, _ in played] == rows * 2, played
        for rate, at in ((50, 0), (60, 4)):
            # The console writes the playing line as each subtune starts.
            cycles = [cycle for _, cycle in played[at + 1:at + 4]]
            gaps = [right - left for left, right in zip(cycles, cycles[1:])]
            assert all(abs(gap - CPU_CLOCK / rate) < CPU_CLOCK / rate * 0.02 for gap in gaps), \
                "%d Hz has these row gaps: %s" % (rate, gaps)
        for most in (3, 5):
            limited = in_program("LIMIT.PRG", "-r%d" % most)
            assert [value for value, _ in limited] == (rows * 2)[:most], limited
    return "mixed subtunes at 50 and 60 Hz, under an SNDH host and on Timer C under Hatari"


def clocks(ym, code, symbols):
    """The stub's two clocks over one SNDH file (BINARIES.md 4.3, 4.7):
    the program plays from Timer C, which the file's clock tag names, and
    from the VBL where -vbl names it. The rows the frame procedure
    writes are one stream either way, and each run plays one row a frame.
    An effect's handler writes the chip from its timer, which runs at its
    period, so the two clocks interleave those writes among the rows
    differently: they are counted here and left out of the comparison."""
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
        # bit 6, the details, is set in every program of the tool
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
    # A row whose columns are unset leaves every register as it is, so
    # the span runs short of the rows played, and a tune ends its writes
    # where it ends them; the two clocks run those writes over the same
    # frames, one row a frame under either, the phase of the first row
    # and the last aside.
    assert abs(spans[0] - spans[1]) <= 2 and max(spans) <= STUB_CLOCKS + 1, \
        "%d rows took %d frames from Timer C and %d from the VBL" % (
            STUB_CLOCKS, spans[0], spans[1])
    ticked = len(timer) - len(rows[0])
    return len(rows[0]), ticked, spans[0], spans[1], evenness(ym, work, code, symbols)


def evenness(ym, work, code, symbols):
    """The timer the tool arms for a rate no multiple of the operating
    system's 200 Hz clock, read on Hatari's MFP: the same tune at 60 Hz,
    whose fields are the divisor 64 and the count 160, 240 ticks a second
    (BINARIES.md 4.10). The stub's handler clears its in-service bit on
    every tick, so the gaps between those writes are the timer's period;
    a row runs at level 5 while it plays, which delays a tick and the
    next one makes up, so the run's mean reads the arming. The
    figure returned is the mean tick in milliseconds, 4.167 for 240 ticks
    a second against 5.000 for the 200 the clock this replaced arms."""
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
    # ISRB, whose bit 5 the stub's handler clears as it enters
    of = [cycle for _, reg, _, pc, cycle in writes
          if reg == 0xFFFFFA11 and stub[0] <= pc < stub[1]]
    assert len(of) > 100, "the stub's handler wrote its in-service bit %d times" % len(of)
    mean = (of[-1] - of[0]) / (len(of) - 1) / CPU_CLOCK * 1000
    assert abs(mean - 1000.0 / ticks) <= 0.02, \
        "the timer ticked every %.3f ms, and %d ticks a second is %.3f" % (
            mean, ticks, 1000.0 / ticks)
    return mean


class Program:
    """An exported program (BINARIES.md 4) run whole on an emulated 68000,
    with the part of TOS it calls: Getrez, Supexec, Cconws, Crawcin,
    Pterm0, Kbdvbase with its keyboard routine, Bconstat, Bconin and
    Bconout. The VBL interrupts it at the rate of the display, one of
    DISPLAYS or LOW, and each of the four timers where the MFP's registers read
    that it runs, in the MFP's order of priority and not while its bit or
    that of a timer above it is in service. A byte of the keyboard waits in
    its ACIA until TOS's routine reads it: a key pressed is down and goes to
    the BIOS's buffer, a key released is up, and the bytes of a report are
    skipped.

    Time is a count of instructions, GAP between two interrupts' slots and
    SLOTS slots a fiftieth of a second, so a run is the same on every host.
    The instructions of a handler are outside the count.

    TOS writes a character to the screen its variable at $44E has the
    address of, a byte at the row's first line of pixels and its colour 80
    bytes past it, so a screen is read back from the memory the video base
    shows (screen). A character in the last column is an error, since a
    screen with the auto-wrap on moves the cursor for it, and so is a line
    feed on the last row, which scrolls.

    An interrupt saves the CPU's context, and the handler's rte restores
    it, since a read of SR inside a translation block returns wrong
    condition codes (status). A handler of the program keeps every
    register."""

    BASE, SLOTS, GAP = 0x10000, 60, 50

    # TOS's table of keyboard vectors and the routine at its last one, a trap
    # the model performs and an rts; the byte of the key click; the bytes
    # after a report's first, $F6 to $FF
    VECTORS, IKBDSYS, CONTERM = 0x900, 0x940, 0x484
    REPORTS = [7, 5, 2, 2, 2, 2, 6, 2, 1, 1]

    # a display: the slots a VBL, what Getrez returns, the shifter's
    # resolution and the sync mode
    DISPLAYS = {"colour at 50 Hz": (60, 1, 1, 2), "colour at 60 Hz": (50, 1, 1, 0),
                "monochrome": (42, 2, 2, 2)}
    LOW = (60, 0, 0, 2)

    # where the screen TOS begins with is, its bytes and those of a row, the
    # variable TOS reads its address from, and the video base's two bytes
    SCREEN, SCREEN_BYTES, ROW, V_BAS_AD = 0xF8000, 32000, 1280, 0x44E
    VIDEO = 0xFFFF8201

    # the palette TOS sets, and the program's: the background, a label, the
    # playing line and the text (BINARIES.md 4.6)
    DESKTOP = [0x777, 0x700, 0x070, 0x770, 0x007, 0x707, 0x077, 0x555,
               0x333, 0x733, 0x373, 0x773, 0x337, 0x737, 0x377, 0x000]
    INKS = [0x000, 0x733, 0x070, 0x777]

    # a timer, the highest priority first: its vector, its data and control
    # registers and where its prescaler is, its enable register, with the
    # pending, in-service and mask registers 4, 8 and 12 past it, and its bit
    TIMERS = {"A": (0x134, 0xFFFFFA1F, 0xFFFFFA19, 0, 0xFFFFFA07, 0x20),
              "B": (0x120, 0xFFFFFA21, 0xFFFFFA1B, 0, 0xFFFFFA07, 0x01),
              "C": (0x114, 0xFFFFFA23, 0xFFFFFA1D, 4, 0xFFFFFA09, 0x20),
              "D": (0x110, 0xFFFFFA25, 0xFFFFFA1D, 0, 0xFFFFFA09, 0x10)}

    def __init__(self, prg, display="colour at 50 Hz", top=0xF0000):
        text, data, bss = struct.unpack(">III", prg[2:14])
        mu = self.mu = Uc(UC_ARCH_M68K, UC_MODE_BIG_ENDIAN)
        mu.ctl_set_cpu_model(UC_CPU_M68K_M68000)
        for at, size in ((0, 0x100000), (0xFFFF8000, 0x1000), (0xFFFFF000, 0x1000)):
            mu.mem_map(at, size)
        mu.mem_write(self.BASE, bytes(prg[28:28 + text + data]))
        # the basepage, and the stack with its address past a return's
        mu.mem_write(0x1000 + 16, struct.pack(">IIIII", self.BASE + text, data,
                                              self.BASE + text + data, bss, 0))
        mu.mem_write(top, struct.pack(">II", 0, 0x1000))
        mu.reg_write(UC_M68K_REG_SR, 0x2300)
        mu.reg_write(UC_M68K_REG_A7, top)
        # the memory the program may write a page to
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
        # the host's handlers, an rte each, its masks and its two clocks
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
        # the keys TOS has as down, those in the BIOS's buffer, the bytes of
        # a report still to come, and whether a key clicked
        self.down, self.buffer, self.report, self.clicked = set(), [], 0, False
        self.inside, self._status = [], mu.context_save()
        # each value above 0 the program writes to R0, with its frame
        self.rows = []
        mu.hook_add(UC_HOOK_INTR, self._raised)
        mu.hook_add(UC_HOOK_MEM_WRITE, self._psg, begin=PSG, end=PSG + 3)
        mu.hook_add(UC_HOOK_MEM_READ, self._acia, begin=0xFFFFFC00, end=0xFFFFFC02)
        mu.hook_add(UC_HOOK_MEM_WRITE, self._mfp, begin=0xFFFFFA0B, end=0xFFFFFA11)

    @property
    def frame(self):
        return self.slot // self.SLOTS

    @property
    def machine(self):
        """What the program writes back as it ends: the five vectors, the
        byte of the key click, the video base's two, the palette, and the
        MFP's enable, mask, control and data registers."""
        read = lambda at, size: bytes(self.mu.mem_read(at, size))
        return [read(at, 4) for at in (0x70, 0x110, 0x114, 0x120, 0x134)] + [
            read(self.CONTERM, 1), read(self.VIDEO, 1), read(self.VIDEO + 2, 1),
            read(PALETTE, 32)] + [
            read(0xFFFFFA00 + at, 1)
            for at in (0x07, 0x09, 0x13, 0x15, 0x19, 0x1B, 0x1D, 0x23, 0x25)]

    def _mfp(self, mu, access, address, size, value, data):
        """A pending or an in-service register written: a 0 clears a bit."""
        for lane in range(size):
            at, byte = address + lane, value >> 8 * (size - 1 - lane) & 0xFF
            for bits, past in ((self.pending, 4), (self.service, 8)):
                if at - past in bits:
                    bits[at - past] &= byte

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

    def _acia(self, mu, access, address, size, value, data):
        if address == 0xFFFFFC00:
            mu.mem_write(address, bytes([2 | bool(self.keys)]))
        else:
            raise AssertionError("the program reads the keyboard's byte, which is TOS's to read")

    def _keyboard(self):
        """TOS's keyboard routine: the byte in the ACIA read."""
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
        """A byte to TOS's screen: a character at the cursor, a carriage
        return, a line feed, or a byte of an escape of the VT52: E, K, b
        and Y."""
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
        """The words of the palette the screen shows the background and the
        colours 1, 2 and 15 of TOS's text in, each number cut to the planes
        of the resolution. High resolution has one plane, and bit 0 of the
        first word is its background."""
        words = struct.unpack(">16H", self.mu.mem_read(PALETTE, 32))
        if self.getrez == 2:
            return self.INKS if not words[0] & 1 else list(words[:1])
        return [words[pen & (15, 3)[self.getrez]] for pen in (0, 1, 2, 15)]

    def screen(self):
        """The rows of the screen the video base shows, each its text and
        the colours in it, in order, spaces aside."""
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
        """The trap or the rte the 68000 stopped at, performed."""
        mu, self.raised = self.mu, False
        sp = mu.reg_read(UC_M68K_REG_A7)
        at = struct.unpack(">H", mu.mem_read(self.pc, 2))[0]
        if at == 0x4E73:
            self.pc = struct.unpack(">I", mu.mem_read(sp + 2, 4))[0]
            mu.context_restore(self.inside.pop())
            assert mu.reg_read(UC_M68K_REG_A7) == sp + 6, "an rte at another stack"
            return
        call, value = struct.unpack(">HI", mu.mem_read(sp, 6))
        self.pc += 2
        # a call of TOS keeps d3 to d7 and a3 to a6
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
        """The slot's VBL and ticks, each pending until the level of the
        68000 is below its, and a tick until its timer is served."""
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
                    self.pending[enable] &= ~bit
                    self.service[enable] |= bit
                    mu.mem_write(enable + 8, bytes([self.service[enable]]))
                break
        if self.vbl and self._interrupt(4, 0x70):
            self.vbl = False

    def _interrupt(self, level, vector):
        """The handler at a vector entered, where the 68000's level is below
        the interrupt's; whether it was."""
        mu, sr = self.mu, status(self.mu, self._status)
        if sr >> 8 & 7 >= level:
            return False
        self.inside.append(mu.context_save())
        self._push(">HI", sr, self.pc)
        mu.reg_write(UC_M68K_REG_SR, 0x2000 | level << 8)
        self.pc = struct.unpack(">I", mu.mem_read(vector, 4))[0]
        return True

    def run(self, frames, until=lambda: False):
        """The program run on for that many frames, to its end, or to the
        slot until is true at; whether it stopped before the frames did."""
        last = self.slot + frames * self.SLOTS
        while self.slot < last and not self.ended and not until():
            self.mu.emu_start(self.pc, 0xFFFFFFF0, count=self.GAP)
            self.pc = self.mu.reg_read(UC_M68K_REG_PC)
            if self.raised:
                self._exception()
            else:
                self._interrupts()
        return self.slot < last


# The keys of the check of the program: a scan code of the IKBD each.
LEFT_KEY, RIGHT_KEY, UP_KEY, DOWN_KEY = 0x4B, 0x4D, 0x48, 0x50
DIGIT = {"1": 0x02, "2": 0x03}
SPACE_KEY, RETURN_KEY, RELEASED = 0x39, 0x1C, 0x80
MODIFIERS = {"left Shift": 0x2A, "right Shift": 0x36, "Control": 0x1D, "Alternate": 0x38}


def program():
    """Exported programs, run whole (Program). Of several subtunes: the row
    limit over a change of subtune, the names of the list, and a digit of a
    number typed, its pause half a second at every rate and kept where a
    subtune ends. The screens of the details (program_details). A key down as the program starts and released as it plays
    or ends: TOS reads the release. On each display: the rows at the tune's rate, from the
    clock the claims of the set leave, the message where they leave none,
    and the machine as it was once the program ends (BINARIES.md 4.3 to
    4.10)."""
    def tune(title, rate, repeat, values, timers=""):
        """A tune of R0's values, and on each timer named a source of two
        volumes at 75 ticks a second."""
        once = lambda value: [value] + [-1] * (len(values) - 1)
        effect = dict(shape=once(0), target=once(8), source=once(1), prescaler=once(200),
                      count=once(164), timerReset=once(1), placeReset=once(1),
                      deferred=once(0), mapping=once(0), first=once(0), last=once(1))
        return dict(title=title, composer="", writer="", rate=rate, rows=len(values),
                    repeat=repeat, transformations=[], registers=dict(r0=values),
                    sources=[dict(name="two", repeat=0, values=[15, 0])] if timers else [],
                    **{"timer" + timer: effect for timer in timers})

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
    # a set of one has no subtune after its last row: the calls after it
    # count, so the program ends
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
        """The frames from the first key to each subtune after it: twelve
        cues, the first two reached by RIGHT, then the keys, each the
        frames after the one before."""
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
        # the cues repeat: one digit after half a second, and a second one
        # inside it
        alone = typed(rates, 200, 0, (2, DIGIT["1"]))
        assert [cue for _, cue in alone] == [1] and 24 <= alone[0][0] <= 28, (rates, alone)
        pauses.append(alone[0][0])
        pair = typed(rates, 200, 0, (2, DIGIT["1"]), (20, DIGIT["2"]))
        assert [cue for _, cue in pair] == [12] and 20 <= pair[0][0] <= 23, (rates, pair)
    # the cues play once, sixteen rows each: the digit is kept past the
    # start of cue 3, and an arrow drops it
    alone = typed([50], 16, None, (4, DIGIT["1"]))
    assert [cue for _, cue in alone][:2] == [3, 1] and 24 <= alone[1][0] <= 30, alone
    pair = typed([50], 16, None, (4, DIGIT["1"]), (18, DIGIT["2"]))
    assert [cue for _, cue in pair][:2] == [3, 12] and 18 <= pair[1][0] <= 21, pair
    arrow = typed([50], 200, 0, (2, DIGIT["1"]), (5, RIGHT_KEY))
    assert [cue for _, cue in arrow] == [3], arrow

    # a key down as the program starts, and a key typed before it: released
    # as the tune plays, after a report of the mouse with the byte of SPACE in
    # it, or with the SPACE that ends the program, the key is up in TOS, no
    # key clicks, and the click is as it was after the program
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

    # a tune of 101 rows on each display: the second and more its rows last
    # at its rate, the clock that plays them, and the machine after them
    values, needs = [64 + i for i in range(101)], "This tune needs a 50 Hz colour display"
    timed, turned = 0, 0
    for claims, free in (("", "C"), ("AD", "C"), ("C", "D"), ("ABC", "D"), ("CD", None),
                         ("ABCD", None)):
        for rate in (50,) if not free else (50, 60, 88, 56) if claims in ("", "C") else (50, 60):
            for flags in ([], ["-buffered"], ["-pal"], ["-vbl"])[:4 if rate == 50 else 2]:
                prg = written([tune("One", rate, 0, values, claims)], "-r101", *flags)
                for display in Program.DISPLAYS:
                    one = Program(prg, display)
                    before = one.machine
                    at = "%s claimed, %d Hz, %s, %s" % (claims or "none", rate, display, flags)
                    one.run(200)
                    # Timer D's count reads as the live count, so an effect
                    # on that timer leaves it
                    last = -1 if "D" in claims else None
                    assert one.ended and one.machine[:last] == before[:last], at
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
    # a set whose subtunes claim different timers: the frame timer is outside
    # the claims of both, and keeps its rate over a change of subtune
    for flags in ([], ["-buffered"]):
        one = Program(written([tune("First", 50, 0, values, "C"),
                               tune("Second", 50, 0, values, "A")], "-r101", *flags),
                      "monochrome")
        assert one.run(100, lambda: len(one.rows) == 30), flags
        one.keys.append(RIGHT_KEY)
        one.run(200)
        assert one.ended and [value for _, value in one.rows] == values[:30] + values[:71] \
            and 99 <= rows_of(one) <= 102 and one.served["D"] > 200 and not one.served["B"], \
            (flags, rows_of(one), one.served)
    return ("the program: %d row limits over a change of subtune, %d names in the list under 3"
            " composers, a digit's pause of %d to %d frames at 50, 60 and 200 Hz, and a digit"
            " kept where a subtune ends; %d keys down at the start and released; on three displays %d programs at the rate of the tune"
            " and %d that print the display they need; the bar column of %d programs on DTX3 to"
            " DTX6 tables; %d screens of the details of sets of 1 to 99 subtunes" % (
                limits, len(names), min(pauses), max(pauses), released, timed, turned,
                program_bars(), program_details(written)))


def detail_rows(text, wide, rows):
    """The rows a text of the details is wrapped to (BINARIES.md 4.13), each
    its text and its colours, for as many as `rows` counts, None for all,
    and the text left after them. A row is a column short of the screen. It
    ends at the last space that fits, or in a word longer than the row, and
    the rows of a paragraph after its first begin under the text after its
    label."""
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
    """The screens of the program (BINARIES.md 4.9 and 4.13), as TOS writes
    them, against a model of their text: sets of 1 to 99 subtunes on the
    three resolutions, with texts that fit the rows under the list and texts
    of several pages; every page reached by DOWN and left by UP; a subtune
    picked on the list and on a page, and by keys pressed while its pages
    are written; and a memory with room for no page and for two. Each screen
    is in the program's colours, and the palette is TOS's at the end. The
    count of screens compared."""
    screens, words = 0, ("a tune of the set with a note of some length, and one_word_longer_than"
                         "_the_forty_columns_of_a_row to cut").split(" ")

    def tune(title):
        return dict(title=title, composer="", writer="", rate=50, rows=4, repeat=0,
                    transformations=[], registers=dict(r0=[64, 65, 66, 67]), sources=[])

    def text_of(length, seed):
        """A text of the three labels and of a note of `length` words, in
        paragraphs of 23."""
        note = [words[(seed + i) % len(words)] + ("\n\n" if i % 23 == 22 else " ")
                for i in range(length)]
        return ("\1Composer: \1Somebody of the group %d\n\1Length:   \0010:01, 4 rows at 50 Hz,"
                " repeats\n\n%s" % (seed, "".join(note).replace(" \n", "\n"))).strip()

    def detailed(prg, texts):
        """The program with the texts in place of its details."""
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
        """The program's screens: a function of the subtune, 1 up, and of
        the page, 0 the list; the pages of each subtune; and whether the
        details are on pages."""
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
            """The rows of the text and the text left, the last row ended
            with three points where the text goes on past it and `on` is
            false."""
            out, left = detail_rows(text, wide, rows)
            if left and not on and rows:
                before, rest = detail_rows(text, wide, rows - 1)
                # the indent of the row before, which the row cut has too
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
        """One run of the program: the screens compared."""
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
                # keys pressed before the subtune LEFT picks has its pages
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
    """The bar column of a program written with -perf (SPEC.md 1.13), on a
    table of each variant, and the count of programs: a live column is read
    at its slot times N past the row pointer, and a constant one is the
    value after the column map (DTX, SPEC.md 2.4 to 2.7). An effect that
    starts at row 24 of a tune that plays once has a live bar, and one from
    row 0 a constant bar."""
    symbols, count = assemble("YMXR_prg.S")[1], 0
    for variant in (3, 4, 5, 6):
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
            columns, ring = struct.unpack(">H", table[8:10])[0], table[16] << 8 | table[17]
            map_at = 24 if variant < 5 else 26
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
                    ">H", read("bar_at", 2))[0] == column_map[-1] * ring, "%s: bars %s at %s" % (
                        at, bars, read("bar_at", 2).hex())
            else:
                assert column_map[-1] == 0xFF and bars == {read("bar_value", 1)[0]} \
                    and not read("bar_live", 1)[0], "%s: bars %s, the program's %d" % (
                        at, bars, read("bar_value", 1)[0])
            count += 1
    return count


# The tune the program's clock is read on, and the VBLs a run of it lasts:
# past the operating system's boot, a few thousand ticks.
CLOCK_TUNE = os.path.join(ROOT, "ym", "test", "Circus Attractions  2.ym")
CLOCK_VBLS = 1000
PROFILED = re.compile(r"^([0-9a-f]{8}) (.*?)\s[\d.]+% \((\d+), (\d+), ", re.M)


def clock_program(work, rate):
    """The clock's tune at `rate` in CLOCK.PRG, and where the SNDH file
    is in the program file: the stub is its text, and the SNDH file
    follows the stub."""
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


# The program's banner, the version it was assembled for and the address of
# the SNDH file.
BANNER = re.compile(r"YMXR [0-9.]+ at \$([0-9A-F]{8})")


def clock_run(work, vbls, script=None, program="CLOCK.PRG"):
    """What a run of the program writes to the console: the program's
    lines, and the debugger's where a script of its commands is named. Its
    input is empty, so the debugger reads the script alone."""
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
    """The stub's Timer C handler over one run at `rate`, read by Hatari's
    profiler: the ticks, the rows among them, the cycles of the handler's
    instructions, and those of the routine around the play call. The
    profile lists from an address, so a first run reads where the
    program loads; the debugger is entered once, at a VBL past the boot,
    and lists the profile. A listing ends at a page, which is a few lines
    on some hosts, so a listing starts every 16 bytes across the two
    routines, eight instructions at most, and each routine is read to
    its last instruction: the rts of the routine and the rte of the
    handler."""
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
    """performance.md's figures of the program's clock against Hatari's
    profiler (-clock): the same tune at 50 Hz and at 60 Hz, a row every
    third tick and every fourth. Each run measures the handler's cycles
    a tick on average and the routine around the play call's a row, and
    those read within a cycle of the section's. The two runs together
    solve for a tick without a row, which the section reads as one of two
    figures: the rte runs longer on some returns, by the code it returns
    into, and so by the operating system under the program."""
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


# performance.md's two tunes against YMX, and the tune of the raster
# monitor's paragraph on where a row's writes land.
COST_TUNES = ("Synergy Credits", "Turrican - world 4-3")
FIRST_TUNE = "DBA 2"



def cost_program(file, work, name, flags, prg=()):
    """A tune file in COST.PRG, as ym/cost.sh builds it: bin/ymxr-sndh with
    the flags named, then bin/ymxr-prg with the flags of prg. Bit 6 of its
    flags is cleared: the program prints no details (BINARIES.md 4.13), and
    the start frame of the tune is the same for every text."""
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
    """COST.PRG under Hatari for `vbls` VBLs, as ym/cost.sh runs it: what
    the program printed, and the trace of `kinds`."""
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
    """A run of a program of -perf (ym/cost.py) of at least `first` play
    calls: the cycles of each call and of each tick, and the scanlines of
    each bar, in the run's order."""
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
    """The cycles of the SNDH entry around the core's play on a program of
    ymxr-prg -perf, a call on average, read by Hatari's profiler: the
    stub's jsr, the bra.w at 8 of the SNDH file, and sndh_play and
    sndh_workspace to their rts, the core's play apart. ym/cost.py
    subtracts them from the red band, which leaves the core's play from
    its first instruction to its rts. A first run reads where the program
    loads, as clock_profile does."""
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
    while sndh[play:play + 2] == b"\x60\x00":         # bra.w, to the next
        play += 2 + struct.unpack(">h", sndh[play + 2:play + 4])[0]
    stub_code, stub_symbols = assemble("YMXR_prg.S")
    core_code, core_symbols = assemble("YMXR_sndh.S", ["-dYMXR_PERF=1"])
    base = play - core_symbols["sndh_play"]
    assert sndh[play:play + 24] == core_code[core_symbols["sndh_play"]:][:24], \
        "the SNDH file's play entry is another than the -raster core's sndh_play"
    workspace_at = core_symbols["sndh_workspace"]
    assert sndh[base + workspace_at:base + workspace_at + 16] == core_code[workspace_at:][:16], \
        "the SNDH file's sndh_workspace is another than the -raster core's"
    said = re.search(BANNER, clock_run(work, 400, program="COST.PRG"))
    assert said, "the program printed no address"
    at_sndh = int(said.group(1), 16)
    stub = at_sndh - (sndh_at - 28)
    ranges = {"jsr": (stub + stub_symbols["banded"], 48), "bra": (at_sndh + 8, 4),
              "play": (at_sndh + play, 48),
              "workspace": (at_sndh + base + core_symbols["sndh_workspace"], 32)}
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
    workspace = to_rts("workspace")
    return ((cycles[jsr[0]] + cycles[ranges["bra"][0]] + sum(cycles[at] for at in to_rts("play")))
            / float(calls) + sum(cycles[at] for at in workspace) / float(runs[workspace[0]]))


def calls(ym, vbls, first, unit=None):
    """The first `first` play calls of a raster monitor run: the calls the
    run made, and those first calls on average, at the 99th in a hundred
    and at most. An operating system that boots sooner starts the tune
    sooner and fits more calls into the run, so the figures are of the
    first calls and not of the run."""
    work_cycles, _, _ = monitor_run(ym, vbls, first, unit)
    made = len(work_cycles)
    work_cycles = sorted(work_cycles[:first])
    return made, int(sum(work_cycles) / first), work_cycles[int(first * 0.99)], work_cycles[-1]


def first_writes(ym, frames):
    """The cycles from the VBL to the frame procedure's first chip write,
    in each of the first `frames` frames whose call writes: the plain core,
    played from the VBL, its writes told from the ticks' by the player's
    labels."""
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
    """performance.md's figures of a run of a program of -perf against
    Hatari (-cost): the cycles of the SNDH entry around the core's play,
    against those ym/cost.py subtracts and the section reads; the two
    tunes of the section against YMX, each over the run
    the section names, their first calls, as many as the section counts,
    on average, at the 99th in a hundred and at most against the table's
    YMXR rows; Synergy Credits packed at unit 1 over a run of the same
    length against its figure at most; and on DBA 2, the least cycles from
    the VBL to the frame procedure's first chip write, against the raster
    monitor's paragraph. A run reads the table within the bounds the
    section names, since a tick's entry and rte fall inside a call or
    outside it by where the tick lands."""
    text = read_doc()
    vbls, _, counted = numbers(text, "Run", "Hatari")
    # How near a run under another operating system, or another build of
    # Hatari, reads the table, measured under TOS 2.06: a single call within
    # a tick's entry and rte, which fall inside a call or outside it by
    # where the tick lands, and an average within the figure the section
    # names.
    # The longest call can have a tick more or less of each of two timers.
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
    # The least moves by the phase the VBL lands at against the instruction
    # it interrupts: a title one byte longer moved it 2 cycles. It reads
    # within one of the shifter's bus slots, 4 cycles.
    if abs(min(got) - earliest) > 4:
        stale.append("first write on %s lists %d, measured %d" % (FIRST_TUNE, earliest, min(got)))
    read.append("%s's first write at least %d cycles after the VBL over %d frames, %.0f on average"
                % (FIRST_TUNE, min(got), frames, sum(got) / float(frames)))
    assert not stale, "\n".join(stale)
    return "the runs of a program of -perf as performance.md reads them: " + "; ".join(read)


# The real-ST program for the patched displacement read: its source, its
# builder and the README.md whose table -xpatch reads a run against.
XPATCH_DIR = os.path.join(ROOT, "68k", "test", "st")
# The VBLs a run of it plays under Hatari: TOS boots and its desktop starts
# the program, and the program's six cases, at five levels each, and its
# key wait come after that.
XPATCH_VBLS = 8000
XPATCH_CASES = "ZAHEIP"
# A case's line: its letter and level, the counts N, O and X, and the form
# of its store.
XPATCH_LINE = re.compile(r"([ZAHEIP])([0-7]) N=(\d{5}) O=(\d{5}) X=(\d{5}) \S.*")


def xpatch_levels(said):
    """The levels a cell of README.md's table names: 3, 6 and 7, 3 to 7."""
    m = re.fullmatch(r"(\d) to (\d)", said)
    if m:
        return list(range(int(m.group(1)), int(m.group(2)) + 1))
    m = re.fullmatch(r"(\d) and (\d)", said)
    if m:
        return [int(m.group(1)), int(m.group(2))]
    assert re.fullmatch(r"\d", said), "README.md's table names the levels %r" % said
    return [int(said)]


def xpatch_count(said):
    """A count of README.md's table as its least and its most, or None for
    the rest: 0, 50,000, 1 to 99."""
    if said == "the rest":
        return None
    m = re.fullmatch(r"([\d,]+)(?: to ([\d,]+))?", said)
    assert m, "README.md's table counts %r" % said
    least = int(m.group(1).replace(",", ""))
    return least, int((m.group(2) or m.group(1)).replace(",", ""))


def xpatch_table():
    """README.md's iterations of a case, and its counts under Hatari: a
    case and a level to the least and the most of N, O and X, and which of
    the three is the rest, the iterations less the other two."""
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
    """The real-ST program of 68k/test/st under Hatari (-xpatch): built by
    its builder, run twice in one folder cycle-exact on an ST at 8 MHz
    under the TOS image TOS names, and each case's line of the XPATCH.TXT
    it writes read against the table of its README.md. The first run
    creates the file and the second appends its lines to it. The lines of
    a run open with the iterations, the machine and the TOS, and a line of
    each case follows at the level TOS leaves, 3, and at 4 to 7, Z to P;
    the console shows the run's lines, in the same order. README.md quotes
    the first line and a case's line as the program writes them."""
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
    """The tune in an SNDH file in a program under Hatari: the frames the
    trace records, checked against the model, and the ticks counted. code
    and symbols are the SNDH core's, the player's symbols among them; with
    perf the core with the raster monitor in: the switches that chose the
    core here choose the SNDH file's core too."""
    work = tempfile.mkdtemp()
    file, report = convert(ym, work)
    bound = bind(file, work)
    assert bound is not None, "the binder rejected the tune"
    tune = Tune(bound, work)
    # the frames are cut at the VBL, and -vbl below names the VBL as the
    # clock the program plays from (BINARIES.md 4.3): Hatari's ST here
    # refreshes at 50 Hz, the rate the tune plays at
    assert tune.rate == 50, "-hatari requires tunes at 50 Hz, and this one plays at %d" % tune.rate
    defer, lookup = needs(tune.effects)
    defer, lookup = defer or "ymxr_bank1" in symbols, lookup or "ymxr_look" in symbols
    if defer != ("ymxr_bank1" in symbols) or lookup != ("ymxr_look" in symbols):
        # a row defers a start, or maps a value, cuts a source or copies
        # from frame, so the tool writes the core with the deferred start
        # or the lookup in (BINARIES.md 2.1), and the rig assembles it too
        code, symbols = assemble("YMXR_sndh.S", defines=[
            d for d in DEFINES if d not in (DEFER_ON, MAP_ON)]
            + ([DEFER_ON] if defer else []) + ([MAP_ON] if lookup else []))
    sndh = os.path.join(work, "TUNE.SND")
    # These switches select the core in the file; the rig assembled the same
    # core, and the comparison below fails where the two differ. A switch
    # missed here fails there rather than running the plain core. The tool
    # reads a row through the program counter unasked, so a run under
    # -abs passes -abs for the core the rig assembled.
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
    # the longs at 28 and 32, and in a core with the lookup the long at 36,
    # are the file's offsets (BINARIES.md 2.2)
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
    # one macro lays out all four handlers, so the distance between the
    # first two is every handler's length; the monitor's build is longer
    handler = symbols["ymxr_tick1"] - symbols["ymxr_tick0"]
    ticks = [(base + symbols["ymxr_tick%d" % i], base + symbols["ymxr_tick%d" % i] + handler)
             for i in range(4)]
    # a square's handler is beside the four, one an effect, and a
    # one-row source's beside those
    square = symbols["ymxr_sq1"] - symbols["ymxr_sq0"]
    squares = [(base + symbols["ymxr_sq%d" % i], base + symbols["ymxr_sq%d" % i] + square)
               for i in range(4)]
    one = symbols["ymxr_one1"] - symbols["ymxr_one0"]
    ones = [(base + symbols["ymxr_one%d" % i], base + symbols["ymxr_one%d" % i] + one)
            for i in range(4)]
    # and the two handlers of a target that writes several registers, one
    # an effect the same way (68k/player/ticks.S, TICKW)
    two = symbols["ymxr_two1"] - symbols["ymxr_two0"]
    twos = [(base + symbols["ymxr_two%d" % i], base + symbols["ymxr_two%d" % i] + two)
            for i in range(4)]
    three = symbols["ymxr_three1"] - symbols["ymxr_three0"]
    threes = [(base + symbols["ymxr_three%d" % i],
               base + symbols["ymxr_three%d" % i] + three) for i in range(4)]
    # and the two counted shapes, of one column and of several
    # (68k/player/ticks.S, TICKC and TICKW with a counter): a write of a
    # shape this misses is a write of no effect, so its tick is outside the
    # count below and its registers outside the comparison with the model.
    cnt = symbols["ymxr_cnt1"] - symbols["ymxr_cnt0"]
    cnts = [(base + symbols["ymxr_cnt%d" % i], base + symbols["ymxr_cnt%d" % i] + cnt)
            for i in range(4)]
    env = symbols["ymxr_env1"] - symbols["ymxr_env0"]
    envs = [(base + symbols["ymxr_env%d" % i], base + symbols["ymxr_env%d" % i] + env)
            for i in range(4)]
    # and of three columns, which a start and a recut under a cut aim at
    # (68k/player/cut.S)
    cwide = symbols["ymxr_cwide1"] - symbols["ymxr_cwide0"]
    cwides = [(base + symbols["ymxr_cwide%d" % i], base + symbols["ymxr_cwide%d" % i] + cwide)
              for i in range(4)]
    # and in a core with the lookup, each lookup instance of each kind, from
    # its label to its end's (68k/player/lookup_ticks.S)
    looks = [[(base + symbols["ymxr_%s%d" % (kind, i)], base + symbols["ymxr_%s%d_end" % (kind, i)])
              for kind in ("lk", "lc", "lt", "ln", "lb", "lv", "le", "lf", "lg", "lh")
              if "ymxr_%s%d_end" % (kind, i) in symbols]
             for i in range(4)]
    # With the deferred start in, every handler has a copy in bank 1, BANK
    # bytes on, and each effect an installer, which the tick that performs
    # a start runs: its writes are that tick's. The installers follow the
    # banks. In a core with the lookup they come before bank 1, and with
    # the ring as well before the handlers, so the last ends at the first
    # of ymxr_reach, ymxr_bank1 and ymxr_handlers past it.
    bank = bank_of(symbols) if "ymxr_bank1" in symbols else None
    installers = []
    if bank is not None:
        last = min(symbols[name] for name in ("ymxr_reach", "ymxr_bank1", "ymxr_handlers")
                   if symbols[name] > symbols["ymxr_inst3"])
        ends = [symbols["ymxr_inst1"], symbols["ymxr_inst2"], symbols["ymxr_inst3"], last]
        installers = [(base + symbols["ymxr_inst%d" % i], base + ends[i]) for i in range(4)]

    # the register steps of a tune that syncs, the frame's, and each
    # effect's handler of a target of a sync from its head (68k/player/
    # sync.S, handlers.S)
    synced = [(base + symbols["ymxr_sregs"], base + symbols["ymxr_syncfix"])]
    if "ymxr_skregs" in symbols:
        synced.append((base + symbols["ymxr_skregs"], base + symbols["ymxr_treads"]))
    syn = symbols["ymxr_syn1"] - symbols["ymxr_syn0"]
    syns = [(base + symbols["ymxr_syn%d_pads" % i], base + symbols["ymxr_syn%d_pads" % i] + syn)
            for i in range(4)]
    # each effect's handler of copy from frame, in a core with the lookup
    # (68k/player/copy.S)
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

    # the trace as frames: each a list of (kind, reg, value), its length
    # in MFP clocks, when a handler stopped its timer, and when an
    # installer reprogrammed it, by effect
    frames = []
    clock = None
    current = []
    stops = {}
    installed = {}
    start = 0                           # the video cycle the frame's VBL
                                        # exception came at
    last = 0                            # the video cycle of the latest line
    wrapped = False                     # a video frame began in this frame
    frame_cycles = 0
    stamped = []                        # every chip write, with its owner,
                                        # the video cycle of its bus
                                        # access, whether a handler of a
                                        # target of a sync wrote it and
                                        # the video cycle its instruction
                                        # starts at
    stamped_frame = []                  # the frame each write is in
    # The bus access of each chip write and of each write of a timer's
    # control register, in cycles from the trace's first video frame:
    # video_cyc starts again at 0 each video frame, which a stamp more than
    # half a frame below the one before marks.
    stamped_at = []
    controls = []                       # (register, value, cycle)
    wraps, seen = 0, 0

    def since(video_cyc):
        """A write's MFP clocks from the frame's VBL exception. A tick the
        exception waits for, after the next video frame's first cycle,
        counts on from the video frame before."""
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
                # a handler's write, a timer stopping itself on the marker,
                # comes after the frame's ticks; the frame's ticks come before
                reg, value = 0xFF000000 | int(w.group(1), 16), int(w.group(2), 16)
                access = ACCESS.search(line)
                if access and any(reg == t["ctrl"] for t in TIMER):
                    controls.append((reg, value, wraps * VIDEO_FRAME + int(w.group(3))
                                     + int(access.group(1))))
                at = where(pc)
                kind = "mfp_tick" if at in (0, 1, 2, 3) else "mfp"
                if kind == "mfp_tick" and installers \
                        and installers[at][0] <= pc < installers[at][1]:
                    # an installer's write, at the tick that performs a
                    # deferred start: the timer's new rate from that time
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
    # The frame procedure runs early in a VBL: the four effect steps in
    # order, then every chip write of the row. A tick falls between any
    # two of those operations (SPEC.md 4.2.1), and reads the effects
    # stepped before it as the row leaves them and the ones after it as
    # they were, so the model is stepped one effect at a time and the
    # trace says how far the procedure has got.
    # Each step programs one timer, so a write to an effect's control
    # or data register places that step, and the frame's first chip write
    # places all four.
    # Two ticks the trace does not place: one on a row that programs no
    # timer for its effect, before the frame's first chip write, and one
    # inside that effect's step, since the step aims the handler at the
    # new source before it writes the timer. Both are read against the
    # source the effect was running and, on a mismatch, against the source
    # the step writes.
    def replay(events, f):
        """The frame's events against the model. The model is left as the
        frame leaves it."""
        model.begin()
        # the effects as the frame opens, for a frame the trace has no chip
        # write of in a tune that syncs a voice
        before_ticks = None
        if tune.syncs:
            before_ticks = copy.copy(model)
            before_ticks.starts = []
            before_ticks.fx = copy.deepcopy(model.fx)
            before_ticks.fv = list(model.fv)
            before_ticks.chip = list(model.chip)
        # each effect as its step found it, for a tick between the two
        # writes of a stop
        prestep = {}
        stepped = [False, False, False, False]
        writes = []
        want = None
        # the frame values before the frame's register steps
        values = list(model.fv)

        def upto(i):
            """Effects 0 to i stepped, in the order the frame runs them."""
            for j in range(i + 1):
                if not stepped[j]:
                    prestep[j] = copy.deepcopy(model.fx[j])
                    model.step(j)
                    stepped[j] = True

        def owner(reg):
            """The effect whose step wrote a timer register, or None where
            the trace does not say."""
            of = [i for i in OWNS.get(reg, ()) if tune.effects & 1 << i]
            if len(of) == 1:
                return of[0]
            of = [i for i in of if model.sets_select(i)]
            if len(of) == 1:
                return of[0]
            # the register Timers C and D share, written by both effects:
            # the first write is effect 1's, and the writes after it are
            # for either, so they place no source
            return of[0] if of and not stepped[of[0]] else None

        def wrote(at, kind, n):
            """The n writes of one tick of effect `kind`, from event `at`,
            or None where the trace has other events among them. A handler
            writes its registers at the interrupt's level, so no tick of
            another timer falls between two of them."""
            if at + n > len(events):
                return None
            got = []
            for one in events[at:at + n]:
                if one[0] != kind:
                    return None
                got.append((one[1], one[2]))
            return got

        def installs(at, kind):
            """Whether the tick of effect `kind` at event `at` writes its
            timer's data register before the effect's next tick: the
            installer of a deferred start writes the count there, and a
            handler writes the chip and its end of interrupt alone. A tick
            of a timer of a higher priority nests inside the installer, so
            the ticks of other effects are read past."""
            for one in events[at + 1:]:
                if one[0] == kind:
                    return False
                if one[0] == "mfp_install" and one[1] == TIMER[kind]["data"]:
                    return True
            return False

        def latched(at, kind):
            """Whether the tick of effect `kind` at event `at` is between
            the two writes of its step's stop: after the frame's write of
            0 to the timer's select, and before the frame's clear of its
            pending bit."""
            timer = TIMER[kind]
            for one in reversed(events[:at]):
                if one[0] != "mfp":
                    continue
                if one[1] == timer["ier"] + 4 and not one[2] >> timer["bit"] & 1:
                    return False
                if one[1] == timer["ctrl"]:
                    return (one[2] >> timer["shift"]) & 0x0F == 0
            return False

        # A step that leaves the timer's registers alone, a recut or a remap,
        # has no place in the trace among the ticks, and the replay steps it
        # at the first tick that disagrees. Where that tick is later than the
        # step, as on a recut to a cut that has the rows of the cut before it
        # for a while, the replay goes back to a tick of the effect before,
        # the latest first, steps it there and reads the events on from it:
        # a snapshot before each tick of an effect not yet stepped.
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
                # a write of a sync at a start is its step's, made in the
                # step before the effects after it (SPEC.md 4.3 step 7): the
                # steps up to the one whose sync it is, and the frame's
                # writes after the four
                while len(writes) >= len(model.started_writes()) and not all(stepped):
                    upto(stepped.index(False))
                if want is None and len(writes) >= len(model.started_writes()):
                    started = model.started_writes()
                    want = model.writes()
                    model.apply(started + want)  # the chip the frame's syncs leave
                    want = started + want
                writes.append((reg, value))
            elif kind in (0, 1, 2, 3):
                if not stepped[kind] and not model.fx[kind]["running"]:
                    # no source ran before the step, so the tick is after it
                    upto(kind)
                if not stepped[kind] and installs(at, kind):
                    # the tick runs the installer of a start the step armed
                    # (SPEC.md 4.8), so it is after the step: a frame that
                    # arms a start writes neither the chip nor the timer
                    upto(kind)
                if not stepped[kind]:
                    marks.append((at, kind, snapshot()))
                fx = model.fx[kind]
                if stepped[kind] and prestep.get(kind, {}).get("running") \
                        and (not fx["running"] or latched(at, kind)):
                    # a tick latched before the step's stop runs between its
                    # two writes, the timer's stop and its pending bit's
                    # clear, and reads the source the step stopped (SPEC.md
                    # 2.3.3, 4.2.1), at a stop and at a timer's reset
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
                chip = list(model.chip)    # a sync orders its writes by it
                w, then = model.tick(kind)
                got = wrote(at, kind, len(w))
                if not stepped[kind] and (got is None or masked(got) != masked(w)):
                    model.fx[kind] = before    # the tick came after the effect step
                    model.chip = list(chip)
                    tried.add(at)
                    upto(kind)
                    assert model.fx[kind]["running"], \
                        "frame %d: a tick of effect %d with no source running" % (f, kind)
                    w, then = model.tick(kind)
                    got = wrote(at, kind, len(w))
                if model.copying(kind) and (got is None or masked(got) != masked(w)):
                    # copy from frame reads the frame values the register steps
                    # have stored by the tick: the row's, in the order of the
                    # steps, up to one of them, which a row the frame writes
                    # no register of leaves out of the trace (SPEC.md 4.4)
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
            # a frame the trace has no chip write of has no place among its
            # ticks, and its step 4 may come before them: the syncs it
            # leaves to an effect are those of the effects before the ticks
            # (SPEC.md 4.4.1)
            for j in range(4):
                before_ticks.step(j)
            if not before_ticks.started_writes() + before_ticks.writes():
                want = []
        assert masked(writes) == masked(want), "frame %d writes %s, not %s" % (f, writes, want)

    row_lengths = []
    synced_at = []                      # the voices each frame syncs
    started_at = []                     # each frame's syncs at a start, as
                                        # (effect, voice)
    # each frame's frame values before it, and the row made current at a
    # target of a sync (Model.point), which each tick is read against below
    rows_made = []
    for f, (events, clocks, stops, installed) in enumerate(frames[first:first + STUB_FRAMES]):
        if model.row == tune.R:
            # past the last row of a tune that plays once the call reports the
            # end and leaves every register as it is (SPEC.md 4.6), and the
            # model has no row to read
            assert not [one for one in events if one[0] == "frame"], \
                "frame %d: the call after the last row writes %s" % (f, events)
            break
        was = list(counted)
        fv_before = list(model.fv)
        replay(events, f)
        # the voices the frame syncs at step 4, and those its steps sync
        # at a start (SPEC.md 4.3 step 7)
        synced_at.append(set(getattr(model, "synced_now", []))
                         | {v for _, v, _ in model.starts})
        started_at.append([(i, v) for i, v, _ in model.starts])
        rows_made.append((fv_before, dict(model.point), list(model.point_fv),
                           dict(model.started)))
        # each voice's sync length less 1 in the row (SPEC.md 1.12.2)
        row_lengths.append([model.length_of(model.playing, v) for v in range(3)])
        played += 1
        timers.apply([(reg, value) for kind, reg, value in events if kind == "mfp"])
        for i in range(4):
            # the ticks replay read, since a tick of a target of several
            # registers is several writes of the trace
            got = counted[i] - was[i]
            # a timer its handler stopped ticks only until that write, and
            # one an installer reprogrammed at its rate before the write
            # and at the new one after it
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
    # The count fixes the rates, not the phase: a timer stopped or restarted
    # inside a frame is counted for the frame whole, so five in a hundred
    # are allowed, where a wrong prescaler would be off by half or more.
    # Every tick's value is checked against its row above. YMXR_TICKS=1 prints the
    # frames where the two part. The monitor's build costs time, a mark at
    # each end of a handler and the bar burnt in the call, so a real MFP
    # drops ticks of a fast timer: with perf the count stays under the
    # rates, not to them.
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
    # Each sync, at a frame or at a tick, the five writes of SPEC.md 1.12.3
    # in a row, one owner's: 2 to the fine register, 0 to the coarse one
    # less than a step later, 15 to the coarse one 2n steps after the
    # first, the fine value and the coarse value, each less than a step
    # after the write before, a step of the tone generator 32 cycles of the
    # ST's CPU, which Hatari counts at the CPU's clock; each write is timed
    # at its bus access (ACCESS). n is the voice's sync length in the frame's
    # row at a frame; at a tick it is the row's or the row before's, and
    # once one tick of an effect in a frame has the row's, every later one
    # has (5.1): the unicorn run reads which tick has which off the
    # handler's first byte. A sync is the frame's where the model's frame
    # syncs the voice, and a tick's where a handler of a target of a sync
    # writes it. A sync with a gap across the end of line 310's late stamps
    # (LATE_LINE) is counted apart, that gap read for the count alone, and
    # every other gap read.
    waits = []
    apart = []                          # each sync with a gap across it:
                                        # (frame, owner, voice, gaps, which)
    rows_of_ticks = set()               # (frame, effect) of a tick at the row's length
    tick_syncs = []                     # each tick's sync: (frame, effect, voice,
                                        # steps, fine, coarse)

    def gap(a, b):
        # a gap across the start of a video frame, where the trace's video
        # cycles start again at 0
        return b - a if b >= a else b - a + VIDEO_FRAME
    past = 0                            # the write after the last sync read
    starts_timed = []                   # each sync at a start: (frame, effect,
                                        # the cycle of write 1)
    tick_times = {}                     # each tick's write 1, by effect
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
        # write 3's time from write 1 crosses where either gap to it does
        across[1] = across[0] or across[1]
        good = steps(spans)
        if any(across):
            apart.append((f, owner, v, spans, across))
        assert all(good[j] or across[j] for j in range(4)), \
            "frame %d: a sync of voice %s by %s has gaps of %s cycles, not under 32," \
            " 64n from write 1 to write 3, under 32 and under 32" % (
                f, "ABC"[v], owner, spans)
        if not good[1]:
            # the first two gaps crossed and are off: the sync length is unread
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
    # Each sync at a start against the write that starts its timer and the
    # ticks after it (SPEC.md 4.3 step 7): the cycles from that write's bus
    # access to write 1's, and the stretch from write 1 to the first tick's
    # write 1 less a period, so 0 where the sync is timed as a tick's at
    # the start of the period. A period is the median of the stretches
    # between the next PERIODS ticks, each of which a tick's latency moves.
    timed = []
    for f, i, at in starts_timed:
        timer = TIMER[i]
        control = [c for reg, value, c in controls if reg == timer["ctrl"] and c < at
                   and (value >> timer["shift"]) & 0x0F]
        after = [c for c in tick_times.get(i, []) if c > at][:PERIODS + 1]
        if control and len(after) == PERIODS + 1:
            period = sorted(b - a for a, b in zip(after, after[1:]))[PERIODS // 2]
            timed.append((f, i, at - control[-1], after[0] - at - period))
    # The player times write 1 SSTART_CYCLES after the select's write
    # (68k/player/sync.S), and the first tick follows it by a period and
    # the latency of its interrupt less that of a tick at the start of the
    # period, which a tick of another timer or the frame's syncs at level 7
    # lengthen: the median within 5 steps either way.
    wait = equate("SSTART_CYCLES", symbols) if "SSTART_CYCLES" in symbols else None
    for f, i, offset, _ in timed:
        assert offset == wait, "frame %d: write 1 of effect %d's sync at a start is %d" \
            " cycles after the timer's start, not %d" % (f, i, offset, wait)
    if timed:
        middle = sorted(one[3] for one in timed)[len(timed) // 2]
        assert abs(middle) <= 5 * 32, "the first tick after a sync at a start is a median" \
            " of %d cycles from a period after it" % middle
    return played, sum(counted), waits, apart, timed


# The ticks after a sync at a start, the stretches between which measure
# its period.
PERIODS = 7


def one_state(tick_syncs, rows_made):
    """Each tick of a target of a sync against one side of the row made
    current at the targets of a sync (SPEC.md 4.4.1, 5.1): a tick before
    it syncs at the length the row before left and, copying from frame,
    to the frame values before the row; a tick after it at the length the
    row sets and to the frame values after the row. The first tick after
    a start or after the row is made current has its first tick's length,
    and every tick after it the length of the next ticks. tick_syncs is
    each tick's sync in the trace's order, (frame, effect, voice, steps,
    fine, coarse); rows_made each frame's frame values before it and the
    model's records of its row (Model.point). The trace has no write of
    the operation, so the check reads it at each place among the frame's
    ticks: it keeps each place the ticks agree with, and fails a tick that
    agrees with none."""
    def frozen(state):
        return tuple(sorted(state.items()))

    def current(state, begun, started, point):
        # the starts of the frame first, then the row made current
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
    # the record of the row the frame before made current, whose copy from
    # frame is the source a tick before the frame's start of its effect runs
    earlier = {}
    for f, (before, point, after, started) in enumerate(rows_made):
        # (made current, the effects started, each effect's sync length
        # less 1 at its next tick and at the ticks after it)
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
                    # the tick after the effect's start at the frame
                    ways.add((False, begun | {i},
                              frozen({**state, i: (started[i], started[i])})))
                ways.add((True, frozenset(started),
                          frozen(current(state, begun, started, point))))
            kept, seen = set(), []
            for made, begun, state in ways:
                state = dict(state)
                if i not in state:
                    # an effect the frame starts on a target of a sync,
                    # and no start on one before: its tick is after the start
                    if i not in started:
                        kept.add((made, begun, frozen(state)))
                    continue
                first, rowl = state[i]
                ran = point if made or i in begun or i not in started else earlier
                copying = ran.get(i, (0, 0, 0, False))[3]
                values = after if made else before
                # the coarse register's four bits (SPEC.md 4.4)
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
        # the row made current after the frame's last tick
        carried = {frozen(dict(state) if made else current(dict(state), begun, started, point))
                   for made, begun, state in live}
        earlier = point


# The vector the 68000 runs where an interrupt acknowledge finds no
# vector on the bus: exception 24, the spurious interrupt.
SPURIOUS = 0x60


# The head of an effect: a bra.w over its columns where a tune does not run
# it, and the read's opcode where it does (68k/player/effect.S, the EFFECT
# macro): move.b d16(a1),d1 where the target column is live, and move.b
# #v,d1 where it is constant (DTX, SPEC.md 2.4). Init writes one or the
# other, so a set where one subtune runs an effect and the next does not
# reads the head back as the branch it began as.
HEAD_BRANCH = 0x6000
HEAD_READ = (0x1229, 0x123C)


def heads(m, symbols):
    """The four effect heads as init left them."""
    return [int.from_bytes(bytes(m.mu.mem_read(
        CODE + symbols["ymxr_tick%d_over" % i], 2)), "big") for i in range(4)]


def want_heads(effects):
    return [HEAD_READ if effects & (1 << i) else (HEAD_BRANCH,) for i in range(4)]


def heads_are(got, effects):
    """Whether each head is the one init writes for these effects."""
    return all(one in want for one, want in zip(got, want_heads(effects)))


# Mapping-column sites per effect (EFFECT in 68k/player/effect.S): the
# head's or, then the start and remap reads. Live columns use a displacement
# from a1; constants use immediates. Versions 7 to 9 patch all three to
# constant 0 (ymxr_col).
MAP_SITES = (("q", (0x8229, 0x0001)), ("c", (0x1229, 0x123C)), ("m", (0x1229, 0x123C)))


def mapping_sites(m, symbols):
    """Each effect's three patched mapping sites, opcode and operand, in
    effect order. Return an empty list without lookup support.
    """
    if "ymxr_look" not in symbols:
        return []
    return [[(m.word(CODE + symbols["%s_%d" % (site, 30 + i)]),
              m.word(CODE + symbols["%s_%d" % (site, 30 + i)] + 2))
             for site, _ in MAP_SITES] for i in range(4)]


def sites_are(got, version, effects):
    """Whether each site matches the table version: a live-column read or a
    constant operand in version 10, and in version 11 where the tune maps a
    value, bit 5 of its effects byte; in version 11 where it maps none, the
    head's or reads the cut column at 30 + i, live or constant, and the
    start's and the remap's reads are the constant 0; and every site is the
    constant 0 in a table of thirty columns (68k/player/init.S, ymxr_col
    and ymxr_xcol).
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


# The kit's tune that defers a start, which opens a set and an SNDH file
# of a run with -defer (opening).
DEFERRING = os.path.join(ROOT, "doc", "conformance", "tunes", "deferred.ymxr")


def opening(defines):
    """Prepend a fixture requiring each enabled deferred/lookup capability,
    so automatic SNDH core selection matches this run's switches
    (BINARIES.md 2.1).
    """
    out = []
    if DEFER_ON in defines:
        out.append(DEFERRING)
    if MAP_ON in defines:
        out.append(mapped_tunes()[0][1])
    return out


def asked(defines):
    """The bits of the flags word (BINARIES.md 2.3) the run's switches set:
    0 the raster monitor, 1 the lean tick, 2 the row read through the
    program counter, 6 callbacks, 7 the ring."""
    return ((1 if "-dYMXR_PERF=1" in defines else 0)
            | (2 if "-dYMXR_AEOI=1" in defines else 0)
            | (0 if "-dYMXR_PCREL=0" in defines else 4)
            | (64 if CB_ON in defines else 0)
            | (128 if BUF_ON in defines else 0))


def flagged(flags):
    """The defines of the core whose flags word reads `flags` (BINARIES.md
    2.3), as main assembles the player with them."""
    return ((["-dYMXR_PERF=1"] if flags & 1 else [])
            + ([] if flags & 4 else ["-dYMXR_PCREL=0"])
            + (["-dYMXR_NEST=0", "-dYMXR_AEOI=1"] if flags & 2 else [])
            + ([DEFER_ON] if flags & 8 else []) + ([MAP_ON] if flags & 16 else [])
            + ([CB_ON] if flags & 64 else []) + ([BUF_ON] if flags & 128 else []))


def pieces_of(name):
    """The table of a core's pieces, masks, zeros, twins, aligns and fields,
    as the build cut it beside the core in go/binaries/data (doc/LINKER.md,
    The library): (name, first byte, byte past the last) a piece, (offset,
    prefix) a mask and a zero, (copy, first) a twin, (gap, base, anchor, add, word)
    an align, word -1 where add is a constant, and (offset, width, {piece:
    c}) a field. A field's word first..last+c is the run of pieces from
    first to last in the table's order, each with c."""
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


def link(core, table, blocks_out):
    """The core linked with every piece of the blocks named left out, each
    gap kept at the length its align sets, every field moved by -c times
    the bytes each piece it refers across loses, each mask written with the
    blocks kept, and 0 in each table of a zero line for a handler left out
    (doc/LINKER.md, The link): the rig's link, which the tool's is read
    against. Returns the bytes and the bytes each piece loses."""
    pieces, masks, zeros, twins, aligns, fields = table
    lost = {name: to - at for name, at, to in pieces
            if name.rsplit("_", 1)[0] in blocks_out}
    where = {name: (at, to) for name, at, to in pieces}

    def free(references, offset):
        while offset in references.values():
            offset = (offset + 2) & 255
        return offset

    def gaps(lost, references, pick):
        # each gap's length on its effect's reference; where pick, an
        # effect's reference on the first gap the link keeps of it: the one
        # that gap is 0 bytes for, or 2 bytes on where another's is there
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
    # the gaps on the references as carried and on the references picked:
    # the link keeps the shorter, and the carried on a tie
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
            # the word at 26, where the handlers begin, is an offset from
            # the core's first byte and unsigned (BINARIES.md 2.2), past
            # 32,767 in a buffered core with the lookup; every other field
            # is a signed displacement, and one out of its range is an error
            form = ">b" if width == 1 else ">H" if at == 26 else ">h"
            moved[at:at + width] = struct.pack(form, struct.unpack(form, core[at:at + width])[0] - by)
    kept = set(one[0].rsplit("_", 1)[0] for one in pieces) - set(blocks_out)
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


# An SNDH file ymxr-sndh links (linked_file): its bytes from the core's
# first, the core's flags and name and the blocks left out, the core
# assembled and its symbols, its table (pieces_of), the bytes of the core
# linked and the bytes each piece loses.
LinkedFile = collections.namedtuple(
    "LinkedFile", "body flags name blocks_out core symbols table linked lost")


def linked_file(ym, defines):
    """The SNDH file ymxr-sndh links for one tune, or for the set of the
    tune files a list names, which ymxr-multi joins in its order, a
    LinkedFile. The rig links the assembled core with the blocks the tool
    reports left out and requires the same bytes, its patched longs aside
    (doc/LINKER.md, The check)."""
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
    ours, lost = link(core_code, table, blocks_out)
    assert len(ours) == int(said.group(2)), "the rig links %d bytes, and the tool %s" % (
        len(ours), said.group(2))
    # the longs at 28 and 32, and in a core with the lookup the long at
    # 36, are the file's offsets (BINARIES.md 2.2)
    patched = 40 if "map" in name else 36
    assert body[:28] == ours[:28] and body[patched:len(ours)] == ours[patched:], \
        "the core ymxr-sndh linked is not the rig's link of %s, its patched longs aside" % name
    return LinkedFile(body, flags, name, blocks_out, core_code, core_symbols, table, ours, lost)


def moved_labels(symbols, first, made):
    """The symbols of the player whose first byte is byte `first` of the
    core, as the link of the LinkedFile made moved them, less the labels
    of the pieces left out."""
    table, lost = made.table, made.lost
    # the pieces of the blocks left out; a gap kept is kept at 0 bytes too
    out = [(name, a, to) for name, a, to in table[0]
           if name.rsplit("_", 1)[0] in made.blocks_out]
    moved = Symbols()
    for sym, value in symbols.items():
        if sym not in symbols.text:
            moved[sym] = value
            continue
        # a label inside a piece left out goes with it; one of BETWEEN
        # keeps its distance from the piece's first byte, counted from the
        # byte the link keeps there, as a field for it does (doc/LINKER.md)
        if sym not in BETWEEN and any(a <= first + value < to for _, a, to in out):
            continue
        # a label of the player moves by the pieces of the player before it
        moved[sym] = value - sum(lost.get(name, 0) for name, a, to in table[0]
                                 if a >= first and to <= first + value)
    moved.text = frozenset(sym for sym in symbols.text if sym in moved)
    return moved


def linked_player(ym, defines):
    """The player ymxr-sndh links for one tune, or for the set of the tune
    files a list names, cut out of the SNDH file it writes (linked_file),
    and its symbols as the link moved them; the line the run prints of it;
    and the core's name and the blocks left out. The player in the core is
    required to be the player assembled alone."""
    made = linked_file(ym, defines)
    name, table, lost, ours = made.name, made.table, made.lost, made.linked
    code, symbols = build(flagged(made.flags))
    first = made.symbols["YMXR_init"] - symbols["YMXR_init"]
    assert made.core[first:] == code, "the player in %s is not the player assembled" % name
    moved = moved_labels(symbols, first, made)
    # the player's first byte in the linked core, past the wrapper's pieces
    # left out: each effect's claim and put-back of its timer
    start = first - sum(lost.get(name, 0) for name, _, to in table[0] if to <= first)
    # each effect's reference, which the link picks, out of ymxr_refat
    if "ymxr_refat" in moved:
        for e in range(4):
            at = moved["ymxr_refat"] + 2 * e
            moved["ymxr_ref%d" % e] = moved["ymxr_ref"] + struct.unpack(
                ">H", ours[start + at:start + at + 2])[0]
    return ours[start:], moved, "%s linked, %d bytes of %d, %s left out" % (
        name, len(ours), len(made.core), ", ".join(made.blocks_out) or "no block"), \
        (name, set(made.blocks_out) - {""})


# The labels of the code between pieces, at a piece's first byte, which
# name the first byte the link keeps there (doc/LINKER.md): the frame's,
# before effect 0's frame code; the handlers', which the reach is measured
# from; the first general handler's, which the second bank is measured
# from; the second bank's, before its first handler; and the lookup
# instances', which marks a core with the lookup in.
BETWEEN = ("ymxr_frame", "ymxr_handlers", "ymxr_tick0", "ymxr_bank1", "ymxr_look")


def played_on(at, code, symbols):
    """The player a tune file plays on: under -linked, the one ymxr-sndh
    links for it (doc/LINKER.md), and the player assembled
    otherwise."""
    if LINKED:
        linked = linked_player(at, DEFINES)
        return linked[0], linked[1]
    return code, symbols


# The checks before the tunes that play their tunes through played_on, so
# a run under -linked plays them on linked players.
LINKABLE = ("deferred", "mapped", "cutting", "copying")

# The tunes of -generated: tune N is drawn from a generator seeded with N,
# so tune I of a run from seed S is tune S + I, and -generated1 -seedN
# plays tune N alone. A run draws GENERATED_TUNES tunes where no count
# follows the flag, from seed GENERATED_SEED where -seed is absent.
GENERATED_TUNES = 20
GENERATED_SEED = 0

# The lanes of a generated tune, a lane the targets one timer runs on:
# the targets, the most of each value of a source's row (YMXS, SPEC.md
# 2.1), and the keys of a transformation of the last value and the most
# of its entries (3.6). The targets of a lane read one width and their
# sources are of one form (SPEC.md 2.1, rules 2(d) and 2(f)), so each
# source of a lane runs on each target of it through each transformation
# of it. A source of `keys` is one column with a key of 128 or more, and
# every start maps it through 256 entries, so the writer writes it
# counted (SPEC.md 3.1.6).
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

# The lanes whose sources the generator writes in the other form of
# SPEC.md 3.1.6 at times: counted where the writer marks them, and on
# setEnvelope marked, the form of 2.1.4, its high byte 0 to 127.
REFORMED = ("tone", "noise", "voice", "buzzer")

# The most ticks a second of a generated start or retune, but for a
# divisor of 4, which counts its ten slowest counts and 0 alone, 2,497
# ticks a second at most.
GENERATED_RATE = 1000

# The key of copy from frame among a generated tune's sources, and the
# share of subtunes that copy from frame at times.
COPY_KEY = ("copy from frame", 0)
COPYING = 0.4


class Draws(random.Random):
    """random.Random with each draw made of random() alone, so a seed
    draws one sequence in every version of Python 3: random() and the
    seeding of a whole number are fixed, and choice, randrange and sample
    have changed between versions."""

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
    """The frames a source of `rows` rows that plays once runs for from
    its start at divisor `by` and count `count`, as YMXS's check reckons
    them (YMXS, SPEC.md 6.4)."""
    return (rows * by * (count or 256) * rate + 153600 + 2457599) // 2457600


def drawn_rate(rng):
    """A divisor and a count of GENERATED_RATE ticks a second or fewer, or
    of a divisor of 4, drawn once in thirteen."""
    by = rng.choice((4, 10, 10, 16, 16, 50, 50, 64, 64, 100, 100, 200, 200))
    least = min(-(-MFP_CLOCK // (GENERATED_RATE * by)), 246)
    return by, rng.choice([0] + list(range(least, 256)))


def drawn_source(rng, lane, name, marked):
    """A source of a lane: on the lanes of one marked column a square, a
    source of one row or rows of another shape, and on the others 1 to 6
    rows, repeating to a row or playing once. With marked, the high byte
    of each row of a source of setEnvelope is 0 to 127."""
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
    return name, [row[0] if len(row) == 1 else row for row in rows], repeat


def generated_tune(rng, title, maps, defers, letters, cuts=None, copies=None):
    """A tune of the generator on the timers `letters` names: (its
    structure, the edits of its rows, the forms of its sources), for
    effects_tune, edited and reformed. With maps its starts and remaps
    map through transformations at times, and with defers its starts are
    deferred at times. With cuts, a separate generator, a start runs
    under a cut and a row recuts at times (SPEC.md 1.11): a start at the
    frame of a source that repeats, its cut in the rows of the source,
    and a recut where the effect runs a source that repeats with no start
    pending, its cut in the rows of every source of the lane; a timer
    under a cut defers no start. The draws of cuts come from that
    generator alone, so a tune drawn without it is the tune drawn before
    cuts. With copies, a third generator, a subtune copies from frame at
    times: a start is of copy from frame at times, under cut 0 (rule 2(j)),
    through the lane's transformations as any source of the lane; the rows
    set each register of its
    target at times while it runs, and the start row sets one no row
    before it sets, so a deferred start of copy from frame on a running
    timer comes after a row that sets each (YMXS, SPEC.md rules 1(e) and
    7). A subtune drawn without copy from frame reads one draw of that
    generator, so it is the tune drawn before copy from frame.

    R rows, 8 to 24, at 50 Hz, R and the repeat row multiples of 4, so the
    writer pads no table (tools.md 4.4) and an edit of row N lands on row
    N; or a tune that plays once. Each timer on a lane whose registers no
    other timer of the tune writes, so the tune follows rules 1 and 2 with
    each register column unset but R7's at row 0 and a few of the
    registers no lane writes; each register is the target of a lane of
    one register, so a timer finds a lane while a register is free for
    each timer after it. A timer's first start is in the first half of
    the rows, and each row after it performs an operation on the timer at
    times: a start of any source of the lane, at its frame or deferred, on
    a timer idle or running, at times at the running rate with both
    resets clear, and then at times with the kept target and mapping, so
    the row sets the source column alone (SPEC.md 1.8.4); a retune and a
    remap through the lane's transformations or to the identity, where
    the check of YMXS reads the effect running; and a stop, where the
    check's model has an effect (YMXS, SPEC.md 6.3 and 6.4). The repeat
    row starts or stops every timer, so the wrap resumes from a setting it
    defines (rule 1(d)). A retune and a remap come where the effect runs
    on the player and in the check alike: on a source that repeats, or
    with a deferred start of one pending. A source that plays once can end
    on the player before the row the check reckons it ends at (SPEC.md
    6.4), and a retune there starts a timer with no source.

    A row sets the target column alone at times, an edit of the tune
    file, to any target: the kept target, which the timer's next start
    sets again, so the start runs as the structure reads (SPEC.md 1.8.2,
    rule 2(c)). A source of REFORMED is counted at times, and a source of
    setEnvelope marked on a lane that marks them all."""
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
            # a register free for each timer after this one
            while kept and 14 - len(claimed | writes(kept)) < after:
                kept = kept[:-1]
            if kept:
                claimed |= writes(kept)
                lanes[letter] = (lane, kept)
                break
        assert letter in lanes, "%s: Timer %s finds no lane" % (title, letter)
    # the timers that start copy from frame at times, whose recuts are in
    # its one row and whose remaps map its values, since a recut and a remap
    # are read against every source their timer starts: on a lane of keys
    # every start maps a key of 128 or more, which a remap to mapping 0
    # leaves out of its register, so such a timer starts none
    copying = {letter for letter in sorted(lanes)
               if copies and lanes[letter][0] != "keys" and copies.random() < 0.6}
    pools, tables, marked, counted = {}, {}, {}, {}
    for lane in sorted({lane for lane, _ in lanes.values()}):
        marked[lane] = lane == "envelope" and rng.random() < 0.5
        pools[lane] = [drawn_source(rng, lane, "%s %d" % (lane, k), marked[lane])
                       for k in range(rng.randint(1, 3))]
        # the form of each source: counted where the writer writes it so,
        # and a source of the reformed lanes counted at times (SPEC.md
        # 3.1.6)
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
        # 0, the identity, or a transformation of the lane
        if lane not in tables or (lane != "keys" and rng.random() < 0.35):
            return 0
        return (lane, rng.randrange(len(tables[lane])))

    def source_of(key):
        if key == COPY_KEY:
            # one row repeating to row 0 (YMXS, SPEC.md 3.8.2)
            return "copy from frame", [0], 0
        return pools[key[0]][key[1]]

    def run_of(start, n):
        # the effect of the check's model: its source, its target, its rate
        # and the row its source has run out from
        _, values, rr = source_of(start["source"])
        return dict(source=start["source"], target=start["target"], by=start["by"],
                    count=start["count"],
                    until=float("inf") if rr is not None
                    else n + reckoned(len(values), start["by"], start["count"]))
    # each timer in the check's model, and in the writer's reading: the
    # kept rate, whether the timer counts at it, the kept target and the
    # kept mapping (SPEC.md rules 2(c), 2(g) and 4(e))
    state = {letter: dict(effect=None, pending=None, started=False, rate=None,
                          counting=False, target=None, mapping=0, cut=False)
             for letter in lanes}
    # the first row that sets each register, and the values the rows set on
    # the registers copy from frame runs on, by register and row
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
                    # the running rate again, both resets clear, and at
                    # times the kept target and mapping as well
                    one.update(by=s["rate"][0], count=s["rate"][1], tr=0, pr=0, deferred=0)
                    if rng.random() < 0.5:
                        one.update(target=s["target"], mapping=s["mapping"])
                if cuts and one["deferred"] and s["cut"] and runs:
                    one["deferred"] = 0         # a timer under a cut defers none
                if one["source"] == COPY_KEY and one["deferred"] and runs and any(
                        first_set.get(register, n) >= n for register in writes([one["target"]])):
                    one["deferred"] = 0         # rule 7, at the frame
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
                # a recut, in the rows of every source of the lane, and of
                # copy from frame on a timer that starts it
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
                # the registers copy from frame runs on at step 4, each set at
                # times and where no row before sets it (rules 1(e) and 7)
                for register in sorted(writes([running["target"]])):
                    if register not in first_set or copies.random() < 0.35:
                        # the key of a transformation of 128 entries on a
                        # lane of marked setEnvelope sources, 0 to 127
                        high = 63 if register == 7 else 127 if register == 12 and marked[lane] \
                            else FITS[register]
                        copied.setdefault(register, {})[n] = copies.randint(0, high)
                        first_set.setdefault(register, n)
    # the sources in first-start order and the transformations in order of
    # first use (YMXS, SPEC.md 1.9), as the structure lists them (json.md
    # 3.4, 3.8)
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
    # each row that sets the target column alone, and the next start of
    # its timer, which sets it again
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
    """Tune `number` of the generator, drawn from a generator seeded with
    the number alone: a tune, or a set of two or three subtunes, each
    drawn to map a value or not and to defer a start or not. Each is (its
    title, its structure, the edits of its rows, the forms of its
    sources)."""
    rng = Draws(number)
    count = 1 if rng.random() < 0.7 else rng.randint(2, 3)
    drawn = [(rng.random() < 0.6, rng.random() < 0.5, set(rng.sample("ABCD", rng.randint(1, 4))))
             for _ in range(count)]
    titles = (["generated %d" % number] if count == 1
              else ["generated %d.%d" % (number, k + 1) for k in range(count)])
    # the draws of cuts and of copy from frame, two generators a subtune,
    # apart from the song's
    return [(title,) + generated_tune(rng, title, maps, defers, letters,
                                      Draws(2 ** 32 + 4 * number + k),
                                      Draws(2 ** 33 + 4 * number + k))
            for k, (title, (maps, defers, letters)) in enumerate(zip(titles, drawn))]


# The operations of the issue's list (#341), by the names the coverage
# line of -generated prints them under, and the shapes of the sources a
# start runs, by the names of their handler kinds (doc/LINKER.md, Blocks).
KINDS = ("starts at the frame on an idle timer", "starts at the frame on a running timer",
         "deferred starts on an idle timer", "deferred starts on a running timer",
         "starts that set the source column alone", "starts at the running rate",
         "retunes", "stops", "remaps between transformations", "remaps to the identity",
         "remaps from the identity", "rows that set the target column alone",
         "tunes that repeat to a row", "tunes that play once", "sets of several subtunes",
         "starts under a cut", "recuts", "starts of copy from frame",
         "starts of copy from frame through a transformation",
         "rows that set a register copy from frame runs on")
SHAPES = ("square", "one", "general", "counted", "two", "three", "envelope", "countedthree",
          "copy")


def source_shape(tune, s):
    """The shape of source s: a square, a source of one row and the
    general handler's of one marked column, a counted source of one
    column, a marked source of two or three columns, and a counted source
    of several columns, the envelope's (doc/LINKER.md, Blocks); and copy
    from frame, whose handler is its target's (68k/player/copy.S)."""
    if s == tune.copy:
        return "copy"
    _, R, RR, columns = tune.sources[s]
    if tune.counted[s]:
        return ("counted", "envelope", "countedthree")[len(columns) - 1]
    if len(columns) > 1:
        return "two" if len(columns) == 2 else "three"
    return "square" if (R, RR) == (2, 0) else "one" if (R, RR) == (1, 0) else "general"


def row_kinds(model):
    """The operations of the row the model plays next, read with each
    effect's state before it: a name of KINDS an operation, and for each
    start ("shape", the shape), ("effect", i), ("pair", i, the shape) and
    ("target", the target). A start at the running rate is one on a
    running timer whose row leaves the control and count columns unset;
    a row sets the source column alone where it leaves the target, the
    control, the count and the mapping columns unset as well."""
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
    """The coverage line of a run of -generated: the count of each name of
    KINDS, the shapes of SHAPES started, the effects started, the pairs of
    a shape and an effect, and the targets started, 0 to 24."""
    pairs = sum(1 for key in kinds if key[0] == "pair")
    return ("coverage: %s; starts of %d shapes of %d, on %d effects of 4, %d pairs of a shape"
            " and an effect of %d, of %d targets of 25" % (
                ", ".join("%d %s" % (kinds[name], name) for name in KINDS),
                sum(1 for shape in SHAPES if kinds[("shape", shape)]), len(SHAPES),
                sum(1 for i in range(4) if kinds[("effect", i)]), pairs, 4 * len(SHAPES),
                sum(1 for target in range(25) if kinds[("target", target)])))


def generated_files(song, work):
    """The tune files of a song of the generator, written under work: each
    structure through ymxs-to-ymxr, its rows edited and its sources
    reformed after."""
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


# The folder a failing generated tune is written to: the one
# YMXR_GENERATED names, and the system's temporary folder where it is
# unset.
GENERATED_FOLDER = os.environ.get("YMXR_GENERATED") or tempfile.gettempdir()

# The version of Python a run is under, which each line naming a seed
# names beside it.
PYTHON = "%d.%d.%d" % sys.version_info[:3]


def plural(n, one, many):
    return "%d %s" % (n, one if n == 1 else many)


def generated(count, seed, code, symbols):
    """Tunes seed to seed + count - 1 of the generator, each subtune every
    tick against the model and every frame against the reader's record:
    under -linked on the player ymxr-sndh links for the tune, a set
    of several subtunes linked as one, and otherwise on the player
    assembled, or the one with the switches its effects need (check).
    -frames caps each subtune, and each subtune plays one pass and one
    loop at most, the ticks inside a frame among them (inside). The run
    prints the coverage line of its rows (coverage) and under -linked a
    line a core. A tune that fails is written to a new folder under
    GENERATED_FOLDER whose path the run prints with the tune's number:
    each subtune's structure as JSON, its tune file, and the edits and
    forms of its rows and sources, which the structure leaves out."""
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
            # an error of the rig as well as a tune the player plays wrong,
            # so the tune of either is written out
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
    """The name of the core whose flags word reads `flags` (BINARIES.md
    2.1)."""
    return "YMXR_sndh%s%s%s%s%s%s%s.bin" % (
        "-perf" if flags & 1 else "", "-lean" if flags & 2 else "",
        "" if flags & 4 else "-abs", "-defer" if flags & 8 else "",
        "-map" if flags & 16 else "", "-cb" if flags & 64 else "",
        "-buf" if flags & 128 else "")


# The end of the line of BINARIES.md 2.10 for tunes past the reach of a
# displacement.
PAST_THE_REACH = b"a tick that reads a row through the program counter reaches 32767"


def sndh_of(files, defines, work):
    """Build an SNDH from tune files in subtune order through ymxr-multi
    and ymxr-sndh. Explicit flags select monitoring, lean ticks and
    addressing; subtune effects bytes select deferred and lookup support
    (BINARIES.md 2.1, 3). Return None when sources exceed displacement
    reach.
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
    """Load an SNDH with its core at CODE. Return bytes from that origin,
    matching assembled core and symbols, flags, subtune-table end and
    bound-tune spans. Compare assembly byte for byte except patched
    fields 28 and 32. Feature flags follow subtune effects bits 4 and 5,
    and bits 6 and 7, a cut and copy from frame, select the lookup as bit 5
    does; the table follows
    the even-aligned core end (BINARIES.md 2.1, 3.1).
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
    # with the lookup in, the page area's offset at 36 is patched too, and
    # the area is between the core and the table (BINARIES.md 2.2, 3.1)
    patched = 40 if flags & 16 else 36
    assert body[:28] == code[:28] and body[patched:len(code)] == code[patched:], \
        "%s in the SNDH file is not the one assembled, its patched longs aside" % (
            core_name(flags))
    pages = long_at(body, 36) if flags & 16 else 0
    # the area's reach from the core's first handler, its field at 26
    reach = 32767 - (((len(code) + 1) & ~1) - struct.unpack(">H", body[26:28])[0])
    most = max([area_of(body[one:], symbols, reach=reach) or 0 for one in starts
                if body[one + 8] & 0x20] + [0]) if pages else 0
    assert pages in (0, (len(code) + 1) & ~1), \
        "the page area is at %d, and the core is %d bytes" % (pages, len(code))
    # a room between the page area and the table (BINARIES.md 3.5)
    assert (room_of(body) or table) == (((len(code) + 1) & ~1) + most + 1) & ~1, \
        "the subtune table is at %d, and the core is %d bytes and its page area %d" % (
            table, len(code), most)
    # each bound tune to the next in the file, behind a front less its two
    # words, the last to the images
    words = 4 if body.front else 0
    after = sorted(starts) + [images + words]
    return (body, code, symbols, flags, table + 2 + 4 * count,
            [(one, after[after.index(one) + 1] - words) for one in starts])


def that_map(count):
    """The clause of a set's line that counts its subtunes that map a
    value."""
    return ", %d that map%s a value" % (count, "s" if count == 1 else "")


def that_copy(count):
    """The clause of a set's line that counts its subtunes that copy from
    frame, where it has one."""
    return ", %d that cop%s from frame" % (count, "ies" if count == 1 else "y") if count else ""


def patched_code_follows_the_subtune(defines, tunes):
    """Verify init output depends only on the selected subtune. Compare a
    fresh initialization with initialization after each other subtune in
    the same loaded SNDH. Check player code and the selected bound tune.
    Exclude shared images, workspace and other tunes: DTX init can
    modify an image shared by tables of the same shape.

    opening ensures the set requires this run's deferred and lookup
    capabilities. Omit tunes with a different frame rate from the first
    because an SNDH records one rate (BINARIES.md 1.4, 2.1, 3.3).
    """
    work = tempfile.mkdtemp()
    first = opening(defines)
    files = []
    rate, others = None, 0
    # The set is the tunes at the head of the list, and a few are enough:
    # the pairs below are the square of the set, and a run over the corpus
    # would otherwise convert every dump of it for a set of four.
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
    # A tick of the core that reads a row through the program counter
    # reaches 32,767 bytes, which the tool measures from the core's first
    # byte plus its field at 26, and the tool reports a set whose bound
    # tunes end further off (BINARIES.md 2.1, 2.10): each subtune then
    # joins the set where the set with it is within the reach.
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
            # the page area between the core and the subtune table, where
            # a subtune's pages past the next one's are left as they were,
            # which no tick of the next one reads (BINARIES.md 3.1)
            # and a room, whose bytes past the subtune copied into it are
            # those of the last subtune copied (BINARIES.md 3.5)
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


# The switches of the check below: the frames of a subtune a switch is made
# at, the first and the thirteenth, and the first of each run of frames
# with a deferred start's hook in a handler, within its first
# SWITCH_FRAMES; and the frames of the next subtune read after it.
SWITCH_AT = (1, 13)
SWITCH_FRAMES = 60
SWITCHED_FRAMES = 24


def switches(defines):
    """Switch subtunes as the program stub does (BINARIES.md 4.7): exit,
    then init of the next, in one loaded SNDH file. Compare the next
    subtune's chip writes, a frame at a time with the ticks fired as its
    timers run, with the same subtune started on a fresh machine. The set
    is the conformance kit's tunes at 50 Hz, the one rate an SNDH file
    records (BINARIES.md 3.3). The check switches from each subtune to
    each, itself included, at SWITCH_AT and at the first frame of each run
    of frames with the hook of a deferred start in a handler (SPEC.md
    4.8), which the stop writes back. A start stays pending in its record
    from the frame that arms it to the next row that reads the record, and
    the tick that performs it in between writes the word back first: the
    hook is in place where the word at the record's address is other than
    the word the record keeps. Memory and the timers are restored after
    each switch, so the subtune before plays on from where it was.

    The set check before this one inits one subtune after another with
    no frame played between; a switch here follows frames of play."""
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
    # a set past the reach of a tick that reads a row through the program
    # counter, as on the core with the raster monitor in, keeps each tune
    # with which it is within the reach (BINARIES.md 2.1, 2.10)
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
    # the memory a switch changes, and the chip's and the MFP's registers
    regions = ((0, 0x1000), (CODE, WORK - CODE), (WORK, 0x40000),
               (0xFFFF8000, 0x1000), (0xFFFFF000, 0x1000))

    class Played:
        """A machine of the file, and the timers of the subtune playing:
        those of the effects its effects byte sets, the rest the host's."""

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


# The callbacks of the check below, an address an MFP timer, each of an
# rte in the stack's memory, below the stack of a call; the magic init
# reads in d1.l and d2.l; and the timer and the vector of each effect,
# effects 0 to 3 on Timers A, D, B and C.
CALLED = {"A": STACK + 0x100, "B": STACK + 0x104, "C": STACK + 0x108, "D": STACK + 0x10C}
MAGIC_YMXR = 0x594D5852
EFFECT_TIMERS = "ADBC"
EFFECT_VECTORS = (0x134, 0x110, 0x120, 0x114)
# an end of a handler (ticks.S, RETURN), and its instance's effect
HANDLER_END = re.compile(r"ymxr_[a-z]+(\d)b?_x\d$")


def four_timers():
    """A tune that runs all four effects, a source of four rows that
    repeats on each, for the check of callbacks below."""
    rows = [0, 5, 10, 15]
    start = ("start", 1, 8, 64, 50, 1, 1, 0)
    tune = effects_tune("four timers", 8, [("ramp", rows, 0)],
                        {letter: {0: start[:2] + (target,) + start[3:]}
                         for letter, target in zip("ABCD", (8, 9, 10, 6))})
    at, _ = built("four-timers", tune)
    with open(at, "rb") as f:
        return f.read()


def callbacks(body, symbols, effects, number):
    """Init the core's subtune `number` three times with callbacks and once
    without (BINARIES.md 2.7), and read the end of every handler after each:
    in a core with callbacks, a jmp (xxx).l to its timer's callback where
    d1.l and d2.l are both 'YMXR', the bound tune runs an effect on the
    timer and the address is 0 or above, and an rte otherwise; in a core
    without them, an rte at every end (2.1). The first init passes a negative
    address for Timer C and the second for Timers A and D, so each timer is
    read with a callback and without; the third has the magic in d1.l
    alone. A tick of each timer the tune runs whose vector init aims at a
    handler, after each init, returns through its callback's rte where it
    has one, and through an rte of the core otherwise: under lazy claims
    init leaves the vector as it is (claims.md). Returns the count of ends
    and of the jmps read."""
    m = Machine(body, symbols, b"")
    for at in CALLED.values():
        m.mu.mem_write(at, b"\x4e\x73")
    ends = sorted((at, int(HANDLER_END.match(name).group(1)))
                  for name, at in symbols.items() if HANDLER_END.match(name))
    both = (MAGIC_YMXR, MAGIC_YMXR)
    room = "ymxr_jumps" in symbols
    jumps = 0
    for magic, minus in ((both, "C"), (both, "AD"), ((MAGIC_YMXR, 0), ""), ((0, 0), "")):
        given = {t: (-1 if t in minus else CALLED[t]) & 0xFFFFFFFF for t in CALLED}
        m.call("core-init", d0=number, d1=magic[0], d2=magic[1], a0=given["A"],
               a1=given["B"], a2=given["C"], a3=given["D"])
        assert m.byte(CODE + symbols["sndh_state"]) & 1, "the core's init rejected the tune"
        # init wrote the ends after a tick ran them: they run as written
        m.mu.ctl_remove_cache(CODE, CODE + len(body))
        for at, e in ends:
            to = given[EFFECT_TIMERS[e]]
            want = struct.pack(">HI", 0x4EF9, to) if room and magic == both \
                and effects >> e & 1 and to < 0x80000000 else b"\x4e\x73"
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


def core(defines, ym):
    """Check the SNDH core's vector $60: init saves the host vector and
    installs rte; exit restores it. Clearing an MFP pending/enable bit
    before acknowledgement can cause this spurious exception instead of
    a timer interrupt (BINARIES.md 2).

    Use the last subtune after opening's capability fixtures so core
    selection includes required deferred/lookup support. Verify patched
    mapping sites and key-write/page-read order (pairs). Return core
    name, size and instance count.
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
    # The core keeps every register, so its entries report through the
    # state byte rather than through d0: bit 0 is while a tune plays.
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
    # each subtune of the set, the first of which runs every effect
    ends, jumps = 0, 0
    for number, (at, _) in enumerate(spans, 1):
        some, more = callbacks(body, symbols, body[at + 8], number)
        ends, jumps = some, jumps + more
    m.call("core-exit")
    assert not m.byte(CODE + symbols["sndh_state"]) & 1, "the core's exit left the tune playing"
    assert masked(m.psg) == masked(HUSHED), \
        "exit wrote %s, not the chip state a tune starts from" % masked(m.psg)
    assert m.long(SPURIOUS) == host, "exit left $60 at %08x, not the host's %08x" % (
        m.long(SPURIOUS), host)
    said = ("%d jmps to a callback over four inits a subtune" % jumps if "ymxr_jumps" in symbols
            else "each an rte after four inits a subtune, two with the magic")
    return core_name(flags), len(code), instances, ends, said


# The buffered player (#473): the switch that assembles it, the frames a
# check plays of a tune at most, the workspace, and where a check places
# the ring's header and its bytes, in the workspace's span past its
# state. A ring of BUFFERED_AHEAD frames has a slot more: the slot after
# the last frame written is the slot play reads next.
BUF_ON = "-dYMXR_BUFFERED=1"
BUFFERED_FRAMES = 3000
BUFFERED_WS = WORK + 0x100
BUFFERED_HEAD, BUFFERED_RING = 0x70000, 0x70100
BUFFERED_AHEAD = 4


def buffered_frames():
    """The frames a check of the buffered player plays of a tune at most:
    BUFFERED_FRAMES, or fewer with -frames."""
    return min(BUFFERED_FRAMES, MOST_FRAMES or BUFFERED_FRAMES)


# The kit's tunes that defer a start, of which -map checks a twin without
# the deferred start (undeferred).
UNDEFERRED = ("mapped.ymxr", "sync-volume.ymxr", "cuts.ymxr")


def undeferred(path, work):
    """The tune at path with each deferred start made at its row: bit 3 of
    each control column cleared where bit 7 is set, and bit 4 of the
    effects byte cleared (SPEC.md 4.8), as a file in work named after the
    tune with -nodefer."""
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
    """The tunes of a check of the buffered player: the tunes named, or the
    conformance kit's, the fixtures under ym/test, the hard sync of
    ym/square-sync and the songs of ym/rhyme where the folder is there, and
    with -corpus a spread of the corpus after them. With -map, the fixtures
    of mapped_tunes, the twins of UNDEFERRED, the tune of fallback_tune and
    the fixtures of copy_cases, of near_starts, of near_switches, of
    late_calls, of pending_rows, of dropped_starts and of cut_cases, a
    deferring one's twin, after them; where swept is set, the tunes of
    sweep_cases after those. A name that is not a path selects the one of
    the made tunes of that file name, with or without .ymxr."""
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


# What bits 5 to 7 of a tune's effects need, and the stage of #473 that
# adds each to the buffered player. The lookup is in the core with -map
# from stage 2b, a cut from stage 2c and copy from frame from stage 2d. A
# tune that syncs a voice plays where its effects need none of the three.
# Bit 4, the deferred start, plays on the two cores with YMXR_DEFER from
# stage 4 (buffered_pair).
BUFFERED_LATER = ("the lookup is in the core with -map", "a cut is in the core with -map",
                  "copy from frame is in the core with -map")

def host_length(rate, path=None):
    """L in 1/65,536 of a cycle: -length's; the frame length of a tune of
    sweep_cases at path; with -hostc 0, what a host that leaves the header's
    L as 0 writes, and with -hostcl what the program stub writes, the MFP
    cycles its timer counts a frame (BINARIES.md 4.10); or L0, 2,457,600
    over the rate rounded down, as the player computes it where the header's
    L is 0."""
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
    """The ring's header (BINARIES.md 2.12; #473, decisions 11 and 1): the
    ring at BUFFERED_RING of size bytes, the indices and busy 0, L, length
    in 1/65,536 of a cycle, as a long of cycles and a word of the
    fraction, and G, near, in MFP cycles."""
    return struct.pack(">IIHHIIHH", BUFFERED_RING, size, 0, 0, 0, length >> 16,
                       length & 0xFFFF, near)


def slot_bytes(tune, buffered, near):
    """The bytes of a slot of the tune at G near on the buffered core, a
    code and its symbols, as its init computes them (buffer.S,
    ymxr_bslot), the rule a tool sizes a ring by: an effect's longest path,
    the word of ymxr_sbe at bits 4 to 6 of the effects byte, in its second
    half where the tune syncs a voice, for each effect the tune runs; then
    SB_FRAME, SB_SYNC where the tune syncs a voice, SB_CLAIMS where it has
    a claim list, FX_COPY where a row starts copy from frame and FX_NEAR
    where G is not 0; SB_END at least."""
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
    """ymxr_k_defer written on machine m as a link writes it, under
    -kdefer: bit i where the tune defers a start, bit 4 of its effects,
    and a row sets effect i's control column with bit 7 and the bit that
    defers the start, bit 3 (SPEC.md 3.3, doc/LINKER.md)."""
    if "ymxr_k_defer" not in symbols:
        return
    mask = 0
    if tune.effects & 0x10:
        for i in range(4):
            c = EFFECT + 4 * i + 2
            if any(len(row) > c and row[c] & 0x88 == 0x88 for row in tune.rows):
                mask |= 1 << i
    m.mu.mem_write(CODE + symbols["ymxr_k_defer"], struct.pack(">H", mask))


# The linked buffered players of a run, by the path of the tune.
_BUFFERED_LINKED = {}


def buffered_linked(path):
    """The buffered player ymxr-sndh -buffered links for the tune at path
    (linked_player), its code and its symbols, linked once a tune: a check
    makes a pair of machines for each of its runs of the tune."""
    if path not in _BUFFERED_LINKED:
        linked = linked_player(path, DEFINES + [BUF_ON])
        print("%-40s %s" % (os.path.basename(path)[:40], linked[2]))
        _BUFFERED_LINKED[path] = linked[:2]
    return _BUFFERED_LINKED[path]


def buffered_pair(path, work, plain, buffered, frames):
    """A tune on the plain core and on the buffered core, each a code and
    its symbols, after init of both: the tune read back and the two
    machines, the buffered core's ring frames frames, or the ring of two
    slots in the workspace where frames is 0. Where the tune is left out,
    the reason: the buffered player leaves out a tune with bits 5 to 7 of
    its effects without -map (BUFFERED_LATER), and the rig a file of
    another format and a tune the binder or the plain core's init rejects.
    A tune whose effects set bit 4 plays on the two cores with
    YMXR_DEFER in place of plain and buffered (deferring_builds), and
    the machines report the symbols of the cores they run. Under -linked
    the buffered core is the one ymxr-sndh links for the tune
    (buffered_linked), and the plain core stays the one assembled. On a
    PC-relative core the page area of fallback_tune's tune is past the
    tune, as fallbacks places it: an area before the tune fills the
    reach of the first handler, and placed puts the tune on the next
    256-byte boundary past the area, so on a core whose length leaves
    that boundary further past the area the last rows of its sources are
    past the reach."""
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
    """The buffered machine m watched: each read of the chip's or the MFP's
    registers and each read or write of a timer's vector while an advance
    runs, the largest slot an advance fills, in bytes, the end of each
    slot's code by its slot, and the play calls that find the ring empty."""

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
            # past the code's last instruction: a2 the slot, a6 its end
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
        """One advance, checked to leave the chip, the MFP and the timers'
        vectors as they are: 1 where it wrote a frame, 0 where the ring is
        full or the tune has ended."""
        self.running = True
        wrote = self.m.call("advance", a0=BUFFERED_WS)
        self.running = False
        assert not self.reads and not self.vectors and not self.m.psg and not self.m.mfp, \
            "%s: an advance read %r, read or wrote the vectors at %r and wrote %r %r" % (
                name, self.reads[:4], self.vectors[:4], self.m.psg[:4], self.m.mfp[:4])
        return wrote

    def patch(self, name):
        """The first value of the register block of the slot play reads
        next, its low bit flipped: the count of the block's words, that
        word and the word written, or None in the frame of the end of the
        tune and where the block is empty. The slot's first long is the
        address of the block, the word 56, then -6 times the count, as
        0.36.0 has it."""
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
    """The plain core and the buffered core of the switches the run names,
    or of defines, the lookup in with -map. With the lookup in, the
    buffered core's bytes from ymxr_handlers to its end are at most the
    plain core's: those bytes come off the reach of a page and of a source
    past the core (reach_of, BINARIES.md 5.5 and 5.6)."""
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


# The frames of -blocks: the most of the tune before the first stop, and
# those of each subtune after a switch.
BLOCKS_FRAMES, BLOCKS_SWITCHED = 60, 24


class CodeAccesses:
    """The bytes of a core that a machine's instructions read and write as
    data: `made` has ("read" or "write", the instruction's offset, the
    byte's offset) of each, from the last clear on. On the whole core,
    `where` is the offset in the linked core of each byte, None for a byte
    the link left out, and `made` has the linked core's offsets; the
    accesses of an instruction the link left out are absent."""

    def __init__(self, m, size, where=None):
        self.made = set()
        self.pc = None
        where = where or range(size)

        def ran(mu, address, length, data):
            # Unicorn's program counter in a hook of an access is not at
            # the instruction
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
    """The buffered player ymxr-sndh -buffered links for each tune against
    the whole core of the same switches (-blocks). Each is an SNDH file of
    two subtunes, the tune and a tune of the kit at its rate without a
    deferred start, called through the core's entries with the ticks
    fired, and each play call prepares its frame.

    The tune plays to the first frame with a deferred start's hook in a
    handler, BLOCKS_FRAMES frames at most, and stops. The other subtune
    plays BLOCKS_SWITCHED frames and stops, and the tune plays its first
    frames again and stops. With -lazy and -restoreG the claim list
    restores the timers during the tune.

    Each call and each tick writes the chip and the MFP as on the whole
    core. In the linked core a label in a piece left out is the byte the
    link keeps after the piece (doc/LINKER.md), so an instruction that
    uses the piece on the whole core reads or writes the bytes of another
    piece in the linked one. The run fails at an instruction with such an
    access: of a piece left out on the whole core, and in the linked core
    of a byte the whole core's instruction leaves as it is or unread
    (CodeAccesses). Where a mask sends the linked core on another path,
    the instructions of that path are outside the rule."""
    work = tempfile.mkdtemp(prefix="ymxr-blocks")
    kit = os.path.join(ROOT, "doc", "conformance", "tunes")
    others = {}
    for name in sorted(os.listdir(kit)):
        with open(os.path.join(kit, name), "rb") as f:
            file = f.read()
        if name.endswith(".ymxr") and name != "wrong-version.ymxr" and not file[8] & 0x10:
            others.setdefault(file[6:8], []).append((name, file))

    def tune_run(path, work):
        """The counts of a tune's run, or the reason it is left out."""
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
        # the offset in the linked core of each byte of the whole core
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
            """The label of the linked core before byte `at`, and the
            bytes from it."""
            first, name = max((one for one in names_of if one[0] <= at), default=(0, ""))
            return "%s+%d" % (name, at - first)

        def both(what, act):
            """act on the two machines, each write and each access of the
            code read against the whole core's."""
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
            """Whether a deferred start's hook is in a handler of the whole
            core: the word at the site of an installer's last hook is the
            branch the arming wrote."""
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
        # the effects whose installer the link left out, where it kept one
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
    """buffered_builds with the deferred start in (YMXR_DEFER=1), for a
    tune whose effects set bit 4."""
    return buffered_builds(switched(DEFINES, defer=True))


# The tunes of -ring: the kit's tunes at 50 Hz that run an effect, a
# claim list, a counted source and an envelope source, beside two dumps.
RING_TUNES = [os.path.join(ROOT, "doc", "conformance", "tunes", one)
              for one in ("chambers.ymxr", "claims.ymxr", "counted.ymxr",
                          "envelope.ymxr", "envelope-counted.ymxr", "preempt.ymxr",
                          "plays-once.ymxr")] + \
             [os.path.join(ROOT, "ym", "test", one)
              for one in ("Turrican - world 4-3.ym", "Synergy Credits.ym")]
# The rows a program of -ring plays, and the VBLs a run allows it.
RING_ROWS = 500
RING_VBLS = RING_ROWS + 400


# Labels that can come after the handlers: the start code's, the tables'
# and the end of the player. The handlers end at the first of them past
# ymxr_handlers: in the core without the lookup the start code follows the
# handlers, and in the core with it the handlers end the player. A link
# that leaves the handlers out leaves out the start code's.
RING_PAST = ("ymxr_widereset", "ymxr_widestart", "ymxr_rem", "ymxr_k_effect",
             "ymxr_end")
# A frame write of $DF to ISRB marks a play call: the SNDH file's play
# entry writes it before the core reads the ring (YMXR_sndh.S). The
# installers write it too, from the handlers' span, as tick writes.
RING_MARK = (0xFFFFFA11, 0xDF)


def ring_calls(writes, first, last, at):
    """The writes of a -ring run by play call: the frame writes and the
    tick writes before the first play call, each (frame, register, value)
    with frames counted from the first write; and for each play call its
    frame writes and tick writes, from its mark to the next, each (frames
    since the mark, register, value), and the frame of its mark."""
    zero = writes[0][0]
    head, calls = ([], []), []
    for f, reg, value, pc, _ in writes:
        tick = first <= pc - at < last
        if not tick and (reg, value) == RING_MARK:
            calls.append(([], [], f))
        if calls:
            frame, ticks, marked = calls[-1]
            (ticks if tick else frame).append((f - marked, reg, value))
        else:
            head[tick].append((f - zero, reg, value))
    return head, [(frame, ticks, marked - zero) for frame, ticks, marked in calls]


def ring_runs(names):
    """The buffered core under Hatari against the core without the ring
    (-ring): each tune in a program that plays from the VBL, once on the
    linked core without the ring and twice on the buffered core, the key
    loop filling the ring: with -fill, 4 frames ahead, and with -fill1f,
    two slots, a frame ahead. The stub writes the PAL VBL's length and the
    subtune's G into the ring's header. The runs trace the chip and the
    MFP. A write from the tick handlers is a tick write, and every other
    write a frame write. A frame write of $DF to ISRB marks each play call
    (RING_MARK). The writes before the first play call pair by frame,
    frames counted from the program's first write, and the writes from
    each mark to the next pair by play call, each at its frame past the
    mark. Each buffered run writes the frame writes of the run without the
    ring: the same registers and values in the same order, at the same
    frame, and each play call at the frame of its twin. A tune that
    differs is named with its first frame write that differs, and the
    rest are read.

    Two differences at the start are reported, as the tick writes are,
    and each is allowed. The first play call can come a frame later, where
    the buffered start runs past a VBL that the start without the ring
    does not; every later play call then moves with it. A play call on the
    empty ring writes the mark alone where the run without the ring plays
    a frame: the pairing leaves it out, every later play call comes a
    frame later, the buffered run plays a frame fewer, the last frame of
    the run without the ring is unpaired, and the stop after the buffered
    run's last frame is not compared. A play call on the empty ring once
    the buffered run has played two frames is an error.

    The tick writes are counted and not required to match: the buffered
    play call writes the handlers' operands and the timers earlier in the
    frame than the frame procedure does, so a tick that comes between the
    two points reads the row after the start in one run and the row
    before it in the other. The line of a tune reports the tick writes
    each run makes and the play calls whose tick writes differ."""
    work = tempfile.mkdtemp(prefix="ymxr-ring")
    failed = []
    # -raster, -abs and -cb select the core, of the eight buffered cores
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
            # the handlers and their installers run up to the first label
            # of RING_PAST past them the link keeps
            spans[buffered] = (player, ticks_at(symbols),
                               min(symbols[k] for k in RING_PAST if k in symbols
                                   and symbols[k] > symbols["ymxr_handlers"]))
        played = {}
        for kind, flags in (("plain", []), ("-fill", ["-fill"]), ("least", ["-fill1f"])):
            r = spawned([os.path.join(ROOT, "bin", "ymxr-prg"), "-silent", "-vbl",
                         "-r%d" % RING_ROWS, *switches, *flags], input=file,
                        capture_output=True)
            assert r.returncode == 0, "%s, %s: %s" % (name, kind, r.stderr.decode())
            prg = r.stdout
            # the SNDH file follows the stub, and the stub's long at 20
            # places the core in it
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
            # A play call that writes the mark alone, where the run without
            # the ring plays a frame, is a play call on the empty ring: it is
            # left out of the pairing, and the run plays a frame fewer.
            paired, empty = [], []
            for n, call in enumerate(got):
                if (call[0] == [(0,) + RING_MARK] and len(paired) < len(base)
                        and base[len(paired)][0] != call[0]):
                    empty.append((n + 1, len(paired)))
                    continue
                paired.append(call)
            # the frames the first play call comes after its place in the
            # run without the ring: a start that runs past a VBL moves it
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
                    # each play call at its frame in the run without the
                    # ring, moved by the shift and a frame for each play call
                    # on the empty ring before it
                    at = base[i][2] + shift + sum(1 for _, before in empty if before <= i)
                    if call[2] != at:
                        differs = "play call %d at frame %d against %d" % (i + 1, call[2], at)
                        break
                    # the last frame the run plays, where it plays fewer, is
                    # followed by the stop, which the run without the ring
                    # makes a frame later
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
    """The advance and the play call of the buffered player (-advance),
    check 1 of #473 and the host interface of 0.33.0, with no tick fired.
    For each tune, on a ring of BUFFERED_AHEAD frames: advances fill the
    ring and the next returns 0; the frames play as the plain core's; on
    the empty ring a play call with busy set leaves the chip, the MFP and
    the read index as they are, and with busy clear runs the advance and
    plays its frame; then the advance two frames every other frame to the
    tune's end, which plays -1 on both and after which an advance
    returns 0. With no header, init places a ring of two slots in the
    workspace and each play call runs the advance. No advance reads or
    writes the chip, the MFP or a timer's vector, and every slot fits
    FRAME_MAX. On a core with the deferred start, each core runs the
    installer of each switch the model makes, and a timer the model stops
    is stopped in each core, before the frame's code, as a tick makes them
    (advance_tune)."""
    plain, buffered = buffered_builds()
    work = tempfile.mkdtemp(prefix="ymxr-advance")
    played, largest, left = 0, 0, 0
    models = []
    most = buffered_frames()

    def tune_run(path, work):
        """buffered_pair and advance_tune of a tune: the reason it is left
        out, or the largest slot and the tune's model."""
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



# -sfx: the example's code and its variables in the machine, an effect
# from frame SFX_FIRST and every SFX_EVERY frames after it, and the last
# BUFFERED_AHEAD + 2 frames of every SFX_DRAIN without an advance: the
# ring empties, and of its two play calls on the empty ring the first has
# busy set.
SFX_AT, SFX_VARIABLES = 0x7E000, 0x7F000
SFX_FIRST, SFX_EVERY, SFX_DRAIN = 30, 40, 200

# The registers of voice A that 68k/examples/sfx.S writes: the period, the
# volume and the mixer.
SFX_VOICE = (0, 1, 7, 8)


def sfx_example():
    """68k/examples/sfx.S assembled, and its symbols."""
    return assemble("sfx.S", sources=os.path.join(ROOT, "68k", "examples"))


def sfx_tune(path, work, plain, buffered, example, test_dtx):
    """-sfx of the tune at path, buffered_frames frames at most, on two
    buffered machines, the second with the example: the count of effects
    and the cycles of sfx_over in the frames without an effect, in the
    frames of an effect and in the frame after one, three lists; or the
    reason the tune is left out. Each frame the rig models the second
    machine's chip from the first's writes: in an effect's frame, the
    effect's R0, R1 and R8, and R7 the first's with bit 0 clear and bit 3
    set; in the frame after the effect's last, the first's four registers.
    A tune whose frame writes one of the four outside the register block
    is left out: the example assumes voice A is the host's."""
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
    """68k/examples/sfx.S on the buffered player (-sfx), with no tick
    fired: for each tune, sfx_tune on a ring of BUFFERED_AHEAD frames. The
    example's equates of a slot are the core's."""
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
    """Copy from frame on machine m after a play call (copy.S): the frame
    values of R0 to R13, and for each effect whose vector is at an entry
    of its handler of copy from frame (ymxr_cx0 to ymxr_cx3), the entry,
    0 to 2, and the immediates of the slots from it; None for another
    vector."""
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
    """copy_state of the plain machine one and the buffered machine other,
    where they differ in a tune that copies from frame, or None."""
    if not tune.effects & 0x80:
        return None
    first, then = copy_state(one, plain), copy_state(other, buffered)
    return None if first == then else "the frame values and the handlers of copy from" \
        " frame %r against %r" % (first, then)


def advance_tune(name, path, work, plain, buffered, pair, most, models):
    """advance_runs of one tune, the pair buffered_pair returns, most
    frames at most: the largest slot. Each run's model of the ticks
    (TickModel) goes into models, its starts checked without ticks."""
    largest = 0
    tune, one, other = pair
    plain, buffered = (one.code, one.symbols), (other.code, other.symbols)
    watch = Advances(other, buffered[1])
    model = TickModel(other, buffered[1], tune)
    models.append(model)
    mu = other.mu

    # the buffered core's frame code, past the advance a play call on the
    # empty ring runs (buffer.S, ymxr_bframe)
    slot_code = CODE + buffered[1]["ymxr_bframe"]

    def frame(at):
        said = []
        model.rows(at, said)
        for line in said:
            print("%-40s %s" % (name[:40], line))
        then = other.call("play", a0=BUFFERED_WS, stops=(slot_code,))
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
        """The installer of effect e on machine m through a spare vector,
        as the tick that makes the switch runs it; inside, in the play
        call stopped at its frame code, the installer's writes left out of
        the call's."""
        m.mu.mem_write(SPARE, struct.pack(">I", CODE + symbols["ymxr_inst%d" % e]))
        if not inside:
            m.interrupt(SPARE)
            return
        psg, mfp = len(m.psg), len(m.mfp)
        m.fire(SPARE)
        del m.psg[psg:], m.mfp[mfp:]

    def halted(at, inside):
        # With no tick fired the timers run on, and a frame reads the
        # control register: the plain core where it arms a deferred start
        # (deferred.S, ymxr_arm and ymxr_pend), and either core where a
        # row writes a timer of a shared control register. Before the
        # frame code of frame at on each core, the core runs the installer
        # of a start the plain core has pending where the model makes the
        # switch in frame at, through a spare vector, and a timer the model
        # has stopped, which a tick stops, is stopped in the core's
        # register too. The buffered core's play call stops at its frame
        # code for both, inside true, past the advance that reads the
        # frame's head where the ring is empty. A start the model reads
        # later (#473, decision 19) stops at the halt the rig computes for
        # it (TickModel.select), after the followings of the frames before.
        if not model.defers or not 0 < at < len(model.heads):
            return
        # A timer the tune does not claim at this look is the host's, and
        # its bits remain as the host set them (claims_of).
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
    """Each sync of a voice (SPEC.md 1.12.3) in the machine's timed writes
    of its last call or tick: the five chip writes of a voice's fine
    register r and coarse register r + 1, (r, 2), (r + 1, 0), (r + 1, 15),
    then the two values, as the voice's fine register, the cycles between
    each write and the next, and for a sync at a start the cycles from the
    write of the timer's control register before write 1. A write of a
    control register is the start's where start reports so of its
    instruction's address."""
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
    """The buffered core's model of the timers' ticks (#473 stage 3;
    buffer.S, ymxr_mfol), read at the head of each advance past the
    model's pass (ymxr_bmodeled), the serial of the frame the advance
    prepares its key: each effect's select, and where the model follows a
    source that plays once, its period T, the row that stops the timer and
    the frame of the halt, from which the rig computes the first tick and
    the tick that reads that row and stops the timer, in MFP cycles from
    frame 0's play call and 1/65,536 of a cycle. Each following is as its
    start sets it, and a recut alone on its running timer refollows it
    (refollow). A deferred start (SPEC.md 4.8) on a timer the model has
    stopped, before the effect's first start or in or past the frame of
    the halt, begins at once, and the model follows it as a start that is
    not deferred; on another timer the core can arm it, and the effect's
    checks pause. With the lookup the core lists such a recut and resolves
    the list at a later read (#473, decision 18; buffer.S, ymxr_bres): the
    rig skips the select of a head whose record lists recuts, reads each
    head a resolve leaves against the refollow, and with the ticks fired
    each resolve's select against the timer before the frame's play call.
    With the ticks fired (-ticked) the select before each play
    call is 0 where the rig's timer is stopped and there alone, each
    followed effect ticks in each frame where the model's ticks fall in it,
    and its timer stops at the model's last tick.
    A row of pass 3b changes the timer of a followed source without a start
    that resets the timer and the place: a stop, after which the handler
    and its place stay; a row that sets the control column or a count; or
    the gap, a start with bit 6 or bit 5 of the control column clear. The
    model follows the timer from the row (follow_rows): with the ticks
    fired, the next tick, the period and the main counter after the row are
    the timer's, and the ticks and the halt are checked as a start's.
    Before its first start each timer is stopped at place 0, so the model
    follows the gap of a first start as well. The source plays once, or at
    the gap is a square or one of one row after a source that plays once;
    on an effect that defers a start it is every source, whose recut alone
    is a row of pass 3b where it loops. A following of a source that loops
    has the next tick and the period alone: the timer has no halt. After a
    stop of a handler of a source that loops, the record's select is the
    timer's. A row of pass 3b on a timer the model does not follow pauses
    the effect's checks until a start of another source.
    A deferred start (bits 7 and 3 of the control column, SPEC.md 4.8)
    pauses them too, until a row of pass 3b after the switch, which the
    model follows from the anchor. On a core with the deferred start each
    switch the installer makes is in the frame the model's pass makes it
    in: in the head of the frame after the tick, the pending byte clear and
    that frame in FX_PF (#473 stage 4; buffer.S, ymxr_mpf).
    With the lookup the first read that sets later frames follows a start
    (#473, decision 19; buffer.S, ymxr_bres): the rig computes the start's
    following from the period and the source, and reads each resolve of a
    start against it. A recut can list the recuts of such a start
    (ymxr_bxsel), whose resolve the rig reads as a resolve of recuts.
    Each read of a select by the frame code before the frame writes it, in
    every effect whose timer is claimed, is against the timer's state, 0
    where it is stopped: a read of another state is the warning of the
    tools (#473, decision 17), reported and not a failure. A recut's read
    of a select other than 0 of a start the model has not read is left out
    (ymxr_bxhead): the recut's testing entry reads the timer at play. A
    read of a select by the frame code outside a resolve, in a record that
    lists recuts or a start the model has not read, fails, but in the
    frame of that start: there the select is the one the start wrote, the
    timer's at the frame's play call, and a resolve leaves the start to a
    later read (buffer.S, ymxr_bsts)."""

    FIELDS = ("FX_SELECT", "FX_MARK", "FX_SHAPE", "FX_T", "FX_FROM", "FX_FIRST", "FX_FSTOP",
              "FX_FHALT", "FX_FPH", "FX_FPHF", "FX_FSTART", "FX_RLIM")
    LONGS = ("FX_FROM", "FX_FIRST", "FX_FSTOP", "FX_FHALT", "FX_FPH", "FX_FSTART", "FX_RLIM")
    WORDS = ("FX_T", "FX_FPHF")

    def __init__(self, m, symbols, tune):
        self.m, self.tune = m, tune
        self.defers = "FX_PF" in symbols
        # with decision 19 a start the model reads later (lazy)
        self.lazy = "ymxr_bstq" in symbols
        self.fields = self.FIELDS + (("FX_PENDING", "FX_PF", "FX_AR") if self.defers else ()) \
            + ("FX_COUNT",) + (("FX_XN",) if self.lazy else ()) \
            + (("FX_CRUN",) if "FX_CRUN" in symbols else ())
        self.at = {f: equate(f, symbols) for f in self.fields + ("FX_SIZE", "WS_FX", "WS_L",
                                                                 "WS_LF", "WS_EARLY")}
        # each field's offset and size, from the first field's offset
        sizes = [(f, self.at[f], 4 if f in self.LONGS + ("FX_PF", "FX_AR") else 2
                  if f in self.WORDS else 1) for f in self.fields]
        low = min(at for _, at, _ in sizes)
        self.layout = (low, max(at + size for _, at, size in sizes) - low,
                       [(f, at - low, at - low + size) for f, at, size in sizes])
        self.heads = []                 # by the serial of the frame prepared
        self.timers = None              # the rig's, where the ticks are fired
        self.halts = [[] for _ in range(4)]     # the times of the frame's halts
        self.follows = [None] * 4       # R, T and the first and last tick
        self.place = [0] * 4            # the row the first tick reads
        self.running = [0] * 4          # the running cut of the following
        self.shape = [0] * 4            # the handler's shape, FX_SHAPE
        self.source = [None] * 4        # the last start's source
        self.refollows = []             # the recuts the model refollows
        # with the lookup, the mark of a record that lists recuts, the
        # resolves by serial, each (effect, select), the refollow after
        # the rows of each frame by frame, each effect's (J, halt) or None,
        # and the next head to read against it
        self.recuts = symbols.get("MARK_RECUTS") if "ymxr_bresd" in symbols else None
        self.resolves, self.truth, self.seen = {}, {}, 1
        self.loose = [False] * 4        # the checks paused
        self.once = [False] * 4         # the last start's source plays once
        self.stop = [False] * 4         # the last start's is source 0
        self.pending = []               # the starts the model follows, by frame
        self.last = [None] * 4          # the frame of the last start
        self.cut = [0] * 4              # the kept cut (SPEC.md 4.3.2)
        self.followed = self.counted = self.halted = self.selects = 0
        self.gaps = self.later = self.refollowed = self.resolved = 0
        self.deferred = self.performed = 0
        # the rows of pass 3b the model follows, by frame, each (frame,
        # effect), and the timer after each in a run that fires the ticks,
        # by (frame, effect): ("run", the cycles to the next tick, T) or
        # ("stop", the main counter); each effect's place where a row
        # stopped its timer, and whether a row waits for its head
        self.rowing, self.after = [], {}
        # each count alone the model reads as no row, (frame, effect,
        # select, count): the timer counts and reloads this count already
        self.again = []
        # before its first start each timer is stopped at place 0
        # (buffer.S, ymxr_minit)
        self.rest = [0] * 4
        self.idle = [False] * 4
        self.serial = [0] * 4           # each effect's starts and rows
        self.waiting = [False] * 4
        # the last start's source repeats, copy from frame on an effect that
        # defers a start alone; the model counts its place; and a deferred
        # start pauses the checks
        self.repeats = [False] * 4
        self.ring = [False] * 4
        self.armed = [False] * 4
        # on an effect that defers a start, FX_DEFERS, the model follows
        # every source
        mask = m.word(CODE + symbols["ymxr_k_defer"]) \
            if self.defers and tune.effects & 0x10 else 0
        self.tracks = [bool(mask & 1 << e) for e in range(4)]
        self.frame = None
        self.rowed = self.zero = self.rowed_timed = self.same = 0
        self.performs = [[] for _ in range(4)]  # the times of the frame's switches
        # the starts the model reads later, by (effect, s + 1): each
        # (frame, rows, T, halt, cut, shape) and each resolve's record
        self.later_starts, self.start_reads = {}, {}
        self.start_halts = {}           # the halt of each, by the same key
        self.read_later = self.ended_unread = 0
        self.suspended = False
        # by effect, the cycles by which the timer's ticks are past the
        # model's, in 1/65,536 of a cycle: 0, the play calls L apart
        # (HostModel moves them)
        self.shift = [0] * 4
        self.wait = 0.0                 # the cycles a call waits for a latched tick
        self.reads = 0
        self.wrong = []                 # (frame, effect) of each read of
                                        # another state than the timer's
        # the first access of the frame code to each select, by serial:
        # None, or "w", or the select a read finds
        self.first, self.inside = [], False
        # the reads of a select in a record that the model has not
        # resolved, each (frame, effect, the instruction's offset), but
        # the reads of the routines of the list (buffer.S, ymxr_bfol to
        # ymxr_bstop), which read the list's state
        self.unresolved = []
        lists = (symbols.get("ymxr_bfol", 0), symbols.get("ymxr_brest", 0))
        select = [BUFFERED_WS + self.at["WS_FX"] + e * self.at["FX_SIZE"]
                  + self.at["FX_SELECT"] for e in range(4)]
        mark = self.at["FX_MARK"] - self.at["FX_SELECT"]
        # a recut's read of the select of a start the model has not read
        # (buffer.S, ymxr_bxhead): where the select is other than 0 the
        # recut joins the list, whose testing entry reads the timer at
        # play, or the list resolves first; the read is left out, and the
        # frame's next access to the select is its first
        head = symbols.get("ymxr_bxhead")
        # the model's accesses for the record's following, left out in the
        # same way: a count alone, a stop and the resolve of a kept stop
        # (ymxr_mtcount to ymxr_mlate), and the test of a count equal to
        # the record's (emits.S, ECOUNT), which changes no tick of a
        # counting timer and leaves the count of a stopped one as it is
        follows = range(symbols.get("ymxr_mtcount", 0), symbols.get("ymxr_mtakes", 0))
        alike = {at for label, at in symbols.items() if label.startswith(".alike")}

        def left(mu, address, size, data):
            self.inside = False

        def started(e):
            # a start the model has not read, FX_XN XN_START, in its frame:
            # FX_FSTART s + 1 (select), s the frame prepared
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
        # each handler's halt, the andi.b that stops the timer, the second
        # bank's among them, which a switch installs: a lookup kind's halt
        # is a bra.w to the identity's (lookup_ticks.S)
        halts = {CODE + at: int(halt.group(1)) for halt, at in (
            (re.match(r"ymxr_[a-z]+([0-3])b?_halt$", label), at) for label, at in symbols.items())
            if halt and bytes(m.mu.mem_read(CODE + at, 2)) == b"\x02\x38"}
        for at, e in halts.items():
            m.mu.hook_add(UC_HOOK_CODE, self._halt, user_data=e, begin=at, end=at)
        # the resolve of a start the model reads later, to the end of the
        # resolve (_resolve), its reads of the select left out of the
        # frame code's (#473, decision 19)
        if self.lazy:
            def suspend(mu, address, size, data):
                self.suspended = True
            for label in ("ymxr_bsts", "ymxr_bstl"):
                m.mu.hook_add(UC_HOOK_CODE, suspend, begin=CODE + symbols[label],
                              end=CODE + symbols[label])
            for label in ("ymxr_bstq", "ymxr_bste", "ymxr_bstl"):
                m.mu.hook_add(UC_HOOK_CODE, self._start_read, user_data=label[-1],
                              begin=CODE + symbols[label], end=CODE + symbols[label])
        # each installer's first instruction: a switch (ticks.S, INSTALL). A
        # link leaves out the installer of an effect without a deferred
        # start (doc/LINKER.md)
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
        # the end of a resolve, a3 the record
        at = self.at
        r = mu.reg_read(UC_M68K_REG_A3)
        e = (r - BUFFERED_WS - at["WS_FX"]) // at["FX_SIZE"]
        self.resolves.setdefault(len(self.heads) - 1, []).append(
            (e, self.m.byte(r + at["FX_SELECT"])))
        self.suspended = False

    def _start_read(self, mu, address, size, kind):
        # the end of a start's resolve, a3 the record: q where the model
        # follows the start, e where the start ends the following, and l
        # where the record lists the start's recuts, before T
        at = self.at
        r = mu.reg_read(UC_M68K_REG_A3)
        e = (r - BUFFERED_WS - at["WS_FX"]) // at["FX_SIZE"]
        record = self.record(r)
        self.start_reads[(e, record["FX_FSTART"])] = (kind, record)

    def record(self, r):
        """The fields of the effect record at r, each unsigned, out of one
        read of the bytes from the first field to the end of the last."""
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
        """Frame f's row of the tune, or None past the end of a tune that
        plays once."""
        tune = self.tune
        if f >= tune.R == tune.RR:
            return None
        return tune.rows[f if f < tune.R else tune.RR + (f - tune.R) % (tune.R - tune.RR)]

    def rows(self, f, said):
        """Frame f's row for each effect (read_row), and after it the
        refollow of each effect as the next head's record is to have it,
        (J, halt), or None where the effect is not followed."""
        self.frame = f
        self.read_row(f, said)
        if self.recuts is not None:
            self.truth[f] = [None if self.loose[e] or self.follows[e] is None
                             else (self.follows[e][0],
                                   self.halt_frame(self.follows[e][3], self.last[e]))
                             for e in range(4)]

    def read_row(self, f, said):
        """Frame f's row for each effect: the starts the model follows and
        the rows of pass 3b, the gap among them (follow_rows). said is left
        as it is."""
        tune = self.tune
        row = self.row_of(f)
        if row is None:
            return                      # past the end of the tune
        for e in range(4):
            if not tune.effects & 1 << e:
                continue
            c = EFFECT + 4 * e
            src, ctl, count = row[c + 1], row[c + 2], row[c + 3]
            x = row[tune.cut_at + e] if tune.cut_at is not None else 0
            cut = x & 0x80
            if count and not (src | ctl) & 0x80 and f < len(self.heads):
                # a count alone that the timer reloads already (emits.S,
                # ECOUNT) leaves its ticks and the following as they are
                record = self.heads[f][e]
                if record["FX_SELECT"] & 7 and record["FX_COUNT"] == count \
                        and not record.get("FX_PENDING"):
                    self.again.append((f, e, record["FX_SELECT"] & 7, count))
                    count = 0
            if cut and src != 0x80:
                # a recut, or a start's cut column; a stop leaves the kept
                # cut as it is
                self.cut[e] = x & 0x7F
            # a source whose rows without a start the model follows
            tracked = self.once[e] or self.repeats[e] and self.tracks[e]
            # a deferred start the model has switched, which it follows on
            # from the anchor
            resumed = False
            if self.armed[e] and self.loose[e] and f < len(self.heads):
                record = self.heads[f][e]
                resumed = not record["FX_PENDING"] and \
                    record["FX_MARK"] & ~self.MARK_DONE in (self.MARK_SWITCH, self.MARK_LSWITCH)
            ring = self.ring[e] and not self.loose[e]
            if src & 0x80:
                n = src & 0x7F
                followed = resumed or not self.loose[e] and (
                    self.follows[e] is not None or self.rest[e] is not None or self.waiting[e])
                was = self.follows[e]
                # the model's timer stopped at the row's play call: before
                # the first start, or in or past the frame of the halt of a
                # followed start
                stopped = self.last[e] is None or not self.loose[e] and was is not None \
                    and self.halt_frame(was[3], self.last[e], e) <= f
                self.serial[e] += 1
                if not n and tracked and (followed or ring):
                    # a stop of a followed timer, a row of pass 3b: the
                    # handler and its place stay
                    self.rowing.append((f, e, self.serial[e], False, was))
                    self.follows[e] = None
                    self.waiting[e] = True
                    self.ring[e] = self.loose[e] = self.armed[e] = False
                    continue
                # a stop of a timer the model does not follow leaves a
                # handler of a source that plays once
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
                # the gap the model follows: to a source that plays once; on
                # an effect that defers a start to any other; and otherwise
                # to a square and a source of one row after a source that
                # plays once
                small = self.repeats[e] and not tune.counted[n] and source[3] is not None \
                    and len(source[3]) == 1 and source[2] == 0 and source[1] <= 2
                gap = ctl & 0xE0 != 0xE0 and source is not None and (followed or ring) \
                    and (self.once[e] or self.tracks[e] or small and not ring)
                deferred = ctl & 0x88 == 0x88 and self.defers
                if deferred:
                    self.deferred += 1
                if deferred and not (self.once[e] and ctl & 0xE0 == 0xE0 and stopped):
                    # the core arms a deferred start on a counting timer,
                    # and the checks of the effect pause; on a timer the
                    # model has stopped the start begins at once, and the
                    # model follows it as a start that is not deferred
                    self.loose[e] = self.armed[e] = True
                elif self.once[e] and ctl & 0xE0 == 0xE0 and f + 1 == tune.R == tune.RR:
                    # the last row of a tune that plays once: the advance
                    # writes the frame of the end without the model's
                    # pass, and the frames after it do not read a select
                    self.loose[e] = True
                elif self.once[e] and ctl & 0xE0 == 0xE0:
                    self.pending.append((f, e, n, self.cut[e]))
                elif gap:
                    # the gap, a row of pass 3b
                    self.rowing.append((f, e, self.serial[e], True, was))
                    self.waiting[e] = True
                elif self.once[e]:
                    # the gap on a timer the model does not follow
                    self.later += 1
                    self.loose[e] = True
                else:
                    # the model counts the place of a source that loops
                    # from a start that resets the timer and the place
                    self.ring[e] = self.repeats[e] and ctl & 0xE0 == 0xE0
            elif self.once[e] and cut and not ctl & 0x80 and not count and not self.loose[e]:
                # a recut alone: a stopped timer keeps its cut and its place
                if self.follows[e] is not None:
                    self.refollow(f, e)
            elif self.repeats[e] and self.tracks[e] and cut and not ctl & 0x80 and not count \
                    and (ring or resumed):
                # a recut alone of a source that loops, a row of pass 3b
                self.serial[e] += 1
                self.rowing.append((f, e, self.serial[e], None, None))
                self.waiting[e] = True
                self.ring[e] = self.loose[e] = self.armed[e] = False
            elif self.stop[e] and (ctl & 0x80 or count or cut) and not self.loose[e]:
                # after a stop the handler before it stays: one of a source
                # that loops does not halt the timer, and the record's
                # select is the timer's
                if self.idle[e]:
                    self.later += 1
                    self.loose[e] = True
                else:
                    self.zero += 1
            elif tracked and (ctl & 0x80 or count) and (resumed or not self.loose[e]):
                if self.follows[e] is None and self.rest[e] is None \
                        and not (self.waiting[e] or ring or resumed):
                    # a timer the model does not follow stays so
                    self.later += 1
                    self.loose[e] = True
                    continue
                # a row of pass 3b, which the next head follows (follow)
                self.serial[e] += 1
                self.rowing.append((f, e, self.serial[e], False, self.follows[e]))
                self.follows[e] = None
                self.rest[e] = None
                self.waiting[e] = True
                self.ring[e] = self.loose[e] = self.armed[e] = False
            elif ctl & 0x80 or count:
                self.ring[e] = False    # the model ends the following

    def before(self, f, timers):
        """Before frame f's play call: each select of the model against the
        rig's timer, stopped or counting, and each read of the frame code
        (wrong). A failure's text, or None, the run going on where kept
        reports so. The frame of the end of a tune that plays once and the
        frames after it do not read a select."""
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
        # each resolve of the frame's advance, but one in an effect whose
        # row of the frame starts a source or writes the select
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
        """Frame f's play call in 1/65,536 of a cycle from frame 0's: f
        times L (HostModel places it where the host does)."""
        return f * self.L

    def kept(self, f, e, text, timers):
        """Whether the run goes on past a wrong answer: here it ends."""
        return False

    def halt_frame(self, last, base, e=None):
        """The frame of the halt of a tick at last, of a start in frame
        base of effect e: the first frame whose play call comes after it."""
        return last // self.L + 1

    def edge(self, f, e=None):
        """Where frame f's ticks of effect e begin: at its play call."""
        return self.play_at(f)

    def stop_row(self, n, shape, cut=0):
        """The row that stops the timer of a start of source n under a
        handler of shape (FX_SHAPE) and cut: under a cut 1 to 127 and a
        counted kind, shape 4 to 10, L - F, the rows from row F to row L
        (SPEC.md 1.11.4); R - 1 where the handler counts the rows (a shape
        past 3, the square's 255 among them), and otherwise the first row
        of the source's last column whose marker, bit 7, is set (SPEC.md
        2.1), R - 1 at the latest."""
        _, R, _, columns = self.tune.sources[n]
        if cut and 4 <= shape <= 10:
            first, last = self.tune.cuts[cut - 1]
            return last - first
        if shape > 3:
            return R - 1
        last = columns[-1]
        return next((r for r in range(R - 1) if last[r] & 0x80), R - 1)

    def follow(self, period=None):
        """The starts the model follows whose next frame is prepared, out of
        the head of its advance: the period as the start sets it, and
        period, where the rig fires the ticks, the timer's after the start's
        writes. The rig reads the row that stops the timer off the source
        (stop_row), the model's row where WS_EARLY is set and no cut
        applies; where the select stays on, the model's halt and the source
        it follows are those of that row, and otherwise that row's tick
        comes before the next play call. A failure's text, or None."""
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
            # a source whose last tick is in its first frame halts before
            # the next advance, which clears the mark and the select
            if record["FX_MARK"] != 1 and record["FX_SELECT"] & 7:
                return "frame %d, effect %d: a start the model does not follow, the mark" \
                       " %02X" % (f, e, record["FX_MARK"])
            if period is not None and T != period[e]:
                return "frame %d, effect %d: the model's period %d, and the timer's %d" % (
                    f, e, T, period[e])
            # following counts frames (buffer.S, ymxr_mfol): the first tick T
            # past the start's play call, the row that stops the timer a
            # whole number of periods past it, which the halt's check reads
            # against the timer, and the halt in the first frame whose play
            # call comes after that row's tick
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
        # each head a resolve of recuts leaves, FX_MARK 3, against the
        # refollow after the rows before it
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

    # the core's marks (equates.S): stopped by a row, and a following
    # that has halted
    MARK_STOP, MARK_DONE = 6, 0x10
    # added to a following at a stop whose place and count no row has read
    MARK_LATE = 0x20
    # after a switch, and a source that loops: from a start, from a row
    # and after a switch
    MARK_SWITCH, MARK_LOOP, MARK_LROW, MARK_LSWITCH = 4, 8, 9, 10

    # the most the model's next tick after a row differs from the timer's,
    # in 1/65,536 of a cycle: each select that changes the prescaler on a
    # counting timer scales the fraction of the one before it, by 50 at
    # most, and drops what is below 1
    SCALED = 256

    late = False                        # NearModel: the odd frames' calls late

    def follow_rows(self):
        """The rows of pass 3b (read_row): after the frame's play call, in
        a run that fires the ticks, the rig's timer of each row of the
        frame; then each row whose next head is prepared against that head.
        A counting timer has its following there, FX_MARK 3, or MARK_LROW on
        a source that loops, whose next tick is checked alone, or a halt in
        that frame, FX_MARK 3 and MARK_DONE with the select 0: J
        -FX_FSTOP, T FX_T and its next tick FX_FPH and FX_FPHF plus T past
        the row's play call, f times L, and the halt in the frame after
        its last tick. A recut alone of a source that loops, gap None, is
        such a row, or leaves a mark of a source that loops where the model
        has no row to read. A row that resets the timer and the place of such
        a source is MARK_LOOP, its first tick T past the row's play call, T
        of FX_SELECT and FX_COUNT. A timer the row stops is MARK_STOP, with
        the main counter in FX_FPH and the place in FX_FHALT, or a following
        with MARK_LATE, a stop no row has read, FX_FHALT the frame of the
        stop. Where the rig fires the ticks, the timer's next tick, its
        period and its main counter are the model's, to 1/65,536 of a cycle.
        The rig then follows the model's following: each tick and the halt
        are against the timer (check), and the place the first tick reads,
        which a recut reads (refollow), is on shapes 4 to 10 the row that
        stops the timer less J, plus 1, and on the others FX_RLIM
        complemented. A row
        that leaves stopped a timer that halted before it leaves the
        following halted, FX_MARK with MARK_DONE and the halt in that
        frame or before, and the rig's following as it was. FX_MARK 0 ends
        the following. At a late call, and on a timer whose ticks come past
        the model's, the next tick less the model's is the timer's shift
        from the row on, and a stopped timer's main counter is not checked.
        A failure's text, or None."""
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
                # a timer halted before the row, which the row leaves
                # stopped: the following as it was; FX_FHALT is unwritten
                # where the halt came in the frame after the start
                # (buffer.S, ymxr_mone), and a row that reads a counting
                # timer makes the mark 3
                if after is not None and after[0] != "stop":
                    return "frame %d, effect %d: a row of pass 3b the model leaves halted," \
                           " and the timer's %r" % (f, e, after)
                if on:
                    self.waiting[e] = False
                    self.follows[e] = was
                self.rowed += 1
                continue
            if mark & self.MARK_LATE:
                # a stop the model has not read: the frame of the stop, or of
                # an earlier one on a timer stopped since (rest), and a
                # later row that reads it is against the timer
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
                # a recut that leaves the handler and the place as they are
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
                # FX_FPH 0: a count no row has written (ymxr_minit)
                if after is not None and (after[0] != "stop" or record["FX_FPH"] and not moved
                                          and after[1] != record["FX_FPH"]):
                    return "frame %d, effect %d: a row the model stops, the main counter %d," \
                           " and the timer's %r" % (f, e, record["FX_FPH"], after)
                if on:
                    self.rest[e] = record["FX_FHALT"]
                self.rowed += 1
                continue
            # a row that resets the timer and the place of a source that
            # loops is followed as a start is, MARK_LOOP from the row on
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
                # a source that loops: the next tick alone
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
        """A start in frame f the model reads later (#473, decision 19):
        its following as follow computes it, T the timer's period where the
        rig fires the ticks and otherwise the prescaler times the count in
        the record, kept for the resolve's record (start_read). A failure's
        text, or None."""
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
                del self.later_starts[key]      # this start ends it unread
                self.ended_unread += 1
        self.later_starts[(e, f + 1)] = (f, rows, T, halt, cut, record["FX_SHAPE"])
        self.start_halts[(e, f + 1)] = halt
        self.followed += 1
        self.read_later += 1
        return None

    def select(self, f, e):
        """Effect e's select in the head of frame f; of a start the model
        reads later (#473, decision 19), 0 from the halt start_later
        computes, which a recut moves (refollow). The head's FX_FSTART is s
        + 1, s the frame of the start (emits.S, ETAKES), and stays so where
        the record lists recuts (buffer.S, ymxr_bxsel)."""
        record = self.heads[f][e]
        if self.lazy and record["FX_MARK"] == self.recuts:
            halt = self.start_halts.get((e, record["FX_FSTART"]))
            if halt is not None and f >= halt:
                return 0
        return record["FX_SELECT"]

    def start_read(self, key):
        """The resolve of a start the model reads later against its
        following (later): the period, the row that stops the timer where
        WS_EARLY is set, and the halt; a resolve that ends the following
        halts in the frame after the start. A failure's text, or None."""
        f, rows, T, halt, cut, shape = self.later_starts.pop(key)
        kind, record = self.start_reads.pop(key)
        e = key[0]
        if self.loose[e] and self.last[e] == f:
            return None                 # a row the model does not follow
        if kind == "l":
            return None                 # read as a resolve of recuts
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
        """Frame f's row recuts effect e alone, whose source the model
        follows (#473, stage 2c's rule 2; buffer.S, ymxr_bfol): where the
        model's last tick comes before the frame's play call, f times L, the
        recut is on a stopped timer and leaves the following as it is, and
        so does a recut that leaves the handler running: of cut 0 to cut 0,
        on the handler of a source of one row, and on the square's to cut 0
        or to its two rows. Otherwise the ticks before the play call are k,
        the next reads row p, the first's row plus k, and under the new cut
        F to L, rows 0 to R - 1 under cut 0, the following is of J = k + L -
        p + 1 ticks where F <= p <= L, and k + L - F + 1 otherwise, which
        the next head's record is checked against (follow)."""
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
        """Frame f played and its ticks fired, fired the count by effect:
        each followed effect's ticks in the frame and its halt against the
        model's. A failure's text, or None. A frame runs from its play call
        to the next (play_at), L apart, L as the header defines it (#473,
        decision 11), and a timer's ticks are the model's moved on by its
        shift. A halt is the model's to 1/65,536 of a cycle. A frame's ticks
        of an effect begin at its edge. A switch the ticks perform is in the
        model's frame: the next head's pending byte 0 and its switch in the
        frame after, but where the model left the start pending, $FE, a
        switch it does not predict (buffer.S, ymxr_mpf)."""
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
        """The counts of the runs' models, for a run's summary line."""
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
    """The timer the program stub arms for a rate (BINARIES.md 4.10): the
    prescaler's nibble, the count, 1 to 256, and ticks, the ticks a second.
    ticks is the rate times 1, 2 and on up to 400, or the rate alone above
    that; the timer is the one whose ticks a row are nearest 2,457,600 over
    the rate, the lowest ticks first among equals, then the prescalers in
    the order of their nibbles, then the lower count."""
    _, ticks, nibble, count = min(
        (abs(count * PRESCALER[nibble] * ticks - MFP_CLOCK), ticks, nibble, count)
        for ticks in range(rate, max(rate, 400) + 1, rate)
        for nibble in range(1, 8)
        for count in range(1, 257))
    return nibble, count, ticks


class HostC:
    """The play calls of the program stub from Timer C (-hostc;
    BINARIES.md 4.8, 68k/YMXR_prg.S, timer_c), the timer of stub_timer,
    or with -hostc200 the operating system's clock for every rate. Timer C
    fires every P cycles, the prescaler's divisor times the count, from
    the start. Each tick adds the rate to the accumulator, a word, 0 at
    the start; where the sum is at least ticks the handler subtracts
    ticks and makes a play call, and again while ticks is at most what is
    left. A play call here lasts 0 cycles, so a tick inside one, which
    the busy flag defers, does not arise."""

    def __init__(self, rate, clock=None):
        self.rate = rate
        self.nibble, self.count, self.ticks = clock or stub_timer(rate)
        self.P = PRESCALER[self.nibble] * self.count
        self.calls, self.tick, self.acc = [], 0, 0

    def at(self, f):
        """Frame f's play call in 1/65,536 of a cycle from frame 0's."""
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
    """TickModel under -hostc: the play calls where calls, a HostC,
    places them. A timer's ticks are past the model's by its shift, the
    play call of its last start less that frame times L (started). Each
    wrong answer goes into failures and the run goes on (kept), with the
    model's halt and the timer's in cycles from the play call, below 0
    before it: the model's from f times L, where it follows a source that
    plays once, and the timer's from the host's call, which check fills
    in where the halt is to come. nearest is the halt nearest a play
    call, and the model's nearest to f times L, each (cycles, frame,
    effect)."""

    def __init__(self, m, symbols, tune, calls):
        TickModel.__init__(self, m, symbols, tune)
        self.calls = calls
        self.restarts = [0] * 4
        self.stopped = [None] * 4       # the time of the timer's last halt
        self.answers = [[] for _ in range(4)]   # the answers whose halt is to come
        self.failures = []
        self.nearest = [None, None]

    def play_at(self, f):
        return self.calls.at(f)

    def started(self, f):
        """After frame f's play call: the shift of each timer the call
        starts, the call's time less f times L."""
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


# The cycles between the model's tick and the timer's that -near allows
# where a row and a tick come together (NearModel.slip): a change of the
# prescaler without a reset drops less than a count of each prescaler.
SLACK = 6


class NearModel(TickModel):
    """TickModel under -near (#473, decisions 1 and 28): the core's model
    counts a halt within G of a frame's play call as before that call
    (rule), a frame's ticks of an effect begin past the last tick of the
    effect its call performs (edge), and a timer that a frame's writes
    start at a late call has its ticks past the model's by its shift
    (started), as has one whose prescaler a start made at play changes
    (at_play), one a row changes at a late call or after one
    (follow_rows), and one whose switch the call performs ahead of its tick
    (near_runs). A change of the prescaler scales the shift (scaled). A
    near halt of such a start more than G after its frame's play call
    counts in past_band, and one that falls outside the core's frame and G
    past its call goes into outside."""

    def __init__(self, m, symbols, tune, G, late):
        TickModel.__init__(self, m, symbols, tune)
        self.G = G * 65536
        self.late = late                # the odd frames' calls G / 2 late
        self.calm = set()               # the frames whose call comes on time
        self.ends = {}                  # by frame, by effect, the call, or
                                        # past the last tick it performs
        self.clock = 0                  # the play call the timers' times are from
        self.times = [[] for _ in range(4)]     # the halts since the last check
        self.late_halts = 0
        self.past_band = 0              # a near halt past G after its frame's call
        self.at_plays = 0               # the halts of the starts made at play
        self.outside = []               # (frame, effect, shift in cycles, halt's frame)
        self.ticked = {}                # by effect, the cycles from its last
                                        # tick to the next play call
        self.slipped = []               # (frame, effect)

    def play_at(self, f):
        if self.late and f % 2 and f not in self.calm:
            return f * self.L + self.G // 2
        return f * self.L

    def lateness(self, f):
        """The cycles frame f's play call comes past f times L."""
        return (self.play_at(f) - f * self.L) / 65536.0

    def slip(self, f, at):
        """The rows of frame f on the other side of a tick than the model
        has them, at the cycles of the play call on the timers: a row that
        writes a column of effect e, and a tick of e that comes before the
        call where the model has it after, or after it where the model has
        it before. The model's ticks are the timer's less its shift, against
        f times L; SLACK is the fraction the anchor drops at a change of the
        prescaler. From that row the model counts one tick more or one less
        than the timer, so its next event of e is a tick off, until a start
        at the frame resets the timer and the place."""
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
        """The frame of an event at t of a start in frame base, and whether
        the event is near that frame's play call (buffer.S, ymxr_mnear)."""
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
        """Count the halt at last of a start of effect e in frame base
        whose ticks come shift past the model's, the model's halt in frame
        h: in past_band and in outside."""
        self.late_halts += 1
        t = last + shift
        self.past_band += near and t > self.play_at(h) + self.G
        if not self.play_at(h - 1) <= t <= self.play_at(h) + (self.G if near else -1):
            self.outside.append((base, e, shift / 65536.0, h))

    def at_play(self, f, e, was, restarts):
        """After a deferred start of effect e that frame f's call makes at
        play (buffer.S, ymxr_ptailn), was the timer's control field before
        the call and restarts the count of its starts: where the source
        plays once, the model's halt in the next head against the halt of a
        call f times L past frame 0's. The first tick is a period past that
        call where the start resets the timer, and otherwise the rest of
        the running period at the start's prescaler; the rows from FX_AR to
        the row that stops the timer follow. A call later than that starts
        the timer later, or leaves it another rest to count at the start's
        prescaler, and the halt is then a late start's (late_halt). A
        failure's text, or None."""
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
        # the core's times of the tick and of the rest are whole cycles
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
        """After frame f's writes, wait cycles past its play call, at a tick
        the call finds latched: the shift of each timer they start, restarts
        the counts before them."""
        for e in range(4):
            if self.timers.restarts[e] != restarts[e]:
                self.shift[e] = self.play_at(f) + int(round(wait * 65536)) - f * self.L

    def scaled(self, f, modes, started):
        """After frame f's writes, the shift of each timer whose prescaler
        they change and that they do not start, modes the control fields
        before them: the cycles to its next tick change by the ratio R of
        the prescalers, from the call on the timer and from f times L in
        the model, so a shift S at a call W late is W less W R, and S R."""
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
    """The lines of a run of -ticked with -hostc: the timer of the play
    calls, the ticks from one call to the next, the calls' spread about f
    times L over frames frames and the halts nearest a play call, in
    cycles; then each failure of the model, the first 8 with the advance
    once a frame, and the count with the advance two frames every other
    frame."""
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


# The paths of a tick that ends a pass on a buffered core with the
# deferred start (-passcost), each the label of an instruction the path
# runs: the general handler's halt, which runs into the tail, the
# installer's clear of the count at a deferred start (INSTALL), a one-row
# source's write, which runs into the tail as well, the tail every other
# path that ends a pass branches to (68k/player/ticks.S, PASSEND), a
# square's test of the end of a pass, and copy from frame's add. A tick is
# the path of the first label it runs in this order.
PASS_PATHS = (("halt", r"ymxr_tick\d+b?_halt$"), ("start", r"ymxr_inst\d+_zero$"),
              ("one", r"ymxr_one\d+b?_sel$"), ("tail", r"ymxr_tick\d+b?_padd$"),
              ("square", r"ymxr_sq\d+b?_ptest$"), ("copy", r"ymxr_cx\d+_pass$"))


def pass_paths(m):
    """Hooks on machine m that list in m.paths each path of PASS_PATHS
    an instruction of m runs."""
    m.paths = []
    for name, at in m.symbols.items():
        for path, pattern in PASS_PATHS:
            if re.match(pattern, name):
                def hit(mu, address, size, data, path=path):
                    m.paths.append(path)
                m.mu.hook_add(UC_HOOK_CODE, hit, begin=CODE + at, end=CODE + at)
    m.mu.ctl_flush_tb()


def pass_path(paths):
    """The path of PASS_PATHS a tick ran, the first it lists among
    paths, or "within" for a tick within a pass."""
    return next((path for path, _ in PASS_PATHS if path in paths), "within")


def pass_read(costs):
    """-passcost's figures against performance.md: costs is a set of
    cycles over the plain core's by (path, whether the effect counts its
    passes, whether the tune runs one effect). The lines of the run, a
    line each path the run's ticks leave unmeasured among them, and each
    figure the section reads otherwise than the run."""
    def of(path, counts, alone=None):
        return set().union(*[spent for (p, c, a), spent in costs.items()
                             if p == path and c == counts and alone in (None, a)])
    lines = ["%s on an effect that %s, %s: %s more cycles" % (
        path, "counts its passes" if counts else "branches past the add",
        "one effect" if alone else "two or more", ", ".join(map(str, sorted(spent))))
        for (path, counts, alone), spent in sorted(costs.items())]
    text = read_doc()
    header = "Extra cycles over unbuffered"
    read = list(numbers(text, header, "Pass end"))
    read.extend(numbers(text, "Special cases", "Pass end with one effect counting"))
    for label in ("One-row source", "Halt", "Square row 1", "Copy from frame"):
        read.extend(numbers(text, header, label))
    read.extend(numbers(text, "Special cases", "Clear count on deferred start"))
    stale = []
    for name, spent, figure in (
            ("the tail past the add", of("tail", False), {read[0]}),
            ("the tail counted", of("tail", True, False), {read[1]}),
            ("the tail counted in a tune of one effect", of("tail", True, True), {read[2]}),
            ("a one-row source's tick past the add", of("one", False), {read[3]}),
            ("a one-row source's tick counted", of("one", True), {read[4]}),
            ("a halt past the add", of("halt", False), {read[5]}),
            ("a halt counted", of("halt", True, False), {read[6]}),
            ("a square past the add", of("square", False), {read[7]}),
            ("a square counted", of("square", True), {read[7], read[8]}),
            ("a tick of copy from frame past the add", of("copy", False), {read[9]}),
            ("a tick of copy from frame counted", of("copy", True), {read[10]}),
            ("a tick that makes a deferred start", of("start", True) | of("start", False),
             {read[11]}),
            ("a tick within a pass", of("within", False) | of("within", True), {0})):
        if spent and spent != figure:
            stale.append("performance.md reads %s as %s more cycles, and the rig counts %s" % (
                name, sorted(figure), sorted(spent)))
        elif not spent:
            lines.append("%s: unmeasured" % name)
    return lines, stale


def ticked_runs(names):
    """The buffered player against the plain player with the ticks fired
    (-ticked), checks 1, 2 and 4 of #473. For each tune, two runs on a ring
    of BUFFERED_AHEAD frames: the advance once a frame, and the advance
    for two frames every other frame. A run fills the ring, then each frame
    the advance, play on both, and each tick due in the frame on both, in
    the order of the timers the plain player programs. Each play call and
    each tick writes the chip and the MFP as the other machine; each
    eighth frame the slot's first long is the address of its register
    block, and a value the rig writes into the block reaches the chip at
    play; no advance reads or writes the chip, the MFP or a timer's vector;
    and no play call finds the ring empty. In a tune that syncs a voice, a
    cycle counter on each machine, and each sync of a play call or a tick
    has the gaps between its writes of the plain player, the gap from the
    select's write at a start included (sync_gaps). A tune that plays once
    plays on past its end: from the frame of the end each play call
    reports -1 on both and leaves every register as it is (SPEC.md 4.6),
    and the timers running at the end tick on.

    With -hostc the play calls come where the program stub's Timer C
    handler makes them (HostC), and the header's L is 0, or L0 with
    -hostcl. Each wrong answer of the model is listed with the model's
    halt and the timer's in cycles from the play call, and fails the
    tune; a run reports the timer and the spread of the play calls about
    f times L."""
    sys.path.insert(0, os.path.join(DTX_REPO, "68k", "test", "emu"))
    import test_dtx
    with_movep(test_dtx)
    builds = buffered_builds()
    work = tempfile.mkdtemp(prefix="ymxr-ticked")
    played, ticks, patched, failed, left, synced, started = 0, 0, 0, [], 0, 0, 0
    models, past = [], 0
    most = buffered_frames()
    # each player's write of the select at a start, then write 1
    # SSTART_CYCLES later (sync.S, ymxr_ssel and ymxr_pss), which a link
    # leaves out where no source starts on a target of a sync

    def gaps_of(one, other):
        sel = (CODE + one.symbols["ymxr_ssel"], CODE + one.symbols["ymxr_srds"])
        pss = (CODE + other.symbols["ymxr_pss"], CODE + other.symbols["ymxr_srds"]) \
            if "ymxr_pss" in other.symbols else (0, 0)
        return (sync_gaps(one, lambda at: sel[0] <= at < sel[1]),
                sync_gaps(other, lambda at: pss[0] <= at < pss[1]))

    def tune_run(path, work):
        """The two runs of a tune: the counts it adds, the names it fails,
        its models and the costs of its ticks."""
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
                mask = other.word(CODE + buffered[1]["ymxr_k_defer"]) \
                    if tune.effects & 0x10 else 0
                alone = bin(tune.effects & 0x0F).count("1") == 1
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
                    one.interrupt(TIMER[i]["vector"])
                    other.interrupt(TIMER[i]["vector"])
                    if costing:
                        for m in (one, other):
                            m.counter._settle(None)
                        spent = [m.counter.cycles - b for m, b in zip((one, other), before)]
                        costs.setdefault((pass_path(other.paths), bool(mask >> i & 1), alone),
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


# The labels of the level drops of the tick handlers (68k/player/ticks.S),
# and for each table of symbols the drops' names and offsets (drop_ends).
DROP_LABEL = re.compile(r"ymxr_\w+_p?sr$")
_DROPS = {}


def drop_ends(m):
    """The path of each tick past its level drop on machine m after init
    (SPEC.md 5.1.2): from each drop init left in a handler, a move.w
    #$2500,sr at a label of DROP_LABEL, the instructions to the handler's
    end, through each branch. Each is the other end of the monitor's mark,
    the end of interrupt, a nop, a branch, the rte, or the jmp init writes
    over it to a callback, so a frame that nests after the drop reads each
    place and pass count as after the rte. Returns a fault for each drop
    whose path runs another instruction: the drop's label, the
    instruction's first word and its address."""
    kept = _DROPS.get(id(m.symbols))
    if kept is None or kept[0] is not m.symbols:
        kept = (m.symbols, sorted((at, name) for name, at in m.symbols.items()
                                  if DROP_LABEL.match(name)))
        _DROPS[id(m.symbols)] = kept
    faults = []
    for at, name in kept[1]:
        pc = CODE + at
        if m.long(pc) != 0x46FC2500:
            continue                    # the two nops init writes
        pc += 4
        for _ in range(32):
            op = m.word(pc)
            if op in (0x4E73, 0x4EF9):  # the rte, or a callback's jmp
                break
            if op == 0x4E71:            # a nop
                pc += 2
            elif op == 0x0A78 and m.word(pc + 4) == PALETTE & 0xFFFF:
                pc += 6                 # the mark's other end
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
    """Whether the instruction of opcode op writes the status register: a
    move to it, an ori, andi or eori to it, an rte or a stop."""
    return op & 0xFFC0 == 0x46C0 or op in (0x007C, 0x027C, 0x0A7C, 0x4E73, 0x4E72)


def reads_flags(op):
    """Whether the instruction of opcode op reads the condition codes or
    jumps through a register: a Bcc, a DBcc or Scc, an instruction that
    reads X (addx, subx, negx, abcd, sbcd, nbcd, roxl, roxr), a move from
    the status register, a jmp or a jsr. -timed stops a run before
    another instruction (TimedTicks.code)."""
    return (op & 0xF000 == 0x6000 and op >> 8 & 0xF >= 2) or op & 0xF0C0 == 0x50C0 \
        or op & 0xB130 == 0x9100 or op & 0xFF00 == 0x4000 or op & 0xB1F0 == 0x8100 \
        or op & 0xFFC0 in (0x4800, 0x40C0, 0x4EC0, 0x4E80) or op & 0xF018 == 0xE010 \
        or op & 0xFEC0 == 0xE4C0


class TimedTicks:
    """-timed: machine m's timers fired at the CPU cycle of each write, as
    DTX's cycle counter counts the cycles (CyclesOn), at MFP_PER_CPU MFP
    cycles a CPU cycle. A play call starts at its frame's time. A tick due
    inside the call fires at the first instruction at or past its time
    where the interrupt mask is under 6, the 44 cycles of the exception
    before its handler and the 20 of its rte after; each MFP write of the
    call or of a tick falls on the timers at its cycle. After the call the
    ticks due before the next frame fire at their times, each after the
    rte of the one before. Each frame leaves the call's writes in order and
    each tick: its effect, its chip writes, its MFP writes, and how many of
    the call's writes come before it. In a core that copies from frame it
    leaves the call's stores of frame values too, and those before each
    tick inside the call."""

    def __init__(self, module, m, timers):
        CyclesOn(module).attach(m)
        # the call's stores of frame values, in order: each the key (the
        # handler's immediate or not, the register), the address, the value
        # and the count of the call's writes before it; and the keys of
        # those before each tick inside the call
        self.values, self.seen = [], []
        if "ymxr_cx0" in m.symbols:
            for name, size in (("ymxr_fv", 14 * m.symbols["FV_STRIDE"]),
                               ("ymxr_cx0", 4 * m.symbols["CX_SIZE"])):
                at = CODE + m.symbols[name]
                m.mu.hook_add(UC_HOOK_MEM_WRITE, self.valued, at, begin=at, end=at + size - 1)
        self.m, self.timers, self.c = m, timers, m.counter
        self.base, self.at = 0.0, 0     # the time at a count of cycles
        self.next = None                # the soonest tick's time
        self.calling = self.firing = self.masked = self.wrote_sr = False
        self.ticks, self.inside = [], 0
        # the bits of IERA, IERB, IMRA and IMRB each MFP write of the call
        # changes, by its place in the call's writes
        self.changes = {}
        m.timers = timers
        m.clock, m.on_mfp, m.between = self.now, self.wrote, self.between
        m.mu.hook_add(UC_HOOK_CODE, self.code)
        self.soonest()

    def valued(self, mu, access, address, size, value, low):
        """A store of a byte to the frame values at ymxr_fv, whose stride
        is FV_STRIDE, or to an immediate of a handler of copy from frame,
        two bytes past its register, by the call."""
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
        """Each instruction of a play call: a stop where a tick is due and
        the mask is to be read, which between reads outside the run."""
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
        """The run stopped at at for a tick: fired where the mask is under
        6, and otherwise left due until an instruction writes the status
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
        """Effect i's tick at time, inside a call after `before` of its
        writes or after it: its writes left out of the call's."""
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
        """Frame's play call: its result, the call's writes in m.timed."""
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
        """The ticks due from the end of the call to the next frame, at
        clocks; the call's writes are m.timed until the first."""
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
        """Effect i's tick at time, after the call and its `before`
        writes."""
        m = self.m
        m._tick_out.write(STACK + 0x8000, 0x2000, DONE)
        m.psg, m.mfp, m.stray, m.timed = [], [], [], []
        self.fire(i, time, before)

    def frame(self, clocks):
        """A frame, the call and the ticks up to the next, as a Play."""
        result = self.play()
        inside = len(self.ticks)
        return Play(result, self.after(clocks), self.ticks, inside, self.changes, self.values,
                    self.seen)


# A frame a player played (TimedTicks.frame): the call's result, its writes,
# each tick as (effect, chip writes, MFP writes, the count of the call's
# writes before it), how many of the ticks fell inside the call, the bits
# the MFP writes of the call change, the call's stores of frame values and
# the keys of those before each tick inside the call.
Play = collections.namedtuple("Play", "result writes ticks inside changes values seen")


def same_play(one, other):
    """Whether two plays of a frame make the same writes in one order."""
    return one[:3] == other[:3]


class PlacedTicks(TimedTicks):
    """-timed's plain player: TimedTicks, and a frame played again with each
    tick where another play of the frame has it among the call's writes
    (SPEC.md 4.2.1). Between two writes of the call a tick has a place at
    the first instruction at an interrupt mask under 6, and one after each
    store to a vector or to the player's code, which has the operands of
    the ticks.

    From step 4 of the frame on a frame value can become the row's at any
    point before its register's write (SPEC.md 4.4), so each tick of a
    placed play reads the frame values the other play's tick had: the
    stores this player makes later in the call are made before the tick
    (early)."""

    def __init__(self, module, m, timers):
        super().__init__(module, m, timers)
        self.due = None         # in a placed play, the ticks to come, each
                                # with the count of places it passes over
                                # and the frame values set before it
        self.row = []           # the frame's stores of frame values
        self.stores = self.passed = 0
        self.spot = None        # the place the call stopped at last
        m.mu.hook_add(UC_HOOK_MEM_WRITE, self.stored, begin=0, end=CODE + m.size - 1)

    def stored(self, mu, access, address, size, value, data):
        if self.m.rte_at is None:
            self.stores += 1

    def code(self, mu, address, size, data):
        """In a placed play, a stop at each place between the two writes of
        the next tick; the mask is read outside the run (between)."""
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
        """The row's frame values of the keys in seen, each the call has yet
        to store, stored now, where the call has made the writes before its
        step 4: those before its first store of a frame value."""
        if not self.row or len(self.m.timed) < self.row[0][3]:
            return
        done = {key for key, *_ in self.values}
        for key, address, value, _ in self.row:
            if key in seen and key not in done:
                self.m.mu.mem_write(address, bytes([value]))

    def again(self, past):
        """The frame of past (PastFrame) played from the machine as it is,
        each tick where past.play has it: the Play. A tick of a stopped
        timer, and one between two writes the call makes in one window at
        interrupt level 7, is in the Play with None for its writes."""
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
        """The machine at the end of a frame, for back."""
        m = self.m
        return ([(low, bytes(m.mu.mem_read(low, high - low + 1)))
                 for low, high, _ in m.mu.mem_regions()], m.select, list(m.regs),
                self.timers.keep())

    def back(self, kept):
        """The machine as keep found it, its code translated again."""
        m = self.m
        memory, m.select, regs, timers = kept
        for low, data in memory:
            m.mu.mem_write(low, data)
        m.mu.ctl_flush_tb()
        m.regs = list(regs)
        m.stale, self.c.pending = False, None
        self.follow(timers)

    def follow(self, timers):
        """The timers as another machine's, from keep of Timers."""
        self.timers.back(timers)
        self.soonest()

    def replay(self, past, n):
        """The frames of past from the n-th on, played again from the start
        of the n-th: None where each is its play, and otherwise the number
        of the first that differs and that play."""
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
        """replay with the first tick of the n-th frame that differs from
        its play at its next place, until the ticks inside the call are
        those of the play: None where the frames come back, and otherwise
        the first play that differs, the one with that tick at its first
        place where each place of the tick differs."""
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
            if one.placed <= tick:          # past the last place of the call
                one.over = before
                return found
            one.over = {**one.over, tick: one.over.get(tick, 0) + 1}

    def placed(self, past):
        """The last frame of past played again with each tick where its play
        has it (matched): None where that play comes back, and otherwise
        the play that differs. Where it differs, one tick moves to another
        place between its two writes. Where no place of a tick brings the
        play back, the frame before it is played again in the same way,
        and then each frame before that one: a tick on either side of a
        start or of a recut can write the same and leave the next tick
        another row."""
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
                        break           # past the last place of the call
            one.over = before
        return first


class PastFrame:
    """A frame of -timed: the plain player at its start (PlacedTicks.keep)
    and its stores of the row's frame values, the buffered player's Play of
    it and timers after it, and the count of places each tick of a placed
    play passes over, by its number."""

    def __init__(self, start, row, play, timers):
        self.start, self.row, self.play, self.timers = start, row, play, timers
        self.over, self.placed = {}, 0


def timed_text(writes):
    """Chip and MFP writes in short: R9=128 for a chip register, $FA1B=0
    for an MFP register."""
    return " ".join("R%d=%d" % (w[1], w[2]) if w[0] == "psg" else "$%X=%d" % (w[1] & 0xFFFF, w[2])
                    for w in writes[:8]) + (" ..." if len(writes) > 8 else "")


TIMER_NAMES = "ADBC"
# -timed's lines a tune for the orders SPEC.md 4.2.1 allows: 0, or the
# count after -timed (-timed8)
TIMED_LINES = 0
# the frames -timed goes back to for a tick's place (PlacedTicks.placed)
TIMED_PAST = 8


def timed_acts(i, play):
    """The places of the MFP writes of a play's call that act on effect i's
    timer: its control and data registers, and IERA, IERB, IMRA or IMRB
    where the write changes its bit."""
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
    """Where the order of two plays of a frame differs, in words: the
    writes of the call, and of each effect the first tick that writes other
    values or is on the other side of a write that meets it. A write meets
    a tick where it acts on the tick's timer or is to a chip register the
    tick writes. A tick of one play alone is a line where a write that
    meets it comes after it; otherwise the other play has it past the
    frame's end."""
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
    """A fault in words: the first tick of the placed play that differs
    from the buffered player's, and the writes of the call."""
    lines = []
    for n, (a, b) in enumerate(zip(placed.ticks, buffered.ticks)):
        if a != b:
            lines.append("Timer %s, tick %d: %s, against %s in the plain player" % (
                TIMER_NAMES[b[0]], sum(e == b[0] for e, *_ in buffered.ticks[:n + 1]),
                tick_text(buffered, b), tick_text(placed, a)))
            break
    return lines + write_lines(placed, buffered)


def write_lines(plain, buffered):
    """The writes of two plays' calls from the first that differs, in
    words, in a list."""
    if (plain.result, plain.writes) == (buffered.result, buffered.writes):
        return []
    k = next((k for k, (a, b) in enumerate(zip(plain.writes, buffered.writes)) if a != b),
             min(len(plain.writes), len(buffered.writes)))
    return ["the call's writes from write %d on: %s, against %s in the plain player" % (
        k + 1, timed_text(buffered.writes[k:]) or "none", timed_text(plain.writes[k:]) or "none")]


def tick_text(play, tick):
    """A tick's writes and its place among the writes of the call."""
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
    """-timed: the buffered player with each tick at the CPU cycle of its
    writes, the advance once a frame (TimedTicks), against the plain
    player. The timers of the two are at the same counts at the start of
    each frame. The plain player plays the frame with each tick at the
    cycle of its writes. Where that play makes the writes of the call and
    of the ticks in another order than the buffered player, or other
    writes, the plain player plays the frame again, with each tick between
    the two writes of the call where the buffered player had it
    (PlacedTicks). Where that play makes the buffered player's writes,
    SPEC.md 4.2.1 allows the order and the frame passes; -timedN lists the
    first N such frames of a tune. Otherwise the frame is a fault: the run
    reports the tick, its writes and its place among the writes of the
    call in each player, and goes on to the next tune. The tunes of
    sweep_cases come last, each at its frame length (host_length)."""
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
    """-masked: the stretches of machine m's run at an interrupt mask of
    6 or more, as the cycle counter of TimedTicks counts them, the MFP's
    interrupts masked: each from the instruction after the one that
    raises the mask, or a tick's handler, to the end of the instruction
    that lowers it, the rte's cycles with a tick's. The mask is read off
    the status register at each start of a run and at a tick's end, and
    is computed from each instruction that writes the register before it
    runs, as a hook must not read the register (DTX's counter). The
    longest stretch of the tune is kept, and the longest since the last
    frame with the cycles of each instruction in it by its address."""

    def __init__(self, m):
        self.m, self.c = m, m.counter
        self.mask, self.since, self.start = 0, None, None
        self.longest, self.at = 0, None
        self.after = None               # (the writer's address, its mask)
        self.parts = None
        self.most = (0, None, {})       # the frame's: cycles, start, parts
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
        """The longest stretch since the last call, its cycles, its start
        and its parts, and the count of the next frame started."""
        most, self.most = self.most, (0, None, {})
        return most

    def sync(self, at=None):
        """The mask off the status register, outside a hook, before the
        instruction at at."""
        self.after = None
        self.set(self.m.status() >> 8 & 7, at)

    def step(self, next_pc, done=None, n=0):
        """From the counter's settle, before the instruction at next_pc,
        the instruction at done settled at n cycles: done's cycles in the
        stretch it ran in, the mask a writer of the register left, once it
        ran, and the mask the one at next_pc leaves, where it writes the
        register."""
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
        """The mask the instruction op at at leaves, from the registers and
        memory before it runs."""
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
        """The global label of the core before address at and the bytes
        past it, or "outside the core"."""
        at -= CODE
        if not 0 <= at < len(self.m.code):
            return "outside the core"
        name, v = max(((k, v) for k, v in symbols.items() if k in symbols.text and v <= at
                       and not k.startswith(".")), key=lambda q: q[1], default=("$0", 0))
        return "%s+%d" % (name, at - v)

    def where(self, symbols, at=-1):
        """The start of the longest stretch of the tune, or at, as the
        global label before it and the bytes past it."""
        at = self.at if at == -1 else at
        return "-" if at is None else self.label(at, symbols)

    def parts_of(self, stretch, symbols, most=6):
        """The cycles of a stretch of frame() by the global label of each
        instruction, the largest first, `most` of them: code outside the
        core as one, and the rte of a tick and the exception, which the
        counter adds between instructions, as "between"."""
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
    """-masked: the plain player and the buffered player each with its
    ticks at the CPU cycle of its writes (TimedTicks), the advance once a
    frame, and the longest stretch of each machine at an interrupt mask
    of 6 or more in each frame (Levels): in the plain player the frame
    code's windows and the handlers, in the buffered player also the
    advance. A frame is the advance, the play call and the ticks up to the
    next frame. A tune fails where the buffered player's longest stretch
    of a frame is longer than the plain player's of the same frame by
    more than MASKED_SLACK cycles; the count of such frames follows, the
    count of the frames longer by MASKED_SLACK or less, and the frame
    where the buffered player's is longest past the plain player's, each
    stretch by label."""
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
    """test_dtx's cycle counter on machine m from start to stop alone, its
    hook added at start and deleted at stop, the translated blocks dropped
    each time so that they call it; and the cycles spent at the addresses
    from lo to hi (-near: the cost of the play call)."""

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
        """The cycles and the cycles from lo to hi before the instruction
        at address, from a code hook there."""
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
    """-near's line of the play call's cycles in the frames with a test,
    by case, and of A's parts: each case's count, its most and its mean."""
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
    """-ticked with -near (#473, decisions 1 and 28): G in the ring's
    header, so the core's model counts an event within G of a frame's play
    call before that call and the frame tests it at the head of its code.
    The runs of ticked_runs, with these changes. Each machine has separate
    timers, each from the writes of its machine. The buffered call never
    stops: where a test finds its event to come, the core performs it at
    once (buffer.S, ymxr_pnact). The plain machine has the event's ticks
    before its call, as the plain player whose ticks came up to G earlier:
    a halt's ticks at the call, its timer timing out there, and a switch's
    ticks at their times, the installer's writes of the timer with them,
    the timer's later ticks where the model puts them. The two calls'
    writes are compared: the chip's in order; the MFP's of the frame in
    order; and those of the ticks the call performs in order, or as
    multisets where the core makes the installer's writes at play, the
    writes the core leaves to the late routine left out. The writes of A
    (the mask bit, the drop of a latched tick, a halt's count, and the
    start of a timer on the count it reloads) are left out. The ticks after the calls fire on both machines in time order,
    each at the same time on both, and a timeout of the buffered timer
    whose vector is the effect's late routine fires there alone: it leaves
    the chip's registers as they are, and at its last timeout makes the
    installer's writes the plain machine made. A halt performed at the
    call is at the plain machine's halt to the model, which is at most G
    past the call. The core's count of A's acts is the rig's. A frame's
    check comes after the next frame's call, and its ticks of an effect
    begin past the last tick of the effect the call performed
    (NearModel.edge).

    With -nearj the odd frames' calls come G / 2 late, but a frame whose
    arming writes the hook without the test (ymxr_ptail). With -neara every
    second frame whose test finds its event to come, the event of one
    effect, its timer's next tick within G, and the frame without an
    arming's tick kept, has that tick latched: the ticks before it fire on
    both machines, the call comes at the tick, at level 6, and A drops and
    runs it; the plain machine has the tick before its call. A frame with a
    tick before that one on an effect of an arming keeps its call. Without
    -neara the first such frame is called at level 6, the event to come.

    Where the frame's row writes the effect's timer or vector, or the frame
    tests its halt, the call makes the installer's writes at play
    (ymxr_pnatonce), and the ticks of the switch are the plain machine's at
    the call, its timer timing out there. The timer's later ticks come
    before the model's by the switch's tick less the call, to the end of
    the timer's run or a start that resets it (#479): the rig keeps those
    cycles as the timer's shift, and a run on time fails where a timer the
    model follows has another shift. A change of the prescaler scales the
    shift (NearModel.scaled). The run reports the most cycles of one
    switch.

    Where an arming's tail is ymxr_ptailn, the tick of its effect that ends
    the pass, from G before the planned time of the call on, fires on the
    buffered machine at its time and on the plain machine after the call:
    the test of the effect's pass count (WS_NPASS) against m_s, the count
    once the tick has run, finds the tick come (WS_NARM, the start made at
    play), the writes then compared as multisets and the control registers
    after them. A frame has a test an arming, each with a tick of its
    effect. The tick's writes fall at its time on both timers. With -neart
    every second such tick, of a frame with one such arming, is latched at
    the call instead: the call finds the pass count short of m_s, and its
    arming writes the hook; the buffered machine runs the tick as the call
    returns, through the vector the call leaves, the plain machine runs it
    after its call, and the two write alike.

    A deferred start the call makes at play, of a source that plays once,
    has the model's halt checked against the halt of a call on time
    (NearModel.at_play).

    A start whose writes come late has its halt measured against the core's
    frame and G past its call (NearModel.outside), and so has a start made
    at play that changes the prescaler of a timer it leaves running. A row
    that comes on the other side of a tick of its timer than the model has
    it leaves the model a tick off (NearModel.slip). A failure after either
    ends the tune's run without failing it, and the run reports it.

    The run prints the play call's cycles in the frames with a test
    (near_cost): where the event is done, where the tests act with one
    run each or more, and where the tick is latched; of a halt and of a
    switch of one run, the cycles of A's code and of the run; and the
    late routine at the timer's tick, with the interrupt's entry and rte
    (ENTRY)."""
    sys.path.insert(0, os.path.join(DTX_REPO, "68k", "test", "emu"))
    import test_dtx
    with_movep(test_dtx)
    builds = buffered_builds()
    work = tempfile.mkdtemp(prefix="ymxr-near")
    G, late, acts, tails = NEAR
    played, ticks, failed, left, past = 0, 0, [], 0, 0
    farthest = 0.0                      # a switch the call makes: its tick less the call
    n = dict(tested=0, acting=0, performed=0, latched=0, before=0, level6=0, late=0,
             routines=0, multisets=0, tails=0, started=0, calm=0, explained=0, once=0,
             shared=0, caught=0)
    models, explained = [], []
    by_effect = [0, 0, 0, 0]            # the late routines by effect
    cost = {k: [] for k in ("done", "one", "more", "latched", "halt code", "halt run",
                            "switch code", "switch run", "late", "off")}
    cost["tests"] = {}                  # the frames of one run each, by tests acting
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
            other.isr_zero()
            other.rte_call = True
            latch = other.pending_bits()
            apart, ends = [], []

            def mine(mu, address, size, data):
                apart.append(len(other.mfp))

            def end(mu, address, size, data):
                ends.append((len(other.psg), len(other.mfp) + 1))
            for label in ("ymxr_pnmask", "ymxr_pndrop", "ymxr_pnload", "ymxr_pnback",
                          "ymxr_pnstop", "ymxr_pnfall", "ymxr_pncount", "ymxr_pnstart"):
                if label in s:              # the last four with the deferred start
                    other.mu.hook_add(UC_HOOK_CODE, mine, begin=CODE + s[label],
                                      end=CODE + s[label])
            other.mu.hook_add(UC_HOOK_CODE, end, begin=CODE + s["ymxr_pnback"],
                              end=CODE + s["ymxr_pnback"])
            # the cost of the play call: A's code is ymxr_pntest and
            # ymxr_pnact, and its run the cycles elsewhere from the entry
            # of ymxr_pnact to ymxr_pnback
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
            # an effect's installer and its late routine, which a link leaves
            # out where the effect defers no start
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
                # m_s by effect of the frame's armings that test the count
                found, at = {}, c.find(tailn) if tailn else -1
                while at >= 0:
                    if at % 2 == 0:
                        found[c[at + 26] >> 3] = c[at + 27]
                    at = c.find(tailn, at + 1)
                return found

            def passes(e):
                return other.byte(npass + (TIMER[e]["vector"] >> 2 & 9))

            def to_come(m, kind, e):
                # whether machine m's event of a test is still to come
                t = TIMER[e]
                if kind == "h":
                    return bool(m.byte(t["ctrl"]) & 7 << t["shift"])
                return m.long(t["vector"]) != m.long(armed_of[4 * (m is other) + e])

            def timer_writes(e, writes):
                # the writes of effect e's control, data and pending
                # registers: an installer's, which the core can leave to
                # the late routine
                t = TIMER[e]
                return [w for w in writes if w[0] in (t["ctrl"], t["data"], t["ier"] + 4)]

            def shared_free(writes, pending):
                # Timers C and D share a control register: the bits of an
                # effect whose installer's writes come from the late
                # routine differ on the two machines until its last timeout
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
            near_tails = 0                  # the ticks of an arming's tail, for -neart
            due = {}                        # by effect, the late routine's writes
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
                # the armings whose tick has come, and the tick latched at
                # the call
                caught = next((e for e, _, _, held in kept if held), None)
                came = [e for e, m_s in armt.items() if (passes(e) - m_s) & 0xFF < 128]
                if caught is None and sorted(came) != sorted({e for e, _, _, _ in kept}):
                    wrote = "frame %d: the pass counts have the ticks of effects %r come, and" \
                        " the rig %r" % (frame, sorted(came), sorted({k[0] for k in kept}))
                    break
                # the call at the play call, or with -neara at the tick of
                # the event's effect, which it finds latched, the ticks
                # before it fired on both machines first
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
                # the plain machine's ticks of each event, the first latched
                event_psg, event_mfp, later, last = [], [], {}, {}
                halts, runs_all = {}, 0
                # by effect, the tick of a switch whose writes the call
                # makes: from the test, or the latched tick at its time
                moved = {}
                for k, e, v in acting:
                    runs, time = 0, 0.0
                    # the last cycle of the event's tick: G past the call,
                    # and the timer's shift past the model's ticks
                    bound = at + G + max(0.0, model.shift[e] / 65536.0)
                    while to_come(one, k, e):
                        if runs == 32:
                            wrote = "frame %d, effect %d: the event past 32 ticks" % (frame, e)
                            break
                        if latched == e and runs == 0:
                            assert tr.fire_next(e, at + 1)
                            time = tr.now
                        elif k == "h" or v:
                            # the tick's time before it moves to the call:
                            # a halt's, or a switch's whose installer's
                            # writes the call makes, the timer of both
                            # machines then started at the call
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
                        # the ticks after a switch whose writes the call
                        # makes come past the call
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
                # each halt the call made is the plain machine's to the
                # model, at most G past the call; a handler the model
                # does not follow halts at an instruction it does not read
                for e, time in halts.items():
                    if model.times[e]:
                        model.times[e][-1] = model.clock + int(round(time * 65536))
                # the frame's ticks begin at its call, and past the last
                # tick of an effect the call performs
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
                modes = list(tr.mode)           # past the ticks of the call's events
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
                # the bits shared_free leaves out: those of a timer whose
                # switch is to come keep their value from before the call,
                # since the late routine writes the switch's select at the
                # timer's tick, up to G past the call (#473, decision 28)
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
                    # the control registers: a data register reads the
                    # timer's count (Machine._count), the two cores have
                    # their handlers at other addresses, and the ticks
                    # after the frame read the handler a vector selects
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
                # the late routines the call aimed a vector at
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
                    # the tick latched at the call: the buffered machine
                    # runs it as the call returns, through the vector the
                    # call leaves, where the call did not drop it; the
                    # plain machine has it after its call, the start then
                    # pending, and the switch at that tick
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
                # a switch whose writes the call makes, on a timer the
                # frame's writes leave running: its ticks come before the
                # model's by the switch's tick less the call
                for e, time in moved.items():
                    farthest = max(farthest, time - at)
                    if tr.restarts[e] == again[e]:
                        model.shift[e] = before[e] + int(round((at - time) * 65536))
                model.scaled(frame, modes, [a != b for a, b in zip(tr.restarts, again)])
                wrote = model.follow([tr.period(e) for e in range(4)])
                if wrote:
                    break
                # the next frame: its call on time where its arming writes
                # the hook without the test, and the tick of an arming's
                # ymxr_ptailn kept for the plain machine's call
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
                    # the planned time of the next call is f times L past
                    # frame 0's, and the call comes there or late
                    past_plan = tb.now - (clocks - model.lateness(frame + 1))
                    near_tail = i in armt and past_plan >= -G
                    model.ticked[i] = clocks - tb.now
                    fired[i] += 1
                    if near_tail and tails and len(armt) == 1 and not kept:
                        near_tails += 1
                        if near_tails % 2 == 0:
                            # with -neart the tick latched: the call finds
                            # the pass count short of m_s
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


# The cycles past decision 2's bound that a tune of -split counts as
# within it, on average and at most (#473, decision 21): SPLIT_TOLERANCE
# cycles or SPLIT_SHARE percent of the bound, the larger.
SPLIT_TOLERANCE = 100
SPLIT_SHARE = 10
# A tune's tolerance on average in cycles, in place of those two.
SPLIT_TUNES = {"cuts": 153}


def split_tolerance(allowed, name=None):
    """The cycles past a bound of allowed cycles that -split counts as
    within it: SPLIT_TUNES's of the tune name, or SPLIT_TOLERANCE or
    SPLIT_SHARE percent of allowed, the larger."""
    return SPLIT_TUNES.get(name) or max(SPLIT_TOLERANCE, allowed * SPLIT_SHARE / 100.0)


# The tune of -split's F where the tunes a run checks have no frame
# without code and without a register write, built once a run
# (split_reference).
_SPLIT_REFERENCE = []


def split_reference():
    """A tune whose row 0 writes the mixer and whose 15 rows after it write
    no register and run no effect: each frame past row 0 plays without
    code and without a register write, which -split measures F on."""
    if not _SPLIT_REFERENCE:
        tune = effects_tune("frames without a write", 16, [], {})
        _SPLIT_REFERENCE.append(built("frames-without-a-write", tune)[0])
    return _SPLIT_REFERENCE[0]


def split_tune(path, work, plain, buffered, test_dtx):
    """-split of the tune at path, buffered_frames frames at most, the
    advance a frame before each play call: the cycles of the plain call,
    of the advance and of the play call, a list each, a frame an entry, and
    the cost over the plain call of each frame without code and without a
    register write in both cores, and the cycles of the play call in each
    frame whose code begins with a test of an event near its start (#473,
    decision 28); or the reason buffered_pair leaves the tune out. A frame
    of the plain core is without code where its call
    leaves the registers of the chip and the MFP, the vectors and the core
    as they are: with no tick fired, a timer whose halt following has
    passed runs on in the plain core, and its frame code then writes the
    handler (a recut, for one) where the buffered core's slot has no
    code."""
    pair = buffered_pair(path, work, plain, buffered, 1)
    if isinstance(pair, str):
        return pair
    _, one, other = pair
    plain, buffered = (one.code, one.symbols), (other.code, other.symbols)
    watch = Advances(other, buffered[1])
    if NEAR is not None:
        other.isr_zero()                # no tick is in service or latched
        other.pending_bits()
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
    """The cycles of the buffered player's advance and play call against
    the plain play call (-split), check 3 of #473, in the emulated 68000
    with no tick fired: the tunes buffered_names reads, or the tunes named,
    buffered_frames frames at most, the advance a frame before each play
    call. With -hostc the header's L is 0, or L0 with -hostcl; a run
    fires no tick, so the play calls' times leave the cycles as they are.
    A line a tune: the plain call's cycles on average and at most, the
    advance's, the play call's, and the two together over the plain call,
    on average and at most. Then F, decision 2's allowance, the least cost
    over the plain call of a frame without code and without a register
    write, on the tunes or, where they have no such frame, on the tune of
    split_reference; with -near the play call at most and on average in
    the frames whose code begins with a test, each of which performs its
    event at play; and each tune whose advance and play call cost more
    than F + 25% of the plain call on average or F + 40% at most: past it
    by split_tolerance of the bound or fewer, a separate line within the
    tolerance, and past it by more, a failure of the run. Last, a line of
    each tune as performance.md's tables of a buffered core read it: the
    frames, then the plain call, the play call and the advance on average
    and at most. The core cell is the run's switches, -periodQ of
    YMXR_FLAGS among them, or plain. Where a table of A buffered core or A
    period multiple has the tune's line on the same core, it reads the
    frames exactly and the cycles within CYCLES_WITHIN, and where the run
    has such a line, A buffered core reads F within CYCLES_WITHIN of the
    run's, or the run fails."""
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
        # a row of a buffered core's table: its core cell is plain or
        # the run's switches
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
    past, tolerated = [], []
    for name, average, most, both_average, both_most in tunes:
        for over, allowed, how, bound in (
                (both_average - average, f + 0.25 * average, "on average", "F + 25%"),
                (both_most - most, f + 0.40 * most, "at most", "F + 40%")):
            tolerance = split_tolerance(allowed, os.path.splitext(name)[0]
                                        if how == "on average" else None)
            if over > allowed + tolerance:
                past.append(name)
                print("%-34s %.0f cycles over %s, past %s, %.0f" % (
                    name[:34], over, how, bound, allowed))
            elif over > allowed:
                tolerated.append(name)
                print("%-34s %.0f cycles over %s, %.0f past %s, %.0f, within the"
                      " tolerance of %.0f" % (name[:34], over, how, over - allowed, bound,
                                              allowed, tolerance))
    tolerated = sorted(set(tolerated) - set(past))
    summary = ("%d tunes, %d left out, F %d cycles: %d within F + 25%% of the plain call on"
               " average and F + 40%% at most" % (len(tunes), left, f,
                                                  len(tunes) - len(set(past) | set(tolerated))))
    if tolerated:
        summary += (", %d within the tolerance past it, %d cycles or %d%% of the bound,"
                    " the larger, and on average %s: %s" % (
                        len(tolerated), SPLIT_TOLERANCE, SPLIT_SHARE,
                        ", ".join("%d on %s" % (n, t) for t, n in SPLIT_TUNES.items()),
                        ", ".join(tolerated)))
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
        raise SystemExit("-split: %s; past the bound: %s" % (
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
    # the count of -corpus and -generated and the seed of -seed, after the
    # flag or the next argument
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
        # The kit's wrong-version tune has no record to play against: the
        # binder and the reader both reject it, as the kit reads
        # of it (doc/conformance/README.md). So it is checked to be rejected
        # and left out of the tunes played.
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
        # No dump converts to a target of several registers, to a counted
        # source, to a deferred start, to a mapped value, to a cut or to
        # copy from frame, so the kit's tunes of versions 4 to 6, its
        # deferred tune and its tunes of versions 10 to 14 go on the end of
        # a run on a real MFP: with the dumps before them every handler
        # shape of the player is read there against the same model as the
        # rest, the counted shapes of one column and of several and the
        # lookup instances among them, and the switches of the cores with
        # the deferred start and the lookup in.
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
            # and a hard sync whose period changes every four rows and
            # whose timer's rate changes with it (ym/square-sync)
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
    # The checks below read one tune of the list, and a dump of another
    # format is outside a run (convert): the first the converter reads
    # represents them, and the run reports the rest as it reaches them.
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
            name, size, _, ends, jumps = core(defines, first)
            print("the SNDH core of ymxr-sndh, %s: %d bytes, $60 kept and put back, %d"
                  " handler ends, %s" % (name, size, ends, jumps))
            print("the SNDH core with the lookup in, %s: %d bytes, $60 kept and put back, the"
                  " mapping sites as the table has them, %d lookup instances each with its"
                  " key's write before its page read, %d handler ends, %s"
                  % core(defines, lookup[0][1]))
        if wanted("sets"):
            print("    %s" % patched_code_follows_the_subtune(defines, tunes))
            # the fixtures after a mapped tune of each lookup kind and a
            # tune that copies from frame, on the core with the lookup in
            print("    %s" % patched_code_follows_the_subtune(
                defines, [at for _, at, kinds in lookup][:SET_MAPPED] + [copy_cases()[0][1]]
                + tunes))
        for name, run in (("switches", lambda: switches(defines)),
                          ("unplaced", lambda: unplaced(code, symbols)),
                          ("deferred", lambda: deferred(*deferring(defines))),
                          ("cutting", lambda: cutting(code, symbols)),
                          ("copying", lambda: copying(code, symbols)),
                          ("mapped", lambda: mapped(code, symbols)),
                          ("fallbacks", lambda: fallbacks(code, symbols)),
                          ("deferred_sizes", deferred_sizes),
                          ("mapped_sizes", mapped_sizes),
                          ("absolute_sizes", absolute_sizes),
                          ("halves", lambda: halves(code, symbols)),
                          ("voices", lambda: voices(code, symbols)),
                          ("widekept", lambda: widekept(code, symbols)),
                          ("envelope", lambda: envelope(code, symbols)),
                          ("wholebyte", lambda: wholebyte(code, symbols)),
                          ("outofreach", lambda: outofreach(code, symbols)),
                          ("sizes", lambda: sizes(code, symbols)),
                          ("claims", lambda: claim_cycles(defines)),
                          ("program", program)):
            # the check of sizes counts cycles over 22 runs, the check of
            # switches plays the kit's set through every switch, the check
            # of the claim list's cycles counts seven tunes on two players,
            # and the check of the program reads the tools' program
            # rather than the player, so a run makes each where -only names
            # it
            if wanted(name) and (PCREL or name != "outofreach") \
                    and (name not in ("sizes", "switches", "claims", "program")
                         or only is not None):
                print("    %s" % run())
    # -onlytunes plays the tunes after the checks -only names, and the
    # other names end the run there
    if only is not None and "tunes" not in only:
        print("%d %s whole: %s" % (len(only), "check runs" if len(only) == 1
                                   else "checks run", ", ".join(only)))
        return
    if real or stub:
        code, symbols = build(defines, "YMXR_sndh.S")
    cycles_of = None
    if count or parts:
        sys.path.insert(0, os.path.join(DTX_REPO, "68k", "test", "emu"))
        import test_dtx
        with_movep(test_dtx)
        cycles_of = test_dtx
    costs = dense(cycles_of, code, symbols) if cycles_of and not perf else None
    savings = {}                        # dense columns' saving by tune, and its effects
    footprints = {}                     # the bound tune's bytes and its state block's, by tune
    calls = {}                          # the row of The play call, by tune
    general = {}                        # every tick's cost the fixtures counted, by kind
    walker = None                       # the register steps walked, once a count runs
    # A run of the eleven fixtures under ym/test, the tunes of the tables
    # of performance.md and plan.md, reads its figures against those
    # documents; a run of the kit, the corpus or named tunes prints its
    # figures alone. A run at a period multiple, the Q of -periodQ in
    # YMXR_FLAGS, reads the play call against the section of performance.md
    # on the period multiple alone, at every Q, since every other table is
    # of a Q of 1. The documents' figures are of whole tunes packed at the
    # writer's defaults, so a run with another flag in YMXR_FLAGS, -k1
    # among them, or with -frames prints its figures alone.
    named = re.search(r"(?:^| )-period(\d+)(?: |$)", os.environ.get("YMXR_FLAGS", ""))
    multiple = int(named.group(1)) if named else 1
    packing = [flag for flag in os.environ.get("YMXR_FLAGS", "").split()
               if not re.fullmatch(r"-period\d+", flag)]
    documented = not packing and MOST_FRAMES is None
    periodic = not args and wide is None and not kit and documented
    fixtures = periodic and multiple == 1
    stale = []
    wrong = []
    measured = {}                       # the refill parts by tune, with -refill
    plays = {}                          # the table's play call and the lookup core's, by tune
    another = []
    for ym in tunes:
        try:
            if stub:
                writes, ticked, timed, framed, worst = clocks(ym, code, symbols)
                line = ("%-45s %6d writes of a row, one stream from both clocks, over %d"
                        " frames from Timer C and %d from the VBL"
                        % (os.path.basename(ym), writes, timed, framed))
                if ticked:
                    line += ", %d writes of a tick beside them" % ticked
                line += ", the same tune at 60 Hz ticking every %.3f ms" % worst
                print(line)
                continue
            if real:
                frames, ticks, waits, apart, timed = hatari(ym, code, symbols, perf)
                # each sync's wait is read but where a gap to write 3 is off
                off = sum(1 for one in apart if not all(steps(one[3])))
                syncs = len(waits) + sum(1 for one in apart if not steps(one[3])[1])
                print("%-45s %6d frames, %6d ticks on Hatari's MFP%s%s%s" % (
                    os.path.basename(ym), frames, ticks,
                    ", %d syncs, the shortest wait %d cycles" % (syncs, min(waits))
                    if waits else "",
                    ", %d with a gap across the end of line %d's late stamps, %d of them"
                    " off SPEC.md 1.12.3's gaps" % (len(apart), LATE_LINE, off) if apart else "",
                    ", %d syncs at a start, write 1 %s cycles after the timer's start and"
                    " the first tick's a median of %d cycles from a period after it, %d"
                    " within 5 steps" % (
                        len(timed), span(sorted({one[2] for one in timed})),
                        sorted(one[3] for one in timed)[len(timed) // 2],
                        sum(1 for one in timed if abs(one[3]) <= 5 * 32)) if timed else ""))
                continue
            playing = (code, symbols)
            if LINKED:
                # a tune that needs the deferred start or the lookup plays on
                # the core with it, linked
                playing = linked_player(ym, defines)
                print("%-45s %s" % (os.path.basename(ym), playing[2]))
            frames, ticks, cost, tick_cost, tick_cycles, where, boundaries, refills_of = \
                check(ym, playing[0], playing[1], cycles_of and CyclesOn(cycles_of),
                      kit, perf, parts)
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
                # A tick costs the frame its instructions and the
                # 68000's entry and rte besides, which no emulated cycle
                # here counts: 44 and 20 from the manual, the 64 that
                # separates performance.md's 96 from its 160.
                ticked = int(round((tick_cycles + ENTRY * ticks) / float(frames)))
                # The walk reads the tone steps from their first read, at
                # the addresses of the player check played the tune on: the
                # build with the lookup in where the tune needs it. Init
                # writes a bra.w over that read for a tune that copies from
                # frame or syncs a voice, to ymxr_cregs or ymxr_sregs; the
                # walk models neither, so it skips such a tune, and the
                # rig's count alone measures its register steps.
                played = where[11]
                regs = played["ymxr_regs"]
                if costs and where[4] and PCREL and not LEAN \
                        and where[6][regs:regs + 2] != b"\x60\x00":
                    # the walk of the frame procedure, frame by frame, is the rig's count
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
                # Measure each build against its matching play-call and
                # tick tables. Absolute reads change start arithmetic
                # and tick costs. Ordinary tables omit deferred and
                # lookup support; -defer uses its deferred section,
                # while -map reads fixture overhead in A remap at the
                # frame (plays).
                if PCREL and MAP and not DEFER and not LEAN and said:
                    plays[stem] = (said, counted, where[6], where[5], where[9])
                if periodic and PCREL and not DEFER and not MAP and not LEAN \
                        and not where[5] & 0x20:
                    stale += period_read(stem, multiple, counted, where[7])
                if fixtures and PCREL and not DEFER and not MAP and not where[5] & 0x20 \
                        and (not said or said[0] != counted[0] or not near(said[1:], counted[1:])):
                    stale.append("performance.md lists %s for %s, and the rig counts %s" % (
                        said, stem, counted))
                # the table against 0.4.22: that release's call and this
                # one's, on average and at most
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
                    # against the build without it (A deferred start)
                    compare_row(stale, read_doc(), "Deferred build", stem, average, max(cost))
                if stem == "Synergy Credits" and not LEAN and PCREL and not DEFER and not MAP \
                        and multiple == 1 and documented:
                    # the costliest frame, counted from the first as 1,
                    # which the section against YMX places past its run
                    nth = numbers(read_doc(), "Synergy Credits", "YMXR")[0]
                    if nth != where[0] + 1:
                        stale.append("Synergy Credits peak at frame %d, measured %d" % (nth, where[0] + 1))
                    compare_row(stale, read_doc("plan"), "Synergy Credits", "After changes",
                                average, ticked, average + ticked)
                # A lean tick drops no interrupt level, so the row a tune of
                # one effect runs is the row every other tune runs, and the
                # five kinds read the lean table's second figure.
                for then, name in (("on", "a row written, the place stepped"),
                                   ("loop", "the marker, the place to row `RR`"),
                                   ("stop", "the marker, the timer stopped"),
                                   ("square", "a square's two rows, no place stepped"),
                                   ("one", "a source of one row, no place stepped"),
                                   ("on alone", "a row written, the tune running one effect"),
                                   ("loop alone", "the marker to row `RR`, one effect"),
                                   ("stop alone", "the marker and the stop, one effect"),
                                   ("square alone", "a square's two rows, one effect"),
                                   ("one alone", "a source of one row, one effect")):
                    if then not in tick_cost:
                        continue
                    if LEAN:
                        name = LEAN_ROW[then.replace(" alone", "")]
                        row = r"^\| %s \| \d+ \| (\d+) \|$" % re.escape(name)
                    else:
                        row = r"^\| %s \| (\d+) \|$" % re.escape(name)
                    said_doc = open(os.path.join(ROOT, "doc", "performance.md")).read()
                    if not PCREL:
                        # the table of that build, under its heading
                        said_doc = said_doc.split(
                            "## A tick through an absolute address")[1]
                    tick = re.search(row, said_doc, re.M)
                    if not tick or not near(int(tick.group(1)), tick_cost[then]):
                        stale.append("performance.md's tick %s is not %s" % (then, tick_cost[then]))
            if refills_of:
                # the parts of the same pass, after the call's figures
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
            # A tune that fails is named and the rest are read, so one run
            # says every tune that fails and not the first alone. One line
            # a tune, as bin/ymxr-check reports: a reader reads the tune by
            # itself to see the whole of it.
            wrong.append(os.path.basename(ym))
            said = str(failed).strip().split("\n")[0]
            print("%-45s FAILED: %s" % (os.path.basename(ym), said[:120]))
    if costs and fixtures and not LEAN:
        # a run over the eleven fixtures reads the section on a counted
        # tick of two columns against the kit's tunes of that shape
        stale += counted_read(code, symbols, cycles_of, general)
    if costs and MAP and fixtures and not DEFER \
            and (PCREL or not LEAN):
        # For eleven fixtures with lookup support, verify A tick through
        # a transformation, A remap at the frame and The cost of 34
        # columns against mapped tunes.
        stale += mapped_read(code, symbols, cycles_of, general, plays)
        if PCREL and not LEAN:
            # the sections on a cut and on copy from frame, on the player
            # as it is
            stale += cut_read(code, symbols, cycles_of, general)
            stale += copy_read(code, symbols, cycles_of)
    if costs and kit and not args and PCREL and not LEAN:
        # the kit's ticks of a target of a sync, and its syncs at a start,
        # against performance.md
        stale += synced_read(general)
        stale += start_read(symbols)
    if costs and fixtures and PCREL and not LEAN:
        # plan.md's shares, gates and parts over the eleven fixtures
        stale += plan_read(walker or FrameWalk(cycles_of, code, symbols), tunes, measured)
    if footprints and fixtures and PCREL and not LEAN:
        # the bound tunes and their state blocks against performance.md's
        # table of them
        stale += footprint_read(footprints)
    if calls and fixtures and PCREL and not LEAN:
        # Summary tables for the eleven fixtures.
        stale += call_read(calls)
    if savings and fixtures and PCREL and not LEAN and not MAP:
        # a run over the eleven fixtures reads the section against YMX's
        # dense columns as the rig counts them
        stale += dense_read(savings, costs)
    if measured:
        # Check the refill tables against the same pass.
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
    """The bytes rmac assembles a few lines of 68000 to, at 0."""
    work = tempfile.mkdtemp()
    source, out = os.path.join(work, "part.S"), os.path.join(work, "part.bin")
    open(source, "w").write(text)
    r = spawned([RMAC, "-m68000", "-fr", "-o", out, source], capture_output=True)
    assert r.returncode == 0, r.stdout.decode() + r.stderr.decode()
    return open(out, "rb").read()


def counted(module, code, jumps):
    """The cycles of code's instructions in order, as the rig counts the
    player's: a short branch among them jumping where `jumps` is true."""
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
    """What register columns written unconditionally would cost this
    player, counted as the rig counts it (performance.md, Against YMX):
    a register's write in the form the player writes a set column in,
    the select and the column into d0 and one movep, fourteen of them;
    the effects behind one bit, tested as the player tests a column's set
    bit, the test at WRITE _6's site, its branch jumping over the effects'
    steps on a row whose effect columns are all clear; and the test the
    player had when it formed the select before it, one move ahead of the
    same two instructions."""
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
    """The frame procedure's register steps, 4 to 8, walked for a row
    through the player's instructions and counted with DTX's table as
    the rig counts the player: each macro's branches go as its tests read
    the row's bytes. A run over the fixtures reads the walk against the
    rig's count of every frame, so the walk of a row the player never
    plays, a gate's path, counts what the player would."""

    def __init__(self, module, code, symbols):
        self.module, self.code, self.at = module, code, symbols

    def walk(self, start, stop, decide, code=None):
        """The cycles from start to stop, the n-th conditional branch jumping
        where decide(n) is true and bra always."""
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
        """Step 4: the three pairs, TONE fine,coarse."""
        total = 0
        for fine, coarse, stop in ((0, 1, "c_3"), (2, 3, "c_5"), (4, 5, "c_6")):
            f, c = r[fine], r[coarse]
            if f != 0:
                went = [True, not c & 0x80]
            elif c == 0:
                went = [False, True]
            else:
                went = [False, False, not c & 0x40, not c & 0x80]
            total += self.walk(self.at["c_%d" % coarse], self.at[stop], lambda n, w=went: w[n])
        return total

    def volumes(self, r):
        """Step 6's three columns, WRITE each."""
        return sum(self.walk(self.at["c_%d" % v], self.at["c_%d" % stop],
                             lambda n, v=v: not r[v] & 0x80)
                   for v, stop in ((8, 9), (9, 10), (10, 7)))

    def registers(self, r):
        """Steps 4 to 8 of the row, ymxr_regs to ymxr_played."""
        at = self.at
        total = self.tones(r) + self.walk(at["c_6"], at["c_13"], lambda n: not r[6] & 0x80)
        total += self.walk(at["c_13"], at["c_11"], lambda n: False)
        for column, bit, stop in ((11, 6, "c_12"), (12, 5, "c_8")):
            went = [True] if r[column] else [False, not r[13] >> bit & 1]
            total += self.walk(at["c_%d" % column], at[stop], lambda n, w=went: w[n])
        total += self.volumes(r)
        return total + self.walk(at["c_7"], at["ymxr_played"],
                                 lambda n: not r[7] & 0x80 if n == 0 else not r[13] & 0x80)

    def snippet(self, text, decide):
        part = assemble_text(text)
        return self.walk(0, len(part), decide, part)


# The rows plan.md's shares and gates are measured over, a tune.
PLAN_ROWS = 40000


def plan_figures(walker, tunes):
    """plan.md's figures of the frame procedure, off the rows of `tunes`,
    PLAN_ROWS of each played through its loop: a tune's share of rows that
    set no tone, no volume and no envelope column, its register columns a
    row, and what three gates would cost or save it a frame, each a mean
    over the rows. A gate is a bit a row sets where it sets a column of a
    group, tested before the group: 20 cycles where it skips and 18 where it
    does not, as walked. The volume gate in column 13 sets a bit of the
    shape column a row that sets a volume where column 13 was 0, which the
    walk counts as the row runs it; in column 6, and the tone gate, each
    read their bit on every row, a move of 12."""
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
    base = walker
    for ym in tunes:
        work = tempfile.mkdtemp(prefix="ymxr68")
        file, _ = convert(ym, work)
        bound = bind(file, work)
        tune = Tune(bound, work)
        model = Model(tune)
        # the tune's frame procedure as init patched it
        m = Machine(base.code, base.at, bound)
        assert m.call("init", a0=FILE, a1=WORK + 0x100) == 0, "init rejected the tune"
        walker = FrameWalk(base.module, bytes(m.mu.mem_read(CODE, len(base.code))), base.at)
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
                    moved = walker.registers(gated) - walker.registers(r)
                net["13"] += run + moved
                net["6"] += read + run
            else:
                net["13"] += skip - walker.volumes(r)
                net["6"] += read + skip - walker.volumes(r)
            net["tone"] += read + (run if tone else skip - walker.tones(r))
        stem = os.path.basename(ym)[:-3].replace("  ", " ")
        figures["tunes"][stem] = {
            "no " + k: 100.0 * v / PLAN_ROWS for k, v in none.items()}
        figures["tunes"][stem].update({"columns": columns / float(PLAN_ROWS),
                                       "net 13": net["13"] / float(PLAN_ROWS),
                                       "net 6": net["6"] / float(PLAN_ROWS),
                                       "net tone": net["tone"] / float(PLAN_ROWS)})
    return figures


def sample_tick(walker):
    """A row tick of the general handler, instruction by instruction, on the
    path that writes a row and steps the place: the two chip writes, the
    marker's test, the level dropped, the step and the end of interrupt,
    and the read and the step an address register would replace."""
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
    """plan.md against the rig: the groups a row leaves unset and the
    columns it sets, the costs of a column, a pair and the volume group,
    the three gates, the sample tick's parts, and, where the run counted a
    refill's parts, the operations of Turrican 2 - world completed 1's."""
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
    """The cycles a frame dense register columns would save this tune on
    average, a cost where negative. Where the tune's effect bits are all
    clear, both procedures jump over the effects' steps; otherwise the
    dense one tests the bit and runs the steps on the rows that set an
    effect column."""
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
    """DTX's tables with movep added, which its reader never uses: the
    manual's 16 cycles for a word and 24 for a long, either way. The count
    of an instruction that reads no data register and no source is kept
    under its words, the status register, its address and the next, which
    the tables count alike each time."""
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
    """DTX's cycle counter over this rig's machine, once it exists, with
    the cycles spent in the image, DTX's advance, told from the rest, and
    within those the cycles spent inside ST4's decoder and the entries to
    the heads a caller counts (refill)."""

    def __init__(self, module):
        self.module = module
        self.counter = None
        self.cycles = 0
        self.image = 0
        self.decoder = 0
        self.range = (0, 0)
        self.inner = (0, 0)
        self.hits = {}
        # named address ranges of the player, and the cycles spent in each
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



# The bytes of an entry of the claim list (SPEC.md 3.6).
ENTRY_BYTES = 6


def mark_of(marks, at):
    """The name of the claim or the restore a window at cycle at is in."""
    return [n for n, c, *_ in marks if c <= at and n[:-1] in ("claim", "restore")][-1]


class ClaimCycles(CyclesOn):
    """DTX's cycle counter over a run, with the end of each call of a tune
    with a claim list split up (SPEC.md 3.6): the site, a branch past the
    comparison or the comparison; in a call that performs entries, each
    claim and each restore from its first instruction to the instruction
    after the call of it, its window from the ori that raises the level to
    the instruction after the move to the status register, the writes of
    the masks, and the rest of the call. A call a tick falls in is left
    out. Each figure is kept under whether the core it was counted on has
    the lookup in and the deferred start in, a claim under whether it aims
    the vector at a handler a restore kept, and a call with entries under
    whether its entries end the list, and where they do, whether the loop
    has an entry."""

    def __init__(self, module):
        super().__init__(module)
        self.past = []                  # the branch past the comparison
        self.compared = []              # the comparison with no entry found
        self.runs = []                  # the rest of a call that performs entries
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
            # the place, and the list's end: a call whose entries end the
            # list returns the place to the entry the wrap reads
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
            # whether the claim aims the vector at a handler a restore kept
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
        """One end of a call, split up by its marks."""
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
    # every mkdtemp of the run makes its folder inside this one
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
