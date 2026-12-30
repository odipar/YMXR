package ymxr

import (
	"errors"
	"fmt"
	"path/filepath"
	"strings"
)

// A multi file has several tune files, each with a name (doc/BINARIES.md 0).
// It is only for passing a set of tunes between tools, such as to ymxr-sndh,
// which makes a subtune of each. A player only reads tune files (SPEC.md
// 3.3).

// MultiMagic is the first four bytes of a multi file.
var MultiMagic = []byte{'Y', 'M', 'X', 'M'}

// The offsets of the header fields of a multi file.
const (
	MultiCountAt = 6
	MultiIndexAt = 8
)

// entry is the size of an entry: the offset of a tune file and its length.
const entry = 8

// MostTunes is the highest number of tunes in a file, which is that of the
// subtunes in an SNDH file.
const MostTunes = MaxSubtunes

// MultiRead has the tune files of a multi file and their names, in the order
// of the file.
type MultiRead struct {
	Tunes [][]byte
	Names []string
}

// BoundPitch is the version of a bound tune with a pitch block. The offset of
// the transformation block or of the cut index in it is 0 if the tune does
// not have that block (BINARIES.md 1.2).
const BoundPitch = 0x000C

// BoundPitchCut is the version of a bound tune with a cut or a deferred start
// on a pitch source. Its header has the fields of version 12 and a long more
// (BINARIES.md 1.2).
const BoundPitchCut = 0x000D

// BindsAt returns the version of a set of tune files, in a multi file and
// when they are bound: 13 if a tune has a cut or a deferred start on a pitch
// source, otherwise 12 if a tune has a pitch block, 11 if a tune has cuts, 10
// if a tune has transformations, and otherwise 9. For a tune of version 12 to
// 16, the effects used mark this (tools.md 11.1).
func BindsAt(tunes [][]byte) int {
	most := Unmapped
	for _, tune := range tunes {
		if len(tune) < HeaderLength {
			continue
		}
		version := GetWord(tune, 4)
		if version >= VersionCopy {
			switch effects := int(tune[8]); {
			case version == VersionPitchCut:
				version = BoundPitchCut
			case version == VersionPitch:
				version = BoundPitch
			case HasCuts(effects):
				version = VersionCut
			case HasMapping(effects):
				version = Version
			default:
				version = Unmapped
			}
		}
		if version >= Version {
			most = max(most, version)
		}
	}
	return most
}

// IsMulti reports whether a file begins as a multi file.
func IsMulti(file []byte) bool {
	return len(file) >= MultiIndexAt && string(file[:4]) == string(MultiMagic)
}

// Multi returns a multi file with these tune files and their names.
func Multi(tunes [][]byte, names []string) ([]byte, error) {
	if len(tunes) != len(names) {
		return nil, fmt.Errorf("%d names for %d tunes", len(names), len(tunes))
	}
	if len(tunes) == 0 {
		return nil, errors.New("no tunes: a multi file has one at least")
	}
	if len(tunes) > MostTunes {
		return nil, fmt.Errorf("%d tunes, and a multi file has %d at most",
			len(tunes), MostTunes)
	}
	said := make([][]byte, len(tunes))
	text := 0
	for i, tune := range tunes {
		if _, err := Read(tune); err != nil {
			return nil, err
		}
		said[i] = []byte(names[i])
		text += len(said[i]) + 1
	}
	at := Align(MultiIndexAt + entry*len(tunes) + text)
	bytes := at
	for _, tune := range tunes {
		bytes = Align(bytes + len(tune))
	}
	file := make([]byte, bytes)
	copy(file, MultiMagic)
	PutWord(file, 4, BindsAt(tunes))
	PutWord(file, MultiCountAt, len(tunes))
	name := MultiIndexAt + entry*len(tunes)
	for i, tune := range tunes {
		PutLong(file, MultiIndexAt+entry*i, at)
		PutLong(file, MultiIndexAt+entry*i+4, len(tune))
		copy(file[name:], said[i])
		name += len(said[i]) + 1
		copy(file[at:], tune)
		at = Align(at + len(tune))
	}
	return file, nil
}

// ReadMulti returns the tune files of a multi file and their names.
func ReadMulti(file []byte) (MultiRead, error) {
	if !IsMulti(file) {
		return MultiRead{}, errors.New("not a YMXM file")
	}
	version := GetWord(file, 4)
	if version >= VersionDtx2 && version <= VersionDtx2Last {
		return MultiRead{}, fmt.Errorf("version %d has DTX2 tables, and this reads %s:"+
			" write the tunes again with ym-to-ymxr or ymxs-to-ymxr", version, Reads)
	}
	if !ReadsVersion(version) {
		return MultiRead{}, fmt.Errorf("version %d is not %s", version, Reads)
	}
	count := GetWord(file, MultiCountAt)
	if count < 1 || count > MostTunes {
		return MultiRead{}, fmt.Errorf("%d tunes, and a multi file has 1 to %d",
			count, MostTunes)
	}
	name := MultiIndexAt + entry*count
	if name > len(file) {
		return MultiRead{}, fmt.Errorf("the entries of %d tunes end past the file's"+
			" %d bytes", count, len(file))
	}
	out := MultiRead{}
	for i := 0; i < count; i++ {
		at := GetLong(file, MultiIndexAt+entry*i)
		bytes := GetLong(file, MultiIndexAt+entry*i+4)
		if at+bytes > len(file) {
			return MultiRead{}, fmt.Errorf("tune %d is at %d for %d bytes, and the"+
				" file has %d", i+1, at, bytes, len(file))
		}
		tune := make([]byte, bytes)
		copy(tune, file[at:at+bytes])
		out.Tunes = append(out.Tunes, tune)
		end := name
		for end < len(file) && file[end] != 0 {
			end++
		}
		out.Names = append(out.Names, Text(file[name:end]))
		name = min(end+1, len(file))
	}
	return out, nil
}

// Stem returns the name of a file without its directory and extension, which
// is used as the name of the tune.
func Stem(file string) string {
	name := filepath.Base(file)
	if dot := strings.LastIndex(name, "."); dot > 0 {
		return name[:dot]
	}
	return name
}
