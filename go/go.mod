module github.com/odipar/ymxr/go

go 1.26

// The two libraries this converts through: DTX's packer with its forty
// images, and YMXS's tune data structure. Both are at the
// releases the pom names for their Java artifacts.
require (
	github.com/odipar/dtx/go v0.16.0
	github.com/odipar/ymxs/go v0.14.0
)

require (
	github.com/odipar/maat/go v0.3.0 // indirect
	github.com/odipar/st4/go v0.1.11 // indirect
)
