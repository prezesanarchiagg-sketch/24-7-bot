"use strict";
// Download helpers: retries, SHA-1 verification, atomic writes and a small concurrency pool.
const fs = require("fs");
const fsp = fs.promises;
const path = require("path");
const crypto = require("crypto");

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

async function fetchRetry(url, tries = 4) {
  let lastErr;
  for (let i = 0; i < tries; i++) {
    try {
      const res = await fetch(url, { headers: { "User-Agent": "kitsune-launcher/1.1.0 (github.com/prezesanarchiagg-sketch/24-7-bot)" } });
      if (!res.ok) {
        const err = new Error(`HTTP ${res.status} for ${url}`);
        err.status = res.status;
        throw err;
      }
      return res;
    } catch (e) {
      lastErr = e;
      if (e.status && e.status >= 400 && e.status < 500) break; // not worth retrying
      await sleep(500 * 2 ** i);
    }
  }
  throw lastErr;
}

async function getJson(url, tries) {
  return (await fetchRetry(url, tries)).json();
}

function sha1(buf) {
  return crypto.createHash("sha1").update(buf).digest("hex");
}

function sha1File(file) {
  return new Promise((resolve, reject) => {
    const h = crypto.createHash("sha1");
    fs.createReadStream(file)
      .on("data", (d) => h.update(d))
      .on("end", () => resolve(h.digest("hex")))
      .on("error", reject);
  });
}

/**
 * True when `file` exists and matches the expected size/hash.
 * With quick=true only the size is compared (used for the thousands of asset objects).
 */
async function fileOk(file, { sha1: hash, size, quick = false } = {}) {
  let st;
  try {
    st = await fsp.stat(file);
  } catch {
    return false;
  }
  if (!st.isFile()) return false;
  if (size != null && st.size !== size) return false;
  if (hash && !quick) return (await sha1File(file)) === hash;
  return true;
}

async function writeAtomic(dest, buf) {
  await fsp.mkdir(path.dirname(dest), { recursive: true });
  const tmp = `${dest}.${process.pid}.${Date.now()}.tmp`;
  await fsp.writeFile(tmp, buf);
  await fsp.rename(tmp, dest);
}

/** Downloads `url` to `dest` unless an identical file is already there. Returns true if it downloaded. */
async function download(url, dest, opts = {}) {
  if (await fileOk(dest, opts)) return false;
  if (!url) throw new Error(`Missing file ${dest} and no URL to download it from`);
  const res = await fetchRetry(url);
  const buf = Buffer.from(await res.arrayBuffer());
  if (opts.sha1 && sha1(buf) !== opts.sha1) {
    throw new Error(`Checksum mismatch for ${url}`);
  }
  await writeAtomic(dest, buf);
  return true;
}

/** Runs fn over items with at most `limit` in flight. */
async function pool(items, limit, fn) {
  let next = 0;
  const workers = Array.from({ length: Math.min(limit, items.length) }, async () => {
    while (next < items.length) {
      const i = next++;
      await fn(items[i], i);
    }
  });
  await Promise.all(workers);
}

module.exports = { fetchRetry, getJson, sha1, sha1File, fileOk, writeAtomic, download, pool };
