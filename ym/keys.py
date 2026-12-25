#!/usr/bin/env python3
"""Tests the keys of the program in Hatari.

BINARIES.md 4.6 step 4 defines how the keys select a subtune. LEFT and UP
go to the previous one, and RIGHT and DOWN to the next one, also from one
end of the list to the other. A number of one or two digits selects any
subtune. The other tests only read the code of the stub for this, and do
not press the keys.

The test makes a program of twelve subtunes, in which tune i writes 16i and
16i + 1 to R0, so that a trace of the register shows which one is playing.
It starts Hatari with a pipe for commands, presses the keys with it, and
reads the trace.

    python3 ym/keys.py [--keep]

HATARI and TOS are the emulator and a TOS image, as in ym/hatari.sh. With
--keep the directory of the run is kept.
"""
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
import time
from pathlib import Path

REPO = Path(__file__).resolve().parents[1]
HATARI = os.environ.get('HATARI', 'hatari')
# Hatari ends the run after this many VBLs, so that it does not need a dialog
# or a key press. There are 50 in a second, and the start of TOS with its
# patch and the keys below need eight seconds. The rest is for the check that
# the program has ended.
VBLS = 700
TOS = os.environ.get('TOS', str(Path.home() / 'hatari-2.6.1_macos/tos-2.06.rom'))
TUNES = 12


def headless():
    """The environment of the run. If SDL_VIDEODRIVER and SDL_AUDIODRIVER are
    not set, they are the dummy drivers of SDL, so that Hatari runs without
    a window and without sound."""
    env = dict(os.environ)
    env.setdefault('SDL_VIDEODRIVER', 'dummy')
    env.setdefault('SDL_AUDIODRIVER', 'dummy')
    return env

# Hatari reads an argument of one character as that character, and a longer
# one as a scancode of the ST. A digit is therefore passed as it is, and a key
# without a character as its scancode in BINARIES.md 4.6: LEFT $4B, RIGHT $4D,
# UP $48, DOWN $50 and SPACE $39.
KEY = {'LEFT': '75', 'RIGHT': '77', 'UP': '72', 'DOWN': '80', 'SPACE': '57'}


def program(work: Path) -> Path:
    """Makes a program of twelve subtunes, each of which writes other values
    to R0."""
    tunes = [{'title': f'tune {i:02d}', 'composer': '', 'writer': 'ym/keys.py',
              'rate': 50, 'rows': 2, 'repeat': 0, 'sources': [],
              'registers': {'r0': [16 * i, 16 * i + 1], 'r7': [63, 63]}}
             for i in range(1, TUNES + 1)]
    multi = {'format': 'ymxs', 'version': 3, 'tunes': tunes}
    at = work / 'TUNE.PRG'
    made = subprocess.run([REPO / 'bin' / 'ymxs-to-prg', '-silent', '-tKEYS'],
                          input=json.dumps(multi).encode(), capture_output=True)
    if made.returncode:
        raise SystemExit('the twelve subtunes did not build: '
                         + made.stderr.decode())
    at.write_bytes(made.stdout)
    return at


def playing(trace: Path) -> list:
    """The subtunes in the trace, in the order in which they played."""
    seen = []
    if not trace.exists():
        return seen
    for value in re.findall(r'ym write data reg=0x0 val=0x([0-9a-f]+)',
                            trace.read_text(errors='replace')):
        subtune = int(value, 16) >> 4
        if 1 <= subtune <= TUNES and (not seen or seen[-1] != subtune):
            seen.append(subtune)
    return seen


def main() -> int:
    if not shutil.which(HATARI):
        print(f'ym/keys.py: no {HATARI} on the path')
        return 2
    if not Path(TOS).exists():
        print(f'ym/keys.py: no TOS image at {TOS}')
        return 2
    work = Path(tempfile.mkdtemp(prefix='ymxr-keys-'))
    program(work)
    fifo, trace = work / 'cmd', work / 'trace.txt'
    hatari = subprocess.Popen(
        [HATARI, '--tos', TOS, '--machine', 'st', '--cpuclock', '8',
         '--cpu-exact', 'on', '--compatible', 'on', '--memsize', '4',
         '--sound', 'off', '--log-level', 'fatal', '--alert-level', 'fatal',
         '--confirm-quit', 'off', '--fast-boot', 'on', '--run-vbls', str(VBLS),
         '--fastfdc', 'on', '--disk-a', '', '--disk-b', '',
         '--cmd-fifo', str(fifo),
         '--trace', 'psg_write', '--trace-file', str(trace),
         str(work / 'TUNE.PRG')],
        env=headless(), stdin=subprocess.DEVNULL, stdout=subprocess.DEVNULL,
        stderr=subprocess.DEVNULL)

    def press(*keys):
        """Sends the keys, if the run has not ended. Opening the FIFO waits
        until Hatari reads it."""
        if hatari.poll() is not None:
            return
        with fifo.open('w') as to:
            for key in keys:
                to.write(f'hatari-event keypress {key}\n')
                to.flush()
                time.sleep(0.1)

    def waits_for(subtune, seconds=6.0):
        """Whether this subtune is playing before the time is over. The test
        reads this from the trace instead of waiting for a fixed time."""
        until = time.time() + seconds
        while time.time() < until:
            seen = playing(trace)
            if seen and seen[-1] == subtune:
                return True
            if hatari.poll() is not None:
                return False            # the run ended at its last VBL
            time.sleep(0.1)
        return False

    # The steps of the test. Each has a statement of BINARIES.md 4.6 step 4,
    # the keys, and the subtune that must play after them.
    steps = [('the program starts on subtune 1', (), 1),
             ('RIGHT steps on', (KEY['RIGHT'],), 2),
             ('DOWN steps on', (KEY['DOWN'],), 3),
             ('LEFT steps back', (KEY['LEFT'],), 2),
             ('UP steps back', (KEY['UP'],), 1),
             ('LEFT wraps to the last subtune', (KEY['LEFT'],), TUNES),
             ('RIGHT wraps to the first', (KEY['RIGHT'],), 1),
             ('two digits reach subtune 12', ('1', '2'), 12),
             ('a digit no second can grow starts at once', ('9',), 9)]
    wrong = []
    if not waits_for(1, seconds=40.0):      # TOS, then the banner
        print('ym/keys.py: the program did not reach subtune 1 under Hatari')
        hatari.kill()
        return 2
    for what, keys, expect in steps:
        if keys:
            press(*keys)
        if not waits_for(expect):
            seen = playing(trace)
            wrong.append(f'{what}: subtune {seen[-1] if seen else "none"}'
                         f' plays, not {expect}')

    def writes():
        """The number of writes to R0, which the program makes in each frame."""
        return trace.read_text(errors='replace').count('ym write data reg=0x0 ')

    press(KEY['SPACE'])
    time.sleep(1.0)
    before = writes()
    time.sleep(1.0)
    if hatari.poll() is not None:
        wrong.append('the run ended before the check of SPACE')
    elif writes() != before:
        wrong.append('the program plays on after SPACE')
    # Hatari ends the run at its last VBL. If it is still running some time
    # later, it is stopped here.
    try:
        hatari.wait(timeout=VBLS / 50.0 + 15)
    except subprocess.TimeoutExpired:
        hatari.kill()
        hatari.wait(timeout=10)
        print('ym/keys.py: Hatari was killed rather than ending at its VBLs')
    print(f'the subtunes played, in order: {playing(trace)}')
    for line in wrong:
        print('FAIL', line)
    if not wrong:
        print(f'OK  every key of BINARIES.md 4.6 step 4, over {TUNES} subtunes')
    if '--keep' in sys.argv:
        print(f'the work is under {work}')
    else:
        shutil.rmtree(work, ignore_errors=True)
    return 1 if wrong else 0


if __name__ == '__main__':
    sys.exit(main())
