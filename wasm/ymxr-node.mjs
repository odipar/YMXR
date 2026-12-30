#!/usr/bin/env node
// Runs a tool of ymxr.wasm in Node, in the same way as its program
// (doc/tools.md 20):
//
//   node ymxr-node.mjs ymxs-to-sndh -silent < tune.json > tune.sndh
//
// Standard input, standard output, standard error and the exit code are those
// of the process. If an argument is the name of a file or a directory, the
// tool can read it. Of a directory, these are the files directly in it. The
// tools of doc/tools.md 3.1 therefore find their files. Standard input is read
// when the tool reads it. ymxr.wasm is the one beside this file, or the one in
// YMXR_WASM if that is set.

import { readFileSync, readSync, readdirSync, statSync } from "node:fs";
import { availableParallelism } from "node:os";
import { sep } from "node:path";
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

/** What made returns, or null if it throws. */
function attempt(made) {
  try {
    return made();
  } catch {
    return null;
  }
}

/** Adds the file or the directory at path to the files of the tool. For one
 *  that does not exist, the tool reports that itself. */
function add(path) {
  const status = attempt(() => statSync(path));
  if (!status?.isDirectory()) {
    if (status) files[path] = attempt(() => readFileSync(path));
    return;
  }
  const names = attempt(() => readdirSync(path));
  files[path + "/"] = names && new Uint8Array(0);
  for (const name of names ?? []) {
    const file = path + "/" + name;
    const status = attempt(() => statSync(file));
    // without a status it is a link to a file that does not exist
    if (status?.isFile() ?? true) {
      files[file] = status ? attempt(() => readFileSync(file)) : undefined;
    }
  }
}

for (const arg of flags) {
  if (arg.startsWith("-use")) {
    add(arg.slice(4)); // the bank for a host player (go/internal/sndh/bank.go)
  } else if (!arg.startsWith("-")) {
    add(arg);
  }
}

let whole;
/** All of standard input. The first read of a run calls this, so -help and a
 *  wrong call end before it. An export has several runs with the same input. */
function standardInput() {
  const chunks = [];
  while (!whole) {
    const chunk = Buffer.alloc(65536);
    let length = 0;
    try {
      length = readSync(0, chunk);
    } catch (error) {
      if (error.code === "EAGAIN") {
        // a non-blocking pipe or terminal that is empty now
        Atomics.wait(new Int32Array(new SharedArrayBuffer(4)), 0, 0, 10);
        continue;
      }
      // Windows reports the end of a pipe as an error
      if (error.code !== "EOF") throw error;
    }
    if (length === 0) whole = Buffer.concat(chunks);
    else chunks.push(chunk.subarray(0, length));
  }
  return whole;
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
  input: standardInput,
  files,
  cwd: process.cwd().split(sep).join("/"),
  onReport: (chunk) => process.stderr.write(chunk),
}, line => process.stderr.write(line + "\n"));
process.exitCode = result.exitCode;
process.stdout.on("error", () => {
  process.stderr.write(`${tool}: cannot write standard output\n`);
  process.exitCode = 2;
});
// an empty write fails too if the pipe is closed
if (result.output.length > 0) process.stdout.write(result.output);
