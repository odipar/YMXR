"""Prints the trace of two runs of pitch_hatari.py, compressed, for one run on GitHub."""
import base64
import gzip

import pitch_hatari

read = pitch_hatari.events_of


def printed(lines, handlers):
    text = list(lines)
    packed = base64.b64encode(gzip.compress("".join(text).encode(), 9)).decode()
    print("TRACE %d lines, handlers %x" % (len(text), handlers))
    for at in range(0, len(packed), 160):
        print("T " + packed[at:at + 160])
    print("END")
    return read(text, handlers)


pitch_hatari.events_of = printed
for flags in ([], ["-buffered"]):
    print("RUN", flags)
    print(pitch_hatari.played((pitch_hatari.waiting(), flags)))
