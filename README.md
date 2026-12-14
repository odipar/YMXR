# Notes of #477 in progress

Working notes of odipar/YMXR#477 (PR #486), copied from a session's
scratchpad so a reboot leaves them. The scripts run the rig of main,
`68k/test/emu/test_ymxr.py`, from a checkout at `/Users/rapido/git/YMXR`,
with `DTX_WRITE` set as the rig requires.

| script | what it does |
|---|---|
| `scripts/calls.py` | the writes of play calls of a `-ring` trace under Hatari, each with the cycle past the call's mark |
| `scripts/survey.py` | the rig's `-timed` machines frame by frame: each call's MFP writes with their cycles in both players, the cycles of each call, of the ticks inside it, and of the plain call up to DTX's advance; a JSON line a tune |
| `scripts/figures.py` | the PR's table out of the survey's lines: the plain call, the frame procedure, today's buffered play call and an estimate with waits |
| `scripts/oracle.py` | `-timed` with each MFP write of the buffered play call moved to the plain call's cycle of it, the ticks due in the wait fired at their times |
| `scripts/oracle2.py` | the same, and with `ORACLE_ALL=1` each write a tick reads as well: a handler's operands, a vector, a frame value, paired by the text label before it and the offset |

Runs:

    DTX_WRITE=$HOME/git/DTX/bin/dtx-write SURVEY_OUT=map.jsonl \
        python3 scripts/survey.py -map -frames1000 TUNES
    python3 scripts/figures.py map.jsonl
    DTX_WRITE=... python3 scripts/oracle.py -map [TUNES]
    DTX_WRITE=... ORACLE_ALL=1 python3 scripts/oracle2.py -map [TUNES]
