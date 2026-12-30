// The WASI host for ymxr.wasm (doc/tools.md 20). Standard input is a buffer,
// or a function that returns one. Standard output and standard error are
// written into buffers. It also has the arguments, the clocks, random bytes,
// PWD, and a read-only directory with the files of the caller, which is open
// as "/". A run makes an instance of the module, runs it to its end, and
// returns the exit code and the output. The steps of a packing run in one
// instance (startAgain). A Web Worker (ymxr-worker.js) and Node (ymxr-node.mjs)
// use the same file. It therefore only uses what both have: WebAssembly,
// TextEncoder, crypto and performance.

const SUCCESS = 0;
const ACCES = 2;
const BADF = 8;
const IO = 29;
const ISDIR = 31;
const NOENT = 44;
const NOTDIR = 54;
const ROFS = 69;

const CHARACTER_DEVICE = 2;
const DIRECTORY = 3;
const REGULAR_FILE = 4;

// oflags of path_open
const CREAT = 1;
const DIRECTORY_FLAG = 2;
const TRUNC = 8;

/** A call of proc_exit by the tool, which ends the run with this code. */
class Exit {
  constructor(code) {
    this.code = code;
  }
}

/** The files as a tree, from a path to the names in a directory or to the
 *  bytes of a file. The path "" is the root. A key "a/b.ym" makes the
 *  directory "a", and a key "a/" also an empty one. The value null is for a
 *  file or a directory that cannot be read, and undefined for a name whose file
 *  does not exist. A key without "/" at its start is relative to cwd, as an
 *  argument of the tool is. */
function tree(files, cwd) {
  const nodes = new Map([["", { names: new Set() }]]);
  for (const [path, data] of Object.entries(files)) {
    const parts = join(path.startsWith("/") ? "" : join("", cwd), path).split("/").filter(Boolean);
    let at = "";
    parts.forEach((part, i) => {
      const next = at === "" ? part : at + "/" + part;
      nodes.get(at).names.add(part);
      const last = i === parts.length - 1;
      if (last && data === undefined) return;
      const unreadable = last && data === null;
      if (last && !path.endsWith("/")) {
        nodes.set(next, { data: data instanceof Uint8Array ? data : new Uint8Array(data ?? 0), unreadable });
      } else if (!nodes.has(next)) {
        nodes.set(next, { names: new Set(), unreadable });
      }
      at = next;
    });
  }
  return nodes;
}

/** The path of {@code name}, starting from the directory {@code from}, after
 *  ".." and "." are resolved. Above the root is the root, as in the Go
 *  runtime. */
function join(from, name) {
  const parts = from === "" ? [] : from.split("/");
  for (const part of name.split("/")) {
    if (part === "" || part === ".") {
      continue;
    }
    if (part === "..") {
      parts.pop();
    } else {
      parts.push(part);
    }
  }
  return parts.join("/");
}

function concat(chunks) {
  const out = new Uint8Array(chunks.reduce((sum, chunk) => sum + chunk.length, 0));
  let at = 0;
  for (const chunk of chunks) {
    out.set(chunk, at);
    at += chunk.length;
  }
  return out;
}

// The tools that a packing runs many times in a thread.
const repeated = ["_ymxr-run-job", "_ymxr-end-round"];

// the instance of the last of those runs, with its module and first memory
let kept;

/** The instance for a run of such a tool, with wasi as its imports. Each run
 *  is in the same one: the program starts again after its memory is set back
 *  to the first bytes. With a new instance for each run, the memory of the
 *  finished ones is in use until the next garbage collection, which can be
 *  many runs later. */
function startAgain(module, wasi) {
  if (kept?.module !== module) {
    const now = { module };
    const imports = Object.fromEntries(Object.keys(wasi).map(
      name => [name, (...values) => now.wasi[name](...values)]));
    now.instance = new WebAssembly.Instance(module, { wasi_snapshot_preview1: imports });
    now.first = new Uint8Array(now.instance.exports.memory.buffer).slice();
    kept = now;
  } else {
    const memory = new Uint8Array(kept.instance.exports.memory.buffer);
    memory.set(kept.first);
    memory.fill(0, kept.first.length);
  }
  kept.wasi = wasi;
  return kept.instance;
}

/**
 * Runs the tool {@code tool} of the compiled ymxr.wasm {@code module} once.
 *
 * @param module a WebAssembly.Module of ymxr.wasm
 * @param tool the name of the tool, such as ymxs-to-sndh
 * @param flags the arguments of the tool, as for its program
 * @param options input, the bytes of standard input, or a function that
 *     returns them: the first read calls it, and fails if it throws; files, an
 *     object with the bytes of each file that the tool can read, by path; cwd,
 *     the current directory of the tool; onReport, a function that gets each
 *     part of standard error when the tool writes it
 * @returns the exit code, standard output and standard error
 */
export async function run(module, tool, flags = [], { input = new Uint8Array(0), files = {}, cwd = "/", onReport } = {}) {
  const encoder = new TextEncoder();
  const args = ["ymxr", tool, ...flags].map((arg) => encoder.encode(arg + "\0"));
  // the Go runtime reads its current directory from PWD
  const environment = encoder.encode("PWD=/" + join("", cwd) + "\0");
  const nodes = tree(files, cwd);
  const output = [];
  const report = [];
  // the open files: 0 to 2 are the standard streams, and 3 is the root,
  // opened as "/"
  const fds = new Map([
    [0, { device: true, data: input, at: 0 }],
    [1, { device: true }],
    [2, { device: true }],
    [3, { path: "" }],
  ]);
  let next = 4;
  let memory;
  const view = () => new DataView(memory.buffer);
  const bytes = () => new Uint8Array(memory.buffer);
  const text = (at, length) => new TextDecoder().decode(bytes().subarray(at, at + length));

  const node = (fd) => {
    const open = fds.get(fd);
    return open && open.path !== undefined ? nodes.get(open.path) : undefined;
  };

  const filestat = (at, kind, size) => {
    const v = view();
    for (let i = 0; i < 64; i += 8) {
      v.setBigUint64(at + i, 0n, true);
    }
    v.setUint8(at + 16, kind);
    v.setBigUint64(at + 24, 1n, true);
    v.setBigUint64(at + 32, BigInt(size), true);
  };

  const statOf = (entry, at) => {
    if (entry.names) {
      filestat(at, DIRECTORY, 0);
    } else {
      filestat(at, REGULAR_FILE, entry.data.length);
    }
  };

  const wasi = {
    args_sizes_get(count, size) {
      view().setUint32(count, args.length, true);
      view().setUint32(size, args.reduce((sum, arg) => sum + arg.length, 0), true);
      return SUCCESS;
    },
    args_get(argv, buffer) {
      let at = buffer;
      args.forEach((arg, i) => {
        view().setUint32(argv + 4 * i, at, true);
        bytes().set(arg, at);
        at += arg.length;
      });
      return SUCCESS;
    },
    environ_sizes_get(count, size) {
      view().setUint32(count, 1, true);
      view().setUint32(size, environment.length, true);
      return SUCCESS;
    },
    environ_get(variables, buffer) {
      view().setUint32(variables, buffer, true);
      bytes().set(environment, buffer);
      return SUCCESS;
    },
    clock_time_get(id, precision, at) {
      const now = id === 0 ? BigInt(Date.now()) * 1000000n : BigInt(Math.round(performance.now() * 1e6));
      view().setBigUint64(at, now, true);
      return SUCCESS;
    },
    random_get(at, length) {
      for (let done = 0; done < length; done += 65536) {
        crypto.getRandomValues(bytes().subarray(at + done, at + Math.min(length, done + 65536)));
      }
      return SUCCESS;
    },
    sched_yield() {
      return SUCCESS;
    },
    proc_exit(code) {
      throw new Exit(code);
    },
    fd_write(fd, iovs, count, written) {
      if (fd !== 1 && fd !== 2) {
        return BADF;
      }
      let total = 0;
      for (let i = 0; i < count; i++) {
        const at = view().getUint32(iovs + 8 * i, true);
        const length = view().getUint32(iovs + 8 * i + 4, true);
        const chunk = bytes().slice(at, at + length);
        (fd === 1 ? output : report).push(chunk);
        if (fd === 2 && onReport) {
          onReport(chunk);
        }
        total += length;
      }
      view().setUint32(written, total, true);
      return SUCCESS;
    },
    fd_read(fd, iovs, count, read) {
      const open = fds.get(fd);
      if (!open || fd === 1 || fd === 2) {
        return BADF;
      }
      if (node(fd)?.names) {
        return ISDIR;
      }
      if (typeof open.data === "function") {
        try {
          open.data = open.data();
        } catch {
          return IO;
        }
      }
      const data = open.device ? open.data : node(fd).data;
      let total = 0;
      for (let i = 0; i < count && open.at < data.length; i++) {
        const at = view().getUint32(iovs + 8 * i, true);
        const length = view().getUint32(iovs + 8 * i + 4, true);
        const chunk = data.subarray(open.at, Math.min(data.length, open.at + length));
        bytes().set(chunk, at);
        open.at += chunk.length;
        total += chunk.length;
      }
      view().setUint32(read, total, true);
      return SUCCESS;
    },
    fd_close(fd) {
      if (!fds.has(fd)) {
        return BADF;
      }
      if (fd > 3) {
        fds.delete(fd);
      }
      return SUCCESS;
    },
    fd_fdstat_get(fd, at) {
      const open = fds.get(fd);
      if (!open) {
        return BADF;
      }
      const v = view();
      v.setUint8(at, open.device ? CHARACTER_DEVICE : node(fd)?.names ? DIRECTORY : REGULAR_FILE);
      v.setUint16(at + 2, 0, true);
      v.setBigUint64(at + 8, 0xffffffffffffffffn, true);
      v.setBigUint64(at + 16, 0xffffffffffffffffn, true);
      return SUCCESS;
    },
    fd_fdstat_set_flags(fd) {
      return fds.has(fd) ? SUCCESS : BADF;
    },
    fd_filestat_get(fd, at) {
      const open = fds.get(fd);
      if (!open) {
        return BADF;
      }
      if (open.device) {
        filestat(at, CHARACTER_DEVICE, 0);
      } else {
        statOf(node(fd), at);
      }
      return SUCCESS;
    },
    fd_prestat_get(fd, at) {
      if (fd !== 3) {
        return BADF;
      }
      view().setUint8(at, 0);
      view().setUint32(at + 4, 1, true);
      return SUCCESS;
    },
    fd_prestat_dir_name(fd, at, length) {
      if (fd !== 3) {
        return BADF;
      }
      if (length >= 1) {
        bytes()[at] = 0x2f;
      }
      return SUCCESS;
    },
    path_open(fd, dirflags, at, length, oflags, base, inheriting, fdflags, opened) {
      const from = node(fd);
      if (!from?.names) {
        return from ? NOTDIR : BADF;
      }
      const path = join(fds.get(fd).path, text(at, length));
      const entry = nodes.get(path);
      if (!entry) {
        return oflags & CREAT ? ROFS : NOENT;
      }
      if (entry.unreadable) {
        return ACCES;
      }
      if (oflags & TRUNC) {
        return ROFS;
      }
      if (oflags & DIRECTORY_FLAG && !entry.names) {
        return NOTDIR;
      }
      fds.set(next, { path, at: 0 });
      view().setUint32(opened, next, true);
      next += 1;
      return SUCCESS;
    },
    path_filestat_get(fd, flags, at, length, stat) {
      const from = node(fd);
      if (!from?.names) {
        return from ? NOTDIR : BADF;
      }
      const entry = nodes.get(join(fds.get(fd).path, text(at, length)));
      if (!entry) {
        return NOENT;
      }
      statOf(entry, stat);
      return SUCCESS;
    },
    fd_readdir(fd, at, length, cookie, used) {
      const open = fds.get(fd);
      const dir = node(fd);
      if (!dir?.names) {
        return open ? NOTDIR : BADF;
      }
      const names = [".", "..", ...[...dir.names].sort()];
      const chunks = [];
      for (let i = Number(cookie); i < names.length; i++) {
        const name = encoder.encode(names[i]);
        const entry = new Uint8Array(24 + name.length);
        const v = new DataView(entry.buffer);
        const child = i < 2 ? dir : nodes.get(join(open.path, names[i]));
        v.setBigUint64(0, BigInt(i + 1), true);
        v.setBigUint64(8, BigInt(i + 1), true);
        v.setUint32(16, name.length, true);
        v.setUint8(20, child?.names ? DIRECTORY : REGULAR_FILE);
        entry.set(name, 24);
        chunks.push(entry);
      }
      const all = concat(chunks);
      const written = Math.min(length, all.length);
      bytes().set(all.subarray(0, written), at);
      view().setUint32(used, written, true);
      return SUCCESS;
    },
    poll_oneoff(subscriptions, events, count, done) {
      // Every stream is ready, so each subscription to one is an event at
      // once. A subscription to a clock waits for its time. The tools only
      // use it through the timers of the Go runtime.
      const v = view();
      for (let i = 0; i < count; i++) {
        const at = subscriptions + 48 * i;
        const kind = v.getUint8(at + 8);
        if (kind === 0) {
          // the timeout in milliseconds, on the clock of the subscription: 0
          // is the time of day, and any other the monotonic clock
          const now = v.getUint32(at + 16, true) === 0 ? () => Date.now() : () => performance.now();
          const timeout = Number(v.getBigUint64(at + 24, true)) / 1e6;
          const absolute = (v.getUint16(at + 40, true) & 1) !== 0;
          const until = absolute ? timeout : now() + timeout;
          while (now() < until) {
            // a subscription to a clock is a sleep, during which this run
            // waits here, because it does not have threads
          }
        }
        const event = events + 32 * i;
        v.setBigUint64(event, v.getBigUint64(at, true), true);
        v.setUint16(event + 8, SUCCESS, true);
        v.setUint8(event + 10, kind);
        const { data, at: from } = fds.get(0);
        const ready = kind === 1 && typeof data !== "function" ? Math.max(0, data.length - from) : 0;
        v.setBigUint64(event + 16, BigInt(ready), true);
        v.setUint16(event + 24, 0, true);
      }
      v.setUint32(done, count, true);
      return SUCCESS;
    },
  };

  // From here on a repeated tool runs without an await, so that the next run
  // begins after this one.
  const again = repeated.includes(tool);
  if (!again) kept = undefined;
  const instance = again ? startAgain(module, wasi)
    : await WebAssembly.instantiate(module, { wasi_snapshot_preview1: wasi });
  memory = instance.exports.memory;
  let exitCode = 0;
  try {
    instance.exports._start();
  } catch (thrown) {
    if (!(thrown instanceof Exit)) {
      kept = undefined;
      throw thrown;
    }
    exitCode = thrown.code;
  }
  return { exitCode, output: concat(output), report: concat(report) };
}

// The Go writer has two steps for an export, before and after the packing.
// Between them, workers pack the columns, all with the same compiled module.

const packedFile = "/.ymxr-packed-columns";
const packedRows = "/.ymxr-packed-rows";
const mostWorkers = 8;

// With fewer bytes in the columns, one tool is as fast as the workers.
const leastColumns = 32768;
const leastRows = 16384;
// With fewer bytes of input, the tool runs without a plan.
const leastInput = 4096;

const longAt = (bytes, at) => new DataView(bytes.buffer, bytes.byteOffset).getUint32(at);

/** The records in the output of a tool, each with its length before it. */
function records(output) {
  const all = [];
  for (let at = 0; at < output.length;) {
    if (at + 4 > output.length) throw new Error("short record length");
    const end = at + 4 + longAt(output, at);
    if (end > output.length) throw new Error("short record");
    all.push(output.subarray(at, end));
    at = end;
  }
  return all;
}

/** The workers of an export, at most size of them. start starts one, with the
 *  functions run and end. A job runs on the next worker that is free, in the
 *  order in which the jobs were passed. */
function workersOf(size, start) {
  const all = [];
  const free = [];
  const waiting = [];
  let ended = false;
  return {
    async run(tool, flags, input) {
      if (ended) throw new Error("the workers have ended");
      let worker = free.pop();
      if (!worker && all.length < size) all.push(worker = start());
      worker ??= await new Promise(resolve => waiting.push(resolve));
      const result = await worker.run(tool, flags, input);
      const next = waiting.shift();
      if (next) next(worker);
      else free.push(worker);
      return result;
    },
    end() {
      ended = true;
      return Promise.all(all.map(worker => worker.end()));
    },
  };
}

/** Packs the columns in groups, one for each worker, and returns the file with
 *  the results, or undefined if a tool ends with an error. */
async function packColumns(jobs, size, workers, progress) {
  const groups = Array.from({ length: Math.min(size, jobs.length) }, () => []);
  jobs.forEach((job, index) => groups[index % size].push(job));
  progress(0, jobs.length);
  const packed = await Promise.all(groups.map(async group => {
    const result = await workers.run("_ymxr-pack-columns", [], concat(group));
    progress(group.length, jobs.length);
    return result;
  }));
  return packed.every(result => result.exitCode === 0)
    ? { [packedFile]: concat(packed.map(result => result.output)) } : undefined;
}

/** Packs the tables of DTX7 in rounds, and returns the file with the results,
 *  or undefined if a tool ends with an error. Each table has a state, with the
 *  number of jobs of its next round and the most of all rounds left. The
 *  workers run the jobs of a round, and a run of the tool ends it with their
 *  outputs. The total is less if the last rounds of a table are left out. */
async function packRows(tables, run, workers, progress) {
  const jobsOf = state => longAt(state, 4);
  const leftOf = state => longAt(state, 8);
  let total = tables.reduce((sum, state) => sum + leftOf(state), 0);
  progress(0, total);
  const packed = await Promise.all(tables.map(async state => {
    while (state && jobsOf(state) > 0) {
      const outputs = await Promise.all(Array.from({ length: jobsOf(state) }, async (_, job) => {
        const result = await workers.run("_ymxr-run-job", [String(job)], state);
        progress(1, total);
        return result;
      }));
      if (outputs.some(result => result.exitCode !== 0)) return undefined;
      const ended = await run("_ymxr-end-round", [], {
        input: concat([state, ...outputs.map(result => result.output)]),
      });
      if (ended.exitCode !== 0) return undefined;
      total += leftOf(ended.output) - (leftOf(state) - jobsOf(state));
      state = ended.output;
      progress(0, total);
    }
    return state;
  }));
  return packed.every(Boolean) ? { [packedRows]: concat(packed) } : undefined;
}

/** Runs a tool, with its columns packed in workers if it is a large export:
 *  run runs a tool in this thread or in the worker of the page, and start
 *  starts a worker for the module. If a worker does not load or fails, the
 *  tool packs the columns itself, after a warning. onProgress gets the lines
 *  that are not from the tool. */
export async function runParallel(run, start, cores, tool, flags, options, onProgress) {
  const size = Math.min(cores, mostWorkers);
  const ordinary = () => run(tool, flags, options);
  // the last format flag counts, and DTX7 is the default
  const format = flags.filter(flag => /^-dtx[3-7]$/.test(flag)).pop();
  const rows = (format ?? "-dtx7") === "-dtx7";
  const { input, files = {}, cwd } = options;
  // the size of an input that is not read yet is unknown
  const bytes = Object.values(files).reduce((sum, file) => sum + (file?.length ?? 0),
    typeof input === "function" ? leastInput : input.length);
  if (!(rows ? ["ymxs-to-prg", "ymxs-to-sndh", "ymxs-to-ymxr"] : ["ymxs-to-prg"]).includes(tool)
      || size < 2 || bytes < leastInput) return ordinary();

  const planned = await run(...rows ? ["_ymxr-plan-rows", [tool, ...flags, "-silent"]]
    : ["_ymxr-plan-prg", [...flags, "-silent"]], { input, files, cwd });
  if (planned.exitCode !== 0 || planned.output.length < (rows ? leastRows : leastColumns)) {
    return ordinary();
  }
  const jobs = records(planned.output);
  if (jobs.length < 2 && !rows) return ordinary();

  // a line when another tenth of the jobs is done
  let done = 0;
  let tenth = -1;
  const progress = (jobs, total) => {
    done += jobs;
    const now = Math.floor(10 * done / total);
    if (now === tenth || flags.includes("-silent")) return;
    tenth = now;
    onProgress?.(`  packing the columns ${done} of ${total} (${Math.floor(100 * done / total)}%)`);
  };
  const workers = workersOf(size, () => start(planned.module));
  let packed;
  let failure = "a job ended with an error";
  try {
    packed = await (rows ? packRows(jobs, run, workers, progress)
      : packColumns(jobs, size, workers, progress));
  } catch (error) {
    if (error?.name === "AbortError") throw error; // the run was stopped
    failure = String(error?.message ?? error).split("\n")[0];
  } finally {
    await workers.end();
  }
  if (!packed) {
    onProgress?.(`${tool}: warning: one thread packs the columns, because a worker failed: ${failure}`);
    return ordinary();
  }
  return run(...rows ? ["_ymxr-assemble-rows", [tool, ...flags]] : ["_ymxr-assemble-prg", flags],
    { ...options, files: { ...files, ...packed } });
}
