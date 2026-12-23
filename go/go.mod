module github.com/odipar/ymxr/go

go 1.26

// The two libraries this converts through: DTX's packer with its
// seventy-nine images, and YMXS's tune data structure. Both are at the
// releases the pom names for their Java artifacts. The packer of DTX7 is in
// MAAT, and the WebAssembly module divides its work over several programs.
require (
	github.com/odipar/dtx/go v0.19.2
	github.com/odipar/maat/go v0.5.2
	github.com/odipar/ymxs/go v0.19.0
)

require github.com/odipar/st4/go v0.1.11 // indirect
