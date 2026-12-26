# Run YMXR tools in a browser or Node

The YMXR tools also run in a web page or in Node, without an
installation. `ymxr.wasm` has sixteen tools, eleven from YMXR and five
from YMXS. Download the [WebAssembly release][release], and use the
module and the scripts of the same release together. `-help` lists the
flags of a tool.

[release]: https://github.com/odipar/YMXR/releases

Download Steen's [*Hydrophobic Sealant*][song] as `hydrophobic.ymxs`.
Both examples convert this [RhYMe](https://rhyme.st/) export to SNDH.

[song]: https://raw.githubusercontent.com/odipar/YMXS/main/doc/tunes/hydrophobic.ymxs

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
Its `Promise` resolves to `{ exitCode, output, report }`. The report
contains all diagnostics. On success (0), `output` contains the SNDH
bytes. For rejected input (1), check the last line of `report`.
Exit 2 indicates an invalid invocation or I/O failure.

| Option | Use |
|---|---|
| `onReport` | Receive each diagnostic line as it arrives. |
| `files` | Map input paths to a string or bytes for named files. |
| `signal` | Cancel the call with an `AbortSignal`. The `Promise` rejects with `AbortError`. |

The module is compiled once, in a worker, and runs your calls one after
another. On a computer with two cores or more, a large export with
`ymxs-to-prg` packs its columns in up to eight workers, or worker
threads in Node. In DTX7, the default, this is also true for
`ymxs-to-sndh` and `ymxs-to-ymxr`. With `-dtx4` to `-dtx6` one thread
packs the columns of every export. If a worker does not load, the export
continues on one thread, and the report has a warning.

Workers need more memory than one thread. In Chrome, a set of five tunes
in DTX7 needed 580 MB with eight workers, and 208 MB on one thread.

| file | call |
|---|---|
| SNDH | `run("ymxs-to-sndh", flags, json)` |
| TOS program | `run("ymxs-to-prg", flags, json)` |
| tune file, or multi file | `run("ymxs-to-ymxr", flags, json)` |
| the check of the structure | `run("ymxs-check", [], json)` |

`ymxs-check` passes valid input through and reports warnings.
Invalid input produces empty output and exit code 1. `ymxs-to-sndh`
and `ymxs-to-prg` also check the structure on input. See the
[command table][commands] for flags and input formats.

[commands]: https://github.com/odipar/YMXR/blob/main/doc/tools.md#2-commands

## From .NET in the browser

Import `ymxr.js` with `JSHost.ImportAsync` and an absolute URL.
The runtime resolves relative paths against `_framework/`.

`runTool` accepts the report callback as its fourth argument and
also accepts a byte array for input. Read `exitCode`, `output` and
`report` on the returned object. Use `stop()` to cancel the
oldest call that has not ended.

```csharp
[JSImport("runTool", "ymxr")]
internal static partial Task<JSObject> RunTool(string tool,
    [JSMarshalAs<JSType.Array<JSType.String>>] string[] flags,
    [JSMarshalAs<JSType.Array<JSType.Number>>] byte[] input,
    [JSMarshalAs<JSType.Function<JSType.String>>] Action<string> report);

[JSImport("stop", "ymxr")]
internal static partial void Stop();
```

## Under Node

The scripts need Node 18.14 or later, and the `package.json` beside them.
Put the tune beside `ymxr-node.mjs` and run from the extracted folder.

```sh
node ymxr-node.mjs ymxs-to-sndh -help
node ymxr-node.mjs ymxs-to-sndh -silent < hydrophobic.ymxs > tune.sndh
```

The tool uses the Node process's standard streams and exit code.
Set `YMXR_WASM` to load a different module.

## What the module needs

The module is a WASI preview 1 command module, its first argument the
tool. It imports 20 WASI functions, which `ymxr-wasi.js` supplies with no
dependency beyond WebAssembly, `TextEncoder`, `crypto` and `performance`.

The WebAssembly tools match the output bytes, reports and exit codes of
the native executables for the same release. For `ymxs-check`, `WasmTest`
compares the module with the YMXS executable at the version required by
YMXR's `go.mod`.
