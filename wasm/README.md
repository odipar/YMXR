# Run YMXR tools in a browser or Node

`ymxr.wasm` runs sixteen tools, twelve from YMXR and four from YMXS, with
the [native flags and input](../doc/tools.md).

Download Steen's [*Hydrophobic Sealant*][song] as `hydrophobic.ymxs`.
Both examples convert this RhYMe export to SNDH.

[song]: https://github.com/odipar/YMXS/blob/169ecf25bd47723e8a71c43fca53dba1dbe9f81b/doc/tunes/hydrophobic.ymxs

## In a page

Serve the page and `hydrophobic.ymxs` from the same directory over
HTTP. Put `ymxr.js`, `ymxr-worker.js`, `ymxr-wasi.js` and `ymxr.wasm`
together in `ymxr/`. In a module script, pass the file bytes to `run`.

```js
import { run } from "./ymxr/ymxr.js";

const response = await fetch("./hydrophobic.ymxs");
if (!response.ok) throw new Error(response.statusText);
const json = new Uint8Array(await response.arrayBuffer());
const { exitCode, output, report } = await run("ymxs-to-sndh", [], json, {
  onReport: line => console.log(line),
});
```

`run(tool, flags, input, options)` accepts a string or `Uint8Array`.
The promise resolves to `{ exitCode, output, report }`. The report
contains all diagnostics. On success (0), `output` contains the SNDH
bytes. For rejected input (1), check the last line of `report`.
Exit 2 indicates an invalid invocation or I/O failure.

| Option | Use |
|---|---|
| `onReport` | Receive each diagnostic line as it arrives. |
| `files` | Map input paths to bytes for named files. |
| `signal` | Cancel with an `AbortSignal`. The `Promise` rejects with `AbortError`. |

One worker compiles once and runs calls in order. With at least two cores,
a large `ymxs-to-prg` export can use up to eight workers for columns
(worker threads in Node). The exporter selects the ring and assembles the
result.

| file | call |
|---|---|
| SNDH | `run("ymxs-to-sndh", flags, json)` |
| TOS program | `run("ymxs-to-prg", flags, json)` |
| tune file, or multi file | `run("ymxs-to-ymxr", flags, json)` |
| the check of the structure | `run("ymxs-check", [], json)` |

`ymxs-check` passes valid input through and reports warnings.
Invalid input produces empty output and exit code 1. `ymxs-to-sndh`
and `ymxs-to-prg` also check the structure on input. See the
[flag table](../doc/tools.md#2-commands) for each command.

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

Run from the extracted directory with the tune beside `ymxr-node.mjs`.

```sh
node ymxr-node.mjs ymxs-to-sndh -silent < hydrophobic.ymxs > tune.sndh
```

The tool uses the Node process's standard streams and exit code.
Set `YMXR_WASM` to load a different module.

## What the module needs

The module is a WASI preview 1 command module, its first argument the
tool. It imports 21 WASI functions, which `ymxr-wasi.js` supplies with no
dependency beyond WebAssembly, `TextEncoder`, `crypto` and `performance`.

The WebAssembly tools match the output bytes, reports and exit codes of
the native executables for the same release. For `ymxs-check`, `WasmTest`
compares the module with the YMXS executable at the version required by
YMXR's `go.mod`.
