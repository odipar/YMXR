#!/bin/sh
# The cost runs of every F and T song, three streams.
D=/private/tmp/claude-504/s/030295990810/scratchpad/rhyme
( $D/ft.sh "A New Sound" 4097 0; $D/ft.sh "I need rest" 10753 0 ) &
( $D/ft.sh "Deeper - DDrums" 9985 0; $D/ft.sh "En Route - Flashback" 11137 0 ) &
( $D/ft.sh "En Route - The players" 11137 0; $D/ft.sh "Dopaminehufter" 9955 1 ) &
wait
echo all done
