#!/bin/sh
# The exact test over every whole song with timer effects and square-sync, four streams.
D=/private/tmp/claude-504/s/030295990810/scratchpad/rhyme
Y=$D/out/ymxr
o=$D/out/exact
mkdir -p $o
( $D/exact1.sh 0 "$Y/Eeyore.ymxr" > $o/0.jsonl 2> $o/0.err ) &
( $D/exact1.sh 1 "$Y/Dopaminehufter.ymxr" "$D/tree/ym/square-sync/square-sync.ymxr" "$Y/A New Sound.ymxr" "$Y/Deeper - DDrums.ymxr" > $o/1.jsonl 2> $o/1.err ) &
( $D/exact1.sh 2 "$Y/Imperium.ymxr" "$Y/En Route - Flashback.ymxr" "$Y/En Route - The players.ymxr" "$Y/I need rest.ymxr" > $o/2.jsonl 2> $o/2.err ) &
( $D/exact1.sh 3 "$Y/Deeper.ymxr" "$Y/Dilemma.ymxr" "$Y/Hydrophobic Sealant.ymxr" "$Y/Jazz Type Thing.ymxr" "$Y/Low Signals.ymxr" > $o/3.jsonl 2> $o/3.err ) &
wait
echo done
