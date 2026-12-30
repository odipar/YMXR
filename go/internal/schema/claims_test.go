package schema_test

import (
	"fmt"
	"reflect"
	"strings"
	"testing"

	"github.com/odipar/ymxs/go/check"
	"github.com/odipar/ymxs/go/text"

	"github.com/odipar/ymxr/go/internal/schema"
	"github.com/odipar/ymxr/go/internal/trace"
	"github.com/odipar/ymxr/go/internal/ymxr"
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

// A restore stops the timer, so a start after it writes the control and the
// count, also at the rate from before (SPEC.md 6, rule 3(b)). Each tune
// restores Timer A while an effect runs on it, claims it again and starts the
// source at the same rate. The start is in row 4 of the first one. In the
// second one it is in the repeat row, after a restore and a claim in the loop.
func TestAStartAfterARestoreWritesItsRate(t *testing.T) {
	for _, one := range []struct {
		repeat, source, claims string
		row                    int
	}{
		{"null", "[1,-3,1,-3]", "[1,-1,2,-1,1,-1,2,-1]", 4},
		{"2", "[1,-1,1,-5]", "[1,-4,2,-1,1]", 2},
	} {
		multi, err := text.Read(fmt.Sprintf(`{"format":"ymxs","version":15,"tunes":[{`+
			`"title":"t","composer":"","writer":"","rate":50,"rows":8,"repeat":%s,`+
			`"sources":[{"name":"square","repeat":0,"values":[15,0]}],"transformations":[],`+
			`"registers":{"r0":[200,-7],"r1":[0,-7],"r7":[62,-7]},"timerA":{"source":%s,`+
			`"target":[8,-7],"prescaler":[64,-7],"count":[96,-7],"claimRestore":%s}}]}`,
			one.repeat, one.source, one.claims))
		if err != nil {
			t.Fatal(err)
		}
		made, err := schema.Of(multi.Tunes[0])
		if err != nil {
			t.Fatal(err)
		}
		control := made.Columns.Column[ymxr.Effect+2][one.row]
		count := made.Columns.Column[ymxr.Effect+3][one.row]
		if control != 0x85 || count != 96 {
			t.Errorf("row %d with repeat %s: the control is %#x and the count is %d",
				one.row, one.repeat, control, count)
		}
	}
}
