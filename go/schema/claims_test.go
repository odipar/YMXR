package schema_test

import (
	"reflect"
	"strings"
	"testing"

	"github.com/odipar/ymxs/go/check"
	"github.com/odipar/ymxs/go/text"

	"github.com/odipar/ymxr/go/schema"
	"github.com/odipar/ymxr/go/trace"
	"github.com/odipar/ymxr/go/ymxr"
)

// claimsTune is the tune of claims.json in the conformance kit of YMXS, with
// six rows that repeat to row 2. Timer C, effect 3, is claimed in rows 1 and
// 5 and restored in row 3. Timer D, effect 1, is claimed and restored in row
// 2, the repeat row.
const claimsTune = `{
  "format": "ymxs",
  "version": 14,
  "tunes": [
    {
      "title": "Claims and restores",
      "composer": "",
      "writer": "by hand",
      "rate": 50,
      "rows": 6,
      "repeat": 2,
      "sources": [
        {"name": "square 13", "repeat": 0, "values": [13,0]}
      ],
      "transformations": [],
      "registers": {
        "r8": [-4,5,-1]
      },
      "timerA": {
        "source": [1,-5],
        "target": [9,-5],
        "prescaler": [200,-5],
        "count": [100,-1,90,-3],
        "timerReset": [1,-5],
        "placeReset": [1,-5]
      },
      "timerC": {
        "source": [-1,1,-3,1],
        "target": [-1,8,-4],
        "prescaler": [-1,64,-4],
        "count": [-1,100,101,-3],
        "timerReset": [-1,1,-4],
        "placeReset": [-1,1,-4],
        "stop": [-3,1,-2],
        "claim": [-1,1,-3,1],
        "restore": [-3,1,-2]
      },
      "timerD": {
        "source": [-2,1,-3],
        "target": [-2,10,-3],
        "prescaler": [-2,50,-3],
        "count": [-2,120,-3],
        "timerReset": [-2,1,-3],
        "placeReset": [-2,1,-3],
        "claim": [-2,1,-3],
        "restore": [-2,1,-3]
      }
    }
  ]
}`

// claimsMade returns the columns of that tune.
func claimsMade(t *testing.T) schema.Made {
	t.Helper()
	multi, err := text.Read(claimsTune)
	if err != nil {
		t.Fatal(err)
	}
	if faults := check.Multi(multi); len(faults) > 0 {
		t.Fatalf("the structure is wrong: %v", faults)
	}
	out, err := schema.Of(multi.Tunes[0])
	if err != nil {
		t.Fatal(err)
	}
	return out
}

// claimsList is the list of that tune (SPEC.md 3.6.3). A claim in row N is an
// entry at the end of call N - 1. A claim in the repeat row is also an entry
// at the end of the call for the last row. A restore in row N is an entry at
// the end of call N.
var claimsList = ymxr.Claims{Entries: []ymxr.ClaimEntry{
	{Row: 0, Effect: 3},
	{Row: 1, Effect: 1},
	{Row: 2, Effect: 1, Restore: true},
	{Row: 3, Effect: 3, Restore: true},
	{Row: 4, Effect: 3},
	{Row: 5, Effect: 1},
}}

func TestTheClaimsOfAStructureAreTheClaimList(t *testing.T) {
	one := claimsMade(t)
	if !reflect.DeepEqual(one.Columns.Claims, claimsList) {
		t.Fatalf("the claim list is %+v, not %+v", one.Columns.Claims, claimsList)
	}
	if one.Columns.Effects&ymxr.ClaimList == 0 || !ymxr.HasClaims(one.Columns.Effects) {
		t.Fatalf("the effects used read %#x, and the tune has a claim list",
			one.Columns.Effects)
	}
}

func TestATuneWithAClaimListWritesVersion16AndReadsBack(t *testing.T) {
	written := file(t, claimsMade(t))
	if ymxr.GetWord(written, 4) != ymxr.VersionClaim {
		t.Fatalf("the tune file is version %d", ymxr.GetWord(written, 4))
	}
	at := ymxr.GetLong(written, ymxr.ClaimsAt)
	if !reflect.DeepEqual(written[at:at+len(claimsList.Bytes())], claimsList.Bytes()) {
		t.Fatalf("the list at %d is % x, not % x", at,
			written[at:at+len(claimsList.Bytes())], claimsList.Bytes())
	}
	read, err := ymxr.Read(written)
	if err != nil {
		t.Fatal(err)
	}
	if read.Version != ymxr.VersionClaim || !reflect.DeepEqual(read.Claims, claimsList) {
		t.Fatalf("the file reads back version %d and the list %+v", read.Version,
			read.Claims)
	}
}

func TestTheRecordOfAVersion16TuneHasTheClaimsAndTheRestores(t *testing.T) {
	rows := trace.Record(file(t, claimsMade(t)), 8)
	var keys []string
	for _, line := range strings.Split(strings.TrimSuffix(string(rows), "\n"), "\n")[1:] {
		claims, restores := "", ""
		if at := strings.Index(line, `"claims":`); at >= 0 {
			claims = line[at+9 : at+strings.Index(line[at:], "]")+1]
		}
		if at := strings.Index(line, `"restores":`); at >= 0 {
			restores = line[at+11 : at+strings.Index(line[at:], "]")+1]
		}
		keys = append(keys, claims+" "+restores)
	}
	// rows 0 to 5, and then rows 2 and 3 of the loop: the claims of a frame
	// are the entries at the end of the call before it, and its restores
	// those at the end of its call
	want := []string{" ", "[3] ", "[1] [1]", " [3]", " ", "[3] ", "[1] [1]", " [3]"}
	if !reflect.DeepEqual(keys, want) {
		t.Fatalf("the claims and the restores of the record are %q, not %q", keys, want)
	}
}
