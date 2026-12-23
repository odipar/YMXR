#!/usr/bin/env node
// Runs a tool of ymxr.wasm in Node, in the same way as its program
// (doc/tools.md 20):
//
//   node ymxr-node.mjs ymxs-to-sndh -silent < tune.json > tune.sndh
//
// Standard input, standard output, standard error and the exit code are those
// of the process. If an argument is the name of a file or a directory, the
// tool can read it. Of a directory, these are the files directly in it.
// ymxr-multi and ymxr-check therefore find their files. In that case standard
// input is not read. ymxr.wasm is the one beside this file, or the one in
// YMXR_WASM if that is set.

import { readFileSync, readdirSync, statSync } from "node:fs";
import { availableParallelism } from "node:os";
import { join } from "node:path";
import { setFlagsFromString } from "node:v8";
import { Worker } from "node:worker_threads";
import { run, runParallel } from "./ymxr-wasi.js";

// V8 compiles JavaScript that runs often in background threads. If such a
// compilation needs a garbage collection, it waits for the main thread. At
// exit the main thread waits for the compilations, so that the process hangs
// after it has written its output (nodejs/node issue 54918). These flags turn
// off the background compilation, also in the workers for the columns.
// WebAssembly has separate compilers, which these flags do not change.
setFlagsFromString("--no-maglev --no-turbofan --no-concurrent-sparkplug");

const [tool, ...flags] = process.argv.slice(2);
const files = {};
let named = false;
for (const arg of flags) {
  if (arg.startsWith("-use")) {
    // -useFILE: FILE is the bank for a host player (go/sndh/bank.go)
    try {
      files[arg.slice(4)] = readFileSync(arg.slice(4));
    } catch {
      // the tool reports the missing file
    }
    continue;
  }
  if (arg.startsWith("-")) {
    continue;
  }
  named = true;
  try {
    if (statSync(arg).isDirectory()) {
      for (const name of readdirSync(arg)) {
        const path = join(arg, name);
        if (statSync(path).isFile()) {
          files[path] = readFileSync(path);
        }
      }
    } else {
      files[arg] = readFileSync(arg);
    }
  } catch {
    // if the file does not exist here, the tool reports that itself
  }
}
/** Reads all of standard input as a stream. A single read can fail for a pipe
 *  that is still empty. */
async function standardInput() {
  if (process.stdin.isTTY) {
    return new Uint8Array(0);
  }
  const chunks = [];
  for await (const chunk of process.stdin) {
    chunks.push(chunk);
  }
  return Buffer.concat(chunks);
}

const wasm = process.env.YMXR_WASM ?? new URL("./ymxr.wasm", import.meta.url);
const module = await WebAssembly.compile(readFileSync(wasm));
const invoke = (tool, flags, options) => run(module, tool, flags, options);
const start = () => {
  const worker = new Worker(new URL("./ymxr-worker.js", import.meta.url));
  let ended;
  worker.on("message", data => {
    if (data.line === undefined) ended(data.error && new Error(data.error), data);
  });
  worker.on("error", error => ended(error));
  worker.on("exit", code => ended(new Error(`column worker exited with code ${code}`)));
  return {
    run: (tool, flags, input) => new Promise((resolve, reject) => {
      ended = (error, data) => error ? reject(error) : resolve(data);
      worker.postMessage({ module, tool, flags, input });
    }),
    end: () => worker.terminate(),
  };
};
const result = await runParallel(invoke, start, availableParallelism(), tool ?? "", flags, {
  input: named ? new Uint8Array(0) : await standardInput(),
  files,
  onReport: (chunk) => process.stderr.write(chunk),
}, line => process.stderr.write(line + "\n"));
process.stdout.write(result.output);
process.exitCode = result.exitCode;
