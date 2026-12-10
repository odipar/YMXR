#!/bin/sh
# The worktree copied to the folder the rig runs in, with the build
# stamp moved past the copied sources: the Java tools embed the plain
# cores, which every change of this pass leaves byte for byte as they are.
S=/private/tmp/claude-504/s/030295990810/scratchpad
rsync -a --delete --exclude .git --exclude wasm --exclude go/pkg --exclude target \
    $HOME/git/YMXR-473/ $S/s3a/tree/
touch $S/s3a/tree/target/classes/.built
