#!/bin/sh
# Every demo song of the RhYMe copy through the YMXS export into $D/out/ymxs.
D=/private/tmp/claude-504/s/030295990810/scratchpad/rhyme
export TMPDIR=$D/tmp DOTNET_CLI_TELEMETRY_OPTOUT=1 DOTNET_NOLOGO=1
E=$D/rhyme/examples
cd $D/exporter
find "$E/songs" -name '*.rhs' | sort > $D/out/songs.list
echo "$E/Instruments.rhs" >> $D/out/songs.list
tr '\n' '\0' < $D/out/songs.list | xargs -0 /usr/local/share/dotnet/dotnet bin/Release/net10.0/Exporter.dll $D/out/ymxs > $D/out/export.tsv 2> $D/out/export.err
echo "exit $?"
