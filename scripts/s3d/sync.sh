#!/bin/sh
# The worktree copied to the folder the rig runs in, the build stamp moved
# past the copied sources.
S=/private/tmp/claude-504/s/030295990810/scratchpad
rsync -a --delete --exclude .git --exclude wasm --exclude go/pkg --exclude target \
    $HOME/git/YMXR-473/ $S/s3d/rig/
touch $S/s3d/rig/target/classes/.built
