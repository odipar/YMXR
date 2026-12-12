#!/bin/sh
FIX="/Users/rapido/git/YMXR-473-work/s4impl/fix/*.ymxr /Users/rapido/git/YMXR-473-work/a28/tree/doc/conformance/tunes/deferred.ymxr"
sh /Users/rapido/git/YMXR-473-work/a28/rig.sh -map -ticked -near2048 $FIX > /Users/rapido/git/YMXR-473-work/a28/logs/diag-fixmap2048.log 2>&1
sh /Users/rapido/git/YMXR-473-work/a28/rig.sh -ticked -near2048 $FIX > /Users/rapido/git/YMXR-473-work/a28/logs/diag-fix2048.log 2>&1
sh /Users/rapido/git/YMXR-473-work/a28/rig.sh -map -ticked -near506 $FIX > /Users/rapido/git/YMXR-473-work/a28/logs/diag-fixmap506.log 2>&1
sh /Users/rapido/git/YMXR-473-work/a28/rig.sh -map -ticked -near506 /Users/rapido/git/YMXR-473-work/a28/tree/doc/conformance/tunes/*.ymxr > /Users/rapido/git/YMXR-473-work/a28/logs/diag-kitmap506.log 2>&1
echo done > /Users/rapido/git/YMXR-473-work/a28/logs/diag.done
