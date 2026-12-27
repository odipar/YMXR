// Runs wasm/ymxr.js as in a page, but in Node (doc/tools.md 20.6). The
// scripts and the module are copied into a separate directory, as a web
// server would have them. The Web Worker of ymxr.js is a thread of
// worker_threads, with the self, postMessage and fetch that a worker in a
// page has. WasmTest runs this file, with the module that it built in
// YMXR_WASM:
//
//   YMXR_WASM=ymxr.wasm node --test src/test/js/ymxr.test.mjs

import assert from "node:assert/strict";
import { copyFile, mkdtemp, readFile, rm, writeFile } from "node:fs/promises";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { after, test } from "node:test";
import { pathToFileURL } from "node:url";
import { Worker as Thread } from "node:worker_threads";

const served = await mkdtemp(join(tmpdir(), "ymxr-page-"));
after(() => rm(served, { recursive: true, force: true }));
for (const script of ["ymxr.js", "ymxr-worker.js", "ymxr-wasi.js"]) {
  await copyFile(join("wasm", script), join(served, script));
}
await copyFile(process.env.YMXR_WASM ?? "wasm/ymxr.wasm", join(served, "ymxr.wasm"));

// The functions with which a worker in a page receives and sends its
// messages. A message that is sent before the script of the worker has
// started waits for it, as in a browser.
const prelude = join(served, "worker-prelude.mjs");
await writeFile(prelude, `
import { parentPort, workerData } from "node:worker_threads";
import { readFile } from "node:fs/promises";
globalThis.self = globalThis;
globalThis.postMessage = (message, transfer) => parentPort.postMessage(message, transfer);
globalThis.fetch = async (url) => new Response(await readFile(new URL(url)),
  { headers: { "content-type": "application/wasm" } });
const early = [];
parentPort.on("message", (data) => (self.onmessage ? self.onmessage({ data }) : early.push(data)));
await import(workerData.script);
for (const data of early) self.onmessage({ data });
`);

// The Web Workers that ymxr.js starts, one for each thread. The script of the
// worker with the number absent does not load.
Object.defineProperty(globalThis, "navigator", { value: { hardwareConcurrency: 12 } });
let started = 0;
let terminated = 0;
let absent;
globalThis.Worker = class {
  constructor(script) {
    if (++started === absent) script = new URL("absent.js", script);
    this.thread = new Thread(pathToFileURL(prelude), { workerData: { script: String(script) } });
    // In a page the worker runs as long as the page. Here the process must be
    // able to end after the tests.
    this.thread.unref();
    this.listening = new Map();
  }
  postMessage(message, transfer) {
    this.thread.postMessage(message, transfer);
  }
  addEventListener(type, listener) {
    const heard = (data) => listener(type === "message" ? { data } : data);
    if (!this.listening.has(type)) this.listening.set(type, new Map());
    this.listening.get(type).set(listener, heard);
    this.thread.on(type, heard);
  }
  removeEventListener(type, listener) {
    const heard = this.listening.get(type)?.get(listener);
    if (heard) this.thread.off(type, heard);
    this.listening.get(type)?.delete(listener);
  }
  terminate() {
    terminated++;
    this.thread.terminate();
  }
};

const page = await import(pathToFileURL(join(served, "ymxr.js")));
const wasi = await import(pathToFileURL(join(served, "ymxr-wasi.js")));
const module = await WebAssembly.compile(await readFile(join(served, "ymxr.wasm")));

const dump = await readFile("ym/test/DBA 2.ym");
const structure = (await page.run("ym-to-ymxs", ["-silent"], dump)).output;

// DTX7, the default, needs more time to pack a table. Its tests use shorter
// dumps, one tune and a set of two, and the tests with the longer dump pack
// it as DTX3.
const shorter = await Promise.all(["Turrican - world 4-3", "capture"].map(async (name) =>
  (await page.run("ym-to-ymxs", ["-silent"], await readFile(`ym/test/${name}.ym`))).output));
const pair = (await page.run("ymxs-merge", ["-silent"], Buffer.concat(shorter))).output;

/** A report without its lines of progress, whose number depends on the time
 *  (WasmTest). */
const steady = (report) =>
  report.split("\n").filter((line) => !/^ {2}(packing the columns|read) \d+ of \d+ \(\d+%\)$/.test(line)).join("\n");

/** A run in this thread, with only the WASI functions. The run in the worker
 *  is compared with it. */
async function direct(tool, flags, input, files) {
  const ran = await wasi.run(module, tool, flags, { input, files });
  return { exitCode: ran.exitCode, output: ran.output, report: new TextDecoder().decode(ran.report) };
}

/** Compares two runs. The exit code and the report come first, because the
 *  difference of two long outputs needs much memory to print. */
function same(ran, expected, what) {
  assert.equal(ran.exitCode, expected.exitCode, what);
  assert.equal(ran.report, expected.report, what);
  assert.ok(Buffer.from(ran.output).equals(expected.output), what ?? "the output");
}

test("a run writes the bytes, the report and the exit code of the run in this thread", async () => {
  const lines = [];
  const ran = await page.run("ymxs-to-sndh", ["-dtx3"], structure, { onReport: (line) => lines.push(line) });
  const expected = await direct("ymxs-to-sndh", ["-dtx3"], structure);
  assert.equal(ran.exitCode, 0);
  assert.deepEqual(ran.output, expected.output);
  assert.equal(steady(ran.report), steady(expected.report));
  assert.equal(lines.join("\n") + "\n", ran.report, "each line of standard error, as it is written");
});

test("runs end in the order they are asked for", async () => {
  const ended = [];
  await Promise.all([
    page.run("ymxs-to-sndh", ["-dtx3", "-silent"], structure).then(() => ended.push("sndh")),
    page.run("ymxs-to-prg", ["-dtx3", "-silent"], structure).then(() => ended.push("prg")),
    page.run("ymxr-check", [], dump).then(() => ended.push("check")),
  ]);
  assert.deepEqual(ended, ["sndh", "prg", "check"]);
});

test("runTool reads an array of byte values and calls back with each line", async () => {
  const lines = [];
  const ran = await page.runTool("ymxs-check", [], [...structure], (line) => lines.push(line));
  assert.equal(ran.exitCode, 0);
  assert.deepEqual(ran.output, structure, "ymxs-check passes the structure on");
  assert.match(lines.at(-1), /every rule of SPEC\.md 6 is satisfied/);
});

test("a call uses the bytes and the flags at the time of the call", async () => {
  const expected = await direct("ymxs-check", ["-silent"], structure);
  for (const input of [new Uint8Array(structure), new Uint8Array(structure).buffer]) {
    const flags = ["-silent"];
    const running = page.run("ymxs-check", flags, input);
    new Uint8Array(input.buffer ?? input).fill(0);
    flags.push("-z");
    same(await running, expected);
  }
  const files = { "tune.json": new Uint8Array(shorter[0]) };
  const running = page.run("ymxs-to-ymxr", ["-silent", "tune.json"], "", { files });
  files["tune.json"].fill(0);
  const named = await direct("ymxs-to-ymxr", ["-silent"], shorter[0]);
  same(await running, named);
  const text = { "tune.json": new TextDecoder().decode(shorter[0]) };
  same(await page.run("ymxs-to-ymxr", ["-silent", "tune.json"], "", { files: text }), named);
});

test("a wrong call exits 2 as the executable does", async () => {
  const ran = await page.run("ymxs-to-sndh", ["-z"], structure);
  assert.equal(ran.exitCode, 2);
  assert.equal(ran.output.length, 0);
});

test("a wrong call and -help of a DTX7 export end before the workers start", async () => {
  for (const [tool, ...flags] of [
    ["ymxs-to-ymxr", "-z"], ["ymxs-to-ymxr", "-help"], ["ymxs-to-ymxr", "-k3"], ["ymxs-to-ymxr", "-d0"],
    ["ymxs-to-sndh", "-z"], ["ymxs-to-sndh", "-help"], ["ymxs-to-sndh", "-vbl", "-tc"],
    ["ymxs-to-prg", "-z"], ["ymxs-to-prg", "-help"], ["ymxs-to-prg", "-rX"], ["ymxs-to-prg", "-fillX"],
  ]) {
    const called = [tool, "-dtx7", ...flags].join(" ");
    const before = started;
    const ran = await page.run(tool, ["-dtx7", ...flags], shorter[0]);
    assert.deepEqual(ran, await direct(tool, ["-dtx7", ...flags], shorter[0]), called);
    assert.equal(started, before, called);
  }
});

test("PRG workers preserve the selected ring, output and report", async () => {
  const files = { "tune.json": structure };
  for (const [input, ...flags] of [
    [structure, "-dtx3"], [structure, "-dtx3", "-perf"], [undefined, "-dtx3", "-m960", "tune.json"],
  ]) {
    const before = started;
    const lines = [];
    const ran = await page.run("ymxs-to-prg", flags, input, { files, onReport: line => lines.push(line) });
    const expected = await direct("ymxs-to-prg", flags, input, files);
    assert.equal(started - before, 8);
    assert.equal(ran.exitCode, 0);
    assert.deepEqual(ran.output, expected.output);
    assert.equal(steady(ran.report), steady(expected.report));
    assert.equal(lines.join("\n") + "\n", ran.report);
  }
});

// A tool that packs a table again after the workers reports it, as the test
// after this one checks. So the reports are the same only where the tool has
// the tables of the workers.
test("DTX7 workers preserve the output and report of each export", async () => {
  const files = { "tune.json": shorter[0] };
  for (const [input, tool, ...flags] of [
    [shorter[0], "ymxs-to-ymxr"],
    [shorter[0], "ymxs-to-sndh", "-dtx7", "-k2"],
    [undefined, "ymxs-to-prg", "-dtx7", "-m96", "-d2", "-perf", "tune.json"],
    [pair, "ymxs-to-ymxr", "-dtx7"],
  ]) {
    const called = [tool, ...flags].join(" ");
    const before = started;
    const lines = [];
    const ran = await page.run(tool, flags, input, { files, onReport: line => lines.push(line) });
    const expected = await direct(tool, flags, input, files);
    assert.equal(started - before, 8, called);
    assert.equal(ran.exitCode, 0, ran.report);
    assert.deepEqual(ran.output, expected.output, called);
    assert.equal(steady(ran.report), steady(expected.report), called);
    assert.equal(lines.join("\n") + "\n", ran.report, called);
    // The tool prints lines of this kind too, after those of the page, if it
    // runs for more than a second.
    const jobs = lines.map(line => line.match(/packing the columns (\d+) of (\d+) /)).filter(Boolean);
    assert.equal(jobs[0][1], "0", called);
    assert.ok(jobs.some(([, done, total]) => done === total), `${called}: a line has all jobs`);
  }
});

// The tool reports a column that the plan does not have, so the reports are the
// same only if the plan has every column with every ring that the tool uses.
test("the plan of a program has the columns that the tool packs, for each flag", async () => {
  for (const [input, ...flags] of [
    ...["-k1", "-k4", "-m96", "-period2", "-copies", "-perf", "-share", "-separate", "-unheard", "-raster"]
      .map(flag => [shorter[0], flag]),
    [pair, "-perf"],
  ]) {
    flags.push("-dtx3", "-silent");
    const { output: jobs } = await direct("_ymxr-plan-prg", flags, input);
    assert.ok(jobs.length > 0, flags[0]);
    const { output: packed } = await direct("_ymxr-pack-columns", [], jobs);
    const ran = await direct("_ymxr-assemble-prg", flags, input, { "/.ymxr-packed-columns": packed });
    same(ran, await direct("ymxs-to-prg", flags, input), flags[0]);
  }
});

test("a tool reports that it packed a table again after the workers", async () => {
  for (const [tool, ...flags] of [["ymxs-to-ymxr"], ["ymxs-to-sndh"], ["ymxs-to-prg", "-m96"]]) {
    flags.push("-dtx7", "-k2", "-silent");
    // the workers have the table of another tune
    const other = await direct("_ymxr-plan-rows", [tool, ...flags], shorter[0]);
    const ran = await direct("_ymxr-assemble-rows", [tool, ...flags], shorter[1],
      { "/.ymxr-packed-rows": other.output });
    const expected = await direct(tool, flags, shorter[1]);
    assert.deepEqual(ran.output, expected.output, tool);
    assert.equal(ran.report, expected.report
      + `${tool}: warning: the tool packed a table again that the workers had packed\n`);
  }
});

test("the workers pack the DTX7 table of the tune that -unheard leaves", async () => {
  // voice A has volume 0 from row 0, and row 1 sets its period
  const written = JSON.parse(new TextDecoder().decode(shorter[0]));
  const { rows, registers } = written.tunes[0];
  registers.r0 = [1, 2, 2 - rows];
  registers.r8 = [0, 1 - rows];
  const input = new TextEncoder().encode(JSON.stringify(written));
  const plan = async (input, ...flags) => {
    const planned = await direct("_ymxr-plan-rows", ["ymxs-to-ymxr", "-dtx7", ...flags, "-silent"], input);
    assert.equal(planned.exitCode, 0, planned.report);
    return planned.output;
  };
  const heard = (await direct("ymxs-check", ["-unheard", "-silent"], input)).output;
  assert.notDeepEqual(await plan(heard), await plan(input), "the flag changes the table");
  assert.deepEqual(await plan(input, "-unheard"), await plan(heard));
});

test("the tool packs the columns itself only if a step of the packing fails", async () => {
  const failures = {
    "ends with an error": () => ({ exitCode: 1, output: new Uint8Array(0), report: new Uint8Array(0) }),
    "does not run": () => {
      throw new RangeError("out of memory");
    },
  };
  for (const [tool, flags, input, assembly, ...steps] of [
    ["ymxs-to-ymxr", ["-dtx7", "-k2", "-silent"], shorter[0], "_ymxr-assemble-rows", "_ymxr-run-job", "_ymxr-end-round"],
    ["ymxs-to-prg", ["-dtx3", "-silent"], structure, "_ymxr-assemble-prg", "_ymxr-pack-columns"],
  ]) {
    const expected = await direct(tool, flags, input);
    for (const failing of [undefined, ...steps]) {
      for (const [what, failure] of Object.entries(failing ? failures : { "no step fails": undefined })) {
        const called = [];
        const run = async (tool, flags, options) => {
          called.push(tool);
          return tool === failing ? failure() : wasi.run(module, tool, flags, options);
        };
        let ended = 0;
        const start = () => ({ run: (tool, flags, input) => run(tool, flags, { input }), end: () => ended++ });
        const lines = [];
        const ran = await wasi.runParallel(run, start, 3, tool, flags, { input }, line => lines.push(line));
        assert.deepEqual(ran.output, expected.output, `${failing} ${what}`);
        assert.equal(called.at(-1), failing ? tool : assembly, `${failing} ${what}`);
        assert.equal(ended, 3, `${failing} ${what}`);
        assert.deepEqual(lines, failing ? [`${tool}: warning: one thread packs the columns, because a worker`
          + ` failed: ${what === "does not run" ? "out of memory" : "a job ended with an error"}`] : []);
      }
    }
  }
});

test("an export has the same output if the script of a worker does not load", async () => {
  for (const [tool, flags, input] of [
    ["ymxs-to-ymxr", ["-dtx7"], shorter[0]],
    ["ymxs-to-prg", ["-dtx3"], structure],
  ]) {
    assert.equal((await page.run("ymxs-check", ["-silent"], shorter[0])).exitCode, 0);
    const before = started;
    absent = before + 2;
    const ran = await page.run(tool, flags, input);
    absent = undefined;
    assert.equal(started - before, 8, tool);
    assert.equal(ran.exitCode, 0, ran.report);
    assert.deepEqual(ran.output, (await direct(tool, flags, input)).output, tool);
    assert.match(ran.report, new RegExp(`^${tool}: warning: one thread packs the columns, because a worker failed: `, "m"));
    assert.equal((await page.run("ymxs-check", ["-silent"], shorter[0])).exitCode, 0);
    assert.equal(started - before, 8, `${tool}: the worker of the page is still the same`);
  }
});

test("a thread packs in one instance, which begins with less than 16 MB", async () => {
  const { Instance } = WebAssembly;
  const first = [];
  WebAssembly.Instance = function (...values) {
    const instance = new Instance(...values);
    first.push(instance.exports.memory.buffer.byteLength);
    return instance;
  };
  const flags = ["-dtx7", "-silent"];
  try {
    const run = (tool, flags, options) => wasi.run(module, tool, flags, options);
    const start = () => ({ run: (tool, flags, input) => run(tool, flags, { input }), end() {} });
    const ran = await wasi.runParallel(run, start, 4, "ymxs-to-ymxr", flags, { input: pair });
    assert.deepEqual(ran.output, (await direct("ymxs-to-ymxr", flags, pair)).output);
  } finally {
    WebAssembly.Instance = Instance;
  }
  assert.equal(first.length, 1);
  assert.ok(first[0] < 16 << 20, `${first[0]} bytes`);
});

test("stopping a parallel export ends its workers", async () => {
  for (const [input, flags] of [[structure, ["-dtx3"]], [shorter[0], ["-dtx7"]]]) {
    const before = terminated;
    const stopped = page.run("ymxs-to-prg", flags, input, {
      onReport: line => {
        if (/packing the columns 0 of /.test(line)) setTimeout(() => page.stop(), 10);
      },
    });
    await assert.rejects(stopped, { name: "AbortError" });
    assert.equal(terminated - before, 9, flags.join(" "));
  }
  assert.equal((await page.run("ymxs-to-prg", ["-dtx3", "-silent", "-m960"], structure)).exitCode, 0);
});

test("stop() ends the run in progress, and the run after it starts another worker", async () => {
  const stopped = page.run("ymxs-to-sndh", ["-dtx3", "-copies"], structure);
  // the run starts when the queue reaches it, in the next turn of the event
  // loop
  await new Promise((resolve) => setTimeout(resolve, 0));
  page.stop();
  await assert.rejects(stopped, { name: "AbortError" });
  const next = await page.run("ymxs-to-sndh", ["-dtx3", "-silent"], structure);
  assert.equal(next.exitCode, 0);
  assert.deepEqual(next.output, (await direct("ymxs-to-sndh", ["-dtx3", "-silent"], structure)).output);
});

test("a signal stops a run, and one aborted already stops it before it starts", async () => {
  const controller = new AbortController();
  const stopped = page.run("ymxs-to-sndh", ["-dtx3", "-copies"], structure, { signal: controller.signal });
  await new Promise((resolve) => setTimeout(resolve, 0));
  controller.abort();
  await assert.rejects(stopped, { name: "AbortError" });
  await assert.rejects(page.run("ymxs-to-sndh", ["-dtx3"], structure, { signal: AbortSignal.abort() }),
    { name: "AbortError" });
  assert.equal((await page.run("ymxs-to-prg", ["-dtx3", "-silent"], structure)).exitCode, 0);
});

test("stop() cancels a call in the turn in which it is made", async () => {
  const stopped = page.run("ymxs-to-sndh", ["-dtx3", "-silent"], structure);
  const next = page.run("ymxs-check", ["-silent"], structure);
  page.stop();
  await assert.rejects(stopped, { name: "AbortError" });
  assert.equal((await next).exitCode, 0);
});

test("a call that waits for another one ends when its signal is aborted", async () => {
  const controller = new AbortController();
  const ended = [];
  const first = page.run("ymxs-to-sndh", ["-dtx3", "-silent"], structure).then(() => ended.push("first"));
  const waiting = page.run("ymxs-check", [], structure, { signal: controller.signal });
  controller.abort();
  await assert.rejects(waiting, { name: "AbortError" });
  assert.deepEqual(ended, []);
  await first;
});

test("stop() with no run in progress leaves the next run as it is", async () => {
  page.stop();
  assert.equal((await page.run("ymxs-to-prg", ["-dtx3", "-silent"], structure)).exitCode, 0);
});
