"""buffered_pair where the loop's halts differ (schedule_of forced): the
reason the tools reject the tune, in place of a pair."""
import sys
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/fpass2/tools')
from common import *
t.MOST_FRAMES = 40
t.SCHEDULE_ALL = True
real = t.schedule_of
t.schedule_of = lambda run, effects: (lambda c, d, m: (c, True, m))(*real(run, effects))
plain, buffered = t.build([]), t.build([t.BUF_ON])
print(t.buffered_pair(KIT + '/four-timers.ymxr', WORK, plain, buffered, t.BUFFERED_AHEAD))
print(t.schedule_figures(KIT + '/four-timers.ymxr', buffered))
