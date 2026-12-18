# Run YMXR tools in a browser or Node

The WebAssembly archive contains the sixteen commands in `ymxr.wasm`,
twelve from YMXR and four from YMXS. Use the same flags and input
as for the [executables](../doc/tools.md).

## In a page

Serve the extracted directory over HTTP alongside your page. The
example uses `ymxr/`. Keep `ymxr.js`, `ymxr-worker.js`, `ymxr-wasi.js`
and `ymxr.wasm` together. Use `ymxr-node.mjs` for Node.

```js
import { run } from "./ymxr/ymxr.js";

const json = new TextEncoder().encode(structure);   // a YMXS structure
const { exitCode, output, report } = await run("ymxs-to-sndh", [], json, {
  // standard error, a line at a time
  onReport: (line) => console.log(line),
});
// exitCode 0: output is the SNDH file; 1: the structure was rejected,
// and the last line of report says why; 2: the call is wrong
```

`run(tool, flags, input, options)` accepts a string or `Uint8Array`.
The `Promise` resolves to `{ exitCode, output, report }`. Read the
output bytes from `output` and the complete standard error from `report`.

| Option | Use |
|---|---|
| `onReport` | Receive each diagnostic line as it arrives. |
| `files` | Map input paths to bytes for named files. |
| `signal` | Cancel with an `AbortSignal`. The `Promise` rejects with `AbortError`. |

One worker compiles the module once and processes calls in order.
On hosts with at least two cores, a large `ymxs-to-prg` export can
distribute column jobs across up to eight workers. Node uses worker
threads. The exporter selects the ring and assembles the result.

| file | call |
|---|---|
| SNDH | `run("ymxs-to-sndh", flags, json)` |
| TOS program | `run("ymxs-to-prg", flags, json)` |
| tune file, or multi file | `run("ymxs-to-ymxr", flags, json)` |
| the check of the structure | `run("ymxs-check", [], json)` |

`ymxs-check` passes valid input through and reports warnings.
Invalid input produces empty output and exit code 1. `ymxs-to-sndh`
and `ymxs-to-prg` also check the structure on input. See the
[flag table](../doc/tools.md#2-the-sixteen-tools) for each command.

## From .NET in the browser

Import `ymxr.js` with `JSHost.ImportAsync` and an absolute URL.
The runtime resolves relative paths against `_framework/`.

`runTool` accepts the report callback as its fourth argument and
also accepts a byte array for input. Read `exitCode`, `output` and
`report` on the returned object. Use `stop()` to cancel.

```csharp
[JSImport("runTool", "ymxr")]
static partial Task<JSObject> RunTool(string tool,
    [JSMarshalAs<JSType.Array<JSType.String>>] string[] flags,
    [JSMarshalAs<JSType.Array<JSType.Number>>] byte[] input,
    [JSMarshalAs<JSType.Function<JSType.String>>] Action<string> report);

[JSImport("stop", "ymxr")]
static partial void Stop();
```

## Under Node

```sh
node ymxr-node.mjs ymxs-to-sndh -silent < tune.json > tune.sndh
```

Standard input, standard output, standard error and the exit code are
the process's. `YMXR_WASM` names a module other than the one beside the
script.

## What the module needs

The module is a WASI preview 1 command module, its first argument the
tool. It imports 21 WASI functions, which `ymxr-wasi.js` supplies with no
dependency beyond WebAssembly, `TextEncoder`, `crypto` and `performance`.

The tools write the same bytes, the same report and the same exit code
as the executables of the same release, and `ymxs-check` those of YMXS's
executable of the version YMXR's go.mod requires, which `WasmTest` reads
the module against.
