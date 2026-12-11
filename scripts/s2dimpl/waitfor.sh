#!/bin/sh
# waitfor.sh file pattern: until the file has a line with the pattern
until grep -q "$2" "$1" 2>/dev/null; do sleep 5; done
