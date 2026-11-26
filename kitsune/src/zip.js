"use strict";
// Minimal ZIP reader (stored + deflate), enough to extract native libraries from jars.
const zlib = require("zlib");

function readEntries(buf) {
  // Find End Of Central Directory record (signature 0x06054b50), scanning backwards.
  let eocd = -1;
  for (let i = buf.length - 22; i >= Math.max(0, buf.length - 22 - 0xffff); i--) {
    if (buf.readUInt32LE(i) === 0x06054b50) {
      eocd = i;
      break;
    }
  }
  if (eocd < 0) throw new Error("Not a zip file");
  const count = buf.readUInt16LE(eocd + 10);
  let off = buf.readUInt32LE(eocd + 16);
  const entries = [];
  for (let n = 0; n < count; n++) {
    if (buf.readUInt32LE(off) !== 0x02014b50) throw new Error("Corrupt zip central directory");
    const method = buf.readUInt16LE(off + 10);
    const compSize = buf.readUInt32LE(off + 20);
    const nameLen = buf.readUInt16LE(off + 28);
    const extraLen = buf.readUInt16LE(off + 30);
    const commentLen = buf.readUInt16LE(off + 32);
    const localOff = buf.readUInt32LE(off + 42);
    const name = buf.toString("utf8", off + 46, off + 46 + nameLen);
    entries.push({ name, method, compSize, localOff });
    off += 46 + nameLen + extraLen + commentLen;
  }
  return entries;
}

function readEntryData(buf, entry) {
  const o = entry.localOff;
  if (buf.readUInt32LE(o) !== 0x04034b50) throw new Error("Corrupt zip local header");
  const start = o + 30 + buf.readUInt16LE(o + 26) + buf.readUInt16LE(o + 28);
  const raw = buf.subarray(start, start + entry.compSize);
  if (entry.method === 0) return Buffer.from(raw);
  if (entry.method === 8) return zlib.inflateRawSync(raw);
  throw new Error(`Unsupported zip compression method ${entry.method} (${entry.name})`);
}

/** Returns [{name, data}] for every file entry accepted by filter(name). */
function extract(buf, filter = () => true) {
  return readEntries(buf)
    .filter((e) => !e.name.endsWith("/") && filter(e.name))
    .map((e) => ({ name: e.name, data: readEntryData(buf, e) }));
}

module.exports = { extract, readEntries };
