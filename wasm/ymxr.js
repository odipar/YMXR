// The sixteen tools in a web page, eleven of YMXR and five of YMXS
// (doc/tools.md 20). A run is the same as one run of the program of the tool:
// it gets the flags and standard input, and returns standard output and the
// exit code. The lines of standard error arrive while it runs. The tools run
// in a Web Worker, one at a time in the order of the calls, from the
// ymxr.wasm beside this file.
//
//   import { run } from "./ymxr/ymxr.js";
//   const { exitCode, output, report } = await run("ymxs-to-sndh", ["-silent"], json,
//       { onReport: (line) => console.log(line) });
//
// As for the program, exitCode is 0 if the tool wrote its output, 1 for an
// error in the input and 2 for an error in the call.

import { runParallel } from "./ymxr-wasi.js";

const wasm = new URL("./ymxr.wasm", import.meta.url).href;
const script = new URL("./ymxr-worker.js", import.meta.url);

let worker;
let runs = 0;
let queue = Promise.resolve();
// the function that stops the current run, which stop() calls
let running;

function started() {
  worker ??= new Worker(script, { type: "module" });
  return worker;
}

function call(at, tool, flags, { input, files, onReport }, signal, module) {
  return new Promise((resolve, reject) => {
    const id = ++runs;
    const end = () => {
      at.removeEventListener("message", listen);
      at.removeEventListener("error", failed);
      at.removeEventListener("messageerror", failed);
      signal.removeEventListener("abort", abort);
    };
    const abort = () => {
      end();
      reject(new DOMException("The run was stopped", "AbortError"));
    };
    const failed = event => {
      end();
      reject(new Error(event.message ?? "The worker could not run the tool"));
    };
    const listen = ({ data }) => {
      if (data.id !== id) return;
      if (data.line !== undefined) {
        onReport?.(data.line);
        return;
      }
      end();
      if (data.error !== undefined) reject(new Error(data.error));
      else resolve(data);
    };
    if (signal.aborted) {
      abort();
      return;
    }
    at.addEventListener("message", listen);
    at.addEventListener("error", failed);
    at.addEventListener("messageerror", failed);
    signal.addEventListener("abort", abort, { once: true });
    try {
      at.postMessage({ id, wasm, module, tool, flags: [...flags], input, files },
        module ? [input.buffer] : []);
    } catch (error) {
      end();
      reject(error);
    }
  });
}

/**
 * Runs a tool once.
 *
 * @param tool the name of the tool: ymxs-to-sndh, ymxs-to-prg, ymxs-to-ymxr,
 *     ymxs-check or any other of the sixteen
 * @param flags the arguments of the tool, as for its program
 * @param input standard input: a Uint8Array, a string, an ArrayBuffer or an
 *     array of byte values
 * @param options onReport, a function that gets each line of standard error
 *     when the tool writes it; files, an object with the bytes of each file
 *     that the tool can read, by path; signal, an AbortSignal that stops the
 *     run, after which its {@code Promise} is rejected with an AbortError
 * @returns a {@code Promise} of { exitCode, output: Uint8Array, report:
 *     string }
 */
export function run(tool, flags = [], input = new Uint8Array(0), { onReport, files = {}, signal } = {}) {
  const bytes = typeof input === "string" ? new TextEncoder().encode(input)
      : input instanceof Uint8Array ? input : new Uint8Array(input);
  const one = async () => {
    if (signal?.aborted) throw new DOMException("The run was stopped before it started", "AbortError");
    const controller = new AbortController();
    const at = started();
    const stop = () => {
      if (controller.signal.aborted) return;
      controller.abort();
      at.terminate();
      worker = undefined;
    };
    const invoke = (tool, flags, options) => call(at, tool, flags, options, controller.signal);
    const pack = async (input, module) => {
      controller.signal.throwIfAborted();
      const packer = new Worker(script, { type: "module" });
      try {
        return await call(packer, "_ymxr-pack-columns", [], { input }, controller.signal, module);
      } finally {
        packer.terminate();
      }
    };
    const progress = [];
    running = stop;
    signal?.addEventListener("abort", stop, { once: true });
    try {
      const cores = globalThis.navigator?.hardwareConcurrency ?? 1;
      const { exitCode, output, report } = await runParallel(invoke, pack, cores,
        tool, flags, { input: bytes, files, onReport }, line => {
          progress.push(line + "\n");
          onReport?.(line);
        });
      return { exitCode, output, report: progress.join("") + report };
    } catch (error) {
      stop();
      throw error;
    } finally {
      signal?.removeEventListener("abort", stop);
      running = undefined;
    }
  };
  const done = queue.then(one, one);
  queue = done.catch(() => undefined);
  return done;
}

/**
 * {@link run} with the function for the lines of standard error as its fourth
 * argument, for a language that can pass a function to JavaScript but not an
 * object with options.
 */
export function runTool(tool, flags, input, onReport) {
  return run(tool, flags, input, { onReport });
}

/**
 * Stops the current run in the same way as its signal, for a language that
 * cannot pass an AbortSignal. Its {@code Promise} is rejected with an
 * AbortError, and the runs after it start as usual.
 */
export function stop() {
  running?.();
}
